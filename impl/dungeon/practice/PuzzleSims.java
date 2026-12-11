package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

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
final class PuzzleSims {
   private static final int REREAD_DELAY = 5;
   private final PracticeSession session;
   private final List<PuzzleSim> sims = new ArrayList();
   private final List<long[]> rereads = new ArrayList();

   PuzzleSims(PracticeSession session) {
      this.session = session;
   }

   static boolean puzzle(Placed placed) {
      return placed != null && placed.room() != null && placed.room().data().type() == RoomType.PUZZLE;
   }

   private static BiFunction<PracticeSession, Placed, PuzzleSim> maker(String name) {
      return switch (name) {
         case "Ice Fill" -> IceFillSim::new;
         case "Ice Path" -> IcePathSim::new;
         case "Creeper Beams" -> CreeperBeamsSim::new;
         case "Higher Blaze", "Lower Blaze" -> BlazeSim::new;
         case "Three Weirdos" -> ThreeWeirdosSim::new;
         case "Quiz" -> QuizSim::new;
         case "Tic Tac Toe" -> TicTacToeSim::new;
         case "Teleport Maze" -> TeleportMazeSim::new;
         case "Water Board" -> WaterBoardSim::new;
         case "Boulder" -> BoulderSim::new;
         default -> null;
      };
   }

   void start() {
      this.sims.clear();

      for (Placed placed : this.session.rooms) {
         if (puzzle(placed)) {
            BiFunction<PracticeSession, Placed, PuzzleSim> make = maker(placed.name());
            if (make == null) {
               Logger.info("practice puzzle not simulated, room=" + placed.name());
            } else {
               this.sims.add((PuzzleSim)make.apply(this.session, placed));
            }
         }
      }

      this.clearTagged();

      for (PuzzleSim sim : this.sims) {
         this.begin(sim);
      }
   }

   void reset() {
      this.clearTagged();

      for (PuzzleSim sim : this.sims) {
         this.begin(sim);
      }
   }

   private void begin(PuzzleSim sim) {
      sim.begin();
      this.rereadLater(sim);
      Logger.info("practice puzzle begun, room=" + sim.placed.name());
   }

   private void rereadLater(PuzzleSim sim) {
      this.rereads.add(new long[]{this.session.server.getTickCount() + 5, this.sims.indexOf(sim)});
   }

   void tick() {
      for (PuzzleSim sim : this.sims) {
         try {
            if (sim.step()) {
               this.rereadLater(sim);
            }
         } catch (RuntimeException var6) {
            Logger.error("practice puzzle tick failed, room=" + sim.placed.name() + ", error=" + var6);
         }
      }

      long now = this.session.server.getTickCount();
      Iterator<long[]> it = this.rereads.iterator();

      while (it.hasNext()) {
         long[] due = (long[])it.next();
         if (due[0] <= now) {
            it.remove();
            PuzzleSim sim = (PuzzleSim)this.sims.get((int)due[1]);
            Minecraft.getInstance().execute(sim::rereadOnClient);
         }
      }

      if (now % 20L == 0L) {
         this.clearOrphans();
      }
   }

   InteractionResult use(ServerPlayer player, BlockPos pos) {
      PuzzleSim sim = this.at(pos);
      if (sim == null) {
         return null;
      } else if (sim.isReward(pos)) {
         sim.rewardOpened(player);
         return InteractionResult.PASS;
      } else {
         return sim.use(player, pos);
      }
   }

   InteractionResult useEntity(ServerPlayer player, Entity entity) {
      PuzzleSim sim = this.owner(entity);
      return sim == null ? null : sim.useEntity(player, entity);
   }

   boolean damaged(LivingEntity entity, DamageSource source, float amount) {
      PuzzleSim sim = this.owner(entity);
      return sim == null || sim.damaged(entity, source, amount);
   }

   void died(LivingEntity entity) {
      PuzzleSim sim = this.owner(entity);
      if (sim != null) {
         sim.died(entity);
      }
   }

   boolean inPuzzle(BlockPos pos) {
      return puzzle(this.session.roomAt(pos));
   }

   private PuzzleSim at(BlockPos pos) {
      Placed placed = this.session.roomAt(pos);

      for (PuzzleSim sim : this.sims) {
         if (sim.placed == placed) {
            return sim;
         }
      }

      return null;
   }

   private PuzzleSim owner(Entity entity) {
      if (!entity.entityTags().contains("ashfall_practice_puzzle")) {
         return null;
      } else {
         for (PuzzleSim sim : this.sims) {
            if (sim.owns(entity)) {
               return sim;
            }
         }

         return null;
      }
   }

   private void clearTagged() {
      List<Entity> tagged = new ArrayList();

      for (Entity entity : this.session.level.getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_puzzle")) {
            tagged.add(entity);
         }
      }

      tagged.forEach(Entity::discard);

      for (PuzzleSim sim : this.sims) {
         sim.owned.clear();
      }
   }

   private void clearOrphans() {
      List<Entity> orphans = new ArrayList();

      for (Entity entity : this.session.level.getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_puzzle") && this.owner(entity) == null) {
            orphans.add(entity);
         }
      }

      orphans.forEach(Entity::discard);
   }
}
