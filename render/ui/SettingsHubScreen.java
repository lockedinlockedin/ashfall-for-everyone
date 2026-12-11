package com.notmeower.client.render.ui;

import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.impl.modules.settings.ScreensModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.ui.SettingsHubScreen.Entry;
import com.notmeower.client.render.ui.menu.ListLayout;
import com.notmeower.client.render.ui.menu.ListScreen;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
import com.notmeower.client.render.ui.menu.OptionRow;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class SettingsHubScreen extends ListScreen {
   private final List<Entry> entries = new ArrayList();

   public SettingsHubScreen(Screen parent) {
      super("Settings", parent);
      Minecraft minecraft = Minecraft.getInstance();
      Options options = minecraft.options;
      this.add(
         "Video",
         "Render distance, framerate, graphics quality",
         () -> this.list(
            "Video",
            () -> List.of(
               options.graphicsPreset(),
               options.renderDistance(),
               options.simulationDistance(),
               options.framerateLimit(),
               options.inactivityFpsLimit(),
               options.enableVsync(),
               options.guiScale(),
               options.fullscreen(),
               options.gamma(),
               options.biomeBlendRadius(),
               options.cloudStatus(),
               options.cloudRange(),
               options.ambientOcclusion(),
               options.particles(),
               options.mipmapLevels(),
               options.entityShadows(),
               options.entityDistanceScaling(),
               options.menuBackgroundBlurriness(),
               options.cutoutLeaves(),
               options.improvedTransparency(),
               options.textureFiltering(),
               options.weatherRadius(),
               options.vignette(),
               options.bobView(),
               options.screenEffectScale(),
               options.fovEffectScale(),
               options.fov()
            ),
            () -> new VideoSettingsScreen(this, minecraft, options)
         )
      );
      this.add(
         "Controls",
         "Sensitivity, toggles and invert",
         () -> this.list(
            "Controls",
            () -> List.of(
               options.sensitivity(),
               options.invertMouseY(),
               options.discreteMouseScroll(),
               options.mouseWheelSensitivity(),
               options.rawMouseInput(),
               options.autoJump(),
               options.toggleCrouch(),
               options.toggleSprint(),
               options.operatorItemsTab(),
               options.mainHand(),
               options.attackIndicator()
            ),
            () -> new ControlsScreen(this, options)
         )
      );
      this.add("Key binds", "Every bound key, including this client's", () -> minecraft.setScreen(new KeyBindsScreen(this, options)));
      this.add("Sound", "Volumes and audio device", () -> this.list("Sound", () -> {
         List<OptionInstance<?>> sound = new ArrayList();

         for (SoundSource source : SoundSource.values()) {
            sound.add(options.getSoundSourceOptionInstance(source));
         }

         sound.add(options.showSubtitles());
         sound.add(options.directionalAudio());
         sound.add(options.notificationDisplayTime());
         return sound;
      }, () -> new SoundOptionsScreen(this, options)));
      this.add(
         "Chat",
         "Visibility, scale, opacity and delay",
         () -> this.list(
            "Chat",
            () -> List.of(
               options.chatVisibility(),
               options.chatOpacity(),
               options.chatScale(),
               options.chatWidth(),
               options.chatHeightFocused(),
               options.chatHeightUnfocused(),
               options.chatLineSpacing(),
               options.chatDelay(),
               options.textBackgroundOpacity(),
               options.backgroundForChatOnly(),
               options.chatColors(),
               options.chatLinks(),
               options.chatLinksPrompt(),
               options.reducedDebugInfo(),
               options.autoSuggestions(),
               options.hideMatchedNames()
            ),
            () -> new ChatOptionsScreen(this, options)
         )
      );
      this.add(
         "Accessibility",
         "Contrast, narrator and motion",
         () -> this.list(
            "Accessibility",
            () -> List.of(
               options.highContrast(),
               options.highContrastBlockOutline(),
               options.narratorHotkey(),
               options.damageTiltStrength(),
               options.glintSpeed(),
               options.glintStrength(),
               options.hideLightningFlash(),
               options.hideSplashTexts(),
               options.darkMojangStudiosBackground(),
               options.panoramaSpeed(),
               options.rotateWithMinecart()
            ),
            () -> new AccessibilityOptionsScreen(this, options)
         )
      );
      this.add("Skin", "Which layers of your skin show", () -> minecraft.setScreen(new SkinPartsScreen(this)));
      this.add("Language", "Game language", () -> minecraft.setScreen(new LanguageSelectScreen(this, options, minecraft.getLanguageManager())));
      this.add(
         "Resource packs",
         "Enabled packs and their order",
         () -> minecraft.setScreen(new PackSelectionScreen(minecraft.getResourcePackRepository(), repository -> {
            minecraft.options.updateResourcePacks(repository);
            minecraft.setScreen(this);
         }, minecraft.getResourcePackDirectory(), Component.literal("Resource packs")))
      );
   }

   private void add(String name, String blurb, Runnable open) {
      this.entries.add(new Entry(name, blurb, open));
   }

   private void list(String heading, Supplier<List<OptionInstance<?>>> options, Supplier<Screen> vanilla) {
      Minecraft.getInstance().setScreen(new GameOptionsScreen(this, heading, (List)options.get(), vanilla));
   }

   @Override
   protected String heading() {
      return "Settings";
   }

   @Override
   protected float rowHeight() {
      return 82.0F;
   }

   @Override
   protected int rowCount() {
      return this.entries.size();
   }

   @Override
   protected String emptyMessage() {
      return "";
   }

   @Override
   protected boolean selectable() {
      return false;
   }

   @Override
   protected void drawRow(ListLayout layout, int index, float x, float y, float width, float height, boolean hovered, boolean isSelected) {
      Entry entry = (Entry)this.entries.get(index);
      float unit = layout.unit();
      OptionRow.plate(layout, x, y, width, height, hovered);
      float chevron = 20.0F * unit;
      float textX = x + 20.0F * unit;
      float room = width - 20.0F * unit - 20.0F * unit - chevron;
      float nameSize = MenuLayout.textStep(14.0F * unit);
      float blurbSize = MenuLayout.textStep(11.0F * unit);
      float nameLine = 18.0F * unit;
      float blurbLine = 14.0F * unit;
      float top = y + (height - (nameLine + 3.0F * unit + blurbLine)) * 0.5F;
      SkijaRenderer.pushScissor(x, y, width, height);
      SkijaRenderer.textFace(MenuText.fit(entry.name(), room, nameSize), textX, MenuText.centredY(top, nameLine, nameSize), nameSize, -1184277, MenuText.face());
      OptionRow.blurb(layout, entry.blurb(), textX, MenuText.centredY(top + nameLine + 3.0F * unit, blurbLine, blurbSize), room);
      SkijaRenderer.popScissor();
      OptionRow.chevron(layout, x + width - 20.0F * unit - chevron * 0.5F, y + height * 0.5F, hovered);
   }

   @Override
   protected void onRowPressed(int index, boolean doubleClick, double mouseX, double mouseY) {
      this.onActivate(index);
   }

   @Override
   protected void onActivate(int index) {
      if (index >= 0 && index < this.entries.size()) {
         ((Entry)this.entries.get(index)).open().run();
      }
   }

   @Override
   protected Screen vanillaFallback() {
      return new OptionsScreen(this.parent, Minecraft.getInstance().options, false);
   }

   @Override
   protected BooleanSetting vanillaToggle() {
      return ScreensModule.I == null ? null : ScreensModule.I.settings;
   }
}
