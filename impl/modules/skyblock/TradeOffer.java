package com.notmeower.client.impl.modules.skyblock;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.mixin.AccessorAbstractSignEditScreen;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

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
final class TradeOffer {
   private static final int CLICK_DELAY = 4;
   private static final int TYPE_DELAY = 5;
   private static final int SIGN_TIMEOUT = 60;
   private static final Pattern LIMIT = Pattern.compile("Daily limit:\\s*([\\d.,]+[kmbKMB]?)\\s*/\\s*([\\d.,]+[kmbKMB]?)");
   private TradeOffer.Stage stage = TradeOffer.Stage.IDLE;
   private long amount;
   private int wait;

   boolean busy() {
      return this.stage != TradeOffer.Stage.IDLE;
   }

   void cancel() {
      this.stage = TradeOffer.Stage.IDLE;
   }

   static int coinsSlot(AbstractContainerMenu menu) {
      int own = menu.slots.size() - 36;

      for (int i = 0; i < own; i++) {
         ItemStack stack = menu.getSlot(i).getItem();
         if (!stack.isEmpty() && ItemMatch.plain(stack.getHoverName().getString()).equalsIgnoreCase("Coins transaction")) {
            return i;
         }
      }

      return -1;
   }

   static double limitLeft(ItemStack button) {
      ItemLore lore = (ItemLore)button.get(DataComponents.LORE);
      if (lore == null) {
         return -1.0;
      } else {
         for (Component line : lore.lines()) {
            Matcher m = LIMIT.matcher(ItemMatch.plain(line.getString()));
            if (m.find()) {
               double used = TradeValueModule.amountOf(m.group(1));
               double max = TradeValueModule.amountOf(m.group(2));
               if (max <= 0.0) {
                  return -1.0;
               }

               return Math.max(0.0, max - used);
            }
         }

         return -1.0;
      }
   }

   void start(long amount, boolean inMenu) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() != null && amount > 0L) {
         this.amount = amount;
         minecraft.getConnection().sendChat(ItemMatch.coins(amount));
         if (inMenu) {
            this.stage = TradeOffer.Stage.CLICK;
            this.wait = 4;
         }

         Logger.info("trade offer: amount=" + amount + " inMenu=" + inMenu);
      }
   }

   void tick(Minecraft minecraft) {
      switch (this.stage) {
         case IDLE:
         default:
            break;
         case CLICK:
            this.click(minecraft);
            break;
         case SIGN:
            this.awaitSign(minecraft);
            break;
         case TYPE:
            this.type(minecraft);
      }
   }

   private void click(Minecraft minecraft) {
      if (!(minecraft.screen instanceof AbstractContainerScreen<?> screen && TradeValueModule.isTradeTitle(screen.getTitle().getString()))) {
         this.fail("The trade closed before the coins went in.");
      } else if (--this.wait <= 0) {
         AbstractContainerMenu menu = screen.getMenu();
         int slot = coinsSlot(menu);
         if (slot < 0) {
            this.fail("Couldn't find the coins button in the trade menu.");
         } else if (minecraft.player != null && minecraft.gameMode != null && menu.getCarried().isEmpty()) {
            minecraft.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, minecraft.player);
            this.stage = TradeOffer.Stage.SIGN;
            this.wait = 60;
         } else {
            this.fail("Put down the item you're holding, then try again.");
         }
      }
   }

   private void awaitSign(Minecraft minecraft) {
      if (minecraft.screen instanceof AbstractSignEditScreen sign) {
         if (!isAmountSign(((AccessorAbstractSignEditScreen)sign).ashfall$getMessages())) {
            Logger.info("trade offer: a different sign opened, left alone");
            this.stage = TradeOffer.Stage.IDLE;
         } else {
            this.stage = TradeOffer.Stage.TYPE;
            this.wait = 5;
         }
      } else {
         if (--this.wait <= 0) {
            this.fail("The coins sign didn't open, so nothing was added.");
         }
      }
   }

   private void type(Minecraft minecraft) {
      if (!(minecraft.screen instanceof AbstractSignEditScreen sign)) {
         this.fail("The coins sign closed before the amount went in.");
      } else if (--this.wait <= 0) {
         for (char c : Long.toString(this.amount).toCharArray()) {
            sign.charTyped(new CharacterEvent(c));
         }

         this.stage = TradeOffer.Stage.IDLE;
         sign.onClose();
         Logger.info("trade offer: typed amount=" + this.amount);
      }
   }

   static boolean isAmountSign(String[] lines) {
      if (lines != null && lines.length >= 2 && lines[0].isEmpty()) {
         for (int i = 1; i < lines.length; i++) {
            if (lines[i] != null && lines[i].strip().toLowerCase(Locale.ROOT).contains("enter amount")) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private void fail(String why) {
      this.stage = TradeOffer.Stage.IDLE;
      Chat.warn(why);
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
   private static enum Stage {
      IDLE,
      CLICK,
      SIGN,
      TYPE;
   }
}
