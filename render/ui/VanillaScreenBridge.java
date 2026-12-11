package com.notmeower.client.render.ui;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.impl.modules.settings.ScreensModule;
import com.notmeower.client.impl.utils.ClientIdentity;
import com.notmeower.client.render.ui.VanillaScreenBridge.Restore;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;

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
public final class VanillaScreenBridge {
   private VanillaScreenBridge() {
   }

   public static Screen replacement(Screen screen) {
      if (AshFallMenuScreen.inGametest()) {
         return screen;
      } else if (screen instanceof JoinMultiplayerScreen && ScreensModule.on(m -> m.multiplayer)) {
         return new ServerListScreen(new TitleScreen());
      } else {
         return (Screen)(screen instanceof SelectWorldScreen && ScreensModule.on(m -> m.singleplayer) ? new WorldSelectScreen(new TitleScreen()) : screen);
      }
   }

   public static void register() {
      ScreenEvents.AFTER_INIT.register((AfterInit)(client, screen, scaledWidth, scaledHeight) -> {
         Restore restore = restoreFor(screen);
         if (restore != null && !restore.setting().get()) {
            Button button = Button.builder(Component.literal(ClientIdentity.name()), ignored -> {
               restore.setting().setValue(true);
               AshFallClient.config.save();
               client.setScreen((Screen)restore.custom().get());
            }).bounds(scaledWidth - 82, 6, 76, 20).build();
            Screens.getWidgets(screen).add(button);
         }
      });
   }

   private static Restore restoreFor(Screen screen) {
      ScreensModule screens = ScreensModule.I;
      if (screens == null) {
         return null;
      } else if (screen instanceof TitleScreen) {
         return new Restore(screens.mainMenu, TitleScreen::new);
      } else if (screen instanceof SelectWorldScreen) {
         return new Restore(screens.singleplayer, () -> new WorldSelectScreen(new TitleScreen()));
      } else if (screen instanceof JoinMultiplayerScreen) {
         return new Restore(screens.multiplayer, () -> new ServerListScreen(new TitleScreen()));
      } else if (screen instanceof OptionsScreen) {
         return new Restore(screens.settings, () -> new SettingsHubScreen(new TitleScreen()));
      } else if (screen instanceof SkinCustomizationScreen) {
         return new Restore(screens.skin, () -> new SkinPartsScreen(hub()));
      } else {
         return !(screen instanceof VideoSettingsScreen)
               && !(screen instanceof ControlsScreen)
               && !(screen instanceof SoundOptionsScreen)
               && !(screen instanceof ChatOptionsScreen)
               && !(screen instanceof AccessibilityOptionsScreen)
            ? null
            : new Restore(screens.optionPages, VanillaScreenBridge::hub);
      }
   }

   private static Screen hub() {
      return (Screen)(ScreensModule.on(m -> m.settings)
         ? new SettingsHubScreen(new TitleScreen())
         : new OptionsScreen(new TitleScreen(), Minecraft.getInstance().options, false));
   }
}
