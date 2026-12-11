package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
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
public final class EasedAim {
   private static final float SPEED = 0.4F;
   private static final float MAX_TURN = 30.0F;
   private final Object claimant;
   private final float[] carry = new float[2];
   private boolean aiming;

   public EasedAim(Object claimant) {
      this.claimant = claimant;
   }

   public boolean step(Vec3 eye, Vec3 point, float fromYaw, float fromPitch) {
      return this.step(eye, point, fromYaw, fromPitch, 0.4F);
   }

   public boolean step(Vec3 eye, Vec3 point, float fromYaw, float fromPitch, float speed) {
      float[] want = RotationUtils.look(eye, point);
      float factor = Math.min(1.0F, speed * (0.85F + (float)Math.random() * 0.3F));
      float maxTurn = 30.0F * speed / 0.4F;
      float toYaw = fromYaw + RotationUtils.wrapDegrees(want[0] - fromYaw) * factor;
      float toPitch = fromPitch + (want[1] - fromPitch) * factor;
      float[] next = RotationUtils.snapStep(fromYaw, fromPitch, toYaw, toPitch, maxTurn, maxTurn * 0.6F, this.carry);
      this.aiming = SilentAim.set(next[0], next[1], this.claimant, true);
      return this.aiming;
   }

   public void release() {
      if (this.aiming) {
         SilentAim.release(this.claimant);
         this.aiming = false;
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null) {
            float shift = RotationUtils.continuous(player, player.getYRot()) - player.getYRot();
            if (shift != 0.0F) {
               player.setYRot(player.getYRot() + shift);
               player.yRotO += shift;
            }
         }
      }

      this.carry[0] = 0.0F;
      this.carry[1] = 0.0F;
   }
}
