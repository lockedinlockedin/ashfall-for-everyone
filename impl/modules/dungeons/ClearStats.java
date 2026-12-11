package com.notmeower.client.impl.modules.dungeons;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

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
final class ClearStats {
   private final AutoClearModule clear;
   int impactHops;
   final int[] phaseTime = new int[AutoClearModule$Phase.values().length];
   int follows;
   int salvations;
   int walks;
   int warps;
   int kills;
   int strikes;
   int doorClicks;
   int keysTaken;
   int stalls;
   final List<Integer> arriveToPress = new ArrayList();
   int unpressedInReach;
   int prefires;
   int driftLegs;
   int driftFails;
   int offLandings;
   volatile int blockedLines;
   int transmissions;
   int bursts;
   int burstPresses;
   double walkedBlocks;
   double transmittedBlocks;
   double warpedBlocks;

   ClearStats(AutoClearModule clear) {
      this.clear = clear;
   }

   void reset() {
      this.impactHops = 0;
      this.prefires = 0;
      this.unpressedInReach = 0;
      this.offLandings = 0;
      this.blockedLines = 0;
      this.arriveToPress.clear();
      this.driftLegs = 0;
      this.driftFails = 0;
      this.salvations = 0;
      this.stalls = 0;
      this.walks = 0;
      this.follows = 0;
      this.transmissions = 0;
      this.bursts = 0;
      this.burstPresses = 0;
      this.walkedBlocks = 0.0;
      this.transmittedBlocks = 0.0;
      this.warpedBlocks = 0.0;
      this.warps = 0;
      this.kills = 0;
      this.strikes = 0;
      this.doorClicks = 0;
      this.keysTaken = 0;
   }

   String phaseTimes() {
      StringBuilder out = new StringBuilder();

      for (AutoClearModule$Phase p : AutoClearModule$Phase.values()) {
         if (this.phaseTime[p.ordinal()] > 0) {
            out.append(out.isEmpty() ? "" : ",").append(p).append('=').append(this.phaseTime[p.ordinal()]);
         }
      }

      return out.toString();
   }

   String arriveToPressLine() {
      if (this.arriveToPress.isEmpty()) {
         return "none";
      } else {
         List<Integer> sorted = new ArrayList(this.arriveToPress);
         Collections.sort(sorted);
         return "median " + sorted.get(sorted.size() / 2) + " max " + sorted.getLast() + " of " + sorted.size();
      }
   }

   String travelShares() {
      double all = Math.max(1.0E-6, this.walkedBlocks + this.transmittedBlocks + this.warpedBlocks);
      return String.format(
         Locale.ROOT,
         "walk %.0f (%.0f%%) transmission %.0f (%.0f%%, %d uses, %d in %d bursts) etherwarp %.0f (%.0f%%)",
         this.walkedBlocks,
         100.0 * this.walkedBlocks / all,
         this.transmittedBlocks,
         100.0 * this.transmittedBlocks / all,
         this.transmissions,
         this.burstPresses,
         this.bursts,
         this.warpedBlocks,
         100.0 * this.warpedBlocks / all
      );
   }
}
