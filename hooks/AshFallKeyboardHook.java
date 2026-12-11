package com.notmeower.client.hooks;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.gui.ClickGuiScreen;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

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
public class AshFallKeyboardHook {
   private static final Set<String> held = new HashSet();
   private static boolean openHeld;
   private static boolean panicHeld;
   private static boolean screenLastPoll;

   public static void poll() {
      Minecraft client = Minecraft.getInstance();
      if (client != null && ClickGuiModule.I != null && client.getWindow() != null) {
         long handle = client.getWindow().handle();
         boolean screenNow = client.screen != null;
         boolean world = !screenNow && !screenLastPoll;
         screenLastPoll = screenNow;
         boolean openDown = ClickGuiModule.I.openKey.isDown(client);
         if (openDown && !openHeld && world) {
            client.setScreen(ClickGuiScreen.instance());
         }

         openHeld = openDown;
         boolean panicDown = ClickGuiModule.I.panicKey.isDown(client);
         boolean panicPressed = panicDown && !panicHeld;
         panicHeld = panicDown;
         int panicKey = ClickGuiModule.I.panicKey.get();
         if (panicPressed && world) {
            panic();
         }

         for (Module m : AshFallClient.modules.getModules()) {
            int k = m.getKey();
            boolean down;
            if (k <= -100) {
               down = GLFW.glfwGetMouseButton(handle, -k - 100) == 1;
            } else {
               if (k < 32) {
                  continue;
               }

               down = GLFW.glfwGetKey(handle, k) == 1;
            }

            if (!down) {
               held.remove(m.getName());
            } else {
               boolean pressed = held.add(m.getName());
               if (pressed && world && (!panicPressed || k != panicKey)) {
                  m.toggle();
               }
            }
         }
      }
   }

   private static void panic() {
      int[] count = new int[]{0};
      AshFallClient.config.bulk(() -> {
         for (Module m : AshFallClient.modules.getModules()) {
            if (m.isEnabled() && m.category() != Category.SETTINGS) {
               m.setEnabled(false);
               count[0]++;
            }
         }
      });
      Toasts.warn("Panic", count[0] == 0 ? "Nothing was on." : count[0] + (count[0] == 1 ? " module off." : " modules off."));
   }
}
