package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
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
public class JumpResetModule extends Module {
   public static JumpResetModule I;
   private final NumberSetting chance = this.register(
      new NumberSetting("Chance", 85.0, 1.0, 100.0, 1.0, "%").describe("How often it takes the jump. Below a hundred it skips some, the way a person does.")
   );
   private final BooleanSetting inCombatOnly = this.register(
      new BooleanSetting("In Combat Only", true).describe("Only jumps while you are attacking or an aura is fighting, not when a mob catches you walking.")
   );
   private final BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());

   public JumpResetModule() {
      super("Jump Reset", "Jumps as a hit lands so you get knocked back less", Category.COMBAT, -1);
      I = this;
      this.tag("bed wars", "sky wars");
   }

   public double chance() {
      return this.chance.get();
   }

   public boolean inCombatOnly() {
      return this.inCombatOnly.get();
   }

   public boolean debug() {
      return this.debug.get();
   }
}
