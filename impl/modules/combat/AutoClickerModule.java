package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.Auras;
import com.notmeower.client.impl.utils.ItemTags;
import java.util.random.RandomGenerator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

public class AutoClickerModule extends Module {
   public static AutoClickerModule I;
   private static final RandomGenerator RANDOM = RandomGenerator.getDefault();
   private static final String MODE_COOLDOWN = "Attack Cooldown";
   private static final String MODE_NO_COOLDOWN = "No Cooldown";
   private ModeSetting mode = this.register(
      new ModeSetting("Mode", "Attack Cooldown", "Attack Cooldown", "No Cooldown")
         .describe("Attack Cooldown waits for a full damage bar before each hit. No Cooldown clicks at the rate set below.")
   );
   private NumberSetting minDelay = this.register(new NumberSetting("Min Delay", 40.0, 0.0, 400.0, 5.0, "ms").describe("The shortest gap between clicks."));
   private NumberSetting maxDelay = this.register(
      new NumberSetting("Max Delay", 100.0, 0.0, 400.0, 5.0, "ms").describe("The longest gap between clicks. Each gap is picked between the two.")
   );
   private BooleanSetting targetOnly = this.register(
      new BooleanSetting("Target Only", true).describe("Only clicks when something is actually under your crosshair.")
   );
   private BooleanSetting holdLeft = this.register(
      new BooleanSetting("Hold Left Click", true).describe("Only clicks while you are holding the attack key. Off, it clicks on its own.")
   );
   private NumberSetting perTick = this.register(
      new NumberSetting("Clicks per tick", 1.0, 1.0, 20.0, 1.0)
         .describe("How many attacks go out each time it clicks. Higher hits faster than the delay sliders allow.")
   );
   private NumberSetting cps = this.register(new NumberSetting("CPS", 10.0, 0.0, 20.0, 1.0).describe("Clicks a second while you hold the attack key."));
   private BooleanSetting humanization = this.register(
      new BooleanSetting("Humanization", true).describe("Varies the gap between clicks instead of clicking on a perfect rhythm.")
   );
   private long scheduledHit;

   public AutoClickerModule() {
      super("Auto Clicker", "Automatically clicks for you", Category.COMBAT, -1);
      I = this;
      this.minDelay.visibleWhen(() -> this.mode.is("Attack Cooldown"));
      this.maxDelay.visibleWhen(() -> this.mode.is("Attack Cooldown"));
      this.targetOnly.visibleWhen(() -> this.mode.is("Attack Cooldown"));
      this.holdLeft.visibleWhen(() -> this.mode.is("Attack Cooldown"));
      this.perTick.visibleWhen(() -> this.mode.is("Attack Cooldown"));
      this.cps.visibleWhen(() -> this.mode.is("No Cooldown"));
      this.humanization.visibleWhen(() -> this.mode.is("No Cooldown"));
      this.mode.onChange(() -> this.scheduledHit = 0L);
   }

   @Override
   protected void onDisable() {
      this.scheduledHit = 0L;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player == null || minecraft.gameMode == null || minecraft.level == null || minecraft.screen != null) {
         this.scheduledHit = 0L;
      } else if (Auras.enabled()) {
         this.scheduledHit = 0L;
      } else {
         if (this.mode.is("No Cooldown")) {
            this.noCooldownTick(minecraft, player);
         } else {
            this.attackCooldownTick(minecraft, player);
         }
      }
   }

   private void attackCooldownTick(Minecraft minecraft, LocalPlayer player) {
      if (this.holdLeft.get() && !minecraft.options.keyAttack.isDown()) {
         this.scheduledHit = 0L;
      } else if (player.getAttackStrengthScale(0.0F) < 1.0F) {
         this.scheduledHit = 0L;
      } else {
         long now = System.currentTimeMillis();
         if (this.scheduledHit == 0L) {
            long low = (long)this.minDelay.get();
            long high = Math.max(low, (long)this.maxDelay.get());
            this.scheduledHit = now + low + (long)(Math.random() * (high - low + 1L));
         } else if (now >= this.scheduledHit) {
            int clicks = (int)this.perTick.get();
            if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() != player) {
               boolean fair = fairGame(player, hit.getEntity());

               for (int i = 0; i < clicks; i++) {
                  if (fair) {
                     minecraft.gameMode.attack(player, hit.getEntity());
                  }

                  player.swing(InteractionHand.MAIN_HAND);
               }

               this.scheduledHit = 0L;
            } else if (!this.targetOnly.get()) {
               for (int i = 0; i < clicks; i++) {
                  player.swing(InteractionHand.MAIN_HAND);
               }

               this.scheduledHit = 0L;
            }
         }
      }
   }

   private void noCooldownTick(Minecraft minecraft, LocalPlayer player) {
      if (minecraft.options.keyAttack.isDown() && !(this.cps.get() < 1.0)) {
         long now = System.currentTimeMillis();
         if (this.scheduledHit == 0L) {
            this.scheduledHit = now;
         }

         if (now >= this.scheduledHit) {
            if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() != player && fairGame(player, hit.getEntity())) {
               minecraft.gameMode.attack(player, hit.getEntity());
            }

            player.swing(InteractionHand.MAIN_HAND);
            this.scheduledHit = this.scheduledHit + this.interval();
            if (this.scheduledHit < now) {
               this.scheduledHit = now;
            }
         }
      } else {
         this.scheduledHit = 0L;
      }
   }

   private static boolean fairGame(LocalPlayer player, Entity other) {
      return !ItemTags.melee(player.getItemInHand(InteractionHand.MAIN_HAND)) ? false : !(other instanceof Player someone && !PvpAuraModule.enemy(someone));
   }

   private long interval() {
      long nominal = Math.round(1000.0 / this.cps.get());
      if (!this.humanization.get()) {
         return nominal;
      } else {
         double spread = nominal * 0.25;
         double jitter = (RANDOM.nextDouble() + RANDOM.nextDouble() - 1.0) * spread;
         return Math.max(1L, Math.round(nominal + jitter));
      }
   }
}
