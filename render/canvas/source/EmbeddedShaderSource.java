package com.notmeower.client.render.canvas.source;

import com.mojang.blaze3d.preprocessor.GlslPreprocessor;
import com.mojang.blaze3d.shaders.ShaderSource;
import com.mojang.blaze3d.shaders.ShaderType;
import com.notmeower.client.render.canvas.Canvas2D;
import dev.mdma.qprotect.annotations.Exclude;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public class EmbeddedShaderSource implements ShaderSource {
   public static final EmbeddedShaderSource JAR = new EmbeddedShaderSource();

   @Exclude
   public @Nullable String get(final Identifier id, ShaderType type) {
      String path = "shaders/" + id.getPath() + (type == ShaderType.VERTEX ? ".vsh" : ".fsh");
      String text = read(id.getNamespace(), path);
      if (text == null) {
         return null;
      } else {
         final String directory = path.substring(0, path.lastIndexOf(47) + 1);
         final Set<String> imported = new HashSet();
         GlslPreprocessor preprocessor = new GlslPreprocessor() {
            {
               Objects.requireNonNull(EmbeddedShaderSource.this);
            }

            public @Nullable String applyImport(boolean relative, String name) {
               String namespace;
               String file;
               if (relative) {
                  namespace = id.getNamespace();
                  file = directory + name;
               } else {
                  Identifier include = Identifier.parse(name);
                  namespace = include.getNamespace();
                  file = "shaders/include/" + include.getPath();
               }

               if (!imported.add(namespace + ":" + file)) {
                  return null;
               } else {
                  String body = EmbeddedShaderSource.read(namespace, file);
                  return body != null ? body : "#error Missing GLSL import: " + name + "\n";
               }
            }
         };
         return String.join("", preprocessor.process(text));
      }
   }

   private static @Nullable String read(String namespace, String path) {
      try {
         InputStream in = Canvas2D.class.getClassLoader().getResourceAsStream("assets/" + namespace + "/" + path);

         String var3;
         try {
            var3 = in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
         } catch (Throwable var6) {
            if (in != null) {
               try {
                  in.close();
               } catch (Throwable var5) {
                  var6.addSuppressed(var5);
               }
            }

            throw var6;
         }

         if (in != null) {
            in.close();
         }

         return var3;
      } catch (IOException var7) {
         return null;
      }
   }
}
