package com.notmeower.client.render.threed;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.blaze3d.vertex.VertexFormat.IndexType;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.blaze3d.vertex.VertexFormatElement.Type;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.canvas.source.EmbeddedShaderSource;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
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
public final class RetainedPass {
   private static final VertexFormatElement OTHER = element(Type.FLOAT, false, 3);
   private static final VertexFormatElement VIVID = element(Type.UBYTE, true, 4);
   private static final VertexFormatElement DASH = element(Type.FLOAT, false, 3);
   private static final VertexFormatElement SPARK = element(Type.FLOAT, false, 4);
   private static final VertexFormatElement HEADING = element(Type.FLOAT, false, 1);
   private static final VertexFormatElement FILL_COLOR = element(Type.UBYTE, true, 4);
   private static final VertexFormat LINE_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Other", OTHER)
      .add("Color", VertexFormatElement.COLOR)
      .add("Vivid", VIVID)
      .add("LineWidth", VertexFormatElement.LINE_WIDTH)
      .add("Dash", DASH)
      .add("Spark", SPARK)
      .add("Heading", HEADING)
      .build();
   private static final int LINE_VERTEX = LINE_FORMAT.getVertexSize();
   private static final VertexFormat DISC_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("Vivid", VIVID)
      .add("FillColor", FILL_COLOR)
      .add("Dash", DASH)
      .add("Spark", SPARK)
      .build();
   private static final int DISC_VERTEX = DISC_FORMAT.getVertexSize();
   private static final int FILL_VERTEX = DefaultVertexFormat.POSITION_COLOR.getVertexSize();
   private static final int POINT_VERTEX = DefaultVertexFormat.POSITION_COLOR_LINE_WIDTH.getVertexSize();
   private static final RenderPipeline LINES_OPAQUE = lines("lines").withDepthStencilState(DepthStencilState.DEFAULT).build();
   private static final RenderPipeline LINES_TRANSLUCENT = lines("lines_translucent")
      .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
      .build();
   private static final RenderPipeline QUADS = fills("quads", Mode.QUADS).build();
   private static final RenderPipeline FILLS = fills("fills", Mode.TRIANGLES).withCull(false).build();
   private static final RenderPipeline POINTS = RenderPipeline.builder(
         new Snippet[]{RenderPipelines.MATRICES_PROJECTION_SNIPPET, RenderPipelines.GLOBALS_SNIPPET}
      )
      .withLocation(id("pipeline/world_points"))
      .withVertexShader(id("core/world_point"))
      .withFragmentShader(id("core/world_point"))
      .withCull(false)
      .withVertexFormat(DefaultVertexFormat.POSITION_COLOR_LINE_WIDTH, Mode.POINTS)
      .withDepthStencilState(DepthStencilState.DEFAULT)
      .build();
   private static final RenderPipeline DISCS = RenderPipeline.builder(new Snippet[]{RenderPipelines.MATRICES_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET})
      .withLocation(id("pipeline/world_discs"))
      .withVertexShader(id("core/world_ring"))
      .withFragmentShader(id("core/world_ring"))
      .withUniform("AshFallWorld", UniformType.UNIFORM_BUFFER)
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
      .withCull(false)
      .withVertexFormat(DISC_FORMAT, Mode.QUADS)
      .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
      .build();
   private static final RenderPipeline[] PIPELINES = new RenderPipeline[]{LINES_OPAQUE, LINES_TRANSLUCENT, QUADS, FILLS, POINTS, DISCS};
   private static boolean enabled = true;
   private static final Set<RenderPipeline> UNAVAILABLE_REPORTED = new HashSet();
   private static GpuBuffer clock;
   private static final ByteBuffer CLOCK_STAGING = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());
   private static float clockTravel = Float.NaN;
   private static float clockPeriod = Float.NaN;
   private static boolean clockDirty = true;
   private static final List<RetainedPass.Batch> BATCHES = new ArrayList();
   private static final Vector4f WHITE = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
   private static final Matrix4f IDENTITY = new Matrix4f();

   private RetainedPass() {
   }

   private static VertexFormatElement element(Type type, boolean normalized, int count) {
      for (int id = 31; id >= 0; id--) {
         if (VertexFormatElement.byId(id) == null) {
            return VertexFormatElement.register(id, 0, type, normalized, count);
         }
      }

      throw new IllegalStateException("no free vertex format element id for the retained world pass");
   }

   private static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath("ashfall", path);
   }

   private static com.mojang.blaze3d.pipeline.RenderPipeline.Builder lines(String name) {
      return RenderPipeline.builder(new Snippet[]{RenderPipelines.MATRICES_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET})
         .withLocation(id("pipeline/world_" + name))
         .withVertexShader(id("core/world_line"))
         .withFragmentShader(id("core/world_line"))
         .withUniform("AshFallWorld", UniformType.UNIFORM_BUFFER)
         .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
         .withCull(false)
         .withVertexFormat(LINE_FORMAT, Mode.LINES);
   }

   private static com.mojang.blaze3d.pipeline.RenderPipeline.Builder fills(String name, Mode mode) {
      return RenderPipeline.builder(new Snippet[]{RenderPipelines.MATRICES_PROJECTION_SNIPPET})
         .withLocation(id("pipeline/world_" + name))
         .withVertexShader(id("core/world_fill"))
         .withFragmentShader(id("core/world_fill"))
         .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
         .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, mode)
         .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false));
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
                     "retained world pass unavailable, pipeline="
                        + pipeline.getLocation()
                        + " did not compile (see the shader errors above); vanilla gizmos are drawing instead"
                  );
               }

               return false;
            }
         }

         return true;
      }
   }

   public static void clock(double travel, double period) {
      float wrapped = period > 0.0 ? (float)((travel % period + period) % period) : 0.0F;
      float p = (float)Math.max(0.0, period);
      if (wrapped != clockTravel || p != clockPeriod) {
         clockTravel = wrapped;
         clockPeriod = p;
         clockDirty = true;
      }
   }

   private static GpuBufferSlice clockSlice(GpuDevice device, CommandEncoder encoder, boolean animated) {
      boolean created = false;
      if (clock == null || clock.isClosed()) {
         clock = device.createBuffer(() -> "AshFall world clock", 136, 16L);
         clockDirty = true;
         created = true;
      }

      if (clockDirty && (animated || created)) {
         clockDirty = false;
         CLOCK_STAGING.clear();
         CLOCK_STAGING.putFloat(Float.isNaN(clockTravel) ? 0.0F : clockTravel)
            .putFloat(Float.isNaN(clockPeriod) ? 0.0F : clockPeriod)
            .putFloat(0.0F)
            .putFloat(0.0F);
         CLOCK_STAGING.flip();
         encoder.writeToBuffer(clock.slice(), CLOCK_STAGING);
      }

      return clock.slice();
   }

   public static RetainedPass.Batch batch(String label, boolean onTop) {
      RetainedPass.Batch batch = new RetainedPass.Batch(label, onTop);
      BATCHES.add(batch);
      return batch;
   }

   public static void drawStandard(Vec3 camera) {
      FrameRings.flush();
      draw(false, camera);
   }

   public static void drawOnTop(Vec3 camera) {
      draw(true, camera);
   }

   private static void draw(boolean onTop, Vec3 camera) {
      boolean any = false;
      boolean animated = false;
      int lineIndices = 0;
      int quadIndices = 0;

      for (RetainedPass.Batch batch : BATCHES) {
         if (batch.shown && batch.onTop == onTop && !batch.isEmpty()) {
            any = true;
            animated |= batch.animated;
            lineIndices = Math.max(lineIndices, batch.lines.count * 6);
            quadIndices = Math.max(quadIndices, Math.max(batch.quads.count, batch.discs.count) * 6);
         }
      }

      if (any && ready()) {
         boolean timed = FrameProfiler.tryBegin("gizmos");

         try {
            GpuDevice device = RenderSystem.getDevice();
            CommandEncoder encoder = device.createCommandEncoder();
            RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
            GpuTextureView colour = RenderSystem.outputColorTextureOverride != null ? RenderSystem.outputColorTextureOverride : target.getColorTextureView();
            GpuTextureView depth = target.useDepth
               ? (RenderSystem.outputDepthTextureOverride != null ? RenderSystem.outputDepthTextureOverride : target.getDepthTextureView())
               : null;
            if (onTop) {
               encoder.clearDepthTexture(target.getDepthTexture(), 1.0);
            }

            GpuBufferSlice clockBlock = clockSlice(device, encoder, animated);
            AutoStorageIndexBuffer lineSequence = RenderSystem.getSequentialBuffer(Mode.LINES);
            AutoStorageIndexBuffer quadSequence = RenderSystem.getSequentialBuffer(Mode.QUADS);
            GpuBuffer lineIndexBuffer = lineIndices > 0 ? lineSequence.getBuffer(lineIndices) : null;
            GpuBuffer quadIndexBuffer = quadIndices > 0 ? quadSequence.getBuffer(quadIndices) : null;
            Matrix4f modelView = RenderSystem.getModelViewMatrix();

            for (RetainedPass.Batch batchx : BATCHES) {
               if (batchx.shown && batchx.onTop == onTop && !batchx.isEmpty()) {
                  Vector3f offset = new Vector3f((float)(batchx.originX - camera.x), (float)(batchx.originY - camera.y), (float)(batchx.originZ - camera.z));
                  batchx.transform = RenderSystem.getDynamicUniforms().writeTransform(modelView, WHITE, offset, IDENTITY);
               }
            }

            RenderPass pass = encoder.createRenderPass(
               () -> onTop ? "AshFall world overlays (on top)" : "AshFall world overlays", colour, OptionalInt.empty(), depth, OptionalDouble.empty()
            );

            try {
               for (RetainedPass.Batch batchxx : BATCHES) {
                  if (batchxx.shown && batchxx.onTop == onTop && !batchxx.isEmpty()) {
                     batchxx.draw(pass, batchxx.transform, clockBlock, lineIndexBuffer, lineSequence.type(), quadIndexBuffer, quadSequence.type());
                  }
               }
            } catch (Throwable var26) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var25) {
                     var26.addSuppressed(var25);
                  }
               }

               throw var26;
            }

            if (pass != null) {
               pass.close();
            }
         } finally {
            if (timed) {
               FrameProfiler.end();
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
   public static final class Batch {
      private final String label;
      private final boolean onTop;
      private boolean shown;
      private boolean animated;
      private double originX;
      private double originY;
      private double originZ;
      private GpuBufferSlice transform;
      private final RetainedPass.Range quads = new RetainedPass.Range("quads");
      private final RetainedPass.Range fills = new RetainedPass.Range("fills");
      private final RetainedPass.Range lines = new RetainedPass.Range("lines");
      private final RetainedPass.Range points = new RetainedPass.Range("points");
      private final RetainedPass.Range discs = new RetainedPass.Range("discs");
      private final RetainedPass.Builder builder = new RetainedPass.Builder(this);

      private Batch(String label, boolean onTop) {
         this.label = label;
         this.onTop = onTop;
      }

      public boolean isEmpty() {
         return this.quads.count == 0 && this.fills.count == 0 && this.lines.count == 0 && this.points.count == 0 && this.discs.count == 0;
      }

      public void show(boolean shown) {
         this.shown = shown;
      }

      public RetainedPass.Builder begin(double originX, double originY, double originZ) {
         this.originX = originX;
         this.originY = originY;
         this.originZ = originZ;

         for (RetainedPass.Range range : new RetainedPass.Range[]{this.quads, this.fills, this.lines, this.points, this.discs}) {
            range.hiddenOpaque = 0;
            range.hiddenTranslucent = 0;
         }

         return this.builder.open(true);
      }

      public void hide(int[] mark) {
         this.quads.hiddenOpaque = mark[0] / (4 * RetainedPass.FILL_VERTEX);
         this.quads.hiddenTranslucent = mark[1] / (4 * RetainedPass.FILL_VERTEX);
         this.fills.hiddenOpaque = mark[2] / (3 * RetainedPass.FILL_VERTEX);
         this.fills.hiddenTranslucent = mark[3] / (3 * RetainedPass.FILL_VERTEX);
         this.lines.hiddenOpaque = mark[4] / (4 * RetainedPass.LINE_VERTEX);
         this.lines.hiddenTranslucent = mark[5] / (4 * RetainedPass.LINE_VERTEX);
         this.points.hiddenOpaque = mark[6] / RetainedPass.POINT_VERTEX;
         this.points.hiddenTranslucent = mark[7] / RetainedPass.POINT_VERTEX;
         this.discs.hiddenOpaque = mark[8] / (4 * RetainedPass.DISC_VERTEX);
         this.discs.hiddenTranslucent = mark[9] / (4 * RetainedPass.DISC_VERTEX);
      }

      public void moveTo(double x, double y, double z) {
         this.originX = x;
         this.originY = y;
         this.originZ = z;
      }

      public RetainedPass.Builder resume() {
         return this.builder.open(false);
      }

      public void release() {
         this.quads.release();
         this.fills.release();
         this.lines.release();
         this.points.release();
         this.discs.release();
         this.builder.discard();
         this.shown = false;
         this.animated = false;
      }

      private void draw(
         RenderPass pass,
         GpuBufferSlice transform,
         GpuBufferSlice clockBlock,
         GpuBuffer lineIndexBuffer,
         IndexType lineIndexType,
         GpuBuffer quadIndexBuffer,
         IndexType quadIndexType
      ) {
         for (int group = 0; group < 2; group++) {
            boolean opaqueGroup = group == 0;
            int quadFirst = this.quads.first(opaqueGroup);
            int quadCount = this.quads.drawn(opaqueGroup);
            if (quadCount > 0) {
               pass.setPipeline(RetainedPass.QUADS);
               RenderSystem.bindDefaultUniforms(pass);
               pass.setUniform("DynamicTransforms", transform);
               pass.setVertexBuffer(0, this.quads.buffer);
               pass.setIndexBuffer(quadIndexBuffer, quadIndexType);
               pass.drawIndexed(0, quadFirst * 6, quadCount * 6, 1);
            }

            int fillFirst = this.fills.first(opaqueGroup);
            int fillCount = this.fills.drawn(opaqueGroup);
            if (fillCount > 0) {
               pass.setPipeline(RetainedPass.FILLS);
               RenderSystem.bindDefaultUniforms(pass);
               pass.setUniform("DynamicTransforms", transform);
               pass.setVertexBuffer(0, this.fills.buffer);
               pass.draw(fillFirst * 3, fillCount * 3);
            }

            int discFirst = this.discs.first(opaqueGroup);
            int discCount = this.discs.drawn(opaqueGroup);
            if (discCount > 0) {
               pass.setPipeline(RetainedPass.DISCS);
               RenderSystem.bindDefaultUniforms(pass);
               pass.setUniform("DynamicTransforms", transform);
               pass.setUniform("AshFallWorld", clockBlock);
               pass.setVertexBuffer(0, this.discs.buffer);
               pass.setIndexBuffer(quadIndexBuffer, quadIndexType);
               pass.drawIndexed(0, discFirst * 6, discCount * 6, 1);
            }

            int lineFirst = this.lines.first(opaqueGroup);
            int lineCount = this.lines.drawn(opaqueGroup);
            if (lineCount > 0) {
               pass.setPipeline(opaqueGroup ? RetainedPass.LINES_OPAQUE : RetainedPass.LINES_TRANSLUCENT);
               RenderSystem.bindDefaultUniforms(pass);
               pass.setUniform("DynamicTransforms", transform);
               pass.setUniform("AshFallWorld", clockBlock);
               pass.setVertexBuffer(0, this.lines.buffer);
               pass.setIndexBuffer(lineIndexBuffer, lineIndexType);
               pass.drawIndexed(0, lineFirst * 6, lineCount * 6, 1);
            }

            int pointFirst = this.points.first(opaqueGroup);
            int pointCount = this.points.drawn(opaqueGroup);
            if (pointCount > 0) {
               pass.setPipeline(RetainedPass.POINTS);
               RenderSystem.bindDefaultUniforms(pass);
               pass.setUniform("DynamicTransforms", transform);
               pass.setVertexBuffer(0, this.points.buffer);
               pass.draw(pointFirst, pointCount);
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
   public static final class Builder {
      private final RetainedPass.Batch batch;
      private final RetainedPass.Sink[] quadSinks = new RetainedPass.Sink[]{new RetainedPass.Sink(), new RetainedPass.Sink()};
      private final RetainedPass.Sink[] fillSinks = new RetainedPass.Sink[]{new RetainedPass.Sink(), new RetainedPass.Sink()};
      private final RetainedPass.Sink[] lineSinks = new RetainedPass.Sink[]{new RetainedPass.Sink(), new RetainedPass.Sink()};
      private final RetainedPass.Sink[] pointSinks = new RetainedPass.Sink[]{new RetainedPass.Sink(), new RetainedPass.Sink()};
      private final RetainedPass.Sink[] discSinks = new RetainedPass.Sink[]{new RetainedPass.Sink(), new RetainedPass.Sink()};
      private boolean open;
      private boolean resumed;
      private boolean animated;
      private double originDX;
      private double originDY;
      private double originDZ;
      private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;

      private Builder(RetainedPass.Batch batch) {
         this.batch = batch;
      }

      private RetainedPass.Builder open(boolean fromScratch) {
         if (this.open) {
            throw new IllegalStateException("retained batch " + this.batch.label + " is still being built");
         } else {
            this.open = true;
            this.resumed = !fromScratch;
            this.originDX = this.batch.originX;
            this.originDY = this.batch.originY;
            this.originDZ = this.batch.originZ;
            if (fromScratch) {
               this.animated = false;
               this.discard();
            }

            return this;
         }
      }

      private void discard() {
         for (RetainedPass.Sink[] sinks : new RetainedPass.Sink[][]{this.quadSinks, this.fillSinks, this.lineSinks, this.pointSinks, this.discSinks}) {
            sinks[0].reset();
            sinks[1].reset();
         }
      }

      private static int group(int argb) {
         return argb >>> 24 < 255 ? 1 : 0;
      }

      public int[] mark() {
         return new int[]{
            this.quadSinks[0].used,
            this.quadSinks[1].used,
            this.fillSinks[0].used,
            this.fillSinks[1].used,
            this.lineSinks[0].used,
            this.lineSinks[1].used,
            this.pointSinks[0].used,
            this.pointSinks[1].used,
            this.discSinks[0].used,
            this.discSinks[1].used
         };
      }

      private static int rgba(int argb) {
         int r = argb >> 16 & 0xFF;
         int g = argb >> 8 & 0xFF;
         int b = argb & 0xFF;
         int a = argb >>> 24;
         return LITTLE_ENDIAN ? r | g << 8 | b << 16 | a << 24 : r << 24 | g << 16 | b << 8 | a;
      }

      public void line(Vec3 from, Vec3 to, int argb, float width) {
         this.line(from.x, from.y, from.z, to.x, to.y, to.z, argb, argb, width, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
      }

      public void line(
         double fx,
         double fy,
         double fz,
         double tx,
         double ty,
         double tz,
         int argb,
         int vivid,
         float width,
         float passAlpha,
         float travelled,
         float dashLength,
         float entryAngle,
         float exitAngle,
         float entryDistance,
         float span,
         float heading
      ) {
         int alpha = Math.round((argb >>> 24 & 0xFF) * passAlpha);
         if (dashLength > 0.0F || span > 0.0F) {
            this.animated = true;
         }

         int colour = rgba(argb);
         this.write(
            this.lineSinks[group(Math.min(255, alpha) << 24)],
            fx,
            fy,
            fz,
            tx,
            ty,
            tz,
            colour,
            vivid == argb ? colour : rgba(vivid),
            width,
            passAlpha,
            travelled,
            dashLength,
            entryAngle,
            exitAngle,
            entryDistance,
            span,
            heading
         );
      }

      private void write(
         RetainedPass.Sink sink,
         double fx,
         double fy,
         double fz,
         double tx,
         double ty,
         double tz,
         int colour,
         int vivid,
         float width,
         float passAlpha,
         float travelled,
         float dashLength,
         float entryAngle,
         float exitAngle,
         float entryDistance,
         float span,
         float heading
      ) {
         sink.reserve(4 * RetainedPass.LINE_VERTEX);
         long at = sink.address + sink.used;
         float ax = (float)(fx - this.originDX);
         float ay = (float)(fy - this.originDY);
         float az = (float)(fz - this.originDZ);
         float bx = (float)(tx - this.originDX);
         float by = (float)(ty - this.originDY);
         float bz = (float)(tz - this.originDZ);
         MemoryUtil.memPutFloat(at, ax);
         MemoryUtil.memPutFloat(at + 4L, ay);
         MemoryUtil.memPutFloat(at + 8L, az);
         MemoryUtil.memPutFloat(at + 12L, bx);
         MemoryUtil.memPutFloat(at + 16L, by);
         MemoryUtil.memPutFloat(at + 20L, bz);
         MemoryUtil.memPutInt(at + 24L, colour);
         MemoryUtil.memPutInt(at + 28L, vivid);
         MemoryUtil.memPutFloat(at + 32L, width);
         MemoryUtil.memPutFloat(at + 36L, travelled);
         MemoryUtil.memPutFloat(at + 40L, dashLength);
         MemoryUtil.memPutFloat(at + 44L, passAlpha);
         MemoryUtil.memPutFloat(at + 48L, entryAngle);
         MemoryUtil.memPutFloat(at + 52L, exitAngle);
         MemoryUtil.memPutFloat(at + 56L, entryDistance);
         MemoryUtil.memPutFloat(at + 60L, span);
         MemoryUtil.memPutFloat(at + 64L, heading);
         MemoryUtil.memCopy(at, at + RetainedPass.LINE_VERTEX, RetainedPass.LINE_VERTEX);
         long other = at + 2L * RetainedPass.LINE_VERTEX;
         MemoryUtil.memCopy(at, other, RetainedPass.LINE_VERTEX);
         MemoryUtil.memPutFloat(other, bx);
         MemoryUtil.memPutFloat(other + 4L, by);
         MemoryUtil.memPutFloat(other + 8L, bz);
         MemoryUtil.memPutFloat(other + 12L, ax);
         MemoryUtil.memPutFloat(other + 16L, ay);
         MemoryUtil.memPutFloat(other + 20L, az);
         MemoryUtil.memCopy(other, other + RetainedPass.LINE_VERTEX, RetainedPass.LINE_VERTEX);
         sink.used = sink.used + 4 * RetainedPass.LINE_VERTEX;
      }

      public void triangle(Vec3 a, Vec3 b, Vec3 c, int argb) {
         RetainedPass.Sink sink = this.fillSinks[group(argb)];
         sink.reserve(3 * RetainedPass.FILL_VERTEX);
         int colour = rgba(argb);
         long at = sink.address + sink.used;
         this.fillVertex(at, a.x, a.y, a.z, colour);
         this.fillVertex(at + RetainedPass.FILL_VERTEX, b.x, b.y, b.z, colour);
         this.fillVertex(at + 2L * RetainedPass.FILL_VERTEX, c.x, c.y, c.z, colour);
         sink.used = sink.used + 3 * RetainedPass.FILL_VERTEX;
      }

      public void disc(
         Vec3 centre,
         float radius,
         int argb,
         int fill,
         float width,
         boolean square,
         float entryAngle,
         float exitAngle,
         float entryDistance,
         float span,
         int vivid
      ) {
         if (span > 0.0F) {
            this.animated = true;
         }

         RetainedPass.Sink sink = this.discSinks[1];
         sink.reserve(4 * RetainedPass.DISC_VERTEX);
         long at = sink.address + sink.used;
         int stroke = rgba(argb);
         int bright = rgba(vivid);
         int inside = rgba(fill);

         for (int i = 0; i < 4; i++) {
            long v = at + (long)i * RetainedPass.DISC_VERTEX;
            MemoryUtil.memPutFloat(v, (float)(centre.x - this.originDX));
            MemoryUtil.memPutFloat(v + 4L, (float)(centre.y - this.originDY));
            MemoryUtil.memPutFloat(v + 8L, (float)(centre.z - this.originDZ));
            MemoryUtil.memPutInt(v + 12L, stroke);
            MemoryUtil.memPutInt(v + 16L, bright);
            MemoryUtil.memPutInt(v + 20L, inside);
            MemoryUtil.memPutFloat(v + 24L, radius);
            MemoryUtil.memPutFloat(v + 28L, square ? 1.0F : 0.0F);
            MemoryUtil.memPutFloat(v + 32L, width);
            MemoryUtil.memPutFloat(v + 36L, entryAngle);
            MemoryUtil.memPutFloat(v + 40L, exitAngle);
            MemoryUtil.memPutFloat(v + 44L, entryDistance);
            MemoryUtil.memPutFloat(v + 48L, span);
         }

         sink.used = sink.used + 4 * RetainedPass.DISC_VERTEX;
      }

      public void quad(
         double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz, double dx, double dy, double dz, int argb
      ) {
         this.quad(this.quadSinks[group(argb)], ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, rgba(argb));
      }

      private void quad(
         RetainedPass.Sink sink,
         double ax,
         double ay,
         double az,
         double bx,
         double by,
         double bz,
         double cx,
         double cy,
         double cz,
         double dx,
         double dy,
         double dz,
         int colour
      ) {
         sink.reserve(4 * RetainedPass.FILL_VERTEX);
         long at = sink.address + sink.used;
         this.fillVertex(at, ax, ay, az, colour);
         this.fillVertex(at + RetainedPass.FILL_VERTEX, bx, by, bz, colour);
         this.fillVertex(at + 2L * RetainedPass.FILL_VERTEX, cx, cy, cz, colour);
         this.fillVertex(at + 3L * RetainedPass.FILL_VERTEX, dx, dy, dz, colour);
         sink.used = sink.used + 4 * RetainedPass.FILL_VERTEX;
      }

      private void fillVertex(long at, double x, double y, double z, int colour) {
         MemoryUtil.memPutFloat(at, (float)(x - this.originDX));
         MemoryUtil.memPutFloat(at + 4L, (float)(y - this.originDY));
         MemoryUtil.memPutFloat(at + 8L, (float)(z - this.originDZ));
         MemoryUtil.memPutInt(at + 12L, colour);
      }

      public void point(Vec3 at, int argb, float size) {
         RetainedPass.Sink sink = this.pointSinks[group(argb)];
         sink.reserve(RetainedPass.POINT_VERTEX);
         long p = sink.address + sink.used;
         MemoryUtil.memPutFloat(p, (float)(at.x - this.originDX));
         MemoryUtil.memPutFloat(p + 4L, (float)(at.y - this.originDY));
         MemoryUtil.memPutFloat(p + 8L, (float)(at.z - this.originDZ));
         MemoryUtil.memPutInt(p + 12L, rgba(argb));
         MemoryUtil.memPutFloat(p + 16L, size);
         sink.used = sink.used + RetainedPass.POINT_VERTEX;
      }

      public void cuboid(AABB box, int stroke, float strokeWidth, int fill) {
         this.cuboid(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, stroke, strokeWidth, fill);
      }

      public void cuboid(double x0, double y0, double z0, double x1, double y1, double z1, int stroke, float strokeWidth, int fill) {
         if (fill != 0) {
            RetainedPass.Sink sink = this.quadSinks[group(fill)];
            int colour = rgba(fill);
            this.quad(sink, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, colour);
            this.quad(sink, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, colour);
            this.quad(sink, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, colour);
            this.quad(sink, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, colour);
            this.quad(sink, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, colour);
            this.quad(sink, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, colour);
         }

         if (stroke != 0 && strokeWidth > 0.0F) {
            RetainedPass.Sink sink = this.lineSinks[group(stroke)];
            int c = rgba(stroke);
            this.write(sink, x0, y0, z0, x1, y0, z0, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x0, y0, z0, x0, y1, z0, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x0, y0, z0, x0, y0, z1, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x1, y0, z0, x1, y1, z0, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x1, y1, z0, x0, y1, z0, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x0, y1, z0, x0, y1, z1, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x0, y1, z1, x0, y0, z1, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x0, y0, z1, x1, y0, z1, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x1, y0, z1, x1, y0, z0, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x0, y1, z1, x1, y1, z1, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x1, y0, z1, x1, y1, z1, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            this.write(sink, x1, y1, z0, x1, y1, z1, c, c, strokeWidth, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
         }
      }

      public void commit() {
         if (!this.open) {
            throw new IllegalStateException("retained batch " + this.batch.label + " is not being built");
         } else {
            this.open = false;
            RetainedPass.Batch target = this.batch;
            GpuDevice device = RenderSystem.getDevice();
            CommandEncoder encoder = device.createCommandEncoder();
            target.quads.upload(device, encoder, target.label, this.quadSinks[0], this.quadSinks[1], 4, RetainedPass.FILL_VERTEX, this.resumed);
            target.fills.upload(device, encoder, target.label, this.fillSinks[0], this.fillSinks[1], 3, RetainedPass.FILL_VERTEX, this.resumed);
            target.lines.upload(device, encoder, target.label, this.lineSinks[0], this.lineSinks[1], 4, RetainedPass.LINE_VERTEX, this.resumed);
            target.points.upload(device, encoder, target.label, this.pointSinks[0], this.pointSinks[1], 1, RetainedPass.POINT_VERTEX, this.resumed);
            target.discs.upload(device, encoder, target.label, this.discSinks[0], this.discSinks[1], 4, RetainedPass.DISC_VERTEX, this.resumed);
            target.animated = this.animated;
            target.shown = true;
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
   private static final class Range {
      final String kind;
      GpuBuffer buffer;
      int opaque;
      int count;
      int uploadedOpaque;
      int uploadedTranslucent;
      int hiddenOpaque;
      int hiddenTranslucent;

      Range(String kind) {
         this.kind = kind;
      }

      int first(boolean opaqueGroup) {
         return opaqueGroup ? this.hiddenOpaque : this.opaque + this.hiddenTranslucent;
      }

      int drawn(boolean opaqueGroup) {
         return opaqueGroup ? this.opaque - this.hiddenOpaque : this.count - this.opaque - this.hiddenTranslucent;
      }

      void upload(
         GpuDevice device,
         CommandEncoder encoder,
         String label,
         RetainedPass.Sink opaqueSink,
         RetainedPass.Sink translucentSink,
         int verticesPerPrimitive,
         int vertexSize,
         boolean resumed
      ) {
         int opaqueBytes = opaqueSink.used;
         int translucentBytes = translucentSink.used;
         int needed = opaqueBytes + translucentBytes;
         this.opaque = opaqueBytes / (verticesPerPrimitive * vertexSize);
         this.count = needed / (verticesPerPrimitive * vertexSize);
         if (needed == 0) {
            this.uploadedOpaque = 0;
            this.uploadedTranslucent = 0;
         } else {
            boolean fresh = false;
            if (this.buffer == null || this.buffer.isClosed() || this.buffer.size() < needed) {
               if (this.buffer != null && !this.buffer.isClosed()) {
                  this.buffer.close();
               }

               long capacity = Math.max(needed + needed / 2, 4096L);
               this.buffer = device.createBuffer(() -> "AshFall " + label + " " + this.kind, 40, capacity);
               fresh = true;
            }

            boolean appendOnly = resumed && !fresh && opaqueBytes == this.uploadedOpaque && translucentBytes >= this.uploadedTranslucent;
            if (opaqueBytes > 0 && !appendOnly) {
               encoder.writeToBuffer(this.buffer.slice(0L, opaqueBytes), opaqueSink.view(0));
            }

            int translucentFrom = appendOnly ? this.uploadedTranslucent : 0;
            if (translucentBytes > translucentFrom) {
               encoder.writeToBuffer(
                  this.buffer.slice(opaqueBytes + translucentFrom, translucentBytes - translucentFrom), translucentSink.view(translucentFrom)
               );
            }

            this.uploadedOpaque = opaqueBytes;
            this.uploadedTranslucent = translucentBytes;
         }
      }

      void release() {
         if (this.buffer != null && !this.buffer.isClosed()) {
            this.buffer.close();
         }

         this.buffer = null;
         this.opaque = 0;
         this.count = 0;
         this.uploadedOpaque = 0;
         this.uploadedTranslucent = 0;
         this.hiddenOpaque = 0;
         this.hiddenTranslucent = 0;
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
   static final class Sink {
      ByteBuffer buffer = MemoryUtil.memAlloc(65536);
      long address = MemoryUtil.memAddress(this.buffer, 0);
      int used;

      void reserve(int bytes) {
         int needed = this.used + bytes;
         if (needed > this.buffer.capacity()) {
            int capacity = this.buffer.capacity();

            while (capacity < needed) {
               capacity *= 2;
            }

            this.buffer = MemoryUtil.memRealloc(this.buffer, capacity);
            this.address = MemoryUtil.memAddress(this.buffer, 0);
         }
      }

      ByteBuffer view(int from) {
         return this.buffer.slice(from, this.used - from);
      }

      void reset() {
         this.used = 0;
      }
   }
}
