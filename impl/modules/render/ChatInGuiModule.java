package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.command.RouteDispatch;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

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
public final class ChatInGuiModule extends Module {
   public static ChatInGuiModule I;
   public static boolean swallowChar;
   private static ChatScreen chat;
   private static Screen host;
   private static boolean routing;

   public ChatInGuiModule() {
      super("Chat In GUI", "Allows you to type in chat while having other GUI containers opened", Category.SKYBLOCK_MISC, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      close();
   }

   public static ChatScreen typing() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.screen instanceof ChatScreen screen ? screen : active();
   }

   private static ChatScreen active() {
      return chat != null && Minecraft.getInstance().screen == host ? chat : null;
   }

   public static boolean open(AbstractContainerScreen<?> screen, KeyEvent event) {
      ChatInGuiModule module = I;
      Minecraft minecraft = Minecraft.getInstance();
      if (module != null && module.isEnabled() && minecraft.player != null && minecraft.screen == screen && active() == null) {
         String initial;
         if (minecraft.options.keyChat.matches(event)) {
            initial = "";
         } else if (minecraft.options.keyCommand.matches(event)) {
            initial = "/";
         } else {
            if (RouteDispatch.openKey() == -1 || event.key() != RouteDispatch.openKey()) {
               return false;
            }

            initial = RouteDispatch.prefix();
         }

         ChatScreen opened = new ChatScreen(initial, false);
         opened.init(screen.width, screen.height);
         chat = opened;
         host = screen;
         swallowChar = true;
         return true;
      } else {
         return false;
      }
   }

   private static void close() {
      ChatScreen closing = chat;
      chat = null;
      host = null;
      if (closing != null) {
         closing.removed();
      }
   }

   private static boolean route(BooleanSupplier call) {
      routing = true;

      boolean var1;
      try {
         var1 = call.getAsBoolean();
      } finally {
         routing = false;
      }

      return var1;
   }

   public static boolean screenChanging(Screen next) {
      if (chat == null) {
         return false;
      } else if (routing && next == null) {
         close();
         return true;
      } else {
         if (next != host) {
            close();
         }

         return false;
      }
   }

   public static boolean keyPress(int action, KeyEvent event) {
      ChatScreen open = active();
      if (open == null) {
         return false;
      } else {
         if (action == 0) {
            route(() -> open.keyReleased(event));
         } else {
            route(() -> open.keyPressed(event));
         }

         return true;
      }
   }

   public static boolean charTyped(CharacterEvent event) {
      ChatScreen open = active();
      if (open == null) {
         return false;
      } else {
         route(() -> open.charTyped(event));
         return true;
      }
   }

   public static boolean mouseClicked(Screen screen, MouseButtonEvent event, boolean doubleClick) {
      ChatScreen open = active();
      return open != null && screen == host && route(() -> open.mouseClicked(event, doubleClick));
   }

   public static boolean mouseScrolled(Screen screen, double x, double y, double horizontal, double vertical) {
      ChatScreen open = active();
      return open != null && screen == host && route(() -> open.mouseScrolled(x, y, horizontal, vertical));
   }

   public static void render(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
      ChatScreen open = active();
      if (open != null && screen == host) {
         if (open.width != screen.width || open.height != screen.height) {
            open.resize(screen.width, screen.height);
         }

         graphics.nextStratum();
         open.extractRenderState(graphics, mouseX, mouseY, partialTick);
      }
   }
}
