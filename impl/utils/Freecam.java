package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;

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
public final class Freecam {
   private static final float MAX_FRAME_TICKS = 4.0F;
   private static boolean active;
   private static double x;
   private static double y;
   private static double z;
   private static float yaw;
   private static float pitch;
   private static double horizontalSpeed = 12.0;
   private static double verticalSpeed = 12.0;
   private static float walkPos;
   private static float walkSpeed;
   private static boolean sneaking;
   private static final float WALK_SCALE = 4.0F;
   private static final float WALK_EASE = 0.51F;

   private Freecam() {
   }

   public static void start(LocalPlayer player) {
      if (!active) {
         Freelook.stop();
         x = player.getX();
         y = player.getEyeY();
         z = player.getZ();
         yaw = player.getYRot();
         pitch = player.getXRot();
         walkPos = 0.0F;
         walkSpeed = 0.0F;
         sneaking = false;
         active = true;
      }
   }

   public static void stop() {
      active = false;
   }

   public static boolean active() {
      return active;
   }

   public static void setSpeed(double horizontalBlocksPerSecond, double verticalBlocksPerSecond) {
      horizontalSpeed = horizontalBlocksPerSecond;
      verticalSpeed = verticalBlocksPerSecond;
   }

   public static void turn(float deltaYaw, float deltaPitch) {
      yaw += deltaYaw;
      pitch = Math.max(-90.0F, Math.min(90.0F, pitch + deltaPitch));
   }

   public static void advance(float deltaTicks) {
      double fromX = x;
      double fromY = y;
      double fromZ = z;
      Minecraft minecraft = Minecraft.getInstance();
      sneaking = false;
      if (minecraft.screen == null) {
         Options options = minecraft.options;
         double forward = axis(options.keyUp, options.keyDown);
         double right = axis(options.keyRight, options.keyLeft);
         double up = axis(options.keyJump, options.keyShift);
         sneaking = options.keyShift.isDown();
         if (forward != 0.0 || right != 0.0 || up != 0.0) {
            double seconds = Math.min(deltaTicks, 4.0F) / 20.0;
            double blocks = horizontalSpeed * seconds;
            if (forward != 0.0 && right != 0.0) {
               blocks *= Math.sqrt(0.5);
            }

            double radians = Math.toRadians(yaw);
            double sin = Math.sin(radians);
            double cos = Math.cos(radians);
            x += blocks * (forward * -sin + right * -cos);
            z += blocks * (forward * cos + right * -sin);
            y = y + verticalSpeed * seconds * up;
         }
      }

      animate(deltaTicks, fromX, fromY, fromZ);
   }

   private static void animate(float deltaTicks, double fromX, double fromY, double fromZ) {
      if (!(deltaTicks <= 0.0F)) {
         double dx = x - fromX;
         double dy = y - fromY;
         double dz = z - fromZ;
         float perTick = (float)Math.sqrt(dx * dx + dy * dy + dz * dz) / deltaTicks;
         float target = Math.min(perTick * 4.0F, 1.0F);
         walkSpeed = walkSpeed + (target - walkSpeed) * (1.0F - (float)Math.exp(-0.51F * deltaTicks));
         walkPos = walkPos + walkSpeed * deltaTicks;
      }
   }

   public static boolean sneaking() {
      return sneaking;
   }

   public static float walkPos() {
      return walkPos;
   }

   public static float walkSpeed() {
      return walkSpeed;
   }

   private static double axis(KeyMapping positive, KeyMapping negative) {
      boolean down = positive.isDown();
      boolean up = negative.isDown();
      return down == up ? 0.0 : (down ? 1 : -1);
   }

   public static double x() {
      return x;
   }

   public static double y() {
      return y;
   }

   public static double z() {
      return z;
   }

   public static float yaw() {
      return yaw;
   }

   public static float pitch() {
      return pitch;
   }
}
