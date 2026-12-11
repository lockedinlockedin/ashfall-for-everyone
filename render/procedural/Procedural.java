package com.notmeower.client.render.procedural;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class Procedural {
   public static final String[] PRESETS = new String[]{
      "Plasma",
      "Nebula",
      "Fire",
      "Electric",
      "Galaxy",
      "Aurora",
      "Oil Slick",
      "Frost",
      "Toxic",
      "Void",
      "Circuit",
      "Prism",
      "Ocean",
      "Lava",
      "Meteors",
      "Matrix",
      "Clouds",
      "Sakura",
      "Honey",
      "Retro"
   };
}
