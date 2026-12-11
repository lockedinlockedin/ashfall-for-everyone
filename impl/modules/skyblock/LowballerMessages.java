package com.notmeower.client.impl.modules.skyblock;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.SafeFiles;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
public final class LowballerMessages {
   private final Map<LowballerMessages.Kind, List<String>> lists = new EnumMap(LowballerMessages.Kind.class);
   private FileTime loadedAt;
   private int version;
   private static final Map<LowballerMessages.Kind, List<String>> OLD_DEFAULTS = Map.of(
      LowballerMessages.Kind.ADS,
      List.of(
         "/visit {username} Lowballing #b Purse | 20% on skins/dyes | 10-15% everything else",
         "Lowballing #b | taking most items | /visit {username}",
         "Hi! /visit {username} Lowballing #b purse"
      ),
      LowballerMessages.Kind.REPLIES,
      List.of("I'll be right with you!", "On my way!", "Just a sec!", "Be right over!", "Coming your way!"),
      LowballerMessages.Kind.WORDS,
      List.of("pls", "ty", "quick", "now", "online"),
      LowballerMessages.Kind.ENDINGS,
      List.of("!", "!!", ".", "ty")
   );

   LowballerMessages() {
      for (LowballerMessages.Kind kind : LowballerMessages.Kind.values()) {
         this.lists.put(kind, new ArrayList());
      }
   }

   public List<String> get(LowballerMessages.Kind kind) {
      return Collections.unmodifiableList((List)this.lists.get(kind));
   }

   public int version() {
      return this.version;
   }

   public void set(LowballerMessages.Kind kind, int index, String text) {
      String clean = clean(text);
      List<String> list = (List<String>)this.lists.get(kind);
      if (!clean.isEmpty() && index >= 0 && index < list.size() && !((String)list.get(index)).equals(clean)) {
         list.set(index, clean);
         this.changed();
      }
   }

   public boolean insert(LowballerMessages.Kind kind, int index, String text) {
      String clean = clean(text);
      List<String> list = (List<String>)this.lists.get(kind);
      if (!clean.isEmpty() && !list.contains(clean)) {
         list.add(Math.max(0, Math.min(index, list.size())), clean);
         this.changed();
         return true;
      } else {
         return false;
      }
   }

   public String remove(LowballerMessages.Kind kind, int index) {
      List<String> list = (List<String>)this.lists.get(kind);
      if (index >= 0 && index < list.size()) {
         String removed = (String)list.remove(index);
         this.changed();
         return removed;
      } else {
         return null;
      }
   }

   public int addDefaults(LowballerMessages.Kind kind) {
      List<String> list = (List<String>)this.lists.get(kind);
      int added = 0;

      for (String line : defaults(kind)) {
         if (!list.contains(line)) {
            list.add(line);
            added++;
         }
      }

      if (added > 0) {
         this.changed();
      }

      return added;
   }

   private void changed() {
      this.version++;
      this.save();
   }

   private static String clean(String text) {
      return text == null ? "" : text.replace('\r', ' ').replace('\n', ' ').strip();
   }

   static Path file() {
      return ConfigPaths.skyblock("lowballer").resolve("messages.json");
   }

   boolean reloadIfChanged() {
      Path file = file();

      try {
         if (Files.exists(file, new LinkOption[0])) {
            FileTime modified = Files.getLastModifiedTime(file);
            if (modified.equals(this.loadedAt)) {
               return false;
            } else {
               this.loadedAt = modified;
               JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
               boolean upgraded = false;

               for (LowballerMessages.Kind kind : LowballerMessages.Kind.values()) {
                  List<String> read = strings(root, kind.key);
                  if (read.equals(OLD_DEFAULTS.get(kind))) {
                     read = defaults(kind);
                     upgraded = true;
                  }

                  ((List)this.lists.get(kind)).clear();
                  ((List)this.lists.get(kind)).addAll(read);
               }

               this.version++;
               if (upgraded) {
                  this.save();
               }

               Logger.info(
                  "lowballer: list loaded ads="
                     + ((List)this.lists.get(LowballerMessages.Kind.ADS)).size()
                     + " replies="
                     + ((List)this.lists.get(LowballerMessages.Kind.REPLIES)).size()
                     + " upgraded="
                     + upgraded
               );
               return true;
            }
         } else {
            for (LowballerMessages.Kind kind : LowballerMessages.Kind.values()) {
               ((List)this.lists.get(kind)).clear();
               ((List)this.lists.get(kind)).addAll(defaults(kind));
            }

            this.version++;
            this.save();
            return true;
         }
      } catch (RuntimeException | IOException var10) {
         Logger.error("lowballer: list unreadable file=" + file + " error=" + var10.getMessage());
         return false;
      }
   }

   private void save() {
      Path file = file();
      JsonObject root = new JsonObject();

      for (LowballerMessages.Kind kind : LowballerMessages.Kind.values()) {
         root.add(kind.key, array((List<String>)this.lists.get(kind)));
      }

      try {
         Files.createDirectories(file.getParent());
         SafeFiles.write(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root));
         this.loadedAt = Files.getLastModifiedTime(file);
      } catch (IOException var7) {
         Logger.error("lowballer: list not saved file=" + file + " error=" + var7.getMessage());
      }
   }

   private static List<String> strings(JsonObject root, String key) {
      List<String> out = new ArrayList();
      if (root.has(key) && root.get(key).isJsonArray()) {
         for (JsonElement element : root.getAsJsonArray(key)) {
            String text = clean(element.getAsString());
            if (!text.isEmpty() && !out.contains(text)) {
               out.add(text);
            }
         }
      }

      return out;
   }

   private static JsonArray array(List<String> values) {
      JsonArray out = new JsonArray();

      for (String value : values) {
         out.add(value);
      }

      return out;
   }

   public static double alike(String a, String b) {
      Set<String> left = words(a);
      Set<String> right = words(b);
      if (left.isEmpty() && right.isEmpty()) {
         return 1.0;
      } else {
         Set<String> union = new HashSet(left);
         union.addAll(right);
         left.retainAll(right);
         return (double)left.size() / union.size();
      }
   }

   private static Set<String> words(String line) {
      Set<String> out = new HashSet();

      for (String word : line.toLowerCase(Locale.ROOT).split("[^a-z0-9#{}]+")) {
         if (!word.isEmpty()) {
            out.add(word);
         }
      }

      return out;
   }

   public static List<String> defaults(LowballerMessages.Kind kind) {
      return switch (kind) {
         case ADS -> List.of(
            "./visit {username} Lowballing #b Purse | 20% on skins/dyes | 10-15% everything else",
            "Lowballing #b | taking most items | /visit {username}",
            "Hi! /visit {username} Lowballing #b purse",
            "LOWBALLING | #b | fast deals | /visit {username}",
            "Need coins fast? I'm lowballing with #b - /visit {username}",
            "/visit {username} buying almost anything, #b to spend",
            "Selling something? I pay instantly, #b purse, /visit {username}",
            "Lowballer online with #b | armor, weapons, pets, books | /visit {username}",
            "Paying out on the spot, #b ready - /visit {username}",
            "/visit {username} for a quick sale | lowballing #b",
            "Got stuff you don't use? I'll take it off your hands, #b ready | /visit {username}",
            "Buying your junk and your good stuff | #b purse | /visit {username}",
            "Swapping my coins for your gear | #b available | /visit {username}",
            "#b purse lowballing, no item too small | /visit {username}",
            "/visit {username} - lowballing #b, offers in seconds",
            "Want coins now instead of waiting on the AH? #b purse | /visit {username}",
            "Skip the AH wait, sell to me | #b | /visit {username}",
            "Lowballing every item, #b to spend, /visit {username} :)",
            "Hey hub! Lowballing with #b, come /visit {username}",
            "Paying coins for pets, gear and dyes | #b purse | /visit {username}",
            "/visit {username} if you need quick coins, #b purse",
            "Fast and fair lowballs | #b | /visit {username}",
            "Lowballer here with #b. Bring anything. /visit {username}",
            "Clearing out your inventory? I'm buying, #b purse, /visit {username}",
            "Buying items for coins right now | /visit {username} | #b",
            "Lowballing #b - weapons, armor, accessories, pets | /visit {username}",
            "Need a quick flip? I'll buy it | #b purse | /visit {username}",
            "/visit {username} lowballing with #b, trades take a minute",
            "Taking offers on anything you're selling | #b | /visit {username}",
            "No waiting around, I pay right away | #b | /visit {username}",
            "Big lowball purse: #b | come trade | /visit {username}",
            "Sell me your stuff for instant coins | #b | /visit {username}",
            "Around all day with #b, /visit {username} to sell",
            "Quick trades for coins, #b ready to go, /visit {username}",
            "Buying anything sellable | #b purse | /visit {username} now",
            "Short on coins? Trade me | #b | /visit {username}",
            "Lowballing with #b, pets and dyes welcome, /visit {username}",
            "/visit {username} and get paid today, #b on hand",
            "Online and buying | #b | /visit {username}",
            "Every visitor gets an offer | #b | /visit {username}"
         );
         case REPLIES -> List.of(
            "I'll be right with you!",
            "On my way!",
            "Just a sec!",
            "Be right over!",
            "Coming your way!",
            "hey {visitor}, one sec!",
            "be there in a moment",
            "omw {visitor}",
            "Thanks for visiting, coming now!",
            "Give me a second, coming!",
            "hi {visitor}! be right there",
            "Coming! Have your items ready",
            "heading over now",
            "Thanks {visitor}, be right there",
            "Almost there!",
            "sec, on my way",
            "coming to you now"
         );
         case WORDS -> List.of("pls", "ty", "quick", "now", "online", "fast", "rn", "today", "fast trades", "hmu");
         case ENDINGS -> List.of("!", "!!", ".", "ty", ":)", ":D", "!!!", "ty!");
      };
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
   public static enum Kind {
      ADS("Ads", "messages"),
      REPLIES("Replies", "responseMessages"),
      WORDS("Extra words", "randomWords"),
      ENDINGS("Endings", "randomEndings");

      public final String label;
      final String key;

      private Kind(String label, String key) {
         this.label = label;
         this.key = key;
      }
   }
}
