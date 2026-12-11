package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule;
import com.notmeower.client.render.SecondaryCameraPass;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class EtherwarpModule extends HudElementModule {
   public static EtherwarpModule I;
   private final BooleanSetting preview = this.register(
      new BooleanSetting("Aim preview", true).describe("Draws a box on the block the wand would take you to.")
   );
   private final RgbSetting previewColour = this.register(new RgbSetting("Preview colour", Theme.GREEN).describe("The colour of that box."));
   private final BooleanSetting showDistance = this.register(
      new BooleanSetting("Show distance", true).describe("Writes how far away that block is beside the box.")
   );
   private final BooleanSetting clickWarp = this.register(
      new BooleanSetting("Left click warp", true).describe("Lets you warp with left click as well as the usual one.")
   );
   private final BooleanSetting instant = this.register(
      new BooleanSetting("Instant", true).describe("Fires the warp the moment you click instead of a moment later.")
   );
   private final BooleanSetting configingCamera = this.register(
      new BooleanSetting("Configing camera", false)
         .describe("While holding the Aspect of the Void, shows a view of the block you're aiming at. Handy for setting up routes.")
   );
   private final NumberSetting cameraRadius = this.register(
      new NumberSetting("Camera max distance", 10.0, 4.0, 20.0, 1.0, "m").describe("How far back that camera goes.")
   );
   private final NumberSetting cameraMinDistance = this.register(
      new NumberSetting("Camera min distance", 2.0, 2.0, 20.0, 1.0, "m").describe("How close that camera can get.")
   );
   private final BooleanSetting smooth = this.register(
      new BooleanSetting("Smooth Etherwarps", false)
         .describe("Glides your view to where an etherwarp lands instead of cutting there. Only what you see changes.")
   );
   private final BooleanSetting smoothRoutingOnly = this.register(
      new BooleanSetting("Only While Routing", false)
         .describe("Only glides for warps a route makes (Auto Routes, .ew and the like), not ones you do yourself.")
   );
   private static long clickWarpAt;
   private static final long CLICK_WARP_MS = 1500L;
   private static final float RING_THICKNESS = 2.0F;
   private static final float RING_FILL = 0.18F;
   private static final double RING_HEIGHT = 0.08;
   private boolean clicking;
   private BlockPos cameraCandidate;
   private BlockPos cameraTarget;
   private BlockPos cameraFocus;
   private BlockPos cameraSearchTarget;
   private BlockPos cameraSearchFocus;
   private int cameraSearchRadius;
   private double cameraSearchMinDistance;
   private long cameraSearchTime = Long.MIN_VALUE;
   private Aim cameraAim;
   private float cameraExpand;
   private float cameraViewportX;
   private float cameraViewportY;
   private float cameraViewportWidth;
   private float cameraViewportHeight;
   private float cameraHudX;
   private float cameraHudY;
   private static final float CAMERA_COMPACT_WIDTH = 180.0F;
   private static final float CAMERA_EXPANDED_WIDTH = 320.0F;
   private static final double[][] CAMERA_TARGET_SAMPLES = new double[][]{
      {0.0, 0.0, 0.0},
      {-0.36, -0.36, -0.36},
      {0.36, -0.36, -0.36},
      {-0.36, -0.36, 0.36},
      {0.36, -0.36, 0.36},
      {-0.36, 0.36, -0.36},
      {0.36, 0.36, -0.36},
      {-0.36, 0.36, 0.36},
      {0.36, 0.36, 0.36},
      {-0.42, 0.0, 0.0},
      {0.42, 0.0, 0.0},
      {0.0, 0.0, -0.42},
      {0.0, 0.0, 0.42}
   };
   private static final double[][] CAMERA_LANDING_SAMPLES = new double[][]{{0.0, 0.0}, {-0.38, -0.38}, {0.38, -0.38}, {-0.38, 0.38}, {0.38, 0.38}};
   private String lastNoLanding;

   public EtherwarpModule() {
      super("Etherwarp", "Etherwarp aim preview, config camera and left click warp", Category.SKYBLOCK_MISC, -1, 8, 8);
      I = this;
      this.hideInMenus.visibleWhen(() -> false);
      this.posX.visibleWhen(() -> false);
      this.posY.visibleWhen(() -> false);
      this.previewColour.visibleWhen(this.preview::get).revealedBy(this.preview);
      this.showDistance.visibleWhen(this.preview::get).revealedBy(this.preview);
      this.instant.visibleWhen(this.clickWarp::get).revealedBy(this.clickWarp);
      this.cameraRadius.visibleWhen(this.configingCamera::get).revealedBy(this.configingCamera);
      this.cameraMinDistance.visibleWhen(this.configingCamera::get).revealedBy(this.configingCamera);
      this.smoothRoutingOnly.visibleWhen(this.smooth::get).revealedBy(this.smooth);
   }

   public static boolean smoothThis(LocalPlayer self) {
      EtherwarpModule module = I;
      if (module != null && module.isEnabled() && module.smooth.get()) {
         boolean routed = routedWarp();
         return module.smoothRoutingOnly.get() ? routed : routed || EtherwarpHandler.isWand(self.getMainHandItem());
      } else {
         return false;
      }
   }

   public static boolean routedWarp() {
      return !EtherwarpHandler.settled() && System.currentTimeMillis() - clickWarpAt > 1500L || PathfinderWarps.busy() || LegitAutoRoutesModule.warping();
   }

   @Override
   public boolean visibleNow() {
      return this.configingCamera.get() || super.visibleNow();
   }

   @Override
   protected void onEnable() {
      this.clicking = false;
      this.cameraCandidate = null;
      this.cameraTarget = null;
      this.cameraFocus = null;
      this.cameraSearchTarget = null;
      this.cameraSearchFocus = null;
      this.cameraSearchTime = Long.MIN_VALUE;
      this.cameraAim = null;
      this.cameraExpand = 0.0F;
   }

   @Override
   protected void onDisable() {
      SecondaryCameraPass.discard();
   }

   public static double cameraEyeOffset() {
      return 1.32;
   }

   public static void captureSecondaryCamera(Minecraft minecraft) {
      EtherwarpModule module = I;
      if (module != null && module.isEnabled() && module.configingCamera.get() && minecraft.level != null) {
         if (module.cameraCandidate != null && module.cameraAim != null) {
            SecondaryCameraPass.capture(module.cameraCandidate, module.cameraTarget, module.cameraFocus, module.cameraAim);
         } else {
            SecondaryCameraPass.invalidate();
         }
      }
   }

   public static void renderSecondaryCamera(GameRenderer renderer, DeltaTracker deltaTracker) {
      SecondaryCameraPass.flush(renderer, deltaTracker);
   }

   public static void compositeSecondaryCamera() {
      EtherwarpModule module = I;
      if (module != null && module.isEnabled() && module.configingCamera.get() && module.cameraCandidate != null) {
         float factor = module.scaleFactor();
         SecondaryCameraPass.composite(
            module.cameraHudX + module.cameraViewportX * factor,
            module.cameraHudY + module.cameraViewportY * factor,
            module.cameraViewportWidth * factor,
            module.cameraViewportHeight * factor
         );
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         boolean routing = AutoRouteModule.I != null && AutoRouteModule.I.isEnabled();
         if (!routing) {
            EtherwarpHandler.tick();
         }

         if (this.configingCamera.get() && this.holdingWand(self)) {
            this.updateConfigCamera(minecraft, self);
         } else {
            this.cameraCandidate = null;
            this.cameraTarget = null;
            this.cameraFocus = null;
            this.cameraSearchTarget = null;
            this.cameraSearchFocus = null;
            this.cameraSearchTime = Long.MIN_VALUE;
            this.cameraAim = null;
         }

         if (this.preview.get() && this.holdingWand(self)) {
            this.reportNoLanding(minecraft, self);
         }

         boolean down = minecraft.screen == null && minecraft.options.keyAttack.isDown();
         boolean pressed = down && !this.clicking;
         this.clicking = down;
         if (pressed && this.clickWarp.get() && this.holdingWand(self)) {
            this.warp(minecraft, self, routing);
         }
      } else {
         this.clicking = false;
         this.cameraCandidate = null;
         this.cameraTarget = null;
         this.cameraFocus = null;
         this.cameraSearchTarget = null;
         this.cameraSearchFocus = null;
         this.cameraSearchTime = Long.MIN_VALUE;
         this.cameraAim = null;
      }
   }

   private void reportNoLanding(Minecraft minecraft, LocalPlayer self) {
      Vec3 eye = Etherwarps.eyeAt(self.position());
      BlockPos target = previewTarget(minecraft, self);
      if (target != null && Etherwarps.support(minecraft.level, target) != null) {
         this.lastNoLanding = null;
      } else {
         BlockPos eyeBlock = BlockPos.containing(eye);
         String key = eyeBlock.asLong() + "/" + (target == null ? "none" : target.asLong());
         if (!key.equals(this.lastNoLanding)) {
            this.lastNoLanding = key;
            ClientLevel level = minecraft.level;
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "etherwarp preview: no landing — feet %.3f %.3f %.3f pose %s, eye block %s (%s, %s), ray stopped at %s",
                  self.getX(),
                  self.getY(),
                  self.getZ(),
                  self.getPose(),
                  eyeBlock.toShortString(),
                  Etherwarps.name(level, eyeBlock),
                  Etherwarps.passable(level.getBlockState(eyeBlock)) ? "passable" : "stops the ray",
                  target == null
                     ? "nothing in range"
                     : target.toShortString()
                        + " ("
                        + Etherwarps.name(level, target)
                        + "), above it "
                        + Etherwarps.name(level, target.above())
                        + " then "
                        + Etherwarps.name(level, target.above(2))
               )
            );
         }
      }
   }

   private void warp(Minecraft minecraft, LocalPlayer self, boolean routing) {
      if (!EtherwarpHandler.isBusy() && !PathfinderWarps.holdsHands()) {
         BlockPos target = previewTarget(minecraft, self);
         if (target != null) {
            BlockPos support = Etherwarps.support(minecraft.level, target);
            if (support != null) {
               boolean sent = EtherwarpHandler.sendOnce(new Aim(self.getYRot(), self.getXRot()), support.above(), this.instant.get());
               if (sent) {
                  clickWarpAt = System.currentTimeMillis();
               }

               if (sent && !routing) {
                  EtherwarpHandler.lateTick();
               }
            }
         }
      }
   }

   public static BlockPos previewTarget(Minecraft minecraft, LocalPlayer self) {
      return Etherwarps.hit(minecraft.level, Etherwarps.eyeAt(self.position()), self.getYRot(), self.getXRot());
   }

   private void updateConfigCamera(Minecraft minecraft, LocalPlayer self) {
      BlockPos target = previewTarget(minecraft, self);
      BlockPos support = Etherwarps.support(minecraft.level, target);
      this.cameraTarget = target;
      this.cameraFocus = support == null ? null : support.above();
      boolean valid = this.cameraFocus != null && self.position().distanceTo(Vec3.atCenterOf(this.cameraFocus)) <= Etherwarps.range();
      if (!valid) {
         this.cameraCandidate = null;
         this.cameraAim = null;
         this.cameraSearchTarget = null;
         this.cameraSearchFocus = null;
         this.cameraSearchTime = Long.MIN_VALUE;
      } else {
         int radius = (int)Math.round(this.cameraRadius.get());
         double minDistance = Math.min(this.cameraMinDistance.get(), radius);
         long gameTime = minecraft.level.getGameTime();
         if (!target.equals(this.cameraSearchTarget)
            || !this.cameraFocus.equals(this.cameraSearchFocus)
            || radius != this.cameraSearchRadius
            || minDistance != this.cameraSearchMinDistance
            || gameTime - this.cameraSearchTime >= 10L
            || this.cameraCandidate == null
            || !this.cameraCell(minecraft, this.cameraCandidate, false)) {
            this.cameraCandidate = null;
            this.cameraAim = null;
            this.cameraSearchTarget = target.immutable();
            this.cameraSearchFocus = this.cameraFocus.immutable();
            this.cameraSearchRadius = radius;
            this.cameraSearchMinDistance = minDistance;
            this.cameraSearchTime = gameTime;
            double bestScore = -Double.MAX_VALUE;
            Vec3 focusPoint = new Vec3(this.cameraFocus.getX() + 0.5, this.cameraFocus.getY() + 0.08, this.cameraFocus.getZ() + 0.5);

            for (int pass = 0; pass < 2 && this.cameraCandidate == null; pass++) {
               boolean requiresFloor = pass == 0;

               for (int x = this.cameraFocus.getX() - radius; x <= this.cameraFocus.getX() + radius; x++) {
                  for (int y = this.cameraFocus.getY() - radius; y <= this.cameraFocus.getY() + radius; y++) {
                     for (int z = this.cameraFocus.getZ() - radius; z <= this.cameraFocus.getZ() + radius; z++) {
                        BlockPos candidate = new BlockPos(x, y, z);
                        double horizontalDistanceSquared = candidate.getX() - this.cameraFocus.getX();
                        horizontalDistanceSquared *= horizontalDistanceSquared;
                        double zDistance = candidate.getZ() - this.cameraFocus.getZ();
                        horizontalDistanceSquared += zDistance * zDistance;
                        if (!(horizontalDistanceSquared < minDistance * minDistance)
                           && !(candidate.distSqr(this.cameraFocus) > radius * radius)
                           && this.cameraCell(minecraft, candidate, requiresFloor)) {
                           Vec3 eye = new Vec3(x + 0.5, y + 0.05 + 1.27, z + 0.5);
                           if (this.clearCameraRay(minecraft, self, eye, Vec3.atCenterOf(this.cameraTarget), this.cameraTarget, null)
                              && this.clearCameraRay(minecraft, self, eye, focusPoint, this.cameraTarget, this.cameraFocus.below())) {
                              int clarity = this.cameraClarity(minecraft, self, eye, this.cameraTarget, this.cameraFocus);
                              Aim aim = Etherwarps.aimAtPoint(eye, focusPoint);
                              int air = 0;

                              for (int dx = -1; dx <= 1; dx++) {
                                 for (int dy = -1; dy <= 1; dy++) {
                                    for (int dz = -1; dz <= 1; dz++) {
                                       if (minecraft.level.getBlockState(candidate.offset(dx, dy, dz)).isAir()) {
                                          air++;
                                       }
                                    }
                                 }
                              }

                              double vertical = eye.y - focusPoint.y;
                              double score = clarity * 100000.0 + (vertical >= 0.0 ? 10000.0 : vertical * 300.0) + air * 10.0 - eye.distanceTo(focusPoint);
                              if (this.cameraCandidate == null || score > bestScore) {
                                 this.cameraCandidate = candidate;
                                 this.cameraAim = aim;
                                 bestScore = score;
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private int cameraClarity(Minecraft minecraft, LocalPlayer self, Vec3 eye, BlockPos target, BlockPos landing) {
      int clear = 0;
      Vec3 targetCenter = Vec3.atCenterOf(target);

      for (double[] offset : CAMERA_TARGET_SAMPLES) {
         if (this.clearCameraRay(minecraft, self, eye, targetCenter.add(offset[0], offset[1], offset[2]), target, null)) {
            clear++;
         }
      }

      for (double[] offsetx : CAMERA_LANDING_SAMPLES) {
         Vec3 point = new Vec3(landing.getX() + 0.5 + offsetx[0], landing.getY() + 0.08, landing.getZ() + 0.5 + offsetx[1]);
         if (this.clearCameraRay(minecraft, self, eye, point, target, landing.below())) {
            clear++;
         }
      }

      return clear;
   }

   private boolean clearCameraRay(Minecraft minecraft, LocalPlayer self, Vec3 eye, Vec3 point, BlockPos allowedHit, BlockPos secondaryAllowedHit) {
      BlockHitResult sight = minecraft.level.clip(new ClipContext(eye, point, Block.COLLIDER, Fluid.NONE, self));
      return sight.getType() == Type.MISS
         || sight.getBlockPos().equals(allowedHit)
         || secondaryAllowedHit != null && sight.getBlockPos().equals(secondaryAllowedHit);
   }

   private boolean cameraCell(Minecraft minecraft, BlockPos pos, boolean requiresFloor) {
      if (!minecraft.level.isLoaded(pos) || !minecraft.level.isLoaded(pos.below()) || !minecraft.level.isLoaded(pos.above())) {
         return false;
      } else {
         return minecraft.level.getBlockState(pos).isAir() && minecraft.level.getBlockState(pos.above()).isAir()
            ? !requiresFloor || !minecraft.level.getBlockState(pos.below()).getCollisionShape(minecraft.level, pos.below()).isEmpty()
            : false;
      }
   }

   private boolean holdingWand(LocalPlayer self) {
      return EtherwarpHandler.isWand(self.getMainHandItem());
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (Screens.worldOverlaysVisible()) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (this.preview.get()) {
            WorldRender$View view = WorldRender.camera();
            if (view != null && self != null && minecraft.level != null && this.holdingWand(self)) {
               BlockPos target = previewTarget(minecraft, self);
               if (target != null) {
                  BlockPos support = Etherwarps.support(minecraft.level, target);
                  if (support != null || this.configingCamera.get()) {
                     BlockPos landing = support == null ? target.above() : support.above();
                     int argb = this.previewColour.argb();
                     if (this.configingCamera.get()) {
                        boolean valid = support != null && self.position().distanceTo(Vec3.atCenterOf(landing)) <= Etherwarps.range();
                        argb = valid ? Theme.GREEN : Theme.RED;
                     }

                     WorldRender.box(
                        view,
                        new AABB(target.getX(), target.getY(), target.getZ(), target.getX() + 1, target.getY() + 1, target.getZ() + 1),
                        WorldRender.fade(argb, 0.5F),
                        2.0F,
                        0.0F
                     );
                     WorldRender.box(
                        view,
                        new AABB(landing.getX(), landing.getY(), landing.getZ(), landing.getX() + 1, landing.getY() + 0.08, landing.getZ() + 1),
                        argb,
                        2.0F,
                        0.18F
                     );
                     if (this.showDistance.get()) {
                        Vec3 centre = new Vec3(landing.getX() + 0.5, landing.getY() + 0.5, landing.getZ() + 0.5);
                        WorldRender.label(view, String.format("%.0fm", self.position().distanceTo(centre)), centre.add(0.0, 0.5, 0.0), 0.7F, argb);
                     }

                     if (this.configingCamera.get() && this.cameraCandidate != null && this.cameraAim != null) {
                        Vec3 eye = new Vec3(
                           this.cameraCandidate.getX() + 0.5, this.cameraCandidate.getY() + cameraEyeOffset(), this.cameraCandidate.getZ() + 0.5
                        );
                        WorldRender.camera(view, eye, Etherwarps.look(this.cameraAim.yaw(), this.cameraAim.pitch()), Theme.GREEN, 1.5F);
                        if (this.cameraFocus != null) {
                           WorldRender.line(
                              view,
                              eye,
                              new Vec3(this.cameraFocus.getX() + 0.5, this.cameraFocus.getY() + 0.08, this.cameraFocus.getZ() + 0.5),
                              Theme.GREEN,
                              1.5F
                           );
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      if (!this.configingCamera.get()) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         this.drawConfigCameraHud();
         outSize[0] = this.cameraViewportWidth;
         outSize[1] = this.cameraViewportHeight;
      }
   }

   private void drawConfigCameraHud() {
      this.cameraHudX = this.x();
      this.cameraHudY = this.y();
      float currentWidth = 180.0F + 140.0F * this.cameraExpand;
      float currentHeight = currentWidth * 9.0F / 16.0F;
      float factor = this.scaleFactor();
      Minecraft minecraft = Minecraft.getInstance();
      float mouseX = (float)minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
      float mouseY = (float)minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
      float left = this.x();
      float top = this.y();
      boolean hovered = minecraft.screen != null
         && mouseX >= left
         && mouseX <= left + currentWidth * factor
         && mouseY >= top
         && mouseY <= top + currentHeight * factor;
      float wanted = hovered ? 1.0F : 0.0F;
      this.cameraExpand = this.cameraExpand + (wanted - this.cameraExpand) * (1.0F - (float)Math.exp(-14.0F * this.delta()));
      this.cameraExpand = Math.max(0.0F, Math.min(1.0F, this.cameraExpand));
      if (Math.abs(wanted - this.cameraExpand) > 0.001F) {
         SkijaRenderer.keepLive("etherwarp camera");
      }

      this.cameraViewportX = 0.0F;
      this.cameraViewportY = 0.0F;
      this.cameraViewportWidth = 180.0F + 140.0F * this.cameraExpand;
      this.cameraViewportHeight = this.cameraViewportWidth * 9.0F / 16.0F;
   }
}
