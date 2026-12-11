package com.notmeower.client.render.canvas;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.blaze3d.vertex.VertexFormat.IndexType;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.blaze3d.vertex.VertexFormatElement.Type;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.bindings.SpriteAtlas;
import com.notmeower.client.render.bindings.SpriteAtlas$Slot;
import com.notmeower.client.render.canvas.Canvas2D.BlurRegion;
import com.notmeower.client.render.canvas.source.EmbeddedShaderSource;
import com.notmeower.client.render.post.Blaze3dComposite;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.resources.Identifier;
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
public final class Canvas2D {
   private static final VertexFormatElement SHAPE = element(Type.FLOAT, false, 4);
   private static final VertexFormatElement SHAPE2 = element(Type.FLOAT, false, 4);
   private static final VertexFormatElement SHAPE3 = element(Type.FLOAT, false, 4);
   private static final VertexFormatElement SHAPE4 = element(Type.FLOAT, false, 4);
   static final VertexFormat FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("UV0", VertexFormatElement.UV0)
      .add("Shape", SHAPE)
      .add("Shape2", SHAPE2)
      .add("Shape3", SHAPE3)
      .add("Shape4", SHAPE4)
      .build();
   static final int VERTEX = FORMAT.getVertexSize();
   static final int QUAD = 4 * VERTEX;
   static final int MODE_FILL = 0;
   static final int MODE_STROKE = 1;
   static final int MODE_LINE = 2;
   static final int MODE_SPRITE = 3;
   static final int MODE_LINEAR = 4;
   static final int MODE_RADIAL = 5;
   static final int MODE_SHADOW = 6;
   static final int MODE_BORDER_SHADOW = 7;
   static final int MODE_GLOW = 8;
   static final int MODE_TILED = 9;
   static final int MODE_TRIANGLE = 10;
   static final int MODE_UNION = 11;
   static final int MODE_RING = 12;
   static final int MAX_BOXES = 1024;
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(id("pipeline/canvas"))
      .withVertexShader(id("core/canvas"))
      .withFragmentShader(id("core/canvas"))
      .withUniform("OverlayInfo", UniformType.UNIFORM_BUFFER)
      .withUniform("CanvasBoxes", UniformType.UNIFORM_BUFFER)
      .withSampler("Sampler0")
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
      .withCull(false)
      .withVertexFormat(FORMAT, Mode.QUADS)
      .build();
   private static boolean enabled = true;
   private static boolean unavailableReported;
   private static Canvas2D.Batch current;
   private static float ratio = 1.0F;
   private static float[] matrix = new float[384];
   private static int level;
   private static float[] clips = new float[576];
   private static int clipLevel;
   private static final float NO_CLIP = 1.0E7F;
   private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
   private static float[] unionBoxes = new float[256];
   private static int[] unionParent = new int[64];
   private static int[] unionMembers = new int[64];
   public static final int MAX_BLUR_REGIONS = 128;
   private static int layerDepth;
   private static float layerMinX;
   private static float layerMinY;
   private static float layerMaxX;
   private static float layerMaxY;
   private static Canvas2D.Batch outerBatch;
   private static float[] outerMatrix;
   private static int outerLevel;
   private static float[] outerClips;
   private static int outerClipLevel;
   private static int outerLayerDepth;
   private static GpuBuffer info;
   private static GpuBuffer emptyBoxes;
   private static final ByteBuffer INFO_STAGING = MemoryUtil.memAlloc(16);
   private static float infoWidth = Float.NaN;
   private static float infoHeight;
   private static float infoRatio;
   private static TextureTarget layerTarget;
   private static int drawnQuads;
   private static int drawnRuns;
   private static int drawnPasses;
   private static boolean layerTargetRefusalReported;

   private Canvas2D() {
   }

   private static VertexFormatElement element(Type type, boolean normalized, int count) {
      for (int id = 31; id >= 0; id--) {
         if (VertexFormatElement.byId(id) == null) {
            return VertexFormatElement.register(id, 0, type, normalized, count);
         }
      }

      throw new IllegalStateException("no free vertex format element id for the canvas");
   }

   private static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath("ashfall", path);
   }

   public static boolean enabled() {
      return enabled;
   }

   public static boolean toggle() {
      enabled = !enabled;
      return enabled;
   }

   public static boolean ready() {
      if (!enabled) {
         return false;
      } else {
         GpuDevice device = RenderSystem.getDevice();
         if (!device.precompilePipeline(PIPELINE, EmbeddedShaderSource.JAR).isValid()) {
            if (!unavailableReported) {
               unavailableReported = true;
               Logger.error("canvas unavailable, pipeline=" + PIPELINE.getLocation() + " did not compile (see the shader errors above); the HUD is not drawn");
            }

            return false;
         } else {
            return true;
         }
      }
   }

   public static boolean recording() {
      return current != null;
   }

   public static Canvas2D.Batch current() {
      return current;
   }

   public static void begin(Canvas2D.Batch batch, float width, float height, float pixelsPerUnit) {
      if (current != null) {
         throw new IllegalStateException("canvas already recording " + current.label);
      } else {
         batch.reset(width, height, pixelsPerUnit);
         current = batch;
         ratio = pixelsPerUnit;
         level = 0;
         matrix[0] = 1.0F;
         matrix[1] = 0.0F;
         matrix[2] = 0.0F;
         matrix[3] = 1.0F;
         matrix[4] = 0.0F;
         matrix[5] = 0.0F;
         clipLevel = 0;
         clips[0] = -1.0E7F;
         clips[1] = -1.0E7F;
         clips[2] = 1.0E7F;
         clips[3] = 1.0E7F;
         clips[4] = 0.0F;
         clips[5] = 0.0F;
         clips[6] = 0.0F;
         clips[7] = 0.0F;
         clips[8] = 0.0F;
         layerDepth = 0;
      }
   }

   public static Canvas2D.Batch end() {
      Canvas2D.Batch done = current;
      if (done == null) {
         return null;
      } else {
         while (layerDepth > 0) {
            endLayer();
         }

         current = null;
         return done;
      }
   }

   public static float pixelsPerUnit() {
      return ratio;
   }

   public static void save() {
      if ((level + 1) * 6 >= matrix.length) {
         matrix = Arrays.copyOf(matrix, matrix.length * 2);
      }

      int from = level * 6;
      int to = from + 6;
      System.arraycopy(matrix, from, matrix, to, 6);
      level++;
   }

   public static void restore() {
      if (level > 0) {
         level--;
      }
   }

   public static void translate(float dx, float dy) {
      int m = level * 6;
      matrix[m + 4] = matrix[m + 4] + (matrix[m] * dx + matrix[m + 2] * dy);
      matrix[m + 5] = matrix[m + 5] + (matrix[m + 1] * dx + matrix[m + 3] * dy);
   }

   public static void scale(float sx, float sy) {
      int m = level * 6;
      matrix[m] = matrix[m] * sx;
      matrix[m + 1] = matrix[m + 1] * sx;
      matrix[m + 2] = matrix[m + 2] * sy;
      matrix[m + 3] = matrix[m + 3] * sy;
   }

   public static void rotate(float degrees) {
      double radians = Math.toRadians(degrees);
      float cos = (float)Math.cos(radians);
      float sin = (float)Math.sin(radians);
      int m = level * 6;
      float a = matrix[m];
      float b = matrix[m + 1];
      float c = matrix[m + 2];
      float d = matrix[m + 3];
      matrix[m] = a * cos + c * sin;
      matrix[m + 1] = b * cos + d * sin;
      matrix[m + 2] = -a * sin + c * cos;
      matrix[m + 3] = -b * sin + d * cos;
   }

   public static float[] transform() {
      return Arrays.copyOfRange(matrix, level * 6, level * 6 + 6);
   }

   public static float scaleX() {
      int m = level * 6;
      return (float)Math.sqrt(matrix[m] * matrix[m] + matrix[m + 1] * matrix[m + 1]);
   }

   public static float scaleY() {
      int m = level * 6;
      return (float)Math.sqrt(matrix[m + 2] * matrix[m + 2] + matrix[m + 3] * matrix[m + 3]);
   }

   public static boolean rotated() {
      int m = level * 6;
      return Math.abs(matrix[m + 1]) > 1.0E-5F || Math.abs(matrix[m + 2]) > 1.0E-5F;
   }

   private static float mapX(float x, float y) {
      int m = level * 6;
      return matrix[m] * x + matrix[m + 2] * y + matrix[m + 4];
   }

   private static float mapY(float x, float y) {
      int m = level * 6;
      return matrix[m + 1] * x + matrix[m + 3] * y + matrix[m + 5];
   }

   private static void pushClipState() {
      if ((clipLevel + 1) * 9 >= clips.length) {
         clips = Arrays.copyOf(clips, clips.length * 2);
      }

      System.arraycopy(clips, clipLevel * 9, clips, clipLevel * 9 + 9, 9);
      clipLevel++;
   }

   public static void pushClip(float x, float y, float width, float height) {
      pushClipState();
      intersectClip(x, y, width, height);
   }

   public static void pushClipRound(float x, float y, float width, float height, float radius) {
      pushClipState();
      intersectClip(x, y, width, height);
      if (radius > 0.0F && !rotated()) {
         int c = clipLevel * 9;
         float x0 = mapX(x, y);
         float y0 = mapY(x, y);
         float x1 = mapX(x + width, y + height);
         float y1 = mapY(x + width, y + height);
         clips[c + 4] = Math.min(x0, x1);
         clips[c + 5] = Math.min(y0, y1);
         clips[c + 6] = Math.max(x0, x1);
         clips[c + 7] = Math.max(y0, y1);
         clips[c + 8] = radius * Math.min(scaleX(), scaleY());
      }
   }

   private static void intersectClip(float x, float y, float width, float height) {
      float ax = mapX(x, y);
      float ay = mapY(x, y);
      float bx = mapX(x + width, y);
      float by = mapY(x + width, y);
      float cx = mapX(x + width, y + height);
      float cy = mapY(x + width, y + height);
      float dx = mapX(x, y + height);
      float dy = mapY(x, y + height);
      float minX = Math.min(Math.min(ax, bx), Math.min(cx, dx));
      float maxX = Math.max(Math.max(ax, bx), Math.max(cx, dx));
      float minY = Math.min(Math.min(ay, by), Math.min(cy, dy));
      float maxY = Math.max(Math.max(ay, by), Math.max(cy, dy));
      int c = clipLevel * 9;
      clips[c] = Math.max(clips[c], minX);
      clips[c + 1] = Math.max(clips[c + 1], minY);
      clips[c + 2] = Math.min(clips[c + 2], maxX);
      clips[c + 3] = Math.min(clips[c + 3], maxY);
   }

   public static void popClip() {
      if (clipLevel > 0) {
         clipLevel--;
      }
   }

   public static boolean clippedOut() {
      int c = clipLevel * 9;
      return clips[c + 2] <= clips[c] || clips[c + 3] <= clips[c + 1];
   }

   static int rgba(int argb) {
      int r = argb >> 16 & 0xFF;
      int g = argb >> 8 & 0xFF;
      int b = argb & 0xFF;
      int a = argb >>> 24;
      return LITTLE_ENDIAN ? r | g << 8 | b << 16 | a << 24 : r << 24 | g << 16 | b << 8 | a;
   }

   private static float packRG(int argb) {
      return (argb >> 16 & 0xFF) * 256.0F + (argb >> 8 & 0xFF);
   }

   private static float packBA(int argb) {
      return (argb & 0xFF) * 256.0F + (argb >>> 24);
   }

   private static long quadStart(GpuTextureView texture) {
      return quadStart(texture, false);
   }

   private static long quadStart(GpuTextureView texture, boolean nearest) {
      Canvas2D.Batch batch = current;
      batch.reserve(QUAD);
      Canvas2D.Op last = batch.ops.isEmpty() ? null : (Canvas2D.Op)batch.ops.get(batch.ops.size() - 1);
      if (last == null || last.kind != 0 || last.texture != texture || last.nearest != nearest) {
         last = new Canvas2D.Op(0, texture, batch.quads, 0.0F);
         last.nearest = nearest;
         batch.ops.add(last);
      }

      last.quads++;
      long at = batch.address + batch.used;
      batch.used = batch.used + QUAD;
      batch.quads++;
      return at;
   }

   private static void vertex(
      long at,
      float x,
      float y,
      int rgba,
      float u,
      float v,
      float lx,
      float ly,
      float hw,
      float hh,
      float p0,
      float p1,
      int mode,
      float pixel,
      float clipRadiusOverride
   ) {
      int c = clipLevel * 9;
      if (layerDepth > 0) {
         grow(x, y);
      }

      MemoryUtil.memPutFloat(at, x);
      MemoryUtil.memPutFloat(at + 4L, y);
      MemoryUtil.memPutFloat(at + 8L, clipRadiusOverride >= 0.0F ? clipRadiusOverride : clips[c + 8]);
      MemoryUtil.memPutInt(at + 12L, rgba);
      MemoryUtil.memPutFloat(at + 16L, u);
      MemoryUtil.memPutFloat(at + 20L, v);
      MemoryUtil.memPutFloat(at + 24L, lx);
      MemoryUtil.memPutFloat(at + 28L, ly);
      MemoryUtil.memPutFloat(at + 32L, hw);
      MemoryUtil.memPutFloat(at + 36L, hh);
      MemoryUtil.memPutFloat(at + 40L, p0);
      MemoryUtil.memPutFloat(at + 44L, p1);
      MemoryUtil.memPutFloat(at + 48L, mode);
      MemoryUtil.memPutFloat(at + 52L, pixel);
      MemoryUtil.memPutFloat(at + 56L, clips[c]);
      MemoryUtil.memPutFloat(at + 60L, clips[c + 1]);
      MemoryUtil.memPutFloat(at + 64L, clips[c + 2]);
      MemoryUtil.memPutFloat(at + 68L, clips[c + 3]);
      MemoryUtil.memPutFloat(at + 72L, clips[c + 4]);
      MemoryUtil.memPutFloat(at + 76L, clips[c + 5]);
      MemoryUtil.memPutFloat(at + 80L, clips[c + 6]);
      MemoryUtil.memPutFloat(at + 84L, clips[c + 7]);
   }

   private static void shapeQuad(float cx, float cy, float hw, float hh, float grow, int argb, float p0, float p1, int mode, boolean scaleP0, boolean scaleP1) {
      float sx = scaleX();
      float sy = scaleY();
      if (!(sx <= 0.0F) && !(sy <= 0.0F)) {
         float s = Math.min(sx, sy);
         float ex = hw + grow;
         float ey = hh + grow;
         float pixel = 1.0F / ratio;
         int rgba = rgba(argb);
         long at = quadStart(null);
         float lhw = hw * sx;
         float lhh = hh * sy;
         float q0 = scaleP0 ? p0 * s : p0;
         float q1 = scaleP1 ? p1 * s : p1;
         corner(at, cx - ex, cy - ey, -ex * sx, -ey * sy, rgba, lhw, lhh, q0, q1, mode, pixel);
         corner(at + VERTEX, cx + ex, cy - ey, ex * sx, -ey * sy, rgba, lhw, lhh, q0, q1, mode, pixel);
         corner(at + 2L * VERTEX, cx + ex, cy + ey, ex * sx, ey * sy, rgba, lhw, lhh, q0, q1, mode, pixel);
         corner(at + 3L * VERTEX, cx - ex, cy + ey, -ex * sx, ey * sy, rgba, lhw, lhh, q0, q1, mode, pixel);
      }
   }

   private static void corner(long at, float x, float y, float lx, float ly, int rgba, float hw, float hh, float p0, float p1, int mode, float pixel) {
      vertex(at, mapX(x, y), mapY(x, y), rgba, 0.0F, 0.0F, lx, ly, hw, hh, p0, p1, mode, pixel, -1.0F);
   }

   private static float margin() {
      return 1.5F / (ratio * Math.max(0.001F, Math.min(scaleX(), scaleY())));
   }

   public static void fillRect(float x, float y, float width, float height, float radius, int argb) {
      if (current != null && !(width <= 0.0F) && !(height <= 0.0F) && argb >>> 24 != 0 && !clippedOut()) {
         shapeQuad(x + width * 0.5F, y + height * 0.5F, width * 0.5F, height * 0.5F, margin(), argb, radius, 0.0F, 0, true, false);
      }
   }

   public static void fillRects(float[] rects, float radius, int argb) {
      if (current != null && rects != null && rects.length >= 4 && argb >>> 24 != 0 && !clippedOut()) {
         int n = rects.length / 4;
         if (n != 1 && !rotated()) {
            if (unionBoxes.length < n * 4) {
               unionBoxes = new float[n * 4];
               unionParent = new int[n];
               unionMembers = new int[n];
            }

            float[] boxes = unionBoxes;
            int[] parent = unionParent;

            for (int i = 0; i < n; parent[i] = i++) {
               float x = rects[i * 4];
               float y = rects[i * 4 + 1];
               float w = rects[i * 4 + 2];
               float h = rects[i * 4 + 3];
               float x0 = mapX(x, y);
               float y0 = mapY(x, y);
               float x1 = mapX(x + w, y + h);
               float y1 = mapY(x + w, y + h);
               boxes[i * 4] = Math.min(x0, x1);
               boxes[i * 4 + 1] = Math.min(y0, y1);
               boxes[i * 4 + 2] = Math.max(x0, x1);
               boxes[i * 4 + 3] = Math.max(y0, y1);
            }

            float slack = 2.0F / ratio;

            for (int i = 0; i < n; i++) {
               for (int j = i + 1; j < n; j++) {
                  if (!(boxes[i * 4] - slack > boxes[j * 4 + 2])
                     && !(boxes[j * 4] - slack > boxes[i * 4 + 2])
                     && !(boxes[i * 4 + 1] - slack > boxes[j * 4 + 3])
                     && !(boxes[j * 4 + 1] - slack > boxes[i * 4 + 3])) {
                     int a = unionRoot(parent, i);
                     int b = unionRoot(parent, j);
                     if (a != b) {
                        parent[Math.max(a, b)] = Math.min(a, b);
                     }
                  }
               }
            }

            for (int root = 0; root < n; root++) {
               if (unionRoot(parent, root) == root) {
                  int count = 0;

                  for (int i = root; i < n; i++) {
                     if (unionRoot(parent, i) == root) {
                        unionMembers[count++] = i;
                     }
                  }

                  int seams = count == 1 ? 0 : seams(boxes, unionMembers, count, null, 0);
                  if (count != 1 && current.reserveBoxes(count + seams)) {
                     unionQuad(boxes, unionMembers, count, radius, argb);
                  } else {
                     for (int m = 0; m < count; m++) {
                        int ix = unionMembers[m];
                        fillRect(rects[ix * 4], rects[ix * 4 + 1], rects[ix * 4 + 2], rects[ix * 4 + 3], radius, argb);
                     }
                  }
               }
            }
         } else {
            for (int ix = 0; ix < n; ix++) {
               fillRect(rects[ix * 4], rects[ix * 4 + 1], rects[ix * 4 + 2], rects[ix * 4 + 3], radius, argb);
            }
         }
      }
   }

   private static int seams(float[] boxes, int[] members, int count, float[] into, int at) {
      float s = 1.0F / ratio;
      int seams = 0;

      for (int m = 0; m < count; m++) {
         int i = members[m] * 4;

         for (int k = m + 1; k < count; k++) {
            int j = members[k] * 4;
            float ox = Math.min(boxes[i + 2], boxes[j + 2]) - Math.max(boxes[i], boxes[j]);
            float oy = Math.min(boxes[i + 3], boxes[j + 3]) - Math.max(boxes[i + 1], boxes[j + 1]);
            if (!(ox < -0.001F) && !(oy < -0.001F)) {
               boolean thinX = ox < 2.0F * s && oy > 0.0F;
               boolean thinY = oy < 2.0F * s && ox > 0.0F;
               if (thinX || thinY) {
                  if (into != null) {
                     int w = (at + seams) * 4;
                     if (thinX) {
                        float edge = (Math.max(boxes[i], boxes[j]) + Math.min(boxes[i + 2], boxes[j + 2])) * 0.5F;
                        into[w] = edge - s;
                        into[w + 1] = Math.max(boxes[i + 1], boxes[j + 1]);
                        into[w + 2] = edge + s;
                        into[w + 3] = Math.min(boxes[i + 3], boxes[j + 3]);
                     } else {
                        float edge = (Math.max(boxes[i + 1], boxes[j + 1]) + Math.min(boxes[i + 3], boxes[j + 3])) * 0.5F;
                        into[w] = Math.max(boxes[i], boxes[j]);
                        into[w + 1] = edge - s;
                        into[w + 2] = Math.min(boxes[i + 2], boxes[j + 2]);
                        into[w + 3] = edge + s;
                     }
                  }

                  seams++;
               }
            }
         }
      }

      return seams;
   }

   private static int unionRoot(int[] parent, int i) {
      while (parent[i] != i) {
         parent[i] = parent[parent[i]];
         i = parent[i];
      }

      return i;
   }

   private static void unionQuad(float[] boxes, int[] members, int count, float radius, int argb) {
      Canvas2D.Batch batch = current;
      int first = batch.boxCount;
      float minX = Float.MAX_VALUE;
      float minY = Float.MAX_VALUE;
      float maxX = -Float.MAX_VALUE;
      float maxY = -Float.MAX_VALUE;

      for (int m = 0; m < count; m++) {
         int i = members[m];
         int at = (first + m) * 4;
         batch.boxes[at] = boxes[i * 4];
         batch.boxes[at + 1] = boxes[i * 4 + 1];
         batch.boxes[at + 2] = boxes[i * 4 + 2];
         batch.boxes[at + 3] = boxes[i * 4 + 3];
         minX = Math.min(minX, boxes[i * 4]);
         minY = Math.min(minY, boxes[i * 4 + 1]);
         maxX = Math.max(maxX, boxes[i * 4 + 2]);
         maxY = Math.max(maxY, boxes[i * 4 + 3]);
      }

      count += seams(boxes, members, count, batch.boxes, first + count);
      batch.boxCount += count;
      float r = radius * Math.min(scaleX(), scaleY());
      float grow = 1.5F / ratio;
      float pixel = 1.0F / ratio;
      int rgba = rgba(argb);
      long at = quadStart(null);
      vertex(at, minX - grow, minY - grow, rgba, 0.0F, 0.0F, 0.0F, 0.0F, r, 0.0F, first, count, 11, pixel, -1.0F);
      vertex(at + VERTEX, maxX + grow, minY - grow, rgba, 0.0F, 0.0F, 0.0F, 0.0F, r, 0.0F, first, count, 11, pixel, -1.0F);
      vertex(at + 2L * VERTEX, maxX + grow, maxY + grow, rgba, 0.0F, 0.0F, 0.0F, 0.0F, r, 0.0F, first, count, 11, pixel, -1.0F);
      vertex(at + 3L * VERTEX, minX - grow, maxY + grow, rgba, 0.0F, 0.0F, 0.0F, 0.0F, r, 0.0F, first, count, 11, pixel, -1.0F);
   }

   public static void fillRectSnapped(float x, float y, float width, float height, int argb) {
      if (current != null && !(width <= 0.0F) && !(height <= 0.0F) && argb >>> 24 != 0 && !clippedOut()) {
         if (rotated()) {
            fillRect(x, y, width, height, 0.0F, argb);
         } else {
            float x0 = Math.round(mapX(x, y) * ratio) / ratio;
            float y0 = Math.round(mapY(x, y) * ratio) / ratio;
            float x1 = Math.round(mapX(x + width, y + height) * ratio) / ratio;
            float y1 = Math.round(mapY(x + width, y + height) * ratio) / ratio;
            float left = Math.min(x0, x1);
            float right = Math.max(x0, x1);
            float top = Math.min(y0, y1);
            float bottom = Math.max(y0, y1);
            if (!(right <= left) && !(bottom <= top)) {
               float grow = 1.0F / ratio;
               float cx = (left + right) * 0.5F;
               float cy = (top + bottom) * 0.5F;
               float hw = (right - left) * 0.5F + grow;
               float hh = (bottom - top) * 0.5F + grow;
               float pixel = 1.0F / ratio;
               int rgba = rgba(argb);
               long at = quadStart(null);
               vertex(at, left, top, rgba, 0.0F, 0.0F, left - cx, top - cy, hw, hh, 0.0F, 0.0F, 0, pixel, -1.0F);
               vertex(at + VERTEX, right, top, rgba, 0.0F, 0.0F, right - cx, top - cy, hw, hh, 0.0F, 0.0F, 0, pixel, -1.0F);
               vertex(at + 2L * VERTEX, right, bottom, rgba, 0.0F, 0.0F, right - cx, bottom - cy, hw, hh, 0.0F, 0.0F, 0, pixel, -1.0F);
               vertex(at + 3L * VERTEX, left, bottom, rgba, 0.0F, 0.0F, left - cx, bottom - cy, hw, hh, 0.0F, 0.0F, 0, pixel, -1.0F);
            }
         }
      }
   }

   public static void strokeRect(float x, float y, float width, float height, float thickness, float radius, int argb) {
      if (current != null && !(width <= 0.0F) && !(height <= 0.0F) && !(thickness <= 0.0F) && argb >>> 24 != 0 && !clippedOut()) {
         shapeQuad(x + width * 0.5F, y + height * 0.5F, width * 0.5F, height * 0.5F, margin() + thickness * 0.5F, argb, radius, thickness, 1, true, true);
      }
   }

   public static void circle(float cx, float cy, float radius, int argb) {
      if (current != null && !(radius <= 0.0F) && argb >>> 24 != 0 && !clippedOut()) {
         shapeQuad(cx, cy, radius, radius, margin(), argb, radius, 0.0F, 0, true, false);
      }
   }

   public static void ring(float cx, float cy, float radius, float thickness, int argb) {
      if (current != null && !(radius <= 0.0F) && !(thickness <= 0.0F) && argb >>> 24 != 0 && !clippedOut()) {
         shapeQuad(cx, cy, radius, radius, margin() + thickness * 0.5F, argb, radius, thickness, 1, true, true);
      }
   }

   public static void line(float x1, float y1, float x2, float y2, float thickness, int argb) {
      capsule(x1, y1, x2, y2, thickness, 0.0F, argb, 2, false);
   }

   public static void buttLine(float x1, float y1, float x2, float y2, float thickness, int argb) {
      capsule(x1, y1, x2, y2, thickness, 0.0F, argb, 2, true);
   }

   public static void glowLine(float x1, float y1, float x2, float y2, float thickness, float sigma, int argb) {
      capsule(x1, y1, x2, y2, thickness, sigma, argb, 8, false);
   }

   public static void buttGlowLine(float x1, float y1, float x2, float y2, float thickness, float sigma, int argb) {
      capsule(x1, y1, x2, y2, thickness, sigma, argb, 8, true);
   }

   private static void capsule(float x1, float y1, float x2, float y2, float thickness, float sigma, int argb, int mode, boolean butt) {
      if (current != null && !(thickness <= 0.0F) && argb >>> 24 != 0 && !clippedOut()) {
         float dx = x2 - x1;
         float dy = y2 - y1;
         float length = (float)Math.sqrt(dx * dx + dy * dy);
         float ux = length < 1.0E-6F ? 1.0F : dx / length;
         float uy = length < 1.0E-6F ? 0.0F : dy / length;
         float sx = scaleX();
         float sy = scaleY();
         float s = Math.min(sx, sy);
         float reach = thickness * 0.5F + margin() + sigma * 3.0F;
         float half = length * 0.5F;
         float mx = (x1 + x2) * 0.5F;
         float my = (y1 + y2) * 0.5F;
         float pixel = 1.0F / ratio;
         int rgba = rgba(argb);
         long at = quadStart(null);
         float lhw = half * s;
         float p0 = butt ? 1.0F : 0.0F;
         float p1 = thickness * s;
         float sig = sigma * s;
         float ax = half + reach;
         capsuleCorner(at, mx, my, ux, uy, -ax, -reach, rgba, lhw, sig, p0, p1, mode, pixel, s);
         capsuleCorner(at + VERTEX, mx, my, ux, uy, ax, -reach, rgba, lhw, sig, p0, p1, mode, pixel, s);
         capsuleCorner(at + 2L * VERTEX, mx, my, ux, uy, ax, reach, rgba, lhw, sig, p0, p1, mode, pixel, s);
         capsuleCorner(at + 3L * VERTEX, mx, my, ux, uy, -ax, reach, rgba, lhw, sig, p0, p1, mode, pixel, s);
      }
   }

   private static void capsuleCorner(
      long at,
      float mx,
      float my,
      float ux,
      float uy,
      float along,
      float across,
      int rgba,
      float lhw,
      float sigma,
      float p0,
      float p1,
      int mode,
      float pixel,
      float s
   ) {
      float x = mx + ux * along - uy * across;
      float y = my + uy * along + ux * across;
      vertex(at, mapX(x, y), mapY(x, y), rgba, 0.0F, 0.0F, along * s, across * s, lhw, sigma, p0, p1, mode, pixel, -1.0F);
   }

   public static void polygon(float[] xy, int count, int argb) {
      if (current != null && count >= 3 && argb >>> 24 != 0 && !clippedOut()) {
         if (count == 3) {
            triangle(xy[0], xy[1], xy[2], xy[3], xy[4], xy[5], 0, argb);
         } else {
            int[] triangles = EarClip.triangulate(xy, count);
            if (triangles != null) {
               for (int t = 0; t + 2 < triangles.length; t += 3) {
                  int a = triangles[t];
                  int b = triangles[t + 1];
                  int c = triangles[t + 2];
                  int hard = (outlineEdge(a, b, count) ? 0 : 1) | (outlineEdge(b, c, count) ? 0 : 2) | (outlineEdge(c, a, count) ? 0 : 4);
                  triangle(xy[a * 2], xy[a * 2 + 1], xy[b * 2], xy[b * 2 + 1], xy[c * 2], xy[c * 2 + 1], hard, argb);
               }
            }
         }
      }
   }

   public static void areaFade(float[] xy, int count, float floorY, float topY, int topArgb, float bottomY, int bottomArgb) {
      if (current != null && count >= 2 && (topArgb | bottomArgb) >>> 24 != 0 && !clippedOut()) {
         float fadeTop = mapY(xy[0], topY);
         float fadeBottom = mapY(xy[0], bottomY);
         float floor = mapY(xy[0], floorY);
         float m = 1.5F / ratio;
         float pixel = 1.0F / ratio;
         float ax = mapX(xy[0], xy[1]);
         float ay = mapY(xy[0], xy[1]);

         for (int i = 1; i < count; i++) {
            float bx = mapX(xy[i * 2], xy[i * 2 + 1]);
            float by = mapY(xy[i * 2], xy[i * 2 + 1]);
            if (bx > ax) {
               float dx = bx - ax;
               float dy = by - ay;
               float length = (float)Math.sqrt(dx * dx + dy * dy);
               float ux = dx / length;
               float uy = dy / length;
               float far = 4096.0F;
               float pax = ax - ux * far;
               float pay = ay - uy * far;
               float pbx = bx + ux * far;
               float pby = by + uy * far;
               float mx = (ax + bx) * 0.5F;
               float my = (ay + by) * 0.5F;
               float pcx = mx - uy * far * 2.0F;
               float pcy = my + ux * far * 2.0F;
               float top = Math.min(ay, by) - m;
               if (top < floor) {
                  int topColour = rgba(fade(top, fadeTop, topArgb, fadeBottom, bottomArgb));
                  int floorColour = rgba(fade(floor, fadeTop, topArgb, fadeBottom, bottomArgb));
                  long at = quadStart(null);
                  triangleCorner(at, ax, top, topColour, pax, pay, pbx, pby, pcx, pcy, 6, pixel);
                  triangleCorner(at + VERTEX, bx, top, topColour, pax, pay, pbx, pby, pcx, pcy, 6, pixel);
                  triangleCorner(at + 2L * VERTEX, bx, floor, floorColour, pax, pay, pbx, pby, pcx, pcy, 6, pixel);
                  triangleCorner(at + 3L * VERTEX, ax, floor, floorColour, pax, pay, pbx, pby, pcx, pcy, 6, pixel);
               }
            }

            ax = bx;
            ay = by;
         }
      }
   }

   public static int fade(float y, float y0, int argb0, float y1, int argb1) {
      if (argb0 != argb1 && y1 != y0) {
         float t = (y - y0) / (y1 - y0);
         int out = 0;

         for (int shift = 24; shift >= 0; shift -= 8) {
            float from = argb0 >>> shift & 0xFF;
            float to = argb1 >>> shift & 0xFF;
            int channel = Math.round(from + (to - from) * t);
            out |= Math.max(0, Math.min(255, channel)) << shift;
         }

         return out;
      } else {
         return argb0;
      }
   }

   private static boolean outlineEdge(int i, int j, int count) {
      return (i + 1) % count == j || (j + 1) % count == i;
   }

   private static void triangle(float ax, float ay, float bx, float by, float cx, float cy, int hard, int argb) {
      float gax = mapX(ax, ay);
      float gay = mapY(ax, ay);
      float gbx = mapX(bx, by);
      float gby = mapY(bx, by);
      float gcx = mapX(cx, cy);
      float gcy = mapY(cx, cy);
      float m = 1.5F / ratio;
      float minX = Math.min(gax, Math.min(gbx, gcx)) - m;
      float maxX = Math.max(gax, Math.max(gbx, gcx)) + m;
      float minY = Math.min(gay, Math.min(gby, gcy)) - m;
      float maxY = Math.max(gay, Math.max(gby, gcy)) + m;
      int rgba = rgba(argb);
      float pixel = 1.0F / ratio;
      long at = quadStart(null);
      triangleCorner(at, minX, minY, rgba, gax, gay, gbx, gby, gcx, gcy, hard, pixel);
      triangleCorner(at + VERTEX, maxX, minY, rgba, gax, gay, gbx, gby, gcx, gcy, hard, pixel);
      triangleCorner(at + 2L * VERTEX, maxX, maxY, rgba, gax, gay, gbx, gby, gcx, gcy, hard, pixel);
      triangleCorner(at + 3L * VERTEX, minX, maxY, rgba, gax, gay, gbx, gby, gcx, gcy, hard, pixel);
   }

   private static void triangleCorner(long at, float x, float y, int rgba, float ax, float ay, float bx, float by, float cx, float cy, int hard, float pixel) {
      vertex(at, x, y, rgba, bx, by, x, y, ax, ay, cx, cy, 10, pixel, hard);
   }

   public static void linearGradient(float x, float y, float width, float height, float x0, float y0, float x1, float y1, int[] colours, float[] stops) {
      if (current != null && !(width <= 0.0F) && !(height <= 0.0F) && colours != null && colours.length >= 2 && !clippedOut()) {
         float dx = x1 - x0;
         float dy = y1 - y0;
         float length = (float)Math.sqrt(dx * dx + dy * dy);
         if (length < 1.0E-6F) {
            fillRect(x, y, width, height, 0.0F, colours[colours.length - 1]);
         } else {
            float ux = dx / length;
            float uy = dy / length;
            float reach = 0.0F;
            float tMin = Float.MAX_VALUE;
            float tMax = -Float.MAX_VALUE;
            float[] cornersX = new float[]{x, x + width, x + width, x};
            float[] cornersY = new float[]{y, y, y + height, y + height};

            for (int i = 0; i < 4; i++) {
               float px = cornersX[i] - x0;
               float py = cornersY[i] - y0;
               float t = px * ux + py * uy;
               float n = Math.abs(-px * uy + py * ux);
               tMin = Math.min(tMin, t);
               tMax = Math.max(tMax, t);
               reach = Math.max(reach, n);
            }

            int n = colours.length;
            pushClip(x, y, width, height);

            try {
               float previousT = tMin;
               int previousColour = colours[0];

               for (int i = 0; i < n; i++) {
                  float s = stops == null ? (float)i / (n - 1) : Math.max(0.0F, Math.min(1.0F, stops[i]));
                  float t = s * length;
                  if (i == 0) {
                     if (t > tMin) {
                        strip(x0, y0, ux, uy, tMin, t, reach, colours[0], colours[0]);
                     }
                  } else if (t > previousT) {
                     strip(x0, y0, ux, uy, previousT, t, reach, previousColour, colours[i]);
                  }

                  previousT = Math.max(previousT, t);
                  previousColour = colours[i];
               }

               if (tMax > previousT) {
                  strip(x0, y0, ux, uy, previousT, tMax, reach, previousColour, previousColour);
               }
            } finally {
               popClip();
            }
         }
      }
   }

   private static void strip(float x0, float y0, float ux, float uy, float t0, float t1, float reach, int from, int to) {
      float length = t1 - t0;
      if (!(length <= 0.0F)) {
         float sx = mapScaleAlong(ux, uy);
         float pixel = 1.0F / ratio;
         int rgba = rgba(from);
         float u = packRG(to);
         float v = packBA(to);
         long at = quadStart(null);
         float r = reach + 1.0F;
         stripCorner(at, x0, y0, ux, uy, t0, -r, rgba, u, v, 0.0F, length * sx, pixel);
         stripCorner(at + VERTEX, x0, y0, ux, uy, t1, -r, rgba, u, v, length * sx, length * sx, pixel);
         stripCorner(at + 2L * VERTEX, x0, y0, ux, uy, t1, r, rgba, u, v, length * sx, length * sx, pixel);
         stripCorner(at + 3L * VERTEX, x0, y0, ux, uy, t0, r, rgba, u, v, 0.0F, length * sx, pixel);
      }
   }

   private static void stripCorner(
      long at, float x0, float y0, float ux, float uy, float t, float n, int rgba, float u, float v, float lx, float length, float pixel
   ) {
      float x = x0 + ux * t - uy * n;
      float y = y0 + uy * t + ux * n;
      vertex(at, mapX(x, y), mapY(x, y), rgba, u, v, lx, 0.0F, 0.0F, 0.0F, length, 0.0F, 4, pixel, -1.0F);
   }

   private static float mapScaleAlong(float ux, float uy) {
      int m = level * 6;
      float tx = matrix[m] * ux + matrix[m + 2] * uy;
      float ty = matrix[m + 1] * ux + matrix[m + 3] * uy;
      return (float)Math.sqrt(tx * tx + ty * ty);
   }

   public static void radialGradient(float x, float y, float width, float height, float centreX, float centreY, float radius, int[] colours, float[] stops) {
      if (current != null && !(width <= 0.0F) && !(height <= 0.0F) && !(radius <= 0.0F) && colours != null && colours.length >= 2 && !clippedOut()) {
         int n = colours.length;
         pushClip(x, y, width, height);

         try {
            float far = 0.0F;
            float[] cornersX = new float[]{x, x + width, x + width, x};
            float[] cornersY = new float[]{y, y, y + height, y + height};

            for (int i = 0; i < 4; i++) {
               float px = cornersX[i] - centreX;
               float py = cornersY[i] - centreY;
               far = Math.max(far, (float)Math.sqrt(px * px + py * py));
            }

            float previousR = 0.0F;
            int previousColour = colours[0];

            for (int i = 0; i < n; i++) {
               float s = stops == null ? (float)i / (n - 1) : Math.max(0.0F, Math.min(1.0F, stops[i]));
               float r = s * radius;
               if (i == 0) {
                  if (r > 0.0F) {
                     ringPiece(centreX, centreY, 0.0F, r, colours[0], colours[0]);
                  }
               } else if (r > previousR) {
                  ringPiece(centreX, centreY, previousR, r, previousColour, colours[i]);
               }

               previousR = Math.max(previousR, r);
               previousColour = colours[i];
            }

            if (far > previousR) {
               ringPiece(centreX, centreY, previousR, far * 1.01F + 1.0F, previousColour, previousColour);
            }
         } finally {
            popClip();
         }
      }
   }

   private static void ringPiece(float cx, float cy, float r0, float r1, int from, int to) {
      float sx = scaleX();
      float sy = scaleY();
      float s = Math.min(sx, sy);
      float pixel = 1.0F / ratio;
      int rgba = rgba(from);
      float u = packRG(to);
      float v = packBA(to);
      long at = quadStart(null);
      float e = r1 + 1.0F;
      ringCorner(at, cx - e, cy - e, -e, -e, rgba, u, v, r0, r1, pixel / s);
      ringCorner(at + VERTEX, cx + e, cy - e, e, -e, rgba, u, v, r0, r1, pixel / s);
      ringCorner(at + 2L * VERTEX, cx + e, cy + e, e, e, rgba, u, v, r0, r1, pixel / s);
      ringCorner(at + 3L * VERTEX, cx - e, cy + e, -e, e, rgba, u, v, r0, r1, pixel / s);
   }

   private static void ringCorner(long at, float x, float y, float lx, float ly, int rgba, float u, float v, float r0, float r1, float pixel) {
      vertex(at, mapX(x, y), mapY(x, y), rgba, u, v, lx, ly, 0.0F, 0.0F, r0, r1, 5, pixel, -1.0F);
   }

   public static void shadow(float x, float y, float width, float height, float radius, float sigma, int argb) {
      if (current != null && !(width <= 0.0F) && !(height <= 0.0F) && argb >>> 24 != 0 && !clippedOut()) {
         shapeQuad(
            x + width * 0.5F, y + height * 0.5F, width * 0.5F, height * 0.5F, margin() + sigma * 3.0F, argb, radius, Math.max(sigma, 0.001F), 6, true, true
         );
      }
   }

   public static void borderShadow(
      float x, float y, float width, float height, float radius, float sigma, int argb, float cutX, float cutY, float cutW, float cutH, float cutR
   ) {
      if (current != null && !(width <= 0.0F) && !(height <= 0.0F) && argb >>> 24 != 0 && !clippedOut()) {
         if (rotated()) {
            shadow(x, y, width, height, radius, sigma, argb);
         } else {
            pushClipState();
            int c = clipLevel * 9;
            float x0 = mapX(cutX, cutY);
            float y0 = mapY(cutX, cutY);
            float x1 = mapX(cutX + cutW, cutY + cutH);
            float y1 = mapY(cutX + cutW, cutY + cutH);
            clips[c + 4] = Math.min(x0, x1);
            clips[c + 5] = Math.min(y0, y1);
            clips[c + 6] = Math.max(x0, x1);
            clips[c + 7] = Math.max(y0, y1);
            clips[c + 8] = cutR * Math.min(scaleX(), scaleY());

            try {
               shapeQuad(
                  x + width * 0.5F,
                  y + height * 0.5F,
                  width * 0.5F,
                  height * 0.5F,
                  margin() + sigma * 3.0F,
                  argb,
                  radius,
                  Math.max(sigma, 0.001F),
                  7,
                  true,
                  true
               );
            } finally {
               popClip();
            }
         }
      }
   }

   private static void noteSprite(SpriteAtlas$Slot slot) {
      current.sprites.add(slot);
   }

   public static void sprite(SpriteAtlas$Slot slot, int deviceX, int deviceY, int tint, float luminance) {
      if (current != null && slot != null && tint >>> 24 != 0 && !clippedOut()) {
         float x0 = deviceX / ratio;
         float y0 = deviceY / ratio;
         float x1 = (deviceX + slot.width()) / ratio;
         float y1 = (deviceY + slot.height()) / ratio;
         spriteQuad(x0, y0, x1, y1, slot, tint, luminance);
      }
   }

   public static void spriteQuad(float x0, float y0, float x1, float y1, SpriteAtlas$Slot slot, int tint, float luminance) {
      if (current != null && slot != null && tint >>> 24 != 0 && !clippedOut()) {
         noteSprite(slot);
         float u0 = slot.x() / 2048.0F;
         float v0 = slot.y() / 2048.0F;
         float u1 = (slot.x() + slot.width()) / 2048.0F;
         float v1 = (slot.y() + slot.height()) / 2048.0F;
         float text = luminance >= 0.0F ? 1.0F : 0.0F;
         float lum = Math.max(0.0F, luminance);
         float pixel = 1.0F / ratio;
         int rgba = rgba(tint);
         long at = quadStart(null);
         vertex(at, x0, y0, rgba, u0, v0, 0.0F, 0.0F, 0.0F, 0.0F, text, lum, 3, pixel, -1.0F);
         vertex(at + VERTEX, x1, y0, rgba, u1, v0, 0.0F, 0.0F, 0.0F, 0.0F, text, lum, 3, pixel, -1.0F);
         vertex(at + 2L * VERTEX, x1, y1, rgba, u1, v1, 0.0F, 0.0F, 0.0F, 0.0F, text, lum, 3, pixel, -1.0F);
         vertex(at + 3L * VERTEX, x0, y1, rgba, u0, v1, 0.0F, 0.0F, 0.0F, 0.0F, text, lum, 3, pixel, -1.0F);
      }
   }

   public static void spriteRect(float x, float y, float width, float height, SpriteAtlas$Slot slot, int tint) {
      if (current != null && slot != null && !(width <= 0.0F) && !(height <= 0.0F) && tint >>> 24 != 0 && !clippedOut()) {
         noteSprite(slot);
         float u0 = slot.x() / 2048.0F;
         float v0 = slot.y() / 2048.0F;
         float u1 = (slot.x() + slot.width()) / 2048.0F;
         float v1 = (slot.y() + slot.height()) / 2048.0F;
         float pixel = 1.0F / ratio;
         int rgba = rgba(tint);
         long at = quadStart(null);
         vertex(at, mapX(x, y), mapY(x, y), rgba, u0, v0, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 3, pixel, -1.0F);
         vertex(at + VERTEX, mapX(x + width, y), mapY(x + width, y), rgba, u1, v0, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 3, pixel, -1.0F);
         vertex(at + 2L * VERTEX, mapX(x + width, y + height), mapY(x + width, y + height), rgba, u1, v1, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 3, pixel, -1.0F);
         vertex(at + 3L * VERTEX, mapX(x, y + height), mapY(x, y + height), rgba, u0, v1, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 3, pixel, -1.0F);
      }
   }

   public static void texturedQuad(GpuTextureView texture, boolean nearest, boolean straight, float[] xy, float[] uv, int tint) {
      if (current != null && texture != null && tint >>> 24 != 0 && !clippedOut()) {
         float pixel = 1.0F / ratio;
         int rgba = rgba(tint);
         float p0 = straight ? 2.0F : 0.0F;
         long at = quadStart(texture, nearest);

         for (int i = 0; i < 4; i++) {
            float x = xy[i * 2];
            float y = xy[i * 2 + 1];
            vertex(at + (long)i * VERTEX, mapX(x, y), mapY(x, y), rgba, uv[i * 2], uv[i * 2 + 1], 0.0F, 0.0F, 0.0F, 0.0F, p0, -1.0F, 3, pixel, -1.0F);
         }
      }
   }

   public static void textureQuad(GpuTextureView texture, float x, float y, float width, float height, int tint) {
      if (current != null && texture != null && !(width <= 0.0F) && !(height <= 0.0F) && tint >>> 24 != 0 && !clippedOut()) {
         float pixel = 1.0F / ratio;
         int rgba = rgba(tint);
         long at = quadStart(texture);
         vertex(at, mapX(x, y), mapY(x, y), rgba, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 3, pixel, -1.0F);
         vertex(at + VERTEX, mapX(x + width, y), mapY(x + width, y), rgba, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 3, pixel, -1.0F);
         vertex(
            at + 2L * VERTEX, mapX(x + width, y + height), mapY(x + width, y + height), rgba, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 3, pixel, -1.0F
         );
         vertex(at + 3L * VERTEX, mapX(x, y + height), mapY(x, y + height), rgba, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 3, pixel, -1.0F);
      }
   }

   public static void targetQuad(GpuTextureView texture, float x, float y, float width, float height, int tint, boolean mask) {
      targetQuad(texture, x, y, width, height, tint, 3, mask ? 1.0F : 0.0F, mask ? 1.0F : -1.0F);
   }

   public static void targetRing(GpuTextureView texture, float x, float y, float width, float height, int tint, float reach) {
      targetQuad(texture, x, y, width, height, tint, 12, reach, 0.0F);
   }

   private static void targetQuad(GpuTextureView texture, float x, float y, float width, float height, int tint, int mode, float p0, float p1) {
      if (current != null && texture != null && !(width <= 0.0F) && !(height <= 0.0F) && tint >>> 24 != 0 && !clippedOut()) {
         float pixel = 1.0F / ratio;
         int rgba = rgba(tint);
         long at = quadStart(texture, true);
         vertex(at, mapX(x, y), mapY(x, y), rgba, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, p0, p1, mode, pixel, -1.0F);
         vertex(at + VERTEX, mapX(x + width, y), mapY(x + width, y), rgba, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, p0, p1, mode, pixel, -1.0F);
         vertex(
            at + 2L * VERTEX, mapX(x + width, y + height), mapY(x + width, y + height), rgba, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, p0, p1, mode, pixel, -1.0F
         );
         vertex(at + 3L * VERTEX, mapX(x, y + height), mapY(x, y + height), rgba, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, p0, p1, mode, pixel, -1.0F);
      }
   }

   public static void tiled(SpriteAtlas$Slot slot, float x, float y, float width, float height, float scale, int tint) {
      if (current != null && slot != null && !(width <= 0.0F) && !(height <= 0.0F) && !(scale <= 0.0F) && tint >>> 24 != 0 && !clippedOut()) {
         noteSprite(slot);
         float u0 = slot.x() / 2048.0F;
         float v0 = slot.y() / 2048.0F;
         float u1 = (slot.x() + slot.width()) / 2048.0F;
         float v1 = (slot.y() + slot.height()) / 2048.0F;
         float tilesX = width / (slot.width() * scale);
         float tilesY = height / (slot.height() * scale);
         float uw = u1 - u0;
         float vh = v1 - v0;
         float pixel = 1.0F / ratio;
         int rgba = rgba(tint);
         pushClipState();
         int c = clipLevel * 9;
         clips[c + 4] = u0;
         clips[c + 5] = v0;
         clips[c + 6] = u1;
         clips[c + 7] = v1;
         clips[c + 8] = 0.0F;

         try {
            long at = quadStart(null);
            vertex(at, mapX(x, y), mapY(x, y), rgba, u0, v0, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 9, pixel, 0.0F);
            vertex(at + VERTEX, mapX(x + width, y), mapY(x + width, y), rgba, u0 + uw * tilesX, v0, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 9, pixel, 0.0F);
            vertex(
               at + 2L * VERTEX,
               mapX(x + width, y + height),
               mapY(x + width, y + height),
               rgba,
               u0 + uw * tilesX,
               v0 + vh * tilesY,
               0.0F,
               0.0F,
               0.0F,
               0.0F,
               0.0F,
               0.0F,
               9,
               pixel,
               0.0F
            );
            vertex(at + 3L * VERTEX, mapX(x, y + height), mapY(x, y + height), rgba, u0, v0 + vh * tilesY, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 9, pixel, 0.0F);
         } finally {
            popClip();
         }
      }
   }

   public static void blurBehind(float x, float y, float width, float height, float radius, float sigma) {
      blurBehind(x, y, width, height, radius, sigma, 0.0F);
   }

   public static void blurBehind(float x, float y, float width, float height, float radius, float sigma, float feather) {
      if (current != null && current.regions.size() < 128) {
         BlurRegion region = mapped(x, y, width, height, radius, sigma, feather);
         if (region != null) {
            current.regions.add(region);
         }
      }
   }

   public static BlurRegion mapped(float x, float y, float width, float height, float radius, float sigma) {
      return mapped(x, y, width, height, radius, sigma, 0.0F);
   }

   public static BlurRegion mapped(float x, float y, float width, float height, float radius, float sigma, float feather) {
      if (current != null && !(width <= 0.0F) && !(height <= 0.0F) && !(sigma <= 0.0F)) {
         float x0 = mapX(x, y);
         float y0 = mapY(x, y);
         float x1 = mapX(x + width, y + height);
         float y1 = mapY(x + width, y + height);
         float s = Math.min(scaleX(), scaleY());
         return new BlurRegion(
            Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0), Math.max(0.0F, radius) * s, sigma * s, Math.max(0.0F, feather) * s
         );
      } else {
         return null;
      }
   }

   public static void beginLayer(float sigma) {
      if (current != null) {
         if (layerDepth == 0) {
            layerMinX = Float.MAX_VALUE;
            layerMinY = Float.MAX_VALUE;
            layerMaxX = -Float.MAX_VALUE;
            layerMaxY = -Float.MAX_VALUE;
         }

         current.ops.add(new Canvas2D.Op(1, null, current.quads, Math.max(0.5F, sigma * Math.min(scaleX(), scaleY()))));
         layerDepth++;
      }
   }

   public static void endLayer() {
      if (current != null && layerDepth != 0) {
         Canvas2D.Op end = new Canvas2D.Op(2, null, current.quads, 0.0F);
         end.minX = layerMinX;
         end.minY = layerMinY;
         end.maxX = layerMaxX;
         end.maxY = layerMaxY;
         current.ops.add(end);
         layerDepth--;
      }
   }

   private static void grow(float x, float y) {
      if (x < layerMinX) {
         layerMinX = x;
      }

      if (x > layerMaxX) {
         layerMaxX = x;
      }

      if (y < layerMinY) {
         layerMinY = y;
      }

      if (y > layerMaxY) {
         layerMaxY = y;
      }
   }

   public static void beginRecording(Canvas2D.Batch picture, float scaleX, float scaleY) {
      if (current == null) {
         throw new IllegalStateException("no frame to record a picture in");
      } else if (outerBatch != null) {
         throw new IllegalStateException("already recording a picture");
      } else {
         outerBatch = current;
         outerMatrix = matrix;
         outerLevel = level;
         outerClips = clips;
         outerClipLevel = clipLevel;
         outerLayerDepth = layerDepth;
         picture.reset(outerBatch.width, outerBatch.height, ratio);
         current = picture;
         matrix = new float[96];
         level = 0;
         matrix[0] = scaleX;
         matrix[3] = scaleY;
         clips = new float[144];
         clipLevel = 0;
         clips[0] = -1.0E7F;
         clips[1] = -1.0E7F;
         clips[2] = 1.0E7F;
         clips[3] = 1.0E7F;
         layerDepth = 0;
      }
   }

   public static void endRecording() {
      if (outerBatch != null) {
         while (layerDepth > 0) {
            endLayer();
         }

         current = outerBatch;
         matrix = outerMatrix;
         level = outerLevel;
         clips = outerClips;
         clipLevel = outerClipLevel;
         layerDepth = outerLayerDepth;
         outerBatch = null;
         outerMatrix = null;
         outerClips = null;
      }
   }

   public static void replay(Canvas2D.Batch recording, float dx, float dy, float alpha) {
      if (current != null && recording != null && recording.quads != 0) {
         Canvas2D.Batch batch = current;
         int bytes = recording.used;
         batch.reserve(bytes);
         int c = clipLevel * 9;
         float cx0 = clips[c];
         float cy0 = clips[c + 1];
         float cx1 = clips[c + 2];
         float cy1 = clips[c + 3];
         boolean rounded = clips[c + 8] > 0.0F;
         long from = recording.address;
         long to = batch.address + batch.used;
         MemoryUtil.memCopy(from, to, bytes);
         int vertices = recording.quads * 4;
         int alphaScale = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 256.0F);
         boolean inLayer = layerDepth > 0;
         int boxBase = batch.boxCount;
         boolean boxesFit = recording.boxCount == 0 || batch.reserveBoxes(recording.boxCount);
         if (boxesFit && recording.boxCount > 0) {
            for (int b = 0; b < recording.boxCount; b++) {
               batch.boxes[(boxBase + b) * 4] = recording.boxes[b * 4] + dx;
               batch.boxes[(boxBase + b) * 4 + 1] = recording.boxes[b * 4 + 1] + dy;
               batch.boxes[(boxBase + b) * 4 + 2] = recording.boxes[b * 4 + 2] + dx;
               batch.boxes[(boxBase + b) * 4 + 3] = recording.boxes[b * 4 + 3] + dy;
            }

            batch.boxCount = batch.boxCount + recording.boxCount;
         }

         for (int i = 0; i < vertices; i++) {
            long at = to + (long)i * VERTEX;
            int mode = (int)(MemoryUtil.memGetFloat(at + 48L) + 0.5F);
            float x = MemoryUtil.memGetFloat(at) + dx;
            float y = MemoryUtil.memGetFloat(at + 4L) + dy;
            if (inLayer) {
               grow(x, y);
            }

            MemoryUtil.memPutFloat(at, x);
            MemoryUtil.memPutFloat(at + 4L, y);
            if (mode == 11) {
               if (boxesFit) {
                  MemoryUtil.memPutFloat(at + 40L, MemoryUtil.memGetFloat(at + 40L) + boxBase);
               } else {
                  MemoryUtil.memPutFloat(at + 44L, 0.0F);
               }
            }

            if (alphaScale < 256) {
               long alphaAt = at + 12L + (LITTLE_ENDIAN ? 3 : 0);
               int a = MemoryUtil.memGetByte(alphaAt) & 255;
               MemoryUtil.memPutByte(alphaAt, (byte)(a * alphaScale >> 8));
            }

            if (mode == 10) {
               MemoryUtil.memPutFloat(at + 16L, MemoryUtil.memGetFloat(at + 16L) + dx);
               MemoryUtil.memPutFloat(at + 20L, MemoryUtil.memGetFloat(at + 20L) + dy);
               MemoryUtil.memPutFloat(at + 24L, MemoryUtil.memGetFloat(at + 24L) + dx);
               MemoryUtil.memPutFloat(at + 28L, MemoryUtil.memGetFloat(at + 28L) + dy);
               MemoryUtil.memPutFloat(at + 32L, MemoryUtil.memGetFloat(at + 32L) + dx);
               MemoryUtil.memPutFloat(at + 36L, MemoryUtil.memGetFloat(at + 36L) + dy);
               MemoryUtil.memPutFloat(at + 40L, MemoryUtil.memGetFloat(at + 40L) + dx);
               MemoryUtil.memPutFloat(at + 44L, MemoryUtil.memGetFloat(at + 44L) + dy);
            }

            MemoryUtil.memPutFloat(at + 56L, Math.max(cx0, MemoryUtil.memGetFloat(at + 56L) + dx));
            MemoryUtil.memPutFloat(at + 60L, Math.max(cy0, MemoryUtil.memGetFloat(at + 60L) + dy));
            MemoryUtil.memPutFloat(at + 64L, Math.min(cx1, MemoryUtil.memGetFloat(at + 64L) + dx));
            MemoryUtil.memPutFloat(at + 68L, Math.min(cy1, MemoryUtil.memGetFloat(at + 68L) + dy));
            if (mode == 7) {
               MemoryUtil.memPutFloat(at + 72L, MemoryUtil.memGetFloat(at + 72L) + dx);
               MemoryUtil.memPutFloat(at + 76L, MemoryUtil.memGetFloat(at + 76L) + dy);
               MemoryUtil.memPutFloat(at + 80L, MemoryUtil.memGetFloat(at + 80L) + dx);
               MemoryUtil.memPutFloat(at + 84L, MemoryUtil.memGetFloat(at + 84L) + dy);
            } else if (mode != 9 && mode != 10) {
               float radius = MemoryUtil.memGetFloat(at + 8L);
               if (radius > 0.0F) {
                  MemoryUtil.memPutFloat(at + 72L, MemoryUtil.memGetFloat(at + 72L) + dx);
                  MemoryUtil.memPutFloat(at + 76L, MemoryUtil.memGetFloat(at + 76L) + dy);
                  MemoryUtil.memPutFloat(at + 80L, MemoryUtil.memGetFloat(at + 80L) + dx);
                  MemoryUtil.memPutFloat(at + 84L, MemoryUtil.memGetFloat(at + 84L) + dy);
               } else if (rounded) {
                  MemoryUtil.memPutFloat(at + 8L, clips[c + 8]);
                  MemoryUtil.memPutFloat(at + 72L, clips[c + 4]);
                  MemoryUtil.memPutFloat(at + 76L, clips[c + 5]);
                  MemoryUtil.memPutFloat(at + 80L, clips[c + 6]);
                  MemoryUtil.memPutFloat(at + 84L, clips[c + 7]);
               }
            }
         }

         batch.sprites.addAll(recording.sprites);

         for (Canvas2D.Op op : recording.ops) {
            if (op.kind == 0) {
               Canvas2D.Op last = batch.ops.isEmpty() ? null : (Canvas2D.Op)batch.ops.get(batch.ops.size() - 1);
               if (last != null && last.kind == 0 && last.texture == op.texture && last.nearest == op.nearest) {
                  last.quads = last.quads + op.quads;
               } else {
                  Canvas2D.Op copy = new Canvas2D.Op(0, op.texture, batch.quads + op.firstQuad, 0.0F);
                  copy.quads = op.quads;
                  copy.nearest = op.nearest;
                  batch.ops.add(copy);
               }
            } else {
               Canvas2D.Op copy = new Canvas2D.Op(op.kind, null, batch.quads + op.firstQuad, op.sigma);
               copy.minX = op.minX + dx;
               copy.minY = op.minY + dy;
               copy.maxX = op.maxX + dx;
               copy.maxY = op.maxY + dy;
               batch.ops.add(copy);
            }
         }

         for (BlurRegion region : recording.regions) {
            if (batch.regions.size() < 128) {
               batch.regions
                  .add(new BlurRegion(region.x() + dx, region.y() + dy, region.width(), region.height(), region.radius(), region.sigma(), region.feather()));
            }
         }

         batch.used += bytes;
         batch.quads = batch.quads + recording.quads;
         batch.uploaded = false;
      }
   }

   public static String stats() {
      return "canvas: " + drawnQuads + " quads in " + drawnRuns + " draws, " + drawnPasses + " passes last frame";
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
   public static boolean draw(Canvas2D.Batch batch, RenderTarget target) {
      if (batch == null || target == null || target.width <= 0 || target.height <= 0) {
         return false;
      } else if (!ready()) {
         return false;
      } else {
         GpuTextureView colour = target.getColorTextureView();
         if (colour == null) {
            return false;
         } else {
            boolean timed = FrameProfiler.tryBegin("canvas");

            try {
               GpuDevice device = RenderSystem.getDevice();
               CommandEncoder encoder = device.createCommandEncoder();
               if (!batch.regions.isEmpty()) {
                  Blaze3dComposite.blurRegions(target, batch.regions, batch.version, batch.ratio);
               }

               if (batch.quads == 0) {
                  return true;
               } else {
                  if (info == null || info.isClosed()) {
                     info = device.createBuffer(() -> "AshFall canvas info", 136, 16L);
                     infoWidth = Float.NaN;
                  }

                  float fbWidth = target.width;
                  float fbHeight = target.height;
                  if (fbWidth != infoWidth || fbHeight != infoHeight || batch.ratio != infoRatio) {
                     INFO_STAGING.clear();
                     INFO_STAGING.putFloat(fbWidth).putFloat(fbHeight).putFloat(batch.ratio).putFloat(0.0F);
                     INFO_STAGING.flip();
                     encoder.writeToBuffer(info.slice(), INFO_STAGING);
                     infoWidth = fbWidth;
                     infoHeight = fbHeight;
                     infoRatio = batch.ratio;
                  }

                  batch.upload(device, encoder);
                  if (batch.gpu == null) {
                     return false;
                  } else {
                     if (batch.boxGpu == null && (emptyBoxes == null || emptyBoxes.isClosed())) {
                        emptyBoxes = device.createBuffer(() -> "AshFall canvas boxes (none)", 136, 16384L);
                     }

                     GpuBufferSlice boxSlice = (batch.boxGpu != null ? batch.boxGpu : emptyBoxes).slice(0L, 16384L);
                     boolean atlasReady = SpriteAtlas.flush();
                     GpuTextureView atlas = atlasReady ? SpriteAtlas.view() : null;
                     GpuSampler nearest = RenderSystem.getSamplerCache()
                        .getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, false);
                     GpuSampler linear = RenderSystem.getSamplerCache()
                        .getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false);
                     AutoStorageIndexBuffer sequence = RenderSystem.getSequentialBuffer(Mode.QUADS);
                     GpuBuffer indices = sequence.getBuffer(batch.quads * 6);
                     IndexType indexType = sequence.type();
                     drawnQuads = batch.quads;
                     drawnRuns = 0;
                     drawnPasses = 0;
                     int depth = 0;
                     float layerSigma = 0.0F;
                     RenderPass pass = null;
                     GpuTextureView passTarget = null;

                     try {
                        for (Canvas2D.Op op : batch.ops) {
                           if (op.kind == 1) {
                              if (depth == 0) {
                                 layerSigma = op.sigma;
                                 if (!ensureLayerTarget(device, target.width, target.height)) {
                                    return false;
                                 }

                                 if (pass != null) {
                                    pass.close();
                                    pass = null;
                                 }

                                 clearLayer(encoder);
                              }

                              depth++;
                           } else if (op.kind == 2) {
                              depth = Math.max(0, depth - 1);
                              if (depth == 0) {
                                 if (pass != null) {
                                    pass.close();
                                    pass = null;
                                 }

                                 if (op.maxX > op.minX && op.maxY > op.minY) {
                                    float reach = layerSigma * 3.0F + 1.0F;
                                    Blaze3dComposite.blurLayer(
                                       layerTarget,
                                       target,
                                       batch.ratio,
                                       layerSigma,
                                       batch.version,
                                       op.minX - reach,
                                       op.minY - reach,
                                       op.maxX + reach,
                                       op.maxY + reach
                                    );
                                 }
                              }
                           } else if (op.quads > 0) {
                              GpuTextureView into = depth > 0 ? layerTarget.getColorTextureView() : colour;
                              GpuTextureView texture = op.texture != null ? op.texture : atlas;
                              if (texture != null && !texture.isClosed()) {
                                 if (pass == null || passTarget != into) {
                                    if (pass != null) {
                                       pass.close();
                                    }

                                    pass = encoder.createRenderPass(() -> "AshFall canvas " + batch.label, into, OptionalInt.empty());
                                    passTarget = into;
                                    pass.setPipeline(PIPELINE);
                                    pass.setUniform("OverlayInfo", info.slice());
                                    pass.setUniform("CanvasBoxes", boxSlice);
                                    pass.setVertexBuffer(0, batch.gpu);
                                    pass.setIndexBuffer(indices, indexType);
                                    drawnPasses++;
                                 }

                                 pass.bindTexture("Sampler0", texture, op.texture != null && !op.nearest ? linear : nearest);
                                 pass.drawIndexed(0, op.firstQuad * 6, op.quads * 6, 1);
                                 drawnRuns++;
                              }
                           }
                        }
                     } finally {
                        if (pass != null) {
                           pass.close();
                        }
                     }

                     return true;
                  }
               }
            } finally {
               if (timed) {
                  FrameProfiler.end();
               }
            }
         }
      }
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
   private static boolean ensureLayerTarget(GpuDevice device, int width, int height) {
      if (layerTarget != null
         && layerTarget.width == width
         && layerTarget.height == height
         && layerTarget.getColorTexture() != null
         && !layerTarget.getColorTexture().isClosed()) {
         return true;
      } else {
         if (layerTarget != null) {
            layerTarget.destroyBuffers();
         }

         try {
            layerTarget = new TextureTarget("AshFall canvas layer", width, height, false);
            return true;
         } catch (RuntimeException var4) {
            if (!layerTargetRefusalReported) {
               layerTargetRefusalReported = true;
               Logger.error("canvas layer target refused: " + var4 + " size=" + width + "x" + height);
            }

            layerTarget = null;
            return false;
         }
      }
   }

   private static void clearLayer(CommandEncoder encoder) {
      GpuTextureView view = layerTarget.getColorTextureView();
      if (view != null) {
         RenderPass pass = encoder.createRenderPass(() -> "AshFall canvas layer clear", view, OptionalInt.of(0));
         if (pass != null) {
            pass.close();
         }
      }
   }

   public static void onDisplayReset() {
      if (layerTarget != null) {
         layerTarget.destroyBuffers();
      }

      layerTarget = null;
      if (info != null && !info.isClosed()) {
         info.close();
      }

      info = null;
      if (emptyBoxes != null && !emptyBoxes.isClosed()) {
         emptyBoxes.close();
      }

      emptyBoxes = null;
      infoWidth = Float.NaN;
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
   public static final class Batch {
      final String label;
      ByteBuffer buffer = MemoryUtil.memAlloc(65536);
      long address = MemoryUtil.memAddress(this.buffer);
      int used;
      int quads;
      final List<Canvas2D.Op> ops = new ArrayList();
      final List<BlurRegion> regions = new ArrayList();
      GpuBuffer gpu;
      boolean uploaded;
      float[] boxes = new float[256];
      int boxCount;
      GpuBuffer boxGpu;
      float width;
      float height;
      float ratio = 1.0F;
      long version;
      private static long versions;
      final List<SpriteAtlas$Slot> sprites = new ArrayList();

      public Batch(String label) {
         this.label = label;
      }

      public boolean spritesAlive() {
         boolean alive = true;

         for (SpriteAtlas$Slot slot : this.sprites) {
            if (!slot.touch()) {
               alive = false;
            }
         }

         return alive;
      }

      void reset(float width, float height, float ratio) {
         if (this.buffer == null) {
            this.buffer = MemoryUtil.memAlloc(65536);
            this.address = MemoryUtil.memAddress(this.buffer);
         }

         this.used = 0;
         this.quads = 0;
         this.boxCount = 0;
         this.ops.clear();
         this.regions.clear();
         this.sprites.clear();
         this.uploaded = false;
         this.width = width;
         this.height = height;
         this.ratio = ratio;
         this.version = ++versions;
      }

      void reserve(int bytes) {
         int needed = this.used + bytes;
         if (needed > this.buffer.capacity()) {
            int capacity = this.buffer.capacity();

            while (capacity < needed) {
               capacity *= 2;
            }

            this.buffer = MemoryUtil.memRealloc(this.buffer, capacity);
            this.address = MemoryUtil.memAddress(this.buffer);
         }
      }

      public int quads() {
         return this.quads;
      }

      public boolean isEmpty() {
         return this.quads == 0 && this.regions.isEmpty();
      }

      public List<BlurRegion> regions() {
         return this.regions;
      }

      public float ratio() {
         return this.ratio;
      }

      public void release() {
         if (this.gpu != null && !this.gpu.isClosed()) {
            this.gpu.close();
         }

         this.gpu = null;
         if (this.boxGpu != null && !this.boxGpu.isClosed()) {
            this.boxGpu.close();
         }

         this.boxGpu = null;
         this.uploaded = false;
         if (this.buffer != null) {
            MemoryUtil.memFree(this.buffer);
         }

         this.buffer = null;
      }

      void upload(GpuDevice device, CommandEncoder encoder) {
         if (!this.uploaded && this.used != 0) {
            if (this.gpu == null || this.gpu.isClosed() || this.gpu.size() < this.used) {
               if (this.gpu != null && !this.gpu.isClosed()) {
                  this.gpu.close();
               }

               long capacity = Math.max(this.used + this.used / 2, 16384L);
               this.gpu = device.createBuffer(() -> "AshFall canvas " + this.label, 40, capacity);
            }

            this.buffer.limit(this.used).position(0);
            encoder.writeToBuffer(this.gpu.slice(0L, this.used), this.buffer);
            this.buffer.clear();
            if (this.boxCount > 0) {
               if (this.boxGpu == null || this.boxGpu.isClosed()) {
                  this.boxGpu = device.createBuffer(() -> "AshFall canvas boxes " + this.label, 136, 16384L);
               }

               ByteBuffer staging = MemoryUtil.memAlloc(this.boxCount * 16);

               try {
                  staging.order(ByteOrder.nativeOrder());

                  for (int i = 0; i < this.boxCount * 4; i++) {
                     staging.putFloat(this.boxes[i]);
                  }

                  staging.flip();
                  encoder.writeToBuffer(this.boxGpu.slice(0L, this.boxCount * 16L), staging);
               } finally {
                  MemoryUtil.memFree(staging);
               }
            }

            this.uploaded = true;
         }
      }

      boolean reserveBoxes(int count) {
         if (this.boxCount + count > 1024) {
            return false;
         } else {
            if ((this.boxCount + count) * 4 > this.boxes.length) {
               int length = this.boxes.length;

               while (length < (this.boxCount + count) * 4) {
                  length *= 2;
               }

               this.boxes = Arrays.copyOf(this.boxes, length);
            }

            return true;
         }
      }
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
   static final class Op {
      static final int DRAW = 0;
      static final int LAYER_BEGIN = 1;
      static final int LAYER_END = 2;
      final int kind;
      final GpuTextureView texture;
      boolean nearest;
      final int firstQuad;
      int quads;
      final float sigma;
      float minX;
      float minY;
      float maxX;
      float maxY;

      Op(int kind, GpuTextureView texture, int firstQuad, float sigma) {
         this.kind = kind;
         this.texture = texture;
         this.firstQuad = firstQuad;
         this.sigma = sigma;
      }
   }
}
