package com.notmeower.client.impl.utils;

import java.util.function.BiConsumer;

public final class PricingLog {
   private static volatile BiConsumer<String, String> sink;

   private PricingLog() {
   }

   public static void to(BiConsumer<String, String> to) {
      sink = to;
   }

   public static void info(String message) {
      send("INFO", message);
   }

   public static void warn(String message) {
      send("WARN", message);
   }

   public static void error(String message) {
      send("ERROR", message);
   }

   private static void send(String level, String message) {
      BiConsumer<String, String> to = sink;
      if (to != null) {
         to.accept(level, message);
      } else if (level.equals("ERROR")) {
         System.err.println("[ERROR] > " + message);
      }
   }
}
