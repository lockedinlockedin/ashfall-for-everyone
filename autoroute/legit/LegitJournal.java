package com.notmeower.client.autoroute.legit;

import com.notmeower.client.autoroute.legit.LegitJournal.BlockChange;
import com.notmeower.client.autoroute.legit.LegitJournal.EntityGone;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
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
public final class LegitJournal {
   private static final int FLAGS = 818;
   private static volatile ServerLevel level;
   private static volatile boolean recording;
   private static volatile boolean replaying;
   private static boolean applying;
   private static final ConcurrentLinkedQueue<LegitJournal.Entry> pending = new ConcurrentLinkedQueue();

   private LegitJournal() {
   }

   static void record(ServerLevel target) {
      level = target;
      recording = target != null;
      if (target == null) {
         pending.clear();
      }
   }

   static List<LegitJournal.Entry> drain() {
      List<LegitJournal.Entry> out = new ArrayList();

      LegitJournal.Entry entry;
      while ((entry = (LegitJournal.Entry)pending.poll()) != null) {
         out.add(entry);
      }

      return out;
   }

   static void clear() {
      pending.clear();
   }

   public static boolean replaying() {
      return replaying;
   }

   static void setReplaying(boolean on) {
      replaying = on;
   }

   private static boolean noting(Level at) {
      return recording && at == level && !applying;
   }

   public static void block(Level at, BlockPos pos, BlockState next) {
      if (noting(at)) {
         BlockState now = at.getBlockState(pos);
         if (now != next) {
            pending.add(new BlockChange(pos.immutable(), now, tagOf(at, pos, now)));
         }
      }
   }

   public static void entityGone(Entity entity) {
      if (noting(entity.level())) {
         pending.add(new EntityGone(entity));
      }
   }

   public static void note(Level at, LegitJournal.Entry entry) {
      if (noting(at)) {
         pending.add(entry);
      }
   }

   static void apply(MinecraftServer server, List<LegitJournal.Entry> entries, boolean undo) {
      if (!entries.isEmpty()) {
         ServerLevel target = level;
         server.execute(() -> {
            if (target != null) {
               applying = true;

               try {
                  if (undo) {
                     for (int i = entries.size() - 1; i >= 0; i--) {
                        ((LegitJournal.Entry)entries.get(i)).undo(target);
                     }
                  } else {
                     for (LegitJournal.Entry entry : entries) {
                        entry.redo(target);
                     }
                  }
               } finally {
                  applying = false;
               }
            }
         });
      }
   }

   private static CompoundTag tagOf(Level at, BlockPos pos, BlockState state) {
      if (!state.hasBlockEntity()) {
         return null;
      } else {
         BlockEntity entity = at.getBlockEntity(pos);
         return entity == null ? null : entity.saveWithFullMetadata(at.registryAccess());
      }
   }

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
   public interface Entry {
      void undo(ServerLevel var1);

      void redo(ServerLevel var1);
   }
}
