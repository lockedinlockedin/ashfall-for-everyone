package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.movement.VelocityModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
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
public final class Velocity {
   private static final double MIN_HORIZONTAL_KB = 0.05;
   private static final double WINDOW_END_SPEED = 0.06;
   private static final int COMBO_WINDOW = 20;
   private static final float AIR_ACCEL = 0.02F;
   private static final float AIR_ACCEL_SPRINTING = 0.026F;
   private static final float SPRINT_MULTIPLIER = 1.3F;
   private static final double SPRINT_TRAVEL = 0.28;
   private static final float[][] DIRECTIONS = new float[][]{
      {0.0F, 0.0F}, {0.0F, 1.0F}, {0.0F, -1.0F}, {1.0F, 0.0F}, {-1.0F, 0.0F}, {1.0F, 1.0F}, {1.0F, -1.0F}, {-1.0F, 1.0F}, {-1.0F, -1.0F}
   };
   private static int ticksLeft;
   private static int groundTicks;
   private static int ticksSinceKb = Integer.MAX_VALUE;
   private static int comboHits;
   private static double kbDirX;
   private static double kbDirZ;
   private static double windowKb;
   private static double startX;
   private static double startZ;
   private static double actualPeak;
   private static int windowTicks;
   private static double slackUsed;
   private static double heldX;
   private static double heldZ;
   private static boolean holdingKb;
   private static double testPeak;
   private static int testHits;

   private Velocity() {
   }

   public static void onKnockback(Vec3 knockback) {
      testHits++;
      VelocityModule module = VelocityModule.I;
      if (module != null && module.isEnabled()) {
         double horizontal = Math.sqrt(knockback.x * knockback.x + knockback.z * knockback.z);
         if (!(horizontal < 0.05)) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
               report();
               comboHits = ticksSinceKb <= 20 ? comboHits + 1 : 1;
               ticksSinceKb = 0;
               ticksLeft = module.duration();
               groundTicks = module.duration();
               kbDirX = knockback.x / horizontal;
               kbDirZ = knockback.z / horizontal;
               windowKb = horizontal;
               actualPeak = 0.0;
               windowTicks = 0;
               startX = player.getX();
               startZ = player.getZ();
               slackUsed = 0.0;
               if (module.shaveLate() > 0.0) {
                  Vec3 velocity = player.getDeltaMovement();
                  heldX = velocity.x;
                  heldZ = velocity.z;
                  holdingKb = true;
                  player.setDeltaMovement(0.0, velocity.y, 0.0);
               }
            }
         }
      }
   }

   public static Input adjustInput(Input current, Input keyboard) {
      VelocityModule module = VelocityModule.I;
      if (module != null && module.isEnabled() && (ticksLeft > 0 || groundTicks > 0)) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null && !player.isPassenger() && player.isAlive()) {
            boolean jump = current.jump() && (!module.stayGrounded() || groundTicks <= 0);
            if (keyboard.forward() || keyboard.backward() || keyboard.left() || keyboard.right()) {
               ticksLeft = 0;
            }

            if (ticksLeft > 0 && module.counterStrafe()) {
               Vec3 velocity = player.getDeltaMovement();
               double close = closingSpeed(module);
               double targetX = -kbDirX * close;
               double targetZ = -kbDirZ * close;
               float yaw = player.getYRot() * (float) (Math.PI / 180.0);
               float sin = Mth.sin(yaw);
               float cos = Mth.cos(yaw);
               boolean onGround = player.onGround();
               float walk = player.isSprinting() ? player.getSpeed() / 1.3F : player.getSpeed();
               float[] best = DIRECTIONS[0];
               double bestError = Double.MAX_VALUE;

               for (float[] direction : DIRECTIONS) {
                  boolean sprints = direction[1] > 0.0F;
                  double accel = onGround ? (sprints ? walk * 1.3F : walk) : (sprints ? 0.026F : 0.02F);
                  double length = Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1]);
                  double strafe = length == 0.0 ? 0.0 : direction[0] / length * accel;
                  double forward = length == 0.0 ? 0.0 : direction[1] / length * accel;
                  double worldX = strafe * cos - forward * sin;
                  double worldZ = forward * cos + strafe * sin;
                  double errorX = velocity.x + worldX - targetX;
                  double errorZ = velocity.z + worldZ - targetZ;
                  double error = errorX * errorX + errorZ * errorZ;
                  if (error < bestError) {
                     bestError = error;
                     best = direction;
                  }
               }

               boolean forward = best[1] > 0.0F;
               return new Input(forward, best[1] < 0.0F, best[0] > 0.0F, best[0] < 0.0F, jump, current.shift(), forward || current.sprint());
            } else {
               return jump == current.jump()
                  ? current
                  : new Input(current.forward(), current.backward(), current.left(), current.right(), jump, current.shift(), current.sprint());
            }
         } else {
            ticksLeft = 0;
            groundTicks = 0;
            return current;
         }
      } else {
         return current;
      }
   }

   public static boolean windowOpen() {
      return ticksLeft > 0;
   }

   public static double testPeak() {
      return testPeak;
   }

   public static int testHits() {
      return testHits;
   }

   public static void testReset() {
      testPeak = 0.0;
      testHits = 0;
   }

   public static void onTravel(LocalPlayer player) {
      VelocityModule module = VelocityModule.I;
      if (module != null && module.isEnabled()) {
         if (groundTicks > 0) {
            groundTicks--;
         }

         if (ticksSinceKb < Integer.MAX_VALUE) {
            ticksSinceKb++;
         }

         if (holdingKb) {
            holdingKb = false;
            double keep = 1.0 - module.shaveLate() / 100.0;
            Vec3 velocity = player.getDeltaMovement();
            player.setDeltaMovement(velocity.x + heldX * keep, velocity.y, velocity.z + heldZ * keep);
            if (module.debug()) {
               Logger.info(String.format(Locale.ROOT, "velocity shave-late held=%.3f/%.3f kept=%.0f%%", heldX, heldZ, keep * 100.0));
            }
         }

         crowdShave(player, module);
         if (ticksLeft > 0) {
            ticksLeft--;
            windowTicks++;
            actualPeak = Math.max(actualPeak, (player.getX() - startX) * kbDirX + (player.getZ() - startZ) * kbDirZ);
            testPeak = Math.max(testPeak, actualPeak);
            Vec3 velocity = player.getDeltaMovement();
            double outward = velocity.x * kbDirX + velocity.z * kbDirZ;
            if (outward < 0.06 && (player.onGround() || closingSpeed(module) <= 0.0)) {
               ticksLeft = 0;
            }
         }
      } else {
         ticksLeft = 0;
         groundTicks = 0;
      }
   }

   private static void crowdShave(LocalPlayer player, VelocityModule module) {
      if (module.crowdSlack() && ticksLeft > 0) {
         CrowdSlack.sample(player);
         if (CrowdSlack.peak() > 0) {
            double budget = CrowdSlack.budget() * (module.crowdStrength() / 100.0);
            Vec3 velocity = player.getDeltaMovement();
            double x = shaveAxis(velocity.x, kbDirX, budget);
            double z = shaveAxis(velocity.z, kbDirZ, budget);
            CrowdSlack.claim(Math.abs(velocity.x - x), Math.abs(velocity.z - z));
            slackUsed = slackUsed + (Math.abs(velocity.x - x) + Math.abs(velocity.z - z));
            player.setDeltaMovement(x, velocity.y, z);
         }
      }
   }

   private static double shaveAxis(double component, double awayDir, double budget) {
      if (awayDir != 0.0 && !(budget <= 0.0)) {
         double sign = Math.signum(awayDir);
         double outward = component * sign;
         return outward <= 0.0 ? component : component - Math.min(budget, outward) * sign;
      } else {
         return component;
      }
   }

   private static double closingSpeed(VelocityModule module) {
      return comboHits < 2 ? 0.0 : 0.28 * (module.closeIn() / 100.0);
   }

   private static void report() {
      VelocityModule module = VelocityModule.I;
      if (module != null && module.debug() && !(windowKb <= 0.0) && windowTicks >= 3) {
         Logger.info(
            String.format(
               Locale.ROOT,
               "velocity kb=%.3f, pushed=%.3f blocks, ticks=%d, combo=%d, slack=%.3f (%d ent)",
               windowKb,
               actualPeak,
               windowTicks,
               comboHits,
               slackUsed,
               CrowdSlack.peak()
            )
         );
      }
   }
}
