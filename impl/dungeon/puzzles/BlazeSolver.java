package com.notmeower.client.impl.dungeon.puzzles;

import com.notmeower.client.impl.dungeon.puzzles.BlazeSolver.Blaze;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
public final class BlazeSolver {
   public static final String DEBUG = "blazepuzzle";
   public static final String LOWER = "Lower Blaze";
   public static final String HIGHER = "Higher Blaze";
   private static final Pattern TAG = Pattern.compile("\\[Lv\\d+].*?Blaze[^\\d]*[\\d,]+/([\\d,]+)");

   private BlazeSolver() {
   }

   public static boolean isBlazeRoom(String roomName) {
      return "Lower Blaze".equals(roomName) || "Higher Blaze".equals(roomName);
   }

   public static <T> List<Blaze<T>> order(List<Blaze<T>> blazes, String roomName) {
      if (blazes != null && isBlazeRoom(roomName)) {
         List<Blaze<T>> sorted = new ArrayList(blazes);
         Comparator<Blaze<T>> byHealth = Comparator.comparingLong(Blaze::maxHealth);
         sorted.sort("Lower Blaze".equals(roomName) ? byHealth.reversed() : byHealth);
         return List.copyOf(sorted);
      } else {
         return List.of();
      }
   }

   public static long maxHealthOf(String nametag) {
      if (nametag != null && !nametag.isEmpty()) {
         Matcher matcher = TAG.matcher(nametag);
         if (!matcher.find()) {
            return -1L;
         } else {
            try {
               return Long.parseLong(matcher.group(1).replace(",", ""));
            } catch (NumberFormatException var3) {
               return -1L;
            }
         }
      } else {
         return -1L;
      }
   }

   public static boolean isBlazeTag(String nametag) {
      return maxHealthOf(nametag) > 0L;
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
   public static final class Readiness {
      public static final int BLAZES = 10;
      public static final int STABLE_READS = 3;
      private List<Long> last = List.of();
      private int stable;

      public boolean offer(List<Long> healthsInOrder) {
         if (healthsInOrder != null && healthsInOrder.size() >= 10 && new HashSet(healthsInOrder).size() >= 10) {
            if (healthsInOrder.equals(this.last)) {
               this.stable++;
            } else {
               this.last = List.copyOf(healthsInOrder);
               this.stable = 1;
            }

            return this.stable >= 3;
         } else {
            this.reset();
            return false;
         }
      }

      public int stableReads() {
         return this.stable;
      }

      public void reset() {
         this.last = List.of();
         this.stable = 0;
      }
   }
}
