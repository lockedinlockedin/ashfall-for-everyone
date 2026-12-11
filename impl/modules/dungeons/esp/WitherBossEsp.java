package com.notmeower.client.impl.modules.dungeons.esp;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.AABB;

public class WitherBossEsp extends SubModule {
   private static final int SPAWNING = 800;
   private final RgbSetting witherColor = this.register(
      new RgbSetting("Wither boss color", StarredMobEsp.argb(180, 180, 200, 128)).describe("The box colour for the wither bosses in the boss room.")
   );
   private int witherId = -1;

   public WitherBossEsp() {
      super("Render Wither Bosses", true);
   }

   @Override
   protected void onDisable() {
      this.witherId = -1;
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.witherId = -1;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && DungeonEspModule.inDungeon()) {
         int found = -1;

         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof WitherBoss boss && !boss.isInvisible() && boss.getInvulnerableTicks() != 800) {
               found = boss.getId();
            }
         }

         if (found != -1) {
            this.witherId = found;
         } else if (this.witherId != -1 && level.getEntity(this.witherId) == null) {
            this.witherId = -1;
         }
      } else {
         this.witherId = -1;
      }
   }

   public int target() {
      return this.witherId;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.witherId != -1 && DungeonEspModule.inDungeon() && LocationUtils.inDungeonBoss()) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         WorldRender$View view = WorldRender.camera();
         if (level != null && view != null) {
            Entity boss = level.getEntity(this.witherId);
            if (boss != null) {
               AABB box = EspStyle.interpolated(boss, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true)).inflate(1.0, 0.0, 1.0);
               if (DungeonEspModule.visible(boss.getId(), box)) {
                  WorldRender.box(view, box, this.witherColor.argb(), DungeonEspModule.stroke(), DungeonEspModule.fill());
               }
            }
         }
      }
   }
}
