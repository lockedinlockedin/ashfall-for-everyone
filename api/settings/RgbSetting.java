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
public class RgbSetting extends Setting<Integer> {
   public RgbSetting(String name, int argb) {
      super(name, argb);
   }

   public int argb() {
      return this.getValue();
   }

   public int rgb() {
      return this.getValue() & 16777215;
   }

   public int alpha() {
      return this.getValue() >>> 24 & 0xFF;
   }

   public void set(int argb) {
      this.setValue(argb);
   }

   public void setRgb(int rgb) {
      this.setValue(this.alpha() << 24 | rgb & 16777215);
   }

   public void setAlpha(int alpha) {
      this.setValue(Math.max(0, Math.min(255, alpha)) << 24 | this.rgb());
   }

   public void setHue(float hue) {
      this.setValue(this.alpha() << 24 | hsvToRgb(hue, 1.0F, 1.0F));
   }

   public float hue() {
      return hueOf(this.getValue());
   }

   public static float hueOf(int value) {
      float red = (value >> 16 & 0xFF) / 255.0F;
      float green = (value >> 8 & 0xFF) / 255.0F;
      float blue = (value & 0xFF) / 255.0F;
      float max = Math.max(red, Math.max(green, blue));
      float min = Math.min(red, Math.min(green, blue));
      float delta = max - min;
      if (delta <= 0.0F) {
         return 0.0F;
      } else {
         float hue;
         if (max == red) {
            hue = (green - blue) / delta;
         } else if (max == green) {
            hue = 2.0F + (blue - red) / delta;
         } else {
            hue = 4.0F + (red - green) / delta;
         }

         hue /= 6.0F;
         return hue < 0.0F ? hue + 1.0F : hue;
      }
   }

   public static float satOf(int value) {
      float max = maxChannel(value);
      return max <= 0.0F ? 0.0F : (max - minChannel(value)) / max;
   }

   public static float valOf(int value) {
      return maxChannel(value);
   }

   private static float maxChannel(int value) {
      return Math.max(value >> 16 & 0xFF, Math.max(value >> 8 & 0xFF, value & 0xFF)) / 255.0F;
   }

   private static float minChannel(int value) {
      return Math.min(value >> 16 & 0xFF, Math.min(value >> 8 & 0xFF, value & 0xFF)) / 255.0F;
   }

   public static int hsvToRgb(float hue, float saturation, float value) {
      float h = (hue - (float)Math.floor(hue)) * 6.0F;
      int sector = (int)h;
      float f = h - sector;
      int v = Math.round(value * 255.0F);
      int p = Math.round(value * (1.0F - saturation) * 255.0F);
      int q = Math.round(value * (1.0F - saturation * f) * 255.0F);
      int t = Math.round(value * (1.0F - saturation * (1.0F - f)) * 255.0F);

      return switch (sector) {
         case 0 -> v << 16 | t << 8 | p;
         case 1 -> q << 16 | v << 8 | p;
         case 2 -> p << 16 | v << 8 | t;
         case 3 -> p << 16 | q << 8 | v;
         case 4 -> t << 16 | p << 8 | v;
         default -> v << 16 | p << 8 | q;
      };
   }
}
