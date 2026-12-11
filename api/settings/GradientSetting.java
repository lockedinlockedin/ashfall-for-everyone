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
public class GradientSetting extends Setting<String> {
   private String decodedFrom;
   private int decodedFirst;
   private int decodedSecond;

   public GradientSetting(String name, int first, int second) {
      super(name, encode(first, second));
   }

   private void decodeIfMoved() {
      String value = this.getValue();
      if (value != this.decodedFrom) {
         this.decodedFirst = decode(value, 0, -1);
         this.decodedSecond = decode(value, 1, -1);
         this.decodedFrom = value;
      }
   }

   public int first() {
      this.decodeIfMoved();
      return this.decodedFirst;
   }

   public int second() {
      this.decodeIfMoved();
      return this.decodedSecond;
   }

   public int get(int slot) {
      return slot == 0 ? this.first() : this.second();
   }

   public void set(int slot, int argb) {
      if (slot == 0) {
         this.setValue(encode(argb, this.second()));
      } else {
         this.setValue(encode(this.first(), argb));
      }
   }

   private static String encode(int first, int second) {
      return String.format("%08X/%08X", first, second);
   }

   private static int decode(String value, int index, int fallback) {
      if (value == null) {
         return fallback;
      } else {
         String[] parts = value.split("/");
         if (index >= parts.length) {
            return fallback;
         } else {
            try {
               return (int)Long.parseLong(parts[index].trim(), 16);
            } catch (NumberFormatException var5) {
               return fallback;
            }
         }
      }
   }

   public static int parseHex(String text, int fallback) {
      if (text == null) {
         return fallback;
      } else {
         String hex = text.trim();
         if (hex.startsWith("#")) {
            hex = hex.substring(1);
         }

         if (hex.length() != 6 && hex.length() != 8) {
            return fallback;
         } else {
            try {
               long value = Long.parseLong(hex, 16);
               return hex.length() == 6 ? (int)(4278190080L | value) : (int)value;
            } catch (NumberFormatException var5) {
               return fallback;
            }
         }
      }
   }

   public static boolean isCompleteHex(String text) {
      if (text == null) {
         return false;
      } else {
         String hex = text.startsWith("#") ? text.substring(1) : text;
         return hex.length() == 6 || hex.length() == 8;
      }
   }

   public static String hex(int argb) {
      return String.format("#%06X", argb & 16777215);
   }
}
