package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.modules.render.CameraModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public final class Freelook {
   private static final double VANILLA_DISTANCE = 4.0;
   private static final double NEAREST = 0.5;
   private static final double FURTHEST = 16.0;
   private static final double ZOOM_STEP = 0.85;
   private static final double ZOOM_RATE = 14.0;
   private static boolean active;
   private static float yaw;
   private static float pitch;
   private static double target;
   private static double shown;
   private static long lastNanos;
   private static boolean pinned;

   private Freelook() {
   }

   public static void start(float initialYaw, float initialPitch) {
      if (!active) {
         yaw = initialYaw;
         pitch = initialPitch;
         target = CameraModule.distance(4.0F);
         shown = target;
         lastNanos = 0L;
         active = true;
      }
   }

   public static void stop() {
      if (!pinned) {
         active = false;
      }
   }

   public static void pin(float initialYaw, float initialPitch) {
      start(initialYaw, initialPitch);
      pinned = true;
   }

   public static void unpin() {
      pinned = false;
      active = false;
   }

   public static boolean active() {
      return active;
   }

   public static void apply(float deltaYaw, float deltaPitch) {
      yaw += deltaYaw;
      pitch = Math.max(-90.0F, Math.min(90.0F, pitch + deltaPitch));
   }

   public static boolean zoom(double notches) {
      if (active && notches != 0.0) {
         target = Math.max(0.5, Math.min(16.0, target * Math.pow(0.85, notches)));
         return true;
      } else {
         return false;
      }
   }

   public static double distance() {
      long now = System.nanoTime();
      double elapsed = lastNanos == 0L ? 0.0 : (now - lastNanos) / 1.0E9;
      lastNanos = now;
      elapsed = Math.min(elapsed, 0.25);
      shown = shown + (target - shown) * (1.0 - Math.exp(-14.0 * elapsed));
      if (Math.abs(target - shown) < 0.001) {
         shown = target;
      }

      return CameraModule.smoothing() ? CameraModule.easeDistance((float)shown) : shown;
   }

   public static float yaw() {
      return yaw;
   }

   public static float pitch() {
      return pitch;
   }
}
