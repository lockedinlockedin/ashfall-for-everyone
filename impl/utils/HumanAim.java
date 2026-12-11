package com.notmeower.client.impl.utils;

import com.notmeower.client.pathfind.walk.PathAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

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
public final class HumanAim {
   private static boolean armed;
   private static float targetYaw;
   private static float targetPitch;

   private HumanAim() {
   }

   public static void to(float yaw, float pitch) {
      targetYaw = RotationUtils.wrapDegrees(yaw);
      targetPitch = Math.max(-90.0F, Math.min(90.0F, pitch));
      armed = true;
      PathAim.aim(targetYaw, targetPitch);
   }

   public static float error() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self != null && armed ? RotationUtils.angleBetween(self.getYRot(), self.getXRot(), targetYaw, targetPitch) : 0.0F;
   }

   public static void release() {
      armed = false;
      PathAim.clear();
   }
}
