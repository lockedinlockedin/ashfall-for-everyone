package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.autop3.P3Align;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.movement.TimerModule;
import com.notmeower.client.impl.utils.BlinkStream.Event;
import com.notmeower.client.impl.utils.BlinkStream.Flying;
import com.notmeower.client.impl.utils.BlinkStream.Pong;
import com.notmeower.client.impl.utils.BlinkStream.TickEnd;
import com.notmeower.client.impl.utils.TickBlink.HeldChange;
import com.notmeower.client.impl.utils.TickBlink.HeldPong;
import com.notmeower.client.impl.utils.TickBlink.Moving;
import com.notmeower.client.impl.utils.TickBlink.NpcTick;
import com.notmeower.client.impl.utils.TickBlink.WirePacket;
import com.notmeower.client.mixin.AccessorClientInput;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.InvokerConnection;
import io.netty.channel.ChannelFutureListener;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundChatAckPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.network.protocol.game.ServerboundChatSessionUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundContainerSlotStateChangedPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.network.protocol.game.ServerboundSeenAdvancementsPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;

public final class TickBlink {
   public static final int MAX_TICKS = 26;
   public static final int MEASURED_CLEAN_TICKS = 20;
   private static boolean enabled;
   private static int charge;
   private static int maxCharge = 19;
   private static boolean groundOnly;
   private static boolean fundingOnly;
   private static final Set<Object> FUNDERS = new HashSet();
   private static String borrower;
   private static String borrowRefusal = "";
   private static TickBlink.PongPacing pongPacing = TickBlink.PongPacing.AT_END;
   private static boolean holdPongs = true;
   private static int maxHeldPongs = 19;
   private static int cooldown;
   private static long lastBlinkAtMs;
   private static boolean rotationDesync;
   private static boolean useRealInput = true;
   private static boolean forceSprint = true;
   private static int blinkCap;
   private static boolean flushBeforeInteractions;
   private static boolean autoStop = true;
   private static boolean messages;
   private static TickBlink.Balance balance = TickBlink.Balance.CLAMP;
   private static double maxBlocks = 8.0;
   private static int maxBankAge;
   private static boolean creditClamp;
   private static final int TICK_MS = 50;
   private static final int TIMER_LIMIT_TICKS = 22;
   private static final double SPRINT_BLOCKS_PER_TICK = 0.2806;
   private static final int TRAVEL_SAMPLES = 40;
   private static final double[] travelSamples = new double[40];
   private static int travelCursor;
   private static double lastSampleX;
   private static double lastSampleZ;
   private static boolean travelPrimed;
   private static boolean rebaselineTravel;
   private static boolean emittedMovement;
   private static boolean replayBlocked;
   private static int replayedTicks;
   private static BooleanSupplier burstClearer;
   private static final List<BooleanSupplier> BURST_ACTORS = new CopyOnWriteArrayList();
   private static int skippedDelimiters;
   private static TickBlink.Budget lastBudget = TickBlink.Budget.EMPTY;
   private static boolean payingDebt;
   private static String lastSyncReason = "";
   private static final Deque<HeldPong> HELD = new ArrayDeque();
   private static final Deque<HeldPong> DRAINING = new ArrayDeque();
   private static final int DRAIN_PER_TICK = 5;
   private static long ackSeq;
   private static final Map<Packet<?>, Long> PONG_BORN = new IdentityHashMap();
   private static boolean wireTickSincePong;
   private static boolean wireMovedSinceEnd;
   private static int movesSinceAccept = -1;
   private static int chargeAtAccept = -1;
   private static long lastAcceptTick = -1L;
   private static final long CLOCK_DRIFT_MS = 120L;
   private static long closeOnTick = -1L;
   private static long lastFlushMs = -1L;
   private static long lastAnsweredMs = -1L;
   private static boolean wireActedSinceEnd;
   private static int quietTicks;
   private static boolean quietAfterFlushOn = false;
   private static boolean answerAhead = true;
   private static volatile boolean teleportWasResync;
   public static final int MAX_ACK_AGE_TICKS = 20;
   static final long UNDER_A_SECOND_MS = 950L;
   private static long lastAnsweredAgeMs = -1L;
   public static final int MAX_HELD_ACKS = 48;
   private static volatile boolean flushing;
   private static long lastPositionMs;
   private static int starvationMs = 3000;
   private static int foreign;
   private static int knockbacks;
   private static int withdrawn;
   private static boolean replaying;
   private static boolean sentMoveThisTick;
   private static boolean desyncActive;
   private static int movesSinceBank;
   private static long bankBuiltAt = -1L;
   private static int watch;
   private static long blinkAt = -1L;
   private static int blinkTicks;
   private static double blinkDistance;
   private static Vec3 blinkFrom = Vec3.ZERO;
   private static Vec3 blinkTo = Vec3.ZERO;
   private static Vec3 blinkHeading = Vec3.ZERO;
   private static Vec3 lastWatchPos = Vec3.ZERO;
   private static int watchSetbacks;
   private static int watchElsewhere;
   private static double watchWorstSetback;
   private static double watchWorstAlong;
   private static int watchCarried;
   private static boolean clientLoaded;
   private static long loadedAt;
   private static final int LOAD_TIMEOUT_TICKS = 60;
   public static final int DEEP_FILL_TICKS = 21;
   public static final int SETTLE_TICKS = 10;
   private static volatile int settleTicks = 10;
   private static long settleLoggedBank = Long.MIN_VALUE;
   private static long settleLoggedAccept = Long.MIN_VALUE;
   private static long settleLoggedWait = Long.MIN_VALUE;
   private static boolean blinkMessages = true;
   private static final TickBlink.Hooks LISTENER = new TickBlink.Hooks();
   private static long waitingSinceMs = -1L;
   private static long waitingNeedMs;
   private static boolean waitingKnockback;
   private static boolean waitingPosRot;
   private static boolean waitingStanding;
   static final long STANDING_HOLD_MS = 950L;
   private static boolean standingHold = true;
   private static Vec3 stillVelocity = Vec3.ZERO;
   private static boolean landingOwed;
   private static boolean acceptPosRotNext;
   private static boolean landingPos = true;
   private static final Deque<WirePacket> ON_THE_WIRE = new ArrayDeque();
   private static boolean releasingWire;
   private static boolean answersWait = true;
   private static final double AT_REST_SQR = 1.0E-5;
   private static int heldAttributePackets;
   private static final Deque<HeldChange> HELD_CHANGES = new ArrayDeque();
   private static final long[] NO_BLOCKS = new long[0];
   private static final Long2IntOpenHashMap HELD_AT = new Long2IntOpenHashMap();
   private static final Long2LongOpenHashMap OWN_DIGS = new Long2LongOpenHashMap();
   private static final long OWN_DIG_ANSWER_MS = 1000L;
   private static final int BLOCK_HOLD_REACH = 32;
   private static boolean applyingChange;
   private static boolean holdChanges = true;
   private static final long HELD_CHANGE_LIMIT_MS = 2500L;
   private static boolean narrowHold = true;
   private static final double BLOCK_WATCH_RANGE = 8.0;
   private static boolean npc;
   private static final List<NpcTick> NPC_TICKS = new ArrayList();
   private static final List<Packet<?>> NPC_PENDING = new ArrayList();
   private static Packet<?> npcMove;
   private static boolean npcKnockback;
   private static long npcDropAtMs;
   private static int npcDrops;
   private static boolean npcAcceptPosRot;
   private static final int NPC_MAX_HOLD_TICKS = 60;
   private static int npcHoldTicks;
   private static final long INBOUND_WINDOW_MS = 500L;
   private static final Map<String, Integer> INBOUND = new TreeMap();
   private static final StringBuilder INBOUND_NEAR = new StringBuilder();
   private static long inboundSinceMs = -1L;
   private static int inboundTeleportId;
   private static final int WATCH_TICKS = 25;
   private static boolean vanillaKeyTiming = true;
   private static boolean primeAtCap = true;

   public static void setBurstClearer(BooleanSupplier clearer) {
      burstClearer = clearer;
   }

   public static void addBurstActor(BooleanSupplier actor) {
      BURST_ACTORS.add(actor);
   }

   static long holdMs(int windowTicks, int depth) {
      long window = windowTicks * 50L;
      long pays = depth * 50L - 120L + 50L;
      return Math.min(window, Math.max(pays, 950L));
   }

   public static long holdMs() {
      return holdMs(Math.max(maxHeldPongs, Math.min(maxCharge, 20)), maxCharge);
   }

   public static long lastAnsweredAgeMs() {
      return lastAnsweredAgeMs;
   }

   private TickBlink() {
   }

   public static boolean serverIsListening() {
      return clientLoaded || TickBlinkDebug.tick() - loadedAt >= 60L;
   }

   static void joinWindowOpened() {
      clientLoaded = false;
      loadedAt = TickBlinkDebug.tick();
   }

   public static boolean enabled() {
      return enabled;
   }

   public static boolean lastReplayBlocked() {
      return replayBlocked;
   }

   public static int charge() {
      return charge;
   }

   public static int withdrawn() {
      return withdrawn;
   }

   public static int maxCharge() {
      return maxCharge;
   }

   public static boolean full() {
      return charge >= maxCharge;
   }

   public static void setSettleTicks(int ticks) {
      settleTicks = Math.max(0, Math.min(26, ticks));
   }

   public static int settleTicks() {
      return settleTicks;
   }

   public static boolean settled() {
      if (waitingSinceMs >= 0L && charge >= 21) {
         if (TickBlinkDebug.on() && settleLoggedWait != waitingSinceMs) {
            settleLoggedWait = waitingSinceMs;
            TickBlinkDebug.line(
               "bank",
               "a burst waits for the teleport's accept, held "
                  + (System.currentTimeMillis() - waitingSinceMs)
                  + "ms for its oldest ack, and "
                  + settleTicks
                  + " ticks past it"
            );
         }

         return false;
      } else {
         long age = bankAge();
         long sinceAccept = ticksSinceAccept();
         boolean settled = settled(charge, age, sinceAccept);
         if (!settled && TickBlinkDebug.on() && (settleLoggedBank != bankBuiltAt || settleLoggedAccept != lastAcceptTick)) {
            settleLoggedBank = bankBuiltAt;
            settleLoggedAccept = lastAcceptTick;
            TickBlinkDebug.line(
               "bank",
               "a burst waits "
                  + settleTicksLeft()
                  + " tick(s) — the bank of "
                  + charge
                  + " last grew "
                  + age
                  + "t ago"
                  + (sinceAccept < 0L ? "" : ", a teleport was accepted " + sinceAccept + "t ago")
                  + ", and a burst of 21 or more inside "
                  + settleTicks
                  + " ticks of either is refused"
            );
         }

         return settled;
      }
   }

   public static boolean settled(int charge, long bankAge, long sinceAccept) {
      return charge < 21 || (bankAge < 0L || bankAge >= settleTicks) && (sinceAccept < 0L || sinceAccept >= settleTicks);
   }

   public static int settleTicksLeft() {
      if (waitingSinceMs >= 0L && charge >= 21) {
         HeldPong oldest = oldestOwed();
         long shortMs = oldest == null ? 0L : Math.max(0L, waitingNeedMs - (System.currentTimeMillis() - oldest.heldMs()));
         return (int)((shortMs + 50L - 1L) / 50L) + settleTicks;
      } else {
         long age = bankAge();
         long sinceAccept = ticksSinceAccept();
         if (settled(charge, age, sinceAccept)) {
            return 0;
         } else {
            long left = Math.max(age < 0L ? 0L : settleTicks - age, sinceAccept < 0L ? 0L : settleTicks - sinceAccept);
            return (int)Math.max(1L, left);
         }
      }
   }

   public static long ticksSinceAccept() {
      return lastAcceptTick < 0L ? -1L : TickBlinkDebug.tick() - lastAcceptTick;
   }

   public static boolean isReplaying() {
      return replaying;
   }

   public static int movesSinceBank() {
      return movesSinceBank;
   }

   public static long bankAge() {
      return bankBuiltAt < 0L ? -1L : TickBlinkDebug.tick() - bankBuiltAt;
   }

   public static void setMaxCharge(int ticks) {
      maxCharge = Math.clamp(ticks, 1, 26);
      if (charge > maxCharge) {
         int dropped = charge - maxCharge;
         charge = maxCharge;
         announceDrain(dropped, "the depth cap dropped to " + maxCharge + " (those ticks will never be claimed)");
      }
   }

   public static int heldPongs() {
      return HELD.size() + DRAINING.size();
   }

   public static int maxHeldPongs() {
      return maxHeldPongs;
   }

   public static void setPongPacing(TickBlink.PongPacing pacing) {
      pongPacing = pacing;
   }

   public static void setHoldPongs(boolean on) {
      holdPongs = on;
   }

   public static void setMaxHeldPongs(int count) {
      maxHeldPongs = Math.clamp(count, 1, 20);
   }

   public static void setCooldownMs(int millis) {
      cooldown = Math.max(0, millis);
   }

   public static int cooldownMs() {
      return cooldown;
   }

   public static long cooldownLeft() {
      return cooldown > 0 && lastBlinkAtMs != 0L ? Math.max(0L, cooldown - (System.currentTimeMillis() - lastBlinkAtMs)) : 0L;
   }

   public static void setRotationDesync(boolean on) {
      rotationDesync = on;
   }

   public static void setUseRealInput(boolean on) {
      useRealInput = on;
   }

   public static void setForceSprint(boolean on) {
      forceSprint = on;
   }

   public static void setBlinkMessages(boolean on) {
      blinkMessages = on;
   }

   public static void sayUsed(int used, int remaining) {
      if (blinkMessages && used > 0) {
         Style numbers = Style.EMPTY.withColor(ChatFormatting.WHITE);
         Style words = Style.EMPTY.withColor(TextColor.fromRgb(Theme.PURPLE & 16777215));
         Chat.send(
            Component.literal(String.valueOf(used))
               .withStyle(numbers)
               .append(Component.literal(used == 1 ? " tick used " : " ticks used ").withStyle(words))
               .append(Component.literal("(" + remaining).withStyle(numbers))
               .append(Component.literal(" remaining").withStyle(words))
               .append(Component.literal(")").withStyle(numbers))
         );
      }
   }

   public static void setBlinkCap(int ticks) {
      blinkCap = Math.max(0, ticks);
   }

   public static int blinkCap() {
      return blinkCap;
   }

   public static void setFlushBeforeInteractions(boolean on) {
      flushBeforeInteractions = on;
   }

   public static void setAutoStop(boolean on) {
      autoStop = on;
   }

   public static void setMessages(boolean on) {
      messages = on;
   }

   public static String lastSyncReason() {
      return lastSyncReason;
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static void start() {
      enabled = true;
      fundingOnly = false;
   }

   public static boolean startFunding(Object owner) {
      if (enabled && !fundingOnly) {
         return false;
      } else {
         FUNDERS.add(owner);
         enabled = true;
         fundingOnly = true;
         return true;
      }
   }

   public static void stopFunding(Object owner) {
      FUNDERS.remove(owner);
      if (fundingOnly && FUNDERS.isEmpty()) {
         stop();
      }
   }

   public static boolean funding() {
      return enabled && fundingOnly;
   }

   public static boolean borrow(String who) {
      if (who.equals(borrower)) {
         return true;
      } else if (borrower != null) {
         borrowRefusal = borrower + " has the engine";
         return false;
      } else if (enabled && fundingOnly) {
         borrowRefusal = "a route is funding a bank";
         return false;
      } else if (enabled) {
         borrowRefusal = "Blink has the engine";
         return false;
      } else if (npc && npcHolding()) {
         borrowRefusal = "a held walk is still going out";
         return false;
      } else {
         borrower = who;
         borrowRefusal = "";
         start();
         return true;
      }
   }

   public static void handBack(String who, String why) {
      if (!who.equals(borrower)) {
         if (borrower != null) {
            Logger.info("tick blink hand back refused: " + who + " asked, " + borrower + " holds it");
         }
      } else {
         borrower = null;
         boolean owes = charge > 0
            || !HELD.isEmpty()
            || !DRAINING.isEmpty()
            || waitingSinceMs >= 0L
            || !ON_THE_WIRE.isEmpty()
            || desyncActive
            || npc && npcHolding();
         if (owes) {
            settle(who + " handed the engine back: " + why);
         }

         stop();
      }
   }

   public static boolean borrowed() {
      return borrower != null;
   }

   public static String borrower() {
      return borrower;
   }

   public static String borrowRefusal() {
      return borrowRefusal;
   }

   public static void stop() {
      if (enabled) {
         enabled = false;
         fundingOnly = false;
         FUNDERS.clear();
         stopDesync();
      }
   }

   public static void toggle() {
      if (enabled) {
         release();
      } else {
         start();
      }
   }

   public static void reset() {
      reset("the bank was reset");
   }

   public static void reset(String why) {
      announceDrain(charge, why);
      stopDesync();
      answerWaiting("the bank was reset", true);
      landingOwed = false;
      acceptPosRotNext = false;
      releaseChanges(Long.MAX_VALUE);
      HELD.clear();
      DRAINING.clear();
      closeOnTick = -1L;
      lastAnsweredMs = -1L;
      PONG_BORN.clear();
      wireTickSincePong = false;
      wireMovedSinceEnd = false;
      movesSinceAccept = -1;
      chargeAtAccept = -1;
      lastFlushMs = -1L;
      lastAnsweredAgeMs = -1L;
      quietTicks = 0;
      wireActedSinceEnd = false;
      watch = 0;
      blinkAt = -1L;
      blinkTicks = 0;
      blinkFrom = Vec3.ZERO;
      blinkTo = Vec3.ZERO;
      blinkHeading = Vec3.ZERO;
      lastWatchPos = Vec3.ZERO;
      watchSetbacks = 0;
      watchElsewhere = 0;
      watchWorstSetback = 0.0;
      watchWorstAlong = 0.0;
      watchCarried = 0;
      blinkDistance = 0.0;
      skippedDelimiters = 0;
      charge = 0;
      NPC_TICKS.clear();
      NPC_PENDING.clear();
      npcMove = null;
      npcKnockback = false;
      npcHoldTicks = 0;
      npcAcceptPosRot = false;
      sentMoveThisTick = false;
      movesSinceBank = 0;
      bankBuiltAt = -1L;
      lastAcceptTick = -1L;
      clearInbound();
      withdrawn = 0;
      knockbacks = 0;
      foreign = 0;
      if (fundingOnly) {
         enabled = false;
      }

      fundingOnly = false;
      FUNDERS.clear();
      if (borrower != null) {
         Logger.info("tick blink borrow by " + borrower + " ended: " + why);
         borrower = null;
         enabled = false;
      }

      borrowRefusal = "";
      lastPositionMs = 0L;
      Arrays.fill(travelSamples, 0.0);
      travelCursor = 0;
      lastSampleX = 0.0;
      lastSampleZ = 0.0;
      travelPrimed = false;
      TickBlinkDebug.resetClock();
   }

   public static void onTickStart() {
      TickBlinkDebug.advance();
      disarmUnowned();
      sentMoveThisTick = false;
      sampleTravel();
      npcBackstops();
      starvationGuard();
      answerWhenOfAge();
      drainHeld();
      ageHeld();
      staleChanges();
      orphanedAcks();
      updateDesync();
      if (TickBlinkDebug.on()) {
         traceTick();
      }
   }

   public static void onFrame() {
      answerWhenOfAge();
      ageHeld();
   }

   private static void disarmUnowned() {
      if (fundingOnly && FUNDERS.isEmpty()) {
         Logger.error("tickblink: funding charge had no owner, disarming charge=" + charge);
         stop();
      }
   }

   private static void sampleTravel() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         travelPrimed = false;
      } else {
         double x = self.getX();
         double z = self.getZ();
         if (rebaselineTravel) {
            rebaselineTravel = false;
            lastSampleX = x;
            lastSampleZ = z;
            travelPrimed = true;
         } else {
            if (travelPrimed) {
               double dx = x - lastSampleX;
               double dz = z - lastSampleZ;
               travelSamples[travelCursor] = Math.sqrt(dx * dx + dz * dz);
               travelCursor = (travelCursor + 1) % 40;
            }

            lastSampleX = x;
            lastSampleZ = z;
            travelPrimed = true;
         }
      }
   }

   private static void starvationGuard() {
      if (starvationMs > 0 && charge > 0 && !replaying) {
         if (Minecraft.getInstance().player != null) {
            if (lastPositionMs == 0L) {
               lastPositionMs = System.currentTimeMillis();
            } else {
               long silent = System.currentTimeMillis() - lastPositionMs;
               if (silent > starvationMs) {
                  forcedSync("position starvation guard — " + silent + "ms without a position packet");
                  lastPositionMs = System.currentTimeMillis();
               }
            }
         }
      }
   }

   public static double perTickTravel() {
      double most = 0.0;

      for (double sample : travelSamples) {
         if (sample > most) {
            most = sample;
         }
      }

      return Math.max(0.2806, most);
   }

   private static void orphanedAcks() {
      if (charge <= 0 && !HELD.isEmpty()) {
         int owed = HELD.size();

         while (!HELD.isEmpty()) {
            DRAINING.addLast((HeldPong)HELD.removeFirst());
         }

         if (TickBlinkDebug.on()) {
            TickBlinkDebug.line("pong", "bank spent without a burst — " + owed + " ack(s) handed to the drain rather than flushed");
         }
      }
   }

   private static void ageHeld() {
      if (!HELD.isEmpty() && DRAINING.isEmpty() && waitingSinceMs < 0L) {
         long now = System.currentTimeMillis();
         long window = holdMs();

         while (!HELD.isEmpty() && now - ((HeldPong)HELD.peekFirst()).heldMs() >= window) {
            HeldPong aged = (HeldPong)HELD.removeFirst();
            lastAnsweredAgeMs = now - aged.heldMs();
            lastAnsweredMs = now;
            answerInTurn(aged);
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line(
                  "pong", "ack aged out at " + (now - aged.heldMs()) + "ms of a " + window + "ms hold — answered before the resync line, queue=" + HELD.size()
               );
            }
         }
      }
   }

   private static boolean quietAfterFlush(long now) {
      return quietAfterFlushOn && enabled && !fundingOnly && holdPongs && !replaying && lastFlushMs >= 0L
         ? quietHolds(now, lastFlushMs, lastAnsweredMs, holdMs())
         : false;
   }

   static boolean quietHolds(long now, long flushMs, long answeredMs, long holdMs) {
      return now - flushMs < holdMs + 100L && answeredMs <= flushMs;
   }

   private static String nextAckAge(long now) {
      HeldPong next = DRAINING.isEmpty() ? (HeldPong)HELD.peekFirst() : (HeldPong)DRAINING.peekFirst();
      if (next == null) {
         return "has not arrived";
      } else {
         long age = now - next.heldMs();
         return "is " + age + "ms old, funding " + (age + 120L) / 50L + " of " + charge;
      }
   }

   private static boolean isPlayerAction(Packet<?> packet) {
      return packet instanceof ServerboundAttackPacket
         || packet instanceof ServerboundInteractPacket
         || packet instanceof ServerboundUseItemOnPacket
         || packet instanceof ServerboundUseItemPacket
         || packet instanceof ServerboundSwingPacket
         || packet instanceof ServerboundPlayerActionPacket
         || packet instanceof ServerboundPlayerCommandPacket
         || packet instanceof ServerboundPlayerInputPacket
         || packet instanceof ServerboundSetCarriedItemPacket
         || packet instanceof ServerboundContainerClickPacket
         || packet instanceof ServerboundPickItemFromBlockPacket
         || packet instanceof ServerboundPickItemFromEntityPacket;
   }

   public static void setQuietAfterFlush(boolean on) {
      quietAfterFlushOn = on;
   }

   private static void drainHeld() {
      if (!DRAINING.isEmpty() && waitingSinceMs < 0L) {
         for (int sent = 0; sent < 5 && !DRAINING.isEmpty(); sent++) {
            answerInTurn((HeldPong)DRAINING.removeFirst());
         }

         lastAnsweredMs = System.currentTimeMillis();
         if (TickBlinkDebug.on()) {
            TickBlinkDebug.line("pong", "drained — " + DRAINING.size() + " ack(s) still owed");
         }
      }
   }

   public static void answerAheadOfKnockback(Packet<?> packet) {
      if (answerAhead) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            String kind;
            if (packet instanceof ClientboundSetEntityMotionPacket motion) {
               if (motion.id() != self.getId()) {
                  return;
               }

               kind = "velocity";
            } else {
               if (!(packet instanceof ClientboundExplodePacket explode)) {
                  return;
               }

               if (explode.playerKnockback().filter(kick -> kick.lengthSqr() > 0.0).isEmpty()) {
                  return;
               }

               kind = "explosion";
            }

            if (enabled) {
               knockbacks++;
            }

            if (npc && npcHolding()) {
               npcKnockback = true;
            }

            if (HELD.isEmpty() && DRAINING.isEmpty()) {
               if (TickBlinkDebug.on() && enabled) {
                  TickBlinkDebug.line("sync", "inbound " + kind + " — nothing withheld ahead of it, applied now, charge=" + charge);
               }
            } else if (waitForOldest("inbound " + kind + " — applied now", false)) {
               waitingKnockback = true;
            } else {
               int answered = answerOwed();
               closeOnTick = TickBlinkDebug.tick();
               if (TickBlinkDebug.on()) {
                  TickBlinkDebug.line(
                     "sync",
                     "inbound "
                        + kind
                        + " — applied now, the "
                        + answered
                        + " withheld ack(s) the server sent before it answered at once, keeping charge="
                        + charge
                  );
               }
            }
         }
      }
   }

   private static int answerOwed() {
      int answered = DRAINING.size() + HELD.size();
      flushHeld();
      return answered;
   }

   static long waitForOldestMs(boolean tickSincePong, long oldestAgeMs, int charge) {
      return waitForOldestMs(tickSincePong, oldestAgeMs, charge, 50L);
   }

   static long waitForOldestMs(boolean tickSincePong, long oldestAgeMs, int charge, long longestMs) {
      if (tickSincePong && charge > 0) {
         long wait = charge * 50L - 120L - oldestAgeMs;
         return wait > 0L && wait <= longestMs ? wait : 0L;
      } else {
         return 0L;
      }
   }

   private static HeldPong oldestOwed() {
      return DRAINING.isEmpty() ? (HeldPong)HELD.peekFirst() : (HeldPong)DRAINING.peekFirst();
   }

   private static boolean standsStill() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && !TeleportAck.armed()) {
         Input keys = self.input.keyPresses;
         return !keys.forward()
            && !keys.backward()
            && !keys.left()
            && !keys.right()
            && !keys.jump()
            && (self.onGround() || restsOnBlock(self))
            && self.getDeltaMovement().horizontalDistanceSqr() < 1.0E-5;
      } else {
         return false;
      }
   }

   private static boolean restsOnBlock(LocalPlayer self) {
      return self.getDeltaMovement().y <= 0.0 && !self.level().noCollision(self, self.getBoundingBox().move(0.0, -0.001, 0.0));
   }

   public static boolean holdsTravel(LocalPlayer player) {
      if (waitingSinceMs >= 0L && waitingStanding && !waitingKnockback) {
         Input keys = player.input.keyPresses;
         if (!keys.forward() && !keys.backward() && !keys.left() && !keys.right() && !keys.jump()) {
            player.setDeltaMovement(stillVelocity);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean movedOffLastSent(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return Mth.lengthSquared(self.getX() - sent.ashfall$lastSentX(), self.getY() - sent.ashfall$lastSentY(), self.getZ() - sent.ashfall$lastSentZ())
         > Mth.square(2.0E-4);
   }

   private static boolean landingIsOurs() {
      return enabled && landingPos && !replaying && !TeleportAck.armed() && EtherwarpHandler.settled() && !EtherwarpHandler.isBusy() && !PathfinderWarps.busy();
   }

   private static void primeLanding(String when) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         landingOwed = false;
      } else {
         ((AccessorLocalPlayer)self).ashfall$setPositionReminder(20);
         if (TickBlinkDebug.on()) {
            TickBlinkDebug.line("sync", "the teleport moved the player — the Pos vanilla sends on the tick after one is primed " + when);
         }
      }
   }

   private static boolean waitForOldest(String what, boolean teleport) {
      long now = System.currentTimeMillis();
      HeldPong oldest = oldestOwed();
      if (waitingSinceMs < 0L) {
         if (!answersWait || fundingOnly || replaying || oldest == null || !Minecraft.getInstance().isSameThread()) {
            return false;
         }

         boolean standing = teleport && standingHold && standsStill();
         long wait = waitForOldestMs(wireTickSincePong, now - oldest.heldMs(), charge, standing ? 950L : 50L);
         if (wait <= 0L) {
            return false;
         }

         waitingSinceMs = now;
         waitingNeedMs = charge * 50L - 120L;
         waitingStanding = standing;
         if (standing) {
            LocalPlayer self = Minecraft.getInstance().player;
            if (self != null) {
               ((AccessorLocalPlayer)self).ashfall$setPositionReminder(0);
            }
         }
      }

      if (teleport && waitingStanding) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            stillVelocity = self.getDeltaMovement();
         }
      }

      if (TickBlinkDebug.on()) {
         TickBlinkDebug.line(
            "sync",
            what
               + (waitingStanding ? ", standing" : "")
               + " — the "
               + (DRAINING.size() + HELD.size())
               + " withheld ack(s) ahead of it wait for the oldest, "
               + (oldest == null ? "none" : now - oldest.heldMs() + "ms old")
               + ", to reach "
               + waitingNeedMs
               + "ms and fund the bank of "
               + charge
         );
      }

      return true;
   }

   private static void answerWhenOfAge() {
      if (waitingSinceMs >= 0L) {
         long now = System.currentTimeMillis();
         HeldPong oldest = oldestOwed();
         if (oldest == null || now - oldest.heldMs() >= waitingNeedMs) {
            answerWaiting("the oldest came of age");
         } else if (now - waitingSinceMs >= (waitingStanding ? 1000L : 100L)) {
            answerWaiting("it waited " + (now - waitingSinceMs) + "ms, its bound");
         }
      }
   }

   private static void answerWaiting(String why) {
      answerWaiting(why, false);
   }

   private static void answerWaiting(String why, boolean whole) {
      if (waitingSinceMs >= 0L) {
         long now = System.currentTimeMillis();
         long waited = now - waitingSinceMs;
         boolean standing = waitingStanding;
         HeldPong oldest = oldestOwed();
         long age = oldest == null ? -1L : now - oldest.heldMs();
         int owed = DRAINING.size() + HELD.size();
         int behind = ON_THE_WIRE.size();
         if (!whole && !waitingKnockback && !ON_THE_WIRE.isEmpty()) {
            releaseWire();
         } else {
            flushHeld();
         }

         int kept = DRAINING.size() + HELD.size();
         if (TickBlinkDebug.on()) {
            TickBlinkDebug.line(
               "sync",
               "the "
                  + (owed - kept)
                  + " ack(s) a knockback or teleport owed answered after a "
                  + waited
                  + "ms "
                  + (standing ? "standing " : "")
                  + "wait, the oldest "
                  + age
                  + "ms old, "
                  + behind
                  + " packet(s) in turn with them"
                  + (kept > 0 ? ", " + kept + " sent after them still held" : "")
                  + " — "
                  + why
            );
         }
      }
   }

   public static boolean holdAtTheWire(Connection connection, Packet<?> packet, ChannelFutureListener listener, boolean flush) {
      if (waitingSinceMs >= 0L && !releasingWire) {
         boolean posRot = waitingPosRot && packet instanceof PosRot;
         if (!(packet instanceof ServerboundAcceptTeleportationPacket) && !posRot) {
            return false;
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.isSameThread() && minecraft.getConnection() != null && minecraft.getConnection().getConnection() == connection) {
               if (posRot) {
                  waitingPosRot = false;
               }

               ON_THE_WIRE.addLast(new WirePacket(connection, packet, listener, flush, ackSeq));
               return true;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static void releaseWire() {
      if (!HELD.isEmpty() || !DRAINING.isEmpty()) {
         lastFlushMs = System.currentTimeMillis();
      }

      boolean was = flushing;
      flushing = true;

      try {
         sendWireInTurn();
      } finally {
         flushing = was;
      }

      endWait();
   }

   private static void sendWireInTurn() {
      boolean was = releasingWire;
      releasingWire = true;

      try {
         while (!ON_THE_WIRE.isEmpty()) {
            WirePacket held = (WirePacket)ON_THE_WIRE.removeFirst();
            answerThrough(held.afterSeq());
            ((InvokerConnection)held.connection()).ashfall$sendPacket(held.packet(), held.listener(), held.flush());
         }
      } finally {
         releasingWire = was;
      }
   }

   private static void answerThrough(long seq) {
      while (!DRAINING.isEmpty() && ((HeldPong)DRAINING.peekFirst()).seq() <= seq) {
         HeldPong pong = (HeldPong)DRAINING.removeFirst();
         sendRaw(pong.packet());
         releaseChanges(pong.seq());
      }

      while (!HELD.isEmpty() && ((HeldPong)HELD.peekFirst()).seq() <= seq) {
         HeldPong pong = (HeldPong)HELD.removeFirst();
         sendRaw(pong.packet());
         releaseChanges(pong.seq());
      }
   }

   private static void endWait() {
      if (waitingSinceMs >= 0L || !ON_THE_WIRE.isEmpty()) {
         waitingSinceMs = -1L;
         waitingPosRot = false;
         waitingStanding = false;
         if (waitingKnockback) {
            waitingKnockback = false;
            closeOnTick = TickBlinkDebug.tick();
         }

         sendWireInTurn();
         if (landingOwed) {
            primeLanding("behind the accept the wait held");
         }
      }
   }

   private static void dropWait() {
      waitingSinceMs = -1L;
      waitingPosRot = false;
      waitingStanding = false;
      waitingKnockback = false;
      landingOwed = false;
      acceptPosRotNext = false;
      ON_THE_WIRE.clear();
   }

   private static boolean passesAWait(Packet<?> packet) {
      return packet instanceof ServerboundKeepAlivePacket
         || packet instanceof ServerboundContainerClickPacket
         || packet instanceof ServerboundContainerClosePacket
         || packet instanceof ServerboundContainerButtonClickPacket
         || packet instanceof ServerboundContainerSlotStateChangedPacket
         || packet instanceof ServerboundSetCarriedItemPacket
         || packet instanceof ServerboundChunkBatchReceivedPacket
         || packet instanceof ServerboundCustomPayloadPacket
         || packet instanceof ServerboundClientInformationPacket
         || packet instanceof ServerboundChatPacket
         || packet instanceof ServerboundChatCommandPacket
         || packet instanceof ServerboundChatCommandSignedPacket
         || packet instanceof ServerboundChatAckPacket
         || packet instanceof ServerboundChatSessionUpdatePacket
         || packet instanceof ServerboundCommandSuggestionPacket
         || packet instanceof ServerboundSeenAdvancementsPacket
         || packet instanceof ServerboundResourcePackPacket;
   }

   public static boolean answersWaiting() {
      return waitingSinceMs >= 0L;
   }

   public static boolean waitsStanding() {
      return waitingSinceMs >= 0L && waitingStanding;
   }

   public static void setAnswersWait(boolean on) {
      answersWait = on;
      if (!on) {
         answerWaiting("the wait was switched off");
      }
   }

   public static void setStandingHold(boolean on) {
      standingHold = on;
      if (!on && waitingStanding) {
         answerWaiting("the standing hold was switched off");
      }
   }

   public static boolean standingHold() {
      return standingHold;
   }

   public static void setLandingPos(boolean on) {
      landingPos = on;
      if (!on) {
         landingOwed = false;
      }
   }

   public static boolean landingPos() {
      return landingPos;
   }

   public static boolean landingOwed() {
      return landingOwed;
   }

   public static boolean holdUntilItsAck(Packet<?> packet, Runnable apply) {
      if (holdChanges && !applyingChange) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self == null) {
            return false;
         } else if (HELD.isEmpty() && DRAINING.isEmpty() && HELD_CHANGES.isEmpty()) {
            return false;
         } else {
            boolean answersNext = true;
            long[] blocks = NO_BLOCKS;
            boolean attributeChange = false;
            String what;
            if (packet instanceof ClientboundUpdateAttributesPacket attributes && attributes.getEntityId() == self.getId()) {
               if (heldAttributePackets == 0 && !Moving.anyAttribute(attributes)) {
                  return false;
               }

               attributeChange = true;
               what = TickBlinkDebug.on()
                  ? "attributes "
                     + (String)attributes.getValues()
                        .stream()
                        .map(
                           value -> value.attribute().getRegisteredName()
                              + "="
                              + TickBlinkDebug.num(value.base())
                              + value.modifiers().stream().map(modifier -> modifier.id().getPath() + ":" + TickBlinkDebug.num(modifier.amount())).toList()
                        )
                        .collect(Collectors.joining(","))
                  : "attributes";
            } else if (packet instanceof ClientboundUpdateMobEffectPacket effect && effect.getEntityId() == self.getId()) {
               if (!Moving.EFFECTS.contains(effect.getEffect())) {
                  return false;
               }

               what = "effect " + effect.getEffect().getRegisteredName();
            } else if (packet instanceof ClientboundRemoveMobEffectPacket removed && removed.entityId() == self.getId()) {
               if (!Moving.EFFECTS.contains(removed.effect())) {
                  return false;
               }

               what = "effect removed " + removed.effect().getRegisteredName();
            } else if (packet instanceof ClientboundPlayerAbilitiesPacket) {
               what = "abilities";
            } else if (packet instanceof ClientboundSetEntityDataPacket data && data.id() == self.getId()) {
               what = "own entity data";
               answersNext = false;
            } else if (packet instanceof ClientboundBlockUpdatePacket update) {
               long at = update.getPos().asLong();
               if (!waitsAt(at) && (answersOwnDig(at) || !inReach(self, update.getPos()) || !movesThePlayer(update.getPos(), update.getBlockState()))) {
                  return false;
               }

               what = "block "
                  + update.getBlockState().getBlock().getName().getString()
                  + " at "
                  + TickBlinkDebug.vec(update.getPos().getX(), update.getPos().getY(), update.getPos().getZ());
               answersNext = false;
               blocks = new long[]{at};
            } else {
               if (!(packet instanceof ClientboundSectionBlocksUpdatePacket section)) {
                  return false;
               }

               blocks = heldBlocks(self, section);
               if (blocks == null) {
                  return false;
               }

               what = "section of blocks";
               answersNext = false;
            }

            for (long at : blocks) {
               HELD_AT.addTo(at, 1);
            }

            if (attributeChange) {
               heldAttributePackets++;
            }

            HELD_CHANGES.addLast(new HeldChange(apply, ackSeq, System.currentTimeMillis(), what, answersNext, blocks, attributeChange));
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line(
                  "change", what + " held until the ack ahead of it is answered — acks withheld " + heldPongs() + ", changes waiting " + HELD_CHANGES.size()
               );
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static boolean movesThePlayer(BlockPos pos, BlockState after) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return false;
      } else {
         BlockState before = level.getBlockState(pos);
         if (before == after) {
            return false;
         } else if (before.getFluidState() == after.getFluidState()
            && !Shapes.joinIsNotEmpty(before.getCollisionShape(level, pos), after.getCollisionShape(level, pos), BooleanOp.NOT_SAME)) {
            Block was = before.getBlock();
            Block now = after.getBlock();
            return was == now
               ? false
               : was.getFriction() != now.getFriction()
                  || was.getSpeedFactor() != now.getSpeedFactor()
                  || was.getJumpFactor() != now.getJumpFactor()
                  || before.is(BlockTags.CLIMBABLE) != after.is(BlockTags.CLIMBABLE)
                  || sticks(was) != sticks(now);
         } else {
            return true;
         }
      }
   }

   private static boolean sticks(Block block) {
      return block instanceof WebBlock || block instanceof SweetBerryBushBlock || block instanceof PowderSnowBlock;
   }

   private static long[] heldBlocks(LocalPlayer self, ClientboundSectionBlocksUpdatePacket section) {
      boolean[] hold = new boolean[]{false};
      section.runUpdates((pos, state) -> {
         long at = pos.asLong();
         hold[0] |= !hold[0] && (waitsAt(at) || !answersOwnDig(at) && inReach(self, pos) && movesThePlayer(pos, state));
      });
      if (!hold[0]) {
         return null;
      } else {
         LongArrayList touched = new LongArrayList();
         section.runUpdates((pos, state) -> touched.add(pos.asLong()));
         return touched.toLongArray();
      }
   }

   private static boolean answersOwnDig(long at) {
      if (!narrowHold) {
         return false;
      } else {
         long dugAt = OWN_DIGS.getOrDefault(at, Long.MIN_VALUE);
         return dugAt != Long.MIN_VALUE && System.currentTimeMillis() - dugAt < 1000L;
      }
   }

   private static void noteOwnDig(BlockPos pos) {
      long now = System.currentTimeMillis();
      if (OWN_DIGS.size() >= 64) {
         OWN_DIGS.long2LongEntrySet().removeIf(entry -> now - entry.getLongValue() >= 1000L);
      }

      OWN_DIGS.put(pos.asLong(), now);
   }

   private static boolean inReach(LocalPlayer self, BlockPos pos) {
      return Math.abs(pos.getX() + 0.5 - self.getX()) < 32.0
         && Math.abs(pos.getY() + 0.5 - self.getY()) < 32.0
         && Math.abs(pos.getZ() + 0.5 - self.getZ()) < 32.0;
   }

   public static ClientboundSetEntityDataPacket lateOwnData(ClientboundSetEntityDataPacket packet) {
      List<DataValue<?>> kept = new ArrayList(packet.packedItems().size());

      for (DataValue<?> value : packet.packedItems()) {
         if (value.serializer() != EntityDataSerializers.POSE) {
            kept.add(value);
         }
      }

      return kept.size() == packet.packedItems().size() ? packet : new ClientboundSetEntityDataPacket(packet.id(), kept);
   }

   public static boolean holdUntilItsAck(Packet<ClientGamePacketListener> packet, ClientGamePacketListener listener) {
      return holdUntilItsAck(packet, (Runnable)(() -> packet.handle(listener)));
   }

   public static boolean holdOwnDataUntilItsAck(ClientboundSetEntityDataPacket packet, ClientGamePacketListener listener) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (holdChanges && !applyingChange && self != null && packet.id() == self.getId() && (!HELD.isEmpty() || !DRAINING.isEmpty() || !HELD_CHANGES.isEmpty())) {
         List<DataValue<?>> moving = new ArrayList(packet.packedItems().size());
         List<DataValue<?>> rest = new ArrayList(packet.packedItems().size());

         for (DataValue<?> value : packet.packedItems()) {
            (Moving.data(value.id()) ? moving : rest).add(value);
         }

         if (moving.isEmpty()) {
            return false;
         } else {
            ClientboundSetEntityDataPacket held = rest.isEmpty() ? packet : new ClientboundSetEntityDataPacket(packet.id(), moving);
            if (!holdUntilItsAck(held, () -> listener.handleSetEntityData(lateOwnData(held)))) {
               return false;
            } else {
               if (!rest.isEmpty()) {
                  listener.handleSetEntityData(new ClientboundSetEntityDataPacket(packet.id(), rest));
               }

               return true;
            }
         }
      } else {
         return false;
      }
   }

   private static int releaseChanges(long seq) {
      int answering = 0;

      while (!HELD_CHANGES.isEmpty() && ((HeldChange)HELD_CHANGES.peekFirst()).afterSeq() <= seq) {
         HeldChange change = (HeldChange)HELD_CHANGES.removeFirst();

         for (long at : change.blocks()) {
            if (HELD_AT.addTo(at, -1) <= 1) {
               HELD_AT.remove(at);
            }
         }

         if (change.attributes()) {
            heldAttributePackets--;
         }

         boolean was = applyingChange;
         applyingChange = true;

         try {
            change.apply().run();
         } catch (Throwable var12) {
            Logger.error("tickblink: a held change failed to apply, what=" + change.what() + " error=" + var12);
         } finally {
            applyingChange = was;
         }

         if (change.answersNext()) {
            answering++;
         }

         if (TickBlinkDebug.on()) {
            TickBlinkDebug.line(
               "change", change.what() + " applied behind its ack, " + (System.currentTimeMillis() - change.arrivedMs()) + "ms after it arrived"
            );
         }
      }

      return answering;
   }

   private static void answerInTurn(HeldPong pong) {
      sendNow(pong.packet());
      if (releaseChanges(pong.seq()) != 0) {
         HeldPong next = DRAINING.isEmpty() ? (HeldPong)HELD.pollFirst() : (HeldPong)DRAINING.pollFirst();
         if (next != null) {
            answerInTurn(next);
         }
      }
   }

   private static void staleChanges() {
      if (!HELD_CHANGES.isEmpty() && System.currentTimeMillis() - ((HeldChange)HELD_CHANGES.peekFirst()).arrivedMs() >= 2500L) {
         Logger.warn("tickblink: " + HELD_CHANGES.size() + " held change(s) waited past 2500 ms for their ack, applying them now, acks withheld=" + heldPongs());
         releaseChanges(Long.MAX_VALUE);
      }
   }

   public static void setHoldChanges(boolean on) {
      holdChanges = on;
   }

   public static void setNarrowHold(boolean on) {
      narrowHold = on;
   }

   private static boolean waitsAt(long at) {
      return narrowHold ? HELD_AT.containsKey(at) : !HELD_AT.isEmpty();
   }

   public static boolean watchesBlocks() {
      return TickBlinkDebug.on() && !applyingChange && (!HELD.isEmpty() || !DRAINING.isEmpty());
   }

   public static void blocksChanged(ClientboundSectionBlocksUpdatePacket section) {
      section.runUpdates(TickBlink::blockChanged);
   }

   public static void blockChanged(BlockPos pos, BlockState state) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         double dx = pos.getX() + 0.5 - self.getX();
         double dy = pos.getY() + 0.5 - self.getY();
         double dz = pos.getZ() + 0.5 - self.getZ();
         double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
         if (!(distance > 8.0)) {
            BlockState before = minecraft.level.getBlockState(pos);
            boolean solidBefore = !before.getCollisionShape(minecraft.level, pos).isEmpty();
            boolean solidAfter = !state.getCollisionShape(minecraft.level, pos).isEmpty();
            if (solidBefore != solidAfter) {
               TickBlinkDebug.line(
                  "world",
                  "block at "
                     + TickBlinkDebug.vec(pos.getX(), pos.getY(), pos.getZ())
                     + " "
                     + before.getBlock().getName().getString()
                     + " -> "
                     + state.getBlock().getName().getString()
                     + (solidAfter ? " (a collision appears)" : " (a collision goes)")
                     + ", "
                     + TickBlinkDebug.num(distance)
                     + " blocks from the player, "
                     + heldPongs()
                     + " ack(s) withheld, charge="
                     + charge
               );
            }
         }
      }
   }

   public static int heldChanges() {
      return HELD_CHANGES.size();
   }

   static void onWire(Packet<?> packet) {
      if (packet instanceof ServerboundPlayerLoadedPacket) {
         clientLoaded = true;
      }

      if (packet instanceof ServerboundMovePlayerPacket) {
         wireTickSincePong = true;
         wireMovedSinceEnd = true;
         if (movesSinceAccept >= 0) {
            movesSinceAccept++;
         }
      } else if (packet instanceof ServerboundAcceptTeleportationPacket) {
         movesSinceAccept = 0;
         chargeAtAccept = charge;
         lastAcceptTick = TickBlinkDebug.tick();
      } else if (packet instanceof ServerboundClientTickEndPacket) {
         if (!wireMovedSinceEnd) {
            wireTickSincePong = true;
         }

         wireMovedSinceEnd = false;
         wireActedSinceEnd = false;
      } else if (isPlayerAction(packet)) {
         wireActedSinceEnd = true;
         if (packet instanceof ServerboundPlayerActionPacket action
            && (
               action.getAction() == Action.START_DESTROY_BLOCK
                  || action.getAction() == Action.STOP_DESTROY_BLOCK
                  || action.getAction() == Action.ABORT_DESTROY_BLOCK
            )) {
            noteOwnDig(action.getPos());
         }
      } else if (packet instanceof ServerboundPongPacket pong) {
         Long born = (Long)PONG_BORN.remove(pong);
         if (wireTickSincePong && born != null) {
            floorRead(System.currentTimeMillis() - born);
         }

         wireTickSincePong = false;
      }
   }

   private static void floorRead(long ageMs) {
      if (charge > 0 && !fundingOnly && !replaying && ageMs < 1000L) {
         int funded = (int)Math.max(0L, (ageMs + 120L) / 50L);
         if (charge <= funded) {
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line("pong", "timer floor read from a " + ageMs + "ms-old ack after a tick — funds " + funded + ", keeping charge=" + charge);
            }
         } else {
            int lost = charge - funded;
            charge = funded;
            if (charge == 0) {
               movesSinceBank = 0;
               bankBuiltAt = -1L;
            }

            lastSyncReason = "the server's timer funds only " + funded + " tick(s)";
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line(
                  "sync",
                  "timer floor read from a "
                     + ageMs
                     + "ms-old ack after a tick — "
                     + funded
                     + " tick(s) funded, "
                     + lost
                     + " dropped; still ticks bank them again"
               );
            }

            announceDrain(
               lost,
               "the server's timer only funds "
                  + funded
                  + " tick(s) after a recent hit or teleport, stand still to refill age="
                  + ageMs
                  + "ms held="
                  + HELD.size()
                  + " draining="
                  + DRAINING.size()
                  + " waiting="
                  + (waitingSinceMs >= 0L)
                  + " foreign="
                  + foreign
                  + " by="
                  + sender()
            );
         }
      }
   }

   private static String sender() {
      StringBuilder out = new StringBuilder();
      int kept = 0;

      for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
         String owner = frame.getClassName();
         String method = frame.getMethodName();
         if ((owner.startsWith("com.notmeower.") || owner.startsWith("net.minecraft."))
            && !owner.endsWith(".EventBus")
            && !owner.endsWith(".Connection")
            && !method.equals("sender")
            && !method.equals("floorRead")
            && !method.equals("onWire")
            && !method.endsWith("onPacketSent")
            && !method.contains("$ashfall$")) {
            if (kept > 0) {
               out.append('<');
            }

            out.append(owner.substring(owner.lastIndexOf(46) + 1)).append('.').append(method);
            if (++kept == 8) {
               break;
            }
         }
      }

      return kept == 0 ? Thread.currentThread().getName() : out.toString();
   }

   public static void setAnswerAhead(boolean on) {
      answerAhead = on;
   }

   private static void traceTick() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         Vec3 at = self.position();
         Vec3 velocity = self.getDeltaMovement();
         double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
         Input keys = self.input.keyPresses;
         String held = (keys.forward() ? "W" : "")
            + (keys.left() ? "A" : "")
            + (keys.backward() ? "S" : "")
            + (keys.right() ? "D" : "")
            + (keys.jump() ? "+jump" : "")
            + (keys.shift() ? "+sneak" : "")
            + (keys.sprint() ? "+sprint" : "");
         TickBlinkDebug.line(
            "tick",
            "t="
               + TickBlinkDebug.tick()
               + " charge="
               + charge
               + "/"
               + maxCharge
               + " armed="
               + enabled
               + " carried="
               + movesSinceBank
               + " pos="
               + TickBlinkDebug.vec(at.x, at.y, at.z)
               + " spd="
               + TickBlinkDebug.num(speed)
               + " vy="
               + TickBlinkDebug.num(velocity.y)
               + " ground="
               + (self.onGround() ? 1 : 0)
               + " hcol="
               + (self.horizontalCollision ? 1 : 0)
               + " keys="
               + (held.isEmpty() ? "-" : held)
               + " sprint="
               + (self.isSprinting() ? 1 : 0)
               + " yaw="
               + TickBlinkDebug.num(self.getYRot())
         );
         if (watch > 0) {
            int since = blinkTicks > 0 ? (int)(TickBlinkDebug.tick() - blinkAt) : 0;
            Vec3 step = at.subtract(lastWatchPos);
            TickBlinkDebug.line(
               "watch",
               "t+"
                  + since
                  + " pos="
                  + TickBlinkDebug.vec(at.x, at.y, at.z)
                  + " d="
                  + TickBlinkDebug.num(Math.sqrt(step.x * step.x + step.z * step.z))
                  + " spd="
                  + TickBlinkDebug.num(speed)
                  + " ground="
                  + (self.onGround() ? 1 : 0)
                  + " hcol="
                  + (self.horizontalCollision ? 1 : 0)
            );
            lastWatchPos = at;
            watch--;
            if (watch == 0) {
               double total = at.subtract(blinkFrom).horizontalDistance();
               TickBlinkDebug.line(
                  "SUMMARY",
                  "spent="
                     + blinkTicks
                     + " carried="
                     + watchCarried
                     + " travelled="
                     + TickBlinkDebug.num(total)
                     + " coast="
                     + TickBlinkDebug.num(Math.max(0.0, total - blinkDistance))
                     + " setbacks="
                     + watchSetbacks
                     + (
                        watchSetbacks == 0
                           ? " — clean"
                           : " worst="
                              + TickBlinkDebug.num(watchWorstSetback)
                              + " along="
                              + TickBlinkDebug.num(watchWorstAlong)
                              + (watchWorstAlong < 0.0 ? " (BACKWARDS)" : " (forwards)")
                     )
                     + (watchElsewhere > 0 ? ", " + watchElsewhere + " teleport(s) off its path" : "")
               );
               TickBlinkDebug.flush();
            }
         }
      }
   }

   public static void beginForeign() {
      foreign++;
   }

   public static void endForeign() {
      foreign = Math.max(0, foreign - 1);
   }

   public static int spendable() {
      return Math.max(0, charge);
   }

   public static int withdraw(int wanted) {
      if (wanted <= 0 || charge <= 0) {
         return 0;
      } else if (npc && npcHolding()) {
         return 0;
      } else {
         int funded = Math.min(wanted, charge);
         charge -= funded;
         withdrawn += funded;
         if (TickBlinkDebug.on()) {
            TickBlinkDebug.line(
               "bank", "withdrew " + funded + " of " + wanted + " banked tick(s) to fund foreign delimiters — charge=" + charge + "/" + maxCharge
            );
         }

         return funded;
      }
   }

   public static int knockbacks() {
      return knockbacks;
   }

   public static void setNpc(boolean on) {
      if (npc != on) {
         if (npc && npcHolding()) {
            if (Minecraft.getInstance().isSameThread()) {
               blinkNpc();
            }

            if (npcHolding()) {
               return;
            }
         }

         npc = on;
      }
   }

   public static boolean npcMode() {
      return npc;
   }

   public static int npcHeld() {
      return NPC_TICKS.size();
   }

   public static boolean npcHolding() {
      return !NPC_TICKS.isEmpty() || npcMove != null || !NPC_PENDING.isEmpty();
   }

   public static boolean npcCarryingAction() {
      if (!NPC_PENDING.isEmpty()) {
         return true;
      } else {
         for (NpcTick held : NPC_TICKS) {
            if (!held.actions().isEmpty()) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean npcHolds(Packet<?> packet) {
      return packet instanceof ServerboundUseItemOnPacket
         || packet instanceof ServerboundUseItemPacket
         || packet instanceof ServerboundInteractPacket
         || packet instanceof ServerboundAttackPacket
         || packet instanceof ServerboundSwingPacket
         || packet instanceof ServerboundPlayerActionPacket
         || packet instanceof ServerboundPlayerCommandPacket
         || packet instanceof ServerboundPlayerInputPacket
         || packet instanceof ServerboundSetCarriedItemPacket
         || packet instanceof ServerboundPickItemFromBlockPacket
         || packet instanceof ServerboundPickItemFromEntityPacket;
   }

   private static boolean npcDecide(Packet<?> packet) {
      if (packet instanceof ServerboundPongPacket) {
         return queueBehind(packet);
      } else if (npcAcceptPosRot && packet instanceof PosRot) {
         npcAcceptPosRot = false;
         return false;
      } else if (wireMovedSinceEnd) {
         return false;
      } else if (packet instanceof ServerboundMovePlayerPacket) {
         npcMove = packet;
         sentMoveThisTick = true;
         return true;
      } else if (packet instanceof ServerboundClientTickEndPacket) {
         if (npcMove == null) {
            suppressPositionReminder();
            return false;
         } else {
            NPC_TICKS.add(new NpcTick(NPC_PENDING.isEmpty() ? List.of() : List.copyOf(NPC_PENDING), npcMove));
            NPC_PENDING.clear();
            npcMove = null;
            sentMoveThisTick = false;
            charge++;
            bankBuiltAt = TickBlinkDebug.tick();
            movesSinceBank = 0;
            suppressPositionReminder();
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line(
                  "bank",
                  "walk held — ticks="
                     + NPC_TICKS.size()
                     + " pos="
                     + TickBlinkDebug.vec(Minecraft.getInstance().player.getX(), Minecraft.getInstance().player.getY(), Minecraft.getInstance().player.getZ())
               );
            }

            return true;
         }
      } else if (npcHolds(packet)) {
         NPC_PENDING.add(packet);
         return true;
      } else {
         return false;
      }
   }

   public static int blinkNpc() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientPacketListener connection = minecraft.getConnection();
      if (player == null || connection == null) {
         return 0;
      } else if (!minecraft.isSameThread()) {
         Logger.error("tick blink npc release refused: called off the client thread from " + Thread.currentThread().getName());
         return 0;
      } else if (replaying || flushing) {
         return 0;
      } else if (!npcHolding()) {
         flushHeld();
         return 0;
      } else {
         long waiting = cooldownLeft();
         if (waiting > 0L) {
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line("blink", "REFUSED — cooldown, " + waiting + "ms left");
            }

            return 0;
         } else if (Blink.active()) {
            Logger.warn("tick blink npc not released: the packet Blink is holding the outbound stream");
            return 0;
         } else {
            answerWaiting("an npc blink");
            int ticks = NPC_TICKS.size();
            TickBlink.Budget plan = budget(ticks, true);
            if (plan.creditTicks() < ticks) {
               Logger.warn("tick blink npc walk past the timer's credit, walked=" + ticks + " allowed=" + plan.creditTicks() + " cleanest=20");
            }

            List<HeldPong> queued = new ArrayList(DRAINING.size() + HELD.size());
            queued.addAll(DRAINING);
            queued.addAll(HELD);
            if (!queued.isEmpty()) {
               lastFlushMs = System.currentTimeMillis();
            }

            quietTicks = 0;
            DRAINING.clear();
            HELD.clear();
            List<int[]> schedule = new ArrayList(queued.size());
            if (pongPacing == TickBlink.PongPacing.DRAIN) {
               DRAINING.addAll(queued);
            } else {
               for (int index = 0; index < queued.size(); index++) {
                  schedule.add(new int[]{index, ((HeldPong)queued.get(index)).chargeIndex()});
               }
            }

            List<Event> stream = BlinkStream.build(ticks, schedule, pongPacing);
            Vec3 startedAt = npcFirstPosition(player);
            Vec3 endedAt = player.position();
            long startedMs = System.currentTimeMillis();
            int sent = 0;
            int actions = 0;
            flushing = true;

            try {
               for (Event event : stream) {
                  switch (event) {
                     case Flying flying:
                        NpcTick held = (NpcTick)NPC_TICKS.get(flying.tick());

                        for (Packet<?> action : held.actions()) {
                           sendRaw(action);
                           actions++;
                        }

                        if (flying.tick() == ticks - 1) {
                           actions += sendPending();
                        }

                        sendRaw(held.move());
                        break;
                     case TickEnd ignored:
                        connection.send(new ServerboundClientTickEndPacket());
                        sent++;
                        if (charge > 0) {
                           charge--;
                        }
                        break;
                     case Pong pong:
                        HeldPong held = (HeldPong)queued.get(pong.id());
                        sendRaw(held.packet());
                        releaseChanges(held.seq());
                        break;
                     default:
                        throw new MatchException(null, null);
                  }
               }

               if (ticks == 0) {
                  actions += sendPending();
               }

               if (npcMove != null) {
                  sendRaw(npcMove);
                  sentMoveThisTick = true;
               }
            } catch (Throwable var27) {
               Logger.error("tick blink npc release aborted: " + var27);
            } finally {
               flushing = false;
               NPC_TICKS.clear();
               NPC_PENDING.clear();
               npcMove = null;
               npcKnockback = false;
               npcHoldTicks = 0;
            }

            charge = 0;
            lastBlinkAtMs = System.currentTimeMillis();
            withdrawn = 0;
            sayUsed(sent, 0);
            rebaselineTravel = true;
            double horizontal = Math.hypot(endedAt.x - startedAt.x, endedAt.z - startedAt.z);
            blinkAt = TickBlinkDebug.tick();
            blinkTicks = sent;
            blinkFrom = startedAt;
            blinkTo = endedAt;
            lastWatchPos = endedAt;
            watchSetbacks = 0;
            watchElsewhere = 0;
            watchWorstSetback = 0.0;
            watchWorstAlong = 0.0;
            watchCarried = 0;
            blinkDistance = horizontal;
            blinkHeading = horizontal < 1.0E-6 ? Vec3.ZERO : new Vec3((endedAt.x - startedAt.x) / horizontal, 0.0, (endedAt.z - startedAt.z) / horizontal);
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line(
                  "SUMMARY",
                  "NPC END walked="
                     + sent
                     + " actions="
                     + actions
                     + " packets="
                     + (sent * 2 + actions + (pongPacing == TickBlink.PongPacing.DRAIN ? 0 : queued.size()))
                     + " in one tick (acks "
                     + queued.size()
                     + " "
                     + pongPacing
                     + ") credit="
                     + plan.creditTicks()
                     + "t"
                     + (plan.creditTicks() < sent ? " — SHORT, expect a correction" : "")
                     + " moved="
                     + TickBlinkDebug.num(horizontal)
                     + " from="
                     + TickBlinkDebug.vec(startedAt.x, startedAt.y, startedAt.z)
                     + " to="
                     + TickBlinkDebug.vec(endedAt.x, endedAt.y, endedAt.z)
                     + " elapsed="
                     + (System.currentTimeMillis() - startedMs)
                     + "ms"
               );
               watch = 25;
               TickBlinkDebug.flush();
            }

            return sent;
         }
      }
   }

   private static void npcBackstops() {
      if (!npc || !npcHolding()) {
         npcKnockback = false;
         npcHoldTicks = 0;
      } else if (npcKnockback) {
         npcKnockback = false;
         if (blinkMessages) {
            Chat.send("Blink let go, you were hit.");
         }

         blinkNpc();
      } else {
         if (++npcHoldTicks >= 60) {
            Logger.info("tick blink npc released at its ceiling, held=" + npcHoldTicks + "t walk=" + NPC_TICKS.size() + "t");
            blinkNpc();
         }
      }
   }

   private static int sendPending() {
      if (NPC_PENDING.isEmpty()) {
         return 0;
      } else {
         int sent = NPC_PENDING.size();

         for (Packet<?> action : NPC_PENDING) {
            sendRaw(action);
         }

         NPC_PENDING.clear();
         return sent;
      }
   }

   private static Vec3 npcFirstPosition(LocalPlayer player) {
      for (NpcTick held : NPC_TICKS) {
         if (held.move() instanceof ServerboundMovePlayerPacket move && move.hasPosition()) {
            return new Vec3(move.getX(player.getX()), move.getY(player.getY()), move.getZ(player.getZ()));
         }
      }

      return player.position();
   }

   private static void npcDrop(String why) {
      int held = NPC_TICKS.size();
      int lost = NPC_PENDING.size();

      for (NpcTick tick : NPC_TICKS) {
         lost += tick.actions().size();
      }

      NPC_TICKS.clear();
      NPC_PENDING.clear();
      npcMove = null;
      npcKnockback = false;
      npcHoldTicks = 0;
      npcAcceptPosRot = false;
      charge = 0;
      flushHeld();
      if (held > 0) {
         npcDropAtMs = System.currentTimeMillis();
         npcDrops++;
         Logger.info("tick blink npc walk dropped, ticks=" + held + " actions=" + lost + " why=" + why);
         if (blinkMessages) {
            Chat.send("Blink let go of your walk: " + why + ".");
         }
      }
   }

   public static long npcDroppedAgoMs() {
      return npcDropAtMs == 0L ? Long.MAX_VALUE : System.currentTimeMillis() - npcDropAtMs;
   }

   public static int npcDrops() {
      return npcDrops;
   }

   public static boolean onSend(Packet<?> packet) {
      if (packet instanceof Pos || packet instanceof PosRot) {
         lastPositionMs = System.currentTimeMillis();
      }

      if (packet instanceof PosRot && acceptPosRotNext) {
         acceptPosRotNext = false;
      } else if (packet instanceof Pos || packet instanceof PosRot) {
         landingOwed = false;
      }

      if (packet instanceof ServerboundPongPacket pong) {
         if (PONG_BORN.size() > 256) {
            PONG_BORN.clear();
         }

         PONG_BORN.putIfAbsent(pong, System.currentTimeMillis());
      }

      if (replaying && packet instanceof ServerboundMovePlayerPacket) {
         emittedMovement = true;
      }

      if (waitingSinceMs >= 0L && !flushing && !(packet instanceof ServerboundPongPacket) && Minecraft.getInstance().isSameThread()) {
         if (packet instanceof ServerboundClientTickEndPacket) {
            if (foreign == 0) {
               suppressPositionReminder();
            }

            sentMoveThisTick = false;
            quietTicks = 0;
            if (TickBlinkDebug.on()) {
               long now = System.currentTimeMillis();
               TickBlinkDebug.line(
                  "pass",
                  "delimiter through — idle while the acks wait "
                     + (now - waitingSinceMs)
                     + "ms for the oldest, which "
                     + nextAckAge(now)
                     + (waitingStanding ? ", standing" : "")
               );
            }

            return false;
         }

         if (!(packet instanceof ServerboundAcceptTeleportationPacket) && (!waitingPosRot || !(packet instanceof PosRot)) && !passesAWait(packet)) {
            answerWaiting("a " + packet.getClass().getSimpleName() + " was sent");
         }
      }

      return decide(packet);
   }

   private static boolean decide(Packet<?> packet) {
      if (foreign > 0 || flushing || Minecraft.getInstance().player == null) {
         return false;
      } else if (packet instanceof ServerboundAcceptTeleportationPacket) {
         boolean moved = movedOffLastSent(Minecraft.getInstance().player);
         acceptPosRotNext = true;
         if (answerAhead && (!HELD.isEmpty() || !DRAINING.isEmpty())) {
            if (waitForOldest("teleport accept waits at the wire", true)) {
               waitingPosRot = true;
            } else {
               int answered = answerOwed();
               if (TickBlinkDebug.on()) {
                  TickBlinkDebug.line("sync", "teleport accept follows the " + answered + " withheld ack(s) the server sent before it, answered at once");
               }
            }
         }

         if (moved && landingIsOurs()) {
            landingOwed = true;
         }

         if (landingOwed && !waitsStanding()) {
            primeLanding("for the next tick");
         }

         if (TickBlinkDebug.on()) {
            TickBlinkDebug.line(
               "sync",
               (
                     teleportWasResync
                        ? "teleport accepted at zero distance — a resync"
                        : (fundingOnly ? "teleport accepted — funding mode" : "teleport accepted — moved")
                  )
                  + ", keeping charge="
                  + charge
            );
         }

         if (npc) {
            if (npcHolding()) {
               npcDrop("the server moved you");
            }

            npcAcceptPosRot = true;
         }

         return false;
      } else if (enabled && serverIsListening()) {
         if (packet instanceof ServerboundPongPacket && closeOnTick >= 0L) {
            boolean closes = closeOnTick == TickBlinkDebug.tick() && HELD.isEmpty() && DRAINING.isEmpty() && !wireTickSincePong;
            closeOnTick = -1L;
            if (closes) {
               if (TickBlinkDebug.on()) {
                  TickBlinkDebug.line("pong", "the knockback's closing ack answered behind the rest");
               }

               return false;
            }
         }

         if (holdPongs && !fundingOnly && charge > 0 && packet instanceof ServerboundPongPacket) {
            long now = System.currentTimeMillis();
            HELD.addLast(new HeldPong(packet, charge, now, ++ackSeq));
            long window = holdMs();
            long pushedOutMs = -1L;
            long agedOutMs = -1L;
            if (waitingSinceMs >= 0L && (HELD.size() > 48 || now - ((HeldPong)HELD.peekFirst()).heldMs() >= window)) {
               answerWaiting("the queue reached its cap");
            }

            while (!HELD.isEmpty() && (HELD.size() > 48 || now - ((HeldPong)HELD.peekFirst()).heldMs() >= window)) {
               HeldPong oldest = (HeldPong)HELD.removeFirst();
               if (pushedOutMs < 0L && now - oldest.heldMs() < window) {
                  pushedOutMs = now - oldest.heldMs();
               } else if (agedOutMs < 0L) {
                  agedOutMs = now - oldest.heldMs();
               }

               if (DRAINING.isEmpty()) {
                  if (now - oldest.heldMs() >= window) {
                     lastAnsweredAgeMs = now - oldest.heldMs();
                  }

                  lastAnsweredMs = now;
                  answerInTurn(oldest);
               } else {
                  DRAINING.addLast(oldest);
               }
            }

            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line(
                  "pong",
                  "ack held — queue="
                     + HELD.size()
                     + " spanning "
                     + (HELD.isEmpty() ? 0L : now - ((HeldPong)HELD.peekFirst()).heldMs())
                     + "ms of "
                     + window
                     + "ms, charge="
                     + charge
                     + (agedOutMs >= 0L ? " — answered one " + agedOutMs + "ms old" : "")
                     + (pushedOutMs >= 0L ? " — past the 48-ack cap, answered one " + pushedOutMs + "ms old" : "")
               );
            }

            return true;
         } else if (npc && !fundingOnly) {
            return npcDecide(packet);
         } else if (flushBeforeInteractions && !fundingOnly && isInteraction(packet)) {
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line("sync", "interaction (" + packet.getClass().getSimpleName() + ") — paying the debt, charge=" + charge);
            }

            forcedSync("an interaction (" + packet.getClass().getSimpleName() + ")");
            return false;
         } else if (packet instanceof ServerboundPongPacket && queueBehind(packet)) {
            return true;
         } else {
            int cap = maxCharge;
            if (charge >= cap) {
               if (packet instanceof ServerboundClientTickEndPacket) {
                  long nowx = System.currentTimeMillis();
                  if (!sentMoveThisTick && !wireMovedSinceEnd && !wireActedSinceEnd && quietAfterFlush(nowx)) {
                     suppressPositionReminder();
                     quietTicks++;
                     if (TickBlinkDebug.on()) {
                        TickBlinkDebug.line(
                           "bank",
                           "delimiter held at the cap — the queue went out "
                              + (nowx - lastFlushMs)
                              + "ms ago and the next ack to leave "
                              + nextAckAge(nowx)
                              + ", quiet tick "
                              + quietTicks
                        );
                     }

                     return true;
                  }

                  if (quietTicks > 0 && !sentMoveThisTick && !wireMovedSinceEnd) {
                     primeForcedPosition();
                  }

                  if (TickBlinkDebug.on()) {
                     TickBlinkDebug.line(
                        "pass", "delimiter through — bank is full at " + charge + (quietTicks > 0 ? ", after " + quietTicks + " quiet tick(s)" : "")
                     );
                  }

                  quietTicks = 0;
               }

               return false;
            } else if (packet instanceof ServerboundClientTickEndPacket) {
               if (!sentMoveThisTick && !wireMovedSinceEnd) {
                  suppressPositionReminder();
                  charge++;
                  movesSinceBank = 0;
                  bankBuiltAt = TickBlinkDebug.tick();
                  if (charge >= cap && primeAtCap && !quietAfterFlush(System.currentTimeMillis() + 50L)) {
                     primeForcedPosition();
                  }

                  if (TickBlinkDebug.on()) {
                     LocalPlayer self = Minecraft.getInstance().player;
                     int reminder = self == null ? -1 : ((AccessorLocalPlayer)self).ashfall$positionReminder();
                     TickBlinkDebug.line("bank", "delimiter swallowed — charge=" + charge + "/" + cap + " reminder=" + reminder);
                  }

                  return true;
               } else {
                  boolean betweenTicks = !sentMoveThisTick;
                  sentMoveThisTick = false;
                  if (TickBlinkDebug.on()) {
                     TickBlinkDebug.line(
                        "pass",
                        betweenTicks
                           ? "delimiter through — closes a movement packet sent between ticks (a teleport's PosRot)"
                           : "delimiter through — this tick already sent movement"
                     );
                  }

                  return false;
               }
            } else {
               if (packet instanceof ServerboundMovePlayerPacket || packet instanceof ServerboundPlayerInputPacket) {
                  sentMoveThisTick = true;
                  if (packet instanceof ServerboundMovePlayerPacket && charge > 0) {
                     movesSinceBank++;
                  }
               }

               return false;
            }
         }
      } else {
         return packet instanceof ServerboundPongPacket && queueBehind(packet);
      }
   }

   private static boolean isInteraction(Packet<?> packet) {
      return packet instanceof ServerboundInteractPacket || packet instanceof ServerboundUseItemOnPacket || packet instanceof ServerboundUseItemPacket;
   }

   private static boolean queueBehind(Packet<?> packet) {
      if (!DRAINING.isEmpty() || !HELD.isEmpty() && enabled) {
         HeldPong pong = new HeldPong(packet, charge, System.currentTimeMillis(), ++ackSeq);
         if (HELD.isEmpty()) {
            DRAINING.addLast(pong);
         } else {
            HELD.addLast(pong);
         }

         return true;
      } else {
         return false;
      }
   }

   public static void onReceive(Packet<?> packet) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         if (packet instanceof ClientboundPlayerPositionPacket position) {
            teleportWasResync = teleportDistance(self, position) < 0.001;
            if (TickBlinkDebug.on() && position.id() != 0) {
               traceSetback(self, position);
            }
         }

         if (TickBlinkDebug.on()) {
            traceInbound(self, packet);
         }

         if (enabled) {
            ;
         }
      }
   }

   private static void traceInbound(LocalPlayer self, Packet<?> packet) {
      if (packet.type().flow() == PacketFlow.CLIENTBOUND) {
         synchronized (INBOUND) {
            long now = System.currentTimeMillis();
            boolean teleport = packet instanceof ClientboundPlayerPositionPacket position && position.id() != 0;
            if (inboundSinceMs >= 0L && (teleport || now - inboundSinceMs > 500L)) {
               StringBuilder counts = new StringBuilder();
               INBOUND.forEach((name, n) -> counts.append(counts.isEmpty() ? "" : ", ").append(name).append(" x").append(n));
               TickBlinkDebug.line(
                  "in",
                  (teleport ? "the " + (now - inboundSinceMs) + "ms up to the next teleport" : "the 500ms")
                     + " after teleport id="
                     + inboundTeleportId
                     + ": "
                     + (counts.isEmpty() ? "nothing" : counts)
                     + (INBOUND_NEAR.isEmpty() ? " — nothing near the player" : " — near the player: " + INBOUND_NEAR)
               );
               TickBlinkDebug.flush();
               clearInbound();
            }

            if (teleport) {
               inboundSinceMs = now;
               inboundTeleportId = ((ClientboundPlayerPositionPacket)packet).id();
            } else if (inboundSinceMs >= 0L) {
               if (packet instanceof ClientboundBundlePacket bundle) {
                  for (Packet<?> sub : bundle.subPackets()) {
                     countInbound(self, sub);
                  }
               } else {
                  countInbound(self, packet);
               }
            }
         }
      }
   }

   private static void countInbound(LocalPlayer self, Packet<?> packet) {
      String name = packet.getClass().getName();
      INBOUND.merge(name.substring(name.lastIndexOf(46) + 1), 1, Integer::sum);
      int x = self.getBlockX();
      int y = self.getBlockY();
      int z = self.getBlockZ();
      if (packet instanceof ClientboundLevelChunkWithLightPacket chunk) {
         int dx = chunk.getX() - (x >> 4);
         int dz = chunk.getZ() - (z >> 4);
         if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
            nearInbound("chunk " + dx + "," + dz + " from the player's");
         }
      } else if (packet instanceof ClientboundForgetLevelChunkPacket forget) {
         int dx = forget.pos().x() - (x >> 4);
         int dz = forget.pos().z() - (z >> 4);
         if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
            nearInbound("chunk unloaded " + dx + "," + dz + " from the player's");
         }
      } else if (packet instanceof ClientboundBlockUpdatePacket update) {
         int away = Math.max(Math.abs(update.getPos().getX() - x), Math.max(Math.abs(update.getPos().getY() - y), Math.abs(update.getPos().getZ() - z)));
         if (away <= 16) {
            nearInbound("block " + away + " away");
         }
      } else if (packet instanceof ClientboundSectionBlocksUpdatePacket section) {
         int[] nearest = new int[]{Integer.MAX_VALUE};
         section.runUpdates(
            (pos, state) -> nearest[0] = Math.min(nearest[0], Math.max(Math.abs(pos.getX() - x), Math.max(Math.abs(pos.getY() - y), Math.abs(pos.getZ() - z))))
         );
         if (nearest[0] <= 16) {
            nearInbound("section of blocks " + nearest[0] + " away");
         }
      }
   }

   private static void nearInbound(String what) {
      INBOUND_NEAR.append(INBOUND_NEAR.isEmpty() ? "" : "; ").append(what);
   }

   private static void clearInbound() {
      synchronized (INBOUND) {
         INBOUND.clear();
         INBOUND_NEAR.setLength(0);
         inboundSinceMs = -1L;
      }
   }

   private static double teleportDistance(LocalPlayer self, ClientboundPlayerPositionPacket position) {
      Vec3 target = position.change().position();
      Set<Relative> relatives = position.relatives();
      double dx = relatives.contains(Relative.X) ? target.x : target.x - self.getX();
      double dy = relatives.contains(Relative.Y) ? target.y : target.y - self.getY();
      double dz = relatives.contains(Relative.Z) ? target.z : target.z - self.getZ();
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   static boolean couldBeTheBurstDeclined(Vec3 from, Vec3 to, Vec3 landing) {
      double dx = to.x - from.x;
      double dz = to.z - from.z;
      double length = Math.sqrt(dx * dx + dz * dz);
      if (length > 1.0E-6) {
         double lx = landing.x - from.x;
         double lz = landing.z - from.z;
         double along = (lx * dx + lz * dz) / length;
         double beside = Math.abs(lx * dz - lz * dx) / length;
         if (along > length + 1.5 || beside > 2.0) {
            return false;
         }
      }

      return landing.y >= Math.min(from.y, to.y) - 1.5 && landing.y <= Math.max(from.y, to.y) + 1.5;
   }

   private static void traceSetback(LocalPlayer self, ClientboundPlayerPositionPacket position) {
      Vec3 to = position.change().position();
      Vec3 at = self.position();
      Vec3 offset = to.subtract(at);
      double distance = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
      long since = blinkAt < 0L ? -1L : TickBlinkDebug.tick() - blinkAt;
      double along = blinkHeading.lengthSqr() < 1.0E-9 ? 0.0 : offset.x * blinkHeading.x + offset.z * blinkHeading.z;
      boolean declined = watch > 0 && couldBeTheBurstDeclined(blinkFrom, blinkTo, to);
      String verdict = distance < 0.05
         ? "routine"
         : (
            watch <= 0
               ? "a teleport " + (since < 0L ? "with no blink before it" : since + "t after the blink") + ", past the watch, not blamed on a burst"
               : (
                  !declined
                     ? "off the burst's path (past its end, beside it, or above or below it) — an item, a warp, or a correction of what came after it, not the burst declined"
                     : (along < 0.0 ? "BACKWARDS — the server did not accept the whole burst" : "forwards — the server ran further than the client")
               )
         );
      if (watch > 0 && distance >= 0.05 && !declined) {
         watchElsewhere++;
      } else if (watch > 0) {
         watchSetbacks++;
         if (distance > watchWorstSetback) {
            watchWorstSetback = distance;
            watchWorstAlong = along;
         }
      }

      TickBlinkDebug.line(
         "SETBACK",
         "t+"
            + since
            + " since blink dist="
            + TickBlinkDebug.num(distance)
            + " along="
            + TickBlinkDebug.num(along)
            + " to="
            + TickBlinkDebug.vec(to.x, to.y, to.z)
            + " from="
            + TickBlinkDebug.vec(at.x, at.y, at.z)
            + " lastBlink="
            + blinkTicks
            + "t carried="
            + movesSinceBank
            + " id="
            + position.id()
            + " rel="
            + position.relatives()
            + " vel="
            + TickBlinkDebug.vec(position.change().deltaMovement().x, position.change().deltaMovement().y, position.change().deltaMovement().z)
            + " — "
            + verdict
      );
      TickBlinkDebug.flush();
   }

   public static int releaseForward() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return 0;
      } else if (npc && npcHolding()) {
         return blinkNpc();
      } else if (groundOnly && !self.onGround()) {
         if (TickBlinkDebug.on()) {
            TickBlinkDebug.line("blink", "REFUSED - airborne, and a replayed jump is what draws the vertical setback");
         }

         return 0;
      } else {
         Input held = self.input.keyPresses;
         boolean steering = held.forward() || held.backward() || held.left() || held.right();
         boolean jump = held.jump() && !groundOnly;
         Input input;
         if (useRealInput && steering) {
            input = new Input(held.forward(), held.backward(), held.left(), held.right(), jump, held.shift(), forceSprint && held.forward() || held.sprint());
         } else {
            input = new Input(true, false, false, false, false, false, forceSprint || self.isSprinting());
         }

         List<TickBlink.Move> moves = new ArrayList(charge);

         for (int i = 0; i < charge; i++) {
            moves.add(new TickBlink.Move(self.getYRot(), self.getXRot(), input));
         }

         return replay(moves);
      }
   }

   public static int release() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return 0;
      } else if (npc && npcHolding()) {
         return blinkNpc();
      } else if (fundingOnly) {
         return 0;
      } else if (charge <= 0) {
         flushHeld();
         stopDesync();
         return 0;
      } else {
         List<TickBlink.Move> moves = new ArrayList(charge);

         for (int i = 0; i < charge; i++) {
            moves.add(new TickBlink.Move(self.getYRot(), self.getXRot(), Input.EMPTY));
         }

         return replay(moves);
      }
   }

   public static void settle(String reason) {
      forcedSync(reason);
   }

   private static void forcedSync(String reason) {
      if (npc && npcHolding() && Minecraft.getInstance().isSameThread()) {
         Logger.info("tick blink npc walk sent to settle: " + reason);
         blinkNpc();
      } else if (P3Align.busy()) {
         TickBlinkDebug.line("sync", "deferred, an align is mid-solve: " + reason);
      } else {
         lastSyncReason = reason;
         int losing = charge;
         boolean wasAutoStop = autoStop;
         autoStop = false;
         payingDebt = true;

         try {
            release();
         } finally {
            payingDebt = false;
            autoStop = wasAutoStop;
         }

         announceDrain(losing, reason);
      }
   }

   private static void announceDrain(int lost, String reason) {
      if (lost > 0) {
         Logger.warn("tick blink drain: " + reason + " lost=" + lost);
      }
   }

   public static TickBlink.Budget budget(int wanted, boolean moving) {
      int bankTicks = charge;
      int credit = Math.min(charge, 22);
      double perTick = perTickTravel();
      int distance = maxBlocks <= 0.0 ? Integer.MAX_VALUE : (int)Math.floor(maxBlocks / perTick);
      long age = bankAge();
      boolean stale = moving && maxBankAge > 0 && age > maxBankAge;
      boolean timerBusy = moving && TimerModule.multiplier() > 1.0F;
      int allowed = Math.min(wanted, bankTicks);
      String bound = allowed < wanted ? "bank" : "none";
      if (creditClamp && credit < allowed) {
         allowed = credit;
         bound = "credit";
      }

      if (moving && distance < allowed) {
         allowed = distance;
         bound = "distance";
      }

      if (stale) {
         allowed = 0;
         bound = "age";
      }

      if (timerBusy) {
         allowed = 0;
         bound = "timer";
      }

      return new TickBlink.Budget(wanted, bankTicks, credit, Math.min(distance, 26), age, stale, Math.max(0, allowed), bound);
   }

   public static TickBlink.Budget budget() {
      return budget(charge, true);
   }

   public static TickBlink.Budget lastBudget() {
      return lastBudget;
   }

   private static boolean movesSteer(List<TickBlink.Move> moves) {
      for (TickBlink.Move move : moves) {
         Input input = move.input();
         if (input.forward() || input.backward() || input.left() || input.right() || input.jump()) {
            return true;
         }
      }

      return false;
   }

   public static void setBalance(TickBlink.Balance mode) {
      balance = mode == null ? TickBlink.Balance.OFF : mode;
   }

   public static TickBlink.Balance balance() {
      return balance;
   }

   public static void setMaxBlocks(double blocks) {
      maxBlocks = Math.max(0.0, blocks);
   }

   public static double maxBlocks() {
      return maxBlocks;
   }

   public static void setMaxBankAge(int ticks) {
      maxBankAge = Math.max(0, ticks);
   }

   public static int maxBankAge() {
      return maxBankAge;
   }

   public static void setCreditClamp(boolean on) {
      creditClamp = on;
   }

   public static int skippedDelimiters() {
      return skippedDelimiters;
   }

   public static void setGroundOnly(boolean on) {
      groundOnly = on;
   }

   public static boolean groundOnly() {
      return groundOnly;
   }

   public static TickBlink.PongPacing pongPacing() {
      return pongPacing;
   }

   public static void setStarvationMs(int ms) {
      starvationMs = Math.max(0, ms);
   }

   public static long positionSilenceMs() {
      return lastPositionMs == 0L ? 0L : System.currentTimeMillis() - lastPositionMs;
   }

   public static int replay(List<TickBlink.Move> moves) {
      boolean driven = false;
      if (!moves.isEmpty()) {
         float first = ((TickBlink.Move)moves.get(0)).yaw();
         float firstPitch = ((TickBlink.Move)moves.get(0)).pitch();

         for (TickBlink.Move move : moves) {
            if (move.yaw() != first || move.pitch() != firstPitch) {
               driven = true;
               break;
            }
         }
      }

      return replay(moves, driven);
   }

   public static int replay(List<TickBlink.Move> moves, boolean ownsRotation) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientPacketListener connection = minecraft.getConnection();
      if (player == null || connection == null) {
         return 0;
      } else if (!minecraft.isSameThread()) {
         Logger.error("tick blink replay refused: called off the client thread from " + Thread.currentThread().getName());
         return 0;
      } else if (moves.isEmpty() || charge <= 0) {
         flushHeld();
         return 0;
      } else if (replaying) {
         return 0;
      } else if (npc && npcHolding()) {
         Logger.warn("tick blink replay refused: an npc walk of " + NPC_TICKS.size() + " tick(s) is held; let go of the blink first");
         return 0;
      } else {
         long waiting = payingDebt ? 0L : cooldownLeft();
         if (waiting > 0L) {
            if (TickBlinkDebug.on()) {
               TickBlinkDebug.line("blink", "REFUSED — cooldown, " + waiting + "ms left");
            }

            return 0;
         } else if (Blink.active()) {
            Logger.warn("tick blink not released: the packet Blink is holding the outbound stream");
            return 0;
         } else {
            answerWaiting("a blink");
            replayBlocked = false;
            replayedTicks = 0;
            int ticks = Math.min(moves.size(), charge);
            if (ticks <= 0) {
               return 0;
            } else {
               if (blinkCap > 0) {
                  ticks = Math.min(ticks, blinkCap);
               }

               skippedDelimiters = 0;
               boolean moving = movesSteer(moves);
               TickBlink.Budget plan = budget(ticks, moving);
               if (moving) {
                  lastBudget = plan;
               }

               if (moving && !creditClamp && plan.creditTicks() < ticks) {
                  Logger.warn("tick blink burst past the timer's credit, wanted=" + ticks + " allowed=" + plan.creditTicks() + " cleanest=20");
               }

               if (balance != TickBlink.Balance.OFF && plan.cut()) {
                  TickBlinkDebug.line("blink", (balance == TickBlink.Balance.CLAMP ? "CLAMPED " : "OVER BUDGET ") + plan.describe());
                  Logger.warn(
                     "tick blink burst "
                        + (balance == TickBlink.Balance.CLAMP ? "clamped" : "over budget")
                        + ", bound="
                        + plan.bound()
                        + " allowed="
                        + plan.allowed()
                        + " wanted="
                        + plan.wanted()
                  );
                  if (balance == TickBlink.Balance.CLAMP) {
                     if (plan.stale() && !payingDebt) {
                        forcedSync("bank went stale (" + plan.ageTicks() + "t, limit " + maxBankAge + "t)");
                        return 0;
                     }

                     ticks = plan.allowed();
                     if (ticks <= 0) {
                        return 0;
                     }
                  }
               }

               stopDesync();
               List<HeldPong> queued = new ArrayList(DRAINING.size() + HELD.size());
               queued.addAll(DRAINING);
               queued.addAll(HELD);
               if (!queued.isEmpty()) {
                  lastFlushMs = System.currentTimeMillis();
               }

               quietTicks = 0;
               DRAINING.clear();
               HELD.clear();
               List<int[]> schedule = new ArrayList(queued.size());
               if (pongPacing == TickBlink.PongPacing.DRAIN) {
                  DRAINING.addAll(queued);
               } else {
                  for (int index = 0; index < queued.size(); index++) {
                     schedule.add(new int[]{index, ((HeldPong)queued.get(index)).chargeIndex()});
                  }
               }

               List<Event> stream = BlinkStream.build(ticks, schedule, pongPacing);
               float yaw = ((TickBlink.Move)moves.get(0)).yaw();
               float pitch = ((TickBlink.Move)moves.get(0)).pitch();
               float wroteYaw = yaw;
               float wrotePitch = pitch;
               boolean rotationDriven = ownsRotation;
               Vec3 startedAt = player.position();
               long startedMs = System.currentTimeMillis();
               Vec3 previous = startedAt;
               if (TickBlinkDebug.on()) {
                  Input first = ((TickBlink.Move)moves.get(0)).input();
                  String shape = (first.forward() ? "W" : "")
                     + (first.left() ? "A" : "")
                     + (first.backward() ? "S" : "")
                     + (first.right() ? "D" : "")
                     + (first.jump() ? "+jump" : "")
                     + (first.sprint() ? "+sprint" : "");
                  TickBlinkDebug.line(
                     "SUMMARY",
                     "START ticks="
                        + ticks
                        + "/"
                        + charge
                        + " cap="
                        + (blinkCap == 0 ? "off" : blinkCap)
                        + " input="
                        + (shape.isEmpty() ? "none" : shape)
                        + " carried="
                        + movesSinceBank
                        + " moves since the bank grew bankAge="
                        + (bankBuiltAt < 0L ? -1L : TickBlinkDebug.tick() - bankBuiltAt)
                        + "t sinceTeleport="
                        + (movesSinceAccept < 0 ? "none" : movesSinceAccept + "mv (bank " + chargeAtAccept + " at its accept)")
                        + " acks="
                        + queued.size()
                        + " credit="
                        + plan.creditTicks()
                        + "t"
                        + (plan.creditTicks() < ticks ? " — SHORT, expect a refused tail" : "")
                        + " pacing="
                        + pongPacing
                        + " pos="
                        + TickBlinkDebug.vec(startedAt.x, startedAt.y, startedAt.z)
                        + " spd="
                        + TickBlinkDebug.num(
                           Math.sqrt(player.getDeltaMovement().x * player.getDeltaMovement().x + player.getDeltaMovement().z * player.getDeltaMovement().z)
                        )
                        + " ground="
                        + (player.onGround() ? 1 : 0)
                        + " yaw="
                        + TickBlinkDebug.num(yaw)
                  );
               }

               ClientInput realInput = player.input;
               TickBlink.ReplayInput burstInput = new TickBlink.ReplayInput(realInput);
               player.input = burstInput;
               flushing = true;
               replaying = true;

               try {
                  boolean[] pongSent = new boolean[queued.size()];
                  Iterator travelled = stream.iterator();

                  while (true) {
                     if (travelled.hasNext()) {
                        Event event = (Event)travelled.next();
                        switch (event) {
                           case Flying flying:
                              TickBlink.Move move = (TickBlink.Move)moves.get(flying.tick());
                              if (rotationDriven) {
                                 yaw = move.yaw();
                                 pitch = move.pitch();
                              } else {
                                 if (player.getYRot() != wroteYaw) {
                                    yaw = player.getYRot();
                                 }

                                 if (player.getXRot() != wrotePitch) {
                                    pitch = player.getXRot();
                                 }
                              }

                              applyInput(player, burstInput, move.input());
                              player.setYRot(yaw);
                              player.setXRot(pitch);
                              player.yRotO = yaw;
                              player.xRotO = pitch;
                              wroteYaw = yaw;
                              wrotePitch = pitch;
                              if (payingDebt) {
                                 primeForcedPosition();
                              }

                              emittedMovement = false;
                              if (!payingDebt) {
                                 boolean acted = burstClearer != null && burstClearer.getAsBoolean();
                                 if (!acted) {
                                    for (BooleanSupplier actor : BURST_ACTORS) {
                                       if (actor.getAsBoolean()) {
                                          break;
                                       }
                                    }
                                 }
                              }

                              Vec3 beforeTheTick = player.position();
                              player.tick();
                              double covered = Math.hypot(player.getX() - beforeTheTick.x, player.getZ() - beforeTheTick.z);
                              if (!(covered < 0.001) || payingDebt) {
                                 if (TickBlinkDebug.on()) {
                                    Vec3 now = player.position();
                                    Vec3 step = now.subtract(previous);
                                    Vec3 velocity = player.getDeltaMovement();
                                    TickBlinkDebug.line(
                                       "blink",
                                       "  t="
                                          + flying.tick()
                                          + " pos="
                                          + TickBlinkDebug.vec(now.x, now.y, now.z)
                                          + " d="
                                          + TickBlinkDebug.num(Math.sqrt(step.x * step.x + step.z * step.z))
                                          + " spd="
                                          + TickBlinkDebug.num(Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z))
                                          + " vy="
                                          + TickBlinkDebug.num(velocity.y)
                                          + " ground="
                                          + (player.onGround() ? 1 : 0)
                                          + " hcol="
                                          + (player.horizontalCollision ? 1 : 0)
                                    );
                                    previous = now;
                                 }
                                 continue;
                              }

                              replayBlocked = true;
                              if (emittedMovement) {
                                 connection.send(new ServerboundClientTickEndPacket());
                                 replayedTicks++;
                              }

                              charge--;
                              break;
                           case Pong pong:
                              HeldPong held = (HeldPong)queued.get(pong.id());
                              sendRaw(held.packet());
                              releaseChanges(held.seq());
                              pongSent[pong.id()] = true;
                              continue;
                           case TickEnd ignored:
                              if (emittedMovement) {
                                 connection.send(new ServerboundClientTickEndPacket());
                                 charge--;
                                 replayedTicks++;
                                 continue;
                              }

                              skippedDelimiters++;
                              charge--;
                              replayBlocked = true;
                              break;
                           default:
                              throw new MatchException(null, null);
                        }
                     }

                     if (replayBlocked) {
                        for (Event event : stream) {
                           if (event instanceof Pong pong && !pongSent[pong.id()]) {
                              HeldPong held = (HeldPong)queued.get(pong.id());
                              sendRaw(held.packet());
                              releaseChanges(held.seq());
                              pongSent[pong.id()] = true;
                           }
                        }
                     }
                     break;
                  }
               } catch (Throwable var40) {
                  Logger.error("tick blink replay aborted: " + var40);
               } finally {
                  flushing = false;
                  replaying = false;
                  if (vanillaKeyTiming) {
                     realInput.keyPresses = burstInput.keyPresses;
                     ((AccessorClientInput)realInput).ashfall$setMoveVector(burstInput.getMoveVector());
                  }

                  player.input = realInput;
               }

               announceDrain(skippedDelimiters, "the burst replayed into something and " + skippedDelimiters + " tick(s) produced no movement");
               if (!payingDebt) {
                  lastBlinkAtMs = System.currentTimeMillis();
                  withdrawn = 0;
                  sayUsed(replayedTicks, charge);
               }

               rebaselineTravel = true;
               Vec3 endedAt = player.position();
               Vec3 travelled = endedAt.subtract(startedAt);
               if (!payingDebt) {
                  blinkAt = TickBlinkDebug.tick();
                  blinkTicks = ticks;
                  blinkFrom = startedAt;
                  blinkTo = endedAt;
                  lastWatchPos = endedAt;
                  watchSetbacks = 0;
                  watchElsewhere = 0;
                  watchWorstSetback = 0.0;
                  watchWorstAlong = 0.0;
                  watchCarried = movesSinceBank;
               }

               double horizontal = Math.sqrt(travelled.x * travelled.x + travelled.z * travelled.z);
               blinkDistance = horizontal;
               blinkHeading = horizontal < 1.0E-6 ? Vec3.ZERO : new Vec3(travelled.x / horizontal, 0.0, travelled.z / horizontal);
               if (TickBlinkDebug.on()) {
                  Vec3 velocity = player.getDeltaMovement();
                  TickBlinkDebug.line(
                     "SUMMARY",
                     "END spent="
                        + ticks
                        + " left="
                        + charge
                        + " packets="
                        + (ticks * 2 + (pongPacing == TickBlink.PongPacing.DRAIN ? 0 : queued.size()))
                        + " in one tick (acks "
                        + queued.size()
                        + " "
                        + pongPacing
                        + ") moved="
                        + TickBlinkDebug.num(horizontal)
                        + " pos="
                        + TickBlinkDebug.vec(endedAt.x, endedAt.y, endedAt.z)
                        + " spd="
                        + TickBlinkDebug.num(Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z))
                        + " ground="
                        + (player.onGround() ? 1 : 0)
                        + " elapsed="
                        + (System.currentTimeMillis() - startedMs)
                        + "ms"
                  );
                  watch = 25;
                  TickBlinkDebug.flush();
               }

               if (autoStop && ticks > 0) {
                  stop();
               }

               return replayedTicks;
            }
         }
      }
   }

   private static void applyInput(LocalPlayer player, TickBlink.ReplayInput burst, Input input) {
      float forward = impulse(input.forward(), input.backward());
      float strafe = impulse(input.left(), input.right());
      Vec2 vector = new Vec2(strafe, forward).normalized();
      boolean sprint = input.sprint() && forward > 0.0F;
      if (vanillaKeyTiming) {
         if (sprint && !player.isSprinting() && burst.keyPresses.shift()) {
            sprint = false;
         }

         burst.queue(input, vector);
      } else {
         burst.setNow(input, vector);
      }

      player.setSprinting(sprint);
   }

   public static void setVanillaKeyTiming(boolean on) {
      vanillaKeyTiming = on;
   }

   private static float impulse(boolean positive, boolean negative) {
      if (positive == negative) {
         return 0.0F;
      } else {
         return positive ? 1.0F : -1.0F;
      }
   }

   private static void suppressPositionReminder() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         AccessorLocalPlayer accessor = (AccessorLocalPlayer)self;
         int remaining = accessor.ashfall$positionReminder();
         if (remaining > 0) {
            accessor.ashfall$setPositionReminder(remaining - 1);
         }
      }
   }

   public static void setPrimeAtCap(boolean on) {
      primeAtCap = on;
   }

   private static void primeForcedPosition() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         ((AccessorLocalPlayer)self).ashfall$setPositionReminder(20);
         if (TickBlinkDebug.on() && !replaying) {
            TickBlinkDebug.line("sync", "bank full — priming vanilla's forced position so the silence ends here");
         }
      }
   }

   private static void updateDesync() {
      boolean standing = waitsStanding();
      if (enabled && rotationDesync && (!full() || quietAfterFlush(System.currentTimeMillis()) || standing)) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self == null) {
            stopDesync();
         } else {
            Input keys = self.input.keyPresses;
            if (keys.forward() || keys.backward() || keys.left() || keys.right()) {
               stopDesync();
            } else if (standing) {
               AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
               desyncActive = SilentAim.setYielding(sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot(), TickBlink.class);
            } else {
               if (!desyncActive) {
                  desyncActive = SilentAim.setYielding(self.getYRot(), self.getXRot(), TickBlink.class);
               } else if (!SilentAim.heldBy(TickBlink.class)) {
                  AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
                  desyncActive = SilentAim.setYielding(sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot(), TickBlink.class);
               }
            }
         }
      } else {
         stopDesync();
      }
   }

   private static void stopDesync() {
      if (desyncActive) {
         SilentAim.release(TickBlink.class);
         desyncActive = false;
      }
   }

   private static void flushHeld() {
      if (HELD.isEmpty() && DRAINING.isEmpty()) {
         endWait();
      } else {
         lastFlushMs = System.currentTimeMillis();
         boolean was = flushing;
         flushing = true;

         try {
            sendWireInTurn();
            answerThrough(Long.MAX_VALUE);
            releaseChanges(Long.MAX_VALUE);
         } finally {
            flushing = was;
         }

         endWait();
      }
   }

   private static void sendNow(Packet<?> packet) {
      boolean was = flushing;
      flushing = true;

      try {
         sendRaw(packet);
      } finally {
         flushing = was;
      }
   }

   private static void sendRaw(Packet<?> packet) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && self.connection != null) {
         self.connection.getConnection().send(packet);
      }
   }

   public static String status() {
      return "charge "
         + charge
         + "/"
         + maxCharge
         + (serverIsListening() ? "" : " · the server is not reading movement yet")
         + (npc ? " · npc, " + NPC_TICKS.size() + " tick(s) of walking held" : "")
         + " · acks "
         + HELD.size()
         + (DRAINING.isEmpty() ? "" : " (+" + DRAINING.size() + " draining)")
         + (withdrawn > 0 ? " · " + withdrawn + " spent on route splits" : "")
         + (knockbacks > 0 ? " · " + knockbacks + " knockback(s) kept" : "")
         + (enabled ? (fundingOnly ? " · armed for funding by " + funders() : " · armed") : "");
   }

   private static String funders() {
      if (FUNDERS.isEmpty()) {
         return "nobody";
      } else {
         StringBuilder names = new StringBuilder();

         for (Object owner : FUNDERS) {
            if (!names.isEmpty()) {
               names.append(", ");
            }

            names.append(owner instanceof Class<?> token ? token.getSimpleName() : owner.getClass().getSimpleName());
         }

         return names.toString();
      }
   }

   public static String disarmNow() {
      boolean was = enabled;
      String held = fundingOnly ? " (funding for " + funders() + ")" : "";
      int had = charge;
      stop();
      reset("disarmed by hand");
      return was ? "disarmed" + held + ", threw away " + had + " banked tick(s)" : "already disarmed, threw away " + had + " banked tick(s)";
   }

   public static enum Balance {
      OFF,
      WARN,
      CLAMP;
   }

   public record Budget(int wanted, int bankTicks, int creditTicks, int distanceTicks, long ageTicks, boolean stale, int allowed, String bound) {
      public static final TickBlink.Budget EMPTY = new TickBlink.Budget(0, 0, 0, 0, -1L, false, 0, "none");

      public boolean cut() {
         return this.allowed < this.wanted;
      }

      public String describe() {
         return "wanted="
            + this.wanted
            + " allowed="
            + this.allowed
            + " bound="
            + this.bound
            + " [bank="
            + this.bankTicks
            + " credit="
            + this.creditTicks
            + " distance="
            + (this.distanceTicks >= 26 ? "-" : String.valueOf(this.distanceTicks))
            + " age="
            + this.ageTicks
            + "t"
            + (this.stale ? " STALE" : "")
            + "]";
      }
   }

   private static final class Hooks {
      @EventHandler
      private void onTick(PreClientTickEvent event) {
         TickBlink.onTickStart();
      }

      @EventHandler
      private void onPacketSend(PacketSendEvent event) {
         if (TickBlink.onSend(event.getPacket())) {
            event.cancel();
         }
      }

      @EventHandler
      private void onPacketReceive(PacketReceivedEvent event) {
         TickBlink.onReceive(event.getPacket());
      }

      @EventHandler
      private void onPacketSent(PacketSentEvent event) {
         TickBlink.onWire(event.getPacket());
      }

      @EventHandler
      private void onWorld(WorldEvent event) {
         TickBlink.HELD_CHANGES.clear();
         TickBlink.HELD_AT.clear();
         TickBlink.heldAttributePackets = 0;
         TickBlink.OWN_DIGS.clear();
         TickBlink.dropWait();
         TickBlink.reset("the world changed");
         TickBlink.joinWindowOpened();
      }
   }

   public record Move(float yaw, float pitch, Input input) {
   }

   public static enum PongPacing {
      INTERLEAVED,
      AT_END,
      DRAIN;
   }

   private static final class ReplayInput extends ClientInput {
      private Input next;
      private Vec2 nextVector;

      ReplayInput(ClientInput real) {
         this.keyPresses = real.keyPresses;
         this.moveVector = real.getMoveVector();
      }

      void queue(Input input, Vec2 vector) {
         this.next = input;
         this.nextVector = vector;
      }

      void setNow(Input input, Vec2 vector) {
         this.next = null;
         this.keyPresses = input;
         this.moveVector = vector;
      }

      public void tick() {
         if (this.next != null) {
            this.keyPresses = this.next;
            this.moveVector = this.nextVector;
         }
      }
   }
}
