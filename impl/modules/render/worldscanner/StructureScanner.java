package com.notmeower.client.impl.modules.render.worldscanner;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.render.worldscanner.Finds.Found;
import com.notmeower.client.impl.modules.render.worldscanner.Finds.Grotto;
import com.notmeower.client.impl.modules.render.worldscanner.StructureScanner.Anchor;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.Load;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class StructureScanner {
   private static final int SCAN_FLOOR = 0;
   private static final int SCAN_CEILING = 169;
   private static final int WORM_MIN_X = 513;
   private static final int WORM_MIN_Z = 513;
   private static final int WORM_MIN_Y = 80;
   private static final Finds FINDS = new Finds();
   private static final Set<Long> scanned = new HashSet();
   private static final Set<Object> armed = new HashSet();
   private static final List<StructureScanner.Listener> listeners = new CopyOnWriteArrayList();
   private static boolean wasInHollows;
   private static boolean offerLoaded = true;
   private static boolean installed;
   private static final ExecutorService scanner = Executors.newSingleThreadExecutor(
      Thread.ofPlatform().name("ashfall-structure-finder").daemon(true).priority(1).factory()
   );
   private static final StructureScanner.Hooks LISTENER = new StructureScanner.Hooks();

   private StructureScanner() {
   }

   public static void install() {
      if (!installed) {
         installed = true;
         AshFallClient.eventBus.register(LISTENER);
         ClientChunkEvents.CHUNK_LOAD.register((Load)(level, chunk) -> chunkLoaded(chunk));
      }
   }

   public static void arm(Object who) {
      boolean first = armed.isEmpty();
      armed.add(who);
      if (first) {
         reset();
      }
   }

   public static void disarm(Object who) {
      armed.remove(who);
   }

   public static boolean armed() {
      return !armed.isEmpty();
   }

   public static void listen(StructureScanner.Listener listener) {
      if (!listeners.contains(listener)) {
         listeners.add(listener);
      }
   }

   public static void unlisten(StructureScanner.Listener listener) {
      listeners.remove(listener);
   }

   public static List<Anchor> anchors() {
      List<Anchor> out = new ArrayList();

      for (Found found : FINDS.structures()) {
         out.add(new Anchor(found.structure(), found.column(), found.at()));
      }

      return out;
   }

   static List<Found> structures() {
      return FINDS.structures();
   }

   static List<Grotto> grottos() {
      return FINDS.grottos();
   }

   private static void reset() {
      FINDS.reset();
      offerLoaded = true;
      scanned.clear();
   }

   private static void chunkLoaded(LevelChunk chunk) {
      if (!armed.isEmpty() && LocationUtils.isCurrentArea(Island.CRYSTAL_HOLLOWS)) {
         if (scanned.add(chunk.getPos().pack())) {
            int at = FINDS.generation();
            scanner.execute(() -> {
               try {
                  scan(chunk, at);
               } catch (RuntimeException var3) {
                  Logger.error("structure scan failed, chunk=" + chunk.getPos() + ", error=" + var3);
               }
            });
         }
      }
   }

   private static void scan(LevelChunk chunk, int at) {
      if (at == FINDS.generation()) {
         List<Structure> wanted = new ArrayList();

         for (Structure structure : Structure.values()) {
            if (!FINDS.found(structure)) {
               wanted.add(structure);
            }
         }

         int chunkX = chunk.getPos().x();
         int chunkZ = chunk.getPos().z();
         MutableBlockPos cursor = new MutableBlockPos();
         List<BlockPos> glass = new ArrayList();

         for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
               int worldX = chunkX * 16 + x;
               int worldZ = chunkZ * 16 + z;

               for (int y = 0; y <= 169; y++) {
                  cursor.set(x, y, z);
                  Block block = chunk.getBlockState(cursor).getBlock();

                  for (int i = wanted.size() - 1; i >= 0; i--) {
                     Structure structurex = (Structure)wanted.get(i);
                     if ((structurex.head() == null || structurex.head() == block)
                        && structurex.quarter().contains(worldX, y, worldZ)
                        && (structurex != Structure.WORM_FISHING || worldX >= 513 && worldZ >= 513 && y >= 80)
                        && structurex.matches(chunk, cursor, x, y, z)) {
                        wanted.remove(i);
                        if (FINDS.publish(structurex, worldX, y, worldZ, at) != null) {
                           for (StructureScanner.Listener listener : listeners) {
                              listener.structureFound(structurex, worldX, y, worldZ);
                           }
                        }
                     }
                  }

                  if ((block == Blocks.MAGENTA_STAINED_GLASS_PANE || block == Blocks.MAGENTA_STAINED_GLASS) && !Quarter.NUCLEUS.contains(worldX, y, worldZ)) {
                     glass.add(new BlockPos(worldX, y, worldZ));
                  }
               }
            }
         }

         if (!glass.isEmpty()) {
            Grotto grotto = FINDS.mergeGrotto(chunkX, chunkZ, glass, at);
            if (grotto != null) {
               for (StructureScanner.Listener listener : listeners) {
                  listener.grottoFound(grotto.at(), grotto.blocks());
               }
            }
         }
      }
   }

   private static final class Hooks {
      @EventHandler
      private void onWorld(WorldEvent event) {
         StructureScanner.reset();
      }

      @EventHandler
      private void onTick(ClientTickEvent event) {
         if (!StructureScanner.armed.isEmpty()) {
            boolean inHollows = LocationUtils.isCurrentArea(Island.CRYSTAL_HOLLOWS);
            if (inHollows && !StructureScanner.wasInHollows) {
               StructureScanner.offerLoaded = true;
            }

            StructureScanner.wasInHollows = inHollows;
            if (StructureScanner.offerLoaded && inHollows) {
               Minecraft minecraft = Minecraft.getInstance();
               if (minecraft.level != null && minecraft.player != null) {
                  StructureScanner.offerLoaded = false;
                  ChunkPos centre = minecraft.player.chunkPosition();
                  int radius = minecraft.options.getEffectiveRenderDistance() + 1;

                  for (int dx = -radius; dx <= radius; dx++) {
                     for (int dz = -radius; dz <= radius; dz++) {
                        LevelChunk chunk = minecraft.level.getChunkSource().getChunk(centre.x() + dx, centre.z() + dz, ChunkStatus.FULL, false);
                        if (chunk != null) {
                           StructureScanner.chunkLoaded(chunk);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public interface Listener {
      void structureFound(Structure var1, int var2, int var3, int var4);

      void grottoFound(BlockPos var1, int var2);
   }
}
