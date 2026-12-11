package com.notmeower.client.etherpath;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventBus;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.autoroute.PathPreview;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.autoroute.warp.Etherwarps$Classification;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.etherpath.WorldWarps.Cost;
import com.notmeower.client.etherpath.WorldWarps.Door;
import com.notmeower.client.etherpath.WorldWarps.Held;
import com.notmeower.client.etherpath.WorldWarps.Plan;
import com.notmeower.client.etherpath.WorldWarps.Region;
import com.notmeower.client.etherpath.WorldWarps.Steady;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun;
import com.notmeower.client.etherpath.dungeon.SecretRun;
import com.notmeower.client.etherpath.graph.EtherGeometry;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.EtherGraphBuilder;
import com.notmeower.client.etherpath.graph.EtherNodes;
import com.notmeower.client.etherpath.graph.GraphCache;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.etherpath.nav.NavPlanner$Result;
import com.notmeower.client.etherpath.plan.EtherPathfinder;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.EtherPathfinder.Options;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.LevelView;
import com.notmeower.client.etherpath.world.SlabGetter;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.rooms.RoomPlacement;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.utils.ChunkCache;
import com.notmeower.client.impl.utils.DeathTick;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.TickTasks;
import com.notmeower.client.impl.utils.DeathTick.Release;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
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
public final class WorldWarps {
   private static final int CORRIDOR = 32;
   private static final int WIDE_CORRIDOR = 96;
   private static final String NO_CHAIN = "couldn't find a way there from here";
   private static final String NO_CLOSER = "nothing from here gets any closer";
   private static int corridorRadius = 32;
   private static final int MIN_CORRIDOR = 8;
   public static volatile boolean slabLandings = true;
   private static final long MAX_SLAB_BLOCKS = 6000000L;
   private static final int NODE_BUDGET = 6000;
   private static final int MAX_STRIDE = 6;
   private static final int OVER_RANGE_RETRIES = 3;
   private static final double HEURISTIC_WEIGHT = 6.0;
   private static final int LANDING_SEARCH = 3;
   private static final int MAX_ATTEMPTS = 5;
   private static final int SETTLE_TICKS = 10;
   private static final int ARRIVE_SLACK = 1;
   private static final ExecutorService WARMER = Executors.newSingleThreadExecutor(
      Thread.ofPlatform().name("ashfall-warp-warm").daemon(true).priority(1).factory()
   );
   private static final WorldWarps.WarpPump LISTENER = new WorldWarps.WarpPump();
   private static boolean ours;
   private static int searchTicket = -1;
   private static volatile Cost cost;
   private static BlockPos going;
   private static BlockPos destination;
   private static int attempts;
   private static boolean approaching;
   private static int legs;
   private static final int MAX_TRIP_LEGS = 10;
   private static BlockPos lastStart;
   private static boolean verbose;
   private static String lastSaid;
   private static long lastSaidNanos;
   private static int swallowed;
   private static final long REPEAT_WINDOW_NANOS = 15000000000L;
   private static Consumer<Plan> onPlanned;
   private static Plan linked;
   private static Runnable onArrived;
   private static boolean quiet;
   private static boolean holdForDeathTick;
   private static Held held;
   private static Release release;
   private static boolean queueForDoors;
   private static List<Door> waitingDoors;
   private static String doorPhase;
   private static final int DOOR_WAIT_TICKS = 6000;
   private static boolean crouchHeld;
   private static final int HOLD_TICKS = 100;
   private static Plan flying;
   private static int flownTo;
   private static final int FLYING_COLOUR = -5022465;
   private static int trip;
   private static volatile double reach = 57.0;
   private static final double FALLBACK_REACH = 57.0;
   private static final Pattern UP_TO = Pattern.compile("up to (\\d+) blocks");
   private static String reachSource = "";
   private static final double EYE_SLOP = 0.03;
   private static final float AIM_SLOP = 0.05F;
   private static final int RISE = 48;
   private static final int MAX_LEG = 128;

   private WorldWarps() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static boolean running() {
      return ours;
   }

   public static int pumpHandlers() {
      return EventBus.handlerCount(WorldWarps.WarpPump.class);
   }

   public static boolean verbose() {
      return verbose;
   }

   public static String toggleVerbose() {
      verbose = !verbose;
      return verbose ? "debug messages on, you'll see timings and arrivals" : "debug messages off, failures still show";
   }

   private static void chatter(String message) {
      if (verbose) {
         Chat.send(message);
      }
   }

   private static void sayOnce(String message) {
      if (quiet) {
         Logger.info("world warp, quiet trip: " + message);
      } else {
         long now = System.nanoTime();
         if (message.equals(lastSaid) && now - lastSaidNanos < 15000000000L) {
            swallowed++;
            lastSaidNanos = now;
            Logger.info("world warp: (repeat " + swallowed + ") " + message);
         } else {
            flushSwallowed();
            lastSaid = message;
            lastSaidNanos = now;
            Chat.send(message);
         }
      }
   }

   private static void flushSwallowed() {
      if (swallowed > 0) {
         Logger.info("etherwarp repeats swallowed, count=" + swallowed + ", last=" + lastSaid);
         swallowed = 0;
      }
   }

   public static String start(BlockPos wanted) {
      return start(wanted, null);
   }

   public static String start(BlockPos wanted, Consumer<Plan> planned) {
      return start(wanted, planned, null);
   }

   public static String start(BlockPos wanted, Consumer<Plan> planned, Plan then) {
      if (ours) {
         return "already going somewhere, stop first";
      } else {
         holdForDeathTick = false;
         onArrived = null;
         return go(wanted, planned, then);
      }
   }

   public static String start(BlockPos wanted, Consumer<Plan> planned, boolean atDeathTickEnd, Runnable arrived) {
      return start(wanted, planned, atDeathTickEnd, false, arrived);
   }

   public static String start(BlockPos wanted, Consumer<Plan> planned, boolean atDeathTickEnd, boolean whenDoorsOpen, Runnable arrived) {
      if (ours) {
         return "already going somewhere, stop first";
      } else if (atDeathTickEnd && !whenDoorsOpen && DeathTick.ticksLeft() < 0) {
         return "dtend needs the death tick, which only counts in a dungeon clear";
      } else {
         holdForDeathTick = atDeathTickEnd;
         queueForDoors = whenDoorsOpen;
         onArrived = arrived;
         String refused = go(wanted, planned, null);
         if (refused != null) {
            holdForDeathTick = false;
            queueForDoors = false;
            onArrived = null;
         }

         return refused;
      }
   }

   private static String go(BlockPos wanted, Consumer<Plan> planned, Plan then) {
      quiet = false;
      linked = then;
      corridorRadius = 32;
      destination = wanted;
      attempts = 0;
      legs = 0;
      lastStart = null;
      onPlanned = planned;
      String refused = launch(wanted);
      if (refused != null) {
         onPlanned = null;
      }

      return refused;
   }

   public static void quiet() {
      quiet = true;
   }

   private static void tell(String message, boolean warn) {
      if (quiet) {
         Logger.info("world warp, quiet trip: " + message);
      } else if (warn) {
         Chat.warn(message);
      } else {
         Chat.send(message);
      }
   }

   private static boolean doorBlock(BlockState state) {
      return state.is(Blocks.INFESTED_CHISELED_STONE_BRICKS);
   }

   public static void show(Plan plan) {
      flying = plan;
      flownTo = 0;
   }

   public static String replay(Plan plan) {
      return replay(plan, null);
   }

   public static String replay(Plan plan, Runnable arrived) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (ours) {
         return "already going somewhere, stop first";
      } else if (self == null || !(minecraft.level instanceof ClientLevel)) {
         return "not in a world";
      } else if (RouteRunner.running() || SecretRun.running() || CrossRoomRun.running()) {
         return "already going somewhere, stop first";
      } else if (NavPlanner.busy()) {
         return "still working out the last route";
      } else if (EtherwarpHandler.wandSlot() == null) {
         return "no \"Aspect of the Void\" on the hotbar";
      } else if (!self.blockPosition().below().equals(plan.from())) {
         return "that route starts from " + plan.from().toShortString() + " and you are not on it";
      } else {
         destination = plan.landing();
         attempts = 1;
         legs = 1;
         approaching = false;
         lastStart = plan.from();
         onArrived = arrived;
         ours = true;
         going = plan.landing();
         cost = null;
         begin(plan.from(), plan.landing(), NavPlanner$Result.of(plan.steps()));
         return null;
      }
   }

   public static BlockPos target() {
      return destination;
   }

   private static String launch(BlockPos wanted) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         ClientLevel from = minecraft.level;
         if (from instanceof ClientLevel) {
            if (!RouteRunner.running() && !SecretRun.running() && !CrossRoomRun.running()) {
               if (NavPlanner.busy()) {
                  return "still working out the last route";
               }

               if (EtherwarpHandler.wandSlot() == null) {
                  return "no \"Aspect of the Void\" on the hotbar";
               }

               reach = wandReach(self);
               Vec3 fromx = self.position();
               BlockPos target = new BlockPos(wanted.getX(), Math.max(from.getMinY(), Math.min(from.getMaxY(), wanted.getY())), wanted.getZ());
               Region region = corridor(fromx, target, from.getMinY(), from.getMaxY(), corridorRadius);
               if (region == null) {
                  return String.format(
                     Locale.ROOT,
                     "%s is %.0f blocks away, that's too far to plan in one go (over the %d block limit)",
                     target.toShortString(),
                     fromx.distanceTo(Vec3.atCenterOf(target)),
                     6000000L
                  );
               }

               long started = System.nanoTime();
               WorldSlab slab = WorldSlab.copy(
                  from, region.minX() - 2, region.minY() - 2, region.minZ() - 2, region.maxX() + 3, region.maxY() + 3, region.maxZ() + 3
               );
               List<Door> doors = queueForDoors ? shutDoors(from, slab) : List.of();
               if (!doors.isEmpty()) {
                  openInCopy(slab, doors);
               }

               boolean loaded = from.getChunkSource().getChunk(wanted.getX() >> 4, wanted.getZ() >> 4, false) != null;
               BlockPos landing = loaded && region.holds(target) ? resolveLanding(slab, target) : null;
               Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
               BlockPos standing = self.blockPosition().below();
               ours = true;
               approaching = landing == null;
               going = landing == null ? target : landing;
               lastStart = standing;
               attempts++;
               legs++;
               cost = null;
               Etherwarps.range();
               searchTicket = NavPlanner.submit(() -> plan(slab, region, eye, standing, landing, target, started), found -> {
                  BlockPos end = endOf(found, landing == null ? target : landing);
                  approaching = !end.equals(landing);
                  boolean flyable = found.failure() == null && !found.steps().isEmpty();
                  if (queueForDoors && flyable) {
                     queueForDoors = false;
                     List<Door> crossed = crossed(found.steps(), doors);
                     if (!crossed.isEmpty()) {
                        holdForDoors(standing, end, found, crossed);
                        return;
                     }

                     Logger.info("etherwarp queue: the way crosses no shut Entrance door (" + doors.size() + " in the box), going now");
                  }

                  if (holdForDeathTick && flyable) {
                     holdUntilDeathTick(standing, end, found);
                  } else {
                     begin(standing, end, found);
                  }
               });
               return null;
            }

            return "already going somewhere, stop first";
         }
      }

      return "not in a world";
   }

   private static void holdUntilDeathTick(BlockPos standing, BlockPos end, NavPlanner$Result found) {
      LocalPlayer self = Minecraft.getInstance().player;
      holdForDeathTick = false;
      held = new Held(standing, end, found, self == null ? 0 : self.tickCount);
      release = new Release();
      PathfinderWarps.holdCrouch(true);
      crouchHeld = true;
      Logger.info("etherwarp plan held for the death tick, to=" + end.toShortString() + ", ticksLeft=" + DeathTick.ticksLeft());
   }

   private static void holdForDoors(BlockPos standing, BlockPos end, NavPlanner$Result found, List<Door> crossed) {
      LocalPlayer self = Minecraft.getInstance().player;
      held = new Held(standing, end, found, self == null ? 0 : self.tickCount);
      waitingDoors = crossed;
      doorPhase = null;
      release = holdForDeathTick ? new Release() : null;
      holdForDeathTick = false;
      PathfinderWarps.holdCrouch(true);
      crouchHeld = true;
      StringBuilder which = new StringBuilder();

      for (Door door : crossed) {
         which.append(which.length() == 0 ? "" : ", ").append(door.gap().toShortString()).append(" (").append(door.blocks().size()).append(" blocks)");
      }

      Logger.info(
         "etherwarp plan held for the door(s) "
            + which
            + ", to="
            + end.toShortString()
            + ", warps="
            + found.steps().stream().filter(step -> step.action() == Action.WARP).count()
      );
   }

   private static boolean doorsOpen(ClientLevel level, List<Door> doors, int tick) {
      int shut = 0;
      int barrier = 0;
      int open = 0;

      for (Door door : doors) {
         for (BlockPos pos : door.blocks()) {
            BlockState state = level.getBlockState(pos);
            if (doorBlock(state)) {
               shut++;
            } else if (state.is(Blocks.BARRIER)) {
               barrier++;
            } else {
               open++;
            }
         }
      }

      String phase = shut + "/" + barrier + "/" + open;
      if (!phase.equals(doorPhase)) {
         doorPhase = phase;
         Logger.info("etherwarp hold: the door is " + shut + " door block(s), " + barrier + " barrier(s), " + open + " open, tick " + tick);
      }

      return shut == 0 && barrier == 0;
   }

   private static List<Door> shutDoors(ClientLevel level, WorldSlab slab) {
      List<Door> out = new ArrayList();
      int maxX = slab.minX() + slab.sizeX() - 1;
      int maxZ = slab.minZ() + slab.sizeZ() - 1;
      MutableBlockPos cursor = new MutableBlockPos();

      for (int i = 0; i < 6; i++) {
         for (int j = 0; j < 6; j++) {
            int cx = RoomPlacement.centre(i);
            int cz = RoomPlacement.centre(j);

            for (BlockPos gap : new BlockPos[]{new BlockPos(cx + 16, 0, cz), new BlockPos(cx, 0, cz + 16)}) {
               if (gap.getX() >= slab.minX() && gap.getX() <= maxX && gap.getZ() >= slab.minZ() && gap.getZ() <= maxZ) {
                  List<BlockPos> blocks = new ArrayList();

                  for (int dx = -2; dx <= 2; dx++) {
                     for (int dz = -2; dz <= 2; dz++) {
                        for (int y = 68; y <= 73; y++) {
                           cursor.set(gap.getX() + dx, y, gap.getZ() + dz);
                           if (doorBlock(level.getBlockState(cursor))) {
                              blocks.add(cursor.immutable());
                           }
                        }
                     }
                  }

                  if (!blocks.isEmpty()) {
                     AABB box = new AABB((BlockPos)blocks.get(0));

                     for (BlockPos pos : blocks) {
                        box = box.minmax(new AABB(pos));
                     }

                     out.add(new Door(gap.atY(69), List.copyOf(blocks), box));
                  }
               }
            }
         }
      }

      return out;
   }

   private static void openInCopy(WorldSlab slab, List<Door> doors) {
      int air = Block.getId(Blocks.AIR.defaultBlockState());
      int[] ids = slab.ids();

      for (Door door : doors) {
         for (BlockPos pos : door.blocks()) {
            int rx = pos.getX() - slab.minX();
            int ry = pos.getY() - slab.minY();
            int rz = pos.getZ() - slab.minZ();
            if (rx >= 0 && ry >= 0 && rz >= 0 && rx < slab.sizeX() && ry < slab.sizeY() && rz < slab.sizeZ()) {
               ids[rx + ry * slab.sizeX() + rz * slab.sizeX() * slab.sizeY()] = air;
            }
         }
      }
   }

   private static List<Door> crossed(List<PathStep> steps, List<Door> doors) {
      List<Door> out = new ArrayList();

      for (PathStep step : steps) {
         if (step.action() == Action.WARP) {
            Vec3 eye = step.eye() != null ? step.eye() : new Vec3(step.from().getX() + 0.5, step.from().getY() + 1 + 1.27, step.from().getZ() + 0.5);

            for (Door door : doors) {
               AABB box = door.box().inflate(0.01);
               if (!out.contains(door) && (box.contains(eye) || box.clip(eye, step.at()).isPresent())) {
                  out.add(door);
               }
            }
         }
      }

      return out;
   }

   private static void flyHeld(LocalPlayer self, String why) {
      Held go = held;
      held = null;
      Logger.info("etherwarp hold released, " + why + ", waited " + (self.tickCount - go.since()) + " ticks");
      if (!self.blockPosition().below().equals(go.from())) {
         Logger.info(
            "etherwarp hold: moved off " + go.from().toShortString() + " while waiting, planning again from " + self.blockPosition().below().toShortString()
         );
         BlockPos wanted = destination;
         ours = false;
         going = null;
         String refused = launch(wanted);
         if (refused != null) {
            sayOnce("Etherwarp: " + refused);
            standDown();
         }
      } else {
         begin(go.from(), go.end(), go.found());
      }
   }

   private static void tickHeld(LocalPlayer self) {
      if (waitingDoors != null) {
         ClientLevel var2 = Minecraft.getInstance().level;
         if (!(var2 instanceof ClientLevel) || !doorsOpen(var2, waitingDoors, self.tickCount)) {
            if (self.tickCount - held.since() > 6000) {
               sayOnce("Etherwarp: the door didn't open, so nothing was sent.");
               standDown();
            }

            return;
         }

         Logger.info("etherwarp hold: the door is open after " + (self.tickCount - held.since()) + " ticks");
         waitingDoors = null;
         if (release == null) {
            flyHeld(self, "the door opened");
            return;
         }

         held = new Held(held.from(), held.end(), held.found(), self.tickCount);
      }

      int left = DeathTick.ticksLeft();
      if (left < 0) {
         Logger.info("etherwarp hold dropped, the death tick stopped counting");
         sayOnce("Etherwarp: left the clear before the death tick, so nothing was sent.");
         standDown();
      } else if (!release.due(left)) {
         if (self.tickCount - held.since() > 100) {
            sayOnce("Etherwarp: the death tick never came round, so nothing was sent.");
            standDown();
         }
      } else {
         flyHeld(self, "on the death tick, ticksLeft=" + left + " (mark " + release.lastMark() + ")");
      }
   }

   private static void forgetAlong(Vec3 from, Vec3 to) {
      double distance = from.distanceTo(to);
      int steps = (int)Math.ceil(distance / 8.0);
      long last = Long.MIN_VALUE;

      for (int i = 0; i <= steps; i++) {
         Vec3 at = from.lerp(to, steps == 0 ? 0.0 : (double)i / steps);
         int cx = Mth.floor(at.x) >> 4;
         int cz = Mth.floor(at.z) >> 4;
         long packed = (long)cx << 32 | cz & 4294967295L;
         if (packed != last) {
            last = packed;
            ChunkCache.forget(cx, cz);
         }
      }
   }

   private static BlockPos endOf(NavPlanner$Result found, BlockPos fallback) {
      List<PathStep> steps = found.steps();
      return steps.isEmpty() ? fallback : ((PathStep)steps.get(steps.size() - 1)).from();
   }

   public static String preview(BlockPos wanted, Consumer<Plan> onDone, Consumer<String> onFail) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         ClientLevel from = minecraft.level;
         if (from instanceof ClientLevel) {
            if (!ours && !RouteRunner.running() && !SecretRun.running() && !CrossRoomRun.running()) {
               if (NavPlanner.busy()) {
                  return "still working out the last route";
               }

               if (from.getChunkSource().getChunk(wanted.getX() >> 4, wanted.getZ() >> 4, false) == null) {
                  Logger.info("world warp refused, chunk not loaded at=" + wanted.toShortString());
                  return "that spot hasn't loaded yet, get closer";
               }

               Vec3 fromx = self.position();
               BlockPos target = new BlockPos(wanted.getX(), Math.max(from.getMinY(), Math.min(from.getMaxY(), wanted.getY())), wanted.getZ());
               Region region = corridor(fromx, target, from.getMinY(), from.getMaxY());
               if (region == null) {
                  return String.format(
                     Locale.ROOT, "%s is %.0f blocks away, that's too far to plan in one go", target.toShortString(), fromx.distanceTo(Vec3.atCenterOf(target))
                  );
               }

               long started = System.nanoTime();
               WorldSlab slab = WorldSlab.copy(
                  from, region.minX() - 2, region.minY() - 2, region.minZ() - 2, region.maxX() + 3, region.maxY() + 3, region.maxZ() + 3
               );
               BlockPos landing = resolveLanding(slab, target);
               if (landing == null) {
                  return "nothing to stand on within 3 blocks of " + target.toShortString();
               }

               Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
               BlockPos standing = self.blockPosition().below();
               Etherwarps.range();
               searchTicket = NavPlanner.submit(() -> plan(slab, region, eye, standing, landing, target, started), found -> {
                  if (found.failure() != null) {
                     onFail.accept(found.failure());
                  } else if (found.steps().isEmpty()) {
                     onFail.accept("no way there was found");
                  } else {
                     onDone.accept(new Plan(standing, landing, found.steps()));
                  }
               });
               return null;
            }

            return "already going somewhere, stop first";
         }
      }

      return "not in a world";
   }

   public static String previewFrom(BlockPos standing, BlockPos wanted, Collection<BlockPos> air, boolean wide, Consumer<Plan> onDone, Consumer<String> onFail) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         ClientLevel from = minecraft.level;
         if (from instanceof ClientLevel) {
            if (!ours && !RouteRunner.running() && !SecretRun.running() && !CrossRoomRun.running()) {
               if (NavPlanner.busy()) {
                  return "still working out the last route";
               }

               reach = wandReach(self);
               Vec3 fromx = new Vec3(standing.getX() + 0.5, standing.getY() + 1, standing.getZ() + 0.5);
               BlockPos target = new BlockPos(wanted.getX(), Math.max(from.getMinY(), Math.min(from.getMaxY(), wanted.getY())), wanted.getZ());
               Region region = corridor(fromx, target, from.getMinY(), from.getMaxY(), wide ? 96 : 32);
               if (region == null) {
                  return String.format(
                     Locale.ROOT, "%s is %.0f blocks away, that's too far to plan in one go", target.toShortString(), fromx.distanceTo(Vec3.atCenterOf(target))
                  );
               }

               long started = System.nanoTime();
               WorldSlab slab = WorldSlab.copy(
                  from, region.minX() - 2, region.minY() - 2, region.minZ() - 2, region.maxX() + 3, region.maxY() + 3, region.maxZ() + 3
               );
               int airId = Block.getId(Blocks.AIR.defaultBlockState());
               int[] ids = slab.ids();

               for (BlockPos pos : air) {
                  int rx = pos.getX() - slab.minX();
                  int ry = pos.getY() - slab.minY();
                  int rz = pos.getZ() - slab.minZ();
                  if (rx >= 0 && ry >= 0 && rz >= 0 && rx < slab.sizeX() && ry < slab.sizeY() && rz < slab.sizeZ()) {
                     ids[rx + ry * slab.sizeX() + rz * slab.sizeX() * slab.sizeY()] = airId;
                  }
               }

               boolean loaded = from.getChunkSource().getChunk(target.getX() >> 4, target.getZ() >> 4, false) != null;
               BlockPos landing = loaded && region.holds(target) ? resolveLanding(slab, target) : null;
               Vec3 eye = EtherGeometry.eyeOn(slab, standing);
               Etherwarps.range();
               searchTicket = NavPlanner.submit(() -> plan(slab, region, eye, standing, landing, target, started), found -> {
                  if (found.failure() != null) {
                     onFail.accept(found.failure());
                  } else if (found.steps().isEmpty()) {
                     onFail.accept("no way there was found");
                  } else {
                     onDone.accept(new Plan(standing, endOf(found, target), found.steps()));
                  }
               });
               return null;
            }

            return "already going somewhere, stop first";
         }
      }

      return "not in a world";
   }

   public static boolean narrow(String failure) {
      return failure != null && (failure.startsWith("couldn't find a way there from here") || failure.startsWith("nothing from here gets any closer"));
   }

   public static String stop() {
      if (!ours) {
         return "not going anywhere";
      } else {
         NavPlanner.cancel(searchTicket);
         searchTicket = -1;
         RouteRunner.cancel();
         standDown();
         return "stopped";
      }
   }

   private static void standDown() {
      quiet = false;
      trip++;
      linked = null;
      held = null;
      holdForDeathTick = false;
      queueForDoors = false;
      waitingDoors = null;
      doorPhase = null;
      release = null;
      onArrived = null;
      if (crouchHeld) {
         PathfinderWarps.holdCrouch(false);
         crouchHeld = false;
      }

      flushSwallowed();
      ours = false;
      going = null;
      destination = null;
      lastStart = null;
      attempts = 0;
      legs = 0;
      approaching = false;
      onPlanned = null;
   }

   public static String status() {
      Cost last = cost;
      String plan = last != null && Dev.on() ? describe(last) : null;
      if (!ours) {
         return plan == null ? "idle" : "idle, last plan " + plan;
      } else if (held != null) {
         return (waitingDoors != null ? "waiting for the door to open" : "waiting for the death tick") + " to warp to " + held.end().toShortString();
      } else {
         return last == null
            ? "planning" + (going == null ? "" : " a way to " + going.toShortString())
            : "warping to " + (going == null ? "?" : going.toShortString()) + (plan == null ? "" : ": " + plan);
      }
   }

   private static String describe(Cost last) {
      return "graph "
         + last.buildMillis()
         + " ms, search "
         + last.searchMillis()
         + " ms, "
         + last.kept()
         + " landings"
         + (last.stride() > 1 ? " at stride " + last.stride() : "")
         + (last.complete() ? "" : ", partial (chunks missing)")
         + (last.remembered() ? ", partly over remembered terrain" : "");
   }

   public static NavPlanner$Result plan(WorldSlab slab, Region region, Vec3 eye, BlockPos standing, BlockPos landing, BlockPos destination, long started) {
      boolean fellBack = false;
      List<BlockPos> found = inCorridor(slab, region, eye, destination, landing);
      int stride = 1;
      List<BlockPos> nodes = found;
      Set<BlockPos> anchor = landing == null ? Set.of() : Set.of(landing);

      while (nodes.size() > 6000 && stride < 6) {
         nodes = EtherNodes.thin(found, ++stride, anchor);
      }

      if (nodes.size() > 32768) {
         return NavPlanner$Result.failed(nodes.size() + " landings is too many to plan over, pick somewhere nearer");
      } else {
         EtherGraph graph = EtherGraphBuilder.lazy(slab, nodes, Set.of(), 0);
         long built = System.nanoTime();
         AtomicBoolean done = new AtomicBoolean();
         int cores = Runtime.getRuntime().availableProcessors();
         if (Math.min(cores, (nodes.size() + 192 - 1) / 192) < cores) {
            warm(graph, eye, landing == null ? destination : landing, done);
         }

         List<PathStep> steps;
         try {
            steps = search(graph, slab, eye, standing, landing, destination);
            if (steps.isEmpty() && landing != null) {
               steps = EtherPathfinder.findTowards(graph, slab, eye, standing, destination, Options.greedy(6.0).within(WorldWarps.reach));
               fellBack = !steps.isEmpty();
            }
         } finally {
            done.set(true);
         }

         double reach = Etherwarps.range();

         for (int searched = 0; searched < 3 && !steps.isEmpty(); searched++) {
            Set<BlockPos> overRange = new HashSet();

            for (PathStep step : steps) {
               if (step.action() == Action.WARP) {
                  Vec3 stepEye = step.eye() != null ? step.eye() : EtherGeometry.eyeOn(slab, step.from());
                  Aim aim = Etherwarps.aimAtPoint(stepEye, step.at());
                  BlockPos target = step.target();
                  if (!target.equals(Etherwarps.march(stepEye, Etherwarps.look(aim.yaw(), aim.pitch()), reach, target::equals))) {
                     overRange.add(target);
                  }
               }
            }

            if (overRange.isEmpty()) {
               break;
            }

            List<BlockPos> kept = new ArrayList(nodes.size());

            for (BlockPos node : nodes) {
               if (!overRange.contains(node) || node.equals(landing)) {
                  kept.add(node);
               }
            }

            if (kept.size() == nodes.size()) {
               break;
            }

            nodes = kept;
            graph = EtherGraphBuilder.lazy(slab, kept, Set.of(), 0);
            steps = search(graph, slab, eye, standing, landing, destination);
         }

         long searched = System.nanoTime();
         cost = new Cost(
            (built - started) / 1000000L,
            (searched - built) / 1000000L,
            found.size(),
            nodes.size(),
            stride,
            graph.rowsCast(),
            slab.complete(),
            slab.remembered()
         );
         if (steps.isEmpty()) {
            return NavPlanner$Result.failed(
               EtherPathfinder.blind(graph, slab, eye, standing)
                  ? "you can't see a single landing from here, step to the side"
                  : "couldn't find a way there from here"
            );
         } else {
            if (landing == null || fellBack) {
               BlockPos ended = ((PathStep)steps.get(steps.size() - 1)).from();
               double was = Vec3.atCenterOf(standing).distanceTo(Vec3.atCenterOf(destination));
               double now = Vec3.atCenterOf(ended).distanceTo(Vec3.atCenterOf(destination));
               if (now >= was - 1.0) {
                  Logger.info(
                     String.format(
                        Locale.ROOT,
                        "world warp plan got no closer, to=%s best=%s off=%.0f from=%.0f",
                        destination.toShortString(),
                        ended.toShortString(),
                        now,
                        was
                     )
                  );
                  return NavPlanner$Result.failed("nothing from here gets any closer. Move and ask again.");
               }
            }

            long digs = steps.stream().filter(stepx -> stepx.action() == Action.BREAK).count();
            return digs > 0L
               ? NavPlanner$Result.failed(
                  "the only way there needs " + digs + " block(s) mined out of the way, and this doesn't dig. Try somewhere closer or with a clearer line"
               )
               : NavPlanner$Result.of(steps);
         }
      }
   }

   private static List<PathStep> search(EtherGraph graph, WorldSlab slab, Vec3 eye, BlockPos standing, BlockPos landing, BlockPos destination) {
      Options options = Options.greedy(6.0).within(reach);
      BlockGetter view = SlabGetter.of(slab, slab.minY(), slab.sizeY());

      for (boolean strict : new boolean[]{true, false}) {
         BiPredicate<BlockPos, BlockPos> trusted = (from, to) -> flyable(view, standing, from, to, strict);
         List<PathStep> found = landing == null
            ? EtherPathfinder.findTowards(graph, slab, eye, standing, destination, options, trusted)
            : EtherPathfinder.findFrom(graph, slab, eye, standing, landing, options, trusted);
         if (!found.isEmpty()) {
            if (!strict) {
               Logger.info("world warp: no route without a knife-edge hop, planned with one");
            }

            return found;
         }
      }

      return List.of();
   }

   private static boolean flyable(BlockGetter view, BlockPos standing, BlockPos from, BlockPos to, boolean strict) {
      if (PathfinderWarps.refused(from, to)) {
         return false;
      } else {
         BlockPos support = Etherwarps.support(view, to);
         if (support == null) {
            return false;
         } else {
            Vec3 feet = new Vec3(from.getX() + 0.5, from.getY() + 1, from.getZ() + 0.5);
            Steady steady = steadyPointOn(view, feet, to, support.above(), from.equals(standing));
            return steady != null && (steady.robust() || !strict);
         }
      }
   }

   static List<BlockPos> inCorridor(WorldSlab slab, Region region, Vec3 eye, BlockPos towards) {
      return inCorridor(slab, region, eye, towards, towards);
   }

   static List<BlockPos> inCorridor(WorldSlab slab, Region region, Vec3 eye, BlockPos towards, BlockPos landing) {
      Etherwarps$Classification blocks = Etherwarps.classification();
      double radiusSq = (double)region.radius() * region.radius();
      double squash = (double)region.radius() / region.rise();
      Vec3 fromSquashed = new Vec3(eye.x, eye.y * squash, eye.z);
      double toX = towards.getX() + 0.5;
      double toY = (towards.getY() + 0.5) * squash;
      double toZ = towards.getZ() + 0.5;
      boolean slabs = slabLandings;
      return IntStream.rangeClosed(region.minY(), region.maxY())
         .parallel()
         .mapToObj(
            y -> {
               List<BlockPos> layer = new ArrayList();

               for (int z = region.minZ(); z <= region.maxZ(); z++) {
                  for (int x = region.minX(); x <= region.maxX(); x++) {
                     if (EtherNodes.isNode(slab, blocks, x, y, z, false)
                        && (
                           slabs
                              || !bottomSlab(slab.stateIdAt(x, y, z))
                              || landing != null && landing.getX() == x && landing.getY() == y && landing.getZ() == z
                        )
                        && distanceToSegmentSq(x + 0.5, (y + 0.5) * squash, z + 0.5, fromSquashed, toX, toY, toZ) <= radiusSq) {
                        layer.add(new BlockPos(x, y, z));
                     }
                  }
               }

               return layer;
            }
         )
         .flatMap(Collection::stream)
         .toList();
   }

   private static boolean bottomSlab(int id) {
      if (id < 0) {
         return false;
      } else {
         BlockState state = Block.stateById(id);
         return state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM;
      }
   }

   private static void warm(EtherGraph graph, Vec3 eye, BlockPos to, AtomicBoolean stop) {
      int count = graph.nodeCount();
      if (count != 0) {
         Integer[] order = new Integer[count];
         double[] along = new double[count];
         double dx = to.getX() + 0.5 - eye.x;
         double dy = to.getY() + 0.5 - eye.y;
         double dz = to.getZ() + 0.5 - eye.z;
         double lengthSq = Math.max(1.0E-9, dx * dx + dy * dy + dz * dz);

         for (int i = 0; i < count; i++) {
            order[i] = i;
            along[i] = ((graph.nodeX(i) + 0.5 - eye.x) * dx + (graph.nodeY(i) + 0.5 - eye.y) * dy + (graph.nodeZ(i) + 0.5 - eye.z) * dz) / lengthSq;
         }

         Arrays.sort(order, Comparator.comparingDouble(ix -> along[ix]));
         WARMER.execute(() -> NavPlanner.inPool(() -> {
            for (Integer node : order) {
               if (stop.get() || NavPlanner.abandoned()) {
                  return;
               }

               graph.edgeEnd(node);
            }
         }));
      }
   }

   private static void begin(BlockPos plannedFrom, BlockPos landing, NavPlanner$Result found) {
      Minecraft minecraft = Minecraft.getInstance();
      Cost last = cost;
      ClientLevel why = minecraft.level;
      if (why instanceof ClientLevel) {
         ClientLevel level = why;
         if (minecraft.player != null) {
            going = landing;
            if (!minecraft.player.blockPosition().below().equals(plannedFrom)) {
               Logger.info("etherwarp cancelled, the player moved off the planned start, from=" + plannedFrom.toShortString());
               tell("Etherwarp: you moved while the way was being worked out. Stand still and ask again.", true);
               standDown();
               return;
            }

            if (found.failure() == null
               || corridorRadius >= 96
               || !found.failure().startsWith("couldn't find a way there from here") && !found.failure().startsWith("nothing from here gets any closer")) {
               corridorRadius = 32;
               if (found.failure() == null && !found.steps().isEmpty()) {
                  ChunkCache.beginMemoryRead();

                  try {
                     fly(level, plannedFrom, landing, found, last);
                  } finally {
                     ChunkCache.endMemoryRead();
                  }

                  return;
               }

               String whyx = found.failure() == null ? "no way there" : found.failure();
               Logger.info("etherwarp plan failed, why=" + whyx + (last == null ? "" : ", cost=" + describe(last)));
               sayOnce("Etherwarp: " + whyx);
               standDown();
               return;
            }

            Logger.info(
               "etherwarp plan failed in the " + corridorRadius + "-block corridor, planning again at 96" + (last == null ? "" : ", cost=" + describe(last))
            );
            corridorRadius = 96;
            BlockPos wanted = destination;
            ours = false;
            going = null;
            String refused = launch(wanted);
            if (refused == null) {
               return;
            }

            corridorRadius = 32;
            sayOnce("Etherwarp: " + refused);
            standDown();
            return;
         }
      }

      ours = false;
      going = null;
   }

   private static void fly(ClientLevel level, BlockPos plannedFrom, BlockPos landing, NavPlanner$Result found, Cost last) {
      List<PathStep> plan = new ArrayList(found.steps());
      Plan tail = linked;
      linked = null;
      if (tail != null && landing.equals(tail.from())) {
         if (!plan.isEmpty() && ((PathStep)plan.get(plan.size() - 1)).action() == Action.ARRIVE) {
            plan.remove(plan.size() - 1);
         }

         plan.addAll(tail.steps());
         going = tail.landing();
         destination = tail.landing();
         Logger.info(
            "world warp: linked the known route on at " + landing.toShortString() + ", flying on to " + tail.landing().toShortString() + " in the same chain"
         );
      }

      LevelView live = LevelView.of(level, false);
      boolean opening = true;

      for (int i = 0; i < plan.size(); i++) {
         PathStep step = (PathStep)plan.get(i);
         if (step.action() == Action.WARP) {
            Vec3 feet = new Vec3(step.from().getX() + 0.5, step.from().getY() + 1, step.from().getZ() + 0.5);
            BlockPos want = step.target();
            BlockPos standOn = Etherwarps.support(level, want);
            BlockPos expected = standOn == null ? null : standOn.above();
            boolean settled = opening;
            opening = false;
            Vec3 hover = feet.add(0.0, 0.05, 0.0);
            Aim planned = step.aim(live);
            boolean fromSettled = expected != null && expected.equals(Etherwarps.landingOf(level, feet, planned));
            boolean fromHover = expected != null && expected.equals(Etherwarps.landingOf(level, hover, planned));
            if (!fromSettled || !fromHover || !robust(level, feet, planned, expected)) {
               Steady better = expected == null ? null : steadyPointOn(level, feet, want, expected, settled);
               if (better != null) {
                  plan.set(i, better.eye() == null ? PathStep.warp(step.from(), better.point()) : PathStep.warpFrom(better.eye(), step.from(), better.point()));
               } else if (settled ? !fromSettled : !fromHover) {
                  forgetAlong(feet, Vec3.atCenterOf(want));
                  Logger.info(
                     String.format(
                        Locale.ROOT,
                        "etherwarp hop does not survive the live world, from=%s to=%s blocks=%.1f; the planner found it against its snapshot, nothing was sent",
                        step.from().toShortString(),
                        want.toShortString(),
                        feet.distanceTo(Vec3.atCenterOf(want))
                     )
                  );
                  sayOnce("Etherwarp: part of the way is blocked now, so nothing was sent. Ask again to find another.");
                  standDown();
                  return;
               }
            }
         }
      }

      Consumer<Plan> tell = onPlanned;
      if (tell != null) {
         tell.accept(new Plan(plannedFrom, landing, List.copyOf(found.steps())));
      }

      long warps = plan.stream().filter(step -> step.action() == Action.WARP).count();
      chatter("Etherwarp: " + warps + " warp(s) to " + landing.toShortString() + (last == null ? "" : " (" + describe(last) + ")"));
      Logger.info(
         "world warp planned, to="
            + landing.toShortString()
            + ", warps="
            + warps
            + (
               last == null
                  ? ""
                  : ", buildMs="
                     + last.buildMillis()
                     + ", searchMs="
                     + last.searchMillis()
                     + ", landings="
                     + last.found()
                     + "->"
                     + last.kept()
                     + ", stride="
                     + last.stride()
                     + ", rows="
                     + last.rows()
            )
      );
      if (!RouteRunner.start(plan, live, step -> {}, () -> {
         String failure = RouteRunner.failure();
         if (failure != null) {
            sayOnce("Etherwarp: " + failure);
            standDown();
         } else {
            BlockPos aimedAt = going;
            int forTrip = trip;
            TickTasks.schedule(10, () -> {
               if (trip == forTrip) {
                  checkArrival(aimedAt);
               }
            });
         }
      })) {
         tell("Etherwarp: something else started moving you while this was being worked out, so it was dropped.", false);
         standDown();
      }
   }

   private static void checkArrival(BlockPos aimedAt) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (ours && self != null && aimedAt != null && destination != null) {
         BlockPos standing = self.blockPosition().below();
         if (standing.distManhattan(aimedAt) <= 1) {
            if (approaching && legs < 10 && standing.distManhattan(destination) > 3) {
               BlockPos wanted = destination;
               chatter("Etherwarp: leg " + legs + " done at " + standing.toShortString() + ", planning the next one towards " + wanted.toShortString());
               attempts = 0;
               ours = false;
               going = null;
               String refused = launch(wanted);
               if (refused != null) {
                  tell("Etherwarp: " + refused, false);
                  standDown();
               }
            } else if (approaching && standing.distManhattan(destination) > 3) {
               Logger.info("etherwarp out of legs, at=" + standing.toShortString() + " want=" + destination.toShortString() + " legs=" + legs);
               tell("Etherwarp: stopped short of where you asked. Ask again to carry on.", false);
               standDown();
            } else {
               chatter(
                  "Etherwarp: arrived at "
                     + standing.toShortString()
                     + (attempts > 1 ? " after " + attempts + " tries" : "")
                     + (legs > 1 ? " in " + legs + " legs" : "")
               );
               Runnable arrived = onArrived;
               standDown();
               if (arrived != null) {
                  arrived.run();
               }
            }
         } else if (standing.equals(lastStart)) {
            Logger.warn("etherwarp chain fired and the server did not move the player, at=" + standing.toShortString() + "; the wand was refused");
            tell("Etherwarp: the warp did not move you. Check that the Aspect of the Void is on your hotbar and not on cooldown.", true);
            standDown();
         } else if (attempts >= 5) {
            Logger.info(
               "etherwarp gave up, at="
                  + standing.toShortString()
                  + " want="
                  + aimedAt.toShortString()
                  + " off="
                  + standing.distManhattan(aimedAt)
                  + " attempts="
                  + attempts
            );
            tell("Etherwarp: couldn't get all the way there. Ask again to carry on.", false);
            standDown();
         } else {
            Logger.info(
               "etherwarp landed short, at="
                  + standing.toShortString()
                  + " want="
                  + aimedAt.toShortString()
                  + " off="
                  + standing.distManhattan(aimedAt)
                  + ", planning again from here"
            );
            BlockPos wanted = destination;
            ours = false;
            going = null;
            String refused = launch(wanted);
            if (refused != null) {
               tell("Etherwarp: " + refused, false);
               standDown();
            }
         }
      }
   }

   private static double wandReach(LocalPlayer self) {
      Integer slot = EtherwarpHandler.wandSlot();
      double found = 57.0;
      String source = "fallback";
      if (slot != null) {
         ItemLore lore = (ItemLore)self.getInventory().getItem(slot).get(DataComponents.LORE);
         if (lore != null) {
            for (Component line : lore.lines()) {
               Matcher matcher = UP_TO.matcher(line.getString().toLowerCase(Locale.ROOT));
               if (matcher.find()) {
                  found = Math.min(61.0, Double.parseDouble(matcher.group(1)));
                  source = "tooltip";
                  break;
               }
            }
         }
      }

      if (found != reach || !source.equals(reachSource)) {
         Logger.info("world warp reach, blocks=" + found + " from=" + source);
         reachSource = source;
      }

      return found;
   }

   private static boolean robust(BlockGetter level, Vec3 feet, Aim aim, BlockPos expected) {
      Vec3 hover = feet.add(0.0, 0.05, 0.0);
      if (near(expected, Etherwarps.landingOf(level, feet.add(0.0, -0.03, 0.0), aim))
         && near(expected, Etherwarps.landingOf(level, hover.add(0.0, 0.03, 0.0), aim))) {
         for (int side = 0; side < 4; side++) {
            float yaw = aim.yaw() + (side == 0 ? 0.05F : (side == 1 ? -0.05F : 0.0F));
            float pitch = aim.pitch() + (side == 2 ? 0.05F : (side == 3 ? -0.05F : 0.0F));
            Aim off = new Aim(yaw, pitch);
            if (!near(expected, Etherwarps.landingOf(level, feet, off)) || !near(expected, Etherwarps.landingOf(level, hover, off))) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static boolean near(BlockPos expected, BlockPos landing) {
      return landing != null
         && Math.abs(landing.getX() - expected.getX()) <= 1
         && Math.abs(landing.getY() - expected.getY()) <= 1
         && Math.abs(landing.getZ() - expected.getZ()) <= 1;
   }

   private static Steady steadyPointOn(BlockGetter level, Vec3 feet, BlockPos node, BlockPos expected, boolean settled) {
      Vec3 hoverFeet = feet.add(0.0, 0.05, 0.0);
      Vec3 settledEye = Etherwarps.eyeAt(feet);
      Vec3 hoverEye = Etherwarps.eyeAt(hoverFeet);
      Steady settleProof = null;
      Steady fallback = null;

      for (int face = 0; face < EtherGeometry.FACE_COUNT; face++) {
         Vec3 point = new Vec3(node.getX() + EtherGeometry.faceX(face), node.getY() + EtherGeometry.faceY(face), node.getZ() + EtherGeometry.faceZ(face));

         for (int origin = 0; origin < 2; origin++) {
            boolean fromHoverEye = origin == 1;
            Aim aim = Etherwarps.aimAtPoint(fromHoverEye ? hoverEye : settledEye, point);
            boolean landsSettled = expected.equals(Etherwarps.landingOf(level, feet, aim));
            boolean landsHover = expected.equals(Etherwarps.landingOf(level, hoverFeet, aim));
            if (landsSettled && landsHover) {
               if (robust(level, feet, aim, expected)) {
                  return new Steady(point, fromHoverEye ? hoverEye : null, true);
               }

               if (settleProof == null) {
                  settleProof = new Steady(point, fromHoverEye ? hoverEye : null, false);
               }
            }

            if (fallback == null && (settled ? landsSettled : landsHover)) {
               fallback = new Steady(point, fromHoverEye ? hoverEye : null, false);
            }
         }
      }

      return settleProof != null ? settleProof : fallback;
   }

   public static BlockPos resolveLanding(WorldSlab slab, BlockPos wanted) {
      Etherwarps$Classification blocks = Etherwarps.classification();
      if (EtherNodes.isNode(slab, blocks, wanted.getX(), wanted.getY(), wanted.getZ(), false)) {
         return wanted;
      } else {
         BlockPos below = wanted.below();
         if (EtherNodes.isNode(slab, blocks, below.getX(), below.getY(), below.getZ(), false)) {
            return below;
         } else {
            BlockPos best = null;
            long nearest = Long.MAX_VALUE;

            for (int dy = -3; dy <= 3; dy++) {
               for (int dz = -3; dz <= 3; dz++) {
                  for (int dx = -3; dx <= 3; dx++) {
                     long distance = (long)dx * dx + (long)dy * dy + (long)dz * dz;
                     if (distance < nearest && EtherNodes.isNode(slab, blocks, wanted.getX() + dx, wanted.getY() + dy, wanted.getZ() + dz, false)) {
                        nearest = distance;
                        best = wanted.offset(dx, dy, dz);
                     }
                  }
               }
            }

            return best;
         }
      }
   }

   public static Region corridor(Vec3 from, BlockPos to, int worldMinY, int worldMaxY) {
      return corridor(from, to, worldMinY, worldMaxY, 32);
   }

   public static Region corridor(Vec3 from, BlockPos to, int worldMinY, int worldMaxY, int widest) {
      Vec3 goal = Vec3.atCenterOf(to);
      double whole = from.distanceTo(goal);

      for (int length = 128; length >= 8; length /= 2) {
         Vec3 end = whole <= length ? goal : from.add(goal.subtract(from).normalize().scale(length));

         for (int radius = widest; radius >= 8; radius -= 4) {
            int minX = (int)Math.floor(Math.min(from.x, end.x)) - radius;
            int maxX = (int)Math.ceil(Math.max(from.x, end.x)) + radius;
            int minZ = (int)Math.floor(Math.min(from.z, end.z)) - radius;
            int maxZ = (int)Math.ceil(Math.max(from.z, end.z)) + radius;
            int lowY = (int)Math.floor(Math.min(from.y, end.y));
            int highY = (int)Math.ceil(Math.max(from.y, end.y));
            long footprint = (long)(maxX - minX + 6) * (maxZ - minZ + 6);
            long height = 6000000L / Math.max(1L, footprint) - 6L;
            int rise = (int)Math.min(48L, (height - (highY - lowY)) / 2L);
            if (rise >= 8) {
               int minY = Math.max(worldMinY, lowY - rise);
               int maxY = Math.min(worldMaxY, highY + rise);
               return new Region(minX, minY, minZ, maxX, maxY, maxZ, radius, rise);
            }
         }
      }

      return null;
   }

   static double distanceToSegmentSq(double px, double py, double pz, Vec3 a, double bx, double by, double bz) {
      double abx = bx - a.x;
      double aby = by - a.y;
      double abz = bz - a.z;
      double lengthSq = abx * abx + aby * aby + abz * abz;
      double t = lengthSq <= 1.0E-9 ? 0.0 : ((px - a.x) * abx + (py - a.y) * aby + (pz - a.z) * abz) / lengthSq;
      t = Math.max(0.0, Math.min(1.0, t));
      double dx = px - (a.x + abx * t);
      double dy = py - (a.y + aby * t);
      double dz = pz - (a.z + abz * t);
      return dx * dx + dy * dy + dz * dz;
   }

   private static void onPreTick(PreClientTickEvent event) {
      NavPlanner.tick();
      if (ours) {
         if (held != null && Minecraft.getInstance().player != null) {
            tickHeld(Minecraft.getInstance().player);
            if (!ours) {
               return;
            }
         }

         if (RouteRunner.running()) {
            RouteRunner.tick();
         }

         if (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled()) {
            PathfinderWarps.tick();
            SilentSwap.applyPending();
         }
      }
   }

   private static void onPacketSend(PacketSendEvent event) {
      if (ours && event.getPacket() instanceof ServerboundPlayerInputPacket input && PathfinderWarps.suppresses(input)) {
         event.cancel();
      }
   }

   private static void onRender3D(Render3DEvent event) {
      Plan plan = flying;
      if (plan != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (!ours || minecraft.player == null || minecraft.level == null) {
            flying = null;
         } else if (Screens.worldOverlaysVisible()) {
            BlockPos under = BlockPos.containing(minecraft.player.getX(), minecraft.player.getY() - 0.2, minecraft.player.getZ());
            List<PathStep> steps = plan.steps();

            for (int i = flownTo; i < steps.size(); i++) {
               if (((PathStep)steps.get(i)).from().equals(under)) {
                  flownTo = i;
                  break;
               }
            }

            PathPreview.draw(plan, flownTo, -5022465, true);
         }
      }
   }

   private static void onWorldChange(WorldEvent event) {
      flying = null;
      PathfinderWarps.forgetRefused();
      GraphCache.clear();
      if (ours) {
         stop();
      }
   }

   private static final class WarpPump {
      @EventHandler
      private void onPreTick(PreClientTickEvent event) {
         WorldWarps.onPreTick(event);
      }

      @EventHandler
      private void onPacketSend(PacketSendEvent event) {
         WorldWarps.onPacketSend(event);
      }

      @EventHandler
      private void onRender3D(Render3DEvent event) {
         WorldWarps.onRender3D(event);
      }

      @EventHandler
      private void onWorldChange(WorldEvent event) {
         WorldWarps.onWorldChange(event);
      }
   }
}
