package com.notmeower.client.commons;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.BiConsumer;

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
public class Logger {
   private static DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
   private static volatile BiConsumer<String, String> tap;
   private static volatile boolean releaseTrace;

   private Logger() {
   }

   public static void tap(BiConsumer<String, String> sink) {
      tap = sink;
   }

   public static BiConsumer<String, String> currentTap() {
      return tap;
   }

   public static void releaseTrace(boolean on) {
      releaseTrace = on;
   }

   private static boolean shown(String message) {
      return Dev.on() || releaseTrace || message.startsWith("blood blink");
   }

   public static void info(String message) {
      if (shown(message)) {
         System.out.println("[" + FORMAT.format(LocalDateTime.now()) + "] [INFO] > " + message);
      }

      copy("INFO", message);
   }

   public static void warn(String message) {
      if (shown(message)) {
         System.out.println("[" + FORMAT.format(LocalDateTime.now()) + "] [WARN] > " + message);
      }

      copy("WARN", message);
   }

   public static void debug(String message) {
      if (shown(message)) {
         System.out.println("[" + FORMAT.format(LocalDateTime.now()) + "] [DEBUG] > " + message);
      }

      copy("DEBUG", message);
   }

   public static void error(String message) {
      System.err.println("[" + FORMAT.format(LocalDateTime.now()) + "] [ERROR] > " + message);
      copy("ERROR", message);
   }

   private static void copy(String level, String message) {
      BiConsumer<String, String> sink = tap;
      if (sink != null) {
         try {
            sink.accept(level, message);
         } catch (LinkageError | RuntimeException var4) {
            tap = null;
            System.err.println("[" + FORMAT.format(LocalDateTime.now()) + "] [ERROR] > log tap removed after it threw: " + var4);
         }
      }
   }
}
