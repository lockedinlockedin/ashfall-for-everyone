package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.modules.movement.PathfinderModule.1;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.pathfind.Pathfinder.Config;
import com.notmeower.client.pathfind.render.PathRender;
import com.notmeower.client.pathfind.tasks.ChestRun;
import com.notmeower.client.pathfind.walk.PathAim;
import net.minecraft.client.Minecraft;

public class PathfinderModule extends Module {
   public static PathfinderModule I;
   private static final int STEAL_TICKS = 120;
   private BooleanSetting sprint = this.register(new BooleanSetting("Sprint", true).describe("Lets the walker sprint."));
   private BooleanSetting jump = this.register(new BooleanSetting("Jump", true).describe("Lets the walker jump gaps and steps."));
   private BooleanSetting render = this.register(new BooleanSetting("Render Path", true).describe("Draws the route it is going to walk."));
   private RgbSetting pathColor = this.register(new RgbSetting("Path Color", -53946).describe("The colour of that route."));
   private NumberSetting turnSpeed = this.register(
      new NumberSetting("Turn Speed", 11.0, 3.0, 30.0, 1.0).describe("How fast it turns to face the way it is going.")
   );
   private static final int SEARCH_NODES = 300000;
   private static final int SEARCH_RADIUS = 512;
   private static final int PLAN_MILLIS = 50;
   private BooleanSetting chestsOnly = this.register(
      new BooleanSetting("Chests Only", false).describe("Sends the chest and loot commands to chests only, leaving loot bags where they are.")
   );
   private BooleanSetting debugLog = this.register(new BooleanSetting("Debug Log", false).devOnly());
   public static volatile boolean quiet;
   public static volatile boolean noJump;

   public PathfinderModule() {
      super("Pathfinder", "Walk pathfinder on command, ,path (coords)", Category.MOVEMENT, -1);
      I = this;
   }

   public boolean renderPath() {
      return this.render.get();
   }

   public void setDebug(boolean on) {
      this.debugLog.set(on);
   }

   public Config config() {
      return new Config(this.sprint.get(), this.jump.get(), 300000, 512, this.turnSpeed.get(), this.debugLog.get(), 50);
   }

   public void applyConfig() {
      Autopilot.configure(this.sprint.get(), this.jump.get() && !noJump, 300000, 512, this.turnSpeed.get());
      Autopilot.setPlanMillis(50);
      Autopilot.setDebug(this.debugLog.get());
      Module stealer = ModuleManager.byId("Chest Stealer");
      ChestRun.setLootTicks(stealer != null && stealer.isEnabled() ? 120 : 0);
      ChestRun.setChestsOnly(this.chestsOnly.get());
   }

   @Override
   protected void onDisable() {
      if (!quiet) {
         Autopilot.stop();
         PathAim.clear();
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      switch (1.$SwitchMap$com$notmeower$client$pathfind$Autopilot$Ended[Autopilot.ended().ordinal()]) {
         case 1:
            if (!quiet) {
               Chat.send("Path cancelled, you took over.");
            }
            break;
         case 2:
            Chat.send(String.format("Loot run done, opened %d of %d.", ChestRun.opened(), ChestRun.found()));
            break;
         case 3:
            if (quiet) {
               return;
            }

            String failure = Autopilot.failure();
            if (Autopilot.arrived()) {
               Chat.send("Arrived.");
            } else if (failure != null) {
               Chat.send("Path ended: " + failure + ".");
            }
         case 4:
      }
   }

   @EventHandler
   private void onRender2D(Render2DEvent event) {
      if (this.render.get() && PathRender.shouldRender()) {
         Minecraft minecraft = Minecraft.getInstance();
         PathRender.render(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight(), this.pathColor.argb());
      }
   }

   public static boolean userTookControl() {
      return Autopilot.userTookControl();
   }
}
