package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.mixin.AccessorConnection;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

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
public final class PingSimulator {
   private static final String NAME = "ashfall_ping_simulation";
   private static final String BEFORE = "packet_handler";
   private static int installedMs;

   private PingSimulator() {
   }

   public static void tick(int roundTripMs) {
      Minecraft minecraft = Minecraft.getInstance();
      int wanted = minecraft.hasSingleplayerServer() && minecraft.getConnection() != null ? Math.max(0, roundTripMs) : 0;
      if (wanted != installedMs) {
         Channel channel = channel();
         if (channel == null) {
            installedMs = 0;
         } else {
            int was = installedMs;
            installedMs = wanted;
            long halfNanos = TimeUnit.MILLISECONDS.toNanos(wanted) / 2L;
            channel.eventLoop().execute(() -> {
               if (channel.pipeline().get("ashfall_ping_simulation") instanceof PingSimulator.Delay existing) {
                  existing.delayNanos = halfNanos;
                  existing.closing = halfNanos == 0L;
                  existing.leaveIfEmpty(channel.pipeline().context("ashfall_ping_simulation"));
               } else {
                  if (halfNanos > 0L && channel.pipeline().get("packet_handler") != null) {
                     channel.pipeline().addBefore("packet_handler", "ashfall_ping_simulation", new PingSimulator.Delay(halfNanos));
                  }
               }
            });
            Logger.info("ping simulation: " + was + "ms -> " + wanted + "ms round trip");
            PingTracker.remeasure();
         }
      }
   }

   private static Channel channel() {
      ClientPacketListener listener = Minecraft.getInstance().getConnection();
      return listener == null ? null : ((AccessorConnection)listener.getConnection()).ashfall$channel();
   }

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
   private static final class Delay extends ChannelDuplexHandler {
      private final ArrayDeque<PingSimulator.Delay.Read> reads = new ArrayDeque();
      private final ArrayDeque<PingSimulator.Delay.Write> writes = new ArrayDeque();
      private long delayNanos;
      private boolean closing;
      private boolean readScheduled;
      private boolean writeScheduled;

      Delay(long delayNanos) {
         this.delayNanos = delayNanos;
      }

      public void channelRead(ChannelHandlerContext ctx, Object msg) {
         if (this.delayNanos == 0L && this.reads.isEmpty()) {
            ctx.fireChannelRead(msg);
         } else {
            this.reads.addLast(new PingSimulator.Delay.Read(msg, System.nanoTime() + this.delayNanos));
            this.scheduleReads(ctx);
         }
      }

      public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
         if (this.delayNanos == 0L && this.writes.isEmpty()) {
            ctx.write(msg, promise);
         } else {
            this.writes.addLast(new PingSimulator.Delay.Write(msg, promise, System.nanoTime() + this.delayNanos));
            this.scheduleWrites(ctx);
         }
      }

      public void flush(ChannelHandlerContext ctx) {
         if (this.writes.isEmpty()) {
            ctx.flush();
         }
      }

      private void scheduleReads(ChannelHandlerContext ctx) {
         if (!this.readScheduled && !this.reads.isEmpty()) {
            this.readScheduled = true;
            long wait = Math.max(0L, ((PingSimulator.Delay.Read)this.reads.peekFirst()).due() - System.nanoTime());
            ctx.executor().schedule(() -> this.releaseReads(ctx), wait, TimeUnit.NANOSECONDS);
         }
      }

      private void scheduleWrites(ChannelHandlerContext ctx) {
         if (!this.writeScheduled && !this.writes.isEmpty()) {
            this.writeScheduled = true;
            long wait = Math.max(0L, ((PingSimulator.Delay.Write)this.writes.peekFirst()).due() - System.nanoTime());
            ctx.executor().schedule(() -> this.releaseWrites(ctx), wait, TimeUnit.NANOSECONDS);
         }
      }

      private void releaseReads(ChannelHandlerContext ctx) {
         this.readScheduled = false;
         long now = System.nanoTime();

         while (!this.reads.isEmpty() && (((PingSimulator.Delay.Read)this.reads.peekFirst()).due() <= now || this.closing)) {
            ctx.fireChannelRead(((PingSimulator.Delay.Read)this.reads.pollFirst()).msg());
         }

         this.scheduleReads(ctx);
         this.leaveIfEmpty(ctx);
      }

      private void releaseWrites(ChannelHandlerContext ctx) {
         this.writeScheduled = false;
         long now = System.nanoTime();

         boolean wrote;
         for (wrote = false; !this.writes.isEmpty() && (((PingSimulator.Delay.Write)this.writes.peekFirst()).due() <= now || this.closing); wrote = true) {
            PingSimulator.Delay.Write write = (PingSimulator.Delay.Write)this.writes.pollFirst();
            ctx.write(write.msg(), write.promise());
         }

         if (wrote) {
            ctx.flush();
         }

         this.scheduleWrites(ctx);
         this.leaveIfEmpty(ctx);
      }

      void leaveIfEmpty(ChannelHandlerContext ctx) {
         if (ctx != null && !ctx.isRemoved() && this.closing) {
            if (this.reads.isEmpty() && this.writes.isEmpty()) {
               ctx.pipeline().remove(this);
            } else {
               ctx.executor().execute(() -> {
                  this.releaseReads(ctx);
                  this.releaseWrites(ctx);
               });
            }
         }
      }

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
      private record Read(Object msg, long due) {
      }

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
      private record Write(Object msg, ChannelPromise promise, long due) {
      }
   }
}
