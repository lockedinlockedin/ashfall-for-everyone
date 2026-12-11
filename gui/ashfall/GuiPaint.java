package com.notmeower.client.gui.ashfall;

import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.utils.ClientIdentity;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.ui.menu.MenuText;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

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
public final class GuiPaint {
   private static final int WRAP_CACHE_SIZE = 512;
   private static final Map<GuiPaint.WrapKey, List<String>> WRAP_CACHE = new LinkedHashMap<GuiPaint.WrapKey, List<String>>(512, 0.75F, true) {
      protected boolean removeEldestEntry(Entry<GuiPaint.WrapKey, List<String>> eldest) {
         return this.size() > 512;
      }
   };
   public static final String MARK = "assets/ashfall/logo.png";
   private static final float SHADOW_BLUR = 5.0F;
   private static final float SHADOW_DROP = 3.5F;
   private static final float SHADOW_ALPHA = 150.0F;

   private GuiPaint() {
   }

   public static SkijaFont face() {
      return MenuText.face();
   }

   public static void logo(float x, float y, float size) {
      String custom = ClientIdentity.logo();
      SkijaRenderer.image(custom == null ? "assets/ashfall/logo.png" : custom, x, y, size, size);
   }

   public static float width(String text, float size) {
      return text != null && !text.isEmpty() ? SkijaRenderer.textWidthFace(text, size, face()) : 0.0F;
   }

   public static void text(String value, float x, float y, float size, int colour) {
      if (value != null && !value.isEmpty()) {
         SkijaRenderer.textFace(ClientIdentity.scrub(value), x, snap(y), size, colour, face());
      }
   }

   public static float snap(float y) {
      float ratio = SkijaRenderer.overlayPixelRatio();
      return ratio <= 0.0F ? y : Math.round(y * ratio) / ratio;
   }

   public static void textRight(String value, float right, float y, float size, int colour) {
      if (value != null && !value.isEmpty()) {
         String scrubbed = ClientIdentity.scrub(value);
         SkijaRenderer.textFace(scrubbed, right - width(scrubbed, size), snap(y), size, colour, face());
      }
   }

   public static float centredY(float boxY, float boxHeight, float size) {
      return snap(MenuText.centredY(boxY, boxHeight, size));
   }

   public static void tracked(String value, float x, float y, float size, int colour, float tracking) {
      MenuText.drawTracked(value, x, snap(y), size, colour, tracking);
   }

   public static String fit(String value, float room, float size) {
      if (value != null && !value.isEmpty() && !(room <= 0.0F)) {
         String scrubbed = ClientIdentity.scrub(value);
         if (width(scrubbed, size) <= room) {
            return scrubbed;
         } else {
            int low = 0;
            int high = scrubbed.length();

            while (low < high) {
               int mid = (low + high + 1) / 2;
               if (width(scrubbed.substring(0, mid) + "…", size) <= room) {
                  low = mid;
               } else {
                  high = mid - 1;
               }
            }

            return scrubbed.substring(0, Math.max(1, low)) + "…";
         }
      } else {
         return "";
      }
   }

   public static List<String> wrap(String value, float room, float size, int maxLines) {
      if (value != null && !value.isEmpty() && !(room <= 0.0F) && maxLines > 0) {
         String scrubbed = ClientIdentity.scrub(value);
         GuiPaint.WrapKey key = new GuiPaint.WrapKey(scrubbed, size, Math.round(room), maxLines);
         List<String> cached = (List<String>)WRAP_CACHE.get(key);
         if (cached != null) {
            return cached;
         } else {
            List<String> lines = new ArrayList(maxLines);
            StringBuilder line = new StringBuilder();
            int index = 0;
            int length = scrubbed.length();

            while (index < length && lines.size() < maxLines) {
               int space = scrubbed.indexOf(32, index);
               String word = space < 0 ? scrubbed.substring(index) : scrubbed.substring(index, space);
               String candidate = line.isEmpty() ? word : line + " " + word;
               if (width(candidate, size) <= room) {
                  line.setLength(0);
                  line.append(candidate);
                  index = space < 0 ? length : space + 1;
               } else if (line.isEmpty()) {
                  String cut = fit(word, room, size);
                  lines.add(cut);
                  index += Math.max(1, cut.length() - 1);
               } else {
                  lines.add(line.toString());
                  line.setLength(0);
               }
            }

            if (!line.isEmpty() && lines.size() < maxLines) {
               lines.add(line.toString());
            } else if (!line.isEmpty() || index < length) {
               int last = lines.size() - 1;
               if (last >= 0) {
                  lines.set(last, fit((String)lines.get(last) + " " + (line.isEmpty() ? "" : line), room, size));
               }
            }

            List<String> result = List.copyOf(lines);
            WRAP_CACHE.put(key, result);
            return result;
         }
      } else {
         return List.of();
      }
   }

   public static void rect(float x, float y, float w, float h, int colour) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         SkijaRenderer.rect(x, y, w, h, colour);
      }
   }

   public static void round(float x, float y, float w, float h, float radius, int colour) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         SkijaRenderer.rect(x, y, w, h, colour, Math.min(radius, Math.min(w, h) * 0.5F));
      }
   }

   public static void border(float x, float y, float w, float h, float radius, float thickness, int colour) {
      if (!(w <= 0.0F) && !(h <= 0.0F) && !(thickness <= 0.0F)) {
         float inset = thickness * 0.5F;
         SkijaRenderer.hollowRect(
            x + inset, y + inset, w - thickness, h - thickness, thickness, colour, Math.max(0.0F, Math.min(radius, Math.min(w, h) * 0.5F) - inset)
         );
      }
   }

   public static void cardShadow(GuiLayout layout, float x, float y, float w, float h, float radius, float strength) {
      if (!(strength <= 0.01F) && !(w <= 0.0F) && !(h <= 0.0F)) {
         float lift = Math.min(1.0F, strength);
         int colour = (int)(150.0F * lift) << 24;
         SkijaRenderer.borderShadow(x, y, w, h, layout.px(5.0F), layout.px(1.0F) * lift, radius, colour, 0.0F, layout.px(3.5F) * lift);
      }
   }

   public static void indicator(GuiLayout layout, AshTheme theme, float x, float y, float h) {
      if (ClickGuiModule.I.indicatorLine.get()) {
         round(x, y, layout.indicatorW, h, layout.indicatorW * 0.5F, theme.accent());
      }
   }

   public static void hairline(float x, float y, float w, int colour) {
      float thickness = 1.0F / SkijaRenderer.overlayPixelRatio();
      rect(x, y, w, Math.max(thickness, 0.5F), colour);
   }

   public static void hairlineV(float x, float y, float h, int colour) {
      float thickness = 1.0F / SkijaRenderer.overlayPixelRatio();
      rect(x, y, Math.max(thickness, 0.5F), h, colour);
   }

   public static void toggle(float x, float y, GuiLayout layout, float on, AshTheme theme) {
      float w = layout.switchW;
      float h = layout.switchH;
      int track = AshTheme.blend(theme.track(), theme.accent(), on);
      int edge = AshTheme.blend(theme.trackBorder(), theme.accent(), on);
      round(x, y, w, h, h * 0.5F, track);
      border(x, y, w, h, h * 0.5F, Math.max(1.0F, layout.unit), edge);
      float knob = layout.switchKnob;
      float inset = layout.switchInset;
      float travel = w - knob - inset * 2.0F;
      float knobX = x + inset + travel * on;
      int knobColour = AshTheme.blend(theme.knob(), theme.onAccent(), on);
      SkijaRenderer.circle(knobX + knob * 0.5F, y + h * 0.5F, knob * 0.5F, knobColour);
   }

   public static float knobInset(float trackHeight) {
      return trackHeight * 1.05F;
   }

   public static float sliderTravel(float w, float h) {
      return Math.max(1.0F, w - knobInset(h) * 2.0F);
   }

   public static float knobX(float x, float w, float h, float fraction) {
      return x + knobInset(h) + sliderTravel(w, h) * Math.max(0.0F, Math.min(1.0F, fraction));
   }

   public static float sliderFraction(float x, float w, float h, double mouseX) {
      return (float)((mouseX - x - knobInset(h)) / sliderTravel(w, h));
   }

   public static void slider(float x, float y, float w, float h, float fraction, AshTheme theme) {
      float radius = h * 0.5F;
      round(x, y, w, h, radius, theme.track());
      float knobX = knobX(x, w, h, fraction);
      float filled = knobX - x;
      if (filled > 0.5F) {
         round(x, y, Math.max(h, filled), h, radius, theme.accent());
      }

      SkijaRenderer.circle(knobX, y + radius, knobInset(h), theme.textBright());
   }

   public static void chevron(float centreX, float centreY, float size, float degrees, float thickness, int colour) {
      double radians = Math.toRadians(degrees);
      float cos = (float)Math.cos(radians);
      float sin = (float)Math.sin(radians);
      float arm = size * 0.5F;
      float[] left = rotate(-arm, -arm * 0.5F, cos, sin, centreX, centreY);
      float[] tip = rotate(0.0F, arm * 0.5F, cos, sin, centreX, centreY);
      float[] right = rotate(arm, -arm * 0.5F, cos, sin, centreX, centreY);
      SkijaRenderer.line(left[0], left[1], tip[0], tip[1], thickness, colour);
      SkijaRenderer.line(tip[0], tip[1], right[0], right[1], thickness, colour);
   }

   public static void check(float centreX, float centreY, float size, float thickness, int colour) {
      float half = size * 0.5F;
      SkijaRenderer.line(centreX - half, centreY, centreX - half * 0.25F, centreY + half * 0.75F, thickness, colour);
      SkijaRenderer.line(centreX - half * 0.25F, centreY + half * 0.75F, centreX + half, centreY - half * 0.7F, thickness, colour);
   }

   private static float[] rotate(float x, float y, float cos, float sin, float atX, float atY) {
      return new float[]{atX + x * cos - y * sin, atY + x * sin + y * cos};
   }

   public static void scrollThumb(float x, float y, float w, float viewHeight, float contentHeight, float scroll, int colour) {
      if (!(contentHeight <= viewHeight + 0.5F)) {
         float fraction = viewHeight / contentHeight;
         float thumb = Math.max(viewHeight * 0.08F, viewHeight * fraction);
         float travel = viewHeight - thumb;
         float maxScroll = contentHeight - viewHeight;
         float at = maxScroll <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, scroll / maxScroll));
         round(x, y + travel * at, w, thumb, w * 0.5F, colour);
      }
   }

   public static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
      return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
   }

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
   private record WrapKey(String text, float size, int room, int maxLines) {
   }
}
