package com.notmeower.client.impl.dungeon.api;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.DungeonPhaseEvent;
import com.notmeower.client.impl.events.ServerTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Pattern;

public final class PhaseTracker {
   public static final String DEBUG = "phase";
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final PhaseTracker LISTENER = new PhaseTracker();
   private static volatile DungeonPhase current = DungeonPhase.NONE;
   private static volatile int ticks;
   private static final Map<DungeonPhase, PhaseTracker.Start> STARTS = new EnumMap(DungeonPhase.class);

   private PhaseTracker() {
   }

   public static void install() {
      reset();
      AshFallClient.eventBus.register(LISTENER);
   }

   public static DungeonPhase current() {
      return current;
   }

   public static int ticks() {
      return ticks;
   }

   public static synchronized PhaseTracker.Start startOf(DungeonPhase phase) {
      return (PhaseTracker.Start)STARTS.getOrDefault(phase, PhaseTracker.Start.NEVER);
   }

   public static void force(DungeonPhase phase) {
      enter(phase);
   }

   public static synchronized void forceStart(DungeonPhase phase, long millis, int atTicks) {
      STARTS.put(phase, new PhaseTracker.Start(millis, atTicks));
      if (phase != DungeonPhase.NONE) {
         current = phase;
      }

      ticks = Math.max(ticks, atTicks);
   }

   public static synchronized void reset() {
      current = DungeonPhase.NONE;
      ticks = 0;
      STARTS.clear();

      for (DungeonPhase phase : DungeonPhase.values()) {
         STARTS.put(phase, PhaseTracker.Start.NEVER);
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      enter(DungeonPhase.NONE);
   }

   @EventHandler
   private void onServerTick(ServerTickEvent event) {
      ticks++;
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String line = LEGACY_CODE.matcher(event.getMessage()).replaceAll("").trim();
         DungeonPhase entered = phaseFor(line);
         if (entered != null) {
            enter(entered);
         }
      }
   }

   public static DungeonPhase phaseFor(String plainLine) {
      for (String blood : DungeonPhase.BLOOD_START) {
         if (blood.equals(plainLine)) {
            return DungeonPhase.WATCHER;
         }
      }

      for (DungeonPhase phase : DungeonPhase.values()) {
         if (phase.trigger() != null && phase.trigger().equals(plainLine)) {
            return phase;
         }
      }

      return null;
   }

   private static void enter(DungeonPhase phase) {
      DungeonPhase previous = record(phase);
      if (previous != phase) {
         AshFallClient.eventBus.post(new DungeonPhaseEvent(phase, previous));
      }
   }

   private static synchronized DungeonPhase record(DungeonPhase phase) {
      DungeonPhase previous = current;
      current = phase;
      if (phase == DungeonPhase.NONE) {
         reset();
         return previous;
      } else {
         STARTS.put(phase, new PhaseTracker.Start(System.currentTimeMillis(), ticks));
         Debug.state("phase", "phase", phase.name() + " at tick " + ticks);
         return previous;
      }
   }

   public record Start(long millis, int ticks) {
      public static final PhaseTracker.Start NEVER = new PhaseTracker.Start(0L, 0);

      public boolean entered() {
         return this.millis != 0L;
      }
   }
}
