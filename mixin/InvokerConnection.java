package com.notmeower.client.mixin;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Connection.class)
public interface InvokerConnection {
   @Invoker("sendPacket")
   void ashfall$sendPacket(Packet<?> var1, ChannelFutureListener var2, boolean var3);
}
