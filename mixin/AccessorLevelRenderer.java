package com.notmeower.client.mixin;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelRenderer.class)
public interface AccessorLevelRenderer {
   @Accessor("levelRenderState")
   LevelRenderState ashfall$levelRenderState();

   @Mutable
   @Accessor("levelRenderState")
   void ashfall$setLevelRenderState(LevelRenderState var1);

   @Accessor("sectionOcclusionGraph")
   SectionOcclusionGraph ashfall$sectionOcclusionGraph();

   @Accessor("visibleSections")
   ObjectArrayList<RenderSection> ashfall$visibleSections();

   @Accessor("nearbyVisibleSections")
   ObjectArrayList<RenderSection> ashfall$nearbyVisibleSections();
}
