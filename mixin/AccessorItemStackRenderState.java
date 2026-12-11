package com.notmeower.client.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState.LayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStackRenderState.class)
public interface AccessorItemStackRenderState {
   @Accessor("layers")
   LayerRenderState[] ashfall$layers();

   @Accessor("activeLayerCount")
   int ashfall$activeLayerCount();
}
