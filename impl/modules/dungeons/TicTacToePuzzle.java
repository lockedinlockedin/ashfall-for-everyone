package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.TicTacToeSolver;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class TicTacToePuzzle extends SubModule {
   static final int ROOM_MAP_ID = 30876;
   static final int OUR_MAP_ID = 30877;
   static final BlockPos TOP_LEFT = new BlockPos(8, 72, 17);
   private static final int CLICK_INTERVAL_TICKS = 10;
   private static final int BLOCK_CLICKS_BEFORE_ENTITY = 2;
   public static final String DEBUG = "tictactoe";
   private static final String ROOM = "Tic Tac Toe";
   private static final double SEARCH = 30.0;
   private static final int RESCAN_TICKS = 10;
   private final BooleanSetting showBoard = this.register(
      new BooleanSetting("Tic Tac Toe Board", false).describe("Outlines every square, not just the one to click.")
   );
   private final BooleanSetting autoClick = this.register(
      new BooleanSetting("Tic Tac Toe Auto Click", false).describe("Clicks the square for you whenever it is your move.")
   );
   private final NumberSetting range = this.register(
      new NumberSetting("Tic Tac Toe Range", 6.0, 3.0, 8.0, 0.1, "b").describe("How far away the square can be and still be clicked.")
   );
   private final PuzzleHand hand = new PuzzleHand("tictactoe", "tic tac toe");
   private ItemFrame[] grid;
   private BlockPos[] squares;
   private int move = -1;
   private String theirs;
   private String ours;
   private int ticks;
   private String clickedBoard;
   private int clicksOnBoard;
   private int lastClickTick = -1;
   private boolean solvedHeard;
   private int chestSince = -1;
   private boolean chestDone;
   private BlockPos chestAt;
   private BlockPos chestStand;
   private boolean chestWalk;
   private boolean chestWalkAsked;
   private int chestClickTick = -1;
   private int chestClicks;
   private static final int CHEST_SEARCH = 8;
   private static final double CHEST_RANGE = 4.5;
   private static final int CHEST_SCREEN_TICKS = 10;
   private static final int CHEST_CLICKS = 2;
   private static final int CHEST_GIVE_UP_TICKS = 100;
   private String lastBoard;
   private String[] kinds;

   boolean automatic() {
      return this.driven() || this.autoClick.get();
   }

   public TicTacToePuzzle() {
      super("Tic Tac Toe", true);
      this.show(this.range, this.autoClick::get);
      this.range.revealedBy(this.autoClick);
   }

   @Override
   protected void onEnable() {
      this.clear();
   }

   @Override
   protected void onDisable() {
      this.clear();
   }

   private void clear() {
      this.grid = null;
      this.kinds = null;
      this.move = -1;
      this.theirs = null;
      this.ours = null;
      this.ticks = 0;
      this.clickedBoard = null;
      this.clicksOnBoard = 0;
      this.lastClickTick = -1;
      this.chestSince = -1;
      this.chestDone = false;
      this.solvedHeard = false;
      this.chestAt = null;
      this.chestStand = null;
      this.chestWalk = false;
      this.chestWalkAsked = false;
      this.chestClickTick = -1;
      this.chestClicks = 0;
      this.hand.reset();
   }

   public int resolvedMove() {
      return this.move;
   }

   public BlockPos resolvedSquare() {
      return this.move >= 0 && this.squares != null && this.move < this.squares.length ? this.squares[this.move] : null;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.clear();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (++this.ticks >= 10) {
         this.ticks = 0;

         try {
            this.read();
         } catch (RuntimeException var4) {
            this.clear();
            PuzzleSolversModule.reportOnce("tictactoe", var4);
         }
      }

      if (this.automatic()) {
         try {
            this.clickWhenDue();
            this.takeChest();
         } catch (RuntimeException var3) {
            PuzzleSolversModule.reportOnce("tictactoe", var3);
         }
      }
   }

   boolean chestPending() {
      return this.automatic() && this.chestSince >= 0 && !this.chestDone;
   }

   private void takeChest() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      Room room = DungeonScanner.current();
      if (self != null && level != null && !this.chestDone && room != null && "Tic Tac Toe".equals(room.data().name())) {
         if (this.chestSince < 0) {
            if (!this.solvedHeard && !PuzzleSolversModule.roomTicked(room) && !this.boardFull()) {
               return;
            }

            this.chestSince = self.tickCount;
         }

         if (this.chestClickTick >= 0 && minecraft.screen instanceof AbstractContainerScreen) {
            self.closeContainer();
            this.chestDone = true;
            Logger.info("tic tac toe opened its chest at " + this.chestAt.toShortString());
         } else if (self.tickCount - this.chestSince > 100) {
            this.chestDone = true;
            if (this.chestWalk) {
               Autopilot.stop();
               this.chestWalk = false;
            }

            Logger.info(
               this.chestAt == null ? "tic tac toe found no chest by the board" : "tic tac toe could not open its chest at " + this.chestAt.toShortString()
            );
         } else if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
            if (this.chestAt == null) {
               BlockPos middle = room.toWorld(TOP_LEFT.offset(0, -1, -1));
               double best = Double.MAX_VALUE;

               for (BlockPos at : BlockPos.betweenClosed(middle.offset(-8, -3, -8), middle.offset(8, 3, 8))) {
                  if (level.getBlockState(at).is(Blocks.CHEST) && at.distSqr(middle) < best) {
                     best = at.distSqr(middle);
                     this.chestAt = at.immutable();
                  }
               }

               if (this.chestAt == null) {
                  Debug.state("tictactoe", "chest", "waiting for the chest to come up by the board");
                  return;
               }
            }

            if (!this.hand.warping() && PuzzleHand.inReach(self, this.chestAt, 4.5)) {
               if (this.chestWalk) {
                  Autopilot.stop();
                  this.chestWalk = false;
               }

               if (this.chestClickTick >= 0 && self.tickCount - this.chestClickTick < 10) {
                  Debug.state("tictactoe", "chest", "waiting for the chest's window");
               } else if (this.chestClicks >= 2) {
                  this.chestDone = true;
                  Logger.info("tic tac toe clicked its chest at " + this.chestAt.toShortString() + " " + this.chestClicks + " times, no window");
               } else {
                  if (this.hand.click(minecraft, self, this.chestAt, 4.5)) {
                     this.chestClicks++;
                     this.chestClickTick = self.tickCount;
                  }
               }
            } else {
               if (this.chestStand == null) {
                  this.chestStand = PuzzleHand.reachStand(level, self, this.chestAt, 4.5);
               }

               if (this.chestStand == null) {
                  Debug.state("tictactoe", "chest", "no floor in reach of the chest at " + this.chestAt.toShortString());
               } else {
                  if (this.chestWalk || !this.hand.travelTo(level, self, room, this.chestStand) && !this.hand.warping() && !this.hand.searching()) {
                     if (!this.chestWalk && !this.chestWalkAsked) {
                        this.chestWalkAsked = true;
                        this.chestWalk = Autopilot.goTo(this.chestStand.above());
                     }

                     Debug.state("tictactoe", "chest", "walking to " + this.chestStand.toShortString() + " by the chest at " + this.chestAt.toShortString());
                  }
               }
            }
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && event.getMessage().contains("PUZZLE SOLVED!") && event.getMessage().contains("Tic Tac Toe")) {
         this.solvedHeard = true;
      }
   }

   private boolean boardFull() {
      if (this.grid == null) {
         return false;
      } else {
         for (ItemFrame frame : this.grid) {
            if (frame == null) {
               return false;
            }
         }

         return true;
      }
   }

   private void clickWhenDue() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.gameMode != null && this.grid != null && this.move >= 0 && this.squares != null && this.squares[this.move] != null) {
         Room room = DungeonScanner.current();
         if (room != null && "Tic Tac Toe".equals(room.data().name()) && PuzzleStarts.ready(room)) {
            if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
               String board = this.boardSignature();
               if (!board.equals(this.clickedBoard)) {
                  this.clickedBoard = board;
                  this.clicksOnBoard = 0;
               }

               if (this.lastClickTick < 0 || self.tickCount - this.lastClickTick >= 10) {
                  BlockPos square = this.squares[this.move];
                  ItemFrame frame = this.grid[this.move];
                  boolean tryEntity = frame != null && this.clicksOnBoard % 3 == 2;
                  boolean sent;
                  if (tryEntity) {
                     sent = this.interactFrame(minecraft, self, frame);
                  } else {
                     sent = this.hand.click(minecraft, self, square, this.range.get());
                  }

                  if (sent) {
                     this.lastClickTick = self.tickCount;
                     this.clicksOnBoard++;
                     Debug.chat(
                        "tictactoe",
                        (tryEntity ? "interacted with the frame in" : "clicked")
                           + " square "
                           + this.move
                           + " at "
                           + square.toShortString()
                           + " (click "
                           + this.clicksOnBoard
                           + " on this board)"
                     );
                  }
               }
            }
         }
      }
   }

   private boolean interactFrame(Minecraft minecraft, LocalPlayer self, ItemFrame frame) {
      Vec3 sentEye = SilentAim.sentEye(self);
      AABB reach = frame.getBoundingBox().inflate(frame.getBbWidth());
      double distance = reach.contains(sentEye) ? 0.0 : RotationUtils.closestPoint(reach, sentEye).distanceTo(sentEye);
      if (distance > this.range.get()) {
         Debug.state("tictactoe", "frame", String.format("%.1f", distance) + "b to the frame, over the " + this.range.get() + "b range");
         return false;
      } else {
         AABB box = frame.getBoundingBox();
         Vec3 hit = (Vec3)box.clip(self.getEyePosition(), box.getCenter()).orElse(null);
         if (hit == null) {
            Debug.state("tictactoe", "frame", "no hit vector into the frame's box");
            return false;
         } else {
            minecraft.gameMode.interact(self, frame, new EntityHitResult(frame, hit), InteractionHand.MAIN_HAND);
            return true;
         }
      }
   }

   private String boardSignature() {
      return (this.lastBoard == null ? "?" : this.lastBoard) + "#" + this.move;
   }

   private void read() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level != null && minecraft.player != null) {
         List<ItemFrame> near = framesNear(level, minecraft.player.position());
         if (near.isEmpty()) {
            if (this.move != -1 || this.grid != null) {
               this.clear();
            }
         } else {
            Room room = boardRoom(level, near);
            if (room != null) {
               this.readBoard(room, near);
               if (this.grid == null) {
                  this.move = -1;
                  this.lastBoard = null;
               } else {
                  char[] board = this.boardOf();
                  if (board == null) {
                     this.lastBoard = null;
                     this.move = -1;
                  } else {
                     this.lastBoard = new String(board);
                     this.move = TicTacToeSolver.bestMove(board);
                     Debug.log(
                        "tictactoe", "board=" + this.lastBoard.replace(' ', '.') + " ours=" + this.ours + " theirs=" + this.theirs + " move=" + this.move
                     );
                  }
               }
            } else {
               if (this.move != -1 || this.grid != null) {
                  this.clear();
               }
            }
         }
      } else {
         if (this.move != -1 || this.grid != null) {
            this.clear();
         }
      }
   }

   private static Room boardRoom(ClientLevel level, List<ItemFrame> near) {
      Room here = DungeonScanner.current();
      if (here != null && "Tic Tac Toe".equals(here.data().name())) {
         return here;
      } else {
         Room there = DungeonScanner.roomAt(level, ((ItemFrame)near.get(0)).blockPosition());
         return there != null && "Tic Tac Toe".equals(there.data().name()) ? there : null;
      }
   }

   private void readBoard(Room room, List<ItemFrame> near) {
      ItemFrame[] found = new ItemFrame[9];
      String[] marks = new String[9];
      BlockPos[] cells = new BlockPos[9];

      for (int row = 0; row < 3; row++) {
         for (int column = 0; column < 3; column++) {
            cells[row * 3 + column] = room.toWorld(new BlockPos(TOP_LEFT.getX(), TOP_LEFT.getY() - row, TOP_LEFT.getZ() - column));
         }
      }

      int placed = 0;

      for (ItemFrame frame : near) {
         BlockPos at = room.toRelative(frame.blockPosition());
         int row = TOP_LEFT.getY() - at.getY();
         int column = TOP_LEFT.getZ() - at.getZ();
         if (at.getX() == TOP_LEFT.getX() && row >= 0 && row <= 2 && column >= 0 && column <= 2) {
            String kind = kindOf(frame.getItem());
            found[row * 3 + column] = frame;
            marks[row * 3 + column] = kind;
            if (kind != null) {
               placed++;
            }
         }
      }

      Debug.state("tictactoe", "board", placed + " mark(s) in the lattice of " + near.size() + " frame(s) near");
      this.grid = found;
      this.kinds = marks;
      this.squares = cells;
   }

   private static List<ItemFrame> framesNear(ClientLevel level, Vec3 near) {
      List<ItemFrame> found = new ArrayList();

      for (Entity entity : level.entitiesForRendering()) {
         if (entity instanceof ItemFrame frame && frame.position().distanceToSqr(near) <= 900.0) {
            found.add(frame);
         }
      }

      return found;
   }

   private AABB squareBox(int index) {
      return this.squares != null && index >= 0 && index < this.squares.length && this.squares[index] != null ? new AABB(this.squares[index]) : null;
   }

   private char[] boardOf() {
      Map<String, Integer> counts = new HashMap();

      for (String kind : this.kinds) {
         if (kind != null) {
            counts.merge(kind, 1, Integer::sum);
         }
      }

      if (counts.isEmpty()) {
         Debug.state("tictactoe", "turn", "untouched board, the room moves first");
         return null;
      } else if (counts.size() > 2) {
         Debug.log("tictactoe", "more than two kinds of mark on the board: " + counts.keySet());
         return null;
      } else {
         this.decideSides(counts);
         int theirCount = this.theirs == null ? 0 : (Integer)counts.getOrDefault(this.theirs, 0);
         int ourCount = this.ours == null ? 0 : (Integer)counts.getOrDefault(this.ours, 0);
         if (theirCount <= ourCount) {
            Debug.state("tictactoe", "turn", "not our move: room " + theirCount + " (" + this.theirs + "), us " + ourCount + " (" + this.ours + ")");
            return null;
         } else {
            char[] board = new char[9];

            for (int i = 0; i < 9; i++) {
               String kindx = this.kinds[i];
               board[i] = (char)(kindx == null ? 32 : (kindx.equals(this.theirs) ? 79 : 88));
            }

            return board;
         }
      }
   }

   private static String kindOf(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         MapId map = (MapId)stack.get(DataComponents.MAP_ID);
         return map != null ? "map " + map.id() : stack.getItem().toString();
      } else {
         return null;
      }
   }

   private void decideSides(Map<String, Integer> counts) {
      String roomId = "map 30876";
      String ourId = "map 30877";
      if (counts.containsKey(roomId)) {
         this.theirs = roomId;
      }

      if (counts.containsKey(ourId)) {
         this.ours = ourId;
      }

      if (this.theirs != null && !counts.containsKey(this.theirs)) {
         this.theirs = null;
      }

      if (this.ours != null && !counts.containsKey(this.ours)) {
         this.ours = null;
      }

      if (this.theirs == null || this.ours == null) {
         List<String> unplaced = new ArrayList(counts.keySet());
         unplaced.remove(this.theirs);
         unplaced.remove(this.ours);
         if (!unplaced.isEmpty()) {
            if (this.theirs == null && this.ours == null) {
               unplaced.sort((a, b) -> Integer.compare((Integer)counts.get(b), (Integer)counts.get(a)));
               this.theirs = (String)unplaced.get(0);
               if (unplaced.size() > 1) {
                  this.ours = (String)unplaced.get(1);
               }
            } else if (this.theirs == null) {
               this.theirs = (String)unplaced.get(0);
            } else {
               this.ours = (String)unplaced.get(0);
            }

            Debug.log("tictactoe", "sides: room=" + this.theirs + " us=" + this.ours + " from " + counts);
         }
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.grid != null && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            if (this.showBoard.get()) {
               for (ItemFrame frame : this.grid) {
                  if (frame != null) {
                     WorldRender.box(view, frame.getBoundingBox().inflate(0.05), 1157627903, 1.0F, 0.0F);
                  }
               }
            }

            if (this.move >= 0 && this.move < this.grid.length) {
               AABB box = this.squareBox(this.move);
               if (box != null) {
                  WorldRender.box(view, box, -11141291, 2.5F, 0.3F);
                  WorldRender.label(view, "click", box.getCenter().add(0.0, 0.6, 0.0), 1.0F, -11141291);
               }
            }
         }
      }
   }
}
