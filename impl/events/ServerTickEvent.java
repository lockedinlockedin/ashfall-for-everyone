package com.notmeower.client.impl.events;

import com.notmeower.client.api.events.Event;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public class ServerTickEvent extends Event {
   private final int id;
   private final long arrivedNanos;

   public ServerTickEvent(int id) {
      this(id, System.nanoTime());
   }

   public ServerTickEvent(int id, long arrivedNanos) {
      this.id = id;
      this.arrivedNanos = arrivedNanos;
   }

   public int getId() {
      return this.id;
   }

   public long getArrivedNanos() {
      return this.arrivedNanos;
   }
}
