package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;

public final class Stasis {
   private static final int MAX_TICKS = 36;
   private static boolean installed;
   private static boolean frozen;
   private static int remaining;
   private static int ticksFrozen;
   private static int deadlineReleases;
   private static final Stasis.Hooks LISTENER = new Stasis.Hooks();

   private Stasis() {
   }

   public static void install() {
      if (!installed) {
         installed = true;
         AshFallClient.eventBus.register(LISTENER);
      }
   }

   public static void hold(int ticks) {
      install();
      remaining = Math.max(0, Math.min(ticks, 36));
      frozen = remaining > 0;
      ticksFrozen = 0;
   }

   public static void release() {
      frozen = false;
      remaining = 0;
   }

   public static boolean frozen() {
      return frozen;
   }

   public static int ticksFrozen() {
      return ticksFrozen;
   }

   public static String status() {
      return "stasis " + (frozen ? "HELD " + remaining + "t left" : "off") + " ticksFrozen=" + ticksFrozen + " deadlineReleases=" + deadlineReleases;
   }

   private static final class Hooks {
      @EventHandler
      private void onTick(PreClientTickEvent event) {
         if (Stasis.frozen) {
            Stasis.ticksFrozen++;
            if (--Stasis.remaining <= 0) {
               Stasis.deadlineReleases++;
               Stasis.frozen = false;
            }
         }
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         Stasis.release();
      }
   }
}
