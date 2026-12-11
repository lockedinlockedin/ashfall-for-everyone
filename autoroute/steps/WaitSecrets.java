package com.notmeower.client.autoroute.steps;

import com.notmeower.client.autoroute.api.StepContext;
import com.notmeower.client.autoroute.api.StepResult;
import com.notmeower.client.autoroute.api.WaitCondition;
import com.notmeower.client.autoroute.api.WaitStep;
import com.notmeower.client.impl.dungeon.api.SecretSignals;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashSet;
import java.util.Set;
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
public final class WaitSecrets extends WaitStep {
   private static final long LOOKBACK_MS = 4000L;
   private final WaitSecrets.Counter counter;

   public WaitSecrets(int count) {
      this(new WaitSecrets.Counter(Math.max(1, count)));
   }

   private WaitSecrets(WaitSecrets.Counter counter) {
      super(0L, counter, Long.MAX_VALUE, false, 0L);
      this.counter = counter;
   }

   public int count() {
      return this.counter.wanted;
   }

   public void offer(BlockPos pos) {
      this.counter.offer(pos);
   }

   public void offerPickup() {
      this.counter.offerPickup();
   }

   @Override
   public StepResult tick(StepContext context) {
      StepResult result = super.tick(context);
      if (result == StepResult.DONE) {
         SecretSignals.claimThrough(context.now());
      }

      return result;
   }

   @Override
   public void reset() {
      super.reset();
      this.counter.clear();
   }

   @Override
   public void abort() {
      super.abort();
      this.counter.clear();
   }

   @Override
   public String describe() {
      return this.counter.wanted == 1 ? "wait for a secret" : "wait for " + this.counter.wanted + " secrets";
   }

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
   private static final class Counter implements WaitCondition {
      private final int wanted;
      private final Set<BlockPos> blocks = new HashSet();
      private int pickups;
      private long from = -1L;

      private Counter(int wanted) {
         this.wanted = wanted;
      }

      private void clear() {
         this.blocks.clear();
         this.pickups = 0;
         this.from = -1L;
      }

      private void offer(BlockPos pos) {
         if (pos != null) {
            this.blocks.add(pos.immutable());
         }
      }

      private void offerPickup() {
         this.pickups++;
      }

      @Override
      public boolean isMet(StepContext context) {
         if (this.from < 0L) {
            this.from = Math.max(context.now() - 4000L, SecretSignals.claimedThrough() + 1L);
         }

         this.blocks.addAll(SecretSignals.clickedSince(this.from));
         this.pickups = Math.max(this.pickups, SecretSignals.pickupsSince(this.from));
         return this.blocks.size() + this.pickups >= this.wanted;
      }
   }
}
