package com.notmeower.client.impl.utils;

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
public final class Scratch {
   private Scratch() {
   }

   public static ThreadLocal<float[]> floats(final int length) {
      return new ThreadLocal<float[]>() {
         protected float[] initialValue() {
            return new float[length];
         }
      };
   }

   public static ThreadLocal<float[][]> floats(final int rows, final int length) {
      return new ThreadLocal<float[][]>() {
         protected float[][] initialValue() {
            return new float[rows][length];
         }
      };
   }

   public static ThreadLocal<int[]> ints(final int length) {
      return new ThreadLocal<int[]>() {
         protected int[] initialValue() {
            return new int[length];
         }
      };
   }
}
