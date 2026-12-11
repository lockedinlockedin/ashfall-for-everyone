package com.notmeower.client.autoroute.ring;

import com.notmeower.client.autoroute.Stance;
import com.notmeower.client.autoroute.api.Step;
import com.notmeower.client.autoroute.steps.EtherwarpAction;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.core.BlockPos;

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
public record PlacedRing(BlockPos pos, Step action, Ring source) {
   public boolean occupied(Stance stance) {
      return stance != null && stance.matches(this.pos);
   }

   public boolean start() {
      return this.source != null && this.source.start();
   }

   public BlockPos landing() {
      return this.action instanceof EtherwarpAction warp ? warp.landing() : null;
   }

   public boolean burstable() {
      return this.action instanceof EtherwarpAction;
   }
}
