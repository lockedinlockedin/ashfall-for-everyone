package com.notmeower.client.autoroute;

import com.notmeower.client.autoroute.PickupTracker.Pickup;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.world.phys.Vec3;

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
public final class PickupTracker {
   private static final long WINDOW_MS = 1000L;
   private static final double RANGE = 6.0;
   private static final Deque<Pickup> RECENT = new ArrayDeque();

   private PickupTracker() {
   }

   public static synchronized void record(long now, Vec3 where) {
      RECENT.addLast(new Pickup(now, where));
      prune(now);
   }

   public static synchronized boolean consumeRecentNear(long now, Vec3 player) {
      prune(now);

      for (Pickup pickup : RECENT) {
         if (pickup.where().distanceToSqr(player) <= 36.0) {
            RECENT.remove(pickup);
            return true;
         }
      }

      return false;
   }

   public static synchronized void clear() {
      RECENT.clear();
   }

   private static void prune(long now) {
      while (!RECENT.isEmpty() && now - ((Pickup)RECENT.peekFirst()).at() > 1000L) {
         RECENT.removeFirst();
      }
   }
}
