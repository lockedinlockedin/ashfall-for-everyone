package com.notmeower.client.autop3;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.ProfileFolder;
import com.notmeower.client.impl.utils.SafeFiles;
import com.notmeower.client.impl.utils.TickBlink$Move;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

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
public final class P3Store {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final int FORWARD = 1;
   private static final int BACKWARD = 2;
   private static final int LEFT = 4;
   private static final int RIGHT = 8;
   private static final int JUMP = 16;
   private static final int SHIFT = 32;
   private static final int SPRINT = 64;
   private static Path directory;
   private static Path legacyFile;
   private static final ProfileFolder FOLDER = new ProfileFolder("profile");

   private P3Store() {
   }

   public static Path directory() {
      if (directory == null) {
         directory = ConfigPaths.dungeons("AutoP3");
      }

      return directory;
   }

   public static Path file() {
      return directory();
   }

   public static void file(Path where) {
      directory = where;
      legacyFile = null;
      FOLDER.reset();
   }

   static void legacyFile(Path where) {
      legacyFile = where;
   }

   private static Path legacyFile() {
      return legacyFile == null ? ConfigPaths.root().resolve("autop3.json") : legacyFile;
   }

   private static Path selectedFile() {
      return directory().resolve("selected.txt");
   }

   public static boolean save(P3Book book) {
      String previous = book.selected();
      boolean saved = false;

      try {
         Files.createDirectories(directory());
         Map<String, Path> files = FOLDER.assign(directory(), book.profiles());

         for (Map$Entry<String, Path> entry : files.entrySet()) {
            String name = entry.getKey();
            book.selectSilently(name);
            JsonArray rings = new JsonArray();

            for (P3Ring ring : book.rings()) {
               rings.add(writeRing(ring));
            }

            JsonObject profile = new JsonObject();
            profile.addProperty("id", name);
            profile.add("rings", rings);
            String dbProfile = book.dungeonBreakerProfile(name);
            if (dbProfile != null) {
               profile.addProperty("dungeonBreakerProfile", dbProfile);
            }

            SafeFiles.write(entry.getValue(), GSON.toJson(profile));
         }

         FOLDER.prune(directory(), files);
         if (previous == null) {
            Files.deleteIfExists(selectedFile());
         } else {
            SafeFiles.write(selectedFile(), previous);
         }

         FOLDER.synced(directory());
         saved = true;
      } catch (Exception var13) {
         FOLDER.unsaved();
         Logger.error("autop3 save failed: " + var13.getMessage());
      } finally {
         book.selectSilently(previous);
      }

      return saved;
   }

   public static List<P3Ring> read(String name, String json) {
      List<P3Ring> read = new ArrayList();

      try {
         JsonElement parsed = JsonParser.parseString(json);
         if (!parsed.isJsonObject()) {
            Logger.error("autop3 route " + name + " is not a json object");
            return read;
         }

         JsonElement rings = parsed.getAsJsonObject().get("rings");
         if (rings == null || !rings.isJsonArray()) {
            Logger.error("autop3 route " + name + " has no rings array");
            return read;
         }

         readAll(name, rings.getAsJsonArray(), read);
      } catch (Exception var5) {
         Logger.error("autop3 route " + name + " failed to parse: " + var5.getMessage());
      }

      return read;
   }

   private static int readAll(String profile, JsonArray rings, List<P3Ring> into) {
      int unread = 0;

      for (int i = 0; i < rings.size(); i++) {
         int before = into.size();

         try {
            if (!readRings(profile, rings.get(i), into)) {
               unread++;
            }
         } catch (RuntimeException var7) {
            into.subList(before, into.size()).clear();
            Logger.error("autop3 profile " + profile + " ring " + (i + 1) + " could not be read: " + var7);
            unread++;
         }
      }

      return unread;
   }

   public static int load(P3Book book) {
      if (Files.isDirectory(directory(), new LinkOption[0])) {
         int loaded = loadProfiles(book, false);
         if (loaded >= 0) {
            return loaded;
         }
      }

      Path legacy = legacyFile();
      if (!Files.isRegularFile(legacy, new LinkOption[0])) {
         return -1;
      } else {
         try {
            JsonElement parsed = JsonParser.parseString(Files.readString(legacy));
            if (!parsed.isJsonObject()) {
               return -1;
            } else {
               JsonObject root = parsed.getAsJsonObject();
               JsonElement profiles = root.get("profiles");
               if (profiles != null && profiles.isJsonObject()) {
                  int count = 0;
                  int unread = 0;

                  for (Map$Entry<String, JsonElement> entry : profiles.getAsJsonObject().entrySet()) {
                     if (!entry.getValue().isJsonObject()) {
                        unread++;
                     } else {
                        JsonElement rings = entry.getValue().getAsJsonObject().get("rings");
                        List<P3Ring> read = new ArrayList();
                        if (rings != null && rings.isJsonArray()) {
                           unread += readAll(entry.getKey(), rings.getAsJsonArray(), read);
                        }

                        book.put(entry.getKey(), read);
                        count += read.size();
                     }
                  }

                  if (root.has("selected") && root.get("selected").isJsonPrimitive()) {
                     book.selectSilently(root.get("selected").getAsString());
                  }

                  if (save(book) && unread == 0) {
                     Files.deleteIfExists(legacy);
                  }

                  Logger.info("autop3 loaded, profiles=" + book.profiles().size() + ", rings=" + count);
                  return count;
               } else {
                  return 0;
               }
            }
         } catch (Exception var11) {
            Logger.error("autop3 load failed: " + var11.getMessage());
            return -1;
         }
      }
   }

   private static int loadProfiles(P3Book book, boolean again) {
      List<Path> profiles;
      if (again && !Files.isDirectory(directory(), new LinkOption[0])) {
         profiles = List.of();
      } else {
         try {
            Stream<Path> files = Files.list(directory());

            try {
               profiles = files.filter(x$0 -> Files.isRegularFile(x$0, new LinkOption[0]))
                  .filter(path -> path.getFileName().toString().endsWith(".json"))
                  .sorted()
                  .toList();
            } catch (Throwable var8) {
               if (files != null) {
                  try {
                     files.close();
                  } catch (Throwable var6) {
                     var8.addSuppressed(var6);
                  }
               }

               throw var8;
            }

            if (files != null) {
               files.close();
            }
         } catch (Exception var9) {
            Logger.error("autop3 load failed: " + var9.getMessage());
            return -1;
         }
      }

      if (profiles.isEmpty() && !again) {
         return -1;
      } else {
         FOLDER.reset();
         if (again) {
            book.forgetProfiles();
         }

         int count = 0;

         for (Path profile : profiles) {
            count += loadProfile(book, profile);
         }

         try {
            if (Files.isRegularFile(selectedFile(), new LinkOption[0])) {
               book.selectSilently(Files.readString(selectedFile(), StandardCharsets.UTF_8).trim());
            }
         } catch (Exception var7) {
            Logger.error("autop3 could not read the selected profile: " + var7.getMessage());
         }

         FOLDER.synced(directory());
         Logger.info("autop3 loaded, profiles=" + book.profiles().size() + ", rings=" + count);
         return count;
      }
   }

   public static boolean refresh(P3Book book) {
      if (!FOLDER.changedOnDisk(directory())) {
         return false;
      } else {
         String selected = book.selected();
         if (loadProfiles(book, true) < 0) {
            return false;
         } else {
            if (selected != null) {
               book.selectSilently(selected);
            }

            return true;
         }
      }
   }

   private static int loadProfile(P3Book book, Path profile) {
      try {
         String name = profile.getFileName().toString();
         name = name.substring(0, name.length() - 5);
         JsonObject object = JsonParser.parseString(Files.readString(profile, StandardCharsets.UTF_8)).getAsJsonObject();
         if (object.has("id") && object.get("id").isJsonPrimitive()) {
            name = object.get("id").getAsString();
         }

         JsonElement encoded = object.get("rings");
         List<P3Ring> rings = new ArrayList();
         int unread = 0;
         if (encoded != null && encoded.isJsonArray()) {
            unread = readAll(name, encoded.getAsJsonArray(), rings);
         } else if (encoded != null) {
            Logger.error("autop3 profile " + name + " has a rings entry that is not a list");
            unread = 1;
         }

         if (unread > 0 && !SafeFiles.keepAside(profile)) {
            return 0;
         } else {
            book.put(name, rings);
            FOLDER.loaded(name.trim().toLowerCase(Locale.ROOT), profile);
            JsonElement dbProfile = object.get("dungeonBreakerProfile");
            if (dbProfile != null && dbProfile.isJsonPrimitive()) {
               book.assignDungeonBreakerProfile(name, dbProfile.getAsString());
            }

            return rings.size();
         }
      } catch (Exception var8) {
         Logger.error("autop3 profile " + profile.getFileName() + " could not be read and was left as it is: " + var8.getMessage());
         return 0;
      }
   }

   private static JsonObject writeRing(P3Ring ring) {
      JsonObject written = writeAction(ring.action());
      written.addProperty("x", ring.centre().x);
      written.addProperty("y", ring.centre().y);
      written.addProperty("z", ring.centre().z);
      written.addProperty("radius", ring.radius());
      written.addProperty("height", ring.height());
      writeGates(written, ring.gates());
      if (ring.delay() > 0) {
         written.addProperty("delay", ring.delay());
      }

      return written;
   }

   private static void writeGates(JsonObject into, List<P3Gate> gates) {
      if (!gates.isEmpty()) {
         JsonArray written = new JsonArray();

         for (P3Gate gate : gates) {
            written.add(writeGate(gate));
         }

         into.add("gates", written);
      }
   }

   private static JsonObject writeGate(P3Gate gate) {
      JsonObject encoded = new JsonObject();
      encoded.addProperty("kind", gate.kind().name());
      if (!gate.phrase().isEmpty()) {
         encoded.addProperty("phrase", gate.phrase());
      }

      return encoded;
   }

   private static boolean readRings(String profile, JsonElement element, List<P3Ring> into) {
      if (!element.isJsonObject()) {
         return false;
      } else {
         JsonObject read = element.getAsJsonObject();
         if (read.has("x") && read.has("y") && read.has("z")) {
            Vec3 centre = new Vec3(read.get("x").getAsDouble(), read.get("y").getAsDouble(), read.get("z").getAsDouble());
            double radius = read.has("radius") ? read.get("radius").getAsDouble() : 0.5;
            double height = read.has("height") ? read.get("height").getAsDouble() : 1.0;
            JsonElement actions = read.get("actions");
            if (actions != null && actions.isJsonArray()) {
               P3Ring last = null;
               boolean whole = true;

               for (JsonElement encoded : actions.getAsJsonArray()) {
                  P3Action action = readAction(profile, encoded);
                  if (action == null) {
                     whole = false;
                  } else {
                     P3Ring ring = new P3Ring(centre, radius, height, action);
                     whole &= readGates(profile, encoded.getAsJsonObject(), ring) & keptUntil(encoded.getAsJsonObject(), action);
                     into.add(ring);
                     last = ring;
                  }
               }

               if (last != null) {
                  whole &= readGates(profile, read, last);
               }

               return whole;
            } else {
               P3Action action = readAction(profile, read);
               if (action == null) {
                  return false;
               } else {
                  P3Ring ring = new P3Ring(centre, radius, height, action);
                  boolean whole = readGates(profile, read, ring) && keptUntil(read, action);
                  if (read.has("delay")) {
                     ring.delay(read.get("delay").getAsInt());
                  }

                  into.add(ring);
                  return whole;
               }
            }
         } else {
            Logger.error("autop3 profile " + profile + " has a ring with no position");
            return false;
         }
      }
   }

   private static boolean keptUntil(JsonObject read, P3Action action) {
      return !(action instanceof P3Action$Freeze freeze && freeze.until() == null && read.has("until"));
   }

   private static boolean readGates(String profile, JsonObject read, P3Ring ring) {
      JsonElement gates = read.get("gates");
      if (gates != null && gates.isJsonArray()) {
         boolean whole = true;

         for (JsonElement encoded : gates.getAsJsonArray()) {
            P3Gate gate = readGate(profile, encoded);
            if (gate != null) {
               ring.gate(gate);
            } else {
               whole = false;
            }
         }

         return whole;
      } else {
         return true;
      }
   }

   private static P3Gate readGate(String profile, JsonElement element) {
      if (!element.isJsonObject()) {
         return null;
      } else {
         JsonObject read = element.getAsJsonObject();
         String kind = read.has("kind") ? read.get("kind").getAsString() : "";

         try {
            return new P3Gate(P3Gate$Kind.valueOf(kind.toUpperCase(Locale.ROOT)), read.has("phrase") ? read.get("phrase").getAsString() : "");
         } catch (IllegalArgumentException var5) {
            Logger.error("autop3 profile " + profile + " has an unknown ring gate: " + kind);
            return null;
         }
      }
   }

   private static Boolean optionalBoolean(JsonObject read, String key) {
      return read.has(key) && !read.get(key).isJsonNull() ? read.get(key).getAsBoolean() : null;
   }

   private static JsonObject writeAction(P3Action action) {
      JsonObject written = new JsonObject();
      switch (action) {
         case P3Action$Walk walk:
            written.addProperty("type", "walk");
            written.addProperty("yaw", walk.yaw());
            written.addProperty("pitch", walk.pitch());
            if (walk.rotationFix() != null) {
               written.addProperty("rotationFix", walk.rotationFix());
            }

            if (walk.strafe() != null) {
               written.addProperty("strafe45", walk.strafe());
            }
            break;
         case P3Action$Look look:
            written.addProperty("type", "look");
            written.addProperty("yaw", look.yaw());
            written.addProperty("pitch", look.pitch());
            if (look.server()) {
               written.addProperty("server", true);
            }
            break;
         case P3Action$Boom boom:
            written.addProperty("type", "boom");
            written.addProperty("yaw", boom.yaw());
            written.addProperty("pitch", boom.pitch());
            break;
         case P3Action$Bonzo bonzo:
            written.addProperty("type", "bonzo");
            written.addProperty("yaw", bonzo.yaw());
            written.addProperty("pitch", bonzo.pitch());
            if (bonzo.fix() != null) {
               written.addProperty("bonzoFix", bonzo.fix());
            }
            break;
         case P3Action$Block block:
            written.addProperty("type", "block");
            written.addProperty("ax", block.against().getX());
            written.addProperty("ay", block.against().getY());
            written.addProperty("az", block.against().getZ());
            written.addProperty("face", block.face().getName());
            written.addProperty("item", block.item());
            break;
         case P3Action$Stop stop:
            written.addProperty("type", "stop");
            if (stop.release()) {
               written.addProperty("release", true);
            }
            break;
         case P3Action$Freeze freeze:
            written.addProperty("type", "freeze");
            if (freeze.ticks() > 0) {
               written.addProperty("ticks", freeze.ticks());
            }

            if (freeze.until() != null) {
               written.add("until", writeGate(freeze.until()));
            }
            break;
         case P3Action$Jump ignored:
            written.addProperty("type", "jump");
            break;
         case P3Action$Edge edge:
            written.addProperty("type", "edge");
            if (edge.early()) {
               written.addProperty("early", true);
            }
            break;
         case P3Action$Align align:
            written.addProperty("type", "align");
            if (align.instant()) {
               written.addProperty("instant", true);
            }
            break;
         case P3Action$Timer timer:
            written.addProperty("type", "timer");
            written.addProperty("cap", timer.cap());
            break;
         case P3Action$Stopwatch stopwatch:
            written.addProperty("type", "stopwatch");
            written.addProperty("phase", stopwatch.start() ? "start" : "stop");
            if (stopwatch.proper()) {
               written.addProperty("proper", true);
            }
            break;
         case P3Action$Toggle toggle:
            written.addProperty("type", "toggle");
            written.addProperty("module", toggle.module());
            written.addProperty("on", toggle.on());
            break;
         case P3Action$Blink blink:
            written.addProperty("type", "blink");
            written.addProperty("ticks", blink.ticks());
            JsonArray route = new JsonArray();

            for (TickBlink$Move move : blink.route()) {
               JsonObject frame = new JsonObject();
               frame.addProperty("yaw", move.yaw());
               frame.addProperty("pitch", move.pitch());
               frame.addProperty("input", pack(move.input()));
               route.add(frame);
            }

            written.add("route", route);
            if (!blink.path().isEmpty()) {
               JsonArray path = new JsonArray();

               for (Vec3 point : blink.path()) {
                  JsonArray xyz = new JsonArray();
                  xyz.add(Math.round(point.x * 1000.0) / 1000.0);
                  xyz.add(Math.round(point.y * 1000.0) / 1000.0);
                  xyz.add(Math.round(point.z * 1000.0) / 1000.0);
                  path.add(xyz);
               }

               written.add("path", path);
            }

            P3Action$Blink.Start start = blink.start();
            if (start != null) {
               JsonObject from = new JsonObject();
               from.addProperty("x", start.offset().x);
               from.addProperty("y", start.offset().y);
               from.addProperty("z", start.offset().z);
               from.addProperty("vx", start.velocity().x);
               from.addProperty("vy", start.velocity().y);
               from.addProperty("vz", start.velocity().z);
               from.addProperty("ground", start.onGround());
               from.addProperty("crouched", start.crouched());
               from.addProperty("sprinting", start.sprinting());
               written.add("start", from);
            }
            break;
         case P3Action$Say say:
            written.addProperty("type", "chat");
            written.addProperty("text", say.text());
            break;
         case P3Action$Command command:
            written.addProperty("type", "command");
            written.addProperty("line", command.line());
            break;
         case P3Action$Leap leap:
            written.addProperty("type", "leap");
            written.addProperty("target", leap.target());
            break;
         case P3Action$Key key:
            written.addProperty("type", "key");
            written.addProperty("key", key.key());
            written.addProperty("hold", key.hold());
            break;
         default:
            throw new MatchException(null, null);
      }

      return written;
   }

   private static P3Action readAction(String profile, JsonElement element) {
      if (!element.isJsonObject()) {
         return null;
      } else {
         JsonObject read = element.getAsJsonObject();
         String type = read.has("type") ? read.get("type").getAsString() : "";

         return (P3Action)(switch (type) {
            case "walk" -> new P3Action$Walk(
               read.get("yaw").getAsFloat(), read.get("pitch").getAsFloat(), optionalBoolean(read, "rotationFix"), optionalBoolean(read, "strafe45")
            );
            case "look" -> new P3Action$Look(
               read.get("yaw").getAsFloat(), read.get("pitch").getAsFloat(), read.has("server") && read.get("server").getAsBoolean()
            );
            case "boom" -> new P3Action$Boom(read.get("yaw").getAsFloat(), read.get("pitch").getAsFloat());
            case "bonzo" -> new P3Action$Bonzo(read.get("yaw").getAsFloat(), read.get("pitch").getAsFloat(), optionalBoolean(read, "bonzoFix"));
            case "block" -> {
               Direction face = read.has("face") ? Direction.byName(read.get("face").getAsString()) : null;
               if (face != null && read.has("ax") && read.has("ay") && read.has("az")) {
                  yield new P3Action$Block(
                     new BlockPos(read.get("ax").getAsInt(), read.get("ay").getAsInt(), read.get("az").getAsInt()),
                     face,
                     read.has("item") ? read.get("item").getAsString() : ""
                  );
               } else {
                  Logger.error("autop3 profile " + profile + " has a block ring without a face to place against");
                  yield null;
               }
            }
            case "stop" -> new P3Action$Stop(read.has("release") && read.get("release").getAsBoolean());
            case "freeze" -> new P3Action$Freeze(
               read.has("ticks") ? read.get("ticks").getAsInt() : 0, read.has("until") ? readGate(profile, read.get("until")) : null
            );
            case "jump" -> new P3Action$Jump();
            case "edge" -> new P3Action$Edge(read.has("early") && read.get("early").getAsBoolean());
            case "align" -> new P3Action$Align(read.has("instant") && read.get("instant").getAsBoolean());
            case "timer" -> new P3Action$Timer(read.has("cap") ? read.get("cap").getAsInt() : 40);
            case "stopwatch" -> {
               String var13 = read.has("phase") ? read.get("phase").getAsString().toLowerCase(Locale.ROOT) : "";
               switch (var13) {
                  case "start":
                     yield new P3Action$Stopwatch(true);
                  case "stop":
                     yield new P3Action$Stopwatch(false, read.has("proper") && read.get("proper").getAsBoolean());
                  default:
                     Logger.error("autop3 profile " + profile + " has an unknown stopwatch phase");
                     yield null;
               }
            }
            case "toggle" -> {
               if (read.has("module") && !read.get("module").getAsString().isBlank()) {
                  yield new P3Action$Toggle(read.get("module").getAsString(), !read.has("on") || read.get("on").getAsBoolean());
               } else {
                  Logger.error("autop3 profile " + profile + " has a toggle ring without a module");
                  yield null;
               }
            }
            case "blink" -> {
               List<TickBlink$Move> route = new ArrayList();
               JsonElement frames = read.get("route");
               if (frames != null && frames.isJsonArray()) {
                  for (JsonElement frame : frames.getAsJsonArray()) {
                     JsonObject encoded = frame.getAsJsonObject();
                     route.add(new TickBlink$Move(encoded.get("yaw").getAsFloat(), encoded.get("pitch").getAsFloat(), unpack(encoded.get("input").getAsInt())));
                  }
               }

               List<Vec3> path = new ArrayList();
               JsonElement points = read.get("path");
               if (points != null && points.isJsonArray()) {
                  for (JsonElement point : points.getAsJsonArray()) {
                     JsonArray xyz = point.getAsJsonArray();
                     path.add(new Vec3(xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble()));
                  }
               }

               P3Action$Blink.Start start = null;
               if (read.has("start") && read.get("start").isJsonObject()) {
                  JsonObject from = read.getAsJsonObject("start");
                  start = new P3Action$Blink.Start(
                     new Vec3(from.get("x").getAsDouble(), from.get("y").getAsDouble(), from.get("z").getAsDouble()),
                     new Vec3(from.get("vx").getAsDouble(), from.get("vy").getAsDouble(), from.get("vz").getAsDouble()),
                     from.get("ground").getAsBoolean(),
                     from.get("crouched").getAsBoolean(),
                     from.get("sprinting").getAsBoolean()
                  );
               }

               yield new P3Action$Blink(read.get("ticks").getAsInt(), route, path, start);
            }
            case "chat" -> new P3Action$Say(read.get("text").getAsString());
            case "command" -> new P3Action$Command(read.get("line").getAsString());
            case "leap" -> new P3Action$Leap(read.get("target").getAsString());
            case "key" -> new P3Action$Key(read.get("key").getAsString(), read.has("hold") && read.get("hold").getAsBoolean());
            default -> {
               Logger.error("autop3 profile " + profile + " has an unknown action type: " + type);
               yield null;
            }
         });
      }
   }

   static int pack(Input input) {
      return (input.forward() ? 1 : 0)
         | (input.backward() ? 2 : 0)
         | (input.left() ? 4 : 0)
         | (input.right() ? 8 : 0)
         | (input.jump() ? 16 : 0)
         | (input.shift() ? 32 : 0)
         | (input.sprint() ? 64 : 0);
   }

   static Input unpack(int bits) {
      return new Input((bits & 1) != 0, (bits & 2) != 0, (bits & 4) != 0, (bits & 8) != 0, (bits & 16) != 0, (bits & 32) != 0, (bits & 64) != 0);
   }
}
