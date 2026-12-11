package com.notmeower.client.api.settings;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import java.util.function.DoubleSupplier;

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
public class NumberSetting extends Setting<Double> {
   private double min;
   private double max;
   private double step;
   private String unit;
   private DoubleSupplier ceiling;

   public NumberSetting(String name, double value, double min, double max, double step) {
      this(name, value, min, max, step, "");
   }

   public NumberSetting(String name, double value, double min, double max, double step, String unit) {
      super(name, value);
      this.min = min;
      this.max = max;
      this.step = step <= 0.0 ? 1.0 : step;
      this.unit = unit == null ? "" : unit;
   }

   public NumberSetting maxWhen(DoubleSupplier supplier) {
      this.ceiling = supplier;
      return this;
   }

   public void setValue(Double value) {
      super.setValue(Math.max(this.min, Math.min(this.max(), value)));
   }

   public double get() {
      return Math.min(this.getValue(), this.max());
   }

   public void set(double v) {
      double clamped = Math.max(this.min, Math.min(this.max(), v));
      this.setValue(Math.round(clamped / this.step) * this.step);
   }

   public void setSilently(double v) {
      this.setValueSilently(Math.max(this.min, Math.min(this.max(), v)));
   }

   public void setFraction(double f) {
      this.set(this.min + Math.max(0.0, Math.min(1.0, f)) * (this.max() - this.min));
   }

   public void setFractionSilently(double f) {
      double wanted = this.min + Math.max(0.0, Math.min(1.0, f)) * (this.max() - this.min);
      double clamped = Math.max(this.min, Math.min(this.max(), wanted));
      this.setValueSilently(Math.round(clamped / this.step) * this.step);
   }

   public double fraction() {
      return this.max() - this.min == 0.0 ? 0.0 : (this.get() - this.min) / (this.max() - this.min);
   }

   public String display() {
      if (this.step >= 1.0) {
         return Math.round(this.get()) + this.unit;
      } else {
         int decimals = Math.max(1, (int)Math.ceil(-Math.log10(this.step) - 1.0E-9));
         return String.format(Locale.ROOT, "%." + decimals + "f", this.get()) + this.unit;
      }
   }

   public double min() {
      return this.min;
   }

   public double max() {
      return this.ceiling != null ? this.ceiling.getAsDouble() : this.max;
   }

   public String unit() {
      return this.unit;
   }

   public double getMin() {
      return this.min;
   }

   public double getMax() {
      return this.max();
   }

   public double getStep() {
      return this.step;
   }

   public String getUnit() {
      return this.unit;
   }
}
