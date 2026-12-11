package com.notmeower.client.gui.ashfall;

import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import java.util.Objects;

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
public final class Tooltip {
   private static final String MOTION = "tooltip:show";
   private static final float DELAY_MS = 70.0F;
   private static final float IN_MS = 165.0F;
   private static final float OUT_MS = 110.0F;
   private static final float RISE = 5.0F;
   private static final float POP = 0.965F;
   private static final float OFFSET_X = 15.0F;
   private static final float OFFSET_Y = 19.0F;
   private static final float FLIP_GAP = 12.0F;
   private static final float EDGE = 8.0F;
   private static final int MAX_LINES = 4;
   private String wanted;
   private String wantedCopy = "";
   private long wantedSince;
   private String shown;
   private String copy = "";
   private float pointerX;
   private float pointerY;

   public void advance(Motions motions, String key, String text, double mouseX, double mouseY) {
      this.pointerX = (float)mouseX;
      this.pointerY = (float)mouseY;
      String target = text != null && !text.isEmpty() ? key : null;
      if (!Objects.equals(target, this.wanted)) {
         this.wanted = target;
         this.wantedCopy = target == null ? "" : text;
         this.wantedSince = System.currentTimeMillis();
      } else if (target != null) {
         this.wantedCopy = text;
      }

      Motion show = motions.of("tooltip:show", 0.0F);
      boolean rested = this.wanted != null && System.currentTimeMillis() - this.wantedSince >= (long)motions.ms(70.0F);
      if (!rested) {
         show.to(0.0F, motions.ms(110.0F), Ease.SOFT);
         if (show.get() <= 0.002F) {
            this.shown = null;
            this.copy = "";
         }
      } else {
         if (!this.wanted.equals(this.shown)) {
            this.shown = this.wanted;
            show.snap(0.0F);
         }

         this.copy = this.wantedCopy;
         show.to(1.0F, motions.ms(165.0F), Ease.SOFT);
      }
   }

   public String showing() {
      return this.shown != null && !this.copy.isEmpty() ? this.copy : null;
   }

   public void clear() {
      this.wanted = null;
      this.wantedCopy = "";
      this.shown = null;
      this.copy = "";
   }

   public void render(GuiLayout layout, AshTheme theme, Motions motions) {
      float show = motions.of("tooltip:show", 0.0F).get();
      if (this.shown != null && !this.copy.isEmpty() && !(show <= 0.004F)) {
         List<String> lines = GuiPaint.wrap(this.copy, layout.tipMaxW - layout.tipPadX * 2.0F, layout.tipSize, 4);
         if (!lines.isEmpty()) {
            float widest = 0.0F;

            for (String line : lines) {
               widest = Math.max(widest, GuiPaint.width(line, layout.tipSize));
            }

            float w = widest + layout.tipPadX * 2.0F;
            float h = lines.size() * layout.tipLine + layout.tipPadY * 2.0F;
            float[] at = place(layout, w, h, this.pointerX, this.pointerY);
            float x = at[0];
            float y = at[1] + (1.0F - show) * layout.px(5.0F);
            float grown = 0.965F + 0.035000026F * show;
            float scale = grown >= 0.9995F ? 1.0F : SkijaRenderer.snapScale(grown);
            float originX = x >= this.pointerX ? x : x + w;
            float originY = y >= this.pointerY ? y : y + h;
            SkijaRenderer.save();
            SkijaRenderer.globalAlpha(show);
            SkijaRenderer.translate(originX, originY);
            SkijaRenderer.scale(scale, scale);
            SkijaRenderer.translate(-originX, -originY);
            SkijaRenderer.dropShadow(x, y, w, h, layout.px(18.0F), 1.0F, layout.tipRadius);
            GuiPaint.round(x, y, w, h, layout.tipRadius, theme.menu());
            GuiPaint.border(x, y, w, h, layout.tipRadius, Math.max(1.0F, layout.unit), theme.menuBorder());
            float lineY = y + layout.tipPadY;

            for (String line : lines) {
               GuiPaint.text(line, x + layout.tipPadX, lineY, layout.tipSize, theme.text());
               lineY += layout.tipLine;
            }

            SkijaRenderer.restore();
         }
      }
   }

   static float[] place(GuiLayout layout, float w, float h, float pointerX, float pointerY) {
      float edge = layout.px(8.0F);
      float right = Math.min(layout.panelRight(), layout.width - edge);
      float x = pointerX + layout.px(15.0F);
      if (x + w > right) {
         x = pointerX - layout.px(15.0F) - w;
      }

      x = Math.max(edge, Math.min(x, layout.width - w - edge));
      float bottom = Math.min(layout.panelBottom(), layout.height - edge);
      float y = pointerY + layout.px(19.0F);
      if (y + h > bottom) {
         y = pointerY - layout.px(12.0F) - h;
      }

      y = Math.max(edge, Math.min(y, layout.height - h - edge));
      return new float[]{x, y};
   }
}
