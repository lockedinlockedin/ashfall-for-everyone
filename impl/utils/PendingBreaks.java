package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.utils.PendingBreaks.Hidden;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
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
public final class PendingBreaks {
   private static final Map<BlockPos, Hidden> HIDDEN = new LinkedHashMap();
   private static volatile boolean any;

   private PendingBreaks() {
   }

   public static boolean any() {
      return any;
   }

   public static boolean hide(ClientLevel level, BlockPos pos) {
      BlockPos key = pos.immutable();
      if (HIDDEN.containsKey(key)) {
         return false;
      } else {
         BlockState state = level.getBlockState(key);
         if (!state.isAir() && !state.hasBlockEntity()) {
            if (state.getRenderShape() != RenderShape.MODEL) {
               return false;
            } else if (!state.isCollisionShapeFullBlock(level, key)) {
               return false;
            } else {
               HIDDEN.put(key, new Hidden(state, System.currentTimeMillis()));
               any = true;
               level.setBlock(key, Blocks.BARRIER.defaultBlockState(), 3);
               return true;
            }
         } else {
            return false;
         }
      }
   }

   public static boolean isHidden(BlockPos pos) {
      return any && HIDDEN.containsKey(pos);
   }

   public static void confirmed(BlockPos pos) {
      if (any) {
         if (HIDDEN.remove(pos) != null && HIDDEN.isEmpty()) {
            any = false;
         }
      }
   }

   public static void expire(long timeoutMs) {
      if (any) {
         long now = System.currentTimeMillis();
         List<BlockPos> done = null;

         for (Map$Entry<BlockPos, Hidden> entry : HIDDEN.entrySet()) {
            if (now - entry.getValue().at() < timeoutMs) {
               break;
            }

            if (done == null) {
               done = new ArrayList();
            }

            done.add(entry.getKey());
         }

         if (done != null) {
            for (BlockPos pos : done) {
               restore(pos);
            }
         }
      }
   }

   public static void restoreAll() {
      if (any) {
         for (BlockPos pos : List.copyOf(HIDDEN.keySet())) {
            restore(pos);
         }
      }
   }

   private static void restore(BlockPos pos) {
      Hidden hidden = (Hidden)HIDDEN.remove(pos);
      if (HIDDEN.isEmpty()) {
         any = false;
      }

      if (hidden != null) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            if (level.getBlockState(pos).is(Blocks.BARRIER)) {
               level.setBlock(pos, hidden.state(), 3);
            }
         }
      }
   }

   public static Set<BlockPos> positions() {
      return HIDDEN.keySet();
   }
}
