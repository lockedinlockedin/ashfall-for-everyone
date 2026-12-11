package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.ServerTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

public final class TickTasks {
   private static final TickTasks LISTENER = new TickTasks();
   private static final List<TickTasks.Task> TASKS = new CopyOnWriteArrayList();

   private TickTasks() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static TickTasks.Task schedule(int ticks, Runnable task) {
      return add(new TickTasks.Task(ticks, task, false));
   }

   public static TickTasks.Task repeat(int ticks, Runnable task) {
      return add(new TickTasks.Task(Math.max(1, ticks), task, true));
   }

   public static TickTasks.Task scheduleServer(int serverTicks, Runnable task) {
      return !ServerClock.healthy() ? schedule(serverTicks, task) : add(new TickTasks.Task(Math.max(1, serverTicks), task, false, true));
   }

   public static int pending() {
      return TASKS.size();
   }

   private static TickTasks.Task add(TickTasks.Task task) {
      TASKS.add(task);
      return task;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      runDue();
   }

   @EventHandler
   private void onServerTick(ServerTickEvent event) {
      for (TickTasks.Task task : TASKS) {
         if (task.serverClock) {
            task.serverElapsed.incrementAndGet();
         }
      }
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      clear();
   }

   static void runDue() {
      for (TickTasks.Task task : TASKS) {
         if (task.cancelled) {
            TASKS.remove(task);
         } else if (task.serverClock ? task.serverElapsed.get() >= task.ticks || ++task.elapsed >= task.ceiling : ++task.elapsed >= task.ticks) {
            task.elapsed = 0;
            if (!task.repeating) {
               TASKS.remove(task);
            }

            try {
               task.body.run();
            } catch (RuntimeException var3) {
               TASKS.remove(task);
               Logger.error("tick task failed: " + var3);
            }
         }
      }
   }

   static void clear() {
      TASKS.clear();
   }

   public static final class Task {
      private final int ticks;
      private final Runnable body;
      private final boolean repeating;
      private final boolean serverClock;
      private final int ceiling;
      private final AtomicInteger serverElapsed = new AtomicInteger();
      private int elapsed;
      private volatile boolean cancelled;

      private Task(int ticks, Runnable body, boolean repeating) {
         this(ticks, body, repeating, false);
      }

      private Task(int ticks, Runnable body, boolean repeating, boolean serverClock) {
         this.ticks = ticks;
         this.body = body;
         this.repeating = repeating;
         this.serverClock = serverClock;
         this.ceiling = ticks * 2 + 20;
      }

      public void cancel() {
         this.cancelled = true;
         TickTasks.TASKS.remove(this);
      }
   }
}
