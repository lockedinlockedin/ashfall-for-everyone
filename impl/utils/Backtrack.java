package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.Backtrack.Held;
import com.notmeower.client.mixin.AccessorClientboundMoveEntityPacket;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

public final class Backtrack {
   public static final long MAX_DELAY_MS = 400L;
   private static final int MAX_HELD = 64;
   private static final Deque<Held> QUEUE = new ArrayDeque();
   private static volatile int targetId = -1;
   private static volatile long delayMs;
   private static final Backtrack LISTENER = new Backtrack();

   private Backtrack() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static void arm(int entityId, long wanted) {
      if (targetId != entityId) {
         flush("the target changed");
         targetId = entityId;
      }

      delayMs = Math.max(0L, Math.min(400L, wanted));
   }

   public static void disarm() {
      if (targetId >= 0 || !QUEUE.isEmpty()) {
         targetId = -1;
         flush("disarmed");
      }
   }

   public static boolean armed() {
      return targetId >= 0;
   }

   public static int target() {
      return targetId;
   }

   public static int held() {
      synchronized (QUEUE) {
         return QUEUE.size();
      }
   }

   public static long oldestAgeMs() {
      synchronized (QUEUE) {
         Held oldest = (Held)QUEUE.peekFirst();
         return oldest == null ? 0L : Math.max(0L, System.currentTimeMillis() - (oldest.dueMs() - delayMs));
      }
   }

   public static Vec3 realPosition(Entity entity) {
      if (entity == null) {
         return null;
      } else {
         List<Packet<ClientGamePacketListener>> queued;
         synchronized (QUEUE) {
            if (QUEUE.isEmpty()) {
               return entity.position();
            }

            queued = new ArrayList(QUEUE.size());

            for (Held held : QUEUE) {
               queued.add(held.packet());
            }
         }

         VecDeltaCodec codec = new VecDeltaCodec();
         codec.setBase(entity.getPositionCodec().getBase());
         Vec3 at = entity.position();

         for (Packet<ClientGamePacketListener> packet : queued) {
            if (packet instanceof ClientboundMoveEntityPacket move) {
               if (move.hasPosition()) {
                  at = codec.decode(move.getXa(), move.getYa(), move.getZa());
                  codec.setBase(at);
               }
            } else if (packet instanceof ClientboundEntityPositionSyncPacket sync) {
               at = sync.values().position();
               codec.setBase(at);
            } else if (packet instanceof ClientboundTeleportEntityPacket teleport) {
               PositionMoveRotation now = new PositionMoveRotation(at, Vec3.ZERO, 0.0F, 0.0F);
               at = PositionMoveRotation.calculateAbsolute(now, teleport.change(), teleport.relatives()).position();
               codec.setBase(at);
            }
         }

         return at;
      }
   }

   public static Vec3 offsetToReal(Entity entity) {
      if (entity != null && targetId >= 0 && entity.getId() == targetId) {
         synchronized (QUEUE) {
            if (QUEUE.isEmpty()) {
               return Vec3.ZERO;
            }
         }

         Vec3 real = realPosition(entity);
         return real == null ? Vec3.ZERO : real.subtract(entity.position());
      } else {
         return Vec3.ZERO;
      }
   }

   public static Vec3 realLookAngle(Entity entity) {
      if (entity == null) {
         return Vec3.ZERO;
      } else if (targetId >= 0 && entity.getId() == targetId) {
         List<Packet<ClientGamePacketListener>> queued;
         synchronized (QUEUE) {
            if (QUEUE.isEmpty()) {
               return entity.getLookAngle();
            }

            queued = new ArrayList(QUEUE.size());

            for (Held held : QUEUE) {
               queued.add(held.packet());
            }
         }

         float yRot = entity.getYRot();
         float xRot = entity.getXRot();

         for (Packet<ClientGamePacketListener> packet : queued) {
            if (packet instanceof ClientboundMoveEntityPacket move) {
               if (move.hasRotation()) {
                  yRot = move.getYRot();
                  xRot = move.getXRot();
               }
            } else if (packet instanceof ClientboundEntityPositionSyncPacket sync) {
               yRot = sync.values().yRot();
               xRot = sync.values().xRot();
            } else if (packet instanceof ClientboundTeleportEntityPacket teleport) {
               PositionMoveRotation now = new PositionMoveRotation(Vec3.ZERO, Vec3.ZERO, yRot, xRot);
               PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(now, teleport.change(), teleport.relatives());
               yRot = absolute.yRot();
               xRot = absolute.xRot();
            }
         }

         return entity.calculateViewVector(xRot, yRot);
      } else {
         return entity.getLookAngle();
      }
   }

   public static boolean moves(Packet<?> packet) {
      return packet instanceof ClientboundMoveEntityPacket
         || packet instanceof ClientboundEntityPositionSyncPacket
         || packet instanceof ClientboundTeleportEntityPacket;
   }

   public static int entityOf(Packet<?> packet) {
      if (packet instanceof ClientboundMoveEntityPacket move) {
         return ((AccessorClientboundMoveEntityPacket)move).ashfall$entityId();
      } else if (packet instanceof ClientboundEntityPositionSyncPacket sync) {
         return sync.id();
      } else {
         return packet instanceof ClientboundTeleportEntityPacket teleport ? teleport.id() : -1;
      }
   }

   @EventHandler
   private void onReceive(PacketReceivedEvent event) {
      int target = targetId;
      if (target >= 0) {
         Packet<?> packet = event.getPacket();
         if (moves(packet) && entityOf(packet) == target) {
            Packet<ClientGamePacketListener> game = (Packet<ClientGamePacketListener>)packet;
            boolean overflowed;
            synchronized (QUEUE) {
               QUEUE.addLast(new Held(game, System.currentTimeMillis() + delayMs));
               overflowed = QUEUE.size() > 64;
            }

            event.cancel();
            if (overflowed) {
               Minecraft.getInstance().schedule(() -> flush("the queue reached its cap"));
            }
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      deliver(System.currentTimeMillis());
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      int dropped;
      synchronized (QUEUE) {
         dropped = QUEUE.size();
         QUEUE.clear();
      }

      targetId = -1;
      if (dropped > 0) {
         Logger.info("backtrack dropped " + dropped + " held packet(s), the world changed");
      }
   }

   private static void deliver(long now) {
      List<Packet<ClientGamePacketListener>> due = null;
      synchronized (QUEUE) {
         for (; !QUEUE.isEmpty() && ((Held)QUEUE.peekFirst()).dueMs() <= now; due.add(((Held)QUEUE.removeFirst()).packet())) {
            if (due == null) {
               due = new ArrayList();
            }
         }
      }

      if (due != null) {
         handle(due);
      }
   }

   private static void flush(String why) {
      List<Packet<ClientGamePacketListener>> all;
      synchronized (QUEUE) {
         if (QUEUE.isEmpty()) {
            return;
         }

         all = new ArrayList(QUEUE.size());

         while (!QUEUE.isEmpty()) {
            all.add(((Held)QUEUE.removeFirst()).packet());
         }
      }

      if (!Minecraft.getInstance().isSameThread()) {
         Minecraft.getInstance().schedule(() -> handle(all));
      } else {
         handle(all);
         if (all.size() > 8) {
            Logger.debug("backtrack handed over " + all.size() + " held packet(s): " + why);
         }
      }
   }

   private static void handle(List<Packet<ClientGamePacketListener>> packets) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientPacketListener listener = minecraft.getConnection();
      if (listener != null) {
         for (Packet<ClientGamePacketListener> packet : packets) {
            try {
               packet.handle(listener);
            } catch (Throwable var6) {
               Logger.error("backtrack could not hand over a held " + packet.getClass().getSimpleName() + ": " + var6);
            }
         }
      }
   }
}
