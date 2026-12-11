package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.impl.modules.dungeons.ArrowAlign;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
final class ArrowAlignSim {
   static final String TAG = "ashfall_practice_arrow_align";
   private static final BlockPos CORNER = new BlockPos(-2, 120, 75);
   private final GoldorSim goldor;
   private final Random random = new Random();
   private final Map<UUID, Integer> frames = new HashMap();
   private boolean done;

   ArrowAlignSim(GoldorSim goldor) {
      this.goldor = goldor;
   }

   void place() {
      this.frames.clear();
      this.done = false;
      int[] layout = ArrowAlign.SOLUTIONS[this.random.nextInt(ArrowAlign.SOLUTIONS.length)];
      int[] turns = new int[layout.length];

      boolean solved;
      do {
         solved = true;

         for (int i = 0; i < layout.length; i++) {
            turns[i] = this.random.nextInt(8);
            if (layout[i] >= 0 && turns[i] != layout[i]) {
               solved = false;
            }
         }
      } while (solved);

      for (int ix = 0; ix < layout.length; ix++) {
         if (layout[ix] >= 0) {
            ItemFrame frame = new ItemFrame(this.goldor.level(), CORNER.offset(0, ix % 5, ix / 5), Direction.EAST);
            frame.setItem(new ItemStack(Items.ARROW), false);
            frame.setRotation(turns[ix]);
            frame.setInvulnerable(true);
            frame.addTag("ashfall_practice_arrow_align");
            this.goldor.level().addFreshEntity(frame);
            this.frames.put(frame.getUUID(), layout[ix]);
         }
      }
   }

   boolean done() {
      return this.done;
   }

   void finish() {
      this.done = true;

      for (Map$Entry<UUID, Integer> each : this.frames.entrySet()) {
         if (this.goldor.level().getEntity(each.getKey()) instanceof ItemFrame frame) {
            frame.setRotation(each.getValue());
         }
      }
   }

   InteractionResult use(ServerPlayer player, Entity entity) {
      if (!(entity instanceof ItemFrame frame && this.frames.containsKey(frame.getUUID()))) {
         return null;
      } else if (this.done) {
         return InteractionResult.SUCCESS;
      } else {
         frame.setRotation((frame.getRotation() + 1) % 8);
         this.goldor.level().playSound(null, frame.blockPosition(), SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);

         for (Map$Entry<UUID, Integer> each : this.frames.entrySet()) {
            if (!(this.goldor.level().getEntity(each.getKey()) instanceof ItemFrame one) || one.getRotation() != each.getValue()) {
               return InteractionResult.SUCCESS;
            }
         }

         this.done = true;
         this.goldor.deviceDone(player, 2);
         return InteractionResult.SUCCESS;
      }
   }
}
