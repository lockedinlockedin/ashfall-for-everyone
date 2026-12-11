package com.notmeower.client.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface AccessorMinecraft {
   @Mutable
   @Accessor("user")
   void ashfall$setUser(User var1);

   @Mutable
   @Accessor("mainRenderTarget")
   void ashfall$setMainRenderTarget(RenderTarget var1);

   @Accessor("rightClickDelay")
   int ashfall$rightClickDelay();

   @Accessor("missTime")
   void ashfall$setMissTime(int var1);

   @Invoker("startUseItem")
   void ashfall$startUseItem();

   @Invoker("startAttack")
   boolean ashfall$startAttack();

   @Invoker("continueAttack")
   void ashfall$continueAttack(boolean var1);
}
