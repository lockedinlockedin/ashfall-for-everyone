package com.notmeower.client.render.ui.menu;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.AssetPack;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.InputStream;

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
public final class MenuText {
   private static SkijaFont face;

   private MenuText() {
   }

   public static SkijaFont face() {
      if (face != null) {
         return face;
      } else {
         String path = "assets/ashfall/font/roboto-medium.ttf";

         try {
            InputStream stream = AssetPack.open(path);

            try {
               face = stream == null ? SkijaRenderer.defaultFont : new SkijaFont("Roboto Medium", stream);
               if (stream == null) {
                  Logger.error("menu font missing, falling back to regular, path=" + path);
               }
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
         } catch (Exception var6) {
            Logger.error("menu font could not be read, falling back to regular: " + var6);
            face = SkijaRenderer.defaultFont;
         }

         return face;
      }
   }

   public static float centredY(float boxY, float boxHeight, float size) {
      float ascent = SkijaRenderer.textAscentFace(size, face());
      float rise = ascent < 0.0F ? -ascent : size * 0.93F;
      return boxY + boxHeight * 0.5F + size * 0.355F - rise;
   }

   public static float width(String text, float size) {
      return text != null && !text.isEmpty() ? SkijaRenderer.textWidthFace(text, size, face()) : 0.0F;
   }

   public static String fit(String text, float room, float size) {
      if (text != null && !text.isEmpty() && !(room <= 0.0F)) {
         if (width(text, size) <= room) {
            return text;
         } else {
            int length = text.length();

            while (length > 1 && width(text.substring(0, length) + "…", size) > room) {
               length--;
            }

            return text.substring(0, length) + "…";
         }
      } else {
         return "";
      }
   }

   public static float trackedWidth(String text, float size, float tracking) {
      if (text != null && !text.isEmpty()) {
         SkijaFont font = face();
         float width = tracking * (text.length() - 1);

         for (int i = 0; i < text.length(); i++) {
            width += SkijaRenderer.textWidthFace(text.substring(i, i + 1), size, font);
         }

         return width;
      } else {
         return 0.0F;
      }
   }

   public static void drawTracked(String text, float x, float y, float size, int colour, float tracking) {
      if (text != null && !text.isEmpty()) {
         SkijaFont font = face();
         float pen = x;

         for (int i = 0; i < text.length(); i++) {
            String glyph = text.substring(i, i + 1);
            SkijaRenderer.textFace(glyph, pen, y, size, colour, font);
            pen += SkijaRenderer.textWidthFace(glyph, size, font) + tracking;
         }
      }
   }
}
