package com.notmeower.client.impl.dungeon.practice;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomData;
import com.notmeower.client.impl.dungeon.rooms.RoomPlacement;
import com.notmeower.client.impl.dungeon.rooms.Rooms;
import com.notmeower.client.impl.utils.AssetPack;
import com.notmeower.client.impl.utils.ConfigPaths;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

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
public final class DungeonRoomFile {
   public static final int VERSION = 1;
   private static final String FOLDER = "/assets/ashfall/dungeonrooms/";
   private static final int ORIGIN = -185;
   private static final int STEP = 32;
   private static final int MIN_Y = 0;
   private static final int MAX_Y = 200;
   private static List<DungeonRoomFile.Entry> index;

   private DungeonRoomFile() {
   }

   public static Path savedFolder() {
      return ConfigPaths.dungeons("Rooms");
   }

   public static synchronized List<DungeonRoomFile.Entry> index() {
      if (index != null) {
         return index;
      } else {
         Map<String, DungeonRoomFile.Entry> byName = new LinkedHashMap();

         try {
            InputStream in = AssetPack.open("/assets/ashfall/dungeonrooms/index.json");

            try {
               if (in == null) {
                  Logger.error("dungeon room index missing from the jar");
               } else {
                  for (JsonElement element : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) {
                     JsonObject object = element.getAsJsonObject();
                     String name = object.get("name").getAsString();
                     byName.put(name, new DungeonRoomFile.Entry(name, object.get("file").getAsString(), null, roomNamed(name)));
                  }
               }
            } catch (Throwable var10) {
               if (in != null) {
                  try {
                     in.close();
                  } catch (Throwable var7) {
                     var10.addSuppressed(var7);
                  }
               }

               throw var10;
            }

            if (in != null) {
               in.close();
            }
         } catch (Exception var11) {
            Logger.error("dungeon room index failed to load: " + var11);
         }

         Path folder = savedFolder();
         if (Files.isDirectory(folder, new LinkOption[0])) {
            try {
               Stream<Path> files = Files.list(folder);

               try {
                  for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".nbt")).toList()) {
                     String name = savedName(file);
                     if (name != null) {
                        byName.put(name, new DungeonRoomFile.Entry(name, file.getFileName().toString(), file, roomNamed(name)));
                     }
                  }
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
            } catch (IOException var9) {
               Logger.error("saved dungeon rooms unreadable, folder=" + folder + ", error=" + var9);
            }
         }

         List<DungeonRoomFile.Entry> out = new ArrayList(byName.values());
         out.sort(Comparator.comparing(DungeonRoomFile.Entry::name, String.CASE_INSENSITIVE_ORDER));
         index = List.copyOf(out);
         return index;
      }
   }

   public static synchronized void refresh() {
      index = null;
   }

   public static Set<String> owned() {
      Set<String> names = new HashSet();

      for (DungeonRoomFile.Entry entry : index()) {
         names.add(entry.name());
      }

      return names;
   }

   private static String savedName(Path file) {
      try {
         CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
         if (tag.getIntOr("version", 0) != 1) {
            return null;
         } else {
            String name = tag.getStringOr("name", "");
            return name.isEmpty() ? null : name;
         }
      } catch (Exception var3) {
         Logger.error("saved dungeon room unreadable, file=" + file.getFileName() + ", error=" + var3);
         return null;
      }
   }

   private static RoomData roomNamed(String name) {
      for (RoomData data : Rooms.all()) {
         if (data.name().equals(name)) {
            return data;
         }
      }

      return null;
   }

   public static DungeonRoomFile.Loaded load(DungeonRoomFile.Entry entry) throws IOException {
      CompoundTag tag;
      if (entry.saved() != null) {
         tag = NbtIo.readCompressed(entry.saved(), NbtAccounter.unlimitedHeap());
      } else {
         InputStream in = AssetPack.open("/assets/ashfall/dungeonrooms/" + entry.file());

         try {
            if (in == null) {
               throw new IOException("room file missing: " + entry.file());
            }

            tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
         } catch (Throwable var14) {
            if (in != null) {
               try {
                  in.close();
               } catch (Throwable var13) {
                  var14.addSuppressed(var13);
               }
            }

            throw var14;
         }

         if (in != null) {
            in.close();
         }
      }

      int version = tag.getIntOr("version", 0);
      if (version != 1) {
         throw new IOException(entry.file() + " is version " + version + ", expected 1");
      } else {
         int[] min = (int[])tag.getIntArray("min").orElseThrow();
         int[] size = (int[])tag.getIntArray("size").orElseThrow();
         int[] spawn = (int[])tag.getIntArray("spawn").orElseThrow();
         ListTag paletteTag = tag.getListOrEmpty("palette");
         BlockState[] palette = new BlockState[paletteTag.size()];

         for (int i = 0; i < palette.length; i++) {
            palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, paletteTag.getCompoundOrEmpty(i));
         }

         ListTag entityTags = tag.getListOrEmpty("block_entities");
         List<CompoundTag> entities = new ArrayList(entityTags.size());

         for (int i = 0; i < entityTags.size(); i++) {
            entities.add(entityTags.getCompoundOrEmpty(i));
         }

         DungeonRoomFile.Loaded loaded = new DungeonRoomFile.Loaded(
            tag.getStringOr("name", entry.name()),
            new BlockPos(min[0], min[1], min[2]),
            size[0],
            size[1],
            size[2],
            new BlockPos(spawn[0], spawn[1], spawn[2]),
            palette,
            (byte[])tag.getByteArray("blocks").orElseThrow(),
            entities
         );
         int top = min[1] + size[1] - 1;
         if (spawn[1] + 1 >= top) {
            BlockPos again = spawn(RoomPlacement.world(loaded, loaded.indices()), List.of(new BlockPos(spawn[0], 0, spawn[2])), top);
            loaded = new DungeonRoomFile.Loaded(
               loaded.name(), loaded.min(), loaded.sizeX(), loaded.sizeY(), loaded.sizeZ(), again, loaded.palette(), loaded.runs(), loaded.blockEntities()
            );
         }

         return loaded;
      }
   }

   public static String slug(String name) {
      return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
   }

   public static CompoundTag cut(BlockGetter world, Room room, Function<BlockPos, CompoundTag> blockEntities) {
      Set<Long> cells = new HashSet();
      int minX = Integer.MAX_VALUE;
      int minZ = Integer.MAX_VALUE;
      int maxX = Integer.MIN_VALUE;
      int maxZ = Integer.MIN_VALUE;

      for (BlockPos cell : room.cells()) {
         cells.add(cellKey((cell.getX() - -185) / 32, (cell.getZ() - -185) / 32));
         minX = Math.min(minX, cell.getX() - 15);
         minZ = Math.min(minZ, cell.getZ() - 15);
         maxX = Math.max(maxX, cell.getX() + 15);
         maxZ = Math.max(maxZ, cell.getZ() + 15);
      }

      MutableBlockPos pos = new MutableBlockPos();
      int minY = Integer.MAX_VALUE;
      int maxY = Integer.MIN_VALUE;

      for (int x = minX; x <= maxX; x++) {
         for (int z = minZ; z <= maxZ; z++) {
            if (inRoom(cells, x, z)) {
               for (int y = 0; y <= 200; y++) {
                  if (!world.getBlockState(pos.set(x, y, z)).isAir()) {
                     minY = Math.min(minY, y);
                     maxY = Math.max(maxY, y);
                  }
               }
            }
         }
      }

      int sizeX = maxX - minX + 1;
      int sizeY = maxY - minY + 1;
      int sizeZ = maxZ - minZ + 1;
      BlockState air = Blocks.AIR.defaultBlockState();
      Map<BlockState, Integer> paletteOf = new IdentityHashMap();
      ListTag palette = new ListTag();
      paletteOf.put(air, 0);
      palette.add(NbtUtils.writeBlockState(air));
      ByteArrayOutputStream runs = new ByteArrayOutputStream();
      int current = -1;
      int length = 0;
      ListTag entities = new ListTag();

      for (int yx = minY; yx <= maxY; yx++) {
         for (int zx = minZ; zx <= maxZ; zx++) {
            for (int x = minX; x <= maxX; x++) {
               BlockState state = inRoom(cells, x, zx) ? world.getBlockState(pos.set(x, yx, zx)) : air;
               Integer index = (Integer)paletteOf.get(state);
               if (index == null) {
                  index = palette.size();
                  paletteOf.put(state, index);
                  palette.add(NbtUtils.writeBlockState(state));
               }

               if (index == current) {
                  length++;
               } else {
                  if (length > 0) {
                     writeRun(runs, length, current);
                  }

                  current = index;
                  length = 1;
               }

               if (!state.isAir() && state.hasBlockEntity()) {
                  CompoundTag entity = (CompoundTag)blockEntities.apply(pos.immutable());
                  if (entity != null) {
                     entities.add(entity.copy());
                  }
               }
            }
         }
      }

      writeRun(runs, length, current);
      CompoundTag tag = new CompoundTag();
      tag.putInt("version", 1);
      tag.putString("name", room.data().name());
      tag.putIntArray("min", new int[]{minX, minY, minZ});
      tag.putIntArray("size", new int[]{sizeX, sizeY, sizeZ});
      BlockPos spawn = spawn(world, room.cells(), maxY);
      tag.putIntArray("spawn", new int[]{spawn.getX(), spawn.getY(), spawn.getZ()});
      tag.put("palette", palette);
      tag.putByteArray("blocks", runs.toByteArray());
      tag.put("block_entities", entities);
      return tag;
   }

   private static BlockPos spawn(BlockGetter world, List<BlockPos> cells, int ceiling) {
      for (BlockPos cell : cells) {
         for (int radius = 0; radius <= 12; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
               for (int dz = -radius; dz <= radius; dz++) {
                  if (Math.max(Math.abs(dx), Math.abs(dz)) == radius) {
                     for (int y = 65; y <= 99; y++) {
                        BlockPos feet = new BlockPos(cell.getX() + dx, y, cell.getZ() + dz);
                        if (feet.getY() + 1 < ceiling && standable(world, feet)) {
                           return feet;
                        }
                     }
                  }
               }
            }
         }
      }

      BlockPos first = (BlockPos)cells.getFirst();
      return new BlockPos(first.getX(), 70, first.getZ());
   }

   private static boolean standable(BlockGetter world, BlockPos feet) {
      BlockState below = world.getBlockState(feet.below());
      BlockState legs = world.getBlockState(feet);
      BlockState head = world.getBlockState(feet.above());
      return below.blocksMotion()
         && below.getFluidState().isEmpty()
         && legs.getCollisionShape(world, feet).isEmpty()
         && legs.getFluidState().isEmpty()
         && head.getCollisionShape(world, feet.above()).isEmpty()
         && head.getFluidState().isEmpty();
   }

   private static boolean inRoom(Set<Long> cells, int x, int z) {
      int fx = x - -185 + 15;
      int fz = z - -185 + 15;
      int ix = Math.floorDiv(fx, 32);
      int iz = Math.floorDiv(fz, 32);
      boolean seamX = Math.floorMod(fx, 32) == 31;
      boolean seamZ = Math.floorMod(fz, 32) == 31;

      for (int a = ix; a <= ix + (seamX ? 1 : 0); a++) {
         for (int b = iz; b <= iz + (seamZ ? 1 : 0); b++) {
            if (!cells.contains(cellKey(a, b))) {
               return false;
            }
         }
      }

      return true;
   }

   private static long cellKey(int ix, int iz) {
      return (long)ix << 32 | iz & 4294967295L;
   }

   public static byte[] encodeRuns(short[] indices) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      int current = -1;
      int length = 0;

      for (short index : indices) {
         if (index == current) {
            length++;
         } else {
            if (length > 0) {
               writeRun(out, length, current);
            }

            current = index;
            length = 1;
         }
      }

      if (length > 0) {
         writeRun(out, length, current);
      }

      return out.toByteArray();
   }

   private static void writeRun(ByteArrayOutputStream out, int length, int paletteIndex) {
      writeVarInt(out, length);
      writeVarInt(out, paletteIndex);
   }

   private static void writeVarInt(ByteArrayOutputStream out, int value) {
      while ((value & -128) != 0) {
         out.write(value & 127 | 128);
         value >>>= 7;
      }

      out.write(value);
   }

   private static int readVarInt(byte[] data, int[] cursor) {
      int value = 0;
      int shift = 0;

      while (true) {
         byte b = data[cursor[0]++];
         value |= (b & 127) << shift;
         if ((b & 128) == 0) {
            return value;
         }

         shift += 7;
      }
   }

   @FunctionalInterface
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
   public interface BlockSink {
      void accept(BlockPos var1, BlockState var2);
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
   public record Entry(String name, String file, Path saved, RoomData data) {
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
   public record Loaded(
      String name, BlockPos min, int sizeX, int sizeY, int sizeZ, BlockPos spawn, BlockState[] palette, byte[] runs, List<CompoundTag> blockEntities
   ) {
      public short[] indices() {
         short[] out = new short[this.sizeX * this.sizeY * this.sizeZ];
         int[] cursor = new int[]{0};
         int at = 0;

         while (at < out.length && cursor[0] < this.runs.length) {
            int length = DungeonRoomFile.readVarInt(this.runs, cursor);
            short index = (short)DungeonRoomFile.readVarInt(this.runs, cursor);
            int end = Math.min(out.length, at + length);
            Arrays.fill(out, at, end, index);
            at = end;
         }

         return out;
      }

      public void forEachBlock(DungeonRoomFile.BlockSink sink) {
         int[] cursor = new int[]{0};
         int at = 0;
         int total = this.sizeX * this.sizeY * this.sizeZ;
         MutableBlockPos pos = new MutableBlockPos();

         while (at < total && cursor[0] < this.runs.length) {
            int length = DungeonRoomFile.readVarInt(this.runs, cursor);
            BlockState state = this.palette[DungeonRoomFile.readVarInt(this.runs, cursor)];
            if (state.isAir()) {
               at += length;
            } else {
               for (int i = 0; i < length && at < total; at++) {
                  int x = at % this.sizeX;
                  int z = at / this.sizeX % this.sizeZ;
                  int y = at / (this.sizeX * this.sizeZ);
                  sink.accept(pos.set(this.min.getX() + x, this.min.getY() + y, this.min.getZ() + z), state);
                  i++;
               }
            }
         }
      }
   }
}
