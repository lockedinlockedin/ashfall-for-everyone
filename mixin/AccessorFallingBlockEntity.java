package com.notmeower.client.mixin;

import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FallingBlockEntity.class)
public interface AccessorFallingBlockEntity {
   @Accessor("blockState")
   void ashfall$setBlockState(BlockState var1);
}
