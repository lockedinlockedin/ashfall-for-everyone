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
public class StringSetting extends Setting<String> {
   private transient boolean selected;

   public StringSetting(String name, String value) {
      super(name, value);
   }

   public String get() {
      return this.getValue();
   }

   public void set(String v) {
      this.setValue(v);
      this.selected = false;
   }

   public void selectAll() {
      this.selected = !this.getValue().isEmpty();
   }

   public boolean hasSelection() {
      return this.selected;
   }

   public void clearSelection() {
      this.selected = false;
   }

   public void append(char c) {
      String base = this.selected ? "" : this.getValue();
      this.selected = false;
      this.setValue(base + c);
   }

   public void backspace() {
      if (this.selected) {
         this.selected = false;
         this.setValue("");
      } else {
         String v = this.getValue();
         if (!v.isEmpty()) {
            this.setValue(v.substring(0, v.length() - 1));
         }
      }
   }

   public void insert(String text) {
      if (text != null && !text.isEmpty()) {
         StringBuilder clean = new StringBuilder(text.length());
         text.codePoints().forEach(point -> {
            if (point >= 32 && point != 127) {
               clean.appendCodePoint(point);
            }
         });
         if (!clean.isEmpty()) {
            String base = this.selected ? "" : this.getValue();
            this.selected = false;
            this.setValue(base + clean);
         }
      }
   }

   public void clear() {
      this.setValue("");
      this.selected = false;
   }
}
