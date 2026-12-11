package com.notmeower.client.impl.utils;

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
public final class WatchCamera {
   private static final int LINGER_TICKS = 20;
   private boolean watching;
   private int idle;

   public void tick(LocalPlayer self, boolean wanted, boolean playing, boolean stopNow) {
      boolean thirdPerson = !Minecraft.getInstance().options.getCameraType().isFirstPerson();
      if (wanted && thirdPerson && playing && !stopNow) {
         this.idle = 0;
         if (!this.watching) {
            Freelook.pin(self.getYRot(), self.getXRot());
            this.watching = true;
         }
      } else if (this.watching && (stopNow || !wanted || !thirdPerson || ++this.idle > 20)) {
         this.stop();
      }
   }

   public void stop() {
      if (this.watching) {
         Freelook.unpin();
         this.watching = false;
      }
   }
}
