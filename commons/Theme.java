package com.notmeower.client.commons;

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
public class Theme {
   public static int BACKGROUND = -401403626;
   public static int PANEL = -233105637;
   public static int PANEL_LIGHT = -232185819;
   public static int TEXT = -660241;
   public static int MUTED = -4613470;
   public static int RED = -53946;
   public static int RED_DARK = -9563104;
   public static int RED_LIGHT = -33909;
   public static int BORDER = -12966613;
   public static int GREEN_LIGHT = -10175108;
   public static int GREEN = -11742095;
   public static int PURPLE = -4565549;
   public static int PURPLE_LIGHT = -2572328;

   private Theme() {
   }

   public static int alpha(int color, float alpha) {
      int value = Math.max(0, Math.min(255, (int)(alpha * 255.0F)));
      return color & 16777215 | value << 24;
   }

   public static int blend(int start, int end, float factor) {
      float clamped = Math.max(0.0F, Math.min(1.0F, factor));
      int a = (int)((start >>> 24 & 0xFF) + ((end >>> 24 & 0xFF) - (start >>> 24 & 0xFF)) * clamped);
      int r = (int)((start >>> 16 & 0xFF) + ((end >>> 16 & 0xFF) - (start >>> 16 & 0xFF)) * clamped);
      int g = (int)((start >>> 8 & 0xFF) + ((end >>> 8 & 0xFF) - (start >>> 8 & 0xFF)) * clamped);
      int b = (int)((start & 0xFF) + ((end & 0xFF) - (start & 0xFF)) * clamped);
      return a << 24 | r << 16 | g << 8 | b;
   }
}
