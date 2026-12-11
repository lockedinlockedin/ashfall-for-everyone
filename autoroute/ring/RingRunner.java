package com.notmeower.client.autoroute.ring;

import com.notmeower.client.autoroute.Chains;
import com.notmeower.client.autoroute.Stance;
import com.notmeower.client.autoroute.api.Step;
import com.notmeower.client.autoroute.api.StepContext;
import com.notmeower.client.autoroute.api.StepResult;
import com.notmeower.client.autoroute.api.WaitStep;
import com.notmeower.client.autoroute.route.RouteEditor;
import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.autoroute.steps.BreakAction;
import com.notmeower.client.autoroute.steps.EtherwarpAction;
import com.notmeower.client.autoroute.steps.GroupStep;
import com.notmeower.client.autoroute.steps.WarpBurst;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.etherpath.PathfinderWarps;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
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
public final class RingRunner {
   private final Map<Long, List<PlacedRing>> byBlock = new LinkedHashMap();
   private List<PlacedRing> placed = List.of();
   private BlockPos standingOn;
   private final Set<Ring> spent = Collections.newSetFromMap(new IdentityHashMap());
   private Step running;
   private List<PlacedRing> covered = List.of();
   private boolean active;
   private Ring blockedOn;
   private BlockPos walkedOffFrom;
   private final Set<Ring> walkedOffSpent = Collections.newSetFromMap(new IdentityHashMap());
   private boolean brokeHere;
   private int breakHoldTicks;
   private Ring breakGaveUpOn;
   private Vec3 lastFeet;
   private boolean primingBehindAWait;
   private final Set<Ring> finished = Collections.newSetFromMap(new IdentityHashMap());
   private static final int BREAK_HOLD_TICKS = 40;
   private static final int MAX_LOOKAHEAD = 32;
   private static final double STILL_PER_TICK_SQR = 1.0E-4;

   public boolean arm(List<PlacedRing> rings) {
      if (samePlacements(rings, this.placed)) {
         return false;
      } else {
         boolean wasRunning = this.active;
         this.placed = List.copyOf(rings);
         this.byBlock.clear();

         for (PlacedRing ring : this.placed) {
            ((List)this.byBlock.computeIfAbsent(ring.pos().asLong(), key -> new ArrayList())).add(ring);
         }

         this.stop();
         return wasRunning;
      }
   }

   private static boolean samePlacements(List<PlacedRing> a, List<PlacedRing> b) {
      if (a.size() != b.size()) {
         return false;
      } else {
         for (int i = 0; i < a.size(); i++) {
            PlacedRing x = (PlacedRing)a.get(i);
            PlacedRing y = (PlacedRing)b.get(i);
            if (!x.pos().equals(y.pos()) || authored(x) != authored(y)) {
               return false;
            }
         }

         return true;
      }
   }

   private static Step authored(PlacedRing ring) {
      return ring.source() == null ? ring.action() : ring.source().action();
   }

   public List<PlacedRing> placed() {
      return this.placed;
   }

   public List<PlacedRing> at(BlockPos block) {
      return block == null ? List.of() : (List)this.byBlock.getOrDefault(block.asLong(), List.of());
   }

   public boolean running() {
      return this.active;
   }

   public Step currentStep() {
      return this.running;
   }

   public PlacedRing currentRing() {
      return this.covered.isEmpty() ? null : (PlacedRing)this.covered.get(0);
   }

   public List<PlacedRing> currentRings() {
      return this.covered;
   }

   public <T extends Step> T firstPending(Class<T> type) {
      Step step = this.running;
      if (type.isInstance(step)) {
         return (T)type.cast(step);
      } else {
         if (step instanceof GroupStep group) {
            for (Step member : group.pending()) {
               if (type.isInstance(member)) {
                  return (T)type.cast(member);
               }
            }
         }

         return null;
      }
   }

   public void tick(StepContext context) {
      this.tick(context, PathfinderWarps.holdsHands());
   }

   void tick(StepContext context, boolean chainFlying) {
      Stance stance = context.stance();
      if (stance == null) {
         this.endWaitPrime();
         this.lastFeet = null;
         this.dropHold();
      } else {
         boolean still = this.standingStill(stance);
         this.lastFeet = stance.feet();
         this.primeTheHopBehindAWait(stance, still);
         if (this.running != null) {
            this.dropHold();
            if (this.running.endsWhenSteppedOff() && this.standingOn != null && !this.blockUnder(stance).equals(this.standingOn)) {
               this.abandonSteppedOff();
               return;
            }

            boolean finishedAWait = this.running instanceof WaitStep;
            this.drive(context);
            if (this.running != null || !finishedAWait) {
               return;
            }
         }

         if (RouteEditor.on()) {
            this.dropHold();
         } else if (chainFlying) {
            this.dropHold();
         } else {
            PlacedRing next = this.pending(stance);
            if (next == null) {
               this.dropHold();
            } else if (this.waitsForBreak(next, context.level())) {
               if (this.blockedOn != next.source()) {
                  this.blockedOn = next.source();
                  RouteWatch.trace("holding the teleport at " + next.pos().toShortString() + ": the break before it finished but its line is not open yet");
               }

               EtherwarpHandler.prime(((EtherwarpAction)next.action()).aim());
            } else if (this.breakGaveUpOn != next.source() && !lineIsClear(next, context.level())) {
               if (this.blockedOn != next.source()) {
                  this.blockedOn = next.source();
                  RouteWatch.trace("holding the teleport at " + next.pos().toShortString() + ": its line is blocked and it was recorded to wait");
               }

               if (next.action() instanceof EtherwarpAction warp) {
                  EtherwarpHandler.prime(warp.aim());
               }
            } else {
               if (this.blockedOn != null) {
                  RouteWatch.trace("the line cleared; running the ring that was held");
                  this.blockedOn = null;
               }

               this.begin(next, context);
            }
         }
      }
   }

   static boolean lineIsClear(PlacedRing ring, BlockGetter level) {
      return ring.action() instanceof EtherwarpAction warp && warp.los() && level != null
         ? Etherwarps.lands(level, originOf(ring.pos()), warp.target(), warp.aim())
         : true;
   }

   private boolean waitsForBreak(PlacedRing ring, BlockGetter level) {
      if (!(this.brokeHere && level != null && ring.action() instanceof EtherwarpAction warp)) {
         return false;
      } else if (Etherwarps.lands(level, originOf(ring.pos()), warp.target(), warp.aim())) {
         return false;
      } else if (this.breakHoldTicks++ < 40) {
         return true;
      } else {
         this.brokeHere = false;
         this.breakGaveUpOn = ring.source();
         RouteWatch.note(
            "STILL BLOCKED — the teleport at "
               + ring.pos().toShortString()
               + " waited 40 ticks after the break on its block and its line never opened; firing it anyway"
         );
         return false;
      }
   }

   private void dropHold() {
      if (this.blockedOn != null) {
         this.blockedOn = null;
         EtherwarpHandler.endPrime();
      }
   }

   private boolean standingStill(Stance stance) {
      Vec3 feet = stance.feet();
      return feet != null && this.lastFeet != null && feet.distanceToSqr(this.lastFeet) < 1.0E-4;
   }

   private void primeTheHopBehindAWait(Stance stance, boolean still) {
      PlacedRing next = still && this.running instanceof WaitStep ? this.behindTheRunningRing(stance) : null;
      if (next != null && next.action() instanceof EtherwarpAction) {
         this.primingBehindAWait = true;
         EtherwarpHandler.prime(null);
      } else {
         this.endWaitPrime();
      }
   }

   private void endWaitPrime() {
      if (this.primingBehindAWait) {
         this.primingBehindAWait = false;
         EtherwarpHandler.endPrime();
      }
   }

   private PlacedRing behindTheRunningRing(Stance stance) {
      BlockPos here = this.blockUnder(stance);
      if (this.standingOn != null && this.standingOn.equals(here)) {
         List<PlacedRing> rings = this.at(here);
         if (rings.isEmpty()) {
            return null;
         } else {
            Set<Ring> taken = new HashSet(this.spent);

            for (PlacedRing done : this.covered) {
               taken.add(done.source());
            }

            return nextOn(rings, taken);
         }
      } else {
         return null;
      }
   }

   private BlockPos blockUnder(Stance stance) {
      if (!this.at(stance.primary()).isEmpty()) {
         return stance.primary();
      } else {
         return this.at(stance.alternate()).isEmpty() ? stance.primary() : stance.alternate();
      }
   }

   private PlacedRing pending(Stance stance) {
      BlockPos here = this.blockUnder(stance);
      if (this.standingOn == null || !this.standingOn.equals(here)) {
         this.arrive(here);
      }

      PlacedRing ring = this.nextOn(this.at(here));
      return ring != null && (!Chains.centreOnly || stance.centred()) ? ring : null;
   }

   private void arrive(BlockPos here) {
      this.standingOn = here;
      this.spent.clear();
      this.brokeHere = false;
      this.breakHoldTicks = 0;
      this.breakGaveUpOn = null;
      if (this.walkedOffFrom != null) {
         if (this.walkedOffFrom.equals(here)) {
            this.spent.addAll(this.walkedOffSpent);
            this.forgetWalkOff();
         } else if (!this.at(here).isEmpty()) {
            this.forgetWalkOff();
         }
      }
   }

   private void forgetWalkOff() {
      this.walkedOffFrom = null;
      this.walkedOffSpent.clear();
   }

   PlacedRing nextOn(List<PlacedRing> rings) {
      return nextOn(rings, this.spent);
   }

   private static PlacedRing nextOn(List<PlacedRing> rings, Set<Ring> spent) {
      PlacedRing first = null;
      PlacedRing between = null;

      for (PlacedRing ring : rings) {
         if (!spent.contains(ring.source())) {
            if (first == null) {
               first = ring;
               if (!(ring.action() instanceof EtherwarpAction)) {
                  return ring;
               }
            } else {
               if (ring.action() instanceof BreakAction) {
                  return between != null ? between : ring;
               }

               if (between == null && !(ring.action() instanceof EtherwarpAction)) {
                  between = ring;
               }
            }
         }
      }

      return first;
   }

   private void begin(PlacedRing ring, StepContext context) {
      this.covered = ring.burstable() ? this.burstFrom(ring, context.level()) : List.of(ring);
      if (ring.burstable()) {
         this.running = burstOf(this.covered);
      } else {
         ring.action().reset();
         this.running = ring.action();
      }

      this.active = true;
      RouteWatch.ringStarted(
         ring.pos().toShortString() + " " + ring.action().describe() + (this.covered.size() > 1 ? " (burst of " + this.covered.size() + ")" : "")
      );
      this.drive(context);
   }

   private void drive(StepContext context) {
      StepResult result = this.running.tick(context);
      if (result != StepResult.PENDING && result != StepResult.ON_COOLDOWN) {
         if (result == StepResult.ABORT) {
            RouteWatch.note(
               "GAVE UP — "
                  + this.running.describe()
                  + " aborted. Nothing after it was derived from it, so the route simply carries on from whatever block the player is standing on."
            );
            this.running.abort();
         }

         for (PlacedRing done : this.covered) {
            this.spent.add(done.source());
            if (result != StepResult.ABORT) {
               this.finished.add(done.source());
            }

            if (done.action() instanceof BreakAction) {
               this.brokeHere = true;
               this.breakHoldTicks = 0;
            }
         }

         Stance stance = context.stance();
         if (!this.running.movesPlayer() && this.standingOn != null && stance != null && !this.blockUnder(stance).equals(this.standingOn)) {
            this.walkedOffFrom = this.standingOn;
            this.walkedOffSpent.clear();
            this.walkedOffSpent.addAll(this.spent);
         }

         this.running = null;
         this.covered = List.of();
         this.active = false;
      }
   }

   private void abandonSteppedOff() {
      RouteWatch.note(
         "STEPPED OFF — "
            + this.running.describe()
            + " at "
            + this.standingOn.toShortString()
            + " was abandoned because the player left its block; walking back on runs what is after it"
      );
      this.running.abort();

      for (PlacedRing dropped : this.covered) {
         this.spent.add(dropped.source());
      }

      this.walkedOffFrom = this.standingOn;
      this.walkedOffSpent.clear();
      this.walkedOffSpent.addAll(this.spent);
      this.running = null;
      this.covered = List.of();
      this.active = false;
   }

   public boolean hasNext(Stance stance) {
      if (this.running != null) {
         return true;
      } else if (stance != null && !RouteEditor.on()) {
         BlockPos here = this.blockUnder(stance);
         List<PlacedRing> rings = this.at(here);
         if (rings.isEmpty()) {
            return false;
         } else {
            Set<Ring> spentThere = here.equals(this.standingOn) ? this.spent : (here.equals(this.walkedOffFrom) ? this.walkedOffSpent : Collections.emptySet());
            return nextOn(rings, spentThere) != null && (!Chains.centreOnly || stance.centred());
         }
      } else {
         return false;
      }
   }

   public boolean forceHere(StepContext context) {
      if (context.stance() == null) {
         return false;
      } else {
         if (this.running != null) {
            this.running.abort();

            for (PlacedRing dropped : this.covered) {
               this.spent.add(dropped.source());
               this.finished.add(dropped.source());
            }

            this.running = null;
            this.covered = List.of();
            this.active = false;
         }

         BlockPos here = this.blockUnder(context.stance());
         List<PlacedRing> rings = this.at(here);
         if (rings.isEmpty()) {
            return false;
         } else {
            if (this.standingOn == null || !this.standingOn.equals(here)) {
               this.arrive(here);
            }

            PlacedRing next = this.pastTheWaits(rings);
            if (next == null) {
               this.spent.clear();
               next = this.pastTheWaits(rings);
            }

            if (next == null) {
               return false;
            } else {
               this.begin(next, context);
               return true;
            }
         }
      }
   }

   private PlacedRing pastTheWaits(List<PlacedRing> rings) {
      for (PlacedRing ring : rings) {
         if (!this.spent.contains(ring.source())) {
            if (!(ring.action() instanceof WaitStep)) {
               return this.nextOn(rings);
            }

            this.spent.add(ring.source());
            this.finished.add(ring.source());
         }
      }

      return null;
   }

   public boolean finished(Ring ring) {
      return this.finished.contains(ring);
   }

   public void forgetFinished() {
      this.finished.clear();
   }

   public void stop() {
      if (this.running != null) {
         this.running.abort();
      }

      this.running = null;
      this.covered = List.of();
      this.active = false;
      this.standingOn = null;
      this.endWaitPrime();
      this.lastFeet = null;
      this.dropHold();
      this.spent.clear();
      this.forgetWalkOff();
      this.brokeHere = false;
      this.breakHoldTicks = 0;
      this.breakGaveUpOn = null;
   }

   List<PlacedRing> burstFrom(PlacedRing first) {
      return this.burstFrom(first, null);
   }

   List<PlacedRing> burstFrom(PlacedRing first, BlockGetter level) {
      List<PlacedRing> run = new ArrayList();
      Set<Ring> seen = Collections.newSetFromMap(new IdentityHashMap());
      PlacedRing at = first;

      while (at != null && at.burstable() && run.size() < 32 && seen.add(at.source()) && (run.isEmpty() || lineIsClear(at, level))) {
         run.add(at);
         BlockPos landing = at.landing();
         PlacedRing var7 = null;
         if (landing == null) {
            break;
         }

         at = this.nextOn(this.at(landing));
      }

      return run;
   }

   static Vec3 originOf(BlockPos pos) {
      return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
   }

   private static WarpBurst burstOf(List<PlacedRing> run) {
      List<Aim> aims = new ArrayList(run.size());
      List<BlockPos> targets = new ArrayList(run.size());
      List<Vec3> origins = new ArrayList(run.size());

      for (PlacedRing ring : run) {
         EtherwarpAction hop = (EtherwarpAction)ring.action();
         aims.add(hop.aim());
         targets.add(hop.target());
         origins.add(originOf(ring.pos()));
      }

      Debug.log("autoroute", "burst assembled, hops=" + run.size() + ", from=" + ((PlacedRing)run.get(0)).pos().toShortString());
      return new WarpBurst(aims, targets, origins);
   }
}
