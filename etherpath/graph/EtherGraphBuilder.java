package com.notmeower.client.etherpath.graph;

import com.notmeower.client.etherpath.graph.EdgeCast.Edges;
import com.notmeower.client.etherpath.world.WorldSlab;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Collections;
import java.util.List;
import java.util.Set;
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
public final class EtherGraphBuilder {
   private EtherGraphBuilder() {
   }

   public static EtherGraph build(WorldSlab slab, List<BlockPos> nodes) {
      return build(slab, nodes, Collections.emptySet(), 0);
   }

   public static EtherGraph build(WorldSlab slab, List<BlockPos> nodes, Set<BlockPos> unbreakable, int extraFaces) {
      if (nodes.isEmpty()) {
         return EtherGraph.EMPTY;
      } else {
         Edges cast = EdgeCast.build(slab, nodes, unbreakable, extraFaces);
         int[][] coords = coordinates(nodes);
         int[][][] rows = new int[nodes.size()][][];

         for (int node = 0; node < rows.length; node++) {
            rows[node] = new int[][]{cast.toNode()[node], cast.face()[node], cast.breaks()[node]};
         }

         return new EtherGraph(coords[0], coords[1], coords[2], rows, cast.faces(), null);
      }
   }

   public static EtherGraph lazy(WorldSlab slab, List<BlockPos> nodes, Set<BlockPos> unbreakable, int extraFaces) {
      if (nodes.isEmpty()) {
         return EtherGraph.EMPTY;
      } else {
         if (nodes.size() > 32768) {
            nodes = nodes.subList(0, 32768);
         }

         EdgeCast$Prepared prepared = EdgeCast.prepare(slab, nodes, unbreakable, extraFaces);
         int[][] coords = coordinates(nodes);
         int count = nodes.size();
         return new EtherGraph(coords[0], coords[1], coords[2], new int[count][][], prepared.faces(), prepared);
      }
   }

   private static int[][] coordinates(List<BlockPos> nodes) {
      int count = nodes.size();
      int[] nodeX = new int[count];
      int[] nodeY = new int[count];
      int[] nodeZ = new int[count];

      for (int i = 0; i < count; i++) {
         BlockPos pos = (BlockPos)nodes.get(i);
         nodeX[i] = pos.getX();
         nodeY[i] = pos.getY();
         nodeZ[i] = pos.getZ();
      }

      return new int[][]{nodeX, nodeY, nodeZ};
   }

   public static EtherGraph build(WorldSlab slab, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean tightSpaces) {
      return build(slab, EtherNodes.find(slab, minX, minY, minZ, maxX, maxY, maxZ, tightSpaces));
   }
}
