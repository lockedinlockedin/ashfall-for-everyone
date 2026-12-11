package com.notmeower.client.impl.utils;

import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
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
public final class SafeFiles {
   private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
   private static final int RENAME_TRIES = 3;
   private static final long RENAME_WAIT_MS = 15L;

   private SafeFiles() {
   }

   public static void write(Path file, String text) throws IOException {
      write(file, text.getBytes(StandardCharsets.UTF_8));
   }

   public static void write(Path file, byte[] bytes) throws IOException {
      Path directory = file.toAbsolutePath().getParent();
      Files.createDirectories(directory);
      Path temp = Files.createTempFile(directory, file.getFileName().toString() + ".", ".tmp");

      try {
         Files.write(temp, bytes, new OpenOption[0]);
         int attempt = 1;

         while (true) {
            try {
               move(temp, file);
               return;
            } catch (AccessDeniedException var9) {
               if (attempt >= 3) {
                  throw var9;
               }

               pause();
               attempt++;
            }
         }
      } finally {
         Files.deleteIfExists(temp);
      }
   }

   private static void move(Path temp, Path file) throws IOException {
      try {
         Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE);
      } catch (FileAlreadyExistsException | AtomicMoveNotSupportedException var3) {
         Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
      }
   }

   private static void pause() {
      try {
         Thread.sleep(15L);
      } catch (InterruptedException var1) {
         Thread.currentThread().interrupt();
      }
   }

   public static boolean keepAside(Path file) {
      if (!Files.exists(file, new LinkOption[0])) {
         return true;
      } else {
         try {
            byte[] bytes = Files.readAllBytes(file);
            Path directory = file.toAbsolutePath().getParent();
            String prefix = file.getFileName().toString() + ".unreadable";
            Stream<Path> siblings = Files.list(directory);

            List<Path> earlier;
            try {
               earlier = siblings.filter(path -> path.getFileName().toString().startsWith(prefix)).toList();
            } catch (Throwable var9) {
               if (siblings != null) {
                  try {
                     siblings.close();
                  } catch (Throwable var8) {
                     var9.addSuppressed(var8);
                  }
               }

               throw var9;
            }

            if (siblings != null) {
               siblings.close();
            }

            for (Path kept : earlier) {
               if (Files.size(kept) == bytes.length && Arrays.equals(Files.readAllBytes(kept), bytes)) {
                  return true;
               }
            }

            String base = prefix + "-" + LocalDateTime.now().format(STAMP);
            Path aside = directory.resolve(base);

            for (int n = 2; Files.exists(aside, new LinkOption[0]); n++) {
               aside = directory.resolve(base + "-" + n);
            }

            Files.write(aside, bytes, new OpenOption[]{StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE});
            Logger.error("kept a copy of a file that did not load in full, file=" + file + ", copy=" + aside.getFileName());
            return true;
         } catch (IOException var10) {
            Logger.error(
               "could not keep a copy of a file that did not load in full, so it will not be overwritten this session, file="
                  + file
                  + ", error="
                  + var10.getMessage()
            );
            return false;
         }
      }
   }
}
