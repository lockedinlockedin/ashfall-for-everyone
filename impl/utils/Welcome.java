package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.client.Minecraft;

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
public final class Welcome {
   private static boolean pending;
   private static boolean said;
   private static volatile boolean unreadable;

   private Welcome() {
   }

   public static void arm() {
      pending = true;
   }

   public static void armUnreadable() {
      unreadable = true;
   }

   public static void install() {
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         if (unreadable && client.player != null && client.level != null) {
            unreadable = false;
            Chat.warn("Your settings file could not be read, so settings are back to their defaults. The old file was kept in the config folder.");
         }

         if (!said && pending && client.player != null && client.level != null) {
            said = true;
            pending = false;
            speak(client);
         }
      });
   }

   private static void speak(Minecraft client) {
      String name = ClientIdentity.name();
      String open = ClickGuiModule.I == null ? "Right Shift" : KeybindSetting.label(ClickGuiModule.I.openKey.get());
      String prefix = RouteDispatch.prefix();
      Toasts.info(name, "Press " + open + " to open the menu.");
      Chat.send(
         name
            + " is ready. Press "
            + open
            + " to open the menu. Commands start with "
            + prefix
            + " (a comma always works too): "
            + prefix
            + "help opens the guide, "
            + prefix
            + "list shows every module."
      );
      AshFallClient.config.save();
   }
}
