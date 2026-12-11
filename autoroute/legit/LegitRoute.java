package com.notmeower.client.autoroute.legit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.autoroute.legit.LegitRing.Frame;
import com.notmeower.client.autoroute.legit.LegitRing.Item;
import com.notmeower.client.autoroute.legit.LegitRing.Kind;
import com.notmeower.client.autoroute.legit.LegitRing.Wait;
import com.notmeower.client.autoroute.legit.LegitRoute.Placed;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.SafeFiles;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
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
public final class LegitRoute {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private final List<LegitRing> rings = new ArrayList();
   private final Map<String, List<BlockPos>> breakable = new LinkedHashMap();
   public static final String WORLD = "";
   private int version;

   public List<LegitRing> rings() {
      return this.rings;
   }

   public int version() {
      return this.version;
   }

   public void add(LegitRing ring) {
      this.rings.add(ring);
      this.changed();
   }

   public LegitRing removeLast() {
      if (this.rings.isEmpty()) {
         return null;
      } else {
         LegitRing gone = (LegitRing)this.rings.remove(this.rings.size() - 1);
         this.changed();
         return gone;
      }
   }

   public void replace(LegitRing old, LegitRing with) {
      for (int at = 0; at < this.rings.size(); at++) {
         if (this.rings.get(at) == old) {
            this.rings.set(at, with);
            this.changed();
            return;
         }
      }
   }

   public void insertAfter(LegitRing after, LegitRing ring) {
      for (int at = 0; at < this.rings.size(); at++) {
         if (this.rings.get(at) == after) {
            this.rings.add(at + 1, ring);
            this.changed();
            return;
         }
      }

      this.add(ring);
   }

   public void remove(LegitRing ring) {
      if (this.rings.removeIf(each -> each == ring)) {
         this.changed();
      }
   }

   public void removeAll(Collection<LegitRing> gone) {
      if (this.rings.removeIf(each -> gone.stream().anyMatch(ring -> ring == each))) {
         this.changed();
      }
   }

   public void restore(List<LegitRing> before) {
      this.rings.clear();
      this.rings.addAll(before);
      this.changed();
   }

   public void clear() {
      this.rings.clear();
      this.changed();
   }

   public void changed() {
      this.version++;
      this.save();
   }

   public List<Placed> placed(Room here) {
      List<Placed> out = new ArrayList();
      String name = here != null && here.located() ? here.data().name() : null;

      for (LegitRing ring : this.rings) {
         boolean ours = name == null ? ring.room() == null : name.equals(ring.room());
         if (ours) {
            out.add(new Placed(ring.toWorld(name == null ? null : here), ring));
         }
      }

      return out;
   }

   public static String keyOf(Room here) {
      return here != null && here.located() ? here.data().name() : "";
   }

   public List<BlockPos> breakable(String key) {
      return (List<BlockPos>)this.breakable.computeIfAbsent(key, k -> new ArrayList());
   }

   public List<BlockPos> breakableIn(Room here) {
      List<BlockPos> relative = (List<BlockPos>)this.breakable.get(keyOf(here));
      if (relative == null) {
         return List.of();
      } else {
         boolean located = here != null && here.located();
         return relative.stream().map(pos -> located ? here.toWorld(pos) : pos).toList();
      }
   }

   private static Path file() {
      return ConfigPaths.dungeons("LegitAutoRoutes").resolve("route.json");
   }

   private void save() {
      JsonArray list = new JsonArray();

      for (LegitRing ring : this.rings) {
         list.add(writeRing(ring));
      }

      JsonObject root = new JsonObject();
      root.add("rings", list);
      JsonObject blocks = new JsonObject();
      this.breakable.forEach((key, positions) -> {
         if (!positions.isEmpty()) {
            blocks.add(key, writeAll(positions));
         }
      });
      root.add("breakable", blocks);

      try {
         Files.createDirectories(file().getParent());
         SafeFiles.write(file(), GSON.toJson(root));
      } catch (Exception var5) {
         Logger.error("legit routes: save failed error=" + var5.getMessage());
      }
   }

   private static JsonObject writeRing(LegitRing ring) {
      JsonObject one = new JsonObject();
      writeScalars(one, ring);
      if (!ring.path().isEmpty()) {
         one.add("path", writePath(ring));
      }

      if (!ring.waits().isEmpty()) {
         one.add("waits", writeWaits(ring));
      }

      if (!ring.offset().equals(Vec3.ZERO)) {
         JsonArray offset = new JsonArray();
         offset.add(Math.round(ring.offset().x * 1000.0) / 1000.0);
         offset.add(Math.round(ring.offset().y * 1000.0) / 1000.0);
         offset.add(Math.round(ring.offset().z * 1000.0) / 1000.0);
         one.add("offset", offset);
      }

      if (!Float.isNaN(ring.yaw())) {
         one.addProperty("yaw", ring.yaw());
         one.addProperty("pitch", ring.pitch());
      }

      if (!ring.frames().isEmpty()) {
         one.add("frames", writeFrames(ring));
      }

      return one;
   }

   private static void writeScalars(JsonObject one, LegitRing ring) {
      if (ring.room() != null) {
         one.addProperty("room", ring.room());
      }

      one.add("pos", write(ring.pos()));
      one.addProperty("kind", ring.kind().id());
      if (ring.target() != null) {
         one.add("target", write(ring.target()));
      }

      one.add("blocks", writeAll(ring.blocks()));
      one.add("secrets", writeAll(ring.secrets()));
      if (ring.speed() != -1) {
         one.addProperty("speed", ring.speed());
      }

      if (ring.human() != -1) {
         one.addProperty("human", ring.human());
      }

      if (ring.start()) {
         one.addProperty("start", true);
      }

      if (ring.width() != 0.5) {
         one.addProperty("width", ring.width());
      }

      if (ring.pickups() > 0) {
         one.addProperty("pickups", ring.pickups());
      }

      if (ring.silent()) {
         one.addProperty("silent", true);
      }

      if (ring.clicks() > 0) {
         one.addProperty("clicks", ring.clicks());
      }

      if (ring.bats() > 0) {
         one.addProperty("bats", ring.bats());
      }

      if (ring.chained()) {
         one.addProperty("chained", true);
      }

      if (ring.window()) {
         one.addProperty("window", true);
      }

      if (ring.speedStat() > 0.0F) {
         one.addProperty("speedStat", Math.round(ring.speedStat()));
      }
   }

   private static JsonArray writePath(LegitRing ring) {
      JsonArray path = new JsonArray();

      for (Vec3 point : ring.path()) {
         JsonArray xyz = new JsonArray();
         xyz.add(Math.round(point.x * 100.0) / 100.0);
         xyz.add(Math.round(point.y * 100.0) / 100.0);
         xyz.add(Math.round(point.z * 100.0) / 100.0);
         path.add(xyz);
      }

      return path;
   }

   private static JsonArray writeWaits(LegitRing ring) {
      JsonArray waits = new JsonArray();

      for (Wait wait : ring.waits()) {
         JsonArray one11 = new JsonArray();
         one11.add(wait.frame());
         one11.add(wait.clicks());
         one11.add(wait.bats());
         one11.add(wait.pickups());
         one11.add(wait.pos().getX());
         one11.add(wait.pos().getY());
         one11.add(wait.pos().getZ());
         one11.add(Math.round(wait.offset().x * 1000.0) / 1000.0);
         one11.add(Math.round(wait.offset().y * 1000.0) / 1000.0);
         one11.add(Math.round(wait.offset().z * 1000.0) / 1000.0);
         one11.add(wait.width());
         waits.add(one11);
      }

      return waits;
   }

   private static JsonArray writeFrames(LegitRing ring) {
      JsonArray frames = new JsonArray();

      for (Frame frame : ring.frames()) {
         JsonArray one4 = new JsonArray();
         one4.add(Math.round(frame.yaw() * 1000.0F) / 1000.0F);
         one4.add(Math.round(frame.pitch() * 1000.0F) / 1000.0F);
         one4.add(frame.keys());
         one4.add(frame.item().ordinal());
         frames.add(one4);
      }

      return frames;
   }

   public void load() {
      this.rings.clear();
      this.breakable.clear();
      Path file = file();
      if (Files.isRegularFile(file, new LinkOption[0])) {
         try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (root.has("breakable")) {
               root.getAsJsonObject("breakable")
                  .entrySet()
                  .forEach(entry -> this.breakable.put((String)entry.getKey(), readAll(((JsonElement)entry.getValue()).getAsJsonArray())));
            }

            for (JsonElement element : root.getAsJsonArray("rings")) {
               this.rings.add(readRing(element.getAsJsonObject()));
            }
         } catch (Exception var5) {
            Logger.error("legit routes: load failed file=" + file + " error=" + var5.getMessage());
         }

         int before = this.rings.size();
         List<LegitRing> merged = mergeWaits(this.rings);
         this.rings.clear();
         this.rings.addAll(merged);
         if (this.rings.size() != before) {
            Logger.info("legit routes: secret waits put back inside their recordings, rings " + before + " -> " + this.rings.size());
            this.changed();
         }

         this.version++;
      }
   }

   private static LegitRing readRing(JsonObject one) {
      Kind kind = Kind.valueOf(one.get("kind").getAsString().toUpperCase(Locale.ROOT));
      return new LegitRing(
         one.has("room") ? one.get("room").getAsString() : null,
         read(one.getAsJsonArray("pos")),
         kind,
         one.has("target") ? read(one.getAsJsonArray("target")) : null,
         readAll(one.getAsJsonArray("blocks")),
         readAll(one.getAsJsonArray("secrets")),
         intOr(one, "speed", -1),
         intOr(one, "human", -1),
         flag(one, "start"),
         one.has("width") ? one.get("width").getAsDouble() : 0.5,
         intOr(one, "pickups", 0),
         flag(one, "silent"),
         floatOr(one, "yaw", Float.NaN),
         floatOr(one, "pitch", Float.NaN),
         readFrames(one.getAsJsonArray("frames")),
         intOr(one, "clicks", 0),
         intOr(one, "bats", 0),
         flag(one, "chained"),
         flag(one, "window"),
         floatOr(one, "speedStat", 0.0F),
         readOffset(one),
         readWaits(one.getAsJsonArray("waits")),
         readPath(one.getAsJsonArray("path"))
      );
   }

   private static Vec3 readOffset(JsonObject one) {
      if (!one.has("offset")) {
         return Vec3.ZERO;
      } else {
         JsonArray offset = one.getAsJsonArray("offset");
         return new Vec3(offset.get(0).getAsDouble(), offset.get(1).getAsDouble(), offset.get(2).getAsDouble());
      }
   }

   private static int intOr(JsonObject one, String key, int fallback) {
      return one.has(key) ? one.get(key).getAsInt() : fallback;
   }

   private static float floatOr(JsonObject one, String key, float fallback) {
      return one.has(key) ? one.get(key).getAsFloat() : fallback;
   }

   private static boolean flag(JsonObject one, String key) {
      return one.has(key) && one.get(key).getAsBoolean();
   }

   private static List<Vec3> readPath(JsonArray array) {
      List<Vec3> out = new ArrayList();
      if (array != null) {
         for (JsonElement element : array) {
            JsonArray xyz = element.getAsJsonArray();
            out.add(new Vec3(xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble()));
         }
      }

      return out;
   }

   private static List<Wait> readWaits(JsonArray array) {
      List<Wait> out = new ArrayList();
      if (array == null) {
         return out;
      } else {
         for (JsonElement element : array) {
            JsonArray w = element.getAsJsonArray();
            out.add(
               new Wait(
                  w.get(0).getAsInt(),
                  w.get(1).getAsInt(),
                  w.get(2).getAsInt(),
                  w.get(3).getAsInt(),
                  new BlockPos(w.get(4).getAsInt(), w.get(5).getAsInt(), w.get(6).getAsInt()),
                  new Vec3(w.get(7).getAsDouble(), w.get(8).getAsDouble(), w.get(9).getAsDouble()),
                  w.get(10).getAsDouble()
               )
            );
         }

         return out;
      }
   }

   static List<LegitRing> mergeWaits(List<LegitRing> in) {
      List<LegitRing> out = new ArrayList();

      for (LegitRing ring : in) {
         if (ring.kind() == Kind.RECORD && ring.window() && !ring.frames().isEmpty()) {
            Wait wait = new Wait(0, ring.clicks(), ring.bats(), ring.pickups(), ring.pos(), ring.offset(), ring.width());
            LegitRing previous = out.isEmpty() ? null : (LegitRing)out.getLast();
            boolean joins = ring.chained() && previous != null && previous.kind() == Kind.RECORD && Objects.equals(previous.room(), ring.room());
            if (joins) {
               out.set(out.size() - 1, joinWindow(previous, ring, wait));
            } else {
               out.add(windowAlone(ring, wait));
            }
         } else {
            out.add(ring);
         }
      }

      return out;
   }

   private static LegitRing joinWindow(LegitRing previous, LegitRing ring, Wait wait) {
      List<Frame> frames = new ArrayList(previous.frames());
      int at = frames.size();
      frames.addAll(ring.frames());
      List<Vec3> path = new ArrayList(previous.path());
      path.addAll(ring.path());
      LegitRing merged = previous.withFrames(frames, path.size() == frames.size() ? path : List.of())
         .withWait(new Wait(at, wait.clicks(), wait.bats(), wait.pickups(), wait.pos(), wait.offset(), wait.width()));

      for (Wait later : ring.waits()) {
         merged = merged.withWait(new Wait(at + later.frame(), later.clicks(), later.bats(), later.pickups(), later.pos(), later.offset(), later.width()));
      }

      return merged;
   }

   private static LegitRing windowAlone(LegitRing ring, Wait wait) {
      return new LegitRing(
            ring.room(),
            ring.pos(),
            ring.kind(),
            ring.target(),
            ring.blocks(),
            ring.secrets(),
            ring.speed(),
            ring.human(),
            ring.start(),
            0.5,
            0,
            ring.silent(),
            ring.yaw(),
            ring.pitch(),
            ring.frames(),
            0,
            0,
            ring.chained(),
            false,
            ring.speedStat(),
            ring.offset(),
            ring.waits()
         )
         .withWait(wait);
   }

   private static List<Frame> readFrames(JsonArray array) {
      List<Frame> out = new ArrayList();
      if (array != null) {
         Item[] items = Item.values();

         for (JsonElement element : array) {
            JsonArray f = element.getAsJsonArray();
            out.add(new Frame(f.get(0).getAsFloat(), f.get(1).getAsFloat(), f.get(2).getAsInt(), items[f.get(3).getAsInt()]));
         }
      }

      return out;
   }

   private static JsonArray write(BlockPos pos) {
      JsonArray xyz = new JsonArray();
      xyz.add(pos.getX());
      xyz.add(pos.getY());
      xyz.add(pos.getZ());
      return xyz;
   }

   private static JsonArray writeAll(List<BlockPos> positions) {
      JsonArray out = new JsonArray();
      positions.forEach(pos -> out.add(write(pos)));
      return out;
   }

   private static BlockPos read(JsonArray xyz) {
      return new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
   }

   private static List<BlockPos> readAll(JsonArray array) {
      List<BlockPos> out = new ArrayList();
      if (array != null) {
         array.forEach(element -> out.add(read(element.getAsJsonArray())));
      }

      return out;
   }
}
