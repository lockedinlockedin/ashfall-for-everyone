package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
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
public final class SeeThroughBlocks {
   private static volatile LongSet hidden = LongSets.EMPTY_SET;
   private static final Map<Object, LongSet> BY_OWNER = new IdentityHashMap();

   private SeeThroughBlocks() {
   }

   public static boolean hides(int x, int y, int z) {
      LongSet set = hidden;
      return !set.isEmpty() && set.contains(BlockPos.asLong(x, y, z));
   }

   public static boolean isHidden(long pos) {
      return hidden.contains(pos);
   }

   public static void set(Object owner, LongSet next) {
      LongSet mine = (LongSet)BY_OWNER.getOrDefault(owner, LongSets.EMPTY_SET);
      if (!mine.equals(next)) {
         if (next.isEmpty()) {
            BY_OWNER.remove(owner);
         } else {
            BY_OWNER.put(owner, new LongOpenHashSet(next));
         }

         LongSet union;
         if (BY_OWNER.isEmpty()) {
            union = LongSets.EMPTY_SET;
         } else if (BY_OWNER.size() == 1) {
            union = (LongSet)BY_OWNER.values().iterator().next();
         } else {
            union = new LongOpenHashSet();

            for (LongSet set : BY_OWNER.values()) {
               union.addAll(set);
            }
         }

         LongSet previous = hidden;
         if (!previous.equals(union)) {
            LongSet published = union;
            hidden = union;
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.levelRenderer != null && minecraft.level != null) {
               LongIterator var7 = previous.iterator();

               while (var7.hasNext()) {
                  long pos = (Long)var7.next();
                  if (!published.contains(pos)) {
                     dirty(minecraft, pos);
                  }
               }

               var7 = published.iterator();

               while (var7.hasNext()) {
                  long pos = (Long)var7.next();
                  if (!previous.contains(pos)) {
                     dirty(minecraft, pos);
                  }
               }
            }
         }
      }
   }

   public static void clear(Object owner) {
      set(owner, LongSets.EMPTY_SET);
   }

   private static void dirty(Minecraft minecraft, long pos) {
      int x = BlockPos.getX(pos);
      int y = BlockPos.getY(pos);
      int z = BlockPos.getZ(pos);
      minecraft.levelRenderer.setBlocksDirty(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
   }
}
