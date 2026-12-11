package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudCard;
import com.notmeower.client.api.modules.HudCard$Series;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.gui.AlchemyPlanScreen;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.alchemy.AlchemyRun;
import com.notmeower.client.impl.alchemy.AlchemyXp;
import com.notmeower.client.impl.alchemy.BrewLoop;
import com.notmeower.client.impl.alchemy.Speed;
import com.notmeower.client.impl.alchemy.AlchemyRun.Start;
import com.notmeower.client.impl.alchemy.BrewLoop.Stand;
import com.notmeower.client.impl.alchemy.menu.StandMenu.Recipe;
import com.notmeower.client.impl.alchemy.plan.AlchemyData;
import com.notmeower.client.impl.alchemy.plan.AlchemyData$Ingredient;
import com.notmeower.client.impl.alchemy.plan.AlchemyData$Upgrade;
import com.notmeower.client.impl.alchemy.plan.AlchemyPlanner;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.skyblock.AutoList;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.Mayor;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.regex.Matcher;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseClick;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseRelease;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.phys.AABB;

public class AlchemyModule extends HudElementModule {
   public static AlchemyModule I;
   public static final double BREW_SECONDS = 20.0;
   public static final double VISIT_SECONDS = 4.0;
   private static final String NO_UPGRADE = "None";
   private static final String OCCUPIED = "This block is already occupied!";
   private static final String SPAWN_SET = "Your spawn location has been set!";
   private final HeaderSetting planning = this.register(new HeaderSetting("Plan", true).describe("What the planner plans for."));
   private final NumberSetting target = this.register(
      new NumberSetting("Target Level", 50.0, 1.0, 50.0, 1.0).describe("The Alchemy level the planner works out the way to, and the brewing stops at.")
   );
   private final NumberSetting wisdom = this.register(
      new NumberSetting("Alchemy Wisdom", 25.0, 0.0, 200.0, 1.0)
         .describe("Your Alchemy Wisdom, which raises the XP every potion gives. A Booster Cookie gives 25.")
   );
   private final BooleanSetting upgrades = this.register(
      new BooleanSetting("Use Upgrades", true).describe("Lets the planner add glowstone to a brew when the potions then sell for more than it costs.")
   );
   private final NumberSetting stands = this.register(
      new NumberSetting("Brewing Stands", 8.0, 1.0, 64.0, 1.0).describe("How many brewing stands you brew on. The planner's times are for this many.")
   );
   private final HeaderSetting brewingHeader = this.register(
      new HeaderSetting("Brewing", true).describe("What the brewing puts in your stands, and how quickly it works.")
   );
   private final ModeSetting ingredient = this.register(
      new ModeSetting("Ingredient", "Enchanted Spider Eye", ingredientNames())
         .describe("What goes into the potions. The planner's Brew button picks this for you.")
   );
   private final ModeSetting upgrade = this.register(
      new ModeSetting("Upgrade", "None", upgradeNames()).describe("Glowstone added after the ingredient, so the potions sell for more. None adds nothing.")
   );
   private final ModeSetting speed = this.register(
      new ModeSetting("Speed", "Normal", "Careful", "Normal", "Fast")
         .describe("How quickly it clicks through menus, sells potions and fills bottles. Fast is quickest, Careful takes the most time.")
   );
   private final BooleanSetting standTimers = this.register(
      new BooleanSetting("Stand Timers", true).describe("While it brews, shows over each brewing stand how long its brew has left.")
   );
   private static final String ICON = "assets/minecraft/textures/item/brewing_stand.png";
   private final HudCard card = new HudCard(this, "assets/minecraft/textures/item/brewing_stand.png");
   private final HudCard$Series history = new HudCard$Series(90);
   private static final int SAMPLE_TICKS = 40;
   private int sampleTicks;
   private HudCard$Series preview;
   private AlchemyRun run;
   private BlockPos lastStand;
   private AABB lastBox;
   private boolean sameWorld;
   private static final int ARC = 36;
   private static final float[] ARC_X = new float[37];
   private static final float[] ARC_Y = new float[37];
   private static final String[] SECONDS = new String[100];
   private static final float RING = 8.5F;
   private static final float RING_WIDTH = 1.8F;
   private static final float TIMER_SIZE = 6.5F;
   private static final int DISC = -938470632;
   private static final int TRACK = -12959929;
   private static final int BREWING = -870822;
   private static final int READY = -9449077;
   private static final int RESTING = -1021334;
   private static final int IDLE = -1929379841;
   private static final int LAST = -870822;
   private final float[] point = new float[3];
   private final float[] arc = new float[76];

   public AlchemyModule() {
      super("Alchemy", "Works out what to brew to reach an Alchemy level, brews it, and tracks your brewing", Category.MACROS, -1, 6, 200);
      ActionSetting open = this.register(
         new ActionSetting("Planner", "Open", () -> openPlanner())
            .describe("Shows what to brew to reach your target level, and what each way costs and takes.")
      );
      ActionSetting start = this.register(
         new ActionSetting("Brew", "Start", () -> this.startFromSettings()).describe("Starts brewing on every brewing stand within reach of where you stand.")
      );
      this.target.revealedBy(this.planning);
      this.wisdom.revealedBy(this.planning);
      this.upgrades.revealedBy(this.planning);
      this.stands.revealedBy(this.planning);
      open.revealedBy(this.planning);
      this.ingredient.revealedBy(this.brewingHeader);
      this.upgrade.revealedBy(this.brewingHeader);
      this.speed.revealedBy(this.brewingHeader);
      this.standTimers.revealedBy(this.brewingHeader);
      start.revealedBy(this.brewingHeader);
      I = this;
      ScreenEvents.AFTER_INIT.register((AfterInit)(client, screen, width, height) -> {
         if (screen instanceof AbstractContainerScreen) {
            ScreenMouseEvents.allowMouseClick(screen).register((AllowMouseClick)(shown, click) -> this.run == null);
            ScreenMouseEvents.allowMouseRelease(screen).register((AllowMouseRelease)(shown, click) -> this.run == null);
         }
      });
   }

   private static String[] ingredientNames() {
      String[] names = new String[AlchemyData.INGREDIENTS.size()];

      for (int i = 0; i < names.length; i++) {
         names[i] = ((AlchemyData$Ingredient)AlchemyData.INGREDIENTS.get(i)).name();
      }

      return names;
   }

   private static String[] upgradeNames() {
      String[] names = new String[AlchemyData.UPGRADES.size() + 1];
      names[0] = "None";

      for (int i = 0; i < AlchemyData.UPGRADES.size(); i++) {
         names[i + 1] = ((AlchemyData$Upgrade)AlchemyData.UPGRADES.get(i)).name();
      }

      return names;
   }

   public int target() {
      return (int)Math.round(this.target.get());
   }

   public void setTarget(int level) {
      this.target.set(Math.max(1, Math.min(50, level)));
   }

   public int stands() {
      return (int)Math.round(this.stands.get());
   }

   public void setStands(int count) {
      this.stands.set(Math.max(1, Math.min(64, count)));
   }

   public double wisdom() {
      return this.wisdom.get();
   }

   public boolean upgrades() {
      return this.upgrades.get();
   }

   public void setUpgrades(boolean on) {
      this.upgrades.set(on);
   }

   public double multiplier() {
      return AlchemyPlanner.multiplier(this.wisdom.get(), Mayor.derpy());
   }

   public static void openPlanner() {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.schedule(() -> minecraft.setScreen(new AlchemyPlanScreen(minecraft.screen)));
   }

   public boolean brewingNow() {
      return this.run != null;
   }

   public AlchemyRun running() {
      return this.run;
   }

   public void brew(AlchemyData$Ingredient choice, AlchemyData$Upgrade with) {
      this.ingredient.setValue(choice.name());
      this.upgrade.setValue(with == null ? "None" : with.name());
      this.startFromSettings();
   }

   public void startFromSettings() {
      if (this.run != null) {
         Chat.send("Alchemy is already brewing.");
      } else {
         AlchemyData$Ingredient chosen = byName(this.ingredient.get());
         if (chosen == null) {
            chosen = (AlchemyData$Ingredient)AlchemyData.INGREDIENTS.getFirst();
         }

         AlchemyData$Upgrade with = upgradeByName(this.upgrade.get());
         Start start = AlchemyRun.start(Minecraft.getInstance(), Recipe.of(chosen, with), chosen.name(), this.speed(), this.target());
         if (start.run() == null) {
            Chat.error(start.problem());
         } else {
            this.run = start.run();
            this.sameWorld = true;
            if (!this.isEnabled()) {
               this.setEnabled(true);
            }

            Chat.send("Alchemy is brewing " + chosen.name() + (with == null ? "" : " with " + with.name()) + ".");
         }
      }
   }

   public void stopBrewing() {
      if (this.run == null) {
         Chat.send("Alchemy isn't brewing.");
      } else {
         this.run.cancel(Minecraft.getInstance());
         Chat.send("Alchemy stopped. " + this.run.potions() + (this.run.potions() == 1 ? " potion" : " potions") + " made.");
         this.run = null;
         this.mark(null);
      }
   }

   private Speed speed() {
      String var1 = this.speed.get();

      return switch (var1) {
         case "Careful" -> Speed.CAREFUL;
         case "Fast" -> Speed.FAST;
         default -> Speed.NORMAL;
      };
   }

   public void setSpeed(String label) {
      this.speed.setValue(label);
   }

   private static AlchemyData$Ingredient byName(String name) {
      for (AlchemyData$Ingredient each : AlchemyData.INGREDIENTS) {
         if (each.name().equals(name)) {
            return each;
         }
      }

      return null;
   }

   private static AlchemyData$Upgrade upgradeByName(String name) {
      for (AlchemyData$Upgrade each : AlchemyData.UPGRADES) {
         if (each.name().equals(name)) {
            return each;
         }
      }

      return null;
   }

   @Override
   protected void onDisable() {
      if (this.run != null) {
         this.run.cancel(Minecraft.getInstance());
         this.run = null;
      }

      this.mark(null);
   }

   private void mark(BlockPos stand) {
      this.lastStand = stand;
      this.lastBox = stand == null ? null : new AABB(stand);
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (++this.sampleTicks >= 40) {
         this.sampleTicks = 0;
         double recent = AlchemyXp.recentPerHour();
         if (!AlchemyXp.brewing() || !(recent > 0.0) && this.history.size() <= 0) {
            if (!AlchemyXp.brewing() && this.history.size() > 0) {
               this.history.clear();
            }
         } else {
            this.history.push((float)recent);
         }
      }

      if (this.run != null) {
         if (this.run.tick(Minecraft.getInstance())) {
            BrewLoop loop = this.lastStand == null ? null : this.run.timers();
            Stand at = loop == null ? null : loop.visiting();
            if (at != null && at.pos().equals(this.lastStand)) {
               this.mark(null);
            }
         } else {
            String line = this.run.ended();
            AlchemyRun ended = this.run;
            this.run = null;
            BlockPos at = ended.lastStand();
            if (ended.stoppedShort() && this.sameWorld && at != null) {
               this.mark(at);
            }

            if (line != null && !line.isEmpty()) {
               Chat.send(line);
            }
         }
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      AlchemyRun running = this.run;
      if (running != null && !running.expectsTeleport() && event.getPacket() instanceof ClientboundPlayerPositionPacket) {
         running.interrupt("the server moved you");
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (this.run != null && event.isFromServer()) {
         String line = ChatFormatting.stripFormatting(event.getMessage());
         if (line != null) {
            Matcher visit = LocationUtils.ISLAND_VISITOR.matcher(line.strip());
            if (visit.matches()) {
               this.run.interrupt(visit.group(1) + " is visiting your island");
            }

            if (line.strip().equals("This block is already occupied!")) {
               this.run.occupied();
            }

            if (line.strip().equals("Your spawn location has been set!")) {
               this.run.spawnSet();
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      if (this.run != null && !this.run.expectsTeleport()) {
         this.run.interrupt("you changed worlds");
      }

      if (this.run == null || !this.run.expectsTeleport()) {
         this.sameWorld = false;
      }

      if (this.run == null) {
         this.mark(null);
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      boolean editing = Minecraft.getInstance().screen instanceof HudEditorScreen;
      AlchemyRun running = this.run;
      if (!editing && running == null && !AlchemyXp.brewing()) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         long total = AlchemyXp.total();
         if (total < 0L && editing) {
            total = AlchemyData.xpFor(25) + 436500L;
         }

         double recent = editing ? 3210000.0 : AlchemyXp.recentPerHour();
         double rate = editing ? 3050000.0 : AlchemyXp.perHour();
         int level = total < 0L ? -1 : AlchemyData.levelOf(total);
         int[] stands = editing ? new int[]{7, 12} : (running == null ? null : running.stands());
         String doing = stands != null
            ? "Brewing on " + stands[1] + (stands[1] == 1 ? " stand" : " stands")
            : (running != null ? running.status() : (recent > 0.0 ? "Brewing by hand" : "Not brewing"));
         this.card.begin(level < 0 ? "Alchemy" : "Alchemy " + level, doing, this.progress(total, level, rate));
         int made = editing ? 36 : (running == null ? -1 : running.potions());
         this.card
            .stat(
               "XP/h: " + AutoList.coins(recent),
               made < 0 ? null : (made == 1 ? "1 potion" : made + " potions"),
               editing && this.history.size() < 2 ? this.preview() : this.history
            );
         this.card.end(outSize);
      }
   }

   private String progress(long total, int level, double rate) {
      if (total < 0L) {
         return "Open your Skills menu to read the level";
      } else if (level >= 50) {
         return "The highest level";
      } else {
         int goal = Math.max(this.target(), level + 1);
         long left = AlchemyData.xpFor(goal) - total;
         if (rate > 0.0) {
            return "Level " + goal + " in " + AlchemyPlanner.hoursText(left / rate);
         } else {
            long step = AlchemyData.xpFor(level + 1) - AlchemyData.xpFor(level);
            return (total - AlchemyData.xpFor(level)) * 100L / step + "% of the way to " + (level + 1);
         }
      }
   }

   private HudCard$Series preview() {
      if (this.preview == null) {
         this.preview = new HudCard$Series(60);

         for (int i = 0; i < 60; i++) {
            double rise = 1.0 - Math.exp(-i / 8.0);
            double dip = i > 36 && i < 46 ? 0.4 * Math.sin((i - 36) / 10.0 * Math.PI) : 0.0;
            this.preview.push((float)(3200000.0 * rise * (1.0 - dip)));
         }
      }

      return this.preview;
   }

   @EventHandler
   private void onWorldOverlay(WorldOverlayEvent event) {
      AlchemyRun running = this.run;
      Minecraft minecraft = Minecraft.getInstance();
      if (!minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         AABB marked = this.lastBox;
         if (marked != null && LocationUtils.isCurrentArea(Island.PRIVATE_ISLAND)) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               WorldRender.box(view, marked, -870822, 1.6F, 0.14F);
            }
         }

         if (running != null && this.standTimers.get()) {
            BrewLoop loop = running.timers();
            WorldRender$View view = loop == null ? null : WorldRender.camera();
            if (view != null) {
               long now = System.currentTimeMillis();
               Stand visiting = loop.visiting();
               float ascent = SkijaRenderer.textAscent(6.5F);
               float cap = SkijaRenderer.textCapHeight(6.5F);

               for (Stand stand : loop.standList()) {
                  BlockPos pos = stand.pos();
                  WorldRender.projectInto(view, pos.getX() + 0.5, pos.getY() + 1.25, pos.getZ() + 0.5, this.point);
                  if (this.point[2] == 1.0F) {
                     this.timer(stand, stand == visiting, now, this.point[0], this.point[1], ascent, cap);
                  }
               }
            }
         }
      }
   }

   private void timer(Stand stand, boolean open, long now, float x, float y, float ascent, float cap) {
      float disc = 11.8F;
      SkijaRenderer.rect(x - disc, y - disc, disc * 2.0F, disc * 2.0F - 0.5F, -938470632, disc);
      this.arc(x, y, 1.0F, -12959929);
      long left = stand.doneAt() - now;
      if (open) {
         this.arc(x, y, 1.0F, -1);
         SkijaRenderer.circle(x, y, 1.8F, -1);
      } else if (stand.skipUntil() > now) {
         long rest = stand.skipUntil() - now;
         this.arc(x, y, 1.0F - Math.min(1.0F, (float)rest / 60000.0F), -1021334);
         seconds(rest, x, y, ascent, cap, -1021334);
      } else if (stand.doneAt() == 0L) {
         SkijaRenderer.line(x - 3.0F, y, x + 3.0F, y, 1.4F, -1929379841);
      } else if (left > 0L) {
         float fraction = stand.brewMs() > 0L ? 1.0F - Math.min(1.0F, (float)left / (float)stand.brewMs()) : 0.0F;
         this.arc(x, y, fraction, -870822);
         seconds(left, x, y, ascent, cap, -1);
      } else {
         this.arc(x, y, 1.0F, -9449077);
         this.arc[0] = x - 3.2F;
         this.arc[1] = y + 0.2F;
         this.arc[2] = x - 0.9F;
         this.arc[3] = y + 2.6F;
         this.arc[4] = x + 3.4F;
         this.arc[5] = y - 2.4F;
         SkijaRenderer.polylineJoined(this.arc, 3, 1.6F, -9449077, false);
      }
   }

   private void arc(float x, float y, float fraction, int argb) {
      if (!(fraction <= 0.0F)) {
         if (fraction >= 1.0F) {
            for (int i = 0; i <= 36; i++) {
               this.arc[i * 2] = x + ARC_X[i] * 8.5F;
               this.arc[i * 2 + 1] = y + ARC_Y[i] * 8.5F;
            }

            SkijaRenderer.polylineJoined(this.arc, 37, 1.8F, argb, false);
         } else {
            int whole = (int)(fraction * 36.0F);
            int count = 0;

            for (int i = 0; i <= whole; i++) {
               this.arc[count * 2] = x + ARC_X[i] * 8.5F;
               this.arc[count * 2 + 1] = y + ARC_Y[i] * 8.5F;
               count++;
            }

            double end = (-Math.PI / 2) + fraction * 2.0F * Math.PI;
            this.arc[count * 2] = x + (float)Math.cos(end) * 8.5F;
            this.arc[count * 2 + 1] = y + (float)Math.sin(end) * 8.5F;
            SkijaRenderer.polylineJoined(this.arc, ++count, 1.8F, argb, false);
         }
      }
   }

   private static void seconds(long ms, float x, float y, float ascent, float cap, int argb) {
      String text = SECONDS[(int)Math.min(SECONDS.length - 1, Math.max(0L, (ms + 999L) / 1000L))];
      float width = SkijaRenderer.textWidth(text, 6.5F);
      SkijaRenderer.text(text, x - width / 2.0F, y + cap / 2.0F + ascent, 6.5F, argb);
   }

   static {
      for (int i = 0; i <= 36; i++) {
         double angle = (-Math.PI / 2) + i * 2 * Math.PI / 36.0;
         ARC_X[i] = (float)Math.cos(angle);
         ARC_Y[i] = (float)Math.sin(angle);
      }

      for (int i = 0; i < SECONDS.length; i++) {
         SECONDS[i] = i + "s";
      }
   }
}
