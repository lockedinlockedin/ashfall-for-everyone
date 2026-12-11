package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.modules.misc.CrownValueModule;
import com.notmeower.client.impl.utils.HealItems;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class InventoryCleanerModule extends Module {
   private NumberSetting minValue = this.register(new NumberSetting("Min Crowns", 5.0, 0.0, 100.0, 1.0).describe("Bins anything worth less than this."));
   private NumberSetting delay = this.register(
      new NumberSetting("Delay", 150.0, 60.0, 600.0, 10.0, "ms").describe("How long to wait between dropping one item and the next.")
   );
   private BooleanSetting keepHeals = this.register(new BooleanSetting("Keep Heals", true).describe("Never bins healing items, whatever they are worth."));
   private int lastContainerId = Integer.MIN_VALUE;

   public InventoryCleanerModule() {
      super("Inventory Cleaner", "Throws out shit based off a filter you set", Category.RAVENGUARD, -1);
   }

   @Override
   protected void onDisable() {
      this.lastContainerId = Integer.MIN_VALUE;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.screen instanceof AbstractContainerScreen<?> screen) {
         AbstractContainerMenu menu = screen.getMenu();
         InvActions.onContainer(menu.containerId, screen.getTitle().getString());
         if (!InvActions.isExcluded(menu.containerId) && (!LocationUtils.inTown() || screen instanceof InventoryScreen)) {
            if (menu.containerId != this.lastContainerId) {
               this.lastContainerId = menu.containerId;
               InvActions.mark(250, 220);
            } else if (menu.getCarried().isEmpty() && InvActions.ready()) {
               Container inventory = player.getInventory();
               int minimum = (int)this.minValue.get();

               for (int i = 0; i < menu.slots.size(); i++) {
                  Slot slot = (Slot)menu.slots.get(i);
                  if (slot.container == inventory && slot.hasItem()) {
                     ItemStack stack = slot.getItem();
                     if (!this.keepHeals.get() || !HealItems.isHeal(stack)) {
                        OptionalInt value = CrownValueModule.crownValue(stack);
                        if (!value.isEmpty() && value.getAsInt() < minimum) {
                           InvActions.click(menu.containerId, i, 1, ContainerInput.THROW);
                           InvActions.mark((int)this.delay.get(), 80);
                           return;
                        }
                     }
                  }
               }
            }
         }
      }
   }
}
