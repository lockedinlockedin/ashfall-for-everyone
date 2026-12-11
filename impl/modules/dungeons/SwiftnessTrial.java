package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.modules.dungeons.SwiftnessTrial.Body;
import com.notmeower.client.impl.modules.dungeons.SwiftnessTrial.Landing;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.pathfind.Pathfinder;
import com.notmeower.client.pathfind.walk.PathAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
final class SwiftnessTrial {
   private static final String DEBUG = "swiftness";
   private static final double INPUT_FRICTION = 0.98;
   private static final double AIR_ACCEL = 0.02;
   private static final double SPRINT_AIR_ACCEL = 0.025999999;
   private static final double GROUND_DRAG = 0.546;
   private static final double AIR_DRAG = 0.91;
   private static final double GRAVITY = 0.08;
   private static final double AIR_DRAG_Y = 0.98;
   private static final double SPRINT_BOOST = 0.2;
   private static final double SPRINT_SPEED = 1.3;
   private static final double STILL = 0.01;
   private static final double HALF_WIDTH = 0.3;
   private static final int MAX_AIR = 40;
   private static final int[][] KEYS = new int[][]{{0, 1}, {0, 0}, {0, -1}, {1, 0}, {-1, 0}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
   private static final double LANDS = 0.5;
   private static final double ARRIVED = 0.3;
   private static final float WALK_GATE = 45.0F;
   private static final float JUMP_GATE = 10.0F;
   private static final int LAVA_BELOW = 3;
   private static final double NEAR = 6.0;
   private static final int NEAR_Y = 1;
   private static final double TURN_GROUND = 14.0;
   private static final double TURN_AIR = 22.0;
   private final Map<BlockPos, Long> blocks = new LinkedHashMap();
   private long laid;
   private boolean driving;
   private boolean aiming;
   private Input input;
   private boolean sprintFlight;

   void blockChanged(LocalPlayer self, ClientLevel level, BlockPos pos, BlockState old, BlockState now) {
      if (empty(level, pos, now)) {
         if (this.blocks.remove(pos) != null) {
            Debug.log("swiftness", "gone " + pos.toShortString());
         }
      } else {
         int standingOn = Mth.floor(self.getY() + 1.0E-6) - 1;
         double across = Math.hypot(pos.getX() + 0.5 - self.getX(), pos.getZ() + 0.5 - self.getZ());
         if (empty(level, pos, old) && !now.is(Blocks.BARRIER) && overLava(level, pos) && !(across > 6.0) && Math.abs(pos.getY() - standingOn) <= 1) {
            BlockPos key = pos.immutable();
            this.blocks.remove(key);
            this.blocks.put(key, ++this.laid);
            if (Debug.on("swiftness")) {
               Debug.log("swiftness", "laid " + key.toShortString() + " " + now.getBlock().getDescriptionId());
            }
         }
      }
   }

   void tick(LocalPlayer self, ClientLevel level) {
      this.input = null;
      BlockPos target = this.newest();
      BlockPos under = underfoot(self, level);
      boolean grounded = self.onGround();
      boolean onTrial = under != null && overLava(level, under.below());
      this.driving = target != null && !Pathfinder.active() && !self.isInLava() && (grounded ? onTrial : this.driving);
      if (!this.driving) {
         this.stand();
         Debug.state("swiftness", "state", target == null ? "waiting for a block" : "idle, not on the trial");
      } else {
         Vec3 goal = Vec3.atBottomCenterOf(target).add(0.0, 1.0, 0.0);
         double dx = goal.x - self.getX();
         double dz = goal.z - self.getZ();
         double distance = Math.sqrt(dx * dx + dz * dz);
         if (!grounded || !target.equals(under) && !(distance < 0.3)) {
            float[] look = RotationUtils.look(self.getEyePosition(), goal);
            PathAim.setResponsiveness(grounded ? 14.0 : 22.0);
            PathAim.aim(look[0], Mth.clamp(look[1], 10.0F, 60.0F));
            this.aiming = true;
            this.input = grounded ? this.ground(self, level, goal, look[0]) : this.air(self, level, goal);
         } else {
            this.stand();
            Body body = Body.of(self);
            if (body.speed() > 0.01) {
               int[] key = body.brakeKey(level, self.getYRot());
               this.input = keys(key[0], key[1], false, false);
            }

            if (Debug.on("swiftness")) {
               Debug.state("swiftness", "state", "on the newest block " + target.toShortString());
            }
         }
      }
   }

   private Input ground(LocalPlayer self, ClientLevel level, Vec3 goal, float aimYaw) {
      float yaw = self.getYRot();
      Body body = Body.of(self);
      if (Math.abs(Mth.wrapDegrees(aimYaw - yaw)) > 45.0F) {
         if (Debug.on("swiftness")) {
            Debug.state("swiftness", "state", "turning to " + BlockPos.containing(goal).below().toShortString());
         }

         int[] key = body.brakeKey(level, yaw);
         return keys(key[0], key[1], false, false);
      } else if (body.walkway(level, goal)) {
         double left = body.distance(goal);
         double rest = body.towards(goal) / 0.45399999999999996;
         int forward = rest > left + 0.3 ? -1 : (rest >= left - 0.3 ? 0 : 1);
         if (Debug.on("swiftness")) {
            Debug.state("swiftness", "state", "walking to " + BlockPos.containing(goal).below().toShortString());
         }

         return keys(0, forward, false, false);
      } else {
         Landing walk = body.land(level, yaw, false, goal);
         Landing sprint = body.land(level, yaw, true, goal);
         Landing best = sprint.miss < walk.miss ? sprint : walk;
         if (Debug.on("swiftness")) {
            Debug.state("swiftness", "edge", String.format("walk %.2f (%+.2f) sprint %.2f (%+.2f)", walk.miss, walk.along, sprint.miss, sprint.along));
         }

         boolean aligned = Math.abs(Mth.wrapDegrees(aimYaw - yaw)) <= 10.0F;
         if (aligned && best.miss <= 0.5) {
            Body next = body.step(level, yaw, 0, 1, false, false);
            if (!next.grounded()) {
               return this.take(best, goal);
            } else {
               Landing laterWalk = next.land(level, yaw, false, goal);
               Landing laterSprint = next.land(level, yaw, true, goal);
               if (best.miss <= Math.min(laterWalk.miss, laterSprint.miss)) {
                  return this.take(best, goal);
               } else {
                  if (Debug.on("swiftness")) {
                     Debug.state("swiftness", "state", "running up to " + BlockPos.containing(goal).below().toShortString());
                  }

                  return keys(0, 1, false, false);
               }
            }
         } else {
            int forward = walk.along > 0.0 ? -1 : 1;
            if (!body.step(level, yaw, 0, forward, false, false).grounded()) {
               return this.take(best, goal);
            } else {
               if (Debug.on("swiftness")) {
                  Debug.state("swiftness", "state", (forward < 0 ? "slowing for " : "running at ") + BlockPos.containing(goal).below().toShortString());
               }

               return keys(0, forward, false, false);
            }
         }
      }
   }

   private Input take(Landing jump, Vec3 goal) {
      this.sprintFlight = jump.sprint;
      if (Debug.on("swiftness")) {
         Debug.log(
            "swiftness",
            String.format("jump %s to %s, lands %.2f off", jump.sprint ? "sprinting" : "walking", BlockPos.containing(goal).below().toShortString(), jump.miss)
         );
      }

      return keys(0, 1, true, jump.sprint);
   }

   private Input air(LocalPlayer self, ClientLevel level, Vec3 goal) {
      float yaw = self.getYRot();
      int[] chosen = KEYS[1];
      double best = Double.MAX_VALUE;

      for (int[] key : KEYS) {
         double miss = Body.of(self).fly(level, yaw, key[0], key[1], this.sprintFlight, goal);
         if (miss < best) {
            best = miss;
            chosen = key;
         }
      }

      if (Debug.on("swiftness")) {
         Debug.state("swiftness", "state", String.format("flying, lands %.2f off", best));
      }

      return keys(chosen[0], chosen[1], false, this.sprintFlight);
   }

   private static Input keys(int strafe, int forward, boolean jump, boolean sprint) {
      return new Input(forward > 0, forward < 0, strafe > 0, strafe < 0, jump, false, sprint);
   }

   private void stand() {
      this.input = this.driving ? Input.EMPTY : null;
      this.sprintFlight = false;
      if (this.aiming) {
         PathAim.clear();
         this.aiming = false;
      }
   }

   Input inputOverride() {
      return this.input;
   }

   void reset() {
      if (this.driving || this.aiming || !this.blocks.isEmpty()) {
         Debug.log("swiftness", "reset");
      }

      this.blocks.clear();
      this.driving = false;
      this.stand();
      this.input = null;
   }

   private BlockPos newest() {
      BlockPos last = null;

      for (BlockPos pos : this.blocks.keySet()) {
         last = pos;
      }

      return last;
   }

   private static BlockPos underfoot(LocalPlayer self, ClientLevel level) {
      double y = self.getY() - 0.05;
      BlockPos centre = BlockPos.containing(self.getX(), y, self.getZ());
      if (!level.getBlockState(centre).getCollisionShape(level, centre).isEmpty()) {
         return centre;
      } else {
         for (int corner = 0; corner < 4; corner++) {
            double x = self.getX() + ((corner & 1) == 0 ? -0.3 : 0.3);
            double z = self.getZ() + ((corner & 2) == 0 ? -0.3 : 0.3);
            BlockPos pos = BlockPos.containing(x, y, z);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
               return pos;
            }
         }

         return null;
      }
   }

   private static boolean empty(ClientLevel level, BlockPos pos, BlockState state) {
      return state.getCollisionShape(level, pos).isEmpty();
   }

   private static boolean overLava(ClientLevel level, BlockPos pos) {
      MutableBlockPos cursor = pos.mutable();

      for (int dy = 0; dy <= 3; dy++) {
         if (level.getFluidState(cursor).is(FluidTags.LAVA)) {
            return true;
         }

         cursor.move(0, -1, 0);
      }

      return false;
   }
}
