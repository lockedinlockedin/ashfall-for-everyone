package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.post.PostProcessing;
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
public class PostProcessingModule extends Module {
   private static PostProcessingModule instance;
   private final NumberSetting iterations = this.register(
      new NumberSetting("Blur Iterations", 2.0, 1.0, 8.0, 1.0).describe("How far the blur spreads. Raising it barely costs FPS.")
   );
   private final NumberSetting offset = this.register(new NumberSetting("Blur Offset", 3.0, 1.0, 10.0, 0.5).describe("Fine-tunes how far the blur spreads."));
   private final ModeSetting hudRefresh = this.register(
      new ModeSetting("HUD refresh", "120 Hz", "Unlimited", "240 Hz", "144 Hz", "120 Hz", "60 Hz", "30 Hz")
         .describe("How many times a second the HUD redraws. Lower helps FPS.")
   );
   private final BooleanSetting hudOnTicks = this.register(
      new BooleanSetting("HUD redraws on ticks", true).describe("Only redraws the HUD when something on it changes. Off always uses the refresh rate.")
   );

   public PostProcessingModule() {
      super("Post Processing", "Controls different post processing effects for client elements", Category.RENDER, -1, false, true);
      instance = this;
      this.setEnabledSilent(true);
   }

   public static void refresh() {
      PostProcessingModule module = instance;
      if (module == null) {
         PostProcessing.configure(false, 2, 3.0F);
      } else {
         PostProcessing.configure(module.isEnabled(), (int)module.iterations.get(), (float)module.offset.get());
         SkijaRenderer.configureHudRefresh(module.hudRefreshHz());
         SkijaRenderer.configureHudOnTicks(module.hudOnTicks.get());
      }
   }

   private float hudRefreshHz() {
      String mode = this.hudRefresh.get();
      if (mode.equals("Unlimited")) {
         return 0.0F;
      } else {
         int space = mode.indexOf(32);

         try {
            return Float.parseFloat(space < 0 ? mode : mode.substring(0, space));
         } catch (NumberFormatException var4) {
            return 0.0F;
         }
      }
   }
}
