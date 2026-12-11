package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.impl.utils.SilentSwap;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult.Type;

public class AutoToolModule extends Module {
   public final BooleanSetting sneakOnly = this.register(
      new BooleanSetting("Sneak Only", false).describe("Only picks a tool when you start mining while crouching.")
   );
   private int originalSlot = -1;
   private int switchedTo = -1;

   public AutoToolModule() {
      super("Auto Tool", "Switches to the best tool for the block you're mining", Category.MISC, -1);
      this.tag("bed wars", "sky wars");
   }

   @Override
   protected void onDisable() {
      this.switchBack(Minecraft.getInstance().player);
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         Inventory inventory = self.getInventory();
         if (this.switchedTo >= 0 && inventory.getSelectedSlot() != this.switchedTo) {
            this.forget();
         }

         BlockState state = mining(minecraft, self);
         if (state == null) {
            this.switchBack(self);
         } else if (this.switchedTo >= 0 || !this.sneakOnly.get() || minecraft.options.keyShift.isDown()) {
            int best = bestSlot(inventory, state);
            if (best != inventory.getSelectedSlot()) {
               if (this.originalSlot < 0) {
                  this.originalSlot = inventory.getSelectedSlot();
               }

               inventory.setSelectedSlot(best);
               this.switchedTo = best;
            }
         }
      } else {
         this.forget();
      }
   }

   private static BlockState mining(Minecraft minecraft, LocalPlayer self) {
      if (minecraft.screen == null
         && minecraft.gameMode != null
         && minecraft.options.keyAttack.isDown()
         && !self.isSpectator()
         && !self.getAbilities().instabuild
         && !self.isUsingItem()
         && !SilentSwap.isSilent()
         && !LocationUtils.inSkyblock()) {
         if (minecraft.hitResult != null && minecraft.hitResult.getType() == Type.BLOCK) {
            BlockPos pos = ((BlockHitResult)minecraft.hitResult).getBlockPos();
            BlockState state = minecraft.level.getBlockState(pos);
            if (state.isAir() || state.getDestroySpeed(minecraft.level, pos) < 0.0F) {
               return null;
            } else {
               return state.getBlock() instanceof AbstractChestBlock && inBedWars() ? null : state;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static boolean inBedWars() {
      return ScoreboardUtils.title().contains("bed wars");
   }

   public static int bestSlot(Inventory inventory, BlockState state) {
      int best = inventory.getSelectedSlot();
      float bestScore = score(inventory.getItem(best), state);

      for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
         float score = score(inventory.getItem(slot), state);
         if (score > bestScore) {
            best = slot;
            bestScore = score;
         }
      }

      return best;
   }

   public static float score(ItemStack stack, BlockState state) {
      float speed = stack.getDestroySpeed(state);
      if (speed > 1.0F) {
         int efficiency = efficiency(stack);
         if (efficiency > 0) {
            speed += efficiency * efficiency + 1;
         }
      }

      boolean harvests = !state.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(state);
      return speed / (harvests ? 30.0F : 100.0F);
   }

   private static int efficiency(ItemStack stack) {
      for (Entry<Holder<Enchantment>> entry : stack.getEnchantments().entrySet()) {
         if (((Holder)entry.getKey()).is(Enchantments.EFFICIENCY)) {
            return entry.getIntValue();
         }
      }

      return 0;
   }

   private void switchBack(LocalPlayer self) {
      if (self != null && this.originalSlot >= 0 && self.getInventory().getSelectedSlot() == this.switchedTo) {
         self.getInventory().setSelectedSlot(this.originalSlot);
      }

      this.forget();
   }

   private void forget() {
      this.originalSlot = -1;
      this.switchedTo = -1;
   }
}
