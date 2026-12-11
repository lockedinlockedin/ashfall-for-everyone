package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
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
public final class ShowRotationsModule extends Module {
   public static ShowRotationsModule I;

   public ShowRotationsModule() {
      super("Show Rotations", "Module that either shows or hides where the client actually rotates server side", Category.RENDER, -1, true, false);
      I = this;
      this.setEnabledSilent(true);
   }

   public static boolean shown() {
      return I == null || I.isEnabled();
   }
}
