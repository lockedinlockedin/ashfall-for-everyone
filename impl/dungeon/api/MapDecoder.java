package com.notmeower.client.impl.dungeon.api;

import com.mojang.authlib.GameProfile;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.impl.dungeon.api.MapDecoder.1;
import com.notmeower.client.impl.dungeon.api.MapDecoder.Marker;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.utils.SkinHeads;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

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
public final class MapDecoder {
   private static final int SIZE = 128;
   private static final int CONNECTOR = 4;
   private static final int SMALL_ROOM = 16;
   private static final int LARGE_ROOM = 18;
   private static final int ENTRANCE_GREEN = 30;
   private static final int MIN_ENTRANCE_RUN = 16;
   private static final int SIDE_PROBE = 4;
   private static int roomPixels = -1;
   private static int cornerX;
   private static int cornerY;
   private static boolean anchored;
   private static String status = "no dungeon map in the inventory";
   private static MapId source;
   private static final int RETRY_TICKS = 20;
   private static int retryIn;
   private static List<Marker> markers = List.of();
   private static long readNanos;
   private static final double SAME_PLAYER = 8.0;
   private static final double SAME_TEAMMATE = 12.0;
   private static MapId found;

   private MapDecoder() {
   }

   public static void reset() {
      readNanos = 0L;
      roomPixels = -1;
      cornerX = 0;
      cornerY = 0;
      anchored = false;
      retryIn = 0;
      markers = List.of();
      source = null;
      status = "no dungeon map in the inventory";
   }

   private static boolean calibrated() {
      return roomPixels > 0;
   }

   public static DungeonLayout$Tile[] read() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         ClientLevel data = minecraft.level;
         if (data instanceof ClientLevel) {
            MapItemSavedData datax = mapData(data, self);
            if (datax == null) {
               markers = List.of();
               status = "no dungeon map in the inventory";
               return null;
            }

            if (!found.equals(source)) {
               DungeonLayout.reset();
               source = found;
            }

            byte[] colors = datax.colors;
            if (!anchored && retryIn-- <= 0) {
               retryIn = 20;
               calibrate(colors);
            }

            if (!calibrated()) {
               markers = List.of();
               return null;
            }

            takeMarkers(datax, self, data);
            readNanos = System.nanoTime();
            return parse(colors, roomPixels, cornerX, cornerY);
         }
      }

      return null;
   }

   public static boolean live() {
      return readNanos != 0L && System.nanoTime() - readNanos < 2000000000L;
   }

   private static double tileX(double pixel) {
      return lattice(pixel - cornerX);
   }

   private static double tileY(double pixel) {
      return lattice(pixel - cornerY);
   }

   private static double lattice(double offset) {
      int pitch = roomPixels + 4;
      double cell = Math.floor(offset / pitch);
      double within = offset - cell * pitch;
      return within < roomPixels ? cell * 2.0 + within / roomPixels : cell * 2.0 + 1.0 + (within - roomPixels) / 4.0;
   }

   public static List<Marker> markers() {
      return markers;
   }

   private static void takeMarkers(MapItemSavedData data, LocalPlayer self, ClientLevel level) {
      List<double[]> spots = new ArrayList();

      for (MapDecoration decoration : data.getDecorations()) {
         spots.add(new double[]{world(tileX((decoration.x() + 128.0) / 2.0)), world(tileY((decoration.y() + 128.0) / 2.0)), decoration.rot() * 22.5 + 180.0});
      }

      int mine = nearest(spots, self.getX(), self.getZ(), 8.0);
      if (mine >= 0) {
         spots.remove(mine);
      }

      String selfName = self.getGameProfile().name();
      List<DungeonTeam$Member> team = new ArrayList(5);

      for (DungeonTeam$Member member : DungeonTeam.members()) {
         if (!member.dead() && !member.name().equalsIgnoreCase(selfName)) {
            team.add(member);
         }
      }

      String[] named = new String[spots.size()];
      if (spots.size() == team.size()) {
         for (int i = 0; i < named.length; i++) {
            named[i] = ((DungeonTeam$Member)team.get(i)).name();
         }
      }

      Player[] seen = new Player[spots.size()];
      boolean orderWrong = false;

      for (Player player : level.players()) {
         if (player != self) {
            DungeonTeam$Member memberx = DungeonTeam.byName(player.getGameProfile().name());
            if (memberx != null) {
               int at = nearest(spots, player.getX(), player.getZ(), 12.0);
               if (at >= 0 && seen[at] == null) {
                  seen[at] = player;
                  if (named[at] != null && !named[at].equalsIgnoreCase(memberx.name())) {
                     orderWrong = true;
                  }
               }
            }
         }
      }

      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      List<Marker> out = new ArrayList(spots.size());

      for (int i = 0; i < spots.size(); i++) {
         double[] spot = (double[])spots.get(i);
         Player playerx = seen[i];
         if (playerx != null) {
            GameProfile profile = playerx.getGameProfile();
            out.add(
               new Marker(
                  playerx.getX(),
                  playerx.getZ(),
                  playerx.getYRot() + 180.0F,
                  profile.name(),
                  profile.id() == null ? null : profile.id().toString(),
                  SkinHeads.urlFrom(profile)
               )
            );
         } else {
            String name = orderWrong ? null : named[i];
            PlayerInfo info = name != null && connection != null ? connection.getPlayerInfoIgnoreCase(name) : null;
            GameProfile profile = info == null ? null : info.getProfile();
            out.add(
               new Marker(
                  spot[0],
                  spot[1],
                  (float)spot[2],
                  name,
                  profile != null && profile.id() != null ? profile.id().toString() : null,
                  profile == null ? null : SkinHeads.urlFrom(profile)
               )
            );
         }
      }

      markers = List.copyOf(out);
   }

   private static int nearest(List<double[]> spots, double x, double z, double reach) {
      int best = -1;
      double bestDistance = Double.MAX_VALUE;

      for (int i = 0; i < spots.size(); i++) {
         double dx = ((double[])spots.get(i))[0] - x;
         double dz = ((double[])spots.get(i))[1] - z;
         if (!(Math.abs(dx) >= reach) && !(Math.abs(dz) >= reach)) {
            double distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
               bestDistance = distance;
               best = i;
            }
         }
      }

      return best;
   }

   private static double world(double index) {
      int band = (int)Math.floor(index);
      double across = index - band;
      int cell = Math.floorDiv(band, 2);
      return (band & 1) == 0 ? -185 + cell * 32 + (across - 0.5) * 31.0 : -185 + cell * 32 + 15.5 + across;
   }

   private static MapItemSavedData mapData(ClientLevel level, LocalPlayer self) {
      for (int slot = 0; slot < self.getInventory().getContainerSize(); slot++) {
         ItemStack stack = self.getInventory().getItem(slot);
         if (!stack.isEmpty()) {
            MapId id = (MapId)stack.get(DataComponents.MAP_ID);
            if (id != null) {
               MapItemSavedData data = level.getMapData(id);
               if (data != null && data.colors != null && data.colors.length == 16384) {
                  found = id;
                  return data;
               }
            }
         }
      }

      return null;
   }

   private static void calibrate(byte[] colors) {
      int wasSize = roomPixels;
      int wasX = cornerX;
      int wasY = cornerY;
      List<int[]> greens = measure(colors);
      if (greens.isEmpty()) {
         roomPixels = -1;
         status = "waiting for the entrance room to be painted on the map";
      } else {
         List<int[]> rooms = new ArrayList();

         for (int[] green : greens) {
            if (green[2] == 16 || green[2] == 18) {
               rooms.add(green);
            }
         }

         if (rooms.isEmpty()) {
            roomPixels = -1;
            status = "the entrance room measured " + ((int[])greens.get(0))[2] + " pixels, which is not a room size";
         } else {
            for (int[] cell : entranceCells()) {
               for (int[] greenx : rooms) {
                  int pitch = greenx[2] + 4;
                  int candidateX = greenx[0] - cell[0] * pitch;
                  int candidateY = greenx[1] - cell[1] * pitch;
                  if (candidateX >= 0 && candidateY >= 0 && candidateX < pitch && candidateY < pitch) {
                     boolean news = !anchored || wasSize != greenx[2] || wasX != candidateX || wasY != candidateY;
                     roomPixels = greenx[2];
                     cornerX = candidateX;
                     cornerY = candidateY;
                     anchored = true;
                     moved(wasSize, wasX, wasY);
                     status = String.format(
                        Locale.ROOT,
                        "room %dpx, corner %d,%d, greens=%d, anchored on the entrance at cell %d,%d",
                        roomPixels,
                        cornerX,
                        cornerY,
                        rooms.size(),
                        cell[0],
                        cell[1]
                     );
                     if (news) {
                        Logger.info("dungeon map: " + status);
                     }

                     return;
                  }
               }
            }

            int[] greenxx = (int[])rooms.get(0);
            roomPixels = greenxx[2];
            int pitch = greenxx[2] + 4;
            cornerX = greenxx[0] % pitch;
            cornerY = greenxx[1] % pitch;
            anchored = false;
            moved(wasSize, wasX, wasY);
            status = String.format(
               Locale.ROOT, "room %dpx, corner %d,%d, greens=%d, not yet anchored — waiting for the entrance room", roomPixels, cornerX, cornerY, rooms.size()
            );
         }
      }
   }

   private static void moved(int wasSize, int wasX, int wasY) {
      if (wasSize > 0 && (wasSize != roomPixels || wasX != cornerX || wasY != cornerY)) {
         DungeonLayout.forget();
      }
   }

   static List<int[]> measure(byte[] colors) {
      List<int[]> found = new ArrayList();

      for (int y = 0; y < 128; y++) {
         int run = 0;

         for (int x = 0; x <= 128; x++) {
            if (x < 128 && (colors[y * 128 + x] & 255) == 30) {
               run++;
            } else {
               if (run >= 16) {
                  int start = x - run;
                  if (y == 0 || (colors[(y - 1) * 128 + start] & 255) != 30) {
                     found.add(new int[]{start, y, run});
                  }
               }

               run = 0;
            }
         }
      }

      return found;
   }

   private static List<int[]> entranceCells() {
      List<int[]> found = new ArrayList();

      for (int cellX = 0; cellX < 6; cellX++) {
         for (int cellZ = 0; cellZ < 6; cellZ++) {
            Room room = DungeonMap.roomAtCell(new BlockPos(-185 + cellX * 32, 0, -185 + cellZ * 32));
            if (room != null && room.data().type() == RoomType.ENTRANCE) {
               found.add(new int[]{cellX, cellZ});
            }
         }
      }

      return found;
   }

   public static int[] canvas() {
      return !calibrated() ? null : new int[]{lastRoomIndex(roomPixels, cornerX), lastRoomIndex(roomPixels, cornerY)};
   }

   static int lastRoomIndex(int size, int start) {
      int half = size / 2;
      int step = half + 2;
      int last = (127 - start - half) / step;
      return Math.max(0, Math.min(10, last & -2));
   }

   static DungeonLayout$Tile[] parse(byte[] colors, int size, int startX, int startY) {
      DungeonLayout$Tile[] tiles = new DungeonLayout$Tile[121];
      int half = size / 2;
      int step = half + 2;

      for (int column = 0; column < 11; column++) {
         for (int row = 0; row < 11; row++) {
            int index = row * 11 + column;
            int pixelX = startX + half + column * step;
            int pixelY = startY + half + row * step;
            tiles[index] = pixelX < 128 && pixelY < 128 ? tileAt(colors, column, row, pixelX, pixelY, half) : DungeonLayout$Tile.empty(column, row);
         }
      }

      fillCorners(tiles);
      return tiles;
   }

   private static void fillCorners(DungeonLayout$Tile[] tiles) {
      for (int column = 1; column < 11; column += 2) {
         for (int row = 1; row < 11; row += 2) {
            int index = row * 11 + column;
            if (!tiles[index].present()) {
               DungeonLayout$Tile left = tiles[row * 11 + column - 1];
               DungeonLayout$Tile right = tiles[row * 11 + column + 1];
               DungeonLayout$Tile up = tiles[(row - 1) * 11 + column];
               DungeonLayout$Tile down = tiles[(row + 1) * 11 + column];
               if (left.kind() == DungeonLayout$Kind.ROOM
                  && right.kind() == DungeonLayout$Kind.ROOM
                  && up.kind() == DungeonLayout$Kind.ROOM
                  && down.kind() == DungeonLayout$Kind.ROOM) {
                  tiles[index] = DungeonLayout$Tile.room(column, row, left.type(), DungeonLayout$State.DISCOVERED);
               }
            }
         }
      }
   }

   private static DungeonLayout$Tile tileAt(byte[] colors, int column, int row, int pixelX, int pixelY, int half) {
      int centre = colours(colors, pixelX, pixelY);
      if (centre == 0) {
         return DungeonLayout$Tile.empty(column, row);
      } else {
         boolean roomColumn = (column & 1) == 0;
         boolean roomRow = (row & 1) == 0;
         int side;
         if (roomColumn && roomRow) {
            side = colours(colors, pixelX - half, pixelY - half);
         } else {
            int before = !roomRow ? colours(colors, pixelX - 4, pixelY) : colours(colors, pixelX, pixelY - 4);
            int after = !roomRow ? colours(colors, pixelX + 4, pixelY) : colours(colors, pixelX, pixelY + 4);
            side = before != 0 && after != 0 ? before : 0;
         }

         if (roomColumn && roomRow) {
            RoomType type = roomType(side);
            return type == null ? DungeonLayout$Tile.empty(column, row) : DungeonLayout$Tile.room(column, row, type, stateOf(centre, type));
         } else if (side == 0) {
            DungeonLayout$DoorKind kind = doorKind(centre);
            return kind == null
               ? DungeonLayout$Tile.empty(column, row)
               : DungeonLayout$Tile.door(column, row, kind, centre == 85 ? DungeonLayout$State.UNOPENED : DungeonLayout$State.DISCOVERED);
         } else {
            RoomType type = roomType(side);
            return type == null ? DungeonLayout$Tile.empty(column, row) : DungeonLayout$Tile.room(column, row, type, DungeonLayout$State.DISCOVERED);
         }
      }
   }

   private static int colours(byte[] colors, int x, int y) {
      return x >= 0 && y >= 0 && x < 128 && y < 128 ? colors[y * 128 + x] & 0xFF : 0;
   }

   private static RoomType roomType(int colour) {
      return switch (colour) {
         case 18 -> RoomType.BLOOD;
         case 30 -> RoomType.ENTRANCE;
         case 34 -> RoomType.RARE;
         case 62 -> RoomType.TRAP;
         case 63, 85 -> RoomType.NORMAL;
         case 66 -> RoomType.PUZZLE;
         case 74 -> RoomType.CHAMPION;
         case 82 -> RoomType.FAIRY;
         default -> null;
      };
   }

   private static DungeonLayout$DoorKind doorKind(int colour) {
      return switch (colour) {
         case 18 -> DungeonLayout$DoorKind.BLOOD;
         case 30 -> DungeonLayout$DoorKind.ENTRANCE;
         case 62, 63, 66, 74, 82, 85 -> DungeonLayout$DoorKind.NORMAL;
         case 119 -> DungeonLayout$DoorKind.WITHER;
         default -> null;
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static DungeonLayout$State stateOf(int centre, RoomType type) {
      return switch (centre) {
         case 18 -> {
            switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$rooms$RoomType[type.ordinal()]) {
               case 1:
                  yield DungeonLayout$State.DISCOVERED;
               case 2:
                  yield DungeonLayout$State.FAILED;
               default:
                  yield DungeonLayout$State.DISCOVERED;
            }
         }
         case 30 -> type == RoomType.ENTRANCE ? DungeonLayout$State.DISCOVERED : DungeonLayout$State.COMPLETED;
         case 34 -> DungeonLayout$State.CLEARED;
         case 85, 119 -> DungeonLayout$State.UNOPENED;
         default -> DungeonLayout$State.DISCOVERED;
      };
   }

   public static String describe() {
      return status;
   }
}
