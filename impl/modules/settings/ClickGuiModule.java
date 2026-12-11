package com.notmeower.client.impl.modules.settings;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.gui.ashfall.AshTheme;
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
public class ClickGuiModule extends Module {
   public static ClickGuiModule I;
   public KeybindSetting openKey = this.register(new KeybindSetting("Open Key", 344).describe("The key that opens and closes this menu."));
   public ModeSetting theme = this.register(
      new ModeSetting("Theme", AshTheme.ASH.label(), AshTheme.allLabels()).shownOptions(AshTheme::labels).describe("Which colour theme the menu uses.")
   );
   public KeybindSetting panicKey = this.register(new KeybindSetting("Panic Key", 261).describe("Switches every module off at once."));
   public StringSetting commandPrefix = this.register(
      new StringSetting("Prefix", ".").describe("The character that starts a command in chat. The comma always works too.")
   );
   public NumberSetting scale = this.register(
      new NumberSetting("Scale", 100.0, 50.0, 150.0, 5.0, "%").describe("How big this menu is drawn. Minecraft's GUI scale doesn't change it.")
   );
   public BooleanSetting backgroundBlur = this.register(new BooleanSetting("Background Blur", true).describe("Blurs the game behind this menu."));
   public BooleanSetting indicatorLine = this.register(
      new BooleanSetting("Indicator Line", true).describe("Shows a coloured bar beside the category you're on.")
   );
   public BooleanSetting changedDots = this.register(
      new BooleanSetting("Changed Dots", true).describe("Shows a dot beside every setting you've changed from its default.")
   );
   public BooleanSetting moduleTips = this.register(
      new BooleanSetting("Module Descriptions", true).describe("Shows what a module does when you hover over it.")
   );
   public BooleanSetting settingTips = this.register(
      new BooleanSetting("Setting Descriptions", true).describe("Shows what a setting does when you hover over it.")
   );
   public BooleanSetting rememberCategory = this.register(
      new BooleanSetting("Remember Category", true).describe("Reopens the menu where you left it, with the same page, scroll and open settings.")
   );
   public StringSetting lastPage = this.register(new StringSetting("Last Page", ""));
   public BooleanSetting reducedMotion = this.register(
      new BooleanSetting("Reduced Motion", false).describe("Shortens animations and stops the drifting particles.")
   );
   public BooleanSetting toggleToasts = this.register(
      new BooleanSetting("Toggle Toasts", true).describe("Shows a small pop-up when you turn a module on or off.")
   );
   public StringSetting unlocked = this.register(new StringSetting("Unlocked", ""));
   public StringSetting unlocksOff = this.register(new StringSetting("Unlocks Off", ""));
   public StringSetting seenUpdate = this.register(new StringSetting("Seen Update", ""));

   public ClickGuiModule() {
      super("ClickGui", "How this menu looks and what opens it", Category.SETTINGS, -1);
      I = this;
      this.rememberCategory.label("Remember Place");
      this.lastPage.visibleWhen(() -> false);
      this.unlocked.visibleWhen(() -> false);
      this.unlocksOff.visibleWhen(() -> false);
      this.seenUpdate.visibleWhen(() -> false);
      this.lastPage.internal();
      this.unlocked.internal();
      this.unlocksOff.internal();
      this.seenUpdate.internal();
   }

   public boolean closesMenu(int key) {
      return key == this.openKey.get();
   }
}
