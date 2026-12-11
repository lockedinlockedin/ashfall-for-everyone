package com.notmeower.client.autoroute.steps;

import com.notmeower.client.autoroute.api.ActionStep;
import com.notmeower.client.autoroute.api.StepContext;
import com.notmeower.client.autoroute.api.StepResult;
import com.notmeower.client.impl.utils.RotationUtils;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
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
public final class RotateAction extends ActionStep {
   private static final long COOLDOWN_MS = 200L;
   private final float yaw;
   private final float pitch;

   public RotateAction(float yaw, float pitch) {
      super(200L, 0L, false);
      this.yaw = RotationUtils.wrapDegrees(yaw);
      this.pitch = Math.max(-90.0F, Math.min(90.0F, pitch));
   }

   public float yaw() {
      return this.yaw;
   }

   public float pitch() {
      return this.pitch;
   }

   @Override
   protected StepResult execute(StepContext context) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return StepResult.ABORT;
      } else {
         RotationUtils.face(self, this.yaw, this.pitch);
         return StepResult.DONE;
      }
   }

   @Override
   public String describe() {
      return String.format(Locale.ROOT, "rotate %.1f %.1f", this.yaw, this.pitch);
   }
}
