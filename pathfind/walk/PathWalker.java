package com.notmeower.client.pathfind.walk;

import com.notmeower.client.pathfind.PathPlan;
import com.notmeower.client.pathfind.Pathfinder;
import com.notmeower.client.pathfind.PathPlan.Waypoint;
import com.notmeower.client.pathfind.render.PathDebug;
import com.notmeower.client.pathfind.search.AStar;
import com.notmeower.client.pathfind.search.Terrain;
import com.notmeower.client.pathfind.walk.PathWalker.Carrot;
import com.notmeower.client.pathfind.walk.PathWalker.Roll;
import com.notmeower.client.pathfind.walk.PathWalker.Status;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
public final class PathWalker extends Walker {
   private static final double ARRIVE = 0.55;
   private static final double ARRIVE_FINAL = 0.4;
   private static final double PASS_LATERAL = 2.0;
   private static final double SLOW_RADIUS = 1.8;
   private static final double WEDGE_SPEED = 0.07;
   private static final boolean TRAVEL_JUMPS = true;
   private static final double SPRINT_JUMP_MIN_RUN = 5.0;
   private static final float SPRINT_JUMP_MAX_YAW = 8.0F;
   private static final double SPRINT_JUMP_MAX_BEND = 12.0;
   private static final double SPRINT_JUMP_REACH = 4.0;
   private static final double SHARP_DEG = 50.0;
   static final double LEG_MAX_RISE = 1.2;
   private static final double LEDGE_DROP = 1.5;
   private static final double LEDGE_TURN_DEG = 20.0;
   private static final float PIVOT_DEG = 80.0F;
   private static final double LOOKAHEAD = 3.0;
   private static final double BEND_CLAMP_DEG = 15.0;
   private static final double GAZE_AHEAD = 6.0;
   private static final double GAZE_MIN_DISTANCE = 2.0;
   private static final double PROBE_HALF_WIDTH = 0.38;
   private static final float STEER_STEP_DEG = 15.0F;
   private static final float STEER_MAX_DEG = 60.0F;
   private static final int STEER_REFINE_STEPS = 3;
   private static final float STEER_SLEW_MIN_DEG = 6.0F;
   private static final int STEER_SLEW_TICKS = 3;
   private static final int STEER_RELEASE_TICKS = 2;
   private static final int PREDICT_TICKS = 8;
   private static final double GROUND_FRICTION = 0.91;
   public static final double WALK_SPEED = 0.216;
   public static final double SPRINT_SPEED = 0.28;
   private static final double PREDICT_DISTANCE = 2.24;
   private static final int PREDICT_TICKS_MAX = 16;
   static final int PLAN_TICKS = 20;
   public static final double PLAN_DISTANCE = 5.6000000000000005;
   public static final int PLAN_TICKS_MAX = 32;
   private static final double LIP_REACHED = 0.4;
   private static final double LANDING_MARGIN = 0.1;
   private static final double AIR_DEADZONE = 0.12;
   private static final double AIR_OVERSHOOT = 0.45;
   private static final double TIGHT_CORNER_DEG = 25.0;
   private static final double CORNER_HORIZON = 3.0;
   private static final int STUCK_TICKS = 20;
   private static final double STUCK_SKIP_RADIUS = 2.0;
   private static final double STUCK_SKIP_RISE = 0.3;
   private static final double STUCK_DISTANCE = 0.6;
   private static final double LEAP_ALIGN_DISTANCE = 2.0;
   private final PathPlan plan;
   private final boolean allowSprint;
   private final boolean allowJump;
   public static int wedgeTicksTotal;
   public static int shortcutsTotal;
   public static int sprintTicksTotal;
   public static int groundTicksTotal;
   public static int noSprintClimbTicks;
   public static int noSprintCornerTicks;
   public static int noSprintYawTicks;
   public static int noSprintPredictTicks;
   public static int climbSprintTicks;
   public static int collisionTicksTotal;
   private static final int SKIP_CHECK_TICKS = 4;
   private static final int MAX_SKIP_AHEAD = 6;
   private int index = 1;
   private int aimSegment = 1;
   private int skipCheckTicks;
   private int wedgeTicks;
   private int unclimbableTicks;
   private Vec3 windowStart;
   private int windowTicks;
   private double bestDistance = Double.MAX_VALUE;
   private int unstickJumpCooldown;
   private static boolean retreating;
   private static final Map<Long, Integer> RETREATS = new HashMap();
   private double velAlong;
   private double distToLip;
   private double leapReach;
   private double leapNeed;
   private double runupNeed;
   private boolean canClearNow;
   private int retreatCount;
   private boolean jumpHeldStanding;
   private boolean unstickJump;
   private int foulTicks;
   private String lastJumpGate = "n/a";
   private String lastLeap;
   private static final int TAKEOFF_HISTORY = 6;
   private final ArrayDeque<String> takeoffs = new ArrayDeque();
   private String pendingTakeoff;
   private Vec3 pendingLanding;
   private float steerBias;
   private int steerBiasTicks;
   private static float steerApplied;
   private static float steerCommitted;
   private static int steerRelaxTicks;
   public static float lastSteerOffsetDeg;
   private Input input = Input.EMPTY;
   private boolean deliberatelyIdle;
   private static final double LIP_SLACK = 0.2;

   private static double unclimbableRise() {
      return AStar.jumpRise() + 0.1;
   }

   public static void resetRunupMemory() {
      RETREATS.clear();
      retreating = false;
      steerApplied = 0.0F;
      steerCommitted = 0.0F;
      steerRelaxTicks = 0;
   }

   @Override
   public boolean manoeuvring() {
      return retreating;
   }

   private void armTakeoff(Vec3 from, Vec3 landing, String why, double need, double reach, double distToLip, double velAlong, float yawError) {
      this.pendingLanding = landing;
      this.pendingTakeoff = String.format(
         Locale.ROOT,
         "%s from (%.2f %.2f %.2f) need=%.2f reach=%.2f lip=%.2f travel=%.3f yawErr=%.0f",
         why,
         from.x,
         from.y,
         from.z,
         need,
         reach,
         distToLip,
         LeapSim.travelSpeed(Math.max(0.0, velAlong)),
         yawError
      );
   }

   private void settleTakeoff(LocalPlayer player) {
      if (this.pendingTakeoff != null && player.onGround() && this.unstickJumpCooldown <= 0) {
         Vec3 self = player.position();
         double miss = Math.hypot(this.pendingLanding.x - self.x, this.pendingLanding.z - self.z);
         double drop = this.pendingLanding.y - self.y;
         this.takeoffs.addLast(String.format(Locale.ROOT, "%s -> landed %.2f off, %+.2f y", this.pendingTakeoff, miss, -drop));

         while (this.takeoffs.size() > 6) {
            this.takeoffs.pollFirst();
         }

         this.pendingTakeoff = null;
         this.pendingLanding = null;
      }
   }

   public PathWalker(PathPlan plan, boolean allowSprint, boolean allowJump) {
      this.plan = plan;
      this.allowSprint = allowSprint;
      this.allowJump = allowJump;
   }

   @Override
   public Input input() {
      return this.input;
   }

   @Override
   public boolean deliberatelyIdle() {
      return this.deliberatelyIdle;
   }

   @Override
   public int waypointIndex() {
      return this.index;
   }

   @Override
   public BlockPos targetCell() {
      List<Waypoint> wps = this.plan.waypoints();
      return this.index < wps.size() ? BlockPos.containing(((Waypoint)wps.get(this.index)).pos()) : null;
   }

   @Override
   public double distanceToWaypoint(LocalPlayer player) {
      List<Waypoint> waypoints = this.plan.waypoints();
      if (this.index >= waypoints.size()) {
         return Double.NaN;
      } else {
         Vec3 target = ((Waypoint)waypoints.get(this.index)).pos();
         return Math.hypot(player.getX() - target.x, player.getZ() - target.z);
      }
   }

   @Override
   public Status tick(LocalPlayer player) {
      if (this.input != null && this.input.sprint()) {
         sprintTicksTotal++;
      }

      if (player.onGround()) {
         groundTicksTotal++;
      }

      List<Waypoint> waypoints = this.plan.waypoints();
      if (this.index >= waypoints.size()) {
         this.input = Input.EMPTY;
         return Status.ARRIVED;
      } else {
         Vec3 self = player.position();
         if (player.horizontalCollision && !player.onClimbable()) {
            collisionTicksTotal++;
         }

         this.shortcut(player, waypoints, self);
         Waypoint target = (Waypoint)waypoints.get(this.index);
         boolean last = this.index == waypoints.size() - 1;
         double dx = target.pos().x - self.x;
         double dz = target.pos().z - self.z;
         double flat = Math.sqrt(dx * dx + dz * dz);
         boolean jumpDone = target.jumpToReach() && player.onGround() && self.y > target.pos().y - 0.5;
         boolean passedPlane = false;
         if (!last && (!target.jumpToReach() || jumpDone) && this.index > 0) {
            Vec3 from = ((Waypoint)waypoints.get(this.index - 1)).pos();
            double lx = target.pos().x - from.x;
            double lz = target.pos().z - from.z;
            double legLen = Math.hypot(lx, lz);
            if (legLen > 1.0E-6) {
               double along = ((self.x - target.pos().x) * lx + (self.z - target.pos().z) * lz) / legLen;
               double lateral = Math.abs((self.x - target.pos().x) * lz - (self.z - target.pos().z) * lx) / legLen;
               passedPlane = along >= 0.0 && lateral < 2.0;
            }
         }

         if (!passedPlane && (!(flat < (last ? 0.4 : 0.55)) || !(Math.abs(self.y - target.pos().y) < 1.5))) {
            if (!retreating) {
               if (flat < this.bestDistance) {
                  this.bestDistance = flat;
               } else if (flat > this.bestDistance + 3.0) {
                  this.input = Input.EMPTY;
                  return Status.STUCK;
               }
            }

            this.deliberatelyIdle = false;
            Status climbed = this.climbLadder(player, waypoints, target, self, flat);
            if (climbed != null) {
               return climbed;
            } else {
               double cornerTurn = 0.0;
               boolean ledgeAfter = false;
               if (!last) {
                  Vec3 prev = ((Waypoint)waypoints.get(this.index - 1)).pos();
                  Vec3 next = ((Waypoint)waypoints.get(this.index + 1)).pos();
                  Vec3 ahead = pointAlong(waypoints, this.index, 3.0);
                  cornerTurn = turnDegrees(prev, target.pos(), ahead);
                  ledgeAfter = next.y - target.pos().y <= -1.5 && turnDegrees(prev, target.pos(), next) > 20.0;
               }

               boolean gapAhead = target.gapJump();
               boolean gapNext = this.index + 1 < waypoints.size() && ((Waypoint)waypoints.get(this.index + 1)).gapJump();
               this.leapGate(player, waypoints, target, self, gapAhead);
               Vec3 pathAim = this.lookaheadPoint(Pathfinder.terrainFor(player), waypoints, this.index, self, 3.0);
               Vec3 aimPoint = pathAim;
               int aimIdx = this.aimSegment;
               if (!target.jumpToReach()) {
                  aimPoint = this.steerClear(player, self, pathAim);
               }

               Vec3 gaze = !target.jumpToReach() && !retreating ? gazePoint(waypoints, this.index, self, 6.0) : target.pos();
               if (retreating) {
                  aimPoint = target.pos();
               }

               if (gapAhead) {
                  aimPoint = target.pos();
               } else if (gapNext && flat < 2.0) {
                  aimPoint = ((Waypoint)waypoints.get(this.index + 1)).pos();
               }

               this.aimAt(player, aimPoint, gaze);
               if (retreating) {
                  this.input = new Input(false, true, false, false, false, false, false);
                  PathDebug.onTick(
                     player,
                     waypoints,
                     this.index,
                     aimIdx,
                     flat,
                     target.pos().y - self.y,
                     Math.abs(PathAim.yawError()),
                     0.0,
                     false,
                     false,
                     false,
                     false,
                     false,
                     false,
                     false
                  );
                  return Status.RUNNING;
               } else {
                  float yawError = Math.abs(PathAim.yawError());
                  boolean onGround = player.onGround();
                  boolean tightCorner = !last && cornerTurn > 25.0 && flat < 1.8 && wallNear(player, target.pos());
                  boolean slowZone = !gapAhead && !gapNext && flat < 1.8 && (last || cornerTurn > 50.0 || ledgeAfter || tightCorner);
                  boolean forward = yawError < 120.0F && (!slowZone || !(yawError > 80.0F));
                  boolean climbing = target.jumpToReach() && target.pos().y > self.y + 0.05;
                  boolean sprintableClimb = climbing
                     && onGround
                     && (
                        this.wideTreadAhead(player, headingTo(self, pathAim))
                           || this.sprintKeepsFooting(player, Pathfinder.terrainFor(player), headingTo(self, pathAim))
                     );
                  boolean sprint = this.allowSprint && forward && yawError < 45.0F && (gapAhead || gapNext || !slowZone && (!climbing || sprintableClimb));
                  if (sprintableClimb && sprint) {
                     climbSprintTicks++;
                  }

                  boolean predictBrake = false;
                  if (!gapAhead && onGround) {
                     double clear = this.fastestClearSpeed(player, Pathfinder.terrainFor(player), waypoints);
                     if (sprint && clear < 0.28) {
                        sprint = false;
                        predictBrake = true;
                        PathDebug.setExtra(String.format(Locale.ROOT, "PLAN sprint arc fouls inside %.1f blocks (%d ticks) — walking", 5.6000000000000005, 20));
                     }

                     this.foulTicks = clear <= 0.0 ? this.foulTicks + 1 : 0;
                     if (this.foulTicks > 0) {
                        PathDebug.setExtra(
                           String.format(Locale.ROOT, "PLAN even a walk fouls inside %.1f blocks — pivoting (%d ticks)", 5.6000000000000005, this.foulTicks)
                        );
                     }
                  } else {
                     this.foulTicks = 0;
                  }

                  if (this.foulTicks > 0 && yawError > 80.0F) {
                     forward = false;
                  }

                  if (!sprint) {
                     if (predictBrake) {
                        noSprintPredictTicks++;
                     } else if (climbing) {
                        noSprintClimbTicks++;
                     } else if (slowZone) {
                        noSprintCornerTicks++;
                     } else {
                        noSprintYawTicks++;
                     }
                  }

                  boolean jump = this.decideJump(
                     player, waypoints, target, self, flat, yawError, onGround, gapAhead, gapNext, climbing, sprint, slowZone, ledgeAfter
                  );
                  if (this.jumpHeldStanding) {
                     forward = false;
                  }

                  this.settleTakeoff(player);
                  boolean inWeb = inCobweb(player);
                  if (inWeb && this.allowJump) {
                     jump = true;
                  }

                  Status tracked = this.trackStuck(player, waypoints, target, self, flat, forward, inWeb, onGround, climbing);
                  if (tracked != null) {
                     return tracked;
                  } else {
                     jump |= this.unstickJump;
                     Status airborne = this.airSteer(
                        player, waypoints, target, self, aimIdx, flat, yawError, cornerTurn, ledgeAfter, slowZone, climbing, inWeb, sprint, gapAhead, onGround
                     );
                     if (airborne != null) {
                        return airborne;
                     } else {
                        boolean strafeLeft = false;
                        boolean strafeRight = false;
                        double speed = Math.hypot(player.getDeltaMovement().x, player.getDeltaMovement().z);
                        boolean wedged = forward && !inWeb && player.horizontalCollision && speed < 0.07;
                        if (wedged) {
                           this.wedgeTicks++;
                           if (this.wedgeTicks > 3) {
                              boolean left = this.wedgeTicks / 4 % 2 == 0;
                              strafeLeft = left;
                              strafeRight = !left;
                              wedgeTicksTotal++;
                           }
                        } else {
                           this.wedgeTicks = 0;
                        }

                        if (wedged && this.wedgeTicks > 3 && !onGround) {
                           forward = false;
                        }

                        PathDebug.onTick(
                           player,
                           waypoints,
                           this.index,
                           aimIdx,
                           flat,
                           target.pos().y - self.y,
                           yawError,
                           cornerTurn,
                           ledgeAfter,
                           slowZone,
                           climbing,
                           inWeb,
                           forward,
                           sprint,
                           jump
                        );
                        if (player.isInWater() && target.pos().y > self.y - 0.5) {
                           jump = true;
                           sprint = false;
                        }

                        this.input = new Input(forward, false, strafeLeft, strafeRight, jump, false, sprint);
                        return Status.RUNNING;
                     }
                  }
               }
            }
         } else {
            this.index++;
            this.bestDistance = Double.MAX_VALUE;
            if (this.index >= waypoints.size()) {
               this.input = Input.EMPTY;
               return Status.ARRIVED;
            } else {
               return Status.RUNNING;
            }
         }
      }
   }

   private void leapGate(LocalPlayer player, List<Waypoint> waypoints, Waypoint target, Vec3 self, boolean gapAhead) {
      this.velAlong = 0.0;
      this.distToLip = Double.MAX_VALUE;
      this.leapReach = 0.0;
      this.leapNeed = 0.0;
      this.runupNeed = 0.0;
      this.canClearNow = false;
      long lipKey = BlockPos.asLong((int)Math.floor(target.pos().x), (int)Math.floor(target.pos().y), (int)Math.floor(target.pos().z));
      this.retreatCount = (Integer)RETREATS.getOrDefault(lipKey, 0);
      if (gapAhead && this.index > 0) {
         Vec3 from = ((Waypoint)waypoints.get(this.index - 1)).pos();
         double ldx = target.pos().x - from.x;
         double ldz = target.pos().z - from.z;
         double span = Math.hypot(ldx, ldz);
         if (span > 1.0E-6) {
            ldx /= span;
            ldz /= span;
         }

         Terrain t = Pathfinder.terrainFor(player);
         this.velAlong = player.getDeltaMovement().x * ldx + player.getDeltaMovement().z * ldz;
         this.distToLip = distanceToLip(t, self, ldx, ldz, span + 2.0);
         double toLanding = (target.pos().x - self.x) * ldx + (target.pos().z - self.z) * ldz;
         this.leapNeed = toLanding - 0.5 - 0.1;
         double dyLanding = target.pos().y - self.y;
         this.leapReach = LeapSim.leapDistance(Math.max(0.0, this.velAlong), player.isSprinting(), dyLanding);
         this.canClearNow = this.leapReach >= this.leapNeed;
         double needSpeed = LeapSim.requiredTakeoffSpeed(this.leapNeed, dyLanding);
         this.runupNeed = needSpeed == Double.MAX_VALUE ? Double.MAX_VALUE : LeapSim.runupNeeded(Math.max(0.0, this.velAlong), LeapSim.travelSpeed(needSpeed));
         if (retreating) {
            retreating = player.onGround() && this.runupNeed > this.distToLip && roomBehind(t, self, ldx, ldz, 0.5);
            if (!retreating) {
               this.bestDistance = Double.MAX_VALUE;
               this.windowStart = self;
               this.windowTicks = 0;
            }
         } else if (player.onGround()
            && this.retreatCount < 2
            && !this.canClearNow
            && this.distToLip <= 0.4 + Math.max(0.0, this.velAlong)
            && this.runupNeed < Double.MAX_VALUE
            && this.runupNeed > this.distToLip
            && roomBehind(t, self, ldx, ldz, this.runupNeed - this.distToLip + 0.5)) {
            retreating = true;
            RETREATS.merge(lipKey, 1, Integer::sum);
         }
      } else {
         retreating = false;
      }

      if (gapAhead) {
         this.lastLeap = String.format(
            Locale.ROOT,
            "LEAP need=%.2f reach=%.2f clears=%s vStored=%+.3f travel=%.3f distToLip=%.2f runupNeed=%.2f retreat=%s(%d)",
            this.leapNeed,
            this.leapReach,
            this.canClearNow,
            this.velAlong,
            LeapSim.travelSpeed(this.velAlong),
            this.distToLip,
            this.runupNeed,
            retreating,
            this.retreatCount
         );
         PathDebug.setExtra(this.lastLeap);
      } else {
         this.lastLeap = null;
      }
   }

   private Status climbLadder(LocalPlayer player, List<Waypoint> waypoints, Waypoint target, Vec3 self, double flat) {
      Terrain climbTerrain = Pathfinder.terrainFor(player);
      int fx = (int)Math.floor(self.x);
      int fy = (int)Math.floor(self.y + 0.001);
      int fz = (int)Math.floor(self.z);
      if (climbTerrain.climbable(fx, fy, fz) && flat < 1.6 && Math.abs(target.pos().y - self.y) > 0.4) {
         Vec3 wall = ladderWall(climbTerrain, fx, fy, fz, self);
         if (wall != null) {
            this.aimAt(player, wall);
         }

         boolean up = target.pos().y > self.y;
         this.deliberatelyIdle = !up;
         this.input = new Input(up, false, false, false, false, false, false);
         PathDebug.onTick(
            player,
            waypoints,
            this.index,
            this.index,
            flat,
            target.pos().y - self.y,
            Math.abs(PathAim.yawError()),
            0.0,
            false,
            true,
            up,
            false,
            up,
            false,
            false
         );
         return Status.RUNNING;
      } else {
         return null;
      }
   }

   private boolean decideJump(
      LocalPlayer player,
      List<Waypoint> waypoints,
      Waypoint target,
      Vec3 self,
      double flat,
      float yawError,
      boolean onGround,
      boolean gapJump,
      boolean gapNext,
      boolean climbing,
      boolean sprint,
      boolean slowZone,
      boolean ledgeAfter
   ) {
      this.jumpHeldStanding = false;
      boolean jump = false;
      this.lastJumpGate = !this.allowJump
         ? "jumping disabled"
         : (
            !onGround
               ? "airborne"
               : (this.unstickJumpCooldown > 0 ? "cooldown " + this.unstickJumpCooldown : (retreating ? "backing off for a run-up" : "considered"))
         );
      if (this.allowJump && onGround && this.unstickJumpCooldown == 0 && !retreating) {
         if (gapJump) {
            double travel = LeapSim.travelSpeed(Math.max(0.0, this.velAlong));
            boolean lastChance = this.distToLip <= travel + 0.05;
            boolean stillClearsNextTick = LeapSim.leapDistance(
                  Math.min(this.velAlong + LeapSim.SPRINT_ACCEL * 0.546, LeapSim.SPRINT_TRAVEL * 0.546), true, target.pos().y - self.y
               )
               >= this.leapNeed - travel;
            if (!(yawError < 20.0F) || !this.canClearNow || !lastChance && stillClearsNextTick) {
               if (lastChance) {
                  if (yawError < 30.0F) {
                     jump = true;
                     this.unstickJumpCooldown = 6;
                     this.armTakeoff(
                        self, target.pos(), this.canClearNow ? "last-chance" : "short", this.leapNeed, this.leapReach, this.distToLip, this.velAlong, yawError
                     );
                  } else {
                     this.jumpHeldStanding = true;
                     this.lastJumpGate = String.format(Locale.ROOT, "GAP held at the lip: yawErr=%.0f too crooked to leap — standing", yawError);
                  }
               } else {
                  this.lastJumpGate = String.format(
                     Locale.ROOT,
                     "GAP held: yawErr=%.0f(<20) clears=%s(reach %.2f vs need %.2f) lastChance=%s distToLip=%.2f runupNeed=%.2f",
                     yawError,
                     this.canClearNow,
                     this.leapReach,
                     this.leapNeed,
                     lastChance,
                     this.distToLip,
                     this.runupNeed
                  );
               }
            } else {
               jump = true;
               this.unstickJumpCooldown = 6;
               this.armTakeoff(self, target.pos(), "clean", this.leapNeed, this.leapReach, this.distToLip, this.velAlong, yawError);
            }
         } else if (climbing) {
            double stride = 0.7 + speedNow(player) * 3.0;
            boolean rising = this.risingGroundAhead(player, stride);
            if (!(yawError < 45.0F) || !player.horizontalCollision && !rising) {
               this.lastJumpGate = String.format(
                  Locale.ROOT,
                  "CLIMB held: yawErr=%.0f(<45) hCol=%s risingAhead(%.2f)=%s flat=%.2f",
                  yawError,
                  player.horizontalCollision,
                  stride,
                  rising,
                  flat
               );
            } else {
               jump = true;
            }
         } else if (target.jumpToReach() && flat < 1.3 && yawError < 25.0F) {
            jump = true;
         } else if (target.jumpToReach()) {
            this.lastJumpGate = String.format(Locale.ROOT, "HOP held: flat=%.2f(<1.3) yawErr=%.0f(<25)", flat, yawError);
         } else if (sprint
            && !slowZone
            && !ledgeAfter
            && !climbing
            && !gapNext
            && SpeedWalker.speedOf(player) < 0.3
            && yawError < 8.0F
            && this.straightRunAhead(self) > 5.0
            && this.headroomClear(player)) {
            jump = true;
         }
      }

      if (this.unstickJumpCooldown > 0) {
         this.unstickJumpCooldown--;
      }

      return jump;
   }

   private Status trackStuck(
      LocalPlayer player, List<Waypoint> waypoints, Waypoint target, Vec3 self, double flat, boolean forward, boolean inWeb, boolean onGround, boolean climbing
   ) {
      this.unstickJump = false;
      if (forward && !inWeb && !retreating) {
         double riseToTarget = target.pos().y - self.y;
         if (onGround && player.horizontalCollision && !inWeb && riseToTarget > unclimbableRise() && flat < 2.0) {
            if (++this.unclimbableTicks > 3) {
               PathDebug.event(
                  String.format(
                     "wp%d is %.2f above us with a wall in front — cannot be climbed | %s", this.index, riseToTarget, this.stuckDetail(player, self, target)
                  )
               );
               this.input = Input.EMPTY;
               return Status.STUCK;
            }
         } else {
            this.unclimbableTicks = 0;
         }

         Status status = this.trackProgress(self, player);
         if (status == Status.STUCK) {
            double rise = target.pos().y - self.y;
            if (flat < 2.0 && rise < 0.3 && this.index + 1 < waypoints.size()) {
               PathDebug.event(
                  String.format("wedged short of wp%d (flat=%.2f) — taking it and walking on | %s", this.index, flat, this.stuckDetail(player, self, target))
               );
               this.index++;
               this.bestDistance = Double.MAX_VALUE;
               this.windowStart = self;
               this.windowTicks = 0;
               return Status.RUNNING;
            }

            PathDebug.event(
               String.format("STUCK no-progress at wp%d flat=%.2f (barely moved %d ticks) | %s", this.index, flat, 20, this.stuckDetail(player, self, target))
            );
            this.input = Input.EMPTY;
            return Status.STUCK;
         }

         if (onGround && !climbing && player.horizontalCollision && this.windowTicks > 6 && this.unstickJumpCooldown == 0) {
            this.unstickJump = true;
            this.unstickJumpCooldown = 8;
         }
      } else {
         this.windowStart = self;
         this.windowTicks = 0;
      }

      return null;
   }

   private Status airSteer(
      LocalPlayer player,
      List<Waypoint> waypoints,
      Waypoint target,
      Vec3 self,
      int aimIdx,
      double flat,
      float yawError,
      double cornerTurn,
      boolean ledgeAfter,
      boolean slowZone,
      boolean climbing,
      boolean inWeb,
      boolean sprint,
      boolean gapAhead,
      boolean onGround
   ) {
      if (!onGround && !inWeb && (target.jumpToReach() || gapAhead)) {
         double tx = target.pos().x - self.x;
         double tz = target.pos().z - self.z;
         double yawRad = Math.toRadians(player.getYRot() + 90.0);
         double fwdX = Math.cos(yawRad);
         double fwdZ = Math.sin(yawRad);
         double along = tx * fwdX + tz * fwdZ;
         double across = tx * -fwdZ + tz * fwdX;
         boolean airFwd = along > 0.12;
         boolean airBack = along < -0.45;
         boolean airLeft = across < -0.12;
         boolean airRight = across > 0.12;
         this.input = new Input(airFwd, airBack, airLeft, airRight, false, false, this.allowSprint && airFwd);
         PathDebug.onTick(
            player,
            waypoints,
            this.index,
            aimIdx,
            flat,
            target.pos().y - self.y,
            yawError,
            cornerTurn,
            ledgeAfter,
            slowZone,
            climbing,
            inWeb,
            airFwd,
            sprint,
            false
         );
         return Status.RUNNING;
      } else {
         return null;
      }
   }

   private void shortcut(LocalPlayer player, List<Waypoint> waypoints, Vec3 self) {
      if (++this.skipCheckTicks >= 4 && player.onGround()) {
         this.skipCheckTicks = 0;
         int limit = Math.min(this.index + 6, waypoints.size() - 1);
         if (limit > this.index) {
            Terrain terrain = Pathfinder.terrainFor(player);

            for (int j = limit; j > this.index; j--) {
               boolean crossesAJump = false;

               for (int k = this.index; k <= j; k++) {
                  if (((Waypoint)waypoints.get(k)).jumpToReach()
                     || k + 1 < waypoints.size() && ((Waypoint)waypoints.get(k + 1)).gapJump()
                     || k + 2 < waypoints.size() && ((Waypoint)waypoints.get(k + 2)).gapJump()) {
                     crossesAJump = true;
                     break;
                  }
               }

               if (!crossesAJump && PathPlan.walkable(terrain, self, ((Waypoint)waypoints.get(j)).pos())) {
                  shortcutsTotal = shortcutsTotal + (j - this.index);
                  this.index = j;
                  this.bestDistance = Double.MAX_VALUE;
                  this.windowStart = self;
                  this.windowTicks = 0;
                  return;
               }
            }
         }
      }
   }

   private Vec3 steerClear(LocalPlayer player, Vec3 self, Vec3 aim) {
      double dx = aim.x - self.x;
      double dz = aim.z - self.z;
      double len = Math.hypot(dx, dz);
      if (len < 1.0E-6) {
         return aim;
      } else {
         Terrain terrain = Pathfinder.terrainFor(player);
         float desired = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
         float wanted = this.committedSteerOffset(this.wantedSteerOffset(player, terrain, desired));
         float gap = wanted - steerApplied;
         float slew = Math.max(6.0F, Math.abs(gap) / 3.0F);
         steerApplied = steerApplied + Math.max(-slew, Math.min(slew, gap));
         if (Math.abs(steerApplied) < 0.05F) {
            steerApplied = 0.0F;
         }

         lastSteerOffsetDeg = steerApplied;
         if (steerApplied == 0.0F) {
            return aim;
         } else {
            double rad = Math.toRadians(desired + steerApplied + 90.0);
            return new Vec3(self.x + Math.cos(rad) * len, aim.y, self.z + Math.sin(rad) * len);
         }
      }
   }

   private float committedSteerOffset(float raw) {
      if (!(Math.abs(raw) >= Math.abs(steerCommitted)) && (raw == 0.0F || Math.signum(raw) == Math.signum(steerCommitted))) {
         if (++steerRelaxTicks >= 2) {
            steerCommitted = raw;
            steerRelaxTicks = 0;
         }
      } else {
         steerCommitted = raw;
         steerRelaxTicks = 0;
      }

      return steerCommitted;
   }

   private float wantedSteerOffset(LocalPlayer player, Terrain terrain, float desired) {
      if (this.trajectoryClear(player, terrain, desired)) {
         if (this.steerBiasTicks > 0 && --this.steerBiasTicks == 0) {
            this.steerBias = 0.0F;
         }

         return 0.0F;
      } else {
         float preferred = Math.signum(this.steerBias);

         for (float offset = 15.0F; offset <= 60.0F; offset += 15.0F) {
            for (int k = 0; k < 2; k++) {
               float sign = k == 0 ? (preferred != 0.0F ? preferred : -1.0F) : (preferred != 0.0F ? -preferred : 1.0F);
               if (this.trajectoryClear(player, terrain, desired + sign * offset)) {
                  float low = offset - 15.0F;
                  float high = offset;

                  for (int b = 0; b < 3; b++) {
                     float mid = (low + high) * 0.5F;
                     if (this.trajectoryClear(player, terrain, desired + sign * mid)) {
                        high = mid;
                     } else {
                        low = mid;
                     }
                  }

                  this.steerBias = sign;
                  this.steerBiasTicks = 6;
                  return sign * high;
               }
            }
         }

         return 0.0F;
      }
   }

   private boolean trajectoryClear(LocalPlayer player, Terrain terrain, float aimYaw) {
      return this.trajectoryClear(player, terrain, aimYaw, player.isSprinting() ? 0.28 : 0.216, 8, Double.MAX_VALUE, false);
   }

   private boolean sprintKeepsFooting(LocalPlayer player, Terrain terrain, float aimYaw) {
      return this.trajectoryClear(player, terrain, aimYaw, 0.28, 16, 2.24, true);
   }

   private boolean trajectoryClear(LocalPlayer player, Terrain terrain, float aimYaw, double speed, int maxTicks, double maxBlocks, boolean followGround) {
      Vec3 vel = player.getDeltaMovement();
      return rollClear(terrain, player.getX(), player.getY(), player.getZ(), vel.x, vel.z, player.getYRot(), aimYaw, speed, maxTicks, maxBlocks, followGround);
   }

   public static boolean rollClear(
      Terrain terrain,
      double px,
      double py,
      double pz,
      double vx,
      double vz,
      float yaw,
      float aimYaw,
      double speed,
      int maxTicks,
      double maxBlocks,
      boolean followGround
   ) {
      double accel = speed * 0.08999999999999997;
      double travelled = 0.0;
      float ramp = PathAim.rampNow();

      for (int i = 0; i < maxTicks && travelled < maxBlocks; i++) {
         float error = PathMath.wrapDegrees(aimYaw - yaw);
         yaw += PathAim.turnStepPerTick(error, ramp);
         ramp = PathAim.advanceRamp(ramp, error);
         double rad = Math.toRadians(yaw + 90.0);
         vx = vx * 0.91 + Math.cos(rad) * accel;
         vz = vz * 0.91 + Math.sin(rad) * accel;
         px += vx;
         pz += vz;
         travelled += Math.hypot(vx, vz);
         if (followGround) {
            double support = supportUnder(terrain, px, py, pz);
            if (Double.isNaN(support)) {
               return false;
            }

            py = support;
         }

         if (!terrain.bodyFits(px, py, pz, 0.38)) {
            return false;
         }
      }

      return true;
   }

   public static Roll rollRoute(
      Terrain terrain,
      List<Waypoint> wps,
      int index,
      double px,
      double py,
      double pz,
      double vx,
      double vz,
      float yaw,
      double speed,
      int maxTicks,
      double maxBlocks
   ) {
      int last = wps.size() - 1;
      if (last < 1) {
         return Roll.CLEAR;
      } else {
         double accel = speed * 0.08999999999999997;
         double travelled = 0.0;
         int seg = Math.max(0, Math.min(index - 1, last - 1));
         float ramp = PathAim.rampNow();

         for (int i = 0; i < maxTicks && travelled < maxBlocks; i++) {
            Vec3 pos = new Vec3(px, py, pz);

            while (true) {
               if (seg + 1 < last) {
                  Vec3 a = ((Waypoint)wps.get(seg)).pos();
                  Vec3 b = ((Waypoint)wps.get(seg + 1)).pos();
                  if (flatDist(a, b) < 1.0E-6 || projectParam(a, b, pos) >= 1.0) {
                     seg++;
                     continue;
                  }
               }

               float aimYaw = headingTo(pos, carrot(terrain, wps, seg + 1, pos, 3.0).point());
               float error = PathMath.wrapDegrees(aimYaw - yaw);
               yaw += PathAim.turnStepPerTick(error, ramp);
               ramp = PathAim.advanceRamp(ramp, error);
               double rad = Math.toRadians(yaw + 90.0);
               vx = vx * 0.91 + Math.cos(rad) * accel;
               vz = vz * 0.91 + Math.sin(rad) * accel;
               px += vx;
               pz += vz;
               travelled += Math.hypot(vx, vz);
               double support = supportUnder(terrain, px, py, pz);
               if (Double.isNaN(support)) {
                  return Roll.LEDGE;
               }

               py = support;
               if (!terrain.bodyFits(px, support, pz, 0.38)) {
                  return Roll.FOUL;
               }
               break;
            }
         }

         return Roll.CLEAR;
      }
   }

   private static double supportUnder(Terrain terrain, double px, double py, double pz) {
      double support = Double.NaN;

      for (int s = 0; s < 5; s++) {
         double sx = px + (s == 0 ? 0.0 : (s <= 2 ? -0.38 : 0.38));
         double sz = pz + (s == 0 ? 0.0 : (s % 2 == 1 ? -0.38 : 0.38));
         double found = terrain.surfaceUnder(sx, py + 1.2, sz);
         if (!Double.isNaN(found) && (Double.isNaN(support) || found > support)) {
            support = found;
         }
      }

      return support;
   }

   private double fastestClearSpeed(LocalPlayer player, Terrain terrain, List<Waypoint> waypoints) {
      if (this.routeRoll(player, terrain, waypoints, 0.28) != Roll.FOUL) {
         return 0.28;
      } else {
         return this.routeRoll(player, terrain, waypoints, 0.216) != Roll.FOUL ? 0.216 : 0.0;
      }
   }

   private Roll routeRoll(LocalPlayer player, Terrain terrain, List<Waypoint> waypoints, double speed) {
      Vec3 vel = player.getDeltaMovement();
      return rollRoute(
         terrain, waypoints, this.index, player.getX(), player.getY(), player.getZ(), vel.x, vel.z, player.getYRot(), speed, 32, 5.6000000000000005
      );
   }

   private double straightRunAhead(Vec3 self) {
      List<Waypoint> wps = this.plan.waypoints();
      if (this.index >= wps.size()) {
         return 0.0;
      } else {
         Vec3 first = ((Waypoint)wps.get(this.index)).pos();
         double run = Math.hypot(first.x - self.x, first.z - self.z);
         double baseYaw = Math.atan2(first.z - self.z, first.x - self.x);

         for (int k = this.index + 1; k < wps.size() && !((Waypoint)wps.get(k)).jumpToReach(); k++) {
            Vec3 a = ((Waypoint)wps.get(k - 1)).pos();
            Vec3 b = ((Waypoint)wps.get(k)).pos();
            double bend = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(b.z - a.z, b.x - a.x) - baseYaw)));
            if (bend > 12.0) {
               break;
            }

            run += Math.hypot(b.x - a.x, b.z - a.z);
         }

         return run;
      }
   }

   @Override
   public String diagnose(LocalPlayer player) {
      StringBuilder sb = new StringBuilder();
      List<Waypoint> wps = this.plan.waypoints();
      Vec3 self = player.position();
      Terrain terrain = Pathfinder.terrainFor(player);
      sb.append(
         String.format(
            Locale.ROOT,
            "body   pos=(%.2f %.2f %.2f) vel=%.3f onGround=%s hCol=%s yaw=%.1f yawErr=%.1f%n",
            self.x,
            self.y,
            self.z,
            speedNow(player),
            player.onGround(),
            player.horizontalCollision,
            player.getYRot(),
            PathAim.yawError()
         )
      );
      sb.append(
         String.format(
            Locale.ROOT,
            "walker index=%d/%d jumpGate=[%s] runup=%s wedge=%d%n",
            this.index,
            wps.size(),
            this.lastJumpGate,
            retreating ? "backing off" : "none",
            this.wedgeTicks
         )
      );

      for (String t : this.takeoffs) {
         sb.append("leap   ").append(t).append(System.lineSeparator());
      }

      if (this.pendingTakeoff != null) {
         sb.append("leap   ").append(this.pendingTakeoff).append(" -> IN FLIGHT").append(System.lineSeparator());
      }

      sb.append(
         String.format(
            Locale.ROOT,
            "sprint sprinting=%s asked=%d ticks; braked by corner=%d ledge/climb=%d yaw=%d forecast=%d%n",
            player.isSprinting(),
            sprintTicksTotal,
            noSprintCornerTicks,
            noSprintClimbTicks,
            noSprintYawTicks,
            noSprintPredictTicks
         )
      );
      if (this.index < wps.size()) {
         Waypoint w = (Waypoint)wps.get(this.index);
         double flat = Math.hypot(w.pos().x - self.x, w.pos().z - self.z);
         sb.append(
            String.format(
               Locale.ROOT,
               "target wp%d (%.2f %.2f %.2f) jump=%s gap=%s flat=%.2f dy=%+.2f%n",
               this.index,
               w.pos().x,
               w.pos().y,
               w.pos().z,
               w.jumpToReach(),
               w.gapJump(),
               flat,
               w.pos().y - self.y
            )
         );
         sb.append(String.format(Locale.ROOT, "       reachable-in-a-straight-line=%s%n", PathPlan.walkable(terrain, self, w.pos())));
         if (this.lastLeap != null) {
            sb.append("       ").append(this.lastLeap).append(System.lineSeparator());
         }

         for (int i = Math.max(0, this.index - 1); i <= Math.min(wps.size() - 1, this.index + 2); i++) {
            Waypoint n = (Waypoint)wps.get(i);
            sb.append(
               String.format(Locale.ROOT, "  wp%-3d (%.2f %.2f %.2f) jump=%s gap=%s%n", i, n.pos().x, n.pos().y, n.pos().z, n.jumpToReach(), n.gapJump())
            );
         }
      }

      int bx = (int)Math.floor(self.x);
      int by = (int)Math.floor(self.y + 0.001);
      int bz = (int)Math.floor(self.z);
      sb.append(String.format(Locale.ROOT, "footing footY(here)=%s stepHeight=%.2f%n", num(terrain.footY(bx, by, bz)), terrain.stepHeight()));

      for (int dy = 2; dy >= -2; dy--) {
         StringBuilder row = new StringBuilder();

         for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
               float t = terrain.top(bx + dx, by + dy, bz + dz);
               row.append((char)(dx == 0 && dz == 0 && dy == 0 ? '@' : (t == -1.0F ? 'X' : (t == 0.0F ? '.' : (t >= 1.0F ? '#' : '~')))));
            }

            row.append(' ');
         }

         sb.append(String.format(Locale.ROOT, "  y%+d  %s%n", dy, row));
      }

      return sb.toString();
   }

   private static String num(double v) {
      return Double.isNaN(v) ? "NaN" : String.format(Locale.ROOT, "%.2f", v);
   }

   private boolean wideTreadAhead(LocalPlayer player, float headingYaw) {
      Terrain terrain = Pathfinder.terrainFor(player);
      double rad = Math.toRadians(headingYaw);
      double fx = -Math.sin(rad);
      double fz = Math.cos(rad);
      double ahead = 0.9;

      for (double side : new double[]{-0.6, 0.0, 0.6}) {
         double x = player.getX() + fx * ahead - fz * side;
         double z = player.getZ() + fz * ahead + fx * side;
         double surface = terrain.surfaceUnder(x, player.getY() + 1.2, z);
         if (Double.isNaN(surface)) {
            return false;
         }
      }

      return true;
   }

   private static double speedNow(LocalPlayer player) {
      return Math.hypot(player.getDeltaMovement().x, player.getDeltaMovement().z);
   }

   private boolean risingGroundAhead(LocalPlayer player, double stride) {
      Terrain terrain = Pathfinder.terrainFor(player);
      double rad = Math.toRadians(player.getYRot());
      double ax = -Math.sin(rad) * stride;
      double az = Math.cos(rad) * stride;
      double here = player.getY();
      double ahead = terrain.surfaceUnder(player.getX() + ax, here + 1.2, player.getZ() + az);
      if (Double.isNaN(ahead)) {
         return false;
      } else {
         double rise = ahead - here;
         return rise > terrain.stepHeight()
            && rise <= 1.2
            && terrain.clear((int)Math.floor(player.getX() + ax), (int)Math.floor(ahead + 1.2), (int)Math.floor(player.getZ() + az));
      }
   }

   private static double distanceToLip(Terrain terrain, Vec3 self, double dirX, double dirZ, double limit) {
      for (double d = 0.0; d <= limit; d += 0.05) {
         double surface = terrain.surfaceUnder(self.x + dirX * d, self.y + terrain.stepHeight(), self.z + dirZ * d);
         if (Double.isNaN(surface)) {
            return d + 0.2;
         }
      }

      return limit;
   }

   private static boolean roomBehind(Terrain terrain, Vec3 self, double dirX, double dirZ, double back) {
      for (double d = 0.25; d <= back; d += 0.25) {
         double x = self.x - dirX * d;
         double z = self.z - dirZ * d;
         double surface = terrain.surfaceUnder(x, self.y + terrain.stepHeight(), z);
         if (Double.isNaN(surface) || Math.abs(surface - self.y) > terrain.stepHeight() || !terrain.bodyFits(x, surface, z)) {
            return false;
         }
      }

      return true;
   }

   private boolean headroomClear(LocalPlayer player) {
      Terrain terrain = Pathfinder.terrainFor(player);
      double rad = Math.toRadians(player.getYRot());
      double ax = -Math.sin(rad);
      double az = Math.cos(rad);

      for (double step = 0.0; step <= 4.0; step++) {
         int bx = (int)Math.floor(player.getX() + ax * step);
         int bz = (int)Math.floor(player.getZ() + az * step);
         int by = (int)Math.floor(player.getY());
         if (!terrain.clear(bx, by + 2, bz) || !terrain.clear(bx, by + 3, bz)) {
            return false;
         }
      }

      return true;
   }

   private static Vec3 ladderWall(Terrain terrain, int x, int y, int z, Vec3 self) {
      for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
         if (!terrain.clear(x + d[0], y, z + d[1])) {
            return new Vec3(x + d[0] + 0.5, self.y, z + d[1] + 0.5);
         }
      }

      return null;
   }

   private static boolean wallNear(LocalPlayer player, Vec3 at) {
      Terrain terrain = Pathfinder.terrainFor(player);
      int bx = (int)Math.floor(at.x);
      int bz = (int)Math.floor(at.z);
      int by = (int)Math.floor(at.y + 0.001);

      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            if ((dx != 0 || dz != 0) && (!terrain.clear(bx + dx, by, bz + dz) || !terrain.clear(bx + dx, by + 1, bz + dz))) {
               return true;
            }
         }
      }

      return false;
   }

   private void aimAt(LocalPlayer player, Vec3 aim) {
      this.aimAt(player, aim, aim);
   }

   private void aimAt(LocalPlayer player, Vec3 steer, Vec3 gaze) {
      float yaw = (float)(Math.toDegrees(Math.atan2(steer.z - player.getZ(), steer.x - player.getX())) - 90.0);
      double flat = Math.hypot(gaze.x - player.getX(), gaze.z - player.getZ());
      double dy = gaze.y + 1.0 - player.getEyeY();
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.max(flat, 2.0))));
      PathAim.aim(yaw, Mth.clamp(pitch, -40.0F, 50.0F));
   }

   private static Vec3 gazePoint(List<Waypoint> wps, int index, Vec3 self, double distance) {
      int seg = Math.max(0, Math.min(index - 1, wps.size() - 2));
      Vec3 a = ((Waypoint)wps.get(seg)).pos();
      Vec3 b = ((Waypoint)wps.get(seg + 1)).pos();
      return pointAlong(wps, seg, lerp(a, b, projectParam(a, b, self)), distance);
   }

   private Vec3 lookaheadPoint(Terrain terrain, List<Waypoint> wps, int index, Vec3 self, double L) {
      Carrot c = carrot(terrain, wps, index, self, L);
      this.aimSegment = c.segment();
      return c.point();
   }

   private static Carrot carrot(Terrain terrain, List<Waypoint> wps, int index, Vec3 self, double L) {
      int last = wps.size() - 1;
      int seg = Math.max(0, Math.min(index - 1, last - 1));
      Vec3 a = ((Waypoint)wps.get(seg)).pos();
      Vec3 b = ((Waypoint)wps.get(seg + 1)).pos();
      Vec3 cursor = lerp(a, b, projectParam(a, b, self));
      double remaining = L;
      int s = seg;
      Vec3 clampVertex = null;

      int clampSeg;
      for (clampSeg = -1; s < last; s++) {
         Vec3 sa = s == seg ? cursor : ((Waypoint)wps.get(s)).pos();
         Vec3 sb = ((Waypoint)wps.get(s + 1)).pos();
         double d = flatDist(sa, sb);
         if (d >= remaining || s + 1 == last) {
            double f = d < 1.0E-9 ? 1.0 : Math.min(1.0, remaining / d);
            Vec3 point = lerp(sa, sb, f);
            return clampVertex != null && !PathPlan.walkable(terrain, cursor, point) ? new Carrot(clampVertex, clampSeg) : new Carrot(point, s + 1);
         }

         if (clampVertex == null && s + 1 < last && bendDegrees(sa, ((Waypoint)wps.get(s + 1)).pos(), ((Waypoint)wps.get(s + 2)).pos()) > 15.0) {
            clampVertex = ((Waypoint)wps.get(s + 1)).pos();
            clampSeg = s + 1;
         }

         remaining -= d;
      }

      Vec3 end = ((Waypoint)wps.get(last)).pos();
      return clampVertex != null && !PathPlan.walkable(terrain, cursor, end) ? new Carrot(clampVertex, clampSeg) : new Carrot(end, last);
   }

   private static Vec3 pointAlong(List<Waypoint> wps, int from, double distance) {
      return pointAlong(wps, from, ((Waypoint)wps.get(from)).pos(), distance);
   }

   private static Vec3 pointAlong(List<Waypoint> wps, int from, Vec3 cursor, double distance) {
      double remaining = distance;

      for (int i = from; i + 1 < wps.size(); i++) {
         Vec3 a = i == from ? cursor : ((Waypoint)wps.get(i)).pos();
         Vec3 b = ((Waypoint)wps.get(i + 1)).pos();
         double d = flatDist(a, b);
         if (d >= remaining) {
            double f = d < 1.0E-9 ? 1.0 : remaining / d;
            return lerp(a, b, f);
         }

         remaining -= d;
      }

      return ((Waypoint)wps.get(wps.size() - 1)).pos();
   }

   private static float headingTo(Vec3 from, Vec3 to) {
      return (float)(Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90.0);
   }

   private static double bendDegrees(Vec3 a, Vec3 b, Vec3 c) {
      double inX = b.x - a.x;
      double inZ = b.z - a.z;
      double outX = c.x - b.x;
      double outZ = c.z - b.z;
      return !(Math.hypot(inX, inZ) < 1.0E-6) && !(Math.hypot(outX, outZ) < 1.0E-6)
         ? Math.abs(Math.toDegrees(wrapPi(Math.atan2(outZ, outX) - Math.atan2(inZ, inX))))
         : 0.0;
   }

   private static double wrapPi(double a) {
      while (a > Math.PI) {
         a -= Math.PI * 2;
      }

      while (a < -Math.PI) {
         a += Math.PI * 2;
      }

      return a;
   }

   private static double projectParam(Vec3 a, Vec3 b, Vec3 p) {
      double abx = b.x - a.x;
      double abz = b.z - a.z;
      double len2 = abx * abx + abz * abz;
      if (len2 < 1.0E-9) {
         return 0.0;
      } else {
         double t = ((p.x - a.x) * abx + (p.z - a.z) * abz) / len2;
         return Math.max(0.0, Math.min(1.0, t));
      }
   }

   private static Vec3 lerp(Vec3 a, Vec3 b, double t) {
      return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
   }

   private static double flatDist(Vec3 a, Vec3 b) {
      return Math.hypot(b.x - a.x, b.z - a.z);
   }

   private static boolean inCobweb(LocalPlayer player) {
      Level level = player.level();
      return level.getBlockState(player.blockPosition()).getBlock() == Blocks.COBWEB
         || level.getBlockState(player.blockPosition().above()).getBlock() == Blocks.COBWEB;
   }

   private static double turnDegrees(Vec3 a, Vec3 b, Vec3 c) {
      double in = Math.atan2(b.z - a.z, b.x - a.x);
      double out = Math.atan2(c.z - b.z, c.x - b.x);
      double deg = Math.toDegrees(out - in);

      while (deg > 180.0) {
         deg -= 360.0;
      }

      while (deg < -180.0) {
         deg += 360.0;
      }

      return Math.abs(deg);
   }

   private String stuckDetail(LocalPlayer player, Vec3 self, Waypoint target) {
      Vec3 vel = player.getDeltaMovement();
      double speed = Math.hypot(vel.x, vel.z);
      double bearing = Math.toDegrees(Math.atan2(target.pos().z - self.z, target.pos().x - self.x)) - 90.0;
      double yawErr = Math.abs(Mth.wrapDegrees(bearing - player.getYRot()));
      double dy = target.pos().y - self.y;
      double yaw = Math.toRadians(player.getYRot() + 90.0);
      double fx = self.x + Math.cos(yaw) * 0.6;
      double fz = self.z + Math.sin(yaw) * 0.6;
      String foot = blockName(player, fx, self.y + 0.1, fz);
      String head = blockName(player, fx, self.y + 1.5, fz);
      return String.format(
         Locale.ROOT,
         "hCol=%s onGround=%s vel=%.3f yawErr=%.0f dy=%+.2f ahead[foot=%s head=%s] tgt=(%.1f %.1f %.1f)",
         player.horizontalCollision,
         player.onGround(),
         speed,
         yawErr,
         dy,
         foot,
         head,
         target.pos().x,
         target.pos().y,
         target.pos().z
      );
   }

   private static String blockName(LocalPlayer player, double x, double y, double z) {
      try {
         BlockPos pos = BlockPos.containing(x, y, z);
         BlockState state = player.level().getBlockState(pos);
         String id = state.getBlock().getName().getString();
         return state.isAir() ? "air" : id;
      } catch (Exception var10) {
         return "?";
      }
   }

   private Status trackProgress(Vec3 self, LocalPlayer player) {
      if (this.windowStart == null) {
         this.windowStart = self;
         this.windowTicks = 0;
         return Status.RUNNING;
      } else {
         this.windowTicks++;
         if (this.windowTicks < 20) {
            return Status.RUNNING;
         } else {
            double moved = Math.sqrt(Math.pow(self.x - this.windowStart.x, 2.0) + Math.pow(self.z - this.windowStart.z, 2.0));
            this.windowStart = self;
            this.windowTicks = 0;
            return !(moved < 0.6) || !player.onGround() && !player.horizontalCollision ? Status.RUNNING : Status.STUCK;
         }
      }
   }
}
