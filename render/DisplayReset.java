package com.notmeower.client.render;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.hand.HandPass;
import com.notmeower.client.render.hand.InventoryHudPass;
import com.notmeower.client.render.hand.InventoryPass;
import com.notmeower.client.render.hand.PanelPass;
import com.notmeower.client.render.sky.SkyPass;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class DisplayReset {
   private DisplayReset() {
   }

   public static void mainTargetRebuilt(int width, int height) {
      try {
         SecondaryCameraPass.discard();
         HandPass.onDisplayReset();
         PanelPass.onDisplayReset();
         InventoryPass.onDisplayReset();
         InventoryHudPass.onDisplayReset();
         SkyPass.onDisplayReset();
         SkijaRenderer.onDisplayReset();
      } catch (Throwable var3) {
         Logger.error("display reset at " + width + "x" + height + " failed: " + var3);
      }
   }
}
