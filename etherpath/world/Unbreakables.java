package com.notmeower.client.etherpath.world;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.WallBannerBlock;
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
public final class Unbreakables {
   private static final List<Class<?>> KEEP = List.of(
      FurnaceBlock.class,
      DropperBlock.class,
      DispenserBlock.class,
      AbstractCauldronBlock.class,
      BannerBlock.class,
      WallBannerBlock.class,
      ChestBlock.class,
      TrappedChestBlock.class,
      HopperBlock.class,
      BarrierBlock.class
   );
   private static volatile boolean[] cached;

   private Unbreakables() {
   }

   public static boolean[] stateIds() {
      if (cached != null) {
         return cached;
      } else {
         boolean[] ids = new boolean[Block.BLOCK_STATE_REGISTRY.size()];
         BuiltInRegistries.BLOCK.forEach(block -> {
            boolean keep = false;

            for (Class<?> type : KEEP) {
               if (type.isInstance(block)) {
                  keep = true;
                  break;
               }
            }

            Iterator i$ = block.getStateDefinition().getPossibleStates().iterator();

            while (i$.hasNext()) {
               BlockState state = (BlockState)i$.next();
               if (keep || state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0.0F) {
                  ids[Block.getId(state)] = true;
               }
            }
         });
         cached = ids;
         return ids;
      }
   }
}
