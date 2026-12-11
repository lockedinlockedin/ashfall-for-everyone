package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.WorldEvent;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;

public final class DeathTick {
   public static final int CYCLE = 40;
   private static final DeathTick LISTENER = new DeathTick();
   private static volatile int phase = -1;

   private DeathTick() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static int ticksLeft() {
      int anchor = phase;
      return anchor >= 0 && LocationUtils.isCurrentArea(Island.DUNGEON) && !LocationUtils.inDungeonBoss()
         ? 40 - (int)Math.floorMod(anchor + ServerClock.ticks(), 40L)
         : -1;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      phase = -1;
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundSetTimePacket time) {
         phase = (int)Math.floorMod(time.gameTime() - ServerClock.ticks(), 40L);
      }
   }
}
