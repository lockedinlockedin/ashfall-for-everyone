package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.impl.utils.ItemTags;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.criterion.BlockPredicate.Builder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Unit;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.TooltipDisplay;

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
public final class PracticeItems {
   public static final String DUNGEONBREAKER = "DUNGEONBREAKER";
   public static final String AOTV = "ASPECT_OF_THE_VOID";
   public static final String SUPERBOOM = "SUPERBOOM_TNT";
   public static final String HYPERION = "HYPERION";
   public static final String SPIRIT_SCEPTRE = "BAT_WAND";
   public static final String JUJU = "JUJU_SHORTBOW";
   public static final String TERMINATOR = "TERMINATOR";
   public static final String BONZO = "BONZO_STAFF";
   public static final String JERRY = "JERRY_STAFF";
   private static final String CHARGE = "↗";
   private static final float BREAKER_SPEED = 1000000.0F;

   private PracticeItems() {
   }

   public static List<ItemStack> all(int breakerCharges, int breakerMax) {
      return List.of(
         dungeonbreaker(breakerCharges, breakerMax),
         named(
            Items.DIAMOND_SHOVEL,
            "Aspect of the Void",
            ChatFormatting.DARK_PURPLE,
            "ASPECT_OF_THE_VOID",
            1,
            "Right-click to teleport ahead.",
            "Sneak and right-click to etherwarp."
         ),
         superboom(),
         named(Items.ENDER_PEARL, "Ender Pearl", ChatFormatting.WHITE, "ENDER_PEARL", 16),
         named(Items.IRON_SWORD, "Hyperion", ChatFormatting.GOLD, "HYPERION", 1, "Right-click to teleport ahead and hit everything around you."),
         named(Items.RED_TULIP, "Spirit Sceptre", ChatFormatting.GOLD, "BAT_WAND", 1, "Right-click to fire a bat that bursts where it hits."),
         named(Items.BOW, "Juju Shortbow", ChatFormatting.DARK_PURPLE, "JUJU_SHORTBOW", 1, "Shot Cooldown: 0.5s", "Right-click to shoot instantly."),
         named(Items.BOW, "Terminator", ChatFormatting.GOLD, "TERMINATOR", 1, "Right-click to shoot three arrows instantly."),
         named(
            Items.BLAZE_ROD,
            "Bonzo's Staff",
            ChatFormatting.BLUE,
            "BONZO_STAFF",
            1,
            "Right-click to shoot a charge that throws you",
            "back when it bursts near you."
         ),
         named(
            Items.GOLDEN_HORSE_ARMOR,
            "Jerry-chine Gun",
            ChatFormatting.DARK_PURPLE,
            "JERRY_STAFF",
            1,
            "Right-click to fire a Jerry that throws you",
            "up when it bursts near you."
         )
      );
   }

   public static boolean is(ItemStack stack, String id) {
      return id.equals(ItemTags.skyblockId(stack));
   }

   public static ItemStack dungeonbreaker(int charges, int max) {
      ItemStack stack = named(Items.DIAMOND_PICKAXE, "Dungeonbreaker", ChatFormatting.RED, "DUNGEONBREAKER", 1);
      stack.set(DataComponents.LORE, new ItemLore(breakerLore(charges, max)));
      stack.set(DataComponents.CAN_BREAK, new AdventureModePredicate(List.of(Builder.block().build())));
      stack.set(DataComponents.TOOL, new Tool(List.of(), 1000000.0F, 0, true));
      stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
      return hideMechanics(stack);
   }

   static ItemStack superboom() {
      ItemStack stack = named(Items.TNT, "Superboom TNT", ChatFormatting.BLUE, "SUPERBOOM_TNT", 64, "Hit a weak wall or crypt to blow it open.");
      stack.set(DataComponents.CAN_BREAK, new AdventureModePredicate(List.of(Builder.block().build())));
      return hideMechanics(stack);
   }

   private static ItemStack hideMechanics(ItemStack stack) {
      LinkedHashSet<DataComponentType<?>> hidden = new LinkedHashSet(
         List.of(DataComponents.CAN_BREAK, DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.UNBREAKABLE)
      );
      stack.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, hidden));
      return stack;
   }

   static List<Component> breakerLore(int charges, int max) {
      List<Component> lore = new ArrayList();
      lore.add(line("Speed: ", ChatFormatting.GRAY).append(text("+20", ChatFormatting.GREEN)));
      lore.add(Component.empty());
      lore.add(line("Ability: Dungeon Breaker ", ChatFormatting.GOLD).append(text("DIG", ChatFormatting.YELLOW).withStyle(ChatFormatting.BOLD)));
      lore.add(
         line("While in ", ChatFormatting.GRAY)
            .append(text("The Catacombs", ChatFormatting.RED))
            .append(text(", consume ", ChatFormatting.GRAY))
            .append(text("1↗", ChatFormatting.YELLOW))
      );
      lore.add(line("charge to break a block. ", ChatFormatting.GRAY).append(text("20", ChatFormatting.GREEN)).append(text(" blocks can", ChatFormatting.GRAY)));
      lore.add(line("be broken at a time, and re-appear after", ChatFormatting.GRAY));
      lore.add(
         line("10s", ChatFormatting.GREEN)
            .append(text(". ", ChatFormatting.GRAY))
            .append(text("2↗", ChatFormatting.YELLOW))
            .append(text(" charges are regenerated each", ChatFormatting.GRAY))
      );
      lore.add(line("second.", ChatFormatting.GRAY));
      lore.add(Component.empty());
      lore.add(line("Charges: ", ChatFormatting.GRAY).append(text(charges + "/" + max + "↗", ChatFormatting.YELLOW)));
      lore.add(Component.empty());
      lore.add(line("SPECIAL DUNGEON PICKAXE", ChatFormatting.RED).withStyle(ChatFormatting.BOLD));
      return lore;
   }

   private static ItemStack named(Item item, String name, ChatFormatting colour, String id, int count, String... lore) {
      ItemStack stack = new ItemStack(item, count);
      stack.set(DataComponents.CUSTOM_NAME, text(name, colour));
      CompoundTag data = new CompoundTag();
      data.putString("id", id);
      stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
      if (lore.length > 0) {
         List<Component> lines = new ArrayList();

         for (String line : lore) {
            lines.add(line(line, ChatFormatting.GRAY));
         }

         stack.set(DataComponents.LORE, new ItemLore(lines));
      }

      return stack;
   }

   private static MutableComponent text(String text, ChatFormatting colour) {
      return Component.literal(text).setStyle(Style.EMPTY.withItalic(false).applyFormat(colour));
   }

   private static MutableComponent line(String text, ChatFormatting colour) {
      return text(text, colour);
   }

   static SimpleMenuProvider menu(int breakerCharges, int breakerMax) {
      return new SimpleMenuProvider(
         (id, inventory, player) -> new PracticeItems.ItemsMenu(id, inventory, breakerCharges, breakerMax), Component.literal("Dungeon Items")
      );
   }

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
   private static final class ItemsMenu extends ChestMenu {
      private final int size = this.getContainer().getContainerSize();

      ItemsMenu(int id, Inventory inventory, int breakerCharges, int breakerMax) {
         super(MenuType.GENERIC_9x2, id, inventory, filled(breakerCharges, breakerMax), 2);
      }

      private static SimpleContainer filled(int breakerCharges, int breakerMax) {
         List<ItemStack> items = PracticeItems.all(breakerCharges, breakerMax);
         SimpleContainer container = new SimpleContainer(18);

         for (int i = 0; i < items.size() && i < 18; i++) {
            container.setItem(i, (ItemStack)items.get(i));
         }

         return container;
      }

      public void clicked(int slot, int button, ContainerInput input, Player player) {
         if (slot >= 0 && slot < this.size) {
            ItemStack item = this.getContainer().getItem(slot);
            if (!item.isEmpty()) {
               player.getInventory().add(item.copy());
            }

            this.sendAllDataToRemote();
         } else {
            super.clicked(slot, button, input, player);
            this.sendAllDataToRemote();
         }
      }

      public ItemStack quickMoveStack(Player player, int slot) {
         return ItemStack.EMPTY;
      }
   }
}
