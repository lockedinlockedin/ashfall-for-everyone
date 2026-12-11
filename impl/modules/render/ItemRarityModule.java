package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class ItemRarityModule extends Module {
   public static ItemRarityModule I;
   private static final int COMMON = 11580604;
   private static final int UNCOMMON = 3189813;
   private static final int RARE = 3047907;
   private static final int EPIC = 11815651;
   private static final int LEGENDARY = 16757308;
   private static final int MYTHIC = 16730848;
   private static final int DIVINE = 4907235;
   private static final int OTHER = 10135218;
   private NumberSetting opacity = this.register(new NumberSetting("Opacity", 75.0, 0.0, 100.0, 5.0, "%").describe("How strong the colour on each slot is."));
   private NumberSetting thickness = this.register(
      new NumberSetting("Thickness", 1.5, 0.5, 3.0, 0.5, "px").describe("How thick the outline round a hotbar slot is.")
   );
   private BooleanSetting highlightCommon = this.register(new BooleanSetting("Highlight Common", true).describe("Also colours common items."));
   private BooleanSetting containers = this.register(new BooleanSetting("Containers", true).describe("Colours slots in chests and other menus."));
   private BooleanSetting hotbar = this.register(new BooleanSetting("Hotbar", true).describe("Colours your hotbar slots."));
   private static final double FILL_STRENGTH = 0.5;

   public ItemRarityModule() {
      super("Item Rarity", "Colors each slot by rarity", Category.RAVENGUARD, -1);
      I = this;
   }

   public static String rarityOf(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         Identifier style = (Identifier)stack.get(DataComponents.TOOLTIP_STYLE);
         return style != null ? style.getPath().toLowerCase(Locale.ROOT) : null;
      } else {
         return null;
      }
   }

   public static Integer colourOf(ItemStack stack) {
      String rarity = rarityOf(stack);
      return rarity == null ? null : colourOf(rarity);
   }

   public static int colourOf(String rarity) {
      return switch (rarity) {
         case "common" -> 11580604;
         case "uncommon" -> 3189813;
         case "rare" -> 3047907;
         case "epic" -> 11815651;
         case "legendary" -> 16757308;
         case "mythic" -> 16730848;
         case "divine" -> 4907235;
         default -> 10135218;
      };
   }

   public static Integer nameColourOf(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         Integer styled = styledColour(stack.getHoverName());
         if (styled != null) {
            return styled;
         } else {
            Integer legacy = legacyColour(stack.getHoverName().getString());
            return legacy != null ? legacy : colourOf(stack);
         }
      } else {
         return null;
      }
   }

   private static Integer styledColour(Component component) {
      TextColor colour = component.getStyle().getColor();
      if (colour != null) {
         return colour.getValue() & 16777215;
      } else {
         for (Component child : component.getSiblings()) {
            Integer found = styledColour(child);
            if (found != null) {
               return found;
            }
         }

         return null;
      }
   }

   private static Integer legacyColour(String name) {
      for (int marker = name.indexOf(167); marker >= 0 && marker + 1 < name.length(); marker = name.indexOf(167, marker + 1)) {
         ChatFormatting code = ChatFormatting.getByCode(name.charAt(marker + 1));
         if (code != null && code.getColor() != null) {
            return code.getColor();
         }
      }

      return null;
   }

   private Integer colorFor(ItemStack stack) {
      Integer colour = colourOf(stack);
      return colour != null && colour == 11580604 && !this.highlightCommon.get() ? null : colour;
   }

   public void paintSlot(GuiGraphicsExtractor graphics, Slot slot) {
      if (this.isEnabled() && this.containers.get() && slot.hasItem()) {
         Integer rgb = this.colorFor(slot.getItem());
         if (rgb != null) {
            int alpha = (int)(this.opacity.get() / 100.0 * 255.0 * 0.5);
            if (alpha > 0) {
               graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, alpha << 24 | rgb);
            }
         }
      }
   }

   @EventHandler
   private void onRender2D(Render2DEvent event) {
      int alpha = (int)(this.opacity.get() / 100.0 * 255.0);
      if (alpha > 0) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer player = minecraft.player;
         if (player != null && !minecraft.options.hideGui) {
            float stroke = (float)this.thickness.get();
            if (this.hotbar.get() && minecraft.screen == null) {
               float[] bar = HotbarModule.barLayout(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
               float scale = bar[2];
               Inventory inventory = player.getInventory();

               for (int i = 0; i < 9; i++) {
                  ItemStack stack = inventory.getItem(i);
                  if (!stack.isEmpty()) {
                     Integer rgb = this.colorFor(stack);
                     if (rgb != null) {
                        SkijaRenderer.hollowRect(
                           bar[0] + (1.5F + i * 20.0F) * scale, bar[1] + 1.5F * scale, 19.0F * scale, 19.0F * scale, stroke, alpha << 24 | rgb, 3.0F * scale
                        );
                     }
                  }
               }
            }
         }
      }
   }
}
