package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.WorldEvent;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class ServerClock {
   private static final int RING = 64;
   private static final long HEALTHY_WINDOW_MS = 500L;
   private static final int HEALTHY_MIN = 3;
   private static final double STALL_MS = 150.0;
   private static final int FIRST_IDS = 8;
   private static final Object LOCK = new Object();
   private static final long[] ARRIVALS = new long[64];
   private static int head;
   private static int filled;
   private static long lastNanos;
   private static long lastGapNanos;
   private static int lastId;
   private static int previousId;
   private static long ticks;
   private static long applied;
   private static final int WAITING = 256;
   private static final Object[] WAITING_PACKET = new Object[256];
   private static final long[] WAITING_TICK = new long[256];
   private static int waitingHead;
   private static int waitingSize;
   private static final Object[] FORGOTTEN = new Object[256];
   private static int forgottenSize;
   private static int unmatched;
   private static final int[] FIRST = new int[8];
   private static int firstCount;
   private static boolean firstLogged;
   private static final ConcurrentLinkedQueue<Runnable> ON_NEXT = new ConcurrentLinkedQueue();
   private static final ServerClock.Hooks LISTENER = new ServerClock.Hooks();

   private ServerClock() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static void onPing(Object packet, int id, long nanos) {
      synchronized (LOCK) {
         if (filled > 0) {
            lastGapNanos = nanos - lastNanos;
         }

         ARRIVALS[head] = nanos;
         head = (head + 1) % 64;
         filled = Math.min(filled + 1, 64);
         lastNanos = nanos;
         previousId = lastId;
         lastId = id;
         ticks++;
         if (waitingSize == 256) {
            WAITING_PACKET[waitingHead] = null;
            waitingHead = (waitingHead + 1) % 256;
            waitingSize--;
         }

         int slot = (waitingHead + waitingSize) % 256;
         WAITING_PACKET[slot] = packet;
         WAITING_TICK[slot] = ticks;
         waitingSize++;
         if (firstCount < 8) {
            FIRST[firstCount++] = id;
         } else if (!firstLogged) {
            firstLogged = true;
            boolean nonPositive = true;

            for (int first : FIRST) {
               nonPositive &= first <= 0;
            }

            if (Dev.on()) {
               Logger.info("server clock: first ping ids=" + Arrays.toString(FIRST) + " allNonPositive=" + nonPositive);
            }
         }
      }

      Runnable next;
      while ((next = (Runnable)ON_NEXT.poll()) != null) {
         try {
            next.run();
         } catch (RuntimeException var12) {
            Logger.error("server clock callback failed: " + var12);
         }
      }
   }

   public static void onNextTick(Runnable callback) {
      ON_NEXT.add(callback);
   }

   public static int pendingCallbacks() {
      return ON_NEXT.size();
   }

   public static long ticks() {
      synchronized (LOCK) {
         return ticks;
      }
   }

   public static void onPingApplied(Object packet) {
      synchronized (LOCK) {
         for (int i = 0; i < waitingSize; i++) {
            int slot = (waitingHead + i) % 256;
            if (WAITING_PACKET[slot] == packet) {
               applied = WAITING_TICK[slot];

               for (int j = 0; j <= i; j++) {
                  WAITING_PACKET[(waitingHead + j) % 256] = null;
               }

               waitingHead = (slot + 1) % 256;
               waitingSize -= i + 1;
               return;
            }
         }

         for (int ix = 0; ix < forgottenSize; ix++) {
            if (FORGOTTEN[ix] == packet) {
               FORGOTTEN[ix] = null;
               return;
            }
         }

         unmatched++;
      }
   }

   public static long applied() {
      return applied;
   }

   static int unmatched() {
      synchronized (LOCK) {
         return unmatched;
      }
   }

   public static int lastId() {
      synchronized (LOCK) {
         return lastId;
      }
   }

   public static int idStep() {
      synchronized (LOCK) {
         return filled < 2 ? 0 : lastId - previousId;
      }
   }

   public static double msSinceTick() {
      synchronized (LOCK) {
         return filled == 0 ? -1.0 : (System.nanoTime() - lastNanos) / 1000000.0;
      }
   }

   public static double lastGapMs() {
      synchronized (LOCK) {
         return filled < 2 ? -1.0 : lastGapNanos / 1000000.0;
      }
   }

   public static double tps(long windowMs) {
      long now = System.nanoTime();
      long floor = now - windowMs * 1000000L;
      synchronized (LOCK) {
         int inWindow = 0;
         long oldest = 0L;
         long newest = 0L;

         for (int i = 0; i < filled; i++) {
            long at = ARRIVALS[(head - 1 - i + 128) % 64];
            if (at < floor) {
               break;
            }

            if (inWindow == 0) {
               newest = at;
            }

            oldest = at;
            inWindow++;
         }

         if (inWindow >= 2 && newest != oldest) {
            double seconds = (newest - oldest) / 1.0E9;
            return Math.min(20.0, (inWindow - 1) / seconds);
         } else {
            return -1.0;
         }
      }
   }

   public static boolean healthy() {
      long floor = System.nanoTime() - 500000000L;
      synchronized (LOCK) {
         int recent = 0;

         for (int i = 0; i < filled && i < 3; i++) {
            if (ARRIVALS[(head - 1 - i + 128) % 64] >= floor) {
               recent++;
            }
         }

         return recent >= 3;
      }
   }

   public static boolean stalled() {
      synchronized (LOCK) {
         return filled >= 3 && (System.nanoTime() - lastNanos) / 1000000.0 > 150.0;
      }
   }

   public static boolean pinging() {
      synchronized (LOCK) {
         return filled > 0;
      }
   }

   public static int ticksSince(long nanos) {
      synchronized (LOCK) {
         int count = 0;

         for (int i = 0; i < filled && ARRIVALS[(head - 1 - i + 128) % 64] >= nanos; i++) {
            count++;
         }

         return count;
      }
   }

   public static int copyGaps(float[] into) {
      synchronized (LOCK) {
         int gaps = Math.min(into.length, filled - 1);
         if (gaps <= 0) {
            return 0;
         } else {
            for (int i = 0; i < gaps; i++) {
               int newer = (head - 1 - i + 128) % 64;
               int older = (newer - 1 + 64) % 64;
               into[gaps - 1 - i] = (float)(ARRIVALS[newer] - ARRIVALS[older]) / 1000000.0F;
            }

            return gaps;
         }
      }
   }

   public static void reset() {
      ON_NEXT.clear();
      int strays;
      synchronized (LOCK) {
         head = 0;
         filled = 0;
         lastNanos = 0L;
         lastGapNanos = 0L;
         lastId = 0;
         previousId = 0;
         int kept = 0;

         for (int i = 0; i < forgottenSize; i++) {
            if (FORGOTTEN[i] != null) {
               FORGOTTEN[kept++] = FORGOTTEN[i];
            }
         }

         for (int ix = 0; ix < waitingSize && kept < 256; ix++) {
            FORGOTTEN[kept++] = WAITING_PACKET[(waitingHead + ix) % 256];
         }

         Arrays.fill(FORGOTTEN, kept, 256, null);
         forgottenSize = kept;
         Arrays.fill(WAITING_PACKET, null);
         waitingHead = 0;
         waitingSize = 0;
         applied = 0L;
         ticks = 0L;
         firstCount = 0;
         firstLogged = false;
         strays = unmatched;
         unmatched = 0;
      }

      if (strays > 0 && Dev.on()) {
         Logger.info("server clock: pings handled that never came through the read hook, count=" + strays);
      }
   }

   private static final class Hooks {
      @EventHandler
      private void onWorld(WorldEvent event) {
         ServerClock.reset();
      }
   }
}
