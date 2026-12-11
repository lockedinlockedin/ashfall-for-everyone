package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun;
import com.notmeower.client.etherpath.dungeon.DungeonGraph;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.etherpath.dungeon.RoomQueue;
import com.notmeower.client.etherpath.dungeon.SecretRun;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.RoomGraphs;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.etherpath.nav.NavPlanner$Result;
import com.notmeower.client.etherpath.nav.NavPoint;
import com.notmeower.client.etherpath.nav.NavPoints;
import com.notmeower.client.etherpath.nav.NavRender;
import com.notmeower.client.etherpath.nav.NavPoint.Kind;
import com.notmeower.client.etherpath.plan.EtherPathfinder;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.EtherPathfinder.Options;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.LevelView;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.bloodblink.BloodBlink;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.AutoSecretsModule;
import com.notmeower.client.impl.modules.dungeons.PuzzleStarts;
import com.notmeower.client.impl.utils.ChunkCache;
import com.notmeower.client.impl.utils.SilentSwap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.phys.Vec3;

public class PathfinderPointsModule extends Module {
   private static final int STEAL_TICKS = 120;
   public static PathfinderPointsModule I;
   public final BooleanSetting draw = this.register(new BooleanSetting("Draw Points", true).describe("Draws the points you have marked in this room."));
   public final BooleanSetting drawRoute = this.register(new BooleanSetting("Draw Route", true).describe("Draws the route between them."));
   private static final String REMEMBERING = "dungeon";
   public final BooleanSetting mapRooms = this.register(
      new BooleanSetting("Map Rooms", true).describe("Keeps watching the dungeon grid, so you can go to a room by name.")
   );
   public final BooleanSetting markDoors = this.register(new BooleanSetting("Mark Doors", true).describe("Puts a point on every way out of the room."));
   public final BooleanSetting blockSecrets = this.register(
      new BooleanSetting("Block Secrets", true).describe("Also looks through the room's blocks for levers and secret heads.")
   );
   public final BooleanSetting leversFirst = this.register(new BooleanSetting("Levers First", true).describe("Pulls the levers before opening the chests."));
   private Room seen;
   private List<PathStep> showing;
   private int goTicket = -1;
   private Runnable trip;
   private String tripRoom;
   private BlockPos tripEndAt;
   private String switchRoom;
   private boolean switchToStart;
   private int doorsIn;
   private static final int DOOR_REFRESH_TICKS = 40;
   private static boolean graphWanted;
   private static final PathfinderPointsModule.Pump PUMP = new PathfinderPointsModule.Pump();

   public PathfinderPointsModule() {
      super("Pathfinder Points", "Dungeon specific etherwarp pathfinder", Category.MOVEMENT, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      NavPoints.load();
      this.seen = null;
      this.showing = null;
   }

   @Override
   protected void onDisable() {
      this.switchRoom = null;
      this.dropGoSearch();
      SecretRun.cancel();
      if (CrossRoomRun.runs(this.trip)) {
         CrossRoomRun.cancel();
      }

      RoomQueue.clear();
      if (!CrossRoomRun.running()) {
         RouteRunner.cancel();
         RoomGraphs.clear();
         if (!graphWanted) {
            ChunkCache.planning("dungeon", false);
         }
      }

      this.showing = null;
   }

   public static void wantDungeonGraph() {
      graphWanted = true;
   }

   public static void install() {
      AshFallClient.eventBus.register(PUMP);
   }

   static boolean pumpHasWork(boolean crossRoom, boolean secretRun, boolean routeRunner, boolean queued, boolean graphWanted) {
      return crossRoom || secretRun || routeRunner || queued || graphWanted;
   }

   private void dropGoSearch() {
      NavPlanner.cancel(this.goTicket);
      this.goTicket = -1;
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.worldLeft();
   }

   private void worldLeft() {
      this.switchRoom = null;
      this.dropGoSearch();
      SecretRun.cancel();
      CrossRoomRun.cancel();
      RouteRunner.cancel();
      RoomGraphs.clear();
      RoomQueue.reset();
      DungeonMap.invalidate();
      ChunkCache.planning("dungeon", false);
      this.seen = null;
      this.showing = null;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      ClientLevel var3 = Minecraft.getInstance().level;
      if (var3 instanceof ClientLevel) {
         this.drive(var3);
      }
   }

   private void drive(ClientLevel level) {
      Room room = DungeonScanner.current();
      if (room != this.seen) {
         this.seen = room;
         this.showing = null;
         this.doorsIn = 0;
         RoomGraphs.ensure(room);
      }

      SecretRun.blockSecrets = this.blockSecrets.get();
      SecretRun.leversFirst = this.leversFirst.get();
      if (CrossRoomRun.running()) {
         graphWanted = true;
      }

      if (this.mapRooms.get() && this.isEnabled() || graphWanted) {
         DungeonMap.scan(level);
         boolean dungeon = DungeonMap.any();
         ChunkCache.planning("dungeon", dungeon);
         if (dungeon) {
            ChunkCache.pump();
         }

         if (!BloodBlink.running()) {
            DungeonGraph.tick(level);
         }

         if (this.markDoors.get() && this.isEnabled()) {
            if (this.doorsIn > 0) {
               this.doorsIn--;
            } else {
               this.doorsIn = 40;
               this.refreshDoors(level, room);
            }
         }
      }

      if (SecretRun.running()) {
         Module stealer = ModuleManager.byId("Chest Stealer");
         SecretRun.setLootTicks(stealer != null && stealer.isEnabled() ? 120 : 0);
      }

      NavPlanner.tick();
      if (this.switchRoom != null && !PathfinderWarps.holdsHands()) {
         this.switchTrip();
      }

      RoomQueue.tick();
      if (CrossRoomRun.running()) {
         CrossRoomRun.tick();
      } else if (SecretRun.running()) {
         SecretRun.tick();
      } else if (RouteRunner.running()) {
         RouteRunner.tick();
      } else if (this.showing != null && RouteRunner.failure() != null) {
         this.showing = null;
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      fireWarps();
   }

   private static void fireWarps() {
      if (RouteRunner.running() && !WorldWarps.running() && (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled())) {
         PathfinderWarps.tick();
         SilentSwap.applyPending();
      }
   }

   @EventHandler
   private void onPacketSend(PacketSendEvent event) {
      watchPacket(event);
   }

   private static void watchPacket(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundPlayerInputPacket input && PathfinderWarps.suppresses(input)) {
         event.cancel();
      }

      PathfinderWarps.sawPacket(event.getPacket());
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.draw.get() && Screens.worldOverlaysVisible()) {
         Minecraft minecraft = Minecraft.getInstance();
         List<PathStep> route = this.showing != null ? this.showing : (CrossRoomRun.running() ? CrossRoomRun.route() : null);
         NavRender.render(
            minecraft.getWindow().getGuiScaledWidth(),
            minecraft.getWindow().getGuiScaledHeight(),
            DungeonScanner.current(),
            this.drawRoute.get() ? route : null
         );
      }
   }

   private void refreshDoors(ClientLevel level, Room room) {
      if (room != null && room.located()) {
         List<NavPoint> doors = new ArrayList();
         Map<String, Integer> used = new HashMap();

         for (BlockPos doorway : DungeonMap.doorwaysOf(level, room)) {
            String side = DungeonMap.sideOf(room, doorway);
            int nth = (Integer)used.merge(side, 1, Integer::sum);
            doors.add(NavPoint.in(room, DungeonMap.doorwayFloor(doorway), "door-" + side + (nth > 1 ? String.valueOf(nth) : ""), Kind.DOOR));
         }

         NavPoints.replaceDoors(room.data().name(), doors);
      }
   }

   public String mark(String label) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null) {
         return "not in a world";
      } else {
         BlockPos standing = self.blockPosition().below();
         Room room = DungeonScanner.current();
         if (room != null && room.located()) {
            NavPoints.add(NavPoint.in(room, standing, label, Kind.MARK));
            return "marked \"" + label + "\" in " + room.data().name();
         } else {
            NavPoints.add(NavPoint.global(standing, label));
            return "marked \"" + label + "\" at " + standing.toShortString() + " (no room, so it is a world point)";
         }
      }
   }

   public String go(String label) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null || minecraft.level == null) {
         return "not in a world";
      } else if (!RouteRunner.running() && !SecretRun.running()) {
         Room room = DungeonScanner.current();
         NavPoint point = NavPoints.find(room, label);
         if (point == null) {
            return "no point called \"" + label + "\" here";
         } else {
            BlockPos destination = point.world(room);
            if (destination == null) {
               return "\"" + label + "\" belongs to a room that is not placed";
            } else {
               EtherGraph graph = RoomGraphs.graph(room);
               WorldSlab slab = RoomGraphs.slab(room);
               if (graph == null || slab == null) {
                  RoomGraphs.ensure(room);
                  return RoomGraphs.building()
                     ? "still mapping " + RoomGraphs.buildingFor() + ", try again in a moment"
                     : "this room isn't mapped yet, try again in a moment";
               } else if (NavPlanner.busy()) {
                  return "still working out the last route";
               } else {
                  BlockPos standing = self.blockPosition().below();
                  Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
                  this.goTicket = NavPlanner.submit(
                     () -> NavPlanner$Result.of(EtherPathfinder.findFrom(graph, slab, eye, standing, destination, Options.DEFAULT)), found -> {
                        this.goTicket = -1;
                        this.begin(label, found);
                     }
                  );
                  return "working out the way to \"" + label + "\"";
               }
            }
         }
      } else {
         return "already going somewhere — ,nav stop first";
      }
   }

   private void begin(String label, NavPlanner$Result found) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel warps = minecraft.level;
      if (warps instanceof ClientLevel) {
         if (found.failure() == null && !found.steps().isEmpty()) {
            this.showing = found.steps();
            RouteRunner.start(found.steps(), LevelView.of(warps, false), step -> {}, () -> {
               String failure = RouteRunner.failure();
               if (failure != null) {
                  Chat.warn("Pathfinder: couldn't get to \"" + label + "\", " + failure + ".");
               }
            });
            long warpsx = found.steps().stream().filter(step -> step.action() == Action.WARP).count();
            Logger.info("route to a point started, point=" + label + " warps=" + warpsx);
            Chat.send("Pathfinder: going to \"" + label + "\".");
         } else {
            if (found.failure() != null) {
               Logger.error("route to a point failed to plan, point=" + label + " why=" + found.failure());
            }

            Chat.warn("Pathfinder: no way from here to \"" + label + "\".");
         }
      }
   }

   public String goToRoom(String roomName) {
      return this.goTo(roomName, null, roomName, null);
   }

   public String goToRoomStart(String roomName) {
      return this.goToRoomStart(roomName, null);
   }

   public String goToRoomStart(String roomName, Consumer<String> after) {
      BlockPos start = startOf(roomName);
      return this.goTo(roomName, start, startName(roomName, start), after);
   }

   private static String startName(String roomName, BlockPos start) {
      return start == null ? roomName : (PuzzleStarts.has(roomName) ? roomName + " puzzle start" : roomName + " start ring");
   }

   public String clickRoom(String roomName, boolean toStart) {
      if (!CrossRoomRun.runs(this.trip)) {
         this.switchRoom = null;
         return toStart ? this.goToRoomStart(roomName) : this.goToRoom(roomName);
      } else {
         BlockPos endAt = toStart ? startOf(roomName) : null;
         String what = startName(roomName, endAt);
         if (this.switchRoom == null && roomName.equalsIgnoreCase(this.tripRoom) && Objects.equals(endAt, this.tripEndAt)) {
            return "already heading for " + what + ".";
         } else {
            RoomQueue.clear();
            AutoSecretsModule.halt("you picked a room on the map");
            this.switchRoom = roomName;
            this.switchToStart = toStart;
            PathfinderWarps.stopFiring("another room was picked");
            return "Heading for " + what + " instead.";
         }
      }
   }

   private void switchTrip() {
      String roomName = this.switchRoom;
      boolean toStart = this.switchToStart;
      this.switchRoom = null;
      if (CrossRoomRun.runs(this.trip)) {
         CrossRoomRun.cancel();
      }

      Runnable before = this.trip;
      String said = toStart ? this.goToRoomStart(roomName) : this.goToRoom(roomName);
      if (this.trip == before) {
         Chat.warn("Nav: couldn't head for " + roomName + ", " + said + ".");
      }
   }

   private String goTo(String roomName, BlockPos endAt, String what, Consumer<String> after) {
      if (!CrossRoomRun.running() && !RouteRunner.running() && !SecretRun.running()) {
         Runnable done = () -> {
            String failure = CrossRoomRun.failure();
            if (failure == null) {
               Chat.plain(Component.literal(roomName).withStyle(ChatFormatting.WHITE));
            } else {
               Logger.info("nav trip failed, to=" + what + " why=" + failure);
               Chat.plain(Component.literal("failed to find " + what).withStyle(ChatFormatting.RED));
            }

            if (after != null) {
               after.accept(failure);
            }
         };
         String refused = CrossRoomRun.start(roomName, endAt, done);
         if (refused != null) {
            return refused;
         } else {
            this.trip = done;
            this.tripRoom = roomName;
            this.tripEndAt = endAt;
            long nanos = CrossRoomRun.lastPlanNanos();
            if (nanos > 0L) {
               Logger.info("nav plan time, to=" + what + " ms=" + String.format(Locale.ROOT, "%.2f", nanos / 1000000.0));
            }

            return "Heading for " + what + ".";
         }
      } else {
         return "already going somewhere — ,nav stop first";
      }
   }

   public static BlockPos startOf(String roomName) {
      for (Room room : DungeonMap.rooms()) {
         if (room.located() && room.data().name().equalsIgnoreCase(roomName)) {
            BlockPos puzzleStart = PuzzleStarts.targetIn(room);
            if (puzzleStart != null) {
               return puzzleStart;
            }

            AutoRouteModule routes = AutoRouteModule.I;
            return routes == null ? null : routes.startRingIn(room);
         }
      }

      return null;
   }

   public String loot(boolean keepGoing) {
      String refused = SecretRun.start(
         keepGoing,
         () -> {
            String failure = SecretRun.failure();
            Chat.send(
               "Nav: "
                  + (
                     failure == null
                        ? "cleared " + SecretRun.opened() + " secret(s)" + (SecretRun.missed() > 0 ? ", missed " + SecretRun.missed() : "")
                        : failure
                  )
            );
         }
      );
      return refused != null ? refused : (keepGoing ? "looting, and watching for more" : "looting");
   }

   public String stop() {
      this.switchRoom = null;
      AutoSecretsModule.halt("stopped by hand");
      if (!RouteRunner.running() && !CrossRoomRun.running() && !SecretRun.running() && this.goTicket < 0) {
         return "not going anywhere";
      } else {
         this.dropGoSearch();
         SecretRun.cancel();
         CrossRoomRun.cancel();
         RouteRunner.cancel();
         RoomQueue.clear();
         this.showing = null;
         return "stopped";
      }
   }

   public String status() {
      if (SecretRun.running()) {
         return SecretRun.describe();
      } else if (CrossRoomRun.running()) {
         return CrossRoomRun.describe();
      } else {
         Room room = DungeonScanner.current();
         EtherGraph graph = RoomGraphs.graph(room);
         if (graph != null) {
            Logger.info("pathfinder points status, landings=" + graph.nodeCount() + " warps=" + graph.edgeCount());
            return room != null && room.located() ? "ready to warp around " + room.data().name() : "ready";
         } else if (RoomGraphs.building()) {
            return "still working out " + RoomGraphs.buildingFor();
         } else {
            return room != null && room.located() ? "can't warp around " + room.data().name() + " yet" : "not in a room";
         }
      }
   }

   public String mapped() {
      return DungeonMap.known() + " room(s) mapped";
   }

   private static final class Pump {
      @EventHandler
      private void onTick(ClientTickEvent event) {
         PathfinderPointsModule module = PathfinderPointsModule.I;
         if (module != null && !module.isEnabled()) {
            if (PathfinderPointsModule.pumpHasWork(
               CrossRoomRun.running(), SecretRun.running(), RouteRunner.running(), !RoomQueue.entries().isEmpty(), PathfinderPointsModule.graphWanted
            )) {
               ClientLevel var4 = Minecraft.getInstance().level;
               if (var4 instanceof ClientLevel) {
                  module.drive(var4);
               }
            }
         }
      }

      @EventHandler
      private void onPreTick(PreClientTickEvent event) {
         if (PathfinderPointsModule.I != null && !PathfinderPointsModule.I.isEnabled()) {
            PathfinderPointsModule.fireWarps();
         }
      }

      @EventHandler
      private void onPacketSend(PacketSendEvent event) {
         if (PathfinderPointsModule.I != null && !PathfinderPointsModule.I.isEnabled()) {
            PathfinderPointsModule.watchPacket(event);
         }
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         PathfinderPointsModule.graphWanted = false;
         if (PathfinderPointsModule.I != null && !PathfinderPointsModule.I.isEnabled()) {
            PathfinderPointsModule.I.worldLeft();
         }
      }
   }
}
