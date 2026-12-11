package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.dungeon.f7.AutoP5;
import com.notmeower.client.impl.events.ClientTickEvent;
import net.minecraft.client.Minecraft;

public class AutoP5Module extends Module {
   public static AutoP5Module I;
   private final BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());
   private final ModeSetting healerTeam = this.register(
      new ModeSetting("Healer priority", "Arch prio", "Arch prio", "Bers prio").describe("Which class the healer stands with when the dragons spawn.")
   );
   private final BooleanSetting autoLastBreath = this.register(
      new BooleanSetting("Auto Last Breath", false)
         .describe("While you hold Last Breath and look straight up in the dragon phase, draws it and lets go for you.")
   );
   private final NumberSetting purpleDelay = this.register(
      new NumberSetting("Purple delay", 8.0, 1.0, 15.0, 1.0, "t").describe("How long Last Breath is drawn before it is let go at the purple dragon.")
   );
   private final NumberSetting blueDelay = this.register(
      new NumberSetting("Blue delay", 8.0, 1.0, 15.0, 1.0, "t").describe("How long Last Breath is drawn before it is let go at the blue dragon.")
   );
   private final NumberSetting orangeDelay = this.register(
      new NumberSetting("Orange delay", 8.0, 1.0, 15.0, 1.0, "t").describe("How long Last Breath is drawn before it is let go at the orange dragon.")
   );
   private final NumberSetting redDelay = this.register(
      new NumberSetting("Red delay", 8.0, 1.0, 15.0, 1.0, "t").describe("How long Last Breath is drawn before it is let go at the red dragon.")
   );
   private final NumberSetting greenDelay = this.register(
      new NumberSetting("Green delay", 8.0, 1.0, 15.0, 1.0, "t").describe("How long Last Breath is drawn before it is let go at the green dragon.")
   );
   private final BooleanSetting autoIceSpray = this.register(new BooleanSetting("Auto Ice Spray", false).describe("Uses Ice Spray Wand on the dragon for you."));
   private final NumberSetting iceSprayTick = this.register(
      new NumberSetting("Ice spray at", 1.0, 1.0, 10.0, 1.0).describe("When Ice Spray is thrown after a dragon starts spawning. Higher throws it sooner.")
   );
   private final BooleanSetting autoSoulWhip = this.register(new BooleanSetting("Auto Soul Whip", false).describe("Uses Soul Whip for you."));
   private final NumberSetting soulWhipTick = this.register(
      new NumberSetting("Soul whip hold", 15.0, 15.0, 50.0, 1.0, "t").describe("How many ticks after the Ice Spray the Soul Whip is let go.")
   );
   private final KeybindSetting stopPathKey = this.register(
      new KeybindSetting("Stop path key", -1).describe("Stops the walk to a dragon the moment you press it.")
   );

   public AutoP5Module() {
      super("Auto P5", "Runs around and debuffs dragons in P5 section", Category.DUNGEONS, -1);
      I = this;
      this.purpleDelay.visibleWhen(this.autoLastBreath::get).revealedBy(this.autoLastBreath);
      this.blueDelay.visibleWhen(this.autoLastBreath::get).revealedBy(this.autoLastBreath);
      this.orangeDelay.visibleWhen(this.autoLastBreath::get).revealedBy(this.autoLastBreath);
      this.redDelay.visibleWhen(this.autoLastBreath::get).revealedBy(this.autoLastBreath);
      this.greenDelay.visibleWhen(this.autoLastBreath::get).revealedBy(this.autoLastBreath);
      this.iceSprayTick.visibleWhen(this.autoIceSpray::get).revealedBy(this.autoIceSpray);
      this.autoSoulWhip.visibleWhen(this.autoIceSpray::get).revealedBy(this.autoIceSpray);
      this.soulWhipTick.visibleWhen(() -> this.autoIceSpray.get() && this.autoSoulWhip.get()).revealedBy(this.autoSoulWhip);
   }

   public static boolean on() {
      return I != null && I.isEnabled();
   }

   public static boolean debug() {
      return I != null && I.debug.get();
   }

   public static int healerTeam() {
      return I != null && "Bers prio".equals(I.healerTeam.get()) ? 1 : 0;
   }

   public static boolean autoLastBreath() {
      return I != null && I.autoLastBreath.get();
   }

   public static int lastBreathDelay(String color) {
      if (I == null) {
         return 8;
      } else {
         String var2 = color == null ? "" : color;

         NumberSetting setting = switch (var2) {
            case "Red" -> I.redDelay;
            case "Blue" -> I.blueDelay;
            case "Orange" -> I.orangeDelay;
            case "Green" -> I.greenDelay;
            default -> I.purpleDelay;
         };
         return (int)setting.get();
      }
   }

   public static boolean autoIceSpray() {
      return I != null && I.autoIceSpray.get();
   }

   public static int iceSprayTick() {
      return I == null ? 1 : (int)I.iceSprayTick.get();
   }

   public static boolean autoSoulWhip() {
      return I != null && I.autoSoulWhip.get();
   }

   public static boolean stopPathKeyDown(Minecraft minecraft) {
      return I != null && I.stopPathKey.isDown(minecraft);
   }

   public static int soulWhipTick() {
      return I == null ? 15 : (int)I.soulWhipTick.get();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      AutoP5.onTick();
   }

   @Override
   protected void onDisable() {
      AutoP5.stop();
   }
}
