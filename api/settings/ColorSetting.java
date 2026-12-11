package com.notmeower.client.api.settings;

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
public class ColorSetting extends Setting<Integer> {
   private int[] fills;
   private int[] edges;
   private int[] texts;

   public ColorSetting(String name, int[] fills, int[] edges, int[] texts, int index) {
      super(name, index);
      this.fills = fills;
      this.edges = edges;
      this.texts = texts;
   }

   public int fill() {
      return this.fills[this.index()];
   }

   public int edge() {
      return this.edges[this.index()];
   }

   public int text() {
      return this.texts[this.index()];
   }

   public int[] fills() {
      return this.fills;
   }

   public int count() {
      return this.fills.length;
   }

   public int index() {
      int i = this.getValue();
      return i >= 0 && i < this.fills.length ? i : 0;
   }

   public void select(int i) {
      if (i >= 0 && i < this.fills.length) {
         this.setValue(i);
      }
   }
}
