package com.notmeower.client.render.canvas;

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
final class EarClip {
   private EarClip() {
   }

   static int[] triangulate(float[] xy, int count) {
      if (count < 3) {
         return null;
      } else {
         double area = 0.0;

         for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            area += (double)xy[i * 2] * xy[j * 2 + 1] - (double)xy[j * 2] * xy[i * 2 + 1];
         }

         if (Math.abs(area) < 1.0E-9) {
            return null;
         } else {
            boolean clockwise = area < 0.0;
            int[] remaining = new int[count];
            int i = 0;

            while (i < count) {
               remaining[i] = i++;
            }

            i = count;
            int[] out = new int[(count - 2) * 3];
            int written = 0;
            int guard = 0;
            int at = 0;

            while (i > 3) {
               if (guard++ > count * count) {
                  return null;
               }

               int i0 = remaining[(at + i - 1) % i];
               int i1 = remaining[at % i];
               int i2 = remaining[(at + 1) % i];
               if (isEar(xy, remaining, i, i0, i1, i2, clockwise)) {
                  out[written++] = i0;
                  out[written++] = i1;
                  out[written++] = i2;
                  int index = at % i;
                  System.arraycopy(remaining, index + 1, remaining, index, i - index - 1);
                  i--;
                  guard = 0;
               } else {
                  at++;
               }
            }

            out[written++] = remaining[0];
            out[written++] = remaining[1];
            out[written] = remaining[2];
            return out;
         }
      }
   }

   private static boolean isEar(float[] xy, int[] remaining, int left, int i0, int i1, int i2, boolean clockwise) {
      float ax = xy[i0 * 2];
      float ay = xy[i0 * 2 + 1];
      float bx = xy[i1 * 2];
      float by = xy[i1 * 2 + 1];
      float cx = xy[i2 * 2];
      float cy = xy[i2 * 2 + 1];
      double cross = (double)(bx - ax) * (cy - ay) - (double)(by - ay) * (cx - ax);
      if (clockwise ? !(cross > 1.0E-9) : !(cross < -1.0E-9)) {
         for (int k = 0; k < left; k++) {
            int i = remaining[k];
            if (i != i0 && i != i1 && i != i2 && inside(xy[i * 2], xy[i * 2 + 1], ax, ay, bx, by, cx, cy)) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static boolean inside(float px, float py, float ax, float ay, float bx, float by, float cx, float cy) {
      double d1 = (double)(px - bx) * (ay - by) - (double)(ax - bx) * (py - by);
      double d2 = (double)(px - cx) * (by - cy) - (double)(bx - cx) * (py - cy);
      double d3 = (double)(px - ax) * (cy - ay) - (double)(cx - ax) * (py - ay);
      boolean negative = d1 < 0.0 || d2 < 0.0 || d3 < 0.0;
      boolean positive = d1 > 0.0 || d2 > 0.0 || d3 > 0.0;
      return !negative || !positive;
   }
}
