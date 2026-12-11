package com.notmeower.client.etherpath.graph;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.graph.GraphCache.Cached;
import com.notmeower.client.etherpath.world.WorldSlab;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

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
public final class GraphCache {
   private static final int SLACK = 8;
   private static final AtomicReference<Cached> cached = new AtomicReference();
   private static volatile boolean building;
   private static final AtomicInteger generation = new AtomicInteger();

   private GraphCache() {
   }

   public static boolean building() {
      return building;
   }

   public static EtherGraph graph(BlockPos around) {
      Cached now = (Cached)cached.get();
      return now != null && now.covers(around) ? now.graph() : null;
   }

   public static WorldSlab slab(BlockPos around) {
      Cached now = (Cached)cached.get();
      return now != null && now.covers(around) ? now.slab() : null;
   }

   public static void clear() {
      generation.incrementAndGet();
      cached.set(null);
   }

   public static boolean ensure(BlockPos around, int radiusXZ, int below, int above, boolean tightSpaces, int stride) {
      if (!building && graph(around) == null) {
         Minecraft minecraft = Minecraft.getInstance();
         BlockGetter level = minecraft.level;
         if (level == null) {
            return false;
         } else {
            int minX = around.getX() - radiusXZ;
            int minY = around.getY() - below;
            int minZ = around.getZ() - radiusXZ;
            int maxX = around.getX() + radiusXZ;
            int maxY = around.getY() + above;
            int maxZ = around.getZ() + radiusXZ;
            WorldSlab slab = WorldSlab.copy(level, minX - 2, minY - 2, minZ - 2, maxX + 3, maxY + 3, maxZ + 3);
            building = true;
            int builtFor = generation.get();
            Thread thread = new Thread(() -> {
               try {
                  long started = System.nanoTime();
                  List<BlockPos> nodes = EtherNodes.find(slab, minX, minY, minZ, maxX, maxY, maxZ, tightSpaces);
                  nodes = EtherNodes.thin(nodes, stride, Set.of());
                  EtherGraph graph = EtherGraphBuilder.lazy(slab, nodes, Set.of(), 0);
                  Cached made = new Cached(graph, slab, minX, minY, minZ, maxX, maxY, maxZ);
                  cached.set(made);
                  if (generation.get() == builtFor) {
                     building = false;
                     Logger.info("ether graph ready, nodes=" + graph.nodeCount() + ", stride=" + stride + ", ms=" + (System.nanoTime() - started) / 1000000L);
                     return;
                  }

                  cached.compareAndSet(made, null);
                  Logger.info("ether graph dropped: the world changed while it was being built");
               } catch (RuntimeException var18) {
                  Logger.error("ether graph build failed: " + var18);
                  return;
               } finally {
                  building = false;
               }
            }, "ashfall-ethergraph");
            thread.setDaemon(true);
            thread.setPriority(3);
            thread.start();
            return true;
         }
      } else {
         return false;
      }
   }
}
