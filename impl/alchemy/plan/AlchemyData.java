package com.notmeower.client.impl.alchemy.plan;

import java.util.List;

public final class AlchemyData {
   private static final AlchemyData.Potion SPEED = new AlchemyData.Potion("Speed", new int[]{6, 9, 117, 120, 501, 17499, 17799, 86001});
   private static final AlchemyData.Potion RABBIT = new AlchemyData.Potion("Rabbit", new int[]{6, 9, 279, 285, 561, 68700});
   private static final AlchemyData.Potion HEALING = new AlchemyData.Potion("Healing", new int[]{6, 9, 66, 69, 111, 114, 399, 68499});
   private static final AlchemyData.Potion WATER_BREATHING = new AlchemyData.Potion("Water Breathing", new int[]{9, 9, 549, 555, 819, 68901});
   private static final AlchemyData.Potion STRENGTH = new AlchemyData.Potion("Strength", new int[]{6, 9, 63, 354, 900, 53355, 53649, 121701});
   private static final AlchemyData.Potion WEAKNESS = new AlchemyData.Potion("Weakness", new int[]{9, 9, 609, 615, 1500, 38700, 39000, 107100});
   private static final AlchemyData.Potion ABSORPTION = new AlchemyData.Potion("Absorption", new int[]{6, 9, 171, 174, 1500, 26001, 26301, 94500});
   private static final AlchemyData.Potion RESISTANCE = new AlchemyData.Potion("Resistance", new int[]{6, 9, 114, 120, 501, 17001, 17301, 85500});
   private static final AlchemyData.Potion MANA = new AlchemyData.Potion("Mana", new int[]{6, 9, 114, 120, 1500, 17001, 17301, 85500});
   private static final AlchemyData.Potion AGILITY = new AlchemyData.Potion("Agility", new int[]{12, 15, 285, 68499});
   private static final AlchemyData.Potion ADRENALINE = new AlchemyData.Potion("Adrenaline", new int[]{6, 9, 114, 120, 339, 14001, 14301, 82500});
   public static final List<AlchemyData.Ingredient> INGREDIENTS = List.of(
      new AlchemyData.Ingredient("ENCHANTED_SUGAR", "Enchanted Sugar", SPEED, AlchemyData.Base.AWKWARD, 300, 3),
      new AlchemyData.Ingredient("ENCHANTED_SUGAR_CANE", "Enchanted Sugar Cane", SPEED, AlchemyData.Base.AWKWARD, 15000, 5),
      new AlchemyData.Ingredient("ENCHANTED_RABBIT_FOOT", "Enchanted Rabbit Foot", RABBIT, AlchemyData.Base.AWKWARD, 600, 3),
      new AlchemyData.Ingredient("ENCHANTED_MELON", "Enchanted Melon Slice", HEALING, AlchemyData.Base.AWKWARD, 250, 3),
      new AlchemyData.Ingredient("ENCHANTED_GLISTERING_MELON", "Enchanted Glistering Melon Slice", HEALING, AlchemyData.Base.AWKWARD, 500, 5),
      new AlchemyData.Ingredient("ENCHANTED_PUFFERFISH", "Enchanted Pufferfish", WATER_BREATHING, AlchemyData.Base.AWKWARD, 600, 3),
      new AlchemyData.Ingredient("ENCHANTED_BLAZE_POWDER", "Enchanted Blaze Powder", STRENGTH, AlchemyData.Base.AWKWARD, 500, 3),
      new AlchemyData.Ingredient("ENCHANTED_BLAZE_ROD", "Enchanted Blaze Rod", STRENGTH, AlchemyData.Base.AWKWARD, 23000, 5),
      new AlchemyData.Ingredient("ENCHANTED_SPIDER_EYE", "Enchanted Spider Eye", WEAKNESS, AlchemyData.Base.WATER, 500, 3),
      new AlchemyData.Ingredient("ENCHANTED_FERMENTED_SPIDER_EYE", "Enchanted Fermented Spider Eye", WEAKNESS, AlchemyData.Base.WATER, 15000, 5),
      new AlchemyData.Ingredient("ENCHANTED_GOLD", "Enchanted Gold Ingot", ABSORPTION, AlchemyData.Base.AWKWARD, 300, 3),
      new AlchemyData.Ingredient("ENCHANTED_GOLD_BLOCK", "Enchanted Gold Block", ABSORPTION, AlchemyData.Base.AWKWARD, 15000, 5),
      new AlchemyData.Ingredient("ENCHANTED_CACTUS_GREEN", "Enchanted Cactus Green", RESISTANCE, AlchemyData.Base.AWKWARD, 250, 3),
      new AlchemyData.Ingredient("ENCHANTED_CACTUS", "Enchanted Cactus", RESISTANCE, AlchemyData.Base.AWKWARD, 500, 5),
      new AlchemyData.Ingredient("ENCHANTED_MUTTON", "Enchanted Raw Mutton", MANA, AlchemyData.Base.AWKWARD, 300, 3),
      new AlchemyData.Ingredient("ENCHANTED_COOKED_MUTTON", "Enchanted Cooked Mutton", MANA, AlchemyData.Base.AWKWARD, 15000, 5),
      new AlchemyData.Ingredient("ENCHANTED_CAKE", "Enchanted Cake", AGILITY, AlchemyData.Base.AWKWARD, 400, 1),
      new AlchemyData.Ingredient("ENCHANTED_COCOA", "Enchanted Cocoa Beans", ADRENALINE, AlchemyData.Base.AWKWARD, 300, 3),
      new AlchemyData.Ingredient("ENCHANTED_COOKIE", "Enchanted Cookie", ADRENALINE, AlchemyData.Base.AWKWARD, 12000, 5)
   );
   public static final List<AlchemyData.Upgrade> UPGRADES = List.of(
      new AlchemyData.Upgrade("GLOWSTONE_DUST", "Glowstone Dust", 1),
      new AlchemyData.Upgrade("ENCHANTED_GLOWSTONE_DUST", "Enchanted Glowstone Dust", 2),
      new AlchemyData.Upgrade("ENCHANTED_GLOWSTONE", "Enchanted Glowstone", 3)
   );
   public static final String WART = "NETHER_STALK";
   public static final double WART_NPC = 10.0;
   public static final double BOTTLE = 6.0;
   public static final int MAX_LEVEL = 50;
   static final long[] LEVEL_XP = new long[]{
      0L,
      50L,
      175L,
      375L,
      675L,
      1175L,
      1925L,
      2925L,
      4425L,
      6425L,
      9925L,
      14925L,
      22425L,
      32425L,
      47425L,
      67425L,
      97425L,
      147425L,
      222425L,
      322425L,
      522425L,
      822425L,
      1222425L,
      1722425L,
      2322425L,
      3022425L,
      3822425L,
      4722425L,
      5722425L,
      6822425L,
      8022425L,
      9322425L,
      10722425L,
      12222425L,
      13822425L,
      15522425L,
      17322425L,
      19222425L,
      21222425L,
      23322425L,
      25522425L,
      27822425L,
      30222425L,
      32722425L,
      35322425L,
      38072425L,
      40972425L,
      44072425L,
      47472425L,
      51172425L,
      55172425L
   };
   static final long[] LEVEL_COINS = new long[]{
      0L,
      100L,
      250L,
      500L,
      750L,
      1000L,
      2000L,
      3000L,
      4000L,
      5000L,
      7500L,
      10000L,
      15000L,
      20000L,
      25000L,
      30000L,
      40000L,
      50000L,
      65000L,
      80000L,
      100000L,
      125000L,
      150000L,
      175000L,
      200000L,
      225000L,
      250000L,
      275000L,
      300000L,
      325000L,
      350000L,
      375000L,
      400000L,
      425000L,
      450000L,
      475000L,
      500000L,
      550000L,
      600000L,
      650000L,
      700000L,
      750000L,
      800000L,
      850000L,
      900000L,
      1000000L,
      1000000L,
      1000000L,
      1000000L,
      1000000L,
      1000000L
   };

   private AlchemyData() {
   }

   public static long xpFor(int level) {
      return LEVEL_XP[Math.max(0, Math.min(50, level))];
   }

   public static int levelOf(long totalXp) {
      int level = 0;

      while (level < 50 && LEVEL_XP[level + 1] <= totalXp) {
         level++;
      }

      return level;
   }

   public static int levelNeeding(long needed) {
      for (int level = 0; level < 50; level++) {
         if (LEVEL_XP[level + 1] - LEVEL_XP[level] == needed) {
            return level;
         }
      }

      return -1;
   }

   public static long coinsBetween(int from, int to) {
      long coins = 0L;

      for (int level = Math.max(1, from + 1); level <= Math.min(50, to); level++) {
         coins += LEVEL_COINS[level];
      }

      return coins;
   }

   public static AlchemyData.Ingredient ingredient(String id) {
      for (AlchemyData.Ingredient ingredient : INGREDIENTS) {
         if (ingredient.id().equals(id)) {
            return ingredient;
         }
      }

      return null;
   }

   public static enum Base {
      AWKWARD,
      WATER;
   }

   public record Ingredient(String id, String name, AlchemyData.Potion potion, AlchemyData.Base base, int xp, int level) {
   }

   public record Potion(String name, int[] per3) {
      public int maxLevel() {
         return this.per3.length;
      }

      public double sellEach(int level) {
         return level >= 1 && level <= this.per3.length ? this.per3[level - 1] / 3.0 : 0.0;
      }
   }

   public record Upgrade(String id, String name, int levels) {
   }
}
