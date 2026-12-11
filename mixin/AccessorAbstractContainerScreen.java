package com.notmeower.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AccessorAbstractContainerScreen {
   @Accessor("leftPos")
   int ashfall$getLeftPos();

   @Accessor("topPos")
   int ashfall$getTopPos();

   @Accessor("hoveredSlot")
   Slot ashfall$getHoveredSlot();

   @Accessor("imageWidth")
   int ashfall$getImageWidth();

   @Accessor("imageHeight")
   int ashfall$getImageHeight();

   @Accessor("titleLabelX")
   int ashfall$getTitleLabelX();

   @Accessor("titleLabelY")
   int ashfall$getTitleLabelY();

   @Accessor("inventoryLabelX")
   int ashfall$getInventoryLabelX();

   @Accessor("inventoryLabelY")
   int ashfall$getInventoryLabelY();

   @Accessor("playerInventoryTitle")
   Component ashfall$getPlayerInventoryTitle();
}
