package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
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
public final class Secrets {
   private static final Set<String> KNOWN_HEADS = Set.of(
      "2865274b-3097-394e-8149-ec629c72d850", "e0f3e929-869e-3dca-9504-54c666ee6f23", "fed95410-aba1-39df-9b95-1d4f361eb66e"
   );
   private static final Set<String> SECRET_HEADS = new LinkedHashSet(KNOWN_HEADS);
   private static final Set<String> SEEN = new HashSet();

   private Secrets() {
   }

   public static boolean isRouteSecret(BlockState state) {
      Block block = state.getBlock();
      return block instanceof ChestBlock
         || block instanceof TrappedChestBlock
         || block instanceof AbstractSkullBlock
         || block instanceof LeverBlock
         || block == Blocks.REDSTONE_BLOCK;
   }

   public static boolean persists(BlockState state) {
      Block block = state.getBlock();
      return block instanceof ChestBlock || block instanceof TrappedChestBlock || block instanceof LeverBlock || block == Blocks.REDSTONE_BLOCK;
   }

   public static String headProfile(BlockPos pos) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof SkullBlockEntity skull) {
         ResolvableProfile owner = skull.getOwnerProfile();
         return owner != null && !Util.NIL_UUID.equals(owner.partialProfile().id()) ? owner.partialProfile().id().toString() : null;
      } else {
         return null;
      }
   }

   public static boolean isSecretHead(BlockPos pos) {
      String profile = headProfile(pos);
      if (profile == null) {
         return SECRET_HEADS.isEmpty();
      } else {
         if (SEEN.add(profile)) {
            Logger.info(
               "secret head candidate "
                  + profile
                  + " at "
                  + pos.toShortString()
                  + (
                     KNOWN_HEADS.contains(profile)
                        ? "  (known secret)"
                        : (
                           SECRET_HEADS.isEmpty()
                              ? "  (no filter set — accepting every head)"
                              : (SECRET_HEADS.contains(profile) ? "  (added by hand)" : "  (rejected)")
                        )
                  )
            );
         }

         return KNOWN_HEADS.contains(profile) || SECRET_HEADS.isEmpty() || SECRET_HEADS.contains(profile);
      }
   }

   public static void secretHeads(Collection<String> ids) {
      SECRET_HEADS.clear();
      SECRET_HEADS.addAll(ids);
      SEEN.clear();
   }

   public static Set<String> secretHeads() {
      return Set.copyOf(SECRET_HEADS);
   }

   public static boolean isAuraTarget(BlockState state) {
      Block block = state.getBlock();
      return block instanceof ChestBlock || block instanceof TrappedChestBlock || block instanceof AbstractSkullBlock || block instanceof LeverBlock;
   }
}
