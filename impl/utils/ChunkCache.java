package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Debug;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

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
public final class ChunkCache {
   public static final String DEBUG = "chunks";
   private static final int FLOOR = 4;
   private static final int SCAN_PER_TICK = 1024;
   private static final int CAPACITY = 4096;
   private static final Map<Long, LevelChunk> KEPT = new LinkedHashMap(512, 0.75F, true);
   private static volatile boolean planning;
   private static final Set<String> HOLDERS = new HashSet();
   private static WeakReference<Level> heldFor = new WeakReference(null);
   private static volatile Thread readingMemory;
   private static volatile Thread askingServer;
   private static long[] ring = new long[0];
   private static int ringFor = -1;
   private static int cursor;

   public static void planning(String holder, boolean on) {
      boolean now;
      synchronized (HOLDERS) {
         if (on ? !HOLDERS.add(holder) : !HOLDERS.remove(holder)) {
            return;
         }

         now = !HOLDERS.isEmpty();
      }

      if (planning != now) {
         planning = now;
         if (!now) {
            clear();
         }
      }
   }

   public static void beginMemoryRead() {
      readingMemory = Thread.currentThread();
   }

   public static void endMemoryRead() {
      readingMemory = null;
   }

   public static boolean serving() {
      return readingMemory == Thread.currentThread();
   }

   public static boolean askingServer() {
      return askingServer == Thread.currentThread();
   }

   private ChunkCache() {
   }

   public static int size() {
      synchronized (KEPT) {
         return KEPT.size();
      }
   }

   public static void keep(LevelChunk chunk) {
      if (planning && chunk != null) {
         hold(chunk);
      }
   }

   public static LevelChunk get(int x, int z) {
      if (!planning) {
         return null;
      } else {
         synchronized (KEPT) {
            return (LevelChunk)KEPT.get(ChunkPos.pack(x, z));
         }
      }
   }

   public static void forget(int x, int z) {
      if (planning) {
         synchronized (KEPT) {
            KEPT.remove(ChunkPos.pack(x, z));
         }
      }
   }

   public static void clear() {
      synchronized (KEPT) {
         KEPT.clear();
      }

      cursor = 0;
   }

   public static void pump() {
      if (planning) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         LocalPlayer player = minecraft.player;
         if (level != null && player != null) {
            if (heldFor.get() != level) {
               clear();
               heldFor = new WeakReference(level);
            }

            int reach = minecraft.options.getEffectiveRenderDistance();
            reach = Math.min(reach, ((int)Math.sqrt(4096.0) - 1) / 2);
            if (reach != ringFor) {
               ring = ringOf(reach);
               ringFor = reach;
               cursor = 0;
            }

            if (ring.length != 0) {
               ChunkPos here = player.chunkPosition();
               int held = 0;

               for (int looked = 0; looked < 1024; looked++) {
                  if (cursor >= ring.length) {
                     cursor = 0;
                  }

                  long offset = ring[cursor++];
                  int dx = ChunkPos.getX(offset);
                  int dz = ChunkPos.getZ(offset);
                  int distance = Math.max(Math.abs(dx), Math.abs(dz));
                  int x = here.x() + dx;
                  int z = here.z() + dz;
                  LevelChunk kept = get(x, z);
                  askingServer = Thread.currentThread();

                  LevelChunk answered;
                  try {
                     answered = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                  } finally {
                     askingServer = null;
                  }

                  boolean live = answered != null && !(answered instanceof EmptyLevelChunk);
                  if (live) {
                     if (kept != answered) {
                        hold(answered);
                        held++;
                     }
                  } else if (kept != null && distance <= 4) {
                     forget(x, z);
                  }
               }

               if (held > 0) {
                  Debug.state("chunks", "sweep", size() + " kept");
               }
            }
         }
      }
   }

   private static void hold(LevelChunk chunk) {
      synchronized (KEPT) {
         KEPT.put(chunk.getPos().pack(), chunk);
         trim();
      }
   }

   private static void trim() {
      Iterator<Long> iterator = KEPT.keySet().iterator();

      while (KEPT.size() > 4096 && iterator.hasNext()) {
         iterator.next();
         iterator.remove();
      }
   }

   static long[] ringOf(int reach) {
      int span = reach * 2 + 1;
      Long[] offsets = new Long[span * span];
      int index = 0;

      for (int dx = -reach; dx <= reach; dx++) {
         for (int dz = -reach; dz <= reach; dz++) {
            offsets[index++] = ChunkPos.pack(dx, dz);
         }
      }

      Arrays.sort(
         offsets, Comparator.comparingInt(packed -> Math.max(Math.abs(ChunkPos.getX(packed)), Math.abs(ChunkPos.getZ(packed)))).thenComparingInt(packed -> {
            int dx = ChunkPos.getX(packed);
            int dz = ChunkPos.getZ(packed);
            return dx * dx + dz * dz;
         })
      );
      long[] sorted = new long[offsets.length];

      for (int i = 0; i < offsets.length; i++) {
         sorted[i] = offsets[i];
      }

      return sorted;
   }
}
