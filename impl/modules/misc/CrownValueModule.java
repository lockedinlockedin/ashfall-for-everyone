package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public class CrownValueModule extends Module {
   private static final int CROWN = 128081;
   private static final Pattern NUMBER = Pattern.compile("([0-9][0-9,]*)");
   private static final float TITLE_SIZE = 10.0F;
   private static final float BODY_SIZE = 9.0F;
   private static final float PAD = 7.0F;
   private static final float MARGIN = 5.0F;
   private static final float ROW_H = 13.0F;

   public CrownValueModule() {
      super("Crown Value", "What your inventory and the open chest/bags are worth", Category.RAVENGUARD, -1);
   }

   public static OptionalInt crownValue(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
         if (lore == null) {
            return OptionalInt.empty();
         } else {
            OptionalInt fallback = OptionalInt.empty();

            for (Component line : lore.lines()) {
               String text = line.getString();
               boolean hasEmoji = text.indexOf(128081) >= 0;
               boolean hasWord = text.contains("Crowns");
               if (hasEmoji || hasWord) {
                  Matcher matcher = NUMBER.matcher(text);
                  if (matcher.find()) {
                     int value;
                     try {
                        value = Integer.parseInt(matcher.group(1).replace(",", ""));
                     } catch (NumberFormatException var11) {
                        continue;
                     }

                     if (hasEmoji) {
                        return OptionalInt.of(value);
                     }

                     if (fallback.isEmpty()) {
                        fallback = OptionalInt.of(value);
                     }
                  }
               }
            }

            return fallback;
         }
      } else {
         return OptionalInt.empty();
      }
   }

   @EventHandler
   public void onRender2D(Render2DEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.screen instanceof AbstractContainerScreen<?> screen) {
         long var17 = 0L;
         long chestTotal = 0L;
         Inventory inventory = player.getInventory();

         for (Slot slot : screen.getMenu().slots) {
            if (slot.hasItem()) {
               OptionalInt value = crownValue(slot.getItem());
               if (!value.isEmpty()) {
                  long contribution = (long)value.getAsInt() * slot.getItem().getCount();
                  if (slot.container == inventory) {
                     var17 += contribution;
                  } else {
                     chestTotal += contribution;
                  }
               }
            }
         }

         String title = "Crown Value";
         String inventoryRow = "Inventory: " + var17 + " Crowns";
         String chestRow = chestTotal > 0L ? "Chest: " + chestTotal + " Crowns" : null;
         float widest = Math.max(SkijaRenderer.textWidth(title, 10.0F), SkijaRenderer.textWidth(inventoryRow, 9.0F));
         if (chestRow != null) {
            widest = Math.max(widest, SkijaRenderer.textWidth(chestRow, 9.0F));
         }

         float boxW = widest + 14.0F;
         float boxH = 14.0F + 13.0F * (chestRow != null ? 3 : 2);
         SkijaRenderer.dropShadow(5.0F, 5.0F, boxW, boxH, 5.0F, 0.0F, 4.0F);
         SkijaRenderer.rect(5.0F, 5.0F, boxW, boxH, -804254446, 4.0F);
         float y = 12.0F;
         SkijaRenderer.text(title, 12.0F, y, 10.0F, Theme.PURPLE_LIGHT);
         y += 13.0F;
         SkijaRenderer.text(inventoryRow, 12.0F, y, 9.0F, Theme.TEXT);
         if (chestRow != null) {
            y += 13.0F;
            SkijaRenderer.text(chestRow, 12.0F, y, 9.0F, Theme.PURPLE_LIGHT);
         }
      }
   }
}
