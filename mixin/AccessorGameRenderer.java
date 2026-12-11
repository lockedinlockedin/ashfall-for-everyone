package com.notmeower.client.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface AccessorGameRenderer {
   @Accessor("resourcePool")
   CrossFrameResourcePool ashfall$resourcePool();

   @Accessor("fogRenderer")
   FogRenderer ashfall$fogRenderer();

   @Accessor("levelProjectionMatrixBuffer")
   ProjectionMatrixBuffer ashfall$levelProjectionMatrixBuffer();

   @Accessor("globalSettingsUniform")
   GlobalSettingsUniform ashfall$globalSettingsUniform();
}
