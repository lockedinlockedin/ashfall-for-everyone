package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.utils.LocationUtils;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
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
public class SpeedMineModule extends Module {
   private static SpeedMineModule instance;
   private final NumberSetting progress = this.register(
      new NumberSetting("Progress", 75.0, 70.0, 100.0, 1.0, "%").describe("How far through a block you break it. Lower breaks sooner; 100 is normal.")
   );
   private final NumberSetting rebreakDelay = this.register(
      new NumberSetting("Rebreak Delay", 5.0, 0.0, 5.0, 1.0, "t")
         .describe("How long to wait before starting the next block. Lower chains blocks faster and is the part most likely to be noticed.")
   );

   public SpeedMineModule() {
      super("Speed Mine", "Breaks blocks before they are fully mined", Category.MISC, -1);
      instance = this;
      this.tag("bed wars", "sky wars", "fast break", "mining");
   }

   public static float scale(float perTick) {
      SpeedMineModule self = instance;
      return self != null && self.isEnabled() && !(perTick <= 0.0F) && !LocationUtils.inSkyblock() ? (float)(perTick / (self.progress.get() / 100.0)) : perTick;
   }

   public static int rebreakDelay() {
      SpeedMineModule self = instance;
      LocalPlayer player = Minecraft.getInstance().player;
      return self != null && self.isEnabled() && !LocationUtils.inSkyblock() && player != null && !player.getAbilities().instabuild
         ? (int)Math.round(self.rebreakDelay.get())
         : 5;
   }
}
