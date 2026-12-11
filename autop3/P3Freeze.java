package com.notmeower.client.autop3;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.utils.Stasis;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;

public final class P3Freeze {
   public static final int MAX_TICKS = 36;
   private static boolean holding;
   private static volatile int velocities;
   private static volatile String lastLaunch = "nothing yet";
   private static boolean installed;
   private static final P3Freeze.Hooks LISTENER = new P3Freeze.Hooks();

   private P3Freeze() {
   }

   public static void install() {
      if (!installed) {
         installed = true;
         AshFallClient.eventBus.register(LISTENER);
      }
   }

   public static int velocities() {
      return velocities;
   }

   public static String lastLaunch() {
      return lastLaunch;
   }

   public static void onKnockbackLanded(String by) {
      lastLaunch = by;
      velocities++;
   }

   public static void hold() {
      Stasis.hold(36);
      holding = true;
   }

   public static void release() {
      if (holding) {
         holding = false;
         Stasis.release();
      }
   }

   public static boolean holding() {
      if (holding && !Stasis.frozen()) {
         holding = false;
      }

      return holding;
   }

   public static void onTeleportAccepted() {
      release();
   }

   private static final class Hooks {
      @EventHandler
      private void onSend(PacketSendEvent event) {
         if (event.getPacket() instanceof ServerboundAcceptTeleportationPacket && Minecraft.getInstance().isSameThread()) {
            P3Freeze.onTeleportAccepted();
         }
      }
   }
}
