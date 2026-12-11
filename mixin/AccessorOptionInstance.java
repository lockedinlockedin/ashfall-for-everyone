package com.notmeower.client.mixin;

import java.util.function.Function;
import net.minecraft.client.OptionInstance;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OptionInstance.class)
public interface AccessorOptionInstance<T> {
   @Accessor("caption")
   Component ashfall$caption();

   @Accessor("toString")
   Function<T, Component> ashfall$valueText();
}
