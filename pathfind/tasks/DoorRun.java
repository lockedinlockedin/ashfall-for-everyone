package com.notmeower.client.pathfind.tasks;

import com.notmeower.client.pathfind.Pathfinder;
import com.notmeower.client.pathfind.Pathfinder.Config;
import com.notmeower.client.pathfind.render.PathDebug;
import com.notmeower.client.pathfind.walk.PathAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult.Success;
import net.minecraft.world.InteractionResult.SwingSource;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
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
public final class DoorRun {
   private static final int REACH_TIMEOUT = 60;
   private static final int CHANNEL_TICKS = 18;
   private static final int CHANNEL_TIMEOUT = 50;
   private static final int CLICK_COOLDOWN = 5;
   private static final int MAX_ATTEMPTS = 3;
   static final double[] AIM_FRACTIONS = new double[]{0.92, 0.8, 0.68, 0.55, 0.42, 0.28};
   private static final int AIM_FRACTION_TICKS = 5;
   private static DoorRun.Phase phase = DoorRun.Phase.IDLE;
   private static BlockPos current;
   private static BlockPos approach;
   private static int phaseTicks;
   private static int attempts;
   private static int cooldown;
   private static int aimFraction;
   private static int openedCount;
   private static String failure;
   private static List<BlockPos> aimCells;
   private static final double DOOR_REACH = 2.0;
   private static final double AT_SPOT = 1.0;

   private DoorRun() {
   }

   public static boolean start(int radius) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && player.level() instanceof ClientLevel level) {
         List<Interaction> closed = Doors.closedNear(level, player, player.blockPosition(), radius);
         if (closed.isEmpty()) {
            failure = "no closed door within " + radius;
            return false;
         } else {
            Interaction door = (Interaction)closed.getFirst();
            return open(door, Pathfinder.approachTo(door.blockPosition(), player.blockPosition()));
         }
      } else {
         return false;
      }
   }

   public static boolean open(Interaction door, BlockPos from) {
      if (door == null) {
         failure = "no door";
         PathDebug.event("door run NOT started: the route named a door the world could not resolve back to an Interaction entity");
         return false;
      } else {
         PathDebug.event("door run START at " + door.blockPosition().toShortString() + ", standing at " + from);
         Pathfinder.stop();
         current = door.blockPosition().immutable();
         approach = from == null ? current : from.immutable();
         attempts = 0;
         cooldown = 0;
         openedCount = 0;
         failure = null;
         enter(DoorRun.Phase.TRAVEL);
         return true;
      }
   }

   public static void stop() {
      if (phase != DoorRun.Phase.IDLE) {
         Pathfinder.stop();
      }

      phase = DoorRun.Phase.IDLE;
      current = null;
   }

   public static boolean active() {
      return phase != DoorRun.Phase.IDLE && phase != DoorRun.Phase.DONE;
   }

   public static boolean opened() {
      return openedCount > 0;
   }

   public static String failure() {
      return failure;
   }

   public static BlockPos target() {
      return current;
   }

   public static double[] aimFractions() {
      return (double[])AIM_FRACTIONS.clone();
   }

   public static void tick(Config config) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && active()) {
         if (cooldown > 0) {
            cooldown--;
         }

         phaseTicks++;
         switch (phase) {
            case TRAVEL:
               travel(mc, player, config);
               break;
            case REACH_AIM:
               reachAim(mc, player);
               break;
            case CHANNEL:
               channel(mc, player);
         }
      }
   }

   private static void travel(Minecraft mc, LocalPlayer player, Config config) {
      if (current == null) {
         abandon("no target");
      } else if (inPosition(player)) {
         if (Pathfinder.active()) {
            Pathfinder.stop();
         }

         enter(DoorRun.Phase.REACH_AIM);
      } else if (!Pathfinder.active() && !Pathfinder.goTo(approach, config)) {
         abandon("no route to the door: " + Pathfinder.failure());
      } else {
         Pathfinder.tick(config);
         if (!Pathfinder.active() && !inPosition(player)) {
            abandon(
               Pathfinder.arrived()
                  ? String.format(
                     Locale.ROOT,
                     "reached the spot but the door is %.1fm away, out of the %.1fm reach",
                     player.getEyePosition().distanceTo(Vec3.atCenterOf(current)),
                     2.0
                  )
                  : "route to the door ended early"
            );
         }
      }
   }

   private static void reachAim(Minecraft mc, LocalPlayer player) {
      Interaction door = door(mc);
      if (door == null) {
         abandon("door entity vanished");
      } else if (!Doors.isClosed((ClientLevel)player.level(), door)) {
         succeed();
      } else {
         aimAtDoor(player, door);
         if (phaseTicks > 60) {
            abandon("never got the crosshair onto the door");
         } else if (cooldown <= 0) {
            if (tryClick(mc, player, door)) {
               attempts++;
               cooldown = 5;
               PathDebug.event(
                  String.format(
                     Locale.ROOT,
                     "door CLICKED %s (attempt %d, aim cell %d, lined up after %d ticks) — channelling",
                     current == null ? "?" : current.toShortString(),
                     attempts,
                     aimFraction,
                     phaseTicks
                  )
               );
               enter(DoorRun.Phase.CHANNEL);
            }
         }
      }
   }

   private static void channel(Minecraft mc, LocalPlayer player) {
      Interaction door = door(mc);
      if (door == null) {
         abandon("door entity vanished mid-channel");
      } else if (!Doors.isClosed((ClientLevel)player.level(), door)) {
         succeed();
      } else {
         aimAtCentre(player, door);
         if (phaseTicks > 50) {
            if (attempts >= 3) {
               abandon("channelled " + attempts + " times, door never opened");
            } else {
               enter(DoorRun.Phase.REACH_AIM);
            }
         }
      }
   }

   private static void aimAtDoor(LocalPlayer player, Interaction door) {
      if (aimCells == null && player.level() instanceof ClientLevel level) {
         aimCells = Doors.cellsOf(level, door, player.getEyePosition());
      }

      if (aimCells != null && !aimCells.isEmpty()) {
         aimFraction = Math.min(phaseTicks / 5, aimCells.size() - 1);
         look(player, Vec3.atCenterOf((Vec3i)aimCells.get(aimFraction)));
      } else {
         aimFraction = phaseTicks / 5;
         aimAtFraction(player, door, AIM_FRACTIONS[Math.min(aimFraction, AIM_FRACTIONS.length - 1)]);
      }
   }

   private static void aimAtFraction(LocalPlayer player, Interaction door, double fraction) {
      AABB box = door.getBoundingBox();
      look(player, new Vec3(box.getCenter().x, box.minY + (box.maxY - box.minY) * fraction, box.getCenter().z));
   }

   private static void aimAtCentre(LocalPlayer player, Interaction door) {
      look(player, door.getBoundingBox().getCenter());
   }

   private static void look(LocalPlayer player, Vec3 at) {
      Vec3 eye = player.getEyePosition();
      double dx = at.x - eye.x;
      double dy = at.y - eye.y;
      double dz = at.z - eye.z;
      double flat = Math.sqrt(dx * dx + dz * dz);
      PathAim.aim((float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0), (float)(-Math.toDegrees(Math.atan2(dy, Math.max(flat, 1.0E-4)))));
   }

   private static boolean tryClick(Minecraft mc, LocalPlayer player, Interaction door) {
      if (mc.gameMode != null && !player.isHandsBusy()) {
         if (!(mc.hitResult instanceof EntityHitResult entityHit && entityHit.getEntity() == door)) {
            return false;
         } else if (mc.gameMode.interact(player, entityHit.getEntity(), entityHit, InteractionHand.MAIN_HAND) instanceof Success success) {
            if (success.swingSource() == SwingSource.CLIENT) {
               player.swing(InteractionHand.MAIN_HAND);
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static Interaction door(Minecraft mc) {
      return mc.level != null && current != null ? Doors.at(mc.level, current) : null;
   }

   private static void enter(DoorRun.Phase next) {
      phase = next;
      phaseTicks = 0;
      if (next == DoorRun.Phase.REACH_AIM) {
         aimFraction = 0;
         aimCells = null;
      }
   }

   private static void succeed() {
      PathDebug.event("door OPENED at " + (current == null ? "?" : current.toShortString()) + " after " + attempts + " click(s)");
      openedCount++;
      phase = DoorRun.Phase.DONE;
      PathAim.clear();
   }

   private static void abandon(String why) {
      PathDebug.event("door GAVE UP at " + (current == null ? "?" : current.toShortString()) + ": " + why);
      failure = why;
      Pathfinder.stop();
      phase = DoorRun.Phase.DONE;
   }

   private static boolean inPosition(LocalPlayer player) {
      return player.getEyePosition().distanceTo(Vec3.atCenterOf(current)) <= 2.0
         ? true
         : approach != null
            && Math.hypot(player.getX() - (approach.getX() + 0.5), player.getZ() - (approach.getZ() + 0.5)) <= 1.0
            && Math.abs(player.getY() - approach.getY()) < 1.5;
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
   private static enum Phase {
      IDLE,
      TRAVEL,
      REACH_AIM,
      CHANNEL,
      DONE;
   }
}
