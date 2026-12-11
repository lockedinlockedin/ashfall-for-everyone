package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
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
public final class Align {
   private static final double GROUND_FRICTION = 0.546;
   private static final double REST = 2.2026431718061676;
   private static final double INPUT_FRICTION = 0.98;
   private static final double SNEAKING_SPEED = 0.3;
   private static final double SETTLED = 0.002;
   private static final int PLAN_TICKS = 12;
   private static final int COAST_TICKS = 8;
   private static final double STILL = 0.005;
   private static final double BANK_DRIFT = 0.02;
   private static final int MAX_TICKS = 48;
   private static final int BEAM = 2048;
   private static final int[][] DIRECTIONS = new int[][]{{0, 1}, {0, -1}, {1, 0}, {-1, 0}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
   private static double[] genStrafe = new double[0];
   private static double[] genForward = new double[0];
   private static Input[] genInput = new Input[0];
   private static double genAccel = Double.NaN;
   private static double targetX;
   private static double targetZ;
   private static volatile Align.Mode mode = Align.Mode.BLINK;
   private static Align.Phase phase = Align.Phase.OFF;
   private static Input[] plan;
   private static int step;
   private static int spent;
   private static double predicted;
   private static int banked;
   private static double bankX;
   private static double bankZ;

   private Align() {
   }

   public static void setMode(Align.Mode value) {
      mode = value;
   }

   public static boolean running() {
      return phase != Align.Phase.OFF;
   }

   public static double predicted() {
      return predicted;
   }

   public static double error(LocalPlayer player) {
      Vec3 rest = restPoint(player);
      return Math.hypot(targetX - rest.x, targetZ - rest.z);
   }

   public static void engage(LocalPlayer player) {
      engage(player, Mth.floor(player.getX()) + 0.5, Mth.floor(player.getZ()) + 0.5);
   }

   public static void engage(LocalPlayer player, double x, double z) {
      targetX = x;
      targetZ = z;
      plan = null;
      step = 0;
      spent = 0;
      banked = 0;
      predicted = Double.NaN;
      phase = mode == Align.Mode.BLINK ? Align.Phase.SETTLE : Align.Phase.WALKING;
      Logger.info(String.format(Locale.ROOT, "align engaged, mode=%s error=%.4f target=%.1f/%.1f", mode, error(player), targetX, targetZ));
   }

   public static void release() {
      if (phase == Align.Phase.BANK || phase == Align.Phase.ARM) {
         Blink.discard();
         Blink.setHoldTickEnds(true);
      }

      phase = Align.Phase.OFF;
      plan = null;
      step = 0;
      banked = 0;
   }

   public static boolean onClientTick(LocalPlayer player) {
      if (phase == Align.Phase.OFF) {
         return true;
      } else if (!player.onGround()) {
         if (Dev.on()) {
            Logger.warn("align left the ground, phase=" + phase);
         }

         return true;
      } else if (spent++ >= 48) {
         if (Dev.on()) {
            Logger.warn("align out of ticks, phase=" + phase + ", banked=" + banked);
         }

         return true;
      } else {
         return switch (phase) {
            case OFF -> true;
            case SETTLE -> settle(player);
            case ARM -> arm(player);
            case BANK -> bank(player);
            case WALKING -> walking(player);
         };
      }
   }

   private static boolean settle(LocalPlayer player) {
      Vec3 velocity = player.getDeltaMovement();
      if (Math.hypot(velocity.x, velocity.z) >= 0.005) {
         plan = new Input[]{FullStop.counterStrafe(player)};
         step = 0;
         return false;
      } else if (!replan(player)) {
         Logger.info(String.format(Locale.ROOT, "align no plan, error=%.4f accel=%.4f", error(player), walkSpeed(player)));
         return true;
      } else {
         Logger.info(String.format(Locale.ROOT, "align solved, impulses=%d plan=%d predicted=%.4f", plan.length - 8, plan.length, predicted));
         phase = Align.Phase.ARM;
         return false;
      }
   }

   private static boolean arm(LocalPlayer player) {
      bankX = player.getX();
      bankZ = player.getZ();
      banked = 0;
      Blink.setHoldTickEnds(true);
      Blink.startCharge();
      phase = Align.Phase.BANK;
      return false;
   }

   private static boolean bank(LocalPlayer player) {
      double drift = Math.hypot(player.getX() - bankX, player.getZ() - bankZ);
      if (drift > 0.02) {
         if (Dev.on()) {
            Logger.warn(String.format(Locale.ROOT, "align bank drifted, drift=%.4f banked=%d", drift, banked));
         }

         return true;
      } else if (++banked < plan.length) {
         return false;
      } else {
         double fromX = player.getX();
         double fromZ = player.getZ();
         int ran = Blink.dash(plan);
         if (Dev.on()) {
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "align burst, asked=%d ran=%d moved=%.4f error=%.4f",
                  plan.length,
                  ran,
                  Math.hypot(player.getX() - fromX, player.getZ() - fromZ),
                  error(player)
               )
            );
         }

         Blink.setHoldTickEnds(true);
         plan = null;
         return true;
      }
   }

   private static boolean walking(LocalPlayer player) {
      if (plan != null && step < plan.length) {
         return false;
      } else {
         return error(player) < 0.002 ? true : !replan(player);
      }
   }

   public static Input inputOverride(Input current) {
      if (Blink.inputOverride() != null) {
         return null;
      } else {
         return switch (phase) {
            case OFF -> null;
            case SETTLE, WALKING -> plan != null && step < plan.length ? plan[step++] : null;
            case ARM, BANK -> Input.EMPTY;
         };
      }
   }

   private static boolean replan(LocalPlayer player) {
      double accel = walkSpeed(player);
      if (accel <= 0.0) {
         return false;
      } else {
         buildGenerators(accel);
         Vec3 rest = restPoint(player);
         double wantX = targetX - rest.x;
         double wantZ = targetZ - rest.z;
         float yaw = player.getYRot() * (float) (Math.PI / 180.0);
         float sin = Mth.sin(yaw);
         float cos = Mth.cos(yaw);
         double wantStrafe = wantX * cos + wantZ * sin;
         double wantForward = -wantX * sin + wantZ * cos;
         Input[] solved = solve(wantStrafe, wantForward, 12);
         if (solved == null) {
            return false;
         } else {
            plan = withCoast(solved);
            step = 0;
            return true;
         }
      }
   }

   private static Input[] withCoast(Input[] impulses) {
      Input[] out = (Input[])Arrays.copyOf(impulses, impulses.length + 8);
      Arrays.fill(out, impulses.length, out.length, Input.EMPTY);
      return out;
   }

   private static Vec3 restPoint(LocalPlayer player) {
      Vec3 velocity = player.getDeltaMovement();
      return new Vec3(player.getX() + velocity.x * 2.2026431718061676, player.getY(), player.getZ() + velocity.z * 2.2026431718061676);
   }

   private static Input[] solve(double wantStrafe, double wantForward, int maxTicks) {
      if (maxTicks <= 0) {
         return null;
      } else {
         int gens = genInput.length;
         int capacity = 2048 * gens;
         double[] curStrafe = new double[]{0.0};
         double[] curForward = new double[]{0.0};
         int[][] parents = new int[maxTicks][];
         int[][] picks = new int[maxTicks][];
         double[] candStrafe = new double[capacity];
         double[] candForward = new double[capacity];
         long[] ranked = new long[capacity];
         double best = Math.hypot(wantStrafe, wantForward);
         int bestLevel = -1;
         Set<Long> seen = new HashSet(4096);

         for (int level = 0; level < maxTicks; level++) {
            int size = curStrafe.length;
            int total = size * gens;

            for (int i = 0; i < size; i++) {
               for (int g = 0; g < gens; g++) {
                  int at = i * gens + g;
                  double s = curStrafe[i] + genStrafe[g];
                  double f = curForward[i] + genForward[g];
                  candStrafe[at] = s;
                  candForward[at] = f;
                  double error = Math.hypot(wantStrafe - s, wantForward - f);
                  ranked[at] = (long)Float.floatToIntBits((float)error) << 32 | at;
               }
            }

            Arrays.sort(ranked, 0, total);
            int top = (int)(ranked[0] & 4294967295L);
            double levelBest = Math.hypot(wantStrafe - candStrafe[top], wantForward - candForward[top]);
            if (levelBest < best) {
               best = levelBest;
               bestLevel = level;
            }

            int keep = Math.min(2048, total);
            double[] nextStrafe = new double[keep];
            double[] nextForward = new double[keep];
            int[] parent = new int[keep];
            int[] pick = new int[keep];
            seen.clear();
            int kept = 0;

            for (int r = 0; r < total && kept < keep; r++) {
               int at = (int)(ranked[r] & 4294967295L);
               long key = Math.round(candStrafe[at] * 100000.0) * 1000003L ^ Math.round(candForward[at] * 100000.0);
               if (seen.add(key)) {
                  nextStrafe[kept] = candStrafe[at];
                  nextForward[kept] = candForward[at];
                  parent[kept] = at / gens;
                  pick[kept] = at % gens;
                  kept++;
               }
            }

            parents[level] = Arrays.copyOf(parent, kept);
            picks[level] = Arrays.copyOf(pick, kept);
            curStrafe = Arrays.copyOf(nextStrafe, kept);
            curForward = Arrays.copyOf(nextForward, kept);
            if (levelBest < 0.002) {
               break;
            }
         }

         if (bestLevel < 0) {
            predicted = best;
            return null;
         } else {
            Input[] out = new Input[bestLevel + 1];
            int index = 0;

            for (int level = bestLevel; level >= 0; level--) {
               if (picks[level] == null || index >= picks[level].length) {
                  return null;
               }

               out[level] = genInput[picks[level][index]];
               index = parents[level][index];
            }

            predicted = best;
            return out;
         }
      }
   }

   private static void buildGenerators(double accel) {
      if (accel != genAccel) {
         genAccel = accel;
         double[] gears = new double[]{1.0, 0.3};
         int count = DIRECTIONS.length * gears.length;
         genStrafe = new double[count];
         genForward = new double[count];
         genInput = new Input[count];
         int at = 0;

         for (int gear = 0; gear < gears.length; gear++) {
            double raw = 0.98 * gears[gear];

            for (int[] direction : DIRECTIONS) {
               boolean diagonal = direction[0] != 0 && direction[1] != 0;
               double length = Math.min(raw * (diagonal ? Math.sqrt(2.0) : 1.0), 1.0);
               double unit = diagonal ? 1.0 / Math.sqrt(2.0) : 1.0;
               double magnitude = accel * length * unit * 2.2026431718061676;
               genStrafe[at] = direction[0] * magnitude;
               genForward[at] = direction[1] * magnitude;
               genInput[at] = new Input(direction[1] > 0, direction[1] < 0, direction[0] > 0, direction[0] < 0, false, gear == 1, false);
               at++;
            }
         }
      }
   }

   private static double walkSpeed(LocalPlayer player) {
      return player.isSprinting() ? player.getSpeed() / 1.3 : player.getSpeed();
   }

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
   public static enum Mode {
      WALK,
      BLINK;
   }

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
   private static enum Phase {
      OFF,
      SETTLE,
      ARM,
      BANK,
      WALKING;
   }
}
