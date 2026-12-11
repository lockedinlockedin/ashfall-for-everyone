package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.mixin.AccessorFallingBlockEntity;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;

public class ConfigingBlocksModule extends Module {
   public static ConfigingBlocksModule I;
   private static final int CAP = 4096;
   private final Map<BlockPos, BlockState> placed = new LinkedHashMap();
   private final Map<FallingBlockEntity, BlockState> falling = new IdentityHashMap();
   private Block selected;
   private boolean editMode;

   public ConfigingBlocksModule() {
      super("Configing Blocks", "Place client sided blocks down", Category.MISC, -1);
      I = this;
   }

   public void select(Block block) {
      this.selected = block;
   }

   public Block selected() {
      return this.selected;
   }

   public boolean toggleEditMode() {
      this.editMode = !this.editMode;
      return this.editMode;
   }

   public boolean editMode() {
      return this.editMode;
   }

   public static boolean handleUse(Minecraft minecraft) {
      ConfigingBlocksModule module = I;
      if (module != null && module.isEnabled() && module.editMode) {
         module.place(minecraft);
         return true;
      } else {
         return false;
      }
   }

   public static boolean handleAttack(Minecraft minecraft) {
      ConfigingBlocksModule module = I;
      if (module != null && module.isEnabled() && module.editMode) {
         module.remove(minecraft);
         return true;
      } else {
         return false;
      }
   }

   private boolean place(Minecraft minecraft) {
      if (this.selected != null
         && minecraft.level != null
         && minecraft.player != null
         && minecraft.hitResult instanceof BlockHitResult hit
         && hit.getType() == Type.BLOCK) {
         ClientLevel level = minecraft.level;
         BlockPos pos = hit.getBlockPos().relative(hit.getDirection()).immutable();
         if (!this.placed.containsKey(pos) && level.getBlockState(pos).canBeReplaced()) {
            BlockState state = this.selected.defaultBlockState();
            Item item = this.selected.asItem();
            if (item instanceof BlockItem) {
               BlockPlaceContext context = new BlockPlaceContext(minecraft.player, InteractionHand.MAIN_HAND, new ItemStack(item), hit);
               BlockState placedState = this.selected.getStateForPlacement(context);
               if (placedState == null) {
                  return false;
               }

               state = placedState;
            }

            if (state.canSurvive(level, pos) && level.isUnobstructed(state, pos, CollisionContext.placementContext(minecraft.player))) {
               this.placed.put(pos, state);
               level.setBlock(pos, state, 3);
               if (state.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(pos.below()))) {
                  this.startFalling(level, pos, state);
               }

               this.trim(level);
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private boolean remove(Minecraft minecraft) {
      HitResult hit = minecraft.hitResult;
      if (hit instanceof BlockHitResult block && hit.getType() == Type.BLOCK) {
         BlockPos pos = block.getBlockPos();
         if (this.placed.containsKey(pos)) {
            this.removePlaced(minecraft.level, pos);
            return true;
         }
      }

      if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof FallingBlockEntity entity && this.falling.remove(entity) != null) {
         entity.discard();
         return true;
      } else {
         return false;
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level != null) {
         for (Map$Entry<BlockPos, BlockState> entry : new ArrayList(this.placed.entrySet())) {
            BlockPos pos = entry.getKey();
            BlockState state = entry.getValue();
            if (!state.canSurvive(level, pos)) {
               this.removePlaced(level, pos);
            } else {
               if (!level.getBlockState(pos).equals(state)) {
                  level.setBlock(pos, state, 3);
               }

               if (state.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(pos.below()))) {
                  this.startFalling(level, pos, state);
               }
            }
         }

         Iterator<Map$Entry<FallingBlockEntity, BlockState>> it = this.falling.entrySet().iterator();

         while (it.hasNext()) {
            Map$Entry<FallingBlockEntity, BlockState> entryx = (Map$Entry<FallingBlockEntity, BlockState>)it.next();
            FallingBlockEntity entity = entryx.getKey();
            if (!entity.isAlive()) {
               it.remove();
            } else if (entity.onGround()) {
               BlockPos pos = entity.blockPosition().immutable();
               BlockState state = entryx.getValue();
               if (level.getBlockState(pos).canBeReplaced() && state.canSurvive(level, pos)) {
                  level.setBlock(pos, state, 3);
                  this.placed.put(pos, state);
               }

               entity.discard();
               it.remove();
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.placed.clear();

      for (FallingBlockEntity entity : this.falling.keySet()) {
         entity.discard();
      }

      this.falling.clear();
   }

   @Override
   protected void onDisable() {
      this.editMode = false;
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         for (BlockPos pos : new ArrayList(this.placed.keySet())) {
            this.removePlaced(level, pos);
         }
      }

      for (FallingBlockEntity entity : this.falling.keySet()) {
         entity.discard();
      }

      this.falling.clear();
   }

   private void removePlaced(ClientLevel level, BlockPos pos) {
      if (this.placed.remove(pos) != null && !level.getBlockState(pos).isAir()) {
         level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
      }
   }

   private void startFalling(ClientLevel level, BlockPos pos, BlockState state) {
      if (this.placed.remove(pos) != null) {
         level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
         FallingBlockEntity entity = new FallingBlockEntity(EntityType.FALLING_BLOCK, level);
         ((AccessorFallingBlockEntity)entity).ashfall$setBlockState(state);
         entity.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
         entity.setStartPos(pos);
         entity.dropItem = false;
         level.addFreshEntity(entity);
         this.falling.put(entity, state);
      }
   }

   private void trim(ClientLevel level) {
      if (this.placed.size() > 4096) {
         List<BlockPos> retire = new ArrayList();

         for (BlockPos pos : this.placed.keySet()) {
            if (this.placed.size() - retire.size() <= 4096) {
               break;
            }

            retire.add(pos);
         }

         for (BlockPos pos : retire) {
            this.removePlaced(level, pos);
         }
      }
   }
}
