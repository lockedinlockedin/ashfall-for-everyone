package com.notmeower.client.etherpath.landing;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.graph.EdgeCast;
import com.notmeower.client.etherpath.graph.EdgeCast$Prepared;
import com.notmeower.client.etherpath.graph.EtherGeometry;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.RoomGraphs$Bounds;
import com.notmeower.client.etherpath.landing.LandingCatalog.1;
import com.notmeower.client.etherpath.landing.LandingCatalog.Coverage;
import com.notmeower.client.etherpath.landing.LandingCatalog.Header;
import com.notmeower.client.etherpath.landing.LandingCatalog.Placed;
import com.notmeower.client.etherpath.landing.LandingCatalog.Stored;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomData;
import com.notmeower.client.impl.dungeon.rooms.RoomRotation;
import com.notmeower.client.impl.dungeon.rooms.Rooms;
import com.notmeower.client.impl.utils.ConfigPaths;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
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
public final class LandingCatalog {
   public static final int REQUIRED_ROOMS = 130;
   public static final int VERSION = 3;
   private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
   private static final Pattern HEADER = Pattern.compile("^\\{\"version\":(-?\\d+),\"room\":\"((?:[^\"\\\\]|\\\\.)*)\",\"landings\":(\\d+),\"warps\":(\\d+)");
   private static final int HEADER_BYTES = 256;
   private static volatile Path override;
   private static final int[][] TO_NORTH = new int[RoomRotation.values().length][];
   private static final int[][] FROM_NORTH = new int[RoomRotation.values().length][];

   private LandingCatalog() {
   }

   public static Path directory() {
      Path chosen = override;
      if (chosen != null) {
         return chosen;
      } else {
         try {
            return ConfigPaths.dungeons("Landings");
         } catch (LinkageError | RuntimeException var2) {
            return Path.of("build", "test-config", "ashfall", "landings");
         }
      }
   }

   public static void useDirectory(Path directory) {
      override = directory;
   }

   public static String slug(String roomName) {
      String slug = roomName.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
      return slug.isEmpty() ? "room" : slug;
   }

   public static Path fileFor(String roomName) {
      return directory().resolve(slug(roomName) + ".json");
   }

   public static Path resolve(String roomName) {
      Path own = fileFor(roomName);
      if (currentFor(own, roomName)) {
         return own;
      } else {
         Path packed = LandingPack.fileFor(roomName);
         return packed != null && currentFor(packed, roomName) ? packed : null;
      }
   }

   private static boolean currentFor(Path file, String roomName) {
      Header header = header(file);
      return header != null && header.current() && header.room().equals(roomName);
   }

   public static boolean has(Room room) {
      return resolve(room.data().name()) != null;
   }

   private static InputStream open(Path file) throws IOException {
      InputStream in = new BufferedInputStream(Files.newInputStream(file));
      in.mark(2);
      int first = in.read();
      int second = in.read();
      in.reset();
      return (InputStream)(first == 31 && second == 139 ? new GZIPInputStream(in) : in);
   }

   public static Header header(Path file) {
      if (!Files.isRegularFile(file, new LinkOption[0])) {
         return null;
      } else {
         try {
            InputStream in = open(file);

            Header var8;
            label52: {
               try {
                  byte[] head = in.readNBytes(256);
                  Matcher matcher = HEADER.matcher(new String(head, StandardCharsets.UTF_8));
                  if (!matcher.find()) {
                     var8 = null;
                     break label52;
                  }

                  var8 = new Header(
                     Integer.parseInt(matcher.group(1)), unescape(matcher.group(2)), Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4))
                  );
               } catch (Throwable var6) {
                  if (in != null) {
                     try {
                        in.close();
                     } catch (Throwable var5) {
                        var6.addSuppressed(var5);
                     }
                  }

                  throw var6;
               }

               if (in != null) {
                  in.close();
               }

               return var8;
            }

            if (in != null) {
               in.close();
            }

            return var8;
         } catch (NumberFormatException | IOException var7) {
            return null;
         }
      }
   }

   public static List<Header> headers() {
      List<Header> out = new ArrayList();
      Path directory = directory();
      if (!Files.isDirectory(directory, new LinkOption[0])) {
         return out;
      } else {
         try {
            Stream<Path> files = Files.list(directory);

            try {
               for (Path file : files.sorted().toList()) {
                  if (file.getFileName().toString().endsWith(".json")) {
                     Header header = header(file);
                     if (header != null) {
                        out.add(header);
                     }
                  }
               }
            } catch (Throwable var7) {
               if (files != null) {
                  try {
                     files.close();
                  } catch (Throwable var6) {
                     var7.addSuppressed(var6);
                  }
               }

               throw var7;
            }

            if (files != null) {
               files.close();
            }
         } catch (IOException var8) {
            Logger.warn("landing catalog: could not list " + directory + ": " + var8.getMessage());
         }

         return out;
      }
   }

   public static Coverage coverage() {
      Set<String> complete = new HashSet();

      for (Header header : headers()) {
         if (header.current()) {
            complete.add(header.room());
         }
      }

      List<String> remaining = Rooms.all().stream().map(RoomData::name).filter(name -> !complete.contains(name)).sorted(String.CASE_INSENSITIVE_ORDER).toList();
      int total = Rooms.all().size();
      return new Coverage(total - remaining.size(), total, remaining);
   }

   public static void save(Room room, EtherGraph graph, RoomGraphs$Bounds bounds) throws IOException {
      if (!room.located()) {
         throw new IllegalArgumentException("the room " + room.data().name() + " isn't oriented yet, so there's nothing to save");
      } else if (!graph.complete()) {
         throw new IllegalArgumentException("the graph for " + room.data().name() + " is not complete");
      } else if (graph.faceCount() != EtherGeometry.FACE_COUNT) {
         throw new IllegalArgumentException(
            "the graph for " + room.data().name() + " aims at " + graph.faceCount() + " faces, not the " + EtherGeometry.FACE_COUNT + " the catalog stores"
         );
      } else {
         int count = graph.nodeCount();
         int[] toNorth = faceMap(room.rotation(), true);
         Stored stored = new Stored();
         stored.version = 3;
         stored.room = room.data().name();
         stored.landings = count;
         stored.warps = graph.edgeCount();
         stored.scannedIn = room.rotation().name();
         stored.clay = new int[]{room.clayPos().getX(), room.clayPos().getY(), room.clayPos().getZ()};
         stored.cells = room.cells().size();
         stored.lowY = bounds.lowY();
         stored.highY = bounds.highY();
         stored.scanned = Instant.now().toString();
         stored.faces = EtherGeometry.FACE_COUNT;
         stored.x = new int[count];
         stored.y = new int[count];
         stored.z = new int[count];
         stored.to = new int[count][];
         stored.face = new int[count][];
         stored.breaks = new int[count][];

         for (int node = 0; node < count; node++) {
            BlockPos relative = room.toRelative(graph.nodePos(node));
            stored.x[node] = relative.getX();
            stored.y[node] = relative.getY();
            stored.z[node] = relative.getZ();
            int start = graph.edgeStart(node);
            int end = graph.edgeEnd(node);
            int[] to = new int[end - start];
            int[] face = new int[end - start];
            int[] breaks = new int[end - start];

            for (int edge = start; edge < end; edge++) {
               to[edge - start] = graph.edgeTo(edge);
               face[edge - start] = toNorth[graph.edgeFace(edge)];
               breaks[edge - start] = graph.edgeBreaks(edge);
            }

            stored.to[node] = to;
            stored.face[node] = face;
            stored.breaks[node] = breaks;
         }

         Path file = fileFor(room.data().name());
         Files.createDirectories(file.getParent());
         Path writing = file.resolveSibling(file.getFileName() + ".writing");
         BufferedWriter out = Files.newBufferedWriter(writing, StandardCharsets.UTF_8);

         try {
            GSON.toJson(stored, out);
         } catch (Throwable var15) {
            if (out != null) {
               try {
                  out.close();
               } catch (Throwable var14) {
                  var15.addSuppressed(var14);
               }
            }

            throw var15;
         }

         if (out != null) {
            out.close();
         }

         Files.move(writing, file, StandardCopyOption.REPLACE_EXISTING);
      }
   }

   public static Placed place(Room room) {
      if (!room.located()) {
         return null;
      } else {
         Path file = resolve(room.data().name());
         Stored stored = file == null ? null : read(file);
         if (stored != null
            && stored.version == 3
            && room.data().name().equals(stored.room)
            && stored.faces == EtherGeometry.FACE_COUNT
            && stored.x != null
            && stored.x.length <= 32768
            && sized(stored.x.length, stored.y, stored.z)
            && rowsSized(stored.x.length, stored.to, stored.face, stored.breaks)) {
            int count = stored.x.length;
            int[] nodeX = new int[count];
            int[] nodeY = new int[count];
            int[] nodeZ = new int[count];

            for (int node = 0; node < count; node++) {
               BlockPos world = room.toWorld(new BlockPos(stored.x[node], stored.y[node], stored.z[node]));
               nodeX[node] = world.getX();
               nodeY[node] = world.getY();
               nodeZ[node] = world.getZ();
            }

            int[] fromNorth = faceMap(room.rotation(), false);
            int[][][] rows = new int[count][][];

            for (int node = 0; node < count; node++) {
               int[] to = stored.to[node];
               int[] face = stored.face[node];
               int[] breaks = stored.breaks[node];
               if (to == null || face == null || breaks == null || to.length != face.length || to.length != breaks.length) {
                  return null;
               }

               int[] turned = new int[face.length];

               for (int k = 0; k < face.length; k++) {
                  if (to[k] < 0 || to[k] >= count || face[k] < 0 || face[k] >= EtherGeometry.FACE_COUNT) {
                     return null;
                  }

                  turned[k] = fromNorth[face[k]];
               }

               rows[node] = new int[][]{(int[])to.clone(), turned, (int[])breaks.clone()};
            }

            return new Placed(nodeX, nodeY, nodeZ, rows);
         } else {
            return null;
         }
      }
   }

   public static EtherGraph load(Room room, WorldSlab slab) {
      Placed placed = place(room);
      if (placed == null) {
         return null;
      } else {
         int count = placed.count();
         List<BlockPos> nodes = new ArrayList(count);

         for (int node = 0; node < count; node++) {
            BlockPos world = new BlockPos(placed.nodeX()[node], placed.nodeY()[node], placed.nodeZ()[node]);
            if (!inside(slab, world)) {
               return null;
            }

            nodes.add(world);
         }

         EdgeCast$Prepared prepared = EdgeCast.prepare(slab, nodes, Set.of(), 0);
         return new EtherGraph(placed.nodeX(), placed.nodeY(), placed.nodeZ(), placed.rows(), prepared.faces(), prepared);
      }
   }

   private static boolean sized(int count, int[]... arrays) {
      for (int[] array : arrays) {
         if (array == null || array.length != count) {
            return false;
         }
      }

      return true;
   }

   private static boolean rowsSized(int count, int[][]... arrays) {
      for (int[][] array : arrays) {
         if (array == null || array.length != count) {
            return false;
         }
      }

      return true;
   }

   private static boolean inside(WorldSlab slab, BlockPos pos) {
      return pos.getX() >= slab.minX()
         && pos.getX() < slab.minX() + slab.sizeX()
         && pos.getY() >= slab.minY()
         && pos.getY() < slab.minY() + slab.sizeY()
         && pos.getZ() >= slab.minZ()
         && pos.getZ() < slab.minZ() + slab.sizeZ();
   }

   private static Stored read(Path file) {
      if (!Files.isRegularFile(file, new LinkOption[0])) {
         return null;
      } else {
         try {
            JsonReader in = new JsonReader(new InputStreamReader(open(file), StandardCharsets.UTF_8));

            Stored var2;
            try {
               var2 = readStored(in);
            } catch (Throwable var5) {
               try {
                  in.close();
               } catch (Throwable var4) {
                  var5.addSuppressed(var4);
               }

               throw var5;
            }

            in.close();
            return var2;
         } catch (IllegalStateException | NumberFormatException | IOException var6) {
            Logger.error("landing catalog: could not read " + file + ": " + var6.getMessage());
            return null;
         }
      }
   }

   static Stored readStored(JsonReader in) throws IOException {
      Stored stored = new Stored();
      int[][] scratch = new int[][]{new int[1024]};
      in.beginObject();

      while (in.hasNext()) {
         String name = in.nextName();
         switch (name) {
            case "version":
               stored.version = in.nextInt();
               break;
            case "room":
               stored.room = string(in);
               break;
            case "landings":
               stored.landings = in.nextInt();
               break;
            case "warps":
               stored.warps = in.nextInt();
               break;
            case "scannedIn":
               stored.scannedIn = string(in);
               break;
            case "clay":
               stored.clay = ints(in, scratch);
               break;
            case "cells":
               stored.cells = in.nextInt();
               break;
            case "lowY":
               stored.lowY = in.nextInt();
               break;
            case "highY":
               stored.highY = in.nextInt();
               break;
            case "scanned":
               stored.scanned = string(in);
               break;
            case "faces":
               stored.faces = in.nextInt();
               break;
            case "x":
               stored.x = ints(in, scratch);
               break;
            case "y":
               stored.y = ints(in, scratch);
               break;
            case "z":
               stored.z = ints(in, scratch);
               break;
            case "to":
               stored.to = rows(in, scratch);
               break;
            case "face":
               stored.face = rows(in, scratch);
               break;
            case "breaks":
               stored.breaks = rows(in, scratch);
               break;
            default:
               in.skipValue();
         }
      }

      in.endObject();
      return stored;
   }

   private static String string(JsonReader in) throws IOException {
      if (in.peek() == JsonToken.NULL) {
         in.nextNull();
         return null;
      } else {
         return in.nextString();
      }
   }

   private static int[] ints(JsonReader in, int[][] scratch) throws IOException {
      if (in.peek() == JsonToken.NULL) {
         in.nextNull();
         return null;
      } else {
         int[] buffer = scratch[0];
         int count = 0;
         in.beginArray();

         for (; in.hasNext(); buffer[count++] = in.nextInt()) {
            if (count == buffer.length) {
               buffer = Arrays.copyOf(buffer, count * 2);
               scratch[0] = buffer;
            }
         }

         in.endArray();
         return Arrays.copyOf(buffer, count);
      }
   }

   private static int[][] rows(JsonReader in, int[][] scratch) throws IOException {
      if (in.peek() == JsonToken.NULL) {
         in.nextNull();
         return null;
      } else {
         List<int[]> rows = new ArrayList();
         in.beginArray();

         while (in.hasNext()) {
            rows.add(ints(in, scratch));
         }

         in.endArray();
         return (int[][])rows.toArray(new int[0][]);
      }
   }

   public static int[] faceMap(RoomRotation rotation, boolean toNorth) {
      int[][] cache = toNorth ? TO_NORTH : FROM_NORTH;
      int[] map = cache[rotation.ordinal()];
      if (map != null) {
         return map;
      } else {
         map = new int[EtherGeometry.FACE_COUNT];

         for (int face = 0; face < EtherGeometry.FACE_COUNT; face++) {
            double[] turned = turn(rotation, toNorth, EtherGeometry.faceX(face), EtherGeometry.faceZ(face));
            map[face] = faceAt(turned[0], EtherGeometry.faceY(face), turned[1]);
         }

         cache[rotation.ordinal()] = map;
         return map;
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static double[] turn(RoomRotation rotation, boolean toNorth, double fx, double fz) {
      double x = fx - 0.5;
      double z = fz - 0.5;
      double rx;
      double rz;
      switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$rooms$RoomRotation[rotation.ordinal()]) {
         case 1:
            rx = -x;
            rz = -z;
            break;
         case 2:
            rx = toNorth ? z : -z;
            rz = toNorth ? -x : x;
            break;
         case 3:
            rx = toNorth ? -z : z;
            rz = toNorth ? x : -x;
            break;
         default:
            rx = x;
            rz = z;
      }

      return new double[]{rx + 0.5, rz + 0.5};
   }

   private static int faceAt(double fx, double fy, double fz) {
      for (int face = 0; face < EtherGeometry.FACE_COUNT; face++) {
         if (Math.abs(EtherGeometry.faceX(face) - fx) < 1.0E-6
            && Math.abs(EtherGeometry.faceY(face) - fy) < 1.0E-6
            && Math.abs(EtherGeometry.faceZ(face) - fz) < 1.0E-6) {
            return face;
         }
      }

      throw new IllegalStateException(
         "no face of the table sits at " + fx + "," + fy + "," + fz + " — the faces table is not symmetric under a quarter turn any more"
      );
   }

   private static String unescape(String json) {
      return json.replace("\\\"", "\"").replace("\\\\", "\\");
   }
}
