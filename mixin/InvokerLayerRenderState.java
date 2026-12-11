package com.notmeower.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.renderer.item.ItemStackRenderState.LayerRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LayerRenderState.class)
public interface InvokerLayerRenderState {
   @Invoker("applyTransform")
   void ashfall$applyTransform(Pose var1);

   @Accessor("quads")
   List<BakedQuad> ashfall$quads();

   @Accessor("extents")
   Supplier<Vector3fc[]> ashfall$extents();
}
