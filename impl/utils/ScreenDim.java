package com.notmeower.client.impl.utils;

import com.notmeower.client.render.bindings.SkijaRenderer;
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
public final class ScreenDim {
   private static final int DIM = 1073741824;
   private static boolean dimmed;
   private static float blur;
   private static boolean layered;

   private ScreenDim() {
   }

   public static void markDim() {
      dimmed = true;
   }

   public static void markBlur(float sigma) {
      blur = sigma;
   }

   public static boolean blurred() {
      return blur > 0.0F;
   }

   public static void begin() {
      layered = blur > 0.0F;
      if (layered) {
         SkijaRenderer.beginBlurLayer(blur);
      }
   }

   public static void end(float width, float height) {
      if (layered) {
         SkijaRenderer.endBlurLayer();
         layered = false;
      }

      blur = 0.0F;
      if (dimmed) {
         dimmed = false;
         SkijaRenderer.rect(0.0F, 0.0F, width, height, 1073741824);
      }
   }
}
