package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.modules.misc.CrownValueModule;
import com.notmeower.client.impl.utils.HealItems;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class ChestStealerModule extends Module {
   private static final int MAX_HEALS = 3;
   private static final int CLOSE_AFTER_IDLE_TICKS = 2;
   private static final int EQUIP_FIRST = 9;
   private static final int EQUIP_LAST = 12;
   private static final int MAIN_INV_SLOTS = 36;
   private NumberSetting minValue = this.register(new NumberSetting("Min Crowns", 0.0, 0.0, 100.0, 1.0).describe("Ignores anything worth less than this."));
   private BooleanSetting myClassOnly = this.register(new BooleanSetting("My Class Only", false).describe("Only takes items your own class can use."));
   private NumberSetting delay = this.register(
      new NumberSetting("Delay", 150.0, 60.0, 600.0, 10.0, "ms").describe("How long to wait between taking one item and the next.")
   );
   private BooleanSetting alwaysHeals = this.register(new BooleanSetting("Always Take Heals", true).describe("Takes healing items whatever they are worth."));
   private BooleanSetting upgrade = this.register(
      new BooleanSetting("Upgrade When Full", true).describe("With a full bag, swaps out your worst item when something better shows up.")
   );
   private NumberSetting weaponSlot = this.register(
      new NumberSetting("Main Weapon Slot", 1.0, 1.0, 9.0, 1.0).describe("The hotbar slot your weapon is in, so it never gets treated as junk.")
   );
   private BooleanSetting twoWeapons = this.register(
      new BooleanSetting("Two Weapons", false).describe("Turn on if you carry a second weapon, in the slot below.")
   );
   private NumberSetting weaponSlot2 = this.register(
      new NumberSetting("2nd Weapon Slot", 2.0, 1.0, 9.0, 1.0).describe("Which hotbar slot that second weapon lives in.")
   );
   private NumberSetting strongholdValue = this.register(
      new NumberSetting("Stronghold Key Value", 100.0, 0.0, 500.0, 10.0).describe("What a stronghold key is worth to you, for deciding whether to take one.")
   );
   private BooleanSetting autoClose = this.register(new BooleanSetting("Auto Close", true).describe("Closes the chest once it has finished emptying it."));
   private BooleanSetting testMode = this.register(
      new BooleanSetting("Test Mode", false).describe("Says in chat what it would take next, without taking, moving or closing anything.")
   );
   private int lastContainerId = Integer.MIN_VALUE;
   private final Set<Integer> reported = new HashSet();
   private boolean acted;
   private boolean eligible;
   private int idleTicks;

   public ChestStealerModule() {
      super("Chest Stealer", "Empties an open chest into your inventory", Category.RAVENGUARD, -1);
   }

   @Override
   protected void onDisable() {
      this.lastContainerId = Integer.MIN_VALUE;
      this.idleTicks = 0;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.screen instanceof AbstractContainerScreen<?> screen) {
         this.acted = false;
         this.eligible = false;
         this.steal(screen);
         if (this.autoClose.get() && !this.testMode.get() && this.eligible && !this.acted) {
            if (++this.idleTicks >= 2) {
               this.idleTicks = 0;
               if (minecraft.player != null) {
                  minecraft.player.closeContainer();
               }
            }
         } else {
            this.idleTicks = 0;
         }
      } else {
         this.idleTicks = 0;
      }
   }

   private void steal(AbstractContainerScreen<?> screen) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null) {
         AbstractContainerMenu menu = screen.getMenu();
         String title = screen.getTitle().getString();
         boolean test = this.testMode.get();
         InvActions.onContainer(menu.containerId, title);
         if (test || InvActions.isLootContainer(title) && !InvActions.isExcluded(menu.containerId) && !LocationUtils.inTown()) {
            if (menu.containerId != this.lastContainerId) {
               this.lastContainerId = menu.containerId;
               this.reported.clear();
               InvActions.mark(250, 220);
            } else if (menu.getCarried().isEmpty() && InvActions.ready()) {
               Container inventory = player.getInventory();
               Container chest = largestContainer(menu, inventory);
               if (chest != null) {
                  this.eligible = true;
                  int min = (int)this.minValue.get();
                  boolean canUpgrade = this.upgrade.get();
                  int healCount = healsHeld(inventory);
                  String myClass = this.myClassOnly.get() ? ItemTags.playerClass() : null;
                  if (this.alwaysHeals.get()) {
                     Slot bestChestHeal = null;
                     int bestHealHp = -1;

                     for (Slot slot : menu.slots) {
                        if (slot.container == chest && slot.hasItem() && HealItems.isHeal(slot.getItem())) {
                           int hp = HealItems.healPower(slot.getItem());
                           if (hp > bestHealHp) {
                              bestHealHp = hp;
                              bestChestHeal = slot;
                           }
                        }
                     }

                     if (bestChestHeal != null) {
                        if (healCount < 3) {
                           if (InvActions.canAccept(menu, inventory, 36, bestChestHeal.getItem())) {
                              this.click(menu, bestChestHeal);
                              return;
                           }

                           if (canUpgrade) {
                              Slot cheapest = this.cheapestSwappable(menu, inventory);
                              if (cheapest != null && InvActions.canAccept(menu, chest, Integer.MAX_VALUE, cheapest.getItem())) {
                                 this.click(menu, cheapest);
                                 return;
                              }
                           }
                        } else if (canUpgrade) {
                           Slot weakestHeal = null;
                           int worstHp = Integer.MAX_VALUE;

                           for (Slot slotx : menu.slots) {
                              if (isMainInvSlot(slotx, inventory) && HealItems.isHeal(slotx.getItem())) {
                                 int hp = HealItems.healPower(slotx.getItem());
                                 if (hp < worstHp) {
                                    worstHp = hp;
                                    weakestHeal = slotx;
                                 }
                              }
                           }

                           if (weakestHeal != null && bestHealHp > worstHp && InvActions.canAccept(menu, chest, Integer.MAX_VALUE, weakestHeal.getItem())) {
                              this.click(menu, weakestHeal);
                              return;
                           }
                        }
                     }
                  }

                  Slot bestChest = null;
                  int bestChestValue = Integer.MIN_VALUE;

                  for (Slot slotxx : menu.slots) {
                     if (slotxx.container == chest
                        && slotxx.hasItem()
                        && !HealItems.isHeal(slotxx.getItem())
                        && (!this.myClassOnly.get() || forMe(slotxx.getItem(), myClass))) {
                        OptionalInt value = this.value(slotxx.getItem());
                        if (!value.isEmpty() && value.getAsInt() >= min && value.getAsInt() > bestChestValue) {
                           bestChestValue = value.getAsInt();
                           bestChest = slotxx;
                        }
                     }
                  }

                  if (bestChest != null) {
                     if (InvActions.canAccept(menu, inventory, 36, bestChest.getItem())) {
                        this.click(menu, bestChest);
                     } else {
                        if (canUpgrade) {
                           Slot cheapest = this.cheapestSwappable(menu, inventory);
                           if (cheapest != null
                              && bestChestValue > this.value(cheapest.getItem()).orElse(Integer.MAX_VALUE)
                              && InvActions.canAccept(menu, chest, Integer.MAX_VALUE, cheapest.getItem())) {
                              this.click(menu, cheapest);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private Slot cheapestSwappable(AbstractContainerMenu menu, Container inventory) {
      Slot cheapest = null;
      int cheapestValue = Integer.MAX_VALUE;

      for (Slot slot : menu.slots) {
         if (this.canEject(slot, inventory)) {
            OptionalInt value = this.value(slot.getItem());
            if (!value.isEmpty() && value.getAsInt() < cheapestValue) {
               cheapestValue = value.getAsInt();
               cheapest = slot;
            }
         }
      }

      return cheapest;
   }

   private boolean canEject(Slot slot, Container inventory) {
      if (slot.container == inventory && slot.getContainerSlot() < 36 && slot.hasItem()) {
         int containerSlot = slot.getContainerSlot();
         if (SlotLockModule.I != null && SlotLockModule.I.isLocked(containerSlot)) {
            return false;
         } else if (containerSlot >= 9 && containerSlot <= 12) {
            return false;
         } else {
            return containerSlot != (int)this.weaponSlot.get() - 1 && (!this.twoWeapons.get() || containerSlot != (int)this.weaponSlot2.get() - 1)
               ? !HealItems.isHeal(slot.getItem())
               : false;
         }
      } else {
         return false;
      }
   }

   private static boolean isMainInvSlot(Slot slot, Container inventory) {
      return slot.container == inventory && slot.getContainerSlot() < 36 && slot.hasItem();
   }

   private OptionalInt value(ItemStack stack) {
      return stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains("stronghold key")
         ? OptionalInt.of((int)this.strongholdValue.get())
         : CrownValueModule.crownValue(stack);
   }

   private static boolean forMe(ItemStack stack, String myClass) {
      return ItemTags.greyed(stack) ? false : myClass == null || ItemTags.usableBy(stack, myClass);
   }

   private void click(AbstractContainerMenu menu, Slot slot) {
      if (this.testMode.get()) {
         if (this.reported.add(slot.index)) {
            String name = slot.getItem().getHoverName().getString();
            Chat.send("Chest Stealer would " + (slot.container instanceof Inventory ? "put back " : "take ") + name + ".");
         }
      } else {
         this.acted = true;
         InvActions.click(menu.containerId, slot.index, 0, ContainerInput.QUICK_MOVE);
         InvActions.mark((int)this.delay.get(), 80);
      }
   }

   private static int healsHeld(Container inventory) {
      int count = 0;

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (HealItems.isHeal(stack)) {
            count += stack.getCount();
         }
      }

      return count;
   }

   private static Container largestContainer(AbstractContainerMenu menu, Container inventory) {
      Map<Container, Integer> counts = new HashMap();

      for (Slot slot : menu.slots) {
         if (slot.container != inventory) {
            counts.merge(slot.container, 1, Integer::sum);
         }
      }

      Container best = null;
      int bestCount = 0;

      for (Map$Entry<Container, Integer> entry : counts.entrySet()) {
         if (entry.getValue() > bestCount) {
            bestCount = entry.getValue();
            best = entry.getKey();
         }
      }

      return best;
   }
}
