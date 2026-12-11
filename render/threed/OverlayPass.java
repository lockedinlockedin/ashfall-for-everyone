package com.notmeower.client.render.threed;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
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
import com.notmeower.client.impl.utils.Scratch;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SpriteAtlas;
import com.notmeower.client.render.bindings.SpriteAtlas$Slot;
import com.notmeower.client.render.canvas.source.EmbeddedShaderSource;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashSet;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.client.Minecraft;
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
public final class OverlayPass {
   private static final VertexFormatElement SHAPE = element(Type.FLOAT, false, 4);
   private static final VertexFormatElement SHAPE2 = element(Type.FLOAT, false, 4);
   private static final VertexFormatElement SHAPE3 = element(Type.FLOAT, false, 4);
   private static final VertexFormat LINE_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("Shape", SHAPE)
      .add("LineWidth", VertexFormatElement.LINE_WIDTH)
      .build();
   private static final VertexFormat QUAD_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("Shape", SHAPE)
      .add("Shape2", SHAPE2)
      .build();
   private static final VertexFormat DOT_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("Shape", SHAPE)
      .build();
   private static final VertexFormat BOX_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("Shape", SHAPE)
      .add("Shape2", SHAPE2)
      .build();
   private static final VertexFormat PATH_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("Shape", SHAPE)
      .add("Shape2", SHAPE2)
      .add("Shape3", SHAPE3)
      .add("LineWidth", VertexFormatElement.LINE_WIDTH)
      .build();
   private static final VertexFormat SPRITE_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("UV0", VertexFormatElement.UV0)
      .build();
   private static final int BOX_VERTEX = BOX_FORMAT.getVertexSize();
   private static final int SPRITE_VERTEX = SPRITE_FORMAT.getVertexSize();
   private static final int LINE_VERTEX = LINE_FORMAT.getVertexSize();
   private static final int QUAD_VERTEX = QUAD_FORMAT.getVertexSize();
   private static final int DOT_VERTEX = DOT_FORMAT.getVertexSize();
   private static final int PATH_VERTEX = PATH_FORMAT.getVertexSize();
   private static final RenderPipeline LINES = pipeline("line", LINE_FORMAT);
   private static final RenderPipeline QUADS = pipeline("quad", QUAD_FORMAT);
   private static final RenderPipeline DOTS = pipeline("dot", DOT_FORMAT);
   private static final RenderPipeline BOXES = pipeline("box", BOX_FORMAT);
   private static final RenderPipeline PATHS = pipeline("path", PATH_FORMAT);
   private static final RenderPipeline SPRITES = builder("sprite", SPRITE_FORMAT, BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
      .withSampler("Sampler0")
      .build();
   private static final RenderPipeline[] PIPELINES = new RenderPipeline[]{LINES, QUADS, DOTS, BOXES, PATHS, SPRITES};
   private static boolean enabled = true;
   private static final Set<RenderPipeline> UNAVAILABLE_REPORTED = new HashSet();
   private static boolean submitting;
   private static float overlayWidth;
   private static float overlayHeight;
   private static float ratio = 1.0F;
   private static float margin = 1.0F;
   private static final OverlayPass.Sink LINE_SINK = new OverlayPass.Sink("lines");
   private static final OverlayPass.Sink QUAD_SINK = new OverlayPass.Sink("quads");
   private static final OverlayPass.Sink DOT_SINK = new OverlayPass.Sink("dots");
   private static final OverlayPass.Sink BOX_SINK = new OverlayPass.Sink("boxes");
   private static final OverlayPass.Sink PATH_SINK = new OverlayPass.Sink("paths");
   private static final OverlayPass.Sink SPRITE_SINK = new OverlayPass.Sink("sprites");
   private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
   private static float farthest;
   private static volatile float lastFarthest;
   private static final ThreadLocal<float[]> POLYGON_PIECE = Scratch.floats(8);
   private static GpuBuffer info;
   private static final ByteBuffer INFO_STAGING = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());
   private static float infoWidth = Float.NaN;
   private static float infoHeight = Float.NaN;
   private static float infoRatio = Float.NaN;
   private static int drawnLines;
   private static int drawnQuads;
   private static int drawnDots;
   private static int drawnBoxes;
   private static int drawnPaths;
   private static int drawnSprites;
   private static long lastDiagnostic;
   private static float slowest;

   private OverlayPass() {
   }

   private static VertexFormatElement element(Type type, boolean normalized, int count) {
      for (int id = 31; id >= 0; id--) {
         if (VertexFormatElement.byId(id) == null) {
            return VertexFormatElement.register(id, 0, type, normalized, count);
         }
      }

      throw new IllegalStateException("no free vertex format element id for the overlay pass");
   }

   private static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath("ashfall", path);
   }

   private static RenderPipeline pipeline(String name, VertexFormat format) {
      return builder(name, format, BlendFunction.TRANSLUCENT).build();
   }

   private static Builder builder(String name, VertexFormat format, BlendFunction blend) {
      return RenderPipeline.builder(new Snippet[0])
         .withLocation(id("pipeline/overlay_" + name))
         .withVertexShader(id("core/overlay_" + name))
         .withFragmentShader(id("core/overlay_" + name))
         .withUniform("OverlayInfo", UniformType.UNIFORM_BUFFER)
         .withColorTargetState(new ColorTargetState(blend))
         .withCull(false)
         .withVertexFormat(format, Mode.QUADS);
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
      } else if (Minecraft.getInstance().getOverlay() != null) {
         return false;
      } else {
         GpuDevice device = RenderSystem.getDevice();

         for (RenderPipeline pipeline : PIPELINES) {
            if (!device.precompilePipeline(pipeline, EmbeddedShaderSource.JAR).isValid()) {
               if (UNAVAILABLE_REPORTED.add(pipeline)) {
                  Logger.error(
                     "overlay pass unavailable, pipeline="
                        + pipeline.getLocation()
                        + " did not compile (see the shader errors above); the hud recording is drawing instead"
                  );
               }

               return false;
            }
         }

         return true;
      }
   }

   public static boolean submitting() {
      return submitting;
   }

   public static void begin(float width, float height, float pixelsPerUnit) {
      LINE_SINK.reset();
      QUAD_SINK.reset();
      DOT_SINK.reset();
      BOX_SINK.reset();
      PATH_SINK.reset();
      SPRITE_SINK.reset();
      farthest = 0.0F;
      SkijaRenderer.resetLiveBlur();
      if (ready()) {
         submitting = true;
         overlayWidth = Math.max(1.0F, width);
         overlayHeight = Math.max(1.0F, height);
         ratio = Math.max(0.001F, pixelsPerUnit);
         margin = 1.0F / ratio;
         SpriteAtlas.frame();
         SkijaRenderer.touchKeptOverlay();
      }
   }

   public static float ratio() {
      return ratio;
   }

   public static void end() {
      submitting = false;
   }

   private static int rgba(int argb) {
      int r = argb >> 16 & 0xFF;
      int g = argb >> 8 & 0xFF;
      int b = argb & 0xFF;
      int a = argb >>> 24;
      return LITTLE_ENDIAN ? r | g << 8 | b << 16 | a << 24 : r << 24 | g << 16 | b << 8 | a;
   }

   private static long vertex(OverlayPass.Sink sink, long at, float x, float y, int rgba) {
      return vertex(sink, at, x, y, 0.0F, rgba);
   }

   private static long vertex(OverlayPass.Sink sink, long at, float x, float y, float z, int rgba) {
      float magnitude = Math.max(Math.abs(x), Math.abs(y));
      if (magnitude > farthest) {
         farthest = magnitude;
      }

      MemoryUtil.memPutFloat(at, x);
      MemoryUtil.memPutFloat(at + 4L, y);
      MemoryUtil.memPutFloat(at + 8L, z);
      MemoryUtil.memPutInt(at + 12L, rgba);
      return at + 16L;
   }

   public static float farthest() {
      return lastFarthest;
   }

   public static void line(float ax, float ay, float bx, float by, float thickness, int argb) {
      if (argb >>> 24 != 0 && !(thickness <= 0.0F)) {
         float dx = bx - ax;
         float dy = by - ay;
         float length = (float)Math.sqrt(dx * dx + dy * dy);
         float nx;
         float ny;
         if (length < 1.0E-6F) {
            nx = 1.0F;
            ny = 0.0F;
         } else {
            nx = dx / length;
            ny = dy / length;
         }

         float extent = thickness * 0.5F + margin;
         float ex = nx * extent;
         float ey = ny * extent;
         float px = -ny * extent;
         float py = nx * extent;
         int colour = rgba(argb);
         OverlayPass.Sink sink = LINE_SINK;
         sink.reserve(4 * LINE_VERTEX);
         long at = sink.address + sink.used;
         at = lineVertex(at, ax - ex + px, ay - ey + py, colour, ax, ay, bx, by, thickness);
         at = lineVertex(at, bx + ex + px, by + ey + py, colour, ax, ay, bx, by, thickness);
         at = lineVertex(at, bx + ex - px, by + ey - py, colour, ax, ay, bx, by, thickness);
         lineVertex(at, ax - ex - px, ay - ey - py, colour, ax, ay, bx, by, thickness);
         sink.used = sink.used + 4 * LINE_VERTEX;
         sink.primitives++;
      }
   }

   private static long lineVertex(long at, float x, float y, int rgba, float ax, float ay, float bx, float by, float width) {
      at = vertex(LINE_SINK, at, x, y, rgba);
      MemoryUtil.memPutFloat(at, ax);
      MemoryUtil.memPutFloat(at + 4L, ay);
      MemoryUtil.memPutFloat(at + 8L, bx);
      MemoryUtil.memPutFloat(at + 12L, by);
      MemoryUtil.memPutFloat(at + 16L, width);
      return at + 20L;
   }

   public static void quad(float[] points, int at, int argb) {
      quad(points, at, argb, 0);
   }

   public static void quad(float[] points, int at, int argb, int hardEdges) {
      quad(points, at, argb, argb, argb, argb, hardEdges);
   }

   public static void quad(float[] points, int at, int argb0, int argb1, int argb2, int argb3, int hardEdges) {
      if ((argb0 | argb1 | argb2 | argb3) >>> 24 != 0) {
         float x0 = points[at];
         float y0 = points[at + 1];
         float x1 = points[at + 2];
         float y1 = points[at + 3];
         float x2 = points[at + 4];
         float y2 = points[at + 5];
         float x3 = points[at + 6];
         float y3 = points[at + 7];
         float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0) + (x2 - x0) * (y3 - y0) - (x3 - x0) * (y2 - y0);
         if (!(Math.abs(area) < 1.0E-4F)) {
            float hard = hardEdges & 15;
            OverlayPass.Sink sink = QUAD_SINK;
            sink.reserve(4 * QUAD_VERTEX);
            float cx = (x0 + x1 + x2 + x3) * 0.25F;
            float cy = (y0 + y1 + y2 + y3) * 0.25F;
            long p = sink.address + sink.used;
            p = quadVertex(p, x0, y0, cx, cy, hard, rgba(argb0), x0, y0, x1, y1, x2, y2, x3, y3);
            p = quadVertex(p, x1, y1, cx, cy, hard, rgba(argb1), x0, y0, x1, y1, x2, y2, x3, y3);
            p = quadVertex(p, x2, y2, cx, cy, hard, rgba(argb2), x0, y0, x1, y1, x2, y2, x3, y3);
            quadVertex(p, x3, y3, cx, cy, hard, rgba(argb3), x0, y0, x1, y1, x2, y2, x3, y3);
            sink.used = sink.used + 4 * QUAD_VERTEX;
            sink.primitives++;
         }
      }
   }

   public static void gradientRect(float x, float y, float width, float height, int start, int end, boolean vertical) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         float[] corners = (float[])POLYGON_PIECE.get();
         corners[0] = x;
         corners[1] = y;
         corners[2] = x + width;
         corners[3] = y;
         corners[4] = x + width;
         corners[5] = y + height;
         corners[6] = x;
         corners[7] = y + height;
         if (vertical) {
            quad(corners, 0, start, start, end, end, 0);
         } else {
            quad(corners, 0, start, end, end, start, 0);
         }
      }
   }

   public static void polygon(float[] xy, int count, int argb) {
      polygon(xy, count, argb, null);
   }

   public static void polygon(float[] xy, int count, int argb, int[] colours) {
      if (count >= 3) {
         if (colours != null || argb >>> 24 != 0) {
            if (count == 4) {
               if (colours == null) {
                  quad(xy, 0, argb, 0);
               } else {
                  quad(xy, 0, colours[0], colours[1], colours[2], colours[3], 0);
               }
            } else {
               float[] piece = (float[])POLYGON_PIECE.get();

               for (int first = 1; first + 1 < count; first += 2) {
                  int hard = 0;
                  piece[0] = xy[0];
                  piece[1] = xy[1];
                  if (first > 1) {
                     hard |= 1;
                  }

                  piece[2] = xy[first * 2];
                  piece[3] = xy[first * 2 + 1];
                  piece[4] = xy[(first + 1) * 2];
                  piece[5] = xy[(first + 1) * 2 + 1];
                  int c0 = argb;
                  int c1 = argb;
                  int c2 = argb;
                  int c3 = argb;
                  if (colours != null) {
                     c0 = colours[0];
                     c1 = colours[first];
                     c2 = colours[first + 1];
                  }

                  if (first + 2 < count) {
                     piece[6] = xy[(first + 2) * 2];
                     piece[7] = xy[(first + 2) * 2 + 1];
                     if (colours != null) {
                        c3 = colours[first + 2];
                     }

                     if (first + 3 < count) {
                        hard |= 8;
                     }
                  } else {
                     piece[6] = (piece[4] + xy[0]) * 0.5F;
                     piece[7] = (piece[5] + xy[1]) * 0.5F;
                     if (colours != null) {
                        c3 = mix(colours[first + 1], colours[0]);
                     }
                  }

                  quad(piece, 0, c0, c1, c2, c3, hard);
               }
            }
         }
      }
   }

   private static int mix(int a, int b) {
      int alpha = (a >>> 24 & 0xFF) + (b >>> 24 & 0xFF) >>> 1;
      int red = (a >>> 16 & 0xFF) + (b >>> 16 & 0xFF) >>> 1;
      int green = (a >>> 8 & 0xFF) + (b >>> 8 & 0xFF) >>> 1;
      int blue = (a & 0xFF) + (b & 0xFF) >>> 1;
      return alpha << 24 | red << 16 | green << 8 | blue;
   }

   public static void path(float[] xy, int count, float thickness, int argb, boolean closed) {
      if (argb >>> 24 != 0 && !(thickness <= 0.0F) && count >= 2) {
         int colour = rgba(argb);
         int from = 0;

         while (from < count - 1) {
            int points = Math.min(5, count - from);
            boolean closing = closed && from == 0 && points == count;
            pathRun(xy, from, points, thickness, colour, closing);
            if (closed && from + points == count && points < count) {
               float[] back = (float[])POLYGON_PIECE.get();
               back[0] = xy[(count - 1) * 2];
               back[1] = xy[(count - 1) * 2 + 1];
               back[2] = xy[0];
               back[3] = xy[1];
               pathRun(back, 0, 2, thickness, colour, false);
            }

            from += points - 1;
         }
      }
   }

   private static void pathRun(float[] xy, int from, int points, float thickness, int rgba, boolean closed) {
      float minX = Float.MAX_VALUE;
      float minY = Float.MAX_VALUE;
      float maxX = -Float.MAX_VALUE;
      float maxY = -Float.MAX_VALUE;

      for (int i = 0; i < points; i++) {
         float x = xy[(from + i) * 2];
         float y = xy[(from + i) * 2 + 1];
         minX = Math.min(minX, x);
         maxX = Math.max(maxX, x);
         minY = Math.min(minY, y);
         maxY = Math.max(maxY, y);
      }

      float extent = thickness * 0.5F + margin;
      int segments = closed ? points : points - 1;
      OverlayPass.Sink sink = PATH_SINK;
      sink.reserve(4 * PATH_VERTEX);
      long at = sink.address + sink.used;
      at = pathVertex(at, minX - extent, minY - extent, rgba, xy, from, points, segments, closed, thickness);
      at = pathVertex(at, maxX + extent, minY - extent, rgba, xy, from, points, segments, closed, thickness);
      at = pathVertex(at, maxX + extent, maxY + extent, rgba, xy, from, points, segments, closed, thickness);
      pathVertex(at, minX - extent, maxY + extent, rgba, xy, from, points, segments, closed, thickness);
      sink.used = sink.used + 4 * PATH_VERTEX;
      sink.primitives++;
   }

   private static long pathVertex(long at, float x, float y, int rgba, float[] xy, int from, int points, int segments, boolean closed, float thickness) {
      at = vertex(PATH_SINK, at, x, y, rgba);

      for (int i = 0; i < 5; i++) {
         int index = Math.min(i, points - 1);
         MemoryUtil.memPutFloat(at + i * 8L, xy[(from + index) * 2]);
         MemoryUtil.memPutFloat(at + i * 8L + 4L, xy[(from + index) * 2 + 1]);
      }

      MemoryUtil.memPutFloat(at + 40L, segments);
      MemoryUtil.memPutFloat(at + 44L, closed ? 1.0F : 0.0F);
      MemoryUtil.memPutFloat(at + 48L, thickness);
      return at + 52L;
   }

   private static long quadVertex(
      long at, float x, float y, float cx, float cy, float hard, int rgba, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3
   ) {
      float ox = x - cx;
      float oy = y - cy;
      float length = (float)Math.sqrt(ox * ox + oy * oy);
      float push = length < 1.0E-6F ? 0.0F : 2.0F * margin / length;
      at = vertex(QUAD_SINK, at, x + ox * push, y + oy * push, hard, rgba);
      MemoryUtil.memPutFloat(at, x0);
      MemoryUtil.memPutFloat(at + 4L, y0);
      MemoryUtil.memPutFloat(at + 8L, x1);
      MemoryUtil.memPutFloat(at + 12L, y1);
      MemoryUtil.memPutFloat(at + 16L, x2);
      MemoryUtil.memPutFloat(at + 20L, y2);
      MemoryUtil.memPutFloat(at + 24L, x3);
      MemoryUtil.memPutFloat(at + 28L, y3);
      return at + 32L;
   }

   public static void dot(float cx, float cy, float radius, int argb) {
      dot(cx, cy, radius, 0.0F, argb);
   }

   public static void ring(float cx, float cy, float radius, float width, int argb) {
      if (!(width <= 0.0F)) {
         dot(cx, cy, radius + width * 0.5F, Math.max(0.0F, radius - width * 0.5F), argb);
      }
   }

   private static void dot(float cx, float cy, float radius, float inner, int argb) {
      if (argb >>> 24 != 0 && !(radius <= 0.0F)) {
         float extent = radius + margin;
         int colour = rgba(argb);
         OverlayPass.Sink sink = DOT_SINK;
         sink.reserve(4 * DOT_VERTEX);
         long at = sink.address + sink.used;
         at = dotVertex(at, cx - extent, cy - extent, colour, cx, cy, radius, inner);
         at = dotVertex(at, cx + extent, cy - extent, colour, cx, cy, radius, inner);
         at = dotVertex(at, cx + extent, cy + extent, colour, cx, cy, radius, inner);
         dotVertex(at, cx - extent, cy + extent, colour, cx, cy, radius, inner);
         sink.used = sink.used + 4 * DOT_VERTEX;
         sink.primitives++;
      }
   }

   private static long dotVertex(long at, float x, float y, int rgba, float cx, float cy, float radius, float inner) {
      at = vertex(DOT_SINK, at, x, y, rgba);
      MemoryUtil.memPutFloat(at, cx);
      MemoryUtil.memPutFloat(at + 4L, cy);
      MemoryUtil.memPutFloat(at + 8L, radius);
      MemoryUtil.memPutFloat(at + 12L, inner);
      return at + 16L;
   }

   public static void roundedRect(float x, float y, float width, float height, float radius, int argb) {
      if (argb >>> 24 != 0 && !(width <= 0.0F) && !(height <= 0.0F)) {
         float hw = width * 0.5F;
         float hh = height * 0.5F;
         float cx = x + hw;
         float cy = y + hh;
         float r = Math.max(0.0F, Math.min(radius, Math.min(hw, hh)));
         float ex = hw + margin;
         float ey = hh + margin;
         int colour = rgba(argb);
         OverlayPass.Sink sink = BOX_SINK;
         sink.reserve(4 * BOX_VERTEX);
         long at = sink.address + sink.used;
         at = boxVertex(at, cx - ex, cy - ey, colour, cx, cy, hw, hh, r);
         at = boxVertex(at, cx + ex, cy - ey, colour, cx, cy, hw, hh, r);
         at = boxVertex(at, cx + ex, cy + ey, colour, cx, cy, hw, hh, r);
         boxVertex(at, cx - ex, cy + ey, colour, cx, cy, hw, hh, r);
         sink.used = sink.used + 4 * BOX_VERTEX;
         sink.primitives++;
      }
   }

   private static long boxVertex(long at, float x, float y, int rgba, float cx, float cy, float hw, float hh, float radius) {
      at = vertex(BOX_SINK, at, x, y, rgba);
      MemoryUtil.memPutFloat(at, cx);
      MemoryUtil.memPutFloat(at + 4L, cy);
      MemoryUtil.memPutFloat(at + 8L, hw);
      MemoryUtil.memPutFloat(at + 12L, hh);
      MemoryUtil.memPutFloat(at + 16L, radius);
      MemoryUtil.memPutFloat(at + 20L, 0.0F);
      MemoryUtil.memPutFloat(at + 24L, 0.0F);
      MemoryUtil.memPutFloat(at + 28L, 0.0F);
      return at + 32L;
   }

   public static void sprite(SpriteAtlas$Slot slot, int deviceX, int deviceY, int argb) {
      sprite(slot, deviceX, deviceY, argb, -1.0F);
   }

   public static void sprite(SpriteAtlas$Slot slot, int deviceX, int deviceY, int argb, float luminance) {
      if (slot != null && argb >>> 24 != 0) {
         float x0 = deviceX / ratio;
         float y0 = deviceY / ratio;
         float x1 = (deviceX + slot.width()) / ratio;
         float y1 = (deviceY + slot.height()) / ratio;
         float u0 = slot.x() / 2048.0F;
         float v0 = slot.y() / 2048.0F;
         float u1 = (slot.x() + slot.width()) / 2048.0F;
         float v1 = (slot.y() + slot.height()) / 2048.0F;
         int colour = rgba(argb);
         OverlayPass.Sink sink = SPRITE_SINK;
         sink.reserve(4 * SPRITE_VERTEX);
         long at = sink.address + sink.used;
         at = spriteVertex(at, x0, y0, colour, u0, v0, luminance);
         at = spriteVertex(at, x1, y0, colour, u1, v0, luminance);
         at = spriteVertex(at, x1, y1, colour, u1, v1, luminance);
         spriteVertex(at, x0, y1, colour, u0, v1, luminance);
         sink.used = sink.used + 4 * SPRITE_VERTEX;
         sink.primitives++;
      }
   }

   private static long spriteVertex(long at, float x, float y, int rgba, float u, float v, float luminance) {
      at = vertex(SPRITE_SINK, at, x, y, luminance, rgba);
      MemoryUtil.memPutFloat(at, u);
      MemoryUtil.memPutFloat(at + 4L, v);
      return at + 8L;
   }

   public static String stats() {
      return String.format(
         "overlay pass %s: %d lines, %d quads, %d dots, %d boxes, %d paths, %d sprites last frame; %s",
         enabled ? "on" : "off",
         drawnLines,
         drawnQuads,
         drawnDots,
         drawnBoxes,
         drawnPaths,
         drawnSprites,
         SpriteAtlas.stats()
      );
   }

   public static int drawnSprites() {
      return drawnSprites;
   }

   public static void draw() {
      submitting = false;
      int lines = LINE_SINK.primitives;
      int quads = QUAD_SINK.primitives;
      int dots = DOT_SINK.primitives;
      int boxes = BOX_SINK.primitives;
      int paths = PATH_SINK.primitives;
      int sprites = SPRITE_SINK.primitives;
      drawnLines = lines;
      drawnQuads = quads;
      drawnDots = dots;
      drawnBoxes = boxes;
      drawnPaths = paths;
      drawnSprites = sprites;
      if (lines != 0 || quads != 0 || dots != 0 || boxes != 0 || paths != 0 || sprites != 0) {
         try {
            if (!ready()) {
               return;
            }

            boolean timed = FrameProfiler.tryBegin("overlays");
            long started = System.nanoTime();

            try {
               GpuDevice device = RenderSystem.getDevice();
               CommandEncoder encoder = device.createCommandEncoder();
               RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
               if (target != null && target.width > 0 && target.height > 0) {
                  GpuTextureView colour = target.getColorTextureView();
                  if (colour == null) {
                     return;
                  }

                  if (info == null || info.isClosed()) {
                     info = device.createBuffer(() -> "AshFall overlay info", 136, 16L);
                     infoWidth = Float.NaN;
                  }

                  float fbWidth = target.width;
                  float fbHeight = target.height;
                  if (fbWidth != infoWidth || fbHeight != infoHeight || ratio != infoRatio) {
                     INFO_STAGING.clear();
                     INFO_STAGING.putFloat(fbWidth).putFloat(fbHeight).putFloat(ratio).putFloat(0.0F);
                     INFO_STAGING.flip();
                     encoder.writeToBuffer(info.slice(), INFO_STAGING);
                     infoWidth = fbWidth;
                     infoHeight = fbHeight;
                     infoRatio = ratio;
                  }

                  if (quads > 0) {
                     QUAD_SINK.upload(device, encoder);
                  }

                  if (boxes > 0) {
                     BOX_SINK.upload(device, encoder);
                  }

                  if (lines > 0) {
                     LINE_SINK.upload(device, encoder);
                  }

                  if (paths > 0) {
                     PATH_SINK.upload(device, encoder);
                  }

                  if (dots > 0) {
                     DOT_SINK.upload(device, encoder);
                  }

                  if (sprites > 0) {
                     SPRITE_SINK.upload(device, encoder);
                  }

                  GpuTextureView atlas = sprites > 0 && SpriteAtlas.flush() ? SpriteAtlas.view() : null;
                  GpuSampler sampler = sprites > 0
                     ? RenderSystem.getSamplerCache()
                        .getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, false)
                     : null;
                  int most = Math.max(Math.max(Math.max(lines, quads), paths), Math.max(Math.max(dots, boxes), sprites));
                  AutoStorageIndexBuffer sequence = RenderSystem.getSequentialBuffer(Mode.QUADS);
                  GpuBuffer indices = sequence.getBuffer(most * 6);
                  IndexType indexType = sequence.type();
                  RenderPass pass = encoder.createRenderPass(() -> "AshFall screen overlay", colour, OptionalInt.empty());

                  try {
                     if (quads > 0) {
                        pass.setPipeline(QUADS);
                        pass.setUniform("OverlayInfo", info.slice());
                        pass.setVertexBuffer(0, QUAD_SINK.gpu);
                        pass.setIndexBuffer(indices, indexType);
                        pass.drawIndexed(0, 0, quads * 6, 1);
                     }

                     if (boxes > 0) {
                        pass.setPipeline(BOXES);
                        pass.setUniform("OverlayInfo", info.slice());
                        pass.setVertexBuffer(0, BOX_SINK.gpu);
                        pass.setIndexBuffer(indices, indexType);
                        pass.drawIndexed(0, 0, boxes * 6, 1);
                     }

                     if (lines > 0) {
                        pass.setPipeline(LINES);
                        pass.setUniform("OverlayInfo", info.slice());
                        pass.setVertexBuffer(0, LINE_SINK.gpu);
                        pass.setIndexBuffer(indices, indexType);
                        pass.drawIndexed(0, 0, lines * 6, 1);
                     }

                     if (paths > 0) {
                        pass.setPipeline(PATHS);
                        pass.setUniform("OverlayInfo", info.slice());
                        pass.setVertexBuffer(0, PATH_SINK.gpu);
                        pass.setIndexBuffer(indices, indexType);
                        pass.drawIndexed(0, 0, paths * 6, 1);
                     }

                     if (dots > 0) {
                        pass.setPipeline(DOTS);
                        pass.setUniform("OverlayInfo", info.slice());
                        pass.setVertexBuffer(0, DOT_SINK.gpu);
                        pass.setIndexBuffer(indices, indexType);
                        pass.drawIndexed(0, 0, dots * 6, 1);
                     }

                     if (sprites > 0 && atlas != null) {
                        pass.setPipeline(SPRITES);
                        pass.setUniform("OverlayInfo", info.slice());
                        pass.bindTexture("Sampler0", atlas, sampler);
                        pass.setVertexBuffer(0, SPRITE_SINK.gpu);
                        pass.setIndexBuffer(indices, indexType);
                        pass.drawIndexed(0, 0, sprites * 6, 1);
                     }
                  } catch (Throwable var35) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var34) {
                           var35.addSuppressed(var34);
                        }
                     }

                     throw var35;
                  }

                  if (pass != null) {
                     pass.close();
                  }

                  return;
               }
            } finally {
               if (timed) {
                  FrameProfiler.end();
               }

               diagnose(started, lines, quads, dots, boxes, sprites);
            }
         } finally {
            LINE_SINK.reset();
            QUAD_SINK.reset();
            DOT_SINK.reset();
            BOX_SINK.reset();
            PATH_SINK.reset();
            SPRITE_SINK.reset();
            lastFarthest = farthest;
            farthest = 0.0F;
         }
      }
   }

   private static void diagnose(long started, int lines, int quads, int dots, int boxes, int sprites) {
      float millis = (float)(System.nanoTime() - started) / 1000000.0F;
      if (millis > slowest) {
         slowest = millis;
      }

      if (FrameProfiler.detail()) {
         long now = System.currentTimeMillis();
         if (now - lastDiagnostic >= 1000L) {
            lastDiagnostic = now;
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "overlay pass: %d lines %d quads %d dots %d boxes %d sprites, %d bytes, draw %.3f ms (worst %.3f), farthest vertex %.0f of %.0fx%.0f; %s",
                  lines,
                  quads,
                  dots,
                  boxes,
                  sprites,
                  LINE_SINK.used + QUAD_SINK.used + DOT_SINK.used + BOX_SINK.used + SPRITE_SINK.used,
                  millis,
                  slowest,
                  farthest,
                  overlayWidth,
                  overlayHeight,
                  SpriteAtlas.stats()
               )
            );
            slowest = 0.0F;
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
   private static final class Sink {
      final String kind;
      ByteBuffer buffer = MemoryUtil.memAlloc(16384);
      long address = MemoryUtil.memAddress(this.buffer);
      int used;
      int primitives;
      GpuBuffer gpu;

      Sink(String kind) {
         this.kind = kind;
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

      void reset() {
         this.used = 0;
         this.primitives = 0;
      }

      void upload(GpuDevice device, CommandEncoder encoder) {
         if (this.gpu == null || this.gpu.isClosed() || this.gpu.size() < this.used) {
            if (this.gpu != null && !this.gpu.isClosed()) {
               this.gpu.close();
            }

            long capacity = Math.max(this.used + this.used / 2, 4096L);
            this.gpu = device.createBuffer(() -> "AshFall overlay " + this.kind, 40, capacity);
         }

         this.buffer.limit(this.used).position(0);
         encoder.writeToBuffer(this.gpu.slice(0L, this.used), this.buffer);
         this.buffer.clear();
      }
   }
}
