package com.notmeower.client.render.bindings;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;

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
public final class SkijaFont {
   private final String name;
   private final String resourcePath;
   private byte[] cachedBytes;

   public SkijaFont(String name, InputStream inputStream) throws IOException {
      this.name = name;
      this.resourcePath = null;
      InputStream stream = inputStream;

      try {
         this.cachedBytes = stream.readAllBytes();
      } catch (Throwable var7) {
         if (inputStream != null) {
            try {
               stream.close();
            } catch (Throwable var6) {
               var7.addSuppressed(var6);
            }
         }

         throw var7;
      }

      if (inputStream != null) {
         inputStream.close();
      }
   }

   public String name() {
      return this.name;
   }

   public byte[] bytes() throws IOException {
      if (this.cachedBytes == null) {
         if (this.resourcePath == null) {
            throw new FileNotFoundException(this.name);
         }

         InputStream stream = this.getClass().getResourceAsStream(this.resourcePath);

         try {
            if (stream == null) {
               throw new FileNotFoundException(this.resourcePath);
            }

            this.cachedBytes = stream.readAllBytes();
         } catch (Throwable var5) {
            if (stream != null) {
               try {
                  stream.close();
               } catch (Throwable var4) {
                  var5.addSuppressed(var4);
               }
            }

            throw var5;
         }

         if (stream != null) {
            stream.close();
         }
      }

      return this.cachedBytes;
   }

   public ByteBuffer buffer() throws IOException {
      byte[] bytes = this.bytes();
      ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());
      buffer.put(bytes);
      buffer.flip();
      return buffer;
   }

   public boolean equals(Object object) {
      if (this == object) {
         return true;
      } else {
         return object instanceof SkijaFont font ? Objects.equals(this.name, font.name) : false;
      }
   }

   public int hashCode() {
      return Objects.hash(new Object[]{this.name});
   }
}
