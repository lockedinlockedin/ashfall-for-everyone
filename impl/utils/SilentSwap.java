package com.notmeower.client.impl.utils;

import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.SilentSwap.Waiting;
import com.notmeower.client.mixin.AccessorInventory;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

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
public final class SilentSwap {
   private static final Integer IDLE = -1;
   private static volatile Integer currentSlot;
   private static Integer scheduledSwap = IDLE;
   private static Runnable callback;
   private static Runnable scheduledDropped;
   private static final int QUEUE_DEPTH = 4;
   private static final ArrayDeque<Waiting> queued = new ArrayDeque();
   private static final int QUEUE_LIFETIME_TICKS = 4;
   private static long tick;
   private static long appliedTick = Long.MIN_VALUE;
   private static boolean drivenThisTick;
   private static String scheduledCaller = "";
   private static String scheduledReason = "";

   private SilentSwap() {
   }

   public static Integer currentSlot() {
      return currentSlot;
   }

   public static boolean free() {
      return IDLE.equals(scheduledSwap) && queued.isEmpty();
   }

   public static String holder() {
      return IDLE.equals(scheduledSwap) ? "nobody" : scheduledCaller + " doing " + scheduledReason;
   }

   public static boolean isSilent() {
      return currentSlot != null;
   }

   public static boolean useSlot(Integer slot, String reason, Runnable callback) {
      return useSlot(slot, reason, callback, null);
   }

   public static boolean useSlot(Integer slot, String reason, Runnable callback, Runnable dropped) {
      return slot != null && scheduleSwap(slot, "autoroute", reason, callback, dropped);
   }

   public static int originalSlot() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self == null ? 0 : ((AccessorInventory)self.getInventory()).ashfall$selected();
   }

   public static ItemStack originalStack() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self == null ? ItemStack.EMPTY : self.getInventory().getItem(originalSlot());
   }

   public static boolean scheduleSwap(int slot, String caller, String reason, Runnable callback) {
      return scheduleSwap(slot, caller, reason, callback, null);
   }

   public static boolean scheduleSwap(int slot, String caller, String reason, Runnable callback, Runnable dropped) {
      if (slot < 0 || slot >= 9) {
         return false;
      } else if (IDLE.equals(scheduledSwap) && queued.isEmpty()) {
         scheduledSwap = slot;
         scheduledCaller = caller;
         scheduledReason = reason;
         SilentSwap.callback = callback;
         scheduledDropped = dropped;
         return true;
      } else if (queued.size() < 4) {
         queued.addLast(new Waiting(slot, caller, reason, callback, dropped, tick));
         return true;
      } else {
         String clash = "[" + scheduledCaller + "] doing " + scheduledReason + ", " + queued.size() + " more waiting, so " + caller + " could not " + reason;
         Logger.warn(clash);
         RouteWatch.note("DROPPED — " + clash);
         notifyDropped(dropped);
         return false;
      }
   }

   private static void promoteQueued() {
      if (!queued.isEmpty()) {
         queued.removeIf(waiting -> {
            if (tick - waiting.askedTick() <= 4L) {
               return false;
            } else {
               RouteWatch.note("DROPPED — [" + waiting.caller() + "] waited too long to " + waiting.reason());
               notifyDropped(waiting.dropped());
               return true;
            }
         });
         if (IDLE.equals(scheduledSwap)) {
            Waiting next = (Waiting)queued.pollFirst();
            if (next != null) {
               scheduledSwap = next.slot();
               scheduledCaller = next.caller();
               scheduledReason = next.reason();
               callback = next.callback();
               scheduledDropped = next.dropped();
            }
         }
      }
   }

   private static void notifyDropped(Runnable dropped) {
      if (dropped != null) {
         try {
            dropped.run();
         } catch (RuntimeException var2) {
            Logger.error("silent swap: a dropped-request callback threw error=" + var2);
         }
      }
   }

   public static void afterSlotSwapped() {
      if (!IDLE.equals(scheduledSwap)) {
         currentSlot = scheduledSwap;
         scheduledSwap = IDLE;
         scheduledDropped = null;
         if (currentSlot != null) {
            appliedTick = tick;
         }

         if (callback != null) {
            Runnable pending = callback;
            callback = null;
            pending.run();
         }
      }
   }

   public static void applyPending() {
      promoteQueued();
      if (!IDLE.equals(scheduledSwap)) {
         afterSlotSwapped();
      }
   }

   public static void onTick() {
      drivenThisTick = true;
      promoteQueued();
      if (currentSlot == null || appliedTick != tick) {
         if (IDLE.equals(scheduledSwap) && currentSlot != null) {
            scheduledSwap = null;
         }

         afterSlotSwapped();
      }
   }

   public static void afterPreTick() {
      if (drivenThisTick) {
         drivenThisTick = false;
         promoteQueued();
         if (!IDLE.equals(scheduledSwap) && currentSlot == null) {
            afterSlotSwapped();
         }
      } else {
         onTick();
         drivenThisTick = false;
      }

      tick++;
   }

   public static void reset() {
      List<Runnable> owed = new ArrayList();
      StringBuilder lost = new StringBuilder();
      if (!IDLE.equals(scheduledSwap) && scheduledSwap != null) {
         lost.append(scheduledReason);
         if (scheduledDropped != null) {
            owed.add(scheduledDropped);
         }
      }

      for (Waiting waiting : queued) {
         lost.append(lost.isEmpty() ? "" : ", ").append(waiting.reason());
         if (waiting.dropped() != null) {
            owed.add(waiting.dropped());
         }
      }

      currentSlot = null;
      scheduledSwap = IDLE;
      callback = null;
      scheduledDropped = null;
      appliedTick = Long.MIN_VALUE;
      scheduledCaller = "";
      scheduledReason = "";
      drivenThisTick = false;
      queued.clear();
      if (!lost.isEmpty()) {
         Logger.info("silent swap: reset dropped pending=[" + lost + "]");
      }

      for (Runnable dropped : owed) {
         notifyDropped(dropped);
      }
   }
}
