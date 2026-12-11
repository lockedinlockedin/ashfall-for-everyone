package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomData;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.dungeon.rooms.Rooms;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.chat.HoverEvent.ShowText;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class RoomCollector {
   private static final RoomCollector LISTENER = new RoomCollector();
   private static final int ALERT_EVERY_TICKS = 10;
   private static final Deque<Room> queue = new ArrayDeque();
   private static final List<String> savedThisScan = new ArrayList();
   private static int writesPending;
   private static final Set<String> announced = new HashSet();
   private static boolean saidThisDungeon;
   private static int alertIn;

   private RoomCollector() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static RoomCollector.Coverage coverage() {
      Set<String> owned = DungeonRoomFile.owned();
      List<String> missing = new ArrayList();
      int have = 0;

      for (RoomData data : Rooms.all()) {
         if (owned.contains(data.name())) {
            have++;
         } else {
            missing.add(data.name());
         }
      }

      missing.sort(String.CASE_INSENSITIVE_ORDER);
      return new RoomCollector.Coverage(have, Rooms.all().size(), missing);
   }

   public static RoomCollector.Plan scan(boolean force) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel owned = minecraft.level;
      if (owned instanceof ClientLevel) {
         ClientLevel level = owned;
         if (minecraft.player != null) {
            DungeonMap.scan(owned);
            Set<String> ownedx = DungeonRoomFile.owned();
            List<String> have = new ArrayList();
            List<String> notLoaded = new ArrayList();
            int unreadable = 0;
            int queued = 0;
            Set<String> seen = new HashSet();

            for (Room room : DungeonMap.rooms()) {
               String name = room.data().name();
               if (seen.add(name) && !queued(name)) {
                  if (room.data().type() == RoomType.UNKNOWN) {
                     unreadable++;
                  } else if (ownedx.contains(name) && !force) {
                     have.add(name);
                  } else if (DungeonScanner.whole(room) && loaded(level, room)) {
                     queue.add(room);
                     queued++;
                  } else {
                     notLoaded.add(name);
                  }
               }
            }

            if (queued > 0) {
               savedThisScan.clear();
            }

            return new RoomCollector.Plan(queued, have, notLoaded, unreadable);
         }
      }

      return null;
   }

   public static boolean busy() {
      return !queue.isEmpty() || writesPending > 0;
   }

   private static boolean queued(String name) {
      for (Room room : queue) {
         if (room.data().name().equals(name)) {
            return true;
         }
      }

      return false;
   }

   private static boolean loaded(ClientLevel level, Room room) {
      for (BlockPos cell : room.cells()) {
         for (int x = cell.getX() - 16; x <= cell.getX() + 16; x += 16) {
            for (int z = cell.getZ() - 16; z <= cell.getZ() + 16; z += 16) {
               if (!WorldSlab.chunkLoaded(level, x, z)) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   private static void cutNext(ClientLevel level) {
      Room room = (Room)queue.poll();
      if (room != null) {
         CompoundTag tag;
         try {
            tag = DungeonRoomFile.cut(level, room, pos -> {
               BlockEntity entity = level.getBlockEntity(pos);
               return entity == null ? null : entity.saveWithFullMetadata(level.registryAccess());
            });
         } catch (RuntimeException var6) {
            Logger.error("room not saved, room=" + room.data().name() + ", error=" + var6);
            Chat.error("couldn't save " + room.data().name() + ", check the log");
            finishIfDone();
            return;
         }

         String name = room.data().name();
         Path file = DungeonRoomFile.savedFolder().resolve(DungeonRoomFile.slug(name) + ".nbt");
         writesPending++;
         Thread writer = new Thread(() -> {
            boolean ok;
            try {
               Files.createDirectories(file.getParent());
               NbtIo.writeCompressed(tag, file);
               ok = true;
            } catch (Exception var5x) {
               Logger.error("room not written, room=" + name + ", file=" + file + ", error=" + var5x);
               ok = false;
            }

            boolean written = ok;
            Minecraft.getInstance().execute(() -> {
               writesPending--;
               if (written) {
                  savedThisScan.add(name);
               } else {
                  Chat.error("couldn't save " + name + ", check the log");
               }

               finishIfDone();
            });
         }, "ashfall-room-save");
         writer.setDaemon(true);
         writer.start();
      }
   }

   private static void finishIfDone() {
      if (!busy()) {
         DungeonRoomFile.refresh();
         if (!savedThisScan.isEmpty()) {
            List<String> names = new ArrayList(savedThisScan);
            names.sort(String.CASE_INSENSITIVE_ORDER);
            savedThisScan.clear();
            RoomCollector.Coverage coverage = coverage();
            Chat.success(
               "saved "
                  + names.size()
                  + (names.size() == 1 ? " room: " : " rooms: ")
                  + String.join(", ", names)
                  + ". You have "
                  + coverage.have()
                  + "/"
                  + coverage.total()
                  + "."
            );
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel owned = minecraft.level;
      if (owned instanceof ClientLevel && minecraft.player != null) {
         if (!queue.isEmpty()) {
            cutNext(owned);
         }

         if (LocationUtils.currentArea() == Island.DUNGEON && --alertIn <= 0) {
            alertIn = 10;
            DungeonMap.scan(owned);
            Set<String> ownedx = null;

            for (Room room : DungeonMap.rooms()) {
               String name = room.data().name();
               if (room.data().type() != RoomType.UNKNOWN && !announced.contains(name)) {
                  if (ownedx == null) {
                     ownedx = DungeonRoomFile.owned();
                  }

                  announced.add(name);
                  if (!ownedx.contains(name)) {
                     Logger.info("room collector: a room not saved yet, room=" + name);
                     if (!saidThisDungeon) {
                        saidThisDungeon = true;
                        announce();
                     }
                  }
               }
            }
         }
      }
   }

   private static void announce() {
      MutableComponent line = Component.literal("This dungeon has rooms you don't have yet. ").withStyle(ChatFormatting.WHITE);
      line.append(
         Component.literal("[Save]")
            .setStyle(
               Style.EMPTY
                  .withColor(ChatFormatting.GREEN)
                  .withUnderlined(true)
                  .withClickEvent(new RunCommand("/th rooms scan"))
                  .withHoverEvent(
                     new ShowText(
                        Component.literal("Saves every new room in this dungeon to the Dungeon Rooms tab. Same as " + RouteDispatch.prefix() + "rooms scan")
                     )
                  )
            )
      );
      Chat.send(line);
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      announced.clear();
      saidThisDungeon = false;
      queue.clear();
      alertIn = 0;
   }

   public record Coverage(int have, int total, List<String> missing) {
   }

   public record Plan(int queued, List<String> have, List<String> notLoaded, int unreadable) {
   }
}
