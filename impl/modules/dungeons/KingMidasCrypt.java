package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.dungeons.KingMidasCrypt.Status;
import com.notmeower.client.impl.modules.dungeons.KingMidasCrypt.Turn;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.StarredTracker;
import com.notmeower.client.impl.utils.VanillaClick;
import com.notmeower.client.impl.utils.VanillaClick.Result;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.entity.Pose;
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
final class KingMidasCrypt {
   static final String ROOM = "King Midas";
   private static final String TNT = "TNT";
   private static final double REACH = 4.0;
   private static final int AROUND = 7;
   private static final int WALK_TICKS = 200;
   private static final int TURN_TICKS = 40;
   private static final int SPAWN_TICKS = 60;
   private String boomedIn;
   private BlockPos crypt;
   private BlockPos stand;
   private int startedAt = -1;
   private int turnFrom = -1;
   private int hitAt = -1;
   private boolean toldNoTnt;

   void reset() {
      this.boomedIn = null;
      this.crypt = null;
      this.stand = null;
      this.startedAt = -1;
      this.turnFrom = -1;
      this.hitAt = -1;
      this.toldNoTnt = false;
   }

   boolean due(Room room) {
      return room != null && "King Midas".equals(room.data().name()) && !room.data().name().equals(this.boomedIn);
   }

   Status tick(Minecraft minecraft, LocalPlayer self, ClientLevel level, Room room, Turn turn, boolean shown) {
      if (this.hitAt >= 0) {
         shown |= StarredTracker.starred().containsValue("King Midas");
         if (!shown && self.tickCount - this.hitAt <= 60) {
            return Status.WORKING;
         } else {
            Logger.info("auto clear king midas " + (shown ? "shows" : "has not shown") + " after the crypt, " + (self.tickCount - this.hitAt) + " ticks");
            return this.finish(room);
         }
      } else {
         Integer slot = Hotbar.slotOf(self, "TNT");
         if (slot == null) {
            if (!this.toldNoTnt) {
               this.toldNoTnt = true;
               Chat.warn("Auto Clear: King Midas needs a Superboom or Infinityboom TNT on your hotbar.");
            }

            return this.finish(room);
         } else {
            if (this.startedAt < 0) {
               this.startedAt = self.tickCount;
               this.crypt = cryptOf(level, room, self.getEyePosition());
               this.stand = this.crypt == null ? null : standBeside(level, self, this.crypt);
               Logger.info(
                  "auto clear goes to king midas's crypt, block="
                     + (this.crypt == null ? "none" : this.crypt.toShortString())
                     + " stand="
                     + (this.stand == null ? "none" : this.stand.toShortString())
               );
               if (this.crypt == null) {
                  return this.finish(room);
               }
            }

            Vec3 eye = self.getEyePosition();
            if (eye.distanceTo(Vec3.atCenterOf(this.crypt)) > 4.0) {
               if (this.stand == null || self.tickCount - this.startedAt > 200) {
                  Logger.warn("auto clear could not get within reach of king midas's crypt");
                  return this.finish(room);
               } else if (!Autopilot.active() && !Autopilot.goTo(this.stand)) {
                  Logger.warn("auto clear has no walk to king midas's crypt, " + Autopilot.failure());
                  return this.finish(room);
               } else {
                  return Status.WORKING;
               }
            } else {
               Autopilot.stop();
               if (self.getInventory().getSelectedSlot() != slot) {
                  self.getInventory().setSelectedSlot(slot);
                  return Status.WORKING;
               } else {
                  if (this.turnFrom < 0) {
                     this.turnFrom = self.tickCount;
                  }

                  float[] look = RotationUtils.look(eye, HitVectors.aimPointOn(level, this.crypt, eye));
                  turn.toward(look[0], look[1]);
                  if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK && hit.getBlockPos().distManhattan(this.crypt) <= 2) {
                     Result clicked = VanillaClick.leftClick(minecraft, self, pick -> pick instanceof BlockHitResult block && block.getType() == Type.BLOCK);
                     if (clicked.clicked()) {
                        this.hitAt = self.tickCount;
                        Logger.info("auto clear hits king midas's crypt with the tnt, tick " + self.tickCount);
                     }

                     return Status.WORKING;
                  } else if (self.tickCount - this.turnFrom > 40) {
                     Logger.warn("auto clear could not get the crosshair onto king midas's crypt");
                     return this.finish(room);
                  } else {
                     return Status.WORKING;
                  }
               }
            }
         }
      }
   }

   private Status finish(Room room) {
      boolean hit = this.hitAt >= 0;
      this.boomedIn = room.data().name();
      this.crypt = null;
      this.stand = null;
      this.startedAt = -1;
      this.turnFrom = -1;
      this.hitAt = -1;
      return hit ? Status.DONE : Status.CANNOT;
   }

   private static BlockPos standBeside(ClientLevel level, LocalPlayer self, BlockPos lid) {
      BlockPos best = null;
      double bestFar = Double.MAX_VALUE;

      for (int dx = -3; dx <= 3; dx++) {
         for (int dz = -3; dz <= 3; dz++) {
            Vec3 floor = ClearGround.floorUnder(level, new Vec3(lid.getX() + dx + 0.5, lid.getY(), lid.getZ() + dz + 0.5), 4.0);
            if (floor != null && !(floor.y > lid.getY() - 1.0) && ClearGround.fits(level, self, floor)) {
               Vec3 eye = floor.add(0.0, self.getEyeHeight(Pose.STANDING), 0.0);
               if (!(eye.distanceTo(Vec3.atCenterOf(lid)) > 3.0)) {
                  double far = self.position().distanceToSqr(floor);
                  if (far < bestFar) {
                     bestFar = far;
                     best = BlockPos.containing(floor);
                  }
               }
            }
         }
      }

      return best;
   }

   static BlockPos cryptOf(ClientLevel level, Room room, Vec3 from) {
      double x = 0.0;
      double z = 0.0;

      for (BlockPos cell : room.cells()) {
         x += cell.getX();
         z += cell.getZ();
      }

      int middleX = (int)Math.floor(x / room.cells().size());
      int middleZ = (int)Math.floor(z / room.cells().size());
      Vec3 floor = ClearGround.floorUnder(level, new Vec3(middleX + 0.5, 70.0, middleZ + 0.5), 8.0);
      if (floor == null) {
         return null;
      } else {
         int feet = (int)Math.floor(floor.y);
         List<BlockPos> tops = new ArrayList();
         MutableBlockPos at = new MutableBlockPos();

         for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
               for (int y = feet + 2; y >= feet + 1; y--) {
                  at.set(middleX + dx, y, middleZ + dz);
                  if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) {
                     tops.add(at.immutable());
                     break;
                  }
               }
            }
         }

         if (tops.isEmpty()) {
            return null;
         } else {
            BlockPos best = null;
            double bestFar = Double.MAX_VALUE;

            for (BlockPos top : tops) {
               double far = from.distanceToSqr(Vec3.atCenterOf(top));
               if (far < bestFar) {
                  bestFar = far;
                  best = top;
               }
            }

            return best;
         }
      }
   }
}
