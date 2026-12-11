package com.notmeower.client.render.threed;

import com.notmeower.client.api.events.EventBus;
import com.notmeower.client.impl.utils.Scratch;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.SecondaryCameraPass;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.BlockOutline.Quad;
import com.notmeower.client.render.threed.BlockOutline.Segment;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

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
public final class WorldRender {
   private static final int[][] EDGES = new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
   private static final int[][] FACES = new int[][]{{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
   private static WorldRender.View cachedView;
   private static double cachedCamX;
   private static double cachedCamY;
   private static double cachedCamZ;
   private static float cachedYaw;
   private static float cachedPitch;
   private static float cachedFov;
   private static int cachedWidth;
   private static int cachedHeight;
   static final double NEAR = 0.05;
   static final float FACE_NEAR = 0.5F;
   static final float GUARD = 2.0F;
   public static final float CLOSE_FACE_NEAR = 0.06F;
   static final float COVER_FULL = 0.35F;
   static final float COVER_NONE = 0.6F;
   private static final ThreadLocal<float[]> CLIP_POINT = Scratch.floats(3);
   private static final ThreadLocal<float[][]> CORNER_SCRATCH = Scratch.floats(8, 6);
   private static final ThreadLocal<float[]> POINT_SCRATCH = Scratch.floats(3);
   private static final FrustumIntersection FRUSTUM = new FrustumIntersection();
   private static WorldRender.View frustumView;
   private static final ThreadLocal<int[]> CORNER_CODES = Scratch.ints(8);
   private static final ThreadLocal<float[]> POLY_IN = Scratch.floats(48);
   private static final ThreadLocal<float[][]> POLYS_SCRATCH = Scratch.floats(6, 32);
   private static final ThreadLocal<int[]> POLY_COUNTS = Scratch.ints(6);
   private static final ThreadLocal<float[]> POLY_OUT = Scratch.floats(32);
   private static final ThreadLocal<float[][]> CLIP_BUFFERS = Scratch.floats(2, 48);
   private static final ThreadLocal<float[]> SEGMENT_SCRATCH = Scratch.floats(4);
   static final double CAMERA_LENGTH = 1.0;
   static final double CAMERA_HALF_WIDTH = 0.4;
   static final double CAMERA_HALF_HEIGHT = 0.225;
   private static final int SIGHT_BITS = 8;
   private static final int SIGHT_SLOTS = 256;
   private static final int EMPTY_KEY = 0;
   private static final int[] sightKeys = new int[256];
   private static final boolean[] sightValues = new boolean[256];
   private static int sightTick = -1;
   private static final ThreadLocal<float[][]> QUADS_SCRATCH = Scratch.floats(6, 8);
   private static final ThreadLocal<float[]> EDGE_SCRATCH = Scratch.floats(96);

   private WorldRender() {
   }

   public static WorldRender.View camera() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && minecraft.player != null) {
         Camera camera = minecraft.gameRenderer.getMainCamera();
         Vec3 cam = camera.position();
         int viewWidth = minecraft.getWindow().getGuiScaledWidth();
         int viewHeight = minecraft.getWindow().getGuiScaledHeight();
         float cameraFov = camera.getFov();
         if (cachedView != null
            && cachedCamX == cam.x
            && cachedCamY == cam.y
            && cachedCamZ == cam.z
            && cachedYaw == camera.yRot()
            && cachedPitch == camera.xRot()
            && cachedFov == cameraFov
            && cachedWidth == viewWidth
            && cachedHeight == viewHeight) {
            return cachedView;
         } else {
            double yaw = -Math.toRadians(camera.yRot());
            double pitch = Math.toRadians(camera.xRot());
            double cosPitch = Math.cos(pitch);
            double sinPitch = Math.sin(pitch);
            double[] forward = new double[]{Math.sin(yaw) * cosPitch, -sinPitch, Math.cos(yaw) * cosPitch};
            double[] right = new double[]{-Math.cos(yaw), 0.0, Math.sin(yaw)};
            double[] up = new double[]{-right[2] * forward[1], right[2] * forward[0] - right[0] * forward[2], right[0] * forward[1]};
            float fovRadians = cameraFov > 10.0F ? (float)Math.toRadians(cameraFov) : cameraFov;
            double[] basis = new double[]{cam.x, cam.y, cam.z, (float)Math.tan(fovRadians / 2.0), (float)viewWidth / viewHeight, viewWidth, viewHeight};
            WorldRender.View view = new WorldRender.View(forward, right, up, basis, camera.getViewRotationProjectionMatrix(new Matrix4f()));
            cachedView = view;
            cachedCamX = cam.x;
            cachedCamY = cam.y;
            cachedCamZ = cam.z;
            cachedYaw = camera.yRot();
            cachedPitch = camera.xRot();
            cachedFov = cameraFov;
            cachedWidth = viewWidth;
            cachedHeight = viewHeight;
            return view;
         }
      } else {
         return null;
      }
   }

   public static float[] project(WorldRender.View view, double x, double y, double z) {
      float[] out = new float[3];
      projectInto(view, x, y, z, out);
      return out;
   }

   private static void keepLive() {
      if (!FrameProfiler.enabled()) {
         SkijaRenderer.keepLive("world");
      } else {
         String handler = EventBus.dispatching();
         SkijaRenderer.keepLive(handler == null ? "world" : "world/" + handler);
      }
   }

   public static void projectInto(WorldRender.View view, double x, double y, double z, float[] out) {
      if (!OverlayPass.submitting()) {
         keepLive();
      }

      float[] clip = (float[])CLIP_POINT.get();
      clipInto(view, x, y, z, clip, 0);
      toScreen(view, clip[0], clip[1], clip[2], out, 0);
   }

   static void clipInto(WorldRender.View view, double x, double y, double z, float[] out, int at) {
      double[] basis = view.basis();
      double relX = x - basis[0];
      double relY = y - basis[1];
      double relZ = z - basis[2];
      if (view.viewProj() != null) {
         Matrix4f m = view.viewProj();
         float rx = (float)relX;
         float ry = (float)relY;
         float rz = (float)relZ;
         out[at] = m.m00() * rx + m.m10() * ry + m.m20() * rz + m.m30();
         out[at + 1] = m.m01() * rx + m.m11() * ry + m.m21() * rz + m.m31();
         out[at + 2] = m.m03() * rx + m.m13() * ry + m.m23() * rz + m.m33();
      } else {
         double[] forward = view.forward();
         double[] right = view.right();
         double[] up = view.up();
         double depth = relX * forward[0] + relY * forward[1] + relZ * forward[2];
         double horizontal = relX * right[0] + relY * right[1] + relZ * right[2];
         double vertical = relX * up[0] + relY * up[1] + relZ * up[2];
         out[at] = (float)(horizontal / (basis[3] * basis[4]));
         out[at + 1] = (float)(vertical / basis[3]);
         out[at + 2] = (float)depth;
      }
   }

   private static void toScreen(WorldRender.View view, float px, float py, float w, float[] out, int at) {
      if (w <= 0.05F) {
         out[at] = 0.0F;
         out[at + 1] = 0.0F;
         out[at + 2] = 0.0F;
      } else {
         double[] basis = view.basis();
         out[at] = (float)((px / w * 0.5 + 0.5) * basis[5]);
         out[at + 1] = (float)((0.5 - py / w * 0.5) * basis[6]);
         out[at + 2] = 1.0F;
      }
   }

   public static int projectCorners(WorldRender.View view, AABB box, float[][] out) {
      if (!OverlayPass.submitting()) {
         keepLive();
      }

      clipCorner(view, box.minX, box.minY, box.minZ, out[0]);
      clipCorner(view, box.maxX, box.minY, box.minZ, out[1]);
      clipCorner(view, box.maxX, box.minY, box.maxZ, out[2]);
      clipCorner(view, box.minX, box.minY, box.maxZ, out[3]);
      clipCorner(view, box.minX, box.maxY, box.minZ, out[4]);
      clipCorner(view, box.maxX, box.maxY, box.minZ, out[5]);
      clipCorner(view, box.maxX, box.maxY, box.maxZ, out[6]);
      clipCorner(view, box.minX, box.maxY, box.maxZ, out[7]);
      int front = 0;

      for (int i = 0; i < 8; i++) {
         if (out[i][2] == 1.0F) {
            front++;
         }
      }

      return front;
   }

   private static void clipCorner(WorldRender.View view, double x, double y, double z, float[] corner) {
      clipInto(view, x, y, z, corner, 3);
      toScreen(view, corner[3], corner[4], corner[5], corner, 0);
   }

   public static float[][] cornerScratch() {
      return (float[][])CORNER_SCRATCH.get();
   }

   public static float[] pointScratch() {
      return (float[])POINT_SCRATCH.get();
   }

   public static boolean inView(WorldRender.View view, double x, double y, double z, double radius) {
      Matrix4f matrix = view.viewProj();
      if (matrix != null && !SecondaryCameraPass.renderingSecondary()) {
         FrustumIntersection frustum = FRUSTUM;
         if (frustumView != view) {
            frustum.set(matrix);
            frustumView = view;
         }

         double[] basis = view.basis();
         return frustum.testSphere((float)(x - basis[0]), (float)(y - basis[1]), (float)(z - basis[2]), (float)radius);
      } else {
         return true;
      }
   }

   public static boolean inView(WorldRender.View view, Vec3 a, Vec3 b, double margin) {
      Matrix4f matrix = view.viewProj();
      if (matrix != null && !SecondaryCameraPass.renderingSecondary()) {
         FrustumIntersection frustum = FRUSTUM;
         if (frustumView != view) {
            frustum.set(matrix);
            frustumView = view;
         }

         double[] basis = view.basis();
         return frustum.testAab(
            (float)(Math.min(a.x, b.x) - margin - basis[0]),
            (float)(Math.min(a.y, b.y) - margin - basis[1]),
            (float)(Math.min(a.z, b.z) - margin - basis[2]),
            (float)(Math.max(a.x, b.x) + margin - basis[0]),
            (float)(Math.max(a.y, b.y) + margin - basis[1]),
            (float)(Math.max(a.z, b.z) + margin - basis[2])
         );
      } else {
         return true;
      }
   }

   public static boolean inView(WorldRender.View view, AABB box, double margin) {
      Matrix4f matrix = view.viewProj();
      if (matrix != null && !SecondaryCameraPass.renderingSecondary()) {
         FrustumIntersection frustum = FRUSTUM;
         if (frustumView != view) {
            frustum.set(matrix);
            frustumView = view;
         }

         double[] basis = view.basis();
         return frustum.testAab(
            (float)(box.minX - margin - basis[0]),
            (float)(box.minY - margin - basis[1]),
            (float)(box.minZ - margin - basis[2]),
            (float)(box.maxX + margin - basis[0]),
            (float)(box.maxY + margin - basis[1]),
            (float)(box.maxZ + margin - basis[2])
         );
      } else {
         return true;
      }
   }

   public static WorldRender.Bounds box(WorldRender.View view, AABB box, int argb, float thickness, float fillAlpha) {
      return box(view, box, argb, thickness, fillAlpha, 1.0F);
   }

   public static WorldRender.Bounds box(WorldRender.View view, AABB box, int argb, float thickness, float fillAlpha, float edgeFraction) {
      return box(view, box, argb, thickness, fillAlpha, edgeFraction, true, 0.5F);
   }

   public static WorldRender.Bounds boxKeepFill(WorldRender.View view, AABB box, int argb, float thickness, float fillAlpha) {
      return boxKeepFill(view, box, argb, thickness, fillAlpha, 0.5F);
   }

   public static WorldRender.Bounds boxKeepFill(WorldRender.View view, AABB box, int argb, float thickness, float fillAlpha, float faceNear) {
      double[] basis = view.basis();
      boolean inside = box.contains(basis[0], basis[1], basis[2]);
      return box(view, box, argb, thickness, inside ? 0.0F : fillAlpha, 1.0F, false, faceNear);
   }

   private static WorldRender.Bounds box(
      WorldRender.View view, AABB box, int argb, float thickness, float fillAlpha, float edgeFraction, boolean fadeByCoverage, float faceNear
   ) {
      float[][] points = cornerScratch();
      int front = projectCorners(view, box, points);
      if (front == 0) {
         return null;
      } else {
         int[] codes = (int[])CORNER_CODES.get();

         for (int i = 0; i < 8; i++) {
            float[] p = points[i];
            int guard = guardCode(p[3], p[4], p[5]);
            int near = guard | (planeDistance(0, p[3], p[4], p[5], 0.05F) < 0.0F ? 1 : 0);
            int face = guard | (planeDistance(0, p[3], p[4], p[5], faceNear) < 0.0F ? 1 : 0);
            codes[i] = near | face << 8;
         }

         WorldRender.Bounds bounds = clippedBounds(view, points);
         if (front == 8 && offScreen(view, points, thickness)) {
            return bounds;
         } else {
            if (fillAlpha > 0.0F) {
               boxFaces(view, points, codes, argb, fillAlpha, fadeByCoverage, faceNear);
            }

            if (thickness > 0.0F) {
               boxEdges(view, points, codes, argb, thickness, edgeFraction);
            }

            return bounds;
         }
      }
   }

   public static WorldRender.Bounds clippedBounds(WorldRender.View view, float[][] points) {
      float[] ends = (float[])SEGMENT_SCRATCH.get();
      float minX = Float.MAX_VALUE;
      float minY = Float.MAX_VALUE;
      float maxX = -Float.MAX_VALUE;
      float maxY = -Float.MAX_VALUE;
      float sumX = 0.0F;
      int counted = 0;

      for (int[] edge : EDGES) {
         float[] p = points[edge[0]];
         float[] q = points[edge[1]];
         if (clipSegment(view, p[3], p[4], p[5], q[3], q[4], q[5], 0.05F, ends)) {
            for (int k = 0; k < 4; k += 2) {
               minX = Math.min(minX, ends[k]);
               maxX = Math.max(maxX, ends[k]);
               minY = Math.min(minY, ends[k + 1]);
               maxY = Math.max(maxY, ends[k + 1]);
               sumX += ends[k];
               counted++;
            }
         }
      }

      return counted == 0 ? null : new WorldRender.Bounds(minX, minY, maxX, maxY, sumX / counted);
   }

   private static int guardCode(float px, float py, float w) {
      int code = 0;

      for (int plane = 1; plane < 5; plane++) {
         if (planeDistance(plane, px, py, w, 0.0F) < 0.0F) {
            code |= 1 << plane;
         }
      }

      return code;
   }

   private static boolean offScreen(WorldRender.View view, float[][] points, float thickness) {
      double[] basis = view.basis();
      float margin = Math.max(0.0F, thickness) * 0.5F + 3.0F;
      float minX = Float.MAX_VALUE;
      float minY = Float.MAX_VALUE;
      float maxX = -Float.MAX_VALUE;
      float maxY = -Float.MAX_VALUE;

      for (int i = 0; i < 8; i++) {
         minX = Math.min(minX, points[i][0]);
         maxX = Math.max(maxX, points[i][0]);
         minY = Math.min(minY, points[i][1]);
         maxY = Math.max(maxY, points[i][1]);
      }

      return maxX < -margin || maxY < -margin || minX > (float)basis[5] + margin || minY > (float)basis[6] + margin;
   }

   private static void boxFaces(WorldRender.View view, float[][] points, int[] codes, int argb, float fillAlpha, boolean fadeByCoverage, float faceNear) {
      float[][] quads = (float[][])QUADS_SCRATCH.get();
      float[][] polys = (float[][])POLYS_SCRATCH.get();
      int[] counts = (int[])POLY_COUNTS.get();
      int faces = 0;
      int clipped = 0;
      float extMinX = Float.MAX_VALUE;
      float extMinY = Float.MAX_VALUE;
      float extMaxX = -Float.MAX_VALUE;
      float extMaxY = -Float.MAX_VALUE;

      for (int[] face : FACES) {
         int any = 0;
         int all = -1;

         for (int corner = 0; corner < 4; corner++) {
            int code = codes[face[corner]] >> 8;
            any |= code;
            all &= code;
         }

         if (all == 0) {
            if (any == 0) {
               float[] quad = quads[faces++];

               for (int corner = 0; corner < 4; corner++) {
                  float x = points[face[corner]][0];
                  float y = points[face[corner]][1];
                  quad[corner * 2] = x;
                  quad[corner * 2 + 1] = y;
                  extMinX = Math.min(extMinX, x);
                  extMaxX = Math.max(extMaxX, x);
                  extMinY = Math.min(extMinY, y);
                  extMaxY = Math.max(extMaxY, y);
               }
            } else {
               float[] poly = (float[])POLY_IN.get();

               for (int corner = 0; corner < 4; corner++) {
                  float[] p = points[face[corner]];
                  poly[corner * 3] = p[3];
                  poly[corner * 3 + 1] = p[4];
                  poly[corner * 3 + 2] = p[5];
               }

               float[] out = polys[clipped];
               int count = clipPolygon(view, poly, 4, faceNear, out);
               if (count >= 3) {
                  counts[clipped++] = count;

                  for (int i = 0; i < count; i++) {
                     extMinX = Math.min(extMinX, out[i * 2]);
                     extMaxX = Math.max(extMaxX, out[i * 2]);
                     extMinY = Math.min(extMinY, out[i * 2 + 1]);
                     extMaxY = Math.max(extMaxY, out[i * 2 + 1]);
                  }
               }
            }
         }
      }

      float fill = faces + clipped == 0 ? 0.0F : (fadeByCoverage ? fillAlpha * coverageFade(view, extMinX, extMinY, extMaxX, extMaxY) : fillAlpha);
      if (fill > 0.0F) {
         int faceColor = fade(argb, fill);

         for (int i = 0; i < clipped; i++) {
            fillPolygon(polys[i], counts[i], faceColor);
         }

         fill(quads, faces, faceColor);
      }
   }

   private static void boxEdges(WorldRender.View view, float[][] points, int[] codes, int argb, float thickness, float edgeFraction) {
      int edgeColor = fade(argb, 0.95F);
      float keep = Math.min(0.5F, Math.max(0.0F, edgeFraction));
      float[] segments = (float[])EDGE_SCRATCH.get();
      float[] ends = (float[])SEGMENT_SCRATCH.get();
      int count = 0;

      for (int[] edge : EDGES) {
         float[] p = points[edge[0]];
         float[] q = points[edge[1]];
         float ax;
         float ay;
         float bx;
         float by;
         if ((codes[edge[0]] & 0xFF) == 0 && (codes[edge[1]] & 0xFF) == 0 && p[2] == 1.0F && q[2] == 1.0F) {
            ax = p[0];
            ay = p[1];
            bx = q[0];
            by = q[1];
         } else {
            if (!clipSegment(view, p[3], p[4], p[5], q[3], q[4], q[5], 0.05F, ends)) {
               continue;
            }

            ax = ends[0];
            ay = ends[1];
            bx = ends[2];
            by = ends[3];
         }

         if (edgeFraction >= 1.0F) {
            count = segment(segments, count, ax, ay, bx, by);
         } else {
            count = segment(segments, count, ax, ay, ax + (bx - ax) * keep, ay + (by - ay) * keep);
            count = segment(segments, count, bx, by, bx + (ax - bx) * keep, by + (ay - by) * keep);
         }
      }

      stroke(segments, count, thickness, edgeColor);
   }

   private static float planeDistance(int plane, float px, float py, float w, float near) {
      return switch (plane) {
         case 0 -> w - near;
         case 1 -> 2.0F * w - px;
         case 2 -> 2.0F * w + px;
         case 3 -> 2.0F * w - py;
         default -> 2.0F * w + py;
      };
   }

   private static int outcode(float px, float py, float w, float near) {
      int code = 0;

      for (int plane = 0; plane < 5; plane++) {
         if (planeDistance(plane, px, py, w, near) < 0.0F) {
            code |= 1 << plane;
         }
      }

      return code;
   }

   static int clipPolygon(WorldRender.View view, float[] in, int count, float near, float[] out) {
      float[][] buffers = (float[][])CLIP_BUFFERS.get();
      float[] current = in;
      int n = count;

      for (int plane = 0; plane < 5 && n > 0; plane++) {
         float[] next = buffers[plane & 1];
         int m = 0;

         for (int i = 0; i < n; i++) {
            int j = i + 1 == n ? 0 : i + 1;
            float ax = current[i * 3];
            float ay = current[i * 3 + 1];
            float aw = current[i * 3 + 2];
            float bx = current[j * 3];
            float by = current[j * 3 + 1];
            float bw = current[j * 3 + 2];
            float da = planeDistance(plane, ax, ay, aw, near);
            float db = planeDistance(plane, bx, by, bw, near);
            if (da >= 0.0F) {
               next[m * 3] = ax;
               next[m * 3 + 1] = ay;
               next[m * 3 + 2] = aw;
               m++;
            }

            if (da >= 0.0F != db >= 0.0F) {
               float t = da / (da - db);
               next[m * 3] = ax + (bx - ax) * t;
               next[m * 3 + 1] = ay + (by - ay) * t;
               next[m * 3 + 2] = aw + (bw - aw) * t;
               m++;
            }
         }

         current = next;
         n = m;
      }

      if (n < 3) {
         return 0;
      } else {
         double[] basis = view.basis();

         for (int i = 0; i < n; i++) {
            float w = current[i * 3 + 2];
            out[i * 2] = (float)((current[i * 3] / w * 0.5 + 0.5) * basis[5]);
            out[i * 2 + 1] = (float)((0.5 - current[i * 3 + 1] / w * 0.5) * basis[6]);
         }

         return n;
      }
   }

   static boolean clipSegment(WorldRender.View view, float ax, float ay, float aw, float bx, float by, float bw, float near, float[] out) {
      float t0 = 0.0F;
      float t1 = 1.0F;

      for (int plane = 0; plane < 5; plane++) {
         float da = planeDistance(plane, ax, ay, aw, near);
         float db = planeDistance(plane, bx, by, bw, near);
         if (da < 0.0F && db < 0.0F) {
            return false;
         }

         if (da < 0.0F) {
            t0 = Math.max(t0, da / (da - db));
         } else if (db < 0.0F) {
            t1 = Math.min(t1, da / (da - db));
         }

         if (t0 > t1) {
            return false;
         }
      }

      float sx = ax + (bx - ax) * t0;
      float sy = ay + (by - ay) * t0;
      float sw = aw + (bw - aw) * t0;
      float ex = ax + (bx - ax) * t1;
      float ey = ay + (by - ay) * t1;
      float ew = aw + (bw - aw) * t1;
      double[] basis = view.basis();
      out[0] = (float)((sx / sw * 0.5 + 0.5) * basis[5]);
      out[1] = (float)((0.5 - sy / sw * 0.5) * basis[6]);
      out[2] = (float)((ex / ew * 0.5 + 0.5) * basis[5]);
      out[3] = (float)((0.5 - ey / ew * 0.5) * basis[6]);
      return true;
   }

   public static float coverageFade(WorldRender.View view, float[][] points) {
      float minX = Float.MAX_VALUE;
      float minY = Float.MAX_VALUE;
      float maxX = -Float.MAX_VALUE;
      float maxY = -Float.MAX_VALUE;
      int front = 0;

      for (float[] corner : points) {
         if (corner[2] == 1.0F) {
            front++;
            minX = Math.min(minX, corner[0]);
            maxX = Math.max(maxX, corner[0]);
            minY = Math.min(minY, corner[1]);
            maxY = Math.max(maxY, corner[1]);
         }
      }

      return front == 0 ? 0.0F : coverageFade(view, minX, minY, maxX, maxY);
   }

   static float coverageFade(WorldRender.View view, float minX, float minY, float maxX, float maxY) {
      double[] basis = view.basis();
      float width = (float)basis[5];
      float height = (float)basis[6];
      float x0 = Math.max(0.0F, minX);
      float x1 = Math.min(width, maxX);
      float y0 = Math.max(0.0F, minY);
      float y1 = Math.min(height, maxY);
      return !(x1 <= x0) && !(y1 <= y0) ? coverageFade(Math.max((x1 - x0) / width, (y1 - y0) / height)) : 1.0F;
   }

   static float coverageFade(float coverage) {
      return Math.max(0.0F, Math.min(1.0F, (0.6F - coverage) / 0.25000003F));
   }

   private static void fill(float[][] quads, int count, int argb) {
      if (count > 0) {
         if (!OverlayPass.submitting()) {
            if (SkijaRenderer.isDrawing()) {
               SkijaRenderer.polygonsEach(quads, count, argb);
            }
         } else {
            for (int i = 0; i < count; i++) {
               OverlayPass.quad(quads[i], 0, argb);
            }
         }
      }
   }

   private static void fillPolygon(float[] xy, int count, int argb) {
      if (count >= 3) {
         if (OverlayPass.submitting()) {
            OverlayPass.polygon(xy, count, argb);
         } else if (SkijaRenderer.isDrawing()) {
            SkijaRenderer.polygon(Arrays.copyOf(xy, count * 2), argb);
         }
      }
   }

   private static void stroke(float[] segments, int count, float thickness, int argb) {
      if (count > 0) {
         if (!OverlayPass.submitting()) {
            if (SkijaRenderer.isDrawing()) {
               SkijaRenderer.lines(segments, count, thickness, argb);
            }
         } else {
            for (int i = 0; i < count; i++) {
               int at = i * 4;
               OverlayPass.line(segments[at], segments[at + 1], segments[at + 2], segments[at + 3], thickness, argb);
            }
         }
      }
   }

   public static void strokeOne(float ax, float ay, float bx, float by, float thickness, int argb) {
      if (OverlayPass.submitting()) {
         OverlayPass.line(ax, ay, bx, by, thickness, argb);
      } else if (SkijaRenderer.isDrawing()) {
         SkijaRenderer.line(ax, ay, bx, by, thickness, argb);
      }
   }

   private static int segment(float[] segments, int count, float ax, float ay, float bx, float by) {
      int at = count * 4;
      segments[at] = ax;
      segments[at + 1] = ay;
      segments[at + 2] = bx;
      segments[at + 3] = by;
      return count + 1;
   }

   public static void blocks(WorldRender.View view, Collection<BlockPos> positions, int argb, float thickness, float fillAlpha) {
      blocks(view, positions, argb, thickness, fillAlpha, true);
   }

   public static void blocks(WorldRender.View view, Collection<BlockPos> positions, int argb, float thickness, float fillAlpha, boolean fadeByCoverage) {
      blocks(view, positions, argb, thickness, fillAlpha, fadeByCoverage, 0.5F);
   }

   public static void blocks(
      WorldRender.View view, Collection<BlockPos> positions, int argb, float thickness, float fillAlpha, boolean fadeByCoverage, float faceNear
   ) {
      if (!positions.isEmpty()) {
         if (!OverlayPass.submitting()) {
            keepLive();
         }

         float fill = 0.0F;
         if (fillAlpha > 0.0F) {
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            int maxZ = Integer.MIN_VALUE;

            for (BlockPos position : positions) {
               minX = Math.min(minX, position.getX());
               minY = Math.min(minY, position.getY());
               minZ = Math.min(minZ, position.getZ());
               maxX = Math.max(maxX, position.getX() + 1);
               maxY = Math.max(maxY, position.getY() + 1);
               maxZ = Math.max(maxZ, position.getZ() + 1);
            }

            float[][] corners = cornerScratch();
            projectCorners(view, new AABB(minX, minY, minZ, maxX, maxY, maxZ), corners);
            fill = fadeByCoverage ? fillAlpha * coverageFade(view, corners) : fillAlpha;
         }

         if (fill > 0.0F) {
            int faceColor = fade(argb, fill);
            List<Quad> faces = BlockOutline.faces(positions);
            float[][] quads = new float[faces.size()][];
            int count = 0;
            float[] poly = (float[])POLY_IN.get();

            for (Quad quad : faces) {
               clipInto(view, quad.a().x, quad.a().y, quad.a().z, poly, 0);
               clipInto(view, quad.b().x, quad.b().y, quad.b().z, poly, 3);
               clipInto(view, quad.c().x, quad.c().y, quad.c().z, poly, 6);
               clipInto(view, quad.d().x, quad.d().y, quad.d().z, poly, 9);
               int any = 0;
               int all = -1;

               for (int corner = 0; corner < 4; corner++) {
                  int code = outcode(poly[corner * 3], poly[corner * 3 + 1], poly[corner * 3 + 2], faceNear);
                  any |= code;
                  all &= code;
               }

               if (all == 0) {
                  if (any == 0) {
                     float[] flat = new float[8];
                     double[] basis = view.basis();

                     for (int corner = 0; corner < 4; corner++) {
                        float w = poly[corner * 3 + 2];
                        flat[corner * 2] = (float)((poly[corner * 3] / w * 0.5 + 0.5) * basis[5]);
                        flat[corner * 2 + 1] = (float)((0.5 - poly[corner * 3 + 1] / w * 0.5) * basis[6]);
                     }

                     quads[count++] = flat;
                  } else {
                     int corners = clipPolygon(view, poly, 4, faceNear, (float[])POLY_OUT.get());
                     if (corners >= 3) {
                        fillPolygon((float[])POLY_OUT.get(), corners, faceColor);
                     }
                  }
               }
            }

            fill(quads, count, faceColor);
         }

         if (thickness > 0.0F) {
            int edgeColor = fade(argb, 0.95F);
            List<Segment> outline = BlockOutline.outline(positions);
            float[] segments = new float[outline.size() * 4];
            int count = 0;
            float[] from = (float[])CLIP_POINT.get();
            float[] to = (float[])POLY_IN.get();
            float[] ends = (float[])SEGMENT_SCRATCH.get();

            for (Segment segment : outline) {
               clipInto(view, segment.from().x, segment.from().y, segment.from().z, from, 0);
               clipInto(view, segment.to().x, segment.to().y, segment.to().z, to, 0);
               if (clipSegment(view, from[0], from[1], from[2], to[0], to[1], to[2], 0.05F, ends)) {
                  count = segment(segments, count, ends[0], ends[1], ends[2], ends[3]);
               }
            }

            stroke(segments, count, thickness, edgeColor);
         }
      }
   }

   public static WorldRender.Bounds bounds(WorldRender.View view, AABB box) {
      return box(view, box, 0, 0.0F, 0.0F);
   }

   public static void dot(WorldRender.View view, Vec3 at, double worldRadius, int argb) {
      if (!OverlayPass.submitting()) {
         keepLive();
      }

      float[] clip = (float[])CLIP_POINT.get();
      clipInto(view, at.x, at.y, at.z, clip, 0);
      if (outcode(clip[0], clip[1], clip[2], 0.05F) == 0) {
         float[] center = pointScratch();
         toScreen(view, clip[0], clip[1], clip[2], center, 0);
         double[] right = view.right();
         float[] edgeClip = (float[])POLY_IN.get();
         clipInto(view, at.x + right[0] * worldRadius, at.y + right[1] * worldRadius, at.z + right[2] * worldRadius, edgeClip, 0);
         float radius;
         if (outcode(edgeClip[0], edgeClip[1], edgeClip[2], 0.05F) == 0) {
            float[] edge = (float[])POLY_OUT.get();
            toScreen(view, edgeClip[0], edgeClip[1], edgeClip[2], edge, 0);
            radius = Math.abs(edge[0] - center[0]);
         } else {
            double[] basis = view.basis();
            radius = (float)(worldRadius / (clip[2] * basis[3] * basis[4]) * basis[5] * 0.5);
         }

         if (OverlayPass.submitting()) {
            OverlayPass.dot(center[0], center[1], Math.max(0.6F, radius), argb);
         } else if (SkijaRenderer.isDrawing()) {
            SkijaRenderer.circle(center[0], center[1], Math.max(0.6F, radius), argb);
         }
      }
   }

   public static void line(WorldRender.View view, Vec3 from, Vec3 to, int argb, float thickness) {
      if (!OverlayPass.submitting()) {
         keepLive();
      }

      float[] a = (float[])CLIP_POINT.get();
      float[] b = (float[])POLY_IN.get();
      clipInto(view, from.x, from.y, from.z, a, 0);
      clipInto(view, to.x, to.y, to.z, b, 0);
      float[] ends = (float[])SEGMENT_SCRATCH.get();
      if (clipSegment(view, a[0], a[1], a[2], b[0], b[1], b[2], 0.05F, ends)) {
         strokeOne(ends[0], ends[1], ends[2], ends[3], thickness, argb);
      }
   }

   public static void camera(WorldRender.View view, Vec3 eye, Vec3 forward, int argb, float thickness) {
      Vec3[] shape = cameraShape(eye, forward);

      for (int corner = 0; corner < 4; corner++) {
         line(view, eye, shape[1 + corner], argb, thickness);
         line(view, shape[1 + corner], shape[1 + (corner + 1) % 4], argb, thickness);
      }

      polygon(view, new Vec3[]{shape[5], shape[6], shape[7]}, argb);
   }

   static Vec3[] cameraShape(Vec3 eye, Vec3 forward) {
      Vec3 axis = forward.normalize();
      Vec3 across = new Vec3(0.0, 1.0, 0.0).cross(axis);
      across = across.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : across.normalize();
      Vec3 up = axis.cross(across).normalize();
      Vec3 centre = eye.add(axis.scale(1.0));
      Vec3 halfWidth = across.scale(0.4);
      Vec3 halfHeight = up.scale(0.225);
      Vec3 triangleBase = centre.add(up.scale(0.25875));
      return new Vec3[]{
         eye,
         centre.subtract(halfWidth).subtract(halfHeight),
         centre.add(halfWidth).subtract(halfHeight),
         centre.add(halfWidth).add(halfHeight),
         centre.subtract(halfWidth).add(halfHeight),
         triangleBase.subtract(halfWidth.scale(0.5)),
         triangleBase.add(halfWidth.scale(0.5)),
         centre.add(up.scale(0.4275))
      };
   }

   public static void polygon(WorldRender.View view, Vec3[] corners, int argb) {
      float[] flat = new float[corners.length * 2];
      float[] point = pointScratch();

      for (int index = 0; index < corners.length; index++) {
         projectInto(view, corners[index].x, corners[index].y, corners[index].z, point);
         if (point[2] != 1.0F) {
            return;
         }

         flat[index * 2] = point[0];
         flat[index * 2 + 1] = point[1];
      }

      if (OverlayPass.submitting()) {
         OverlayPass.polygon(flat, corners.length, argb);
      } else if (SkijaRenderer.isDrawing()) {
         SkijaRenderer.polygon(flat, argb);
      }
   }

   public static void line(WorldRender.View view, Iterable<Vec3> points, int argb, float thickness) {
      Vec3 previous = null;

      for (Vec3 point : points) {
         if (previous != null) {
            line(view, previous, point, argb, thickness);
         }

         previous = point;
      }
   }

   public static void tracer(WorldRender.View view, Vec3 to, int argb, float thickness) {
      float[] from = crosshair(view);
      tracer(view, to, argb, thickness, from[0], from[1]);
   }

   public static void tracer(WorldRender.View view, Vec3 to, int argb, float thickness, float fromX, float fromY) {
      float[] point = project(view, to.x, to.y, to.z);
      if (point[2] == 1.0F) {
         strokeOne(fromX, fromY, point[0], point[1], thickness, argb);
      }
   }

   public static float[] crosshair(WorldRender.View view) {
      double[] basis = view.basis();
      return new float[]{(float)basis[5] / 2.0F, (float)basis[6] / 2.0F};
   }

   public static void label(WorldRender.View view, String text, Vec3 at, float size, int argb) {
      float[] point = project(view, at.x, at.y, at.z);
      if (point[2] == 1.0F) {
         label(text, point[0], point[1], size, argb);
      }
   }

   public static void label(String text, float centerX, float bottomY, float size, int argb) {
      if (SkijaRenderer.isDrawing() || OverlayPass.submitting()) {
         SkijaRenderer.text(text, centerX - SkijaRenderer.textWidth(text, size) / 2.0F, bottomY - size, size, argb);
      }
   }

   public static boolean lineOfSight(AABB box) {
      double centerX = (box.minX + box.maxX) / 2.0;
      double centerY = (box.minY + box.maxY) / 2.0;
      double centerZ = (box.minZ + box.maxZ) / 2.0;
      return lineOfSight(centerX, centerY, centerZ) || lineOfSight(centerX, box.maxY - 0.05, centerZ) || lineOfSight(centerX, box.minY + 0.05, centerZ);
   }

   public static boolean lineOfSight(int entityId, AABB box) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return lineOfSight(box);
      } else if (entityId == 0) {
         return lineOfSight(box);
      } else {
         int tick = self.tickCount;
         if (tick != sightTick) {
            sightTick = tick;
            Arrays.fill(sightKeys, 0);
         }

         int slot = entityId * -1640531527 >>> 24;

         for (int probe = 0; probe < 256; probe++) {
            int at = slot + probe & 0xFF;
            int key = sightKeys[at];
            if (key == entityId) {
               return sightValues[at];
            }

            if (key == 0) {
               boolean seen = lineOfSight(box);
               sightKeys[at] = entityId;
               sightValues[at] = seen;
               return seen;
            }
         }

         return lineOfSight(box);
      }
   }

   public static boolean lineOfSight(Vec3 point) {
      return lineOfSight(point.x, point.y, point.z);
   }

   public static boolean lineOfSight(double x, double y, double z) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null) {
         Vec3 eye = self.getEyePosition();
         Vec3 point = new Vec3(x, y, z);
         BlockHitResult hit = level.clip(new ClipContext(eye, point, Block.COLLIDER, Fluid.NONE, self));
         return hit.getType() == Type.MISS || eye.distanceToSqr(hit.getLocation()) + 1.0E-4 >= eye.distanceToSqr(point);
      } else {
         return false;
      }
   }

   public static int fade(int argb, float factor) {
      int alpha = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
      return argb & 16777215 | alpha << 24;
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
   public record Bounds(float minX, float minY, float maxX, float maxY, float centerX) {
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
   public record View(double[] forward, double[] right, double[] up, double[] basis, Matrix4f viewProj) {
      public View(double[] forward, double[] right, double[] up, double[] basis) {
         this(forward, right, up, basis, null);
      }
   }
}
