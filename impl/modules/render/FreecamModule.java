package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.modules.HudPlate;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.utils.Freecam;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class FreecamModule extends HudElementModule {
   private static final String[] LABELS = new String[]{"XYZ", "Block"};
   private static final int[] COLOURS = new int[]{Theme.TEXT, Theme.TEXT};
   private NumberSetting horizontal = this.register(
      new NumberSetting("Horizontal Speed", 12.0, 1.0, 60.0, 1.0, "b/s").describe("How fast the camera moves across the ground.")
   );
   private NumberSetting vertical = this.register(
      new NumberSetting("Vertical Speed", 8.0, 1.0, 60.0, 1.0, "b/s").describe("How fast the camera rises and falls.")
   );
   private final BooleanSetting showCoords = this.register(
      new BooleanSetting("Show Coords", true).describe("Shows where the camera is while you fly it: the exact position, and the block it is in.")
   );
   private final HudPlate plate = new HudPlate(this);
   private final String[] values = new String[2];

   public FreecamModule() {
      super("Freecam", "Detaches the camera from the player client side allowing you to fly through walls", Category.RENDER, -1, 6, 200);
      this.horizontal.alias("Speed");

      for (Setting<?> row : this.getSettings()) {
         if (this.plate.owns(row)) {
            row.revealedBy(this.showCoords);
         }
      }

      this.scale.visibleWhen(() -> false);
      this.hideInMenus.visibleWhen(() -> false);
   }

   @Override
   protected void onEnable() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         this.setEnabled(false);
      } else {
         Freecam.setSpeed(this.horizontal.get(), this.vertical.get());
         Freecam.start(player);
      }
   }

   @Override
   protected void onDisable() {
      Freecam.stop();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (Minecraft.getInstance().player == null) {
         this.setEnabled(false);
      } else {
         Freecam.setSpeed(this.horizontal.get(), this.vertical.get());
      }
   }

   @EventHandler
   private void onPostProcessing(PostProcessingEvent event) {
      this.plate.onPostProcessing(event);
   }

   @Override
   protected void drawLocal(float[] outSize) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      boolean flying = Freecam.active();
      boolean preview = !flying && minecraft.screen instanceof HudEditorScreen;
      if (this.showCoords.get() && player != null && (flying || preview)) {
         double x = flying ? Freecam.x() : player.getX();
         double y = flying ? Freecam.y() - player.getEyeHeight() : player.getY();
         double z = flying ? Freecam.z() : player.getZ();
         this.values[0] = String.format(Locale.ROOT, "%.3f, %.3f, %.3f", x, y, z);
         this.values[1] = (int)Math.floor(x) + ", " + (int)Math.floor(y) + ", " + (int)Math.floor(z);
         this.plate.rows(2, LABELS, this.values, COLOURS, Theme.MUTED, outSize);
      } else {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      }
   }
}
