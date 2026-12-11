package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.TimerEngine.Config;
import com.notmeower.client.impl.utils.TimerEngine.Drive;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

public final class TimerEngine {
   private static final TimerEngine.Hooks HOOKS = new TimerEngine.Hooks();
   private static volatile Drive drive;
   private static volatile Config arm;
   private static boolean armFiring;
   private static double chargeMs;
   private static long lastMs;
   private static volatile float effective = 1.0F;
   private static long firePhaseMs;
   private static boolean fireCooling;
   private static boolean wasFiring;
   private static volatile float forcedMultiplier;

   private TimerEngine() {
   }

   public static void install() {
      AshFallClient.eventBus.register(HOOKS);
   }

   public static void drive(Drive ask) {
      drive = ask;
   }

   public static void reset() {
      chargeMs = 0.0;
      lastMs = 0L;
      effective = 1.0F;
      wasFiring = false;
      fireCooling = false;
   }

   public static void arm(Config config) {
      arm = config;
      armFiring = false;
   }

   public static boolean armed() {
      return arm != null;
   }

   public static boolean spent() {
      return arm != null && armFiring && chargeMs <= 0.5;
   }

   public static void disarm() {
      arm = null;
      armFiring = false;
   }

   public static double banked() {
      return chargeMs;
   }

   public static void forceMultiplier(float m) {
      forcedMultiplier = m;
   }

   public static float multiplier() {
      float forced = forcedMultiplier;
      if (forced != 0.0F) {
         return forced;
      } else if (arm != null) {
         return effective;
      } else {
         Drive ask = drive;
         if (ask == null) {
            return 1.0F;
         } else if (ask.stationaryOnly()) {
            return movingInput() ? 1.0F : ask.flat();
         } else {
            return ask.precharge() ? effective : ask.flat();
         }
      }
   }

   private static boolean movingInput() {
      Minecraft mc = Minecraft.getInstance();
      Options o = mc.options;
      return o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown();
   }

   static void tick(long now) {
      Config ring = arm;
      Drive ask = drive;
      Config config;
      boolean charging;
      boolean firing;
      if (ring != null) {
         config = ring;
         if (!armFiring && chargeMs >= ring.ceilingMs()) {
            armFiring = true;
         }

         charging = !armFiring;
         firing = armFiring && chargeMs > 0.5;
      } else {
         if (ask == null || !ask.precharge()) {
            lastMs = 0L;
            effective = 1.0F;
            wasFiring = false;
            return;
         }

         config = ask.config();
         charging = ask.charging();
         firing = ask.firing() && chargeMs > 0.5;
      }

      if (lastMs == 0L) {
         lastMs = now;
      }

      double realDelta = now - lastMs;
      lastMs = now;
      if (charging) {
         chargeMs += realDelta - 50.0;
         effective = (float)config.chargeRate();
      } else if (firing) {
         boolean fast = true;
         if (config.autoThrottle()) {
            if (!wasFiring) {
               firePhaseMs = now;
               fireCooling = false;
            }

            if (fireCooling) {
               if (now - firePhaseMs >= config.cooldownMs()) {
                  fireCooling = false;
                  firePhaseMs = now;
               } else {
                  fast = false;
               }
            } else if (now - firePhaseMs >= config.burstMs()) {
               fireCooling = true;
               firePhaseMs = now;
               fast = false;
            }
         }

         if (fast) {
            chargeMs -= 50.0 - realDelta;
            effective = (float)config.multiplier();
         } else {
            effective = 1.0F;
         }
      } else {
         effective = 1.0F;
      }

      wasFiring = firing;
      double ceiling = config.ceilingMs();
      if (chargeMs < 0.0) {
         chargeMs = 0.0;
      } else if (chargeMs > ceiling) {
         chargeMs = ceiling;
      }
   }

   static void clearForTest() {
      drive = null;
      arm = null;
      armFiring = false;
      forcedMultiplier = 0.0F;
      firePhaseMs = 0L;
      reset();
   }

   private static final class Hooks {
      @EventHandler
      private void onTickEnd(ClientTickEvent event) {
         TimerEngine.tick(System.currentTimeMillis());
      }
   }
}
