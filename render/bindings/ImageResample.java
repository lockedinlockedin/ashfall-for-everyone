package com.notmeower.client.render.bindings;

import com.mojang.blaze3d.platform.NativeImage.Format;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.render.bindings.ImageResample.Held;
import com.notmeower.client.render.bindings.ImageResample.Retired;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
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
final class ImageResample {
   private static final int HELD_LIMIT = 16;
   private static final Map<Long, Held> held = new LinkedHashMap<Long, Held>(16, 0.75F, true) {
      protected boolean removeEldestEntry(Entry<Long, Held> eldest) {
         if (this.size() <= 16) {
            return false;
         } else {
            ImageResample.retired.add(new Retired((Held)eldest.getValue(), SkijaRenderer.overlayFrameCount()));
            return true;
         }
      }
   };
   private static final List<Retired> retired = new ArrayList();
   private static final Set<Long> refused = new HashSet();

   private ImageResample() {
   }

   static void paint(Image image, float srcX, float srcY, float srcW, float srcH, float radius, ByteBuffer out, int w, int h) {
      ByteBuffer pixels = image.pixels();
      if (pixels != null) {
         int iw = image.getWidth();
         int ih = image.getHeight();
         long from = MemoryUtil.memAddress(pixels);
         long to = MemoryUtil.memAddress(out);
         float sx = srcW / w;
         float sy = srcH / h;
         boolean shrinking = sx > 1.0001F || sy > 1.0001F;

         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               int r;
               int g;
               int b;
               int a;
               if (!shrinking) {
                  int px = clamp((int)(srcX + (x + 0.5F) * sx), 0, iw - 1);
                  int py = clamp((int)(srcY + (y + 0.5F) * sy), 0, ih - 1);
                  long p = from + ((long)py * iw + px) * 4L;
                  r = MemoryUtil.memGetByte(p) & 255;
                  g = MemoryUtil.memGetByte(p + 1L) & 255;
                  b = MemoryUtil.memGetByte(p + 2L) & 255;
                  a = MemoryUtil.memGetByte(p + 3L) & 255;
               } else {
                  int x0 = clamp((int)Math.floor(srcX + x * sx), 0, iw - 1);
                  int x1 = clamp((int)Math.ceil(srcX + (x + 1) * sx), x0 + 1, iw);
                  int y0 = clamp((int)Math.floor(srcY + y * sy), 0, ih - 1);
                  int y1 = clamp((int)Math.ceil(srcY + (y + 1) * sy), y0 + 1, ih);
                  long sr = 0L;
                  long sg = 0L;
                  long sb = 0L;
                  long sa = 0L;
                  int n = 0;

                  for (int yy = y0; yy < y1; yy++) {
                     for (int xx = x0; xx < x1; xx++) {
                        long p = from + ((long)yy * iw + xx) * 4L;
                        int pa = MemoryUtil.memGetByte(p + 3L) & 255;
                        sr += (MemoryUtil.memGetByte(p) & 255) * pa;
                        sg += (MemoryUtil.memGetByte(p + 1L) & 255) * pa;
                        sb += (MemoryUtil.memGetByte(p + 2L) & 255) * pa;
                        sa += pa;
                        n++;
                     }
                  }

                  if (n == 0 || sa == 0L) {
                     continue;
                  }

                  r = (int)(sr / sa);
                  g = (int)(sg / sa);
                  b = (int)(sb / sa);
                  a = (int)(sa / n);
               }

               if (radius > 0.0F) {
                  float coverage = roundedCoverage(x + 0.5F, y + 0.5F, w, h, radius);
                  a = Math.round(a * coverage);
               }

               if (a != 0) {
                  long d = to + ((long)y * w + x) * 4L;
                  MemoryUtil.memPutByte(d, (byte)(r * a / 255));
                  MemoryUtil.memPutByte(d + 1L, (byte)(g * a / 255));
                  MemoryUtil.memPutByte(d + 2L, (byte)(b * a / 255));
                  MemoryUtil.memPutByte(d + 3L, (byte)a);
               }
            }
         }
      }
   }

   private static int clamp(int value, int min, int max) {
      return value < min ? min : Math.min(value, max);
   }

   private static float roundedCoverage(float px, float py, int w, int h, float radius) {
      float r = Math.min(radius, Math.min(w, h) * 0.5F);
      float cx = w * 0.5F;
      float cy = h * 0.5F;
      float dx = Math.abs(px - cx) - (cx - r);
      float dy = Math.abs(py - cy) - (cy - r);
      float outside = (float)Math.sqrt(Math.max(dx, 0.0F) * Math.max(dx, 0.0F) + Math.max(dy, 0.0F) * Math.max(dy, 0.0F));
      float inside = Math.min(Math.max(dx, dy), 0.0F);
      float distance = outside + inside - r;
      return Math.max(0.0F, Math.min(1.0F, 0.5F - distance));
   }

   static void freeRetired() {
      if (!retired.isEmpty()) {
         long now = SkijaRenderer.overlayFrameCount();
         retired.removeIf(entry -> {
            if (now - entry.frame() < 2L) {
               return false;
            } else {
               entry.held().view().close();
               if (!entry.held().texture().isClosed()) {
                  entry.held().texture().close();
               }

               return true;
            }
         });
      }
   }

   static GpuTextureView texture(Image image) {
      if (image != null && !image.isClosed()) {
         Held have = (Held)held.get(image.identity());
         if (have != null && !have.texture().isClosed()) {
            return have.view();
         } else {
            ByteBuffer pixels = image.pixels();
            if (pixels == null) {
               return null;
            } else {
               int w = image.getWidth();
               int h = image.getHeight();

               try {
                  GpuDevice device = RenderSystem.getDevice();
                  GpuTexture texture = device.createTexture(() -> "AshFall image " + image.identity(), 5, TextureFormat.RGBA8, w, h, 1, 1);
                  ByteBuffer premultiplied = MemoryUtil.memAlloc(w * h * 4);

                  try {
                     long from = MemoryUtil.memAddress(pixels);
                     long to = MemoryUtil.memAddress(premultiplied);

                     for (int i = 0; i < w * h; i++) {
                        long p = from + i * 4L;
                        long d = to + i * 4L;
                        int a = MemoryUtil.memGetByte(p + 3L) & 255;
                        MemoryUtil.memPutByte(d, (byte)((MemoryUtil.memGetByte(p) & 255) * a / 255));
                        MemoryUtil.memPutByte(d + 1L, (byte)((MemoryUtil.memGetByte(p + 1L) & 255) * a / 255));
                        MemoryUtil.memPutByte(d + 2L, (byte)((MemoryUtil.memGetByte(p + 2L) & 255) * a / 255));
                        MemoryUtil.memPutByte(d + 3L, (byte)a);
                     }

                     CommandEncoder encoder = device.createCommandEncoder();
                     premultiplied.clear();
                     encoder.writeToTexture(texture, premultiplied, Format.RGBA, 0, 0, 0, 0, w, h);
                  } finally {
                     MemoryUtil.memFree(premultiplied);
                  }

                  GpuTextureView var23 = device.createTextureView(texture);
                  held.put(image.identity(), new Held(texture, var23));
                  return var23;
               } catch (RuntimeException var22) {
                  if (refused.add(image.identity())) {
                     Logger.error("image texture refused: " + var22 + " size=" + w + "x" + h);
                  }

                  return null;
               }
            }
         }
      } else {
         return null;
      }
   }
}
