package com.notmeower.client.impl.dungeon.bloodblink;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventBus;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.autoroute.WithoutBlocks;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.PathfinderWarps.Hop;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.etherpath.transmit.TransmitTrips;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Tile;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.bloodblink.BloodBlink.Perch;
import com.notmeower.client.impl.dungeon.bloodblink.BloodBlink.Step;
import com.notmeower.client.impl.dungeon.bloodblink.BloodTarget.Source;
import com.notmeower.client.impl.dungeon.bloodblink.CeilingExit.Plan;
import com.notmeower.client.impl.dungeon.bloodblink.CeilingExit.Stage;
import com.notmeower.client.impl.dungeon.bloodblink.DoorPerch.Press;
import com.notmeower.client.impl.dungeon.bloodblink.DoorPerch.Warp;
import com.notmeower.client.impl.dungeon.bloodblink.FloorEntry.Cut;
import com.notmeower.client.impl.dungeon.bloodblink.RoofHops.Crossing;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.dungeons.BloodBlinkModule;
import com.notmeower.client.impl.modules.dungeons.DungeonBreakerAuraModule;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.MelonBreak;
import com.notmeower.client.impl.utils.DeathTick;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.InstantTransmission;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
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
public final class BloodBlink {
   public static final Map<Integer, BlockPos> START = Map.of(
      77375583, new BlockPos(15, 90, 41), -47045487, new BlockPos(15, 90, 42), -16485885, new BlockPos(21, 82, 2)
   );
   public static final Map<Integer, BlockPos> HIGH_START = Map.of(-16485885, new BlockPos(20, 90, 13));
   static final Map<Integer, BlockPos> INNER_START = Map.of(77375583, new BlockPos(13, 92, 20), -47045487, new BlockPos(13, 92, 21));
   private static final int INNER_AFTER = 20;
   private static boolean timedHere;
   private static BlockPos fallbackStart;
   private static Plan fallbackExit;
   private static final Pattern MORT = Pattern.compile("\\[NPC] Mort: Here, I found this map when I first entered the dungeon\\.");
   private static final Pattern MORT_ORB = Pattern.compile("\\[NPC] Mort: Right-click the Orb for spells, and Left-click \\(or Drop\\) to use your Ultimate!");
   private static final int ORB_AFTER_COUNTDOWN = 10;
   private static final String COUNTDOWN_END = "Starting in 1 second.";
   private static final String MYSTICAL_FORCE = "mystical force";
   private static final Pattern COLOUR_CODE = Pattern.compile("§.");
   private static final int START_FALLBACK_TICKS = 30;
   private static final int LOCATE_TICKS = 200;
   private static final int STAGE_TICKS = 60;
   private static final int CROUCH_SETTLE_TICKS = 5;
   private static final int STAGE_TRIES = 2;
   private static final int MAX_LEGS = 60;
   private static final int LANDING_SLACK = 3;
   private static final int ROOF_HOPS = 2;
   private static final int LEG_TICKS = 100;
   private static final int CUT_TICKS = 60;
   private static final int FALL_TICKS = 120;
   private static final int CUT_EXPOSURE = 16;
   private static final int MELON_EXPOSURE = 8;
   private static final int MELON_TICKS = 60;
   private static final int EXIT_TICKS = 1;
   private static final int BUDGET_SLACK = 3;
   private static final int REPLY_TICKS = 3;
   private static final int CROSS_TICKS = 3;
   private static final int RETRY_TICKS = 10;
   private static final int PULSE_AT = 10;
   private static final int ROOF_WARPS_PER_TICK = 8;
   private static final int ROOF_WORK_TICKS = 24;
   private static final int TARGET_EVERY = 20;
   private static final int CROSS_TARGET_EVERY = 2;
   private static final int HOLD_LOOK_EVERY = 2;
   private static final int HOLD_TICKS = 40;
   private static final int DIVE_EXPOSURE = 18;
   private static final int MAX_RISES = 4;
   private static final int PULSE_LANDING = 1;
   private static final int PERCH_TICKS = 60;
   private static final int PERCH_WAIT_TICKS = 320;
   private static final int ROOF_DROP = 10;
   private static final int MOVED_AWAY = 24;
   private static final int DEEPEST_CUT = 11;
   private static final BloodBlink.Pump LISTENER = new BloodBlink.Pump();
   private static Step step;
   private static int stepSince;
   private static int startedAt;
   private static BlockPos start;
   private static Plan exit;
   private static int stage;
   private static int stageTries;
   private static boolean stageSent;
   private static int stageCarried;
   private static boolean stageOver;
   private static String stageFailure;
   private static int crouchSince = -1;
   private static int groundTicks;
   private static BloodTarget target;
   private static int targetAt = -1000;
   private static boolean targetFixed;
   private static int holdingSince = -1;
   private static BlockPos stuckAt;
   private static BlockPos stuckGoal;
   private static int stuckLoaded = -1;
   private static boolean stuckGrounded;
   private static String stuckWhy;
   private static BlockPos lookedFrom;
   private static BlockPos noPerchFrom;
   private static BlockPos noPerchTop;
   private static BlockPos crossFrom;
   private static List<BlockPos> crossExpect = new ArrayList();
   private static int legs;
   private static int melonSolid;
   private static boolean holeSent;
   private static boolean holeOver;
   private static String holeFailure;
   private static int holeTries;
   private static Cut cut;
   private static int digsLeft;
   private static boolean bailed;
   private static boolean coverRefused;
   private static int breakerSlot = -1;
   private static int breakerSince = -1;
   private static int slotBefore = -1;
   private static boolean crouchHeld;
   private static int hops;
   private static int windowSince = -1;
   private static Perch perch;
   private static BlockPos doorTop;
   private static int perchRoof;
   private static int perchSince;
   private static boolean pressSent;
   private static boolean pressOver;
   private static String pressFailure;
   private static int rises;
   private static int perchHops;
   private static int countdownAt = -1;
   private static boolean runStarted;
   private static boolean triedHere;
   private static boolean roofRefusesDigs;
   private static String lastOutcome;
   private static boolean lastGotIn;
   private static int mortTick = -1;
   private static int perTickBefore = -1;
   private static boolean fundBefore;
   private static int maxInFlightBefore;
   private static final int FROZEN_TICKS = 20;
   private static int frozenSince = -1;
   private static boolean loadWaitSaid;
   private static boolean startWaitSaid;
   private static BlockPos spawnFloor;
   private static final int LATE_START_TICKS = 40;
   private static final int ENTRANCE_LOOK_EVERY = 10;
   private static final int AUTO_REFUSAL_TICKS = 60;
   private static int autoAskedAt = -1;
   private static int entranceLookAt = -1000;
   private static boolean autoRefusalSaid;
   private static final int LAND_WAIT_TICKS = 40;
   private static int landWaitSince = -1;
   private static final int START_REACH = 30;
   public static volatile boolean goEarly;
   private static BlockPos scoutAt;
   private static final int PROBE_TICKS = 8;
   private static final Map<Long, Integer> cellLoadedAt = new HashMap();
   private static int scoutCandidates;
   private static final int POST_PULSE = 5;
   private static final int LATENCY_FITTED = 2;
   public static volatile boolean hoverHeads = true;
   public static volatile int benchChainHops;
   public static volatile boolean holeWarp = true;
   private static int closedAt = -1;
   public static volatile boolean blindHops = true;
   private static final int BLIND_INSET = 8;
   private static final double BLIND_REACH = 55.0;
   private static final double BLIND_LEAST = 8.0;
   private static final double HOVER = 0.05;
   private static final int SCOUT_SLACK = 20;
   private static final int PERCH_STANCES = 6;
   private static boolean overlapSaid;

   static boolean startsTheRun(String line, int countdownAt, int now) {
      return MORT.matcher(line).matches() ? true : MORT_ORB.matcher(line).matches() && countdownAt >= 0 && now - countdownAt >= 10;
   }

   private static boolean timeStart() {
      BloodBlinkModule module = BloodBlinkModule.I;
      return module == null || module.timeStart.get();
   }

   private BloodBlink() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static boolean running() {
      return step != null;
   }

   public static boolean runStarted() {
      return runStarted;
   }

   public static String lastOutcome() {
      return lastOutcome;
   }

   public static boolean lastGotIn() {
      return lastGotIn;
   }

   public static int mortTick() {
      return mortTick;
   }

   public static Source targetSource() {
      return target == null ? null : target.source();
   }

   public static String stepName() {
      return step == null
         ? null
         : (step == Step.PERCH && perch != null ? "PERCH_" + perch : (step == Step.READY ? "READY_" + StartTiming.phaseName() : step.name()));
   }

   public static String start() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null || !(minecraft.level instanceof ClientLevel)) {
         return "not in a world";
      } else if (step != null) {
         return "already going, .bb stop first";
      } else if (!LocationUtils.isCurrentArea(Island.DUNGEON) || LocationUtils.inDungeonBoss()) {
         return "start it in a dungeon, before the run gets going";
      } else if (EtherwarpHandler.wandSlot() == null) {
         return "put an Aspect of the Void on your hotbar";
      } else if (Hotbar.slotOf("Dungeonbreaker") == null) {
         return "put a Dungeonbreaker on your hotbar";
      } else if (!WorldWarps.running() && !TransmitTrips.running() && !RouteRunner.running() && !PathfinderWarps.busy()) {
         triedHere = true;
         reset();
         step = Step.LOCATE;
         stepSince = self.tickCount;
         startedAt = self.tickCount;
         Logger.releaseTrace(true);
         Logger.info("blood blink: started, tick " + self.tickCount + ", run started=" + runStarted);
         Logger.info(environment(minecraft));
         return null;
      } else {
         return "something else is moving you, stop it first";
      }
   }

   private static String environment(Minecraft minecraft) {
      ServerData server = minecraft.getCurrentServer();
      return "blood blink: on "
         + (server == null ? "no server" : server.ip)
         + ", ping "
         + PingTracker.currentMs()
         + " ms, view distance "
         + minecraft.options.renderDistance().get()
         + ", "
         + (Dev.on() ? "dev client" : "loader build")
         + "; handlers callable: run "
         + EventBus.handlerCount(BloodBlink.Pump.class)
         + ", melon break "
         + EventBus.handlerCount(MelonBreak.class)
         + ", death tick "
         + EventBus.handlerCount(DeathTick.class)
         + ", world warps "
         + WorldWarps.pumpHandlers()
         + ", dungeon breaker "
         + EventBus.handlerCount(DungeonBreakerAuraModule.class);
   }

   public static String benchFrom(BlockPos standOn, BlockPos cutAt) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         ClientLevel var5 = minecraft.level;
         if (var5 instanceof ClientLevel && step == null) {
            reset();
            start = standOn;
            exit = CeilingExit.of(var5, standOn);
            if (!exit.ok()) {
               return exit.failure();
            }

            target = new BloodTarget(null, cutAt.atY(0), cutAt, cutAt, null, Source.ROOF, "given by the bench");
            targetFixed = true;
            runStarted = true;
            step = Step.TO_START;
            stepSince = self.tickCount;
            startedAt = self.tickCount;
            Logger.releaseTrace(true);
            Logger.info(
               "blood blink: bench start on "
                  + standOn.toShortString()
                  + ", "
                  + exit.stages().size()
                  + " stage(s), "
                  + exit.allDigs().size()
                  + " digs, in through the melon at "
                  + cutAt.toShortString()
            );
            arrivedAtStart(self);
            return step == null ? "stopped" : null;
         }
      }

      return "not now";
   }

   public static String stop() {
      if (step == null) {
         return "not going";
      } else {
         finish("stopped", false);
         return null;
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static String status() {
      if (step == null) {
         return "idle";
      } else {
         return switch (step.ordinal()) {
            case 0 -> "finding the Entrance";
            case 1 -> "timing the start with Mort";
            case 2 -> "going to the way out";
            case 3 -> (target != null ? "ready" : "looking for the Blood room") + ", going up when the run starts";
            case 4 -> "going up, stage " + (stage + 1) + " of " + exit.stages().size();
            case 5 -> "crossing the roof";
            case 6 -> {
               switch (perch.ordinal()) {
                  case 0:
                     yield "dropping into the doorway";
                  case 1:
                     yield "landing on the door";
                  case 2:
                     yield "on the door, waiting for Blood to render";
                  case 3:
                     yield "climbing back out of the doorway";
                  case 4:
                     yield "getting back onto the roof";
                  default:
                     throw new MatchException(null, null);
               }
            }
            case 7 -> "breaking the melon";
            case 8 -> "dropping in";
            case 9 -> "cutting into the room";
            case 10 -> "dropping in";
            default -> throw new MatchException(null, null);
         };
      }
   }

   private static void reset() {
      if (perTickBefore < 0) {
         perTickBefore = PathfinderWarps.perTick;
         maxInFlightBefore = PathfinderWarps.maxInFlight;
         fundBefore = PathfinderWarps.fundSplits;
      }

      PathfinderWarps.perTick = 8;
      PathfinderWarps.maxInFlight = 8;
      PathfinderWarps.wholeBursts = true;
      PathfinderWarps.fundSplits = false;
      start = null;
      exit = null;
      fallbackStart = null;
      fallbackExit = null;
      timedHere = false;
      stage = 0;
      stageTries = 0;
      stageSent = false;
      stageOver = false;
      stageFailure = null;
      crouchSince = -1;
      target = null;
      targetAt = -1000;
      targetFixed = false;
      holdingSince = -1;
      stuckAt = null;
      stuckGoal = null;
      stuckLoaded = -1;
      stuckGrounded = false;
      stuckWhy = null;
      lookedFrom = null;
      noPerchFrom = null;
      noPerchTop = null;
      closedAt = -1;
      scoutAt = null;
      startWaitSaid = false;
      loadWaitSaid = false;
      landWaitSince = -1;
      frozenSince = -1;
      spawnFloor = null;
      crossFrom = null;
      crossExpect = new ArrayList();
      legs = 0;
      melonSolid = 0;
      holeSent = false;
      holeOver = false;
      holeFailure = null;
      holeTries = 0;
      cut = null;
      digsLeft = 0;
      cellLoadedAt.clear();
      bailed = false;
      coverRefused = false;
      breakerSlot = -1;
      breakerSince = -1;
      slotBefore = -1;
      hops = 0;
      windowSince = -1;
      perch = null;
      doorTop = null;
      perchRoof = 0;
      perchSince = 0;
      pressSent = false;
      pressOver = false;
      pressFailure = null;
      rises = 0;
      perchHops = 0;
      overlapSaid = false;
   }

   private static void to(Step next, LocalPlayer self) {
      Logger.info(
         "blood blink: "
            + step
            + " -> "
            + next
            + ", tick "
            + self.tickCount
            + ", "
            + (self.tickCount - startedAt)
            + " ticks in, at "
            + self.blockPosition().toShortString()
            + ", death tick "
            + DeathTick.ticksLeft()
      );
      if (next == Step.CROSS && step != Step.CROSS) {
         crossFrom = self.blockPosition();
      }

      step = next;
      stepSince = self.tickCount;
   }

   private static void finish(String outcome, boolean done) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      Step was = step;
      Logger.info(
         "blood blink: over at "
            + was
            + (self == null ? "" : ", " + (self.tickCount - startedAt) + " ticks in, at " + self.blockPosition().toShortString())
            + ", death tick "
            + DeathTick.ticksLeft()
            + ", "
            + (target == null ? "no Blood room found" : target.describe())
            + ", legs "
            + legs
            + (cut == null ? "" : ", cut " + digsLeft + " of " + cut.depth() + " digs left")
            + ": "
            + outcome
      );
      step = null;
      lastOutcome = outcome;
      lastGotIn = done && outcome.startsWith("you're in");
      if (perTickBefore >= 0) {
         PathfinderWarps.perTick = perTickBefore;
         PathfinderWarps.maxInFlight = maxInFlightBefore;
         PathfinderWarps.wholeBursts = false;
         PathfinderWarps.fundSplits = fundBefore;
         perTickBefore = -1;
      }

      if (crouchHeld) {
         PathfinderWarps.holdCrouch(false);
         crouchHeld = false;
      }

      if (PathfinderWarps.holdsHands()) {
         PathfinderWarps.cancel();
      }

      StartTiming.stop();
      if (!done) {
         if (was == Step.CROSS && RouteRunner.running()) {
            RouteRunner.cancel();
         }

         if ((was == Step.TO_START || was == Step.CROSS) && WorldWarps.running()) {
            WorldWarps.stop();
         }
      }

      MelonBreak.cancel();
      if (self != null && slotBefore >= 0 && slotBefore != self.getInventory().getSelectedSlot()) {
         self.getInventory().setSelectedSlot(slotBefore);
      }

      slotBefore = -1;
      Chat.send("Blood Blink: " + outcome + ".");
      Logger.releaseTrace(false);
   }

   private static void give(String what) {
      finish(
         "stopped: " + what + (target == null ? ". It never found the Blood room" : (Dev.on() ? ". It was going by " + target.source().words() : "")), false
      );
   }

   private static void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String line = COLOUR_CODE.matcher(event.getMessage()).replaceAll("").trim();
         LocalPlayer self = Minecraft.getInstance().player;
         StartTiming.onChat(line, self);
         if ("Starting in 1 second.".equals(line) && self != null) {
            countdownAt = self.tickCount;
         } else if (!runStarted && self != null && startsTheRun(line, countdownAt, self.tickCount)) {
            runStarted = true;
            mortTick = self.tickCount;
            Logger.info("blood blink: the run started (Mort), tick " + self.tickCount);
         } else if (!runStarted && MORT_ORB.matcher(line).matches()) {
            Logger.info(
               "blood blink: Mort's Orb line during the countdown, which is his chatter and not the start, tick " + (self == null ? -1 : self.tickCount)
            );
         } else if (line.contains("mystical force")) {
            if (!roofRefusesDigs) {
               roofRefusesDigs = true;
               Logger.info("blood blink: Hypixel refused a dig (\"" + line + "\"), so the roof is no shelter on this floor");
            }

            if (step == Step.CUT) {
               give("Hypixel won't let that roof be broken, so there was nowhere to get out of the pulse's way");
            }
         }
      }
   }

   private static void onWorld(WorldEvent event) {
      StartTiming.reset();
      countdownAt = -1;
      runStarted = false;
      mortTick = -1;
      triedHere = false;
      roofRefusesDigs = false;
      autoAskedAt = -1;
      entranceLookAt = -1000;
      autoRefusalSaid = false;
      if (step != null) {
         finish("stopped, you left the dungeon", false);
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         ClientLevel var4 = minecraft.level;
         if (var4 instanceof ClientLevel) {
            if (!runStarted && countdownAt >= 0 && self.tickCount - countdownAt >= 30) {
               runStarted = true;
               Logger.info("blood blink: the run taken as started, 30 ticks after the countdown, no Mort line");
            }

            if (step == null) {
               autoStart(self);
               return;
            }

            if (self.isDeadOrDying()) {
               Logger.info(
                  "blood blink: died at "
                     + step
                     + ", death tick "
                     + DeathTick.ticksLeft()
                     + " of 40, at "
                     + self.blockPosition().toShortString()
                     + ", "
                     + (self.tickCount - startedAt)
                     + " ticks in"
               );
               finish(step == Step.FALL ? "you died on the way down" : "stopped, you died on the roof", false);
               return;
            }

            groundTicks = self.onGround() ? groundTicks + 1 : 0;
            if (crouchHeld && !PathfinderWarps.crouchHeld()) {
               PathfinderWarps.holdCrouch(true);
               crouchSince = self.tickCount;
               Logger.info("blood blink: the held crouch had been let go by something else; taken again, tick " + self.tickCount);
            }

            switch (step.ordinal()) {
               case 0:
                  locate(var4, self);
                  break;
               case 1:
                  readyUp(var4, self);
                  break;
               case 2:
                  toStart(self);
                  break;
               case 3:
                  waitForRun(var4, self);
                  break;
               case 4:
                  climb(var4, self);
                  break;
               case 5:
                  cross(var4, self);
                  break;
               case 6:
                  perching(var4, self);
                  break;
               case 7:
                  breakingMelon(self);
                  break;
               case 8:
                  dropping(self);
                  break;
               case 9:
                  cutIn(var4, self);
                  break;
               case 10:
                  falling(self);
            }

            return;
         }
      }
   }

   private static void autoStart(LocalPlayer self) {
      BloodBlinkModule module = BloodBlinkModule.I;
      if (module != null && module.isEnabled() && !triedHere) {
         if (!runStarted || mortTick >= 0 && self.tickCount - mortTick <= 40) {
            if (autoAskedAt < 0) {
               autoAskedAt = self.tickCount;
            }

            boolean area = LocationUtils.isCurrentArea(Island.DUNGEON) && !LocationUtils.inDungeonBoss();
            Room here = DungeonScanner.current();
            boolean entrance = here != null && here.data().type() == RoomType.ENTRANCE && here.located();
            if (area && !entrance && self.tickCount - entranceLookAt >= 10) {
               entranceLookAt = self.tickCount;
               entrance = entranceUnder(self);
            }

            if (area && entrance) {
               String refused = start();
               if (refused != null) {
                  Chat.send("Blood Blink: " + refused + ".");
               }

               triedHere = true;
            } else {
               if (!autoRefusalSaid && self.tickCount - autoAskedAt > 60) {
                  autoRefusalSaid = true;
                  Logger.info(
                     "blood blink: not starting itself yet, in the dungeon="
                        + LocationUtils.isCurrentArea(Island.DUNGEON)
                        + ", boss="
                        + LocationUtils.inDungeonBoss()
                        + ", room="
                        + (here == null ? "none" : here.data().name() + (here.located() ? "" : " (not oriented)"))
                        + ", at "
                        + self.blockPosition().toShortString()
                  );
               }
            }
         }
      }
   }

   private static boolean unfreeze(ClientLevel level, LocalPlayer self) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      boolean loaded = connection == null || connection.hasClientLoaded();
      if (loaded && WorldSlab.chunkLoaded(level, self.getBlockX(), self.getBlockZ())) {
         frozenSince = -1;
         return false;
      } else if (frozenSince < 0) {
         frozenSince = self.tickCount;
         return false;
      } else if (self.tickCount - frozenSince >= 20 && spawnFloor != null && !WorldWarps.running() && !PathfinderWarps.busy()) {
         Logger.info(
            "blood blink: the body has not been ticked at the start in "
               + (self.tickCount - frozenSince)
               + " ticks (world loaded "
               + loaded
               + ", chunk here "
               + WorldSlab.chunkLoaded(level, self.getBlockX(), self.getBlockZ())
               + "), frozen at "
               + self.position()
               + ", stepping off to "
               + spawnFloor.toShortString()
               + " and back"
         );
         frozenSince = -1;
         to(Step.TO_START, self);
         String refused = WorldWarps.start(spawnFloor, WorldWarps::show, false, () -> {
            LocalPlayer now = Minecraft.getInstance().player;
            if (step == Step.TO_START && now != null) {
               arrivedAtStart(now);
            }
         });
         if (refused != null) {
            Logger.info("blood blink: the step off was refused: " + refused);
         } else {
            WorldWarps.quiet();
         }

         return true;
      } else {
         return false;
      }
   }

   private static boolean entranceUnder(LocalPlayer self) {
      DungeonMap.scan(self.level());
      BlockPos cell = DungeonScanner.cellCentre((int)Math.floor(self.getX()), (int)Math.floor(self.getZ()));

      for (Room room : DungeonMap.rooms()) {
         if (room.data().type() == RoomType.ENTRANCE && room.located() && room.cells().contains(cell)) {
            return true;
         }
      }

      return false;
   }

   private static void locate(ClientLevel level, LocalPlayer self) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection != null && !connection.hasClientLoaded()) {
         if (!loadWaitSaid) {
            loadWaitSaid = true;
            Logger.info("blood blink: waiting for the client to finish loading the world before going to the start");
         }

         if (self.tickCount - stepSince > 200) {
            finish("stopped, the world never finished loading", false);
         }
      } else {
         if (spawnFloor == null) {
            for (int down = 1; down <= 6 && spawnFloor == null; down++) {
               BlockPos below = self.blockPosition().below(down);
               if (!level.getBlockState(below).isAir()) {
                  spawnFloor = Etherwarps.support(level, below);
               }
            }
         }

         DungeonMap.scan(level);
         Room entrance = null;

         for (Room room : DungeonMap.rooms()) {
            if (room.data().type() == RoomType.ENTRANCE && room.located()) {
               entrance = room;
            }
         }

         if (entrance == null) {
            if (self.tickCount - stepSince > 200) {
               finish("stopped, couldn't find the Entrance", false);
            }
         } else {
            int core = DungeonScanner.coreAt(level, (BlockPos)entrance.cells().get(0));
            BlockPos relative = (BlockPos)START.get(core);
            if (relative == null) {
               Logger.info("blood blink: Entrance core " + core + " is not one of " + START.keySet());
               finish("stopped, this Entrance isn't one it knows the way out of", false);
            } else {
               start = entrance.toWorld(relative);
               if (!WorldSlab.chunkLoaded(level, start.getX(), start.getZ())) {
                  BlockPos innerRel = (BlockPos)INNER_START.get(core);
                  BlockPos inner = innerRel == null ? null : entrance.toWorld(innerRel);
                  if (inner != null
                     && self.tickCount - stepSince > 20
                     && WorldSlab.chunkLoaded(level, inner.getX(), inner.getZ())
                     && inner.equals(Etherwarps.support(level, inner))
                     && CeilingExit.of(level, inner).ok()) {
                     Logger.info(
                        "blood blink: the start "
                           + start.toShortString()
                           + "'s chunk has not come in after "
                           + (self.tickCount - stepSince)
                           + " ticks; starting from "
                           + level.getBlockState(inner).getBlock().getName().getString()
                           + " at "
                           + inner.toShortString()
                           + " (rel "
                           + innerRel.toShortString()
                           + ") inside the floor instead"
                     );
                     start = inner;
                  }
               }

               if (!WorldSlab.chunkLoaded(level, start.getX(), start.getZ())) {
                  if (timeStart() && !timedHere && !runStarted && !goEarly && !StartTiming.alreadyGood() && StartTiming.begin(level, self)) {
                     timedHere = true;
                     start = null;
                     to(Step.READY, self);
                  } else {
                     if (!startWaitSaid) {
                        startWaitSaid = true;
                        Logger.info("blood blink: the start " + start.toShortString() + "'s chunk is not here yet, waiting for it");
                     }

                     if (self.tickCount - stepSince > 200) {
                        finish("stopped, the way out never loaded", false);
                     }
                  }
               } else {
                  if (Etherwarps.support(level, start) == null) {
                     BlockPos found = findStart(level, (BlockPos)entrance.cells().get(0), relative.getY());
                     if (found != null) {
                        Logger.info(
                           "blood blink: the start "
                              + start.toShortString()
                              + " (rel "
                              + relative.toShortString()
                              + ", core "
                              + core
                              + ") is "
                              + level.getBlockState(start)
                              + "; found the slab at "
                              + found.toShortString()
                              + " instead"
                        );
                        start = found;
                     }
                  }

                  if (Etherwarps.support(level, start) == null) {
                     Logger.info(
                        "blood blink: the start "
                           + start.toShortString()
                           + " (rel "
                           + relative.toShortString()
                           + ", core "
                           + core
                           + ") is "
                           + level.getBlockState(start)
                           + ", not a block to stand on"
                     );
                     finish("stopped, the way out isn't where it should be", false);
                  } else {
                     exit = CeilingExit.of(level, start);
                     fallbackStart = null;
                     fallbackExit = null;
                     BlockPos high = (BlockPos)HIGH_START.get(core);
                     if (high != null) {
                        BlockPos up = entrance.toWorld(high);
                        Plan upPlan = WorldSlab.chunkLoaded(level, up.getX(), up.getZ()) && up.equals(Etherwarps.support(level, up))
                           ? CeilingExit.of(level, up)
                           : null;
                        if (upPlan != null && upPlan.ok() && (!exit.ok() || upPlan.stages().size() < exit.stages().size())) {
                           Logger.info(
                              "blood blink: starting from "
                                 + level.getBlockState(up).getBlock().getName().getString()
                                 + " at "
                                 + up.toShortString()
                                 + " (rel "
                                 + high.toShortString()
                                 + "), "
                                 + upPlan.stages().size()
                                 + " warp(s) and "
                                 + upPlan.allDigs().size()
                                 + " digs against "
                                 + (
                                    exit.ok()
                                       ? exit.stages().size() + " and " + exit.allDigs().size() + " from " + start.toShortString()
                                       : "none from the slab"
                                 )
                           );
                           if (exit.ok()) {
                              fallbackStart = start;
                              fallbackExit = exit;
                           }

                           start = up;
                           exit = upPlan;
                        } else {
                           Logger.info(
                              "blood blink: the higher start "
                                 + up.toShortString()
                                 + " is not there to use ("
                                 + level.getBlockState(up)
                                 + (upPlan == null ? "" : ", " + (upPlan.ok() ? upPlan.stages().size() + " warp(s)" : upPlan.failure()))
                                 + "); the slab it is"
                           );
                        }
                     }

                     if (!exit.ok()) {
                        Logger.info("blood blink: no way up from " + start.toShortString() + ": " + exit.failure());
                        Logger.info("blood blink: no way up, " + exit.failure());
                        finish("stopped, couldn't find a way up out of the Entrance", false);
                     } else {
                        StringBuilder stages = new StringBuilder();

                        for (Stage s : exit.stages()) {
                           stages.append(" [")
                              .append(s.from().toShortString())
                              .append(" dig ")
                              .append(s.digs().size())
                              .append(" -> ")
                              .append(s.onto().toShortString())
                              .append(']');
                        }

                        Logger.info(
                           "blood blink: Entrance core "
                              + core
                              + " "
                              + entrance.rotation()
                              + ", start "
                              + start.toShortString()
                              + " (rel "
                              + relative.toShortString()
                              + "), "
                              + exit.stages().size()
                              + " stage(s), "
                              + exit.allDigs().size()
                              + " digs:"
                              + stages
                        );
                        if (timeStart() && !timedHere && !runStarted && !goEarly && !StartTiming.alreadyGood() && StartTiming.begin(level, self)) {
                           timedHere = true;
                           to(Step.READY, self);
                        } else {
                           goToStart(self);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void goToStart(LocalPlayer self) {
      if (self.blockPosition().below().equals(start)) {
         landWaitSince = -1;
         arrivedAtStart(self);
      } else if (self.onGround() || landWaitSince >= 0 && self.tickCount - landWaitSince > 40) {
         if (landWaitSince >= 0) {
            Logger.info(
               "blood blink: "
                  + (self.onGround() ? "landed" : "still not down")
                  + " after "
                  + (self.tickCount - landWaitSince)
                  + " ticks, planning the way to the start from "
                  + self.blockPosition().below().toShortString()
            );
            landWaitSince = -1;
         }

         String refused = WorldWarps.start(start, WorldWarps::show, false, () -> {
            LocalPlayer now = Minecraft.getInstance().player;
            if (step == Step.TO_START && now != null) {
               arrivedAtStart(now);
            }
         });
         if (refused == null) {
            WorldWarps.quiet();
            if (step == Step.TO_START) {
               stepSince = self.tickCount;
            } else {
               to(Step.TO_START, self);
            }
         } else if (fallBack("the trip to " + start.toShortString() + " was refused: " + refused)) {
            goToStart(self);
         } else {
            finish("stopped, couldn't get to the way out: " + refused, false);
         }
      } else {
         if (landWaitSince < 0) {
            landWaitSince = self.tickCount;
            Logger.info(
               String.format(
                  Locale.ROOT, "blood blink: waiting for the body to land before planning the way to %s, feet at y %.2f", start.toShortString(), self.getY()
               )
            );
            if (step != Step.TO_START) {
               to(Step.TO_START, self);
            }
         }
      }
   }

   private static boolean fallBack(String why) {
      if (fallbackStart == null) {
         return false;
      } else {
         Logger.info("blood blink: " + why + "; starting from " + fallbackStart.toShortString() + " instead");
         start = fallbackStart;
         exit = fallbackExit;
         fallbackStart = null;
         fallbackExit = null;
         hops = 0;
         return true;
      }
   }

   private static void readyUp(ClientLevel level, LocalPlayer self) {
      if (StartTiming.tick(level, self, runStarted) != null) {
         if (start == null || exit == null) {
            to(Step.LOCATE, self);
            return;
         }

         goToStart(self);
      }
   }

   private static BlockPos findStart(ClientLevel level, BlockPos cell, int y) {
      BlockPos best = null;
      double bestFrom = Double.MAX_VALUE;

      for (int dx = -30; dx <= 30; dx++) {
         for (int dz = -30; dz <= 30; dz++) {
            BlockPos at = new BlockPos(cell.getX() + dx, y, cell.getZ() + dz);
            BlockState state = level.getBlockState(at);
            if (state.getBlock() == Blocks.NETHER_BRICK_SLAB || state.getBlock() == Blocks.STONE_BRICK_SLAB) {
               double from = (double)dx * dx + (double)dz * dz;
               if (from < bestFrom && Etherwarps.support(level, at) != null && CeilingExit.of(level, at).ok()) {
                  best = at;
                  bestFrom = from;
               }
            }
         }
      }

      return best;
   }

   private static void toStart(LocalPlayer self) {
      if (self.blockPosition().below().equals(start) && !PathfinderWarps.busy()) {
         WorldWarps.stop();
         arrivedAtStart(self);
      } else if (landWaitSince >= 0) {
         goToStart(self);
      } else {
         if (!WorldWarps.running() && !PathfinderWarps.busy() && self.tickCount - stepSince > 10) {
            stepSince = self.tickCount;
            arrivedAtStart(self);
         }
      }
   }

   private static void arrivedAtStart(LocalPlayer self) {
      if (!self.blockPosition().below().equals(start)) {
         if (hops++ < 2) {
            String refused = WorldWarps.start(start, WorldWarps::show, false, () -> {
               LocalPlayer now = Minecraft.getInstance().player;
               if (step == Step.TO_START && now != null) {
                  arrivedAtStart(now);
               }
            });
            if (refused == null) {
               WorldWarps.quiet();
               return;
            }
         }

         if (fallBack("couldn't get onto " + start.toShortString())) {
            goToStart(self);
         } else {
            finish("stopped, couldn't get onto the way out", false);
         }
      } else {
         hops = 0;
         Integer slot = Hotbar.slotOf("Dungeonbreaker");
         if (slot == null) {
            finish("stopped, put a Dungeonbreaker on your hotbar", false);
         } else {
            breakerSlot = slot;
            String axe = MelonBreak.axeToHotbar(self, breakerSlot);
            if (axe != null) {
               finish("stopped, " + axe, false);
            } else {
               slotBefore = self.getInventory().getSelectedSlot();
               holdBreaker(self);
               PathfinderWarps.holdCrouch(true);
               crouchHeld = true;
               crouchSince = self.tickCount;
               to(Step.WAIT, self);
               checkCharges(self);
               if (!runStarted) {
                  Chat.send("Blood Blink: ready, going up the moment the run starts.");
               }
            }
         }
      }
   }

   private static void checkCharges(LocalPlayer self) {
      Integer left = DungeonBreakerAuraModule.chargesLeft(self);
      int needed = exit.allDigs().size();
      Logger.info(
         "blood blink: the climb is "
            + needed
            + " digs, the melon is the axe's, and cover would be up to 11 more; the breaker shows "
            + (left == null ? "none it could read" : left)
      );
      if (left != null && left < needed) {
         Chat.send(
            "Blood Blink: your Dungeonbreaker has "
               + left
               + " charges and the way out needs about "
               + needed
               + ". Swap it for a full one before the run starts."
         );
      }
   }

   private static void holdBreaker(LocalPlayer self) {
      if (self.getInventory().getSelectedSlot() != breakerSlot) {
         self.getInventory().setSelectedSlot(breakerSlot);
      }

      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.gameMode != null && !SilentSwap.isSilent()) {
         ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
      }
   }

   private static void waitForRun(ClientLevel level, LocalPlayer self) {
      trackBreaker(self);
      trackTarget(level, self);
      if (!unfreeze(level, self)) {
         if (runStarted || goEarly) {
            int waited = self.tickCount - stepSince;
            Logger.info("blood blink: going, " + (target == null ? "no Blood room yet" : target.describe()) + ", waited " + waited + " ticks");
            if (!replanClimb(level, self, start, "the way up was read " + waited + " ticks ago")) {
               return;
            }

            to(Step.CLIMB, self);
            climb(level, self);
         }
      }
   }

   private static void trackTarget(ClientLevel level, LocalPlayer self) {
      if (exit != null) {
         if (!targetFixed && BloodTarget.improvable(level, target) && self.tickCount - targetAt >= 20) {
            targetAt = self.tickCount;
            BloodTarget found = refine(level, BloodTarget.find(level, Vec3.atCenterOf(roofTop())), Vec3.atCenterOf(roofTop()));
            if (found != null && (target == null || !found.aim().equals(target.aim()))) {
               Logger.info("blood blink: " + found.describe() + (target == null ? "" : ", was " + target.describe()));
            }

            if (found != null) {
               target = found;
            }
         }
      }
   }

   private static BlockPos crossGoal() {
      return target == null ? null : (target.complete() ? target.stand() : target.aim());
   }

   private static BloodTarget refine(ClientLevel level, BloodTarget found, Vec3 from) {
      if (found != null && found.source() != Source.MAP_WITHER) {
         return found;
      } else {
         BlockPos scout = scoutPoint(level, from);
         return scout == null
            ? found
            : new BloodTarget(null, scout.atY(0), scout, null, null, Source.UNSEEN, scoutCandidates + " cell(s) nothing has shown yet");
      }
   }

   private static BlockPos scoutPoint(ClientLevel level, Vec3 from) {
      DungeonLayout.tick();
      int now = Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.tickCount;
      List<int[]> open = new ArrayList();
      int last = 5;
      BlockPos entranceAt = BloodTarget.entranceCell();
      int[] entrance = entranceAt == null
         ? null
         : new int[]{Math.floorDiv(entranceAt.getX() - -185 + 16, 32), Math.floorDiv(entranceAt.getZ() - -185 + 16, 32)};

      for (int i = 0; i <= last; i++) {
         for (int j = 0; j <= last; j++) {
            DungeonLayout$Tile tile = DungeonLayout.tileAt(i * 2, j * 2);
            if (tile == null || !tile.present() || tile.type() == RoomType.UNKNOWN || tile.type() == RoomType.BLOOD) {
               int x = -185 + i * 32;
               int z = -185 + j * 32;
               if (WorldSlab.chunkLoaded(level, x, z)) {
                  long key = BlockPos.asLong(x, 0, z);
                  int since = (Integer)cellLoadedAt.computeIfAbsent(key, k -> now);
                  if (cellNamed(x, z) || now - since >= 8) {
                     continue;
                  }
               }

               boolean edge = i == 0 || j == 0 || i == last || j == last;
               int far = entrance == null ? 0 : Math.abs(i - entrance[0]) + Math.abs(j - entrance[1]);
               open.add(new int[]{x, z, (edge ? 2 : 1) * (1 + far)});
            }
         }
      }

      scoutCandidates = open.size();
      if (open.isEmpty()) {
         return null;
      } else if (open.size() == 1) {
         return new BlockPos(((int[])open.get(0))[0], 99, ((int[])open.get(0))[1]);
      } else {
         BlockPos best = null;
         double bestScore = -Double.MAX_VALUE;
         double keptScore = -Double.MAX_VALUE;
         int half = 16;

         for (int i = 0; i < last; i++) {
            for (int jx = 0; jx < last; jx++) {
               int cx = -185 + half + i * 32;
               int cz = -185 + half + jx * 32;
               int covered = 0;

               for (int[] cell : open) {
                  if (Math.abs(cell[0] - cx) == half && Math.abs(cell[1] - cz) == half) {
                     covered += cell[2];
                  }
               }

               if (covered != 0) {
                  double dx = cx - from.x;
                  double dz = cz - from.z;
                  double score = covered * 1000.0 - Math.sqrt(dx * dx + dz * dz);
                  if (score > bestScore) {
                     bestScore = score;
                     best = new BlockPos(cx, 99, cz);
                  }

                  if (scoutAt != null && scoutAt.getX() == cx && scoutAt.getZ() == cz) {
                     keptScore = score;
                  }
               }
            }
         }

         if (keptScore > 0.0) {
            return scoutAt;
         } else {
            scoutAt = best;
            return best;
         }
      }
   }

   private static boolean cellNamed(int x, int z) {
      for (Room room : DungeonMap.rooms()) {
         for (BlockPos cell : room.cells()) {
            if (cell.getX() == x && cell.getZ() == z) {
               return true;
            }
         }
      }

      return false;
   }

   private static String describeTarget() {
      return target == null ? "no Blood room yet" : target.describe() + (target.complete() ? "" : ", " + scoutCandidates + " cell(s) still unseen");
   }

   private static BlockPos roofTop() {
      return ((Stage)exit.stages().get(exit.stages().size() - 1)).onto();
   }

   private static int roofBudget() {
      return target != null && target.complete() ? 15 : 42;
   }

   private static int roofLeft() {
      int left = DeathTick.ticksLeft();
      if (left < 0) {
         return -1;
      } else {
         int extra = Math.max(0, PathfinderWarps.replyLatency() - 2);
         left -= extra;
         if (left <= 0) {
            left += 40;
         }

         return left <= 5 ? left + 40 - 10 : Math.max(0, left - 10);
      }
   }

   private static boolean windowOpen(int budget) {
      int left = roofLeft();
      return left < 0 ? true : left >= Math.min(budget, 28);
   }

   private static boolean replanClimb(ClientLevel level, LocalPlayer self, BlockPos from, String why) {
      Plan fresh = CeilingExit.of(level, from);
      if (!fresh.ok()) {
         Logger.info("blood blink: " + why + ", and the column from " + from.toShortString() + " gives no way up any more: " + fresh.failure());
         Logger.info("blood blink: the way up went, " + fresh.failure());
         give("the way up isn't there any more");
         return false;
      } else {
         boolean same = exit != null && exit.stages().size() == fresh.stages().size() && exit.allDigs().equals(fresh.allDigs());
         if (!same) {
            StringBuilder stages = new StringBuilder();

            for (Stage s : fresh.stages()) {
               stages.append(" [")
                  .append(s.from().toShortString())
                  .append(" dig ")
                  .append(s.digs().size())
                  .append(" -> ")
                  .append(s.onto().toShortString())
                  .append(']');
            }

            Logger.info(
               "blood blink: "
                  + why
                  + ", so the way up was read again from "
                  + from.toShortString()
                  + ": "
                  + fresh.stages().size()
                  + " stage(s), "
                  + fresh.allDigs().size()
                  + " digs:"
                  + stages
            );
         }

         exit = fresh;
         stage = 0;
         stageSent = false;
         stageOver = false;
         stageFailure = null;
         stepSince = self.tickCount;
         return true;
      }
   }

   private static void climb(ClientLevel level, LocalPlayer self) {
      Stage now = (Stage)exit.stages().get(stage);
      boolean last = stage == exit.stages().size() - 1;
      trackBreaker(self);
      trackTarget(level, self);
      if (stageSent) {
         if (deadChain(self)) {
            stageOver = true;
            stageFailure = PathfinderWarps.failure();
            PathfinderWarps.cancel();
         }

         pumpChain();
         if (!stageOver && !PathfinderWarps.holdsHands() && self.tickCount - stepSince > 60) {
            stageOver = true;
            stageFailure = "the warp was cancelled";
         }

         if (stageOver) {
            stageSent = false;
            stageOver = false;
            if (stageCarried > 0
               && (self.getY() >= now.onto().getY() + 0.5 || horizontalTo(self.blockPosition(), now.onto()) > 3.0 && self.getY() >= now.onto().getY() - 0.5)) {
               Logger.info(
                  "blood blink: out of the Entrance and "
                     + stageCarried
                     + " hop(s) across in one burst"
                     + (stageFailure == null ? "" : " (" + stageFailure + ")")
                     + ", at "
                     + self.blockPosition().toShortString()
                     + ", tick "
                     + self.tickCount
               );
               stage = exit.stages().size();
               stageTries = 0;
               to(Step.CROSS, self);
               if (hoverHeads) {
                  closedAt = self.tickCount;
                  cross(level, self);
               }

               return;
            }

            if (stageFailure == null && self.blockPosition().below().equals(now.onto())) {
               Logger.info("blood blink: stage " + (stage + 1) + " landed on " + now.onto().toShortString() + ", tick " + self.tickCount);
               stage++;
               stageTries = 0;
               stepSince = self.tickCount;
               if (stage == exit.stages().size()) {
                  to(Step.CROSS, self);
               }
            } else if (++stageTries < 2 && self.blockPosition().below().equals(now.from())) {
               Logger.info(
                  "blood blink: stage " + (stage + 1) + " missed (" + stageFailure + "), at " + self.blockPosition().toShortString() + ", trying again"
               );
               stepSince = self.tickCount;
            } else {
               Logger.info("blood blink: stage " + (stage + 1) + " missed (" + stageFailure + "), at " + self.blockPosition().toShortString());
               give("the way up didn't open");
            }
         }
      } else if (ready(self, now.from()) && breakerSince >= 0 && breakerSince < self.tickCount) {
         if (!last || holdForWindow(self)) {
            int dug = DungeonBreakerAuraModule.digHeld(now.digs());
            if (dug < 0) {
               holdBreaker(self);
            } else {
               Logger.info(
                  "blood blink: stage "
                     + (stage + 1)
                     + "/"
                     + exit.stages().size()
                     + " dug "
                     + dug
                     + " of "
                     + now.digs().size()
                     + " from "
                     + now.from().toShortString()
                     + ", tick "
                     + self.tickCount
               );
               if (dug < now.digs().size()) {
                  if (++stageTries >= 2) {
                     Logger.info("blood blink: the way up didn't open, digs unsent=" + (now.digs().size() - dug) + "/" + now.digs().size());
                     give("the way up didn't open");
                  } else {
                     replanClimb(level, self, now.from(), "stage " + (stage + 1) + " only dug " + dug + " of " + now.digs().size());
                  }
               } else {
                  Vec3 feet = self.position();
                  Aim aim = Etherwarps.aimAtSteady(level, feet, now.onto());
                  if (aim == null) {
                     aim = new Aim(self.getYRot(), -90.0F);
                  }

                  Hop hop = new Hop(
                     aim, now.from(), now.onto(), new Vec3(now.onto().getX() + 0.5, now.onto().getY(), now.onto().getZ() + 0.5), Etherwarps.eyeAt(feet)
                  );
                  List<Hop> chain = new ArrayList(List.of(hop));
                  stageCarried = 0;
                  if (last) {
                     BlockPos goal = crossGoal();
                     if (goal != null) {
                        long began = System.nanoTime();
                        Crossing across = withBlindHop(RoofHops.toward(level, now.onto(), null, goal, chainCap(Math.min(60, 15))), goal, chain);
                        chain.addAll(across.hops());
                        stageCarried = across.hops().size();
                        legs = legs + stageCarried;
                        Logger.info(
                           "blood blink: the exit carries "
                              + stageCarried
                              + " hop(s) across the roof, worked out in "
                              + (System.nanoTime() - began) / 1000000L
                              + " ms, "
                              + now.onto().toShortString()
                              + " -> "
                              + across.landing().toShortString()
                              + " towards "
                              + goal.toShortString()
                              + (across.why() == null ? "" : " (" + across.why() + ")")
                              + ", "
                              + describeTarget()
                        );
                     }
                  }

                  if (last && stageCarried > 0 && target != null && target.complete()) {
                     axeAhead(self);
                  }

                  int sentFor = stage;
                  if (!PathfinderWarps.send(chain, last ? 8 : 1, why -> {
                     if (step == Step.CLIMB && stage == sentFor) {
                        stageFailure = why;
                        stageOver = true;
                     }
                  })) {
                     give("something else took the warp");
                  } else {
                     stageSent = true;
                     stageOver = false;
                     stageFailure = null;
                     pumpChain();
                  }
               }
            }
         }
      } else {
         if (breakerSince < 0 && !SilentSwap.isSilent() && SilentSwap.free()) {
            holdBreaker(self);
         }

         if (self.tickCount - stepSince == 20 || self.tickCount - stepSince > 60) {
            Logger.info(
               "blood blink: stage " + (stage + 1) + " is not ready to dig after " + (self.tickCount - stepSince) + " ticks: " + notReady(self, now.from())
            );
         }

         if (self.tickCount - stepSince > 60) {
            Logger.info("blood blink: the way up didn't open, " + notReady(self, now.from()));
            give("the way up didn't open");
         }
      }
   }

   private static boolean holdForWindow(LocalPlayer self) {
      int budget = roofBudget();
      if (windowOpen(budget)) {
         if (windowSince >= 0) {
            Logger.info(
               "blood blink: going now, "
                  + DeathTick.ticksLeft()
                  + " of the death tick left, budget "
                  + budget
                  + ", waited "
                  + (self.tickCount - windowSince)
                  + " ticks"
            );
         }

         windowSince = -1;
         stepSince = self.tickCount;
         return true;
      } else {
         if (windowSince < 0) {
            windowSince = self.tickCount;
            Logger.info(
               "blood blink: holding the last stage for the death tick, "
                  + DeathTick.ticksLeft()
                  + " left, budget "
                  + budget
                  + (budget > 38 ? " — more than a whole cycle, so the roof will outlast one pulse" : "")
            );
            if (budget > 38) {
               boolean loaded = target != null && bloodChunksHere(self, target.cell());
               Logger.info(
                  "blood blink: the Blood room's own chunks are "
                     + (loaded ? "here" : "not here yet")
                     + ", so part of the way in has to be worked out on the roof"
               );
               Chat.debug(
                  loaded
                     ? "Blood Blink: the way over is long enough that it may not fit between the dungeon's two-second pulses."
                     : "Blood Blink: the Blood room hasn't loaded yet, so the crossing may not fit between the dungeon's two-second pulses."
               );
            }
         }

         stepSince = self.tickCount;
         return false;
      }
   }

   private static void trackBreaker(LocalPlayer self) {
      Minecraft minecraft = Minecraft.getInstance();
      int carried = minecraft.gameMode == null ? -1 : ((MultiPlayerGameModeAccessor)minecraft.gameMode).getCarriedIndex();
      if (carried != breakerSlot || SilentSwap.isSilent()) {
         breakerSince = -1;
      } else if (breakerSince < 0) {
         breakerSince = self.tickCount;
      }
   }

   private static boolean ready(LocalPlayer self, BlockPos from) {
      if (self.blockPosition().below().equals(from) && !SilentSwap.isSilent() && SilentSwap.free()) {
         if (!self.isShiftKeyDown() || crouchSince < 0 || self.tickCount - crouchSince < 5) {
            return false;
         } else if (groundTicks < 2) {
            return false;
         } else {
            Vec3 sent = SilentAim.sentEye(self).subtract(0.0, self.getEyeHeight(), 0.0);
            return sent.distanceToSqr(self.position()) < 1.0E-4;
         }
      } else {
         return false;
      }
   }

   private static String notReady(LocalPlayer self, BlockPos from) {
      Minecraft minecraft = Minecraft.getInstance();
      int carried = minecraft.gameMode == null ? -1 : ((MultiPlayerGameModeAccessor)minecraft.gameMode).getCarriedIndex();
      if (!self.blockPosition().below().equals(from)) {
         return "not standing on " + from.toShortString() + " but on " + self.blockPosition().below().toShortString();
      } else if (SilentSwap.isSilent() || !SilentSwap.free()) {
         return "the hotbar is held by " + SilentSwap.holder();
      } else if (!self.isShiftKeyDown()) {
         return "not sneaking (crouch held=" + crouchHeld + ")";
      } else if (crouchSince < 0 || self.tickCount - crouchSince < 5) {
         return "the crouch is " + (crouchSince < 0 ? "not taken" : self.tickCount - crouchSince + " ticks old");
      } else if (groundTicks < 2) {
         return "on the ground " + groundTicks + " tick(s)";
      } else {
         Vec3 sent = SilentAim.sentEye(self).subtract(0.0, self.getEyeHeight(), 0.0);
         if (sent.distanceToSqr(self.position()) >= 1.0E-4) {
            return String.format(
               Locale.ROOT,
               "the server was last told %.3f,%.3f,%.3f, the body is at %.3f,%.3f,%.3f",
               sent.x,
               sent.y,
               sent.z,
               self.getX(),
               self.getY(),
               self.getZ()
            );
         } else {
            return breakerSince < 0
               ? "the server holds slot " + carried + ", not the Dungeonbreaker's " + breakerSlot + " (selected " + self.getInventory().getSelectedSlot() + ")"
               : "the Dungeonbreaker went in hand this tick";
         }
      }
   }

   private static boolean deadChain(LocalPlayer self) {
      if (PathfinderWarps.busy() && PathfinderWarps.failure() != null && PathfinderWarps.sinceLastUse(self) >= 3) {
         Logger.info(
            "blood blink: the chain missed ("
               + PathfinderWarps.failure()
               + "); not waiting for the rest of it, at "
               + self.blockPosition().toShortString()
               + ", tick "
               + self.tickCount
         );
         return true;
      } else {
         return false;
      }
   }

   private static void pumpChain() {
      if (PathfinderWarps.holdsHands() && (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled())) {
         SilentSwap.applyPending();
         PathfinderWarps.tick();
      }
   }

   private static void cross(ClientLevel level, LocalPlayer self) {
      if (!movedOffTheRoof(self)) {
         refreshTarget(level, self);
         if (deadChain(self)) {
            PathfinderWarps.cancel();
         }

         if (PathfinderWarps.busy() || PathfinderWarps.holdsHands()) {
            pumpChain();
            if (PathfinderWarps.busy() || PathfinderWarps.holdsHands() || !hoverHeads) {
               if (self.tickCount - stepSince > 100) {
                  give("a hop across the roof never landed");
               }

               return;
            }

            closedAt = self.tickCount;
            if (movedOffTheRoof(self)) {
               return;
            }
         }

         boolean hovering = !self.onGround();
         if (!hovering || hoverHeads && closedAt == self.tickCount) {
            if (byTheMelon(self)) {
               if (!hovering) {
                  startMelon(level, self);
               }
            } else if (!targetFixed || hovering || !windowRunningOut() || atDoorTopGuess(self) || !takeCover(level, self)) {
               legLanded(self);
            }
         }
      }
   }

   private static Hop blindHop(BlockPos from, BlockPos goal) {
      if (blindHops && target != null && !target.complete() && target.source() == Source.UNSEEN && goal != null) {
         Vec3 eye = Etherwarps.eyeAt(new Vec3(from.getX() + 0.5, from.getY() + 1 + 0.05, from.getZ() + 0.5));
         Vec3 best = null;
         double bestFrom = Double.MAX_VALUE;

         for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
               Vec3 at = new Vec3(goal.getX() + 0.5 + sx * 8, 100.0, goal.getZ() + 0.5 + sz * 8);
               double flat = Math.hypot(at.x - eye.x, at.z - eye.z);
               if (flat < bestFrom) {
                  bestFrom = flat;
                  best = at;
               }
            }
         }

         if (best != null && !(bestFrom > 55.0) && !(bestFrom < 8.0)) {
            float[] look = RotationUtils.look(eye, best);
            BlockPos landing = BlockPos.containing(best.x, 99.0, best.z);
            return new Hop(new Aim(look[0], look[1]), from, landing, best, eye);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static Crossing withBlindHop(Crossing chain, BlockPos goal, List<Hop> before) {
      if (chain.why() != null && (!chain.hops().isEmpty() || !before.isEmpty()) && !(horizontalTo(chain.landing(), goal) <= 20.0)) {
         Hop blind = blindHop(chain.landing(), goal);
         if (blind == null) {
            return chain;
         } else {
            List<Hop> hops = new ArrayList(chain.hops());
            hops.add(blind);
            Logger.info(
               "blood blink: and one hop past the loaded roof, "
                  + chain.landing().toShortString()
                  + " -> "
                  + blind.landing().toShortString()
                  + " ("
                  + (int)horizontalTo(chain.landing(), blind.landing())
                  + " blocks), for the scout corner "
                  + goal.toShortString()
            );
            return new Crossing(hops, blind.landing(), chain.why() + "; then blind");
         }
      } else {
         return chain;
      }
   }

   private static int chainCap(int hops) {
      return benchChainHops > 0 ? Math.min(hops, benchChainHops) : hops;
   }

   private static boolean atDoorTopGuess(LocalPlayer self) {
      return target != null && !target.complete() && target.aim().getY() == 73 && horizontalTo(self.blockPosition().below(), target.aim()) <= 3.0;
   }

   private static boolean movedOffTheRoof(LocalPlayer self) {
      if (crossFrom != null && !PathfinderWarps.busy() && !PathfinderWarps.holdsHands() && !WorldWarps.running()) {
         BlockPos at = self.blockPosition();
         if (near(at, crossFrom)) {
            return false;
         } else {
            for (BlockPos landing : crossExpect) {
               if (near(at, landing.above())) {
                  return false;
               }
            }

            Logger.info(
               "blood blink: off the roof at "
                  + self.blockPosition().toShortString()
                  + " while crossing, "
                  + (self.tickCount - startedAt)
                  + " ticks in, death tick "
                  + DeathTick.ticksLeft()
            );
            give("the dungeon's pulse got you on the roof");
            return true;
         }
      } else {
         return false;
      }
   }

   private static boolean windowRunningOut() {
      int left = roofLeft();
      return left >= 0 && left <= 19;
   }

   private static boolean divingNow() {
      int left = roofLeft();
      return left >= 0 && left <= 21;
   }

   private static boolean takeCover(ClientLevel level, LocalPlayer self) {
      if (roofRefusesDigs) {
         if (!coverRefused) {
            coverRefused = true;
            Logger.info(
               "blood blink: the death tick is nearly out ("
                  + DeathTick.ticksLeft()
                  + ") and this floor has already refused a roof dig, so there is no cover to take"
            );
         }

         return false;
      } else {
         BlockPos standing = self.blockPosition().below();
         Cut here = FloorEntry.of(level, standing);
         if (!here.ok()) {
            if (!coverRefused) {
               coverRefused = true;
               Logger.info(
                  "blood blink: the death tick is nearly out ("
                     + DeathTick.ticksLeft()
                     + ") and the roof at "
                     + standing.toShortString()
                     + " is no shelter: "
                     + here.failure()
               );
            }

            return false;
         } else {
            if (WorldWarps.running()) {
               WorldWarps.stop();
            }

            bailed = target == null || !target.overRoom(standing);
            Logger.info(
               "blood blink: the death tick is nearly out ("
                  + DeathTick.ticksLeft()
                  + "), "
                  + (bailed ? "getting under the roof at " : "cutting in early at ")
                  + standing.toShortString()
            );
            startCut(level, self);
            return true;
         }
      }
   }

   private static boolean byTheMelon(LocalPlayer self) {
      if (target != null && target.complete()) {
         BlockPos melon = target.stand();
         BlockPos standing = self.blockPosition().below();
         if (standing.equals(melon)) {
            return true;
         } else if (standing.getY() != melon.getY()) {
            return false;
         } else {
            int dx = Math.abs(standing.getX() - melon.getX());
            int dz = Math.abs(standing.getZ() - melon.getZ());
            return dx + dz == 1;
         }
      } else {
         return false;
      }
   }

   private static void refreshTarget(ClientLevel level, LocalPlayer self) {
      int every = holdingSince >= 0 ? 2 : 2;
      if (!targetFixed && self.tickCount - targetAt >= every && BloodTarget.improvable(level, target)) {
         targetAt = self.tickCount;
         BloodTarget found = refine(level, BloodTarget.find(level, self.position()), self.position());
         if (found != null) {
            if (target == null || !found.aim().equals(target.aim())) {
               Logger.info("blood blink: still crossing, " + found.describe() + (target == null ? "" : ", was " + target.describe()));
            }

            target = found;
         }
      }
   }

   private static void legLanded(LocalPlayer self) {
      ClientLevel level = (ClientLevel)self.level();
      BlockPos standing = self.blockPosition().below();
      crossFrom = self.blockPosition();
      crossExpect = List.of();
      int every = holdingSince >= 0 ? 2 : 2;
      boolean look = !targetFixed
         && (target == null || !standing.equals(lookedFrom) || self.tickCount - targetAt >= every)
         && BloodTarget.improvable(level, target);
      BloodTarget found = look ? refine(level, BloodTarget.find(level, self.position()), self.position()) : target;
      if (look) {
         targetAt = self.tickCount;
         lookedFrom = standing;
      }

      if (found != null) {
         if (target == null || !found.source().equals(target.source()) || !found.aim().equals(target.aim())) {
            Logger.info("blood blink: on the roof at " + standing.toShortString() + ", " + found.describe());
         }

         target = found;
      }

      if (target == null) {
         give("nothing on this floor says where the Blood room is");
      } else if (byTheMelon(self)) {
         startMelon(level, self);
      } else {
         BlockPos goal = crossGoal();
         int slack = target.source() == Source.UNSEEN ? 20 : 3;
         if (!target.complete() && horizontalTo(standing, goal) <= slack) {
            holdAtGuess(self, standing, goal);
            if (step != Step.CROSS || goal.getY() != 73 || !divingNow() || !startPerch(level, self, standing, goal)) {
               ;
            }
         } else {
            holdingSince = -1;
            if (legs >= 60) {
               give("it ran out of hops before it got over the Blood room");
            } else {
               int loaded = loadedAround(level, standing);
               boolean unchanged = standing.equals(stuckAt) && goal.equals(stuckGoal) && loaded == stuckLoaded && self.onGround() == stuckGrounded;
               long began = System.nanoTime();
               Crossing chain = unchanged ? null : withBlindHop(RoofHops.toward(level, standing, self.position(), goal, chainCap(60 - legs)), goal, List.of());
               if (chain != null && !chain.hops().isEmpty()) {
                  legs = legs + chain.hops().size();
                  Logger.info(
                     "blood blink: "
                        + chain.hops().size()
                        + " hop(s) across the roof worked out in "
                        + (System.nanoTime() - began) / 1000000L
                        + " ms, "
                        + standing.toShortString()
                        + " -> "
                        + chain.landing().toShortString()
                        + " towards "
                        + goal.toShortString()
                        + (chain.why() == null ? "" : " (" + chain.why() + ")")
                        + ", death tick "
                        + DeathTick.ticksLeft()
                  );
                  flyChain(self, chain);
               } else {
                  if (chain != null) {
                     if (!standing.equals(stuckAt)) {
                        Logger.info(
                           "blood blink: nothing to fly from "
                              + standing.toShortString()
                              + " towards "
                              + goal.toShortString()
                              + " ("
                              + chain.why()
                              + "), death tick "
                              + DeathTick.ticksLeft()
                        );
                     }

                     stuckAt = standing;
                     stuckGoal = goal;
                     stuckLoaded = loaded;
                     stuckGrounded = self.onGround();
                     stuckWhy = chain.why();
                  }

                  if (self.tickCount - stepSince > 100) {
                     Logger.info("blood blink: no way across the roof, " + stuckWhy);
                     give("there's no way across the roof from here");
                  }
               }
            }
         }
      }
   }

   private static boolean near(BlockPos at, BlockPos known) {
      return Math.abs(at.getX() - known.getX()) <= 24 && Math.abs(at.getZ() - known.getZ()) <= 24 && at.getY() >= known.getY() - 10;
   }

   private static double horizontalTo(BlockPos a, BlockPos b) {
      double dx = a.getX() - b.getX();
      double dz = a.getZ() - b.getZ();
      return Math.sqrt(dx * dx + dz * dz);
   }

   private static int loadedAround(ClientLevel level, BlockPos at) {
      int reach = 4;
      int loaded = 0;

      for (int dx = -reach; dx <= reach; dx++) {
         for (int dz = -reach; dz <= reach; dz++) {
            if (WorldSlab.chunkLoaded(level, at.getX() + dx * 16, at.getZ() + dz * 16)) {
               loaded++;
            }
         }
      }

      return loaded;
   }

   private static void holdAtGuess(LocalPlayer self, BlockPos standing, BlockPos goal) {
      if (holdingSince < 0) {
         holdingSince = self.tickCount;
         Logger.info(
            "blood blink: at the guess "
               + goal.toShortString()
               + ", standing at "
               + standing.toShortString()
               + " waiting for Blood to load, death tick "
               + DeathTick.ticksLeft()
         );
      } else if (self.tickCount - holdingSince > 40) {
         give("it got as close as the floor lets it and the Blood room never loaded in");
      }
   }

   private static void flyChain(LocalPlayer self, Crossing chain) {
      if (chain.why() == null) {
         axeAhead(self);
      }

      if (!PathfinderWarps.send(chain.hops(), 8, why -> {
         if (step == Step.CROSS && why != null) {
            Logger.info("blood blink: a roof hop missed: " + why);
         }

         if (why != null && why.contains("no longer lands") && !chain.hops().isEmpty()) {
            PathfinderWarps.markRefused(((Hop)chain.hops().get(0)).from(), ((Hop)chain.hops().get(0)).landing());
         }
      })) {
         give("something else took the warp");
      } else {
         crossExpect = chain.hops().stream().map(Hop::landing).toList();
         stepSince = self.tickCount;
         if (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled()) {
            SilentSwap.applyPending();
            PathfinderWarps.tick();
         }
      }
   }

   private static void axeAhead(LocalPlayer self) {
      if (target != null && target.complete()) {
         int axe = MelonBreak.hotbarAxe(self);
         if (axe >= 0 && self.getInventory().getSelectedSlot() != axe) {
            self.getInventory().setSelectedSlot(axe);
         }
      }
   }

   private static boolean startPerch(ClientLevel level, LocalPlayer self, BlockPos standing, BlockPos top) {
      Integer slot = InstantTransmission.slot(self);
      if (slot == null) {
         if (holdingSince < 0) {
            Logger.info(
               "blood blink: the guess is the door top "
                  + top.toShortString()
                  + " and there is no Aspect of the Void on the hotbar, so the gap under the roof cannot be reached; standing on the roof instead"
            );
         }

         return false;
      } else if (standing.equals(noPerchFrom) && top.equals(noPerchTop)) {
         return false;
      } else {
         double reach = InstantTransmission.reach(self, slot, 12.0);
         if (DoorPerch.into(level, self.position(), top, standing.getY(), reach) == null) {
            if (perchHops++ >= 1) {
               noPerchFrom = standing;
               noPerchTop = top;
               if (holdingSince < 0) {
                  Logger.info(
                     "blood blink: nothing within reach of "
                        + standing.toShortString()
                        + " transmits into the shaft over "
                        + top.toShortString()
                        + "; standing on the roof instead"
                  );
               }

               return false;
            } else {
               BlockPos stance = perchStance(level, standing, top, reach);
               if (stance == null) {
                  return false;
               } else {
                  Crossing hop = RoofHops.toward(level, standing, self.position(), stance, 1);
                  if (hop.hops().isEmpty()) {
                     Logger.info(
                        "blood blink: "
                           + stance.toShortString()
                           + " is the roof block the gap over "
                           + top.toShortString()
                           + " can be transmitted into from, and no hop reaches it ("
                           + hop.why()
                           + ")"
                     );
                     return false;
                  } else {
                     Logger.info(
                        "blood blink: one hop to "
                           + stance.toShortString()
                           + ", the nearest roof block the gap over "
                           + top.toShortString()
                           + " can be transmitted into from, death tick "
                           + DeathTick.ticksLeft()
                     );
                     legs = legs + hop.hops().size();
                     flyChain(self, hop);
                     return true;
                  }
               }
            }
         } else {
            doorTop = top;
            perchRoof = standing.getY();
            rises = 0;
            holdingSince = -1;
            Logger.info(
               "blood blink: going down into the doorway over "
                  + top.toShortString()
                  + " from "
                  + standing.toShortString()
                  + " to wait for Blood there, death tick "
                  + DeathTick.ticksLeft()
            );
            Chat.send("Blood Blink: waiting on a wither door for the Blood room to show up.");
            to(Step.PERCH, self);
            toPerch(Perch.DIVE, self);
            return true;
         }
      }
   }

   private static BlockPos perchStance(ClientLevel level, BlockPos standing, BlockPos top, double reach) {
      List<BlockPos> near = new ArrayList();

      for (int dx = -3; dx <= 3; dx++) {
         for (int dz = -3; dz <= 3; dz++) {
            BlockPos at = new BlockPos(top.getX() + dx, standing.getY(), top.getZ() + dz);
            if (!at.equals(standing) && !level.getBlockState(at).isAir() && Etherwarps.support(level, at) != null) {
               near.add(at);
            }
         }
      }

      near.sort((a, b) -> Double.compare(a.distSqr(standing), b.distSqr(standing)));

      for (int i = 0; i < Math.min(near.size(), 6); i++) {
         BlockPos at = (BlockPos)near.get(i);
         Vec3 feet = new Vec3(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
         if (DoorPerch.into(level, feet, top, standing.getY(), reach) != null) {
            return at;
         }
      }

      return null;
   }

   private static void toPerch(Perch next, LocalPlayer self) {
      Logger.info("blood blink: perch " + perch + " -> " + next + ", at " + self.blockPosition().toShortString() + ", death tick " + DeathTick.ticksLeft());
      perch = next;
      perchSince = self.tickCount;
      pressSent = false;
      pressOver = false;
      pressFailure = null;
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void perching(ClientLevel level, LocalPlayer self) {
      switch (perch.ordinal()) {
         case 0:
            diveIntoGap(level, self);
            break;
         case 1:
            dropOntoDoor(level, self);
            break;
         case 2:
            waitOnDoor(level, self);
            break;
         case 3:
            riseUpShaft(level, self);
            break;
         case 4:
            warpBackOntoRoof(level, self);
      }
   }

   private static void diveIntoGap(ClientLevel level, LocalPlayer self) {
      if (pressSent) {
         if (answered(self, "the transmission into the doorway's gap")) {
            if (!DoorPerch.inShaft(level, doorTop, self.position())) {
               give("the transmission into the doorway's gap didn't land" + (pressFailure == null ? "" : " (" + pressFailure + ")"));
            } else {
               Logger.info(
                  "blood blink: in the gap over "
                     + doorTop.toShortString()
                     + ", feet "
                     + String.format(Locale.ROOT, "%.2f", self.getY())
                     + ", death tick "
                     + DeathTick.ticksLeft()
               );
               toPerch(Perch.DROP, self);
            }
         }
      } else if (released(self)) {
         Press dive = DoorPerch.into(level, self.position(), doorTop, perchRoof, reachNow(self));
         if (dive == null) {
            give("nothing from here transmits into the doorway's gap");
         } else {
            press(self, dive, "into the gap over " + doorTop.toShortString());
         }
      }
   }

   private static void dropOntoDoor(ClientLevel level, LocalPlayer self) {
      if (DoorPerch.onTop(self.blockPosition().below(), doorTop) && self.onGround()) {
         if (PathfinderWarps.busy() || PathfinderWarps.holdsHands()) {
            PathfinderWarps.cancel();
         }

         Logger.info(
            "blood blink: on the door top at "
               + doorTop.toShortString()
               + ", "
               + (self.tickCount - startedAt)
               + " ticks in, death tick "
               + DeathTick.ticksLeft()
               + ", waiting for Blood from here"
         );
         holdingSince = self.tickCount;
         toPerch(Perch.WAIT, self);
      } else if (pressSent) {
         if (answered(self, "the warp onto the door's top")) {
            if (self.getY() < doorTop.getY()) {
               give("it dropped past the door's top instead of landing on it");
            }
         }
      } else if (self.tickCount - perchSince > 60) {
         give("it never came down onto the door's top");
      } else {
         Warp down = DoorPerch.down(level, self.position(), doorTop);
         if (down != null) {
            warp(self, down, "down onto the door's top " + doorTop.toShortString());
         }
      }
   }

   private static void waitOnDoor(ClientLevel level, LocalPlayer self) {
      if (!DoorPerch.onTop(self.blockPosition().below(), doorTop)) {
         Logger.info(
            "blood blink: off the door top at "
               + self.blockPosition().toShortString()
               + " after "
               + (self.tickCount - perchSince)
               + " ticks on it, death tick "
               + DeathTick.ticksLeft()
         );
         give("something moved you off the door you were waiting on");
      } else {
         refreshTarget(level, self);
         if (target != null && target.complete()) {
            int left = roofLeft();
            if (left <= 1) {
               Logger.info(
                  "blood blink: Blood rendered while on the door, "
                     + target.describe()
                     + ", after "
                     + (self.tickCount - perchSince)
                     + " ticks of waiting; climbing back out as the pulse lands (death tick "
                     + DeathTick.ticksLeft()
                     + ", roof "
                     + left
                     + ")"
               );
               rises = 0;
               toPerch(Perch.RISE, self);
            }
         } else {
            if (self.tickCount - perchSince > 320) {
               give("it stood on the door and the Blood room never rendered");
            }
         }
      }
   }

   private static void riseUpShaft(ClientLevel level, LocalPlayer self) {
      if (!pressSent || answered(self, "the transmission up the doorway")) {
         pressSent = false;
         if (self.getY() >= perchRoof - 1 && DoorPerch.onto(level, self.position(), perchRoof) != null) {
            toPerch(Perch.OUT, self);
         } else if (rises >= 4) {
            give("it couldn't climb back out of the doorway it was waiting in");
         } else {
            Press rise = DoorPerch.up(level, self.position(), doorTop, reachNow(self));
            if (rise == null) {
               give("nothing from here transmits any further up the doorway");
            } else {
               rises++;
               press(self, rise, "up the doorway to y " + String.format(Locale.ROOT, "%.2f", rise.landing().y) + " (" + rises + " of 4)");
            }
         }
      }
   }

   private static void warpBackOntoRoof(ClientLevel level, LocalPlayer self) {
      if (pressSent) {
         if (answered(self, "the warp back onto the roof")) {
            if (self.blockPosition().below().getY() < perchRoof) {
               Logger.info("blood blink: the warp back onto the roof left the body at " + self.blockPosition().toShortString() + ", trying the climb again");
               toPerch(Perch.RISE, self);
            } else {
               Logger.info(
                  "blood blink: back on the roof at "
                     + self.blockPosition().toShortString()
                     + ", "
                     + (self.tickCount - startedAt)
                     + " ticks in, death tick "
                     + DeathTick.ticksLeft()
               );
               if (!crouchHeld) {
                  PathfinderWarps.holdCrouch(true);
                  crouchHeld = true;
                  crouchSince = self.tickCount;
               }

               perch = null;
               doorTop = null;
               crossExpect = List.of();
               to(Step.CROSS, self);
            }
         }
      } else if (self.tickCount - perchSince > 60) {
         give("it couldn't get back onto the roof out of the doorway");
      } else {
         Warp out = DoorPerch.onto(level, self.position(), perchRoof);
         if (out == null) {
            toPerch(Perch.RISE, self);
         } else {
            warp(self, out, "back onto the roof at " + out.landing().toShortString());
         }
      }
   }

   private static boolean answered(LocalPlayer self, String what) {
      pumpChain();
      if (!pressOver && !PathfinderWarps.holdsHands() && !PathfinderWarps.busy() && self.tickCount - perchSince > 8) {
         pressOver = true;
         pressFailure = "it was never answered";
      }

      if (!pressOver && self.tickCount - perchSince > 60) {
         pressOver = true;
         pressFailure = "it timed out";
      }

      if (!pressOver) {
         return false;
      } else {
         if (pressFailure != null) {
            Logger.info("blood blink: " + what + " came back with " + pressFailure + ", at " + self.blockPosition().toShortString());
         }

         pressSent = false;
         return true;
      }
   }

   private static boolean released(LocalPlayer self) {
      if (crouchHeld) {
         PathfinderWarps.holdCrouch(false);
         crouchHeld = false;
         crouchSince = self.tickCount;
         Logger.info("blood blink: letting the crouch go for a transmission");
         return false;
      } else {
         return !self.isShiftKeyDown() && crouchSince >= 0 && self.tickCount - crouchSince >= 5;
      }
   }

   private static double reachNow(LocalPlayer self) {
      Integer slot = InstantTransmission.slot(self);
      return slot == null ? 12.0 : InstantTransmission.reach(self, slot, 12.0);
   }

   private static void press(LocalPlayer self, Press what, String where) {
      if (PathfinderWarps.busy() || PathfinderWarps.holdsHands()) {
         PathfinderWarps.cancel();
      }

      Vec3 feet = self.position();
      Hop hop = new Hop(what.aim(), self.blockPosition(), BlockPos.containing(what.landing()), what.landing(), feet.add(0.0, 1.62, 0.0));
      if (!PathfinderWarps.sendTransmissions(List.of(hop), reachNow(self), why -> {
         if (step == Step.PERCH) {
            pressFailure = why;
            pressOver = true;
         }
      })) {
         give("something else took the transmission " + where);
      } else {
         Logger.info("blood blink: transmitting " + where + ", " + heading(what.aim()) + ", death tick " + DeathTick.ticksLeft());
         pressSent = true;
         pressOver = false;
         pressFailure = null;
         perchSince = self.tickCount;
         pumpChain();
      }
   }

   private static void warp(LocalPlayer self, Warp what, String where) {
      if (PathfinderWarps.busy() || PathfinderWarps.holdsHands()) {
         PathfinderWarps.cancel();
      }

      Vec3 feet = self.position();
      Hop hop = new Hop(what.aim(), self.blockPosition().below(), what.landing(), Vec3.atCenterOf(what.landing()).add(0.0, 0.5, 0.0), Etherwarps.eyeAt(feet));
      if (!PathfinderWarps.send(List.of(hop), 1, why -> {
         if (step == Step.PERCH) {
            pressFailure = why;
            pressOver = true;
         }
      })) {
         give("something else took the warp " + where);
      } else {
         Logger.info("blood blink: warping " + where + ", " + heading(what.aim()) + ", death tick " + DeathTick.ticksLeft());
         pressSent = true;
         pressOver = false;
         pressFailure = null;
         perchSince = self.tickCount;
         pumpChain();
      }
   }

   private static String heading(Aim aim) {
      return String.format(Locale.ROOT, "yaw %.3f pitch %.3f", aim.yaw(), aim.pitch());
   }

   private static void startMelon(ClientLevel level, LocalPlayer self) {
      BlockPos melon = target.stand();
      int solid = 0;

      for (BlockPos below = melon.below(); solid < 48 && !level.getBlockState(below).isAir(); below = below.below()) {
         solid++;
      }

      melonSolid = solid;
      BlockPos standing = self.blockPosition().below();
      Logger.info(
         "blood blink: at the melon "
            + melon.toShortString()
            + ", standing "
            + (
               standing.equals(melon)
                  ? "on it, so gravity does the last block"
                  : "on " + standing.toShortString() + ", a face away, so a warp does the last block"
            )
            + ", "
            + solid
            + " solid block(s) under it live, death tick "
            + DeathTick.ticksLeft()
      );
      String refused = MelonBreak.start(
         melon,
         why -> {
            LocalPlayer now = Minecraft.getInstance().player;
            if (now != null && (step == Step.MELON || step == Step.DOWN)) {
               if (why != null) {
                  give("the melon wouldn't break (" + why + ")");
               } else if (step == Step.DOWN) {
                  Logger.info(
                     "blood blink: the melon is gone on the server's word, already on the way down from "
                        + now.blockPosition().toShortString()
                        + ", death tick "
                        + DeathTick.ticksLeft()
                  );
               } else {
                  Logger.info(
                     "blood blink: the melon is gone, dropping in from " + now.blockPosition().toShortString() + ", death tick " + DeathTick.ticksLeft()
                  );
                  to(Step.DOWN, now);
               }
            }
         },
         groundTicks
      );
      if (refused != null) {
         give("it couldn't start on the melon (" + refused + ")");
      } else {
         to(Step.MELON, self);
      }
   }

   private static boolean overlapBlocked(LocalPlayer self) {
      String why = !MelonBreak.digSent()
         ? "the dig is not out yet"
         : (
            !self.onGround()
               ? "the body is off the ground"
               : (
                  PathfinderWarps.busy()
                     ? "a chain is still going"
                     : (PathfinderWarps.holdsHands() ? "a chain still has the hotbar" : (!SilentSwap.free() ? "a silent swap has the hotbar" : null))
               )
         );
      if (why == null) {
         return false;
      } else {
         if (!overlapSaid && MelonBreak.digSent()) {
            overlapSaid = true;
            Logger.info("blood blink: the drop cannot go out with the dig this tick: " + why + ", death tick " + DeathTick.ticksLeft());
         }

         return true;
      }
   }

   private static void breakingMelon(LocalPlayer self) {
      if (holeWarp && !holeSent && holeTries == 0 && target != null && target.complete() && !overlapBlocked(self)) {
         Logger.info("blood blink: the dig is out, going down with it from " + self.blockPosition().toShortString() + ", death tick " + DeathTick.ticksLeft());
         to(Step.DOWN, self);
         warpIntoHole((ClientLevel)self.level(), self, target.stand());
      } else if (MelonBreak.goneByServer()) {
         Logger.info(
            "blood blink: the melon is gone on the server's word, dropping in from "
               + self.blockPosition().toShortString()
               + ", death tick "
               + DeathTick.ticksLeft()
         );
         MelonBreak.cancel();
         to(Step.DOWN, self);
      } else if (!MelonBreak.running() && step == Step.MELON) {
         give("the melon break stopped without saying why");
      } else {
         if (self.tickCount - stepSince > 60) {
            give("the melon wouldn't break in time");
         }
      }
   }

   private static void dropping(LocalPlayer self) {
      BlockPos melon = target == null ? null : target.stand();
      if (melon == null) {
         give("the drop through the melon lost its target");
      } else {
         BlockPos at = self.blockPosition();
         if (target.room() != null && !target.overRoom(at)) {
            Logger.info(
               "blood blink: moved off the melon to "
                  + at.toShortString()
                  + " while dropping in, "
                  + (self.tickCount - startedAt)
                  + " ticks in, death tick "
                  + DeathTick.ticksLeft()
            );
            give("something moved you off the roof on the way down — most likely the dungeon's pulse");
         } else if (self.onGround() && at.equals(melon)) {
            Logger.info(
               "blood blink: in the melon's hole at "
                  + at.toShortString()
                  + ", "
                  + (self.tickCount - startedAt)
                  + " ticks in all, death tick "
                  + DeathTick.ticksLeft()
                  + ", "
                  + melonSolid
                  + " solid under it"
            );
            finish("you're in through the melon", true);
         } else if (holeSent) {
            pumpChain();
            if (!holeOver && !PathfinderWarps.holdsHands() && self.tickCount - stepSince > 60) {
               holeOver = true;
               holeFailure = "the warp was cancelled";
            }

            if (holeOver) {
               holeSent = false;
               holeOver = false;
               if (onMelonColumn(self, melon)) {
                  Logger.info(
                     holeFailure == null
                        ? "blood blink: the warp down the melon's own column landed, waiting for the body to settle in the hole"
                        : "blood blink: the warp down the melon's own column did nothing (" + holeFailure + "), letting it fall the block instead"
                  );
                  holeTries = 2;
                  stepSince = self.tickCount;
                  return;
               }

               if (++holeTries >= 2) {
                  give("the warp into the melon's hole didn't land (" + holeFailure + ")");
               } else {
                  Logger.info("blood blink: the warp into the hole missed (" + holeFailure + "), at " + at.toShortString() + ", trying again");
                  stepSince = self.tickCount;
               }
            }
         } else if (onMelonColumn(self, melon)) {
            if (holeWarp
               && holeTries == 0
               && !self.onGround()
               && self.getDeltaMovement().y < 0.0
               && level(self).getBlockState(melon).isAir()
               && !PathfinderWarps.busy()
               && !PathfinderWarps.holdsHands()
               && SilentSwap.free()) {
               warpIntoHole(level(self), self, melon);
            } else {
               if (self.tickCount - stepSince > 120) {
                  give("the melon went but the body never dropped into the hole it left");
               }
            }
         } else if (self.onGround() && !PathfinderWarps.busy() && !PathfinderWarps.holdsHands() && SilentSwap.free()) {
            warpIntoHole((ClientLevel)self.level(), self, melon);
         } else {
            if (self.tickCount - stepSince > 120) {
               give("the way into the melon's hole never opened");
            }
         }
      }
   }

   private static boolean onMelonColumn(LocalPlayer self, BlockPos melon) {
      BlockPos at = self.blockPosition();
      return at.getX() == melon.getX() && at.getZ() == melon.getZ();
   }

   private static ClientLevel level(LocalPlayer self) {
      return (ClientLevel)self.level();
   }

   private static void warpIntoHole(ClientLevel level, LocalPlayer self, BlockPos melon) {
      BlockPos onto = melon.below();
      BlockPos from = self.blockPosition().below();
      Vec3 feet = self.position();
      BlockGetter world = (BlockGetter)(level.getBlockState(melon).isAir() ? level : WithoutBlocks.of(level, List.of(melon)));
      Aim aim = Etherwarps.aimAtSteady(world, feet, onto);
      if (aim == null) {
         Logger.info(
            "blood blink: nothing can aim at "
               + onto.toShortString()
               + " from "
               + from.toShortString()
               + " ("
               + (int)horizontalTo(from, melon)
               + " block(s) across the roof, "
               + (from.getY() - melon.getY())
               + " up), so the hole the melon left cannot be warped into"
         );
         give("it couldn't line up on the hole the melon left");
      } else {
         Hop hop = new Hop(aim, from, onto, new Vec3(onto.getX() + 0.5, onto.getY(), onto.getZ() + 0.5), Etherwarps.eyeAt(feet));
         if (!PathfinderWarps.sendThrough(List.of(hop), world, why -> {
            if (step == Step.DOWN) {
               holeFailure = why;
               holeOver = true;
            }
         })) {
            give("something else took the warp into the melon's hole");
         } else {
            Logger.info(
               "blood blink: warping into the melon's hole, "
                  + from.toShortString()
                  + " -> onto "
                  + onto.toShortString()
                  + (world == level ? "" : " (aimed through the melon, the server has it broken)")
                  + ", death tick "
                  + DeathTick.ticksLeft()
            );
            holeSent = true;
            holeOver = false;
            holeFailure = null;
            stepSince = self.tickCount;
            pumpChain();
         }
      }
   }

   private static void startCut(ClientLevel level, LocalPlayer self) {
      BlockPos standing = self.blockPosition().below();
      Cut found = FloorEntry.of(level, standing);
      if (!found.ok()) {
         Logger.info("blood blink: no way in at " + standing.toShortString() + ": " + found.failure());
         Logger.info("blood blink: the roof can't be cut, " + found.failure());
         give("the roof there can't be cut through");
      } else {
         cut = found;
         digsLeft = found.depth();
         if (crouchHeld) {
            PathfinderWarps.holdCrouch(false);
            crouchHeld = false;
         }

         holdBreaker(self);
         Logger.info(
            "blood blink: cutting in at "
               + standing.toShortString()
               + ", "
               + found.depth()
               + " blocks of roof, the room's air at y "
               + found.airY()
               + ", death tick "
               + DeathTick.ticksLeft()
         );
         to(Step.CUT, self);
      }
   }

   private static void cutIn(ClientLevel level, LocalPlayer self) {
      trackBreaker(self);
      List<BlockPos> left = new ArrayList();

      for (BlockPos pos : cut.digs()) {
         if (!level.getBlockState(pos).isAir()) {
            left.add(pos);
         }
      }

      digsLeft = left.size();
      if (left.isEmpty()) {
         Logger.info("blood blink: the column is open, falling in from " + self.blockPosition().toShortString() + ", death tick " + DeathTick.ticksLeft());
         to(Step.FALL, self);
      } else {
         if (breakerSince < 0) {
            holdBreaker(self);
         } else if (breakerSince < self.tickCount) {
            int dug = DungeonBreakerAuraModule.digHeld(left);
            if (dug > 0) {
               Logger.info(
                  "blood blink: cut "
                     + dug
                     + " of "
                     + left.size()
                     + " left, feet "
                     + String.format(Locale.ROOT, "%.2f", self.getY())
                     + ", tick "
                     + self.tickCount
               );
            }
         }

         if (self.tickCount - stepSince > 60) {
            give("the roof wouldn't break (" + digsLeft + " of " + cut.depth() + " blocks left)");
         }
      }
   }

   private static void falling(LocalPlayer self) {
      BlockPos at = self.blockPosition();
      if (Math.abs(at.getX() - cut.column().getX()) <= 2 && Math.abs(at.getZ() - cut.column().getZ()) <= 2) {
         if (self.onGround() && self.getY() < cut.airY() + 1) {
            Logger.info(
               "blood blink: landed inside at "
                  + self.blockPosition().toShortString()
                  + ", "
                  + (self.tickCount - startedAt)
                  + " ticks in all"
                  + (bailed ? ", short of Blood" : "")
            );
            finish(
               bailed
                  ? "the dungeon's pulse was about to come round, so it dropped into the room below instead. You're inside and alive, but short of Blood"
                  : "you're in the Blood room",
               true
            );
         } else {
            if (self.tickCount - stepSince > 120) {
               give("the drop into the room never finished");
            }
         }
      } else {
         Logger.info(
            "blood blink: moved off the cut at "
               + cut.column().toShortString()
               + " to "
               + at.toShortString()
               + " on the way down, death tick "
               + DeathTick.ticksLeft()
         );
         give("something moved you off the roof on the way down — most likely the dungeon's pulse");
      }
   }

   private static boolean bloodChunksHere(LocalPlayer self, BlockPos cell) {
      return WorldSlab.chunkLoaded(self.level(), cell.getX(), cell.getZ());
   }

   private static final class Pump {
      @EventHandler
      private void onChat(ChatPacketEvent event) {
         BloodBlink.onChat(event);
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         BloodBlink.onWorld(event);
      }

      @EventHandler
      private void onPreTick(PreClientTickEvent event) {
         BloodBlink.onPreTick(event);
      }
   }
}
