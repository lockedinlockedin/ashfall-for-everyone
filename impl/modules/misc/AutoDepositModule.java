package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.InventoryManager;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class AutoDepositModule extends Module {
   public static AutoDepositModule I;
   private static final int ANSWER_TICKS = 20;
   private static final int MAX_PUNCHES = 5;
   private static final int SWAP_TICKS = 3;
   private static final int RESCAN_TICKS = 4;
   private static final int FINISH_TICKS = 10;
   private static final int TELL_WAIT_TICKS = 30;
   private static final int FIRST_BACKPACK_SLOT = 9;
   private static final int LAST_BACKPACK_SLOT = 35;
   private final BooleanSetting iron = new BooleanSetting("Iron", true);
   private final BooleanSetting gold = new BooleanSetting("Gold", true);
   private final BooleanSetting diamond = new BooleanSetting("Diamond", true);
   private final BooleanSetting emerald = new BooleanSetting("Emerald", true);
   public final NumberSetting giveUp = new NumberSetting("Give up after", 15.0, 0.0, 60.0, 1.0, "s")
      .describe("How long it waits with no ender chest in reach before switching itself off. At 0 it waits for as long as it takes.");
   private BlockPos chest;
   private long nextScan;
   private int requested = -1;
   private long requestedAt;
   private int punched = -1;
   private Item punchedItem;
   private String punchedName;
   private int punchedCount;
   private long punchedAt;
   private int punches;
   private int punchingSlot = -1;
   private int stacks;
   private int emptyTicks;
   private int lentSlot = -1;
   private int lentTo = -1;
   private Item lentItem;
   private String lentName;
   private long waitingSince = Long.MIN_VALUE;
   private boolean toldWaiting;
   private long nextSwap = Long.MIN_VALUE;
   private long attackTick = Long.MIN_VALUE;

   public AutoDepositModule() {
      super("Auto Deposit", "Puts your resources in the ender chest beside you, then switches off", Category.MISC, -1);
      I = this;
      this.tag("bed wars");
      this.register(this.iron);
      this.register(this.gold);
      this.register(this.diamond);
      this.register(this.emerald);
      this.register(this.giveUp);
   }

   @Override
   protected void onEnable() {
      this.reset();
   }

   @Override
   protected void onDisable() {
      this.returnLoan();
      this.reset();
   }

   private void reset() {
      this.chest = null;
      this.nextScan = Long.MIN_VALUE;
      this.requested = -1;
      this.requestedAt = Long.MIN_VALUE;
      this.punched = -1;
      this.punchedItem = null;
      this.punchedName = null;
      this.punchedCount = 0;
      this.punches = 0;
      this.punchingSlot = -1;
      this.stacks = 0;
      this.emptyTicks = 0;
      this.lentSlot = -1;
      this.lentTo = -1;
      this.lentItem = null;
      this.lentName = null;
      this.waitingSince = Long.MIN_VALUE;
      this.toldWaiting = false;
      this.nextSwap = Long.MIN_VALUE;
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      if (this.isEnabled()) {
         this.setEnabled(false);
      }
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && event.getPacket() instanceof ServerboundAttackPacket) {
         this.attackTick = minecraft.level.getGameTime();
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null && minecraft.gameMode != null) {
         if (minecraft.screen == null || minecraft.screen instanceof ChatScreen) {
            long now = level.getGameTime();
            Inventory inventory = self.getInventory();
            if (this.punched >= 0) {
               if (this.taken(inventory)) {
                  this.stacks++;
                  Logger.info("auto deposit: the server took slot " + this.punched + ", stacks=" + this.stacks);
                  this.punches = 0;
                  this.punchingSlot = -1;
                  this.clearPunch();
               } else {
                  if (now - this.punchedAt < 20L) {
                     return;
                  }

                  if (this.punches >= 5) {
                     this.problem("Auto Deposit: the ender chest would not take your " + this.punchedName + ".");
                     return;
                  }

                  Logger.info("auto deposit: no answer for slot " + this.punched + " in 20 ticks, hitting it again");
                  this.clearPunch();
               }
            }

            if (this.requested >= 0) {
               if (now - this.requestedAt < 20L) {
                  return;
               }

               Logger.info("auto deposit: the hand never came for slot " + this.requested + ", asking again");
               this.requested = -1;
            }

            int hotbarSlot = this.firstWanted(inventory, 0, Inventory.getSelectionSize() - 1);
            int backpackSlot = this.firstWanted(inventory, 9, 35);
            if (hotbarSlot >= 0 || backpackSlot >= 0) {
               this.emptyTicks = 0;
               if (!this.findChest(self, level, now)) {
                  this.waitForChest(level, now);
               } else {
                  this.waitingSince = Long.MIN_VALUE;
                  this.toldWaiting = false;
                  if (hotbarSlot >= 0) {
                     if (!self.isUsingItem() && !minecraft.gameMode.isDestroying() && !Digs.sameTick() && this.attackTick != now && SilentSwap.free()) {
                        this.punch(self, hotbarSlot, this.chest, now);
                     }
                  } else if (now >= this.nextSwap) {
                     if (self.containerMenu == self.inventoryMenu) {
                        int free = freeHotbarSlot(inventory);
                        if (free < 0) {
                           free = this.lend(inventory, backpackSlot);
                        }

                        if (free < 0) {
                           this.problem(
                              "Auto Deposit: your hotbar is full, so there is nowhere to bring your "
                                 + inventory.getItem(backpackSlot).getHoverName().getString()
                                 + " up to."
                           );
                        } else {
                           this.nextSwap = now + 3L;
                           InventoryManager.queueSwapWithHotbar(backpackSlot, free);
                           Logger.info("auto deposit: backpack slot " + backpackSlot + " -> hotbar slot " + free);
                        }
                     }
                  }
               }
            } else if (now < this.nextSwap) {
               this.emptyTicks = 0;
            } else if (++this.emptyTicks >= 10) {
               this.stop(
                  this.stacks == 0
                     ? "Auto Deposit: there is nothing to deposit."
                     : "Auto Deposit: deposited " + this.stacks + (this.stacks == 1 ? " stack." : " stacks.")
               );
            }
         }
      }
   }

   private void punch(LocalPlayer self, int slot, BlockPos pos, long now) {
      ItemStack stack = self.getInventory().getItem(slot);
      if (!stack.isEmpty()) {
         Item item = stack.getItem();
         String name = stack.getHoverName().getString();
         int count = stack.getCount();
         if (slot != this.punchingSlot) {
            this.punchingSlot = slot;
            this.punches = 0;
         }

         this.requested = slot;
         this.requestedAt = now;
         boolean asked = SilentSwap.useSlot(slot, "auto deposit", () -> {
            this.requested = -1;
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            ClientLevel level = minecraft.level;
            if (this.isEnabled() && player != null && level != null && minecraft.gameMode != null && isChest(level, pos)) {
               Vec3 eye = SilentAim.sentEye(player);
               BlockHitResult hit = HitVectors.hitVector(pos, eye);
               if (hit != null && inReach(player, eye, pos)) {
                  ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
                  if (!minecraft.gameMode.startDestroyBlock(pos, hit.getDirection())) {
                     Logger.info("auto deposit: the client would not hit " + pos.toShortString());
                  } else {
                     player.swing(InteractionHand.MAIN_HAND);
                     minecraft.gameMode.stopDestroyBlock();
                     Digs.sent();
                     this.punched = slot;
                     this.punchedItem = item;
                     this.punchedName = name;
                     this.punchedCount = count;
                     this.punchedAt = level.getGameTime();
                     this.punches++;
                  }
               }
            }
         }, () -> this.requested = -1);
         if (!asked) {
            this.requested = -1;
         }
      }
   }

   private boolean taken(Inventory inventory) {
      ItemStack stack = inventory.getItem(this.punched);
      return stack.isEmpty() || !stack.is(this.punchedItem) || stack.getCount() < this.punchedCount;
   }

   private void clearPunch() {
      this.punched = -1;
      this.punchedItem = null;
      this.punchedName = null;
      this.punchedCount = 0;
   }

   private boolean findChest(LocalPlayer self, ClientLevel level, long now) {
      Vec3 eye = SilentAim.sentEye(self);
      if (this.chest != null && isChest(level, this.chest) && inReach(self, eye, this.chest)) {
         return true;
      } else {
         this.chest = null;
         if (now < this.nextScan) {
            return false;
         } else {
            this.nextScan = now + 4L;
            int reach = (int)Math.ceil(HitVectors.interactionRange(self)) + 1;
            BlockPos middle = BlockPos.containing(eye);
            double nearest = Double.MAX_VALUE;

            for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -reach, -reach), middle.offset(reach, reach, reach))) {
               if (isChest(level, pos) && inReach(self, eye, pos)) {
                  double distance = new AABB(pos).distanceToSqr(eye);
                  if (distance < nearest) {
                     nearest = distance;
                     this.chest = pos.immutable();
                  }
               }
            }

            return this.chest != null;
         }
      }
   }

   private static boolean isChest(ClientLevel level, BlockPos pos) {
      return level.getBlockState(pos).getBlock() instanceof EnderChestBlock;
   }

   private static boolean inReach(LocalPlayer self, Vec3 eye, BlockPos pos) {
      double range = HitVectors.interactionRange(self);
      return new AABB(pos).distanceToSqr(eye) < range * range;
   }

   private int firstWanted(Inventory inventory, int from, int to) {
      for (int slot = from; slot <= to; slot++) {
         if (this.wanted(inventory.getItem(slot))) {
            return slot;
         }
      }

      return -1;
   }

   private boolean wanted(ItemStack stack) {
      return stack.isEmpty()
         ? false
         : this.iron.get() && stack.is(Items.IRON_INGOT)
            || this.gold.get() && stack.is(Items.GOLD_INGOT)
            || this.diamond.get() && stack.is(Items.DIAMOND)
            || this.emerald.get() && stack.is(Items.EMERALD);
   }

   private int lend(Inventory inventory, int backpackSlot) {
      if (this.lentSlot >= 0) {
         return -1;
      } else {
         int selected = SilentSwap.originalSlot();

         for (int slot = Inventory.getSelectionSize() - 1; slot >= 0; slot--) {
            ItemStack stack = inventory.getItem(slot);
            if (slot != selected && !stack.isEmpty()) {
               this.lentSlot = slot;
               this.lentTo = backpackSlot;
               this.lentItem = stack.getItem();
               this.lentName = stack.getHoverName().getString();
               Logger.info("auto deposit: borrowing hotbar slot " + slot + " (" + this.lentName + "), it waits in backpack slot " + backpackSlot);
               return slot;
            }
         }

         return -1;
      }
   }

   private void returnLoan() {
      if (this.lentSlot >= 0) {
         int slot = this.lentSlot;
         int from = this.lentTo;
         Item item = this.lentItem;
         String name = this.lentName == null ? "item" : this.lentName;
         this.lentSlot = -1;
         this.lentTo = -1;
         this.lentItem = null;
         this.lentName = null;
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null && self.containerMenu == self.inventoryMenu) {
            ItemStack waiting = self.getInventory().getItem(from);
            if (waiting.isEmpty() || !waiting.is(item)) {
               int moved = findInBackpack(self.getInventory(), item);
               if (moved < 0) {
                  Logger.info("auto deposit: nothing left of what was borrowed from hotbar slot " + slot + ", it was waiting in backpack slot " + from);
                  Chat.warn("Auto Deposit: your " + name + " moved while the chest was taking stacks, so it is not back in slot " + (slot + 1) + ".");
                  return;
               }

               Logger.info("auto deposit: backpack slot " + from + " no longer holds what was borrowed, found it in " + moved + " instead");
               from = moved;
            }

            InventoryManager.queueSwapWithHotbar(from, slot);
            Logger.info("auto deposit: backpack slot " + from + " -> hotbar slot " + slot + ", giving the slot back");
         } else {
            Logger.info("auto deposit: cannot put hotbar slot " + slot + " back right now");
         }
      }
   }

   private static int findInBackpack(Inventory inventory, Item item) {
      for (int slot = Inventory.getSelectionSize(); slot < 36; slot++) {
         if (inventory.getItem(slot).is(item)) {
            return slot;
         }
      }

      return -1;
   }

   private static int freeHotbarSlot(Inventory inventory) {
      int selected = SilentSwap.originalSlot();

      for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
         if (slot != selected && inventory.getItem(slot).isEmpty()) {
            return slot;
         }
      }

      return inventory.getItem(selected).isEmpty() ? selected : -1;
   }

   private void waitForChest(ClientLevel level, long now) {
      if (this.waitingSince == Long.MIN_VALUE) {
         this.waitingSince = now;
      }

      long waited = now - this.waitingSince;
      if (!this.toldWaiting && waited >= 30L) {
         this.toldWaiting = true;
         Chat.send("Auto Deposit: waiting until you are next to an ender chest again.");
      }

      double seconds = this.giveUp.get();
      if (seconds > 0.0 && waited >= seconds * 20.0) {
         this.stop(
            this.stacks == 0
               ? "Auto Deposit: there was no ender chest to deposit into."
               : "Auto Deposit: deposited " + this.stacks + (this.stacks == 1 ? " stack" : " stacks") + ", and stopped away from the chest."
         );
      }
   }

   private void stop(String line) {
      Chat.send(line);
      this.setEnabled(false);
   }

   private void problem(String line) {
      Chat.warn(line);
      this.setEnabled(false);
   }
}
