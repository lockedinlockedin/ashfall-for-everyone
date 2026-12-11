package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult.Success;
import net.minecraft.world.InteractionResult.SwingSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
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
public abstract class HeldClickAura extends SubModule {
   private static final int RIGHT_CLICK_DELAY = 4;
   static final double TURN_MARGIN = 1.5;
   private static final float SPEED = 0.4F;
   private static final float MAX_TURN = 30.0F;
   private final String itemId;
   private final String name;
   private int cooldown;
   private boolean aiming;
   private float yawRemainder;
   private float pitchRemainder;
   private final List<Entity> locked = new ArrayList();
   private boolean held;

   HeldClickAura(String name, String itemId) {
      super(name, false);
      this.name = name;
      this.itemId = itemId;
   }

   abstract boolean isTarget(Entity var1);

   List<Entity> group(Minecraft minecraft, Entity seed) {
      return List.of(seed);
   }

   List<Entity> locked() {
      return this.locked;
   }

   boolean heldNow() {
      return this.held;
   }

   public int lockedCount() {
      return this.locked.size();
   }

   public double lockedCentreX() {
      return this.locked.stream().mapToDouble(Entity::getX).average().orElse(Double.NaN);
   }

   boolean holding(Minecraft minecraft) {
      LocalPlayer self = minecraft.player;
      return self != null && LocationUtils.isCurrentArea(Island.RIFT) && this.itemId.equals(ItemTags.skyblockId(self.getMainHandItem()));
   }

   void tick() {
      if (this.cooldown > 0) {
         this.cooldown--;
      }

      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      this.held = self != null && this.holding(minecraft);
      if (self != null && minecraft.level != null && minecraft.gameMode != null && minecraft.screen == null && !BlockInteraction.active() && this.held) {
         AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
         Vec3 eye = SilentAim.sentEye(self);
         double reach = self.entityInteractionRange();
         double turnRange = reach + 1.5;
         Entity target = this.target(minecraft, eye, turnRange);
         if (target == null) {
            this.standDown();
         } else {
            float wireYaw = sent.ashfall$lastSentYRot();
            float wirePitch = sent.ashfall$lastSentXRot();
            AABB box = target.getBoundingBox();
            Vec3 look = RotationUtils.dir(wireYaw, wirePitch);
            Optional<Vec3> hit = box.contains(eye) ? Optional.of(eye) : box.clip(eye, eye.add(look.scale(reach)));
            if (!this.turn(eye, box, wireYaw, wirePitch)) {
               this.standDown();
            } else {
               if (hit.isPresent() && this.cooldown == 0) {
                  if (minecraft.gameMode.interact(self, target, new EntityHitResult(target, (Vec3)hit.get()), InteractionHand.MAIN_HAND) instanceof Success success
                     && success.swingSource() == SwingSource.CLIENT) {
                     self.swing(InteractionHand.MAIN_HAND);
                  }

                  this.cooldown = 4;
               }
            }
         }
      } else {
         this.standDown();
      }
   }

   private Entity target(Minecraft minecraft, Vec3 eye, double range) {
      this.locked.removeIf(entity -> entity.isRemoved() || !entity.isAlive() || !this.isTarget(entity));
      Entity held = nearest(this.locked, eye, range);
      if (held != null) {
         return held;
      } else {
         this.locked.clear();
         AABB search = new AABB(eye, eye).inflate(range);
         List<Entity> around = minecraft.level.getEntities((Entity)null, search, this::isTarget);
         Entity seed = nearest(around, eye, range);
         if (seed == null) {
            return null;
         } else {
            this.locked.addAll(this.group(minecraft, seed));
            Logger.info(this.name.toLowerCase(Locale.ROOT) + ": locked on " + this.locked.size() + " entit(ies) at " + seed.blockPosition().toShortString());
            return seed;
         }
      }
   }

   static Entity nearest(List<Entity> entities, Vec3 eye, double range) {
      Entity best = null;
      double bestSq = range * range;

      for (Entity entity : entities) {
         double distanceSq = entity.getBoundingBox().distanceToSqr(eye);
         if (distanceSq < bestSq) {
            best = entity;
            bestSq = distanceSq;
         }
      }

      return best;
   }

   private boolean turn(Vec3 eye, AABB box, float fromYaw, float fromPitch) {
      float[] want = RotationUtils.look(eye, box.getCenter());
      float factor = 0.4F * (0.85F + (float)Math.random() * 0.3F);
      float yawDelta = Math.clamp(RotationUtils.wrapDegrees(want[0] - fromYaw) * factor, -30.0F, 30.0F);
      float pitchDelta = Math.clamp((want[1] - fromPitch) * factor, -18.0F, 18.0F);
      float gcd = RotationUtils.gcd();
      if (gcd > 0.0F) {
         float yawSum = yawDelta + this.yawRemainder;
         float pitchSum = pitchDelta + this.pitchRemainder;
         yawDelta = Math.round(yawSum / gcd) * gcd;
         pitchDelta = Math.round(pitchSum / gcd) * gcd;
         this.yawRemainder = yawSum - yawDelta;
         this.pitchRemainder = pitchSum - pitchDelta;
      }

      this.aiming = SilentAim.set(fromYaw + yawDelta, Math.clamp(fromPitch + pitchDelta, -90.0F, 90.0F), this, true);
      return this.aiming;
   }

   void release() {
      this.locked.clear();
   }

   private void standDown() {
      if (this.aiming) {
         SilentAim.release(this);
         this.aiming = false;
      }

      this.yawRemainder = 0.0F;
      this.pitchRemainder = 0.0F;
      this.locked.clear();
   }

   @Override
   protected void onDisable() {
      this.held = false;
      this.standDown();
      this.cooldown = 0;
   }
}
