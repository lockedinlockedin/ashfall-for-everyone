package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.impl.modules.movement.ScaffoldDoomed.Placed;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashSet;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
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
final class ScaffoldDoomed {
   private static final int KEEP_TICKS = 100;
   private final Map<BlockPos, Placed> placed = new ConcurrentHashMap();
   private final Queue<BlockPos> takenBack = new ConcurrentLinkedQueue();
   private final Set<BlockPos> doomed = new HashSet();
   private int ticks;

   void placed(BlockPos cell, BlockPos support) {
      this.placed.put(cell.immutable(), new Placed(support.immutable(), this.ticks));
   }

   void received(Packet<?> packet) {
      if (!this.placed.isEmpty()) {
         if (packet instanceof BundlePacket<?> bundle) {
            for (Packet<?> sub : bundle.subPackets()) {
               this.received(sub);
            }
         } else if (packet instanceof ClientboundBlockUpdatePacket update) {
            this.check(update.getPos(), update.getBlockState());
         } else if (packet instanceof ClientboundSectionBlocksUpdatePacket section) {
            section.runUpdates(this::check);
         }
      }
   }

   private void check(BlockPos pos, BlockState state) {
      if (this.placed.containsKey(pos)) {
         if (state.canBeReplaced()) {
            this.takenBack.add(pos.immutable());
         } else {
            this.placed.remove(pos);
         }
      }
   }

   String tick() {
      this.ticks++;
      this.placed.values().removeIf(entryx -> this.ticks - entryx.tick() > 100);
      this.doomed.removeIf(cellx -> !this.placed.containsKey(cellx));
      Set<BlockPos> gone = new HashSet();

      for (BlockPos pos = (BlockPos)this.takenBack.poll(); pos != null; pos = (BlockPos)this.takenBack.poll()) {
         gone.add(pos);
      }

      if (gone.isEmpty()) {
         return null;
      } else {
         StringBuilder newly = null;
         boolean grew = true;

         while (grew) {
            grew = false;

            for (Map$Entry<BlockPos, Placed> entry : this.placed.entrySet()) {
               BlockPos cell = entry.getKey();
               BlockPos support = entry.getValue().support();
               if (!gone.contains(cell) && !this.doomed.contains(cell) && (gone.contains(support) || this.doomed.contains(support))) {
                  this.doomed.add(cell);
                  grew = true;
                  newly = (newly == null ? new StringBuilder() : newly.append(", ")).append(cell.toShortString());
               }
            }
         }

         this.placed.keySet().removeAll(gone);
         return newly == null ? null : newly.toString();
      }
   }

   boolean contains(BlockPos pos) {
      return this.doomed.contains(pos);
   }

   void clear() {
      this.placed.clear();
      this.takenBack.clear();
      this.doomed.clear();
   }
}
