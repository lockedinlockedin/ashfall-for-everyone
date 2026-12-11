package com.notmeower.client.autoroute.legit;

import com.notmeower.client.autoroute.legit.LegitRing.Frame;
import com.notmeower.client.autoroute.legit.LegitRing.Item;
import com.notmeower.client.autoroute.legit.LegitRing.Kind;
import com.notmeower.client.autoroute.legit.LegitRing.Wait;
import com.notmeower.client.autoroute.legit.LegitRoute.Placed;
import com.notmeower.client.autoroute.legit.LegitRunner.1;
import com.notmeower.client.autoroute.legit.LegitRunner.Fix;
import com.notmeower.client.autoroute.legit.LegitRunner.Phase;
import com.notmeower.client.autoroute.legit.LegitRunner.ServerHold;
import com.notmeower.client.autoroute.legit.LegitRunner.Tuning;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.api.SecretSignals;
import com.notmeower.client.impl.modules.dungeons.SecretAuraModule;
import com.notmeower.client.impl.modules.skyblock.ZeroPingEtherwarpModule;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.HumanAim;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SmoothView;
import com.notmeower.client.mixin.AccessorGui;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.pathfind.walk.PathAim;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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
public final class LegitRunner {
   private static final String BREAKER_ID = "DUNGEONBREAKER";
   private static final String BREAKER_NAME = "Dungeonbreaker";
   private static final String BOOM_ID = "SUPERBOOM_TNT";
   private static final String BOOM_NAME = "boom tnt";
   private static final int BOOM_WAIT_TICKS = 20;
   private static final long SECRET_TIMEOUT_MS = 6000L;
   private static final long BLOCK_TIMEOUT_MS = 4000L;
   private static final int WARP_TIMEOUT_TICKS = 60;
   private static final int FLIGHT_TIMEOUT_TICKS = 20;
   private static final long CLICK_RETRY_MS = 900L;
   private static final int CLICK_TRIES = 3;
   private static final long WAIT_TIMEOUT_MS = 15000L;
   private static final int SECRET_WINDOW_TICKS = 40;
   private final long[] tickTimes = new long[41];
   private int tickIndex;
   private static final String HYPERION = "Hyperion";
   private static final String SCEPTRE = "Spirit Sceptre";
   private static final String[] WITHER_BLADES = new String[]{"hyperion", "astraea", "scylla", "valkyrie"};
   private static final int BAT_RECHECK_TICKS = 20;
   private static final int BAT_TRIES = 3;
   private static final int BAT_SAY_WAITING_TICKS = 200;
   private static final double CHAIN_REACH = 1.5;
   private static final int WALK_TIMEOUT_TICKS = 400;
   private static final float OVERSHOOT_CHANCE = 0.4F;
   private static final float OVERSHOOT_OVER = 25.0F;
   private static final float OVERSHOOT_MAX = 4.0F;
   private final Random random = new Random();
   private final Set<LegitRing> finished = Collections.newSetFromMap(new IdentityHashMap());
   private Placed active;
   private Phase phase;
   private Phase afterSwap;
   private int phaseTicks;
   private long phaseStart;
   private int wait;
   private final List<BlockPos> secrets = new ArrayList();
   private BlockPos secret;
   private long secretStart;
   private long clickedAt;
   private int clicks;
   private boolean clickedChest;
   private int closeIn = -1;
   private BlockPos blocker;
   private List<BlockPos> roomBreakable = List.of();
   private final List<BlockPos> breakable = new ArrayList();
   private BlockPos breaking;
   private long breakingSince;
   private boolean attackHeld;
   private Aim warpAim;
   private Vec3 warpFrom;
   private boolean crouchHeld;
   private boolean useWanted;
   private BlockPos useOn;
   private int onTargetTicks;
   private int settleTicks;
   private BlockPos boomAt;
   private boolean boomed;
   private LegitRing onStart;
   private int pickupsWanted;
   private long ringStart;
   private boolean waitSaid;
   private long lastReplayStart;
   private volatile BlockPos lastUseBlock;
   private volatile long lastUseAt;
   private final Map<BlockPos, Long> takenBefore = new ConcurrentHashMap();
   private static final long VERDICT_WINDOW_MS = 600L;
   private static final long GOT_IT_WINDOW_MS = 1500L;
   private static final Pattern SECRET_COUNT = Pattern.compile("(\\d+)/(\\d+) Secrets");
   private int barFound = -1;
   private int barTotal = -1;
   private LegitRing blockedOn;
   private Wait holding;
   private final Set<Wait> passed = new HashSet();
   private long holdSince;
   private long holdStartedAt;
   private long repeatClickAt;
   private boolean holdSaid;
   private final Map<Entity, Boolean> batsSeen = new IdentityHashMap();
   private final ArrayDeque<Long> batKills = new ArrayDeque();
   private int batClicks;
   private int batWaited;
   private ServerHold serverHold;
   private ServerHold pendingHold;
   private long serverHoldSince;
   private volatile long lastBlockGoneNanos;
   private long serverHoldArmedNanos;
   private Frame serverHoldFrame;
   private int serverTries;
   private int retryStep = -1;
   private int serverHoldAnswerFrame;
   private boolean serverHoldInAir;
   private LegitRing serverHoldRing;
   private Fix fix;
   private BlockPos serverHoldTarget;
   private Aim fixAim;
   private int fixTicks;
   private int fixCrouchTicks;
   private static final float REALIGN_WITHIN = 1.5F;
   private boolean headingDebt;
   private static final float DEBT_STEP = 0.25F;
   private static final float DEBT_STEP_IDLE = 8.0F;
   private static final int STEERS = 31;
   private static final float NUDGE_MAX = 12.0F;
   private static final double AHEAD_SLACK = 0.08;
   private static final int COAST_AFTER_HOLD = 10;
   private int coastFrames;
   private static final int COASTS = 15;
   private static final int NEVER_COAST = 400;
   private static final float NUDGE_GRAIN = 0.25F;
   private static final float NUDGE_GRAIN_AIR = 0.5F;
   private int crouchCatchUpTicks;
   private int playedThisTick = -1;
   private static final int FIX_TICKS = 60;
   private boolean secretFix;
   private boolean secretRealign;
   private int secretFixSlot = -1;
   private int secretRealignTicks;
   private static final int SERVER_TRIES = 3;
   private static final double BOOM_NEAR = 8.0;
   private int frameAt;
   private Frame frame;
   private Frame lastFrame;
   private boolean jumpHeld;
   private static boolean ownClick;
   private boolean walkSilent;
   private Vec3 walkTo;
   private int walkTicks;
   private boolean moveHeld;
   private float aimYaw = Float.NaN;
   private float aimPitch;
   private float pastYaw = Float.NaN;
   private float pastPitch;
   private Vec3 aimPoint;
   private BlockPos aimPointFor;
   private boolean aimOwned;
   private float lastYaw = Float.NaN;
   private float lastPitch;
   private float lastTurn;
   private float human = 0.5F;
   private float aimCeiling = 1.0F;
   private int walkSpeed = -1;
   private int walkHuman = -1;
   private boolean gaveUp;
   private Frame handOffFrame;
   private Frame handingOff;
   private Vec3 serverHoldLast;
   private boolean serverHoldJumped;
   private boolean serverHoldArmedOnTarget;
   private boolean jumpedThisTick;
   private int groundedSinceLanding;
   private boolean shutOwnChest;
   private boolean shiftWas;
   private int shiftRun;
   private static final int CROUCH_CATCH_UP_TICKS = 3;
   private static final double SETTLE_WITHIN = 0.03;
   private static final int SETTLE_TICKS = 60;
   private static final double FIX_STAND_SPEED = 0.003;
   private Wait fixedAtOnce;
   private static final double SECRET_PLAY_ON_REACH = 4.0;
   private boolean secretPass;

   static double responsiveness(int speed) {
      return 2.0 * Math.pow(30.0, Mth.clamp(speed, 0, 100) / 100.0);
   }

   static float ceiling(int speed) {
      return 1.0F + Math.max(0, Mth.clamp(speed, 0, 100) - 50) / 50.0F;
   }

   public static boolean ownClick() {
      return ownClick;
   }

   public boolean warping() {
      return this.phase == Phase.WARP_FLIGHT;
   }

   public boolean running() {
      return this.active != null || this.walkTo != null;
   }

   public LegitRing activeSource() {
      return this.active == null ? null : this.active.source();
   }

   public int replayFrame() {
      if (this.active != null && this.active.source().kind() == Kind.RECORD) {
         return this.phase == Phase.REPLAY ? this.frameAt : 0;
      } else {
         return -1;
      }
   }

   public int playedThisTick() {
      return this.playedThisTick;
   }

   public LegitRing activeWorld() {
      return this.active == null ? null : this.active.world();
   }

   public String holdReason() {
      if (this.active == null || this.active.source().kind() != Kind.RECORD || this.playedThisTick >= 0) {
         return null;
      } else if (Minecraft.getInstance().screen != null) {
         return "screen";
      } else if (this.phase != Phase.REPLAY) {
         return this.phase == null ? null : this.phase.name().toLowerCase(Locale.ROOT);
      } else if (this.serverHold != null) {
         return "server-" + this.serverHold.name().toLowerCase(Locale.ROOT);
      } else if (this.secretFix || this.secretRealign) {
         return "secret-fix";
      } else if (this.holding != null) {
         return "secret-wait";
      } else if (this.crouchCatchUpTicks > 0) {
         return "crouch-catch-up";
      } else {
         return this.fix != null ? "fix-" + this.fix.name().toLowerCase(Locale.ROOT) : "held";
      }
   }

   public void interrupt() {
      this.blockedOn = this.active != null ? this.active.source() : null;
      this.stop();
   }

   public LegitRing next(List<Placed> placed) {
      if (this.active != null) {
         return this.active.world();
      } else {
         for (Placed ring : placed) {
            if (!this.finished.contains(ring.source())) {
               return ring.world();
            }
         }

         return null;
      }
   }

   public int progress(LegitRing source) {
      if (this.finished.contains(source)) {
         return Integer.MAX_VALUE;
      } else {
         return this.active != null && this.active.source() == source ? Math.max(0, this.replayFrame()) : -1;
      }
   }

   public int waitState(LegitRing source, Wait wait) {
      if (this.finished.contains(source)) {
         return 2;
      } else if (this.active != null && this.active.source() == source && this.passed.contains(wait)) {
         return wait.equals(this.holding) ? 1 : 2;
      } else {
         return 0;
      }
   }

   public boolean finished(LegitRing source) {
      return this.finished.contains(source);
   }

   public boolean mayBreak(BlockPos pos) {
      return this.attackHeld && (this.phase == Phase.REPLAY || this.breakable.contains(pos) || pos.equals(this.blocker));
   }

   public boolean holdsAttack() {
      return this.attackHeld;
   }

   public void reset() {
      this.stop();
      this.gaveUp = false;
      this.finished.clear();
      this.blockedOn = null;
      this.takenBefore.clear();
   }

   public static boolean insideAny(LocalPlayer self, List<Placed> placed) {
      for (Placed ring : placed) {
         if (inside(ring.world(), self.position())) {
            return true;
         }
      }

      return false;
   }

   public boolean retry(LocalPlayer self, List<Placed> placed) {
      int pick = -1;

      for (int i = 0; i < placed.size(); i++) {
         Placed ring = (Placed)placed.get(i);
         if (inside(ring.world(), self.position())) {
            if (this.active != null && this.active.source() == ring.source()) {
               pick = i;
               break;
            }

            if (this.finished.contains(ring.source())) {
               pick = i;
            } else if (pick < 0) {
               pick = i;
            }
         }
      }

      if (pick < 0) {
         return false;
      } else {
         this.startFrom(placed, pick);
         Logger.info("legit routes: retry ring index=" + pick + " kind=" + ((Placed)placed.get(pick)).world().kind().id());
         return true;
      }
   }

   public boolean gaveUp() {
      return this.gaveUp;
   }

   public void startFrom(List<Placed> placed, int index) {
      this.stop();
      this.gaveUp = false;

      for (int i = 0; i < placed.size(); i++) {
         if (i < index) {
            this.finished.add(((Placed)placed.get(i)).source());
         } else {
            this.finished.remove(((Placed)placed.get(i)).source());
         }
      }
   }

   public void stop() {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.phase == Phase.REPLAY) {
         this.endReplay(minecraft);
      }

      this.releaseMove(minecraft);
      this.releaseCrouch(minecraft);
      this.releaseAttack(minecraft);
      this.stopLooking();
      this.active = null;
      this.phase = null;
      this.walkTo = null;
      this.useWanted = false;
      this.closeIn = -1;
      this.coastFrames = 0;
   }

   public void tick(Minecraft minecraft, LocalPlayer self, List<Placed> placed, List<BlockPos> roomBreakable, Tuning tuning, SecretAuraModule aura) {
      this.playedThisTick = -1;
      this.pollSecretCount(minecraft);
      this.roomBreakable = roomBreakable;
      this.tickIndex = (this.tickIndex + 1) % this.tickTimes.length;
      this.tickTimes[this.tickIndex] = System.currentTimeMillis();
      this.trackBats(minecraft, self);
      this.tune(tuning);
      float turned = Float.isNaN(this.lastYaw) ? 0.0F : RotationUtils.angleBetween(this.lastYaw, this.lastPitch, self.getYRot(), self.getXRot());
      this.lastTurn = turned;
      this.lastYaw = self.getYRot();
      this.lastPitch = self.getXRot();
      if (minecraft.screen != null && !(minecraft.screen instanceof ChatScreen)) {
         if (this.closeIn < 0 || !(minecraft.screen instanceof AbstractContainerScreen) || this.phase != Phase.REPLAY || this.secretFix) {
            if (this.closeIn >= 0 && minecraft.screen instanceof AbstractContainerScreen && this.closeIn-- == 0) {
               self.closeContainer();
               this.closeIn = -1;
            }

            return;
         }

         self.closeContainer();
         this.closeIn = -1;
         this.shutOwnChest = true;
         ((AccessorMinecraft)minecraft).ashfall$setMissTime(0);
      }

      if (this.closeIn >= 0 && System.currentTimeMillis() - this.clickedAt > 2000L) {
         this.closeIn = -1;
      }

      this.walk(minecraft, self, tuning, placed);
      this.restartFromStart(self, placed);
      if (this.active == null) {
         Placed ring = this.due(self, placed);
         if (ring == null) {
            this.applyAim(self);
            return;
         }

         this.begin(ring, tuning);
         this.tune(tuning);
      }

      this.phaseTicks++;
      this.advance(minecraft, self, tuning, aura);
      this.handOff(minecraft, self, placed, tuning, aura);
      this.applyAim(self);
   }

   private void handOff(Minecraft minecraft, LocalPlayer self, List<Placed> placed, Tuning tuning, SecretAuraModule aura) {
      Frame last = this.handOffFrame;
      this.handOffFrame = null;
      if (last != null && this.active == null) {
         Placed next = this.due(self, placed);
         if (next != null && next.world().kind() == Kind.RECORD && next.world().chained() && !next.world().frames().isEmpty()) {
            this.begin(next, tuning);
            this.handingOff = last;
            this.phaseTicks++;
            this.advance(minecraft, self, tuning, aura);
            this.handingOff = null;
         }
      }
   }

   private void tune(Tuning tuning) {
      LegitRing ring = this.active != null ? this.active.world() : null;
      int speed = ring != null ? ring.speed() : this.walkSpeed;
      int humanization = ring != null ? ring.human() : this.walkHuman;
      speed = speed == -1 ? tuning.speed() : speed;
      humanization = humanization == -1 ? tuning.human() : humanization;
      PathAim.setResponsiveness(responsiveness(speed));
      this.aimCeiling = ceiling(speed);
      this.human = ring != null && ring.kind() == Kind.RECORD ? 0.0F : Mth.clamp(humanization, 0, 100) / 100.0F;
   }

   private Placed due(LocalPlayer self, List<Placed> placed) {
      for (Placed ring : placed) {
         if (!this.finished.contains(ring.source())) {
            Vec3 centre = ring.world().centre();
            Vec3 feet = self.position();
            boolean on = ring.world().chained() && !ring.world().window()
               ? Math.hypot(feet.x - centre.x, feet.z - centre.z) <= 1.5 && Math.abs(feet.y - centre.y) <= 1.6
               : inside(ring.world(), feet);
            if (ring.source() == this.blockedOn) {
               if (on) {
                  return null;
               }

               this.blockedOn = null;
            }

            return on ? ring : null;
         }
      }

      return null;
   }

   private void restartFromStart(LocalPlayer self, List<Placed> placed) {
      LegitRing standing = null;

      for (Placed ring : placed) {
         if (ring.world().start() && inside(ring.world(), self.position())) {
            standing = ring.source();
            break;
         }
      }

      boolean arrived = standing != null && standing != this.onStart;
      this.onStart = standing;
      if (arrived && this.active == null && this.finished.contains(standing)) {
         this.finished.clear();
         Logger.info("legit routes: start ring stepped on again, route replays from the start");
      }
   }

   public static boolean inside(LegitRing ring, Vec3 feet) {
      Vec3 centre = ring.centre();
      return Math.abs(feet.x - centre.x) <= ring.width() && Math.abs(feet.z - centre.z) <= ring.width() && feet.y >= centre.y - 0.6 && feet.y <= centre.y + 1.6;
   }

   private void begin(Placed ring, Tuning tuning) {
      this.active = ring;
      this.tune(tuning);
      this.fixedAtOnce = null;
      this.secrets.clear();
      this.secrets.addAll(ring.world().secrets());
      this.secret = null;
      this.pickupsWanted = ring.world().pickups();
      this.ringStart = ring.world().window()
         ? this.windowStart()
         : (ring.world().chained() && this.lastReplayStart > 0L ? this.lastReplayStart : System.currentTimeMillis() - 1000L);
      this.waitSaid = false;
      this.wait = ring.world().chained() ? 0 : this.reactionTicks(tuning);
      if (ring.world().chained() && ring.world().kind() == Kind.RECORD) {
         this.endWalk(Minecraft.getInstance());
         this.enter(Phase.SECRETS);
      } else {
         this.enter(Phase.REACT);
      }

      Logger.info("legit routes: ring kind=" + ring.world().kind().id() + " secrets=" + this.secrets.size());
   }

   private long windowStart() {
      long oldest = this.tickTimes[(this.tickIndex + 1) % this.tickTimes.length];
      return oldest == 0L ? System.currentTimeMillis() - 2000L : oldest;
   }

   private void enter(Phase next) {
      this.phase = next;
      this.phaseTicks = 0;
      this.phaseStart = System.currentTimeMillis();
   }

   private void finish() {
      if (this.active != null) {
         this.finished.add(this.active.source());
      }

      this.active = null;
      this.phase = null;
      this.secret = null;
      this.blocker = null;
      this.breaking = null;
      this.breakable.clear();
      this.useWanted = false;
      Minecraft minecraft = Minecraft.getInstance();
      this.releaseAttack(minecraft);
      if (this.walkTo == null) {
         this.stopLooking();
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void advance(Minecraft minecraft, LocalPlayer self, Tuning tuning, SecretAuraModule aura) {
      LegitRing ring = this.active.world();
      switch (this.phase.ordinal()) {
         case 0:
            this.react(minecraft, ring);
            break;
         case 1:
            this.secretsPhase(minecraft, self, tuning, aura);
            break;
         case 2:
            this.swapPhase();
            break;
         case 3:
            this.warpCrouch(minecraft, self);
            break;
         case 4:
            this.warpAim(minecraft, self);
            break;
         case 5:
            this.warpFlight(minecraft, self, ring);
            break;
         case 6:
            this.aotvAim(minecraft, self, ring);
            break;
         case 7:
            this.lookPhase(self, ring);
            break;
         case 8:
            this.destroy(minecraft, self);
            break;
         case 9:
            this.boomPhase(minecraft, self);
            break;
         case 10:
            this.stopPhase(minecraft);
            break;
         case 11:
            this.batWait(minecraft, self, ring);
            break;
         case 12:
            this.batAimPhase(minecraft, self);
            break;
         case 13:
            this.batAfter(minecraft, self);
            break;
         case 14:
            this.replaySettle(minecraft, self, ring);
            break;
         case 15:
            this.replayAlign(self, ring);
            break;
         case 16:
            this.replay(minecraft, self, ring);
      }
   }

   private void react(Minecraft minecraft, LegitRing ring) {
      if (this.wait-- <= 0) {
         if (ring.kind() != Kind.WALK && ring.kind() != Kind.STOP) {
            this.endWalk(minecraft);
         }

         this.enter(Phase.SECRETS);
      }
   }

   private void warpCrouch(Minecraft minecraft, LocalPlayer self) {
      this.holdCrouch(minecraft);
      if (!self.isShiftKeyDown()) {
         this.phaseTicks = 0;
         if (System.currentTimeMillis() - this.phaseStart > 3000L) {
            Logger.info("legit routes: crouch never took");
            Chat.sendOnce("Legit Auto Routes couldn't crouch for the warp, carrying on.");
            this.releaseCrouch(minecraft);
            this.finish();
         }
      } else {
         if (this.phaseTicks >= 1 + Math.round(this.random.nextFloat() * 2.0F * this.human)) {
            this.warpAim = null;
            this.onTargetTicks = 0;
            this.enter(Phase.WARP_AIM);
         }
      }
   }

   private void warpFlight(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      boolean moved = this.warpFrom != null && self.position().distanceTo(this.warpFrom) > 1.5;
      if (moved && this.wait-- <= 0) {
         this.releaseCrouch(minecraft);
         this.finish();
      } else if (this.phaseTicks > 20) {
         Logger.info("legit routes: warp did not land target=" + ring.target().toShortString());
         Chat.sendOnce("Legit Auto Routes: the warp didn't land, carrying on.");
         this.releaseCrouch(minecraft);
         this.finish();
      }
   }

   private void aotvAim(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      this.releaseCrouch(minecraft);
      if (this.phaseTicks > 60) {
         Chat.sendOnce("Legit Auto Routes couldn't line up the Aspect of the Void, carrying on.");
         this.finish();
      } else {
         this.look(self, ring.yaw(), ring.pitch());
         this.useOn = null;
         this.useWanted = true;
      }
   }

   private void lookPhase(LocalPlayer self, LegitRing ring) {
      this.look(self, ring.yaw(), ring.pitch());
      boolean there = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), ring.yaw(), ring.pitch()) < 1.0F;
      if (there && this.lastTurn < 0.5F || this.phaseTicks > 60) {
         this.finish();
      }
   }

   private void batWait(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      if (!inside(ring, self.position())) {
         this.finish();
      } else if (this.batKillsSince(this.ringStart) > 0) {
         this.finish();
      } else if (bat(minecraft, self) == null) {
         if (++this.batWaited == 200) {
            Chat.send("Legit Auto Routes is waiting for a bat. Step off the ring to go on without it.");
         }
      } else {
         Integer slot = Hotbar.slotOf(self, "Hyperion");
         slot = slot != null ? slot : Hotbar.slotOf(self, "Spirit Sceptre");
         if (slot == null) {
            Chat.warnOnce("Legit Auto Routes needs a Hyperion or Spirit Sceptre in your hotbar.");
            this.finish();
         } else {
            this.onTargetTicks = 0;
            this.settleTicks = Math.round(this.random.nextFloat() * 3.0F * this.human);
            this.swapThen(self, slot, Phase.BAT_AIM);
         }
      }
   }

   private void batAimPhase(Minecraft minecraft, LocalPlayer self) {
      float[] to = this.batAim(minecraft, self);
      if (to == null) {
         this.finish();
      } else {
         this.look(self, to[0], to[1]);
         this.useOn = null;
         this.useWanted = this.phaseTicks <= 60;
         if (this.phaseTicks > 60) {
            this.finish();
         }
      }
   }

   private void batAfter(Minecraft minecraft, LocalPlayer self) {
      if (this.phaseTicks >= 20) {
         if (bat(minecraft, self) != null && this.batClicks < 3) {
            this.onTargetTicks = 0;
            this.enter(Phase.BAT_AIM);
         } else {
            this.finish();
         }
      }
   }

   private void replaySettle(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      if (this.settle(minecraft, self, ring.centre()) || this.phaseTicks > 60) {
         this.releaseMove(minecraft);
         this.releaseCrouch(minecraft);
         if (this.phaseTicks > 60) {
            Logger.info(
               "legit routes: could not settle on the recording's start, off by "
                  + String.format(Locale.ROOT, "%.2f", Math.hypot(self.getX() - ring.centre().x, self.getZ() - ring.centre().z))
            );
         }

         this.enter(Phase.REPLAY_ALIGN);
      }
   }

   private void replayAlign(LocalPlayer self, LegitRing ring) {
      Frame first = (Frame)ring.frames().get(0);
      this.look(self, first.yaw(), first.pitch());
      if (RotationUtils.angleBetween(self.getYRot(), self.getXRot(), first.yaw(), first.pitch()) < 1.5F && this.lastTurn < 1.0F) {
         this.stopLooking();
         SmoothView.set(true);
         this.lastReplayStart = System.currentTimeMillis();
         this.headingDebt = true;
         this.enter(Phase.REPLAY);
      } else if (this.phaseTicks > 60) {
         this.finish();
      }
   }

   private void boomPhase(Minecraft minecraft, LocalPlayer self) {
      if (minecraft.level.getBlockState(this.boomAt).isAir()) {
         this.finish();
      } else {
         if (!this.boomed) {
            this.lookAtBlock(minecraft, self, this.boomAt);
            this.useWanted = this.phaseTicks <= 60;
            if (this.phaseTicks > 60) {
               Logger.info("legit routes: never got the crosshair on the boom block pos=" + this.boomAt.toShortString());
               Chat.sendOnce("Legit Auto Routes couldn't line up the Superboom, carrying on.");
               this.finish();
            }
         } else if (this.phaseTicks > 20) {
            this.finish();
         }
      }
   }

   private void stopPhase(Minecraft minecraft) {
      if (this.wait-- <= 0) {
         this.endWalk(minecraft);
         this.finish();
      }
   }

   private void secretsPhase(Minecraft minecraft, LocalPlayer self, Tuning tuning, SecretAuraModule aura) {
      if (this.secrets(minecraft, self, tuning, aura)) {
         this.startAction(minecraft, self, tuning);
      }
   }

   private void swapPhase() {
      if (this.wait-- <= 0) {
         this.enter(this.afterSwap);
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void startAction(Minecraft minecraft, LocalPlayer self, Tuning tuning) {
      LegitRing ring = this.active.world();
      switch (1.$SwitchMap$com$notmeower$client$autoroute$legit$LegitRing$Kind[ring.kind().ordinal()]) {
         case 1:
            this.startWarp(self);
            break;
         case 2:
            this.startDestroy(minecraft, self, ring);
            break;
         case 3:
            this.startBoom(minecraft, self, ring);
            break;
         case 4:
            this.startAotv(minecraft, self);
            break;
         case 5:
            this.enter(Phase.LOOK);
            break;
         case 6:
            this.startBat();
            break;
         case 7:
            this.startRecord(minecraft, self, ring);
            break;
         case 8:
            this.startWalk(ring);
            break;
         case 9:
            this.startStop(tuning);
      }
   }

   private void startWarp(LocalPlayer self) {
      Integer wand = EtherwarpHandler.wandSlot(self);
      if (wand == null) {
         Chat.warnOnce("Legit Auto Routes needs an Aspect of the Void in your hotbar.");
         this.finish();
      } else {
         this.swapThen(self, wand, Phase.WARP_CROUCH);
      }
   }

   private void startDestroy(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      this.breakable.clear();
      Vec3 eye = self.getEyePosition();
      double reach = HitVectors.interactionRange(self);

      for (BlockPos pos : this.roomBreakable) {
         if (!minecraft.level.getBlockState(pos).isAir() && HitVectors.cubeReach(eye, pos) <= reach) {
            this.breakable.add(pos);
         }
      }

      for (BlockPos posx : ring.blocks()) {
         if (!minecraft.level.getBlockState(posx).isAir() && !this.breakable.contains(posx)) {
            this.breakable.add(posx);
         }
      }

      if (this.breakable.isEmpty()) {
         this.finish();
      } else {
         Integer breaker = breakerSlot(self);
         if (breaker == null) {
            Chat.warnOnce("Legit Auto Routes needs a Dungeonbreaker in your hotbar.");
            this.finish();
         } else {
            this.breaking = null;
            this.swapThen(self, breaker, Phase.DESTROY);
         }
      }
   }

   private void startBoom(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      this.boomAt = ring.blocks().isEmpty() ? null : (BlockPos)ring.blocks().get(0);
      if (this.boomAt != null && !minecraft.level.getBlockState(this.boomAt).isAir()) {
         Integer tnt = Hotbar.slotOfId(self, "SUPERBOOM_TNT");
         tnt = tnt != null ? tnt : Hotbar.slotOf(self, "boom tnt");
         if (tnt == null) {
            Chat.warnOnce("Legit Auto Routes needs a Superboom or InfiniBoom TNT in your hotbar.");
            this.finish();
         } else {
            this.boomed = false;
            this.settleTicks = Math.round(this.random.nextFloat() * 3.0F * this.human);
            this.onTargetTicks = 0;
            this.swapThen(self, tnt, Phase.BOOM);
         }
      } else {
         this.finish();
      }
   }

   private void startAotv(Minecraft minecraft, LocalPlayer self) {
      Integer wand = EtherwarpHandler.wandSlot(self);
      if (wand == null) {
         Chat.warnOnce("Legit Auto Routes needs an Aspect of the Void in your hotbar.");
         this.finish();
      } else {
         this.releaseCrouch(minecraft);
         this.onTargetTicks = 0;
         this.settleTicks = Math.round(this.random.nextFloat() * 3.0F * this.human);
         this.swapThen(self, wand, Phase.AOTV_AIM);
      }
   }

   private void startBat() {
      this.batClicks = 0;
      this.batWaited = 0;
      this.enter(Phase.BAT_WAIT);
   }

   private void startRecord(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      if (ring.frames().isEmpty()) {
         this.finish();
      } else {
         this.frameAt = 0;
         this.frame = null;
         this.lastFrame = null;
         this.holding = null;
         this.passed.clear();
         this.serverHold = null;
         this.pendingHold = null;
         this.secretFix = false;
         this.secretRealign = false;
         if (this.handingOff != null) {
            this.frame = this.handingOff;
            SmoothView.set(true);
            this.lastReplayStart = System.currentTimeMillis();
            this.enter(Phase.REPLAY);
            this.replay(minecraft, self, ring);
         } else {
            this.headingDebt = false;
            this.coastFrames = 0;
            this.enter(ring.chained() ? Phase.REPLAY_ALIGN : Phase.REPLAY_SETTLE);
         }
      }
   }

   private void startWalk(LegitRing ring) {
      this.walkSilent = ring.silent();
      this.walkTo = Vec3.atCenterOf(ring.target());
      this.walkSpeed = ring.speed();
      this.walkHuman = ring.human();
      this.walkTicks = 0;
      this.finish();
   }

   private void startStop(Tuning tuning) {
      this.wait = this.reactionTicks(tuning) / 2;
      this.enter(Phase.STOP);
   }

   private void swapThen(LocalPlayer self, int slot, Phase then) {
      this.afterSwap = then;
      if (self.getInventory().getSelectedSlot() == slot) {
         this.enter(then);
      } else {
         self.getInventory().setSelectedSlot(slot);
         this.wait = 1 + Math.round(this.random.nextFloat() * 3.0F * this.human);
         this.enter(Phase.SWAP);
      }
   }

   private boolean secrets(Minecraft minecraft, LocalPlayer self, Tuning tuning, SecretAuraModule aura) {
      if (!this.nextSecret(minecraft, self)) {
         return this.waitsMet();
      } else {
         long now = System.currentTimeMillis();
         if (now - this.secretStart > 6000L) {
            Logger.info("legit routes: gave up on secret pos=" + this.secret.toShortString());
            Chat.sendOnce("Legit Auto Routes couldn't get a secret, carrying on.");
            this.releaseAttack(minecraft);
            this.secret = null;
            return false;
         } else if (this.blocker != null && this.stillBreaking(minecraft, self, now)) {
            return false;
         } else {
            Vec3 eye = self.getEyePosition();
            Vec3 point = this.pointOn(minecraft, this.secret, eye);
            boolean auraTakes = aura != null;
            boolean auraLate = auraTakes && now - this.secretStart > 1500L;
            if ((!auraTakes || auraLate) && this.startBreakingInTheWay(minecraft, self, eye, point, auraTakes, now)) {
               return false;
            } else if (!auraTakes) {
               this.look(minecraft, self, point);
               if (this.clickedAt != 0L && now - this.clickedAt < 900L) {
                  return false;
               } else if (this.clicks >= 3) {
                  return false;
               } else {
                  this.releaseCrouch(minecraft);
                  this.useOn = this.secret;
                  this.useWanted = true;
                  return false;
               }
            } else {
               if (aura.reticle() && aura.inReticle(this.secret)) {
                  this.stopLooking();
               } else {
                  this.look(minecraft, self, point);
               }

               return false;
            }
         }
      }
   }

   private boolean nextSecret(Minecraft minecraft, LocalPlayer self) {
      while (true) {
         if (this.secret == null) {
            if (this.secrets.isEmpty()) {
               return false;
            }

            this.secret = this.nearestByAngle(self, this.secrets);
            this.secrets.remove(this.secret);
            this.secretStart = System.currentTimeMillis();
            this.clicks = 0;
            this.clickedAt = 0L;
            this.clickedChest = false;
            this.blocker = null;
         }

         if (!this.taken(minecraft, this.secret)) {
            return true;
         }

         this.secret = null;
      }
   }

   private boolean stillBreaking(Minecraft minecraft, LocalPlayer self, long now) {
      if (!minecraft.level.getBlockState(this.blocker).isAir() && now - this.breakingSince <= 4000L) {
         this.lookAtBlock(minecraft, self, this.blocker);
         return true;
      } else {
         this.releaseAttack(minecraft);
         this.blocker = null;
         return false;
      }
   }

   private boolean startBreakingInTheWay(Minecraft minecraft, LocalPlayer self, Vec3 eye, Vec3 point, boolean auraTakes, long now) {
      BlockPos inTheWay = inTheWay(minecraft, self, eye, point, this.secret);
      if (inTheWay == null) {
         return false;
      } else {
         Integer breaker = breakerSlot(self);
         if (breaker != null && breakableByHand(minecraft, inTheWay)) {
            if (self.getInventory().getSelectedSlot() != breaker) {
               self.getInventory().setSelectedSlot(breaker);
            }

            this.blocker = inTheWay;
            this.breakingSince = now;
            return true;
         } else {
            if (!auraTakes) {
               Logger.info(
                  "legit routes: secret blocked pos=" + this.secret.toShortString() + " by=" + inTheWay.toShortString() + " breaker=" + (breaker != null)
               );
            }

            return false;
         }
      }
   }

   public void serverSaysTaken(String line) {
      if (this.lastUseBlock != null) {
         long since = System.currentTimeMillis() - this.lastUseAt;
         String plain = ChatFormatting.stripFormatting(line);
         if (plain != null) {
            if (since > 600L || !plain.contains("has already been searched") && !plain.contains("has already been used") && !plain.contains("is already open")) {
               if (since <= 1500L && (plain.startsWith("You found a Wither Essence") || plain.startsWith("DUNGEON BUFF! You found"))) {
                  this.gotIt("chat");
               }
            } else {
               this.takenBefore.put(this.lastUseBlock.immutable(), System.currentTimeMillis());
            }
         }
      }
   }

   public void soundAt(double x, double y, double z, String sound) {
      BlockPos pos = this.lastUseBlock;
      if (pos != null && !(pos.getCenter().distanceToSqr(x, y, z) > 2.25)) {
         this.gotIt("sound " + sound);
      }
   }

   private void gotIt(String how) {
      BlockPos pos = this.lastUseBlock;
      Minecraft minecraft = Minecraft.getInstance();
      if (pos != null && minecraft.level != null && System.currentTimeMillis() - this.lastUseAt <= 1500L) {
         BlockState state = minecraft.level.getBlockState(pos);
         if (Secrets.isRouteSecret(state) || state.getBlock() instanceof ChestBlock) {
            if (this.takenBefore.put(pos.immutable(), System.currentTimeMillis()) == null) {
               Logger.info(
                  "legit routes: the server says the secret at "
                     + pos.toShortString()
                     + " was got, by="
                     + how
                     + " after="
                     + (System.currentTimeMillis() - this.lastUseAt)
                     + "ms"
               );
            }
         }
      }
   }

   private void pollSecretCount(Minecraft minecraft) {
      Component bar = ((AccessorGui)minecraft.gui).ashfall$getOverlayMessage();
      if (bar != null && ((AccessorGui)minecraft.gui).ashfall$getOverlayMessageTime() > 0) {
         String plain = ChatFormatting.stripFormatting(bar.getString());
         Matcher count = plain == null ? null : SECRET_COUNT.matcher(plain);
         if (count != null && count.find()) {
            int found = Integer.parseInt(count.group(1));
            int total = Integer.parseInt(count.group(2));
            if (total == this.barTotal && found > this.barFound && this.barFound >= 0) {
               this.gotIt("action bar");
            }

            this.barFound = found;
            this.barTotal = total;
         }
      }
   }

   private boolean waitsMet() {
      LegitRing ring = this.active.world();
      if (this.secretsSince(this.ringStart, ring.clicks(), ring.bats(), this.pickupsWanted, this.phaseStart, !this.waitSaid)) {
         return true;
      } else {
         long waited = System.currentTimeMillis() - this.phaseStart;
         this.waitSaid |= waited > 5000L;
         int clicked = this.clickedSince(this.ringStart);
         int killed = this.batKillsSince(this.ringStart);
         int picked = SecretSignals.pickupsSince(this.ringStart);
         if (waited > 15000L && !ring.window()) {
            Logger.info(
               "legit routes: waits not met clicks="
                  + clicked
                  + "/"
                  + ring.clicks()
                  + " bats="
                  + killed
                  + "/"
                  + ring.bats()
                  + " pickups="
                  + picked
                  + "/"
                  + this.pickupsWanted
            );
            Chat.sendOnce("Legit Auto Routes stopped waiting, carrying on.");
            return true;
         } else {
            return false;
         }
      }
   }

   private int clickedSince(long since) {
      Set<BlockPos> clickedSet = new HashSet(SecretSignals.clickedSince(since));
      this.takenBefore.forEach((pos, at) -> {
         if (at >= since) {
            clickedSet.add(pos);
         }
      });
      return clickedSet.size();
   }

   private boolean secretsSince(long since, int clicks, int bats, int pickups, long startedAt, boolean say) {
      int picked = SecretSignals.pickupsSince(since);
      int clicked = this.clickedSince(since);
      int killed = this.batKillsSince(since);
      if (picked >= pickups && clicked >= clicks && killed >= bats) {
         return true;
      } else {
         if (say && System.currentTimeMillis() - startedAt > 5000L) {
            List<String> what = new ArrayList();
            if (clicked < clicks) {
               what.add(clicks - clicked + (clicks - clicked == 1 ? " secret" : " secrets"));
            }

            if (killed < bats) {
               what.add(bats - killed + (bats - killed == 1 ? " bat" : " bats"));
            }

            if (picked < pickups) {
               what.add(pickups - picked + (pickups - picked == 1 ? " item pickup" : " item pickups"));
            }

            Chat.send("Legit Auto Routes is waiting for " + String.join(", ", what) + ". Move to stop the route.");
         }

         return false;
      }
   }

   private boolean taken(Minecraft minecraft, BlockPos pos) {
      if (SecretSignals.isSpent(pos) || SecretSignals.answeredAt(pos) >= this.phaseStart) {
         return true;
      } else {
         return this.takenBefore.getOrDefault(pos, 0L) >= this.phaseStart ? true : minecraft.level.getBlockState(pos).isAir();
      }
   }

   private void destroy(Minecraft minecraft, LocalPlayer self) {
      this.breakable.removeIf(pos -> minecraft.level.getBlockState(pos).isAir());
      if (this.breakable.isEmpty()) {
         this.finish();
      } else {
         long now = System.currentTimeMillis();
         if (this.breaking == null || !this.breakable.contains(this.breaking)) {
            this.breaking = this.nearestByAngle(self, this.breakable);
            this.breakingSince = now;
         }

         if (now - this.breakingSince > 4000L) {
            Logger.info("legit routes: block would not break pos=" + this.breaking.toShortString());
            this.breakable.remove(this.breaking);
            this.breaking = null;
            if (this.breakable.isEmpty()) {
               Chat.sendOnce("Legit Auto Routes couldn't break every marked block, carrying on.");
            }
         } else {
            this.lookAtBlock(minecraft, self, this.breaking);
         }
      }
   }

   private void lookAtBlock(Minecraft minecraft, LocalPlayer self, BlockPos pos) {
      this.look(minecraft, self, this.pointOn(minecraft, pos, self.getEyePosition()));
   }

   private void warpAim(Minecraft minecraft, LocalPlayer self) {
      LegitRing ring = this.active.world();
      this.holdCrouch(minecraft);
      if (this.phaseTicks > 60) {
         Logger.info("legit routes: no clean line to warp target=" + ring.target().toShortString());
         Chat.sendOnce("Legit Auto Routes couldn't line up a warp, carrying on.");
         this.releaseCrouch(minecraft);
         this.finish();
      } else {
         Vec3 feet = self.position();
         if (this.warpAim == null) {
            Aim found = Etherwarps.aimAtVisible(minecraft.level, feet, ring.target());
            this.warpAim = found != null ? found : Etherwarps.aimAt(feet, ring.target());
            this.settleTicks = Math.round(this.random.nextFloat() * 3.0F * this.human);
         }

         this.look(self, this.warpAim.yaw(), this.warpAim.pitch());
         this.useOn = null;
         this.useWanted = true;
      }
   }

   private float[] batAim(Minecraft minecraft, LocalPlayer self) {
      Entity bat = bat(minecraft, self);
      if (bat == null) {
         return null;
      } else {
         return self.getMainHandItem().getHoverName().getString().contains("Hyperion")
            ? new float[]{self.getYRot(), 90.0F}
            : RotationUtils.look(self.getEyePosition(), bat.getBoundingBox().getCenter());
      }
   }

   private static Entity bat(Minecraft minecraft, LocalPlayer self) {
      Entity best = null;
      double nearest = 10.0;

      for (Entity entity : minecraft.level.entitiesForRendering()) {
         if (entity instanceof AmbientCreature && entity.isAlive()) {
            double distance = entity.distanceTo(self);
            if (distance <= nearest) {
               nearest = distance;
               best = entity;
            }
         }
      }

      return best;
   }

   private void trackBats(Minecraft minecraft, LocalPlayer self) {
      long now = System.currentTimeMillis();
      this.batsSeen.keySet().removeIf(bat -> {
         if (!bat.isAlive()) {
            this.batKills.add(now);
            return true;
         } else {
            return bat.isRemoved();
         }
      });

      for (Entity entity : minecraft.level.entitiesForRendering()) {
         if (entity instanceof AmbientCreature && entity.isAlive() && entity.distanceTo(self) <= 24.0F) {
            this.batsSeen.putIfAbsent(entity, Boolean.TRUE);
         }
      }

      while (!this.batKills.isEmpty() && now - this.batKills.peekFirst() > 60000L) {
         this.batKills.pollFirst();
      }
   }

   private int batKillsSince(long millis) {
      int count = 0;

      for (long at : this.batKills) {
         if (at >= millis) {
            count++;
         }
      }

      return count;
   }

   private void replay(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      if (this.holdsBeforeFrame(minecraft, self, ring)) {
         this.coastFrames = 10;
      } else if (this.frameAt >= ring.frames().size()) {
         this.handOffFrame = this.frame;
         this.endReplay(minecraft);
         this.finish();
      } else if (!this.crouchCatchUp(minecraft, self, ring)) {
         this.lastFrame = this.frame;
         this.frame = (Frame)ring.frames().get(this.frameAt++);
         int index = this.frameAt - 1;
         this.playedThisTick = index;
         ServerHold answer = answerAwaited(ring, index, this.lastFrame, this.frame);
         if (answer != null) {
            this.armServerHold(self, ring, index, answer);
         }

         this.turnLikeTheRecording(self);
         this.guardWarpLandsOnRecording(minecraft, self);
         this.applyFrame(minecraft, self);
         this.coastWhenAhead(self, ring, index);
      }
   }

   private void coastWhenAhead(LocalPlayer self, LegitRing ring, int index) {
      if (this.coastFrames > 0) {
         this.coastFrames--;
         List<Vec3> path = ring.path();
         if (this.frame != null
            && path.size() == ring.frames().size()
            && index >= 1
            && index < path.size()
            && !self.isSprinting()
            && (this.frame.keys() & 15) != 0
            && (this.frame.keys() & 400) == 0) {
            Vec3 was = (Vec3)path.get(index - 1);
            Vec3 next = (Vec3)path.get(index);
            double sx = next.x - was.x;
            double sz = next.z - was.z;
            double step = Math.hypot(sx, sz);
            if (!(step < 0.03) && !(step > 2.0)) {
               double along = ((self.getX() - was.x) * sx + (self.getZ() - was.z) * sz) / step;
               if (along > 0.08) {
                  Minecraft minecraft = Minecraft.getInstance();
                  minecraft.options.keyUp.setDown(false);
                  minecraft.options.keyDown.setDown(false);
                  minecraft.options.keyLeft.setDown(false);
                  minecraft.options.keyRight.setDown(false);
               }
            }
         }
      }
   }

   private boolean holdsBeforeFrame(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      boolean shift = this.shutOwnChest && this.frame != null ? this.frame.has(32) : minecraft.options.keyShift.isDown();
      this.shutOwnChest = false;
      this.shiftRun = shift == this.shiftWas ? this.shiftRun + 1 : 1;
      this.shiftWas = shift;
      if (this.pendingHold != null) {
         this.serverHold = this.pendingHold;
         this.pendingHold = null;
      }

      if (this.serverHold != null && this.holdForServer(minecraft, self)) {
         return true;
      } else {
         if (this.holding != null) {
            if (this.holdForSecrets(minecraft, ring)) {
               return true;
            }

            if (!this.secretPass) {
               this.holding = null;
            }
         }

         Wait wait = waitAt(ring, this.frameAt);
         if (wait != null && this.passed.add(wait)) {
            this.holding = wait;
            this.holdSince = this.windowStart();
            this.holdStartedAt = System.currentTimeMillis();
            this.repeatClickAt = 0L;
            this.holdSaid = false;
            if (this.frameAt >= ring.frames().size() || !clicks((Frame)ring.frames().get(this.frameAt))) {
               if (this.holdForSecrets(minecraft, ring)) {
                  return true;
               }

               this.holding = null;
            }
         }

         return false;
      }
   }

   private void armServerHold(LocalPlayer self, LegitRing ring, int index, ServerHold answer) {
      this.pendingHold = answer;
      this.serverHoldLast = self.position();
      this.serverHoldJumped = false;
      this.jumpedThisTick = false;
      this.serverHoldSince = System.currentTimeMillis();
      this.serverHoldArmedNanos = System.nanoTime();
      this.serverHoldFrame = this.frame;
      this.serverTries = 0;
      this.retryStep = -1;
      this.fix = null;
      this.serverHoldRing = ring;
      this.serverHoldAnswerFrame = answerFrame(ring, this.frameAt - 1, answer);
      this.serverHoldInAir = answer == ServerHold.WARP && landsInAir(ring, this.serverHoldAnswerFrame);
      this.serverHoldTarget = answer == ServerHold.WARP && this.frame.has(32) && this.frame.item() == Item.WAND
         ? warpTarget(Minecraft.getInstance(), ring, this.frameAt - 1)
         : null;
      this.serverHoldArmedOnTarget = this.serverHoldTarget != null && onLanding(self, this.serverHoldTarget);
   }

   private void turnLikeTheRecording(LocalPlayer self) {
      if (this.lastFrame != null) {
         float dyaw = RotationUtils.wrapDegrees(this.frame.yaw() - this.lastFrame.yaw());
         float dpitch = this.frame.pitch() - this.lastFrame.pitch();
         if (this.headingDebt) {
            float step = Math.max(0.001F, RotationUtils.gcd());
            float yawLeft = RotationUtils.wrapDegrees(this.frame.yaw() - (self.getYRot() + dyaw));
            float pitchLeft = this.frame.pitch() - (self.getXRot() + dpitch);
            float most = (this.frame.keys() & 31) == 0 ? 8.0F : 0.25F;
            if (Math.abs(yawLeft) < step && Math.abs(pitchLeft) < step) {
               this.headingDebt = false;
            } else {
               dyaw += Math.signum(yawLeft) * Math.round(Math.min(Math.abs(yawLeft), most) / step) * step;
               dpitch += Math.signum(pitchLeft) * Math.round(Math.min(Math.abs(pitchLeft), most) / step) * step;
            }
         }

         self.setYRot(self.getYRot() + dyaw);
         self.setXRot(Mth.clamp(self.getXRot() + dpitch, -90.0F, 90.0F));
      }
   }

   private void guardWarpLandsOnRecording(Minecraft minecraft, LocalPlayer self) {
      if (this.pendingHold == ServerHold.WARP && this.serverHoldTarget != null && this.frame.has(256) && !this.landsOnRecorded(minecraft, self)) {
         float[] nudge = this.nudgeOntoRecorded(minecraft, self, 0.25F);
         if (nudge != null) {
            self.setYRot(self.getYRot() + nudge[0]);
            self.setXRot(Mth.clamp(self.getXRot() + nudge[1], -90.0F, 90.0F));
            this.headingDebt = true;
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "legit routes: the warp at frame %d would not land on the recording's %s, turned %.1f,%.1f onto it with the click",
                  this.frameAt - 1,
                  this.serverHoldTarget.toShortString(),
                  nudge[0],
                  nudge[1]
               )
            );
         } else {
            Logger.info(
               "legit routes: the warp at frame "
                  + (this.frameAt - 1)
                  + " would not land on the recording's "
                  + this.serverHoldTarget.toShortString()
                  + ", turning onto it first"
            );
            this.frame = new Frame(this.frame.yaw(), this.frame.pitch(), this.frame.keys() & -257, this.frame.item());
            this.fix = Fix.AIM;
            this.fixAim = null;
            this.fixTicks = 0;
            this.fixCrouchTicks = 0;
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void applyFrame(Minecraft minecraft, LocalPlayer self) {
      minecraft.options.keyUp.setDown(this.frame.has(1));
      minecraft.options.keyDown.setDown(this.frame.has(2));
      minecraft.options.keyLeft.setDown(this.frame.has(4));
      minecraft.options.keyRight.setDown(this.frame.has(8));
      minecraft.options.keySprint.setDown(this.frame.has(64));
      minecraft.options.keyJump.setDown(this.frame.has(16));
      minecraft.options.keyShift.setDown(this.frame.has(32));
      this.moveHeld = true;
      this.jumpHeld = true;
      this.crouchHeld = true;
      if (this.frame.item() != Item.OTHER && itemOf(self) != this.frame.item()) {
         Integer slot = slotOf(self, this.frame.item());
         if (slot == null) {
            Chat.send("Legit Auto Routes needs " + switch (1.$SwitchMap$com$notmeower$client$autoroute$legit$LegitRing$Item[this.frame.item().ordinal()]) {
               case 1 -> "an Aspect of the Void";
               case 2 -> "a Dungeonbreaker";
               case 3 -> "a wither blade (Hyperion, Astraea, Scylla or Valkyrie)";
               case 4 -> "a Spirit Sceptre";
               default -> "a Superboom TNT";
            } + " in your hotbar for this recording.");
            this.gaveUp = true;
            this.endReplay(minecraft);
            this.finish();
            return;
         }

         self.getInventory().setSelectedSlot(slot);
      }
   }

   private static ServerHold answerAwaited(LegitRing ring, int index, Frame before, Frame now) {
      if (!now.has(256) || now.item() != Item.WAND && now.item() != Item.HYPERION) {
         return now.item() != Item.BOOM || !now.has(128) || before != null && before.has(128) ? null : ServerHold.BOOM;
      } else {
         List<Vec3> path = ring.path();
         if (path.size() != ring.frames().size()) {
            return ServerHold.WARP_UNCONFIRMED;
         } else {
            List<Frame> frames = ring.frames();

            for (int i = index;
               i < Math.min(index + 40, path.size() - 1) && (i <= index || !((Frame)frames.get(i)).has(256) || ((Frame)frames.get(i)).item() == now.item());
               i++
            ) {
               if (((Vec3)path.get(i + 1)).distanceTo((Vec3)path.get(i)) > 2.0) {
                  return ServerHold.WARP;
               }
            }

            return null;
         }
      }
   }

   private static long serverWaitMs() {
      int ping = PingTracker.currentMs();
      double tps = ServerClock.tps(2000L);
      double slow = 20.0 / Math.max(5.0, tps <= 0.0 ? 20.0 : tps);
      long wait = Math.round(((ping < 0 ? 150 : ping) * 1.5 + 250.0) * slow);
      return Math.max(400L, Math.min(3000L, wait));
   }

   private boolean holdForServer(Minecraft minecraft, LocalPlayer self) {
      if (this.fix == Fix.REALIGN) {
         return this.realign(minecraft, self);
      } else {
         boolean answered = this.serverAnswered(minecraft, self);
         if (this.serverHold != ServerHold.WARP && this.serverHold != ServerHold.WARP_UNCONFIRMED || !this.serverHoldJumped) {
            this.groundedSinceLanding = 0;
         }

         long waited = System.currentTimeMillis() - this.serverHoldSince;
         if (answered) {
            return this.onServerAnswered(minecraft, self, waited);
         } else {
            Boolean timedOut = this.serverHoldTimeout(minecraft, waited);
            if (timedOut != null) {
               return timedOut;
            } else {
               this.releaseMove(minecraft);
               if (this.playWaitingTurn(minecraft, self)) {
                  return true;
               } else {
                  this.holdKeysForServer(minecraft, self);
                  return true;
               }
            }
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private boolean serverAnswered(Minecraft minecraft, LocalPlayer self) {
      return switch (this.serverHold.ordinal()) {
         case 0, 1 -> this.teleported(self) && (this.serverHoldInAir || this.landedSettled(self));
         case 2 -> this.lastBlockGoneNanos - this.serverHoldArmedNanos > 0L;
         default -> throw new MatchException(null, null);
      };
   }

   private boolean onServerAnswered(Minecraft minecraft, LocalPlayer self, long waited) {
      Logger.info("legit routes: " + this.serverHold.name().toLowerCase(Locale.ROOT) + " answered after " + waited + "ms, tries=" + (this.serverTries + 1));
      if (this.fix == null && this.frameAt >= this.serverHoldAnswerFrame) {
         this.serverHold = null;
         this.retryStep = -1;
         return false;
      } else {
         this.fix = Fix.REALIGN;
         this.fixTicks = 0;
         return this.realign(minecraft, self);
      }
   }

   private Boolean serverHoldTimeout(Minecraft minecraft, long waited) {
      boolean retries = this.serverHold == ServerHold.WARP;
      if (this.retryStep < 0 && this.fix != Fix.AIM && waited > serverWaitMs()) {
         if (!retries || this.serverTries + 1 >= 3) {
            if (retries) {
               Logger.info("legit routes: " + this.serverHold.name().toLowerCase(Locale.ROOT) + " never answered, tries=3");
               Chat.send("Legit Auto Routes stopped: a teleport in the recording didn't happen.");
               this.gaveUp = true;
               this.serverHold = null;
               this.endReplay(minecraft);
               this.finish();
               return Boolean.TRUE;
            }

            this.serverHold = null;
            return Boolean.FALSE;
         }

         this.serverTries++;
         if (this.serverHoldTarget != null) {
            this.fix = Fix.AIM;
            this.fixAim = null;
            this.fixTicks = 0;
            this.fixCrouchTicks = 0;
         } else {
            this.retryStep = 0;
         }

         Logger.info(
            "legit routes: "
               + this.serverHold.name().toLowerCase(Locale.ROOT)
               + " not answered after "
               + waited
               + "ms, trying again ("
               + (this.serverTries + 1)
               + "/3)"
         );
      }

      return null;
   }

   private boolean playWaitingTurn(Minecraft minecraft, LocalPlayer self) {
      if (this.fix == null && this.retryStep < 0 && this.serverHoldRing != null && this.frameAt < this.serverHoldAnswerFrame && this.frame != null) {
         Frame waiting = (Frame)this.serverHoldRing.frames().get(this.frameAt++);
         float dyaw = RotationUtils.wrapDegrees(waiting.yaw() - this.frame.yaw());
         float dpitch = waiting.pitch() - this.frame.pitch();
         self.setYRot(self.getYRot() + dyaw);
         self.setXRot(Mth.clamp(self.getXRot() + dpitch, -90.0F, 90.0F));
         this.crouchAsRecorded(minecraft, waiting);
         this.lastFrame = this.frame;
         this.frame = new Frame(waiting.yaw(), waiting.pitch(), 0, this.frame.item());
         this.payDebtWhileHeld(self);
         return true;
      } else if (this.fix == null
         && this.retryStep < 0
         && this.frame != null
         && this.serverHoldRing != null
         && (this.serverHoldTarget != null || this.serverHold == ServerHold.BOOM || this.serverHold == ServerHold.WARP_UNCONFIRMED)
         && this.turnAhead(self, this.serverHoldRing)) {
         this.crouchAsRecorded(minecraft, (Frame)this.serverHoldRing.frames().get(this.frameAt - 1));
         return true;
      } else {
         return false;
      }
   }

   private void holdKeysForServer(Minecraft minecraft, LocalPlayer self) {
      this.lastFrame = this.frame;
      Frame source = this.serverHoldFrame != null ? this.serverHoldFrame : this.frame;
      int keys = 0;
      if (this.fix == Fix.AIM || this.fix == Fix.WAIT) {
         keys = this.fixWarp(minecraft, self);
      } else if (this.retryStep >= 0) {
         keys = this.retryKeys(source, this.retryStep);
         if (keys < 0) {
            this.retryStep = -1;
            this.serverHoldSince = System.currentTimeMillis();
            keys = 0;
         } else {
            this.retryStep++;
         }
      }

      if ((keys & 32) != 0) {
         minecraft.options.keyShift.setDown(true);
         this.crouchHeld = true;
      } else if (this.fix == null && this.retryStep < 0 && this.serverHoldRing != null && this.frameAt < this.serverHoldRing.frames().size()) {
         this.crouchAsRecorded(minecraft, (Frame)this.serverHoldRing.frames().get(this.frameAt));
      } else {
         this.releaseCrouch(minecraft);
      }

      if (this.frame != null) {
         this.frame = new Frame(this.frame.yaw(), this.frame.pitch(), keys & -33, this.frame.item());
         if (this.fix == null && this.retryStep < 0) {
            this.payDebtWhileHeld(self);
         }
      }
   }

   private int fixWarp(Minecraft minecraft, LocalPlayer self) {
      if (this.fix == Fix.WAIT) {
         return 0;
      } else {
         this.holdCrouch(minecraft);
         this.fixCrouchTicks++;
         if (!self.onGround() && this.shiftWas && this.shiftRun >= 2 && this.fixCrouchTicks % 2 == 0) {
            float[] nudge = this.nudgeOntoRecorded(minecraft, self, 0.5F);
            if (nudge != null) {
               self.setYRot(self.getYRot() + nudge[0]);
               self.setXRot(Mth.clamp(self.getXRot() + nudge[1], -90.0F, 90.0F));
               this.stopLooking();
               Logger.info(
                  String.format(
                     Locale.ROOT,
                     "legit routes: warp put right in the air at %s, turned %.1f,%.1f with the click",
                     this.serverHoldTarget.toShortString(),
                     nudge[0],
                     nudge[1]
                  )
               );
               this.fix = Fix.WAIT;
               this.serverHoldSince = System.currentTimeMillis();
               return 288;
            }
         }

         boolean lands = this.landsOnRecorded(minecraft, self);
         if (this.fixAim == null || !lands) {
            Vec3 feet = self.position();
            Aim found = Etherwarps.aimAtVisible(minecraft.level, feet, this.serverHoldTarget);
            this.fixAim = found != null ? found : Etherwarps.aimAt(feet, this.serverHoldTarget);
         }

         this.look(self, this.fixAim.yaw(), this.fixAim.pitch());
         lands = this.landsOnRecorded(minecraft, self);
         if (!lands
            && this.lastTurn < 0.5F
            && this.fixCrouchTicks >= 4
            && RotationUtils.angleBetween(self.getYRot(), self.getXRot(), this.fixAim.yaw(), this.fixAim.pitch()) < 1.0F) {
            float[] nudge = this.nudgeOntoRecorded(minecraft, self, 0.5F);
            if (nudge != null) {
               self.setYRot(self.getYRot() + nudge[0]);
               self.setXRot(Mth.clamp(self.getXRot() + nudge[1], -90.0F, 90.0F));
               this.stopLooking();
               lands = true;
            }

            Logger.info(
               "legit routes: warp put right at "
                  + this.serverHoldTarget.toShortString()
                  + " from a settled aim, "
                  + (nudge == null ? "nothing lands from here" : String.format(Locale.ROOT, "turned %.1f,%.1f", nudge[0], nudge[1]))
            );
            this.fix = Fix.WAIT;
            this.serverHoldSince = System.currentTimeMillis();
            return 288;
         } else if ((!lands || !(this.lastTurn < 2.5F) || this.fixCrouchTicks < 2) && ++this.fixTicks <= 60) {
            return 32;
         } else {
            Logger.info("legit routes: warp put right at " + this.serverHoldTarget.toShortString() + ", lands=" + lands);
            this.fix = Fix.WAIT;
            this.serverHoldSince = System.currentTimeMillis();
            return 288;
         }
      }
   }

   private boolean realign(Minecraft minecraft, LocalPlayer self) {
      int resume = this.serverHoldRing == null ? this.frameAt : Math.max(this.frameAt, this.serverHoldAnswerFrame);
      Frame at = this.serverHoldRing != null && resume - 1 >= 0
         ? (Frame)this.serverHoldRing.frames().get(Math.min(resume, this.serverHoldRing.frames().size()) - 1)
         : this.serverHoldFrame;
      this.releaseMove(minecraft);
      this.releaseCrouch(minecraft);
      this.look(self, at.yaw(), at.pitch());
      boolean back = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), at.yaw(), at.pitch()) < 1.5F && this.lastTurn < 1.0F;
      if (!back && ++this.fixTicks <= 60) {
         this.lastFrame = this.frame;
         this.frame = new Frame(this.frame.yaw(), this.frame.pitch(), 0, this.frame.item());
         return true;
      } else {
         this.stopLooking();
         Logger.info("legit routes: back on the recording's heading, back=" + back);
         this.fix = null;
         this.serverHold = null;
         this.retryStep = -1;
         this.frameAt = resume;
         this.headingDebt = true;
         this.frame = new Frame(at.yaw(), at.pitch(), 0, at.item());
         this.lastFrame = this.frame;
         return false;
      }
   }

   private boolean teleported(LocalPlayer self) {
      Vec3 now = self.position();
      if (this.serverHoldLast != null && now.distanceTo(this.serverHoldLast) > 2.0
         || !this.serverHoldJumped && this.serverHoldTarget != null && !this.serverHoldArmedOnTarget && onLanding(self, this.serverHoldTarget)) {
         this.serverHoldJumped = true;
         this.jumpedThisTick = true;
      }

      this.serverHoldLast = now;
      return this.serverHoldJumped;
   }

   private boolean landedSettled(LocalPlayer self) {
      if (this.jumpedThisTick) {
         this.jumpedThisTick = false;
         this.groundedSinceLanding = 0;
         return false;
      } else {
         this.groundedSinceLanding = self.onGround() ? this.groundedSinceLanding + 1 : 0;
         return this.groundedSinceLanding >= 1;
      }
   }

   private boolean settle(Minecraft minecraft, LocalPlayer self, Vec3 target) {
      double dx = target.x - self.getX();
      double dz = target.z - self.getZ();
      double distance = Math.hypot(dx, dz);
      Vec3 velocity = self.getDeltaMovement();
      double speed = Math.hypot(velocity.x, velocity.z);
      if (distance < 0.03 && speed < 0.003) {
         return true;
      } else {
         this.holdCrouch(minecraft);
         double towards = distance < 1.0E-6 ? 0.0 : (velocity.x * dx + velocity.z * dz) / distance;
         boolean coasts = towards / 0.45399999999999996 >= distance - 0.015;
         double yaw = Math.toRadians(self.getYRot());
         double forward = -Math.sin(yaw) * dx + Math.cos(yaw) * dz;
         double left = Math.cos(yaw) * dx + Math.sin(yaw) * dz;
         boolean go = !coasts && distance >= 0.03;
         boolean brake = coasts && towards > 0.01;
         double gate = Math.max(0.015, distance * 0.38);
         int f = Math.abs(forward) < gate ? 0 : (forward > 0.0 ? 1 : -1);
         int l = Math.abs(left) < gate ? 0 : (left > 0.0 ? 1 : -1);
         if (brake) {
            f = -f;
            l = -l;
         } else if (!go) {
            f = 0;
            l = 0;
         }

         this.pressSettleKeys(minecraft, f, l);
         return false;
      }
   }

   private void pressSettleKeys(Minecraft minecraft, int f, int l) {
      minecraft.options.keyUp.setDown(f > 0);
      minecraft.options.keyDown.setDown(f < 0);
      minecraft.options.keyLeft.setDown(l > 0);
      minecraft.options.keyRight.setDown(l < 0);
      minecraft.options.keySprint.setDown(false);
      this.moveHeld = true;
   }

   private boolean crouchCatchUp(Minecraft minecraft, LocalPlayer self, LegitRing ring) {
      if (this.frameAt >= 2 && this.frameAt < ring.frames().size()) {
         boolean crouched = ((Frame)ring.frames().get(this.frameAt - 1)).has(32);
         boolean steady = ((Frame)ring.frames().get(this.frameAt - 2)).has(32) == crouched;
         int walk = 31;
         boolean stands = (((Frame)ring.frames().get(this.frameAt)).keys() & walk) == 0 && self.onGround();
         boolean ours = this.shiftWas == crouched && this.shiftRun >= (stands ? 1 : 2);
         if (steady && !ours && this.crouchCatchUpTicks < 3) {
            this.crouchCatchUpTicks++;
            this.releaseMove(minecraft);
            if (crouched) {
               this.holdCrouch(minecraft);
            } else {
               this.releaseCrouch(minecraft);
            }

            return true;
         } else {
            this.crouchCatchUpTicks = 0;
            return false;
         }
      } else {
         this.crouchCatchUpTicks = 0;
         return false;
      }
   }

   private static boolean landsInAir(LegitRing ring, int landing) {
      List<Vec3> path = ring.path();
      return path.size() == ring.frames().size() && landing > 0 && landing + 1 < path.size()
         ? Math.abs(((Vec3)path.get(landing + 1)).y - ((Vec3)path.get(landing)).y) > 0.06
         : false;
   }

   private static int answerFrame(LegitRing ring, int click, ServerHold kind) {
      int frames = ring.frames().size();
      if (kind == ServerHold.WARP) {
         List<Vec3> path = ring.path();

         for (int i = click; i < Math.min(click + 40, path.size() - 1); i++) {
            if (((Vec3)path.get(i + 1)).distanceTo((Vec3)path.get(i)) > 2.0) {
               return Math.min(frames, i + 1);
            }
         }
      }

      int delay = ((Frame)ring.frames().get(click)).answerDelay();
      return Math.min(frames, click + Math.max(1, delay));
   }

   private boolean landsOnRecorded(Minecraft minecraft, LocalPlayer self) {
      BlockPos stand = Etherwarps.support(minecraft.level, Etherwarps.hit(minecraft.level, Etherwarps.eyeAt(self.position()), self.getYRot(), self.getXRot()));
      return stand != null && stand.equals(Etherwarps.support(minecraft.level, this.serverHoldTarget));
   }

   private float[] nudgeOntoRecorded(Minecraft minecraft, LocalPlayer self, float grain) {
      BlockPos want = Etherwarps.support(minecraft.level, this.serverHoldTarget);
      if (want == null) {
         return null;
      } else {
         Vec3 eye = Etherwarps.eyeAt(self.position());
         float step = Math.max(0.001F, RotationUtils.gcd());
         float yaw = self.getYRot();
         float pitch = self.getXRot();

         for (float radius = grain; radius <= 12.0F; radius += grain) {
            int spokes = Math.max(8, (int)Math.ceil((Math.PI * 2) * radius / grain));
            float[] best = null;
            int bestRoom = -1;

            for (int i = 0; i < spokes; i++) {
               double angle = (Math.PI * 2) * i / spokes;
               float dyaw = Math.round((float)(radius * Math.cos(angle)) / step) * step;
               float dpitch = Math.round((float)(radius * Math.sin(angle)) / step) * step;
               float p = pitch + dpitch;
               if (!(p < -90.0F) && !(p > 90.0F) && warpsTo(minecraft, eye, yaw + dyaw, p, want)) {
                  int room = (warpsTo(minecraft, eye, yaw + dyaw - step, p, want) ? 1 : 0)
                     + (warpsTo(minecraft, eye, yaw + dyaw + step, p, want) ? 1 : 0)
                     + (warpsTo(minecraft, eye, yaw + dyaw, Math.max(-90.0F, p - step), want) ? 1 : 0)
                     + (warpsTo(minecraft, eye, yaw + dyaw, Math.min(90.0F, p + step), want) ? 1 : 0);
                  if (room > bestRoom) {
                     bestRoom = room;
                     best = new float[]{dyaw, dpitch};
                  }
               }
            }

            if (best != null) {
               return best;
            }
         }

         return null;
      }
   }

   private static boolean warpsTo(Minecraft minecraft, Vec3 eye, float yaw, float pitch, BlockPos want) {
      return want.equals(Etherwarps.support(minecraft.level, Etherwarps.hit(minecraft.level, eye, yaw, pitch)));
   }

   private void payDebtWhileHeld(LocalPlayer self) {
      if (this.headingDebt && this.frame != null) {
         float step = Math.max(0.001F, RotationUtils.gcd());
         float yawLeft = RotationUtils.wrapDegrees(this.frame.yaw() - self.getYRot());
         float pitchLeft = this.frame.pitch() - self.getXRot();
         if (Math.abs(yawLeft) < step && Math.abs(pitchLeft) < step) {
            this.headingDebt = false;
         } else {
            self.setYRot(self.getYRot() + Math.signum(yawLeft) * Math.round(Math.min(Math.abs(yawLeft), 8.0F) / step) * step);
            self.setXRot(Mth.clamp(self.getXRot() + Math.signum(pitchLeft) * Math.round(Math.min(Math.abs(pitchLeft), 8.0F) / step) * step, -90.0F, 90.0F));
         }
      }
   }

   private static BlockPos warpTarget(Minecraft minecraft, LegitRing ring, int index) {
      List<Vec3> path = ring.path();

      for (int i = index; i < Math.min(index + 40, path.size() - 1); i++) {
         if (((Vec3)path.get(i + 1)).distanceTo((Vec3)path.get(i)) > 2.0) {
            Vec3 landed = (Vec3)path.get(i + 1);
            BlockPos under = BlockPos.containing(landed.x, landed.y - 0.5, landed.z);
            if (minecraft.level == null) {
               return under;
            }

            Frame click = (Frame)ring.frames().get(index);
            Vec3 from = index > 0 ? (Vec3)path.get(index - 1) : ring.centre();
            BlockPos aimed = Etherwarps.support(minecraft.level, Etherwarps.hit(minecraft.level, Etherwarps.eyeAt(from), click.yaw(), click.pitch()));
            if (aimed != null
               && Math.abs(aimed.getX() + 0.5 - landed.x) <= 1.0
               && Math.abs(aimed.getZ() + 0.5 - landed.z) <= 1.0
               && Math.abs(aimed.getY() + 1 - landed.y) <= 1.5) {
               return aimed;
            }

            return under.equals(Etherwarps.support(minecraft.level, under)) ? under : null;
         }
      }

      return null;
   }

   private static boolean onLanding(LocalPlayer self, BlockPos target) {
      Vec3 feet = self.position();
      ClientLevel level = Minecraft.getInstance().level;
      double height = 1.0;
      if (level != null) {
         VoxelShape shape = level.getBlockState(target).getCollisionShape(level, target);
         height = shape.isEmpty() ? 1.0 : shape.max(Axis.Y);
      }

      double top = target.getY() + height;
      return Mth.floor(feet.x) == target.getX() && Mth.floor(feet.z) == target.getZ() && feet.y >= top + 0.03 && feet.y <= top + 0.1;
   }

   private int retryKeys(Frame source, int step) {
      int crouch = source.keys() & 32;
      if (crouch != 0 && step < 2) {
         return crouch;
      } else {
         return (crouch != 0 ? step != 2 : step != 0) ? -1 : crouch | 256;
      }
   }

   public void blockChanged(BlockPos pos, BlockState old, BlockState now, Vec3 player) {
      if (now.isAir() && player != null && !(Vec3.atCenterOf(pos).distanceTo(player) > 8.0)) {
         if (!old.isAir()) {
            this.lastBlockGoneNanos = System.nanoTime();
         }
      }
   }

   private static Wait waitAt(LegitRing ring, int frame) {
      for (Wait wait : ring.waits()) {
         if (wait.frame() == frame) {
            return wait;
         }
      }

      return null;
   }

   private static boolean clicks(Frame frame) {
      return frame != null && (frame.keys() & 384) != 0;
   }

   private boolean holdForSecrets(Minecraft minecraft, LegitRing ring) {
      Wait wait = this.holding;
      Frame at = (Frame)ring.frames().get(Math.min(wait.frame(), ring.frames().size() - 1));
      Frame back = (Frame)ring.frames().get(Math.min(Math.max(wait.frame(), this.frameAt - 1), ring.frames().size() - 1));
      LocalPlayer self = minecraft.player;
      if (!this.secretFix && !this.secretRealign && self != null && wait.clicks() > 0 && this.fixedAtOnce != wait && clicks(at)) {
         BlockPos dead = crouchedClickSecret(minecraft, self, at);
         if (dead != null && !this.taken(minecraft, dead)) {
            this.fixedAtOnce = wait;
            Logger.info("legit routes: secret click at " + dead.toShortString() + " was crouched with an item in the hand, putting it right at once");
            this.startSecretFix(self, dead, at);
            return true;
         }
      }

      boolean met = this.secretsSince(this.holdSince, wait.clicks(), wait.bats(), wait.pickups(), this.holdStartedAt, !this.holdSaid);
      BlockPos unanswered = met && wait.clicks() > 0 ? this.unansweredClick(minecraft, this.holdSince) : null;
      boolean inFlight = false;
      this.secretPass = false;
      if (unanswered != null) {
         long since = Math.max(this.holdStartedAt, this.lastUseAt);
         if (System.currentTimeMillis() - since < secretAnswerMs()) {
            met = false;
            inFlight = true;
         } else {
            if (!this.secretFix && !this.secretRealign && self != null) {
               Logger.info("legit routes: secret click at " + unanswered.toShortString() + " never answered, putting it right");
               SecretSignals.retract(unanswered);
               this.startSecretFix(self, unanswered, at);
               return true;
            }

            met = false;
         }
      }

      if (!this.secretRealign && (!met || !this.secretFix)) {
         if (met) {
            return false;
         } else {
            this.holdSaid = this.holdSaid | System.currentTimeMillis() - this.holdStartedAt > 5000L;
            if (inFlight && !this.secretFix && self != null && this.frame != null && this.mayPlayOn(self, ring, unanswered)) {
               this.secretPass = true;
               return false;
            } else {
               return this.holdAtWait(minecraft, self, ring, at, back);
            }
         }
      } else {
         return this.realignAfterSecret(minecraft, self, back);
      }
   }

   private static BlockPos crouchedClickSecret(Minecraft minecraft, LocalPlayer self, Frame click) {
      if (click != null && click.has(256) && click.has(32)) {
         Item item = click.item();
         if (item == Item.BREAKER || item == Item.OTHER && !self.getMainHandItem().isEmpty()) {
            BlockPos secret = secretAlong(minecraft, self, click);
            if (secret == null) {
               return null;
            } else {
               Block block = minecraft.level.getBlockState(secret).getBlock();
               return !(block instanceof ChestBlock) && !(block instanceof TrappedChestBlock) && !(block instanceof LeverBlock) ? null : secret;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private boolean holdAtWait(Minecraft minecraft, LocalPlayer self, LegitRing ring, Frame at, Frame back) {
      this.releaseMove(minecraft);
      if (this.secretFix && self != null && minecraft.options.keyShift.isDown() && Math.hypot(self.getDeltaMovement().x, self.getDeltaMovement().z) > 0.003) {
         this.holdCrouch(minecraft);
         this.lastFrame = this.frame;
         this.frame = new Frame(
            this.lastFrame != null ? this.lastFrame.yaw() : at.yaw(), this.lastFrame != null ? this.lastFrame.pitch() : at.pitch(), 0, at.item()
         );
         return true;
      } else if (this.secretFix) {
         this.releaseCrouch(minecraft);
         this.lastFrame = this.frame;
         return this.fixSecretInWait(minecraft, self, at, back);
      } else {
         this.crouchAsRecorded(minecraft, back);
         this.lastFrame = this.frame;
         long now = System.currentTimeMillis();
         boolean repeat = clicks(at);
         if (repeat && this.repeatClickAt == 0L && clicks(this.lastFrame)) {
            this.repeatClickAt = now;
         }

         Boolean putRight = this.repeatUnanswered(minecraft, self, at, repeat, now);
         if (putRight != null) {
            return putRight;
         } else {
            if (repeat && now - this.repeatClickAt >= serverWaitMs() && !clicks(this.lastFrame)) {
               this.frame = new Frame(at.yaw(), at.pitch(), at.keys() & 384, at.item());
               this.crouchAsRecorded(minecraft, at);
               this.repeatClickAt = now;
            } else {
               this.frame = new Frame(at.yaw(), at.pitch(), 0, at.item());
            }

            if (this.lastFrame != null) {
               this.frame = new Frame(this.lastFrame.yaw(), this.lastFrame.pitch(), this.frame.keys(), this.frame.item());
            }

            return true;
         }
      }
   }

   private boolean fixSecretInWait(Minecraft minecraft, LocalPlayer self, Frame at, Frame back) {
      if (this.secret != null && !this.taken(minecraft, this.secret)) {
         this.secrets(minecraft, self, null, null);
         this.frame = new Frame(
            this.lastFrame != null ? this.lastFrame.yaw() : at.yaw(), this.lastFrame != null ? this.lastFrame.pitch() : at.pitch(), 0, at.item()
         );
         return true;
      } else {
         return this.realignAfterSecret(minecraft, self, back);
      }
   }

   private Boolean repeatUnanswered(Minecraft minecraft, LocalPlayer self, Frame at, boolean repeat, long now) {
      if (repeat && this.repeatClickAt != 0L && now - this.repeatClickAt >= serverWaitMs() && self != null) {
         BlockPos found = secretAlong(minecraft, self, at);
         if (found != null && SecretSignals.isSpent(found)) {
            Logger.info("legit routes: the wait's secret at " + found.toShortString() + " is taken already, going on");
            return Boolean.FALSE;
         } else if (found != null && !this.taken(minecraft, found)) {
            Logger.info("legit routes: secret click not answered, putting it right at " + found.toShortString());
            this.startSecretFix(self, found, at);
            return Boolean.TRUE;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static long secretAnswerMs() {
      return Math.max(serverWaitMs(), 1200L);
   }

   private boolean mayPlayOn(LocalPlayer self, LegitRing ring, BlockPos secret) {
      if (this.frameAt < ring.frames().size() && waitAt(ring, this.frameAt) == null) {
         Frame next = (Frame)ring.frames().get(this.frameAt);
         return (next.keys() & 256) == 0 && next.item() == this.frame.item() ? self.getEyePosition().distanceTo(secret.getCenter()) < 4.0 : false;
      } else {
         return false;
      }
   }

   private boolean turnAhead(LocalPlayer self, LegitRing ring) {
      if (this.frameAt < ring.frames().size() && waitAt(ring, this.frameAt) == null) {
         Frame next = (Frame)ring.frames().get(this.frameAt);
         int busy = 415;
         if ((next.keys() & busy) == 0 && next.item() == this.frame.item()) {
            this.frameAt++;
            this.playedThisTick = this.frameAt - 1;
            float dyaw = RotationUtils.wrapDegrees(next.yaw() - this.frame.yaw());
            float dpitch = next.pitch() - this.frame.pitch();
            self.setYRot(self.getYRot() + dyaw);
            self.setXRot(Mth.clamp(self.getXRot() + dpitch, -90.0F, 90.0F));
            this.lastFrame = this.frame;
            this.frame = new Frame(next.yaw(), next.pitch(), 0, next.item());
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void startSecretFix(LocalPlayer self, BlockPos target, Frame at) {
      this.secretFix = true;
      this.secretFixSlot = self.getInventory().getSelectedSlot();
      this.secret = target;
      this.secrets.clear();
      this.secretStart = System.currentTimeMillis();
      this.phaseStart = this.secretStart;
      this.clicks = 0;
      this.clickedAt = 0L;
      this.clickedChest = false;
      this.blocker = null;
      this.frame = new Frame(
         this.lastFrame != null ? this.lastFrame.yaw() : at.yaw(), this.lastFrame != null ? this.lastFrame.pitch() : at.pitch(), 0, at.item()
      );
   }

   private BlockPos unansweredClick(Minecraft minecraft, long since) {
      for (BlockPos pos : SecretSignals.clickedSince(since)) {
         if (SecretSignals.answeredAt(pos) < since
            && !SecretSignals.isSpent(pos)
            && !this.takenBefore.containsKey(pos)
            && !minecraft.level.getBlockState(pos).isAir()) {
            return pos;
         }
      }

      return null;
   }

   private boolean realignAfterSecret(Minecraft minecraft, LocalPlayer self, Frame at) {
      if (!this.secretRealign) {
         this.secretRealign = true;
         this.secretRealignTicks = 0;
         this.secret = null;
         this.blocker = null;
         this.releaseAttack(minecraft);
         if (this.secretFixSlot >= 0 && self != null) {
            self.getInventory().setSelectedSlot(this.secretFixSlot);
         }
      }

      this.releaseMove(minecraft);
      this.crouchAsRecorded(minecraft, at);
      this.look(self, at.yaw(), at.pitch());
      boolean back = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), at.yaw(), at.pitch()) < 1.5F && this.lastTurn < 1.0F;
      this.lastFrame = this.frame;
      if (!back && ++this.secretRealignTicks <= 60) {
         this.frame = new Frame(this.frame != null ? this.frame.yaw() : at.yaw(), this.frame != null ? this.frame.pitch() : at.pitch(), 0, at.item());
         return true;
      } else {
         this.stopLooking();
         Logger.info("legit routes: secret put right, back on the recording's heading, back=" + back);
         this.secretFix = false;
         this.secretRealign = false;
         this.secretFixSlot = -1;
         this.headingDebt = true;
         this.crouchCatchUpTicks = 3;
         this.frame = new Frame(at.yaw(), at.pitch(), 0, at.item());
         this.lastFrame = this.frame;
         return false;
      }
   }

   private static BlockPos secretAlong(Minecraft minecraft, LocalPlayer self, Frame at) {
      Vec3 eye = self.getEyePosition();
      Vec3 step = Vec3.directionFromRotation(at.pitch(), at.yaw()).scale(0.1);
      Vec3 point = eye;
      MutableBlockPos cell = new MutableBlockPos();

      for (int i = 0; i < 60; i++) {
         point = point.add(step);
         cell.set(Mth.floor(point.x), Mth.floor(point.y), Mth.floor(point.z));
         BlockState state = minecraft.level.getBlockState(cell);
         Block block = state.getBlock();
         if (block instanceof ChestBlock
            || block instanceof TrappedChestBlock
            || block instanceof LeverBlock
            || block instanceof AbstractSkullBlock && Secrets.isSecretHead(cell)) {
            return cell.immutable();
         }
      }

      return null;
   }

   private void endReplay(Minecraft minecraft) {
      this.crouchCatchUpTicks = 0;
      this.secretFix = false;
      this.secretRealign = false;
      this.fix = null;
      this.releaseMove(minecraft);
      this.releaseCrouch(minecraft);
      this.releaseAttack(minecraft);
      this.frame = null;
      this.lastFrame = null;
      SmoothView.set(false);
   }

   public static Item itemOf(LocalPlayer self) {
      ItemStack held = self.getMainHandItem();
      if (EtherwarpHandler.isWand(held)) {
         return Item.WAND;
      } else {
         String id = ItemTags.skyblockId(held);
         String name = held.getHoverName().getString().toLowerCase(Locale.ROOT);
         if ((id == null || !id.contains("DUNGEONBREAKER")) && !name.contains("dungeonbreaker")) {
            if ((id == null || !id.contains("SUPERBOOM_TNT")) && !name.contains("boom tnt")) {
               for (String blade : WITHER_BLADES) {
                  if (name.contains(blade)) {
                     return Item.HYPERION;
                  }
               }

               return name.contains("Spirit Sceptre".toLowerCase(Locale.ROOT)) ? Item.SCEPTRE : Item.OTHER;
            } else {
               return Item.BOOM;
            }
         } else {
            return Item.BREAKER;
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Integer slotOf(LocalPlayer self, Item item) {
      return switch (1.$SwitchMap$com$notmeower$client$autoroute$legit$LegitRing$Item[item.ordinal()]) {
         case 1 -> EtherwarpHandler.wandSlot(self);
         case 2 -> breakerSlot(self);
         case 3 -> {
            Integer found = null;

            for (String blade : WITHER_BLADES) {
               found = found != null ? found : Hotbar.slotOf(self, blade);
            }

            yield found;
         }
         case 4 -> Hotbar.slotOf(self, "Spirit Sceptre");
         case 5 -> {
            Integer slot = Hotbar.slotOfId(self, "SUPERBOOM_TNT");
            yield slot != null ? slot : Hotbar.slotOf(self, "boom tnt");
         }
         case 6 -> null;
         default -> throw new MatchException(null, null);
      };
   }

   private void walk(Minecraft minecraft, LocalPlayer self, Tuning tuning, List<Placed> placed) {
      if (this.walkTo != null) {
         this.walkTicks++;
         double across = Math.hypot(this.walkTo.x - self.getX(), this.walkTo.z - self.getZ());
         if (!(across < 1.0) && this.walkTicks <= 400) {
            Vec3 steer = this.steerPoint(self, placed);
            float wanted = (float)Math.toDegrees(Math.atan2(steer.z - self.getZ(), steer.x - self.getX())) - 90.0F;
            if (this.walkSilent) {
               this.press(minecraft, RotationUtils.wrapDegrees(wanted - self.getYRot()), false);
            } else {
               if (this.active == null || this.phase == Phase.REACT) {
                  this.look(minecraft, self, new Vec3(this.walkTo.x, self.getEyeY() - 0.4, this.walkTo.z));
               }

               float off = RotationUtils.wrapDegrees(wanted - self.getYRot());
               if (this.moveHeld || !(Math.abs(off) > 30.0F) || this.active != null && this.phase != Phase.REACT) {
                  this.press(minecraft, off, tuning.sprint());
               }
            }
         } else {
            this.endWalk(minecraft);
            if (this.active == null) {
               this.stopLooking();
            }
         }
      }
   }

   private Vec3 steerPoint(LocalPlayer self, List<Placed> placed) {
      LegitRing next = this.next(placed);
      if (next == null) {
         return this.walkTo;
      } else {
         Vec3 centre = next.centre();
         double toRing = Math.hypot(centre.x - self.getX(), centre.z - self.getZ());
         double toEnd = Math.hypot(this.walkTo.x - self.getX(), this.walkTo.z - self.getZ());
         if (!(toRing < 0.05) && !(toRing > toEnd + 1.0)) {
            float ringBearing = (float)Math.toDegrees(Math.atan2(centre.z - self.getZ(), centre.x - self.getX()));
            float endBearing = (float)Math.toDegrees(Math.atan2(this.walkTo.z - self.getZ(), this.walkTo.x - self.getX()));
            return Math.abs(RotationUtils.wrapDegrees(ringBearing - endBearing)) <= 60.0F ? centre : this.walkTo;
         } else {
            return this.walkTo;
         }
      }
   }

   private void press(Minecraft minecraft, float off, boolean sprint) {
      boolean forward = Math.abs(off) < 67.5F;
      boolean back = Math.abs(off) > 112.5F;
      boolean right = off > 22.5F && off < 157.5F;
      boolean left = off < -22.5F && off > -157.5F;
      minecraft.options.keyUp.setDown(forward);
      minecraft.options.keyDown.setDown(back);
      minecraft.options.keyLeft.setDown(left);
      minecraft.options.keyRight.setDown(right);
      minecraft.options.keySprint.setDown(sprint && forward);
      this.moveHeld = true;
   }

   private void endWalk(Minecraft minecraft) {
      this.walkTo = null;
      this.walkSilent = false;
      this.walkSpeed = -1;
      this.walkHuman = -1;
      this.releaseMove(minecraft);
   }

   public void keybinds(Minecraft minecraft, LocalPlayer self) {
      if (minecraft.screen != null && !(minecraft.screen instanceof ChatScreen)) {
         this.releaseAttack(minecraft);
      } else {
         BlockPos under = minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK ? hit.getBlockPos() : null;
         if (this.phase == Phase.REPLAY && this.frame != null && !this.secretFix) {
            this.replayClicks(minecraft, under);
         } else {
            this.holdBreakAttack(minecraft, under);
            if (this.useWanted) {
               this.useWanted = false;
               if (((AccessorMinecraft)minecraft).ashfall$rightClickDelay() <= 0 && !self.isUsingItem()) {
                  if (this.phase == Phase.WARP_AIM) {
                     this.warpClick(minecraft, self);
                  } else if (this.phase == Phase.AOTV_AIM || this.phase == Phase.BAT_AIM) {
                     this.aimedClick(minecraft, self);
                  } else if (this.phase == Phase.BOOM && !this.boomed) {
                     this.boomClick(minecraft, under);
                  } else {
                     if ((this.phase == Phase.SECRETS || this.secretFix) && this.useOn != null && this.useOn.equals(this.secret)) {
                        this.secretClick(minecraft, under);
                     }
                  }
               }
            }
         }
      }
   }

   private void replayClicks(Minecraft minecraft, BlockPos under) {
      boolean attack = this.frame.has(128);
      boolean pressed = attack && (this.lastFrame == null || !this.lastFrame.has(128));
      minecraft.options.keyAttack.setDown(attack);
      this.attackHeld = attack;
      HitResult pick = minecraft.hitResult;
      List<Frame> frames = this.active != null ? this.active.world().frames() : List.of();
      if (pressed && (pick == null || pick.getType() == Type.MISS) && this.frameAt < frames.size() && ((Frame)frames.get(this.frameAt)).has(128)) {
         pressed = false;
      }

      if (pressed) {
         ownAttack(minecraft);
      }

      if (this.frame.has(256)) {
         this.lastUseBlock = under;
         this.lastUseAt = System.currentTimeMillis();
         ZeroPingEtherwarpModule.legitClick(minecraft);
         this.clickedAt = System.currentTimeMillis();
         this.closeIn = 3 + this.random.nextInt(5);
      }
   }

   private void holdBreakAttack(Minecraft minecraft, BlockPos under) {
      BlockPos breakTarget = this.phase == Phase.DESTROY ? this.breaking : this.blocker;
      boolean onBreak = under != null && breakTarget != null && (under.equals(breakTarget) || this.phase == Phase.DESTROY && this.breakable.contains(under));
      if (onBreak && (this.phase == Phase.DESTROY || this.phase == Phase.SECRETS || this.secretFix)) {
         if (!this.attackHeld) {
            this.attackHeld = true;
            minecraft.options.keyAttack.setDown(true);
            ownAttack(minecraft);
         } else {
            minecraft.options.keyAttack.setDown(true);
         }
      } else if (this.attackHeld) {
         this.releaseAttack(minecraft);
      }
   }

   private void warpClick(Minecraft minecraft, LocalPlayer self) {
      Aim now = new Aim(self.getYRot(), self.getXRot());
      boolean lands = Etherwarps.lands(minecraft.level, self.position(), this.active.world().target(), now);
      if (lands && !(this.lastTurn > 2.5F)) {
         if (this.onTargetTicks++ >= this.settleTicks) {
            this.warpFrom = self.position();
            ZeroPingEtherwarpModule.legitClick(minecraft);
            this.wait = 1 + this.random.nextInt(3);
            this.enter(Phase.WARP_FLIGHT);
         }
      } else {
         this.onTargetTicks = 0;
      }
   }

   private void aimedClick(Minecraft minecraft, LocalPlayer self) {
      float[] to = this.phase == Phase.AOTV_AIM ? new float[]{this.active.world().yaw(), this.active.world().pitch()} : this.batAim(minecraft, self);
      float within = this.phase == Phase.AOTV_AIM ? 1.0F : 3.0F;
      if (to != null && !(RotationUtils.angleBetween(self.getYRot(), self.getXRot(), to[0], to[1]) > within) && !(this.lastTurn > 2.5F)) {
         if (this.onTargetTicks++ >= this.settleTicks) {
            ZeroPingEtherwarpModule.legitClick(minecraft);
            if (this.phase == Phase.AOTV_AIM) {
               this.warpFrom = self.position();
               this.wait = 1 + this.random.nextInt(2);
               this.enter(Phase.WARP_FLIGHT);
            } else {
               this.batClicks++;
               this.enter(Phase.BAT_AFTER);
            }
         }
      } else {
         this.onTargetTicks = 0;
      }
   }

   private void boomClick(Minecraft minecraft, BlockPos under) {
      if (this.boomAt.equals(under) && !(this.lastTurn > 3.0F)) {
         if (this.onTargetTicks++ >= this.settleTicks) {
            ownAttack(minecraft);
            this.boomed = true;
            this.phaseTicks = 0;
         }
      } else {
         this.onTargetTicks = 0;
      }
   }

   private void secretClick(Minecraft minecraft, BlockPos under) {
      if (this.useOn.equals(under) && !(this.lastTurn > 3.0F)) {
         BlockState state = minecraft.level.getBlockState(this.useOn);
         SecretSignals.attempted(this.useOn, state);
         this.lastUseBlock = this.useOn;
         this.lastUseAt = System.currentTimeMillis();
         this.clickedChest = state.getBlock() instanceof ChestBlock || state.getBlock() instanceof TrappedChestBlock;
         ZeroPingEtherwarpModule.legitClick(minecraft);
         this.clickedAt = System.currentTimeMillis();
         this.clicks++;
         if (this.clickedChest) {
            this.closeIn = 3 + this.random.nextInt(5);
         }
      }
   }

   private static void ownAttack(Minecraft minecraft) {
      ownClick = true;

      try {
         ((AccessorMinecraft)minecraft).ashfall$startAttack();
      } finally {
         ownClick = false;
      }
   }

   private void look(Minecraft minecraft, LocalPlayer self, Vec3 point) {
      float[] to = RotationUtils.look(self.getEyePosition(), point);
      this.look(self, to[0], to[1]);
   }

   private void look(LocalPlayer self, float yaw, float pitch) {
      if (Float.isNaN(this.aimYaw) || RotationUtils.angleBetween(this.aimYaw, this.aimPitch, yaw, pitch) > 5.0F) {
         this.pastYaw = Float.NaN;
         float distance = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), yaw, pitch);
         if (distance > 25.0F && this.random.nextFloat() < 0.4F * this.human / 0.8F) {
            float past = Math.min(4.0F * this.human / 0.8F, distance * (0.03F + this.random.nextFloat() * 0.04F) * this.human / 0.8F);
            float dyaw = RotationUtils.wrapDegrees(yaw - self.getYRot());
            float dpitch = pitch - self.getXRot();
            float length = (float)Math.hypot(dyaw, dpitch);
            this.pastYaw = yaw + dyaw / length * past;
            this.pastPitch = Mth.clamp(pitch + dpitch / length * past, -90.0F, 90.0F);
         }
      }

      this.aimYaw = yaw;
      this.aimPitch = pitch;
   }

   private void applyAim(LocalPlayer self) {
      if (!Float.isNaN(this.aimYaw)) {
         float yaw = this.aimYaw;
         float pitch = this.aimPitch;
         if (!Float.isNaN(this.pastYaw)) {
            if (RotationUtils.angleBetween(self.getYRot(), self.getXRot(), this.pastYaw, this.pastPitch) < 1.5F) {
               this.pastYaw = Float.NaN;
            } else {
               yaw = this.pastYaw;
               pitch = this.pastPitch;
            }
         }

         HumanAim.to(RotationUtils.continuous(self, yaw), pitch);
         PathAim.ceiling(this.aimCeiling);
         this.aimOwned = true;
      }
   }

   private void stopLooking() {
      this.aimYaw = Float.NaN;
      this.pastYaw = Float.NaN;
      this.aimPoint = null;
      this.aimPointFor = null;
      if (this.aimOwned) {
         HumanAim.release();
         this.aimOwned = false;
      }
   }

   private Vec3 pointOn(Minecraft minecraft, BlockPos pos, Vec3 eye) {
      if (pos.equals(this.aimPointFor) && this.aimPoint != null) {
         return this.aimPoint;
      } else {
         AABB box = HitVectors.blockAABB(minecraft.level, pos);
         Vec3 centre = box.getCenter();
         double spread = 0.6 * this.human;
         double sx = box.getXsize() * spread;
         double sy = box.getYsize() * spread;
         double sz = box.getZsize() * spread;
         this.aimPoint = centre.add((this.random.nextDouble() - 0.5) * sx, (this.random.nextDouble() - 0.5) * sy, (this.random.nextDouble() - 0.5) * sz);
         this.aimPointFor = pos;
         return this.aimPoint;
      }
   }

   private BlockPos nearestByAngle(LocalPlayer self, List<BlockPos> blocks) {
      Vec3 eye = self.getEyePosition();
      BlockPos best = null;
      float bestAngle = Float.MAX_VALUE;

      for (BlockPos pos : blocks) {
         float[] to = RotationUtils.look(eye, Vec3.atCenterOf(pos));
         float angle = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), to[0], to[1]);
         if (angle < bestAngle) {
            bestAngle = angle;
            best = pos;
         }
      }

      return best;
   }

   private static BlockPos inTheWay(Minecraft minecraft, LocalPlayer self, Vec3 eye, Vec3 point, BlockPos secret) {
      BlockHitResult hit = minecraft.level.clip(new ClipContext(eye, point, net.minecraft.world.level.ClipContext.Block.OUTLINE, Fluid.NONE, self));
      return hit.getType() == Type.BLOCK && !hit.getBlockPos().equals(secret) ? hit.getBlockPos() : null;
   }

   private static boolean breakableByHand(Minecraft minecraft, BlockPos pos) {
      return minecraft.level.getBlockState(pos).getDestroySpeed(minecraft.level, pos) >= 0.0F;
   }

   private static Integer breakerSlot(LocalPlayer self) {
      Integer slot = Hotbar.slotOfId(self, "DUNGEONBREAKER");
      return slot != null ? slot : Hotbar.slotOf(self, "Dungeonbreaker");
   }

   private int reactionTicks(Tuning tuning) {
      double ms = tuning.reactionMs() * (1.0 + (this.random.nextDouble() - 0.5) * 0.8 * this.human);
      return (int)Math.round(ms / 50.0);
   }

   private void holdCrouch(Minecraft minecraft) {
      minecraft.options.keyShift.setDown(true);
      this.crouchHeld = true;
   }

   private void crouchAsRecorded(Minecraft minecraft, Frame recorded) {
      if (recorded.has(32)) {
         this.holdCrouch(minecraft);
      } else {
         this.releaseCrouch(minecraft);
      }
   }

   private void releaseCrouch(Minecraft minecraft) {
      if (this.crouchHeld) {
         restore(minecraft, minecraft.options.keyShift);
         this.crouchHeld = false;
      }
   }

   private void releaseAttack(Minecraft minecraft) {
      if (this.attackHeld) {
         restore(minecraft, minecraft.options.keyAttack);
         this.attackHeld = false;
      }
   }

   private void releaseMove(Minecraft minecraft) {
      if (this.moveHeld) {
         restore(minecraft, minecraft.options.keyUp);
         restore(minecraft, minecraft.options.keyDown);
         restore(minecraft, minecraft.options.keyLeft);
         restore(minecraft, minecraft.options.keyRight);
         restore(minecraft, minecraft.options.keySprint);
         this.moveHeld = false;
         if (this.jumpHeld) {
            restore(minecraft, minecraft.options.keyJump);
            this.jumpHeld = false;
         }
      }
   }

   private static void restore(Minecraft minecraft, KeyMapping key) {
      if (minecraft.options != null) {
         KeyState.restore(minecraft, key, false);
      }
   }
}
