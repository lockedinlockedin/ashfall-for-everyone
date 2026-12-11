package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.autoroute.legit.LegitRing;
import com.notmeower.client.autoroute.legit.LegitRoute;
import com.notmeower.client.autoroute.legit.LegitRing.Kind;
import com.notmeower.client.autoroute.legit.LegitRing.Wait;
import com.notmeower.client.autoroute.legit.LegitRoute.Placed;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.modules.dungeons.LegitRouteDrawing.PathSegment;
import com.notmeower.client.render.threed.CgaRingGizmo;
import com.notmeower.client.render.threed.FrameRings;
import com.notmeower.client.render.threed.GlowLineGizmo;
import com.notmeower.client.render.threed.RingGizmo;
import com.notmeower.client.render.threed.WireCylinderGizmo;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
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
final class LegitRouteDrawing {
   private final LegitAutoRoutesModule module;
   private int labelVersion = -1;
   private List<Placed> labelRings;
   private boolean labelTaped;
   private Vec3 labelAt;
   private String labelText;
   private static final float LABEL_SIZE = 9.5F;
   private List<Placed> pathFor;
   private List<PathSegment> pathSegments = List.of();
   private static final double PATH_STEP = 0.6;
   private static final double PATH_JUMP = 2.0;

   LegitRouteDrawing(LegitAutoRoutesModule module) {
      this.module = module;
   }

   void overlay() {
      if (this.module.showRings.get() && Screens.worldOverlaysVisible()) {
         List<Placed> rings = this.module.placed();
         boolean taped = this.module.replay.hasRecording()
            && this.module.tapeVersion == this.module.route.version()
            && LegitRoute.keyOf(this.module.placedRoom).equals(this.module.tapeRoom);
         if (this.labelVersion != this.module.route.version() || this.labelRings != rings || this.labelTaped != taped) {
            this.refreshLabel(rings, taped);
         }

         if (this.labelText != null) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               float[] point = WorldRender.pointScratch();
               WorldRender.projectInto(view, this.labelAt.x, this.labelAt.y, this.labelAt.z, point);
               if (point[2] == 1.0F) {
                  WorldRender.label(this.labelText, point[0], point[1], 9.5F, this.module.startColor.argb());
               }
            }
         }
      }
   }

   private void refreshLabel(List<Placed> rings, boolean taped) {
      this.labelVersion = this.module.route.version();
      this.labelRings = rings;
      this.labelTaped = taped;
      this.labelAt = null;
      this.labelText = null;
      int from = LegitAutoRoutesModule.startNode(rings);
      if (from >= 0) {
         int ticks = 0;
         float speedRecorded = 0.0F;

         for (int i = from; i < rings.size(); i++) {
            LegitRing ring = ((Placed)rings.get(i)).source();
            if (ring.kind() == Kind.RECORD) {
               ticks += ring.frames().size();
               if (speedRecorded == 0.0F) {
                  speedRecorded = ring.speedStat();
               }
            }
         }

         if (taped) {
            ticks = this.module.replay.length();
         }

         if (ticks > 0) {
            this.labelAt = ((Placed)rings.get(from)).world().centre().add(0.0, 1.6, 0.0);
            this.labelText = String.format(Locale.ROOT, "%.1f s", ticks / 20.0) + (speedRecorded > 0.0F ? "  ·  " + Math.round(speedRecorded) + " speed" : "");
         }
      }
   }

   String startLabel() {
      return this.labelText;
   }

   void render3D() {
      if (this.module.showRings.get() && Minecraft.getInstance().player != null) {
         List<Placed> rings = this.module.placed();
         LegitRing next = this.module.runner.next(rings);
         LegitRing before = null;

         for (Placed ring : rings) {
            before = this.drawPlaced(ring, next, before);
         }

         this.drawPaths(rings);
         if (!this.module.editing) {
            this.drawMarks(rings, next);
         } else {
            for (BlockPos block : this.module.route.breakableIn(this.module.editRoom)) {
               Gizmos.cuboid(block, GizmoStyle.strokeAndFill(-38326, 2.0F, WorldRender.fade(-38326, 0.2F))).setAlwaysOnTop();
            }
         }
      }
   }

   private LegitRing drawPlaced(Placed ring, LegitRing next, LegitRing before) {
      LegitRing world = ring.world();
      boolean done = this.module.runner.finished(ring.source());
      this.drawRing(world, done, world == next);

      for (Wait wait : world.waits()) {
         int state = this.module.runner.waitState(ring.source(), wait);
         int argb = state == 2 ? WorldRender.fade(this.module.firedColor.argb(), 0.35F) : (state == 1 ? this.module.firedColor.argb() : -10166);
         this.drawShape(wait.centre(), (float)wait.width(), argb, state == 1 ? -65536 : -16640);
      }

      boolean movement = this.module.routeLines.is("Movement");
      if (!movement) {
         this.drawWaitLines(ring, world);
      }

      if (world.chained() && before != null && before.kind() == Kind.RECORD && (!movement || world.path().isEmpty() || before.path().isEmpty())) {
         this.drawChainLine(ring, world, before, movement);
      }

      return world;
   }

   private void drawWaitLines(Placed ring, LegitRing world) {
      Vec3 from = world.centre();

      for (Wait wait : world.waits()) {
         int argb = this.module.runner.waitState(ring.source(), wait) > 0
            ? WorldRender.fade(this.module.firedColor.argb(), 0.35F)
            : this.module.ringColor.argb();
         this.depth(GlowLineGizmo.solid(from.add(0.0, 0.08, 0.0), wait.centre().add(0.0, 0.08, 0.0), argb, 3.0F));
         from = wait.centre();
      }
   }

   private void drawChainLine(Placed ring, LegitRing world, LegitRing before, boolean movement) {
      int argb = this.module.runner.progress(ring.source()) >= 0 ? WorldRender.fade(this.module.firedColor.argb(), 0.35F) : this.module.ringColor.argb();
      Vec3 last = !before.waits().isEmpty() && !movement ? ((Wait)before.waits().getLast()).centre() : before.centre();
      this.depth(GlowLineGizmo.solid(last.add(0.0, 0.08, 0.0), world.centre().add(0.0, 0.08, 0.0), argb, 3.0F));
   }

   private void drawPaths(List<Placed> rings) {
      int pathArgb = WorldRender.fade(this.module.ringColor.argb(), 0.8F);
      int litArgb = WorldRender.fade(this.module.firedColor.argb(), 0.35F);
      if (this.module.routeLines.is("Movement")) {
         for (PathSegment segment : this.pathSegments(rings)) {
            boolean lit = this.module.runner.progress(segment.source()) > segment.frame();
            this.depth(GlowLineGizmo.solid(segment.from(), segment.to(), lit ? litArgb : pathArgb, 2.5F));
         }
      }
   }

   private void drawMarks(List<Placed> rings, LegitRing next) {
      LegitRing shown = next;
      if (this.module.marking != null) {
         for (Placed ring : rings) {
            if (ring.source() == this.module.marking) {
               shown = ring.world();
            }
         }
      }

      if (shown != null) {
         for (BlockPos block : shown.kind() == Kind.DESTROY ? this.module.route.breakableIn(this.module.placedRoom) : shown.blocks()) {
            Gizmos.cuboid(block, GizmoStyle.strokeAndFill(-38326, 2.0F, WorldRender.fade(-38326, 0.2F))).setAlwaysOnTop();
         }

         for (BlockPos secret : shown.secrets()) {
            Gizmos.cuboid(secret, GizmoStyle.strokeAndFill(-10166, 2.0F, WorldRender.fade(-10166, 0.2F))).setAlwaysOnTop();
         }
      }
   }

   private List<PathSegment> pathSegments(List<Placed> rings) {
      if (rings == this.pathFor) {
         return this.pathSegments;
      } else {
         this.pathFor = rings;
         List<PathSegment> out = new ArrayList();
         Vec3 lastEnd = null;
         Vec3 lift = new Vec3(0.0, 0.1, 0.0);

         for (Placed ring : rings) {
            List<Vec3> path = ring.world().path();
            if (path.isEmpty()) {
               lastEnd = null;
            } else {
               LegitRing source = ring.source();
               Vec3 kept = ring.world().chained() && lastEnd != null ? lastEnd : (Vec3)path.getFirst();

               for (int i = 0; i < path.size(); i++) {
                  Vec3 point = (Vec3)path.get(i);
                  Vec3 previous = i == 0 ? kept : (Vec3)path.get(i - 1);
                  if (point.distanceTo(previous) > 2.0) {
                     if (previous != kept) {
                        out.add(new PathSegment(kept.add(lift), previous.add(lift), source, Math.max(0, i - 1)));
                     }

                     out.add(new PathSegment(previous.add(lift), point.add(lift), source, i));
                     kept = point;
                  } else if (point.distanceTo(kept) >= 0.6 || i == path.size() - 1) {
                     out.add(new PathSegment(kept.add(lift), point.add(lift), source, i));
                     kept = point;
                  }
               }

               lastEnd = kept;
            }
         }

         this.pathSegments = List.copyOf(out);
         return this.pathSegments;
      }
   }

   private void drawRing(LegitRing ring, boolean done, boolean next) {
      int ak47 = next ? -65536 : (ring.kind() == Kind.STOP ? -5592406 : -16640);
      this.drawShape(ring.centre(), (float)ring.width(), this.colour(ring, done, next), ak47);
   }

   private void drawShape(Vec3 centre, float radius, int argb, int ak47) {
      if (this.module.shape.is("BBG")) {
         this.depth(WireCylinderGizmo.draw(centre.add(0.0, 0.11, 0.0), radius, -0.01F, 10, 0.0F, argb, 2.0F));
      } else if (this.module.shape.is("Ak47")) {
         this.depth(WireCylinderGizmo.draw(centre.add(0.0, 0.01, 0.0), radius * 1.4F, 0.1F, 4, (float) (Math.PI / 4), ak47, 2.0F));
      } else if (this.module.shape.is("CGA")) {
         this.depth(CgaRingGizmo.draw(centre, radius, 1.0F));
      } else if (this.module.shape.is("Hitbox")) {
         AABB box = new AABB(centre.x - radius, centre.y - 0.6, centre.z - radius, centre.x + radius, centre.y + 1.6, centre.z + radius);
         this.depth(Gizmos.cuboid(box, GizmoStyle.strokeAndFill(argb, 2.0F, WorldRender.fade(argb, 0.18F))));
      } else {
         if (!FrameRings.submit(centre.add(0.0, 0.08, 0.0), radius, argb, 5.0F, 0.18F, this.module.shape.is("Square"), !this.module.depth.get())) {
            this.depth(
               RingGizmo.drawDepthTested(centre.add(0.0, 0.08, 0.0), radius, argb, 5.0F, 0.18F, this.module.shape.is("Square"), 0.0F, 0.0F, RingGizmo.NO_SPARKS)
            );
         }
      }
   }

   private int colour(LegitRing ring, boolean done, boolean next) {
      if (next) {
         return this.module.firedColor.argb();
      } else if (done) {
         return WorldRender.fade(this.module.firedColor.argb(), 0.35F);
      } else {
         return ring.start() ? this.module.startColor.argb() : this.module.ringColor.argb();
      }
   }

   private void depth(GizmoProperties gizmo) {
      if (!this.module.depth.get()) {
         gizmo.setAlwaysOnTop();
      }
   }
}
