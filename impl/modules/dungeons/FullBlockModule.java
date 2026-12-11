package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.core.BlockPos;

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
public class FullBlockModule extends Module {
   private static final int DEVICE_MIN_X = 56;
   private static final int DEVICE_MAX_X = 64;
   private static final int DEVICE_MIN_Y = 131;
   private static final int DEVICE_MAX_Y = 136;
   private static final int DEVICE_Z = 142;
   public static FullBlockModule I;
   private final BooleanSetting lever = this.register(
      new BooleanSetting("Lever", true).describe("Gives levers a full block hitbox so they're easier to click.")
   );
   private final BooleanSetting button = this.register(
      new BooleanSetting("Button", true).describe("Gives buttons a full block hitbox so they're easier to click.")
   );
   private final BooleanSetting ignoreDevice = this.register(
      new BooleanSetting("Ignore levers device", true).describe("Leaves the levers on the phase three lever device alone.")
   );

   public FullBlockModule() {
      super("Full Block", "Makes levers and buttons have a full hitbox", Category.DUNGEONS, -1);
      I = this;
   }

   public static boolean levers() {
      return I != null && I.isEnabled() && I.lever.get();
   }

   public static boolean buttons() {
      return I != null && I.isEnabled() && I.button.get();
   }

   public static boolean exempt(BlockPos pos) {
      return I != null && I.ignoreDevice.get() ? pos.getZ() == 142 && pos.getX() >= 56 && pos.getX() <= 64 && pos.getY() >= 131 && pos.getY() <= 136 : false;
   }
}
