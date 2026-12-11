package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;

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
public final class Emoji {
   private static final String PATH = "/assets/ashfall/emoji.txt";
   public static final String EMOJI_PRESENTATION = "️";
   private static Map<String, String> byName;
   private static Map<String, String> canonical;

   private Emoji() {
   }

   private static boolean nameChar(char c) {
      return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '+' || c == '-';
   }

   public static synchronized Map<String, String> table() {
      if (byName == null) {
         load();
      }

      return byName;
   }

   public static String of(String name) {
      return (String)table().get(name.toLowerCase(Locale.ROOT));
   }

   public static String display(String name) {
      String glyph = of(name);
      if (glyph == null) {
         return null;
      } else {
         return glyph.endsWith("️") ? glyph : glyph + "️";
      }
   }

   public static int tokenStart(String line, int cursor) {
      if (line != null && cursor > 0 && cursor <= line.length()) {
         int i = cursor;

         while (i > 0 && nameChar(line.charAt(i - 1))) {
            i--;
         }

         if (i != 0 && line.charAt(i - 1) == ':') {
            int colon = i - 1;
            return colon > 0 && nameChar(line.charAt(colon - 1)) ? -1 : colon;
         } else {
            return -1;
         }
      } else {
         return -1;
      }
   }

   public static List<String> matching(String partial, int limit) {
      String needle = partial.toLowerCase(Locale.ROOT);
      List<String> out = new ArrayList();
      if (table().containsKey(needle)) {
         out.add(needle);
      }

      List<String> word = new ArrayList();
      List<String> anywhere = new ArrayList();

      for (Map$Entry<String, String> entry : table().entrySet()) {
         String name = entry.getKey();
         if (!name.equals(needle) && name.equals(canonical.get(entry.getValue()))) {
            if (name.startsWith(needle)) {
               if (out.size() < limit) {
                  out.add(name);
               }
            } else if (wordStartsWith(name, needle)) {
               word.add(name);
            } else if (name.contains(needle)) {
               anywhere.add(name);
            }
         }
      }

      for (String name : word) {
         if (out.size() >= limit) {
            return out;
         }

         out.add(name);
      }

      for (String name : anywhere) {
         if (out.size() >= limit) {
            return out;
         }

         out.add(name);
      }

      return out;
   }

   private static boolean wordStartsWith(String name, String needle) {
      for (int i = name.indexOf(95); i >= 0; i = name.indexOf(95, i + 1)) {
         if (name.startsWith(needle, i + 1)) {
            return true;
         }
      }

      return false;
   }

   public static String render(String message) {
      if (message != null && message.indexOf(58) >= 0) {
         StringBuilder out = new StringBuilder(message.length());
         int i = 0;

         while (i < message.length()) {
            char c = message.charAt(i);
            if (c != ':') {
               out.append(c);
               i++;
            } else {
               int end = i + 1;

               while (end < message.length() && nameChar(message.charAt(end))) {
                  end++;
               }

               String glyph = end < message.length() && message.charAt(end) == ':' && end > i + 1 ? of(message.substring(i + 1, end)) : null;
               if (glyph == null) {
                  out.append(c);
                  i++;
               } else {
                  out.append(glyph);
                  if (!glyph.endsWith("️")) {
                     out.append("️");
                  }

                  i = end + 1;
               }
            }
         }

         return out.toString();
      } else {
         return message;
      }
   }

   public static Emoji.Shown shown(String value, int cursor, int from, int to) {
      int[] cuts = from >= 0 && to >= 0 ? new int[]{0, Math.min(from, to), Math.max(from, to), cursor, value.length()} : new int[]{0, cursor, value.length()};
      Arrays.sort(cuts);
      StringBuilder shown = new StringBuilder(value.length());
      int caret = 0;
      int start = 0;
      int end = 0;

      for (int i = 0; i + 1 < cuts.length; i++) {
         if (cuts[i + 1] > cuts[i]) {
            shown.append(render(value.substring(cuts[i], cuts[i + 1])));
         }

         int at = shown.length();
         if (cuts[i + 1] == cursor) {
            caret = at;
         }

         if (cuts[i + 1] == from) {
            start = at;
         }

         if (cuts[i + 1] == to) {
            end = at;
         }
      }

      return new Emoji.Shown(shown.toString(), caret, start, end);
   }

   private static boolean preferred(String candidate, String current) {
      if (current == null) {
         return true;
      } else {
         boolean candidateLetter = startsWithLetter(candidate);
         if (candidateLetter != startsWithLetter(current)) {
            return candidateLetter;
         } else {
            int candidateLength = candidate.length() - underscores(candidate);
            int currentLength = current.length() - underscores(current);
            if (candidateLength != currentLength) {
               return candidateLength < currentLength;
            } else {
               int candidateUnderscores = underscores(candidate);
               int currentUnderscores = underscores(current);
               return candidateUnderscores != currentUnderscores ? candidateUnderscores > currentUnderscores : candidate.compareTo(current) < 0;
            }
         }
      }
   }

   private static boolean startsWithLetter(String name) {
      return !name.isEmpty() && name.charAt(0) >= 'a' && name.charAt(0) <= 'z';
   }

   private static int underscores(String name) {
      int count = 0;

      for (int i = 0; i < name.length(); i++) {
         if (name.charAt(i) == '_') {
            count++;
         }
      }

      return count;
   }

   private static void load() {
      byName = new LinkedHashMap();
      canonical = new HashMap();

      try {
         InputStream in = AssetPack.open("/assets/ashfall/emoji.txt");

         label70: {
            try {
               if (in == null) {
                  Logger.error("emoji table missing from the jar at /assets/ashfall/emoji.txt");
                  break label70;
               }

               BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));

               String line;
               while ((line = reader.readLine()) != null) {
                  int tab = line.indexOf(9);
                  if (tab > 0 && tab != line.length() - 1) {
                     String name = line.substring(0, tab);
                     String glyph = line.substring(tab + 1);
                     byName.put(name, glyph);
                     if (preferred(name, (String)canonical.get(glyph))) {
                        canonical.put(glyph, name);
                     }
                  }
               }
            } catch (Throwable var7) {
               if (in != null) {
                  try {
                     in.close();
                  } catch (Throwable var6) {
                     var7.addSuppressed(var6);
                  }
               }

               throw var7;
            }

            if (in != null) {
               in.close();
            }

            return;
         }

         if (in != null) {
            in.close();
         }
      } catch (Exception var8) {
         Logger.error("emoji table unreadable: " + var8);
      }
   }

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
   public record Shown(String text, int caret, int from, int to) {
   }
}
