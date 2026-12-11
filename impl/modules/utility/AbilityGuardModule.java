package com.notmeower.client.impl.modules.utility;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

public class AbilityGuardModule extends Module {
   private BooleanSetting guardDrop = this.register(
      new BooleanSetting("Guard Drop Key", true).describe("Stops the drop key throwing your item when an ability is on cooldown.")
   );
   private BooleanSetting guardOffhand = this.register(new BooleanSetting("Guard Offhand Key", true).describe("The same for the offhand swap key."));
   private BooleanSetting ctrlOverride = this.register(new BooleanSetting("Ctrl Forces Drop", true).describe("Hold Ctrl to drop anyway."));
   private NumberSetting lockout = this.register(
      new NumberSetting("Manual Lockout", 0.0, 0.0, 15.0, 0.5, "s").describe("How long the guard stays off after you drop something on purpose.")
   );
   private BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());
   private boolean dropWasDown;
   private boolean offhandWasDown;
   private long lockoutUntil;
   private boolean lastBlocked;
   private boolean loggedOnce;

   public AbilityGuardModule() {
      super("Ability Guard", "Stops your item dropping when you spam an ability on cooldown", Category.RAVENGUARD, -1);
   }

   @Override
   protected void onDisable() {
      this.dropWasDown = false;
      this.offhandWasDown = false;
      this.lockoutUntil = 0L;
      this.lastBlocked = false;
      this.loggedOnce = false;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.screen == null) {
         boolean blocked = this.shouldBlock(minecraft, player);
         if (this.debug.get()) {
            this.report(player, blocked);
         }

         if (this.guardDrop.get()) {
            this.dropWasDown = this.handle(minecraft.options.keyDrop, this.dropWasDown, blocked);
         }

         if (this.guardOffhand.get()) {
            this.offhandWasDown = this.handle(minecraft.options.keySwapOffhand, this.offhandWasDown, blocked);
         }
      } else {
         this.dropWasDown = false;
         this.offhandWasDown = false;
      }
   }

   private boolean handle(KeyMapping key, boolean wasDown, boolean blocked) {
      boolean down = key.isDown();
      if (down && !wasDown && !blocked && this.lockout.get() > 0.0) {
         this.lockoutUntil = System.currentTimeMillis() + (long)(this.lockout.get() * 1000.0);
      }

      if (blocked) {
         int drained = 0;

         while (key.consumeClick()) {
            drained++;
         }

         if (drained > 0 && this.debug.get()) {
            Logger.info(String.format(Locale.ROOT, "abilityguard swallowed=%d, key=%s", drained, key.getName()));
         }
      }

      return down;
   }

   private boolean shouldBlock(Minecraft minecraft, LocalPlayer player) {
      if (this.ctrlOverride.get() && minecraft.hasControlDown()) {
         return false;
      } else if (this.lockout.get() > 0.0 && System.currentTimeMillis() < this.lockoutUntil) {
         return false;
      } else {
         ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
         return !held.isEmpty() && player.getCooldowns().isOnCooldown(held);
      }
   }

   private void report(LocalPlayer player, boolean blocked) {
      ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
      String name = held.isEmpty() ? "<empty>" : held.getHoverName().getString();
      if (!this.loggedOnce) {
         this.loggedOnce = true;
         Logger.info(String.format(Locale.ROOT, "abilityguard watching, held=%s", name));
      }

      if (blocked != this.lastBlocked) {
         this.lastBlocked = blocked;
         Logger.info(
            String.format(
               Locale.ROOT,
               "abilityguard blocked=%s, held=%s, cooldown=%.2f",
               blocked,
               name,
               held.isEmpty() ? 0.0F : player.getCooldowns().getCooldownPercent(held, 0.0F)
            )
         );
      }
   }
}
