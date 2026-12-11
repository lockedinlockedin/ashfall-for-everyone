package com.notmeower.client.autoroute.warp;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.LinkedHashMap;
import java.util.Map;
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
public final class WarpTrace {
   private static final int LIMIT = 512;
   private static final Map<String, BlockPos> landings = new LinkedHashMap();

   private WarpTrace() {
   }

   public static String key(BlockPos from, Aim aim) {
      return from.toShortString() + "|" + Math.round(aim.yaw() * 10.0F) + "," + Math.round(aim.pitch() * 10.0F);
   }

   public static void record(BlockPos from, Aim aim, BlockPos landed) {
      if (from != null && aim != null && landed != null) {
         if (landings.size() >= 512) {
            landings.remove(landings.keySet().iterator().next());
         }

         landings.put(key(from, aim), landed);
      }
   }

   public static BlockPos landing(BlockPos from, Aim aim) {
      return from != null && aim != null ? (BlockPos)landings.get(key(from, aim)) : null;
   }

   public static void clear() {
      landings.clear();
   }
}
