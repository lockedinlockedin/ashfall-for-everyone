package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.Freelook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class FreelookModule extends Module {
   private KeybindSetting key = this.register(new KeybindSetting("Key", 342).describe("Held to look around without turning the way you are moving."));

   public FreelookModule() {
      super("Freelook", "Move the camera around the player while holding the chosen keybind", Category.RENDER, -1, false, true);
   }

   @Override
   protected void onDisable() {
      Freelook.stop();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.screen == null && this.key.isBound()) {
         if (this.key.isDown(minecraft)) {
            Freelook.start(player.getYRot(), player.getXRot());
         } else {
            Freelook.stop();
         }
      } else {
         Freelook.stop();
      }
   }
}
