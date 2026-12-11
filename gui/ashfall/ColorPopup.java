package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import java.util.function.IntConsumer;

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
public final class ColorPopup {
   private static final float WIDTH = 210.0F;
   private static final float HEIGHT = 196.0F;
   private static final float PAD = 11.0F;
   private static final float SQUARE_W = 162.0F;
   private static final float SQUARE_H = 124.0F;
   private static final float STRIP_W = 16.0F;
   private static final float GAP = 8.0F;
   private static final float ALPHA_H = 14.0F;
   private static final float FOOTER_H = 19.0F;
   private static final float CHECKER = 5.0F;
   private static final int[] WHEEL = new int[]{-65536, -256, -16711936, -16711681, -16776961, -65281, -65536};
   private static final int NONE = 0;
   private static final int SQUARE = 1;
   private static final int HUE = 2;
   private static final int ALPHA = 3;
   private boolean open;
   private String ownerKey = "";
   private IntConsumer live;
   private IntConsumer commit;
   private float hue;
   private float saturation;
   private float value;
   private int alpha = 255;
   private float x;
   private float y;
   private int drag = 0;
   private final TextEdit text;
   private int beforeTyping;

   public ColorPopup(TextEdit text) {
      this.text = text;
   }

   public boolean isOpen() {
      return this.open;
   }

   public boolean isOpenFor(String key) {
      return this.open && this.ownerKey.equals(key);
   }

   public void open(String key, int argb, float atX, float atY, GuiLayout layout, IntConsumer liveSink, IntConsumer commitSink) {
      if (this.text.editingColour(this)) {
         this.text.blur();
      }

      this.open = true;
      this.ownerKey = key;
      this.live = liveSink;
      this.commit = commitSink;
      this.hue = RgbSetting.hueOf(argb);
      this.saturation = RgbSetting.satOf(argb);
      this.value = RgbSetting.valOf(argb);
      this.alpha = argb >>> 24 & 0xFF;
      this.x = Math.max(layout.panelX + layout.px(6.0F), Math.min(atX, layout.panelRight() - 210.0F * layout.unit - layout.px(6.0F)));
      this.y = Math.max(layout.panelY + layout.px(6.0F), Math.min(atY, layout.panelBottom() - 196.0F * layout.unit - layout.px(6.0F)));
      this.drag = 0;
   }

   public void close() {
      if (this.text.editingColour(this)) {
         this.text.blur();
      }

      this.open = false;
      this.drag = 0;
      this.live = null;
      this.commit = null;
   }

   public boolean contains(double mouseX, double mouseY, GuiLayout layout) {
      return this.open && GuiPaint.inside(mouseX, mouseY, this.x, this.y, 210.0F * layout.unit, 196.0F * layout.unit);
   }

   public void render(GuiLayout layout, AshTheme theme) {
      if (this.open) {
         float unit = layout.unit;
         float w = 210.0F * unit;
         float h = 196.0F * unit;
         SkijaRenderer.dropShadow(this.x, this.y, w, h, layout.px(14.0F), 1.0F, layout.menuRadius);
         GuiPaint.round(this.x, this.y, w, h, layout.menuRadius, theme.menu());
         GuiPaint.border(this.x, this.y, w, h, layout.menuRadius, Math.max(1.0F, unit), theme.menuBorder());
         float sx = this.x + 11.0F * unit;
         float sy = this.y + 11.0F * unit;
         float sw = 162.0F * unit;
         float sh = 124.0F * unit;
         int pure = 0xFF000000 | RgbSetting.hsvToRgb(this.hue, 1.0F, 1.0F);
         SkijaRenderer.gradientRect(sx, sy, sw, sh, -1, pure, false);
         SkijaRenderer.gradientRect(sx, sy, sw, sh, 0, -16777216, true);
         GuiPaint.border(sx, sy, sw, sh, layout.px(3.0F), Math.max(1.0F, unit), theme.fieldBorder());
         this.knob(sx + this.saturation * sw, sy + (1.0F - this.value) * sh, unit);
         float hx = sx + sw + 8.0F * unit;
         float strip = 16.0F * unit;
         float band = sh / 6.0F;

         for (int i = 0; i < 6; i++) {
            SkijaRenderer.gradientRect(hx, sy + i * band, strip, band + 0.5F, WHEEL[i], WHEEL[i + 1], true);
         }

         GuiPaint.border(hx, sy, strip, sh, layout.px(3.0F), Math.max(1.0F, unit), theme.fieldBorder());
         GuiPaint.border(
            hx - unit * 1.5F, sy + this.hue * sh - unit * 1.5F, strip + unit * 3.0F, unit * 3.0F, unit * 1.5F, Math.max(1.0F, unit * 1.5F), theme.textBright()
         );
         float ay = sy + sh + 8.0F * unit;
         float inner = sw + 8.0F * unit + strip;
         float alphaH = 14.0F * unit;
         this.checker(sx, ay, inner, alphaH, unit, layout);
         int solid = 0xFF000000 | this.current();
         SkijaRenderer.gradientRect(sx, ay, inner, alphaH, solid & 16777215, solid, false);
         GuiPaint.border(sx, ay, inner, alphaH, layout.px(3.0F), Math.max(1.0F, unit), theme.fieldBorder());
         float alphaKnob = sx + this.alpha / 255.0F * inner;
         GuiPaint.border(
            alphaKnob - unit * 1.5F, ay - unit * 1.5F, unit * 3.0F, alphaH + unit * 3.0F, unit * 1.5F, Math.max(1.0F, unit * 1.5F), theme.textBright()
         );
         float fy = ay + alphaH + 8.0F * unit;
         float swatchW = 34.0F * unit;
         float footer = 19.0F * unit;
         this.checker(sx, fy, swatchW, footer, unit, layout);
         GuiPaint.round(sx, fy, swatchW, footer, layout.px(3.0F), this.argb());
         GuiPaint.border(sx, fy, swatchW, footer, layout.px(3.0F), Math.max(1.0F, unit), theme.fieldBorder());
         String percent = Math.round(this.alpha / 255.0F * 100.0F) + "%";
         GuiPaint.textRight(percent, sx + inner, GuiPaint.centredY(fy, footer, layout.fieldSize), layout.fieldSize, theme.textLabel());
         float fieldX = sx + swatchW + layout.px(9.0F);
         float fieldW = sx + inner - GuiPaint.width("100%", layout.fieldSize) - layout.px(9.0F) - fieldX;
         boolean editing = this.text.editingColour(this);
         GuiPaint.round(fieldX, fy, fieldW, footer, layout.px(3.0F), theme.field());
         GuiPaint.border(fieldX, fy, fieldW, footer, layout.px(3.0F), Math.max(1.0F, unit), editing ? theme.fieldBorderActive() : theme.fieldBorder());
         float pad = layout.px(5.0F);
         if (editing) {
            this.text.render(this.text.target(), fieldX + pad, fy, fieldW - pad * 2.0F, footer, layout.fieldSize, theme, true);
         } else {
            GuiPaint.text(format(this.argb()), fieldX + pad, GuiPaint.centredY(fy, footer, layout.fieldSize), layout.fieldSize, theme.textLabel());
         }
      }
   }

   private void checker(float cx, float cy, float w, float h, float unit, GuiLayout layout) {
      float cell = 5.0F * unit;
      SkijaRenderer.pushScissorRound(cx, cy, w, h, layout.px(3.0F));

      for (int row = 0; row * cell < h; row++) {
         for (int col = 0; col * cell < w; col++) {
            int shade = (row + col & 1) == 0 ? -12960438 : -14210763;
            SkijaRenderer.rect(cx + col * cell, cy + row * cell, cell, cell, shade);
         }
      }

      SkijaRenderer.popScissor();
   }

   private void knob(float cx, float cy, float unit) {
      SkijaRenderer.circle(cx, cy, 6.0F * unit, 1711276032);
      SkijaRenderer.circle(cx, cy, 4.6F * unit, -1);
      SkijaRenderer.circle(cx, cy, 3.0F * unit, this.argb() | 0xFF000000);
   }

   private int current() {
      return RgbSetting.hsvToRgb(this.hue, this.saturation, this.value);
   }

   private int argb() {
      return this.alpha << 24 | this.current();
   }

   public boolean click(double mouseX, double mouseY, GuiLayout layout) {
      if (!this.contains(mouseX, mouseY, layout)) {
         return false;
      } else {
         float unit = layout.unit;
         float sx = this.x + 11.0F * unit;
         float sy = this.y + 11.0F * unit;
         float sw = 162.0F * unit;
         float sh = 124.0F * unit;
         float hx = sx + sw + 8.0F * unit;
         float strip = 16.0F * unit;
         float ay = sy + sh + 8.0F * unit;
         float inner = sw + 8.0F * unit + strip;
         float alphaH = 14.0F * unit;
         float fy = ay + alphaH + 8.0F * unit;
         float fieldX = sx + 34.0F * unit + layout.px(9.0F);
         float fieldW = sx + inner - GuiPaint.width("100%", layout.fieldSize) - layout.px(9.0F) - fieldX;
         if (GuiPaint.inside(mouseX, mouseY, fieldX, fy, fieldW, 19.0F * unit)) {
            if (this.text.editingColour(this)) {
               this.text.placeCaret(this.text.target(), fieldX + layout.px(5.0F), layout.fieldSize, mouseX);
            } else {
               this.startTyping();
            }

            return true;
         } else {
            if (this.text.editingColour(this)) {
               this.text.blur();
            }

            if (GuiPaint.inside(mouseX, mouseY, sx, sy, sw, sh)) {
               this.drag = 1;
            } else if (GuiPaint.inside(mouseX, mouseY, hx, sy, strip, sh)) {
               this.drag = 2;
            } else {
               if (!GuiPaint.inside(mouseX, mouseY, sx, ay, inner, alphaH)) {
                  return true;
               }

               this.drag = 3;
            }

            this.dragged(mouseX, mouseY, layout);
            return true;
         }
      }
   }

   public boolean dragged(double mouseX, double mouseY, GuiLayout layout) {
      if (this.drag == 0) {
         return false;
      } else {
         float unit = layout.unit;
         float sx = this.x + 11.0F * unit;
         float sy = this.y + 11.0F * unit;
         float sw = 162.0F * unit;
         float sh = 124.0F * unit;
         float inner = sw + 8.0F * unit + 16.0F * unit;
         switch (this.drag) {
            case 1:
               this.saturation = clamp((mouseX - sx) / sw);
               this.value = 1.0F - clamp((mouseY - sy) / sh);
               break;
            case 2:
               this.hue = clamp((mouseY - sy) / sh);
               break;
            case 3:
               this.alpha = Math.round(clamp((mouseX - sx) / inner) * 255.0F);
               break;
            default:
               return false;
         }

         if (this.live != null) {
            this.live.accept(this.argb());
         }

         return true;
      }
   }

   public boolean released() {
      if (this.drag == 0) {
         return false;
      } else {
         this.drag = 0;
         if (this.commit != null) {
            this.commit.accept(this.argb());
         }

         return true;
      }
   }

   void startTyping() {
      this.beforeTyping = this.argb();
      this.text.focus(this, format(this.argb()));
   }

   void typed(String hex, boolean commit) {
      Integer argb = parse(hex, this.beforeTyping >>> 24 & 0xFF);
      if (argb == null) {
         if (commit) {
            this.revert();
         }
      } else {
         this.take(argb);
         IntConsumer sink = commit ? this.commit : this.live;
         if (sink != null) {
            sink.accept(this.argb());
         }
      }
   }

   void revert() {
      this.take(this.beforeTyping);
      if (this.live != null) {
         this.live.accept(this.argb());
      }
   }

   private void take(int argb) {
      this.hue = RgbSetting.hueOf(argb);
      this.saturation = RgbSetting.satOf(argb);
      this.value = RgbSetting.valOf(argb);
      this.alpha = argb >>> 24 & 0xFF;
   }

   static String format(int argb) {
      int a = argb >>> 24 & 0xFF;
      return a == 255 ? String.format("#%06X", argb & 16777215) : String.format("#%08X", argb);
   }

   static Integer parse(String text, int keepAlpha) {
      if (text == null) {
         return null;
      } else {
         String t = text.trim().toLowerCase(Locale.ROOT);
         if (t.indexOf(44) >= 0) {
            String[] parts = t.replaceAll("[^0-9.,]", "").split(",");
            if (parts.length >= 3 && parts.length <= 4) {
               try {
                  int r = Integer.parseInt(parts[0]);
                  int g = Integer.parseInt(parts[1]);
                  int b = Integer.parseInt(parts[2]);
                  int a = keepAlpha;
                  if (parts.length == 4) {
                     double alphaIn = Double.parseDouble(parts[3]);
                     a = (int)Math.round(alphaIn <= 1.0 ? alphaIn * 255.0 : alphaIn);
                  }

                  return r <= 255 && g <= 255 && b <= 255 && a >= 0 && a <= 255 ? a << 24 | r << 16 | g << 8 | b : null;
               } catch (NumberFormatException var10) {
                  return null;
               }
            } else {
               return null;
            }
         } else {
            if (t.startsWith("#")) {
               t = t.substring(1);
            } else if (t.startsWith("0x")) {
               t = t.substring(2);
            }

            if (!t.matches("[0-9a-f]+")) {
               return null;
            } else {
               return switch (t.length()) {
                  case 3 -> {
                     int rgb = Integer.parseInt(t, 16);
                     int r = (rgb >> 8 & 15) * 17;
                     int g = (rgb >> 4 & 15) * 17;
                     int b = (rgb & 15) * 17;
                     yield keepAlpha << 24 | r << 16 | g << 8 | b;
                  }
                  case 6 -> keepAlpha << 24 | Integer.parseInt(t, 16);
                  case 8 -> (int)Long.parseLong(t, 16);
                  default -> null;
               };
            }
         }
      }
   }

   private static float clamp(double v) {
      return (float)Math.max(0.0, Math.min(1.0, v));
   }
}
