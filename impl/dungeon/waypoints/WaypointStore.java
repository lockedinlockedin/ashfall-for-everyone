package com.notmeower.client.impl.dungeon.waypoints;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.SafeFiles;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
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
public final class WaypointStore {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final Set<String> BOSS_KEYS = Set.of("1", "2", "3", "4", "5", "6", "7");
   private static final String X = "x";
   private static final String Y = "y";
   private static final String Z = "z";
   private static final String TYPE = "type";
   private static final String LAST_PROFILE = "lastProfile";
   private static final String RESERVED = "meta";
   private static final Pattern NAME = Pattern.compile("[A-Za-z0-9 _.\\-]{1,64}");
   private static String currentBossProfile = "default";
   private static Path root;
   private static final Map<String, JsonArray> KEPT_CLEAR = new LinkedHashMap();
   private static JsonArray keptBoss = new JsonArray();
   private static boolean clearUnsafe;
   private static String unsafeBoss;
   private static String bossStamp;

   private WaypointStore() {
   }

   public static Path directory() {
      return root != null ? root : ConfigPaths.dungeons("DbAura");
   }

   public static void forceDirectory(Path directory) {
      root = directory;
      currentBossProfile = "default";
      KEPT_CLEAR.clear();
      keptBoss = new JsonArray();
      clearUnsafe = false;
      unsafeBoss = null;
   }

   public static Path bossDirectory() {
      return directory().resolve("boss");
   }

   private static Path clearFile() {
      return directory().resolve("waypoints.json");
   }

   private static Path metaFile() {
      return bossDirectory().resolve("meta.json");
   }

   public static boolean isBossKey(String roomName) {
      return roomName != null && BOSS_KEYS.contains(roomName);
   }

   public static String currentBossProfile() {
      return currentBossProfile;
   }

   public static void init() {
      try {
         Files.createDirectories(bossDirectory());
      } catch (IOException var4) {
         Logger.error("waypoints: could not create " + bossDirectory() + " - " + var4.getMessage());
         return;
      }

      Path meta = metaFile();
      if (Files.exists(meta, new LinkOption[0])) {
         try {
            JsonObject root = JsonParser.parseString(Files.readString(meta)).getAsJsonObject();
            if (root != null && root.has("lastProfile")) {
               String name = sanitise(root.get("lastProfile").getAsString());
               if (name != null) {
                  currentBossProfile = name;
               } else {
                  Logger.warn("waypoints: ignoring an unusable last profile name in " + meta);
               }
            }
         } catch (Exception var3) {
            Logger.error("waypoints: unreadable " + meta + " - " + var3.getMessage());
         }
      }
   }

   public static Map<String, List<WaypointNode>> loadClear() {
      Map<String, List<WaypointNode>> rooms = new LinkedHashMap();
      KEPT_CLEAR.clear();
      clearUnsafe = false;
      Path file = clearFile();
      if (!Files.exists(file, new LinkOption[0])) {
         return rooms;
      } else {
         try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();

            for (Map$Entry<String, JsonElement> entry : root.entrySet()) {
               String room = entry.getKey();
               if (!entry.getValue().isJsonArray()) {
                  Logger.error("waypoints: room " + room + " in " + file + " is not a list");
                  keepClear(file);
               } else {
                  JsonArray kept = new JsonArray();
                  if (isBossKey(room)) {
                     kept.addAll(entry.getValue().getAsJsonArray());
                  } else {
                     rooms.put(room, readNodes(entry.getValue().getAsJsonArray(), room, kept));
                  }

                  if (!kept.isEmpty()) {
                     KEPT_CLEAR.put(room, kept);
                  }
               }
            }
         } catch (Exception var7) {
            Logger.error("waypoints: unreadable " + file + " - " + var7.getMessage());
            keepClear(file);
            Chat.error("Waypoints: could not read " + file.getFileName() + "." + (clearUnsafe ? " It is left as it is." : " A copy of it was kept."));
         }

         return rooms;
      }
   }

   private static void keepClear(Path file) {
      if (!SafeFiles.keepAside(file)) {
         clearUnsafe = true;
      }
   }

   public static void saveClear(Map<String, List<WaypointNode>> rooms) {
      if (clearUnsafe) {
         Logger.warn("waypoints: not saving " + clearFile() + ", it could not be read or copied this session");
      } else {
         JsonObject root = new JsonObject();

         for (Map$Entry<String, List<WaypointNode>> entry : rooms.entrySet()) {
            if (!isBossKey(entry.getKey())) {
               JsonArray nodes = writeNodes(entry.getValue());
               JsonArray kept = (JsonArray)KEPT_CLEAR.get(entry.getKey());
               if (kept != null) {
                  nodes.addAll(kept);
               }

               root.add(entry.getKey(), nodes);
            }
         }

         for (Map$Entry<String, JsonArray> entryx : KEPT_CLEAR.entrySet()) {
            if (!root.has(entryx.getKey())) {
               root.add(entryx.getKey(), (JsonElement)entryx.getValue());
            }
         }

         write(clearFile(), GSON.toJson(root));
      }
   }

   public static String sanitise(String name) {
      if (name == null) {
         return null;
      } else {
         String trimmed = name.trim();
         return !trimmed.isEmpty() && !trimmed.equals(".") && !trimmed.equals("..") && !trimmed.equalsIgnoreCase("meta") && NAME.matcher(trimmed).matches()
            ? trimmed
            : null;
      }
   }

   public static String resolve(String name) {
      String safe = sanitise(name);
      if (safe == null) {
         return null;
      } else {
         for (String existing : listBossProfiles()) {
            if (existing.equalsIgnoreCase(safe)) {
               return existing;
            }
         }

         return null;
      }
   }

   public static boolean profileExists(String name) {
      return resolve(name) != null;
   }

   public static boolean createProfile(String name) {
      String safe = sanitise(name);
      if (safe != null && !profileExists(safe)) {
         write(bossDirectory().resolve(safe + ".json"), "[]");
         return true;
      } else {
         return false;
      }
   }

   public static boolean deleteProfile(String name) {
      String existing = resolve(name);
      if (existing == null) {
         return false;
      } else {
         try {
            Files.delete(bossDirectory().resolve(existing + ".json"));
            return true;
         } catch (IOException var3) {
            Logger.error("waypoints: could not delete " + existing + " - " + var3.getMessage());
            return false;
         }
      }
   }

   public static int countIn(String name) {
      String existing = resolve(name);
      if (existing == null) {
         return -1;
      } else {
         try {
            Path file = bossDirectory().resolve(existing + ".json");
            return nodesOf(JsonParser.parseString(Files.readString(file))).size();
         } catch (Exception var3) {
            return -1;
         }
      }
   }

   public static List<WaypointNode> loadBossProfile(String name) {
      return loadBossProfile(name, true);
   }

   public static List<WaypointNode> loadBossProfile(String name, boolean announce) {
      String safe = sanitise(name);
      if (safe == null) {
         Chat.error("Waypoints: \"" + name + "\" is not a usable profile name. Use letters, digits, spaces and _ . - only.");
         return null;
      } else {
         String existing = resolve(safe);
         currentBossProfile = existing == null ? safe : existing;
         saveMeta();
         Path file = bossDirectory().resolve(currentBossProfile + ".json");
         keptBoss = new JsonArray();
         if (existing == null) {
            write(file, "[]");
            bossStamp = stamp(currentBossProfile);
            if (announce) {
               Chat.send("Waypoints: created profile \"" + currentBossProfile + "\" and switched to it.");
            }

            Logger.info("waypoints: created boss profile " + currentBossProfile);
            return new ArrayList();
         } else {
            bossStamp = stamp(currentBossProfile);

            try {
               JsonElement parsed = JsonParser.parseString(Files.readString(file));
               if (!parsed.isJsonArray() && !parsed.isJsonObject()) {
                  throw new IllegalStateException("not a list of waypoints");
               } else {
                  if (parsed.isJsonObject() && parsed.getAsJsonObject().entrySet().stream().anyMatch(entry -> !((JsonElement)entry.getValue()).isJsonArray())) {
                     Logger.error("waypoints: " + file + " has entries that are not lists");
                     keepBoss(file);
                  }

                  List<WaypointNode> nodes = readNodes(nodesOf(parsed), currentBossProfile, keptBoss);
                  if (announce) {
                     Chat.send("Waypoints: loaded profile \"" + currentBossProfile + "\" (" + nodes.size() + " waypoints)");
                  }

                  Logger.info("waypoints: loaded boss profile " + currentBossProfile + " waypoints=" + nodes.size());
                  return nodes;
               }
            } catch (Exception var7) {
               Logger.error("waypoints: unreadable " + file + " - " + var7.getMessage());
               keepBoss(file);
               Chat.error(
                  "Waypoints: could not read profile \""
                     + currentBossProfile
                     + "\"."
                     + (currentBossProfile.equals(unsafeBoss) ? " It is left as it is." : " A copy of it was kept.")
               );
               return new ArrayList();
            }
         }
      }
   }

   private static void keepBoss(Path file) {
      if (!SafeFiles.keepAside(file)) {
         unsafeBoss = currentBossProfile;
      }
   }

   public static void saveBossProfile(List<WaypointNode> nodes) {
      if (currentBossProfile.equals(unsafeBoss)) {
         Logger.warn("waypoints: not saving boss profile " + currentBossProfile + ", it could not be read or copied this session");
      } else {
         JsonArray written = writeNodes(nodes);
         written.addAll(keptBoss);
         write(bossDirectory().resolve(currentBossProfile + ".json"), GSON.toJson(written));
         bossStamp = stamp(currentBossProfile);
      }
   }

   public static boolean bossChangedOnDisk() {
      return bossStamp != null && !bossStamp.equals(stamp(currentBossProfile));
   }

   private static String stamp(String profile) {
      try {
         BasicFileAttributes attributes = Files.readAttributes(bossDirectory().resolve(profile + ".json"), BasicFileAttributes.class);
         return attributes.size() + ":" + attributes.lastModifiedTime().toMillis();
      } catch (IOException var2) {
         return "gone";
      }
   }

   public static List<String> listBossProfiles() {
      List<String> names = new ArrayList();
      Path dir = bossDirectory();
      if (!Files.isDirectory(dir, new LinkOption[0])) {
         return names;
      } else {
         try {
            Stream<Path> entries = Files.list(dir);

            try {
               entries.forEach(path -> {
                  String file = path.getFileName().toString();
                  if (file.toLowerCase(Locale.ROOT).endsWith(".json") && !file.equals("meta.json")) {
                     names.add(file.substring(0, file.length() - ".json".length()));
                  }
               });
            } catch (Throwable var6) {
               if (entries != null) {
                  try {
                     entries.close();
                  } catch (Throwable var5) {
                     var6.addSuppressed(var5);
                  }
               }

               throw var6;
            }

            if (entries != null) {
               entries.close();
            }
         } catch (IOException var7) {
            Logger.warn("waypoints: could not list " + dir + " - " + var7.getMessage());
         }

         names.sort(String.CASE_INSENSITIVE_ORDER);
         return names;
      }
   }

   private static void saveMeta() {
      JsonObject meta = new JsonObject();
      meta.addProperty("lastProfile", currentBossProfile);
      write(metaFile(), GSON.toJson(meta));
   }

   private static JsonArray nodesOf(JsonElement element) {
      if (element == null) {
         return new JsonArray();
      } else if (element.isJsonArray()) {
         return element.getAsJsonArray();
      } else if (!element.isJsonObject()) {
         return new JsonArray();
      } else {
         JsonArray all = new JsonArray();

         for (Map$Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            if (entry.getValue().isJsonArray()) {
               entry.getValue().getAsJsonArray().forEach(all::add);
            }
         }

         return all;
      }
   }

   private static List<WaypointNode> readNodes(JsonArray array, String where, JsonArray kept) {
      List<WaypointNode> nodes = new ArrayList();

      for (JsonElement element : array) {
         try {
            JsonObject object = element.getAsJsonObject();
            String name = object.get("type").getAsString();
            WaypointType type = WaypointType.byName(name);
            if (type == null) {
               Logger.warn("waypoints: keeping unknown type " + name + " in " + where + " as it is");
               kept.add(element);
            } else {
               nodes.add(new WaypointNode(new BlockPos(object.get("x").getAsInt(), object.get("y").getAsInt(), object.get("z").getAsInt()), type));
            }
         } catch (RuntimeException var9) {
            Logger.warn("waypoints: keeping an unreadable entry in " + where + " as it is: " + element);
            kept.add(element);
         }
      }

      return nodes;
   }

   private static JsonArray writeNodes(List<WaypointNode> nodes) {
      JsonArray array = new JsonArray();

      for (WaypointNode node : nodes) {
         JsonObject object = new JsonObject();
         object.addProperty("x", node.position().getX());
         object.addProperty("y", node.position().getY());
         object.addProperty("z", node.position().getZ());
         object.addProperty("type", node.type().name());
         array.add(object);
      }

      return array;
   }

   private static void write(Path file, String json) {
      try {
         SafeFiles.write(file, json);
      } catch (IOException var3) {
         Logger.error("waypoints: could not write " + file + " - " + var3.getMessage());
         Chat.error("Waypoints: could not save " + file.getFileName() + ".");
      }
   }
}
