package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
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
public final class RotationUtils {
   private static int folds;

   private RotationUtils() {
   }

   public static float gcd() {
      double sensitivity = (Double)Minecraft.getInstance().options.sensitivity().get();
      double step = sensitivity * 0.6 + 0.2;
      return (float)(step * step * step * 1.2);
   }

   public static float snap(float angle, float gcd) {
      return gcd <= 0.0F ? angle : angle - angle % gcd;
   }

   public static float wrapDegrees(float angle) {
      angle %= 360.0F;
      if (angle >= 180.0F) {
         angle -= 360.0F;
      }

      if (angle < -180.0F) {
         angle += 360.0F;
      }

      return angle;
   }

   public static float[] look(Vec3 eye, Vec3 target) {
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      double flat = Math.sqrt(dx * dx + dz * dz);
      float yaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, flat)));
      return new float[]{yaw, pitch};
   }

   public static float angleBetween(float yaw1, float pitch1, float yaw2, float pitch2) {
      float dyaw = wrapDegrees(yaw1 - yaw2);
      float dpitch = pitch1 - pitch2;
      return (float)Math.sqrt(dyaw * dyaw + dpitch * dpitch);
   }

   public static Vec3 dir(float yaw, float pitch) {
      double y = Math.toRadians(yaw);
      double p = Math.toRadians(pitch);
      double cosPitch = Math.cos(p);
      return new Vec3(-Math.sin(y) * cosPitch, -Math.sin(p), Math.cos(y) * cosPitch);
   }

   public static Vec3 closestPoint(AABB box, Vec3 from) {
      return new Vec3(
         Math.max(box.minX, Math.min(from.x, box.maxX)), Math.max(box.minY, Math.min(from.y, box.maxY)), Math.max(box.minZ, Math.min(from.z, box.maxZ))
      );
   }

   public static float[] stepToBox(Vec3 eye, AABB box, float yaw, float pitch, float maxYaw, float maxPitch, float smooth) {
      Vec3 centre = box.getCenter();
      double tx = centre.x - eye.x;
      double ty = centre.y - eye.y;
      double tz = centre.z - eye.z;
      double flat = Math.sqrt(tx * tx + tz * tz);
      float dyaw = wrapDegrees((float)(Math.toDegrees(Math.atan2(tz, tx)) - 90.0) - yaw);
      float dpitch = (float)(-Math.toDegrees(Math.atan2(ty, flat))) - pitch;
      float stepYaw = Math.abs(dyaw) <= 1.0F ? 0.0F : smoothAngle(clampAngle(dyaw, maxYaw), smooth);
      float stepPitch = Math.abs(dpitch) <= 1.0F ? 0.0F : smoothAngle(clampAngle(dpitch, maxPitch), smooth);
      return new float[]{yaw + stepYaw, wrapDegrees(pitch + stepPitch)};
   }

   public static float[] snapStep(float fromYaw, float fromPitch, float toYaw, float toPitch, float maxYaw, float maxPitch, float[] carry) {
      float dyaw = clampAngle(wrapDegrees(toYaw - fromYaw), maxYaw);
      float dpitch = clampAngle(toPitch - fromPitch, maxPitch);
      float gcd = gcd();
      if (gcd > 0.0F) {
         float wantYaw = dyaw + carry[0];
         float wantPitch = dpitch + carry[1];
         dyaw = Math.round(wantYaw / gcd) * gcd;
         dpitch = Math.round(wantPitch / gcd) * gcd;
         carry[0] = wantYaw - dyaw;
         carry[1] = wantPitch - dpitch;
      }

      return new float[]{fromYaw + dyaw, Math.clamp(fromPitch + dpitch, -90.0F, 90.0F)};
   }

   public static float wireYaw(LocalPlayer player) {
      return ((AccessorLocalPlayer)player).ashfall$lastSentYRot();
   }

   public static float unwrap(float target, float from) {
      return from + wrapDegrees(target - from);
   }

   public static float continuous(LocalPlayer player, float yaw) {
      return unwrap(yaw, wireYaw(player));
   }

   public static void face(LocalPlayer player, float yaw, float pitch) {
      player.setYRot(continuous(player, yaw));
      player.setXRot(Math.clamp(pitch, -90.0F, 90.0F));
   }

   public static void faceYaw(LocalPlayer player, float yaw) {
      player.setYRot(continuous(player, yaw));
   }

   public static void guard(LocalPlayer player) {
      float yaw = player.getYRot();
      float fixed = continuous(player, yaw);
      if (fixed != yaw) {
         player.setYRot(fixed);
         player.yRotO += fixed - yaw;
         if (folds++ % 100 == 0) {
            Logger.warn("rotation folded before it was sent, corrected step=" + (yaw - wireYaw(player)) + " count=" + folds);
         }
      }
   }

   private static float clampAngle(float angle, float max) {
      return angle > max ? max : (angle < -max ? -max : angle);
   }

   private static float smoothAngle(float angle, float smooth) {
      return angle * (1.0F - Math.max(0.0F, Math.min(1.0F, smooth)));
   }
}
