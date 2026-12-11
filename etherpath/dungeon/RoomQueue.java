package com.notmeower.client.etherpath.dungeon;

import com.notmeower.client.autoroute.ring.Ring;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.dungeon.RoomQueue.Entry;
import com.notmeower.client.etherpath.dungeon.RoomQueue.Phase;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.SecretCount;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.dungeons.AutoSecretsModule;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
public final class RoomQueue {
   public static final long HOLD_MS = 350L;
   public static final long FADE_MS = 450L;
   private static final int AWAY_TICKS = 60;
   private static final int IDLE_TICKS = 25;
   private static final long RETRY_MS = 1000L;
   private static final int MAX_REFUSALS = 5;
   private static final List<Entry> entries = new ArrayList();
   private static final Set<String> ended = new HashSet();
   private static final Set<String> done = new HashSet();
   private static boolean autoHeld;

   private RoomQueue() {
   }

   public static List<Entry> entries() {
      return entries;
   }

   public static String add(String roomName) {
      for (Entry entry : entries) {
         if (entry.room.equalsIgnoreCase(roomName)) {
            return roomName + " is already queued";
         }
      }

      String off = offline();
      if (off != null) {
         return off;
      } else {
         entries.add(new Entry(roomName, false));
         int waiting = 0;

         for (Entry entryx : entries) {
            if (entryx.phase != Phase.DONE) {
               waiting++;
            }
         }

         return "queued " + roomName + " (#" + waiting + ")";
      }
   }

   public static void plan(List<String> rooms, boolean hold) {
      autoHeld = hold;
      Map<String, Entry> kept = new HashMap();
      entries.removeIf(entryx -> {
         if (entryx.auto && entryx.phase == Phase.WAITING) {
            kept.put(entryx.room.toLowerCase(Locale.ROOT), entryx);
            return true;
         } else {
            return false;
         }
      });

      for (String room : rooms) {
         if (!queued(room)) {
            Entry entry = (Entry)kept.get(room.toLowerCase(Locale.ROOT));
            entries.add(entry != null ? entry : new Entry(room, true));
         }
      }
   }

   public static void dropAuto() {
      autoHeld = false;
      entries.removeIf(entry -> entry.auto && entry.phase == Phase.WAITING);
   }

   public static int done() {
      return done.size();
   }

   public static boolean ended(String room) {
      return ended.contains(room.toLowerCase(Locale.ROOT));
   }

   private static boolean queued(String room) {
      for (Entry entry : entries) {
         if (entry.room.equalsIgnoreCase(room)) {
            return true;
         }
      }

      return false;
   }

   public static void cancelWaiting() {
      int before = entries.size();
      entries.removeIf(entry -> entry.phase == Phase.WAITING && !entry.auto);
      int dropped = before - entries.size();
      if (dropped > 0) {
         Chat.send("Nav: queue cancelled, " + dropped + " room(s) dropped");
      }
   }

   public static void clear() {
      for (Entry entry : entries) {
         remember(entry);
      }

      entries.clear();
   }

   public static void reset() {
      autoHeld = false;
      entries.clear();
      ended.clear();
      done.clear();
   }

   private static void remember(Entry entry) {
      if (entry.phase == Phase.DONE || entry.phase == Phase.GONE) {
         ended.add(entry.room.toLowerCase(Locale.ROOT));
      }

      if (entry.phase == Phase.DONE) {
         done.add(entry.room.toLowerCase(Locale.ROOT));
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void tick() {
      if (!entries.isEmpty()) {
         long now = System.currentTimeMillis();

         for (Entry entry : entries) {
            remember(entry);
         }

         entries.removeIf(entryx -> entryx.phase == Phase.GONE || entryx.phase == Phase.DONE && now - entryx.doneAt > 800L);
         Entry head = null;

         for (Entry entry : entries) {
            if (entry.phase != Phase.DONE) {
               head = entry;
               break;
            }
         }

         if (head != null) {
            switch (head.phase.ordinal()) {
               case 0:
                  if (!head.auto || !autoHeld) {
                     start(head, now);
                  }
                  break;
               case 1:
                  if (!CrossRoomRun.running()) {
                     entries.clear();
                     AutoSecretsModule.halt("the trip was stopped");
                  }
                  break;
               case 2:
                  work(head, now);
            }
         }
      }
   }

   private static void start(Entry head, long now) {
      if (now >= head.retryAt) {
         String off = offline();
         if (off != null) {
            Chat.warn("Nav: room queue cleared, " + off + ".");
            entries.clear();
         } else {
            AutoRouteModule routes = AutoRouteModule.I;
            if (!CrossRoomRun.running() && !RouteRunner.running() && !SecretRun.running() && !routes.rings().running()) {
               String config = routes.book().selected();
               List<Ring> rings = new ArrayList();
               if (config != null) {
                  for (Ring ring : routes.book().rings(config)) {
                     if (ring.roomRelative() && ring.room().equalsIgnoreCase(head.room)) {
                        rings.add(ring);
                     }
                  }
               }

               head.rings = rings;
               head.away = 0;
               head.idle = 0;
               head.secretsAtStart = -1;
               head.secretsFound = -1;

               for (Room room : DungeonMap.rooms()) {
                  if (room.data().name().equalsIgnoreCase(head.room)) {
                     head.secretsTotal = room.data().secrets();
                     break;
                  }
               }

               routes.rings().forgetFinished();
               if (PathfinderPointsModule.startOf(head.room) == null && inRoom(head.room)) {
                  head.phase = Phase.WORKING;
               } else {
                  head.phase = Phase.TRAVELLING;
                  String said = PathfinderPointsModule.I.goToRoomStart(head.room, failure -> {
                     if (failure == null) {
                        head.phase = Phase.WORKING;
                     } else {
                        Logger.info("nav chain queue skipped room, room=" + head.room + " why=" + failure);
                        head.phase = Phase.GONE;
                     }
                  });
                  if (head.phase == Phase.TRAVELLING && !CrossRoomRun.running()) {
                     head.phase = Phase.WAITING;
                     head.retryAt = now + 1000L;
                     if (++head.refusals >= 5) {
                        if (head.auto) {
                           Logger.info("nav queue dropped an auto room, room=" + head.room + " why=" + said);
                        } else {
                           Chat.warn("Nav: dropped " + head.room + " from the queue, " + said + ".");
                        }

                        head.phase = Phase.GONE;
                     }
                  } else {
                     Logger.info("nav chain queue set off, room=" + head.room + " reply=" + said);
                  }
               }
            }
         }
      }
   }

   private static void work(Entry head, long now) {
      AutoRouteModule routes = AutoRouteModule.I;
      if (routes == null) {
         entries.clear();
      } else {
         int found = SecretCount.found();
         if (found >= 0) {
            if (head.secretsAtStart < 0) {
               head.secretsAtStart = found;
            }

            head.secretsFound = found - head.secretsAtStart;
         }

         int done = 0;

         for (Ring ring : head.rings) {
            if (routes.rings().finished(ring)) {
               done++;
            }
         }

         head.progress = head.rings.isEmpty() ? 1.0F : (float)done / head.rings.size();
         if (done == head.rings.size()) {
            Logger.info("nav chain queue room done, room=" + head.room + " rings=" + done);
            head.phase = Phase.DONE;
            head.doneAt = now;
         } else {
            boolean running = routes.rings().running();
            head.idle = running ? 0 : head.idle + 1;
            if (inRoom(head.room) && head.idle >= (done > 0 ? 25 : 60)) {
               Logger.info("nav chain queue room idle, room=" + head.room + " rings=" + done + "/" + head.rings.size() + " idleTicks=" + head.idle);
               if (done == 0) {
                  if (!head.auto) {
                     Chat.send("Nav: nothing ran in " + head.room + ", moving on to the next room.");
                  }

                  head.phase = Phase.GONE;
               } else {
                  head.progress = 1.0F;
                  head.phase = Phase.DONE;
                  head.doneAt = now;
               }
            } else {
               if (!inRoom(head.room) && !running) {
                  if (++head.away >= 60) {
                     Logger.info("nav queue left a room, room=" + head.room + " done=" + Math.round(head.progress * 100.0F) + "%");
                     if (!head.auto) {
                        Chat.send("Nav: left " + head.room + " before its route finished, moving on to the next room.");
                     }

                     head.phase = Phase.GONE;
                  }
               } else {
                  head.away = 0;
               }
            }
         }
      }
   }

   private static boolean inRoom(String roomName) {
      Room here = DungeonScanner.current();
      return here != null && here.located() && here.data().name().equalsIgnoreCase(roomName);
   }

   public static String offline() {
      if (PathfinderPointsModule.I == null) {
         return "the Pathfinder Points module is not loaded";
      } else {
         AutoRouteModule routes = AutoRouteModule.I;
         return routes != null && routes.isEnabled() ? null : "the Auto Routes module is off (turn it on first)";
      }
   }
}
