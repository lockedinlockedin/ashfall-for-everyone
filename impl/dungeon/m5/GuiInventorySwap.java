package com.notmeower.client.impl.dungeon.m5;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
public final class GuiInventorySwap {
   private static final int ACTION_NONE = 0;
   private static final int ACTION_SWAP = 1;
   private static final int ACTION_CLOSE = 2;
   private static final int OPEN_DELAY_TICKS = 1;
   private static final int RETRY_DELAY_TICKS = 2;
   private static final int MAX_SWAP_ATTEMPTS = 2;
   private static int sourceInventorySlot = -1;
   private static int targetHotbarSlot = -1;
   private static boolean openedInventoryScreen;
   private static boolean closeScreenAfterSwap;
   private static int swapAttempts;
   private static int pendingAction = 0;
   private static int nextRetryTick = Integer.MIN_VALUE;

   private GuiInventorySwap() {
   }

   public static boolean isBusy() {
      return sourceInventorySlot >= 0;
   }

   public static boolean requestSwap(Minecraft minecraft, int sourceSlot, int hotbarSlot, boolean closeAfter) {
      if (!canSwap(minecraft, sourceSlot, hotbarSlot, false)) {
         return false;
      } else {
         sourceInventorySlot = sourceSlot;
         targetHotbarSlot = hotbarSlot;
         openedInventoryScreen = false;
         closeScreenAfterSwap = closeAfter;
         swapAttempts = 0;
         if (!(minecraft.screen instanceof InventoryScreen)) {
            minecraft.setScreen(new InventoryScreen(minecraft.player));
            openedInventoryScreen = minecraft.screen instanceof InventoryScreen;
         }

         pendingAction = 1;
         nextRetryTick = minecraft.player.tickCount + 1;
         return true;
      }
   }

   public static void onTick() {
      Minecraft minecraft = Minecraft.getInstance();
      if (isBusy()) {
         if (!canSwap(minecraft, sourceInventorySlot, targetHotbarSlot, true)) {
            finish(minecraft, false);
         } else if (minecraft.player.tickCount >= nextRetryTick) {
            if (pendingAction == 2) {
               finish(minecraft, true);
            } else if (pendingAction != 1) {
               finish(minecraft, false);
            } else if (swapAttempts >= 2) {
               finish(minecraft, false);
            } else if (!sendSwapClick(minecraft)) {
               swapAttempts++;
               nextRetryTick = minecraft.player.tickCount + 2;
               if (swapAttempts >= 2) {
                  finish(minecraft, false);
               }
            } else if (closeScreenAfterSwap) {
               pendingAction = 2;
               nextRetryTick = minecraft.player.tickCount + 1;
            } else {
               finish(minecraft, true);
            }
         }
      }
   }

   private static boolean sendSwapClick(Minecraft minecraft) {
      if (minecraft.player != null && minecraft.gameMode != null) {
         if (sourceInventorySlot < 0 || sourceInventorySlot >= minecraft.player.containerMenu.slots.size()) {
            return false;
         } else if (targetHotbarSlot >= 0 && targetHotbarSlot <= 8) {
            minecraft.gameMode
               .handleContainerInput(minecraft.player.containerMenu.containerId, sourceInventorySlot, targetHotbarSlot, ContainerInput.SWAP, minecraft.player);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void finish(Minecraft minecraft, boolean success) {
      if (minecraft != null && (success && closeScreenAfterSwap || !success && openedInventoryScreen)) {
         if (minecraft.player != null) {
            minecraft.player.closeContainer();
         }

         if (minecraft.screen instanceof InventoryScreen) {
            minecraft.setScreen(null);
         }
      }

      reset();
   }

   private static boolean canSwap(Minecraft minecraft, int sourceSlot, int hotbarSlot, boolean allowBusy) {
      if (minecraft == null || minecraft.player == null || minecraft.gameMode == null) {
         return false;
      } else if (!allowBusy && isBusy()) {
         return false;
      } else if (sourceSlot < 9 || sourceSlot >= 36) {
         return false;
      } else if (hotbarSlot < 0 || hotbarSlot > 8) {
         return false;
      } else if (!minecraft.player.containerMenu.getCarried().isEmpty()) {
         return false;
      } else if (minecraft.player.containerMenu != minecraft.player.inventoryMenu) {
         return false;
      } else {
         return !allowBusy && menuSlotItem(minecraft, sourceSlot).isEmpty() ? false : minecraft.screen == null || minecraft.screen instanceof InventoryScreen;
      }
   }

   private static ItemStack menuSlotItem(Minecraft minecraft, int menuSlotId) {
      if (minecraft.player == null) {
         return ItemStack.EMPTY;
      } else {
         return menuSlotId >= 0 && menuSlotId < minecraft.player.containerMenu.slots.size()
            ? minecraft.player.containerMenu.getSlot(menuSlotId).getItem()
            : ItemStack.EMPTY;
      }
   }

   public static void reset() {
      sourceInventorySlot = -1;
      targetHotbarSlot = -1;
      openedInventoryScreen = false;
      closeScreenAfterSwap = false;
      swapAttempts = 0;
      pendingAction = 0;
      nextRetryTick = Integer.MIN_VALUE;
   }
}
