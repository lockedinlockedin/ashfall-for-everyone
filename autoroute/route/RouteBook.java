package com.notmeower.client.autoroute.route;

import com.notmeower.client.autoroute.api.Step;
import com.notmeower.client.autoroute.ring.PlacedRing;
import com.notmeower.client.autoroute.ring.Ring;
import com.notmeower.client.autoroute.ring.RingRunner;
import com.notmeower.client.autoroute.route.RouteBook.Snapshot;
import com.notmeower.client.autoroute.steps.BreakAction;
import com.notmeower.client.autoroute.steps.BreakAction$Destroy;
import com.notmeower.client.autoroute.steps.EtherwarpAction;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;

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
public final class RouteBook {
   private final Map<String, List<Ring>> routes = new LinkedHashMap();
   private final Map<String, List<RouteBook.StasisPoint>> stasis = new LinkedHashMap();
   private String active;
   private static final int UNDO_DEPTH = 64;
   private final Deque<Snapshot> undoStack = new ArrayDeque();
   private final Deque<Snapshot> redoStack = new ArrayDeque();
   private int version;
   private List<PlacedRing> placedCache;
   private List<List<BlockPos>> stasisCache;
   private int cachedVersion = -1;
   private Room cachedRoom;
   private static final double EDIT_REACH = 6.0;

   public void snapshot() {
      this.undoStack.push(this.copy());

      while (this.undoStack.size() > 64) {
         this.undoStack.removeLast();
      }

      this.redoStack.clear();
   }

   private Snapshot copy() {
      Map<String, List<Ring>> rings = new LinkedHashMap();
      this.routes.forEach((id, list) -> rings.put(id, new ArrayList(list)));
      Map<String, List<RouteBook.StasisPoint>> points = new LinkedHashMap();
      this.stasis.forEach((id, list) -> points.put(id, new ArrayList(list)));
      return new Snapshot(rings, points, this.active);
   }

   private void restoreFrom(Snapshot snapshot) {
      this.changed();
      this.routes.clear();
      snapshot.routes().forEach((id, list) -> this.routes.put(id, new ArrayList(list)));
      this.stasis.clear();
      snapshot.stasis().forEach((id, list) -> this.stasis.put(id, new ArrayList(list)));
      this.active = snapshot.active();
   }

   public boolean undo() {
      if (this.undoStack.isEmpty()) {
         return false;
      } else {
         this.redoStack.push(this.copy());
         this.restoreFrom((Snapshot)this.undoStack.pop());
         return true;
      }
   }

   public boolean redo() {
      if (this.redoStack.isEmpty()) {
         return false;
      } else {
         this.undoStack.push(this.copy());
         this.restoreFrom((Snapshot)this.redoStack.pop());
         return true;
      }
   }

   public void select(String id) {
      this.active = id;
      this.changed();
   }

   private void changed() {
      this.version++;
   }

   public int version() {
      return this.version;
   }

   private void refresh(Room room) {
      if (this.cachedVersion != this.version || this.cachedRoom != room) {
         this.cachedVersion = this.version;
         this.cachedRoom = room;
         this.placedCache = null;
         this.stasisCache = null;
      }
   }

   public String selected() {
      return this.active;
   }

   public List<String> ids() {
      Set<String> out = new LinkedHashSet(this.routes.keySet());
      out.addAll(this.stasis.keySet());
      return List.copyOf(out);
   }

   public List<Ring> rings(String id) {
      return List.copyOf((Collection)this.routes.getOrDefault(id, List.of()));
   }

   public boolean remove(String id) {
      boolean hadStasis = this.stasis.remove(id) != null;
      boolean hadRings = this.routes.remove(id) != null;
      if (!hadStasis && !hadRings) {
         return false;
      } else {
         if (id.equals(this.active)) {
            this.active = null;
         }

         this.changed();
         return true;
      }
   }

   public void clear() {
      this.routes.clear();
      this.stasis.clear();
      this.active = null;
      this.changed();
   }

   public Ring record(String id, BlockPos pos, Room room, Step action) {
      return this.record(id, pos, room, action, false);
   }

   public Ring record(String id, BlockPos pos, Room room, Step action, boolean start) {
      this.changed();
      Ring made = new Ring(
         room == null ? null : room.data().name(),
         room == null ? pos : room.toRelative(pos),
         room == null ? action : RouteFrames.toRelative(action, room),
         start
      );
      ((List)this.routes.computeIfAbsent(id, key -> new ArrayList())).add(made);
      this.active = id;
      return made;
   }

   public boolean mark(String id, Ring ring, boolean start) {
      this.changed();
      List<Ring> list = (List<Ring>)this.routes.get(id);
      if (list == null) {
         return false;
      } else {
         int at = indexOfIdentity(list, ring);
         if (at >= 0 && ring.start() != start) {
            list.set(at, new Ring(ring.room(), ring.pos(), ring.action(), start));
            return true;
         } else {
            return false;
         }
      }
   }

   public void restore(String id, Ring ring) {
      this.changed();
      ((List)this.routes.computeIfAbsent(id, key -> new ArrayList())).add(ring);
   }

   public boolean drop(Ring ring) {
      this.changed();

      for (List<Ring> list : this.routes.values()) {
         if (list.removeIf(held -> held == ring)) {
            return true;
         }
      }

      return false;
   }

   public boolean reorder(String id, Ring ring, int by) {
      this.changed();
      List<Ring> list = (List<Ring>)this.routes.get(id);
      if (list == null) {
         return false;
      } else {
         int from = indexOfIdentity(list, ring);
         if (from < 0) {
            return false;
         } else {
            List<Integer> sharing = new ArrayList();

            for (int i = 0; i < list.size(); i++) {
               Ring other = (Ring)list.get(i);
               if (other.pos().equals(ring.pos()) && Objects.equals(other.room(), ring.room())) {
                  sharing.add(i);
               }
            }

            int slot = sharing.indexOf(from);
            int wanted = slot + by;
            if (slot >= 0 && wanted >= 0 && wanted < sharing.size()) {
               int to = (Integer)sharing.get(wanted);
               list.remove(from);
               list.add(to, ring);
               return true;
            } else {
               return false;
            }
         }
      }
   }

   private static int indexOfIdentity(List<Ring> list, Ring ring) {
      for (int i = 0; i < list.size(); i++) {
         if (list.get(i) == ring) {
            return i;
         }
      }

      return -1;
   }

   public boolean reaim(String id, Ring ring, Room room, Step action) {
      this.changed();
      List<Ring> list = (List<Ring>)this.routes.get(id);
      if (list == null) {
         return false;
      } else {
         int at = indexOfIdentity(list, ring);
         if (at < 0) {
            return false;
         } else {
            Step stored = ring.roomRelative() && room != null && room.located() && room.data().name().equals(ring.room())
               ? RouteFrames.toRelative(action, room)
               : action;
            list.set(at, new Ring(ring.room(), ring.pos(), stored, ring.start()));
            return true;
         }
      }
   }

   public int removeRoom(String room) {
      this.changed();
      List<Ring> list = (List<Ring>)this.routes.get(this.active);
      if (list == null) {
         return 0;
      } else {
         int before = list.size();
         list.removeIf(ring -> Objects.equals(ring.room(), room));
         return before - list.size();
      }
   }

   public int[] copyRoom(String from, String into, String room) {
      this.changed();
      int rings = 0;

      for (Ring ring : this.rings(from)) {
         if (Objects.equals(ring.room(), room)) {
            ((List)this.routes.computeIfAbsent(into, key -> new ArrayList())).add(new Ring(ring.room(), ring.pos(), ring.action(), ring.start()));
            rings++;
         }
      }

      int points = 0;

      for (RouteBook.StasisPoint point : this.stasisPoints(from)) {
         if (Objects.equals(point.room(), room)) {
            List<RouteBook.StasisPoint> held = (List<RouteBook.StasisPoint>)this.stasis.computeIfAbsent(into, key -> new ArrayList());
            if (!held.contains(point)) {
               held.add(point);
               points++;
            }
         }
      }

      return new int[]{rings, points};
   }

   public int[] clearRoute() {
      this.changed();
      List<Ring> rings = (List<Ring>)this.routes.get(this.active);
      List<RouteBook.StasisPoint> points = (List<RouteBook.StasisPoint>)this.stasis.get(this.active);
      int hadRings = rings == null ? 0 : rings.size();
      int hadPoints = points == null ? 0 : points.size();
      if (rings != null) {
         rings.clear();
      }

      if (points != null) {
         points.clear();
      }

      return new int[]{hadRings, hadPoints};
   }

   public List<PlacedRing> place(String id, Room room) {
      List<PlacedRing> out = new ArrayList();

      for (Ring ring : (List)this.routes.getOrDefault(id, List.of())) {
         PlacedRing here = ring.place(room);
         if (here != null) {
            out.add(here);
         }
      }

      return out;
   }

   public List<PlacedRing> placed() {
      Room room = DungeonScanner.current();
      this.refresh(room);
      if (this.placedCache == null) {
         this.placedCache = List.copyOf(this.place(this.active, room));
      }

      return this.placedCache;
   }

   public List<PlacedRing> at(BlockPos world) {
      List<PlacedRing> out = new ArrayList();

      for (PlacedRing ring : this.placed()) {
         if (ring.pos().equals(world)) {
            out.add(ring);
         }
      }

      return out;
   }

   public PlacedRing nearest(BlockPos pos) {
      PlacedRing best = null;
      double closest = Double.MAX_VALUE;

      for (PlacedRing ring : this.placed()) {
         double away = ring.pos().distSqr(pos);
         if (away < closest) {
            closest = away;
            best = ring;
         }
      }

      return best;
   }

   public int size() {
      return ((List)this.routes.getOrDefault(this.active, List.of())).size();
   }

   public int arm(RingRunner runner) {
      List<PlacedRing> rings = this.placed();
      if (runner.arm(rings)) {
         RouteWatch.note("REARM — the rings changed while a route was running, so it was dropped");
      }

      return rings.size();
   }

   public List<PlacedRing> destroyNodes() {
      List<PlacedRing> out = new ArrayList();

      for (PlacedRing ring : this.placed()) {
         if (ring.action() instanceof BreakAction$Destroy) {
            out.add(ring);
         }
      }

      return out;
   }

   public PlacedRing destroyNear(BlockPos at) {
      PlacedRing best = null;
      double nearest = Double.MAX_VALUE;

      for (PlacedRing node : this.destroyNodes()) {
         double away = at == null ? 0.0 : node.pos().distSqr(at);
         if (best == null || away < nearest) {
            best = node;
            nearest = away;
         }
      }

      return best;
   }

   public List<BlockPos> destroyBlocksNear(BlockPos at) {
      PlacedRing node = this.destroyNear(at);
      return node != null && node.action() instanceof BreakAction$Destroy destroy ? destroy.positions() : List.of();
   }

   public int toggleDestroy(String id, BlockPos standing, Room room, BlockPos block) {
      PlacedRing node = this.destroyNear(standing);
      if (node != null && standing != null && !(node.pos().distSqr(standing) > 36.0) && node.action() instanceof BreakAction$Destroy destroy) {
         List<BlockPos> blocks = new ArrayList(destroy.positions());
         if (!blocks.remove(block)) {
            blocks.add(block);
         }

         return this.reaim(id, node.source(), room, new BreakAction$Destroy(blocks)) ? blocks.size() : -1;
      } else {
         return -1;
      }
   }

   public void addStasisPoint(String id, List<BlockPos> blocks, Room room) {
      this.changed();
      ((List)this.stasis.computeIfAbsent(id, key -> new ArrayList())).add(stasisPoint(blocks, room));
      this.active = id;
   }

   public void restoreStasis(String id, String room, List<BlockPos> blocks) {
      this.changed();
      ((List)this.stasis.computeIfAbsent(id, key -> new ArrayList())).add(new RouteBook.StasisPoint(room, blocks));
   }

   private static RouteBook.StasisPoint stasisPoint(List<BlockPos> blocks, Room room) {
      if (room != null && room.located()) {
         List<BlockPos> relative = new ArrayList(blocks.size());

         for (BlockPos block : blocks) {
            relative.add(room.toRelative(block));
         }

         return new RouteBook.StasisPoint(room.data().name(), relative);
      } else {
         return new RouteBook.StasisPoint(null, List.copyOf(blocks));
      }
   }

   public List<RouteBook.StasisPoint> stasisPoints(String id) {
      return List.copyOf((Collection)this.stasis.getOrDefault(id, List.of()));
   }

   public void removeLastStasisPoint(String id) {
      this.changed();
      List<RouteBook.StasisPoint> points = (List<RouteBook.StasisPoint>)this.stasis.get(id);
      if (points != null && !points.isEmpty()) {
         points.remove(points.size() - 1);
      }
   }

   public List<List<BlockPos>> placedStasis() {
      Room room = DungeonScanner.current();
      this.refresh(room);
      if (this.stasisCache == null) {
         List<List<BlockPos>> out = new ArrayList();

         for (RouteBook.StasisPoint point : (List)this.stasis.getOrDefault(this.active, List.of())) {
            List<BlockPos> resolved = resolveStasis(point, room);
            if (resolved != null) {
               out.add(List.copyOf(resolved));
            }
         }

         this.stasisCache = List.copyOf(out);
      }

      return this.stasisCache;
   }

   private static List<BlockPos> resolveStasis(RouteBook.StasisPoint point, Room room) {
      if (!point.roomRelative()) {
         return point.blocks();
      } else if (room != null && room.located() && room.data().name().equals(point.room())) {
         List<BlockPos> world = new ArrayList(point.blocks().size());

         for (BlockPos block : point.blocks()) {
            world.add(room.toWorld(block));
         }

         return world;
      } else {
         return null;
      }
   }

   public boolean stasisAt(BlockPos world) {
      for (List<BlockPos> group : this.placedStasis()) {
         if (group.contains(world)) {
            return true;
         }
      }

      return false;
   }

   public boolean replaceLastStasisPoint(String id, List<BlockPos> blocks, Room room) {
      this.changed();
      List<RouteBook.StasisPoint> points = (List<RouteBook.StasisPoint>)this.stasis.get(id);
      if (points != null && !points.isEmpty()) {
         points.set(points.size() - 1, stasisPoint(blocks, room));
         return true;
      } else {
         return false;
      }
   }

   public boolean removeStasisBlock(BlockPos world) {
      this.changed();
      Room room = DungeonScanner.current();
      List<RouteBook.StasisPoint> points = (List<RouteBook.StasisPoint>)this.stasis.get(this.active);
      if (points == null) {
         return false;
      } else {
         for (int i = 0; i < points.size(); i++) {
            RouteBook.StasisPoint point = (RouteBook.StasisPoint)points.get(i);
            List<BlockPos> here = resolveStasis(point, room);
            if (here != null && here.contains(world)) {
               List<BlockPos> kept = new ArrayList(here);
               kept.remove(world);
               if (kept.isEmpty()) {
                  points.remove(i);
               } else {
                  points.set(i, stasisPoint(kept, room));
               }

               return true;
            }
         }

         return false;
      }
   }

   public BlockPos removeStasisNear(BlockPos pos) {
      this.changed();
      Room room = DungeonScanner.current();
      List<RouteBook.StasisPoint> points = (List<RouteBook.StasisPoint>)this.stasis.get(this.active);
      if (points == null) {
         return null;
      } else {
         RouteBook.StasisPoint doomed = null;
         BlockPos at = null;
         double bestDistance = Double.MAX_VALUE;

         for (RouteBook.StasisPoint point : points) {
            List<BlockPos> resolved = resolveStasis(point, room);
            if (resolved != null) {
               for (BlockPos block : resolved) {
                  double distance = block.distSqr(pos);
                  if (distance < bestDistance) {
                     bestDistance = distance;
                     doomed = point;
                     at = block;
                  }
               }
            }
         }

         if (doomed == null) {
            return null;
         } else {
            points.remove(doomed);
            return at;
         }
      }
   }

   public BlockPos nearestStasisBlock(BlockPos pos) {
      BlockPos best = null;
      double closest = Double.MAX_VALUE;

      for (List<BlockPos> group : this.placedStasis()) {
         for (BlockPos block : group) {
            double away = block.distSqr(pos);
            if (away < closest) {
               closest = away;
               best = block;
            }
         }
      }

      return best;
   }

   public List<String> describeChains(String currentRoom) {
      List<String> out = new ArrayList();
      this.routes.forEach((id, list) -> {
         long here = list.stream().filter(ring -> Objects.equals(ring.room(), currentRoom)).count();
         out.add((id.equals(this.active) ? "> " : "  ") + id + ": " + list.size() + " ring(s)" + (currentRoom == null ? "" : ", " + here + " in this room"));
      });
      return out;
   }

   public List<String> describe(String id) {
      List<Ring> list = (List<Ring>)this.routes.getOrDefault(id, List.of());
      List<String> out = new ArrayList(list.size());

      for (int i = 0; i < list.size(); i++) {
         Ring ring = (Ring)list.get(i);
         out.add(i + 1 + ". " + ring.pos().toShortString() + (ring.room() == null ? " (world)" : " (" + ring.room() + ")") + ": " + ring.action().describe());
      }

      return out;
   }

   public List<BlockPos> brokenBefore(PlacedRing stop) {
      List<BlockPos> gone = new ArrayList();

      for (PlacedRing ring : this.placed()) {
         if (ring.source() == stop.source()) {
            break;
         }

         if (ring.action() instanceof BreakAction breaker) {
            gone.addAll(breaker.positions());
         }
      }

      return gone;
   }

   public List<PlacedRing> hops() {
      List<PlacedRing> out = new ArrayList();

      for (PlacedRing ring : this.placed()) {
         if (ring.action() instanceof EtherwarpAction) {
            out.add(ring);
         }
      }

      return out;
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
   public record StasisPoint(String room, List<BlockPos> blocks) {
      public boolean roomRelative() {
         return this.room != null;
      }
   }
}
