package com.notmeower.client.etherpath.dungeon;

import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.pathfind.tasks.Doors;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult.Success;
import net.minecraft.world.InteractionResult.SwingSource;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.phys.EntityHitResult;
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
public final class DoorChannel {
   public static final double RANGE = 4.5;
   private static final int CHANNEL_TIMEOUT = 45;
   private static final int CLICK_COOLDOWN = 6;
   private static final int MAX_ATTEMPTS = 4;
   private static BlockPos target;
   private static int ticks;
   private static int cooldown;
   private static int attempts;
   private static boolean clicked;
   private static String failure;

   private DoorChannel() {
   }

   public static boolean active() {
      return target != null;
   }

   public static String failure() {
      return failure;
   }

   public static boolean open(BlockPos doorway) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel var3 = minecraft.level;
      if (!(var3 instanceof ClientLevel) || minecraft.player == null) {
         return false;
      } else if (door(var3, minecraft.player, doorway) == null) {
         failure = "no closed door at " + doorway.toShortString();
         return false;
      } else {
         target = doorway.immutable();
         ticks = 0;
         cooldown = 0;
         attempts = 0;
         clicked = false;
         failure = null;
         return true;
      }
   }

   public static void stop() {
      target = null;
      clicked = false;
   }

   public static boolean tick() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (target == null) {
         return true;
      } else {
         if (self != null) {
            ClientLevel door = minecraft.level;
            if (door instanceof ClientLevel) {
               Interaction doorx = door(door, self, target);
               if (doorx == null) {
                  stop();
                  return true;
               }

               if (cooldown > 0) {
                  cooldown--;
               }

               if (++ticks > 45) {
                  if (++attempts >= 4) {
                     Logger.warn("door channel gave up, door=" + target.toShortString() + " attempts=" + attempts);
                     failure = "the door would not open";
                     stop();
                     return true;
                  }

                  ticks = 0;
                  clicked = false;
               }

               Vec3 eye = self.getEyePosition();
               Vec3 centre = doorx.getBoundingBox().getCenter();
               if (eye.distanceTo(centre) > 4.5) {
                  failure = "too far from the door to open it";
                  stop();
                  return true;
               }

               Aim aim = Etherwarps.aimAtPoint(eye, centre);
               RotationUtils.face(self, aim.yaw(), aim.pitch());
               self.yHeadRot = self.getYRot();
               self.yBodyRot = self.getYRot();
               if (!clicked && cooldown == 0 && click(minecraft, self, doorx)) {
                  clicked = true;
                  cooldown = 6;
               }

               return false;
            }
         }

         failure = "no world";
         stop();
         return true;
      }
   }

   private static boolean click(Minecraft minecraft, LocalPlayer self, Interaction door) {
      if (minecraft.gameMode != null && !self.isHandsBusy()) {
         if (!(minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() == door)) {
            return false;
         } else if (minecraft.gameMode.interact(self, hit.getEntity(), hit, InteractionHand.MAIN_HAND) instanceof Success success) {
            if (success.swingSource() == SwingSource.CLIENT) {
               self.swing(InteractionHand.MAIN_HAND);
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static Interaction door(ClientLevel level, LocalPlayer self, BlockPos doorway) {
      BlockPos onTheFloor = new BlockPos(doorway.getX(), 69, doorway.getZ());

      for (Interaction found : Doors.closedNear(level, self, onTheFloor, 6)) {
         if (found.blockPosition().distSqr(onTheFloor) <= 36.0) {
            return found;
         }
      }

      return null;
   }

   public static boolean inReachOfClosed(ClientLevel level, LocalPlayer self, BlockPos doorway) {
      return door(level, self, doorway) != null;
   }

   public static boolean inReach(BlockPos standing, BlockPos doorway) {
      Vec3 eye = new Vec3(standing.getX() + 0.5, standing.getY() + 1 + 1.62, standing.getZ() + 0.5);
      return eye.distanceTo(new Vec3(doorway.getX() + 0.5, 70.5, doorway.getZ() + 0.5)) <= 4.5;
   }
}
