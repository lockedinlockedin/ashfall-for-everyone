package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.utils.HandTurn.Style;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Random;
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
public final class HandTurn {
   private static final float FLICK_SHARE_MIN = 0.7F;
   private static final float FLICK_SHARE_MAX = 0.92F;
   private static final float FLICK_WOBBLE = 0.06F;
   private static final float FLICK_CAP = 88.0F;
   private static final float WARP_SLOW_WITHIN = 8.0F;
   private static final float WARP_FAST_SHARE_MIN = 0.6F;
   private static final float WARP_FAST_SHARE_MAX = 0.8F;
   private static final float WARP_FAST_WOBBLE = 0.05F;
   private static final float WARP_FAST_CAP = 85.0F;
   private static final float WARP_SLOW_SHARE_MIN = 0.4F;
   private static final float WARP_SLOW_SHARE_MAX = 0.6F;
   private static final float WARP_SLOW_CAP = 5.0F;
   private static final float OVERSHOOT_CHANCE = 0.4F;
   private static final float OVERSHOOT_OVER = 25.0F;
   private static final float OVERSHOOT_MAX = 4.0F;
   private final Random random = new Random();
   private final float[] carry = new float[2];
   private float targetYaw = Float.NaN;
   private float targetPitch;
   private boolean overshooting;
   private float pastYaw;
   private float pastPitch;
   private float lastStep;
   private static final float SETTLED_STEP = 3.0F;

   public void reset() {
      this.targetYaw = Float.NaN;
      this.overshooting = false;
      this.carry[0] = 0.0F;
      this.carry[1] = 0.0F;
      this.lastStep = 0.0F;
   }

   public void step(LocalPlayer self, float yaw, float pitch, Style style) {
      float[] to = this.next(self.getYRot(), self.getXRot(), yaw, pitch, style);
      self.setYRot(RotationUtils.continuous(self, to[0]));
      self.setXRot(to[1]);
   }

   public float[] next(float fromYaw, float fromPitch, float yaw, float pitch, Style style) {
      return this.next(fromYaw, fromPitch, yaw, pitch, style, Float.MAX_VALUE);
   }

   public float[] next(float fromYaw, float fromPitch, float yaw, float pitch, Style style, float limit) {
      if (Float.isNaN(this.targetYaw) || RotationUtils.angleBetween(this.targetYaw, this.targetPitch, yaw, pitch) > 5.0F) {
         this.begin(fromYaw, fromPitch, yaw, pitch, style);
      }

      this.targetYaw = yaw;
      this.targetPitch = pitch;
      float aimYaw = yaw;
      float aimPitch = pitch;
      if (this.overshooting) {
         if (RotationUtils.angleBetween(fromYaw, fromPitch, this.pastYaw, this.pastPitch) < 1.0F) {
            this.overshooting = false;
         } else {
            aimYaw = this.pastYaw;
            aimPitch = this.pastPitch;
         }
      }

      float dyaw = RotationUtils.wrapDegrees(aimYaw - fromYaw);
      float dpitch = aimPitch - fromPitch;
      float off = (float)Math.hypot(dyaw, dpitch);
      float shareMin;
      float shareMax;
      float wobble;
      float cap;
      if (style == Style.FLICK) {
         shareMin = 0.7F;
         shareMax = 0.92F;
         wobble = 0.06F;
         cap = 88.0F;
      } else if (!this.overshooting && !(off > 8.0F)) {
         shareMin = 0.4F;
         shareMax = 0.6F;
         wobble = 0.0F;
         cap = 5.0F;
      } else {
         shareMin = 0.6F;
         shareMax = 0.8F;
         wobble = 0.05F;
         cap = 85.0F;
      }

      float share = shareMin + this.random.nextFloat() * (shareMax - shareMin);
      float stepYaw = dyaw * share;
      float stepPitch = dpitch * share;
      float size = Math.max(Math.abs(stepYaw), Math.abs(stepPitch));
      stepYaw += (float)this.random.nextGaussian() * wobble * size;
      stepPitch += (float)this.random.nextGaussian() * wobble * size * 0.6F;
      float grid = RotationUtils.gcd();
      if (Math.abs(dyaw) >= grid * 0.75F && Math.abs(stepYaw + this.carry[0]) < grid) {
         stepYaw = Math.copySign(grid, dyaw) - this.carry[0];
      }

      if (Math.abs(dpitch) >= grid * 0.75F && Math.abs(stepPitch + this.carry[1]) < grid) {
         stepPitch = Math.copySign(grid, dpitch) - this.carry[1];
      }

      cap = Math.min(cap, limit);
      float[] to = RotationUtils.snapStep(fromYaw, fromPitch, fromYaw + stepYaw, fromPitch + stepPitch, cap, cap, this.carry);
      this.lastStep = RotationUtils.angleBetween(fromYaw, fromPitch, to[0], to[1]);
      return to;
   }

   public float lastStep() {
      return this.lastStep;
   }

   public void placed(float yaw, float pitch, float degrees) {
      this.overshooting = false;
      this.targetYaw = yaw;
      this.targetPitch = pitch;
      this.lastStep = degrees;
      this.carry[0] = 0.0F;
      this.carry[1] = 0.0F;
   }

   public boolean settled() {
      return !this.overshooting && this.lastStep <= 3.0F;
   }

   private void begin(float fromYaw, float fromPitch, float yaw, float pitch, Style style) {
      this.overshooting = false;
      this.lastStep = Float.MAX_VALUE;
      float distance = RotationUtils.angleBetween(fromYaw, fromPitch, yaw, pitch);
      if (style == Style.WARP && !(distance <= 25.0F) && !(this.random.nextFloat() >= 0.4F)) {
         float past = Math.min(4.0F, distance * (0.03F + this.random.nextFloat() * 0.04F));
         float dyaw = RotationUtils.wrapDegrees(yaw - fromYaw);
         float dpitch = pitch - fromPitch;
         float length = (float)Math.hypot(dyaw, dpitch);
         this.pastYaw = yaw + dyaw / length * past;
         this.pastPitch = Math.max(-90.0F, Math.min(90.0F, pitch + dpitch / length * past));
         this.overshooting = true;
      }
   }
}
