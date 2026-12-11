package com.notmeower.client.autoroute.steps;

import com.notmeower.client.autoroute.api.ActionStep;
import com.notmeower.client.autoroute.api.StepContext;
import com.notmeower.client.autoroute.api.StepResult;
import com.notmeower.client.autoroute.warp.Aim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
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
public final class EtherwarpAction extends ActionStep {
   private final Aim aim;
   private final BlockPos target;
   private final BlockPos landing;
   private final boolean los;
   private WarpBurst alone;

   public EtherwarpAction(Aim aim, BlockPos target, BlockPos landing) {
      this(aim, target, landing, false);
   }

   public EtherwarpAction(Aim aim, BlockPos target, BlockPos landing, boolean los) {
      this.aim = aim;
      this.target = target;
      this.landing = landing;
      this.los = los;
   }

   public Aim aim() {
      return this.aim;
   }

   public BlockPos target() {
      return this.target;
   }

   public BlockPos landing() {
      return this.landing;
   }

   public boolean los() {
      return this.los;
   }

   @Override
   public boolean movesPlayer() {
      return true;
   }

   @Override
   protected StepResult execute(StepContext context) {
      if (this.alone == null) {
         this.alone = new WarpBurst(List.of(this.aim), List.of(this.target), List.of());
      }

      StepResult result = this.alone.tick(context);
      if (result == StepResult.DONE || result == StepResult.ABORT) {
         this.alone = null;
      }

      return result;
   }

   @Override
   public void abort() {
      super.abort();
      if (this.alone != null) {
         this.alone.abort();
         this.alone = null;
      }
   }

   @Override
   public void reset() {
      super.reset();
      if (this.alone != null) {
         this.alone.reset();
         this.alone = null;
      }
   }

   @Override
   public String describe() {
      return this.los ? "etherwarp (los)" : "etherwarp";
   }
}
