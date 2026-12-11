package com.notmeower.client.autoroute.warp;

import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.autoroute.warp.Etherwarps.Trace;
import com.notmeower.client.autoroute.warp.EyeCalibration.Sample;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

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
public final class EyeCalibration {
   private static final double MIN = 0.8;
   private static final double MAX = 1.9;
   private static final double STEP = 0.001;
   private static final int ABOVE_HIT = 0;
   private static final int LAST_AIR = 1;
   private static final String[] RULE_NAMES = new String[]{"above-hit", "last-air"};
   private static final int MIN_AGREED_TO_WARN = 8;
   private static final double[] low = new double[]{0.8, 0.8};
   private static final double[] high = new double[]{1.9, 1.9};
   private static final boolean[] alive = new boolean[]{false, false};
   private static final int[] agreed = new int[]{0, 0};
   private static int samples;
   private static boolean warned;
   private static final ArrayDeque<Sample> waiting = new ArrayDeque();
   private static final int MAX_WAITING = 64;

   private EyeCalibration() {
   }

   public static int samples() {
      return samples;
   }

   public static void reset() {
      waiting.clear();
      low[0] = 0.8;
      low[1] = 0.8;
      high[0] = 1.9;
      high[1] = 1.9;
      alive[0] = false;
      alive[1] = false;
      agreed[0] = 0;
      agreed[1] = 0;
      samples = 0;
      warned = false;
   }

   public static void record(Vec3 feet, Aim aim, BlockPos landed) {
      Minecraft minecraft = Minecraft.getInstance();
      if (feet != null && aim != null && landed != null && minecraft.level != null) {
         if (waiting.size() >= 64) {
            waiting.pollFirst();
         }

         waiting.addLast(new Sample(feet, aim, landed));
      }
   }

   public static void tick() {
      Sample next = (Sample)waiting.pollFirst();
      if (next != null) {
         fit(next.feet(), next.aim(), next.landed());
      }
   }

   private static void fit(Vec3 feet, Aim aim, BlockPos landed) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         waiting.clear();
      } else {
         samples++;
         if (Dev.on()) {
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "EYE-SAMPLE #%d feet=%.5f,%.5f,%.5f yaw=%.5f pitch=%.5f landed=%d,%d,%d",
                  samples,
                  feet.x,
                  feet.y,
                  feet.z,
                  aim.yaw(),
                  aim.pitch(),
                  landed.getX(),
                  landed.getY(),
                  landed.getZ()
               )
            );
         }

         StringBuilder report = new StringBuilder("EYE #" + samples + ":");
         List<List<double[]>> byRule = consistentRuns(minecraft.level, feet, aim, landed);

         for (int rule = 0; rule < RULE_NAMES.length; rule++) {
            List<double[]> runs = (List<double[]>)byRule.get(rule);
            if (runs.isEmpty()) {
               report.append(" ").append(RULE_NAMES[rule]).append(" no height explains it");
            } else {
               double[] window = preferred(runs, low[rule], high[rule], alive[rule]);
               report.append(String.format(Locale.ROOT, " %s %.3f-%.3f", RULE_NAMES[rule], window[0], window[1]));
               if (runs.size() > 1) {
                  report.append(" (of ").append(runs.size()).append(" windows)");
               }

               if (rule == 0 && window[0] <= 1.62 && 1.62 <= window[1] && (!(window[0] <= 1.27) || !(1.27 <= window[1]))) {
                  RouteWatch.note(
                     "SNEAK MISSED — this teleport was cast from the standing eye height, so the crouch had not taken effect when the use arrived. The landing is further along the ray than the route expects."
                  );
               }

               if (!alive[rule]) {
                  agreed[rule]++;
                  alive[rule] = true;
                  low[rule] = window[0];
                  high[rule] = window[1];
               } else {
                  double newLow = Math.max(low[rule], window[0]);
                  double newHigh = Math.min(high[rule], window[1]);
                  if (newLow > newHigh) {
                     report.append(" CONTRADICTS running ")
                        .append(String.format(Locale.ROOT, "%.3f-%.3f", low[rule], high[rule]))
                        .append(" (kept, this sample ignored)");
                  } else {
                     agreed[rule]++;
                     low[rule] = newLow;
                     high[rule] = newHigh;
                  }
               }
            }
         }

         Logger.info("autoroute eye: " + report + " | " + summary());
         warnIfCastingFromTheWrongEye();
      }
   }

   static boolean ruledOut(boolean alive, int agreedCount, double lo, double hi, double castingFrom) {
      return alive && agreedCount >= 8 && (!(lo <= castingFrom) || !(castingFrom <= hi));
   }

   private static void warnIfCastingFromTheWrongEye() {
      double lo = low[0];
      double hi = high[0];
      if (!warned && ruledOut(alive[0], agreed[0], lo, hi, 1.27)) {
         warned = true;
         String finding = String.format(Locale.ROOT, "aiming from %.3f, but the last %d landings only fit %.3f-%.3f", 1.27, agreed[0], lo, hi);
         RouteWatch.note("EYE HEIGHT — " + finding + " (above-hit rule)");
      }
   }

   public static String summary() {
      if (samples == 0) {
         return "eye height: no landings measured yet, fire some warps.";
      } else {
         StringBuilder out = new StringBuilder("eye height after " + samples + " landing(s): ");

         for (int rule = 0; rule < RULE_NAMES.length; rule++) {
            if (rule > 0) {
               out.append(" | ");
            }

            out.append(RULE_NAMES[rule]).append(" ");
            if (!alive[rule]) {
               out.append("no sample fits");
            } else {
               out.append(String.format(Locale.ROOT, "%.3f-%.3f (mid %.3f, %d fitted)", low[rule], high[rule], (low[rule] + high[rule]) / 2.0, agreed[rule]));
            }
         }

         return out.toString();
      }
   }

   static double[] consistentRange(BlockGetter level, Vec3 feet, Aim aim, BlockPos landed, int rule) {
      List<double[]> runs = consistentRuns(level, feet, aim, landed, rule);
      return runs.isEmpty() ? null : preferred(runs, 0.0, 0.0, false);
   }

   static double[] preferred(List<double[]> runs, double low, double high, boolean alive) {
      if (alive) {
         for (double[] run : runs) {
            if (run[0] <= high && low <= run[1]) {
               return run;
            }
         }
      }

      double[] widest = (double[])runs.get(0);

      for (double[] runx : runs) {
         if (runx[1] - runx[0] > widest[1] - widest[0]) {
            widest = runx;
         }
      }

      return widest;
   }

   static List<double[]> consistentRuns(BlockGetter level, Vec3 feet, Aim aim, BlockPos landed, int rule) {
      return (List<double[]>)consistentRuns(level, feet, aim, landed).get(rule);
   }

   static List<List<double[]>> consistentRuns(BlockGetter level, Vec3 feet, Aim aim, BlockPos landed) {
      List<List<double[]>> runs = List.of(new ArrayList(), new ArrayList());
      double[] runStart = new double[]{Double.NaN, Double.NaN};
      double previous = Double.NaN;

      for (double height = 0.8; height <= 1.900000001; height += 0.001) {
         Trace trace = Etherwarps.trace(level, feet.add(0.0, height, 0.0), aim.yaw(), aim.pitch());

         for (int rule = 0; rule < RULE_NAMES.length; rule++) {
            BlockPos predicted;
            if (trace == null) {
               predicted = null;
            } else if (rule == 0) {
               BlockPos stand = trace.hit() == null ? null : Etherwarps.support(level, trace.hit());
               predicted = stand == null ? null : stand.above();
            } else {
               predicted = trace.lastAir();
            }

            boolean fits = landed.equals(predicted);
            if (fits && Double.isNaN(runStart[rule])) {
               runStart[rule] = height;
            } else if (!fits && !Double.isNaN(runStart[rule])) {
               ((List)runs.get(rule)).add(new double[]{runStart[rule], previous});
               runStart[rule] = Double.NaN;
            }
         }

         previous = height;
      }

      for (int rule = 0; rule < RULE_NAMES.length; rule++) {
         if (!Double.isNaN(runStart[rule])) {
            ((List)runs.get(rule)).add(new double[]{runStart[rule], previous});
         }
      }

      return runs;
   }
}
