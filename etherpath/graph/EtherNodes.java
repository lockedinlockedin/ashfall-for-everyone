package com.notmeower.client.etherpath.graph;

import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.autoroute.warp.Etherwarps$Classification;
import com.notmeower.client.etherpath.world.BlockView;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
public final class EtherNodes {
   private EtherNodes() {
   }

   public static List<BlockPos> find(BlockView view, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean tightSpaces) {
      Etherwarps$Classification blocks = Etherwarps.classification();
      List<BlockPos> found = new ArrayList();

      for (int y = minY; y <= maxY; y++) {
         for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
               if (isNode(view, blocks, x, y, z, tightSpaces)) {
                  found.add(new BlockPos(x, y, z));
               }
            }
         }
      }

      return found;
   }

   public static List<BlockPos> thin(List<BlockPos> nodes, int stride, Set<BlockPos> keep) {
      if (stride <= 1) {
         return nodes;
      } else {
         Set<Long> taken = new HashSet();
         List<BlockPos> thinned = new ArrayList();

         for (BlockPos pos : nodes) {
            if (keep.contains(pos)) {
               thinned.add(pos);
            } else {
               long cell = Math.floorDiv(pos.getX(), stride) & 2097151L
                  | (Math.floorDiv(pos.getY(), stride) & 2097151L) << 21
                  | (Math.floorDiv(pos.getZ(), stride) & 2097151L) << 42;
               if (taken.add(cell)) {
                  thinned.add(pos);
               }
            }
         }

         return thinned;
      }
   }

   public static boolean isNode(BlockView view, int x, int y, int z, boolean tightSpaces) {
      return isNode(view, Etherwarps.classification(), x, y, z, tightSpaces);
   }

   public static boolean isNode(BlockView view, Etherwarps$Classification blocks, int x, int y, int z, boolean tightSpaces) {
      int floor = view.stateIdAt(x, y, z);
      if (floor == -1 || blocks.passable(floor)) {
         return false;
      } else if (blocks.noLanding(floor)) {
         return false;
      } else {
         int above = view.stateIdAt(x, y + 1, z);
         if (!blocks.clear(above)) {
            return false;
         } else {
            int body = blocks.raises(floor) ? 1 : 0;
            if (body > 0 && !blocks.clear(view.stateIdAt(x, y + 2, z))) {
               return false;
            } else {
               return tightSpaces ? true : blocks.clear(view.stateIdAt(x, y + 2 + body, z));
            }
         }
      }
   }
}
