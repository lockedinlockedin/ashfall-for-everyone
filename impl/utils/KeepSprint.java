package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.modules.movement.KeepSprintModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;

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
public final class KeepSprint {
   private KeepSprint() {
   }

   public static boolean engaged() {
      KeepSprintModule module = KeepSprintModule.I;
      return module != null && module.isEnabled() && inCombat();
   }

   public static boolean inCombat() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         return false;
      } else {
         return minecraft.options != null && minecraft.options.keyAttack.isDown() ? true : Auras.engaged();
      }
   }

   public static float maxCurve() {
      KeepSprintModule module = KeepSprintModule.I;
      return module == null ? 30.0F : module.maxCurve();
   }
}
