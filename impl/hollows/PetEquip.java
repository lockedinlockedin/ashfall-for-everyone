package com.notmeower.client.impl.hollows;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.hollows.PetEquip.Step;
import com.notmeower.client.impl.utils.Pets;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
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
public final class PetEquip {
   private static final long CLICK_MS = 300L;
   private static final long CLOSE_MS = 800L;
   private static final long TIMEOUT_MS = 20000L;
   private static Step step;
   private static String pet;
   private static Runnable then;
   private static long since;
   private static long nextAction;
   private static boolean asked;
   private static int bestLevel;
   private static int bestPage;
   private static int counted;

   private PetEquip() {
   }

   public static boolean running() {
      return step != null;
   }

   public static void start(String name, Runnable after) {
      pet = name.toLowerCase(Locale.ROOT);
      then = after;
      step = Step.OPEN;
      since = System.currentTimeMillis();
      nextAction = 0L;
      asked = false;
      bestLevel = -1;
      bestPage = -1;
      counted = 1;
      Logger.info("pet equip: looking for the highest level " + pet);
   }

   public static void stop() {
      step = null;
      then = null;
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void tick() {
      if (step != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player == null) {
            stop();
         } else {
            long now = System.currentTimeMillis();
            if (now - since > 20000L) {
               Logger.warn("pet equip: gave up on " + pet + " after 20s, menu=\"" + Pets.title() + "\"");
               Chat.warn("Nucleus: couldn't equip your " + shown() + " pet.");
               if (Pets.open()) {
                  Pets.close(minecraft);
               }

               end();
            } else if (now >= nextAction) {
               if (!Pets.open()) {
                  if (step == Step.CLICKED) {
                     end();
                  } else {
                     if (!asked) {
                        asked = true;
                        if (!Pets.send(minecraft)) {
                           end();
                        }
                     }
                  }
               } else {
                  int[] read = Pets.page();
                  int page = read == null ? counted : read[0];
                  switch (step.ordinal()) {
                     case 0:
                     case 1:
                        if (page > 1 && Pets.hasPreviousPage()) {
                           step = Step.REWIND;
                           click(Pets.previousPageSlot(), now);
                           counted = Math.max(1, counted - 1);
                           return;
                        }

                        counted = 1;
                        step = Step.SCAN;
                        break;
                     case 2:
                        int[] bestx = Pets.bestOnPage(pet);
                        if (bestx != null && bestx[1] > bestLevel) {
                           bestLevel = bestx[1];
                           bestPage = page;
                        }

                        if (Pets.hasNextPage()) {
                           click(Pets.nextPageSlot(), now);
                           counted++;
                           return;
                        }

                        if (bestLevel < 0) {
                           Logger.warn("pet equip: no " + pet + " pet on any page, ended on page " + page);
                           Chat.warn("Nucleus: no " + shown() + " pet found in your pets menu.");
                           Pets.close(minecraft);
                           end();
                           return;
                        }

                        step = Step.SEEK;
                        break;
                     case 3:
                        if (page > bestPage && Pets.hasPreviousPage()) {
                           click(Pets.previousPageSlot(), now);
                           counted--;
                           return;
                        }

                        if (page < bestPage && Pets.hasNextPage()) {
                           click(Pets.nextPageSlot(), now);
                           counted++;
                           return;
                        }

                        int[] best = Pets.bestOnPage(pet);
                        if (best == null) {
                           Logger.warn("pet equip: the " + pet + " pet was not on page " + page + " on the way back");
                           Pets.close(minecraft);
                           end();
                           return;
                        }

                        ItemStack stack = minecraft.player.containerMenu.getSlot(best[0]).getItem();
                        if (active(stack)) {
                           Logger.info("pet equip: level " + best[1] + " " + pet + " is already out");
                           Pets.close(minecraft);
                           end();
                           return;
                        }

                        Logger.info("pet equip: clicking level " + best[1] + " " + pet + " on page " + page + " slot " + best[0]);
                        click(best[0], now);
                        step = Step.CLICKED;
                        nextAction = now + 800L;
                        break;
                     case 4:
                        Pets.close(minecraft);
                        end();
                  }
               }
            }
         }
      }
   }

   private static void click(int slot, long now) {
      Pets.click(slot);
      nextAction = now + 300L;
   }

   private static boolean active(ItemStack stack) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore == null) {
         return false;
      } else {
         for (Component line : lore.lines()) {
            String plain = ChatFormatting.stripFormatting(line.getString());
            if (plain != null && plain.toLowerCase(Locale.ROOT).contains("despawn")) {
               return true;
            }
         }

         return false;
      }
   }

   private static String shown() {
      return Character.toUpperCase(pet.charAt(0)) + pet.substring(1);
   }

   private static void end() {
      Runnable after = then;
      stop();
      if (after != null) {
         after.run();
      }
   }
}
