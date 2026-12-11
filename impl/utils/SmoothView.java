package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.util.Mth;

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
public final class SmoothView {
   private static final double SMOOTH_TIME = 0.06;
   private static final double CALM_SMOOTH_TIME = 0.16;
   private static final double CALM_WITHIN = 30.0;
   private static final double MAX_SPEED = 1400.0;
   private static boolean on;
   private static boolean calm;
   private static boolean seeded;
   private static float yaw;
   private static float pitch;
   private static double yawSpeed;
   private static double pitchSpeed;
   private static long last;

   private SmoothView() {
   }

   public static void set(boolean enabled) {
      if (!enabled) {
         seeded = false;
      }

      on = enabled;
   }

   public static boolean on() {
      return on;
   }

   public static void calm(boolean wanted) {
      calm = wanted;
   }

   public static void frame(float trueYaw, float truePitch) {
      long now = System.nanoTime();
      if (!seeded) {
         yaw = trueYaw;
         pitch = truePitch;
         yawSpeed = 0.0;
         pitchSpeed = 0.0;
         last = now;
         seeded = true;
      } else {
         double seconds = Math.min(0.1, (now - last) / 1.0E9);
         last = now;
         if (!(seconds <= 0.0)) {
            float yawTarget = yaw + Mth.wrapDegrees(trueYaw - yaw);
            boolean far = Math.abs(yawTarget - yaw) > 30.0 || Math.abs(truePitch - pitch) > 30.0;
            double smooth = calm && !far ? 0.16 : 0.06;
            double[] yawStep = damp(yaw, yawTarget, yawSpeed, smooth, seconds);
            double[] pitchStep = damp(pitch, truePitch, pitchSpeed, smooth, seconds);
            yaw = (float)yawStep[0];
            yawSpeed = yawStep[1];
            pitch = (float)Mth.clamp(pitchStep[0], -90.0, 90.0);
            pitchSpeed = pitchStep[1];
         }
      }
   }

   private static double[] damp(double current, double target, double speed, double smooth, double seconds) {
      double omega = 2.0 / smooth;
      double x = omega * seconds;
      double decay = 1.0 / (1.0 + x + 0.48 * x * x + 0.235 * x * x * x);
      double change = current - target;
      double most = 1400.0 * smooth;
      change = Mth.clamp(change, -most, most);
      double goal = current - change;
      double temp = (speed + omega * change) * seconds;
      double newSpeed = (speed - omega * temp) * decay;
      double out = goal + (change + temp) * decay;
      if (target - current > 0.0 == out > target) {
         out = target;
         newSpeed = (target - target) / seconds;
      }

      return new double[]{out, newSpeed};
   }

   public static float yaw() {
      return yaw;
   }

   public static float pitch() {
      return pitch;
   }
}
