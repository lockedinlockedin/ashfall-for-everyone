package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.PathfinderWarps.Hop;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.IceFillSolver;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class IceFillPuzzle extends SubModule {
   public static final String DEBUG = "icefill";
   private static final String ROOM = "Ice Fill";
   private static final boolean FAST_ROUTE = true;
   private static final Pattern FAILED = Pattern.compile("PUZZLE FAIL!|Oops! You stepped on the wrong block!|Don't move diagonally! Bad!");
   private static final Pattern FORMATTING = Pattern.compile("§.");
   private static final int OFF_WALK_GRACE = 10;
   private static final int START_RETRY_TICKS = 40;
   private static final int RECOVER_GIVE_UP_TICKS = 120;
   private static final int RECOVER_RANGE_SQR = 64;
   private static final int TELEPORT_SETTLE_TICKS = 20;
   private static final int WALK_FAILSAFE_HOLD_TICKS = 40;
   private static final int WALK_RESTORE_TICKS = 5;
   private final BooleanSetting auto = this.register(new BooleanSetting("Ice Fill Auto", false).describe("Completes the three floors using the selected mode."));
   private final BooleanSetting safeMode = this.register(
      new BooleanSetting("Ice Fill Safe Mode", false).describe("Hops one tile at a time, waiting for each landing before the next.")
   );
   private final BooleanSetting autoStart = this.register(new BooleanSetting("Ice Fill Auto Start", true).describe("Warps you onto the first tile to start."));
   static final String ETHERWARP = "Etherwarp";
   static final String WALK = "Walk";
   static final String TELEPORT = "Teleport";
   private final ModeSetting mode = this.register(
      new ModeSetting("Ice Fill Mode", "Etherwarp", "Etherwarp", "Walk", "Teleport")
         .describe("Etherwarps each tile, walks with the movement keys, or uses regular AOTE/AOTV teleports.")
   );
   private final NumberSetting speed = this.register(
      new NumberSetting("Speed", 0.0, 0.0, 10.0, 1.0, "t").describe("Extra ticks between teleports. 0 is fastest, 10 is slowest.")
   );
   private final PuzzleHand hand = new PuzzleHand("icefill", "ice fill");
   private static IceFillPuzzle walking;
   private List<BlockPos> walkPath = List.of();
   private Set<BlockPos> walkPuzzleTiles = Set.of();
   private int walkBaseY;
   private int walkIndex = -1;
   private int walkConfirmedIndex = -1;
   private int walkAwaitingIndex = -1;
   private boolean walkBoardUnsafe;
   private boolean walkRestartRequired;
   private int walkUnsafeSince = -1;
   private int walkRestoreTicks;
   private boolean walkLagPaused;
   private int walkStableTicks;
   private boolean walkSawHealthyClock;
   private List<BlockPos> walk = List.of();
   private Room solvedFor;
   private boolean solvedFast;
   private List<List<BlockPos>> floors = List.of();
   private int floor = -1;
   private int tile;
   private boolean done;
   private int offWalkSince = -1;
   private int startGaveUpTick = -1;
   private boolean recovering;
   private int recoverSince = -1;
   private boolean pathWarpOwned;
   private boolean pathWarpFinished;
   private String pathWarpFailure;
   private List<int[]> pathWarpTiles = List.of();
   private int teleportUseTick = -1;
   private long teleportUseServerTick;

   boolean automatic() {
      return this.driven() || this.auto.get();
   }

   public IceFillPuzzle() {
      super("Ice Fill", true);
      this.show(this.mode, this.auto::get);
      this.mode.revealedBy(this.auto);
      this.show(this.safeMode, () -> this.auto.get() && this.mode.is("Etherwarp"));
      this.show(this.autoStart, () -> this.auto.get() && !this.mode.is("Walk"));
      this.show(this.speed, () -> this.auto.get() && !this.mode.is("Walk"));
      this.safeMode.revealedBy(this.mode);
      this.autoStart.revealedBy(this.mode);
   }

   @Override
   protected void onEnable() {
      this.clear();
      walking = this;
   }

   @Override
   protected void onDisable() {
      this.clear();
      if (walking == this) {
         walking = null;
      }
   }

   private void clear() {
      this.walk = List.of();
      this.floors = List.of();
      this.walkPath = List.of();
      this.walkPuzzleTiles = Set.of();
      this.solvedFor = null;
      this.resetRun();
   }

   private void resetRun() {
      this.cancelPathWarp();
      this.clearTeleport();
      this.floor = -1;
      this.tile = 0;
      this.done = false;
      this.offWalkSince = -1;
      this.startGaveUpTick = -1;
      this.recovering = false;
      this.recoverSince = -1;
      this.walkIndex = -1;
      this.walkConfirmedIndex = -1;
      this.walkAwaitingIndex = -1;
      this.walkBoardUnsafe = false;
      this.walkRestartRequired = false;
      this.walkUnsafeSince = -1;
      this.walkRestoreTicks = 0;
      this.walkLagPaused = false;
      this.walkStableTicks = 0;
      this.walkSawHealthyClock = false;
      this.hand.reset();
   }

   private void cancelPathWarp() {
      if (this.pathWarpOwned) {
         PathfinderWarps.cancel();
      }

      this.pathWarpOwned = false;
      this.pathWarpFinished = false;
      this.pathWarpFailure = null;
      this.pathWarpTiles = List.of();
   }

   private void clearTeleport() {
      SilentAim.release(IceFillPuzzle.class);
      this.teleportUseTick = -1;
      this.teleportUseServerTick = 0L;
   }

   public List<BlockPos> resolvedWalk() {
      return this.walk;
   }

   public void scanNow() {
      this.solvedFor = null;
      this.read();
   }

   public void boardChanged() {
      this.clear();
   }

   public boolean runDone() {
      return this.done;
   }

   public String runProgress() {
      if (this.mode.is("Walk")) {
         return this.done
            ? "done"
            : (this.walkIndex < 0 ? "-" : "walk " + this.walkIndex + "/" + (this.walkPath.size() - 1) + " confirmed " + this.walkConfirmedIndex);
      } else {
         return this.floor < 0 ? "-" : this.floor + "/" + this.tile;
      }
   }

   public int walkIndex() {
      return this.walkIndex;
   }

   public int walkTiles() {
      return this.walkPath.size();
   }

   public boolean walkFailsafe() {
      return this.walkBoardUnsafe;
   }

   public void armWalkForTest(List<BlockPos> tiles) {
      this.walkPath = List.copyOf(tiles);
      this.walkPuzzleTiles = Set.copyOf(tiles);
      this.walkBaseY = tiles.isEmpty() ? 0 : ((BlockPos)tiles.get(0)).getY();
      this.walkIndex = -1;
      this.walkConfirmedIndex = -1;
      this.walkAwaitingIndex = -1;
      this.walkBoardUnsafe = false;
      this.walkRestartRequired = false;
      this.done = false;
      this.solvedFor = null;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.clear();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.getMessage() != null && event.isFromServer()) {
         Room here = DungeonScanner.current();
         if (here != null && "Ice Fill".equals(here.data().name())) {
            if (FAILED.matcher(FORMATTING.matcher(event.getMessage()).replaceAll("")).find()) {
               Debug.log("icefill", "the puzzle was failed; the run starts over");
               this.resetRun();
               if (this.mode.is("Walk")) {
                  this.walkBoardUnsafe = true;
                  this.walkRestartRequired = true;
                  LocalPlayer self = Minecraft.getInstance().player;
                  this.walkUnsafeSince = self == null ? 0 : self.tickCount;
               }
            }
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      try {
         this.read();
      } catch (RuntimeException var5) {
         this.clear();
         PuzzleSolversModule.reportOnce("icefill", var5);
      }

      if (this.automatic()) {
         Room here = DungeonScanner.current();
         if (here != null && "Ice Fill".equals(here.data().name()) && !PuzzleStarts.ready(here)) {
            this.cancelPathWarp();
            this.clearTeleport();
         } else {
            try {
               if (this.mode.is("Walk")) {
                  this.cancelPathWarp();
                  this.clearTeleport();
                  this.walkTick();
               } else if (this.mode.is("Teleport")) {
                  this.cancelPathWarp();
                  this.teleportWhenReady();
               } else {
                  this.clearTeleport();
                  this.hopWhenReady();
               }
            } catch (RuntimeException var4) {
               this.resetRun();
               PuzzleSolversModule.reportOnce("icefill", var4);
            }
         }
      } else {
         if (this.floor >= 0 || this.hand.warping() || this.done || this.walkIndex >= 0) {
            this.resetRun();
         }

         if (EtherwarpHandler.isBusy()) {
            PuzzleHand.pumpWarps();
         }
      }
   }

   @EventHandler
   private void onPacketSend(PacketSendEvent event) {
      if (this.pathWarpOwned && event.getPacket() instanceof ServerboundPlayerInputPacket input && PathfinderWarps.suppresses(input)) {
         event.cancel();
      }
   }

   private void walkTick() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null && this.walkPath.size() >= 2 && !this.done) {
         if (this.walkBoardUnsafe) {
            boolean restored = true;
            boolean reset = true;

            for (BlockPos stand : this.walkPuzzleTiles) {
               BlockState support = level.getBlockState(stand.below());
               if (!puzzleIce(support)) {
                  restored = false;
                  break;
               }

               reset &= support.is(Blocks.ICE);
            }

            if (restored && self.tickCount - this.walkUnsafeSince >= 5) {
               if (reset) {
                  this.walkRestartRequired = true;
               }

               int first = this.nextPuzzleTile(-1);
               int physical = IceFillWalk.progress(self, this.walkPath, -1);
               boolean canResume = !this.walkRestartRequired || physical == first;
               if (++this.walkRestoreTicks >= 5 && canResume) {
                  this.walkBoardUnsafe = false;
                  boolean restarted = this.walkRestartRequired;
                  this.walkRestartRequired = false;
                  this.walkUnsafeSince = -1;
                  this.walkRestoreTicks = 0;
                  if (restarted) {
                     this.walkIndex = -1;
                     this.walkConfirmedIndex = -1;
                  }

                  this.walkAwaitingIndex = -1;
                  Debug.log("icefill", restarted ? "the ice board reset; restarting from its first tile" : "the missing ice restored; resuming the walk");
               }
            } else {
               this.walkRestoreTicks = 0;
            }

            if (this.walkBoardUnsafe) {
               return;
            }
         }

         this.walkIndex = IceFillWalk.progress(self, this.walkPath, this.walkIndex);
         BlockPos feet = self.blockPosition();
         if (this.walkIndex >= 0 && self.onGround() && !onIce(level, feet) && (!this.walkPath.contains(feet) || this.walkPuzzleTiles.contains(feet))) {
            this.walkIndex = -1;
         }

         if (this.walkIndex < 0) {
            if (this.walkConfirmedIndex >= 0) {
               this.failWalk(self, "the player left the solved route", true);
            }
         } else {
            this.walkAwaitingIndex = -1;

            int expected;
            for (expected = this.nextPuzzleTile(this.walkConfirmedIndex);
               expected >= 0 && expected <= this.walkIndex;
               expected = this.nextPuzzleTile(this.walkConfirmedIndex)
            ) {
               BlockState support = level.getBlockState(((BlockPos)this.walkPath.get(expected)).below());
               if (!support.is(Blocks.PACKED_ICE)) {
                  if (!support.is(Blocks.ICE) || expected != this.walkIndex) {
                     this.failWalk(self, "tile " + expected + " was skipped or its ice disappeared", true);
                     return;
                  }

                  this.walkAwaitingIndex = expected;
                  break;
               }

               this.walkConfirmedIndex = expected;
            }

            if (expected >= 0) {
               BlockState nextSupport = level.getBlockState(((BlockPos)this.walkPath.get(expected)).below());
               if (!puzzleIce(nextSupport)) {
                  this.failWalk(self, "the next tile's ice disappeared at " + ((BlockPos)this.walkPath.get(expected)).toShortString(), false);
                  return;
               }
            }

            if (expected < 0 && this.walkConfirmedIndex >= 0) {
               this.done = true;
               Debug.chat("icefill", "walked every tile");
               return;
            } else {
               double tps = ServerClock.tps(1000L);
               if (tps >= 19.0) {
                  this.walkSawHealthyClock = true;
               }

               boolean hardDrop = this.walkSawHealthyClock && (ServerClock.stalled() || ServerClock.pinging() && tps >= 0.0 && tps <= 17.0);
               if (hardDrop) {
                  this.walkLagPaused = true;
                  this.walkStableTicks = 0;
               } else if (this.walkLagPaused) {
                  if (!ServerClock.stalled() && tps >= 19.0) {
                     if (++this.walkStableTicks >= 3) {
                        this.walkLagPaused = false;
                        this.walkStableTicks = 0;
                     }
                  } else {
                     this.walkStableTicks = 0;
                  }
               }

               Debug.state("icefill", "walk-clock", this.walkLagPaused ? "server slowed down; braking on the current tile" : "server clock healthy");
               return;
            }
         }
      }
   }

   private int nextPuzzleTile(int after) {
      for (int i = Math.max(0, after + 1); i < this.walkPath.size(); i++) {
         if (this.walkPuzzleTiles.contains(this.walkPath.get(i))) {
            return i;
         }
      }

      return -1;
   }

   private void failWalk(LocalPlayer self, String reason, boolean restartRequired) {
      if (!this.walkBoardUnsafe) {
         Debug.log("icefill", "walk failsafe: " + reason);
      }

      this.walkBoardUnsafe = true;
      this.walkRestartRequired |= restartRequired;
      this.walkUnsafeSince = self.tickCount;
      this.walkRestoreTicks = 0;
      this.walkAwaitingIndex = -1;
   }

   private static boolean puzzleIce(BlockState state) {
      return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE);
   }

   private static boolean onIce(ClientLevel level, BlockPos feet) {
      return level != null && puzzleIce(level.getBlockState(feet.below()));
   }

   public static Input inputOverride(Input current) {
      IceFillPuzzle part = walking;
      return part == null ? null : part.walkInput();
   }

   private Input walkInput() {
      if (this.active() && this.automatic() && !this.done && this.walkPath.size() >= 2) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         ClientLevel level = minecraft.level;
         if (self == null || level == null || minecraft.screen != null || self.hasContainerOpen() || BlockInteraction.active()) {
            return null;
         } else if (this.mode.is("Teleport")) {
            return this.teleportInFlight(self) ? Input.EMPTY : null;
         } else if (!this.mode.is("Walk")) {
            return null;
         } else if (this.walkBoardUnsafe) {
            return self.tickCount - this.walkUnsafeSince <= 40 ? IceFillWalk.brake(self) : null;
         } else if (this.walkLagPaused || this.walkAwaitingIndex >= 0) {
            return IceFillWalk.brake(self);
         } else {
            return this.walkIndex < 0 ? null : IceFillWalk.step(level, self, this.walkPath, this.walkIndex, this.walkBaseY);
         }
      } else {
         return null;
      }
   }

   private boolean teleportInFlight(LocalPlayer self) {
      return this.teleportUseTick >= 0 && self.tickCount - this.teleportUseTick <= Math.round(this.speed.get()) + 20L;
   }

   private static List<BlockPos> flatten(List<List<BlockPos>> floors) {
      List<BlockPos> path = new ArrayList();
      BlockPos previous = null;

      for (List<BlockPos> one : floors) {
         for (BlockPos tile : one) {
            if (previous == null) {
               path.add(tile);
            } else {
               connect(path, previous, tile);
            }

            previous = tile;
         }
      }

      return List.copyOf(path);
   }

   private static void connect(List<BlockPos> out, BlockPos from, BlockPos to) {
      int dx = to.getX() - from.getX();
      int dy = to.getY() - from.getY();
      int dz = to.getZ() - from.getZ();
      int steps = Math.max(Math.max(Math.abs(dx), Math.abs(dz)), Math.abs(dy));

      for (int i = 1; i <= steps; i++) {
         double t = (double)i / steps;
         out.add(new BlockPos(from.getX() + (int)Math.round(dx * t), from.getY() + (int)Math.round(dy * t), from.getZ() + (int)Math.round(dz * t)));
      }
   }

   private void read() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      Room room = DungeonScanner.current();
      if (level != null && room != null && "Ice Fill".equals(room.data().name())) {
         boolean fast = !this.automatic();
         if (this.solvedFor == null || !this.solvedFor.sameAs(room) || this.solvedFast != fast) {
            List<BlockPos> relative = IceFillSolver.solve(fast, probe -> level.getBlockState(room.toWorld(probe)).isAir());
            List<BlockPos> world = new ArrayList(relative.size());

            for (BlockPos at : relative) {
               world.add(room.toWorld(at));
            }

            this.walk = List.copyOf(world);
            this.floors = IceFillSolver.tilesByFloor(this.walk);
            this.walkPath = flatten(this.floors);
            Set<BlockPos> puzzleTiles = new HashSet();

            for (List<BlockPos> oneFloor : this.floors) {
               puzzleTiles.addAll(oneFloor);
            }

            this.walkPuzzleTiles = Set.copyOf(puzzleTiles);
            this.walkBaseY = !this.floors.isEmpty() && !((List)this.floors.get(0)).isEmpty() ? ((BlockPos)((List)this.floors.get(0)).get(0)).getY() : 0;
            if (this.solvedFor == null || !this.solvedFor.sameAs(room)) {
               this.resetRun();
            }

            this.solvedFor = room;
            this.solvedFast = fast;
            int tiles = 0;

            for (List<BlockPos> one : this.floors) {
               tiles += one.size();
            }

            Debug.log(
               "icefill",
               "walk=" + this.walk.size() + " points, " + this.floors.size() + " floor(s), " + tiles + " tiles" + (fast ? "" : " (easy route, for hopping)")
            );
         }
      } else {
         if (this.solvedFor != null) {
            this.clear();
         }
      }
   }

   private void teleportWhenReady() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && this.solvedFor != null && !this.floors.isEmpty() && !this.done) {
         PuzzleHand.pumpWarps();
         if (this.hand.warping()) {
            EtherwarpHandler.cancel();
            this.hand.reset();
         }

         if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
            if (EtherwarpHandler.shifted()) {
               EtherwarpHandler.standUpNow();
            } else {
               if (this.floor < 0) {
                  int[] standing = this.standingTile(self.blockPosition());
                  if (standing != null) {
                     this.floor = standing[0];
                     this.tile = standing[1];
                  } else if (!this.autoStart.get()) {
                     Debug.state("icefill", "teleport", "step onto any tile of the walk and it begins");
                     return;
                  }
               }

               int targetFloor = this.floor;
               int targetTile = this.tile + 1;
               if (this.floor < 0) {
                  targetFloor = 0;
                  targetTile = 0;
               } else if (targetTile >= ((List)this.floors.get(targetFloor)).size()) {
                  targetFloor++;
                  targetTile = 0;
               }

               BlockPos target = targetFloor < this.floors.size() ? (BlockPos)((List)this.floors.get(targetFloor)).get(targetTile) : null;
               if (target == null) {
                  int[] standing = this.standingTile(self.blockPosition());
                  if (standing != null && standing[0] == this.floor && standing[1] == this.tile) {
                     this.done = true;
                     this.clearTeleport();
                     Debug.chat("icefill", "every tile teleported");
                  } else {
                     long waited = ServerClock.pinging() ? ServerClock.ticks() - this.teleportUseServerTick : self.tickCount - this.teleportUseTick;
                     if (this.teleportUseTick >= 0 && waited >= 20L && !ServerClock.stalled()) {
                        Debug.log("icefill", "regular teleport chain did not finish; resyncing from the server position");
                        if (standing == null) {
                           this.floor = -1;
                           this.tile = 0;
                        } else {
                           this.floor = standing[0];
                           this.tile = standing[1];
                        }

                        SilentAim.release(IceFillPuzzle.class);
                        this.teleportUseTick = -1;
                        this.teleportUseServerTick = 0L;
                     }
                  }
               } else if (serverLagging()) {
                  Debug.state("icefill", "teleport-clock", "server slowed down; holding the current tile");
               } else {
                  Debug.state("icefill", "teleport-clock", "server clock healthy");
                  int delay = (int)Math.round(this.speed.get());
                  if (this.teleportUseTick < 0 || self.tickCount - this.teleportUseTick > delay) {
                     Integer slot = teleportSlot(self);
                     if (slot == null) {
                        Debug.state("icefill", "teleport", "no AOTE or AOTV in the hotbar");
                     } else if (SilentSwap.free()) {
                        Vec3 from = this.floor < 0 ? self.position() : Vec3.atBottomCenterOf((Vec3i)((List)this.floors.get(this.floor)).get(this.tile));
                        Aim fire = instantTransmissionAim(from, self.getEyeHeight(), target.below());
                        float yaw = SilentAim.heldBy(IceFillPuzzle.class)
                           ? RotationUtils.unwrap(fire.yaw(), SilentAim.yaw())
                           : RotationUtils.continuous(self, fire.yaw());
                        float pitch = fire.pitch();
                        if (!SilentAim.set(yaw, pitch, IceFillPuzzle.class)) {
                           Debug.state("icefill", "teleport", "waiting for " + SilentAim.holder() + " to release aim");
                        } else {
                           int sentFloor = targetFloor;
                           int sentTile = targetTile;
                           SilentSwap.useSlot(
                              slot,
                              "ice fill teleport",
                              () -> {
                                 if (minecraft.gameMode != null && minecraft.level != null && minecraft.player != null) {
                                    MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor)minecraft.gameMode;
                                    gameMode.ashfall$syncCarriedItem();
                                    gameMode.ashfall$startPrediction(
                                       minecraft.level, sequence -> new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, sequence, yaw, pitch)
                                    );
                                    this.floor = sentFloor;
                                    this.tile = sentTile;
                                    this.teleportUseTick = minecraft.player.tickCount;
                                    this.teleportUseServerTick = ServerClock.ticks();
                                    Debug.log("icefill", "regular teleport used toward " + target.toShortString());
                                 }
                              }
                           );
                           SilentSwap.applyPending();
                        }
                     }
                  }
               }
            }
         }
      } else {
         this.clearTeleport();
      }
   }

   static Aim instantTransmissionAim(Vec3 feet, double eyeHeight, BlockPos support) {
      double centreX = support.getX() + 0.5 - feet.x;
      double centreZ = support.getZ() + 0.5 - feet.z;
      double horizontalToCentre = Math.sqrt(centreX * centreX + centreZ * centreZ);
      double edgeX = horizontalToCentre < 1.0E-6 ? 0.0 : centreX / horizontalToCentre * 0.49;
      double edgeZ = horizontalToCentre < 1.0E-6 ? 0.0 : centreZ / horizontalToCentre * 0.49;
      double dx = centreX + edgeX;
      double dy = support.getY() + 1.02 - (feet.y + eyeHeight);
      double dz = centreZ + edgeZ;
      double horizontal = Math.sqrt(dx * dx + dz * dz);
      float yaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, horizontal)));
      return new Aim(yaw, pitch);
   }

   private static Integer teleportSlot(LocalPlayer self) {
      Integer slot = Hotbar.slotOfId(self, "ASPECT_OF_THE_VOID");
      if (slot == null) {
         slot = Hotbar.slotOfId(self, "ASPECT_OF_THE_END");
      }

      return slot != null ? slot : Hotbar.slotOf(self, "Aspect of the");
   }

   private static boolean serverLagging() {
      double tps = ServerClock.tps(1000L);
      return ServerClock.stalled() || ServerClock.pinging() && tps >= 0.0 && tps < 17.0;
   }

   private void hopWhenReady() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      Room room = this.solvedFor;
      if (level != null && self != null && room != null && !this.floors.isEmpty() && !this.done) {
         PuzzleHand.pumpWarps();
         this.pumpPathWarps();
         if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
            if (EtherwarpHandler.wandSlot(self) == null) {
               Debug.state("icefill", "hop", "no Aspect of the Void in the hotbar");
            } else {
               for (int i = 0; i < this.floors.size(); i++) {
                  if (level.getBlockState(((BlockPos)((List)this.floors.get(i)).get(0)).below()).isAir()) {
                     Debug.state("icefill", "hop", "floor " + i + " has no ice under its first tile yet");
                     return;
                  }
               }

               if (this.recovering) {
                  this.stepRecovery(level, self, room);
               } else {
                  if (this.floor < 0) {
                     int[] at = this.standingTile(self.blockPosition());
                     if (at == null) {
                        if (!this.autoStart.get()) {
                           Debug.state("icefill", "hop", "step onto any tile of the walk and it begins");
                           return;
                        }

                        this.startTravel(level, self, room);
                        return;
                     }

                     this.floor = at[0];
                     this.tile = at[1];
                     this.offWalkSince = -1;
                     this.startGaveUpTick = -1;
                     this.hand.arrived();
                     Debug.log(
                        "icefill",
                        "on floor "
                           + this.floor
                           + " tile "
                           + this.tile
                           + ", "
                           + (((List)this.floors.get(this.floor)).size() - 1 - this.tile)
                           + " tile(s) left on it"
                     );
                  }

                  if (this.pathWarpOwned) {
                     int landed = Math.min(PathfinderWarps.landedCount(), this.pathWarpTiles.size());
                     if (landed > 0) {
                        int[] confirmed = (int[])this.pathWarpTiles.get(landed - 1);
                        this.floor = confirmed[0];
                        this.tile = confirmed[1];
                     }

                     if (this.offWalkDuringRun(self)) {
                        PathfinderWarps.cancel();
                        this.pathWarpOwned = false;
                        this.pathWarpTiles = List.of();
                        this.handleOffWalk(self.blockPosition());
                        return;
                     }

                     if (PathfinderWarps.holdsHands() || !this.pathWarpFinished) {
                        return;
                     }

                     String failure = this.pathWarpFailure;
                     this.pathWarpOwned = false;
                     this.pathWarpFinished = false;
                     this.pathWarpFailure = null;
                     this.pathWarpTiles = List.of();
                     if (failure != null) {
                        Debug.log("icefill", "the tile chain stopped: " + failure + "; resyncing from the server position");
                     }
                  }

                  if (this.hand.warping()) {
                     if (this.offWalkDuringRun(self)) {
                        EtherwarpHandler.cancel();
                        this.handleOffWalk(self.blockPosition());
                        return;
                     }

                     if (!this.hand.finished(self)) {
                        return;
                     }

                     this.hand.arrived();
                  }

                  if (this.resync(self)) {
                     List<BlockPos> stands = new ArrayList();
                     List<int[]> standAt = new ArrayList();
                     int onFloor = this.floor;
                     int onTile = this.tile;
                     int limit = this.safeMode.get() ? 1 : Integer.MAX_VALUE;

                     while (stands.size() < limit) {
                        if (onTile + 1 < ((List)this.floors.get(onFloor)).size()) {
                           onTile++;
                        } else {
                           if (onFloor + 1 >= this.floors.size()) {
                              break;
                           }

                           onFloor++;
                           onTile = 0;
                        }

                        stands.add(((BlockPos)((List)this.floors.get(onFloor)).get(onTile)).below());
                        standAt.add(new int[]{onFloor, onTile});
                     }

                     if (stands.isEmpty()) {
                        this.done = true;
                        this.hand.reset();
                        Debug.chat("icefill", "every tile hopped");
                     } else {
                        BlockPos fromBlock = ((BlockPos)((List)this.floors.get(this.floor)).get(this.tile)).below();
                        List<Hop> hops = new ArrayList(stands.size());
                        BlockPos at = fromBlock;

                        for (BlockPos stand : stands) {
                           Aim aim = PuzzleHand.hopTo(level, at, stand);
                           if (aim == null) {
                              break;
                           }

                           Vec3 eye = hops.isEmpty() ? self.position().add(0.0, 1.27, 0.0) : null;
                           hops.add(new Hop(aim, at, stand, Vec3.atCenterOf(stand), eye));
                           at = stand;
                        }

                        if (!hops.isEmpty()) {
                           List<int[]> sentTiles = List.copyOf(standAt.subList(0, hops.size()));
                           this.pathWarpFinished = false;
                           this.pathWarpFailure = null;
                           if (PathfinderWarps.send(List.copyOf(hops), 1, (int)Math.round(this.speed.get()), failure -> {
                              this.pathWarpFailure = failure;
                              this.pathWarpFinished = true;
                           })) {
                              this.pathWarpOwned = true;
                              this.pathWarpTiles = sentTiles;
                              Debug.log("icefill", hops.size() + " hop(s) queued at one per server tick");
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void pumpPathWarps() {
      if (this.pathWarpOwned && !WorldWarps.running() && (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled())) {
         PathfinderWarps.tick();
         SilentSwap.applyPending();
      }
   }

   private boolean offWalkDuringRun(LocalPlayer self) {
      if (this.standingTile(self.blockPosition()) != null) {
         this.offWalkSince = -1;
         return false;
      } else if (this.offWalkSince < 0) {
         this.offWalkSince = self.tickCount;
         return false;
      } else {
         return self.tickCount - this.offWalkSince >= 10;
      }
   }

   private boolean resync(LocalPlayer self) {
      BlockPos feet = self.blockPosition();
      int[] at = this.tileAt(feet);
      if (at == null) {
         if (this.offWalkSince < 0) {
            this.offWalkSince = self.tickCount;
         }

         if (self.tickCount - this.offWalkSince < 10) {
            Debug.state("icefill", "hop", "standing on " + feet.toShortString() + ", which is no tile of the walk — waiting for the server to catch up");
            return false;
         } else {
            this.handleOffWalk(feet);
            return false;
         }
      } else {
         this.offWalkSince = -1;
         if (at[0] != this.floor || at[1] != this.tile) {
            Debug.log(
               "icefill", "the server put us on floor " + at[0] + " tile " + at[1] + ", not " + this.floor + "/" + this.tile + " — carrying on from there"
            );
            this.floor = at[0];
            this.tile = at[1];
         }

         return true;
      }
   }

   private void handleOffWalk(BlockPos feet) {
      BlockPos nearest = this.nearestTile(feet);
      if (nearest != null && !(nearest.distSqr(feet) > 64.0)) {
         this.recovering = true;
         this.offWalkSince = -1;
         this.startGaveUpTick = -1;
         this.hand.reset();
         Debug.chat("icefill", "off the walk at " + feet.toShortString() + " (a slip); warping back onto " + nearest.toShortString());
      } else {
         Debug.chat("icefill", "off the walk at " + feet.toShortString() + " and far from it; the run starts over");
         this.resetRun();
      }
   }

   private void stepRecovery(ClientLevel level, LocalPlayer self, Room room) {
      int[] at = this.tileAt(self.blockPosition());
      if (at != null) {
         this.floor = at[0];
         this.tile = at[1];
         this.offWalkSince = -1;
         this.startGaveUpTick = -1;
         this.recoverSince = -1;
         this.recovering = false;
         this.hand.arrived();
         Debug.log("icefill", "back on the walk at floor " + this.floor + " tile " + this.tile + "; carrying on");
      } else {
         if (this.recoverSince < 0) {
            this.recoverSince = self.tickCount;
         } else if (self.tickCount - this.recoverSince >= 120) {
            Debug.chat("icefill", "could not warp back onto the walk in 120 ticks; starting over");
            this.resetRun();
            return;
         }

         if (!this.hand.warping()) {
            if (this.hand.warpAttempts() >= 4) {
               if (this.startGaveUpTick < 0) {
                  this.startGaveUpTick = self.tickCount;
               }

               if (self.tickCount - this.startGaveUpTick < 40) {
                  return;
               }

               this.startGaveUpTick = -1;
               this.hand.reset();
            }

            BlockPos nearest = this.nearestTile(self.blockPosition());
            if (nearest != null) {
               this.hand.travelTo(level, self, room, nearest.below());
            }
         }
      }
   }

   private BlockPos nearestTile(BlockPos feet) {
      BlockPos best = null;
      double bestSqr = Double.MAX_VALUE;

      for (List<BlockPos> one : this.floors) {
         for (BlockPos t : one) {
            double d = t.distSqr(feet);
            if (d < bestSqr) {
               bestSqr = d;
               best = t;
            }
         }
      }

      return best;
   }

   private int[] tileAt(BlockPos feet) {
      if (!onIce(Minecraft.getInstance().level, feet)) {
         return null;
      } else {
         for (int f = Math.max(this.floor, 0); f < this.floors.size(); f++) {
            List<BlockPos> one = (List<BlockPos>)this.floors.get(f);

            for (int t = f == this.floor ? Math.max(this.tile, 0) : 0; t < one.size(); t++) {
               if (((BlockPos)one.get(t)).equals(feet)) {
                  return new int[]{f, t};
               }
            }
         }

         for (int f = 0; f < this.floors.size(); f++) {
            List<BlockPos> one = (List<BlockPos>)this.floors.get(f);

            for (int tx = 0; tx < one.size(); tx++) {
               if (((BlockPos)one.get(tx)).equals(feet)) {
                  return new int[]{f, tx};
               }
            }
         }

         return null;
      }
   }

   private void startTravel(ClientLevel level, LocalPlayer self, Room room) {
      if (this.hand.warpAttempts() >= 4 && !this.hand.warping()) {
         if (this.startGaveUpTick < 0) {
            this.startGaveUpTick = self.tickCount;
            Debug.state("icefill", "hop", "could not reach the first tile in 4 warps; trying again shortly");
         }

         if (self.tickCount - this.startGaveUpTick < 40) {
            return;
         }

         this.startGaveUpTick = -1;
         this.hand.reset();
      }

      this.hand.travelTo(level, self, room, ((BlockPos)((List)this.floors.get(0)).get(0)).below());
   }

   private int[] standingTile(BlockPos feet) {
      if (!onIce(Minecraft.getInstance().level, feet)) {
         return null;
      } else {
         for (int f = 0; f < this.floors.size(); f++) {
            List<BlockPos> one = (List<BlockPos>)this.floors.get(f);

            for (int t = 0; t < one.size(); t++) {
               if (((BlockPos)one.get(t)).equals(feet)) {
                  return new int[]{f, t};
               }
            }
         }

         return null;
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.walk.size() >= 2 && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            List<Vec3> points = new ArrayList(this.walk.size());

            for (BlockPos at : this.walk) {
               points.add(new Vec3(at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5));
            }

            WorldRender.line(view, points, -11141291, 2.0F);
         }
      }
   }
}
