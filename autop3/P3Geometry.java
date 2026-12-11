package com.notmeower.client.autop3;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
public final class P3Geometry {
   private static final double PACKET_JUMP = 2.0;
   private static final double PHYSICS_CEILING = 6.0;

   private P3Geometry() {
   }

   public static boolean pointInCylinder(double px, double py, double pz, double cx, double cy, double cz, double radius, double height) {
      double dx = px - cx;
      double dz = pz - cz;
      return dx * dx + dz * dz > radius * radius ? false : py <= cy + height && cy - height <= py;
   }

   public static boolean segmentIntersectsCylinder(
      double x1, double y1, double z1, double x2, double y2, double z2, double cx, double cy, double cz, double radius, double height
   ) {
      double dx = x2 - x1;
      double dy = y2 - y1;
      double dz = z2 - z1;
      double low = 0.0;
      double high = 1.0;
      double bottom = cy - height;
      double top = cy + height;
      if (dy == 0.0) {
         if (y1 < bottom || y1 > top) {
            return false;
         }
      } else {
         double enter = (bottom - y1) / dy;
         double exit = (top - y1) / dy;
         if (enter > exit) {
            double swap = enter;
            enter = exit;
            exit = swap;
         }

         low = Math.max(low, enter);
         high = Math.min(high, exit);
         if (low > high) {
            return false;
         }
      }

      double fx = x1 - cx;
      double fz = z1 - cz;
      double a = dx * dx + dz * dz;
      double t = a == 0.0 ? low : -(fx * dx + fz * dz) / a;
      t = Math.max(low, Math.min(high, t));
      double px = fx + t * dx;
      double pz = fz + t * dz;
      return px * px + pz * pz <= radius * radius;
   }

   public static boolean pointInBox(double px, double py, double pz, double cx, double cy, double cz, double radius, double height) {
      return px >= cx - radius && px <= cx + radius && pz >= cz - radius && pz <= cz + radius && py >= cy - height && py <= cy + height;
   }

   public static boolean segmentIntersectsBox(
      double x1, double y1, double z1, double x2, double y2, double z2, double cx, double cy, double cz, double radius, double height
   ) {
      double lowT = 0.0;
      double highT = 1.0;
      double[][] axes = new double[][]{
         {x1, x2 - x1, cx - radius, cx + radius}, {y1, y2 - y1, cy - height, cy + height}, {z1, z2 - z1, cz - radius, cz + radius}
      };

      for (double[] axis : axes) {
         double start = axis[0];
         double delta = axis[1];
         double min = axis[2];
         double max = axis[3];
         if (delta == 0.0) {
            if (start < min || start > max) {
               return false;
            }
         } else {
            double enter = (min - start) / delta;
            double exit = (max - start) / delta;
            if (enter > exit) {
               double swap = enter;
               enter = exit;
               exit = swap;
            }

            lowT = Math.max(lowT, enter);
            highT = Math.min(highT, exit);
            if (lowT > highT) {
               return false;
            }
         }
      }

      return true;
   }

   public static double pastCentre(double px, double pz, double cx, double cz, double stepX, double stepZ) {
      double length = Math.hypot(stepX, stepZ);
      return length < 1.0E-6 ? 0.0 : ((px - cx) * stepX + (pz - cz) * stepZ) / length;
   }

   public static boolean discontinuous(double stepLength, boolean sawPositionPacket) {
      return stepLength > (sawPositionPacket ? 2.0 : 6.0);
   }

   public static boolean crossed(
      double lastX, double lastY, double lastZ, double x, double y, double z, double cx, double cy, double cz, double radius, double height
   ) {
      return segmentIntersectsCylinder(lastX, lastY, lastZ, x, y, z, cx, cy, cz, radius, height) || pointInCylinder(x, y, z, cx, cy, cz, radius, height);
   }
}
