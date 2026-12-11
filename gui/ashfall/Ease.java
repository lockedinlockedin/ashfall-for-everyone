package com.notmeower.client.gui.ashfall;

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
public final class Ease {
   public static final Ease STANDARD = new Ease(0.18F, 0.88F, 0.2F, 1.0F);
   public static final Ease SOFT = new Ease(0.2F, 0.82F, 0.2F, 1.0F);
   public static final Ease WIPE = new Ease(0.42F, 0.05F, 0.58F, 0.95F);
   public static final Ease THUMB = new Ease(0.18F, 0.9F, 0.22F, 1.0F);
   public static final Ease LINEAR = new Ease(0.0F, 0.0F, 1.0F, 1.0F);
   private final float x1;
   private final float y1;
   private final float x2;
   private final float y2;

   private Ease(float x1, float y1, float x2, float y2) {
      this.x1 = x1;
      this.y1 = y1;
      this.x2 = x2;
      this.y2 = y2;
   }

   public float at(float progress) {
      if (progress <= 0.0F) {
         return 0.0F;
      } else {
         return progress >= 1.0F ? 1.0F : bezier(this.solve(progress), this.y1, this.y2);
      }
   }

   private float solve(float x) {
      float t = x;

      for (int i = 0; i < 8; i++) {
         float error = bezier(t, this.x1, this.x2) - x;
         if (error > -1.0E-5F && error < 1.0E-5F) {
            return t;
         }

         float slope = slope(t, this.x1, this.x2);
         if (slope < 1.0E-6F && slope > -1.0E-6F) {
            break;
         }

         t -= error / slope;
      }

      float low = 0.0F;
      float high = 1.0F;
      t = x;

      for (int i = 0; i < 20; i++) {
         float value = bezier(t, this.x1, this.x2);
         if (value < x) {
            low = t;
         } else {
            high = t;
         }

         t = (low + high) * 0.5F;
      }

      return t;
   }

   private static float bezier(float t, float a, float b) {
      float inverse = 1.0F - t;
      return 3.0F * inverse * inverse * t * a + 3.0F * inverse * t * t * b + t * t * t;
   }

   private static float slope(float t, float a, float b) {
      float inverse = 1.0F - t;
      return 3.0F * inverse * inverse * a + 6.0F * inverse * t * (b - a) + 3.0F * t * t * (1.0F - b);
   }
}
