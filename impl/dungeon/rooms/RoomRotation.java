package com.notmeower.client.impl.dungeon.rooms;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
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
public enum RoomRotation {
   NORTH(15, 15),
   SOUTH(-15, -15),
   WEST(15, -15),
   EAST(-15, 15),
   NONE(0, 0);

   private final int x;
   private final int z;

   private RoomRotation(int x, int z) {
      this.x = x;
      this.z = z;
   }

   public int x() {
      return this.x;
   }

   public int z() {
      return this.z;
   }

   public BlockPos fromNorth(BlockPos pos) {
      return switch (this) {
         case NORTH -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
         default -> pos;
         case WEST -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
         case EAST -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
      };
   }

   public BlockPos toNorth(BlockPos pos) {
      return switch (this) {
         case NORTH -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
         default -> pos;
         case WEST -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
         case EAST -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
      };
   }

   public float toRelativeYaw(float yaw) {
      return wrapTo360(switch (this) {
         case NORTH -> yaw;
         case SOUTH -> yaw - 180.0F;
         case WEST -> yaw - 270.0F;
         case EAST -> yaw - 90.0F;
         default -> yaw;
      });
   }

   public float toRealYaw(float yaw) {
      return wrapTo360(switch (this) {
         case NORTH -> yaw;
         case SOUTH -> yaw + 180.0F;
         case WEST -> yaw + 270.0F;
         case EAST -> yaw + 90.0F;
         default -> yaw;
      });
   }

   private static float wrapTo360(float yaw) {
      float wrapped = yaw % 360.0F;
      return wrapped < 0.0F ? wrapped + 360.0F : wrapped;
   }
}
