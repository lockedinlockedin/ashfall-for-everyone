package com.notmeower.client.render.sky;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.NativeImage.Format;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.procedural.FieldPipeline;
import com.notmeower.client.render.procedural.FieldPipeline$Block;
import com.notmeower.client.render.sky.SkyPass.CubeMap;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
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
public final class SkyPass {
   private static final float[] CUBE = cube(16.0F);
   private static final RenderPipeline ASSET = sky("sky_asset", "sky_asset", true, false)
      .withUniform("SkyAsset", UniformType.UNIFORM_BUFFER)
      .withSampler("SkySampler")
      .build();
   private static final RenderPipeline ASSET_OCCLUDED = sky("sky_asset_occluded", "sky_asset", true, true)
      .withUniform("SkyAsset", UniformType.UNIFORM_BUFFER)
      .withSampler("SkySampler")
      .build();
   private static final RenderPipeline PROCEDURAL = sky("sky_procedural", "sky_procedural", false, false)
      .withUniform("SkyField", UniformType.UNIFORM_BUFFER)
      .build();
   private static final RenderPipeline PROCEDURAL_OCCLUDED = sky("sky_procedural_occluded", "sky_procedural", false, true)
      .withUniform("SkyField", UniformType.UNIFORM_BUFFER)
      .build();
   private static final RenderPipeline UPSCALE = RenderPipeline.builder(new Snippet[0])
      .withLocation(id("pipeline/sky_upscale"))
      .withVertexShader("core/screenquad")
      .withFragmentShader("core/blit_screen")
      .withSampler("InSampler")
      .withVertexFormat(DefaultVertexFormat.EMPTY, Mode.TRIANGLES)
      .withCull(false)
      .withDepthStencilState(Optional.empty())
      .build();
   private static final FieldPipeline$Block VIEW = new FieldPipeline$Block("sky view", 80);
   private static final FieldPipeline$Block ASSET_BLOCK = new FieldPipeline$Block("sky asset", 32);
   private static final FieldPipeline$Block FIELD_BLOCK = new FieldPipeline$Block("sky field", 96);
   private static GpuBuffer vertices;
   private static boolean occluding;
   private static GpuTextureView into;
   private static TextureTarget scaled;

   private static float[] cube(float s) {
      float[][] corners = new float[][]{{-s, -s, -s}, {s, -s, -s}, {s, s, -s}, {-s, s, -s}, {-s, -s, s}, {s, -s, s}, {s, s, s}, {-s, s, s}};
      int[][] faces = new int[][]{{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}};
      float[] out = new float[108];
      int at = 0;

      for (int[] face : faces) {
         int[] order = new int[]{face[0], face[1], face[2], face[0], face[2], face[3]};

         for (int corner : order) {
            out[at++] = corners[corner][0];
            out[at++] = corners[corner][1];
            out[at++] = corners[corner][2];
         }
      }

      return out;
   }

   private static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath("ashfall", path);
   }

   private static Builder sky(String name, String fragment, boolean blend, boolean occluded) {
      Builder builder = RenderPipeline.builder(new Snippet[0])
         .withLocation(id("pipeline/" + name))
         .withVertexShader(id("core/sky"))
         .withFragmentShader(id("core/" + fragment))
         .withUniform("SkyView", UniformType.UNIFORM_BUFFER)
         .withVertexFormat(DefaultVertexFormat.POSITION, Mode.TRIANGLES)
         .withCull(false)
         .withColorTargetState(blend ? new ColorTargetState(BlendFunction.TRANSLUCENT) : ColorTargetState.DEFAULT);
      if (occluded) {
         builder.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false));
      } else {
         builder.withDepthStencilState(Optional.empty());
      }

      return builder;
   }

   public static <T> T occluded(Supplier<T> draw) {
      occluding = true;

      Object var1;
      try {
         var1 = draw.get();
      } finally {
         occluding = false;
      }

      return (T)var1;
   }

   public static <T> T into(GpuTextureView colour, Supplier<T> draw) {
      into = colour;

      Object var2;
      try {
         var2 = draw.get();
      } finally {
         into = null;
      }

      return (T)var2;
   }

   private SkyPass() {
   }

   public static boolean drawAsset(
      Matrix4f viewProjection, CubeMap cubeMap, float red, float green, float blue, float brightness, float opacity, float rotation
   ) {
      if (cubeMap != null && cubeMap.view() != null) {
         RenderPipeline pipeline = occluding ? ASSET_OCCLUDED : ASSET;
         if (FieldPipeline.ready(pipeline) && ensureVertices()) {
            ASSET_BLOCK.begin().vec4(red, green, blue, brightness).vec4(opacity, rotation, 0.0F, 0.0F);
            GpuBufferSlice params = ASSET_BLOCK.write();
            GpuBufferSlice view = writeView(viewProjection);
            boolean timed = FrameProfiler.tryBegin("sky");

            try {
               RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
               if (into != null || main != null && main.getColorTextureView() != null) {
                  RenderPass pass = pass("AshFall sky", main, occluding);

                  boolean var14;
                  label183: {
                     try {
                        if (pass == null) {
                           var14 = false;
                           break label183;
                        }

                        pass.setPipeline(pipeline);
                        pass.setUniform("SkyView", view);
                        pass.setUniform("SkyAsset", params);
                        pass.bindTexture("SkySampler", cubeMap.view(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                        pass.setVertexBuffer(0, vertices);
                        pass.draw(0, 36);
                     } catch (Throwable var21) {
                        if (pass != null) {
                           try {
                              pass.close();
                           } catch (Throwable var20) {
                              var21.addSuppressed(var20);
                           }
                        }

                        throw var21;
                     }

                     if (pass != null) {
                        pass.close();
                     }

                     return true;
                  }

                  if (pass != null) {
                     pass.close();
                  }

                  return var14;
               } else {
                  return false;
               }
            } finally {
               if (timed) {
                  FrameProfiler.end();
               }
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean drawProcedural(
      Matrix4f viewProjection,
      int preset,
      float time,
      float[] primary,
      float[] secondary,
      float[] accent,
      float intensity,
      float scale,
      float stars,
      float detail,
      float twinkle,
      float vignette,
      float extreme,
      int divisor
   ) {
      RenderPipeline pipeline = occluding ? PROCEDURAL_OCCLUDED : PROCEDURAL;
      if (FieldPipeline.ready(pipeline) && ensureVertices()) {
         FIELD_BLOCK.begin()
            .vec4(primary[0], primary[1], primary[2], 0.0F)
            .vec4(secondary[0], secondary[1], secondary[2], 0.0F)
            .vec4(accent[0], accent[1], accent[2], 0.0F)
            .vec4(preset, time, intensity, scale)
            .vec4(stars, detail, twinkle, vignette)
            .vec4(extreme, 0.0F, 0.0F, 0.0F);
         GpuBufferSlice params = FIELD_BLOCK.write();
         GpuBufferSlice view = writeView(viewProjection);
         boolean timed = FrameProfiler.tryBegin("sky");

         try {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (into != null || main != null && main.getColorTextureView() != null) {
               TextureTarget reduced = into == null && !occluding && divisor > 1 ? scaledFor(main, divisor) : null;
               GpuTextureView colour = reduced != null ? reduced.getColorTextureView() : null;
               CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
               RenderPass pass = reduced != null
                  ? encoder.createRenderPass(() -> "AshFall sky (reduced)", colour, OptionalInt.empty())
                  : pass("AshFall sky", main, occluding);

               boolean var23;
               label216: {
                  try {
                     if (pass == null) {
                        var23 = false;
                        break label216;
                     }

                     pass.setPipeline(pipeline);
                     pass.setUniform("SkyView", view);
                     pass.setUniform("SkyField", params);
                     pass.setVertexBuffer(0, vertices);
                     pass.draw(0, 36);
                  } catch (Throwable var30) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var29) {
                           var30.addSuppressed(var29);
                        }
                     }

                     throw var30;
                  }

                  if (pass != null) {
                     pass.close();
                  }

                  if (reduced != null) {
                     upscale(encoder, reduced, main);
                  }

                  return true;
               }

               if (pass != null) {
                  pass.close();
               }

               return var23;
            } else {
               return false;
            }
         } finally {
            if (timed) {
               FrameProfiler.end();
            }
         }
      } else {
         return false;
      }
   }

   private static RenderPass pass(String label, RenderTarget main, boolean withDepth) {
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      if (into != null) {
         return encoder.createRenderPass(() -> label + " (preview)", into, OptionalInt.empty());
      } else {
         GpuTextureView colour = main.getColorTextureView();
         if (withDepth) {
            GpuTextureView depth = main.getDepthTextureView();
            return depth == null ? null : encoder.createRenderPass(() -> label, colour, OptionalInt.empty(), depth, OptionalDouble.empty());
         } else {
            return encoder.createRenderPass(() -> label, colour, OptionalInt.empty());
         }
      }
   }

   private static GpuBufferSlice writeView(Matrix4f viewProjection) {
      VIEW.begin();
      VIEW.vec4(viewProjection.m00(), viewProjection.m01(), viewProjection.m02(), viewProjection.m03());
      VIEW.vec4(viewProjection.m10(), viewProjection.m11(), viewProjection.m12(), viewProjection.m13());
      VIEW.vec4(viewProjection.m20(), viewProjection.m21(), viewProjection.m22(), viewProjection.m23());
      VIEW.vec4(viewProjection.m30(), viewProjection.m31(), viewProjection.m32(), viewProjection.m33());
      VIEW.vec4(occluding ? 1.0F : 0.0F, 0.0F, 0.0F, 0.0F);
      return VIEW.write();
   }

   private static boolean ensureVertices() {
      if (vertices != null && !vertices.isClosed()) {
         return true;
      } else {
         try {
            ByteBuffer data = MemoryUtil.memAlloc(CUBE.length * 4);

            try {
               data.order(ByteOrder.nativeOrder());

               for (float value : CUBE) {
                  data.putFloat(value);
               }

               data.flip();
               vertices = RenderSystem.getDevice().createBuffer(() -> "AshFall sky cube", 32, data);
            } finally {
               MemoryUtil.memFree(data);
            }

            return true;
         } catch (RuntimeException var9) {
            Logger.error("custom sky could not start: " + var9);
            return false;
         }
      }
   }

   private static TextureTarget scaledFor(RenderTarget main, int divisor) {
      int width = Math.max(1, main.width / divisor);
      int height = Math.max(1, main.height / divisor);
      if (scaled != null && scaled.width == width && scaled.height == height && scaled.getColorTexture() != null && !scaled.getColorTexture().isClosed()) {
         return scaled;
      } else {
         releaseScaled();

         try {
            scaled = new TextureTarget("AshFall sky reduced", width, height, false);
            return scaled;
         } catch (RuntimeException var5) {
            scaled = null;
            return null;
         }
      }
   }

   private static void upscale(CommandEncoder encoder, TextureTarget reduced, RenderTarget main) {
      if (FieldPipeline.ready(UPSCALE)) {
         GpuTextureView source = reduced.getColorTextureView();
         GpuTextureView colour = main.getColorTextureView();
         if (source != null && colour != null) {
            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            RenderPass pass = encoder.createRenderPass(() -> "AshFall sky upscale", colour, OptionalInt.empty());

            try {
               pass.setPipeline(UPSCALE);
               pass.bindTexture("InSampler", source, linear);
               pass.draw(0, 3);
            } catch (Throwable var10) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var9) {
                     var10.addSuppressed(var9);
                  }
               }

               throw var10;
            }

            if (pass != null) {
               pass.close();
            }
         }
      }
   }

   private static void releaseScaled() {
      if (scaled != null) {
         scaled.destroyBuffers();
      }

      scaled = null;
   }

   public static CubeMap uploadCubeMap(BufferedImage[] faces) {
      int width = faces[0].getWidth();
      int height = faces[0].getHeight();
      GpuTexture texture = RenderSystem.getDevice().createTexture(() -> "AshFall sky", 21, TextureFormat.RGBA8, width, height, 6, 1);
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

      for (int face = 0; face < 6; face++) {
         BufferedImage image = faces[face];
         int w = image.getWidth();
         int h = image.getHeight();
         ByteBuffer pixels = MemoryUtil.memAlloc(width * height * 4);
         int[] row = new int[width];

         try {
            for (int y = height - 1; y >= 0; y--) {
               Arrays.fill(row, 0);
               if (y < h) {
                  image.getRGB(0, y, Math.min(w, width), 1, row, 0, width);
               }

               for (int x = 0; x < width; x++) {
                  int argb = row[x];
                  pixels.put((byte)(argb >> 16 & 0xFF));
                  pixels.put((byte)(argb >> 8 & 0xFF));
                  pixels.put((byte)(argb & 0xFF));
                  pixels.put((byte)(argb >>> 24));
               }
            }

            pixels.flip();
            encoder.writeToTexture(texture, pixels, Format.RGBA, 0, face, 0, 0, width, height);
         } finally {
            MemoryUtil.memFree(pixels);
         }
      }

      return new CubeMap(texture, RenderSystem.getDevice().createTextureView(texture));
   }

   public static void release(CubeMap cubeMap) {
      if (cubeMap != null) {
         cubeMap.close();
      }
   }

   public static void onDisplayReset() {
      releaseScaled();
   }
}
