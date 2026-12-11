package com.notmeower.client.autoroute.warp;

import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.autoroute.warp.EtherwarpHandler.Ending;
import com.notmeower.client.autoroute.warp.EtherwarpHandler.Hop;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.PathfinderWarps.Pacing;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.TeleportAck;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

public final class EtherwarpHandler {
   public static final String WAND = "Aspect of the Void";
   private static final List<String> WANDS = List.of("aspect of the void", "etherwarp conduit");
   private static final Input CROUCHING = new Input(false, false, false, false, false, true, false);
   private static final Input STANDING = new Input(false, false, false, false, false, false, false);
   private static final List<Aim> rotations = new ArrayList();
   private static final List<BlockPos> plan = new ArrayList();
   private static final List<Vec3> origins = new ArrayList();
   private static Vec3 startedAt;
   public static boolean verify = true;
   private static int chainUses;
   private static long lastUseNanos;
   private static int replyLatency = 2;
   private static long nextHopId;
   private static final List<Hop> inFlight = new ArrayList();
   private static final ArrayDeque<Vec3> replies = new ArrayDeque();
   private static final int MAX_QUEUED_REPLIES = 32;
   private static Vec3 lastKnown;
   private static Vec3 assumedFeet;
   private static Aim preparedAim;
   private static Vec3 preparedFeet;
   private static boolean releasePreparedAim;
   public static boolean pipeline = true;
   private static boolean offHandProbe;
   public static int perTick = 1;
   private static final int PROVEN_BURST_WIDTH = 8;
   private static final int SAFE_BURST_WIDTH = 10;
   public static boolean zeroTick = true;
   public static boolean fundSplits;
   private static int ceiling;
   private static int lastPerTick;
   private static int cleanBatches;
   private static final int CLEAN_BATCHES_TO_RECOVER = 6;
   private static int burstUses;
   private static int burstGranted;
   private static final int LANDING_TIMEOUT_TICKS = 40;
   private static int awaitingTicks;
   private static final double MATCH_TOLERANCE = 2.0;
   private static final double CORRECTION_RADIUS = 3.0;
   private static final int DRAIN_TIMEOUT_TICKS = 40;
   private static BlockPos collapsedAt;
   private static final int CROUCH_LEAD_TICKS = 1;
   private static int crouchedFor;
   private static boolean primed;
   private static Aim primedAim;
   private static int crouchSentAtLanding;
   private static boolean leadMintedThisTick;
   private static final SwapTicket swap = new SwapTicket();
   private static final int RELEASE_LINGER_TICKS = 40;
   private static int releaseIn;
   private static boolean lingerAfter = true;
   private static final int ONE_SHOT_RELEASE_TICKS = 1;
   private static Ending onFinish;
   private static volatile int landings;
   private static boolean busy;
   private static boolean hasShifted;
   private static boolean actedThisTick;
   private static int pendingCeiling = Integer.MAX_VALUE;
   private static boolean pendingReliable;
   private static boolean chainReliable;
   private static int sinceLanding = 1073741823;
   private static int sinceStanding = 1073741823;
   private static int chainCeiling = Integer.MAX_VALUE;
   private static boolean crouchIsOurs;
   private static long crouchHeldAt = -4611686018427387904L;
   private static boolean sneakAskedElsewhere;
   private static final long CROUCH_ECHO_MS = 1000L;
   static final double MAX_DRIFT_FROM_RECORDED = 2.0;

   public static Integer wandSlot() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self == null ? null : wandSlot(self);
   }

   public static Integer wandSlot(LocalPlayer self) {
      for (String wand : WANDS) {
         Integer slot = Hotbar.slotOf(self, wand);
         if (slot != null) {
            return slot;
         }
      }

      return null;
   }

   public static boolean isWand(ItemStack stack) {
      String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);

      for (String wand : WANDS) {
         if (name.contains(wand)) {
            return true;
         }
      }

      return false;
   }

   public static double wandRange(LocalPlayer self) {
      if (self != null) {
         for (String wand : WANDS) {
            if (Hotbar.slotOf(self, wand) != null) {
               return wand.equals("etherwarp conduit") ? 57.0 : 61.0;
            }
         }
      }

      return 61.0;
   }

   private static Vec3 landingFeet(BlockPos landing) {
      return new Vec3(landing.getX() + 0.5, landing.getY() + 0.05, landing.getZ() + 0.5);
   }

   static Vec3 onTheRing(Vec3 ring, double reportedY) {
      double slack = 1.0E-4;
      boolean plausible = reportedY >= ring.y - slack && reportedY <= ring.y + 0.05 + slack;
      return plausible ? new Vec3(ring.x, reportedY, ring.z) : ring.add(0.0, 0.05, 0.0);
   }

   public static void probeOffHand() {
      offHandProbe = true;
   }

   private static InteractionHand takeHand() {
      if (!offHandProbe) {
         return InteractionHand.MAIN_HAND;
      } else {
         offHandProbe = false;
         RouteWatch.note(
            "OFF-HAND PROBE — this one hop's use packet says OFF_HAND with the wand still in the main hand. A landing means Hypixel reads the held item rather than the packet's hand, and the hand is a free axis to split the once-a-tick grant on; no landing means it reads the hand, and the axis is closed."
         );
         return InteractionHand.OFF_HAND;
      }
   }

   public static int safeWidth() {
      return 10;
   }

   private EtherwarpHandler() {
   }

   public static synchronized void capNextChain(int warpsPerTick) {
      pendingCeiling = Math.max(1, warpsPerTick);
   }

   public static synchronized void reliableNextChain() {
      pendingReliable = true;
   }

   public static synchronized boolean send(List<Aim> newRotations, Ending onFinish) {
      return send(newRotations, List.of(), onFinish, false);
   }

   public static synchronized boolean send(List<Aim> newRotations, List<BlockPos> targets, Ending onFinish) {
      return send(newRotations, targets, onFinish, false);
   }

   public static synchronized boolean send(List<Aim> newRotations, List<BlockPos> targets, List<Vec3> feet, Ending onFinish) {
      return send(newRotations, targets, feet, onFinish, false);
   }

   public static synchronized boolean send(List<Aim> newRotations, List<BlockPos> targets, List<Vec3> feet, Ending onFinish, boolean instant) {
      boolean queued = send(newRotations, targets, onFinish, instant);
      if (queued) {
         origins.clear();
         origins.addAll(feet);
      }

      return queued;
   }

   public static synchronized boolean send(List<Aim> newRotations, List<BlockPos> targets, Ending onFinish, boolean instant) {
      boolean reliable = pendingReliable;
      pendingReliable = false;
      if (!rotations.isEmpty()) {
         return false;
      } else {
         EtherwarpHandler.onFinish = onFinish;
         lingerAfter = true;
         busy = true;
         chainCeiling = pendingCeiling;
         pendingCeiling = Integer.MAX_VALUE;
         chainReliable = reliable;
         chainUses = 0;
         rotations.addAll(newRotations);
         plan.clear();
         plan.addAll(targets);
         origins.clear();
         awaitingTicks = 0;
         inFlight.clear();
         replies.clear();
         burstUses = 0;
         burstGranted = 0;
         lastKnown = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.position();
         assumedFeet = null;
         hasShifted = true;
         boolean crouchAlreadyGood = (primed || releaseIn > 0) && landings == crouchSentAtLanding;
         primed = false;
         primedAim = null;
         if (crouchAlreadyGood) {
            releaseIn = 0;
            crouchedFor = 1;
            return true;
         } else {
            releaseIn = 0;
            crouchedFor = 0;
            ClientPacketListener connection = Minecraft.getInstance().getConnection();
            if (connection != null) {
               connection.send(new ServerboundPlayerInputPacket(CROUCHING));
               crouchSentAtLanding = landings;
               if (instant && zeroTick) {
                  connection.send(ServerboundClientTickEndPacket.INSTANCE);
                  crouchedFor = 1;
                  leadMintedThisTick = true;
               }
            }

            return true;
         }
      }
   }

   public static boolean primed() {
      return primed;
   }

   public static synchronized void prime(Aim aim) {
      if (rotations.isEmpty()) {
         primed = true;
         primedAim = aim;
         busy = true;
         lingerAfter = true;
      }
   }

   public static synchronized void endPrime() {
      if (primed) {
         primed = false;
         primedAim = null;
         if (rotations.isEmpty()) {
            SilentAim.release(EtherwarpHandler.class);
            releaseIn = 40;
         }
      }
   }

   private static void holdPrime(Minecraft minecraft) {
      ClientPacketListener connection = minecraft.getConnection();
      boolean landedSinceCrouch = landings != crouchSentAtLanding;
      if (hasShifted && !landedSinceCrouch) {
         if (crouchedFor >= 1) {
            if (primedAim != null) {
               if (minecraft.player != null) {
                  SilentAim.set(RotationUtils.continuous(minecraft.player, primedAim.yaw()), primedAim.pitch(), EtherwarpHandler.class);
               }

               return;
            }

            return;
         }

         crouchedFor++;
      } else {
         hasShifted = true;
         crouchedFor = 0;
      }

      if (connection != null) {
         connection.send(new ServerboundPlayerInputPacket(CROUCHING));
         crouchSentAtLanding = landings;
      }

      if (primedAim != null && minecraft.player != null) {
         SilentAim.set(RotationUtils.continuous(minecraft.player, primedAim.yaw()), primedAim.pitch(), EtherwarpHandler.class);
      }
   }

   public static synchronized void cancel() {
      Ending ending = onFinish;
      onFinish = null;
      swap.forget();
      rotations.clear();
      plan.clear();
      origins.clear();
      inFlight.clear();
      assumedFeet = null;
      preparedAim = null;
      preparedFeet = null;
      releasePreparedAim = false;
      SilentAim.release(EtherwarpHandler.class);
      startedAt = null;
      awaitingTicks = 0;
      burstUses = 0;
      burstGranted = 0;
      if (ending != null) {
         ending.accept(false);
      }

      if (hasShifted) {
         releaseIn = 40;
      }
   }

   public static synchronized void stop() {
      cancel();
      releaseIn = 0;
      if (hasShifted) {
         release();
      }
   }

   public static void landed() {
      landed(-1);
   }

   public static synchronized void landed(int teleportId) {
      Minecraft minecraft = Minecraft.getInstance();
      Vec3 at = minecraft.player == null ? null : minecraft.player.position();
      if (Dev.on() && (busy || !inFlight.isEmpty()) && at != null) {
         String candidates = (String)inFlight.stream().map(hop -> hop.id() + "→" + hop.landing().toShortString()).collect(Collectors.joining(", "));
         boolean localShift = minecraft.player.input != null && minecraft.player.input.keyPresses.shift();
         Logger.info(
            String.format(
               Locale.ROOT,
               "autoroute position received: teleport-id=%d, actual=%.5f,%.5f,%.5f, candidates=[%s], ticks-since-position=%d, local-shift=%s, pose=%s",
               teleportId,
               at.x,
               at.y,
               at.z,
               candidates,
               sinceLanding,
               localShift,
               minecraft.player.getPose()
            )
         );
      }

      landings++;
      sinceLanding = 0;
      if (at != null) {
         if (replies.size() >= 32) {
            replies.poll();
         }

         replies.addLast(at);
      }
   }

   public static int landings() {
      return landings;
   }

   public static int sinceLanding() {
      return sinceLanding;
   }

   public static int sinceStanding() {
      return sinceStanding;
   }

   public static boolean isBusy() {
      return !rotations.isEmpty();
   }

   public static boolean settled() {
      return inFlight.isEmpty();
   }

   public static void startingFrom(Vec3 feet) {
      startedAt = feet;
   }

   public static Vec3 declaredStart() {
      return startedAt;
   }

   public static boolean shifted() {
      return hasShifted;
   }

   public static void standUpNow() {
      if (hasShifted && rotations.isEmpty()) {
         releaseIn = 1;
      }
   }

   public static int rate() {
      if (perTick != lastPerTick) {
         lastPerTick = perTick;
         ceiling = Math.max(1, Math.min(perTick, 8));
         cleanBatches = 0;
         if (perTick > 10) {
            RouteWatch.note(
               "RATE CAPPED — asked for "
                  + perTick
                  + " a tick and holding at 10. Twelve fabricated ticks in one client tick ended the connection twice on 2026-08-27 and sixteen ended it once, so above ten is a kick rather than a slower route. The rate still has to climb there."
            );
         }
      }

      int asked = Math.max(1, Math.min(perTick, 10));
      return Math.max(1, Math.min(asked, rotations.isEmpty() ? ceiling : Math.min(ceiling, chainCeiling)));
   }

   public static boolean suppresses(ServerboundPlayerInputPacket packet) {
      return busy && !packet.input().shift();
   }

   public static void tick() {
      actedThisTick = false;
      leadMintedThisTick = false;
      sinceLanding++;
      sinceStanding++;
      if (releasePreparedAim && (!pipelining() || inFlight.isEmpty() || rotations.isEmpty())) {
         releasePreparedAim = false;
         SilentAim.release(EtherwarpHandler.class);
      }

      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         if (swap.dropped()) {
            RouteWatch.note("SWAP LOST — the wand swap for a fired burst was never served, so its teleports never went out; the chain was stopped");
            cancel();
         }

         checkLandings(minecraft);
         EyeCalibration.tick();
         if (rotations.isEmpty()) {
            drain();
            if (primed) {
               holdPrime(minecraft);
            } else {
               if (releaseIn > 0 && (walking(minecraft) || --releaseIn == 0)) {
                  release();
               }
            }
         } else {
            actedThisTick = true;
            if (!hasShifted) {
               hasShifted = true;
               crouchedFor = 0;
               ClientPacketListener connection = minecraft.getConnection();
               if (connection != null) {
                  connection.send(new ServerboundPlayerInputPacket(CROUCHING));
                  crouchSentAtLanding = landings;
               }
            } else if (crouchedFor < 1) {
               crouchedFor++;
               ClientPacketListener connection = minecraft.getConnection();
               if (connection != null) {
                  connection.send(new ServerboundPlayerInputPacket(CROUCHING));
                  crouchSentAtLanding = landings;
               }
            } else {
               if (landings != crouchSentAtLanding && pipelining() && chainUses > 0 && !nextNeedsSettle(minecraft)) {
                  crouchSentAtLanding = landings;
               }

               if (landings != crouchSentAtLanding) {
                  crouchedFor = 0;
                  ClientPacketListener connection = minecraft.getConnection();
                  if (connection != null) {
                     connection.send(new ServerboundPlayerInputPacket(CROUCHING));
                     crouchSentAtLanding = landings;
                  }
               } else if (!rotations.isEmpty()) {
                  if (holding(minecraft)) {
                     if (++awaitingTicks >= 40) {
                        String backedOff = learnFromRefusal();
                        RouteWatch.note(
                           "NEVER LANDED — "
                              + inFlight.size()
                              + " teleport(s) went out and the server never moved us for them in "
                              + awaitingTicks
                              + " tick(s) (last position packet "
                              + sinceLanding
                              + " tick(s) ago), aimed at "
                              + (String)inFlight.stream().map(hop -> hop.id() + "→" + hop.landing().toShortString()).collect(Collectors.joining(", "))
                              + ". Giving up on those landings and continuing from where we are."
                              + backedOff
                        );
                        giveUpOnUnaccountedHops();
                     }
                  } else if ((!pipeline || chainReliable) && preparedAim == null && !canBurst()) {
                     Aim rotation = (Aim)rotations.get(0);
                     BlockPos target = plan.isEmpty() ? null : (BlockPos)plan.get(0);
                     Vec3 origin = startedAt != null ? startedAt : sentFeet(minecraft);
                     startedAt = null;
                     Aim aimed = aimFor(rotation, target, origin);
                     if (aimed == null) {
                        rotations.remove(0);
                        if (!plan.isEmpty()) {
                           plan.remove(0);
                        }

                        if (!origins.isEmpty()) {
                           origins.remove(0);
                        }
                     } else if (!SilentAim.set(RotationUtils.continuous(minecraft.player, aimed.yaw()), aimed.pitch(), EtherwarpHandler.class)) {
                        RouteWatch.note("CHAIN STOPPED — another module owns silent aim, so the etherwarp was not fired with a heading the server would reject");
                        cancel();
                     } else {
                        preparedAim = aimed;
                        preparedFeet = origin;
                     }
                  } else {
                     fire(minecraft);
                  }
               }
            }
         }
      }
   }

   public static void lateTick() {
      Minecraft minecraft = Minecraft.getInstance();
      if (!actedThisTick
         && !rotations.isEmpty()
         && hasShifted
         && crouchedFor >= 1
         && (pipeline && !chainReliable || preparedAim != null || canBurst())
         && minecraft.player != null
         && !holding(minecraft)) {
         fire(minecraft);
      }
   }

   private static boolean canBurst() {
      return zeroTick && !chainReliable && rate() > 1 && rotations.size() > 1;
   }

   private static void fire(Minecraft minecraft) {
      Integer slot = wandSlot();
      if (slot == null) {
         Logger.warn("etherwarp cancelled, no wand on the hotbar, wand=Aspect of the Void");
         cancel();
      } else {
         int wanted = rate();
         int allowed = zeroTick && !chainReliable ? wanted : 1;
         if (!zeroTick && wanted > 1) {
            RouteWatch.note("0T is off, so this tick carries 1 teleport instead of " + wanted);
         }

         if (allowed > 1 && leadMintedThisTick) {
            allowed--;
         }

         boolean hadPrepared = preparedAim != null;
         List<Aim> burst = new ArrayList();

         while (burst.size() < allowed && !rotations.isEmpty()) {
            Aim rotation = (Aim)rotations.get(0);
            BlockPos target = plan.isEmpty() ? null : (BlockPos)plan.get(0);
            boolean usedStartedAt = false;
            boolean recordedOrigin = !origins.isEmpty();
            Vec3 origin;
            if (preparedAim != null) {
               origin = preparedFeet;
            } else if (recordedOrigin) {
               origin = onTheRing((Vec3)origins.get(0), sentFeet(minecraft).y);
            } else if (!inFlight.isEmpty() && assumedFeet != null) {
               origin = assumedFeet;
            } else if (startedAt != null) {
               origin = startedAt;
               usedStartedAt = true;
            } else {
               origin = sentFeet(minecraft);
            }

            Aim aimed = preparedAim != null ? preparedAim : aimFor(rotation, target, origin);
            if (!recordedOrigin && aimed != null && driftedOffTheRecordedLine(target, origin, aimed)) {
               RouteWatch.note(
                  "LOST THE LINE — the hop aimed at "
                     + target.toShortString()
                     + " was recorded from a block "
                     + String.format(Locale.ROOT, "%.2f", Etherwarps.offTheLine(Etherwarps.eyeAt(origin), target, aimed))
                     + " off the line we are standing on, and a recorded heading fired from the wrong block goes wherever that ray happens to hit. Stopping here rather than firing the rest of the route from a place the player never reached — usually the hop before this one was dropped."
               );
               cancel();
               return;
            }

            if (aimed == null) {
               rotations.remove(0);
               if (!plan.isEmpty()) {
                  plan.remove(0);
               }

               if (!origins.isEmpty()) {
                  origins.remove(0);
               }

               if (usedStartedAt) {
                  startedAt = null;
               }
            } else {
               if (!burst.isEmpty()
                  && (
                     mustLeadTheTick(minecraft.level, origin, target, aimed)
                        || recordedOrigin && !Etherwarps.settleProof(minecraft.level, (Vec3)origins.get(0), aimed)
                  )) {
                  break;
               }

               BlockPos landing = target == null ? null : predict(origin, aimed);
               BlockPos standingLanding = target == null ? null : landingAt(minecraft, origin, aimed, 1.62);
               BlockPos recorded = recordedLanding(minecraft.level, target);
               boolean stanceSensitive = requiresConfirmation(landing, standingLanding, recorded);
               rotations.remove(0);
               if (!plan.isEmpty()) {
                  plan.remove(0);
               }

               if (!origins.isEmpty()) {
                  origins.remove(0);
               }

               if (usedStartedAt) {
                  startedAt = null;
               }

               preparedAim = null;
               preparedFeet = null;
               if (Debug.on("autoroute")) {
                  Debug.log(
                     "autoroute",
                     "etherwarp hop "
                        + (rotations.size() + 1)
                        + " left after this: target "
                        + (target == null ? "none (heading only)" : target.toShortString())
                        + ", from "
                        + BlockPos.containing(origin).toShortString()
                        + ", predicted landing "
                        + (landing == null ? "nothing in range" : landing.toShortString())
                        + (rotations.isEmpty() ? ", last hop" : ", verify " + verify)
                  );
               }

               if (target != null) {
                  if (landing == null) {
                     landing = recorded;
                  }

                  if (!landing.equals(recorded)) {
                     RouteWatch.note(
                        "OFF ROUTE — hop "
                           + (nextHopId + 1L)
                           + " lands on "
                           + landing.toShortString()
                           + " rather than the recorded "
                           + recorded.toShortString()
                           + " ("
                           + landing.distManhattan(recorded)
                           + " off). The hop after it is aimed from where it really goes, but any ring authored at the recorded landing is now a block the player will not be standing on."
                     );
                  }

                  Hop hop = new Hop(
                     ++nextHopId,
                     target,
                     landing,
                     BlockPos.containing(origin),
                     rotation,
                     aimed,
                     origin,
                     standingLanding,
                     stanceSensitive,
                     minecraft.player.tickCount
                  );
                  inFlight.add(hop);
                  if (Dev.on()) {
                     Logger.info(
                        String.format(
                           Locale.ROOT,
                           "autoroute warp queued: id=%d, from=%.5f,%.5f,%.5f, recorded-aim=%.5f/%.5f, sent-aim=%.5f/%.5f, target=%s(%s), feet-space=%s, head-space=%s, predicted-landing=%s, standing-landing=%s, stance-sensitive=%s, split=%s, in-flight=%d",
                           hop.id(),
                           origin.x,
                           origin.y,
                           origin.z,
                           rotation.yaw(),
                           rotation.pitch(),
                           aimed.yaw(),
                           aimed.pitch(),
                           target.toShortString(),
                           Etherwarps.name(minecraft.level, target),
                           Etherwarps.name(minecraft.level, landing),
                           Etherwarps.name(minecraft.level, landing.above()),
                           landing.toShortString(),
                           standingLanding == null ? "none" : standingLanding.toShortString(),
                           stanceSensitive,
                           zeroTick,
                           inFlight.size()
                        )
                     );
                  }

                  assumedFeet = landingFeet(landing);
                  awaitingTicks = 0;
               }

               burst.add(aimed);
            }
         }

         if (!burst.isEmpty()) {
            actedThisTick = true;
            chainUses = chainUses + burst.size();
            lastUseNanos = System.nanoTime();
            boolean last = rotations.isEmpty();
            boolean claimAim = burst.size() > 1 || !hadPrepared;
            swap.request(slot, "etherwarp", () -> warp(burst, last, claimAim));
            if (!pipeline || chainReliable) {
               releasePreparedAim = true;
            }
         }
      }
   }

   private static void drain() {
      if (inFlight.isEmpty()) {
         awaitingTicks = 0;
      } else if (++awaitingTicks >= 40) {
         if (collapsedAt != null) {
            RouteWatch.note(
               "dropping the "
                  + inFlight.size()
                  + " hop(s) the collapsed burst never flew, and stopping the chain: the player is standing somewhere the route never asked to go, so every heading behind this one would be fired from the wrong block."
            );
            collapsedAt = null;
            giveUpOnUnaccountedHops();
            cancel();
         } else {
            String backedOff = learnFromRefusal();
            RouteWatch.note(
               "NEVER LANDED — "
                  + inFlight.size()
                  + " teleport(s) went out and the server never moved us for them in "
                  + awaitingTicks
                  + " tick(s) (last position packet "
                  + sinceLanding
                  + " tick(s) ago), aimed at "
                  + (String)inFlight.stream().map(hop -> hop.id() + "→" + hop.landing().toShortString()).collect(Collectors.joining(", "))
                  + ". Giving up on those landings; the route carries on from where we are."
                  + backedOff
            );
            giveUpOnUnaccountedHops();
         }
      }
   }

   private static void giveUpOnUnaccountedHops() {
      inFlight.clear();
      replies.clear();
      assumedFeet = null;
      burstUses = 0;
      burstGranted = 0;
      awaitingTicks = 0;
   }

   private static String whyItCollapsed(Minecraft minecraft, Hop head) {
      if (minecraft.level != null && head.feet() != null && head.sentAim() != null) {
         BlockPos stop = Etherwarps.hit(minecraft.level, Etherwarps.eyeAt(head.feet()), head.sentAim().yaw(), head.sentAim().pitch());
         return stop != null && Etherwarps.support(minecraft.level, stop) != null
            ? " Every use reached the server inside one client tick, so only the final aim survived and the ability fired once."
            : " And the cause is hop "
               + head.id()
               + ", not the tick splitting: its own heading "
               + String.format(Locale.ROOT, "%.5f/%.5f", head.sentAim().yaw(), head.sentAim().pitch())
               + " fired from "
               + String.format(Locale.ROOT, "%.2f,%.2f,%.2f", head.feet().x, head.feet().y, head.feet().z)
               + " reaches "
               + (stop == null ? "nothing in range" : stop.toShortString() + " (" + Etherwarps.name(minecraft.level, stop) + "), which has no landing")
               + ", so the server refused it and left the player standing there — and the hop behind it fired from a position that had not moved. Re-record hop "
               + head.id()
               + " from "
               + head.landing().toShortString()
               + "; it is on a knife edge.";
      } else {
         return "";
      }
   }

   private static boolean collapsedInto(Minecraft minecraft, Hop head, BlockPos landedPos) {
      if (minecraft.level != null && inFlight.size() >= 2) {
         Hop tail = (Hop)inFlight.get(inFlight.size() - 1);
         BlockPos hit = Etherwarps.hit(minecraft.level, Etherwarps.eyeAt(head.feet()), tail.sentAim().yaw(), tail.sentAim().pitch());
         BlockPos support = Etherwarps.support(minecraft.level, hit);
         return support != null && matchesLanding(support.above(), landedPos);
      } else {
         return false;
      }
   }

   private static String learnFromRefusal() {
      if (pipelining()) {
         return "";
      } else {
         boolean partialGrant = burstGranted > 0 && burstUses > 0 && burstGranted < burstUses;
         if (partialGrant && ceiling > 1) {
            String backedOff = " Firing " + (ceiling - 1) + " a tick now, down from " + ceiling + " (" + burstGranted + " of " + burstUses + " answered).";
            ceiling--;
            cleanBatches = 0;
            return backedOff;
         } else {
            return "";
         }
      }
   }

   private static boolean holding(Minecraft minecraft) {
      if (inFlight.isEmpty()) {
         return false;
      } else if (pipelining() && !nextNeedsSettle(minecraft)) {
         String wait = PathfinderWarps.pace(pacing(minecraft));
         if (wait != null && Dev.on()) {
            Logger.info("autoroute chain held a tick: " + wait + ", " + inFlight.size() + " out, replies taking " + replyLatency + " tick(s)");
         }

         return wait != null;
      } else {
         return true;
      }
   }

   private static boolean pipelining() {
      return pipeline && !chainReliable && (!zeroTick || rate() <= 1);
   }

   private static boolean nextNeedsSettle(Minecraft minecraft) {
      if (!origins.isEmpty() && !rotations.isEmpty() && minecraft.level != null) {
         Vec3 ring = (Vec3)origins.get(0);
         Aim recorded = (Aim)rotations.get(0);
         BlockPos target = plan.isEmpty() ? null : (BlockPos)plan.get(0);
         return !Etherwarps.settleProof(minecraft.level, ring, recorded) || target != null && !Etherwarps.lands(minecraft.level, ring, target, recorded);
      } else {
         return false;
      }
   }

   private static Pacing pacing(Minecraft minecraft) {
      boolean pinging = ServerClock.pinging();
      return new Pacing(
         minecraft.player.tickCount,
         System.nanoTime(),
         Math.max(1, chainUses),
         0L,
         lastUseNanos,
         pinging,
         pinging && ServerClock.stalled(),
         0,
         pinging ? ServerClock.ticksSince(lastUseNanos) : 0,
         inFlight.size(),
         ((Hop)inFlight.get(0)).tick(),
         replyLatency
      );
   }

   private static void checkLandings(Minecraft minecraft) {
      while (!replies.isEmpty() && !inFlight.isEmpty()) {
         Vec3 at = (Vec3)replies.poll();
         BlockPos landedPos = BlockPos.containing(at);
         Hop head = (Hop)inFlight.get(0);
         if (matchesLanding(head.landing(), landedPos)) {
            credit(0, head, landedPos, at, "", false);
         } else if (matchesStandingLanding(head.stanceSensitive(), head.standingLanding(), landedPos)) {
            credit(0, head, landedPos, at, ", via=standing-eye", true);
         } else {
            double dCrouched = landedPos.distSqr(head.landing());
            double dStanding = head.standingLanding() == null ? Double.MAX_VALUE : landedPos.distSqr(head.standingLanding());
            double nearest = Math.min(dCrouched, dStanding);
            if (nearest <= 4.0) {
               String via = ", via=near-miss(" + String.format(Locale.ROOT, "%.2f", Math.sqrt(nearest)) + ")";
               credit(0, head, landedPos, at, via, true);
            } else if (inFlight.size() > 1 && collapsedInto(minecraft, head, landedPos) && pipelining()) {
               RouteWatch.note(
                  "RESOLVED LATE — hop "
                     + head.id()
                     + " was cast with a later hop's heading and landed on "
                     + landedPos.toShortString()
                     + ". Stopping the chain here."
               );
               lastKnown = at;
               cancel();
            } else if (inFlight.size() > 1 && collapsedInto(minecraft, head, landedPos)) {
               collapsedAt = landedPos;
               RouteWatch.note(
                  "BURST COLLAPSED — all "
                     + inFlight.size()
                     + " teleport(s) came back as one, at "
                     + landedPos.toShortString()
                     + ", which is this burst's last heading fired from where its first hop started. Not one of the hops we asked for happened; stopping rather than carrying on from here."
                     + whyItCollapsed(minecraft, head)
               );
               lastKnown = at;
               awaitingTicks = 39;
            } else if (lastKnown != null && at.distanceToSqr(lastKnown) <= 9.0) {
               Logger.info(
                  "autoroute correction ignored: actual="
                     + landedPos.toShortString()
                     + " is "
                     + String.format(Locale.ROOT, "%.2f", at.distanceTo(lastKnown))
                     + " blocks from where we last stood ("
                     + inFlight.size()
                     + " hop(s) still in flight)"
               );
               lastKnown = at;
            } else {
               displace(landedPos, at);
            }
         }
      }

      if (!replies.isEmpty() && inFlight.isEmpty()) {
         lastKnown = (Vec3)replies.peekLast();
         replies.clear();
      }
   }

   private static void credit(int index, Hop arrived, BlockPos landedPos, Vec3 at, String via, boolean offCanonical) {
      if (index > 0) {
         Logger.info(
            "autoroute warp overtaken: "
               + (String)inFlight.subList(0, index).stream().map(hop -> hop.id() + "→" + hop.landing().toShortString()).collect(Collectors.joining(", "))
               + " — answered by later replies, their own landings were never observed"
         );
      }

      logLanding(arrived, landedPos, true, via);
      if (offCanonical) {
         RouteWatch.note(
            "landed on "
               + arrived.id()
               + "'s "
               + (via.contains("standing") ? "standing-eye destination " : "predicted landing ")
               + landedPos.toShortString()
               + " rather than exactly on the crouched "
               + arrived.landing().toShortString()
               + " — continuing"
         );
         EyeCalibration.record(arrived.feet(), arrived.sentAim(), landedPos);
      } else if (verify) {
         RouteWatch.landed(arrived.landing(), arrived.from(), arrived.sentAim(), arrived.feet(), landedPos);
      }

      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         replyLatency = Math.max(2, Math.min(15, self.tickCount - arrived.tick()));
      }

      inFlight.subList(0, index + 1).clear();
      lastKnown = at;
      awaitingTicks = 0;
      burstGranted++;
      if (inFlight.isEmpty()) {
         assumedFeet = null;
         cleanBatches++;
         if (cleanBatches >= 6 && ceiling < Math.max(1, Math.min(perTick, 10))) {
            ceiling++;
            cleanBatches = 0;
            RouteWatch.note("RATE UP — 6 batches answered in full, so the rate goes back up to " + ceiling + " a tick");
         }
      }
   }

   private static void displace(BlockPos landedPos, Vec3 at) {
      String candidates = (String)inFlight.stream().map(hop -> hop.id() + "→" + hop.landing().toShortString()).collect(Collectors.joining(", "));
      Logger.warn("autoroute warp displaced: actual=" + landedPos.toShortString() + ", candidates=[" + candidates + "]");
      if (pipelining() && inFlight.size() > 1) {
         RouteWatch.note(
            "DISPLACED — the server put us on "
               + landedPos.toShortString()
               + ", which matches none of the predicted landings ["
               + candidates
               + "], with "
               + (inFlight.size() - 1)
               + " more teleport(s) already out behind it. Stopping the chain here."
         );
         lastKnown = at;
         cancel();
      } else {
         RouteWatch.note(
            "DISPLACED — the server put us on "
               + landedPos.toShortString()
               + ", which matches none of the burst's predicted landings ["
               + candidates
               + "]. Dropping those landings and continuing; remaining headings will be re-solved from where we actually stand"
         );
         giveUpOnUnaccountedHops();
         lastKnown = at;
      }
   }

   private static void logLanding(Hop hop, BlockPos actual, boolean matched, String via) {
      BlockPos recorded = recordedLanding(Minecraft.getInstance().level, hop.target());
      RouteWatch.landedHop(Math.sqrt(actual.distSqr(hop.landing())), recorded == null ? 0 : actual.distManhattan(recorded));
      scoreOrigins(hop, actual);
      if (recorded != null && !actual.equals(recorded)) {
         RouteWatch.note(
            String.format(
               Locale.ROOT,
               "MISLANDED — hop %d left %s on %.5f/%.5f and the server put us on %s, not the recorded %s (%d block(s) out). The client predicted %s%s. Re-record this hop: stand on %s and run the land command, or nudge the crosshair and re-aim it.",
               hop.id(),
               hop.from().toShortString(),
               hop.sentAim().yaw(),
               hop.sentAim().pitch(),
               actual.toShortString(),
               recorded.toShortString(),
               actual.distManhattan(recorded),
               hop.landing().toShortString(),
               hop.stanceSensitive()
                  ? ", and it is stance-sensitive: the standing eye would land "
                     + (hop.standingLanding() == null ? "nothing" : hop.standingLanding().toShortString())
                  : "",
               actual.toShortString()
            )
         );
      }

      if (Dev.on()) {
         Logger.info(
            String.format(
               Locale.ROOT,
               "autoroute warp landed: id=%d, from=%s, recorded-aim=%.5f/%.5f, sent-aim=%.5f/%.5f, target=%s, predicted-landing=%s, actual-landing=%s, distance=%.2f, off-route=%s, matched=%s%s",
               hop.id(),
               hop.from().toShortString(),
               hop.recordedAim().yaw(),
               hop.recordedAim().pitch(),
               hop.sentAim().yaw(),
               hop.sentAim().pitch(),
               hop.target() == null ? "none" : hop.target().toShortString(),
               hop.landing().toShortString(),
               actual.toShortString(),
               Math.sqrt(actual.distSqr(hop.landing())),
               recorded == null ? "n/a" : String.valueOf(actual.distManhattan(recorded)),
               matched,
               via
            )
         );
      }
   }

   private static void scoreOrigins(Hop hop, BlockPos actual) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && hop.feet() != null && hop.sentAim() != null) {
         BlockPos offset = landingFrom(minecraft, hop.feet(), hop.sentAim());
         BlockPos raw = landingFrom(minecraft, hop.feet().subtract(0.0, 0.05, 0.0), hop.sentAim());
         if (offset != null && raw != null && !offset.equals(raw)) {
            RouteWatch.scoredOrigin(actual.equals(offset), actual.equals(raw));
         }
      }
   }

   private static BlockPos landingFrom(Minecraft minecraft, Vec3 feet, Aim aim) {
      BlockPos hit = Etherwarps.hit(minecraft.level, Etherwarps.eyeAt(feet), aim.yaw(), aim.pitch());
      BlockPos support = Etherwarps.support(minecraft.level, hit);
      return support == null ? null : support.above();
   }

   public static Input inputOverride(Input input) {
      if (hasShifted) {
         crouchHeldAt = System.currentTimeMillis();
      }

      sneakAskedElsewhere = input.shift();
      if (!busy || !hasShifted) {
         LocalPlayer self = Minecraft.getInstance().player;
         crouchIsOurs = crouchIsOurs && !input.shift() && self != null && self.isCrouching();
         return null;
      } else if (input.shift()) {
         crouchIsOurs = false;
         return null;
      } else {
         crouchIsOurs = true;
         return new Input(input.forward(), input.backward(), input.left(), input.right(), input.jump(), true, input.sprint());
      }
   }

   public static boolean crouchIsOurs() {
      return !sneakAskedElsewhere && (crouchIsOurs || hasShifted || System.currentTimeMillis() - crouchHeldAt < 1000L);
   }

   private static boolean walking(Minecraft minecraft) {
      if (minecraft.player != null && minecraft.player.input != null) {
         Input keys = minecraft.player.input.keyPresses;
         return keys.forward() || keys.backward() || keys.left() || keys.right() || keys.jump();
      } else {
         return false;
      }
   }

   static boolean driftedOffTheRecordedLine(BlockPos target, Vec3 feet, Aim recorded) {
      return target != null && feet != null && recorded != null ? Etherwarps.offTheLine(Etherwarps.eyeAt(feet), target, recorded) > 2.0 : false;
   }

   static boolean mustLeadTheTick(BlockGetter level, Vec3 feet, BlockPos target, Aim aimed) {
      return level != null && feet != null && target != null && aimed != null && !Etherwarps.lands(level, feet, target, aimed);
   }

   static Aim aimFor(Aim recorded, BlockPos target, Vec3 feet) {
      Minecraft minecraft = Minecraft.getInstance();
      if (target != null && minecraft != null && minecraft.player != null && minecraft.level != null && feet != null) {
         if (!Etherwarps.lands(minecraft.level, feet, target, recorded)) {
            Logger.warn(
               "autoroute authored aim differs from live geometry; preserving recorded heading: " + Etherwarps.explain(minecraft.level, feet, target, recorded)
            );
         }

         return recorded;
      } else {
         return recorded;
      }
   }

   static BlockPos landingAt(Minecraft minecraft, Vec3 feet, Aim aim, double eyeHeight) {
      if (minecraft != null && minecraft.level != null && feet != null && aim != null) {
         BlockPos hit = Etherwarps.hit(minecraft.level, feet.add(0.0, eyeHeight, 0.0), aim.yaw(), aim.pitch());
         BlockPos support = Etherwarps.support(minecraft.level, hit);
         return support == null ? null : support.above();
      } else {
         return null;
      }
   }

   static boolean requiresConfirmation(BlockPos crouchedLanding, BlockPos standingLanding, BlockPos recordedLanding) {
      return recordedLanding != null
         && (crouchedLanding == null || !crouchedLanding.equals(recordedLanding) || !Objects.equals(crouchedLanding, standingLanding));
   }

   static BlockPos recordedLanding(BlockGetter level, BlockPos target) {
      if (target == null) {
         return null;
      } else {
         BlockPos support = level == null ? null : Etherwarps.support(level, target);
         return support == null ? target.above() : support.above();
      }
   }

   static boolean matchesLanding(BlockPos expected, BlockPos actual) {
      return Objects.equals(expected, actual);
   }

   static boolean matchesStandingLanding(boolean stanceSensitive, BlockPos standingLanding, BlockPos actual) {
      return stanceSensitive && standingLanding != null && matchesLanding(standingLanding, actual);
   }

   private static Vec3 sentFeet(Minecraft minecraft) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)minecraft.player;
      return new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY(), sent.ashfall$lastSentZ());
   }

   private static BlockPos predict(Vec3 feet, Aim rotation) {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player != null && minecraft.level != null ? Etherwarps.landingFrom(feet, rotation.yaw(), rotation.pitch()) : null;
   }

   private static void warp(List<Aim> burst, boolean last, boolean claimAim) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.gameMode != null && minecraft.level != null && minecraft.player != null) {
         RouteWatch.expectingLanding();
         burstUses = inFlight.size();
         burstGranted = 0;
         ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
         ClientPacketListener connection = minecraft.getConnection();
         boolean splitting = zeroTick && burst.size() > 1;
         if (claimAim) {
            Aim snapped = (Aim)burst.get(burst.size() - 1);
            if (SilentAim.set(RotationUtils.continuous(minecraft.player, snapped.yaw()), snapped.pitch(), EtherwarpHandler.class)) {
               releasePreparedAim = true;
            } else {
               RouteWatch.note("NOT SILENT — another module owns silent aim, so this burst's heading went on the camera instead of behind it");
               RotationUtils.face(minecraft.player, snapped.yaw(), snapped.pitch());
            }
         }

         int owed = splitting ? burst.size() : 0;
         int funded = fundSplits && owed > 0 ? TickBlink.withdraw(owed) : 0;
         RouteWatch.fired(burst.size(), owed - funded);
         if (Dev.on() && owed > 0) {
            Logger.info(
               String.format(Locale.ROOT, "autoroute burst funding: owed=%d, funded=%d, unfunded=%d, bank=%d", owed, funded, owed - funded, TickBlink.charge())
            );
         }

         TickBlink.beginForeign();

         try {
            for (int i = 0; i < burst.size(); i++) {
               Aim rotation = (Aim)burst.get(i);
               if (i > 0 && splitting && connection != null) {
                  connection.send(ServerboundClientTickEndPacket.INSTANCE);
               }

               InteractionHand hand = takeHand();
               boolean held = SilentAim.heldBy(EtherwarpHandler.class);
               float useYaw = held && i == burst.size() - 1
                  ? SilentAim.yaw()
                  : RotationUtils.unwrap(rotation.yaw(), held ? SilentAim.yaw() : minecraft.player.getYRot());
               if (i > 0 && splitting && connection != null) {
                  connection.send(new Rot(useYaw, rotation.pitch(), minecraft.player.onGround(), minecraft.player.horizontalCollision));
                  SilentAim.told(minecraft.player, useYaw, rotation.pitch());
               }

               ((MultiPlayerGameModeAccessor)minecraft.gameMode)
                  .ashfall$startPrediction(minecraft.level, sequence -> new ServerboundUseItemPacket(hand, sequence, useYaw, rotation.pitch()));
               if (TeleportAck.predict()) {
                  Debug.log("autoroute", "etherwarp pre-acknowledged the teleport for hop " + (i + 1));
               }

               if (Dev.on()) {
                  Logger.info(
                     String.format(
                        Locale.ROOT,
                        "autoroute warp emitted: burst=%d/%d, server-rotation=%.5f/%.5f, use-rotation=%.5f/%.5f, zerotick=%s, pipeline=%s",
                        i + 1,
                        burst.size(),
                        useYaw,
                        rotation.pitch(),
                        useYaw,
                        rotation.pitch(),
                        !zeroTick ? "off" : "0T 1",
                        pipeline
                     )
                  );
               }

               Debug.log("autoroute", String.format(Locale.ROOT, "etherwarp split %d/%d facing %.5f %.5f", i + 1, burst.size(), useYaw, rotation.pitch()));
            }

            if (splitting && connection != null) {
               connection.send(ServerboundClientTickEndPacket.INSTANCE);
            }
         } finally {
            TickBlink.endForeign();
         }

         if (last) {
            if (onFinish != null) {
               onFinish.accept(true);
            }

            onFinish = null;
            releaseIn = lingerAfter ? 40 : 1;
         }
      }
   }

   private static void release() {
      busy = false;
      hasShifted = false;
      crouchedFor = 0;
      sinceStanding = 0;
      releaseIn = 0;
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection != null) {
         connection.send(new ServerboundPlayerInputPacket(standingInput()));
      }
   }

   private static Input standingInput() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.player.input != null) {
         Input keys = minecraft.player.input.keyPresses;
         return new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), keys.jump(), false, keys.sprint());
      } else {
         return STANDING;
      }
   }

   public static synchronized boolean sendOnce(Aim aim, BlockPos landing, boolean instant) {
      if (!send(List.of(aim), List.of(landing), null, instant)) {
         return false;
      } else {
         lingerAfter = false;
         return true;
      }
   }
}
