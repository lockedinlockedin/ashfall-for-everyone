package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun;
import com.notmeower.client.etherpath.dungeon.SecretRun;
import com.notmeower.client.etherpath.dungeon.WarpRoute;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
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
public final class PuzzleStarts {
   private static final Map<String, PuzzleStarts.Start> STARTS = Map.ofEntries(
      Map.entry("Tic Tac Toe", start(10, 69, 16, 10, 68, 16)),
      Map.entry("Three Weirdos", start(16, 69, 22, 16, 68, 22)),
      Map.entry("Creeper Beams", start(15, 75, 14, 15, 74, 14)),
      Map.entry("Quiz", start(15, 69, 6, 15, 68, 6)),
      Map.entry("Water Board", start(15, 60, 6, 15, 59, 6)),
      Map.entry("Ice Fill", start(15, 70, 6, 15, 69, 6)),
      Map.entry("Ice Path", start(7, 68, 9, 7, 67, 9)),
      Map.entry("Higher Blaze", start(15, 69, 6, 15, 68, 6)),
      Map.entry("Teleport Maze", start(15, 69, 8, 15, 68, 8)),
      Map.entry("Boulder", start(15, 64, 6, 15, 63, 6)),
      Map.entry("Lower Blaze", start(15, 43, 22, 15, 42, 22))
   );
   private static final int MAX_TRIPS = 3;
   private static final long TRIP_RETRY_NANOS = 3000000000L;
   private static final long REFUSED_RETRY_NANOS = 1000000000L;
   private static Room observedRoom;
   private static Room readyRoom;
   private static int trips;
   private static int shortLegs;
   private static final int MAX_SHORT_LEGS = 4;
   private static final double START_SLACK = 1.5;
   private static boolean tripOut;
   private static long retryAt;
   private static String refusalSaid;
   private static BlockPos walkingTo;
   private static final Set<String> STOOD_DOWN = new HashSet();

   private PuzzleStarts() {
   }

   private static PuzzleStarts.Start start(int feetX, int feetY, int feetZ, int targetX, int targetY, int targetZ) {
      return new PuzzleStarts.Start(new BlockPos(feetX, feetY, feetZ), new BlockPos(targetX, targetY, targetZ));
   }

   public static boolean has(String roomName) {
      return roomName != null && STARTS.containsKey(roomName);
   }

   public static BlockPos targetIn(Room room) {
      PuzzleStarts.Start start = room != null && room.located() ? (PuzzleStarts.Start)STARTS.get(room.data().name()) : null;
      return start == null ? null : room.toWorld(start.target());
   }

   public static void observe(Room room) {
      if (observedRoom == null ? room != null : !observedRoom.sameAs(room)) {
         observedRoom = room;
         forgetAttempts();
      }
   }

   public static boolean ready(Room room) {
      observe(room);
      if (room != null && STOOD_DOWN.contains(room.data().name())) {
         return false;
      } else {
         PuzzleStarts.Start start = room != null && room.located() ? (PuzzleStarts.Start)STARTS.get(room.data().name()) : null;
         if (start == null) {
            return true;
         } else if (readyRoom != null && readyRoom.sameAs(room)) {
            return true;
         } else {
            LocalPlayer self = Minecraft.getInstance().player;
            if (self == null) {
               return false;
            } else if (self.blockPosition().equals(room.toWorld(start.feet()))) {
               readyRoom = room;
               return true;
            } else if (CrossRoomRun.running() || RouteRunner.running() || SecretRun.running() || tripOut) {
               return false;
            } else if (WarpRoute.noWarp(room)) {
               return walkToStart(room, room.toWorld(start.feet()), self);
            } else if (trips < 3 && (retryAt == 0L || System.nanoTime() - retryAt >= 0L)) {
               PathfinderPointsModule pathfinder = PathfinderPointsModule.I;
               if (pathfinder == null) {
                  refused("Pathfinder Points is not loaded", 1000000000L);
                  return false;
               } else {
                  trips++;
                  tripOut = true;
                  String result = pathfinder.goToRoomStart(room.data().name(), failure -> tripEnded(room, failure));
                  if (CrossRoomRun.running()) {
                     if (trips == 1) {
                        Chat.send("Nav: " + result);
                     } else {
                        Logger.info("puzzle start trip again, room=" + room.data().name() + " try=" + trips + " said=" + result);
                     }
                  } else if (tripOut) {
                     tripOut = false;
                     refused(result, 3000000000L);
                  }

                  return false;
               }
            } else {
               return false;
            }
         }
      }
   }

   public static boolean walking() {
      return walkingTo != null && Autopilot.active() && walkingTo.equals(Autopilot.goal());
   }

   private static boolean walkToStart(Room room, BlockPos feet, LocalPlayer self) {
      if (walking()) {
         return false;
      } else {
         if (walkingTo != null) {
            walkingTo = null;
            Vec3 at = Vec3.atBottomCenterOf(feet);
            if (Math.hypot(self.getX() - at.x, self.getZ() - at.z) <= 1.5 && Math.abs(self.getY() - at.y) <= 1.0) {
               readyRoom = room;
               return true;
            }

            if (Autopilot.failure() != null && ++trips >= 3) {
               Chat.warn("Puzzle start: stopped trying to reach " + room.data().name() + "'s start. Stand on it to begin.");
            }
         }

         if (trips < 3 && !Autopilot.active()) {
            if (PathfinderModule.I != null) {
               PathfinderModule.I.applyConfig();
            }

            if (Autopilot.goTo(feet, 0.5)) {
               walkingTo = feet;
            } else {
               trips++;
               refused("no walk to " + room.data().name() + "'s start", 3000000000L);
            }

            return false;
         } else {
            return false;
         }
      }
   }

   private static void tripEnded(Room room, String failure) {
      if (observedRoom != null && observedRoom.sameAs(room)) {
         tripOut = false;
         Room current = DungeonScanner.current();
         if (failure == null && current != null && current.sameAs(room)) {
            PuzzleStarts.Start start = (PuzzleStarts.Start)STARTS.get(room.data().name());
            LocalPlayer self = Minecraft.getInstance().player;
            if (start != null && self != null && shortLegs < 4) {
               Vec3 feet = Vec3.atBottomCenterOf(room.toWorld(start.feet()));
               double off = Math.hypot(self.getX() - feet.x, self.getZ() - feet.z);
               if (off > 1.5 || Math.abs(self.getY() - feet.y) > 1.0) {
                  shortLegs++;
                  trips--;
                  retryAt = 0L;
                  Logger.info(
                     String.format(
                        Locale.ROOT,
                        "puzzle start short, room=%s, %.1f blocks off at %s; next leg",
                        room.data().name(),
                        off,
                        self.blockPosition().toShortString()
                     )
                  );
                  return;
               }
            }

            readyRoom = current;
         } else {
            retryAt = System.nanoTime() + 3000000000L;
            if (trips >= 3) {
               Chat.warn("Puzzle start: stopped trying to reach " + room.data().name() + "'s start. Stand on it to begin.");
            }
         }
      }
   }

   private static void refused(String why, long retryNanos) {
      retryAt = System.nanoTime() + retryNanos;
      if (!why.equals(refusalSaid)) {
         refusalSaid = why;
         Chat.warn("Puzzle start: " + why + ".");
      }
   }

   private static void forgetAttempts() {
      if (walking()) {
         Autopilot.stop();
      }

      walkingTo = null;
      readyRoom = null;
      trips = 0;
      shortLegs = 0;
      tripOut = false;
      retryAt = 0L;
      refusalSaid = null;
   }

   public static void standDown(Room room) {
      if (room != null) {
         STOOD_DOWN.add(room.data().name());
      }
   }

   public static void reset() {
      STOOD_DOWN.clear();
      observedRoom = null;
      forgetAttempts();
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
   private record Start(BlockPos feet, BlockPos target) {
      private Start(BlockPos feet, BlockPos target) {
         if (!feet.equals(target.above())) {
            throw new IllegalArgumentException("puzzle feet must be one block above the etherwarp target");
         } else {
            this.feet = feet;
            this.target = target;
         }
      }
   }
}
