package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.PacketWindow.Job;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.Queue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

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
public final class PacketWindow {
   private static final Queue<Job> pending = new ArrayDeque();
   private static final Queue<Job> pendingPost = new ArrayDeque();
   private static int lastFlushed;
   private static boolean lastFlushOpen;

   private PacketWindow() {
   }

   public static void queue(Runnable job) {
      if (job != null) {
         pending.add(new Job(job, Minecraft.getInstance().player));
      }
   }

   public static void queuePost(Runnable job) {
      if (job != null) {
         pendingPost.add(new Job(job, Minecraft.getInstance().player));
      }
   }

   public static int pending() {
      return pending.size() + pendingPost.size();
   }

   public static void clear() {
      pending.clear();
      pendingPost.clear();
   }

   public static boolean windowOpen() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null && !player.isPassenger();
   }

   public static String lastFlush() {
      return lastFlushed + " job(s), window " + (lastFlushOpen ? "open" : "closed (mounted)");
   }

   public static void flush() {
      if (!pending.isEmpty()) {
         lastFlushed = pending.size();
         lastFlushOpen = windowOpen();
         drain(pending);
      }
   }

   public static void flushPost() {
      if (!pendingPost.isEmpty()) {
         lastFlushed = pendingPost.size();
         lastFlushOpen = false;
         drain(pendingPost);
      }
   }

   private static void drain(Queue<Job> queue) {
      Job[] batch = (Job[])queue.toArray(new Job[0]);
      queue.clear();
      LocalPlayer player = Minecraft.getInstance().player;

      for (Job job : batch) {
         if (job.owner() == player) {
            try {
               job.work().run();
            } catch (RuntimeException var8) {
               Logger.error("packet window: a queued job threw error=" + var8);
            }
         }
      }
   }
}
