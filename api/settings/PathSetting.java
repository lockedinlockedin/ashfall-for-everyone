package com.notmeower.client.api.settings;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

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
public class PathSetting extends StringSetting {
   private final String[] extensions;
   private final String kind;

   public PathSetting(String name, String value, String kind, String... extensions) {
      super(name, value);
      this.kind = kind;
      this.extensions = extensions;
   }

   public String kind() {
      return this.kind;
   }

   public String[] extensions() {
      return (String[])this.extensions.clone();
   }

   public String[] filters() {
      String[] patterns = new String[this.extensions.length];

      for (int i = 0; i < this.extensions.length; i++) {
         patterns[i] = "*." + this.extensions[i];
      }

      return patterns;
   }

   public Path path() {
      String raw = this.get().trim();
      if (raw.isEmpty()) {
         return null;
      } else {
         try {
            return Path.of(raw);
         } catch (InvalidPathException var3) {
            return null;
         }
      }
   }

   public boolean isSet() {
      return !this.get().trim().isEmpty();
   }

   public boolean exists() {
      Path path = this.path();
      return path != null && Files.isRegularFile(path, new LinkOption[0]);
   }

   public String fileName() {
      Path path = this.path();
      if (path == null) {
         return "";
      } else {
         Path name = path.getFileName();
         return name == null ? this.get().trim() : name.toString();
      }
   }

   public String extension() {
      String file = this.fileName();
      int dot = file.lastIndexOf(46);
      return dot >= 0 && dot != file.length() - 1 ? file.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
   }

   @Override
   public void insert(String text) {
      super.insert(unwrap(text));
   }

   public static String unwrap(String raw) {
      if (raw == null) {
         return null;
      } else {
         String text = raw.strip();
         if (text.length() >= 2) {
            char first = text.charAt(0);
            char last = text.charAt(text.length() - 1);
            if (first == '"' && last == '"' || first == '\'' && last == '\'') {
               text = text.substring(1, text.length() - 1).strip();
            }
         }

         if (text.regionMatches(true, 0, "file:", 0, 5)) {
            try {
               return Paths.get(URI.create(text)).toString();
            } catch (RuntimeException var4) {
               return text;
            }
         } else {
            return text;
         }
      }
   }
}
