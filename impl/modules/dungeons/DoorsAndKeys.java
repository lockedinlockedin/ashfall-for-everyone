package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.RoomConnections;
import com.notmeower.client.etherpath.dungeon.RoomConnections.DoorType;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Goal;
import com.notmeower.client.impl.modules.dungeons.ClearPlan.Edge;
import com.notmeower.client.impl.modules.dungeons.ClearPlan.Reach;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.impl.utils.StarredTracker;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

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
final class DoorsAndKeys {
   private final AutoClearModule clear;
   private static final int DOOR_WAIT_TICKS = 60;
   private static final int KEY_WAIT_TICKS = 40;
   private static final int AIM_TICKS = 20;

   DoorsAndKeys(AutoClearModule clear) {
      this.clear = clear;
   }

   void doorAim(Minecraft minecraft, LocalPlayer self, ClientLevel level) {
      BlockPos gap = RoomConnections.doorwayOf(this.clear.door.doorCell(), this.clear.door.doorSide());
      if (RoomConnections.typeOf(level, gap) == DoorType.OPEN) {
         this.doorOpened();
      } else {
         BlockPos block = this.doorBlock(level, self);
         if (block == null) {
            if (++this.clear.tries > 2) {
               this.clear.travel.tripFailed("the door didn't open");
            } else {
               this.clear.enter(AutoClearModule$Phase.DOOR_WAIT);
            }
         } else if (inReach(self, block) && this.doorInSight(level, self, block)) {
            if (this.clear.handReady || this.clear.safeHand(self)) {
               Vec3 eye = self.getEyePosition();
               float[] look = RotationUtils.look(eye, HitVectors.aimPointOn(level, block, eye));
               this.clear.travel.follow(self, look[0], look[1]);
               if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK && inPanel(hit.getBlockPos(), gap)) {
                  if (this.clear.clicker.click("the door")) {
                     this.clear.stats.doorClicks++;
                     this.clear.tries++;
                     this.clear.enter(AutoClearModule$Phase.DOOR_WAIT);
                  }
               } else {
                  if (this.clear.phaseTicks > 20) {
                     if (++this.clear.tries < 2) {
                        this.clear.enter(AutoClearModule$Phase.DOOR_AIM);
                     } else if (!this.clear.walkAgain(self)) {
                        this.clear.travel.tripFailed("could not aim at the door");
                     }
                  }
               }
            }
         } else if (!this.clear.walkAgain(self)) {
            if (this.clear.phaseTicks > 20) {
               this.clear.travel.tripFailed("could not get within reach of the door");
            }
         }
      }
   }

   void doorWait(ClientLevel level) {
      BlockPos gap = RoomConnections.doorwayOf(this.clear.door.doorCell(), this.clear.door.doorSide());
      if (RoomConnections.typeOf(level, gap) == DoorType.OPEN) {
         this.doorOpened();
      } else if (this.clear.phaseTicks >= 60) {
         if (this.clear.tries < 2) {
            this.clear.enter(AutoClearModule$Phase.DOOR_AIM);
         } else {
            Logger.warn("auto clear door did not open, door=" + gap.toShortString() + " keys=" + ScoreboardUtils.dungeonKeyDebug());
            this.clear.travel.tripFailed("the door didn't open");
         }
      }
   }

   private void doorOpened() {
      if (this.clear.door != null && this.clear.door.door() == Edge.BLOOD) {
         this.clear.bloodOpened = true;
         this.clear.bloodKeyLine = false;
      }

      Logger.info("auto clear door open, clicks=" + this.clear.stats.doorClicks);
      this.clear.failedKeys.clear();
      this.clear.releaseAim();
      this.clear.enter(AutoClearModule$Phase.PICK);
   }

   BlockPos doorBlock(ClientLevel level, LocalPlayer self) {
      if (this.clear.door == null) {
         return null;
      } else {
         BlockPos gap = RoomConnections.doorwayOf(this.clear.door.doorCell(), this.clear.door.doorSide());
         Vec3 eye = self.getEyePosition();
         BlockPos best = null;
         double bestReach = Double.MAX_VALUE;

         for (BlockPos pos : BlockPos.betweenClosed(gap.getX() - 1, 69, gap.getZ() - 1, gap.getX() + 1, 72, gap.getZ() + 1)) {
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.COAL_BLOCK) || state.is(Blocks.RED_TERRACOTTA)) {
               double reach = HitVectors.cubeReach(eye, pos);
               if (reach < bestReach) {
                  bestReach = reach;
                  best = pos.immutable();
               }
            }
         }

         return best;
      }
   }

   private static boolean inPanel(BlockPos pos, BlockPos gap) {
      return Math.abs(pos.getX() - gap.getX()) <= 1 && Math.abs(pos.getZ() - gap.getZ()) <= 1 && pos.getY() >= 69 && pos.getY() <= 72;
   }

   boolean doorInSight(ClientLevel level, LocalPlayer self, BlockPos block) {
      Vec3 eye = self.getEyePosition();
      BlockHitResult hit = level.clip(new ClipContext(eye, HitVectors.aimPointOn(level, block, eye), Block.OUTLINE, Fluid.NONE, self));
      BlockPos gap = RoomConnections.doorwayOf(this.clear.door.doorCell(), this.clear.door.doorSide());
      return hit.getType() == Type.BLOCK && inPanel(hit.getBlockPos(), gap);
   }

   static boolean inReach(LocalPlayer self, BlockPos block) {
      return HitVectors.cubeReach(self.getEyePosition(), block) <= HitVectors.interactionRange(self) - 0.3;
   }

   void keyWait(LocalPlayer self, ClientLevel level) {
      boolean held = this.clear.bloodKey ? this.clear.holdsBloodKey() : this.clear.witherKey();
      Entity key = level.getEntity(this.clear.keyId);
      if (!held && key != null && key.isAlive()) {
         if (this.clear.phaseTicks >= 10) {
            if (this.clear.tries++ < 2) {
               this.clear.travel.travel(self, Goal.KEY, backOff(level, self, key), this.clear.goalRoom, false);
            } else {
               this.clear.travel.tripFailed("the key wasn't picked up");
            }
         }
      } else if (held || this.clear.phaseTicks >= 40) {
         if (held) {
            this.clear.stats.keysTaken++;
            Logger.info("auto clear picked up a key, blood=" + this.clear.bloodKey);
         }

         this.clear.enter(AutoClearModule$Phase.PICK);
      }
   }

   private static BlockPos backOff(ClientLevel level, LocalPlayer self, Entity key) {
      ItemEntity loot = nearestItem(level, key.position(), 4.0);
      BlockPos best = null;
      double bestScore = Double.MAX_VALUE;

      for (int dy = -1; dy <= 1; dy++) {
         for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
               BlockPos at = BlockPos.containing(key.getX() + dx, self.getY() + dy, key.getZ() + dz);
               Vec3 feet = Vec3.atBottomCenterOf(at);
               double fromKey = Math.hypot(feet.x - key.getX(), feet.z - key.getZ());
               if (!(fromKey < 2.0) && !(fromKey > 3.0) && ClearGround.standsOn(level, at)) {
                  double fromLoot = loot == null ? Double.MAX_VALUE : Math.hypot(feet.x - loot.getX(), feet.z - loot.getZ());
                  double score = (fromLoot < 2.0 ? 100.0 : 0.0) + self.position().distanceTo(feet);
                  if (score < bestScore) {
                     bestScore = score;
                     best = at;
                  }
               }
            }
         }
      }

      return best != null ? best : key.blockPosition();
   }

   private static ItemEntity nearestItem(ClientLevel level, Vec3 at, double within) {
      ItemEntity best = null;
      double bestFar = within * within;

      for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(within))) {
         double far = item.position().distanceToSqr(at);
         if (far <= bestFar) {
            bestFar = far;
            best = item;
         }
      }

      return best;
   }

   static void logKey(String what, LocalPlayer self, Entity key) {
      int free = 0;

      for (ItemStack stack : self.getInventory().getNonEquipmentItems()) {
         if (stack.isEmpty()) {
            free++;
         }
      }

      Logger.info(
         "auto clear key "
            + what
            + ", body="
            + String.format(Locale.ROOT, "%.2f, %.2f, %.2f", self.getX(), self.getY(), self.getZ())
            + (
               key == null
                  ? ", stand=gone"
                  : String.format(
                     Locale.ROOT,
                     ", stand=%.2f, %.2f, %.2f age=%d far=%.2f",
                     key.getX(),
                     key.getY(),
                     key.getZ(),
                     key.tickCount,
                     Math.sqrt(key.distanceToSqr(self))
                  )
            )
            + ", free slots="
            + free
            + nearestItemNote(self)
            + ", tick "
            + self.tickCount
      );
   }

   private static String nearestItemNote(LocalPlayer self) {
      if (self.level() instanceof ClientLevel level) {
         ItemEntity item = nearestItem(level, self.position(), 4.0);
         return item == null
            ? ", no item near"
            : String.format(Locale.ROOT, ", item %s %.2f off", StarredTracker.plain(item.getItem().getHoverName()), Math.sqrt(item.distanceToSqr(self)));
      } else {
         return "";
      }
   }

   ArmorStand nearestKey(ClientLevel level, LocalPlayer self, boolean wantBlood, Map<Room, Reach> reach) {
      if (wantBlood ? !this.clear.holdsBloodKey() : !this.clear.witherKey()) {
         ArmorStand best = null;
         double bestDistance = Double.MAX_VALUE;

         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof ArmorStand stand
               && stand.isAlive()
               && !this.clear.failedKeys.contains(stand.getId())
               && (wantBlood ? "Blood Key" : "Wither Key").equals(StarredTracker.plain(stand.getName()))) {
               Room standing = ClearMap.roomOf(stand.blockPosition());
               if (standing != null && ClearMap.reached(reach, standing)) {
                  double distance = stand.distanceToSqr(self);
                  if (distance < bestDistance) {
                     bestDistance = distance;
                     best = stand;
                  }
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }
}
