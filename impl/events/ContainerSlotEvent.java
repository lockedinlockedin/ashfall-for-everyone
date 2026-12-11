package com.notmeower.client.impl.events;

import com.notmeower.client.api.events.Event;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.world.inventory.AbstractContainerMenu;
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
public class ContainerSlotEvent extends Event {
   private final AbstractContainerMenu menu;
   private final int slot;
   private final ItemStack stack;

   public ContainerSlotEvent(AbstractContainerMenu menu, int slot, ItemStack stack) {
      this.menu = menu;
      this.slot = slot;
      this.stack = stack;
   }

   public AbstractContainerMenu menu() {
      return this.menu;
   }

   public int slot() {
      return this.slot;
   }

   public ItemStack stack() {
      return this.stack;
   }
}
