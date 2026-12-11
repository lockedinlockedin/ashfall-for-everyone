package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.modules.macros.AutoChestModule.1;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.InventoryManager;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.IronBarsBlock;

public class AutoChestModule extends Module {
   public static AutoChestModule I;
   private static final int MAIN_INV_SLOTS = 36;
   private static final int CLOSE_AFTER_IDLE_TICKS = 2;
   private static final long FLASH_MS = 300L;
   private final NumberSetting delay = this.register(
      new NumberSetting("Delay", 150.0, 50.0, 600.0, 10.0, "ms").describe("How long to wait between taking one item and the next.")
   );
   private final BooleanSetting autoClose = this.register(
      new BooleanSetting("Auto Close", true).describe("Closes the chest once there is nothing left to take.")
   );
   private final BooleanSetting onlyUpgrades = this.register(
      new BooleanSetting("Only Upgrades", true).describe("Leaves weapons and armour behind unless they beat what you already carry.")
   );
   private final StringSetting blacklist = this.register(new StringSetting("Never Take", "").describe("Comma separated names it always leaves in the chest."));
   private final HeaderSetting checks = this.register(new HeaderSetting("Checks", false).describe("How sure it has to be that the window really is a chest."));
   private final ModeSetting guiCheck = this.register(
      new ModeSetting("Gui Check", "Smart", "None", "Smart", "Strict")
         .describe("Smart leaves windows that are mostly buttons alone. Strict also wants a name it knows.")
   );
   private final StringSetting titles = this.register(
      new StringSetting("Titles", "chest,cofre,coffre,truhe,kiste").describe("Comma separated window names that count as a chest. Strict only.")
   );
   private final BooleanSetting skipMenuItems = this.register(
      new BooleanSetting("Skip Buttons", true).describe("Never takes an item that reads like a button rather than loot.")
   );
   private final StringSetting menuWords = this.register(
      new StringSetting(
            "Button Words",
            "click,right click,shop,lobby,hub,teleport,exit,play,back,close,next page,previous page,selector,profile,settings,cosmetics,gadget,emote,friends,recipe book"
         )
         .describe("Words that give a button away. An item named with one of these is treated as a button.")
   );
   private int idleTicks;
   private final Map<Integer, Long> flashes = new HashMap();
   private final Map<EquipmentSlot, Double> heldScores = new EnumMap(EquipmentSlot.class);
   private final AutoChestModule.Phrases blacklistWords = new AutoChestModule.Phrases();
   private final AutoChestModule.Phrases buttonWords = new AutoChestModule.Phrases();
   private final AutoChestModule.Phrases titleWords = new AutoChestModule.Phrases();

   public AutoChestModule() {
      super("Auto Chest", "Takes the loot out of a chest you open", Category.MACROS, -1);
      this.guiCheck.revealedBy(this.checks);
      this.titles.revealedBy(this.checks);
      this.skipMenuItems.revealedBy(this.checks);
      this.menuWords.revealedBy(this.checks);
      I = this;
   }

   @Override
   protected void onDisable() {
      this.idleTicks = 0;
      this.flashes.clear();
      this.heldScores.clear();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      this.expireFlashes();
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      boolean minionChest = MinionMakerModule.atChest();
      if (player != null && !minionChest && minecraft.screen instanceof ContainerScreen screen) {
         ChestMenu menu = (ChestMenu)screen.getMenu();
         InvActions.onContainer(menu.containerId, screen.getTitle().getString());
         if (InvActions.isExcluded(menu.containerId) || !this.isRealChest(screen, menu)) {
            this.idleTicks = 0;
         } else if (!menu.getCarried().isEmpty()) {
            this.idleTicks = 0;
         } else {
            Container chest = menu.getContainer();
            Container inventory = player.getInventory();
            this.heldScores.clear();
            Slot target = null;

            for (Slot slot : menu.slots) {
               if (slot.container == chest && slot.hasItem()) {
                  ItemStack stack = slot.getItem();
                  if (this.worthTaking(stack, inventory) && InvActions.canAccept(menu, inventory, 36, stack)) {
                     target = slot;
                     break;
                  }
               }
            }

            if (target != null) {
               this.idleTicks = 0;
               if (InvActions.ready()) {
                  InvActions.click(menu.containerId, target.index, 0, ContainerInput.QUICK_MOVE);
                  InvActions.mark((int)this.delay.get(), 80);
                  this.flashes.put(target.index, System.currentTimeMillis());
               }
            } else if (!this.autoClose.get()) {
               this.idleTicks = 0;
            } else if (InventoryManager.queued() > 0) {
               this.idleTicks = 0;
            } else if (++this.idleTicks >= 2) {
               this.idleTicks = 0;
               player.closeContainer();
            }
         }
      } else {
         this.idleTicks = 0;
         this.flashes.clear();
      }
   }

   private boolean worthTaking(ItemStack stack, Container inventory) {
      String name = stack.getHoverName().getString();
      if (matches(name, this.blacklistWords.of(this.blacklist.get()))) {
         return false;
      } else if (this.skipMenuItems.get() && this.isMenuItem(stack, name)) {
         return false;
      } else if (!this.onlyUpgrades.get()) {
         return true;
      } else {
         EquipmentSlot kind = gearKind(stack);
         return kind == null ? true : gearScore(stack, kind) > (Double)this.heldScores.computeIfAbsent(kind, slot -> bestHeld(inventory, slot));
      }
   }

   private boolean isRealChest(ContainerScreen screen, ChestMenu menu) {
      String mode = this.guiCheck.get();
      if (mode.equals("None")) {
         return true;
      } else {
         return mode.equals("Strict") && !matches(screen.getTitle().getString(), this.titleWords.of(this.titles.get())) ? false : !this.looksLikeMenu(menu);
      }
   }

   private boolean looksLikeMenu(ChestMenu menu) {
      Container chest = menu.getContainer();
      int filled = 0;
      int buttons = 0;

      for (Slot slot : menu.slots) {
         if (slot.container == chest && slot.hasItem()) {
            filled++;
            ItemStack stack = slot.getItem();
            if (this.isMenuItem(stack, stack.getHoverName().getString())) {
               buttons++;
            }
         }
      }

      return filled > 0 && buttons * 2 >= filled;
   }

   private boolean isMenuItem(ItemStack stack, String name) {
      return stack.getItem() instanceof BlockItem block && block.getBlock() instanceof IronBarsBlock
         ? true
         : matches(name, this.buttonWords.of(this.menuWords.get()));
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static EquipmentSlot gearKind(ItemStack stack) {
      Equippable equippable = (Equippable)stack.get(DataComponents.EQUIPPABLE);
      if (equippable != null) {
         EquipmentSlot slot = equippable.slot();

         return switch (1.$SwitchMap$net$minecraft$world$entity$EquipmentSlot[slot.ordinal()]) {
            case 1, 2, 3, 4 -> slot;
            default -> null;
         };
      } else {
         return gearScore(stack, EquipmentSlot.MAINHAND) > 0.0 ? EquipmentSlot.MAINHAND : null;
      }
   }

   private static double gearScore(ItemStack stack, EquipmentSlot kind) {
      ItemAttributeModifiers modifiers = (ItemAttributeModifiers)stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
      if (modifiers.modifiers().isEmpty()) {
         return 0.0;
      } else {
         return kind == EquipmentSlot.MAINHAND
            ? modifiers.compute(Attributes.ATTACK_DAMAGE, 0.0, EquipmentSlot.MAINHAND)
            : modifiers.compute(Attributes.ARMOR, 0.0, kind) + modifiers.compute(Attributes.ARMOR_TOUGHNESS, 0.0, kind);
      }
   }

   private static double bestHeld(Container inventory, EquipmentSlot kind) {
      double best = 0.0;

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && gearKind(stack) == kind) {
            best = Math.max(best, gearScore(stack, kind));
         }
      }

      return best;
   }

   public void paintSlot(GuiGraphicsExtractor graphics, Slot slot) {
      if (this.isEnabled() && !this.flashes.isEmpty()) {
         Long clickedAt = (Long)this.flashes.get(slot.index);
         if (clickedAt != null) {
            float age = (float)(System.currentTimeMillis() - clickedAt) / 300.0F;
            if (!(age >= 1.0F)) {
               int alpha = (int)(255.0F * (1.0F - age) * (1.0F - age));
               graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, alpha << 24 | 13421772);
            }
         }
      }
   }

   private void expireFlashes() {
      if (!this.flashes.isEmpty()) {
         long now = System.currentTimeMillis();
         Iterator<Long> ages = this.flashes.values().iterator();

         while (ages.hasNext()) {
            if (now - (Long)ages.next() >= 300L) {
               ages.remove();
            }
         }
      }
   }

   private static boolean matches(String name, List<String> phrases) {
      if (phrases.isEmpty()) {
         return false;
      } else {
         String lower = name.toLowerCase(Locale.ROOT);

         for (String phrase : phrases) {
            if (lower.contains(phrase)) {
               return true;
            }
         }

         return false;
      }
   }

   private static final class Phrases {
      private String raw;
      private List<String> parts = List.of();

      List<String> of(String value) {
         if (value.equals(this.raw)) {
            return this.parts;
         } else {
            this.raw = value;
            List<String> parsed = new ArrayList();

            for (String part : value.split(",")) {
               String trimmed = part.trim().toLowerCase(Locale.ROOT);
               if (!trimmed.isEmpty()) {
                  parsed.add(trimmed);
               }
            }

            this.parts = List.copyOf(parsed);
            return this.parts;
         }
      }
   }
}
