package com.notmeower.client.etherpath.graph;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.landing.LandingCatalog;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.BlazeSolver;
import com.notmeower.client.impl.dungeon.rooms.Room;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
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
public final class RoomGraphs {
   private static final int ABOVE = 14;
   private static final int BELOW = 4;
   private static final String DEEP_ROOM = "Water Board";
   private static final int DEEP_BELOW = 14;
   private static final int MARGIN = 6;
   private static final int KEEP = 36;
   private static int generation;
   private static final Set<String> liveOnly = new HashSet();
   private static final long REBUILD_AFTER_NANOS = 2000000000L;
   private static final Map<String, Long> lastBuilt = new HashMap();
   private static final Map<String, RoomGraphs.Built> byName = new LinkedHashMap<String, RoomGraphs.Built>(16, 0.75F, true) {
      protected boolean removeEldestEntry(Entry<String, RoomGraphs.Built> eldest) {
         return this.size() > 36;
      }
   };
   private static final ExecutorService BUILDER = Executors.newSingleThreadExecutor(
      Thread.ofPlatform().name("ashfall-roomgraph").daemon(true).priority(3).factory()
   );
   private static final Set<String> queued = new HashSet();
   private static final AtomicInteger inFlight = new AtomicInteger();
   private static volatile String buildingFor;
   public static final int stride = 2;

   private RoomGraphs() {
   }

   public static boolean building() {
      return inFlight.get() > 0;
   }

   public static String buildingFor() {
      return buildingFor;
   }

   public static boolean buildable(Room room) {
      return room != null && !room.cells().isEmpty();
   }

   public static EtherGraph graph(Room room) {
      RoomGraphs.Built built = built(room);
      return built == null ? null : built.graph();
   }

   public static WorldSlab slab(Room room) {
      RoomGraphs.Built built = built(room);
      return built == null ? null : built.slab();
   }

   public static boolean fromCatalog(Room room) {
      RoomGraphs.Built built = built(room);
      return built != null && built.fromCatalog();
   }

   private static RoomGraphs.Built built(Room room) {
      if (room == null) {
         return null;
      } else {
         synchronized (byName) {
            return (RoomGraphs.Built)byName.get(room.data().name());
         }
      }
   }

   public static void invalidate() {
      synchronized (byName) {
         generation++;
         byName.clear();
         lastBuilt.clear();
         liveOnly.clear();
      }
   }

   public static void forget(Room room) {
      if (room != null) {
         synchronized (byName) {
            byName.remove(room.data().name());
            lastBuilt.remove(room.data().name());
         }
      }
   }

   public static void clear() {
      invalidate();
   }

   public static boolean rebuild(Room room) {
      if (room == null) {
         return false;
      } else {
         synchronized (byName) {
            if (queued.contains(room.data().name())) {
               return false;
            }

            liveOnly.add(room.data().name());
         }

         forget(room);
         return ensure(room);
      }
   }

   public static boolean ensure(Room room) {
      if (!buildable(room)) {
         return false;
      } else {
         String name = room.data().name();
         long now = System.nanoTime();
         int builtFor;
         synchronized (byName) {
            RoomGraphs.Built have = (RoomGraphs.Built)byName.get(name);
            if (have != null && have.current(room)) {
               return false;
            }

            Long tried = (Long)lastBuilt.get(name);
            if (tried != null && now - tried < 2000000000L) {
               return false;
            }

            if (!queued.add(name)) {
               return false;
            }

            lastBuilt.put(name, now);
            builtFor = generation;
         }

         Minecraft minecraft = Minecraft.getInstance();
         BlockGetter level = minecraft.level;
         if (level == null) {
            synchronized (byName) {
               queued.remove(name);
               return false;
            }
         } else {
            boolean tall = BlazeSolver.isBlazeRoom(name);
            RoomGraphs.Bounds bounds = RoomGraphs.Bounds.of(room, level, tall);
            boolean fromCatalog;
            synchronized (byName) {
               fromCatalog = tall && room.located() && !liveOnly.contains(name) && LandingCatalog.has(room);
            }

            WorldSlab slab = tall ? bounds.copy(level, room.cells()) : bounds.copy(level);
            int useStride = tall ? 1 : Math.max(1, 2);
            Set<BlockPos> cells = Set.copyOf(room.cells());
            inFlight.incrementAndGet();
            BUILDER.execute(
               () -> {
                  buildingFor = name;

                  try {
                     try {
                        long started = System.nanoTime();
                        if (fromCatalog) {
                           EtherGraph stored = LandingCatalog.load(room, slab);
                           if (stored != null) {
                              if (publish(name, builtFor, new RoomGraphs.Built(stored, slab, slab.complete(), true, cells))) {
                                 Logger.info(
                                    "room graph read from the landing catalog, room="
                                       + name
                                       + ", landings="
                                       + stored.nodeCount()
                                       + ", warps="
                                       + stored.edgeCount()
                                       + ", ms="
                                       + (System.nanoTime() - started) / 1000000L
                                       + (slab.complete() ? "" : ", PARTIAL — chunks missing, will read again")
                                 );
                                 return;
                              }

                              return;
                           }

                           Logger.error("room graph: the landing catalog's " + name + " did not fit this room; casting it instead");
                           synchronized (byName) {
                              liveOnly.add(name);
                           }
                        }

                        List<BlockPos> nodes = EtherNodes.find(
                           slab, bounds.lowX(), bounds.lowY(), bounds.lowZ(), bounds.highX(), bounds.highY(), bounds.highZ(), false
                        );
                        int found = nodes.size();
                        nodes = EtherNodes.thin(nodes, useStride, Set.of());
                        EtherGraph graph = EtherGraphBuilder.lazy(slab, nodes, Set.of(), 0);
                        if (!publish(name, builtFor, new RoomGraphs.Built(graph, slab, slab.complete(), false, cells))) {
                           return;
                        }

                        Logger.info(
                           "room graph ready, room="
                              + name
                              + ", landings="
                              + found
                              + "->"
                              + nodes.size()
                              + ", ms="
                              + (System.nanoTime() - started) / 1000000L
                              + (slab.complete() ? "" : ", PARTIAL — chunks missing, will rebuild")
                        );
                     } catch (RuntimeException var32) {
                        Logger.error("room graph build failed, room=" + name + ": " + var32);
                     }
                  } finally {
                     synchronized (byName) {
                        queued.remove(name);
                     }

                     buildingFor = null;
                     inFlight.decrementAndGet();
                  }
               }
            );
            return true;
         }
      }
   }

   private static boolean publish(String name, int builtFor, RoomGraphs.Built built) {
      synchronized (byName) {
         if (generation != builtFor) {
            Logger.info("room graph dropped, room=" + name + ": the world changed while it was being built");
            return false;
         } else {
            byName.put(name, built);
            return true;
         }
      }
   }

   public static void ensureAll(List<Room> rooms) {
      List<String> queued = new ArrayList();

      for (Room room : rooms) {
         if (room != null && !room.cells().isEmpty() && !queued.contains(room.data().name())) {
            queued.add(room.data().name());
            ensure(room);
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
   public record Bounds(int lowX, int lowY, int lowZ, int highX, int highY, int highZ) {
      public static RoomGraphs.Bounds of(Room room, BlockGetter level, boolean own) {
         int minX = Integer.MAX_VALUE;
         int minZ = Integer.MAX_VALUE;
         int maxX = Integer.MIN_VALUE;
         int maxZ = Integer.MIN_VALUE;

         for (BlockPos cell : room.cells()) {
            BlockPos centre = DungeonScanner.cellCentre(cell.getX(), cell.getZ());
            minX = Math.min(minX, centre.getX() - (own ? 15 : 16));
            minZ = Math.min(minZ, centre.getZ() - (own ? 15 : 16));
            maxX = Math.max(maxX, centre.getX() + (own ? 15 : 16));
            maxZ = Math.max(maxZ, centre.getZ() + (own ? 15 : 16));
         }

         int lowY = own ? level.getMinY() : 69 - ("Water Board".equals(room.data().name()) ? 14 : 4);
         int highY = own ? room.clayPos().getY() - 2 : Math.min(room.clayPos().getY() - 2, 83);
         return new RoomGraphs.Bounds(minX - (own ? 0 : 6), lowY, minZ - (own ? 0 : 6), maxX + (own ? 0 : 6), highY, maxZ + (own ? 0 : 6));
      }

      public WorldSlab copy(BlockGetter level) {
         return WorldSlab.copy(level, this.lowX - 2, this.lowY - 2, this.lowZ - 2, this.highX + 3, this.highY + 3, this.highZ + 3);
      }

      public WorldSlab copy(BlockGetter level, Collection<BlockPos> cells) {
         return WorldSlab.copyRoom(
            level,
            this.lowX - 2,
            this.lowY - 2,
            this.lowZ - 2,
            this.highX + 3,
            this.highY + 3,
            this.highZ + 3,
            cells,
            this.lowX,
            this.lowZ,
            this.highX,
            this.highZ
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
   private record Built(EtherGraph graph, WorldSlab slab, boolean complete, boolean fromCatalog, Set<BlockPos> cells) {
      boolean current(Room room) {
         return this.complete && this.cells.equals(Set.copyOf(room.cells()));
      }
   }
}
