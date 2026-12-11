package com.notmeower.client.impl.dungeon.waypoints;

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
public enum WaypointType {
   DUNGEON_BREAKER(255, 209, 220),
   DUNGEON_BREAKER_LEGIT(255, 160, 180),
   DUNGEON_BREAKER_AURA(255, 209, 220),
   PREVENT_BREAK(0, 0, 0),
   VISUAL(255, 255, 255);

   private final int red;
   private final int green;
   private final int blue;

   private WaypointType(int red, int green, int blue) {
      this.red = red;
      this.green = green;
      this.blue = blue;
   }

   public int argb(int alpha) {
      return (alpha & 0xFF) << 24 | this.red << 16 | this.green << 8 | this.blue;
   }

   public static WaypointType byName(String name) {
      for (WaypointType type : values()) {
         if (type.name().equalsIgnoreCase(name)) {
            return type;
         }
      }

      return null;
   }
}
