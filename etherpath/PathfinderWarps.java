package com.notmeower.client.etherpath;

import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.PathfinderWarps.1Planned;
import com.notmeower.client.etherpath.PathfinderWarps.Blame;
import com.notmeower.client.etherpath.PathfinderWarps.Explanation;
import com.notmeower.client.etherpath.PathfinderWarps.Fired;
import com.notmeower.client.etherpath.PathfinderWarps.Heading;
import com.notmeower.client.etherpath.PathfinderWarps.Hop;
import com.notmeower.client.etherpath.PathfinderWarps.Pacing;
import com.notmeower.client.etherpath.PathfinderWarps.Refused;
import com.notmeower.client.etherpath.PathfinderWarps.Verdict;
import com.notmeower.client.etherpath.dungeon.CrossRoomRun;
import com.notmeower.client.etherpath.dungeon.DungeonGraph;
import com.notmeower.client.etherpath.graph.EtherGeometry;
import com.notmeower.client.etherpath.transmit.TransmissionRecorder;
import com.notmeower.client.etherpath.world.LevelView;
import com.notmeower.client.impl.utils.AbilityPress;
import com.notmeower.client.impl.utils.HandTurn;
import com.notmeower.client.impl.utils.InstantTransmission;
import com.notmeower.client.impl.utils.Mana;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.HandTurn.Style;
import com.notmeower.client.impl.utils.InstantTransmission.Lesson;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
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
public final class PathfinderWarps {
   public static final String WAND = "Aspect of the Void";
   private static final Input CROUCHING = new Input(false, false, false, false, false, true, false);
   private static final Input STANDING = new Input(false, false, false, false, false, false, false);
   public static int perTick = 1;
   public static boolean fundSplits;
   public static boolean visible;
   private static boolean chainVisible;
   private static boolean chainOneTick;
   private static boolean chainTransmit;
   private static double chainReach;
   private static BlockGetter chainGone;
   private static final long NO_CROUCH_LEAD = -2305843009213693952L;
   private static final AbilityPress press = new AbilityPress("pathfinder-warps").readyWhenDelayReaches(1);
   static final int VISIBLE_AIM_TICKS = 20;
   private static final float ARM_WITHIN = 8.0F;
   private static final float FINISH_WITHIN = 8.0F;
   private static final int FINISH_RINGS = 8;
   private static final float SNAP_WITHIN = 3.0F;
   private static final float STOP_ON_LANDING = 8.0F;
   public static final String VISIBLE_DEBUG = "visible-warps";
   static final int SILENT_PRESS_LIMIT = 3;
   private static final HandTurn hand = new HandTurn();
   private static boolean armed;
   private static int aimSince;
   private static int wandSince;
   private static int pressedAt = -1;
   private static int landedBeforePress;
   private static int silentPresses;
   private static boolean visibleDone;
   private static int visibleUses;
   private static int silentUses;
   private static int handCrouches;
   private static final int SAFE_BURST_WIDTH = 10;
   static final int CROUCH_LEAD_TICKS = 2;
   static final int REPLY_TIMEOUT_TICKS = 20;
   static final int MISS_DRAIN_TICKS = 10;
   static final int SIBLING_SLACK_SERVER_TICKS = 3;
   static final int HARD_TIMEOUT_TICKS = 100;
   static final long MIN_USE_GAP_NANOS = 25000000L;
   static final long CROUCH_LEAD_NANOS = 90000000L;
   static final int CROUCH_LEAD_SERVER_TICKS = 2;
   static final int MAX_IN_FLIGHT = 4;
   public static int maxInFlight = 4;
   private static int chainMaxInFlight = 4;
   public static boolean wholeBursts;
   private static boolean chainWholeBursts;
   static final int LATE_SLACK_TICKS = 2;
   static final int BEHIND_BY_TICKS = 2;
   static final int SWAP_WAIT_TICKS = 10;
   static final double LANDING_TOLERANCE = 0.05;
   static final double CORRECTION_RADIUS = 0.5;
   private static final List<Hop> queue = new ArrayList();
   private static final Deque<Fired> inFlight = new ArrayDeque();
   private static Consumer<String> onFinish;
   private static boolean busy;
   private static int chainPerTick = 1;
   private static int chainUseDelay;
   private static boolean hasShifted;
   private static int crouchTicks;
   private static int swapWaits;
   private static int total;
   private static int fired;
   private static int landed;
   private static int lastUseTick;
   private static int firstUseTick;
   private static boolean draining;
   private static String failure;
   private static BlockPos missedLanding;
   private static Vec3 lastKnown;
   private static Vec3 serverFeet;
   private static BlockPos startedAt;
   private static int chain;
   private static int clicksHeld;
   private static int misses;
   private static String lastMiss;
   private static Blame lastBlame;
   private static Heading lastSent;
   private static long firstCrouchNanos;
   private static long lastUseNanos;
   private static long lastUseServerTicks;
   private static int answeredFiredTick = -1;
   private static long answeredAtServerTicks;
   private static int lastActivityTick;
   private static String holdReason;
   private static int heldTicks;
   static final int TRANSMIT_MANA = 50;
   static final int MANA_WAIT_TICKS = 200;
   private static int manaSeen = -1;
   private static int manaSpent;
   private static int manaWait;
   private static int replyLatency = 2;
   public static final int LATENCY_FLOOR = 2;
   public static final int LATENCY_CEILING = 15;
   private static final Set<Refused> refused = ConcurrentHashMap.newKeySet();
   private static final Set<Long> learnedFloors = ConcurrentHashMap.newKeySet();
   private static final Set<Long> learnedWalls = ConcurrentHashMap.newKeySet();
   private static boolean acknowledgementAimed;
   private static float cameraYaw;
   private static float cameraPitch;
   private static float cameraYawO;
   private static float cameraPitchO;
   private static Hop preAimFor;
   private static Aim preAim;
   private static long crouchAheadNanos;
   private static long heldCrouchNanos;
   public static volatile boolean pressOnTheMove;
   private static Hop finishHop;
   private static Vec3 finishFeet;
   private static Aim finishAim;
   private static int noLandingTicks;
   private static final int NO_LANDING_TICKS = 8;
   private static final int PITCH_REACH = 28;
   private static final int[] NEAR_YAW_STEPS = new int[]{0, 1, -1, 2, -2};
   private static int foreignAimTick = Integer.MIN_VALUE;

   private static BlockGetter chainWorld(BlockGetter level) {
      return chainGone != null ? chainGone : level;
   }

   public static int replyLatency() {
      return replyLatency;
   }

   private PathfinderWarps() {
   }

   public static boolean send(List<Hop> hops, Consumer<String> done) {
      return send(hops, perTick, 0, visible, false, done);
   }

   public static boolean sendTransmissions(List<Hop> hops, double reach, Consumer<String> done) {
      if (busy) {
         return false;
      } else {
         chainReach = reach;
         return send(hops, 1, 0, false, true, done);
      }
   }

   public static boolean sendThrough(List<Hop> hops, BlockGetter world, Consumer<String> done) {
      if (busy) {
         return false;
      } else {
         chainGone = world;
         return send(hops, 1, 0, visible, false, done);
      }
   }

   public static boolean send(List<Hop> hops, int usesPerTick, Consumer<String> done) {
      return send(hops, usesPerTick, 0, done);
   }

   public static boolean send(List<Hop> hops, int usesPerTick, int useDelay, Consumer<String> done) {
      return send(hops, usesPerTick, useDelay, false, false, done);
   }

   private static boolean send(List<Hop> hops, int usesPerTick, int useDelay, boolean seen, boolean transmit, Consumer<String> done) {
      if (busy) {
         return false;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         onFinish = done;
         busy = true;
         chainPerTick = Math.max(1, Math.min(usesPerTick, 10));
         chainMaxInFlight = Math.max(1, Math.min(maxInFlight, 10));
         chainWholeBursts = wholeBursts;
         chainUseDelay = Math.max(0, useDelay);
         chainOneTick = CrossRoomRun.running();
         hasShifted = false;
         draining = false;
         crouchTicks = 0;
         swapWaits = 0;
         queue.clear();
         inFlight.clear();
         queue.addAll(hops);
         total = hops.size();
         fired = 0;
         landed = 0;
         lastUseTick = -1;
         firstUseTick = -1;
         failure = null;
         missedLanding = null;
         clicksHeld = 0;
         lastBlame = null;
         lastSent = null;
         firstCrouchNanos = 0L;
         lastUseNanos = 0L;
         lastUseServerTicks = 0L;
         answeredFiredTick = -1;
         answeredAtServerTicks = 0L;
         holdReason = null;
         heldTicks = 0;
         manaWait = 0;
         chainVisible = seen;
         chainTransmit = transmit;
         foreignAimTick = Integer.MIN_VALUE;
         visibleDone = false;
         armed = false;
         hand.reset();
         pressedAt = -1;
         silentPresses = 0;
         press.reset();
         lastActivityTick = self == null ? 0 : self.tickCount;
         chain++;
         startedAt = self == null ? null : self.blockPosition();
         lastKnown = self == null ? null : self.position();
         serverFeet = null;
         Logger.info(
            tag()
               + total
               + " warp(s) queued"
               + (self == null ? "" : " tick " + self.tickCount)
               + ", standing at "
               + where(self)
               + (
                  self == null
                     ? ""
                     : ", on ground=" + self.onGround() + ", moving=" + String.format(Locale.ROOT, "%.2f", self.getDeltaMovement().horizontalDistance())
               )
               + ", last teleport "
               + EtherwarpHandler.sinceLanding()
               + " tick(s) ago"
               + (transmit ? ", INSTANT TRANSMISSIONS at " + chainReach + " blocks, no crouch" : ", crouch leads by 2")
               + ", replies have been taking "
               + replyLatency
               + " tick(s), server "
               + serverState()
               + (seen ? ", VISIBLE: one at a time, the camera turned onto each" : "")
         );

         for (int i = 0; i < hops.size(); i++) {
            Logger.info(tag() + "plan " + (i + 1) + "/" + total + ": " + ((Hop)hops.get(i)).brief());
         }

         return true;
      }
   }

   private static void refuse(BlockPos from, BlockPos landing) {
      if (refused.size() < 256 && refused.add(new Refused(from.immutable(), landing.immutable()))) {
         Logger.info("etherwarp: remembering a refused hop, " + from.toShortString() + " -> " + landing.toShortString());
      }
   }

   public static void markRefused(BlockPos from, BlockPos landing) {
      if (from != null && landing != null) {
         refuse(from, landing);
      }
   }

   public static boolean anyRefused() {
      return !refused.isEmpty();
   }

   public static boolean refused(BlockPos from, BlockPos landing) {
      return !refused.isEmpty() && refused.contains(new Refused(from, landing));
   }

   public static void forgetRefused() {
      refused.clear();
      learnedFloors.clear();
      learnedWalls.clear();
   }

   public static Set<Long> learnedFloors() {
      return (Set<Long>)(learnedFloors.isEmpty() ? Set.of() : new HashSet(learnedFloors));
   }

   public static Set<Long> learnedWalls() {
      return (Set<Long>)(learnedWalls.isEmpty() ? Set.of() : new HashSet(learnedWalls));
   }

   private static void learn(Fired use, Vec3 from, BlockPos put) {
      ClientLevel lesson = Minecraft.getInstance().level;
      if (lesson instanceof ClientLevel) {
         Lesson lessonx = InstantTransmission.lesson(lesson, from, 1.62, use.sent().yaw(), use.sent().pitch(), chainReach, put);
         if (lessonx != null) {
            int added = 0;

            for (BlockPos pos : lessonx.floors()) {
               if (learnedFloors.size() < 4096 && learnedFloors.add(pos.asLong())) {
                  added++;
               }
            }

            for (BlockPos posx : lessonx.walls()) {
               if (learnedWalls.size() < 4096 && learnedWalls.add(posx.asLong())) {
                  added++;
               }
            }

            if (added > 0) {
               Logger.info(
                  "etherwarp: learned "
                     + added
                     + " block(s) from "
                     + put.toShortString()
                     + ": floors "
                     + lessonx.floors().stream().map(posxx -> posxx.toShortString() + " " + blockName(lesson, posxx)).toList()
                     + ", walls "
                     + lessonx.walls().stream().map(posxx -> posxx.toShortString() + " " + blockName(lesson, posxx)).toList()
               );
            }
         }
      }
   }

   private static String blockName(ClientLevel level, BlockPos pos) {
      return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
   }

   private static Vec3 castFrom(Fired use) {
      return use.index() != 1 && serverFeet != null ? serverFeet : use.feet();
   }

   private static void record(Fired use, String kind, Vec3 put) {
      if (chainTransmit && Dev.on()) {
         String note = TransmissionRecorder.outcome(
            chain, use.index(), kind, castFrom(use), use.sent().yaw(), use.sent().pitch(), chainReach, Vec3.atBottomCenterOf(use.hop().landing()), put
         );
         if (note != null) {
            Logger.info(tag() + "readings for " + use.index() + "/" + total + ": " + note);
         }
      }
   }

   private static void traceWalk(Fired use, Vec3 from) {
      ClientLevel var3 = Minecraft.getInstance().level;
      if (var3 instanceof ClientLevel) {
         Logger.info(
            tag()
               + "walk of "
               + use.index()
               + "/"
               + total
               + ": "
               + InstantTransmission.trace(var3, from, 1.62, use.sent().yaw(), use.sent().pitch(), chainReach)
         );
      }
   }

   public static void cancel() {
      boolean wasCrouched = hasShifted;
      if (busy && (fired > 0 || !queue.isEmpty())) {
         Logger.info(
            tag()
               + "cancelled with "
               + fired
               + "/"
               + total
               + " use(s) out, "
               + landed
               + " landed, "
               + inFlight.size()
               + " unanswered, "
               + queue.size()
               + " never fired"
         );
      }

      busy = false;
      draining = false;
      hasShifted = false;
      chainGone = null;
      onFinish = null;
      queue.clear();
      inFlight.clear();
      endVisible();
      releaseHeading(Minecraft.getInstance().player);
      if (wasCrouched) {
         stand();
      }
   }

   public static void stopFiring(String reason) {
      if (busy && !draining) {
         stop(reason);
      }
   }

   public static boolean transmitting() {
      return busy && chainTransmit;
   }

   public static boolean busy() {
      return busy && !draining;
   }

   public static boolean holdsHands() {
      return busy;
   }

   public static String failure() {
      return failure;
   }

   public static BlockPos missedLanding() {
      return missedLanding;
   }

   public static int misses() {
      return misses;
   }

   public static String lastMiss() {
      return lastMiss;
   }

   public static boolean missBlamesGeometry() {
      return lastBlame != null && lastBlame.onTheLanding();
   }

   public static Blame lastBlame() {
      return lastBlame;
   }

   public static int landedCount() {
      return landed;
   }

   public static int lastActivityTick() {
      return lastActivityTick;
   }

   public static Heading claimed() {
      return busy && fired > 0 ? lastSent : null;
   }

   public static void beforeAcknowledgement(LocalPlayer self) {
      Heading claim = claimed();
      if (claim != null) {
         acknowledgementAimed = true;
         cameraYaw = self.getYRot();
         cameraPitch = self.getXRot();
         cameraYawO = self.yRotO;
         cameraPitchO = self.xRotO;
         self.setYRot(claim.yaw());
         self.setXRot(claim.pitch());
      }
   }

   public static void acknowledgementSent(LocalPlayer self, boolean relativeRotation) {
      if (acknowledgementAimed) {
         acknowledgementAimed = false;
         if (lastSent != null) {
            float dYaw = self.getYRot() - lastSent.yaw();
            float dPitch = self.getXRot() - lastSent.pitch();
            lastSent = new Heading(RotationUtils.unwrap(lastSent.yaw(), self.getYRot()), lastSent.pitch());
            if (relativeRotation) {
               self.setYRot(cameraYaw + dYaw);
               self.setXRot(cameraPitch + dPitch);
               self.yRotO = cameraYawO + dYaw;
               self.xRotO = cameraPitchO + dPitch;
            }
         }
      }
   }

   private static String serverState() {
      if (!ServerClock.pinging()) {
         return "not pinging";
      } else {
         double tps = ServerClock.tps(1000L);
         return String.format(
            Locale.ROOT,
            "%s TPS, last ping %.0f ms ago%s",
            tps < 0.0 ? "?" : String.format(Locale.ROOT, "%.1f", tps),
            ServerClock.msSinceTick(),
            ServerClock.stalled() ? ", STALLED" : ""
         );
      }
   }

   public static void clickHeld(String kind) {
      if (clicksHeld++ == 0) {
         Logger.info(tag() + "your " + kind + " click was held back while the chain is out (said once a chain)");
      }
   }

   public static int sinceLastUse(LocalPlayer self) {
      return lastUseTick >= 0 && self != null ? self.tickCount - lastUseTick : Integer.MAX_VALUE;
   }

   public static void tick() {
      SilentAim.release(PathfinderWarps.class);
      if (busy) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self != null) {
            ClientLevel now = minecraft.level;
            if (now instanceof ClientLevel) {
               ClientLevel level = now;
               long var19 = System.nanoTime();
               if (chainVisible) {
                  tickVisible(self, now, var19);
                  return;
               }

               if (draining) {
                  keepHeading();
                  drain(self.tickCount);
                  return;
               }

               if (queue.isEmpty()) {
                  draining = true;
                  keepHeading();
                  drain(self.tickCount);
                  return;
               }

               if (!inFlight.isEmpty()) {
                  drain(self.tickCount);
                  if (!busy) {
                     return;
                  }
               }

               if (chainTransmit) {
                  if (self.isShiftKeyDown()) {
                     stop("let go of sneak first");
                     return;
                  }

                  crouchTicks = 2;
                  firstCrouchNanos = -2305843009213693952L;
               }

               if (crouchTicks == 0 && heldCrouchNanos != 0L && self.isShiftKeyDown() && var19 - heldCrouchNanos >= 90000000L) {
                  crouchTicks = 2;
                  firstCrouchNanos = heldCrouchNanos;
               }

               if (crouchTicks < 2) {
                  if (crouchTicks == 0) {
                     firstCrouchNanos = var19;
                  }

                  crouchTicks++;
                  hasShifted = true;
                  ClientPacketListener connection = minecraft.getConnection();
                  if (connection != null) {
                     connection.send(new ServerboundPlayerInputPacket(CROUCHING));
                     handCrouches++;
                  }

                  Logger.info(tag() + "crouch " + crouchTicks + "/2 tick " + self.tickCount);
                  return;
               }

               if (fired > 0 && self.tickCount - lastUseTick <= chainUseDelay) {
                  hold("the chain speed is waiting " + chainUseDelay + " extra tick(s)", self.tickCount);
                  return;
               }

               String wait = pace(pacing(self.tickCount, var19));
               if (wait != null) {
                  hold(wait, self.tickCount);
                  return;
               }

               if (chainTransmit && !manaFor(inFlight.size())) {
                  if (++manaWait > 200) {
                     stop("out of mana");
                     return;
                  }

                  hold(
                     "waiting for mana: the bar says "
                        + manaSeen
                        + " and "
                        + manaSpent
                        + " use(s) have gone out since it last changed, a transmission is taken as 50",
                     self.tickCount
                  );
                  return;
               }

               manaWait = 0;
               Integer slot = chainTransmit ? InstantTransmission.slot(self) : EtherwarpHandler.wandSlot();
               if (slot == null) {
                  stop(chainTransmit ? "no Aspect of the Void on the hotbar" : "no \"Aspect of the Void\" on the hotbar");
                  return;
               }

               if (!SilentSwap.free()) {
                  if (++swapWaits > 10) {
                     Logger.warn(tag() + "the hotbar swap was held by " + SilentSwap.holder() + " for 10 ticks");
                     stop("another feature kept the hotbar busy");
                     return;
                  }

                  keepHeading();
                  Logger.info(tag() + "tick " + self.tickCount + " waited: the swap is " + SilentSwap.holder());
                  return;
               }

               swapWaits = 0;
               boolean offSlab = chainOneTick && !chainTransmit && fired > 0 && bottomSlab(now, ((Hop)queue.get(0)).from());
               if (!offSlab || inFlight.isEmpty() && self.onGround()) {
                  int allowed = burstWidth(chainPerTick, queue.size(), inFlight.size(), replyLatency, chainMaxInFlight);
                  int slabBurst = !chainTransmit && !chainOneTick ? slabBurst(now) : 0;
                  if (slabBurst > 1) {
                     allowed = slabBurst;
                  }

                  List<1Planned> batch = new ArrayList(allowed);

                  for (int i = 0; i < allowed; i++) {
                     Hop hop = (Hop)queue.get(i);
                     boolean first = i == 0 && (fired == 0 || chainTransmit && inFlight.isEmpty() || offSlab);
                     Aim aim = hop.aim();
                     String how = "";
                     if (first) {
                        Aim live = chainTransmit ? openingTransmission(level, self.position(), hop, chainReach) : opening(chainWorld(level), self, hop);
                        if (live == null) {
                           Logger.warn(
                              tag()
                                 + (fired == 0 ? "the opening hop" : "hop " + (fired + 1))
                                 + " no longer lands: "
                                 + (
                                    chainTransmit
                                       ? String.format(
                                          Locale.ROOT,
                                          "from your feet %.2f,%.2f,%.2f no heading near the plan's puts you in %s",
                                          self.getX(),
                                          self.getY(),
                                          self.getZ(),
                                          hop.landing().toShortString()
                                       )
                                       : explainOpening(level, self, hop)
                                 )
                           );
                           stop(fired == 0 ? "the first warp no longer lands from where you stand" : "the next warp no longer lands from where you stand");
                           return;
                        }

                        how = live.equals(aim) ? " (the plan's heading, still good from here)" : " (re-solved from where you stand now)";
                        aim = live;
                     }

                     Vec3 feet = first
                        ? self.position()
                        : (
                           chainTransmit
                              ? Vec3.atBottomCenterOf(hop.from())
                              : EtherGeometry.eyeOn(LevelView.of(level, false), hop.from()).subtract(0.0, 1.27, 0.0)
                        );
                     batch.add(new 1Planned(hop, aim, feet, how));
                  }

                  Aim aim = ((1Planned)batch.get(batch.size() - 1)).aim();
                  float yaw = lastSent != null ? RotationUtils.unwrap(aim.yaw(), lastSent.yaw()) : RotationUtils.continuous(self, aim.yaw());
                  float pitch = aim.pitch();
                  if (!SilentAim.set(yaw, pitch, PathfinderWarps.class)) {
                     Logger.info("pathfinder warps refused, aim held by=" + SilentAim.holder());
                     stop("another feature is using your aim");
                     return;
                  }

                  List<Heading> wire = new ArrayList(batch.size());

                  for (int i = 0; i < batch.size(); i++) {
                     Aim hopAim = ((1Planned)batch.get(i)).aim();
                     wire.add(i == batch.size() - 1 ? new Heading(yaw, pitch) : new Heading(RotationUtils.unwrap(hopAim.yaw(), yaw), hopAim.pitch()));
                  }

                  for (int i = 0; i < batch.size(); i++) {
                     1Planned planned = (1Planned)batch.get(i);
                     Heading heading = (Heading)wire.get(i);
                     queue.remove(0);
                     fired++;
                     if (chainTransmit) {
                        manaSpent++;
                     }

                     if (firstUseTick < 0) {
                        firstUseTick = self.tickCount;
                     }

                     lastUseTick = self.tickCount;
                     lastUseNanos = var19;
                     lastUseServerTicks = ServerClock.ticks();
                     lastActivityTick = self.tickCount;
                     lastSent = heading;
                     inFlight.addLast(new Fired(fired, planned.hop(), new Aim(heading.yaw(), heading.pitch()), self.tickCount, planned.feet()));
                     Vec3 expect = expected(planned.hop(), level);
                     Logger.info(
                        tag()
                           + "use "
                           + fired
                           + "/"
                           + total
                           + " tick "
                           + self.tickCount
                           + (
                              !planned.how().isEmpty()
                                 ? String.format(Locale.ROOT, " from your feet %.2f,%.2f,%.2f", planned.feet().x, planned.feet().y, planned.feet().z)
                                 : " from " + planned.hop().from().toShortString()
                           )
                           + " aiming "
                           + planned.hop().landing().toShortString()
                           + String.format(Locale.ROOT, " yaw %.3f pitch %.3f", heading.yaw(), heading.pitch())
                           + planned.how()
                           + String.format(Locale.ROOT, ", expecting feet %.2f,%.2f,%.2f", expect.x, expect.y, expect.z)
                           + ", slot "
                           + slot
                           + (batch.size() == 1 ? "" : ", " + (i + 1) + " of " + batch.size() + " in this tick")
                           + (heldTicks == 0 ? "" : ", after " + heldTicks + " held tick(s): " + holdReason)
                           + ", "
                           + inFlight.size()
                           + " out"
                     );
                  }

                  holdReason = null;
                  heldTicks = 0;
                  silentUses = silentUses + batch.size();
                  SilentSwap.useSlot(slot, "pathfinder", () -> emit(wire));
                  return;
               }

               hold("waiting to stand on the slab before the next warp", self.tickCount);
               return;
            }
         }

         stop("no world");
      }
   }

   private static int slabBurst(ClientLevel level) {
      if (queue.size() < 2) {
         return 0;
      } else {
         int start = bottomSlab(level, ((Hop)queue.get(0)).landing()) ? 0 : (bottomSlab(level, ((Hop)queue.get(1)).landing()) ? 1 : -1);
         if (start < 0) {
            return 0;
         } else {
            int n = start;

            while (n < queue.size() && bottomSlab(level, ((Hop)queue.get(n)).landing())) {
               n++;
            }

            return Math.min(Math.min(n + 1, queue.size()), 10);
         }
      }
   }

   private static boolean bottomSlab(ClientLevel level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      return state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM;
   }

   private static Pacing pacing(int tick, long now) {
      Fired oldest = (Fired)inFlight.peekFirst();
      boolean pinging = ServerClock.pinging();
      long oneWayNanos = replyLatency * 50000000L / 2L;
      return new Pacing(
         tick,
         now,
         fired,
         firstCrouchNanos,
         lastUseNanos,
         pinging,
         pinging && ServerClock.stalled(),
         pinging ? ServerClock.ticksSince(firstCrouchNanos + oneWayNanos) : 0,
         pinging ? ServerClock.ticksSince(lastUseNanos) : 0,
         inFlight.size(),
         oldest == null ? -1 : oldest.tick(),
         replyLatency
      );
   }

   public static String pace(Pacing p) {
      if (p.fired() != 0) {
         long since = p.now() - p.lastUseNanos();
         if (since < 25000000L) {
            return "a catch-up tick, the last use left under 25 ms ago";
         }

         if (p.pinging() && p.pingsSinceLastUse() < 1) {
            return "the server has not ticked since the last use";
         }
      }

      if (p.stalled()) {
         return "the server has stopped ticking";
      } else if (chainWholeBursts && p.fired() > 0 && p.inFlight() > 0) {
         return "the last burst is not all answered yet";
      } else if (p.inFlight() >= Math.max(chainMaxInFlight, p.replyLatency() + 1)) {
         return "as many uses are out unanswered as the replies' latency allows";
      } else {
         return p.oldestFiredTick() >= 0 && p.tick() - p.oldestFiredTick() > p.replyLatency() + 2
            ? "the oldest use is unanswered past the " + p.replyLatency() + " tick(s) replies have been taking"
            : null;
      }
   }

   static int burstWidth(int asked, int queued, int out, int latency) {
      return burstWidth(asked, queued, out, latency, 4);
   }

   static int burstWidth(int asked, int queued, int out, int latency, int cap) {
      int room = Math.max(cap, latency + 1) - out;
      return Math.min(Math.min(Math.max(1, Math.min(asked, 10)), Math.max(1, queued)), Math.max(1, room));
   }

   private static boolean manaFor(int out) {
      int have = Mana.current();
      if (have < 0) {
         return true;
      } else {
         if (have != manaSeen) {
            manaSeen = have;
            manaSpent = out;
         }

         return manaFor(have, manaSpent);
      }
   }

   static boolean manaFor(int have, int spent) {
      return have >= 50 * (spent + 1);
   }

   private static void hold(String reason, int tick) {
      keepHeading();
      if (!reason.equals(holdReason)) {
         Fired oldest = (Fired)inFlight.peekFirst();
         Logger.info(
            tag()
               + "holding use "
               + (fired + 1)
               + "/"
               + total
               + " tick "
               + tick
               + ": "
               + reason
               + " (server "
               + serverState()
               + ", "
               + inFlight.size()
               + " out"
               + (oldest == null ? "" : ", oldest " + (tick - oldest.tick()) + " tick(s)")
               + ")"
         );
         holdReason = reason;
      }

      heldTicks++;
   }

   private static void keepHeading() {
      if (lastSent != null) {
         SilentAim.set(lastSent.yaw(), lastSent.pitch(), PathfinderWarps.class);
      }
   }

   public static Aim opening(BlockGetter level, LocalPlayer self, Hop hop) {
      Vec3 feet = self.position();
      Aim steady = Etherwarps.aimAtSteady(level, feet, hop.landing());
      if (steady != null) {
         return steady;
      } else {
         BlockPos lands = Etherwarps.landingOf(level, feet, hop.aim());
         return hop.landing().above().equals(lands) ? hop.aim() : null;
      }
   }

   public static String explainOpening(BlockGetter level, LocalPlayer self, Hop hop) {
      Vec3 feet = self.position();
      Vec3 planned = hop.eye() != null ? hop.eye() : EtherGeometry.eyeOn(LevelView.of(level, false), hop.from());
      double moved = Math.sqrt(Math.pow(feet.x - planned.x, 2.0) + Math.pow(feet.z - planned.z, 2.0));
      BlockPos lands = Etherwarps.landingOf(level, feet, hop.aim());
      return String.format(
            Locale.ROOT, "planned from %.2f,%.2f, now at %.2f,%.2f (%.2f blocks off across the floor), ", planned.x, planned.z, feet.x, feet.z, moved
         )
         + "the plan's heading now "
         + (lands == null ? "lands on nothing" : "lands on " + lands.below().toShortString())
         + " and no heading from here reaches "
         + hop.landing().toShortString()
         + " from both feet positions"
         + (self.onGround() ? "" : "; you are not on the ground");
   }

   private static void emit(List<Heading> headings) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.gameMode != null && minecraft.level != null && minecraft.player != null) {
         RouteWatch.expectingLanding();
         MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor)minecraft.gameMode;
         gameMode.ashfall$syncCarriedItem();
         boolean splitting = headings.size() > 1;
         ClientPacketListener connection = minecraft.getConnection();
         int owed = splitting ? headings.size() : 0;
         int funded = fundSplits && owed > 0 ? TickBlink.withdraw(owed) : 0;
         if (Dev.on() && owed > 0) {
            Logger.info("warp burst funding: owed=" + owed + ", funded=" + funded + ", unfunded=" + (owed - funded) + ", bank=" + TickBlink.charge());
         }

         if (splitting) {
            TickBlink.beginForeign();
         }

         try {
            for (int i = 0; i < headings.size(); i++) {
               Heading heading = (Heading)headings.get(i);
               if (i > 0 && connection != null) {
                  connection.send(ServerboundClientTickEndPacket.INSTANCE);
               }

               gameMode.ashfall$startPrediction(
                  minecraft.level, sequence -> new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, sequence, heading.yaw(), heading.pitch())
               );
               if (splitting && connection != null) {
                  connection.send(new Rot(heading.yaw(), heading.pitch(), minecraft.player.onGround(), minecraft.player.horizontalCollision));
                  SilentAim.told(minecraft.player, heading.yaw(), heading.pitch());
               }
            }

            if (splitting && connection != null) {
               connection.send(ServerboundClientTickEndPacket.INSTANCE);
            }
         } finally {
            if (splitting) {
               TickBlink.endForeign();
            }
         }
      }
   }

   private static void drain(int tick) {
      if (inFlight.isEmpty()) {
         finish();
      } else if (lastUseTick < 0) {
         finish();
      } else {
         int since = tick - lastUseTick;
         int budget = failure == null ? 20 : 10;
         long serverTicks = ServerClock.pinging() ? ServerClock.ticks() - lastUseServerTicks : since;
         boolean serverDone = !ServerClock.pinging() || !ServerClock.stalled() && serverTicks >= budget;
         long sinceSibling = ServerClock.ticks() - answeredAtServerTicks;
         boolean siblingsAnswered = refusedBesideItsSiblings(
            ((Fired)inFlight.peekFirst()).tick(), answeredFiredTick, ServerClock.pinging(), ServerClock.stalled(), sinceSibling
         );
         if (siblingsAnswered || since > 100 || since > budget && serverDone) {
            List<String> unanswered = new ArrayList();

            for (Fired waiting : inFlight) {
               unanswered.add(waiting.index() + "/" + total + " " + waiting.hop().brief());
            }

            boolean behind = !siblingsAnswered && ServerClock.pinging() && (ServerClock.stalled() || serverTicks < budget);
            boolean lagging = behind || replyLatency > 4;
            int mana = chainTransmit ? Mana.current() : -1;
            boolean broke = mana >= 0 && mana < 100;
            Logger.warn(
               tag()
                  + inFlight.size()
                  + " use(s) never answered within "
                  + since
                  + " tick(s) of the last use ("
                  + serverTicks
                  + " server tick(s), server "
                  + serverState()
                  + (siblingsAnswered ? ", " + sinceSibling + " server tick(s) after the server answered a use fired with it" : "")
                  + (chainTransmit ? ", action bar mana " + mana : "")
                  + "): "
                  + String.join("; ", unanswered)
                  + (
                     broke
                        ? " — out of mana, not refused"
                        : (
                           lagging
                              ? " — the server was behind (replies had been taking "
                                 + replyLatency
                                 + " tick(s)), so these may have been dropped rather than refused"
                              : " — the server refused them (out of range, or the ray met nothing it can put you on)"
                        )
                  )
            );
            if (!lagging && !broke) {
               Fired first = (Fired)inFlight.peekFirst();
               refuse(first.hop().from(), first.hop().landing());
               if (chainTransmit) {
                  Vec3 from = castFrom(first);
                  record(first, "unanswered", null);
                  traceWalk(first, from);
                  learn(first, from, BlockPos.containing(from));
               }
            }

            if (failure == null) {
               Fired head = (Fired)inFlight.peekFirst();
               failure = broke ? "ran out of mana" : "a warp did not go through";
               missedLanding = head.hop().landing();
               lastBlame = lagging ? Blame.LAG : Blame.UNKNOWN;
            }

            inFlight.clear();
            finish();
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public static void landed(int teleportId, Vec3 at, boolean moved) {
      if (busy) {
         Minecraft minecraft = Minecraft.getInstance();
         int tick = minecraft.player == null ? -1 : minecraft.player.tickCount;
         if (inFlight.isEmpty()) {
            Logger.info(
               tag()
                  + "teleport "
                  + teleportId
                  + " tick "
                  + tick
                  + " to "
                  + fmt(at)
                  + (moved ? " with no use of ours out (something else moved you)" : " (nothing moved)")
            );
            lastKnown = at;
         } else {
            Fired head = (Fired)inFlight.peekFirst();
            Verdict verdict = classify(at, expected(head.hop(), minecraft.level), lastKnown, chainTransmit);
            if (verdict == Verdict.LANDED) {
               record(head, "landed", at);
            }

            int before = replyLatency;
            if (verdict != Verdict.CORRECTION && tick >= 0) {
               replyLatency = Math.max(2, Math.min(15, tick - head.tick()));
               lastActivityTick = tick;
            }

            switch (verdict.ordinal()) {
               case 0:
                  answered(head);
                  inFlight.pollFirst();
                  landed++;
                  lastKnown = at;
                  serverFeet = at;
                  Logger.info(
                     tag()
                        + "landed "
                        + head.index()
                        + "/"
                        + total
                        + " tick "
                        + tick
                        + " at "
                        + fmt(at)
                        + " = planned, "
                        + (tick - head.tick())
                        + " tick(s) after the use"
                        + (failure == null ? "" : " (fired before the miss was known)")
                  );
                  break;
               case 1:
                  lastKnown = at;
                  serverFeet = at;
                  Logger.info(
                     tag()
                        + "teleport "
                        + teleportId
                        + " tick "
                        + tick
                        + " to "
                        + fmt(at)
                        + " is where you already were: a settle or a resend, not an answer to use "
                        + head.index()
                        + "/"
                        + total
                  );
                  break;
               case 2:
                  miss(head, at, tick, teleportId, before);
            }
         }
      }
   }

   static Verdict classify(Vec3 at, Vec3 expected, Vec3 lastKnown) {
      return classify(at, expected, lastKnown, false);
   }

   static Verdict classify(Vec3 at, Vec3 expected, Vec3 lastKnown, boolean transmission) {
      double dx = at.x - expected.x;
      double dz = at.z - expected.z;
      double dy = at.y - expected.y;
      if (transmission && Math.abs(dx) <= 0.05 && Math.abs(dz) <= 0.05 && Math.abs(dy) <= 0.5) {
         return Verdict.LANDED;
      } else if (Math.abs(dx) <= 0.05 && Math.abs(dz) <= 0.05 && dy <= 0.05 && dy >= -0.1) {
         return Verdict.LANDED;
      } else {
         return lastKnown != null && at.distanceToSqr(lastKnown) <= 0.25 ? Verdict.CORRECTION : Verdict.MISSED;
      }
   }

   static boolean refusedBesideItsSiblings(int oldestFired, int answeredFired, boolean pinging, boolean stalled, long serverTicksSinceAnswer) {
      return answeredFired >= 0 && oldestFired <= answeredFired && pinging && !stalled && serverTicksSinceAnswer >= 3L;
   }

   private static void answered(Fired use) {
      answeredFiredTick = Math.max(answeredFiredTick, use.tick());
      answeredAtServerTicks = ServerClock.ticks();
   }

   private static void miss(Fired head, Vec3 at, int tick, int teleportId, int latencyBefore) {
      answered(head);
      inFlight.pollFirst();
      Vec3 expected = expected(head.hop(), Minecraft.getInstance().level);
      Vec3 from = chainTransmit ? castFrom(head) : head.feet();
      if (chainTransmit) {
         record(head, "missed", at);
      }

      serverFeet = at;
      double off = Math.sqrt(Math.pow(at.x - expected.x, 2.0) + Math.pow(at.z - expected.z, 2.0));
      Explanation explained = chainTransmit ? explainTransmission(head, from, at) : explain(head, at, tick - head.tick(), latencyBefore);
      String why = explained.text();
      boolean first = failure == null;
      String line = "MISSED "
         + head.index()
         + "/"
         + total
         + " tick "
         + tick
         + " (teleport "
         + teleportId
         + "): use fired tick "
         + head.tick()
         + String.format(Locale.ROOT, " from %.2f,%.2f,%.2f", from.x, from.y, from.z)
         + (
            from.equals(head.feet())
               ? ""
               : " (where the reply before it put you, not the plan's "
                  + String.format(Locale.ROOT, "%.2f,%.2f,%.2f", head.feet().x, head.feet().y, head.feet().z)
                  + ")"
         )
         + " aiming "
         + head.hop().landing().toShortString()
         + String.format(Locale.ROOT, " yaw %.3f pitch %.3f", head.sent().yaw(), head.sent().pitch())
         + ", expected feet "
         + fmt(expected)
         + ", the server put you at "
         + fmt(at)
         + String.format(Locale.ROOT, " (%.1f blocks off across the floor, %.2f up). ", off, at.y - expected.y)
         + why;
      lastKnown = at;
      if (chainTransmit) {
         traceWalk(head, from);
      }

      if (!first) {
         Logger.warn(tag() + line + " (fired before the first miss was known)");
      } else {
         failure = "a warp did not land where it was aimed";
         missedLanding = head.hop().landing();
         if (chainTransmit && explained.blame() == Blame.UNKNOWN) {
            refuse(head.hop().from(), head.hop().landing());
            learn(head, from, BlockPos.containing(at));
         }

         lastBlame = explained.blame();
         misses++;
         lastMiss = line;
         int blind = inFlight.size();
         int unfired = queue.size();
         queue.clear();
         draining = true;
         Logger.warn(tag() + line + " Stopping the chain: " + unfired + " use(s) not fired, " + blind + " already out will land where they land.");
      }
   }

   private static Explanation explain(Fired head, Vec3 at, int latency, int latencyBefore) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel put = minecraft.level;
      if (!(put instanceof ClientLevel)) {
         return new Explanation(Blame.UNKNOWN, "no world to check against");
      } else {
         ClientLevel level = put;
         BlockPos var32 = BlockPos.containing(at).below();
         BlockPos planned = head.hop().landing();
         Vec3 feet = head.feet();
         Aim sent = head.sent();
         BlockPos settled = landingFrom(put, feet, 0.0, sent);
         BlockPos hover = landingFrom(put, feet, 0.05, sent);
         BlockPos standing = landingFrom(put, feet, 0.3500000000000001, sent);
         String live = settled == null ? "nothing" : settled.toShortString();
         String late = latency > latencyBefore + 2 ? " The reply took " + latency + " tick(s) against the " + latencyBefore + " before it." : "";
         if (var32.equals(standing) && !var32.equals(settled)) {
            return new Explanation(
               Blame.STANCE,
               "Cast from the STANDING eye: the crouch was not on the server when the use was resolved (from the crouched eye it lands on "
                  + live
                  + ")."
                  + late
            );
         } else {
            double dx = at.x - feet.x;
            double dz = at.z - feet.z;
            double along = Math.sqrt(dx * dx + dz * dz);
            double yawTo = Math.toDegrees(Math.atan2(-dx, dz));
            double offHeading = Math.abs(Mth.wrapDegrees((float)(yawTo - sent.yaw())));
            if (!var32.equals(settled) && along >= 1.5 && along <= 12.6 && offHeading <= 8.0) {
               return new Explanation(
                  Blame.STANCE,
                  String.format(
                     Locale.ROOT,
                     "Cast STANDING: an Instant Transmission %.1f blocks along your heading, not an etherwarp — the server did not have you sneaking when it resolved the use (crouched, this heading lands on %s).%s",
                     along,
                     live,
                     late
                  )
               );
            } else if (var32.equals(hover) && !var32.equals(settled)) {
               return new Explanation(
                  Blame.HOVER,
                  "Cast from the hover, five centimetres up: the server had not settled you on the block yet (from the settled eye it lands on "
                     + live
                     + ")."
                     + late
               );
            } else if (var32.equals(settled)) {
               return new Explanation(
                  Blame.WORLD,
                  "The live world sends this heading to "
                     + var32.toShortString()
                     + ", not to "
                     + planned.toShortString()
                     + " as the graph's copy of it did: a block has changed, or the copy was wrong."
                     + late
               );
            } else {
               for (Fired later : inFlight) {
                  for (double lift : DungeonGraph.KNOWN_EYES) {
                     if (var32.equals(landingFrom(level, feet, lift, later.sent()))) {
                        return new Explanation(
                           Blame.LATER_HEADING,
                           String.format(
                              Locale.ROOT,
                              "Cast with hop %d's heading (yaw %.3f pitch %.3f), which left %d tick(s) after this use: the server read both before it resolved this one — two client ticks in one of its (lag, or a frame that ran long here). Crouched and on time, this heading lands on %s.%s",
                              later.index(),
                              later.sent().yaw(),
                              later.sent().pitch(),
                              later.tick() - head.tick(),
                              live,
                              late
                           )
                        );
                     }
                  }
               }

               LocalPlayer self = minecraft.player;
               if (self != null && (Math.abs(Mth.wrapDegrees(self.getYRot() - sent.yaw())) > 0.5F || Math.abs(self.getXRot() - sent.pitch()) > 0.5F)) {
                  Aim camera = new Aim(self.getYRot(), self.getXRot());

                  for (double liftx : DungeonGraph.KNOWN_EYES) {
                     if (var32.equals(landingFrom(level, feet, liftx, camera))) {
                        return new Explanation(
                           Blame.LATER_HEADING,
                           String.format(
                              Locale.ROOT,
                              "Cast with your CAMERA's heading (yaw %.3f pitch %.3f), not the use's: a movement packet carrying the camera reached the server before it resolved this use. Crouched, the use's heading lands on %s.%s",
                              camera.yaw(),
                              camera.pitch(),
                              live,
                              late
                           )
                        );
                     }
                  }
               }

               return new Explanation(
                  Blame.UNKNOWN,
                  "Nothing about this use explains it — from these feet it lands on "
                     + live
                     + " settled, "
                     + (hover == null ? "nothing" : hover.toShortString())
                     + " hovering, "
                     + (standing == null ? "nothing" : standing.toShortString())
                     + " standing — so the server's ray differs from this one (a corner it walks round the other way), or something else moved you: a hyperion, a setback, a door."
                     + late
               );
            }
         }
      }
   }

   private static Explanation explainTransmission(Fired head, Vec3 from, Vec3 at) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel put = minecraft.level;
      if (put instanceof ClientLevel) {
         ClientLevel level = put;
         BlockPos var13 = BlockPos.containing(at);
         Vec3 live = InstantTransmission.landing(put, from, 1.62, head.sent().yaw(), head.sent().pitch(), chainReach);
         String liveText = live == null ? "nothing" : BlockPos.containing(live).toShortString();
         if (live != null && var13.equals(BlockPos.containing(live))) {
            return new Explanation(
               Blame.WORLD,
               "The live world sends this heading to "
                  + var13.toShortString()
                  + ", not to "
                  + head.hop().landing().toShortString()
                  + " as the copy did: a block has changed, or the copy was wrong."
            );
         } else {
            BlockPos crouched = landingFrom(put, from, 0.0, head.sent());
            String onTop = crouched != null && var13.below().equals(crouched)
               ? " It stood you on "
                  + crouched.toShortString()
                  + ", where the etherwarp's ray meets the world: the walk was stopped short and kept the eye step's height."
               : "";

            for (Fired later : inFlight) {
               Vec3 other = InstantTransmission.landing(level, from, 1.62, later.sent().yaw(), later.sent().pitch(), chainReach);
               if (other != null && var13.equals(BlockPos.containing(other))) {
                  return new Explanation(
                     Blame.LATER_HEADING,
                     String.format(
                        Locale.ROOT,
                        "Cast with hop %d's heading (yaw %.3f pitch %.3f), which left %d tick(s) after this use: the server read both before it resolved this one. On time, this heading lands in %s.",
                        later.index(),
                        later.sent().yaw(),
                        later.sent().pitch(),
                        later.tick() - head.tick(),
                        liveText
                     )
                  );
               }
            }

            return new Explanation(
               Blame.UNKNOWN,
               "Nothing about this use explains it: from these feet the rule lands it in "
                  + liveText
                  + ". Hypixel's walk differs from the rule here (\"There are blocks in the way!\" stops some transmissions short with no block on the line), or something else moved you."
                  + onTop
            );
         }
      } else {
         return new Explanation(Blame.UNKNOWN, "no world to check against");
      }
   }

   private static Vec3 expected(Hop hop, BlockGetter level) {
      return chainTransmit ? Vec3.atBottomCenterOf(hop.landing()) : hop.feetExpected(level);
   }

   public static Aim openingTransmission(BlockGetter level, Vec3 feet, Hop hop, double reach) {
      if (transmitsTo(level, feet, hop.aim().yaw(), hop.aim().pitch(), reach, hop.landing())) {
         return hop.aim();
      } else {
         float step = 0.25F;

         for (int ring = 1; ring <= 32; ring++) {
            for (int dy = -ring; dy <= ring; dy++) {
               for (int dx = -ring; dx <= ring; dx++) {
                  if (Math.max(Math.abs(dx), Math.abs(dy)) == ring) {
                     float yaw = hop.aim().yaw() + dx * step;
                     float pitch = Mth.clamp(hop.aim().pitch() + dy * step, -90.0F, 90.0F);
                     if (transmitsTo(level, feet, yaw, pitch, reach, hop.landing())) {
                        return new Aim(yaw, pitch);
                     }
                  }
               }
            }
         }

         return null;
      }
   }

   private static boolean transmitsTo(BlockGetter level, Vec3 feet, float yaw, float pitch, double reach, BlockPos block) {
      Vec3 to = InstantTransmission.landing(level, feet, 1.62, yaw, pitch, reach);
      return to != null && BlockPos.containing(to).equals(block);
   }

   private static BlockPos landingFrom(BlockGetter level, Vec3 feet, double lift, Aim aim) {
      Vec3 eye = Etherwarps.eyeAt(feet).add(0.0, lift, 0.0);
      return Etherwarps.support(level, Etherwarps.hit(level, eye, aim.yaw(), aim.pitch()));
   }

   private static void stop(String reason) {
      failure = reason;
      Logger.warn(tag() + "stopped before use " + (fired + 1) + "/" + total + ": " + reason);
      queue.clear();
      draining = true;
      Minecraft minecraft = Minecraft.getInstance();
      drain(minecraft.player == null ? 1073741823 : minecraft.player.tickCount);
   }

   private static void finish() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      int tick = self == null ? -1 : self.tickCount;
      String outcome = failure;
      if (outcome == null) {
         Logger.info(
            tag()
               + "done: "
               + landed
               + "/"
               + total
               + " landed as planned, first use tick "
               + firstUseTick
               + ", last use tick "
               + lastUseTick
               + ", all answered by tick "
               + tick
               + ", now at "
               + where(self)
         );
      } else {
         Logger.warn(tag() + "over: " + landed + " of " + fired + " use(s) landed as planned (" + total + " planned), now at " + where(self) + " — " + outcome);
      }

      Consumer<String> done = onFinish;
      boolean wasCrouched = hasShifted;
      visibleDone = chainVisible && outcome == null;
      onFinish = null;
      busy = false;
      draining = false;
      hasShifted = false;
      chainGone = null;
      queue.clear();
      inFlight.clear();
      endVisible();
      releaseHeading(self);
      if (wasCrouched) {
         stand();
      }

      if (done != null) {
         done.accept(outcome);
      }
   }

   private static void releaseHeading(LocalPlayer self) {
      SilentAim.release(PathfinderWarps.class);
      if (self != null && lastSent != null) {
         float wanted = RotationUtils.unwrap(self.getYRot(), lastSent.yaw());
         float shift = wanted - self.getYRot();
         if (shift != 0.0F) {
            self.setYRot(wanted);
            self.yRotO += shift;
         }
      }

      lastSent = null;
   }

   private static void stand() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientPacketListener connection = minecraft.getConnection();
      if (connection != null) {
         LocalPlayer self = minecraft.player;
         connection.send(new ServerboundPlayerInputPacket(self == null ? STANDING : self.input.keyPresses));
      }
   }

   private static void tickVisible(LocalPlayer self, ClientLevel level, long now) {
      press.beginTick();
      int tick = self.tickCount;
      if (SilentAim.active() && !SilentAim.heldBy(PathfinderWarps.class)) {
         foreignAimTick = tick;
      }

      boolean aimOurs = tick > foreignAimTick;
      if (crouchTicks == 0) {
         crouchTicks = 2;
         firstCrouchNanos = heldCrouchNanos != 0L && self.isShiftKeyDown()
            ? heldCrouchNanos
            : (crouchAheadNanos != 0L && self.isShiftKeyDown() ? crouchAheadNanos : now);
         crouchAheadNanos = 0L;
         aimSince = tick;
         wandSince = tick;
      }

      if (pressedAt >= 0 && tick > pressedAt) {
         if (press.landed() <= landedBeforePress) {
            Fired unsent = (Fired)inFlight.pollLast();
            if (unsent != null) {
               queue.add(0, unsent.hop());
               fired--;
            }

            pressedAt = -1;
            if (++silentPresses >= 3) {
               stop("something else is holding right click");
               return;
            }

            Logger.info(tag() + "the press of use " + (fired + 1) + " sent nothing; aiming it again");
         } else {
            silentPresses = 0;
            pressedAt = -1;
         }
      }

      if (draining) {
         drain(tick);
      } else if (queue.isEmpty()) {
         draining = true;
         drain(tick);
      } else {
         boolean waiting = !inFlight.isEmpty();
         if (waiting) {
            drain(tick);
            if (!busy) {
               return;
            }
         }

         Integer slot = EtherwarpHandler.wandSlot();
         if (slot == null) {
            stop("no \"Aspect of the Void\" on the hotbar");
         } else {
            if (self.getInventory().getSelectedSlot() != slot) {
               self.getInventory().setSelectedSlot(slot);
               wandSince = tick;
               armed = false;
               press.settle();
            }

            Hop hop = (Hop)queue.get(0);
            Aim target = waiting ? aimFromLanding(level, hop) : opening(level, self, hop);
            if (target == null) {
               Logger.warn(tag() + "the next warp no longer lands: " + explainOpening(level, self, hop));
               stop("the next warp no longer lands from where you stand");
            } else {
               Aim camera = new Aim(self.getYRot(), self.getXRot());
               Vec3 feet = settledFeet(self);
               boolean lands = !waiting && lands(level, feet, hop, camera);
               boolean placed = false;
               Vec3 finishFrom = feet;
               if (waiting) {
                  Fired flying = (Fired)inFlight.peekLast();
                  finishFrom = flying == null ? null : flying.hop().feetExpected(level).subtract(0.0, 0.05, 0.0);
               }

               if (finishFrom != null && !lands && !armed && RotationUtils.angleBetween(camera.yaw(), camera.pitch(), target.yaw(), target.pitch()) < 8.0F) {
                  Aim step = finishFor(level, finishFrom, hop, camera, target);
                  if (step != null) {
                     target = step;
                     float off = RotationUtils.angleBetween(camera.yaw(), camera.pitch(), step.yaw(), step.pitch());
                     if (off <= 3.0F) {
                        self.setYRot(RotationUtils.continuous(self, step.yaw()));
                        self.setXRot(step.pitch());
                        hand.placed(step.yaw(), step.pitch(), off);
                        placed = true;
                        Debug.log(
                           "visible-warps", String.format(Locale.ROOT, "tick %d use %d: placed on a landing heading %.2f degrees off", tick, fired + 1, off)
                        );
                     }
                  }
               }

               if (!waiting && lands && !armed && !placed && hand.lastStep() <= 8.0F) {
                  hand.placed(camera.yaw(), camera.pitch(), 0.0F);
                  placed = true;
               }

               if (armed) {
                  Debug.log("visible-warps", "tick " + tick + " use " + (fired + 1) + ": armed, lands " + lands);
                  if (lands) {
                     if (aimOurs && press.click("the warp")) {
                        fireVisible(self, hop, camera, tick, now);
                     }

                     return;
                  }

                  armed = false;
                  press.settle();
               }

               String paced = pace(pacing(tick, now));
               if (Debug.on("visible-warps")) {
                  Debug.log(
                     "visible-warps",
                     String.format(
                        Locale.ROOT,
                        "tick %d use %d: %s, lands %s, settled %s, wand %s, sneak %s, still %s, %s, %.2f degrees off",
                        tick,
                        fired + 1,
                        waiting ? "waiting for the reply" : "landed",
                        lands,
                        hand.settled(),
                        tick > wandSince,
                        self.isShiftKeyDown(),
                        stood(self),
                        paced == null ? "paced" : paced,
                        RotationUtils.angleBetween(camera.yaw(), camera.pitch(), target.yaw(), target.pitch())
                     )
                  );
               }

               if (lands && hand.settled() && tick > wandSince && self.isShiftKeyDown() && stood(self) && paced == null && aimOurs) {
                  armed = true;
                  if (press.click("the warp")) {
                     fireVisible(self, hop, camera, tick, now);
                  }
               } else {
                  if (!waiting
                     && !press.holding()
                     && tick > wandSince
                     && self.isShiftKeyDown()
                     && stood(self)
                     && paced == null
                     && RotationUtils.angleBetween(camera.yaw(), camera.pitch(), target.yaw(), target.pitch()) < 8.0F) {
                     press.click("the warp");
                  }

                  if (lands && finishHop == hop && finishAim != null) {
                     target = camera;
                  }

                  if (!placed) {
                     hand.step(self, target.yaw(), target.pitch(), Style.WARP);
                  }

                  if (!waiting
                     && finishHop == hop
                     && finishAim == null
                     && !lands
                     && RotationUtils.angleBetween(camera.yaw(), camera.pitch(), target.yaw(), target.pitch()) < 8.0F) {
                     noLandingTicks++;
                  } else {
                     noLandingTicks = 0;
                  }

                  if (!waiting && (tick - aimSince > 20 || noLandingTicks > 8)) {
                     Logger.warn(
                        tag()
                           + "could not put the camera on use "
                           + (fired + 1)
                           + "/"
                           + total
                           + " ("
                           + hop.brief()
                           + ") within 20 ticks; camera "
                           + String.format(Locale.ROOT, "yaw %.3f pitch %.3f", camera.yaw(), camera.pitch())
                           + " lands on "
                           + Etherwarps.landingOf(level, self.position(), camera)
                     );
                     failure = "a warp could not be lined up";
                     missedLanding = hop.landing();
                     lastBlame = Blame.AIM;
                     queue.clear();
                     draining = true;
                     drain(tick);
                  }
               }
            }
         }
      }
   }

   private static Aim aimFromLanding(BlockGetter level, Hop hop) {
      if (preAimFor != hop) {
         preAimFor = hop;
         Fired flying = (Fired)inFlight.peekLast();
         Aim steady = flying == null ? null : Etherwarps.aimAtSteady(level, flying.hop().feetExpected(level).subtract(0.0, 0.05, 0.0), hop.landing());
         preAim = steady == null ? hop.aim() : steady;
      }

      return preAim;
   }

   public static void crouchAhead() {
      if (crouchAheadNanos == 0L) {
         crouchAheadNanos = System.nanoTime();
      }
   }

   public static void releaseCrouch() {
      crouchAheadNanos = 0L;
   }

   public static void holdCrouch(boolean held) {
      if (!held) {
         heldCrouchNanos = 0L;
      } else if (heldCrouchNanos == 0L) {
         heldCrouchNanos = System.nanoTime();
      }
   }

   public static boolean crouchHeld() {
      return heldCrouchNanos != 0L;
   }

   private static boolean stood(LocalPlayer self) {
      if (pressOnTheMove && self.onGround()) {
         return true;
      } else {
         double dx = self.getX() - self.xo;
         double dz = self.getZ() - self.zo;
         return dx * dx + dz * dz < 1.0E-4;
      }
   }

   private static void fireVisible(LocalPlayer self, Hop hop, Aim camera, int tick, long now) {
      RouteWatch.expectingLanding();
      queue.remove(0);
      fired++;
      if (firstUseTick < 0) {
         firstUseTick = tick;
      }

      lastUseTick = tick;
      lastUseNanos = now;
      lastUseServerTicks = ServerClock.ticks();
      lastActivityTick = tick;
      inFlight.addLast(new Fired(fired, hop, camera, tick, self.position()));
      visibleUses++;
      armed = false;
      aimSince = tick;
      pressedAt = tick;
      landedBeforePress = press.landed();
      Logger.info(
         tag()
            + "use "
            + fired
            + "/"
            + total
            + " tick "
            + tick
            + " (visible) from "
            + where(self)
            + " aiming "
            + hop.landing().toShortString()
            + String.format(Locale.ROOT, " camera yaw %.3f pitch %.3f", camera.yaw(), camera.pitch())
            + ", "
            + inFlight.size()
            + " out"
      );
   }

   private static boolean lands(BlockGetter level, Vec3 feet, Hop hop, Aim heading) {
      return hop.landing().above().equals(Etherwarps.landingOf(level, feet, heading));
   }

   private static Vec3 settledFeet(LocalPlayer self) {
      Vec3 feet = self.position();
      return self.onGround() ? feet : feet.subtract(0.0, 0.05, 0.0);
   }

   private static Aim stepThatLands(BlockGetter level, Vec3 feet, Hop hop, Aim camera) {
      float step = RotationUtils.gcd();

      for (int ring = 1; ring <= 6; ring++) {
         for (int dy = -ring; dy <= ring; dy++) {
            for (int dp = -ring; dp <= ring; dp++) {
               if (Math.max(Math.abs(dy), Math.abs(dp)) == ring) {
                  Aim heading = new Aim(camera.yaw() + dy * step, camera.pitch() + dp * step);
                  if (lands(level, feet, hop, heading)) {
                     return heading;
                  }
               }
            }
         }
      }

      return null;
   }

   private static Aim finishFor(BlockGetter level, Vec3 feet, Hop hop, Aim camera, Aim target) {
      if (finishHop == hop && finishFeet != null && finishFeet.distanceToSqr(feet) < 1.0E-4) {
         if (finishAim != null && lands(level, feet, hop, finishAim)) {
            return finishAim;
         }

         if (finishAim == null) {
            return stepThatLands(level, feet, hop, camera);
         }
      }

      finishHop = hop;
      finishFeet = feet;
      finishAim = landingNear(level, feet, hop, camera, target);
      return finishAim != null ? finishAim : stepThatLands(level, feet, hop, camera);
   }

   private static Aim landingNear(BlockGetter level, Vec3 feet, Hop hop, Aim camera, Aim target) {
      float step = RotationUtils.gcd();
      int baseYaw = Math.round(RotationUtils.wrapDegrees(target.yaw() - camera.yaw()) / step);
      int basePitch = Math.round((target.pitch() - camera.pitch()) / step);

      for (int ring = 0; ring <= 8; ring++) {
         for (int dy = -ring; dy <= ring; dy++) {
            for (int dp = -ring; dp <= ring; dp++) {
               if (Math.max(Math.abs(dy), Math.abs(dp)) == ring) {
                  Aim heading = onGrid(camera, step, baseYaw + dy, basePitch + dp);
                  if (heading != null && lands(level, feet, hop, heading)) {
                     Aim deeper = onGrid(camera, step, baseYaw + dy + Integer.signum(dy), basePitch + dp + Integer.signum(dp));
                     return ring > 0 && deeper != null && lands(level, feet, hop, deeper) ? deeper : heading;
                  }
               }
            }
         }
      }

      for (int far = 9; far <= 28; far++) {
         for (int sign = -1; sign <= 1; sign += 2) {
            for (int dy : NEAR_YAW_STEPS) {
               Aim heading = onGrid(camera, step, baseYaw + dy, basePitch + sign * far);
               if (heading != null && lands(level, feet, hop, heading)) {
                  return heading;
               }
            }
         }
      }

      return null;
   }

   private static Aim onGrid(Aim camera, float step, int yawSteps, int pitchSteps) {
      float pitch = camera.pitch() + pitchSteps * step;
      return !(pitch < -90.0F) && !(pitch > 90.0F) ? new Aim(camera.yaw() + yawSteps * step, pitch) : null;
   }

   private static void endVisible() {
      preAimFor = null;
      finishHop = null;
      finishAim = null;
      foreignAimTick = Integer.MIN_VALUE;
      if (chainVisible) {
         press.reset();
      }

      chainVisible = false;
      armed = false;
      pressedAt = -1;
   }

   public static Input inputOverride(Input input) {
      boolean crouching = heldCrouchNanos != 0L || (busy ? chainVisible : crouchAheadNanos != 0L);
      return crouching && !input.shift() ? new Input(input.forward(), input.backward(), input.left(), input.right(), input.jump(), true, input.sprint()) : null;
   }

   public static boolean pressing() {
      return chainVisible && press.pressing();
   }

   public static void sawPacket(Object packet) {
      if (chainVisible) {
         press.sawPacket(packet);
      }
   }

   public static boolean headFree() {
      return busy ? chainVisible && queue.isEmpty() && pressedAt < 0 && !press.pressing() : visibleDone;
   }

   public static int visibleUses() {
      return visibleUses;
   }

   public static int silentUses() {
      return silentUses;
   }

   public static int handCrouches() {
      return handCrouches;
   }

   private static String tag() {
      return (chainTransmit ? "transmit chain #" : "nav chain #") + chain + ": ";
   }

   private static String fmt(Vec3 at) {
      return String.format(Locale.ROOT, "%.2f,%.2f,%.2f", at.x, at.y, at.z);
   }

   private static String where(LocalPlayer self) {
      return self == null ? "?" : self.blockPosition().toShortString() + " (feet " + fmt(self.position()) + ")";
   }

   public static boolean suppresses(ServerboundPlayerInputPacket packet) {
      return busy && !chainTransmit && !packet.input().shift();
   }
}
