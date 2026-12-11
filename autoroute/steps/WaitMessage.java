package com.notmeower.client.autoroute.steps;

import com.notmeower.client.autoroute.api.WaitStep;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;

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
public final class WaitMessage extends WaitStep {
   private final String needle;
   private final boolean ignoreCase;

   public WaitMessage(String needle, boolean ignoreCase) {
      super(0L, null, 0L, false, 0L);
      this.needle = needle;
      this.ignoreCase = ignoreCase;
   }

   public String needle() {
      return this.needle;
   }

   public boolean offer(String plainMessage) {
      boolean hit = this.ignoreCase ? plainMessage.toLowerCase(Locale.ROOT).contains(this.needle.toLowerCase(Locale.ROOT)) : plainMessage.contains(this.needle);
      if (hit) {
         this.skip();
      }

      return hit;
   }

   @Override
   public String describe() {
      return "waitmsg \"" + this.needle + "\"";
   }
}
