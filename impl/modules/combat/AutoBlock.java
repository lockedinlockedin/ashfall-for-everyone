package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorMinecraft;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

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
final class AutoBlock {
   private static boolean raising;
   private boolean holding;
   private long retryAt;
   private boolean owed;

   static boolean raising() {
      return raising;
   }

   static InteractionHand blockHand(LocalPlayer player) {
      if (blocks(player.getItemInHand(InteractionHand.MAIN_HAND))) {
         return InteractionHand.MAIN_HAND;
      } else {
         return blocks(player.getItemInHand(InteractionHand.OFF_HAND)) ? InteractionHand.OFF_HAND : null;
      }
   }

   static int otherSword(LocalPlayer player, int blocking) {
      for (int slot = 0; slot < 9; slot++) {
         if (slot != blocking) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty() && ItemTags.melee(stack)) {
               return slot;
            }
         }
      }

      return -1;
   }

   static boolean blocks(ItemStack stack) {
      return !stack.isEmpty() && (stack.has(DataComponents.BLOCKS_ATTACKS) || stack.getUseAnimation() == ItemUseAnimation.BLOCK);
   }

   static boolean usingBlockItem(LocalPlayer player) {
      return player.isUsingItem() && blocks(player.getUseItem());
   }

   static int delayTicks(LocalPlayer player) {
      ItemStack stack = player.isUsingItem() ? player.getUseItem() : blockStack(player);
      BlocksAttacks blocks = stack == null ? null : (BlocksAttacks)stack.get(DataComponents.BLOCKS_ATTACKS);
      return blocks == null ? 0 : blocks.blockDelayTicks();
   }

   static String blockSound(LocalPlayer player) {
      ItemStack stack = player.isUsingItem() ? player.getUseItem() : blockStack(player);
      BlocksAttacks blocks = stack == null ? null : (BlocksAttacks)stack.get(DataComponents.BLOCKS_ATTACKS);
      return blocks == null ? null : (String)blocks.blockSound().map(sound -> ((SoundEvent)sound.value()).location().getPath()).orElse(null);
   }

   private static ItemStack blockStack(LocalPlayer player) {
      InteractionHand hand = blockHand(player);
      return hand == null ? null : player.getItemInHand(hand);
   }

   boolean holds(LocalPlayer player) {
      if (this.holding && !player.isUsingItem()) {
         this.holding = false;
      }

      return this.holding;
   }

   void raise(Minecraft minecraft, LocalPlayer player, LivingEntity target, boolean attacking) {
      if (minecraft.gameMode != null && !minecraft.gameMode.isDestroying() && blockHand(player) != null) {
         if (System.currentTimeMillis() >= this.retryAt) {
            float cameraYaw = player.getYRot();
            float cameraPitch = player.getXRot();
            HitResult crosshair = minecraft.hitResult;
            Entity crosshairEntity = minecraft.crosshairPickEntity;
            RotationUtils.face(player, SilentAim.sentYaw(player), SilentAim.sentPitch(player));

            try {
               HitResult pick = player.raycastHitResult(1.0F, player);
               boolean onTarget = pick instanceof EntityHitResult hit && hit.getEntity() == target;
               if (!onTarget && target != null) {
                  Vec3 cursor = cursorOn(player, target);
                  if (cursor != null) {
                     pick = new EntityHitResult(target, cursor);
                     onTarget = true;
                  }
               }

               if (!onTarget) {
                  if (attacking) {
                     this.owed = true;
                     return;
                  }

                  if (pick.getType() != Type.MISS) {
                     pick = BlockHitResult.miss(pick.getLocation(), player.getDirection(), player.blockPosition());
                  }
               }

               minecraft.hitResult = pick;
               minecraft.crosshairPickEntity = onTarget ? target : null;
               raising = true;
               ((AccessorMinecraft)minecraft).ashfall$startUseItem();
            } finally {
               raising = false;
               player.setYRot(cameraYaw);
               player.setXRot(cameraPitch);
               minecraft.hitResult = crosshair;
               minecraft.crosshairPickEntity = crosshairEntity;
            }

            this.owed = false;
            this.holding = player.isUsingItem();
            if (!this.holding) {
               this.retryAt = System.currentTimeMillis() + 200L;
            }
         }
      }
   }

   boolean owesRaise() {
      return this.owed;
   }

   void markOwed() {
      this.owed = true;
   }

   private static Vec3 cursorOn(LocalPlayer player, LivingEntity target) {
      if (!player.isWithinEntityInteractionRange(target, 0.0)) {
         return null;
      } else {
         Vec3 eye = SilentAim.sentEye(player);
         AABB judged = MeleeAura.boxOf(target, eye);
         if (judged.contains(eye)) {
            return eye.subtract(shiftOf(judged, target));
         } else {
            Vec3 end = eye.add(player.getLookAngle().scale(player.entityInteractionRange()));
            Optional<Vec3> entry = judged.clip(eye, end);
            return (Vec3)entry.map(at -> at.subtract(shiftOf(judged, target))).orElse(null);
         }
      }
   }

   private static Vec3 shiftOf(AABB judged, LivingEntity target) {
      return judged.getCenter().subtract(target.getBoundingBox().getCenter());
   }

   void release(Minecraft minecraft, LocalPlayer player) {
      if (this.holds(player) && minecraft.gameMode != null) {
         minecraft.gameMode.releaseUsingItem(player);
      }

      this.holding = false;
      this.owed = false;
   }

   void forget() {
      this.holding = false;
      this.owed = false;
   }
}
