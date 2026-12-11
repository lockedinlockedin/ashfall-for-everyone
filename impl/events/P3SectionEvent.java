package com.notmeower.client.impl.events;

import com.notmeower.client.api.events.Event;
import com.notmeower.client.impl.dungeon.api.P3Sections$Section;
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
public class P3SectionEvent extends Event {
   private final P3Sections$Section section;
   private final P3Sections$Section previous;

   public P3SectionEvent(P3Sections$Section section, P3Sections$Section previous) {
      this.section = section;
      this.previous = previous;
   }

   public P3Sections$Section getSection() {
      return this.section;
   }

   public P3Sections$Section getPrevious() {
      return this.previous;
   }
}
