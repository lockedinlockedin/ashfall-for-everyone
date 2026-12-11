package com.notmeower.client.impl.macrocheck.core;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;

@Exclude(types = {ObfuscationTypes.FLOW_OBFUSCATION, ObfuscationTypes.NUMBER_OBFUSCATION})
public final class OwnHistory {
   static final int POSITIONS = 1024;
   static final int ROTATIONS = 1024;
   static final int SLOTS = 64;
   static final int ACTS = 256;
   static final int TARGETS = 32;
   static final int LANDINGS = 8;
   static final int IMPOSED = 8;
   static final double ECHO_BLOCKS = 0.001;
   static final double ECHO_DEGREES = 0.01;
   private final double[] px = new double[1024];
   private final double[] py = new double[1024];
   private final double[] pz = new double[1024];
   private final long[] pFirst = new long[1024];
   private final boolean[] pImposed = new boolean[1024];
   private int pHead;
   private int pCount;
   private final float[] ry = new float[1024];
   private final float[] rp = new float[1024];
   private final long[] rFirst = new long[1024];
   private final boolean[] rImposed = new boolean[1024];
   private int rHead;
   private int rCount;
   private final int[] ss = new int[64];
   private final long[] sFirst = new long[64];
   private final boolean[] sImposed = new boolean[64];
   private int sHead;
   private int sCount;
   private final Records$Act[] acts = new Records$Act[256];
   private int aHead;
   private int aCount;
   private final double[] tx = new double[32];
   private final double[] ty = new double[32];
   private final double[] tz = new double[32];
   private final long[] tAt = new long[32];
   private final boolean[] tEvidence = new boolean[32];
   private int tHead;
   private int tCount;
   private final double[] lx = new double[8];
   private final double[] ly = new double[8];
   private final double[] lz = new double[8];
   private int lHead;
   private int lCount;
   private final double[] ix = new double[8];
   private final double[] iy = new double[8];
   private final double[] iz = new double[8];
   private final long[] iUntil = new long[8];
   private int iHead;
   private final float[] jy = new float[8];
   private final float[] jp = new float[8];
   private final long[] jUntil = new long[8];
   private int jHead;
   private int imposedSlot = -1;
   private long imposedSlotUntil = Long.MIN_VALUE;

   public OwnHistory() {
      Arrays.fill(this.iUntil, Long.MIN_VALUE);
      Arrays.fill(this.jUntil, Long.MIN_VALUE);
   }

   public void sentPosition(double x, double y, double z, long at) {
      boolean imposed = this.echoesPosition(x, y, z, at);
      if (this.pCount > 0) {
         int newest = back(this.pHead, 0, 1024);
         if (this.px[newest] == x && this.py[newest] == y && this.pz[newest] == z && this.pImposed[newest] == imposed) {
            return;
         }
      }

      this.px[this.pHead] = x;
      this.py[this.pHead] = y;
      this.pz[this.pHead] = z;
      this.pFirst[this.pHead] = at;
      this.pImposed[this.pHead] = imposed;
      this.pHead = (this.pHead + 1) % 1024;
      this.pCount = Math.min(this.pCount + 1, 1024);
   }

   public void sentRotation(float yaw, float pitch, long at) {
      boolean imposed = this.echoesRotation(yaw, pitch, at);
      if (this.rCount > 0) {
         int newest = back(this.rHead, 0, 1024);
         if (this.ry[newest] == yaw && this.rp[newest] == pitch && this.rImposed[newest] == imposed) {
            return;
         }
      }

      this.ry[this.rHead] = yaw;
      this.rp[this.rHead] = pitch;
      this.rFirst[this.rHead] = at;
      this.rImposed[this.rHead] = imposed;
      this.rHead = (this.rHead + 1) % 1024;
      this.rCount = Math.min(this.rCount + 1, 1024);
   }

   public void sentSlot(int slot, long at) {
      boolean imposed = slot == this.imposedSlot && at < this.imposedSlotUntil;
      if (imposed) {
         this.imposedSlot = -1;
      }

      if (this.sCount > 0) {
         int newest = back(this.sHead, 0, 64);
         if (this.ss[newest] == slot && this.sImposed[newest] == imposed) {
            return;
         }
      }

      this.ss[this.sHead] = slot;
      this.sFirst[this.sHead] = at;
      this.sImposed[this.sHead] = imposed;
      this.sHead = (this.sHead + 1) % 64;
      this.sCount = Math.min(this.sCount + 1, 64);
   }

   public void act(Records$Act act) {
      this.acts[this.aHead] = act;
      this.aHead = (this.aHead + 1) % 256;
      this.aCount = Math.min(this.aCount + 1, 256);
   }

   public void serverTarget(double x, double y, double z, long at, boolean evidence) {
      this.tx[this.tHead] = x;
      this.ty[this.tHead] = y;
      this.tz[this.tHead] = z;
      this.tAt[this.tHead] = at;
      this.tEvidence[this.tHead] = evidence;
      this.tHead = (this.tHead + 1) % 32;
      this.tCount = Math.min(this.tCount + 1, 32);
   }

   public void landing(double x, double y, double z) {
      this.lx[this.lHead] = x;
      this.ly[this.lHead] = y;
      this.lz[this.lHead] = z;
      this.lHead = (this.lHead + 1) % 8;
      this.lCount = Math.min(this.lCount + 1, 8);
   }

   public void imposePosition(double x, double y, double z, long until) {
      this.ix[this.iHead] = x;
      this.iy[this.iHead] = y;
      this.iz[this.iHead] = z;
      this.iUntil[this.iHead] = until;
      this.iHead = (this.iHead + 1) % 8;
   }

   public void imposeRotation(float yaw, float pitch, long until) {
      this.jy[this.jHead] = yaw;
      this.jp[this.jHead] = pitch;
      this.jUntil[this.jHead] = until;
      this.jHead = (this.jHead + 1) % 8;
   }

   public void imposeSlot(int slot, long until) {
      this.imposedSlot = slot;
      this.imposedSlotUntil = until;
   }

   public void clearWorld() {
      this.pCount = 0;
      this.rCount = 0;
      this.sCount = 0;
      this.tCount = 0;
      Arrays.fill(this.iUntil, Long.MIN_VALUE);
      Arrays.fill(this.jUntil, Long.MIN_VALUE);
      this.imposedSlot = -1;
   }

   public double nearestPosition(double x, double y, double z, long arrival, long window) {
      double best = Double.MAX_VALUE;
      int k0 = firstAtOrBefore(this.pFirst, this.pHead, this.pCount, 1024, arrival);
      if (k0 < 0) {
         return best;
      } else {
         long from = arrival - window;

         for (int k = k0; k < this.pCount; k++) {
            int i = back(this.pHead, k, 1024);
            if (k > k0 && this.pFirst[back(this.pHead, k - 1, 1024)] < from) {
               break;
            }

            if (!this.pImposed[i]) {
               best = Math.min(best, distance(x, y, z, this.px[i], this.py[i], this.pz[i]));
            }
         }

         return best;
      }
   }

   public boolean coasts(double x, double y, double z, long arrival, long window, double kick) {
      int k0 = firstAtOrBefore(this.pFirst, this.pHead, this.pCount, 1024, arrival);
      if (k0 < 0) {
         return false;
      } else {
         long from = arrival - window;

         for (int k = k0; k < this.pCount; k++) {
            int i = back(this.pHead, k, 1024);
            if (k > k0 && this.pFirst[back(this.pHead, k - 1, 1024)] < from) {
               break;
            }

            if (!this.pImposed[i]) {
               double step = 0.0;
               if (k + 1 < this.pCount) {
                  int older = back(this.pHead, k + 1, 1024);
                  step = distance(this.px[i], this.py[i], this.pz[i], this.px[older], this.py[older], this.pz[older]);
               }

               if (distance(x, y, z, this.px[i], this.py[i], this.pz[i]) <= Math.min(step, 1.5) + 0.1 + kick) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public double pathDistance(double x, double y, double z, long arrival, long window) {
      double best = Double.MAX_VALUE;
      int k0 = firstAtOrBefore(this.pFirst, this.pHead, this.pCount, 1024, arrival);
      if (k0 < 0) {
         return best;
      } else {
         long from = arrival - window;
         int previous = -1;

         for (int k = k0; k < this.pCount; k++) {
            int i = back(this.pHead, k, 1024);
            if (k > k0 && this.pFirst[back(this.pHead, k - 1, 1024)] < from) {
               break;
            }

            if (this.pImposed[i]) {
               previous = -1;
            } else {
               best = Math.min(
                  best,
                  previous < 0
                     ? distance(x, y, z, this.px[i], this.py[i], this.pz[i])
                     : segmentDistance(x, y, z, this.px[previous], this.py[previous], this.pz[previous], this.px[i], this.py[i], this.pz[i])
               );
               previous = i;
            }
         }

         return best;
      }
   }

   public double rotationDistance(float yaw, float pitch, boolean onYaw, boolean onPitch, long arrival, long window) {
      double best = Double.MAX_VALUE;
      int k0 = firstAtOrBefore(this.rFirst, this.rHead, this.rCount, 1024, arrival);
      if (k0 < 0) {
         return best;
      } else {
         long from = arrival - window;

         for (int k = k0; k < this.rCount; k++) {
            int i = back(this.rHead, k, 1024);
            if (k > k0 && this.rFirst[back(this.rHead, k - 1, 1024)] < from) {
               break;
            }

            if (!this.rImposed[i]) {
               double gap = Math.max(onYaw ? yawGap(yaw, this.ry[i]) : 0.0, onPitch ? Math.abs(pitch - this.rp[i]) : 0.0);
               best = Math.min(best, gap);
            }
         }

         return best;
      }
   }

   public boolean sentSlotWithin(int slot, long arrival, long window) {
      int k0 = firstAtOrBefore(this.sFirst, this.sHead, this.sCount, 64, arrival);
      if (k0 < 0) {
         return false;
      } else {
         long from = arrival - window;

         for (int k = k0; k < this.sCount; k++) {
            int i = back(this.sHead, k, 64);
            if (k > k0 && this.sFirst[back(this.sHead, k - 1, 64)] < from) {
               break;
            }

            if (!this.sImposed[i] && this.ss[i] == slot) {
               return true;
            }
         }

         return false;
      }
   }

   public int resendOf(double x, double y, double z, long arrival, long window) {
      int result = 0;

      for (int k = 0; k < this.tCount; k++) {
         int i = back(this.tHead, k, 32);
         if (this.tAt[i] < arrival - window) {
            break;
         }

         double dy = y - this.ty[i];
         if (Math.abs(x - this.tx[i]) <= 0.001 && Math.abs(z - this.tz[i]) <= 0.001 && (Math.abs(dy) <= 0.06 || Math.abs(dy - 1.05) <= 0.06)) {
            if (this.tEvidence[i]) {
               return 2;
            }

            result = 1;
         }
      }

      return result;
   }

   public double headingGap(double x, double y, double z, double eye, float yaw, float pitch, long from, long to, double reach) {
      double best = Double.MAX_VALUE;
      double[] heading = direction(yaw, pitch);
      int k0 = firstAtOrBefore(this.pFirst, this.pHead, this.pCount, 1024, to);
      if (k0 < 0) {
         return best;
      } else {
         for (int k = k0; k < this.pCount; k++) {
            int i = back(this.pHead, k, 1024);
            if (k > k0 && this.pFirst[back(this.pHead, k - 1, 1024)] < from) {
               break;
            }

            if (!this.pImposed[i]) {
               double vx = x - this.px[i];
               double vy = y - (this.py[i] + eye);
               double vz = z - this.pz[i];
               double length = Math.sqrt(vx * vx + vy * vy + vz * vz);
               if (!(length < 1.0E-6) && !(length > reach)) {
                  double cos = (vx * heading[0] + vy * heading[1] + vz * heading[2]) / length;
                  best = Math.min(best, Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, cos)))));
               }
            }
         }

         return best;
      }
   }

   public boolean onRay(double x, double y, double z, float yaw, float pitch, long from, long to, double maxAlong, double maxOff, double maxBehind) {
      double[] heading = direction(yaw, pitch);
      int k0 = firstAtOrBefore(this.pFirst, this.pHead, this.pCount, 1024, to);
      if (k0 < 0) {
         return false;
      } else {
         for (int k = k0; k < this.pCount; k++) {
            int i = back(this.pHead, k, 1024);
            if (k > k0 && this.pFirst[back(this.pHead, k - 1, 1024)] < from) {
               break;
            }

            if (!this.pImposed[i]) {
               double vx = x - this.px[i];
               double vy = y - this.py[i];
               double vz = z - this.pz[i];
               double along = vx * heading[0] + vy * heading[1] + vz * heading[2];
               double ox = vx - along * heading[0];
               double oy = vy - along * heading[1];
               double oz = vz - along * heading[2];
               if (along >= -maxBehind && along <= maxAlong && Math.sqrt(ox * ox + oy * oy + oz * oz) <= maxOff) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public boolean wasLanding(double x, double y, double z) {
      for (int k = 0; k < this.lCount; k++) {
         int i = back(this.lHead, k, 8);
         if (distance(x, y, z, this.lx[i], this.ly[i], this.lz[i]) <= 0.03) {
            return true;
         }
      }

      return false;
   }

   public OwnHistory.Snapshot snapshot(long arrival) {
      int p = firstAtOrBefore(this.pFirst, this.pHead, this.pCount, 1024, arrival);
      int r = firstAtOrBefore(this.rFirst, this.rHead, this.rCount, 1024, arrival);
      int s = firstAtOrBefore(this.sFirst, this.sHead, this.sCount, 64, arrival);
      int pi = p < 0 ? 0 : back(this.pHead, p, 1024);
      int ri = r < 0 ? 0 : back(this.rHead, r, 1024);
      return new OwnHistory.Snapshot(
         p >= 0, this.px[pi], this.py[pi], this.pz[pi], r >= 0, this.ry[ri], this.rp[ri], s < 0 ? -1 : this.ss[back(this.sHead, s, 64)]
      );
   }

   public int acts() {
      return this.aCount;
   }

   public Records$Act act(int k) {
      return this.acts[back(this.aHead, k, 256)];
   }

   public int positions() {
      return this.pCount;
   }

   public static double yawGap(double a, double b) {
      return Math.abs(wrap(a - b));
   }

   public static double wrap(double degrees) {
      double wrapped = degrees % 360.0;
      if (wrapped >= 180.0) {
         wrapped -= 360.0;
      }

      if (wrapped < -180.0) {
         wrapped += 360.0;
      }

      return wrapped;
   }

   static double[] direction(float yaw, float pitch) {
      double y = Math.toRadians(yaw);
      double p = Math.toRadians(pitch);
      return new double[]{-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
   }

   static double distance(double ax, double ay, double az, double bx, double by, double bz) {
      double dx = ax - bx;
      double dy = ay - by;
      double dz = az - bz;
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   static double segmentDistance(double x, double y, double z, double ax, double ay, double az, double bx, double by, double bz) {
      double sx = bx - ax;
      double sy = by - ay;
      double sz = bz - az;
      double length = sx * sx + sy * sy + sz * sz;
      double t = length == 0.0 ? 0.0 : ((x - ax) * sx + (y - ay) * sy + (z - az) * sz) / length;
      t = Math.max(0.0, Math.min(1.0, t));
      return distance(x, y, z, ax + sx * t, ay + sy * t, az + sz * t);
   }

   private boolean echoesPosition(double x, double y, double z, long at) {
      for (int i = 0; i < 8; i++) {
         if (this.iUntil[i] > at && Math.abs(x - this.ix[i]) <= 0.001 && Math.abs(y - this.iy[i]) <= 0.001 && Math.abs(z - this.iz[i]) <= 0.001) {
            return true;
         }
      }

      return false;
   }

   private boolean echoesRotation(float yaw, float pitch, long at) {
      for (int i = 0; i < 8; i++) {
         if (this.jUntil[i] > at && yawGap(yaw, this.jy[i]) <= 0.01 && Math.abs(pitch - this.jp[i]) <= 0.01) {
            return true;
         }
      }

      return false;
   }

   private static int firstAtOrBefore(long[] first, int head, int count, int size, long arrival) {
      for (int k = 0; k < count; k++) {
         if (first[back(head, k, size)] <= arrival) {
            return k;
         }
      }

      return -1;
   }

   private static int back(int head, int k, int size) {
      return Math.floorMod(head - 1 - k, size);
   }

   public record Snapshot(boolean hasPosition, double x, double y, double z, boolean hasRotation, float yaw, float pitch, int slot) {
   }
}
