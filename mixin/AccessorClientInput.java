package com.notmeower.client.mixin;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientInput.class)
public interface AccessorClientInput {
   @Accessor("moveVector")
   void ashfall$setMoveVector(Vec2 var1);
}
