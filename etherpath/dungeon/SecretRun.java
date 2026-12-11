package com.notmeower.client.etherpath.dungeon;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.dungeon.SecretRun.1;
import com.notmeower.client.etherpath.graph.EtherGeometry;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.GraphCache;
import com.notmeower.client.etherpath.graph.RoomGraphs;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.etherpath.nav.NavPlanner$Result;
import com.notmeower.client.etherpath.plan.EtherPathfinder;
import com.notmeower.client.etherpath.plan.InteractPlanner;
import com.notmeower.client.etherpath.plan.InteractRoute;
import com.notmeower.client.etherpath.plan.InteractTarget;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.ResolvedCluster;
import com.notmeower.client.etherpath.plan.TargetType;
import com.notmeower.client.etherpath.plan.EtherPathfinder.Options;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.BlockView;
import com.notmeower.client.etherpath.world.LevelView;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.pathfind.tasks.Containers;
import com.notmeower.client.pathfind.walk.PathAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResult.Success;
import net.minecraft.world.InteractionResult.SwingSource;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SkullBlock;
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
public final class SecretRun {
   private static final int REACH_TIMEOUT = 60;
   private static final int SCREEN_TIMEOUT = 40;
   private static final int READ_TICKS = 8;
   private static final int OPEN_COOLDOWN = 5;
   private static final int MAX_ATTEMPTS = 3;
   private static final double[] AIM_FRACTIONS = new double[]{0.92, 0.75, 0.58, 0.42, 0.25, 0.1};
   private static final int AIM_FRACTION_TICKS = 5;
   private static final int RESCAN_TICKS = 20;
   private static final int GRAPH_TIMEOUT_TICKS = 400;
   private static final int SWEEP_ABOVE = 14;
   private static final int SWEEP_BELOW = 2;
   private static final int LOOSE_RADIUS = 24;
   private static final int LOOSE_BELOW = 6;
   private static final int LOOSE_ABOVE = 12;
   private static final double REACH_MARGIN = 0.75;
   private static final double MIN_REACH = 1.5;
   private static final int PLAN_TIMEOUT_TICKS = 600;
   private static SecretRun.Phase phase = SecretRun.Phase.IDLE;
   private static SecretRun.Open open = SecretRun.Open.AIM;
   private static final Set<BlockPos> done = new HashSet();
   private static ResolvedCluster stop;
   private static int targetIndex;
   private static BlockPos opening;
   private static TargetType openingType = TargetType.CHEST;
   private static int openTicks;
   private static int attempts;
   private static int cooldown;
   private static int aimFraction;
   private static int rescanIn;
   private static int waited;
   private static boolean patrol;
   private static int opened;
   private static int missed;
   private static String failure;
   private static Runnable onDone;
   private static int lootTicks = 8;
   private static int planTicket = -1;
   public static boolean blockSecrets = true;
   public static boolean leversFirst = true;

   private static double pullIn(double reach) {
      return Math.max(1.5, reach - 0.75);
   }

   private SecretRun() {
   }

   public static boolean running() {
      return phase != SecretRun.Phase.IDLE;
   }

   public static void setLootTicks(int ticks) {
      lootTicks = Math.max(8, ticks);
   }

   public static String failure() {
      return failure;
   }

   public static int opened() {
      return opened;
   }

   public static int missed() {
      return missed;
   }

   public static String describe() {
      if (phase == SecretRun.Phase.IDLE) {
         return "idle";
      } else {
         String tally = opened + " done, " + missed + " missed";
         if (opening != null) {
            return "opening " + opening.toShortString() + " (" + open + "), " + tally;
         } else if (RouteRunner.running()) {
            return "warping, " + tally;
         } else {
            return phase == SecretRun.Phase.PLANNING ? "planning, " + tally : (patrol ? "watching for secrets, " : "looking, ") + tally;
         }
      }
   }

   public static String start(boolean keepGoing, Runnable done) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!(minecraft.level instanceof ClientLevel) || minecraft.player == null) {
         return "not in a world";
      } else if (!running() && !RouteRunner.running() && !CrossRoomRun.running()) {
         reset();
         patrol = keepGoing;
         onDone = done;
         phase = SecretRun.Phase.LOOKING;
         TargetType.override(TargetType.CHEST, pullIn(minecraft.player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE)));
         double blocks = pullIn(minecraft.player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE));
         TargetType.override(TargetType.LEVER, blocks);
         TargetType.override(TargetType.SKULL, blocks);
         Logger.info("secret run start, patrol=" + keepGoing);
         return null;
      } else {
         return "already going somewhere";
      }
   }

   public static void cancel() {
      NavPlanner.cancel(planTicket);
      planTicket = -1;
      RouteRunner.cancel();
      reset();
   }

   private static void reset() {
      phase = SecretRun.Phase.IDLE;
      open = SecretRun.Open.AIM;
      done.clear();
      stop = null;
      opening = null;
      targetIndex = 0;
      openTicks = 0;
      attempts = 0;
      cooldown = 0;
      aimFraction = 0;
      rescanIn = 0;
      waited = 0;
      opened = 0;
      missed = 0;
      patrol = false;
      onDone = null;
      failure = null;
      PathAim.clear();
      TargetType.override(TargetType.CHEST, null);
      TargetType.override(TargetType.LEVER, null);
      TargetType.override(TargetType.SKULL, null);
   }

   public static void tick() {
      if (phase != SecretRun.Phase.IDLE) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self != null) {
            ClientLevel routeFailure = minecraft.level;
            if (routeFailure instanceof ClientLevel) {
               if (stop != null) {
                  work(minecraft, self, routeFailure);
               }

               if (RouteRunner.running()) {
                  RouteRunner.tick();
                  return;
               }

               if (phase == SecretRun.Phase.PLANNING) {
                  if (++waited > 600) {
                     abort("the loot route took too long to plan");
                  }

                  return;
               }

               if (phase == SecretRun.Phase.RUNNING) {
                  String routeFailurex = RouteRunner.failure();
                  if (routeFailurex != null) {
                     abort(routeFailurex);
                     return;
                  }

                  if (!patrol) {
                     finish();
                     return;
                  }

                  phase = SecretRun.Phase.LOOKING;
                  waited = 0;
               }

               if (++waited > 400 && !patrol) {
                  abort("this room's warps weren't ready in time");
                  return;
               }

               if (rescanIn > 0) {
                  rescanIn--;
                  return;
               }

               plan(self, routeFailure);
               return;
            }
         }

         abort("no world");
      }
   }

   private static void plan(LocalPlayer self, ClientLevel level) {
      rescanIn = 20;
      BlockPos standing = self.blockPosition().below();
      Room room = DungeonScanner.current();
      boolean inRoom = room != null && room.located();
      EtherGraph graph;
      WorldSlab slab;
      if (inRoom) {
         graph = RoomGraphs.graph(room);
         slab = RoomGraphs.slab(room);
         if (graph == null || slab == null) {
            RoomGraphs.ensure(room);
            rescanIn = 2;
            return;
         }
      } else {
         graph = GraphCache.graph(standing);
         slab = GraphCache.slab(standing);
         if (graph == null || slab == null) {
            GraphCache.ensure(standing, 24, 6, 12, false, Math.max(1, 2));
            rescanIn = 2;
            return;
         }
      }

      List<InteractTarget> wanted = discover(level, self, inRoom ? room : null, standing);
      if (wanted.isEmpty()) {
         if (!patrol) {
            finish();
         }
      } else if (NavPlanner.busy()) {
         rescanIn = 2;
      } else {
         Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
         phase = SecretRun.Phase.PLANNING;
         waited = 0;
         planTicket = NavPlanner.submit(() -> NavPlanner$Result.of(steps(graph, slab, standing, eye, wanted)), found -> planned(found, standing, wanted));
      }
   }

   private static void planned(NavPlanner$Result found, BlockPos plannedFrom, List<InteractTarget> wanted) {
      planTicket = -1;
      Minecraft minecraft = Minecraft.getInstance();
      if (phase == SecretRun.Phase.PLANNING && minecraft.player != null) {
         ClientLevel work = minecraft.level;
         if (work instanceof ClientLevel) {
            if (found.failure() != null) {
               abort(found.failure());
               return;
            }

            phase = SecretRun.Phase.LOOKING;
            waited = 0;
            if (!minecraft.player.blockPosition().below().equals(plannedFrom)) {
               rescanIn = 0;
               return;
            }

            List<PathStep> workx = found.steps();
            if (workx.isEmpty()) {
               if (!patrol) {
                  finish();
               }

               return;
            }

            if (!RouteRunner.start(workx, LevelView.of(work, false), SecretRun::arrived, () -> {})) {
               abort("something else was already running");
               return;
            }

            long stops = workx.stream().filter(step -> step.action() == Action.INTERACT).count();
            Logger.info("secret run planned, targets=" + describe(wanted) + ", stops=" + stops + ", steps=" + workx.size());
            phase = SecretRun.Phase.RUNNING;
            waited = 0;
            return;
         }
      }
   }

   private static List<InteractTarget> discover(ClientLevel level, LocalPlayer self, Room room, BlockPos standing) {
      List<InteractTarget> levers = new ArrayList();
      List<InteractTarget> rest = new ArrayList();

      for (BlockPos at : Containers.lootTargets(level, self, standing)) {
         if (!done.contains(at)) {
            rest.add(InteractTarget.of(at, TargetType.CHEST));
         }
      }

      if (blockSecrets) {
         sweep(level, room, standing, levers, rest);
      }

      if (!leversFirst) {
         rest.addAll(levers);
         return rest;
      } else {
         List<InteractTarget> all = new ArrayList(levers);
         all.addAll(rest);
         return all;
      }
   }

   private static void sweep(ClientLevel level, Room room, BlockPos standing, List<InteractTarget> levers, List<InteractTarget> rest) {
      MutableBlockPos cursor = new MutableBlockPos();

      for (int[] box : sweepBoxes(room, standing)) {
         for (int x = box[0]; x <= box[3]; x++) {
            for (int z = box[2]; z <= box[5]; z++) {
               if (WorldSlab.chunkLoaded(level, x, z)) {
                  for (int y = box[1]; y <= box[4]; y++) {
                     cursor.set(x, y, z);
                     Block block = level.getBlockState(cursor).getBlock();
                     boolean lever = block instanceof LeverBlock;
                     if (lever || block instanceof SkullBlock) {
                        BlockPos at = cursor.immutable();
                        if (!done.contains(at) && (lever || Secrets.isSecretHead(at))) {
                           (lever ? levers : rest).add(InteractTarget.of(at, lever ? TargetType.LEVER : TargetType.SKULL));
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static List<int[]> sweepBoxes(Room room, BlockPos standing) {
      List<int[]> boxes = new ArrayList();
      if (room != null && room.located()) {
         int floor = 69;

         for (BlockPos cell : room.cells()) {
            BlockPos centre = DungeonScanner.cellCentre(cell.getX(), cell.getZ());
            boxes.add(new int[]{centre.getX() - 16, floor - 2, centre.getZ() - 16, centre.getX() + 16, floor + 14, centre.getZ() + 16});
         }

         return boxes;
      } else {
         boxes.add(new int[]{standing.getX() - 24, standing.getY() - 6, standing.getZ() - 24, standing.getX() + 24, standing.getY() + 12, standing.getZ() + 24});
         return boxes;
      }
   }

   private static String describe(List<InteractTarget> targets) {
      EnumMap<TargetType, Integer> counts = new EnumMap(TargetType.class);

      for (InteractTarget target : targets) {
         counts.merge(target.type(), 1, Integer::sum);
      }

      return counts.isEmpty() ? "none" : counts.toString();
   }

   static List<PathStep> steps(EtherGraph graph, BlockView view, BlockPos standing, List<InteractTarget> wanted) {
      return steps(graph, view, standing, EtherGeometry.eyeOn(view, standing), wanted);
   }

   static List<PathStep> steps(EtherGraph graph, BlockView view, BlockPos standing, Vec3 eye, List<InteractTarget> wanted) {
      List<InteractTarget> targets = InteractPlanner.reachableAmong(graph, view, wanted);
      if (targets.isEmpty()) {
         return List.of();
      } else {
         InteractRoute route = InteractPlanner.plan(graph, view, targets);
         if (!route.isEmpty() && route.entry() != null) {
            List<PathStep> steps = new ArrayList();
            if (!standing.equals(route.entry())) {
               List<PathStep> approach = EtherPathfinder.findFrom(graph, view, eye, standing, route.entry(), Options.DEFAULT);
               if (approach.isEmpty()) {
                  return List.of();
               }

               steps.addAll(approach);
            }

            steps.addAll(route.steps());
            return steps;
         } else {
            return List.of();
         }
      }
   }

   private static void arrived(PathStep step) {
      stop = step.cluster();
      targetIndex = 0;
      RouteRunner.hold();
      beginTarget();
   }

   private static boolean arrivalIsEnough(TargetType type) {
      return type == TargetType.ITEM || type == TargetType.FORCE;
   }

   private static boolean expectsScreen(TargetType type) {
      return type == TargetType.CHEST;
   }

   private static void beginTarget() {
      while (stop != null && targetIndex < stop.targets().size()) {
         InteractTarget target = (InteractTarget)stop.targets().get(targetIndex);
         if (done.contains(target.pos())) {
            targetIndex++;
         } else {
            if (!arrivalIsEnough(target.type())) {
               opening = target.pos();
               openingType = target.type();
               open = SecretRun.Open.AIM;
               openTicks = 0;
               attempts = 0;
               cooldown = 0;
               aimFraction = 0;
               return;
            }

            done.add(target.pos());
            opened++;
            targetIndex++;
         }
      }

      stop = null;
      opening = null;
      PathAim.clear();
      RouteRunner.release();
   }

   private static void next() {
      targetIndex++;
      beginTarget();
   }

   private static void writeOff(String why) {
      LocalPlayer self = Minecraft.getInstance().player;
      String from = self == null ? "?" : String.format(Locale.ROOT, "%.2f", self.getEyePosition().distanceTo(Vec3.atCenterOf(opening)));
      Logger.warn("secret run skipped " + openingType + " at " + opening.toShortString() + " after " + attempts + " click(s), eye " + from + " away: " + why);
      done.add(opening);
      missed++;
      next();
   }

   private static void work(Minecraft minecraft, LocalPlayer self, ClientLevel level) {
      if (opening == null) {
         beginTarget();
      } else {
         openTicks++;
         if (cooldown > 0) {
            cooldown--;
         }

         switch (open) {
            case AIM:
               aimAndOpen(minecraft, self, level);
               break;
            case SCREEN:
               waitScreen(minecraft);
               break;
            case READ:
               read(minecraft, self);
         }
      }
   }

   private static void aimAndOpen(Minecraft minecraft, LocalPlayer self, ClientLevel level) {
      Interaction entity = openingType == TargetType.CHEST ? Containers.interactionAt(level, opening) : null;
      if (entity == null && !stillThere(level)) {
         done.add(opening);
         next();
      } else {
         aimFraction = openTicks / 5;
         aim(self, entity);
         if (openTicks > 60) {
            writeOff("never got the crosshair onto it");
         } else if (cooldown <= 0 && click(minecraft, self, entity)) {
            attempts++;
            cooldown = 5;
            openTicks = 0;
            if (expectsScreen(openingType)) {
               open = SecretRun.Open.SCREEN;
            } else {
               done.add(opening);
               opened++;
               next();
            }
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static boolean stillThere(ClientLevel level) {
      Block block = level.getBlockState(opening).getBlock();

      return switch (1.$SwitchMap$com$notmeower$client$etherpath$plan$TargetType[openingType.ordinal()]) {
         case 1 -> block instanceof LeverBlock;
         case 2 -> block instanceof SkullBlock;
         default -> Containers.isLootContainer(block);
      };
   }

   private static void waitScreen(Minecraft minecraft) {
      if (minecraft.screen instanceof AbstractContainerScreen) {
         opened++;
         done.add(opening);
         open = SecretRun.Open.READ;
         openTicks = 0;
      } else if (openTicks > 40) {
         if (attempts >= 3) {
            writeOff("clicked " + attempts + " times and no container screen came");
         } else {
            open = SecretRun.Open.AIM;
            openTicks = 0;
         }
      }
   }

   private static void read(Minecraft minecraft, LocalPlayer self) {
      if (!(minecraft.screen instanceof AbstractContainerScreen)) {
         next();
      } else if (openTicks >= lootTicks) {
         self.closeContainer();
         next();
      }
   }

   private static void aim(LocalPlayer self, Interaction entity) {
      Vec3 at;
      if (entity != null) {
         AABB box = entity.getBoundingBox();
         double fraction = AIM_FRACTIONS[Math.min(aimFraction, AIM_FRACTIONS.length - 1)];
         at = new Vec3(box.getCenter().x, box.minY + (box.maxY - box.minY) * fraction, box.getCenter().z);
      } else {
         at = Vec3.atCenterOf(opening);
      }

      Vec3 eye = self.getEyePosition();
      double dx = at.x - eye.x;
      double dy = at.y - eye.y;
      double dz = at.z - eye.z;
      double flat = Math.sqrt(dx * dx + dz * dz);
      PathAim.aim((float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0), (float)(-Math.toDegrees(Math.atan2(dy, Math.max(flat, 1.0E-4)))));
   }

   private static boolean click(Minecraft minecraft, LocalPlayer self, Interaction entity) {
      if (minecraft.gameMode == null || self.isHandsBusy()) {
         return false;
      } else if (entity != null) {
         return minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() == entity
            ? succeeded(self, minecraft.gameMode.interact(self, hit.getEntity(), hit, InteractionHand.MAIN_HAND))
            : false;
      } else {
         return minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK && hit.getBlockPos().equals(opening)
            ? succeeded(self, minecraft.gameMode.useItemOn(self, InteractionHand.MAIN_HAND, hit))
            : false;
      }
   }

   private static boolean succeeded(LocalPlayer self, InteractionResult result) {
      if (result instanceof Success success) {
         if (success.swingSource() == SwingSource.CLIENT) {
            self.swing(InteractionHand.MAIN_HAND);
         }

         return true;
      } else {
         return false;
      }
   }

   private static void abort(String reason) {
      Logger.warn("secret run stopped: " + reason);
      Runnable done = onDone;
      cancel();
      failure = reason;
      if (done != null) {
         done.run();
      }
   }

   private static void finish() {
      int got = opened;
      int lost = missed;
      Logger.info("secret run done, opened=" + got + ", missed=" + lost);
      Runnable done = onDone;
      cancel();
      opened = got;
      missed = lost;
      if (done != null) {
         done.run();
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
   private static enum Open {
      AIM,
      SCREEN,
      READ;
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
      LOOKING,
      PLANNING,
      RUNNING;
   }
}
