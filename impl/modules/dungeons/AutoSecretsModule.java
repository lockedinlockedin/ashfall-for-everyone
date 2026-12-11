package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.etherpath.dungeon.RoomQueue;
import com.notmeower.client.etherpath.dungeon.RoomQueue.Entry;
import com.notmeower.client.etherpath.dungeon.RoomQueue.Phase;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$DoorKind;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Kind;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$State;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Tile;
import com.notmeower.client.impl.dungeon.api.DungeonPhase;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.dungeon.api.PhaseTracker$Start;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;

public class AutoSecretsModule extends HudElementModule {
   public static AutoSecretsModule I;
   private final BooleanSetting queueWidget = this.register(
      new BooleanSetting("Queue widget", true).describe("Shows the rooms lined up to visit, and how far the one being worked has got.")
   );
   private static final int WIDGET_ROWS = 8;
   private static final int WIDGET_RED = -43691;
   private static final int WIDGET_GREEN = -11141291;
   private static final int WIDGET_GREY = -11184811;
   private static final int WIDGET_WHITE = -1;
   private boolean announced;
   private static final int RESCAN_TICKS = 10;
   private static final int MAP_SLOT = 8;
   private int rescanIn;
   private boolean started;
   private static final long START_DELAY_MS = 3000L;
   private long startedAt;
   private List<String> planned = List.of();
   private String waitingSaid;
   private Set<String> only;
   private int reached;
   private int withSecrets;
   private int noRoute;
   private static final int WORTH_IT = 4;

   public AutoSecretsModule() {
      super("Auto Secrets", "Goes round the dungeon's rooms on its own, the rooms with the most secrets first", Category.DUNGEONS, -1, 6, 160);
      I = this;
   }

   @Override
   protected void onEnable() {
      this.rescanIn = 0;
      this.started = false;
      this.startedAt = 0L;
      this.announced = false;
      this.planned = List.of();
      this.waitingSaid = null;
   }

   @Override
   protected void onDisable() {
      RoomQueue.dropAuto();
      this.planned = List.of();
      this.only = null;
   }

   public void restrictTo(Set<String> rooms) {
      this.only = rooms == null ? null : Set.copyOf(rooms);
      this.planned = List.of();
      this.rescanIn = 0;
   }

   public static void halt(String why) {
      AutoSecretsModule module = I;
      if (module != null && module.isEnabled()) {
         Chat.send("Auto Secrets: off, " + why + ".");
         module.setEnabled(false);
      }
   }

   public static boolean on() {
      return I != null && I.isEnabled();
   }

   public boolean idle() {
      return this.started && this.planned.isEmpty() && RoomQueue.entries().isEmpty();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      boolean signal = self != null && (self.getInventory().getItem(8).get(DataComponents.MAP_ID) != null || PhaseTracker.current() != DungeonPhase.NONE);
      long now = System.currentTimeMillis();
      if (!signal) {
         this.startedAt = 0L;
      } else if (this.startedAt == 0L) {
         PhaseTracker$Start mort = PhaseTracker.startOf(DungeonPhase.CLEAR);
         this.startedAt = mort.entered() ? mort.millis() : now;
      }

      boolean nowStarted = this.startedAt != 0L && now - this.startedAt >= 3000L;
      if (nowStarted != this.started) {
         this.started = nowStarted;
         this.rescanIn = 0;
         if (!this.started) {
            this.announced = false;
         }
      }

      if (--this.rescanIn <= 0) {
         this.rescanIn = 10;
         String off = RoomQueue.offline();
         if (off != null) {
            Chat.warn("Auto Secrets: off, " + off + ".");
            this.setEnabled(false);
         } else {
            ClientLevel rooms = minecraft.level;
            if (!(rooms instanceof ClientLevel) || self == null || !LocationUtils.isCurrentArea(Island.DUNGEON) || LocationUtils.inDungeonBoss()) {
               this.waiting(null);
            } else if (AutoClearModule.I != null && AutoClearModule.I.isEnabled()) {
               this.waiting("waiting for Auto Clear to finish");
            } else {
               if (DungeonMapModule.I == null || !DungeonMapModule.I.isEnabled()) {
                  DungeonLayout.tick();
               }

               List<Room> roomsx = DungeonMap.rooms();
               if (roomsx.isEmpty()) {
                  this.waiting("waiting for the dungeon to load");
               } else {
                  int column = DungeonLayout.tileIndex(self.getX());
                  int row = DungeonLayout.tileIndex(self.getZ());
                  Map<Long, Room> owner = owners(roomsx);
                  Room here = (Room)owner.get(key(column, row));
                  if (here != null) {
                     List<String> plan = this.plan(rooms, owner, here, column, row);
                     RoomQueue.plan(plan, !this.started);
                     if (!plan.equals(this.planned)) {
                        this.planned = plan;
                        Logger.info(
                           "auto secrets plan, from="
                              + here.data().name()
                              + " started="
                              + this.started
                              + " rooms="
                              + String.join("|", plan)
                              + " reached="
                              + this.reached
                              + " withSecrets="
                              + this.withSecrets
                              + " noRoute="
                              + this.noRoute
                        );
                     }

                     if (plan.isEmpty() && RoomQueue.entries().isEmpty()) {
                        this.waiting(
                           this.noRoute > 0
                              ? "nothing to go to, " + this.noRoute + " room(s) you can reach have no route in your Auto Routes config"
                              : (this.withSecrets == 0 ? "nothing to go to, no room you can reach has secrets left" : "nothing to go to yet")
                        );
                     } else {
                        this.waiting(null);
                     }

                     if (this.started && !this.announced) {
                        this.announced = true;
                        Chat.send("Auto Secrets: " + roomsx.size() + " rooms found, " + plan.size() + " routable.");
                     }
                  }
               }
            }
         }
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      outSize[0] = 0.0F;
      outSize[1] = 0.0F;
      if (this.queueWidget.get()) {
         Font font = Minecraft.getInstance().font;
         float step = 9.0F + 2.0F;
         List<Entry> entries = RoomQueue.entries();
         int done = RoomQueue.done();
         if (!entries.isEmpty() || done != 0 || Minecraft.getInstance().screen instanceof HudEditorScreen) {
            int total = done;

            for (Entry entry : entries) {
               if (entry.phase() != Phase.DONE) {
                  total++;
               }
            }

            String header = "Rooms(" + done + "/" + total + ")";
            SkijaRenderer.vanillaText(header, 0.0F, 0.0F, -1, true);
            float widest = font.width(header);
            float y = step;
            int rows = 0;

            for (Entry entryx : entries) {
               if (rows == 8) {
                  String more = "+" + (entries.size() - 8) + " more";
                  SkijaRenderer.vanillaText(more, 0.0F, y, -11184811, true);
                  widest = Math.max(widest, font.width(more));
                  y += step;
                  break;
               }

               boolean working = entryx.phase() == Phase.WORKING || entryx.phase() == Phase.DONE;
               boolean current = working || entryx.phase() == Phase.TRAVELLING;
               int colour = current ? -11141291 : -43691;
               float x = 0.0F;
               SkijaRenderer.vanillaText(entryx.room, x, y, colour, true);
               x += font.width(entryx.room);
               if (working && entryx.secretsFound() >= 0) {
                  String count = entryx.secretsFound() + "/" + entryx.secretsTotal();
                  x += font.width(" ");
                  SkijaRenderer.vanillaText("[", x, y, -11184811, true);
                  x += font.width("[");
                  SkijaRenderer.vanillaText(count, x, y, -11141291, true);
                  x += font.width(count);
                  SkijaRenderer.vanillaText("]", x, y, -11184811, true);
                  x += font.width("]");
               }

               widest = Math.max(widest, x);
               y += step;
               rows++;
            }

            outSize[0] = widest;
            outSize[1] = y - 2.0F;
         }
      }
   }

   private void waiting(String why) {
      if (why != null && !why.equals(this.waitingSaid)) {
         if (this.only == null) {
            Chat.send("Auto Secrets: " + why + ".");
         } else {
            Logger.info("auto secrets (restricted pass): " + why);
         }
      }

      if (why != null) {
         this.waitingSaid = why;
      }
   }

   private List<String> plan(ClientLevel level, Map<Long, Room> owner, Room here, int column, int row) {
      Map<Room, Integer> found = reachable(level, owner, here, column, row);
      this.reached = found.size();
      this.withSecrets = 0;
      this.noRoute = 0;
      List<Map$Entry<Room, Integer>> worth = new ArrayList();

      for (Map$Entry<Room, Integer> entry : found.entrySet()) {
         Room room = entry.getKey();
         String name = room.data().name();
         if ((this.only == null || this.only.contains(name))
            && room.data().secrets() > 0
            && room.data().type() != RoomType.BLOOD
            && room.data().type() != RoomType.ENTRANCE
            && room.data().type() != RoomType.PUZZLE
            && !completed(room)
            && !RoomQueue.ended(name)) {
            this.withSecrets++;
            if (PathfinderPointsModule.startOf(name) == null) {
               this.noRoute++;
            } else {
               worth.add(entry);
            }
         }
      }

      worth.sort(
         Comparator.comparingInt(e -> ((Room)e.getKey()).data().secrets() >= 4 ? 0 : 1)
            .thenComparingInt(e -> ((Room)e.getKey()).data().secrets() >= 4 ? (Integer)e.getValue() : -((Room)e.getKey()).data().secrets())
            .thenComparingInt(e -> ((Room)e.getKey()).data().secrets() >= 4 ? -((Room)e.getKey()).data().secrets() : (Integer)e.getValue())
      );
      List<String> names = new ArrayList(worth.size());

      for (Map$Entry<Room, Integer> entryx : worth) {
         names.add(entryx.getKey().data().name());
      }

      return names;
   }

   private static boolean completed(Room room) {
      for (BlockPos cell : room.cells()) {
         DungeonLayout$Tile tile = DungeonLayout.tileAt(tileOf(cell.getX()), tileOf(cell.getZ()));
         if (tile != null && tile.state() == DungeonLayout$State.COMPLETED) {
            return true;
         }
      }

      return false;
   }

   private static Map<Room, Integer> reachable(ClientLevel level, Map<Long, Room> owner, Room here, int column, int row) {
      Map<Long, Integer> seen = new HashMap();
      Deque<int[]> open = new ArrayDeque();
      seen.put(key(column, row), 0);
      open.add(new int[]{column, row});
      Map<Room, Integer> reached = new HashMap();
      reached.put(here, 0);
      int[][] steps = new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}};

      while (!open.isEmpty()) {
         int[] at = (int[])open.poll();
         Room from = (Room)owner.get(key(at[0], at[1]));
         int away = (Integer)seen.get(key(at[0], at[1]));

         for (int[] step : steps) {
            int nextColumn = at[0] + step[0];
            int nextRow = at[1] + step[1];
            Room to = (Room)owner.get(key(nextColumn, nextRow));
            if (to != null && !seen.containsKey(key(nextColumn, nextRow)) && (to == from || doorOpen(level, at[0] + step[0] / 2, at[1] + step[1] / 2))) {
               seen.put(key(nextColumn, nextRow), away + 1);
               open.add(new int[]{nextColumn, nextRow});
               reached.putIfAbsent(to, away + 1);
            }
         }
      }

      return reached;
   }

   private static boolean doorOpen(ClientLevel level, int column, int row) {
      DungeonLayout$Tile tile = DungeonLayout.tileAt(column, row);
      if (tile != null && tile.kind() == DungeonLayout$Kind.DOOR && tile.door() != DungeonLayout$DoorKind.WITHER && tile.door() != DungeonLayout$DoorKind.BLOOD
         )
       {
         int x = tile.worldX();
         int z = tile.worldZ();
         if (!WorldSlab.chunkLoaded(level, x, z)) {
            return false;
         } else {
            DungeonLayout$DoorKind now = DungeonLayout.doorAt(level, x, z);
            return now != DungeonLayout$DoorKind.WITHER && now != DungeonLayout$DoorKind.BLOOD;
         }
      } else {
         return false;
      }
   }

   private static Map<Long, Room> owners(List<Room> rooms) {
      Map<Long, Room> owner = new HashMap();

      for (Room room : rooms) {
         if (room.located()) {
            for (BlockPos cell : room.cells()) {
               owner.put(key(tileOf(cell.getX()), tileOf(cell.getZ())), room);
            }
         }
      }

      return owner;
   }

   private static int tileOf(int world) {
      return (world - -185) / 16;
   }

   private static long key(int column, int row) {
      return (long)column << 32 | row & 4294967295L;
   }
}
