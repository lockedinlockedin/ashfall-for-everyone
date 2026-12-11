package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;

public final class AckSeam {
   private static final int MAX_HOLD_TICKS = 40;
   private static boolean installed;
   private static boolean holding;
   private static int ticksLeft;
   private static int withheld;
   private static int releasedAcks;
   private static int deadlineReleases;
   private static final AckSeam.Hooks LISTENER = new AckSeam.Hooks();

   private AckSeam() {
   }

   public static void install() {
      if (!installed) {
         installed = true;
         AshFallClient.eventBus.register(LISTENER);
      }
   }

   public static void hold(int ticks) {
      install();
      ticksLeft = Math.max(0, Math.min(ticks, 40));
      holding = ticksLeft > 0;
      withheld = 0;
      releasedAcks = 0;
   }

   public static void release() {
      holding = false;
      ticksLeft = 0;
   }

   public static boolean holding() {
      return holding;
   }

   public static int withheld() {
      return withheld;
   }

   public static String status() {
      return "ackseam "
         + (holding ? "HOLDING " + ticksLeft + "t left" : "off")
         + " withheld="
         + withheld
         + " passed="
         + releasedAcks
         + " deadlineReleases="
         + deadlineReleases;
   }

   private static final class Hooks {
      @EventHandler
      private void onSend(PacketSendEvent event) {
         if (event.getPacket() instanceof ServerboundAcceptTeleportationPacket) {
            if (AckSeam.holding) {
               AckSeam.withheld++;
               event.cancel();
            } else {
               AckSeam.releasedAcks++;
            }
         }
      }

      @EventHandler
      private void onTick(PreClientTickEvent event) {
         if (AckSeam.holding) {
            if (--AckSeam.ticksLeft <= 0) {
               AckSeam.deadlineReleases++;
               Logger.warn("ack seam released on its deadline, withheld " + AckSeam.withheld + " teleport confirmation(s)");
               AckSeam.release();
            }
         }
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         AckSeam.release();
      }
   }
}
