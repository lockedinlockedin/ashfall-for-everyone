package com.notmeower.client.render.text;

import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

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
public final class SystemFonts {
   private static final String[] COLOUR_EMOJI_FAMILIES = new String[]{"Noto Color Emoji", "Apple Color Emoji", "Segoe UI Emoji"};
   private static final String[] MONOCHROME_SYMBOL_FAMILIES = new String[]{
      "Segoe UI Symbol", "Noto Sans Symbols 2", "Noto Sans Symbols", "Apple Symbols", "Symbola", "DejaVu Sans"
   };
   private static final String[] TEXT_FALLBACK_FAMILIES = new String[]{
      "Segoe UI",
      "Arial",
      "Noto Sans",
      "DejaVu Sans",
      "Liberation Sans",
      "Helvetica",
      "Microsoft YaHei",
      "Malgun Gothic",
      "Yu Gothic",
      "Noto Sans CJK SC",
      "Noto Sans CJK JP",
      "Arial Unicode MS",
      "Segoe UI Symbol",
      "Noto Sans Symbols 2",
      "Symbola"
   };
   private static Map<String, String> families;
   private static List<String> files;
   private static final Map<String, Glyphs$Face> open = new LinkedHashMap();
   private static final Map<Long, Glyphs$Face> fallbacks = new HashMap();
   private static final Map<Integer, Glyphs$Face> substitutes = new HashMap();
   private static final Set<Glyphs$Face> answering = new HashSet();
   private static Glyphs$Face sweepCandidate;
   private static Glyphs$Face colourEmoji;
   private static boolean colourEmojiResolved;
   private static final int OPEN_LIMIT = 24;

   private SystemFonts() {
   }

   private static long key(int codePoint, boolean colour, Glyphs$Face primary) {
      return (long)primary.id << 40 | (colour ? 4294967296L : 0L) | codePoint;
   }

   public static Glyphs$Face faceFor(int codePoint, boolean colour, Glyphs$Face primary) {
      long id = key(codePoint, colour, primary);
      Glyphs$Face known = (Glyphs$Face)fallbacks.get(id);
      if (known != null) {
         return known;
      } else if (fallbacks.containsKey(id)) {
         return primary;
      } else {
         Glyphs$Face resolved = null;
         if (colour && !Character.isLetterOrDigit(codePoint)) {
            Glyphs$Face emoji = colourEmojiFace();
            if (emoji != null && emoji.has(codePoint)) {
               resolved = emoji;
            }
         }

         if (resolved == null && primary.has(codePoint)) {
            resolved = primary;
         }

         if (resolved == null && !privateUse(codePoint)) {
            if (substitutes.containsKey(codePoint)) {
               resolved = (Glyphs$Face)substitutes.get(codePoint);
            } else {
               resolved = substitute(codePoint);
               substitutes.put(codePoint, resolved);
            }
         }

         fallbacks.put(id, resolved);
         if (resolved != null) {
            answering.add(resolved);
         }

         return resolved == null ? primary : resolved;
      }
   }

   static boolean privateUse(int codePoint) {
      return codePoint >= 57344 && codePoint <= 63743 || codePoint >= 983040;
   }

   private static Glyphs$Face substitute(int codePoint) {
      discover();

      for (String family : MONOCHROME_SYMBOL_FAMILIES) {
         Glyphs$Face face = family(family);
         if (face != null && face.has(codePoint)) {
            return face;
         }
      }

      for (String familyx : TEXT_FALLBACK_FAMILIES) {
         Glyphs$Face face = family(familyx);
         if (face != null && !face.colour && face.has(codePoint)) {
            return face;
         }
      }

      Glyphs$Face colourFallback = null;

      try {
         for (String path : files) {
            Glyphs$Face face = openPath(path);
            if (face != null && face.has(codePoint)) {
               if (!face.colour) {
                  return face;
               }

               if (colourFallback == null) {
                  colourFallback = face;
                  sweepCandidate = face;
               }
            }
         }

         return colourFallback;
      } finally {
         sweepCandidate = null;
      }
   }

   static Glyphs$Face colourEmojiFace() {
      if (colourEmojiResolved) {
         return colourEmoji;
      } else {
         colourEmojiResolved = true;
         discover();

         for (String family : COLOUR_EMOJI_FAMILIES) {
            Glyphs$Face face = family(family);
            if (face != null) {
               colourEmoji = face;
               return face;
            }
         }

         for (Map$Entry<String, String> entry : families.entrySet()) {
            String lower = entry.getKey();
            if (lower.contains("emoji") && !lower.contains("mono")) {
               colourEmoji = openPath(entry.getValue());
               if (colourEmoji != null) {
                  return colourEmoji;
               }
            }
         }

         return null;
      }
   }

   public static String colourEmojiFamily() {
      Glyphs$Face face = colourEmojiFace();
      return face == null ? null : face.name;
   }

   private static Glyphs$Face family(String family) {
      discover();
      String path = (String)families.get(family.toLowerCase(Locale.ROOT));
      return path == null ? null : openPath(path);
   }

   private static Glyphs$Face openPath(String path) {
      Glyphs$Face face = (Glyphs$Face)open.get(path);
      if (face != null) {
         return face;
      } else if (open.containsKey(path)) {
         return null;
      } else {
         face = Glyphs.openFile(familyOf(path), path);
         if (open.size() >= 24) {
            Iterator<Map$Entry<String, Glyphs$Face>> iterator = open.entrySet().iterator();

            while (iterator.hasNext() && open.size() >= 24) {
               Map$Entry<String, Glyphs$Face> entry = (Map$Entry<String, Glyphs$Face>)iterator.next();
               Glyphs$Face candidate = entry.getValue();
               if (candidate != null && candidate != colourEmoji && candidate != sweepCandidate && !answering.contains(candidate)) {
                  Glyphs.close(candidate);
                  iterator.remove();
               }
            }
         }

         open.put(path, face);
         return face;
      }
   }

   private static String familyOf(String path) {
      for (Map$Entry<String, String> entry : families.entrySet()) {
         if (entry.getValue().equals(path)) {
            return entry.getKey();
         }
      }

      return Path.of(path).getFileName().toString();
   }

   private static synchronized void discover() {
      if (families == null) {
         long started = System.nanoTime();
         Map<String, String> found = new LinkedHashMap();
         List<String> all = new ArrayList();

         try {
            for (Path file : candidateFiles()) {
               String path = file.toString();
               Glyphs$Face face = Glyphs.openFile(file.getFileName().toString(), path);
               if (face != null) {
                  try {
                     String family = face.face.family_nameString();
                     if (family != null && !family.isEmpty()) {
                        found.putIfAbsent(family.toLowerCase(Locale.ROOT), path);
                     }

                     all.add(path);
                  } finally {
                     Glyphs.close(face);
                  }
               }
            }
         } catch (RuntimeException var13) {
            Logger.error("system font discovery failed: " + var13);
         }

         families = found;
         files = all;
         Logger.info("system fonts: " + found.size() + " families in " + all.size() + " files, " + (System.nanoTime() - started) / 1000000L + " ms");
      }
   }

   private static List<Path> candidateFiles() {
      List<Path> out = new ArrayList();
      String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
      List<Path> directories = new ArrayList();
      if (os.contains("win")) {
         String windir = System.getenv("WINDIR");
         if (windir != null) {
            directories.add(Path.of(windir, "Fonts"));
         }

         String local = System.getenv("LOCALAPPDATA");
         if (local != null) {
            directories.add(Path.of(local, "Microsoft", "Windows", "Fonts"));
         }
      } else if (os.contains("mac")) {
         directories.add(Path.of("/System/Library/Fonts"));
         directories.add(Path.of("/Library/Fonts"));
         directories.add(Path.of(System.getProperty("user.home", "."), "Library", "Fonts"));
      } else {
         List<String> listed = fontconfig();
         if (listed != null) {
            for (String path : listed) {
               out.add(Path.of(path));
            }

            return out;
         }

         String home = System.getProperty("user.home", ".");
         directories.add(Path.of("/usr/share/fonts"));
         directories.add(Path.of("/usr/local/share/fonts"));
         directories.add(Path.of(home, ".fonts"));
         directories.add(Path.of(home, ".local", "share", "fonts"));
         directories.add(Path.of("/run/current-system/sw/share/X11/fonts"));
      }

      for (Path directory : directories) {
         if (Files.isDirectory(directory, new LinkOption[0])) {
            try {
               Stream<Path> walk = Files.walk(directory, 4, new FileVisitOption[0]);

               try {
                  walk.filter(x$0 -> Files.isRegularFile(x$0, new LinkOption[0])).filter(SystemFonts::isFontFile).forEach(out::add);
               } catch (Throwable var9) {
                  if (walk != null) {
                     try {
                        walk.close();
                     } catch (Throwable var8) {
                        var9.addSuppressed(var8);
                     }
                  }

                  throw var9;
               }

               if (walk != null) {
                  walk.close();
               }
            } catch (RuntimeException | IOException var10) {
               Logger.error("could not list fonts in " + directory + ": " + var10);
            }
         }
      }

      return out;
   }

   private static boolean isFontFile(Path path) {
      String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
      return name.endsWith(".ttf") || name.endsWith(".otf") || name.endsWith(".ttc");
   }

   private static List<String> fontconfig() {
      try {
         Process process = new ProcessBuilder(new String[]{"fc-list", "--format", "%{file}\n"}).redirectErrorStream(true).start();
         process.getOutputStream().close();
         List<String> out = new ArrayList();
         Thread reader = new Thread(() -> {
            try {
               BufferedReader lines = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));

               try {
                  label50:
                  while (true) {
                     String line;
                     while (true) {
                        if ((line = lines.readLine()) == null) {
                           break label50;
                        }

                        line = line.trim();
                        if (!line.isEmpty()) {
                           try {
                              if (!isFontFile(Path.of(line))) {
                                 continue;
                              }
                              break;
                           } catch (RuntimeException var8) {
                           }
                        }
                     }

                     synchronized (out) {
                        out.add(line);
                     }
                  }
               } catch (Throwable var9) {
                  try {
                     lines.close();
                  } catch (Throwable var6x) {
                     var9.addSuppressed(var6x);
                  }

                  throw var9;
               }

               lines.close();
            } catch (IOException var10) {
            }
         }, "AshFall fc-list reader");
         reader.setDaemon(true);
         reader.start();
         if (!process.waitFor(10L, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            Logger.warn("fc-list did not answer in 10 s, walking the font directories instead");
            return null;
         } else {
            reader.join(2000L);
            synchronized (out) {
               return out.isEmpty() ? null : new ArrayList(out);
            }
         }
      } catch (RuntimeException | IOException var6) {
         return null;
      } catch (InterruptedException var7) {
         Thread.currentThread().interrupt();
         return null;
      }
   }

   public static String stats() {
      return families == null ? "system fonts not asked for" : families.size() + " system families, " + open.size() + " open";
   }
}
