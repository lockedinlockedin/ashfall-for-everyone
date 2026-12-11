package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.etherpath.world.Unbreakables;
import com.notmeower.client.impl.dungeon.practice.BreakerRules.Broken;
import com.notmeower.client.impl.modules.settings.PracticeRoomModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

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
final class BreakerRules {
   static final String REFUSED = "A mystical force prevents you from digging that block!";
   private final PracticeSession session;
   private final Deque<Broken> broken = new ArrayDeque();
   private volatile double charges = Double.NaN;
   private final AtomicInteger reserved = new AtomicInteger();
   private int shownCharges = -1;

   BreakerRules(PracticeSession session) {
      this.session = session;
   }

   int max() {
      return PracticeRoomModule.I == null ? 20 : (int)PracticeRoomModule.I.breakerCharges.get();
   }

   int charges() {
      if (Double.isNaN(this.charges)) {
         this.charges = this.max();
      }

      return (int)Math.floor(this.charges);
   }

   boolean mayBreak(Player player, BlockPos pos, BlockState state) {
      if (chest(state)) {
         player.sendSystemMessage(Component.literal("A mystical force prevents you from digging that block!"));
         return false;
      } else if (player.isCreative()) {
         return true;
      } else if (!PracticeItems.is(player.getMainHandItem(), "DUNGEONBREAKER")) {
         return false;
      } else {
         Block block = state.getBlock();
         boolean kept = Unbreakables.stateIds()[Block.getId(state)]
            || block instanceof AbstractSkullBlock
            || block instanceof LeverBlock
            || block instanceof ButtonBlock
            || this.session.puzzles.inPuzzle(pos)
            || this.session.goldor.protects(pos);
         if (!kept && this.charges() >= 1) {
            return true;
         } else {
            player.sendSystemMessage(Component.literal("A mystical force prevents you from digging that block!"));
            return false;
         }
      }
   }

   boolean reserve() {
      if (this.charges() - this.reserved.get() < 1) {
         return false;
      } else {
         this.reserved.incrementAndGet();
         return true;
      }
   }

   void breakReserved(ServerPlayer player, BlockPos pos) {
      this.reserved.decrementAndGet();
      BlockState state = this.session.level.getBlockState(pos);
      if (player != null && player.level() == this.session.level && !state.isAir()) {
         if (!chest(state) && (player.isCreative() || this.charges() >= 1)) {
            this.broke(player, pos, state, this.session.level.getBlockEntity(pos));
            this.session.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 818);
         } else {
            player.connection.send(new ClientboundBlockUpdatePacket(this.session.level, pos));
         }
      }
   }

   static boolean chest(BlockState state) {
      return state.getBlock() instanceof ChestBlock;
   }

   void broke(Player player, BlockPos pos, BlockState state, BlockEntity entity) {
      if (!player.isCreative()) {
         CompoundTag saved = entity == null ? null : entity.saveWithFullMetadata(this.session.level.registryAccess());
         this.broken.add(new Broken(pos.immutable(), state, saved, this.session.server.getTickCount() + this.respawnTicks()));
         this.charges = this.charges() - 1;
         this.refreshLore();
      }
   }

   private long respawnTicks() {
      return Math.round((PracticeRoomModule.I == null ? 10.0 : PracticeRoomModule.I.breakerRespawn.get()) * 20.0);
   }

   void tick() {
      double perTick = (PracticeRoomModule.I == null ? 2.0 : PracticeRoomModule.I.breakerRecharge.get()) / 20.0;
      this.charges = Math.min(this.max(), (Double.isNaN(this.charges) ? this.max() : this.charges) + perTick);
      long now = this.session.server.getTickCount();
      Iterator<Broken> it = this.broken.iterator();

      while (it.hasNext()) {
         Broken block = (Broken)it.next();
         if (block.due() <= now && !this.occupied(block.pos())) {
            this.session.level.setBlock(block.pos(), block.state(), 818);
            if (block.entity() != null) {
               BlockEntity entity = BlockEntity.loadStatic(block.pos(), block.state(), block.entity(), this.session.level.registryAccess());
               if (entity != null) {
                  this.session.level.setBlockEntity(entity);
               }
            }

            it.remove();
         }
      }

      this.refreshLore();
   }

   void forget(int x0, int y0, int z0, int x1, int y1, int z1) {
      this.broken
         .removeIf(
            block -> block.pos().getX() >= x0
               && block.pos().getX() <= x1
               && block.pos().getY() >= y0
               && block.pos().getY() <= y1
               && block.pos().getZ() >= z0
               && block.pos().getZ() <= z1
         );
   }

   private boolean occupied(BlockPos pos) {
      AABB box = new AABB(pos);

      for (ServerPlayer player : this.session.server.getPlayerList().getPlayers()) {
         if (player.getBoundingBox().intersects(box)) {
            return true;
         }
      }

      return false;
   }

   void refill() {
      this.charges = this.max();
   }

   void reset() {
      this.broken.clear();
      this.charges = this.max();
      this.refreshLore();
   }

   private void refreshLore() {
      int now = this.charges();
      if (now != this.shownCharges) {
         this.shownCharges = now;

         for (ServerPlayer player : this.session.server.getPlayerList().getPlayers()) {
            Inventory inventory = player.getInventory();

            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
               ItemStack stack = inventory.getItem(slot);
               if (PracticeItems.is(stack, "DUNGEONBREAKER")) {
                  stack.set(DataComponents.LORE, new ItemLore(PracticeItems.breakerLore(now, this.max())));
               }
            }
         }
      }
   }
}
