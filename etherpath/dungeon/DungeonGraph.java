package com.notmeower.client.etherpath.dungeon;

import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.autoroute.warp.Etherwarps$Classification;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.1;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.2;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.3;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.DoorSide;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.Nodes;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.Overlay;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.Pending;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.Snapshot;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.Stitched;
import com.notmeower.client.etherpath.dungeon.RoomConnections.Link;
import com.notmeower.client.etherpath.dungeon.WarpRoute.Request;
import com.notmeower.client.etherpath.graph.EdgeCast;
import com.notmeower.client.etherpath.graph.EdgeCast$Prepared;
import com.notmeower.client.etherpath.graph.EtherGeometry;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.EtherGraphBuilder;
import com.notmeower.client.etherpath.graph.EtherNodes;
import com.notmeower.client.etherpath.graph.EtherRay;
import com.notmeower.client.etherpath.graph.RoomGraphs$Bounds;
import com.notmeower.client.etherpath.graph.EtherRay.Cast;
import com.notmeower.client.etherpath.landing.LandingCatalog;
import com.notmeower.client.etherpath.landing.LandingKeep;
import com.notmeower.client.etherpath.landing.LandingCatalog.Placed;
import com.notmeower.client.etherpath.nav.NavPoint;
import com.notmeower.client.etherpath.nav.NavPoints;
import com.notmeower.client.etherpath.world.BlockView;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.Door;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.DoorKind;
import com.notmeower.client.impl.dungeon.practice.PracticeSession;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomPlacement;
import com.notmeower.client.impl.modules.dungeons.PuzzleHand;
import com.notmeower.client.impl.utils.ChunkCache;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinPool$ForkJoinWorkerThreadFactory;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
public final class DungeonGraph {
   static final int ROOM_SHIFT = 20;
   static final int NODE_MASK = 1048575;
   static final int FACE_SHIFT = 26;
   static final int ID_MASK = 67108863;
   static final int MAX_ROOMS = 64;
   static final int DOORWAY_REACH = 40;
   static final int DOORWAY_HALO = 3;
   static final int OPENING_HEIGHT = 4;
   static final int DOOR_THICKNESS = 3;
   static final int DOORWAY_FLOOR = 68;
   private static final int LIVE_BELOW = 4;
   private static final int LIVE_ABOVE = 14;
   private static final int RETRY_TICKS = 20;
   static final int REPAIR_ROWS = 400;
   static final int REPAIR_PER_POCKET = 4;
   public static final double[] EYE_BAND = PuzzleHand.EYE_BAND;
   public static final double[] KNOWN_EYES = new double[]{0.0, 0.05};
   static final double SIDE_MARGIN = 0.03;
   private static final int[] FACE_AXIS = new int[EtherGeometry.FACE_COUNT];
   private static final boolean[] FACE_HIGH = new boolean[EtherGeometry.FACE_COUNT];
   private static final int[][] NEAREST_BY_OCTANT;
   static final int ORIGIN = -185;
   static final int STEP = 32;
   static final int CELLS = 6;
   private static final Object LOCK;
   private static final List<Nodes> rooms;
   private static final Map<String, Nodes> byName;
   private static final Map<String, Pending> pending;
   private static final Set<String> building;
   private static final Set<String> noCopy;
   private static final Set<String> doorJobs;
   private static final Set<Long> stitching;
   private static final Set<Long> stitched;
   private static final AtomicInteger inFlight;
   private static int doorwaysCast;
   private static int crossings;
   private static int generation;
   private static final Map<String, Boolean> catalogued;
   private static final ExecutorService BUILDER;
   static final int ROOM_THREADS;
   static final int GRAPH_THREADS;
   private static final ForkJoinPool GRAPH;
   private static final ExecutorService READER;
   private static volatile int warmedFor;
   static final int WARM_PLANS = 300;
   private static volatile FloorReach reach;
   private static volatile long reachFor;
   private static final long STALLED_AFTER_MS = 2000L;
   static final int PIPELINE;
   private static volatile List<String> wanted;
   static final int COPY_SLACK = 3;
   static final int SAMPLE_ROWS = 16;
   static final int DIVERGED_PER_THOUSAND = 30;

   private DungeonGraph() {
   }

   static int id(int room, int node) {
      return room << 20 | node;
   }

   static int roomOf(int packed) {
      return (packed & 67108863) >>> 20;
   }

   static int nodeOf(int packed) {
      return packed & 1048575;
   }

   static int faceOf(int packed) {
      return packed >>> 26;
   }

   static int pack(int face, int globalId) {
      return face << 26 | globalId;
   }

   public static long key(int x, int z) {
      return (long)x << 32 ^ z & 4294967295L;
   }

   static boolean kept(int px, int py, int pz, Map<Long, Integer> fullByPos, List<int[]> doorways, Set<Long> keep) {
      if (keep.contains(BlockPos.asLong(px, py, pz))) {
         return true;
      } else if ((px & 1) == 0 && (pz & 1) == 0) {
         return true;
      } else {
         int neighbours = 0;
         if (fullByPos.containsKey(BlockPos.asLong(px + 1, py, pz))) {
            neighbours++;
         }

         if (fullByPos.containsKey(BlockPos.asLong(px - 1, py, pz))) {
            neighbours++;
         }

         if (fullByPos.containsKey(BlockPos.asLong(px, py, pz + 1))) {
            neighbours++;
         }

         if (fullByPos.containsKey(BlockPos.asLong(px, py, pz - 1))) {
            neighbours++;
         }

         if (neighbours < 3) {
            return true;
         } else {
            for (int[] doorway : doorways) {
               if (Math.abs(px - doorway[0]) <= 3 && Math.abs(pz - doorway[1]) <= 3) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   static boolean cleanLanding(WorldSlab slab, int px, int py, int pz) {
      int floor = slab.stateIdAt(px, py, pz);
      int above = slab.stateIdAt(px, py + 1, pz);
      return floor != -1 && above != -1
         ? Block.stateById(floor).isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && Block.stateById(above).isAir()
         : false;
   }

   static Nodes build(
      Room room, int index, int[] fx, int[] fy, int[] fz, IntFunction<int[][]> rowOf, WorldSlab slab, Set<Long> keep, boolean fromCatalog, boolean withCaster
   ) {
      return build(room, index, fx, fy, fz, rowOf, slab, keep, fromCatalog, withCaster, fx.length);
   }

   static Nodes build(
      Room room,
      int index,
      int[] fx,
      int[] fy,
      int[] fz,
      IntFunction<int[][]> rowOf,
      WorldSlab slab,
      Set<Long> keep,
      boolean fromCatalog,
      boolean withCaster,
      int fullCount
   ) {
      int full = fx.length;
      Map<Long, Integer> fullByPos = new HashMap(full * 2);

      for (int node = 0; node < full; node++) {
         fullByPos.put(BlockPos.asLong(fx[node], fy[node], fz[node]), node);
      }

      List<int[]> doorways = doorwaysOf(room);
      int[] keptIndex = new int[full];
      int count = 0;

      for (int node = 0; node < full; node++) {
         keptIndex[node] = kept(fx[node], fy[node], fz[node], fullByPos, doorways, keep) ? count++ : -1;
      }

      if (count > 1048575) {
         throw new IllegalStateException(room.data().name() + " keeps " + count + " landings, above the id space");
      } else {
         int[] x = new int[count];
         int[] y = new int[count];
         int[] z = new int[count];
         int words = count + 63 >>> 6;
         long[][] rows = new long[count][];
         byte[][] faces = new byte[count][];
         long[] clean = new long[words];
         int[] pairs = new int[64];

         for (int node = 0; node < full; node++) {
            int k = keptIndex[node];
            if (k >= 0) {
               x[k] = fx[node];
               y[k] = fy[node];
               z[k] = fz[node];
               if (cleanLanding(slab, fx[node], fy[node], fz[node])) {
                  clean[k >>> 6] = clean[k >>> 6] | 1L << k;
               }

               int[][] row = (int[][])rowOf.apply(node);
               int[] to = row[0];
               int[] face = row[1];
               int[] breaks = row[2];
               long[] bits = new long[words];
               int found = 0;

               for (int e = 0; e < to.length; e++) {
                  int target = keptIndex[to[e]];
                  if (breaks[e] == 0 && target >= 0 && target != k) {
                     if (found * 2 + 2 > pairs.length) {
                        pairs = Arrays.copyOf(pairs, pairs.length * 2);
                     }

                     pairs[found * 2] = target;
                     pairs[found * 2 + 1] = face[e];
                     found++;
                     bits[target >>> 6] = bits[target >>> 6] | 1L << target;
                  }
               }

               boolean ordered = true;

               for (int ex = 1; ex < found; ex++) {
                  if (pairs[ex * 2] <= pairs[(ex - 1) * 2]) {
                     ordered = false;
                     break;
                  }
               }

               byte[] rowFaces = new byte[found];
               if (ordered) {
                  for (int exx = 0; exx < found; exx++) {
                     rowFaces[exx] = (byte)pairs[exx * 2 + 1];
                  }
               } else {
                  long[] sorted = new long[found];

                  for (int exx = 0; exx < found; exx++) {
                     sorted[exx] = (long)pairs[exx * 2] << 32 | pairs[exx * 2 + 1];
                  }

                  Arrays.sort(sorted);

                  for (int exx = 0; exx < found; exx++) {
                     rowFaces[exx] = (byte)(sorted[exx] & 255L);
                  }
               }

               rows[k] = bits;
               faces[k] = rowFaces;
            }
         }

         long[][] strict = verify(x, y, z, rows, faces, slab);
         EdgeCast$Prepared caster = null;
         if (withCaster) {
            List<BlockPos> keptNodes = new ArrayList(count);

            for (int k = 0; k < count; k++) {
               keptNodes.add(new BlockPos(x[k], y[k], z[k]));
            }

            caster = EdgeCast.prepare(slab, keptNodes, Set.of(), 0);
         }

         return new Nodes(room, index, x, y, z, rows, strict, faces, clean, slab, caster, fromCatalog, fullCount);
      }
   }

   private static long[][] verify(int[] x, int[] y, int[] z, long[][] rows, byte[][] faces, WorldSlab slab) {
      int count = x.length;
      int words = count + 63 >>> 6;
      long[][] strict = new long[count][];
      IntStream.range(0, count).parallel().forEach(k -> {
         long[] row = rows[k];
         byte[] rowFaces = faces[k];
         long[] kept = new long[words];
         long[] full = new long[words];
         byte[] keptFaces = new byte[rowFaces.length];
         Vec3 eye = EtherGeometry.eyeOn(slab, x[k], y[k], z[k]);
         int at = 0;
         int found = 0;

         for (int w = 0; w < words; w++) {
            long bits = row[w];

            while (bits != 0L) {
               int t = w * 64 + Long.numberOfTrailingZeros(bits);
               bits &= bits - 1L;
               int first = rowFaces[at++];
               BlockPos target = new BlockPos(x[t], y[t], z[t]);
               int face = robustFace(slab, eye, target, first, KNOWN_EYES);
               if (face >= 0) {
                  kept[w] |= 1L << (t & 63);
                  keptFaces[found++] = (byte)face;
                  if (robust(slab, eye, target, face, EYE_BAND)) {
                     full[w] |= 1L << (t & 63);
                  }
               }
            }
         }

         rows[k] = kept;
         faces[k] = Arrays.copyOf(keptFaces, found);
         strict[k] = full;
      });
      return strict;
   }

   static int repairPockets(Nodes nodes) {
      Room room = nodes.room;
      int[] x = nodes.x;
      int[] y = nodes.y;
      int[] z = nodes.z;
      long[][] rows = nodes.rows;
      long[][] strict = nodes.strict;
      byte[][] faces = nodes.faces;
      WorldSlab slab = nodes.slab;
      EdgeCast$Prepared caster = nodes.caster;
      int count = nodes.count;
      long[] out = new long[nodes.words];
      boolean any = false;

      for (DoorSide door : nodes.doors) {
         for (int w = 0; w < out.length; w++) {
            out[w] |= door.sources[w];
            any |= door.sources[w] != 0L;
         }
      }

      if (any && caster != null) {
         settle(rows, out, count);
         int added = 0;
         int cast = 0;
         boolean[] tried = new boolean[count];
         List<int[]> found = pockets(rows, out, count);
         int trapped = 0;

         for (int[] pocket : found) {
            trapped += pocket.length;
         }

         for (int[] pocket : found) {
            if (cast >= 400) {
               break;
            }

            long[] nearest = nearestOut(x, y, z, out, count);
            Integer[] order = new Integer[pocket.length];

            for (int i = 0; i < pocket.length; i++) {
               order[i] = pocket[i];
            }

            Arrays.sort(order, (a, b) -> y[a] != y[b] ? Integer.compare(y[a], y[b]) : Long.compare(nearest[a], nearest[b]));
            int budget = warpedInto(rows, out, pocket, count) ? pocket.length : 4;
            int spent = 0;
            Integer[] var24 = order;
            int var25 = order.length;

            for (int var26 = 0; var26 < var25; var26++) {
               int k = var24[var26];
               if (cast >= 400 || spent >= budget) {
                  break;
               }

               if (!tried[k] && (out[k >>> 6] & 1L << k) == 0L) {
                  tried[k] = true;
                  cast++;
                  spent++;
                  int[][] row = caster.row(k);
                  Vec3 eye = EtherGeometry.eyeOn(slab, x[k], y[k], z[k]);
                  boolean escaped = false;

                  for (int e = 0; e < row[0].length; e++) {
                     int t = row[0][e];
                     if (row[2][e] == 0 && t != k && (rows[k][t >>> 6] & 1L << t) == 0L) {
                        BlockPos target = new BlockPos(x[t], y[t], z[t]);
                        int face = robustFace(slab, eye, target, row[1][e], KNOWN_EYES);
                        if (face >= 0) {
                           addWarp(rows, strict, faces, k, t, face, robust(slab, eye, target, face, EYE_BAND));
                           added++;
                           escaped |= (out[t >>> 6] & 1L << t) != 0L;
                        }
                     }
                  }

                  if (escaped) {
                     out[k >>> 6] = out[k >>> 6] | 1L << k;
                     settle(rows, out, count);
                     break;
                  }
               }
            }
         }

         if (!found.isEmpty()) {
            Logger.info(
               "dungeon graph: "
                  + room.data().name()
                  + " has "
                  + trapped
                  + " landing(s) in "
                  + found.size()
                  + " pocket(s) its file gives no way out of, the biggest "
                  + ((int[])found.get(0)).length
                  + "; "
                  + cast
                  + " row(s) cast live, "
                  + added
                  + " warp(s) added"
            );
         }

         return added;
      } else {
         return 0;
      }
   }

   private static boolean warpedInto(long[][] rows, long[] out, int[] pocket, int count) {
      long[] inside = new long[out.length];

      for (int k : pocket) {
         inside[k >>> 6] = inside[k >>> 6] | 1L << k;
      }

      for (int k = 0; k < count; k++) {
         if ((out[k >>> 6] & 1L << k) != 0L) {
            long[] row = rows[k];

            for (int w = 0; w < inside.length; w++) {
               if ((row[w] & inside[w]) != 0L) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static List<int[]> pockets(long[][] rows, long[] out, int count) {
      int[] parent = new int[count];
      int k = 0;

      while (k < count) {
         parent[k] = k++;
      }

      for (int kx = 0; kx < count; kx++) {
         if ((out[kx >>> 6] & 1L << kx) == 0L) {
            long[] row = rows[kx];

            for (int w = 0; w < row.length; w++) {
               long bits = row[w] & ~out[w];

               while (bits != 0L) {
                  int t = w * 64 + Long.numberOfTrailingZeros(bits);
                  bits &= bits - 1L;
                  int a = root(parent, kx);
                  int b = root(parent, t);
                  if (a != b) {
                     parent[a] = b;
                  }
               }
            }
         }
      }

      Map<Integer, List<Integer>> groups = new HashMap();

      for (int kxx = 0; kxx < count; kxx++) {
         if ((out[kxx >>> 6] & 1L << kxx) == 0L) {
            ((List)groups.computeIfAbsent(root(parent, kxx), ignored -> new ArrayList())).add(kxx);
         }
      }

      List<int[]> result = new ArrayList();

      for (List<Integer> group : groups.values()) {
         result.add(group.stream().mapToInt(Integer::intValue).toArray());
      }

      result.sort((ax, bx) -> Integer.compare(bx.length, ax.length));
      return result;
   }

   private static int root(int[] parent, int k) {
      while (parent[k] != k) {
         parent[k] = parent[parent[k]];
         k = parent[k];
      }

      return k;
   }

   private static long[] nearestOut(int[] x, int[] y, int[] z, long[] out, int count) {
      int[] outs = new int[count];
      int n = 0;

      for (int k = 0; k < count; k++) {
         if ((out[k >>> 6] & 1L << k) != 0L) {
            outs[n++] = k;
         }
      }

      long[] nearest = new long[count];

      for (int kx = 0; kx < count; kx++) {
         if ((out[kx >>> 6] & 1L << kx) == 0L) {
            long best = Long.MAX_VALUE;

            for (int i = 0; i < n; i++) {
               int t = outs[i];
               long dx = x[t] - x[kx];
               long dy = y[t] - y[kx];
               long dz = z[t] - z[kx];
               best = Math.min(best, dx * dx + dy * dy + dz * dz);
            }

            nearest[kx] = best;
         }
      }

      return nearest;
   }

   private static void settle(long[][] rows, long[] out, int count) {
      boolean changed = true;

      while (changed) {
         changed = false;

         for (int k = 0; k < count; k++) {
            if ((out[k >>> 6] & 1L << k) == 0L) {
               long[] row = rows[k];

               for (int w = 0; w < out.length; w++) {
                  if ((row[w] & out[w]) != 0L) {
                     out[k >>> 6] = out[k >>> 6] | 1L << k;
                     changed = true;
                     break;
                  }
               }
            }
         }
      }
   }

   private static void addWarp(long[][] rows, long[][] strict, byte[][] faces, int from, int to, int face, boolean full) {
      long[] row = rows[from];
      int rank = 0;

      for (int w = 0; w < to >>> 6; w++) {
         rank += Long.bitCount(row[w]);
      }

      rank += Long.bitCount(row[to >>> 6] & (1L << to) - 1L);
      byte[] old = faces[from];
      byte[] grown = new byte[old.length + 1];
      System.arraycopy(old, 0, grown, 0, rank);
      grown[rank] = (byte)face;
      System.arraycopy(old, rank, grown, rank + 1, old.length - rank);
      faces[from] = grown;
      row[to >>> 6] = row[to >>> 6] | 1L << to;
      if (full) {
         strict[from][to >>> 6] = strict[from][to >>> 6] | 1L << to;
      }
   }

   static List<BlockPos> thin(Room room, List<BlockPos> nodes, Set<Long> keep) {
      Map<Long, Integer> byPos = new HashMap(nodes.size() * 2);

      for (int i = 0; i < nodes.size(); i++) {
         byPos.put(((BlockPos)nodes.get(i)).asLong(), i);
      }

      List<int[]> doorways = doorwaysOf(room);
      List<BlockPos> kept = new ArrayList();

      for (BlockPos node : nodes) {
         if (kept(node.getX(), node.getY(), node.getZ(), byPos, doorways, keep)) {
            kept.add(node);
         }
      }

      return kept;
   }

   private static List<int[]> doorwaysOf(Room room) {
      List<int[]> doorways = new ArrayList();

      for (BlockPos cell : room.cells()) {
         for (int side = 0; side < 4; side++) {
            if (RoomConnections.link(cell, side) != Link.NONE) {
               BlockPos doorway = RoomConnections.doorwayOf(cell, side);
               doorways.add(new int[]{doorway.getX(), doorway.getZ()});
            }
         }
      }

      return doorways;
   }

   static Nodes build(Room room, int index, EtherGraph graph, WorldSlab slab, Set<Long> keep, boolean withCaster) {
      return build(room, index, graph, slab, keep, withCaster, graph.nodeCount());
   }

   static Nodes build(Room room, int index, EtherGraph graph, WorldSlab slab, Set<Long> keep, boolean withCaster, int fullCount) {
      int n = graph.nodeCount();
      int[] fx = new int[n];
      int[] fy = new int[n];
      int[] fz = new int[n];

      for (int node = 0; node < n; node++) {
         fx[node] = graph.nodeX(node);
         fy[node] = graph.nodeY(node);
         fz[node] = graph.nodeZ(node);
      }

      return build(room, index, fx, fy, fz, nodex -> {
         int start = graph.edgeStart(nodex);
         int end = graph.edgeEnd(nodex);
         int[] to = new int[end - start];
         int[] face = new int[end - start];
         int[] breaks = new int[end - start];

         for (int edge = start; edge < end; edge++) {
            to[edge - start] = graph.edgeTo(edge);
            face[edge - start] = graph.edgeFace(edge);
            breaks[edge - start] = graph.edgeBreaks(edge);
         }

         return new int[][]{to, face, breaks};
      }, slab, keep, false, withCaster, fullCount);
   }

   static long notchOf(Collection<BlockPos> cells) {
      int lowX = Integer.MAX_VALUE;
      int lowZ = Integer.MAX_VALUE;
      int highX = Integer.MIN_VALUE;
      int highZ = Integer.MIN_VALUE;
      long own = 0L;

      for (BlockPos cell : cells) {
         lowX = Math.min(lowX, cell.getX());
         lowZ = Math.min(lowZ, cell.getZ());
         highX = Math.max(highX, cell.getX());
         highZ = Math.max(highZ, cell.getZ());
         int slot = Snapshot.cellIndex(cell.getX(), cell.getZ());
         if (slot >= 0) {
            own |= 1L << slot;
         }
      }

      long notch = 0L;

      for (int x = lowX; x <= highX; x += 32) {
         for (int z = lowZ; z <= highZ; z += 32) {
            int slot = Snapshot.cellIndex(x, z);
            if (slot >= 0 && (own >>> slot & 1L) == 0L) {
               notch |= 1L << slot;
            }
         }
      }

      return notch;
   }

   static Set<Long> keepFor(Room room) {
      Set<Long> keep = new HashSet();

      for (BlockPos cell : room.cells()) {
         for (int side = 0; side < 4; side++) {
            keep.add(RoomConnections.face(cell, side).asLong());
         }
      }

      if (room.located()) {
         for (NavPoint point : NavPoints.active(room)) {
            BlockPos at = point.world(room);
            if (at != null) {
               keep.add(at.asLong());
               keep.add(at.below().asLong());
            }
         }
      }

      return keep;
   }

   static boolean doorShutIn(BlockView view, BlockPos doorway) {
      int id = view.stateIdAt(doorway.getX(), 69, doorway.getZ());
      return id != -1 && !Etherwarps.classification().passable(id);
   }

   static BlockPos farCellOf(BlockPos cell, BlockPos doorway) {
      return new BlockPos(cell.getX() + (doorway.getX() - cell.getX()) * 2, 0, cell.getZ() + (doorway.getZ() - cell.getZ()) * 2);
   }

   static Set<BlockPos> doorBlocksOf(BlockPos doorway, boolean alongX) {
      Set<BlockPos> blocks = new HashSet();
      int half = 1;

      for (int along = -half; along <= half; along++) {
         for (int across = -1; across <= 1; across++) {
            for (int up = 1; up <= 4; up++) {
               blocks.add(new BlockPos(doorway.getX() + (alongX ? along : across), 68 + up, doorway.getZ() + (alongX ? across : along)));
            }
         }
      }

      return blocks;
   }

   static DoorSide doorSide(Nodes room, BlockPos cell, int side, Link link) {
      BlockPos doorway = RoomConnections.doorwayOf(cell, side);
      boolean alongX = doorway.getX() != cell.getX();
      Set<BlockPos> door = doorShutIn(room.slab, doorway) ? doorBlocksOf(doorway, alongX) : Set.of();
      BlockView open = new Overlay(room.slab, door);
      Vec3[] probes = probesOf(doorway, alongX);
      BlockPos entry = RoomConnections.face(farCellOf(cell, doorway), side ^ 1);
      long[] sources = new long[room.words];
      List<Integer> list = new ArrayList();
      List<Byte> entryFaces = new ArrayList();

      for (int node = 0; node < room.count; node++) {
         double dx = room.x[node] - doorway.getX();
         double dz = room.z[node] - doorway.getZ();
         if (!(dx * dx + dz * dz > 1600.0)) {
            Vec3 eye = room.eye(node);
            if (seesThrough(open, eye, probes)) {
               sources[node >>> 6] = sources[node >>> 6] | 1L << node;
               list.add(node);
               entryFaces.add((byte)robustFace(open, eye, entry, -1, KNOWN_EYES));
            }
         }
      }

      int[] sourceList = new int[list.size()];
      int[] compact = new int[room.count];
      Arrays.fill(compact, -1);
      byte[] entryFace = new byte[list.size()];

      for (int i = 0; i < sourceList.length; i++) {
         sourceList[i] = (Integer)list.get(i);
         compact[list.get(i)] = i;
         entryFace[i] = (Byte)entryFaces.get(i);
      }

      List<BlockPos> tiles = new ArrayList();
      List<int[]> reach = new ArrayList();
      List<byte[]> faces = new ArrayList();
      doorwayOpenings(room, doorway, alongX, open, sourceList, tiles, reach, faces);
      return new DoorSide(
         room,
         cell,
         side,
         link,
         sources,
         sourceList,
         compact,
         entryFace,
         (BlockPos[])tiles.toArray(BlockPos[]::new),
         (int[][])reach.toArray(int[][]::new),
         (byte[][])faces.toArray(byte[][]::new)
      );
   }

   private static void doorwayOpenings(
      Nodes room, BlockPos doorway, boolean alongX, BlockView open, int[] sourceList, List<BlockPos> tiles, List<int[]> reach, List<byte[]> faces
   ) {
      int half = 1;
      Etherwarps$Classification classes = Etherwarps.classification();

      for (int along = -half; along <= half; along++) {
         for (int across = -1; across <= 1; across++) {
            BlockPos tile = new BlockPos(doorway.getX() + (alongX ? along : across), 68, doorway.getZ() + (alongX ? across : along));
            if (!classes.passable(open.stateIdAt(tile.getX(), tile.getY(), tile.getZ()))
               && classes.passable(open.stateIdAt(tile.getX(), tile.getY() + 1, tile.getZ()))
               && classes.passable(open.stateIdAt(tile.getX(), tile.getY() + 2, tile.getZ()))) {
               Vec3 eye = EtherGeometry.eyeOn(open, tile);
               int[] nodes = new int[sourceList.length];
               byte[] tileFaces = new byte[sourceList.length];
               int n = 0;

               for (int node : sourceList) {
                  BlockPos landing = room.pos(node);
                  if (!landing.equals(tile)
                     && !(eye.distanceToSqr(landing.getX() + 0.5, landing.getY() + 1, landing.getZ() + 0.5) > 3721.0)
                     && mightLand(open, eye, landing, -1)) {
                     int face = robustFace(open, eye, landing, -1, KNOWN_EYES);
                     if (face >= 0) {
                        nodes[n] = node;
                        tileFaces[n] = (byte)face;
                        n++;
                     }
                  }
               }

               tiles.add(tile);
               reach.add(Arrays.copyOf(nodes, n));
               faces.add(Arrays.copyOf(tileFaces, n));
            }
         }
      }
   }

   static int robustFace(BlockView view, Vec3 settledEye, BlockPos target, int first, double[] band) {
      double low = band[0];
      double high = band[0];

      for (double lift : band) {
         low = Math.min(low, lift);
         high = Math.max(high, lift);
      }

      double dx = target.getX() + 0.5 - settledEye.x;
      double dy = target.getY() + 0.5 - settledEye.y;
      double dz = target.getZ() + 0.5 - settledEye.z;
      double across = Math.sqrt(dx * dx + dz * dz);
      double over = settledEye.y - (target.getY() + 1);
      boolean topHopeless = over > 0.05 && across * (high - low) / over > 1.0;
      if (first >= 0 && worthTrying(view, first, settledEye, target, topHopeless) && robust(view, settledEye, target, first, band)) {
         return first;
      } else {
         int octant = (dx < 0.0 ? 1 : 0) | (dy < 0.0 ? 2 : 0) | (dz < 0.0 ? 4 : 0);

         for (int face : NEAREST_BY_OCTANT[octant]) {
            if (face != first && worthTrying(view, face, settledEye, target, topHopeless) && robust(view, settledEye, target, face, band)) {
               return face;
            }
         }

         return -1;
      }
   }

   private static boolean worthTrying(BlockView view, int face, Vec3 eye, BlockPos target, boolean topHopeless) {
      int axis = FACE_AXIS[face];
      boolean high = FACE_HIGH[face];
      if (axis == 1) {
         return !high ? eye.y < target.getY() : !topHopeless && eye.y > target.getY() + 1;
      } else {
         double eyeAt = axis == 0 ? eye.x : eye.z;
         int blockAt = axis == 0 ? target.getX() : target.getZ();
         if (high ? !(eyeAt <= blockAt + 1) : !(eyeAt >= blockAt)) {
            int nx = target.getX() + (axis == 0 ? (high ? 1 : -1) : 0);
            int nz = target.getZ() + (axis == 2 ? (high ? 1 : -1) : 0);
            int ny = target.getY() + (int)Math.floor(EtherGeometry.faceY(face));
            return Etherwarps.classification().passable(view.stateIdAt(nx, ny, nz));
         } else {
            return false;
         }
      }
   }

   static boolean robust(BlockView view, Vec3 settledEye, BlockPos target, int face, double[] band) {
      Aim aim = Etherwarps.aimAtPoint(settledEye, facePoint(target, face));
      Vec3 far = Etherwarps.look(aim.yaw(), aim.pitch()).scale(61.0);
      double across = Math.sqrt(far.x * far.x + far.z * far.z);
      Vec3 side = across < 1.0E-9 ? Vec3.ZERO : new Vec3(-far.z / across * 0.03, 0.0, far.x / across * 0.03);

      for (double lift : band) {
         Vec3 eye = settledEye.add(0.0, lift, 0.0);
         if (!stops(view, eye, far, target) || !stops(view, eye.add(side), far, target) || !stops(view, eye.subtract(side), far, target)) {
            return false;
         }
      }

      return true;
   }

   static boolean mightLand(BlockView view, Vec3 eye, BlockPos target, int first) {
      if (first >= 0 && worthTrying(view, first, eye, target, false) && landsOnce(view, eye, target, first)) {
         return true;
      } else {
         double dx = target.getX() + 0.5 - eye.x;
         double dy = target.getY() + 0.5 - eye.y;
         double dz = target.getZ() + 0.5 - eye.z;
         int octant = (dx < 0.0 ? 1 : 0) | (dy < 0.0 ? 2 : 0) | (dz < 0.0 ? 4 : 0);

         for (int face : NEAREST_BY_OCTANT[octant]) {
            if (face != first && worthTrying(view, face, eye, target, false) && landsOnce(view, eye, target, face)) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean landsOnce(BlockView view, Vec3 eye, BlockPos target, int face) {
      Aim aim = Etherwarps.aimAtPoint(eye, facePoint(target, face));
      return stops(view, eye, Etherwarps.look(aim.yaw(), aim.pitch()).scale(61.0), target);
   }

   private static boolean stops(BlockView view, Vec3 eye, Vec3 far, BlockPos target) {
      return target.equals(EtherRay.trace(view, eye, eye.add(far)).stoppedAt());
   }

   public static Vec3 facePoint(BlockPos target, int face) {
      return new Vec3(target.getX() + EtherGeometry.faceX(face), target.getY() + EtherGeometry.faceY(face), target.getZ() + EtherGeometry.faceZ(face));
   }

   public static BlockGetter getter(BlockView view) {
      return new 1(view);
   }

   static WorldSlab union(Nodes a, Nodes b, Set<BlockPos> air) {
      WorldSlab first = a.slab;
      WorldSlab second = b.slab;
      int minX = Math.min(first.minX(), second.minX());
      int minY = Math.min(first.minY(), second.minY());
      int minZ = Math.min(first.minZ(), second.minZ());
      int maxX = Math.max(first.minX() + first.sizeX(), second.minX() + second.sizeX()) - 1;
      int maxY = Math.max(first.minY() + first.sizeY(), second.minY() + second.sizeY()) - 1;
      int maxZ = Math.max(first.minZ() + first.sizeZ(), second.minZ() + second.sizeZ()) - 1;
      int sizeX = maxX - minX + 1;
      int sizeY = maxY - minY + 1;
      int sizeZ = maxZ - minZ + 1;
      int[] ids = new int[sizeX * sizeY * sizeZ];
      int bedrock = Block.getId(Blocks.BEDROCK.defaultBlockState());
      Overlay aFirst = new Overlay(first, second, air);
      Overlay bFirst = new Overlay(second, first, air);
      Set<BlockPos> bCells = new HashSet(b.room.cells());

      for (int pz = 0; pz < sizeZ; pz++) {
         for (int px = 0; px < sizeX; px++) {
            BlockPos cell = DungeonScanner.cellCentre(minX + px, minZ + pz);
            Overlay both = !bCells.contains(cell) && a.coversSlot(Snapshot.cellIndex(cell.getX(), cell.getZ())) ? aFirst : bFirst;

            for (int py = 0; py < sizeY; py++) {
               int id = both.stateIdAt(minX + px, minY + py, minZ + pz);
               ids[px + py * sizeX + pz * sizeX * sizeY] = id == -1 ? bedrock : id;
            }
         }
      }

      return WorldSlab.of(ids, minX, minY, minZ, sizeX, sizeY, sizeZ);
   }

   static Stitched stitch(DoorSide a, DoorSide b) {
      long started = System.nanoTime();
      boolean bOwnsTile = b.room.room.cells().contains(DungeonScanner.cellCentre(a.doorway.getX(), a.doorway.getZ()));
      Set<BlockPos> door = a.assumedAir(bOwnsTile ? new Overlay(b.room.slab, a.room.slab, Set.of()) : new Overlay(a.room.slab, b.room.slab, Set.of()));
      WorldSlab joined = union(a.room, b.room, door);
      List<BlockPos> nodes = new ArrayList(a.sourceList.length + b.sourceList.length);

      for (int s : a.sourceList) {
         nodes.add(a.room.pos(s));
      }

      for (int s : b.sourceList) {
         nodes.add(b.room.pos(s));
      }

      EdgeCast$Prepared caster = EdgeCast.prepare(joined, nodes, Set.of(), 0);
      int[] cast = new int[1];
      int[][] ab = castThrough(a, b, caster, joined, 0, a.sourceList.length, cast);
      int[][] ba = castThrough(b, a, caster, joined, a.sourceList.length, 0, cast);
      int edgesAB = 0;

      for (int[] row : ab) {
         edgesAB += row.length;
      }

      int edgesBA = 0;

      for (int[] row : ba) {
         edgesBA += row.length;
      }

      a.stitched(b, ab);
      b.stitched(a, ba);
      return new Stitched(edgesAB, edgesBA, cast[0], (System.nanoTime() - started) / 1000000L);
   }

   private static int[][] castThrough(DoorSide from, DoorSide to, EdgeCast$Prepared caster, BlockView joined, int fromBase, int toBase, int[] cast) {
      boolean alongX = from.alongX();
      double plane = (alongX ? from.doorway.getX() : from.doorway.getZ()) + 0.5;
      double centreAcross = (alongX ? from.doorway.getZ() : from.doorway.getX()) + 0.5;
      boolean wide = from.link == Link.CONNECTED;
      double halfAcross = wide ? 32.0 : 2.25;
      double lowY = wide ? -1000.0 : 68.25;
      double highY = wide ? 1000.0 : 73.75;
      int[][] out = new int[from.sourceList.length][];
      int[] found = new int[64];

      for (int i = 0; i < from.sourceList.length; i++) {
         int s = from.sourceList[i];
         Vec3 eye = from.room.eye(s);
         int count = 0;

         for (int j = 0; j < to.sourceList.length; j++) {
            int t = to.sourceList[j];
            double dx = to.room.x[t] + 0.5 - eye.x;
            double dy = to.room.y[t] + 0.5 - eye.y;
            double dz = to.room.z[t] + 0.5 - eye.z;
            if (!(dx * dx + dy * dy + dz * dz > 3721.0)) {
               double along = alongX ? eye.x : eye.z;
               double delta = alongX ? dx : dz;
               if (!(Math.abs(delta) < 1.0E-6)) {
                  double at = (plane - along) / delta;
                  if (!(at <= 0.0) && !(at >= 1.0)) {
                     double crossY = eye.y + dy * at;
                     double crossAcross = alongX ? eye.z + dz * at : eye.x + dx * at;
                     if (!(Math.abs(crossAcross - centreAcross) > halfAcross) && !(crossY < lowY) && !(crossY > highY)) {
                        cast[0]++;
                        int[][] edge = caster.edge(fromBase + i, toBase + j);
                        if (edge[0].length != 0 && edge[2][0] == 0) {
                           int face = robustFace(joined, eye, to.room.pos(t), edge[1][0], KNOWN_EYES);
                           if (face >= 0) {
                              if (count == found.length) {
                                 found = Arrays.copyOf(found, count * 2);
                              }

                              found[count++] = pack(face, id(to.room.index, t));
                           }
                        }
                     }
                  }
               }
            }
         }

         out[i] = Arrays.copyOf(found, count);
      }

      return out;
   }

   private static Runnable onGraph(Runnable job) {
      return () -> GRAPH.submit(job).join();
   }

   public static void invalidate() {
      synchronized (LOCK) {
         generation++;
         reach = null;
         reachFor = 0L;
         catalogued.clear();
         rooms.clear();
         byName.clear();
         pending.clear();
         building.clear();
         doorJobs.clear();
         stitching.clear();
         stitched.clear();
         doorwaysCast = 0;
         crossings = 0;
         warmedFor = -1;
      }
   }

   public static boolean building() {
      return inFlight.get() > 0;
   }

   public static Snapshot snapshot() {
      Snapshot snapshot;
      synchronized (LOCK) {
         snapshot = new Snapshot(List.copyOf(rooms));
      }

      long key = FloorReach.keyOf(snapshot.rooms);
      FloorReach known = reach;
      if (known != null && known.key == key) {
         snapshot.reach = known;
      } else if (reachFor != key) {
         reachFor = key;
         List<Nodes> over = snapshot.rooms;
         int builtFor = generation;
         BUILDER.execute(onGraph(() -> {
            FloorReach built = FloorReach.build(over);
            synchronized (LOCK) {
               if (generation != builtFor) {
                  return;
               }

               reach = built;
            }

            if (warmedFor != builtFor) {
               warmedFor = builtFor;
               warm(over, built);
            }
         }));
      }

      return snapshot;
   }

   private static void warm(List<Nodes> rooms, FloorReach built) {
      if (rooms.size() >= 2) {
         long started = System.nanoTime();
         Snapshot over = new Snapshot(rooms);
         over.reach = built;
         Set<Long> open = new HashSet();

         for (Nodes room : rooms) {
            for (DoorSide door : room.doors) {
               open.add(door.doorwayKey);
            }
         }

         Random random = new Random(rooms.size());
         int found = 0;

         for (int i = 0; i < 300; i++) {
            Nodes from = (Nodes)rooms.get(random.nextInt(rooms.size()));
            Nodes to = (Nodes)rooms.get(random.nextInt(rooms.size()));
            if (from.count != 0 && to.count != 0) {
               int node = random.nextInt(from.count);
               BlockPos standing = from.pos(node);
               Vec3 eye = from.eye(node);
               if ((i & 1) == 1) {
                  standing = standing.east();
                  eye = eye.add(1.0, 0.0, 0.0);
               }

               WarpRoute$Goal goal = (WarpRoute$Goal)(i % 3 == 0
                  ? new WarpRoute$Goal.Block(to.pos(random.nextInt(to.count)))
                  : new WarpRoute$Goal.RoomNamed(to.name, List.copyOf(to.room.cells())));

               try {
                  if (WarpRoute.plan(over, new Request(standing, eye, goal, open)).found()) {
                     found++;
                  }
               } catch (RuntimeException var16) {
                  Logger.error("dungeon graph: warming the router threw " + var16);
                  return;
               }
            }
         }

         Logger.info(
            "dungeon graph: router warmed on " + rooms.size() + " room(s), " + found + " of 300 plans found, ms=" + (System.nanoTime() - started) / 1000000L
         );
      }
   }

   public static boolean has(Room room) {
      if (room == null) {
         return false;
      } else {
         synchronized (LOCK) {
            return byName.containsKey(room.data().name());
         }
      }
   }

   public static boolean stitched(BlockPos doorway) {
      synchronized (LOCK) {
         return stitched.contains(key(doorway.getX(), doorway.getZ()));
      }
   }

   public static String status() {
      synchronized (LOCK) {
         int landings = 0;
         int full = 0;
         int doors = 0;

         for (Nodes room : rooms) {
            landings += room.count;
            full += room.fullCount;
            doors += room.doors.size();
         }

         StringBuilder loading = new StringBuilder();

         for (Pending job : pending.values()) {
            loading.append(loading.length() == 0 ? ", loading " : ", ").append(job.room.data().name());
            if (job.waitingOn != null) {
               loading.append(" (waiting on ").append(job.waitingOn).append(')');
            }
         }

         return rooms.size()
            + " room(s), "
            + landings
            + " of "
            + full
            + " landings kept, "
            + doors
            + " doorway side(s), "
            + doorwaysCast
            + " doorway(s) cast with "
            + crossings
            + " crossing(s)"
            + loading
            + (inFlight.get() == 0 ? "" : ", " + inFlight.get() + " job(s) building");
      }
   }

   public static boolean stalled(Room room) {
      if (room == null) {
         return false;
      } else {
         synchronized (LOCK) {
            Pending job = (Pending)pending.get(room.data().name());
            return job != null && job.waitingOn != null && System.currentTimeMillis() - job.refusedSince >= 2000L;
         }
      }
   }

   public static boolean coming(Room room) {
      if (room == null) {
         return false;
      } else {
         String name = room.data().name();
         synchronized (LOCK) {
            Pending job = (Pending)pending.get(name);
            return building.contains(name) || job != null && job.waitingOn == null;
         }
      }
   }

   public static void tick(ClientLevel level) {
      if (level != null) {
         if (!building()) {
            long key;
            synchronized (LOCK) {
               key = rooms.isEmpty() ? reachFor : FloorReach.keyOf(rooms);
            }

            if (key != reachFor) {
               snapshot();
            }
         }

         List<Room> waiting = new ArrayList();

         for (Room room : DungeonMap.rooms()) {
            String name = room.data().name();
            Pending job;
            synchronized (LOCK) {
               if (byName.containsKey(name) || building.contains(name)) {
                  continue;
               }

               job = (Pending)pending.get(name);
            }

            if (job == null) {
               boolean whole = room.cells().size() == room.data().shape().cells();
               if (whole && !waitingForPlacement(room)) {
                  waiting.add(room);
               }
            } else if (job.parsed && job.retryIn-- <= 0) {
               copyAndBuild(level, job);
            }
         }

         startNext(waiting);
         doorSides();
         stitchDoorways();
      }
   }

   public static void want(Collection<String> names) {
      wanted = List.copyOf(new LinkedHashSet(names));
      synchronized (LOCK) {
         long now = System.currentTimeMillis();

         for (Pending job : pending.values()) {
            if (job.waitingOn != null && wanted.contains(job.room.data().name())) {
               job.retryIn = 0;
               job.refusedSince = now;
            }
         }
      }
   }

   private static void startNext(List<Room> waiting) {
      if (!waiting.isEmpty()) {
         int inPipeline;
         synchronized (LOCK) {
            inPipeline = building.size();

            for (Pending job : pending.values()) {
               if (job.waitingOn == null) {
                  inPipeline++;
               }
            }
         }

         if (inPipeline < PIPELINE) {
            LocalPlayer self = Minecraft.getInstance().player;
            List<String> first = wanted;
            waiting.sort(Comparator.comparingInt(roomx -> {
               int along = first.indexOf(roomx.data().name());
               return along < 0 ? Integer.MAX_VALUE : along;
            }).thenComparingLong(roomx -> self == null ? 0L : distanceSquared(roomx, self.getX(), self.getZ())));

            for (Room room : waiting) {
               if (inPipeline >= PIPELINE) {
                  return;
               }

               synchronized (LOCK) {
                  String name = room.data().name();
                  if (pending.containsKey(name) || rooms.size() + pending.size() >= 64) {
                     continue;
                  }

                  Pending jobx = new Pending(room);
                  pending.put(name, jobx);
                  parse(jobx);
               }

               inPipeline++;
            }
         }
      }
   }

   private static long distanceSquared(Room room, double x, double z) {
      long best = Long.MAX_VALUE;

      for (BlockPos cell : room.cells()) {
         double dx = cell.getX() - x;
         double dz = cell.getZ() - z;
         best = Math.min(best, (long)(dx * dx + dz * dz));
      }

      return best;
   }

   private static boolean waitingForPlacement(Room room) {
      if (room.located()) {
         return false;
      } else {
         String name = room.data().name();
         Boolean known;
         synchronized (LOCK) {
            known = (Boolean)catalogued.get(name);
         }

         if (known == null) {
            known = LandingCatalog.has(room);
            synchronized (LOCK) {
               catalogued.put(name, known);
            }
         }

         return known;
      }
   }

   private static void parse(Pending job) {
      inFlight.incrementAndGet();
      READER.execute(() -> {
         Placed placed;
         try {
            placed = LandingCatalog.place(job.room);
         } catch (RuntimeException var9) {
            Logger.error("dungeon graph: could not read the file for " + job.room.data().name() + ", casting it live: " + var9);
            placed = null;
         }

         try {
            synchronized (LOCK) {
               job.placed = placed != null && placed.count() > 0 ? placed : null;
               int[] heights = heights(job.placed);
               job.lowY = heights[0];
               job.highY = heights[1];
               job.parsed = true;
            }
         } finally {
            inFlight.decrementAndGet();
         }
      });
   }

   static int[] heights(Placed placed) {
      return placed != null && placed.count() > 0 ? new int[]{Math.min(placed.lowestY(), 68) - 2, Math.max(placed.highestY(), 72) + 4} : new int[]{63, 86};
   }

   static WorldSlab copyFor(BlockGetter level, Room room, RoomGraphs$Bounds footprint, int lowY, int highY) {
      return WorldSlab.copyRoom(
         level,
         footprint.lowX() - 3,
         lowY,
         footprint.lowZ() - 3,
         footprint.highX() + 3,
         highY,
         footprint.highZ() + 3,
         room.cells(),
         footprint.lowX(),
         footprint.lowZ(),
         footprint.highX(),
         footprint.highZ()
      );
   }

   static Nodes buildRoom(Room room, int index, Placed placed, WorldSlab slab, RoomGraphs$Bounds footprint, Set<Long> keep) {
      if (placed == null) {
         return buildLive(room, index, slab, footprint, keep);
      } else {
         Set<Long> listed = LandingKeep.of(room);
         Set<Long> keepHere = listed != null && !listed.isEmpty() ? either(keep, listed) : keep;
         long t0 = System.nanoTime();
         Nodes fromFile = build(room, index, placed.nodeX(), placed.nodeY(), placed.nodeZ(), node -> placed.rows()[node], slab, keepHere, true, true);
         long t1 = System.nanoTime();
         int[] sampled = sampleAgainstCopy(fromFile);
         long t2 = System.nanoTime();
         if (sampled[1] > 0 && sampled[0] > sampled[1] * 30 / 1000) {
            Logger.info(
               "dungeon graph: "
                  + room.data().name()
                  + "'s file is not this dungeon's copy of it: "
                  + sampled[0]
                  + " of "
                  + sampled[1]
                  + " warps cast live from 16 of its landings are missing from the file; casting the room live"
            );
            Nodes live = buildLive(room, index, slab, footprint, keep);
            live.diverged = true;
            return live;
         } else {
            fromFile.doors = castDoorSides(fromFile);
            long t3 = System.nanoTime();
            Set<Long> ways = listed != null ? Set.of() : waysTheThinningCut(fromFile, placed);
            if (!ways.isEmpty()) {
               Set<Long> more = either(keepHere, ways);
               Logger.info(
                  "dungeon graph: "
                     + room.data().name()
                     + " keeps "
                     + ways.size()
                     + " landing(s) the thinning had cut the only way in or out through; built again"
               );
               fromFile = build(room, index, placed.nodeX(), placed.nodeY(), placed.nodeZ(), node -> placed.rows()[node], slab, more, true, true);
               sampled = sampleAgainstCopy(fromFile);
               fromFile.doors = castDoorSides(fromFile);
            }

            long t4 = System.nanoTime();
            fromFile.repaired = sampled[0] + repairPockets(fromFile);
            long t5 = System.nanoTime();
            fromFile.stages = String.format(
               Locale.ROOT,
               " (nodes %d, sample %d, door sides %d, ways %d, pockets %d)",
               (t1 - t0) / 1000000L,
               (t2 - t1) / 1000000L,
               (t3 - t2) / 1000000L,
               (t4 - t3) / 1000000L,
               (t5 - t4) / 1000000L
            );
            return fromFile;
         }
      }
   }

   private static Set<Long> either(Set<Long> a, Set<Long> b) {
      return new 2(a, b);
   }

   static Set<Long> waysTheThinningCut(Nodes kept, Placed placed) {
      int n = placed.count();
      if (n != 0 && !kept.doors.isEmpty()) {
         int[] px = placed.nodeX();
         int[] py = placed.nodeY();
         int[] pz = placed.nodeZ();
         int[] keptOf = new int[n];

         for (int i = 0; i < n; i++) {
            keptOf[i] = kept.nodeAt(px[i], py[i], pz[i]);
         }

         int[] outStart = new int[n + 1];
         int[] inStart = new int[n + 1];

         for (int i = 0; i < n; i++) {
            int[][] row = placed.rows()[i];

            for (int e = 0; e < row[0].length; e++) {
               if (row[2][e] == 0 && row[0][e] != i) {
                  outStart[i + 1]++;
                  inStart[row[0][e] + 1]++;
               }
            }
         }

         for (int i = 0; i < n; i++) {
            outStart[i + 1] = outStart[i + 1] + outStart[i];
            inStart[i + 1] = inStart[i + 1] + inStart[i];
         }

         int[] onward = new int[outStart[n]];
         int[] into = new int[inStart[n]];
         int[] fillOut = Arrays.copyOf(outStart, n);
         int[] fillIn = Arrays.copyOf(inStart, n);

         for (int i = 0; i < n; i++) {
            int[][] row = placed.rows()[i];

            for (int ex = 0; ex < row[0].length; ex++) {
               int to = row[0][ex];
               if (row[2][ex] == 0 && to != i) {
                  onward[fillOut[i]++] = to;
                  into[fillIn[to]++] = i;
               }
            }
         }

         Vec3[] eyes = new Vec3[n];

         for (int i = 0; i < n; i++) {
            eyes[i] = EtherGeometry.eyeOn(kept.slab, px[i], py[i], pz[i]);
         }

         Set<Long> ways = new HashSet();
         int[] queue = new int[n];
         int[] toward = new int[n];
         int[] back = new int[n];

         for (DoorSide door : kept.doors) {
            boolean alongX = door.doorway.getX() != door.cell.getX();
            BlockView open = new Overlay(kept.slab, doorShutIn(kept.slab, door.doorway) ? doorBlocksOf(door.doorway, alongX) : Set.of());
            Vec3[] probes = probesOf(door.doorway, alongX);
            boolean[] exit = new boolean[n];

            for (int i = 0; i < n; i++) {
               double dx = px[i] - door.doorway.getX();
               double dz = pz[i] - door.doorway.getZ();
               exit[i] = dx * dx + dz * dz <= 1600.0 && seesThrough(open, eyes[i], probes);
            }

            long[] outKept = (long[])door.sources.clone();
            settle(kept.rows, outKept, kept.count);
            long[] inKept = reachedFrom(kept.rows, door.sources, kept.count);
            boolean[] outSeed = (boolean[])exit.clone();
            boolean[] inSeed = (boolean[])exit.clone();

            for (int i = 0; i < n; i++) {
               int k = keptOf[i];
               if (k >= 0) {
                  outSeed[i] |= (outKept[k >>> 6] & 1L << k) != 0L;
                  inSeed[i] |= (inKept[k >>> 6] & 1L << k) != 0L;
               }
            }

            boolean[] outFull = grow(outSeed, inStart, into, queue, toward, n, kept.slab, eyes, px, py, pz, true);
            boolean[] inFull = grow(inSeed, outStart, onward, queue, back, n, kept.slab, eyes, px, py, pz, false);

            for (int ix = 0; ix < n; ix++) {
               int k = keptOf[ix];
               if (k >= 0) {
                  if (outFull[ix] && (outKept[k >>> 6] & 1L << k) == 0L) {
                     keepWay(ix, toward, exit, px, py, pz, ways);
                  }

                  if (inFull[ix] && (inKept[k >>> 6] & 1L << k) == 0L) {
                     keepWay(ix, back, exit, px, py, pz, ways);
                  }
               } else {
                  if (outFull[ix] && !servedBeside(kept, px[ix], py[ix], pz[ix], outKept)) {
                     ways.add(BlockPos.asLong(px[ix], py[ix], pz[ix]));
                     keepWay(ix, toward, exit, px, py, pz, ways);
                  }

                  if (inFull[ix] && !servedBeside(kept, px[ix], py[ix], pz[ix], inKept)) {
                     ways.add(BlockPos.asLong(px[ix], py[ix], pz[ix]));
                     keepWay(ix, back, exit, px, py, pz, ways);
                  }
               }
            }
         }

         ways.removeIf(pos -> kept.nodeAt(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos)) >= 0);
         return ways;
      } else {
         return Set.of();
      }
   }

   private static boolean[] grow(
      boolean[] seeds, int[] start, int[] next, int[] queue, int[] via, int n, WorldSlab slab, Vec3[] eyes, int[] px, int[] py, int[] pz, boolean backwards
   ) {
      boolean[] seen = (boolean[])seeds.clone();
      Arrays.fill(via, -1);
      int head = 0;
      int tail = 0;

      for (int i = 0; i < n; i++) {
         if (seen[i]) {
            queue[tail++] = i;
         }
      }

      while (head < tail) {
         int at = queue[head++];

         for (int p = start[at]; p < start[at + 1]; p++) {
            int other = next[p];
            if (!seen[other]) {
               int from = backwards ? other : at;
               int to = backwards ? at : other;
               if (robustFace(slab, eyes[from], new BlockPos(px[to], py[to], pz[to]), -1, KNOWN_EYES) >= 0) {
                  seen[other] = true;
                  via[other] = at;
                  queue[tail++] = other;
               }
            }
         }
      }

      return seen;
   }

   private static long[] reachedFrom(long[][] rows, long[] seeds, int count) {
      long[] reached = (long[])seeds.clone();
      boolean grew = true;

      while (grew) {
         grew = false;

         for (int k = 0; k < count; k++) {
            if ((reached[k >>> 6] & 1L << k) != 0L) {
               long[] row = rows[k];

               for (int w = 0; w < row.length; w++) {
                  long more = row[w] & ~reached[w];
                  if (more != 0L) {
                     reached[w] |= more;
                     grew = true;
                  }
               }
            }
         }
      }

      return reached;
   }

   private static void keepWay(int from, int[] via, boolean[] exit, int[] px, int[] py, int[] pz, Set<Long> ways) {
      for (int at = via[from]; at >= 0; at = via[at]) {
         ways.add(BlockPos.asLong(px[at], py[at], pz[at]));
      }
   }

   private static boolean servedBeside(Nodes kept, int x, int y, int z, long[] served) {
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
               int k = kept.nodeAt(x + dx, y + dy, z + dz);
               if (k >= 0 && (served[k >>> 6] & 1L << k) != 0L) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   static Vec3[] probesOf(BlockPos doorway, boolean alongX) {
      double midY = 71.0;
      Vec3[] probes = new Vec3[3];

      for (int across = -1; across <= 1; across++) {
         probes[across + 1] = new Vec3(doorway.getX() + 0.5 + (alongX ? 0 : across), midY, doorway.getZ() + 0.5 + (alongX ? across : 0));
      }

      return probes;
   }

   static boolean seesThrough(BlockView open, Vec3 eye, Vec3[] probes) {
      for (Vec3 probe : probes) {
         Cast cast = EtherRay.trace(open, eye, probe);
         if (!cast.landed() && cast.stoppedAt() != null && cast.stoppedAt().equals(BlockPos.containing(probe.x, probe.y, probe.z))) {
            return true;
         }
      }

      return false;
   }

   private static Nodes buildLive(Room room, int index, WorldSlab slab, RoomGraphs$Bounds footprint, Set<Long> keep) {
      List<BlockPos> nodes = EtherNodes.find(
         slab, footprint.lowX(), slab.minY() + 2, footprint.lowZ(), footprint.highX(), slab.minY() + slab.sizeY() - 4, footprint.highZ(), false
      );
      List<BlockPos> kept = thin(room, nodes, keep);
      EtherGraph graph = EtherGraphBuilder.lazy(slab, kept, Set.of(), 0);
      graph.fill();
      return build(room, index, graph, slab, keep, true, nodes.size());
   }

   static int[] sampleAgainstCopy(Nodes nodes) {
      if (nodes.caster != null && nodes.count != 0) {
         int lacked = 0;
         int cast = 0;
         int step = Math.max(1, nodes.count / 16);

         for (int k = step / 2; k < nodes.count; k += step) {
            int[][] row = nodes.caster.row(k);
            Vec3 eye = nodes.eye(k);

            for (int e = 0; e < row[0].length; e++) {
               int t = row[0][e];
               if (row[2][e] == 0 && t != k) {
                  BlockPos target = nodes.pos(t);
                  boolean had = nodes.warps(k, t);
                  if (had) {
                     cast++;
                  } else {
                     int face = robustFace(nodes.slab, eye, target, row[1][e], KNOWN_EYES);
                     if (face >= 0) {
                        cast++;
                        lacked++;
                        addWarp(nodes.rows, nodes.strict, nodes.faces, k, t, face, robust(nodes.slab, eye, target, face, EYE_BAND));
                     }
                  }
               }
            }
         }

         return new int[]{lacked, cast};
      } else {
         return new int[]{0, 0};
      }
   }

   static List<DoorSide> castDoorSides(Nodes room) {
      List<DoorSide> doors = new ArrayList();

      for (BlockPos cell : room.room.cells()) {
         for (int side = 0; side < 4; side++) {
            Link link = RoomConnections.link(cell, side);
            if ((link == Link.DOOR || link == Link.CONNECTED) && !room.room.cells().contains(farCellOf(cell, RoomConnections.doorwayOf(cell, side)))) {
               doors.add(doorSide(room, cell, side, link));
            }
         }
      }

      return List.copyOf(doors);
   }

   static Snapshot assemble(BlockGetter level, List<Room> placedRooms) {
      List<Nodes> built = new ArrayList();

      for (Room room : placedRooms) {
         if (room.cells().size() == room.data().shape().cells()) {
            Placed placed = room.located() ? LandingCatalog.place(room) : null;
            if (placed != null && placed.count() == 0) {
               placed = null;
            }

            int[] heights = heights(placed);
            RoomGraphs$Bounds footprint = RoomGraphs$Bounds.of(room, level, true);
            WorldSlab slab = copyFor(level, room, footprint, heights[0], heights[1]);
            built.add(buildRoom(room, built.size(), placed, slab, footprint, keepFor(room)).seal());
         }
      }

      for (Nodes roomx : built) {
         if (roomx.doors.isEmpty()) {
            roomx.doors = castDoorSides(roomx);
         }
      }

      Set<Long> done = new HashSet();

      for (Nodes roomxx : built) {
         for (DoorSide near : roomxx.doors) {
            if (!done.contains(near.doorwayKey)) {
               for (Nodes other : built) {
                  if (other != roomxx && other.room.cells().contains(near.farCell)) {
                     DoorSide far = other.doorAt(near.doorwayKey);
                     if (far != null) {
                        stitch(near, far);
                        done.add(near.doorwayKey);
                     }
                     break;
                  }
               }
            }
         }
      }

      Snapshot snapshot = new Snapshot(built);
      snapshot.reach = FloorReach.build(built);
      return snapshot;
   }

   private static void copyAndBuild(ClientLevel level, Pending job) {
      Room room = job.room;
      String name = room.data().name();
      RoomGraphs$Bounds footprint = RoomGraphs$Bounds.of(room, level, true);
      int lowX = footprint.lowX() - 3;
      int highX = footprint.highX() + 3;
      int lowZ = footprint.lowZ() - 3;
      int highZ = footprint.highZ() + 3;
      Set<Long> short_ = new HashSet();
      String missing = null;

      for (int cx = lowX >> 4; cx <= highX >> 4; cx++) {
         for (int cz = lowZ >> 4; cz <= highZ >> 4; cz++) {
            if (!WorldSlab.chunkLoaded(level, cx << 4, cz << 4) && ChunkCache.get(cx, cz) == null) {
               short_.add(key(cx, cz));
               if (missing == null) {
                  missing = "chunk " + cx + "," + cz + " of x " + lowX + ".." + highX + ", z " + lowZ + ".." + highZ;
               }
            }
         }
      }

      boolean worthIt = PracticeSession.floorPlan() != null || wanted.contains(name);
      if (short_.isEmpty() || worthIt && job.placed != null && room.located() && !noCopy.contains(name)) {
         WorldSlab live = copyFor(level, room, footprint, job.lowY, job.highY);
         if (short_.isEmpty() && !live.complete()) {
            refused(job, "a chunk of x " + lowX + ".." + highX + ", z " + lowZ + ".." + highZ + " that the copy found missing");
         } else {
            int lowY = job.lowY;
            int highY = job.highY;
            List<Room> neighbours = new ArrayList();
            List<Door> doors = new ArrayList();
            Set<BlockPos> own = new HashSet();
            if (!short_.isEmpty()) {
               neighboursAndDoors(level, room, neighbours, doors);

               for (BlockPos cell : room.cells()) {
                  own.add(DungeonScanner.cellCentre(cell.getX(), cell.getZ()));
               }
            }

            synchronized (LOCK) {
               job.waitingOn = null;
            }

            Placed placed = job.placed;
            Set<Long> keep = keepFor(room);
            int builtFor;
            synchronized (LOCK) {
               pending.remove(name);
               building.add(name);
               builtFor = generation;
            }

            inFlight.incrementAndGet();
            GRAPH.execute(
               () -> {
                  try {
                     try {
                        WorldSlab copy = live;
                        if (!short_.isEmpty()) {
                           long started = System.nanoTime();
                           BlockGetter laid = RoomPlacement.placedFloor(room, neighbours, doors);
                           if (laid == null) {
                              synchronized (LOCK) {
                                 noCopy.add(name);
                                 if (generation == builtFor) {
                                    pending.put(name, job);
                                 }
                              }

                              refused(job, "the chunks, having no copy of its own to build from");
                              return;
                           }

                           copy = live.withColumns(
                              laid,
                              (x, z) -> short_.contains(key(x >> 4, z >> 4))
                                 && (
                                    x < footprint.lowX()
                                       || x > footprint.highX()
                                       || z < footprint.lowZ()
                                       || z > footprint.highZ()
                                       || own.contains(DungeonScanner.cellCentre(x, z))
                                 )
                           );
                           Logger.info(
                              "dungeon graph: "
                                 + name
                                 + " built with "
                                 + short_.size()
                                 + " chunk(s) of it from its own copy, copy in "
                                 + (System.nanoTime() - started) / 1000000L
                                 + " ms"
                           );
                        }

                        build(room, placed, copy, footprint, keep, builtFor);
                     } catch (RuntimeException var33) {
                        Logger.error("dungeon graph: could not build " + name + ": " + var33);
                     }
                  } finally {
                     synchronized (LOCK) {
                        if (generation == builtFor) {
                           building.remove(name);
                        }
                     }

                     inFlight.decrementAndGet();
                  }
               }
            );
         }
      } else {
         refused(job, missing);
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void neighboursAndDoors(ClientLevel level, Room room, List<Room> neighbours, List<Door> doors) {
      for (BlockPos cell : room.cells()) {
         for (int side = 0; side < 4; side++) {
            BlockPos doorway = RoomConnections.doorwayOf(cell, side);
            BlockPos next = new BlockPos(2 * doorway.getX() - cell.getX(), 0, 2 * doorway.getZ() - cell.getZ());
            Room there = DungeonMap.roomAtCell(next);
            if (there != null && there != room) {
               if (!neighbours.contains(there)) {
                  neighbours.add(there);
               }

               if (RoomConnections.link(cell, side) == Link.DOOR) {
                  boolean east = doorway.getZ() == cell.getZ();
                  BlockPos west = east ? (cell.getX() < next.getX() ? cell : next) : (cell.getZ() < next.getZ() ? cell : next);

                  DoorKind kind = switch (3.$SwitchMap$com$notmeower$client$etherpath$dungeon$RoomConnections$DoorType[RoomConnections.typeOf(level, doorway)
                     .ordinal()]) {
                     case 1 -> DoorKind.WITHER;
                     case 2 -> DoorKind.BLOOD;
                     default -> DoorKind.OPEN;
                  };
                  doors.add(
                     new Door(Math.floorDiv(west.getX() - RoomPlacement.centre(0), 32), Math.floorDiv(west.getZ() - RoomPlacement.centre(0), 32), east, kind)
                  );
               }
            }
         }
      }
   }

   private static void refused(Pending job, String what) {
      job.retryIn = 20;
      long now = System.currentTimeMillis();
      synchronized (LOCK) {
         if (job.waitingOn == null) {
            job.refusedSince = now;
         }

         job.waitingOn = what;
         if (now - job.lastSaid < 10000L) {
            return;
         }

         job.lastSaid = now;
      }

      Logger.info("dungeon graph: " + job.room.data().name() + " is waiting on " + what);
   }

   private static void build(Room room, Placed placed, WorldSlab slab, RoomGraphs$Bounds footprint, Set<Long> keep, int builtFor) {
      long started = System.nanoTime();
      String name = room.data().name();
      synchronized (LOCK) {
         if (generation != builtFor) {
            return;
         }
      }

      Nodes built = buildRoom(room, -1, placed, slab, footprint, keep).seal();
      synchronized (LOCK) {
         if (generation != builtFor) {
            Logger.info("dungeon graph: " + name + " dropped, the world changed while it was being built");
            return;
         }

         built.index = rooms.size();
         rooms.add(built);
         byName.put(name, built);
      }

      Logger.info(
         "dungeon graph: "
            + name
            + " in, landings="
            + built.count
            + " of "
            + built.fullCount
            + ", "
            + (
               built.fromCatalog
                  ? "from the catalog"
                  : (built.diverged ? "CAST LIVE, its file is not this dungeon's copy of it" : "CAST LIVE, not in the catalog")
            )
            + (built.repaired > 0 ? ", " + built.repaired + " warp(s) the catalog lacked added" : "")
            + ", ms="
            + (System.nanoTime() - started) / 1000000L
            + built.stages
      );
   }

   private static void doorSides() {
      List<Nodes> snapshot;
      synchronized (LOCK) {
         snapshot = new ArrayList(rooms);
      }

      for (Nodes room : snapshot) {
         for (BlockPos cell : room.room.cells()) {
            for (int side = 0; side < 4; side++) {
               Link link = RoomConnections.link(cell, side);
               if (link == Link.DOOR || link == Link.CONNECTED) {
                  BlockPos doorway = RoomConnections.doorwayOf(cell, side);
                  if (!room.room.cells().contains(farCellOf(cell, doorway))) {
                     long doorwayKey = key(doorway.getX(), doorway.getZ());
                     if (room.doorAt(doorwayKey) == null) {
                        String jobKey = room.name + "@" + doorwayKey;
                        int builtFor;
                        synchronized (LOCK) {
                           if (!doorJobs.add(jobKey)) {
                              continue;
                           }

                           builtFor = generation;
                        }

                        int at = side;
                        inFlight.incrementAndGet();
                        BUILDER.execute(
                           onGraph(
                              () -> {
                                 try {
                                    long started = System.nanoTime();
                                    DoorSide built = doorSide(room, cell, at, link);
                                    List<DoorSide> doors = new ArrayList(room.doors);
                                    doors.add(built);
                                    room.doors = List.copyOf(doors);
                                    Logger.info(
                                       "dungeon graph: "
                                          + room.name
                                          + " doorway "
                                          + doorway.getX()
                                          + ", "
                                          + doorway.getZ()
                                          + " ("
                                          + link
                                          + ") seen by "
                                          + built.sourceList.length
                                          + " landing(s), ms="
                                          + (System.nanoTime() - started) / 1000000L
                                    );
                                 } catch (RuntimeException var21) {
                                    Logger.error(
                                       "dungeon graph: could not cast the doorway side at "
                                          + doorway.getX()
                                          + ", "
                                          + doorway.getZ()
                                          + " for "
                                          + room.name
                                          + ": "
                                          + var21
                                    );
                                 } finally {
                                    synchronized (LOCK) {
                                       if (generation == builtFor) {
                                          doorJobs.remove(jobKey);
                                       }
                                    }

                                    inFlight.decrementAndGet();
                                 }
                              }
                           )
                        );
                     }
                  }
               }
            }
         }
      }
   }

   private static void stitchDoorways() {
      List<Nodes> snapshot;
      synchronized (LOCK) {
         snapshot = new ArrayList(rooms);
      }

      for (Nodes room : snapshot) {
         for (DoorSide near : room.doors) {
            if (near.crossings == null) {
               Nodes other = null;

               for (Nodes candidate : snapshot) {
                  if (candidate != room && candidate.room.cells().contains(near.farCell)) {
                     other = candidate;
                     break;
                  }
               }

               if (other != null) {
                  DoorSide far = other.doorAt(near.doorwayKey);
                  if (far != null && far.crossings == null) {
                     int builtFor;
                     synchronized (LOCK) {
                        if (stitched.contains(near.doorwayKey) || !stitching.add(near.doorwayKey)) {
                           continue;
                        }

                        builtFor = generation;
                     }

                     inFlight.incrementAndGet();
                     BUILDER.execute(
                        onGraph(
                           () -> {
                              try {
                                 try {
                                    Stitched result = stitch(near, far);
                                    synchronized (LOCK) {
                                       if (generation != builtFor) {
                                          return;
                                       }

                                       stitched.add(near.doorwayKey);
                                       doorwaysCast++;
                                       crossings = crossings + result.edgesAB() + result.edgesBA();
                                    }

                                    Logger.info(
                                       "dungeon graph: doorway "
                                          + near.doorway.getX()
                                          + ", "
                                          + near.doorway.getZ()
                                          + " between "
                                          + near.room.name
                                          + " and "
                                          + far.room.name
                                          + ": "
                                          + near.sourceList.length
                                          + "+"
                                          + far.sourceList.length
                                          + " seers, "
                                          + result.pairsCast()
                                          + " pairs cast, "
                                          + result.edgesAB()
                                          + "+"
                                          + result.edgesBA()
                                          + " crossings, ms="
                                          + result.millis()
                                    );
                                 } catch (RuntimeException var22) {
                                    Logger.error(
                                       "dungeon graph: could not stitch the doorway at " + near.doorway.getX() + ", " + near.doorway.getZ() + ": " + var22
                                    );
                                 }
                              } finally {
                                 synchronized (LOCK) {
                                    if (generation == builtFor) {
                                       stitching.remove(near.doorwayKey);
                                    }
                                 }

                                 inFlight.decrementAndGet();
                              }
                           }
                        )
                     );
                  }
               }
            }
         }
      }
   }

   static {
      for (int face = 0; face < EtherGeometry.FACE_COUNT; face++) {
         double[] at = new double[]{EtherGeometry.faceX(face), EtherGeometry.faceY(face), EtherGeometry.faceZ(face)};
         int axis = -1;

         for (int a = 0; a < 3; a++) {
            if (at[a] < 1.0E-6 || at[a] > 0.999999) {
               axis = a;
            }
         }

         if (axis < 0) {
            throw new IllegalStateException("face " + face + " of the table is on no face of the block");
         }

         FACE_AXIS[face] = axis;
         FACE_HIGH[face] = at[axis] > 0.5;
      }

      NEAREST_BY_OCTANT = new int[8][];

      for (int octant = 0; octant < 8; octant++) {
         Vec3 eye = new Vec3(0.5 + ((octant & 1) != 0 ? 6 : -6), 0.5 + ((octant & 2) != 0 ? 2.27 : -2.27), 0.5 + ((octant & 4) != 0 ? 6 : -6));
         long[] keyed = new long[EtherGeometry.FACE_COUNT];

         for (int face = 0; face < EtherGeometry.FACE_COUNT; face++) {
            Vec3 point = new Vec3(EtherGeometry.faceX(face), EtherGeometry.faceY(face), EtherGeometry.faceZ(face));
            keyed[face] = (long)(point.distanceToSqr(eye) * 4096.0) << 8 | face;
         }

         Arrays.sort(keyed);
         int[] order = new int[keyed.length];

         for (int i = 0; i < keyed.length; i++) {
            order[i] = (int)(keyed[i] & 255L);
         }

         NEAREST_BY_OCTANT[octant] = order;
      }

      LOCK = new Object();
      rooms = new ArrayList();
      byName = new HashMap();
      pending = new HashMap();
      building = new HashSet();
      noCopy = ConcurrentHashMap.newKeySet();
      doorJobs = new HashSet();
      stitching = new HashSet();
      stitched = new HashSet();
      inFlight = new AtomicInteger();
      catalogued = new HashMap();
      BUILDER = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("ashfall-dungeongraph").daemon(true).priority(3).factory());
      ROOM_THREADS = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 4));
      GRAPH_THREADS = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() / 3));
      GRAPH = new ForkJoinPool(
         GRAPH_THREADS, new DungeonGraph.GraphThreads(), null, false, 0, GRAPH_THREADS, 1, new DungeonGraph.GraphThreads(), 60L, TimeUnit.SECONDS
      );
      READER = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("ashfall-dungeongraph-read").daemon(true).priority(3).factory());
      warmedFor = -1;
      PIPELINE = ROOM_THREADS + 1;
      wanted = List.of();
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
   private static final class GraphThreads implements ForkJoinPool$ForkJoinWorkerThreadFactory, Predicate<ForkJoinPool> {
      @Override
      public ForkJoinWorkerThread newThread(ForkJoinPool pool) {
         ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
         thread.setName("ashfall-dungeongraph-room-" + thread.getPoolIndex());
         thread.setDaemon(true);
         thread.setPriority(3);
         thread.setContextClassLoader(DungeonGraph.class.getClassLoader());
         return thread;
      }

      public boolean test(ForkJoinPool pool) {
         return true;
      }
   }
}
