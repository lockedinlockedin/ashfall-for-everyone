package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.impl.dungeon.practice.LavaBounce.Launch;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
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
final class LavaBounce {
   private static final float SUPER_PITCH = -40.0F;
   private static final double SUPER_LAUNCH = 3.0375;
   private static final double NORMAL_LAUNCH = 2.25;
   private static final int COOLDOWN = 10;
   private static final int TIMEOUT = 60;
   private static final double RISE = 0.5;
   private final PracticeSession session;
   private final Map<UUID, Launch> last = new HashMap();
   private final Map<UUID, Integer> due = new HashMap();

   LavaBounce(PracticeSession session) {
      this.session = session;
   }

   void tick(int now) {
      for (ServerPlayer player : this.session.level.players()) {
         UUID id = player.getUUID();
         Integer at = (Integer)this.due.get(id);
         if (at != null && at <= now) {
            this.due.remove(id);
            double launch = player.getXRot() <= -40.0F ? 3.0375 : 2.25;
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, launch, motion.z);
            player.hurtMarked = true;
         }

         BlockPos feet = player.blockPosition();
         if (!player.isSpectator() && !player.getAbilities().flying && inArena(player) && this.session.level.getFluidState(feet).is(FluidTags.LAVA)) {
            Launch before = (Launch)this.last.get(id);
            if (before == null || mayRelaunch(player, before, now)) {
               this.last.put(id, new Launch(now, player.getY(), feet.immutable()));
               player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.0F, 1.0F);
               this.due.put(id, now + 1);
            }
         } else {
            this.last.remove(id);
         }
      }
   }

   private static boolean mayRelaunch(ServerPlayer player, Launch before, int now) {
      int age = now - before.tick();
      if (age < 10) {
         return false;
      } else {
         return !player.blockPosition().equals(before.block()) ? true : player.getY() > before.y() + 0.5 || age >= 60;
      }
   }

   private static boolean inArena(ServerPlayer player) {
      return player.getX() >= -8.0
         && player.getX() <= 134.0
         && player.getY() >= 0.0
         && player.getY() <= 254.0
         && player.getZ() >= -8.0
         && player.getZ() <= 147.0;
   }
}
