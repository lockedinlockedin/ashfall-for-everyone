package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public enum Island {
   SINGLE_PLAYER("Singleplayer"),
   PRIVATE_ISLAND("Private Island"),
   GARDEN("Garden"),
   SPIDER_DEN("Spider's Den"),
   CRIMSON_ISLE("Crimson Isle"),
   THE_END("The End"),
   GOLD_MINE("Gold Mine"),
   DEEP_CAVERNS("Deep Caverns"),
   DWARVEN_MINES("Dwarven Mines"),
   CRYSTAL_HOLLOWS("Crystal Hollows"),
   FARMING_ISLAND("The Farming Islands"),
   THE_PARK("The Park"),
   DUNGEON("Catacombs"),
   DUNGEON_HUB("Dungeon Hub"),
   HUB("Hub"),
   DARK_AUCTION("Dark Auction"),
   JERRY_WORKSHOP("Jerry's Workshop"),
   KUUDRA("Kuudra"),
   MINESHAFT("Mineshaft"),
   RIFT("The Rift"),
   BACKWATER_BAYOU("Backwater Bayou"),
   GALATEA("Galatea"),
   LOTUS("Lotus Atoll"),
   SAFARI("Critter Safari"),
   UNKNOWN("(Unknown)");

   private String displayName;

   private Island(String displayName) {
      this.displayName = displayName;
   }

   public String displayName() {
      return this.displayName;
   }

   public static Island byDisplayName(String name) {
      for (Island island : values()) {
         if (island.displayName.equalsIgnoreCase(name)) {
            return island;
         }
      }

      return UNKNOWN;
   }
}
