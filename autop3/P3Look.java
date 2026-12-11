package com.notmeower.client.autop3;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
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
public final class P3Look {
   private static final float MOVED_DEGREES = 0.001F;
   private static boolean holding;
   private static float yaw;
   private static float pitch;
   private static float cameraYaw;
   private static float cameraPitch;
   private static boolean refusedSaid;

   private P3Look() {
   }

   public static boolean holding() {
      return holding;
   }

   public static void hold(LocalPlayer player, float yaw, float pitch) {
      P3Look.yaw = yaw;
      P3Look.pitch = pitch;
      cameraYaw = player.getYRot();
      cameraPitch = player.getXRot();
      holding = true;
      refusedSaid = false;
      claim(player);
   }

   public static void onTick(LocalPlayer player) {
      if (holding) {
         if (!(Math.abs(player.getYRot() - cameraYaw) > 0.001F) && !(Math.abs(player.getXRot() - cameraPitch) > 0.001F)) {
            claim(player);
         } else {
            release();
         }
      }
   }

   public static void release() {
      holding = false;
      SilentAim.release(P3Look.class);
   }

   private static void claim(LocalPlayer player) {
      if (!SilentAim.setYielding(RotationUtils.continuous(player, yaw), pitch, P3Look.class) && !refusedSaid) {
         refusedSaid = true;
         Logger.info("p3 server look waiting for the aim, holder=" + SilentAim.holder());
      }
   }
}
