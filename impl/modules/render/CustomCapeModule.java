package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.PathSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.CustomCape;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;

public class CustomCapeModule extends Module {
   public static CustomCapeModule I;
   private PathSetting image = this.register(
      new PathSetting("Image", "", "Image", "png", "jpg", "jpeg").describe("The picture to wear. You can also drop an image onto this menu.")
   );
   private String builtFrom;

   public CustomCapeModule() {
      super("Custom Cape", "Custom minecraft cape images", Category.RENDER, -1, false, true);
      I = this;
   }

   public static boolean active() {
      return I != null && I.isEnabled() && CustomCape.texture() != null;
   }

   public void accept(Path file) {
      this.image.set(file.toAbsolutePath().toString());
      if (!this.isEnabled()) {
         this.setEnabled(true);
      } else {
         this.reload();
      }
   }

   @Override
   protected void onEnable() {
      this.builtFrom = null;
      this.reload();
   }

   @Override
   protected void onDisable() {
      CustomCape.release();
      this.builtFrom = null;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      this.reload();
   }

   private void reload() {
      String path = unquoted(this.image.get().trim());
      if (!path.equals(this.builtFrom)) {
         Path file;
         try {
            file = Path.of(path);
         } catch (InvalidPathException var6) {
            this.builtFrom = path;
            CustomCape.release();
            Chat.warn("Custom cape: that is not a file path: " + path);
            return;
         }

         String failure;
         try {
            failure = CustomCape.load(file);
         } catch (RuntimeException var5) {
            return;
         }

         this.builtFrom = path;
         if (failure != null) {
            CustomCape.release();
            Chat.warn("Custom cape: " + failure);
         }
      }
   }

   private static String unquoted(String path) {
      if (path.length() >= 2) {
         char first = path.charAt(0);
         char last = path.charAt(path.length() - 1);
         if ((first == '"' || first == '\'') && last == first) {
            return path.substring(1, path.length() - 1).trim();
         }
      }

      return path;
   }

   public static boolean isSelf(int entityId) {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player != null && minecraft.player.getId() == entityId;
   }
}
