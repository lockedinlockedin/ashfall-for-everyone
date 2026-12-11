package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$State;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Clump;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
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
final class PuzzleTurns {
   private final AutoClearModule clear;
   final Set<String> puzzlesDone = new HashSet();
   long quizOutAt = -1L;
   boolean quizStayIn;
   private static final double QUIZ_ERRAND = 56.0;
   private static final int QUIZ_HEAR_TICKS = 60;
   private static final int QUIZ_OUT_MAX = 300;
   Vec3 quizFrom;
   final Set<String> puzzlesLeft = new HashSet();
   private static final int PUZZLE_TICKS = 1200;
   private static final Set<String> CHEST_ARMS = Set.of("Teleport Maze", "Tic Tac Toe", "Higher Blaze", "Lower Blaze");
   String puzzleRoom;
   int outOfPuzzle;
   volatile boolean puzzleActed;
   Vec3 puzzleAnchor;
   int puzzleIdle;
   private static final int PUZZLE_IDLE_TICKS = 300;
   private static final int PUZZLE_IDLE_SHORT = 100;
   volatile long bowShotTick;
   volatile boolean bowShotPending;
   volatile boolean bowShotSeen;
   int bowDuds;
   static final int BOW_SHOW_TICKS = 6;
   private static final int BOW_DUDS = 4;
   private static final int PUZZLE_OUT_TICKS = 100;

   PuzzleTurns(AutoClearModule clear) {
      this.clear = clear;
   }

   void reset() {
      this.puzzlesDone.clear();
      this.puzzlesLeft.clear();
      this.quizOutAt = -1L;
      this.quizStayIn = false;
      this.quizFrom = null;
   }

   Clump quizErrand(ClientLevel level, LocalPlayer self, Room quiz) {
      Vec3 from = this.quizFrom == null ? self.position() : this.quizFrom;
      Entity nearest = null;
      Room nearestRoom = null;
      double best = 3136.0;
      List<Entity> all = this.clear.targetable(level, self);

      for (Entity mob : all) {
         Room room = ClearMap.roomOf(mob.blockPosition());
         if (room != null && !ClearMap.sameRoom(room, quiz) && this.clear.wanted(level, room)) {
            double d = mob.position().distanceToSqr(from);
            if (d <= best) {
               best = d;
               nearest = mob;
               nearestRoom = room;
            }
         }
      }

      if (nearest == null) {
         return null;
      } else {
         List<Entity> group = new ArrayList();
         double reach2 = 4.0 * this.clear.radius() * this.clear.radius();

         for (Entity mobx : all) {
            if (mobx.distanceToSqr(nearest) <= reach2 && nearestRoom.equals(ClearMap.roomOf(mobx.blockPosition()))) {
               group.add(mobx);
            }
         }

         return new Clump(nearestRoom, group);
      }
   }

   boolean quizBack() {
      PuzzleSolversModule solvers = PuzzleSolversModule.I;
      if (solvers != null && !solvers.quizAnswering()) {
         long out = this.clear.clicker.tick() - this.quizOutAt;
         if (out > 60L && solvers.quizQuietFor() > 60) {
            if (!this.quizStayIn) {
               Logger.info("auto clear hears nothing of the Quiz from outside it: back, and in it from now on");
            }

            this.quizStayIn = true;
            return true;
         } else {
            return out > 300L;
         }
      } else {
         return true;
      }
   }

   boolean puzzleToDo(Room room) {
      if (room.data().type() == RoomType.PUZZLE && !this.puzzlesDone.contains(room.data().name()) && !this.clear.keptOut(room)) {
         DungeonLayout$State state = ClearMap.mapState(room);
         if (!ClearMap.mapLive() || state != DungeonLayout$State.FAILED && state.ordinal() < DungeonLayout$State.CLEARED.ordinal()) {
            if ("Quiz".equals(room.data().name()) && this.quizOutAt >= 0L && !this.quizBack()) {
               return false;
            } else {
               PuzzleSolversModule solvers = PuzzleSolversModule.I;
               if (solvers != null && solvers.solvesItself(room.data().name())) {
                  return true;
               } else {
                  if (this.puzzlesLeft.add(room.data().name())) {
                     Logger.info("auto clear leaves the puzzle " + room.data().name() + " for now, its solver cannot do it (no arm, or no arrows)");
                  }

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

   boolean puzzleHere(Room here) {
      return here != null && this.clear.route.has(here) && this.puzzleToDo(here);
   }

   void puzzle(LocalPlayer self, ClientLevel level) {
      Room room = ClearMap.roomNamed(this.puzzleRoom);
      DungeonLayout$State state = room == null ? DungeonLayout$State.UNDISCOVERED : ClearMap.mapState(room);
      boolean done = ClearMap.mapLive()
         && (state == DungeonLayout$State.FAILED || state.ordinal() >= DungeonLayout$State.CLEARED.ordinal())
         && (PuzzleSolversModule.I == null || !CHEST_ARMS.contains(this.puzzleRoom) || !PuzzleSolversModule.I.busyIn(this.puzzleRoom));
      Room here = DungeonScanner.current();
      this.outOfPuzzle = here != null && room != null && here.data().name().equals(room.data().name()) ? 0 : this.outOfPuzzle + 1;
      boolean solverStopped = PuzzleSolversModule.I != null && PuzzleSolversModule.I.stoppedIn(this.puzzleRoom);
      if (!this.puzzleActed && this.puzzleAnchor != null && !(self.position().distanceToSqr(this.puzzleAnchor) > 2.25)) {
         this.puzzleIdle++;
      } else {
         this.puzzleActed = false;
         this.puzzleAnchor = self.position();
         this.puzzleIdle = 0;
      }

      int idleLimit = !"Water Board".equals(this.puzzleRoom) && !"Quiz".equals(this.puzzleRoom) ? 100 : 300;
      boolean idle = this.puzzleIdle > idleLimit && (PuzzleSolversModule.I == null || !PuzzleSolversModule.I.busyIn(this.puzzleRoom));
      if (this.bowShotPending && this.clear.clicker.tick() - this.bowShotTick >= 6L) {
         this.bowShotPending = false;
         this.bowDuds = !this.bowShotSeen && !MobTags.freshProjectile(level, self) ? this.bowDuds + 1 : 0;
      }

      boolean bowDead = this.bowDuds >= 4;
      if (bowDead) {
         PuzzleSolversModule.bowDead();
      }

      if ("Quiz".equals(this.puzzleRoom)
         && !this.quizStayIn
         && this.quizOutAt < 0L
         && PuzzleSolversModule.I != null
         && PuzzleSolversModule.I.quizWaiting()
         && room != null) {
         this.quizFrom = self.position();
         Clump errand = this.quizErrand(level, self, room);
         if (errand != null) {
            Logger.info(
               "auto clear steps out of the Quiz while Oruo talks, "
                  + this.clear.phaseTicks
                  + " ticks in, for "
                  + errand.mobs().size()
                  + " mob(s) in "
                  + errand.room().data().name()
                  + ", tick "
                  + self.tickCount
            );
            this.quizOutAt = this.clear.clicker.tick();
            this.clear.hitOrGo(self, level, errand.mobs(), errand.room(), true);
            return;
         }
      }

      if (!done && PuzzleSolversModule.I != null && PuzzleSolversModule.I.blazesDown(this.puzzleRoom)) {
         Logger.info("auto clear done with " + this.puzzleRoom + ", every blaze down and its arm through, " + this.clear.phaseTicks + " ticks");
         PuzzleStarts.standDown(room);
         this.puzzlesDone.add(this.puzzleRoom);
         this.clear.enter(AutoClearModule$Phase.PICK);
      } else {
         if (done || solverStopped || idle || bowDead || this.clear.phaseTicks > 1200 || this.outOfPuzzle > 100 || room == null) {
            Logger.info(
               "auto clear done with the puzzle "
                  + this.puzzleRoom
                  + ", map "
                  + state
                  + ", "
                  + this.clear.phaseTicks
                  + " ticks"
                  + (
                     done
                        ? ""
                        : (
                           solverStopped
                              ? ", its solver stopped"
                              : (
                                 bowDead
                                    ? ", its bow sent nothing 4 times"
                                    : (
                                       idle
                                          ? ", its solver did nothing for " + idleLimit + " ticks"
                                          : (this.outOfPuzzle > 100 ? ", the body left it" : ", given up")
                                    )
                              )
                        )
                  )
            );
            PuzzleStarts.standDown(room);
            this.puzzlesDone.add(this.puzzleRoom);
            this.clear.enter(AutoClearModule$Phase.PICK);
         }
      }
   }

   void arrowSpawned(Packet<?> packet) {
      if (packet instanceof ClientboundAddEntityPacket add && (add.getType() == EntityType.ARROW || add.getType() == EntityType.SPECTRAL_ARROW)) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null && self.position().distanceToSqr(add.getX(), add.getY(), add.getZ()) <= 256.0) {
            this.bowShotSeen = true;
         }
      }
   }
}
