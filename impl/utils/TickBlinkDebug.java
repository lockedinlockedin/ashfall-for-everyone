package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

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
public final class TickBlinkDebug {
   private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
   private static final int RECENT_LIMIT = 600;
   private static final Deque<String> RECENT = new ArrayDeque();
   private static boolean enabled;
   private static BufferedWriter file;
   private static volatile long clock;

   private TickBlinkDebug() {
   }

   public static boolean on() {
      return enabled && Dev.on();
   }

   public static Path path() {
      return FabricLoader.getInstance().getGameDir().resolve("ashfall").resolve("tickblink-debug.log");
   }

   public static void setEnabled(boolean on) {
      if (!on || Dev.on()) {
         if (on != enabled) {
            enabled = on;
            if (on) {
               open();
               line("debug", "opened — " + path());
            } else {
               line("debug", "closed");
               close();
            }
         }
      }
   }

   private static void open() {
      try {
         Path target = path();
         Files.createDirectories(target.getParent());
         file = Files.newBufferedWriter(target, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
         file.write(System.lineSeparator() + "=== tick blink session " + CLOCK.format(LocalDateTime.now()) + " ===" + System.lineSeparator());
      } catch (IOException var1) {
         Logger.error("tick blink debug could not open its log: " + var1);
         file = null;
      }
   }

   private static void close() {
      if (file != null) {
         try {
            file.flush();
            file.close();
         } catch (IOException var1) {
         }

         file = null;
      }
   }

   public static void line(String category, String message) {
      String stamped = String.format(Locale.ROOT, "%s [%s] %s", CLOCK.format(LocalDateTime.now()), category, message);
      synchronized (RECENT) {
         RECENT.addLast(stamped);

         while (RECENT.size() > 600) {
            RECENT.removeFirst();
         }

         if (file != null) {
            try {
               file.write(stamped);
               file.newLine();
            } catch (IOException var6) {
               Logger.error("tick blink debug write failed, closing the log: " + var6);
               close();
            }
         }
      }
   }

   public static void flush() {
      if (file != null) {
         try {
            file.flush();
         } catch (IOException var1) {
         }
      }
   }

   public static List<String> recent(int count) {
      synchronized (RECENT) {
         return RECENT.stream().skip(Math.max(0, RECENT.size() - count)).toList();
      }
   }

   public static void clear() {
      synchronized (RECENT) {
         RECENT.clear();
      }
   }

   public static long tick() {
      return clock;
   }

   static void advance() {
      clock++;
   }

   static void resetClock() {
      clock = 0L;
   }

   public static long levelTime() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.level == null ? -1L : minecraft.level.getGameTime();
   }

   public static String vec(double x, double y, double z) {
      return String.format(Locale.ROOT, "(%.3f,%.3f,%.3f)", x, y, z);
   }

   public static String num(double value) {
      return String.format(Locale.ROOT, "%.4f", value);
   }
}
