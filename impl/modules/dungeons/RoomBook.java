package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Goal;
import com.notmeower.client.impl.utils.StarredTracker;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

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
final class RoomBook {
   private final AutoClearModule clear;
   private static final double SEEN_RANGE = 48.0;
   final Set<String> visited = new HashSet();
   final Set<String> cleared = new HashSet();
   final Set<String> givenUp = new HashSet();
   final Map<Integer, BlockPos> known = new HashMap();
   private static final double SEEN_GONE = 32.0;
   final Map<String, Long> provisional = new HashMap();
   final Map<String, Set<Long>> swept = new HashMap();
   String sweepWaitRoom;
   private long sweepWaitFrom;
   private static final long PROVISIONAL_TICKS = 200L;
   private static final double SWEEP_NEAR = 10.0;
   private static final long SWEEP_WAIT_TICKS = 8L;
   final Map<String, Long> tickedAt = new HashMap();
   private static final long MAP_TICK_GRACE = 20L;
   final Set<Integer> strayForced = new HashSet();
   final Set<String> tickedSaid = new HashSet();
   private static final long SWEEP_AFTER_HIT = 60L;
   private static final double SWEEP_HIT_NEAR = 24.0;
   final Map<Integer, Double> firstY = new HashMap();
   final Map<Integer, String> firstRoom = new HashMap();
   private static final String RAISED_MINIBOSS_ROOM = "Stairs";
   private static final double DOOR_FEET = 69.0;
   private static final double RAISED_BY = 5.0;
   private static final double OFF_FLOOR = 12.0;
   private static final int FLOOR_SAMPLES = 3;
   private static final double STRAY_SHARE = 0.3333333333333333;
   private static final Set<String> ANY_FLOOR = Set.of("Slime", "Stairs");
   final Set<String> nothingShowed = new HashSet();

   RoomBook(AutoClearModule clear) {
      this.clear = clear;
   }

   void reset() {
      this.tickedSaid.clear();
      this.strayForced.clear();
      this.tickedAt.clear();
      this.visited.clear();
      this.cleared.clear();
      this.givenUp.clear();
      this.known.clear();
      this.firstY.clear();
      this.firstRoom.clear();
      this.provisional.clear();
      this.swept.clear();
      this.sweepWaitRoom = null;
      this.nothingShowed.clear();
   }

   void markSeenRooms(ClientLevel level, LocalPlayer self) {
      if (!ClearMap.onServer()) {
         if (this.clear.seenIn-- <= 0) {
            this.clear.seenIn = 20;

            for (Room room : DungeonMap.rooms()) {
               String name = room.data().name();
               if (ClearMap.clearable(room) && !this.cleared.contains(name) && !this.givenUp.contains(name) && !this.clear.keptOut(room)) {
                  boolean near = false;

                  for (BlockPos cell : room.cells()) {
                     if (Math.hypot(self.getX() - cell.getX(), self.getZ() - cell.getZ()) <= 48.0) {
                        near = true;
                        break;
                     }
                  }

                  if (near && this.noneLeftIn(level, room)) {
                     this.doneWith(room);
                  }
               }
            }
         }
      }
   }

   boolean noneLeftIn(ClientLevel level, Room room) {
      if (ClearMap.ticked(room)) {
         return true;
      } else {
         for (int id : StarredTracker.starred().keySet()) {
            if (!this.clear.skippedMobs.contains(id)) {
               Entity mob = level.getEntity(id);
               if (MobTags.alive(mob) && room.cells().contains(ClearMap.cellOf(mob.blockPosition())) && !this.offFloor(id, mob.getY())) {
                  return false;
               }
            }
         }

         return !this.rememberedIn(level, room);
      }
   }

   boolean doneOnTheMap(int id, Room standing) {
      if (standing != null && ClearMap.ticked(standing) && !this.strayForced.contains(id)) {
         long since = (Long)this.tickedAt.computeIfAbsent(standing.data().name(), name -> this.clear.clicker.tick());
         if (this.clear.clicker.tick() - since > 20L) {
            return false;
         } else {
            String from = (String)this.firstRoom.get(id);
            if (from != null && !from.equals(standing.data().name())) {
               Room origin = ClearMap.roomNamed(from);
               return origin == null || ClearMap.ticked(origin);
            } else {
               return true;
            }
         }
      } else {
         return false;
      }
   }

   boolean tickedSince(String name) {
      Room room = ClearMap.roomNamed(name);
      if (room != null && ClearMap.ticked(room)) {
         if (this.tickedSaid.add(name)) {
            Logger.info("auto clear sees the map tick " + name + ", done with it, tick " + this.clear.clicker.tick());
         }

         return true;
      } else {
         return false;
      }
   }

   boolean groupLeft(ClientLevel level, Set<Integer> ids) {
      for (int id : ids) {
         Entity mob = level.getEntity(id);
         if (MobTags.alive(mob) && !this.clear.skippedMobs.contains(id) && !this.doneOnTheMap(id, ClearMap.roomOf(mob.blockPosition()))) {
            return true;
         }
      }

      return false;
   }

   boolean strayIn(ClientLevel level, Room room) {
      for (int id : this.strayForced) {
         Entity mob = level.getEntity(id);
         if (MobTags.alive(mob)
            && !this.clear.skippedMobs.contains(id)
            && !this.offFloor(id, mob.getY())
            && ClearMap.sameRoom(room, ClearMap.roomOf(mob.blockPosition()))) {
            return true;
         }
      }

      return false;
   }

   boolean ownMobUp(ClientLevel level, String name) {
      for (int id : StarredTracker.starred().keySet()) {
         Entity mob = level.getEntity(id);
         if (name.equals(this.firstRoom.get(id)) && MobTags.alive(mob) && !this.offFloor(id, mob.getY())) {
            return true;
         }
      }

      return false;
   }

   void fromTheMap(ClientLevel level, LocalPlayer self) {
      if (DungeonMapModule.I == null || !DungeonMapModule.I.isEnabled()) {
         DungeonLayout.tick();
      }

      boolean live = ClearMap.mapLive();

      for (Room room : DungeonMap.rooms()) {
         String name = room.data().name();
         if (ClearMap.clearable(room)
            && !this.cleared.contains(name)
            && (live ? ClearMap.ticked(room) : this.provisional.containsKey(name) && this.allSwept(room) && this.noneLeftIn(level, room))) {
            this.cleared.add(name);
            this.provisional.remove(name);
         }
      }

      Room here = DungeonScanner.current();
      if (here != null) {
         for (BlockPos cell : here.cells()) {
            if (Math.hypot(self.getX() - cell.getX(), self.getZ() - cell.getZ()) <= 10.0) {
               ((Set)this.swept.computeIfAbsent(here.data().name(), roomx -> new HashSet())).add(cell.asLong());
            }
         }
      }
   }

   private boolean allSwept(Room room) {
      Set<Long> seen = (Set<Long>)this.swept.get(room.data().name());
      if (seen == null) {
         return false;
      } else {
         for (BlockPos cell : room.cells()) {
            if (!seen.contains(cell.asLong())) {
               return false;
            }
         }

         return true;
      }
   }

   boolean waitingOnTheMap(String name) {
      Long since = (Long)this.provisional.get(name);
      return since != null && ClearMap.mapLive() && this.clear.clicker.tick() - since < 200L;
   }

   boolean sweep(LocalPlayer self, ClientLevel level, Room here) {
      String name = here.data().name();
      if (!this.waitingOnTheMap(name) && !ClearMap.ticked(here)) {
         if (ClearMap.mapLive()
            && this.clear.clicker.tick() - this.clear.lastPressTick <= 60L
            && ClearMap.nearRoom(here, this.clear.lastPressAt, 24.0)
            && !this.provisional.containsKey(name)) {
            this.provisional.put(name, this.clear.clicker.tick());
            Logger.info("auto clear leaves " + name + " for the map's tick, struck a moment ago with nothing of it showing");
            return false;
         } else {
            BlockPos next = null;
            double nearest = Double.MAX_VALUE;
            Set<Long> seen = (Set<Long>)this.swept.getOrDefault(name, Set.of());

            for (BlockPos cell : here.cells()) {
               double away = Math.hypot(self.getX() - cell.getX(), self.getZ() - cell.getZ());
               if (!seen.contains(cell.asLong()) && away < nearest) {
                  next = cell;
                  nearest = away;
               }
            }

            if (next != null) {
               List<BlockPos> spots = this.clear.standableNear(level, new BlockPos(next.getX(), self.getBlockY(), next.getZ()), List.of(), self.position());
               if (spots.isEmpty()) {
                  ((Set)this.swept.computeIfAbsent(name, room -> new HashSet())).add(next.asLong());
                  return true;
               } else {
                  this.clear.sweepCell = next;
                  Logger.info(
                     "auto clear looks round " + name + ", nothing of it showing and the map not ticked, to " + ((BlockPos)spots.get(0)).toShortString()
                  );
                  this.clear.travel.travel(self, Goal.SWEEP, (BlockPos)spots.get(0), name, false);
                  return true;
               }
            } else if (ClearMap.mapLive() && here.data().type() != RoomType.TRAP) {
               if (this.sweepWaitRoom == null || !this.sweepWaitRoom.equals(name)) {
                  this.sweepWaitRoom = name;
                  this.sweepWaitFrom = this.clear.clicker.tick();
               }

               if (this.clear.clicker.tick() - this.sweepWaitFrom < 8L) {
                  return true;
               } else {
                  this.givenUp.add(name);
                  this.nothingShowed.add(name);
                  Logger.warn(
                     "auto clear gave up on a room the map has not ticked, looked round with nothing showing, room="
                        + name
                        + " map="
                        + ClearMap.mapState(here)
                        + " in it: "
                        + this.whatIsIn(level, here)
                  );
                  return false;
               }
            } else {
               this.cleared.add(name);
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private String whatIsIn(ClientLevel level, Room room) {
      StringBuilder out = new StringBuilder();
      int listed = 0;
      LocalPlayer self = Minecraft.getInstance().player;

      for (Entity entity : level.entitiesForRendering()) {
         if (entity != self && room.cells().contains(ClearMap.cellOf(entity.blockPosition()))) {
            boolean living = entity instanceof LivingEntity && !(entity instanceof ArmorStand) && entity.isAlive();
            boolean named = entity instanceof ArmorStand stand && stand.getCustomName() != null;
            if ((living || named) && listed < 12) {
               listed++;
               out.append(out.isEmpty() ? "" : "; ")
                  .append(entity.getType().toShortString())
                  .append(' ')
                  .append(entity.getId())
                  .append(" at ")
                  .append(entity.blockPosition().toShortString());
               if (named) {
                  out.append(" '").append(AutoClearModule.COLOUR_CODE.matcher(entity.getCustomName().getString()).replaceAll("")).append("'");
               } else if (entity instanceof Player player) {
                  out.append(" player '").append(player.getName().getString()).append("'");
               }

               if (this.clear.skippedMobs.contains(entity.getId())) {
                  out.append(" (set aside)");
               }

               if (StarredTracker.starred().containsKey(entity.getId())) {
                  out.append(" (starred)");
               }
            }
         }
      }

      return out.isEmpty() ? "nothing" : out.toString();
   }

   Map$Entry<Integer, BlockPos> nearestRemembered(ClientLevel level, LocalPlayer self, Room room) {
      Map$Entry<Integer, BlockPos> best = null;
      double bestDistance = Double.MAX_VALUE;

      for (Map$Entry<Integer, BlockPos> mob : this.known.entrySet()) {
         BlockPos at = mob.getValue();
         if (!this.clear.skippedMobs.contains(mob.getKey())
            && level.getEntity(mob.getKey()) == null
            && room.cells().contains(ClearMap.cellOf(at))
            && !this.offFloor(mob.getKey(), at.getY())
            && !this.clear.unreachable.contains(at)) {
            double distance = self.blockPosition().distSqr(at);
            if (distance < bestDistance) {
               best = mob;
               bestDistance = distance;
            }
         }
      }

      return best;
   }

   boolean rememberedIn(ClientLevel level, Room room) {
      for (Map$Entry<Integer, BlockPos> mob : this.known.entrySet()) {
         if (!this.clear.skippedMobs.contains(mob.getKey())
            && level.getEntity(mob.getKey()) == null
            && room.cells().contains(ClearMap.cellOf(mob.getValue()))
            && !this.offFloor(mob.getKey(), mob.getValue().getY())) {
            return true;
         }
      }

      return false;
   }

   private double roomFloor(String room) {
      Double cached = (Double)this.clear.floorOf.get(room);
      if (cached != null) {
         return cached;
      } else {
         List<Double> heights = new ArrayList();

         for (Map$Entry<Integer, String> seen : this.firstRoom.entrySet()) {
            if (room.equals(seen.getValue())) {
               heights.add((Double)this.firstY.get(seen.getKey()));
            }
         }

         double floor = ClearPlan.floor(heights, 3);
         this.clear.floorOf.put(room, floor);
         this.clear.heightsOf.put(room, heights);
         return floor;
      }
   }

   boolean offFloor(int id, double y) {
      if (this.clear.raisedMinibosses.contains(id)) {
         return true;
      } else {
         Double first = (Double)this.firstY.get(id);
         String room = (String)this.firstRoom.get(id);
         if (first != null && room != null && !ANY_FLOOR.contains(room)) {
            double floor = this.roomFloor(room);
            if (ClearPlan.offFloor(first, y, floor, 12.0)
               && ClearPlan.fewAt((List)this.clear.heightsOf.getOrDefault(room, List.of()), first, 12.0, 0.3333333333333333)) {
               if (this.clear.offFloorSaid.add(id)) {
                  Logger.info(
                     String.format(
                        Locale.ROOT,
                        "auto clear leaves a starred mob off its room's floor, room=%s at y=%.0f, first seen at %.0f, the room's mobs about %.0f",
                        room,
                        y,
                        first,
                        floor
                     )
                  );
               }

               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   void remember(ClientLevel level, LocalPlayer self) {
      for (int id : StarredTracker.starred().keySet()) {
         Entity mob = level.getEntity(id);
         if (MobTags.alive(mob)) {
            this.known.put(id, mob.blockPosition());
            if (!this.firstY.containsKey(id)) {
               Room room = ClearMap.roomOf(mob.blockPosition());
               if (room != null) {
                  this.firstY.put(id, mob.getY());
                  this.firstRoom.put(id, room.data().name());
                  this.clear.floorOf.remove(room.data().name());
               }
            }

            if (mob.getY() > 74.0 && !this.clear.raisedMinibosses.contains(id) && "Stairs".equals(this.firstRoom.get(id)) && MobTags.raisedOddOne(level, mob)) {
               this.clear.raisedMinibosses.add(id);
               Logger.info(
                  String.format(
                     Locale.ROOT,
                     "auto clear leaves %s's raised miniboss alone at %s (y %.1f, the doorways' floor %.0f): %s",
                     "Stairs",
                     mob.blockPosition().toShortString(),
                     mob.getY(),
                     69.0,
                     MobTags.tagName(level, mob)
                  )
               );
            }
         }
      }

      List<Room> emptied = new ArrayList();
      this.known.entrySet().removeIf(mob -> {
         Entity entity = level.getEntity((Integer)mob.getKey());
         boolean gone = entity != null ? !entity.isAlive() : ((BlockPos)mob.getValue()).distSqr(self.blockPosition()) < 1024.0;
         if (gone) {
            this.clear.lastDeath = this.clear.clicker.tick();
            Room roomx = ClearMap.roomOf((BlockPos)mob.getValue());
            if (roomx != null) {
               emptied.add(roomx);
            }
         }

         return gone;
      });

      for (Room room : emptied) {
         if (!this.cleared.contains(room.data().name()) && this.noneLeftIn(level, room)) {
            if (ClearMap.onServer()) {
               if (ClearMap.clearable(room)) {
                  this.provisional.put(room.data().name(), this.clear.clicker.tick());
               }
            } else {
               this.doneWith(room);
            }
         }
      }
   }

   void doneWith(Room room) {
      String name = room.data().name();
      Long since = (Long)this.provisional.get(name);
      if (!ClearMap.mapLive()
         || !ClearMap.clearable(room)
         || room.data().type() == RoomType.TRAP
         || ClearMap.ticked(room)
         || since != null && this.clear.clicker.tick() - since >= 200L) {
         this.cleared.add(name);
         this.provisional.remove(name);
      } else {
         this.provisional.putIfAbsent(name, this.clear.clicker.tick());
      }
   }
}
