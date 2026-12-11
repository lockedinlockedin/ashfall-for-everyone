package com.notmeower.client.pathfind;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.pathfind.Pathfinder.Config;
import com.notmeower.client.pathfind.Pathfinder.DoorAhead;
import com.notmeower.client.pathfind.search.Terrain;
import com.notmeower.client.pathfind.tasks.ChestRun;
import com.notmeower.client.pathfind.tasks.DoorRun;
import com.notmeower.client.pathfind.tasks.Doors;
import com.notmeower.client.pathfind.walk.PathAim;
import com.notmeower.client.pathfind.walk.SpeedWalker;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Input;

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
public final class Autopilot {
   private static boolean sprint = true;
   private static boolean jump = true;
   private static int searchNodes = 20000;
   private static int searchRadius = 256;
   private static double turnSpeed = 11.0;
   private static int planMillis = 50;
   private static boolean debug;
   private static boolean autoDoors = true;
   private static BlockPos goal;
   private static double goalWithin;
   private static boolean arrived;
   private static String failure;
   private static final Autopilot.Pump PUMP = new Autopilot.Pump();
   private static Autopilot.Ended ended = Autopilot.Ended.NOTHING;
   private static boolean fastStyle = true;
   private static boolean lookFree;

   private Autopilot() {
   }

   public static void configure(boolean sprint, boolean jump, int searchNodes, int searchRadius, double turnSpeed) {
      Autopilot.sprint = sprint;
      Autopilot.jump = jump;
      Autopilot.searchNodes = searchNodes;
      Autopilot.searchRadius = searchRadius;
      Autopilot.turnSpeed = turnSpeed;
   }

   public static void setDebug(boolean on) {
      debug = on;
   }

   public static void setPlanMillis(int millis) {
      planMillis = millis;
   }

   public static void blocksChanged(int chunkX, int chunkZ) {
      if (Terrain.seen(chunkX, chunkZ)) {
         Pathfinder.dropTerrain();
      }
   }

   public static void chunkChanged(int chunkX, int chunkZ, boolean loaded) {
      if (loaded) {
         Pathfinder.chunkLoads++;
      } else {
         Pathfinder.chunkDrops++;
      }

      blocksChanged(chunkX, chunkZ);
   }

   public static boolean goTo(int x, int y, int z) {
      return goTo(new BlockPos(x, y, z));
   }

   public static boolean goTo(BlockPos destination) {
      return goTo(destination, 0.0);
   }

   public static boolean goToOnTheRun(BlockPos destination, double within) {
      Pathfinder.startOnTheRun = true;

      boolean var3;
      try {
         var3 = goTo(destination, within);
      } finally {
         Pathfinder.startOnTheRun = false;
      }

      return var3;
   }

   public static boolean resumeOnTheRun(BlockPos destination, double within) {
      Pathfinder.startOnTheRun = true;

      boolean var3;
      try {
         if (!destination.equals(goal) || !Pathfinder.resumeOnRoute(destination, config(), within)) {
            return goTo(destination, within);
         }

         goalWithin = within;
         var3 = true;
      } finally {
         Pathfinder.startOnTheRun = false;
      }

      return var3;
   }

   public static boolean goTo(BlockPos destination, double within) {
      goalWithin = within;
      if (ChestRun.active()) {
         ChestRun.stop();
      }

      if (DoorRun.active()) {
         DoorRun.stop();
      }

      goal = destination;
      arrived = false;
      failure = null;
      if (Pathfinder.goTo(destination, config(), within)) {
         if (!Pathfinder.active() && Pathfinder.arrived()) {
            arrived = true;
            goal = null;
         }

         return true;
      } else {
         failure = Pathfinder.failure();
         goal = null;
         return false;
      }
   }

   public static BlockPos nearestReachable(List<BlockPos> targets) {
      return Pathfinder.goToNearest(targets, 0.5, null, config(), false);
   }

   public static void stop() {
      ChestRun.stop();
      DoorRun.stop();
      goal = null;
      arrived = false;
      failure = null;
      Pathfinder.stop();
   }

   public static boolean lootChests() {
      return ChestRun.start();
   }

   public static int chestsOpened() {
      return ChestRun.opened();
   }

   public static int chestsFound() {
      return ChestRun.found();
   }

   public static boolean looting() {
      return ChestRun.active();
   }

   public static boolean openDoor(int radius) {
      goal = null;
      arrived = false;
      failure = null;
      if (DoorRun.start(radius)) {
         return true;
      } else {
         failure = DoorRun.failure();
         return false;
      }
   }

   public static boolean openingDoor() {
      return DoorRun.active();
   }

   public static void setAutoDoors(boolean on) {
      autoDoors = on;
      Pathfinder.setAutoDoors(on);
   }

   public static void install() {
      AshFallClient.eventBus.register(PUMP);
   }

   public static Autopilot.Ended ended() {
      return ended;
   }

   private static void pump() {
      ended = Autopilot.Ended.NOTHING;
      boolean looting = ChestRun.active();
      if (looting || active()) {
         if (userTookControl()) {
            stop();
            ended = Autopilot.Ended.TAKEN_OVER;
         } else {
            PathfinderModule module = PathfinderModule.I;
            if (module != null) {
               module.applyConfig();
            }

            tick();
            if (looting) {
               if (!ChestRun.active()) {
                  ended = Autopilot.Ended.LOOT_RUN;
               }
            } else if (!active()) {
               ended = Autopilot.Ended.JOURNEY;
            }
         }
      }
   }

   public static boolean userTookControl() {
      Options options = Minecraft.getInstance().options;
      return options.keyUp.isDown() || options.keyDown.isDown() || options.keyLeft.isDown() || options.keyRight.isDown() || options.keyJump.isDown();
   }

   public static void tick() {
      if (DoorRun.active()) {
         DoorRun.tick(config());
         if (!DoorRun.active()) {
            onDoorRunEnded();
         }
      } else if (ChestRun.active()) {
         ChestRun.tick(config());
      } else if (Pathfinder.active()) {
         Pathfinder.tick(config());
         if (!Pathfinder.active()) {
            onRouteEnded();
         }
      }
   }

   private static void onRouteEnded() {
      if (goal != null) {
         if (Pathfinder.arrived()) {
            arrived = true;
            goal = null;
         } else if (!openRouteDoor()) {
            if (failure == null) {
               failure = Pathfinder.failure();
            }

            goal = null;
         }
      }
   }

   private static void onDoorRunEnded() {
      if (!ChestRun.active()) {
         if (goal == null) {
            failure = DoorRun.opened() ? null : DoorRun.failure();
         } else {
            if (DoorRun.opened()) {
               goTo(goal, goalWithin);
            } else {
               failure = DoorRun.failure();
               goal = null;
            }
         }
      }
   }

   public static boolean openRouteDoor() {
      DoorAhead at = Pathfinder.takeRouteDoor();
      Minecraft mc = Minecraft.getInstance();
      if (autoDoors && at != null && mc.player != null && mc.level != null) {
         Interaction door = Doors.at(mc.level, at.door());
         if (door == null) {
            Logger.info("path door gone, at=" + at.door().toShortString());
            failure = "the door in the way is no longer there";
            return false;
         } else {
            Logger.info("path opening door, at=" + at.door().toShortString());
            return DoorRun.open(door, at.from());
         }
      } else {
         return false;
      }
   }

   public static Input inputOverride() {
      return Pathfinder.inputOverride();
   }

   public static void onRenderFrame() {
      PathAim.onRenderFrame();
   }

   public static void setFastStyle(boolean on) {
      fastStyle = on;
   }

   static boolean fastStyle() {
      return fastStyle;
   }

   public static boolean slowWalkerOnly(PathPlan plan) {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null
         && plan != null
         && fastStyle
         && SpeedWalker.speedOf(player) >= 0.3
         && !SpeedWalker.applies(player, plan, Pathfinder.terrainFor(player));
   }

   public static String walkerStyle() {
      return Pathfinder.walkerStyle();
   }

   public static void setLookFree(boolean free) {
      if (free && !lookFree) {
         PathAim.clear();
      }

      lookFree = free;
   }

   public static boolean lookFree() {
      return lookFree;
   }

   public static boolean active() {
      return Pathfinder.active() || DoorRun.active();
   }

   public static BlockPos goal() {
      return goal;
   }

   public static boolean arrived() {
      return arrived;
   }

   public static String failure() {
      return failure;
   }

   public static void markStuck() {
      Pathfinder.markStuck();
   }

   public static void dumpFailure(String why) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         Pathfinder.dumpFailure(player, why);
      }
   }

   private static Config config() {
      return new Config(sprint, jump, searchNodes, searchRadius, turnSpeed, debug, planMillis);
   }

   public static enum Ended {
      NOTHING,
      TAKEN_OVER,
      LOOT_RUN,
      JOURNEY;
   }

   private static final class Pump {
      @EventHandler
      private void onPreTick(PreClientTickEvent event) {
         Autopilot.pump();
      }
   }
}
