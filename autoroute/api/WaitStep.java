package com.notmeower.client.autoroute.api;

import com.notmeower.client.autoroute.Chains;
import com.notmeower.client.autoroute.route.RouteWatch;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public class WaitStep implements Step {
   private final long durationMs;
   private final WaitCondition condition;
   private final long timeoutMs;
   private final boolean abortOnTimeout;
   private final long cooldownMs;
   private long startedAt = -1L;
   private boolean skipped;
   private long cooldownExpiresAt;

   public WaitStep(long durationMs) {
      this(durationMs, null, 0L, false, 0L);
   }

   public WaitStep(long durationMs, WaitCondition condition, long timeoutMs, boolean abortOnTimeout, long cooldownMs) {
      this.durationMs = durationMs;
      this.condition = condition;
      this.timeoutMs = timeoutMs;
      this.abortOnTimeout = abortOnTimeout;
      this.cooldownMs = cooldownMs;
   }

   protected long defaultTimeoutMs() {
      return Chains.defaultStepTimeoutMs;
   }

   @Override
   public StepResult tick(StepContext context) {
      long now = context.now();
      if (now < this.cooldownExpiresAt) {
         return StepResult.ON_COOLDOWN;
      } else {
         if (this.startedAt < 0L) {
            this.startedAt = now;
         }

         long elapsed = now - this.startedAt;
         long timeout = this.timeoutMs > 0L ? this.timeoutMs : this.defaultTimeoutMs();
         if (timeout > 0L && elapsed >= timeout) {
            String message = this.describe() + " TIMED OUT after " + elapsed + "ms" + (this.abortOnTimeout ? " — ring aborted" : " — carrying on anyway");
            RouteWatch.note("TIMEOUT — " + message);
            return this.abortOnTimeout ? StepResult.ABORT : this.complete(now);
         } else {
            return !this.skipped && (this.durationMs <= 0L || elapsed < this.durationMs) && (this.condition == null || !this.condition.isMet(context))
               ? StepResult.PENDING
               : this.complete(now);
         }
      }
   }

   public void skip() {
      this.skipped = true;
   }

   public boolean waiting() {
      return this.startedAt >= 0L && !this.skipped;
   }

   private StepResult complete(long now) {
      this.cooldownExpiresAt = now + this.cooldownMs;
      return StepResult.DONE;
   }

   @Override
   public void abort() {
      this.startedAt = -1L;
      this.skipped = false;
   }

   @Override
   public void reset() {
      this.startedAt = -1L;
      this.skipped = false;
   }
}
