package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class AimedInteract {
   private static final AimedInteract LISTENER = new AimedInteract();
   private static Object holder;

   private AimedInteract() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static BlockHitResult aim(LocalPlayer self, Vec3 eye, BlockPos target, double reach, Object owner) {
      Vec3 point = HitVectors.aimPoint(target, eye);
      if (point.distanceToSqr(eye) > 1.0E-6) {
         float[] look = RotationUtils.look(eye, point);
         if (SilentAim.set(RotationUtils.continuous(self, look[0]), look[1], owner)) {
            holder = owner;
         }
      }

      float yaw = SilentAim.active() ? SilentAim.yaw() : self.getYRot();
      float pitch = SilentAim.active() ? SilentAim.pitch() : self.getXRot();
      if (!HitVectors.rayReaches(eye, yaw, pitch, target, reach)) {
         release();
         return null;
      } else {
         BlockHitResult hit = HitVectors.hitAlong(target, eye, yaw, pitch, reach);
         if (hit == null) {
            release();
         }

         return hit;
      }
   }

   public static void release() {
      if (holder != null) {
         SilentAim.release(holder);
         holder = null;
      }
   }

   @EventHandler
   private void onTickEnd(ClientTickEvent event) {
      release();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      release();
   }
}
