package com.notmeower.client.api.settings;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.function.BooleanSupplier;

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
public class ActionSetting extends Setting<Void> {
   private final String button;
   private final Runnable action;
   private BooleanSupplier armed;

   public ActionSetting(String name, String button, Runnable action) {
      super(name, null);
      this.button = button;
      this.action = action;
   }

   public ActionSetting armedWhen(BooleanSupplier condition) {
      this.armed = condition;
      return this;
   }

   public boolean armed() {
      return this.armed == null || this.armed.getAsBoolean();
   }

   public String button() {
      return this.button;
   }

   public void run() {
      if (this.armed()) {
         this.action.run();
      }
   }
}
