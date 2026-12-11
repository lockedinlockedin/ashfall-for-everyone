package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
final class ControlTrial {
   private static final String DEBUG = "control";
   private static final double SKELETON_RANGE = 48.0;
   private static final double MOB_RANGE = 6.0;
   private static final double REACH = 3.0;
   private static final int MAX_EXTRAPOLATE = 6;
   private static final float STARE_FACTOR = 0.7F;
   private static final float FIGHT_FACTOR = 0.55F;
   private static final float MAX_TURN = 40.0F;
   private boolean armed;
   private int skeletonId = -1;
   private Vec3 lastSkeletonAt;
   private Vec3 sampleAt;
   private Vec3 sampleVelocity = Vec3.ZERO;
   private int sampleAge;
   private boolean aiming;
   private float sentYaw;
   private float sentPitch;
   private boolean sentValid;
   private float yawRemainder;
   private float pitchRemainder;
   private long nextHit;
   private String headSeen;
   private boolean wantValid;
   private float lastWantYaw;
   private float lastWantPitch;
   private volatile Vec3 lookAt;
   private volatile Vec3 lookAtBefore;
   private static final double PUSHED = 1.5;
   private static final double HOME = 0.35;
   private static final double STILL = 0.03;
   private static final double GROUND_DRAG = 0.546;
   private static final int PLATFORM_LIMIT = 200;
   private Vec3 middle;
   private boolean returning;
   private int lastHurtTime;
   private Input input;

   void chat(String message) {
      if (message.contains("Test of Control OBJECTIVES")) {
         this.reset();
         this.armed = true;
         Debug.log("control", "armed");
      } else if (this.armed && (message.contains("CHALLENGE COMPLETED") || message.contains("CHALLENGE FAILED"))) {
         Debug.log("control", "over: " + message.trim());
         this.reset();
      }
   }

   void tick(Minecraft minecraft, LocalPlayer self, ClientLevel level, Object owner, double leadMs) {
      this.input = null;
      if (this.armed) {
         this.steer(self, level);
         Vec3 eye = self.getEyePosition();
         AbstractSkeleton skeleton = this.skeleton(level, self);
         this.record(skeleton);
         LivingEntity mob = mob(level, self, skeleton);
         Integer sword = swordSlot(self);
         if (mob != null && sword != null) {
            this.wantValid = false;
            this.lookAt = null;
            this.fight(minecraft, self, eye, mob, sword, owner);
         } else if (skeleton == null) {
            this.wantValid = false;
            this.lookAt = null;
            this.letGo(self, owner);
            Debug.state("control", "state", "no skeleton");
         } else {
            Vec3 head = this.head(skeleton).add(this.velocity().scale(leadMs / 50.0));
            this.lookAtBefore = this.lookAt;
            this.lookAt = head;
            float[] want = RotationUtils.look(eye, head);
            float aheadYaw = 0.0F;
            float aheadPitch = 0.0F;
            if (this.wantValid) {
               aheadYaw = RotationUtils.wrapDegrees(want[0] - this.lastWantYaw);
               aheadPitch = want[1] - this.lastWantPitch;
            }

            this.lastWantYaw = want[0];
            this.lastWantPitch = want[1];
            this.wantValid = true;
            if (this.turn(self, owner, want[0] + aheadYaw, want[1] + aheadPitch, 0.7F, aheadYaw, aheadPitch)) {
               Debug.state("control", "state", "staring at " + skeleton.getId());
            }
         }
      }
   }

   private AbstractSkeleton skeleton(ClientLevel level, LocalPlayer self) {
      if (this.skeletonId >= 0 && level.getEntity(this.skeletonId) instanceof AbstractSkeleton held && held.isAlive()) {
         return held;
      } else {
         Vec3 from = this.lastSkeletonAt != null ? this.lastSkeletonAt : self.position();
         AbstractSkeleton best = null;
         double bestDistance = Double.MAX_VALUE;
         AABB around = self.getBoundingBox().inflate(48.0);

         for (AbstractSkeleton candidate : level.getEntitiesOfClass(AbstractSkeleton.class, around, Entity::isAlive)) {
            double distance = candidate.position().distanceToSqr(from);
            if (distance < bestDistance) {
               bestDistance = distance;
               best = candidate;
            }
         }

         if (best != null && best.getId() != this.skeletonId) {
            if (Debug.on("control")) {
               Debug.log("control", (this.skeletonId < 0 ? "skeleton " : "skeleton lost, now ") + best.getId() + " " + best.getType().getDescriptionId());
            }

            this.skeletonId = best.getId();
            this.sampleAt = null;
         }

         return best;
      }
   }

   private Vec3 now() {
      Vec3 at = this.sampleAt;
      return at == null ? null : at.add(this.sampleVelocity.scale(Math.min(this.sampleAge, 6)));
   }

   private Vec3 head(LivingEntity skeleton) {
      Vec3 at = this.now();
      return (at == null ? skeleton.position() : at).add(0.0, skeleton.getEyeHeight(), 0.0);
   }

   private static Vec3 served(LivingEntity skeleton) {
      InterpolationHandler interpolation = skeleton.getInterpolation();
      Vec3 at = interpolation == null ? null : interpolation.position();
      return at == null ? skeleton.position() : at;
   }

   private void record(AbstractSkeleton skeleton) {
      if (skeleton != null) {
         Vec3 at = served(skeleton);
         this.lastSkeletonAt = at;
         if (this.sampleAt == null) {
            this.sampleAt = at;
            this.sampleVelocity = Vec3.ZERO;
            this.sampleAge = 0;
         } else if (!at.equals(this.sampleAt)) {
            this.sampleVelocity = at.subtract(this.sampleAt).scale(1.0 / Math.max(1, this.sampleAge + 1));
            this.sampleAt = at;
            this.sampleAge = 0;
         } else {
            this.sampleAge++;
         }

         if (Debug.on("control")) {
            ItemStack worn = skeleton.getItemBySlot(EquipmentSlot.HEAD);
            String now = worn.isEmpty() ? "nothing" : worn.getItem().getDescriptionId();
            if (!now.equals(this.headSeen)) {
               this.headSeen = now;
               Debug.log("control", "head " + now);
            }
         }
      }
   }

   private Vec3 velocity() {
      return this.sampleVelocity;
   }

   private static LivingEntity mob(ClientLevel level, LocalPlayer self, AbstractSkeleton skeleton) {
      LivingEntity best = null;
      double bestDistance = Double.MAX_VALUE;
      AABB around = self.getBoundingBox().inflate(6.0);

      for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, around, Entity::isAlive)) {
         if (candidate instanceof Enemy && !(candidate instanceof AbstractSkeleton) && !(candidate instanceof ArmorStand) && !(candidate instanceof Player)) {
            double distance = candidate.distanceToSqr(self);
            if (distance < bestDistance) {
               bestDistance = distance;
               best = candidate;
            }
         }
      }

      return best;
   }

   private static Integer swordSlot(LocalPlayer self) {
      Inventory inventory = self.getInventory();

      for (int slot = 0; slot < 9; slot++) {
         if (inventory.getItem(slot).is(ItemTags.SWORDS)) {
            return slot;
         }
      }

      return null;
   }

   private void fight(Minecraft minecraft, LocalPlayer self, Vec3 eye, LivingEntity mob, int sword, Object owner) {
      Inventory inventory = self.getInventory();
      if (inventory.getSelectedSlot() != sword) {
         inventory.setSelectedSlot(sword);
         Debug.state("control", "state", "taking the sword");
      } else {
         AABB box = mob.getBoundingBox();
         Vec3 body = new Vec3(mob.getX(), box.minY + (box.maxY - box.minY) * 0.6, mob.getZ());
         Vec3 aim = eye.distanceTo(body) > 3.0 ? RotationUtils.closestPoint(box, eye) : body;
         boolean onTarget = this.sentValid && crosses(eye, this.sentYaw, this.sentPitch, mob);
         float[] want = RotationUtils.look(eye, aim);
         if (this.turn(self, owner, want[0], want[1], 0.55F)) {
            Debug.state("control", "state", "fighting " + mob.getType().getDescriptionId());
            long now = System.currentTimeMillis();
            if (onTarget && now >= this.nextHit) {
               minecraft.gameMode.attack(self, mob);
               self.swing(InteractionHand.MAIN_HAND);
               this.nextHit = now + 90L + (long)(Math.random() * 70.0);
            }
         }
      }
   }

   private static boolean crosses(Vec3 eye, float yaw, float pitch, LivingEntity mob) {
      AABB box = mob.getBoundingBox();
      if (box.contains(eye)) {
         return true;
      } else {
         Vec3 end = eye.add(RotationUtils.dir(yaw, pitch).scale(3.0));
         Optional<Vec3> hit = box.clip(eye, end);
         return hit.isPresent() && ((Vec3)hit.get()).distanceTo(eye) <= 3.0;
      }
   }

   private boolean turn(LocalPlayer self, Object owner, float wantYaw, float wantPitch, float share) {
      return this.turn(self, owner, wantYaw, wantPitch, share, 0.0F, 0.0F);
   }

   private boolean turn(LocalPlayer self, Object owner, float wantYaw, float wantPitch, float share, float aheadYaw, float aheadPitch) {
      float fromYaw = this.sentValid ? this.sentYaw : RotationUtils.continuous(self, self.getYRot());
      float fromPitch = this.sentValid ? this.sentPitch : self.getXRot();
      float factor = share * (0.85F + (float)Math.random() * 0.3F);
      float yawError = RotationUtils.wrapDegrees(wantYaw - fromYaw);
      float pitchError = wantPitch - fromPitch;
      float yawDelta = Math.clamp(aheadYaw + (yawError - aheadYaw) * factor, -40.0F, 40.0F);
      float pitchDelta = Math.clamp(aheadPitch + (pitchError - aheadPitch) * factor, -24.0F, 24.0F);
      float gcd = RotationUtils.gcd();
      if (gcd > 0.0F) {
         float accumulatedYaw = yawDelta + this.yawRemainder;
         float accumulatedPitch = pitchDelta + this.pitchRemainder;
         yawDelta = Math.round(accumulatedYaw / gcd) * gcd;
         pitchDelta = Math.round(accumulatedPitch / gcd) * gcd;
         this.yawRemainder = accumulatedYaw - yawDelta;
         this.pitchRemainder = accumulatedPitch - pitchDelta;
      }

      float yaw = fromYaw + yawDelta;
      float pitch = Math.clamp(fromPitch + pitchDelta, -90.0F, 90.0F);
      if (!SilentAim.set(yaw, pitch, owner)) {
         return false;
      } else {
         this.aiming = true;
         this.sentYaw = yaw;
         this.sentPitch = pitch;
         this.sentValid = true;
         return true;
      }
   }

   private void letGo(LocalPlayer self, Object owner) {
      this.sentValid = false;
      this.wantValid = false;
      this.lookAt = null;
      this.yawRemainder = 0.0F;
      this.pitchRemainder = 0.0F;
      if (this.aiming) {
         this.aiming = false;
         SilentAim.release(owner);
         if (self != null) {
            float wanted = RotationUtils.continuous(self, self.getYRot());
            float shift = wanted - self.getYRot();
            if (shift != 0.0F) {
               self.setYRot(wanted);
               self.yRotO += shift;
            }
         }
      }
   }

   void reset() {
      if (this.armed || this.aiming) {
         Debug.log("control", "reset");
      }

      this.letGo(Minecraft.getInstance().player, DojoQolModule.I);
      this.armed = false;
      this.skeletonId = -1;
      this.lastSkeletonAt = null;
      this.sampleAt = null;
      this.headSeen = null;
      this.middle = null;
      this.returning = false;
      this.lastHurtTime = 0;
      this.input = null;
      this.nextHit = 0L;
   }

   boolean armed() {
      return this.armed;
   }

   Input inputOverride() {
      return this.input;
   }

   private void steer(LocalPlayer self, ClientLevel level) {
      if (this.middle == null) {
         if (!self.onGround()) {
            return;
         }

         this.middle = platformMiddle(self, level);
         if (Debug.on("control")) {
            Debug.log("control", String.format("platform middle %.2f %.2f", this.middle.x, this.middle.z));
         }
      }

      double dx = this.middle.x - self.getX();
      double dz = this.middle.z - self.getZ();
      double distance = Math.sqrt(dx * dx + dz * dz);
      boolean hurt = self.hurtTime > 0 && this.lastHurtTime == 0;
      this.lastHurtTime = self.hurtTime;
      if (!this.returning && (hurt || distance > 1.5)) {
         this.returning = true;
         Debug.log("control", hurt ? "hit, walking back to the middle" : "pushed out, walking back to the middle");
      }

      if (this.returning) {
         Vec3 velocity = self.getDeltaMovement();
         double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
         if (distance < 0.35 && speed < 0.03) {
            this.returning = false;
            Debug.log("control", "back in the middle");
         } else {
            double towards = distance < 1.0E-6 ? 0.0 : (velocity.x * dx + velocity.z * dz) / distance;
            if (towards / 0.45399999999999996 >= distance - 0.175) {
               this.input = Input.EMPTY;
            } else {
               this.input = keysTowards(self.getYRot(), dx, dz);
            }
         }
      }
   }

   private static Input keysTowards(float yaw, double dx, double dz) {
      double rad = Math.toRadians(yaw);
      double forward = -Math.sin(rad) * dx + Math.cos(rad) * dz;
      double left = Math.cos(rad) * dx + Math.sin(rad) * dz;
      double angle = Math.atan2(left, forward);
      int octant = (int)Math.round(angle / (Math.PI / 4)) & 7;

      int f = switch (octant) {
         case 0, 1, 7 -> 1;
         default -> 0;
         case 3, 4, 5 -> -1;
      };

      int l = switch (octant) {
         case 1, 2, 3 -> 1;
         default -> 0;
         case 5, 6, 7 -> -1;
      };
      return new Input(f > 0, f < 0, l > 0, l < 0, false, false, false);
   }

   private static Vec3 platformMiddle(LocalPlayer self, ClientLevel level) {
      BlockPos start = BlockPos.containing(self.getX(), self.getY() - 0.05, self.getZ());
      Set<BlockPos> seen = new HashSet();
      ArrayDeque<BlockPos> open = new ArrayDeque();
      open.add(start);
      seen.add(start);
      double sumX = 0.0;
      double sumZ = 0.0;
      int count = 0;

      while (!open.isEmpty()) {
         BlockPos at = (BlockPos)open.poll();
         if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) {
            sumX += at.getX() + 0.5;
            sumZ += at.getZ() + 0.5;
            if (++count > 200) {
               return new Vec3(self.getX(), self.getY(), self.getZ());
            }

            for (BlockPos next : new BlockPos[]{at.north(), at.south(), at.east(), at.west()}) {
               if (seen.add(next)) {
                  open.add(next);
               }
            }
         }
      }

      return count == 0 ? self.position() : new Vec3(sumX / count, self.getY(), sumZ / count);
   }

   int skeletonId() {
      return this.armed ? this.skeletonId : -1;
   }

   Vec3 lookAt(float partialTick) {
      Vec3 now = this.lookAt;
      Vec3 before = this.lookAtBefore;
      if (this.armed && now != null) {
         return before == null ? now : before.lerp(now, partialTick);
      } else {
         return null;
      }
   }
}
