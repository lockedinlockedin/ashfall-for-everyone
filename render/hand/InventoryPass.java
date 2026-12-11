package com.notmeower.client.render.hand;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.notmeower.client.render.hand.InventoryPass.Field;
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
public final class InventoryPass {
   public static final String[] PRESETS = new String[]{
      "Ashfall", "Embers", "Veil", "Dust", "Rain", "Lattice", "Smoke", "Stars", "Waves", "Pulse", "Scan", "Traces"
   };
   private static final RenderPipeline PIPELINE = FieldPipeline.builder("inventory", "inventory", "inventory", "InventoryField").build();
   private static final FieldPipeline$Block BLOCK = new FieldPipeline$Block("inventory field", 96);

   private InventoryPass() {
   }

   public static void draw(Field field) {
      if (!(field.w() <= 1.0F) && !(field.h() <= 1.0F)) {
         if (FieldPipeline.ready(PIPELINE)) {
            Minecraft minecraft = Minecraft.getInstance();
            RenderTarget main = minecraft.getMainRenderTarget();
            if (main != null && main.width > 0 && main.height > 0) {
               GpuTextureView colour = main.getColorTextureView();
               if (colour != null) {
                  float pixels = minecraft.getWindow().getGuiScale();
                  float px = field.x() * pixels;
                  float pw = field.w() * pixels;
                  float ph = field.h() * pixels;
                  float py = main.height - (field.y() * pixels + ph);
                  BLOCK.begin()
                     .vec4(main.width, main.height, FieldPipeline.clock(), 0.0F)
                     .vec4(px, py, pw, ph)
                     .vec4(field.radius() * pixels, field.preset(), field.scale(), field.intensity())
                     .vec4(field.speed(), 1.0F, 1.0F, 0.0F)
                     .vec4(channel(field.accent(), 16), channel(field.accent(), 8), channel(field.accent(), 0), 1.0F)
                     .vec4(channel(field.base(), 16), channel(field.base(), 8), channel(field.base(), 0), 1.0F);
                  GpuBufferSlice block = BLOCK.write();
                  CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                  RenderPass pass = encoder.createRenderPass(() -> "AshFall inventory field", colour, OptionalInt.empty());

                  try {
                     pass.setPipeline(PIPELINE);
                     pass.setUniform("InventoryField", block);
                     pass.draw(0, 6);
                  } catch (Throwable var15) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var14) {
                           var15.addSuppressed(var14);
                        }
                     }

                     throw var15;
                  }

                  if (pass != null) {
                     pass.close();
                  }
               }
            }
         }
      }
   }

   private static float channel(int argb, int shift) {
      return (argb >> shift & 0xFF) / 255.0F;
   }

   public static boolean ready() {
      return FieldPipeline.ready(PIPELINE);
   }

   public static void onDisplayReset() {
   }
}
