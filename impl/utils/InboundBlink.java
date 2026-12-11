package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.mixin.AccessorConnection;
import io.netty.channel.Channel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;

public final class InboundBlink {
   private static final long MAX_HOLD_MS = 1500L;
   private static final int DRAIN_TICKS = 10;
   private static boolean installed;
   private static boolean holding;
   private static long heldSince;
   private static int draining;
   private static Connection held;
   private static int holds;
   private static long worstHoldMs;
   private static int deadlineReleases;
   private static final InboundBlink.Hooks LISTENER = new InboundBlink.Hooks();

   private InboundBlink() {
   }

   public static void install() {
      if (!installed) {
         installed = true;
         AshFallClient.eventBus.register(LISTENER);
      }
   }

   private static Connection connection() {
      ClientPacketListener listener = Minecraft.getInstance().getConnection();
      return listener == null ? null : listener.getConnection();
   }

   private static Channel channel(Connection connection) {
      return connection == null ? null : ((AccessorConnection)connection).ashfall$channel();
   }

   public static boolean hold() {
      install();
      if (holding) {
         return true;
      } else {
         Connection connection = connection();
         Channel channel = channel(connection);
         if (channel != null && channel.isOpen()) {
            held = connection;
            holding = true;
            draining = 0;
            heldSince = System.currentTimeMillis();
            holds++;
            connection.setReadOnly();
            return true;
         } else {
            return false;
         }
      }
   }

   public static void resume() {
      if (holding) {
         holding = false;
         long ms = System.currentTimeMillis() - heldSince;
         if (ms > worstHoldMs) {
            worstHoldMs = ms;
         }

         draining = 10;
      }
   }

   public static void abandon() {
      Channel channel = channel(held);
      if (channel != null && channel.isOpen()) {
         channel.config().setAutoRead(true);
         channel.read();
      }

      holding = false;
      draining = 0;
      held = null;
   }

   public static boolean holding() {
      return holding;
   }

   public static long heldMs() {
      return holding ? System.currentTimeMillis() - heldSince : 0L;
   }

   public static String status() {
      return "inbound "
         + (holding ? "HOLDING " + heldMs() + "ms" : (draining > 0 ? "draining" : "off"))
         + " holds="
         + holds
         + " worst="
         + worstHoldMs
         + "ms deadlineReleases="
         + deadlineReleases;
   }

   private static void onTick() {
      if (holding) {
         if (System.currentTimeMillis() - heldSince > 1500L) {
            deadlineReleases++;
            Logger.warn("inbound blink released on its deadline after " + heldMs() + "ms");
            resume();
         }
      } else {
         if (draining > 0) {
            Channel channel = channel(held);
            if (channel == null || !channel.isOpen()) {
               draining = 0;
               held = null;
               return;
            }

            channel.read();
            draining--;
            if (draining == 0) {
               channel.config().setAutoRead(true);
               channel.read();
               held = null;
            }
         }
      }
   }

   private static final class Hooks {
      @EventHandler
      private void onClientTick(PreClientTickEvent event) {
         InboundBlink.onTick();
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         if (InboundBlink.holding || InboundBlink.draining > 0) {
            InboundBlink.abandon();
         }
      }
   }
}
