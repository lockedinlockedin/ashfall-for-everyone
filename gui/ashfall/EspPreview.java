package com.notmeower.client.gui.ashfall;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting.Entry;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.gui.ashfall.EspPreview.Pose;
import com.notmeower.client.impl.modules.render.CustomSkyModule;
import com.notmeower.client.impl.modules.render.PlayerEspModule;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.sky.SkyPass;
import com.notmeower.client.render.threed.ChamsCollector;
import com.notmeower.client.render.threed.EntityMarks;
import com.notmeower.client.render.threed.EntityMarks$Look;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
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
public final class EspPreview {
   private static final float BODY_WIDTH = 0.6F;
   private static final float BODY_HEIGHT = 1.8F;
   private static final Vector3f TARGET = new Vector3f(0.0F, 0.9F, 2.4F);
   private static final float DISTANCE = 9.5F;
   private static final float NEAREST = 3.5F;
   private static final float FURTHEST = 20.0F;
   private static final float ZOOM_STEP = 0.88F;
   private static final float PITCH = (float)Math.toRadians(15.0);
   private static final float FOV = (float)Math.toRadians(50.0);
   private static final float REST_ORBIT = (float)Math.toRadians(-20.0);
   private static final float DRAG_RATE = 0.012F;
   private static final float STAND_X = -1.4F;
   private static final float STAND_Z = 0.4F;
   private static final float SPIN = 72.0F;
   private static final float START_X = 0.9F;
   private static final float START_Z = 0.6F;
   private static final float AHEAD = 5.0F;
   private static final float ACROSS = 3.2F;
   private static final float WALK_SPEED = 4.317F;
   private static final float STAND = 0.35F;
   private static final float SWING_PER_BLOCK = 3.9842486F;
   private static final float SWING_SPEED = 0.86F;
   private static final int FULL_LIGHT = 15728880;
   private static final long STATIC_REFRESH_NANOS = 1000000000L;
   private static final String[] MOTIONS = new String[]{"Static", "Rotating", "Moving"};
   private static Pose pose;
   private static GpuTextureView skyPicture;
   private static GpuTextureView backPicture;
   private static boolean skyDrawn;
   private static GpuTextureView wallPicture;
   private static GpuTextureView modelPicture;
   private static float orbit = REST_ORBIT;
   private static float distance = 9.5F;
   private static boolean dragging;
   private static int movingPart = -1;
   private static float carriedX;
   private static float carriedY;
   private static float stageX;
   private static float stageY;
   private static double dragFromX;
   private static float dragFromOrbit;
   private static long started;
   private static long lastFresh;
   private static long lastExtract;
   private static EntityRenderState lastState;
   private static EntityMarks$Look lastLook;
   private static Pose lastFreshPose;
   private static List<MovingBlockRenderState> back = List.of();
   private static List<MovingBlockRenderState> wall = List.of();
   private static ClientLevel sceneLevel;
   private static float blocksOrbit = Float.NaN;
   private static float blocksDistance;
   private static float blocksWidth;
   private static float blocksHeight;
   private static long lastBlocksNanos;
   private static long lastModelNanos;

   private EspPreview() {
   }

   public static void register() {
      PictureInPictureRendererRegistry.register(context -> new EspPreview.SkyRenderer(context.bufferSource(), context.minecraft().getEntityRenderDispatcher()));
      PictureInPictureRendererRegistry.register(context -> new EspPreview.BackRenderer(context.bufferSource(), context.minecraft().getEntityRenderDispatcher()));
      PictureInPictureRendererRegistry.register(context -> new EspPreview.WallRenderer(context.bufferSource(), context.minecraft().getEntityRenderDispatcher()));
      PictureInPictureRendererRegistry.register(
         context -> new EspPreview.ModelRenderer(context.bufferSource(), context.minecraft().getEntityRenderDispatcher())
      );
   }

   public static boolean wants(Module configured) {
      return configured instanceof PlayerEspModule && Minecraft.getInstance().player != null;
   }

   public static boolean pictured() {
      return pose != null && skyPicture != null && backPicture != null && wallPicture != null && modelPicture != null;
   }

   public static float zoom() {
      return distance;
   }

   public static long lastBlocksNanos() {
      return lastBlocksNanos;
   }

   public static long lastModelNanos() {
      return lastModelNanos;
   }

   private static float width(GuiLayout layout) {
      float gap = layout.px(14.0F);
      float w = Math.min(layout.panelH * 0.62F, layout.width - layout.panelW - gap * 3.0F);
      return w < layout.px(150.0F) ? 0.0F : w;
   }

   public static float shift(float width, float height, Module configured) {
      if (!wants(configured)) {
         return 0.0F;
      } else {
         GuiLayout centred = GuiLayout.of(width, height, ClickGuiModule.I.scale.get());
         float w = width(centred);
         if (w <= 0.0F) {
            return 0.0F;
         } else {
            float gap = centred.px(14.0F);
            return Math.max(0.0F, gap * 2.0F + w - centred.panelX);
         }
      }
   }

   static float[] panel(GuiLayout layout) {
      float w = width(layout);
      return w <= 0.0F ? null : new float[]{layout.panelX + layout.panelW + layout.px(14.0F), layout.panelY, w, layout.panelH};
   }

   private static float[] switchRow(GuiLayout layout, float[] panel) {
      float top = panel[1] + layout.drawerPadY + layout.kickerSize + layout.kickerGap + layout.drawerTitleSize * 1.2F + layout.px(8.0F);
      return new float[]{panel[0] + layout.drawerPadX, top, panel[2] - layout.drawerPadX * 2.0F, layout.px(26.0F)};
   }

   private static int[] stage(GuiLayout layout, float[] panel) {
      float[] row = switchRow(layout, panel);
      float y = row[1] + row[3] + layout.px(10.0F);
      float bottom = panel[1] + panel[3] - layout.drawerPadY - layout.descSize - layout.px(10.0F);
      return new int[]{Math.round(row[0]), Math.round(y), Math.round(row[0] + row[2]), Math.round(bottom)};
   }

   public static void extract(GuiGraphicsExtractor graphics, Module configured, float width, float height) {
      if (wants(configured)) {
         GuiLayout layout = GuiLayout.of(width, height, ClickGuiModule.I.scale.get(), shift(width, height, configured));
         float[] panel = panel(layout);
         if (panel == null) {
            pose = null;
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            boolean newWorld = minecraft.level != sceneLevel;
            if (newWorld) {
               buildScene(minecraft.level);
               sceneLevel = minecraft.level;
            }

            long now = System.nanoTime();
            boolean reopened = now - lastExtract > 500000000L;
            if (reopened) {
               started = now;
               lastFresh = 0L;
            }

            lastExtract = now;
            String motion = PlayerEspModule.I.previewMotion.get();
            boolean still = motion.equals("Static") && !dragging;
            int[] stage = stage(layout, panel);
            Pose next = Pose.of(stage, orbit, distance, motion, (float)(now - started) / 1.0E9F);
            boolean fresh = !still
               || lastState == null
               || lastFreshPose == null
               || now - lastFresh >= 1000000000L
               || lastFreshPose.width != next.width
               || lastFreshPose.height != next.height
               || lastFreshPose.distance0 != next.distance0
               || lastFreshPose.orbit != next.orbit;
            if (fresh) {
               lastFresh = now;
               lastFreshPose = next;
               float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
               EntityRenderer<? super LocalPlayer, ?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(player);
               EntityRenderState state = renderer.createRenderState(player, partialTick);
               state.shadowPieces.clear();
               state.outlineColor = 0;
               state.nameTag = null;
               state.scoreText = null;
               if (state instanceof LivingEntityRenderState living) {
                  living.bodyRot = next.bodyYaw;
                  living.yRot = 0.0F;
                  living.xRot = 0.0F;
                  living.walkAnimationPos = next.swing;
                  living.walkAnimationSpeed = next.swingSpeed;
                  living.boundingBoxWidth = living.boundingBoxWidth / living.scale;
                  living.boundingBoxHeight = living.boundingBoxHeight / living.scale;
                  living.scale = 1.0F;
               }

               state.lightCoords = 15728880;
               lastState = state;
            } else {
               next = lastFreshPose;
            }

            boolean blocksFresh = newWorld
               || next.orbit != blocksOrbit
               || next.distance0 != blocksDistance
               || next.width != blocksWidth
               || next.height != blocksHeight
               || reopened;
            if (blocksFresh) {
               blocksOrbit = next.orbit;
               blocksDistance = next.distance0;
               blocksWidth = next.width;
               blocksHeight = next.height;
            }

            graphics.guiRenderState
               .addPicturesInPictureState(new EspPreview.SkyState(next, stage[0], stage[1], stage[2], stage[3], blocksFresh || CustomSkyModule.previewMoves()));
            graphics.guiRenderState.addPicturesInPictureState(new EspPreview.BackState(next, stage[0], stage[1], stage[2], stage[3], blocksFresh));
            EntityMarks$Look look = PlayerEspModule.I.previewLook(player);
            boolean chams = look != null && look.chams();
            EntityMarks$Look drawn = chams ? look : null;
            boolean restyled = chams || !Objects.equals(drawn, lastLook);
            graphics.guiRenderState
               .addPicturesInPictureState(
                  new EspPreview.WallState(lastState, drawn, next, stage[0], stage[1], stage[2], stage[3], blocksFresh || chams && fresh || restyled)
               );
            graphics.guiRenderState
               .addPicturesInPictureState(new EspPreview.ModelState(lastState, drawn, next, stage[0], stage[1], stage[2], stage[3], fresh || restyled));
            lastLook = drawn;
            pose = next;
         }
      }
   }

   private static void buildScene(ClientLevel level) {
      List<MovingBlockRenderState> floor = new ArrayList();
      List<MovingBlockRenderState> bricks = new ArrayList();
      back = floor;
      wall = bricks;
      if (level != null) {
         Holder<Biome> plains = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
         BlockState stone = Blocks.STONE.defaultBlockState();

         for (int x = -6; x <= 6; x++) {
            for (int z = -3; z <= 14; z++) {
               floor.add(block(level, plains, x, -1, z, stone));
            }
         }

         BlockState brick = Blocks.STONE_BRICKS.defaultBlockState();

         for (int x = -4; x <= 4; x++) {
            bricks.add(block(level, plains, x, 0, -1, brick));
         }
      }
   }

   private static MovingBlockRenderState block(ClientLevel level, Holder<Biome> biome, int x, int y, int z, BlockState state) {
      MovingBlockRenderState model = new EspPreview.Lit();
      model.blockPos = new BlockPos(x, y, z);
      model.randomSeedPos = model.blockPos;
      model.blockState = state;
      model.biome = biome;
      model.cardinalLighting = level.cardinalLighting();
      model.lightEngine = level.getLightEngine();
      return model;
   }

   static void render(GuiLayout layout, AshTheme theme, float shown, float alpha, float restore, double mouseX, double mouseY) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (!(shown <= 0.01F) && player != null && PlayerEspModule.I != null) {
         float[] panel = panel(layout);
         Pose at = pose;
         if (panel != null) {
            float slide = (1.0F - shown) * layout.px(18.0F);
            float y = panel[1];
            float w = panel[2];
            float h = panel[3];
            SkijaRenderer.save();
            SkijaRenderer.globalAlpha(alpha);
            SkijaRenderer.translate(slide, 0.0F);
            SkijaRenderer.dropShadow(panel[0], y, w, h, layout.px(28.0F), 1.0F, layout.panelRadius);
            GuiPaint.round(panel[0], y, w, h, layout.panelRadius, theme.panel());
            float inner = panel[0] + layout.drawerPadX;
            float top = y + layout.drawerPadY;
            GuiPaint.tracked("PREVIEW", inner, top, layout.kickerSize, theme.textMuted(), layout.kickerTracking);
            GuiPaint.text("Player ESP", inner, top + layout.kickerSize + layout.kickerGap, layout.drawerTitleSize, theme.textBright());
            motionSwitch(layout, theme, switchRow(layout, panel));
            int[] stage = stage(layout, panel);
            float sw = stage[2] - stage[0];
            float sh = stage[3] - stage[1];
            if (pictured() && at.width == sw && at.height == sh) {
               SkijaRenderer.pushScissorRound(stage[0], stage[1], sw, sh, layout.rowRadius);
               SkijaRenderer.save();
               SkijaRenderer.translate(stage[0], stage[1]);
               stageX = stage[0];
               stageY = stage[1];

               try {
                  float pointerX = movingPart >= 0 ? carriedX : (float)(mouseX - stage[0] - slide);
                  float pointerY = movingPart >= 0 ? carriedY : (float)(mouseY - stage[1]);
                  stageContents(theme, at, sw, sh, player, pointerX, pointerY);
               } finally {
                  SkijaRenderer.restore();
                  SkijaRenderer.popScissor();
               }

               GuiPaint.border(stage[0], stage[1], sw, sh, layout.rowRadius, Math.max(1.0F, layout.unit), theme.rowBorder());
            }

            GuiPaint.text(
               GuiPaint.fit("Drag a part to move it, scroll while holding to size it", w - layout.drawerPadX * 2.0F, layout.descSize),
               inner,
               y + h - layout.drawerPadY - layout.descSize,
               layout.descSize,
               theme.textFaint()
            );
            GuiPaint.border(panel[0], y, w, h, layout.panelRadius, Math.max(1.0F, layout.unit), theme.panelBorder());
            SkijaRenderer.restore();
            SkijaRenderer.globalAlpha(restore);
         }
      }
   }

   private static void motionSwitch(GuiLayout layout, AshTheme theme, float[] row) {
      String current = PlayerEspModule.I.previewMotion.get();
      float radius = row[3] * 0.5F;
      GuiPaint.round(row[0], row[1], row[2], row[3], radius, theme.field());
      GuiPaint.border(row[0], row[1], row[2], row[3], radius, Math.max(1.0F, layout.unit), theme.fieldBorder());
      float segment = row[2] / MOTIONS.length;
      float inset = layout.px(3.0F);
      float size = layout.descSize;

      for (int i = 0; i < MOTIONS.length; i++) {
         float x = row[0] + segment * i;
         boolean on = MOTIONS[i].equals(current);
         if (on) {
            GuiPaint.round(x + inset, row[1] + inset, segment - inset * 2.0F, row[3] - inset * 2.0F, radius - inset, theme.accent());
         }

         float textW = GuiPaint.width(MOTIONS[i], size);
         GuiPaint.text(MOTIONS[i], x + (segment - textW) / 2.0F, GuiPaint.centredY(row[1], row[3], size), size, on ? theme.onAccent() : theme.textIdle());
      }
   }

   private static void stageContents(AshTheme theme, Pose at, float w, float h, LocalPlayer player, float pointerX, float pointerY) {
      PlayerEspModule esp = PlayerEspModule.I;
      EntityMarks$Look look = esp.previewLook(player);
      boolean glow = look != null && look.highlight();
      int glowColour = look == null ? 0 : 0xFF000000 | look.argb();
      if (skyDrawn) {
         SkijaRenderer.target(skyPicture, 0.0F, 0.0F, w, h, -1, false);
      } else {
         SkijaRenderer.gradientRect(0.0F, 0.0F, w, h, -8869889, -3875841, true);
      }

      SkijaRenderer.target(backPicture, 0.0F, 0.0F, w, h, -1, false);
      if (glow && EntityMarks.outlineStyle > 0) {
         int halo = EntityMarks.glowColour != 0 ? EntityMarks.glowColour : glowColour;
         SkijaRenderer.beginBlurLayer(EntityMarks.glowRadius() / 2.5F);

         for (int pass = 0; pass < 4; pass++) {
            SkijaRenderer.target(modelPicture, 0.0F, 0.0F, w, h, halo, true);
         }

         SkijaRenderer.endBlurLayer();
      }

      SkijaRenderer.target(modelPicture, 0.0F, 0.0F, w, h, -1, false);
      SkijaRenderer.target(wallPicture, 0.0F, 0.0F, w, h, -1, false);
      if (glow) {
         SkijaRenderer.targetOutline(modelPicture, 0.0F, 0.0F, w, h, glowColour, EntityMarks.outlineRadius + 1.0F);
      }

      esp.drawPreview(
         at.esp,
         player,
         new AABB(at.modelX - 0.3F, 0.0, at.modelZ - 0.3F, at.modelX + 0.3F, 1.8F, at.modelZ + 0.3F),
         at.distance,
         movingPart,
         pointerX,
         pointerY
      );
      int part = movingPart >= 0 ? movingPart : partAt(pointerX, pointerY);
      float[] rect = part < 0 ? null : esp.previewParts()[part];
      if (rect != null) {
         float out = 2.0F;
         SkijaRenderer.hollowRect(rect[0] - out, rect[1] - out, rect[2] - rect[0] + out * 2.0F, rect[3] - rect[1] + out * 2.0F, 1.0F, theme.accent(), 3.0F);
      }
   }

   private static int partAt(float x, float y) {
      float[][] parts = PlayerEspModule.I.previewParts();
      int[] order = new int[]{4, 3, 1, 2};

      for (int part : order) {
         float[] rect = parts[part];
         if (rect != null && x >= rect[0] - 3.0F && x <= rect[2] + 3.0F && y >= rect[1] - 3.0F && y <= rect[3] + 3.0F) {
            return part;
         }
      }

      return -1;
   }

   static boolean press(GuiLayout layout, Module configured, double mouseX, double mouseY) {
      float[] panel = panel(layout);
      if (wants(configured) && panel != null && GuiPaint.inside(mouseX, mouseY, panel[0], panel[1], panel[2], panel[3])) {
         float[] row = switchRow(layout, panel);
         if (GuiPaint.inside(mouseX, mouseY, row[0], row[1], row[2], row[3])) {
            int picked = (int)Math.min(MOTIONS.length - 1, Math.max(0.0, (mouseX - row[0]) / (row[2] / MOTIONS.length)));
            PlayerEspModule.I.previewMotion.setValue(MOTIONS[picked]);
            started = System.nanoTime();
            lastFresh = 0L;
            return true;
         } else {
            int part = PlayerEspModule.I == null ? -1 : partAt((float)(mouseX - stageX), (float)(mouseY - stageY));
            if (part >= 0) {
               movingPart = part;
               carriedX = (float)mouseX - stageX;
               carriedY = (float)mouseY - stageY;
               return true;
            } else {
               dragging = true;
               dragFromX = mouseX;
               dragFromOrbit = orbit;
               return true;
            }
         }
      } else {
         return false;
      }
   }

   static boolean scrolled(GuiLayout layout, Module configured, double mouseX, double mouseY, double amount) {
      if (movingPart >= 0 && PlayerEspModule.I != null) {
         PlayerEspModule.I.resizePart(movingPart, amount);
         return true;
      } else {
         float[] panel = panel(layout);
         if (wants(configured) && panel != null && GuiPaint.inside(mouseX, mouseY, panel[0], panel[1], panel[2], panel[3])) {
            distance = (float)Math.max(3.5, Math.min(20.0, distance * Math.pow(0.88F, amount)));
            return true;
         } else {
            return false;
         }
      }
   }

   static boolean drag(double mouseX, double mouseY) {
      if (movingPart >= 0) {
         carriedX = (float)mouseX - stageX;
         carriedY = (float)mouseY - stageY;
         return true;
      } else if (!dragging) {
         return false;
      } else {
         orbit = dragFromOrbit + (float)(mouseX - dragFromX) * 0.012F;
         return true;
      }
   }

   static boolean release() {
      boolean was = dragging || movingPart >= 0;
      if (movingPart >= 0 && PlayerEspModule.I != null) {
         PlayerEspModule.I.dropPart(movingPart, carriedX, carriedY);
      }

      dragging = false;
      movingPart = -1;
      return was;
   }

   private static void draw(
      EntityRenderDispatcher entities,
      ProjectionMatrixBuffer projection,
      Pose pose,
      List<MovingBlockRenderState> blocks,
      EntityRenderState player,
      PoseStack poseStack
   ) {
      draw(entities, projection, pose, blocks, player, null, false, poseStack);
   }

   private static void draw(
      EntityRenderDispatcher entities,
      ProjectionMatrixBuffer projection,
      Pose pose,
      List<MovingBlockRenderState> blocks,
      EntityRenderState player,
      EntityMarks$Look look,
      boolean throughWalls,
      PoseStack poseStack
   ) {
      Minecraft minecraft = Minecraft.getInstance();
      RenderSystem.setProjectionMatrix(projection.getBuffer(pose.projection), ProjectionType.PERSPECTIVE);
      minecraft.gameRenderer.getLighting().setupFor(Entry.ENTITY_IN_UI);
      poseStack.setIdentity();
      poseStack.mulPose(pose.view);
      FeatureRenderDispatcher features = minecraft.gameRenderer.getFeatureRenderDispatcher();

      for (MovingBlockRenderState block : blocks) {
         poseStack.pushPose();
         poseStack.translate(block.blockPos.getX(), block.blockPos.getY(), block.blockPos.getZ());
         features.getSubmitNodeStorage().submitMovingBlock(poseStack, block);
         poseStack.popPose();
      }

      if (player != null) {
         poseStack.pushPose();
         poseStack.translate(pose.modelX, 0.0F, pose.modelZ);
         SubmitNodeCollector into = features.getSubmitNodeStorage();
         if (look != null && look.chams()) {
            into = new ChamsCollector(into, throughWalls ? 2 : 0, throughWalls ? 1 : 0, 0, look.material(), look.colour(), look.colour2());
         }

         entities.submit(player, new CameraRenderState(), 0.0, 0.0, 0.0, poseStack, into);
         poseStack.popPose();
      }

      features.renderAllFeatures();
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
   static final class BackRenderer extends EspPreview.Layer<EspPreview.BackState> {
      BackRenderer(BufferSource bufferSource, EntityRenderDispatcher entities) {
         super(bufferSource, entities, EspPreview.BackState.class, "ashfall esp preview back");
      }

      boolean fresh(EspPreview.BackState state) {
         return state.fresh();
      }

      protected void renderToTexture(EspPreview.BackState state, PoseStack poseStack) {
         long began = System.nanoTime();
         EspPreview.backPicture = RenderSystem.outputColorTextureOverride;
         EspPreview.draw(this.entities, this.projection, state.frame(), EspPreview.back, null, poseStack);
         EspPreview.lastBlocksNanos = System.nanoTime() - began;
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
   record BackState(Pose frame, int x0, int y0, int x1, int y1, boolean fresh, ScreenRectangle bounds) implements PictureInPictureRenderState {
      BackState(Pose frame, int x0, int y0, int x1, int y1, boolean fresh) {
         this(frame, x0, y0, x1, y1, fresh, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null));
      }

      public float scale() {
         return 1.0F;
      }

      public ScreenRectangle scissorArea() {
         return null;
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
   private abstract static class Layer<T extends PictureInPictureRenderState> extends PictureInPictureRenderer<T> {
      final EntityRenderDispatcher entities;
      final ProjectionMatrixBuffer projection;
      private final Class<T> type;
      private final String label;

      Layer(BufferSource bufferSource, EntityRenderDispatcher entities, Class<T> type, String label) {
         super(bufferSource);
         this.entities = entities;
         this.type = type;
         this.label = label;
         this.projection = new ProjectionMatrixBuffer(label);
      }

      abstract boolean fresh(T var1);

      public Class<T> getRenderStateClass() {
         return this.type;
      }

      protected boolean textureIsReadyToBlit(T state) {
         return !this.fresh(state);
      }

      protected void blitTexture(T state, GuiRenderState guiRenderState) {
      }

      protected String getTextureLabel() {
         return this.label;
      }

      public void close() {
         super.close();
         this.projection.close();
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
   private static final class Lit extends MovingBlockRenderState {
      public int getBrightness(LightLayer layer, BlockPos pos) {
         return 15;
      }

      public int getRawBrightness(BlockPos pos, int darkening) {
         return 15;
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
   static final class ModelRenderer extends EspPreview.Layer<EspPreview.ModelState> {
      ModelRenderer(BufferSource bufferSource, EntityRenderDispatcher entities) {
         super(bufferSource, entities, EspPreview.ModelState.class, "ashfall esp preview player");
      }

      boolean fresh(EspPreview.ModelState state) {
         return state.fresh();
      }

      protected void renderToTexture(EspPreview.ModelState state, PoseStack poseStack) {
         long began = System.nanoTime();
         EspPreview.modelPicture = RenderSystem.outputColorTextureOverride;
         EspPreview.draw(this.entities, this.projection, state.frame(), List.of(), state.renderState(), state.look(), false, poseStack);
         EspPreview.lastModelNanos = System.nanoTime() - began;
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
   record ModelState(EntityRenderState renderState, EntityMarks$Look look, Pose frame, int x0, int y0, int x1, int y1, boolean fresh, ScreenRectangle bounds)
      implements PictureInPictureRenderState {
      ModelState(EntityRenderState renderState, EntityMarks$Look look, Pose frame, int x0, int y0, int x1, int y1, boolean fresh) {
         this(renderState, look, frame, x0, y0, x1, y1, fresh, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null));
      }

      public float scale() {
         return 1.0F;
      }

      public ScreenRectangle scissorArea() {
         return null;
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
   static final class SkyRenderer extends EspPreview.Layer<EspPreview.SkyState> {
      SkyRenderer(BufferSource bufferSource, EntityRenderDispatcher entities) {
         super(bufferSource, entities, EspPreview.SkyState.class, "ashfall esp preview sky");
      }

      boolean fresh(EspPreview.SkyState state) {
         return state.fresh();
      }

      protected void renderToTexture(EspPreview.SkyState state, PoseStack poseStack) {
         EspPreview.skyPicture = RenderSystem.outputColorTextureOverride;
         GpuTextureView into = EspPreview.skyPicture;
         Matrix4f aim = state.frame().sky;
         EspPreview.skyDrawn = SkyPass.<Boolean>into(into, () -> CustomSkyModule.drawPreview(aim));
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
   record SkyState(Pose frame, int x0, int y0, int x1, int y1, boolean fresh, ScreenRectangle bounds) implements PictureInPictureRenderState {
      SkyState(Pose frame, int x0, int y0, int x1, int y1, boolean fresh) {
         this(frame, x0, y0, x1, y1, fresh, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null));
      }

      public float scale() {
         return 1.0F;
      }

      public ScreenRectangle scissorArea() {
         return null;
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
   static final class WallRenderer extends EspPreview.Layer<EspPreview.WallState> {
      WallRenderer(BufferSource bufferSource, EntityRenderDispatcher entities) {
         super(bufferSource, entities, EspPreview.WallState.class, "ashfall esp preview wall");
      }

      boolean fresh(EspPreview.WallState state) {
         return state.fresh();
      }

      protected void renderToTexture(EspPreview.WallState state, PoseStack poseStack) {
         EspPreview.wallPicture = RenderSystem.outputColorTextureOverride;
         EspPreview.draw(
            this.entities, this.projection, state.frame(), EspPreview.wall, state.look() != null ? state.renderState() : null, state.look(), true, poseStack
         );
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
   record WallState(EntityRenderState renderState, EntityMarks$Look look, Pose frame, int x0, int y0, int x1, int y1, boolean fresh, ScreenRectangle bounds)
      implements PictureInPictureRenderState {
      WallState(EntityRenderState renderState, EntityMarks$Look look, Pose frame, int x0, int y0, int x1, int y1, boolean fresh) {
         this(renderState, look, frame, x0, y0, x1, y1, fresh, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null));
      }

      public float scale() {
         return 1.0F;
      }

      public ScreenRectangle scissorArea() {
         return null;
      }
   }
}
