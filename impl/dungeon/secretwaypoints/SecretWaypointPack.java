package com.notmeower.client.impl.dungeon.secretwaypoints;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypoint.Kind;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypoint.Type;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypointPack.Edits;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypointPack.Parsed;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypointPack.Removed;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypointPack.Style;
import com.notmeower.client.impl.utils.AssetPack;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.SafeFiles;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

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
public final class SecretWaypointPack {
   private static final String SECRETS = "/assets/ashfall/dungeonrooms/secrets.json";
   private static Map<String, List<SecretWaypoint>> bundled;
   private static Map<String, List<SecretWaypoint>> imported;
   private static int revision;
   private static Path root;
   private static Map<String, Edits> edits;
   private static final AABB CHEST_BOX = new AABB(0.0605, -0.002, 0.0605, 0.9395, 0.877, 0.9395);
   public static final AABB SMALL_BOX = new AABB(0.298, 0.298, 0.298, 0.702, 0.702, 0.702);
   private static final AABB HEAD_BOX = new AABB(0.248, -0.002, 0.248, 0.752, 0.502, 0.752);
   private static final Map<String, Style> STYLES = Map.of(
      "chest",
      new Style(Type.SECRET, CHEST_BOX),
      "wither",
      new Style(Type.SECRET, HEAD_BOX),
      "redstoneKey",
      new Style(Type.SECRET, HEAD_BOX),
      "item",
      new Style(Type.ITEM, SMALL_BOX),
      "bat",
      new Style(Type.BAT, SMALL_BOX)
   );

   private SecretWaypointPack() {
   }

   public static void forceDirectory(Path directory) {
      root = directory;
      imported = null;
      edits = null;
      revision++;
   }

   private static Path folder() {
      return root != null ? root : ConfigPaths.dungeons("SecretWaypoints");
   }

   private static Path importFile() {
      return folder().resolve("imported.json");
   }

   private static Path editsFile() {
      return folder().resolve("edits.json");
   }

   public static int revision() {
      return revision;
   }

   public static List<SecretWaypoint> forRoom(String name) {
      List<SecretWaypoint> base = (List<SecretWaypoint>)imported().get(name);
      if (base == null || base.isEmpty()) {
         base = (List<SecretWaypoint>)bundled().getOrDefault(name, List.of());
      }

      Edits room = (Edits)edits().get(name);
      if (room == null) {
         return base;
      } else {
         List<SecretWaypoint> out = new ArrayList(base.size() + room.added.size());

         for (SecretWaypoint waypoint : base) {
            if (!room.removed.contains(waypoint.pos())) {
               out.add(waypoint);
            }
         }

         out.addAll(room.added);
         return out;
      }
   }

   public static void add(String room, BlockPos pos, Type type) throws IOException {
      Edits edit = (Edits)edits().computeIfAbsent(room, name -> new Edits());
      edit.added.removeIf(waypoint -> waypoint.pos().equals(pos));
      edit.added.add(SecretWaypoint.own(pos, type, boxFor(type)));
      saveEdits();
   }

   public static Removed remove(String room, BlockPos pos) throws IOException {
      Edits edit = (Edits)edits().computeIfAbsent(room, name -> new Edits());
      Removed result = edit.added.removeIf(waypointx -> waypointx.pos().equals(pos)) ? Removed.DELETED : null;
      List<SecretWaypoint> base = (List<SecretWaypoint>)imported().get(room);
      if (base == null || base.isEmpty()) {
         base = (List<SecretWaypoint>)bundled().getOrDefault(room, List.of());
      }

      for (SecretWaypoint waypoint : base) {
         if (waypoint.pos().equals(pos)) {
            edit.removed.add(pos.immutable());
            result = Removed.HIDDEN;
            break;
         }
      }

      if (result != null) {
         saveEdits();
      }

      return result;
   }

   public static int restore(String room) throws IOException {
      Edits edit = (Edits)edits().get(room);
      if (edit != null && !edit.removed.isEmpty()) {
         int count = edit.removed.size();
         edit.removed.clear();
         saveEdits();
         return count;
      } else {
         return 0;
      }
   }

   private static AABB boxFor(Type type) {
      return type != Type.BAT && type != Type.ITEM ? null : SMALL_BOX;
   }

   private static Map<String, Edits> edits() {
      if (edits == null) {
         edits = new TreeMap();
         Path file = editsFile();
         if (Files.isRegularFile(file, new LinkOption[0])) {
            try {
               JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();

               for (Map$Entry<String, JsonElement> room : root.entrySet()) {
                  JsonObject entry = room.getValue().getAsJsonObject();
                  Edits edit = new Edits();
                  if (entry.has("added")) {
                     for (JsonElement raw : entry.getAsJsonArray("added")) {
                        JsonObject added = raw.getAsJsonObject();
                        Type type = Type.byName(added.get("type").getAsString());
                        if (type != null) {
                           edit.added
                              .add(
                                 SecretWaypoint.own(
                                    new BlockPos(added.get("x").getAsInt(), added.get("y").getAsInt(), added.get("z").getAsInt()), type, boxFor(type)
                                 )
                              );
                        }
                     }
                  }

                  if (entry.has("removed")) {
                     for (JsonElement rawx : entry.getAsJsonArray("removed")) {
                        JsonArray at = rawx.getAsJsonArray();
                        edit.removed.add(new BlockPos(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()));
                     }
                  }

                  edits.put(room.getKey(), edit);
               }
            } catch (RuntimeException | IOException var10) {
               SafeFiles.keepAside(file);
               Logger.error("secret waypoint edits unreadable file=" + file + " error=" + var10.getMessage());
            }
         }
      }

      return edits;
   }

   private static void saveEdits() throws IOException {
      revision++;
      JsonObject root = new JsonObject();

      for (Map$Entry<String, Edits> room : edits.entrySet()) {
         if (!room.getValue().empty()) {
            JsonObject entry = new JsonObject();
            JsonArray added = new JsonArray();

            for (SecretWaypoint waypoint : room.getValue().added) {
               JsonObject one = new JsonObject();
               one.addProperty("x", waypoint.pos().getX());
               one.addProperty("y", waypoint.pos().getY());
               one.addProperty("z", waypoint.pos().getZ());
               one.addProperty("type", waypoint.type().id());
               added.add(one);
            }

            JsonArray removed = new JsonArray();

            for (BlockPos pos : room.getValue().removed) {
               JsonArray at = new JsonArray();
               at.add(pos.getX());
               at.add(pos.getY());
               at.add(pos.getZ());
               removed.add(at);
            }

            entry.add("added", added);
            entry.add("removed", removed);
            root.add(room.getKey(), entry);
         }
      }

      SafeFiles.write(editsFile(), new GsonBuilder().setPrettyPrinting().create().toJson(root));
   }

   public static boolean hasImport() {
      return !imported().isEmpty();
   }

   public static Parsed importText(String text) throws IOException {
      String json = decode(text);
      if (json == null) {
         return null;
      } else {
         Parsed parsed = parse(json);
         if (parsed != null && parsed.waypoints() != 0) {
            SafeFiles.write(importFile(), json);
            imported = parsed.rooms();
            revision++;
            Logger.info("secret waypoints imported rooms=" + parsed.roomsWithWaypoints() + " waypoints=" + parsed.waypoints() + " skipped=" + parsed.skipped());
            return parsed;
         } else {
            return parsed;
         }
      }
   }

   public static void clearImport() throws IOException {
      Files.deleteIfExists(importFile());
      imported = Map.of();
      revision++;
   }

   public static String decode(String text) {
      if (text == null) {
         return null;
      } else {
         String input = text.strip();
         if (input.isEmpty()) {
            return null;
         } else if (input.startsWith("{")) {
            return input;
         } else {
            try {
               byte[] packed = Base64.getMimeDecoder().decode(input);
               InputStream in = new GZIPInputStream(new ByteArrayInputStream(packed));

               String var4;
               try {
                  var4 = new String(in.readAllBytes(), StandardCharsets.UTF_8);
               } catch (Throwable var7) {
                  try {
                     in.close();
                  } catch (Throwable var6) {
                     var7.addSuppressed(var6);
                  }

                  throw var7;
               }

               in.close();
               return var4;
            } catch (IOException | IllegalArgumentException var8) {
               return null;
            }
         }
      }
   }

   public static Parsed parse(String json) {
      JsonElement root;
      try {
         root = JsonParser.parseString(json);
      } catch (RuntimeException var11) {
         return null;
      }

      if (!root.isJsonObject()) {
         return null;
      } else {
         Map<String, List<SecretWaypoint>> rooms = new HashMap();
         int skipped = 0;

         for (Map$Entry<String, JsonElement> room : root.getAsJsonObject().entrySet()) {
            if (!room.getValue().isJsonArray()) {
               skipped++;
            } else {
               JsonArray entries = room.getValue().getAsJsonArray();
               List<SecretWaypoint> list = new ArrayList(entries.size());

               for (JsonElement entry : entries) {
                  SecretWaypoint waypoint = entry.isJsonObject() ? waypoint(entry.getAsJsonObject()) : null;
                  if (waypoint == null) {
                     skipped++;
                  } else {
                     list.add(waypoint);
                  }
               }

               rooms.put(room.getKey(), List.copyOf(list));
            }
         }

         return new Parsed(rooms, skipped);
      }
   }

   private static SecretWaypoint waypoint(JsonObject entry) {
      try {
         BlockPos pos = position(entry);
         if (pos == null) {
            return null;
         } else {
            int argb = colour(entry.get("color"));
            boolean filled = flag(entry, "filled");
            boolean depth = flag(entry, "depth");
            AABB box = entry.has("aabb") && entry.get("aabb").isJsonObject() ? box(entry.getAsJsonObject("aabb")) : new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
            String title = entry.has("title") && entry.get("title").isJsonPrimitive() ? entry.get("title").getAsString().strip() : null;
            return new SecretWaypoint(pos, argb, filled, depth, box, title != null && !title.isEmpty() ? title : null, kind(entry), null);
         }
      } catch (RuntimeException var7) {
         return null;
      }
   }

   private static BlockPos position(JsonObject entry) {
      if (entry.has("blockPos") && entry.get("blockPos").isJsonObject()) {
         JsonObject pos = entry.getAsJsonObject("blockPos");
         if (pos.has("field_11175")) {
            return new BlockPos(pos.get("field_11175").getAsInt(), pos.get("field_11174").getAsInt(), pos.get("field_11173").getAsInt());
         } else {
            return pos.has("x") ? new BlockPos(pos.get("x").getAsInt(), pos.get("y").getAsInt(), pos.get("z").getAsInt()) : null;
         }
      } else {
         return entry.has("x") ? new BlockPos(entry.get("x").getAsInt(), entry.get("y").getAsInt(), entry.get("z").getAsInt()) : null;
      }
   }

   static int colour(JsonElement element) {
      if (element != null && element.isJsonPrimitive()) {
         String hex = element.getAsString();
         if (hex.startsWith("#")) {
            hex = hex.substring(1);
         }

         try {
            if (hex.length() == 8) {
               long rgba = Long.parseLong(hex, 16);
               return (int)((rgba & 255L) << 24 | rgba >>> 8);
            }

            if (hex.length() == 6) {
               return 0xFF000000 | Integer.parseInt(hex, 16);
            }
         } catch (NumberFormatException var4) {
         }
      }

      return -11141291;
   }

   private static boolean flag(JsonObject entry, String name) {
      return entry.has(name) && entry.get(name).isJsonPrimitive() && entry.get(name).getAsBoolean();
   }

   private static AABB box(JsonObject box) {
      if (box.has("minX")) {
         return new AABB(
            box.get("minX").getAsDouble(),
            box.get("minY").getAsDouble(),
            box.get("minZ").getAsDouble(),
            box.get("maxX").getAsDouble(),
            box.get("maxY").getAsDouble(),
            box.get("maxZ").getAsDouble()
         );
      } else if (box.has("field_1323")) {
         return new AABB(
            box.get("field_1323").getAsDouble(),
            box.get("field_1322").getAsDouble(),
            box.get("field_1321").getAsDouble(),
            box.get("field_1320").getAsDouble(),
            box.get("field_1325").getAsDouble(),
            box.get("field_1324").getAsDouble()
         );
      } else {
         return box.has("field_72340_a")
            ? new AABB(
               box.get("field_72340_a").getAsDouble(),
               box.get("field_72338_b").getAsDouble(),
               box.get("field_72339_c").getAsDouble(),
               box.get("field_72336_d").getAsDouble(),
               box.get("field_72337_e").getAsDouble(),
               box.get("field_72334_f").getAsDouble()
            )
            : new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
      }
   }

   private static Kind kind(JsonObject entry) {
      if (entry.has("type") && entry.get("type").isJsonPrimitive()) {
         String type = entry.get("type").getAsString().toUpperCase(Locale.ROOT);
         if (type.equals("SECRET")) {
            return Kind.SECRET;
         } else {
            return type.equals("ETHERWARP") ? Kind.ETHERWARP : Kind.NORMAL;
         }
      } else {
         return flag(entry, "secret") ? Kind.SECRET : Kind.NORMAL;
      }
   }

   private static Map<String, List<SecretWaypoint>> bundled() {
      if (bundled == null) {
         Map<String, List<SecretWaypoint>> rooms = new HashMap();
         ownList("/assets/ashfall/dungeonrooms/secrets.json", rooms);
         rooms.replaceAll((name, list) -> List.copyOf(list));
         bundled = rooms;
      }

      return bundled;
   }

   private static void ownList(String path, Map<String, List<SecretWaypoint>> rooms) {
      try {
         InputStream in = AssetPack.open(path);

         label80: {
            try {
               if (in == null) {
                  Logger.error("secret waypoints missing list=" + path);
                  break label80;
               }

               JsonObject root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();

               for (Map$Entry<String, JsonElement> room : root.entrySet()) {
                  for (Map$Entry<String, JsonElement> kind : room.getValue().getAsJsonObject().entrySet()) {
                     Style style = (Style)STYLES.get(kind.getKey());
                     if (style != null) {
                        for (JsonElement raw : kind.getValue().getAsJsonArray()) {
                           JsonArray at = raw.getAsJsonArray();
                           ((List)rooms.computeIfAbsent(room.getKey(), name -> new ArrayList()))
                              .add(
                                 SecretWaypoint.own(new BlockPos(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()), style.type(), style.box())
                              );
                        }
                     }
                  }
               }
            } catch (Throwable var13) {
               if (in != null) {
                  try {
                     in.close();
                  } catch (Throwable var12) {
                     var13.addSuppressed(var12);
                  }
               }

               throw var13;
            }

            if (in != null) {
               in.close();
            }

            return;
         }

         if (in != null) {
            in.close();
         }
      } catch (RuntimeException | IOException var14) {
         Logger.error("secret waypoints unreadable list=" + path + " error=" + var14.getMessage());
      }
   }

   private static Map<String, List<SecretWaypoint>> imported() {
      if (imported == null) {
         imported = Map.of();
         Path file = importFile();
         if (Files.isRegularFile(file, new LinkOption[0])) {
            try {
               Parsed parsed = parse(Files.readString(file, StandardCharsets.UTF_8));
               if (parsed != null) {
                  imported = parsed.rooms();
               } else {
                  Logger.error("secret waypoints import unreadable file=" + file);
               }
            } catch (IOException var2) {
               Logger.error("secret waypoints import unreadable file=" + file + " error=" + var2.getMessage());
            }
         }
      }

      return imported;
   }
}
