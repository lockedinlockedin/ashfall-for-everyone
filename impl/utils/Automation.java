package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.autop3.P3Align;
import com.notmeower.client.autop3.P3Keys;
import com.notmeower.client.autop3.P3Walk;
import com.notmeower.client.autoroute.legit.LegitReplay;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun;
import com.notmeower.client.etherpath.dungeon.SecretRun;
import com.notmeower.client.etherpath.transmit.TransmitTrips;
import com.notmeower.client.impl.dungeon.bloodblink.BloodBlink;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.hollows.AmberQuest;
import com.notmeower.client.impl.hollows.AmethystQuest;
import com.notmeower.client.impl.hollows.CrystalMacro;
import com.notmeower.client.impl.hollows.CrystalPlacer;
import com.notmeower.client.impl.hollows.DivanStash;
import com.notmeower.client.impl.hollows.JadeQuest;
import com.notmeower.client.impl.hollows.JaxCall;
import com.notmeower.client.impl.hollows.PetEquip;
import com.notmeower.client.impl.hollows.SapphireQuest;
import com.notmeower.client.impl.hollows.TempleSkip;
import com.notmeower.client.impl.hollows.TopazQuest;
import com.notmeower.client.impl.inventory.InvMacroManager;
import com.notmeower.client.impl.modules.combat.KillAuraModule;
import com.notmeower.client.impl.modules.combat.MeleeAura;
import com.notmeower.client.impl.modules.combat.PvpAuraModule;
import com.notmeower.client.impl.modules.combat.SkyblockAuraModule;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule;
import com.notmeower.client.impl.modules.dungeons.AutoM5Module;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.dungeons.AutoP5Module;
import com.notmeower.client.impl.modules.dungeons.AutoRelicModule;
import com.notmeower.client.impl.modules.dungeons.AutoSecretsModule;
import com.notmeower.client.impl.modules.dungeons.BloodBlinkModule;
import com.notmeower.client.impl.modules.dungeons.BloodCampModule;
import com.notmeower.client.impl.modules.dungeons.DungeonBreakerAuraModule;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule;
import com.notmeower.client.impl.modules.dungeons.P3SolversModule;
import com.notmeower.client.impl.modules.dungeons.PuzzleSolversModule;
import com.notmeower.client.impl.modules.dungeons.SecretAuraModule;
import com.notmeower.client.impl.modules.dungeons.SoloClearBotModule;
import com.notmeower.client.impl.modules.dungeons.StormBowModule;
import com.notmeower.client.impl.modules.dungeons.TermAuraModule;
import com.notmeower.client.impl.modules.dungeons.WitherAimbotModule;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapsModule;
import com.notmeower.client.impl.modules.macros.AccessoryBuyerModule;
import com.notmeower.client.impl.modules.macros.AlchemyModule;
import com.notmeower.client.impl.modules.macros.InventoryMacroModule;
import com.notmeower.client.impl.modules.macros.MinionMakerModule;
import com.notmeower.client.impl.modules.macros.NukerModule;
import com.notmeower.client.impl.modules.mining.AutoDivanToolsModule;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.modules.misc.AutoBedDefendModule;
import com.notmeower.client.impl.modules.misc.AutoBoxInModule;
import com.notmeower.client.impl.modules.misc.AutoDepositModule;
import com.notmeower.client.impl.modules.movement.AlignModule;
import com.notmeower.client.impl.modules.movement.AotvPathfinderModule;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.MelonBreak;
import com.notmeower.client.impl.modules.movement.MoveFixModule;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import com.notmeower.client.impl.modules.rift.LivingCave;
import com.notmeower.client.impl.modules.rift.RiftQolModule;
import com.notmeower.client.impl.modules.skyblock.LowballerModule;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.pathfind.Pathfinder;
import com.notmeower.client.pathfind.tasks.ChestRun;
import java.util.ArrayList;
import java.util.List;

public final class Automation {
   static final List<Class<? extends Module>> WHEN_ON = List.of(
      NukerModule.class, AutoClearModule.class, AutoDepositModule.class, AlignModule.class, LowballerModule.class, AutoDivanToolsModule.class
   );
   static final List<Class<? extends Module>> IN_DUNGEON = List.of(
      TermAuraModule.class,
      SecretAuraModule.class,
      DungeonBreakerAuraModule.class,
      BloodCampModule.class,
      AutoRelicModule.class,
      AutoP5Module.class,
      AutoM5Module.class,
      P3SolversModule.class,
      PuzzleSolversModule.class,
      AutoSecretsModule.class,
      SoloClearBotModule.class
   );
   static final List<Class<? extends Module>> BY_GETTER = List.of(
      AutoP3Module.class,
      LegitAutoRoutesModule.class,
      AutoRouteModule.class,
      KillAuraModule.class,
      SkyblockAuraModule.class,
      PvpAuraModule.class,
      StormBowModule.class,
      LeapsModule.class,
      WitherAimbotModule.class,
      InventoryMacroModule.class,
      AlchemyModule.class,
      AutoBoxInModule.class,
      AutoBedDefendModule.class,
      TradeValueModule.class,
      AccessoryBuyerModule.class,
      MinionMakerModule.class,
      AutoNucleusModule.class,
      RiftQolModule.class,
      PathfinderModule.class,
      PathfinderPointsModule.class,
      BloodBlinkModule.class,
      AotvPathfinderModule.class
   );
   private static final Automation LISTENER = new Automation();
   private static Module[] whenOn;
   private static Module[] inDungeon;
   private static volatile String runner;
   private static volatile String lastRunner;
   private static volatile long lastActiveNanos = Long.MIN_VALUE;

   private Automation() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static boolean automating() {
      return runner != null;
   }

   public static boolean activeWithin(long ms) {
      long last = lastActiveNanos;
      return last != Long.MIN_VALUE && System.nanoTime() - last <= ms * 1000000L;
   }

   public static String runner() {
      String now = runner;
      if (now != null) {
         return now;
      } else {
         String last = lastRunner;
         return last == null ? "" : last;
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      String now = sample();
      runner = now;
      if (now != null) {
         lastRunner = now;
         lastActiveNanos = System.nanoTime();
      }
   }

   private static String sample() {
      resolve();
      if (whenOn == null) {
         return null;
      } else {
         for (Module module : whenOn) {
            if (module.isEnabled()) {
               return module.getName();
            }
         }

         Island area = LocationUtils.currentArea();
         if (area == Island.DUNGEON) {
            for (Module modulex : inDungeon) {
               if (modulex.isEnabled()) {
                  return modulex.getName();
               }
            }
         }

         AutoP3Module p3 = AutoP3Module.I;
         if (p3 == null || !p3.isEnabled() || !p3.runner().busy() && !P3Walk.holding() && !P3Align.settling() && !P3Keys.anyHeld()) {
            LegitAutoRoutesModule legit = LegitAutoRoutesModule.I;
            if ((legit == null || !legit.isEnabled() || !legit.runner().running()) && !LegitReplay.driving()) {
               AutoRouteModule routes = AutoRouteModule.I;
               if (routes != null && routes.isEnabled() && routes.rings().running()) {
                  return routes.getName();
               } else {
                  KillAuraModule kill = KillAuraModule.I;
                  if (kill != null && kill.isEnabled() && kill.engaged()) {
                     return kill.getName();
                  } else if (MeleeAura.anyEngaged()) {
                     return "Aura";
                  } else {
                     StormBowModule bow = StormBowModule.I;
                     if (bow != null && bow.isEnabled() && bow.isRunning()) {
                        return bow.getName();
                     } else {
                        LeapsModule leaps = LeapsModule.I;
                        if (leaps != null && leaps.isEnabled() && leaps.busy()) {
                           return leaps.getName();
                        } else if (WitherAimbotModule.holdsAim()) {
                           return "Wither Aimbot";
                        } else if (InventoryMacroModule.on() && InvMacroManager.isBurstActive()) {
                           return "Inventory Macro";
                        } else {
                           AlchemyModule alchemy = AlchemyModule.I;
                           if (alchemy != null && alchemy.brewingNow()) {
                              return alchemy.getName();
                           } else {
                              AutoBoxInModule box = AutoBoxInModule.I;
                              if (box != null && box.building()) {
                                 return box.getName();
                              } else {
                                 AutoBedDefendModule bed = AutoBedDefendModule.I;
                                 if (bed != null && bed.building()) {
                                    return bed.getName();
                                 } else {
                                    TradeValueModule trade = TradeValueModule.I;
                                    if (trade != null && trade.autoListBusy()) {
                                       return "Auto List";
                                    } else {
                                       AccessoryBuyerModule accessories = AccessoryBuyerModule.I;
                                       if (accessories != null && accessories.running()) {
                                          return accessories.getName();
                                       } else {
                                          MinionMakerModule minions = MinionMakerModule.I;
                                          if (minions != null && minions.busy()) {
                                             return minions.getName();
                                          } else if (AutoNucleusModule.travelling()) {
                                             return "Auto Nucleus";
                                          } else if (!AmberQuest.running()
                                             && !AmethystQuest.running()
                                             && !JadeQuest.running()
                                             && !SapphireQuest.running()
                                             && !TopazQuest.running()
                                             && !TempleSkip.running()
                                             && !JaxCall.running()
                                             && !PetEquip.running()
                                             && !CrystalPlacer.running()
                                             && !CrystalMacro.running()
                                             && !DivanStash.running()) {
                                             RiftQolModule rift = RiftQolModule.I;
                                             if (rift == null
                                                || !rift.isEnabled()
                                                || !LivingCave.breaking() && !rift.autoScribe.busy() && (!rift.farmHelper.active() || area != Island.RIFT)) {
                                                if (BloodBlink.running()) {
                                                   return "Blood Blink";
                                                } else if (TransmitTrips.running()) {
                                                   return "AOTV Pathfinder";
                                                } else if (WorldWarps.running()) {
                                                   return "Etherwarp";
                                                } else if (MelonBreak.running()) {
                                                   return "Break Melon";
                                                } else if (RouteRunner.running() || CrossRoomRun.running() || SecretRun.running() || PathfinderWarps.busy()) {
                                                   return "Pathfinder Points";
                                                } else if (Pathfinder.active() || Autopilot.active() || ChestRun.active()) {
                                                   return "Pathfinder";
                                                } else if (EtherwarpHandler.isBusy()) {
                                                   return "Etherwarp";
                                                } else {
                                                   MoveFixModule moveFix = MoveFixModule.I;
                                                   return !SilentAim.active() || moveFix != null && SilentAim.heldBy(moveFix) ? null : SilentAim.holder();
                                                }
                                             } else {
                                                return "Rift QoL";
                                             }
                                          } else {
                                             return "Crystal Hollows";
                                          }
                                       }
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            } else {
               return "Legit Auto Routes";
            }
         } else {
            return p3.getName();
         }
      }
   }

   private static void resolve() {
      if (whenOn == null) {
         if (ModuleManager.all().isEmpty()) {
            whenOn = null;
            inDungeon = null;
         } else {
            List<Module> on = new ArrayList();
            List<Module> dungeon = new ArrayList();

            for (Module module : ModuleManager.all()) {
               if (WHEN_ON.contains(module.getClass())) {
                  on.add(module);
               } else if (IN_DUNGEON.contains(module.getClass())) {
                  dungeon.add(module);
               }
            }

            whenOn = (Module[])on.toArray(new Module[0]);
            inDungeon = (Module[])dungeon.toArray(new Module[0]);
         }
      }
   }
}
