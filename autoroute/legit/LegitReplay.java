package com.notmeower.client.autoroute.legit;

import com.notmeower.client.autoroute.legit.LegitReplay.ClickHere;
import com.notmeower.client.autoroute.legit.LegitReplay.Clicks;
import com.notmeower.client.autoroute.legit.LegitReplay.Frame;
import com.notmeower.client.autoroute.legit.LegitReplay.Spot;
import com.notmeower.client.autoroute.legit.LegitReplay.Wait;
import com.notmeower.client.autoroute.legit.LegitRing.Item;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.item.ItemStack;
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
public final class LegitReplay {
   private static final int MAX_FRAMES = 12000;
   private static final int TRIM = 1200;
   private static final int BUTTONS = LegitReplay.Button.values().length;
   private static final int[] pending = new int[LegitReplay.Button.values().length];
   private boolean held;
   private int worldAt = -1;
   private final List<LegitJournal$Entry> since = new ArrayList();
   private List<Clicks> runs = List.of();
   private int[] clickTicks = new int[0];
   private final long[] pressedAt = new long[2];
   private final boolean[] scrubbing = new boolean[2];
   private static final long TAP_NANOS = 200000000L;
   private static final long DOUBLE_TAP_NANOS = 350000000L;
   private final long[] tappedAt = new long[2];
   private final double[] tapFrom = new double[2];
   private List<Wait> waits = List.of();
   private final List<Wait> addedWaits = new ArrayList();
   private static LegitReplay playing;
   private static ItemStack shownMain = ItemStack.EMPTY;
   private static ItemStack shownOff = ItemStack.EMPTY;
   private final List<Frame> frames = new ArrayList();
   private ServerLevel taping;
   private int startMark = -1;
   private int endMark = -1;
   private boolean active;
   private boolean pinned;
   private boolean autoPlay;
   private double time;
   private long lastNanos;
   private int applied;
   private boolean wasFrozen;
   private UUID owner;
   private BooleanSupplier back;
   private BooleanSupplier forward;
   private DoubleSupplier speed;

   public static MinecraftServer server(Minecraft minecraft) {
      return minecraft.hasSingleplayerServer() ? minecraft.getSingleplayerServer() : null;
   }

   public boolean active() {
      return this.active;
   }

   private void mark() {
      int from = Math.max(0, this.startMark);
      int to = this.endMark >= 0 ? Math.min(this.endMark, this.frames.size() - 1) : this.frames.size() - 1;
      List<Clicks> found = new ArrayList();
      List<Wait> stops = new ArrayList();
      List<Integer> ticks = new ArrayList();
      Set<com.notmeower.client.autoroute.legit.LegitRing.Wait> seenWaits = new HashSet();
      LegitRing before = null;

      for (int i = from; i <= to; i++) {
         Frame frame = (Frame)this.frames.get(i);

         for (LegitReplay.Button button : LegitReplay.Button.values()) {
            int count = frame.clicks()[button.ordinal()];
            if (count > 0) {
               found.add(new Clicks(i - from, i - from, button, count));
            }
         }

         if (frame.clicked()) {
            ticks.add(i - from);
         }

         LegitRing ring = frame.spot().ring();
         if (ring != null && ring != before && (ring.clicks() > 0 || ring.bats() > 0 || ring.pickups() > 0)) {
            stops.add(new Wait(i - from, ring.clicks(), ring.bats(), ring.pickups()));
         }

         if (ring != null) {
            for (com.notmeower.client.autoroute.legit.LegitRing.Wait inside : ring.waits()) {
               if (inside.frame() == frame.spot().frame() && seenWaits.add(inside)) {
                  stops.add(new Wait(i - from, inside.clicks(), inside.bats(), inside.pickups()));
               }
            }
         }

         before = ring;
      }

      stops.addAll(this.addedWaits);

      for (Wait stop : stops) {
         ticks.add(stop.tick());
      }

      this.clickTicks = ticks.stream().mapToInt(Integer::intValue).distinct().sorted().toArray();
      this.runs = List.copyOf(found);
      this.waits = List.copyOf(stops);
   }

   public void markWait(int clicks, int bats, int pickups) {
      this.addedWaits.add(new Wait((int)Math.floor(this.time()), clicks, bats, pickups));
      this.mark();
   }

   public void seek(double tick) {
      if (this.active) {
         int from = Math.max(0, this.startMark);
         this.time = Mth.clamp(from + tick, from, from + this.length());
      }
   }

   public List<Clicks> runs() {
      return this.runs;
   }

   public List<Wait> waits() {
      return this.waits;
   }

   public int length() {
      int from = Math.max(0, this.startMark);
      int to = this.endMark >= 0 ? Math.min(this.endMark, this.frames.size() - 1) : this.frames.size() - 1;
      return Math.max(0, to - from);
   }

   public Spot spotNow() {
      return this.frames.isEmpty() ? Spot.NONE : ((Frame)this.frames.get(Math.min(this.applied, this.frames.size() - 1))).spot();
   }

   public LegitRing lastRingNow() {
      for (int i = Math.min(this.applied, this.frames.size() - 1); i >= Math.max(0, this.startMark); i--) {
         LegitRing ring = ((Frame)this.frames.get(i)).spot().ring();
         if (ring != null) {
            return ring;
         }
      }

      return null;
   }

   public void remap(LegitRing old, int at, LegitRing head, LegitRing tail) {
      for (int i = 0; i < this.frames.size(); i++) {
         Frame frame = (Frame)this.frames.get(i);
         Spot spot = frame.spot();
         if (spot.ring() == old) {
            Spot moved = tail != null && spot.frame() >= at ? new Spot(tail, spot.frame() - at) : new Spot(head, spot.frame());
            this.frames.set(i, frame.at(moved));
         }
      }

      this.mark();
   }

   public Vec3 endOfTape() {
      if (!this.hasRecording()) {
         return null;
      } else {
         Frame end = (Frame)this.frames.get(Math.min(this.endMark, this.frames.size() - 1));
         return new Vec3(end.x(), end.y(), end.z());
      }
   }

   public void togglePlay() {
      if (this.active) {
         if (!this.autoPlay && this.time() >= this.length() - 1.0E-6) {
            this.seek(0.0);
         }

         this.autoPlay = !this.autoPlay;
      }
   }

   public boolean autoPlaying() {
      return this.active && this.autoPlay;
   }

   public double time() {
      return this.time - Math.max(0, this.startMark);
   }

   public static boolean driving() {
      return playing != null;
   }

   public static ItemStack shownItem(LivingEntity entity, EquipmentSlot slot) {
      if (playing != null && entity == Minecraft.getInstance().player) {
         return slot == EquipmentSlot.MAINHAND ? shownMain : (slot == EquipmentSlot.OFFHAND ? shownOff : null);
      } else {
         return null;
      }
   }

   public void capture(Minecraft minecraft, LocalPlayer self, Spot spot) {
      if (!this.active) {
         MinecraftServer server = server(minecraft);
         ServerLevel level = server != null && minecraft.level != null ? server.getLevel(minecraft.level.dimension()) : null;
         if (level != this.taping) {
            this.frames.clear();
            this.taping = level;
            LegitJournal.record(level);
         }

         if (level != null) {
            if (this.held) {
               this.since.addAll(LegitJournal.drain());
               Arrays.fill(pending, 0);
            } else {
               Frame last = this.frames.isEmpty() ? null : (Frame)this.frames.getLast();
               boolean any = false;

               for (int count : pending) {
                  any |= count > 0;
               }

               if (last != null && any) {
                  last = last.plus(pending);
                  this.frames.set(this.frames.size() - 1, last);
               }

               Arrays.fill(pending, 0);
               ClientAvatarState avatar = self.avatarState();
               this.frames
                  .add(
                     new Frame(
                        self.getX(),
                        self.getY(),
                        self.getZ(),
                        self.getYRot(),
                        self.getXRot(),
                        self.yHeadRot,
                        self.yBodyRot,
                        self.walkAnimation.position,
                        self.walkAnimation.speed,
                        self.attackAnim,
                        avatar.walkDist,
                        avatar.bob,
                        avatar.xCloak,
                        avatar.yCloak,
                        avatar.zCloak,
                        self.isCrouching(),
                        self.getInventory().getSelectedSlot(),
                        held(self.getMainHandItem(), last == null ? null : last.main()),
                        held(self.getOffhandItem(), last == null ? null : last.off()),
                        self.getDeltaMovement(),
                        spot,
                        new int[BUTTONS],
                        LegitJournal.drain()
                     )
                  );
               if (this.frames.size() > 13200) {
                  this.frames.subList(0, 1200).clear();
                  this.startMark = this.startMark < 0 ? -1 : Math.max(0, this.startMark - 1200);
                  this.endMark = this.endMark < 0 ? -1 : this.endMark - 1200;
                  if (this.endMark < this.startMark) {
                     this.startMark = -1;
                     this.endMark = -1;
                  }
               }
            }
         }
      }
   }

   public void markStart() {
      this.unhold();
      this.addedWaits.clear();
      this.startMark = this.frames.size();
      this.endMark = -1;
   }

   public void markEnd() {
      if (this.startMark >= 0 && this.frames.size() - 1 > this.startMark) {
         this.endMark = this.frames.size() - 1;
         this.held = true;
         this.worldAt = this.frames.size() - 1;
         this.since.clear();
      }
   }

   public void unhold() {
      if (this.held) {
         this.held = false;
         if (this.worldAt + 1 < this.frames.size()) {
            this.frames.subList(Math.max(0, this.worldAt + 1), this.frames.size()).clear();
         }

         if (!this.frames.isEmpty()) {
            ((Frame)this.frames.getLast()).changes().addAll(this.since);
         }

         this.since.clear();
         this.endMark = this.endMark < 0 ? -1 : Math.min(this.endMark, this.frames.size() - 1);
         if (this.endMark <= this.startMark) {
            this.endMark = -1;
         }
      }
   }

   public boolean cutHere() {
      if (this.active && this.applied > Math.max(0, this.startMark)) {
         this.endMark = Math.min(this.applied, this.frames.size() - 1);
         this.time = Math.min(this.time, this.endMark);
         this.autoPlay = false;
         this.mark();
         return true;
      } else {
         return false;
      }
   }

   public int endMark() {
      return this.endMark;
   }

   public void uncut(int end) {
      if (end > this.startMark && end < this.frames.size()) {
         this.endMark = end;
         this.mark();
      }
   }

   public void pin(boolean held) {
      this.pinned = held;
      this.autoPlay = false;
   }

   public boolean hasRecording() {
      return this.startMark >= 0 && this.endMark > this.startMark;
   }

   public boolean rewindWorldToRecording(MinecraftServer server) {
      this.unhold();
      if (!this.active && this.startMark >= 0 && this.startMark < this.frames.size()) {
         ((Frame)this.frames.getLast()).changes().addAll(LegitJournal.drain());
         List<LegitJournal$Entry> entries = new ArrayList();

         for (int i = this.startMark; i < this.frames.size(); i++) {
            entries.addAll(((Frame)this.frames.get(i)).changes());
         }

         LegitJournal.apply(server, entries, true);
         this.forget();
         return true;
      } else {
         return false;
      }
   }

   public static void noteClick(LocalPlayer self, boolean left) {
      Item item = LegitRunner.itemOf(self);
      LegitReplay.Button button;
      if (left) {
         button = item == Item.BOOM ? LegitReplay.Button.BOOM : (item == Item.BREAKER ? LegitReplay.Button.BREAKER : LegitReplay.Button.LEFT);
      } else if (self.isCrouching() && item == Item.WAND) {
         button = LegitReplay.Button.WARP;
      } else {
         button = item == Item.HYPERION ? LegitReplay.Button.BAT : LegitReplay.Button.SECRET;
      }

      pending[button.ordinal()]++;
   }

   private static ItemStack held(ItemStack now, ItemStack before) {
      return before != null && ItemStack.matches(now, before) ? before : now.copy();
   }

   public void clear() {
      this.frames.clear();
      this.addedWaits.clear();
      this.held = false;
      this.since.clear();
      this.worldAt = -1;
      this.startMark = -1;
      this.endMark = -1;
      this.taping = null;
      LegitJournal.record(null);
   }

   public void forget() {
      if (this.active) {
         this.active = false;
         this.release(Minecraft.getInstance());
      }

      this.frames.clear();
      this.addedWaits.clear();
      this.held = false;
      this.since.clear();
      this.worldAt = -1;
      this.startMark = -1;
      this.endMark = -1;
      LegitJournal.clear();
   }

   public boolean enter(Minecraft minecraft, LocalPlayer self, BooleanSupplier back, BooleanSupplier forward, DoubleSupplier speed) {
      MinecraftServer server = server(minecraft);
      if (!this.active && playing == null && server != null && this.hasRecording()) {
         this.owner = self.getUUID();
         this.back = back;
         this.forward = forward;
         this.speed = speed;
         if (this.held) {
            this.since.addAll(LegitJournal.drain());
            LegitJournal.apply(server, List.copyOf(this.since), true);
            this.since.clear();
            this.applied = Math.min(this.worldAt, this.frames.size() - 1);
         } else {
            ((Frame)this.frames.getLast()).changes().addAll(LegitJournal.drain());
            this.applied = this.frames.size() - 1;
         }

         this.time = this.startMark;
         this.autoPlay = false;
         this.pinned = false;
         this.lastNanos = System.nanoTime();
         this.active = true;
         playing = this;
         LegitJournal.setReplaying(true);
         server.execute(() -> {
            this.wasFrozen = server.tickRateManager().isFrozen();
            server.tickRateManager().setFrozen(true);
         });
         this.moveWorld(server, this.startMark);
         this.mark();
         return true;
      } else {
         return false;
      }
   }

   public void exit(Minecraft minecraft) {
      if (this.active) {
         this.active = false;
         this.pinned = false;
         this.autoPlay = false;
         this.held = true;
         this.worldAt = this.applied;
         this.since.clear();
         LocalPlayer self = minecraft.player;
         Frame at = this.frames.isEmpty() ? null : (Frame)this.frames.get(Math.min(this.applied, this.frames.size() - 1));
         if (self != null && at != null) {
            self.setDeltaMovement(at.motion());
            this.syncServer(minecraft, self);
         }

         this.release(minecraft);
      }
   }

   private void syncServer(Minecraft minecraft, LocalPlayer self) {
      MinecraftServer server = server(minecraft);
      UUID id = this.owner;
      if (server != null && id != null) {
         double x = self.getX();
         double y = self.getY();
         double z = self.getZ();
         float yaw = self.getYRot();
         float pitch = self.getXRot();
         server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
               player.snapTo(x, y, z, yaw, pitch);
            }
         });
      }
   }

   private void release(Minecraft minecraft) {
      if (playing == this) {
         playing = null;
      }

      MinecraftServer server = server(minecraft);
      if (server != null) {
         boolean frozen = this.wasFrozen;
         server.execute(() -> server.tickRateManager().setFrozen(frozen));
      }

      LegitJournal.setReplaying(false);
      this.owner = null;
   }

   public static void renderFrame(DeltaTracker delta) {
      LegitReplay replay = playing;
      if (replay != null) {
         replay.frame(delta);
      }
   }

   private void frame(DeltaTracker delta) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      int last = this.frames.size() - 1;
      if (self != null && last >= 0) {
         int from = Math.max(0, this.startMark);
         int to = this.endMark >= 0 ? Math.min(this.endMark, last) : last;
         long now = System.nanoTime();
         double ticks = Math.min((now - this.lastNanos) / 5.0E7, 20.0);
         this.lastNanos = now;
         if (minecraft.screen == null && !this.pinned) {
            boolean forwardDown = this.forward.getAsBoolean();
            boolean backDown = this.back.getAsBoolean();
            if (forwardDown || backDown) {
               this.autoPlay = false;
            }

            double moved = this.held(0, forwardDown, now, ticks) - this.held(1, backDown, now, ticks);
            if (this.autoPlay) {
               moved += ticks;
            }

            this.time = Mth.clamp(this.time + moved * this.speed.getAsDouble(), from, to);
            if (this.autoPlay && this.time >= to) {
               this.autoPlay = false;
            }
         } else {
            this.pressedAt[0] = 0L;
            this.pressedAt[1] = 0L;
            this.scrubbing[0] = false;
            this.scrubbing[1] = false;
         }

         int tick = (int)Math.floor(this.time);
         MinecraftServer server = server(minecraft);
         boolean movedx = tick != this.applied && server != null;
         if (movedx) {
            this.moveWorld(server, tick);
         }

         Frame a = (Frame)this.frames.get(tick);
         Frame b = (Frame)this.frames.get(Math.min(tick + 1, last));
         float t = (float)(this.time - tick);
         show(self, a, b, t, delta.getGameTimeDeltaPartialTick(true));
         if (movedx) {
            this.syncServer(minecraft, self);
         }
      }
   }

   private static void show(LocalPlayer self, Frame a, Frame b, float t, float partial) {
      place(
         self,
         Mth.lerp(t, a.x(), b.x()),
         Mth.lerp(t, a.y(), b.y()),
         Mth.lerp(t, a.z(), b.z()),
         turn(t, a.yaw(), b.yaw()),
         Mth.lerp(t, a.pitch(), b.pitch()),
         turn(t, a.head(), b.head()),
         turn(t, a.body(), b.body())
      );
      self.setDeltaMovement(Vec3.ZERO);
      WalkAnimationState walk = self.walkAnimation;
      float stride = Mth.lerp(t, a.walkSpeed(), b.walkSpeed());
      walk.speed = stride;
      walk.speedOld = stride;
      walk.position = Mth.lerp(t, a.walkPos(), b.walkPos()) + stride * (1.0F - partial);
      float to = b.attack() < a.attack() ? b.attack() + 1.0F : b.attack();
      float swing = Mth.lerp(t, a.attack(), to);
      self.attackAnim = swing >= 1.0F ? swing - 1.0F : swing;
      self.oAttackAnim = self.attackAnim;
      ClientAvatarState avatar = self.avatarState();
      avatar.walkDist = Mth.lerp(t, a.walkDist(), b.walkDist());
      avatar.walkDistO = avatar.walkDist;
      avatar.bob = Mth.lerp(t, a.bob(), b.bob());
      avatar.bobO = avatar.bob;
      avatar.xCloak = Mth.lerp(t, a.cloakX(), b.cloakX());
      avatar.yCloak = Mth.lerp(t, a.cloakY(), b.cloakY());
      avatar.zCloak = Mth.lerp(t, a.cloakZ(), b.cloakZ());
      avatar.xCloakO = avatar.xCloak;
      avatar.yCloakO = avatar.yCloak;
      avatar.zCloakO = avatar.zCloak;
      Frame near = t < 0.5F ? a : b;
      if (self.crouching != near.crouch()) {
         self.crouching = near.crouch();
         self.setPose(near.crouch() ? Pose.CROUCHING : Pose.STANDING);
      }

      if (self.getInventory().getSelectedSlot() != near.slot()) {
         self.getInventory().setSelectedSlot(near.slot());
      }

      shownMain = near.main();
      shownOff = near.off();
   }

   private static float turn(float t, float from, float to) {
      return from + Mth.wrapDegrees(to - from) * t;
   }

   private static void place(LocalPlayer self, double x, double y, double z, float yaw, float pitch, float head, float body) {
      self.setPos(x, y, z);
      self.xo = x;
      self.yo = y;
      self.zo = z;
      self.xOld = x;
      self.yOld = y;
      self.zOld = z;
      self.setYRot(yaw);
      self.setXRot(pitch);
      self.yRotO = yaw;
      self.xRotO = pitch;
      self.yHeadRot = head;
      self.yHeadRotO = head;
      self.yBodyRot = body;
      self.yBodyRotO = body;
   }

   private double held(int key, boolean down, long now, double ticks) {
      if (down) {
         if (this.pressedAt[key] == 0L) {
            this.pressedAt[key] = now;
         }

         if (this.scrubbing[key]) {
            return ticks;
         } else if (now - this.pressedAt[key] >= 200000000L) {
            this.scrubbing[key] = true;
            this.tappedAt[key] = 0L;
            return (now - this.pressedAt[key]) / 5.0E7;
         } else {
            return 0.0;
         }
      } else {
         if (this.pressedAt[key] != 0L && !this.scrubbing[key]) {
            this.tap(key, now);
         }

         this.pressedAt[key] = 0L;
         this.scrubbing[key] = false;
         return 0.0;
      }
   }

   private void tap(int key, long now) {
      int direction = key == 0 ? 1 : -1;
      boolean twice = this.tappedAt[key] != 0L && now - this.tappedAt[key] <= 350000000L;
      if (twice) {
         this.tappedAt[key] = 0L;
         this.seek(this.tapFrom[key]);
         this.snap(direction);
      } else {
         this.tappedAt[key] = now;
         this.tapFrom[key] = this.time();
         this.step(direction);
      }
   }

   public void step(int direction) {
      this.seek(direction > 0 ? Math.floor(this.time() + 1.0E-6) + 1.0 : Math.ceil(this.time() - 1.0E-6) - 1.0);
   }

   public void snap(int direction) {
      double at = this.time();
      int target = -1;
      if (direction > 0) {
         for (int tick : this.clickTicks) {
            if (tick > at + 0.001) {
               target = tick;
               break;
            }
         }
      } else {
         for (int i = this.clickTicks.length - 1; i >= 0; i--) {
            if (this.clickTicks[i] < at - 0.001) {
               target = this.clickTicks[i];
               break;
            }
         }
      }

      if (target >= 0) {
         this.seek(target);
      }
   }

   public ClickHere clickNow() {
      int tick = (int)Math.floor(this.time);
      int from = Math.max(0, this.startMark);

      for (int off : new int[]{0, -1, 1}) {
         int at = tick + off;
         if (at >= from && at < this.frames.size()) {
            Frame frame = (Frame)this.frames.get(at);
            if (frame.clicked()) {
               for (LegitReplay.Button button : LegitReplay.Button.values()) {
                  if (frame.clicks()[button.ordinal()] > 0) {
                     return new ClickHere(frame.spot(), button);
                  }
               }
            }
         }
      }

      return null;
   }

   private void moveWorld(MinecraftServer server, int tick) {
      List<LegitJournal$Entry> entries = new ArrayList();
      boolean undo = tick < this.applied;
      if (undo) {
         for (int i = tick + 1; i <= this.applied; i++) {
            entries.addAll(((Frame)this.frames.get(i)).changes());
         }
      } else {
         for (int i = this.applied + 1; i <= tick; i++) {
            entries.addAll(((Frame)this.frames.get(i)).changes());
         }
      }

      this.applied = tick;
      LegitJournal.apply(server, entries, undo);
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
   public static enum Button {
      LEFT,
      SECRET,
      WARP,
      BOOM,
      BAT,
      BREAKER;
   }
}
