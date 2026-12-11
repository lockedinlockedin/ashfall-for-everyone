package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.ContainerContentsEvent;
import com.notmeower.client.impl.events.ContainerSlotEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.InvActions;
import java.util.BitSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutoHarpModule extends Module {
   public static final String DEBUG = "autoharp";
   private static final String TITLE_PREFIX = "Harp - ";
   private final NumberSetting clickDelay = this.register(
      new NumberSetting("Click Delay", 50.0, 50.0, 300.0, 1.0, "ms").describe("Minimum time between harp note clicks.")
   );
   private final BitSet alreadyClicked = new BitSet();
   private int lastContainerId = Integer.MIN_VALUE;
   private long lastClickAtMs;

   public AutoHarpModule() {
      super("Auto Harp", "Automatically completes Melody's songs", Category.MACROS, -1);
   }

   @Override
   protected void onEnable() {
      this.reset();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      ChestMenu menu = this.harpMenu();
      if (menu == null) {
         this.reset();
      } else {
         int size = harpAreaSize(menu);

         for (int slot = 0; slot < size; slot++) {
            this.noteChanged(menu, slot, menu.getSlot(slot).getItem());
         }
      }
   }

   @EventHandler
   private void onSlot(ContainerSlotEvent event) {
      ChestMenu menu = this.harpMenu();
      if (menu != null && menu == event.menu()) {
         this.noteChanged(menu, event.slot(), event.stack());
      }
   }

   @EventHandler
   private void onContents(ContainerContentsEvent event) {
      ChestMenu menu = this.harpMenu();
      if (menu != null && menu == event.menu()) {
         int size = harpAreaSize(menu);

         for (int slot = 0; slot < size; slot++) {
            this.noteChanged(menu, slot, menu.getSlot(slot).getItem());
         }
      }
   }

   private ChestMenu harpMenu() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null
         && minecraft.gameMode != null
         && minecraft.screen != null
         && minecraft.screen.getTitle().getString().startsWith("Harp - ")
         && player.containerMenu instanceof ChestMenu menu) {
         if (menu.containerId != this.lastContainerId) {
            this.alreadyClicked.clear();
            this.lastContainerId = menu.containerId;
         }

         return menu;
      } else {
         return null;
      }
   }

   private void noteChanged(AbstractContainerMenu menu, int slot, ItemStack stack) {
      if (slot >= 0 && slot < harpAreaSize(menu)) {
         if (!isActiveNote(stack)) {
            this.alreadyClicked.clear(slot);
         } else if (!this.alreadyClicked.get(slot)) {
            long now = System.currentTimeMillis();
            if (now - this.lastClickAtMs >= (long)this.clickDelay.get()) {
               InvActions.click(menu.containerId, slot, 0, ContainerInput.PICKUP);
               this.alreadyClicked.set(slot);
               this.lastClickAtMs = now;
               Debug.log("autoharp", "clicked slot " + slot);
            }
         }
      }
   }

   static int harpAreaSize(AbstractContainerMenu menu) {
      return Math.max(0, menu.slots.size() - 36);
   }

   static boolean isActiveNote(ItemStack stack) {
      return !stack.isEmpty() && stack.getItem() == Items.QUARTZ_BLOCK;
   }

   private void reset() {
      this.alreadyClicked.clear();
      this.lastContainerId = Integer.MIN_VALUE;
      this.lastClickAtMs = 0L;
   }
}
