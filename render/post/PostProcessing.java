package com.notmeower.client.render.post;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.PostProcessingEvent$Type;
import com.notmeower.client.impl.utils.ScreenDim;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.OverlayPass;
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
public final class PostProcessing {
   private static boolean enabled = true;
   private static int iterations = 2;
   private static float offset = 3.0F;
   private static PostProcessingEvent$Type collecting;
   private static final float MAX_SIGMA = 24.0F;

   private PostProcessing() {
   }

   public static void configure(boolean on, int blurIterations, float blurOffset) {
      enabled = on;
      iterations = Math.max(1, Math.min(8, blurIterations));
      offset = Math.max(1.0F, blurOffset);
   }

   public static boolean enabled() {
      return enabled;
   }

   public static void maskRect(float x, float y, float width, float height, float radius) {
      maskRect(x, y, width, height, radius, 1.0F);
   }

   public static void maskRect(float x, float y, float width, float height, float radius, float strength) {
      maskRectScaled(x, y, width, height, radius, Math.max(0.0F, Math.min(1.0F, strength)));
   }

   public static void maskRectLive(float x, float y, float width, float height, float radius, float strength) {
      if (enabled && !ScreenDim.blurred()) {
         if (OverlayPass.submitting()) {
            float scaled = sigma(iterations, offset) * Math.max(0.0F, Math.min(1.0F, strength));
            if (!(scaled < 0.5F)) {
               SkijaRenderer.blurBehind(x, y, width, height, radius, scaled);
            }
         }
      }
   }

   public static void maskRectScaled(float x, float y, float width, float height, float radius, float factor) {
      maskRectFeathered(x, y, width, height, radius, factor, 0.0F);
   }

   public static void maskRectFeathered(float x, float y, float width, float height, float radius, float factor, float feather) {
      if (collecting == PostProcessingEvent$Type.BLUR) {
         float scaled = sigma(iterations, offset) * Math.max(0.0F, factor);
         if (!(scaled < 0.5F)) {
            SkijaRenderer.blurBehind(x, y, width, height, radius, scaled, feather);
         }
      }
   }

   public static void maskRect(float x, float y, float width, float height, float radius, int levels, float taps, float strength) {
      maskRectScaled(x, y, width, height, radius, levels, taps, Math.max(0.0F, Math.min(1.0F, strength)));
   }

   public static void maskRectScaled(float x, float y, float width, float height, float radius, int levels, float taps, float factor) {
      if (collecting == PostProcessingEvent$Type.BLUR) {
         float scaled = sigma(Math.max(1, Math.min(8, levels)), Math.max(1.0F, taps)) * Math.max(0.0F, factor);
         if (!(scaled < 0.5F)) {
            SkijaRenderer.blurBehind(x, y, width, height, radius, scaled);
         }
      }
   }

   private static float sigma(int levels, float taps) {
      return Math.max(1.0F, Math.min(24.0F, levels * taps * 0.8F));
   }

   public static void run(float guiScaledWidth) {
      if (enabled) {
         if (!ScreenDim.blurred()) {
            collect(PostProcessingEvent$Type.BLUR);
         }
      }
   }

   private static void collect(PostProcessingEvent$Type type) {
      collecting = type;

      try {
         AshFallClient.eventBus.post(new PostProcessingEvent(type));
      } finally {
         collecting = null;
      }
   }
}
