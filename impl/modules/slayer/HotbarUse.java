package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.AbilityPress;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;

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
class HotbarUse {
   private static final long DEADLINE_TICKS = 40L;
   private final AbilityPress clicker;
   private HotbarUse.Step step = HotbarUse.Step.IDLE;
   private int slot = -1;
   private int returnTo = -1;
   private long armedTick;
   private long swappedTick;
   private long pressedTick;
   private Object owner;

   HotbarUse(String debug) {
      this.clicker = new AbilityPress(debug);
   }

   void beginTick() {
      this.clicker.beginTick();
   }

   boolean idle() {
      return this.step == HotbarUse.Step.IDLE;
   }

   Object owner() {
      return this.owner;
   }

   int landed() {
      return this.clicker.landed();
   }

   boolean holding() {
      return this.clicker.holding();
   }

   boolean pressing() {
      return this.clicker.pressing();
   }

   void sawPacket(Object packet) {
      this.clicker.sawPacket(packet);
   }

   void start(LocalPlayer self, int slot, Object owner) {
      this.slot = slot;
      this.owner = owner;
      this.returnTo = self.getInventory().getSelectedSlot();
      this.armedTick = this.clicker.tick();
      this.swappedTick = Long.MIN_VALUE;
      this.pressedTick = Long.MIN_VALUE;
      this.step = HotbarUse.Step.SWAP;
   }

   boolean step(LocalPlayer self) {
      if (this.step == HotbarUse.Step.IDLE) {
         return false;
      } else if (this.clicker.tick() - this.armedTick > 40L) {
         Logger.warn("vampire slayer gave up a click: nothing went out in 40 ticks");
         this.abandon(self);
         return false;
      } else {
         Inventory inventory = self.getInventory();
         switch (this.step) {
            case SWAP:
               if (inventory.getSelectedSlot() != this.slot) {
                  inventory.setSelectedSlot(this.slot);
                  this.swappedTick = this.clicker.tick();
               } else if (this.clicker.tick() > this.swappedTick) {
                  this.step = HotbarUse.Step.PRESS;
               }
               break;
            case PRESS:
               if (inventory.getSelectedSlot() != this.slot) {
                  this.step = HotbarUse.Step.SWAP;
               } else if (this.clicker.click("slot " + this.slot + " can be used")) {
                  this.pressedTick = this.clicker.tick();
                  this.step = HotbarUse.Step.RESTORE;
               }
               break;
            case RESTORE:
               if (this.clicker.tick() > this.pressedTick) {
                  this.restore(self);
                  this.step = HotbarUse.Step.IDLE;
                  this.clicker.settle();
                  return false;
               }
         }

         return true;
      }
   }

   void abandon(LocalPlayer self) {
      if (this.step != HotbarUse.Step.IDLE) {
         this.restore(self);
         this.step = HotbarUse.Step.IDLE;
         this.clicker.settle();
         Debug.log("heal", "click dropped before it finished");
      }
   }

   void reset(LocalPlayer self) {
      if (self != null) {
         this.abandon(self);
      }

      this.step = HotbarUse.Step.IDLE;
      this.clicker.reset();
   }

   private void restore(LocalPlayer self) {
      if (self != null && this.returnTo >= 0 && this.returnTo != this.slot) {
         Inventory inventory = self.getInventory();
         if (inventory.getSelectedSlot() == this.slot) {
            inventory.setSelectedSlot(this.returnTo);
         }
      }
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
   private static enum Step {
      IDLE,
      SWAP,
      PRESS,
      RESTORE;
   }
}
