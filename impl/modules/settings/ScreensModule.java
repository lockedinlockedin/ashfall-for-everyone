package com.notmeower.client.impl.modules.settings;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.function.Function;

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
public class ScreensModule extends Module {
   public static ScreensModule I;
   public BooleanSetting mainMenu = this.register(new BooleanSetting("Main Menu", true).describe("Replaces the title screen with the client's own."));
   public BooleanSetting singleplayer = this.register(new BooleanSetting("Singleplayer", true).describe("Replaces the world list."));
   public BooleanSetting multiplayer = this.register(new BooleanSetting("Multiplayer", true).describe("Replaces the server list."));
   public BooleanSetting settings = this.register(new BooleanSetting("Settings", true).describe("Replaces the options screen."));
   public BooleanSetting optionPages = this.register(
      new BooleanSetting("Option Pages", true).describe("Replaces the pages under options, like video and controls.")
   );
   public BooleanSetting skin = this.register(new BooleanSetting("Skin", true).describe("Replaces the skin customisation screen."));

   public ScreensModule() {
      super("Custom Screens", "Pick which vanilla menus AshFall replaces", Category.SETTINGS, -1, false, true);
      I = this;
   }

   public static boolean on(Function<ScreensModule, BooleanSetting> pick) {
      return I == null || ((BooleanSetting)pick.apply(I)).get();
   }
}
