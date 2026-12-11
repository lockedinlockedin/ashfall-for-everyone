package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket;

public final class PingTracker {
   private static final PingTracker LISTENER = new PingTracker();
   private static volatile long requestTime = -1L;
   private static volatile long requestNanos;
   private static volatile int currentMs = -1;
   private static int ticks;

   private PingTracker() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static int currentMs() {
      return currentMs;
   }

   public static void remeasure() {
      requestTime = -1L;
      ticks = 80;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (requestTime >= 0L && System.nanoTime() - requestNanos > 10000000000L) {
         requestTime = -1L;
         currentMs = -1;
      }

      if (++ticks >= 80 && requestTime < 0L) {
         ticks = 0;
         ClientPacketListener connection = Minecraft.getInstance().getConnection();
         if (connection == null) {
            currentMs = -1;
         } else {
            long stamp = System.currentTimeMillis();
            requestNanos = System.nanoTime();
            requestTime = stamp;
            connection.send(new ServerboundPingRequestPacket(stamp));
         }
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPongResponsePacket pong && pong.time() == requestTime) {
         currentMs = (int)Math.min(2147483647L, Math.max(0L, (System.nanoTime() - requestNanos) / 1000000L));
         requestTime = -1L;
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      requestTime = -1L;
      ticks = 80;
      if (Minecraft.getInstance().getConnection() == null) {
         currentMs = -1;
      }
   }
}
