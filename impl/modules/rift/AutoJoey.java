package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.inventory.InvMacroManager;
import com.notmeower.client.impl.utils.InventoryFreeze;
import com.notmeower.client.impl.utils.InventoryManager;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public class AutoJoey extends SubModule {
   static final String HOT_DOG_ID = "HOT_DOG";
   private static final int RETRY_TICKS = 10;
   private static final double RANGE = 2.0;
   private static final int SETTLE_TICKS = 2;
   private static final int MAX_FREEZE_TICKS = 40;
   private static final double STILL_SPEED = 0.01;
   private static final int FIRST_BAG = 9;
   private static final int FIRST_HOTBAR = 36;
   private long tick;
   private long burstAt = -4611686018427387904L;
   private final long[] clickedAt = new long[9];
   private boolean retryLogged;
   private BlockPos plate;
   private long freezeSince = Long.MIN_VALUE;

   public AutoJoey() {
      super("Auto Joey", false);
      this.toggle()
         .describe(
            "In the Hot Dog Contest, while you stand next to the plate in front of Joey, moves your hot dogs into the hotbar and hands them over one after another."
         );
      this.resetClicks();
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.tick++;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      this.plate = usable(minecraft) && carrying(self) ? nearestPlate(minecraft, self) : null;
      if (this.plate != null) {
         if (this.tick - this.burstAt >= 2L) {
            for (int slot = 0; slot < 9; slot++) {
               if (isHotDog(self.getInventory().getItem(slot)) && this.tick - this.clickedAt[slot] >= 10L) {
                  if (this.clickedAt[slot] > -4611686018427387904L && !this.retryLogged) {
                     this.retryLogged = true;
                     Logger.info("auto joey: hot dog still in slot " + slot + " after 10 ticks, clicking again");
                  }

                  self.getInventory().setSelectedSlot(slot);
                  ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
                  minecraft.gameMode.startDestroyBlock(this.plate, Direction.UP);
                  self.swing(InteractionHand.MAIN_HAND);
                  this.clickedAt[slot] = this.tick;
                  return;
               }
            }
         }
      }
   }

   @EventHandler
   private void onTickEnd(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.plate == null) {
         this.freezeSince = Long.MIN_VALUE;
      }

      if (this.plate != null && usable(minecraft) && InvMacroManager.safetyGate(minecraft)) {
         LocalPlayer self = minecraft.player;
         if (self.containerMenu == self.inventoryMenu && self.containerMenu.getCarried().isEmpty()) {
            List<Integer> sources = new ArrayList();
            List<Integer> empty = new ArrayList();
            List<Integer> occupied = new ArrayList();

            for (int slot = 9; slot < 36; slot++) {
               if (isHotDog(self.containerMenu.getSlot(slot).getItem())) {
                  sources.add(slot);
               }
            }

            for (int slotx = 36; slotx < 45; slotx++) {
               ItemStack stack = self.containerMenu.getSlot(slotx).getItem();
               if (isHotDog(stack)) {
                  return;
               }

               (stack.isEmpty() ? empty : occupied).add(slotx);
            }

            if (!sources.isEmpty()) {
               if (!still(self)) {
                  if (this.freezeSince == Long.MIN_VALUE) {
                     this.freezeSince = this.tick;
                  }

                  if (this.tick - this.freezeSince < 40L) {
                     InventoryFreeze.queuePending();
                  } else if (this.tick - this.freezeSince == 40L) {
                     Logger.info("auto joey: never came to a stop in 40 ticks, burst skipped");
                  }
               } else {
                  this.freezeSince = Long.MIN_VALUE;
                  List<Integer> targets = new ArrayList(empty);
                  targets.addAll(occupied);
                  int moves = Math.min(sources.size(), targets.size());
                  InventoryManager.clear();

                  for (int i = 0; i < moves; i++) {
                     InventoryManager.queueMove((Integer)sources.get(i), (Integer)targets.get(i));
                  }

                  int ran = InventoryManager.drain(moves * 3);
                  this.burstAt = this.tick;
                  this.resetClicks();
                  Logger.info("auto joey: moved " + moves + " hot dog(s) into the hotbar, clicks=" + ran);
               }
            }
         }
      }
   }

   private static boolean still(LocalPlayer self) {
      Vec3 motion = self.getDeltaMovement();
      return self.onGround() && !self.isSprinting() && motion.x * motion.x + motion.z * motion.z < 1.0E-4;
   }

   private static boolean usable(Minecraft minecraft) {
      return minecraft.player != null
         && minecraft.level != null
         && minecraft.gameMode != null
         && minecraft.screen == null
         && LocationUtils.isCurrentArea(Island.RIFT);
   }

   private static boolean carrying(LocalPlayer self) {
      for (int slot = 0; slot < 36; slot++) {
         if (isHotDog(self.getInventory().getItem(slot))) {
            return true;
         }
      }

      return false;
   }

   private static BlockPos nearestPlate(Minecraft minecraft, LocalPlayer self) {
      AABB body = self.getBoundingBox();
      BlockPos best = null;
      double bestSq = 4.0;

      for (BlockPos pos : BlockPos.betweenClosed(
         BlockPos.containing(body.minX - 2.0, body.minY - 2.0, body.minZ - 2.0), BlockPos.containing(body.maxX + 2.0, body.maxY + 2.0, body.maxZ + 2.0)
      )) {
         if (minecraft.level.getBlockState(pos).getBlock() instanceof BasePressurePlateBlock) {
            double gapSq = gapSq(body, plateBox(minecraft, pos));
            if (gapSq <= bestSq) {
               best = pos.immutable();
               bestSq = gapSq;
            }
         }
      }

      return best;
   }

   private static AABB plateBox(Minecraft minecraft, BlockPos pos) {
      VoxelShape shape = minecraft.level.getBlockState(pos).getShape(minecraft.level, pos);
      return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
   }

   private static double gapSq(AABB a, AABB b) {
      double dx = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
      double dy = Math.max(0.0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
      double dz = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
      return dx * dx + dy * dy + dz * dz;
   }

   private static boolean isHotDog(ItemStack stack) {
      return !stack.isEmpty() && "HOT_DOG".equals(ItemTags.skyblockId(stack));
   }

   private void resetClicks() {
      Arrays.fill(this.clickedAt, -4611686018427387904L);
      this.retryLogged = false;
   }

   @Override
   protected void onDisable() {
      this.plate = null;
      this.freezeSince = Long.MIN_VALUE;
      this.resetClicks();
   }
}
