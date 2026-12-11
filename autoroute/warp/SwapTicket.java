package com.notmeower.client.autoroute.warp;

import com.notmeower.client.autoroute.warp.SwapTicket.Request;
import com.notmeower.client.impl.utils.SilentSwap;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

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
public final class SwapTicket {
   static final int DROPPED_AFTER_TICKS = 10;
   private final List<Request> waiting = new ArrayList();
   private long agedAt = Long.MIN_VALUE;

   public boolean request(Integer slot, String reason, Runnable work) {
      if (slot == null) {
         return false;
      } else {
         Request request = new Request(work);
         this.waiting.add(request);
         SilentSwap.useSlot(slot, reason, () -> {
            if (this.waiting.remove(request)) {
               request.work.run();
            }
         });
         return true;
      }
   }

   public boolean waiting() {
      return !this.waiting.isEmpty();
   }

   public boolean dropped() {
      if (this.waiting.isEmpty()) {
         return false;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         long now = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : Long.MIN_VALUE;
         if (now != Long.MIN_VALUE && now == this.agedAt) {
            return false;
         } else {
            this.agedAt = now;
            boolean lost = false;

            for (Request request : this.waiting) {
               if (++request.age > 10) {
                  lost = true;
               }
            }

            if (lost) {
               this.waiting.clear();
            }

            return lost;
         }
      }
   }

   public void forget() {
      this.waiting.clear();
   }
}
