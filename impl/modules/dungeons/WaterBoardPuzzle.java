package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.RoomGraphs;
import com.notmeower.client.etherpath.plan.EtherPathfinder;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.EtherPathfinder.Options;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.WaterBoardSolver;
import com.notmeower.client.impl.dungeon.puzzles.WaterBoardSolver$Pull;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.EtherwarpModule;
import com.notmeower.client.impl.utils.FullStop;
import com.notmeower.client.impl.utils.HumanAim;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

public class WaterBoardPuzzle extends SubModule {
   public static final String DEBUG = "waterboard";
   private static final String ROOM = "Water Board";
   private static final int VANTAGE_RADIUS = 6;
   private static final int FLOOR_BELOW = 3;
   private static final int FLOOR_SPAN = 2;
   static final int BOARD_FLOOR_Y = 59;
   private static final int ROOM_MIN = 0;
   private static final int ROOM_MAX = 30;
   private static final int DESCENT_ABOVE = 12;
   private static final double DESCENT_STEP = 1.5;
   private static final int BOARD_MID = 15;
   private static final int DROP_SOLVES_PER_TICK = 12;
   private static final int MAX_DROPS = 6;
   private static final int DROP_WAIT_TICKS = 40;
   static final BlockPos DROP_RING = new BlockPos(15, 69, 3);
   static final List<BlockPos> DROP_HOPS = List.of(new BlockPos(25, 68, 21), new BlockPos(15, 59, 6));
   private static final int MAX_VANTAGES = 10;
   private static final int MAX_TRAVEL_ATTEMPTS = 4;
   private static final long STALL_MS = 8000L;
   private static final int CHAIN_RETRY_TICKS = 20;
   private static final double OFF_CENTRE = 0.1;
   private static final int WATER_ACK_TICKS = 20;
   private static final long NOW = Long.MIN_VALUE;
   private static final int FLICK_GAP_TICKS = 2;
   private static final int SETTLE_TICKS = 2;
   private static final double TICKS_PER_SECOND = 20.0;
   private static final double MS_PER_TICK = 50.0;
   private static final boolean FAST_ROUTE = true;
   private final BooleanSetting autoPlay = this.register(
      new BooleanSetting("Water Board Auto Play", false).describe("Warps you round the room and flicks the levers on time.")
   );
   private long lastPullAt = -1L;
   private long doneAt = -1L;
   private static final int DONE_SETTLE_TICKS = 20;
   private static final BlockPos CHEST = new BlockPos(15, 56, 22);
   private static final int[] GATE_ROWS = new int[]{56, 57};
   private static final double CHEST_REACH = 4.75;
   private static final int CHEST_RECLICK_TICKS = 10;
   private static final int CHEST_CLICKS = 3;
   private static final int CHEST_SHUT_TRY_TICKS = 200;
   private static final int CHEST_WAIT_TICKS = 300;
   private final PuzzleHand hand = new PuzzleHand("waterboard", "water board chest");
   private int chestClicks;
   private boolean chestTriedShut;
   private long chestClickAt = -1L;
   private WaterBoardPuzzle.Stop chestStop;
   private String lastGates = "";
   private final BooleanSetting takeControls = this.register(
      new BooleanSetting("Water Board Take Controls", true).describe("Holds you still and ignores your keys and mouse while it plays the board.")
   );
   private final NumberSetting leadMs = this.register(
      new NumberSetting("Water Board Lead", 0.0, -500.0, 500.0, 10.0, "ms")
         .describe("Nudges every timed flick earlier or later, if yours land consistently off.")
   );
   private final BooleanSetting pingLead = this.register(
      new BooleanSetting("Water Board Ping Lead", false).describe("Sends each flick early by half your ping. Leave off unless your flicks land late.")
   );
   private final NumberSetting clickReach = this.register(
      new NumberSetting("Water Board Reach", 4.5, 3.5, 6.0, 0.1, "b").describe("How far away a lever can be and still be flicked without warping to it.")
   );
   private List<WaterBoardSolver$Pull> pulls = List.of();
   private List<WaterBoardSolver$Pull> preflicks = List.of();
   private List<WaterBoardSolver$Pull> timed = List.of();
   private List<WaterBoardPuzzle.Stop> route = List.of();
   private WaterBoardPuzzle.Phase phase = WaterBoardPuzzle.Phase.IDLE;
   private int index;
   private int routeCursor;
   private final Set<String> noted = new HashSet();
   private int travelAttempts;
   private int pattern = -1;
   private String slots = "";
   private boolean serverClocked;
   private long clientTicks;
   private long waterStartTick = -1L;
   private boolean waterAcked;
   private long waterAckTicks = -1L;
   private boolean waterAckWarned;
   private long waterClickedTick = -1L;
   private BlockPos waterLeverPos;
   private final BlockPos[] woolPos = new BlockPos[5];
   private final String[] woolAtRead = new String[5];
   private boolean woolMoved;
   private String readingKey;
   private long readingSince = -1L;
   private static final int SLOT_SETTLE_TICKS = 20;
   private BlockPos warpingTo;
   private int warpSentAtLandings = -1;
   private long warpSentTick;
   private BlockPos aimingAt;
   private int onTargetTicks;
   private long lastFlickTick = -2L;
   private long lastProgressAt;
   private EtherGraph warmed;
   private EtherGraph warmComplete;
   private List<BlockPos> dropTargets = List.of();
   private int dropCursor;
   private int drops;
   private WaterBoardPuzzle.Stop chainFailedStop;
   private BlockPos chainFailedFrom;
   private long chainFailedAt;
   private WaterBoardPuzzle.Phase failedIn = WaterBoardPuzzle.Phase.IDLE;
   private boolean dropWaiting;
   private BlockPos flickedPos;
   private String flickedLever = "";
   private long flickedTick;
   private boolean flickAcked;
   private static volatile boolean holdingControls;
   private long waterLineAt = -1L;
   private static final int[] OUTLET_X = new int[]{24, 20, 15, 10, 6};
   private static final int OUTLET_Y = 58;
   private static final int OUTLET_Z = 26;
   private static final Map<String, String> BANK_STAND = Map.of(
      "coal_block",
      "gold_block",
      "gold_block",
      "gold_block",
      "quartz_block",
      "gold_block",
      "diamond_block",
      "emerald_block",
      "emerald_block",
      "emerald_block",
      "hardened_clay",
      "emerald_block"
   );

   private static boolean fastFor(int pattern) {
      return pattern != 1;
   }

   boolean automatic() {
      return this.driven() || this.autoPlay.get();
   }

   boolean stopped() {
      return this.phase == WaterBoardPuzzle.Phase.FAILED
         || this.phase == WaterBoardPuzzle.Phase.DONE && this.doneAt >= 0L && this.clientTicks - this.doneAt > 20L;
   }

   public WaterBoardPuzzle() {
      super("Water Board", true);
      this.takeControls.visibleWhen(this.autoPlay::get).revealedBy(this.autoPlay);
      this.leadMs.visibleWhen(this.autoPlay::get).revealedBy(this.autoPlay);
      this.pingLead.visibleWhen(this.autoPlay::get).revealedBy(this.autoPlay);
      this.clickReach.visibleWhen(this.autoPlay::get).revealedBy(this.autoPlay);
   }

   public static boolean holdingControls() {
      return holdingControls;
   }

   public static Input inputOverride(Input current) {
      if (!holdingControls) {
         return null;
      } else {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self == null) {
            return null;
         } else {
            Vec3 velocity = self.getDeltaMovement();
            boolean moving = velocity.x * velocity.x + velocity.z * velocity.z > 1.0E-4;
            return moving ? FullStop.counterStrafe(self) : Input.EMPTY;
         }
      }
   }

   @Override
   protected void onEnable() {
      this.reset();
   }

   @Override
   protected void onDisable() {
      this.stop();
      this.reset();
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onWorld(WorldEvent event) {
      this.stop();
      this.reset();
   }

   public void boardChanged() {
      this.stop();
      this.reset();
   }

   private void reset() {
      this.pulls = List.of();
      this.preflicks = List.of();
      this.timed = List.of();
      this.route = List.of();
      this.phase = WaterBoardPuzzle.Phase.IDLE;
      this.index = 0;
      this.routeCursor = 0;
      this.noted.clear();
      this.travelAttempts = 0;
      this.pattern = -1;
      this.slots = "";
      this.warpingTo = null;
      this.warpSentAtLandings = -1;
      this.aimingAt = null;
      this.onTargetTicks = 0;
      this.waterStartTick = -1L;
      this.waterClickedTick = -1L;
      this.waterAcked = false;
      this.waterAckTicks = -1L;
      this.waterAckWarned = false;
      this.waterLeverPos = null;
      Arrays.fill(this.woolPos, null);
      Arrays.fill(this.woolAtRead, null);
      this.woolMoved = false;
      this.readingKey = null;
      this.readingSince = -1L;
      this.doneAt = -1L;
      this.lastPullAt = -1L;
      this.chestClicks = 0;
      this.chestTriedShut = false;
      this.chestClickAt = -1L;
      this.chestStop = null;
      this.lastGates = "";
      this.waterLineAt = -1L;
      this.serverClocked = false;
      this.warmed = null;
      this.warmComplete = null;
      this.dropTargets = List.of();
      this.dropCursor = 0;
      this.drops = 0;
      this.dropWaiting = false;
      this.chainFailedStop = null;
      this.chainFailedFrom = null;
      this.failedIn = WaterBoardPuzzle.Phase.IDLE;
      this.flickedPos = null;
      this.flickedLever = "";
      this.flickAcked = false;
      this.clientTicks = 0L;
      this.lastFlickTick = -2L;
   }

   private void stop() {
      holdingControls = false;
      if (this.warpingTo != null || EtherwarpHandler.isBusy()) {
         EtherwarpHandler.cancel();
      }

      this.warpingTo = null;
      this.warpSentAtLandings = -1;
      HumanAim.release();
   }

   public List<WaterBoardSolver$Pull> resolvedPulls() {
      return this.pulls;
   }

   public List<WaterBoardSolver$Pull> resolvedPreflicks() {
      return this.preflicks;
   }

   public List<WaterBoardSolver$Pull> resolvedTimed() {
      return this.timed;
   }

   public int resolvedPattern() {
      return this.pattern;
   }

   public String resolvedSlots() {
      return this.slots;
   }

   public String phaseName() {
      return this.phase.name();
   }

   private long clock() {
      return this.serverClocked ? ServerClock.ticks() : this.clientTicks;
   }

   private int latencyLead() {
      if (!this.pingLead.get()) {
         return 0;
      } else {
         int ping = ping();
         return ping <= 0 ? 0 : Math.min(4, (int)Math.round(ping / 2.0 / 50.0));
      }
   }

   private static int ping() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.getConnection() != null) {
         PlayerInfo info = minecraft.getConnection().getPlayerInfo(self.getUUID());
         return info == null ? -1 : info.getLatency();
      } else {
         return -1;
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onBlockUpdate(BlockUpdateEvent event) {
      if (event.oldState() != event.newState()) {
         if (this.flickedPos != null && !this.flickAcked && this.flickedPos.equals(event.pos())) {
            this.flickAcked = true;
            Debug.log("waterboard", "the server threw the " + this.flickedLever + " lever " + (this.clock() - this.flickedTick) + " tick(s) after our click");
         }

         for (int i = 0; i < this.woolPos.length; i++) {
            if (this.woolPos[i] != null && this.woolPos[i].equals(event.pos())) {
               this.woolMoved = true;
               Debug.log(
                  "waterboard",
                  "slot "
                     + (String)WaterBoardSolver.WOOL_NAMES.get(i)
                     + " at "
                     + this.woolPos[i].toShortString()
                     + " changed: "
                     + event.oldState()
                     + " -> "
                     + event.newState()
               );
            }
         }

         if (this.waterLeverPos != null && !this.waterAcked && this.waterClickedTick >= 0L && this.waterLeverPos.equals(event.pos())) {
            this.waterAcked = true;
            this.waterAckTicks = this.clock() - this.waterClickedTick;
            Debug.log(
               "waterboard",
               "the server threw the water lever "
                  + this.waterAckTicks
                  + " tick(s) after our click ("
                  + event.oldState()
                  + " -> "
                  + event.newState()
                  + ") - measured, not used as the clock"
            );
         }
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onPacketSend(PacketSendEvent event) {
      if (this.warpingTo != null && (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled())) {
         if (event.getPacket() instanceof ServerboundPlayerInputPacket input && EtherwarpHandler.suppresses(input)) {
            event.cancel();
         }
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onTick(PreClientTickEvent event) {
      this.clientTicks++;
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      Room room = currentRoom();
      if (level != null && self != null && room != null) {
         this.pumpEtherwarp();

         try {
            if (this.pulls.isEmpty()) {
               this.read(level, room);
               return;
            }

            if (this.lastPullAt >= 0L && (this.clientTicks - this.lastPullAt == 60L || this.clientTicks - this.lastPullAt == 119L)) {
               Debug.log("waterboard", this.afterLine(level, room));
            }

            if (Debug.on("waterboard") && this.waterClickedTick >= 0L) {
               long since = this.clock() - this.waterClickedTick;
               if (since > 0L && since <= 400L && since % 10L == 0L && since != this.waterLineAt) {
                  this.waterLineAt = since;
                  Debug.log("waterboard", "water +" + since + ": outlets purple..red " + outlets(level, room));
               }
            }

            if (!this.automatic()) {
               if (this.phase != WaterBoardPuzzle.Phase.IDLE || holdingControls || this.dropWaiting) {
                  this.stop();
                  this.phase = WaterBoardPuzzle.Phase.IDLE;
                  this.index = 0;
                  this.waterStartTick = -1L;
                  this.drops = 0;
                  this.dropWaiting = false;
                  this.dropTargets = List.of();
                  this.dropCursor = 0;
               }

               return;
            }

            if (!PuzzleStarts.ready(room)) {
               return;
            }

            this.warmGraph(room);
            this.drive(minecraft, level, self, room);
         } catch (RuntimeException var8) {
            this.stop();
            this.reset();
            PuzzleSolversModule.reportOnce("waterboard", var8);
         }
      } else {
         if (this.phase != WaterBoardPuzzle.Phase.IDLE || this.warpingTo != null || holdingControls) {
            this.stop();
            this.reset();
         }
      }
   }

   private void pumpEtherwarp() {
      if (holdingControls || this.warpingTo != null) {
         if (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled()) {
            if (EtherwarpModule.I == null || !EtherwarpModule.I.isEnabled()) {
               EtherwarpHandler.tick();
               SilentSwap.applyPending();
            }
         }
      }
   }

   private void warmGraph(Room room) {
      if (RoomGraphs.buildable(room)) {
         EtherGraph graph = RoomGraphs.graph(room);
         if (graph == null) {
            RoomGraphs.ensure(room);
         } else if (graph != this.warmed) {
            this.warmed = graph;
            Debug.log("waterboard", "room graph in hand, casting its rows in the background");
            Thread filler = new Thread(() -> {
               long started = System.nanoTime();
               graph.fill();
               Debug.log("waterboard", "room graph rows cast in " + (System.nanoTime() - started) / 1000000L + " ms");
            }, "ashfall-waterboard-graph");
            filler.setDaemon(true);
            filler.setPriority(3);
            filler.start();
         }
      }
   }

   private boolean graphWarm(EtherGraph graph) {
      if (graph == this.warmComplete) {
         return true;
      } else if (graph == this.warmed && graph.complete()) {
         this.warmComplete = graph;
         return true;
      } else {
         return false;
      }
   }

   private void read(ClientLevel level, Room room) {
      int found = patternOf(level, room);
      if (found >= 0) {
         boolean[] extended = new boolean[5];

         for (int i = 0; i < 5; i++) {
            extended[i] = level.getBlockState(room.toWorld((BlockPos)WaterBoardSolver.WOOL.get(i))).is(BlockTags.WOOL);
         }

         String key = WaterBoardSolver.slotsKey(extended) + "@" + found;
         if (!key.equals(this.readingKey)) {
            this.readingKey = key;
            this.readingSince = this.clientTicks;
         } else if (this.clientTicks - this.readingSince >= 20L) {
            key = WaterBoardSolver.slotsKey(extended);
            List<WaterBoardSolver$Pull> solved = WaterBoardSolver.solve(fastFor(found), found, key);
            if (!solved.isEmpty()) {
               List<WaterBoardSolver$Pull> before = new ArrayList();
               List<WaterBoardSolver$Pull> after = new ArrayList();
               boolean startTaken = false;

               for (WaterBoardSolver$Pull pull : solved) {
                  if (!startTaken && "water".equals(pull.lever())) {
                     startTaken = true;
                  } else {
                     (pull.atSeconds() <= 0.0 ? before : after).add(pull);
                  }
               }

               this.pulls = solved;
               this.preflicks = List.copyOf(before);
               this.timed = List.copyOf(after);
               this.pattern = found;
               this.slots = key;
               this.waterLeverPos = leverPos(room, "water");
               this.woolMoved = false;

               for (int i = 0; i < 5; i++) {
                  this.woolPos[i] = room.toWorld((BlockPos)WaterBoardSolver.WOOL.get(i));
                  this.woolAtRead[i] = level.getBlockState(this.woolPos[i]).getBlock().getName().getString();
               }

               this.phase = WaterBoardPuzzle.Phase.IDLE;
               this.index = 0;
               Logger.info(
                  "water board read, pattern="
                     + found
                     + " slots="
                     + (key.isEmpty() ? "none" : key)
                     + " colours=["
                     + colours(extended)
                     + "] preflicks="
                     + this.preflicks.size()
                     + " timed="
                     + this.timed.size()
               );
               Debug.log(
                  "waterboard",
                  "pattern="
                     + found
                     + " slots="
                     + key
                     + " preflicks="
                     + this.preflicks.size()
                     + " timed="
                     + this.timed.size()
                     + " water="
                     + (this.waterLeverPos == null ? "?" : this.waterLeverPos.toShortString())
               );
               Debug.log("waterboard", "slots at read: " + this.slotLine());
            }
         }
      }
   }

   private long dueTick(WaterBoardSolver$Pull pull) {
      long offset = Math.round(pull.atSeconds() * 20.0);
      long lead = Math.round(this.leadMs.get() / 50.0) + this.latencyLead();
      return this.waterStartTick + offset - lead;
   }

   private static String colours(boolean[] extended) {
      List<String> asked = new ArrayList();

      for (int i = 0; i < Math.min(extended.length, WaterBoardSolver.WOOL_NAMES.size()); i++) {
         if (extended[i]) {
            asked.add((String)WaterBoardSolver.WOOL_NAMES.get(i));
         }
      }

      return asked.isEmpty() ? "no colours read" : String.join(", ", asked);
   }

   private void drive(Minecraft minecraft, ClientLevel level, LocalPlayer self, Room room) {
      if (this.phase != WaterBoardPuzzle.Phase.DONE && this.phase != WaterBoardPuzzle.Phase.FAILED) {
         if (this.phase == WaterBoardPuzzle.Phase.CHEST) {
            this.openChest(minecraft, level, self, room);
         } else {
            if (this.phase == WaterBoardPuzzle.Phase.IDLE) {
               if (EtherwarpHandler.wandSlot() == null) {
                  this.fail("no \"Aspect of the Void\" on your hotbar to get round the room.", "");
                  return;
               }

               holdingControls = this.takeControls.get();
               this.phase = WaterBoardPuzzle.Phase.DROP;
               this.lastProgressAt = System.currentTimeMillis();
               Debug.log("waterboard", "room read, taking the controls and dropping in from " + self.blockPosition().toShortString());
            }

            holdingControls = this.takeControls.get() && !this.dropWaiting;
            long now = this.clock();
            if (ServerClock.stalled()) {
               this.lastProgressAt = System.currentTimeMillis();
               Debug.log("waterboard", "server has stopped ticking (" + Math.round(ServerClock.msSinceTick()) + " ms since the last one) - holding");
            } else if (System.currentTimeMillis() - this.lastProgressAt > 8000L) {
               this.fail("it got stuck. You have your controls back.", "phase=" + this.phase + " stalledMs=8000");
            } else {
               switch (this.phase) {
                  case DROP:
                     if (!this.droppedIn(level, self, room)) {
                        return;
                     }

                     if (!this.begin(level, self, room)) {
                        return;
                     }
                     break;
                  case PREFLICK:
                     if (this.index >= this.preflicks.size()) {
                        this.phase = WaterBoardPuzzle.Phase.START;
                        this.index = 0;
                        this.lastProgressAt = System.currentTimeMillis();
                        Debug.log("waterboard", "pre-flicks done, going for the water lever");
                        return;
                     }

                     if (this.flickWhenReady(minecraft, level, self, ((WaterBoardSolver$Pull)this.preflicks.get(this.index)).lever(), Long.MIN_VALUE)) {
                        this.index++;
                        this.routeCursor++;
                        this.lastProgressAt = System.currentTimeMillis();
                     }
                     break;
                  case START:
                     if (this.flickWhenReady(minecraft, level, self, "water", Long.MIN_VALUE)) {
                        this.waterClickedTick = now;
                        this.waterStartTick = now;
                        this.routeCursor++;
                        this.phase = this.timed.isEmpty() ? WaterBoardPuzzle.Phase.DONE : WaterBoardPuzzle.Phase.TIMED;
                        this.index = 0;
                        this.lastProgressAt = System.currentTimeMillis();
                        Debug.log(
                           "waterboard",
                           "water lever clicked at tick " + now + ", " + this.timed.size() + " timed flicks to go, schedule " + this.scheduleLine()
                        );
                        if (this.phase == WaterBoardPuzzle.Phase.DONE) {
                           this.finish();
                        }
                     }
                     break;
                  case TIMED:
                     if (this.index >= this.timed.size()) {
                        this.finish();
                        return;
                     }

                     if (!this.waterAcked && !this.waterAckWarned && now - this.waterClickedTick > 20L) {
                        this.waterAckWarned = true;
                        Logger.warn("water board water lever unconfirmed, afterTicks=20");
                     }

                     WaterBoardSolver$Pull next = (WaterBoardSolver$Pull)this.timed.get(this.index);
                     long due = this.dueTick(next);
                     if (now < due) {
                        this.lastProgressAt = System.currentTimeMillis();
                     }

                     if (this.flickWhenReady(minecraft, level, self, next.lever(), due)) {
                        Debug.log(
                           "waterboard",
                           String.format(
                              Locale.ROOT,
                              "flick %d/%d %s landed at tick %d, due %d, drift %+d tick(s)",
                              this.index + 1,
                              this.timed.size(),
                              next.lever(),
                              now,
                              due,
                              now - due
                           )
                        );
                        this.index++;
                        this.routeCursor++;
                        this.lastProgressAt = System.currentTimeMillis();
                        if (this.index >= this.timed.size()) {
                           this.finish();
                        }
                     }
               }
            }
         }
      }
   }

   private boolean begin(ClientLevel level, LocalPlayer self, Room room) {
      long started = System.nanoTime();
      List<WaterBoardPuzzle.Stop> planned = this.planRoute(level, self, room);
      if (planned == null) {
         return false;
      } else {
         this.route = planned;
         this.serverClocked = ServerClock.healthy();
         this.clientTicks = 0L;
         this.lastFlickTick = -2L;
         this.waterStartTick = -1L;
         this.waterClickedTick = -1L;
         this.waterAcked = false;
         this.waterAckTicks = -1L;
         this.waterAckWarned = false;
         this.phase = this.preflicks.isEmpty() ? WaterBoardPuzzle.Phase.START : WaterBoardPuzzle.Phase.PREFLICK;
         this.index = 0;
         this.routeCursor = 0;
         this.noted.clear();
         this.travelAttempts = 0;
         this.chainFailedStop = null;
         this.chainFailedFrom = null;
         this.lastProgressAt = System.currentTimeMillis();
         double tps = ServerClock.tps(2000L);
         Logger.info(
            "water board playing, stops="
               + this.route.size()
               + " clock="
               + (this.serverClocked ? "server" : "client (no ping stream)")
               + (tps < 0.0 ? "" : String.format(Locale.ROOT, " tps=%.1f", tps))
               + " ping="
               + ping()
               + "ms"
         );
         Debug.log(
            "waterboard",
            "run starting, phase="
               + this.phase
               + " route planned in "
               + (System.nanoTime() - started) / 1000000L
               + " ms: "
               + this.routeLine()
               + (this.preflicks.isEmpty() ? " (this board has no pre-flicks)" : "")
         );
         return true;
      }
   }

   private List<WaterBoardPuzzle.Stop> planRoute(ClientLevel level, LocalPlayer self, Room room) {
      List<WaterBoardSolver$Pull> order = new ArrayList(this.preflicks);
      order.add(new WaterBoardSolver$Pull("water", 0.0));
      order.addAll(this.timed);
      Map<String, List<BlockPos>> vantages = new LinkedHashMap();

      for (WaterBoardSolver$Pull pull : order) {
         if (!vantages.containsKey(pull.lever())) {
            BlockPos at = leverPos(room, pull.lever());
            if (at == null) {
               this.fail("the room does not match its solution.", "lever=" + pull.lever() + " position=none");
               return null;
            }

            List<BlockPos> found = standsFor(level, self, at, this.clickReach.get());
            if (found.isEmpty()) {
               this.fail(
                  "nowhere to stand within reach of a lever. Try a higher Water Board Reach.",
                  "lever=" + pull.lever() + " at=" + at.toShortString() + String.format(Locale.ROOT, " reach=%.1f", this.clickReach.get())
               );
               return null;
            }

            vantages.put(pull.lever(), found);
            Debug.log(
               "waterboard",
               "lever " + pull.lever() + " at " + at.toShortString() + ": " + found.size() + " vantage(s), nearest " + ((BlockPos)found.get(0)).toShortString()
            );
         }
      }

      List<WaterBoardPuzzle.Stop> plan = new ArrayList(order.size());
      BlockPos from = self.blockPosition().below();
      int chained = 0;
      int stayed = 0;

      for (int i = 0; i < order.size(); i++) {
         WaterBoardSolver$Pull pullx = (WaterBoardSolver$Pull)order.get(i);
         List<BlockPos> candidates = (List<BlockPos>)vantages.get(pullx.lever());
         BlockPos lever = leverPos(room, pullx.lever());
         BlockPos nextLever = i + 1 < order.size() ? leverPos(room, ((WaterBoardSolver$Pull)order.get(i + 1)).lever()) : null;
         BlockPos pick = null;
         if (reaches(level, self, from, lever, this.clickReach.get())) {
            pick = from;
            stayed++;
         }

         if (pick == null && nextLever != null) {
            for (BlockPos candidate : candidates) {
               if (reaches(level, self, candidate, nextLever, this.clickReach.get()) && (candidate.equals(from) || hop(level, from, candidate) != null)) {
                  pick = candidate;
                  break;
               }
            }
         }

         if (pick == null) {
            for (BlockPos candidatex : candidates) {
               if (candidatex.equals(from) || hop(level, from, candidatex) != null) {
                  pick = candidatex;
                  break;
               }
            }
         }

         if (pick == null) {
            pick = (BlockPos)candidates.get(0);
            chained++;
            Debug.log(
               "waterboard",
               "no single hop from "
                  + from.toShortString()
                  + " to the "
                  + pullx.lever()
                  + " lever's vantage "
                  + pick.toShortString()
                  + " — that leg will need the room graph"
            );
         }

         boolean isWater = "water".equals(pullx.lever());
         List<BlockPos> ordered = new ArrayList(10);
         ordered.add(pick);

         for (BlockPos candidatexx : candidates) {
            if (ordered.size() >= 10) {
               break;
            }

            if (!candidatexx.equals(pick)) {
               ordered.add(candidatexx);
            }
         }

         plan.add(
            new WaterBoardPuzzle.Stop(
               pullx.lever(), leverPos(room, pullx.lever()), pick, List.copyOf(ordered), !isWater && pullx.atSeconds() > 0.0, pullx.atSeconds()
            )
         );
         from = pick;
      }

      if (chained > 0) {
         EtherGraph graph = RoomGraphs.graph(room);
         if (graph != null && !graph.isEmpty()) {
            Debug.log("waterboard", chained + " leg(s) will be planned over the room graph");
         } else {
            Logger.warn("water board planned before the room graph was built, chainedLegs=" + chained);
         }
      }

      Debug.log("waterboard", stayed + " of " + plan.size() + " stop(s) need no warp at all");
      return List.copyOf(plan);
   }

   private static Aim hop(ClientLevel level, BlockPos from, BlockPos to) {
      return from.equals(to) ? null : hop(level, new Vec3(from.getX() + 0.5, from.getY() + 1, from.getZ() + 0.5), to);
   }

   private static Aim hop(ClientLevel level, Vec3 feet, BlockPos to) {
      double range = Etherwarps.range();
      return feet.distanceToSqr(Vec3.atCenterOf(to)) > range * range ? null : Etherwarps.aimAtVisible(level, feet, to);
   }

   private boolean flickWhenReady(Minecraft minecraft, ClientLevel level, LocalPlayer self, String lever, long dueAt) {
      WaterBoardPuzzle.Stop stop = this.stopFor(lever);
      BlockPos at = stop == null ? null : stop.leverPos();
      if (at == null) {
         this.fail("the room does not match its solution.", "lever=" + lever + " position=none");
         return false;
      } else {
         long now = this.clock();
         double away = Math.sqrt(self.getEyePosition().distanceToSqr(Vec3.atCenterOf(at)));
         boolean inReach = away <= this.clickReach.get() && this.lineOfSight(level, self, at);
         this.trace(self, lever, at, away, inReach, dueAt, now);
         if (!inReach) {
            HumanAim.release();
            this.travelTo(level, self, stop);
            return false;
         } else if (this.warpingTo != null && !this.arrived()) {
            return false;
         } else {
            this.warpingTo = null;
            this.warpSentAtLandings = -1;
            EtherwarpHandler.standUpNow();
            if (self.isShiftKeyDown()) {
               Debug.log("waterboard", "holding the " + lever + " click while the etherwarp crouch comes off");
               return false;
            } else {
               if (!at.equals(this.aimingAt)) {
                  this.aimingAt = at;
                  this.onTargetTicks = 0;
               }

               Vec3 centre = leverAim(level, at);
               float[] look = RotationUtils.look(self.getEyePosition(), centre);
               HumanAim.to(look[0], look[1]);
               boolean onIt = minecraft.hitResult instanceof BlockHitResult looking && looking.getType() == Type.BLOCK && at.equals(looking.getBlockPos());
               this.onTargetTicks = onIt ? this.onTargetTicks + 1 : 0;
               if (this.onTargetTicks < 2) {
                  return false;
               } else if (dueAt != Long.MIN_VALUE && now < dueAt) {
                  return false;
               } else if (minecraft.gameMode == null) {
                  return false;
               } else if (now - this.lastFlickTick < 2L) {
                  return false;
               } else {
                  this.lastFlickTick = now;
                  InteractionResult result = minecraft.gameMode.useItemOn(self, InteractionHand.MAIN_HAND, hitOn(minecraft, at, centre, self));
                  self.swing(InteractionHand.MAIN_HAND);
                  this.flickedPos = at;
                  this.flickedLever = lever;
                  this.flickedTick = now;
                  this.flickAcked = false;
                  this.travelAttempts = 0;
                  Debug.log(
                     "waterboard",
                     "flicked "
                        + lever
                        + " at tick "
                        + now
                        + (result.consumesAction() ? "" : " (the client made " + result + " of it; the packet went out anyway)")
                  );
                  return true;
               }
            }
         }
      }
   }

   private WaterBoardPuzzle.Stop stopFor(String lever) {
      if (this.routeCursor >= 0 && this.routeCursor < this.route.size()) {
         WaterBoardPuzzle.Stop stop = (WaterBoardPuzzle.Stop)this.route.get(this.routeCursor);
         if (stop.lever().equals(lever)) {
            return stop;
         }

         Debug.log("waterboard", "route cursor is on " + stop.lever() + " but the run wants " + lever + " - falling back to the first stop for it");
      }

      for (WaterBoardPuzzle.Stop stop : this.route) {
         if (stop.lever().equals(lever)) {
            return stop;
         }
      }

      return null;
   }

   private boolean lineOfSight(ClientLevel level, LocalPlayer self, BlockPos at) {
      return sees(level, self, self.getEyePosition(), at, this.clickReach.get());
   }

   private static BlockHitResult hitOn(Minecraft minecraft, BlockPos at, Vec3 centre, LocalPlayer self) {
      return minecraft.hitResult instanceof BlockHitResult looking && looking.getType() == Type.BLOCK && at.equals(looking.getBlockPos())
         ? looking
         : new BlockHitResult(centre, self.getDirection().getOpposite(), at, false);
   }

   private boolean droppedIn(ClientLevel level, LocalPlayer self, Room room) {
      double floorFeet = room.toWorld(new BlockPos(15, 59, 15)).getY() + 1;
      if (this.warpingTo != null) {
         if (!this.arrived() && this.clock() - this.warpSentTick < 40L) {
            return false;
         }

         Debug.log(
            "waterboard", "drop warp to " + this.warpingTo.toShortString() + " finished " + (this.arrived() ? "" : "without landing ") + "— looking again"
         );
         if (this.arrived()) {
            this.dropCursor = 0;
         }

         this.warpingTo = null;
         this.warpSentAtLandings = -1;
      }

      if (!(self.getY() <= floorFeet + 0.5)) {
         if (EtherwarpHandler.isBusy()) {
            return false;
         } else if (!this.dropWaiting && this.drops < 6 && this.dropByRoute(level, self, room)) {
            return false;
         } else if (!this.dropWaiting && this.drops < 6 && this.descend(level, self, room)) {
            return false;
         } else if (routed()) {
            this.standAside("your Auto Route will bring you down, and the board starts once you are on its floor.", "reason=auto route has rings in this room");
            return false;
         } else {
            this.standAside(
               "could not get you down to the board. Drop in yourself and it will take over.",
               this.drops >= 6
                  ? "reason=out of drops drops=" + this.drops + String.format(Locale.ROOT, " above=%.0f", self.getY() - floorFeet)
                  : "reason=nothing lower to warp to drops=" + this.drops
            );
            return false;
         }
      } else {
         if (this.dropWaiting || this.drops > 0) {
            Debug.log(
               "waterboard",
               "on the board floor at " + self.blockPosition().toShortString() + " after " + this.drops + " warp(s)" + (this.dropWaiting ? " and a wait" : "")
            );
         }

         this.dropWaiting = false;
         return true;
      }
   }

   private void standAside(String why, String detail) {
      if (!this.dropWaiting) {
         this.dropWaiting = true;
         Chat.send("Water Board: " + why);
         Logger.info("water board stood aside, " + detail);
         Debug.log("waterboard", "drop standing aside: " + why);
      }

      holdingControls = false;
      this.lastProgressAt = System.currentTimeMillis();
   }

   private static boolean routed() {
      AutoRouteModule route = AutoRouteModule.I;
      return route != null && route.isEnabled() && !route.book().placed().isEmpty();
   }

   private boolean dropByRoute(ClientLevel level, LocalPlayer self, Room room) {
      BlockPos ring = room.toWorld(DROP_RING).below();
      BlockPos standing = self.blockPosition().below();
      int next = standing.equals(ring) ? 0 : -1;

      for (int i = 0; i < DROP_HOPS.size() && next < 0; i++) {
         if (room.toWorld((BlockPos)DROP_HOPS.get(i)).equals(standing)) {
            next = i + 1;
         }
      }

      boolean sent;
      if (next < 0) {
         if (self.getY() < ring.getY() + 1) {
            return false;
         }

         sent = this.warpTo(level, self, room, standing, ring, "onto the route's start ring at " + ring.toShortString());
      } else {
         List<Aim> aims = new ArrayList();
         List<BlockPos> targets = new ArrayList();
         List<Vec3> feet = new ArrayList();
         BlockPos at = standing;

         for (BlockPos step : DROP_HOPS.subList(Math.min(next, DROP_HOPS.size()), DROP_HOPS.size())) {
            BlockPos target = room.toWorld(step);
            Vec3 from = aims.isEmpty() ? feetOn(self, at) : new Vec3(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
            Aim aim = hop(level, from, target);
            if (aim == null) {
               Debug.log(
                  "waterboard",
                  "the recorded route's hop from "
                     + at.toShortString()
                     + " to "
                     + target.toShortString()
                     + " has no heading from here — falling back to the greedy descent"
               );
               return false;
            }

            aims.add(aim);
            targets.add(target);
            feet.add(from);
            at = target;
         }

         if (aims.isEmpty()) {
            return false;
         }

         this.sendWarp(
            aims,
            targets,
            feet,
            at,
            "the recorded route, "
               + aims.size()
               + " hop(s) from "
               + (next == 0 ? "the start ring" : "its landing " + standing.toShortString())
               + " onto the board"
         );
         sent = this.warpingTo != null;
      }

      if (sent) {
         this.drops++;
      }

      return sent;
   }

   private boolean warpTo(ClientLevel level, LocalPlayer self, Room room, BlockPos standing, BlockPos target, String what) {
      if (standing.equals(target)) {
         return false;
      } else {
         Vec3 feet = feetOn(self, standing);
         Aim direct = hop(level, feet, target);
         if (direct != null) {
            this.sendWarp(List.of(direct), List.of(target), List.of(feet), target, what + ", one hop");
            return this.warpingTo != null;
         } else {
            EtherGraph graph = RoomGraphs.graph(room);
            WorldSlab slab = RoomGraphs.slab(room);
            if (graph == null || slab == null || graph.isEmpty()) {
               RoomGraphs.ensure(room);
               Debug.state("waterboard", "routegraph", "no one-hop " + what + " and the room graph is not built yet (building=" + RoomGraphs.building() + ")");
               return false;
            } else if (!this.graphWarm(graph)) {
               Debug.state("waterboard", "routegraph", "no one-hop " + what + " and the room graph's rows are still being cast — waiting");
               return false;
            } else {
               Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
               WaterBoardPuzzle.Chain chain = reaim(level, standing, feet, EtherPathfinder.findFrom(graph, slab, eye, standing, target, Options.DEFAULT));
               if (chain == null) {
                  Debug.state("waterboard", "routegraph", "the room graph has no route " + what + " from " + standing.toShortString());
                  return false;
               } else {
                  this.sendWarp(chain.aims(), chain.targets(), chain.feet(), target, what + ", " + chain.aims().size() + " hop(s) over the room graph");
                  return this.warpingTo != null;
               }
            }
         }
      }
   }

   private boolean descend(ClientLevel level, LocalPlayer self, Room room) {
      if (this.dropTargets.isEmpty()) {
         List<BlockPos> found = new ArrayList(standables(level, room, 58, 71));
         Vec3 middle = Vec3.atCenterOf(room.toWorld(new BlockPos(15, 59, 15)));
         found.sort(
            (a, b) -> a.getY() != b.getY()
               ? Integer.compare(a.getY(), b.getY())
               : Double.compare(middle.distanceToSqr(Vec3.atCenterOf(a)), middle.distanceToSqr(Vec3.atCenterOf(b)))
         );
         this.dropTargets = List.copyOf(found);
         this.dropCursor = 0;
         Debug.log("waterboard", "descent: " + this.dropTargets.size() + " standable block(s) in the room between y 58 and y 71, lowest first");
      }

      if (this.dropTargets.isEmpty()) {
         return false;
      } else {
         Vec3 feet = self.position();
         double ceiling = self.getY() - 1.5;
         int solves = 0;

         for (int seen = 0; seen < this.dropTargets.size() && solves < 12; seen++) {
            BlockPos target = (BlockPos)this.dropTargets.get(this.dropCursor);
            this.dropCursor = (this.dropCursor + 1) % this.dropTargets.size();
            if (!(target.getY() + 1 > ceiling)) {
               solves++;
               Aim aim = Etherwarps.aimAtVisible(level, feet, target);
               if (aim != null) {
                  this.sendWarp(
                     List.of(aim),
                     List.of(target),
                     List.of(feet),
                     target,
                     String.format(Locale.ROOT, "dropping %.0fb onto %s", self.getY() - (target.getY() + 1), target.toShortString())
                  );
                  if (this.warpingTo != null) {
                     this.drops++;
                  }

                  return true;
               }
            }
         }

         return false;
      }
   }

   private static List<BlockPos> standables(ClientLevel level, Room room, int loY, int hiY) {
      List<BlockPos> found = new ArrayList();

      for (int x = 0; x <= 30; x++) {
         for (int z = 0; z <= 30; z++) {
            for (int y = loY; y <= hiY; y++) {
               BlockPos world = room.toWorld(new BlockPos(x, y, z));
               if (world.equals(Etherwarps.support(level, world))) {
                  found.add(world);
               }
            }
         }
      }

      return found;
   }

   private boolean arrived() {
      return this.warpSentAtLandings < 0 ? true : EtherwarpHandler.landings() != this.warpSentAtLandings && EtherwarpHandler.settled();
   }

   private void travelTo(ClientLevel level, LocalPlayer self, WaterBoardPuzzle.Stop stop) {
      if (this.warpingTo != null) {
         if (!this.arrived() && this.clock() - this.warpSentTick < 40L) {
            return;
         }

         if (!this.arrived()) {
            this.note("a warp went to the etherwarp handler and never landed — the route log says whether it was ever fired");
         }

         Debug.log(
            "waterboard",
            "warp to "
               + this.warpingTo.toShortString()
               + " finished "
               + (
                  this.arrived()
                     ? ""
                     : "without landing (handler busy="
                        + EtherwarpHandler.isBusy()
                        + ", settled="
                        + EtherwarpHandler.settled()
                        + ", landings="
                        + EtherwarpHandler.landings()
                        + ") "
               )
               + "and we are still short - re-planning"
         );
         this.warpingTo = null;
         this.warpSentAtLandings = -1;
      }

      if (!EtherwarpHandler.isBusy()) {
         if (this.travelAttempts >= 4) {
            this.fail(
               "could not get within reach of a lever. You have your controls back.",
               "warps=" + this.travelAttempts + " lever=" + stop.lever() + " stand=" + stop.vantage().toShortString()
            );
         } else {
            BlockPos standing = self.blockPosition().below();
            Vec3 feet = feetOn(self, standing);
            if (stop.vantages().contains(standing)) {
               if (self.isShiftKeyDown()) {
                  EtherwarpHandler.standUpNow();
                  return;
               }

               boolean centred = Math.abs(self.getX() - (standing.getX() + 0.5)) <= 0.1 && Math.abs(self.getZ() - (standing.getZ() + 0.5)) <= 0.1;
               if (centred) {
                  this.fail(
                     "could not reach a lever from its spot. The room may not match its solution.",
                     "lever=" + stop.lever() + " standing=" + standing.toShortString()
                  );
                  return;
               }

               Debug.log("waterboard", "on a stand for the " + stop.lever() + " lever but off its centre, where its reach was measured - going to another");
            }

            for (BlockPos candidate : stop.vantages()) {
               if (!candidate.equals(standing)) {
                  Aim direct = hop(level, feet, candidate);
                  if (direct != null) {
                     this.sendWarp(
                        List.of(direct),
                        List.of(candidate),
                        List.of(feet),
                        candidate,
                        candidate.equals(stop.vantage())
                           ? "one hop"
                           : "one hop to the alternate stand " + candidate.toShortString() + ", the plan's pick was not visible from here"
                     );
                     return;
                  }
               }
            }

            Debug.log(
               "waterboard",
               "no single hop from "
                  + standing.toShortString()
                  + " to any of the "
                  + stop.vantages().size()
                  + " stand(s) for the "
                  + stop.lever()
                  + " lever — asking the room graph"
            );
            this.chainTo(level, self, standing, feet, stop);
         }
      }
   }

   private void chainTo(ClientLevel level, LocalPlayer self, BlockPos standing, Vec3 feet, WaterBoardPuzzle.Stop stop) {
      Room room = currentRoom();
      EtherGraph graph = room == null ? null : RoomGraphs.graph(room);
      WorldSlab slab = room == null ? null : RoomGraphs.slab(room);
      if (graph != null && slab != null && !graph.isEmpty()) {
         if (!this.graphWarm(graph)) {
            this.note("waiting for the room's warp graph to finish casting before it can reach the " + stop.lever() + " lever");
         } else if (stop != this.chainFailedStop || !standing.equals(this.chainFailedFrom) || this.clientTicks - this.chainFailedAt >= 20L) {
            long started = System.nanoTime();
            Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
            boolean blind = EtherPathfinder.blind(graph, slab, eye, standing);
            int lowest = Integer.MAX_VALUE;

            for (int node = 0; node < graph.nodeCount(); node++) {
               lowest = Math.min(lowest, graph.nodeY(node));
            }

            for (BlockPos candidate : stop.vantages()) {
               List<PathStep> steps = EtherPathfinder.findFrom(graph, slab, eye, standing, candidate, Options.DEFAULT);
               WaterBoardPuzzle.Chain chain = reaim(level, standing, feet, steps);
               if (chain != null) {
                  this.chainFailedStop = null;
                  this.chainFailedFrom = null;
                  long ms = (System.nanoTime() - started) / 1000000L;
                  this.sendWarp(
                     chain.aims(),
                     chain.targets(),
                     chain.feet(),
                     candidate,
                     chain.aims().size() + " hops to " + candidate.toShortString() + ", planned in " + ms + " ms"
                  );
                  return;
               }
            }

            long ms = (System.nanoTime() - started) / 1000000L;
            this.chainFailedStop = stop;
            this.chainFailedFrom = standing;
            this.chainFailedAt = this.clientTicks;
            String why = "no route to any of the "
               + stop.vantages().size()
               + " stand(s) for the "
               + stop.lever()
               + " lever, nearest "
               + stop.vantage().toShortString()
               + " "
               + (
                  lowest > stop.vantage().getY()
                     ? "— every one of the graph's "
                        + graph.nodeCount()
                        + " landing(s) is at y "
                        + lowest
                        + " or above and the stand is at y "
                        + stop.vantage().getY()
                        + ", so the room graph cannot reach the board at all"
                     : (
                        blind
                           ? "— from " + standing.toShortString() + " the graph can see no landing at all, so take a step and it will retry"
                           : "— the graph has " + graph.nodeCount() + " landing(s) and none of them chain there"
                     )
               );
            this.note(why);
            Debug.log("waterboard", why + " (searched in " + ms + " ms)");
         }
      } else {
         this.note("waiting for the room's warp graph before it can reach the " + stop.lever() + " lever");
         Debug.log(
            "waterboard", "no one-hop to the " + stop.lever() + " lever and the graph is not built yet — waiting (building=" + RoomGraphs.building() + ")"
         );
         RoomGraphs.ensure(room);
      }
   }

   private void note(String message) {
      if (this.noted.add(message)) {
         Logger.info("water board: " + message);
      }
   }

   private static Vec3 feetOn(LocalPlayer self, BlockPos standing) {
      return new Vec3(self.getX(), standing.getY() + 1, self.getZ());
   }

   private static WaterBoardPuzzle.Chain reaim(ClientLevel level, BlockPos standing, Vec3 startFeet, List<PathStep> steps) {
      List<Aim> aims = new ArrayList();
      List<BlockPos> targets = new ArrayList();
      List<Vec3> feet = new ArrayList();
      BlockPos at = standing;

      for (PathStep step : steps) {
         if (step.action() == Action.WARP) {
            BlockPos landing = step.target();
            Vec3 from = aims.isEmpty() ? startFeet : new Vec3(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
            Aim aim = landing.equals(at) ? null : hop(level, from, landing);
            if (aim == null) {
               return null;
            }

            aims.add(aim);
            targets.add(landing);
            feet.add(from);
            at = landing;
         }
      }

      return aims.isEmpty() ? null : new WaterBoardPuzzle.Chain(List.copyOf(aims), List.copyOf(targets), List.copyOf(feet));
   }

   private void sendWarp(List<Aim> aims, List<BlockPos> targets, List<Vec3> feet, BlockPos landing, String how) {
      int before = EtherwarpHandler.landings();
      if (!EtherwarpHandler.send(aims, targets, feet, null)) {
         Debug.log("waterboard", "warp handler refused a " + how + " to " + landing.toShortString() + " — it already has work");
      } else {
         this.warpingTo = landing;
         this.warpSentAtLandings = before;
         this.warpSentTick = this.clock();
         this.travelAttempts++;
         this.lastProgressAt = System.currentTimeMillis();
         Debug.log("waterboard", "warping to " + landing.toShortString() + " (" + how + ")");
         if ((AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled()) && (EtherwarpModule.I == null || !EtherwarpModule.I.isEnabled())) {
            EtherwarpHandler.lateTick();
            SilentSwap.applyPending();
         }
      }
   }

   private static boolean reaches(ClientLevel level, LocalPlayer self, BlockPos stand, BlockPos lever, double reach) {
      if (stand != null && lever != null) {
         Vec3 eyes = new Vec3(stand.getX() + 0.5, stand.getY() + 1 + 1.62, stand.getZ() + 0.5);
         Vec3 centre = Vec3.atCenterOf(lever);
         return eyes.distanceToSqr(centre) > reach * reach ? false : sees(level, self, eyes, lever, reach);
      } else {
         return false;
      }
   }

   private static boolean sees(ClientLevel level, LocalPlayer self, Vec3 eyes, BlockPos lever, double reach) {
      Vec3 target = leverAim(level, lever);
      Vec3 past = eyes.add(target.subtract(eyes).normalize().scale(Math.max(reach, eyes.distanceTo(target) + 0.5)));
      BlockHitResult clip = level.clip(new ClipContext(eyes, past, Block.OUTLINE, Fluid.NONE, self));
      return clip.getType() == Type.BLOCK && lever.equals(clip.getBlockPos());
   }

   private static Vec3 leverAim(ClientLevel level, BlockPos lever) {
      VoxelShape outline = level.getBlockState(lever).getShape(level, lever);
      return outline.isEmpty() ? Vec3.atCenterOf(lever) : outline.bounds().getCenter().add(lever.getX(), lever.getY(), lever.getZ());
   }

   static List<BlockPos> standsFor(ClientLevel level, LocalPlayer self, BlockPos lever, double reach) {
      Vec3 leverCentre = Vec3.atCenterOf(lever);
      List<BlockPos> found = new ArrayList();

      for (BlockPos pos : BlockPos.betweenClosed(lever.offset(-6, -5, -6), lever.offset(6, -1, 6))) {
         BlockPos candidate = pos.immutable();
         if (Etherwarps.support(level, candidate) != null && reaches(level, self, candidate, lever, reach)) {
            found.add(candidate);
         }
      }

      found.sort((a, b) -> Double.compare(leverCentre.distanceToSqr(Vec3.atCenterOf(a)), leverCentre.distanceToSqr(Vec3.atCenterOf(b))));
      return List.copyOf(found);
   }

   private void trace(LocalPlayer self, String lever, BlockPos at, double away, boolean inReach, long dueAt, long now) {
      if (Debug.on("waterboard")) {
         double tps = ServerClock.tps(2000L);
         Debug.log(
            "waterboard",
            String.format(
                  Locale.ROOT,
                  "%s%s lever=%s@%s %.2fb %s | tick=%d due=%s in=%s | warp=%s | aim=%.1f on=%d | tps=%s gap=%.0fms ping=%dms clock=%s",
                  this.phase,
                  this.phase == WaterBoardPuzzle.Phase.TIMED ? "(" + (this.index + 1) + "/" + this.timed.size() + ")" : "",
                  lever,
                  at.toShortString(),
                  away,
                  inReach ? "reachable" : "no",
                  now,
                  dueAt == Long.MIN_VALUE ? "now" : dueAt,
                  dueAt == Long.MIN_VALUE ? "-" : String.valueOf(dueAt - now),
                  this.warpingTo == null
                     ? (EtherwarpHandler.isBusy() ? "someone else's" : "none")
                     : this.warpingTo.toShortString() + (this.arrived() ? " landed" : " in flight"),
                  HumanAim.error(),
                  this.onTargetTicks,
                  tps < 0.0 ? "?" : String.format(Locale.ROOT, "%.1f", tps),
                  Math.max(0.0, ServerClock.msSinceTick()),
                  ping(),
                  this.serverClocked ? "server" : "client"
               )
               + (this.waterAckTicks < 0L ? "" : " ackRtt=" + this.waterAckTicks + "t")
         );
      }
   }

   private String routeLine() {
      StringBuilder line = new StringBuilder();

      for (WaterBoardPuzzle.Stop stop : this.route) {
         if (line.length() > 0) {
            line.append(" -> ");
         }

         line.append(stop.lever()).append('@').append(stop.vantage().toShortString());
      }

      return line.toString();
   }

   private String scheduleLine() {
      StringBuilder line = new StringBuilder();

      for (WaterBoardSolver$Pull pull : this.timed) {
         if (line.length() > 0) {
            line.append(", ");
         }

         line.append(pull.lever()).append('@').append(this.dueTick(pull));
      }

      return line.toString();
   }

   private void finish() {
      this.phase = WaterBoardPuzzle.Phase.CHEST;
      this.lastPullAt = this.clientTicks;
      this.stop();
      Debug.log("waterboard", "pulls complete at tick " + this.clock());
      Debug.log("waterboard", "slots at finish: " + this.slotLine() + (this.woolMoved ? "" : " (none of them moved all run)"));
      Logger.info("water board pulls done, flicks=" + (this.preflicks.size() + this.timed.size() + 1) + ", going for the chest");
   }

   private void openChest(Minecraft minecraft, ClientLevel level, LocalPlayer self, Room room) {
      holdingControls = false;
      long waited = this.clientTicks - this.lastPullAt;
      BlockPos chest = room.toWorld(CHEST);
      String gates = gateLine(level, room);
      boolean open = gatesOpen(level, room);
      if (!gates.equals(this.lastGates)) {
         this.lastGates = gates;
         Logger.info(
            "water board gates +" + waited + " ticks after the last pull: " + gates + " open=" + open + ", outlets purple..red " + outlets(level, room)
         );
      }

      boolean reach = inChestReach(self, chest);
      if (waited <= 300L && this.chestClicks < 3 && (this.chestClicks <= 0 || reach || this.clientTicks - this.chestClickAt < 10L)) {
         if (!reach) {
            if (this.chestClicks <= 0) {
               if (this.chestStop == null) {
                  this.chestStop = this.chestStands(level, room);
                  if (this.chestStop == null) {
                     this.settle(level, room, "nowhere to stand within reach of the chest");
                     return;
                  }
               }

               this.lastProgressAt = System.currentTimeMillis();
               HumanAim.release();
               this.travelTo(level, self, this.chestStop);
            }
         } else if (this.warpingTo == null || this.arrived()) {
            this.warpingTo = null;
            this.warpSentAtLandings = -1;
            boolean due = open ? this.chestClickAt < 0L || this.clientTicks - this.chestClickAt >= 10L : !this.chestTriedShut && waited >= 200L;
            if (due && this.hand.click(minecraft, self, chest, 5.25)) {
               this.chestClickAt = this.clientTicks;
               if (open) {
                  this.chestClicks++;
               } else {
                  this.chestTriedShut = true;
               }

               Logger.info(
                  "water board chest clicked with the gates " + (open ? "open" : "shut") + ", +" + waited + " ticks after the last pull, gates " + gates
               );
            }
         }
      } else {
         this.settle(
            level,
            room,
            this.chestClicks > 0 ? "chest clicked " + this.chestClicks + " time(s) with the gates open" : "the gates never all opened in 300 ticks"
         );
      }
   }

   private void settle(ClientLevel level, Room room, String how) {
      this.phase = WaterBoardPuzzle.Phase.DONE;
      this.doneAt = this.clientTicks;
      this.stop();
      Logger.info("water board finished, " + how + ", " + this.afterLine(level, room));
      if (this.chestClicks == 0) {
         Logger.info("water board around the chest, x 15: " + chestColumn(level, room));
      }

      Chat.success("Water Board: done.");
   }

   private static boolean inChestReach(LocalPlayer self, BlockPos chest) {
      return self.getEyePosition().distanceToSqr(Vec3.atCenterOf(chest)) <= 22.5625;
   }

   private WaterBoardPuzzle.Stop chestStands(ClientLevel level, Room room) {
      BlockPos chest = room.toWorld(CHEST);
      BlockPos best = room.toWorld(new BlockPos(15, 58, 22));
      List<BlockPos> stands = new ArrayList();

      for (BlockPos at : BlockPos.betweenClosed(room.toWorld(new BlockPos(11, 57, 18)), room.toWorld(new BlockPos(19, 59, 26)))) {
         BlockPos stand = at.immutable();
         Vec3 eye = new Vec3(stand.getX() + 0.5, stand.getY() + 1 + 1.62, stand.getZ() + 0.5);
         if (!(eye.distanceToSqr(Vec3.atCenterOf(chest)) > 22.5625)
            && !level.getBlockState(stand).getCollisionShape(level, stand).isEmpty()
            && level.getBlockState(stand.above()).getCollisionShape(level, stand.above()).isEmpty()
            && level.getBlockState(stand.above(2)).getCollisionShape(level, stand.above(2)).isEmpty()) {
            stands.add(stand);
         }
      }

      if (stands.isEmpty()) {
         return null;
      } else {
         stands.sort(Comparator.comparingDouble(standx -> standx.distSqr(best)));
         List<BlockPos> kept = List.copyOf(stands.subList(0, Math.min(10, stands.size())));
         Debug.log("waterboard", "chest stands " + kept.size() + ", nearest " + ((BlockPos)kept.get(0)).toShortString());
         return new WaterBoardPuzzle.Stop("chest", chest, (BlockPos)kept.get(0), kept, false, 0.0);
      }
   }

   private static boolean gatesOpen(ClientLevel level, Room room) {
      for (int y : GATE_ROWS) {
         for (int z = 15; z <= 19; z++) {
            BlockState state = level.getBlockState(room.toWorld(new BlockPos(15, y, z)));
            if (state.is(BlockTags.WOOL) || state.is(Blocks.MOVING_PISTON)) {
               return false;
            }
         }
      }

      return true;
   }

   private static String gateLine(ClientLevel level, Room room) {
      StringBuilder line = new StringBuilder();

      for (int y : GATE_ROWS) {
         line.append(line.isEmpty() ? "" : " ").append('y').append(y).append('=');

         for (int z = 15; z <= 19; z++) {
            BlockState state = level.getBlockState(room.toWorld(new BlockPos(15, y, z)));
            line.append(
               state.is(BlockTags.WOOL)
                  ? 'W'
                  : (state.is(Blocks.MOVING_PISTON) ? 'P' : (state.isAir() ? '-' : Character.toLowerCase(state.getBlock().getName().getString().charAt(0))))
            );
         }
      }

      return line.toString();
   }

   private static String chestColumn(ClientLevel level, Room room) {
      StringBuilder line = new StringBuilder();

      for (int y = 55; y <= 58; y++) {
         for (int z = 14; z <= 23; z++) {
            BlockState state = level.getBlockState(room.toWorld(new BlockPos(15, y, z)));
            if (!state.isAir()) {
               line.append(y).append(',').append(z).append('=').append(state.getBlock().getName().getString()).append(' ');
            }
         }
      }

      return line.toString().trim();
   }

   private String afterLine(ClientLevel level, Room room) {
      String holes = outlets(level, room);
      List<String> chests = new ArrayList();

      for (BlockPos at : BlockPos.betweenClosed(room.toWorld(new BlockPos(0, 50, 0)), room.toWorld(new BlockPos(30, 90, 30)))) {
         if (level.getBlockState(at).getBlock() instanceof ChestBlock) {
            chests.add(room.toRelative(at).toShortString());
         }
      }

      return this.clientTicks
         - this.lastPullAt
         + " ticks after the last pull: outlets purple..red "
         + holes
         + " (asked "
         + this.slots
         + "), chests in the room "
         + chests;
   }

   private static String outlets(ClientLevel level, Room room) {
      StringBuilder holes = new StringBuilder();

      for (int x : OUTLET_X) {
         holes.append((char)(level.getFluidState(room.toWorld(new BlockPos(x, 58, 26))).isEmpty() ? '-' : 'W'));
      }

      return holes.toString();
   }

   private String slotLine() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      StringBuilder line = new StringBuilder();

      for (int i = 0; i < this.woolPos.length; i++) {
         if (this.woolPos[i] != null) {
            String now = level == null ? "?" : level.getBlockState(this.woolPos[i]).getBlock().getName().getString();
            line.append(line.isEmpty() ? "" : ", ").append((String)WaterBoardSolver.WOOL_NAMES.get(i)).append('=').append(now);
            if (this.woolAtRead[i] != null && !this.woolAtRead[i].equals(now)) {
               line.append(" (was ").append(this.woolAtRead[i]).append(')');
            }
         }
      }

      return line.isEmpty() ? "not read" : line.toString();
   }

   private void fail(String why, String detail) {
      this.failedIn = this.phase;
      this.phase = WaterBoardPuzzle.Phase.FAILED;
      this.stop();
      Debug.log("waterboard", "run failed: " + why);
      Logger.warn("water board stopped, reason=" + why + (detail.isEmpty() ? "" : " " + detail));
      Chat.warn("Water Board stopped: " + why);
   }

   private static BlockPos leverPos(Room room, String lever) {
      BlockPos relative = (BlockPos)WaterBoardSolver.LEVERS.get(lever);
      return relative == null ? null : room.toWorld(relative);
   }

   private static Room currentRoom() {
      Room room = DungeonScanner.current();
      return room != null && "Water Board".equals(room.data().name()) ? room : null;
   }

   private static int patternOf(ClientLevel level, Room room) {
      if (level.getBlockState(room.toWorld(WaterBoardSolver.PATTERN_MARKER_TERRACOTTA)).is(Blocks.TERRACOTTA)) {
         return 0;
      } else if (level.getBlockState(room.toWorld(WaterBoardSolver.PATTERN_MARKER_EMERALD)).is(Blocks.EMERALD_BLOCK)) {
         return 1;
      } else {
         BlockState main = level.getBlockState(room.toWorld(WaterBoardSolver.PATTERN_MARKER));
         if (main.is(Blocks.DIAMOND_BLOCK)) {
            return 2;
         } else {
            return main.is(Blocks.QUARTZ_BLOCK) ? 3 : -1;
         }
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onRender(WorldOverlayEvent event) {
      if (!this.pulls.isEmpty() && Screens.worldOverlaysVisible()) {
         Room room = currentRoom();
         WorldRender$View view = WorldRender.camera();
         if (room != null && view != null) {
            WaterBoardPuzzle.Phase shown = this.phase == WaterBoardPuzzle.Phase.FAILED ? this.failedIn : this.phase;
            List<WaterBoardSolver$Pull> showing = shown == WaterBoardPuzzle.Phase.PREFLICK ? this.preflicks : this.timed;

            for (int i = this.index; i < Math.min(this.index + 3, showing.size()); i++) {
               WaterBoardSolver$Pull pull = (WaterBoardSolver$Pull)showing.get(i);
               BlockPos at = leverPos(room, pull.lever());
               if (at != null) {
                  int colour = i == this.index ? -11141291 : -22016;
                  WorldRender.blocks(view, List.of(at), colour, i == this.index ? 2.5F : 1.5F, i == this.index ? 0.3F : 0.1F);
                  WorldRender.label(view, this.label(pull), Vec3.atCenterOf(at).add(0.0, 0.8, 0.0), 0.9F, colour);
               }
            }

            if (shown == WaterBoardPuzzle.Phase.START || shown == WaterBoardPuzzle.Phase.IDLE) {
               BlockPos water = leverPos(room, "water");
               if (water != null) {
                  WorldRender.blocks(view, List.of(water), -11162881, 2.5F, 0.3F);
                  WorldRender.label(view, "start", Vec3.atCenterOf(water).add(0.0, 0.8, 0.0), 0.9F, -11162881);
               }
            }

            if (this.warpingTo != null) {
               WorldRender.blocks(view, List.of(this.warpingTo), -43521, 2.0F, 0.2F);
               WorldRender.label(view, "stand", Vec3.atCenterOf(this.warpingTo).add(0.0, 0.8, 0.0), 0.8F, -43521);
            }
         }
      }
   }

   private String label(WaterBoardSolver$Pull pull) {
      String name = pull.lever().replace("_block", "").replace('_', ' ');
      if (this.waterStartTick < 0L) {
         return pull.atSeconds() <= 0.0 ? name + " now" : String.format(Locale.ROOT, "%s @ %.1fs", name, pull.atSeconds());
      } else {
         return String.format(Locale.ROOT, "%s in %.1fs", name, Math.max(0.0, (this.dueTick(pull) - this.clock()) / 20.0));
      }
   }

   public static List<String> probe() {
      List<String> out = new ArrayList();
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null) {
         Room room = DungeonScanner.current();
         out.add("# AshFall Water Board survey");
         out.add(
            "room="
               + (room == null ? "none" : room.data().name())
               + " rotation="
               + (room == null ? "-" : String.valueOf(room.rotation()))
               + " clay="
               + (room != null && room.clayPos() != null ? room.clayPos().toShortString() : "-")
               + " located="
               + (room != null && room.located())
         );
         if (room != null && "Water Board".equals(room.data().name())) {
            BlockPos standing = self.blockPosition().below();
            Vec3 crouchedEye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
            out.add(
               "you at "
                  + self.blockPosition().toShortString()
                  + " standing on "
                  + standing.toShortString()
                  + " eye "
                  + String.format(Locale.ROOT, "%.2f,%.2f,%.2f", self.getEyePosition().x, self.getEyePosition().y, self.getEyePosition().z)
            );
            out.add("wand slot=" + EtherwarpHandler.wandSlot());
            EtherGraph graph = RoomGraphs.graph(room);
            WorldSlab slab = RoomGraphs.slab(room);
            boolean warm = graph != null && slab != null && !graph.isEmpty();
            out.add(
               "graph buildable="
                  + RoomGraphs.buildable(room)
                  + " built="
                  + warm
                  + (graph == null ? "" : " nodes=" + graph.nodeCount() + " edges=" + graph.edgeCount() + " complete=" + graph.complete())
                  + " stride=2"
                  + (warm ? " blindFromHere=" + EtherPathfinder.blind(graph, slab, crouchedEye, standing) : "")
            );
            out.add("pattern=" + patternOf(level, room));
            double reach = 4.5;
            PuzzleSolversModule solvers = PuzzleSolversModule.I;
            if (solvers != null) {
               reach = solvers.waterBoard.clickReach.get();
            }

            out.add("reach=" + String.format(Locale.ROOT, "%.2f", reach) + " standingEye=1.62 crouchedEye=1.27");
            double floorFeet = room.toWorld(new BlockPos(15, 59, 15)).getY() + 1;
            out.add(
               "board floor y=59 (feet at "
                  + (int)floorFeet
                  + ") you are "
                  + String.format(Locale.ROOT, "%.1f", self.getY() - floorFeet)
                  + "b above it, dropNeeded="
                  + (self.getY() > floorFeet + 0.5)
                  + " autoRouteRings="
                  + (AutoRouteModule.I == null ? 0 : AutoRouteModule.I.book().placed().size())
            );
            int onFloor = 0;
            int onFloorVisible = 0;
            int lower = 0;
            BlockPos best = null;

            for (BlockPos target : standables(level, room, 58, 71)) {
               boolean isFloor = target.getY() <= 59;
               if (isFloor) {
                  onFloor++;
               }

               if (!(target.getY() + 1 > self.getY() - 1.5)) {
                  lower++;
                  if (Etherwarps.aimAtVisible(level, self.position(), target) != null) {
                     if (isFloor) {
                        onFloorVisible++;
                     }

                     if (best == null || target.getY() < best.getY()) {
                        best = target;
                     }
                  }
               }
            }

            out.add(
               "descent: "
                  + lower
                  + " block(s) lower than you, of which "
                  + onFloor
                  + " are the board's own floor; oneHopFromYou="
                  + onFloorVisible
                  + " of those"
            );
            out.add("descent: lowest block you can warp to right now = " + (best == null ? "NONE — this is the stall" : best.toShortString()));
            BlockPos ring = room.toWorld(DROP_RING).below();
            BlockPos here = self.blockPosition().below();
            out.add(
               "route: start ring rel "
                  + DROP_RING.toShortString()
                  + " stands on "
                  + ring.toShortString()
                  + ", you are on "
                  + here.toShortString()
                  + (here.equals(ring) ? " (ON IT)" : " " + (hop(level, here, ring) == null ? "(no one-hop to it)" : "(one hop away)"))
            );
            BlockPos from = here.equals(ring) ? here : ring;

            for (BlockPos step : DROP_HOPS) {
               BlockPos target = room.toWorld(step);
               Aim aim = hop(level, from, target);
               out.add(
                  "route: "
                     + from.toShortString()
                     + " -> "
                     + target.toShortString()
                     + " rel "
                     + step.toShortString()
                     + " "
                     + (aim == null ? "NO HEADING" : String.format(Locale.ROOT, "%.5f/%.5f", aim.yaw(), aim.pitch()))
               );
               from = target;
            }

            out.add(
               "warp handler: busy="
                  + EtherwarpHandler.isBusy()
                  + " settled="
                  + EtherwarpHandler.settled()
                  + " landings="
                  + EtherwarpHandler.landings()
                  + "; autoRoute="
                  + (AutoRouteModule.I != null && AutoRouteModule.I.isEnabled())
                  + " etherwarpModule="
                  + (EtherwarpModule.I != null && EtherwarpModule.I.isEnabled())
            );
            out.add("");
            out.add("# levers: relative -> world, then every stand that passed reach + line of sight");

            for (Map$Entry<String, BlockPos> entry : WaterBoardSolver.LEVERS.entrySet()) {
               String lever = entry.getKey();
               BlockPos world = room.toWorld(entry.getValue());
               out.add(
                  lever
                     + " rel "
                     + entry.getValue().toShortString()
                     + " world "
                     + world.toShortString()
                     + " block="
                     + level.getBlockState(world).getBlock().getName().getString()
                     + " eyeDist="
                     + String.format(Locale.ROOT, "%.2f", Math.sqrt(self.getEyePosition().distanceToSqr(Vec3.atCenterOf(world))))
               );
               List<BlockPos> stands = standsFor(level, self, world, reach);
               out.add("  stands=" + stands.size() + (stands.isEmpty() ? "   <<< NONE. this lever is the failure" : ""));

               for (int i = 0; i < stands.size(); i++) {
                  BlockPos stand = (BlockPos)stands.get(i);
                  Vec3 eyes = new Vec3(stand.getX() + 0.5, stand.getY() + 1 + 1.62, stand.getZ() + 0.5);
                  boolean oneHop = hop(level, standing, stand) != null;
                  StringBuilder node = new StringBuilder("-");
                  if (warm) {
                     node.setLength(0);
                     node.append(graph.nodeAt(stand) >= 0 ? "node" : "notNode");
                     if (graph.nodeAt(stand) < 0) {
                        BlockPos near = graph.nearestNode(stand, at -> at.distSqr(stand) <= 9.0);
                        node.append(near == null ? "/noSnap" : "/snap" + near.toShortString());
                     }

                     if (!oneHop) {
                        node.append(EtherPathfinder.findFrom(graph, slab, crouchedEye, standing, stand, Options.DEFAULT).isEmpty() ? "/noChain" : "/chain");
                     }
                  }

                  out.add(
                     "  ["
                        + i
                        + "] "
                        + stand.toShortString()
                        + " clickDist="
                        + String.format(Locale.ROOT, "%.2f", Math.sqrt(eyes.distanceToSqr(Vec3.atCenterOf(world))))
                        + " oneHopFromYou="
                        + oneHop
                        + " graph="
                        + node
                  );
               }
            }

            out.add("");
            out.add("# cross-check, never used by the runner: the two bank stands the other client");
            out.add("# hard-codes are the middle lever of each wall, two blocks down. If every clickDist");
            out.add("# below is (ok), a fixed table would do what the search is doing.");

            for (String bank : List.of("gold_block", "emerald_block")) {
               BlockPos stand = room.toWorld((BlockPos)WaterBoardSolver.LEVERS.get(bank)).below(2);
               Vec3 eyes = new Vec3(stand.getX() + 0.5, stand.getY() + 1 + 1.62, stand.getZ() + 0.5);
               StringBuilder reaches = new StringBuilder();

               for (Map$Entry<String, BlockPos> entry : WaterBoardSolver.LEVERS.entrySet()) {
                  if (bank.equals(BANK_STAND.get(entry.getKey()))) {
                     double away = Math.sqrt(eyes.distanceToSqr(Vec3.atCenterOf(room.toWorld(entry.getValue()))));
                     reaches.append(' ')
                        .append(entry.getKey())
                        .append('=')
                        .append(String.format(Locale.ROOT, "%.2f", away))
                        .append(away <= reach ? "(ok)" : "(FAR)");
                  }
               }

               out.add(
                  "bank "
                     + bank
                     + " stand "
                     + stand.toShortString()
                     + " support="
                     + (Etherwarps.support(level, stand) != null)
                     + " oneHopFromYou="
                     + (hop(level, standing, stand) != null)
                     + " clickDist:"
                     + reaches
               );
            }

            out.add("");
            out.add("# wool slots");

            for (int i = 0; i < WaterBoardSolver.WOOL.size(); i++) {
               BlockPos wool = room.toWorld((BlockPos)WaterBoardSolver.WOOL.get(i));
               out.add(
                  "  "
                     + (String)WaterBoardSolver.WOOL_NAMES.get(i)
                     + " "
                     + wool.toShortString()
                     + " block="
                     + level.getBlockState(wool).getBlock().getName().getString()
               );
            }

            return out;
         } else {
            out.add("NOT in Water Board — stand inside the room and run this again");
            return out;
         }
      } else {
         out.add("not in a world");
         return out;
      }
   }

   private record Chain(List<Aim> aims, List<BlockPos> targets, List<Vec3> feet) {
   }

   private static enum Phase {
      IDLE,
      DROP,
      PREFLICK,
      START,
      TIMED,
      CHEST,
      DONE,
      FAILED;
   }

   private record Stop(String lever, BlockPos leverPos, BlockPos vantage, List<BlockPos> vantages, boolean timed, double at) {
   }
}
