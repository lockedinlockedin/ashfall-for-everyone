package com.notmeower.client.impl.dungeon.f7;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.dungeon.f7.AutoP5Pathfinder.PathSeg;
import com.notmeower.client.impl.utils.RotationUtils;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.phys.BlockHitResult;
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
public final class AutoP5Pathfinder {
   private static final double ARRIVE_XZ = 1.0;
   private static final double SPEED_STOP = 0.022;
   private static final double BRAKE_MIN_HS = 0.028;
   private static final double NO_SPRINT_DIST = 2.75;
   private static final double CREEP_DIST = 1.15;
   private static final double TELEPORT_CANCEL_DIST_SQ = 3.4225000000000003;
   private static final double OVERSHOOT_DOT = -0.22;
   private static final double BRAKE_INNER_BLOCK = 0.24;
   private static final double LANDING_COAST_XZ = 0.18;
   private static final int LANDING_SIM_MAX_TICKS = 100;
   private static final double GRAVITY_PER_TICK = 0.08;
   private static final double AIR_HORIZ_DRAG = 0.91;
   private static final Deque<PathSeg> QUEUE = new ArrayDeque();
   private static PathSeg current;
   private static boolean active;
   private static boolean jumpHeldByJumper;
   private static boolean posCaptureActive;
   private static double posPreX;
   private static double posPreY;
   private static double posPreZ;

   private AutoP5Pathfinder() {
   }

   public static void cancelPath() {
      QUEUE.clear();
      current = null;
      active = false;
      posCaptureActive = false;
      releaseAllPathKeys(Minecraft.getInstance());
   }

   public static boolean isActive() {
      return current != null || !QUEUE.isEmpty();
   }

   public static void capturePositionBeforeServerMove(LocalPlayer player) {
      posCaptureActive = false;
      if (isActive() && player != null) {
         posCaptureActive = true;
         posPreX = player.getX();
         posPreY = player.getY();
         posPreZ = player.getZ();
      }
   }

   public static void afterServerMovePlayer(LocalPlayer player) {
      if (posCaptureActive && player != null) {
         posCaptureActive = false;
         if (isActive()) {
            double dx = player.getX() - posPreX;
            double dy = player.getY() - posPreY;
            double dz = player.getZ() - posPreZ;
            if (dx * dx + dy * dy + dz * dz >= 3.4225000000000003) {
               cancelPath();
            }
         }
      } else {
         posCaptureActive = false;
      }
   }

   public static void addPath(
      double x,
      double y,
      double z,
      boolean shouldJump,
      boolean cancelPath,
      boolean shouldSnapEnd,
      float snapYawDeg,
      float snapPitchDeg,
      boolean lookStraightUpEnd
   ) {
      addPath(x, y, z, shouldJump, cancelPath, shouldSnapEnd, snapYawDeg, snapPitchDeg, lookStraightUpEnd, true, null);
   }

   public static void addPath(
      double x,
      double y,
      double z,
      boolean shouldJump,
      boolean cancelPath,
      boolean shouldSnapEnd,
      float snapYawDeg,
      float snapPitchDeg,
      boolean lookStraightUpEnd,
      String routeLabel
   ) {
      addPath(x, y, z, shouldJump, cancelPath, shouldSnapEnd, snapYawDeg, snapPitchDeg, lookStraightUpEnd, true, routeLabel);
   }

   public static void addPath(
      double x,
      double y,
      double z,
      boolean shouldJump,
      boolean cancelPath,
      boolean shouldSnapEnd,
      float snapYawDeg,
      float snapPitchDeg,
      boolean lookStraightUpEnd,
      boolean preemptExisting,
      String routeLabel
   ) {
      if (preemptExisting && current != null && current.cancelPath()) {
         cancelPath();
      }

      QUEUE.addLast(new PathSeg(x, y, z, shouldJump, cancelPath, shouldSnapEnd, snapYawDeg, snapPitchDeg, lookStraightUpEnd, routeLabel));
      if (current == null) {
         current = (PathSeg)QUEUE.pollFirst();
         active = current != null;
         toastRouteIfLabeled();
      }
   }

   private static void startNextFromQueue() {
      current = (PathSeg)QUEUE.pollFirst();
      active = current != null;
      toastRouteIfLabeled();
   }

   private static void toastRouteIfLabeled() {
      if (current != null && Minecraft.getInstance().player != null) {
         String label = current.routeLabel();
         if (label != null && !label.isBlank()) {
            Toasts.info("Auto P5 path", label);
            Logger.info(String.format(Locale.ROOT, "auto p5 path started, to=%s x=%.1f z=%.1f", label, current.x(), current.z()));
         }
      }
   }

   public static void onTick() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.options != null && active && current != null) {
         Level level = minecraft.level;
         if (level == null) {
            cancelPath();
         } else {
            PathSeg seg = current;
            LocalPlayer player = minecraft.player;
            double tx = seg.x();
            double ty = seg.y();
            double tz = seg.z();
            double dist2d = Math.sqrt((player.getX() - tx) * (player.getX() - tx) + (player.getZ() - tz) * (player.getZ() - tz));
            Vec3 motion = player.getDeltaMovement();
            double horizontalSpeed = Math.hypot(motion.x, motion.z);
            boolean onGround = player.onGround();
            if (onGround && dist2d <= 1.0) {
               finishCurrent();
            } else if (!onGround) {
               tickAirborne(minecraft, player, level, tx, ty, tz, dist2d);
            } else {
               boolean onCarpet = standingOnCarpet(level, player);
               double toLen = Math.hypot(tx - player.getX(), tz - player.getZ());
               Vec3 toN = toLen > 1.0E-5 ? new Vec3((tx - player.getX()) / toLen, 0.0, (tz - player.getZ()) / toLen) : new Vec3(0.0, 0.0, -1.0);
               double velLen = Math.hypot(motion.x, motion.z);
               double velDotTo = velLen > 1.0E-5 ? motion.x / velLen * toN.x + motion.z / velLen * toN.z : 0.0;
               boolean overshooting = dist2d < 0.75 && velDotTo < -0.22;
               if (shouldBrakeGround(dist2d, horizontalSpeed, overshooting)) {
                  applyBrake(minecraft, player, seg, motion, horizontalSpeed, onCarpet);
               } else {
                  float[] rot = RotationUtils.look(new Vec3(player.getX(), player.getEyeY(), player.getZ()), new Vec3(tx, ty, tz));
                  float yaw = RotationUtils.continuous(player, rot[0]);
                  float pitch = seg.shouldJump() ? 18.0F : rot[1];
                  player.setYRot(yaw);
                  player.setYHeadRot(yaw);
                  player.setXRot(pitch);
                  double[] flat = flatDotAndCross(player, tx, tz);
                  boolean allowSprint = dist2d > 2.75 && !onCarpet && horizontalSpeed < 0.14;
                  boolean creep = dist2d < 1.15 || onCarpet || horizontalSpeed < 0.08;
                  steerWithKeys(minecraft, dist2d, flat[0], flat[1], allowSprint, creep);
                  if (seg.shouldJump()) {
                     jumper(minecraft, player, level);
                  } else if (jumpHeldByJumper) {
                     minecraft.options.keyJump.setDown(false);
                     jumpHeldByJumper = false;
                  }
               }
            }
         }
      } else {
         posCaptureActive = false;
      }
   }

   private static void tickAirborne(Minecraft minecraft, LocalPlayer player, Level level, double tx, double ty, double tz, double dist2d) {
      minecraft.options.keySprint.setDown(false);
      minecraft.options.keyJump.setDown(false);
      jumpHeldByJumper = false;
      double[] landing = predictLandingXZ(level, player);
      double landMiss = Math.hypot(tx - landing[0], tz - landing[1]);
      float[] rot = RotationUtils.look(new Vec3(player.getX(), player.getEyeY(), player.getZ()), new Vec3(tx, ty, tz));
      float steerYaw = RotationUtils.continuous(player, rot[0]);
      player.setYRot(steerYaw);
      player.setYHeadRot(steerYaw);
      player.setXRot(Mth.clamp(rot[1], -22.0F, 22.0F));
      if (landMiss <= 0.18) {
         releaseMoveOnly(minecraft);
      } else {
         double[] flat = flatDotAndCross(player, tx, tz);
         steerWithKeys(minecraft, dist2d, flat[0], flat[1], false, true);
      }
   }

   private static double[] predictLandingXZ(Level level, LocalPlayer player) {
      double x = player.getX();
      double y = player.getY();
      double z = player.getZ();
      Vec3 motion = player.getDeltaMovement();
      double vx = motion.x;
      double vy = motion.y;
      double vz = motion.z;

      for (int i = 0; i < 100; i++) {
         Double groundTop = sampleGroundTopY(level, player, x, z, y + 2.5);
         boolean falling = vy < -1.0E-4 || i > 2;
         if (groundTop != null && falling && y <= groundTop + 0.14 && vy <= 0.08) {
            return new double[]{x, z};
         }

         x += vx;
         y += vy;
         z += vz;
         vy -= 0.08;
         vx *= 0.91;
         vz *= 0.91;
         if (y < level.getMinY()) {
            break;
         }
      }

      return new double[]{x, z};
   }

   private static Double sampleGroundTopY(Level level, LocalPlayer player, double x, double z, double probeTopY) {
      BlockHitResult hit = level.clip(new ClipContext(new Vec3(x, probeTopY, z), new Vec3(x, level.getMinY(), z), Block.COLLIDER, Fluid.NONE, player));
      return hit.getType() == Type.BLOCK ? hit.getLocation().y : null;
   }

   private static boolean shouldBrakeGround(double dist2d, double horizontalSpeed, boolean overshooting) {
      if (horizontalSpeed < 0.02) {
         return false;
      } else {
         return dist2d <= 0.24 ? overshooting : overshooting;
      }
   }

   private static void applyBrake(Minecraft minecraft, LocalPlayer player, PathSeg seg, Vec3 motion, double horizontalSpeed, boolean onCarpet) {
      minecraft.options.keySprint.setDown(false);
      minecraft.options.keyJump.setDown(false);
      jumpHeldByJumper = false;
      if (Math.hypot(motion.x, motion.z) < 1.0E-4) {
         releaseMoveOnly(minecraft);
      } else {
         float[] brakeRot = RotationUtils.look(
            new Vec3(player.getX(), player.getEyeY(), player.getZ()), new Vec3(player.getX() - motion.x, player.getEyeY(), player.getZ() - motion.z)
         );
         float brakeYaw = RotationUtils.continuous(player, brakeRot[0]);
         player.setYRot(brakeYaw);
         player.setYHeadRot(brakeYaw);
         player.setXRot(player.onGround() ? 2.0F : 0.0F);
         minecraft.options.keyUp.setDown(horizontalSpeed > 0.0143);
         minecraft.options.keyDown.setDown(false);
         minecraft.options.keyLeft.setDown(false);
         minecraft.options.keyRight.setDown(false);
         double crossY = flatDotAndCross(player, seg.x(), seg.z())[1];
         if (horizontalSpeed > 0.028 && Math.abs(crossY) > 0.22) {
            minecraft.options.keyLeft.setDown(crossY > 0.0);
            minecraft.options.keyRight.setDown(crossY < 0.0);
         }

         if (onCarpet && horizontalSpeed < 0.028) {
            minecraft.options.keyUp.setDown(false);
         }
      }
   }

   private static void releaseMoveOnly(Minecraft minecraft) {
      if (minecraft.options != null) {
         minecraft.options.keyUp.setDown(false);
         minecraft.options.keyDown.setDown(false);
         minecraft.options.keyLeft.setDown(false);
         minecraft.options.keyRight.setDown(false);
         minecraft.options.keySprint.setDown(false);
      }
   }

   private static double[] flatDotAndCross(LocalPlayer player, double tx, double tz) {
      Vec3 delta = new Vec3(tx - player.getX(), 0.0, tz - player.getZ());
      double horizLen = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
      Vec3 flatTo = horizLen > 1.0E-4 ? new Vec3(delta.x / horizLen, 0.0, delta.z / horizLen) : new Vec3(0.0, 0.0, -1.0);
      float yawRadians = (float)Math.toRadians(player.getYRot());
      Vec3 flatFwd = new Vec3(-Mth.sin(yawRadians), 0.0, Mth.cos(yawRadians)).normalize();
      return new double[]{flatFwd.dot(flatTo), flatFwd.x * flatTo.z - flatFwd.z * flatTo.x};
   }

   private static boolean standingOnCarpet(Level level, LocalPlayer player) {
      BlockPos feet = player.blockPosition();
      return level.getBlockState(feet).getBlock() instanceof CarpetBlock || level.getBlockState(feet.below()).getBlock() instanceof CarpetBlock;
   }

   private static void steerWithKeys(Minecraft minecraft, double dist2d, double dot, double crossY, boolean allowSprint, boolean creep) {
      if (creep) {
         minecraft.options.keyUp.setDown(dot > -0.06);
         minecraft.options.keyDown.setDown(dot < -0.74);
         minecraft.options.keyLeft.setDown(crossY > 0.16);
         minecraft.options.keyRight.setDown(crossY < -0.16);
      } else {
         minecraft.options.keyUp.setDown(dot > -0.35);
         minecraft.options.keyDown.setDown(dot < -0.55);
         minecraft.options.keyLeft.setDown(crossY > 0.1);
         minecraft.options.keyRight.setDown(crossY < -0.1);
      }

      minecraft.options.keySprint.setDown(allowSprint && dist2d > 1.15);
   }

   private static void jumper(Minecraft minecraft, LocalPlayer player, Level level) {
      Vec3 eye = player.getEyePosition(1.0F);
      Vec3 reach = eye.add(Vec3.directionFromRotation(player.getXRot(), player.getYRot()).scale(4.5));
      BlockHitResult hit = level.clip(new ClipContext(eye, reach, Block.COLLIDER, Fluid.NONE, player));
      boolean blocked = hit.getType() == Type.BLOCK;
      if (blocked && !jumpHeldByJumper) {
         jumpHeldByJumper = true;
         minecraft.options.keyJump.setDown(true);
      } else if (!blocked && jumpHeldByJumper) {
         jumpHeldByJumper = false;
         minecraft.options.keyJump.setDown(false);
      }
   }

   private static void finishCurrent() {
      PathSeg finished = current;
      Minecraft minecraft = Minecraft.getInstance();
      releaseAllPathKeys(minecraft);
      LocalPlayer player = minecraft.player;
      if (player != null && finished != null) {
         if (finished.shouldSnapEnd()) {
            float snapYaw = RotationUtils.continuous(player, finished.snapYawDeg());
            player.setYRot(snapYaw);
            player.setYHeadRot(snapYaw);
            player.setXRot(Mth.clamp(finished.snapPitchDeg(), -90.0F, 90.0F));
         }

         if (finished.lookStraightUpEnd()) {
            player.setXRot(-90.0F);
         }
      }

      startNextFromQueue();
   }

   private static void releaseAllPathKeys(Minecraft minecraft) {
      if (minecraft != null && minecraft.options != null) {
         minecraft.options.keyUp.setDown(false);
         minecraft.options.keyDown.setDown(false);
         minecraft.options.keyLeft.setDown(false);
         minecraft.options.keyRight.setDown(false);
         minecraft.options.keySprint.setDown(false);
         minecraft.options.keyJump.setDown(false);
         jumpHeldByJumper = false;
      }
   }
}
