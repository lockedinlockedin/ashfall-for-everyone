package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public final class FullStop {
   private static final double STOP_FLOOR = 0.01;
   private static final int MAX_STOPPING_TICKS = 60;
   private static final double FALL_BUDGET_PER_SPEED = 14.0;
   private static final double MIN_FALL_BUDGET = 3.0;
   private static final int DRIP_INTERVAL = 34;
   private static final int[][] DIRECTIONS = new int[][]{{0, 0}, {0, 1}, {0, -1}, {1, 0}, {-1, 0}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
   private static final double AIR_ACCEL = 0.02;
   private static final double INPUT_FRICTION = 0.98;
   private static final double SNEAKING_SPEED = 0.3;
   private static final double GROUND_FRICTION = 0.546000082;
   private static final double AIR_FRICTION = 0.91;
   private static FullStop.Phase phase = FullStop.Phase.OFF;
   private static int stoppingTicks;
   private static final int ARM_TICKS = 1;
   private static int heldTicks;
   private static int frozenTicks;
   private static boolean dripping;
   private static boolean frozen;
   private static Vec3 heldVelocity = Vec3.ZERO;
   private static final int MAX_BURST_TICKS = 20;
   private static volatile FullStop.AirMode airMode = FullStop.AirMode.COUNTER;
   private static boolean burstDone;
   private static volatile Input burstInput;
   private static int drips;
   private static double stopStartY;
   private static double fallBudget;
   private static volatile boolean routeHold;
   private static int sinceRouteTick;
   private static final int GRACE_TICKS = 10;
   private static int routeSetbacksAt;
   private static final FullStop.Hooks HOOKS = new FullStop.Hooks();
   private static Double targetX;
   private static Double targetZ;
   private static final double TICK_COST_IN_BLOCKS = 0.02;
   private static final double RETURN_REACH = 1.5;
   private static final double RETURN_SPEED = 0.35;
   private static final int FINISH_TICKS = 20;

   private FullStop() {
   }

   public static void install() {
      AshFallClient.eventBus.register(HOOKS);
   }

   public static boolean engageForRoute(LocalPlayer player, FullStop.AirMode mode, double x, double z) {
      if (engaged()) {
         return false;
      } else {
         setAirMode(mode);
         engage(player);
         routeHold = true;
         sinceRouteTick = 0;
         routeSetbacksAt = Setbacks.total;
         aimBrakeAt(x, z);
         return true;
      }
   }

   public static boolean routeHolding() {
      return routeHold;
   }

   public static boolean routeTick(LocalPlayer player) {
      if (!routeHold) {
         return false;
      } else {
         sinceRouteTick = 0;
         if (Setbacks.total != routeSetbacksAt) {
            Logger.info("p3 stop released, reason=server moved you");
            release();
            return false;
         } else if (player.isDeadOrDying()) {
            release();
            return false;
         } else {
            onClientTick(player);
            return true;
         }
      }
   }

   public static void releaseRoute() {
      if (routeHold) {
         release();
      }
   }

   public static void onKnockback() {
      if (routeHold) {
         Logger.info("p3 stop released, reason=knockback");
         release();
      }
   }

   public static void onPositionCorrection() {
      if (routeHold) {
         Logger.info("p3 stop released, reason=server moved you");
         release();
      }
   }

   public static void setAirMode(FullStop.AirMode mode) {
      airMode = mode;
   }

   public static void aimBrakeAt(double x, double z) {
      targetX = x;
      targetZ = z;
   }

   public static boolean engaged() {
      return phase != FullStop.Phase.OFF;
   }

   public static boolean held() {
      return phase == FullStop.Phase.HELD;
   }

   public static int dripCount() {
      return drips;
   }

   public static void engage(LocalPlayer player) {
      if (phase == FullStop.Phase.OFF) {
         phase = !player.onGround() && airMode != FullStop.AirMode.COUNTER ? FullStop.Phase.HELD : FullStop.Phase.STOPPING;
         burstDone = false;
         burstInput = null;
         beginStopping(player);
         heldTicks = 0;
         frozenTicks = 0;
         drips = 0;
         dripping = false;
         frozen = false;
         heldVelocity = Vec3.ZERO;
      }
   }

   public static void release() {
      targetX = null;
      targetZ = null;
      routeHold = false;
      if (phase != FullStop.Phase.OFF) {
         phase = FullStop.Phase.OFF;
         frozen = false;
         dripping = false;
         burstInput = null;
         if (Blink.active()) {
            Blink.discard();
         }

         Blink.setHoldTickEnds(true);
      }
   }

   public static void onClientTick(LocalPlayer player) {
      if (phase != FullStop.Phase.OFF) {
         if (dripping) {
            dripping = false;
            frozenTicks = 0;
            if (frozen) {
               heldVelocity = player.getDeltaMovement();
               Blink.startCharge();
            }
         }

         if (phase == FullStop.Phase.STOPPING) {
            stoppingTicks++;
            Vec3 velocity = player.getDeltaMovement();
            boolean stopped = Math.hypot(velocity.x, velocity.z) < 0.01
               || stoppingTicks >= 60
               || airMode != FullStop.AirMode.COUNTER && !player.onGround() && stopStartY - player.getY() > fallBudget;
            if (stopped) {
               phase = FullStop.Phase.HELD;
               heldTicks = 0;
            }
         } else if (frozen && player.onGround()) {
            frozen = false;
            if (Blink.active()) {
               Blink.discard();
            }

            Blink.setHoldTickEnds(true);
            Vec3 landed = player.getDeltaMovement();
            if (Math.hypot(landed.x, landed.z) >= 0.01) {
               phase = FullStop.Phase.STOPPING;
               beginStopping(player);
            }
         } else if (frozen) {
            frozenTicks++;
            if (!burstDone) {
               Vec3 velocity = player.getDeltaMovement();
               double speed = Math.hypot(velocity.x, velocity.z);
               if (speed < 0.01) {
                  burstDone = true;
               } else {
                  int needed = ticksToStop(speed);
                  if (frozenTicks >= needed) {
                     burst(player, needed);
                     return;
                  }
               }
            }

            if (frozenTicks >= 34) {
               Blink.discard();
               dripping = true;
               drips++;
            }
         } else if (!player.onGround() && airMode != FullStop.AirMode.COUNTER) {
            if (heldTicks++ >= 1) {
               frozen = true;
               heldVelocity = player.getDeltaMovement();
               frozenTicks = 0;
               Blink.setHoldTickEnds(!burstDone && Math.hypot(heldVelocity.x, heldVelocity.z) >= 0.01);
               Blink.startCharge();
            }
         }
      }
   }

   private static int ticksToStop(double speed) {
      double accel = 0.0196;
      double friction = 0.91;
      double velocity = speed;

      int ticks;
      for (ticks = 0; velocity >= 0.01 && ticks < 20; ticks++) {
         velocity = Math.max(0.0, velocity - accel) * friction;
      }

      return Math.max(1, ticks);
   }

   private static void burst(LocalPlayer player, int ticks) {
      Input counter = counterStrafe(player);
      burstInput = counter;
      frozen = false;

      try {
         Blink.dash(ticks, counter);
      } finally {
         burstInput = null;
         burstDone = true;
         Blink.setHoldTickEnds(false);
         if (airMode == FullStop.AirMode.STOP) {
            frozen = false;
            if (Blink.active()) {
               Blink.discard();
            }

            Blink.setHoldTickEnds(true);
            return;
         }

         frozen = true;
         heldVelocity = player.getDeltaMovement();
         frozenTicks = 0;
         dripping = true;
      }
   }

   private static void beginStopping(LocalPlayer player) {
      Vec3 velocity = player.getDeltaMovement();
      stopStartY = player.getY();
      stoppingTicks = 0;
      fallBudget = Math.max(3.0, 14.0 * Math.hypot(velocity.x, velocity.z));
   }

   public static boolean cancelTravel(LocalPlayer player) {
      if (frozen && !dripping) {
         player.setDeltaMovement(heldVelocity);
         return true;
      } else {
         return false;
      }
   }

   public static Input inputOverride(Input current) {
      if (phase == FullStop.Phase.OFF) {
         return null;
      } else {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player == null) {
            return null;
         } else if (burstInput != null) {
            return burstInput;
         } else {
            return phase == FullStop.Phase.HELD ? Input.EMPTY : counterStrafe(player);
         }
      }
   }

   public static Input counterStrafe(LocalPlayer player) {
      double full = counterAccel(player);
      float yaw = player.getYRot() * (float) (Math.PI / 180.0);
      Vec3 velocity = player.getDeltaMovement();
      boolean crouched = player.isCrouching();
      double[] best = targetX == null
         ? bestCounter(velocity.x, velocity.z, Mth.sin(yaw), Mth.cos(yaw), full, crouched)
         : aimedCounter(player, velocity, Mth.sin(yaw), Mth.cos(yaw), full, crouched);
      return new Input(best[3] > 0.0, best[3] < 0.0, best[2] > 0.0, best[2] < 0.0, false, best[4] != 0.0, false);
   }

   public static Vec3 stoppingPoint(LocalPlayer player) {
      double friction = player.onGround() ? 0.546000082 : 0.91;
      Vec3 velocity = player.getDeltaMovement();
      float yaw = player.getYRot() * (float) (Math.PI / 180.0);
      double[] rest = brakeRollout(velocity.x, velocity.z, Mth.sin(yaw), Mth.cos(yaw), counterAccel(player), friction, crouchedNextTick(player));
      return player.position().add(rest[0], 0.0, rest[1]);
   }

   private static boolean crouchedNextTick(LocalPlayer player) {
      return player.isShiftKeyDown();
   }

   private static double[] brakeRollout(double vx, double vz, float sin, float cos, double full, double friction, boolean crouched) {
      double x = 0.0;
      double z = 0.0;

      int ticks;
      for (ticks = 0; ticks < 60 && Math.hypot(vx, vz) >= 0.01; ticks++) {
         double[] next = bestCounter(vx, vz, sin, cos, full, crouched);
         crouched = next[4] != 0.0;
         vx = next[0];
         vz = next[1];
         x += vx;
         z += vz;
         vx *= friction;
         vz *= friction;
      }

      return new double[]{x, z, ticks};
   }

   private static double[] aimedCounter(LocalPlayer player, Vec3 velocity, float sin, float cos, double full, boolean crouched) {
      double friction = player.onGround() ? 0.546000082 : 0.91;
      double toX = targetX - player.getX();
      double toZ = targetZ - player.getZ();
      double speedNow = Math.hypot(velocity.x, velocity.z);
      double[] best = null;
      double bestMiss = Double.MAX_VALUE;

      for (int[] direction : DIRECTIONS) {
         for (int gear = 0; gear < 2; gear++) {
            if (gear != 1 || direction[0] != 0 || direction[1] != 0) {
               double[] after = push(velocity.x, velocity.z, direction, gear == 1 && crouched, full, sin, cos);
               if (allowed(speedNow, after[0], after[1], toX, toZ)) {
                  double[] end = aimedFinish(after[0], after[1], toX, toZ, gear == 1, sin, cos, full, friction);
                  double miss = Math.hypot(toX - end[0], toZ - end[1]) + (1.0 + end[2]) * 0.02;
                  if (miss < bestMiss - 1.0E-9) {
                     bestMiss = miss;
                     best = new double[]{after[0], after[1], direction[0], direction[1], gear == 1 ? 1.0 : 0.0};
                  }
               }
            }
         }
      }

      return best == null ? bestCounter(velocity.x, velocity.z, sin, cos, full, crouched) : best;
   }

   private static boolean allowed(double speedNow, double vx, double vz, double toX, double toZ) {
      double speed = Math.hypot(vx, vz);
      return speed <= speedNow + 1.0E-9 ? true : speed <= 0.35 && Math.hypot(toX, toZ) <= 1.5;
   }

   private static double[] aimedFinish(double vx, double vz, double toX, double toZ, boolean crouched, float sin, float cos, double full, double friction) {
      double x = vx;
      double z = vz;
      vx *= friction;
      vz *= friction;
      int ticks = 0;

      for (double coast = 1.0 / (1.0 - friction); ticks < 20 && Math.hypot(vx, vz) >= 0.01; ticks++) {
         double speedNow = Math.hypot(vx, vz);
         double bestMiss = Double.MAX_VALUE;
         double bestX = vx;
         double bestZ = vz;
         boolean bestSneak = false;

         for (int[] direction : DIRECTIONS) {
            for (int gear = 0; gear < 2; gear++) {
               if (gear != 1 || direction[0] != 0 || direction[1] != 0) {
                  double[] after = push(vx, vz, direction, gear == 1 && crouched, full, sin, cos);
                  if (allowed(speedNow, after[0], after[1], toX - x, toZ - z)) {
                     double miss = Math.hypot(toX - (x + after[0] * coast), toZ - (z + after[1] * coast));
                     if (miss < bestMiss - 1.0E-12) {
                        bestMiss = miss;
                        bestX = after[0];
                        bestZ = after[1];
                        bestSneak = gear == 1;
                     }
                  }
               }
            }
         }

         x += bestX;
         z += bestZ;
         vx = bestX * friction;
         vz = bestZ * friction;
         crouched = bestSneak;
      }

      return new double[]{x, z, ticks};
   }

   private static double[] push(double vx, double vz, int[] direction, boolean fine, double full, float sin, float cos) {
      if (direction[0] == 0 && direction[1] == 0) {
         return new double[]{vx, vz};
      } else {
         double length = Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1]);
         double accel = Math.min((fine ? full * 0.3 : full) * length, full / 0.98);
         double strafe = direction[0] / length * accel;
         double forward = direction[1] / length * accel;
         return new double[]{vx + strafe * cos - forward * sin, vz + forward * cos + strafe * sin};
      }
   }

   private static double counterAccel(LocalPlayer player) {
      return (player.onGround() ? walkSpeed(player) : 0.02) * 0.98;
   }

   private static double[] bestCounter(double vx, double vz, float sin, float cos, double full, boolean crouched) {
      int[] best = DIRECTIONS[0];
      boolean bestSneak = false;
      double bestX = vx;
      double bestZ = vz;
      double bestError = vx * vx + vz * vz;

      for (int[] direction : DIRECTIONS) {
         if (direction[0] != 0 || direction[1] != 0) {
            for (int gear = 0; gear < 2; gear++) {
               double[] after = push(vx, vz, direction, gear == 1 && crouched, full, sin, cos);
               double errorX = after[0];
               double errorZ = after[1];
               double error = errorX * errorX + errorZ * errorZ;
               if (error < bestError) {
                  bestError = error;
                  best = direction;
                  bestSneak = gear == 1;
                  bestX = errorX;
                  bestZ = errorZ;
               }
            }
         }
      }

      return new double[]{bestX, bestZ, best[0], best[1], bestSneak ? 1.0 : 0.0};
   }

   private static double walkSpeed(LocalPlayer player) {
      return player.isSprinting() ? player.getSpeed() / 1.3 : player.getSpeed();
   }

   public static enum AirMode {
      COUNTER,
      STOP,
      HOVER;
   }

   private static final class Hooks {
      @EventHandler
      private void onPreTick(PreClientTickEvent event) {
         if (FullStop.routeHold && ++FullStop.sinceRouteTick > 10) {
            FullStop.release();
            Chat.send("Full Stop let go: the route that froze you has stopped.");
         }
      }
   }

   private static enum Phase {
      OFF,
      STOPPING,
      HELD;
   }
}
