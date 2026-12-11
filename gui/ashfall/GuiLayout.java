package com.notmeower.client.gui.ashfall;

import com.notmeower.client.render.bindings.SkijaRenderer;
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
public final class GuiLayout {
   public static final float REFERENCE_WIDTH = 1920.0F;
   public static final float REFERENCE_HEIGHT = 1080.0F;
   private static final float PANEL_W = 1110.0F;
   private static final float PANEL_H = 640.0F;
   private static final float RAIL_W = 208.0F;
   private static final float DRAWER_W = 310.0F;
   private static final float MARGIN = 18.0F;
   private static final float BASELINE = 1.3F;
   public final float width;
   public final float height;
   public final float unit;
   public final float panelX;
   public final float panelY;
   public final float panelW;
   public final float panelH;
   public final float panelRadius;
   public final float railX;
   public final float railW;
   public final float railPadX;
   public final float railTop;
   public final float railBottom;
   public final float brandH;
   public final float logoSize;
   public final float brandGap;
   public final float brandPadX;
   public final float wordSize;
   public final float wordTracking;
   public final float catH;
   public final float catGap;
   public final float catRadius;
   public final float catPadX;
   public final float catSize;
   public final float indicatorW;
   public final float indicatorInset;
   public final float subH;
   public final float subRadius;
   public final float subIndent;
   public final float subSize;
   public final float settingsSlotGap;
   public final float workX;
   public final float workW;
   public final float workPadX;
   public final float workPadTop;
   public final float workPadBottom;
   public final float headingH;
   public final float kickerSize;
   public final float kickerTracking;
   public final float kickerGap;
   public final float titleSize;
   public final float gridGap;
   public final float rowH;
   public final float rowRadius;
   public final float rowPadX;
   public final float nameSize;
   public final float descSize;
   public final float switchW;
   public final float switchH;
   public final float switchKnob;
   public final float switchInset;
   public final float drawerW;
   public final float drawerPadX;
   public final float drawerPadY;
   public final float drawerTitleSize;
   public final float closeH;
   public final float copyGapTop;
   public final float copyGapBottom;
   public final float copyLine;
   public final float settingPadY;
   public final float labelSize;
   public final float fieldH;
   public final float fieldRadius;
   public final float fieldSize;
   public final float optionH;
   public final float menuRadius;
   public final float themeCardH;
   public final float themeGap;
   public final float themePad;
   public final float themeRadius;
   public final float swatchH;
   public final float swatchRadius;
   public final float themeNameSize;
   public final float themeNoteSize;
   public final float tipMaxW;
   public final float tipPadX;
   public final float tipPadY;
   public final float tipRadius;
   public final float tipSize;
   public final float tipLine;
   private static final float MIN_DEVICE_TEXT = 9.0F;

   private GuiLayout(float width, float height, float unit, float shiftX) {
      this.width = width;
      this.height = height;
      this.unit = unit;
      this.panelW = 1110.0F * unit;
      this.panelH = 640.0F * unit;
      this.panelX = Math.round((width - this.panelW) * 0.5F - shiftX);
      this.panelY = Math.round((height - this.panelH) * 0.5F);
      this.panelRadius = 12.0F * unit;
      this.railX = this.panelX;
      this.railW = 208.0F * unit;
      this.railPadX = 13.0F * unit;
      this.railTop = 17.0F * unit;
      this.railBottom = 13.0F * unit;
      this.brandH = 54.0F * unit;
      this.logoSize = 31.0F * unit;
      this.brandGap = 10.0F * unit;
      this.brandPadX = 9.0F * unit;
      this.wordSize = text(14.0F * unit);
      this.wordTracking = this.wordSize * 0.14F;
      this.catH = 38.0F * unit;
      this.catGap = 2.0F * unit;
      this.catRadius = 7.0F * unit;
      this.catPadX = 12.0F * unit;
      this.catSize = text(12.0F * unit);
      this.indicatorW = 2.0F * unit;
      this.indicatorInset = 10.0F * unit;
      this.subH = 31.0F * unit;
      this.subRadius = 6.0F * unit;
      this.subIndent = 23.0F * unit;
      this.subSize = text(11.0F * unit);
      this.settingsSlotGap = 11.0F * unit;
      this.workX = this.panelX + this.railW;
      this.workW = this.panelW - this.railW;
      this.workPadX = 29.0F * unit;
      this.workPadTop = 27.0F * unit;
      this.workPadBottom = 30.0F * unit;
      this.headingH = 68.0F * unit;
      this.kickerSize = text(10.0F * unit);
      this.kickerTracking = this.kickerSize * 0.14F;
      this.kickerGap = 7.0F * unit;
      this.titleSize = text(24.0F * unit);
      this.gridGap = 10.0F * unit;
      this.rowH = 62.0F * unit;
      this.rowRadius = 8.0F * unit;
      this.rowPadX = 18.0F * unit;
      this.nameSize = text(13.0F * unit);
      this.descSize = text(11.0F * unit);
      this.switchW = 38.0F * unit;
      this.switchH = 22.0F * unit;
      this.switchKnob = 14.0F * unit;
      this.switchInset = 3.0F * unit;
      this.drawerW = Math.min(310.0F * unit, this.workW - 24.0F * unit);
      this.drawerPadX = 24.0F * unit;
      this.drawerPadY = 27.0F * unit;
      this.drawerTitleSize = text(18.0F * unit);
      this.closeH = 32.0F * unit;
      this.copyGapTop = 14.0F * unit;
      this.copyGapBottom = 23.0F * unit;
      this.copyLine = this.descSize * 1.5F;
      this.settingPadY = 15.0F * unit;
      this.labelSize = text(11.0F * unit);
      this.fieldH = 35.0F * unit;
      this.fieldRadius = 6.0F * unit;
      this.fieldSize = text(11.0F * unit);
      this.optionH = 34.0F * unit;
      this.menuRadius = 8.0F * unit;
      this.themeCardH = 127.0F * unit;
      this.themeGap = 11.0F * unit;
      this.themePad = 15.0F * unit;
      this.themeRadius = 9.0F * unit;
      this.swatchH = 47.0F * unit;
      this.swatchRadius = 6.0F * unit;
      this.themeNameSize = text(12.0F * unit);
      this.themeNoteSize = text(11.0F * unit);
      this.tipMaxW = 264.0F * unit;
      this.tipPadX = 12.0F * unit;
      this.tipPadY = 9.0F * unit;
      this.tipRadius = 7.0F * unit;
      this.tipSize = text(11.0F * unit);
      this.tipLine = this.tipSize * 1.5F;
   }

   public static GuiLayout of(float width, float height, double scalePercent) {
      return of(width, height, scalePercent, 0.0F);
   }

   public static GuiLayout of(float width, float height, double scalePercent, float shiftX) {
      float base = Math.min(width / 1920.0F, height / 1080.0F) * 1.3F;
      float scaled = base * (float)Math.max(0.5, Math.min(1.5, scalePercent / 100.0));
      float fitW = (width - 36.0F * scaled) / 1110.0F;
      float fitH = (height - 36.0F * scaled) / 640.0F;
      float unit = Math.max(0.05F, Math.min(scaled, Math.min(fitW, fitH)));
      return new GuiLayout(width, height, unit, shiftX);
   }

   public float px(float reference) {
      return reference * this.unit;
   }

   public static float text(float size) {
      float ratio = SkijaRenderer.overlayPixelRatio();
      if (ratio <= 0.0F) {
         ratio = 1.0F;
      }

      float device = Math.max(9.0F, Math.round(size * ratio));
      return device / ratio;
   }

   public float panelRight() {
      return this.panelX + this.panelW;
   }

   public float panelBottom() {
      return this.panelY + this.panelH;
   }

   public float contentTop() {
      return this.panelY + this.workPadTop + this.headingH;
   }

   public float contentLeft() {
      return this.workX + this.workPadX;
   }

   public float contentWidth() {
      return this.workW - this.workPadX * 2.0F;
   }

   public float contentHeight() {
      return this.panelBottom() - this.workPadBottom - this.contentTop();
   }

   public int columns(float available) {
      return available < 420.0F * this.unit ? 1 : 2;
   }

   public float columnWidth(float available) {
      int columns = this.columns(available);
      return (available - this.gridGap * (columns - 1)) / columns;
   }
}
