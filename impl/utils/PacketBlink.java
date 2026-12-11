package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.WorldEvent;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

public final class PacketBlink {
   public static final String DEBUG = "packetblink";
   private static final Set<Class<?>> HELD = Set.of(
      ServerboundPongPacket.class, ServerboundKeepAlivePacket.class, ServerboundMovePlayerPacket.class, ServerboundClientTickEndPacket.class
   );
   private static final int PING_DRAIN = 3;
   private static final CopyOnWriteArrayList<Packet<?>> segments = new CopyOnWriteArrayList();
   private static final CopyOnWriteArrayList<Packet<?>> aside = new CopyOnWriteArrayList();
   private static final ThreadLocal<Packet<?>> passing = new ThreadLocal();
   private static final Set<Object> holders = new LinkedHashSet();
   private static volatile ServerboundMovePlayerPacket lastMove;
   private static volatile boolean moved;
   private static volatile int chargeLimit = 10;
   private static volatile int resyncLimit = 10;
   private static final PacketBlink LISTENER = new PacketBlink();

   public static PacketBlink.Route route(Packet<?> packet) {
      if (packet instanceof ServerboundContainerClickPacket) {
         return PacketBlink.Route.PASS;
      } else if (packet instanceof ServerboundMovePlayerPacket) {
         return PacketBlink.Route.MOVE;
      } else {
         return HELD.contains(packet.getClass()) ? PacketBlink.Route.QUEUE : PacketBlink.Route.ASIDE;
      }
   }

   private PacketBlink() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static void hold(Object holder) {
      synchronized (holders) {
         if (!holders.add(holder)) {
            return;
         }
      }

      Debug.log("packetblink", "holding for " + name(holder));
   }

   public static void release(Object holder) {
      boolean wasHolding;
      boolean empty;
      synchronized (holders) {
         wasHolding = holders.remove(holder);
         empty = holders.isEmpty();
      }

      if (wasHolding && empty) {
         sendAll();
      }
   }

   public static void releaseAll() {
      synchronized (holders) {
         holders.clear();
      }

      sendAll();
   }

   public static boolean holding() {
      synchronized (holders) {
         return !holders.isEmpty();
      }
   }

   public static boolean holding(Object holder) {
      synchronized (holders) {
         return holders.contains(holder);
      }
   }

   public static int charge() {
      int held = 0;

      for (Packet<?> packet : segments) {
         if (packet instanceof ServerboundClientTickEndPacket) {
            held++;
         }
      }

      return held;
   }

   public static int chargeLimit() {
      return chargeLimit;
   }

   public static void setChargeLimit(int limit) {
      chargeLimit = Math.clamp(limit, 5, 13);
      resyncLimit = Math.clamp(Math.min(chargeLimit, 20), 5, 20);
   }

   public static int resyncLimit() {
      return resyncLimit;
   }

   public static int blink() {
      int spent = charge();
      sendAll();
      return spent;
   }

   public static void forget() {
      synchronized (holders) {
         holders.clear();
      }

      segments.clear();
      aside.clear();
      lastMove = null;
      moved = false;
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null) {
         Packet<?> packet = event.getPacket();
         if (passing.get() != packet) {
            if (holding()) {
               switch (route(packet)) {
                  case PASS:
                     return;
                  case MOVE:
                     moved = true;
                     event.cancel();
                     lastMove = (ServerboundMovePlayerPacket)packet;
                     return;
                  case ASIDE:
                     event.cancel();
                     aside.add(packet);
                     return;
                  case QUEUE:
                     event.cancel();
                     segments.add(packet);
                  default:
                     if (packet instanceof ServerboundClientTickEndPacket) {
                        if (moved || charge() > chargeLimit) {
                           releaseFirstSegment();
                        }
                     }
               }
            }
         }
      }
   }

   @EventHandler
   private void onReceive(PacketReceivedEvent event) {
      if (holding()) {
         Packet<?> packet = event.getPacket();
         if (packet instanceof ClientboundPlayerPositionPacket) {
            Logger.info("packet blink released, reason=teleport");
            releaseAll();
         } else {
            if (packet instanceof ClientboundSetEntityMotionPacket motion) {
               LocalPlayer self = Minecraft.getInstance().player;
               if (self != null && motion.id() == self.getId()) {
                  Logger.info("packet blink released, reason=knockback");
                  releaseAll();
               }
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      forget();
   }

   private static void releaseFirstSegment() {
      moved = false;
      drainExcessPings();

      while (!segments.isEmpty()) {
         Packet<?> packet = (Packet<?>)segments.removeFirst();
         if (packet instanceof ServerboundClientTickEndPacket) {
            while (!aside.isEmpty()) {
               send((Packet<?>)aside.removeFirst());
            }

            ServerboundMovePlayerPacket move = lastMove;
            if (move != null) {
               send(move);
            }

            lastMove = null;
         }

         send(packet);
         if (packet instanceof ServerboundClientTickEndPacket) {
            return;
         }
      }
   }

   private static void drainExcessPings() {
      List<Packet<?>> pings = segments.stream()
         .filter(packet -> packet instanceof ServerboundPongPacket || packet instanceof ServerboundKeepAlivePacket)
         .limit(3L + resyncLimit)
         .toList();
      if (pings.size() > resyncLimit && charge() > chargeLimit - 2) {
         for (Packet<?> ping : pings.subList(0, Math.min(3, pings.size()))) {
            send(ping);
            segments.remove(ping);
         }
      }
   }

   private static void sendAll() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft == null) {
         forget();
      } else if (!minecraft.isSameThread()) {
         minecraft.execute(PacketBlink::sendAll);
      } else {
         synchronized (holders) {
            holders.clear();
         }

         int held = charge();

         while (!segments.isEmpty()) {
            Packet<?> packet = (Packet<?>)segments.removeFirst();
            if (packet instanceof ServerboundClientTickEndPacket) {
               while (!aside.isEmpty()) {
                  send((Packet<?>)aside.removeFirst());
               }

               LocalPlayer self = minecraft.player;
               if (self != null) {
                  self.tick();
               }
            }

            send(packet);
         }

         while (!aside.isEmpty()) {
            send((Packet<?>)aside.removeFirst());
         }

         lastMove = null;
         moved = false;
         if (held > 0) {
            Debug.chat("packetblink", "released " + held + " held tick(s)");
         }
      }
   }

   private static void send(Packet<?> packet) {
      if (packet != null) {
         ClientPacketListener connection = Minecraft.getInstance().getConnection();
         if (connection != null) {
            Packet<?> outer = (Packet<?>)passing.get();
            passing.set(packet);

            try {
               connection.send(packet);
            } finally {
               passing.set(outer);
            }
         }
      }
   }

   private static String name(Object holder) {
      return holder == null ? "?" : holder.getClass().getSimpleName();
   }

   public static enum Route {
      PASS,
      MOVE,
      ASIDE,
      QUEUE;
   }
}
