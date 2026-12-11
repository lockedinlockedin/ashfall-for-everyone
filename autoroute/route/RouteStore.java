package com.notmeower.client.autoroute.route;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.autoroute.api.Step;
import com.notmeower.client.autoroute.ring.Ring;
import com.notmeower.client.autoroute.steps.BatZap;
import com.notmeower.client.autoroute.steps.BreakAction$Boom;
import com.notmeower.client.autoroute.steps.BreakAction$Destroy;
import com.notmeower.client.autoroute.steps.EtherwarpAction;
import com.notmeower.client.autoroute.steps.GroupStep;
import com.notmeower.client.autoroute.steps.MessageAction;
import com.notmeower.client.autoroute.steps.RotateAction;
import com.notmeower.client.autoroute.steps.SecretAuraAction;
import com.notmeower.client.autoroute.steps.UseItemAction;
import com.notmeower.client.autoroute.steps.WaitBat;
import com.notmeower.client.autoroute.steps.WaitInteract;
import com.notmeower.client.autoroute.steps.WaitMessage;
import com.notmeower.client.autoroute.steps.WaitPickUp;
import com.notmeower.client.autoroute.steps.WaitSecrets;
import com.notmeower.client.autoroute.steps.WaitTicks;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.ProfileFolder;
import com.notmeower.client.impl.utils.SafeFiles;
import com.notmeower.client.impl.utils.Secrets;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Objects;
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
public final class RouteStore {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final ProfileFolder FOLDER = new ProfileFolder("route", "meta");
   private static Path override;
   private static boolean metaUnsafe;
   private static final String ROUTES = "routes";
   private static final String SELECTED = "selected";
   private static final String HEADS = "heads";
   private static final int LOADED = 0;
   private static final int LEGACY = 1;
   private static final int UNREAD = 2;

   private RouteStore() {
   }

   public static boolean reserved(String name) {
      return "routes".equals(name) || "selected".equals(name) || "heads".equals(name) || "meta".equals(name);
   }

   public static Path file() {
      return directory().resolve("meta.json");
   }

   public static String configNamed(RouteBook book, String typed) {
      String stem = typed.regionMatches(true, Math.max(0, typed.length() - 5), ".json", 0, 5) ? typed.substring(0, typed.length() - 5) : typed;
      List<String> ids = book.ids();
      if (ids.contains(typed)) {
         return typed;
      } else if (ids.contains(stem)) {
         return stem;
      } else {
         String owner = FOLDER.profileOf(stem);
         return owner != null && ids.contains(owner) ? owner : null;
      }
   }

   public static Path directory() {
      return override != null ? override : ConfigPaths.dungeons("AutoRoutes");
   }

   static void directory(Path where) {
      override = where;
      metaUnsafe = false;
      FOLDER.reset();
   }

   private static Path legacyFile() {
      return override != null ? override.resolveSibling("routes.json") : ConfigPaths.root().resolve("routes.json");
   }

   private static Path legacyDirectory() {
      return override != null ? override.resolveSibling("routes") : ConfigPaths.root().resolve("routes");
   }

   public static boolean save(RouteBook book) {
      JsonObject root = new JsonObject();
      JsonObject routes = new JsonObject();
      if (book.selected() != null) {
         root.addProperty("selected", book.selected());
      }

      if (!Secrets.secretHeads().isEmpty()) {
         JsonArray heads = new JsonArray();

         for (String id : Secrets.secretHeads()) {
            heads.add(id);
         }

         root.add("heads", heads);
      }

      for (String id : book.ids()) {
         routes.add(id, encodeConfig(book.rings(id), book.stasisPoints(id)));
      }

      try {
         Files.createDirectories(directory());
         Map<String, Path> files = FOLDER.assign(directory(), book.ids());

         for (Map$Entry<String, Path> entry : files.entrySet()) {
            JsonObject one = routes.getAsJsonObject(entry.getKey());
            one.addProperty("id", entry.getKey());
            SafeFiles.write(entry.getValue(), GSON.toJson(one));
         }

         FOLDER.prune(directory(), files);
         if (!metaUnsafe) {
            SafeFiles.write(file(), GSON.toJson(root));
         }

         FOLDER.synced(directory());
         return true;
      } catch (Exception var7) {
         FOLDER.unsaved();
         Logger.error("route save failed: " + var7.getMessage());
         return false;
      }
   }

   public static boolean refresh(RouteBook book) {
      if (!FOLDER.changedOnDisk(directory())) {
         return false;
      } else {
         String selected = book.selected();
         if (!Files.exists(file(), new LinkOption[0]) && !hasProfiles(directory())) {
            FOLDER.reset();
            book.clear();
            FOLDER.synced(directory());
         } else if (load(book) < 0) {
            return false;
         }

         if (selected != null && book.ids().contains(selected)) {
            book.select(selected);
         }

         Logger.info("autoroute configs read again after a change on disk, configs=" + book.ids().size() + " selected=" + book.selected());
         return true;
      }
   }

   static JsonObject encodeConfig(List<Ring> rings, List<RouteBook$StasisPoint> stasis) {
      JsonObject one = new JsonObject();
      JsonArray rooms = new JsonArray();
      JsonArray currentRings = null;
      String currentRoom = null;
      boolean open = false;

      for (Ring ring : rings) {
         JsonObject encodedRing = encodeRing(ring);
         if (encodedRing != null) {
            String room = ring.roomRelative() ? ring.room() : null;
            if (!open || !Objects.equals(room, currentRoom)) {
               JsonObject group = new JsonObject();
               if (room != null) {
                  group.addProperty("room", room);
               }

               currentRings = new JsonArray();
               group.add("rings", currentRings);
               rooms.add(group);
               currentRoom = room;
               open = true;
            }

            currentRings.add(encodedRing);
         }
      }

      one.add("rooms", rooms);
      if (!stasis.isEmpty()) {
         JsonArray markers = new JsonArray();

         for (RouteBook$StasisPoint point : stasis) {
            JsonObject encoded = new JsonObject();
            if (point.roomRelative()) {
               encoded.addProperty("room", point.room());
            }

            encoded.add("blocks", writeBlocks(point.blocks()));
            markers.add(encoded);
         }

         one.add("stasis", markers);
      }

      return one;
   }

   private static JsonObject encodeRing(Ring ring) {
      JsonObject written = write(ring.action());
      if (written == null) {
         return null;
      } else {
         JsonObject encoded = new JsonObject();
         encoded.addProperty("x", ring.pos().getX());
         encoded.addProperty("y", ring.pos().getY());
         encoded.addProperty("z", ring.pos().getZ());
         encoded.add("action", written);
         if (ring.start()) {
            encoded.addProperty("start", true);
         }

         return encoded;
      }
   }

   public static int load(RouteBook book) {
      boolean current = Files.exists(file(), new LinkOption[0]) || hasProfiles(directory());
      boolean migrating = !current && (Files.exists(legacyFile(), new LinkOption[0]) || hasProfiles(legacyDirectory()));
      if (!current && !migrating) {
         return -1;
      } else {
         try {
            Path metadata = migrating ? legacyFile() : file();
            Path profiles = migrating ? legacyDirectory() : directory();
            metaUnsafe = false;
            int unread = 0;
            JsonObject root = new JsonObject();
            if (Files.exists(metadata, new LinkOption[0])) {
               try {
                  root = JsonParser.parseString(Files.readString(metadata)).getAsJsonObject();
               } catch (Exception var20) {
                  Logger.error("route load: " + metadata.getFileName() + " could not be read: " + var20.getMessage());
                  unread++;
                  keepMeta(metadata, migrating);
               }
            }

            Map<String, JsonElement> configs = new LinkedHashMap();
            Map<String, Path> sources = new LinkedHashMap();
            boolean fromFolder = false;
            if (Files.isDirectory(profiles, new LinkOption[0])) {
               Stream<Path> files = Files.list(profiles);

               List<Path> listed;
               try {
                  listed = files.filter(pathx -> pathx.getFileName().toString().endsWith(".json"))
                     .filter(pathx -> !pathx.getFileName().toString().equals("meta.json"))
                     .sorted()
                     .toList();
               } catch (Throwable var21) {
                  if (files != null) {
                     try {
                        files.close();
                     } catch (Throwable var18) {
                        var21.addSuppressed(var18);
                     }
                  }

                  throw var21;
               }

               if (files != null) {
                  files.close();
               }

               for (Path path : listed) {
                  try {
                     JsonObject one = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                     String id = one.has("id") && one.get("id").isJsonPrimitive() ? one.get("id").getAsString() : path.getFileName().toString();
                     if (id.endsWith(".json")) {
                        id = id.substring(0, id.length() - 5);
                     }

                     configs.put(id, one);
                     sources.put(id, path);
                  } catch (Exception var24) {
                     Logger.error("route load failed for " + path.getFileName() + ", the file was left as it is: " + var24.getMessage());
                     unread++;
                  }
               }

               fromFolder = !configs.isEmpty() || !migrating;
            }

            if (!fromFolder) {
               JsonObject routes = root.has("routes") && root.get("routes").isJsonObject() ? root.getAsJsonObject("routes") : root;

               for (Map$Entry<String, JsonElement> entry : routes.entrySet()) {
                  if (routes != root || !"selected".equals(entry.getKey()) && !"heads".equals(entry.getKey())) {
                     configs.put(entry.getKey(), entry.getValue());
                     sources.put(entry.getKey(), metadata);
                  }
               }
            }

            FOLDER.reset();
            book.clear();
            boolean legacy = false;
            int loaded = 0;

            for (Map$Entry<String, JsonElement> entryx : configs.entrySet()) {
               String id = entryx.getKey();

               RouteStore.Decoded decoded;
               try {
                  decoded = decodeConfig(book, id, entryx.getValue());
               } catch (RuntimeException var19) {
                  Logger.error("route '" + id + "' could not be read in full: " + var19);
                  decoded = new RouteStore.Decoded(book.rings(id).size(), false, 1);
               }

               loaded += decoded.loaded();
               legacy |= decoded.legacy();
               Path source = (Path)sources.get(id);
               if (decoded.unread() > 0) {
                  unread += decoded.unread();
                  if (!SafeFiles.keepAside(source)) {
                     book.remove(id);
                     loaded -= decoded.loaded();
                     if (source.equals(file())) {
                        metaUnsafe = true;
                     }
                     continue;
                  }
               }

               if (fromFolder && !migrating) {
                  FOLDER.loaded(id, source);
               }
            }

            if (legacy) {
               setAside();
            }

            if (root.has("heads")) {
               try {
                  List<String> heads = new ArrayList();

                  for (JsonElement id : root.getAsJsonArray("heads")) {
                     heads.add(id.getAsString());
                  }

                  Secrets.secretHeads(heads);
               } catch (RuntimeException var23) {
                  Logger.error("route load: the secret heads could not be read: " + var23);
                  unread++;
                  keepMeta(metadata, migrating);
               }
            }

            String selected = root.has("selected") && root.get("selected").isJsonPrimitive() ? root.get("selected").getAsString() : null;
            if (selected != null && book.ids().contains(selected)) {
               book.select(selected);
            } else if (book.ids().size() == 1) {
               book.select((String)book.ids().iterator().next());
               Logger.info("route load: nothing selected in the file, taking the only config '" + book.selected() + "'");
            } else {
               book.select(null);
            }

            if (migrating) {
               if (save(book) && unread == 0) {
                  Files.deleteIfExists(legacyFile());
                  if (Files.isDirectory(legacyDirectory(), new LinkOption[0])) {
                     Stream<Path> files = Files.list(legacyDirectory());

                     try {
                        for (Path path : files.toList()) {
                           Files.deleteIfExists(path);
                        }
                     } catch (Throwable var22) {
                        if (files != null) {
                           try {
                              files.close();
                           } catch (Throwable var17) {
                              var22.addSuppressed(var17);
                           }
                        }

                        throw var22;
                     }

                     if (files != null) {
                        files.close();
                     }

                     Files.deleteIfExists(legacyDirectory());
                  }
               }
            } else {
               FOLDER.synced(directory());
            }

            return loaded;
         } catch (Exception var25) {
            Logger.error("route load failed: " + var25.getMessage());
            return -1;
         }
      }
   }

   private static void keepMeta(Path metadata, boolean migrating) {
      if (!SafeFiles.keepAside(metadata) && !migrating) {
         metaUnsafe = true;
      }
   }

   private static boolean hasProfiles(Path directory) {
      if (!Files.isDirectory(directory, new LinkOption[0])) {
         return false;
      } else {
         try {
            Stream<Path> files = Files.list(directory);

            boolean var2;
            try {
               var2 = files.anyMatch(path -> path.getFileName().toString().endsWith(".json") && !path.getFileName().toString().equals("meta.json"));
            } catch (Throwable var5) {
               if (files != null) {
                  try {
                     files.close();
                  } catch (Throwable var4) {
                     var5.addSuppressed(var4);
                  }
               }

               throw var5;
            }

            if (files != null) {
               files.close();
            }

            return var2;
         } catch (Exception var6) {
            return false;
         }
      }
   }

   static RouteStore.Decoded decodeConfig(RouteBook book, String id, JsonElement value) {
      int[] tally = new int[3];
      JsonArray markers = null;
      if (value.isJsonObject()) {
         JsonObject one = value.getAsJsonObject();
         if (one.has("stasis")) {
            markers = one.getAsJsonArray("stasis");
         }

         if (one.has("rooms")) {
            Iterator raw = one.getAsJsonArray("rooms").iterator();

            label96:
            while (true) {
               String room;
               JsonArray rings;
               while (true) {
                  if (!raw.hasNext()) {
                     break label96;
                  }

                  JsonElement groupElement = (JsonElement)raw.next();

                  try {
                     JsonObject group = groupElement.getAsJsonObject();
                     room = group.has("room") ? group.get("room").getAsString() : null;
                     rings = group.has("rings") ? group.getAsJsonArray("rings") : new JsonArray();
                     break;
                  } catch (RuntimeException var13) {
                     Logger.error("route '" + id + "' has a room group that could not be read: " + groupElement);
                     tally[2]++;
                  }
               }

               for (JsonElement ringElement : rings) {
                  count(tally, restoreEntry(book, id, room, false, ringElement));
               }
            }
         } else {
            for (JsonElement ringElement : one.has("rings") ? one.getAsJsonArray("rings") : new JsonArray()) {
               count(tally, restoreEntry(book, id, null, true, ringElement));
            }
         }
      } else {
         for (JsonElement ringElement : value.getAsJsonArray()) {
            count(tally, restoreEntry(book, id, null, true, ringElement));
         }
      }

      if (markers != null) {
         for (JsonElement raw : markers) {
            try {
               JsonObject encoded = raw.getAsJsonObject();
               book.restoreStasis(id, encoded.has("room") ? encoded.get("room").getAsString() : null, readBlocks(encoded));
            } catch (RuntimeException var12) {
               Logger.error("route '" + id + "' has a stasis marker that could not be read: " + raw);
               tally[2]++;
            }
         }
      }

      return new RouteStore.Decoded(tally[0], tally[1] > 0, tally[2]);
   }

   private static void count(int[] tally, int restored) {
      if (restored < 0) {
         tally[1]++;
      } else if (restored == 0) {
         tally[2]++;
      } else {
         tally[0] += restored;
      }
   }

   private static int restoreEntry(RouteBook book, String id, String room, boolean ownRoom, JsonElement element) {
      try {
         JsonObject encoded = element.getAsJsonObject();
         if (ownRoom) {
            room = encoded.has("room") ? encoded.get("room").getAsString() : null;
         }

         return restoreRing(book, id, room, encoded);
      } catch (RuntimeException var6) {
         Logger.error("route '" + id + "' has a ring that could not be read: " + element + " (" + var6 + ")");
         return 0;
      }
   }

   private static int restoreRing(RouteBook book, String id, String room, JsonObject encoded) {
      if (encoded.has("steps")) {
         return -1;
      } else {
         BlockPos pos = new BlockPos(encoded.get("x").getAsInt(), encoded.get("y").getAsInt(), encoded.get("z").getAsInt());
         Step action = encoded.has("action") ? read(encoded.getAsJsonObject("action")) : null;
         if (action == null) {
            Logger.error("route '" + id + "' has a ring with no readable action: " + encoded);
            return 0;
         } else {
            book.restore(id, new Ring(room, pos, action, encoded.has("start") && encoded.get("start").getAsBoolean()));
            return 1;
         }
      }
   }

   private static void setAside() {
      try {
         Path kept = file().resolveSibling("routes-legacy.json");
         if (Files.exists(file(), new LinkOption[0]) && !Files.exists(kept, new LinkOption[0])) {
            Files.copy(file(), kept);
            Logger.info(
               "route load: this file is the old one-ring-per-room format and was not read. A copy is at " + kept.getFileName() + "; the book starts empty."
            );
         }

         Path keptDir = directory().resolveSibling("routes-legacy");
         if (Files.isDirectory(directory(), new LinkOption[0]) && !Files.exists(keptDir, new LinkOption[0])) {
            Files.createDirectories(keptDir);
            Stream<Path> files = Files.list(directory());

            try {
               files.filter(path -> path.getFileName().toString().endsWith(".json")).forEach(path -> {
                  try {
                     Files.copy(path, keptDir.resolve(path.getFileName()));
                  } catch (Exception var3) {
                  }
               });
            } catch (Throwable var6) {
               if (files != null) {
                  try {
                     files.close();
                  } catch (Throwable var5) {
                     var6.addSuppressed(var5);
                  }
               }

               throw var6;
            }

            if (files != null) {
               files.close();
            }
         }
      } catch (Exception var7) {
         Logger.error("could not set the old route file aside: " + var7.getMessage());
      }
   }

   public static String typeName(Step step) {
      return switch (step) {
         case MessageAction ignored -> "message";
         case WaitTicks ignoredx -> "wait";
         case WaitMessage ignoredxx -> "wait message";
         case RotateAction ignoredxxx -> "look";
         case WaitSecrets ignoredxxxx -> "wait secret";
         case WaitPickUp ignoredxxxxx -> "wait pickup";
         case WaitBat ignoredxxxxxx -> "wait bat";
         case BatZap ignoredxxxxxxx -> "bat";
         case WaitInteract ignoredxxxxxxxx -> "wait interact";
         case GroupStep ignoredxxxxxxxxx -> "group";
         case BreakAction$Destroy ignoredxxxxxxxxxx -> "destroy";
         case BreakAction$Boom ignoredxxxxxxxxxxx -> "boom";
         case SecretAuraAction ignoredxxxxxxxxxxxx -> "secret";
         case EtherwarpAction ignoredxxxxxxxxxxxxx -> "etherwarp";
         case UseItemAction ignoredxxxxxxxxxxxxxx -> "use";
         default -> step.describe();
      };
   }

   private static JsonObject write(Step step) {
      JsonObject out = new JsonObject();
      switch (step) {
         case MessageAction message:
            out.addProperty("type", "msg");
            out.addProperty("text", message.message());
            break;
         case WaitTicks wait:
            out.addProperty("type", "wait");
            out.addProperty("ticks", wait.ticks());
            break;
         case WaitMessage waitx:
            out.addProperty("type", "waitmsg");
            out.addProperty("text", waitx.needle());
            break;
         case RotateAction rotate:
            out.addProperty("type", "look");
            out.addProperty("yaw", rotate.yaw());
            out.addProperty("pitch", rotate.pitch());
            break;
         case WaitSecrets waitxx:
            out.addProperty("type", "waitsecret");
            out.addProperty("count", waitxx.count());
            break;
         case WaitPickUp ignored:
            out.addProperty("type", "waitpickup");
            break;
         case WaitBat ignoredx:
            out.addProperty("type", "waitbat");
            break;
         case BatZap ignoredxx:
            out.addProperty("type", "bat");
            break;
         case WaitInteract waitxxx:
            out.addProperty("type", "waitinteract");
            out.add("blocks", writeBlocks(waitxxx.positions()));
            break;
         case GroupStep group:
            out.addProperty("type", "group");
            JsonArray members = new JsonArray();

            for (Step member : group.steps()) {
               JsonObject written = write(member);
               if (written != null) {
                  members.add(written);
               }
            }

            out.add("steps", members);
            break;
         case BreakAction$Destroy destroy:
            out.addProperty("type", "destroy");
            out.add("blocks", writeBlocks(destroy.positions()));
            break;
         case BreakAction$Boom boom:
            out.addProperty("type", "boom");
            out.add("blocks", writeBlocks(boom.positions()));
            break;
         case SecretAuraAction secrets:
            out.addProperty("type", "secret");
            out.add("blocks", writeBlocks(secrets.positions()));
            break;
         case EtherwarpAction warp:
            out.addProperty("type", "warp");
            out.addProperty("yaw", warp.aim().yaw());
            out.addProperty("pitch", warp.aim().pitch());
            out.add("target", writeBlocks(List.of(warp.target())));
            out.add("landing", writeBlocks(List.of(warp.landing())));
            if (warp.los()) {
               out.addProperty("los", true);
            }
            break;
         case UseItemAction use:
            out.addProperty("type", "use");
            out.addProperty("item", use.item());
            out.add("aims", writeAims(use.aims()));
            if (use.landing() != null) {
               out.add("landing", writeBlocks(List.of(use.landing())));
            }
            break;
         default:
            Logger.error("route step cannot be saved: " + step.describe());
            return null;
      }

      return out;
   }

   private static Step readGroup(JsonObject encoded) {
      List<Step> members = new ArrayList();

      for (JsonElement raw : encoded.getAsJsonArray("steps")) {
         Step member = read(raw.getAsJsonObject());
         if (member == null) {
            return null;
         }

         members.add(member);
      }

      return members.isEmpty() ? null : new GroupStep(members, 0L);
   }

   private static JsonArray writeBlocks(List<BlockPos> blocks) {
      JsonArray out = new JsonArray();

      for (BlockPos pos : blocks) {
         JsonObject encoded = new JsonObject();
         encoded.addProperty("x", pos.getX());
         encoded.addProperty("y", pos.getY());
         encoded.addProperty("z", pos.getZ());
         out.add(encoded);
      }

      return out;
   }

   private static List<BlockPos> readBlocks(JsonObject encoded) {
      return readBlocks(encoded, "blocks");
   }

   private static List<BlockPos> readBlocks(JsonObject encoded, String key) {
      List<BlockPos> blocks = new ArrayList();
      if (!encoded.has(key)) {
         return blocks;
      } else {
         for (JsonElement raw : encoded.getAsJsonArray(key)) {
            JsonObject block = raw.getAsJsonObject();
            blocks.add(new BlockPos(block.get("x").getAsInt(), block.get("y").getAsInt(), block.get("z").getAsInt()));
         }

         return blocks;
      }
   }

   private static JsonArray writeAims(List<Aim> aims) {
      JsonArray out = new JsonArray();

      for (Aim aim : aims) {
         JsonObject encoded = new JsonObject();
         encoded.addProperty("yaw", aim.yaw());
         encoded.addProperty("pitch", aim.pitch());
         out.add(encoded);
      }

      return out;
   }

   private static List<Aim> readAims(JsonObject encoded) {
      List<Aim> aims = new ArrayList();

      for (JsonElement raw : encoded.getAsJsonArray("aims")) {
         JsonObject aim = raw.getAsJsonObject();
         aims.add(new Aim(aim.get("yaw").getAsFloat(), aim.get("pitch").getAsFloat()));
      }

      return aims;
   }

   private static Step read(JsonObject encoded) {
      String var1 = encoded.get("type").getAsString();

      return (Step)(switch (var1) {
         case "msg" -> new MessageAction(encoded.get("text").getAsString());
         case "wait" -> new WaitTicks(encoded.get("ticks").getAsInt());
         case "waitmsg" -> new WaitMessage(encoded.get("text").getAsString(), true);
         case "look" -> new RotateAction(encoded.get("yaw").getAsFloat(), encoded.get("pitch").getAsFloat());
         case "waitsecret" -> new WaitSecrets(encoded.get("count").getAsInt());
         case "waitpickup" -> new WaitPickUp();
         case "waitbat" -> new WaitBat();
         case "bat" -> new BatZap();
         case "waitinteract" -> new WaitInteract(readBlocks(encoded));
         case "group" -> readGroup(encoded);
         case "destroy" -> new BreakAction$Destroy(readBlocks(encoded));
         case "boom" -> new BreakAction$Boom(readBlocks(encoded));
         case "secret" -> new SecretAuraAction(readBlocks(encoded));
         case "use" -> {
            List<BlockPos> landing = readBlocks(encoded, "landing");
            yield new UseItemAction(encoded.get("item").getAsString(), readAims(encoded), landing.isEmpty() ? null : (BlockPos)landing.get(0));
         }
         case "warp" -> {
            List<BlockPos> target = readBlocks(encoded, "target");
            List<BlockPos> landing = readBlocks(encoded, "landing");
            yield !target.isEmpty() && !landing.isEmpty()
               ? new EtherwarpAction(
                  new Aim(encoded.get("yaw").getAsFloat(), encoded.get("pitch").getAsFloat()),
                  (BlockPos)target.get(0),
                  (BlockPos)landing.get(0),
                  encoded.has("los") && encoded.get("los").getAsBoolean()
               )
               : null;
         }
         default -> null;
      });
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
   record Decoded(int loaded, boolean legacy, int unread) {
   }
}
