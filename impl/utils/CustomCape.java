package com.notmeower.client.impl.utils;

import com.mojang.blaze3d.platform.NativeImage;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset.Texture;
import net.minecraft.resources.Identifier;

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
public final class CustomCape {
   private static final int SHEET_W = 64;
   private static final int SHEET_H = 32;
   private static final int FACE_X = 1;
   private static final int FACE_Y = 1;
   private static final int FACE_W = 10;
   private static final int FACE_H = 16;
   private static final int BACK_X = 12;
   private static final int RIGHT_EDGE_X = 0;
   private static final int LEFT_EDGE_X = 11;
   private static final int TOP_EDGE_X = 1;
   private static final int BOTTOM_EDGE_X = 11;
   private static final int MAX_SCALE = 64;
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("ashfall", "custom_cape");
   private static DynamicTexture texture;
   private static final Texture ASSET = new Texture() {
      public Identifier id() {
         return CustomCape.TEXTURE;
      }

      public Identifier texturePath() {
         return CustomCape.TEXTURE;
      }
   };
   private static final int CAPE_W = 22;
   private static final int CAPE_H = 17;

   private CustomCape() {
   }

   public static Identifier texture() {
      return texture == null ? null : TEXTURE;
   }

   public static Texture asset() {
      return texture == null ? null : ASSET;
   }

   public static String load(Path file) {
      if (file != null && Files.isRegularFile(file, new LinkOption[0])) {
         BufferedImage source;
         try {
            source = ImageIO.read(file.toFile());
         } catch (Exception var8) {
            Logger.warn("custom cape read failed, file=" + file + " error=" + var8);
            return "couldn't open that file. Check it isn't in use and try again.";
         }

         if (source == null) {
            return "that isn't an image it can read, use a png or jpg";
         } else {
            BufferedImage sheet = sheet(source);
            NativeImage image = new NativeImage(sheet.getWidth(), sheet.getHeight(), false);

            for (int px = 0; px < sheet.getWidth(); px++) {
               for (int py = 0; py < sheet.getHeight(); py++) {
                  image.setPixel(px, py, sheet.getRGB(px, py));
               }
            }

            release();

            try {
               texture = new DynamicTexture(() -> "ashfall custom cape", image);
            } catch (RuntimeException var7) {
               image.close();
               throw var7;
            }

            try {
               Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
            } catch (RuntimeException var6) {
               texture.close();
               texture = null;
               throw var6;
            }

            Logger.info(
               "custom cape loaded, file="
                  + file.getFileName()
                  + ", source="
                  + source.getWidth()
                  + "x"
                  + source.getHeight()
                  + ", sheet="
                  + image.getWidth()
                  + "x"
                  + image.getHeight()
            );
            return null;
         }
      } else {
         return "no file at " + file;
      }
   }

   public static void release() {
      if (texture != null) {
         Minecraft.getInstance().getTextureManager().release(TEXTURE);
         texture.close();
         texture = null;
      }
   }

   static BufferedImage sheet(BufferedImage source) {
      BufferedImage asCape = capeTexture(source);
      if (asCape != null) {
         return asCape;
      } else {
         int scale = scaleFor(source);
         BufferedImage sheet = new BufferedImage(64 * scale, 32 * scale, 2);
         Graphics2D canvas = sheet.createGraphics();
         boolean upscaling = (long)sheet.getWidth() * sheet.getHeight() >= (long)source.getWidth() * source.getHeight();
         canvas.setRenderingHint(
            RenderingHints.KEY_INTERPOLATION, upscaling ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR
         );
         int faceW = 10 * scale;
         int faceH = 16 * scale;
         int faceX = 1 * scale;
         int faceY = 1 * scale;
         canvas.drawImage(source, faceX, faceY, faceW, faceH, null);
         canvas.dispose();
         opaque(sheet, faceX, faceY, faceW, faceH);
         wrap(sheet, scale);
         return sheet;
      }
   }

   private static void wrap(BufferedImage sheet, int scale) {
      int faceX = 1 * scale;
      int faceY = 1 * scale;
      int faceW = 10 * scale;
      int faceH = 16 * scale;

      for (int x = 0; x < faceW; x++) {
         for (int y = 0; y < faceH; y++) {
            sheet.setRGB(12 * scale + x, faceY + y, sheet.getRGB(faceX + faceW - 1 - x, faceY + y));
         }
      }

      for (int y = 0; y < faceH; y++) {
         int leading = sheet.getRGB(faceX, faceY + y);
         int trailing = sheet.getRGB(faceX + faceW - 1, faceY + y);

         for (int x = 0; x < scale; x++) {
            sheet.setRGB(0 * scale + x, faceY + y, leading);
            sheet.setRGB(11 * scale + x, faceY + y, trailing);
         }
      }

      for (int x = 0; x < faceW; x++) {
         int top = sheet.getRGB(faceX + x, faceY);
         int bottom = sheet.getRGB(faceX + x, faceY + faceH - 1);

         for (int y = 0; y < scale; y++) {
            sheet.setRGB(1 * scale + x, y, top);
            sheet.setRGB(11 * scale + x, y, bottom);
         }
      }
   }

   private static void opaque(BufferedImage sheet, int x0, int y0, int width, int height) {
      for (int x = x0; x < x0 + width; x++) {
         for (int y = y0; y < y0 + height; y++) {
            sheet.setRGB(x, y, 0xFF000000 | sheet.getRGB(x, y) & 16777215);
         }
      }
   }

   static BufferedImage capeTexture(BufferedImage source) {
      int width = source.getWidth();
      int height = source.getHeight();
      int scale;
      if (width == height * 2 && width % 64 == 0) {
         scale = width / 64;
      } else {
         if (width * 17 != height * 22 || width % 22 != 0) {
            return null;
         }

         scale = width / 22;
      }

      if (scale >= 1 && scale <= 64) {
         BufferedImage sheet = new BufferedImage(64 * scale, 32 * scale, 2);
         Graphics2D canvas = sheet.createGraphics();
         canvas.drawImage(source, 0, 0, null);
         canvas.dispose();
         opaque(sheet, 0, 0, 22 * scale, 17 * scale);
         return sheet;
      } else {
         return null;
      }
   }

   private static int scaleFor(BufferedImage source) {
      int wanted = Math.max(divideUp(source.getWidth(), 10), divideUp(source.getHeight(), 16));
      return Math.max(1, Math.min(64, wanted));
   }

   private static int divideUp(int value, int by) {
      return (value + by - 1) / by;
   }
}
