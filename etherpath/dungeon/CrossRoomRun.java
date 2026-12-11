package com.notmeower.client.etherpath.dungeon;

import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun.Hop;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun.Preflight;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.DoorSide;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.Nodes;
import com.notmeower.client.etherpath.dungeon.DungeonGraph.Snapshot;
import com.notmeower.client.etherpath.dungeon.RoomConnections.DoorType;
import com.notmeower.client.etherpath.dungeon.RoomConnections.Link;
import com.notmeower.client.etherpath.dungeon.RoomRoute.Crossing;
import com.notmeower.client.etherpath.dungeon.WarpRoute.Plan;
import com.notmeower.client.etherpath.dungeon.WarpRoute.Request;
import com.notmeower.client.etherpath.graph.EtherGeometry;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.EtherNodes;
import com.notmeower.client.etherpath.graph.EtherRay;
import com.notmeower.client.etherpath.graph.RoomGraphs;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.etherpath.nav.NavPlanner$Result;
import com.notmeower.client.etherpath.plan.EtherPathfinder;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.EtherPathfinder.Options;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.LevelView;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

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
public final class CrossRoomRun {
   private static final int PLAN_TIMEOUT_TICKS = 600;
   private static final int SETTLE_TICKS = 60;
   private static CrossRoomRun.Phase phase = CrossRoomRun.Phase.IDLE;
   private static String targetRoom;
   private static List<Crossing> crossings = List.of();
   private static List<Room> roomsOnTheWay = List.of();
   private static int waited;
   private static String failure;
   private static Runnable onDone;
   private static long lastPlanNanos;
   private static BlockPos askedFor;
   private static BlockPos endBlock;
   private static BlockPos doorToOpen;
   private static final int MAX_ATTEMPTS = 3;
   private static final int MAX_CHAINS = 12;
   private static int chainsFlown;
   private static BlockPos walkTo;
   private static BlockPos walkInto;
   private static boolean walkingIn;
   private static boolean walkerWasQuiet;
   private static int walkTicks;
   private static int stillTicks;
   private static int walkOuts;
   private static final int MAX_WALK_OUTS = 2;
   private static final int WALK_TIMEOUT_TICKS = 400;
   private static final int WALK_SETTLE_TICKS = 3;
   private static final int ESCAPE_CANDIDATES = 400;
   private static final int ESCAPE_NEAREST = 64;
   private static final long SEARCH_BUDGET_NANOS = 8000000L;
   private static final int ESCAPE_TARGETS = 16;
   private static String frontierRoom;
   private static String waitedOnGraph;
   private static final int FRONTIER_SETTLE_TICKS = 10;
   private static final Set<BlockPos> refusedInDungeon = new HashSet();
   private static final int RETRY_DELAY_TICKS = 20;
   private static final int RETRY_MIN_TICKS = 2;
   private static int attemptsLeft;
   private static int retryIn;
   private static String retryReason;
   private static List<PathStep> route = List.of();
   private static boolean tryDungeonGraph;
   private static int graphWaited;
   private static final int GRAPH_WAIT_TICKS = 100;
   private static String failedWarp;
   private static String firedWarp;
   private static final Set<BlockPos> avoid = new HashSet();
   private static final int MAX_PREFLIGHT_ROUNDS = 3;
   private static int preflightRounds;
   private static boolean plannedOverGraph;
   private static final Set<Long> triedDoors = new HashSet();
   private static int planTicket = -1;
   private static final int BLIND_CANDIDATES = 12;
   private static final long REFUSED_COST = 1000000L;
   private static final int LAVA_REACH = 4;
   private static final int LAVA_BELOW = 6;
   public static volatile int maxHops;
   private static BlockPos cappedAt;
   private static int unverified;

   private CrossRoomRun() {
   }

   public static boolean running() {
      return phase != CrossRoomRun.Phase.IDLE;
   }

   public static boolean runs(Runnable onDone) {
      return phase != CrossRoomRun.Phase.IDLE && onDone != null && CrossRoomRun.onDone == onDone;
   }

   public static String failure() {
      return failure;
   }

   public static long lastPlanNanos() {
      return lastPlanNanos;
   }

   public static List<PathStep> route() {
      return phase == CrossRoomRun.Phase.RUNNING ? route : List.of();
   }

   public static String describe() {
      if (phase == CrossRoomRun.Phase.IDLE) {
         return "idle";
      } else {
         return switch (phase) {
            case GRAPHS -> "mapping " + crossings.size() + " room(s) to " + targetRoom;
            case PLANNING -> "planning the way to " + targetRoom;
            default -> "on the way to " + targetRoom;
         };
      }
   }

   private static Set<Long> openDoorways(ClientLevel level, Snapshot snapshot) {
      Set<Long> open = new HashSet();

      for (Nodes room : snapshot.rooms) {
         for (DoorSide door : room.doors) {
            if (RoomConnections.typeOf(level, door.doorway) == DoorType.OPEN) {
               open.add(door.doorwayKey);
            }
         }
      }

      return open;
   }

   public static List<com.notmeower.client.etherpath.dungeon.WarpRoute.Hop> preview(String roomName, BlockPos endAt) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel self = minecraft.level;
      if (self instanceof ClientLevel && minecraft.player != null) {
         LocalPlayer selfx = minecraft.player;
         WarpRoute$Goal goal;
         if (endAt != null) {
            goal = new WarpRoute$Goal.Block(landingFor(self, endAt));
         } else {
            Room target = null;

            for (Room room : DungeonMap.rooms()) {
               if (room.data().name().equalsIgnoreCase(roomName)) {
                  target = room;
               }
            }

            if (target == null) {
               return null;
            }

            goal = new WarpRoute$Goal.RoomNamed(target.data().name(), List.copyOf(target.cells()));
         }

         Snapshot snapshot = DungeonGraph.snapshot();
         Vec3 eye = new Vec3(selfx.getX(), selfx.getY() + 1.27, selfx.getZ());
         Plan plan = WarpRoute.plan(snapshot, new Request(standingOn(selfx), eye, goal, openDoorways(self, snapshot), Set.copyOf(avoid)));
         return plan.found() ? plan.hops() : null;
      } else {
         return null;
      }
   }

   public static String start(String roomName, Runnable onDone) {
      return start(roomName, null, onDone);
   }

   public static String start(String roomName, BlockPos endAt, Runnable onDone) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel here = minecraft.level;
      if (!(here instanceof ClientLevel) || minecraft.player == null) {
         return "not in a world";
      } else if (!running() && !RouteRunner.running()) {
         Room herex = DungeonScanner.current();
         if (herex == null || herex.cells().isEmpty()) {
            return "not in a room the scanner recognises";
         } else if (herex.data().name().equalsIgnoreCase(roomName) && endAt == null) {
            return "already in " + roomName;
         } else {
            DungeonMap.scan(here);
            RoomConnections.scan(here);
            if (endAt != null) {
               endAt = landingFor(here, endAt);
            }

            boolean sameRoom = herex.data().name().equalsIgnoreCase(roomName);
            List<Crossing> found = sameRoom ? List.of() : RoomRoute.to(here, herex, roomName);
            if (found.isEmpty() && (!sameRoom || endAt == null)) {
               List<Crossing> throughWither = RoomRoute.to(DungeonMap::roomAtCell, CrossRoomRun::anyDoor, herex, roomName);
               int blocked = firstBlocked(here, throughWither);
               if (blocked < 0) {
                  return refuse(here, herex, roomName);
               } else {
                  Crossing door = (Crossing)throughWither.get(blocked);
                  if (triedDoors.contains(key(door.doorway()))) {
                     Logger.info("cross-room wither door already tried, doorway=" + door.doorway().toShortString());
                     return "the wither door did not open";
                  } else {
                     askedFor = endAt;
                     begin(herex, roomName, throughWither.subList(0, blocked), door.exit(), door.doorway(), onDone);
                     tick();
                     return null;
                  }
               }
            } else {
               askedFor = endAt;
               begin(herex, roomName, found, endAt, null, onDone);
               tick();
               return null;
            }
         }
      } else {
         return "already going somewhere";
      }
   }

   private static boolean anyDoor(BlockPos cell, int side) {
      Link link = RoomConnections.link(cell, side);
      return link == Link.DOOR || link == Link.CONNECTED;
   }

   private static int firstBlocked(ClientLevel level, List<Crossing> route) {
      for (int i = 0; i < route.size(); i++) {
         if (RoomConnections.blocked(level, ((Crossing)route.get(i)).doorway())) {
            return i;
         }
      }

      return -1;
   }

   private static long key(BlockPos at) {
      return (long)at.getX() << 32 ^ at.getZ() & 4294967295L;
   }

   private static void begin(Room here, String roomName, List<Crossing> legs, BlockPos endAt, BlockPos door, Runnable onDone) {
      List<Room> needed = new ArrayList();
      needed.add(here);

      for (int i = 0; i < (endAt == null ? legs.size() - 1 : legs.size()); i++) {
         needed.add(((Crossing)legs.get(i)).next());
      }

      targetRoom = roomName;
      attemptsLeft = 3;
      retryIn = 0;
      crossings = List.copyOf(legs);
      roomsOnTheWay = needed;
      endBlock = endAt;
      doorToOpen = door;
      waited = 0;
      failure = null;
      CrossRoomRun.onDone = onDone;
      phase = CrossRoomRun.Phase.GRAPHS;
      tryDungeonGraph = true;
      graphWaited = 0;
      preflightRounds = 0;
      plannedOverGraph = false;
      frontierRoom = null;
      waitedOnGraph = null;
      lastPlanNanos = 0L;
      avoid.addAll(refusedInDungeon);
      List<String> way = new ArrayList();
      way.add(here.data().name());

      for (Crossing leg : legs) {
         way.add(leg.next().data().name());
      }

      DungeonGraph.want(way);
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      String var10001 = here.data().name();
      String var10002 = self == null
         ? "?"
         : standingOn(self).toShortString() + String.format(Locale.ROOT, " (feet %.2f,%.2f,%.2f)", self.getX(), self.getY(), self.getZ());
      int var10003 = crossings.size();
      int var10004 = needed.size();
      String var10005 = door == null ? "" : ", opening the wither door at " + door.toShortString();
      String var10006 = avoid.isEmpty() ? "" : ", planning round " + avoid.size() + " landing(s) already refused";
      ClientLevel var11 = minecraft.level;
      Logger.info(
         "cross-room start, to="
            + roomName
            + ", from "
            + var10001
            + " at "
            + var10002
            + ", doorways="
            + var10003
            + ", rooms="
            + var10004
            + var10005
            + var10006
            + "; on the way: "
            + doorways(var11 instanceof ClientLevel ? var11 : null)
      );
   }

   private static String doorways(ClientLevel level) {
      List<String> out = new ArrayList();

      for (Crossing leg : crossings) {
         out.add(leg.doorway().getX() + "," + leg.doorway().getZ() + " " + RoomConnections.typeOf(level, leg.doorway()) + " into " + leg.next().data().name());
      }

      return out.isEmpty() ? "nothing to cross" : String.join(", ", out);
   }

   private static String refuse(ClientLevel level, Room here, String roomName) {
      Logger.warn("cross-room found no way out of " + here.data().name() + ": " + RoomConnections.describe(level, here.cells()));
      return "no way from " + here.data().name() + " to " + roomName + " (" + DungeonMap.known() + " room(s) mapped so far)";
   }

   private static boolean inRoom(Room here, String name) {
      return here != null && !here.cells().isEmpty() && here.data().name().equalsIgnoreCase(name);
   }

   private static BlockPos landingFor(ClientLevel level, BlockPos asked) {
      Snapshot snapshot = DungeonGraph.snapshot();
      Nodes room = snapshot.roomAt(asked.getX(), asked.getZ());
      if (room != null) {
         if (room.nodeAt(asked) >= 0) {
            return asked;
         }

         if (room.nodeAt(asked.below()) >= 0) {
            return asked.below();
         }
      }

      return Etherwarps.passable(level.getBlockState(asked)) ? asked.below() : asked;
   }

   private static boolean besideTheEnd(BlockPos on) {
      return Math.abs(on.getX() - endBlock.getX()) <= 3 && Math.abs(on.getY() - endBlock.getY()) <= 3 && Math.abs(on.getZ() - endBlock.getZ()) <= 3;
   }

   private static BlockPos standingOn(LocalPlayer self) {
      BlockPos in = self.blockPosition();
      return self.level() != null && !Etherwarps.passable(self.level().getBlockState(in)) ? in : in.below();
   }

   public static void cancel() {
      phase = CrossRoomRun.Phase.IDLE;
      cappedAt = null;
      route = List.of();
      crossings = List.of();
      roomsOnTheWay = List.of();
      endBlock = null;
      doorToOpen = null;
      attemptsLeft = 0;
      retryIn = 0;
      failedWarp = null;
      firedWarp = null;
      avoid.clear();
      preflightRounds = 0;
      plannedOverGraph = false;
      frontierRoom = null;
      waitedOnGraph = null;
      chainsFlown = 0;
      askedFor = null;
      triedDoors.clear();
      DungeonGraph.want(List.of());
      if (walkTo != null) {
         Autopilot.stop();
         releaseWalker();
      }

      walkTicks = 0;
      stillTicks = 0;
      walkOuts = 0;
      walkInto = null;
      walkingIn = false;
      NavPlanner.cancel(planTicket);
      planTicket = -1;
      RouteRunner.cancel();
      DoorChannel.stop();
      onDone = null;
   }

   public static void dungeonChanged() {
      refusedInDungeon.clear();
   }

   public static void tick() {
      if (phase != CrossRoomRun.Phase.IDLE) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self != null) {
            ClientLevel here = minecraft.level;
            if (here instanceof ClientLevel) {
               Room var5 = DungeonScanner.current();
               if (askedFor == null && inRoom(var5, targetRoom) && !RouteRunner.running()) {
                  finish();
                  return;
               }

               switch (phase) {
                  case GRAPHS:
                     waitForGraphs(self);
                     break;
                  case PLANNING:
                     if (++waited > 600) {
                        abort("the route to " + targetRoom + " was not planned in time");
                     }
                     break;
                  case RUNNING:
                     if (RouteRunner.running()) {
                        RouteRunner.tick();
                        waited = 0;
                     } else if (RouteRunner.failure() != null) {
                        BlockPos missed = PathfinderWarps.missedLanding();
                        if (missed != null && PathfinderWarps.missBlamesGeometry()) {
                           refusedInDungeon.add(missed);
                           if (avoid.add(missed)) {
                              Logger.info(
                                 "cross-room: the next plan goes round "
                                    + missed.toShortString()
                                    + ", the landing the server did not put you on ("
                                    + PathfinderWarps.lastBlame()
                                    + "); refused for the rest of this dungeon"
                              );
                           }
                        } else if (missed != null) {
                           Logger.info(
                              "cross-room: the next plan may use "
                                 + missed.toShortString()
                                 + " again — the chain puts the miss down to "
                                 + PathfinderWarps.lastBlame()
                                 + ", the server's timing rather than the landing"
                           );
                        }

                        again(RouteRunner.failure(), PathfinderWarps.landedCount() > 0);
                     } else if (cappedAt != null && standingOn(self).equals(cappedAt)) {
                        finish();
                     } else if (frontierRoom != null) {
                        waited++;
                        if (inRoom(var5, frontierRoom) && waited >= 10 || waited > 60) {
                           Logger.info(
                              "cross-room at the frontier, "
                                 + (var5 == null ? "somewhere unscanned" : var5.data().name())
                                 + " at "
                                 + self.blockPosition().toShortString()
                                 + "; planning the rest of the way to "
                                 + targetRoom
                           );
                           restart();
                        }
                     } else if (doorToOpen != null) {
                        startOpening();
                     } else if (walkInto != null) {
                        startWalkIn();
                     } else if (askedFor != null && endBlock != null && !standingOn(self).equals(endBlock) && besideTheEnd(standingOn(self))) {
                        walkInto = endBlock;
                        startWalkIn();
                     } else if (askedFor == null || (endBlock == null ? !inRoom(var5, targetRoom) : !standingOn(self).equals(endBlock))) {
                        if (++waited > 60) {
                           again("the route ran out of warps short of " + targetRoom, true);
                        }
                     } else {
                        finish();
                     }
                     break;
                  case OPENING:
                     if (DoorChannel.tick()) {
                        if (DoorChannel.failure() != null) {
                           abort(DoorChannel.failure());
                        } else {
                           reopen();
                        }
                     }
                     break;
                  case PAUSED:
                     if (--retryIn <= 0) {
                        restart();
                     }
                     break;
                  case WALKING:
                     walking(self);
               }

               return;
            }
         }

         abort("no world");
      }
   }

   private static void waitForGraphs(LocalPlayer self) {
      if (++waited > 600) {
         abort("the warps for " + roomsOnTheWay.size() + " room(s) weren't ready in time");
      } else if (!tryDungeonGraph || !planOverDungeonGraph(self)) {
         List<EtherGraph> graphs = new ArrayList();
         List<WorldSlab> slabs = new ArrayList();

         for (Room room : roomsOnTheWay) {
            EtherGraph graph = RoomGraphs.graph(room);
            WorldSlab slab = RoomGraphs.slab(room);
            if (graph == null || slab == null) {
               if (!RoomGraphs.buildable(room)) {
                  abort("no way there without " + room.data().name() + ", which is not on the map yet");
                  return;
               } else {
                  RoomGraphs.ensureAll(roomsOnTheWay);
                  return;
               }
            }

            graphs.add(graph);
            slabs.add(slab);
         }

         List<Crossing> legs = List.copyOf(crossings);
         BlockPos from = standingOn(self);
         Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
         BlockPos endAt = endBlock;
         Set<BlockPos> refused = Set.copyOf(avoid);
         if (!NavPlanner.busy()) {
            waited = 0;
            phase = CrossRoomRun.Phase.PLANNING;
            planTicket = NavPlanner.submit(() -> plan(legs, graphs, slabs, from, eye, endAt, refused), CrossRoomRun::collect);
         }
      }
   }

   private static boolean planOverDungeonGraph(LocalPlayer self) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel here = minecraft.level;
      if (!(here instanceof ClientLevel)) {
         return false;
      } else {
         Room var22 = DungeonScanner.current();
         Snapshot snapshot = DungeonGraph.snapshot();
         if (crossings.isEmpty() && endBlock != null && !DungeonGraph.has(var22)) {
            tryDungeonGraph = false;
            return false;
         } else {
            int frontier = 0;

            int inHand;
            for (inHand = 0; frontier < crossings.size(); inHand = ++frontier) {
               Crossing leg = (Crossing)crossings.get(frontier);
               boolean roomIn = DungeonGraph.has(leg.next());
               if (!roomIn || !DungeonGraph.stitched(leg.doorway())) {
                  if (!roomIn) {
                     frontier++;
                  }
                  break;
               }
            }

            String graphNow = DungeonGraph.status();
            if (graphNow.equals(waitedOnGraph)) {
               return true;
            } else {
               waitedOnGraph = null;
               Room finalRoom = crossings.isEmpty() ? var22 : ((Crossing)crossings.get(crossings.size() - 1)).next();
               boolean whole = frontier == crossings.size() && (endBlock == null || DungeonGraph.has(finalRoom));
               boolean ready = DungeonGraph.has(var22) && (whole || frontier > 0);
               if (!ready) {
                  Room blocking = !DungeonGraph.has(var22)
                     ? var22
                     : (crossings.isEmpty() ? null : ((Crossing)crossings.get(Math.min(frontier, crossings.size() - 1))).next());
                  if (!DungeonGraph.stalled(blocking) && (DungeonGraph.coming(blocking) || ++graphWaited <= 100)) {
                     return true;
                  } else {
                     Logger.info(
                        "cross-room: the dungeon graph does not hold the way to " + targetRoom + " (" + DungeonGraph.status() + "); planning leg by leg"
                     );
                     tryDungeonGraph = false;
                     return false;
                  }
               } else {
                  List<Crossing> way = whole ? crossings : crossings.subList(0, frontier);
                  Room target = way.isEmpty() ? var22 : ((Crossing)way.get(way.size() - 1)).next();
                  if (!whole) {
                     frontierRoom = target.data().name();
                     Logger.info(
                        "cross-room: the dungeon graph holds the way to "
                           + targetRoom
                           + " as far as "
                           + frontierRoom
                           + " ("
                           + frontier
                           + " of "
                           + crossings.size()
                           + " doorway(s)); flying there first, the rest is planned on arrival ("
                           + DungeonGraph.status()
                           + ")"
                     );
                  } else {
                     frontierRoom = null;
                  }

                  Set<Long> open = openDoorways(here, snapshot);
                  BlockPos from = standingOn(self);
                  Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
                  WarpRoute$Goal goal = (WarpRoute$Goal)(endBlock != null && whole
                     ? new WarpRoute$Goal.Block(endBlock)
                     : new WarpRoute$Goal.RoomNamed(target.data().name(), List.copyOf(target.cells())));
                  Request request = new Request(from, eye, goal, open, Set.copyOf(avoid));
                  Logger.info(
                     "cross-room asking the dungeon graph: from "
                        + from.toShortString()
                        + String.format(Locale.ROOT, " eye %.2f,%.2f,%.2f", eye.x, eye.y, eye.z)
                        + " to "
                        + (endBlock != null && whole ? endBlock.toShortString() : target.data().name())
                        + (whole ? "" : " (the frontier)")
                        + ", "
                        + open.size()
                        + " doorway(s) open in the graph, "
                        + avoid.size()
                        + " landing(s) refused; on the way: "
                        + doorways(here)
                  );
                  waited = 0;
                  phase = CrossRoomRun.Phase.PLANNING;
                  tryDungeonGraph = false;
                  Plan plan = WarpRoute.plan(snapshot, request);
                  Logger.info("cross-room over the dungeon graph: " + plan.describe() + (plan.found() ? " " + plan.hops() : ""));
                  if (plan.nanos() > 5000000L) {
                     Logger.warn("cross-room: that plan took " + plan.nanos() / 1000000L + " ms on the client thread");
                  }

                  if (!plan.found() && !whole && frontier > inHand) {
                     Room next = ((Crossing)crossings.get(inHand)).next();
                     if (inHand > 0) {
                        Room last = ((Crossing)crossings.get(inHand - 1)).next();
                        Plan nearer = WarpRoute.plan(
                           snapshot,
                           new Request(from, eye, new WarpRoute$Goal.RoomNamed(last.data().name(), List.copyOf(last.cells())), open, Set.copyOf(avoid))
                        );
                        Logger.info(
                           "cross-room: " + next.data().name() + " is not in the graph yet; as far as " + last.data().name() + " first: " + nearer.describe()
                        );
                        if (nearer.found()) {
                           frontierRoom = last.data().name();
                           plan = nearer;
                        }
                     }

                     if (!plan.found() && !DungeonGraph.stalled(next)) {
                        Logger.info("cross-room: waiting for the graph to take " + next.data().name() + " (" + graphNow + ")");
                        waitedOnGraph = graphNow;
                        phase = CrossRoomRun.Phase.GRAPHS;
                        tryDungeonGraph = true;
                        return true;
                     }
                  }

                  if (!plan.found() && walkOut(snapshot, request)) {
                     return true;
                  } else if (!plan.found() && request.goal() instanceof WarpRoute$Goal.Block block && walkIn(snapshot, request, block.at())) {
                     return true;
                  } else if (!plan.found()) {
                     Logger.info("cross-room: no route over the dungeon graph; planning leg by leg over the room graphs");
                     phase = CrossRoomRun.Phase.GRAPHS;
                     waited = 0;
                     return true;
                  } else {
                     lastPlanNanos = plan.nanos();
                     plannedOverGraph = true;
                     collect(NavPlanner$Result.of(plan.steps()));
                     return true;
                  }
               }
            }
         }
      }
   }

   private static NavPlanner$Result plan(
      List<Crossing> legs, List<EtherGraph> graphs, List<WorldSlab> slabs, BlockPos from, Vec3 fromEye, BlockPos endAt, Set<BlockPos> refused
   ) {
      long started = System.nanoTime();
      List<String> legMs = new ArrayList();
      List<PathStep> full = new ArrayList();
      BlockPos at = from;

      for (int i = 0; i < legs.size(); i++) {
         if (NavPlanner.abandoned()) {
            return NavPlanner$Result.failed("the route was cancelled while it was being planned");
         }

         Crossing leg = (Crossing)legs.get(i);
         EtherGraph graph = (EtherGraph)graphs.get(i);
         WorldSlab slab = (WorldSlab)slabs.get(i);
         Vec3 eye = i == 0 ? fromEye : EtherGeometry.eyeOn(slab, at);
         long legStart = System.nanoTime();
         List<PathStep> segment = new ArrayList(leg(graph, slab, eye, at, leg.exit(), refused));
         legMs.add((int)((System.nanoTime() - legStart) / 1000000L) + "ms/" + graph.nodeCount() + "n");
         if (segment.isEmpty()) {
            return NavPlanner$Result.failed(
               EtherPathfinder.blind(graph, slab, eye, at)
                  ? "nothing in " + ((Room)roomsOnTheWay.get(i)).data().name() + " is in sight from where that part of the trip starts"
                  : "no reliable warps to the doorway at " + leg.doorway().getX() + ", " + leg.doorway().getZ()
            );
         }

         PathStep last = (PathStep)segment.get(segment.size() - 1);
         BlockPos entry = leg.entry();
         int entryFace = DungeonGraph.robustFace(slab, EtherGeometry.eyeOn(slab, last.from()), entry, -1, DungeonGraph.KNOWN_EYES);
         segment.set(
            segment.size() - 1,
            PathStep.warp(
               last.from(),
               entryFace >= 0 ? DungeonGraph.facePoint(entry, entryFace) : new Vec3(entry.getX() + 0.5, entry.getY() + 0.99999999, entry.getZ() + 0.5)
            )
         );
         full.addAll(segment);
         at = entry;
      }

      if (endAt != null) {
         WorldSlab last = (WorldSlab)slabs.get(legs.size());
         Vec3 tailEye = legs.isEmpty() ? fromEye : EtherGeometry.eyeOn(last, at);
         List<PathStep> tail = leg((EtherGraph)graphs.get(legs.size()), last, tailEye, at, endAt, refused);
         if (tail.isEmpty()) {
            return NavPlanner$Result.failed("no reliable warps to " + endAt.toShortString());
         }

         full.addAll(ontoTheBlock(tail, last, at, tailEye, endAt, refused));
      }

      Logger.info("cross-room planned, warps=" + full.size() + ", ms=" + (System.nanoTime() - started) / 1000000L + ", legs=" + legMs);
      return NavPlanner$Result.of(full);
   }

   static List<PathStep> leg(EtherGraph graph, WorldSlab slab, Vec3 eye, BlockPos standing, BlockPos end, Set<BlockPos> refused) {
      Options options = refused.isEmpty() ? Options.DEFAULT : new Options(2.0, 100000L, Set.of(), Set.of(), refused, 1000000L);
      Map<Hop, Integer> faces = new HashMap();
      BiPredicate<BlockPos, BlockPos> robust = (from, landingx) -> {
         if (refused.contains(landingx)) {
            return false;
         } else {
            Vec3 origin = from.equals(standing) ? eye : EtherGeometry.eyeOn(slab, from);
            int facex = DungeonGraph.robustFace(slab, origin, landingx, -1, DungeonGraph.KNOWN_EYES);
            if (facex < 0) {
               return false;
            } else {
               faces.put(new Hop(from, landingx), facex);
               return true;
            }
         }
      };
      List<PathStep> path = EtherPathfinder.findFrom(graph, slab, eye, standing, end, options, robust);
      if (!path.isEmpty()) {
         return reaimed(path, standing, eye, faces);
      } else if (!EtherPathfinder.blind(graph, slab, eye, standing)) {
         return path;
      } else {
         List<BlockPos> candidates = EtherNodes.find(
            slab,
            slab.minX() + 2,
            slab.minY() + 2,
            slab.minZ() + 2,
            slab.minX() + slab.sizeX() - 3,
            slab.minY() + slab.sizeY() - 4,
            slab.minZ() + slab.sizeZ() - 3,
            false
         );
         candidates.removeIf(
            landingx -> landingx.equals(standing)
               || refused.contains(landingx)
               || eye.distanceToSqr(landingx.getX() + 0.5, landingx.getY() + 1, landingx.getZ() + 0.5) > 3721.0
               || !landingx.equals(EtherRay.trace(slab, eye, landingx.getCenter()).stoppedAt())
         );
         candidates.sort(Comparator.comparingDouble(landingx -> landingx.distSqr(end)));
         int tried = 0;

         for (BlockPos landing : candidates) {
            if (NavPlanner.abandoned()) {
               return List.of();
            }

            int face = DungeonGraph.robustFace(slab, eye, landing, -1, DungeonGraph.KNOWN_EYES);
            if (face >= 0) {
               if (++tried > 12) {
                  break;
               }

               Vec3 onward = EtherGeometry.eyeOn(slab, landing);
               Map<Hop, Integer> onwardFaces = new HashMap();
               BiPredicate<BlockPos, BlockPos> onwardRobust = (from, next) -> {
                  if (refused.contains(next)) {
                     return false;
                  } else {
                     int f = DungeonGraph.robustFace(slab, EtherGeometry.eyeOn(slab, from), next, -1, DungeonGraph.KNOWN_EYES);
                     if (f < 0) {
                        return false;
                     } else {
                        onwardFaces.put(new Hop(from, next), f);
                        return true;
                     }
                  }
               };
               List<PathStep> rest = EtherPathfinder.findFrom(graph, slab, onward, landing, end, options, onwardRobust);
               if (!rest.isEmpty()) {
                  List<PathStep> whole = new ArrayList();
                  whole.add(PathStep.warpFrom(eye, standing, DungeonGraph.facePoint(landing, face)));
                  whole.addAll(reaimed(rest, landing, onward, onwardFaces));
                  Logger.info(
                     "cross-room: nothing of the graph in sight from "
                        + standing.toShortString()
                        + "; opening onto "
                        + landing.toShortString()
                        + ", candidate "
                        + tried
                        + " of "
                        + candidates.size()
                        + " landing(s) of the room in view"
                  );
                  return whole;
               }
            }
         }

         return List.of();
      }
   }

   private static List<PathStep> reaimed(List<PathStep> path, BlockPos standing, Vec3 eye, Map<Hop, Integer> faces) {
      List<PathStep> out = new ArrayList(path.size());
      BlockPos from = standing;

      for (PathStep step : path) {
         if (step.action() != Action.WARP) {
            out.add(step);
         } else {
            BlockPos landing = step.target();
            Integer face = (Integer)faces.get(new Hop(from, landing));
            Vec3 at = face == null ? step.at() : DungeonGraph.facePoint(landing, face);
            out.add(
               from.equals(standing) && step.eye() == null && eye != null
                  ? PathStep.warpFrom(eye, from, at)
                  : new PathStep(from, at, step.action(), step.cluster(), step.eye())
            );
            from = landing;
         }
      }

      return out;
   }

   private static List<PathStep> ontoTheBlock(List<PathStep> tail, WorldSlab slab, BlockPos standing, Vec3 standingEye, BlockPos end, Set<BlockPos> refused) {
      PathStep last = (PathStep)tail.get(tail.size() - 1);
      boolean arrives = last.action() == Action.ARRIVE;
      BlockPos reached = arrives ? last.from() : last.target();
      if (!reached.equals(end) && !refused.contains(end)) {
         Vec3 eye = reached.equals(standing) ? standingEye : EtherGeometry.eyeOn(slab, reached);
         int face = DungeonGraph.robustFace(slab, eye, end, -1, DungeonGraph.KNOWN_EYES);
         if (face < 0) {
            return tail;
         } else {
            List<PathStep> out = new ArrayList(arrives ? tail.subList(0, tail.size() - 1) : tail);
            Vec3 point = DungeonGraph.facePoint(end, face);
            out.add(reached.equals(standing) ? PathStep.warpFrom(standingEye, standing, point) : PathStep.warp(reached, point));
            out.add(PathStep.arrive(end));
            return out;
         }
      } else {
         return tail;
      }
   }

   private static void again(String reason, boolean progressed) {
      if (chainsFlown >= 12) {
         Logger.warn("cross-room out of chains, flown=" + chainsFlown + " max=12");
         abort(reason);
      } else {
         if (progressed) {
            attemptsLeft = 3;
         } else {
            if (attemptsLeft <= 0) {
               abort(reason);
               return;
            }

            attemptsLeft--;
         }

         failedWarp = progressed ? null : firedWarp;
         retryReason = reason;
         int sinceUse = PathfinderWarps.sinceLastUse(Minecraft.getInstance().player);
         retryIn = sinceUse >= 20 ? 2 : Math.max(2, 20 - sinceUse);
         phase = CrossRoomRun.Phase.PAUSED;
         RouteRunner.cancel();
         Logger.warn(
            "cross-room retrying to "
               + targetRoom
               + " in "
               + retryIn
               + " ticks ("
               + reason
               + "), "
               + attemptsLeft
               + " attempt(s) left, "
               + chainsFlown
               + " of 12 chains flown"
               + (avoid.isEmpty() ? "" : ", planning round " + avoid.size() + " landing(s)")
         );
      }
   }

   private static void restart() {
      String target = targetRoom;
      Runnable done = onDone;
      Set<Long> tried = Set.copyOf(triedDoors);
      int left = attemptsLeft;
      String refused = failedWarp;
      Set<BlockPos> refusedLandings = Set.copyOf(avoid);
      int flown = chainsFlown;
      int walks = walkOuts;
      BlockPos asked = askedFor;
      cancel();
      triedDoors.addAll(tried);
      failedWarp = refused;
      avoid.addAll(refusedLandings);
      chainsFlown = flown;
      walkOuts = walks;
      String why = start(target, asked, done);
      if (why == null) {
         attemptsLeft = left;
      } else {
         failure = why;
         Logger.warn("cross-room stopped: " + why);
         if (done != null) {
            done.run();
         }
      }
   }

   private static boolean walkOut(Snapshot snapshot, Request request) {
      if (walkOuts >= 2) {
         return false;
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null && !lavaNear(level, request.standing())) {
            List<BlockPos> escapes = escape(snapshot, request);
            if (escapes.isEmpty()) {
               return false;
            } else if (Autopilot.active()) {
               return false;
            } else {
               takeWalker();
               List<BlockPos> feet = new ArrayList(escapes.size());

               for (BlockPos landing : escapes) {
                  feet.add(landing.above());
               }

               BlockPos reach = Autopilot.nearestReachable(feet);
               if (reach == null) {
                  Logger.info(
                     "cross-room: no warp leaves "
                        + request.standing().toShortString()
                        + " and the walker reaches none of the "
                        + escapes.size()
                        + " landing(s) round it a route leaves from"
                  );
                  releaseWalker();
                  return false;
               } else {
                  BlockPos landing = reach.below();
                  if (lavaNear(level, landing)) {
                     Logger.info(
                        "cross-room: no warp leaves "
                           + request.standing().toShortString()
                           + ", and the nearest landing a walk reaches, "
                           + landing.toShortString()
                           + ", is beside lava; the walk out is left to you"
                     );
                     releaseWalker();
                     return false;
                  } else if (!Autopilot.goTo(reach)) {
                     Logger.info("cross-room: the walker has no way to " + landing.toShortString() + " (" + Autopilot.failure() + ")");
                     releaseWalker();
                     return false;
                  } else {
                     walkTo = landing;
                     walkTicks = 0;
                     stillTicks = 0;
                     walkOuts++;
                     phase = CrossRoomRun.Phase.WALKING;
                     Logger.info(
                        "cross-room: no warp leaves "
                           + request.standing().toShortString()
                           + " for "
                           + targetRoom
                           + "; walking to "
                           + landing.toShortString()
                           + ", the nearest landing by foot a route leaves from ("
                           + escapes.size()
                           + " asked)"
                     );
                     return true;
                  }
               }
            }
         } else {
            Logger.info("cross-room: no warp leaves " + request.standing().toShortString() + ", and with lava round it the walk out is left to you");
            return false;
         }
      }
   }

   private static boolean lavaNear(ClientLevel level, BlockPos landing) {
      MutableBlockPos at = new MutableBlockPos();

      for (int dx = -4; dx <= 4; dx++) {
         for (int dz = -4; dz <= 4; dz++) {
            for (int dy = -6; dy <= 2; dy++) {
               at.set(landing.getX() + dx, landing.getY() + dy, landing.getZ() + dz);
               if (level.getBlockState(at).is(Blocks.LAVA)) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static boolean walkIn(Snapshot snapshot, Request request, BlockPos goal) {
      Nodes room = snapshot.roomAt(goal.getX(), goal.getZ());
      if (room != null && room.count != 0) {
         Integer[] order = new Integer[room.count];

         for (int node = 0; node < room.count; node++) {
            order[node] = node;
         }

         Arrays.sort(order, Comparator.comparingDouble(nodex -> {
            BlockPos atx = room.pos(nodex);
            double dx = atx.getX() - goal.getX();
            double dy = (atx.getY() - goal.getY()) * 3.0;
            double dz = atx.getZ() - goal.getZ();
            return dx * dx + dy * dy + dz * dz;
         }));
         int asked = 0;
         long deadline = System.nanoTime() + 8000000L;
         Integer[] var8 = order;
         int var9 = order.length;

         for (int var10 = 0; var10 < var9; var10++) {
            int node = var8[var10];
            BlockPos at = room.pos(node);
            if (!at.equals(goal)) {
               if (++asked > 400 || System.nanoTime() > deadline) {
                  break;
               }

               Plan plan = WarpRoute.plan(
                  snapshot, new Request(request.standing(), request.eye(), new WarpRoute$Goal.Block(at), request.openDoorways(), request.avoid())
               );
               if (plan.found()) {
                  walkInto = goal;
                  lastPlanNanos = plan.nanos();
                  plannedOverGraph = true;
                  Logger.info(
                     "cross-room: no warp reaches "
                        + goal.toShortString()
                        + "; flying to "
                        + at.toShortString()
                        + ", the nearest landing a route reaches, and walking the rest: "
                        + plan.describe()
                        + " "
                        + plan.hops()
                  );
                  collect(NavPlanner$Result.of(plan.steps()));
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static void startWalkIn() {
      BlockPos goal = walkInto;
      walkInto = null;
      if (Autopilot.active()) {
         abort("couldn't walk the last stretch to " + goal.toShortString() + ", the walker is busy");
      } else {
         takeWalker();
         walkTo = goal;
         if (!Autopilot.goTo(goal.above())) {
            abort("couldn't walk the last stretch to " + goal.toShortString() + " (" + Autopilot.failure() + ")");
         } else {
            walkingIn = true;
            walkTicks = 0;
            stillTicks = 0;
            phase = CrossRoomRun.Phase.WALKING;
            Logger.info("cross-room: walking the last stretch to " + goal.toShortString());
         }
      }
   }

   private static void takeWalker() {
      walkerWasQuiet = PathfinderModule.quiet;
      PathfinderModule.quiet = true;
      PathfinderModule walker = PathfinderModule.I;
      if (walker != null) {
         walker.applyConfig();
      }
   }

   private static void releaseWalker() {
      walkTo = null;
      PathfinderModule.quiet = walkerWasQuiet;
   }

   static List<BlockPos> escape(Snapshot snapshot, Request request) {
      BlockPos standing = request.standing();
      Nodes room = snapshot.roomAt(standing.getX(), standing.getZ());
      if (room != null && room.count != 0) {
         Integer[] order = new Integer[room.count];

         for (int node = 0; node < room.count; node++) {
            order[node] = node;
         }

         Arrays.sort(order, Comparator.comparingDouble(node -> {
            BlockPos atx = room.pos(node);
            double dx = atx.getX() - standing.getX();
            double dy = (atx.getY() - standing.getY()) * 3.0;
            double dz = atx.getZ() - standing.getZ();
            return dx * dx + dy * dy + dz * dz;
         }));
         List<BlockPos> out = new ArrayList();
         int asked = 0;
         int sampled = 0;
         long deadline = System.nanoTime() + 8000000L;
         int stride = Math.max(1, (room.count - 64) / 336);

         for (int i = 0; i < order.length; i++) {
            if (i < 64 || (i - 64) % stride == 0) {
               BlockPos at = room.pos(order[i]);
               if (at.distManhattan(standing) > 1) {
                  boolean near = i < 64;
                  if (!near || out.size() < 16) {
                     asked++;
                     if (asked > 400 || sampled >= 16 || System.nanoTime() > deadline) {
                        break;
                     }

                     Plan plan = WarpRoute.plan(snapshot, new Request(at, room.eye(order[i]), request.goal(), request.openDoorways(), request.avoid()));
                     if (plan.found()) {
                        out.add(at);
                        if (!near) {
                           sampled++;
                        }
                     }
                  }
               }
            }
         }

         return out;
      } else {
         return List.of();
      }
   }

   private static void walking(LocalPlayer self) {
      walkTicks++;
      String failed = Autopilot.failure();
      if (failed != null) {
         abort("couldn't walk out of here to a spot a warp leaves from (" + failed + ")");
      } else if (walkTicks > 400) {
         abort("walking out of here took too long");
      } else if (!Autopilot.active()) {
         if (!Autopilot.arrived()) {
            abort("you took over the walk");
         } else {
            Vec3 motion = self.getDeltaMovement();
            stillTicks = motion.x * motion.x + motion.z * motion.z < 1.0E-4 ? stillTicks + 1 : 0;
            if (stillTicks >= 3) {
               if (walkingIn) {
                  BlockPos on = standingOn(self);
                  if (!on.equals(walkTo)) {
                     abort("the walk ended on " + on.toShortString() + ", not on " + walkTo.toShortString());
                  } else {
                     Logger.info("cross-room: walked the last stretch to " + self.blockPosition().toShortString() + " in " + walkTicks + " ticks");
                     finish();
                  }
               } else {
                  Logger.info(
                     "cross-room: walked out to "
                        + self.blockPosition().toShortString()
                        + " in "
                        + walkTicks
                        + " ticks; planning the rest of the way to "
                        + targetRoom
                  );
                  releaseWalker();
                  restart();
               }
            }
         }
      }
   }

   private static void startOpening() {
      BlockPos door = doorToOpen;
      triedDoors.add(key(door));
      if (!DoorChannel.open(door)) {
         reopen();
      } else {
         waited = 0;
         phase = CrossRoomRun.Phase.OPENING;
         Logger.info("cross-room opening the wither door at " + door.toShortString());
      }
   }

   private static void reopen() {
      String target = targetRoom;
      Runnable done = onDone;
      Set<Long> tried = Set.copyOf(triedDoors);
      int left = attemptsLeft;
      Set<BlockPos> refusedLandings = Set.copyOf(avoid);
      int flown = chainsFlown;
      int walks = walkOuts;
      BlockPos asked = askedFor;
      cancel();
      triedDoors.addAll(tried);
      avoid.addAll(refusedLandings);
      chainsFlown = flown;
      walkOuts = walks;
      String refused = start(target, asked, done);
      if (refused == null) {
         attemptsLeft = left;
      } else {
         failure = refused;
         Logger.warn("cross-room stopped: " + refused);
         if (done != null) {
            done.run();
         }
      }
   }

   private static void collect(NavPlanner$Result ready) {
      if (phase == CrossRoomRun.Phase.PLANNING) {
         ClientLevel steps = Minecraft.getInstance().level;
         if (steps instanceof ClientLevel) {
            if (ready.failure() != null) {
               abort(ready.failure());
               return;
            }

            List<PathStep> stepsx = capped(ready.steps());
            String first = null;

            for (PathStep step : stepsx) {
               if (step.action() == Action.WARP) {
                  first = step.from().toShortString() + " -> " + step.at();
                  break;
               }
            }

            if (first != null && first.equals(failedWarp)) {
               abort("the way out of here is blocked, the wand won't take the first warp");
               return;
            }

            LocalPlayer self = Minecraft.getInstance().player;
            Preflight refused = self == null ? null : preflight(steps, self, stepsx);
            if (refused != null) {
               boolean graph = plannedOverGraph;
               plannedOverGraph = false;
               if (refused.landing() != null) {
                  avoid.add(refused.landing());
               }

               if (graph && refused.hop() > 1 && ++preflightRounds <= 3) {
                  Logger.warn(
                     "cross-room pre-flight refused hop "
                        + refused.hop()
                        + " of "
                        + warps(stepsx)
                        + " ("
                        + refused.why()
                        + "); planning again round "
                        + refused.landing().toShortString()
                        + ", round "
                        + preflightRounds
                        + " of 3"
                  );
                  waited = 0;
                  phase = CrossRoomRun.Phase.GRAPHS;
                  tryDungeonGraph = true;
                  return;
               }

               phase = CrossRoomRun.Phase.RUNNING;
               Logger.warn("cross-room pre-flight refused hop " + refused.hop() + " of " + warps(stepsx) + " (" + refused.why() + ")");
               again("a warp no longer lands where it was planned", false);
               return;
            }

            plannedOverGraph = false;
            firedWarp = first;
            waited = 0;
            phase = CrossRoomRun.Phase.RUNNING;
            chainsFlown++;
            route = List.copyOf(stepsx);
            Logger.info(
               "cross-room pre-flight: every hop of "
                  + warps(stepsx)
                  + " stops on the live world where the plan says"
                  + (unverified == 0 ? "" : " (" + unverified + " not checked: their chunks are not loaded here, the graph's copy stands)")
                  + "; firing"
            );
            if (!RouteRunner.start(stepsx, LevelView.of(steps, false), stepx -> {}, () -> {})) {
               abort("something else was already running the wand");
            }

            return;
         }
      }
   }

   private static List<PathStep> capped(List<PathStep> steps) {
      cappedAt = null;
      if (maxHops > 0 && warps(steps) > maxHops) {
         List<PathStep> out = new ArrayList();
         int warps = 0;

         for (int i = 0; i < steps.size(); i++) {
            PathStep step = (PathStep)steps.get(i);
            out.add(step);
            if (step.action() == Action.WARP) {
               if (++warps == maxHops && i + 1 < steps.size()) {
                  cappedAt = ((PathStep)steps.get(i + 1)).from();
                  out.add(PathStep.arrive(cappedAt));
                  Logger.info("cross-room: the route cut to its first " + maxHops + " of " + warps(steps) + " warps, ending at " + cappedAt.toShortString());
                  return out;
               }
            }
         }

         return steps;
      } else {
         return steps;
      }
   }

   private static int warps(List<PathStep> steps) {
      int count = 0;

      for (PathStep step : steps) {
         if (step.action() == Action.WARP) {
            count++;
         }
      }

      return count;
   }

   private static boolean loadedAlong(ClientLevel level, Vec3 from, Vec3 to) {
      double length = from.distanceTo(to);
      int samples = Math.max(1, (int)Math.ceil(length / 4.0));

      for (int i = 0; i <= samples; i++) {
         Vec3 at = from.lerp(to, (double)i / samples);
         if (level.getChunkSource().getChunk((int)Math.floor(at.x) >> 4, (int)Math.floor(at.z) >> 4, false) == null) {
            return false;
         }
      }

      return true;
   }

   private static Preflight preflight(ClientLevel level, LocalPlayer self, List<PathStep> steps) {
      LevelView view = LevelView.of(level, false);
      unverified = 0;
      int hop = 0;

      for (PathStep step : steps) {
         if (step.action() == Action.WARP) {
            hop++;
            BlockPos landing = step.target();
            Aim aim = step.aim(view);
            if (hop == 1) {
               com.notmeower.client.etherpath.PathfinderWarps.Hop opening = new com.notmeower.client.etherpath.PathfinderWarps.Hop(
                  aim, step.from(), landing, step.at(), step.eye()
               );
               if (PathfinderWarps.opening(level, self, opening) == null) {
                  return new Preflight(hop, null, "the first warp does not land from where you stand: " + PathfinderWarps.explainOpening(level, self, opening));
               }
            } else {
               Vec3 eye = EtherGeometry.eyeOn(view, step.from());
               if (!loadedAlong(level, eye, step.at())) {
                  unverified++;
               } else {
                  for (double lift : DungeonGraph.KNOWN_EYES) {
                     Vec3 from = eye.add(0.0, lift, 0.0);
                     BlockPos hit = Etherwarps.hit(level, from, aim.yaw(), aim.pitch());
                     BlockPos stand = Etherwarps.support(level, hit);
                     if (!landing.equals(stand)) {
                        String eyeName = lift == 0.0 ? "settled" : "hover";
                        return new Preflight(
                           hop,
                           landing,
                           step.from().toShortString()
                              + " -> "
                              + landing.toShortString()
                              + String.format(Locale.ROOT, " yaw %.3f pitch %.3f", aim.yaw(), aim.pitch())
                              + " from the "
                              + eyeName
                              + " eye "
                              + (
                                 hit == null
                                    ? "meets nothing in range"
                                    : "stops at "
                                       + hit.toShortString()
                                       + " ("
                                       + Etherwarps.name(level, hit)
                                       + ")"
                                       + (stand == null ? ", which is no landing" : ", landing on " + stand.toShortString())
                              )
                        );
                     }
                  }
               }
            }
         }
      }

      return null;
   }

   private static void abort(String reason) {
      failure = reason;
      LocalPlayer self = Minecraft.getInstance().player;
      Logger.warn("cross-room stopped" + (self == null ? "" : " at " + self.blockPosition().toShortString()) + ": " + reason);
      Runnable done = onDone;
      cancel();
      failure = reason;
      if (done != null) {
         done.run();
      }
   }

   private static void finish() {
      LocalPlayer self = Minecraft.getInstance().player;
      Logger.info(
         "cross-room arrived at "
            + targetRoom
            + (self == null ? "" : ", standing at " + self.blockPosition().toShortString())
            + ", "
            + chainsFlown
            + " chain(s) flown"
      );
      Runnable done = onDone;
      cancel();
      if (done != null) {
         done.run();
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
   private static enum Phase {
      IDLE,
      GRAPHS,
      PLANNING,
      RUNNING,
      OPENING,
      PAUSED,
      WALKING;
   }
}
