package com.notmeower.client.autop3;

import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.Level;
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
public final class P3Walk {
   private static final double GROUND_FRICTION = 0.546;
   private static final double REST = 2.2026431718061676;
   private static final double LINE_DEAD = 0.01;
   private static final int CHORD_SAMPLES = 8;
   private static Object owner;
   private static double startX;
   private static double startZ;
   private static double cornerX;
   private static double cornerZ;
   private static double lastX = Double.NaN;
   private static double lastZ;
   private static double worstChord;
   private static final double LINE_WAKE = 0.1;
   private static final double INPUT_FRICTION = 0.98;
   private static final double SPRINT_BOOST = 1.3;
   private static final double AIR_SPRINT_ACCEL = 0.026;
   private static final double AIR_REST = 11.111111111111114;
   private static final double AIR_TRIM = 0.342;
   private static final double WALL_REACH = 0.35;
   private static final double WALL_LOOK = 1.6;
   private static boolean walled;
   private static double wallSide;
   private static double wallGap;
   private static double wallBeyond = Double.NaN;
   private static boolean holding;
   private static boolean fix = true;
   private static boolean strafe;
   private static int side = 1;
   private static boolean strafeNow;
   private static float impulseYaw;
   private static float yaw;
   private static float pitch;
   private static double lineX;
   private static double lineZ;
   private static boolean settled;
   private static boolean jumpArmed;
   private static boolean yielded;
   private static int turnTicks;
   private static double peakOffset;
   private static double approachSide;
   private static int airTicks;
   private static double entrySpeed;
   private static double slowestSpeed;

   private P3Walk() {
   }

   public static boolean holding() {
      return holding;
   }

   public static boolean settled() {
      return settled;
   }

   public static boolean walled() {
      return holding && walled;
   }

   public static double worstChord() {
      return worstChord;
   }

   public static boolean holdingFor(Object ring) {
      return holding && owner == ring;
   }

   public static double chordDeviation(
      double x0, double z0, double x1, double z1, double startX, double startZ, double cornerX, double cornerZ, double exitX, double exitZ
   ) {
      double worst = 0.0;

      for (int i = 0; i <= 8; i++) {
         double t = i / 8.0;
         worst = Math.max(worst, lDistance(x0 + (x1 - x0) * t, z0 + (z1 - z0) * t, startX, startZ, cornerX, cornerZ, exitX, exitZ));
      }

      return worst;
   }

   private static double lDistance(double px, double pz, double startX, double startZ, double cornerX, double cornerZ, double exitX, double exitZ) {
      double ax = cornerX - startX;
      double az = cornerZ - startZ;
      double len = ax * ax + az * az;
      double t = len < 1.0E-12 ? 0.0 : Mth.clamp(((px - startX) * ax + (pz - startZ) * az) / len, 0.0, 1.0);
      double toApproach = Math.hypot(px - (startX + ax * t), pz - (startZ + az * t));
      double u = Math.max(0.0, (px - cornerX) * exitX + (pz - cornerZ) * exitZ);
      double toExit = Math.hypot(px - (cornerX + exitX * u), pz - (cornerZ + exitZ * u));
      return Math.min(toApproach, toExit);
   }

   public static void engage(LocalPlayer player, float heading, float look, Vec3 through, Object ring, boolean rotationFix, boolean strafe45) {
      yaw = Mth.wrapDegrees(heading);
      pitch = look;
      fix = rotationFix;
      strafe = strafe45;
      float sent = SilentAim.sentYaw(player);
      side = Math.abs(Mth.wrapDegrees(yaw + 45.0F - sent)) <= Math.abs(Mth.wrapDegrees(yaw - 45.0F - sent)) ? 1 : -1;
      strafeNow = false;
      lineX = through.x;
      lineZ = through.z;
      owner = ring;
      holding = true;
      settled = false;
      yielded = false;
      turnTicks = 0;
      peakOffset = 0.0;
      worstChord = 0.0;
      airTicks = 0;
      slowestSpeed = Double.MAX_VALUE;
      Vec3 velocity = player.getDeltaMovement();
      entrySpeed = Math.hypot(velocity.x, velocity.z);
      double sin = Mth.sin(yaw * (float) (Math.PI / 180.0));
      double cos = Mth.cos(yaw * (float) (Math.PI / 180.0));
      double drift = velocity.x * cos + velocity.z * sin;
      approachSide = Math.signum(drift);
      startX = player.getX();
      startZ = player.getZ();
      lastX = startX;
      lastZ = startZ;
      double offset = (startX - lineX) * cos + (startZ - lineZ) * sin;
      if (Math.abs(drift) > 1.0E-6 && offset * drift < 0.0) {
         double reach = -offset / drift;
         cornerX = startX + velocity.x * reach;
         cornerZ = startZ + velocity.z * reach;
      } else {
         cornerX = startX;
         cornerZ = startZ;
      }

      wallAcross(player);
      aim(player);
   }

   public static void release() {
      holding = false;
      settled = false;
      yielded = false;
      walled = false;
      strafeNow = false;
      owner = null;
      restoreCamera();
   }

   public static boolean yieldAim() {
      if (!holding) {
         return false;
      } else {
         yielded = true;
         restoreCamera();
         return true;
      }
   }

   public static void resumeAim(LocalPlayer player) {
      if (yielded) {
         yielded = false;
         if (holding) {
            aim(player);
         }
      }
   }

   public static boolean yielded() {
      return yielded;
   }

   public static void jump() {
      jumpArmed = true;
      if (holding && !yielded && strafeNow) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null && player.onGround()) {
            strafeNow = false;
            if (!claim(player, impulseYaw)) {
               release();
            }
         }
      }
   }

   private static boolean claim(LocalPlayer player, float impulse) {
      impulseYaw = impulse;
      float facing = strafeNow ? impulse + 45.0F * side : impulse;
      return SilentAim.set(RotationUtils.continuous(player, facing), pitch, P3Walk.class, false);
   }

   public static void onTickStart() {
      jumpArmed = false;
   }

   public static void reset() {
      holding = false;
      settled = false;
      yielded = false;
      jumpArmed = false;
      strafeNow = false;
      restoreCamera();
   }

   private static void restoreCamera() {
      boolean held = SilentAim.heldBy(P3Walk.class);
      SilentAim.release(P3Walk.class);
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft == null ? null : minecraft.player;
      if (held && player != null) {
         float yaw = RotationUtils.continuous(player, player.getYRot());
         float shift = yaw - player.getYRot();
         if (shift != 0.0F) {
            player.setYRot(yaw);
            player.yRotO += shift;
         }
      }
   }

   public static void aim(LocalPlayer player) {
      if (holding && !yielded) {
         Vec3 velocity = player.getDeltaMovement();
         if (!Double.isNaN(lastX)) {
            worstChord = Math.max(
               worstChord,
               chordDeviation(
                  lastX,
                  lastZ,
                  player.getX(),
                  player.getZ(),
                  startX,
                  startZ,
                  cornerX,
                  cornerZ,
                  -Mth.sin(yaw * (float) (Math.PI / 180.0)),
                  Mth.cos(yaw * (float) (Math.PI / 180.0))
               )
            );
         }

         lastX = player.getX();
         lastZ = player.getZ();
         double sin = Mth.sin(yaw * (float) (Math.PI / 180.0));
         double cos = Mth.cos(yaw * (float) (Math.PI / 180.0));
         double drift = velocity.x * cos + velocity.z * sin;
         double offset = (player.getX() - lineX) * cos + (player.getZ() - lineZ) * sin;
         if (walled) {
            offset = offset * wallSide - wallGap;
            drift *= wallSide;
         }

         boolean grounded = player.onGround();
         strafeNow = strafe && (!jumpArmed || !grounded);
         double rest = grounded ? 2.2026431718061676 : 11.111111111111114;
         double speed = Math.hypot(velocity.x, velocity.z);
         peakOffset = Math.max(peakOffset, walled ? Math.abs(offset) : offset * approachSide);
         slowestSpeed = Math.min(slowestSpeed, speed);
         if (!grounded) {
            airTicks++;
         }

         if (!fix) {
            if (!claim(player, yaw)) {
               release();
            }
         } else {
            double predicted = offset + drift * rest;
            if (onLine(offset, drift, grounded, settled)) {
               if (!settled) {
                  Debug.chat(
                     "autop3",
                     String.format(
                        Locale.ROOT,
                        "walk settled in %d tick(s) — drawn %.2f inside the corner at most, %.3f past the line, %d air tick(s), entry %.3f b/t dipped to %.0f%% and came back to %.0f%%%s",
                        turnTicks,
                        worstChord,
                        peakOffset,
                        airTicks,
                        entrySpeed,
                        entrySpeed <= 1.0E-6 ? 0.0 : 100.0 * slowestSpeed / entrySpeed,
                        entrySpeed <= 1.0E-6 ? 0.0 : 100.0 * speed / entrySpeed,
                        walled
                           ? String.format(Locale.ROOT, " — walled corner, wall %.2f past the ring", wallGap)
                           : (
                              Double.isNaN(wallBeyond)
                                 ? " — open corner"
                                 : String.format(
                                    Locale.ROOT, " — open corner; a wall %.2f past the ring, put the ring against it for the fast turn", wallBeyond
                                 )
                           )
                     )
                  );
               }

               settled = true;
               if (!claim(player, yaw)) {
                  release();
               }
            } else {
               settled = false;
               double accel = lawAccel(grounded, sprintSpeed(player), strafeNow);
               float aimYaw = steerYaw(yaw, offset, drift, grounded, walled, wallSide, accel);
               Debug.log(
                  "autop3",
                  String.format(
                     Locale.ROOT,
                     "walk t%d %s%s drift=%.4f off-line=%.4f ends=%.4f aim=%+.1f off heading, speed=%.4f",
                     ++turnTicks,
                     grounded ? "ground" : "air",
                     walled ? " walled" : "",
                     drift,
                     offset,
                     predicted,
                     Mth.wrapDegrees(aimYaw - yaw),
                     speed
                  )
               );
               if (!claim(player, aimYaw)) {
                  release();
               }
            }
         }
      }
   }

   public static boolean onLine(double offset, double drift, boolean grounded, boolean settled) {
      double rest = grounded ? 2.2026431718061676 : 11.111111111111114;
      return Math.abs(offset) + Math.abs(drift) * rest < (settled ? 0.1 : 0.01);
   }

   public static double lawAccel(boolean grounded, double sprintSpeed, boolean diagonal) {
      double input = diagonal ? 1.0 : 0.98;
      return grounded ? sprintSpeed * input : 0.026 * input;
   }

   public static float steerYaw(float heading, double offset, double drift, boolean grounded, boolean walled, double wallSide, double accel) {
      double sin = Mth.sin(heading * (float) (Math.PI / 180.0));
      double cos = Mth.cos(heading * (float) (Math.PI / 180.0));
      double rest = grounded ? 2.2026431718061676 : 11.111111111111114;
      double predicted = offset + drift * rest;
      double perp;
      if (grounded && walled) {
         perp = wallPerp(offset, drift, accel) * wallSide;
      } else if (grounded) {
         perp = deadbeatPerp(offset, drift, accel);
      } else {
         perp = Mth.clamp(-predicted / (rest * accel), -0.342, 0.342) * (walled ? wallSide : 1.0);
      }

      double along = Math.sqrt(1.0 - perp * perp);
      double aimX = -sin * along + cos * perp;
      double aimZ = cos * along + sin * perp;
      return (float)Math.toDegrees(Math.atan2(-aimX, aimZ));
   }

   static double deadbeatPerp(double offset, double drift, double accel) {
      double arrive = Mth.clamp(-offset, -accel / 0.546, accel / 0.546);
      return Mth.clamp((arrive - drift) / accel, -1.0, 1.0);
   }

   private static double sprintSpeed(LocalPlayer player) {
      return player.isSprinting() ? player.getSpeed() : player.getSpeed() * 1.3;
   }

   static double wallPerp(double offset, double drift, double accel) {
      if (!(offset >= -1.0E-6) && !(drift <= 1.0E-6)) {
         double d = -offset;
         double perp = (d - drift) / accel;
         if (perp < 0.0 && d <= accel) {
            perp = d / accel;
         }

         return Mth.clamp(perp, -1.0, 1.0);
      } else {
         return 0.0;
      }
   }

   private static void wallAcross(LocalPlayer player) {
      walled = false;
      wallBeyond = Double.NaN;
      Vec3 velocity = player.getDeltaMovement();
      double drift = velocity.x * Mth.cos(yaw * (float) (Math.PI / 180.0)) + velocity.z * Mth.sin(yaw * (float) (Math.PI / 180.0));
      double free = wallGapAcross(Minecraft.getInstance().level, player, player.getBoundingBox(), player.getX(), player.getZ(), yaw, lineX, lineZ, drift);
      if (!Double.isNaN(free)) {
         if (free <= 0.35) {
            walled = true;
            wallSide = Math.signum(drift);
            wallGap = free;
         } else {
            wallBeyond = free;
         }
      }
   }

   public static double walledGap(Level level, Entity body, AABB box, double x, double z, float heading, double throughX, double throughZ, double drift) {
      double free = wallGapAcross(level, body, box, x, z, heading, throughX, throughZ, drift);
      return !Double.isNaN(free) && free <= 0.35 ? free : Double.NaN;
   }

   private static double wallGapAcross(Level level, Entity body, AABB box, double x, double z, float heading, double throughX, double throughZ, double drift) {
      if (level != null && !(Math.abs(drift) < 0.05)) {
         double sin = Mth.sin(heading * (float) (Math.PI / 180.0));
         double cos = Mth.cos(heading * (float) (Math.PI / 180.0));
         double side = Math.signum(drift);
         double toRingX = throughX - x;
         double toRingZ = throughZ - z;
         double found = Double.NaN;

         for (double gap = -0.1; gap <= 1.6; gap += 0.05) {
            boolean blocked = true;

            for (double along : new double[]{0.0, 1.2}) {
               double dx = toRingX + -sin * along + cos * side * gap;
               double dz = toRingZ + cos * along + sin * side * gap;
               if (level.noCollision(body, box.move(dx, 0.0, dz))) {
                  blocked = false;
                  break;
               }
            }

            if (blocked) {
               found = gap;
               break;
            }
         }

         return !Double.isNaN(found) && !(found < -0.001) ? Math.max(0.0, found - 0.05) : Double.NaN;
      } else {
         return Double.NaN;
      }
   }

   public static Input inputOverride(Input current) {
      if (!holding) {
         return jumpArmed ? withJump(current) : null;
      } else {
         return sprintForward();
      }
   }

   private static Input sprintForward() {
      boolean diagonal = strafeNow && !yielded;
      return new Input(true, false, diagonal && side > 0, diagonal && side < 0, jumpArmed, false, true);
   }

   private static Input withJump(Input current) {
      return current.jump() ? null : new Input(current.forward(), current.backward(), current.left(), current.right(), true, current.shift(), current.sprint());
   }

   public static float heading() {
      return yaw;
   }

   public static float look() {
      return pitch;
   }
}
