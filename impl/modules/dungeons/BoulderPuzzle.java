package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.BoulderSolver;
import com.notmeower.client.impl.dungeon.puzzles.BoulderSolver$Push;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.Vec3;

public class BoulderPuzzle extends SubModule {
   public static final String DEBUG = "boulder";
   private final BooleanSetting auto = this.register(
      new BooleanSetting("Boulder Auto", false).describe("Walks to each box's button and presses it in order, then opens the chest.")
   );
   private final PuzzleHand hand = new PuzzleHand("boulder", "boulder");
   private static final double RANGE = 4.5;
   private static final int SETTLE_TICKS = 2;
   private static final int PUSH_WAIT_TICKS = 20;
   private static final int PRESSES = 3;
   private static final int CHEST_WAIT_TICKS = 40;
   private static final int CHEST_WINDOW_TICKS = 10;
   private static final int CHEST_CLICKS = 2;
   private static final int WALKS = 4;
   private Room activeRoom;
   private long board = -1L;
   private int settled;
   private List<BoulderSolver$Push> plan;
   private int step;
   private int pressTick = -1;
   private int presses;
   private long expected = -1L;
   private BlockPos walkingTo;
   private int walks;
   private int chestClickTick = -1;
   private int chestClicks;
   private boolean done;
   private boolean tickedBefore;

   boolean automatic() {
      return this.driven() || this.auto.get();
   }

   public BoulderPuzzle() {
      super("Boulder", true);
   }

   @Override
   protected void onEnable() {
      this.reset();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.reset();
   }

   private void reset() {
      this.stopWalk();
      this.activeRoom = null;
      this.board = -1L;
      this.settled = 0;
      this.plan = null;
      this.step = 0;
      this.pressTick = -1;
      this.presses = 0;
      this.expected = -1L;
      this.chestClickTick = -1;
      this.chestClicks = 0;
      this.done = false;
      this.hand.reset();
   }

   public void boardChanged() {
      this.reset();
   }

   public List<BoulderSolver$Push> resolvedPlan() {
      return this.plan;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      try {
         this.update();
      } catch (RuntimeException var3) {
         this.stopWalk();
         PuzzleSolversModule.reportOnce("boulder", var3);
      }
   }

   private void update() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      Room room = DungeonScanner.current();
      if (level != null && self != null && room != null && "Boulder".equals(room.data().name())) {
         if (this.activeRoom == null || !this.activeRoom.sameAs(room)) {
            this.reset();
            this.activeRoom = room;
            this.tickedBefore = PuzzleSolversModule.roomTicked(room);
         }

         long now = BoulderSolver.read((row, column) -> !level.getBlockState(room.toWorld(BoulderSolver.middle(row, column, 65))).isAir());
         if (now != this.board) {
            this.newReading(this.board, now);
            this.board = now;
            this.settled = 0;
         } else if (++this.settled >= 2 && this.automatic() && !this.done && minecraft.gameMode != null) {
            if (this.chestClickTick >= 0 && minecraft.screen instanceof AbstractContainerScreen) {
               self.closeContainer();
               this.done = true;
               this.stopWalk();
               Debug.chat("boulder", "opened the boulder chest");
            } else if (this.tickedBefore || !PuzzleSolversModule.roomTicked(room) || this.chestClickTick >= 0 && self.tickCount - this.chestClickTick < 10) {
               if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active() && PuzzleStarts.ready(room)) {
                  if (this.plan == null) {
                     Debug.state("boulder", "plan", "no way through this board");
                  } else {
                     if (this.step < this.plan.size()) {
                        this.press(minecraft, level, self, room, (BoulderSolver$Push)this.plan.get(this.step));
                     } else {
                        this.openChest(minecraft, level, self, room);
                     }
                  }
               }
            } else {
               this.done = true;
               this.stopWalk();
               Debug.chat("boulder", "the map ticked the room");
            }
         }
      } else {
         if (this.activeRoom != null) {
            this.reset();
         }
      }
   }

   private void newReading(long before, long now) {
      if (this.plan != null && this.step < this.plan.size() && now == this.expected) {
         Debug.log("boulder", "pushed " + this.plan.get(this.step) + ", " + (this.plan.size() - this.step - 1) + " to go");
         this.step++;
         this.pressTick = -1;
         this.presses = 0;
         this.expected = -1L;
         this.walks = 0;
      } else {
         long started = System.nanoTime();
         this.plan = BoulderSolver.solve(now);
         this.step = 0;
         this.pressTick = -1;
         this.presses = 0;
         this.expected = -1L;
         this.walks = 0;
         Logger.info(
            "boulder plan, "
               + (this.plan == null ? "none" : this.plan.size() + " press(es) " + this.plan)
               + (before == -1L ? "" : ", replanned")
               + ", us="
               + (System.nanoTime() - started) / 1000L
         );
      }
   }

   private void press(Minecraft minecraft, ClientLevel level, LocalPlayer self, Room room, BoulderSolver$Push push) {
      BlockPos button = room.toWorld(push.button());
      if (this.pressTick >= 0 && self.tickCount - this.pressTick < 20) {
         Debug.state("boulder", "press", "waiting for " + push + " to move");
      } else if (this.presses >= 3) {
         Logger.warn("boulder: " + this.presses + " presses of " + button.toShortString() + " for " + push + " moved nothing");
         this.done = true;
         this.stopWalk();
      } else {
         if (!(level.getBlockState(button).getBlock() instanceof ButtonBlock)) {
            Debug.state("boulder", "press", "no button at " + button.toShortString() + " for " + push);
         }

         Vec3 eye = SilentAim.sentEye(self);
         if (inStandCell(room, self, push) && PuzzleHand.inReach(self, button, 4.5) && PuzzleHand.lineOfSight(level, self, eye, button)) {
            this.stopWalk();
            if (this.hand.click(minecraft, self, button, 4.5)) {
               this.presses++;
               this.pressTick = self.tickCount;
               this.expected = push.apply(this.board);
            }
         } else {
            this.walkTo(stand(level, room, push));
         }
      }
   }

   private void openChest(Minecraft minecraft, ClientLevel level, LocalPlayer self, Room room) {
      BlockPos chest = room.toWorld(BoulderSolver.CHEST);
      if (!level.getBlockState(chest).is(Blocks.CHEST) && !level.getBlockState(chest).is(Blocks.TRAPPED_CHEST)) {
         Debug.state("boulder", "chest", "no chest at " + chest.toShortString() + " yet");
      } else if (this.chestClickTick < 0 || self.tickCount - this.chestClickTick >= 40) {
         if (this.chestClicks >= 2) {
            Logger.warn("boulder: clicked the chest at " + chest.toShortString() + " " + this.chestClicks + " times and no window came");
            this.done = true;
            this.stopWalk();
         } else if (PuzzleHand.inReach(self, chest, 4.5) && PuzzleHand.lineOfSight(level, self, SilentAim.sentEye(self), chest)) {
            this.stopWalk();
            if (this.hand.click(minecraft, self, chest, 4.5)) {
               this.chestClicks++;
               this.chestClickTick = self.tickCount;
            }
         } else {
            BlockPos onStep = room.toWorld(BoulderSolver.CHEST.offset(0, 0, -1));
            this.walkTo(standable(level, onStep) ? onStep : room.toWorld(new BlockPos(15, 64, 26)));
         }
      }
   }

   private static BlockPos stand(ClientLevel level, Room room, BoulderSolver$Push push) {
      int dx = push.dColumn();
      int dz = push.dRow();
      BlockPos front = push.button().offset(-dx, -1, -dz);

      for (BlockPos candidate : List.of(front, front.offset(-dx, 0, -dz), front.offset(dz, 0, dx), front.offset(-dz, 0, -dx), push.button().below())) {
         BlockPos world = room.toWorld(candidate);
         if (standable(level, world)) {
            return world;
         }
      }

      return room.toWorld(front);
   }

   private static boolean inStandCell(Room room, LocalPlayer self, BoulderSolver$Push push) {
      BlockPos at = room.toRelative(self.blockPosition());
      int column = Math.floorDiv(at.getX() - 5, 3);
      int row = Math.floorDiv(at.getZ() - 8, 3);
      return push.standRow() == -1 ? row < 0 && Math.abs(column - push.standColumn()) <= 1 : row == push.standRow() && column == push.standColumn();
   }

   private static boolean standable(ClientLevel level, BlockPos feet) {
      return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
         && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
         && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
   }

   private void walkTo(BlockPos stand) {
      if (!stand.equals(this.walkingTo) || !this.walkIsOurs()) {
         if (this.walks >= 4) {
            Logger.warn(
               "boulder: 4 walks to " + stand.toShortString() + " did not get it in reach" + (Autopilot.failure() == null ? "" : ", " + Autopilot.failure())
            );
            this.done = true;
            this.stopWalk();
         } else {
            this.walks++;
            if (PathfinderModule.I != null) {
               PathfinderModule.I.applyConfig();
            }

            this.walkingTo = stand;
            if (!Autopilot.goTo(stand, 0.5)) {
               Debug.log("boulder", "no walk to " + stand.toShortString());
            }
         }
      }
   }

   private void stopWalk() {
      if (this.walkIsOurs()) {
         Autopilot.stop();
      }

      this.walkingTo = null;
   }

   private boolean walkIsOurs() {
      return this.walkingTo != null && Autopilot.active() && this.walkingTo.equals(Autopilot.goal());
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      Room room = this.activeRoom;
      if (room != null && this.plan != null && this.step < this.plan.size() && !this.done && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            BlockPos button = room.toWorld(((BoulderSolver$Push)this.plan.get(this.step)).button());
            WorldRender.blocks(view, List.of(button), -11141291, 2.5F, 0.3F);
            WorldRender.label(view, "press", Vec3.atCenterOf(button).add(0.0, 0.8, 0.0), 1.0F, -11141291);
         }
      }
   }
}
