package com.notmeower.client.impl.modules.dungeons;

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
final class TripGuard {
   static final double GAIN = 4.0;
   static final int WINDOW = 160;
   private String key;
   private long done;
   private double mark;
   private long since;

   boolean stalled(long now, String key, long done, double left, boolean counting, boolean paused) {
      if (key == null || paused || !key.equals(this.key) || done != this.done) {
         this.key = key;
         this.done = done;
         this.mark = left;
         this.since = now;
         return false;
      } else if (Double.isNaN(left)) {
         return false;
      } else if (!Double.isNaN(this.mark) && !(left < this.mark - 4.0)) {
         if (counting && now - this.since >= 160L) {
            this.key = null;
            return true;
         } else {
            return false;
         }
      } else {
         this.mark = left;
         this.since = now;
         return false;
      }
   }

   void reset() {
      this.key = null;
   }
}
