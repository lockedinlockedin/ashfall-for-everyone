package com.notmeower.client.impl.modules.render.worldscanner;

import com.notmeower.client.impl.modules.render.worldscanner.Finds.Found;
import com.notmeower.client.impl.modules.render.worldscanner.Finds.Grotto;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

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
final class Finds {
   private final List<Found> structures = new CopyOnWriteArrayList();
   private final List<Grotto> grottos = new CopyOnWriteArrayList();
   private final Map<Long, Grotto> grottoChunks = new ConcurrentHashMap();
   private volatile int generation;

   int generation() {
      return this.generation;
   }

   void reset() {
      this.generation++;
      this.structures.clear();
      this.grottos.clear();
      this.grottoChunks.clear();
   }

   List<Found> structures() {
      return this.structures;
   }

   List<Grotto> grottos() {
      return this.grottos;
   }

   boolean found(Structure structure) {
      for (Found found : this.structures) {
         if (found.structure() == structure) {
            return true;
         }
      }

      return false;
   }

   Found publish(Structure structure, int x, int y, int z, int at) {
      if (at != this.generation) {
         return null;
      } else {
         Found found = new Found(structure, new BlockPos(x, y, z), new BlockPos(x + structure.offsetX(), y + structure.offsetY(), z + structure.offsetZ()));
         this.structures.add(found);
         return found;
      }
   }

   Grotto mergeGrotto(int chunkX, int chunkZ, List<BlockPos> glass, int at) {
      BlockPos centre = average(glass);
      if (Quarter.NUCLEUS.contains(centre.getX(), centre.getY(), centre.getZ())) {
         return null;
      } else {
         long key = ChunkPos.pack(chunkX, chunkZ);
         this.grottoChunks.put(key, new Grotto(key, centre, glass.size()));
         if (at != this.generation) {
            this.grottoChunks.remove(key);
            return null;
         } else {
            List<Grotto> cluster = this.clusterFrom(chunkX, chunkZ);
            if (cluster.isEmpty()) {
               return null;
            } else {
               int x = 0;
               int y = 0;
               int z = 0;
               int blocks = 0;

               for (Grotto fragment : cluster) {
                  x += fragment.at().getX();
                  y += fragment.at().getY();
                  z += fragment.at().getZ();
                  blocks += fragment.blocks();
               }

               BlockPos merged = new BlockPos(x / cluster.size(), y / cluster.size(), z / cluster.size());
               if (at != this.generation) {
                  return null;
               } else {
                  int before = this.grottos.size();
                  this.grottos.removeIf(grotto -> cluster.stream().anyMatch(fragment -> fragment.chunk() == grotto.chunk()));
                  Grotto whole = new Grotto(key, merged, blocks);
                  this.grottos.add(whole);
                  return this.grottos.size() > before ? whole : null;
               }
            }
         }
      }
   }

   private List<Grotto> clusterFrom(int chunkX, int chunkZ) {
      List<Grotto> cluster = new ArrayList();
      Set<Long> visited = new HashSet();
      Deque<Long> queue = new ArrayDeque();
      queue.add(ChunkPos.pack(chunkX, chunkZ));

      while (!queue.isEmpty()) {
         long key = (Long)queue.removeFirst();
         if (visited.add(key)) {
            Grotto fragment = (Grotto)this.grottoChunks.get(key);
            if (fragment != null) {
               cluster.add(fragment);
               int x = ChunkPos.getX(key);
               int z = ChunkPos.getZ(key);

               for (int dx = -1; dx <= 1; dx++) {
                  for (int dz = -1; dz <= 1; dz++) {
                     if (dx != 0 || dz != 0) {
                        queue.add(ChunkPos.pack(x + dx, z + dz));
                     }
                  }
               }
            }
         }
      }

      return cluster;
   }

   private static BlockPos average(List<BlockPos> positions) {
      long x = 0L;
      long y = 0L;
      long z = 0L;

      for (BlockPos pos : positions) {
         x += pos.getX();
         y += pos.getY();
         z += pos.getZ();
      }

      int count = positions.size();
      return new BlockPos((int)(x / count), (int)(y / count), (int)(z / count));
   }
}
