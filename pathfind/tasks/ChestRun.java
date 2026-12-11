package com.notmeower.client.pathfind.tasks;

import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.pathfind.Pathfinder;
import com.notmeower.client.pathfind.Pathfinder.Config;
import com.notmeower.client.pathfind.render.PathDebug;
import com.notmeower.client.pathfind.search.AStar;
import com.notmeower.client.pathfind.tasks.Containers.Sweep;
import com.notmeower.client.pathfind.walk.PathAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResult.Success;
import net.minecraft.world.InteractionResult.SwingSource;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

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
public final class ChestRun {
   private static final int REACH_TIMEOUT = 60;
   private static final int SCREEN_TIMEOUT = 40;
   private static final int READ_TICKS = 8;
   private static final int OPEN_COOLDOWN = 5;
   private static final int MAX_ATTEMPTS = 3;
   private static final int DOOR_OPENS_PER_CHEST = 6;
   private static final double REACH = 3.0;
   private static final double PICK_REACH = 1.5;
   private static boolean patrol;
   private static int rescanIn;
   private static final int STATE_TICKS = 20;
   private static final int STATE_CANDIDATES = 5;
   private static int stateIn;
   private static int lootTicks = 8;
   private static final int RESCAN_TICKS = 2;
   private static final int RETARGET_DWELL = 10;
   private static ChestRun.Phase phase = ChestRun.Phase.IDLE;
   private static final Set<BlockPos> done = new HashSet();
   private static int dwell;
   private static BlockPos current;
   private static int phaseTicks;
   private static int attempts;
   private static boolean doorPending;
   private static int doorOpens;
   private static int cooldown;
   private static int openedCount;
   private static int foundCount;
   private static int failedCount;
   private static String failure;
   private static boolean chestsOnly;
   private static final int BLOCK_SWEEP_TICKS = 20;
   private static List<BlockPos> liveTargets = List.of();
   private static int liveFor = Integer.MIN_VALUE;
   private static int liveAt;
   private static boolean liveBlocks;
   private static boolean liveChestsOnly;
   private static final double[] AIM_FRACTIONS = new double[]{0.92, 0.75, 0.58, 0.42, 0.25, 0.1};
   private static final int AIM_FRACTION_TICKS = 5;
   private static int aimFraction;

   private ChestRun() {
   }

   public static boolean start() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      reset();
      if (player == null) {
         failure = "join a world first";
         return false;
      } else {
         rescanIn = 2;
         if (candidates(player).isEmpty()) {
            failure = "no containers in sight";
            phase = ChestRun.Phase.DONE;
            return false;
         } else {
            phase = ChestRun.Phase.TRAVEL;
            return true;
         }
      }
   }

   public static void stop() {
      Pathfinder.stop();
      reset();
   }

   public static void setLootTicks(int ticks) {
      lootTicks = Math.max(8, ticks);
   }

   public static void setChestsOnly(boolean only) {
      chestsOnly = only;
   }

   public static boolean patrol() {
      start();
      patrol = true;
      failure = null;
      phase = ChestRun.Phase.TRAVEL;
      rescanIn = 2;
      return true;
   }

   public static boolean patrolling() {
      return patrol;
   }

   private static void reset() {
      phase = ChestRun.Phase.IDLE;
      patrol = false;
      rescanIn = 0;
      stateIn = 0;
      done.clear();
      liveFor = Integer.MIN_VALUE;
      liveTargets = List.of();
      AStar.forgetSoreSpots();
      dwell = 0;
      current = null;
      phaseTicks = 0;
      attempts = 0;
      cooldown = 0;
      openedCount = 0;
      foundCount = 0;
      failedCount = 0;
      failure = null;
   }

   public static boolean active() {
      return phase != ChestRun.Phase.IDLE && phase != ChestRun.Phase.DONE;
   }

   public static int opened() {
      return openedCount;
   }

   public static int found() {
      return foundCount;
   }

   public static int failed() {
      return failedCount;
   }

   public static String failure() {
      return failure;
   }

   public static BlockPos target() {
      return current;
   }

   public static void tick(Config config) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && active()) {
         if (cooldown > 0) {
            cooldown--;
         }

         if (dwell > 0) {
            dwell--;
         }

         phaseTicks++;
         switch (phase) {
            case TRAVEL:
               travel(mc, player, config);
               break;
            case REACH_AIM:
               reachAim(mc, player);
               break;
            case WAIT_SCREEN:
               waitScreen(mc, player);
               break;
            case READ:
               read(mc, player);
         }
      }
   }

   private static void travel(Minecraft mc, LocalPlayer player, Config config) {
      if (--rescanIn <= 0) {
         rescanIn = 2;
         if (--stateIn <= 0) {
            stateIn = 20;
            dumpState(player.blockPosition());
         }

         if (retarget(player, config)) {
            return;
         }
      }

      if (current == null) {
         if (!nextTarget(player, config)) {
            if (!patrol) {
               phase = ChestRun.Phase.DONE;
            }

            PathAim.clear();
            return;
         }

         if (withinReach(player, current)) {
            Pathfinder.stop();
            enter(ChestRun.Phase.REACH_AIM);
            return;
         }

         if (!Pathfinder.active() && !Pathfinder.goTo(current, config) && !openTheWay()) {
            abandon("no route: " + Pathfinder.failure());
            return;
         }
      }

      if (doorPending && !DoorRun.active()) {
         doorPending = false;
         if (!Pathfinder.active() && !Pathfinder.goTo(current, config)) {
            abandon("no route after opening a door: " + Pathfinder.failure());
            return;
         }
      }

      if (Pathfinder.active()) {
         Pathfinder.tick(config);
         if (withinReach(player, current)) {
            Pathfinder.stop();
            enter(ChestRun.Phase.REACH_AIM);
         }
      } else {
         if (withinReach(player, current)) {
            enter(ChestRun.Phase.REACH_AIM);
         } else if (!openTheWay()) {
            abandon(Pathfinder.arrived() ? "arrived but out of reach" : "route ended early");
         }
      }
   }

   private static boolean retarget(LocalPlayer player, Config config) {
      if (current != null && !doorPending && !DoorRun.active() && dwell <= 0) {
         List<BlockPos> candidates = candidates(player);
         if (candidates.isEmpty()) {
            return false;
         } else {
            dwell = 10;
            BlockPos previous = current;
            BlockPos best = Pathfinder.goToNearest(candidates, 1.5, current, config, true);
            if (best != null && !best.equals(previous)) {
               PathDebug.event(
                  String.format(
                     Locale.ROOT,
                     "loot retarget: %s is a shorter WALK than %s (%.1fm vs %.1fm away in a straight line — the line is not the walk) — switching",
                     best.toShortString(),
                     previous.toShortString(),
                     Math.sqrt(best.distSqr(player.blockPosition())),
                     Math.sqrt(previous.distSqr(player.blockPosition()))
                  )
               );
               current = best;
               attempts = 0;
               doorOpens = 0;
               doorPending = false;
               if (!Pathfinder.active() && !openTheWay()) {
                  abandon("no route to the nearer container: " + Pathfinder.failure());
               }

               return true;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static boolean openTheWay() {
      if (current == null || doorPending || doorOpens >= 6) {
         return false;
      } else if (!Autopilot.openRouteDoor()) {
         return false;
      } else {
         doorOpens++;
         doorPending = true;
         return true;
      }
   }

   private static void reachAim(Minecraft mc, LocalPlayer player) {
      aimFraction = phaseTicks / 5;
      aimAt(player, current);
      if (phaseTicks > 60) {
         abandon("never got the crosshair onto it");
      } else if (cooldown <= 0) {
         if (tryOpen(mc, player, current)) {
            attempts++;
            cooldown = 5;
            enter(ChestRun.Phase.WAIT_SCREEN);
         }
      }
   }

   private static void waitScreen(Minecraft mc, LocalPlayer player) {
      if (mc.screen instanceof AbstractContainerScreen) {
         openedCount++;
         done.add(current);
         enter(ChestRun.Phase.READ);
      } else {
         if (phaseTicks > 40) {
            if (attempts >= 3) {
               abandon("opened " + attempts + " times, no container screen");
            } else {
               enter(ChestRun.Phase.REACH_AIM);
            }
         }
      }
   }

   private static void read(Minecraft mc, LocalPlayer player) {
      if (!(mc.screen instanceof AbstractContainerScreen)) {
         current = null;
         enter(ChestRun.Phase.TRAVEL);
      } else if (phaseTicks >= lootTicks) {
         player.closeContainer();
         current = null;
         enter(ChestRun.Phase.TRAVEL);
      }
   }

   private static List<BlockPos> candidates(LocalPlayer player) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return List.of();
      } else {
         List<BlockPos> live = liveTargets(mc.level, player);
         List<BlockPos> out = new ArrayList(live.size());

         for (BlockPos pos : live) {
            if (!done.contains(pos)) {
               out.add(pos);
            }
         }

         foundCount = out.size() + done.size();
         return out;
      }
   }

   private static List<BlockPos> liveTargets(ClientLevel level, LocalPlayer player) {
      int age = player.tickCount - liveAt;
      boolean fresh = liveFor == player.getId() && liveChestsOnly == chestsOnly && age >= 0 && age < (liveBlocks ? 20 : 1);
      if (!fresh) {
         Sweep sweep = Containers.sweep(level, player, player.blockPosition(), chestsOnly);
         liveTargets = sweep.targets();
         liveBlocks = sweep.blockEntities();
         liveFor = player.getId();
         liveAt = player.tickCount;
         liveChestsOnly = chestsOnly;
      }

      return liveTargets;
   }

   private static void dumpState(BlockPos self) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         List<BlockPos> near = new ArrayList(candidates(player));
         if (current != null || !near.isEmpty()) {
            near.sort(Comparator.comparingDouble(p -> p.distSqr(self)));
            StringBuilder sb = new StringBuilder(
               String.format(
                  Locale.ROOT,
                  "loot state: %s | target %s%s | in sight %d, opened %d | nearest ",
                  phase,
                  current == null ? "none" : current.toShortString(),
                  current == null ? "" : String.format(Locale.ROOT, " (%.1fm)", Math.sqrt(current.distSqr(self))),
                  near.size(),
                  done.size()
               )
            );
            int shown = 0;

            for (BlockPos pos : near) {
               if (shown >= 5) {
                  break;
               }

               sb.append(shown == 0 ? "" : ", ")
                  .append(String.format(Locale.ROOT, "%s %.1fm%s", pos.toShortString(), Math.sqrt(pos.distSqr(self)), pos.equals(current) ? "*" : ""));
               shown++;
            }

            if (shown == 0) {
               sb.append("none");
            }

            PathDebug.event(sb.toString());
         }
      }
   }

   private static boolean nextTarget(LocalPlayer player, Config config) {
      List<BlockPos> candidates = candidates(player);
      if (candidates.isEmpty()) {
         return false;
      } else {
         BlockPos best = Pathfinder.goToNearest(candidates, 1.5, null, config, true);
         if (best == null) {
            best = (BlockPos)candidates.get(0);
            double bestD = best.distSqr(player.blockPosition());

            for (BlockPos pos : candidates) {
               double d = pos.distSqr(player.blockPosition());
               if (d < bestD) {
                  bestD = d;
                  best = pos;
               }
            }
         }

         current = best;
         attempts = 0;
         doorOpens = 0;
         doorPending = false;
         return true;
      }
   }

   private static void abandon(String why) {
      failure = why;
      failedCount++;
      if (current != null) {
         done.add(current);
      }

      Pathfinder.stop();
      current = null;
      enter(ChestRun.Phase.TRAVEL);
   }

   private static void enter(ChestRun.Phase next) {
      if (next != phase) {
         PathDebug.event(String.format("loot phase %s -> %s%s", phase, next, current == null ? "" : " for " + current.toShortString()));
      }

      phase = next;
      phaseTicks = 0;
   }

   private static boolean withinReach(LocalPlayer player, BlockPos pos) {
      return player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= 9.0 && canSee(player, pos);
   }

   private static boolean canSee(LocalPlayer player, BlockPos pos) {
      Vec3 eye = player.getEyePosition();
      Interaction entity = player.level() instanceof ClientLevel level ? Containers.interactionAt(level, pos) : null;
      AABB box = entity != null ? entity.getBoundingBox() : null;
      if (box == null) {
         return clear(player, eye, Vec3.atCenterOf(pos), pos, null);
      } else {
         Vec3 centre = box.getCenter();
         Vec3 top = new Vec3(centre.x, box.minY + (box.maxY - box.minY) * AIM_FRACTIONS[0], centre.z);
         return clear(player, eye, top, pos, box) || clear(player, eye, centre, pos, box);
      }
   }

   private static boolean clear(LocalPlayer player, Vec3 eye, Vec3 at, BlockPos pos, AABB box) {
      BlockHitResult hit = player.level().clip(new ClipContext(eye, at, Block.COLLIDER, Fluid.NONE, player));
      return hit.getType() != Type.MISS && !hit.getBlockPos().equals(pos) ? box != null && box.inflate(0.5).contains(hit.getLocation()) : true;
   }

   private static void aimAt(LocalPlayer player, BlockPos pos) {
      Vec3 eye = player.getEyePosition();
      Interaction entity = player.level() instanceof ClientLevel level ? Containers.interactionAt(level, pos) : null;
      Vec3 centre;
      if (entity != null) {
         AABB box = entity.getBoundingBox();
         double f = AIM_FRACTIONS[Math.min(aimFraction, AIM_FRACTIONS.length - 1)];
         centre = new Vec3(box.getCenter().x, box.minY + (box.maxY - box.minY) * f, box.getCenter().z);
      } else {
         centre = Vec3.atCenterOf(pos);
      }

      double dx = centre.x - eye.x;
      double dy = centre.y - eye.y;
      double dz = centre.z - eye.z;
      double flat = Math.sqrt(dx * dx + dz * dz);
      PathAim.aim((float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0), (float)(-Math.toDegrees(Math.atan2(dy, Math.max(flat, 1.0E-4)))));
   }

   private static boolean tryOpen(Minecraft mc, LocalPlayer player, BlockPos pos) {
      if (mc.gameMode != null && !player.isHandsBusy()) {
         if (mc.hitResult instanceof EntityHitResult entityHit) {
            Interaction wanted = mc.level == null ? null : Containers.interactionAt(mc.level, pos);
            return wanted != null && entityHit.getEntity() == wanted
               ? succeeded(player, mc.gameMode.interact(player, entityHit.getEntity(), entityHit, InteractionHand.MAIN_HAND))
               : false;
         } else {
            return mc.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK && hit.getBlockPos().equals(pos)
               ? succeeded(player, mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit))
               : false;
         }
      } else {
         return false;
      }
   }

   private static boolean succeeded(LocalPlayer player, InteractionResult result) {
      if (result instanceof Success success) {
         if (success.swingSource() == SwingSource.CLIENT) {
            player.swing(InteractionHand.MAIN_HAND);
         }

         return true;
      } else {
         return false;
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
   private static enum Phase {
      IDLE,
      TRAVEL,
      REACH_AIM,
      WAIT_SCREEN,
      READ,
      DONE;
   }
}
