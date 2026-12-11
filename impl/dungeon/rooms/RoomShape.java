package com.notmeower.client.impl.dungeon.rooms;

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
public enum RoomShape {
   ONE_BY_ONE("1x1", 1),
   ONE_BY_TWO("1x2", 2),
   ONE_BY_THREE("1x3", 3),
   ONE_BY_FOUR("1x4", 4),
   TWO_BY_TWO("2x2", 4),
   L("L", 3);

   private final String id;
   private final int cells;

   private RoomShape(String id, int cells) {
      this.id = id;
      this.cells = cells;
   }

   public String id() {
      return this.id;
   }

   public int cells() {
      return this.cells;
   }

   public static RoomShape byId(String id) {
      for (RoomShape shape : values()) {
         if (shape.id.equalsIgnoreCase(id)) {
            return shape;
         }
      }

      return ONE_BY_ONE;
   }
}
