package com.notmeower.client.mixin;

import java.util.Map;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup.OutlineProperty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderSetup.class)
public interface AccessorRenderSetup {
   @Accessor("textures")
   Map<String, ?> ashfall$textures();

   @Accessor("useLightmap")
   boolean ashfall$useLightmap();

   @Accessor("useOverlay")
   boolean ashfall$useOverlay();

   @Accessor("affectsCrumbling")
   boolean ashfall$affectsCrumbling();

   @Accessor("sortOnUpload")
   boolean ashfall$sortOnUpload();

   @Accessor("bufferSize")
   int ashfall$bufferSize();

   @Accessor("layeringTransform")
   LayeringTransform ashfall$layeringTransform();

   @Accessor("outputTarget")
   OutputTarget ashfall$outputTarget();

   @Accessor("textureTransform")
   TextureTransform ashfall$textureTransform();

   @Accessor("outlineProperty")
   OutlineProperty ashfall$outlineProperty();
}
