package com.notmeower.client.pathfind.walk;

import com.notmeower.client.pathfind.Pathfinder;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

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
public final class PathAim {
   private static float ceilingScale = 1.0F;
   private static final float FLICK_SECONDS = 0.12F;
   private static final float MAX_DEG_PER_SEC = 1200.0F;
   private static final float MIN_DEG_PER_SEC = 240.0F;
   private static boolean active;
   private static float targetYaw;
   private static float targetPitch;
   private static double responsiveness = 11.0;
   private static long lastNs;
   private static final long JITTER_HOLD_NS = 140000000L;
   private static final float RATE_RAMP_SECONDS = 0.06F;
   private static float jitter = 1.0F;
   private static float jitterTarget = 1.0F;
   private static long jitterUntilNs;
   private static float rateRamp;
   private static float yawResidual;
   private static float pitchResidual;

   private static float maxDegPerSec(float error) {
      double setting = Math.max(240.0, responsiveness * 50.0);
      return (float)Math.min(1200.0F * ceilingScale, Math.max(setting, Math.abs(error) / 0.12F));
   }

   public static void ceiling(float scale) {
      ceilingScale = scale;
   }

   private PathAim() {
   }

   public static void aim(float yaw, float pitch) {
      targetYaw = yaw;
      targetPitch = Mth.clamp(pitch, -90.0F, 90.0F);
      active = true;
   }

   public static void clear() {
      active = false;
      ceilingScale = 1.0F;
      rateRamp = 0.0F;
      yawResidual = 0.0F;
      pitchResidual = 0.0F;
   }

   public static boolean active() {
      return active;
   }

   public static void setResponsiveness(double value) {
      responsiveness = value;
   }

   public static float turnStepPerTick(float error, float ramp) {
      float eased = (float)(error * (1.0 - Math.exp(-responsiveness * 0.05)));
      float mean = (ramp + advanceRamp(ramp, error)) * 0.5F;
      float cap = maxDegPerSec(error) * 0.05F * mean;
      return Math.max(-cap, Math.min(cap, eased));
   }

   static float rampNow() {
      return rateRamp;
   }

   static float advanceRamp(float ramp, float error) {
      return Math.abs(error) < 2.0F ? 0.0F : Math.min(1.0F, ramp + 0.8333334F);
   }

   public static float targetYaw() {
      return targetYaw;
   }

   public static float yawError() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? 0.0F : PathMath.wrapDegrees(targetYaw - player.getYRot());
   }

   public static void onRenderFrame() {
      long now = System.nanoTime();
      long previous = lastNs;
      lastNs = now;
      if (active) {
         Minecraft mc = Minecraft.getInstance();
         LocalPlayer player = mc.player;
         if (player != null && !Pathfinder.blockedByScreen()) {
            if (previous != 0L) {
               float dt = (float)Math.min(0.1, (now - previous) / 1.0E9);
               if (!(dt <= 0.0F)) {
                  float capDt = Math.min(dt, 0.05F);
                  float gcd = PathMath.gcd();
                  if (!(gcd <= 0.0F)) {
                     double f = gcd / 0.15;
                     float yawErr = PathMath.wrapDegrees(targetYaw - player.getYRot());
                     float pitchErr = targetPitch - player.getXRot();
                     float ease = (float)(1.0 - Math.exp(-responsiveness * dt));
                     rateRamp = Math.min(1.0F, rateRamp + dt / 0.06F);
                     float yawCap = maxDegPerSec(yawErr) * capDt * rateRamp;
                     float pitchCap = maxDegPerSec(pitchErr) * capDt * rateRamp;
                     if (now >= jitterUntilNs) {
                        jitterTarget = 1.0F + (float)(Math.random() - 0.5) * 0.15F;
                        jitterUntilNs = now + 140000000L;
                     }

                     jitter = jitter + (jitterTarget - jitter) * Math.min(1.0F, dt * 8.0F);
                     float stepYaw = clampAbs(yawErr * ease * jitter, yawCap);
                     float stepPitch = clampAbs(pitchErr * ease, pitchCap);
                     yawResidual += stepYaw;
                     pitchResidual += stepPitch;
                     int nYaw = (int)(yawResidual / gcd);
                     int nPitch = (int)(pitchResidual / gcd);
                     yawResidual -= nYaw * gcd;
                     pitchResidual -= nPitch * gcd;
                     if (Math.abs(yawErr) < 2.0F && Math.abs(pitchErr) < 2.0F) {
                        rateRamp = 0.0F;
                     }

                     if (nYaw != 0 || nPitch != 0) {
                        applyMouseDelta(player, nYaw * f, nPitch * f);
                     }
                  }
               }
            }
         }
      }
   }

   private static void applyMouseDelta(LocalPlayer player, double yawRaw, double pitchRaw) {
      float dPitch = (float)pitchRaw * 0.15F;
      float dYaw = (float)yawRaw * 0.15F;
      player.setXRot(Mth.clamp(player.getXRot() + dPitch, -90.0F, 90.0F));
      player.setYRot(player.getYRot() + dYaw);
      player.xRotO = Mth.clamp(player.xRotO + dPitch, -90.0F, 90.0F);
      player.yRotO += dYaw;
   }

   private static float clampAbs(float value, float limit) {
      return Math.max(-limit, Math.min(limit, value));
   }
}
