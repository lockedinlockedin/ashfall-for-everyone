package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.HealItems;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.LocationUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

public class HealSlotsModule extends Module {
   private NumberSetting firstSlot = this.register(
      new NumberSetting("First Hotbar Slot", 7.0, 1.0, 9.0, 1.0).describe("The first hotbar slot heals are pinned to.")
   );
   private NumberSetting count = this.register(new NumberSetting("Heal Slots", 3.0, 1.0, 4.0, 1.0).describe("How many slots from there are kept for heals."));
   private NumberSetting delay = this.register(
      new NumberSetting("Delay", 200.0, 80.0, 800.0, 10.0, "ms").describe("How long to wait between moving one item and the next.")
   );

   public HealSlotsModule() {
      super("Heal Slots", "Pins your heals to the same slots", Category.RAVENGUARD, -1);
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && !LocationUtils.inTown() && minecraft.screen instanceof AbstractContainerScreen<?> screen) {
         AbstractContainerMenu menu = screen.getMenu();
         if (menu.getCarried().isEmpty() && InvActions.ready()) {
            Container inventory = player.getInventory();
            int first = (int)this.firstSlot.get() - 1;
            int slots = (int)this.count.get();

            for (int k = 0; k < slots; k++) {
               int destination = first + k;
               if (destination >= 0 && destination <= 8 && !HealItems.isHeal(inventory.getItem(destination))) {
                  int source = findHealOutside(inventory, first, slots);
                  if (source < 0) {
                     return;
                  }

                  int sourceIndex = menuSlotIndex(menu, inventory, source);
                  if (sourceIndex < 0) {
                     return;
                  }

                  InvActions.click(menu.containerId, sourceIndex, destination, ContainerInput.SWAP);
                  InvActions.mark((int)this.delay.get(), 80);
                  return;
               }
            }
         }
      }
   }

   private static int findHealOutside(Container inventory, int first, int count) {
      for (int i = 0; i < 36; i++) {
         if ((i < first || i >= first + count) && HealItems.isHeal(inventory.getItem(i))) {
            return i;
         }
      }

      return -1;
   }

   private static int menuSlotIndex(AbstractContainerMenu menu, Container inventory, int containerSlot) {
      for (Slot slot : menu.slots) {
         if (slot.container == inventory && slot.getContainerSlot() == containerSlot) {
            return slot.index;
         }
      }

      return -1;
   }
}
