package com.notmeower.client.autoroute;

import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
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
public final class Settle {
   private static final int MIN_TICKS = 8;
   private static final int MAX_TICKS = 60;
   private static int held;
   private static boolean armed;
   private static boolean awaitingStandUp;

   private Settle() {
   }

   public static void begin() {
      armed = true;
      held = 0;
      awaitingStandUp = false;
   }

   public static void endOfChain() {
      begin();
      awaitingStandUp = true;
      EtherwarpHandler.standUpNow();
   }

   public static void clear() {
      armed = false;
      held = 0;
      awaitingStandUp = false;
   }

   public static boolean holding() {
      return armed;
   }

   public static void tick() {
      if (armed) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            Vec3 motion = self.getDeltaMovement();
            self.setDeltaMovement(0.0, motion.y, 0.0);
            self.setSprinting(false);
         }

         held++;
         if (held >= 8 && (!awaitingStandUp || !EtherwarpHandler.shifted() || held >= 60)) {
            clear();
         }
      }
   }

   public static Input inputOverride(Input input) {
      return !armed ? null : new Input(false, false, false, false, false, input.shift(), false);
   }
}
