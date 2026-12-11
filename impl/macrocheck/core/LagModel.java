package com.notmeower.client.impl.macrocheck.core;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;

@Exclude(types = {ObfuscationTypes.FLOW_OBFUSCATION, ObfuscationTypes.NUMBER_OBFUSCATION})
public final class LagModel {
   static final int GAPS = 512;
   static final int STALLS = 32;
   static final double DEFAULT_GAP_MS = 50.0;
   static final long BASELINE_WINDOW_MS = 10000L;
   static final long BASELINE_EVERY_MS = 2000L;
   static final int BASELINE_MIN_GAPS = 20;
   static final double MIN_SILENCE_MS = 150.0;
   static final long SETTLE_MS = 5000L;
   static final int SETTLE_PINGS = 20;
   static final long SHAPED_TAIL_MS = 2000L;
   static final long CLIENT_HITCH_MS = 150L;
   static final long BURST_MS = 100L;
   static final long RATE_WINDOW_MS = 2000L;
   private final long[] gapAt = new long[512];
   private final float[] gapMs = new float[512];
   private final float[] sorting = new float[512];
   private int gapHead;
   private int gapCount;
   private final long[] stallFrom = new long[32];
   private final long[] stallTo = new long[32];
   private final Records$StallKind[] stallKind = new Records$StallKind[32];
   private int stallHead;
   private int stallCount;
   private long lastArrival = Long.MIN_VALUE;
   private long lastPing = Long.MIN_VALUE;
   private long lastClientTick = Long.MIN_VALUE;
   private long worldLoadAt = Long.MIN_VALUE;
   private int pingsSinceLoad;
   private double normalGapMs = 50.0;
   private boolean learned;
   private long baselineAt = Long.MIN_VALUE;
   private int pendingStall = -1;
   private int pendingPings;
   private int pendingNeed;
   private long shapedUntil = Long.MIN_VALUE;
   private long holdMs;
   private int rttMs = 300;

   public void arrival(long now, boolean ping, boolean selfHolding) {
      if (this.pendingStall >= 0 && now > this.stallTo[this.pendingStall] + 100L) {
         this.stallKind[this.pendingStall] = this.pendingPings >= this.pendingNeed ? Records$StallKind.NETWORK : Records$StallKind.SERVER;
         this.pendingStall = -1;
      }

      if (this.lastArrival != Long.MIN_VALUE && now - this.lastArrival > this.silenceMs()) {
         boolean self = selfHolding || this.shapedUntil > this.lastArrival;
         int index = this.stall(this.lastArrival, now, self ? Records$StallKind.SELF : Records$StallKind.SERVER);
         if (!self) {
            this.pendingStall = index;
            this.pendingPings = 0;
            this.pendingNeed = Math.max(3, (int)((now - this.lastArrival) / this.normalGapMs / 2.0));
         }
      }

      if (ping) {
         if (this.pendingStall >= 0) {
            this.pendingPings++;
         }

         if (this.lastPing != Long.MIN_VALUE) {
            this.gapAt[this.gapHead] = now;
            this.gapMs[this.gapHead] = (float)(now - this.lastPing);
            this.gapHead = (this.gapHead + 1) % 512;
            this.gapCount = Math.min(this.gapCount + 1, 512);
         }

         this.lastPing = now;
         this.pingsSinceLoad++;
         if (this.baselineAt == Long.MIN_VALUE || now - this.baselineAt >= 2000L) {
            this.relearn(now);
         }
      }

      this.lastArrival = Math.max(this.lastArrival, now);
   }

   public void clientTick(long now) {
      if (this.lastClientTick != Long.MIN_VALUE && now - this.lastClientTick > 150L) {
         this.stall(this.lastClientTick, now, Records$StallKind.CLIENT);
      }

      this.lastClientTick = now;
   }

   public void shaping(long now, boolean on, long holdMs) {
      if (on) {
         this.shapedUntil = now + 2000L;
         this.holdMs = Math.max(0L, holdMs);
      } else if (now >= this.shapedUntil) {
         this.holdMs = 0L;
      }
   }

   public void rtt(int ms) {
      this.rttMs = ms < 0 ? 300 : Math.min(ms, 2000);
   }

   public void worldLoad(long now) {
      this.worldLoadAt = now;
      this.pingsSinceLoad = 0;
      this.lastPing = Long.MIN_VALUE;
      this.gapCount = 0;
      this.learned = false;
      this.normalGapMs = 50.0;
      this.baselineAt = Long.MIN_VALUE;
   }

   public Records$LagState state(long at) {
      if (this.worldLoadAt != Long.MIN_VALUE && at - this.worldLoadAt >= 5000L && this.pingsSinceLoad >= 20) {
         long recoverMs = 2L * this.rttMs;

         for (int k = 0; k < this.stallCount; k++) {
            int i = Math.floorMod(this.stallHead - 1 - k, 32);
            long length = this.stallTo[i] - this.stallFrom[i];
            if (this.stallFrom[i] <= at && at < this.stallTo[i] + Math.max(1000L, length) + recoverMs) {
               return Records$LagState.RECOVERING;
            }
         }

         if (this.learned && this.pingRate(at) < 0.75 * (1000.0 / this.normalGapMs)) {
            return Records$LagState.RECOVERING;
         } else {
            return at < this.shapedUntil ? Records$LagState.SELF_SHAPED : Records$LagState.HEALTHY;
         }
      } else {
         return Records$LagState.SETTLING;
      }
   }

   public long allowance(long at, long window) {
      long allowance = this.stalledBetween(at - window, at) + 2L * this.rttMs;
      if (at < this.shapedUntil) {
         allowance += this.holdMs;
      }

      return allowance;
   }

   public long stalledBetween(long from, long to) {
      long total = 0L;

      for (int k = 0; k < this.stallCount; k++) {
         int i = Math.floorMod(this.stallHead - 1 - k, 32);
         total += Math.max(0L, Math.min(to, this.stallTo[i]) - Math.max(from, this.stallFrom[i]));
      }

      return total;
   }

   public int rttMs() {
      return this.rttMs;
   }

   public double normalGapMs() {
      return this.normalGapMs;
   }

   public boolean learned() {
      return this.learned;
   }

   public int stalls() {
      return this.stallCount;
   }

   public Records$StallKind stallKind(int k) {
      return this.stallKind[Math.floorMod(this.stallHead - 1 - k, 32)];
   }

   public double silenceMs() {
      return Math.max(150.0, 3.0 * this.normalGapMs);
   }

   private int stall(long from, long to, Records$StallKind kind) {
      int index = this.stallHead;
      this.stallFrom[index] = from;
      this.stallTo[index] = to;
      this.stallKind[index] = kind;
      this.stallHead = (this.stallHead + 1) % 32;
      this.stallCount = Math.min(this.stallCount + 1, 32);
      if (this.pendingStall == index) {
         this.pendingStall = -1;
      }

      return index;
   }

   private double pingRate(long at) {
      int count = 0;

      for (int k = 0; k < this.gapCount; k++) {
         long when = this.gapAt[Math.floorMod(this.gapHead - 1 - k, 512)];
         if (when <= at - 2000L) {
            break;
         }

         if (when <= at) {
            count++;
         }
      }

      return count * 1000.0 / 2000.0;
   }

   private void relearn(long now) {
      this.baselineAt = now;
      if (this.stalledBetween(now - 10000L, now) <= 0L) {
         int n = 0;

         for (int k = 0; k < this.gapCount; k++) {
            int i = Math.floorMod(this.gapHead - 1 - k, 512);
            if (this.gapAt[i] < now - 10000L) {
               break;
            }

            this.sorting[n++] = this.gapMs[i];
         }

         if (n >= 20) {
            Arrays.sort(this.sorting, 0, n);
            this.normalGapMs = Math.max(1.0, this.sorting[n / 2]);
            this.learned = true;
         }
      }
   }
}
