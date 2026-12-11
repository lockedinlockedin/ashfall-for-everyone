package com.notmeower.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface InvokerMinecraft {
   @Invoker("startUseItem")
   void ashfall$startUseItem();
}
