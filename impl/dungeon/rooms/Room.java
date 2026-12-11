package com.notmeower.client.impl.dungeon.rooms;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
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
public record Room(RoomData data, RoomRotation rotation, BlockPos clayPos, List<BlockPos> cells) {
   public Room(RoomData data, RoomRotation rotation, BlockPos clayPos, List<BlockPos> cells) {
      cells = List.copyOf(cells);
      this.data = data;
      this.rotation = rotation;
      this.clayPos = clayPos;
      this.cells = cells;
   }

   public BlockPos toWorld(BlockPos relative) {
      return this.rotation.fromNorth(relative).offset(this.clayPos.getX(), 0, this.clayPos.getZ());
   }

   public BlockPos toRelative(BlockPos world) {
      return this.rotation.toNorth(world.subtract(this.clayPos.atY(0)));
   }

   public float toWorldYaw(float relativeYaw) {
      return this.rotation.toRealYaw(relativeYaw);
   }

   public float toRelativeYaw(float worldYaw) {
      return this.rotation.toRelativeYaw(worldYaw);
   }

   public boolean sameAs(Room other) {
      return other != null && this.data.name().equals(other.data().name()) && this.rotation == other.rotation() && this.clayPos.equals(other.clayPos());
   }

   public boolean located() {
      return this.rotation != RoomRotation.NONE;
   }
}
