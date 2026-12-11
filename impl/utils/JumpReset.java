package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.combat.JumpResetModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Input;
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
public final class JumpReset {
   private static final double MIN_GAIN = 0.03;
   private static final double MIN_UPWARD = 0.3;
   private static final double SPRINT_BOOST = 0.2;
   private static boolean pending;
   private static double kbX;
   private static double kbZ;

   private JumpReset() {
   }

   public static void onKnockback(Vec3 knockback) {
      JumpResetModule module = JumpResetModule.I;
      if (module == null || !module.isEnabled()) {
         pending = false;
      } else if (!(knockback.y < 0.3)) {
         kbX = knockback.x;
         kbZ = knockback.z;
         pending = true;
      }
   }

   public static Input adjustInput(Input current) {
      if (!pending) {
         return current;
      } else {
         pending = false;
         JumpResetModule module = JumpResetModule.I;
         if (module != null && module.isEnabled() && !current.jump()) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null
               || !player.onGround()
               || !player.isSprinting()
               || player.isPassenger()
               || player.isInWater()
               || player.isInLava()
               || player.onClimbable()
               || player.getAbilities().flying
               || player.hasEffect(MobEffects.JUMP_BOOST)) {
               return current;
            } else if (module.inCombatOnly() && !KeepSprint.inCombat()) {
               return current;
            } else {
               double gain = gain(player.getYRot());
               if (gain < 0.03) {
                  return current;
               } else if (module.chance() < 100.0 && Math.random() * 100.0 >= module.chance()) {
                  return current;
               } else {
                  if (module.debug()) {
                     Logger.info(String.format(Locale.ROOT, "jump reset kb=%.3f gain=%.0f%% yaw=%.1f", Math.hypot(kbX, kbZ), gain * 100.0, player.getYRot()));
                  }

                  return new Input(current.forward(), current.backward(), current.left(), current.right(), true, current.shift(), current.sprint());
               }
            }
         } else {
            return current;
         }
      }
   }

   static double gain(float yaw) {
      double kb = Math.hypot(kbX, kbZ);
      if (kb < 1.0E-6) {
         return 0.0;
      } else {
         float radians = yaw * (float) (Math.PI / 180.0);
         double x = kbX - Mth.sin(radians) * 0.2;
         double z = kbZ + Mth.cos(radians) * 0.2;
         return (kb - Math.hypot(x, z)) / kb;
      }
   }
}
