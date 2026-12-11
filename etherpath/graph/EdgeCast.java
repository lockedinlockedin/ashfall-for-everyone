package com.notmeower.client.etherpath.graph;

import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.autoroute.warp.Etherwarps$Classification;
import com.notmeower.client.etherpath.graph.EdgeCast.Caster;
import com.notmeower.client.etherpath.graph.EdgeCast.Edges;
import com.notmeower.client.etherpath.world.Unbreakables;
import com.notmeower.client.etherpath.world.WorldSlab;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;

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
public final class EdgeCast {
   private static final int VISITED = 2;
   private static final int MAX_STEPS = 256;
   private static final float CROSS_EPS = 1.0E-6F;
   private static final float RANGE_EPS_SQ = 0.01F;
   static boolean earlyOut = true;
   public static final int SPLIT = 192;
   static final byte PASSABLE = 1;
   static final byte UNBREAKABLE = 2;
   private static final byte OUTSIDE = 2;

   private EdgeCast() {
   }

   public static EdgeCast.Prepared prepare(WorldSlab slab, List<BlockPos> nodes, Set<BlockPos> unbreakable, int extraFaces) {
      double[] faces = faces(extraFaces);
      int n = nodes.size();
      return n != 0 && !slab.isEmpty()
         ? new EdgeCast.Prepared(world(slab, nodes, unbreakable, faces), faces)
         : new EdgeCast.Prepared(
            new EdgeCast.World(new byte[0], 0, 0, 0, 0, 0, 0, faces, faces.length / 3, new int[0], new int[0], new int[0], new boolean[0], new boolean[0]),
            faces
         );
   }

   public static Edges build(WorldSlab slab, List<BlockPos> nodes, Set<BlockPos> unbreakable, int extraFaces) {
      int n = nodes.size();
      double[] faces = faces(extraFaces);
      int[][] toNode = new int[n][];
      int[][] face = new int[n][];
      int[][] breaks = new int[n][];
      if (n != 0 && !slab.isEmpty()) {
         EdgeCast.World world = world(slab, nodes, unbreakable, faces);
         IntStream.range(0, n).parallel().forEach(source -> new Caster(world).source(source, toNode, face, breaks));
         return new Edges(toNode, face, breaks, faces);
      } else {
         Arrays.setAll(toNode, i -> new int[0]);
         Arrays.setAll(face, i -> new int[0]);
         Arrays.setAll(breaks, i -> new int[0]);
         return new Edges(toNode, face, breaks, faces);
      }
   }

   private static EdgeCast.World world(WorldSlab slab, List<BlockPos> nodes, Set<BlockPos> unbreakable, double[] faces) {
      int n = nodes.size();
      Etherwarps$Classification blocks = Etherwarps.classification();
      boolean[] passable = blocks.passable();
      boolean[] notStandable = blocks.notStandable();
      boolean[] raises = blocks.raises();
      boolean[] unbreakableIds = Unbreakables.stateIds();
      long[] keep = new long[unbreakable.size()];
      int at = 0;

      for (BlockPos pos : unbreakable) {
         keep[at++] = cell(pos.getX() - slab.minX(), pos.getY() - slab.minY(), pos.getZ() - slab.minZ());
      }

      Arrays.sort(keep);
      int[] relX = new int[n];
      int[] relY = new int[n];
      int[] relZ = new int[n];
      boolean[] fence = new boolean[n];

      for (int i = 0; i < n; i++) {
         relX[i] = ((BlockPos)nodes.get(i)).getX() - slab.minX();
         relY[i] = ((BlockPos)nodes.get(i)).getY() - slab.minY();
         relZ[i] = ((BlockPos)nodes.get(i)).getZ() - slab.minZ();
         fence[i] = raises[clamp(
            slab.stateIdAt(((BlockPos)nodes.get(i)).getX(), ((BlockPos)nodes.get(i)).getY(), ((BlockPos)nodes.get(i)).getZ()), raises.length
         )];
      }

      boolean[] landable = new boolean[n];

      for (int i = 0; i < n; i++) {
         landable[i] = clear(slab, passable, notStandable, relX[i], relY[i] + 1, relZ[i])
            && clear(slab, passable, notStandable, relX[i], relY[i] + 2, relZ[i])
            && (!fence[i] || clear(slab, passable, notStandable, relX[i], relY[i] + 3, relZ[i]));
      }

      byte[] flags = new byte[slab.ids().length];
      int[] ids = slab.ids();

      for (int v = 0; v < ids.length; v++) {
         int id = ids[v];
         byte f = 0;
         if (id >= 0 && id < passable.length && passable[id]) {
            f = (byte)(f | 1);
         }

         if (id >= 0 && id < unbreakableIds.length && unbreakableIds[id]) {
            f = (byte)(f | 2);
         }

         flags[v] = f;
      }

      for (long packed : keep) {
         int kx = (int)(packed & 2097151L);
         int ky = (int)(packed >>> 21 & 2097151L);
         int kz = (int)(packed >>> 42 & 2097151L);
         if (kx < slab.sizeX() && ky < slab.sizeY() && kz < slab.sizeZ()) {
            int var34 = kx + ky * slab.sizeX() + kz * slab.sizeX() * slab.sizeY();
            flags[var34] = (byte)(flags[var34] | 2);
         }
      }

      return new EdgeCast.World(
         flags, slab.sizeX(), slab.sizeY(), slab.sizeZ(), slab.minX(), slab.minY(), slab.minZ(), faces, faces.length / 3, relX, relY, relZ, fence, landable
      );
   }

   private static int clamp(int id, int length) {
      return id >= 0 && id < length ? id : 0;
   }

   private static boolean clear(WorldSlab slab, boolean[] passable, boolean[] notStandable, int rx, int ry, int rz) {
      int id = idOf(slab.ids(), rx, ry, rz, slab.sizeX(), slab.sizeY(), slab.sizeZ());
      return id >= 0 && id < passable.length && passable[id] && !notStandable[id];
   }

   private static int idOf(int[] ids, int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
      return x >= 0 && y >= 0 && z >= 0 && x < sizeX && y < sizeY && z < sizeZ ? ids[x + y * sizeX + z * sizeX * sizeY] : -1;
   }

   private static long cell(int x, int y, int z) {
      return x & 2097151L | (y & 2097151L) << 21 | (z & 2097151L) << 42;
   }

   private static double[] faces(int extra) {
      if (extra <= 0) {
         return EtherGeometry.FACES;
      } else {
         double step = 0.98 / (2.0 * (extra + 1));
         List<Double> inner = new ArrayList();

         for (int k = 1; k <= 2 * extra + 1; k++) {
            double v = 0.01 + step * k;
            if (Math.abs(v - 0.5) > 1.0E-6 && v > 0.010001 && v < 0.989999) {
               inner.add(v);
            }
         }

         double[] out = new double[EtherGeometry.FACES.length + inner.size() * 2 * 2 * 3];
         System.arraycopy(EtherGeometry.FACES, 0, out, 0, EtherGeometry.FACES.length);
         int at = EtherGeometry.FACES.length;

         for (double y : new double[]{0.99999999, 1.0E-7}) {
            for (double x : new double[]{0.01, 0.99}) {
               for (double z : inner) {
                  out[at++] = x;
                  out[at++] = y;
                  out[at++] = z;
               }
            }
         }

         return Arrays.copyOf(out, at);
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
   public static final class Prepared {
      private final EdgeCast.World world;
      private final double[] faces;

      private Prepared(EdgeCast.World world, double[] faces) {
         this.world = world;
         this.faces = faces;
      }

      public double[] faces() {
         return this.faces;
      }

      public int nodeCount() {
         return this.world.relX().length;
      }

      public int[][] rowFrom(double eyeX, double eyeY, double eyeZ, int standX, int standY, int standZ) {
         return this.rowFrom(eyeX, eyeY, eyeZ, standX, standY, standZ, Integer.MAX_VALUE);
      }

      public int[][] rowFromTargets(double eyeX, double eyeY, double eyeZ, int standX, int standY, int standZ, int faces, int[] targets) {
         return this.rowFromTargets(eyeX, eyeY, eyeZ, standX, standY, standZ, faces, targets, null);
      }

      public int[][] rowFromTargets(double eyeX, double eyeY, double eyeZ, int standX, int standY, int standZ, int faces, int[] targets, int[] firstFace) {
         double relEyeX = eyeX - this.world.minX();
         double relEyeY = eyeY - this.world.minY();
         double relEyeZ = eyeZ - this.world.minZ();
         int sx = standX - this.world.minX();
         int sy = standY - this.world.minY();
         int sz = standZ - this.world.minZ();
         int n = targets.length;
         int chunks = Math.min(Runtime.getRuntime().availableProcessors(), (n + 192 - 1) / 192);
         if (chunks <= 1) {
            return new Caster(this.world, faces).castList(relEyeX, relEyeY, relEyeZ, sx, sy, sz, targets, firstFace, 0, n);
         } else {
            int each = (n + chunks - 1) / chunks;
            int[][][] parts = (int[][][])IntStream.range(0, chunks)
               .parallel()
               .mapToObj(
                  c -> new Caster(this.world, faces).castList(relEyeX, relEyeY, relEyeZ, sx, sy, sz, targets, firstFace, c * each, Math.min(n, (c + 1) * each))
               )
               .toArray(int[][][]::new);
            return merge(parts);
         }
      }

      public int[][] rowFrom(double eyeX, double eyeY, double eyeZ, int standX, int standY, int standZ, int faces) {
         int n = this.world.relX().length;
         double relEyeX = eyeX - this.world.minX();
         double relEyeY = eyeY - this.world.minY();
         double relEyeZ = eyeZ - this.world.minZ();
         int sx = standX - this.world.minX();
         int sy = standY - this.world.minY();
         int sz = standZ - this.world.minZ();
         int chunks = Math.min(Runtime.getRuntime().availableProcessors(), (n + 192 - 1) / 192);
         if (chunks <= 1) {
            return new Caster(this.world, faces).rowFrom(relEyeX, relEyeY, relEyeZ, sx, sy, sz, 0, n);
         } else {
            int each = (n + chunks - 1) / chunks;
            int[][][] parts = (int[][][])IntStream.range(0, chunks)
               .parallel()
               .mapToObj(c -> new Caster(this.world, faces).rowFrom(relEyeX, relEyeY, relEyeZ, sx, sy, sz, c * each, Math.min(n, (c + 1) * each)))
               .toArray(int[][][]::new);
            return merge(parts);
         }
      }

      private static int[][] merge(int[][][] parts) {
         int total = 0;

         for (int[][] part : parts) {
            total += part[0].length;
         }

         int[] to = new int[total];
         int[] face = new int[total];
         int[] breaks = new int[total];
         int at = 0;

         for (int[][] part : parts) {
            System.arraycopy(part[0], 0, to, at, part[0].length);
            System.arraycopy(part[1], 0, face, at, part[1].length);
            System.arraycopy(part[2], 0, breaks, at, part[2].length);
            at += part[0].length;
         }

         return new int[][]{to, face, breaks};
      }

      public int[][] edge(int node, int target) {
         return new Caster(this.world).row(node, target, target + 1);
      }

      public int[][] row(int node) {
         int n = this.world.relX().length;
         int chunks = Math.min(Runtime.getRuntime().availableProcessors(), (n + 192 - 1) / 192);
         if (chunks <= 1) {
            return new Caster(this.world).row(node, 0, n);
         } else {
            int each = (n + chunks - 1) / chunks;
            int[][][] parts = (int[][][])IntStream.range(0, chunks)
               .parallel()
               .mapToObj(c -> new Caster(this.world).row(node, c * each, Math.min(n, (c + 1) * each)))
               .toArray(int[][][]::new);
            return merge(parts);
         }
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
   private record World(
      byte[] flags,
      int sizeX,
      int sizeY,
      int sizeZ,
      int minX,
      int minY,
      int minZ,
      double[] faces,
      int faceCount,
      int[] relX,
      int[] relY,
      int[] relZ,
      boolean[] fence,
      boolean[] landable
   ) {
   }
}
