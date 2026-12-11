package com.notmeower.client.etherpath.transmit;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.PathfinderWarps.Hop;
import com.notmeower.client.etherpath.WorldWarps.Region;
import com.notmeower.client.etherpath.nav.NavPlanner;
import com.notmeower.client.etherpath.nav.NavPlanner$Result;
import com.notmeower.client.etherpath.transmit.TransmissionRecorder.Tally;
import com.notmeower.client.etherpath.transmit.TransmitTrips.Mode;
import com.notmeower.client.etherpath.world.WorldSlab;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.movement.AotvPathfinderModule;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.utils.AbilityPress;
import com.notmeower.client.impl.utils.DeathTick;
import com.notmeower.client.impl.utils.HandTurn;
import com.notmeower.client.impl.utils.InstantTransmission;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.DeathTick.Release;
import com.notmeower.client.impl.utils.HandTurn.Style;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
public final class TransmitTrips {
   static final double FALLBACK_REACH = 12.0;
   static final int MAX_EXPANDED = 400;
   static final long MAX_NANOS = 250000000L;
   static final int MAX_FAILURES = 4;
   static final int MAX_LEGS = 40;
   static final double PROGRESS = 2.0;
   static final int LEGIT_AIM_TICKS = 30;
   static final int LEGIT_TURN_TICKS = 5;
   static final int LEGIT_PRESS_TICKS = 20;
   static final int LEGIT_REPLY_TICKS = 30;
   private static final int PATH_COLOUR = -11546113;
   private static final TransmitTrips.TripPump LISTENER = new TransmitTrips.TripPump();
   private static boolean ours;
   private static LocalPlayer tripBody;
   private static ClientLevel tripLevel;
   private static BlockPos goal;
   private static Mode mode;
   private static double within;
   private static Consumer<String> onDone;
   private static double reach;
   private static int ticket = -1;
   private static boolean planning;
   private static int legs;
   private static int failures;
   private static double nearestYet;
   private static int relaunchAt = -1;
   private static String lastCost;
   private static TransmitPlanner$Route leg;
   private static int hopIndex;
   private static final HandTurn hand = new HandTurn();
   private static final AbilityPress press = new AbilityPress("aotv-pathfinder").readyWhenDelayReaches(1);
   private static Aim solved;
   private static Vec3 solvedFrom;
   private static int aimSince;
   private static boolean armed;
   private static int pressedAt = -1;
   private static int teleports;
   private static int teleportsAtPress;
   private static Vec3 lastTeleport;
   private static Tally tripStart;
   private static int planTicks = 2;
   private static int legitHopTick;
   private static boolean holdForDeathTick;
   private static boolean waitingForDeathTick;
   private static Vec3 heldFrom;
   private static int heldSince;
   private static Release release;
   static final int HOLD_TICKS = 100;

   private TransmitTrips() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
      warmUp();
   }

   private static void warmUp() {
      Thread.ofPlatform().name("ashfall-aotv-warm").daemon(true).priority(1).start(() -> {
         try {
            int air = Block.getId(Blocks.AIR.defaultBlockState());
            int stone = Block.getId(Blocks.STONE.defaultBlockState());
            int size = 81;
            int height = 48;
            int[] ids = new int[size * height * size];

            for (int z = 0; z < size; z++) {
               for (int y = 0; y < height; y++) {
                  for (int x = 0; x < size; x++) {
                     boolean solid = y < 4 || (x == 50 || x == 51) && y < 24;
                     ids[x + y * size + z * size * height] = solid ? stone : air;
                  }
               }
            }

            WorldSlab slab = WorldSlab.of(ids, 0, 0, 0, size, height, size);

            for (int round = 0; round < 3; round++) {
               TransmitPlanner.plan(slab, new TransmitPlanner$Ask(new Vec3(20.5, 4.0, 40.5), new BlockPos(70, 4, 40 + round), 12.0, 1.0, 400, 2000000000L));
            }
         } catch (RuntimeException var9) {
            Logger.error("aotv pathfinder: warm-up failed, error=" + var9);
         }
      });
   }

   public static boolean running() {
      return ours;
   }

   public static String start(BlockPos target, Mode how, double arriveWithin, Consumer<String> done) {
      return start(target, how, arriveWithin, false, done);
   }

   public static String start(BlockPos target, Mode how, double arriveWithin, boolean atDeathTickEnd, Consumer<String> done) {
      if (ours) {
         return "already going somewhere, stop first";
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null) {
            ClientLevel feet = minecraft.level;
            if (feet instanceof ClientLevel) {
               if (atDeathTickEnd && DeathTick.ticksLeft() < 0) {
                  return "dtend needs the death tick, which only counts in a dungeon clear";
               }

               if (atDeathTickEnd && !minecraft.player.onGround()) {
                  return "dtend plans from where you stand, so stand on something first";
               }

               holdForDeathTick = atDeathTickEnd;
               if (!WorldWarps.running() && !PathfinderWarps.holdsHands()) {
                  BlockPos feetx = standable(feet, target);
                  if (feetx == null) {
                     return "nowhere to stand at " + target.toShortString();
                  }

                  goal = feetx;
                  mode = how;
                  within = arriveWithin;
                  onDone = done;
                  legs = 0;
                  failures = 0;
                  nearestYet = minecraft.player.position().distanceTo(Vec3.atBottomCenterOf(goal));
                  tripStart = TransmissionRecorder.tally();
                  tripBody = minecraft.player;
                  tripLevel = feet;
                  ours = true;
                  if (arrived()) {
                     end(null);
                     return null;
                  }

                  if (NavPlanner.busy()) {
                     relaunchAt = minecraft.player.tickCount;
                     return null;
                  }

                  String refused = launch();
                  if (refused != null) {
                     standDown();
                  }

                  return refused;
               }

               return "an etherwarp trip is still going, stop it first";
            }
         }

         return "not in a world";
      }
   }

   private static BlockPos standable(ClientLevel level, BlockPos target) {
      BlockPos feet = target;

      for (int up = 0; up <= 3; feet = feet.above()) {
         if (!InstantTransmission.stops(level, feet) && !InstantTransmission.stops(level, feet.above())) {
            return feet;
         }

         up++;
      }

      return null;
   }

   public static String stop() {
      if (!ours) {
         return "not going anywhere";
      } else {
         end("stopped");
         return "stopped";
      }
   }

   public static String status() {
      String plan = Dev.on() ? lastCost : null;
      if (!ours) {
         return plan == null ? "idle" : "idle, last plan " + plan;
      } else {
         return (planning ? "planning" : (waitingForDeathTick ? "waiting for the death tick" : "transmitting"))
            + " to "
            + goal.toShortString()
            + (Dev.on() ? " (" + mode.name().toLowerCase(Locale.ROOT) + ", leg " + legs + (plan == null ? "" : ", last plan " + plan) + ")" : "");
      }
   }

   public static boolean pressing() {
      return ours && mode == Mode.LEGIT && press.pressing();
   }

   public static boolean holdsHands() {
      return ours && mode == Mode.LEGIT;
   }

   public static void teleported(Vec3 at, boolean moved) {
      if (ours && moved) {
         teleports++;
         lastTeleport = at;
      }
   }

   private static String launch() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         ClientLevel slot = minecraft.level;
         if (slot instanceof ClientLevel) {
            Integer slotx = InstantTransmission.slot(self);
            if (slotx == null) {
               return "no Aspect of the Void on the hotbar";
            }

            if (self.isShiftKeyDown()) {
               return "let go of sneak first";
            }

            if (legs >= 40) {
               return "couldn't get there";
            }

            double read = InstantTransmission.reach(self, slotx, -1.0);
            reach = read > 0.0 ? read : 12.0;
            if (read <= 0.0) {
               Logger.info("aotv pathfinder: no reach on the item's tooltip, planning with 12.0");
            }

            Vec3 start = self.onGround() ? self.position() : ahead(self, slot, planTicks + (mode == Mode.LEGIT ? 5 : 0));
            Region region = WorldWarps.corridor(start, goal, slot.getMinY(), slot.getMaxY());
            if (region == null) {
               return "nowhere to plan from here";
            }

            WorldSlab slab = WorldSlab.copy(
               slot, region.minX() - 2, region.minY() - 2, region.minZ() - 2, region.maxX() + 3, region.maxY() + 3, region.maxZ() + 3
            );
            TransmitPlanner$Ask ask = new TransmitPlanner$Ask(start, goal, reach, within, 400, 250000000L, mode == Mode.LEGIT, mode == Mode.LEGIT ? 5 : 0);
            TransmitPlanner$Route[] found = new TransmitPlanner$Route[1];
            planning = true;
            legs++;
            relaunchAt = -1;
            ticket = NavPlanner.submit(() -> {
               found[0] = TransmitPlanner.plan(slab, ask);
               return NavPlanner$Result.of(List.of());
            }, result -> planned(found[0], result.failure(), start));
            return null;
         }
      }

      return "not in a world";
   }

   private static Vec3 ahead(LocalPlayer self, ClientLevel level, int ticks) {
      Vec3 at = self.position();
      Vec3 motion = self.getDeltaMovement();

      for (int i = 0; i < ticks; i++) {
         Vec3 next = at.add(motion);
         if (InstantTransmission.stops(level, BlockPos.containing(next))) {
            break;
         }

         at = next;
         motion = new Vec3(motion.x * 0.91, (motion.y - 0.08) * 0.98, motion.z * 0.91);
      }

      return at;
   }

   private static void planned(TransmitPlanner$Route route, String failure, Vec3 from) {
      planning = false;
      ticket = -1;
      if (ours) {
         if (route == null) {
            end("could not plan a way: " + (failure == null ? "no answer" : failure));
         } else {
            lastCost = route.cost();
            planTicks = (int)Math.max(1L, Math.min(8L, Math.round(route.nanos() / 5.0E7) + 1L));
            Logger.info(
               "aotv pathfinder: leg "
                  + legs
                  + " from "
                  + fmt(from)
                  + " to "
                  + goal.toShortString()
                  + ": "
                  + route.cost()
                  + (route.arrives() ? "" : ", ends short at " + (route.end() == null ? "-" : fmt(route.end())))
            );
            ClientLevel level = Minecraft.getInstance().level;

            for (TransmitPlanner$Hop hop : route.hops()) {
               Logger.info("aotv pathfinder:   " + hop.brief() + (level == null ? "" : risk(level, hop)));
            }

            if (route.hops().isEmpty()) {
               if (arrived()) {
                  end(null);
               } else {
                  legFailed("no transmission from here gets any nearer");
               }
            } else {
               leg = route;
               hopIndex = 0;
               if (holdForDeathTick) {
                  holdUntilDeathTick(from);
                  if (mode == Mode.LEGIT) {
                     beginLegitHop();
                  }
               } else if (mode == Mode.LEGIT) {
                  beginLegitHop();
               } else {
                  flyBlatant(route);
               }
            }
         }
      }
   }

   private static void flyBlatant(TransmitPlanner$Route route) {
      List<Hop> hops = new ArrayList(route.hops().size());

      for (int i = 0; i < route.hops().size(); i++) {
         TransmitPlanner$Hop hop = (TransmitPlanner$Hop)route.hops().get(i);
         hops.add(
            new Hop(
               new Aim(hop.yaw(), hop.pitch()),
               BlockPos.containing(hop.from()),
               BlockPos.containing(hop.to()),
               hop.to(),
               i == 0 ? hop.from().add(0.0, 1.62, 0.0) : null
            )
         );
      }

      if (!PathfinderWarps.sendTransmissions(hops, reach, TransmitTrips::chainOver)) {
         end("another feature's warps are going");
      }
   }

   private static void holdUntilDeathTick(Vec3 from) {
      holdForDeathTick = false;
      waitingForDeathTick = true;
      heldFrom = from;
      LocalPlayer self = Minecraft.getInstance().player;
      heldSince = self == null ? 0 : self.tickCount;
      release = new Release();
      Logger.info("aotv pathfinder: leg " + legs + " held for the death tick, ticksLeft=" + DeathTick.ticksLeft());
   }

   private static boolean tickDeathTick(LocalPlayer self) {
      int left = DeathTick.ticksLeft();
      if (left < 0) {
         end("left the clear before the death tick");
         return false;
      } else if (!BlockPos.containing(self.position()).equals(BlockPos.containing(heldFrom))) {
         end("you moved while waiting for the death tick");
         return false;
      } else if (!release.due(left)) {
         if (self.tickCount - heldSince > 100) {
            end("the death tick never came round");
            return false;
         } else {
            return true;
         }
      } else {
         waitingForDeathTick = false;
         Logger.info(
            "aotv pathfinder: leg "
               + legs
               + " released on the death tick after "
               + (self.tickCount - heldSince)
               + " ticks, ticksLeft="
               + left
               + " (mark "
               + release.lastMark()
               + ")"
         );
         if (mode == Mode.BLATANT) {
            flyBlatant(leg);
         }

         return ours;
      }
   }

   private static String risk(ClientLevel level, TransmitPlanner$Hop hop) {
      double eye = 1.62;
      BlockPos to = BlockPos.containing(hop.to());
      Vec3 strict = InstantTransmission.cautious(level, hop.from(), eye, hop.yaw(), hop.pitch(), reach);
      Vec3 eyeBody = InstantTransmission.eyeBody(level, hop.from(), eye, hop.yaw(), hop.pitch(), reach);
      boolean sure = strict != null && BlockPos.containing(strict).equals(to);
      boolean brushes = InstantTransmission.brushes(level, hop.from(), eye, hop.yaw(), hop.pitch(), reach, hop.to());
      boolean eyeAgrees = eyeBody != null && BlockPos.containing(eyeBody).equals(to);
      return " ["
         + (sure ? "sure" : "UNSURE, strict " + (strict == null ? "nothing" : BlockPos.containing(strict).toShortString()))
         + (brushes ? ", brushes a block" : ", clear")
         + (eyeAgrees ? "" : ", eye-body " + (eyeBody == null ? "nothing" : BlockPos.containing(eyeBody).toShortString()))
         + "]";
   }

   private static void chainOver(String outcome) {
      if (ours) {
         if (arrived()) {
            end(null);
         } else {
            if (outcome != null) {
               Logger.info("aotv pathfinder: leg " + legs + " stopped: " + outcome);
            }

            if ("out of mana".equals(outcome)) {
               end("out of mana");
            } else {
               nextLeg();
            }
         }
      }
   }

   private static void nextLeg() {
      LocalPlayer self = Minecraft.getInstance().player;
      double left = self == null ? Double.MAX_VALUE : self.position().distanceTo(Vec3.atBottomCenterOf(goal));
      if (left < nearestYet - 2.0) {
         nearestYet = left;
         failures = 0;
      } else if (++failures >= 4) {
         end("couldn't get any nearer");
         return;
      }

      leg = null;
      relaunchAt = self == null ? 0 : self.tickCount + 1;
   }

   private static void legFailed(String why) {
      Logger.info("aotv pathfinder: leg " + legs + ": " + why);
      nextLeg();
   }

   private static boolean arrived() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return false;
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         return level == null
            ? false
            : TransmitPlanner.arrives(level, self.position(), Vec3.atBottomCenterOf(goal), InstantTransmission.stops(level, goal.below()), within + 0.5);
      }
   }

   private static void end(String outcome) {
      Consumer<String> done = onDone;
      if (planning) {
         NavPlanner.cancel(ticket);
      }

      if (PathfinderWarps.transmitting()) {
         PathfinderWarps.cancel();
      }

      Logger.info(
         "aotv pathfinder: trip to "
            + (goal == null ? "?" : goal.toShortString())
            + " over after "
            + legs
            + " leg(s): "
            + (outcome == null ? "arrived" : outcome)
            + (tripStart == null ? "" : "; " + TransmissionRecorder.tally().minus(tripStart).brief())
      );
      tripStart = null;
      standDown();
      if (done != null) {
         done.accept(outcome);
      }
   }

   private static void standDown() {
      holdForDeathTick = false;
      waitingForDeathTick = false;
      heldFrom = null;
      ours = false;
      tripBody = null;
      tripLevel = null;
      planning = false;
      ticket = -1;
      onDone = null;
      leg = null;
      relaunchAt = -1;
      endLegitHop();
   }

   private static void beginLegitHop() {
      legitHopTick = Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.tickCount;
      hand.reset();
      solved = null;
      solvedFrom = null;
      aimSince = 0;
      armed = false;
      pressedAt = -1;
   }

   private static void endLegitHop() {
      armed = false;
      pressedAt = -1;
      press.reset();
   }

   private static void tickLegit(LocalPlayer self, ClientLevel level) {
      int tick = self.tickCount;
      if (pressedAt >= 0) {
         if (teleports <= teleportsAtPress) {
            if (tick - pressedAt > 30) {
               legFailed("the server did not move you for a press");
               return;
            }

            return;
         }

         TransmitPlanner$Hop hop = (TransmitPlanner$Hop)leg.hops().get(hopIndex);
         boolean planned = lastTeleport != null && BlockPos.containing(lastTeleport).equals(BlockPos.containing(hop.to()));
         Logger.info(
            "aotv pathfinder: legit hop "
               + (hopIndex + 1)
               + "/"
               + leg.hops().size()
               + " landed at "
               + fmt(lastTeleport)
               + (planned ? " = planned" : ", planned " + fmt(hop.to()))
         );
         hopIndex++;
         if (!planned || hopIndex >= leg.hops().size()) {
            if (planned && leg.arrives() && arrived()) {
               end(null);
            } else {
               nextLeg();
            }

            return;
         }

         beginLegitHop();
      }

      if (self.isShiftKeyDown()) {
         end("let go of sneak first");
      } else {
         Integer slot = InstantTransmission.slot(self);
         if (slot == null) {
            end("no Aspect of the Void on the hotbar");
         } else if (self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
         } else {
            TransmitPlanner$Hop hop = (TransmitPlanner$Hop)leg.hops().get(hopIndex);
            BlockPos block = BlockPos.containing(hop.to());
            Vec3 feet = self.position();
            if (solved == null || !feet.equals(solvedFrom)) {
               Hop as = new Hop(solved != null ? solved : new Aim(hop.yaw(), hop.pitch()), BlockPos.containing(feet), block, hop.to(), null);
               solved = PathfinderWarps.openingTransmission(level, feet, as, reach);
               if (solved == null && !self.onGround()) {
                  solved = widely(level, feet, block, self.getYRot(), self.getXRot());
               }

               solvedFrom = feet;
               if (solved == null && !self.onGround() && feet.y > hop.from().y - 0.5 && aimSince <= 30) {
                  hand.step(self, hop.yaw(), hop.pitch(), Style.WARP);
                  aimSince++;
                  return;
               }

               if (solved == null) {
                  legFailed(
                     "no heading from " + fmt(feet) + " lands in " + block.toShortString() + " (" + (self.tickCount - legitHopTick) + " tick(s) into the hop)"
                  );
                  return;
               }
            }

            boolean lands = transmitsTo(level, feet, self.getYRot(), self.getXRot(), block);
            if (armed && !lands) {
               armed = false;
            }

            if (!armed) {
               if (!lands || !hand.settled() || aimSince <= 0) {
                  hand.step(self, solved.yaw(), solved.pitch(), Style.WARP);
                  if (++aimSince > 30) {
                     legFailed("the camera could not be put on the hop to " + block.toShortString());
                  }

                  return;
               }

               armed = true;
            }

            if (waitingForDeathTick) {
               press.arm("aotv pathfinder hop " + (hopIndex + 1) + " on the death tick");
            } else {
               if (press.click("aotv pathfinder hop " + (hopIndex + 1))) {
                  pressedAt = tick;
                  teleportsAtPress = teleports;
               } else if (++aimSince > 50) {
                  end("the right click could not be made (let go of right click)");
               }
            }
         }
      }
   }

   private static Aim widely(ClientLevel level, Vec3 feet, BlockPos block, float yaw, float pitch) {
      List<float[]> tries = new ArrayList();
      TransmitPlanner.floorHeadings(feet, block, reach, tries);
      Collections.addAll(tries, TransmitPlanner.headings(reach));
      Aim best = null;
      double nearest = Double.MAX_VALUE;

      for (float[] heading : tries) {
         if (transmitsTo(level, feet, heading[0], heading[1], block)) {
            double turn = Math.abs(Mth.wrapDegrees(heading[0] - yaw)) + Math.abs(heading[1] - pitch);
            if (turn < nearest) {
               nearest = turn;
               best = new Aim(heading[0], heading[1]);
            }
         }
      }

      return best;
   }

   private static boolean transmitsTo(ClientLevel level, Vec3 feet, float yaw, float pitch, BlockPos block) {
      Vec3 to = InstantTransmission.landing(level, feet, 1.62, yaw, pitch, reach);
      return to != null && BlockPos.containing(to).equals(block);
   }

   private static void onPreTick(PreClientTickEvent event) {
      press.beginTick();
      NavPlanner.tick();
      if (ours) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self != null) {
            ClientLevel refused = minecraft.level;
            if (refused instanceof ClientLevel && refused == tripLevel) {
               if (self == tripBody && !self.isDeadOrDying()) {
                  if (relaunchAt >= 0 && self.tickCount >= relaunchAt && !planning) {
                     if (arrived()) {
                        end(null);
                        return;
                     }

                     if (NavPlanner.busy()) {
                        if (self.tickCount - relaunchAt > 100) {
                           end("another feature kept the planner busy");
                        }

                        return;
                     }

                     String refusedx = launch();
                     if (refusedx != null) {
                        end(refusedx);
                     }

                     return;
                  }

                  if (waitingForDeathTick && !tickDeathTick(self)) {
                     return;
                  }

                  if (mode == Mode.LEGIT) {
                     if (leg != null && !planning && relaunchAt < 0) {
                        tickLegit(self, refused);
                     }

                     return;
                  }

                  if (PathfinderWarps.holdsHands() && (AutoRouteModule.I == null || !AutoRouteModule.I.isEnabled())) {
                     PathfinderWarps.tick();
                     SilentSwap.applyPending();
                  }

                  return;
               }

               end("you died");
               return;
            }
         }

         end("left the world");
      }
   }

   private static void onPacketSend(PacketSendEvent event) {
      if (ours && mode == Mode.LEGIT) {
         press.sawPacket(event.getPacket());
      }
   }

   private static void onRender3D(Render3DEvent event) {
      TransmitPlanner$Route drawn = leg;
      if (ours && drawn != null && Screens.worldOverlaysVisible() && AotvPathfinderModule.I != null && AotvPathfinderModule.I.showPath()) {
         int fill = 1078972927;

         for (TransmitPlanner$Hop hop : drawn.hops()) {
            Gizmos.line(hop.from().add(0.0, 0.1, 0.0), hop.to().add(0.0, 0.1, 0.0), -11546113, 2.0F).setAlwaysOnTop();
            Gizmos.cuboid(BlockPos.containing(hop.to()), GizmoStyle.strokeAndFill(-11546113, 2.0F, fill)).setAlwaysOnTop();
         }
      }
   }

   private static void onWorldChange(WorldEvent event) {
      if (ours) {
         end("the world changed");
      }
   }

   private static String fmt(Vec3 at) {
      return at == null ? "?" : String.format(Locale.ROOT, "%.2f,%.2f,%.2f", at.x, at.y, at.z);
   }

   private static final class TripPump {
      @EventHandler
      private void onPreTick(PreClientTickEvent event) {
         TransmitTrips.onPreTick(event);
      }

      @EventHandler
      private void onPacketSend(PacketSendEvent event) {
         TransmitTrips.onPacketSend(event);
      }

      @EventHandler
      private void onRender3D(Render3DEvent event) {
         TransmitTrips.onRender3D(event);
      }

      @EventHandler
      private void onWorldChange(WorldEvent event) {
         TransmitTrips.onWorldChange(event);
      }
   }
}
