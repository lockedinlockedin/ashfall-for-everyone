package com.notmeower.client.mixin;

import java.util.Set;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Relative;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPacketListener.class)
public interface InvokerClientPacketListener {
   @Accessor("serverSimulationDistance")
   int ashfall$serverSimulationDistance();
}
