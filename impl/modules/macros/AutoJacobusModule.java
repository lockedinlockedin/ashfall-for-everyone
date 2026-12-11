package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.InvActions;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public class AutoJacobusModule extends Module {
   public static final String DEBUG = "autojacobus";
   private static final String UPGRADE_NAME = "accessory bag upgrades";
   private static final String UPGRADE_MARK = "click to upgrade";
   private static final String CONFIRM_NAME = "confirm";
   private static final String CONFIRM_MARK = "click to confirm";
   private final NumberSetting delay = this.register(
      new NumberSetting("Delay", 150.0, 50.0, 1000.0, 50.0, "ms").describe("How long to wait before each click once its button shows up.")
   );
   private AutoJacobusModule.Step step = AutoJacobusModule.Step.UPGRADE;
   private long seenAtMs;
   private int seenInMenu = Integer.MIN_VALUE;

   public AutoJacobusModule() {
      super("Auto Jacobus", "Buys and confirms the next Accessory Bag upgrade when Jacobus's menu opens", Category.MACROS, -1);
   }

   @Override
   protected void onEnable() {
      this.advance(AutoJacobusModule.Step.UPGRADE);
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         if (minecraft.screen == null) {
            this.advance(AutoJacobusModule.Step.UPGRADE);
         } else {
            AbstractContainerMenu menu = self.containerMenu;
            if (this.step != AutoJacobusModule.Step.DONE && menu != null && menu != self.inventoryMenu) {
               if (menu.containerId != this.seenInMenu) {
                  this.seenInMenu = menu.containerId;
                  this.seenAtMs = 0L;
               }

               for (Slot slot : menu.slots) {
                  if (slot.container != self.getInventory()) {
                     ItemStack stack = slot.getItem();
                     if (!stack.isEmpty()) {
                        String name = stack.getHoverName().getString();
                        boolean match = this.step == AutoJacobusModule.Step.UPGRADE ? isUpgrade(name, loreLines(stack)) : isConfirm(name, loreLines(stack));
                        if (match) {
                           long now = System.currentTimeMillis();
                           if (this.seenAtMs == 0L) {
                              this.seenAtMs = now;
                           }

                           if (now - this.seenAtMs < (long)this.delay.get()) {
                              return;
                           }

                           InvActions.click(menu.containerId, slot.index, 0, ContainerInput.PICKUP);
                           Debug.chat("autojacobus", "clicked " + this.step + ", slot " + slot.index + " container " + menu.containerId);
                           this.advance(this.step == AutoJacobusModule.Step.UPGRADE ? AutoJacobusModule.Step.CONFIRM : AutoJacobusModule.Step.DONE);
                           return;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void advance(AutoJacobusModule.Step next) {
      this.step = next;
      this.seenAtMs = 0L;
   }

   static boolean isUpgrade(String name, List<String> lore) {
      return matches(name, lore, "accessory bag upgrades", "click to upgrade");
   }

   static boolean isConfirm(String name, List<String> lore) {
      return matches(name, lore, "confirm", "click to confirm");
   }

   private static boolean matches(String name, List<String> lore, String wantedName, String mark) {
      if (!AutoSellModule.strip(name).trim().toLowerCase(Locale.ROOT).equals(wantedName)) {
         return false;
      } else {
         for (String line : lore) {
            if (AutoSellModule.strip(line).toLowerCase(Locale.ROOT).contains(mark)) {
               return true;
            }
         }

         return false;
      }
   }

   private static List<String> loreLines(ItemStack stack) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore == null) {
         return List.of();
      } else {
         List<String> out = new ArrayList();

         for (Component line : lore.lines()) {
            out.add(line.getString());
         }

         return out;
      }
   }

   private static enum Step {
      UPGRADE,
      CONFIRM,
      DONE;
   }
}
