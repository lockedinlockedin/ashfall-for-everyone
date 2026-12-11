package com.notmeower.client.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.utils.ClientIdentity;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class Changelog {
   static final String RESOURCE = "ashfall-changelog.json";
   private static final String SEEN_HINT = "Every update, newest first";
   private static List<Changelog.Release> releases;
   private static String unseenHint = "Every update, newest first";

   private Changelog() {
   }

   public static List<Changelog.Release> releases() {
      if (releases == null) {
         releases = read();
         unseenHint = releases.isEmpty() ? "Every update, newest first" : "New: " + ((Changelog.Release)releases.get(0)).topic().name();
      }

      return releases;
   }

   public static Changelog.Release latest() {
      List<Changelog.Release> all = releases();
      return all.isEmpty() ? null : (Changelog.Release)all.get(0);
   }

   public static boolean unseen() {
      Changelog.Release latest = latest();
      return latest != null && ClickGuiModule.I != null && !latest.id().equals(ClickGuiModule.I.seenUpdate.get());
   }

   public static void markSeen() {
      Changelog.Release latest = latest();
      if (latest != null && ClickGuiModule.I != null && !latest.id().equals(ClickGuiModule.I.seenUpdate.get())) {
         ClickGuiModule.I.seenUpdate.set(latest.id());
      }
   }

   public static String hint() {
      return unseen() ? unseenHint : "Every update, newest first";
   }

   public static GuideScreen screen(Screen parent) {
      markSeen();
      return new GuideScreen(ClientIdentity.name().toUpperCase(Locale.ROOT), "What's New", "every update, newest first", topics(), null, parent);
   }

   public static List<Guide$Topic> topics() {
      List<Changelog.Release> all = releases();
      List<Guide$Topic> out = new ArrayList(Math.max(1, all.size()));

      for (Changelog.Release release : all) {
         out.add(release.topic());
      }

      if (out.isEmpty()) {
         out.add(new Guide$Topic("Nothing yet", "this build came without its update notes", List.of()));
      }

      return out;
   }

   private static List<Changelog.Release> read() {
      try {
         InputStream stream = Changelog.class.getClassLoader().getResourceAsStream("ashfall-changelog.json");

         List var6;
         label48: {
            try {
               if (stream == null) {
                  Logger.error("update notes missing from the jar, resource=ashfall-changelog.json");
                  var6 = List.of();
                  break label48;
               }

               var6 = parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            } catch (Throwable var4) {
               if (stream != null) {
                  try {
                     stream.close();
                  } catch (Throwable var3) {
                     var4.addSuppressed(var3);
                  }
               }

               throw var4;
            }

            if (stream != null) {
               stream.close();
            }

            return var6;
         }

         if (stream != null) {
            stream.close();
         }

         return var6;
      } catch (RuntimeException | IOException var5) {
         Logger.error("update notes unreadable, the page and the popup are empty: " + var5.getMessage());
         return List.of();
      }
   }

   static List<Changelog.Release> parse(Reader reader) {
      JsonArray list = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("releases");
      if (list == null) {
         throw new IllegalStateException("no releases array");
      } else {
         List<Changelog.Release> out = new ArrayList(list.size());

         for (JsonElement element : list) {
            JsonObject release = element.getAsJsonObject();
            JsonArray features = release.getAsJsonArray("features");
            if (features == null) {
               throw new IllegalStateException("release " + text(release, "id") + " has no features array");
            }

            List<Guide$Entry> entries = new ArrayList(features.size());

            for (JsonElement featureElement : features) {
               JsonObject feature = featureElement.getAsJsonObject();
               List<String> details = new ArrayList();
               JsonArray lines = feature.getAsJsonArray("details");
               if (lines != null) {
                  for (JsonElement line : lines) {
                     details.add(line.getAsString().trim());
                  }
               }

               JsonElement video = feature.get("video");
               entries.add(
                  new Guide$Entry(
                     text(feature, "name"),
                     text(feature, "what"),
                     List.copyOf(details),
                     video != null && !video.isJsonNull() ? video.getAsString().trim() : null
                  )
               );
            }

            out.add(new Changelog.Release(text(release, "id"), new Guide$Topic(text(release, "title"), text(release, "summary"), List.copyOf(entries))));
         }

         return List.copyOf(out);
      }
   }

   private static String text(JsonObject object, String key) {
      JsonElement value = object.get(key);
      if (value != null && value.isJsonPrimitive()) {
         return value.getAsString().trim();
      } else {
         throw new IllegalStateException("missing \"" + key + "\" in " + object);
      }
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
   public record Release(String id, Guide$Topic topic) {
   }
}
