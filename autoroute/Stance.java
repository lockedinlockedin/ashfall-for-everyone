package com.notmeower.client.autoroute;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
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
public record Stance(BlockPos primary, BlockPos alternate, Vec3 feet) {
   private static final double STEP_UP_FRACTION = 0.3;
   public static final double CENTRE_SLACK = 0.25;
   private static final double SURFACE_SLACK = 0.05;

   public Stance(BlockPos primary, BlockPos alternate) {
      this(primary, alternate, null);
   }

   public static Stance of(Vec3 feet, boolean onFence, boolean onCarpet) {
      BlockPos at = BlockPos.containing(feet.x, feet.y, feet.z);
      if (onCarpet) {
         return new Stance(at, at.above(), feet);
      } else {
         return !onFence && feet.y - Math.floor(feet.y) >= 0.3 ? new Stance(at.above(), null, feet) : new Stance(at, null, feet);
      }
   }

   public static Stance of(BlockGetter level, Vec3 feet) {
      BlockPos at = BlockPos.containing(feet.x, feet.y, feet.z);
      Block below = level.getBlockState(at.below()).getBlock();
      Block here = level.getBlockState(at).getBlock();
      boolean onFence = below instanceof FenceBlock || below instanceof FenceGateBlock || below instanceof WallBlock;
      boolean onCarpet = here instanceof CarpetBlock || here instanceof BasePressurePlateBlock;
      return of(feet, onFence, onCarpet);
   }

   public boolean matches(BlockPos pos) {
      return this.primary.equals(pos) || this.alternate != null && this.alternate.equals(pos);
   }

   public boolean onTopOf(BlockPos block) {
      return this.feet == null ? this.matches(block.above()) : this.above(block) && Math.abs(this.feet.y - (block.getY() + 1.0)) <= 0.05;
   }

   public boolean above(BlockPos block) {
      return this.feet != null && Mth.floor(this.feet.x) == block.getX() && Mth.floor(this.feet.z) == block.getZ();
   }

   public boolean centred() {
      if (this.feet == null) {
         return true;
      } else {
         double x = Math.abs(this.feet.x - (Math.floor(this.feet.x) + 0.5));
         double z = Math.abs(this.feet.z - (Math.floor(this.feet.z) + 0.5));
         return x <= 0.25 && z <= 0.25;
      }
   }
}
