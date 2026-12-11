package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.dungeon.practice.SpiritBats.Flying;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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
final class SpiritBats {
   static final double SPEED = 1.0;
   static final int LIFETIME = 200;
   private static final double HIT_RANGE = 1.0;
   private final PracticeSession session;
   private final List<Flying> flying = new ArrayList();

   SpiritBats(PracticeSession session) {
      this.session = session;
   }

   void fire(ServerPlayer player) {
      ServerLevel level = this.session.level;
      Bat bat = (Bat)EntityType.BAT.create(level, EntitySpawnReason.COMMAND);
      if (bat != null) {
         Vec3 eye = player.getEyePosition();
         bat.snapTo(eye.x, eye.y - 0.65, eye.z, player.getYRot(), player.getXRot());
         bat.setNoAi(true);
         bat.setNoGravity(true);
         bat.setInvulnerable(true);
         bat.setSilent(true);
         bat.setResting(false);
         bat.addTag("ashfall_practice_pass_through");
         level.addFreshEntity(bat);
         this.flying.add(new Flying(bat, player.getUUID()));
         if (Debug.on("practice-sceptre")) {
            Debug.log(
               "practice-sceptre",
               String.format(
                  Locale.ROOT,
                  "bat out from eye %.2f,%.2f,%.2f yaw %.1f pitch %.1f (tick %d)",
                  eye.x,
                  eye.y,
                  eye.z,
                  player.getYRot(),
                  player.getXRot(),
                  level.getServer().getTickCount()
               )
            );
         }
      }
   }

   void tick() {
      ServerLevel level = this.session.level;
      Iterator<Flying> it = this.flying.iterator();

      while (it.hasNext()) {
         Flying one = (Flying)it.next();
         Bat bat = one.bat;
         Player owner = level.getPlayerByUUID(one.owner);
         if (bat.isAlive() && owner != null) {
            Vec3 at = bat.position();
            Vec3 burst;
            String why;
            if (one.age++ >= 200) {
               burst = at;
               why = "its lifetime";
            } else {
               Vec3 next = at.add(owner.getViewVector(1.0F).normalize().scale(1.0));
               LivingEntity struck = mobNear(level, bat, next);
               if (struck != null) {
                  burst = next;
                  why = struck.getType().toShortString() + " " + struck.getName().getString();
               } else {
                  if (!solid(level, next)) {
                     level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
                     Vec3 toward = next.subtract(at);
                     float yaw = (float)(Math.toDegrees(Math.atan2(toward.z, toward.x)) - 90.0);
                     bat.snapTo(next.x, next.y, next.z, yaw, 0.0F);
                     continue;
                  }

                  burst = next;
                  why = "a block";
               }
            }

            bat.discard();
            it.remove();
            if (Debug.on("practice-sceptre")) {
               Debug.log(
                  "practice-sceptre",
                  String.format(
                     Locale.ROOT,
                     "bat burst at %.1f,%.1f,%.1f after %d ticks, on %s (tick %d)",
                     burst.x,
                     burst.y,
                     burst.z,
                     one.age,
                     why,
                     level.getServer().getTickCount()
                  )
               );
            }

            ItemAbilities.burst(level, owner, burst, 6.0);
         } else {
            bat.discard();
            it.remove();
         }
      }
   }

   void clear() {
      for (Flying one : this.flying) {
         one.bat.discard();
      }

      this.flying.clear();
   }

   private static boolean solid(ServerLevel level, Vec3 at) {
      BlockPos pos = BlockPos.containing(at);
      return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
   }

   private static LivingEntity mobNear(ServerLevel level, Bat bat, Vec3 point) {
      Iterator var3 = level.getEntitiesOfClass(
            LivingEntity.class,
            new AABB(point, point).inflate(1.0),
            entity -> entity != bat && !(entity instanceof Player) && !(entity instanceof ArmorStand) && !(entity instanceof Bat) && entity.isAlive()
         )
         .iterator();
      return var3.hasNext() ? (LivingEntity)var3.next() : null;
   }
}
