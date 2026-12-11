package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.impl.dungeon.api.DungeonPhase;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.DungeonScore;
import com.notmeower.client.impl.dungeon.api.DungeonScore$Reading;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.dungeons.ClearRoute.Stop;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;

public class SoloClearBotModule extends Module {
   public static SoloClearBotModule I;
   private static final String START_LINE = "Starting in 1 second.";
   private static final Pattern COLOUR_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private SoloClearBotModule.Stage stage = SoloClearBotModule.Stage.WAITING;
   private String typeBefore;
   private String doorsBefore;
   private boolean turnedOnClear;
   private boolean turnedOnSecrets;
   private boolean turnedOnRoutes;
   private boolean turnedOnPoints;
   private final Set<String> secreted = new HashSet();
   private boolean secretsDone;
   private DungeonScore$Reading last = new DungeonScore$Reading(-1, -1.0, -1, -1);
   private boolean refused;

   public SoloClearBotModule() {
      super("Solo Clear Bot", "Clears the floor a branch at a time, doing each branch's secrets, until S+", Category.DUNGEONS, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      this.stage = SoloClearBotModule.Stage.WAITING;
      this.typeBefore = null;
      this.doorsBefore = null;
      this.turnedOnClear = this.turnedOnSecrets = this.turnedOnRoutes = this.turnedOnPoints = false;
      this.secreted.clear();
      this.secretsDone = false;
      this.last = new DungeonScore$Reading(-1, -1.0, -1, -1);
      this.refused = false;
      if (!LocationUtils.isCurrentArea(Island.DUNGEON) || LocationUtils.inDungeonBoss()) {
         this.refused = true;
      } else if (AutoClearModule.I != null && AutoSecretsModule.I != null) {
         if (runStarted()) {
            Chat.send("Solo Clear Bot: on, the run is under way, clearing now.");
            this.startClear();
         } else {
            Chat.send("Solo Clear Bot: on, clearing from the countdown.");
         }
      } else {
         this.refused = true;
      }
   }

   @Override
   protected void onDisable() {
      AutoClearModule clear = AutoClearModule.I;
      if (clear != null) {
         if (this.turnedOnClear && clear.isEnabled()) {
            clear.setEnabled(false);
         }

         if (this.typeBefore != null) {
            clear.type.setValue(this.typeBefore);
            this.typeBefore = null;
         }

         if (this.doorsBefore != null) {
            clear.doors.setValue(this.doorsBefore);
            this.doorsBefore = null;
         }
      }

      AutoSecretsModule secrets = AutoSecretsModule.I;
      if (secrets != null && this.turnedOnSecrets && secrets.isEnabled()) {
         secrets.setEnabled(false);
      }

      if (this.turnedOnRoutes && AutoRouteModule.I != null && AutoRouteModule.I.isEnabled()) {
         AutoRouteModule.I.setEnabled(false);
      }

      if (this.turnedOnPoints && PathfinderPointsModule.I != null && PathfinderPointsModule.I.isEnabled()) {
         PathfinderPointsModule.I.setEnabled(false);
      }

      this.turnedOnClear = this.turnedOnSecrets = this.turnedOnRoutes = this.turnedOnPoints = false;
   }

   private static boolean runStarted() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self != null && (self.getInventory().getItem(8).get(DataComponents.MAP_ID) != null || PhaseTracker.current() != DungeonPhase.NONE);
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (this.stage == SoloClearBotModule.Stage.WAITING && event.isFromServer()) {
         String line = COLOUR_CODE.matcher(event.getMessage()).replaceAll("").trim();
         if ("Starting in 1 second.".equals(line)) {
            this.startClear();
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      if (this.isEnabled()) {
         Chat.send("Solo Clear Bot: off, the run ended.");
         this.setEnabled(false);
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (this.refused) {
         this.refused = false;
         Chat.warn(
            AutoClearModule.I != null && AutoSecretsModule.I != null
               ? "Solo Clear Bot only works in a dungeon, before the boss."
               : "Solo Clear Bot: Auto Clear or Auto Secrets is not loaded."
         );
         this.setEnabled(false);
      } else {
         DungeonScore$Reading now = DungeonScore.read();
         if (now.found() >= 0) {
            this.last = now;
         }

         boolean enough = now.needed() > 0 && now.missing() <= 0;
         if (enough && !this.secretsDone) {
            this.secretsDone = true;
            Logger.info("solo clear bot: S+ secrets reached, found=" + now.found() + " needed=" + now.needed());
         }

         switch (this.stage) {
            case WAITING:
               if (runStarted()) {
                  this.startClear();
               }
               break;
            case CLEARING:
               AutoClearModule clear = AutoClearModule.I;
               if (clear != null && clear.isEnabled()) {
                  if (!this.secretsDone) {
                     Set<String> split = this.splitDone(clear);
                     if (split != null) {
                        Logger.info("solo clear bot: split finished, secrets pass rooms=" + String.join("|", split));
                        clear.setEnabled(false);
                        this.startSecrets(split, SoloClearBotModule.Stage.SPLIT_SECRETS);
                     }
                  }

                  return;
               }

               Logger.info("solo clear bot: clear over, outcome=" + (clear == null ? "no module" : clear.outcome()));
               if (this.secretsDone) {
                  this.finish("Solo Clear Bot: done, " + now.found() + "/" + now.needed() + " secrets S+ needs.", false);
               } else {
                  this.startSecrets(null, SoloClearBotModule.Stage.FINAL_SECRETS);
               }
               break;
            case SPLIT_SECRETS:
               AutoSecretsModule secrets = AutoSecretsModule.I;
               if (secrets == null || !secrets.isEnabled()) {
                  this.finish("Solo Clear Bot: stopped, Auto Secrets went off" + this.at() + ".", true);
                  return;
               }

               if (this.secretsDone || secrets.idle()) {
                  Logger.info("solo clear bot: secrets pass over, back to clearing");
                  secrets.setEnabled(false);
                  this.turnedOnSecrets = false;
                  this.startClear();
               }
               break;
            case FINAL_SECRETS:
               AutoSecretsModule secretsx = AutoSecretsModule.I;
               if (secretsx == null || !secretsx.isEnabled()) {
                  this.finish("Solo Clear Bot: stopped, Auto Secrets went off" + this.at() + ".", true);
                  return;
               }

               if (enough) {
                  this.finish("Solo Clear Bot: done, " + now.found() + "/" + now.needed() + " secrets S+ needs.", false);
               } else if (secretsx.idle()) {
                  this.finish("Solo Clear Bot: done, ran out of rooms to route" + this.at() + ".", true);
               }
         }
      }
   }

   private Set<String> splitDone(AutoClearModule clear) {
      ClearRoute$Route route = clear.route;
      if (route != null && !route.none() && !PathfinderWarps.busy() && clear.phase != AutoClearModule$Phase.PUZZLE) {
         Room here = DungeonScanner.current();
         if (here != null && here.located()) {
            String hereName = here.data().name();
            if (ClearMap.clearable(here) && !clear.roomBook.cleared.contains(hereName)) {
               return null;
            } else {
               Stop next = null;

               for (Stop stop : route.stops()) {
                  if (stop.isDoor() || !ClearMap.sameRoom(stop.room(), here)) {
                     next = stop;
                     break;
                  }
               }

               if (next != null) {
                  if (route.behind(hereName).contains(next.name())) {
                     return null;
                  }

                  if (next.isDoor() && next.door().doorCell() != null && here.cells().contains(next.door().doorCell())) {
                     return null;
                  }
               }

               Set<String> fresh = new LinkedHashSet();

               for (String name : clear.roomBook.cleared) {
                  if (!this.secreted.contains(name)) {
                     fresh.add(name);
                  }
               }

               if (!ClearMap.clearable(here)) {
                  fresh.add(hereName);
               }

               fresh.removeAll(this.secreted);
               if (fresh.isEmpty()) {
                  return null;
               } else {
                  this.secreted.addAll(fresh);
                  boolean worth = false;

                  for (String namex : fresh) {
                     Room room = ClearMap.roomNamed(namex);
                     if (room != null
                        && room.data().secrets() > 0
                        && room.data().type() != RoomType.PUZZLE
                        && room.data().type() != RoomType.ENTRANCE
                        && room.data().type() != RoomType.BLOOD
                        && PathfinderPointsModule.startOf(namex) != null) {
                        worth = true;
                        break;
                     }
                  }

                  if (!worth) {
                     Logger.info("solo clear bot: split finished with nothing to route, rooms=" + String.join("|", fresh));
                     return null;
                  } else {
                     return fresh;
                  }
               }
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private String at() {
      if (this.last.found() < 0) {
         return "";
      } else {
         int needed = this.last.needed();
         return needed < 0 ? " at " + this.last.found() + " secrets" : " at " + this.last.found() + "/" + needed + " secrets S+ needs";
      }
   }

   private void startClear() {
      this.stage = SoloClearBotModule.Stage.CLEARING;
      AutoClearModule clear = AutoClearModule.I;
      if (clear == null) {
         this.finish("Solo Clear Bot: stopped, Auto Clear is not loaded.", true);
      } else {
         if (!clear.isEnabled()) {
            if (!clear.type.is("Blatant")) {
               this.typeBefore = clear.type.get();
               clear.type.setValue("Blatant");
            }

            if (!clear.doors.is("Wither and Blood")) {
               this.doorsBefore = clear.doors.get();
               clear.doors.setValue("Wither and Blood");
            }

            this.turnedOnClear = true;
            clear.setEnabled(true);
         }

         Logger.info("solo clear bot: clearing, type=" + clear.type.get() + " doors=" + clear.doors.get());
      }
   }

   private void startSecrets(Set<String> rooms, SoloClearBotModule.Stage watching) {
      this.stage = watching;
      if (PathfinderPointsModule.I != null && !PathfinderPointsModule.I.isEnabled()) {
         this.turnedOnPoints = true;
         PathfinderPointsModule.I.setEnabled(true);
      }

      if (AutoRouteModule.I != null && !AutoRouteModule.I.isEnabled()) {
         this.turnedOnRoutes = true;
         AutoRouteModule.I.setEnabled(true);
      }

      AutoSecretsModule secrets = AutoSecretsModule.I;
      if (secrets == null) {
         this.finish("Solo Clear Bot: stopped, Auto Secrets is not loaded.", true);
      } else {
         secrets.restrictTo(rooms);
         if (!secrets.isEnabled()) {
            this.turnedOnSecrets = true;
            secrets.setEnabled(true);
         }

         Logger.info("solo clear bot: secrets " + (rooms == null ? "over every room left" : "over the split") + ", floorShare=" + DungeonScore.floorShare());
      }
   }

   private void finish(String line, boolean problem) {
      if (problem) {
         Chat.warn(line);
      } else {
         Chat.send(line);
      }

      this.setEnabled(false);
   }

   private static enum Stage {
      WAITING,
      CLEARING,
      SPLIT_SECRETS,
      FINAL_SECRETS;
   }
}
