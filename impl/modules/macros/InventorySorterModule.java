package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.modules.misc.CrownValueModule;
import com.notmeower.client.impl.modules.render.ItemRarityModule;
import com.notmeower.client.impl.utils.InvActions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class InventorySorterModule extends Module {
   private static final int EQUIP_FIRST = 9;
   private static final int EQUIP_LAST = 12;
   private static final int CAP = 120;
   private KeybindSetting sortKey = this.register(new KeybindSetting("Sort Key", -1).describe("The key that sorts the chest you have open."));
   private NumberSetting delay = this.register(
      new NumberSetting("Delay", 120.0, 40.0, 400.0, 10.0, "ms").describe("How long to wait between moving one item and the next.")
   );
   private BooleanSetting includeHotbar = this.register(new BooleanSetting("Include Hotbar", false).describe("Sorts your hotbar along with the rest."));
   private boolean sorting;
   private int sortingMenu;
   private int phase;
   private int swapA;
   private int swapB;
   private int swaps;
   private boolean keyHeld;
   private static final Comparator<ItemStack> ORDER = new Comparator<ItemStack>() {
      public int compare(ItemStack a, ItemStack b) {
         boolean emptyA = a.isEmpty();
         boolean emptyB = b.isEmpty();
         if (!emptyA && !emptyB) {
            int rarity = Integer.compare(InventorySorterModule.rank(b), InventorySorterModule.rank(a));
            if (rarity != 0) {
               return rarity;
            } else {
               int value = Integer.compare(InventorySorterModule.value(b), InventorySorterModule.value(a));
               if (value != 0) {
                  return value;
               } else {
                  int id = InventorySorterModule.itemId(a).compareTo(InventorySorterModule.itemId(b));
                  return id != 0 ? id : Integer.compare(b.getCount(), a.getCount());
               }
            }
         } else {
            return Boolean.compare(emptyA, emptyB);
         }
      }
   };

   public InventorySorterModule() {
      super("Inventory Sorter", "Sorts your inventory by rarity and value", Category.RAVENGUARD, -1);
   }

   @Override
   protected void onDisable() {
      this.sorting = false;
      this.phase = 0;
      this.keyHeld = false;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      AbstractContainerMenu open = minecraft.player != null && minecraft.screen instanceof AbstractContainerScreen<?> containerScreen
         ? containerScreen.getMenu()
         : null;
      if (this.sorting && (open == null || open.containerId != this.sortingMenu)) {
         this.sorting = false;
         this.phase = 0;
         Toasts.info("Inventory Sorter", "Stopped: the menu closed.");
      }

      if (open == null) {
         this.keyHeld = false;
      } else {
         int key = this.sortKey.get();
         boolean down = key >= 32 && GLFW.glfwGetKey(minecraft.getWindow().handle(), key) == 1;
         if (down && !this.keyHeld && !this.sorting) {
            this.sorting = true;
            this.sortingMenu = open.containerId;
            this.phase = 0;
            this.swaps = 0;
            Toasts.info("Inventory Sorter", "Sorting…");
         }

         this.keyHeld = down;
         if (this.sorting && InvActions.ready()) {
            if (this.phase == 1) {
               InvActions.click(open.containerId, this.swapB, 0, ContainerInput.PICKUP);
               InvActions.mark((int)this.delay.get(), 60);
               this.phase = open.getCarried().isEmpty() ? 0 : 2;
            } else if (this.phase == 2) {
               InvActions.click(open.containerId, this.swapA, 0, ContainerInput.PICKUP);
               InvActions.mark((int)this.delay.get(), 60);
               this.phase = 0;
            } else if (open.getCarried().isEmpty()) {
               List<Slot> region = this.region(open, minecraft.player);
               if (region.size() < 2) {
                  this.finish("Nothing to sort");
               } else {
                  List<ItemStack> current = new ArrayList();

                  for (Slot slot : region) {
                     current.add(slot.getItem());
                  }

                  List<ItemStack> desired = new ArrayList(current);
                  desired.sort(ORDER);
                  int from = -1;

                  for (int i = 0; i < current.size(); i++) {
                     if (!sameKey((ItemStack)current.get(i), (ItemStack)desired.get(i))) {
                        from = i;
                        break;
                     }
                  }

                  if (from < 0) {
                     this.finish("Sorted");
                  } else {
                     int to = -1;

                     for (int ix = from + 1; ix < current.size(); ix++) {
                        if (sameKey((ItemStack)current.get(ix), (ItemStack)desired.get(from))) {
                           to = ix;
                           break;
                        }
                     }

                     if (to >= 0 && ++this.swaps <= 120) {
                        this.swapA = ((Slot)region.get(from)).index;
                        this.swapB = ((Slot)region.get(to)).index;
                        InvActions.click(open.containerId, this.swapA, 0, ContainerInput.PICKUP);
                        InvActions.mark((int)this.delay.get(), 60);
                        this.phase = 1;
                     } else {
                        this.finish("Sorted");
                     }
                  }
               }
            }
         }
      }
   }

   private void finish(String message) {
      this.sorting = false;
      this.phase = 0;
      Toasts.success("Inventory Sorter", message);
   }

   private List<Slot> region(AbstractContainerMenu menu, Player player) {
      Container inventory = player.getInventory();
      int lowest = this.includeHotbar.get() ? 0 : 13;
      List<Slot> region = new ArrayList();

      for (Slot slot : menu.slots) {
         if (slot.container == inventory) {
            int containerSlot = slot.getContainerSlot();
            if (containerSlot < 36
               && (containerSlot < 9 || containerSlot > 12)
               && containerSlot >= lowest
               && (SlotLockModule.I == null || !SlotLockModule.I.isLocked(containerSlot))) {
               region.add(slot);
            }
         }
      }

      region.sort(Comparator.comparingInt(Slot::getContainerSlot));
      return region;
   }

   private static boolean sameKey(ItemStack a, ItemStack b) {
      return !a.isEmpty() && !b.isEmpty()
         ? rank(a) == rank(b) && value(a) == value(b) && a.getCount() == b.getCount() && itemId(a).equals(itemId(b))
         : a.isEmpty() && b.isEmpty();
   }

   private static int rank(ItemStack stack) {
      String rarity = ItemRarityModule.rarityOf(stack);
      if (rarity == null) {
         return 0;
      } else {
         return switch (rarity) {
            case "mythic" -> 6;
            case "legendary" -> 5;
            case "epic" -> 4;
            case "rare" -> 3;
            case "uncommon" -> 2;
            default -> 1;
         };
      }
   }

   private static int value(ItemStack stack) {
      return CrownValueModule.crownValue(stack).orElse(0);
   }

   private static String itemId(ItemStack stack) {
      return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
   }
}
