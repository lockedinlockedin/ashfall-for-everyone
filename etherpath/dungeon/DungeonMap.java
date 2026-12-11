package com.notmeower.client.etherpath.dungeon;

import com.notmeower.client.etherpath.dungeon.DungeonMap.Doorways;
import com.notmeower.client.etherpath.dungeon.RoomConnections.Link;
import com.notmeower.client.etherpath.graph.RoomGraphs;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.practice.PracticeSession;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.FloorPlan;
import com.notmeower.client.impl.dungeon.rooms.Room;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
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
public final class DungeonMap {
   private static final int ORIGIN = -185;
   private static final int STEP = 32;
   private static final int CELLS = 6;
   private static final Map<Long, Room> byCell = new HashMap();
   private static final Set<Long> scanned = new HashSet();
   private static final Set<Long> missed = new HashSet();
   private static final int RETRY_TICKS = 40;
   private static int retryIn;
   private static Object seededFrom;

   private DungeonMap() {
   }

   public static void invalidate() {
      byCell.clear();
      scanned.clear();
      missed.clear();
      retryIn = 0;
      seededFrom = null;
      RoomConnections.invalidate();
      RoomGraphs.invalidate();
      DungeonGraph.invalidate();
      CrossRoomRun.dungeonChanged();
   }

   public static int known() {
      return (int)byCell.values().stream().distinct().count();
   }

   private static long key(BlockPos cell) {
      return (long)cell.getX() << 32 ^ cell.getZ() & 4294967295L;
   }

   public static int scan(BlockGetter level) {
      if (level == null) {
         return 0;
      } else {
         int found = 0;
         FloorPlan plan = PracticeSession.floorPlan();
         if (plan != null && plan != seededFrom) {
            seededFrom = plan;

            for (Room room : plan.rooms()) {
               for (BlockPos member : room.cells()) {
                  byCell.put(key(member), room);
                  scanned.add(key(member));
                  missed.remove(key(member));
                  found++;
               }
            }

            RoomConnections.seed(plan);
         }

         if (retryIn-- <= 0) {
            retryIn = 40;
            missed.clear();
         }

         for (int cx = 0; cx < 6; cx++) {
            for (int cz = 0; cz < 6; cz++) {
               BlockPos cell = new BlockPos(-185 + cx * 32, 0, -185 + cz * 32);
               long id = key(cell);
               if (!scanned.contains(id) && !missed.contains(id) && WorldSlab.chunkLoaded(level, cell.getX(), cell.getZ())) {
                  Room room = DungeonScanner.scan(level, cell);
                  if (room == null) {
                     missed.add(id);
                  } else {
                     boolean whole = DungeonScanner.whole(room);

                     for (BlockPos member : room.cells()) {
                        byCell.put(key(member), room);
                        if (whole) {
                           scanned.add(key(member));
                           missed.remove(key(member));
                        }
                     }

                     if (whole) {
                        scanned.add(id);
                     } else {
                        missed.add(id);
                     }

                     found++;
                  }
               }
            }
         }

         RoomConnections.scan(level);
         return found;
      }
   }

   public static boolean any() {
      return !byCell.isEmpty();
   }

   public static Room roomAtCell(BlockPos cell) {
      return (Room)byCell.get(key(cell));
   }

   public static List<Room> rooms() {
      List<Room> out = new ArrayList();

      for (Room room : byCell.values()) {
         if (!out.contains(room)) {
            out.add(room);
         }
      }

      return out;
   }

   public static BlockPos doorwayBetween(BlockPos a, BlockPos b) {
      return new BlockPos((a.getX() + b.getX()) / 2, 0, (a.getZ() + b.getZ()) / 2);
   }

   public static boolean connected(ClientLevel level, BlockPos a, BlockPos b) {
      return RoomConnections.link(a, b) == Link.DOOR;
   }

   public static List<BlockPos> doorwaysOf(Doorways doorways, Room room) {
      if (room != null && !room.cells().isEmpty()) {
         List<BlockPos> out = new ArrayList();
         Set<Long> seen = new HashSet();

         for (BlockPos cell : room.cells()) {
            for (BlockPos next : List.of(cell.offset(32, 0, 0), cell.offset(-32, 0, 0), cell.offset(0, 0, 32), cell.offset(0, 0, -32))) {
               if (!room.cells().contains(next) && doorways.between(cell, next)) {
                  BlockPos doorway = doorwayBetween(cell, next);
                  if (seen.add(key(doorway))) {
                     out.add(doorway);
                  }
               }
            }
         }

         return out;
      } else {
         return List.of();
      }
   }

   public static List<BlockPos> doorwaysOf(ClientLevel level, Room room) {
      return level == null ? List.of() : doorwaysOf((Doorways)((a, b) -> connected(level, a, b)), room);
   }

   public static String sideOf(Room room, BlockPos doorway) {
      BlockPos nearest = (BlockPos)room.cells().get(0);
      long best = Long.MAX_VALUE;

      for (BlockPos cell : room.cells()) {
         long dx = cell.getX() - doorway.getX();
         long dz = cell.getZ() - doorway.getZ();
         long distance = dx * dx + dz * dz;
         if (distance < best) {
            best = distance;
            nearest = cell;
         }
      }

      int dx = doorway.getX() - nearest.getX();
      int dz = doorway.getZ() - nearest.getZ();
      if (Math.abs(dx) > Math.abs(dz)) {
         return dx > 0 ? "e" : "w";
      } else {
         return dz > 0 ? "s" : "n";
      }
   }

   public static BlockPos doorwayFloor(BlockPos doorway) {
      return new BlockPos(doorway.getX(), 68, doorway.getZ());
   }
}
