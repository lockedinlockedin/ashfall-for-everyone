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
public record ListLayout(
   float[] actionWidths,
   float width,
   float height,
   float unit,
   float titleY,
   float titleSize,
   float titleTracking,
   float cornerY,
   float cornerHeight,
   float backX,
   float backWidth,
   float vanillaX,
   float vanillaWidth,
   float listX,
   float listY,
   float listWidth,
   float listHeight,
   float rowHeight,
   float rowGap,
   float rowRadius,
   float actionY,
   float actionHeight,
   float actionGap,
   float actionRadius,
   float actionLabelSize
) {
   private static final float ACTION_HEIGHT = 50.0F;

   public static ListLayout of(float width, float height, float[] actionWidths) {
      return of(width, height, actionWidths, 104.0F);
   }

   public static ListLayout of(float width, float height, float[] actionWidths, float rowHeightRef) {
      float unit = MenuLayout.of(width, height).unit();
      float listWidth = Math.min(width * 0.94F, 1360.0F * unit);
      float listTop = height * 0.175F;
      float listBottom = height * (actionWidths.length == 0 ? 0.93F : 0.805F);
      float cornerHeight = 35.0F * unit;
      float backWidth = 82.0F * unit;
      float vanillaWidth = 96.0F * unit;
      return new ListLayout(
         actionWidths,
         width,
         height,
         unit,
         height * 0.085F,
         MenuLayout.textStep(42.0F * unit),
         MenuLayout.textStep(42.0F * unit) * 0.025F,
         26.0F * unit,
         cornerHeight,
         28.0F * unit,
         backWidth,
         width - 28.0F * unit - vanillaWidth,
         vanillaWidth,
         (width - listWidth) * 0.5F,
         listTop,
         listWidth,
         listBottom - listTop,
         rowHeightRef * unit,
         9.0F * unit,
         13.0F * unit,
         height * 0.915F - 50.0F * unit,
         50.0F * unit,
         9.0F * unit,
         10.0F * unit,
         MenuLayout.textStep(13.5F * unit)
      );
   }

   public ListLayout withList(float top, float bandHeight) {
      return new ListLayout(
         this.actionWidths,
         this.width,
         this.height,
         this.unit,
         this.titleY,
         this.titleSize,
         this.titleTracking,
         this.cornerY,
         this.cornerHeight,
         this.backX,
         this.backWidth,
         this.vanillaX,
         this.vanillaWidth,
         this.listX,
         top,
         this.listWidth,
         bandHeight,
         this.rowHeight,
         this.rowGap,
         this.rowRadius,
         this.actionY,
         this.actionHeight,
         this.actionGap,
         this.actionRadius,
         this.actionLabelSize
      );
   }

   public ListLayout withBand(float x, float top, float bandWidth, float bandHeight) {
      return new ListLayout(
         this.actionWidths,
         this.width,
         this.height,
         this.unit,
         this.titleY,
         this.titleSize,
         this.titleTracking,
         this.cornerY,
         this.cornerHeight,
         this.backX,
         this.backWidth,
         this.vanillaX,
         this.vanillaWidth,
         x,
         top,
         bandWidth,
         bandHeight,
         this.rowHeight,
         this.rowGap,
         this.rowRadius,
         this.actionY,
         this.actionHeight,
         this.actionGap,
         this.actionRadius,
         this.actionLabelSize
      );
   }

   public float actionWidth(int index) {
      return this.actionWidths[index] * this.unit;
   }

   public float actionX(int index) {
      float total = 0.0F;

      for (float w : this.actionWidths) {
         total += w * this.unit;
      }

      total += this.actionGap * (this.actionWidths.length - 1);
      float x = (this.width - total) * 0.5F;

      for (int i = 0; i < index; i++) {
         x += this.actionWidths[i] * this.unit + this.actionGap;
      }

      return x;
   }

   public int actionCount() {
      return this.actionWidths.length;
   }

   public float rowStride() {
      return this.rowHeight + this.rowGap;
   }

   public float px(float reference) {
      return reference * this.unit;
   }
}
