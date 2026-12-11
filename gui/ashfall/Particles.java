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
public final class Particles {
   private static final int POOL = 32;
   private static final int REFERENCE_COUNT = 18;
   private final float[] left = new float[32];
   private final float[] size = new float[32];
   private final float[] opacity = new float[32];
   private final float[] duration = new float[32];
   private final float[] drift = new float[32];
   private final float[] spin = new float[32];
   private final float[] phase = new float[32];
   private final float[] depth = new float[32];
   private final boolean[] soft = new boolean[32];
   private final float[] progress = new float[32];
   private final float[] quad = new float[8];
   private float clock;

   public Particles() {
      int seed = 20260903;

      for (int i = 0; i < 32; i++) {
         int var4;
         this.left[i] = next(var4 = step(seed));
         int var5;
         this.size[i] = 1.2F + next(var5 = step(var4)) * 3.0F;
         int var6;
         this.opacity[i] = 0.1F + next(var6 = step(var5)) * 0.26F;
         int var7;
         this.duration[i] = 9.0F + next(var7 = step(var6)) * 9.0F;
         int var8;
         float delay = next(var8 = step(var7)) * 14.0F;
         int var9;
         this.drift[i] = -46.0F + next(var9 = step(var8)) * 92.0F;
         int var10;
         this.spin[i] = -230.0F + next(var10 = step(var9)) * 460.0F;
         int var11;
         this.phase[i] = next(var11 = step(var10)) * (float) (Math.PI * 2);
         int var12;
         this.depth[i] = 0.55F + next(var12 = step(var11)) * 0.45F;
         this.soft[i] = next(seed = step(var12)) > 0.78F;
         this.progress[i] = delay / this.duration[i] % 1.0F;
      }
   }

   private static int step(int seed) {
      return (int)(seed * 16807L % 2147483647L);
   }

   private static float next(int seed) {
      return (seed - 1) / 2.1474836E9F;
   }

   public void advance(float deltaSeconds, AshTheme$ParticleStyle style, boolean still) {
      this.clock += deltaSeconds;
      if (!still) {
         float rate = fallRate(style);

         for (int i = 0; i < 32; i++) {
            float at = this.progress[i] + deltaSeconds * rate / this.duration[i];
            this.progress[i] = at - (float)Math.floor(at);
         }
      }
   }

   private int count(float width, float height, float unit) {
      if (unit <= 0.0F) {
         return 18;
      } else {
         float ratio = width * height / (2073600.0F * unit * unit);
         return Math.max(6, Math.min(32, Math.round(18.0F * ratio)));
      }
   }

   public void render(AshTheme$ParticleStyle style, float x, float y, float width, float height, float unit, float fade) {
      if (!(fade <= 0.01F)) {
         float top = y - height * 0.06F - 20.0F * unit;
         float fall = height * 1.12F - (top - y);
         int count = this.count(width, height, unit);

         for (int i = 0; i < count; i++) {
            float at = this.progress[i];
            float centreX = x + this.left[i] * width + at * this.drift[i] * unit + (float)Math.sin(this.clock * 0.4F + this.phase[i]) * sway(style) * unit;
            float centreY = top + at * fall;
            float scale = this.size[i] * this.depth[i] * unit;
            float alpha = this.opacity[i] * fade * this.brightness(style, i);
            this.draw(style, i, centreX, centreY, scale, alpha, at);
         }
      }
   }

   private static float fallRate(AshTheme$ParticleStyle style) {
      return switch (style) {
         case FLAKE -> 0.72F;
         case MOTE -> 0.55F;
         case STREAK -> 0.8F;
         case SPORE -> 0.78F;
         default -> 1.0F;
      };
   }

   private static float sway(AshTheme$ParticleStyle style) {
      return switch (style) {
         case FLAKE -> 14.0F;
         case MOTE -> 8.0F;
         case STREAK -> 9.0F;
         case SPORE -> 11.0F;
         case PIXEL -> 1.5F;
         default -> 4.0F;
      };
   }

   private float brightness(AshTheme$ParticleStyle style, int i) {
      return switch (style) {
         case MOTE -> 0.55F;
         default -> 1.0F;
         case SPARK -> 0.75F + 0.55F * (0.5F + 0.5F * (float)Math.sin(this.clock * 2.6F + this.phase[i]));
         case CINDER -> 0.8F + 0.3F * (0.5F + 0.5F * (float)Math.sin(this.clock * 1.7F + this.phase[i]));
         case BLOOD -> 0.78F + 0.45F * (0.5F + 0.5F * (float)Math.sin(this.clock * 3.1F + this.phase[i]));
      };
   }

   private void draw(AshTheme$ParticleStyle style, int i, float cx, float cy, float scale, float alpha, float at) {
      if (!(alpha <= 0.004F)) {
         switch (style) {
            case FLAKE:
               this.flake(i, cx, cy, scale, alpha);
               break;
            case MOTE:
               this.mote(cx, cy, scale * 0.85F, alpha, 9015460, 7370897, 2.2F);
               break;
            case STREAK:
               this.streak(cx, cy, scale, alpha);
               break;
            case SPORE:
               this.mote(cx, cy, scale, alpha, 9095582, 5944439, i % 5 == 0 ? 2.6F : 0.0F);
               break;
            case PIXEL:
               this.pixel(i, cx, cy, scale, alpha);
               break;
            case SPARK:
               this.spark(cx, cy, scale, alpha, 16769185, 15564082, 16016933, 2.6F);
               break;
            case CINDER:
               this.spark(cx, cy, scale * 0.85F, alpha, 16765117, 14243942, 13451603, 3.4F);
               break;
            case BLOOD:
               this.spark(cx, cy, scale, alpha, 16763302, 14964026, 11807002, 3.0F);
               break;
            case FRAGMENT:
               this.fragment(i, cx, cy, scale, alpha, at, 12830150);
               break;
            case SHARD:
               this.shard(i, cx, cy, scale, alpha, at);
         }
      }
   }

   private void pixel(int i, float cx, float cy, float scale, float alpha) {
      float side = Math.max(1.0F, scale * 0.85F);
      if (this.soft[i]) {
         SkijaRenderer.rect(cx - side, cy - side, side * 2.0F, side * 2.0F, argb(alpha * 0.22F, 3051430));
      }

      SkijaRenderer.rect(cx - side * 0.5F, cy - side * 0.5F, side, side, argb(alpha, 7332082));
   }

   private void fragment(int i, float cx, float cy, float scale, float alpha, float at, int rgb) {
      float h = scale * 0.6F;
      double angle = Math.toRadians(at * this.spin[i]);
      float cos = (float)Math.cos(angle);
      float sin = (float)Math.sin(angle);
      float halfW = scale * 0.5F;
      float halfH = h * 0.5F;
      this.point(0, 0.14F * scale - halfW, -halfH, cx, cy, cos, sin);
      this.point(1, halfW, 0.28F * h - halfH, cx, cy, cos, sin);
      this.point(2, 0.72F * scale - halfW, halfH, cx, cy, cos, sin);
      this.point(3, -halfW, 0.7F * h - halfH, cx, cy, cos, sin);
      SkijaRenderer.polygon(this.quad, argb(alpha, rgb));
      if (this.soft[i]) {
         SkijaRenderer.polygon(this.quad, argb(alpha * 0.35F, rgb));
      }
   }

   private void flake(int i, float cx, float cy, float scale, float alpha) {
      float arm = scale * 1.15F;
      float thickness = Math.max(0.6F, scale * 0.16F);
      int colour = argb(alpha, 14676991);
      double base = Math.toRadians(this.progress[i] * this.spin[i] * 0.35F);

      for (int spoke = 0; spoke < 3; spoke++) {
         double angle = base + spoke * Math.PI / 3.0;
         float dx = (float)Math.cos(angle) * arm;
         float dy = (float)Math.sin(angle) * arm;
         SkijaRenderer.line(cx - dx, cy - dy, cx + dx, cy + dy, thickness, colour);
      }

      if (this.soft[i]) {
         SkijaRenderer.circle(cx, cy, arm * 0.9F, argb(alpha * 0.3F, 11394289));
      }
   }

   private void spark(float cx, float cy, float scale, float alpha, int hot, int body, int glow, float glowScale) {
      float w = Math.max(0.8F, scale * 0.42F);
      float h = Math.max(1.4F, scale * 1.5F);
      if (glowScale > 0.0F) {
         SkijaRenderer.circle(cx, cy, h * glowScale * 0.35F, argb(alpha * 0.28F, glow));
      }

      SkijaRenderer.rect(cx - w * 0.5F, cy - h * 0.5F, w, h, argb(alpha, body), w * 0.5F);
      SkijaRenderer.rect(cx - w * 0.5F, cy - h * 0.5F, w, h * 0.4F, argb(alpha * 0.9F, hot), w * 0.5F);
   }

   private void shard(int i, float cx, float cy, float scale, float alpha, float at) {
      double angle = Math.toRadians(at * this.spin[i] * 0.7F);
      float cos = (float)Math.cos(angle);
      float sin = (float)Math.sin(angle);
      float half = scale * 0.62F;
      this.point(0, 0.0F, -half, cx, cy, cos, sin);
      this.point(1, half * 0.75F, 0.0F, cx, cy, cos, sin);
      this.point(2, 0.0F, half, cx, cy, cos, sin);
      this.point(3, -half * 0.75F, 0.0F, cx, cy, cos, sin);
      SkijaRenderer.circle(cx, cy, half * 1.9F, argb(alpha * 0.22F, 10913239));
      SkijaRenderer.polygon(this.quad, argb(alpha, 11967455));
   }

   private void mote(float cx, float cy, float scale, float alpha, int rgb, int glow, float glowScale) {
      float radius = Math.max(0.5F, scale * 0.42F);
      if (glowScale > 0.0F) {
         SkijaRenderer.circle(cx, cy, radius * glowScale, argb(alpha * 0.26F, glow));
      }

      SkijaRenderer.circle(cx, cy, radius, argb(alpha, rgb));
   }

   private void streak(float cx, float cy, float scale, float alpha) {
      float w = Math.max(1.6F, scale * 1.7F);
      float h = Math.max(0.7F, scale * 0.42F);
      SkijaRenderer.circle(cx, cy, w * 0.55F, argb(alpha * 0.24F, 6539971));
      SkijaRenderer.rect(cx - w * 0.5F, cy - h * 0.5F, w, h, argb(alpha, 8640208), h * 0.5F);
   }

   private void point(int index, float x, float y, float cx, float cy, float cos, float sin) {
      this.quad[index * 2] = cx + x * cos - y * sin;
      this.quad[index * 2 + 1] = cy + x * sin + y * cos;
   }

   private static int argb(float alpha, int rgb) {
      int value = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
      return value << 24 | rgb & 16777215;
   }
}
