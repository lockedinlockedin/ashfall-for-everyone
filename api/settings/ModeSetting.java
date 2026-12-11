package com.notmeower.client.api.settings;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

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
public class ModeSetting extends Setting<String> {
   private List<String> modes;
   private transient Supplier<String[]> shown;

   public ModeSetting(String name, String value, String... modes) {
      super(name, value);
      this.modes = List.of(modes);
   }

   public ModeSetting shownOptions(Supplier<String[]> visible) {
      this.shown = visible;
      return this;
   }

   public void setValue(String value) {
      if (this.modes.contains(value)) {
         super.setValue(value);
      }
   }

   public String get() {
      return this.getValue();
   }

   public int index() {
      return this.getModes().indexOf(this.getValue());
   }

   public int count() {
      return this.getModes().size();
   }

   public String[] options() {
      return this.shown == null ? (String[])this.modes.toArray(new String[0]) : (String[])this.shown.get();
   }

   public boolean is(String v) {
      return this.getValue().equals(v);
   }

   public void next() {
      List<String> offered = this.getModes();
      if (!offered.isEmpty()) {
         int index = offered.indexOf(this.getValue()) + 1;
         this.setValue((String)offered.get(index >= offered.size() ? 0 : index));
      }
   }

   public void prev() {
      List<String> offered = this.getModes();
      if (!offered.isEmpty()) {
         int index = offered.indexOf(this.getValue()) - 1;
         this.setValue((String)offered.get(index < 0 ? offered.size() - 1 : index));
      }
   }

   public List<String> getModes() {
      return this.shown == null ? this.modes : Arrays.asList((String[])this.shown.get());
   }

   public List<String> allModes() {
      return this.modes;
   }
}
