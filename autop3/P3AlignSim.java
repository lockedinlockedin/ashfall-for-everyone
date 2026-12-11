package com.notmeower.client.autop3;

import com.notmeower.client.autop3.P3AlignSim.Body;
import com.notmeower.client.autop3.P3AlignSim.Evaluation;
import com.notmeower.client.autop3.P3AlignSim.Plan;
import com.notmeower.client.autop3.P3AlignSim.Press;
import com.notmeower.client.autop3.P3AlignSim.Shape;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;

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
final class P3AlignSim {
   static final float RADIANS = (float) (Math.PI / 180.0);
   static final double SIN_SCALE = 10430.378350470453;
   private static final double STEP = 9.587379924285257E-5;
   private static final double STOPPED = 9.0E-6;
   static final double PRECISE = 1.0E-5;
   static final P3AlignSim.Trig VANILLA = new P3AlignSim.Trig() {
      @Override
      public float sin(double radians) {
         return Mth.sin(radians);
      }

      @Override
      public float cos(double radians) {
         return Mth.cos(radians);
      }
   };
   private static final P3AlignSim.Trig VANILLA_FREE = new P3AlignSim.Trig() {
      @Override
      public float sin(double radians) {
         return 0.0F;
      }

      @Override
      public float cos(double radians) {
         return 1.0F;
      }
   };
   static final double TORN = 3.0E-5;
   private static final int BOX = 2;

   private P3AlignSim() {
   }

   static Body step(Body body, Press press, P3AlignSim.Trig trig) {
      double vx = body.vx();
      double vz = body.vz();
      if (vx * vx + vz * vz < 9.0E-6) {
         vx = 0.0;
         vz = 0.0;
      }

      if (press.move()) {
         float[] input = input(press.back(), press.diagonal(), body.crouched(), body.sneak());
         double ix = input[0];
         double iz = input[1];
         double lengthSqr = ix * ix + iz * iz;
         if (lengthSqr >= 1.0E-7) {
            if (lengthSqr > 1.0) {
               double length = Math.sqrt(ix * ix + iz * iz);
               ix /= length;
               iz /= length;
            }

            float friction = body.friction();
            float speed = body.speedNow() * (0.21600002F / (friction * friction * friction));
            ix *= speed;
            iz *= speed;
            float radians = press.yaw() * (float) (Math.PI / 180.0);
            float sin = trig.sin(radians);
            float cos = trig.cos(radians);
            vx += ix * cos - iz * sin;
            vz += iz * cos + ix * sin;
         }
      }

      double x = body.x();
      double z = body.z();
      if (vx * vx + vz * vz > 1.0E-7) {
         x += vx;
         z += vz;
      }

      vx *= body.speedFactor();
      vz *= body.speedFactor();
      float decay = body.friction() * 0.91F;
      vx *= decay;
      vz *= decay;
      return new Body(x, z, vx, vz, press.shift(), body.speedLater(), body.speedLater(), body.sneak(), body.friction(), body.speedFactor());
   }

   static float[] input(boolean back, boolean diagonal, boolean crouched, float sneak) {
      float left = diagonal ? -1.0F : 0.0F;
      float forward = back ? -1.0F : 1.0F;
      float dist = (float)Math.sqrt(left * left + forward * forward);
      float x = left / dist;
      float y = forward / dist;
      x *= 0.98F;
      y *= 0.98F;
      if (crouched) {
         x *= sneak;
         y *= sneak;
      }

      float length = (float)Math.sqrt(x * x + y * y);
      float inverse = 1.0F / length;
      float dx = x * inverse;
      float dy = y * inverse;
      float ax = Math.abs(dx);
      float ay = Math.abs(dy);
      float tan = ay > ax ? ax / ay : ay / ax;
      float toSquare = (float)Math.sqrt(1.0F + tan * tan);
      float modified = Math.min(length * toSquare, 1.0F);
      return new float[]{dx * modified, dy * modified};
   }

   static double[] coast(double x, double z, double vx, double vz, float friction, float speedFactor) {
      float decay = friction * 0.91F;

      int ticks;
      for (ticks = 0; vx * vx + vz * vz >= 9.0E-6 && ticks < 1000; ticks++) {
         x += vx;
         z += vz;
         vx *= speedFactor;
         vz *= speedFactor;
         vx *= decay;
         vz *= decay;
      }

      return new double[]{x, z, ticks};
   }

   static double[] coast(Body body) {
      return coast(body.x(), body.z(), body.vx(), body.vz(), body.friction(), body.speedFactor());
   }

   static int sinIndex(float yaw) {
      return (int)((long)(yaw * (float) (Math.PI / 180.0) * 10430.378350470453) & 65535L);
   }

   static float yawFor(int index, float near) {
      int wanted = index & 65535;
      double stepDegrees = 0.005493164F;
      double steps = near / stepDegrees;
      long up = Math.max(0L, Math.round((steps - wanted - 0.5) / 65536.0));
      double above = (wanted + 0.5 + 65536.0 * up) * stepDegrees;
      long down = Math.max(wanted == 0 ? 0L : 1L, Math.round((wanted - 0.5 - steps) / 65536.0));
      double below = (wanted - 0.5 - 65536.0 * down) * stepDegrees;
      float yaw = (float)(Math.abs(above - near) <= Math.abs(below - near) ? above : below);

      for (int i = 0; i < 64; i++) {
         int got = sinIndex(yaw);
         if (got == wanted) {
            return yaw;
         }

         int behind = (wanted - got + 32768 & 65535) - 32768;
         yaw = behind > 0 ? Math.nextUp(yaw) : Math.nextDown(yaw);
      }

      return yaw;
   }

   private static double reach(Body head, Shape shape, boolean crouched, float speed) {
      float[] input = input(shape.back, shape.diagonal, crouched, head.sneak());
      double length = Math.min(1.0, Math.hypot(input[0], input[1]));
      float friction = head.friction();
      double accel = length * (speed * (0.21600002F / (friction * friction * friction)));
      double decay = (double)head.speedFactor() * (friction * 0.91F);
      return accel / (1.0 - decay);
   }

   static double reach(Body body, boolean crouchedImpulses, boolean diagonal) {
      Body head = body;
      if (body.crouched() != crouchedImpulses) {
         head = step(body, new Press(false, false, false, crouchedImpulses, 0.0F), VANILLA_FREE);
      }

      Shape shape = crouchedImpulses ? (diagonal ? Shape.WD : Shape.W) : (diagonal ? Shape.SD : Shape.S);
      double first = lone(head, shape, head.speedNow());
      double second = lone(head, shape, head.speedLater());
      return first + second;
   }

   private static double lone(Body head, Shape shape, float speed) {
      Body still = new Body(0.0, 0.0, 0.0, 0.0, head.crouched(), speed, speed, head.sneak(), head.friction(), head.speedFactor());
      Body after = step(still, new Press(true, shape.back, shape.diagonal, false, 0.0F), VANILLA_FREE);
      double[] rest = coast(after);
      return Math.hypot(rest[0], rest[1]);
   }

   static Plan plan(Body body, double targetX, double targetZ, float wire, boolean sneak, P3AlignSim.Trig trig) {
      Plan none = assemble(body, List.of(), targetX, targetZ, "none", trig);
      if (none.error() <= 1.0E-5) {
         return none;
      } else {
         Plan two;
         List<Press> lead;
         if (sneak) {
            lead = body.crouched() ? List.of() : List.of(new Press(false, false, false, true, 0.0F));
            two = pair(body, lead, true, targetX, targetZ, wire, trig);
         } else {
            if (body.crouched()) {
               Plan quick = pair(body, List.of(), false, targetX, targetZ, wire, trig);
               if (quick != null && quick.error() <= 1.0E-5) {
                  return quick;
               }

               return nearer(nearer(quick, pair(body, List.of(new Press(false, false, false, false, 0.0F)), false, targetX, targetZ, wire, trig)), none);
            }

            lead = List.of();
            two = nearer(pair(body, lead, false, targetX, targetZ, wire, trig), pair(body, lead, true, targetX, targetZ, wire, trig));
         }

         if (two.error() <= 1.0E-5) {
            return two;
         } else if (two.presses().size() >= 3 && two.error() <= 3.0E-5) {
            return two;
         } else {
            Plan three = triple(body, lead, sneak, targetX, targetZ, wire, trig);
            return nearer(nearer(two, three), none);
         }
      }
   }

   private static Plan triple(Body body, List<Press> lead, boolean sneak, double targetX, double targetZ, float wire, P3AlignSim.Trig trig) {
      Body head = body;

      for (Press press : lead) {
         head = step(head, press, trig);
      }

      double[] rest = coast(head);
      double base = Math.atan2(targetZ - rest[1], targetX - rest[0]);
      boolean[] shifts = sneak ? new boolean[]{true} : new boolean[]{false, true};
      Plan best = null;

      for (boolean shift : shifts) {
         for (Shape shape : Shape.forGear(head.crouched())) {
            for (int i = 0; i < 12; i++) {
               long index = Math.round((base + i * Math.PI / 6.0 - shape.offset) / 9.587379924285257E-5);
               float yaw = yawFor((int)index, wire);
               List<Press> first = new ArrayList(lead);
               first.add(new Press(true, shape.back, shape.diagonal, shift, yaw));
               best = nearer(best, pair(body, first, shift, targetX, targetZ, yaw, trig));
            }
         }
      }

      return best;
   }

   static Plan planOne(Body body, double targetX, double targetZ, float wire, P3AlignSim.Trig trig) {
      double[] rest = coast(body);
      double heading = Math.atan2(targetZ - rest[1], targetX - rest[0]);
      Plan best = null;

      for (Shape shape : Shape.forGear(body.crouched())) {
         long centre = Math.round((heading - shape.offset) / 9.587379924285257E-5);

         for (int d = -3; d <= 3; d++) {
            float yaw = yawFor((int)(centre + d), wire);
            List<Press> presses = List.of(new Press(true, shape.back, shape.diagonal, false, yaw));
            best = nearer(best, assemble(body, presses, targetX, targetZ, shape.keys(), trig));
         }
      }

      return best;
   }

   private static Plan pair(Body body, List<Press> lead, boolean shift, double targetX, double targetZ, float wire, P3AlignSim.Trig trig) {
      Body head = body;

      for (Press press : lead) {
         head = step(head, press, trig);
      }

      Plan best = null;

      for (Shape first : Shape.forGear(head.crouched())) {
         for (Shape second : Shape.forGear(shift)) {
            for (int mirror = -1; mirror <= 1; mirror += 2) {
               best = nearer(best, solve(body, lead, head, first, shift, second, mirror, targetX, targetZ, wire, trig));
            }
         }
      }

      return best;
   }

   private static Plan solve(
      Body body,
      List<Press> lead,
      Body head,
      Shape first,
      boolean shift,
      Shape second,
      int mirror,
      double targetX,
      double targetZ,
      float wire,
      P3AlignSim.Trig trig
   ) {
      double reachFirst = reach(head, first, head.crouched(), head.speedNow());
      double reachSecond = reach(head, second, shift, head.speedLater());
      double[] rest = coast(head);
      double ex = targetX - rest[0];
      double ez = targetZ - rest[1];
      double error = Math.hypot(ex, ez);
      double base = Math.atan2(ez, ex);
      double turnFirst;
      double turnSecond;
      if (error >= reachFirst + reachSecond) {
         turnFirst = 0.0;
         turnSecond = 0.0;
      } else if (error <= Math.abs(reachFirst - reachSecond)) {
         turnFirst = reachFirst >= reachSecond ? 0.0 : Math.PI;
         turnSecond = reachFirst >= reachSecond ? Math.PI : 0.0;
      } else {
         turnFirst = Math.acos(clamp((error * error + reachFirst * reachFirst - reachSecond * reachSecond) / (2.0 * error * reachFirst)));
         turnSecond = Math.acos(clamp((error * error + reachSecond * reachSecond - reachFirst * reachFirst) / (2.0 * error * reachSecond)));
      }

      if (mirror < 0 && turnFirst == 0.0 && turnSecond == 0.0) {
         return null;
      } else {
         long a = Math.round((base + mirror * turnFirst - first.offset) / 9.587379924285257E-5);
         long b = Math.round((base - mirror * turnSecond - second.offset) / 9.587379924285257E-5);
         Evaluation best = null;

         for (int iteration = 0; iteration < 8; iteration++) {
            Evaluation at = evaluate(head, first, shift, second, a, b, targetX, targetZ, wire, trig);
            best = nearer(best, at);
            double rx = targetX - at.restX;
            double rz = targetZ - at.restZ;
            double angleFirst = a * 9.587379924285257E-5 + first.offset;
            double angleSecond = b * 9.587379924285257E-5 + second.offset;
            double j11 = -reachFirst * 9.587379924285257E-5 * Math.sin(angleFirst);
            double j21 = reachFirst * 9.587379924285257E-5 * Math.cos(angleFirst);
            double j12 = -reachSecond * 9.587379924285257E-5 * Math.sin(angleSecond);
            double j22 = reachSecond * 9.587379924285257E-5 * Math.cos(angleSecond);
            double det = j11 * j22 - j12 * j21;
            if (Math.abs(det) < 1.0E-30) {
               break;
            }

            double da = (rx * j22 - rz * j12) / det;
            double db = (j11 * rz - j21 * rx) / det;
            double longest = Math.max(Math.abs(da), Math.abs(db));
            if (longest > 512.0) {
               da = da * 512.0 / longest;
               db = db * 512.0 / longest;
            }

            long nextA = Math.round(a + da);
            long nextB = Math.round(b + db);
            if (nextA == a && nextB == b) {
               break;
            }

            a = nextA;
            b = nextB;
         }

         long centreA = best.a;
         long centreB = best.b;

         for (int dax = -2; dax <= 2; dax++) {
            for (int dbx = -2; dbx <= 2; dbx++) {
               if (dax != 0 || dbx != 0) {
                  best = nearer(best, evaluate(head, first, shift, second, centreA + dax, centreB + dbx, targetX, targetZ, wire, trig));
               }
            }
         }

         float yawFirst = yawFor((int)best.a, wire);
         float yawSecond = yawFor((int)best.b, yawFirst);
         List<Press> presses = new ArrayList(lead.size() + 2);
         presses.addAll(lead);
         presses.add(new Press(true, first.back, first.diagonal, shift, yawFirst));
         presses.add(new Press(true, second.back, second.diagonal, false, yawSecond));

         for (int i = presses.size() - 2; i >= 0; i--) {
            Press press = (Press)presses.get(i);
            if (!press.move()) {
               presses.set(i, new Press(false, false, false, press.shift(), ((Press)presses.get(i + 1)).yaw()));
            }
         }

         StringBuilder keys = new StringBuilder();

         for (Press press : lead) {
            if (press.move()) {
               keys.append(Shape.of(press).keys()).append(',');
            }
         }

         keys.append(first.keys()).append(',').append(second.keys());
         return assemble(body, presses, targetX, targetZ, keys.toString(), trig);
      }
   }

   private static Evaluation evaluate(
      Body head, Shape first, boolean shift, Shape second, long a, long b, double targetX, double targetZ, float wire, P3AlignSim.Trig trig
   ) {
      float yawFirst = yawFor((int)a, wire);
      float yawSecond = yawFor((int)b, yawFirst);
      Body after = step(head, new Press(true, first.back, first.diagonal, shift, yawFirst), trig);
      after = step(after, new Press(true, second.back, second.diagonal, false, yawSecond), trig);
      double[] rest = coast(after);
      return new Evaluation(a, b, rest[0], rest[1], Math.hypot(targetX - rest[0], targetZ - rest[1]), after.speed());
   }

   private static Evaluation nearer(Evaluation best, Evaluation candidate) {
      if (best == null) {
         return candidate;
      } else {
         return !(candidate.error < best.error) && (candidate.error != best.error || !(candidate.speedAfter < best.speedAfter)) ? best : candidate;
      }
   }

   static Plan assemble(Body body, List<Press> presses, double targetX, double targetZ, String shape, P3AlignSim.Trig trig) {
      List<Body> heads = new ArrayList(presses.size() + 1);
      Body at = body;
      heads.add(body);

      for (Press press : presses) {
         at = step(at, press, trig);
         heads.add(at);
      }

      double[] rest = coast(at);
      return new Plan(List.copyOf(presses), List.copyOf(heads), rest[0], rest[1], Math.hypot(targetX - rest[0], targetZ - rest[1]), at.speed(), shape);
   }

   static Plan nearer(Plan best, Plan candidate) {
      if (candidate == null) {
         return best;
      } else if (best == null) {
         return candidate;
      } else {
         return !(candidate.error() < best.error()) && (candidate.error() != best.error() || !(candidate.speedAfter() < best.speedAfter())) ? best : candidate;
      }
   }

   private static double clamp(double cosine) {
      return Math.max(-1.0, Math.min(1.0, cosine));
   }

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
   interface Trig {
      float sin(double var1);

      float cos(double var1);
   }
}
