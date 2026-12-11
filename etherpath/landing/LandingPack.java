package com.notmeower.client.etherpath.landing;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.landing.LandingCatalog.Header;
import com.notmeower.client.etherpath.landing.LandingPack.Opened;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.regex.Pattern;
import java.util.stream.Stream;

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
public final class LandingPack {
   public static final String SUFFIX = ".bin";
   public static final String NAME = id("landings") + ".bin";
   private static final String LOADER_FOLDER = "tinfoil";
   private static final String DEPENDENCIES = "dependencies";
   private static volatile Path override;
   private static Opened opened;

   private LandingPack() {
   }

   public static Path directory() {
      Path chosen = override;
      return chosen != null ? chosen : Path.of(System.getProperty("user.home", ".")).resolve("tinfoil").resolve("dependencies");
   }

   public static void useDirectory(Path directory) {
      override = directory;
      synchronized (LandingPack.class) {
         close();
      }
   }

   public static Path file() {
      return saved(NAME);
   }

   public static Path saved(String name) {
      Path directory = directory();
      if (!Files.isDirectory(directory, new LinkOption[0])) {
         return null;
      } else {
         Pattern saved = Pattern.compile(Pattern.quote(name) + "(-[0-9a-f]{12})?");

         try {
            Stream<Path> files = Files.list(directory);

            Path var4;
            try {
               var4 = (Path)files.filter(file -> saved.matcher(file.getFileName().toString()).matches())
                  .filter(x$0 -> Files.isRegularFile(x$0, new LinkOption[0]))
                  .max(Comparator.comparing(LandingPack::modified))
                  .orElse(null);
            } catch (Throwable var7) {
               if (files != null) {
                  try {
                     files.close();
                  } catch (Throwable var6) {
                     var7.addSuppressed(var6);
                  }
               }

               throw var7;
            }

            if (files != null) {
               files.close();
            }

            return var4;
         } catch (IOException var8) {
            Logger.error("loader dependency: could not list " + directory + ": " + var8.getMessage());
            return null;
         }
      }
   }

   private static FileTime modified(Path file) {
      try {
         return Files.getLastModifiedTime(file);
      } catch (IOException var2) {
         return FileTime.fromMillis(0L);
      }
   }

   public static Path fileFor(String roomName) {
      FileSystem zip = zip();
      return zip == null ? null : zip.getPath("/" + id(roomName));
   }

   private static synchronized FileSystem zip() {
      Path file = file();
      if (file == null) {
         close();
         return null;
      } else {
         long size;
         FileTime modified;
         try {
            size = Files.size(file);
            modified = Files.getLastModifiedTime(file);
         } catch (IOException var7) {
            close();
            return null;
         }

         Opened have = opened;
         if (have == null || !have.file.equals(file) || have.size != size || !have.modified.equals(modified) || have.zip != null && !have.zip.isOpen()) {
            close();

            try {
               FileSystem zip = FileSystems.newFileSystem(file);
               opened = new Opened(file, size, modified, zip);
               return zip;
            } catch (RuntimeException | IOException var6) {
               Logger.error("landings pack: " + file + " is not a pack: " + var6);
               opened = new Opened(file, size, modified, null);
               return null;
            }
         } else {
            return have.zip;
         }
      }
   }

   private static void close() {
      Opened have = opened;
      opened = null;
      if (have != null && have.zip != null) {
         try {
            have.zip.close();
         } catch (IOException var2) {
         }
      }
   }

   public static String id(String roomName) {
      try {
         byte[] digest = MessageDigest.getInstance("SHA-256").digest(LandingCatalog.slug(roomName).getBytes(StandardCharsets.UTF_8));
         return HexFormat.of().formatHex(digest, 0, 8);
      } catch (NoSuchAlgorithmException var2) {
         throw new IllegalStateException("no SHA-256 on this JVM", var2);
      }
   }

   public static String status() {
      Path file = file();
      if (file == null) {
         return "not fetched";
      } else {
         FileSystem zip = zip();
         if (zip == null) {
            return "unreadable: " + file.getFileName();
         } else {
            int rooms = 0;
            int other = 0;

            try {
               Stream<Path> entries = Files.list(zip.getPath("/"));

               try {
                  for (Path entry : entries.toList()) {
                     Header header = LandingCatalog.header(entry);
                     if (header != null && header.current()) {
                        rooms++;
                     } else {
                        other++;
                     }
                  }
               } catch (Throwable var9) {
                  if (entries != null) {
                     try {
                        entries.close();
                     } catch (Throwable var8) {
                        var9.addSuppressed(var8);
                     }
                  }

                  throw var9;
               }

               if (entries != null) {
                  entries.close();
               }
            } catch (IOException var10) {
               Logger.warn("landings pack: could not list " + file + ": " + var10.getMessage());
               return "unreadable: " + file.getFileName();
            }

            return rooms == 0 && other == 0
               ? "empty: " + file.getFileName()
               : rooms
                  + " room(s) in "
                  + file.getFileName()
                  + (other == 0 ? "" : ", " + other + " entr" + (other == 1 ? "y" : "ies") + " that are not current rooms");
         }
      }
   }
}
