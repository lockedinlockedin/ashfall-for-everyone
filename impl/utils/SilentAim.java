package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.modules.render.ShowRotationsModule;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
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
public final class SilentAim {
   private static boolean active;
   private static float yaw;
   private static float pitch;
   private static Object owner;
   private static boolean moveFix = true;
   private static float moveFixToward = Float.NaN;
   private static boolean yielding;
   private static boolean straightWalk;
   private static boolean sprintOff;
   private static final float SHOWN_RATE = 24.0F;
   private static final float MAX_HEAD_YAW = 50.0F;
   private static float shownYaw;
   private static float shownPitch;
   private static boolean shownValid;
   private static long lastNanos;

   private SilentAim() {
   }

   public static void set(float newYaw, float newPitch) {
      yaw = newYaw;
      pitch = newPitch;
      active = true;
      owner = null;
      moveFix = true;
      moveFixToward = Float.NaN;
      straightWalk = false;
      sprintOff = false;
      yielding = false;
   }

   public static boolean set(float newYaw, float newPitch, Object claimant) {
      return set(newYaw, newPitch, claimant, true);
   }

   public static boolean set(float newYaw, float newPitch, Object claimant, boolean fixMovement) {
      if (active && owner != claimant && !yielding) {
         return false;
      } else {
         yaw = newYaw;
         pitch = newPitch;
         active = true;
         owner = claimant;
         moveFix = fixMovement;
         moveFixToward = Float.NaN;
         straightWalk = false;
         sprintOff = false;
         yielding = false;
         return true;
      }
   }

   public static boolean setToward(float newYaw, float newPitch, Object claimant, float towardYaw) {
      if (!set(newYaw, newPitch, claimant, true)) {
         return false;
      } else {
         moveFixToward = towardYaw;
         return true;
      }
   }

   public static float moveFixToward() {
      return moveFixToward;
   }

   public static boolean setYielding(float newYaw, float newPitch, Object claimant) {
      if (active && owner != claimant) {
         return false;
      } else {
         yaw = newYaw;
         pitch = newPitch;
         active = true;
         owner = claimant;
         moveFix = true;
         moveFixToward = Float.NaN;
         straightWalk = false;
         sprintOff = false;
         yielding = true;
         return true;
      }
   }

   public static void giveWay(Object claimant) {
      if (active && owner == claimant) {
         yielding = true;
      }
   }

   public static void straightenWalk(Object claimant) {
      if (active && owner == claimant) {
         straightWalk = true;
      }
   }

   public static boolean straightWalk() {
      return active && straightWalk;
   }

   public static void holdSprintOff(Object claimant) {
      if (active && owner == claimant) {
         sprintOff = true;
      }
   }

   public static boolean sprintOff() {
      return active && sprintOff;
   }

   public static boolean moveFix() {
      return moveFix;
   }

   public static void release(Object claimant) {
      if (active && owner == claimant) {
         active = false;
         owner = null;
         moveFix = true;
         moveFixToward = Float.NaN;
         straightWalk = false;
         sprintOff = false;
         yielding = false;
      }
   }

   public static void clear() {
      if (owner == null) {
         active = false;
         moveFix = true;
         moveFixToward = Float.NaN;
         straightWalk = false;
         sprintOff = false;
      }
   }

   public static boolean active() {
      return active;
   }

   public static String holder() {
      if (!active) {
         return "free";
      } else if (owner == null) {
         return "unowned";
      } else {
         return owner instanceof Class<?> type ? type.getSimpleName() : owner.getClass().getSimpleName();
      }
   }

   public static float yaw() {
      return yaw;
   }

   public static boolean heldBy(Object claimant) {
      return active && owner == claimant;
   }

   public static float pitch() {
      return pitch;
   }

   public static float sentYaw(LocalPlayer self) {
      return active ? yaw : self.getYRot();
   }

   public static float sentPitch(LocalPlayer self) {
      return active ? pitch : self.getXRot();
   }

   public static Vec3 sentEye(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY() + self.getEyeHeight(), sent.ashfall$lastSentZ());
   }

   public static void told(LocalPlayer self, float newYaw, float newPitch) {
      if (self != null) {
         AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
         sent.ashfall$setLastSentYRot(newYaw);
         sent.ashfall$setLastSentXRot(newPitch);
      }
   }

   public static void shape(LivingEntityRenderState state, float realYaw, float realPitch) {
      if (!ShowRotationsModule.shown()) {
         shownValid = false;
         lastNanos = 0L;
      } else {
         long now = System.nanoTime();
         float elapsed = lastNanos == 0L ? 0.0F : (float)((now - lastNanos) / 1.0E9);
         lastNanos = now;
         elapsed = Math.min(elapsed, 0.25F);
         float wantYaw = active ? yaw : realYaw;
         float wantPitch = active ? pitch : realPitch;
         if (!shownValid) {
            shownYaw = wantYaw;
            shownPitch = wantPitch;
            shownValid = true;
         } else {
            float factor = 1.0F - (float)Math.exp(-24.0F * elapsed);
            shownYaw = shownYaw + Mth.wrapDegrees(wantYaw - shownYaw) * factor;
            shownPitch = shownPitch + (wantPitch - shownPitch) * factor;
         }

         if (active || !(Math.abs(Mth.wrapDegrees(shownYaw - realYaw)) < 0.05F) || !(Math.abs(shownPitch - realPitch) < 0.05F)) {
            float lag = Mth.wrapDegrees(shownYaw - state.bodyRot);
            if (Math.abs(lag) > 50.0F) {
               float limit = 50.0F * Math.signum(lag);
               state.bodyRot = Mth.wrapDegrees(shownYaw - limit);
               lag = limit;
            }

            state.yRot = lag;
            state.xRot = shownPitch;
         }
      }
   }
}
