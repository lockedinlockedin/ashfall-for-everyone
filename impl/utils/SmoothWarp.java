package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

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
public final class SmoothWarp {
   private static final long DURATION_MS = 200L;
   private static final double MAX_DISTANCE = 70.0;
   private static double offsetX;
   private static double offsetY;
   private static double offsetZ;
   private static long startedAt;

   private SmoothWarp() {
   }

   public static void landed(LocalPlayer self, double fromX, double fromY, double fromZ, boolean smooth) {
      double dx = fromX - self.getX();
      double dy = fromY - self.getY();
      double dz = fromZ - self.getZ();
      if (smooth && !(Math.sqrt(dx * dx + dy * dy + dz * dz) > 70.0)) {
         double left = remaining();
         offsetX = offsetX * left + dx;
         offsetY = offsetY * left + dy;
         offsetZ = offsetZ * left + dz;
         startedAt = System.currentTimeMillis();
      } else {
         startedAt = 0L;
      }
   }

   public static Vec3 offset() {
      double left = remaining();
      return left <= 0.0 ? Vec3.ZERO : new Vec3(offsetX * left, offsetY * left, offsetZ * left);
   }

   private static double remaining() {
      if (startedAt == 0L) {
         return 0.0;
      } else {
         double t = (System.currentTimeMillis() - startedAt) / 200.0;
         if (t >= 1.0) {
            startedAt = 0L;
            return 0.0;
         } else {
            double eased = t * t * (3.0 - 2.0 * t);
            return 1.0 - eased;
         }
      }
   }
}
