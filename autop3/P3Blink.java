package com.notmeower.client.autop3;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.dungeons.DungeonBreakerAuraModule;
import com.notmeower.client.impl.modules.movement.TickBlinkModule;
import com.notmeower.client.impl.utils.PacketBlink;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.TickBlink$Move;
import com.notmeower.client.impl.utils.VanillaMove.State;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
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
public final class P3Blink {
   private static final int CHARGE_TIMEOUT_TICKS = 34;
   private static final int APPROACH_TICKS = 4;
   private static int approached;
   private static P3Blink.Phase phase = P3Blink.Phase.OFF;
   private static final String BORROWER = "Auto P3";
   private static boolean borrowedEngine;
   private static List<TickBlink$Move> pending = List.of();
   private static int want;
   private static int waitingForTheWall;
   private static final int WALL_WAIT_TICKS = 40;
   private static int waited;
   private static int raisedTo;
   private static boolean packetJob;
   private static P3Ring recordingRing;
   private static int recordingWant;
   private static final List<TickBlink$Move> recorded = new ArrayList();
   private static final List<Vec3> path = new ArrayList();
   private static int idled;
   private static int driven;
   private static final double IDLE_TRAVEL = 0.01;
   private static P3Ring pendingRing;
   private static int pendingWant;
   private static Vec3 lastSample;
   private static Vec3 beforePos;
   private static Vec3 beforeVelocity;
   private static boolean beforeGround;
   private static boolean beforeShift;
   private static boolean beforeSprint;
   private static P3Action$Blink.Start recordedStart;
   private static double travelled;
   private static final double CLEAN_BLOCKS = 8.0;
   private static Vec3 landed;
   private static double landedSpeed;
   private static P3Action$Blink firing;
   private static Vec3 firingCentre;
   private static State firingStart;
   private static final double DIG_REACH_PER_TICK = 2.0;
   private static final double DIG_REACH = 6.0;
   private static final long CARRY_MS = 2000L;
   private static Input carried;
   private static long carryUntilMs;
   private static boolean resumingAfterABlock;

   private P3Blink() {
   }

   public static boolean busy() {
      return phase != P3Blink.Phase.OFF;
   }

   public static boolean recording() {
      return recordingRing != null;
   }

   public static boolean isRecordingRing(P3Ring ring) {
      return recordingRing != null && recordingRing == ring;
   }

   public static int recordedSoFar() {
      return recorded.size();
   }

   public static P3Ring recordingRing() {
      return recordingRing;
   }

   public static List<Vec3> recordingPath() {
      return Collections.unmodifiableList(path);
   }

   public static int recordingWanted() {
      return recordingWant;
   }

   public static void startRecording(P3Ring ring, int ticks) {
      stopRecording(false);
      cancelArmed();
      begin(ring, ticks);
   }

   public static void armRecording(P3Ring ring, int ticks) {
      stopRecording(false);
      cancelArmed();
      pendingRing = ring;
      pendingWant = ticks;
   }

   public static boolean armed() {
      return pendingRing != null;
   }

   public static int armedWanted() {
      return pendingWant;
   }

   public static boolean isArmedRing(P3Ring ring) {
      return pendingRing != null && pendingRing == ring;
   }

   public static void cancelArmed() {
      pendingRing = null;
      pendingWant = 0;
   }

   public static int startArmed() {
      if (pendingRing == null) {
         return 0;
      } else {
         P3Ring ring = pendingRing;
         int ticks = pendingWant;
         cancelArmed();
         if (ring.action() instanceof P3Action$Blink pending && !pending.recorded()) {
            begin(ring, ticks);
            return ticks;
         } else {
            return 0;
         }
      }
   }

   private static void begin(P3Ring ring, int ticks) {
      recordingRing = ring;
      recordingWant = ticks;
      recorded.clear();
      path.clear();
      idled = 0;
      driven = 0;
      lastSample = null;
      travelled = 0.0;
      recordedStart = null;
      beforePos = null;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft == null ? null : minecraft.player;
      if (player != null) {
         remember(player);
      }
   }

   private static void remember(LocalPlayer player) {
      beforePos = player.position();
      beforeVelocity = player.getDeltaMovement();
      beforeGround = player.onGround();
      beforeShift = player.isShiftKeyDown();
      beforeSprint = player.isSprinting();
   }

   public static boolean onRecordTick(LocalPlayer player, boolean driving) {
      if (recordingRing == null) {
         return false;
      } else {
         boolean finished = recordTick(player, driving);
         remember(player);
         return finished;
      }
   }

   private static boolean recordTick(LocalPlayer player, boolean driving) {
      Options options = Minecraft.getInstance().options;
      if (options == null) {
         return false;
      } else {
         Input keys = new Input(
            options.keyUp.isDown(),
            options.keyDown.isDown(),
            options.keyLeft.isDown(),
            options.keyRight.isDown(),
            options.keyJump.isDown(),
            options.keyShift.isDown(),
            options.keySprint.isDown() || player.isSprinting()
         );
         Input steered = P3Walk.inputOverride(keys);
         if (steered != null) {
            keys = steered;
         } else if (!keys.forward() && !keys.backward() && !keys.left() && !keys.right()) {
            Input carrying = carriedInput();
            if (carrying != null) {
               keys = carrying;
            }
         }

         Vec3 here = player.position();
         double step = lastSample == null ? 0.0 : Math.hypot(here.x - lastSample.x, here.z - lastSample.z);
         boolean moved = lastSample != null && step > 0.01;
         lastSample = here;
         boolean pressing = keys.forward() || keys.backward() || keys.left() || keys.right() || keys.jump();
         if (!pressing && !moved) {
            idled++;
            return false;
         } else {
            travelled += step;
            if (driving) {
               driven++;
            }

            float yaw = player.getYRot();
            float pitch = player.getXRot();
            if (SilentAim.active() && !SilentAim.moveFix()) {
               yaw = SilentAim.yaw();
               pitch = SilentAim.pitch();
            }

            if (recorded.isEmpty() && beforePos != null) {
               recordedStart = new P3Action$Blink.Start(beforePos.subtract(recordingRing.centre()), beforeVelocity, beforeGround, beforeShift, beforeSprint);
            }

            recorded.add(new TickBlink$Move(yaw, pitch, keys));
            path.add(here);
            if (recorded.size() < recordingWant) {
               return false;
            } else {
               Vec3 centre = recordingRing.centre();
               List<Vec3> relative = new ArrayList(path.size());

               for (Vec3 point : path) {
                  relative.add(point.subtract(centre));
               }

               recordingRing.action(new P3Action$Blink(recordingWant, List.copyOf(recorded), relative, recordedStart));
               int held = 0;

               for (TickBlink$Move move : recorded) {
                  Input captured = move.input();
                  if (captured.forward() || captured.backward() || captured.left() || captured.right() || captured.jump()) {
                     held++;
                  }
               }

               Chat.send("Blink recorded.");
               Logger.info(
                  String.format(
                     Locale.ROOT, "p3 blink recorded, ticks=%d keyed=%d blocks=%.1f idle=%d driven=%d", recorded.size(), held, travelled, idled, driven
                  )
               );
               if (held == 0) {
                  Chat.warn("No movement key was held while recording, so this blink will not move you.");
               } else if (travelled > 8.0) {
                  Chat.warn(String.format(Locale.ROOT, "This blink covers %.1f blocks, more than the %.0f we've tested. Shorten it.", travelled, 8.0));
               }

               stopRecording(false);
               return true;
            }
         }
      }
   }

   public static void stopRecording(boolean announce) {
      if (announce && recordingRing != null) {
         Chat.send("Blink recording cancelled.");
         Logger.info("p3 blink recording cancelled, recorded=" + recorded.size() + " want=" + recordingWant);
      }

      recordingRing = null;
      recordingWant = 0;
      recorded.clear();
      path.clear();
      idled = 0;
      driven = 0;
      lastSample = null;
      travelled = 0.0;
   }

   public static boolean begin(P3Ring ring, P3Action$Blink blink) {
      firing = blink;
      firingCentre = ring.centre();
      if (!blink.recorded()) {
         P3Walk.release();
         Chat.send("A blink ring has nothing recorded. Add it again and run the path.");
         return false;
      } else {
         TickBlinkModule module = TickBlinkModule.I;
         if (module != null && module.blinkTwo()) {
            P3Walk.release();
            packetJob = true;
            pending = List.of();
            want = blink.ticks();
            waited = 0;
            PacketBlink.hold(P3Blink.class);
            phase = P3Blink.Phase.HOLDING;
            return true;
         } else {
            packetJob = false;
            if (blink.ticks() > 26) {
               Chat.send("A blink ring is too long to run. Shorten it.");
               Logger.info("p3 blink ring over the engine ceiling, ticks=" + blink.ticks() + " max=26");
               return false;
            } else {
               int cap = TickBlink.blinkCap();
               if (cap > 0 && cap < blink.ticks()) {
                  Chat.send("A blink ring is longer than Blink's Blink Ticks (" + blink.ticks() + " vs " + cap + "). Raise it or shorten the ring.");
                  return false;
               } else if (!takeTheEngine()) {
                  return false;
               } else {
                  pending = blink.route();
                  want = blink.ticks();
                  waited = 0;
                  raisedTo = 0;
                  raiseDepth();
                  LocalPlayer self = Minecraft.getInstance().player;
                  firingStart = P3BlinkSteer.enabled && self != null ? P3BlinkSteer.start(self, firingCentre, blink) : null;
                  if (shortOfTheStart()) {
                     approached = 0;
                     phase = P3Blink.Phase.APPROACHING;
                     return true;
                  } else {
                     return takeTheBody();
                  }
               }
            }
         }
      }
   }

   private static boolean takeTheBody() {
      P3Walk.release();
      if (ready() && breakerInHand(want)) {
         phase = P3Blink.Phase.READY;
         return true;
      } else {
         P3Freeze.hold();
         Debug.chat(
            "autop3",
            "blink ring: bank "
               + TickBlink.charge()
               + "/"
               + want
               + (TickBlink.cooldownLeft() > 0L ? ", cooldown " + TickBlink.cooldownLeft() + "ms" : "")
               + (TickBlink.charge() >= want && TickBlink.settleTicksLeft() > 0 ? ", settling " + TickBlink.settleTicksLeft() + " tick(s)" : "")
               + " — frozen until it can fire"
         );
         phase = P3Blink.Phase.CHARGING;
         return true;
      }
   }

   private static boolean takeTheEngine() {
      if (TickBlink.enabled() && !TickBlink.borrowed() && !TickBlink.funding() && !TickBlink.npcMode()) {
         borrowedEngine = false;
         return true;
      } else if (!TickBlink.borrow("Auto P3")) {
         P3Walk.release();
         Logger.info("p3 blink ring skipped, refused=" + TickBlink.borrowRefusal());
         Chat.warn("Blink ring skipped: Blink is busy with something else.");
         Logger.info("p3 blink ring refused the engine: " + TickBlink.borrowRefusal());
         return false;
      } else {
         borrowedEngine = true;
         return true;
      }
   }

   private static void handBackEngine(String why) {
      if (borrowedEngine) {
         borrowedEngine = false;
         TickBlink.handBack("Auto P3", why);
      }
   }

   private static void raiseDepth() {
      int depth = TickBlink.maxCharge();
      if (depth < want) {
         TickBlink.setMaxCharge(want);
         if (raisedTo != want) {
            raisedTo = want;
            Logger.info("p3 blink ring raised the bank depth, from=" + depth + " to=" + want);
         }
      }
   }

   private static boolean ready() {
      return TickBlink.charge() >= want && TickBlink.cooldownLeft() <= 0L && TickBlink.settled();
   }

   public static Vec3 landed() {
      return landed;
   }

   public static void benchForgetLanding() {
      landed = null;
   }

   public static double landedSpeed() {
      return landedSpeed;
   }

   public static boolean onTick() {
      if (resumingAfterABlock) {
         return resumeThroughTheWall();
      } else if (phase == P3Blink.Phase.OFF) {
         return true;
      } else if (phase == P3Blink.Phase.READY) {
         return false;
      } else if (phase != P3Blink.Phase.APPROACHING) {
         if (phase == P3Blink.Phase.HOLDING) {
            if (++waited >= want) {
               phase = P3Blink.Phase.READY;
            }

            return false;
         } else {
            raiseDepth();
            if (!P3Freeze.holding()) {
               Logger.info("p3 blink ring stopped charging, charge=" + TickBlink.charge() + " want=" + want + " reason=freeze released");
               handBackEngine("the freeze was released");
               phase = P3Blink.Phase.OFF;
               return true;
            } else {
               boolean ready = ready();
               if (ready && breakerInHand(want)) {
                  P3Freeze.release();
                  phase = P3Blink.Phase.READY;
                  return false;
               } else if (++waited > 34) {
                  if (ready) {
                     Chat.warn("Blink ring skipped: the Dungeonbreaker never reached your hand. Is something holding its slot?");
                  } else if (TickBlink.cooldownLeft() <= 0L && TickBlink.charge() < want) {
                     Chat.warn("Blink ring skipped: Blink wasn't ready in time.");
                  }

                  Logger.warn(
                     "autop3 blink charge timed out, charge="
                        + TickBlink.charge()
                        + " want="
                        + want
                        + " armed="
                        + TickBlink.enabled()
                        + " borrowed="
                        + borrowedEngine
                        + " cooldown="
                        + TickBlink.cooldownLeft()
                        + "ms breakerReady="
                        + ready
                  );
                  P3Freeze.release();
                  handBackEngine("the charge timed out");
                  phase = P3Blink.Phase.OFF;
                  return true;
               } else {
                  return false;
               }
            }
         }
      } else {
         raiseDepth();
         if (!shortOfTheStart() || ++approached > 4) {
            takeTheBody();
         }

         return false;
      }
   }

   public static boolean fire() {
      if (phase != P3Blink.Phase.READY) {
         return false;
      } else {
         phase = P3Blink.Phase.OFF;
         LocalPlayer player = Minecraft.getInstance().player;
         Vec3 from = player == null ? null : player.position();
         if (packetJob) {
            packetJob = false;
            int held = PacketBlink.charge();
            PacketBlink.release(P3Blink.class);
            TickBlink.sayUsed(held, PacketBlink.charge());
            return true;
         } else {
            List<TickBlink$Move> asked = player != null && firingStart != null ? P3BlinkSteer.steer(player, firingStart, pending) : pending;
            int moves = asked.size();
            int bank = TickBlink.charge();
            int spent = withTheBurstActing(() -> TickBlink.replay(player == null ? asked : continuous(player, asked), true));
            pending = List.of();
            if (spent > 0 && spent < moves && TickBlink.lastReplayBlocked()) {
               pending = List.copyOf(asked.subList(spent, moves));
               waitingForTheWall = 0;
               resumingAfterABlock = true;
               Logger.info("p3 blink stopped against a block, spent=" + spent + " want=" + want + " holding=" + pending.size());
               return false;
            } else {
               landed = player == null ? null : player.position();
               landedSpeed = player == null ? 0.0 : player.getDeltaMovement().horizontalDistance();
               if (AutoP3Module.carriesTheRunOn()) {
                  carry(asked, spent);
               }

               double moved = 0.0;
               if (player != null && from != null) {
                  Vec3 to = player.position();
                  moved = Math.hypot(to.x - from.x, to.z - from.z);
               }

               if (spent == 0) {
                  Logger.info("p3 blink refused, moves=" + moves + " bank=" + bank + " status=" + TickBlink.status());
               } else {
                  Logger.info(
                     String.format(
                        Locale.ROOT,
                        "p3 blink fired, spent=%d want=%d bank=%d moved=%.2f%s",
                        spent,
                        want,
                        bank,
                        moved,
                        moved < 0.5 ? " (barely moved: the recording is empty or was taken standing still)" : ""
                     )
                  );
               }

               handBackEngine(spent == 0 ? "the burst was refused" : "the ring fired");
               return true;
            }
         }
      }
   }

   private static boolean shortOfTheStart() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (P3BlinkSteer.enabled && player != null && firingStart != null) {
         Vec3 velocity = player.getDeltaMovement();
         double speed = Math.hypot(velocity.x, velocity.z);
         if (speed < 0.05) {
            return false;
         } else {
            Vec3 start = firingStart.pos();
            double along = ((start.x - player.getX()) * velocity.x + (start.z - player.getZ()) * velocity.z) / speed;
            double recordedAlong = (firingStart.vel().x * velocity.x + firingStart.vel().z * velocity.z) / speed;
            return along > 0.01 && along < 3.0 && (speed - recordedAlong) * 2.0 < along;
         }
      } else {
         return false;
      }
   }

   private static List<TickBlink$Move> continuous(LocalPlayer player, List<TickBlink$Move> route) {
      List<TickBlink$Move> out = new ArrayList(route.size());
      float last = RotationUtils.wireYaw(player);

      for (TickBlink$Move move : route) {
         last = RotationUtils.unwrap(move.yaw(), last);
         out.add(new TickBlink$Move(last, move.pitch(), move.input()));
      }

      return out;
   }

   private static int withTheBurstActing(IntSupplier replay) {
      Integer breaker = DungeonBreakerAuraModule.burstSlot();
      if (breaker != null) {
         SilentSwap.useSlot(breaker, "Dungeon Breaker Aura", () -> {});
         SilentSwap.applyPending();
      }

      TickBlink.setBurstClearer(DungeonBreakerAuraModule::breakWhatIsInReach);

      int var2;
      try {
         var2 = replay.getAsInt();
      } finally {
         TickBlink.setBurstClearer(null);
      }

      return var2;
   }

   private static boolean breakerInHand(int ticks) {
      Integer breaker = DungeonBreakerAuraModule.burstSlot();
      Minecraft minecraft = Minecraft.getInstance();
      if (breaker != null && minecraft.gameMode != null && DungeonBreakerAuraModule.markedNear(ticks * 2.0 + 6.0)) {
         boolean held = ((MultiPlayerGameModeAccessor)minecraft.gameMode).getCarriedIndex() == breaker;
         SilentSwap.useSlot(breaker, "Dungeon Breaker Aura", () -> ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem());
         if (!held) {
            Debug.chat("autop3", "blink ring: Dungeonbreaker in hand this tick, the burst digs on the next");
         }

         return held;
      } else {
         return true;
      }
   }

   private static void carry(List<TickBlink$Move> route, int spent) {
      carried = null;
      int ran = Math.min(spent, route.size());
      if (ran > 0) {
         if (!ownHands()) {
            Input last = ((TickBlink$Move)route.get(ran - 1)).input();
            if (last.forward() || last.backward() || last.left() || last.right()) {
               carried = new Input(last.forward(), last.backward(), last.left(), last.right(), false, last.shift(), last.sprint());
               carryUntilMs = System.currentTimeMillis() + 2000L;
               Debug.chat("autop3", "blink ring: carrying the run on for 2000ms");
            }
         }
      }
   }

   private static boolean ownHands() {
      Options options = Minecraft.getInstance().options;
      return options == null
         ? false
         : options.keyUp.isDown() || options.keyDown.isDown() || options.keyLeft.isDown() || options.keyRight.isDown() || options.keyJump.isDown();
   }

   public static Input inputOverride(Input current) {
      if (carried == null) {
         return null;
      } else if (System.currentTimeMillis() >= carryUntilMs) {
         carried = null;
         return null;
      } else if (ownHands()) {
         carried = null;
         return null;
      } else {
         return carried;
      }
   }

   public static boolean carrying() {
      return carried != null;
   }

   public static Input carriedInput() {
      return carried;
   }

   private static boolean resumeThroughTheWall() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && !pending.isEmpty()) {
         if (++waitingForTheWall > 40) {
            Logger.info("p3 blink gave up on the wall, ticks=" + pending.size() + " waited=2000ms");
            resumingAfterABlock = false;
            pending = List.of();
            handBackEngine("gave up on the wall");
            return true;
         } else {
            List<TickBlink$Move> asked = pending;
            if (!TickBlink.settled()) {
               return false;
            } else if (!breakerInHand(asked.size())) {
               return false;
            } else {
               int spent = withTheBurstActing(() -> TickBlink.replay(continuous(player, asked), true));
               if (spent <= 0) {
                  return false;
               } else {
                  landed = player.position();
                  landedSpeed = player.getDeltaMovement().horizontalDistance();
                  if (spent < asked.size() && TickBlink.lastReplayBlocked()) {
                     pending = List.copyOf(asked.subList(spent, asked.size()));
                     return false;
                  } else {
                     if (AutoP3Module.carriesTheRunOn()) {
                        carry(asked, spent);
                     }

                     Logger.info("p3 blink finished through the wall, spent=" + spent);
                     resumingAfterABlock = false;
                     pending = List.of();
                     handBackEngine("the ring fired through the wall");
                     return true;
                  }
               }
            }
         }
      } else {
         resumingAfterABlock = false;
         pending = List.of();
         handBackEngine("nothing left to replay");
         return true;
      }
   }

   public static void reset() {
      carried = null;
      P3Freeze.release();
      if (packetJob) {
         packetJob = false;
         PacketBlink.release(P3Blink.class);
      }

      handBackEngine("the job was reset");
      phase = P3Blink.Phase.OFF;
      pending = List.of();
      firing = null;
      firingStart = null;
      want = 0;
      waited = 0;
      resumingAfterABlock = false;
      waitingForTheWall = 0;
      stopRecording(true);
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
      OFF,
      APPROACHING,
      CHARGING,
      HOLDING,
      READY;
   }
}
