package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ShortcutSetting;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.PreClientTickEvent;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class KeybindShortcutsModule extends Module {
   private static final int ROWS = 20;
   private final ShortcutSetting[] rows = new ShortcutSetting[20];
   private final boolean[] added = new boolean[20];
   private final boolean[] held = new boolean[20];

   public KeybindShortcutsModule() {
      super("Keybind Shortcuts", "Runs whichever command you want on a certain keybind", Category.MACROS, -1);

      for (int i = 0; i < 20; i++) {
         int index = i;
         KeybindSetting bind = new KeybindSetting("Shortcut key " + (i + 1), -1);
         bind.visibleWhen(() -> false);
         this.register(bind);
         ShortcutSetting row = new ShortcutSetting("Shortcut " + (i + 1), bind, () -> this.drop(index));
         row.describe("A command to run from a key. Type it without the prefix. Click the chip to set the key, and the minus to remove the row.");
         row.visibleWhen(() -> this.shown(index));
         this.register(row);
         this.rows[i] = row;
      }

      this.register(new ActionSetting("Add a shortcut", "+", this::add).describe("Adds another key-and-command row below."));
   }

   private boolean shown(int index) {
      return this.added[index] || this.rows[index].filled();
   }

   private void add() {
      for (int i = 0; i < 20; i++) {
         if (!this.shown(i)) {
            this.added[i] = true;
            return;
         }
      }

      Chat.send("keybind shortcuts: all 20 rows are in use");
   }

   private void drop(int index) {
      this.rows[index].set("");
      this.rows[index].bind().clear();
      this.added[index] = false;
      this.held[index] = false;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         if (minecraft.screen != null) {
            Arrays.fill(this.held, false);
         } else {
            long window = minecraft.getWindow().handle();

            for (int i = 0; i < 20; i++) {
               int key = this.rows[i].bind().get();
               boolean down;
               if (key <= -100) {
                  down = GLFW.glfwGetMouseButton(window, -key - 100) == 1;
               } else {
                  if (key < 32) {
                     this.held[i] = false;
                     continue;
                  }

                  down = GLFW.glfwGetKey(window, key) == 1;
               }

               if (down && !this.held[i]) {
                  this.run(this.rows[i].get());
               }

               this.held[i] = down;
            }
         }
      }
   }

   private void run(String text) {
      String command = text.trim();
      if (!command.isEmpty()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.player.connection != null) {
            if (!RouteDispatch.runAsTyped(command)) {
               minecraft.player.connection.sendChat(command);
            }
         }
      }
   }
}
