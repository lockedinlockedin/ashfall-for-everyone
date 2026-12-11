package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudCard;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.gui.MinionPlanScreen;
import com.notmeower.client.impl.alchemy.Speed;
import com.notmeower.client.impl.alchemy.errands.Errand;
import com.notmeower.client.impl.alchemy.errands.Errand.Status;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.minions.MinionRun;
import com.notmeower.client.impl.minions.ReadAll;
import com.notmeower.client.impl.minions.MinionPlanner.Plan;
import com.notmeower.client.impl.modules.skyblock.AutoList;
import com.notmeower.client.impl.utils.Automation;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.regex.Matcher;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseClick;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseRelease;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

public class MinionMakerModule extends HudElementModule {
   public static MinionMakerModule I;
   private final ModeSetting speed = this.register(
      new ModeSetting("Speed", "Fast", "Careful", "Normal", "Fast").describe("How quickly it clicks through the menus. Careful takes the most time.")
   );
   private static final String ICON = "assets/minecraft/textures/block/crafting_table_front.png";
   private final HudCard card = new HudCard(this, "assets/minecraft/textures/block/crafting_table_front.png");
   private MinionRun run;
   private Errand reading;
   private String lastEnded;

   public MinionMakerModule() {
      super("Minion Maker", "Plans the cheapest minion tiers you haven't crafted, for more minion slots, and crafts them", Category.MACROS, -1, 6, 300);
      this.register(
         new ActionSetting("Planner", "Open", MinionMakerModule::openPlanner)
            .describe("Shows every minion tier you haven't crafted, what the next ones cost, and crafts the ones you pick.")
      );
      I = this;
      ScreenEvents.AFTER_INIT.register((AfterInit)(client, screen, width, height) -> {
         if (screen instanceof AbstractContainerScreen) {
            ScreenMouseEvents.allowMouseClick(screen).register((AllowMouseClick)(shown, click) -> !this.busy());
            ScreenMouseEvents.allowMouseRelease(screen).register((AllowMouseRelease)(shown, click) -> !this.busy());
         }
      });
   }

   public static void openPlanner() {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.schedule(() -> minecraft.setScreen(new MinionPlanScreen(null)));
   }

   public boolean busy() {
      return this.run != null || this.reading != null;
   }

   public static boolean atChest() {
      MinionMakerModule module = I;
      MinionRun running = module == null ? null : module.run;
      return running != null && running.atChest();
   }

   public Speed speed() {
      String var1 = this.speed.get();

      return switch (var1) {
         case "Careful" -> Speed.CAREFUL;
         case "Fast" -> Speed.FAST;
         default -> Speed.NORMAL;
      };
   }

   public void readCrafted() {
      String refusal = this.refusal(false);
      if (refusal != null) {
         Chat.error(refusal);
      } else {
         this.reading = new ReadAll();
         this.begin();
      }
   }

   public void start(Plan plan, int uniques) {
      String refusal = this.refusal(true);
      if (refusal != null) {
         Chat.error(refusal);
      } else if (!plan.chains().isEmpty()) {
         this.run = new MinionRun(plan, uniques, this.speed());
         this.begin();
         Chat.send(
            "Minion Maker is making "
               + plan.gain()
               + (plan.gain() == 1 ? " minion" : " minions")
               + " for about "
               + AutoList.coins(plan.cost())
               + ". Move, or type ,minions stop, to stop it."
         );
      }
   }

   public void stop() {
      if (!this.busy()) {
         Chat.send("Minion Maker isn't running.");
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if (this.reading != null) {
            this.reading.cancel(minecraft);
            this.reading = null;
         }

         if (this.run != null) {
            MinionRun ended = this.run;
            this.run = null;
            ended.cancel(minecraft);
            this.lastEnded = ended.ended();
            Chat.send(this.lastEnded);
         }
      }
   }

   private String refusal(boolean crafting) {
      if (this.busy()) {
         return "Minion Maker is already running. ,minions stop stops it.";
      } else if (Minecraft.getInstance().player == null) {
         return "Join a world first.";
      } else if (!LocationUtils.inSkyblock() && LocationUtils.currentArea() == Island.UNKNOWN) {
         return "Minion Maker works in SkyBlock.";
      } else if (crafting && !LocationUtils.isCurrentArea(Island.PRIVATE_ISLAND)) {
         return "Go to your island and stand by the chest the minions go in.";
      } else {
         return Automation.automating() && !this.getName().equals(Automation.runner())
            ? "Minion Maker waits while " + Automation.runner() + " is running."
            : null;
      }
   }

   private void begin() {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.schedule(() -> minecraft.setScreen(null));
      if (!this.isEnabled()) {
         this.setEnabled(true);
      }
   }

   @Override
   protected void onDisable() {
      if (this.busy()) {
         this.stop();
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.reading != null) {
         Status status = this.reading.tick(minecraft);
         if (status != Status.RUNNING) {
            String failure = this.reading.failure();
            this.reading = null;
            if (status == Status.FAILED) {
               Chat.error("Couldn't read your crafted minions: " + failure + ".");
            }

            if (minecraft.screen == null) {
               openPlanner();
            }
         }
      } else if (this.run != null && !this.run.tick(minecraft)) {
         MinionRun ended = this.run;
         this.run = null;
         this.lastEnded = ended.ended();
         Chat.send(this.lastEnded);
         Logger.info("minions: run over gained=" + ended.gained());
      }
   }

   public String lastEnded() {
      return this.lastEnded;
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      MinionRun running = this.run;
      if (running != null && event.getPacket() instanceof ClientboundPlayerPositionPacket) {
         running.interrupt("the server moved you");
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      MinionRun running = this.run;
      if (running != null && event.isFromServer() && event.getMessage() != null) {
         String line = ChatFormatting.stripFormatting(event.getMessage());
         if (line != null) {
            line = line.strip();
            Matcher visit = LocationUtils.ISLAND_VISITOR.matcher(line);
            if (visit.matches()) {
               running.interrupt(visit.group(1) + " is visiting your island");
            } else {
               running.chat(line);
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      MinionRun running = this.run;
      if (running != null) {
         running.interrupt("you changed worlds");
      }

      Errand read = this.reading;
      if (read != null) {
         read.cancel(Minecraft.getInstance());
         this.reading = null;
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      boolean editing = Minecraft.getInstance().screen instanceof HudEditorScreen;
      MinionRun running = this.run;
      if (!editing && running == null) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         String doing = running == null ? "Crafting Cobblestone Minion IX" : running.status();
         String done = running == null
            ? "3 / 13 new · 412K spent"
            : running.gained() + " / " + running.planned() + " new · " + AutoList.coins(running.spent()) + " spent";
         this.card.begin("Minion Maker", doing, done).end(outSize);
      }
   }
}
