package com.notmeower.client.impl.dungeon.practice;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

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
final class SimonSaysSim {
   static final BlockPos START = new BlockPos(110, 121, 91);
   private static final int LANTERN_X = 111;
   private static final int BUTTON_X = 110;
   private static final int BOTTOM = 120;
   private static final int SOUTH = 92;
   private static final int WINDOW = 10;
   private static final int FLASH = 10;
   private static final int LENGTH = 5;
   private static final int[] SKIPS_AT = new int[]{3, 6, 10, 15, 21};
   private static final BlockState BUTTON = (BlockState)((BlockState)Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL))
      .setValue(ButtonBlock.FACING, Direction.WEST);
   private final GoldorSim goldor;
   private final Random random = new Random();
   private SimonSaysSim.State state = SimonSaysSim.State.IDLE;
   private int windowEnds;
   private final Map<UUID, Integer> presses = new HashMap();
   private final Map<UUID, Integer> pressedAt = new HashMap();
   private final List<Integer> shown = new ArrayList();
   private final List<Integer> answer = new ArrayList();
   private int showStarted;
   private int entered;
   private boolean clearButtons;
   private ServerPlayer last;

   SimonSaysSim(GoldorSim goldor) {
      this.goldor = goldor;
   }

   void place() {
      this.state = SimonSaysSim.State.IDLE;
      this.presses.clear();
      this.pressedAt.clear();
      this.shown.clear();
      this.answer.clear();
      this.entered = 0;
      this.clearButtons = false;
   }

   boolean done() {
      return this.state == SimonSaysSim.State.DONE;
   }

   void finish() {
      this.state = SimonSaysSim.State.DONE;
   }

   void use(ServerPlayer player, BlockPos pos) {
      int now = this.goldor.now();
      if (pos.equals(START)) {
         if (this.state != SimonSaysSim.State.DONE) {
            if (this.state == SimonSaysSim.State.WINDOW) {
               if ((Integer)this.pressedAt.getOrDefault(player.getUUID(), -1) != now) {
                  this.presses.merge(player.getUUID(), 1, Integer::sum);
               }

               this.pressedAt.put(player.getUUID(), now);
            } else {
               this.clear();
               this.presses.clear();
               this.pressedAt.clear();
               this.presses.put(player.getUUID(), 1);
               this.pressedAt.put(player.getUUID(), now);
               this.windowEnds = now + 10;
               this.state = SimonSaysSim.State.WINDOW;
               this.last = player;
            }
         }
      } else {
         int cell = cellOf(pos, 110);
         if (this.state == SimonSaysSim.State.AWAITING && cell >= 0) {
            this.last = player;
            if (cell != (Integer)this.answer.get(this.entered)) {
               this.state = SimonSaysSim.State.IDLE;
               this.clearButtons = true;
            } else {
               this.goldor.level().playSound(null, pos, (SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 2.0F, 2.0F);
               if (++this.entered >= this.answer.size()) {
                  this.clearButtons = true;
                  if (this.answer.size() >= 5) {
                     this.state = SimonSaysSim.State.DONE;
                     this.goldor.deviceDone(player, 0);
                  } else {
                     this.answer.add(this.freshCell(this.answer));
                     this.show(this.answer);
                  }
               }
            }
         }
      }
   }

   void tick() {
      int now = this.goldor.now();
      if (this.clearButtons) {
         this.clearButtons = false;

         for (int cell = 0; cell < 16; cell++) {
            this.set(pos(cell, 110), Blocks.AIR.defaultBlockState());
         }
      }

      if (this.state == SimonSaysSim.State.WINDOW && now >= this.windowEnds) {
         int skips = 0;
         int total = 0;

         for (int count : this.presses.values()) {
            total += count;

            for (int at : SKIPS_AT) {
               if (count >= at) {
                  skips++;
               }
            }
         }

         if (skips + 1 > 5) {
            this.state = SimonSaysSim.State.DONE;
            this.goldor.deviceDone(this.last, 0);
            return;
         }

         int n = Math.clamp(total, 1, 16);
         List<Integer> cells = new ArrayList();

         while (cells.size() < n) {
            cells.add(this.freshCell(cells));
         }

         this.answer.clear();
         this.answer.addAll(cells.subList(cells.size() - Math.min(skips + 1, n), cells.size()));
         this.show(cells);
      }

      if (this.state == SimonSaysSim.State.SHOWING) {
         int step = (now - this.showStarted) / 10;
         if ((now - this.showStarted) % 10 == 0) {
            if (step > 0) {
               this.set(pos((Integer)this.shown.get(step - 1), 111), Blocks.OBSIDIAN.defaultBlockState());
            }

            if (step < this.shown.size()) {
               this.set(pos((Integer)this.shown.get(step), 111), Blocks.SEA_LANTERN.defaultBlockState());
            } else {
               for (int cell = 0; cell < 16; cell++) {
                  this.set(pos(cell, 110), BUTTON);
               }

               this.entered = 0;
               this.state = SimonSaysSim.State.AWAITING;
            }
         }
      }
   }

   private void show(List<Integer> cells) {
      List<Integer> copy = new ArrayList(cells);
      this.shown.clear();
      this.shown.addAll(copy);
      this.showStarted = this.goldor.now() + 1;
      this.state = SimonSaysSim.State.SHOWING;
   }

   private void clear() {
      for (int cell = 0; cell < 16; cell++) {
         this.set(pos(cell, 111), Blocks.OBSIDIAN.defaultBlockState());
         this.set(pos(cell, 110), Blocks.AIR.defaultBlockState());
      }
   }

   private int freshCell(List<Integer> taken) {
      int cell;
      do {
         cell = this.random.nextInt(16);
      } while (taken.contains(cell));

      return cell;
   }

   private static BlockPos pos(int cell, int x) {
      return new BlockPos(x, 123 - cell / 4, 92 + cell % 4);
   }

   private static int cellOf(BlockPos pos, int x) {
      if (pos.getX() != x) {
         return -1;
      } else {
         int row = 123 - pos.getY();
         int column = pos.getZ() - 92;
         return row >= 0 && row <= 3 && column >= 0 && column <= 3 ? row * 4 + column : -1;
      }
   }

   private void set(BlockPos pos, BlockState state) {
      if (this.goldor.level().getBlockState(pos) != state) {
         this.goldor.level().setBlock(pos, state, 818);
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
   private static enum State {
      IDLE,
      WINDOW,
      SHOWING,
      AWAITING,
      DONE;
   }
}
