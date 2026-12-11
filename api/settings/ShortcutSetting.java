package com.notmeower.client.api.settings;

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
public class ShortcutSetting extends StringSetting {
   private final KeybindSetting bind;
   private final Runnable remove;

   public ShortcutSetting(String name, KeybindSetting bind, Runnable remove) {
      super(name, "");
      this.bind = bind;
      this.remove = remove;
   }

   public KeybindSetting bind() {
      return this.bind;
   }

   public boolean filled() {
      return !this.get().isBlank() || this.bind.isBound();
   }

   public void remove() {
      this.remove.run();
   }
}
