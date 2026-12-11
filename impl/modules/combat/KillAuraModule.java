package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.modules.combat.KillAuraModule.Candidate;
import com.notmeower.client.impl.modules.dungeons.DojoQolModule;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import com.notmeower.client.impl.modules.rift.RiftQolModule;
import com.notmeower.client.impl.utils.AuraDebug;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Freelook;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.MoveFix;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.Setbacks;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.TargetKind;
import com.notmeower.client.impl.utils.TargetKind.Scan;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class KillAuraModule extends Module {
   public static KillAuraModule I;
   private static final double GRIM_REACH = 3.0;
   private static final float MAX_TURN = 22.0F;
   private ModeSetting rotation = this.register(
      new ModeSetting("Rotation", "Real", "None", "Real", "Silent")
         .describe("None never turns you. Real turns your camera to the target. Silent aims without moving what you see.")
   );
   private NumberSetting horizSpeed = this.register(
      new NumberSetting("Horizontal Speed", 6.0, 0.0, 10.0, 0.1).describe("How fast the aim turns left and right.")
   );
   private NumberSetting vertSpeed = this.register(new NumberSetting("Vertical Speed", 5.0, 0.0, 10.0, 0.1).describe("How fast the aim turns up and down."));
   private NumberSetting smoothing = this.register(
      new NumberSetting("Smoothing", 35.0, 0.0, 100.0, 1.0).describe("Eases the turn in as it lines up on the target.")
   );
   private NumberSetting range = this.register(
      new NumberSetting("Range", 4.2, 1.0, 6.0, 0.1, "m").describe("How far away something can be and still be picked as a target.")
   );
   private NumberSetting reach = this.register(
      new NumberSetting("Reach", 3.0, 1.0, 3.5, 0.05, "m").describe("How far away a hit can land. Past 3 blocks the server ignores it.")
   );
   private NumberSetting fov = this.register(
      new NumberSetting("FOV", 120.0, 30.0, 360.0, 5.0, "°").describe("How wide a cone in front of you counts. Anything outside it is ignored.")
   );
   private BooleanSetting players = this.register(new BooleanSetting("Players", true).describe("Whether other players count as targets."));
   private BooleanSetting enemies = this.register(new BooleanSetting("Enemies", true).describe("Whether SkyBlock mobs count as targets. Never runs in a town."));
   private BooleanSetting autoWeapon = this.register(new BooleanSetting("Auto Weapon", false).describe("Switches to a weapon in your hotbar before it swings."));
   private NumberSetting minDelay = this.register(new NumberSetting("Min Delay", 25.0, 0.0, 400.0, 5.0, "ms").describe("The shortest gap between two hits."));
   private NumberSetting maxDelay = this.register(
      new NumberSetting("Max Delay", 60.0, 0.0, 400.0, 5.0, "ms").describe("The longest gap between two hits. Each gap is picked between the two.")
   );
   private BooleanSetting fullCharge = this.register(
      new BooleanSetting("Full Charge Only", true).describe("Waits for the damage bar to refill, so every hit lands at full strength.")
   );
   private BooleanSetting throughWalls = this.register(new BooleanSetting("Through Walls", false).describe("Hits targets you cannot actually see."));
   private BooleanSetting weaponOnly = this.register(new BooleanSetting("Weapon Only", false).describe("Does nothing unless you are holding a weapon."));
   private BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());
   private long scheduledHit;
   private float curYaw = Float.MAX_VALUE;
   private float curPitch;
   private float lastSentYaw = Float.MAX_VALUE;
   private float lastSentPitch;
   private float yawRemainder;
   private float pitchRemainder;
   private Entity target;
   private long lastDebug;
   private boolean debugCharged;
   private boolean debugAttacked;
   private static final int TIER_PLAYER = 0;
   private static final int TIER_ENEMY = 1;
   private static final float HEALTH_EPSILON = 1.0F;

   public KillAuraModule() {
      super("Kill Aura", "Auto-attacks players and mobs near you", Category.RAVENGUARD, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      this.standDown();
   }

   @Override
   protected void onEnable() {
      MeleeAura.disableAll();
   }

   public boolean engaged() {
      return this.target != null;
   }

   public static LivingEntity activeTarget() {
      KillAuraModule aura = I;
      if (aura != null && aura.isEnabled()) {
         return aura.target instanceof LivingEntity living ? living : null;
      } else {
         return null;
      }
   }

   public boolean silent() {
      return this.rotation.is("Silent");
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      AuraDebug.on = this.debug.get();
      if (player == null || minecraft.gameMode == null || level == null || minecraft.screen != null || Freelook.active()) {
         this.standDown();
      } else if (this.weaponOnly.get() && !ItemTags.isWeapon(player.getItemInHand(InteractionHand.MAIN_HAND))) {
         this.standDown();
      } else if (RiftQolModule.holdAuras()) {
         this.standDown();
      } else {
         this.target = this.findTarget(player, level);
         if (this.target == null) {
            this.standDown();
         } else {
            Setbacks.lastEngagedMs = System.currentTimeMillis();
            if (!this.autoWeapon.get() || !swapToWeapon(player)) {
               Vec3 eye = player.getEyePosition();
               AABB box = this.target.getBoundingBox();
               double distance = RotationUtils.closestPoint(box, eye).distanceTo(eye);
               boolean charged = !this.fullCharge.get() || player.getAttackStrengthScale(0.0F) >= 1.0F;
               this.debugCharged = charged;
               this.debugAttacked = false;
               if (charged && !(distance > this.reach.get())) {
                  long now = System.currentTimeMillis();
                  if (this.scheduledHit == 0L) {
                     long low = (long)this.minDelay.get();
                     long high = Math.max(low, (long)this.maxDelay.get());
                     this.scheduledHit = now + low + (long)(Math.random() * (high - low + 1L));
                  } else if (now >= this.scheduledHit
                     && !BlockInteraction.active()
                     && this.serverRayHits(player)
                     && !(this.target instanceof LivingEntity living && DojoQolModule.holdAttack(living))) {
                     minecraft.gameMode.attack(player, this.target);
                     player.swing(InteractionHand.MAIN_HAND);
                     this.scheduledHit = 0L;
                     this.debugAttacked = true;
                  }
               } else {
                  this.scheduledHit = 0L;
               }

               double height = box.maxY - box.minY;
               double aimY = Math.max(box.minY + height * 0.35, Math.min(eye.y, box.minY + height * 0.75));
               Vec3 aim = new Vec3((box.minX + box.maxX) * 0.5, aimY, (box.minZ + box.maxZ) * 0.5);
               float[] want = RotationUtils.look(eye, aim);
               boolean silent = this.silent();
               float fromYaw = silent && this.curYaw != Float.MAX_VALUE ? this.curYaw : player.getYRot();
               float fromPitch = silent && this.curYaw != Float.MAX_VALUE ? this.curPitch : player.getXRot();
               float human = 0.85F + (float)Math.random() * 0.3F;
               float yawDelta = RotationUtils.wrapDegrees(want[0] - fromYaw) * this.factor(this.horizSpeed.get()) * human;
               float pitchDelta = (want[1] - fromPitch) * this.factor(this.vertSpeed.get()) * human;
               yawDelta = Math.clamp(yawDelta, -22.0F, 22.0F);
               pitchDelta = Math.clamp(pitchDelta, -13.200001F, 13.200001F);
               float gcd = RotationUtils.gcd();
               if (gcd > 0.0F) {
                  float accumulatedYaw = yawDelta + this.yawRemainder;
                  float accumulatedPitch = pitchDelta + this.pitchRemainder;
                  yawDelta = Math.round(accumulatedYaw / gcd) * gcd;
                  pitchDelta = Math.round(accumulatedPitch / gcd) * gcd;
                  this.yawRemainder = accumulatedYaw - yawDelta;
                  this.pitchRemainder = accumulatedPitch - pitchDelta;
               }

               if (this.horizSpeed.get() == 0.0) {
                  yawDelta = 0.0F;
                  this.yawRemainder = 0.0F;
               }

               if (this.vertSpeed.get() == 0.0) {
                  pitchDelta = 0.0F;
                  this.pitchRemainder = 0.0F;
               }

               float newYaw = fromYaw + yawDelta;
               float newPitch = Math.clamp(fromPitch + pitchDelta, -90.0F, 90.0F);
               if (this.rotation.is("Real")) {
                  player.setYRot(newYaw);
                  player.setXRot(newPitch);
                  SilentAim.clear();
               } else if (silent) {
                  SilentAim.set(newYaw, newPitch);
               } else {
                  SilentAim.clear();
               }

               this.curYaw = newYaw;
               this.curPitch = newPitch;
               this.lastSentYaw = newYaw;
               this.lastSentPitch = newPitch;
               if (this.debug.get() && System.currentTimeMillis() - this.lastDebug >= 500L) {
                  this.lastDebug = System.currentTimeMillis();
                  this.report(player, distance);
               }
            }
         }
      }
   }

   private void report(LocalPlayer player, double distance) {
      Vec3 eye = player.getEyePosition();
      AABB box = this.target.getBoundingBox();
      AABB previous = box.move(this.target.xo - this.target.getX(), this.target.yo - this.target.getY(), this.target.zo - this.target.getZ());
      double current = RotationUtils.closestPoint(box, eye).distanceTo(eye);
      double previousDistance = RotationUtils.closestPoint(previous, eye).distanceTo(eye);
      Vec3 velocity = player.getDeltaMovement();
      double horizontal = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
      double intendedYaw = Math.toDegrees(MoveFix.direction(AuraDebug.mfReal, AuraDebug.mfRawForward, AuraDebug.mfRawStrafe));
      double sentYaw = Math.toDegrees(MoveFix.direction(AuraDebug.mfServer, AuraDebug.mfFixForward, AuraDebug.mfFixStrafe));
      double velocityYaw = horizontal > 1.0E-4 ? Math.toDegrees(Math.atan2(-velocity.x, velocity.z)) : intendedYaw;
      boolean moveOk = Math.abs(RotationUtils.wrapDegrees((float)(velocityYaw - intendedYaw))) < 25.0F;
      long ago = Setbacks.agoMs();
      Chat.send(
         String.format(
            Locale.ROOT,
            "[Aura] mode=%s tgt=%s d=%.2f | real y=%.1f p=%.1f sent y=%.1f p=%.1f",
            this.rotation.get(),
            this.target.getName().getString(),
            distance,
            player.getYRot(),
            player.getXRot(),
            this.curYaw,
            this.curPitch
         )
      );
      Chat.send(
         String.format(
            Locale.ROOT,
            "[Aura] reach cur=%.3f prev=%.3f lim=%.2f ray=%b charged=%b hit=%b",
            current,
            previousDistance,
            2.9,
            this.serverRayHits(player),
            this.debugCharged,
            this.debugAttacked
         )
      );
      Chat.send(
         String.format(
            Locale.ROOT,
            "[Aura] mf active=%b input=%b real=%.1f server=%.1f raw(s=%.1f f=%.1f) fix(s=%.1f f=%.1f)",
            AuraDebug.mfActive,
            AuraDebug.mfHadInput,
            AuraDebug.mfReal,
            AuraDebug.mfServer,
            AuraDebug.mfRawStrafe,
            AuraDebug.mfRawForward,
            AuraDebug.mfFixStrafe,
            AuraDebug.mfFixForward
         )
      );
      Chat.send(
         String.format(
            Locale.ROOT,
            "[Aura] intended=%.1f sent=%.1f velYaw=%.1f moveOk=%b speed=%.3f sprint=%b",
            intendedYaw,
            sentYaw,
            velocityYaw,
            moveOk,
            horizontal,
            player.isSprinting()
         )
      );
      Chat.send(
         String.format(
            Locale.ROOT,
            "[Aura] setbacks flags=%d total=%d lastDist=%.2f ago=%s",
            Setbacks.flags,
            Setbacks.total,
            Setbacks.lastDist,
            ago < 0L ? "never" : ago + "ms"
         )
      );
   }

   private boolean serverRayHits(LocalPlayer player) {
      if (this.target == null) {
         return false;
      } else if (this.rotation.is("None")) {
         return Minecraft.getInstance().hitResult instanceof EntityHitResult hit && hit.getEntity() == this.target;
      } else if (this.lastSentYaw == Float.MAX_VALUE) {
         return false;
      } else {
         Vec3 eye = player.getEyePosition();
         AABB box = this.target.getBoundingBox();
         if (box.contains(eye.x, eye.y, eye.z)) {
            return true;
         } else {
            AABB previous = box.move(this.target.xo - this.target.getX(), this.target.yo - this.target.getY(), this.target.zo - this.target.getZ());
            double worst = Math.max(RotationUtils.closestPoint(box, eye).distanceTo(eye), RotationUtils.closestPoint(previous, eye).distanceTo(eye));
            if (worst > 2.9) {
               return false;
            } else {
               Vec3 end = eye.add(RotationUtils.dir(this.lastSentYaw, this.lastSentPitch).scale(3.0));
               return box.clip(eye, end).isPresent() || previous.clip(eye, end).isPresent();
            }
         }
      }
   }

   private Entity findTarget(LocalPlayer player, ClientLevel level) {
      Vec3 eye = player.getEyePosition();
      double maxRange = this.range.get();
      double halfFov = this.fov.get() / 2.0;
      boolean walls = this.throughWalls.get();
      double hitReach = this.reach.get();
      Entity previous = this.target;
      Candidate best = null;
      Scan scan = Scan.of(level, player);
      if (this.players.get()) {
         for (Player other : scan.players) {
            if (attackable(other, scan)) {
               double distance = this.candidateDist(other, other.getBoundingBox(), eye, player, maxRange, halfFov, walls);
               if (distance != Double.MAX_VALUE) {
                  best = better(best, new Candidate(other, 0, distance <= hitReach ? 0 : 1, effectiveHealth(other), distance), previous);
               }
            }
         }
      }

      if (this.enemies.get() && !LocationUtils.inTown()) {
         for (Interaction interaction : scan.interactions) {
            if (TargetKind.classify(interaction, level, scan) == TargetKind.ENEMY) {
               double distance = this.candidateDist(interaction, interaction.getBoundingBox(), eye, player, maxRange, halfFov, walls);
               if (distance != Double.MAX_VALUE) {
                  best = better(best, new Candidate(interaction, 1, distance <= hitReach ? 0 : 1, 0.0F, distance), previous);
               }
            }
         }
      }

      return best == null ? null : best.entity();
   }

   private static Candidate better(Candidate current, Candidate next, Entity previous) {
      if (current == null) {
         return next;
      } else if (next.tier() != current.tier()) {
         return next.tier() < current.tier() ? next : current;
      } else if (next.reachTier() != current.reachTier()) {
         return next.reachTier() < current.reachTier() ? next : current;
      } else if (Math.abs(next.health() - current.health()) > 1.0F) {
         return next.health() < current.health() ? next : current;
      } else if (next.entity() == previous) {
         return next;
      } else if (current.entity() == previous) {
         return current;
      } else {
         return next.distance() < current.distance() ? next : current;
      }
   }

   private static float effectiveHealth(LivingEntity living) {
      return living.getHealth() + living.getAbsorptionAmount();
   }

   private static boolean attackable(Player other, Scan scan) {
      return other.isAlive()
         && other.getPose() != Pose.DYING
         && !other.isSpectator()
         && !AntiBotModule.isTeammate(other)
         && !AntiBotModule.isBot(other)
         && !scan.isDowned(other);
   }

   private double candidateDist(Entity entity, AABB box, Vec3 eye, LocalPlayer player, double maxRange, double halfFov, boolean walls) {
      double distance = RotationUtils.closestPoint(box, eye).distanceTo(eye);
      if (distance > maxRange) {
         return Double.MAX_VALUE;
      } else {
         float[] look = RotationUtils.look(eye, box.getCenter());
         if (RotationUtils.angleBetween(look[0], look[1], player.getYRot(), player.getXRot()) > halfFov) {
            return Double.MAX_VALUE;
         } else {
            return !walls && !player.hasLineOfSight(entity) ? Double.MAX_VALUE : distance;
         }
      }
   }

   private static boolean swapToWeapon(LocalPlayer player) {
      Inventory inventory = player.getInventory();
      int best = inventory.getSelectedSlot();
      double bestDamage = weaponScore(inventory.getItem(best));

      for (int slot = 0; slot < 9; slot++) {
         double score = weaponScore(inventory.getItem(slot));
         if (score > bestDamage) {
            best = slot;
            bestDamage = score;
         }
      }

      if (best == inventory.getSelectedSlot()) {
         return false;
      } else {
         inventory.setSelectedSlot(best);
         return true;
      }
   }

   private static double weaponScore(ItemStack stack) {
      if (stack.isEmpty()) {
         return 0.0;
      } else {
         double[] damage = new double[]{0.0};
         stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_DAMAGE)) {
               damage[0] += modifier.amount();
            }
         });
         return damage[0];
      }
   }

   private void standDown() {
      SilentAim.clear();
      this.scheduledHit = 0L;
      this.target = null;
      this.curYaw = Float.MAX_VALUE;
      this.lastSentYaw = Float.MAX_VALUE;
      this.yawRemainder = 0.0F;
      this.pitchRemainder = 0.0F;
   }

   private float factor(double speed) {
      if (speed <= 0.0) {
         return 0.0F;
      } else {
         double softened = 1.0 - this.smoothing.get() / 150.0;
         return (float)Math.max(0.0, Math.min(0.55, speed * 0.06 * softened));
      }
   }
}
