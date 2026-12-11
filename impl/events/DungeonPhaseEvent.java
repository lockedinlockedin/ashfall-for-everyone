package com.notmeower.client.impl.events;

import com.notmeower.client.api.events.Event;
import com.notmeower.client.impl.dungeon.api.DungeonPhase;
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
public class DungeonPhaseEvent extends Event {
   private final DungeonPhase phase;
   private final DungeonPhase previous;

   public DungeonPhaseEvent(DungeonPhase phase, DungeonPhase previous) {
      this.phase = phase;
      this.previous = previous;
   }

   public DungeonPhase getPhase() {
      return this.phase;
   }

   public DungeonPhase getPrevious() {
      return this.previous;
   }
}
