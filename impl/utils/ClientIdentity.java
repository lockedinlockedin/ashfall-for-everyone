package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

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
public final class ClientIdentity {
   public static final String DEFAULT = "AshFall";
   public static final String USER_AGENT = "Minecraft/26.1.2";
   private static final String BRAND = "ashfall";
   private static volatile String name = "AshFall";
   private static volatile String logo = null;
   private static volatile boolean masked;
   private static volatile boolean aliasHoldsBrand;

   private ClientIdentity() {
   }

   public static String name() {
      return name;
   }

   public static void rename(String alias) {
      String trimmed = alias == null ? "" : alias.trim();
      name = trimmed.isEmpty() ? "AshFall" : trimmed;
      masked = !name.equals("AshFall");
      aliasHoldsBrand = masked && indexOfBrand(name, 0) >= 0;
   }

   public static void resetName() {
      rename(null);
   }

   public static boolean masked() {
      return masked;
   }

   public static String logo() {
      return logo;
   }

   public static void setLogo(String path) {
      logo = path != null && !path.isBlank() ? path : null;
   }

   public static void resetLogo() {
      logo = null;
   }

   public static String scrub(String text) {
      if (masked && text != null && text.length() >= "ashfall".length()) {
         int at = indexOfBrand(text, 0);
         if (at < 0) {
            return text;
         } else {
            StringBuilder out = new StringBuilder(text.length());
            int from = 0;
            boolean rewrote = false;

            while (at >= 0) {
               if (alreadyAliased(text, at)) {
                  at = indexOfBrand(text, at + 1);
               } else {
                  out.append(text, from, at).append(cased(text, at));
                  rewrote = true;
                  from = at + "ashfall".length();
                  at = indexOfBrand(text, from);
               }
            }

            return rewrote ? out.append(text, from, text.length()).toString() : text;
         }
      } else {
         return text;
      }
   }

   public static Component scrub(Component component) {
      return masked && component != null ? rebuild(component) : component;
   }

   private static Component rebuild(Component source) {
      MutableComponent out;
      if (source.getContents() instanceof PlainTextContents plain) {
         out = Component.literal(scrub(plain.text()));
      } else if (source.getContents() instanceof TranslatableContents translatable) {
         Object[] args = translatable.getArgs();
         Object[] scrubbed = new Object[args.length];

         for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            scrubbed[i] = arg instanceof Component component ? rebuild(component) : (arg instanceof String text ? scrub(text) : arg);
         }

         out = MutableComponent.create(new TranslatableContents(translatable.getKey(), scrub(translatable.getFallback()), scrubbed));
      } else {
         out = MutableComponent.create(source.getContents());
      }

      out.setStyle(source.getStyle());

      for (Component sibling : source.getSiblings()) {
         out.append(rebuild(sibling));
      }

      return out;
   }

   private static boolean alreadyAliased(String text, int at) {
      if (!aliasHoldsBrand) {
         return false;
      } else {
         int length = name.length();

         for (int start = Math.max(0, at - length + 1); start <= at; start++) {
            if (start + length >= at + "ashfall".length() && text.regionMatches(true, start, name, 0, length)) {
               return true;
            }
         }

         return false;
      }
   }

   private static int indexOfBrand(String text, int from) {
      int last = text.length() - "ashfall".length();

      for (int i = from; i <= last; i++) {
         if (text.regionMatches(true, i, "ashfall", 0, "ashfall".length())) {
            return i;
         }
      }

      return -1;
   }

   private static String cased(String text, int at) {
      boolean upper = true;
      boolean lower = true;

      for (int i = 0; i < "ashfall".length(); i++) {
         char c = text.charAt(at + i);
         if (Character.isUpperCase(c)) {
            lower = false;
         } else if (Character.isLowerCase(c)) {
            upper = false;
         }
      }

      if (upper) {
         return name.toUpperCase(Locale.ROOT);
      } else {
         return lower ? name.toLowerCase(Locale.ROOT) : name;
      }
   }
}
