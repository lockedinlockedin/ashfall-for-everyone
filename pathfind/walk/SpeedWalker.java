package com.notmeower.client.pathfind.walk;

import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.pathfind.PathPlan;
import com.notmeower.client.pathfind.Pathfinder;
import com.notmeower.client.pathfind.PathPlan.Waypoint;
import com.notmeower.client.pathfind.render.PathDebug;
import com.notmeower.client.pathfind.search.AStar;
import com.notmeower.client.pathfind.search.Terrain;
import com.notmeower.client.pathfind.walk.PathWalker.Status;
import com.notmeower.client.pathfind.walk.SpeedMotion.Body;
import com.notmeower.client.pathfind.walk.SpeedMotion.Box;
import com.notmeower.client.pathfind.walk.SpeedMotion.Keys;
import com.notmeower.client.pathfind.walk.SpeedMotion.Step;
import com.notmeower.client.pathfind.walk.SpeedWalker.Ctx;
import com.notmeower.client.pathfind.walk.SpeedWalker.Decision;
import com.notmeower.client.pathfind.walk.SpeedWalker.Limit;
import com.notmeower.client.pathfind.walk.SpeedWalker.Projection;
import com.notmeower.client.pathfind.walk.SpeedWalker.Route;
import com.notmeower.client.pathfind.walk.SpeedWalker.Situation;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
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
public final class SpeedWalker extends Walker {
   public static final double MIN_SPEED = 0.3;
   static final double ARRIVE = 0.45;
   public static final double REST_TOLERANCE = 1.0;
   private static final double SETTLE_WITHIN = 3.0;
   private static final double STOPPED = 0.06;
   private static final int FORECAST_TICKS = 8;
   private static final int FALL_TICKS = 24;
   private static final double[] OFFSETS = new double[]{25.0, 50.0, 75.0};
   private static final double[] SCALES = new double[]{1.0, 0.6, 0.36, 0.22};
   private static final double CLEARANCE = 0.36;
   private static final double LOOKAHEAD_MIN = 1.5;
   private static final double LOOKAHEAD_MAX = 5.0;
   private static final double GAZE_AHEAD = 4.0;
   private static final double CORNER_HORIZON = 10.0;
   private static final double CORNER_FLOOR = 0.12;
   private static final int STUCK_TICKS = 20;
   private static final int PINNED_TICKS = 10;
   private static final int ROCK_TICKS = 8;
   private static final double ROCK_TRAVEL = 2.0;
   private static final Keys[] CHOICES = choices();
   private final PathPlan plan;
   private final Route route;
   private final boolean allowSprint;
   private final double within;
   private int segment = 1;
   private Input input = Input.EMPTY;
   private boolean idle;
   private double bestAlong = -1.0;
   private int sinceProgress;
   private double movedSinceProgress;
   private int pinned;
   private Vec3 lastPosition;
   private double offset;
   private Decision last;
   private Ctx decidedCtx;
   private Body decidedBody;
   private float decidedYaw;
   private int decidedSegment;
   private final boolean onTheRun;
   private static final int TURN_FIRST_TICKS = 6;
   private Keys heldKeys;
   private int keysHeld;
   private static final int KEY_HOLD = 3;
   private static final double KEY_HOLD_DEGREES = 95.0;
   private static final double KEY_HOLD_COS = Math.cos(Math.toRadians(95.0));
   private static final float TURN_FIRST_DEGREES = 50.0F;
   private int ticks;
   private boolean ticked;
   private static final double OFF_ROUTE_DROP = 1.2;
   private static final int OFF_ROUTE_TICKS = 3;
   private int offRoute;
   private boolean wasOnRoute;
   private static final int UNSTICK_AFTER = 2;
   private static final int UNSTICK_COOLDOWN = 10;
   private static final double UNSTICK_PROBE = 0.55;
   private int against;
   private double againstFromY;
   private int lastUnstick = -10;
   private Vec3 jumpedFrom;
   private static final double SPRINT_JUMP = 0.2;
   private static final double HOP_MARGIN = 0.2;
   private static final double FALL_ON_TURN = 45.0;
   private static final float AIR_TURN = 15.0F;
   private static final float AIR_EASE = 0.35F;
   private static final double STEEP = 1.5;
   private static final double DROP_ROOM_TURN = 30.0;

   public SpeedWalker(PathPlan plan, Terrain terrain, boolean allowSprint, double within) {
      this(plan, terrain, allowSprint, within, false);
   }

   public SpeedWalker(PathPlan plan, Terrain terrain, boolean allowSprint, double within, boolean onTheRun) {
      this.plan = plan;
      this.route = Route.of(plan, terrain);
      this.allowSprint = allowSprint;
      this.within = within;
      this.onTheRun = onTheRun;
   }

   public static double speedOf(LocalPlayer player) {
      double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
      return player.isSprinting() ? speed / 1.3 : speed;
   }

   public static boolean applies(LocalPlayer player, PathPlan plan, Terrain terrain) {
      if (!(speedOf(player) < 0.3) && plan.waypoints().size() >= 2) {
         for (Waypoint waypoint : plan.waypoints()) {
            if (waypoint.gapJump()) {
               return false;
            }

            BlockPos cell = BlockPos.containing(waypoint.pos());
            if (terrain.water(cell.getX(), cell.getY(), cell.getZ()) || terrain.climbable(cell.getX(), cell.getY(), cell.getZ())) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   @Override
   public Status tick(LocalPlayer player) {
      this.ticked = true;
      Ctx ctx = new Ctx(this.route, Pathfinder.terrainFor(player), mobsAround(player), speedOf(player), this.allowSprint, this.within);
      Body body = new Body(
         player.getX(), player.getY(), player.getZ(), player.getDeltaMovement().x, player.getDeltaMovement().y, player.getDeltaMovement().z, player.onGround()
      );
      Decision decision = decide(ctx, this.segment, body, player.getYRot(), this.offset);
      this.last = decision;
      this.segment = decision.segment();
      this.offset = decision.offset();
      Vec3 now = player.position();
      Keys keys = this.holdKeys(ctx, body, player.getYRot(), this.turnFirst(decision.keys(), body, player.getYRot(), decision.aimYaw()));
      boolean pressing = !keys.equals(Keys.NONE);
      double moved = this.lastPosition == null ? 0.0 : Math.hypot(now.x - this.lastPosition.x, now.z - this.lastPosition.z);
      if (decision.along() > this.bestAlong + 0.25) {
         this.bestAlong = decision.along();
         this.sinceProgress = 0;
         this.movedSinceProgress = 0.0;
         if (this.jumpedFrom != null && now.distanceToSqr(this.jumpedFrom) > 1.0) {
            this.jumpedFrom = null;
         }
      } else if (body.onGround()) {
         this.sinceProgress++;
         this.movedSinceProgress += moved;
      }

      boolean rocking = this.sinceProgress >= 8 && this.movedSinceProgress > 2.0 && decision.toGoal() > 3.0;
      this.pinned = this.lastPosition != null && now.distanceToSqr(this.lastPosition) < 1.0E-4 && pressing ? this.pinned + 1 : 0;
      this.lastPosition = now;
      if (decision.arrived()) {
         this.input = Input.EMPTY;
         this.idle = false;
         return Status.ARRIVED;
      } else {
         boolean jumpFailed = this.jumpedFrom != null && this.against >= 2 && this.ticks - this.lastUnstick > 2 && now.distanceToSqr(this.jumpedFrom) < 0.25;
         boolean under = body.onGround() && body.y() < this.lowestNear(this.segment) - 1.2;
         this.wasOnRoute = this.wasOnRoute | (body.onGround() && !under);
         this.offRoute = under && this.wasOnRoute ? this.offRoute + 1 : 0;
         boolean fellOff = this.offRoute >= 3;
         if (this.sinceProgress <= 20 && this.pinned <= 10 && !jumpFailed && !fellOff && !rocking) {
            this.ticks++;
            boolean unstick = this.unstickJump(player, body, decision.aimYaw(), pressing, ctx.terrain());
            this.input = keysOf(keys, unstick || pressing && decision.jump());
            this.idle = !pressing;
            this.decidedCtx = ctx;
            this.decidedBody = body;
            this.decidedYaw = player.getYRot();
            this.decidedSegment = this.segment;
            if (!Autopilot.lookFree()) {
               PathAim.ceiling(1.0F);
               PathAim.aim(decision.aimYaw(), decision.aimPitch());
            }

            return Status.RUNNING;
         } else {
            PathDebug.event(
               String.format(
                  Locale.ROOT,
                  "speed walker stuck: %s, %.2f along of %.2f, %.2f from the goal",
                  jumpFailed
                     ? "a lip it jumped and could not get up"
                     : (fellOff ? "off the route, below it" : (rocking ? "rocking in place" : (this.pinned > 10 ? "pinned" : "no progress"))),
                  decision.along(),
                  this.route.length(),
                  decision.toGoal()
               )
            );
            this.input = Input.EMPTY;
            this.idle = false;
            return Status.STUCK;
         }
      }
   }

   private Keys turnFirst(Keys keys, Body body, float yaw, float aimYaw) {
      return !this.onTheRun
            && !Autopilot.lookFree()
            && this.ticks < 6
            && !keys.equals(Keys.NONE)
            && body.speed() < 0.06
            && Math.abs(Mth.wrapDegrees(aimYaw - yaw)) > 50.0F
         ? Keys.NONE
         : keys;
   }

   private Keys holdKeys(Ctx ctx, Body body, float yaw, Keys keys) {
      if (Autopilot.lookFree()
         && this.heldKeys != null
         && !keys.equals(this.heldKeys)
         && this.keysHeld < 3
         && !keys.equals(Keys.NONE)
         && !this.heldKeys.equals(Keys.NONE)) {
         double[] want = SpeedMotion.push(keys, yaw, ctx.speed(), body.onGround());
         double[] held = SpeedMotion.push(this.heldKeys, yaw, ctx.speed(), body.onGround());
         double lengths = Math.hypot(want[0], want[1]) * Math.hypot(held[0], held[1]);
         if (lengths > 1.0E-9
            && (want[0] * held[0] + want[1] * held[1]) / lengths >= KEY_HOLD_COS
            && !SpeedMotion.step(body, this.heldKeys, yaw, ctx.speed(), ctx.terrain(), ctx.boxes()).blocked()) {
            keys = this.heldKeys;
         }
      }

      this.keysHeld = keys.equals(this.heldKeys) ? this.keysHeld + 1 : 1;
      this.heldKeys = keys;
      return keys;
   }

   private static Input keysOf(Keys keys) {
      return keysOf(keys, false);
   }

   private static Input keysOf(Keys keys, boolean jump) {
      return new Input(keys.forward() > 0, keys.forward() < 0, keys.left() > 0, keys.left() < 0, jump, false, keys.sprinting());
   }

   private boolean unstickJump(LocalPlayer player, Body body, float yaw, boolean pressing, Terrain terrain) {
      if (pressing && body.onGround() && player.horizontalCollision) {
         if (++this.against == 1) {
            this.againstFromY = body.y();
         }

         if (body.y() > this.againstFromY + 0.1) {
            this.against = 1;
            this.againstFromY = body.y();
            return false;
         } else if (this.against >= 2 && this.ticks - this.lastUnstick >= 10) {
            double rad = Math.toRadians(yaw);
            double px = body.x() - Math.sin(rad) * 0.55;
            double pz = body.z() + Math.cos(rad) * 0.55;
            double lip = terrain.surfaceUnder(px, body.y() + AStar.jumpRise() + 0.05, pz);
            double rise = lip - body.y();
            if (!Double.isNaN(lip)
               && !(rise <= terrain.stepHeight() + 0.01)
               && !(rise > AStar.jumpRise())
               && terrain.bodyFits(px, lip, pz)
               && terrain.clear((int)Math.floor(body.x()), (int)Math.floor(body.y()) + 2, (int)Math.floor(body.z()))) {
               this.lastUnstick = this.ticks;
               this.jumpedFrom = new Vec3(body.x(), body.y(), body.z());
               PathDebug.event(String.format(Locale.ROOT, "speed walker jumps a %.2f lip it could not walk up", rise));
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         this.against = 0;
         return false;
      }
   }

   private double lowestNear(int seg) {
      int from = Math.max(0, seg - 2);
      int to = Math.min(this.route.y.length - 1, seg + 1);
      double low = Double.MAX_VALUE;

      for (int i = from; i <= to; i++) {
         low = Math.min(low, this.route.y[i]);
      }

      return low;
   }

   private static List<Box> mobsAround(LocalPlayer player) {
      List<Box> out = new ArrayList();
      AABB around = player.getBoundingBox().inflate(8.0, 3.0, 8.0);

      for (LivingEntity mob : player.level()
         .getEntitiesOfClass(
            LivingEntity.class, around, entity -> !(entity instanceof Player) && !(entity instanceof ArmorStand) && entity.isAlive() && entity.isPushable()
         )) {
         AABB box = mob.getBoundingBox();
         out.add(new Box(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
      }

      return out;
   }

   public static Decision decide(Ctx c, int segment, Body body, float yaw, double preferOffset) {
      Situation s = situation(c, segment, body, true);
      if (c.within() > 0.0 && s.lastLeg() && s.toGoal() <= c.within() && Math.abs(body.y() - s.goal().y) < 1.5) {
         double coast = body.onGround() ? 2.2026431718061676 : 0.0;
         double restX = body.x() + body.vx() * coast;
         double restZ = body.z() + body.vz() * coast;
         if (!body.onGround() || Math.hypot(restX - s.goal().x, restZ - s.goal().z) <= c.within() + 0.5) {
            return arrived(s, yaw, "arrived: near enough");
         }
      }

      if (s.lastLeg() && body.onGround() && body.speed() < 0.06 && Math.abs(body.y() - s.goal().y) < 1.5) {
         if (s.toGoal() < 0.45) {
            return arrived(s, yaw, "arrived");
         }

         if (s.toGoal() < 1.0 && Math.sqrt(nearestRest(c, body, yaw, s.goal())) > s.toGoal() - 0.1) {
            return arrived(s, yaw, "arrived: no tap lands nearer");
         }
      }

      boolean hop = hopDue(c, s.at().segment(), body);

      for (double scale : SCALES) {
         for (double side : sides(s.settle() ? 0.0 : preferOffset, s.settle())) {
            Keys keys = act(c, s, body, yaw, scale, side);
            if (forecast(c, s.at().segment(), body, yaw, keys, scale, side) == 0) {
               return decision(
                  s,
                  body,
                  yaw,
                  keys,
                  scale,
                  side,
                  (s.settle() ? "settling" : s.limit().why())
                     + (side != 0.0 ? String.format(Locale.ROOT, ", %+.0f degrees", side) : "")
                     + (scale < 1.0 ? String.format(Locale.ROOT, ", x%.2f", scale) : ""),
                  hop
               );
            }
         }
      }

      double slowest = SCALES[SCALES.length - 1];
      Keys best = Keys.NONE;
      int bestBad = Integer.MAX_VALUE;

      for (Keys keys : CHOICES) {
         if (!keys.sprint() || c.allowSprint()) {
            int bad = forecast(c, s.at().segment(), body, yaw, keys, slowest, 0.0);
            if (bad < bestBad) {
               bestBad = bad;
               best = keys;
            }
         }
      }

      return decision(s, body, yaw, best, slowest, 0.0, "nothing clear: least bad", hop);
   }

   static boolean hopDue(Ctx c, int segment, Body body) {
      Route route = c.route();
      if (body.onGround() && segment >= 1) {
         for (int k = segment; k < Math.min(route.n, segment + 2); k++) {
            if (route.hop[k]) {
               if (!(body.y() > route.y[k] - c.terrain().stepHeight()) && !(body.y() < route.y[k - 1] - 0.25) && !(route.y[k] - body.y() > AStar.jumpRise())) {
                  double edge = Math.hypot(route.x[k] - body.x(), route.z[k] - body.z()) - 0.5 - 0.3;
                  double next = body.speed() + c.push();
                  return edge - next < firstTwoMoves(next * 0.546, c.push()) + 0.2;
               }

               return false;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static double firstTwoMoves(double v, double push) {
      double first = v + push + 0.2;
      return first + first * 0.546 + 0.026;
   }

   private static Decision arrived(Situation s, float yaw, String why) {
      return new Decision(Keys.NONE, yaw, 0.0F, s.at().segment(), s.at().along(), s.toGoal(), 0.0, 0.0, why, true, false);
   }

   private static Decision decision(Situation s, Body body, float yaw, Keys keys, double scale, double side, String why, boolean jump) {
      Vec3 gaze = s.gaze();
      double flat = Math.max(4.0, Math.hypot(gaze.x - body.x(), gaze.z - body.z()));
      float pitch = (float)Mth.clamp(-Math.toDegrees(Math.atan2(gaze.y + 1.0 - (body.y() + 1.62), flat)), -15.0, 20.0);
      return new Decision(
         keys,
         aimYaw(s, body, yaw, side),
         pitch,
         s.at().segment(),
         s.at().along(),
         s.toGoal(),
         s.limit().speed() * scale,
         side,
         jump ? why + ", hop" : why,
         false,
         jump
      );
   }

   private static double[] sides(double prefer, boolean settle) {
      if (settle) {
         return new double[]{0.0};
      } else {
         double first = prefer < 0.0 ? -1.0 : 1.0;
         double[] out = new double[1 + OFFSETS.length * 2];
         int i = 1;

         for (double offset : OFFSETS) {
            out[i++] = first * offset;
         }

         for (double offset : OFFSETS) {
            out[i++] = -first * offset;
         }

         return out;
      }
   }

   private static Situation situation(Ctx c, int segment, Body body, boolean carefulCarrot) {
      Route route = c.route();
      Projection at = route.project(body.x(), body.y(), body.z(), segment);
      double toGoal = Math.hypot(route.x[route.n - 1] - body.x(), route.z[route.n - 1] - body.z());
      boolean lastLeg = at.segment() >= route.n - 1;
      Limit limit = limit(c, at, toGoal, lastLeg);
      Vec3 carrot = carrot(route, at, body, c.terrain(), lookahead(body), carefulCarrot);
      Vec3 landing = fallingTo(route, at.segment(), body);
      if (landing != null) {
         carrot = landing;
      }

      Vec3 goal = new Vec3(route.x[route.n - 1], route.y[route.n - 1], route.z[route.n - 1]);
      return new Situation(at, toGoal, lastLeg, lastLeg && toGoal < 3.0, limit, carrot, goal, route.pointAt(at.along() + 4.0));
   }

   private static Vec3 fallingTo(Route route, int segment, Body body) {
      if (body.onGround()) {
         return null;
      } else {
         int from = segment - 1;
         if (from >= 1 && route.y[from - 1] > route.y[from] + 1.5 && body.y() > route.y[from] + 1.5) {
            return new Vec3(route.x[from], route.y[from], route.z[from]);
         } else if (!(route.y[segment] < route.y[from] - 1.5) || !(body.y() > route.y[segment] + 1.5)) {
            return null;
         } else {
            return segment + 1 < route.n && pastAndOn(route, segment, body) ? null : new Vec3(route.x[segment], route.y[segment], route.z[segment]);
         }
      }
   }

   private static boolean pastAndOn(Route route, int at, Body body) {
      double lx = route.x[at + 1] - route.x[at];
      double lz = route.z[at + 1] - route.z[at];
      double length = Math.hypot(lx, lz);
      double speed = Math.hypot(body.vx(), body.vz());
      if (!(length < 1.0E-6) && !(speed < 0.001)) {
         double past = ((body.x() - route.x[at]) * lx + (body.z() - route.z[at]) * lz) / length;
         double cos = (body.vx() * lx + body.vz() * lz) / (length * speed);
         return past > 0.0 && cos >= Math.cos(Math.toRadians(45.0));
      } else {
         return false;
      }
   }

   private static Keys act(Ctx c, Situation s, Body body, float yaw, double scale, double side) {
      return s.settle()
         ? choose(c, body, yaw, s.carrot(), s.limit().speed() * scale, s.goal())
         : choose(c, body, yaw, turned(s.carrot(), body, side), s.limit().speed() * scale, null);
   }

   private static float aimYaw(Situation s, Body body, float yaw, double side) {
      if (s.lastLeg() && s.toGoal() < 0.6) {
         return yaw;
      } else {
         Vec3 toward = turned(s.carrot(), body, side);
         float wanted = (float)(Math.toDegrees(Math.atan2(toward.z - body.z(), toward.x - body.x())) - 90.0);
         float turn = Mth.wrapDegrees(wanted - yaw);
         if (!body.onGround()) {
            float uneven = 0.7F + 0.6F * unevenAt(body.x(), body.z());
            turn = Mth.clamp(turn * 0.35F * uneven, -15.0F * uneven, 15.0F * uneven);
         }

         return yaw + turn;
      }
   }

   private static float unevenAt(double x, double z) {
      double s = Math.sin(x * 12.9898 + z * 78.233) * 43758.5453;
      return (float)(s - Math.floor(s));
   }

   private static Vec3 turned(Vec3 point, Body body, double degrees) {
      if (degrees == 0.0) {
         return point;
      } else {
         double r = Math.toRadians(degrees);
         double dx = point.x - body.x();
         double dz = point.z - body.z();
         return new Vec3(body.x() + dx * Math.cos(r) - dz * Math.sin(r), point.y, body.z() + dx * Math.sin(r) + dz * Math.cos(r));
      }
   }

   private static double lookahead(Body body) {
      double travel = body.speed() / 0.546;
      return Mth.clamp(1.2 + 1.5 * travel, 1.5, 5.0);
   }

   private static Vec3 carrot(Route route, Projection at, Body body, Terrain terrain, double distance, boolean careful) {
      double step = careful ? 0.5 : distance / 2.0;

      for (double d = distance; d > 0.3; d -= step) {
         Vec3 point = route.pointAt(at.along() + d);
         if (lineClear(terrain, body.x(), body.y(), body.z(), point, point.y < body.y() - 1.2 && steepBetween(route, at.along(), at.along() + d))) {
            return point;
         }
      }

      int next = Math.min(route.n - 1, at.segment());
      return new Vec3(route.x[next], route.y[next], route.z[next]);
   }

   public static boolean lineClear(Terrain terrain, double x, double y, double z, Vec3 to) {
      return lineClear(terrain, x, y, z, to, false);
   }

   public static boolean lineClear(Terrain terrain, double x, double y, double z, Vec3 to, boolean descent) {
      return lineClear(terrain, x, y, z, to, descent, false);
   }

   public static boolean lineClear(Terrain terrain, double x, double y, double z, Vec3 to, boolean descent, boolean level) {
      double length = Math.hypot(to.x - x, to.z - z);
      int samples = Math.max(1, (int)Math.ceil(length / 0.25));
      double low = Math.min(y, to.y) - 1.2;
      double high = Math.max(y, to.y) + 1.2;
      double height = y;

      for (int i = 1; i <= samples; i++) {
         double t = (double)i / samples;
         double sx = x + (to.x - x) * t;
         double sz = z + (to.z - z) * t;
         double floor = SpeedMotion.floor(terrain, sx, height + 0.001, sz);

         for (double near = height - 3.0; descent && Double.isNaN(floor) && near > low - 3.0; near -= 3.0) {
            floor = SpeedMotion.floor(terrain, sx, near + 0.001, sz);
         }

         double up = SpeedMotion.stepUp(terrain, sx, height, sz, (int)Math.signum(to.x - x), (int)Math.signum(to.z - z));
         if (!Double.isNaN(up)) {
            floor = up;
         }

         if (Double.isNaN(floor)
            || !descent && floor < height - 1.2
            || floor < low
            || floor > high
            || level && Math.abs(floor - (y + (to.y - y) * t)) > 1.0
            || !terrain.treadFits(sx, floor, sz, 0.36) && !terrain.treadFits(sx, floor + 0.5, sz, 0.36)) {
            return false;
         }

         height = floor;
      }

      return Math.abs(height - to.y) <= 1.0;
   }

   private static Limit limit(Ctx c, Projection at, double toGoal, boolean lastLeg) {
      Route route = c.route();
      double cap = c.fastest();
      String why = "running";
      double remaining = lastLeg ? toGoal : Math.max(toGoal, route.length() - at.along());
      double toStop = reachable(remaining, 0.0, c.brake());
      if (toStop < cap) {
         cap = toStop;
         why = String.format(Locale.ROOT, "stopping in %.1f", remaining);
      }

      for (int k = at.segment(); k < route.n - 1; k++) {
         double ahead = route.along[k] - at.along();
         if (ahead > 10.0) {
            break;
         }

         double turn = route.turn[k];
         if (!(turn < 10.0)) {
            double corner = Math.max(0.12, c.push() / Math.tan(Math.toRadians(turn) / 2.0));
            double allowed = reachable(Math.max(0.0, ahead), corner, c.brake());
            if (allowed < cap) {
               cap = allowed;
               why = String.format(Locale.ROOT, "%.0f degree corner in %.1f", turn, ahead);
            }
         }
      }

      for (int k = Math.max(at.segment() - 1, 0); k < route.n - 1; k++) {
         double aheadx = route.along[k] - at.along();
         if (aheadx > 10.0) {
            break;
         }

         double drop = route.y[k] - route.y[k + 1];
         if (steep(route, k) && !(aheadx < -0.5)) {
            double lip = Math.max(0.12, roomUnder(route, k) / airCarry(drop));
            double allowed = reachable(Math.max(0.0, aheadx), lip, c.brake());
            if (allowed < cap) {
               cap = allowed;
               why = String.format(Locale.ROOT, "%.0f block drop in %.1f", drop, aheadx);
            }
         }
      }

      return new Limit(Math.max(cap, 0.0), why);
   }

   private static double roomUnder(Route route, int lip) {
      for (int j = lip + 2; j < route.n; j++) {
         if (j == route.n - 1 || route.turn[j] >= 30.0) {
            return route.along[j] - route.along[lip];
         }
      }

      return route.along[route.n - 1] - route.along[lip];
   }

   private static double airCarry(double drop) {
      double fallen = 0.0;
      double vy = 0.0;
      double carry = 0.0;
      double share = 1.0;

      for (int t = 0; t < 60 && fallen < drop; t++) {
         carry += share;
         share *= 0.91;
         vy = (vy - 0.08) * 0.98;
         fallen -= vy;
      }

      return Math.max(1.0, carry);
   }

   private static boolean steep(Route route, int k) {
      double drop = route.y[k] - route.y[k + 1];
      return drop > 1.5 && drop > 1.5 * (route.along[k + 1] - route.along[k]);
   }

   private static boolean steepBetween(Route route, double from, double to) {
      for (int k = 0; k < route.n - 1; k++) {
         if (!(route.along[k + 1] < from)) {
            if (route.along[k] > to) {
               break;
            }

            if (steep(route, k)) {
               return true;
            }
         }
      }

      return false;
   }

   static double reachable(double distance, double target, double brake) {
      double low = 0.0;
      double high = 3.0;

      for (int i = 0; i < 24; i++) {
         double mid = (low + high) / 2.0;
         if (mid + brakingDistance(mid * 0.546, target, brake) <= distance + target) {
            low = mid;
         } else {
            high = mid;
         }
      }

      return Math.max(low, target);
   }

   static double brakingDistance(double stored, double target, double brake) {
      double distance = 0.0;
      double v = stored;

      for (int i = 0; i < 40; i++) {
         double travel = v > brake ? v - brake : v;
         if (travel <= target + 0.001) {
            break;
         }

         distance += travel;
         v = travel * 0.546;
      }

      return distance;
   }

   private static Keys choose(Ctx c, Body body, float yaw, Vec3 toward, double cap, Vec3 settleOn) {
      double dx = toward.x - body.x();
      double dz = toward.z - body.z();
      double length = Math.hypot(dx, dz);
      double want = Math.min(cap, length);
      double wx = length < 1.0E-6 ? 0.0 : dx / length * want;
      double wz = length < 1.0E-6 ? 0.0 : dz / length * want;
      boolean stopped = body.speed() < 0.06 && settleOn == null && cap > 0.001;
      Keys best = Keys.NONE;
      double bestCost = Double.MAX_VALUE;

      for (Keys keys : CHOICES) {
         if ((!keys.sprint() || c.allowSprint())
            && (!stopped || !keys.equals(Keys.NONE))
            && (keys.equals(Keys.NONE) || !SpeedMotion.step(body, keys, yaw, c.speed(), c.terrain(), c.boxes()).blocked())) {
            double[] push = SpeedMotion.push(keys, yaw, c.speed(), body.onGround());
            double travelX = body.vx() + push[0];
            double travelZ = body.vz() + push[1];
            double cost;
            if (settleOn != null) {
               cost = settleCost(c, body, travelX, travelZ, settleOn);
            } else {
               double tx = travelX - wx;
               double tz = travelZ - wz;
               cost = tx * tx + tz * tz;
            }

            if (keys.forward() <= 0) {
               cost += 0.001;
            }

            if (cost < bestCost) {
               bestCost = cost;
               best = keys;
            }
         }
      }

      return best;
   }

   private static double nearestRest(Ctx c, Body body, float yaw, Vec3 goal) {
      double best = settleCost(c, body, body.vx(), body.vz(), goal);

      for (Keys keys : CHOICES) {
         if (!keys.sprint() || c.allowSprint()) {
            double[] push = SpeedMotion.push(keys, yaw, c.speed(), true);
            best = Math.min(best, settleCost(c, body, body.vx() + push[0], body.vz() + push[1], goal));
         }
      }

      return best;
   }

   private static double settleCost(Ctx c, Body body, double travelX, double travelZ, Vec3 goal) {
      double cost = restError(body.x(), body.z(), travelX, travelZ, goal);
      double share = 2.2026431718061676;
      double restX = body.x() + travelX * share;
      double restZ = body.z() + travelZ * share;
      double floor = SpeedMotion.floor(c.terrain(), restX, body.y() + 1.0 + 0.001, restZ);
      if (!Double.isNaN(floor) && !SpeedMotion.fits(c.terrain(), c.boxes(), restX, floor, restZ)) {
         cost++;
      }

      return cost;
   }

   private static double restError(double x, double z, double travelX, double travelZ, Vec3 goal) {
      double share = 2.2026431718061676;
      double restX = x + travelX * share - goal.x;
      double restZ = z + travelZ * share - goal.z;
      return restX * restX + restZ * restZ;
   }

   private static int forecast(Ctx c, int segment, Body body, float yaw, Keys first, double scale, double side) {
      Route route = c.route();
      Body now = body;
      float head = yaw;
      Keys keys = first;
      int seg = segment;
      boolean fell = false;
      int horizon = 8;

      for (int t = 0; t < horizon; t++) {
         Step step = SpeedMotion.step(now, keys, head, c.speed(), c.terrain(), c.boxes(), hopDue(c, seg, now));
         if (step.blocked() && now.onGround()) {
            return Math.max(1, 8 - t);
         }

         fell |= !step.body().onGround();
         now = step.body();
         if (t == horizon - 1 && !now.onGround() && horizon < 32) {
            horizon++;
         }

         Situation s = situation(c, seg, now, false);
         seg = s.at().segment();
         if (now.y() < Math.min(route.y[seg - 1], route.y[seg]) - 1.2) {
            return Math.max(1, 8 - t);
         }

         if (now.onGround() && now.y() > Math.max(route.y[seg - 1], route.y[seg]) + 1.2 && (now.y() > body.y() + 0.5 || fell)) {
            return Math.max(1, 8 - t);
         }

         if (s.lastLeg() && s.toGoal() < 0.45 && now.speed() < 0.06 && Math.abs(now.y() - s.goal().y) < 1.5) {
            return 0;
         }

         head = turnToward(head, aimYaw(s, now, head, side));
         keys = act(c, s, now, head, scale, side);
      }

      return 0;
   }

   private static float turnToward(float head, float target) {
      float error = Mth.wrapDegrees(target - head);
      float step = Math.min(Math.abs(error), PathAim.turnStepPerTick(Math.abs(error), 1.0F));
      return head + Math.copySign(step, error);
   }

   private static Keys[] choices() {
      List<Keys> out = new ArrayList();

      for (int forward = -1; forward <= 1; forward++) {
         for (int left = -1; left <= 1; left++) {
            out.add(new Keys(forward, left, false));
            if (forward > 0) {
               out.add(new Keys(forward, left, true));
            }
         }
      }

      return (Keys[])out.toArray(Keys[]::new);
   }

   @Override
   public Input input() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (!this.ticked && player != null) {
         Ctx ctx = new Ctx(this.route, Pathfinder.terrainFor(player), mobsAround(player), speedOf(player), this.allowSprint, this.within);
         Body body = new Body(
            player.getX(),
            player.getY(),
            player.getZ(),
            player.getDeltaMovement().x,
            player.getDeltaMovement().y,
            player.getDeltaMovement().z,
            player.onGround()
         );
         Decision first = decide(ctx, this.segment, body, player.getYRot(), this.offset);
         if (!first.arrived()) {
            Keys keys = this.turnFirst(first.keys(), body, player.getYRot(), first.aimYaw());
            this.idle = keys.equals(Keys.NONE);
            return keysOf(keys, !this.idle && first.jump());
         }
      }

      if (this.decidedCtx != null
         && player != null
         && (this.idle || !this.input.equals(Input.EMPTY))
         && Math.abs(Mth.wrapDegrees(player.getYRot() - this.decidedYaw)) > 0.5F) {
         Decision again = decide(this.decidedCtx, this.decidedSegment, this.decidedBody, player.getYRot(), this.offset);
         if (!again.arrived()) {
            Keys keys = this.turnFirst(again.keys(), this.decidedBody, player.getYRot(), again.aimYaw());
            this.input = keysOf(keys, !keys.equals(Keys.NONE) && again.jump());
            this.idle = keys.equals(Keys.NONE);
         }

         this.decidedYaw = player.getYRot();
      }

      return this.input;
   }

   @Override
   public boolean deliberatelyIdle() {
      return this.idle;
   }

   @Override
   public int waypointIndex() {
      return this.segment;
   }

   @Override
   public double distanceToWaypoint(LocalPlayer player) {
      return this.segment >= this.route.n ? Double.NaN : Math.hypot(player.getX() - this.route.x[this.segment], player.getZ() - this.route.z[this.segment]);
   }

   @Override
   public BlockPos targetCell() {
      if (this.segment >= this.route.n) {
         return null;
      } else if (this.last == null) {
         return BlockPos.containing(this.route.x[this.segment], this.route.y[this.segment] + 0.001, this.route.z[this.segment]);
      } else {
         Vec3 ahead = this.route.pointAt(this.last.along() + 1.5);
         return BlockPos.containing(ahead.x, ahead.y + 0.001, ahead.z);
      }
   }

   @Override
   public boolean manoeuvring() {
      return this.last != null && this.last.toGoal() < 2.0 && this.segment >= this.route.n - 1;
   }

   @Override
   public String diagnose(LocalPlayer player) {
      Decision d = this.last;
      return String.format(
         Locale.ROOT,
         "speed walker segment=%d/%d along=%.2f/%.2f toGoal=%.2f vel=%.3f keys=%s cap=%.2f (%s)%n",
         this.segment,
         this.route.n,
         d == null ? 0.0 : d.along(),
         this.route.length(),
         d == null ? Double.NaN : d.toGoal(),
         player.getDeltaMovement().horizontalDistance(),
         d == null ? "-" : d.keys(),
         d == null ? 0.0 : d.limit(),
         d == null ? "-" : d.why()
      );
   }

   Decision lastDecision() {
      return this.last;
   }
}
