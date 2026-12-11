package com.notmeower.client.autop3;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.notmeower.client.autop3.P3AlignSim.Body;
import com.notmeower.client.autop3.P3AlignSim.Plan;
import com.notmeower.client.autop3.P3AlignSim.Press;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.TickBlink$Move;
import com.notmeower.client.mixin.AccessorLivingEntity;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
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
public final class P3Align {
   private static final double LANDED = 0.01;
   private static P3Align.Mode mode = P3Align.Mode.IMPULSE;
   private static boolean instantThis;
   private static boolean lastWasInstant;
   private static boolean ownedMove;
   private static boolean ownedBack;
   private static boolean ownedDiagonal;
   private static boolean ownedShift;
   private static boolean pressIssuedThisTick;
   private static Deque<Press> presses;
   private static Deque<Body> heads;
   private static double plannedError = Double.NaN;
   private static double[] pendingTarget;
   private static double[] currentTarget;
   private static double residual = Double.NaN;
   private static final int DRIVE_BUDGET_TICKS = 40;
   private static final int REPLAN_BUDGET = 3;
   private static int spentTicks;
   private static int replans;
   private static boolean driving;
   private static boolean settling;

   public static void setMode(P3Align.Mode wanted) {
      mode = wanted;
      if (wanted == P3Align.Mode.INSTANT) {
         TickBlink.startFunding(P3Align.class);
      } else {
         TickBlink.stopFunding(P3Align.class);
      }
   }

   public static P3Align.Mode mode() {
      return mode;
   }

   public static boolean lastWasInstant() {
      return lastWasInstant;
   }

   private P3Align() {
   }

   public static boolean settling() {
      return settling;
   }

   public static boolean busy() {
      return presses != null || pendingTarget != null;
   }

   public static boolean isActive() {
      return presses != null;
   }

   public static void afterKeybinds() {
      if (pendingTarget == null && !settling && (presses == null || !presses.isEmpty() || driving || pressIssuedThisTick)) {
         if (presses != null) {
            applyOwnedKeys();
         }
      } else {
         suppressKeys();
      }
   }

   public static void cancel() {
      spentTicks = 0;
      replans = 0;
      driving = false;
      settling = false;
      pressIssuedThisTick = false;
      presses = null;
      heads = null;
      currentTarget = null;
      pendingTarget = null;
      handBackKeys();
      restoreRotation();
   }

   public static Vec3 restingPoint(LocalPlayer player) {
      Vec3 velocity = player.getDeltaMovement();
      double[] rest = P3AlignSim.coast(player.getX(), player.getZ(), velocity.x, velocity.z, friction(player), speedFactor(player));
      return new Vec3(rest[0], player.getY(), rest[1]);
   }

   public static void alignTo(double x, double z) {
      alignTo(x, z, mode == P3Align.Mode.INSTANT);
   }

   public static void alignTo(double x, double z, boolean instant) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         spentTicks = 0;
         replans = 0;
         driving = false;
         instantThis = instant;
         pendingTarget = new double[]{x, z};
      }
   }

   public static void onTick() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         pressIssuedThisTick = false;
         if (settling) {
            settleTick(player);
         } else {
            double[] pending = pendingTarget;
            if (pending != null) {
               suppressKeys();
               if (!player.onGround()) {
                  return;
               }

               pendingTarget = null;
               doAlign(pending[0], pending[1]);
            }

            Deque<Press> queue = presses;
            if (queue != null) {
               if (driving) {
                  if (drive(player)) {
                     return;
                  }

                  queue = presses;
                  if (queue == null) {
                     return;
                  }
               }

               suppressKeys();
               if (queue.isEmpty()) {
                  double[] target = currentTarget;
                  if (target == null) {
                     finish(player);
                  } else {
                     Vec3 rest = restingPoint(player);
                     double off = Math.hypot(target[0] - rest.x, target[1] - rest.z);
                     Vec3 velocity = player.getDeltaMovement();
                     if (off <= 0.01 || velocity.x == 0.0 && velocity.z == 0.0) {
                        finish(player);
                     }
                  }
               } else {
                  Body body = body(player);
                  if (!matches((Body)heads.peekFirst(), body) || Math.abs(((Press)queue.peekFirst()).yaw() - RotationUtils.wireYaw(player)) > 181.0F) {
                     replan(player, body);
                     queue = presses;
                     if (queue.isEmpty()) {
                        return;
                     }
                  }

                  Press press = (Press)queue.peekFirst();
                  if (!press(player, press)) {
                     suppressKeys();
                  } else {
                     queue.removeFirst();
                     heads.removeFirst();
                  }
               }
            }
         }
      }
   }

   private static boolean press(LocalPlayer player, Press press) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!SilentAim.set(RotationUtils.continuous(player, press.yaw()), player.getXRot(), P3Align.class, false)) {
         return false;
      } else {
         ownedMove = press.move();
         ownedBack = press.back();
         ownedDiagonal = press.diagonal();
         ownedShift = press.shift();
         pressIssuedThisTick = true;
         applyOwnedKeys();
         return true;
      }
   }

   private static Body body(LocalPlayer player) {
      Vec3 velocity = player.getDeltaMovement();
      return new Body(
         player.getX(),
         player.getZ(),
         velocity.x,
         velocity.z,
         player.isShiftKeyDown(),
         player.getSpeed(),
         (float)player.getAttributeValue(Attributes.MOVEMENT_SPEED),
         (float)player.getAttributeValue(Attributes.SNEAKING_SPEED),
         friction(player),
         speedFactor(player)
      );
   }

   private static float friction(LocalPlayer player) {
      return player.level().getBlockState(player.getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction();
   }

   private static float speedFactor(LocalPlayer player) {
      return ((AccessorLivingEntity)player).ashfall$blockSpeedFactor();
   }

   private static boolean matches(Body expected, Body actual) {
      return Math.abs(expected.x() - actual.x()) <= 1.0E-7
         && Math.abs(expected.z() - actual.z()) <= 1.0E-7
         && Math.abs(expected.vx() - actual.vx()) <= 1.0E-7
         && Math.abs(expected.vz() - actual.vz()) <= 1.0E-7
         && expected.crouched() == actual.crouched()
         && expected.speedNow() == actual.speedNow();
   }

   private static void replan(LocalPlayer player, Body body) {
      double[] target = currentTarget;
      if (target == null) {
         presses = new ArrayDeque();
         heads = new ArrayDeque();
      } else {
         Body expected = (Body)heads.peekFirst();
         float wire = RotationUtils.wireYaw(player);
         double[] rest = P3AlignSim.coast(body);
         double distance = Math.hypot(target[0] - rest[0], target[1] - rest[1]);
         replans++;
         if (replans > 3) {
            plannedError = distance;
            presses = new ArrayDeque();
            heads = new ArrayDeque();
            Debug.chat("autop3", String.format(Locale.ROOT, "align stopped correcting after %d replans, coasting %.7f from target", 3, distance));
         } else {
            boolean sneak = distance <= P3AlignSim.reach(body, true, false);
            if (!sneak && distance > P3AlignSim.reach(body, false, true)) {
               driving = true;
               presses = new ArrayDeque();
               heads = new ArrayDeque();
               Debug.chat(
                  "autop3",
                  String.format(
                     Locale.ROOT,
                     "align re-planned: body %.2e off the plan, v %.2e off -- now driving %.4f",
                     Math.hypot(expected.x() - body.x(), expected.z() - body.z()),
                     Math.hypot(expected.vx() - body.vx(), expected.vz() - body.vz()),
                     distance
                  )
               );
            } else {
               Plan plan = P3AlignSim.plan(body, target[0], target[1], wire, sneak, P3AlignSim.VANILLA);
               Debug.chat(
                  "autop3",
                  String.format(
                     Locale.ROOT,
                     "align re-planned: body %.2e off the plan, v %.2e off, crouch %s/%s, speed %.4f/%.4f — now %s, predicted %.7f",
                     Math.hypot(expected.x() - body.x(), expected.z() - body.z()),
                     Math.hypot(expected.vx() - body.vx(), expected.vz() - body.vz()),
                     expected.crouched(),
                     body.crouched(),
                     expected.speedNow(),
                     body.speedNow(),
                     plan.shape(),
                     plan.error()
                  )
               );
               plannedError = plan.error();
               queue(plan);
            }
         }
      }
   }

   private static void queue(Plan plan) {
      presses = new ArrayDeque(plan.presses());
      heads = new ArrayDeque(plan.heads().subList(0, plan.presses().size()));
   }

   public static int replans() {
      return replans;
   }

   private static void finish(LocalPlayer player) {
      double[] target = currentTarget;
      if (target != null) {
         Vec3 rest = restingPoint(player);
         Vec3 at = player.position();
         Debug.chat(
            "autop3",
            String.format(
               Locale.ROOT,
               "align done: predicted %.7f from target, body %.4f away, v=%.4f charge=%d",
               Math.hypot(target[0] - rest.x, target[1] - rest.z),
               Math.hypot(target[0] - at.x, target[1] - at.z),
               Math.hypot(player.getDeltaMovement().x, player.getDeltaMovement().z),
               TickBlink.charge()
            )
         );
      }

      recordResidual(player);
      presses = null;
      heads = null;
      driving = false;
      Vec3 velocity = player.getDeltaMovement();
      if (velocity.x == 0.0 && velocity.z == 0.0) {
         letGoCompletely(player);
      } else {
         settling = true;
      }
   }

   private static void letGoCompletely(LocalPlayer player) {
      double[] target = currentTarget;
      if (target != null) {
         Debug.chat(
            "autop3",
            String.format(
               Locale.ROOT, "align at rest: %.7f from target (planned %.7f)", Math.hypot(target[0] - player.getX(), target[1] - player.getZ()), plannedError
            )
         );
         recordResidual(player);
      }

      settling = false;
      currentTarget = null;
      restoreRotation();
      handBackKeys();
   }

   private static void settleTick(LocalPlayer player) {
      suppressKeys();
      Vec3 velocity = player.getDeltaMovement();
      if (velocity.x == 0.0 && velocity.z == 0.0) {
         letGoCompletely(player);
      }
   }

   private static boolean drive(LocalPlayer player) {
      double[] target = currentTarget;
      if (target == null) {
         driving = false;
         return false;
      } else {
         Vec3 rest = restingPoint(player);
         double errorX = target[0] - rest.x;
         double errorZ = target[1] - rest.z;
         double distance = Math.hypot(errorX, errorZ);
         suppressKeys();
         double reach = P3AlignSim.reach(body(player), false, true);
         if ((!(distance <= reach) || !player.onGround()) && ++spentTicks <= 40) {
            float heading = (float)(Math.toDegrees(Math.atan2(errorZ, errorX)) - 90.0);
            if (!SilentAim.set(RotationUtils.continuous(player, heading), player.getXRot(), P3Align.class, false)) {
               return false;
            } else {
               ownedMove = true;
               ownedBack = false;
               ownedDiagonal = false;
               ownedShift = false;
               applyOwnedKeys();
               return true;
            }
         } else {
            driving = false;
            Debug.chat("autop3", "align drove to within " + String.format(Locale.ROOT, "%.4f", distance) + " — planning from here");
            doAlign(target[0], target[1]);
            return false;
         }
      }
   }

   private static void doAlign(double targetX, double targetZ) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         Body body = body(player);
         double[] rest = P3AlignSim.coast(body);
         double distance = Math.hypot(targetX - rest[0], targetZ - rest[1]);
         currentTarget = new double[]{targetX, targetZ};
         lastWasInstant = false;
         boolean sneak = distance <= P3AlignSim.reach(body, true, false);
         if (!sneak && distance > P3AlignSim.reach(body, false, true)) {
            driving = true;
            presses = new ArrayDeque();
            heads = new ArrayDeque();
         } else {
            Plan plan = P3AlignSim.plan(body, targetX, targetZ, RotationUtils.wireYaw(player), sneak, P3AlignSim.VANILLA);
            plannedError = plan.error();
            Vec3 velocity = player.getDeltaMovement();
            Debug.chat(
               "autop3",
               String.format(
                  Locale.ROOT,
                  "align plan: |E|=%.4f %s %s predicted %.7f in %d tick(s), leaves %.4f b/t; speed=%.4f v=%.4f sprint=%s crouched=%s charge=%d",
                  distance,
                  sneak ? "sneak" : "full",
                  plan.shape(),
                  plan.error(),
                  plan.presses().size(),
                  plan.speedAfter(),
                  body.speedNow(),
                  Math.hypot(velocity.x, velocity.z),
                  player.isSprinting(),
                  body.crouched(),
                  TickBlink.charge()
               )
            );
            if (instantThis && spendInstantly(player, plan)) {
               presses = new ArrayDeque();
               heads = new ArrayDeque();
               lastWasInstant = true;
            } else {
               queue(plan);
            }
         }
      }
   }

   private static boolean spendInstantly(LocalPlayer player, Plan plan) {
      int want = plan.presses().size();
      if (want != 0 && TickBlink.charge() >= want) {
         float pitch = player.getXRot();
         List<TickBlink$Move> moves = new ArrayList(want);

         for (Press press : plan.presses()) {
            moves.add(
               new TickBlink$Move(
                  press.yaw(),
                  pitch,
                  new Input(press.move() && !press.back(), press.move() && press.back(), false, press.move() && press.diagonal(), false, press.shift(), false)
               )
            );
         }

         float cameraYaw = player.getYRot();
         float cameraPitch = player.getXRot();
         int spent = TickBlink.replay(moves, true);
         float restoredYaw = RotationUtils.continuous(player, cameraYaw);
         player.setYRot(restoredYaw);
         player.setXRot(cameraPitch);
         player.yRotO = restoredYaw;
         player.xRotO = cameraPitch;
         return spent > 0;
      } else {
         return false;
      }
   }

   private static void suppressKeys() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.options != null) {
         minecraft.options.keyUp.setDown(false);
         minecraft.options.keyDown.setDown(false);
         minecraft.options.keyLeft.setDown(false);
         minecraft.options.keyRight.setDown(false);
         minecraft.options.keyShift.setDown(false);
         minecraft.options.keySprint.setDown(false);
         LocalPlayer player = minecraft.player;
         if (player != null) {
            player.setSprinting(false);
         }
      }
   }

   private static void applyOwnedKeys() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.options != null) {
         minecraft.options.keyUp.setDown(ownedMove && !ownedBack);
         minecraft.options.keyDown.setDown(ownedMove && ownedBack);
         minecraft.options.keyLeft.setDown(false);
         minecraft.options.keyRight.setDown(ownedMove && ownedDiagonal);
         minecraft.options.keyShift.setDown(ownedShift);
         minecraft.options.keySprint.setDown(false);
         if (minecraft.player != null) {
            minecraft.player.setSprinting(false);
         }
      }
   }

   private static void handBackKeys() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.options != null) {
         handBack(minecraft, minecraft.options.keyUp, false);
         handBack(minecraft, minecraft.options.keyDown, false);
         handBack(minecraft, minecraft.options.keyLeft, false);
         handBack(minecraft, minecraft.options.keyRight, false);
         handBack(minecraft, minecraft.options.keyShift, (Boolean)minecraft.options.toggleCrouch().get());
         handBack(minecraft, minecraft.options.keySprint, (Boolean)minecraft.options.toggleSprint().get());
         LocalPlayer player = minecraft.player;
         if (player != null) {
            player.setSprinting(false);
         }
      }
   }

   private static void handBack(Minecraft minecraft, KeyMapping mapping, boolean toggling) {
      if (!toggling) {
         Key bound = InputConstants.getKey(mapping.saveString());
         if (bound.getType() == Type.KEYSYM && bound.getValue() != InputConstants.UNKNOWN.getValue()) {
            mapping.setDown(InputConstants.isKeyDown(minecraft.getWindow(), bound.getValue()));
         } else {
            mapping.setDown(false);
         }
      }
   }

   private static void restoreRotation() {
      boolean held = SilentAim.heldBy(P3Align.class);
      SilentAim.release(P3Align.class);
      LocalPlayer player = Minecraft.getInstance().player;
      if (held && player != null) {
         float wanted = RotationUtils.continuous(player, player.getYRot());
         float shift = wanted - player.getYRot();
         if (shift != 0.0F) {
            player.setYRot(wanted);
            player.yRotO += shift;
         }
      }
   }

   public static double plannedError() {
      return plannedError;
   }

   public static double error(LocalPlayer player) {
      double[] target = currentTarget;
      if (target == null) {
         return residual;
      } else {
         Vec3 at = player.position();
         return Math.hypot(target[0] - at.x, target[1] - at.z);
      }
   }

   private static void recordResidual(LocalPlayer player) {
      double[] target = currentTarget;
      if (target != null) {
         Vec3 at = player.position();
         residual = Math.hypot(target[0] - at.x, target[1] - at.z);
      }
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
   public static enum Mode {
      IMPULSE,
      INSTANT;
   }
}
