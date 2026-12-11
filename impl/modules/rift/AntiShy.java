package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.modules.combat.SkyblockAuraModule;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

public class AntiShy extends SubModule {
   static final Set<String> LINES = Set.of("Don't look at me!", "Look away!", "Eek!", "I'm ugly! :(");
   private static final double RANGE = 8.0;
   private static final float MAX_PITCH = 45.0F;
   private boolean holding;
   private boolean warned;

   public AntiShy() {
      super("Anti Shy", true);
      this.toggle().describe("Turns you away from a Shy while it is hiding its face, holds your hits until it stops, then turns you back.");
   }

   static boolean shyNearby() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player != null && minecraft.level != null && nearestLine(minecraft.player, minecraft.level) != null;
   }

   private static Entity nearestLine(LocalPlayer player, ClientLevel level) {
      if (!LocationUtils.isCurrentArea(Island.RIFT)) {
         return null;
      } else {
         Entity nearest = null;
         double best = 64.0;

         for (Entity entity : level.getEntities(player, player.getBoundingBox().inflate(8.0))) {
            double distance = entity.distanceToSqr(player);
            if (!(distance > best)) {
               String text = SlayerBoss.nametagText(entity);
               if (text != null && LINES.contains(text)) {
                  nearest = entity;
                  best = distance;
               }
            }
         }

         return nearest;
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      Entity line = player != null && level != null ? nearestLine(player, level) : null;
      if (line == null) {
         this.warned = false;
         this.letGo(player);
      } else {
         float away = RotationUtils.look(player.getEyePosition(), line.position())[0] + 180.0F;
         AccessorLocalPlayer sent = (AccessorLocalPlayer)player;
         float wireYaw = sent.ashfall$lastSentYRot();
         float wirePitch = sent.ashfall$lastSentXRot();
         float yawStep = RotationUtils.wrapDegrees(away - wireYaw);
         float pitchStep = Math.clamp(player.getXRot(), -45.0F, 45.0F) - wirePitch;
         float gcd = RotationUtils.gcd();
         if (gcd > 0.0F) {
            yawStep = Math.round(yawStep / gcd) * gcd;
            pitchStep = Math.round(pitchStep / gcd) * gcd;
         }

         if (!this.holding) {
            SilentAim.clear();
            SkyblockAuraModule aura = SkyblockAuraModule.I;
            if (aura != null) {
               SilentAim.release(aura);
            }
         }

         boolean was = this.holding;
         this.holding = SilentAim.set(wireYaw + yawStep, Math.clamp(wirePitch + pitchStep, -90.0F, 90.0F), this, true);
         if (this.holding && !was) {
            Logger.info("anti shy: looking away line=\"" + SlayerBoss.nametagText(line) + "\" step=" + yawStep);
         } else if (!this.holding && !this.warned) {
            this.warned = true;
            Logger.warn("anti shy: aim held by " + SilentAim.holder() + ", cannot look away");
         }
      }
   }

   @Override
   protected void onDisable() {
      this.letGo(Minecraft.getInstance().player);
   }

   private void letGo(LocalPlayer player) {
      if (this.holding) {
         this.holding = false;
         SilentAim.release(this);
         if (player != null) {
            float wanted = RotationUtils.continuous(player, player.getYRot());
            float shift = wanted - player.getYRot();
            if (shift != 0.0F) {
               player.setYRot(wanted);
               player.yRotO += shift;
            }

            Logger.info("anti shy: line gone, turning back");
         }
      }
   }
}
