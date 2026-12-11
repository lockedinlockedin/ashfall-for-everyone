package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;

public final class TeleportAck {
   private static final int PREDICTION_LIFETIME_TICKS = 20;
   private static final int RESEND_WINDOW_TICKS = 60;
   private static final int MAX_PENDING = 16;
   private static final int[] pendingId = new int[16];
   private static final int[] pendingTick = new int[16];
   private static final int[] pendingSendAt = new int[16];
   private static final boolean[] pendingSent = new boolean[16];
   private static int pendingCount;
   public static int delayTicks = 1;
   private static boolean installed;
   private static boolean armed;
   private static boolean sending;
   private static int cursor;
   private static boolean synced;
   private static int tick;
   private static int predicted;
   private static int emitted;
   private static int raced;
   private static int suppressed;
   private static int passed;
   private static int drifted;
   private static int stale;
   private static int resends;
   private static int teleportsSeen;
   private static int zeroDistanceSeen;
   private static int lastSuppressedTick = -1073741824;
   private static final TeleportAck.Hooks LISTENER = new TeleportAck.Hooks();

   private TeleportAck() {
   }

   private static int next(int id) {
      return id == 2147483646 ? 0 : id + 1;
   }

   public static void arm(boolean on) {
      if (!installed) {
         installed = true;
         AshFallClient.eventBus.register(LISTENER);
      }

      if (armed != on) {
         armed = on;
         if (Dev.on()) {
            Logger.info("teleport ack prediction " + (on ? "armed" : "disarmed") + ", " + status());
         }
      }
   }

   public static boolean armed() {
      return armed;
   }

   public static boolean predict() {
      if (armed && synced && pendingCount < 16) {
         ClientPacketListener connection = Minecraft.getInstance().getConnection();
         if (connection == null) {
            return false;
         } else {
            int id = next(cursor);
            cursor = id;
            pendingId[pendingCount] = id;
            pendingTick[pendingCount] = tick;
            pendingSendAt[pendingCount] = tick + Math.max(0, delayTicks);
            pendingSent[pendingCount] = false;
            pendingCount++;
            predicted++;
            if (delayTicks <= 0) {
               flush();
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static void flush() {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection != null) {
         for (int i = 0; i < pendingCount; i++) {
            if (!pendingSent[i] && tick >= pendingSendAt[i]) {
               sending = true;

               try {
                  connection.send(new ServerboundAcceptTeleportationPacket(pendingId[i]));
               } finally {
                  sending = false;
               }

               pendingSent[i] = true;
               emitted++;
            }
         }
      }
   }

   public static void observedTeleport(int id, boolean moved) {
      if (installed) {
         teleportsSeen++;
         if (!moved) {
            zeroDistanceSeen++;
            if (suppressed != 0) {
               if (tick - lastSuppressedTick <= 60) {
                  resends++;
                  synced = false;
                  if (Dev.on()) {
                     Logger.warn(
                        "teleport ack prediction: zero-distance teleport id="
                           + id
                           + " arrived "
                           + (tick - lastSuppressedTick)
                           + " tick(s) after a suppressed acknowledgement, so that prediction never reached the server in time - resends="
                           + resends
                     );
                  }
               }
            }
         }
      }
   }

   public static int predicted() {
      return predicted;
   }

   public static int emitted() {
      return emitted;
   }

   public static int raced() {
      return raced;
   }

   public static int suppressed() {
      return suppressed;
   }

   public static int resends() {
      return resends;
   }

   public static int drifted() {
      return drifted;
   }

   public static int stale() {
      return stale;
   }

   public static boolean synced() {
      return synced;
   }

   public static int cursor() {
      return cursor;
   }

   public static int peekNext() {
      return next(cursor);
   }

   public static int teleportsSeen() {
      return teleportsSeen;
   }

   public static int zeroDistanceSeen() {
      return zeroDistanceSeen;
   }

   public static String status() {
      return "teleportack "
         + (armed ? "armed" : "off")
         + (synced ? " synced@" + cursor : " unsynced")
         + " pending="
         + pendingCount
         + " delay="
         + delayTicks
         + " predicted="
         + predicted
         + " emitted="
         + emitted
         + " raced="
         + raced
         + " suppressed="
         + suppressed
         + " passed="
         + passed
         + " drifted="
         + drifted
         + " stale="
         + stale
         + " resends="
         + resends
         + " teleports="
         + teleportsSeen
         + " zerodist="
         + zeroDistanceSeen;
   }

   public static void resetCounters() {
      predicted = 0;
      suppressed = 0;
      passed = 0;
      drifted = 0;
      stale = 0;
      resends = 0;
      emitted = 0;
      raced = 0;
      teleportsSeen = 0;
      zeroDistanceSeen = 0;
   }

   public static void forget() {
      pendingCount = 0;
      synced = false;
   }

   private static int indexOf(int id) {
      for (int i = 0; i < pendingCount; i++) {
         if (pendingId[i] == id) {
            return i;
         }
      }

      return -1;
   }

   private static void removeAt(int i) {
      int trailing = pendingCount - i - 1;
      System.arraycopy(pendingId, i + 1, pendingId, i, trailing);
      System.arraycopy(pendingTick, i + 1, pendingTick, i, trailing);
      System.arraycopy(pendingSendAt, i + 1, pendingSendAt, i, trailing);
      System.arraycopy(pendingSent, i + 1, pendingSent, i, trailing);
      pendingCount--;
   }

   private static final class Hooks {
      @EventHandler
      private void onSend(PacketSendEvent event) {
         if (!TeleportAck.sending && event.getPacket() instanceof ServerboundAcceptTeleportationPacket ack) {
            int id = ack.getId();
            int reserved = TeleportAck.indexOf(id);
            if (reserved >= 0 && TeleportAck.pendingSent[reserved]) {
               TeleportAck.suppressed++;
               TeleportAck.lastSuppressedTick = TeleportAck.tick;
               event.cancel();
               TeleportAck.removeAt(reserved);
            } else if (reserved >= 0) {
               TeleportAck.raced++;
               TeleportAck.removeAt(reserved);
            } else {
               if (TeleportAck.pendingCount > 0) {
                  TeleportAck.drifted++;
               }

               TeleportAck.passed++;
            }

            TeleportAck.cursor = id;
            TeleportAck.synced = true;
         }
      }

      @EventHandler
      private void onTick(PreClientTickEvent event) {
         TeleportAck.tick++;
         TeleportAck.flush();

         while (TeleportAck.pendingCount > 0 && TeleportAck.tick - TeleportAck.pendingTick[0] > 20) {
            TeleportAck.stale++;
            TeleportAck.synced = false;
            TeleportAck.removeAt(0);
         }
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         TeleportAck.forget();
      }
   }
}
