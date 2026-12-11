package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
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
public final class ProfileFolder {
   private static final Pattern UNSAFE = Pattern.compile("[^A-Za-z0-9._+\\-]");
   private static final Pattern DEVICE = Pattern.compile("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?");
   private final String fallback;
   private final Set<String> reserved;
   private final Map<String, String> owned = new LinkedHashMap();
   private Map<String, String> seen;

   public ProfileFolder(String fallback, String... reserved) {
      this.fallback = fallback;
      this.reserved = new HashSet();

      for (String name : reserved) {
         this.reserved.add(name.toLowerCase(Locale.ROOT));
      }
   }

   public void reset() {
      this.owned.clear();
      this.seen = null;
   }

   public void synced(Path directory) {
      this.seen = fingerprint(directory);
   }

   public void unsaved() {
      this.seen = null;
   }

   public boolean changedOnDisk(Path directory) {
      if (this.seen == null) {
         return false;
      } else {
         Map<String, String> now = fingerprint(directory);
         return now != null && !now.equals(this.seen);
      }
   }

   private static Map<String, String> fingerprint(Path directory) {
      Map<String, String> files = new HashMap();
      if (!Files.isDirectory(directory, new LinkOption[0])) {
         return files;
      } else {
         try {
            Stream<Path> listed = Files.list(directory);

            try {
               for (Path path : listed.toList()) {
                  String name = path.getFileName().toString();
                  if (name.toLowerCase(Locale.ROOT).endsWith(".json")) {
                     BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
                     if (attributes.isRegularFile()) {
                        files.put(name, attributes.size() + ":" + attributes.lastModifiedTime().toMillis());
                     }
                  }
               }
            } catch (Throwable var8) {
               if (listed != null) {
                  try {
                     listed.close();
                  } catch (Throwable var7) {
                     var8.addSuppressed(var7);
                  }
               }

               throw var8;
            }

            if (listed != null) {
               listed.close();
            }

            return files;
         } catch (IOException var9) {
            return null;
         }
      }
   }

   public void loaded(String profile, Path file) {
      this.owned.put(profile, stemOf(file));
   }

   public String profileOf(String stem) {
      for (Map$Entry<String, String> entry : this.owned.entrySet()) {
         if (entry.getValue().equalsIgnoreCase(stem)) {
            return entry.getKey();
         }
      }

      return null;
   }

   public Map<String, Path> assign(Path directory, Collection<String> profiles) throws IOException {
      Set<String> taken = new HashSet(this.reserved);
      Set<String> ownedStems = new HashSet();

      for (String stem : this.owned.values()) {
         ownedStems.add(stem.toLowerCase(Locale.ROOT));
      }

      if (Files.isDirectory(directory, new LinkOption[0])) {
         Stream<Path> files = Files.list(directory);

         try {
            for (Path path : files.toList()) {
               String name = path.getFileName().toString();
               if (name.toLowerCase(Locale.ROOT).endsWith(".json")) {
                  String stem = stemOf(path).toLowerCase(Locale.ROOT);
                  if (!ownedStems.contains(stem)) {
                     taken.add(stem);
                  }
               }
            }
         } catch (Throwable var12) {
            if (files != null) {
               try {
                  files.close();
               } catch (Throwable var11) {
                  var12.addSuppressed(var11);
               }
            }

            throw var12;
         }

         if (files != null) {
            files.close();
         }
      }

      Map<String, String> stems = new LinkedHashMap();

      for (String profile : profiles) {
         String stem = (String)this.owned.get(profile);
         if (stem != null && taken.add(stem.toLowerCase(Locale.ROOT))) {
            stems.put(profile, stem);
         }
      }

      for (String profilex : profiles) {
         if (!stems.containsKey(profilex)) {
            String base = this.readable(profilex);
            String stem = base;

            for (int n = 2; !taken.add(stem.toLowerCase(Locale.ROOT)); n++) {
               stem = base + "-" + n;
            }

            stems.put(profilex, stem);
         }
      }

      Map<String, Path> files = new LinkedHashMap();

      for (Map$Entry<String, String> entry : stems.entrySet()) {
         files.put(entry.getKey(), directory.resolve(entry.getValue() + ".json"));
      }

      return files;
   }

   public void prune(Path directory, Map<String, Path> written) throws IOException {
      Set<String> keep = new HashSet();

      for (Path file : written.values()) {
         keep.add(stemOf(file).toLowerCase(Locale.ROOT));
      }

      for (String stem : List.copyOf(this.owned.values())) {
         if (!keep.contains(stem.toLowerCase(Locale.ROOT))) {
            Files.deleteIfExists(directory.resolve(stem + ".json"));
         }
      }

      this.owned.clear();

      for (Map$Entry<String, Path> entry : written.entrySet()) {
         this.owned.put(entry.getKey(), stemOf(entry.getValue()));
      }
   }

   String readable(String profile) {
      String safe = UNSAFE.matcher(profile).replaceAll("_");
      if (safe.isBlank()) {
         return this.fallback;
      } else {
         return DEVICE.matcher(safe).matches() ? "_" + safe : safe;
      }
   }

   private static String stemOf(Path file) {
      String name = file.getFileName().toString();
      return name.toLowerCase(Locale.ROOT).endsWith(".json") ? name.substring(0, name.length() - 5) : name;
   }
}
