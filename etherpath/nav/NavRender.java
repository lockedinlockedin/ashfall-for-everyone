package com.notmeower.client.etherpath.nav;

import com.notmeower.client.commons.Theme;
import com.notmeower.client.etherpath.nav.NavPoint.Kind;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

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
public final class NavRender {
   private static final float NEAR = 0.05F;
   private static final double MAX_DISTANCE = 120.0;
   private static final Matrix4f MATRIX = new Matrix4f();
   private static final Vector4f VEC = new Vector4f();

   private NavRender() {
   }

   public static void render(float width, float height, Room room, List<PathStep> route) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         Camera camera = minecraft.gameRenderer.getMainCamera();
         Vec3 eye = camera.position();
         camera.getViewRotationProjectionMatrix(MATRIX);
         if (route != null) {
            drawRoute(eye, width, height, route);
         }

         for (NavPoint point : NavPoints.active(room)) {
            BlockPos at = point.world(room);
            if (at != null) {
               drawPoint(eye, width, height, at, point.label(), point.kind() == Kind.DOOR ? Theme.PURPLE_LIGHT : Theme.GREEN);
            }
         }
      }
   }

   private static void drawPoint(Vec3 eye, float width, float height, BlockPos at, String label, int colour) {
      Vec3 top = new Vec3(at.getX() + 0.5, at.getY() + 1.05, at.getZ() + 0.5);
      if (!(eye.distanceTo(top) > 120.0)) {
         float[] screen = project(top, eye, width, height);
         if (screen != null) {
            float radius = (float)Math.max(2.0, 26.0 / Math.max(2.0, eye.distanceTo(top)));
            SkijaRenderer.circle(screen[0], screen[1], radius, colour);
            SkijaRenderer.text(label, screen[0] + radius + 3.0F, screen[1] - 4.0F, 8.5F, Theme.TEXT);
         }
      }
   }

   private static void drawRoute(Vec3 eye, float width, float height, List<PathStep> route) {
      float[] previous = null;

      for (PathStep step : route) {
         Vec3 from = new Vec3(step.from().getX() + 0.5, step.from().getY() + 1.05, step.from().getZ() + 0.5);
         float[] here = project(from, eye, width, height);
         if (here != null && previous != null) {
            SkijaRenderer.line(previous[0], previous[1], here[0], here[1], 1.6F, step.action() == Action.BREAK ? Theme.RED : Theme.PURPLE_LIGHT);
         }

         if (here != null) {
            previous = here;
         }

         if (step.action() == Action.BREAK) {
            float[] block = project(step.at(), eye, width, height);
            if (block != null) {
               SkijaRenderer.circle(block[0], block[1], 2.5F, Theme.RED);
            }
         }
      }
   }

   private static float[] project(Vec3 point, Vec3 eye, float width, float height) {
      VEC.set((float)(point.x - eye.x), (float)(point.y - eye.y), (float)(point.z - eye.z), 1.0F);
      MATRIX.transform(VEC);
      if (VEC.w <= 0.05F) {
         return null;
      } else {
         float inverse = 1.0F / VEC.w;
         return new float[]{(VEC.x * inverse * 0.5F + 0.5F) * width, (0.5F - VEC.y * inverse * 0.5F) * height};
      }
   }
}
