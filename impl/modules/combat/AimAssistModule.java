package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import com.notmeower.client.impl.utils.Freelook;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.TargetKind;
import com.notmeower.client.impl.utils.TargetKind.Scan;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class AimAssistModule extends Module {
   private NumberSetting horizontalSpeed = this.register(
      new NumberSetting("Horizontal Speed", 3.0, 0.0, 10.0, 0.1).describe("How hard your aim is pulled left and right. Higher snaps faster.")
   );
   private NumberSetting verticalSpeed = this.register(
      new NumberSetting("Vertical Speed", 2.0, 0.0, 10.0, 0.1).describe("How hard your aim is pulled up and down. Higher snaps faster.")
   );
   private NumberSetting smoothing = this.register(
      new NumberSetting("Smoothing", 50.0, 0.0, 100.0, 1.0).describe("Eases the pull in as your aim gets close to the target.")
   );
   private NumberSetting range = this.register(
      new NumberSetting("Range", 4.5, 3.0, 8.0, 0.1, "m").describe("How far away someone can be and still be aimed at.")
   );
   private NumberSetting fov = this.register(
      new NumberSetting("FOV", 90.0, 30.0, 180.0, 1.0, "°").describe("How wide a cone in front of you counts. Someone outside it is ignored.")
   );
   private BooleanSetting requireAttack = this.register(
      new BooleanSetting("Only While Attacking", true).describe("Only pulls your aim while you are holding the attack key.")
   );
   private BooleanSetting requireLos = this.register(new BooleanSetting("Require Line Of Sight", true).describe("Ignores anyone behind a wall."));
   private BooleanSetting targetPlayers = this.register(new BooleanSetting("Players", true).describe("Whether other players count as targets."));
   private float yawRemainder;
   private float pitchRemainder;

   public AimAssistModule() {
      super("Aim Assist", "Pulls your aim towards nearest enemy", Category.COMBAT, -1);
   }

   @Override
   protected void onDisable() {
      this.resetRemainders();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player == null || level == null || minecraft.screen != null || Freelook.active() || LocationUtils.inTown()) {
         this.resetRemainders();
      } else if (this.requireAttack.get() && !minecraft.options.keyAttack.isDown()) {
         this.resetRemainders();
      } else {
         Entity target = this.findTarget(player, level);
         if (target == null) {
            this.resetRemainders();
         } else {
            Vec3 eye = player.getEyePosition();
            AABB box = target.getBoundingBox();
            double height = box.maxY - box.minY;
            double aimY = Math.clamp(eye.y, box.minY + height * 0.35, box.minY + height * 0.75);
            Vec3 aim = new Vec3((box.minX + box.maxX) * 0.5, aimY, (box.minZ + box.maxZ) * 0.5);
            float[] look = RotationUtils.look(eye, aim);
            float yawDelta = RotationUtils.wrapDegrees(look[0] - player.getYRot()) * this.factor(this.horizontalSpeed);
            float pitchDelta = (look[1] - player.getXRot()) * this.factor(this.verticalSpeed);
            yawDelta *= 0.88F + (float)Math.random() * 0.24F;
            pitchDelta *= 0.88F + (float)Math.random() * 0.24F;
            float gcd = RotationUtils.gcd();
            if (gcd > 0.0F) {
               float accumulatedYaw = yawDelta + this.yawRemainder;
               float accumulatedPitch = pitchDelta + this.pitchRemainder;
               yawDelta = Math.round(accumulatedYaw / gcd) * gcd;
               pitchDelta = Math.round(accumulatedPitch / gcd) * gcd;
               this.yawRemainder = accumulatedYaw - yawDelta;
               this.pitchRemainder = accumulatedPitch - pitchDelta;
            }

            if (this.horizontalSpeed.get() == 0.0) {
               yawDelta = 0.0F;
               this.yawRemainder = 0.0F;
            }

            if (this.verticalSpeed.get() == 0.0) {
               pitchDelta = 0.0F;
               this.pitchRemainder = 0.0F;
            }

            player.setYRot(player.getYRot() + yawDelta);
            player.setXRot(Math.clamp(player.getXRot() + pitchDelta, -90.0F, 90.0F));
         }
      }
   }

   private float factor(NumberSetting speed) {
      double value = speed.get();
      if (value <= 0.0) {
         return 0.0F;
      } else {
         double softened = 1.0 - this.smoothing.get() / 125.0;
         return (float)Math.clamp(value * 0.1 * softened, 0.0, 1.0);
      }
   }

   private Entity findTarget(LocalPlayer player, ClientLevel level) {
      Scan scan = Scan.of(level, player);
      Vec3 eye = player.getEyePosition();
      double maxRange = this.range.get();
      double maxFov = this.fov.get() / 2.0;
      if (this.targetPlayers.get()) {
         Player best = null;
         double bestDistance = Double.MAX_VALUE;

         for (Player other : scan.players) {
            if (!AntiBotModule.isTeammate(other) && !AntiBotModule.isBot(other) && other.isAlive() && !scan.isDowned(other)) {
               double distance = this.candidateDistance(other, other.getBoundingBox(), eye, player, maxRange, maxFov);
               if (distance < bestDistance) {
                  best = other;
                  bestDistance = distance;
               }
            }
         }

         if (best != null) {
            return best;
         }
      }

      Interaction best = null;
      double bestDistance = Double.MAX_VALUE;

      for (Interaction interaction : scan.interactions) {
         if (TargetKind.classify(interaction, level, scan) == TargetKind.ENEMY) {
            double distance = this.candidateDistance(interaction, interaction.getBoundingBox(), eye, player, maxRange, maxFov);
            if (distance < bestDistance) {
               best = interaction;
               bestDistance = distance;
            }
         }
      }

      return best;
   }

   private double candidateDistance(Entity entity, AABB box, Vec3 eye, LocalPlayer player, double maxRange, double maxFov) {
      double distance = eye.distanceTo(RotationUtils.closestPoint(box, eye));
      if (distance > maxRange) {
         return Double.MAX_VALUE;
      } else {
         float[] look = RotationUtils.look(eye, box.getCenter());
         if (RotationUtils.angleBetween(look[0], look[1], player.getYRot(), player.getXRot()) > maxFov) {
            return Double.MAX_VALUE;
         } else {
            return this.requireLos.get() && !player.hasLineOfSight(entity) ? Double.MAX_VALUE : distance;
         }
      }
   }

   private void resetRemainders() {
      this.yawRemainder = 0.0F;
      this.pitchRemainder = 0.0F;
   }
}
