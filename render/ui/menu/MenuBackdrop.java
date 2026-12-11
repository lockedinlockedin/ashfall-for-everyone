package com.notmeower.client.render.ui.menu;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.render.bindings.Image;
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
public final class MenuBackdrop {
   private static final int[] GROUND = new int[]{-15592168, -14999772, -16447992};
   private static final float[] GROUND_STOPS = new float[]{0.0F, 0.42F, 1.0F};
   private static final float DIRECTION_X = 0.5F;
   private static final float DIRECTION_Y = 0.8660254F;
   private static final int[] VIGNETTE = new int[]{0, 33554432, 268435456, 838860800, 2046820352};
   private static final float[] VIGNETTE_STOPS = new float[]{0.0F, 0.35F, 0.6F, 0.8F, 1.0F};
   private static final int TILE = 128;
   private static Image grainTile;
   private static boolean grainFailed;

   private MenuBackdrop() {
   }

   public static void ground(MenuLayout layout) {
      float width = layout.width();
      float height = layout.height();
      float lineLength = Math.abs(width * 0.5F) + Math.abs(height * 0.8660254F);
      float halfX = 0.5F * lineLength * 0.5F;
      float halfY = 0.8660254F * lineLength * 0.5F;
      SkijaRenderer.linearGradient(
         0.0F, 0.0F, width, height, width * 0.5F - halfX, height * 0.5F - halfY, width * 0.5F + halfX, height * 0.5F + halfY, GROUND, GROUND_STOPS
      );
   }

   public static void veil(MenuLayout layout) {
      Image grain = grainTile();
      if (grain != null) {
         SkijaRenderer.tiledImage(grain, 0.0F, 0.0F, layout.width(), layout.height(), layout.unit(), 1.0F);
      }

      vignette(layout);
   }

   private static void vignette(MenuLayout layout) {
      float width = layout.width();
      float height = layout.height();
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         float half = width * 0.5F;
         SkijaRenderer.save();

         try {
            SkijaRenderer.translate(half, height * 0.5F);
            SkijaRenderer.scale(1.0F, height / width);
            SkijaRenderer.radialGradient(-half, -half, width, width, 0.0F, 0.0F, half * 1.4142137F, VIGNETTE, VIGNETTE_STOPS);
         } finally {
            SkijaRenderer.restore();
         }
      }
   }

   private static Image grainTile() {
      if (grainTile == null && !grainFailed) {
         byte[] pixels = new byte[65536];
         int seed = 9147;

         for (int y = 0; y < 128; y++) {
            boolean scanline = (y & 3) == 3;

            for (int x = 0; x < 128; x++) {
               seed = (int)(seed * 16807L % 2147483647L);
               writeWhite(pixels, x, y, (seed >>> 7 & 3) + (scanline ? 2 : 0));
            }
         }

         try {
            grainTile = Image.fromPixels(128, 128, pixels);
         } catch (RuntimeException var5) {
            grainFailed = true;
            Logger.error("menu grain tile could not be built: " + var5);
         }

         return grainTile;
      } else {
         return grainTile;
      }
   }

   private static void writeWhite(byte[] pixels, int x, int y, int alpha) {
      int at = (y * 128 + x) * 4;
      pixels[at] = -1;
      pixels[at + 1] = -1;
      pixels[at + 2] = -1;
      pixels[at + 3] = (byte)alpha;
   }
}
