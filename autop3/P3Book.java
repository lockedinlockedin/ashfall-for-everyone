package com.notmeower.client.autop3;

import com.notmeower.client.autop3.P3Book.Snapshot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
public final class P3Book {
   private static final int UNDO_DEPTH = 50;
   private final Map<String, List<P3Ring>> profiles = new LinkedHashMap();
   private final Map<String, String> dungeonBreakerProfiles = new LinkedHashMap();
   private String selected;
   private List<P3Ring> overlay;
   private final Deque<Snapshot> undo = new ArrayDeque();
   private final Deque<Snapshot> redo = new ArrayDeque();

   public List<String> profiles() {
      return List.copyOf(this.profiles.keySet());
   }

   public String selected() {
      return this.selected;
   }

   public boolean has(String name) {
      return this.profiles.containsKey(key(name));
   }

   public String dungeonBreakerProfile(String name) {
      return (String)this.dungeonBreakerProfiles.get(key(name));
   }

   public boolean assignDungeonBreakerProfile(String p3Profile, String dbProfile) {
      String id = key(p3Profile);
      if (!this.profiles.containsKey(id)) {
         return false;
      } else {
         this.dungeonBreakerProfiles.put(id, dbProfile);
         return true;
      }
   }

   public boolean create(String name) {
      String id = key(name);
      if (!id.isEmpty() && !this.profiles.containsKey(id)) {
         this.profiles.put(id, new ArrayList());
         this.selected = id;
         return true;
      } else {
         return false;
      }
   }

   public boolean select(String name) {
      String id = key(name);
      if (!this.profiles.containsKey(id)) {
         return false;
      } else {
         this.selected = id;
         this.rearmAll();
         return true;
      }
   }

   public boolean delete(String name) {
      String id = key(name);
      if (this.profiles.remove(id) == null) {
         return false;
      } else {
         this.dungeonBreakerProfiles.remove(id);
         if (id.equals(this.selected)) {
            this.selected = this.profiles.isEmpty() ? null : (String)this.profiles.keySet().iterator().next();
         }

         return true;
      }
   }

   public List<P3Ring> rings() {
      return this.selected == null ? List.of() : (List)this.profiles.getOrDefault(this.selected, List.of());
   }

   public void overlay(List<P3Ring> rings) {
      this.overlay = rings;
   }

   public List<P3Ring> overlay() {
      return this.overlay;
   }

   public List<P3Ring> live() {
      return this.overlay != null ? this.overlay : this.rings();
   }

   List<P3Ring> mutableRings() {
      return this.selected == null ? null : (List)this.profiles.get(this.selected);
   }

   void put(String name, List<P3Ring> rings) {
      String id = key(name);
      if (!id.isEmpty()) {
         this.profiles.put(id, new ArrayList(rings));
         if (this.selected == null) {
            this.selected = id;
         }
      }
   }

   void forgetProfiles() {
      this.profiles.clear();
      this.dungeonBreakerProfiles.clear();
      this.selected = null;
   }

   void selectSilently(String name) {
      String id = key(name);
      if (this.profiles.containsKey(id)) {
         this.selected = id;
      }
   }

   public boolean add(P3Ring ring) {
      List<P3Ring> rings = this.mutableRings();
      if (rings == null) {
         return false;
      } else {
         rings.add(ring);
         return true;
      }
   }

   public boolean remove(P3Ring ring) {
      List<P3Ring> rings = this.mutableRings();
      return rings != null && rings.remove(ring);
   }

   public void clear() {
      List<P3Ring> rings = this.mutableRings();
      if (rings != null) {
         rings.clear();
      }
   }

   public P3Ring at(Vec3 point) {
      P3Ring best = null;
      double bestDistance = Double.MAX_VALUE;

      for (P3Ring ring : this.rings()) {
         if (ring.contains(point)) {
            double distance = ring.centre().distanceToSqr(point);
            if (distance <= bestDistance) {
               bestDistance = distance;
               best = ring;
            }
         }
      }

      return best;
   }

   public P3Ring numbered(int number) {
      List<P3Ring> rings = this.rings();
      return number >= 1 && number <= rings.size() ? (P3Ring)rings.get(number - 1) : null;
   }

   public int numberOf(P3Ring ring) {
      return this.live().indexOf(ring) + 1;
   }

   public P3Ring nearest(Vec3 point) {
      P3Ring best = null;
      double bestDistance = Double.MAX_VALUE;

      for (P3Ring ring : this.rings()) {
         double distance = ring.centre().distanceToSqr(point);
         if (distance < bestDistance) {
            bestDistance = distance;
            best = ring;
         }
      }

      return best;
   }

   public void rearmAll() {
      for (P3Ring ring : this.live()) {
         if (!ring.firesOnce() || !ring.activated()) {
            ring.rearm();
         }
      }
   }

   public void snapshot() {
      if (this.selected != null) {
         this.undo.addLast(new Snapshot(this.selected, copy(this.rings())));

         while (this.undo.size() > 50) {
            this.undo.removeFirst();
         }

         this.redo.clear();
      }
   }

   public boolean undo() {
      return this.restore(this.undo, this.redo);
   }

   public boolean redo() {
      return this.restore(this.redo, this.undo);
   }

   private boolean restore(Deque<Snapshot> from, Deque<Snapshot> to) {
      if (from.isEmpty()) {
         return false;
      } else {
         Snapshot going = (Snapshot)from.removeLast();
         List<P3Ring> current = (List<P3Ring>)this.profiles.get(going.profile());
         if (current == null) {
            return false;
         } else {
            to.addLast(new Snapshot(going.profile(), copy(current)));
            current.clear();
            current.addAll(going.rings());
            this.selected = going.profile();
            return true;
         }
      }
   }

   private static List<P3Ring> copy(List<P3Ring> rings) {
      List<P3Ring> copied = new ArrayList(rings.size());

      for (P3Ring ring : rings) {
         P3Ring clone = new P3Ring(ring.centre(), ring.radius(), ring.height(), ring.action());

         for (P3Gate gate : ring.gates()) {
            clone.gate(gate);
         }

         clone.delay(ring.delay());
         copied.add(clone);
      }

      return copied;
   }

   private static String key(String name) {
      return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
   }
}
