package com.notmeower.client.render.ui.menu;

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
public final class AshField {
   private static final int POOL = 40;
   private static final int MENU_COUNT = 24;
   private final int referenceCount;
   private static final int COLOUR = 11120048;
   private final float[] left = new float[40];
   private final float[] size = new float[40];
   private final float[] opacity = new float[40];
   private final float[] duration = new float[40];
   private final float[] drift = new float[40];
   private final float[] spin = new float[40];
   private final boolean[] soft = new boolean[40];
   private final float[] progress = new float[40];
   private final float[] quad = new float[8];

   public AshField() {
      this(24);
   }

   public AshField(int referenceCount) {
      this.referenceCount = Math.max(1, referenceCount);
      int seed = 9147;

      for (int i = 0; i < 40; i++) {
         int var5;
         this.left[i] = next(var5 = step(seed));
         int var6;
         this.size[i] = 1.2F + next(var6 = step(var5)) * 3.2F;
         int var7;
         this.opacity[i] = 0.12F + next(var7 = step(var6)) * 0.34F;
         int var8;
         this.duration[i] = 6.0F + next(var8 = step(var7)) * 7.0F;
         int var9;
         float delay = next(var9 = step(var8)) * 12.0F;
         int var10;
         this.drift[i] = -55.0F + next(var10 = step(var9)) * 110.0F;
         int var11;
         this.spin[i] = -260.0F + next(var11 = step(var10)) * 520.0F;
         this.soft[i] = next(seed = step(var11)) > 0.82F;
         this.progress[i] = delay / this.duration[i] % 1.0F;
      }
   }

   private static int step(int seed) {
      return (int)(seed * 16807L % 2147483647L);
   }

   private static float next(int seed) {
      return (seed - 1) / 2.1474836E9F;
   }

   private int count(MenuLayout layout) {
      float area = layout.width() * layout.height();
      float reference = 2073600.0F;
      float ratio = layout.unit() <= 0.0F ? 1.0F : area / (reference * layout.unit() * layout.unit());
      return Math.max(6, Math.min(40, Math.round(this.referenceCount * ratio)));
   }

   public void render(MenuLayout layout, float delta) {
      float unit = layout.unit();
      float width = layout.width();
      float height = layout.height();
      float top = -height * 0.06F - 20.0F * unit;
      float fall = height * 1.12F - top;
      int count = this.count(layout);

      for (int i = 0; i < count; i++) {
         float at = this.progress[i] + delta / this.duration[i];
         this.progress[i] = at - (float)Math.floor(at);
         at = this.progress[i];
         float centreX = this.left[i] * width + at * this.drift[i] * unit;
         float centreY = top + at * fall;
         float w = this.size[i] * unit;
         float h = w * 0.6F;
         double angle = Math.toRadians(at * this.spin[i]);
         float cos = (float)Math.cos(angle);
         float sin = (float)Math.sin(angle);
         if (this.soft[i]) {
            this.fragment(centreX, centreY, w * 1.35F, h * 1.35F, cos, sin, this.opacity[i] * 0.4F);
            this.fragment(centreX, centreY, w, h, cos, sin, this.opacity[i] * 0.75F);
         } else {
            this.fragment(centreX, centreY, w, h, cos, sin, this.opacity[i]);
         }
      }
   }

   private void fragment(float centreX, float centreY, float w, float h, float cos, float sin, float alpha) {
      if (!(alpha <= 0.004F)) {
         float halfW = w * 0.5F;
         float halfH = h * 0.5F;
         this.point(0, 0.14F * w - halfW, -halfH, centreX, centreY, cos, sin);
         this.point(1, halfW, 0.28F * h - halfH, centreX, centreY, cos, sin);
         this.point(2, 0.72F * w - halfW, halfH, centreX, centreY, cos, sin);
         this.point(3, -halfW, 0.7F * h - halfH, centreX, centreY, cos, sin);
         SkijaRenderer.polygon(this.quad, Math.round(alpha * 255.0F) << 24 | 11120048);
      }
   }

   private void point(int index, float x, float y, float centreX, float centreY, float cos, float sin) {
      this.quad[index * 2] = centreX + x * cos - y * sin;
      this.quad[index * 2 + 1] = centreY + x * sin + y * cos;
   }
}
