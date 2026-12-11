package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.movement.BunnyhopModule;
import com.notmeower.client.mixin.AccessorLivingEntity;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Input;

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
public final class Bunnyhop {
   private static final double DEBUG_MIN_SPEED = 0.05;
   private static final int DEBUG_INTERVAL = 20;
   private static double lastX;
   private static double lastZ;
   private static boolean haveLast;
   private static double debugDistance;
   private static int debugTicks;

   private Bunnyhop() {
   }

   public static Input adjustInput(Input current) {
      BunnyhopModule module = BunnyhopModule.I;
      if (module != null && module.isEnabled()) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player == null) {
            haveLast = false;
            return current;
         } else {
            measure(player, module);
            boolean forwardImpulse = current.forward() && !current.backward();
            boolean sprint = current.sprint() || module.holdSprint() && !player.hasEffect(MobEffects.BLINDNESS);
            boolean context = forwardImpulse && canBhop(player, current);
            boolean jump = current.jump() || module.autoJump() && context && player.onGround() && player.isSprinting();
            if (module.autoJump() && context && ((AccessorLivingEntity)player).ashfall$getNoJumpDelay() > 1) {
               jump = false;
            }

            return sprint == current.sprint() && jump == current.jump()
               ? current
               : new Input(current.forward(), current.backward(), current.left(), current.right(), jump, current.shift(), sprint);
         }
      } else {
         haveLast = false;
         return current;
      }
   }

   private static boolean canBhop(LocalPlayer player, Input current) {
      return !current.shift()
         && !player.isPassenger()
         && !player.getAbilities().flying
         && !player.isInWater()
         && !player.isInLava()
         && !player.onClimbable()
         && !KeepSprint.inCombat();
   }

   private static void measure(LocalPlayer player, BunnyhopModule module) {
      if (!module.debug()) {
         haveLast = false;
      } else {
         double x = player.getX();
         double z = player.getZ();
         if (haveLast) {
            double dx = x - lastX;
            double dz = z - lastZ;
            debugDistance = debugDistance + Math.sqrt(dx * dx + dz * dz);
            if (++debugTicks >= 20) {
               double perTick = debugDistance / debugTicks;
               if (perTick >= 0.05) {
                  Logger.info(
                     String.format(Locale.ROOT, "bunnyhop speed=%.4f blocks/tick, sprinting=%s, ground=%s", perTick, player.isSprinting(), player.onGround())
                  );
               }

               debugDistance = 0.0;
               debugTicks = 0;
            }
         }

         lastX = x;
         lastZ = z;
         haveLast = true;
      }
   }
}
