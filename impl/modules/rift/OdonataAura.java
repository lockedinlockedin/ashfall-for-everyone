package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

public class OdonataAura extends HeldClickAura {
   static final String BOTTLE_ID = "EMPTY_ODONATA_BOTTLE";
   private static final int BOX_COLOUR = -12604939;
   private static final double ESP_RANGE = 48.0;

   public OdonataAura() {
      super("Odonata Aura", "EMPTY_ODONATA_BOTTLE");
      this.toggle()
         .describe(
            "While you hold an Empty Odonata Bottle, turns to the nearest odonata and keeps using the bottle on it until it is caught. Also boxes every odonata in blue."
         );
   }

   @Override
   boolean isTarget(Entity entity) {
      return entity instanceof ArmorStand stand && RiftMobs.isOdonata(stand);
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.tick();
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null && !minecraft.options.hideGui && Screens.worldOverlaysVisible() && LocationUtils.isCurrentArea(Island.RIFT)) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            AABB search = self.getBoundingBox().inflate(48.0);

            for (Entity entity : minecraft.level.getEntities(self, search, entityx -> entityx instanceof ArmorStand)) {
               ArmorStand stand = (ArmorStand)entity;
               if (RiftMobs.isOdonata(stand)) {
                  WorldRender.box(view, RiftMobs.heldHead(stand, partialTick), -12604939, 1.5F, 0.15F);
               }
            }
         }
      }
   }
}
