package com.notmeower.client.impl.dungeon.api;

import com.notmeower.client.commons.Debug;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonLayout.Blob;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomData;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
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
public final class DungeonLayout {
   public static final int ORIGIN = -185;
   public static final int STEP = 32;
   public static final int CELLS = 6;
   public static final int TILE = 16;
   public static final int TILES = 11;
   private static final int DOOR_Y = 69;
   private static int width = 11;
   private static DungeonLayout.Tile[] GRID = new DungeonLayout.Tile[121];
   private static RoomData[] NAMES = new RoomData[121];
   private static boolean[] OPENED = new boolean[121];
   private static boolean[] SEPARATED = new boolean[121];
   private static int window = -1;
   private static List<Blob> blobs = List.of();
   private static int minColumn;
   private static int minRow;
   private static int maxColumn;
   private static int maxRow;
   private static boolean dirty = true;
   private static boolean cheater;
   private static int[] canvasUsed;
   private static int revision;
   private static volatile int wanted = 11;

   public static int revision() {
      return revision;
   }

   private DungeonLayout() {
   }

   public static void cheater(boolean on) {
      if (cheater != on) {
         cheater = on;
         dirty = true;
      }
   }

   public static boolean cheating() {
      return cheater;
   }

   public static boolean shown(DungeonLayout.Tile tile) {
      return tile.present() && (cheater || tile.state() != DungeonLayout.State.UNDISCOVERED);
   }

   public static boolean inDungeon() {
      return LocationUtils.isCurrentArea(Island.DUNGEON);
   }

   public static boolean ready() {
      return !blobs.isEmpty();
   }

   public static DungeonLayout.Tile[] tiles() {
      return GRID;
   }

   public static int width() {
      return width;
   }

   public static DungeonLayout.Tile tileAt(int column, int row) {
      return column >= 0 && row >= 0 && column < width && row < 11 ? GRID[row * width + column] : null;
   }

   public static List<Blob> blobs() {
      return blobs;
   }

   public static Blob here() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         return null;
      } else {
         int column = tileIndex(minecraft.player.getX());
         int row = tileIndex(minecraft.player.getZ());

         for (Blob blob : blobs) {
            for (DungeonLayout.Tile tile : blob.tiles()) {
               if (tile.column() == column && tile.row() == row) {
                  return blob;
               }
            }
         }

         return null;
      }
   }

   public static int tileIndex(double world) {
      return (int)Math.floor((world - -185.0 + 16.0) / 32.0) * 2;
   }

   public static int minColumn() {
      return minColumn;
   }

   public static int minRow() {
      return minRow;
   }

   public static int maxColumn() {
      return maxColumn;
   }

   public static int maxRow() {
      return maxRow;
   }

   public static void reset() {
      MapDecoder.reset();
      fit();
      clearGrid();
      Arrays.fill(NAMES, null);
      blobs = List.of();
      minColumn = 0;
      minRow = 0;
      maxColumn = 0;
      maxRow = 0;
      canvasUsed = null;
      window = -1;
      dirty = true;
   }

   static void forget() {
      clearGrid();
      blobs = List.of();
      dirty = true;
   }

   private static void clearGrid() {
      Arrays.fill(OPENED, false);
      Arrays.fill(SEPARATED, false);

      for (int column = 0; column < width; column++) {
         for (int row = 0; row < 11; row++) {
            GRID[row * width + column] = DungeonLayout.Tile.empty(column, row);
         }
      }
   }

   public static void columns(int cells) {
      wanted = 2 * Math.max(6, cells) - 1;
   }

   private static void fit() {
      int want = wanted;
      if (want != width) {
         width = want;
         GRID = new DungeonLayout.Tile[width * 11];
         NAMES = new RoomData[width * 11];
         OPENED = new boolean[width * 11];
         SEPARATED = new boolean[width * 11];
         clearGrid();
         blobs = List.of();
         window = -1;
         dirty = true;
      }
   }

   private static int windowAt(double playerX) {
      return width <= 11 ? -1 : Math.max(0, Math.min(width - 11, tileIndex(playerX) - 4));
   }

   public static void tick() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel slid = minecraft.level;
      if (slid instanceof ClientLevel && minecraft.player != null && inDungeon()) {
         fit();
         int slidx = windowAt(minecraft.player.getX());
         if (slidx != window) {
            window = slidx;
            dirty = true;
         }

         DungeonMap.scan(slid);
         takeScan(slid);
         DungeonLayout.Tile[] painted = MapDecoder.read();
         if (painted != null) {
            merge(painted);
         }

         openWitherDoors(slid);
         int[] canvas = MapDecoder.canvas();
         if (!Arrays.equals(canvas, canvasUsed)) {
            dirty = true;
         }

         if (dirty) {
            dirty = false;
            rebuild();
         }

         int named = 0;

         for (Blob blob : blobs) {
            if (blob.named()) {
               named++;
            }
         }

         Debug.state("dungeon", "map", MapDecoder.describe() + ", rooms=" + named + "/" + blobs.size() + " named");
      }
   }

   public static void merge(DungeonLayout.Tile[] painted) {
      for (DungeonLayout.Tile fresh : painted) {
         if (fresh.column() < width) {
            int index = fresh.row() * width + fresh.column();
            DungeonLayout.Tile known = GRID[index];
            if (fresh.present() && (!SEPARATED[index] || fresh.kind() != DungeonLayout.Kind.ROOM)) {
               if (!known.present()) {
                  GRID[index] = fresh;
                  dirty = true;
               } else {
                  boolean puzzle = known.type() == RoomType.PUZZLE || fresh.type() == RoomType.PUZZLE;
                  DungeonLayout.State state = !puzzle && fresh.state().ordinal() <= known.state().ordinal() ? known.state() : fresh.state();
                  DungeonLayout.DoorKind door = OPENED[index]
                     ? DungeonLayout.DoorKind.NORMAL
                     : (
                        known.door() != DungeonLayout.DoorKind.WITHER && fresh.door() != DungeonLayout.DoorKind.WITHER
                           ? fresh.door()
                           : DungeonLayout.DoorKind.WITHER
                     );
                  DungeonLayout.Tile merged = new DungeonLayout.Tile(fresh.column(), fresh.row(), fresh.kind(), fresh.type(), door, state);
                  if (!merged.equals(known)) {
                     GRID[index] = merged;
                     dirty = true;
                  }
               }
            }
         }
      }
   }

   private static void openWitherDoors(ClientLevel level) {
      for (int index = 0; index < GRID.length; index++) {
         DungeonLayout.Tile tile = GRID[index];
         if (!OPENED[index] && tile.kind() == DungeonLayout.Kind.DOOR && tile.door() == DungeonLayout.DoorKind.WITHER) {
            int x = tile.worldX();
            int z = tile.worldZ();
            if (WorldSlab.chunkLoaded(level, x, z) && level.getBlockState(new BlockPos(x, 69, z)).getBlock() != Blocks.COAL_BLOCK) {
               OPENED[index] = true;
               GRID[index] = DungeonLayout.Tile.door(tile.column(), tile.row(), DungeonLayout.DoorKind.NORMAL, tile.state());
               dirty = true;
            }
         }
      }
   }

   private static void takeScan(ClientLevel level) {
      for (int column = 0; column < width; column += 2) {
         for (int row = 0; row < 11; row += 2) {
            int index = row * width + column;
            Room room = DungeonMap.roomAtCell(new BlockPos(-185 + column * 16, 0, -185 + row * 16));
            if (room != null && room.data().type() != RoomType.UNKNOWN) {
               if (NAMES[index] != room.data()) {
                  NAMES[index] = room.data();
                  dirty = true;
               }

               put(index, DungeonLayout.Tile.room(column, row, room.data().type(), DungeonLayout.State.UNDISCOVERED));
               joins(room, column, row);
               doors(level, room, column, row);
            }
         }
      }
   }

   private static void joins(Room room, int column, int row) {
      for (BlockPos other : room.cells()) {
         int otherColumn = (other.getX() - -185) / 16;
         int otherRow = (other.getZ() - -185) / 16;
         if (otherColumn >= 0 && otherColumn < width && otherRow >= 0 && otherRow < 11) {
            int away = Math.abs(otherColumn - column) + Math.abs(otherRow - row);
            if ((away == 2 || away == 4)
               && (away != 4 || otherColumn != column && otherRow != row)
               && (away != 4 || holds(room, otherColumn, row) && holds(room, column, otherRow))) {
               int betweenColumn = (column + otherColumn) / 2;
               int betweenRow = (row + otherRow) / 2;
               put(betweenRow * width + betweenColumn, DungeonLayout.Tile.room(betweenColumn, betweenRow, room.data().type(), DungeonLayout.State.UNDISCOVERED));
            }
         }
      }
   }

   private static boolean holds(Room room, int column, int row) {
      for (BlockPos cell : room.cells()) {
         if ((cell.getX() - -185) / 16 == column && (cell.getZ() - -185) / 16 == row) {
            return true;
         }
      }

      return false;
   }

   private static void doors(ClientLevel level, Room room, int column, int row) {
      for (int[] step : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
         int nextColumn = column + step[0];
         int nextRow = row + step[1];
         if (nextColumn >= 0 && nextRow >= 0 && nextColumn < width && nextRow < 11) {
            BlockPos cell = new BlockPos(-185 + column * 16, 0, -185 + row * 16);
            BlockPos next = new BlockPos(-185 + nextColumn * 16, 0, -185 + nextRow * 16);
            Room beyond = DungeonMap.roomAtCell(next);
            DungeonLayout.Tile mapTile = GRID[nextRow * width + nextColumn];
            if (beyond != room
               && (beyond != null || mapTile.kind() == DungeonLayout.Kind.ROOM)
               && !GRID[(row + nextRow) / 2 * width + (column + nextColumn) / 2].present()
               && DungeonMap.connected(level, cell, next)) {
               int doorColumn = (column + nextColumn) / 2;
               int doorRow = (row + nextRow) / 2;
               put(
                  doorRow * width + doorColumn,
                  DungeonLayout.Tile.door(
                     doorColumn, doorRow, doorAt(level, (cell.getX() + next.getX()) / 2, (cell.getZ() + next.getZ()) / 2), DungeonLayout.State.UNDISCOVERED
                  )
               );
            }
         }
      }
   }

   public static DungeonLayout.DoorKind doorAt(ClientLevel level, int x, int z) {
      BlockPos at = new BlockPos(x, 69, z);
      if (!WorldSlab.chunkLoaded(level, at.getX(), at.getZ())) {
         return DungeonLayout.DoorKind.NORMAL;
      } else {
         Block block = level.getBlockState(at).getBlock();
         if (block == Blocks.COAL_BLOCK) {
            return DungeonLayout.DoorKind.WITHER;
         } else if (block == Blocks.INFESTED_CHISELED_STONE_BRICKS) {
            return DungeonLayout.DoorKind.ENTRANCE;
         } else {
            return block == Blocks.RED_TERRACOTTA ? DungeonLayout.DoorKind.BLOOD : DungeonLayout.DoorKind.NORMAL;
         }
      }
   }

   public static void paint(Room room, DungeonLayout.State state) {
      fit();
      boolean puzzle = room.data().type() == RoomType.PUZZLE;
      Set<Integer> cells = new HashSet();

      for (BlockPos cell : room.cells()) {
         int column = (cell.getX() - -185) / 16;
         int row = (cell.getZ() - -185) / 16;
         if (column >= 0 && column < width && row >= 0 && row < 11) {
            cells.add(row * width + column);
         }
      }

      Set<Integer> tiles = new HashSet(cells);

      for (int a : cells) {
         for (int b : cells) {
            int dc = b % width - a % width;
            int dr = b / width - a / width;
            if (Math.abs(dc) + Math.abs(dr) == 2) {
               tiles.add(a + dr / 2 * width + dc / 2);
            } else if (dc == 2 && dr == 2 && cells.contains(a + 2) && cells.contains(a + 2 * width)) {
               tiles.add(a + width + 1);
            }
         }
      }

      for (int index : tiles) {
         DungeonLayout.Tile known = GRID[index];
         DungeonLayout.Tile fresh = known.present()
            ? new DungeonLayout.Tile(known.column(), known.row(), known.kind(), known.type(), known.door(), state)
            : DungeonLayout.Tile.room(index % width, index / width, room.data().type(), state);
         if (!known.present() || puzzle || state.ordinal() > known.state().ordinal()) {
            GRID[index] = fresh;
            dirty = true;
         }
      }

      if (state.ordinal() >= DungeonLayout.State.DISCOVERED.ordinal()) {
         for (int indexx : cells) {
            int column = indexx % width;
            int row = indexx / width;

            for (int[] step : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
               int doorColumn = column + step[0];
               int doorRow = row + step[1];
               if (doorColumn >= 0 && doorRow >= 0 && doorColumn < width && doorRow < 11) {
                  DungeonLayout.Tile door = GRID[doorRow * width + doorColumn];
                  if (door.kind() == DungeonLayout.Kind.DOOR && door.state().ordinal() < DungeonLayout.State.DISCOVERED.ordinal()) {
                     GRID[doorRow * width + doorColumn] = new DungeonLayout.Tile(
                        door.column(), door.row(), door.kind(), door.type(), door.door(), DungeonLayout.State.DISCOVERED
                     );
                     dirty = true;
                  }
               }
            }
         }
      }
   }

   private static void put(int index, DungeonLayout.Tile tile) {
      if (!GRID[index].present()) {
         GRID[index] = tile;
         dirty = true;
      }
   }

   public static void paintForTest(DungeonLayout.Tile[] tiles, Map<Integer, RoomData> names) {
      reset();
      System.arraycopy(tiles, 0, GRID, 0, GRID.length);

      for (Map$Entry<Integer, RoomData> entry : names.entrySet()) {
         NAMES[entry.getKey()] = entry.getValue();
      }

      rebuild();
   }

   private static void separate() {
      for (int column = 0; column < width; column++) {
         for (int row = 0; row < 11; row++) {
            boolean alongX = (column & 1) == 1 && (row & 1) == 0;
            boolean alongZ = (column & 1) == 0 && (row & 1) == 1;
            if (alongX || alongZ) {
               int index = row * width + column;
               RoomData before = NAMES[alongX ? index - 1 : index - width];
               RoomData after = NAMES[alongX ? index + 1 : index + width];
               SEPARATED[index] = before != null && after != null && before != after;
               if (SEPARATED[index] && GRID[index].kind() == DungeonLayout.Kind.ROOM) {
                  GRID[index] = DungeonLayout.Tile.empty(column, row);
               }
            }
         }
      }
   }

   private static void rebuild() {
      revision++;
      canvasUsed = MapDecoder.canvas();
      separate();
      List<Blob> found = new ArrayList();
      boolean[] taken = new boolean[GRID.length];
      int lowColumn = Integer.MAX_VALUE;
      int lowRow = Integer.MAX_VALUE;
      int highColumn = Integer.MIN_VALUE;
      int highRow = Integer.MIN_VALUE;

      for (DungeonLayout.Tile tile : GRID) {
         if (shown(tile)) {
            lowColumn = Math.min(lowColumn, tile.column());
            lowRow = Math.min(lowRow, tile.row());
            highColumn = Math.max(highColumn, tile.column());
            highRow = Math.max(highRow, tile.row());
            if (tile.kind() == DungeonLayout.Kind.ROOM && !taken[tile.row() * width + tile.column()]) {
               found.add(gather(tile, taken));
            }
         }
      }

      if (found.isEmpty()) {
         blobs = List.of();
      } else {
         if (canvasUsed != null) {
            minColumn = 0;
            minRow = 0;
            maxColumn = canvasUsed[0];
            maxRow = canvasUsed[1];
         } else {
            minColumn = lowColumn;
            minRow = lowRow;
            maxColumn = highColumn;
            maxRow = highRow;
         }

         if (window >= 0) {
            minColumn = window;
            maxColumn = window + 11 - 1;
            minRow = 0;
            maxRow = 10;
         }

         blobs = List.copyOf(found);
      }
   }

   private static Blob gather(DungeonLayout.Tile start, boolean[] taken) {
      List<DungeonLayout.Tile> members = new ArrayList();
      Deque<DungeonLayout.Tile> pending = new ArrayDeque();
      pending.add(start);
      taken[start.row() * width + start.column()] = true;
      RoomData mine = NAMES[start.row() * width + start.column()];

      while (!pending.isEmpty()) {
         DungeonLayout.Tile at = (DungeonLayout.Tile)pending.removeFirst();
         members.add(at);

         for (int[] step : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int column = at.column() + step[0];
            int row = at.row() + step[1];
            if (column >= 0 && row >= 0 && column < width && row < 11) {
               int index = row * width + column;
               DungeonLayout.Tile next = GRID[index];
               if (!taken[index] && next.kind() == DungeonLayout.Kind.ROOM && shown(next)) {
                  RoomData theirs = NAMES[index];
                  if (mine == null || theirs == null || theirs == mine) {
                     if (mine == null) {
                        mine = theirs;
                     }

                     taken[index] = true;
                     pending.add(next);
                  }
               }
            }
         }
      }

      int lowColumn = Integer.MAX_VALUE;
      int lowRow = Integer.MAX_VALUE;
      int highColumn = Integer.MIN_VALUE;
      int highRow = Integer.MIN_VALUE;
      RoomType type = RoomType.UNKNOWN;
      DungeonLayout.State state = DungeonLayout.State.UNDISCOVERED;
      boolean failed = false;
      RoomData data = null;

      for (DungeonLayout.Tile member : members) {
         lowColumn = Math.min(lowColumn, member.column());
         lowRow = Math.min(lowRow, member.row());
         highColumn = Math.max(highColumn, member.column());
         highRow = Math.max(highRow, member.row());
         if (member.cell()) {
            if (type == RoomType.UNKNOWN) {
               type = member.type();
            }

            if (member.state() == DungeonLayout.State.FAILED) {
               failed = true;
            }

            if (member.state().ordinal() > state.ordinal()) {
               state = member.state();
            }

            if (data == null) {
               data = NAMES[member.row() * width + member.column()];
            }
         }
      }

      if (data != null) {
         type = data.type();
      }

      List<String> words = new ArrayList();
      if (data != null) {
         for (String word : data.name().split(" ")) {
            if (!word.isEmpty()) {
               words.add(word);
            }
         }
      }

      return new Blob(type, failed ? DungeonLayout.State.FAILED : state, data, members, words, lowColumn, lowRow, highColumn, highRow, centreOf(members));
   }

   private static DungeonLayout.Tile centreOf(List<DungeonLayout.Tile> members) {
      double sumColumn = 0.0;
      double sumRow = 0.0;
      int cells = 0;

      for (DungeonLayout.Tile member : members) {
         if (member.cell()) {
            sumColumn += member.column();
            sumRow += member.row();
            cells++;
         }
      }

      DungeonLayout.Tile best = (DungeonLayout.Tile)members.get(0);
      if (cells == 0) {
         return best;
      } else {
         double midColumn = sumColumn / cells;
         double midRow = sumRow / cells;
         double bestDistance = Double.MAX_VALUE;

         for (DungeonLayout.Tile memberx : members) {
            if (memberx.cell()) {
               double dx = memberx.column() - midColumn;
               double dz = memberx.row() - midRow;
               double distance = dx * dx + dz * dz;
               if (distance < bestDistance) {
                  bestDistance = distance;
                  best = memberx;
               }
            }
         }

         return best;
      }
   }

   static {
      clearGrid();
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
   public static enum DoorKind {
      NORMAL,
      WITHER,
      BLOOD,
      ENTRANCE;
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
   public static enum Kind {
      EMPTY,
      ROOM,
      DOOR;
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
   public static enum State {
      UNDISCOVERED,
      UNOPENED,
      FAILED,
      DISCOVERED,
      CLEARED,
      COMPLETED;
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
   public record Tile(int column, int row, DungeonLayout.Kind kind, RoomType type, DungeonLayout.DoorKind door, DungeonLayout.State state) {
      public static DungeonLayout.Tile empty(int column, int row) {
         return new DungeonLayout.Tile(column, row, DungeonLayout.Kind.EMPTY, RoomType.UNKNOWN, DungeonLayout.DoorKind.NORMAL, DungeonLayout.State.UNDISCOVERED);
      }

      public static DungeonLayout.Tile room(int column, int row, RoomType type, DungeonLayout.State state) {
         return new DungeonLayout.Tile(column, row, DungeonLayout.Kind.ROOM, type, DungeonLayout.DoorKind.NORMAL, state);
      }

      public static DungeonLayout.Tile door(int column, int row, DungeonLayout.DoorKind door, DungeonLayout.State state) {
         return new DungeonLayout.Tile(column, row, DungeonLayout.Kind.DOOR, RoomType.UNKNOWN, door, state);
      }

      public boolean present() {
         return this.kind != DungeonLayout.Kind.EMPTY;
      }

      public boolean cell() {
         return this.kind == DungeonLayout.Kind.ROOM && (this.column & 1) == 0 && (this.row & 1) == 0;
      }

      public int worldX() {
         return -185 + this.column * 16;
      }

      public int worldZ() {
         return -185 + this.row * 16;
      }
   }
}
