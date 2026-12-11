package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.render.threed.EntityMarks;
import com.notmeower.client.render.threed.EntityMarks$Look;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

public class LarvaAura extends HeldClickAura {
   static final String HOOK_ID = "LARVA_HOOK";
   private static final double SEGMENT_GAP = 1.2;
   private static final int MAX_SEGMENTS = 3;
   private static final int BOX_COLOUR = -2501432;
   private final BooleanSetting chams = this.register(
      new BooleanSetting("Chams", true).describe("While you hold a Larva Hook, draws larvae through walls so they are easy to spot.")
   );

   public LarvaAura() {
      super("Larva Aura", "LARVA_HOOK");
      this.toggle().describe("While you hold a Larva Hook, turns to the nearest larva and keeps using the hook on it.");
      EntityMarks.register(
         entity -> entity instanceof ArmorStand stand && this.active() && this.chams.get() && this.heldNow() && RiftMobs.isLarva(stand)
            ? new EntityMarks$Look(-2501432, false, false, true, 0)
            : null
      );
   }

   @Override
   boolean isTarget(Entity entity) {
      return entity instanceof ArmorStand stand && RiftMobs.isLarva(stand);
   }

   @Override
   List<Entity> group(Minecraft minecraft, Entity seed) {
      AABB around = seed.getBoundingBox().inflate(3.5999999999999996);
      List<Entity> nearby = minecraft.level.getEntities(seed, around, this::isTarget);
      List<Entity> group = new ArrayList(3);
      group.add(seed);
      boolean grew = true;

      while (grew && group.size() < 3) {
         grew = false;
         Entity closest = null;
         double closestSq = 1.44;

         for (Entity candidate : nearby) {
            if (!group.contains(candidate)) {
               for (Entity member : group) {
                  double gapSq = gapSq(member.getBoundingBox(), candidate.getBoundingBox());
                  if (gapSq <= closestSq) {
                     closest = candidate;
                     closestSq = gapSq;
                  }
               }
            }
         }

         if (closest != null) {
            group.add(closest);
            grew = true;
         }
      }

      return group;
   }

   private static double gapSq(AABB a, AABB b) {
      double dx = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
      double dy = Math.max(0.0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
      double dz = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
      return dx * dx + dy * dy + dz * dz;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.tick();
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      List<Entity> larva = this.locked();
      Minecraft minecraft = Minecraft.getInstance();
      if (!larva.isEmpty() && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            AABB box = null;

            for (Entity segment : larva) {
               AABB at = RiftMobs.wornHead((ArmorStand)segment, partialTick);
               box = box == null ? at : box.minmax(at);
            }

            WorldRender.box(view, box, -2501432, 1.5F, 0.12F);
            WorldRender.label(view, String.valueOf(larva.size()), box.getCenter(), 10.0F, -1);
         }
      }
   }
}
