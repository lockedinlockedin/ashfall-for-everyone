package com.notmeower.client.etherpath.transmit;

import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.transmit.TransmitPlanner.1;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.utils.InstantTransmission;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
public final class TransmitPlanner {
   public static final double EYE = 1.62;
   static final int MAX_DROP = 4;
   static final double WEIGHT = 3.0;
   static final int MIN_EXPANDED = 40;
   static final int GROUNDED_BUDGET = 120;
   static final double CUT_OFF = 4.0;
   static final double LEG_GAIN = 2.0;
   static final int UNSURE_COST = 3;
   static final int EDGE = 14;
   private static final double[][] FLOOR_POINTS = new double[][]{{0.0, 0.0}, {-0.3, -0.3}, {0.3, -0.3}, {-0.3, 0.3}, {0.3, 0.3}};
   private static final Map<Double, float[][]> TABLES = new ConcurrentHashMap();

   private TransmitPlanner() {
   }

   public static TransmitPlanner.Route plan(WorldSlab slab, TransmitPlanner.Ask ask) {
      TransmitPlanner.Route route = planOnce(slab, ask.grounded() ? ask.withGrounded(true, Math.min(ask.maxExpanded(), 120)) : ask);
      if (!route.arrives() && ask.grounded()) {
         TransmitPlanner.Route through = planOnce(slab, ask.withGrounded(false, ask.maxExpanded()));
         return new TransmitPlanner.Route(
            through.arrives() ? through.hops() : route.hops(),
            through.arrives(),
            route.expanded() + through.expanded(),
            route.rays() + through.rays(),
            route.nanos() + through.nanos()
         );
      } else {
         return route;
      }
   }

   private static TransmitPlanner.Route planOnce(WorldSlab slab, TransmitPlanner.Ask ask) {
      long started = System.nanoTime();
      Set<Long> both = new HashSet(PathfinderWarps.learnedFloors());
      both.addAll(PathfinderWarps.learnedWalls());
      BlockGetter world = slab.asBlockGetter();
      BlockGetter strict = learned(world, both);
      int[] counts = new int[2];
      Vec3 goalFeet = ask.goalFeet();
      int quick = (int)Math.min(ask.maxExpanded(), 8.0 + 2.0 * Math.ceil(ask.start().distanceTo(goalFeet) / ask.reach()));
      CompletableFuture<TransmitField> flood = CompletableFuture.supplyAsync(() -> TransmitField.build(slab, world, ask.goal(), ask.start()));
      TransmitPlanner.Node end = search(slab, world, strict, ask, null, quick, started, counts);
      if (end == null || !end.arrived) {
         TransmitField field = (TransmitField)flood.join();
         TransmitPlanner.Node again = search(slab, world, strict, ask, field, ask.maxExpanded() - counts[0], started, counts);
         if (again != null && (again.arrived || end == null || estimate(again.feet, goalFeet, ask, field) < estimate(end.feet, goalFeet, ask, field))) {
            end = again;
         }
      }

      List<TransmitPlanner.Hop> hops = end == null ? List.of() : shortcut(world, strict, unwind(end), ask, counts);
      return new TransmitPlanner.Route(hops, end != null && end.arrived, counts[0], counts[1], System.nanoTime() - started);
   }

   private static TransmitPlanner.Node search(
      WorldSlab slab, BlockGetter world, BlockGetter strict, TransmitPlanner.Ask ask, TransmitField field, int budget, long started, int[] counts
   ) {
      float[][] table = headings(ask.reach());
      Vec3 goalFeet = ask.goalFeet();
      boolean goalOnFloor = InstantTransmission.stops(world, ask.goal().below());
      Map<Long, TransmitPlanner.Node> nodes = new HashMap();
      PriorityQueue<TransmitPlanner.Open> open = new PriorityQueue();
      double startH = remaining(ask.start(), goalFeet, ask, field);
      open.add(new TransmitPlanner.Open(new TransmitPlanner.Node(Long.MIN_VALUE, ask.start()), 0, 3.0 * startH, startH));
      TransmitPlanner.Node best = null;
      double bestNear = estimate(ask.start(), goalFeet, ask, field) - 2.0;
      boolean refusals = PathfinderWarps.anyRefused();
      int expanded = 0;
      List<float[]> extra = new ArrayList(6);

      while (!open.isEmpty()) {
         TransmitPlanner.Open next = (TransmitPlanner.Open)open.poll();
         TransmitPlanner.Node at = next.node();
         if (!at.closed && next.hops() == at.hops) {
            at.closed = true;
            if (expanded >= budget || expanded >= 40 && System.nanoTime() - started > ask.maxNanos()) {
               break;
            }

            expanded++;
            counts[0]++;
            extra.clear();
            Vec3 from = at.parent == null ? at.feet : launch(world, at.feet, ask.turnTicks());
            at.launch = from;
            floorHeadings(from, ask.goal(), ask.reach(), extra);
            int count = table.length + extra.size();
            boolean[] sure = new boolean[table.length];
            Vec3[] landed = cast(world, strict, from, table, ask.reach(), sure);
            BlockPos fromBlock = refusals ? BlockPos.containing(from) : null;

            for (int i = 0; i < count; i++) {
               float[] heading = i < table.length ? table[i] : (float[])extra.get(i - table.length);
               Vec3 to = i < table.length ? landed[i] : InstantTransmission.landing(world, from, 1.62, heading[0], heading[1], ask.reach());
               counts[1]++;
               if (to != null && (!refusals || !PathfinderWarps.refused(fromBlock, BlockPos.containing(to)))) {
                  long key = keyOf(to);
                  if (key != at.key) {
                     boolean trusted = i < table.length
                        ? sure[i]
                        : to.equals(InstantTransmission.cautious(strict, from, 1.62, heading[0], heading[1], ask.reach()));
                     TransmitPlanner.Node seen = (TransmitPlanner.Node)nodes.get(key);
                     int hops = at.hops + (trusted ? 1 : 3);
                     if (seen == null || !seen.closed && seen.hops > hops) {
                        if (seen == null) {
                           seen = new TransmitPlanner.Node(key, to);
                           nodes.put(key, seen);
                        }

                        seen.hops = hops;
                        seen.parent = at;
                        seen.yaw = heading[0];
                        seen.pitch = heading[1];
                        if (arrives(world, to, goalFeet, goalOnFloor, ask)) {
                           seen.arrived = true;
                           return seen;
                        }

                        if (!ask.grounded() || InstantTransmission.stops(world, BlockPos.containing(to).below())) {
                           double near = estimate(to, goalFeet, ask, field);
                           if (near < bestNear && endsLeg(slab, world, to)) {
                              bestNear = near;
                              best = seen;
                           }

                           double h = remaining(to, goalFeet, ask, field);
                           open.add(new TransmitPlanner.Open(seen, hops, hops + 3.0 * h, h));
                        }
                     }
                  }
               }
            }
         }
      }

      return best;
   }

   static List<TransmitPlanner.Hop> shortcut(BlockGetter world, BlockGetter strict, List<TransmitPlanner.Hop> hops, TransmitPlanner.Ask ask, int[] counts) {
      if (hops.size() < 2) {
         return hops;
      } else {
         float[][] table = headings(ask.reach());
         List<TransmitPlanner.Hop> out = new ArrayList(hops.size());
         List<float[]> extra = new ArrayList();
         Map<Long, Integer> later = new HashMap();
         int i = 0;

         while (i < hops.size()) {
            Vec3 from = ((TransmitPlanner.Hop)hops.get(i)).from();
            later.clear();
            extra.clear();

            for (int j = i + 1; j < hops.size(); j++) {
               Vec3 to = ((TransmitPlanner.Hop)hops.get(j)).to();
               later.put(keyOf(to), j);
               floorHeadings(from, BlockPos.containing(to), ask.reach(), extra);
            }

            int bestJ = i;
            float[] bestHeading = null;
            int count = later.isEmpty() ? 0 : table.length + extra.size();
            boolean[] sure = new boolean[table.length];
            Vec3[] landed = count == 0 ? null : cast(world, strict, from, table, ask.reach(), sure);

            for (int k = 0; k < count; k++) {
               float[] heading = k < table.length ? table[k] : (float[])extra.get(k - table.length);
               Vec3 to = k < table.length ? landed[k] : InstantTransmission.landing(world, from, 1.62, heading[0], heading[1], ask.reach());
               counts[1]++;
               if (to != null) {
                  Integer j = (Integer)later.get(keyOf(to));
                  if (j != null
                     && j > bestJ
                     && ((TransmitPlanner.Hop)hops.get(j)).to().equals(to)
                     && (k < table.length ? sure[k] : to.equals(InstantTransmission.cautious(strict, from, 1.62, heading[0], heading[1], ask.reach())))
                     && !PathfinderWarps.refused(BlockPos.containing(from), BlockPos.containing(to))) {
                     bestJ = j;
                     bestHeading = heading;
                  }
               }
            }

            if (bestHeading == null) {
               out.add((TransmitPlanner.Hop)hops.get(i));
               i++;
            } else {
               out.add(new TransmitPlanner.Hop(bestHeading[0], bestHeading[1], from, ((TransmitPlanner.Hop)hops.get(bestJ)).to()));
               i = bestJ + 1;
            }
         }

         return out;
      }
   }

   static boolean endsLeg(WorldSlab slab, BlockGetter world, Vec3 to) {
      BlockPos feet = BlockPos.containing(to);
      if (!inside(slab, feet, 14)) {
         return false;
      } else {
         Integer rest = restY(world, to);
         if (rest != null && rest - 1 >= slab.minY()) {
            MutableBlockPos cursor = new MutableBlockPos();

            for (int y = feet.getY(); y >= rest; y--) {
               if (!world.getFluidState(cursor.set(feet.getX(), y, feet.getZ())).isEmpty()) {
                  return false;
               }
            }

            return true;
         } else {
            return false;
         }
      }
   }

   static boolean inside(WorldSlab slab, BlockPos pos, int margin) {
      return pos.getX() >= slab.minX() + margin
         && pos.getX() < slab.minX() + slab.sizeX() - margin
         && pos.getZ() >= slab.minZ() + margin
         && pos.getZ() < slab.minZ() + slab.sizeZ() - margin
         && pos.getY() >= slab.minY()
         && pos.getY() < slab.minY() + slab.sizeY();
   }

   static boolean arrives(BlockGetter world, Vec3 to, Vec3 goalFeet, boolean goalOnFloor, TransmitPlanner.Ask ask) {
      return arrives(world, to, goalFeet, goalOnFloor, ask.within());
   }

   public static boolean arrives(BlockGetter world, Vec3 to, Vec3 goalFeet, boolean goalOnFloor, double within) {
      if (!goalOnFloor) {
         return to.distanceToSqr(goalFeet) <= within * within;
      } else {
         double dx = to.x - goalFeet.x;
         double dz = to.z - goalFeet.z;
         if (dx * dx + dz * dz > within * within) {
            return false;
         } else {
            Integer rest = restY(world, to);
            return rest != null && Math.abs(rest.intValue() - goalFeet.y) < 0.5;
         }
      }
   }

   static Integer restY(BlockGetter world, Vec3 feet) {
      int x = (int)Math.floor(feet.x);
      int y = (int)Math.floor(feet.y);
      int z = (int)Math.floor(feet.z);
      MutableBlockPos cursor = new MutableBlockPos();

      for (int drop = 0; drop <= 4; drop++) {
         if (InstantTransmission.stops(world, cursor.set(x, y - drop - 1, z))) {
            return y - drop;
         }
      }

      return null;
   }

   private static double remaining(Vec3 feet, Vec3 goalFeet, TransmitPlanner.Ask ask, TransmitField field) {
      return Math.max(0.0, estimate(feet, goalFeet, ask, field) - ask.within()) / (ask.reach() + 1.0);
   }

   private static double estimate(Vec3 feet, Vec3 goalFeet, TransmitPlanner.Ask ask, TransmitField field) {
      double straight = feet.distanceTo(goalFeet);
      if (field == null) {
         return straight;
      } else {
         double air = field.blocksTo(feet);
         return air < 0.0 ? straight + 4.0 * (ask.reach() + 1.0) : Math.max(straight, air);
      }
   }

   static void floorHeadings(Vec3 feet, BlockPos block, double reach, List<float[]> into) {
      double cx = block.getX() + 0.5;
      double cy = block.getY();
      double cz = block.getZ() + 0.5;
      into.add(aim(feet, new Vec3(cx, cy - 0.12, cz)));
      Vec3 eye = feet.add(0.0, 1.62, 0.0);
      double ray = reach + 1.0;
      if (!(eye.distanceToSqr(cx, cy, cz) > ray * ray)) {
         for (double[] point : FLOOR_POINTS) {
            into.add(aim(eye, new Vec3(cx + point[0], cy, cz + point[1])));
         }
      }
   }

   static float[] aim(Vec3 eye, Vec3 point) {
      double dx = point.x - eye.x;
      double dy = point.y - eye.y;
      double dz = point.z - eye.z;
      double flat = Math.sqrt(dx * dx + dz * dz);
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, flat)));
      return new float[]{yaw, pitch};
   }

   private static Vec3[] cast(BlockGetter world, BlockGetter strict, Vec3 feet, float[][] table, double reach, boolean[] sure) {
      Vec3[] out = new Vec3[table.length];
      int chunks = Math.max(1, Math.min(Runtime.getRuntime().availableProcessors(), table.length / 64));
      int per = (table.length + chunks - 1) / chunks;
      IntStream.range(0, chunks).parallel().forEach(chunk -> {
         int end = Math.min(table.length, (chunk + 1) * per);

         for (int i = chunk * per; i < end; i++) {
            Vec3 to = InstantTransmission.landing(world, feet, 1.62, table[i][0], table[i][1], reach);
            out[i] = to;
            sure[i] = to != null && to.equals(InstantTransmission.cautious(strict, feet, 1.62, table[i][0], table[i][1], reach));
         }
      });
      return out;
   }

   static BlockGetter learned(BlockGetter world, Set<Long> solid) {
      if (solid.isEmpty()) {
         return world;
      } else {
         BlockState stone = Blocks.STONE.defaultBlockState();
         return new 1(solid, stone, world);
      }
   }

   private static long keyOf(Vec3 feet) {
      return BlockPos.asLong((int)Math.floor(feet.x), (int)Math.floor(feet.y), (int)Math.floor(feet.z));
   }

   static Vec3 launch(BlockGetter world, Vec3 feet, int ticks) {
      if (ticks > 0 && !InstantTransmission.stops(world, BlockPos.containing(feet).below())) {
         double drop = 0.0;
         double speed = 0.0;

         for (int i = 0; i < ticks; i++) {
            drop -= speed;
            speed = (speed - 0.08) * 0.98;
         }

         Integer rest = restY(world, feet);
         double y = feet.y - drop;
         return new Vec3(feet.x, rest == null ? y : Math.max(y, rest.intValue()), feet.z);
      } else {
         return feet;
      }
   }

   private static List<TransmitPlanner.Hop> unwind(TransmitPlanner.Node end) {
      List<TransmitPlanner.Hop> hops = new ArrayList();

      for (TransmitPlanner.Node at = end; at.parent != null; at = at.parent) {
         hops.add(new TransmitPlanner.Hop(at.yaw, at.pitch, at.parent.launch, at.feet));
      }

      Collections.reverse(hops);
      return hops;
   }

   static float[][] headings(double reach) {
      float[][] cached = (float[][])TABLES.get(reach);
      if (cached != null) {
         return cached;
      } else {
         int span = (int)Math.ceil(reach) + 1;
         List<float[]> found = new ArrayList();
         Set<Long> seen = new HashSet();

         for (int x = -span; x <= span; x++) {
            for (int y = -span; y <= span; y++) {
               for (int z = -span; z <= span; z++) {
                  double ty = y - 0.12;
                  double length = Math.sqrt(x * x + ty * ty + z * z);
                  if (!(Math.abs(length - reach) > 0.5)) {
                     float[] heading = aim(Vec3.ZERO, new Vec3(x, ty, z));
                     long key = (long)Math.round(heading[0] * 100.0F) << 32 ^ Math.round(heading[1] * 100.0F) & 4294967295L;
                     if (seen.add(key)) {
                        found.add(heading);
                     }
                  }
               }
            }
         }

         float[][] table = (float[][])found.toArray(new float[0][]);
         TABLES.put(reach, table);
         return table;
      }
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
   public record Ask(Vec3 start, BlockPos goal, double reach, double within, int maxExpanded, long maxNanos, boolean grounded, int turnTicks) {
      public Ask(Vec3 start, BlockPos goal, double reach, double within, int maxExpanded, long maxNanos) {
         this(start, goal, reach, within, maxExpanded, maxNanos, false, 0);
      }

      TransmitPlanner.Ask withGrounded(boolean grounded, int maxExpanded) {
         return new TransmitPlanner.Ask(this.start, this.goal, this.reach, this.within, maxExpanded, this.maxNanos, grounded, this.turnTicks);
      }

      Vec3 goalFeet() {
         return new Vec3(this.goal.getX() + 0.5, this.goal.getY(), this.goal.getZ() + 0.5);
      }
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
   public record Hop(float yaw, float pitch, Vec3 from, Vec3 to) {
      public String brief() {
         return String.format(
            Locale.ROOT,
            "%.2f,%.2f,%.2f -> %.1f,%.0f,%.1f yaw %.3f pitch %.3f",
            this.from.x,
            this.from.y,
            this.from.z,
            this.to.x,
            this.to.y,
            this.to.z,
            this.yaw,
            this.pitch
         );
      }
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
   private static final class Node {
      final long key;
      final Vec3 feet;
      Vec3 launch;
      int hops;
      TransmitPlanner.Node parent;
      float yaw;
      float pitch;
      boolean closed;
      boolean arrived;

      Node(long key, Vec3 feet) {
         this.key = key;
         this.feet = feet;
      }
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
   private record Open(TransmitPlanner.Node node, int hops, double f, double h) implements Comparable<TransmitPlanner.Open> {
      public int compareTo(TransmitPlanner.Open other) {
         int byF = Double.compare(this.f, other.f);
         return byF != 0 ? byF : Double.compare(this.h, other.h);
      }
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
   public record Route(List<TransmitPlanner.Hop> hops, boolean arrives, int expanded, int rays, long nanos) {
      public Vec3 end() {
         return this.hops.isEmpty() ? null : ((TransmitPlanner.Hop)this.hops.get(this.hops.size() - 1)).to();
      }

      public String cost() {
         return String.format(
            Locale.ROOT, "%d hop(s), %d block(s) tried, %d landings, %.1f ms", this.hops.size(), this.expanded, this.rays, this.nanos / 1000000.0
         );
      }
   }
}
