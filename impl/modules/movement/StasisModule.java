package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.impl.utils.StasisHold;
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
public class StasisModule extends Module {
   public static StasisModule I;

   public StasisModule() {
      super("Stasis", "Freezes you in place and holds previous knockback until released", Category.MOVEMENT, -1);
      I = this;
   }

   @Override
   public void toggle() {
      StasisHold.keepMarkersOff();
      if (!this.isEnabled() && StasisHold.held()) {
         StasisHold.release();
      } else {
         super.toggle();
      }
   }

   @Override
   protected void onEnable() {
      StasisHold.watch(() -> this.setEnabled(false));
      StasisHold.engage();
   }

   @Override
   protected void onDisable() {
      StasisHold.watch(null);
      StasisHold.release();
   }
}
