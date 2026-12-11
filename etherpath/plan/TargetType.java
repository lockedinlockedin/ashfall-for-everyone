package com.notmeower.client.etherpath.plan;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.EnumMap;
import java.util.Map;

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
public enum TargetType {
   LEVER(5.625, true),
   CHEST(5.625, true),
   SKULL(4.5, true),
   ITEM(3.5, false),
   BAT(6.0, true),
   FORCE(0.0, true),
   EXCLUDE(0.0, true);

   private static final Map<TargetType, Double> OVERRIDES = new EnumMap(TargetType.class);
   private final double defaultRange;
   private final boolean fromEye;

   private TargetType(double defaultRange, boolean fromEye) {
      this.defaultRange = defaultRange;
      this.fromEye = fromEye;
   }

   public double defaultRange() {
      return this.defaultRange;
   }

   public boolean fromEye() {
      return this.fromEye;
   }

   public double range() {
      Double override = (Double)OVERRIDES.get(this);
      return override != null ? override : this.defaultRange;
   }

   public static void override(TargetType type, Double range) {
      if (range == null) {
         OVERRIDES.remove(type);
      } else {
         OVERRIDES.put(type, range);
      }
   }

   public static void clearOverrides() {
      OVERRIDES.clear();
   }
}
