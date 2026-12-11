package com.notmeower.client.render.hand;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.procedural.FieldPipeline;
import com.notmeower.client.render.procedural.FieldPipeline$Block;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;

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
public final class HandPass {
   private static final RenderPipeline GLOW = FieldPipeline.builder("hand_glow", "hand_quad", "hand_glow", "HandGlow").withSampler("HandSampler").build();
   private static final RenderPipeline GRADIENT = FieldPipeline.builder("hand_gradient", "hand_quad", "hand_gradient", "HandGradient")
      .withSampler("HandSampler")
      .build();
   private static final RenderPipeline PLAIN = FieldPipeline.builder("hand_plain", "hand_quad", "hand_plain").withSampler("HandSampler").build();
   private static final RenderPipeline PROCEDURAL = FieldPipeline.builder("hand_procedural", "hand_quad", "hand_procedural", "HandField")
      .withSampler("HandSampler")
      .build();
   private static final FieldPipeline$Block GLOW_BLOCK = new FieldPipeline$Block("hand glow", 48);
   private static final FieldPipeline$Block GRADIENT_BLOCK = new FieldPipeline$Block("hand gradient", 96);
   private static final FieldPipeline$Block FIELD_BLOCK = new FieldPipeline$Block("hand field", 64);
   private static TextureTarget target;
   private static GpuTexture capturedAgainst;

   private HandPass() {
   }

   public static boolean capture() {
      release();
      RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
      if (main != null && main.width > 0 && main.height > 0 && FieldPipeline.ready(PLAIN)) {
         GpuTexture mainColour = main.getColorTexture();
         if (mainColour == null) {
            return false;
         } else {
            if (target == null
               || capturedAgainst != mainColour
               || target.width != main.width
               || target.height != main.height
               || target.getColorTexture() == null
               || target.getColorTexture().isClosed()) {
               discardTarget();
               target = new TextureTarget("ashfall hand", main.width, main.height, true);
               capturedAgainst = mainColour;
            }

            if (target.getColorTextureView() != null && target.getDepthTextureView() != null) {
               RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
               RenderSystem.outputColorTextureOverride = target.getColorTextureView();
               RenderSystem.outputDepthTextureOverride = target.getDepthTextureView();
               return true;
            } else {
               discardTarget();
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static void release() {
      RenderSystem.outputColorTextureOverride = null;
      RenderSystem.outputDepthTextureOverride = null;
   }

   public static boolean captured() {
      return target != null && target.getColorTexture() != null && !target.getColorTexture().isClosed();
   }

   private static float texelX() {
      return 1.0F / Math.max(1, target.width);
   }

   private static float texelY() {
      return 1.0F / Math.max(1, target.height);
   }

   public static void drawGlow(float red, float green, float blue, float radius, float mix, float alpha, boolean blur) {
      if (captured() && FieldPipeline.ready(GLOW)) {
         GLOW_BLOCK.begin().vec4(texelX(), texelY(), radius, mix).vec4(red, green, blue, alpha).vec4(blur ? 1.0F : 0.0F, 0.0F, 0.0F, 0.0F);
         draw(GLOW, "HandGlow", GLOW_BLOCK.write());
      }
   }

   public static void drawGradient(
      float[] first,
      float[] second,
      float[] third,
      boolean thirdOn,
      int direction,
      float scale,
      float fillAlpha,
      float[] outline,
      float outlineAlpha,
      float outlineWidth
   ) {
      if (captured() && FieldPipeline.ready(GRADIENT)) {
         GRADIENT_BLOCK.begin()
            .vec4(texelX(), texelY(), scale, fillAlpha)
            .vec4(first[0], first[1], first[2], 0.0F)
            .vec4(second[0], second[1], second[2], 0.0F)
            .vec4(third[0], third[1], third[2], thirdOn ? 1.0F : 0.0F)
            .vec4(outline[0], outline[1], outline[2], outlineAlpha)
            .vec4(direction, outlineWidth, 0.0F, 0.0F);
         draw(GRADIENT, "HandGradient", GRADIENT_BLOCK.write());
      }
   }

   public static void drawProcedural(
      int preset, float time, float scale, float intensity, float fillAlpha, float shade, float[] outline, float outlineAlpha, float outlineWidth
   ) {
      if (captured() && FieldPipeline.ready(PROCEDURAL)) {
         FIELD_BLOCK.begin()
            .vec4(texelX(), texelY(), preset, time)
            .vec4(scale, intensity, fillAlpha, shade)
            .vec4(outline[0], outline[1], outline[2], outlineAlpha)
            .vec4(outlineWidth, 0.0F, 0.0F, 0.0F);
         draw(PROCEDURAL, "HandField", FIELD_BLOCK.write());
      }
   }

   public static void drawCaptured() {
      if (captured() && FieldPipeline.ready(PLAIN)) {
         draw(PLAIN, null, null);
      }
   }

   private static void draw(RenderPipeline pipeline, String block, GpuBufferSlice slice) {
      RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
      if (main != null) {
         GpuTextureView colour = main.getColorTextureView();
         GpuTextureView hand = target.getColorTextureView();
         if (colour != null && hand != null) {
            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            boolean timed = FrameProfiler.tryBegin("hand");

            try {
               CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
               RenderPass pass = encoder.createRenderPass(() -> "AshFall hand", colour, OptionalInt.empty());

               try {
                  pass.setPipeline(pipeline);
                  if (block != null) {
                     pass.setUniform(block, slice);
                  }

                  pass.bindTexture("HandSampler", hand, linear);
                  pass.draw(0, 3);
               } catch (Throwable var17) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var16) {
                        var17.addSuppressed(var16);
                     }
                  }

                  throw var17;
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

   private static void discardTarget() {
      if (target != null) {
         target.destroyBuffers();
      }

      target = null;
      capturedAgainst = null;
   }

   public static void onDisplayReset() {
      release();
      discardTarget();
   }
}
