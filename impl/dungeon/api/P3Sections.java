package com.notmeower.client.impl.dungeon.api;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.dungeon.api.P3Sections.1;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.DungeonPhaseEvent;
import com.notmeower.client.impl.events.P3SectionEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.regex.Pattern;

public final class P3Sections {
   public static final String DEBUG = "p3section";
   private static final String GATE_DESTROYED = "The gate has been destroyed!";
   private static final Pattern LAST_OF_SECTION = Pattern.compile("(?:completed a device!|activated a terminal!|activated a lever!) \\((\\d+)/\\1\\)$");
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final P3Sections LISTENER = new P3Sections();
   private static volatile P3Sections.Section current;
   private static volatile long startMillis;
   private static volatile int startTicks;
   private static volatile boolean gateDestroyed;
   private static volatile boolean completionSeen;

   private P3Sections() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static P3Sections.Section current() {
      return current;
   }

   public static long startMillis() {
      return startMillis;
   }

   public static int startTicks() {
      return startTicks;
   }

   public static void force(P3Sections.Section section) {
      P3Sections.Section previous = current;
      current = section;
      startMillis = System.currentTimeMillis();
      startTicks = PhaseTracker.ticks();
      gateDestroyed = false;
      completionSeen = false;
      AshFallClient.eventBus.post(new P3SectionEvent(section, previous));
   }

   public static void reset() {
      P3Sections.Section previous = current;
      current = null;
      startMillis = 0L;
      startTicks = 0;
      gateDestroyed = false;
      completionSeen = false;
      if (previous != null) {
         AshFallClient.eventBus.post(new P3SectionEvent(null, previous));
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      reset();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   @EventHandler
   private void onPhase(DungeonPhaseEvent event) {
      switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$api$DungeonPhase[event.getPhase().ordinal()]) {
         case 1:
            reset();
            break;
         case 2:
            if (onFloorSeven()) {
               force(P3Sections.Section.S1);
            }
            break;
         case 3:
            if (current == P3Sections.Section.S4) {
               reset();
            }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         feed(event.getMessage());
      }
   }

   public static void feed(String rawLine) {
      if (current != null && rawLine != null) {
         String message = LEGACY_CODE.matcher(rawLine).replaceAll("").trim();
         if ("The gate has been destroyed!".equals(message)) {
            gateDestroyed = true;
            advance();
         } else {
            if (LAST_OF_SECTION.matcher(message).find()) {
               completionSeen = true;
               advance();
            }
         }
      }
   }

   private static void advance() {
      if (gateDestroyed && completionSeen) {
         P3Sections.Section next = switch (current) {
            case null -> null;
            case S1 -> P3Sections.Section.S2;
            case S2 -> P3Sections.Section.S3;
            case S3 -> P3Sections.Section.S4;
            case S4 -> null;
         };
         if (next != null) {
            P3Sections.Section previous = current;
            current = next;
            startMillis = System.currentTimeMillis();
            startTicks = PhaseTracker.ticks();
            gateDestroyed = false;
            completionSeen = false;
            Debug.state("p3section", "section", previous + " -> " + next);
            AshFallClient.eventBus.post(new P3SectionEvent(next, previous));
         }
      }
   }

   private static boolean onFloorSeven() {
      return LocationUtils.isCurrentArea(Island.DUNGEON) && LocationUtils.isFloor(7);
   }

   public static enum Section {
      S1,
      S2,
      S3,
      S4;
   }
}
