package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public class AutoBandageModule extends Module {
   public static AutoBandageModule I;
   private static final Pattern OVER_SECONDS = Pattern.compile("over\\s+(\\d+(?:\\.\\d+)?)\\s+second");
   private NumberSetting health = this.register(
      new NumberSetting("Health", 90.0, 1.0, 200.0, 1.0).describe("Heals when your health drops to this or below, read off the SkyBlock health bar.")
   );
   private NumberSetting delay = this.register(
      new NumberSetting("Delay", 1200.0, 300.0, 5000.0, 50.0, "ms").describe("The shortest gap between two heals, so one heal doesn't cut off the last.")
   );
   private BooleanSetting swapBack = this.register(
      new BooleanSetting("Swap Back", false).describe("Puts the item you were holding back in your hand once the heal is done.")
   );
   private BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());
   private long nextAllowed;
   private long swappedAt;
   private int returnSlot = -1;
   private int lastHealth = -1;
   private boolean holdingUse;

   public AutoBandageModule() {
      super("Auto Bandage", "Heals you when you get low", Category.RAVENGUARD, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      this.releaseUse(Minecraft.getInstance());
      this.returnSlot = -1;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.gameMode != null && minecraft.getConnection() != null && minecraft.screen == null) {
         Inventory inventory = player.getInventory();
         long now = System.currentTimeMillis();
         int[] bar = ScoreboardUtils.health();
         if (bar != null && bar[0] > 0) {
            int current = bar[0];
            boolean low = current <= (int)this.health.get();
            boolean rising = this.lastHealth >= 0 && current > this.lastHealth;
            this.lastHealth = current;
            if (!low) {
               if (this.holdingUse) {
                  this.releaseUse(minecraft);
               } else {
                  this.restoreSlot(inventory);
               }
            } else if (rising && !player.isUsingItem()) {
               this.releaseUse(minecraft);
            } else if (now < this.nextAllowed) {
               this.releaseUse(minecraft);
            } else {
               int slot = findHeal(inventory);
               if (slot < 0) {
                  this.releaseUse(minecraft);
                  this.restoreSlot(inventory);
               } else if (inventory.getSelectedSlot() != slot) {
                  if (this.swapBack.get() && this.returnSlot < 0) {
                     this.returnSlot = inventory.getSelectedSlot();
                  }

                  this.releaseUse(minecraft);
                  inventory.setSelectedSlot(slot);
                  this.swappedAt = now;
                  if (this.debug.get()) {
                     Logger.info(String.format(Locale.ROOT, "autobandage swap slot=%d, hp=%d", slot, current));
                  }
               } else if (now - this.swappedAt >= 120L) {
                  if (player.isUsingItem()) {
                     minecraft.options.keyUse.setDown(true);
                     this.holdingUse = true;
                  } else {
                     minecraft.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                     if (player.isUsingItem()) {
                        minecraft.options.keyUse.setDown(true);
                        this.holdingUse = true;
                     } else {
                        long channel = channelMs(inventory.getItem(slot));
                        this.nextAllowed = now + Math.max((long)this.delay.get(), channel + 400L);
                     }

                     if (this.debug.get()) {
                        Logger.info(String.format(Locale.ROOT, "autobandage use slot=%d, hp=%d, channel=%d", slot, current, channelMs(inventory.getItem(slot))));
                     }
                  }
               }
            }
         } else {
            this.releaseUse(minecraft);
            this.lastHealth = -1;
         }
      } else {
         this.releaseUse(minecraft);
         this.lastHealth = -1;
      }
   }

   public void onActionRejected() {
      this.nextAllowed = Math.max(this.nextAllowed, System.currentTimeMillis() + 1000L);
      this.releaseUse(Minecraft.getInstance());
      if (this.debug.get()) {
         Logger.warn("autobandage action rejected, backing off");
      }
   }

   private static long channelMs(ItemStack stack) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore == null) {
         return 0L;
      } else {
         for (Component line : lore.lines()) {
            Matcher matcher = OVER_SECONDS.matcher(line.getString().toLowerCase(Locale.ROOT));
            if (matcher.find()) {
               try {
                  return (long)(Double.parseDouble(matcher.group(1)) * 1000.0);
               } catch (NumberFormatException var6) {
                  return 0L;
               }
            }
         }

         return 0L;
      }
   }

   private void restoreSlot(Inventory inventory) {
      if (this.returnSlot >= 0) {
         if (this.swapBack.get() && this.returnSlot < 9 && inventory.getSelectedSlot() != this.returnSlot) {
            inventory.setSelectedSlot(this.returnSlot);
         }

         this.returnSlot = -1;
      }
   }

   private void releaseUse(Minecraft minecraft) {
      if (this.holdingUse && minecraft.options != null) {
         this.holdingUse = false;
         KeyState.restore(minecraft, minecraft.options.keyUse, false);
      }
   }

   private static int findHeal(Inventory inventory) {
      for (int i = 0; i < 9; i++) {
         ItemLore lore = (ItemLore)inventory.getItem(i).get(DataComponents.LORE);
         if (lore != null) {
            for (Component line : lore.lines()) {
               if (line.getString().toLowerCase(Locale.ROOT).contains("heal")) {
                  return i;
               }
            }
         }
      }

      return -1;
   }
}
