package com.notmeower.client.pathfind;

import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.pathfind.PathPlan.Waypoint;
import com.notmeower.client.pathfind.Pathfinder.1;
import com.notmeower.client.pathfind.Pathfinder.Config;
import com.notmeower.client.pathfind.Pathfinder.DoorAhead;
import com.notmeower.client.pathfind.render.PathDebug;
import com.notmeower.client.pathfind.render.PathTrail;
import com.notmeower.client.pathfind.search.AStar;
import com.notmeower.client.pathfind.search.Terrain;
import com.notmeower.client.pathfind.search.WorldSnapshot;
import com.notmeower.client.pathfind.search.AStar.Result;
import com.notmeower.client.pathfind.tasks.DoorRun;
import com.notmeower.client.pathfind.tasks.Doors;
import com.notmeower.client.pathfind.walk.LeapSim;
import com.notmeower.client.pathfind.walk.PathAim;
import com.notmeower.client.pathfind.walk.PathWalker;
import com.notmeower.client.pathfind.walk.SpeedWalker;
import com.notmeower.client.pathfind.walk.Walker;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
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
public final class Pathfinder {
   private static final long REPLAN_INTERVAL_MS = 1200L;
   private static final long IMPROVE_INTERVAL_MS = 500L;
   private static final double IMPROVE_GAIN = 3.0;
   private static final float REPLAN_FALL_BLOCKS = 2.5F;
   private static final long REPLAN_COOLDOWN_MS = 350L;
   private static final double NO_PROGRESS_RADIUS = 3.0;
   static final double STANDSTILL_ROUTE = 2.0;
   private static final long STALL_TIMEOUT_MS = 8000L;
   private static double bestWaypointDist = Double.MAX_VALUE;
   private static PathPlan plan;
   private static Walker walker;
   private static BlockPos goal;
   private static boolean arrived;
   private static String failure;
   private static long lastPlanMs;
   private static double bestGoalDist;
   private static long lastProgressMs;
   private static int lastWaypoint;
   private static int planCount;
   private static double planMsTotal;
   private static boolean lastExhausted;
   private static int lastReachable;
   private static boolean lastRouteOptimal;
   private static List<BlockPos> routeNodes = List.of();
   private static double[] routeCosts = new double[0];
   private static final double RESUME_REACH = 1.5;
   private static boolean escapeJumps;
   private static double arriveWithin;
   private static final int ORBIT_STUCKS = 3;
   private static final double ORBIT_RADIUS = 5.0;
   private static Vec3 stuckAt;
   private static int stuckStreak;
   private static boolean orbitDumped;
   private static final long SNAPSHOT_COOLDOWN_MS = 60000L;
   private static final int SNAPSHOT_MARGIN = 24;
   private static final int SNAPSHOT_MAX_RADIUS = 64;
   private static final int SNAPSHOT_MAX_VERTICAL = 48;
   private static long lastSnapshotMs;
   private static final int LOOP_SAMPLE_TICKS = 4;
   private static final int LOOP_HISTORY = 60;
   private static final int LOOP_REVISITS = 4;
   private static final int LOOP_MIN_SEPARATION = 6;
   private static final int LOOP_MAX_REPORTS = 3;
   private static final long LOOP_REPORT_COOLDOWN_MS = 4000L;
   private static final ArrayDeque<long[]> loopHistory = new ArrayDeque();
   private static int loopSampleCounter;
   private static int loopReports;
   private static long lastLoopReportMs;
   private static DoorAhead routeDoor;
   private static final int DOOR_LOOKAHEAD = 10;
   private static final int PICK_BUDGET = 40000;
   private static final int PICK_MILLIS = 12;
   private static final double SWITCH_SLACK = 4.0;
   private static long searchUntil = Long.MAX_VALUE;
   private static final double PARTIAL_GAIN = 2.0;
   private static double lastRouteCost;
   private static Terrain cachedTerrain;
   private static Object cachedTerrainLevel;
   private static long cachedTerrainVersion = -1L;
   private static double cachedTerrainHeight = Double.NaN;
   private static double cachedTerrainStep = Double.NaN;
   private static Terrain cachedDoorTerrain;
   private static Object cachedDoorTerrainLevel;
   private static long cachedDoorTerrainVersion = -1L;
   private static double cachedDoorTerrainHeight = Double.NaN;
   private static double cachedDoorTerrainStep = Double.NaN;
   private static Set<Long> cachedDoorTerrainCells = Set.of();
   static volatile long blockVersion;
   static volatile long chunkLoads;
   static volatile long chunkDrops;
   private static long plannedAtVersion;
   private static long plannedAtLoads;
   private static long plannedAtDrops;
   private static final int TERRAIN_KEEP = 524288;
   static boolean startOnTheRun;
   private static Object cachedPlanLevel;
   private static long cachedPlanTick = Long.MIN_VALUE;
   private static boolean cachedPlanFolded;
   private static Map<Long, BlockPos> cachedDoorCells = Map.of();
   private static final int DOOR_REFRESH_TICKS = 4;
   private static final int DOOR_SCAN_RADIUS = 96;
   private static boolean autoDoors = true;

   public static String planCost() {
      return String.format(Locale.ROOT, "%d plans, %.0fms total (%.0fms avg)", planCount, planMsTotal, planCount == 0 ? 0.0 : planMsTotal / planCount);
   }

   private Pathfinder() {
   }

   public static boolean active() {
      return plan != null;
   }

   public static boolean lastSearchExhausted() {
      return lastExhausted;
   }

   public static PathPlan plan() {
      return plan;
   }

   public static BlockPos goal() {
      return goal;
   }

   public static boolean arrived() {
      return arrived;
   }

   public static String failure() {
      return failure;
   }

   public static int wedgeTicks() {
      return PathWalker.wedgeTicksTotal;
   }

   public static int collisionTicks() {
      return PathWalker.collisionTicksTotal;
   }

   public static int shortcuts() {
      return PathWalker.shortcutsTotal;
   }

   public static int sprintTicks() {
      return PathWalker.sprintTicksTotal;
   }

   public static int groundTicks() {
      return PathWalker.groundTicksTotal;
   }

   public static String sprintBrakes() {
      return PathWalker.noSprintClimbTicks
         + " climb / "
         + PathWalker.noSprintCornerTicks
         + " corner / "
         + PathWalker.noSprintYawTicks
         + " turning / "
         + PathWalker.noSprintPredictTicks
         + " predicted clip; "
         + PathWalker.climbSprintTicks
         + " climb ticks sprinted";
   }

   public static String describePlan() {
      if (plan == null) {
         return "no plan";
      } else {
         List<Waypoint> w = plan.waypoints();
         StringBuilder sb = new StringBuilder(
            String.format("%n  [plan] %d keypoints over %.1f blocks (raw path %d nodes)%n", w.size(), plan.length(), plan.raw().size())
         );

         for (int i = 0; i < w.size(); i++) {
            Vec3 p = ((Waypoint)w.get(i)).pos();
            double leg = i == 0 ? 0.0 : p.distanceTo(((Waypoint)w.get(i - 1)).pos());
            double turn = 0.0;
            if (i > 0 && i + 1 < w.size()) {
               Vec3 a = ((Waypoint)w.get(i - 1)).pos();
               Vec3 c = ((Waypoint)w.get(i + 1)).pos();
               turn = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(c.z - p.z, c.x - p.x) - Math.atan2(p.z - a.z, p.x - a.x))));
            }

            sb.append(
               String.format(
                  "  [plan] %2d (%7.2f,%6.2f,%7.2f) leg=%5.2f dy=%+5.2f turn=%3.0f%s%s%n",
                  i,
                  p.x,
                  p.y,
                  p.z,
                  leg,
                  i == 0 ? 0.0 : p.y - ((Waypoint)w.get(i - 1)).pos().y,
                  turn,
                  ((Waypoint)w.get(i)).jumpToReach() ? " JUMP" : "",
                  ((Waypoint)w.get(i)).gapJump() ? " GAP" : ""
               )
            );
         }

         return sb.toString();
      }
   }

   public static String legBreaks() {
      return PathPlan.legsEndedByJump
         + " by jump / "
         + PathPlan.legsEndedByClearance
         + " by clearance; what BOUND them: "
         + PathPlan.bindingNoFloor
         + " no-floor / "
         + PathPlan.bindingRise
         + " step-up / "
         + PathPlan.bindingDrop
         + " drop / "
         + PathPlan.bindingWidth
         + " too-narrow";
   }

   public static double routeLength() {
      return plan == null ? 0.0 : plan.length();
   }

   public static int waypointCount() {
      return plan == null ? 0 : plan.waypoints().size();
   }

   static String walkerStyle() {
      return walker instanceof SpeedWalker ? "speed" : (walker instanceof PathWalker ? "path" : "none");
   }

   public static int waypointIndex() {
      return walker == null ? 0 : walker.waypointIndex();
   }

   public static Input inputOverride() {
      if (walker != null && !blockedByScreen()) {
         Input input = walker.input();
         return input.equals(Input.EMPTY) && !walker.deliberatelyIdle() ? null : input;
      } else {
         return null;
      }
   }

   public static boolean blockedByScreen() {
      Screen screen = Minecraft.getInstance().screen;
      return screen != null && !(screen instanceof ChatScreen);
   }

   public static boolean goTo(BlockPos destination, Config config) {
      return goTo(destination, config, 0.0);
   }

   public static boolean goTo(BlockPos destination, Config config, double within) {
      arriveWithin = within;
      beginJourney(destination);
      PathDebug.setEnabled(config.debug());
      PathDebug.onGoTo(destination);
      if (replan(config, true)) {
         return true;
      } else {
         finish(failure);
         return false;
      }
   }

   static boolean resumeOnRoute(BlockPos destination, Config config, double within) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null
         && plan != null
         && walker != null
         && plan.complete()
         && goal != null
         && goal.equals(destination)
         && !routeNodes.isEmpty()
         && routeCosts.length == routeNodes.size()) {
         Terrain terrain = planningTerrain(player);
         BlockPos start = startNear(terrain, player, 1, 1);
         if (start == null) {
            return false;
         } else {
            int index = -1;
            double best = 2.25;

            for (int i = 0; i < routeNodes.size(); i++) {
               BlockPos node = (BlockPos)routeNodes.get(i);
               if (node.getY() == start.getY()) {
                  double dx = node.getX() - start.getX();
                  double dz = node.getZ() - start.getZ();
                  double d2 = dx * dx + dz * dz;
                  if (d2 <= best) {
                     best = d2;
                     index = i;
                  }
               }
            }

            if (index >= 0 && index < routeNodes.size() - 1) {
               List<BlockPos> tail = routeNodes.subList(index, routeNodes.size());
               boolean lead = !((BlockPos)tail.get(0)).equals(start);
               List<BlockPos> rest = new ArrayList(tail.size() + 1);
               double[] costs = new double[tail.size() + (lead ? 1 : 0)];
               if (lead) {
                  rest.add(start);
               }

               rest.addAll(tail);

               for (int ix = 0; ix < tail.size(); ix++) {
                  costs[ix + (lead ? 1 : 0)] = routeCosts[index + ix] - routeCosts[index];
               }

               Result cut = new Result(List.copyOf(rest), true, 0, false, List.of(), lastRouteCost - routeCosts[index], costs);
               BlockPos target = (BlockPos)rest.get(rest.size() - 1);
               PathPlan built = PathPlan.simplify(terrain, cut, target);
               if (built.isEmpty()) {
                  return false;
               } else {
                  arriveWithin = within;
                  bestWaypointDist = Double.MAX_VALUE;
                  lastWaypoint = -1;
                  lastProgressMs = System.currentTimeMillis();
                  lastRouteCost = cut.cost();
                  routeNodes = cut.nodes();
                  routeCosts = cut.costs();
                  plan = built;
                  walker = walkerFor(built, config);
                  PathTrail.snapshotRoute(built);
                  PathDebug.event("taken on from the landing at node " + index + " of the route, " + rest.size() + " left; no search");
                  PathDebug.onPlan(built, start, target);
                  return true;
               }
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static void beginJourney(BlockPos destination) {
      arrived = false;
      failure = null;
      routeDoor = null;
      goal = destination;
      bestGoalDist = Double.MAX_VALUE;
      bestWaypointDist = Double.MAX_VALUE;
      lastProgressMs = System.currentTimeMillis();
      lastWaypoint = -1;
      stuckAt = null;
      stuckStreak = 0;
      orbitDumped = false;
      resetLoopDetector();
      PathWalker.resetRunupMemory();
      PathTrail.begin();
      PathWalker.wedgeTicksTotal = 0;
      PathWalker.shortcutsTotal = 0;
      PathWalker.collisionTicksTotal = 0;
      PathWalker.sprintTicksTotal = 0;
      PathWalker.groundTicksTotal = 0;
      PathWalker.noSprintClimbTicks = 0;
      PathWalker.noSprintCornerTicks = 0;
      PathWalker.noSprintYawTicks = 0;
      PathWalker.noSprintPredictTicks = 0;
      PathWalker.climbSprintTicks = 0;
   }

   public static void stop() {
      PathDebug.event("stopped");
      PathDebug.closeFile();
      plan = null;
      walker = null;
      goal = null;
      PathAim.clear();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void tick(Config config) {
      if (plan != null) {
         Minecraft mc = Minecraft.getInstance();
         LocalPlayer player = mc.player;
         if (player != null && mc.level != null) {
            PathAim.setResponsiveness(config.responsiveness());
            PathDebug.setEnabled(config.debug());
            long now = System.currentTimeMillis();
            if (blockedByScreen()) {
               lastProgressMs = now;
            } else {
               PathTrail.record(player);
               if (detectLoop(player, now)) {
                  BlockPos circling = walker.targetCell();
                  if (circling != null) {
                     AStar.sore(circling);
                  }

                  if (loopReports >= 3) {
                     finish("stuck going in circles");
                  } else {
                     replanEnRoute(config, true);
                  }
               } else {
                  double goalDist = distToGoal(player);
                  int wp = walker.waypointIndex();
                  double wpDist = walker.distanceToWaypoint(player);
                  if (wp != lastWaypoint) {
                     bestWaypointDist = Double.MAX_VALUE;
                  }

                  boolean closingOnWaypoint = !Double.isNaN(wpDist) && wpDist < bestWaypointDist - 0.5;
                  if (!(goalDist < bestGoalDist - 0.5) && wp == lastWaypoint && !closingOnWaypoint) {
                     if (now - lastProgressMs > 8000L) {
                        dumpFailure(player, "no progress toward goal for 8s");
                        finish("stuck, it stopped getting any closer");
                        return;
                     }
                  } else {
                     bestGoalDist = Math.min(bestGoalDist, goalDist);
                     if (!Double.isNaN(wpDist)) {
                        bestWaypointDist = Math.min(bestWaypointDist, wpDist);
                     }

                     lastWaypoint = wp;
                     lastProgressMs = now;
                  }

                  boolean routeIsPartial = !plan.complete();
                  boolean progressStalled = now - lastProgressMs > 1200L;
                  boolean mustReplan = routeIsPartial || progressStalled;
                  long replanInterval = mustReplan ? 1200L : 500L;
                  boolean longFall = !player.onGround() && player.fallDistance > 2.5;
                  if (!mustReplan && lastRouteOptimal
                     || now - lastPlanMs <= replanInterval
                     || !player.onGround() && !longFall
                     || walker.manoeuvring()
                     || atGoal(player)
                     || replanEnRoute(config, progressStalled)) {
                     DoorAhead door = doorAhead(player);
                     if (door != null) {
                        routeDoor = door;
                        finish("walked up to the shut door at " + door.door().toShortString());
                     } else {
                        switch (1.$SwitchMap$com$notmeower$client$pathfind$walk$PathWalker$Status[walker.tick(player).ordinal()]) {
                           case 1:
                           default:
                              break;
                           case 2:
                              if (!plan.complete() && !atGoal(player)) {
                                 if (now - lastPlanMs < 350L) {
                                    return;
                                 }

                                 PathDebug.event("partial route end — replanning onward");
                                 if (!replan(config, true)) {
                                    dumpFailure(player, "no route onward from the end of a partial route");
                                    finish("no route onward");
                                 }
                              } else {
                                 PathDebug.event("arrived at goal");
                                 arrived = true;
                                 finish(null);
                              }
                              break;
                           case 3:
                              if (now - lastPlanMs >= 350L) {
                                 noteStuck(player);
                                 PathDebug.event("stuck — replanning from here");
                                 boolean orbiting = stuckStreak >= 3;
                                 boolean found = !orbiting && replan(config, true);
                                 if (plan == null) {
                                    return;
                                 }

                                 if (!found) {
                                    if (stuckStreak <= 3 && config.jump() && Autopilot.fastStyle() && SpeedWalker.speedOf(player) >= 0.3) {
                                       escapeJumps = true;

                                       try {
                                          found = replan(config, true);
                                       } finally {
                                          escapeJumps = false;
                                       }

                                       if (plan == null) {
                                          return;
                                       }

                                       if (found) {
                                          PathDebug.event("walled in on foot — jumping out");
                                          return;
                                       }
                                    }

                                    String why = orbiting
                                       ? "stuck " + stuckStreak + " times in the same spot, no way through on foot"
                                       : (failure == null ? "stuck, no way on from here" : failure);
                                    if (!orbiting) {
                                       dumpFailure(player, "stuck, and no way on from here");
                                    }

                                    finish(why);
                                 }
                              }
                        }
                     }
                  }
               }
            }
         } else {
            stop();
         }
      }
   }

   private static void noteStuck(LocalPlayer player) {
      BlockPos failed = walker == null ? null : walker.targetCell();
      if (failed != null) {
         AStar.sore(failed);
      }

      Vec3 here = player.position();
      if (stuckAt != null && here.distanceTo(stuckAt) < 5.0) {
         stuckStreak++;
      } else {
         stuckStreak = 1;
      }

      stuckAt = here;
      if (stuckStreak >= 3) {
         dumpFailure(player, "stuck " + stuckStreak + " times within 5 blocks — orbiting");
      }
   }

   private static void resetLoopDetector() {
      loopHistory.clear();
      loopSampleCounter = 0;
      loopReports = 0;
      lastLoopReportMs = 0L;
   }

   private static boolean detectLoop(LocalPlayer player, long now) {
      if (walker != null && ++loopSampleCounter >= 4) {
         loopSampleCounter = 0;
         long cell = BlockPos.asLong(player.getBlockX(), player.getBlockY(), player.getBlockZ());
         long stamp = loopHistory.isEmpty() ? 0L : ((long[])loopHistory.peekLast())[1] + 1L;
         loopHistory.addLast(new long[]{cell, stamp});

         while (loopHistory.size() > 60) {
            loopHistory.pollFirst();
         }

         if (loopReports < 3 && now - lastLoopReportMs >= 4000L && loopHistory.size() >= 30) {
            int visits = separatedVisits(loopHistory, cell, 6);
            if (visits < 4) {
               return false;
            } else {
               loopReports++;
               lastLoopReportMs = now;
               int distinct = (int)loopHistory.stream().mapToLong(e -> e[0]).distinct().count();
               String what = String.format(
                  "LOOP: back on the same block %d times in %d samples, over only %d distinct blocks", visits, loopHistory.size(), distinct
               );
               dumpDiagnostic(player, what, "LOOP");
               loopHistory.clear();
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   static int separatedVisits(Iterable<long[]> history, long cell, int minSeparation) {
      int visits = 0;
      boolean seen = false;
      boolean away = false;
      long lastStamp = 0L;

      for (long[] entry : history) {
         if (entry[0] != cell) {
            away = true;
         } else {
            if (!seen) {
               visits = 1;
               seen = true;
               lastStamp = entry[1];
            } else if (away && entry[1] - lastStamp >= minSeparation) {
               visits++;
               lastStamp = entry[1];
            }

            away = false;
         }
      }

      return visits;
   }

   static int loopRevisitThreshold() {
      return 4;
   }

   static void markStuck() {
      BlockPos failed = walker == null ? null : walker.targetCell();
      if (failed != null) {
         AStar.sore(failed);
      }
   }

   static void dumpFailure(LocalPlayer player, String why) {
      if (!orbitDumped && walker != null) {
         orbitDumped = true;
         dumpDiagnostic(player, why, "ROUTE FAILURE");
      }
   }

   private static void dumpDiagnostic(LocalPlayer player, String why, String kind) {
      if (walker != null && Dev.on()) {
         Vec3 here = player.position();
         StringBuilder sb = new StringBuilder();
         sb.append(String.format("%s at (%.1f %.1f %.1f); goal=%s%n", why, here.x, here.y, here.z, goal));
         sb.append(AStar.describeJump()).append(System.lineSeparator());
         sb.append(
            String.format(
               Locale.ROOT,
               "search  last search reached %d cells and %s — %s%n",
               lastReachable,
               lastExhausted ? "EXHAUSTED the reachable region" : "stopped on budget/loaded world",
               lastExhausted ? "the way on is sealed from here" : "there is more world it never saw"
            )
         );
         sb.append(walker.diagnose(player));
         sb.append(describePlan());
         String snapshot = "not captured";
         long now = System.currentTimeMillis();
         if (now - lastSnapshotMs < 60000L) {
            sb.append(String.format("world snapshot skipped — one was taken %ds ago%n", (now - lastSnapshotMs) / 1000L));
            PathDebug.dump(kind + " at (" + (int)here.x + " " + (int)here.y + " " + (int)here.z + ") — snapshot: skipped (rate-limited)", sb.toString());
         } else {
            lastSnapshotMs = now;

            try {
               Path out = PathDebug.file().getParent().resolve("snapshots").resolve("stuck-" + System.currentTimeMillis() + ".pfs");
               BlockPos from = player.blockPosition();
               BlockPos far = goal == null ? from : goal;
               BlockPos centre = new BlockPos((from.getX() + far.getX()) / 2, (from.getY() + far.getY()) / 2, (from.getZ() + far.getZ()) / 2);
               int halfX = Math.abs(from.getX() - far.getX()) / 2;
               int halfY = Math.abs(from.getY() - far.getY()) / 2;
               int halfZ = Math.abs(from.getZ() - far.getZ()) / 2;
               int radius = Math.min(64, Math.max(48, Math.max(halfX, halfZ) + 24));
               int vertical = Math.min(48, Math.max(24, halfY + 24));
               WorldSnapshot.capture(player.level(), centre, radius, vertical, vertical, player.getBbHeight(), terrainFor(player).stepHeight(), out);
               boolean holdsGoal = goal == null
                  || Math.abs(centre.getX() - far.getX()) <= radius
                     && Math.abs(centre.getZ() - far.getZ()) <= radius
                     && Math.abs(centre.getY() - far.getY()) <= vertical;
               sb.append(
                  String.format(
                     Locale.ROOT,
                     "snapshot  centred on %s, %d out and %d up/down — goal %s%n",
                     centre.toShortString(),
                     radius,
                     vertical,
                     goal == null ? "n/a" : (holdsGoal ? "IS in the box" : "is STILL outside it, the caps bit — read the replay accordingly")
                  )
               );
               snapshot = out.toString();
               sb.append(
                  String.format(
                     "%nreplay it headlessly:%n  ./gradlew test --tests '*SnapshotReplay*' -Psnap.file=%s -Psnap.from=%d,%d,%d -Psnap.to=%d,%d,%d%n",
                     out.toAbsolutePath(),
                     player.blockPosition().getX(),
                     player.blockPosition().getY(),
                     player.blockPosition().getZ(),
                     goal.getX(),
                     goal.getY(),
                     goal.getZ()
                  )
               );
            } catch (Exception var18) {
               sb.append("snapshot capture failed: ").append(var18).append(System.lineSeparator());
            }

            PathDebug.dump(kind + " at (" + (int)here.x + " " + (int)here.y + " " + (int)here.z + ") — snapshot: " + snapshot, sb.toString());
         }
      }
   }

   private static double distToGoal(LocalPlayer player) {
      if (goal == null) {
         return Double.MAX_VALUE;
      } else {
         double dx = player.getX() - (goal.getX() + 0.5);
         double dy = player.getY() - goal.getY();
         double dz = player.getZ() - (goal.getZ() + 0.5);
         return Math.sqrt(dx * dx + dy * dy + dz * dz);
      }
   }

   private static void finish(String reason) {
      PathDebug.event(reason == null ? "done" : "FINISH: " + reason);
      PathDebug.closeFile();
      failure = reason;
      plan = null;
      walker = null;
      PathAim.clear();
   }

   private static boolean atGoal(LocalPlayer player) {
      return goal != null && player.blockPosition().distSqr(goal) <= 2.0;
   }

   private static DoorAhead doorAhead(LocalPlayer player) {
      if (routeNodes.isEmpty()) {
         return null;
      } else {
         Map<Long, BlockPos> cells = doorCells(player);
         if (cells.isEmpty()) {
            return null;
         } else {
            int from = nearestRouteIndex(player);
            int to = Math.min(routeNodes.size(), from + 10);

            for (int i = from; i < to; i++) {
               BlockPos door = (BlockPos)cells.get(((BlockPos)routeNodes.get(i)).asLong());
               if (door != null) {
                  int back = i;

                  while (back > 0 && cells.containsKey(((BlockPos)routeNodes.get(back)).asLong())) {
                     back--;
                  }

                  return new DoorAhead(door, (BlockPos)routeNodes.get(back));
               }
            }

            return null;
         }
      }
   }

   public static DoorAhead takeRouteDoor() {
      DoorAhead door = routeDoor;
      routeDoor = null;
      return door;
   }

   private static boolean replanEnRoute(Config config, boolean mustReplace) {
      replan(config, mustReplace);
      return plan != null;
   }

   public static BlockPos goToNearest(List<BlockPos> targets, double reach, BlockPos keep, Config config, boolean walkIt) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && mc.level != null && !targets.isEmpty()) {
         Terrain terrain = terrainFor(player);
         BlockPos start = startNear(terrain, player, 2, 2);
         if (start == null) {
            return null;
         } else {
            long planStart = System.nanoTime();
            Result result = AStar.nearest(
               terrain,
               start,
               targets,
               reach,
               Math.min(config.budget(), 40000),
               config.radius(),
               config.planMillis() <= 0 ? 12 : Math.min(config.planMillis(), 12),
               keep,
               4.0
            );
            planCount++;
            planMsTotal = planMsTotal + (System.nanoTime() - planStart) / 1000000.0;
            if (result.complete() && !result.nodes().isEmpty()) {
               BlockPos end = (BlockPos)result.nodes().get(result.nodes().size() - 1);
               BlockPos winner = null;
               double best = Double.MAX_VALUE;

               for (BlockPos t : targets) {
                  double d = t.distSqr(end);
                  if (d < best) {
                     best = d;
                     winner = t;
                  }
               }

               if (walkIt && winner != null && !winner.equals(keep)) {
                  adopt(PathPlan.simplify(terrain, result, winner), result, winner, config);
               }

               return winner;
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   private static void adopt(PathPlan built, Result result, BlockPos destination, Config config) {
      if (!built.isEmpty()) {
         beginJourney(destination);
         PathDebug.setEnabled(config.debug());
         PathDebug.onGoTo(destination);
         lastPlanMs = System.currentTimeMillis();
         lastExhausted = result.exhausted();
         lastReachable = result.expanded();
         lastRouteCost = result.cost();
         lastRouteOptimal = result.complete();
         routeNodes = result.nodes();
         routeCosts = result.costs();
         plan = built;
         walker = walkerFor(built, config);
         PathTrail.snapshotRoute(built);
         PathDebug.onPlan(built, (BlockPos)routeNodes.get(0), destination);
      }
   }

   private static Result search(Terrain terrain, BlockPos start, BlockPos target, Config config, boolean retryGreedily) {
      LocalPlayer self = Minecraft.getInstance().player;
      boolean fast = self != null && Autopilot.fastStyle() && SpeedWalker.speedOf(self) >= 0.3;
      AStar.jumps = config.jump() && (escapeJumps || !fast);
      searchUntil = config.planMillis() <= 0 ? Long.MAX_VALUE : System.nanoTime() + config.planMillis() * 1000000L;

      try {
         Result result = searchWith(terrain, start, target, config, retryGreedily);
         if (fast && config.jump() && !escapeJumps && !result.complete() && result.exhausted() && passMillis(config) > 0) {
            AStar.jumps = true;
            AStar.leaps = false;
            Result hopping = searchWith(terrain, start, target, config, retryGreedily);
            if (hopping.complete()) {
               PathDebug.event("no walk without a jump: planned with hops");
               return hopping;
            }
         }

         return result;
      } finally {
         AStar.jumps = true;
         AStar.leaps = true;
      }
   }

   private static Result searchWith(Terrain terrain, BlockPos start, BlockPos target, Config config, boolean retryGreedily) {
      Result exact = AStar.find(
         terrain,
         start,
         target,
         config.budget(),
         config.radius(),
         Math.max(1, retryGreedily && config.planMillis() > 0 ? passMillis(config) * 3 / 5 : passMillis(config)),
         false
      );
      lastRouteOptimal = exact.complete();
      if (!exact.complete() && !exact.exhausted() && retryGreedily && passMillis(config) > 0) {
         Result pushed = AStar.find(terrain, start, target, config.budget(), config.radius(), passMillis(config), false, 3.0);
         if (!pushed.complete() && !closerToGoal(pushed, exact, target)) {
            return exact;
         } else {
            PathDebug.event(
               String.format(
                  Locale.ROOT,
                  "admissible search ran out at %d nodes — retried at weight %.1f: complete=%s, ~%.1fs",
                  exact.expanded(),
                  3.0,
                  pushed.complete(),
                  AStar.seconds(pushed.cost())
               )
            );
            return pushed;
         }
      } else {
         return exact;
      }
   }

   private static int passMillis(Config config) {
      return config.planMillis() <= 0 ? 32767 : (int)Math.max(0L, (searchUntil - System.nanoTime()) / 1000000L);
   }

   private static boolean closerToGoal(Result a, Result b, BlockPos target) {
      if (a.nodes().isEmpty()) {
         return false;
      } else {
         return b.nodes().isEmpty()
            ? true
            : ((BlockPos)a.nodes().get(a.nodes().size() - 1)).distSqr(target) < ((BlockPos)b.nodes().get(b.nodes().size() - 1)).distSqr(target);
      }
   }

   private static double remainingCost(LocalPlayer player) {
      return routeNodes.isEmpty() ? Double.MAX_VALUE : lastRouteCost - routeCosts[nearestRouteIndex(player)];
   }

   private static int nearestRouteIndex(LocalPlayer player) {
      BlockPos here = player.blockPosition();
      int nearest = 0;
      double best = Double.MAX_VALUE;

      for (int i = 0; i < routeNodes.size(); i++) {
         double d = ((BlockPos)routeNodes.get(i)).distSqr(here);
         if (d < best) {
            best = d;
            nearest = i;
         }
      }

      return nearest;
   }

   private static boolean replan(Config config, boolean mustReplace) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && mc.level != null && goal != null) {
         lastPlanMs = System.currentTimeMillis();
         applyBodyModel(player);
         Terrain terrain = planningTerrain(player);
         BlockPos start = startNear(terrain, player, 2, 2);
         if (start == null) {
            failure = "can't find footing at the start";
            return false;
         } else {
            BlockPos snapped = standableNear(terrain, goal, 4, 4);
            BlockPos target = snapped != null ? snapped : goal;
            long planStart = System.nanoTime();
            Result result = search(terrain, start, target, config, mustReplace);
            PathPlan built = PathPlan.simplify(terrain, result, target);
            double planMs = (System.nanoTime() - planStart) / 1000000.0;
            planCount++;
            planMsTotal += planMs;
            long version = blockVersion;
            long loads = chunkLoads;
            long drops = chunkDrops;
            PathDebug.event(
               String.format(
                  Locale.ROOT,
                  "planned in %.1fms (%d nodes, complete=%s) — %d plans, %.0fms total; terrain %d blocks, since the last plan %d changes (%d chunk loads, %d drops)",
                  planMs,
                  result.expanded(),
                  result.complete(),
                  planCount,
                  planMsTotal,
                  terrain.cached(),
                  version - plannedAtVersion,
                  loads - plannedAtLoads,
                  drops - plannedAtDrops
               )
            );
            plannedAtVersion = version;
            plannedAtLoads = loads;
            plannedAtDrops = drops;
            if (built.isEmpty()) {
               if (result.complete()) {
                  PathDebug.event("already at the goal");
                  arrived = true;
                  finish(null);
                  return true;
               } else {
                  failure = "no route";
                  return false;
               }
            } else {
               if (!mustReplace && plan != null && !built.raw().isEmpty()) {
                  if (plan.complete()) {
                     double remaining = remainingCost(player);
                     if (!result.complete() || result.cost() >= remaining - 3.0) {
                        return true;
                     }

                     PathDebug.event(
                        String.format(
                           Locale.ROOT,
                           "found a better route: ~%.1fs against ~%.1fs left on the one we're walking",
                           AStar.seconds(result.cost()),
                           AStar.seconds(remaining)
                        )
                     );
                  } else if (!result.complete() && !endsNearerTheGoal(built)) {
                     return true;
                  }
               }

               if (result.exhausted() && !result.complete() && !built.raw().isEmpty()) {
                  BlockPos end = (BlockPos)built.raw().get(built.raw().size() - 1);
                  double startGap = Math.sqrt(start.distSqr(target));
                  double endGap = Math.sqrt(end.distSqr(target));
                  if (endGap > startGap - 3.0) {
                     Logger.info("path goal sealed off, explored=" + result.expanded() + " target=" + target.toShortString());
                     failure = "the goal is walled off from here";
                     return false;
                  }
               }

               if (!built.raw().isEmpty() && goesNowhere(start, (BlockPos)built.raw().get(built.raw().size() - 1), result.complete())) {
                  failure = "no way onward from here";
                  return false;
               } else {
                  bestWaypointDist = Double.MAX_VALUE;
                  lastWaypoint = -1;
                  lastExhausted = result.exhausted();
                  lastReachable = result.expanded();
                  lastRouteCost = result.cost();
                  routeNodes = result.nodes();
                  routeCosts = result.costs();
                  plan = built;
                  walker = walkerFor(built, config);
                  PathTrail.snapshotRoute(built);
                  PathDebug.onPlan(built, start, target);
                  return true;
               }
            }
         }
      } else {
         failure = "no world";
         return false;
      }
   }

   private static boolean endsNearerTheGoal(PathPlan fresh) {
      if (!routeNodes.isEmpty() && goal != null) {
         double now = Math.sqrt(((BlockPos)routeNodes.get(routeNodes.size() - 1)).distSqr(goal));
         double next = Math.sqrt(((BlockPos)fresh.raw().get(fresh.raw().size() - 1)).distSqr(goal));
         return next < now - 2.0;
      } else {
         return true;
      }
   }

   static boolean goesNowhere(BlockPos start, BlockPos end, boolean complete) {
      return !complete && Math.sqrt(end.distSqr(start)) < 2.0;
   }

   public static double routeSeconds() {
      return AStar.seconds(lastRouteCost);
   }

   public static double remainingSeconds() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? 0.0 : AStar.seconds(remainingCost(player));
   }

   static void dropTerrain() {
      blockVersion++;
      Terrain.forgetSeen();
   }

   static void applyBodyModel(LocalPlayer player) {
      double strength = player.getAttributes().hasAttribute(Attributes.JUMP_STRENGTH) ? player.getAttributeValue(Attributes.JUMP_STRENGTH) : 0.42;
      boolean changed = LeapSim.setJumpPower(strength + player.getJumpBoostPower());
      double speed = player.getSpeed();
      changed |= LeapSim.setSpeed(player.isSprinting() ? speed / 1.3 : speed);
      if (changed) {
         PathDebug.event(AStar.describeJump());
      }
   }

   private static Walker walkerFor(PathPlan built, Config config) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null && Autopilot.fastStyle() && SpeedWalker.applies(player, built, terrainFor(player))) {
         PathDebug.event(String.format(Locale.ROOT, "speed walker (speed %.3f)", SpeedWalker.speedOf(player)));
         boolean onTheRun = startOnTheRun;
         startOnTheRun = false;
         return new SpeedWalker(built, terrainFor(player), config.sprint(), arriveWithin, onTheRun);
      } else {
         return new PathWalker(built, config.sprint(), config.jump());
      }
   }

   public static Terrain terrainFor(LocalPlayer player) {
      double height = player.getBbHeight();
      double step = stepHeight(player);
      long version = blockVersion;
      if (cachedTerrain == null
         || cachedTerrainLevel != player.level()
         || cachedTerrainVersion != version
         || cachedTerrainHeight != height
         || cachedTerrainStep != step
         || cachedTerrain.cached() > 524288) {
         cachedTerrain = Terrain.forLevel(player.level(), height, step);
         cachedTerrainLevel = player.level();
         cachedTerrainVersion = version;
         cachedTerrainHeight = height;
         cachedTerrainStep = step;
      }

      return cachedTerrain;
   }

   static Terrain planningTerrain(LocalPlayer player) {
      Map<Long, BlockPos> cells = doorCells(player);
      if (cells.isEmpty()) {
         return terrainFor(player);
      } else {
         double height = player.getBbHeight();
         double step = stepHeight(player);
         long version = blockVersion;
         if (cachedDoorTerrain == null
            || cachedDoorTerrainLevel != player.level()
            || cachedDoorTerrainVersion != version
            || cachedDoorTerrainHeight != height
            || cachedDoorTerrainStep != step
            || !cachedDoorTerrainCells.equals(cells.keySet())
            || cachedDoorTerrain.cached() > 524288) {
            cachedDoorTerrainCells = Set.copyOf(cells.keySet());
            cachedDoorTerrain = Terrain.throughDoors(player.level(), height, step, cachedDoorTerrainCells);
            cachedDoorTerrainLevel = player.level();
            cachedDoorTerrainVersion = version;
            cachedDoorTerrainHeight = height;
            cachedDoorTerrainStep = step;
         }

         return cachedDoorTerrain;
      }
   }

   static Map<Long, BlockPos> doorCells(LocalPlayer player) {
      refreshDoors(player);
      return cachedDoorCells;
   }

   private static void refreshDoors(LocalPlayer player) {
      long tick = player.level().getGameTime();
      boolean fold = autoDoors && !DoorRun.active();
      if (cachedPlanLevel != player.level() || cachedPlanFolded != fold || tick - cachedPlanTick >= 4L || tick < cachedPlanTick) {
         cachedPlanLevel = player.level();
         cachedPlanTick = tick;
         cachedPlanFolded = fold;
         cachedDoorCells = fold && player.level() instanceof ClientLevel level ? Doors.closedCells(level, player, player.blockPosition(), 96) : Map.of();
      }
   }

   static void setAutoDoors(boolean on) {
      autoDoors = on;
      cachedPlanLevel = null;
   }

   private static double stepHeight(LocalPlayer player) {
      return player.getAttributes().hasAttribute(Attributes.STEP_HEIGHT) ? player.getAttributeValue(Attributes.STEP_HEIGHT) : 0.6;
   }

   public static BlockPos approachTo(BlockPos target, BlockPos from) {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? target : approachTo(terrainFor(player), target, from);
   }

   static BlockPos approachTo(Terrain terrain, BlockPos target, BlockPos from) {
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;

      for (int dy = -2; dy <= 2; dy++) {
         for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
               int x = target.getX() + dx;
               int y = target.getY() + dy;
               int z = target.getZ() + dz;
               if (!Double.isNaN(terrain.footY(x, y, z))) {
                  double distance = new BlockPos(x, y, z).distSqr(from);
                  if (distance < bestDistance) {
                     bestDistance = distance;
                     best = new BlockPos(x, y, z);
                  }
               }
            }
         }
      }

      return best == null ? target : best;
   }

   static BlockPos startNear(Terrain terrain, LocalPlayer player, int horizontal, int vertical) {
      BlockPos around = player.blockPosition();
      if (!Double.isNaN(terrain.footY(around.getX(), around.getY(), around.getZ()))) {
         return around;
      } else {
         double px = player.getX();
         double pz = player.getZ();
         BlockPos best = null;
         double bestDistance = Double.MAX_VALUE;

         for (int dy = -vertical; dy <= vertical; dy++) {
            for (int dx = -horizontal; dx <= horizontal; dx++) {
               for (int dz = -horizontal; dz <= horizontal; dz++) {
                  int x = around.getX() + dx;
                  int y = around.getY() + dy;
                  int z = around.getZ() + dz;
                  double foot = terrain.footY(x, y, z);
                  if (!Double.isNaN(foot)) {
                     double cx = x + 0.5 - px;
                     double cz = z + 0.5 - pz;
                     double distance = cx * cx + cz * cz + dy * dy * 2.0;
                     if (!(distance >= bestDistance) && straightTo(terrain, px, pz, x + 0.5, z + 0.5, foot)) {
                        bestDistance = distance;
                        best = new BlockPos(x, y, z);
                     }
                  }
               }
            }
         }

         return best != null ? best : standableNear(terrain, around, horizontal, vertical);
      }
   }

   private static boolean straightTo(Terrain terrain, double px, double pz, double x, double z, double foot) {
      double length = Math.hypot(x - px, z - pz);
      int steps = Math.max(1, (int)Math.ceil(length / 0.25));

      for (int i = 1; i <= steps; i++) {
         double t = (double)i / steps;
         if (!terrain.bodyFits(px + (x - px) * t, foot, pz + (z - pz) * t, 0.3)) {
            return false;
         }
      }

      return true;
   }

   static BlockPos standableNear(Terrain terrain, BlockPos around, int horizontal, int vertical) {
      if (!Double.isNaN(terrain.footY(around.getX(), around.getY(), around.getZ()))) {
         return around;
      } else {
         BlockPos best = null;
         double bestDistance = Double.MAX_VALUE;

         for (int dy = -vertical; dy <= vertical; dy++) {
            for (int dx = -horizontal; dx <= horizontal; dx++) {
               for (int dz = -horizontal; dz <= horizontal; dz++) {
                  int x = around.getX() + dx;
                  int y = around.getY() + dy;
                  int z = around.getZ() + dz;
                  if (!Double.isNaN(terrain.footY(x, y, z))) {
                     double distance = dx * dx + dz * dz + dy * dy * 2.0;
                     if (distance < bestDistance) {
                        bestDistance = distance;
                        best = new BlockPos(x, y, z);
                     }
                  }
               }
            }
         }

         return best;
      }
   }
}
