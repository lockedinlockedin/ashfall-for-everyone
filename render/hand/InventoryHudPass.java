package com.notmeower.client.render.hand;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.notmeower.client.render.hand.InventoryHudPass.Plate;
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
public final class InventoryHudPass {
   private static final RenderPipeline PIPELINE = FieldPipeline.builder("inventory_hud", "inventory_hud", "inventory_hud", "InventoryHud").build();
   private static final FieldPipeline$Block BLOCK = new FieldPipeline$Block("inventory hud plate", 256);

   private InventoryHudPass() {
   }

   public static void draw(Plate plate) {
      if (!(plate.w() <= 1.0F) && !(plate.h() <= 1.0F)) {
         if (FieldPipeline.ready(PIPELINE)) {
            Minecraft minecraft = Minecraft.getInstance();
            RenderTarget main = minecraft.getMainRenderTarget();
            if (main != null && main.width > 0 && main.height > 0) {
               GpuTextureView colour = main.getColorTextureView();
               if (colour != null) {
                  float pixels = minecraft.getWindow().getGuiScale();
                  int targetHeight = main.height;
                  float px = plate.x() * pixels;
                  float pw = plate.w() * pixels;
                  float ph = plate.h() * pixels;
                  float py = targetHeight - (plate.y() * pixels + ph);
                  BLOCK.begin()
                     .vec4(main.width, targetHeight, FieldPipeline.clock(), 0.0F)
                     .vec4(px, py, pw, ph)
                     .vec4(plate.radius() * pixels, plate.preset(), plate.scale(), plate.intensity())
                     .vec4(plate.speed(), plate.plateAlpha(), plate.opacity(), plate.procedural() ? 1.0F : 0.0F)
                     .vec4(channel(plate.accent(), 16), channel(plate.accent(), 8), channel(plate.accent(), 0), 1.0F)
                     .vec4(channel(plate.base(), 16), channel(plate.base(), 8), channel(plate.base(), 0), 1.0F)
                     .vec4(plate.gridX() * pixels, targetHeight - plate.gridTop() * pixels, plate.pitch() * pixels, plate.wellRadius() * pixels)
                     .vec4(plate.columns(), plate.rows(), plate.hotbarTop() < 0.0F ? -1.0F : targetHeight - plate.hotbarTop() * pixels, pixels);
                  colour(plate.ring());
                  colour(plate.well());
                  BLOCK.vec4(
                     plate.modelX() * pixels, targetHeight - (plate.modelY() + plate.modelH()) * pixels, plate.modelW() * pixels, plate.modelH() * pixels
                  );
                  colour(plate.modelRing());
                  colour(plate.modelFill());
                  colour(plate.marker());
                  BLOCK.vec4(plate.markerX() < 0.0F ? -1.0F : plate.markerX() * pixels, 0.0F, 0.0F, 0.0F);
                  colour(plate.outline());
                  GpuBufferSlice block = BLOCK.write();
                  CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                  RenderPass pass = encoder.createRenderPass(() -> "AshFall inventory hud plate", colour, OptionalInt.empty());

                  try {
                     pass.setPipeline(PIPELINE);
                     pass.setUniform("InventoryHud", block);
                     pass.draw(0, 6);
                  } catch (Throwable var16) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var15) {
                           var16.addSuppressed(var15);
                        }
                     }

                     throw var16;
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

   private static void colour(int argb) {
      BLOCK.vec4(channel(argb, 16), channel(argb, 8), channel(argb, 0), channel(argb, 24));
   }

   public static boolean ready() {
      return FieldPipeline.ready(PIPELINE);
   }

   public static void onDisplayReset() {
   }
}
