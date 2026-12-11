package com.notmeower.client.impl.dungeon.api;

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
public enum DungeonPhase {
   NONE("None", 0, null),
   CLEAR("Blood Open", 43520, "[NPC] Mort: Here, I found this map when I first entered the dungeon."),
   WATCHER("Blood Camp", 5636095, null),
   PORTAL("Portal", 16733695, "[BOSS] The Watcher: You have proven yourself. You may pass."),
   MAXOR("Maxor", 11141290, "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!"),
   STORM("Storm", 43690, "[BOSS] Storm: Pathetic Maxor, just like expected."),
   TERMINALS("Terminals", 16755200, "[BOSS] Goldor: Who dares trespass into my domain?"),
   GOLDOR("Goldor", 16755200, "The Core entrance is opening!"),
   NECRON("Necron", 16733525, "[BOSS] Necron: You went further than any human before, congratulations."),
   P5("Dragons", 11141120, "[BOSS] Necron: All this, for nothing..."),
   END("End", 0, null);

   public static final String[] BLOOD_START = new String[]{
      "[BOSS] The Watcher: Ah, we meet again...",
      "[BOSS] The Watcher: Ah, you've finally arrived.",
      "[BOSS] The Watcher: Congratulations, you made it through the Entrance.",
      "[BOSS] The Watcher: I'm starting to get tired of seeing you around here...",
      "[BOSS] The Watcher: Oh.. hello?",
      "[BOSS] The Watcher: So you made it this far... interesting.",
      "[BOSS] The Watcher: Things feel a little more roomy now, eh?",
      "[BOSS] The Watcher: You've managed to scratch and claw your way here, eh?"
   };
   private final String label;
   private final int rgb;
   private final String trigger;

   private DungeonPhase(String label, int rgb, String trigger) {
      this.label = label;
      this.rgb = rgb;
      this.trigger = trigger;
   }

   public String label() {
      return this.label;
   }

   public int argb() {
      return 0xFF000000 | this.rgb;
   }

   public String trigger() {
      return this.trigger;
   }
}
