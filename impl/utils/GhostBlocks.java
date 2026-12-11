package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.utils.GhostBlocks.Ghost;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.Load;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.Unload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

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
public final class GhostBlocks {
   private static final int CAP = 4096;
   private static final Map<BlockPos, Ghost> GHOSTS = new LinkedHashMap();
   private static volatile boolean any;
   private static boolean hooked;

   private GhostBlocks() {
   }

   public static boolean any() {
      return any;
   }

   public static boolean isGhost(BlockPos pos) {
      return any && GHOSTS.containsKey(pos);
   }

   public static VoxelShape collisionOf(BlockPos pos) {
      if (!any) {
         return null;
      } else {
         Ghost ghost = (Ghost)GHOSTS.get(pos);
         return ghost == null ? null : ghost.collision();
      }
   }

   public static String refusal(ClientLevel level, BlockPos pos) {
      if (GHOSTS.containsKey(pos)) {
         return "already ghosted";
      } else {
         BlockState state = level.getBlockState(pos);
         if (state.isAir()) {
            return "air";
         } else if (state.getRenderShape() != RenderShape.MODEL) {
            return "already invisible";
         } else {
            return state.getCollisionShape(level, pos).isEmpty() ? "nothing solid to see through" : null;
         }
      }
   }

   public static boolean hide(ClientLevel level, BlockPos pos) {
      if (refusal(level, pos) != null) {
         return false;
      } else {
         BlockPos key = pos.immutable();
         BlockState state = level.getBlockState(key);
         CompoundTag data = null;
         if (state.hasBlockEntity()) {
            BlockEntity entity = level.getBlockEntity(key);
            if (entity != null) {
               data = entity.saveWithFullMetadata(level.registryAccess());
            }
         }

         hookChunks();
         GHOSTS.put(key, new Ghost(state, data, state.getCollisionShape(level, key)));
         any = true;
         level.setBlock(key, Blocks.BARRIER.defaultBlockState(), 3);
         trim(level);
         return true;
      }
   }

   public static boolean restore(ClientLevel level, BlockPos pos) {
      Ghost ghost = (Ghost)GHOSTS.remove(pos);
      if (GHOSTS.isEmpty()) {
         any = false;
      }

      if (ghost == null) {
         return false;
      } else {
         put(level, pos, ghost);
         return true;
      }
   }

   public static void confirmed(BlockPos pos) {
      if (any) {
         if (GHOSTS.remove(pos) != null && GHOSTS.isEmpty()) {
            any = false;
         }
      }
   }

   private static void chunkReplaced(ChunkPos chunk) {
      if (any) {
         long packed = chunk.pack();
         GHOSTS.keySet().removeIf(pos -> ChunkPos.pack(pos) == packed);
         if (GHOSTS.isEmpty()) {
            any = false;
         }
      }
   }

   private static void hookChunks() {
      if (!hooked) {
         hooked = true;
         ClientChunkEvents.CHUNK_LOAD.register((Load)(level, chunk) -> chunkReplaced(chunk.getPos()));
         ClientChunkEvents.CHUNK_UNLOAD.register((Unload)(level, chunk) -> chunkReplaced(chunk.getPos()));
      }
   }

   public static void restoreAll() {
      if (any) {
         ClientLevel level = Minecraft.getInstance().level;
         List<Map$Entry<BlockPos, Ghost>> all = new ArrayList(GHOSTS.entrySet());
         GHOSTS.clear();
         any = false;
         if (level != null) {
            for (Map$Entry<BlockPos, Ghost> entry : all) {
               put(level, entry.getKey(), entry.getValue());
            }
         }
      }
   }

   public static void forget() {
      GHOSTS.clear();
      any = false;
   }

   public static Set<BlockPos> positions() {
      return GHOSTS.keySet();
   }

   public static int count() {
      return GHOSTS.size();
   }

   private static void put(ClientLevel level, BlockPos pos, Ghost ghost) {
      if (level.getBlockState(pos).is(Blocks.BARRIER)) {
         level.setBlock(pos, ghost.state(), 3);
         if (ghost.blockEntity() != null) {
            BlockEntity restored = BlockEntity.loadStatic(pos, ghost.state(), ghost.blockEntity(), level.registryAccess());
            if (restored != null) {
               level.setBlockEntity(restored);
            }
         }
      }
   }

   private static void trim(ClientLevel level) {
      if (GHOSTS.size() > 4096) {
         List<BlockPos> oldest = new ArrayList();

         for (BlockPos pos : GHOSTS.keySet()) {
            if (GHOSTS.size() - oldest.size() <= 4096) {
               break;
            }

            oldest.add(pos);
         }

         for (BlockPos pos : oldest) {
            Ghost ghost = (Ghost)GHOSTS.remove(pos);
            if (ghost != null) {
               put(level, pos, ghost);
            }
         }

         if (GHOSTS.isEmpty()) {
            any = false;
         }
      }
   }
}
