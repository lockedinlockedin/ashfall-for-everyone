package com.notmeower.client.impl.utils;

import com.mojang.blaze3d.platform.IconSet;
import com.mojang.blaze3d.platform.Window;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.glfw.GLFWImage.Buffer;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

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
public final class WindowIcon {
   private static final int[] SIZES = new int[]{16, 24, 32, 48, 64, 128, 256};
   private static final byte[] PNG_MAGIC = new byte[]{-119, 80, 78, 71, 13, 10, 26, 10};
   private static final String DEFAULT_ICON = "/assets/ashfall/textures/ashfall-logo.png";
   private static final float DEFAULT_FILL = 0.9F;
   private static List<WindowIcon.Pixels> defaultLevels;

   private WindowIcon() {
   }

   public static boolean ready() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft != null && minecraft.getWindow() != null && minecraft.getWindow().handle() != 0L;
   }

   public static boolean supported() {
      int platform = GLFW.glfwGetPlatform();
      return platform == 393217 || platform == 393220;
   }

   public static boolean applyDefault(long handle) {
      if (handle != 0L && supported()) {
         List<WindowIcon.Pixels> levels = defaultLevels();
         if (levels != null && !levels.isEmpty()) {
            upload(handle, levels);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static synchronized List<WindowIcon.Pixels> defaultLevels() {
      if (defaultLevels != null) {
         return defaultLevels;
      } else {
         byte[] bytes;
         try {
            InputStream stream = AssetPack.open("/assets/ashfall/textures/ashfall-logo.png");

            label60: {
               List var2;
               try {
                  if (stream != null) {
                     bytes = stream.readAllBytes();
                     break label60;
                  }

                  Logger.error("the bundled window icon is missing from the jar, path=/assets/ashfall/textures/ashfall-logo.png");
                  var2 = defaultLevels = List.of();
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

               return var2;
            }

            if (stream != null) {
               stream.close();
            }
         } catch (IOException var6) {
            Logger.error("could not read the bundled window icon: " + var6);
            return defaultLevels = List.of();
         }

         WindowIcon.Pixels source = decode(bytes);
         if (source == null) {
            Logger.error("could not decode the bundled window icon");
            return defaultLevels = List.of();
         } else {
            return defaultLevels = pyramid(frame(source, 0.9F));
         }
      }
   }

   public static String apply(Path file) {
      if (file == null) {
         return "no file chosen";
      } else if (!Files.isRegularFile(file, new LinkOption[0])) {
         return "no file at " + file;
      } else {
         byte[] bytes;
         try {
            bytes = Files.readAllBytes(file);
         } catch (IOException var6) {
            Logger.warn("window icon read failed, file=" + file + " error=" + var6);
            return "couldn't open that file";
         }

         WindowIcon.Pixels source;
         try {
            source = decode(bytes);
         } catch (IllegalStateException var4) {
            return var4.getMessage();
         } catch (RuntimeException var5) {
            Logger.warn("window icon decode failed, file=" + file + " error=" + var5);
            return "not an image this client can read";
         }

         if (source == null) {
            return "not an image this client can read";
         } else if (!ready()) {
            return "the game window is not up yet";
         } else if (!supported()) {
            return "this desktop does not let an application set its own icon";
         } else {
            upload(Minecraft.getInstance().getWindow().handle(), pyramid(source));
            Logger.info("window icon set, file=" + file + ", source=" + source.width() + "x" + source.height());
            return null;
         }
      }
   }

   public static void restore() {
      Minecraft minecraft = Minecraft.getInstance();
      if (ready()) {
         Window window = minecraft.getWindow();
         if (!applyDefault(window.handle())) {
            try {
               window.setIcon(minecraft.getVanillaPackResources(), SharedConstants.getCurrentVersion().stable() ? IconSet.RELEASE : IconSet.SNAPSHOT);
            } catch (RuntimeException | IOException var3) {
               Logger.error("could not restore the vanilla window icon: " + var3);
            }
         }
      }
   }

   private static void upload(long handle, List<WindowIcon.Pixels> levels) {
      Buffer icons = GLFWImage.malloc(levels.size());
      List<ByteBuffer> held = new ArrayList(levels.size());

      try {
         for (int i = 0; i < levels.size(); i++) {
            WindowIcon.Pixels level = (WindowIcon.Pixels)levels.get(i);
            ByteBuffer pixels = MemoryUtil.memAlloc(level.rgba().length);
            pixels.put(level.rgba()).flip();
            held.add(pixels);
            ((Buffer)icons.position(i)).width(level.width()).height(level.height()).pixels(pixels);
         }

         icons.position(0);
         GLFW.glfwSetWindowIcon(handle, icons);
      } finally {
         icons.free();
         held.forEach(MemoryUtil::memFree);
      }
   }

   static WindowIcon.Pixels decode(byte[] bytes) {
      WindowIcon.Pixels ico = isIco(bytes) ? decodeIco(bytes) : null;
      if (ico != null) {
         return ico;
      } else {
         WindowIcon.Pixels stb = decodeStb(bytes);
         return stb != null ? stb : decodeImageIo(bytes);
      }
   }

   private static WindowIcon.Pixels decodeStb(byte[] bytes) {
      ByteBuffer encoded = MemoryUtil.memAlloc(bytes.length);

      try {
         encoded.put(bytes).flip();
         MemoryStack stack = MemoryStack.stackPush();

         Object var23;
         label145: {
            WindowIcon.Pixels var8;
            try {
               IntBuffer width = stack.mallocInt(1);
               IntBuffer height = stack.mallocInt(1);
               IntBuffer channels = stack.mallocInt(1);
               ByteBuffer pixels = STBImage.stbi_load_from_memory(encoded, width, height, channels, 4);
               if (pixels == null) {
                  var23 = null;
                  break label145;
               }

               try {
                  byte[] rgba = new byte[width.get(0) * height.get(0) * 4];
                  pixels.get(rgba);
                  var8 = new WindowIcon.Pixels(width.get(0), height.get(0), rgba);
               } finally {
                  STBImage.stbi_image_free(pixels);
               }
            } catch (Throwable var21) {
               if (stack != null) {
                  try {
                     stack.close();
                  } catch (Throwable var19) {
                     var21.addSuppressed(var19);
                  }
               }

               throw var21;
            }

            if (stack != null) {
               stack.close();
            }

            return var8;
         }

         if (stack != null) {
            stack.close();
         }

         return (WindowIcon.Pixels)var23;
      } finally {
         MemoryUtil.memFree(encoded);
      }
   }

   private static WindowIcon.Pixels decodeImageIo(byte[] bytes) {
      try {
         BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
         if (image == null) {
            return null;
         } else {
            int w = image.getWidth();
            int h = image.getHeight();
            byte[] rgba = new byte[w * h * 4];
            int[] argb = image.getRGB(0, 0, w, h, null, 0, w);

            for (int i = 0; i < argb.length; i++) {
               int p = argb[i];
               rgba[i * 4] = (byte)(p >> 16);
               rgba[i * 4 + 1] = (byte)(p >> 8);
               rgba[i * 4 + 2] = (byte)p;
               rgba[i * 4 + 3] = (byte)(p >> 24);
            }

            return new WindowIcon.Pixels(w, h, rgba);
         }
      } catch (RuntimeException | IOException var8) {
         return null;
      }
   }

   private static boolean isIco(byte[] b) {
      return b.length > 6 && b[0] == 0 && b[1] == 0 && (b[2] == 1 || b[2] == 2) && b[3] == 0;
   }

   private static WindowIcon.Pixels decodeIco(byte[] b) {
      int count = u16(b, 4);
      int best = -1;
      long bestArea = -1L;

      for (int i = 0; i < count; i++) {
         int entry = 6 + i * 16;
         if (entry + 16 > b.length) {
            break;
         }

         int w = b[entry] & 255;
         int h = b[entry + 1] & 255;
         long area = (long)(w == 0 ? 256 : w) * (h == 0 ? 256 : h);
         if (area > bestArea) {
            bestArea = area;
            best = entry;
         }
      }

      if (best < 0) {
         return null;
      } else {
         int size = i32(b, best + 8);
         int offset = i32(b, best + 12);
         if (offset >= 0 && size >= 0 && (long)offset + size <= b.length) {
            byte[] payload = new byte[size];
            System.arraycopy(b, offset, payload, 0, size);
            return startsWith(payload, PNG_MAGIC) ? decodeStb(payload) : decodeIcoBitmap(payload);
         } else {
            return null;
         }
      }
   }

   private static WindowIcon.Pixels decodeIcoBitmap(byte[] dib) {
      if (dib.length < 40) {
         return null;
      } else {
         int headerSize = i32(dib, 0);
         int width = i32(dib, 4);
         int height = i32(dib, 8) / 2;
         int bpp = u16(dib, 14);
         if (width > 0 && height > 0 && headerSize >= 40 && headerSize <= dib.length) {
            if (bpp != 24 && bpp != 32) {
               throw new IllegalStateException(bpp + "-bit .ico files aren't supported, save it as a PNG");
            } else {
               int colours = i32(dib, 32);
               if (colours == 0 && bpp < 16) {
                  colours = 1 << bpp;
               }

               int pixelsAt = headerSize + colours * 4;
               int stride = (width * bpp + 31) / 32 * 4;
               int maskStride = (width + 31) / 32 * 4;
               if (pixelsAt + (long)stride * height > dib.length) {
                  return null;
               } else {
                  byte[] rgba = new byte[width * height * 4];
                  int maskAt = pixelsAt + stride * height;

                  for (int y = 0; y < height; y++) {
                     int row = pixelsAt + (height - 1 - y) * stride;

                     for (int x = 0; x < width; x++) {
                        int at = row + x * (bpp / 8);
                        int out = (y * width + x) * 4;
                        rgba[out] = dib[at + 2];
                        rgba[out + 1] = dib[at + 1];
                        rgba[out + 2] = dib[at];
                        rgba[out + 3] = bpp == 32 ? dib[at + 3] : (byte)(maskBit(dib, maskAt, maskStride, height, x, y) ? 0 : 255);
                     }
                  }

                  if (bpp == 32 && allZeroAlpha(rgba) && maskAt + (long)maskStride * height <= dib.length) {
                     for (int y = 0; y < height; y++) {
                        for (int x = 0; x < width; x++) {
                           rgba[(y * width + x) * 4 + 3] = (byte)(maskBit(dib, maskAt, maskStride, height, x, y) ? 0 : 255);
                        }
                     }
                  }

                  return new WindowIcon.Pixels(width, height, rgba);
               }
            }
         } else {
            return null;
         }
      }
   }

   private static boolean maskBit(byte[] dib, int maskAt, int maskStride, int height, int x, int y) {
      int at = maskAt + (height - 1 - y) * maskStride + (x >> 3);
      return at >= 0 && at < dib.length ? (dib[at] >> 7 - (x & 7) & 1) != 0 : false;
   }

   private static boolean allZeroAlpha(byte[] rgba) {
      for (int i = 3; i < rgba.length; i += 4) {
         if (rgba[i] != 0) {
            return false;
         }
      }

      return true;
   }

   private static WindowIcon.Pixels frame(WindowIcon.Pixels source, float fill) {
      byte[] in = source.rgba();
      int minX = source.width();
      int minY = source.height();
      int maxX = -1;
      int maxY = -1;

      for (int y = 0; y < source.height(); y++) {
         for (int x = 0; x < source.width(); x++) {
            if ((in[(y * source.width() + x) * 4 + 3] & 255) > 8) {
               if (x < minX) {
                  minX = x;
               }

               if (x > maxX) {
                  maxX = x;
               }

               if (y < minY) {
                  minY = y;
               }

               if (y > maxY) {
                  maxY = y;
               }
            }
         }
      }

      if (maxX >= minX && maxY >= minY) {
         int inkWidth = maxX - minX + 1;
         int inkHeight = maxY - minY + 1;
         int side = Math.max(inkWidth, inkHeight);
         if (fill > 0.0F && fill < 1.0F) {
            side = Math.round(side / fill);
         }

         int offsetX = (side - inkWidth) / 2;
         int offsetY = (side - inkHeight) / 2;
         byte[] out = new byte[side * side * 4];

         for (int y = 0; y < inkHeight; y++) {
            System.arraycopy(in, ((minY + y) * source.width() + minX) * 4, out, ((offsetY + y) * side + offsetX) * 4, inkWidth * 4);
         }

         return new WindowIcon.Pixels(side, side, out);
      } else {
         return source;
      }
   }

   private static List<WindowIcon.Pixels> pyramid(WindowIcon.Pixels source) {
      List<WindowIcon.Pixels> levels = new ArrayList();
      int shortest = Math.min(source.width(), source.height());
      if (shortest <= SIZES[SIZES.length - 1]) {
         levels.add(source);
      }

      for (int size : SIZES) {
         if (size < shortest) {
            levels.add(resample(source, size, size));
         }
      }

      return levels;
   }

   private static WindowIcon.Pixels resample(WindowIcon.Pixels source, int width, int height) {
      byte[] in = source.rgba();
      byte[] out = new byte[width * height * 4];

      for (int y = 0; y < height; y++) {
         int y0 = y * source.height() / height;
         int y1 = Math.max(y0 + 1, (y + 1) * source.height() / height);

         for (int x = 0; x < width; x++) {
            int x0 = x * source.width() / width;
            int x1 = Math.max(x0 + 1, (x + 1) * source.width() / width);
            long r = 0L;
            long g = 0L;
            long b = 0L;
            long a = 0L;
            int n = 0;

            for (int sy = y0; sy < y1; sy++) {
               for (int sx = x0; sx < x1; sx++) {
                  int at = (sy * source.width() + sx) * 4;
                  int alpha = in[at + 3] & 255;
                  r += (long)(in[at] & 255) * alpha;
                  g += (long)(in[at + 1] & 255) * alpha;
                  b += (long)(in[at + 2] & 255) * alpha;
                  a += alpha;
                  n++;
               }
            }

            int at = (y * width + x) * 4;
            out[at] = (byte)(a == 0L ? 0L : r / a);
            out[at + 1] = (byte)(a == 0L ? 0L : g / a);
            out[at + 2] = (byte)(a == 0L ? 0L : b / a);
            out[at + 3] = (byte)(a / n);
         }
      }

      return new WindowIcon.Pixels(width, height, out);
   }

   private static int u16(byte[] b, int at) {
      return b[at] & 0xFF | (b[at + 1] & 0xFF) << 8;
   }

   private static int i32(byte[] b, int at) {
      return b[at] & 0xFF | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
   }

   private static boolean startsWith(byte[] b, byte[] magic) {
      if (b.length < magic.length) {
         return false;
      } else {
         for (int i = 0; i < magic.length; i++) {
            if (b[i] != magic[i]) {
               return false;
            }
         }

         return true;
      }
   }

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
   record Pixels(int width, int height, byte[] rgba) {
   }
}
