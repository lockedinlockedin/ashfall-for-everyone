package com.notmeower.client.api.modules;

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
public enum Category {
   COMBAT("Combat"),
   MOVEMENT("Movement"),
   DUNGEONS("Dungeons"),
   KUUDRA("Kuudra"),
   SLAYER("Slayer"),
   MINING("Mining"),
   LOWBALL("Lowball"),
   SKYBLOCK_MISC("Misc", "SkyBlock Misc"),
   RAVENGUARD("Ravengard"),
   RENDER("Render"),
   UTILITY("Utility"),
   MACROS("Macros"),
   MISC("Misc"),
   HOUSING("Housing"),
   PARTY_GAMES("Party Games"),
   SETTINGS("Settings");

   private String label;
   private String fullLabel;

   private Category(String label) {
      this(label, label);
   }

   private Category(String label, String fullLabel) {
      this.label = label;
      this.fullLabel = fullLabel;
   }

   public String label() {
      return this.label;
   }

   public String fullLabel() {
      return this.fullLabel;
   }
}
