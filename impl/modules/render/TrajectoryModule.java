package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.render.TrajectoryModule.Flight;
import com.notmeower.client.impl.utils.HypixelGame;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class TrajectoryModule extends Module {
   private static final int MAX_TICKS = 200;
   private static final float TERMINATOR_SPREAD = 5.0F;
   private static final String BOX = "Box";
   private static final String CROSS = "X";
   private final BooleanSetting bows = this.register(
      new BooleanSetting("Bows", true)
         .describe("Shows where your arrows will land. A normal bow shows it while you pull it back; a shortbow shows it all the time. First person only.")
   );
   private final BooleanSetting pearls = this.register(
      new BooleanSetting("Ender Pearls", true).describe("Shows where an ender pearl will land while you hold one.")
   );
   private final BooleanSetting arc = this.register(
      new BooleanSetting("Show Arc", true).describe("Draws the whole flight path. Off leaves only the mark where it lands.")
   );
   private final ModeSetting marker = this.register(
      new ModeSetting("Landing Mark", "Box", "Box", "X").describe("How the landing spot is marked: a small box, or an X flat on whatever it hits.")
   );
   private final BooleanSetting lineToLanding = this.register(
      new BooleanSetting("Line To Landing", false).describe("Draws a straight line from you to where it lands.")
   );
   private final RgbSetting colour = this.register(new RgbSetting("Color", -11549697).describe("The colour of the arc and the landing mark."));
   private final NumberSetting width = this.register(new NumberSetting("Line Width", 1.5, 0.5, 5.0, 0.25).describe("How thick the lines are drawn."));
   private static final int SUBDIVISIONS = 6;
   private static final double FIRST_PERSON_TRIM = 1.5;
   private List<Flight> flights = List.of();
   private final double[] key = new double[9];
   private ItemStack readStack = ItemStack.EMPTY;
   private boolean readShortbow;
   private boolean readTerminator;

   public TrajectoryModule() {
      super("Trajectory", "Shows where arrows and ender pearls will land", Category.RENDER, -1);
   }

   @Override
   protected void onDisable() {
      super.onDisable();
      this.flights = List.of();
      this.readStack = ItemStack.EMPTY;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.level != null && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
         boolean firstPerson = minecraft.options.getCameraType().isFirstPerson();
         this.update(minecraft.level, player, partialTick, firstPerson);
         if (!this.flights.isEmpty()) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               int argb = this.colour.argb();
               float thickness = (float)this.width.get();
               Vec3 feet = player.getPosition(partialTick);

               for (Flight flight : this.flights) {
                  if (this.arc.get()) {
                     drawArc(view, flight.curve(), firstPerson ? 1.5 : 0.0, argb, thickness);
                  }

                  if (this.lineToLanding.get()) {
                     WorldRender.line(view, feet, flight.end(), argb, thickness);
                  }

                  this.drawMark(view, flight, argb, thickness);
               }
            }
         }
      }
   }

   private static void drawArc(WorldRender$View view, List<Vec3> curve, double trim, int argb, float thickness) {
      Vec3 origin = (Vec3)curve.get(0);
      double trimSq = trim * trim;
      Vec3 previous = null;

      for (int index = 0; index < curve.size(); index++) {
         Vec3 point = (Vec3)curve.get(index);
         if (previous == null) {
            if (origin.distanceToSqr(point) < trimSq) {
               continue;
            }

            Vec3 inside = (Vec3)curve.get(Math.max(0, index - 1));
            double near = Math.sqrt(origin.distanceToSqr(inside));
            double far = Math.sqrt(origin.distanceToSqr(point));
            double t = far - near < 1.0E-6 ? 0.0 : Mth.clamp((trim - near) / (far - near), 0.0, 1.0);
            previous = inside.lerp(point, t);
         }

         WorldRender.line(view, previous, point, argb, thickness);
         previous = point;
      }
   }

   static List<Vec3> smooth(List<Vec3> points) {
      int count = points.size();
      if (count < 3) {
         return points;
      } else {
         List<Vec3> curve = new ArrayList((count - 1) * 6 + 1);
         curve.add((Vec3)points.get(0));

         for (int span = 0; span < count - 1; span++) {
            Vec3 p1 = (Vec3)points.get(span);
            Vec3 p2 = (Vec3)points.get(span + 1);
            if (span == count - 2) {
               curve.add(p2);
               break;
            }

            Vec3 p0 = (Vec3)points.get(Math.max(0, span - 1));
            Vec3 p3 = (Vec3)points.get(span + 2);

            for (int step = 1; step <= 6; step++) {
               double t = step / 6.0;
               curve.add(catmullRom(p0, p1, p2, p3, t));
            }
         }

         return curve;
      }
   }

   private static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
      double t2 = t * t;
      double t3 = t2 * t;
      double a = -0.5 * t3 + t2 - 0.5 * t;
      double b = 1.5 * t3 - 2.5 * t2 + 1.0;
      double c = -1.5 * t3 + 2.0 * t2 + 0.5 * t;
      double d = 0.5 * t3 - 0.5 * t2;
      return new Vec3(a * p0.x + b * p1.x + c * p2.x + d * p3.x, a * p0.y + b * p1.y + c * p2.y + d * p3.y, a * p0.z + b * p1.z + c * p2.z + d * p3.z);
   }

   private void drawMark(WorldRender$View view, Flight flight, int argb, float thickness) {
      if (flight.entity() != null) {
         WorldRender.box(view, flight.entity(), argb, thickness, 0.15F);
      } else if (flight.face() != null) {
         Vec3 end = flight.end();
         if (this.marker.is("Box")) {
            WorldRender.box(view, AABB.ofSize(end, 0.5, 0.5, 0.5), argb, thickness, 0.15F);
         } else {
            Direction face = flight.face();
            Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
            Vec3 u = face.getAxis() == Axis.Y ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
            Vec3 v = normal.cross(u);
            Vec3 centre = end.add(normal.scale(0.02));
            double half = 0.3;
            Vec3 a = u.add(v).scale(half);
            Vec3 b = u.subtract(v).scale(half);
            WorldRender.line(view, centre.subtract(a), centre.add(a), argb, thickness);
            WorldRender.line(view, centre.subtract(b), centre.add(b), argb, thickness);
         }
      }
   }

   private void update(Level level, LocalPlayer player, float partialTick, boolean firstPerson) {
      ItemStack held = player.getMainHandItem();
      InteractionHand hand = InteractionHand.MAIN_HAND;
      if (!held.is(Items.BOW) && !held.is(Items.ENDER_PEARL)) {
         held = player.getOffhandItem();
         hand = InteractionHand.OFF_HAND;
      }

      float power = 0.0F;
      int kind;
      if (held.is(Items.ENDER_PEARL) && this.pearls.get()) {
         kind = 2;
      } else if (held.is(Items.BOW) && this.bows.get() && firstPerson) {
         this.readItem(held);
         if (this.readShortbow) {
            power = 1.0F;
         } else if (player.isUsingItem() && player.getUsedItemHand() == hand) {
            power = BowItem.getPowerForTime(player.getTicksUsingItem());
         }

         kind = power >= 0.1F ? 1 : 0;
      } else {
         kind = 0;
      }

      if (kind == 0) {
         this.flights = List.of();
         this.key[0] = 0.0;
      } else {
         Vec3 eye = player.getEyePosition(partialTick);
         float yaw = player.getViewYRot(partialTick);
         float pitch = player.getViewXRot(partialTick);
         boolean terminator = kind == 1 && this.readTerminator;
         double[] now = new double[]{kind + (terminator ? 10 : 0), power, eye.x, eye.y, eye.z, yaw, pitch, level.getGameTime(), System.identityHashCode(held)};
         if (!Arrays.equals(now, this.key)) {
            System.arraycopy(now, 0, this.key, 0, this.key.length);
            boolean legacy = HypixelGame.onHypixel();
            boolean pearl = kind == 2;
            double speed = pearl ? 1.5 : power * 3.0;
            double gravity = pearl ? 0.03 : 0.05;
            double waterDrag = pearl ? 0.8 : 0.6;
            boolean dragFirst = pearl && !legacy;
            Vec3 start = new Vec3(eye.x, eye.y - 0.1, eye.z);
            if (legacy) {
               double yawRad = Math.toRadians(yaw);
               start = start.add(-Math.cos(yawRad) * 0.16, 0.0, -Math.sin(yawRad) * 0.16);
            }

            Vec3 carried = Vec3.ZERO;
            if (!legacy) {
               Vec3 moving = player.getKnownMovement();
               carried = new Vec3(moving.x, player.onGround() ? 0.0 : moving.y, moving.z);
            }

            List<Flight> built = new ArrayList(terminator ? 3 : 1);
            float[] offsets = terminator ? new float[]{0.0F, -5.0F, 5.0F} : new float[]{0.0F};

            for (float offset : offsets) {
               Vec3 velocity = direction(yaw + offset, pitch).scale(speed).add(carried);
               built.add(simulate(level, player, start, velocity, gravity, waterDrag, dragFirst));
            }

            this.flights = built;
         }
      }
   }

   private void readItem(ItemStack held) {
      if (held != this.readStack) {
         this.readStack = held;
         this.readTerminator = ItemTags.skyblockId(held).equals("TERMINATOR");
         this.readShortbow = this.readTerminator || ItemTags.loreAfter(held, "Shortbow:") != null;
      }
   }

   static Vec3 direction(float yaw, float pitch) {
      float yawRad = yaw * (float) (Math.PI / 180.0);
      float pitchRad = pitch * (float) (Math.PI / 180.0);
      return new Vec3(-Mth.sin(yawRad) * Mth.cos(pitchRad), -Mth.sin(pitchRad), Mth.cos(yawRad) * Mth.cos(pitchRad)).normalize();
   }

   static Flight simulate(Level level, Entity owner, Vec3 start, Vec3 velocity, double gravity, double waterDrag, boolean dragFirst) {
      List<Vec3> points = new ArrayList();
      points.add(start);
      Vec3 pos = start;
      Vec3 vel = velocity;
      double floor = level.getMinY() - 64;

      for (int tick = 0; tick < 200; tick++) {
         if (dragFirst) {
            vel = step(level, pos, vel, gravity, waterDrag, true);
         }

         Vec3 next = pos.add(vel);
         BlockHitResult block = level.clip(new ClipContext(pos, next, Block.COLLIDER, Fluid.NONE, owner));
         Vec3 reach = block.getType() == Type.MISS ? next : block.getLocation();
         Entity hitEntity = null;
         Vec3 hitAt = null;
         double nearest = Double.MAX_VALUE;
         AABB swept = new AABB(pos, reach).inflate(1.0);

         for (Entity entity : level.getEntities(owner, swept, TrajectoryModule::hittable)) {
            Optional<Vec3> clip = entity.getBoundingBox().inflate(0.3).clip(pos, reach);
            if (clip.isPresent()) {
               double distance = pos.distanceToSqr((Vec3)clip.get());
               if (distance < nearest) {
                  nearest = distance;
                  hitEntity = entity;
                  hitAt = (Vec3)clip.get();
               }
            }
         }

         if (hitEntity != null) {
            points.add(hitAt);
            return new Flight(points, hitAt, null, hitEntity.getBoundingBox());
         }

         if (block.getType() != Type.MISS) {
            points.add(reach);
            return new Flight(points, reach, block.getDirection(), null);
         }

         pos = next;
         points.add(next);
         if (next.y < floor) {
            break;
         }

         if (!dragFirst) {
            vel = step(level, next, vel, gravity, waterDrag, false);
         }
      }

      return new Flight(points, pos, null, null);
   }

   private static Vec3 step(Level level, Vec3 pos, Vec3 vel, double gravity, double waterDrag, boolean gravityFirst) {
      boolean water = level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER);
      double drag = water ? waterDrag : 0.99;
      double y = gravityFirst ? (vel.y - gravity) * drag : vel.y * drag - gravity;
      return new Vec3(vel.x * drag, y, vel.z * drag);
   }

   private static boolean hittable(Entity entity) {
      return entity instanceof LivingEntity && !(entity instanceof ArmorStand) && entity.isAlive() && !entity.isSpectator();
   }
}
