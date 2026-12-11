package com.notmeower.client.render.hand;

import com.mojang.blaze3d.platform.Lighting.Entry;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
public final class InventoryHudPlayer {
   private InventoryHudPlayer() {
   }

   public static void register() {
      PictureInPictureRendererRegistry.register(
         context -> new InventoryHudPlayer.Renderer(context.bufferSource(), context.minecraft().getEntityRenderDispatcher())
      );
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
   public static final class Renderer extends PictureInPictureRenderer<InventoryHudPlayer.State> {
      private final EntityRenderDispatcher entityRenderDispatcher;

      Renderer(BufferSource bufferSource, EntityRenderDispatcher entityRenderDispatcher) {
         super(bufferSource);
         this.entityRenderDispatcher = entityRenderDispatcher;
      }

      public Class<InventoryHudPlayer.State> getRenderStateClass() {
         return InventoryHudPlayer.State.class;
      }

      protected boolean textureIsReadyToBlit(InventoryHudPlayer.State state) {
         return !state.fresh();
      }

      protected void renderToTexture(InventoryHudPlayer.State state, PoseStack poseStack) {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.gameRenderer.getLighting().setupFor(Entry.ENTITY_IN_UI);
         Vector3f translation = state.translation();
         poseStack.translate(translation.x, translation.y, translation.z);
         poseStack.mulPose(state.rotation());
         Quaternionf camera = state.overrideCameraAngle();
         FeatureRenderDispatcher features = minecraft.gameRenderer.getFeatureRenderDispatcher();
         CameraRenderState cameraState = new CameraRenderState();
         if (camera != null) {
            cameraState.orientation = camera.conjugate(new Quaternionf()).rotateY((float) Math.PI);
         }

         this.entityRenderDispatcher.submit(state.renderState(), cameraState, 0.0, 0.0, 0.0, poseStack, features.getSubmitNodeStorage());
         features.renderAllFeatures();
      }

      protected float getTranslateY(int height, int guiScale) {
         return height / 2.0F;
      }

      protected String getTextureLabel() {
         return "ashfall inventory hud player";
      }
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
   public record State(
      EntityRenderState renderState,
      Vector3f translation,
      Quaternionf rotation,
      Quaternionf overrideCameraAngle,
      int x0,
      int y0,
      int x1,
      int y1,
      float scale,
      ScreenRectangle scissorArea,
      ScreenRectangle bounds,
      boolean fresh
   ) implements PictureInPictureRenderState {
      public State(
         EntityRenderState renderState,
         Vector3f translation,
         Quaternionf rotation,
         Quaternionf overrideCameraAngle,
         int x0,
         int y0,
         int x1,
         int y1,
         float scale,
         ScreenRectangle scissorArea,
         boolean fresh
      ) {
         this(
            renderState,
            translation,
            rotation,
            overrideCameraAngle,
            x0,
            y0,
            x1,
            y1,
            scale,
            scissorArea,
            PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea),
            fresh
         );
      }
   }
}
