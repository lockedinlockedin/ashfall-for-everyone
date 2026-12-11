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
public abstract class ActionStep implements Step {
   private final long cooldownMs;
   private final long timeoutMs;
   private final boolean abortOnTimeout;
   private long cooldownExpiresAt;
   private long pendingSince = -1L;

   protected ActionStep() {
      this(0L, 0L, false);
   }

   protected ActionStep(long cooldownMs, long timeoutMs, boolean abortOnTimeout) {
      this.cooldownMs = cooldownMs;
      this.timeoutMs = timeoutMs;
      this.abortOnTimeout = abortOnTimeout;
   }

   protected abstract StepResult execute(StepContext var1);

   protected long defaultTimeoutMs() {
      return Chains.defaultStepTimeoutMs;
   }

   @Override
   public StepResult tick(StepContext context) {
      long now = context.now();
      if (now < this.cooldownExpiresAt) {
         return StepResult.ON_COOLDOWN;
      } else {
         StepResult result = this.execute(context);
         if (result == StepResult.PENDING) {
            if (this.pendingSince < 0L) {
               this.pendingSince = now;
            }

            long timeout = this.timeoutMs > 0L ? this.timeoutMs : this.defaultTimeoutMs();
            if (timeout > 0L && now - this.pendingSince >= timeout) {
               String message = this.describe()
                  + " TIMED OUT after "
                  + (now - this.pendingSince)
                  + "ms"
                  + (this.abortOnTimeout ? " — ring aborted" : " — carrying on anyway");
               RouteWatch.note("TIMEOUT — " + message);
               this.pendingSince = -1L;
               if (this.abortOnTimeout) {
                  return StepResult.ABORT;
               }

               this.cooldownExpiresAt = now + this.cooldownMs;
               return StepResult.DONE;
            }
         } else if (result == StepResult.DONE) {
            this.pendingSince = -1L;
            this.cooldownExpiresAt = now + this.cooldownMs;
         }

         return result;
      }
   }

   @Override
   public void abort() {
      this.pendingSince = -1L;
      this.cooldownExpiresAt = 0L;
   }

   @Override
   public void reset() {
      this.pendingSince = -1L;
      this.cooldownExpiresAt = 0L;
   }
}
