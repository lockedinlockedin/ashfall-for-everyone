package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class AntiFireballModule extends Module {
   public static AntiFireballModule I;
   private static final double HARD_REACH = 3.0;
   private static final double REACH_SAFETY = 0.1;
   private static final int FRESH_TICKS = 2;
   private final NumberSetting range = this.register(
      new NumberSetting("Range", 3.0, 1.0, 3.0, 0.1, "m").describe("How close a fireball has to get before it gets hit.")
   );
   private final NumberSetting delay = this.register(
      new NumberSetting("Delay", 100.0, 0.0, 500.0, 10.0, "ms").describe("The shortest gap between two hits, so a volley isn't swatted all at once.")
   );
   private final BooleanSetting onlyClosing = this.register(
      new BooleanSetting("Only Incoming", true).describe("Only hits fireballs that are coming at you, and leaves ones already going past.")
   );
   private final BooleanSetting blaze = this.register(new BooleanSetting("Blaze", true).describe("The small fireballs blazes shoot."));
   private final BooleanSetting charge = this.register(
      new BooleanSetting("Fire Charge", true).describe("The big exploding ones, thrown by players and shot by ghasts.")
   );
   private final BooleanSetting dragon = this.register(new BooleanSetting("Dragon", true).describe("The dragon's purple fireballs."));
   private int aimedId = -1;
   private long nextSwat;

   public AntiFireballModule() {
      super("Anti Fireball", "Hits incoming fireballs back the way they came", Category.COMBAT, -1);
      I = this;
      this.tag("bed wars", "sky wars", "ghast", "blaze", "fire charge", "deflect");
   }

   @Override
   protected void onDisable() {
      this.stand();
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player == null || level == null || minecraft.gameMode == null || minecraft.getConnection() == null || minecraft.screen != null) {
         this.stand();
      } else if (player.isUsingItem() || minecraft.gameMode.isDestroying() || Digs.sameTick()) {
         this.stand();
      } else if (MeleeAura.hitDueNextTick()) {
         this.stand();
      } else {
         AccessorLocalPlayer wire = (AccessorLocalPlayer)player;
         float sentYaw = wire.ashfall$lastSentYRot();
         float sentPitch = wire.ashfall$lastSentXRot();
         Vec3 sentEye = SilentAim.sentEye(player);
         long now = System.currentTimeMillis();
         Entity aimed = this.aimedId < 0 ? null : level.getEntity(this.aimedId);
         this.aimedId = -1;
         if (aimed != null && now >= this.nextSwat && this.admits(aimed, player) && this.serverRayHits(aimed, sentEye, sentYaw, sentPitch, player)) {
            this.swat(minecraft, player, aimed);
            this.stand();
         } else {
            Entity next = this.pick(player, level);
            if (next == null) {
               this.stand();
            } else if (!this.aimAt(player, next)) {
               this.stand();
            } else {
               this.aimedId = next.getId();
            }
         }
      }
   }

   private boolean aimAt(LocalPlayer player, Entity fireball) {
      Vec3 eye = player.getEyePosition();
      AABB box = fireball.getBoundingBox().move(fireball.getDeltaMovement());
      double bound = this.bound(fireball, player);
      Vec3 centre = box.getCenter();
      Vec3 aim = eye.distanceTo(centre) <= bound ? centre : RotationUtils.closestPoint(box, eye);
      float[] look = RotationUtils.look(eye, aim);
      return SilentAim.set(RotationUtils.continuous(player, look[0]), look[1], this, true);
   }

   private Entity pick(LocalPlayer player, ClientLevel level) {
      Vec3 eye = player.getEyePosition();
      AABB search = player.getBoundingBox().inflate(this.range.get() + 2.0);
      Entity best = null;
      double bestDistance = Double.MAX_VALUE;

      for (Entity entity : level.getEntities(player, search)) {
         if (this.admits(entity, player)) {
            AABB box = entity.getBoundingBox().move(entity.getDeltaMovement());
            double distance = RotationUtils.closestPoint(box, eye).distanceTo(eye);
            if (!(distance > this.bound(entity, player)) && !(distance >= bestDistance)) {
               bestDistance = distance;
               best = entity;
            }
         }
      }

      return best;
   }

   private boolean admits(Entity entity, LocalPlayer player) {
      if (entity instanceof AbstractHurtingProjectile fireball && entity.isAlive() && !entity.isRemoved()) {
         boolean wanted = switch (fireball) {
            case SmallFireball ignored -> this.blaze.get();
            case LargeFireball ignoredx -> this.charge.get();
            case DragonFireball ignoredxx -> this.dragon.get();
            default -> false;
         };
         if (!wanted || fireball.tickCount < 2) {
            return false;
         } else if (fireball.getOwner() == player) {
            return false;
         } else {
            return this.onlyClosing.get() && !closing(fireball, player) ? false : player.hasLineOfSight(fireball);
         }
      } else {
         return false;
      }
   }

   private static boolean closing(Entity fireball, LocalPlayer player) {
      Vec3 toward = player.getEyePosition().subtract(fireball.position());
      return fireball.getDeltaMovement().dot(toward) > 0.0;
   }

   private double bound(Entity fireball, LocalPlayer player) {
      return Math.min(this.range.get(), 3.0) - this.margin(fireball, player);
   }

   private double margin(Entity fireball, LocalPlayer player) {
      return 0.1 + (closing(fireball, player) ? 0.0 : fireball.getDeltaMovement().length());
   }

   private boolean serverRayHits(Entity fireball, Vec3 eye, float yaw, float pitch, LocalPlayer player) {
      AABB box = fireball.getBoundingBox();
      double bound = this.bound(fireball, player);
      Vec3 look = RotationUtils.dir(yaw, pitch);
      Vec3 end = eye.add(look.scale(3.0));
      double dx = fireball.xOld - fireball.getX();
      double dy = fireball.yOld - fireball.getY();
      double dz = fireball.zOld - fireball.getZ();

      for (double t = 0.0; t <= 1.0; t += 0.25) {
         AABB at = box.move(dx * t, dy * t, dz * t);
         if (at.contains(eye)) {
            return true;
         }

         Optional<Vec3> hit = at.clip(eye, end);
         if (hit.isPresent() && ((Vec3)hit.get()).distanceTo(eye) <= bound) {
            return true;
         }
      }

      return false;
   }

   private void swat(Minecraft minecraft, LocalPlayer player, Entity fireball) {
      minecraft.gameMode.attack(player, fireball);
      player.swing(InteractionHand.MAIN_HAND);
      this.nextSwat = System.currentTimeMillis() + (long)this.delay.get();
   }

   private void stand() {
      this.aimedId = -1;
      SilentAim.release(this);
   }
}
