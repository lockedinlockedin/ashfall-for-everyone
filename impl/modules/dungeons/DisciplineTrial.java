package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.modules.dungeons.DisciplineTrial.Kit;
import com.notmeower.client.impl.utils.Auras;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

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
final class DisciplineTrial {
   private static final String DEBUG = "discipline";
   private long swappedAt;

   void tick(Minecraft minecraft, LocalPlayer self) {
      LivingEntity target = aboutToHit(minecraft, self);
      if (target != null) {
         Kit kit = kitOf(target);
         if (kit != null) {
            Integer slot = swordSlot(self, kit);
            if (slot == null) {
               Debug.state("discipline", "sword", "no " + kit + " sword in the hotbar yet");
            } else {
               Inventory inventory = self.getInventory();
               if (inventory.getSelectedSlot() != slot) {
                  inventory.setSelectedSlot(slot);
                  this.sync(minecraft);
                  Debug.log("discipline", "swapped to the " + kit + " sword (slot " + slot + ") for " + target.getType().toShortString() + "#" + target.getId());
               }
            }
         }
      }
   }

   boolean holdOff(Minecraft minecraft, LocalPlayer self, LivingEntity target, double settleMs) {
      Kit kit = kitOf(target);
      if (kit == null) {
         return false;
      } else {
         Integer slot = swordSlot(self, kit);
         if (slot == null) {
            Debug.state("discipline", "hold", "no " + kit + " sword to hit #" + target.getId() + " with");
            return true;
         } else {
            MultiPlayerGameMode gameMode = minecraft.gameMode;
            if (gameMode == null) {
               return true;
            } else if (((MultiPlayerGameModeAccessor)gameMode).getCarriedIndex() != slot) {
               Debug.state("discipline", "hold", "waiting on the " + kit + " swap to go out");
               return true;
            } else {
               boolean settling = System.currentTimeMillis() - this.swappedAt < settleMs;
               if (settling) {
                  Debug.state("discipline", "hold", "settling the " + kit + " swap");
               }

               return settling;
            }
         }
      }
   }

   private void sync(Minecraft minecraft) {
      MultiPlayerGameMode gameMode = minecraft.gameMode;
      if (gameMode != null) {
         MultiPlayerGameModeAccessor accessor = (MultiPlayerGameModeAccessor)gameMode;
         int before = accessor.getCarriedIndex();
         accessor.ashfall$syncCarriedItem();
         if (accessor.getCarriedIndex() != before) {
            this.swappedAt = System.currentTimeMillis();
         }
      }
   }

   private static LivingEntity aboutToHit(Minecraft minecraft, LocalPlayer self) {
      LivingEntity target = Auras.activeTarget();
      if (target != null && valid(self, target)) {
         return target;
      } else {
         return minecraft.crosshairPickEntity instanceof LivingEntity living && valid(self, living) ? living : null;
      }
   }

   private static boolean valid(LocalPlayer self, LivingEntity living) {
      return living != self && living.isAlive() && !(living instanceof Player) && !(living instanceof ArmorStand);
   }

   private static Kit kitOf(LivingEntity living) {
      ItemStack helmet = living.getItemBySlot(EquipmentSlot.HEAD);
      if (helmet.isEmpty()) {
         return null;
      } else {
         for (Kit kit : Kit.values()) {
            if (helmet.is(kit.helmet)) {
               return kit;
            }
         }

         return null;
      }
   }

   private static Integer swordSlot(LocalPlayer self, Kit kit) {
      for (int slot = 0; slot < 9; slot++) {
         if (self.getInventory().getItem(slot).is(kit.sword)) {
            return slot;
         }
      }

      return null;
   }
}
