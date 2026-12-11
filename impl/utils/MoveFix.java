package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.modules.movement.MoveFixModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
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
public final class MoveFix {
   private MoveFix() {
   }

   public static double direction(float yawDegrees, double forward, double strafe) {
      float yaw = yawDegrees;
      if (forward < 0.0) {
         yaw = yawDegrees + 180.0F;
      }

      float factor = 1.0F;
      if (forward < 0.0) {
         factor = -0.5F;
      } else if (forward > 0.0) {
         factor = 0.5F;
      }

      if (strafe > 0.0) {
         yaw -= 90.0F * factor;
      } else if (strafe < 0.0) {
         yaw += 90.0F * factor;
      }

      return Math.toRadians(yaw);
   }

   public static int[] solve(float realYaw, float serverYaw, double forward, double strafe) {
      return solve(realYaw, serverYaw, forward, strafe, false);
   }

   public static int[] solve(float realYaw, float serverYaw, double forward, double strafe, boolean forwardOnly) {
      double intended = direction(realYaw, forward, strafe);
      int bestForward = forwardOnly ? 1 : 0;
      int bestStrafe = 0;
      double best = Double.MAX_VALUE;
      int forwardLow = forwardOnly ? 1 : -1;

      for (int candidateForward = forwardLow; candidateForward <= 1; candidateForward++) {
         for (int candidateStrafe = -1; candidateStrafe <= 1; candidateStrafe++) {
            if (candidateForward != 0 || candidateStrafe != 0) {
               double difference = Math.abs(Mth.wrapDegrees(Math.toDegrees(intended - direction(serverYaw, candidateForward, candidateStrafe))));
               if (difference < best) {
                  best = difference;
                  bestForward = candidateForward;
                  bestStrafe = candidateStrafe;
               }
            }
         }
      }

      return new int[]{bestForward, bestStrafe};
   }

   public static int[] straight(float realYaw, float serverYaw, double forward, double strafe, double[] debt) {
      double intended = Math.toDegrees(direction(realYaw, forward, strafe));
      boolean keepForward = forward > 0.0 && Math.abs(Mth.wrapDegrees(intended - serverYaw)) <= 45.0;
      int forwardLow = keepForward ? 1 : -1;
      int bestForward = 0;
      int bestStrafe = 0;
      double bestError = 0.0;
      double best = Double.MAX_VALUE;

      for (int candidateForward = forwardLow; candidateForward <= 1; candidateForward++) {
         for (int candidateStrafe = -1; candidateStrafe <= 1; candidateStrafe++) {
            if (candidateForward != 0 || candidateStrafe != 0) {
               double error = Mth.wrapDegrees(intended - Math.toDegrees(direction(serverYaw, candidateForward, candidateStrafe)));
               double radians = Math.toRadians(error);
               double score = Math.abs(debt[0] + Math.sin(radians)) + (1.0 - Math.cos(radians));
               if (score < best) {
                  best = score;
                  bestForward = candidateForward;
                  bestStrafe = candidateStrafe;
                  bestError = error;
               }
            }
         }
      }

      debt[0] = Math.clamp(debt[0] + Math.sin(Math.toRadians(bestError)), -1.0, 1.0);
      return new int[]{bestForward, bestStrafe};
   }

   public static float impulse(boolean positive, boolean negative) {
      return positive == negative ? 0.0F : (positive ? 1.0F : -1.0F);
   }

   public static Input reportSprint(Input current) {
      MoveFixModule module = MoveFixModule.I;
      if (module != null && module.isEnabled() && module.holding() && !current.sprint()) {
         LocalPlayer player = Minecraft.getInstance().player;
         return player != null && (player.isSprinting() || module.spinSprint())
            ? new Input(current.forward(), current.backward(), current.left(), current.right(), current.jump(), current.shift(), true)
            : current;
      } else {
         return current;
      }
   }
}
