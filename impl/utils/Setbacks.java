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
public final class Setbacks {
   public static long lastEngagedMs;
   public static int total;
   public static int corrections;
   public static int flags;
   public static long lastFlagMs;
   public static double lastDist;

   private Setbacks() {
   }

   public static void record(double horizontalDistance) {
      total++;
      lastDist = horizontalDistance;
      long now = System.currentTimeMillis();
      if (horizontalDistance < 5.0) {
         corrections++;
         if (now - lastEngagedMs < 500L) {
            flags++;
            lastFlagMs = now;
         }
      }
   }

   public static long agoMs() {
      return lastFlagMs == 0L ? -1L : System.currentTimeMillis() - lastFlagMs;
   }

   public static void reset() {
      total = 0;
      corrections = 0;
      flags = 0;
      lastFlagMs = 0L;
      lastDist = 0.0;
   }
}
