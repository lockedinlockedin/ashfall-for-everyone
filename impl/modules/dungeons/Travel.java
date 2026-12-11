package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun;
import com.notmeower.client.etherpath.dungeon.RoomRoute;
import com.notmeower.client.etherpath.dungeon.WarpRoute;
import com.notmeower.client.etherpath.dungeon.RoomRoute.Crossing;
import com.notmeower.client.etherpath.dungeon.WarpRoute.Hop;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Goal;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Spot;
import com.notmeower.client.impl.modules.dungeons.Travel.1;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.impl.utils.ArrowAim;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.HumanAim;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.pathfind.PathPlan;
import com.notmeower.client.pathfind.Pathfinder;
import com.notmeower.client.pathfind.PathPlan.Waypoint;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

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
final class Travel {
   private final AutoClearModule clear;
   private static final int SETTLE_TICKS = 10;
   private static final int STUCK_TICKS = 40;
   private int nearTicks;
   private static final double NEAR_SHARE = 7.0;
   private static final int WALK_STILL_TICKS = 12;
   Vec3 stallAnchor;
   private int stallSince;
   private Vec3 windowFrom;
   private int windowAt;
   private static final double STALL_WINDOW_BLOCKS = 2.0;
   private final ArrayDeque<Integer> flails = new ArrayDeque();
   private int flailSign;
   private float flailYaw;
   private static final float FLAIL_DEGREES = 45.0F;
   private static final int FLAIL_TICKS = 12;
   private static final int FLAIL_REVERSALS = 3;
   private final Vec3[] recent = new Vec3[20];
   private static final double STALL_ANCHOR_BLOCKS = 1.6;
   private static final double NEAR_SPOT = 1.5;
   private static final int NEAR_STUCK_TICKS = 10;
   private static final double NEAR_NO_WARP = 4.0;
   private static final double WARP_RISE = 3.0;
   private static final double WARP_TICKS = 14.0;
   private static final double WARP_SAVES = 20.0;
   private static final double WARP_APART = 20.0;
   private static final double STRIDE_MIN = 16.0;
   private static final double STRIDE_MAX = 32.0;
   private static final double STRIDE_TOWARD = 0.85;
   private static final double PARTIAL_GAIN = 8.0;
   private static final double STRIDE_ANGLE = 20.0;
   private static final double CLIMB_RISE = 4.0;
   private static final double WARP_NOWHERE = 3.0;
   private int followSeenAt;
   double bestDistance;
   int progressTick;
   int lastWaypoint;
   private static final int FAILED_TRIPS_BEFORE_BACK = 3;
   private boolean walkFound = true;
   private static final int QUICK_WALKS = 3;
   private static final int DOOR_FAILS = 2;
   private static final int ROOM_FAILS = 2;
   private BlockPos cutShortGoal;
   private int cutShortAt;
   private int cutShortCount;
   private static final int CUT_SHORT_TICKS = 60;
   private final Set<BlockPos> gotOutFrom = new HashSet();
   final Map<BlockPos, String> noWalkFrom = new HashMap();
   final Map<String, Set<String>> partialNowhere = new HashMap();
   String walkPartialFrom;
   private boolean warpOutOfRoom;
   private static final int WALLED_OFF_HOPS = 3;
   BlockPos roomArrivedAt;
   private String strideRefusal;
   static final int STRAIGHT_AROUND = 2;
   static final double STRAIGHT_MIN = 12.0;
   private static final double STRAIGHT_MIN_CLIMB = 6.0;
   private static final int STRAIGHT_TRIES = 4;
   private static final double RESCUE_MIN = 8.0;
   static final int HIGH_OVER_GOAL = 3;
   private static final double WHOLE_WAY = 3.0;
   private static final double CLIMB_TICKS = 1.2;
   private static final double SEMI_CLIMB_SAVES = 5.0;
   double walkPace = 1.6;
   double walkLength;
   static final double PACE_START = 1.6;
   static final double PACE_MIN = 20.0;
   static final double PACE_WEIGHT = 0.3;
   static final double PACE_ARRIVED = 6.0;
   private static final int FOLLOW_TICKS = 4;
   private static final int FOLLOW_MAX = 6;
   private static final double FOLLOW_SHIFT = 2.0;
   private static final double FOLLOW_LEAD = 10.0;
   private static final double FOLLOW_PACE = 0.8;
   private static final double MOB_PACE = 0.35;
   static final double DETOUR_RATIO = 2.5;
   static final double DETOUR_SLACK = 25.0;
   private BlockPos walkGivenUpFor;
   BlockPos steppedFor;
   private static final double STEP_HOP = 3.0;
   private static final double STEP_WITHIN = 0.4;
   static final int STEP_TICKS = 15;
   int placeHold;
   private static final int PLACE_HOLD_TICKS = 5;
   private static final double SHORT_LAST_HOP = 3.5;
   private double warpFromDistance;
   private static final double WARP_PROGRESS = 8.0;

   Travel(AutoClearModule clear) {
      this.clear = clear;
   }

   void reset() {
      this.placeHold = 0;
      this.roomArrivedAt = null;
      this.noWalkFrom.clear();
      this.partialNowhere.clear();
      this.gotOutFrom.clear();
      this.walkGivenUpFor = null;
      this.cutShortGoal = null;
      this.cutShortCount = 0;
      this.walkPartialFrom = null;
      this.steppedFor = null;
      this.walkPace = 1.6;
   }

   private boolean getOut(LocalPlayer self, BlockPos pos) {
      BlockPos standing = self.blockPosition();
      if (this.gotOutFrom.add(standing)) {
         Room here = DungeonScanner.current();
         ClientLevel level = Minecraft.getInstance().level;
         List<Crossing> way = here != null && this.clear.goalRoom != null && !this.clear.goalRoom.equals(here.data().name())
            ? RoomRoute.to(level, here, this.clear.goalRoom)
            : List.of();
         if (!way.isEmpty()) {
            BlockPos entry = ((Crossing)way.getFirst()).entry().above();
            PathfinderModule.I.applyConfig();
            if (Autopilot.goTo(entry)) {
               Logger.warn(
                  "auto clear walks to the doorway into "
                     + ((Crossing)way.getFirst()).next().data().name()
                     + " first: walks to "
                     + pos.toShortString()
                     + " end as soon as they start from "
                     + standing.toShortString()
               );
               this.clear.goal = Goal.MOB;
               this.clear.goalPos = entry;
               this.clear.goalRoom = null;
               this.clear.plannedHits = Integer.MAX_VALUE;
               this.clear.plannedAim = null;
               this.clear.warpTried = true;
               this.bestDistance = ClearGround.distanceTo(self, entry);
               this.progressTick = 0;
               this.lastWaypoint = Pathfinder.waypointIndex();
               this.clear.walkFrom = self.position();
               this.clear.walkTick = self.tickCount;
               this.clear.stats.walks++;
               this.clear.enter(AutoClearModule$Phase.WALK);
               return true;
            }
         }
      }

      if (!ClearMap.canWarp(self, pos)) {
         return false;
      } else {
         this.clear.goalPos = pos;
         this.clear.noteStride();
         this.warpOutOfRoom = true;
         this.beginWarp("walks there end as soon as they start from " + standing.toShortString());
         return true;
      }
   }

   private void noteCutShort(BlockPos goal, int tick) {
      this.cutShortCount = goal.equals(this.cutShortGoal) && tick - this.cutShortAt <= 60 ? this.cutShortCount + 1 : 1;
      this.cutShortGoal = goal;
      this.cutShortAt = tick;
   }

   private boolean cutShortTwice(BlockPos goal, int tick) {
      return goal.equals(this.cutShortGoal) && tick - this.cutShortAt <= 60 && this.cutShortCount >= 2;
   }

   void giveUp(Room room, List<Entity> mobs) {
      this.clear.roomBook.givenUp.add(room.data().name());

      for (Entity mob : mobs) {
         this.clear.skippedMobs.add(mob.getId());
      }

      Logger.warn("auto clear gave up on a room, room=" + room.data().name() + " ticks=" + this.clear.roomTicks + " left=" + mobs.size());
      this.clear.enter(AutoClearModule$Phase.PICK);
   }

   void travel(LocalPlayer self, Goal goal, BlockPos pos, String room, boolean crossRoom) {
      this.clear.goal = goal;
      this.clear.goalPos = pos;
      this.clear.goalRoom = room;
      this.walkPartialFrom = null;
      this.clear.crossRoom = crossRoom;
      if (this.clear.quickWalks >= 3 && pos.equals(this.clear.quickGoal)) {
         this.clear.quickWalks = 0;
         this.clear.quickGoal = null;
         if (!this.getOut(self, pos)) {
            this.tripFailed("walks there end as soon as they start");
         }
      } else {
         this.clear.warpTried = false;
         this.walkFound = true;
         this.clear.releaseAim();
         boolean wand = ClearMap.canWarp(self, pos) && !pos.equals(this.clear.lastWarpTarget);
         double distance = ClearGround.distanceTo(self, pos);
         if (wand || !this.clear.leaveNoWarpRoom(self, pos) && !this.clear.warpToDoorOf(self, pos)) {
            if (this.clear.style.walks()) {
               this.travelLegit(self, pos, wand, distance);
            } else {
               double rise = pos.getY() - self.getY();
               double walkWithin = Math.max(this.clear.warpBeyond.get(), this.clear.style.walkWithin);
               if (!wand || !(distance > walkWithin) && !(rise >= 3.0)) {
                  PathfinderModule.I.applyConfig();
                  boolean ok = Autopilot.goTo(pos, this.arriveWithin(pos));
                  this.noteArrival(pos, ok && Autopilot.arrived());
                  if (ok && wand && !Autopilot.arrived()) {
                     PathPlan plan = Pathfinder.plan();
                     String why = plan == null
                        ? "no plan"
                        : (
                           !plan.complete()
                              ? "no whole walk"
                              : (
                                 PlanShape.jumps(plan)
                                    ? "the walk jumps"
                                    : (
                                       PlanShape.climbs(plan)
                                          ? "the walk climbs"
                                          : (
                                             Autopilot.slowWalkerOnly(plan)
                                                ? "the walk is the slow walker's"
                                                : (plan.length() > walkWithin * 2.0 ? "a " + Math.round(plan.length()) + " block walk" : null)
                                          )
                                    )
                              )
                        );
                     if (why != null) {
                        Autopilot.stop();
                        this.beginWarp(why);
                        return;
                     }
                  }

                  if (ok) {
                     this.clear.stats.walks++;
                     this.bestDistance = distance;
                     this.progressTick = 0;
                     this.stallAnchor = null;
                     this.windowFrom = null;
                     this.lastWaypoint = Pathfinder.waypointIndex();
                     this.clear.walkFrom = self.position();
                     this.clear.walkTick = self.tickCount;
                     this.walkLength = PlanShape.planLength();
                     this.clear.walkWalker = "none";
                     this.nearTicks = 0;
                     this.clear.enter(AutoClearModule$Phase.WALK);
                     Logger.info("auto clear walk, tick " + self.tickCount + ", goal=" + goal + " to=" + pos.toShortString() + " room=" + room);
                  } else if (wand) {
                     this.beginWarp("no walk: " + Autopilot.failure());
                  } else {
                     this.tripFailed("no walk: " + Autopilot.failure());
                  }
               } else {
                  this.beginWarp(distance > walkWithin ? Math.round(distance) + " blocks off" : Math.round(rise) + " blocks up");
               }
            }
         }
      }
   }

   private void travelLegit(LocalPlayer self, BlockPos pos, boolean wand, double distance) {
      PathfinderModule.I.applyConfig();
      Room standing = ClearMap.roomOf(self.blockPosition());
      String from = standing == null ? "" : standing.data().name();
      boolean known = wand && from.equals(this.noWalkFrom.get(pos));
      if (known) {
         Hop first = this.clear.firstHop(pos);
         if (first == null || !this.clear.aheadOf(self, first.to(), pos)) {
            this.noWalkFrom.remove(pos);
            known = false;
         }
      }

      if (known) {
         Autopilot.stop();
      }

      boolean cutShort = this.cutShortTwice(pos, self.tickCount);
      if (cutShort) {
         Logger.info("auto clear does not search again for " + pos.toShortString() + ": two searches cut short a moment ago");
      }

      boolean ok = !known && !cutShort && Autopilot.goTo(pos, this.arriveWithin(pos));
      boolean there = ok && Autopilot.arrived();
      this.noteArrival(pos, there);
      PathPlan plan = ok && !there ? Pathfinder.plan() : null;
      boolean deadEnd = this.clear.goalRoom != null && ((Set)this.partialNowhere.getOrDefault(this.clear.goalRoom, Set.of())).contains(from);
      boolean partialAhead = !deadEnd
         && plan != null
         && !plan.complete()
         && !Pathfinder.lastSearchExhausted()
         && OnTheRun.transmitSlot(self) != null
         && !plan.raw().isEmpty()
         && !PlanShape.leaps(plan)
         && !PlanShape.climbs(plan)
         && !Autopilot.slowWalkerOnly(plan)
         && Math.sqrt(((BlockPos)plan.raw().get(plan.raw().size() - 1)).distSqr(pos)) < distance - 8.0;
      boolean sealed = plan == null || !plan.complete() && Pathfinder.lastSearchExhausted();
      if (plan != null && !plan.complete() && !Pathfinder.lastSearchExhausted()) {
         this.noteCutShort(pos, self.tickCount);
      }

      if (!known && !there && sealed) {
         this.noWalkFrom.put(pos, from);
      }

      boolean walkable = there
         || !deadEnd
            && (
               partialAhead
                  || plan != null
                     && plan.complete()
                     && !PlanShape.leaps(plan)
                     && PlanShape.hops(plan) <= 1
                     && !PlanShape.climbs(plan)
                     && !Autopilot.slowWalkerOnly(plan)
            );
      this.walkFound = walkable;
      double walk = there ? 0.0 : (plan == null ? Double.MAX_VALUE : plan.length());
      String instead = null;
      double rise = pos.getY() - self.getY();
      double up = Math.max(rise, plan == null ? 0.0 : PlanShape.ascent(plan));
      boolean strided = this.clear.strideSpent(pos);
      boolean detour = walkable && !there && walk > Math.max(2.5 * distance, distance + 25.0);
      boolean longWalkWarps = walk > 15.0 && OnTheRun.transmitSlot(self) == null;
      boolean hopWalk = walkable && !there && plan != null && PlanShape.hops(plan) > 0;
      Integer aotv = OnTheRun.transmitSlot(self);
      if (wand && !there && walkable && aotv != null) {
         double walkTicks = this.travelTicks(self, plan);
         if ((walk >= 1.4 * distance || Math.abs(rise) >= 4.0 || up >= 4.0)
            && self.level() instanceof ClientLevel gapLevel
            && this.clear
               .onTheRun
               .beginGap(
                  self,
                  gapLevel,
                  pos,
                  walk >= 1.4 * distance
                     ? String.format(Locale.ROOT, "a %.0f block walk round for %.0f", walk, distance)
                     : String.format(Locale.ROOT, "a walk that climbs %.0f", Math.max(Math.abs(rise), up)),
                  false,
                  walkTicks
               )) {
            return;
         }

         if (!this.warpedLast() && !this.clear.strideSpent(pos) && walkTicks >= 14.0 + this.warpSaves(Math.abs(rise) >= up ? rise : up)) {
            String reason = String.format(Locale.ROOT, "a warp for a %.0f tick walk", walkTicks);
            com.notmeower.client.etherpath.PathfinderWarps.Hop straight = this.straightHop(self, pos);
            if (straight != null) {
               Autopilot.stop();
               this.beginStraight(straight, reason);
               return;
            }

            Hop stride = this.stride(self, pos);
            if (stride != null
               && walkTicks - (14.0 + Math.sqrt(stride.to().distSqr(pos)) / PlanShape.runPerTick(self)) >= this.warpSaves(Math.abs(rise) >= up ? rise : up)) {
               Autopilot.stop();
               this.beginStride(stride, reason);
               return;
            }
         }

         if (detour
            && walkTicks >= 34.0
            && self.level() instanceof ClientLevel thenLevel
            && this.clear
               .onTheRun
               .beginGap(self, thenLevel, pos, String.format(Locale.ROOT, "a %.0f block walk round for %.0f", walk, distance), true, walkTicks)) {
            return;
         }
      } else if (wand && !there && (!walkable || detour || hopWalk || !strided && (longWalkWarps || up >= 4.0))) {
         String reasonx = !walkable
            ? "no walk there"
            : (
               detour
                  ? "a " + Math.round(walk) + " block walk round for " + Math.round(distance)
                  : (hopWalk ? "a walk that jumps" : (up >= 4.0 ? "a walk that climbs " + Math.round(up) : Math.round(walk) + " blocks to walk"))
            );
         if (!walkable && aotv != null && self.level() instanceof ClientLevel gapLevel && this.clear.onTheRun.beginGap(self, gapLevel, pos, reasonx, false)) {
            return;
         }

         boolean mayWarp = !this.clear.strideSpent(pos) && !this.warpedLast();
         com.notmeower.client.etherpath.PathfinderWarps.Hop straightx = mayWarp ? this.straightHop(self, pos) : null;
         if (straightx != null) {
            Autopilot.stop();
            this.beginStraight(straightx, reasonx);
            return;
         }

         if (!walkable && aotv != null && self.level() instanceof ClientLevel gapLevel && this.clear.onTheRun.beginGap(self, gapLevel, pos, reasonx, true)) {
            return;
         }

         Hop stride = mayWarp ? this.stride(self, pos) : null;
         if (stride != null) {
            Autopilot.stop();
            this.beginStride(stride, reasonx);
            return;
         }

         if (!walkable || detour) {
            Hop rescue = mayWarp ? this.rescueHop(self, pos) : null;
            if (rescue != null && this.clear.aheadOf(self, rescue.to(), pos)) {
               Autopilot.stop();
               this.beginStride(rescue, reasonx);
               return;
            }

            Hop first = mayWarp ? this.clear.firstHop(pos) : null;
            if (first != null && this.clear.aheadOf(self, first.to(), pos)) {
               Autopilot.stop();
               this.clear.noteStride();
               this.beginWarp(reasonx);
               return;
            }

            if (!ok || plan == null || plan.raw().isEmpty() || deadEnd) {
               Autopilot.stop();
               this.clear.noteStride();
               this.warpOutOfRoom = true;
               this.beginWarp(reasonx + (deadEnd ? ", the walk from here leads nowhere" : (sealed ? ", walled off" : ", no walk found")));
               return;
            }

            instead = "a warp: none straight ahead (" + reasonx + ")";
         }

         if (hopWalk) {
            Hop rescuex = this.rescueHop(self, pos);
            if (rescuex != null) {
               Autopilot.stop();
               this.beginStride(rescuex, reasonx);
               return;
            }
         }

         instead = "a warp: " + (this.strideRefusal == null ? "no stride" : this.strideRefusal);
      }

      if (ok) {
         this.walkPartialFrom = plan != null && !plan.complete() ? from : null;
         this.clear.stats.walks++;
         this.bestDistance = distance;
         this.progressTick = 0;
         this.stallAnchor = null;
         this.windowFrom = null;
         this.lastWaypoint = Pathfinder.waypointIndex();
         this.clear.walkFrom = self.position();
         this.clear.walkTick = self.tickCount;
         this.walkLength = PlanShape.planLength();
         this.clear.walkWalker = "none";
         this.nearTicks = 0;
         this.clear.enter(AutoClearModule$Phase.WALK);
         Logger.info(
            "auto clear walk, tick "
               + self.tickCount
               + ", goal="
               + this.clear.goal
               + " to="
               + pos.toShortString()
               + " room="
               + this.clear.goalRoom
               + (instead == null ? "" : " instead of " + instead)
         );
         if (aotv != null && this.clear.onTheRun.transmitBlocks > 0.0 && self.level() instanceof ClientLevel walkLevel) {
            this.clear.onTheRun.lineUp(self, walkLevel, aotv);
         }
      } else if (wand) {
         this.beginWarp("no walk: " + Autopilot.failure());
      } else {
         this.tripFailed("no walk: " + Autopilot.failure());
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   double nearEnough(Goal goal) {
      if (goal == null) {
         return 0.0;
      } else {
         return switch (1.$SwitchMap$com$notmeower$client$impl$modules$dungeons$AutoClearModule$Goal[goal.ordinal()]) {
            case 1 -> this.clear.arms == AutoClearModule$Weapon.TERMINATOR ? 1.0 : 1.5;
            case 2 -> 1.0;
            case 3 -> 2.0;
            case 4 -> 1.0;
            case 5 -> 0.0;
            default -> throw new MatchException(null, null);
         };
      }
   }

   private double arriveWithin(BlockPos pos) {
      return this.clear.goal == Goal.ROOM && pos.equals(this.roomArrivedAt) ? 0.0 : this.nearEnough(this.clear.goal);
   }

   private void noteArrival(BlockPos pos, boolean there) {
      this.roomArrivedAt = this.clear.goal == Goal.ROOM && there ? pos : null;
   }

   private Hop stride(LocalPlayer self, BlockPos pos) {
      List<Hop> hops = CrossRoomRun.preview(this.clear.goalRoom, this.clear.goal == Goal.ROOM ? null : pos);
      if (hops != null && !hops.isEmpty()) {
         Hop first = (Hop)hops.get(0);
         double length = Math.sqrt(first.from().distSqr(first.to()));
         String shape = String.format(
            Locale.ROOT, "a %.0f block first hop of %d, landing %.0f from the goal", length, hops.size(), Math.sqrt(first.to().above().distSqr(pos))
         );
         boolean climb = first.to().getY() + 1 - self.getY() >= 3.0;
         boolean whole = first.to().above().distSqr(pos) <= 9.0;
         if (!(length > (whole ? Double.MAX_VALUE : 32.0)) && !(length < (climb ? 8.0 : 16.0))) {
            if (hops.size() > 1 && ClearGround.distanceTo(self, pos) - Math.sqrt(first.to().distSqr(pos)) < 0.85 * length) {
               this.strideRefusal = shape + ", not toward it";
               return null;
            } else {
               double toGoal = Math.atan2(pos.getZ() + 0.5 - self.getZ(), pos.getX() + 0.5 - self.getX());
               double toLanding = Math.atan2(first.to().getZ() + 0.5 - self.getZ(), first.to().getX() + 0.5 - self.getX());
               if (!whole && Math.abs(Mth.wrapDegrees(Math.toDegrees(toLanding - toGoal))) > 20.0) {
                  this.strideRefusal = shape + ", not straight ahead";
                  return null;
               } else if (hops.size() > 1 && first.to().getY() + 1 > pos.getY() + 2) {
                  this.strideRefusal = shape + ", up over the way";
                  return null;
               } else {
                  Vec3 eye = self.getEyePosition();
                  Vec3 aim = first.aimPoint();
                  Vec3 past = aim.add(aim.subtract(eye).normalize().scale(0.2));
                  BlockHitResult hit = self.level().clip(new ClipContext(eye, past, Block.COLLIDER, Fluid.NONE, self));
                  if (hit.getType() != Type.MISS && !hit.getBlockPos().equals(first.to())) {
                     this.strideRefusal = shape + ", out of sight";
                     return null;
                  } else if (first.to().getY() - pos.getY() > 3) {
                     this.strideRefusal = shape + ", high over the goal";
                     return null;
                  } else {
                     this.strideRefusal = null;
                     return first;
                  }
               }
            }
         } else {
            this.strideRefusal = shape + (length > 32.0 ? ", too long for a partway stride" : ", too short");
            return null;
         }
      } else {
         this.strideRefusal = "no warp route there";
         return null;
      }
   }

   com.notmeower.client.etherpath.PathfinderWarps.Hop straightHop(LocalPlayer self, BlockPos pos) {
      ClientLevel level = Minecraft.getInstance().level;
      Room here = ClearMap.roomOf(self.blockPosition());
      Room there = ClearMap.roomOf(pos);
      if (level != null
         && self.onGround()
         && here != null
         && there != null
         && (!WarpRoute.keepOutOfNoWarpRooms || !WarpRoute.noWarp(here) && !WarpRoute.noWarp(there))) {
         Vec3 feet = self.position();
         Vec3 eye = feet.add(0.0, 1.27, 0.0);
         Vec3 goal = Vec3.atBottomCenterOf(pos);
         List<BlockPos> landings = new ArrayList();
         BlockPos onto = pos.below();

         for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
               landings.add(onto.offset(dx, 0, dz));
            }
         }

         landings.sort(Comparator.comparingDouble(landingx -> Vec3.atCenterOf(landingx).add(0.0, 0.5, 0.0).distanceToSqr(goal)));
         int solved = 0;

         for (BlockPos landing : landings) {
            Vec3 top = Vec3.atCenterOf(landing).add(0.0, 0.5, 0.0);
            double length = Math.sqrt(feet.distanceToSqr(top.x, top.y, top.z));
            if (!(length < (Math.abs(top.y - feet.y) >= 4.0 ? 6.0 : 12.0))
               && !(eye.distanceTo(top) > Etherwarps.range() - 1.0)
               && !(top.distanceTo(goal) > 3.0)
               && ClearGround.standable(level, landing.above())
               && !ClearGround.mobIn(level, self, top, top)
               && (landing.equals(onto) || ClearGround.walkBetween(level, self, top, goal))) {
               BlockHitResult hit = level.clip(new ClipContext(eye, top.add(top.subtract(eye).normalize().scale(0.2)), Block.COLLIDER, Fluid.NONE, self));
               if (hit.getType() == Type.BLOCK && hit.getBlockPos().equals(landing)) {
                  if (++solved > 4) {
                     break;
                  }

                  Aim aim = Etherwarps.aimAtSteady(level, feet, landing);
                  if (aim != null) {
                     return new com.notmeower.client.etherpath.PathfinderWarps.Hop(aim, self.blockPosition().below(), landing, top, eye);
                  }
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   void beginStraight(com.notmeower.client.etherpath.PathfinderWarps.Hop hop, String why) {
      Room at = ClearMap.roomOf(hop.landing());
      this.clear.directHop = hop;
      this.clear.strideTo = hop.landing();
      this.clear.strideRoom = at == null ? this.clear.goalRoom : at.data().name();
      this.clear.noteStride();
      this.beginWarp(String.format(Locale.ROOT, "a %.0f block warp straight to the goal (%s)", Math.sqrt(hop.from().distSqr(hop.landing())), why));
   }

   private Hop rescueHop(LocalPlayer self, BlockPos pos) {
      List<Hop> hops = CrossRoomRun.preview(this.clear.goalRoom, this.clear.goal == Goal.ROOM ? null : pos);
      if (hops != null && !hops.isEmpty()) {
         Hop first = (Hop)hops.get(0);
         double length = Math.sqrt(first.from().distSqr(first.to()));
         if (!(length < 8.0) && !(Math.sqrt(first.to().distSqr(pos)) >= ClearGround.distanceTo(self, pos)) && first.to().getY() - pos.getY() <= 3) {
            Vec3 eye = self.getEyePosition();
            Vec3 aim = first.aimPoint();
            BlockHitResult hit = self.level().clip(new ClipContext(eye, aim.add(aim.subtract(eye).normalize().scale(0.2)), Block.COLLIDER, Fluid.NONE, self));
            return hit.getType() != Type.MISS && !hit.getBlockPos().equals(first.to()) ? null : first;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private double routeTicks(LocalPlayer self, List<Vec3> route, double from) {
      return Math.max(0.0, ClearGround.routeLength(route) - from) / this.walkPace + PlanShape.climbAfter(route, from) * 1.2;
   }

   private double warpSaves(double up) {
      return this.clear.style == AutoClearModule$Type.SEMI_LEGIT && Math.abs(up) >= 4.0 ? 5.0 : 20.0;
   }

   private double travelTicks(LocalPlayer self, PathPlan plan) {
      if (plan != null && plan.waypoints().size() >= 2) {
         List<Vec3> route = new ArrayList();

         for (Waypoint waypoint : plan.waypoints()) {
            route.add(waypoint.pos());
         }

         return this.routeTicks(self, route, 0.0);
      } else {
         return Double.MAX_VALUE;
      }
   }

   private boolean warpedLast() {
      return this.clear.sinceWarp < 20.0;
   }

   private void beginStride(Hop hop, String why) {
      Room at = ClearMap.roomOf(hop.to());
      this.clear.strideTo = hop.to();
      this.clear.strideRoom = at == null ? this.clear.goalRoom : at.data().name();
      this.clear.noteStride();
      this.beginWarp(String.format(Locale.ROOT, "a %.0f block stride (%s)", Math.sqrt(hop.from().distSqr(hop.to())), why));
   }

   int needed(int left) {
      return Math.max(1, Math.min(left, (int)Math.ceil(this.clear.plannedHits * PlanShape.enoughShare(this.nearTicks))));
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   void walk(LocalPlayer self, ClientLevel level) {
      if (this.clear.style == AutoClearModule$Type.LEGIT) {
         this.clear.onTheRun.turnIn(self);
      }

      if (this.clear.goal != Goal.ROOM
            && this.clear.goal != Goal.SWEEP
            && (this.clear.goal != Goal.MOB || this.clear.roomBook.groupLeft(level, this.clear.walkGroup))
         || this.clear.goalRoom == null
         || !this.clear.roomBook.tickedSince(this.clear.goalRoom)
         || this.clear.goal == Goal.ROOM && this.clear.route.has(ClearMap.roomNamed(this.clear.goalRoom))) {
         if (this.clear.presumedSurvived) {
            this.clear.presumedSurvived = false;
            if (this.clear.goal != Goal.KEY) {
               Autopilot.stop();
               Logger.info("auto clear turns back, a mob it left on a finish is still up, tick " + self.tickCount);
               this.clear.enter(AutoClearModule$Phase.PICK);
               return;
            }
         }

         if (Autopilot.active()) {
            this.clear.walkWalker = Autopilot.walkerStyle();
         }

         if (this.clear.goalPos != null && ClearGround.distanceTo(self, this.clear.goalPos) <= 7.0) {
            this.nearTicks++;
         }

         if (this.clear.onTheRun.transmit == OnTheRun$Transmit.AIMING
            && this.clear.arms == AutoClearModule$Weapon.SCEPTRE
            && this.clear.goal != Goal.DOOR
            && this.clear.goal != Goal.KEY
            && this.clear.engagement.comesInReach(self, this.clear.targetable(level, self))) {
            this.clear.onTheRun.transmit = OnTheRun$Transmit.NONE;
         }

         boolean aimingTransmission = this.clear.onTheRun.transmit == OnTheRun$Transmit.AIMING || this.clear.onTheRun.burstPending();
         boolean running = aimingTransmission ? this.clear.arms == AutoClearModule$Weapon.TERMINATOR : this.clear.terminator.runAndGun(self, level);
         if (aimingTransmission) {
            this.clear.runShot = null;
         }

         if (!running && !aimingTransmission) {
            this.clear.engagement.groundOnTheWay(self, level);
            if (!this.clear.engagement.walkGround) {
               this.clear.engagement.prefire(self, level);
            }
         } else {
            this.clear.engagement.prefiring = false;
         }

         if (this.clear.arms != AutoClearModule$Weapon.TERMINATOR
            && this.clear.lastPressTick != this.clear.clicker.tick()
            && !this.clear.inRange(self.position(), this.clear.targetable(level, self)).isEmpty()) {
            this.clear.stats.unpressedInReach++;
         }

         if ((this.clear.goal == Goal.MOB || this.clear.goal == Goal.ROOM)
            && !running
            && !aimingTransmission
            && this.clear.goalPos != null
            && this.clear.metOnTheWay(level, self)) {
            Autopilot.stop();
            Logger.info("auto clear stops for a group it met on the way, tick " + self.tickCount);
            this.clear.enter(AutoClearModule$Phase.PICK);
         } else {
            if ((this.clear.goal == Goal.MOB || this.clear.goal == Goal.ROOM)
               && this.clear.phaseTicks > 0
               && this.clear.phaseTicks % 5 == 0
               && this.clear.goalPos != null) {
               if (!running && this.clear.nearerOnTheWay(level, self)) {
                  Autopilot.stop();
                  Logger.info("auto clear re-picks, a mob nearer than the goal on the way, tick " + self.tickCount);
                  this.clear.enter(AutoClearModule$Phase.PICK);
                  return;
               }

               if (this.clear.style.walks()
                  && OnTheRun.transmitSlot(self) != null
                  && !this.clear.strideSpent(this.clear.goalPos)
                  && this.clear.phaseTicks % 10 == 0
                  && !this.warpedLast()
                  && ClearMap.canWarp(self, this.clear.goalPos)) {
                  List<Vec3> route = ClearGround.currentRoute();
                  double left = route == null ? 0.0 : this.routeTicks(self, route, ClearGround.onRoute(route, self.position())[0]);
                  if (left >= 14.0 + this.warpSaves(this.clear.goalPos.getY() - self.getY())) {
                     com.notmeower.client.etherpath.PathfinderWarps.Hop straight = this.straightHop(self, this.clear.goalPos);
                     if (straight != null) {
                        Autopilot.stop();
                        this.beginStraight(straight, String.format(Locale.ROOT, "in sight on the way, for %.0f ticks of walk", left));
                        return;
                     }
                  }
               }

               if (this.clear.style.walks()
                  && !this.clear.strideSpent(this.clear.goalPos)
                  && ClearGround.distanceTo(self, this.clear.goalPos) > 15.0
                  && ClearMap.canWarp(self, this.clear.goalPos)
                  && OnTheRun.transmitSlot(self) == null) {
                  com.notmeower.client.etherpath.PathfinderWarps.Hop straight = this.straightHop(self, this.clear.goalPos);
                  if (straight != null) {
                     Autopilot.stop();
                     this.beginStraight(straight, "in sight on the way");
                     return;
                  }
               }

               if (this.clear.style.walks()
                  && OnTheRun.transmitSlot(self) == null
                  && !this.clear.strideSpent(this.clear.goalPos)
                  && (ClearGround.distanceTo(self, this.clear.goalPos) > 20.0 || this.clear.goalPos.getY() - self.getY() >= 4.0)
                  && ClearMap.canWarp(self, this.clear.goalPos)
                  && this.clear.phaseTicks % 10 == 0) {
                  Hop stride = this.stride(self, this.clear.goalPos);
                  if (stride != null) {
                     Autopilot.stop();
                     this.beginStride(stride, "a stride on the way");
                     return;
                  }
               }
            }

            if (this.clear.arms == AutoClearModule$Weapon.HYPERION
               && this.clear.phaseTicks % 2 == 0
               && (this.clear.onTheRun.transmit == OnTheRun$Transmit.NONE || this.clear.onTheRun.transmit == OnTheRun$Transmit.AIMING)
               && (this.clear.goal == Goal.MOB || this.clear.goal == Goal.ROOM || this.clear.goal == Goal.SWEEP)) {
               List<Entity> reachable = this.clear.hyperion.impactTargets(level, self);
               if (!reachable.isEmpty() && this.clear.hyperion.bestImpact(level, self, reachable) != null) {
                  this.clear.impactGroup.clear();
                  this.clear.impactGroup.addAll(this.clear.walkGroup);
                  Autopilot.stop();
                  Logger.info(
                     String.format(
                        Locale.ROOT,
                        "auto clear hypes in from the walk, tick %d, %.1f from the spot, goal=%s",
                        self.tickCount,
                        this.clear.goalPos == null ? 0.0 : ClearGround.distanceTo(self, this.clear.goalPos),
                        this.clear.goal
                     )
                  );
                  this.clear.beginStrike();
                  return;
               }
            }

            switch (1.$SwitchMap$com$notmeower$client$impl$modules$dungeons$AutoClearModule$Goal[this.clear.goal.ordinal()]) {
               case 1:
                  List<Entity> mobs = this.clear.strikeRoom == null ? List.of() : this.clear.liveMobs(level, this.clear.strikeRoom);
                  if (running) {
                     if (mobs.isEmpty()) {
                        Autopilot.stop();
                        this.clear.enter(AutoClearModule$Phase.PICK);
                        return;
                     }
                  } else {
                     if (this.clear.arms != AutoClearModule$Weapon.TERMINATOR
                        && this.clear.phaseTicks % 4 == 0
                        && this.clear.goalPos != null
                        && this.clear.plannedHits < 1000
                        && !this.clear.walkGroup.isEmpty()
                        && this.follow(self, level)) {
                        return;
                     }

                     if (this.clear.arms == AutoClearModule$Weapon.HYPERION
                        && this.clear.phaseTicks % 2 == 0
                        && this.clear.onTheRun.transmit == OnTheRun$Transmit.NONE) {
                        this.clear.impactGroup.clear();
                        this.clear.impactGroup.addAll(this.clear.walkGroup);
                        List<Entity> group = this.clear.hyperion.impactGroupUp(level, self);
                        if (!group.isEmpty() && this.clear.phaseTicks % 4 == 0 && this.clear.hyperion.approachImpact(level, self, group) != null) {
                           Autopilot.stop();
                           Logger.info(
                              String.format(
                                 Locale.ROOT,
                                 "auto clear hypes on toward its group from the walk, tick %d, %.1f from the spot",
                                 self.tickCount,
                                 ClearGround.distanceTo(self, this.clear.goalPos)
                              )
                           );
                           this.clear.beginStrike();
                           return;
                        }
                     }

                     if (this.clear.arms != AutoClearModule$Weapon.TERMINATOR || !this.clear.style.walks()) {
                        int now;
                        if (this.clear.arms == AutoClearModule$Weapon.TERMINATOR) {
                           Set<Integer> skip = this.clear.terminator.notToShoot(level, self);
                           Vec3 launch = ArrowAim.launchPoint(self);
                           now = ShotMath.arrowShots(level, launch, this.clear.engagement.focusAlive(level) ? mobs : MobTags.openable(launch, mobs), skip)
                              .size();
                        } else {
                           now = this.clear.inRange(self.position(), mobs).size();
                        }

                        int needed = this.needed(mobs.size());
                        if (this.clear.arms != AutoClearModule$Weapon.TERMINATOR
                           && !this.clear.engagement.walkGround
                           && this.clear.style != AutoClearModule$Type.LEGIT) {
                           this.clear.engagement.arriving(self, mobs, needed);
                        }

                        if (now >= needed && (!this.clear.engagement.walkGround || this.groupInReach(level, self))) {
                           Autopilot.stop();
                           Logger.info(
                              String.format(
                                 Locale.ROOT,
                                 "auto clear strikes from where it is, tick %d, %d of %d planned, %.1f from the spot",
                                 self.tickCount,
                                 now,
                                 this.clear.plannedHits,
                                 ClearGround.distanceTo(self, this.clear.goalPos)
                              )
                           );
                           this.clear.beginStrike();
                           return;
                        }
                     }
                  }
                  break;
               case 2:
                  Room here = DungeonScanner.current();
                  if (here != null && here.data().name().equals(this.clear.goalRoom)) {
                     Autopilot.stop();
                     this.clear.enter(AutoClearModule$Phase.PICK);
                     return;
                  }
                  break;
               case 3:
                  for (Entity mob : this.clear.targetable(level, self)) {
                     Room room = ClearMap.roomOf(mob.blockPosition());
                     if (room != null && room.data().name().equals(this.clear.goalRoom)) {
                        Autopilot.stop();
                        this.clear.enter(AutoClearModule$Phase.PICK);
                        return;
                     }
                  }
                  break;
               case 4:
                  BlockPos block = this.clear.doorsAndKeys.doorBlock(level, self);
                  if (block == null) {
                     Autopilot.stop();
                     this.clear.enter(AutoClearModule$Phase.PICK);
                     return;
                  }

                  if (DoorsAndKeys.inReach(self, block) && this.clear.doorsAndKeys.doorInSight(level, self, block)) {
                     Autopilot.stop();
                     this.clear.handReady = false;
                     this.clear.enter(AutoClearModule$Phase.DOOR_AIM);
                     return;
                  }
                  break;
               case 5:
                  Entity key = level.getEntity(this.clear.keyId);
                  if (key == null || !key.isAlive()) {
                     Autopilot.stop();
                     this.clear.enter(AutoClearModule$Phase.KEY_WAIT);
                     return;
                  }
            }

            this.clear.onTheRun.transmitOnTheWay(self, level);
            if (this.clear.phase == AutoClearModule$Phase.WALK) {
               double distance = ClearGround.distanceTo(self, this.clear.goalPos);
               int waypoint = Pathfinder.waypointIndex();
               if (distance < this.bestDistance - 1.0 || waypoint > this.lastWaypoint) {
                  this.bestDistance = Math.min(this.bestDistance, distance);
                  this.lastWaypoint = Math.max(this.lastWaypoint, waypoint);
                  this.progressTick = this.clear.phaseTicks;
               }

               String failure = null;
               int patience = distance <= 1.5 ? 10 : 40;
               if (this.stallAnchor == null || self.position().distanceTo(this.stallAnchor) > 1.6) {
                  this.stallAnchor = self.position();
                  this.stallSince = this.clear.phaseTicks;
               }

               if (this.clear.phaseTicks - this.stallSince > 12) {
                  patience = Math.min(patience, 12);
               }

               if (this.windowFrom == null || this.windowAt != this.clear.phaseTicks - 1) {
                  Arrays.fill(this.recent, null);
                  this.flails.clear();
                  this.flailSign = 0;
                  this.flailYaw = self.getYRot();
               }

               float swing = Mth.wrapDegrees(self.getYRot() - this.flailYaw);
               this.flailYaw = self.getYRot();
               if (Math.abs(swing) > 45.0F && this.clear.runShot == null) {
                  int sign = swing > 0.0F ? 1 : -1;
                  if (this.flailSign != 0 && sign != this.flailSign) {
                     this.flails.addLast(this.clear.phaseTicks);
                  }

                  this.flailSign = sign;
               }

               while (!this.flails.isEmpty() && this.clear.phaseTicks - this.flails.peekFirst() > 12) {
                  this.flails.removeFirst();
               }

               if (this.flails.size() >= 3 && distance > 1.5 && Autopilot.active()) {
                  this.flails.clear();
                  failure = this.giveUp(self, "it flailed in one place, " + Math.round(distance) + " blocks off");
               }

               this.windowFrom = self.position();
               this.windowAt = this.clear.phaseTicks;
               Vec3 then = this.recent[this.clear.phaseTicks % 20];
               this.recent[this.clear.phaseTicks % 20] = this.windowFrom;
               if (then != null && this.windowFrom.distanceTo(then) < 2.0 && distance > 1.5 && Autopilot.active()) {
                  failure = this.giveUp(self, "it went round in one place, " + Math.round(distance) + " blocks off");
               }

               if (Autopilot.active() && this.clear.phaseTicks - this.progressTick > patience) {
                  failure = this.giveUp(self, "it stopped getting closer, " + Math.round(distance) + " blocks off");
               }

               if (failure != null || !Autopilot.active()) {
                  if (failure == null && Autopilot.arrived()) {
                     this.worked(self);
                     switch (1.$SwitchMap$com$notmeower$client$impl$modules$dungeons$AutoClearModule$Goal[this.clear.goal.ordinal()]) {
                        case 1:
                           if (this.clear.arms != AutoClearModule$Weapon.TERMINATOR
                              && this.clear.strikeRoom != null
                              && !this.clear.inRange(self.position(), this.clear.liveMobs(level, this.clear.strikeRoom)).isEmpty()) {
                              this.clear.beginStrike();
                           } else {
                              this.clear.enter(AutoClearModule$Phase.PICK);
                           }
                           break;
                        case 2:
                        case 3:
                        default:
                           this.clear.enter(AutoClearModule$Phase.PICK);
                           break;
                        case 4:
                           this.clear.handReady = false;
                           this.clear.enter(AutoClearModule$Phase.DOOR_AIM);
                           break;
                        case 5:
                           this.clear.enter(AutoClearModule$Phase.KEY_WAIT);
                     }
                  } else {
                     if (failure == null) {
                        failure = Autopilot.failure();
                     }

                     if (this.walkPartialFrom != null && this.clear.goalRoom != null && failure != null && failure.contains("no route onward")) {
                        ((Set)this.partialNowhere.computeIfAbsent(this.clear.goalRoom, k -> new HashSet())).add(this.walkPartialFrom);
                     }

                     if (this.clear.goal == Goal.MOB && ClearGround.distanceTo(self, this.clear.goalPos) <= 4.0) {
                        this.tripFailed(
                           String.format(Locale.ROOT, "the walk ended %.1f blocks off: %s", ClearGround.distanceTo(self, this.clear.goalPos), failure)
                        );
                     } else if (!this.clear.warpTried && ClearMap.canWarp(self, this.clear.goalPos) && !this.clear.goalPos.equals(this.clear.lastWarpTarget)) {
                        boolean mayWarp = !this.clear.style.walks() || !this.clear.strideSpent(this.clear.goalPos) && !this.warpedLast();
                        com.notmeower.client.etherpath.PathfinderWarps.Hop straight = this.clear.style.walks() && mayWarp
                           ? this.straightHop(self, this.clear.goalPos)
                           : null;
                        if (straight != null) {
                           this.beginStraight(straight, "the walk ended: " + failure);
                        } else if (!this.clear.style.walks()
                           || OnTheRun.transmitSlot(self) == null
                           || !(
                              self.level() instanceof ClientLevel gapLevel
                                 && (
                                    this.clear.onTheRun.beginGap(self, gapLevel, this.clear.goalPos, "the walk ended: " + failure, false)
                                       || this.clear.onTheRun.beginGap(self, gapLevel, this.clear.goalPos, "the walk ended: " + failure, true)
                                 )
                           )) {
                           Hop stride = this.clear.style.walks() && mayWarp ? this.stride(self, this.clear.goalPos) : null;
                           if (stride == null && this.clear.style.walks() && mayWarp) {
                              stride = this.rescueHop(self, this.clear.goalPos);
                              if (stride != null && !this.clear.aheadOf(self, stride.to(), this.clear.goalPos)) {
                                 stride = null;
                              }
                           }

                           if (stride != null) {
                              this.beginStride(stride, "the walk ended: " + failure);
                           } else {
                              if (this.clear.style.walks()) {
                                 Hop first = this.clear.firstHop(this.clear.goalPos);
                                 if (first != null && Math.sqrt(first.to().above().distSqr(self.blockPosition())) < 3.0) {
                                    this.tripFailed("the walk ended, and the warp on goes nowhere: " + failure);
                                    return;
                                 }

                                 this.clear.noteStride();
                                 this.warpOutOfRoom = failure != null && failure.contains("no route onward");
                              }

                              this.beginWarp("the walk ended: " + failure);
                           }
                        }
                     } else {
                        this.tripFailed("the walk ended: " + failure);
                     }
                  }
               }
            }
         }
      } else {
         Autopilot.stop();
         this.clear.enter(AutoClearModule$Phase.PICK);
      }
   }

   boolean follow(LocalPlayer self, ClientLevel level) {
      List<Entity> group = new ArrayList();
      Vec3 drift = Vec3.ZERO;
      int since = Math.max(1, this.clear.phaseTicks - this.followSeenAt);

      for (int id : this.clear.walkGroup) {
         Entity mob = level.getEntity(id);
         if (MobTags.alive(mob) && !this.clear.skippedMobs.contains(id)) {
            group.add(mob);
            Vec3 was = (Vec3)this.clear.followSeen.get(id);
            if (was != null) {
               drift = drift.add(Mth.clamp((mob.getX() - was.x) / since, -0.35, 0.35), 0.0, Mth.clamp((mob.getZ() - was.z) / since, -0.35, 0.35));
            }

            this.clear.followSeen.put(id, mob.position());
         }
      }

      this.followSeenAt = this.clear.phaseTicks;
      if (group.isEmpty() && this.clear.anyAlive(level, this.clear.walkGroup)) {
         return false;
      } else if (group.isEmpty()) {
         Autopilot.stop();
         Logger.info("auto clear re-picks, the group it was going for is gone, tick " + self.tickCount);
         this.clear.enter(AutoClearModule$Phase.PICK);
         return true;
      } else if (this.clear.walkFollows >= 6) {
         return false;
      } else {
         Spot best = this.clear.bestSpot(level, self, group, Vec3.atBottomCenterOf(this.clear.goalPos));
         if (best == null) {
            return false;
         } else {
            double lead = Math.min(10.0, ClearGround.distanceTo(self, best.feet()) / 0.8);
            drift = drift.scale(lead / group.size());
            Vec3 spot = Vec3.atBottomCenterOf(this.clear.goalPos);
            int caught = Math.min(this.clear.inRange(spot, group).size(), this.clear.inRange(spot.subtract(drift), group).size());
            if (caught >= best.hits()) {
               return false;
            } else {
               BlockPos to = best.feet();
               if (drift.horizontalDistanceSqr() >= 1.0) {
                  BlockPos ahead = this.standableBy(level, BlockPos.containing(Vec3.atBottomCenterOf(to).add(drift)), group);
                  if (ahead != null) {
                     to = ahead;
                  }
               }

               if (to.distSqr(this.clear.goalPos) < 4.0) {
                  return false;
               } else {
                  double off = Math.sqrt(to.distSqr(this.clear.goalPos));
                  if (!Autopilot.goTo(to, this.nearEnough(Goal.MOB))) {
                     Logger.info("auto clear re-picks, no walk to where the group went, tick " + self.tickCount);
                     this.clear.enter(AutoClearModule$Phase.PICK);
                     return true;
                  } else {
                     PathPlan plan = Autopilot.arrived() ? null : Pathfinder.plan();
                     double straight = ClearGround.distanceTo(self, to);
                     if (plan == null
                        || plan.complete()
                           && !PlanShape.leaps(plan)
                           && PlanShape.hops(plan) <= 1
                           && !Autopilot.slowWalkerOnly(plan)
                           && !(plan.length() > Math.max(2.5 * straight, straight + 25.0))) {
                        this.clear.stats.follows++;
                        this.clear.walkFollows++;
                        Logger.info(
                           String.format(
                              Locale.ROOT,
                              "auto clear follows the group, tick %d, %d of %d mobs from %s, %.1f off the last spot, %.0f ticks ahead",
                              self.tickCount,
                              best.hits(),
                              group.size(),
                              to.toShortString(),
                              off,
                              lead
                           )
                        );
                        if (this.clear.goalPos.equals(this.clear.stridedFor)) {
                           this.clear.stridedFor = to;
                        }

                        this.clear.goalPos = to;
                        this.clear.lastSpot = to;
                        this.clear.spotTries = 0;
                        this.clear.plannedHits = best.hits();
                        this.bestDistance = straight;
                        this.progressTick = this.clear.phaseTicks;
                        this.lastWaypoint = Pathfinder.waypointIndex();
                        return false;
                     } else {
                        Autopilot.stop();
                        Logger.info("auto clear re-picks, the group went where the walk does not go, tick " + self.tickCount);
                        this.clear.enter(AutoClearModule$Phase.PICK);
                        return true;
                     }
                  }
               }
            }
         }
      }
   }

   private boolean groupInReach(ClientLevel level, LocalPlayer self) {
      double radius = this.clear.radius();

      for (int id : this.clear.walkGroup) {
         Entity mob = level.getEntity(id);
         if (MobTags.alive(mob) && !this.clear.skippedMobs.contains(id) && mob.position().distanceTo(self.position()) > radius) {
            return false;
         }
      }

      return true;
   }

   private BlockPos standableBy(ClientLevel level, BlockPos at, List<Entity> mobs) {
      BlockPos best = null;
      double nearest = Double.MAX_VALUE;

      for (int dy = -1; dy <= 1; dy++) {
         for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
               BlockPos feet = at.offset(dx, dy, dz);
               double d = feet.distSqr(at);
               if (d < nearest && ClearGround.standable(level, feet) && !ClearGround.inAMob(feet, mobs) && !this.clear.unreachable.contains(feet)) {
                  best = feet;
                  nearest = d;
               }
            }
         }
      }

      return best;
   }

   String giveUp(LocalPlayer self, String why) {
      Logger.info(
         "auto clear walk given up, tick "
            + self.tickCount
            + ", "
            + why
            + ", at "
            + self.blockPosition().toShortString()
            + ", plan"
            + Pathfinder.describePlan().replaceAll("\\R\\s*", " ")
      );
      if (this.clear.goalPos != null && Math.abs(this.clear.goalPos.getY() - self.getY()) > 4.0) {
         Autopilot.dumpFailure("auto clear: " + why);
      }

      Autopilot.markStuck();
      Autopilot.stop();
      this.walkGivenUpFor = this.clear.goalPos;
      return why;
   }

   void beginWarp(String why) {
      boolean walledOff = this.warpOutOfRoom || this.clear.goalPos != null && this.clear.goalPos.equals(this.walkGivenUpFor);
      this.warpOutOfRoom = false;
      CrossRoomRun.maxHops = this.clear.style.walks() ? 1 : 0;
      if (this.clear.style.visible && this.clear.strideTo == null && this.clear.goalPos != null) {
         List<Hop> hops = CrossRoomRun.preview(this.clear.goalRoom, this.clear.goal == Goal.ROOM ? null : this.clear.goalPos);
         if (this.clear.style.walks() && hops != null && !hops.isEmpty() && !this.clear.goalPos.equals(this.steppedFor) && this.stepFirst((Hop)hops.get(0))) {
            return;
         }

         LocalPlayer here = Minecraft.getInstance().player;
         Room standing = here == null ? null : ClearMap.roomOf(here.blockPosition());
         if (this.clear.style.walks()
            && this.clear.goal == Goal.MOB
            && hops != null
            && !hops.isEmpty()
            && here != null
            && this.walkFound
            && standing != null
            && standing.data().name().equals(this.clear.goalRoom)) {
            BlockPos lands = ((Hop)hops.get(0)).to().above();
            if (lands.getY() - this.clear.goalPos.getY() > 3
               && lands.getY() - here.getBlockY() > 3
               && Math.sqrt(lands.distSqr(this.clear.goalPos)) > ClearGround.distanceTo(here, this.clear.goalPos) - 3.0) {
               this.tripFailed(
                  String.format(Locale.ROOT, "%s, and its first warp lands %d over the goal and no nearer", why, lands.getY() - this.clear.goalPos.getY())
               );
               return;
            }
         }

         int end = hops == null ? 0 : hops.size();
         if (this.clear.goal == Goal.MOB && this.clear.arms != AutoClearModule$Weapon.TERMINATOR && end >= 2) {
            Hop lastHop = (Hop)hops.get(end - 1);
            if (Math.sqrt(lastHop.from().distSqr(lastHop.to())) <= 3.5 && Math.abs(lastHop.to().getY() - lastHop.from().getY()) <= 1) {
               end--;
               why = why + ", its last " + Math.round(Math.sqrt(lastHop.from().distSqr(lastHop.to()))) + " block hop left off";
            }
         }

         if (this.clear.style.walks() && end > 1) {
            why = why + ", the first 1 of " + end + " warps";
            end = 1;
         }

         if (this.clear.style.walks() && walledOff && hops != null && standing != null) {
            int out = 0;

            while (out < hops.size() && out < 3) {
               Room lands = ClearMap.roomOf(((Hop)hops.get(out)).to());
               out++;
               if (lands == null || !ClearMap.sameRoom(lands, standing)) {
                  break;
               }
            }

            if (out > end) {
               end = out;
               CrossRoomRun.maxHops = out;
               why = why + ", flown out of " + standing.data().name() + " in " + out;
            }
         }

         if (hops != null && end > 0 && end < hops.size()) {
            Hop last = (Hop)hops.get(end - 1);
            Room at = ClearMap.roomOf(last.to());
            this.clear.strideTo = last.to();
            this.clear.strideRoom = at == null ? this.clear.goalRoom : at.data().name();
         }
      }

      if (this.clear.style.visible) {
         PathfinderWarps.crouchAhead();
      }

      this.clear.sinceWarp = 0.0;
      LocalPlayer self = Minecraft.getInstance().player;
      this.warpFromDistance = self == null ? 0.0 : ClearGround.distanceTo(self, this.clear.goalPos);
      Logger.info(
         "auto clear warp, tick "
            + (self == null ? -1 : self.tickCount)
            + ", goal="
            + this.clear.goal
            + " room="
            + this.clear.goalRoom
            + " to="
            + this.clear.goalPos.toShortString()
            + " why="
            + why
      );
      if (!this.clear.style.visible && self != null) {
         float[] look = RotationUtils.look(self.getEyePosition(), Vec3.atCenterOf(this.clear.goalPos).add(0.0, 0.5, 0.0));
         RotationUtils.face(self, look[0], Mth.clamp(look[1], -10.0F, 25.0F));
      }

      this.clear.enter(AutoClearModule$Phase.SETTLE);
   }

   private boolean stepFirst(Hop first) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && self.level() instanceof ClientLevel level && first.to().getY() == first.from().getY()) {
         BlockPos onto = first.to().above();
         Vec3 there = Vec3.atBottomCenterOf(onto);
         double flat = Math.hypot(there.x - self.getX(), there.z - self.getZ());
         if (!(flat > 3.0) && ClearGround.walkBetween(level, self, self.position(), there) && Autopilot.goTo(onto, 0.4)) {
            this.steppedFor = this.clear.goalPos;
            this.clear.enter(AutoClearModule$Phase.STEP);
            Logger.info(String.format(Locale.ROOT, "auto clear steps %.1f blocks instead of a warp that short, tick %d", flat, self.tickCount));
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   void settle(LocalPlayer self) {
      Vec3 motion = self.getDeltaMovement();
      boolean still = self.getX() == self.xo && self.getY() == self.yo && self.getZ() == self.zo && motion.x * motion.x + motion.z * motion.z < 1.0E-5;
      if (still || self.onGround() || this.clear.phaseTicks >= 10) {
         if (this.clear.strideTo == null) {
            this.clear.warpTried = true;
            this.clear.lastWarpTarget = this.clear.goalPos;
         }

         this.clear.warpResult = null;
         this.clear.enter(AutoClearModule$Phase.WARP);
         String room = this.clear.strideTo != null ? this.clear.strideRoom : this.clear.goalRoom;
         if (room == null) {
            Room at = ClearMap.roomOf(this.clear.goalPos);
            room = at == null ? null : at.data().name();
         }

         if (room == null) {
            this.tripFailed("no room to warp to");
         } else if (this.clear.directHop != null) {
            if (!PathfinderWarps.send(List.of(this.clear.directHop), failure -> this.clear.warpResult = failure == null ? "" : failure)) {
               this.clear.directHop = null;
               this.tripFailed("warp refused: a chain is already running");
            } else {
               this.clear.startedWarp = true;
               this.clear.stats.warps++;
            }
         } else {
            BlockPos endAt = this.clear.strideTo != null ? this.clear.strideTo : (this.clear.goal == Goal.ROOM ? null : this.clear.goalPos);
            Runnable done = () -> {
               String failure = CrossRoomRun.failure();
               this.clear.warpResult = failure == null ? "" : failure;
            };
            this.clear.ownTrip = done;
            String refused = CrossRoomRun.start(room, endAt, done);
            if (refused != null) {
               if (refused.startsWith("already in")) {
                  this.clear.warpResult = "";
               } else {
                  this.tripFailed("warp refused: " + refused);
               }
            } else {
               this.clear.startedWarp = true;
               this.clear.stats.warps++;
            }
         }
      }
   }

   void warp() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (this.clear.goal == Goal.MOB && this.clear.strideTo == null && self != null && PathfinderWarps.headFree() && !Autopilot.active()) {
         Integer slot = Hotbar.slotOfId(self, this.clear.weaponId());
         if (slot != null && self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
            this.clear.swapTick = this.clear.clicker.tick();
         }

         if (this.clear.style.visible
            && this.clear.arms == AutoClearModule$Weapon.TERMINATOR
            && this.clear.plannedAim != null
            && MobTags.alive(this.clear.plannedAim)) {
            float[] look = RotationUtils.look(
               Vec3.atBottomCenterOf(this.clear.goalPos).add(0.0, self.getEyeHeight(), 0.0), this.clear.plannedAim.getBoundingBox().getCenter()
            );
            this.clear.flick(self, look[0], look[1]);
         }
      }

      String result = this.clear.warpResult;
      if (result == null
         && this.clear.goal == Goal.MOB
         && this.clear.strideTo == null
         && this.clear.startedWarp
         && self != null
         && !PathfinderWarps.busy()
         && self.blockPosition().equals(this.clear.goalPos)) {
         CrossRoomRun.cancel();
         result = "";
      }

      if (result != null) {
         this.clear.warpResult = null;
         this.clear.directHop = null;
         PathfinderWarps.releaseCrouch();
         if (!result.isEmpty()) {
            this.tripFailed("the warp ended: " + result);
         } else {
            this.worked(Minecraft.getInstance().player);
            if (self != null && this.clear.goalPos != null && ClearGround.distanceTo(self, this.clear.goalPos) < this.warpFromDistance - 8.0) {
               this.clear.lastWarpTarget = null;
            }

            if (this.clear.strideTo != null) {
               this.clear.strideTo = null;
               ClientLevel level = Minecraft.getInstance().level;
               if (this.clear.goal == Goal.MOB
                  && this.clear.goalPos != null
                  && this.clear.strikeRoom != null
                  && level != null
                  && self != null
                  && !this.clear.liveMobs(level, this.clear.strikeRoom).isEmpty()
                  && !self.blockPosition().equals(this.clear.goalPos)
                  && ClearGround.distanceTo(self, this.clear.goalPos) < this.warpFromDistance - 2.0
                  && ClearGround.distanceTo(self, this.clear.goalPos) > 4.5) {
                  this.travel(self, this.clear.goal, this.clear.goalPos, this.clear.goalRoom, this.clear.crossRoom);
               } else {
                  this.clear.enter(AutoClearModule$Phase.PICK);
               }
            } else {
               if (this.clear.goal == Goal.DOOR && this.clear.door != null) {
                  this.clear.openDoor(Minecraft.getInstance().player, this.clear.door);
               } else {
                  this.clear.enter(AutoClearModule$Phase.PICK);
               }
            }
         }
      } else {
         if ((this.clear.directHop != null ? !PathfinderWarps.holdsHands() : !CrossRoomRun.running()) && this.clear.phaseTicks > 2) {
            this.clear.outcome = "the warp was cancelled";
            this.clear.setEnabled(false);
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   void tripFailed(String why) {
      if (this.clear.goal == Goal.ROOM && this.clear.goalRoom == null && Minecraft.getInstance().player != null) {
         this.clear.walkOutFailedAt = Minecraft.getInstance().player.blockPosition();
      }

      if (this.clear.directHop != null && PathfinderWarps.holdsHands()) {
         PathfinderWarps.cancel();
      }

      if (CrossRoomRun.runs(this.clear.ownTrip)) {
         CrossRoomRun.cancel();
      }

      PathfinderWarps.releaseCrouch();
      this.clear.strideTo = null;
      this.clear.directHop = null;
      Logger.warn("auto clear trip failed, goal=" + this.clear.goal + " room=" + this.clear.goalRoom + " why=" + why);
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null || !this.stuckHere(self)) {
         boolean placeFailing = self != null && this.clear.failedHere >= 2;
         if (!placeFailing || this.clear.goal != Goal.ROOM && this.clear.goal != Goal.DOOR) {
            if (this.clear.goal != null) {
               switch (1.$SwitchMap$com$notmeower$client$impl$modules$dungeons$AutoClearModule$Goal[this.clear.goal.ordinal()]) {
                  case 1:
                     if (this.clear.goalPos != null) {
                        this.clear.unreachable.add(this.clear.goalPos);
                     }
                     break;
                  case 2:
                     if (this.clear.goalRoom != null
                        && this.clear.clicker.tick() - this.clear.startedAt > 60L
                        && (Integer)this.clear.roomFails.merge(this.clear.goalRoom, 1, Integer::sum) >= 2) {
                        this.clear.roomBook.givenUp.add(this.clear.goalRoom);
                        Logger.warn("auto clear gives up on " + this.clear.goalRoom + " after 2 failed trips there");
                     }
                     break;
                  case 3:
                     if (this.clear.sweepCell != null && this.clear.goalRoom != null) {
                        ((Set)this.clear.roomBook.swept.computeIfAbsent(this.clear.goalRoom, room -> new HashSet())).add(this.clear.sweepCell.asLong());
                     }
                     break;
                  case 4:
                     if (this.clear.door != null
                        && (Integer)this.clear.doorFails.merge(ClearPlan.doorKey(this.clear.door.doorCell(), this.clear.door.doorSide()), 1, Integer::sum) >= 2
                        )
                      {
                        this.clear.failedDoors.add(ClearPlan.doorKey(this.clear.door.doorCell(), this.clear.door.doorSide()));
                     }
                     break;
                  case 5:
                     this.clear.failedKeys.add(this.clear.keyId);
               }
            }

            this.clear.enter(AutoClearModule$Phase.PICK);
         } else {
            Logger.warn(
               "auto clear trip failed again from "
                  + self.blockPosition().toShortString()
                  + ", not counted against "
                  + (this.clear.goal == Goal.ROOM ? this.clear.goalRoom : "the door")
            );
            this.placeHold = 5;
            this.clear.enter(AutoClearModule$Phase.PICK);
         }
      }
   }

   private void worked(LocalPlayer self) {
      if (self != null) {
         this.clear.lastGood = self.blockPosition();
      }

      this.clear.failedHere = 0;
      this.clear.failedFrom = null;
      this.clear.failedRoom = null;
   }

   private boolean stuckHere(LocalPlayer self) {
      BlockPos standing = self.blockPosition();
      Room under = DungeonScanner.current();
      String underName = under != null && under.data().type() == RoomType.PUZZLE ? under.data().name() : null;
      if (!ClearGround.samePlace(standing, this.clear.failedFrom) && (underName == null || !underName.equals(this.clear.failedRoom))) {
         this.clear.failedFrom = standing;
         this.clear.failedHere = 0;
      }

      this.clear.failedRoom = underName;
      if (++this.clear.failedHere < 3) {
         return false;
      } else {
         if (this.clear.walkedBackFrom.add(this.clear.failedFrom) && this.clear.lastGood != null && !ClearGround.samePlace(this.clear.lastGood, standing)) {
            PathfinderModule.I.applyConfig();
            if (Autopilot.goTo(this.clear.lastGood)) {
               Logger.warn(
                  "auto clear walking back to "
                     + this.clear.lastGood.toShortString()
                     + " after "
                     + this.clear.failedHere
                     + " trips failed from "
                     + standing.toShortString()
               );
               this.clear.goal = Goal.MOB;
               this.clear.goalPos = this.clear.lastGood;
               this.clear.plannedHits = Integer.MAX_VALUE;
               this.clear.plannedAim = null;
               this.clear.warpTried = true;
               this.clear.failedHere = 0;
               this.bestDistance = ClearGround.distanceTo(self, this.clear.lastGood);
               this.progressTick = 0;
               this.lastWaypoint = Pathfinder.waypointIndex();
               this.clear.stats.walks++;
               this.clear.enter(AutoClearModule$Phase.WALK);
               return true;
            }
         }

         if (this.clear.goal != Goal.MOB) {
            this.clear.failedHere = 0;
            return false;
         } else {
            Room room = this.clear.strikeRoom;
            if (room != null) {
               ClientLevel level = Minecraft.getInstance().level;
               this.giveUp(room, level == null ? List.of() : this.clear.liveMobs(level, room));
            } else if (this.clear.goalPos != null) {
               this.clear.unreachable.add(this.clear.goalPos);
               this.clear.enter(AutoClearModule$Phase.PICK);
            }

            this.clear.failedHere = 0;
            return true;
         }
      }
   }

   void follow(LocalPlayer self, float yaw, float pitch) {
      if (!this.clear.style.visible) {
         RotationUtils.face(self, yaw, pitch);
      } else {
         HumanAim.release();
         this.clear.flick(self, yaw, pitch);
      }
   }
}
