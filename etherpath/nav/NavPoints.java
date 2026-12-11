package com.notmeower.client.etherpath.nav;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.nav.NavPoint.Kind;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.utils.ConfigPaths;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;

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
public final class NavPoints {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final List<NavPoint> points = new ArrayList();
   private static boolean loaded;
   private static Path file;

   private NavPoints() {
   }

   public static Path file() {
      if (file == null) {
         file = ConfigPaths.dungeons("NavPoints").resolve("navpoints.json");
      }

      return file;
   }

   public static void file(Path where) {
      file = where;
      loaded = false;
      points.clear();
   }

   public static List<NavPoint> all() {
      ensureLoaded();
      return List.copyOf(points);
   }

   public static List<NavPoint> active(Room current) {
      ensureLoaded();
      List<NavPoint> here = new ArrayList();

      for (NavPoint point : points) {
         if (point.activeIn(current)) {
            here.add(point);
         }
      }

      return here;
   }

   public static NavPoint find(Room current, String label) {
      for (NavPoint point : active(current)) {
         if (point.named(label)) {
            return point;
         }
      }

      return null;
   }

   public static void add(NavPoint point) {
      ensureLoaded();
      points.removeIf(existing -> existing.named(point.label()) && Objects.equals(existing.room(), point.room()));
      points.add(point);
      save();
   }

   public static int remove(Room current, String label) {
      ensureLoaded();
      int before = points.size();
      points.removeIf(point -> point.named(label) && point.activeIn(current));
      int removed = before - points.size();
      if (removed > 0) {
         save();
      }

      return removed;
   }

   public static int clearRoom(String roomName) {
      ensureLoaded();
      int before = points.size();
      points.removeIf(point -> roomName.equals(point.room()));
      int removed = before - points.size();
      if (removed > 0) {
         save();
      }

      return removed;
   }

   public static int clearGlobal() {
      ensureLoaded();
      int before = points.size();
      points.removeIf(NavPoint::isGlobal);
      int removed = before - points.size();
      if (removed > 0) {
         save();
      }

      return removed;
   }

   public static void clearAll() {
      ensureLoaded();
      points.clear();
      save();
   }

   public static void replaceDoors(String roomName, List<NavPoint> doors) {
      ensureLoaded();
      points.removeIf(point -> point.kind() == Kind.DOOR && roomName.equals(point.room()));
      points.addAll(doors);
   }

   private static void ensureLoaded() {
      if (!loaded) {
         loaded = true;
         load();
      }
   }

   public static void save() {
      JsonArray array = new JsonArray();

      for (NavPoint point : points) {
         if (point.kind() != Kind.DOOR) {
            JsonObject written = new JsonObject();
            written.addProperty("label", point.label());
            if (point.room() != null) {
               written.addProperty("room", point.room());
            }

            written.addProperty("x", point.pos().getX());
            written.addProperty("y", point.pos().getY());
            written.addProperty("z", point.pos().getZ());
            array.add(written);
         }
      }

      JsonObject root = new JsonObject();
      root.add("points", array);

      try {
         Files.createDirectories(file().getParent());
         Files.writeString(file(), GSON.toJson(root));
      } catch (Exception var4) {
         Logger.error("nav point save failed: " + var4.getMessage());
      }
   }

   public static int load() {
      loaded = true;
      points.clear();
      if (!Files.exists(file(), new LinkOption[0])) {
         return -1;
      } else {
         try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file()));
            if (!parsed.isJsonObject()) {
               return -1;
            } else {
               JsonElement array = parsed.getAsJsonObject().get("points");
               if (array != null && array.isJsonArray()) {
                  for (JsonElement element : array.getAsJsonArray()) {
                     if (element.isJsonObject()) {
                        JsonObject read = element.getAsJsonObject();
                        if (read.has("label") && read.has("x") && read.has("y") && read.has("z")) {
                           points.add(
                              new NavPoint(
                                 new BlockPos(read.get("x").getAsInt(), read.get("y").getAsInt(), read.get("z").getAsInt()),
                                 read.get("label").getAsString(),
                                 read.has("room") ? read.get("room").getAsString() : null,
                                 Kind.MARK
                              )
                           );
                        }
                     }
                  }

                  Logger.info("nav points loaded, count=" + points.size());
                  return points.size();
               } else {
                  return 0;
               }
            }
         } catch (Exception var5) {
            Logger.error("nav point load failed: " + var5.getMessage());
            return -1;
         }
      }
   }
}
