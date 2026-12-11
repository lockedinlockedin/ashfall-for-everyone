package com.notmeower.client.render.procedural;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.render.canvas.source.EmbeddedShaderSource;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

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
public final class FieldPipeline {
   private static final Set<RenderPipeline> UNAVAILABLE_REPORTED = new HashSet();
   private static final long START = System.currentTimeMillis();

   private FieldPipeline() {
   }

   public static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath("ashfall", path);
   }

   public static Builder builder(String name, String vertex, String fragment, String... blocks) {
      Builder builder = RenderPipeline.builder(new Snippet[0])
         .withLocation(id("pipeline/" + name))
         .withVertexShader(id("core/" + vertex))
         .withFragmentShader(id("core/" + fragment))
         .withVertexFormat(DefaultVertexFormat.EMPTY, Mode.TRIANGLES)
         .withCull(false)
         .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));

      for (String block : blocks) {
         builder.withUniform(block, UniformType.UNIFORM_BUFFER);
      }

      return builder;
   }

   public static boolean ready(RenderPipeline... pipelines) {
      if (Minecraft.getInstance().getOverlay() != null) {
         return false;
      } else {
         GpuDevice device = RenderSystem.getDevice();

         for (RenderPipeline pipeline : pipelines) {
            if (!device.precompilePipeline(pipeline, EmbeddedShaderSource.JAR).isValid()) {
               if (UNAVAILABLE_REPORTED.add(pipeline)) {
                  Logger.error("pass unavailable, pipeline=" + pipeline.getLocation() + " did not compile (see the shader errors above)");
               }

               return false;
            }
         }

         return true;
      }
   }

   public static float clock() {
      return (float)((System.currentTimeMillis() - START) / 1000.0);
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
   public static final class Block {
      private final String label;
      private final int size;
      private GpuBuffer buffer;
      private final ByteBuffer staging;
      private int at;

      public Block(String label, int size) {
         this.label = label;
         this.size = size;
         this.staging = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
      }

      public FieldPipeline.Block begin() {
         this.at = 0;
         return this;
      }

      public FieldPipeline.Block vec4(float x, float y, float z, float w) {
         this.staging.putFloat(this.at, x);
         this.staging.putFloat(this.at + 4, y);
         this.staging.putFloat(this.at + 8, z);
         this.staging.putFloat(this.at + 12, w);
         this.at += 16;
         return this;
      }

      public FieldPipeline.Block vec4At(int offset, float x, float y, float z, float w) {
         this.staging.putFloat(offset, x);
         this.staging.putFloat(offset + 4, y);
         this.staging.putFloat(offset + 8, z);
         this.staging.putFloat(offset + 12, w);
         return this;
      }

      public GpuBufferSlice write() {
         GpuDevice device = RenderSystem.getDevice();
         if (this.buffer == null || this.buffer.isClosed()) {
            this.buffer = device.createBuffer(() -> "AshFall " + this.label, 136, this.size);
         }

         this.staging.position(0).limit(this.size);
         device.createCommandEncoder().writeToBuffer(this.buffer.slice(), this.staging);
         return this.buffer.slice();
      }

      public GpuBufferSlice slice() {
         return this.buffer != null && !this.buffer.isClosed() ? this.buffer.slice() : null;
      }

      public void release() {
         if (this.buffer != null && !this.buffer.isClosed()) {
            this.buffer.close();
         }

         this.buffer = null;
      }
   }
}
