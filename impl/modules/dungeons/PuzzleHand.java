package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.etherpath.graph.EtherGraph;
import com.notmeower.client.etherpath.graph.RoomGraphs;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.etherpath.nav.NavPlanner$Result;
import com.notmeower.client.etherpath.plan.EtherPathfinder;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.EtherPathfinder.Options;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.dungeons.PuzzleHand.Chain;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.EtherwarpModule;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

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
public final class PuzzleHand {
   private static final int WARP_WAIT_TICKS = 40;
   public static final int MAX_WARP_ATTEMPTS = 4;
   private static int pumpedOnTick = -1;
   private final String debug;
   private final String what;
   private BlockPos warpingTo;
   private int warpSentAtLandings = -1;
   private int warpSentCount = 1;
   private List<BlockPos> sentTargets = List.of();
   private int warpSentAtTick;
   private int warpLandingsSeen = -1;
   private int warpAttempts;
   private static final double GRAPH_SEARCH_WEIGHT = 1.0;
   private BlockPos searchFor;
   private boolean searching;
   private int searchTicket;
   private List<PathStep> searchResult;
   private String searchFailure;
   private static final int AT_REST_TICKS = 3;
   private double restY = Double.NaN;
   private int restTicks;
   private int restTick = Integer.MIN_VALUE;
   public static final double[] EYE_BAND = new double[]{-0.03, 0.0, 0.05, 0.08};
   private static final double UNDER_THE_FEET = 0.2;
   private static final double SETTLE_SLACK = 0.001;
   private static final int CHAIN_CANDIDATES = 36;
   private static final double MIN_STEP_GAIN = 2.0;
   private static final int CHAIN_BRANCH = 5;
   private static final int CHAIN_RETRY_TICKS = 20;
   private BlockPos chainTarget;
   private BlockPos chainFrom;
   private int chainFailedTick = -1;
   private BlockPos stepTarget;
   private BlockPos stepFrom;
   private int stepFailedTick = -1;
   private static final double STANDING_EYE = 1.62;
   private static final double SETTLE_PROOF_RANGE = 6.0;

   public PuzzleHand(String debug, String what) {
      this.debug = debug;
      this.what = what;
   }

   public void reset() {
      this.warpingTo = null;
      this.warpSentAtLandings = -1;
      this.sentTargets = List.of();
      this.warpLandingsSeen = -1;
      this.warpAttempts = 0;
      this.chainTarget = null;
      this.chainFrom = null;
      this.chainFailedTick = -1;
      this.stepTarget = null;
      this.stepFrom = null;
      this.stepFailedTick = -1;
      this.forgetSearch();
   }

   public boolean warping() {
      return this.warpingTo != null;
   }

   public int warpAttempts() {
      return this.warpAttempts;
   }

   public void arrived() {
      this.warpingTo = null;
      this.warpSentAtLandings = -1;
      this.sentTargets = List.of();
      this.warpAttempts = 0;
      this.forgetSearch();
   }

   public static void pumpWarps() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && self.tickCount != pumpedOnTick) {
         if ((AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled()) && (EtherwarpModule.I == null || !EtherwarpModule.I.isEnabled())) {
            pumpedOnTick = self.tickCount;
            EtherwarpHandler.tick();
            SilentSwap.applyPending();
         }
      }
   }

   public boolean warpOnto(ClientLevel level, LocalPlayer self, BlockPos target) {
      if (target != null && this.readyToWarp(self)) {
         BlockPos standing = self.blockPosition().below();
         if (standing.equals(target)) {
            this.arrived();
            return false;
         } else if (this.warpAttempts < 4 && !EtherwarpHandler.isBusy()) {
            Aim aim = hopTo(level, standing, target, true);
            if (aim == null) {
               Debug.state(
                  this.debug, this.what + "-warp", this.what + ": nothing to aim at for " + target.toShortString() + " from " + standing.toShortString()
               );
               return false;
            } else {
               EtherwarpHandler.reliableNextChain();
               return this.dispatch(self, List.of(aim), List.of(target), List.of(feetOn(standing)), target, "one hop");
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public boolean travelTo(ClientLevel level, LocalPlayer self, Room room, BlockPos standOn) {
      if (standOn != null && this.readyToWarp(self)) {
         BlockPos standing = self.blockPosition().below();
         if (standing.equals(standOn)) {
            this.arrived();
            return false;
         } else if (this.warpAttempts < 4 && !EtherwarpHandler.isBusy()) {
            Aim hop = hopTo(level, standing, standOn);
            if (hop != null) {
               EtherwarpHandler.reliableNextChain();
               return this.dispatch(self, List.of(hop), List.of(standOn), List.of(feetOn(standing)), standOn, "one hop");
            } else {
               List<BlockPos> chained = this.chainTo(level, self, standing, standOn);
               if (!chained.isEmpty()) {
                  EtherwarpHandler.reliableNextChain();
                  return this.warpAlong(level, self, standing, chained);
               } else {
                  EtherGraph graph = room == null ? null : RoomGraphs.graph(room);
                  WorldSlab slab = room == null ? null : RoomGraphs.slab(room);
                  if (graph != null && slab != null && !graph.isEmpty()) {
                     switch (this.travelByGraph(level, self, room, standOn).ordinal()) {
                        case 1:
                           return true;
                        case 2:
                        case 3:
                        default:
                           return false;
                        case 4:
                        case 5:
                           if (this.descendToward(level, self, standing, standOn)) {
                              return true;
                           } else {
                              Debug.state(
                                 this.debug,
                                 this.what + "-warp",
                                 this.what
                                    + ": no one-hop to "
                                    + standOn.toShortString()
                                    + ", none of the graph's "
                                    + graph.nodeCount()
                                    + " landing(s) chain there, and no block steps closer"
                              );
                              return false;
                           }
                     }
                  } else {
                     if (room != null) {
                        RoomGraphs.ensure(room);
                     }

                     if (this.descendToward(level, self, standing, standOn)) {
                        return true;
                     } else {
                        Debug.state(
                           this.debug,
                           this.what + "-warp",
                           this.what
                              + ": no one-hop to "
                              + standOn.toShortString()
                              + " and the room's warp graph is not built yet — waiting (building="
                              + RoomGraphs.building()
                              + ")"
                        );
                        return false;
                     }
                  }
               }
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public boolean warpAlong(ClientLevel level, LocalPlayer self, List<BlockPos> stands) {
      return this.warpAlong(level, self, self.blockPosition().below(), stands);
   }

   public boolean warpAlong(ClientLevel level, LocalPlayer self, BlockPos from, List<BlockPos> stands) {
      if (stands != null && !stands.isEmpty() && from != null && this.readyToWarp(self)) {
         if (this.warpAttempts < 4 && !EtherwarpHandler.isBusy()) {
            List<Aim> aims = new ArrayList(stands.size());
            List<Vec3> feet = new ArrayList(stands.size());
            BlockPos at = from;

            for (BlockPos next : stands) {
               Aim aim = hopTo(level, at, next);
               if (aim == null) {
                  Debug.state(this.debug, this.what + "-warp", this.what + ": nothing to aim at for " + next.toShortString() + " from " + at.toShortString());
                  return false;
               }

               aims.add(aim);
               feet.add(feetOn(at));
               at = next;
            }

            EtherwarpHandler.capNextChain(1);
            return this.dispatch(self, List.copyOf(aims), List.copyOf(stands), List.copyOf(feet), at, stands.size() + " hop(s) in a row");
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel travelByGraph(ClientLevel level, LocalPlayer self, Room room, BlockPos standOn) {
      return this.travelByGraph(level, self, room, standOn, Set.of());
   }

   public com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel travelByGraph(
      ClientLevel level, LocalPlayer self, Room room, BlockPos standOn, Set<BlockPos> blockedRelays
   ) {
      if (standOn != null && this.readyToWarp(self)) {
         if (standingOn(self).equals(standOn)) {
            this.arrived();
            this.forgetSearch();
            return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.ARRIVED;
         } else if (EtherwarpHandler.isBusy()) {
            return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.WAITING;
         } else {
            EtherGraph graph = room == null ? null : RoomGraphs.graph(room);
            WorldSlab slab = room == null ? null : RoomGraphs.slab(room);
            if (graph != null && slab != null && !graph.isEmpty()) {
               if (graph.nodeAt(standOn) < 0) {
                  Debug.state(
                     this.debug,
                     this.what + "-warp",
                     this.what + ": " + standOn.toShortString() + " is not a landing of the room's graph — nothing can be routed onto it"
                  );
                  return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.NOT_A_NODE;
               } else {
                  if (!standOn.equals(this.searchFor)) {
                     this.forgetSearch();
                     this.searchFor = standOn;
                  }

                  boolean resting = this.atRest(self);
                  if (!settled(level, self) && !resting) {
                     Debug.state(this.debug, this.what + "-warp", this.what + ": waiting for the body to come to rest on " + standingOn(self).toShortString());
                     return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.WAITING;
                  } else if (this.searchResult != null) {
                     List<PathStep> steps = this.searchResult;
                     this.searchResult = null;
                     Chain chain = this.chainFromSteps(level, self, steps);
                     if (chain == null) {
                        Debug.state(
                           this.debug,
                           this.what + "-warp",
                           this.what + ": the route to " + standOn.toShortString() + " has no hop that can be aimed from " + standingOn(self).toShortString()
                        );
                        return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.NO_ROUTE;
                     } else {
                        EtherwarpHandler.reliableNextChain();
                        EtherwarpHandler.capNextChain(1);
                        BlockPos landing = (BlockPos)chain.targets().get(chain.targets().size() - 1);
                        return this.dispatch(
                              self,
                              chain.aims(),
                              chain.targets(),
                              chain.feet(),
                              landing,
                              chain.aims().size() + " hop(s) by graph" + (landing.equals(standOn) ? "" : ", cut short at " + landing.toShortString())
                           )
                           ? com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.SENT
                           : com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.WAITING;
                     }
                  } else if (this.searchFailure != null) {
                     String why = this.searchFailure;
                     this.searchFailure = null;
                     Debug.state(this.debug, this.what + "-warp", this.what + ": " + why);
                     return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.NO_ROUTE;
                  } else if (!this.searching && !NavPlanner.busy()) {
                     Vec3 eye = new Vec3(self.getX(), self.getY() + 1.27, self.getZ());
                     BlockPos standing = standingOn(self);
                     Set<BlockPos> blocked = Set.copyOf(blockedRelays);
                     this.searching = true;
                     this.searchTicket = NavPlanner.submit(
                        () -> {
                           List<PathStep> steps = plan(graph, slab, eye, standing, standOn, blocked);
                           return steps.isEmpty()
                              ? NavPlanner$Result.failed(
                                 "no route to "
                                    + standOn.toShortString()
                                    + " from "
                                    + standing.toShortString()
                                    + " over the graph's "
                                    + graph.nodeCount()
                                    + " landing(s)"
                              )
                              : NavPlanner$Result.of(steps);
                        },
                        result -> {
                           this.searching = false;
                           if (standOn.equals(this.searchFor)) {
                              if (result.failure() != null) {
                                 this.searchFailure = result.failure();
                              } else {
                                 this.searchResult = result.steps();
                              }
                           }
                        }
                     );
                     Debug.log(
                        this.debug, this.what + ": searching the room's graph for a way onto " + standOn.toShortString() + " from " + standing.toShortString()
                     );
                     return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.WAITING;
                  } else {
                     return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.WAITING;
                  }
               }
            } else {
               if (room != null) {
                  RoomGraphs.ensure(room);
               }

               Debug.state(this.debug, this.what + "-warp", this.what + ": the room's warp graph is not built yet (building=" + RoomGraphs.building() + ")");
               return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.NO_GRAPH;
            }
         }
      } else {
         return com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.WAITING;
      }
   }

   public boolean searching() {
      return this.searching;
   }

   public static List<PathStep> plan(EtherGraph graph, WorldSlab slab, Vec3 eye, BlockPos standing, BlockPos target) {
      return plan(graph, slab, eye, standing, target, Set.of());
   }

   public static List<PathStep> plan(EtherGraph graph, WorldSlab slab, Vec3 eye, BlockPos standing, BlockPos target, Set<BlockPos> blockedRelays) {
      Set<BlockPos> avoid = messyLandings(graph, slab);
      BlockGetter world = slab.asBlockGetter();
      Vec3 feet = eye.subtract(0.0, 1.27, 0.0);
      List<PathStep> steps = shortRoute(graph, world, feet, eye, standing, target, avoid, blockedRelays);
      if (steps.isEmpty()) {
         steps = EtherPathfinder.findFrom(
            graph,
            slab,
            eye,
            standing,
            target,
            Options.greedy(1.0).avoiding(avoid),
            (from, landing) -> !blockedRelays.contains(landing) && solvable(world, from.equals(standing) ? feet : feetOn(from), landing)
         );
      }

      return steps;
   }

   private static boolean solvable(BlockGetter world, Vec3 feet, BlockPos landing) {
      return robust(world, feet, landing, Etherwarps.aimAtVisible(world, feet, landing)) != null;
   }

   private static List<PathStep> shortRoute(
      EtherGraph graph, BlockGetter world, Vec3 feet, Vec3 eye, BlockPos standing, BlockPos target, Set<BlockPos> avoid, Set<BlockPos> blockedRelays
   ) {
      int to = graph.nodeAt(target);
      int[][] row = graph.rowFrom(eye, standing);
      if (row != null && to >= 0) {
         List<int[]> inSight = new ArrayList();

         for (int k = 0; k < row[0].length; k++) {
            if (row[2][k] == 0 && !blockedRelays.contains(graph.nodePos(row[0][k]))) {
               if (row[0][k] == to && solvable(world, feet, target)) {
                  return List.of(PathStep.warp(standing, graph.faceOn(to, row[1][k])), PathStep.arrive(target));
               }

               inSight.add(new int[]{row[0][k], row[1][k]});
            }
         }

         Vec3 goal = Vec3.atCenterOf(target);
         inSight.sort(
            Comparator.comparingInt(hopx -> avoid.contains(graph.nodePos(hopx[0])) ? 1 : 0)
               .thenComparingDouble(hopx -> goal.distanceToSqr(graph.nodeX(hopx[0]) + 0.5, graph.nodeY(hopx[0]) + 1.0, graph.nodeZ(hopx[0]) + 0.5))
         );

         for (int[] hop : inSight) {
            if (hop[0] != to) {
               Vec3 onward = graph.aimBetween(hop[0], to);
               if (onward != null) {
                  BlockPos relay = graph.nodePos(hop[0]);
                  if (solvable(world, feet, relay) && solvable(world, feetOn(relay), target)) {
                     return List.of(PathStep.warp(standing, graph.faceOn(hop[0], hop[1])), PathStep.warp(relay, onward), PathStep.arrive(target));
                  }
               }
            }
         }

         return List.of();
      } else {
         return List.of();
      }
   }

   private void forgetSearch() {
      if (this.searching) {
         NavPlanner.cancel(this.searchTicket);
         this.searching = false;
      }

      this.searchFor = null;
      this.searchResult = null;
      this.searchFailure = null;
   }

   private static Set<BlockPos> messyLandings(EtherGraph graph, WorldSlab slab) {
      Set<BlockPos> messy = new HashSet();

      for (int node = 0; node < graph.nodeCount(); node++) {
         int x = graph.nodeX(node);
         int y = graph.nodeY(node);
         int z = graph.nodeZ(node);
         int floor = slab.stateIdAt(x, y, z);
         int above = slab.stateIdAt(x, y + 1, z);
         if (floor != -1 && above != -1 && (!fullCube(Block.stateById(floor)) || !Block.stateById(above).isAir())) {
            messy.add(graph.nodePos(node));
         }
      }

      return messy;
   }

   private static boolean cleanLanding(ClientLevel level, BlockPos landing) {
      if (!fullCube(level.getBlockState(landing))) {
         return false;
      } else {
         BlockPos over = landing.above();
         return level.getBlockState(over).getCollisionShape(level, over).isEmpty();
      }
   }

   private static boolean fullCube(BlockState state) {
      return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
   }

   private Chain chainFromSteps(ClientLevel level, LocalPlayer self, List<PathStep> steps) {
      List<Aim> aims = new ArrayList();
      List<BlockPos> targets = new ArrayList();
      List<Vec3> feet = new ArrayList();
      BlockPos at = null;

      for (PathStep step : steps) {
         if (step.action() == Action.WARP) {
            BlockPos landing = step.target();
            Vec3 from = at == null ? self.position() : feetOn(at);
            Aim aim = robust(level, from, landing, at == null ? liveHop(level, from, landing) : hopTo(level, at, landing, true));
            if (aim == null) {
               Debug.log(
                  this.debug,
                  this.what
                     + ": nothing to aim at for "
                     + landing.toShortString()
                     + " from "
                     + (at == null ? "where the body is" : at.toShortString())
                     + (aims.isEmpty() ? "" : "; sending the " + aims.size() + " hop(s) before it")
               );
               break;
            }

            aims.add(aim);
            targets.add(landing);
            feet.add(from);
            at = landing;
            if (!cleanLanding(level, landing)) {
               Debug.log(this.debug, this.what + ": " + landing.toShortString() + " is not a clean full block to be aimed from; the chain stops there");
               break;
            }
         }
      }

      return aims.isEmpty() ? null : new Chain(List.copyOf(aims), List.copyOf(targets), List.copyOf(feet));
   }

   static Aim robust(BlockGetter world, Vec3 feet, BlockPos landing, Aim aim) {
      if (aim == null) {
         return null;
      } else {
         Vec3 eye = Etherwarps.eyeAt(feet);

         for (double lift : EYE_BAND) {
            if (!landing.equals(Etherwarps.hit(world, eye.add(0.0, lift, 0.0), aim.yaw(), aim.pitch()))) {
               return null;
            }
         }

         return aim;
      }
   }

   private static Aim liveHop(ClientLevel level, Vec3 feet, BlockPos to) {
      double range = Etherwarps.range();
      return feet.distanceToSqr(Vec3.atCenterOf(to)) > range * range ? null : Etherwarps.aimAtVisible(level, feet, to);
   }

   private boolean readyToWarp(LocalPlayer self) {
      if (this.warpingTo == null) {
         return true;
      } else {
         this.noteProgress(self);
         if (!this.landed() && self.tickCount - this.warpSentAtTick < 40) {
            return false;
         } else {
            Debug.log(
               this.debug,
               this.what + ": warp to " + this.warpingTo.toShortString() + " finished " + (this.landed() ? "" : "without landing ") + "— looking again"
            );
            this.warpingTo = null;
            this.warpSentAtLandings = -1;
            return true;
         }
      }
   }

   private boolean dispatch(LocalPlayer self, List<Aim> aims, List<BlockPos> targets, List<Vec3> feet, BlockPos landing, String how) {
      int before = EtherwarpHandler.landings();
      if (!EtherwarpHandler.send(aims, targets, feet, null)) {
         Debug.log(this.debug, this.what + ": the warp handler already has work, waiting");
         return false;
      } else {
         this.warpingTo = landing;
         this.warpSentAtLandings = before;
         this.warpLandingsSeen = before;
         this.warpSentCount = aims.size();
         this.sentTargets = List.copyOf(targets);
         this.warpSentAtTick = self.tickCount;
         this.warpAttempts++;
         Debug.log(this.debug, this.what + ": warping onto " + landing.toShortString() + " (" + how + ", attempt " + this.warpAttempts + " of 4)");
         if ((AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled()) && (EtherwarpModule.I == null || !EtherwarpModule.I.isEnabled())) {
            EtherwarpHandler.lateTick();
            SilentSwap.applyPending();
         }

         return true;
      }
   }

   public boolean finished(LocalPlayer self) {
      if (this.warpingTo == null) {
         return true;
      } else {
         this.noteProgress(self);
         return this.landed() || self.tickCount - this.warpSentAtTick >= 40;
      }
   }

   public BlockPos stalledLanding() {
      if (this.warpSentAtLandings >= 0 && !this.sentTargets.isEmpty()) {
         int completed = Math.max(0, EtherwarpHandler.landings() - this.warpSentAtLandings);
         return (BlockPos)this.sentTargets.get(Math.min(completed, this.sentTargets.size() - 1));
      } else {
         return null;
      }
   }

   private void noteProgress(LocalPlayer self) {
      int landings = EtherwarpHandler.landings();
      if (this.warpLandingsSeen >= 0 && landings > this.warpLandingsSeen) {
         this.warpSentAtTick = self.tickCount;
      }

      this.warpLandingsSeen = landings;
   }

   public boolean landed() {
      return this.warpSentAtLandings < 0 ? true : EtherwarpHandler.landings() - this.warpSentAtLandings >= this.warpSentCount && EtherwarpHandler.settled();
   }

   public static Vec3 feetOn(BlockPos block) {
      return new Vec3(block.getX() + 0.5, block.getY() + 1, block.getZ() + 0.5);
   }

   public static BlockPos standingOn(LocalPlayer self) {
      return BlockPos.containing(self.getX(), self.getY() - 0.2, self.getZ());
   }

   private boolean atRest(LocalPlayer self) {
      if (self.tickCount == this.restTick) {
         return this.restTicks >= 3;
      } else {
         if (self.tickCount != this.restTick + 1) {
            this.restTicks = 0;
         }

         this.restTick = self.tickCount;
         if (self.getY() == this.restY) {
            this.restTicks++;
         } else {
            this.restTicks = 0;
            this.restY = self.getY();
         }

         return this.restTicks >= 3;
      }
   }

   public static boolean settled(BlockGetter level, LocalPlayer self) {
      BlockPos under = standingOn(self);
      VoxelShape shape = level.getBlockState(under).getCollisionShape(level, under);
      if (shape.isEmpty()) {
         return self.onGround();
      } else {
         double top = shape.max(Axis.Y, self.getX() - under.getX(), self.getZ() - under.getZ());
         if (top == Double.NEGATIVE_INFINITY) {
            return self.onGround();
         } else {
            double over = self.getY() - (under.getY() + top);
            return over <= 0.001 && over >= -0.001;
         }
      }
   }

   private List<BlockPos> chainTo(ClientLevel level, LocalPlayer self, BlockPos from, BlockPos target) {
      if (target.equals(this.chainTarget) && from.equals(this.chainFrom) && this.chainFailedTick >= 0 && self.tickCount - this.chainFailedTick < 20) {
         return List.of();
      } else {
         List<BlockPos> chain = hopChain(level, from, target);
         if (chain.isEmpty()) {
            this.chainTarget = target;
            this.chainFrom = from;
            this.chainFailedTick = self.tickCount;
            Debug.state(
               this.debug, this.what + "-chain", this.what + ": no way round to " + target.toShortString() + " from " + from.toShortString() + " in three hops"
            );
         } else {
            this.chainTarget = null;
            this.chainFrom = null;
            this.chainFailedTick = -1;
            Debug.log(this.debug, this.what + ": " + chain.size() + " hop(s) round to " + target.toShortString() + " via " + chain.subList(0, chain.size() - 1));
         }

         return chain;
      }
   }

   public static List<BlockPos> chainForTest(ClientLevel level, BlockPos from, BlockPos target) {
      return hopChain(level, from, target);
   }

   public static BlockPos stepTowardForTest(ClientLevel level, BlockPos from, BlockPos target) {
      return stepToward(level, from, target);
   }

   private boolean descendToward(ClientLevel level, LocalPlayer self, BlockPos from, BlockPos target) {
      if (target.equals(this.stepTarget) && from.equals(this.stepFrom) && this.stepFailedTick >= 0 && self.tickCount - this.stepFailedTick < 20) {
         return false;
      } else {
         BlockPos step = stepToward(level, from, target);
         if (step == null) {
            this.stepTarget = target;
            this.stepFrom = from;
            this.stepFailedTick = self.tickCount;
            return false;
         } else {
            this.stepFailedTick = -1;
            Aim aim = hopTo(level, from, step);
            if (aim == null) {
               return false;
            } else {
               Debug.log(this.debug, this.what + ": no route to " + target.toShortString() + " — stepping toward it onto " + step.toShortString());
               EtherwarpHandler.reliableNextChain();
               return this.dispatch(self, List.of(aim), List.of(step), List.of(feetOn(from)), step, "step toward");
            }
         }
      }
   }

   private static BlockPos stepToward(ClientLevel level, BlockPos from, BlockPos target) {
      List<BlockPos> candidates = standingsNear(level, from, target);
      Vec3 fromFeet = feetOn(from);
      candidates.sort((a, b) -> Double.compare(fromFeet.distanceToSqr(Vec3.atCenterOf(a)), fromFeet.distanceToSqr(Vec3.atCenterOf(b))));
      Vec3 aim = Vec3.atCenterOf(target);
      double here = Math.sqrt(aim.distanceToSqr(Vec3.atCenterOf(from)));
      BlockPos best = null;
      double bestClose = here - 2.0;
      int tried = 0;

      for (BlockPos candidate : candidates) {
         if (tried >= 36) {
            break;
         }

         tried++;
         if (hopTo(level, from, candidate) != null) {
            double close = Math.sqrt(aim.distanceToSqr(Vec3.atCenterOf(candidate)));
            if (close < bestClose) {
               bestClose = close;
               best = candidate;
            }
         }
      }

      return best;
   }

   private static List<BlockPos> hopChain(ClientLevel level, BlockPos from, BlockPos target) {
      List<BlockPos> candidates = standingsNear(level, from, target);
      Vec3 fromFeet = feetOn(from);
      List<BlockPos> byFrom = new ArrayList(candidates);
      byFrom.sort((a, b) -> Double.compare(fromFeet.distanceToSqr(Vec3.atCenterOf(a)), fromFeet.distanceToSqr(Vec3.atCenterOf(b))));
      List<BlockPos> reachable = new ArrayList();
      int tried = 0;

      for (BlockPos candidate : byFrom) {
         if (tried >= 36) {
            break;
         }

         tried++;
         if (hopTo(level, from, candidate) != null) {
            reachable.add(candidate);
         }
      }

      Vec3 aim = Vec3.atCenterOf(target);
      reachable.sort((a, b) -> Double.compare(aim.distanceToSqr(Vec3.atCenterOf(a)), aim.distanceToSqr(Vec3.atCenterOf(b))));

      for (BlockPos candidate : reachable) {
         if (hopTo(level, candidate, target) != null) {
            return List.of(candidate, target);
         }
      }

      int branched = 0;

      for (BlockPos first : reachable) {
         if (branched >= 5) {
            break;
         }

         branched++;
         int pairs = 0;

         for (BlockPos second : candidates) {
            if (pairs >= 10) {
               break;
            }

            if (!second.equals(first)) {
               pairs++;
               if (hopTo(level, first, second) != null && hopTo(level, second, target) != null) {
                  return List.of(first, second, target);
               }
            }
         }
      }

      return List.of();
   }

   private static List<BlockPos> standingsNear(ClientLevel level, BlockPos from, BlockPos target) {
      Set<BlockPos> seen = new HashSet();
      List<BlockPos> found = new ArrayList();
      collectStandings(level, target, 6, 7, from, seen, found);

      for (int n = 1; n <= 3; n++) {
         BlockPos point = new BlockPos(
            from.getX() + (target.getX() - from.getX()) * n / 4,
            from.getY() + (target.getY() - from.getY()) * n / 4,
            from.getZ() + (target.getZ() - from.getZ()) * n / 4
         );
         collectStandings(level, point, 8, 7, from, seen, found);
      }

      collectStandings(level, from, 4, 4, from, seen, found);
      Vec3 aim = Vec3.atCenterOf(target);
      found.sort((a, b) -> Double.compare(aim.distanceToSqr(Vec3.atCenterOf(a)), aim.distanceToSqr(Vec3.atCenterOf(b))));
      return found;
   }

   private static void collectStandings(ClientLevel level, BlockPos around, int radius, int height, BlockPos from, Set<BlockPos> seen, List<BlockPos> out) {
      double range = Etherwarps.range() * Etherwarps.range();
      Vec3 feet = feetOn(from);

      for (BlockPos pos : BlockPos.betweenClosed(around.offset(-radius, -height, -radius), around.offset(radius, height, radius))) {
         BlockPos candidate = pos.immutable();
         if (!candidate.equals(from)
            && seen.add(candidate)
            && !(feet.distanceToSqr(Vec3.atCenterOf(candidate)) > range)
            && candidate.equals(Etherwarps.support(level, candidate))) {
            out.add(candidate);
         }
      }
   }

   public boolean click(Minecraft minecraft, LocalPlayer self, BlockPos target, double range) {
      if (target != null && minecraft.gameMode != null) {
         EtherwarpHandler.standUpNow();
         if (self.isShiftKeyDown()) {
            Debug.state(this.debug, this.what + "-click", this.what + ": holding the click while the etherwarp crouch comes off");
            return false;
         } else {
            Vec3 eye = SilentAim.sentEye(self);
            double distance = eye.distanceTo(new Vec3(target));
            if (distance > range) {
               Debug.state(
                  this.debug,
                  this.what + "-click",
                  this.what + ": " + String.format("%.1f", distance) + "b to " + target.toShortString() + ", over the " + range + "b range"
               );
               return false;
            } else {
               BlockHitResult hit = HitVectors.hitVector(target, eye);
               if (hit == null) {
                  Debug.state(this.debug, this.what + "-click", this.what + ": no hit vector for " + target.toShortString());
                  return false;
               } else {
                  InteractionResult result = minecraft.gameMode.useItemOn(self, InteractionHand.MAIN_HAND, hit);
                  if (self.connection != null) {
                     self.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
                  }

                  Debug.log(
                     this.debug,
                     this.what
                        + ": clicked "
                        + target.toShortString()
                        + " from "
                        + String.format("%.2f", distance)
                        + "b (cube "
                        + String.format("%.2f", HitVectors.cubeReach(eye, target))
                        + "b, server allows "
                        + String.format("%.2f", HitVectors.interactionRange(self))
                        + "b)"
                        + (result.consumesAction() ? "" : " (the client made " + result + " of it; the packet went out anyway)")
                  );
                  return true;
               }
            }
         }
      } else {
         return false;
      }
   }

   public static BlockPos reachStand(ClientLevel level, LocalPlayer self, BlockPos target, double range) {
      Vec3 eye = self.getEyePosition();
      BlockPos best = null;
      double bestFar = Double.MAX_VALUE;
      boolean bestSeen = false;

      for (BlockPos at : BlockPos.betweenClosed(target.offset(-4, -4, -4), target.offset(4, 1, 4))) {
         if (at.equals(Etherwarps.support(level, at))
            && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()
            && level.getBlockState(at.above(2)).getCollisionShape(level, at.above(2)).isEmpty()) {
            Vec3 standEye = new Vec3(at.getX() + 0.5, at.getY() + 1 + 1.62, at.getZ() + 0.5);
            if (!(standEye.distanceTo(new Vec3(target)) > range - 0.3)) {
               Vec3 feet = Vec3.atBottomCenterOf(at.above()).add(0.0, 0.5, 0.0);
               boolean seen = level.clip(new ClipContext(eye, feet, net.minecraft.world.level.ClipContext.Block.COLLIDER, Fluid.NONE, self)).getType()
                  == Type.MISS;
               double far = self.position().distanceToSqr(Vec3.atBottomCenterOf(at.above()));
               if (seen && !bestSeen || seen == bestSeen && far < bestFar) {
                  bestFar = far;
                  bestSeen = seen;
                  best = at.immutable();
               }
            }
         }
      }

      return best;
   }

   public static boolean inReach(LocalPlayer self, BlockPos target, double range) {
      return target != null && SilentAim.sentEye(self).distanceTo(new Vec3(target)) <= range;
   }

   public static boolean lineOfSight(ClientLevel level, LocalPlayer self, Vec3 eye, BlockPos target) {
      BlockHitResult clip = level.clip(
         new ClipContext(eye, HitVectors.aimPoint(target, eye), net.minecraft.world.level.ClipContext.Block.OUTLINE, Fluid.NONE, self)
      );
      return clip.getType() != Type.BLOCK || target.equals(clip.getBlockPos());
   }

   public static boolean reaches(ClientLevel level, LocalPlayer self, BlockPos stand, BlockPos target, double reach) {
      if (stand != null && target != null) {
         Vec3 eyes = new Vec3(stand.getX() + 0.5, stand.getY() + 1 + 1.62, stand.getZ() + 0.5);
         return eyes.distanceTo(new Vec3(target)) > reach ? false : lineOfSight(level, self, eyes, target);
      } else {
         return false;
      }
   }

   public static List<BlockPos> standsFor(ClientLevel level, LocalPlayer self, BlockPos target, double reach, int radius, int below, int above) {
      Vec3 centre = Vec3.atCenterOf(target);
      List<BlockPos> found = new ArrayList();

      for (BlockPos pos : BlockPos.betweenClosed(target.offset(-radius, -below, -radius), target.offset(radius, above, radius))) {
         BlockPos candidate = pos.immutable();
         if (candidate.equals(Etherwarps.support(level, candidate)) && reaches(level, self, candidate, target, reach)) {
            found.add(candidate);
         }
      }

      found.sort((a, b) -> Double.compare(centre.distanceToSqr(Vec3.atCenterOf(a)), centre.distanceToSqr(Vec3.atCenterOf(b))));
      return List.copyOf(found);
   }

   public static Aim hopTo(ClientLevel level, BlockPos from, BlockPos to) {
      return hopTo(level, from, to, false);
   }

   public static Aim hopTo(ClientLevel level, BlockPos from, BlockPos to, boolean landingTolerant) {
      if (from != null && to != null && !from.equals(to)) {
         Vec3 feet = new Vec3(from.getX() + 0.5, from.getY() + 1, from.getZ() + 0.5);
         double distanceSq = feet.distanceToSqr(Vec3.atCenterOf(to));
         double range = Etherwarps.range();
         if (distanceSq > range * range) {
            return null;
         } else {
            return !landingTolerant && distanceSq > 36.0 ? Etherwarps.aimAtVisible(level, feet, to, true) : Etherwarps.aimAtVisible(level, feet, to);
         }
      } else {
         return null;
      }
   }
}
