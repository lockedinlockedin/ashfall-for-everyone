package com.notmeower.client.render.threed;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import net.minecraft.world.phys.Vec3;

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
public final class FrameRings {
   private static final int FIELDS = 8;
   private static double[] pendingTopRows = new double[512];
   private static int pendingTop;
   private static int pendingTested;
   private static double[] pendingTestedRows = new double[512];
   private static double[] shownTop = new double[0];
   private static double[] shownTested = new double[0];
   private static boolean drawable;
   private static RetainedPass$Batch top;
   private static RetainedPass$Batch tested;

   private FrameRings() {
   }

   public static boolean submit(Vec3 centre, float radius, int argb, float width, float fillAlpha, boolean square, boolean onTop) {
      if (!drawable) {
         return false;
      } else {
         if (onTop) {
            pendingTopRows = row(pendingTopRows, pendingTop++, centre, radius, argb, width, fillAlpha, square);
         } else {
            pendingTestedRows = row(pendingTestedRows, pendingTested++, centre, radius, argb, width, fillAlpha, square);
         }

         return true;
      }
   }

   private static double[] row(double[] rows, int index, Vec3 centre, float radius, int argb, float width, float fillAlpha, boolean square) {
      if ((index + 1) * 8 > rows.length) {
         rows = Arrays.copyOf(rows, rows.length * 2);
      }

      int at = index * 8;
      rows[at] = centre.x;
      rows[at + 1] = centre.y;
      rows[at + 2] = centre.z;
      rows[at + 3] = radius;
      rows[at + 4] = argb;
      rows[at + 5] = fillAlpha > 0.0F ? WorldRender.fade(argb, fillAlpha) : 0.0;
      rows[at + 6] = width;
      rows[at + 7] = square ? 1.0 : 0.0;
      return rows;
   }

   static void flush() {
      if (top == null) {
         top = RetainedPass.batch("frame rings", true);
         tested = RetainedPass.batch("frame rings (depth)", false);
      }

      drawable = RetainedPass.ready();
      shownTop = refill(top, pendingTopRows, pendingTop, shownTop);
      shownTested = refill(tested, pendingTestedRows, pendingTested, shownTested);
      pendingTop = 0;
      pendingTested = 0;
   }

   private static double[] refill(RetainedPass$Batch batch, double[] rows, int count, double[] shown) {
      int used = count * 8;
      if (count == 0) {
         if (shown.length > 0) {
            batch.release();
         }

         batch.show(false);
         return new double[0];
      } else {
         if (!Arrays.equals(rows, 0, used, shown, 0, shown.length)) {
            RetainedPass$Builder builder = batch.begin(rows[0], rows[1], rows[2]);

            for (int i = 0; i < used; i += 8) {
               int argb = (int)rows[i + 4];
               builder.disc(
                  new Vec3(rows[i], rows[i + 1], rows[i + 2]),
                  (float)rows[i + 3],
                  argb,
                  (int)rows[i + 5],
                  (float)rows[i + 6],
                  rows[i + 7] != 0.0,
                  0.0F,
                  0.0F,
                  0.0F,
                  0.0F,
                  argb
               );
            }

            builder.commit();
            shown = Arrays.copyOf(rows, used);
         }

         batch.show(true);
         return shown;
      }
   }
}
