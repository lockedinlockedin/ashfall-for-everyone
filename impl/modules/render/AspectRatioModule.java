package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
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
public class AspectRatioModule extends Module {
   public static AspectRatioModule I;
   private NumberSetting ratio = this.register(
      new NumberSetting("Ratio", 1.78, 0.5, 5.0, 0.01).describe("The shape of the picture. 1.78 is 16:9, 1.33 is 4:3.")
   );

   public AspectRatioModule() {
      super("Aspect Ratio", "Allows you to modify the aspect ratio of your game making it feel stretched", Category.RENDER, -1, false, true);
      I = this;
   }

   public static boolean active() {
      return I != null && I.isEnabled();
   }

   public static float widthFor(float height) {
      return height * (float)I.ratio.get();
   }

   public static float aspect(float windowAspect) {
      return active() ? (float)I.ratio.get() : windowAspect;
   }
}
