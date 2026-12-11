package com.notmeower.client.api.modules;

import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;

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
public final class HudCard {
   public static final float WIDTH = 160.0F;
   private static final float PAD = 4.0F;
   private static final float RADIUS = 3.0F;
   private static final float BOX_RADIUS = 2.0F;
   private static final float GAP = 3.0F;
   private static final float INSET = 6.0F;
   private static final float ICON = 24.0F;
   private static final float ICON_ART = 16.0F;
   private static final float TITLE_SIZE = 10.0F;
   private static final float LINE_SIZE = 7.5F;
   private static final float STAT_SIZE = 7.5F;
   private static final float GRAPH_H = 40.0F;
   private static final float CEILING = 1.22F;
   static final int MAX_POINTS = 96;
   private static final int EDGE = 486539263;
   private static final int BLOCK = 268435455;
   private static final int TILE = 939524096;
   private static final int TITLE = -920586;
   private static final int LINE_TEXT = -7498851;
   private static final int STAT = -4932925;
   private static final int FILL_TOP = -1597452844;
   private static final int FILL_BOTTOM = 147377620;
   private static final int LINE = -1644051;
   private static final int FLOOR = 352321535;
   private final HudElementModule owner;
   private final String icon;
   private final String pictureId;
   private final RgbSetting colour;
   private String title;
   private String line;
   private String detail;
   private String stat;
   private String aside;
   private HudCard.Series series;
   private final float[] curve = new float[194];
   private float[] exact = new float[0];

   public HudCard(HudElementModule owner, String icon) {
      this.owner = owner;
      this.icon = icon;
      this.pictureId = "hud-card " + owner.name();
      this.colour = owner.register(new RgbSetting("Card Colour", -233564388).describe("The card's colour. Lower the alpha to see more of the game through it."));
   }

   public HudCard begin(String title, String line, String detail) {
      this.title = title;
      this.line = line;
      this.detail = detail;
      this.stat = null;
      this.aside = null;
      this.series = null;
      return this;
   }

   public HudCard stat(String text, String aside, HudCard.Series history) {
      this.stat = text;
      this.aside = aside;
      this.series = history;
      return this;
   }

   public void end(float[] outSize) {
      float textLeft = 10.0F + (this.icon != null ? 31.0F : 0.0F);
      float width = 160.0F;
      width = Math.max(width, textLeft + SkijaRenderer.textWidth(this.title, 10.0F) + 4.0F + 6.0F);
      if (this.line != null) {
         width = Math.max(width, textLeft + SkijaRenderer.textWidth(this.line, 7.5F) + 4.0F + 6.0F);
      }

      if (this.detail != null) {
         width = Math.max(width, textLeft + SkijaRenderer.textWidth(this.detail, 7.5F) + 4.0F + 6.0F);
      }

      if (this.stat != null) {
         float label = SkijaRenderer.textWidth(this.stat, 7.5F) + (this.aside != null ? 10.0F + SkijaRenderer.textWidth(this.aside, 7.5F) : 0.0F);
         width = Math.max(width, 20.0F + label);
      }

      float words = 10.0F + (this.line != null ? 10.5F : 0.0F) + (this.detail != null ? 9.5F : 0.0F);
      float headerH = Math.max(this.icon != null ? 36.0F : 0.0F, words + 12.0F);
      float graphBox = this.stat != null ? 57.5F : 0.0F;
      float height = 4.0F + headerH + (this.stat != null ? 3.0F + graphBox : 0.0F) + 4.0F;
      outSize[0] = width;
      outSize[1] = height;
      SkijaRenderer.rect(0.0F, 0.0F, width, height, this.colour.argb(), 3.0F);
      SkijaRenderer.hollowRect(0.0F, 0.0F, width, height, 1.0F, 486539263, 3.0F);
      float inner = width - 8.0F;
      float y = 4.0F;
      SkijaRenderer.rect(4.0F, y, inner, headerH, 268435455, 2.0F);
      if (this.icon != null) {
         float iconX = 10.0F;
         float iconY = y + (headerH - 24.0F) * 0.5F;
         SkijaRenderer.rect(iconX, iconY, 24.0F, 24.0F, 939524096, 2.0F);
         float inset = 4.0F;
         SkijaRenderer.image(this.icon, iconX + inset, iconY + inset, 16.0F, 16.0F);
      }

      float textY = y + (headerH - words) * 0.5F;
      SkijaRenderer.text(this.title, textLeft, textY, 10.0F, -920586);
      textY += 13.0F;
      if (this.line != null) {
         SkijaRenderer.text(this.line, textLeft, textY, 7.5F, -7498851);
         textY += 9.5F;
      }

      if (this.detail != null) {
         SkijaRenderer.text(this.detail, textLeft, textY, 7.5F, -7498851);
      }

      y += headerH;
      if (this.stat != null) {
         y += 3.0F;
         SkijaRenderer.rect(4.0F, y, inner, graphBox, 268435455, 2.0F);
         SkijaRenderer.text(this.stat, 10.0F, y + 6.0F, 7.5F, -4932925);
         if (this.aside != null) {
            SkijaRenderer.text(this.aside, 4.0F + inner - 6.0F - SkijaRenderer.textWidth(this.aside, 7.5F), y + 6.0F, 7.5F, -7498851);
         }

         float graphTop = y + 6.0F + 7.5F + 4.0F;
         float graphLeft = 5.0F;
         float graphW = inner - 2.0F;
         float graphH = 39.0F;
         HudCard.Series history = this.series;
         long version = history == null ? -1L : history.version();
         Object key = Arrays.asList(history, version, width, graphTop);
         SkijaRenderer.retained(this.pictureId, key, width, height, () -> {
            this.graph(history, graphLeft, graphTop, graphW, graphH);
            return null;
         });
      }
   }

   private void graph(HudCard.Series history, float left, float top, float width, float height) {
      float floor = top + height;
      if (history != null && history.size() >= 2) {
         float ceiling = Math.max(1.0E-6F, history.max() * 1.22F);
         int points = curve(history, left, top, width, height, ceiling, this.curve);
         SkijaRenderer.areaFade(this.curve, points, floor, top, -1597452844, floor, 147377620);
         if (this.exact.length != points * 2) {
            this.exact = new float[points * 2];
         }

         System.arraycopy(this.curve, 0, this.exact, 0, points * 2);
         SkijaRenderer.polyline(this.exact, 1.0F, -1644051, false);
      } else {
         SkijaRenderer.rect(left + 6.0F - 1.0F, floor - 1.0F, width - 10.0F, 1.0F, 352321535);
      }
   }

   static int curve(HudCard.Series series, float left, float top, float width, float height, float ceiling, float[] out) {
      int n = series.size();
      if (n < 2) {
         return 0;
      } else {
         float[] tangent = new float[n];

         for (int i = 0; i < n; i++) {
            float before = i > 0 ? series.get(i) - series.get(i - 1) : series.get(1) - series.get(0);
            float after = i < n - 1 ? series.get(i + 1) - series.get(i) : before;
            tangent[i] = i == 0 ? after : (i == n - 1 ? before : (before * after <= 0.0F ? 0.0F : (before + after) * 0.5F));
         }

         for (int k = 0; k < n - 1; k++) {
            float d = series.get(k + 1) - series.get(k);
            if (d == 0.0F) {
               tangent[k] = 0.0F;
               tangent[k + 1] = 0.0F;
            } else {
               if (tangent[k] / d < 0.0F) {
                  tangent[k] = 0.0F;
               }

               if (tangent[k + 1] / d < 0.0F) {
                  tangent[k + 1] = 0.0F;
               }

               float a = tangent[k] / d;
               float b = tangent[k + 1] / d;
               float length = a * a + b * b;
               if (length > 9.0F) {
                  float tau = 3.0F / (float)Math.sqrt(length);
                  tangent[k] = tau * a * d;
                  tangent[k + 1] = tau * b * d;
               }
            }
         }

         int sub = Math.max(1, Math.min(8, 96 / (n - 1)));
         int points = 0;
         float floor = top + height;

         for (int kx = 0; kx < n - 1; kx++) {
            float y0 = series.get(kx);
            float y1 = series.get(kx + 1);

            for (int s = 0; s < sub; s++) {
               float t = (float)s / sub;
               float t2 = t * t;
               float t3 = t2 * t;
               float value = (2.0F * t3 - 3.0F * t2 + 1.0F) * y0
                  + (t3 - 2.0F * t2 + t) * tangent[kx]
                  + (-2.0F * t3 + 3.0F * t2) * y1
                  + (t3 - t2) * tangent[kx + 1];
               out[points * 2] = left + width * (kx + t) / (n - 1);
               out[points * 2 + 1] = floor - Math.max(0.0F, Math.min(1.0F, value / ceiling)) * height;
               points++;
            }
         }

         out[points * 2] = left + width;
         out[points * 2 + 1] = floor - Math.max(0.0F, Math.min(1.0F, series.get(n - 1) / ceiling)) * height;
         return points + 1;
      }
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
   public static final class Series {
      private final float[] values;
      private int head;
      private int size;
      private long version;

      public Series(int capacity) {
         this.values = new float[Math.max(2, Math.min(capacity, 97))];
      }

      public void push(float value) {
         this.values[this.head] = Float.isFinite(value) ? Math.max(0.0F, value) : 0.0F;
         this.head = (this.head + 1) % this.values.length;
         this.size = Math.min(this.values.length, this.size + 1);
         this.version++;
      }

      public void clear() {
         this.size = 0;
         this.head = 0;
         this.version++;
      }

      public int size() {
         return this.size;
      }

      public float get(int i) {
         return this.values[Math.floorMod(this.head - this.size + i, this.values.length)];
      }

      public float max() {
         float max = 0.0F;

         for (int i = 0; i < this.size; i++) {
            max = Math.max(max, this.get(i));
         }

         return max;
      }

      public long version() {
         return this.version;
      }
   }
}
