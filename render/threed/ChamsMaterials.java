package com.notmeower.client.render.threed;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.notmeower.client.mixin.AccessorRenderSetup;
import com.notmeower.client.mixin.AccessorRenderType;
import com.notmeower.client.mixin.InvokerRenderSetup;
import com.notmeower.client.render.procedural.FieldPipeline;
import com.notmeower.client.render.threed.ChamsMaterials.PipelineKey;
import com.notmeower.client.render.threed.ChamsMaterials.TypeKey;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup.OutlineProperty;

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
public final class ChamsMaterials {
   public static final String[] NAMES = new String[]{"Default", "Flat", "Glow", "Chrome", "Ghost", "Plasma", "Iridescent"};
   public static final int GHOST = 4;
   private static final int MAX_CACHED = 512;
   private static final Map<TypeKey, RenderType> TYPES = new HashMap();
   private static final Map<PipelineKey, RenderPipeline> PIPELINES = new HashMap();
   private static final Map<PipelineKey, Boolean> READY = new HashMap();

   private ChamsMaterials() {
   }

   public static int of(String name) {
      for (int i = 1; i < NAMES.length; i++) {
         if (NAMES[i].equals(name)) {
            return i;
         }
      }

      return 0;
   }

   public static RenderType type(RenderType original, int material, boolean hidden) {
      if (material > 0 && material < NAMES.length && original != null) {
         if (TYPES.size() > 512) {
            TYPES.clear();
         }

         TypeKey key = new TypeKey(original, material, hidden);
         RenderType known = (RenderType)TYPES.get(key);
         if (known == null && !TYPES.containsKey(key)) {
            RenderType built = build(original, material, hidden);
            TYPES.put(key, built);
            return built;
         } else {
            return known;
         }
      } else {
         return null;
      }
   }

   private static RenderType build(RenderType original, int material, boolean hidden) {
      RenderPipeline from = original.pipeline();
      VertexFormat format = from.getVertexFormat();
      if (format.contains(VertexFormatElement.NORMAL)
         && format.contains(VertexFormatElement.UV0)
         && format.contains(VertexFormatElement.COLOR)
         && format.contains(VertexFormatElement.UV2)) {
         PipelineKey pipelineKey = new PipelineKey(format, from.getVertexFormatMode(), from.isCull(), material, hidden);
         RenderPipeline pipeline = (RenderPipeline)PIPELINES.computeIfAbsent(pipelineKey, ChamsMaterials::pipeline);
         Boolean ready = (Boolean)READY.get(pipelineKey);
         if (ready == null) {
            ready = FieldPipeline.ready(pipeline);
            if (!ready && Minecraft.getInstance().getOverlay() != null) {
               return null;
            }

            READY.put(pipelineKey, ready);
         }

         if (!ready) {
            return null;
         } else {
            RenderSetup setup = ((AccessorRenderType)original).ashfall$setup();
            AccessorRenderSetup fields = (AccessorRenderSetup)setup;
            Map textures = new HashMap();
            Object skin = fields.ashfall$textures().get("Sampler0");
            if (skin != null) {
               textures.put("Sampler0", skin);
            }

            return RenderType.create(
               "ashfall_chams_material",
               InvokerRenderSetup.ashfall$create(
                  pipeline,
                  textures,
                  false,
                  false,
                  fields.ashfall$layeringTransform(),
                  fields.ashfall$outputTarget(),
                  fields.ashfall$textureTransform(),
                  hidden ? OutlineProperty.NONE : fields.ashfall$outlineProperty(),
                  false,
                  true,
                  fields.ashfall$bufferSize()
               )
            );
         }
      } else {
         return null;
      }
   }

   private static RenderPipeline pipeline(PipelineKey key) {
      boolean ghost = key.material() == 4;
      return RenderPipeline.builder(new Snippet[]{RenderPipelines.MATRICES_PROJECTION_SNIPPET, RenderPipelines.GLOBALS_SNIPPET})
         .withLocation(
            FieldPipeline.id(
               "pipeline/chams_material_"
                  + key.material()
                  + (key.hidden() ? "_hidden" : "_shown")
                  + (key.cull() ? "" : "_both")
                  + "_"
                  + Integer.toHexString(System.identityHashCode(key.format()))
            )
         )
         .withVertexShader(FieldPipeline.id("core/chams_material"))
         .withFragmentShader(FieldPipeline.id("core/chams_material"))
         .withShaderDefine("MATERIAL", key.material())
         .withSampler("Sampler0")
         .withVertexFormat(key.format(), key.mode())
         .withCull(key.cull())
         .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
         .withDepthStencilState(
            key.hidden() ? new DepthStencilState(CompareOp.GREATER_THAN, false) : new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, !ghost)
         )
         .build();
   }
}
