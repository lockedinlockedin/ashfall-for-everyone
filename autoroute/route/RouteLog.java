package com.notmeower.client.autoroute.route;

import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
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
public final class RouteLog {
   private static final String[] KEEP = new String[]{
      "autoroute",
      "route watch",
      "route trace",
      "EYE-SAMPLE",
      "etherwarp",
      "chain",
      "secret head",
      "secret pickup",
      "dungeon map",
      "server clock",
      "tick audit",
      "route store",
      "cross-room",
      "route ",
      "dungeon graph",
      "nav chain",
      "warp chain",
      "room graph"
   };
   private static final int KEEP_FILES = 10;
   private static final int MAX_LINES = 400000;
   private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
   private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
   private static final Object LOCK = new Object();
   private static BufferedWriter out;
   private static Path file;
   private static int lines;
   private static boolean broken;
   private static boolean installed;
   private static String lastSettings;

   private RouteLog() {
   }

   public static void install() {
      if (!installed) {
         installed = true;
         Logger.tap(RouteLog::tapped);
      }
   }

   public static Path file() {
      synchronized (LOCK) {
         return file;
      }
   }

   public static int lines() {
      synchronized (LOCK) {
         return lines;
      }
   }

   public static void chat(String message) {
      write("CHAT", message);
   }

   public static void section(String title) {
      write("----", title);
   }

   public static void settings(String summary) {
      if (!summary.equals(lastSettings)) {
         lastSettings = summary;
         write("SETS", summary);
      }
   }

   private static void tapped(String level, String message) {
      for (String prefix : KEEP) {
         if (message.startsWith(prefix)) {
            write(level, message);
            return;
         }
      }
   }

   private static void write(String level, String message) {
      if (Dev.on()) {
         synchronized (LOCK) {
            if (!broken && lines < 400000) {
               if (out != null || open()) {
                  try {
                     out.write(STAMP.format(LocalDateTime.now()));
                     out.write("  ");
                     out.write(String.format(Locale.ROOT, "%-5s", level));
                     out.write(" ");
                     out.write(message);
                     out.newLine();
                     out.flush();
                     lines++;
                     if (lines == 400000) {
                        out.write("---- stopped: 400000 lines. Something is logging in a loop.");
                        out.newLine();
                        out.flush();
                     }
                  } catch (IOException var5) {
                     broken = true;
                     closeQuietly();
                     Logger.error("route log: stopped writing — " + var5);
                  }
               }
            }
         }
      }
   }

   private static boolean open() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft != null && minecraft.gameDirectory != null) {
         try {
            Path logs = minecraft.gameDirectory.toPath().resolve("logs");
            Files.createDirectories(logs);
            prune(logs);
            file = logs.resolve("ashfall-route-" + FILE_STAMP.format(LocalDateTime.now()) + ".log");
            out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            out.write("AshFall route log — " + LocalDateTime.now());
            out.newLine();
            out.write("Every autoroute line, and nothing else. Hand this to whoever is debugging it.");
            out.newLine();
            out.newLine();
            out.flush();
            Logger.info("route log: writing to " + file);
            return true;
         } catch (RuntimeException | IOException var2) {
            broken = true;
            Logger.error("route log: could not open a file — " + var2);
            return false;
         }
      } else {
         broken = true;
         return false;
      }
   }

   private static void prune(Path logs) {
      try {
         Stream<Path> found = Files.list(logs);

         label57: {
            try {
               List<Path> ours = new ArrayList(found.filter(path -> path.getFileName().toString().startsWith("ashfall-route-")).toList());
               if (ours.size() < 10) {
                  break label57;
               }

               ours.sort(Comparator.comparing(path -> path.getFileName().toString()));

               for (int i = 0; i <= ours.size() - 10; i++) {
                  Files.deleteIfExists((Path)ours.get(i));
               }
            } catch (Throwable var5) {
               if (found != null) {
                  try {
                     found.close();
                  } catch (Throwable var4) {
                     var5.addSuppressed(var4);
                  }
               }

               throw var5;
            }

            if (found != null) {
               found.close();
            }

            return;
         }

         if (found != null) {
            found.close();
         }
      } catch (RuntimeException | IOException var6) {
      }
   }

   private static void closeQuietly() {
      if (out != null) {
         try {
            out.close();
         } catch (IOException var1) {
         }

         out = null;
      }
   }
}
