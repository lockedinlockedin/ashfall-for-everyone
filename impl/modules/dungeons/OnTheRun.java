package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.WarpRoute;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Goal;
import com.notmeower.client.impl.modules.dungeons.OnTheRun.Due;
import com.notmeower.client.impl.modules.dungeons.OnTheRun.Gap;
import com.notmeower.client.impl.modules.dungeons.OnTheRun.TransmitPlan;
import com.notmeower.client.impl.modules.settings.PracticeRoomModule;
import com.notmeower.client.impl.utils.ArrowAim;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.InstantTransmission;
import com.notmeower.client.impl.utils.Mana;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.pathfind.PathPlan;
import com.notmeower.client.pathfind.Pathfinder;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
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
final class OnTheRun {
   private final AutoClearModule clear;
   private boolean etherwarpOut;
   final List<Vec3[]> deadGaps = new ArrayList();
   private static final double DEAD_GAP_SHORT = 2.5;
   private float gapYaw;
   private float gapPitch;
   private Vec3 gapLanding;
   private BlockPos gapFor;
   private BlockPos gapRefused;
   private boolean gapSent;
   private boolean gapAir;
   private static final double AIR_STEP_OVER = 3.0;
   private static final double AIR_STEP_SLACK = 0.3;
   private int gapTick;
   private int gapPressTick;
   private static final float[] GAP_TURNS = new float[]{0.0F, -8.0F, 8.0F, -16.0F, 16.0F, -24.0F, 24.0F, -32.0F, 32.0F, -40.0F, 40.0F, -50.0F, 50.0F};
   static final double GAP_MIN = 3.0;
   private static final double GAP_DONE = 4.0;
   private static final int GAP_DEPTH = 5;
   private static final int GAP_BEAM = 3;
   private static final float[] GAP_DEEP_PITCHES = new float[]{0.0F, 6.0F, 11.0F, 18.0F, 27.0F};
   private static final double GAP_STEP_TICKS = 5.0;
   static final double GAP_DETOUR = 1.4;
   private static final int GAP_AIM_TICKS = 10;
   private static final int GAP_MISSES = 3;
   private int gapMisses;
   private static final double SPAM_SHARE = 0.4;
   private boolean transmitEnds;
   private static final double TRANSMIT_END_LEFT = 2.0;
   private int legitPressGap = 3;
   boolean legitTurnIn;
   int turnInLeft;
   private static final float TURN_IN_WITHIN = 18.0F;
   private static final float TURN_IN_AGAIN = 50.0F;
   static final int TURN_IN_TICKS = 8;
   int reactTicks;
   BlockPos driftTo;
   Vec3 driftFrom;
   private Vec3 driftLast = Vec3.ZERO;
   long driftFailed = -4611686018427387904L;
   private boolean driftRetried;
   private int driftSide = 1;
   private static final double ORBIT_MIN = 2.5;
   private static final double ORBIT_MAX = 4.0;
   private static final double DRIFT_TURN_ROUND = 0.15;
   private static final int ORBIT_KEEP = 3;
   private static final int DRIFT_PAUSE_MIN = 2;
   private static final int DRIFT_PAUSE_MAX = 5;
   private static final int STRAFE_PAUSE_MIN = 0;
   private static final int STRAFE_PAUSE_MAX = 1;
   int orbitLegs;
   private int driftPauseLeft = -1;
   private static final double DRIFT_THERE = 0.9;
   private static final double DRIFT_TELEPORTED = 2.5;
   private static final int DRIFT_REPLAN = 5;
   private static final double DRIFT_DETOUR = 2.0;
   private static final double THROUGH_MIN = 4.0;
   private static final double THROUGH_MAX = 6.5;
   private static final double THROUGH_OFF_MIN = 10.0;
   private static final double THROUGH_OFF_MAX = 30.0;
   static final double SLIDE_GRIP = 0.546;
   long lastLoose = -4611686018427387904L;
   private static final int LEGIT_NO_SHOT_TICKS = 14;
   private static final int NOTHING_LEFT_TICKS = 2;
   private int nothingLeftTicks;
   boolean tankStrafe;
   long tankFrom;
   final int[] runRefusals = new int[6];
   final int[] noShotWhy = new int[5];
   static final int TANK_NO_SHOT_TICKS = 12;
   boolean standToShoot;
   private static final int BURST_MAX = 4;
   private static final int BURST_GAP_MIN = 2;
   private static final int BURST_GAP_MAX = 4;
   private static final double BURST_USUAL = 0.5;
   private static final double BURST_ON_FLOOR = 0.05;
   private static final int BURST_MANA = 50;
   private final ArrayDeque<TransmitPlan> burst = new ArrayDeque();
   private int burstOut;
   private int burstPressed;
   private long burstNext;
   private final ArrayDeque<Due> landingsDue = new ArrayDeque();
   private static final float[] BURST_TURNS = new float[]{0.0F, -6.0F, 6.0F, -12.0F, 12.0F, -20.0F, 20.0F};
   private static final float[] BURST_PITCH_STEPS = new float[]{0.0F, 4.0F, -4.0F, 9.0F};
   private static final int BURST_AIM_TICKS = 4;
   BlockPos detourGoal;
   private int detourTick;
   private static final int DETOUR_KEEP_TICKS = 100;
   private double transmitHopAlong = -1.0;
   private static final double TRANSMIT_LIP_GAIN = 1.0;
   private static final double GAP_FLOOR_DEPTH = 5.0;
   private String transmitReachSource = "";
   private int transmitReachAt = -1073741824;
   private static final int TRANSMIT_REACH_EVERY = 100;
   double runUnderPress;
   OnTheRun.Transmit transmit = OnTheRun.Transmit.NONE;
   private float transmitYaw;
   private float transmitPitch;
   private Vec3 transmitLanding;
   private double transmitGain;
   private Vec3 transmitFrom;
   private float pressedYaw;
   private float pressedPitch;
   static final String BLOCKS_IN_THE_WAY = "There are blocks in the way!";
   int blockedHeardAt = -1073741824;
   private static final int BLOCKED_SETTLE = 2;
   private int transmitTick;
   long transmitNext = Long.MIN_VALUE;
   Vec3 legitFrom;
   private double legitRun;
   int transmitMisses;
   Vec3 travelLast;
   double tickMoved;
   int transmitPressedAt = -1073741824;
   private int transmitLandedTick = -1073741824;
   final int[] transmitRefused;
   private static final int REFUSED_LEFT = 0;
   private static final int REFUSED_ROOM = 1;
   private static final int REFUSED_FLOOR = 2;
   private static final int REFUSED_DROP = 3;
   private static final int REFUSED_GAIN = 4;
   private static final int REFUSED_OFF = 5;
   private static final int REFUSED_HEIGHT = 6;
   private static final int REFUSED_WALL = 7;
   private static final int REFUSED_FIT = 8;
   private static final int REFUSED_MOB = 9;
   private static final String[] REFUSED_NAMES = new String[]{"left", "room", "floor", "drop", "gain", "off", "height", "wall", "fit", "mob"};
   double transmitBlocks;
   private static final double TRANSMIT_FALLBACK = 8.0;
   private static final double STANDING_EYE = 1.62;
   private static final double TRANSMIT_MIN_GAIN = 3.5;
   private static final double TRANSMIT_MIN_LEFT = 4.0;
   private static final double TRANSMIT_OFF_ROUTE = 3.0;
   static final double TRANSMIT_SLACK = 1.5;
   static final float TRANSMIT_TOLERANCE = 5.0F;
   private static final int TRANSMIT_AIM_TICKS = 8;
   static final int TRANSMIT_WAIT = 12;
   private static final int TRANSMIT_GAP_MIN = 2;
   private static final int TRANSMIT_GAP_MAX = 5;
   private static final int TRANSMIT_SETTLE = 0;
   private static final int LEGIT_GAP_MIN = 2;
   private static final int LEGIT_GAP_MAX = 3;
   private static final int LEGIT_PRESS_MIN = 3;
   private static final int LEGIT_PRESS_MAX = 4;
   static final int LEGIT_SHOT_LAG = 1;
   private static final int LEGIT_REACT_MIN = 2;
   private static final int LEGIT_REACT_MAX = 5;
   private static final double LEGIT_RUN_MIN = 0.15;
   private static final double LEGIT_RUN_MAX = 0.27;
   private static final double LEGIT_MIN_GAIN = 4.5;
   private static final int LEGIT_SETTLE = 1;
   private static final double TRANSMIT_PAST = 1.0;
   private static final double TRANSMIT_PAST_STRIKE = 4.5;
   private static final int TRANSMIT_MISSES = 3;
   private static final double TRANSMIT_AS_IT_IS = 2.0;
   private static final double TRANSMIT_MAX_DROP = 2.0;
   static final double TRANSMIT_FLOOR_DROP = 0.6;
   static final double TELEPORTED = 2.5;
   private static final float[] TRANSMIT_TURNS = new float[]{0.0F, -6.0F, 6.0F, -12.0F, 12.0F, -20.0F, 20.0F, -30.0F, 30.0F};
   private static final double SHORTCUT_REACHES = 2.0;
   private static final double SHORTCUT_BEND = 1.3;
   private static final float[] SHORTCUT_TURNS = new float[]{0.0F, -8.0F, 8.0F, -16.0F, 16.0F};
   private static final float[] TRANSMIT_PITCHES = new float[]{0.0F, 3.0F, 6.0F, 9.0F, 11.0F, 13.0F, 15.0F, 18.0F, 22.0F, 27.0F, 32.0F, -5.0F, -10.0F};
   private static final float[] TRANSMIT_DOWN_PITCHES = new float[]{40.0F, 50.0F, 62.0F, 75.0F, 84.0F, 90.0F};
   private static final float[] TRANSMIT_UP_PITCHES = new float[]{-18.0F, -26.0F, -34.0F};
   private static final double STEEP_DROP = 3.0;
   private static final double LEDGE_RISE = 2.0;
   int moveStrikeLogged;

   OnTheRun(AutoClearModule clear) {
      this.transmitRefused = new int[REFUSED_NAMES.length];
      this.moveStrikeLogged = -1073741824;
      this.clear = clear;
   }

   void reset() {
      this.detourGoal = null;
      this.transmitPressedAt = -1073741824;
      this.blockedHeardAt = -1073741824;
      this.standToShoot = false;
      this.orbitLegs = 0;
      this.lastLoose = -4611686018427387904L;
      this.driftTo = null;
      this.driftFrom = null;
      this.driftFailed = -4611686018427387904L;
      this.deadGaps.clear();
      this.transmit = OnTheRun.Transmit.NONE;
      this.transmitMisses = 0;
      this.transmitNext = Long.MIN_VALUE;
      this.runUnderPress = 0.0;
      this.travelLast = null;
   }

   void transmitOnTheWay(LocalPlayer self, ClientLevel level) {
      Integer slot = this.clear.style.walks() && Autopilot.active() && "speed".equals(Autopilot.walkerStyle()) ? transmitSlot(self) : null;
      if (slot == null) {
         this.transmit = OnTheRun.Transmit.NONE;
      } else {
         if (this.transmitBlocks <= 0.0 || self.tickCount - this.transmitReachAt >= 100 || self.tickCount < this.transmitReachAt) {
            this.transmitBlocks = this.transmitReach(self, slot);
            this.transmitReachAt = self.tickCount;
         }

         switch (this.transmit) {
            case NONE:
               if (this.clear.engagement.walkGround
                  || this.clear.engagement.arriveLook
                  || this.transmitMisses >= 3
                  || this.clear.phaseTicks < (this.clear.style == AutoClearModule$Type.LEGIT ? 1 : 0)
                  || self.isShiftKeyDown()
                  || ClearGround.airborne(level, self)) {
                  return;
               }

               if (this.clear.arms == AutoClearModule$Weapon.TERMINATOR
                  && this.clear.runShot != null
                  && this.clear.runShot.target().distanceTo(self) < this.transmitBlocks) {
                  return;
               }

               this.lineUp(self, level, slot);
               break;
            case AIMING:
               if (this.clear.phaseTicks - this.transmitTick > 8) {
                  this.transmit = OnTheRun.Transmit.NONE;
                  return;
               }

               boolean pressable = self.getInventory().getSelectedSlot() == slot
                  && this.clear.clicker.tick() > this.clear.swapTick
                  && this.clear.clicker.holding()
                  && this.handReady(self)
                  && !self.isShiftKeyDown()
                  && !this.clear.groundHead;
               if (pressable && ClearGround.headStill(self)) {
                  TransmitPlan asItIs = this.transmission(self, level, self.getYRot(), self.getXRot());
                  if (asItIs != null
                     && asItIs.gain() >= this.transmitGain - 2.0
                     && (ClearGround.dropOf(level, asItIs) <= 0.6 || ClearGround.inTheAir(level, this.transmitLanding))) {
                     this.transmitLanding = asItIs.landing();
                     this.pressTransmission(self, level);
                     return;
                  }
               }

               TransmitPlan plan = this.transmission(self, level, this.transmitYaw, this.transmitPitch);
               if (plan == null) {
                  plan = this.bestTransmission(self, level);
               }

               if (plan == null) {
                  this.transmit = OnTheRun.Transmit.NONE;
                  return;
               }

               this.transmitYaw = plan.yaw();
               this.transmitPitch = plan.pitch();
               this.transmitLanding = plan.landing();
               this.transmitGain = plan.gain();
               this.transmitEnds = plan.ends();
               if (this.transmitEnds && this.spams()) {
                  this.transmitNext = Math.min(this.transmitNext, this.clear.clicker.tick());
               }

               boolean aimed = this.clear.aimAt(self, this.transmitYaw, this.transmitPitch, 5.0F);
               if (self.getInventory().getSelectedSlot() != slot) {
                  self.getInventory().setSelectedSlot(slot);
                  this.clear.swapTick = this.clear.clicker.tick();
                  return;
               }

               if (this.clear.clicker.tick() <= this.clear.swapTick || self.isShiftKeyDown()) {
                  return;
               }

               if (aimed && this.handReady(self) && !this.clear.groundHead) {
                  Vec3 real = InstantTransmission.landing(level, self.position(), 1.62, self.getYRot(), self.getXRot(), this.transmitBlocks);
                  if (real == null) {
                     this.clear.flick(self, this.transmitYaw, this.transmitPitch);
                     return;
                  }

                  if (!ClearGround.landsAsPlanned(level, self, real, this.transmitLanding)) {
                     this.clear.flick(self, this.transmitYaw, this.transmitPitch);
                     return;
                  }

                  if (real.distanceTo(this.transmitLanding) > 1.5) {
                     TransmitPlan asItIs = this.transmission(self, level, self.getYRot(), self.getXRot());
                     if (asItIs == null || asItIs.landing().distanceTo(real) > 0.001) {
                        this.clear.flick(self, this.transmitYaw, this.transmitPitch);
                        return;
                     }

                     this.transmitLanding = real;
                  }

                  this.pressTransmission(self, level);
                  break;
               }

               if (!this.clear.clicker.holding()) {
                  this.clear.clicker.click("the aspect of the void");
               }

               return;
            case SENT:
               if (this.transmitLandedTick == self.tickCount) {
                  this.transmitMisses = 0;
                  this.transmitTick = this.clear.phaseTicks;
                  if (this.burstOut <= 1 && this.burst.isEmpty()) {
                     this.burstOut = 0;
                     this.landedLast(self, level, slot);
                  } else {
                     this.burstOut = Math.max(0, this.burstOut - 1);
                  }
               } else if (this.clear.phaseTicks - this.transmitTick > 12) {
                  this.transmitMisses++;
                  this.deadGap(this.transmitFrom, this.transmitLanding);
                  this.transmit = OnTheRun.Transmit.NONE;
                  this.transmitNext = this.clear.clicker.tick() + this.transmitGap();
                  this.transmitPressedAt = -1073741824;
                  this.dropBurst();
                  Logger.info("auto clear transmission went nowhere, tick " + self.tickCount + ", " + this.transmitMisses + " in a row");
               }

               if (this.transmit == OnTheRun.Transmit.SENT && !this.burst.isEmpty()) {
                  if (this.clear.clicker.tick() >= this.burstNext) {
                     this.pressFollowUp(self, level, slot);
                  } else if (!this.clear.clicker.pressing() && this.clear.runShot == null && !this.clear.groundHead) {
                     TransmitPlan next = (TransmitPlan)this.burst.peek();
                     this.clear.aimAt(self, next.yaw(), next.pitch(), 5.0F);
                  }
               }
               break;
            case FALLING:
               Vec3 fallFloor = this.transmitLanding == null ? null : ClearGround.floorUnder(level, this.transmitLanding);
               int fallWait = 12 + (fallFloor == null ? 0 : ClearGround.fallTicks(this.transmitLanding.y - fallFloor.y));
               if (!ClearGround.airborne(level, self) || this.clear.phaseTicks - this.transmitTick > fallWait) {
                  this.transmit = OnTheRun.Transmit.NONE;
                  this.walkOnFromHere(self);
               }
         }
      }
   }

   boolean beginGap(LocalPlayer self, ClientLevel level, BlockPos goalAt, String why, boolean thenWarp) {
      return this.beginGap(self, level, goalAt, why, thenWarp, Double.MAX_VALUE);
   }

   boolean beginGap(LocalPlayer self, ClientLevel level, BlockPos goalAt, String why, boolean thenWarp, double withinTicks) {
      if (goalAt != null && !goalAt.equals(this.gapRefused) && this.clear.goal != Goal.DOOR && this.clear.goal != Goal.KEY) {
         double reach = this.transmitBlocks > 0.0 ? this.transmitBlocks : 8.0;
         Vec3 feet = self.position();
         Vec3 target = Vec3.atBottomCenterOf(goalAt);
         int[] count = new int[1];
         long started = System.nanoTime();
         Gap best = this.gapRoute(self, level, feet, target, reach, thenWarp ? goalAt : null, false, count);
         if (best == null) {
            best = this.gapRoute(self, level, feet, target, reach, thenWarp ? goalAt : null, true, count);
         }

         double millis = (System.nanoTime() - started) / 1000000.0;
         if (best == null) {
            if (withinTicks == Double.MAX_VALUE) {
               Logger.info(
                  String.format(
                     Locale.ROOT, "auto clear has no transmission across%s, tick %d, ms=%.1f (%s)", thenWarp ? " to a warp" : "", self.tickCount, millis, why
                  )
               );
            }

            return false;
         } else if (count[0] * 5.0 >= withinTicks) {
            return false;
         } else {
            Autopilot.stop();
            this.gapYaw = best.yaw();
            this.gapPitch = best.pitch();
            this.gapLanding = best.landing();
            this.gapAir = best.air();
            this.gapFor = goalAt;
            this.gapSent = false;
            this.gapMisses = 0;
            this.clear.enter(AutoClearModule$Phase.TRANSMIT);
            if (ClearGround.airborne(level, self) && !this.clear.clicker.pressing()) {
               this.clear.aimAt(self, this.gapYaw, this.gapPitch, 5.0F);
            }

            Logger.info(
               String.format(
                  Locale.ROOT,
                  "auto clear transmits across, tick %d, %.0f blocks nearer the goal (%s)%s, to %s, ms=%.1f",
                  self.tickCount,
                  Math.hypot(target.x - feet.x, target.z - feet.z) - best.left(),
                  why,
                  (count[0] > 1 ? ", the first of " + count[0] : "") + (best.air() ? ", in the air" : "") + (thenWarp ? ", then a warp" : ""),
                  BlockPos.containing(best.landing()).toShortString(),
                  millis
               )
            );
            return true;
         }
      } else {
         return false;
      }
   }

   private Gap gapRoute(LocalPlayer self, ClientLevel level, Vec3 feet, Vec3 target, double reach, BlockPos warpTo, boolean air, int[] count) {
      this.clear.searchesThisTick++;
      List<Gap> step = this.gaps(self, level, feet, target, reach, TRANSMIT_PITCHES, air);
      Gap done = this.ending(level, self, step, warpTo);
      if (done != null) {
         count[0] = 1;
         return done;
      } else {
         List<Gap[]> beam = new ArrayList();

         for (Gap gap : distinct(step)) {
            beam.add(new Gap[]{gap, gap});
         }

         for (int depth = 2; depth <= 5 && !beam.isEmpty(); depth++) {
            List<Gap[]> next = new ArrayList();

            for (Gap[] line : beam) {
               List<Gap> on = this.gaps(self, level, line[1].floor(), target, reach, GAP_DEEP_PITCHES, air && depth < 5);
               if (this.ending(level, self, on, depth < 5 ? warpTo : null) != null) {
                  count[0] = depth;
                  return line[0];
               }

               for (Gap gap : distinct(on)) {
                  next.add(new Gap[]{line[0], gap});
               }
            }

            next.sort(Comparator.comparingDouble(linex -> linex[1].left()));
            beam = next.subList(0, Math.min(3, next.size()));
         }

         return null;
      }
   }

   private Gap ending(ClientLevel level, LocalPlayer self, List<Gap> step, BlockPos warpTo) {
      for (Gap gap : step) {
         if (gap.ends()) {
            return gap;
         }
      }

      if (warpTo != null) {
         for (Gap gapx : distinct(step)) {
            if (!gapx.air() && this.warpInSight(level, self, gapx.floor(), warpTo)) {
               return gapx;
            }
         }
      }

      return null;
   }

   private boolean warpInSight(ClientLevel level, LocalPlayer self, Vec3 feet, BlockPos pos) {
      Room here = ClearMap.roomOf(BlockPos.containing(feet));
      Room there = ClearMap.roomOf(pos);
      if (here != null && there != null && (!WarpRoute.keepOutOfNoWarpRooms || !WarpRoute.noWarp(here) && !WarpRoute.noWarp(there))) {
         Vec3 eye = feet.add(0.0, 1.27, 0.0);
         Vec3 goal = Vec3.atBottomCenterOf(pos);
         BlockPos onto = pos.below();

         for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
               BlockPos landing = onto.offset(dx, 0, dz);
               Vec3 top = Vec3.atCenterOf(landing).add(0.0, 0.5, 0.0);
               if (!(feet.distanceTo(top) < 12.0)
                  && !(eye.distanceTo(top) > Etherwarps.range() - 1.0)
                  && !(top.distanceTo(goal) > 3.0)
                  && ClearGround.standable(level, landing.above())
                  && (landing.equals(onto) || ClearGround.walkBetween(level, self, top, goal))) {
                  BlockHitResult hit = level.clip(new ClipContext(eye, top.add(top.subtract(eye).normalize().scale(0.2)), Block.COLLIDER, Fluid.NONE, self));
                  if (hit.getType() == Type.BLOCK && hit.getBlockPos().equals(landing)) {
                     return true;
                  }
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static List<Gap> distinct(List<Gap> sorted) {
      List<Gap> out = new ArrayList();
      Set<BlockPos> seen = new HashSet();

      for (Gap gap : sorted) {
         if (out.size() >= 3) {
            break;
         }

         if (seen.add(BlockPos.containing(gap.floor()))) {
            out.add(gap);
         }
      }

      return out;
   }

   private void deadGap(Vec3 from, Vec3 landing) {
      if (from != null && landing != null) {
         this.deadGaps.add(new Vec3[]{from, landing});
      }
   }

   private boolean deadGapAt(Vec3 from, Vec3 landing) {
      for (Vec3[] dead : this.deadGaps) {
         if (dead[0].distanceToSqr(from) <= 4.0 && dead[1].distanceToSqr(landing) <= 2.25) {
            return true;
         }
      }

      return false;
   }

   private List<Gap> gaps(LocalPlayer self, ClientLevel level, Vec3 from, Vec3 target, double reach, float[] pitches, boolean air) {
      List<Gap> out = new ArrayList();
      double now = Math.hypot(target.x - from.x, target.z - from.z);
      float towards = (float)(Math.toDegrees(Math.atan2(target.z - from.z, target.x - from.x)) - 90.0);

      for (float turn : GAP_TURNS) {
         for (float pitch : pitches) {
            Vec3 landing = InstantTransmission.landing(level, from, 1.62, towards + turn, pitch, reach);
            if (landing == null || !this.deadGapAt(from, landing)) {
               Vec3 floor = landing == null ? null : ClearGround.floorUnder(level, landing, 5.0);
               if (air && landing != null && (floor == null || landing.y - floor.y > 3.0) && ClearGround.fits(level, self, landing)) {
                  double left = Math.hypot(target.x - landing.x, target.z - landing.z) + 0.5 * Math.abs(target.y - landing.y);
                  if (left <= now - 3.0) {
                     out.add(new Gap(towards + turn, pitch, landing, landing, left, false, true));
                  }
               } else if (floor != null
                  && ClearGround.fits(level, self, landing)
                  && ClearGround.fits(level, self, floor)
                  && level.getFluidState(BlockPos.containing(floor.x, floor.y + 0.1, floor.z)).isEmpty()
                  && (!(ClearGround.standDrop(level, landing, floor) > 0.6) || !(floor.y > from.y - 0.5))
                  && !(floor.y - target.y > 3.0)) {
                  double left = Math.hypot(target.x - floor.x, target.z - floor.z) + 0.5 * Math.abs(target.y - floor.y);
                  if (!(left > now - 3.0)) {
                     Room landed = ClearMap.roomOf(BlockPos.containing(floor));
                     if (landed == null || !this.clear.keptOut(landed) && (!WarpRoute.keepOutOfNoWarpRooms || !WarpRoute.noWarp(landed))) {
                        boolean ends = this.clear.goal == Goal.MOB
                           ? Math.hypot(target.x - floor.x, target.z - floor.z) <= 4.0 && Math.abs(target.y - floor.y) <= 2.0
                           : landed != null && landed.data().name().equals(this.clear.goalRoom);
                        out.add(new Gap(towards + turn, pitch, landing, floor, left, ends, false));
                     }
                  }
               }
            }
         }
      }

      out.sort(Comparator.comparingDouble(Gap::left));
      return out;
   }

   void gapTransmit(LocalPlayer self, ClientLevel level) {
      Integer slot = transmitSlot(self);
      if (slot == null) {
         this.clear.enter(AutoClearModule$Phase.PICK);
      } else if (this.gapSent) {
         if (this.transmitLandedTick >= this.gapPressTick) {
            boolean offFloor = !this.gapAir && self.tickCount == this.transmitLandedTick && ClearGround.airborne(level, self);
            if ((this.gapAir || offFloor) && this.gapFor != null && this.beginGap(self, level, this.gapFor, "on across from the air", false)) {
               return;
            }

            if (!this.gapAir
               && !offFloor
               && this.gapFor != null
               && !ClearGround.airborne(level, self)
               && ClearGround.distanceTo(self, this.gapFor) > 3.0
               && this.beginGap(self, level, this.gapFor, "on across", false)) {
               return;
            }

            if (this.gapAir || !ClearGround.airborne(level, self) || this.clear.phaseTicks - this.gapTick > 12) {
               this.clear.enter(AutoClearModule$Phase.PICK);
            }
         } else if (this.clear.phaseTicks - this.gapTick > 12 || this.blockedHeardAt >= this.gapPressTick && self.tickCount - this.blockedHeardAt >= 2) {
            this.gapRefused = this.gapFor;
            this.deadGap(this.transmitFrom, this.gapLanding);
            this.transmitPressedAt = -1073741824;
            Logger.info(
               "auto clear transmission across went nowhere, tick " + self.tickCount + (this.blockedHeardAt >= this.gapPressTick ? ", blocks in the way" : "")
            );
            this.clear.enter(AutoClearModule$Phase.PICK);
         }
      } else if (this.clear.phaseTicks <= 10 && this.gapMisses <= 3) {
         boolean aimed = this.clear.aimAt(self, this.gapYaw, this.gapPitch, 5.0F);
         if (self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
            this.clear.swapTick = this.clear.clicker.tick();
         } else if (this.clear.clicker.tick() > this.clear.swapTick && !self.isShiftKeyDown()) {
            if (aimed && ClearGround.headStill(self)) {
               Vec3 real = InstantTransmission.landing(
                  level, self.position(), 1.62, self.getYRot(), self.getXRot(), this.transmitBlocks > 0.0 ? this.transmitBlocks : 8.0
               );
               boolean asPlanned = real != null
                  && real.distanceTo(this.gapLanding) <= 1.5
                  && (
                     this.gapAir
                        ? ClearGround.fits(level, self, real) && Math.abs(real.y - this.gapLanding.y) <= 0.3
                        : ClearGround.landsAsPlanned(level, self, real, this.gapLanding)
                  );
               if (asPlanned
                  || !this.gapAir && real != null && this.gapFor != null && this.goodGapLanding(level, self, real, Vec3.atBottomCenterOf(this.gapFor))) {
                  if (this.clear.clicker.click("the aspect of the void")) {
                     this.gapSent = true;
                     this.gapTick = this.clear.phaseTicks;
                     this.gapPressTick = self.tickCount;
                     this.transmitFrom = self.position();
                     this.transmitLanding = asPlanned ? this.gapLanding : real;
                     this.transmitPressedAt = self.tickCount;
                     this.pressedYaw = self.getYRot();
                     this.pressedPitch = self.getXRot();
                  }
               } else {
                  this.gapMisses++;
                  this.clear.flick(self, this.gapYaw, this.gapPitch);
               }
            } else {
               if (!this.clear.clicker.holding()) {
                  this.clear.clicker.click("the aspect of the void");
               }
            }
         }
      } else {
         Logger.info(
            "auto clear lets a transmission across go, tick "
               + self.tickCount
               + ", "
               + (this.gapMisses > 3 ? this.gapMisses + " still ticks its landing off the plan" : this.clear.phaseTicks + " ticks aiming")
         );
         this.gapRefused = this.gapFor;
         this.clear.enter(AutoClearModule$Phase.PICK);
      }
   }

   private boolean goodGapLanding(ClientLevel level, LocalPlayer self, Vec3 landing, Vec3 target) {
      Vec3 floor = ClearGround.floorUnder(level, landing, 5.0);
      Vec3 feet = self.position();
      return floor != null
         && !ClearGround.inTheAir(level, landing)
         && ClearGround.fits(level, self, landing)
         && ClearGround.fits(level, self, floor)
         && level.getFluidState(BlockPos.containing(floor.x, floor.y + 0.1, floor.z)).isEmpty()
         && floor.y - target.y <= 3.0
         && Math.hypot(target.x - floor.x, target.z - floor.z) <= Math.hypot(target.x - feet.x, target.z - feet.z) - 3.0;
   }

   void lineUp(LocalPlayer self, ClientLevel level, int slot) {
      TransmitPlan plan = this.bestTransmission(self, level);
      if (plan != null) {
         this.transmit = OnTheRun.Transmit.AIMING;
         this.transmitTick = this.clear.phaseTicks;
         this.transmitYaw = plan.yaw();
         this.transmitPitch = plan.pitch();
         this.transmitLanding = plan.landing();
         this.transmitGain = plan.gain();
         this.transmitEnds = plan.ends();
         if (!this.clear.clicker.pressing() && this.clear.runShot == null && self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
            this.clear.swapTick = this.clear.clicker.tick();
         }

         if (!this.clear.clicker.holding()) {
            this.clear.clicker.click("the aspect of the void");
         }

         if (!this.clear.clicker.pressing() && this.clear.runShot == null) {
            this.clear.aimAt(self, this.transmitYaw, this.transmitPitch, 5.0F);
         }
      }
   }

   private int transmitGap() {
      int low = this.clear.style == AutoClearModule$Type.LEGIT ? 2 : 2;
      int high = this.clear.style == AutoClearModule$Type.LEGIT ? 3 : 5;
      return low + ThreadLocalRandom.current().nextInt(high - low + 1);
   }

   private boolean handReady(LocalPlayer self) {
      if (this.clear.clicker.tick() < this.transmitNext) {
         return false;
      } else {
         boolean longWay = this.clear.goalPos != null && ClearGround.distanceTo(self, this.clear.goalPos) > 15.0;
         return this.clear.style != AutoClearModule$Type.LEGIT
            || this.transmitEnds
            || this.legitFrom == null
            || longWay
            || Math.hypot(self.getX() - this.legitFrom.x, self.getZ() - this.legitFrom.z) >= this.legitRun;
      }
   }

   int pressEvery() {
      return this.clear.style == AutoClearModule$Type.LEGIT ? this.legitPressGap : 2;
   }

   void redrawLegitGap() {
      this.legitPressGap = 3 + ThreadLocalRandom.current().nextInt(2);
   }

   void reactNext() {
      this.reactTicks = this.clear.style != AutoClearModule$Type.LEGIT ? 0 : 2 + ThreadLocalRandom.current().nextInt(4);
   }

   void turnIn(LocalPlayer self) {
      List<Vec3> route = ClearGround.currentRoute();
      if (route != null && this.transmit == OnTheRun.Transmit.NONE && this.clear.runShot == null && !this.clear.engagement.prefiring) {
         double[] at = ClearGround.onRoute(route, self.position());
         Vec3 ahead = ClearGround.pointOnRoute(route, at[0] + 4.0);
         float yaw = (float)(Math.toDegrees(Math.atan2(ahead.z - self.getZ(), ahead.x - self.getX())) - 90.0);
         float pitch = Mth.clamp(self.getXRot(), -5.0F, 25.0F);
         double off = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), yaw, pitch);
         if (!this.legitTurnIn) {
            if (off <= 50.0) {
               return;
            }

            this.legitTurnIn = true;
            this.turnInLeft = 8;
         }

         if (!(off <= 18.0) && this.turnInLeft-- > 0) {
            this.clear.flick(self, yaw, pitch);
         } else {
            this.legitTurnIn = false;
         }
      } else {
         this.legitTurnIn = this.legitTurnIn && route == null && this.clear.phaseTicks <= 1;
      }
   }

   boolean keepsMoving(ClientLevel level, List<Entity> mobs) {
      if (this.clear.style == AutoClearModule$Type.LEGIT) {
         return true;
      } else if (this.clear.style == AutoClearModule$Type.SEMI_LEGIT && this.clear.arms == AutoClearModule$Weapon.TERMINATOR) {
         return true;
      } else if (this.clear.style == AutoClearModule$Type.SEMI_LEGIT && this.clear.arms != AutoClearModule$Weapon.TERMINATOR) {
         for (Entity mob : mobs) {
            if (MobTags.miniboss(level, mob)) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   void drift(LocalPlayer self, ClientLevel level, List<Entity> mobs, boolean sideways) {
      boolean on = this.keepsMoving(level, mobs) || this.tankStrafe;
      if (on && !mobs.isEmpty() && !ClearGround.airborne(level, self)) {
         Vec3 feet = self.position();
         boolean walked = this.driftTo != null && (!Autopilot.active() || Autopilot.arrived() || Vec3.atBottomCenterOf(this.driftTo).distanceTo(feet) < 0.9);
         boolean moved = this.driftTo != null && this.driftFrom != null && feet.distanceTo(this.driftLast) > 2.5;
         this.driftLast = feet;
         if ((this.driftTo == null || walked || moved) && (this.driftTo != null || this.clear.clicker.tick() - this.driftFailed >= 5L)) {
            if (walked && !moved) {
               if (this.driftPauseLeft < 0) {
                  this.driftPauseLeft = sideways ? ThreadLocalRandom.current().nextInt(0, 2) : ThreadLocalRandom.current().nextInt(2, 6);
               }

               if (this.driftPauseLeft-- > 0) {
                  return;
               }
            }

            this.driftPauseLeft = -1;
            Vec3 centre = Vec3.ZERO;

            for (Entity mob : mobs) {
               centre = centre.add(mob.position());
            }

            centre = centre.scale(1.0 / mobs.size());
            Vec3 to = new Vec3(centre.x - feet.x, 0.0, centre.z - feet.z);
            ThreadLocalRandom random = ThreadLocalRandom.current();
            if (to.lengthSqr() < 0.25) {
               Vec3 ahead = Vec3.directionFromRotation(0.0F, self.getYRot());
               feet = feet.add(ahead.x * 0.6, 0.0, ahead.z * 0.6);
               new Vec3(centre.x - feet.x, 0.0, centre.z - feet.z);
            }

            if (++this.orbitLegs > 3 && random.nextDouble() < 0.15) {
               this.driftSide = -this.driftSide;
               this.orbitLegs = 0;
            }

            double radius = sideways ? random.nextDouble(4.0, 6.5) : random.nextDouble(2.5, 4.0);
            double step = sideways
               ? Math.PI + Math.toRadians(random.nextDouble(10.0, 30.0)) * this.driftSide
               : Math.toRadians(80.0 + random.nextDouble(-15.0, 15.0)) * this.driftSide;
            double from = Math.atan2(feet.z - centre.z, feet.x - centre.x);
            Vec3 aim = new Vec3(centre.x + Math.cos(from + step) * radius, feet.y, centre.z + Math.sin(from + step) * radius);
            BlockPos block = ClearGround.standableAround(level, aim, mobs);
            this.clear.stats.driftLegs++;
            if (block != null && !block.equals(self.blockPosition()) && Autopilot.goToOnTheRun(block, 0.9) && "speed".equals(Autopilot.walkerStyle())) {
               PathPlan plan = Pathfinder.plan();
               double straight = Vec3.atBottomCenterOf(block).distanceTo(feet);
               if (plan != null && plan.length() > 2.0 * straight + 2.0) {
                  this.clear.stats.driftFails++;
                  Autopilot.stop();
                  this.endDrift(false);
                  this.driftFailed = this.clear.clicker.tick();
               } else {
                  this.driftTo = block;
                  this.driftFrom = feet;
                  this.driftRetried = false;
               }
            } else {
               this.clear.stats.driftFails++;
               if (Autopilot.active() && !"speed".equals(Autopilot.walkerStyle())) {
                  Autopilot.stop();
               }

               this.driftSide = -this.driftSide;
               this.endDrift(false);
               boolean retryNow = sideways && !this.driftRetried;
               this.driftRetried = retryNow;
               this.driftFailed = retryNow ? this.clear.clicker.tick() - 5L : this.clear.clicker.tick();
            }
         }
      } else {
         this.endDrift(false);
      }
   }

   void endDrift(boolean walking) {
      if (this.driftTo != null && !walking && Autopilot.active()) {
         Autopilot.stop();
      }

      this.driftTo = null;
      this.driftFrom = null;
   }

   void legitVolley(LocalPlayer self, ClientLevel level) {
      if (Minecraft.getInstance().screen == null) {
         if (this.clear.phaseTicks <= 1) {
            Arrays.fill(this.runRefusals, 0);
         }

         List<Entity> mobs = this.clear.terminator.mobsInReach(level, self);
         Set<Integer> skip = this.clear.terminator.notToShoot(level, self);
         List<Entity> clump = new ArrayList();
         if (this.clear.engagement.focusAlive(level)) {
            for (Entity mob : mobs) {
               if (this.clear.focus.contains(mob.getId())) {
                  clump.add(mob);
               }
            }
         }

         Vec3 from = ArrowAim.launchPoint(self);
         List<Entity> near = MobTags.openable(from, mobs);
         List<Entity> round = near.isEmpty() ? clump : near;
         if (!round.isEmpty()) {
            this.drift(self, level, round, true);
         }

         this.clear.terminator.volley(self, level);
         if (this.clear.phase == AutoClearModule$Phase.STRIKE) {
            if (this.clear.runShot == null
               && this.clear.nocked == null
               && !this.clear.focusWait
               && !this.clear.engagement.focusAlive(level)
               && !ShotMath.anyArrowShot(level, from, mobs, skip)) {
               if (++this.nothingLeftTicks >= 2) {
                  this.nothingLeftTicks = 0;
                  this.reactNext();
                  this.clear.enter(AutoClearModule$Phase.PICK);
                  return;
               }
            } else {
               this.nothingLeftTicks = 0;
            }

            if (this.clear.phaseTicks > 14 && this.clear.clicker.tick() - this.lastLoose > 14L) {
               Logger.info(
                  String.format(
                     Locale.ROOT,
                     "auto clear stands to shoot, no shot from the move in %d ticks, tick %d: none solved %d, beam %d, cooling %d, enough out %d, would miss %d, let go %d, %d mobs within 4 blocks",
                     14,
                     self.tickCount,
                     this.runRefusals[0],
                     this.runRefusals[1],
                     this.runRefusals[2],
                     this.runRefusals[3],
                     this.runRefusals[4],
                     this.runRefusals[5],
                     mobs.stream().filter(mobx -> mobx.distanceTo(self) <= 4.0).count()
                  )
               );
               Arrays.fill(this.runRefusals, 0);
               this.standToShoot = true;
               this.endDrift(false);
            }
         }
      }
   }

   Entity tankTarget(ClientLevel level, LocalPlayer self) {
      Entity only = null;

      for (Entity mob : MobTags.openable(ArrowAim.launchPoint(self), this.clear.terminator.mobsInReach(level, self))) {
         if (only != null) {
            return null;
         }

         only = mob;
      }

      if (!(only instanceof LivingEntity living)) {
         return null;
      } else {
         boolean tough = MobTags.miniboss(level, only)
            || (this.clear.arrowDamage > 0.0 ? living.getHealth() > this.clear.arrowDamage * 1.01F : this.clear.healthAt.containsKey(only.getId()));
         return tough ? only : null;
      }
   }

   private boolean spams() {
      return this.clear.style == AutoClearModule$Type.SEMI_LEGIT;
   }

   private void landedLast(LocalPlayer self, ClientLevel level, int slot) {
      this.transmitNext = this.clear.clicker.tick() + this.transmitGap();
      if (this.clear.style == AutoClearModule$Type.LEGIT) {
         this.legitFrom = self.position();
         this.legitRun = this.transmitBlocks * (0.15 + ThreadLocalRandom.current().nextDouble() * 0.12000000000000002);
      }

      if (!ClearGround.airborne(level, self)) {
         this.transmit = OnTheRun.Transmit.NONE;
         this.walkOnFromHere(self);
         if (this.clear.phase == AutoClearModule$Phase.WALK && Autopilot.active()) {
            this.lineUp(self, level, slot);
            if (this.spams() && this.transmit == OnTheRun.Transmit.AIMING && (this.transmitGain >= 0.4 * this.transmitBlocks || this.transmitEnds)) {
               this.transmitNext = this.clear.clicker.tick();
            }
         }
      } else {
         this.transmit = OnTheRun.Transmit.FALLING;
         this.transmitTick = this.clear.phaseTicks;
      }
   }

   private void pressTransmission(LocalPlayer self, ClientLevel level) {
      if (this.clear.clicker.click("the aspect of the void")) {
         this.transmit = OnTheRun.Transmit.SENT;
         this.transmitFrom = self.position();
         this.transmitTick = this.clear.phaseTicks;
         this.transmitPressedAt = self.tickCount;
         this.pressedYaw = self.getYRot();
         this.pressedPitch = self.getXRot();
         this.landingsDue.clear();
         this.landingsDue.add(new Due(this.transmitFrom, this.transmitLanding, this.pressedYaw, this.pressedPitch));
         this.burst.clear();
         this.burstOut = 1;
         this.burstPressed = 1;
         if (this.bursts(self)) {
            this.burstFrom(self, level, this.transmitLanding, this.pressedYaw, this.pressedPitch);
         }

         this.burstNext = this.clear.clicker.tick() + this.burstGap();
      }
   }

   private boolean bursts(LocalPlayer self) {
      return this.clear.style == AutoClearModule$Type.SEMI_LEGIT || this.clear.style == AutoClearModule$Type.LEGIT && this.longWay(self);
   }

   private boolean longWay(LocalPlayer self) {
      return this.clear.goalPos != null && ClearGround.distanceTo(self, this.clear.goalPos) > 15.0;
   }

   private int burstGap() {
      ThreadLocalRandom random = ThreadLocalRandom.current();
      return random.nextDouble() < 0.5 ? 3 : random.nextInt(2, 5);
   }

   private void burstFrom(LocalPlayer self, ClientLevel level, Vec3 feet, float yaw, float pitch) {
      List<Vec3> route = ClearGround.currentRoute();
      if (route != null && !this.transmitEnds) {
         List<BlockPos> cells = Pathfinder.plan().raw();
         double total = ClearGround.routeLength(route);
         Vec3 from = feet;
         String stopped = null;

         for (int i = 1; i < 4; i++) {
            Vec3 floor = ClearGround.floorUnder(level, from);
            if (floor == null || ClearGround.standDrop(level, from, floor) > 0.05) {
               stopped = "the landing before is off its floor";
               break;
            }

            double[] at = ClearGround.onRoute(route, from);
            if (at[1] > 3.0) {
               stopped = "the landing before is off the route";
               break;
            }

            int[] refusedBefore = (int[])this.transmitRefused.clone();
            TransmitPlan plan = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            double bestGain = Double.NEGATIVE_INFINITY;
            boolean inAir = false;

            for (float turn : BURST_TURNS) {
               for (float step : BURST_PITCH_STEPS) {
                  float tryPitch = Mth.clamp(pitch + step, -40.0F, 60.0F);
                  TransmitPlan tried = this.transmission(self, level, route, cells, from, at, total, yaw + turn, tryPitch);
                  if (tried != null) {
                     bestGain = Math.max(bestGain, tried.gain());
                     if (ClearGround.dropOf(level, tried) > 0.05) {
                        inAir = true;
                     } else {
                        double score = tried.gain() - 0.03 * Math.abs(turn) - 0.05 * Math.abs(step);
                        if (tried.gain() >= 0.4 * this.transmitBlocks && score > bestScore) {
                           bestScore = score;
                           plan = tried;
                        }
                     }
                  }
               }
            }

            if (plan == null) {
               int most = -1;

               for (int why = 0; why < this.transmitRefused.length; why++) {
                  if (this.transmitRefused[why] - refusedBefore[why] > most) {
                     most = this.transmitRefused[why] - refusedBefore[why];
                     stopped = "refused, mostly: " + REFUSED_NAMES[why];
                  }
               }

               if (bestGain > Double.NEGATIVE_INFINITY) {
                  stopped = inAir ? "lands in the air" : String.format(Locale.ROOT, "gains only %.1f", bestGain);
               }

               System.arraycopy(refusedBefore, 0, this.transmitRefused, 0, this.transmitRefused.length);
               break;
            }

            System.arraycopy(refusedBefore, 0, this.transmitRefused, 0, this.transmitRefused.length);
            this.burst.add(plan);
            if (plan.ends()) {
               break;
            }

            from = plan.landing();
            yaw = plan.yaw();
            pitch = plan.pitch();
         }

         if (!this.burst.isEmpty()) {
            this.clear.stats.bursts++;
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "auto clear plans a burst of %d, tick %d, to %s%s",
                  this.burst.size() + 1,
                  self.tickCount,
                  BlockPos.containing(((TransmitPlan)this.burst.peekLast()).landing()).toShortString(),
                  stopped == null ? "" : " (then " + stopped + ")"
               )
            );
         } else if (stopped != null) {
            Logger.info("auto clear has no burst from this press, tick " + self.tickCount + ": " + stopped);
         }
      }
   }

   private void pressFollowUp(LocalPlayer self, ClientLevel level, int slot) {
      TransmitPlan next = (TransmitPlan)this.burst.peek();
      Due last = (Due)this.landingsDue.peekLast();
      Vec3 castFrom = last == null ? self.position() : last.landing();
      String why = null;
      if (next == null || castFrom == null) {
         why = "nothing planned";
      } else if (self.isShiftKeyDown()) {
         why = "crouched";
      } else if (self.getInventory().getSelectedSlot() != slot) {
         why = "the Aspect of the Void is not in hand";
      } else if (this.clear.runShot == null && !this.clear.groundHead) {
         if (!this.clear.aimAt(self, next.yaw(), next.pitch(), 5.0F) || !ClearGround.headStill(self)) {
            if (this.clear.clicker.tick() - this.burstNext < 4L) {
               return;
            }

            why = "the camera did not get onto its heading";
         } else if (!Mana.affords(50 * (this.burstOut + 1))) {
            why = "the bar says " + Mana.current() + " mana";
         } else {
            Vec3 real = InstantTransmission.landing(level, castFrom, 1.62, self.getYRot(), self.getXRot(), this.transmitBlocks);
            if (real == null || real.distanceTo(next.landing()) > 1.5) {
               TransmitPlan asItIs = this.asItIsFrom(self, level, castFrom);
               if (asItIs != null) {
                  this.burst.poll();
                  this.burst.push(asItIs);
                  next = asItIs;
               } else {
                  if (this.clear.clicker.tick() - this.burstNext < 4L) {
                     this.clear.flick(self, next.yaw(), next.pitch());
                     return;
                  }

                  why = "the heading no longer lands it";
               }
            }
         }
      } else {
         why = "the head is spoken for";
      }

      if (why != null) {
         Logger.info("auto clear ends its burst at " + this.burstPressed + ", tick " + self.tickCount + ": " + why);
         this.dropBurst();
         if (this.burstOut == 0) {
            this.landedLast(self, level, slot);
         }
      } else {
         if (this.clear.clicker.click("the aspect of the void")) {
            this.burst.poll();
            this.burstOut++;
            this.burstPressed++;
            this.clear.stats.burstPresses++;
            this.transmitFrom = castFrom;
            this.transmitLanding = next.landing();
            this.transmitGain = next.gain();
            this.transmitEnds = next.ends();
            this.transmitTick = this.clear.phaseTicks;
            this.transmitPressedAt = self.tickCount;
            this.pressedYaw = self.getYRot();
            this.pressedPitch = self.getXRot();
            this.landingsDue.add(new Due(castFrom, next.landing(), this.pressedYaw, this.pressedPitch));
            this.burstNext = this.clear.clicker.tick() + this.burstGap();
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "auto clear bursts transmission %d, tick %d, to %s",
                  this.burstPressed,
                  self.tickCount,
                  BlockPos.containing(next.landing()).toShortString()
               )
            );
         }
      }
   }

   private TransmitPlan asItIsFrom(LocalPlayer self, ClientLevel level, Vec3 castFrom) {
      List<Vec3> route = ClearGround.currentRoute();
      if (route == null) {
         return null;
      } else {
         int[] refusedBefore = (int[])this.transmitRefused.clone();
         TransmitPlan plan = this.transmission(
            self,
            level,
            route,
            Pathfinder.plan().raw(),
            castFrom,
            ClearGround.onRoute(route, castFrom),
            ClearGround.routeLength(route),
            self.getYRot(),
            self.getXRot()
         );
         System.arraycopy(refusedBefore, 0, this.transmitRefused, 0, this.transmitRefused.length);
         return plan != null && plan.gain() >= 0.4 * this.transmitBlocks && ClearGround.dropOf(level, plan) <= 0.05 ? plan : null;
      }
   }

   boolean burstPending() {
      return this.transmit == OnTheRun.Transmit.SENT && !this.burst.isEmpty();
   }

   void dropBurst() {
      this.burst.clear();
   }

   private void walkOnFromHere(LocalPlayer self) {
      if (this.clear.goalPos != null && Autopilot.resumeOnTheRun(this.clear.goalPos, this.clear.travel.nearEnough(this.clear.goal))) {
         PathPlan plan = Pathfinder.plan();
         if (plan != null && PlanShape.hops(plan) > 0 && EtherwarpHandler.wandSlot(self) != null) {
            Logger.info("auto clear re-picks, the walk on from a landing would jump, tick " + self.tickCount);
            Autopilot.stop();
            this.clear.enter(AutoClearModule$Phase.PICK);
            return;
         }

         double straight = ClearGround.distanceTo(self, this.clear.goalPos);
         boolean roundKept = this.clear.goalPos.equals(this.detourGoal) && self.tickCount - this.detourTick <= 100;
         if (plan != null && (!plan.complete() || Autopilot.slowWalkerOnly(plan) || !roundKept && plan.length() > Math.max(2.5 * straight, straight + 25.0))) {
            this.detourGoal = this.clear.goalPos;
            this.detourTick = self.tickCount;
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "auto clear re-picks, the walk on from a landing is %s, tick %d",
                  !plan.complete()
                     ? "short of the goal"
                     : (Autopilot.slowWalkerOnly(plan) ? "the slow walker's" : Math.round(plan.length()) + " blocks round for " + Math.round(straight)),
                  self.tickCount
               )
            );
            Autopilot.stop();
            this.clear.enter(AutoClearModule$Phase.PICK);
            return;
         }

         this.clear.travel.bestDistance = ClearGround.distanceTo(self, this.clear.goalPos);
         this.clear.travel.progressTick = this.clear.phaseTicks;
         this.clear.travel.lastWaypoint = Pathfinder.waypointIndex();
         this.clear.travel.stallAnchor = null;
      }
   }

   private TransmitPlan bestTransmission(LocalPlayer self, ClientLevel level) {
      this.clear.searchesThisTick++;
      List<Vec3> route = ClearGround.currentRoute();
      if (route == null) {
         return null;
      } else {
         List<BlockPos> cells = Pathfinder.plan().raw();
         Vec3 feet = self.position();
         double[] at = ClearGround.onRoute(route, feet);
         double total = ClearGround.routeLength(route);
         this.transmitHopAlong = ClearGround.hopAlong(Pathfinder.plan(), at[0], this.transmitBlocks);
         Vec3 ahead = ClearGround.pointOnRoute(route, at[0] + Math.min(this.transmitBlocks, total - at[0]));
         float towards = (float)(Math.toDegrees(Math.atan2(ahead.z - feet.z, ahead.x - feet.x)) - 90.0);
         List<float[]> headings = new ArrayList();

         for (float turn : TRANSMIT_TURNS) {
            headings.add(new float[]{towards + turn, turn});
         }

         double far = Math.min(2.0 * this.transmitBlocks, total - at[0]);
         Vec3 beyond = ClearGround.pointOnRoute(route, at[0] + far);
         if (far > this.transmitBlocks && far >= 1.3 * Math.hypot(beyond.x - feet.x, beyond.z - feet.z)) {
            float across = (float)(Math.toDegrees(Math.atan2(beyond.z - feet.z, beyond.x - feet.x)) - 90.0);

            for (float turn : SHORTCUT_TURNS) {
               headings.add(new float[]{across + turn, turn});
            }
         }

         TransmitPlan best = null;
         TransmitPlan bestAir = null;
         double bestScore = Double.NEGATIVE_INFINITY;
         double bestAirScore = Double.NEGATIVE_INFINITY;
         double low = feet.y;
         double high = feet.y;

         for (double along = at[0]; along <= Math.min(total, at[0] + 1.5 * this.transmitBlocks); along++) {
            double y = ClearGround.pointOnRoute(route, along).y;
            low = Math.min(low, y);
            high = Math.max(high, y);
         }

         float[] pitches = TRANSMIT_PITCHES;
         if (feet.y - low >= 3.0) {
            pitches = ClearGround.concat(pitches, TRANSMIT_DOWN_PITCHES);
         }

         if (high - feet.y >= 2.0) {
            pitches = ClearGround.concat(pitches, TRANSMIT_UP_PITCHES);
         }

         for (float[] heading : headings) {
            float turn = heading[1];

            for (float pitch : pitches) {
               if (!(pitch >= 89.0F) || turn == 0.0F) {
                  TransmitPlan plan = this.transmission(self, level, route, cells, feet, at, total, heading[0], pitch);
                  if (plan != null) {
                     double drop = ClearGround.dropOf(level, plan);
                     double score = plan.gain() - 0.05 * Math.abs(pitch) - 0.02 * Math.abs(turn) - ClearGround.fallTicks(drop) * this.clear.travel.walkPace;
                     if (drop <= 0.6 ? score > bestScore : score > bestAirScore) {
                        if (drop <= 0.6) {
                           bestScore = score;
                           best = plan;
                        } else {
                           bestAirScore = score;
                           bestAir = plan;
                        }
                     }
                  }
               }
            }
         }

         if (best != null && bestAir != null && bestAirScore > bestScore) {
            Vec3 under = ClearGround.floorUnder(level, bestAir.landing());
            if (under != null && under.y < feet.y - 3.0) {
               return bestAir;
            }
         }

         return best != null ? best : bestAir;
      }
   }

   private TransmitPlan transmission(LocalPlayer self, ClientLevel level, float yaw, float pitch) {
      List<Vec3> route = ClearGround.currentRoute();
      return route == null
         ? null
         : this.transmission(
            self,
            level,
            route,
            Pathfinder.plan().raw(),
            self.position(),
            ClearGround.onRoute(route, self.position()),
            ClearGround.routeLength(route),
            yaw,
            pitch
         );
   }

   private TransmitPlan transmission(
      LocalPlayer self, ClientLevel level, List<Vec3> route, List<BlockPos> cells, Vec3 from, double[] at, double total, float yaw, float pitch
   ) {
      if (ClearGround.routeLength3d(route) - at[3] < 4.0) {
         return this.refused(0);
      } else {
         Room here = ClearMap.roomOf(BlockPos.containing(from));
         if (here != null && WarpRoute.keepOutOfNoWarpRooms && WarpRoute.noWarp(here)) {
            return this.refused(1);
         } else {
            Vec3 landing = InstantTransmission.landing(level, from, 1.62, yaw, pitch, this.transmitBlocks);
            Vec3 floor = landing == null ? null : ClearGround.floorUnder(level, landing);
            if (floor != null && !this.deadGapAt(from, landing)) {
               double drop = ClearGround.standDrop(level, landing, floor);
               if (drop > 2.0 && floor.y > from.y - 3.0) {
                  return this.refused(3);
               } else {
                  boolean upOntoALedge = floor.y >= from.y + 2.0;
                  if (drop > 0.6 && floor.y > from.y - 0.5 && !upOntoALedge) {
                     return this.refused(3);
                  } else if (ClearGround.fits(level, self, landing) && ClearGround.fits(level, self, floor)) {
                     if (!level.getEntities(
                           self,
                           self.getDimensions(Pose.STANDING).makeBoundingBox(floor),
                           e -> e instanceof LivingEntity && e.isAlive() && !(e instanceof ArmorStand)
                        )
                        .isEmpty()) {
                        return this.refused(9);
                     } else {
                        double[] there = ClearGround.onRoute(route, floor);
                        double gain = there[3] - at[3] - there[1];
                        boolean overALip = this.transmitHopAlong > at[0] && there[0] > this.transmitHopAlong + 0.5 && gain >= 1.0;
                        if (gain < (this.clear.style == AutoClearModule$Type.LEGIT ? 4.5 : 3.5) && !overALip) {
                           return this.refused(4);
                        } else {
                           boolean atTheEnd = there[0] >= total - 1.0E-6;
                           double past = this.clear.goal != Goal.MOB
                              ? this.clear.travel.nearEnough(this.clear.goal)
                              : (this.clear.arms == AutoClearModule$Weapon.TERMINATOR ? 1.0 : 4.5);
                           if (there[1] > (atTheEnd ? past : 3.0)) {
                              return this.refused(5);
                           } else {
                              if (atTheEnd
                                 && this.clear.goal == Goal.MOB
                                 && this.clear.arms != AutoClearModule$Weapon.TERMINATOR
                                 && there[1] > this.clear.travel.nearEnough(this.clear.goal)
                                 && this.clear.strikeRoom != null) {
                                 List<Entity> mobs = this.clear.liveMobs(level, this.clear.strikeRoom);
                                 if (this.clear.inRange(floor, mobs).size() < this.clear.travel.needed(mobs.size())) {
                                    return this.refused(5);
                                 }
                              }

                              if (cells.isEmpty() ? !(Math.abs(floor.y - there[2]) > 1.2) : ClearGround.onRouteHeight(cells, floor, there[1] + 1.5)) {
                                 if (there[1] > 0.5 && !ClearGround.walkBack(level, floor, ClearGround.pointOnRoute(route, there[0]))) {
                                    return this.refused(7);
                                 } else {
                                    Room room = ClearMap.roomOf(BlockPos.containing(floor));
                                    if (room != null && WarpRoute.keepOutOfNoWarpRooms && WarpRoute.noWarp(room)) {
                                       return this.refused(1);
                                    } else {
                                       boolean ends = total - there[0] + there[1] <= Math.max(2.0, this.clear.travel.nearEnough(this.clear.goal)) || atTheEnd;
                                       return new TransmitPlan(yaw, pitch, landing, gain, ends);
                                    }
                                 }
                              } else {
                                 return this.refused(6);
                              }
                           }
                        }
                     }
                  } else {
                     return this.refused(8);
                  }
               }
            } else {
               return this.refused(2);
            }
         }
      }
   }

   private TransmitPlan refused(int why) {
      this.transmitRefused[why]++;
      return null;
   }

   private double transmitReach(LocalPlayer self, int slot) {
      double found = 8.0;
      String source = "fallback";
      if (!ClearMap.onServer() && PracticeRoomModule.I != null) {
         found = PracticeRoomModule.I.transmission.get();
         source = "practice";
      } else {
         double read = InstantTransmission.reachOf(self.getInventory().getItem(slot));
         if (!Double.isNaN(read)) {
            found = read;
            source = "tooltip";
         }
      }

      if (found != this.transmitBlocks || !source.equals(this.transmitReachSource)) {
         Logger.info("auto clear transmission reach, blocks=" + found + " from=" + source);
         this.transmitReachSource = source;
      }

      return found;
   }

   static Integer transmitSlot(LocalPlayer self) {
      Integer slot = Hotbar.slotOfId(self, "ASPECT_OF_THE_VOID");
      if (slot == null) {
         slot = Hotbar.slotOfId(self, "ASPECT_OF_THE_END");
      }

      return slot;
   }

   void countTravel(LocalPlayer self) {
      Vec3 at = self.position();
      this.tickMoved = this.travelLast == null ? 0.0 : at.distanceTo(this.travelLast);
      if (this.travelLast != null && this.clear.isEnabled()) {
         double moved = this.tickMoved;
         boolean out = self.tickCount - this.transmitPressedAt <= 12 && this.clear.impactLanding == null;
         Due due = (Due)this.landingsDue.peek();
         Vec3 planned = due != null ? due.landing() : this.transmitLanding;
         Vec3 castFrom = due != null ? due.from() : this.transmitFrom;
         float castYaw = due != null ? due.yaw() : this.pressedYaw;
         float castPitch = due != null ? due.pitch() : this.pressedPitch;
         boolean landed = out && (moved > 2.5 || moved > 1.0 && planned != null && at.distanceTo(planned) < 0.75);
         if (!landed && !(moved > 2.5)) {
            if (this.clear.phase == AutoClearModule$Phase.WALK || this.clear.phase == AutoClearModule$Phase.STEP) {
               double step = Math.hypot(at.x - this.travelLast.x, at.z - this.travelLast.z);
               this.clear.sinceWarp += step;
               if (out) {
                  this.runUnderPress += step;
               } else {
                  this.clear.stats.walkedBlocks = this.clear.stats.walkedBlocks + (this.runUnderPress + step);
                  this.runUnderPress = 0.0;
               }
            }
         } else if (landed) {
            this.clear.stats.transmittedBlocks = this.clear.stats.transmittedBlocks + (moved + this.runUnderPress);
            this.runUnderPress = 0.0;
            this.clear.sinceWarp += moved;
            this.clear.stats.transmissions++;
            this.landingsDue.poll();
            if (this.landingsDue.isEmpty()) {
               this.transmitPressedAt = -1073741824;
            }

            this.transmitLandedTick = self.tickCount;
            if (planned != null && at.distanceTo(planned) > 2.5) {
               this.deadGap(castFrom, planned);
            }

            ClientLevel landedIn = Minecraft.getInstance().level;
            String why = "";
            if (planned != null && castFrom != null && at.distanceTo(planned) > 1.0 && landedIn != null) {
               this.clear.stats.offLandings++;
               why = ", off its plan, " + InstantTransmission.stopsAlong(landedIn, castFrom, 1.62, castYaw, castPitch, this.transmitBlocks);
            }

            Logger.info(
               String.format(
                  Locale.ROOT,
                  "auto clear transmitted, tick %d, %.1f blocks to %s (planned %s)%s%s%s",
                  self.tickCount,
                  castFrom == null ? 0.0 : at.distanceTo(castFrom),
                  self.blockPosition().toShortString(),
                  planned == null ? "?" : BlockPos.containing(planned).toShortString(),
                  landedIn != null && ClearGround.airborne(landedIn, self) ? ", in the air" : "",
                  this.landingsDue.isEmpty() ? "" : ", " + this.landingsDue.size() + " more out",
                  why
               )
            );
         } else if (this.clear.phase == AutoClearModule$Phase.WARP || this.clear.phase == AutoClearModule$Phase.SETTLE) {
            this.clear.stats.warpedBlocks += moved;
         } else if (this.etherwarpOut) {
            this.clear.sinceWarp = 0.0;
         }
      }

      this.travelLast = at;
      this.etherwarpOut = EtherwarpHandler.isBusy() || !EtherwarpHandler.settled();
   }

   String refusals() {
      StringBuilder out = new StringBuilder();

      for (int i = 0; i < this.transmitRefused.length; i++) {
         if (this.transmitRefused[i] > 0) {
            out.append(out.isEmpty() ? ", transmissions refused:" : "").append(' ').append(REFUSED_NAMES[i]).append('=').append(this.transmitRefused[i]);
         }
      }

      return out.toString();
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
   static enum Transmit {
      NONE,
      AIMING,
      SENT,
      FALLING;
   }
}
