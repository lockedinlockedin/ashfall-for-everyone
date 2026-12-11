package com.notmeower.client.impl.dungeon.practice;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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
final class SharpShooterSim {
   private static final Vec3 PLATE = new Vec3(63.5, 127.0, 35.5);
   private static final int[] XS = new int[]{68, 66, 64};
   private static final int[] YS = new int[]{130, 128, 126};
   private static final int Z = 50;
   private static final AABB WALL = new AABB(60.0, 120.0, 44.0, 72.0, 136.0, 53.0);
   private final GoldorSim goldor;
   private final Random random = new Random();
   private final List<BlockPos> order = new ArrayList();
   private final Map<UUID, Vec3> flying = new HashMap();
   private int hits;
   private int emptyTicks;
   private boolean running;
   private boolean done;

   SharpShooterSim(GoldorSim goldor) {
      this.goldor = goldor;
   }

   void place() {
      this.order.clear();
      this.flying.clear();
      this.hits = 0;
      this.emptyTicks = 0;
      this.running = false;
      this.done = false;
   }

   boolean done() {
      return this.done;
   }

   void tick() {
      if (!this.done) {
         ServerPlayer on = this.onPlate();
         if (on == null) {
            if (this.running && ++this.emptyTicks >= 2) {
               this.stop();
            }
         } else {
            this.emptyTicks = 0;
            if (!this.running) {
               this.start();
            }

            Set<BlockPos> struck = new HashSet();
            Set<UUID> seen = new HashSet();

            for (AbstractArrow arrow : this.goldor.level().getEntitiesOfClass(AbstractArrow.class, WALL, a -> true)) {
               seen.add(arrow.getUUID());
               Vec3 motion = arrow.getDeltaMovement();
               if (motion.lengthSqr() > 1.0E-4) {
                  this.flying.put(arrow.getUUID(), motion);
               } else {
                  Vec3 last = (Vec3)this.flying.remove(arrow.getUUID());
                  if (last != null) {
                     BlockPos block = this.struck(arrow.position(), last);
                     if (block != null) {
                        struck.add(block);
                     }
                  }
               }
            }

            this.flying.keySet().retainAll(seen);

            while (this.hits < this.order.size() && struck.remove(this.order.get(this.hits))) {
               this.goldor.level().setBlock((BlockPos)this.order.get(this.hits), Blocks.BLUE_TERRACOTTA.defaultBlockState(), 818);
               this.goldor.level().playSound(null, (BlockPos)this.order.get(this.hits), SoundEvents.ARROW_HIT_PLAYER, SoundSource.BLOCKS, 0.6F, 1.6F);
               if (++this.hits == this.order.size()) {
                  this.running = false;
                  this.done = true;
                  this.goldor.deviceDone(on, 3);
                  return;
               }

               this.light((BlockPos)this.order.get(this.hits));
            }
         }
      }
   }

   private void start() {
      this.order.clear();

      for (int y : YS) {
         for (int x : XS) {
            this.order.add(new BlockPos(x, y, 50));
         }
      }

      Collections.shuffle(this.order, this.random);
      this.hits = 0;
      this.running = true;
      this.light((BlockPos)this.order.getFirst());
   }

   private void stop() {
      this.running = false;
      this.emptyTicks = 0;

      for (BlockPos target : this.order) {
         this.goldor.level().setBlock(target, Blocks.BLUE_TERRACOTTA.defaultBlockState(), 818);
      }

      this.order.clear();
   }

   private void light(BlockPos target) {
      this.goldor.level().setBlock(target, Blocks.EMERALD_BLOCK.defaultBlockState(), 818);
   }

   private ServerPlayer onPlate() {
      for (ServerPlayer player : this.goldor.level().players()) {
         if (!player.isSpectator()
            && Math.abs(player.getX() - PLATE.x) <= 0.6
            && Math.abs(player.getZ() - PLATE.z) <= 0.6
            && Math.abs(player.getY() - PLATE.y) <= 1.5) {
            return player;
         }
      }

      return null;
   }

   private BlockPos struck(Vec3 rest, Vec3 heading) {
      Vec3 step = heading.normalize().scale(0.05);
      Vec3 probe = rest;

      for (int i = 0; i < 10; i++) {
         probe = probe.add(step);
         BlockPos block = BlockPos.containing(probe);
         if (!this.goldor.level().getBlockState(block).isAir()) {
            return block;
         }
      }

      return null;
   }
}
