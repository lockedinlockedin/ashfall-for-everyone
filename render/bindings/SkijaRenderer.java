package com.notmeower.client.render.bindings;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.hooks.Presence;
import com.notmeower.client.impl.utils.AssetPack;
import com.notmeower.client.impl.utils.ClientIdentity;
import com.notmeower.client.render.bindings.SkijaRenderer.RetainedPicture;
import com.notmeower.client.render.canvas.Canvas2D;
import com.notmeower.client.render.canvas.Canvas2D$Batch;
import com.notmeower.client.render.canvas.VanillaText;
import com.notmeower.client.render.canvas.Canvas2D.BlurRegion;
import com.notmeower.client.render.post.Blaze3dComposite;
import com.notmeower.client.render.text.Glyphs;
import com.notmeower.client.render.text.Glyphs$Glyph;
import com.notmeower.client.render.text.Glyphs$Layout;
import com.notmeower.client.render.text.Glyphs$Placed;
import com.notmeower.client.render.threed.OverlayPass;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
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
public final class SkijaRenderer {
   private static final Minecraft minecraft = Minecraft.getInstance();
   private static final ArrayDeque<Float> alphaStack = new ArrayDeque();
   private static final ArrayDeque<Float> scaleStack = new ArrayDeque();
   public static final SkijaFont defaultFont;
   public static final SkijaFont boldFont;
   public static final SkijaFont raindropFont;
   public static final SkijaFont[] swappableFonts;
   public static final String[] swappableFontNames = new String[]{"Roboto", "Barlow", "Open Sans", "Titillium"};
   private static final Canvas2D$Batch hudBatch = new Canvas2D$Batch("hud");
   private static final Canvas2D$Batch skinBatch = new Canvas2D$Batch("skin");
   private static Canvas2D$Batch openBatch;
   private static boolean overlayValid;
   private static boolean drawing;
   private static float overlayScreenWidth;
   private static float overlayScreenHeight;
   private static float currentAlpha = 1.0F;
   private static float canvasScale = 1.0F;
   private static int scissorDepth;
   private static float overlayPixelRatio = 1.0F;
   private static long overlayFrame;
   private static long lastBeginReport;
   private static float hudRefreshHz;
   private static long lastOverlayRecorded;
   private static long hudRecorded;
   private static long hudReused;
   private static boolean hudOnTicks;
   private static long ticks;
   private static long recordedTick;
   private static Screen recordedScreen;
   private static boolean liveContent;
   private static boolean lastRecordingLive;
   private static boolean smoothContent;
   private static boolean lastRecordingSmooth;
   private static volatile boolean woken;
   private static final Set<String> liveReasons;
   private static final Map<String, Long> liveRecordings;
   public static volatile List<float[]> frameTrace;
   private static long frameNanos;
   private static long lastCompositeNanos;
   private static long compositeOk;
   private static long compositeSkipped;
   private static long lastCompositeReport;
   private static final float SCALE_STEPS = 16.0F;
   private static boolean leakReported;
   public static final int SHADOW_BLACK = 2097152000;
   private static long lastBlurBudgetReport;
   private static final List<BlurRegion> liveBlurRegions;
   private static final Map<String, Image> images;
   private static final int PHASES = 4;
   public static boolean retainedLive;
   private static final Map<String, RetainedPicture> retainedPictures;

   private SkijaRenderer() {
   }

   private static InputStream missingFont(String path) throws FileNotFoundException {
      throw new FileNotFoundException(path);
   }

   public static boolean isDrawing() {
      return drawing && Canvas2D.recording();
   }

   public static int texel(RenderTarget target, int x, int y) {
      RenderSystem.assertOnRenderThread();
      if (target != null && target.getColorTexture() instanceof GlTexture texture) {
         int var17 = target.width;
         int height = target.height;
         if (x >= 0 && y >= 0 && x < var17 && y < height) {
            int previous = GL11.glGetInteger(32873);
            ByteBuffer pixels = MemoryUtil.memAlloc(var17 * height * 4);

            int var13;
            try {
               GL11.glBindTexture(3553, texture.glId());
               GL11.glPixelStorei(3333, 1);
               GL11.glPixelStorei(3330, 0);
               GL11.glPixelStorei(3331, 0);
               GL11.glPixelStorei(3332, 0);
               GL15.glBindBuffer(35051, 0);
               GL11.glGetTexImage(3553, 0, 6408, 5121, pixels);
               GL11.glBindTexture(3553, previous);
               int at = ((height - 1 - y) * var17 + x) * 4;
               int r = pixels.get(at) & 255;
               int g = pixels.get(at + 1) & 255;
               int b = pixels.get(at + 2) & 255;
               int a = pixels.get(at + 3) & 255;
               var13 = a << 24 | r << 16 | g << 8 | b;
            } finally {
               MemoryUtil.memFree(pixels);
            }

            return var13;
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   public static int[] texelRow(RenderTarget target, int y, int x0, int x1) {
      RenderSystem.assertOnRenderThread();
      int[] out = new int[Math.max(0, x1 - x0)];
      if (target != null && target.getColorTexture() instanceof GlTexture texture) {
         int var19 = target.width;
         int height = target.height;
         if (y >= 0 && y < height) {
            int previous = GL11.glGetInteger(32873);
            ByteBuffer pixels = MemoryUtil.memAlloc(var19 * height * 4);

            int[] var20;
            try {
               GL11.glBindTexture(3553, texture.glId());
               GL11.glPixelStorei(3333, 1);
               GL11.glPixelStorei(3330, 0);
               GL11.glPixelStorei(3331, 0);
               GL11.glPixelStorei(3332, 0);
               GL15.glBindBuffer(35051, 0);
               GL11.glGetTexImage(3553, 0, 6408, 5121, pixels);
               GL11.glBindTexture(3553, previous);

               for (int x = Math.max(0, x0); x < Math.min(var19, x1); x++) {
                  int at = ((height - 1 - y) * var19 + x) * 4;
                  int r = pixels.get(at) & 255;
                  int g = pixels.get(at + 1) & 255;
                  int b = pixels.get(at + 2) & 255;
                  int a = pixels.get(at + 3) & 255;
                  out[x - x0] = a << 24 | r << 16 | g << 8 | b;
               }

               var20 = out;
            } finally {
               MemoryUtil.memFree(pixels);
            }

            return var20;
         } else {
            return out;
         }
      } else {
         return out;
      }
   }

   public static boolean beginOverlayFrame(float width, float height) {
      RenderTarget mainTarget = minecraft.getMainRenderTarget();
      float pixelRatio = mainTarget != null && width > 0.0F ? mainTarget.width / width : 1.0F;
      return beginFrame(hudBatch, width, height, pixelRatio);
   }

   public static boolean beginSkinFrame(float width, float height, float pixelRatio) {
      return beginFrame(skinBatch, width, height, pixelRatio);
   }

   private static boolean beginFrame(Canvas2D$Batch batch, float width, float height, float pixelRatio) {
      if (drawing) {
         throw new IllegalStateException("[SkijaRenderer] Already drawing");
      } else {
         RenderSystem.assertOnRenderThread();
         overlayFrame++;
         RenderTarget mainTarget = minecraft.getMainRenderTarget();
         if (mainTarget != null && mainTarget.width > 0 && mainTarget.height > 0) {
            if (!Canvas2D.ready()) {
               return beginFailed("canvas not ready");
            } else {
               overlayPixelRatio = pixelRatio;
               SpriteAtlas.frame();
               ImageResample.freeRetired();
               Canvas2D.begin(batch, width, height, pixelRatio);
               openBatch = batch;
               drawing = true;
               if (batch == hudBatch) {
                  overlayValid = false;
               }

               overlayScreenWidth = width;
               overlayScreenHeight = height;
               currentAlpha = 1.0F;
               canvasScale = 1.0F;
               alphaStack.clear();
               scaleStack.clear();
               scissorDepth = 0;
               return true;
            }
         } else {
            return beginFailed("main target is " + (mainTarget == null ? "absent" : mainTarget.width + "x" + mainTarget.height));
         }
      }
   }

   private static boolean beginFailed(String reason) {
      long now = System.currentTimeMillis();
      if (now - lastBeginReport >= 1000L) {
         lastBeginReport = now;
         Logger.warn("overlay frame skipped, reason=" + reason);
      }

      return false;
   }

   public static float hudRecordedShare() {
      long total = hudRecorded + hudReused;
      return total == 0L ? 0.0F : (float)hudRecorded / (float)total;
   }

   public static String hudRefreshStats() {
      long total = hudRecorded + hudReused;
      return total == 0L
         ? "hud        not drawn yet"
         : String.format("hud draw   %5.1f%% of frames recorded  (%d drawn, %d reused)", 100.0F * (float)hudRecorded / (float)total, hudRecorded, hudReused);
   }

   public static int hudRecordedFrames() {
      return (int)Math.min(2147483647L, hudRecorded);
   }

   public static int hudFrames() {
      return (int)Math.min(2147483647L, hudRecorded + hudReused);
   }

   public static void countOverlayReused() {
      hudReused++;
   }

   public static void resetHudRefreshStats() {
      hudRecorded = 0L;
      hudReused = 0L;
      liveRecordings.clear();
   }

   public static void configureHudRefresh(float hz) {
      hudRefreshHz = Math.max(0.0F, hz);
   }

   public static float hudRefreshHz() {
      return hudRefreshHz;
   }

   public static void configureHudOnTicks(boolean onTicks) {
      hudOnTicks = onTicks;
   }

   public static void tick() {
      ticks++;
   }

   public static long ticks() {
      return ticks;
   }

   public static void keepLive() {
      keepLive("unnamed");
   }

   public static void keepLive(String why) {
      if (drawing) {
         liveContent = true;
         if (why != null) {
            liveReasons.add(why);
         }
      }
   }

   public static void keepSmooth(String why) {
      if (drawing) {
         smoothContent = true;
         keepLive(why);
      }
   }

   public static void wake() {
      woken = true;
   }

   public static String hudLiveStats() {
      if (liveRecordings.isEmpty()) {
         return "hud live   none";
      } else {
         StringBuilder out = new StringBuilder("hud live   ");
         liveRecordings.entrySet()
            .stream()
            .sorted((a, b) -> Long.compare((Long)b.getValue(), (Long)a.getValue()))
            .forEach(entry -> out.append((String)entry.getKey()).append(' ').append(entry.getValue()).append("  "));
         return out.toString().trim();
      }
   }

   public static boolean mayReuseOverlay(int width, int height) {
      if (hudRefreshHz <= 0.0F || !overlayValid || drawing) {
         return false;
      } else if (!reusableUnder(minecraft.screen)) {
         return false;
      } else if (woken) {
         woken = false;
         return false;
      } else if (minecraft.screen != recordedScreen) {
         return false;
      } else {
         RenderTarget mainTarget = minecraft.getMainRenderTarget();
         if (mainTarget != null && overlayScreenWidth == width && overlayScreenHeight == height) {
            float ratio = width > 0 ? (float)mainTarget.width / width : 1.0F;
            if (ratio != hudBatch.ratio()) {
               return false;
            } else if (lastRecordingSmooth) {
               return false;
            } else {
               long gapNanos = (long)(1.0E9F / hudRefreshHz);
               long elapsed = System.nanoTime() - lastOverlayRecorded;
               if (lastRecordingLive) {
                  return elapsed + frameNanos / 2L < gapNanos;
               } else if (elapsed < gapNanos) {
                  return true;
               } else if (minecraft.screen != null) {
                  return false;
               } else {
                  return hudOnTicks && !lastRecordingLive ? ticks == recordedTick : false;
               }
            }
         } else {
            return false;
         }
      }
   }

   private static boolean reusableUnder(Screen screen) {
      return screen == null || screen instanceof ChatScreen;
   }

   public static void endOverlayFrame() {
      if (!drawing) {
         throw new IllegalStateException("[SkijaRenderer] Not drawing");
      } else {
         try {
            Canvas2D.end();
         } finally {
            boolean hud = openBatch == hudBatch;
            openBatch = null;
            drawing = false;
            if (hud) {
               overlayValid = true;
               lastOverlayRecorded = System.nanoTime();
               recordedTick = ticks;
               recordedScreen = minecraft.screen;
               lastRecordingLive = liveContent;
               lastRecordingSmooth = smoothContent;
               if (!liveReasons.isEmpty()) {
                  for (String reason : liveReasons) {
                     liveRecordings.merge(reason, 1L, Long::sum);
                  }
               }

               hudRecorded++;
            }

            liveContent = false;
            smoothContent = false;
            liveReasons.clear();
            currentAlpha = 1.0F;
            alphaStack.clear();
            scaleStack.clear();
            scissorDepth = 0;
         }
      }
   }

   public static boolean compositeOverlay() {
      RenderSystem.assertOnRenderThread();
      long now = System.nanoTime();
      if (frameTrace != null) {
         frameTrace.add(new float[]{(float)now / 1000000.0F, (float)hudRecorded});
      }

      if (lastCompositeNanos != 0L) {
         long interval = Math.min(now - lastCompositeNanos, 100000000L);
         frameNanos = frameNanos == 0L ? interval : (frameNanos * 7L + interval) / 8L;
      }

      lastCompositeNanos = now;
      if (!overlayValid) {
         return compositeFailed("overlay not valid");
      } else {
         RenderTarget framebuffer = minecraft.getMainRenderTarget();
         if (framebuffer == null || framebuffer.width <= 0 || framebuffer.height <= 0) {
            return compositeFailed("main target is unusable");
         } else if (!Canvas2D.draw(hudBatch, framebuffer)) {
            return compositeFailed("canvas refused");
         } else {
            compositeOk++;
            return true;
         }
      }
   }

   public static boolean compositeSkin() {
      RenderSystem.assertOnRenderThread();
      RenderTarget framebuffer = minecraft.getMainRenderTarget();
      if (framebuffer == null || framebuffer.width <= 0 || framebuffer.height <= 0) {
         return compositeFailed("main target is unusable");
      } else if (!Canvas2D.draw(skinBatch, framebuffer)) {
         return compositeFailed("canvas refused the skin");
      } else {
         compositeOk++;
         return true;
      }
   }

   private static boolean compositeFailed(String reason) {
      overlayValid = false;
      compositeSkipped++;
      long now = System.currentTimeMillis();
      if (now - lastCompositeReport >= 1000L) {
         lastCompositeReport = now;
         Logger.warn("overlay composite skipped, reason=" + reason + ", skipped=" + compositeSkipped + ", ok=" + compositeOk);
      }

      return false;
   }

   public static String compositeStats() {
      return "ok=" + compositeOk + ", skipped=" + compositeSkipped;
   }

   public static void invalidateOverlay() {
      overlayValid = false;
   }

   public static void touchKeptOverlay() {
      if (overlayValid || drawing) {
         boolean alive = hudBatch.spritesAlive();
         if (!alive && !drawing) {
            overlayValid = false;
         }
      }
   }

   public static void onDisplayReset() {
      overlayValid = false;
      hudBatch.release();
      skinBatch.release();

      for (RetainedPicture picture : retainedPictures.values()) {
         picture.release();
      }

      retainedPictures.clear();
      closeImages();
      SpriteAtlas.reset();
      Glyphs.reset();
      Canvas2D.onDisplayReset();
   }

   public static void resetTextCache() {
      SpriteAtlas.reset();
      Glyphs.reset();
   }

   public static long overlayFrameCount() {
      return overlayFrame;
   }

   public static void save() {
      Canvas2D.save();
      alphaStack.push(currentAlpha);
      scaleStack.push(canvasScale);
   }

   public static void restore() {
      Canvas2D.restore();
      currentAlpha = alphaStack.isEmpty() ? 1.0F : (Float)alphaStack.pop();
      canvasScale = scaleStack.isEmpty() ? 1.0F : (Float)scaleStack.pop();
   }

   public static void beginBlurLayer(float sigma) {
      Canvas2D.beginLayer(Math.max(0.5F, sigma));
      alphaStack.push(currentAlpha);
      scaleStack.push(canvasScale);
   }

   public static void endBlurLayer() {
      Canvas2D.endLayer();
      currentAlpha = alphaStack.isEmpty() ? 1.0F : (Float)alphaStack.pop();
      canvasScale = scaleStack.isEmpty() ? 1.0F : (Float)scaleStack.pop();
   }

   public static void translate(float dx, float dy) {
      Canvas2D.translate(dx, dy);
   }

   public static void scale(float sx, float sy) {
      Canvas2D.scale(sx, sy);
      canvasScale *= sx;
   }

   public static void rotate(float degrees) {
      Canvas2D.rotate(degrees);
   }

   private static float deviceScale() {
      float s = overlayPixelRatio * canvasScale;
      return s <= 0.0F ? 1.0F : s;
   }

   private static float atlasScale() {
      if (Math.abs(canvasScale - 1.0F) < 1.0E-4F) {
         return overlayPixelRatio <= 0.0F ? 1.0F : overlayPixelRatio;
      } else {
         return bucket(deviceScale());
      }
   }

   public static float overlayPixelRatio() {
      return overlayPixelRatio <= 0.0F ? 1.0F : overlayPixelRatio;
   }

   private static float bucket(float scale) {
      return Math.max(0.0625F, Math.round(scale * 16.0F) / 16.0F);
   }

   public static float snapScale(float scale) {
      float ratio = overlayPixelRatio <= 0.0F ? 1.0F : overlayPixelRatio;
      return bucket(ratio * scale) / ratio;
   }

   public static void pushScissor(float x, float y, float width, float height) {
      Canvas2D.pushClip(x, y, Math.max(0.0F, width), Math.max(0.0F, height));
      alphaStack.push(currentAlpha);
      scaleStack.push(canvasScale);
      scissorDepth++;
   }

   public static void pushScissorRound(float x, float y, float width, float height, float radius) {
      Canvas2D.pushClipRound(x, y, Math.max(0.0F, width), Math.max(0.0F, height), radius);
      alphaStack.push(currentAlpha);
      scaleStack.push(canvasScale);
      scissorDepth++;
   }

   public static void popScissor() {
      if (scissorDepth != 0) {
         Canvas2D.popClip();
         currentAlpha = alphaStack.isEmpty() ? 1.0F : (Float)alphaStack.pop();
         canvasScale = scaleStack.isEmpty() ? 1.0F : (Float)scaleStack.pop();
         scissorDepth--;
      }
   }

   public static void globalAlpha(float alpha) {
      currentAlpha = Math.max(0.0F, Math.min(1.0F, alpha));
   }

   public static void resetDrawState() {
      if (drawing) {
         int leaked;
         for (leaked = 0; scissorDepth > 0; leaked++) {
            popScissor();
         }

         boolean dimmed = currentAlpha != 1.0F;
         alphaStack.clear();
         scaleStack.clear();
         currentAlpha = 1.0F;
         canvasScale = 1.0F;
         if ((leaked > 0 || dimmed) && !leakReported) {
            leakReported = true;
            Logger.error("draw phase leaked state, scissors=" + leaked + ", dimmed=" + dimmed);
         }
      }
   }

   private static int applyGlobalAlpha(int color) {
      if (currentAlpha >= 1.0F) {
         return color;
      } else {
         int alpha = Math.round((color >>> 24 & 0xFF) * currentAlpha);
         return alpha << 24 | color & 16777215;
      }
   }

   private static int[] withGlobalAlpha(int[] colors) {
      int[] out = new int[colors.length];

      for (int i = 0; i < colors.length; i++) {
         out[i] = applyGlobalAlpha(colors[i]);
      }

      return out;
   }

   private static boolean onPass() {
      return OverlayPass.submitting();
   }

   public static void rect(float x, float y, float width, float height, int color) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         if (onPass()) {
            OverlayPass.roundedRect(x, y, width, height + 0.5F, 0.0F, applyGlobalAlpha(color));
         } else {
            Canvas2D.fillRect(x, y, width, height + 0.5F, 0.0F, applyGlobalAlpha(color));
         }
      }
   }

   public static void rect(float x, float y, float width, float height, int color, float radius) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         if (onPass()) {
            OverlayPass.roundedRect(x, y, width, height + 0.5F, radius, applyGlobalAlpha(color));
         } else {
            Canvas2D.fillRect(x, y, width, height + 0.5F, radius, applyGlobalAlpha(color));
         }
      }
   }

   public static void rects(float[] rects, int color, float radius) {
      if (rects.length >= 4) {
         int argb = applyGlobalAlpha(color);
         int kept = 0;

         for (int at = 0; at + 3 < rects.length; at += 4) {
            if (rects[at + 2] > 0.0F && rects[at + 3] > 0.0F) {
               kept += 4;
            }
         }

         if (kept != 0) {
            float[] filled = rects;
            if (kept != rects.length) {
               filled = new float[kept];
               int to = 0;

               for (int atx = 0; atx + 3 < rects.length; atx += 4) {
                  if (!(rects[atx + 2] <= 0.0F) && !(rects[atx + 3] <= 0.0F)) {
                     System.arraycopy(rects, atx, filled, to, 4);
                     to += 4;
                  }
               }
            }

            Canvas2D.fillRects(filled, radius, argb);
         }
      }
   }

   public static void gradientRect(float x, float y, float width, float height, int startColor, int endColor, boolean vertical) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         if (onPass()) {
            OverlayPass.gradientRect(x, y, width, height, applyGlobalAlpha(startColor), applyGlobalAlpha(endColor), vertical);
         } else {
            float endX = vertical ? x : x + width;
            float endY = vertical ? y + height : y;
            Canvas2D.linearGradient(x, y, width, height + 0.5F, x, y, endX, endY, new int[]{applyGlobalAlpha(startColor), applyGlobalAlpha(endColor)}, null);
         }
      }
   }

   public static void linearGradient(float x, float y, float width, float height, float x0, float y0, float x1, float y1, int[] colors, float[] stops) {
      if (!(width <= 0.0F) && !(height <= 0.0F) && colors != null && colors.length >= 2) {
         Canvas2D.linearGradient(x, y, width, height, x0, y0, x1, y1, withGlobalAlpha(colors), stops);
      }
   }

   public static void radialGradient(float x, float y, float width, float height, float centerX, float centerY, float radius, int[] colors, float[] stops) {
      if (!(width <= 0.0F) && !(height <= 0.0F) && !(radius <= 0.0F) && colors != null && colors.length >= 2) {
         Canvas2D.radialGradient(x, y, width, height, centerX, centerY, radius, withGlobalAlpha(colors), stops);
      }
   }

   public static void tiledImage(Image image, float x, float y, float width, float height, float scale, float alpha) {
      if (image != null && !(width <= 0.0F) && !(height <= 0.0F) && !(scale <= 0.0F) && !(alpha <= 0.0F)) {
         SpriteAtlas$Slot slot = imageSlot(image, 0.0F, 0.0F, image.getWidth(), image.getHeight(), image.getWidth(), image.getHeight(), 0.0F);
         if (slot != null) {
            int a = Math.round(Math.min(1.0F, alpha) * currentAlpha * 255.0F);
            Canvas2D.tiled(slot, x, y, width, height, scale, a << 24 | 16777215);
         }
      }
   }

   public static void hollowRect(float x, float y, float width, float height, float thickness, int color, float radius) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         Canvas2D.strokeRect(x, y, width, height, thickness, radius, applyGlobalAlpha(color));
      }
   }

   public static void hollowCircle(float x, float y, float radius, float thickness, int color) {
      if (!(radius <= 0.0F)) {
         if (onPass()) {
            OverlayPass.ring(x, y, radius, thickness, applyGlobalAlpha(color));
         } else {
            Canvas2D.ring(x, y, radius, thickness, applyGlobalAlpha(color));
         }
      }
   }

   public static void circle(float x, float y, float radius, int color) {
      if (!(radius <= 0.0F)) {
         if (onPass()) {
            OverlayPass.dot(x, y, radius, applyGlobalAlpha(color));
         } else {
            Canvas2D.circle(x, y, radius, applyGlobalAlpha(color));
         }
      }
   }

   public static void line(float x1, float y1, float x2, float y2, float thickness, int color) {
      if (onPass()) {
         OverlayPass.line(x1, y1, x2, y2, thickness, applyGlobalAlpha(color));
      } else {
         Canvas2D.line(x1, y1, x2, y2, thickness, applyGlobalAlpha(color));
      }
   }

   public static void polygon(float[] points, int color) {
      if (points.length >= 6) {
         if (onPass()) {
            OverlayPass.polygon(points, points.length / 2, applyGlobalAlpha(color));
         } else {
            Canvas2D.polygon(points, points.length / 2, applyGlobalAlpha(color));
         }
      }
   }

   public static void areaFade(float[] curve, int count, float floorY, float topY, int top, float bottomY, int bottom) {
      if (count >= 2 && curve.length >= count * 2) {
         if (onPass()) {
            float[] slab = new float[8];
            int floorTop = applyGlobalAlpha(Canvas2D.fade(floorY, topY, top, bottomY, bottom));

            for (int i = 0; i + 1 < count; i++) {
               slab[0] = curve[i * 2];
               slab[1] = curve[i * 2 + 1];
               slab[2] = curve[i * 2 + 2];
               slab[3] = curve[i * 2 + 3];
               slab[4] = slab[2];
               slab[5] = floorY;
               slab[6] = slab[0];
               slab[7] = floorY;
               int hard = (i + 2 < count ? 2 : 0) | (i > 0 ? 8 : 0);
               OverlayPass.quad(
                  slab,
                  0,
                  applyGlobalAlpha(Canvas2D.fade(slab[1], topY, top, bottomY, bottom)),
                  applyGlobalAlpha(Canvas2D.fade(slab[3], topY, top, bottomY, bottom)),
                  floorTop,
                  floorTop,
                  hard
               );
            }
         } else {
            Canvas2D.areaFade(curve, count, floorY, topY, applyGlobalAlpha(top), bottomY, applyGlobalAlpha(bottom));
         }
      }
   }

   public static void lines(float[] segments, int count, float thickness, int color) {
      if (count > 0) {
         int argb = applyGlobalAlpha(color);

         for (int i = 0; i < count; i++) {
            int at = i * 4;
            if (onPass()) {
               OverlayPass.line(segments[at], segments[at + 1], segments[at + 2], segments[at + 3], thickness, argb);
            } else {
               Canvas2D.line(segments[at], segments[at + 1], segments[at + 2], segments[at + 3], thickness, argb);
            }
         }
      }
   }

   public static void polygonsEach(float[][] polys, int count, int color) {
      if (count > 0) {
         int argb = applyGlobalAlpha(color);

         for (int i = 0; i < count; i++) {
            float[] points = polys[i];
            if (points.length >= 6) {
               if (onPass()) {
                  OverlayPass.polygon(points, points.length / 2, argb);
               } else {
                  Canvas2D.polygon(points, points.length / 2, argb);
               }
            }
         }
      }
   }

   public static void polygons(List<float[]> polys, int color) {
      if (!polys.isEmpty()) {
         int argb = applyGlobalAlpha(color);

         for (float[] points : polys) {
            if (points.length >= 6) {
               Canvas2D.polygon(points, points.length / 2, argb);
            }
         }
      }
   }

   public static void polyline(float[] points, float thickness, int color, boolean closed) {
      if (points.length >= 4 && !(thickness <= 0.0F)) {
         if (onPass()) {
            OverlayPass.path(points, points.length / 2, thickness, applyGlobalAlpha(color), closed);
         } else {
            int argb = applyGlobalAlpha(color);
            int count = points.length / 2;

            for (int i = 0; i + 1 < count; i++) {
               Canvas2D.line(points[i * 2], points[i * 2 + 1], points[i * 2 + 2], points[i * 2 + 3], thickness, argb);
            }

            if (closed && count > 2) {
               Canvas2D.line(points[(count - 1) * 2], points[(count - 1) * 2 + 1], points[0], points[1], thickness, argb);
            }
         }
      }
   }

   public static void polylineJoined(float[] points, int count, float thickness, int color, boolean closed) {
      if (count >= 2 && !(thickness <= 0.0F)) {
         if (onPass()) {
            OverlayPass.path(points, count, thickness, applyGlobalAlpha(color), closed);
         } else {
            int argb = applyGlobalAlpha(color);

            for (int i = 0; i + 1 < count; i++) {
               Canvas2D.buttLine(points[i * 2], points[i * 2 + 1], points[i * 2 + 2], points[i * 2 + 3], thickness, argb);
            }

            if (closed && count > 2) {
               Canvas2D.buttLine(points[(count - 1) * 2], points[(count - 1) * 2 + 1], points[0], points[1], thickness, argb);
            }
         }
      }
   }

   public static void polylineGlowJoined(float[] points, int count, float thickness, int color, float sigma, boolean closed) {
      if (count >= 2 && !(thickness <= 0.0F) && !(sigma <= 0.0F)) {
         int argb = applyGlobalAlpha(color);

         for (int i = 0; i + 1 < count; i++) {
            Canvas2D.buttGlowLine(points[i * 2], points[i * 2 + 1], points[i * 2 + 2], points[i * 2 + 3], thickness, sigma, argb);
         }

         if (closed && count > 2) {
            Canvas2D.buttGlowLine(points[(count - 1) * 2], points[(count - 1) * 2 + 1], points[0], points[1], thickness, sigma, argb);
         }
      }
   }

   public static void polylineGlow(float[] points, float thickness, int color, float sigma, boolean closed) {
      if (points.length >= 4 && !(thickness <= 0.0F) && !(sigma <= 0.0F)) {
         int argb = applyGlobalAlpha(color);
         int count = points.length / 2;

         for (int i = 0; i + 1 < count; i++) {
            Canvas2D.glowLine(points[i * 2], points[i * 2 + 1], points[i * 2 + 2], points[i * 2 + 3], thickness, sigma, argb);
         }

         if (closed && count > 2) {
            Canvas2D.glowLine(points[(count - 1) * 2], points[(count - 1) * 2 + 1], points[0], points[1], thickness, sigma, argb);
         }
      }
   }

   public static void dropShadow(float x, float y, float width, float height, float blur, float spread, float radius) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         Canvas2D.shadow(x - spread, y - spread, width + spread * 2.0F, height + spread * 2.0F, radius + spread, blur, applyGlobalAlpha(2097152000));
      }
   }

   public static void borderShadow(float x, float y, float width, float height, float blur, float spread, float radius) {
      borderShadow(x, y, width, height, blur, spread, radius, 2097152000);
   }

   public static void borderShadow(float x, float y, float width, float height, float blur, float spread, float radius, int colour) {
      borderShadow(x, y, width, height, blur, spread, radius, colour, 0.0F, 0.0F);
   }

   public static void borderShadow(float x, float y, float width, float height, float blur, float spread, float radius, int colour, float dx, float dy) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         Canvas2D.borderShadow(
            x + dx - spread,
            y + dy - spread,
            width + spread * 2.0F,
            height + spread * 2.0F,
            radius + spread,
            blur,
            applyGlobalAlpha(colour),
            x,
            y,
            width,
            height,
            radius
         );
      }
   }

   public static void blurBehind(float x, float y, float width, float height, float radius, float sigma) {
      blurBehind(x, y, width, height, radius, sigma, 0.0F);
   }

   public static void blurBehind(float x, float y, float width, float height, float radius, float sigma, float feather) {
      if (!(width <= 0.0F) && !(height <= 0.0F) && !(sigma <= 0.0F)) {
         if (onPass()) {
            if (liveBlurRegions.size() < 128) {
               BlurRegion region = Canvas2D.mapped(x, y, width, height, radius, sigma, feather);
               if (region != null) {
                  liveBlurRegions.add(region);
               }
            }
         } else if (drawing) {
            if (Canvas2D.current() != null && Canvas2D.current().regions().size() >= 128) {
               long now = System.currentTimeMillis();
               if (now - lastBlurBudgetReport >= 1000L) {
                  lastBlurBudgetReport = now;
                  Logger.warn("blur region budget full, dropping regions, cap=128 — panels stamped after this point will not be blurred");
               }
            } else {
               Canvas2D.blurBehind(x, y, width, height, radius, sigma, feather);
            }
         }
      }
   }

   public static void resetLiveBlur() {
      liveBlurRegions.clear();
   }

   public static void blurLive() {
      if (!liveBlurRegions.isEmpty()) {
         RenderTarget framebuffer = minecraft.getMainRenderTarget();
         if (framebuffer != null && framebuffer.width > 0 && framebuffer.height > 0) {
            if (Blaze3dComposite.ready()) {
               float ratio = OverlayPass.ratio();
               if (!Blaze3dComposite.blur(framebuffer, liveBlurRegions, ratio > 0.0F ? ratio : overlayPixelRatio())) {
                  compositeFailed(Blaze3dComposite.failure());
               }
            }
         }
      }
   }

   private static Image getImage(String path) {
      if (images.containsKey(path)) {
         return (Image)images.get(path);
      } else {
         Image image = null;

         try {
            InputStream stream = AssetPack.open(path);

            try {
               if (stream != null) {
                  image = Image.decode(stream.readAllBytes());
               }
            } catch (Throwable var7) {
               if (stream != null) {
                  try {
                     stream.close();
                  } catch (Throwable var6) {
                     var7.addSuppressed(var6);
                  }
               }

               throw var7;
            }

            if (stream != null) {
               stream.close();
            }
         } catch (IOException var8) {
            Logger.error("[SkijaRenderer] could not load " + path + ": " + var8);
         }

         if (image == null) {
            try {
               Path file = Path.of(path);
               if (Files.isRegularFile(file, new LinkOption[0])) {
                  image = Image.decode(Files.readAllBytes(file));
               } else {
                  Logger.error("[SkijaRenderer] missing image " + path);
               }
            } catch (RuntimeException | IOException var5) {
               Logger.error("[SkijaRenderer] could not load " + path + ": " + var5);
            }
         }

         images.put(path, image);
         return image;
      }
   }

   public static void forgetImage(String path) {
      Image dropped = (Image)images.remove(path);
      if (dropped != null) {
         dropped.close();
      }
   }

   private static void closeImages() {
      for (Image image : images.values()) {
         if (image != null) {
            image.close();
         }
      }

      images.clear();
   }

   public static void image(String path, float x, float y, float width, float height) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         Image image = getImage(path);
         if (image != null) {
            float iw = image.getWidth();
            float ih = image.getHeight();
            if (!(iw <= 0.0F) && !(ih <= 0.0F)) {
               float fit = Math.min(width / iw, height / ih);
               float dw = iw * fit;
               float dh = ih * fit;
               float dx = x + (width - dw) / 2.0F;
               float dy = y + (height - dh) / 2.0F;
               imageRect(image, 0.0F, 0.0F, iw, ih, dx, dy, dw, dh, 0.0F);
            }
         }
      }
   }

   private static SpriteAtlas$Slot imageSlot(Image image, float srcX, float srcY, float srcW, float srcH, int deviceW, int deviceH, float radiusDevice) {
      if (image != null && !image.isClosed()) {
         SkijaRenderer.ImageSprite key = new SkijaRenderer.ImageSprite(image.identity(), srcX, srcY, srcW, srcH, deviceW, deviceH, radiusDevice);
         return SpriteAtlas.get(key, deviceW, deviceH, (pixels, w, h) -> ImageResample.paint(image, srcX, srcY, srcW, srcH, radiusDevice, pixels, w, h));
      } else {
         return null;
      }
   }

   public static void imageRect(Image image, float srcX, float srcY, float srcW, float srcH, float x, float y, float width, float height, float radius) {
      if (image != null && !(width <= 0.0F) && !(height <= 0.0F) && !(srcW <= 0.0F) && !(srcH <= 0.0F)) {
         boolean pass = onPass();
         if (pass || drawing) {
            float ratio = pass ? OverlayPass.ratio() : deviceScale();
            int deviceW = Math.max(1, Math.round(width * ratio));
            int deviceH = Math.max(1, Math.round(height * ratio));
            if (!pass && (deviceW > 1024 || deviceH > 1024)) {
               GpuTextureView texture = ImageResample.texture(image);
               if (texture != null) {
                  int alpha = Math.round(currentAlpha * 255.0F);
                  if (radius > 0.0F) {
                     pushScissorRound(x, y, width, height, radius);
                  }

                  try {
                     Canvas2D.textureQuad(texture, x, y, width, height, alpha << 24 | 16777215);
                  } finally {
                     if (radius > 0.0F) {
                        popScissor();
                     }
                  }
               }
            } else {
               SpriteAtlas$Slot slot = imageSlot(image, srcX, srcY, srcW, srcH, deviceW, deviceH, radius * ratio);
               if (slot != null) {
                  int alpha = Math.round(currentAlpha * 255.0F);
                  int tint = alpha << 24 | 16777215;
                  if (pass) {
                     OverlayPass.sprite(slot, Math.round(x * ratio), Math.round(y * ratio), tint);
                  } else {
                     Canvas2D.spriteRect(x, y, width, height, slot, tint);
                  }
               }
            }
         }
      }
   }

   public static void target(GpuTextureView texture, float x, float y, float width, float height, int tint, boolean mask) {
      if (drawing && !onPass()) {
         Canvas2D.targetQuad(texture, x, y, width, height, applyGlobalAlpha(tint), mask);
      }
   }

   public static void targetOutline(GpuTextureView texture, float x, float y, float width, float height, int tint, float reach) {
      if (drawing && !onPass()) {
         Canvas2D.targetRing(texture, x, y, width, height, applyGlobalAlpha(tint), reach);
      }
   }

   public static Image decode(byte[] png) {
      return Image.decode(png);
   }

   public static void text(String text, float x, float y, float size, int color) {
      text(text, x, y, size, color, defaultFont);
   }

   public static void rectSnapped(float x, float y, float width, float height, int color) {
      if (drawing && !(width <= 0.0F) && !(height <= 0.0F)) {
         Canvas2D.fillRectSnapped(x, y, width, height, applyGlobalAlpha(color));
      }
   }

   public static void vanillaText(String text, float x, float y, int color, boolean shadow) {
      vanillaText(text, x, y, 1.0F, color, shadow);
   }

   public static void vanillaText(String text, float x, float y, float scale, int color, boolean shadow) {
      if (drawing && text != null && !text.isEmpty()) {
         VanillaText.draw(ClientIdentity.scrub(text), x, y, scale, applyGlobalAlpha(color), shadow);
      }
   }

   public static boolean canvasAvailable() {
      return !Presence.inert() && Canvas2D.enabled() && Canvas2D.ready();
   }

   public static void textBold(String text, float x, float y, float size, int color) {
      text(text, x, y, size, color, boldFont);
   }

   public static void textFace(String text, float x, float y, float size, int color, SkijaFont face) {
      text(text, x, y, size, color, face);
   }

   public static void textFaceOutline(String text, float x, float y, float size, int color, float thickness, SkijaFont face) {
      if (text != null && !text.isEmpty() && !(thickness <= 0.0F)) {
         drawText(ClientIdentity.scrub(text), x, y, size, applyGlobalAlpha(color), face, thickness);
      }
   }

   private static void text(String text, float x, float y, float size, int color, SkijaFont requestedFont) {
      if (text != null && !text.isEmpty()) {
         text = ClientIdentity.scrub(text);
         drawText(text, x, y, size, applyGlobalAlpha(color), requestedFont, 0.0F);
      }
   }

   private static void drawText(String text, float x, float y, float size, int argb, SkijaFont font, float outline) {
      if (argb >>> 24 != 0) {
         boolean pass = onPass();
         if (pass || drawing) {
            float scale = pass ? OverlayPass.ratio() : atlasScale();
            if (scale > 0.0F && Float.isFinite(x) && Float.isFinite(y)) {
               if (pass) {
                  size = passSize(size);
               }

               float ascent = Glyphs.ascent(font, size);
               Glyphs$Layout layout;
               synchronized (FreeTypeUtil.LIBRARY_LOCK) {
                  layout = Glyphs.layout(text, font, size);
               }

               if (!layout.glyphs().isEmpty()) {
                  float[] m = pass ? null : Canvas2D.transform();
                  float originY;
                  float originX;
                  if (m == null) {
                     originX = x * scale;
                     originY = (y - ascent) * scale;
                  } else {
                     originX = (m[0] * x + m[2] * y + m[4]) * overlayPixelRatio();
                     originY = (m[1] * x + m[3] * y + m[5] - ascent * canvasScale) * overlayPixelRatio();
                  }

                  float pixels = size * scale;
                  double baseline = Math.floor(originY + 0.5);
                  int outlineRadius = outline > 0.0F ? Math.max(1, Math.round(outline * scale * 64.0F)) : 0;
                  float luminance = luminance(argb);
                  int tint = argb;

                  for (Glyphs$Placed placed : layout.glyphs()) {
                     if (placed.vanilla() != 0) {
                        if (!pass && outline == 0.0F) {
                           float k = Glyphs.vanillaScale(font, size);
                           VanillaText.draw(Character.toString(placed.vanilla()), x + placed.penX(), y - ascent - 7.0F * k, k, argb, false);
                        }
                     } else {
                        double penX = originX + placed.penX() * scale;
                        double left = Math.floor(penX);
                        int phase = (int)Math.floor((penX - left) * 4.0 + 0.5);
                        if (phase >= 4) {
                           phase = 0;
                           left++;
                        }

                        Glyphs$Glyph glyph = Glyphs.glyph(placed.face(), pixels, placed.index(), phase, placed.colour(), outlineRadius);
                        if (glyph.slot() != null) {
                           int deviceX = (int)left + glyph.left();
                           int deviceY = (int)baseline - glyph.top();
                           if (pass) {
                              OverlayPass.sprite(
                                 glyph.slot(), deviceX, deviceY, glyph.colour() ? argb & 0xFF000000 | 16777215 : tint, glyph.colour() ? -1.0F : luminance
                              );
                           } else {
                              Canvas2D.sprite(
                                 glyph.slot(), deviceX, deviceY, glyph.colour() ? argb & 0xFF000000 | 16777215 : tint, glyph.colour() ? -1.0F : luminance
                              );
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static float passSize(float size) {
      return Math.round(size * 8.0F) / 8.0F;
   }

   private static float luminance(int argb) {
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      return 0.2126F * r + 0.7152F * g + 0.0722F * b;
   }

   public static float textWidth(String text, float size) {
      return textWidth(text, size, defaultFont);
   }

   public static float textWidthBold(String text, float size) {
      return textWidth(text, size, boldFont);
   }

   public static float textWidthFace(String text, float size, SkijaFont face) {
      return textWidth(text, size, face);
   }

   private static float textWidth(String text, float size, SkijaFont font) {
      if (text != null && !text.isEmpty()) {
         if (onPass()) {
            size = passSize(size);
         }

         return Glyphs.width(ClientIdentity.scrub(text), font, size);
      } else {
         return 0.0F;
      }
   }

   public static float textAscent(float size) {
      return textAscentFace(size, defaultFont);
   }

   public static float textAscentFace(float size, SkijaFont face) {
      return Glyphs.ascent(face, size);
   }

   public static float textCapHeight(float size) {
      return Glyphs.capHeight(defaultFont, size);
   }

   public static <T> T retained(String id, Object key, float width, float height, Supplier<T> painter) {
      if (drawing && !(width <= 0.0F) && !(height <= 0.0F) && !retainedLive && !Canvas2D.rotated()) {
         float scaleX = Canvas2D.scaleX();
         float scaleY = Canvas2D.scaleY();
         if (!(scaleX <= 0.0F) && !(scaleY <= 0.0F)) {
            RetainedPicture picture = (RetainedPicture)retainedPictures.computeIfAbsent(id, ignored -> new RetainedPicture());
            boolean stale = picture.batch == null
               || !Objects.equals(picture.key, key)
               || picture.width != width
               || picture.height != height
               || picture.scaleX != scaleX
               || picture.scaleY != scaleY
               || picture.ratio != overlayPixelRatio
               || !picture.batch.spritesAlive();
            if (stale) {
               if (picture.batch == null) {
                  picture.batch = new Canvas2D$Batch("retained " + id);
               }

               float outerAlpha = currentAlpha;
               float outerScale = canvasScale;
               int outerScissors = scissorDepth;
               Canvas2D.beginRecording(picture.batch, scaleX, scaleY);
               currentAlpha = 1.0F;
               scissorDepth = 0;

               try {
                  picture.value = painter.get();

                  while (scissorDepth > 0) {
                     popScissor();
                  }
               } finally {
                  Canvas2D.endRecording();
                  currentAlpha = outerAlpha;
                  canvasScale = outerScale;
                  scissorDepth = outerScissors;
               }

               picture.key = key;
               picture.width = width;
               picture.height = height;
               picture.scaleX = scaleX;
               picture.scaleY = scaleY;
               picture.ratio = overlayPixelRatio;
            }

            float[] m = Canvas2D.transform();
            float ratio = overlayPixelRatio();
            float dx = Math.round(m[4] * ratio) / ratio;
            float dy = Math.round(m[5] * ratio) / ratio;
            Canvas2D.replay(picture.batch, dx, dy, currentAlpha);
            return (T)picture.value;
         } else {
            return (T)painter.get();
         }
      } else {
         return (T)painter.get();
      }
   }

   public static void forgetRetained(String id) {
      RetainedPicture picture = (RetainedPicture)retainedPictures.remove(id);
      if (picture != null) {
         picture.release();
      }
   }

   static {
      try {
         InputStream regularStream = AssetPack.open("assets/ashfall/font/Roboto-Regular.ttf");
         InputStream boldStream = AssetPack.open("assets/ashfall/font/Roboto-Bold.ttf");
         InputStream raindropStream = AssetPack.open("assets/ashfall/font/Raindrop.ttf");
         defaultFont = new SkijaFont("Roboto", regularStream != null ? regularStream : missingFont("assets/ashfall/font/Roboto-Regular.ttf"));
         boldFont = new SkijaFont("Roboto Bold", boldStream != null ? boldStream : missingFont("assets/ashfall/font/Roboto-Bold.ttf"));
         raindropFont = new SkijaFont("Raindrop", raindropStream != null ? raindropStream : missingFont("assets/ashfall/font/Raindrop.ttf"));
         String[] paths = new String[]{
            "assets/ashfall/font/test/roboto.ttf",
            "assets/ashfall/font/test/barlow.ttf",
            "assets/ashfall/font/test/open-sans.ttf",
            "assets/ashfall/font/test/titillium-web.ttf"
         };
         swappableFonts = new SkijaFont[paths.length];

         for (int i = 0; i < paths.length; i++) {
            InputStream stream = AssetPack.open(paths[i]);
            swappableFonts[i] = new SkijaFont(swappableFontNames[i], stream != null ? stream : missingFont(paths[i]));
         }
      } catch (IOException var6) {
         throw new RuntimeException(var6);
      }

      hudOnTicks = true;
      recordedTick = -1L;
      liveReasons = new HashSet();
      liveRecordings = new TreeMap();
      liveBlurRegions = new ArrayList();
      images = new HashMap();
      retainedPictures = new HashMap();
   }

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
   private record ImageSprite(long image, float srcX, float srcY, float srcW, float srcH, int deviceW, int deviceH, float radius) {
   }
}
