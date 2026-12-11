package com.notmeower.client.impl.modules.dungeons.esp;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.phys.AABB;

public class BatEsp extends SubModule {
   private final RgbSetting boxColor = this.register(new RgbSetting("Bat Color", StarredMobEsp.argb(255, 170, 0, 255)).describe("The bats' box colour."));

   public BatEsp() {
      super("Bat ESP", false);
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (DungeonEspModule.inDungeon()) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         WorldRender$View view = WorldRender.camera();
         if (level != null && view != null) {
            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            int argb = this.boxColor.argb();

            for (Entity entity : level.entitiesForRendering()) {
               if (entity instanceof Bat && entity.isAlive()) {
                  AABB box = EspStyle.interpolated(entity, partialTick);
                  if (DungeonEspModule.visible(entity.getId(), box)) {
                     WorldRender.box(view, box, argb, DungeonEspModule.stroke(), DungeonEspModule.fill());
                  }
               }
            }
         }
      }
   }
}
