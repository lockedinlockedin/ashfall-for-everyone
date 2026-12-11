package com.notmeower.client.render.bindings;

import com.mojang.blaze3d.platform.NativeImage;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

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
public final class Image implements AutoCloseable {
   private final int width;
   private final int height;
   private ByteBuffer pixels;
   private boolean closed;
   private final long identity;
   private static long identities;

   private Image(int width, int height, ByteBuffer pixels) {
      this.width = width;
      this.height = height;
      this.pixels = pixels;
      synchronized (Image.class) {
         this.identity = ++identities;
      }
   }

   public static Image decode(byte[] encoded) {
      if (encoded != null && encoded.length != 0) {
         ByteBuffer input = MemoryUtil.memAlloc(encoded.length);

         Object var29;
         try {
            MemoryStack stack = MemoryStack.stackPush();

            label168: {
               Image var10;
               try {
                  input.put(encoded).flip();
                  IntBuffer w = stack.mallocInt(1);
                  IntBuffer h = stack.mallocInt(1);
                  IntBuffer channels = stack.mallocInt(1);
                  ByteBuffer decoded = STBImage.stbi_load_from_memory(input, w, h, channels, 4);
                  if (decoded == null) {
                     Logger.error("[Image] could not decode image: reason=" + STBImage.stbi_failure_reason());
                     var29 = null;
                     break label168;
                  }

                  try {
                     int width = w.get(0);
                     int height = h.get(0);
                     ByteBuffer pixels = MemoryUtil.memAlloc(width * height * 4);
                     MemoryUtil.memCopy(MemoryUtil.memAddress(decoded), MemoryUtil.memAddress(pixels), (long)width * height * 4L);
                     var10 = new Image(width, height, pixels);
                  } finally {
                     STBImage.stbi_image_free(decoded);
                  }
               } catch (Throwable var25) {
                  if (stack != null) {
                     try {
                        stack.close();
                     } catch (Throwable var23) {
                        var25.addSuppressed(var23);
                     }
                  }

                  throw var25;
               }

               if (stack != null) {
                  stack.close();
               }

               return var10;
            }

            if (stack != null) {
               stack.close();
            }
         } catch (RuntimeException var26) {
            Logger.error("[Image] could not decode image: " + var26);
            return null;
         } finally {
            MemoryUtil.memFree(input);
         }

         return (Image)var29;
      } else {
         return null;
      }
   }

   public static Image fromNative(NativeImage decoded) {
      int w = decoded.getWidth();
      int h = decoded.getHeight();
      ByteBuffer pixels = MemoryUtil.memAlloc(w * h * 4);
      int[] abgr = decoded.getPixelsABGR();

      for (int i = 0; i < w * h; i++) {
         int pixel = abgr[i];
         int at = i * 4;
         pixels.put(at, (byte)(pixel & 0xFF));
         pixels.put(at + 1, (byte)(pixel >> 8 & 0xFF));
         pixels.put(at + 2, (byte)(pixel >> 16 & 0xFF));
         pixels.put(at + 3, (byte)(pixel >>> 24));
      }

      return new Image(w, h, pixels);
   }

   public static Image fromPixels(int width, int height, byte[] rgba) {
      if (width > 0 && height > 0 && rgba != null && rgba.length >= width * height * 4) {
         ByteBuffer pixels = MemoryUtil.memAlloc(width * height * 4);
         pixels.put(0, rgba, 0, width * height * 4);
         return new Image(width, height, pixels);
      } else {
         throw new IllegalArgumentException("pixels do not cover " + width + "x" + height);
      }
   }

   public int getWidth() {
      return this.width;
   }

   public int getHeight() {
      return this.height;
   }

   ByteBuffer pixels() {
      return this.pixels;
   }

   long identity() {
      return this.identity;
   }

   public boolean isClosed() {
      return this.closed;
   }

   public void close() {
      if (!this.closed) {
         this.closed = true;
         ByteBuffer held = this.pixels;
         this.pixels = null;
         if (held != null) {
            MemoryUtil.memFree(held);
         }
      }
   }

   public String toString() {
      return "Image[" + this.width + "x" + this.height + (this.closed ? ", closed" : "") + "]";
   }
}
