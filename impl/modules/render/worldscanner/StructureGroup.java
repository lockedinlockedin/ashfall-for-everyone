package com.notmeower.client.impl.modules.render.worldscanner;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.EnumSet;
import java.util.Set;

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
public enum StructureGroup {
   FAIRY_GROTTO("Fairy Grotto", -43521),
   SAPPHIRE("Sapphire Crystal", -11141121),
   AMBER("Amber Crystal", -22016),
   AMETHYST("Amethyst Crystal", -5635926),
   JADE("Jade Crystal", -16733696),
   TOPAZ("Topaz Crystal", -171),
   CORLEONE("Corleone", -11141291),
   GOLDEN_DRAGON("Golden Dragon", -1),
   KEY_GUARDIAN("Key Guardian", -5635926),
   XALX("Xalx", -11506176),
   PETE("Pete", -9557504),
   ODAWA("Odawa", -5592406),
   WORM_FISHING("Worm Fishing", -43691);

   private static final Set<StructureGroup> NUCLEUS = EnumSet.of(SAPPHIRE, AMBER, AMETHYST, JADE, TOPAZ);
   private final String displayName;
   private final int colour;

   private StructureGroup(String displayName, int colour) {
      this.displayName = displayName;
      this.colour = colour;
   }

   public String displayName() {
      return this.displayName;
   }

   public int colour() {
      return this.colour;
   }

   public boolean nucleus() {
      return NUCLEUS.contains(this);
   }

   public String shortName() {
      return this.displayName.endsWith(" Crystal") ? this.displayName.substring(0, this.displayName.length() - " Crystal".length()) : this.displayName;
   }
}
