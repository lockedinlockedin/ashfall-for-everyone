package com.notmeower.client;

import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.api.events.EventBus;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.auth.ClientAuth;
import com.notmeower.client.autop3.P3Freeze;
import com.notmeower.client.autoroute.route.RouteLog;
import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.LogNoise;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.transmit.TransmitTrips;
import com.notmeower.client.hooks.AshFallTickHook;
import com.notmeower.client.hooks.Presence;
import com.notmeower.client.impl.alchemy.AlchemyXp;
import com.notmeower.client.impl.dungeon.api.BloodRoom;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.DungeonTeam;
import com.notmeower.client.impl.dungeon.api.P3Sections;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.dungeon.api.SecretSignals;
import com.notmeower.client.impl.dungeon.bloodblink.BloodBlink;
import com.notmeower.client.impl.dungeon.f7.AutoP5;
import com.notmeower.client.impl.dungeon.m5.AutoM5;
import com.notmeower.client.impl.dungeon.practice.PracticeRoom;
import com.notmeower.client.impl.dungeon.practice.RoomCollector;
import com.notmeower.client.impl.macrocheck.MacroWatch;
import com.notmeower.client.impl.minions.CraftedMinions;
import com.notmeower.client.impl.modules.dungeons.ArrowAlign;
import com.notmeower.client.impl.modules.dungeons.PuzzleSolversModule;
import com.notmeower.client.impl.modules.dungeons.SecretAuraModule;
import com.notmeower.client.impl.modules.movement.MelonBreak;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import com.notmeower.client.impl.modules.render.worldscanner.StructureScanner;
import com.notmeower.client.impl.utils.AimedInteract;
import com.notmeower.client.impl.utils.Automation;
import com.notmeower.client.impl.utils.Backtrack;
import com.notmeower.client.impl.utils.ConfigManager;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.DeathTick;
import com.notmeower.client.impl.utils.FullStop;
import com.notmeower.client.impl.utils.HypixelGame;
import com.notmeower.client.impl.utils.HypixelParty;
import com.notmeower.client.impl.utils.InventoryManager;
import com.notmeower.client.impl.utils.ItemPrices;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.PacketBlink;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.PricingLog;
import com.notmeower.client.impl.utils.ReachProbe;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SkinHeads;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SpiritLeap;
import com.notmeower.client.impl.utils.StasisHold;
import com.notmeower.client.impl.utils.TickAudit;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.TickTasks;
import com.notmeower.client.impl.utils.TimerEngine;
import com.notmeower.client.impl.utils.WarpQueue;
import com.notmeower.client.impl.utils.Welcome;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.render.ui.ContainerSkin;
import com.notmeower.client.render.ui.VanillaScreenBridge;
import fr.mrrp.Transpile;
import net.minecraft.client.Minecraft;

@Transpile
public class AshFallClient {
   public static EventBus eventBus = new EventBus();
   public static ModuleManager modules = new ModuleManager();
   public static ConfigManager config = new ConfigManager();
   public static CommandHandler commands = new CommandHandler();

   public static void init() {
      ClientAuth.verifyLaunch();
      if (Presence.launchedInert()) {
         Logger.warn("ashfall launched inert (-Dashfall.inert=true): nothing initialised, F3 is the only readout");
      } else {
         ConfigPaths.createLayout();
         PricingLog.to((level, message) -> {
            switch (level) {
               case "ERROR":
                  Logger.error(message);
                  break;
               case "WARN":
                  Logger.warn(message);
                  break;
               default:
                  Logger.info(message);
            }
         });
         ItemPrices.answerOn(task -> Minecraft.getInstance().execute(task));
         AshFallTickHook.install();
         LocationUtils.install();
         SlayerBoss.install();
         DungeonScanner.install();
         PracticeRoom.install();
         RoomCollector.install();
         RouteWatch.install();
         RouteLog.install();
         LogNoise.install();
         TickTasks.install();
         ServerClock.install();
         PingTracker.install();
         Automation.install();
         MacroWatch.install();
         WarpQueue.install();
         WorldWarps.install();
         TransmitTrips.install();
         MelonBreak.install();
         DeathTick.install();
         BloodBlink.install();
         Autopilot.install();
         PathfinderPointsModule.install();
         PuzzleSolversModule.install();
         SecretSignals.install();
         PhaseTracker.install();
         BloodRoom.install();
         DungeonTeam.install();
         HypixelParty.install();
         HypixelGame.install();
         AlchemyXp.install();
         CraftedMinions.install();
         P3Sections.install();
         if (Dev.on()) {
            TickAudit.install();
            ReachProbe.install();
         }

         AimedInteract.install();
         InventoryManager.install();
         AutoP5.install();
         AutoM5.install();
         TickBlink.install();
         PacketBlink.install();
         TickBlink.addBurstActor(SecretAuraModule::clickWhatIsInReach);
         TickBlink.addBurstActor(ArrowAlign::clickWhatIsInReach);
         Backtrack.install();
         P3Freeze.install();
         TimerEngine.install();
         SpiritLeap.install();
         FullStop.install();
         StasisHold.install();
         StructureScanner.install();
         Welcome.install();
         modules.load();
         config.load();
         commands.load();
         VanillaScreenBridge.register();
         ContainerSkin.register();
         Thread warm = new Thread(() -> SkinHeads.isSlim(""), "ashfall-skinheads-warmup");
         warm.setDaemon(true);
         warm.start();
      }
   }
}
