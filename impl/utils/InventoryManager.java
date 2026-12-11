package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

public final class InventoryManager {
   private static final Deque<Runnable> ACTIONS = new ArrayDeque();
   private static final InventoryManager LISTENER = new InventoryManager();

   private InventoryManager() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   @EventHandler
   private void onTickEnd(ClientTickEvent event) {
      onTick();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      clear();
      InventoryFreeze.reset();
   }

   public static void onTick() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.gameMode != null && !ACTIONS.isEmpty()) {
         InventoryFreeze.queuePending();
         InventoryFreeze.neutralise();
         ((Runnable)ACTIONS.pollFirst()).run();
      }
   }

   public static int drain(int max) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.gameMode != null) {
         int ran = 0;

         for (int cap = Math.max(0, max); !ACTIONS.isEmpty() && ran < cap; ran++) {
            InventoryFreeze.neutralise();
            ((Runnable)ACTIONS.pollFirst()).run();
         }

         InventoryFreeze.clicksSent(ran);
         return ran;
      } else {
         return 0;
      }
   }

   public static void clear() {
      ACTIONS.clear();
   }

   public static int queued() {
      return ACTIONS.size();
   }

   public static void queueSelectHotbar(int hotbarSlot) {
      ACTIONS.addLast((Runnable)() -> {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && hotbarSlot >= 0 && hotbarSlot <= 8) {
            minecraft.player.getInventory().setSelectedSlot(hotbarSlot);
         }
      });
   }

   private static int currentMenu() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player == null ? Integer.MIN_VALUE : minecraft.player.containerMenu.containerId;
   }

   private static boolean stillOpen(Minecraft minecraft, int queuedMenu) {
      if (minecraft.player.containerMenu.containerId == queuedMenu) {
         return true;
      } else {
         ACTIONS.clear();
         return false;
      }
   }

   public static void queueSwapWithHotbar(int containerSlot, int hotbarSlot) {
      int menu = currentMenu();
      ACTIONS.addLast(
         (Runnable)() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null && minecraft.gameMode != null && stillOpen(minecraft, menu)) {
               if (containerSlot >= 0 && containerSlot < minecraft.player.containerMenu.slots.size()) {
                  if (hotbarSlot >= 0 && hotbarSlot <= 8) {
                     minecraft.gameMode
                        .handleContainerInput(minecraft.player.containerMenu.containerId, containerSlot, hotbarSlot, ContainerInput.SWAP, minecraft.player);
                  }
               }
            }
         }
      );
   }

   public static void queueDrop(int containerSlot, boolean fullStack) {
      int menu = currentMenu();
      ACTIONS.addLast(
         (Runnable)() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null && minecraft.gameMode != null && stillOpen(minecraft, menu)) {
               if (containerSlot >= 0 && containerSlot < minecraft.player.containerMenu.slots.size()) {
                  minecraft.gameMode
                     .handleContainerInput(minecraft.player.containerMenu.containerId, containerSlot, fullStack ? 1 : 0, ContainerInput.THROW, minecraft.player);
               }
            }
         }
      );
   }

   public static void queueMove(int fromContainerSlot, int toContainerSlot) {
      queuePickup(fromContainerSlot, toContainerSlot, fromContainerSlot);
      queuePickup(fromContainerSlot, toContainerSlot, toContainerSlot);
      queuePickup(fromContainerSlot, toContainerSlot, fromContainerSlot);
   }

   private static void queuePickup(int fromContainerSlot, int toContainerSlot, int clickSlot) {
      int menu = currentMenu();
      ACTIONS.addLast((Runnable)() -> {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.gameMode != null && stillOpen(minecraft, menu)) {
            int size = minecraft.player.containerMenu.slots.size();
            if (fromContainerSlot >= 0 && toContainerSlot >= 0 && fromContainerSlot < size && toContainerSlot < size) {
               minecraft.gameMode.handleContainerInput(minecraft.player.containerMenu.containerId, clickSlot, 0, ContainerInput.PICKUP, minecraft.player);
            }
         }
      });
   }

   public static String slotSummary(int containerSlot) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         return "no-player";
      } else if (containerSlot >= 0 && containerSlot < minecraft.player.containerMenu.slots.size()) {
         ItemStack stack = minecraft.player.containerMenu.getSlot(containerSlot).getItem();
         return stack.isEmpty() ? "empty" : stack.getHoverName().getString() + " x" + stack.getCount();
      } else {
         return "invalid-slot";
      }
   }
}
