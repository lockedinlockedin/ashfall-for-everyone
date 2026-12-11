package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.impl.dungeon.practice.Launchers.Kind;
import com.notmeower.client.impl.dungeon.practice.Launchers.Shot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
final class Launchers {
   private static final double BONZO_SPEED = 1.5;
   private static final double JERRY_SPEED = 0.6666666666666666;
   private static final double BONZO_ALONG = 1.52552;
   private static final double BONZO_UP = 0.5;
   private static final double JERRY_ALONG = 0.446;
   private static final double JERRY_UP = 0.6;
   private static final double REACH = 3.5;
   private static final int MAX_TICKS = 100;
   private final PracticeSession session;
   private final List<Shot> shots = new ArrayList();

   Launchers(PracticeSession session) {
      this.session = session;
   }

   void bonzo(ServerPlayer player) {
      this.fire(player, Kind.BONZO, 1.5);
      this.session.level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WIND_CHARGE_THROW, SoundSource.PLAYERS, 1.0F, 1.0F);
   }

   void jerry(ServerPlayer player) {
      this.fire(player, Kind.JERRY, 0.6666666666666666);
      this.session.level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 1.0F, 1.0F);
   }

   private void fire(ServerPlayer player, Kind kind, double speed) {
      this.shots.add(new Shot(player.getUUID(), kind, player.getEyePosition(), player.getLookAngle().scale(speed)));
   }

   void tick() {
      ServerLevel level = this.session.level;
      Iterator<Shot> each = this.shots.iterator();

      while (each.hasNext()) {
         Shot shot = (Shot)each.next();
         if (level.getEntity(shot.owner) instanceof ServerPlayer player && ++shot.age <= 100) {
            Vec3 next = shot.at.add(shot.velocity);
            HitResult block = level.clip(new ClipContext(shot.at, next, Block.COLLIDER, Fluid.NONE, player));
            Vec3 end = block.getType() == Type.MISS ? next : block.getLocation();
            EntityHitResult mob = ProjectileUtil.getEntityHitResult(
               level,
               player,
               shot.at,
               end,
               new AABB(shot.at, end).inflate(0.3),
               entity -> entity instanceof LivingEntity
                  && !(entity instanceof Player)
                  && !(entity instanceof ArmorStand)
                  && entity.isPickable()
                  && !entity.isSpectator(),
               0.3F
            );
            Vec3 burst = mob != null ? mob.getLocation() : (block.getType() != Type.MISS ? block.getLocation() : null);
            if (burst == null) {
               shot.at = next;
               level.sendParticles(
                  shot.kind == Kind.BONZO ? ParticleTypes.GUST_EMITTER_SMALL : ParticleTypes.HAPPY_VILLAGER, next.x, next.y, next.z, 1, 0.0, 0.0, 0.0, 0.0
               );
            } else {
               each.remove();
               this.burst(level, player, shot, burst);
            }
         } else {
            each.remove();
         }
      }
   }

   private void burst(ServerLevel level, ServerPlayer player, Shot shot, Vec3 at) {
      if (shot.kind == Kind.BONZO) {
         level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y, at.z, 64, 0.0, 0.0, 0.0, 0.75);
         level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 32, 0.0, 0.0, 0.0, 2.0);
         level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 2.0F, 1.0F);
      } else {
         level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 12, 0.2, 0.2, 0.2, 0.02);
      }

      if (!(player.position().distanceToSqr(at) > 12.25)) {
         Vec3 away = new Vec3(player.getX() - at.x, 0.0, player.getZ() - at.z);
         away = away.lengthSqr() < 1.0E-8 ? Vec3.ZERO : away.normalize();
         Vec3 launch;
         if (shot.kind == Kind.BONZO) {
            launch = new Vec3(away.x * 1.52552, 0.5, away.z * 1.52552);
         } else {
            double speed = shot.velocity.length();
            double cosPitch = speed > 1.0E-6 ? Math.hypot(shot.velocity.x, shot.velocity.z) / speed : 0.0;
            launch = new Vec3(away.x * 0.446 * cosPitch, 0.6, away.z * 0.446 * cosPitch);
         }

         player.setOnGround(false);
         player.setDeltaMovement(launch);
         player.hurtMarked = true;
      }
   }

   void reset() {
      this.shots.clear();
   }
}
