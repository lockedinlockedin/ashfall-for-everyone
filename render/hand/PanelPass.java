package com.notmeower.client.render.hand;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.notmeower.client.render.hand.PanelPass.Panel;
import com.notmeower.client.render.procedural.FieldPipeline;
import com.notmeower.client.render.procedural.FieldPipeline$Block;
import com.notmeower.client.render.procedural.Procedural;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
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
public final class PanelPass {
   public static final String[] PRESETS = Procedural.PRESETS;
   private static final int MAX = 128;
   private static List<Panel> queue = new ArrayList();
   private static List<Panel> retained = new ArrayList();
   private static final RenderPipeline PIPELINE = FieldPipeline.builder("panel", "panel", "panel", "PanelInfo", "PanelFields").build();
   private static final FieldPipeline$Block INFO = new FieldPipeline$Block("panel info", 16);
   private static final FieldPipeline$Block FIELDS = new FieldPipeline$Block("panel fields", 6144);

   private PanelPass() {
   }

   public static void queue(float guiX, float guiY, float guiW, float guiH, float radius, int preset, float scale, float intensity, float dim, float alpha) {
      if (!(guiW <= 1.0F) && !(guiH <= 1.0F) && !(alpha <= 0.01F)) {
         if (queue.size() < 128) {
            queue.add(new Panel(guiX, guiY, guiW, guiH, radius, preset, scale, intensity, dim, alpha));
         }
      }
   }

   public static void retain() {
      List<Panel> recorded = queue;
      queue = retained;
      queue.clear();
      retained = recorded;
   }

   public static void flush() {
      if (!retained.isEmpty()) {
         if (FieldPipeline.ready(PIPELINE)) {
            Minecraft minecraft = Minecraft.getInstance();
            RenderTarget main = minecraft.getMainRenderTarget();
            if (main != null && main.width > 0 && main.height > 0) {
               GpuTextureView colour = main.getColorTextureView();
               if (colour != null) {
                  float pixels = minecraft.getWindow().getGuiScale();
                  INFO.begin().vec4(main.width, main.height, FieldPipeline.clock(), 0.0F);
                  GpuBufferSlice info = INFO.write();
                  int count = Math.min(retained.size(), 128);
                  FIELDS.begin();

                  for (int i = 0; i < count; i++) {
                     Panel panel = (Panel)retained.get(i);
                     float px = panel.x() * pixels;
                     float pw = panel.w() * pixels;
                     float ph = panel.h() * pixels;
                     float py = main.height - (panel.y() * pixels + ph);
                     FIELDS.vec4At(i * 16, px, py, pw, ph);
                     FIELDS.vec4At(2048 + i * 16, panel.radius() * pixels, panel.preset(), panel.scale(), panel.intensity());
                     FIELDS.vec4At(4096 + i * 16, panel.dim(), panel.alpha(), 0.0F, 0.0F);
                  }

                  GpuBufferSlice fields = FIELDS.write();
                  CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                  RenderPass pass = encoder.createRenderPass(() -> "AshFall panel fields", colour, OptionalInt.empty());

                  try {
                     pass.setPipeline(PIPELINE);
                     pass.setUniform("PanelInfo", info);
                     pass.setUniform("PanelFields", fields);
                     pass.draw(0, count * 6);
                  } catch (Throwable var13) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var12) {
                           var13.addSuppressed(var12);
                        }
                     }

                     throw var13;
                  }

                  if (pass != null) {
                     pass.close();
                  }
               }
            }
         }
      }
   }

   public static void onDisplayReset() {
      queue.clear();
      retained.clear();
   }
}
