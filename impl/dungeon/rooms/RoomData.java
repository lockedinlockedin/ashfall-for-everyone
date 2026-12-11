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
public record RoomData(String name, RoomType type, List<Integer> cores, RoomShape shape, int crypts, int secrets, int trappedChests, List<BlockPos> trapChests) {
   public RoomData(String name, RoomType type, List<Integer> cores, RoomShape shape, int crypts, int secrets, int trappedChests, List<BlockPos> trapChests) {
      cores = List.copyOf(cores);
      trapChests = List.copyOf(trapChests);
      this.name = name;
      this.type = type;
      this.cores = cores;
      this.shape = shape;
      this.crypts = crypts;
      this.secrets = secrets;
      this.trappedChests = trappedChests;
      this.trapChests = trapChests;
   }
}
