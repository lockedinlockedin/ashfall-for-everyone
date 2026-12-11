package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$State;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Tile;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.MapDecoder;
import com.notmeower.client.impl.dungeon.practice.PracticeMap;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;

public class PuzzleSolversModule extends Module {
   public static PuzzleSolversModule I;
   public final CreeperBeamsPuzzle creeperBeams = this.attach(new CreeperBeamsPuzzle());
   public final BlazePuzzle blaze = this.attach(new BlazePuzzle());
   public final IceFillPuzzle iceFill = this.attach(new IceFillPuzzle());
   public final IcePathPuzzle icePath = this.attach(new IcePathPuzzle());
   public final TeleportMazePuzzle teleportMaze = this.attach(new TeleportMazePuzzle());
   public final WaterBoardPuzzle waterBoard = this.attach(new WaterBoardPuzzle());
   public final QuizPuzzle quiz = this.attach(new QuizPuzzle());
   public final ThreeWeirdosPuzzle threeWeirdos = this.attach(new ThreeWeirdosPuzzle());
   public final TicTacToePuzzle ticTacToe = this.attach(new TicTacToePuzzle());
   public final BoulderPuzzle boulder = this.attach(new BoulderPuzzle());
   private boolean driven;
   private static final PuzzleSolversModule.Hooks HOOKS = new PuzzleSolversModule.Hooks();
   private static volatile boolean quiverEmpty;
   private static final String QUIVER_OUT = "QUIVER! You have run out of";
   private static final String QUIVER_EMPTY = "Your quiver is now completely empty!";
   private static final String QUIVER_FILLED = "You filled your quiver with";
   private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

   public PuzzleSolversModule() {
      super("Puzzle Solvers", "Both solver and auto versions for dungeon clear puzzles", Category.DUNGEONS, -1);
      I = this;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      this.feed();
   }

   private void feed() {
      if (EtherwarpHandler.shifted()) {
         PuzzleHand.pumpWarps();
      }

      Room room = DungeonScanner.current();
      PuzzleStarts.observe(room);
      if (room != null) {
         if (this.solvesItself(room.data().name())) {
            PuzzleStarts.ready(room);
         }
      }
   }

   public boolean solvesItself(String roomName) {
      return switch (roomName) {
         case "Creeper Beams" -> this.creeperBeams.active() && this.creeperBeams.automatic() && !quiverEmpty;
         case "Higher Blaze", "Lower Blaze" -> this.blaze.active() && this.blaze.automatic() && !quiverEmpty;
         case "Ice Fill" -> this.iceFill.active() && this.iceFill.automatic();
         case "Ice Path" -> this.icePath.active() && this.icePath.automatic() && !quiverEmpty;
         case "Water Board" -> this.waterBoard.active() && this.waterBoard.automatic();
         case "Quiz" -> this.quiz.active() && this.quiz.automatic();
         case "Three Weirdos" -> this.threeWeirdos.active() && this.threeWeirdos.automatic();
         case "Tic Tac Toe" -> this.ticTacToe.active() && this.ticTacToe.automatic();
         case "Teleport Maze" -> this.teleportMaze.active() && this.teleportMaze.automatic();
         case "Boulder" -> this.boulder.active() && this.boulder.automatic();
         default -> false;
      };
   }

   public void driveArms(boolean on) {
      if (this.driven != on) {
         this.driven = on;

         for (SubModule part : List.of(
            this.creeperBeams,
            this.blaze,
            this.iceFill,
            this.icePath,
            this.teleportMaze,
            this.waterBoard,
            this.quiz,
            this.threeWeirdos,
            this.ticTacToe,
            this.boulder
         )) {
            part.drivenBy(on);
         }

         if (!on && !this.isEnabled()) {
            PuzzleStarts.reset();
         }
      }
   }

   public static void install() {
      AshFallClient.eventBus.register(HOOKS);
   }

   public boolean busyIn(String roomName) {
      return switch (roomName) {
         case "Teleport Maze" -> this.teleportMaze.active() && (this.teleportMaze.exiting() || this.teleportMaze.inMaze());
         case "Higher Blaze", "Lower Blaze" -> this.blaze.active() && this.blaze.waitingForRoom();
         case "Tic Tac Toe" -> this.ticTacToe.active() && this.ticTacToe.chestPending();
         default -> false;
      };
   }

   public boolean quizWaiting() {
      return this.quiz.active() && this.quiz.automatic() && this.quiz.waiting();
   }

   public boolean quizAnswering() {
      return this.quiz.active() && this.quiz.answering();
   }

   public int quizQuietFor() {
      return this.quiz.quietFor();
   }

   public boolean blazesDown(String roomName) {
      return ("Higher Blaze".equals(roomName) || "Lower Blaze".equals(roomName)) && this.blaze.active() && this.blaze.finished();
   }

   public boolean stoppedIn(String roomName) {
      return switch (roomName) {
         case "Water Board" -> this.waterBoard.stopped();
         case "Creeper Beams" -> this.creeperBeams.stopped() || quiverEmpty;
         case "Higher Blaze", "Lower Blaze" -> quiverEmpty;
         case "Ice Path" -> quiverEmpty || this.icePath.stopped();
         default -> false;
      };
   }

   static void arrowsAgain() {
      quiverEmpty = false;
   }

   static boolean roomTicked(Room room) {
      if (room != null && (MapDecoder.live() || PracticeMap.live())) {
         for (BlockPos cell : room.cells()) {
            DungeonLayout$Tile tile = DungeonLayout.tileAt(DungeonLayout.tileIndex(cell.getX()), DungeonLayout.tileIndex(cell.getZ()));
            if (tile != null) {
               DungeonLayout$State state = tile.state();
               if (state == DungeonLayout$State.FAILED || state.ordinal() >= DungeonLayout$State.CLEARED.ordinal()) {
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   static void bowDead() {
      if (!quiverEmpty) {
         quiverEmpty = true;
         Logger.info("puzzle solvers: the bow sends nothing, the bow puzzles are left");
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String line = event.getMessage().replaceAll("§.", "").trim();
         if (quiverEmpty && line.startsWith("You filled your quiver with")) {
            quiverEmpty = false;
            Logger.info("puzzle solvers: the quiver was filled, the bow puzzles are on again");
         } else if (!quiverEmpty && (line.startsWith("QUIVER! You have run out of") || line.equals("Your quiver is now completely empty!"))) {
            quiverEmpty = true;
            Logger.info("puzzle solvers: the quiver is empty, the bow puzzles are left");
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      PuzzleStarts.reset();
      quiverEmpty = false;
   }

   @Override
   protected void onDisable() {
      PuzzleStarts.reset();
   }

   static void reportOnce(String tag, Throwable error) {
      if (REPORTED.add(tag)) {
         StackTraceElement[] frames = error.getStackTrace();
         StringBuilder where = new StringBuilder();

         for (int i = 0; i < Math.min(3, frames.length); i++) {
            where.append(" @ ").append(frames[i]);
         }

         Logger.error("puzzle " + tag + " failed: " + error + where);
      }
   }

   static void clearReports() {
      REPORTED.clear();
   }

   private static final class Hooks {
      private static boolean drivingWithCardOff() {
         return PuzzleSolversModule.I != null && PuzzleSolversModule.I.driven && !PuzzleSolversModule.I.isEnabled();
      }

      @EventHandler
      private void onTick(PreClientTickEvent event) {
         if (drivingWithCardOff()) {
            PuzzleSolversModule.I.feed();
         }
      }

      @EventHandler
      private void onChat(ChatPacketEvent event) {
         if (drivingWithCardOff()) {
            PuzzleSolversModule.I.onChat(event);
         }
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         if (drivingWithCardOff()) {
            PuzzleSolversModule.I.onWorld(event);
         }
      }
   }
}
