package com.notmeower.client.render.ui.menu;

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
public record MenuLayout(
   float width,
   float height,
   float unit,
   float wordmarkY,
   float wordmarkSize,
   float wordmarkTracking,
   float buttonX,
   float buttonTop,
   float buttonWidth,
   float buttonHeight,
   float buttonGap,
   float buttonRadius,
   float labelSize
) {
   public static final float REFERENCE_WIDTH = 1920.0F;
   public static final float REFERENCE_HEIGHT = 1080.0F;
   private static final float BUTTON_WIDTH = 320.0F;

   public static MenuLayout of(float width, float height) {
      float unit = Math.min(width / 1920.0F, height / 1080.0F);
      float wordmarkSize = textStep(78.0F * unit);
      float buttonWidth = 320.0F * unit;
      return new MenuLayout(
         width,
         height,
         unit,
         height * 0.09F,
         wordmarkSize,
         wordmarkSize * 0.13F,
         (width - buttonWidth) * 0.5F,
         height * 0.31F,
         buttonWidth,
         48.0F * unit,
         9.0F * unit,
         12.0F * unit,
         textStep(16.0F * unit)
      );
   }

   public float buttonY(int index) {
      return this.buttonTop + index * (this.buttonHeight + this.buttonGap);
   }

   public static float textStep(float size) {
      return Math.max(1.0F, Math.round(size * 4.0F) / 4.0F);
   }

   public float px(float reference) {
      return reference * this.unit;
   }
}
