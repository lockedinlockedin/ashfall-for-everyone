package com.notmeower.client.impl.hollows;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.hollows.JaxCall.Step;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.Pets;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
public final class JaxCall {
   public static final String QUIVER_EMPTY = "your quiver is now completely empty!";
   private static final long CLICK_MS = 300L;
   private static final long TIMEOUT_MS = 30000L;
   private static Step step;
   private static long since;
   private static long nextAction;
   private static int previousSlot = -1;
   private static boolean used;
   private static long confirmSince;
   private static final long CONFIRM_WAIT_MS = 3000L;

   private JaxCall() {
   }

   public static boolean running() {
      return step != null;
   }

   public static void start() {
      if (step == null) {
         step = Step.HOLD;
         since = System.currentTimeMillis();
         nextAction = 0L;
         used = false;
         LocalPlayer self = Minecraft.getInstance().player;
         previousSlot = self == null ? -1 : self.getInventory().getSelectedSlot();
         Chat.send("Out of arrows, calling Jax for more.");
         Logger.info("jax call: quiver empty, calling");
      }
   }

   public static void stop() {
      step = null;
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void tick() {
      if (step != null) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self != null && minecraft.gameMode != null) {
            long now = System.currentTimeMillis();
            if (now - since > 30000L) {
               Logger.warn("jax call: gave up at " + step + ", menu=\"" + Pets.title() + "\" contents=" + Pets.contents());
               Chat.warn("Couldn't buy arrows from Jax. Restock your quiver by hand.");
               finish(minecraft, self);
            } else if (now >= nextAction) {
               AbstractContainerMenu menu = self.containerMenu;
               boolean open = minecraft.screen != null && menu != self.inventoryMenu;
               switch (step.ordinal()) {
                  case 0:
                     hold(minecraft, self, now);
                     break;
                  case 1:
                     if (!open) {
                        return;
                     }

                     int jax = slotNamed(menu, "jax");
                     if (jax >= 0) {
                        Logger.info("jax call: calling jax, slot=" + jax);
                        InvActions.click(menu.containerId, jax, 0, ContainerInput.PICKUP);
                        step = Step.SHOP;
                        nextAction = now + 300L;
                        return;
                     }

                     int next = slotNamed(menu, "next page");
                     if (next < 0) {
                        Logger.warn("jax call: no jax in the contacts, menu=\"" + Pets.title() + "\" contents=" + Pets.contents());
                        Chat.warn("Jax isn't in your Abiphone contacts.");
                        finish(minecraft, self);
                        return;
                     }

                     InvActions.click(menu.containerId, next, 0, ContainerInput.PICKUP);
                     nextAction = now + 300L;
                     break;
                  case 2:
                     if (!open) {
                        return;
                     }

                     int arrows = slotNamed(menu, "flint arrow");
                     if (arrows < 0) {
                        int swapper = slotNamed(menu, "arrow swapper");
                        arrows = swapper < 0 ? -1 : nthItemAfter(menu, swapper, 2);
                     }

                     if (arrows < 0) {
                        return;
                     }

                     Logger.info("jax call: right clicking the flint arrows, slot=" + arrows + " item=" + plain(menu.getSlot(arrows).getItem()));
                     InvActions.click(menu.containerId, arrows, 1, ContainerInput.PICKUP);
                     step = Step.CONFIRM;
                     confirmSince = now;
                     nextAction = now + 300L;
                     break;
                  case 3:
                     if (!open) {
                        return;
                     }

                     int confirm = slotNamed(menu, "confirm");
                     if (confirm < 0) {
                        confirm = slotOf(menu, Items.GREEN_TERRACOTTA);
                     }

                     if (confirm < 0) {
                        if (now - confirmSince > 3000L) {
                           Logger.info("jax call: no confirm screen came, menu=\"" + Pets.title() + "\"");
                           step = Step.DONE;
                        }

                        return;
                     }

                     Logger.info("jax call: confirming, slot=" + confirm);
                     InvActions.click(menu.containerId, confirm, 0, ContainerInput.PICKUP);
                     step = Step.DONE;
                     nextAction = now + 300L;
                     break;
                  case 4:
                     Logger.info("jax call: arrows bought, back to the run");
                     finish(minecraft, self);
               }
            }
         } else {
            stop();
         }
      }
   }

   private static void hold(Minecraft minecraft, LocalPlayer self, long now) {
      if (used) {
         step = Step.CONTACTS;
      } else {
         int hotbar = -1;
         int bag = -1;

         for (int i = 0; i < 36; i++) {
            if (plain(self.getInventory().getItem(i)).contains("abiphone")) {
               if (i < 9) {
                  hotbar = i;
                  break;
               }

               if (bag < 0) {
                  bag = i;
               }
            }
         }

         if (hotbar < 0 && bag < 0) {
            Logger.warn("jax call: no abiphone in the inventory");
            Chat.warn("Out of arrows and no Abiphone to call Jax with.");
            stop();
         } else if (hotbar < 0) {
            int target = hotbarTarget(self);
            Logger.info("jax call: abiphone in the bag, slot=" + bag + ", onto hotbar " + target);
            InvActions.click(self.inventoryMenu.containerId, bag, target, ContainerInput.SWAP);
            nextAction = now + 300L;
         } else if (self.getInventory().getSelectedSlot() != hotbar) {
            self.getInventory().setSelectedSlot(hotbar);
            nextAction = now + 300L;
         } else {
            minecraft.gameMode.useItem(self, InteractionHand.MAIN_HAND);
            self.swing(InteractionHand.MAIN_HAND);
            used = true;
            step = Step.CONTACTS;
            nextAction = now + 300L;
            Logger.info("jax call: abiphone used, slot=" + hotbar);
         }
      }
   }

   private static int hotbarTarget(LocalPlayer self) {
      int held = self.getInventory().getSelectedSlot();

      for (int i = 0; i < 8; i++) {
         if (self.getInventory().getItem(i).isEmpty()) {
            return i;
         }
      }

      for (int ix = 7; ix >= 0; ix--) {
         ItemStack stack = self.getInventory().getItem(ix);
         if (ix != held && !ItemTags.isWeapon(stack) && !stack.is(Items.BOW)) {
            return ix;
         }
      }

      return held == 7 ? 6 : 7;
   }

   private static void finish(Minecraft minecraft, LocalPlayer self) {
      if (minecraft.screen != null && self.containerMenu != self.inventoryMenu) {
         self.closeContainer();
      }

      if (previousSlot >= 0 && previousSlot < 9) {
         self.getInventory().setSelectedSlot(previousSlot);
      }

      stop();
   }

   private static int slotNamed(AbstractContainerMenu menu, String needle) {
      for (int slot = 0; slot < menu.slots.size(); slot++) {
         if (menu.getSlot(slot).container != Minecraft.getInstance().player.getInventory() && plain(menu.getSlot(slot).getItem()).contains(needle)) {
            return slot;
         }
      }

      return -1;
   }

   private static int slotOf(AbstractContainerMenu menu, Item item) {
      for (int slot = 0; slot < menu.slots.size(); slot++) {
         if (menu.getSlot(slot).container != Minecraft.getInstance().player.getInventory() && menu.getSlot(slot).getItem().is(item)) {
            return slot;
         }
      }

      return -1;
   }

   private static int nthItemAfter(AbstractContainerMenu menu, int from, int n) {
      int seen = 0;

      for (int slot = from + 1; slot < menu.slots.size() && menu.getSlot(slot).container != Minecraft.getInstance().player.getInventory(); slot++) {
         ItemStack stack = menu.getSlot(slot).getItem();
         if (!stack.isEmpty() && !plain(stack).isBlank() && !stack.getItem().toString().contains("glass_pane")) {
            if (++seen == n) {
               return slot;
            }
         }
      }

      return -1;
   }

   private static String plain(ItemStack stack) {
      if (stack.isEmpty()) {
         return "";
      } else {
         String raw = stack.getHoverName().getString();
         String plain = ChatFormatting.stripFormatting(raw);
         return (plain == null ? raw : plain).toLowerCase(Locale.ROOT);
      }
   }
}
