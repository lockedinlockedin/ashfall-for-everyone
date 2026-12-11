package com.notmeower.client.etherpath;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps.Hop;
import com.notmeower.client.etherpath.RouteRunner.1;
import com.notmeower.client.etherpath.RouteRunner.Leg;
import com.notmeower.client.etherpath.RouteRunner.Leg.Arrive;
import com.notmeower.client.etherpath.RouteRunner.Leg.Mine;
import com.notmeower.client.etherpath.RouteRunner.Leg.Warp;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.BlockView;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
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
public final class RouteRunner {
   private static final int WARP_TIMEOUT_TICKS = 100;
   private static final int MINE_TIMEOUT_TICKS = 40;
   private static final int ARRIVE_TIMEOUT_TICKS = 400;
   private static final double REACH = 6.0;
   private static final String PICKAXE = "Pickaxe";
   private static RouteRunner.State state = RouteRunner.State.IDLE;
   private static final Deque<Leg> queue = new ArrayDeque();
   private static Runnable onDone;
   private static Consumer<PathStep> onArrive;
   private static List<BlockPos> struck = List.of();
   private static int waited;
   private static String stopped;
   private static int ticked = -1;

   private RouteRunner() {
   }

   public static boolean running() {
      return state != RouteRunner.State.IDLE || !queue.isEmpty();
   }

   public static String failure() {
      return stopped;
   }

   public static boolean start(List<PathStep> steps, BlockView view, Consumer<PathStep> onArrive, Runnable onDone) {
      if (running()) {
         return false;
      } else {
         stopped = null;
         RouteRunner.onArrive = onArrive;
         RouteRunner.onDone = onDone;
         queue.clear();
         queue.addAll(legs(steps, view));
         state = RouteRunner.State.IDLE;
         ticked = -1;
         if (queue.isEmpty()) {
            finish();
            return true;
         } else {
            Logger.info("route started, legs=" + queue.size());
            advance();
            return true;
         }
      }
   }

   public static void cancel() {
      queue.clear();
      struck = List.of();
      state = RouteRunner.State.IDLE;
      onDone = null;
      onArrive = null;
      if (PathfinderWarps.holdsHands()) {
         PathfinderWarps.cancel();
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   static List<Leg> legs(List<PathStep> steps, BlockView view) {
      List<Leg> legs = new ArrayList();
      List<Hop> hops = new ArrayList();
      List<BlockPos> mine = new ArrayList();

      for (PathStep step : steps) {
         if (step.action() != Action.BREAK && !mine.isEmpty()) {
            legs.add(new Mine(List.copyOf(mine)));
            mine.clear();
         }

         if (step.action() != Action.WARP && !hops.isEmpty()) {
            legs.add(new Warp(List.copyOf(hops)));
            hops.clear();
         }

         switch (1.$SwitchMap$com$notmeower$client$etherpath$plan$PathStep$Action[step.action().ordinal()]) {
            case 1:
               hops.add(new Hop(step.aim(view), step.from(), step.target(), step.at(), step.eye()));
               break;
            case 2:
               mine.add(step.target());
               break;
            case 3:
               legs.add(new Arrive(step));
            case 4:
         }
      }

      if (!mine.isEmpty()) {
         legs.add(new Mine(List.copyOf(mine)));
      }

      if (!hops.isEmpty()) {
         legs.add(new Warp(List.copyOf(hops)));
      }

      return legs;
   }

   public static void tick() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         if (self.tickCount == ticked) {
            return;
         }

         ticked = self.tickCount;
      }

      switch (state) {
         case IDLE:
            if (!queue.isEmpty()) {
               advance();
            }
            break;
         case WARPING:
            int idle = self == null ? ++waited : self.tickCount - PathfinderWarps.lastActivityTick();
            if (idle > 100) {
               abort("the wand didn't fire, or the server never answered it");
            }
            break;
         case MINING:
            settle();
            break;
         case WAITING:
            if (++waited > 400) {
               abort("the route got stuck waiting after a warp");
            }
      }
   }

   public static void hold() {
      if (state == RouteRunner.State.IDLE) {
         state = RouteRunner.State.WAITING;
         waited = 0;
      }
   }

   public static void release() {
      if (state == RouteRunner.State.WAITING) {
         state = RouteRunner.State.IDLE;
         waited = 0;
         if (queue.isEmpty()) {
            finish();
         }
      }
   }

   public static boolean held() {
      return state == RouteRunner.State.WAITING;
   }

   private static void advance() {
      Leg leg = (Leg)queue.poll();
      if (leg == null) {
         finish();
      } else {
         waited = 0;
         if (leg instanceof Warp warp) {
            state = RouteRunner.State.WARPING;
            if (!PathfinderWarps.send(warp.hops(), RouteRunner::chainEnded)) {
               abort("the wand was already busy");
            }
         } else if (leg instanceof Mine dig) {
            strike(dig.blocks());
         } else if (leg instanceof Arrive arrival) {
            state = RouteRunner.State.IDLE;
            if (onArrive != null) {
               onArrive.accept(arrival.step());
            }

            if (state == RouteRunner.State.IDLE && queue.isEmpty()) {
               finish();
            }
         }
      }
   }

   private static void idle() {
      state = RouteRunner.State.IDLE;
      if (queue.isEmpty()) {
         finish();
      }
   }

   private static void chainEnded(String failure) {
      if (state == RouteRunner.State.WARPING) {
         if (failure != null) {
            abort(failure);
         } else {
            idle();
         }
      }
   }

   private static void strike(List<BlockPos> blocks) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.gameMode != null && minecraft.level != null) {
         Vec3 eye = self.position().add(0.0, 1.62, 0.0);
         List<BlockPos> reachable = new ArrayList();

         for (BlockPos pos : blocks) {
            if (!isAir(pos)) {
               if (eye.distanceTo(Vec3.atLowerCornerOf(pos)) > 6.0 || HitVectors.hitVector(pos, eye) == null) {
                  abort("can't reach " + pos.toShortString() + " to mine it");
                  return;
               }

               reachable.add(pos);
            }
         }

         if (reachable.isEmpty()) {
            idle();
         } else {
            Integer slot = Hotbar.slotOf("Pickaxe");
            if (slot == null) {
               abort("no \"Pickaxe\" on the hotbar, and the route needs to mine " + reachable.size() + " block(s)");
            } else {
               state = RouteRunner.State.MINING;
               struck = reachable;
               waited = 0;
               SilentSwap.useSlot(slot, "pathfinder mine", () -> {
                  Minecraft mc = Minecraft.getInstance();
                  LocalPlayer player = mc.player;
                  if (player != null && mc.gameMode != null) {
                     ((MultiPlayerGameModeAccessor)mc.gameMode).ashfall$syncCarriedItem();

                     for (BlockPos posx : reachable) {
                        BlockHitResult hit = HitVectors.hitVector(posx, null);
                        if (hit != null) {
                           mc.gameMode.startDestroyBlock(posx, hit.getDirection());
                           player.swing(InteractionHand.MAIN_HAND);
                        }
                     }
                  }
               });
            }
         }
      } else {
         abort("no player");
      }
   }

   private static void settle() {
      struck = struck.stream().filter(pos -> !isAir(pos)).toList();
      if (struck.isEmpty()) {
         idle();
      } else {
         if (++waited > 40) {
            abort(struck.size() + " block(s) didn't break after being hit, the first at " + ((BlockPos)struck.get(0)).toShortString());
         }
      }
   }

   private static boolean isAir(BlockPos pos) {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.level != null && minecraft.level.getBlockState(pos).isAir();
   }

   private static void abort(String reason) {
      stopped = reason;
      Logger.warn("route stopped: " + reason);
      Runnable done = onDone;
      cancel();
      if (done != null) {
         done.run();
      }
   }

   private static void finish() {
      state = RouteRunner.State.IDLE;
      Runnable done = onDone;
      onDone = null;
      onArrive = null;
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
   private static enum State {
      IDLE,
      WARPING,
      MINING,
      WAITING;
   }
}
