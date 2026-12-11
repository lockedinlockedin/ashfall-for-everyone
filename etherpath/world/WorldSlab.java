package com.notmeower.client.etherpath.world;

import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.utils.ChunkCache;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;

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
public final class WorldSlab implements BlockView {
   private final int[] ids;
   private final boolean complete;
   private final boolean remembered;
   private final int minX;
   private final int minY;
   private final int minZ;
   private final int sizeX;
   private final int sizeY;
   private final int sizeZ;

   private WorldSlab(int[] ids, boolean complete, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
      this(ids, complete, false, minX, minY, minZ, sizeX, sizeY, sizeZ);
   }

   private WorldSlab(int[] ids, boolean complete, boolean remembered, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
      this.ids = ids;
      this.complete = complete;
      this.remembered = remembered;
      this.minX = minX;
      this.minY = minY;
      this.minZ = minZ;
      this.sizeX = sizeX;
      this.sizeY = sizeY;
      this.sizeZ = sizeZ;
   }

   public static WorldSlab around(BlockGetter level, Collection<BlockPos> blocks) {
      if (blocks.isEmpty()) {
         return new WorldSlab(new int[0], true, 0, 0, 0, 0, 0, 0);
      } else {
         int lowX = Integer.MAX_VALUE;
         int lowY = Integer.MAX_VALUE;
         int lowZ = Integer.MAX_VALUE;
         int highX = Integer.MIN_VALUE;
         int highY = Integer.MIN_VALUE;
         int highZ = Integer.MIN_VALUE;

         for (BlockPos pos : blocks) {
            lowX = Math.min(lowX, pos.getX());
            lowY = Math.min(lowY, pos.getY());
            lowZ = Math.min(lowZ, pos.getZ());
            highX = Math.max(highX, pos.getX());
            highY = Math.max(highY, pos.getY());
            highZ = Math.max(highZ, pos.getZ());
         }

         return copy(level, lowX - 2, lowY - 2, lowZ - 2, highX + 3, highY + 3, highZ + 3);
      }
   }

   public static WorldSlab copy(BlockGetter level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
      return copy(level, minX, minY, minZ, maxX, maxY, maxZ, null, 0, 0, 0, 0);
   }

   public static WorldSlab copyRoom(
      BlockGetter level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Collection<BlockPos> cells, int lowX, int lowZ, int highX, int highZ
   ) {
      Set<BlockPos> own = new HashSet();

      for (BlockPos cell : cells) {
         own.add(DungeonScanner.cellCentre(cell.getX(), cell.getZ()));
      }

      return copy(level, minX, minY, minZ, maxX, maxY, maxZ, own, lowX, lowZ, highX, highZ);
   }

   private static WorldSlab copy(
      BlockGetter level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Set<BlockPos> own, int lowX, int lowZ, int highX, int highZ
   ) {
      int sizeX = maxX - minX + 1;
      int sizeY = maxY - minY + 1;
      int sizeZ = maxZ - minZ + 1;
      int[] ids = new int[sizeX * sizeY * sizeZ];
      MutableBlockPos cursor = new MutableBlockPos();
      ClientLevel client = level instanceof ClientLevel found ? found : null;
      int unknown = Block.getId(Blocks.BEDROCK.defaultBlockState());
      int air = Block.getId(Blocks.AIR.defaultBlockState());
      boolean complete = true;
      boolean remembered = false;

      for (int z = 0; z < sizeZ; z++) {
         for (int x = 0; x < sizeX; x++) {
            int worldX = minX + x;
            int worldZ = minZ + z;
            if (own != null
               && worldX >= lowX
               && worldX <= highX
               && worldZ >= lowZ
               && worldZ <= highZ
               && !own.contains(DungeonScanner.cellCentre(worldX, worldZ))) {
               for (int y = 0; y < sizeY; y++) {
                  ids[index(x, y, z, sizeX, sizeY)] = unknown;
               }
            } else {
               LevelChunk chunk = client == null ? null : client.getChunkSource().getChunk(worldX >> 4, worldZ >> 4, false);
               if (chunk == null && client != null) {
                  chunk = ChunkCache.get(worldX >> 4, worldZ >> 4);
                  if (chunk != null && chunk.getLevel() != client) {
                     chunk = null;
                  }

                  if (chunk != null) {
                     remembered = true;
                  }
               }

               if (client != null && chunk == null) {
                  complete = false;

                  for (int y = 0; y < sizeY; y++) {
                     ids[index(x, y, z, sizeX, sizeY)] = unknown;
                  }
               } else {
                  int column = x + z * sizeX * sizeY;
                  if (chunk != null && !client.isDebug()) {
                     readColumn(ids, column, sizeX, minY, sizeY, chunk.getSections(), chunk.getMinSectionY(), worldX & 15, worldZ & 15, air);
                  } else {
                     for (int y = 0; y < sizeY; y++) {
                        cursor.set(worldX, minY + y, worldZ);
                        ids[column + y * sizeX] = Block.getId(chunk == null ? level.getBlockState(cursor) : chunk.getBlockState(cursor));
                     }
                  }
               }
            }
         }
      }

      return new WorldSlab(ids, complete, remembered, minX, minY, minZ, sizeX, sizeY, sizeZ);
   }

   static void readColumn(
      int[] ids, int column, int stride, int minY, int sizeY, LevelChunkSection[] sections, int minSectionY, int localX, int localZ, int air
   ) {
      BlockState lastState = null;
      int lastId = 0;
      int y = 0;

      while (y < sizeY) {
         int worldY = minY + y;
         int sectionIndex = (worldY >> 4) - minSectionY;
         int end = Math.min(sizeY, ((worldY >> 4) + 1 << 4) - minY);
         LevelChunkSection section = sectionIndex >= 0 && sectionIndex < sections.length ? sections[sectionIndex] : null;
         if (section != null && !section.hasOnlyAir()) {
            while (y < end) {
               BlockState state = section.getBlockState(localX, minY + y & 15, localZ);
               if (state != lastState) {
                  lastState = state;
                  lastId = Block.getId(state);
               }

               ids[column + y * stride] = lastId;
               y++;
            }
         } else {
            while (y < end) {
               ids[column + y * stride] = air;
               y++;
            }
         }
      }
   }

   public boolean remembered() {
      return this.remembered;
   }

   public boolean complete() {
      return this.complete;
   }

   public static boolean chunkLoaded(BlockGetter level, int blockX, int blockZ) {
      return !(level instanceof ClientLevel client && client.getChunkSource().getChunk(blockX >> 4, blockZ >> 4, false) == null);
   }

   public static WorldSlab of(int[] ids, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
      if (ids.length != sizeX * sizeY * sizeZ) {
         throw new IllegalArgumentException("slab is " + sizeX + "x" + sizeY + "x" + sizeZ + " but got " + ids.length + " ids");
      } else {
         return new WorldSlab(ids, true, minX, minY, minZ, sizeX, sizeY, sizeZ);
      }
   }

   public WorldSlab withColumns(BlockGetter from, BiPredicate<Integer, Integer> fill) {
      int[] out = (int[])this.ids.clone();
      MutableBlockPos cursor = new MutableBlockPos();

      for (int z = 0; z < this.sizeZ; z++) {
         for (int x = 0; x < this.sizeX; x++) {
            if (fill.test(this.minX + x, this.minZ + z)) {
               for (int y = 0; y < this.sizeY; y++) {
                  cursor.set(this.minX + x, this.minY + y, this.minZ + z);
                  out[index(x, y, z, this.sizeX, this.sizeY)] = Block.getId(from.getBlockState(cursor));
               }
            }
         }
      }

      return new WorldSlab(out, true, this.remembered, this.minX, this.minY, this.minZ, this.sizeX, this.sizeY, this.sizeZ);
   }

   private static int index(int x, int y, int z, int sizeX, int sizeY) {
      return x + y * sizeX + z * sizeX * sizeY;
   }

   @Override
   public int stateIdAt(int x, int y, int z) {
      int rx = x - this.minX;
      int ry = y - this.minY;
      int rz = z - this.minZ;
      return rx >= 0 && ry >= 0 && rz >= 0 && rx < this.sizeX && ry < this.sizeY && rz < this.sizeZ ? this.ids[index(rx, ry, rz, this.sizeX, this.sizeY)] : -1;
   }

   public BlockGetter asBlockGetter() {
      return new BlockGetter() {
         {
            Objects.requireNonNull(WorldSlab.this);
         }

         public BlockState getBlockState(BlockPos pos) {
            int id = WorldSlab.this.stateIdAt(pos.getX(), pos.getY(), pos.getZ());
            return id == -1 ? Blocks.BEDROCK.defaultBlockState() : Block.stateById(id);
         }

         public FluidState getFluidState(BlockPos pos) {
            return this.getBlockState(pos).getFluidState();
         }

         public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
         }

         public int getHeight() {
            return WorldSlab.this.sizeY;
         }

         public int getMinY() {
            return WorldSlab.this.minY;
         }
      };
   }

   public int[] ids() {
      return this.ids;
   }

   public int minX() {
      return this.minX;
   }

   public int minY() {
      return this.minY;
   }

   public int minZ() {
      return this.minZ;
   }

   public int sizeX() {
      return this.sizeX;
   }

   public int sizeY() {
      return this.sizeY;
   }

   public int sizeZ() {
      return this.sizeZ;
   }

   public boolean isEmpty() {
      return this.ids.length == 0;
   }
}
