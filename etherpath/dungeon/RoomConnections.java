package com.notmeower.client.etherpath.dungeon;

import com.notmeower.client.etherpath.dungeon.RoomConnections.1;
import com.notmeower.client.etherpath.dungeon.RoomConnections.Cell;
import com.notmeower.client.etherpath.dungeon.RoomConnections.DoorType;
import com.notmeower.client.etherpath.dungeon.RoomConnections.Link;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Kind;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Tile;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.Door;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.FloorPlan;
import com.notmeower.client.impl.dungeon.rooms.Room;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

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
public final class RoomConnections {
   private static final int ORIGIN = -185;
   private static final int STEP = 32;
   private static final int CELLS = 6;
   private static final int DOORWAY_FLOOR = 68;
   private static final int[][] SIDES = new int[][]{{16, 0}, {-16, 0}, {0, 16}, {0, -16}};
   private static final int FACE_STEP = 2;
   private static final Map<Long, Cell> sides = new HashMap();
   private static final Map<Long, DoorType> planned = new HashMap();

   private RoomConnections() {
   }

   public static void invalidate() {
      sides.clear();
      planned.clear();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   static void seed(FloorPlan plan) {
      for (Door door : plan.doors()) {
         BlockPos a = new BlockPos(-185 + door.x() * 32, 0, -185 + door.z() * 32);
         BlockPos b = new BlockPos(-185 + door.otherX() * 32, 0, -185 + door.otherZ() * 32);
         put(a, b, Link.DOOR);
         BlockPos doorway = DungeonMap.doorwayBetween(a, b);

         planned.put(
            key(doorway.getX(), doorway.getZ()), switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$maker$MakerLayout$DoorKind[door.kind().ordinal()]) {
               case 1 -> DoorType.WITHER;
               case 2 -> DoorType.BLOOD;
               default -> DoorType.OPEN;
            }
         );
      }

      for (Room room : plan.rooms()) {
         for (BlockPos one : room.cells()) {
            for (BlockPos other : room.cells()) {
               if (sideBetween(one, other) >= 0) {
                  put(one, other, Link.CONNECTED);
               }
            }
         }
      }
   }

   private static void put(BlockPos from, BlockPos to, Link link) {
      int side = sideBetween(from, to);
      int back = sideBetween(to, from);
      if (side >= 0 && back >= 0) {
         ((Cell)sides.computeIfAbsent(key(from.getX(), from.getZ()), ignored -> new Cell())).sides[side] = link;
         ((Cell)sides.computeIfAbsent(key(to.getX(), to.getZ()), ignored -> new Cell())).sides[back] = link;
      }
   }

   private static long key(int x, int z) {
      return (long)x << 32 ^ z & 4294967295L;
   }

   public static void scan(BlockGetter level) {
      if (level != null) {
         for (int cx = 0; cx < 6; cx++) {
            for (int cz = 0; cz < 6; cz++) {
               int x = -185 + cx * 32;
               int z = -185 + cz * 32;
               if (DungeonMap.roomAtCell(new BlockPos(x, 0, z)) != null) {
                  Cell cell = (Cell)sides.computeIfAbsent(key(x, z), ignored -> new Cell());
                  if (WorldSlab.chunkLoaded(level, x, z)) {
                     if (cell.height < 0) {
                        cell.height = DungeonScanner.topLayer(level, new BlockPos(x, 0, z));
                     }

                     for (int side = 0; side < SIDES.length; side++) {
                        if (cell.sides[side] != Link.CONNECTED && cell.sides[side] != Link.DOOR) {
                           int doorX = x + SIDES[side][0];
                           int doorZ = z + SIDES[side][1];
                           if (WorldSlab.chunkLoaded(level, doorX, doorZ)) {
                              cell.sides[side] = read(level, doorX, doorZ, cell.height);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static Link read(BlockGetter level, int doorX, int doorZ, int height) {
      if (!level.getBlockState(new BlockPos(doorX, height, doorZ)).isAir()) {
         return Link.CONNECTED;
      } else {
         return !level.getBlockState(new BlockPos(doorX, 68, doorZ)).isAir() ? Link.DOOR : Link.NONE;
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static Link link(BlockPos cell, int side) {
      Cell found = (Cell)sides.get(key(cell.getX(), cell.getZ()));
      Link read = found == null ? Link.UNKNOWN : found.sides[side];
      if (read != Link.UNKNOWN) {
         return read;
      } else {
         DungeonLayout$Tile tile = mapTile(doorwayOf(cell, side));
         if (tile == null) {
            return Link.UNKNOWN;
         } else {
            return switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$api$DungeonLayout$Kind[tile.kind().ordinal()]) {
               case 1 -> Link.DOOR;
               case 2 -> Link.CONNECTED;
               default -> Link.UNKNOWN;
            };
         }
      }
   }

   private static DungeonLayout$Tile mapTile(BlockPos at) {
      int column = Math.floorDiv(at.getX() - -185, 16);
      int row = Math.floorDiv(at.getZ() - -185, 16);
      return at.getX() == -185 + column * 16 && at.getZ() == -185 + row * 16 ? DungeonLayout.tileAt(column, row) : null;
   }

   public static Link link(BlockPos from, BlockPos to) {
      int side = sideBetween(from, to);
      return side < 0 ? Link.UNKNOWN : link(from, side);
   }

   public static int sideBetween(BlockPos from, BlockPos to) {
      int dx = to.getX() - from.getX();
      int dz = to.getZ() - from.getZ();

      for (int side = 0; side < SIDES.length; side++) {
         if (dx == SIDES[side][0] * 2 && dz == SIDES[side][1] * 2) {
            return side;
         }
      }

      return -1;
   }

   public static BlockPos doorwayOf(BlockPos cell, int side) {
      return new BlockPos(cell.getX() + SIDES[side][0], 0, cell.getZ() + SIDES[side][1]);
   }

   public static BlockPos face(BlockPos cell, int side) {
      return new BlockPos(
         cell.getX() + SIDES[side][0] - Integer.signum(SIDES[side][0]) * 2, 68, cell.getZ() + SIDES[side][1] - Integer.signum(SIDES[side][1]) * 2
      );
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static DoorType typeOf(ClientLevel level, BlockPos doorway) {
      if (level == null) {
         return DoorType.UNKNOWN;
      } else if (!WorldSlab.chunkLoaded(level, doorway.getX(), doorway.getZ())) {
         DoorType said = (DoorType)planned.get(key(doorway.getX(), doorway.getZ()));
         if (said != null) {
            return said;
         } else {
            DungeonLayout$Tile tile = mapTile(doorway);
            if (tile != null && tile.kind() == DungeonLayout$Kind.DOOR) {
               return switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$api$DungeonLayout$DoorKind[tile.door().ordinal()]) {
                  case 1 -> DoorType.WITHER;
                  case 2 -> DoorType.BLOOD;
                  case 3 -> DoorType.ENTRANCE;
                  default -> DoorType.OPEN;
               };
            } else {
               return DoorType.OPEN;
            }
         }
      } else {
         BlockPos at = new BlockPos(doorway.getX(), 69, doorway.getZ());
         Block block = level.getBlockState(at).getBlock();
         if (block == Blocks.COAL_BLOCK) {
            return DoorType.WITHER;
         } else if (block == Blocks.RED_TERRACOTTA) {
            return DoorType.BLOOD;
         } else if (block == Blocks.INFESTED_CHISELED_STONE_BRICKS) {
            return DoorType.ENTRANCE;
         } else {
            return level.getBlockState(at).isAir() ? DoorType.OPEN : DoorType.UNKNOWN;
         }
      }
   }

   public static boolean blocked(ClientLevel level, BlockPos doorway) {
      return typeOf(level, doorway) == DoorType.WITHER;
   }

   public static boolean passable(ClientLevel level, BlockPos cell, int side) {
      Link link = link(cell, side);
      return link == Link.DOOR ? !blocked(level, doorwayOf(cell, side)) : link == Link.CONNECTED;
   }

   public static String describe(ClientLevel level, List<BlockPos> cells) {
      StringBuilder out = new StringBuilder();

      for (BlockPos cell : cells) {
         for (int side = 0; side < SIDES.length; side++) {
            BlockPos doorway = doorwayOf(cell, side);
            BlockPos next = new BlockPos(cell.getX() + SIDES[side][0] * 2, 0, cell.getZ() + SIDES[side][1] * 2);
            if (!cells.contains(next)) {
               Room beyond = DungeonMap.roomAtCell(next);
               out.append(out.isEmpty() ? "" : "; ")
                  .append(doorway.getX())
                  .append(',')
                  .append(doorway.getZ())
                  .append(' ')
                  .append(link(cell, side))
                  .append('/')
                  .append(typeOf(level, doorway))
                  .append(" -> ")
                  .append(beyond == null ? "unscanned" : beyond.data().name());
            }
         }
      }

      return out.isEmpty() ? "no neighbouring cells" : out.toString();
   }
}
