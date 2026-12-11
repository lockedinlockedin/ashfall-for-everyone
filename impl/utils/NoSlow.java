package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.player.LocalPlayer;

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
public final class NoSlow {
   private static NoSlow.Lift wanted = NoSlow.Lift.NONE;
   private static int wantedTick = Integer.MIN_VALUE;
   private static LocalPlayer wantedFor;
   private static int decidedTick = Integer.MIN_VALUE;
   private static LocalPlayer decidedFor;
   private static boolean decision;
   private static boolean lastLifted;
   private static int owedVanilla;

   private NoSlow() {
   }

   public static void request(LocalPlayer player, NoSlow.Lift lift) {
      if (player != null && lift != null) {
         wanted = lift;
         wantedTick = player.tickCount;
         wantedFor = player;
      }
   }

   public static boolean lifted(LocalPlayer player) {
      if (player == null) {
         return false;
      } else if (decidedTick == player.tickCount && decidedFor == player) {
         return decision;
      } else {
         decidedTick = player.tickCount;
         decidedFor = player;
         decision = decide(player);
         return decision;
      }
   }

   private static boolean decide(LocalPlayer player) {
      boolean asked = wantedTick == player.tickCount && wantedFor == player && wanted != NoSlow.Lift.NONE;
      if (!player.isUsingItem()) {
         return false;
      } else if (!asked) {
         lastLifted = false;
         return false;
      } else if (wanted == NoSlow.Lift.FULL) {
         lastLifted = true;
         return true;
      } else if (owedVanilla > 0) {
         owedVanilla--;
         lastLifted = false;
         return false;
      } else {
         lastLifted = !lastLifted;
         return lastLifted;
      }
   }

   public static float speedMultiplier(LocalPlayer player, float vanilla) {
      return lifted(player) ? 1.0F : vanilla;
   }

   public static boolean slowsSprint(LocalPlayer player, boolean vanilla) {
      return vanilla && !lifted(player);
   }

   public static void teleported() {
      owedVanilla = 2;
   }

   public static void useFlagEchoed() {
      owedVanilla = 2;
   }

   public static void reset() {
      wanted = NoSlow.Lift.NONE;
      wantedTick = Integer.MIN_VALUE;
      wantedFor = null;
      decidedTick = Integer.MIN_VALUE;
      decidedFor = null;
      decision = false;
      lastLifted = false;
      owedVanilla = 0;
   }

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
   public static enum Lift {
      NONE,
      ALTERNATE,
      FULL;
   }
}
