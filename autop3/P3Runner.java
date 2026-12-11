package com.notmeower.client.autop3;

import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.autop3.P3Runner.Job;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.dungeons.leaps.FastLeap;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapTarget;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapsModule;
import com.notmeower.client.impl.modules.movement.FullStopModule;
import com.notmeower.client.impl.modules.movement.TimerModule;
import com.notmeower.client.impl.utils.Blink;
import com.notmeower.client.impl.utils.FullStop;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.Setbacks;
import com.notmeower.client.impl.utils.SpiritLeap;
import com.notmeower.client.impl.utils.TimerEngine;
import com.notmeower.client.impl.utils.TimerEngine.Config;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;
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
public final class P3Runner {
   public static final String DEBUG = "autop3";
   private static final int QUEUE_DEPTH = 4;
   private static final int EDGE_TIMEOUT_TICKS = 60;
   private static final int JOB_TIMEOUT_TICKS = 200;
   private static final int LEAP_TIMEOUT_TICKS = 70;
   private final P3Book book;
   private final Runnable onChanged;
   private final Consumer<P3Ring> onActivated;
   private Vec3 previous;
   private Vec3 previousRest;
   private int lastPositionPackets;
   private final Deque<Job> queue = new ArrayDeque();
   private Job active;
   private int lastKeys;
   private boolean keysUnderScreen;
   private boolean manual;
   private long stopwatchStartedNanos = -1L;
   private boolean stopwatchWaitsForStill;
   private Vec3 stopwatchLastAt;
   private long stopwatchLastMovedNanos;
   public static volatile long benchStopwatchMillis = -1L;

   public P3Runner(P3Book book, Runnable onChanged, Consumer<P3Ring> onActivated) {
      this.book = book;
      this.onChanged = onChanged;
      this.onActivated = onActivated;
   }

   public boolean busy() {
      return this.active != null || !this.queue.isEmpty();
   }

   public P3Ring current() {
      return this.active == null ? null : this.active.ring;
   }

   public void reset() {
      this.book.rearmAll();
      this.queue.clear();
      this.active = null;
      this.previous = null;
      this.previousRest = null;
      this.lastPositionPackets = Setbacks.total;
      this.manual = false;
      this.stopwatchStartedNanos = -1L;
      this.stopwatchWaitsForStill = false;
      this.stopwatchLastAt = null;
      P3Walk.reset();
      P3Align.cancel();
      P3Keys.releaseAll();
      P3Blink.reset();
      P3Use.reset();
      P3Look.release();
      P3Gate.reset();
      P3Freeze.release();
      this.standDownModules();
      this.lastKeys = movementKeys();
   }

   public void tick(LocalPlayer player) {
      P3Walk.onTickStart();
      P3Keys.onTickStart();
      P3Use.agePrime(player);
      if (this.stopwatchWaitsForStill) {
         this.watchForStill(player);
      }

      P3Look.onTick(player);
      if (P3Align.settling()) {
         P3Align.onTick();
      }

      P3Gate.onTick();
      if (Minecraft.getInstance().screen != null) {
         this.keysUnderScreen = true;
      }

      if (P3Editor.on()) {
         this.previous = player.position();
         this.previousRest = P3Align.restingPoint(player);
         this.lastPositionPackets = Setbacks.total;
         this.lastKeys = movementKeys();
      } else {
         Vec3 now = player.position();
         Vec3 rest = P3Align.restingPoint(player);
         boolean jumped = this.teleported(now);
         if (this.previous == null) {
            this.previous = now;
            this.previousRest = rest;
            this.lastPositionPackets = Setbacks.total;
            this.lastKeys = movementKeys();
         } else if (jumped) {
            if (this.busy() || P3Walk.holding()) {
               P3Walk.release();
               P3Align.cancel();
               P3Blink.reset();
               P3Use.reset();
               this.queue.clear();
               this.active = null;
               this.standDownModules();
               Debug.chat("autop3", "teleport — dropped what was in flight");
            }

            P3Look.release();
            this.rebase(now, rest, false);
            this.lastKeys = movementKeys();
         } else {
            this.updateManual();
            if (this.manual) {
               this.rebase(now, rest, true);
            } else {
               if (this.active != null && this.advance(this.active, player)) {
                  this.active = null;
               }

               P3Walk.aim(player);
               List<P3Ring> rings = this.book.live();

               for (int index = 0; index < rings.size(); index++) {
                  P3Ring ring = (P3Ring)rings.get(index);
                  boolean insideNow = this.occupied(ring, now, rest);
                  if (ring.inside() && !insideNow) {
                     this.releaseHolds(ring);
                     stepOut(ring);
                  } else {
                     ring.inside(insideNow);
                     if (!ring.activated()) {
                        if (!ring.pending()
                           && ring.gates().isEmpty()
                           && ring.delay() == 0
                           && this.active == null
                           && this.queue.isEmpty()
                           && ring.action() instanceof P3Action$Bonzo bonzo
                           && AutoP3Module.fixesBonzo(bonzo)) {
                           Vec3 step = now.subtract(this.previous);
                           if (step.lengthSqr() > 1.0E-8 && !ring.crossed(this.previous, now) && ring.crossed(now, now.add(step.scale(1.25)))) {
                              P3Use.prime(bonzo, player);
                           }
                        }

                        boolean touched = ring.predictive()
                           ? this.atTurnPoint(ring, now) || this.alignLandingIn(ring, rest)
                           : (
                              ring.aligns()
                                 ? this.atRestingPoint(ring, now, rest)
                                 : (ring.holds() ? this.atStoppingPoint(ring, player, now) : ring.crossed(this.previous, now))
                           );
                        if (touched) {
                           ring.pending(true);
                        }

                        if (ring.pending()) {
                           if (open(ring, player) && !behindAnEarlierRing(rings, index)) {
                              this.fire(ring, false);
                           } else if (!ring.contains(now) && player.onGround() && ring.gate(P3Gate$Kind.DEATH_TICK) == null) {
                              ring.pending(false);
                           }
                        }
                     }
                  }
               }

               while (this.active == null && !this.queue.isEmpty()) {
                  this.active = (Job)this.queue.pollFirst();
                  if (this.advance(this.active, player)) {
                     this.active = null;
                  }
               }

               this.previous = now;
               this.previousRest = rest;
               this.lastPositionPackets = Setbacks.total;
            }
         }
      }
   }

   private void rebase(Vec3 now, Vec3 rest, boolean spend) {
      for (P3Ring ring : this.book.live()) {
         boolean insideNow = this.occupied(ring, now, rest);
         if (ring.inside() && !insideNow) {
            this.releaseHolds(ring);
            stepOut(ring);
         } else {
            ring.inside(insideNow);
            if (insideNow && spend) {
               ring.activate();
            }
         }
      }

      this.previous = now;
      this.previousRest = rest;
      this.lastPositionPackets = Setbacks.total;
   }

   private static void stepOut(P3Ring ring) {
      if (ring.firesOnce() && ring.activated()) {
         ring.inside(false);
         ring.pending(false);
      } else {
         ring.rearm();
      }
   }

   private boolean fire(P3Ring ring, boolean forced) {
      ring.pending(false);
      ring.activate();
      ring.inside(true);
      Debug.chat("autop3", (forced ? "forced ring at " : "ring at ") + ring.where() + " — " + ring.describe());
      if (this.queue.size() >= 4) {
         Chat.warn("Skipped a ring: too many rings were already waiting to run.");
         Logger.info("p3 dropped a ring, waiting=" + this.queue.size() + " ring=" + this.named(ring));
         return false;
      } else {
         this.queue.addLast(new Job(ring));
         this.onActivated.accept(ring);
         return true;
      }
   }

   public String force(LocalPlayer player) {
      if (this.active != null && this.active.waited < this.active.ring.delay()) {
         this.active.waited = this.active.ring.delay();
         return "Forced " + this.named(this.active.ring) + ".";
      } else if (this.active != null && holdsThePlayer(this.active.ring.action())) {
         this.active.forced = true;
         return "Let go of " + this.named(this.active.ring) + " early.";
      } else {
         P3Ring ring = this.forceTarget(player);
         if (ring == null) {
            String held = this.holders();
            if (held == null) {
               return null;
            } else {
               this.letEverythingGo();
               return "Released " + held + ".";
            }
         } else {
            if (this.manual) {
               this.manual = false;
               Debug.chat("autop3", "force run took the keys back");
            }

            return this.fire(ring, true) ? "Forced " + this.named(ring) + "." : null;
         }
      }
   }

   private String named(P3Ring ring) {
      return this.book.numberOf(ring) + ". " + ring.label();
   }

   private P3Ring forceTarget(LocalPlayer player) {
      Vec3 now = player.position();
      Vec3 rest = P3Align.restingPoint(player);
      P3Ring standingIn = null;

      for (P3Ring ring : this.book.live()) {
         if (!ring.activated()) {
            if (ring.pending()) {
               return ring;
            }

            if (standingIn == null && this.occupied(ring, now, rest)) {
               standingIn = ring;
            }
         }
      }

      return standingIn;
   }

   public String holders() {
      StringBuilder held = new StringBuilder();
      if (P3Freeze.holding()) {
         held.append("a freeze ring");
      }

      FullStopModule stop = FullStopModule.I;
      if (FullStop.engaged()) {
         held.append(held.isEmpty() ? "" : ", ").append("Full Stop (").append(FullStop.held() ? "holding" : "braking").append(")");
      }

      if (stop != null && stop.isEnabled()) {
         held.append(held.isEmpty() ? "" : ", ").append("the Full Stop module");
      }

      if (P3Walk.holding()) {
         held.append(held.isEmpty() ? "" : ", ").append("a walk hold");
      }

      if (P3Align.busy() || P3Align.settling()) {
         held.append(held.isEmpty() ? "" : ", ").append(P3Align.busy() ? "an align" : "an align settling onto its ring");
      }

      if (P3Keys.anyHeld()) {
         held.append(held.isEmpty() ? "" : ", ").append("a keybind ring");
      }

      if (P3Use.busy()) {
         held.append(held.isEmpty() ? "" : ", ").append("an aimed use");
      }

      if (this.manual) {
         held.append(held.isEmpty() ? "" : ", ").append("hand-driving (rings are off until you let go)");
      }

      return held.isEmpty() ? null : held.toString();
   }

   private void letEverythingGo() {
      P3Freeze.release();
      P3Walk.release();
      P3Align.cancel();
      P3Keys.releaseAll();
      P3Use.reset();
      P3Look.release();
      this.queue.clear();
      this.active = null;
      this.manual = false;
      this.standDownModules();
      if (FullStop.engaged()) {
         FullStop.release();
      }

      for (P3Ring ring : this.book.live()) {
         ring.pending(false);
      }

      this.lastKeys = movementKeys();
   }

   private static boolean holdsThePlayer(P3Action action) {
      return action instanceof P3Action$Freeze || action instanceof P3Action$Stop stop && !stop.release();
   }

   private static String forceRunHint() {
      AutoP3Module module = AutoP3Module.I;
      String key = module == null ? null : module.forceRunLabel();
      return " forceRun=" + (key == null ? "unbound" : key);
   }

   private boolean teleported(Vec3 now) {
      return this.previous == null ? false : P3Geometry.discontinuous(now.distanceTo(this.previous), Setbacks.total != this.lastPositionPackets);
   }

   private boolean occupied(P3Ring ring, Vec3 now, Vec3 rest) {
      if (ring.contains(now)) {
         return true;
      } else if (this.working(ring)) {
         return true;
      } else {
         return P3Walk.holdingFor(ring) ? true : ring.aligns() && ring.contains(rest);
      }
   }

   private boolean working(P3Ring ring) {
      if (this.active != null && this.active.ring == ring) {
         return true;
      } else {
         for (Job job : this.queue) {
            if (job.ring == ring) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean behindAnEarlierRing(List<P3Ring> rings, int index) {
      P3Ring ring = (P3Ring)rings.get(index);

      for (int j = 0; j < index; j++) {
         P3Ring earlier = (P3Ring)rings.get(j);
         if (!earlier.activated() && earlier.contains(ring.centre())) {
            return true;
         }
      }

      return false;
   }

   public static Vec3 walkLine(P3Ring ring, Vec3 body) {
      return ring.delay() > 0 && !ring.contains(body) ? body : ring.centre();
   }

   private static boolean open(P3Ring ring, LocalPlayer player) {
      for (P3Gate gate : ring.gates()) {
         if (gate.kind() == P3Gate$Kind.DEATH_TICK && P3Gate.deathTickServerTick() <= ring.pendingSinceServerTick()) {
            return false;
         }

         if (!gate.open(player)) {
            return false;
         }
      }

      return true;
   }

   private boolean alignLandingIn(P3Ring ring, Vec3 rest) {
      return (P3Align.busy() || P3Align.settling()) && ring.contains(rest);
   }

   private boolean atTurnPoint(P3Ring ring, Vec3 now) {
      return turnPoint(ring, this.previous, now);
   }

   public static boolean turnPoint(P3Ring ring, Vec3 previous, Vec3 now) {
      Vec3 step = now.subtract(previous);
      double length = Math.hypot(step.x, step.z);
      if (length < 1.0E-6) {
         return ring.crossed(previous, now);
      } else if (!ring.crossed(previous, now) && !ring.crossed(now, now.add(step))) {
         return false;
      } else {
         double past = P3Geometry.pastCentre(now.x, now.z, ring.centre().x, ring.centre().z, step.x, step.z);
         return past >= -length;
      }
   }

   private boolean atRestingPoint(P3Ring ring, Vec3 now, Vec3 rest) {
      if (!ring.crossed(this.previousRest, rest) && !ring.crossed(this.previous, now)) {
         return false;
      } else {
         Vec3 step = rest.subtract(this.previousRest);
         double length = Math.hypot(step.x, step.z);
         if (length < 1.0E-6) {
            return true;
         } else {
            double past = P3Geometry.pastCentre(rest.x, rest.z, ring.centre().x, ring.centre().z, step.x, step.z);
            return past >= -length / 2.0;
         }
      }
   }

   private boolean atStoppingPoint(P3Ring ring, LocalPlayer player, Vec3 now) {
      if (!ring.crossed(this.previous, now)) {
         return false;
      } else {
         Vec3 step = now.subtract(this.previous);
         double length = Math.hypot(step.x, step.z);
         if (!(length < 1.0E-6) && ring.contains(now)) {
            Vec3 stop = FullStop.stoppingPoint(player);
            double past = P3Geometry.pastCentre(stop.x, stop.z, ring.centre().x, ring.centre().z, step.x, step.z);
            return past >= -length / 2.0;
         } else {
            return true;
         }
      }
   }

   private static int movementKeys() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.options == null
         ? 0
         : (minecraft.options.keyUp.isDown() ? 1 : 0)
            | (minecraft.options.keyDown.isDown() ? 2 : 0)
            | (minecraft.options.keyLeft.isDown() ? 4 : 0)
            | (minecraft.options.keyRight.isDown() ? 8 : 0)
            | (minecraft.options.keyJump.isDown() ? 16 : 0);
   }

   private void updateManual() {
      if (this.keysUnderScreen) {
         if (Minecraft.getInstance().screen == null) {
            this.keysUnderScreen = false;
         }

         this.lastKeys = movementKeys();
      } else {
         int keys = movementKeys();
         if (!P3Align.busy() && !P3Align.settling() && !P3Keys.anyHeld() && !P3Blink.recording()) {
            int pressed = keys & ~this.lastKeys;
            this.lastKeys = keys;
            if (this.manual) {
               if (keys == 0) {
                  this.manual = false;
                  Debug.chat("autop3", "rings armed again");
               }
            } else {
               if (pressed != 0 && this.driving() && !this.holdingThePlayer()) {
                  this.manual = true;
                  this.handOver();
               }
            }
         }
      }
   }

   private boolean holdingThePlayer() {
      return this.active != null && this.active.started && holdsThePlayer(this.active.ring.action());
   }

   private boolean driving() {
      return P3Walk.holding() || P3Blink.busy() || P3Use.busy() || this.active != null || !this.queue.isEmpty();
   }

   private void handOver() {
      Debug.chat("autop3", "you took the keys — rings and rotations off until you let go");
      P3Freeze.release();
      P3Walk.release();
      P3Align.cancel();
      P3Keys.releaseAll();
      P3Blink.reset();
      P3Use.reset();
      P3Look.release();
      this.standDownModules();
      this.queue.clear();
      this.active = null;

      for (P3Ring ring : this.book.live()) {
         ring.pending(false);
      }
   }

   public void recordTick(LocalPlayer player) {
      boolean driving = this.busy() || P3Walk.holding();
      if (P3Blink.recording() && P3Blink.onRecordTick(player, driving)) {
         this.onChanged.run();
      }
   }

   public void onHandleKeybinds() {
      if (P3Blink.fire()) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null && this.previous != null) {
            this.previous = player.position();
            this.previousRest = P3Align.restingPoint(player);
         }

         if (player != null && this.active != null && this.active.ring.action() instanceof P3Action$Blink) {
            this.stopBehindTheBurst(player);
         }
      }
   }

   private void stopBehindTheBurst(LocalPlayer player) {
      this.active = null;
      Job next = (Job)this.queue.peekFirst();
      if (next != null && (next.ring.action() instanceof P3Action$Freeze || next.ring.action() instanceof P3Action$Stop)) {
         this.active = (Job)this.queue.pollFirst();
         if (this.advance(this.active, player)) {
            this.active = null;
         }
      }
   }

   private boolean advance(Job job, LocalPlayer player) {
      if (job.done) {
         return true;
      } else if (job.waited < job.ring.delay()) {
         job.waited++;
         return false;
      } else {
         P3Action action = job.ring.action();
         if (!action.blocking()) {
            this.instant(action, player, job.ring);
            job.done = true;
            return !action.emits();
         } else if (!job.started) {
            job.ticks = 0;
            if (!this.begin(action, player, job.ring)) {
               return true;
            } else {
               job.started = true;
               return this.step(action, player, job);
            }
         } else {
            job.ticks++;
            if (job.ticks > 200 && !(action instanceof P3Action$Freeze)) {
               Logger.info("p3 gave up on a ring, action=" + action.describe() + " ticks=" + job.ticks);
               this.abandon(action);
               return true;
            } else {
               return this.step(action, player, job);
            }
         }
      }
   }

   private void instant(P3Action action, LocalPlayer player, P3Ring ring) {
      Objects.requireNonNull(action);
      switch (action) {
         case P3Action$Walk walk:
            if (P3Align.settling()) {
               P3Align.cancel();
            }

            P3Walk.engage(
               player, walk.yaw(), walk.pitch(), walkLine(ring, player.position()), ring, AutoP3Module.fixesRotation(walk), AutoP3Module.strafes(walk)
            );
            break;
         case P3Action$Jump ignored:
            P3Walk.jump();
            break;
         case P3Action$Stop stop when stop.release():
            releaseMovement();
            break;
         case P3Action$Look look:
            if (look.server()) {
               P3Look.hold(player, look.yaw(), look.pitch());
            } else {
               P3Look.release();
               RotationUtils.face(player, look.yaw(), look.pitch());
            }
            break;
         case P3Action$Say say:
            this.say(say);
            break;
         case P3Action$Command command:
            this.command(command);
            break;
         case P3Action$Key key:
            if (key.hold()) {
               P3Keys.hold(key.key());
            } else {
               P3Keys.tap(key.key());
            }
            break;
         case P3Action$Stopwatch stopwatch:
            if (stopwatch.start()) {
               this.stopwatchStartedNanos = System.nanoTime();
               this.stopwatchWaitsForStill = false;
            } else if (this.stopwatchStartedNanos < 0L) {
               Chat.warn("Stopwatch has not been started.");
            } else if (stopwatch.proper()) {
               this.stopwatchWaitsForStill = true;
               this.stopwatchLastAt = player.position();
               this.stopwatchLastMovedNanos = System.nanoTime();
            } else {
               long elapsedMillis = (System.nanoTime() - this.stopwatchStartedNanos) / 1000000L;
               this.stopwatchStartedNanos = -1L;
               benchStopwatchMillis = elapsedMillis;
               Chat.send(String.format(Locale.ROOT, "Route took %.1fs.", elapsedMillis / 1000.0));
               Logger.info("p3 stopwatch, ms=" + elapsedMillis);
            }
            break;
         case P3Action$Toggle toggle:
            Module module = ModuleManager.byName(toggle.module());
            if (module == null) {
               Chat.warn("Toggle ring could not find the " + toggle.module() + " module.");
            } else {
               module.setEnabled(toggle.on());
            }
            break;
         default:
      }
   }

   private void watchForStill(LocalPlayer player) {
      Vec3 at = player.position();
      long now = System.nanoTime();
      if (!at.equals(this.stopwatchLastAt)) {
         this.stopwatchLastAt = at;
         this.stopwatchLastMovedNanos = now;
      } else {
         this.stopwatchWaitsForStill = false;
         long elapsedMillis = (this.stopwatchLastMovedNanos - this.stopwatchStartedNanos) / 1000000L;
         this.stopwatchStartedNanos = -1L;
         benchStopwatchMillis = elapsedMillis;
         Chat.send(String.format(Locale.ROOT, "Route took %.1fs to a full stop.", elapsedMillis / 1000.0));
         Logger.info("p3 stopwatch, proper=true ms=" + elapsedMillis);
      }
   }

   private static void releaseMovement() {
      P3Walk.release();
      if (P3Align.settling()) {
         P3Align.cancel();
      }

      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.options != null) {
         minecraft.options.keyUp.setDown(false);
         minecraft.options.keyDown.setDown(false);
         minecraft.options.keyLeft.setDown(false);
         minecraft.options.keyRight.setDown(false);
         minecraft.options.keyJump.setDown(false);
         letGo(minecraft.options.keyShift, (Boolean)minecraft.options.toggleCrouch().get());
         letGo(minecraft.options.keySprint, (Boolean)minecraft.options.toggleSprint().get());
      }
   }

   private static void letGo(KeyMapping mapping, boolean toggling) {
      if (!toggling) {
         mapping.setDown(false);
      } else if (mapping.isDown()) {
         mapping.setDown(true);
      }
   }

   private boolean begin(P3Action action, LocalPlayer player, P3Ring ring) {
      switch (action) {
         case P3Action$Stop ignored:
            return fullStop(player, ring);
         case P3Action$Freeze ignoredx:
            P3Freeze.hold();
            return true;
         case P3Action$Align align:
            P3Walk.release();
            P3Align.alignTo(ring.centre().x, ring.centre().z, align.instant());
            return true;
         case P3Action$Blink blink:
            if (P3Blink.isRecordingRing(ring)) {
               return false;
            } else {
               if (P3Blink.recording()) {
                  Chat.warn("Skipped a blink ring while recording. Finish the recording first.");
                  return false;
               }

               if (P3Align.settling()) {
                  P3Align.cancel();
               }

               return P3Blink.begin(ring, blink);
            }
         case P3Action$Timer ignoredxx:
            Config config = TimerModule.ringConfig();
            if (config == null) {
               Chat.warn("A timer ring needs the Timer module.");
               return false;
            }

            TimerEngine.arm(config);
            Debug.chat(
               "autop3",
               String.format(Locale.ROOT, "timer ring: banking %.0f ms at %.2fx, then %.1fx", config.ceilingMs(), config.chargeRate(), config.multiplier())
            );
            return true;
         case P3Action$Edge ignoredxxx:
            return true;
         case P3Action$Boom ignoredxxxx:
            return P3Use.begin(action, player);
         case P3Action$Bonzo ignoredxxxxx:
            return P3Use.begin(action, player);
         case P3Action$Block ignoredxxxxxx:
            return P3Use.begin(action, player);
         case P3Action$Leap var19:
            P3Action$Leap leap = (P3Action$Leap)action;
            boolean requested;
            if (leap.target().isEmpty()) {
               LeapTarget target = FastLeap.sectionTarget();
               requested = target != null && SpiritLeap.request(target, "leap ring, fast leap in " + FastLeap.sectionName(), LeapsModule.hidesMenu());
            } else {
               requested = SpiritLeap.request(LeapTarget.named(leap.target()), "leap ring", LeapsModule.hidesMenu());
            }

            if (!requested) {
               Chat.warn(
                  leap.target().isEmpty()
                     ? "A leap ring with no target could not leap. Is Fast Leap set for this section, and a Spirit Leap on your hotbar?"
                     : "A leap ring could not leap to " + leap.target() + ". Is a Spirit Leap on your hotbar?"
               );
               Logger.info(
                  "p3 leap ring refused, target="
                     + (leap.target().isEmpty() ? "fast" : leap.target())
                     + " causes=engine gap, leap in flight, or no spirit leap"
               );
               return false;
            } else {
               return true;
            }
         default:
            return false;
      }
   }

   private boolean step(P3Action action, LocalPlayer player, Job job) {
      if (job.forced && holdsThePlayer(action)) {
         P3Freeze.release();
         FullStop.releaseRoute();
         Debug.chat("autop3", "hold forced — let go after " + job.ticks + " tick(s)");
         return true;
      } else {
         return switch (action) {
            case P3Action$Stop ignored -> {
               if (!FullStop.routeTick(player)) {
                  yield true;
               } else if (!FullStop.held()) {
                  yield false;
               } else {
                  FullStop.releaseRoute();
                  yield true;
               }
            }
            case P3Action$Freeze freeze -> {
               if (!P3Freeze.holding()) {
                  Logger.info("p3 freeze released, reason=server moved you");
                  yield true;
               } else {
                  P3Freeze.hold();
                  if (!job.said && freeze.until() != null) {
                     job.said = true;
                     String key = AutoP3Module.I == null ? null : AutoP3Module.I.forceRunLabel();
                     Chat.send(
                        "Frozen: "
                           + freeze.until().asked()
                           + " to let go"
                           + (freeze.ticks() > 0 ? ", or " + freeze.ticks() * 50 / 1000.0 + "s" : " (no time limit)")
                           + (key == null ? "." : ". " + key + " lets you go now.")
                     );
                     Logger.info(
                        "p3 frozen, until="
                           + freeze.until().asked()
                           + " limit="
                           + (freeze.ticks() > 0 ? freeze.ticks() * 50 / 1000.0 + "s" : "none")
                           + forceRunHint()
                     );
                  }

                  if (!released(freeze, job, player)) {
                     yield false;
                  } else {
                     P3Freeze.release();
                     if (freeze.until() != null && job.ticks >= holdCap(freeze)) {
                        Logger.info("p3 freeze gave up, until=" + freeze.until().describe() + " ticks=" + job.ticks);
                     } else {
                        Debug.chat("autop3", "freeze let go after " + job.ticks + " tick(s)");
                     }

                     yield true;
                  }
               }
            }
            case P3Action$Align ignoredx -> {
               P3Align.onTick();
               yield !P3Align.busy();
            }
            case P3Action$Blink ignoredxx -> P3Blink.onTick();
            case P3Action$Boom ignoredxxx -> P3Use.onTick(player);
            case P3Action$Bonzo ignoredxxxx -> P3Use.onTick(player);
            case P3Action$Block ignoredxxxxx -> P3Use.onTick(player);
            case P3Action$Leap leap -> {
               if (!SpiritLeap.busy()) {
                  yield true;
               } else if (job.ticks > 70) {
                  Logger.info("p3 leap ring gave up, target=" + (leap.target().isEmpty() ? "fast" : leap.target()) + " waitedMs=3500");
                  yield true;
               } else {
                  yield false;
               }
            }
            case P3Action$Timer timer -> {
               if (!TimerEngine.spent() && job.ticks < timer.cap()) {
                  yield false;
               } else {
                  TimerEngine.disarm();
                  yield true;
               }
            }
            case P3Action$Edge edge -> {
               if (job.ticks > 60) {
                  Logger.info("p3 edge ring gave up, reason=no lip ticks=" + job.ticks);
                  yield true;
               } else if (edge.early() ? atEdgeEarly(player) : atEdge(player)) {
                  P3Walk.jump();
                  yield true;
               } else {
                  yield false;
               }
            }
            default -> true;
         };
      }
   }

   private void abandon(P3Action action) {
      switch (action) {
         case P3Action$Stop ignored:
            FullStop.releaseRoute();
            break;
         case P3Action$Freeze ignoredx:
            FullStop.releaseRoute();
            break;
         case P3Action$Align ignoredxx:
            P3Align.cancel();
            break;
         case P3Action$Blink ignoredxxx:
            P3Blink.reset();
            break;
         case P3Action$Boom ignoredxxxx:
            P3Use.reset();
            break;
         case P3Action$Bonzo ignoredxxxxx:
            P3Use.reset();
            break;
         case P3Action$Block ignoredxxxxxx:
            P3Use.reset();
            break;
         case P3Action$Timer ignoredxxxxxxx:
            TimerEngine.disarm();
            break;
         default:
      }
   }

   private static boolean atEdge(LocalPlayer player) {
      ClientLevel level = Minecraft.getInstance().level;
      return level != null && player.onGround()
         ? !level.getBlockCollisions(player, player.getBoundingBox().move(0.0, -0.001, 0.0)).iterator().hasNext()
         : false;
   }

   private static boolean atEdgeEarly(LocalPlayer player) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && player.onGround()) {
         AABB next = player.getBoundingBox().move(player.getDeltaMovement());
         return !level.getBlockCollisions(player, next.move(0.0, -0.001, 0.0)).iterator().hasNext();
      } else {
         return false;
      }
   }

   private static boolean fullStop(LocalPlayer player, P3Ring ring) {
      P3Walk.release();
      if (Blink.active()) {
         Chat.warn("A stop ring was skipped: another stop was still running.");
         return false;
      } else if (!FullStop.engageForRoute(player, FullStopModule.airMode(), ring.centre().x, ring.centre().z)) {
         Chat.warn("A stop ring was skipped: Full Stop is already holding you.");
         return false;
      } else {
         return true;
      }
   }

   private static boolean released(P3Action$Freeze freeze, Job job, LocalPlayer player) {
      if (freeze.ticks() <= 0 && freeze.until() == null) {
         return true;
      } else if (job.ticks >= holdCap(freeze)) {
         return true;
      } else {
         P3Gate until = freeze.until();
         return until != null && (job.ticks >= 2 || !until.kind().event()) && until.open(player);
      }
   }

   static int holdCap(P3Action$Freeze freeze) {
      return freeze.ticks() > 0 ? freeze.ticks() : Integer.MAX_VALUE;
   }

   private void say(P3Action$Say say) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection != null) {
         String text = say.text().trim();
         if (!text.isEmpty()) {
            if (!RouteDispatch.runAsTyped(text)) {
               connection.sendChat(text);
            }
         }
      }
   }

   private void command(P3Action$Command command) {
      if (Minecraft.getInstance().getConnection() != null) {
         String line = command.line().trim();
         if (!line.isEmpty()) {
            Debug.chat("autop3", "command ring: " + line);
            if (!RouteDispatch.runAsTyped(line)) {
               Chat.warn("A command ring's line \"" + line + "\" is not a command. Commands start with " + RouteDispatch.prefix() + " or /.");
            }
         }
      }
   }

   private void releaseHolds(P3Ring ring) {
      if (ring.action() instanceof P3Action$Key key && key.hold()) {
         P3Keys.release(key.key());
      }
   }

   private void standDownModules() {
      FullStop.releaseRoute();
      TimerEngine.disarm();
   }
}
