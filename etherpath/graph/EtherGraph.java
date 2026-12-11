package com.notmeower.client.etherpath.graph;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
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
public final class EtherGraph {
   private static final int SHIFT = 16;
   private static final int MASK = 65535;
   public static final int MAX_NODES = 32768;
   public static final EtherGraph EMPTY = new EtherGraph(new int[0], new int[0], new int[0], new int[0][][], new double[0], null);
   private final int[] nodeX;
   private final int[] nodeY;
   private final int[] nodeZ;
   private final AtomicReferenceArray<int[][]> rows;
   private final double[] faces;
   private final EdgeCast$Prepared lazy;
   private final Map<BlockPos, Integer> nodeIndex;

   public EtherGraph(int[] nodeX, int[] nodeY, int[] nodeZ, int[][][] rows, double[] faces, EdgeCast$Prepared lazy) {
      this.nodeX = nodeX;
      this.nodeY = nodeY;
      this.nodeZ = nodeZ;
      this.rows = new AtomicReferenceArray(nodeX.length);

      for (int node = 0; node < rows.length; node++) {
         this.rows.set(node, rows[node]);
      }

      this.faces = faces;
      this.lazy = lazy;
      this.nodeIndex = new HashMap(Math.max(1, nodeX.length * 2));

      for (int i = 0; i < nodeX.length; i++) {
         this.nodeIndex.put(new BlockPos(nodeX[i], nodeY[i], nodeZ[i]), i);
      }
   }

   public int nodeCount() {
      return this.nodeX.length;
   }

   public int edgeCount() {
      int total = 0;

      for (int node = 0; node < this.rows.length(); node++) {
         int[][] row = (int[][])this.rows.get(node);
         if (row != null) {
            total += row[0].length;
         }
      }

      return total;
   }

   public boolean isEmpty() {
      return this.nodeX.length == 0;
   }

   public int rowsCast() {
      int cast = 0;

      for (int node = 0; node < this.rows.length(); node++) {
         if (this.rows.get(node) != null) {
            cast++;
         }
      }

      return cast;
   }

   public void fill() {
      if (this.lazy != null) {
         IntStream.range(0, this.nodeX.length).parallel().forEach(node -> {
            if (this.rows.get(node) == null) {
               this.rows.compareAndSet(node, null, this.lazy.row(node));
            }
         });
      }
   }

   public boolean complete() {
      for (int node = 0; node < this.rows.length(); node++) {
         if (this.rows.get(node) == null) {
            return false;
         }
      }

      return true;
   }

   private int[][] row(int node) {
      int[][] have = (int[][])this.rows.get(node);
      if (have != null) {
         return have;
      } else {
         int[][] cast = this.lazy == null ? new int[][]{new int[0], new int[0], new int[0]} : this.lazy.row(node);
         return this.rows.compareAndSet(node, null, cast) ? cast : (int[][])this.rows.get(node);
      }
   }

   public int[][] rowFrom(Vec3 eye, BlockPos standing) {
      return this.lazy == null ? null : this.lazy.rowFrom(eye.x, eye.y, eye.z, standing.getX(), standing.getY(), standing.getZ());
   }

   public Vec3 aimBetween(int node, int target) {
      int[][] have = (int[][])this.rows.get(node);
      if (have != null) {
         int[] to = have[0];

         for (int k = 0; k < to.length; k++) {
            if (to[k] == target) {
               return have[2][k] == 0 ? this.faceOn(target, have[1][k]) : null;
            }
         }

         return null;
      } else if (this.lazy == null) {
         return null;
      } else {
         int[][] edge = this.lazy.edge(node, target);
         return edge[0].length != 0 && edge[2][0] == 0 ? this.faceOn(target, edge[1][0]) : null;
      }
   }

   public Vec3 faceOn(int node, int face) {
      return new Vec3(this.nodeX[node] + this.faces[face * 3], this.nodeY[node] + this.faces[face * 3 + 1], this.nodeZ[node] + this.faces[face * 3 + 2]);
   }

   public BlockPos nodePos(int node) {
      return new BlockPos(this.nodeX[node], this.nodeY[node], this.nodeZ[node]);
   }

   public int nodeX(int node) {
      return this.nodeX[node];
   }

   public int nodeY(int node) {
      return this.nodeY[node];
   }

   public int nodeZ(int node) {
      return this.nodeZ[node];
   }

   public int nodeAt(BlockPos pos) {
      Integer index = (Integer)this.nodeIndex.get(pos);
      return index == null ? -1 : index;
   }

   public Set<BlockPos> nodePositions() {
      return this.nodeIndex.keySet();
   }

   public BlockPos nearestNode(BlockPos to, Predicate<BlockPos> allowed) {
      BlockPos best = null;
      long bestDistance = Long.MAX_VALUE;

      for (int i = 0; i < this.nodeX.length; i++) {
         long dx = this.nodeX[i] - to.getX();
         long dy = this.nodeY[i] - to.getY();
         long dz = this.nodeZ[i] - to.getZ();
         long distance = dx * dx + dy * dy + dz * dz;
         if (distance < bestDistance) {
            BlockPos at = new BlockPos(this.nodeX[i], this.nodeY[i], this.nodeZ[i]);
            if (allowed.test(at)) {
               bestDistance = distance;
               best = at;
            }
         }
      }

      return best;
   }

   public int edgeStart(int node) {
      return node << 16;
   }

   public int edgeEnd(int node) {
      return (node << 16) + this.row(node)[0].length;
   }

   public int edgeTo(int edge) {
      return this.row(edge >>> 16)[0][edge & 65535];
   }

   public int edgeBreaks(int edge) {
      return this.row(edge >>> 16)[2][edge & 65535];
   }

   public int edgeFace(int edge) {
      return this.row(edge >>> 16)[1][edge & 65535];
   }

   public int faceCount() {
      return this.faces.length / 3;
   }

   public Vec3 edgeHit(int edge) {
      int to = this.edgeTo(edge);
      return new Vec3(this.nodeX[to] + this.edgeHitFX(edge), this.nodeY[to] + this.edgeHitFY(edge), this.nodeZ[to] + this.edgeHitFZ(edge));
   }

   public double edgeHitFX(int edge) {
      return this.faces[this.row(edge >>> 16)[1][edge & 65535] * 3];
   }

   public double edgeHitFY(int edge) {
      return this.faces[this.row(edge >>> 16)[1][edge & 65535] * 3 + 1];
   }

   public double edgeHitFZ(int edge) {
      return this.faces[this.row(edge >>> 16)[1][edge & 65535] * 3 + 2];
   }

   public String toString() {
      return "EtherGraph[nodes=" + this.nodeCount() + ", edges=" + this.edgeCount() + (this.complete() ? "" : ", partial") + "]";
   }
}
