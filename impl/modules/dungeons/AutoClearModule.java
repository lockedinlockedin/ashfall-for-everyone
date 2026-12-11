package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.etherpath.dungeon.RoomConnections;
import com.notmeower.client.etherpath.dungeon.RoomRoute;
import com.notmeower.client.etherpath.dungeon.SecretRun;
import com.notmeower.client.etherpath.dungeon.WarpRoute;
import com.notmeower.client.etherpath.dungeon.RoomConnections.Link;
import com.notmeower.client.etherpath.dungeon.RoomRoute.Crossing;
import com.notmeower.client.etherpath.dungeon.WarpRoute.Hop;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$State;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.practice.PracticeMap;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.1;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Clump;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Goal;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Spot;
import com.notmeower.client.impl.modules.dungeons.ClearPlan.Doors;
import com.notmeower.client.impl.modules.dungeons.ClearPlan.Edge;
import com.notmeower.client.impl.modules.dungeons.ClearPlan.Reach;
import com.notmeower.client.impl.modules.dungeons.ClearPlan.Step;
import com.notmeower.client.impl.modules.dungeons.ClearRoute.Floor;
import com.notmeower.client.impl.modules.dungeons.ClearRoute.Stop;
import com.notmeower.client.impl.modules.dungeons.KingMidasCrypt.Status;
import com.notmeower.client.impl.modules.dungeons.ShotMath.ArrowShot;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import com.notmeower.client.impl.utils.AbilityPress;
import com.notmeower.client.impl.utils.ArrowAim;
import com.notmeower.client.impl.utils.HandTurn;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.HumanAim;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.SmoothView;
import com.notmeower.client.impl.utils.StarredTracker;
import com.notmeower.client.impl.utils.HandTurn.Style;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.pathfind.Avoid;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class AutoClearModule extends Module {
   public static AutoClearModule I;
   private static final String DUNGEONBREAKER = "DUNGEONBREAKER";
   static final String WITHER_KEY = "Wither Key";
   static final String BLOOD_KEY = "Blood Key";
   private static final int QUIET_TICKS = 3;
   private static final int KEY_DROP_TICKS = 10;
   static final int ROOM_TIMEOUT_TICKS = 1200;
   Vec3 walkFrom;
   int walkTick;
   String walkWalker = "none";
   static final int STALL_WINDOW_TICKS = 20;
   private static final int CALM_AFTER = 6;
   private static final double ON_THE_WAY_NEAR = 12.0;
   private static final double ON_THE_WAY_GOAL = 12.0;
   private static final double ON_THE_WAY_MARGIN = 6.0;
   static final double LEGIT_WALK = 15.0;
   double sinceWarp = Double.MAX_VALUE;
   static final double IMPACT_ON = 0.75;
   int impactMisses;
   private static final double IMPACT_JUMP = 1.7;
   long impactAimSince = -4611686018427387904L;
   long impactSent = -4611686018427387904L;
   Vec3 impactLanding;
   BlockPos impactAim;
   Entity impactHead;
   boolean hyperionWalk;
   final Set<Long> badImpact = new HashSet();
   final Set<Integer> impactGroup = new HashSet();
   static final int LEGIT_MAX_HOPS = 1;
   BlockPos strideTo;
   String strideRoom;
   com.notmeower.client.etherpath.PathfinderWarps.Hop directHop;
   BlockPos stridedFor;
   private int strideCount;
   private static final int MAX_STRIDES = 2;
   private static final double AHEAD_GAIN = 4.0;
   private static final double AHEAD_ANGLE = 45.0;
   static final double ENOUGH_FLOOR = 0.5;
   static final int ENOUGH_TICKS = 30;
   static final int SPOT_RANGE = 6;
   static final double CLUMP_LINK = 4.0;
   private static final double HOP_COST = 4.0;
   private static final double LEAVE_COST = 12.0;
   private static final double FOCUS_HEAD_START = 6.0;
   private static final double NEAR_CLEARED = 12.0;
   public final ModeSetting weapon = this.register(
      new ModeSetting("Weapon", "Hyperion", "Hyperion", "Spirit Sceptre", "Terminator")
         .describe(
            "What it kills with. The Hyperion and the Spirit Sceptre hit all round where you stand, so it goes into the middle of each group and strikes the ground there; the Terminator shoots them one after another from wherever it can see them."
         )
   );
   public final ModeSetting type = this.register(
      new ModeSetting("Type", "Blatant", "Blatant", "Semi Legit", "Legit")
         .describe(
            "How it moves and looks around. Blatant chains its warps and snaps your view onto each target; Semi Legit runs and uses the Aspect of the Void down almost every stretch, warping only over big gaps, and turns your view the way a hand would; Legit does the same but runs more of the way, using the Aspect of the Void on the longer stretches."
         )
   );
   public final BooleanSetting enterTraps = this.register(
      new BooleanSetting("Enter Traps", true)
         .describe("Lets it go into trap rooms to clear them. Off, it never sets foot in one, leaves their mobs, and goes the long way round them.")
   );
   public final ModeSetting doors = this.register(
      new ModeSetting("Doors", "Wither", "Off", "Wither", "Wither and Blood", "Blood Rush")
         .describe(
            "Which shut doors it opens to reach more rooms, with the key it picked up. With Blood, the blood door is opened once every other room is clear. Blood Rush clears only the rooms on the way to the blood room, takes each key they drop, opens each door, and stops once the blood door is open."
         )
   );
   final NumberSetting warpBeyond = this.register(
      new NumberSetting("Walk Within", 5.0, 3.0, 60.0, 1.0, "blocks")
         .describe(
            "Walks to anything this close and etherwarps to anything further, higher up or over a gap. Needs an Aspect of the Void on your hotbar to warp."
         )
   );
   private final NumberSetting hyperionRadius = this.register(
      new NumberSetting("Hyperion Radius", 5.5, 2.0, 8.0, 0.5, "blocks")
         .describe("How far round you a Hyperion hit reaches. It stands where one hit catches the most starred mobs.")
   );
   private final NumberSetting sceptreRadius = this.register(
      new NumberSetting("Sceptre Radius", 5.5, 2.0, 8.0, 0.5, "blocks").describe("How far round where you stand a Spirit Sceptre hit on the ground reaches.")
   );
   public final BooleanSetting autoStart = this.register(
      new BooleanSetting("Auto Start", false).describe("Turns Auto Clear on by itself when a dungeon run starts, on the last second of the countdown.")
   );
   final AbilityPress clicker = new AbilityPress("autoclear").readyWhenDelayReaches(1).taps();
   AutoClearModule.Phase phase = AutoClearModule.Phase.PICK;
   Goal goal;
   BlockPos goalPos;
   String goalRoom;
   boolean crossRoom;
   int plannedHits;
   final Set<Integer> walkGroup = new HashSet();
   int walkFollows;
   final Map<Integer, Vec3> followSeen = new HashMap();
   Entity plannedAim;
   int keyId = -1;
   boolean bloodKey;
   Step door;
   int phaseTicks;
   int roomTicks;
   int roomStale;
   int seenIn;
   Room lastRoom;
   boolean warpTried;
   BlockPos lastWarpTarget;
   BlockPos lastSpot;
   int spotTries;
   boolean startedWarp;
   Runnable ownTrip;
   private boolean foreignSaid;
   volatile String warpResult;
   final List<Integer> struck = new ArrayList();
   AutoClearModule.Weapon arms = AutoClearModule.Weapon.HYPERION;
   AutoClearModule.Type style = AutoClearModule.Type.BLATANT;
   int onTarget;
   final HandTurn hand = new HandTurn();
   final Map<Integer, Long> inFlight = new HashMap();
   final Map<Integer, Integer> arrowsOut = new HashMap();
   double arrowDamage;
   final Set<Integer> aimed = new HashSet();
   final Map<Integer, Integer> arrowMisses = new HashMap();
   final Set<Integer> notFromHere = new HashSet();
   BlockPos notFromHereSpot;
   ArrowShot nocked;
   boolean salvationSpent;
   long nextShot;
   int shotInterval;
   boolean clicking;
   boolean swung;
   ArrowShot runShot;
   private boolean headHeld;
   boolean groundHead;
   private long releasedTick = Long.MIN_VALUE;
   final Set<Integer> focus = new HashSet();
   boolean focusWait;
   final Map<Integer, Float> healthAt = new HashMap();
   Room strikeRoom;
   int spotPresses;
   int tries;
   boolean handReady;
   long swapTick = Long.MIN_VALUE;
   int landedBefore;
   int silentPresses;
   boolean bloodOpened;
   final Set<Integer> skippedMobs = new HashSet();
   final Set<BlockPos> unreachable = new HashSet();
   final Map<Integer, Long> engaged = new HashMap();
   private static final double ENGAGED_FIRST = 40.0;
   final Set<Integer> unpredictable = new HashSet();
   boolean presumedSurvived;
   long lastDeath = -1000L;
   BlockPos lastGood;
   private int reachWalks;
   BlockPos failedFrom;
   String failedRoom;
   int failedHere;
   final Set<BlockPos> walkedBackFrom = new HashSet();
   final Set<Long> failedDoors = new HashSet();
   BlockPos sweepCell;
   private int doorRetries;
   private static final int DOOR_RETRIES = 2;
   private int skipRetries;
   private int strayRetries;
   private static final int STRAY_RETRIES = 2;
   private static final int SKIP_RETRIES = 2;
   final Set<Integer> failedKeys = new HashSet();
   String outcome;
   private boolean armed;
   private boolean wasQuiet;
   private boolean wasNoJump;
   private boolean wasVisible;
   private boolean wasNoWarp;
   private boolean refused;
   private static boolean startListening;
   private static final String START_LINE = "Starting in 1 second.";
   private static final AutoClearModule.AutoStarter START_LISTENER = new AutoClearModule.AutoStarter();
   static final Pattern COLOUR_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final String[] REFUSALS = new String[]{
      "You cannot use abilities in this room!", "A mystical force in this room prevents you from using that ability!"
   };
   private static final String NO_SPACE = "You don't have enough space in your inventory to pick up this item!";
   private boolean witherKeyLine;
   boolean bloodKeyLine;
   private boolean serverShift;
   private volatile int serverSlot = -1;
   private boolean crouchHeld;
   private int shiftDesync;
   private int recrouches;
   private static final long SLOW_TICK_MS = 50L;
   int searchesThisTick;
   private int screenTicks;
   private static final int HOLD_NOTE_TICKS = 12;
   private static final int WATCH_TICKS = 40;
   private static final int WARP_PLANNING_TICKS = 100;
   static final double WATCH_MOVE = 1.5;
   private Vec3 watchAnchor;
   private long watchDone;
   private int watchTicks;
   private Set<String> keyRooms;
   private final Set<Integer> metStopped = new HashSet();
   private static final double MET_MARGIN = 3.0;
   public static final String SERVER_RULES = "ashfall.autoclear.serverRules";
   static boolean serverRules;
   long lastPressTick = -4611686018427387904L;
   Vec3 lastPressAt = Vec3.ZERO;
   final Map<String, Double> floorOf = new HashMap();
   final Set<Integer> offFloorSaid = new HashSet();
   final Set<Integer> raisedMinibosses = new HashSet();
   final Map<String, List<Double>> heightsOf = new HashMap();
   private final Map<Long, Edge> doorSeen = new HashMap();
   private final Map<Long, Edge> doorFirstSeen = new HashMap();
   ClearRoute$Route route = ClearRoute$Route.NONE;
   private String routeLine;
   private String routePrefer;
   private Set<String> routeTodo = Set.of();
   private final Map<String, ArmorStand> standIn = new HashMap();
   private final TripGuard tripGuard = new TripGuard();
   private double tripLeft = Double.NaN;
   private String tripLeftFor;
   private static final int TRIP_LEFT_EVERY = 5;
   int quickWalks;
   BlockPos quickGoal;
   private static final double BLOOD_NEAR = 32.0;
   private int endRetries;
   private static final int END_RETRIES = 1;
   final Map<String, Integer> roomFails = new HashMap();
   long startedAt;
   static final int GATE_TICKS = 60;
   final Map<Long, Integer> doorFails = new HashMap();
   private int keyRetries;
   private static final int KEY_RETRIES = 1;
   private final Set<String> guardFiredFor = new HashSet();
   private final KingMidasCrypt kingMidas = new KingMidasCrypt();
   BlockPos walkOutFailedAt;
   private final Set<BlockPos> doorsWarpedTo = new HashSet();
   private static final double DOOR_WARP_OVER = 12.0;
   private long arrivedAt = -1L;
   private static final float LEGIT_TURN_CAP = 38.0F;
   private static final float SEMI_TURN_CAP = 80.0F;
   private static final float LEGIT_SHOT_CAP = 70.0F;
   long cameraStepTick = Long.MIN_VALUE;
   final ClearStats stats = new ClearStats(this);
   final OnTheRun onTheRun = new OnTheRun(this);
   final TerminatorShots terminator = new TerminatorShots(this);
   final HyperionStrikes hyperion = new HyperionStrikes(this);
   final Engagement engagement = new Engagement(this);
   final PuzzleTurns puzzles = new PuzzleTurns(this);
   final DoorsAndKeys doorsAndKeys = new DoorsAndKeys(this);
   final Travel travel = new Travel(this);
   final RoomBook roomBook = new RoomBook(this);
   final RoomTours tours = new RoomTours(this);

   boolean aheadOf(LocalPlayer self, BlockPos landing, BlockPos goal) {
      double now = ClearGround.distanceTo(self, goal);
      if (Math.sqrt(landing.above().distSqr(goal)) > now - 4.0) {
         return false;
      } else {
         double dx = landing.getX() + 0.5 - self.getX();
         double dz = landing.getZ() + 0.5 - self.getZ();
         if (dx * dx + dz * dz < 4.0) {
            return true;
         } else {
            double toGoal = Math.atan2(goal.getZ() + 0.5 - self.getZ(), goal.getX() + 0.5 - self.getX());
            return Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx) - toGoal))) <= 45.0;
         }
      }
   }

   Hop firstHop(BlockPos pos) {
      List<Hop> hops = CrossRoomRun.preview(this.goalRoom, this.goal == Goal.ROOM ? null : pos);
      return hops != null && !hops.isEmpty() ? (Hop)hops.get(0) : null;
   }

   boolean strideSpent(BlockPos pos) {
      return pos != null && pos.equals(this.stridedFor) && this.strideCount >= 2;
   }

   void noteStride() {
      if (this.goalPos != null && this.goalPos.equals(this.stridedFor)) {
         this.strideCount++;
      } else {
         this.stridedFor = this.goalPos;
         this.strideCount = 1;
      }
   }

   public AutoClearModule() {
      super("Auto Clear", "Kills a dungeon's starred mobs room by room", Category.DUNGEONS, -1);
      I = this;
      this.hyperionRadius.visibleWhen(() -> this.weapon.is("Hyperion"));
      this.sceptreRadius.visibleWhen(() -> this.weapon.is("Spirit Sceptre"));
      if (!startListening) {
         startListening = true;
         AshFallClient.eventBus.register(START_LISTENER);
      }
   }

   public Set<String> visited() {
      return Set.copyOf(this.roomBook.visited);
   }

   public int walks() {
      return this.stats.walks;
   }

   public int warps() {
      return this.stats.warps;
   }

   public String phaseName() {
      return this.phase.name();
   }

   public int kills() {
      return this.stats.kills;
   }

   public int strikes() {
      return this.stats.strikes;
   }

   public int salvations() {
      return this.stats.salvations;
   }

   public int doorClicks() {
      return this.stats.doorClicks;
   }

   public int keysTaken() {
      return this.stats.keysTaken;
   }

   public String outcome() {
      return this.outcome;
   }

   @Override
   protected void onEnable() {
      this.resetRun();
      this.serverSlot = -1;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null) {
         this.refused = true;
      } else if (LocationUtils.isCurrentArea(Island.DUNGEON) && !LocationUtils.inDungeonBoss()) {
         this.arms = AutoClearModule.Weapon.of(this.weapon.getValue());
         this.style = AutoClearModule.Type.of(this.type.getValue());
         if (Hotbar.slotOfId(self, this.weaponId()) == null) {
            this.refuse("Auto Clear needs a " + this.weaponName() + " on your hotbar.");
         } else if (!Autopilot.active() && !CrossRoomRun.running() && !RouteRunner.running() && !SecretRun.running()) {
            this.armed = true;
            this.wasQuiet = PathfinderModule.quiet;
            this.wasNoJump = PathfinderModule.noJump;
            PathfinderModule.quiet = true;
            PathfinderModule.noJump = false;
            if (PathfinderModule.I != null) {
               PathfinderModule.I.applyConfig();
            }

            PathfinderPointsModule.wantDungeonGraph();
            this.wasVisible = PathfinderWarps.visible;
            PathfinderWarps.pressOnTheMove = true;
            CrossRoomRun.maxHops = this.style.walks() ? 1 : 0;
            this.wasNoWarp = WarpRoute.keepOutOfNoWarpRooms;
            WarpRoute.keepOutOfNoWarpRooms = true;
            PathfinderWarps.visible = this.style.visible;
            if (PuzzleSolversModule.I != null) {
               PuzzleSolversModule.I.driveArms(true);
            }

            this.shotInterval = shotInterval(minecraft);
            serverRules = !minecraft.hasSingleplayerServer() || Boolean.getBoolean("ashfall.autoclear.serverRules");
            SmoothView.set(true);
            AshFallClient.eventBus.unregister(this);
            AshFallClient.eventBus.register(this);
            this.startedAt = this.clicker.tick();
            Logger.info(
               "auto clear start, weapon="
                  + this.weaponName()
                  + " type="
                  + this.style.label
                  + " doors="
                  + this.doors.getValue()
                  + " warpBeyond="
                  + this.warpBeyond.get()
                  + " radius="
                  + this.radius()
                  + (this.arms == AutoClearModule.Weapon.TERMINATOR ? " shotInterval=" + this.shotInterval : "")
            );
         } else {
            this.refuse("Auto Clear: something else is already moving you. Stop it first.");
         }
      } else {
         this.refuse("Auto Clear only works in a dungeon, before the boss.");
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String plain = COLOUR_CODE.matcher(event.getMessage()).replaceAll("").trim();
         Matcher hit = Engagement.HIT_LINE.matcher(plain);
         if (hit.find() && Integer.parseInt(hit.group(1)) > 0) {
            this.engagement.hitSince = this.clicker.tick();
         }

         LocalPlayer listener = Minecraft.getInstance().player;
         if (plain.equals("There are blocks in the way!") && listener != null && listener.tickCount - this.onTheRun.transmitPressedAt <= 12) {
            this.stats.blockedLines++;
            this.onTheRun.blockedHeardAt = listener.tickCount;
         }

         if (plain.endsWith(" has obtained Wither Key!")) {
            this.witherKeyLine = true;
         } else if (plain.endsWith(" opened a WITHER door!")) {
            this.witherKeyLine = false;
         } else if (plain.endsWith(" has obtained Blood Key!")) {
            this.bloodKeyLine = true;
         }

         if (listener != null
            && (
               plain.endsWith(" has obtained Wither Key!")
                  || plain.endsWith(" has obtained Blood Key!")
                  || plain.equals("You don't have enough space in your inventory to pick up this item!")
            )) {
            ClientLevel level = Minecraft.getInstance().level;
            DoorsAndKeys.logKey(
               plain.equals("You don't have enough space in your inventory to pick up this item!") ? "heard no space" : "heard taken",
               listener,
               level != null && this.keyId >= 0 ? level.getEntity(this.keyId) : null
            );
         }

         for (String refusal : REFUSALS) {
            if (plain.equals(refusal)) {
               Room here = DungeonScanner.current();
               if (here != null && WarpRoute.refusedRooms.add(here.data().name())) {
                  Logger.warn("auto clear heard an ability refused, room=" + here.data().name() + "; no warps there this run");
               }
            }
         }
      }
   }

   boolean witherKey() {
      return this.witherKeyLine || ScoreboardUtils.hasWitherKey();
   }

   boolean holdsBloodKey() {
      return this.bloodKeyLine || ScoreboardUtils.hasBloodKey();
   }

   String weaponId() {
      return this.arms.id;
   }

   String weaponName() {
      return this.arms.label;
   }

   double radius() {
      return this.arms == AutoClearModule.Weapon.HYPERION ? this.hyperionRadius.get() : this.sceptreRadius.get();
   }

   static int shotInterval(Minecraft minecraft) {
      Integer speed = SharpShooter.attackSpeed(minecraft);
      if (speed == null) {
         return 4;
      } else {
         return speed <= 11 ? 9 : (speed <= 40 ? 7 : (speed <= 66 ? 5 : 4));
      }
   }

   private void refuse(String line) {
      Chat.warn(line);
      this.outcome = line;
      this.refused = true;
   }

   @Override
   protected void onDisable() {
      if (Autopilot.active()) {
         Autopilot.stop();
      }

      Avoid.keepOut(new int[0][]);
      if (this.startedWarp && CrossRoomRun.running()) {
         CrossRoomRun.cancel();
      }

      if (this.directHop != null && PathfinderWarps.holdsHands()) {
         PathfinderWarps.cancel();
      }

      this.directHop = null;
      PathfinderWarps.releaseCrouch();
      HumanAim.release();
      PathfinderWarps.holdCrouch(false);
      this.crouchHeld = false;
      SilentAim.release(AutoClearModule.class);
      this.groundHead = false;
      SmoothView.calm(false);
      SmoothView.set(false);
      Autopilot.setLookFree(false);
      this.headHeld = false;
      this.clicker.reset();
      if (this.armed) {
         this.armed = false;
         PathfinderModule.quiet = this.wasQuiet;
         PathfinderModule.noJump = this.wasNoJump;
         PathfinderWarps.visible = this.wasVisible;
         PathfinderWarps.pressOnTheMove = false;
         CrossRoomRun.maxHops = 0;
         WarpRoute.keepOutOfNoWarpRooms = this.wasNoWarp;
         WarpRoute.refusedRooms.clear();
         if (PuzzleSolversModule.I != null) {
            PuzzleSolversModule.I.driveArms(false);
         }
      }

      Logger.info(
         "auto clear end, outcome="
            + this.outcome
            + " rooms="
            + this.roomBook.cleared.size()
            + " strikes="
            + this.stats.strikes
            + " kills="
            + this.stats.kills
            + " walks="
            + this.stats.walks
            + " follows="
            + this.stats.follows
            + " warps="
            + this.stats.warps
            + " doorClicks="
            + this.stats.doorClicks
            + " keysTaken="
            + this.stats.keysTaken
            + " impactHops="
            + this.stats.impactHops
            + " prefires="
            + this.stats.prefires
            + " unpressedInReach="
            + this.stats.unpressedInReach
            + " drift="
            + (this.stats.driftLegs - this.stats.driftFails)
            + "/"
            + this.stats.driftLegs
            + " stalls="
            + this.stats.stalls
            + " transmissions="
            + this.stats.transmissions
            + " shortLandings="
            + this.stats.offLandings
            + "/"
            + this.stats.blockedLines
            + " arriveToPress="
            + this.stats.arriveToPressLine()
            + " travel="
            + this.stats.travelShares()
            + " phaseTicks="
            + this.stats.phaseTimes()
      );
   }

   private void resetRun() {
      this.phase = AutoClearModule.Phase.PICK;
      this.goal = null;
      this.goalPos = null;
      this.goalRoom = null;
      this.plannedHits = 0;
      this.plannedAim = null;
      this.strideTo = null;
      this.directHop = null;
      this.stridedFor = null;
      this.strideCount = 0;
      this.impactGroup.clear();
      this.badImpact.clear();
      this.impactAim = null;
      this.impactSent = -4611686018427387904L;
      this.impactLanding = null;
      this.stats.reset();
      this.arrivedAt = -1L;
      this.onTheRun.reset();
      this.walkOutFailedAt = null;
      this.tours.reset();
      this.travel.reset();
      this.engagement.reset();
      Arrays.fill(this.stats.phaseTime, 0);
      this.keyId = -1;
      this.door = null;
      this.phaseTicks = 0;
      this.roomTicks = 0;
      this.seenIn = 0;
      this.lastRoom = null;
      this.warpTried = false;
      this.lastWarpTarget = null;
      this.lastSpot = null;
      this.spotTries = 0;
      this.startedWarp = false;
      this.warpResult = null;
      this.struck.clear();
      this.runShot = null;
      this.headHeld = false;
      this.groundHead = false;
      this.healthAt.clear();
      this.engaged.clear();
      this.roomBook.reset();
      this.route = ClearRoute$Route.NONE;
      this.routeLine = null;
      this.routePrefer = null;
      this.tripGuard.reset();
      this.tripLeft = Double.NaN;
      this.doorSeen.clear();
      this.doorFirstSeen.clear();
      this.puzzles.reset();
      this.lastPressTick = -4611686018427387904L;
      this.unpredictable.clear();
      this.swapTick = -4611686018427387904L;
      this.releasedTick = Long.MIN_VALUE;
      this.cameraStepTick = Long.MIN_VALUE;
      this.impactMisses = 0;
      this.impactAimSince = -4611686018427387904L;
      this.hyperion.reset();
      this.presumedSurvived = false;
      this.roomStale = 0;
      this.focus.clear();
      this.focusWait = false;
      this.strikeRoom = null;
      this.inFlight.clear();
      this.arrowsOut.clear();
      this.arrowDamage = 0.0;
      this.aimed.clear();
      this.arrowMisses.clear();
      this.notFromHere.clear();
      this.notFromHereSpot = null;
      this.nocked = null;
      this.nextShot = 0L;
      this.salvationSpent = false;
      this.clicking = false;
      this.silentPresses = 0;
      this.bloodOpened = false;
      this.witherKeyLine = false;
      this.bloodKeyLine = false;
      this.doorsWarpedTo.clear();
      this.watchAnchor = null;
      this.watchTicks = 0;
      this.skippedMobs.clear();
      this.floorOf.clear();
      this.heightsOf.clear();
      this.offFloorSaid.clear();
      this.raisedMinibosses.clear();
      this.metStopped.clear();
      this.roomFails.clear();
      this.doorFails.clear();
      this.endRetries = 0;
      this.quickWalks = 0;
      this.quickGoal = null;
      this.keyRetries = 0;
      this.impactHead = null;
      this.lastDeath = -1000L;
      this.unreachable.clear();
      this.lastGood = null;
      this.failedFrom = null;
      this.failedRoom = null;
      this.failedHere = 0;
      this.walkedBackFrom.clear();
      this.failedDoors.clear();
      this.sweepCell = null;
      WarpRoute.refusedRooms.clear();
      this.doorRetries = 0;
      this.skipRetries = 0;
      this.strayRetries = 0;
      this.sinceWarp = Double.MAX_VALUE;
      this.failedKeys.clear();
      this.guardFiredFor.clear();
      this.kingMidas.reset();
      this.walkFollows = 0;
      this.followSeen.clear();
      this.walkGroup.clear();
      this.keyRooms = null;
      this.onTheRun.moveStrikeLogged = -1073741824;
      this.outcome = null;
      this.refused = false;
      this.clicker.reset();
   }

   private void finish(String line, boolean problem) {
      this.outcome = line;
      Logger.info("auto clear map: " + this.mapLine());
      if (problem) {
         Chat.warn(line);
      } else {
         Chat.send(line);
      }

      this.setEnabled(false);
   }

   void stop(String why) {
      this.finish("Auto Clear: stopped, " + why + ".", true);
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.outcome = "the world changed";
      this.setEnabled(false);
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      if (this.crouchHeld && event.getPacket() instanceof ServerboundPlayerInputPacket input && !input.input().shift()) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null && self.input.keyPresses.shift()) {
            event.cancel();
            Logger.info("auto clear keeps the server crouched under its crouch, a stand-up dropped, tick " + self.tickCount);
            return;
         }
      }

      this.clicker.sawPacket(event.getPacket());
      if (this.clicking && event.getPacket() instanceof ServerboundSwingPacket) {
         this.swung = true;
      }
   }

   @EventHandler
   private void onSent(PacketSentEvent event) {
      if (event.getPacket() instanceof ServerboundPlayerInputPacket input) {
         this.serverShift = input.input().shift();
      }

      if (event.getPacket() instanceof ServerboundSetCarriedItemPacket carried) {
         this.serverSlot = carried.getSlot();
      }

      if (this.phase == AutoClearModule.Phase.PUZZLE
         && (
            event.getPacket() instanceof ServerboundUseItemPacket
               || event.getPacket() instanceof ServerboundUseItemOnPacket
               || event.getPacket() instanceof ServerboundInteractPacket
               || event.getPacket() instanceof ServerboundAttackPacket
               || event.getPacket() instanceof ServerboundContainerClickPacket
               || event.getPacket() instanceof ServerboundSwingPacket
         )) {
         this.puzzles.puzzleActed = true;
         LocalPlayer self = Minecraft.getInstance().player;
         ItemStack used = self == null
            ? null
            : (this.serverSlot >= 0 && this.serverSlot < 9 ? self.getInventory().getItem(this.serverSlot) : self.getMainHandItem());
         if (event.getPacket() instanceof ServerboundUseItemPacket && used != null && used.is(Items.BOW)) {
            this.puzzles.bowShotTick = this.clicker.tick();
            this.puzzles.bowShotSeen = false;
            this.puzzles.bowShotPending = true;
         }
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      long began = System.nanoTime();
      AutoClearModule.Phase was = this.phase;
      this.searchesThisTick = 0;

      try {
         this.tick(event);
      } finally {
         long ms = (System.nanoTime() - began) / 1000000L;
         if (ms > 50L && this.isEnabled()) {
            Logger.warn(
               "auto clear slow tick, "
                  + ms
                  + " ms, phase "
                  + was
                  + " -> "
                  + this.phase
                  + ", goal="
                  + this.goal
                  + " room="
                  + this.goalRoom
                  + ", searches "
                  + this.searchesThisTick
            );
         }
      }
   }

   private void tick(PreClientTickEvent event) {
      this.clicker.beginTick();
      StarredTracker.update();
      if (Minecraft.getInstance().level != null && Minecraft.getInstance().player != null && this.isEnabled()) {
         this.roomBook.remember(Minecraft.getInstance().level, Minecraft.getInstance().player);
         this.roomBook.markSeenRooms(Minecraft.getInstance().level, Minecraft.getInstance().player);
         if (ClearMap.onServer() || PracticeMap.live()) {
            this.roomBook.fromTheMap(Minecraft.getInstance().level, Minecraft.getInstance().player);
         }
      }

      if (this.refused) {
         this.refused = false;
         this.setEnabled(false);
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         ClientLevel level = minecraft.level;
         if (self != null && level != null) {
            this.onTheRun.countTravel(self);
            if (this.impactLanding != null && (this.onTheRun.tickMoved > 1.7 || self.position().distanceTo(this.impactLanding) < 0.75)) {
               this.impactLanding = null;
               this.impactMisses = 0;
            }

            if (this.directHop != null
               && PathfinderWarps.holdsHands()
               && !RouteRunner.running()
               && !WorldWarps.running()
               && (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled())) {
               PathfinderWarps.tick();
               SilentSwap.applyPending();
            }

            if (PathfinderModule.userTookControl() && this.phase != AutoClearModule.Phase.PUZZLE) {
               this.stop("you took over");
            } else if (self.isDeadOrDying()) {
               this.stop("you died");
            } else if (LocationUtils.inDungeonBoss()) {
               this.stop("you're in the boss");
            } else if (minecraft.screen != null && !(minecraft.screen instanceof ChatScreen)) {
               if (++this.screenTicks == 12) {
                  Logger.info("auto clear waits on an open screen, " + minecraft.screen.getClass().getSimpleName() + ", phase " + this.phase);
               }
            } else {
               this.screenTicks = 0;
               this.phaseTicks++;
               Room standingIn = DungeonScanner.current();
               if (standingIn != null && standingIn != this.lastRoom) {
                  this.lastRoom = standingIn;
                  this.roomTicks = 0;
                  this.roomStale = 0;
               }

               this.roomTicks++;
               this.roomStale++;
               this.stats.phaseTime[this.phase.ordinal()]++;
               this.engagement.settlePresumed(level, this.clicker.tick());
               this.engagement.noteEngaged(level);
               if (this.arms == AutoClearModule.Weapon.TERMINATOR) {
                  this.terminator.settleArrows(level, this.clicker.tick());
                  this.terminator.salvationReady(Minecraft.getInstance());
               }

               for (int pass = 0; pass < 3 && this.isEnabled(); pass++) {
                  AutoClearModule.Phase before = this.phase;
                  this.dispatch(self, level);
                  if (this.phase == before
                     || this.phase != AutoClearModule.Phase.PICK && this.phase != AutoClearModule.Phase.SETTLE && this.phase != AutoClearModule.Phase.STRIKE) {
                     break;
                  }
               }

               boolean hold = this.isEnabled()
                  && this.phase == AutoClearModule.Phase.WALK
                  && (
                     this.runShot != null
                        || this.engagement.prefiring
                        || this.onTheRun.transmit == OnTheRun$Transmit.AIMING
                        || this.onTheRun.transmit == OnTheRun$Transmit.SENT
                  );
               if (hold && !this.headHeld) {
                  HumanAim.release();
               }

               this.headHeld = hold;
               Autopilot.setLookFree(
                  hold || this.isEnabled() && (this.onTheRun.driftTo != null || this.phase == AutoClearModule.Phase.WALK && this.onTheRun.legitTurnIn)
               );
               boolean standing = this.phase == AutoClearModule.Phase.PICK
                  || this.phase == AutoClearModule.Phase.SETTLE
                  || this.phase == AutoClearModule.Phase.WARP
                  || this.phase == AutoClearModule.Phase.STRIKE
                  || this.phase == AutoClearModule.Phase.CONFIRM;
               boolean legitHold = this.phase == AutoClearModule.Phase.SETTLE
                  || this.phase == AutoClearModule.Phase.WARP
                  || this.style != AutoClearModule.Type.LEGIT
                     && this.arms != AutoClearModule.Weapon.HYPERION
                     && (
                        this.phase == AutoClearModule.Phase.STRIKE && !this.terminator.volleySpent
                           || this.phase == AutoClearModule.Phase.CONFIRM && !this.terminator.finalPress
                     );
               boolean crouch = this.isEnabled()
                  && (
                     !Autopilot.active() && this.onTheRun.driftTo == null && (this.style.walks() ? legitHold : standing)
                        || this.onTheRun.tankStrafe && this.phase == AutoClearModule.Phase.STRIKE
                  );
               if (crouch && self.input.keyPresses.shift() && !this.serverShift) {
                  if (++this.shiftDesync >= 2) {
                     Logger.info("auto clear takes its crouch again, the server was last told standing, tick " + self.tickCount);
                     crouch = false;
                     this.shiftDesync = 0;
                     this.recrouches++;
                  }
               } else {
                  this.shiftDesync = 0;
               }

               PathfinderWarps.holdCrouch(crouch);
               this.crouchHeld = crouch;
               SmoothView.calm(this.phase == AutoClearModule.Phase.WALK && this.phaseTicks > 6 && !hold);
               if (this.isEnabled()) {
                  this.guardTrip(self, level);
                  this.watch(self, level);
               }
            }
         } else {
            this.outcome = "no world";
            this.setEnabled(false);
         }
      }
   }

   private void watch(LocalPlayer self, ClientLevel level) {
      if (this.foreignTrip()) {
         this.watchAnchor = null;
      } else {
         long done = this.stats.strikes
            + this.stats.kills
            + this.stats.keysTaken
            + this.stats.doorClicks
            + this.roomBook.cleared.size()
            + this.roomBook.givenUp.size()
            + this.skippedMobs.size()
            + this.unreachable.size();
         if (this.watchAnchor != null
            && done == this.watchDone
            && this.phase != AutoClearModule.Phase.DOOR_WAIT
            && this.phase != AutoClearModule.Phase.KEY_WAIT
            && this.phase != AutoClearModule.Phase.PUZZLE
            && !(self.position().distanceToSqr(this.watchAnchor) > 2.25)) {
            if (++this.watchTicks == 12) {
               Logger.info(
                  String.format(
                     Locale.ROOT,
                     "auto clear holding %d ticks in %s (%d in the phase), goal=%s room=%s, groundHead=%s walking=%s trip=%s chain=%s",
                     this.watchTicks,
                     this.phase,
                     this.phaseTicks,
                     this.goal,
                     this.goalRoom,
                     this.groundHead,
                     Autopilot.active(),
                     CrossRoomRun.running(),
                     PathfinderWarps.busy()
                  )
               );
            }

            if (this.watchTicks >= 40) {
               if (this.phase != AutoClearModule.Phase.WARP || !CrossRoomRun.running() || PathfinderWarps.busy() || this.watchTicks >= 100) {
                  for (String name : this.roomBook.provisional.keySet()) {
                     if (this.phase == AutoClearModule.Phase.PICK && this.roomBook.waitingOnTheMap(name)) {
                        return;
                     }
                  }

                  Logger.warn(
                     String.format(
                        Locale.ROOT,
                        "auto clear stalled %d ticks in %s, goal=%s room=%s at=%s; moving on",
                        this.watchTicks,
                        this.phase,
                        this.goal,
                        this.goalRoom,
                        self.blockPosition().toShortString()
                     )
                  );
                  this.watchTicks = 0;
                  this.watchAnchor = null;
                  this.stats.stalls++;
                  Autopilot.stop();
                  if (this.phase != AutoClearModule.Phase.WALK && this.phase != AutoClearModule.Phase.SETTLE && this.phase != AutoClearModule.Phase.WARP) {
                     this.enter(AutoClearModule.Phase.PICK);
                  } else {
                     if (CrossRoomRun.running()) {
                        CrossRoomRun.cancel();
                     }

                     this.travel.tripFailed("stalled");
                  }
               }
            }
         } else {
            this.watchAnchor = self.position();
            this.watchDone = done;
            this.watchTicks = 0;
         }
      }
   }

   private void dispatch(LocalPlayer self, ClientLevel level) {
      if (this.groundHead
         && this.phase != AutoClearModule.Phase.STRIKE
         && this.phase != AutoClearModule.Phase.CONFIRM
         && (this.phase != AutoClearModule.Phase.WALK || !this.engagement.walkGround && !this.engagement.arriveLook)) {
         if (this.releasedTick != this.clicker.tick()) {
            this.releasedTick = this.clicker.tick();
            this.engagement.releaseGround(self);
         }

         if (this.groundHead && this.phase != AutoClearModule.Phase.PICK && this.phase != AutoClearModule.Phase.WALK) {
            return;
         }
      }

      if (this.phase != AutoClearModule.Phase.WARP && this.phase != AutoClearModule.Phase.SETTLE && this.foreignTrip()) {
         if (!this.foreignSaid) {
            this.foreignSaid = true;
            this.releaseAim();
            Logger.info("auto clear waits for a trip it did not start, phase=" + this.phase);
         }
      } else {
         this.foreignSaid = false;
         switch (this.phase) {
            case PICK:
               this.pick(self, level);
               break;
            case WALK:
               this.travel.walk(self, level);
               break;
            case SETTLE:
               this.travel.settle(self);
               break;
            case WARP:
               this.travel.warp();
               break;
            case STRIKE:
               this.strike(self, level);
               break;
            case CONFIRM:
               this.engagement.confirm(self, level);
               break;
            case DOOR_AIM:
               this.doorsAndKeys.doorAim(Minecraft.getInstance(), self, level);
               break;
            case DOOR_WAIT:
               this.doorsAndKeys.doorWait(level);
               break;
            case KEY_WAIT:
               this.doorsAndKeys.keyWait(self, level);
               break;
            case TRANSMIT:
               this.onTheRun.gapTransmit(self, level);
               break;
            case STEP:
               if (!Autopilot.active() || this.phaseTicks > 15) {
                  Autopilot.stop();
                  this.enter(AutoClearModule.Phase.PICK);
               }
               break;
            case PUZZLE:
               this.puzzles.puzzle(self, level);
         }
      }
   }

   void enter(AutoClearModule.Phase next) {
      if (next != AutoClearModule.Phase.STRIKE && this.onTheRun.tankStrafe) {
         this.onTheRun.tankStrafe = false;
         if (this.style != AutoClearModule.Type.LEGIT) {
            this.onTheRun.endDrift(next == AutoClearModule.Phase.WALK);
         }
      }

      this.engagement.walkGround = false;
      this.engagement.arriveLook = false;
      this.terminator.volleySpent = false;
      this.terminator.finalPress = false;
      if (next != AutoClearModule.Phase.PICK) {
         this.onTheRun.reactTicks = 0;
      }

      if (next != AutoClearModule.Phase.STRIKE && next != AutoClearModule.Phase.CONFIRM && next != AutoClearModule.Phase.PICK) {
         this.onTheRun.endDrift(next == AutoClearModule.Phase.WALK);
      }

      if (next == AutoClearModule.Phase.CONFIRM) {
         this.onTheRun.redrawLegitGap();
      }

      if (next != AutoClearModule.Phase.WALK) {
         this.onTheRun.transmit = OnTheRun$Transmit.NONE;
         this.onTheRun.dropBurst();
         this.engagement.prefiring = false;
      }

      if (this.groundHead && !this.style.visible && next != AutoClearModule.Phase.STRIKE && next != AutoClearModule.Phase.CONFIRM) {
         SilentAim.release(AutoClearModule.class);
         this.groundHead = false;
      }

      if (next != AutoClearModule.Phase.WALK) {
         this.runShot = null;
         LocalPlayer self = Minecraft.getInstance().player;
         if (this.phase == AutoClearModule.Phase.WALK && this.walkFrom != null && self != null) {
            int ticks = self.tickCount - this.walkTick;
            double left = this.goalPos == null ? -1.0 : ClearGround.distanceTo(self, this.goalPos);
            if (this.travel.walkLength >= 20.0 && ticks > 0 && left >= 0.0 && left <= 6.0) {
               double sample = Mth.clamp((this.travel.walkLength - left) / ticks, 0.6, 4.0);
               this.travel.walkPace = this.travel.walkPace + 0.3 * (sample - this.travel.walkPace);
            }

            Logger.info(
               String.format(
                  Locale.ROOT,
                  "auto clear walk over, %d ticks, %.1f blocks from its start, %.1f from its goal, walker=%s, pace=%.2f%s",
                  ticks,
                  self.position().distanceTo(this.walkFrom),
                  left,
                  this.walkWalker,
                  this.travel.walkPace,
                  this.onTheRun.refusals()
               )
            );
            boolean quick = next == AutoClearModule.Phase.PICK && ticks <= 2 && self.position().distanceTo(this.walkFrom) < 1.5;
            this.quickWalks = quick && this.goalPos != null && this.goalPos.equals(this.quickGoal) ? this.quickWalks + 1 : (quick ? 1 : 0);
            this.quickGoal = quick ? this.goalPos : null;
            this.walkFrom = null;
         }
      }

      if (next == AutoClearModule.Phase.WALK) {
         Arrays.fill(this.onTheRun.transmitRefused, 0);
         this.onTheRun.legitFrom = null;
         this.onTheRun.legitTurnIn = this.style == AutoClearModule.Type.LEGIT;
         this.onTheRun.turnInLeft = 8;
         this.hyperionWalk = false;
         this.onTheRun.standToShoot = false;
      }

      this.phase = next;
      this.phaseTicks = 0;
      this.onTarget = 0;
   }

   private void pick(LocalPlayer self, ClientLevel level) {
      this.keepOutOfTraps(self);
      if (this.travel.placeHold > 0) {
         this.travel.placeHold--;
      } else if (this.onTheRun.reactTicks > 0 && this.onTheRun.driftTo != null && Autopilot.active()) {
         this.onTheRun.reactTicks--;
      } else {
         Room here = DungeonScanner.current();
         if (here == null) {
            here = this.lastRoom;
         }

         if (here == null) {
            if (this.phaseTicks > 40) {
               this.stop("it doesn't know which room you're in");
            }
         } else {
            if (here != this.lastRoom) {
               this.lastRoom = here;
               this.roomTicks = 0;
               this.roomStale = 0;
            }

            this.presumedSurvived = false;
            String name = here.data().name();
            this.roomBook.visited.add(name);
            if (!this.engagement.focusFlying(level)) {
               Doors edges = (cell, side) -> this.edge(level, cell, side);
               Map<Room, Reach> reach = ClearPlan.reach(DungeonMap::roomAtCell, edges, here, self.getX(), self.getZ());
               boolean witherDoors = !this.doors.is("Off");
               if (this.bloodRush() && this.bloodOpened) {
                  this.finish("Auto Clear: blood rush done, the blood door is open.", false);
               } else {
                  this.planRoute(self, level, edges, here, reach);
                  if (this.puzzles.quizOutAt >= 0L && !this.puzzles.quizBack()) {
                     Room quizRoom = ClearMap.roomNamed("Quiz");
                     Clump errand = quizRoom == null ? null : this.puzzles.quizErrand(level, self, quizRoom);
                     if (errand != null) {
                        this.hitOrGo(self, level, errand.mobs(), errand.room(), errand.room() != here);
                        return;
                     }
                  }

                  if (this.puzzles.quizOutAt >= 0L) {
                     this.puzzles.quizOutAt = -1L;
                     Room quizRoom = ClearMap.roomNamed("Quiz");
                     if (quizRoom != null && !ClearMap.sameRoom(quizRoom, here) && this.puzzles.puzzleToDo(quizRoom)) {
                        Logger.info("auto clear goes back to the Quiz, tick " + self.tickCount);
                        this.travel.travel(self, Goal.ROOM, ClearMap.entryOf(level, here, quizRoom), quizRoom.data().name(), true);
                        return;
                     }
                  }

                  if (this.puzzles.puzzleHere(here)) {
                     Autopilot.stop();
                     this.releaseAim();
                     Logger.info("auto clear leaves " + here.data().name() + " to the puzzle solver, tick " + self.tickCount);
                     this.puzzles.puzzleRoom = here.data().name();
                     this.puzzles.outOfPuzzle = 0;
                     this.puzzles.puzzleAnchor = null;
                     this.puzzles.puzzleIdle = 0;
                     this.puzzles.bowShotPending = false;
                     this.puzzles.bowDuds = 0;
                     this.enter(AutoClearModule.Phase.PUZZLE);
                  } else {
                     Clump target = this.nearestClump(level, self, reach);
                     ArmorStand keyHere = null;

                     for (boolean blood : new boolean[]{false, true}) {
                        ArmorStand key = this.doorsAndKeys.nearestKey(level, self, blood, reach);
                        if (key != null && here.cells().contains(ClearMap.cellOf(key.blockPosition()))) {
                           keyHere = key;
                        }
                     }

                     if (target != null) {
                        if (keyHere != null && target.room() != here) {
                           this.goKey(self, keyHere, here);
                        } else if (target.room() == here || !this.bloodOnTheWay(self, level, edges, here, reach)) {
                           if (ClearMap.sameRoom(target.room(), here) && this.roomStale > 1200) {
                              this.travel.giveUp(here, this.liveMobs(level, here));
                           } else {
                              this.hitOrGo(self, level, target.mobs(), target.room(), target.room() != here);
                           }
                        }
                     } else if (this.roomTicks >= 3) {
                        if (this.roomBook.noneLeftIn(level, here)) {
                           if (ClearMap.onServer()
                              && this.kingMidas.due(here)
                              && !ClearMap.ticked(here)
                              && !this.roomBook.givenUp.contains(name)
                              && this.kingMidas
                                    .tick(
                                       Minecraft.getInstance(),
                                       self,
                                       level,
                                       here,
                                       (yaw, pitch) -> this.travel.follow(self, yaw, pitch),
                                       !this.liveMobs(level, here).isEmpty()
                                    )
                                 == Status.WORKING) {
                              return;
                           }

                           if (!ClearMap.onServer()) {
                              this.roomBook.doneWith(here);
                           } else if (ClearMap.clearable(here)
                              && !this.roomBook.cleared.contains(name)
                              && !this.roomBook.givenUp.contains(name)
                              && !this.keptOut(here)
                              && this.route.has(here)
                              && this.roomBook.sweep(self, level, here)) {
                              return;
                           }
                        }

                        ArmorStand witherKey = this.doorsAndKeys.nearestKey(level, self, false, reach);
                        ArmorStand bloodKeyStand = this.doorsAndKeys.nearestKey(level, self, true, reach);

                        for (ArmorStand key : new ArmorStand[]{witherKey, bloodKeyStand}) {
                           if (key != null && here.cells().contains(ClearMap.cellOf(key.blockPosition()))) {
                              this.goKey(self, key, here);
                              return;
                           }
                        }

                        Map$Entry<Integer, BlockPos> lost = this.roomBook.nearestRemembered(level, self, here);
                        if (lost != null) {
                           Logger.info("auto clear goes to where a mob it lost sight of was, " + lost.getValue().toShortString() + ", tick " + self.tickCount);
                           this.walkGroup.clear();
                           this.walkGroup.add(lost.getKey());
                           this.walkFollows = 0;
                           this.followSeen.clear();
                           this.travel.travel(self, Goal.MOB, lost.getValue(), name, false);
                        } else if (!this.bloodOnTheWay(self, level, edges, here, reach)) {
                           if (!this.route.none()) {
                              Stop next = null;

                              for (Stop stop : this.route.stops()) {
                                 if (stop.isDoor() || !ClearMap.sameRoom(stop.room(), here)) {
                                    next = stop;
                                    break;
                                 }
                              }

                              ArmorStand forKey = next != null && !next.isDoor() && !this.routeTodo.contains(next.name())
                                 ? (ArmorStand)this.standIn.get(next.name())
                                 : null;
                              if (forKey != null) {
                                 this.goKey(self, forKey, here);
                              } else if (next != null && !next.isDoor()) {
                                 Room room = ClearMap.roomNamed(next.name());
                                 if (room == null) {
                                    room = next.room();
                                 }

                                 List<Entity> ahead = this.route.inScope(room) ? this.liveMobs(level, room) : List.of();
                                 if (!ahead.isEmpty()) {
                                    this.hitOrGo(self, level, ahead, room, true);
                                 } else {
                                    this.travel.travel(self, Goal.ROOM, ClearMap.entryOf(level, here, room), room.data().name(), true);
                                 }
                              } else if (next != null || witherDoors && !this.route.locked().isEmpty()) {
                                 if (next != null && this.witherKey()) {
                                    this.openDoor(self, next.door());
                                 } else if (witherKey != null) {
                                    this.goKey(self, witherKey, here);
                                 } else {
                                    if (!this.inFlight.isEmpty()
                                       || !this.engagement.presumed.isEmpty()
                                       || this.phaseTicks < 10
                                       || this.clicker.tick() - this.lastDeath < 10L) {
                                       return;
                                    }

                                    if (this.keyRetries < 1
                                       && (
                                          !this.roomBook.givenUp.isEmpty()
                                             || !this.skippedMobs.isEmpty() && this.anyAlive(level, this.skippedMobs)
                                             || !this.untickedDone().isEmpty()
                                       )) {
                                       this.keyRetries++;
                                       List<String> unticked = this.untickedDone();
                                       this.roomBook.givenUp.addAll(unticked);

                                       for (String unseen : unticked) {
                                          this.roomBook.cleared.remove(unseen);
                                       }

                                       Logger.warn(
                                          "auto clear goes back to "
                                             + this.roomBook.givenUp
                                             + " and "
                                             + this.skippedMobs.size()
                                             + " set-aside mob(s) before calling the key missing, tick "
                                             + self.tickCount
                                       );

                                       for (int id : this.skippedMobs) {
                                          Entity mob = level.getEntity(id);
                                          BlockPos at = MobTags.alive(mob) ? mob.blockPosition() : (BlockPos)this.roomBook.known.get(id);
                                          Room roomx = at == null ? null : ClearMap.roomOf(at);
                                          if (roomx != null) {
                                             this.roomBook.cleared.remove(roomx.data().name());
                                             this.roomBook.givenUp.add(roomx.data().name());
                                          }
                                       }

                                       this.skippedMobs.clear();

                                       for (String gaveUp : this.roomBook.givenUp) {
                                          this.roomBook.swept.remove(gaveUp);
                                          this.roomBook.provisional.remove(gaveUp);
                                       }

                                       this.roomBook.sweepWaitRoom = null;
                                       this.roomBook.givenUp.retainAll(this.roomBook.nothingShowed);
                                       this.roomFails.clear();
                                    } else {
                                       this.finish(
                                          "Auto Clear: cleared "
                                             + this.roomBook.cleared.size()
                                             + " rooms; the rest is behind a wither door "
                                             + (this.witherKey() ? "it couldn't get to." : "and there's no key."),
                                          true
                                       );
                                    }
                                 }
                              } else {
                                 if ((this.doors.is("Wither and Blood") || this.bloodRush()) && !this.bloodOpened) {
                                    Step bloodx = ClearPlan.bloodDoor(DungeonMap::roomAtCell, edges, here);
                                    if (bloodx != null && !this.failedDoors.contains(ClearPlan.doorKey(bloodx.doorCell(), bloodx.doorSide()))) {
                                       if (this.holdsBloodKey()) {
                                          this.openDoor(self, bloodx);
                                          return;
                                       }

                                       if (bloodKeyStand != null) {
                                          this.goKey(self, bloodKeyStand, here);
                                          return;
                                       }
                                    }
                                 }

                                 if (this.inFlight.isEmpty() && this.engagement.presumed.isEmpty()) {
                                    List<String> left = new ArrayList(this.roomBook.givenUp);
                                    List<String> standing = new ArrayList();

                                    for (int idx : StarredTracker.starred().keySet()) {
                                       Entity mob = level.getEntity(idx);
                                       if (MobTags.alive(mob) && standing.size() < 10) {
                                          Room roomx = ClearMap.roomOf(mob.blockPosition());
                                          standing.add(
                                             mob.blockPosition().toShortString()
                                                + " in "
                                                + (roomx == null ? "no room" : roomx.data().name())
                                                + (this.skippedMobs.contains(idx) ? " (set aside)" : "")
                                          );
                                       }
                                    }

                                    if (!this.skippedMobs.isEmpty() && this.skipRetries < 2 && this.anyAlive(level, this.skippedMobs)) {
                                       this.skipRetries++;
                                       Logger.warn("auto clear retrying " + this.skippedMobs.size() + " set-aside mobs");

                                       for (int idxx : this.skippedMobs) {
                                          Entity mob = level.getEntity(idxx);
                                          BlockPos at = MobTags.alive(mob) ? mob.blockPosition() : (BlockPos)this.roomBook.known.get(idxx);
                                          Room roomx = at == null ? null : ClearMap.roomOf(at);
                                          if (roomx != null) {
                                             this.roomBook.cleared.remove(roomx.data().name());
                                             this.roomBook.givenUp.remove(roomx.data().name());
                                          }
                                       }

                                       this.skippedMobs.clear();
                                    } else {
                                       if (this.strayRetries < 2) {
                                          boolean any = false;
                                          boolean graced = false;

                                          for (int idxxx : StarredTracker.starred().keySet()) {
                                             Entity mob = level.getEntity(idxxx);
                                             Room roomx = !this.skippedMobs.contains(idxxx) && MobTags.alive(mob) && !this.roomBook.offFloor(idxxx, mob.getY())
                                                ? ClearMap.roomOf(mob.blockPosition())
                                                : null;
                                             if (roomx != null
                                                && ClearMap.clearable(roomx)
                                                && !this.keptOut(roomx)
                                                && !this.roomBook.givenUp.contains(roomx.data().name())) {
                                                if (this.roomBook.doneOnTheMap(idxxx, roomx)) {
                                                   graced = true;
                                                } else {
                                                   boolean reopened = this.roomBook.cleared.remove(roomx.data().name());
                                                   if (this.roomBook.strayForced.add(idxxx) || reopened) {
                                                      this.roomBook.provisional.remove(roomx.data().name());
                                                      any = true;
                                                   }
                                                }
                                             }
                                          }

                                          if (any) {
                                             this.strayRetries++;
                                             Logger.warn("auto clear goes back for starred mobs still up, " + standing);
                                             return;
                                          }

                                          if (graced) {
                                             return;
                                          }
                                       }

                                       for (String waiting : this.roomBook.provisional.keySet()) {
                                          if (this.roomBook.waitingOnTheMap(waiting)
                                             && !this.roomBook.givenUp.contains(waiting)
                                             && !this.roomBook.ownMobUp(level, waiting)) {
                                             return;
                                          }
                                       }

                                       if (!this.failedDoors.isEmpty() && this.doorRetries < 2) {
                                          this.doorRetries++;
                                          this.doorFails.clear();
                                          Logger.warn(
                                             "auto clear retrying " + this.failedDoors.size() + " failed doors, " + standing.size() + "+ mobs still standing"
                                          );
                                          this.failedDoors.clear();
                                       } else {
                                          List<String> upIn = this.givenUpUnfinished(level);
                                          if (!upIn.isEmpty() && this.endRetries < 1) {
                                             this.endRetries++;
                                             Logger.warn(
                                                "auto clear goes back to " + upIn + ", given up with mobs still up or the map unticked, tick " + self.tickCount
                                             );

                                             for (String gaveUp : upIn) {
                                                this.roomBook.givenUp.remove(gaveUp);
                                                this.roomFails.remove(gaveUp);
                                                this.roomBook.swept.remove(gaveUp);
                                                this.roomBook.provisional.remove(gaveUp);
                                             }

                                             this.roomBook.sweepWaitRoom = null;
                                          } else {
                                             if (!standing.isEmpty()) {
                                                Logger.warn("auto clear done with starred mobs still tracked, " + standing);
                                             }

                                             this.finish(
                                                "Auto Clear: done, cleared "
                                                   + this.roomBook.cleared.size()
                                                   + " rooms."
                                                   + (left.isEmpty() ? "" : " Couldn't finish: " + String.join(", ", left) + "."),
                                                false
                                             );
                                          }
                                       }
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   void hitOrGo(LocalPlayer self, ClientLevel level, List<Entity> mobs, Room target, boolean otherRoom) {
      String room = target.data().name();
      if (this.engagement.focusAlive(level)) {
         List<Entity> clump = new ArrayList();

         for (Entity mob : mobs) {
            if (this.focus.contains(mob.getId())) {
               clump.add(mob);
            }
         }

         if (clump.isEmpty()) {
            this.focus.clear();
         } else {
            mobs = clump;
         }
      }

      if (this.style.walks() && this.focus.isEmpty()) {
         List<Entity> near = new ArrayList();

         for (Entity mobx : mobs) {
            if (mobx.distanceTo(self) <= 15.0) {
               near.add(mobx);
            }
         }

         if (!near.isEmpty()) {
            List<Entity> alongside = new ArrayList();

            for (Entity mobxx : mobs) {
               if (!near.contains(mobxx) && near.stream().anyMatch(other -> other.distanceTo(mob) <= this.radius())) {
                  alongside.add(mobxx);
               }
            }

            near.addAll(alongside);
            mobs = near;
         }
      }

      if (!ClearMap.sameRoom(this.strikeRoom, target)) {
         this.roomStale = 0;
      }

      this.strikeRoom = target;
      if (this.arms == AutoClearModule.Weapon.TERMINATOR) {
         Vec3 launch = ArrowAim.launchPoint(self);
         if (ShotMath.anyArrowShot(
            level, launch, this.engagement.focusAlive(level) ? mobs : MobTags.openable(launch, mobs), this.terminator.notToShoot(level, self)
         )) {
            this.beginStrike();
            return;
         }
      }

      if (this.arms == AutoClearModule.Weapon.HYPERION && !this.hyperionWalk) {
         this.impactGroup.clear();

         for (Entity mobxxx : mobs) {
            this.impactGroup.add(mobxxx.getId());
         }

         this.impactHead = ClearGround.nearest(self, mobs);
         if (this.hyperion.bestImpact(level, self, this.hyperion.impactTargets(level, self)) != null || this.hyperion.approachImpact(level, self, mobs) != null
            )
          {
            this.beginStrike();
            return;
         }
      }

      Spot best = this.arms == AutoClearModule.Weapon.TERMINATOR ? this.terminator.arrowSpot(level, self, mobs) : this.bestSpot(level, self, mobs);
      List<Entity> inReach = this.arms == AutoClearModule.Weapon.TERMINATOR ? List.of() : this.inRange(self.position(), mobs);
      int now = inReach.size();
      if (now > 0 && (best == null || now >= best.hits() || !best.caught().containsAll(inReach))) {
         this.beginStrike();
      } else if (best == null) {
         for (Entity mobxxx : mobs) {
            this.skippedMobs.add(mobxxx.getId());
         }

         Logger.warn("auto clear found nowhere to stand near mobs, room=" + room + " count=" + mobs.size());
         this.enter(AutoClearModule.Phase.PICK);
      } else {
         if (best.feet().equals(this.lastSpot)) {
            if (++this.spotTries >= 2) {
               if (now > 0) {
                  this.beginStrike();
                  return;
               }

               this.unreachable.add(best.feet());
               Logger.warn("auto clear dropped a spot it could not use, spot=" + best.feet().toShortString() + " room=" + room);
               this.lastSpot = null;
               this.spotTries = 0;
               this.enter(AutoClearModule.Phase.PICK);
               return;
            }
         } else {
            this.lastSpot = best.feet();
            this.spotTries = 0;
         }

         this.plannedHits = best.hits();
         this.plannedAim = best.aim();
         this.walkGroup.clear();

         for (Entity mobxxx : best.caught()) {
            this.walkGroup.add(mobxxx.getId());
         }

         this.walkFollows = 0;
         this.followSeen.clear();
         this.travel.travel(self, Goal.MOB, best.feet(), room, otherRoom);
      }
   }

   Spot bestSpot(ClientLevel level, LocalPlayer self, List<Entity> mobs) {
      return this.bestSpot(level, self, mobs, self.position());
   }

   Spot bestSpot(ClientLevel level, LocalPlayer self, List<Entity> mobs, Vec3 near) {
      Set<Long> seen = new HashSet();
      Spot best = null;
      double bestDistance = Double.MAX_VALUE;
      double bestSpread = Double.MAX_VALUE;
      Entity head = ClearGround.nearest(self, mobs);
      boolean bestHead = false;

      for (Entity mob : mobs) {
         BlockPos at = mob.blockPosition();

         for (int dy = -2; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
               for (int dz = -2; dz <= 2; dz++) {
                  BlockPos feet = at.offset(dx, dy, dz);
                  if (seen.add(feet.asLong()) && ClearGround.standsOn(level, feet) && !ClearGround.inAMob(feet, mobs) && !this.unreachable.contains(feet)) {
                     Vec3 middle = Vec3.atBottomCenterOf(feet);
                     List<Entity> caught = this.inRange(middle, mobs);
                     double spread = 0.0;

                     for (Entity other : caught) {
                        spread = Math.max(spread, other.position().distanceTo(middle));
                     }

                     double distance = near.distanceToSqr(middle);
                     boolean hasHead = caught.contains(head);
                     boolean better = best == null
                        || hasHead && !bestHead
                        || hasHead == bestHead
                           && (
                              caught.size() > best.hits()
                                 || caught.size() == best.hits() && (spread < bestSpread - 0.5 || spread < bestSpread + 0.5 && distance < bestDistance)
                           );
                     if (better) {
                        best = new Spot(feet, caught, null);
                        bestDistance = distance;
                        bestSpread = spread;
                        bestHead = hasHead;
                     }
                  }
               }
            }
         }
      }

      return best;
   }

   List<BlockPos> standableNear(ClientLevel level, BlockPos at, List<Entity> mobs, Vec3 from) {
      List<BlockPos> spots = new ArrayList();

      for (int dy = -3; dy <= 2; dy++) {
         for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
               BlockPos feet = at.offset(dx, dy, dz);
               if (ClearGround.standsOn(level, feet) && !ClearGround.inAMob(feet, mobs) && !this.unreachable.contains(feet)) {
                  spots.add(feet);
               }
            }
         }
      }

      spots.sort(Comparator.comparingDouble(feetx -> from.distanceToSqr(Vec3.atBottomCenterOf(feetx))));
      return spots;
   }

   List<Entity> inRange(Vec3 from, List<Entity> mobs) {
      List<Entity> out = new ArrayList();
      double radius = this.radius();

      for (Entity mob : mobs) {
         if (mob.position().distanceTo(from) <= radius) {
            out.add(mob);
         }
      }

      return out;
   }

   boolean walkAgain(LocalPlayer self) {
      if (ClearGround.still(self) && this.reachWalks < 2 && this.goalPos != null) {
         this.reachWalks++;
         this.travel.travel(self, this.goal, this.goalPos, this.goalRoom, this.crossRoom);
         return true;
      } else {
         return false;
      }
   }

   private boolean bloodOnTheWay(LocalPlayer self, ClientLevel level, Doors edges, Room here, Map<Room, Reach> reach) {
      if (this.doors.is("Wither and Blood") && !this.bloodOpened) {
         Step blood = ClearPlan.bloodDoor(DungeonMap::roomAtCell, edges, here);
         if (blood != null && !this.failedDoors.contains(ClearPlan.doorKey(blood.doorCell(), blood.doorSide()))) {
            Vec3 face = Vec3.atCenterOf(RoomConnections.face(blood.doorCell(), blood.doorSide()));
            if (self.position().distanceTo(face) > 32.0) {
               return false;
            } else if (this.holdsBloodKey()) {
               Logger.info("auto clear opens the blood door on the way, tick " + self.tickCount);
               this.openDoor(self, blood);
               return true;
            } else {
               ArmorStand key = this.doorsAndKeys.nearestKey(level, self, true, reach);
               if (key != null && key.position().distanceTo(face) <= 32.0) {
                  Logger.info("auto clear takes the blood key by the door on the way, tick " + self.tickCount);
                  this.goKey(self, key, here);
                  return true;
               } else {
                  return false;
               }
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void goKey(LocalPlayer self, ArmorStand key, Room here) {
      this.reachWalks = 0;
      this.keyId = key.getId();
      this.bloodKey = "Blood Key".equals(StarredTracker.plain(key.getName()));
      this.tries = 0;
      DoorsAndKeys.logKey("goes for", self, key);
      Room keyRoom = ClearMap.roomOf(key.blockPosition());
      String name = here.data().name();
      this.travel
         .travel(self, Goal.KEY, key.blockPosition(), keyRoom == null ? name : keyRoom.data().name(), keyRoom != null && !keyRoom.data().name().equals(name));
   }

   void openDoor(LocalPlayer self, Step step) {
      this.reachWalks = 0;
      this.door = step;
      this.tries = 0;
      BlockPos face = RoomConnections.face(step.doorCell(), step.doorSide()).above();
      Room doorRoom = DungeonMap.roomAtCell(step.doorCell());
      Room here = DungeonScanner.current();
      this.travel
         .travel(
            self,
            Goal.DOOR,
            face,
            doorRoom == null ? null : doorRoom.data().name(),
            doorRoom != null && here != null && !doorRoom.data().name().equals(here.data().name())
         );
   }

   private boolean bloodRush() {
      return this.doors.is("Blood Rush");
   }

   boolean onTheRush(ClientLevel level, Room room) {
      if (!this.bloodRush()) {
         return true;
      } else {
         Set<String> onTheWay = this.keyRooms(level);
         return onTheWay == null || onTheWay.contains(room.data().name());
      }
   }

   private Set<String> keyRooms(ClientLevel level) {
      if (this.keyRooms != null) {
         return this.keyRooms;
      } else {
         Room entrance = null;
         Room blood = null;

         for (Room room : DungeonMap.rooms()) {
            if (room.data().type() == RoomType.ENTRANCE) {
               entrance = room;
            } else if (room.data().type() == RoomType.BLOOD) {
               blood = room;
            }
         }

         if (entrance != null && blood != null) {
            List<Crossing> way = RoomRoute.to(DungeonMap::roomAtCell, (cell, side) -> {
               Link link = RoomConnections.link(cell, side);
               return link == Link.DOOR || link == Link.CONNECTED;
            }, entrance, blood.data().name());
            if (way.isEmpty()) {
               return null;
            } else {
               Set<String> rooms = new LinkedHashSet();

               for (Crossing crossing : way) {
                  RoomType type = crossing.next().data().type();
                  if (type != RoomType.FAIRY && type != RoomType.BLOOD && type != RoomType.ENTRANCE) {
                     rooms.add(crossing.next().data().name());
                  }
               }

               this.keyRooms = rooms;
               Logger.info("auto clear blood rush, the rooms on the way to Blood: " + String.join(", ", rooms));
               return this.keyRooms;
            }
         } else {
            return null;
         }
      }
   }

   boolean keptOut(Room room) {
      return room != null && !this.enterTraps.getValue() && room.data().type() == RoomType.TRAP;
   }

   private void keepOutOfTraps(LocalPlayer self) {
      Room here = ClearMap.roomOf(self.blockPosition());
      List<int[]> columns = new ArrayList();
      if (!this.enterTraps.getValue()) {
         for (Room room : DungeonMap.rooms()) {
            if (this.keptOut(room) && room != here) {
               for (BlockPos cell : room.cells()) {
                  columns.add(new int[]{cell.getX() - 16, cell.getZ() - 16, cell.getX() + 15, cell.getZ() + 15});
               }
            }
         }
      }

      Avoid.keepOut((int[][])columns.toArray(new int[0][]));
   }

   boolean wanted(ClientLevel level, Room room) {
      String name = room.data().name();
      if (!this.roomBook.givenUp.contains(name)
         && (!this.roomBook.cleared.contains(name) || this.roomBook.strayIn(level, room))
         && !this.keptOut(room)
         && (!this.roomBook.waitingOnTheMap(name) || !this.liveMobs(level, room).isEmpty())) {
         if (ClearMap.clearable(room) && ClearMap.ticked(room) && !this.roomBook.strayIn(level, room)) {
            return false;
         } else {
            if (this.bloodRush()) {
               Set<String> onTheWay = this.keyRooms(level);
               if (onTheWay != null && !onTheWay.contains(name)) {
                  return false;
               }
            }

            if (ClearMap.clearable(room)) {
               return true;
            } else {
               return this.puzzles.puzzleToDo(room) ? true : !this.liveMobs(level, room).isEmpty() || this.roomBook.rememberedIn(level, room);
            }
         }
      } else {
         return false;
      }
   }

   boolean nearerOnTheWay(ClientLevel level, LocalPlayer self) {
      Room here = DungeonScanner.current();
      double toGoal = ClearGround.distanceTo(self, this.goalPos);
      if (here != null && !(toGoal < 12.0)) {
         Doors edges = (cell, side) -> this.edge(level, cell, side);
         Clump clump = this.nearestClump(level, self, ClearPlan.reach(DungeonMap::roomAtCell, edges, here, self.getX(), self.getZ()));
         if (clump == null) {
            return false;
         } else {
            Entity first = (Entity)clump.mobs().get(0);
            double near = first.distanceTo(self);
            return near < 12.0 && near < toGoal - 6.0 && first.position().distanceTo(Vec3.atBottomCenterOf(this.goalPos)) > this.radius() * 2.0;
         }
      } else {
         return false;
      }
   }

   boolean metOnTheWay(ClientLevel level, LocalPlayer self) {
      double radius = this.radius();
      if (ClearGround.distanceTo(self, this.goalPos) <= radius + 3.0) {
         return false;
      } else {
         Room here = ClearMap.roomOf(self.blockPosition());
         if (here == null) {
            return false;
         } else {
            boolean met = false;
            List<Entity> wanted = new ArrayList();

            for (Entity mob : this.targetable(level, self)) {
               if (here.equals(ClearMap.roomOf(mob.blockPosition()))) {
                  wanted.add(mob);
               }
            }

            for (Entity mobx : this.inRange(self.position(), wanted)) {
               if (!this.walkGroup.contains(mobx.getId()) && this.metStopped.add(mobx.getId())) {
                  met = true;
               }
            }

            return met;
         }
      }
   }

   boolean anyAlive(ClientLevel level, Set<Integer> ids) {
      for (int id : ids) {
         Entity mob = level.getEntity(id);
         if (MobTags.alive(mob) || mob == null && this.roomBook.known.containsKey(id)) {
            return true;
         }
      }

      return false;
   }

   Clump nearestClump(ClientLevel level, LocalPlayer self, Map<Room, Reach> reach) {
      List<Entity> all = this.targetable(level, self);
      Room underfoot = ClearMap.roomOf(self.blockPosition());
      boolean leftBehind = false;

      for (Entity mob : all) {
         if (underfoot != null && underfoot.equals(ClearMap.roomOf(mob.blockPosition()))) {
            leftBehind = true;
            break;
         }
      }

      Entity best = null;
      Room bestRoom = null;
      double bestCost = Double.MAX_VALUE;

      for (Entity mobx : all) {
         Room room = ClearMap.roomOf(mobx.blockPosition());
         Reach way = room == null ? null : (Reach)reach.get(room);
         if (way != null
            && (!this.keptOut(room) || room.equals(underfoot))
            && this.onTheRush(level, room)
            && (this.route.inScope(room) || this.engaged.containsKey(mobx.getId()) || room.equals(underfoot))) {
            double cost = way.distance()
               + Math.hypot(mobx.getX() - way.x(), mobx.getZ() - way.z())
               + Math.abs(mobx.getY() - self.getY())
               + 4.0 * way.doorways()
               + (leftBehind && way.doorways() > 0 ? 12.0 : 0.0)
               - (this.focus.contains(mobx.getId()) ? 6.0 : 0.0)
               - (this.engaged.containsKey(mobx.getId()) ? 40.0 : 0.0);
            if (cost < bestCost) {
               best = mobx;
               bestRoom = room;
               bestCost = cost;
            }
         }
      }

      if (best == null) {
         return null;
      } else {
         if (this.arms != AutoClearModule.Weapon.TERMINATOR
            && bestRoom.equals(underfoot)
            && !this.focus.contains(best.getId())
            && !this.engaged.containsKey(best.getId())) {
            Clump stop = this.tours.tourStop(self, underfoot, all);
            if (stop != null) {
               return stop;
            }
         }

         List<Entity> clump = new ArrayList();
         clump.add(best);
         if (this.arms == AutoClearModule.Weapon.TERMINATOR) {
            for (int i = 0; i < clump.size(); i++) {
               Entity at = (Entity)clump.get(i);

               for (Entity mobxx : all) {
                  if (!clump.contains(mobxx) && mobxx.distanceToSqr(at) <= 16.0) {
                     clump.add(mobxx);
                  }
               }
            }
         } else {
            double group = 2.0 * this.radius();

            for (Entity mobxxx : all) {
               if (mobxxx != best && mobxxx.distanceToSqr(best) <= group * group) {
                  clump.add(mobxxx);
               }
            }
         }

         return new Clump(bestRoom, clump);
      }
   }

   List<Entity> targetable(ClientLevel level, LocalPlayer self) {
      List<Entity> out = new ArrayList();

      for (int id : StarredTracker.starred().keySet()) {
         if (!this.skippedMobs.contains(id) && !this.inFlight.containsKey(id) && !this.engagement.presumed.containsKey(id)) {
            Entity mob = level.getEntity(id);
            Room room = MobTags.alive(mob) ? ClearMap.roomOf(mob.blockPosition()) : null;
            if (room != null
               && !this.roomBook.givenUp.contains(room.data().name())
               && !this.keptOut(room)
               && !this.roomBook.offFloor(id, mob.getY())
               && !this.roomBook.doneOnTheMap(id, room)
               && (!this.roomBook.cleared.contains(room.data().name()) || !(mob.distanceTo(self) > 12.0) || ClearMap.ticked(room))) {
               out.add(mob);
            }
         }
      }

      return out;
   }

   @EventHandler
   private void onReceived(PacketReceivedEvent event) {
      if (this.puzzles.bowShotPending) {
         if (event.getPacket() instanceof ClientboundBundlePacket bundle) {
            for (Packet<? super ClientGamePacketListener> packet : bundle.subPackets()) {
               this.puzzles.arrowSpawned(packet);
            }
         } else {
            this.puzzles.arrowSpawned(event.getPacket());
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private Edge edge(ClientLevel level, BlockPos cell, int side) {
      Link link = RoomConnections.link(cell, side);
      if (link == Link.CONNECTED) {
         return Edge.OPEN;
      } else if (link != Link.DOOR) {
         return Edge.NONE;
      } else {
         BlockPos doorway = RoomConnections.doorwayOf(cell, side);

         Edge read = switch (1.$SwitchMap$com$notmeower$client$etherpath$dungeon$RoomConnections$DoorType[RoomConnections.typeOf(level, doorway).ordinal()]) {
            case 1 -> Edge.WITHER;
            case 2 -> Edge.BLOOD;
            default -> Edge.OPEN;
         };
         long key = ClearPlan.doorKey(cell, side);
         if (read != Edge.OPEN) {
            this.doorSeen.put(key, read);
            this.doorFirstSeen.putIfAbsent(key, read);
            return read;
         } else if (level != null && WorldSlab.chunkLoaded(level, doorway.getX(), doorway.getZ())) {
            this.doorSeen.remove(key);
            return Edge.OPEN;
         } else {
            return (Edge)this.doorSeen.getOrDefault(key, Edge.OPEN);
         }
      }
   }

   private void planRoute(LocalPlayer self, ClientLevel level, Doors edges, Room here, Map<Room, Reach> reach) {
      List<Room> rooms = DungeonMap.rooms();
      Set<String> todo = new HashSet();
      Set<String> kept = new HashSet();

      for (Room room : rooms) {
         if (this.keptOut(room)) {
            kept.add(room.data().name());
         } else if (this.wanted(level, room)) {
            todo.add(room.data().name());
         }
      }

      this.standIn.clear();
      if (!this.witherKey()) {
         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof ArmorStand stand
               && stand.isAlive()
               && !this.failedKeys.contains(stand.getId())
               && "Wither Key".equals(StarredTracker.plain(stand.getName()))) {
               Room standing = ClearMap.roomOf(stand.blockPosition());
               if (standing != null && ClearMap.reached(reach, standing)) {
                  this.standIn.putIfAbsent(standing.data().name(), stand);
               }
            }
         }
      }

      Set<String> stands = this.standIn.keySet();
      this.routeTodo = todo;
      this.route = ClearRoute.plan(
         new Floor(
            DungeonMap::roomAtCell,
            edges,
            rooms,
            here,
            self.getX(),
            self.getZ(),
            todo,
            kept,
            stands,
            this.witherKey() ? 1 : 0,
            !this.doors.is("Off"),
            this.bloodOpened,
            this.failedDoors,
            this.routePrefer
         )
      );

      for (Stop stop : this.route.stops()) {
         if (!stop.isDoor() && !ClearMap.sameRoom(stop.room(), here)) {
            this.routePrefer = stop.name();
            break;
         }
      }

      String order = this.route.order();
      if (!order.equals(this.routeLine)) {
         this.routeLine = order;
         Logger.info("auto clear route: " + this.route.line() + ", tick " + self.tickCount);
      }
   }

   private void guardTrip(LocalPlayer self, ClientLevel level) {
      boolean planning = this.phase == AutoClearModule.Phase.WARP && CrossRoomRun.running() && !PathfinderWarps.busy();
      boolean travelling = !planning
         && (
            this.phase == AutoClearModule.Phase.WALK
               || this.phase == AutoClearModule.Phase.SETTLE
               || this.phase == AutoClearModule.Phase.WARP
               || this.phase == AutoClearModule.Phase.STEP
               || this.phase == AutoClearModule.Phase.TRANSMIT
         );
      boolean paused = !travelling && !planning && this.phase != AutoClearModule.Phase.PICK
         || this.goal == null
         || this.goalPos == null
         || this.foreignTrip()
         || this.clicker.tick() - this.startedAt < 60L;
      String key = this.goal == null
         ? null
         : (
            this.goal != Goal.ROOM && this.goal != Goal.MOB && this.goal != Goal.SWEEP
               ? this.goal + " " + this.goalPos.toShortString()
               : this.goal + " " + this.goalRoom
         );
      if (paused) {
         this.tripLeft = Double.NaN;
      } else if (Double.isNaN(this.tripLeft) || !key.equals(this.tripLeftFor) || this.clicker.tick() % 5L == 0L) {
         this.tripLeft = this.tripLeft(self, level);
         this.tripLeftFor = key;
      }

      long done = this.stats.strikes + this.stats.kills + this.stats.keysTaken + this.stats.doorClicks + this.roomBook.cleared.size();
      if (this.tripGuard.stalled(this.clicker.tick(), key, done, this.tripLeft, travelling, paused)) {
         Logger.warn(
            String.format(
               Locale.ROOT,
               "auto clear gets no nearer to %s %s in %d ticks (%.0f left by the rooms), at %s; giving the trip up",
               this.goal,
               this.goalRoom,
               160,
               this.tripLeft,
               self.blockPosition().toShortString()
            )
         );
         this.stats.stalls++;
         Autopilot.stop();
         if (CrossRoomRun.running()) {
            CrossRoomRun.cancel();
         }

         if (this.goal == Goal.ROOM && this.goalRoom != null) {
            Room standing = ClearMap.roomOf(self.blockPosition());
            if (this.guardFiredFor.add(this.goalRoom) && standing != null) {
               ((Set)this.travel.partialNowhere.computeIfAbsent(this.goalRoom, k -> new HashSet())).add(standing.data().name());
            } else {
               this.roomBook.givenUp.add(this.goalRoom);
               this.roomBook.givenUp.addAll(this.route.behind(this.goalRoom));
            }
         }

         if (this.goal == Goal.MOB) {
            this.skippedMobs.addAll(this.walkGroup);
         }

         this.travel.tripFailed("no nearer in 8 s");
      }
   }

   private double tripLeft(LocalPlayer self, ClientLevel level) {
      double straight = Math.sqrt(self.distanceToSqr(Vec3.atCenterOf(this.goalPos)));
      Room goalIn = this.goalRoom == null ? ClearMap.roomOf(this.goalPos) : ClearMap.roomNamed(this.goalRoom);
      Room under = ClearMap.roomOf(self.blockPosition());
      if (goalIn != null && under != null && !ClearMap.sameRoom(goalIn, under)) {
         Doors edges = (cell, side) -> this.edge(level, cell, side);

         for (Map$Entry<Room, Reach> entry : ClearPlan.reach(DungeonMap::roomAtCell, edges, under, self.getX(), self.getZ()).entrySet()) {
            if (ClearMap.sameRoom(entry.getKey(), goalIn)) {
               Reach way = entry.getValue();
               return way.distance()
                  + Math.hypot(this.goalPos.getX() + 0.5 - way.x(), this.goalPos.getZ() + 0.5 - way.z())
                  + Math.abs(this.goalPos.getY() - self.getY());
            }
         }

         return straight;
      } else {
         return straight;
      }
   }

   private String mapLine() {
      ClientLevel level = Minecraft.getInstance().level;
      StringBuilder out = new StringBuilder();
      List<Room> rooms = DungeonMap.rooms();

      for (Room room : rooms) {
         out.append(room.data().name()).append('/').append(room.data().type());

         for (BlockPos cell : room.cells()) {
            out.append('/').append((cell.getX() + 185) / 32).append(',').append((cell.getZ() + 185) / 32);
         }

         out.append("; ");
      }

      out.append("doors");

      for (Room room : rooms) {
         for (BlockPos cell : room.cells()) {
            for (int side : new int[]{0, 2}) {
               Room other = DungeonMap.roomAtCell(ClearPlan.neighbour(cell, side));
               if (other != null && !ClearMap.sameRoom(other, room)) {
                  Edge kind = (Edge)this.doorFirstSeen.getOrDefault(ClearPlan.doorKey(cell, side), this.edge(level, cell, side));
                  if (kind != Edge.NONE) {
                     out.append(' ')
                        .append((cell.getX() + 185) / 32)
                        .append(',')
                        .append((cell.getZ() + 185) / 32)
                        .append((char)(side == 0 ? 'E' : 'S'))
                        .append('=')
                        .append(kind);
                  }
               }
            }
         }
      }

      return out.toString();
   }

   private List<String> untickedDone() {
      List<String> out = new ArrayList();
      if (!ClearMap.mapLive()) {
         return out;
      } else {
         for (Room room : DungeonMap.rooms()) {
            String name = room.data().name();
            if (ClearMap.clearable(room)
               && (this.roomBook.cleared.contains(name) || this.roomBook.provisional.containsKey(name))
               && !ClearMap.ticked(room)
               && !this.keptOut(room)) {
               out.add(name);
            }
         }

         return out;
      }
   }

   private List<String> givenUpUnfinished(ClientLevel level) {
      List<String> out = new ArrayList();
      if (ClearMap.mapLive()) {
         for (String name : this.roomBook.givenUp) {
            Room room = ClearMap.roomNamed(name);
            DungeonLayout$State state = room == null ? null : ClearMap.mapState(room);
            if (state != null
               && state != DungeonLayout$State.FAILED
               && !this.roomBook.nothingShowed.contains(name)
               && state.ordinal() < DungeonLayout$State.CLEARED.ordinal()) {
               out.add(name);
            }
         }
      }

      for (Map$Entry<Integer, BlockPos> mob : this.roomBook.known.entrySet()) {
         Entity entity = level.getEntity(mob.getKey());
         BlockPos at = MobTags.alive(entity) ? entity.blockPosition() : (entity == null ? mob.getValue() : null);
         Room room = at != null && !this.skippedMobs.contains(mob.getKey()) && !this.roomBook.offFloor(mob.getKey(), at.getY()) ? ClearMap.roomOf(at) : null;
         if (room != null && this.roomBook.givenUp.contains(room.data().name()) && !out.contains(room.data().name())) {
            out.add(room.data().name());
         }
      }

      return out;
   }

   boolean warpToDoorOf(LocalPlayer self, BlockPos pos) {
      Room here = DungeonScanner.current();
      Room target = ClearMap.roomOf(pos);
      ClientLevel level = Minecraft.getInstance().level;
      if (this.strideTo == null
         && level != null
         && here != null
         && target != null
         && !here.equals(target)
         && EtherwarpHandler.wandSlot(self) != null
         && !WarpRoute.noWarp(here)
         && WarpRoute.noWarp(target)) {
         List<Crossing> route = RoomRoute.to(level, here, target.data().name());
         if (route.isEmpty()) {
            return false;
         } else {
            BlockPos door = ((Crossing)route.getLast()).exit();
            Room before = ClearMap.roomOf(door);
            if (before == null || WarpRoute.noWarp(before) || ClearGround.distanceTo(self, door) <= 12.0 || this.doorsWarpedTo.contains(door)) {
               return false;
            } else if (this.style.walks()) {
               com.notmeower.client.etherpath.PathfinderWarps.Hop hop = ClearGround.distanceTo(self, door) > 15.0
                  ? this.travel.straightHop(self, door.above())
                  : null;
               if (hop == null) {
                  return false;
               } else {
                  this.doorsWarpedTo.add(door);
                  this.travel.beginStraight(hop, "to the doorway of " + target.data().name() + ", a room no warp is used in");
                  return true;
               }
            } else {
               this.doorsWarpedTo.add(door);
               List<Hop> hops = CrossRoomRun.preview(before.data().name(), door);
               if (hops != null && !hops.isEmpty()) {
                  this.strideTo = door;
                  this.strideRoom = before.data().name();
                  this.travel
                     .beginWarp(String.format(Locale.ROOT, "to the doorway of %s, a room no warp is used in, %d warp(s)", target.data().name(), hops.size()));
                  return true;
               } else {
                  return false;
               }
            }
         }
      } else {
         return false;
      }
   }

   boolean leaveNoWarpRoom(LocalPlayer self, BlockPos pos) {
      Room here = DungeonScanner.current();
      Room target = ClearMap.roomOf(pos);
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null
         && here != null
         && target != null
         && !ClearMap.sameRoom(here, target)
         && WarpRoute.noWarp(here)
         && (EtherwarpHandler.wandSlot(self) != null || OnTheRun.transmitSlot(self) != null)) {
         if (this.walkOutFailedAt != null && self.blockPosition().closerThan(this.walkOutFailedAt, 3.0)) {
            return false;
         } else {
            List<Crossing> route = RoomRoute.to(level, here, target.data().name());
            if (!route.isEmpty() && ((Crossing)route.getFirst()).next() != null) {
               BlockPos out = ((Crossing)route.getFirst()).entry().above();
               if (!pos.equals(out) && !(ClearGround.distanceTo(self, out) < 2.0)) {
                  Logger.info(
                     "auto clear walks out of "
                        + here.data().name()
                        + ", a room no warp is used in, toward "
                        + target.data().name()
                        + ", tick "
                        + self.tickCount
                  );
                  this.travel.travel(self, Goal.ROOM, out, null, false);
                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   void beginStrike() {
      if (this.phase == AutoClearModule.Phase.WALK) {
         this.arrivedAt = this.clicker.tick();
      }

      this.enter(AutoClearModule.Phase.STRIKE);
   }

   private void strike(LocalPlayer self, ClientLevel level) {
      if (this.arms != AutoClearModule.Weapon.TERMINATOR) {
         if (this.arms == AutoClearModule.Weapon.HYPERION) {
            this.hyperion.hyperionStrike(self, level);
         } else {
            Room here = this.strikeRoom;
            List<Entity> mobs = here == null ? List.of() : this.liveMobs(level, here);
            List<Entity> targets = this.inRange(self.position(), mobs);
            if (targets.isEmpty()) {
               this.enter(AutoClearModule.Phase.PICK);
            } else {
               this.onTheRun.drift(self, level, targets, false);
               Integer slot = Hotbar.slotOfId(self, this.weaponId());
               if (slot == null) {
                  this.stop("the " + this.weaponName() + " isn't on your hotbar any more");
               } else {
                  boolean swapping = self.getInventory().getSelectedSlot() != slot;
                  if (swapping) {
                     self.getInventory().setSelectedSlot(slot);
                     this.swapTick = this.clicker.tick();
                  }

                  this.engagement.lookAtClump(self, targets);
                  boolean aimed = this.engagement.groundAim(self);
                  if (aimed && !swapping && this.clicker.tick() > this.swapTick) {
                     if (this.clicker.click("the sceptre")) {
                        HitResult under = Minecraft.getInstance().hitResult;
                        Logger.info(
                           "auto clear strike, tick "
                              + self.tickCount
                              + ", weapon="
                              + this.weaponName()
                              + " at="
                              + self.blockPosition().toShortString()
                              + " targets="
                              + targets.size()
                              + " crosshair="
                              + (under == null ? "none" : under.getType())
                              + " room="
                              + here.data().name()
                        );
                        this.pressed(level, self, targets);
                     }
                  } else {
                     if (!this.clicker.holding()) {
                        this.clicker.click("the sceptre");
                     }
                  }
               }
            }
         }
      } else {
         Entity tank = this.onTheRun.tankTarget(level, self);
         if (tank != null) {
            if (!this.onTheRun.tankStrafe) {
               this.onTheRun.tankFrom = this.clicker.tick();
               Logger.info(
                  "auto clear strafes round a tough one, tick "
                     + self.tickCount
                     + ", at "
                     + tank.blockPosition().toShortString()
                     + (MobTags.miniboss(level, tank) ? " (miniboss)" : "")
               );
            }

            this.onTheRun.tankStrafe = true;
            long sinceShot = this.clicker.tick() - Math.max(this.onTheRun.lastLoose, this.onTheRun.tankFrom);
            if (sinceShot <= 12L) {
               this.onTheRun.drift(self, level, List.of(tank), true);
            } else if (this.onTheRun.driftTo != null) {
               this.onTheRun.endDrift(false);
               Logger.info(
                  String.format(
                     Locale.ROOT,
                     "auto clear stops its strafe for a shot, tick %d: on the move none solved %d (shot enough %d, no arc %d, no moving aim %d, blocked %d, other %d), beam %d, cooling %d, enough out %d, would miss %d, let go %d, %.1f off",
                     self.tickCount,
                     this.onTheRun.runRefusals[0],
                     this.onTheRun.noShotWhy[0],
                     this.onTheRun.noShotWhy[1],
                     this.onTheRun.noShotWhy[2],
                     this.onTheRun.noShotWhy[3],
                     this.onTheRun.noShotWhy[4],
                     this.onTheRun.runRefusals[1],
                     this.onTheRun.runRefusals[2],
                     this.onTheRun.runRefusals[3],
                     this.onTheRun.runRefusals[4],
                     this.onTheRun.runRefusals[5],
                     tank.distanceTo(self)
                  )
               );
               Arrays.fill(this.onTheRun.runRefusals, 0);
               Arrays.fill(this.onTheRun.noShotWhy, 0);
            }

            this.terminator.volley(self, level);
         } else {
            if (this.onTheRun.tankStrafe) {
               this.onTheRun.tankStrafe = false;
               if (this.style != AutoClearModule.Type.LEGIT) {
                  this.onTheRun.endDrift(false);
               }
            }

            if (this.style.walks() && !this.onTheRun.standToShoot) {
               this.onTheRun.legitVolley(self, level);
            } else {
               this.terminator.volley(self, level);
            }
         }
      }
   }

   void pressed(ClientLevel level, LocalPlayer self, List<Entity> targets) {
      if (this.arrivedAt >= 0L) {
         this.stats.arriveToPress.add((int)Math.min(2147483647L, this.clicker.tick() - this.arrivedAt));
         this.arrivedAt = -1L;
      }

      this.lastPressTick = this.clicker.tick();
      this.lastPressAt = self.position();
      this.stats.strikes++;
      this.spotPresses++;
      this.engagement.strikeTick = this.clicker.tick();
      this.struck.clear();

      for (Entity target : targets) {
         this.struck.add(target.getId());
         this.engagement.noteHealth(target);
         ((ArrayDeque)this.engagement.unshown.computeIfAbsent(target.getId(), id -> new ArrayDeque())).addLast(this.clicker.tick());
      }

      this.engagement.focusOn(targets, this.terminator.mobsInReach(level, self));
      this.landedBefore = this.clicker.landed();
      this.enter(AutoClearModule.Phase.CONFIRM);
      this.terminator.finalPress = true;

      for (Entity target : targets) {
         this.terminator.finalPress = this.terminator.finalPress & this.engagement.finishes(level, target);
      }
   }

   public static boolean airClick() {
      return I != null
         && I.isEnabled()
         && (
            I.phase == AutoClearModule.Phase.CONFIRM
               || I.phase == AutoClearModule.Phase.STRIKE
               || I.phase == AutoClearModule.Phase.TRANSMIT
               || I.phase == AutoClearModule.Phase.WALK
                  && (
                     I.engagement.walkGround
                        || I.engagement.prefiring
                        || I.onTheRun.transmit == OnTheRun$Transmit.AIMING
                        || I.onTheRun.transmit == OnTheRun$Transmit.SENT
                  )
         )
         && I.clicker.pressing();
   }

   public static boolean airAttack() {
      return I != null && I.clicking;
   }

   boolean safeHand(LocalPlayer self) {
      if (this.swapTick != Long.MIN_VALUE && this.clicker.tick() <= this.swapTick) {
         return false;
      } else {
         Integer slot = null;

         for (int i = 0; i < 9; i++) {
            if (self.getInventory().getItem(i).isEmpty()) {
               slot = i;
               break;
            }
         }

         if (slot == null) {
            slot = Hotbar.slotOfId(self, "DUNGEONBREAKER");
         }

         if (slot == null) {
            Logger.warn("auto clear clicking with the held item, no empty slot or dungeonbreaker");
            this.handReady = true;
            return true;
         } else if (self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
            this.swapTick = this.clicker.tick();
            return false;
         } else {
            this.handReady = true;
            return true;
         }
      }
   }

   boolean aimAt(LocalPlayer self, float yaw, float pitch, float tolerance) {
      if (!this.style.visible) {
         RotationUtils.face(self, yaw, pitch);
         return true;
      } else {
         HumanAim.release();
         if (RotationUtils.angleBetween(self.getYRot(), self.getXRot(), yaw, pitch) <= tolerance) {
            return ++this.onTarget >= 1;
         } else {
            this.onTarget = 0;
            this.flick(self, yaw, pitch);
            return false;
         }
      }
   }

   void flick(LocalPlayer self, float yaw, float pitch) {
      if (this.style == AutoClearModule.Type.SEMI_LEGIT) {
         if (this.cameraStepTick == this.clicker.tick()) {
            return;
         }

         this.cameraStepTick = this.clicker.tick();
         float[] near = ClearGround.toward(self, yaw, pitch, 80.0F);
         yaw = near[0];
         pitch = near[1];
      } else if (this.style == AutoClearModule.Type.LEGIT) {
         if (this.cameraStepTick == this.clicker.tick()) {
            return;
         }

         this.cameraStepTick = this.clicker.tick();
         boolean shooting = this.arms == AutoClearModule.Weapon.TERMINATOR && (this.phase == AutoClearModule.Phase.STRIKE || this.runShot != null);
         float[] near = ClearGround.toward(self, yaw, pitch, shooting ? 70.0F : 38.0F);
         yaw = near[0];
         pitch = near[1];
      }

      this.hand.step(self, yaw, pitch, Style.FLICK);
   }

   void releaseAim() {
      HumanAim.release();
   }

   private boolean foreignTrip() {
      return CrossRoomRun.running() ? !CrossRoomRun.runs(this.ownTrip) : PathfinderWarps.busy() && this.directHop == null || PuzzleStarts.walking();
   }

   List<Entity> liveMobs(ClientLevel level, Room room) {
      List<Entity> out = new ArrayList();

      for (int id : StarredTracker.starred().keySet()) {
         if (!this.skippedMobs.contains(id) && !this.inFlight.containsKey(id) && !this.engagement.presumed.containsKey(id)) {
            Entity mob = level.getEntity(id);
            if (MobTags.alive(mob)
               && room.cells().contains(ClearMap.cellOf(mob.blockPosition()))
               && !this.roomBook.offFloor(id, mob.getY())
               && !this.roomBook.doneOnTheMap(id, room)) {
               out.add(mob);
            }
         }
      }

      return out;
   }

   static final class AutoStarter {
      private boolean startedHere;

      @EventHandler
      private void onChat(ChatPacketEvent event) {
         AutoClearModule module = AutoClearModule.I;
         if (module != null && !this.startedHere && event.isFromServer() && module.autoStart.get() && !module.isEnabled()) {
            String line = AutoClearModule.COLOUR_CODE.matcher(event.getMessage()).replaceAll("").trim();
            if ("Starting in 1 second.".equals(line) && LocationUtils.isCurrentArea(Island.DUNGEON) && !LocationUtils.inDungeonBoss()) {
               this.startedHere = true;
               Logger.info("auto clear starts itself on the run's countdown");
               module.setEnabled(true);
            }
         }
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         this.startedHere = false;
      }
   }

   static enum Phase {
      PICK,
      WALK,
      SETTLE,
      WARP,
      STRIKE,
      CONFIRM,
      DOOR_AIM,
      DOOR_WAIT,
      KEY_WAIT,
      TRANSMIT,
      STEP,
      PUZZLE;
   }

   static enum Type {
      BLATANT("Blatant", false, 0.0),
      SEMI_LEGIT("Semi Legit", true, 15.0),
      LEGIT("Legit", true, 15.0);

      final String label;
      final boolean visible;
      final double walkWithin;

      private Type(String label, boolean visible, double walkWithin) {
         this.label = label;
         this.visible = visible;
         this.walkWithin = walkWithin;
      }

      boolean walks() {
         return this != BLATANT;
      }

      static AutoClearModule.Type of(String label) {
         for (AutoClearModule.Type type : values()) {
            if (type.label.equals(label)) {
               return type;
            }
         }

         return BLATANT;
      }
   }

   static enum Weapon {
      HYPERION("HYPERION", "Hyperion"),
      SCEPTRE("BAT_WAND", "Spirit Sceptre"),
      TERMINATOR("TERMINATOR", "Terminator");

      final String id;
      final String label;

      private Weapon(String id, String label) {
         this.id = id;
         this.label = label;
      }

      static AutoClearModule.Weapon of(String label) {
         for (AutoClearModule.Weapon weapon : values()) {
            if (weapon.label.equals(label)) {
               return weapon;
            }
         }

         return HYPERION;
      }
   }
}
