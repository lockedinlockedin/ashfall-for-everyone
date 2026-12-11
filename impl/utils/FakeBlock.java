package com.notmeower.client.impl.utils;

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
public final class FakeBlock {
   private static final double POSE_RATE = 26.0;
   private static double pose;
   private static long lastNanos;
   private static Object selfState;

   private FakeBlock() {
   }

   public static void tick(boolean wanted, boolean paused) {
      long now = System.nanoTime();
      double elapsed = lastNanos == 0L ? 0.0 : (now - lastNanos) / 1.0E9;
      lastNanos = now;
      if (!paused) {
         double target = wanted ? 1.0 : 0.0;
         elapsed = Math.min(elapsed, 0.25);
         pose = pose + (target - pose) * (1.0 - Math.exp(-26.0 * elapsed));
         if (Math.abs(target - pose) < 0.001) {
            pose = target;
         }
      }
   }

   public static boolean posing() {
      return pose > 0.001;
   }

   public static float amount() {
      return (float)pose;
   }

   public static void markSelf(Object state) {
      selfState = state;
   }

   public static boolean isSelf(Object state) {
      return state != null && state == selfState;
   }

   public static void reset() {
      pose = 0.0;
      lastNanos = 0L;
   }
}
