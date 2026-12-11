package com.notmeower.client.impl.modules.dungeons.esp;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class KeyEsp extends SubModule {
   private static final String WITHER_KEY = "Wither Key";
   private static final String BLOOD_KEY = "Blood Key";
   private final ModeSetting style = this.register(
      new ModeSetting("Style", "Filled", "Filled", "Outlined", "Both").describe("Filled is a solid box, Outlined is just the edges, Both draws each.")
   );
   private final RgbSetting witherColor = this.register(
      new RgbSetting("Wither key color", StarredMobEsp.argb(0, 0, 0, 255)).describe("The box colour for a wither key.")
   );
   private final RgbSetting bloodColor = this.register(
      new RgbSetting("Blood key color", StarredMobEsp.argb(255, 0, 0, 255)).describe("The box colour for the blood key.")
   );
   private volatile int keyId = -1;
   private volatile boolean blood;
   private volatile boolean watching;

   public KeyEsp() {
      super("Key ESP", false);
   }

   @Override
   protected void onDisable() {
      this.keyId = -1;
      this.watching = false;
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.keyId = -1;
      this.watching = false;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      this.watching = LocationUtils.isCurrentArea(Island.DUNGEON) && !LocationUtils.inDungeonBoss();
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundSetEntityDataPacket data) {
         if (this.watching) {
            int id = data.id();
            Minecraft.getInstance().execute(() -> this.adopt(id));
         }
      }
   }

   private void adopt(int id) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && this.keyId != id) {
         if (level.getEntity(id) instanceof ArmorStand stand) {
            String var5 = StarredMobEsp.plain(stand.getName());
            if ("Wither Key".equals(var5)) {
               this.keyId = id;
               this.blood = false;
            } else if ("Blood Key".equals(var5)) {
               this.keyId = id;
               this.blood = true;
            }
         }
      }
   }

   public int key() {
      return this.keyId;
   }

   public boolean isBlood() {
      return this.blood;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.keyId != -1) {
         ClientLevel level = Minecraft.getInstance().level;
         WorldRender$View view = WorldRender.camera();
         if (level != null && view != null) {
            Entity key = level.getEntity(this.keyId);
            if (key == null || !key.isAlive()) {
               this.keyId = -1;
            } else if (DungeonEspModule.inDungeon()) {
               Vec3 at = key.position();
               AABB box = AABB.unitCubeFromLowerCorner(new Vec3(at.x - 0.5, at.y + 1.0, at.z - 0.5));
               int argb = this.blood ? this.bloodColor.argb() : this.witherColor.argb();
               String var8 = this.style.get();
               switch (var8) {
                  case "Filled":
                     WorldRender.box(view, box, argb, 0.0F, 1.0F);
                     break;
                  case "Both":
                     WorldRender.box(view, box, argb, DungeonEspModule.stroke(), DungeonEspModule.fill());
                     break;
                  default:
                     WorldRender.box(view, box, argb, DungeonEspModule.stroke(), 0.0F);
               }
            }
         }
      }
   }
}
