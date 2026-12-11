package com.notmeower.client.impl.modules.movement;

import com.mojang.blaze3d.vertex.PoseStack;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.modules.movement.ScaffoldVisuals.Pop;
import com.notmeower.client.render.threed.WorldRender;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.Iterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
final class ScaffoldVisuals {
   private static final float POP_SECONDS = 0.45F;
   private static final int MAX_POPS = 12;
   private static final float COINCIDENT = 1.004F;
   private static final int READY = Theme.GREEN;
   private static final int TURNING = -660241;
   private static final int CLUTCH = -20416;
   private BlockPos cell;
   private BlockPos support;
   private Direction face;
   private int stateColour = -660241;
   private int ghostColour = -660241;
   private double ghostX;
   private double ghostY;
   private double ghostZ;
   private float ghostAlpha;
   private boolean ghostPlaced;
   private long lastFrame;
   private final ArrayDeque<Pop> pops = new ArrayDeque();

   void aim(BlockPos cell, BlockPos support, Direction face, boolean ready, boolean clutch, int blockColour) {
      this.cell = cell;
      this.support = support;
      this.face = face;
      this.stateColour = clutch ? -20416 : (ready ? READY : -660241);
      this.ghostColour = blockColour;
   }

   void none() {
      this.cell = null;
   }

   void placed(BlockPos cell, int blockColour) {
      if (this.pops.size() >= 12) {
         this.pops.pollFirst();
      }

      this.pops.addLast(new Pop(cell.immutable(), System.nanoTime(), blockColour));
   }

   void clear() {
      this.cell = null;
      this.ghostAlpha = 0.0F;
      this.ghostPlaced = false;
      this.pops.clear();
   }

   static int colourOf(BlockState state) {
      MapColor map = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
      return map != null && map != MapColor.NONE && map.col != 0 ? Theme.blend(0xFF000000 | map.col, -1, 0.12F) : -660241;
   }

   private static float spring(float seconds) {
      return 1.0F + 0.3F * (float)Math.exp(-7.0 * seconds) * (float)Math.sin(14.0 * seconds);
   }

   void gizmos(boolean overlays) {
      long now = System.nanoTime();
      float dt = this.lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      float seconds = (float)(now / 1000000L % 1000000L) / 1000.0F;
      float breathe = 0.5F + 0.5F * (float)Math.sin(seconds * Math.PI * 2.2);
      this.ghostAlpha = this.ghostAlpha + ((this.cell != null ? 1.0F : 0.0F) - this.ghostAlpha) * (1.0F - (float)Math.exp(-dt * 14.0F));
      if (this.cell != null) {
         double dx = this.cell.getX() - this.ghostX;
         double dy = this.cell.getY() - this.ghostY;
         double dz = this.cell.getZ() - this.ghostZ;
         if (this.ghostPlaced && !(dx * dx + dy * dy + dz * dz > 9.0)) {
            double ease = 1.0 - Math.exp(-dt * 22.0);
            this.ghostX += dx * ease;
            this.ghostY += dy * ease;
            this.ghostZ += dz * ease;
         } else {
            this.ghostX = this.cell.getX();
            this.ghostY = this.cell.getY();
            this.ghostZ = this.cell.getZ();
            this.ghostPlaced = true;
         }
      }

      if (overlays && this.ghostAlpha > 0.02F && this.ghostPlaced) {
         double half = 0.5 * (0.88 + 0.05 * breathe);
         AABB ghost = new AABB(
            this.ghostX + 0.5 - half,
            this.ghostY + 0.5 - half,
            this.ghostZ + 0.5 - half,
            this.ghostX + 0.5 + half,
            this.ghostY + 0.5 + half,
            this.ghostZ + 0.5 + half
         );
         Gizmos.cuboid(
            ghost,
            GizmoStyle.strokeAndFill(
               WorldRender.fade(this.ghostColour, this.ghostAlpha * (0.8F + 0.2F * breathe)),
               4.0F,
               WorldRender.fade(this.ghostColour, this.ghostAlpha * (0.26F + 0.08F * breathe))
            )
         );
      }

      if (overlays && this.cell != null && this.support != null && this.face != null) {
         Gizmos.rect(
            corner(this.support, this.face, 0.06, false),
            corner(this.support, this.face, 0.06, true),
            this.face,
            GizmoStyle.strokeAndFill(
               WorldRender.fade(this.stateColour, this.ghostAlpha), 4.0F, WorldRender.fade(this.stateColour, this.ghostAlpha * (0.4F + 0.2F * breathe))
            )
         );
         float ripple = seconds % 0.8F / 0.8F;
         double inset = 0.44 - 0.36 * ripple;
         Gizmos.rect(
            corner(this.support, this.face, inset, false),
            corner(this.support, this.face, inset, true),
            this.face,
            GizmoStyle.stroke(WorldRender.fade(this.stateColour, this.ghostAlpha * (1.0F - ripple)), 3.0F)
         );
      }

      Iterator<Pop> it = this.pops.iterator();

      while (it.hasNext()) {
         Pop pop = (Pop)it.next();
         float age = (float)(now - pop.at) / 1.0E9F;
         if (age >= 0.45F) {
            it.remove();
         } else if (overlays) {
            float left = 1.0F - age / 0.45F;
            double half = 0.5 * Math.max(1.0F, spring(age)) + 0.008;
            double cx = pop.cell.getX() + 0.5;
            double cy = pop.cell.getY() + 0.5;
            double cz = pop.cell.getZ() + 0.5;
            Gizmos.cuboid(
               new AABB(cx - half, cy - half, cz - half, cx + half, cy + half, cz + half),
               GizmoStyle.strokeAndFill(WorldRender.fade(pop.colour, left * left), 4.0F, WorldRender.fade(blendWhite(pop.colour), 0.6F * left * left * left))
            );
            double ring = 0.5 + 0.6 * (1.0F - left * left);
            double top = pop.cell.getY() + 1.01;
            Gizmos.rect(
               new Vec3(cx - ring, top, cz - ring),
               new Vec3(cx - ring, top, cz + ring),
               new Vec3(cx + ring, top, cz + ring),
               new Vec3(cx + ring, top, cz - ring),
               GizmoStyle.stroke(WorldRender.fade(pop.colour, left * left), 3.0F)
            );
         }
      }
   }

   private static int blendWhite(int argb) {
      return Theme.blend(argb, -1, 0.5F);
   }

   private static Vec3 corner(BlockPos pos, Direction face, double inset, boolean max) {
      double push = 0.004;
      Axis axis = face.getAxis();
      double ix = axis == Axis.X ? -push : inset;
      double iy = axis == Axis.Y ? -push : inset;
      double iz = axis == Axis.Z ? -push : inset;
      return max ? new Vec3(pos.getX() + 1 - ix, pos.getY() + 1 - iy, pos.getZ() + 1 - iz) : new Vec3(pos.getX() + ix, pos.getY() + iy, pos.getZ() + iz);
   }

   void submit(PoseStack poses, SubmitNodeCollector collector, Vec3 camera) {
      if (!this.pops.isEmpty()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            long now = System.nanoTime();
            Iterator<Pop> it = this.pops.iterator();

            while (it.hasNext()) {
               Pop pop = (Pop)it.next();
               BlockState state = level.getBlockState(pop.cell);
               if (state.isAir()) {
                  it.remove();
               } else {
                  float scale = spring((float)(now - pop.at) / 1.0E9F);
                  if (!(scale < 1.004F) && state.getRenderShape() == RenderShape.MODEL) {
                     MovingBlockRenderState model = pop.model;
                     if (model == null || model.blockState != state) {
                        model = new MovingBlockRenderState();
                        model.blockPos = pop.cell;
                        model.randomSeedPos = pop.cell;
                        model.blockState = state;
                        model.biome = level.getBiome(pop.cell);
                        model.cardinalLighting = level.cardinalLighting();
                        model.lightEngine = level.getLightEngine();
                        pop.model = model;
                     }

                     poses.pushPose();
                     poses.translate(pop.cell.getX() + 0.5 - camera.x, pop.cell.getY() + 0.5 - camera.y, pop.cell.getZ() + 0.5 - camera.z);
                     poses.scale(scale, scale, scale);
                     poses.translate(-0.5F, -0.5F, -0.5F);
                     collector.submitMovingBlock(poses, model);
                     poses.popPose();
                  }
               }
            }
         }
      }
   }
}
