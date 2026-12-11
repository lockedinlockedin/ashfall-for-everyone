package com.notmeower.client.impl.utils;

import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.EntityMarks$Look;
import com.notmeower.client.render.threed.OverlayPass;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.entity.Entity;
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
public final class EspStyle {
   private static final int[][] EDGES = new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
   private static final int[][] FACES = new int[][]{{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
   private static final int[] EDGE_FACES = new int[EDGES.length];
   private static final int FADE_BANDS = 6;
   private static final int OUTLINE_SHADOW = -1946157056;
   private BooleanSetting header = new BooleanSetting("Box", true);
   private final ModeSetting boxStyle;
   private final BooleanSetting outline = new BooleanSetting("Outline", true);
   private final BooleanSetting outlineShadow = new BooleanSetting("Outline shadow", true);
   private final BooleanSetting boxGlow = new BooleanSetting("Glow", false);
   private final NumberSetting glowSize = new NumberSetting("Glow size", 4.0, 1.5, 12.0, 0.5);
   private final NumberSetting cornerLength;
   private final NumberSetting lineWidth;
   private final BooleanSetting fillBoxes = new BooleanSetting("Fill", true);
   private final ModeSetting fillStyle = new ModeSetting("Fill style", "Faces", "Faces", "Silhouette", "Faded");
   private final NumberSetting fillOpacity;
   private final ModeSetting fillColour = new ModeSetting("Fill colour", "Entry", "Entry", "Custom");
   private final RgbSetting fillCustom = new RgbSetting("Custom fill colour", -6595338);
   private final NumberSetting inflate = new NumberSetting("Box inflate", 0.0, 0.0, 1.0, 0.05, "b");
   private final BooleanSetting fadeDistance = new BooleanSetting("Fade with distance", false);
   private final NumberSetting farOpacity = new NumberSetting("Far opacity", 30.0, 0.0, 100.0, 5.0, "%");
   private final BooleanSetting tracers = new BooleanSetting("Tracers", false);
   private final ModeSetting tracerOrigin = new ModeSetting("Tracer origin", "Crosshair", "Crosshair", "Ring", "Bottom", "Top");
   private final NumberSetting ringFov = new NumberSetting("Ring FOV", 60.0, 5.0, 170.0, 1.0, "°");
   private final BooleanSetting drawRing = new BooleanSetting("Draw ring", true);
   private final RgbSetting ringColour = new RgbSetting("Ring colour", -2130706433);
   private final NumberSetting ringWidth = new NumberSetting("Ring width", 1.0, 0.5, 4.0, 0.5);
   private final NumberSetting tracerWidth = new NumberSetting("Tracer width", 1.5, 0.5, 5.0, 0.5);
   private final NumberSetting tracerOpacity = new NumberSetting("Tracer opacity", 70.0, 5.0, 100.0, 5.0, "%");
   private final ModeSetting tracerColour = new ModeSetting("Tracer colour", "Entry", "Entry", "Custom");
   private final RgbSetting tracerCustom = new RgbSetting("Custom tracer colour", -6595338);
   private final NumberSetting tracerFov = new NumberSetting("Tracer FOV", 360.0, 10.0, 360.0, 5.0, "°");
   private final BooleanSetting highlight = new BooleanSetting("Highlight", false);
   private final BooleanSetting highlightFill = new BooleanSetting("Highlight fill", false);
   private final BooleanSetting chams = new BooleanSetting("Chams", false);
   private final BooleanSetting chamsTint = new BooleanSetting("Chams tint", false);
   private final BooleanSetting labels;
   private final NumberSetting textSize = new NumberSetting("Text size", 8.0, 5.0, 16.0, 0.5, "px");
   private final ModeSetting labelPosition = new ModeSetting("Label position", "Above", "Above", "Below");
   private final BooleanSetting labelBackground = new BooleanSetting("Label background", false);
   private final RgbSetting labelBackgroundColour = new RgbSetting("Label background colour", Integer.MIN_VALUE);
   private final ModeSetting labelColour = new ModeSetting("Label colour", "Entry", "Entry", "White", "Custom");
   private final RgbSetting labelCustom = new RgbSetting("Custom label colour", -1);
   private final BooleanSetting showDistance = new BooleanSetting("Distance", true);
   private final NumberSetting labelRange = new NumberSetting("Label range", 32.0, 4.0, 128.0, 2.0, "m");
   private final List<Setting<?>> settings = new ArrayList();
   private boolean boxed = true;
   private boolean fillOffered = true;
   private boolean tintOffered = true;
   private boolean chamsOffered = true;
   private static final ThreadLocal<float[]> BOUNDS_SCRATCH;

   public EspStyle(String shape, double corner, double line, double fill) {
      this(shape, corner, line, fill, true);
   }

   public EspStyle(String shape, double corner, double line, double fill, boolean labelsOn) {
      this.boxStyle = new ModeSetting("Box style", shape, "3D", "3D corners", "2D", "2D corners", "Base", "None");
      this.cornerLength = new NumberSetting("Corner length", corner, 5.0, 50.0, 1.0, "%");
      this.lineWidth = new NumberSetting("Line width", line, 0.5, 4.0, 0.5);
      this.fillOpacity = new NumberSetting("Fill opacity", fill, 0.0, 100.0, 1.0);
      this.labels = new BooleanSetting("Labels", labelsOn);
      this.settings.add(this.header);
      this.settings.add(this.boxStyle);
      this.settings.add(this.outline);
      this.settings.add(this.outlineShadow);
      this.settings.add(this.boxGlow);
      this.settings.add(this.glowSize);
      this.settings.add(this.cornerLength);
      this.settings.add(this.lineWidth);
      this.settings.add(this.fillBoxes);
      this.settings.add(this.fillStyle);
      this.settings.add(this.fillOpacity);
      this.settings.add(this.fillColour);
      this.settings.add(this.fillCustom);
      this.settings.add(this.inflate);
      this.settings.add(this.fadeDistance);
      this.settings.add(this.farOpacity);
      this.settings.add(this.tracers);
      this.settings.add(this.tracerOrigin);
      this.settings.add(this.ringFov);
      this.settings.add(this.drawRing);
      this.settings.add(this.ringColour);
      this.settings.add(this.ringWidth);
      this.settings.add(this.tracerWidth);
      this.settings.add(this.tracerOpacity);
      this.settings.add(this.tracerColour);
      this.settings.add(this.tracerCustom);
      this.settings.add(this.tracerFov);
      this.settings.add(this.highlight);
      this.settings.add(this.highlightFill);
      this.settings.add(this.chams);
      this.settings.add(this.chamsTint);
      this.settings.add(this.labels);
      this.settings.add(this.textSize);
      this.settings.add(this.labelPosition);
      this.settings.add(this.labelBackground);
      this.settings.add(this.labelBackgroundColour);
      this.settings.add(this.labelColour);
      this.settings.add(this.labelCustom);
      this.settings.add(this.showDistance);
      this.settings.add(this.labelRange);
      this.wire();
      this.wireTracers();
      this.highlightFill.visibleWhen(this.highlight::get).revealedBy(this.highlight);
      this.chamsTint.visibleWhen(this.chams::get).revealedBy(this.chams);
      this.wireLabels();
   }

   public EspStyle withoutModel() {
      this.settings.remove(this.highlight);
      this.settings.remove(this.highlightFill);
      this.settings.remove(this.chams);
      this.settings.remove(this.chamsTint);
      this.chamsOffered = false;
      return this;
   }

   public EspStyle withoutBox() {
      this.boxed = false;
      this.settings.remove(this.header);
      this.settings.remove(this.boxStyle);
      this.settings.remove(this.outline);
      this.settings.remove(this.outlineShadow);
      this.settings.remove(this.boxGlow);
      this.settings.remove(this.glowSize);
      this.settings.remove(this.cornerLength);
      this.settings.remove(this.lineWidth);
      this.settings.remove(this.fillBoxes);
      this.settings.remove(this.fillStyle);
      this.settings.remove(this.fillOpacity);
      this.settings.remove(this.fillColour);
      this.settings.remove(this.fillCustom);
      this.settings.remove(this.inflate);
      this.settings.remove(this.fadeDistance);
      this.settings.remove(this.farOpacity);
      return this;
   }

   public EspStyle labelsEverywhere() {
      this.settings.remove(this.labelRange);
      return this;
   }

   public EspStyle withoutChams() {
      this.settings.remove(this.chams);
      this.settings.remove(this.chamsTint);
      this.chamsOffered = false;
      return this;
   }

   public EspStyle withoutHighlightFill() {
      this.settings.remove(this.highlightFill);
      this.fillOffered = false;
      return this;
   }

   public EspStyle withoutChamsTint() {
      this.settings.remove(this.chamsTint);
      this.tintOffered = false;
      return this;
   }

   public BooleanSetting highlightSetting() {
      return this.highlight;
   }

   public BooleanSetting highlightFillSetting() {
      return this.highlightFill;
   }

   public BooleanSetting chamsSetting() {
      return this.chams;
   }

   public EntityMarks$Look look(int argb, int markTint) {
      boolean glow = this.highlight.get();
      boolean through = this.chamsOffered && this.chams.get();
      if (!glow && !through) {
         return null;
      } else {
         int tint = markTint != 0 ? markTint : (this.tintOffered && this.chamsTint.get() ? argb : 0);
         return new EntityMarks$Look(argb, glow, this.fillOffered && this.highlightFill.get(), through, tint);
      }
   }

   public List<Setting<?>> settings() {
      return this.settings;
   }

   public EspStyle under(BooleanSetting parent) {
      this.settings.remove(this.header);
      this.header = parent;
      this.wire();
      return this;
   }

   public EspStyle withoutLabels() {
      this.settings.remove(this.labels);
      this.settings.remove(this.textSize);
      this.settings.remove(this.labelPosition);
      this.settings.remove(this.labelBackground);
      this.settings.remove(this.labelBackgroundColour);
      this.settings.remove(this.labelColour);
      this.settings.remove(this.labelCustom);
      this.settings.remove(this.showDistance);
      this.settings.remove(this.labelRange);
      return this;
   }

   private void wire() {
      BooleanSupplier on = () -> this.header.get();
      BooleanSupplier shaped = this::shaped;
      this.boxStyle.visibleWhen(on).revealedBy(this.header);
      this.outline.visibleWhen(shaped).revealedBy(this.header);
      this.outlineShadow.visibleWhen(() -> this.shaped() && this.outline.get()).revealedBy(this.outline);
      this.boxGlow.visibleWhen(() -> this.shaped() && this.outline.get()).revealedBy(this.outline);
      this.glowSize.visibleWhen(() -> this.shaped() && this.outline.get() && this.boxGlow.get()).revealedBy(this.boxGlow);
      this.cornerLength.visibleWhen(() -> this.header.get() && (this.boxStyle.is("2D corners") || this.boxStyle.is("3D corners"))).revealedBy(this.header);
      this.lineWidth.visibleWhen(shaped).revealedBy(this.header);
      this.fillBoxes.visibleWhen(shaped).revealedBy(this.header);
      this.fillStyle.visibleWhen(() -> this.shaped() && this.fillBoxes.get()).revealedBy(this.fillBoxes);
      this.fillOpacity.visibleWhen(() -> this.shaped() && this.fillBoxes.get()).revealedBy(this.fillBoxes);
      this.fillColour.visibleWhen(() -> this.shaped() && this.fillBoxes.get()).revealedBy(this.fillBoxes);
      this.fillCustom.visibleWhen(() -> this.shaped() && this.fillBoxes.get() && this.fillColour.is("Custom")).revealedBy(this.fillBoxes);
      this.inflate.visibleWhen(shaped).revealedBy(this.header);
      this.fadeDistance.visibleWhen(shaped).revealedBy(this.header);
      this.farOpacity.visibleWhen(() -> this.shaped() && this.fadeDistance.get()).revealedBy(this.fadeDistance);
   }

   private void wireTracers() {
      BooleanSupplier on = this.tracers::get;
      BooleanSupplier ring = () -> this.tracers.get() && this.tracerOrigin.is("Ring");
      this.tracerOrigin.visibleWhen(on).revealedBy(this.tracers);
      this.ringFov.visibleWhen(ring).revealedBy(this.tracers);
      this.drawRing.visibleWhen(ring).revealedBy(this.tracers);
      this.ringColour.visibleWhen(() -> ring.getAsBoolean() && this.drawRing.get()).revealedBy(this.drawRing);
      this.ringWidth.visibleWhen(() -> ring.getAsBoolean() && this.drawRing.get()).revealedBy(this.drawRing);
      this.tracerWidth.visibleWhen(on).revealedBy(this.tracers);
      this.tracerOpacity.visibleWhen(on).revealedBy(this.tracers);
      this.tracerColour.visibleWhen(on).revealedBy(this.tracers);
      this.tracerCustom.visibleWhen(() -> this.tracers.get() && this.tracerColour.is("Custom")).revealedBy(this.tracers);
      this.tracerFov.visibleWhen(on).revealedBy(this.tracers);
   }

   private void wireLabels() {
      BooleanSupplier on = this.labels::get;
      this.textSize.visibleWhen(on).revealedBy(this.labels);
      this.labelPosition.visibleWhen(on).revealedBy(this.labels);
      this.labelBackground.visibleWhen(on).revealedBy(this.labels);
      this.labelBackgroundColour.visibleWhen(() -> this.labels.get() && this.labelBackground.get()).revealedBy(this.labelBackground);
      this.labelColour.visibleWhen(on).revealedBy(this.labels);
      this.labelCustom.visibleWhen(() -> this.labels.get() && this.labelColour.is("Custom")).revealedBy(this.labels);
      this.showDistance.visibleWhen(on).revealedBy(this.labels);
      this.labelRange.visibleWhen(on).revealedBy(this.labels);
   }

   public boolean enabled() {
      return this.header.get();
   }

   public boolean shaped() {
      return this.header.get() && !this.boxStyle.is("None");
   }

   public float lineWidth() {
      return (float)this.lineWidth.get();
   }

   public float fillAlpha() {
      return this.fillBoxes.get() ? (float)(this.fillOpacity.get() / 100.0) : 0.0F;
   }

   public boolean tracersOn() {
      return this.tracers.get();
   }

   public BooleanSetting labelsSetting() {
      return this.labels;
   }

   public boolean labelsOn() {
      return this.labels.get();
   }

   public float textSize() {
      return (float)this.textSize.get();
   }

   public boolean showsDistance() {
      return this.showDistance.get();
   }

   public double labelRange() {
      return this.labelRange.get();
   }

   public int faded(int argb, double fraction) {
      if (!this.fadeDistance.get()) {
         return argb;
      } else {
         float far = (float)(this.farOpacity.get() / 100.0);
         float keep = 1.0F - (1.0F - far) * (float)Math.max(0.0, Math.min(1.0, fraction));
         return WorldRender.fade(argb, keep);
      }
   }

   public WorldRender$Bounds draw(WorldRender$View view, AABB box, int argb) {
      return this.draw(view, box, argb, this.lineWidth(), 0.0);
   }

   public WorldRender$Bounds draw(WorldRender$View view, AABB box, int argb, float stroke) {
      return this.draw(view, box, argb, stroke, 0.0);
   }

   public WorldRender$Bounds bounds(WorldRender$View view, AABB box) {
      double grow = this.inflate.get();
      if (grow > 0.0) {
         box = box.inflate(grow);
      }

      return WorldRender.bounds(view, box);
   }

   public WorldRender$Bounds draw(WorldRender$View view, AABB box, int argb, float stroke, double fraction) {
      double grow = this.inflate.get();
      if (grow > 0.0) {
         box = box.inflate(grow);
      }

      if (this.boxed && this.header.get()) {
         argb = this.faded(argb, fraction);
         float[][] points = WorldRender.cornerScratch();
         int front = WorldRender.projectCorners(view, box, points);
         if (front == 0) {
            return null;
         } else {
            WorldRender$Bounds placed = WorldRender.clippedBounds(view, points);
            if (placed == null) {
               return null;
            } else {
               float[] bounds = (float[])BOUNDS_SCRATCH.get();
               bounds[0] = placed.minX();
               bounds[1] = placed.minY();
               bounds[2] = placed.maxX();
               bounds[3] = placed.maxY();
               String style = this.boxStyle.get();
               float fillAlpha = this.fillAlpha() * WorldRender.coverageFade(view, points);
               if (fillAlpha > 0.0F) {
                  int fill = this.fillColour.is("Custom") ? this.faded(this.fillCustom.argb(), fraction) : argb;
                  this.drawFill(style, points, bounds, fill, fillAlpha);
               }

               if (this.outline.get() && !style.equals("None")) {
                  this.strokeBox(style, points, bounds, WorldRender.fade(argb, 0.95F), stroke, visibleFaces(view, box));
               }

               return placed;
            }
         }
      } else {
         return WorldRender.bounds(view, box);
      }
   }

   public void ring(WorldRender$View view) {
      if (this.tracers.get() && this.tracerOrigin.is("Ring") && this.drawRing.get()) {
         float[] centre = WorldRender.crosshair(view);
         SkijaRenderer.hollowCircle(centre[0], centre[1], this.ringRadius(view), (float)this.ringWidth.get(), this.ringColour.argb());
      }
   }

   private float ringRadius(WorldRender$View view) {
      double[] basis = view.basis();
      double halfHeight = basis[6] / 2.0;
      double radius = halfHeight * Math.tan(Math.toRadians(this.ringFov.get()) / 2.0) / basis[3];
      return (float)Math.min(radius, Math.min(basis[5], basis[6]) / 2.0);
   }

   public void tracer(WorldRender$View view, Vec3 to, int argb, double fraction) {
      if (this.tracers.get()) {
         double[] basis = view.basis();
         if (this.tracerFov.get() < 360.0) {
            double[] forward = view.forward();
            double dx = to.x - basis[0];
            double dy = to.y - basis[1];
            double dz = to.z - basis[2];
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (length <= 1.0E-6) {
               return;
            }

            double cos = (dx * forward[0] + dy * forward[1] + dz * forward[2]) / length;
            if (cos < Math.cos(Math.toRadians(this.tracerFov.get()) / 2.0)) {
               return;
            }
         }

         float[] point = WorldRender.project(view, to.x, to.y, to.z);
         if (point[2] == 1.0F) {
            float[] centre = WorldRender.crosshair(view);
            String colour = this.tracerOrigin.get();
            float fromY;
            float fromX;
            switch (colour) {
               case "Bottom":
                  fromX = centre[0];
                  fromY = (float)basis[6];
                  break;
               case "Top":
                  fromX = centre[0];
                  fromY = 0.0F;
                  break;
               case "Ring":
                  float radius = this.ringRadius(view);
                  float ox = point[0] - centre[0];
                  float oy = point[1] - centre[1];
                  float away = (float)Math.sqrt(ox * ox + oy * oy);
                  if (away <= radius) {
                     return;
                  }

                  fromX = centre[0] + ox / away * radius;
                  fromY = centre[1] + oy / away * radius;
                  break;
               default:
                  fromX = centre[0];
                  fromY = centre[1];
            }

            int colour = this.tracerColour.is("Custom") ? this.tracerCustom.argb() : argb;
            int var22 = this.faded(colour, fraction);
            SkijaRenderer.line(
               fromX, fromY, point[0], point[1], (float)this.tracerWidth.get(), WorldRender.fade(var22, (float)(this.tracerOpacity.get() / 100.0))
            );
         }
      }
   }

   public void label(WorldRender$Bounds bounds, String text, int argb, double dist) {
      this.label(bounds, text, argb, dist, false);
   }

   public void label(WorldRender$Bounds bounds, String text, int argb, double dist, boolean always) {
      if (this.labels.get() && bounds != null && text != null && !text.isEmpty()) {
         if (always || !(dist > this.labelRange.get())) {
            if (this.showDistance.get()) {
               text = text + "  " + (int)dist + "m";
            }

            float size = (float)this.textSize.get();
            float width = SkijaRenderer.textWidth(text, size);
            float x = bounds.centerX() - width / 2.0F;
            float y = this.labelPosition.is("Below") ? bounds.maxY() + 2.0F : bounds.minY() - 2.0F - size;
            String pad = this.labelColour.get();

            int colour = switch (pad) {
               case "White" -> -1;
               case "Custom" -> this.labelCustom.argb();
               default -> argb;
            };
            if (this.labelBackground.get()) {
               float pad = 2.0F;
               SkijaRenderer.rect(x - pad, y - pad * 0.5F, width + pad * 2.0F, size + pad, this.labelBackgroundColour.argb(), 2.0F);
            }

            SkijaRenderer.text(text, x, y, size, colour);
         }
      }
   }

   private static int visibleFaces(WorldRender$View view, AABB box) {
      double[] eye = view.basis();
      int mask = 0;
      if (eye[1] < box.minY) {
         mask |= 1;
      }

      if (eye[1] > box.maxY) {
         mask |= 2;
      }

      if (eye[2] < box.minZ) {
         mask |= 4;
      }

      if (eye[0] > box.maxX) {
         mask |= 8;
      }

      if (eye[2] > box.maxZ) {
         mask |= 16;
      }

      if (eye[0] < box.minX) {
         mask |= 32;
      }

      return mask == 0 ? (1 << FACES.length) - 1 : mask;
   }

   private void strokeBox(String style, float[][] points, float[] bounds, int color, float stroke, int visible) {
      switch (style) {
         case "2D":
            this.strokeLayers(List.of(rectPath(bounds)), true, stroke, color);
            break;
         case "2D corners":
            this.strokeLayers(this.rectCorners(bounds), false, stroke, color);
            break;
         case "3D corners":
            this.strokeLayers(this.edgeCorners(points, visible), false, stroke, color);
            break;
         case "Base":
            float[] base = basePath(points);
            if (base != null) {
               this.strokeLayers(List.of(base), true, stroke, color);
            }
            break;
         default:
            this.strokeLayers(edges(points), false, stroke, color);
      }
   }

   private void strokeLayers(List<float[]> lines, boolean closed, float stroke, int color) {
      if (!lines.isEmpty()) {
         if (this.boxGlow.get()) {
            float glow = (float)this.glowSize.get();
            strokeAll(lines, closed, stroke * glow, WorldRender.fade(color, 0.1F));
            strokeAll(lines, closed, stroke * glow * 0.5F, WorldRender.fade(color, 0.18F));
         }

         if (this.outlineShadow.get()) {
            strokeAll(lines, closed, stroke + 1.6F, -1946157056);
         }

         strokeAll(lines, closed, stroke, color);
      }
   }

   private static void strokeAll(List<float[]> lines, boolean closed, float thickness, int color) {
      for (float[] line : lines) {
         if (!closed && line.length == 4) {
            SkijaRenderer.line(line[0], line[1], line[2], line[3], thickness, color);
         } else {
            SkijaRenderer.polyline(line, thickness, color, closed);
         }
      }
   }

   private static List<float[]> edges(float[][] points) {
      List<float[]> out = new ArrayList(12);

      for (int[] edge : EDGES) {
         if (points[edge[0]][2] == 1.0F && points[edge[1]][2] == 1.0F) {
            out.add(new float[]{points[edge[0]][0], points[edge[0]][1], points[edge[1]][0], points[edge[1]][1]});
         }
      }

      return out;
   }

   private List<float[]> edgeCorners(float[][] points, int visible) {
      float fraction = (float)(this.cornerLength.get() / 100.0);
      List<float[]> out = new ArrayList(24);

      for (int i = 0; i < EDGES.length; i++) {
         if ((EDGE_FACES[i] & visible) != 0) {
            int[] edge = EDGES[i];
            float[] a = points[edge[0]];
            float[] b = points[edge[1]];
            if (a[2] == 1.0F && b[2] == 1.0F) {
               out.add(new float[]{a[0], a[1], a[0] + (b[0] - a[0]) * fraction, a[1] + (b[1] - a[1]) * fraction});
               out.add(new float[]{b[0], b[1], b[0] + (a[0] - b[0]) * fraction, b[1] + (a[1] - b[1]) * fraction});
            }
         }
      }

      return out;
   }

   private static float[] rectPath(float[] bounds) {
      return new float[]{bounds[0], bounds[1], bounds[2], bounds[1], bounds[2], bounds[3], bounds[0], bounds[3]};
   }

   private List<float[]> rectCorners(float[] bounds) {
      float width = bounds[2] - bounds[0];
      float height = bounds[3] - bounds[1];
      float arm = Math.max(2.0F, Math.min(width, height) * (float)(this.cornerLength.get() / 100.0));
      List<float[]> out = new ArrayList(4);
      out.add(new float[]{bounds[0], bounds[1] + arm, bounds[0], bounds[1], bounds[0] + arm, bounds[1]});
      out.add(new float[]{bounds[2] - arm, bounds[1], bounds[2], bounds[1], bounds[2], bounds[1] + arm});
      out.add(new float[]{bounds[2], bounds[3] - arm, bounds[2], bounds[3], bounds[2] - arm, bounds[3]});
      out.add(new float[]{bounds[0] + arm, bounds[3], bounds[0], bounds[3], bounds[0], bounds[3] - arm});
      return out;
   }

   private static float[] basePath(float[][] points) {
      for (int i = 0; i < 4; i++) {
         if (points[i][2] != 1.0F) {
            return null;
         }
      }

      return new float[]{points[0][0], points[0][1], points[1][0], points[1][1], points[2][0], points[2][1], points[3][0], points[3][1]};
   }

   private void drawFill(String style, float[][] points, float[] bounds, int color, float alpha) {
      if (!style.equals("None")) {
         if (style.equals("Base")) {
            float[] base = basePath(points);
            if (base != null) {
               SkijaRenderer.polygon(base, WorldRender.fade(color, alpha));
            }
         } else if (style.startsWith("2D")) {
            float width = bounds[2] - bounds[0];
            float height = bounds[3] - bounds[1];
            if (this.fillStyle.is("Faded")) {
               SkijaRenderer.gradientRect(bounds[0], bounds[1], width, height, WorldRender.fade(color, alpha * 0.12F), WorldRender.fade(color, alpha), true);
            } else {
               SkijaRenderer.rect(bounds[0], bounds[1], width, height, WorldRender.fade(color, alpha));
            }
         } else {
            String width = this.fillStyle.get();
            switch (width) {
               case "Silhouette":
                  float[] shape = hull(points);
                  if (shape != null) {
                     SkijaRenderer.polygon(shape, WorldRender.fade(color, alpha));
                  }
                  break;
               case "Faded":
                  float[] shapex = hull(points);
                  if (shapex == null) {
                     return;
                  }

                  float top = bounds[1];
                  float band = (bounds[3] - bounds[1]) / 6.0F;
                  if (band <= 0.0F) {
                     return;
                  }

                  if (OverlayPass.submitting()) {
                     int corners = shapex.length / 2;
                     int[] colours = new int[corners];
                     float height = bounds[3] - bounds[1];

                     for (int i = 0; i < corners; i++) {
                        float depth = height <= 0.0F ? 1.0F : Math.max(0.0F, Math.min(1.0F, (shapex[i * 2 + 1] - top) / height));
                        colours[i] = WorldRender.fade(color, alpha * (0.12F + 0.88F * depth));
                     }

                     OverlayPass.polygon(shapex, corners, 0, colours);
                     return;
                  }

                  for (int i = 0; i < 6; i++) {
                     float depth = (i + 0.5F) / 6.0F;
                     SkijaRenderer.pushScissor(bounds[0] - 1.0F, top + i * band, bounds[2] - bounds[0] + 2.0F, band + 1.0F);
                     SkijaRenderer.polygon(shapex, WorldRender.fade(color, alpha * (0.12F + 0.88F * depth)));
                     SkijaRenderer.popScissor();
                  }
                  break;
               default:
                  int faceColor = WorldRender.fade(color, alpha);

                  for (int[] face : FACES) {
                     if (points[face[0]][2] + points[face[1]][2] + points[face[2]][2] + points[face[3]][2] == 4.0F) {
                        SkijaRenderer.polygon(
                           new float[]{
                              points[face[0]][0],
                              points[face[0]][1],
                              points[face[1]][0],
                              points[face[1]][1],
                              points[face[2]][0],
                              points[face[2]][1],
                              points[face[3]][0],
                              points[face[3]][1]
                           },
                           faceColor
                        );
                     }
                  }
            }
         }
      }
   }

   private static float[] hull(float[][] points) {
      List<float[]> front = new ArrayList(8);

      for (float[] point : points) {
         if (point[2] == 1.0F) {
            front.add(point);
         }
      }

      if (front.size() < 3) {
         return null;
      } else {
         front.sort((a, b) -> a[0] != b[0] ? Float.compare(a[0], b[0]) : Float.compare(a[1], b[1]));
         float[][] chain = new float[front.size() * 2 + 1][];
         int size = 0;

         for (float[] pointx : front) {
            while (size >= 2 && cross(chain[size - 2], chain[size - 1], pointx) <= 0.0F) {
               size--;
            }

            chain[size++] = pointx;
         }

         int i = front.size() - 2;

         for (int lower = size + 1; i >= 0; i--) {
            float[] pointx = (float[])front.get(i);

            while (size >= lower && cross(chain[size - 2], chain[size - 1], pointx) <= 0.0F) {
               size--;
            }

            chain[size++] = pointx;
         }

         i = size - 1;
         if (i < 3) {
            return null;
         } else {
            float[] out = new float[i * 2];

            for (int ix = 0; ix < i; ix++) {
               out[ix * 2] = chain[ix][0];
               out[ix * 2 + 1] = chain[ix][1];
            }

            return out;
         }
      }
   }

   private static float cross(float[] origin, float[] a, float[] b) {
      return (a[0] - origin[0]) * (b[1] - origin[1]) - (a[1] - origin[1]) * (b[0] - origin[0]);
   }

   public static AABB interpolated(Entity entity, float partialTick) {
      Vec3 shown = entity.getPosition(partialTick);
      Vec3 now = entity.position();
      return entity.getBoundingBox().move(shown.x - now.x, shown.y - now.y, shown.z - now.z);
   }

   static {
      for (int e = 0; e < EDGES.length; e++) {
         int mask = 0;

         for (int f = 0; f < FACES.length; f++) {
            boolean holdsFirst = false;
            boolean holdsSecond = false;

            for (int vertex : FACES[f]) {
               holdsFirst |= vertex == EDGES[e][0];
               holdsSecond |= vertex == EDGES[e][1];
            }

            if (holdsFirst && holdsSecond) {
               mask |= 1 << f;
            }
         }

         EDGE_FACES[e] = mask;
      }

      BOUNDS_SCRATCH = Scratch.floats(4);
   }
}
