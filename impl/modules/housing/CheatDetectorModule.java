package com.notmeower.client.impl.modules.housing;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.housing.CheatDetectorModule.Watch;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class CheatDetectorModule extends Module {
   public static CheatDetectorModule I;
   private static final int CLEARANCE = 3;
   private static final double HOVER_EPSILON = 0.02;
   private final NumberSetting maxSpeed = this.register(
      new NumberSetting("Max speed", 1.2, 0.7, 5.0, 0.05, "b/t").describe("How fast someone can move before it looks suspicious, in blocks per tick.")
   );
   private final NumberSetting hoverTicks = this.register(
      new NumberSetting("Hover ticks", 20.0, 5.0, 100.0, 1.0, "t").describe("How many ticks someone can hover before it looks suspicious.")
   );
   private final NumberSetting threshold = this.register(
      new NumberSetting("Threshold", 12.0, 3.0, 60.0, 1.0).describe("How much suspicious movement adds up before a player gets marked.")
   );
   private final NumberSetting decay = this.register(
      new NumberSetting("Decay", 0.08, 0.0, 1.0, 0.01, "/t").describe("How fast that total goes back down. Higher is more forgiving of lag.")
   );
   private final BooleanSetting ignoreFlight = this.register(
      new BooleanSetting("Ignore flight", true).describe("Doesn't count flying as suspicious. Housing owners can give players fly.")
   );
   private final BooleanSetting notify = this.register(
      new BooleanSetting("Announce", true).describe("Says something in chat the first time a player crosses the threshold.")
   );
   private final RgbSetting colour = this.register(new RgbSetting("Flag colour", -50373).describe("The colour suspicious players are marked in."));
   private static final Map<UUID, Watch> WATCHED = new HashMap();

   public CheatDetectorModule() {
      super("Cheat Detector", "Client sided anti-cheat that alerts you when someone might be cheating", Category.HOUSING, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      WATCHED.clear();
   }

   @Override
   protected void onDisable() {
      WATCHED.clear();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      WATCHED.clear();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         for (Player player : minecraft.level.players()) {
            if (player != self && !AntiBotModule.isBot(player)) {
               this.examine(minecraft.level, player, (Watch)WATCHED.computeIfAbsent(player.getUUID(), id -> new Watch()));
            }
         }

         WATCHED.keySet().removeIf(id -> minecraft.level.getPlayerByUUID(id) == null);
      }
   }

   private void examine(Level level, Player player, Watch watch) {
      double x = player.getX();
      double y = player.getY();
      double z = player.getZ();
      if (!watch.seen) {
         watch.seen = true;
         watch.lastX = x;
         watch.lastY = y;
         watch.lastZ = z;
      } else {
         double dx = x - watch.lastX;
         double dy = y - watch.lastY;
         double dz = z - watch.lastZ;
         watch.lastX = x;
         watch.lastY = y;
         watch.lastZ = z;
         watch.violations = Math.max(0.0, watch.violations - this.decay.get());
         double horizontal = Math.sqrt(dx * dx + dz * dz);
         boolean riding = player.isPassenger();
         if (!riding && horizontal > this.maxSpeed.get() && horizontal < 20.0) {
            watch.violations++;
            watch.reason = "moving too fast";
         }

         boolean airborne = clearBelow(level, player);
         if (airborne && !riding && !player.isInWater() && !player.isFallFlying()) {
            watch.airTicks++;
         } else {
            watch.airTicks = 0;
         }

         if (!this.ignoreFlight.get() && watch.airTicks > this.hoverTicks.get() && Math.abs(dy) < 0.02) {
            watch.violations++;
            watch.reason = "hovering";
         }

         if (watch.violations >= this.threshold.get() && !watch.announced) {
            watch.announced = true;
            if (this.notify.get()) {
               Chat.send(player.getGameProfile().name() + " might be cheating (" + watch.reason + "), could be wrong.");
            }
         }
      }
   }

   private static boolean clearBelow(Level level, Player player) {
      for (int depth = 1; depth <= 3; depth++) {
         BlockPos below = BlockPos.containing(player.getX(), player.getY() - depth, player.getZ());
         if (!level.getBlockState(below).isAir()) {
            return false;
         }
      }

      return true;
   }

   public static boolean isFlagged(Player player) {
      CheatDetectorModule self = I;
      if (self != null && self.isEnabled()) {
         Watch watch = (Watch)WATCHED.get(player.getUUID());
         return watch != null && watch.violations >= self.threshold.get();
      } else {
         return false;
      }
   }

   public static int flagColour(Player player) {
      return isFlagged(player) ? I.colour.argb() : 0;
   }

   public static String reason(Player player) {
      if (!isFlagged(player)) {
         return "";
      } else {
         Watch watch = (Watch)WATCHED.get(player.getUUID());
         return watch == null ? "" : watch.reason;
      }
   }
}
