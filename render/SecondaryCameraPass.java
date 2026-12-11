package com.notmeower.client.render;

import com.mojang.blaze3d.ProjectionType;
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
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.movement.EtherwarpModule;
import com.notmeower.client.mixin.AccessorGameRenderer;
import com.notmeower.client.mixin.AccessorLevelRenderer;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.mixin.AccessorRenderSystem;
import com.notmeower.client.render.procedural.FieldPipeline;
import com.notmeower.client.render.procedural.FieldPipeline$Block;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.OptionalInt;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.renderer.DynamicUniforms;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.fog.FogRenderer.FogMode;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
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
public final class SecondaryCameraPass {
   private static final RenderPipeline PICTURE = FieldPipeline.builder("camera", "camera", "camera", "CameraRect")
      .withSampler("CameraSampler")
      .withColorTargetState(ColorTargetState.DEFAULT)
      .build();
   private static final RenderPipeline MARKER = RenderPipeline.builder(new Snippet[0])
      .withLocation(FieldPipeline.id("pipeline/camera_marker"))
      .withVertexShader(FieldPipeline.id("core/camera_marker"))
      .withFragmentShader(FieldPipeline.id("core/camera_marker"))
      .withUniform("CameraRect", UniformType.UNIFORM_BUFFER)
      .withVertexFormat(DefaultVertexFormat.POSITION, Mode.TRIANGLES)
      .withCull(false)
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
      .build();
   private static final FieldPipeline$Block RECT = new FieldPipeline$Block("camera rect", 32);
   private static final int PREVIEW_WIDTH = 384;
   private static final int PREVIEW_HEIGHT = 216;
   private static final int UPDATE_INTERVAL_TICKS = 2;
   private static final int[][] BOX_EDGES = new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
   private static TextureTarget target;
   private static GpuBuffer markerBuffer;
   private static float[] markerVertices = new float[0];
   private static int markerVertexCount;
   private static boolean renderFailureLogged;
   private static boolean rendered;
   private static BlockPos lastCandidate;
   private static BlockPos lastTarget;
   private static BlockPos lastFocus;
   private static Aim lastAim;
   private static long lastGameTime = Long.MIN_VALUE;
   private static DynamicUniforms uniforms;
   private static final LevelRenderState LEVEL_STATE = new LevelRenderState();
   private static boolean preparingChunks;
   private static boolean renderingSecondary;
   private static boolean terrainUniformsClaimed;
   private static boolean terrainUniformsWarned;
   private static final boolean SODIUM = FabricLoader.getInstance().isModLoaded("sodium");
   private static boolean pending;
   private static BlockPos pendingCandidate;
   private static BlockPos pendingTarget;
   private static BlockPos pendingFocus;
   private static Aim pendingAim;
   private static long pendingGameTime;

   private SecondaryCameraPass() {
   }

   public static boolean isPreparingChunks() {
      return preparingChunks;
   }

   public static boolean renderingSecondary() {
      return renderingSecondary;
   }

   public static boolean claimTerrainUniforms() {
      if (renderingSecondary && !terrainUniformsClaimed) {
         terrainUniformsClaimed = true;
         return true;
      } else {
         return false;
      }
   }

   public static void capture(BlockPos candidate, BlockPos targetBlock, BlockPos focus, Aim aim) {
      pending = false;
      Minecraft minecraft = Minecraft.getInstance();
      RenderTarget original = minecraft.getMainRenderTarget();
      if (original != null
         && original.width > 0
         && original.height > 0
         && minecraft.level != null
         && candidate != null
         && targetBlock != null
         && focus != null
         && aim != null) {
         if (ensureTarget(384, 216) && FieldPipeline.ready(PICTURE)) {
            long gameTime = minecraft.level.getGameTime();
            if (!rendered
               || gameTime - lastGameTime >= 2L
               || !candidate.equals(lastCandidate)
               || !targetBlock.equals(lastTarget)
               || !focus.equals(lastFocus)
               || !aim.equals(lastAim)) {
               LevelRenderState mainLevelState = ((AccessorLevelRenderer)minecraft.levelRenderer).ashfall$levelRenderState();
               LEVEL_STATE.reset();
               LEVEL_STATE.entityRenderStates.addAll(mainLevelState.entityRenderStates);
               LEVEL_STATE.blockEntityRenderStates.addAll(mainLevelState.blockEntityRenderStates);
               LEVEL_STATE.blockBreakingRenderStates.addAll(mainLevelState.blockBreakingRenderStates);
               LEVEL_STATE.haveGlowingEntities = false;
               pendingCandidate = candidate.immutable();
               pendingTarget = targetBlock.immutable();
               pendingFocus = focus.immutable();
               pendingAim = aim;
               pendingGameTime = gameTime;
               pending = true;
            }
         } else {
            rendered = false;
         }
      } else {
         rendered = false;
      }
   }

   public static void flush(GameRenderer renderer, DeltaTracker deltaTracker) {
      if (pending) {
         pending = false;
         Minecraft minecraft = Minecraft.getInstance();
         RenderTarget original = minecraft.getMainRenderTarget();
         if (original != null && original.width > 0 && original.height > 0 && minecraft.level != null) {
            BlockPos candidate = pendingCandidate;
            BlockPos targetBlock = pendingTarget;
            BlockPos focus = pendingFocus;
            Aim aim = pendingAim;
            long gameTime = pendingGameTime;
            rendered = false;
            GameRenderState game = renderer.getGameRenderState();
            AccessorLevelRenderer levelAccess = (AccessorLevelRenderer)minecraft.levelRenderer;
            LevelRenderState mainLevelState = levelAccess.ashfall$levelRenderState();
            CameraRenderState mainCamera = game.levelRenderState.cameraRenderState;
            if (mainCamera != null && mainCamera.projectionMatrix != null) {
               double x = candidate.getX() + 0.5;
               double y = candidate.getY() + EtherwarpModule.cameraEyeOffset();
               double z = candidate.getZ() + 0.5;
               CameraRenderState camera = new CameraRenderState();
               camera.initialized = true;
               camera.isPanoramicMode = true;
               camera.pos = new Vec3(x, y, z);
               camera.blockPos = BlockPos.containing(camera.pos);
               camera.xRot = aim.pitch();
               camera.yRot = aim.yaw();
               camera.orientation.rotationYXZ((float) Math.PI - (float)Math.toRadians(camera.yRot), (float)(-Math.toRadians(camera.xRot)), 0.0F);
               camera.viewRotationMatrix.set(new Matrix4f().rotation(camera.orientation.conjugate(new Quaternionf())));
               camera.projectionMatrix.set(mainCamera.projectionMatrix);
               camera.cullFrustum = new Frustum(camera.viewRotationMatrix, new Matrix4f(camera.projectionMatrix));
               camera.cullFrustum.prepare(camera.pos.x, camera.pos.y, camera.pos.z);
               camera.fogType = mainCamera.fogType;
               camera.fogData = mainCamera.fogData;
               camera.hudFov = mainCamera.hudFov;
               camera.depthFar = mainCamera.depthFar;
               camera.entityRenderState = mainCamera.entityRenderState;
               if (uniforms == null) {
                  uniforms = new DynamicUniforms();
               }

               DynamicUniforms mainUniforms = RenderSystem.getDynamicUniforms();
               ObjectArrayList<RenderSection> visible = levelAccess.ashfall$visibleSections();
               ObjectArrayList<RenderSection> nearby = levelAccess.ashfall$nearbyVisibleSections();
               ObjectArrayList<RenderSection> savedVisible = new ObjectArrayList(visible);
               ObjectArrayList<RenderSection> savedNearby = new ObjectArrayList(nearby);
               visible.clear();
               nearby.clear();

               ChunkSectionsToRender sections;
               label293: {
                  try {
                     preparingChunks = true;
                     AccessorRenderSystem.ashfall$setDynamicUniforms(uniforms);
                     levelAccess.ashfall$sectionOcclusionGraph().addSectionsInFrustum(camera.cullFrustum, visible, nearby);
                     sections = minecraft.levelRenderer.prepareChunkRenders(camera.viewRotationMatrix);
                     break label293;
                  } catch (Throwable var55) {
                     AccessorRenderSystem.ashfall$setDynamicUniforms(mainUniforms);
                     uniforms.reset();
                     if (!renderFailureLogged) {
                        renderFailureLogged = true;
                        Logger.error("secondary camera chunk setup failed: " + var55.getClass().getSimpleName() + ": " + var55.getMessage());
                     }
                  } finally {
                     preparingChunks = false;
                     visible.clear();
                     visible.addAll(savedVisible);
                     nearby.clear();
                     nearby.addAll(savedNearby);
                  }

                  return;
               }

               if (sections == null) {
                  AccessorRenderSystem.ashfall$setDynamicUniforms(mainUniforms);
                  uniforms.reset();
               } else {
                  AccessorGameRenderer access = (AccessorGameRenderer)renderer;
                  OptionsRenderState options = game.optionsRenderState;
                  WindowRenderState window = game.windowRenderState;
                  boolean rgss = options.textureFiltering == TextureFilteringMethod.RGSS;
                  Matrix4fStack modelView = RenderSystem.getModelViewStack();
                  boolean targetSwapped = false;
                  boolean stateSwapped = false;
                  boolean modelViewPushed = false;

                  try {
                     ((AccessorMinecraft)minecraft).ashfall$setMainRenderTarget(target);
                     targetSwapped = true;
                     LEVEL_STATE.cameraRenderState = camera;
                     levelAccess.ashfall$setLevelRenderState(LEVEL_STATE);
                     stateSwapped = true;
                     modelView.pushMatrix();
                     modelViewPushed = true;
                     modelView.identity();
                     access.ashfall$globalSettingsUniform()
                        .update(window.width, window.height, options.glintStrength, gameTime, deltaTracker, options.menuBackgroundBlurriness, camera.pos, rgss);
                     RenderSystem.setProjectionMatrix(
                        access.ashfall$levelProjectionMatrixBuffer().getBuffer(camera.projectionMatrix), ProjectionType.PERSPECTIVE
                     );
                     renderingSecondary = true;
                     terrainUniformsClaimed = false;

                     try {
                        minecraft.levelRenderer
                           .renderLevel(
                              access.ashfall$resourcePool(),
                              deltaTracker,
                              false,
                              camera,
                              camera.viewRotationMatrix,
                              access.ashfall$fogRenderer().getBuffer(FogMode.WORLD),
                              camera.fogData.color,
                              true,
                              sections
                           );
                     } finally {
                        renderingSecondary = false;
                     }

                     if (SODIUM && !terrainUniformsClaimed && !terrainUniformsWarned) {
                        terrainUniformsWarned = true;
                        Logger.error(
                           "secondary camera: sodium kept the player's terrain matrices for the preview, so its terrain is drawn along the player's view — MixinSodiumUniformBufferManager did not apply"
                        );
                     }

                     markerVertices = markerVertices(camera, targetBlock, focus);
                     markerVertexCount = markerVertices.length / 2;
                     rendered = true;
                     lastCandidate = candidate.immutable();
                     lastTarget = targetBlock.immutable();
                     lastFocus = focus.immutable();
                     lastAim = aim;
                     lastGameTime = gameTime;
                  } catch (Throwable var53) {
                     if (!renderFailureLogged) {
                        renderFailureLogged = true;
                        Logger.error("secondary camera render failed: " + var53.getClass().getSimpleName() + ": " + var53.getMessage());
                     }
                  } finally {
                     if (modelViewPushed) {
                        modelView.popMatrix();
                     }

                     if (targetSwapped) {
                        ((AccessorMinecraft)minecraft).ashfall$setMainRenderTarget(original);
                     }

                     if (stateSwapped) {
                        levelAccess.ashfall$setLevelRenderState(mainLevelState);
                     }

                     AccessorRenderSystem.ashfall$setDynamicUniforms(mainUniforms);
                     uniforms.reset();
                     access.ashfall$globalSettingsUniform()
                        .update(
                           window.width, window.height, options.glintStrength, gameTime, deltaTracker, options.menuBackgroundBlurriness, mainCamera.pos, rgss
                        );
                     RenderSystem.setProjectionMatrix(
                        ((AccessorGameRenderer)renderer).ashfall$levelProjectionMatrixBuffer().getBuffer(mainCamera.projectionMatrix),
                        ProjectionType.PERSPECTIVE
                     );
                  }
               }
            }
         } else {
            rendered = false;
         }
      }
   }

   public static void composite(float x, float y, float width, float height) {
      if (rendered && target != null && target.getColorTexture() != null && FieldPipeline.ready(PICTURE)) {
         Minecraft minecraft = Minecraft.getInstance();
         RenderTarget main = minecraft.getMainRenderTarget();
         if (main != null && main.width > 0 && main.height > 0) {
            GpuTextureView colour = main.getColorTextureView();
            GpuTextureView picture = target.getColorTextureView();
            if (colour != null && picture != null) {
               float scale = (float)minecraft.getWindow().getWidth() / Math.max(1, minecraft.getWindow().getGuiScaledWidth());
               int viewportWidth = Math.max(1, Math.round(width * scale));
               int viewportHeight = Math.max(1, Math.round(height * scale));
               int viewportX = Math.round(x * scale);
               int viewportY = minecraft.getWindow().getHeight() - Math.round((y + height) * scale);
               RECT.begin().vec4(main.width, main.height, 0.0F, 0.0F).vec4(viewportX, viewportY, viewportWidth, viewportHeight);
               GpuBufferSlice rect = RECT.write();
               boolean timed = FrameProfiler.tryBegin("camera");

               try {
                  CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                  int markerTriangleVertices = 0;
                  if (markerVertexCount > 0 && FieldPipeline.ready(MARKER)) {
                     float[] markerTriangles = thickLines(markerVertices, viewportWidth, viewportHeight, 3.0F);
                     markerTriangleVertices = markerTriangles.length / 2;
                     uploadMarker(encoder, markerTriangles);
                  }

                  RenderPass pass = encoder.createRenderPass(() -> "AshFall etherwarp preview", colour, OptionalInt.empty());

                  try {
                     pass.setPipeline(PICTURE);
                     pass.setUniform("CameraRect", rect);
                     pass.bindTexture("CameraSampler", picture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                     pass.draw(0, 6);
                     if (markerTriangleVertices > 0 && markerBuffer != null) {
                        pass.setPipeline(MARKER);
                        pass.setUniform("CameraRect", rect);
                        pass.setVertexBuffer(0, markerBuffer);
                        pass.draw(0, markerTriangleVertices);
                     }
                  } catch (Throwable var25) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var24) {
                           var25.addSuppressed(var24);
                        }
                     }

                     throw var25;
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
      }
   }

   private static void uploadMarker(CommandEncoder encoder, float[] triangles) {
      int vertices = triangles.length / 2;
      int bytes = vertices * 12;
      if (markerBuffer == null || markerBuffer.isClosed() || markerBuffer.size() < bytes) {
         if (markerBuffer != null && !markerBuffer.isClosed()) {
            markerBuffer.close();
         }

         markerBuffer = RenderSystem.getDevice().createBuffer(() -> "AshFall etherwarp marker", 40, Math.max(bytes + bytes / 2, 1024));
      }

      ByteBuffer data = MemoryUtil.memAlloc(bytes);

      try {
         data.order(ByteOrder.nativeOrder());

         for (int i = 0; i < vertices; i++) {
            data.putFloat(triangles[i * 2]).putFloat(triangles[i * 2 + 1]).putFloat(0.0F);
         }

         data.flip();
         encoder.writeToBuffer(markerBuffer.slice(0L, bytes), data);
      } finally {
         MemoryUtil.memFree(data);
      }
   }

   public static void discard() {
      rendered = false;
      pending = false;
      lastCandidate = null;
      lastTarget = null;
      lastFocus = null;
      lastAim = null;
      lastGameTime = Long.MIN_VALUE;
      renderFailureLogged = false;
      preparingChunks = false;
      markerVertices = new float[0];
      markerVertexCount = 0;
      if (uniforms != null) {
         DynamicUniforms discardedUniforms = uniforms;
         uniforms = null;
         RenderSystem.queueFencedTask(discardedUniforms::close);
      }

      if (target != null) {
         target.destroyBuffers();
         target = null;
      }

      if (markerBuffer != null && !markerBuffer.isClosed()) {
         markerBuffer.close();
      }

      markerBuffer = null;
   }

   public static void invalidate() {
      rendered = false;
      pending = false;
      lastCandidate = null;
      lastTarget = null;
      lastFocus = null;
      lastAim = null;
      lastGameTime = Long.MIN_VALUE;
      markerVertices = new float[0];
      markerVertexCount = 0;
   }

   private static boolean ensureTarget(int width, int height) {
      if (target != null && target.width == width && target.height == height && target.getColorTexture() != null && !target.getColorTexture().isClosed()) {
         return true;
      } else {
         discard();
         target = new TextureTarget("ashfall secondary camera", width, height, true);
         return target.getColorTexture() != null && target.getDepthTexture() != null;
      }
   }

   private static float[] markerVertices(CameraRenderState camera, BlockPos targetBlock, BlockPos landing) {
      float[] vertices = new float[BOX_EDGES.length * 2 * 2 * 2];
      int count = appendBox(
         vertices,
         0,
         camera,
         targetBlock.getX(),
         targetBlock.getY(),
         targetBlock.getZ(),
         targetBlock.getX() + 1.0,
         targetBlock.getY() + 1.0,
         targetBlock.getZ() + 1.0
      );
      count = appendBox(
         vertices, count, camera, landing.getX(), landing.getY(), landing.getZ(), landing.getX() + 1.0, landing.getY() + 0.08, landing.getZ() + 1.0
      );
      return count == vertices.length ? vertices : Arrays.copyOf(vertices, count);
   }

   private static int appendBox(
      float[] vertices, int offset, CameraRenderState camera, double minX, double minY, double minZ, double maxX, double maxY, double maxZ
   ) {
      double[][] corners = new double[][]{
         {minX, minY, minZ},
         {maxX, minY, minZ},
         {maxX, minY, maxZ},
         {minX, minY, maxZ},
         {minX, maxY, minZ},
         {maxX, maxY, minZ},
         {maxX, maxY, maxZ},
         {minX, maxY, maxZ}
      };
      Matrix4f viewProjection = new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix);
      Vector4f[] projected = new Vector4f[corners.length];

      for (int index = 0; index < corners.length; index++) {
         double[] corner = corners[index];
         projected[index] = viewProjection.transform(
            new Vector4f((float)(corner[0] - camera.pos.x), (float)(corner[1] - camera.pos.y), (float)(corner[2] - camera.pos.z), 1.0F)
         );
      }

      int written = offset;

      for (int[] edge : BOX_EDGES) {
         Vector4f from = projected[edge[0]];
         Vector4f to = projected[edge[1]];
         if (!(from.w <= 0.01F) && !(to.w <= 0.01F)) {
            vertices[written++] = from.x / from.w;
            vertices[written++] = from.y / from.w;
            vertices[written++] = to.x / to.w;
            vertices[written++] = to.y / to.w;
         }
      }

      return written;
   }

   private static float[] thickLines(float[] lines, int viewportWidth, int viewportHeight, float width) {
      float[] triangles = new float[lines.length / 4 * 12];
      int written = 0;
      float halfWidth = width * 0.5F;

      for (int index = 0; index + 3 < lines.length; index += 4) {
         float ax = lines[index];
         float ay = lines[index + 1];
         float bx = lines[index + 2];
         float by = lines[index + 3];
         float dx = (bx - ax) * viewportWidth * 0.5F;
         float dy = (by - ay) * viewportHeight * 0.5F;
         float length = (float)Math.sqrt(dx * dx + dy * dy);
         if (!(length < 0.01F)) {
            float offsetX = -dy / length * halfWidth * 2.0F / viewportWidth;
            float offsetY = dx / length * halfWidth * 2.0F / viewportHeight;
            float aLeftX = ax + offsetX;
            float aLeftY = ay + offsetY;
            float aRightX = ax - offsetX;
            float aRightY = ay - offsetY;
            float bLeftX = bx + offsetX;
            float bLeftY = by + offsetY;
            float bRightX = bx - offsetX;
            float bRightY = by - offsetY;
            triangles[written++] = aLeftX;
            triangles[written++] = aLeftY;
            triangles[written++] = aRightX;
            triangles[written++] = aRightY;
            triangles[written++] = bLeftX;
            triangles[written++] = bLeftY;
            triangles[written++] = bLeftX;
            triangles[written++] = bLeftY;
            triangles[written++] = aRightX;
            triangles[written++] = aRightY;
            triangles[written++] = bRightX;
            triangles[written++] = bRightY;
         }
      }

      return written == triangles.length ? triangles : Arrays.copyOf(triangles, written);
   }
}
