package com.notmeower.client.impl.utils;

import com.mojang.blaze3d.systems.RenderSystem;
import com.notmeower.client.hooks.Presence;
import com.notmeower.client.impl.modules.misc.PrivacyModule;
import com.notmeower.client.impl.utils.TextHider.Glyph;
import com.notmeower.client.impl.utils.TextHider.Replacement;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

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
public final class TextHider {
   private static volatile Map<String, String> cached = Map.of();
   private static volatile List<Replacement> cachedReplacements = List.of();
   private static final TextHider.StringCache rewrittenStrings = new TextHider.StringCache();
   private static final int MAX_SEQUENCES = 2048;
   private static final Map<FormattedCharSequence, FormattedCharSequence> rewrittenSequences = new IdentityHashMap();
   private static long builtAt;
   private static final Map<Component, TextHider.CleanName> cleanNames = new IdentityHashMap();
   private static int generation;
   private static volatile TextHider.Needle[] needles = new TextHider.Needle[0];
   private static final TextHider.Scan SHARED = new TextHider.Scan();

   private static boolean onRenderThread() {
      return RenderSystem.isOnRenderThread();
   }

   private TextHider() {
   }

   public static boolean active() {
      return Presence.inert() ? false : !current().isEmpty() || PrivacyModule.hidingServerId();
   }

   public static Map<String, String> current() {
      long now = System.currentTimeMillis();
      if (now - builtAt >= 300L && onRenderThread()) {
         Map<String, String> map = new LinkedHashMap();
         PrivacyModule.collect(map);
         builtAt = now;
         if (map.equals(cached)) {
            return cached;
         } else {
            cached = map;
            List<Replacement> replacements = new ArrayList(map.size());
            List<TextHider.Needle> found = new ArrayList(map.size());
            map.entrySet()
               .stream()
               .sorted((a, b) -> Integer.compare(((String)b.getKey()).length(), ((String)a.getKey()).length()))
               .filter(entry -> !((String)entry.getKey()).isEmpty())
               .forEach(
                  entry -> {
                     replacements.add(
                        new Replacement(
                           Pattern.compile(
                              "(?i)(?<![a-z0-9_])"
                                 + alreadyPrefixed((String)entry.getKey(), (String)entry.getValue())
                                 + Pattern.quote((String)entry.getKey())
                                 + "(?![a-z0-9_])"
                           ),
                           (String)entry.getValue()
                        )
                     );
                     found.add(TextHider.Needle.of((String)entry.getKey()));
                  }
               );
            cachedReplacements = List.copyOf(replacements);
            needles = (TextHider.Needle[])found.toArray(new TextHider.Needle[0]);
            rewrittenStrings.clear();
            rewrittenSequences.clear();
            generation++;
            return map;
         }
      } else {
         return cached;
      }
   }

   private static String alreadyPrefixed(String key, String value) {
      return value.length() > key.length() && value.regionMatches(true, value.length() - key.length(), key, 0, key.length())
         ? "(?<!" + Pattern.quote(value.substring(0, value.length() - key.length())) + ")"
         : "";
   }

   public static int generation() {
      return generation;
   }

   public static String rewrite(String text) {
      if (text != null && !text.isEmpty() && active()) {
         String cachedText = rewrittenStrings.get(text);
         if (cachedText != null) {
            return cachedText;
         } else {
            String rewritten = mayMatch(text) ? PrivacyModule.serverIdRewrite(replaceAll(text, cached)) : text;
            rewrittenStrings.put(text, rewritten);
            return rewritten;
         }
      } else {
         return text;
      }
   }

   private static boolean mayMatch(String text) {
      TextHider.Scan scan = scan();

      int offset;
      try {
         scan.reset();
         offset = 0;
         int n = text.length();

         while (offset < n) {
            int codePoint = text.codePointAt(offset);
            if (!scan.accept(0, Style.EMPTY, codePoint)) {
               break;
            }

            offset += Character.charCount(codePoint);
         }

         offset = scan.hit;
      } finally {
         release(scan);
      }

      return (boolean)offset;
   }

   public static boolean knownClean(Component name, Object team) {
      if (!onRenderThread()) {
         return false;
      } else {
         TextHider.CleanName clean = (TextHider.CleanName)cleanNames.get(name);
         return clean != null && clean.team() == team && clean.generation() == generation;
      }
   }

   public static void rememberClean(Component name, Object team) {
      if (name != null && onRenderThread()) {
         if (cleanNames.size() >= 2048) {
            cleanNames.clear();
         }

         cleanNames.put(name, new TextHider.CleanName(team, generation));
      }
   }

   public static Component rewrite(Component component) {
      if (component == null) {
         return null;
      } else {
         Map<String, String> map = current();
         return map.isEmpty() && !PrivacyModule.hidingServerId() ? component : rewriteNode(component, map);
      }
   }

   public static FormattedCharSequence rewrite(FormattedCharSequence sequence) {
      if (sequence != null && active()) {
         boolean mine = onRenderThread();
         FormattedCharSequence cachedSequence = mine ? (FormattedCharSequence)rewrittenSequences.get(sequence) : null;
         if (cachedSequence != null) {
            return cachedSequence;
         } else {
            TextHider.Scan scan = scan();

            boolean possible;
            try {
               scan.reset();
               sequence.accept(scan);
               possible = scan.hit;
            } finally {
               release(scan);
            }

            if (!possible) {
               remember(mine, sequence, sequence);
               return sequence;
            } else {
               StringBuilder raw = new StringBuilder();
               sequence.accept((index, style, codePoint) -> {
                  raw.appendCodePoint(codePoint);
                  return true;
               });
               if (raw.isEmpty()) {
                  remember(mine, sequence, sequence);
                  return sequence;
               } else {
                  String original = raw.toString();
                  String rewritten = rewrite(original);
                  if (rewritten.equals(original)) {
                     remember(mine, sequence, sequence);
                     return sequence;
                  } else {
                     List<Glyph> glyphs = new ArrayList();
                     sequence.accept((index, style, codePoint) -> {
                        glyphs.add(new Glyph(style, codePoint));
                        return true;
                     });
                     if (glyphs.isEmpty()) {
                        remember(mine, sequence, sequence);
                        return sequence;
                     } else {
                        Style fallback = ((Glyph)glyphs.getLast()).style();
                        FormattedCharSequence result = sink -> {
                           int offset = 0;

                           for (int index = 0; offset < rewritten.length(); index++) {
                              int codePoint = rewritten.codePointAt(offset);
                              Style style = index < glyphs.size() ? ((Glyph)glyphs.get(index)).style() : fallback;
                              if (!sink.accept(index, style, codePoint)) {
                                 return false;
                              }

                              offset += Character.charCount(codePoint);
                           }

                           return true;
                        };
                        remember(mine, sequence, result);
                        return result;
                     }
                  }
               }
            }
         }
      } else {
         return sequence;
      }
   }

   private static void remember(boolean mine, FormattedCharSequence sequence, FormattedCharSequence rewritten) {
      if (mine) {
         remember(sequence, rewritten);
      }
   }

   private static void remember(FormattedCharSequence sequence, FormattedCharSequence rewritten) {
      if (rewrittenSequences.size() >= 2048) {
         rewrittenSequences.clear();
      }

      rewrittenSequences.put(sequence, rewritten);
   }

   private static Component rewriteNode(Component component, Map<String, String> map) {
      ComponentContents contents = component.getContents();
      boolean changed = false;
      if (contents instanceof PlainTextContents plain) {
         String replaced = rewrite(plain.text());
         if (!replaced.equals(plain.text())) {
            contents = PlainTextContents.create(replaced);
            changed = true;
         }
      }

      List<Component> siblings = component.getSiblings();
      List<Component> rewritten = null;

      for (int i = 0; i < siblings.size(); i++) {
         Component sibling = (Component)siblings.get(i);
         Component result = rewriteNode(sibling, map);
         if (result != sibling) {
            if (rewritten == null) {
               rewritten = new ArrayList(siblings);
            }

            rewritten.set(i, result);
            changed = true;
         }
      }

      if (!changed) {
         return component;
      } else {
         MutableComponent out = MutableComponent.create(contents).setStyle(component.getStyle());

         for (Component sibling : rewritten != null ? rewritten : siblings) {
            out.append(sibling);
         }

         return out;
      }
   }

   private static String replaceAll(String text, Map<String, String> map) {
      if (map.isEmpty()) {
         return text;
      } else {
         for (Replacement replacement : cachedReplacements) {
            text = replacement.pattern().matcher(text).replaceAll(Matcher.quoteReplacement(replacement.value()));
         }

         return text;
      }
   }

   private static TextHider.Scan scan() {
      TextHider.Scan scan = SHARED;
      if (!scan.inUse && onRenderThread()) {
         scan.inUse = true;
         return scan;
      } else {
         return new TextHider.Scan();
      }
   }

   private static void release(TextHider.Scan scan) {
      if (scan == SHARED) {
         scan.inUse = false;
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
   private record CleanName(Object team, int generation) {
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
   private record Needle(int[] folded, int[] fail) {
      static TextHider.Needle of(String alias) {
         int[] folded = alias.codePoints().map(TextHider.Scan::fold).toArray();
         int[] fail = new int[folded.length];
         int i = 1;

         for (int k = 0; i < folded.length; i++) {
            while (k > 0 && folded[i] != folded[k]) {
               k = fail[k - 1];
            }

            if (folded[i] == folded[k]) {
               k++;
            }

            fail[i] = k;
         }

         return new TextHider.Needle(folded, fail);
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
   private static final class Scan implements FormattedCharSink {
      private int[] matched = new int[0];
      private int back1 = -1;
      private int back2 = -1;
      private int back3 = -1;
      private int back4 = -1;
      private int back5 = -1;
      private boolean serverId;
      boolean hit;
      boolean inUse;

      void reset() {
         TextHider.Needle[] current = TextHider.needles;
         if (this.matched.length != current.length) {
            this.matched = new int[current.length];
         } else {
            Arrays.fill(this.matched, 0);
         }

         this.back1 = this.back2 = this.back3 = this.back4 = this.back5 = -1;
         this.serverId = PrivacyModule.hidingServerId();
         this.hit = false;
      }

      public boolean accept(int index, Style style, int codePoint) {
         int c = fold(codePoint);
         TextHider.Needle[] current = TextHider.needles;

         for (int n = 0; n < current.length; n++) {
            int[] folded = current[n].folded();
            int k = this.matched[n];

            while (k > 0 && c != folded[k]) {
               k = current[n].fail()[k - 1];
            }

            if (c == folded[k]) {
               k++;
            }

            if (k == folded.length) {
               this.hit = true;
               return false;
            }

            this.matched[n] = k;
         }

         if (this.serverId && c >= 48 && c <= 57 && this.serverIdCouldStart()) {
            this.hit = true;
            return false;
         } else {
            this.back5 = this.back4;
            this.back4 = this.back3;
            this.back3 = this.back2;
            this.back2 = this.back1;
            this.back1 = c;
            return true;
         }
      }

      private boolean serverIdCouldStart() {
         if (this.back1 == 109) {
            return !alphanumeric(this.back2);
         } else if (this.back1 == 97 && this.back2 == 103 && this.back3 == 101 && this.back4 == 109) {
            return !alphanumeric(this.back5);
         } else {
            return this.back1 == 105 && this.back2 == 110 && this.back3 == 105 && this.back4 == 109 ? !alphanumeric(this.back5) : false;
         }
      }

      private static boolean alphanumeric(int folded) {
         return folded >= 97 && folded <= 122 || folded >= 48 && folded <= 57;
      }

      static int fold(int codePoint) {
         return Character.toLowerCase(Character.toUpperCase(codePoint));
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
   private static final class StringCache {
      private static final int SLOTS = 4096;
      private final TextHider.StringCache.Entry[] slots = new TextHider.StringCache.Entry[4096];

      private static int slot(String text) {
         int h = text.hashCode();
         h ^= h >>> 16;
         h *= 2146121005;
         h ^= h >>> 15;
         return h & 4095;
      }

      String get(String text) {
         TextHider.StringCache.Entry entry = this.slots[slot(text)];
         return entry != null && entry.key().equals(text) ? entry.value() : null;
      }

      void put(String text, String rewritten) {
         this.slots[slot(text)] = new TextHider.StringCache.Entry(text, rewritten);
      }

      void clear() {
         Arrays.fill(this.slots, null);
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
      private record Entry(String key, String value) {
      }
   }
}
