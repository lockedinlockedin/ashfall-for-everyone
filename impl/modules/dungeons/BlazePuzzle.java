package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.RoomGraphs;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.BlazeSolver;
import com.notmeower.client.impl.dungeon.puzzles.BlazeSolver$Readiness;
import com.notmeower.client.impl.dungeon.puzzles.BlazeSolver.Blaze;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.BlazePuzzle.1;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ShortbowPace;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BlazePuzzle extends SubModule {
   public static final String DEBUG = "blazepuzzle";
   private static final int RESCAN_TICKS = 10;
   public static final int CHEST_X = 7;
   public static final int CHEST_Y_UNDER_CLAY = 17;
   public static final int CHEST_Z = 27;
   private static final Pattern FAILED = Pattern.compile("PUZZLE FAIL!");
   private static final Pattern FORMATTING = Pattern.compile("§.");
   private static final int SEARCH_RETRY_TICKS = 20;
   private static final int MAX_ROUNDS = 6;
   private final BooleanSetting lineToNext = this.register(
      new BooleanSetting("Blaze Line To Next", true).describe("Draws a line from each blaze to the one after it.")
   );
   private final BooleanSetting auto = this.register(
      new BooleanSetting("Blaze Auto", false).describe("Shoots the blazes in order for you with a Terminator or a shortbow, warping between ledges.")
   );
   private final BooleanSetting chest = this.register(
      new BooleanSetting("Blaze Chest", true).describe("Warps you onto the chest at the top once the last blaze is down.")
   );
   private final NumberSetting shootSpeed = this.register(
      new NumberSetting("Blaze Shoot Speed", 8.0, 1.0, 10.0, 1.0)
         .describe("Shot speed from 1 (one a second) to 10 (four a second), capped by your bow's attack speed.")
   );
   private final BooleanSetting autoTravel = this.register(new BooleanSetting("Blaze Auto Travel", true).describe("Warps you onto each ledge to shoot from."));
   private final PuzzleHand hand = new PuzzleHand("blazepuzzle", "blaze");
   private final BlazeSolver$Readiness readiness = new BlazeSolver$Readiness();
   private List<Blaze<Integer>> order = List.of();
   private int ticks;
   private boolean armed;
   private boolean done;
   private BlazePuzzle.Phase phase = BlazePuzzle.Phase.IDLE;
   private BlockPos shootBlock;
   private int shootBlockFor = -1;
   private int searchedTick = -1;
   private int rounds;
   private boolean roundOpen;
   private boolean chestGraphFresh;
   private final Set<BlockPos> refused = new HashSet();
   private final Set<BlockPos> blockedRelays = new HashSet();
   private long lastShotMs;
   private boolean aiming;
   private BlockPos chestAt;
   private Blaze<Integer> lastShot;
   private static final long MISS_MS = 1200L;
   private static final long ROOM_WAIT_MS = 15000L;
   private int reshootRounds;
   private static final int RESHOOT_ROUNDS = 3;
   private BlockPos lastShotFrom;
   private final Map<Integer, Set<BlockPos>> missedFrom = new HashMap();
   private int chestScanTick = -1073741824;
   private String chestsLoggedFor;
   private static final int CHEST_SCAN_TICKS = 10;
   private static final int CHEST_SCAN_DEPTH = 50;
   private int chestClickTick = -1;
   private int chestClicks;
   private boolean chestWalk;
   private static final double CHEST_RANGE = 4.5;
   private static final int CHEST_SCREEN_TICKS = 10;
   private static final int CHEST_CLICKS = 2;

   boolean automatic() {
      return this.driven() || this.auto.get();
   }

   boolean waitingForRoom() {
      return this.armed && !this.done && this.phase == BlazePuzzle.Phase.CHEST && System.currentTimeMillis() - this.lastShotMs < 15000L;
   }

   public BlazePuzzle() {
      super("Blaze", true);
      this.show(this.chest, this.auto::get);
      this.show(this.shootSpeed, this.auto::get);
      this.show(this.autoTravel, this.auto::get);
      this.chest.revealedBy(this.auto);
      this.shootSpeed.revealedBy(this.auto);
      this.autoTravel.revealedBy(this.auto);
   }

   @Override
   protected void onEnable() {
      this.order = List.of();
      this.ticks = 0;
      this.resetRun();
   }

   @Override
   protected void onDisable() {
      this.resetRun();
   }

   private void resetRun() {
      this.armed = false;
      this.done = false;
      this.phase = BlazePuzzle.Phase.IDLE;
      this.shootBlock = null;
      this.shootBlockFor = -1;
      this.searchedTick = -1;
      this.startTravel();
      this.refused.clear();
      this.lastShotMs = 0L;
      this.lastShot = null;
      this.lastShotFrom = null;
      this.missedFrom.clear();
      this.chestAt = null;
      this.chestGraphFresh = false;
      this.chestClickTick = -1;
      this.chestClicks = 0;
      this.chestWalk = false;
      this.chestScanTick = -1073741824;
      this.reshootRounds = 0;
      this.readiness.reset();
      this.hand.reset();
      this.standDown();
   }

   private void startTravel() {
      this.rounds = 0;
      this.roundOpen = false;
      this.blockedRelays.clear();
   }

   private void standDown() {
      if (this.aiming) {
         SilentAim.release(this);
         this.aiming = false;
      }
   }

   public List<Blaze<Integer>> resolvedOrder() {
      return this.order;
   }

   public void scanNow() {
      this.order = this.scan();
   }

   public BlockPos resolvedShootBlock() {
      return this.shootBlock;
   }

   public String phaseName() {
      return this.done ? "DONE" : (this.armed ? this.phase.name() : "WAITING");
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.order = List.of();
      this.resetRun();
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.getMessage() != null && event.isFromServer()) {
         Room here = DungeonScanner.current();
         if (here != null && BlazeSolver.isBlazeRoom(here.data().name())) {
            if (FAILED.matcher(FORMATTING.matcher(event.getMessage()).replaceAll("")).find()) {
               Debug.log("blazepuzzle", "the puzzle was failed; the run starts over");
               this.resetRun();
            }
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      boolean scanned = false;
      if (++this.ticks >= 10) {
         this.ticks = 0;
         if (!this.automatic() || !this.armed) {
            try {
               this.order = this.scan();
               scanned = true;
            } catch (RuntimeException var5) {
               this.order = List.of();
               PuzzleSolversModule.reportOnce("blazepuzzle", var5);
            }
         }
      }

      if (this.automatic()) {
         try {
            this.drive(scanned);
         } catch (RuntimeException var4) {
            this.resetRun();
            PuzzleSolversModule.reportOnce("blazepuzzle", var4);
         }
      } else {
         if (this.armed || this.done) {
            this.resetRun();
         }
      }
   }

   private List<Blaze<Integer>> scan() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      Room room = DungeonScanner.current();
      if (level != null && room != null && BlazeSolver.isBlazeRoom(room.data().name())) {
         List<Blaze<Integer>> found = new ArrayList();

         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof ArmorStand stand) {
               long health = BlazeSolver.maxHealthOf(stand.getName().getString());
               if (health > 0L) {
                  found.add(new Blaze(stand.getId(), health));
               }
            }
         }

         List<Blaze<Integer>> sorted = BlazeSolver.order(found, room.data().name());
         Debug.log("blazepuzzle", "room=" + room.data().name() + " blazes=" + sorted.size());
         return sorted;
      } else {
         return List.of();
      }
   }

   private void drive(boolean scannedThisTick) {
      NavPlanner.tick();
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      Room room = DungeonScanner.current();
      if (level != null && self != null && minecraft.gameMode != null && room != null && BlazeSolver.isBlazeRoom(room.data().name())) {
         if (!this.done) {
            if (PuzzleStarts.ready(room)) {
               RoomGraphs.ensure(room);
               PuzzleHand.pumpWarps();
               if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
                  if (!this.armed) {
                     List<Blaze<Integer>> read = scannedThisTick ? this.order : this.scan();
                     this.order = read;
                     List<Long> healths = new ArrayList(read.size());

                     for (Blaze<Integer> blaze : read) {
                        healths.add(blaze.maxHealth());
                     }

                     if (!this.readiness.offer(healths)) {
                        Debug.state("blazepuzzle", "ready", read.size() + " blaze(s), stable for " + this.readiness.stableReads() + " of 3");
                        return;
                     }

                     this.armed = true;
                     this.phase = BlazePuzzle.Phase.IDLE;
                     Debug.chat(
                        "blazepuzzle",
                        "room ready: " + read.size() + " blazes, " + ("Lower Blaze".equals(room.data().name()) ? "strongest" : "weakest") + " first"
                     );
                  }

                  if (this.order.isEmpty() && this.phase != BlazePuzzle.Phase.CHEST) {
                     this.finish("no blazes left in the order");
                  } else {
                     switch (this.phase) {
                        case IDLE:
                           this.idle(level, self, room);
                           break;
                        case BOW_SWAP:
                           this.swapBow(self);
                           break;
                        case SHOOTING:
                           this.shoot(minecraft, level, self, room);
                           break;
                        case TELEPORTING:
                           this.teleport(level, self, room);
                           break;
                        case CHEST:
                           this.goToChest(level, self, room);
                     }
                  }
               }
            }
         }
      } else {
         if (this.armed || this.done) {
            Debug.log("blazepuzzle", "left the room; the run starts over");
            this.resetRun();
         }
      }
   }

   private void idle(ClientLevel level, LocalPlayer self, Room room) {
      Entity target = this.targetBlaze(level);
      if (target == null) {
         Debug.log("blazepuzzle", "no blaze under the next stand, skipping it");
         this.popTarget();
      } else {
         if (this.shootBlock == null || this.shootBlockFor != target.getId()) {
            if (this.searchedTick >= 0 && self.tickCount - this.searchedTick < 20 && this.shootBlockFor == target.getId()) {
               return;
            }

            this.searchedTick = self.tickCount;
            if (this.shootBlockFor != target.getId()) {
               this.refused.clear();
            }

            this.shootBlockFor = target.getId();
            Set<BlockPos> missed = (Set<BlockPos>)this.missedFrom.getOrDefault(target.getId(), Set.of());
            Set<BlockPos> skip = new HashSet(this.refused);
            skip.addAll(missed);
            this.shootBlock = BlazeShots.closestShootBlock(level, self, target, this.blazes(level), skip);
            if (this.shootBlock == null && !missed.isEmpty()) {
               this.missedFrom.remove(target.getId());
               this.shootBlock = BlazeShots.closestShootBlock(level, self, target, this.blazes(level), this.refused);
            }

            if (this.shootBlock == null) {
               Debug.state(
                  "blazepuzzle",
                  "ledge",
                  "no safe ledge to shoot the blaze at "
                     + target.blockPosition().toShortString()
                     + " from"
                     + (this.refused.isEmpty() ? "" : " that is not one of the " + this.refused.size() + " we could not reach")
                     + "; looking again shortly"
               );
               this.refused.clear();
               return;
            }

            this.startTravel();
            Debug.log("blazepuzzle", "shoot block " + this.shootBlock.toShortString() + " for the blaze at " + target.blockPosition().toShortString());
         }

         if (PuzzleHand.standingOn(self).equals(this.shootBlock)) {
            if (!this.roundOpen || this.hand.finished(self)) {
               if (this.roundOpen && !this.hand.landed() && EtherwarpHandler.isBusy()) {
                  EtherwarpHandler.cancel();
               }

               this.roundOpen = false;
               this.hand.arrived();
               this.phase = BlazePuzzle.Phase.BOW_SWAP;
            }
         } else if (!this.autoTravel.get()) {
            Debug.state("blazepuzzle", "stand", "stand on " + this.shootBlock.toShortString() + " and it fires");
         } else {
            this.standDown();
            PuzzleHand.pumpWarps();
            if (!this.travel(level, self, room, this.shootBlock)) {
               Debug.log("blazepuzzle", "could not get onto " + this.shootBlock.toShortString() + " in " + this.rounds + " round(s); looking for another ledge");
               this.refused.add(this.shootBlock);
               this.shootBlock = null;
               this.searchedTick = -1;
               this.startTravel();
               this.hand.reset();
            }
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private boolean travel(ClientLevel level, LocalPlayer self, Room room, BlockPos target) {
      if (this.roundOpen) {
         if (!this.hand.finished(self)) {
            return true;
         }

         this.roundOpen = false;
         if (PuzzleHand.standingOn(self).equals(target)) {
            this.hand.arrived();
            return true;
         }

         this.rounds++;
         boolean timedOut = !this.hand.landed();
         if (timedOut) {
            BlockPos stalled = this.hand.stalledLanding();
            if (stalled != null && !stalled.equals(target) && this.blockedRelays.add(stalled)) {
               Debug.log("blazepuzzle", "blocked relay " + stalled.toShortString() + " after its warp got no landing; routing around it");
            }
         }

         Debug.log(
            "blazepuzzle",
            "round "
               + this.rounds
               + " of 6 toward "
               + target.toShortString()
               + (timedOut ? " ran out of time" : " put the body on " + PuzzleHand.standingOn(self).toShortString())
               + "; planning again from here"
         );
         if (timedOut && EtherwarpHandler.isBusy()) {
            EtherwarpHandler.cancel();
         }

         this.hand.reset();
      }

      if (this.rounds >= 6) {
         return false;
      } else {
         switch (1.$SwitchMap$com$notmeower$client$impl$modules$dungeons$PuzzleHand$Travel[this.hand
            .travelByGraph(level, self, room, target, this.blockedRelays)
            .ordinal()]) {
            case 1:
               this.roundOpen = true;
            case 2:
            case 3:
            case 4:
            default:
               break;
            case 5:
               WorldSlab slab = RoomGraphs.slab(room);
               if (slab != null && slab.complete()) {
                  return false;
               }

               this.rounds++;
               break;
            case 6:
               this.rounds++;
         }

         return true;
      }
   }

   private void swapBow(LocalPlayer self) {
      EtherwarpHandler.standUpNow();
      if (self.isShiftKeyDown()) {
         Debug.state("blazepuzzle", "bow", "waiting for the warp crouch to come off");
      } else {
         Integer slot = Hotbar.slotOf(self, "Terminator");
         if (slot == null) {
            slot = Hotbar.slotOf(self, "Shortbow");
         }

         if (slot == null) {
            Debug.state("blazepuzzle", "bow", "no Terminator and no shortbow in the hotbar");
         } else {
            if (self.getInventory().getSelectedSlot() != slot) {
               self.getInventory().setSelectedSlot(slot);
               Debug.log("blazepuzzle", "bow selected in slot " + slot);
            }

            this.phase = BlazePuzzle.Phase.SHOOTING;
         }
      }
   }

   private void shoot(Minecraft minecraft, ClientLevel level, LocalPlayer self, Room room) {
      long now = System.currentTimeMillis();
      double speedDelay = 1000.0 - (this.shootSpeed.get() - 1.0) * 750.0 / 9.0;
      if (!(now - this.lastShotMs < Math.max(ShortbowPace.cooldownMs(self.getMainHandItem()), speedDelay))) {
         if (this.lastShot != null) {
            Entity previous = blazeOf(level, (Integer)this.lastShot.handle());
            if (previous != null && previous.isAlive()) {
               if (now - this.lastShotMs < 1200L) {
                  Debug.state("blazepuzzle", "shoot", "waiting for the last blaze shot to die first");
                  return;
               }

               Debug.log("blazepuzzle", "the blaze at " + previous.blockPosition().toShortString() + " outlived its arrow; shooting it again");
               if (this.lastShotFrom != null) {
                  ((Set)this.missedFrom.computeIfAbsent(previous.getId(), id -> new HashSet())).add(this.lastShotFrom);
               }

               List<Blaze<Integer>> again = new ArrayList(this.order.size() + 1);
               again.add(this.lastShot);
               again.addAll(this.order);
               this.order = List.copyOf(again);
               this.lastShot = null;
               this.standDown();
               this.shootBlock = null;
               this.shootBlockFor = -1;
               this.searchedTick = -1;
               this.startTravel();
               this.refused.clear();
               this.phase = BlazePuzzle.Phase.IDLE;
               return;
            }

            this.lastShot = null;
         }

         Entity target = this.targetBlaze(level);
         if (target != null && this.shootBlock != null) {
            if (!PuzzleHand.standingOn(self).equals(this.shootBlock)) {
               Debug.log(
                  "blazepuzzle",
                  "standing on "
                     + PuzzleHand.standingOn(self).toShortString()
                     + " and not on the shoot block "
                     + this.shootBlock.toShortString()
                     + "; getting back onto it before shooting"
               );
               this.standDown();
               this.phase = BlazePuzzle.Phase.IDLE;
            } else {
               EtherwarpHandler.standUpNow();
               if (self.isShiftKeyDown()) {
                  Debug.state("blazepuzzle", "shoot", "waiting for the warp crouch to come off");
               } else {
                  Vec3 from = BlazeShots.shootPos(this.shootBlock);
                  float[] look = RotationUtils.look(from, target.getBoundingBox().getCenter());
                  if (!SilentAim.set(RotationUtils.continuous(self, look[0]), look[1], this)) {
                     Debug.state("blazepuzzle", "shoot", "silent aim is held by " + SilentAim.holder());
                  } else {
                     this.aiming = true;
                     SharpShooter.use(minecraft, self, SilentAim.sentYaw(self), look[1]);
                     this.lastShotMs = System.currentTimeMillis();
                     Debug.chat(
                        "blazepuzzle",
                        "shot the blaze at "
                           + target.blockPosition().toShortString()
                           + " facing "
                           + String.format("%.1f %.1f", SilentAim.sentYaw(self), look[1])
                           + ", "
                           + (this.order.size() - 1)
                           + " to go"
                     );
                     this.lastShot = (Blaze<Integer>)this.order.get(0);
                     this.lastShotFrom = this.shootBlock;
                     this.popTarget();
                     if (this.order.isEmpty()) {
                        if (this.chest.get()) {
                           this.phase = BlazePuzzle.Phase.CHEST;
                        } else {
                           this.finish("every blaze shot");
                        }
                     } else {
                        this.phase = BlazePuzzle.Phase.TELEPORTING;
                     }
                  }
               }
            }
         } else {
            Debug.log("blazepuzzle", target == null ? "the blaze to shoot is gone" : "no shoot block");
            this.phase = BlazePuzzle.Phase.IDLE;
         }
      }
   }

   private void teleport(ClientLevel level, LocalPlayer self, Room room) {
      this.standDown();
      this.shootBlock = null;
      this.shootBlockFor = -1;
      this.searchedTick = -1;
      this.hand.reset();
      this.phase = BlazePuzzle.Phase.IDLE;
      this.idle(level, self, room);
   }

   private void goToChest(ClientLevel level, LocalPlayer self, Room room) {
      if (this.lastShot != null) {
         Entity last = blazeOf(level, (Integer)this.lastShot.handle());
         if (last != null && last.isAlive()) {
            if (System.currentTimeMillis() - this.lastShotMs >= 1200L) {
               Debug.log("blazepuzzle", "the last blaze outlived its arrow; shooting it again");
               if (this.lastShotFrom != null) {
                  ((Set)this.missedFrom.computeIfAbsent(last.getId(), id -> new HashSet())).add(this.lastShotFrom);
               }

               this.order = List.of(this.lastShot);
               this.lastShot = null;
               this.standDown();
               this.startTravel();
               this.phase = BlazePuzzle.Phase.IDLE;
               return;
            }
         } else {
            this.lastShot = null;
         }
      }

      this.standDown();
      if (this.chestAt == null) {
         this.chestAt = chestBlock(level, room);
         if (this.chestAt == null && self.tickCount - this.chestScanTick >= 10) {
            this.chestScanTick = self.tickCount;
            this.chestAt = this.scanForChest(level, room);
         }

         if (this.chestAt == null) {
            if (System.currentTimeMillis() - this.lastShotMs >= 1200L && this.reshootRounds < 3) {
               List<Blaze<Integer>> left = this.scan();
               if (!left.isEmpty()) {
                  this.reshootRounds++;
                  Debug.log("blazepuzzle", left.size() + " blaze(s) still up with no chest; shooting them again, round " + this.reshootRounds);
                  this.order = left;
                  this.startTravel();
                  this.phase = BlazePuzzle.Phase.IDLE;
                  return;
               }
            }

            Debug.state("blazepuzzle", "chest", "waiting for the final arrow to open the chest");
            return;
         }

         this.hand.reset();
         this.startTravel();
      }

      BlockPos chestStand = this.chestAt.below();
      Minecraft minecraft = Minecraft.getInstance();
      if (this.chestClickTick >= 0 && minecraft.screen instanceof AbstractContainerScreen) {
         self.closeContainer();
         this.finish("opened the chest");
      } else {
         boolean onIt = PuzzleHand.standingOn(self).equals(chestStand) || PuzzleHand.standingOn(self).equals(this.chestAt);
         if (!onIt && (this.hand.warping() || !PuzzleHand.inReach(self, this.chestAt, 4.5))) {
            if (!this.hand.warpOnto(level, self, chestStand) && !this.hand.warping()) {
               if (!this.chestGraphFresh) {
                  EtherGraph graph = RoomGraphs.graph(room);
                  if (graph != null && graph.nodeAt(chestStand) >= 0) {
                     this.chestGraphFresh = true;
                  } else {
                     this.chestGraphFresh = RoomGraphs.rebuild(room);
                     if (!this.chestGraphFresh) {
                        Debug.state("blazepuzzle", "chest", "waiting for the room's graph to be rebuilt with the chest in it");
                        return;
                     }
                  }
               }

               PuzzleHand.pumpWarps();
               if (this.chestWalk || !this.travel(level, self, room, chestStand)) {
                  if (this.chestWalk) {
                     if (!Autopilot.active()) {
                        this.finish("walked short of the chest at " + this.chestAt.toShortString());
                     }
                  } else {
                     BlockPos stand = PuzzleHand.reachStand(level, self, this.chestAt, 4.5);
                     this.chestWalk = stand != null && Autopilot.goTo(stand.above());
                     if (!this.chestWalk) {
                        BlockPos relative = room.toRelative(this.chestAt);
                        this.finish(
                           "no warp or walk to the chest at "
                              + this.chestAt.toShortString()
                              + " (room "
                              + relative.getX()
                              + ","
                              + this.chestAt.getY()
                              + ","
                              + relative.getZ()
                              + ")"
                              + (stand == null ? ", no floor in reach of it" : ", no walk to " + stand.toShortString() + " (" + Autopilot.failure() + ")")
                              + ", the body at "
                              + self.blockPosition().toShortString()
                        );
                     }
                  }
               }
            }
         } else {
            if (this.chestWalk) {
               Autopilot.stop();
               this.chestWalk = false;
            }

            if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
               if (this.chestClickTick >= 0 && self.tickCount - this.chestClickTick < 10) {
                  Debug.state("blazepuzzle", "chest", "waiting for the chest's window");
               } else if (this.chestClicks >= 2) {
                  this.finish("clicked the chest " + this.chestClicks + " times and no window came");
               } else {
                  if (this.hand.click(minecraft, self, this.chestAt, 4.5)) {
                     this.chestClicks++;
                     this.chestClickTick = self.tickCount;
                  }
               }
            }
         }
      }
   }

   private static BlockPos chestBlock(ClientLevel level, Room room) {
      BlockPos expected = room.toWorld(new BlockPos(7, room.clayPos().getY() - 17, 27));
      if (level.getBlockState(expected).is(Blocks.CHEST)) {
         return expected;
      } else {
         for (BlockPos near : BlockPos.betweenClosed(expected.offset(-1, -2, -1), expected.offset(1, 2, 1))) {
            if (level.getBlockState(near).is(Blocks.CHEST)) {
               Debug.log("blazepuzzle", "the chest is at " + near.toShortString() + ", not " + expected.toShortString());
               return near.immutable();
            }
         }

         return null;
      }
   }

   private BlockPos scanForChest(ClientLevel level, Room room) {
      List<BlockPos> chests = new ArrayList();
      MutableBlockPos at = new MutableBlockPos();
      int top = room.clayPos().getY();

      for (int x = 0; x <= 30; x++) {
         for (int z = 0; z <= 30; z++) {
            BlockPos column = room.toWorld(new BlockPos(x, 0, z));

            for (int y = top - 50; y <= top; y++) {
               at.set(column.getX(), y, column.getZ());
               if (level.getBlockState(at).is(Blocks.CHEST) || level.getBlockState(at).is(Blocks.TRAPPED_CHEST)) {
                  chests.add(at.immutable());
               }
            }
         }
      }

      if (chests.isEmpty()) {
         return null;
      } else {
         boolean higher = !"Lower Blaze".equals(room.data().name());
         BlockPos pick = (BlockPos)chests.get(0);

         for (BlockPos chest : chests) {
            if (higher ? chest.getY() > pick.getY() : chest.getY() < pick.getY()) {
               pick = chest;
            }
         }

         if (!room.data().name().equals(this.chestsLoggedFor)) {
            this.chestsLoggedFor = room.data().name();
            List<String> relative = new ArrayList();

            for (BlockPos chestx : chests) {
               BlockPos r = room.toRelative(chestx);
               relative.add(r.getX() + "," + chestx.getY() + "," + r.getZ() + " (clay y " + top + ")");
            }

            Logger.info("blaze arm found the chest(s) of " + room.data().name() + " at " + relative + ", taking " + pick.toShortString());
         }

         return pick;
      }
   }

   boolean finished() {
      return this.armed && this.done;
   }

   private void finish(String why) {
      if (this.chestWalk) {
         Autopilot.stop();
         this.chestWalk = false;
      }

      this.done = true;
      this.standDown();
      this.hand.reset();
      Debug.chat("blazepuzzle", "run done: " + why);
      Logger.info("blaze arm done: " + why);
   }

   private void popTarget() {
      if (!this.order.isEmpty()) {
         List<Blaze<Integer>> rest = new ArrayList(this.order.subList(1, this.order.size()));
         this.order = List.copyOf(rest);
         this.shootBlock = null;
         this.shootBlockFor = -1;
         this.searchedTick = -1;
         this.startTravel();
         this.refused.clear();
      }
   }

   private Entity targetBlaze(ClientLevel level) {
      return this.order.isEmpty() ? null : blazeOf(level, (Integer)((Blaze)this.order.get(0)).handle());
   }

   private List<Entity> blazes(ClientLevel level) {
      List<Entity> found = new ArrayList(this.order.size());

      for (Blaze<Integer> stand : this.order) {
         Entity blaze = blazeOf(level, (Integer)stand.handle());
         if (blaze != null) {
            found.add(blaze);
         }
      }

      return found;
   }

   private static Entity blazeOf(ClientLevel level, int standId) {
      Entity stand = level.getEntity(standId);
      if (stand == null) {
         return null;
      } else {
         Entity under = level.getEntity(standId - 1);
         if (under instanceof net.minecraft.world.entity.monster.Blaze) {
            return under;
         } else {
            Entity nearest = null;
            double nearestDistance = 9.0;

            for (Entity entity : level.entitiesForRendering()) {
               if (entity instanceof net.minecraft.world.entity.monster.Blaze) {
                  double distance = entity.distanceToSqr(stand);
                  if (distance < nearestDistance) {
                     nearestDistance = distance;
                     nearest = entity;
                  }
               }
            }

            return nearest;
         }
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (!this.order.isEmpty() && level != null && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            AABB previous = null;

            for (int i = 0; i < this.order.size(); i++) {
               Entity stand = level.getEntity((Integer)((Blaze)this.order.get(i)).handle());
               if (stand != null) {
                  AABB box = stand.getBoundingBox().inflate(0.5, 1.0, 0.5).move(0.0, -1.0, 0.0);

                  int colour = switch (i) {
                     case 0 -> -11141291;
                     case 1 -> -22016;
                     case 2 -> -43691;
                     default -> -1996488705;
                  };
                  WorldRender.box(view, box, colour, i == 0 ? 2.5F : 1.5F, i == 0 ? 0.2F : 0.08F);
                  if (this.lineToNext.get() && previous != null) {
                     WorldRender.line(view, previous.getCenter(), box.getCenter(), colour, 1.5F);
                  }

                  previous = box;
               }
            }

            if (this.armed && this.shootBlock != null) {
               WorldRender.blocks(view, List.of(this.shootBlock), -11141291, 2.0F, 0.2F);
            }
         }
      }
   }

   private static enum Phase {
      IDLE,
      BOW_SWAP,
      SHOOTING,
      TELEPORTING,
      CHEST;
   }
}
