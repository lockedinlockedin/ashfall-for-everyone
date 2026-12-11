package com.notmeower.client.api.settings;

import com.notmeower.client.commons.Dev;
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
public class BooleanSetting extends Setting<Boolean> {
   private boolean devOnly;

   public BooleanSetting(String name, boolean value) {
      super(name, value);
   }

   public boolean get() {
      return this.devOnly && !Dev.on() ? false : this.getValue();
   }

   public void set(boolean v) {
      this.setValue(v);
   }

   public void toggle() {
      this.setValue(!this.getValue());
   }

   public BooleanSetting devOnly() {
      this.devOnly = true;
      return this;
   }

   @Override
   public boolean visible() {
      return (!this.devOnly || Dev.on()) && super.visible();
   }
}
