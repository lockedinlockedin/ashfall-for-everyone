package com.notmeower.client.impl.dungeon.api;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomData;
import com.notmeower.client.impl.dungeon.rooms.RoomRotation;
import com.notmeower.client.impl.dungeon.rooms.RoomShape;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.dungeon.rooms.Rooms;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class DungeonScanner {
   public static final String DEBUG = "dungeon";
   private static final int GRID_ORIGIN = -185;
   private static final int GRID_STEP_SHIFT = 5;
   public static final int DUNGEON_FLOOR = 69;
   private static final int FLOOR_Y = 11;
   private static final int CEILING_Y = 140;
   private static final int SCAN_FROM_Y = 160;
   private static final Set<Block> IGNORED = Set.of(Blocks.OAK_PLANKS, Blocks.TRAPPED_CHEST, Blocks.CHEST);
   private static final DungeonScanner LISTENER = new DungeonScanner();
   private static Room current;
   private static BlockPos lastCell;
   private static boolean forced;
   private static final int UNKNOWN_ROOF_MIN = 79;
   private static final int MAX_ROOM_CELLS = 4;
   private static volatile int columns = 6;

   private DungeonScanner() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      tick();
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      reset();
      DungeonMap.invalidate();
      DungeonLayout.reset();
   }

   public static Room current() {
      return current;
   }

   public static Room roomAt(ClientLevel level, BlockPos pos) {
      BlockPos cell = cellCentre(pos.getX(), pos.getZ());
      Room now = current;
      return now != null && now.cells().contains(cell) ? now : scan(level, cell);
   }

   public static void forceCurrent(Room room) {
      current = room;
      forced = room != null;
   }

   public static void reset() {
      current = null;
      lastCell = null;
      forced = false;
   }

   public static void tick() {
      if (!forced) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         ClientLevel level = minecraft.level;
         if (self != null && level != null && LocationUtils.isCurrentArea(Island.DUNGEON)) {
            BlockPos cell = cellCentre((int)Math.floor(self.getX()), (int)Math.floor(self.getZ()));
            if (!cell.equals(lastCell) || current == null || !whole(current)) {
               lastCell = cell;
               Room found = DungeonMap.roomAtCell(cell);
               if (found == null) {
                  found = resolve(level, cell);
               }

               if (found == null || !found.sameAs(current) || !whole(current) && whole(found)) {
                  current = found;
                  if (current == null) {
                     Debug.state("dungeon", "room", "unknown at cell " + cell.getX() + "," + cell.getZ());
                  } else {
                     Debug.chat(
                        "dungeon",
                        "room: "
                           + current.data().name()
                           + " ("
                           + current.data().shape().id()
                           + ", "
                           + current.rotation()
                           + ") clay "
                           + current.clayPos().toShortString()
                           + ", floor 69"
                     );
                  }
               }
            }
         } else {
            reset();
         }
      }
   }

   public static Room resolve(BlockGetter level, BlockPos cell) {
      Room room = scan(level, cell);
      return room != null ? room : throughNeighbour(level, cell);
   }

   private static Room throughNeighbour(BlockGetter level, BlockPos cell) {
      if (!onGrid(cell)) {
         return null;
      } else {
         int step = 32;

         for (BlockPos next : List.of(cell.offset(step, 0, 0), cell.offset(-step, 0, 0), cell.offset(0, 0, step), cell.offset(0, 0, -step))) {
            if (onGrid(next) && WorldSlab.chunkLoaded(level, next.getX(), next.getZ())) {
               Room room = scan(level, next);
               if (room != null && room.data().type() != RoomType.UNKNOWN && room.cells().contains(cell)) {
                  return room;
               }
            }
         }

         return null;
      }
   }

   public static BlockPos cellCentre(int x, int z) {
      int cellX = x - -185 + 16 >> 5;
      int cellZ = z - -185 + 16 >> 5;
      return new BlockPos((cellX << 5) + -185, 0, (cellZ << 5) + -185);
   }

   public static Room scan(BlockGetter level, BlockPos cell) {
      int height = topLayer(level, cell);
      int core = coreAt(chunkAt(level, cell), cell, height);
      RoomData data = Rooms.forCore(core);
      if (data == null) {
         return unknownRoom(level, cell, height);
      } else {
         List<BlockPos> cells = new ArrayList(connectedCells(level, cell, data, height));
         cells.sort(Comparator.comparingInt(Vec3i::getX).thenComparingInt(Vec3i::getZ));
         Room unmarked = orientWithoutMarker(data, cells, height);
         if (unmarked != null) {
            return unmarked;
         } else {
            for (RoomRotation rotation : RoomRotation.values()) {
               if (rotation != RoomRotation.NONE) {
                  for (BlockPos member : cells) {
                     BlockPos corner = new BlockPos(member.getX() + rotation.x(), height, member.getZ() + rotation.z());
                     if (level.getBlockState(corner).getBlock() == Blocks.BLUE_TERRACOTTA && (cells.size() <= 1 || outerCorner(level, corner))) {
                        return new Room(data, rotation, corner, cells);
                     }
                  }
               }
            }

            return new Room(data, RoomRotation.NONE, cell.atY(height), cells);
         }
      }
   }

   public static Room orientWithoutMarker(RoomData data, List<BlockPos> cells, int height) {
      if ("Fairy".equals(data.name()) && !cells.isEmpty()) {
         BlockPos first = (BlockPos)cells.get(0);
         return new Room(data, RoomRotation.SOUTH, new BlockPos(first.getX() + RoomRotation.SOUTH.x(), height, first.getZ() + RoomRotation.SOUTH.z()), cells);
      } else {
         return null;
      }
   }

   private static boolean outerCorner(BlockGetter level, BlockPos corner) {
      for (int[] step : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
         Block beside = level.getBlockState(corner.offset(step[0], 0, step[1])).getBlock();
         if (beside != Blocks.AIR && beside != Blocks.BLUE_TERRACOTTA) {
            return false;
         }
      }

      return true;
   }

   private static BlockGetter columnSource(BlockGetter level, int x, int z) {
      return (BlockGetter)(level instanceof ClientLevel client ? client.getChunk(x >> 4, z >> 4) : level);
   }

   private static BlockGetter chunkAt(BlockGetter level, BlockPos cell) {
      return columnSource(level, cell.getX(), cell.getZ());
   }

   private static List<BlockPos> connectedCells(BlockGetter level, BlockPos start, RoomData data, int height) {
      Set<BlockPos> found = new LinkedHashSet();
      Deque<BlockPos> pending = new ArrayDeque();
      pending.add(start);
      found.add(start);
      int step = 32;

      while (!pending.isEmpty() && found.size() < data.shape().cells()) {
         BlockPos at = (BlockPos)pending.removeFirst();

         for (BlockPos next : List.of(at.offset(step, 0, 0), at.offset(-step, 0, 0), at.offset(0, 0, step), at.offset(0, 0, -step))) {
            if (!found.contains(next) && found.size() < data.shape().cells() && WorldSlab.chunkLoaded(level, next.getX(), next.getZ())) {
               int core = coreAt(chunkAt(level, next), next, height);
               if (data.cores().contains(core) || Rooms.forCore(core) == null && roofedOver(level, at, next, height)) {
                  found.add(next);
                  pending.add(next);
               }
            }
         }
      }

      List<BlockPos> cells = new ArrayList(found);
      cells.sort(Comparator.comparingInt(Vec3i::getX).thenComparingInt(Vec3i::getZ));
      return cells;
   }

   static Room unknownRoom(BlockGetter level, BlockPos cell, int height) {
      if (height < 79) {
         return null;
      } else {
         List<BlockPos> cells = new ArrayList();
         Deque<BlockPos> pending = new ArrayDeque();
         cells.add(cell);
         pending.add(cell);
         int step = 32;

         while (!pending.isEmpty()) {
            BlockPos at = (BlockPos)pending.removeFirst();

            for (BlockPos next : List.of(at.offset(step, 0, 0), at.offset(-step, 0, 0), at.offset(0, 0, step), at.offset(0, 0, -step))) {
               if (onGrid(next)) {
                  if (!WorldSlab.chunkLoaded(level, next.getX(), next.getZ())) {
                     return null;
                  }

                  if (!cells.contains(next) && roofedOver(level, at, next, height)) {
                     if (Rooms.forCore(coreAt(chunkAt(level, next), next, height)) != null) {
                        return null;
                     }

                     if (cells.size() >= 4) {
                        return null;
                     }

                     cells.add(next);
                     pending.add(next);
                  }
               }
            }
         }

         cells.sort(Comparator.comparingInt(Vec3i::getX).thenComparingInt(Vec3i::getZ));
         BlockPos first = (BlockPos)cells.get(0);
         RoomData data = new RoomData("Unknown room " + first.getX() + "," + first.getZ(), RoomType.UNKNOWN, List.of(), shapeOf(cells), 0, 0, 0, List.of());
         return new Room(data, RoomRotation.NONE, cell.atY(height), cells);
      }
   }

   public static void columns(int count) {
      columns = Math.max(6, count);
   }

   private static boolean onGrid(BlockPos cell) {
      int span = 160;
      return cell.getX() >= -185 && cell.getX() <= -185 + (columns - 1 << 5) && cell.getZ() >= -185 && cell.getZ() <= -185 + span;
   }

   static RoomShape shapeOf(List<BlockPos> cells) {
      boolean line = cells.stream().allMatch(c -> c.getX() == ((BlockPos)cells.get(0)).getX())
         || cells.stream().allMatch(c -> c.getZ() == ((BlockPos)cells.get(0)).getZ());

      return switch (cells.size()) {
         case 1 -> RoomShape.ONE_BY_ONE;
         case 2 -> RoomShape.ONE_BY_TWO;
         case 3 -> line ? RoomShape.ONE_BY_THREE : RoomShape.L;
         default -> line ? RoomShape.ONE_BY_FOUR : RoomShape.TWO_BY_TWO;
      };
   }

   private static boolean roofedOver(BlockGetter level, BlockPos from, BlockPos next, int height) {
      int gapX = (from.getX() + next.getX()) / 2;
      int gapZ = (from.getZ() + next.getZ()) / 2;
      return height > 11 && !level.getBlockState(new BlockPos(gapX, height, gapZ)).isAir();
   }

   public static boolean whole(Room room) {
      return room != null && (room.located() || room.data().type() == RoomType.UNKNOWN) && room.cells().size() == room.data().shape().cells();
   }

   public static int coreAt(BlockGetter level, BlockPos cell) {
      BlockGetter chunk = columnSource(level, cell.getX(), cell.getZ());
      return coreAt(chunk, cell, topLayer(level, cell));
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
   public static int topLayer(BlockGetter level, BlockPos cell) {
      BlockGetter chunk = columnSource(level, cell.getX(), cell.getZ());
      MutableBlockPos cursor = new MutableBlockPos();

      for (int y = 160; y > 11; y--) {
         cursor.set(cell.getX(), y, cell.getZ());
         BlockState state = chunk.getBlockState(cursor);
         if (!state.isAir()) {
            return state.getBlock() == Blocks.GOLD_BLOCK ? y - 1 : y;
         }
      }

      return 0;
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
   public static int roofAt(BlockGetter level, BlockPos column) {
      BlockGetter chunk = columnSource(level, column.getX(), column.getZ());
      MutableBlockPos cursor = new MutableBlockPos();

      for (int y = 160; y > 11; y--) {
         cursor.set(column.getX(), y, column.getZ());
         BlockState state = chunk.getBlockState(cursor);
         if (!state.isAir() && state.getBlock() != Blocks.GOLD_BLOCK) {
            return y;
         }
      }

      return 0;
   }

   public static int coreAt(BlockGetter chunk, BlockPos cell, int roomHeight) {
      StringBuilder out = new StringBuilder(150);
      int clamped = Math.max(11, Math.min(140, roomHeight));
      out.append("0".repeat(140 - clamped));
      MutableBlockPos cursor = new MutableBlockPos();
      int bedrock = 0;

      for (int y = clamped; y > 11; y--) {
         cursor.set(cell.getX(), y, cell.getZ());
         Block block = chunk.getBlockState(cursor).getBlock();
         if (block == Blocks.AIR && bedrock >= 2 && y < 69) {
            out.append("0".repeat(y - 11));
            break;
         }

         if (block == Blocks.BEDROCK) {
            bedrock++;
         } else {
            bedrock = 0;
            if (IGNORED.contains(block)) {
               continue;
            }
         }

         out.append(block);
      }

      return out.toString().hashCode();
   }
}
