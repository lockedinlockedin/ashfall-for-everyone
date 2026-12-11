package com.notmeower.client.gui.ashfall;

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
public final class Motion {
   private float from;
   private float to;
   private float value;
   private float elapsed;
   private float duration;
   private Ease ease;
   int lastSeen;

   Motion(float initial) {
      this.from = this.to = this.value = initial;
      this.duration = 0.001F;
      this.ease = Ease.STANDARD;
      this.elapsed = this.duration;
   }

   public Motion to(float target, float durationMs, Ease curve) {
      this.ease = curve;
      this.duration = Math.max(0.001F, durationMs / 1000.0F);
      if (Math.abs(target - this.to) > 1.0E-4F) {
         this.from = this.value;
         this.to = target;
         this.elapsed = 0.0F;
      }

      return this;
   }

   public Motion to(float target, float durationMs) {
      return this.to(target, durationMs, Ease.STANDARD);
   }

   public void snap(float target) {
      this.from = this.to = this.value = target;
      this.elapsed = this.duration;
   }

   public float get() {
      return this.value;
   }

   public float target() {
      return this.to;
   }

   public boolean settled() {
      return this.elapsed >= this.duration;
   }

   void advance(float deltaSeconds) {
      if (this.elapsed >= this.duration) {
         this.value = this.to;
      } else {
         this.elapsed += deltaSeconds;
         float progress = this.elapsed >= this.duration ? 1.0F : this.elapsed / this.duration;
         this.value = this.from + (this.to - this.from) * this.ease.at(progress);
      }
   }
}
