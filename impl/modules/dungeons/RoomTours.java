package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.RoomConnections;
import com.notmeower.client.etherpath.dungeon.RoomRoute;
import com.notmeower.client.etherpath.dungeon.RoomRoute.Crossing;
import com.notmeower.client.etherpath.plan.Cluster;
import com.notmeower.client.etherpath.plan.ClusterOrder;
import com.notmeower.client.etherpath.plan.SegmentInfo;
import com.notmeower.client.etherpath.plan.ClusterOrder.Constraint;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Clump;
import com.notmeower.client.impl.modules.dungeons.ClearRoute.Stop;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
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
final class RoomTours {
   private final AutoClearModule clear;
   String tourRoom;
   final Set<Integer> tourIds = new HashSet();
   final List<Set<Integer>> tourStops = new ArrayList();
   long tourPlanned = -4611686018427387904L;
   private static final int TOUR_MAX_STOPS = 9;
   private static final long TOUR_REPLAN_TICKS = 40L;
   private static final long TOUR_MIN_TICKS = 10L;

   RoomTours(AutoClearModule clear) {
      this.clear = clear;
   }

   void reset() {
      this.tourRoom = null;
      this.tourIds.clear();
      this.tourStops.clear();
      this.tourPlanned = -4611686018427387904L;
   }

   Clump tourStop(LocalPlayer self, Room room, List<Entity> all) {
      List<Entity> here = new ArrayList();

      for (Entity mob : all) {
         if (room.equals(ClearMap.roomOf(mob.blockPosition()))) {
            here.add(mob);
         }
      }

      if (here.size() < 2) {
         return null;
      } else {
         long now = this.clear.clicker.tick();
         boolean fresh = !room.data().name().equals(this.tourRoom) || now - this.tourPlanned >= 40L;

         for (Entity mobx : here) {
            if (!this.tourIds.contains(mobx.getId())) {
               fresh = true;
               break;
            }
         }

         if (fresh && now - this.tourPlanned >= 10L) {
            this.planTour(self, self.level() instanceof ClientLevel level ? this.tourExit(level, room) : null, room, here);
            this.tourPlanned = now;
         }

         for (Set<Integer> stop : this.tourStops) {
            List<Entity> left = new ArrayList();

            for (Entity mobxx : here) {
               if (stop.contains(mobxx.getId())) {
                  left.add(mobxx);
               }
            }

            if (!left.isEmpty()) {
               double reach2 = 4.0 * this.clear.radius() * this.clear.radius();
               List<Entity> group = new ArrayList(left);

               for (Entity mobxxx : here) {
                  if (!group.contains(mobxxx)) {
                     for (Entity in : left) {
                        if (mobxxx.distanceToSqr(in) <= reach2) {
                           group.add(mobxxx);
                           break;
                        }
                     }
                  }
               }

               return new Clump(room, group);
            }
         }

         return null;
      }
   }

   private Vec3 tourExit(ClientLevel level, Room room) {
      Stop onward = this.clear.route.has(room) ? this.clear.route.after(room.data().name()) : this.clear.route.next();
      if (onward == null) {
         return null;
      } else if (onward.isDoor()) {
         return Vec3.atBottomCenterOf(RoomConnections.face(onward.door().doorCell(), onward.door().doorSide()));
      } else {
         List<Crossing> way = RoomRoute.to(level, room, onward.name());
         return way.isEmpty() ? null : Vec3.atBottomCenterOf(((Crossing)way.getFirst()).exit());
      }
   }

   private void planTour(LocalPlayer self, Vec3 exit, Room room, List<Entity> mobs) {
      this.tourRoom = room.data().name();
      this.tourIds.clear();
      this.tourStops.clear();
      List<Entity> uncovered = new ArrayList(mobs);
      double r2 = this.clear.radius() * this.clear.radius();
      List<Vec3> spots = new ArrayList();
      List<Set<Integer>> caught = new ArrayList();

      while (!uncovered.isEmpty() && spots.size() < 9) {
         Entity centre = null;
         int most = -1;

         for (Entity candidate : uncovered) {
            int count = 0;

            for (Entity other : uncovered) {
               if (other.distanceToSqr(candidate) <= r2) {
                  count++;
               }
            }

            if (count > most) {
               most = count;
               centre = candidate;
            }
         }

         Set<Integer> ids = new HashSet();
         Iterator<Entity> it = uncovered.iterator();

         while (it.hasNext()) {
            Entity otherx = (Entity)it.next();
            if (otherx.distanceToSqr(centre) <= r2) {
               ids.add(otherx.getId());
               it.remove();
            }
         }

         spots.add(centre.position());
         caught.add(ids);
      }

      for (Entity mob : mobs) {
         this.tourIds.add(mob.getId());
      }

      if (spots.size() < 2) {
         this.tourStops.addAll(caught);
      } else {
         List<Vec3> points = new ArrayList();
         points.add(self.position());
         points.addAll(spots);
         Set<Constraint> last = new HashSet();
         if (exit != null) {
            points.add(exit);

            for (int i = 1; i <= spots.size(); i++) {
               last.add(new Constraint(i, spots.size() + 1));
            }
         }

         int n = points.size();
         SegmentInfo[][] table = new SegmentInfo[n][n];
         List<Cluster> stops = new ArrayList();

         for (int i = 0; i < n; i++) {
            stops.add(new Cluster(List.of(), List.of()));

            for (int j = 0; j < n; j++) {
               Vec3 a = (Vec3)points.get(i);
               Vec3 b = (Vec3)points.get(j);
               long cost = Math.round(10.0 * (Math.hypot(a.x - b.x, a.z - b.z) + 2.0 * Math.abs(a.y - b.y)));
               table[i][j] = new SegmentInfo(cost, null, null);
            }
         }

         List<Integer> order = ClusterOrder.best(stops, table, last, Set.of(), false, 0);
         if (order.isEmpty()) {
            this.tourStops.addAll(caught);
         } else {
            for (int index : order) {
               if (index > 0 && index <= spots.size()) {
                  this.tourStops.add((Set)caught.get(index - 1));
               }
            }

            Logger.info("auto clear tours " + this.tourRoom + ", " + mobs.size() + " mobs in " + this.tourStops.size() + " stops, tick " + self.tickCount);
         }
      }
   }
}
