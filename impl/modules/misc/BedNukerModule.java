package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.combat.MeleeAura;
import com.notmeower.client.impl.modules.misc.BedBook.Bed;
import com.notmeower.client.impl.modules.misc.BedNukerModule.Struck;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.Teams;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class BedNukerModule extends Module {
   public static BedNukerModule I;
   private static final int CONFIRM_TICKS = 20;
   private static final int REFUSED_TICKS = 200;
   private static final float MAX_YAW = 40.0F;
   private static final float MAX_PITCH = 25.0F;
   private static final double TELEPORT_JUMP = 8.0;
   private static final int PEARL_TICKS = 100;
   private static final Direction[] AROUND = new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
   private static final int MARK_RANGE = 12;
   private final HeaderSetting ownBedHeader = new HeaderSetting("Your own bed", true);
   public final NumberSetting ownBedRange = new NumberSetting("Spawn radius", 32.0, 8.0, 64.0, 1.0, "m")
      .describe("A backstop for when your team's colour cannot be read: beds this close to your spawn are treated as yours too.");
   private final ActionSetting markBed = new ActionSetting("Mark your bed", "Mark", new Runnable() {
      {
         Objects.requireNonNull(BedNukerModule.this);
      }

      public void run() {
         BedNukerModule.this.markOwnBed();
      }
   }).describe("Marks the bed nearest you as yours, so it is left alone for the rest of the game.");
   private final BooleanSetting visuals = new BooleanSetting("Visuals", true)
      .describe("Marks the beds around you, the block in the way of each and how far it has got through it, and your own bed in green.");
   private final EspStyle style = new EspStyle("3D", 25.0, 1.5, 18.0).withoutBox().withoutModel().labelsEverywhere();
   private final BedNukerVisuals look = new BedNukerVisuals();
   private Vec3 home;
   private GameType lastMode;
   private ClientLevel seenLevel;
   private Vec3 lastPosition;
   private long pearlTick = -4611686018427387904L;
   private Vec3 homeCandidate;
   private BlockPos target;
   private Direction face;
   private Vec3 aimPoint;
   private BlockPos bed;
   private BlockPos mining;
   private boolean aiming;
   private final float[] carry = new float[2];
   private int originalSlot = -1;
   private int switchedTo = -1;
   private long attackTick = Long.MIN_VALUE;
   private final Map<BlockPos, Struck> struck = new HashMap();
   private final Map<BlockPos, Long> refused = new HashMap();
   private final Set<BlockPos> protectedBeds = new HashSet();
   private final Set<BlockPos> sparing = new HashSet();
   private final BedBook book = new BedBook();
   private Set<DyeColor> ownColours = Set.of();
   private Set<DyeColor> toldColours = Set.of();

   @Exclude(types = {ObfuscationTypes.REFERENCE_OBFUSCATION, ObfuscationTypes.STRING_OBFUSCATION, ObfuscationTypes.STRING_POOLER})
   @Include(types = ObfuscationTypes.DEBUG_STRIPPING)
   public BedNukerModule() {
      super("Bed Nuker", "Breaks enemy beds near you, even through walls", Category.MISC, -1);
      I = this;
      this.tag("bed wars");
      this.register(this.ownBedHeader);
      this.register(this.ownBedRange);
      this.register(this.markBed);
      this.register(this.visuals);

      for (Setting<?> row : this.look.settings(this.visuals)) {
         this.register(row);
      }

      for (Setting<?> row : this.style.settings()) {
         this.register(row);
      }

      this.ownBedRange.revealedBy(this.ownBedHeader);
      this.markBed.revealedBy(this.ownBedHeader);
   }

   public static boolean suppressingInput() {
      return I != null && I.isEnabled() && I.target != null;
   }

   @Override
   protected void onDisable() {
      this.standDown();
      this.lastPosition = null;
      this.struck.clear();
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && minecraft.player != null) {
         if (event.getPacket() instanceof ServerboundAttackPacket) {
            this.attackTick = minecraft.level.getGameTime();
         } else if (event.getPacket() instanceof ServerboundUseItemPacket use && minecraft.player.getItemInHand(use.getHand()).is(Items.ENDER_PEARL)) {
            this.pearlTick = minecraft.level.getGameTime();
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null && minecraft.gameMode != null) {
         if (level != this.seenLevel) {
            this.standDown();
            this.seenLevel = level;
            this.home = null;
            this.homeCandidate = null;
            this.lastMode = null;
            this.lastPosition = null;
            this.struck.clear();
            this.refused.clear();
            this.protectedBeds.clear();
            this.sparing.clear();
            this.book.forget();
            this.ownColours = Set.of();
            this.toldColours = Set.of();
         }

         GameType mode = minecraft.gameMode.getPlayerMode();
         Vec3 position = self.position();
         if (mode == GameType.SURVIVAL
            && (
               this.lastMode != GameType.SURVIVAL
                  || this.lastPosition != null && position.distanceTo(this.lastPosition) > 8.0 && level.getGameTime() - this.pearlTick > 100L
            )) {
            this.homeCandidate = position;
         }

         this.lastMode = mode;
         this.lastPosition = position;
         this.confirm(level);
         if (!LocationUtils.inSkyblock()) {
            this.ownColours = this.ownColours(self);
            if (this.book.tick(this, level, self, this.look.range()) && this.visuals.get()) {
               this.look.refresh(this.book);
            }

            this.settleHome();
            this.sparing.clear();

            for (Bed bed : this.book.beds()) {
               if (bed.mine) {
                  this.sparing.add(bed.head);
                  this.sparing.add(bed.foot);
               }
            }
         }

         if (this.switchedTo >= 0 && self.getInventory().getSelectedSlot() != this.switchedTo) {
            this.originalSlot = -1;
            this.switchedTo = -1;
         }

         if (mode == GameType.SURVIVAL
            && !self.isUsingItem()
            && !LocationUtils.inSkyblock()
            && (minecraft.screen == null || minecraft.screen instanceof ChatScreen)) {
            Vec3 eye = SilentAim.sentEye(self);
            double range = HitVectors.interactionRange(self);
            if (!this.keepTarget(level, eye, range) && !this.pick(level, self, eye, range)) {
               this.standDown();
            } else {
               this.look.aim(this.bed, this.target, this.face);
               if (this.mining == null && MeleeAura.anyEngaged()) {
                  this.releaseAim();
               } else if (!this.turn(self, eye)) {
                  this.abort(minecraft);
               } else if (this.attackTick != level.getGameTime()) {
                  AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
                  if (!HitVectors.rayReaches(eye, sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot(), this.target, range)) {
                     this.abort(minecraft);
                  } else {
                     Block kind = level.getBlockState(this.target).getBlock();
                     boolean wasBed = this.target.equals(this.bed);
                     if (minecraft.gameMode.continueDestroyBlock(this.target, this.face)) {
                        self.swing(InteractionHand.MAIN_HAND);
                     }

                     Digs.sent();
                     if (minecraft.gameMode.isDestroying()) {
                        if (this.mining == null) {
                           Logger.info(
                              "bed nuker: digging "
                                 + (wasBed ? "bed" : "cover")
                                 + " at "
                                 + this.target.toShortString()
                                 + " face "
                                 + this.face.getSerializedName()
                           );
                        }

                        this.mining = this.target;
                     } else if (level.getBlockState(this.target).isAir()) {
                        this.struck.put(this.target, new Struck(kind, level.getGameTime()));
                        this.look.broke(this.target, wasBed);
                        this.mining = null;
                        this.target = null;
                     }
                  }
               }
            }
         } else {
            this.standDown();
         }
      }
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.visuals.get() && minecraft.player != null && minecraft.level != null && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            this.style.ring(view);
            this.look.draw(view, this.style, minecraft.level, minecraft.player.getEyePosition(), this.sparing);
         }
      }
   }

   private void settleHome() {
      if (this.homeCandidate != null && !this.homeCandidate.equals(this.home)) {
         for (Bed bed : this.book.beds()) {
            if (bed.box.getCenter().distanceTo(this.homeCandidate) <= this.ownBedRange.get()) {
               this.setHome(this.homeCandidate, "you spawned beside a bed");
               this.homeCandidate = null;
               return;
            }
         }
      }
   }

   private void setHome(Vec3 position, String why) {
      this.home = position;
      Logger.info("bed nuker: home x=" + (int)this.home.x + " y=" + (int)this.home.y + " z=" + (int)this.home.z + " (" + why + ")");
   }

   private void protect(ClientLevel level, BlockPos pos, String why) {
      if (this.protectedBeds.add(pos)) {
         BlockState state = level.getBlockState(pos);
         if (state.getBlock() instanceof BedBlock) {
            this.protectedBeds.add(pos.relative(BedBlock.getConnectedDirection(state)));
         }

         Logger.info("bed nuker: " + pos.toShortString() + " is your own bed (" + why + ")");
         if (this.bed != null && this.protectedBeds.contains(this.bed)) {
            this.standDown();
         }
      }
   }

   boolean isMine(ClientLevel level, BlockPos pos) {
      Bed bed = this.book.at(pos);
      return bed != null
         ? this.isMine(level, bed)
         : this.protectedBeds.contains(pos) || this.home != null && Vec3.atCenterOf(pos).distanceTo(this.home) <= this.ownBedRange.get();
   }

   boolean isMine(ClientLevel level, Bed bed) {
      if (!this.protectedBeds.contains(bed.head) && !this.protectedBeds.contains(bed.foot)) {
         return this.home == null
               || !(Vec3.atCenterOf(bed.head).distanceTo(this.home) <= this.ownBedRange.get())
                  && !(Vec3.atCenterOf(bed.foot).distanceTo(this.home) <= this.ownBedRange.get())
            ? bed.team != null && this.ownColours.contains(bed.team)
            : true;
      } else {
         return true;
      }
   }

   private Set<DyeColor> ownColours(LocalPlayer self) {
      Set<DyeColor> found = EnumSet.noneOf(DyeColor.class);
      int dyed = Teams.armourColour(self);
      if (dyed >= 0) {
         found.add(Teams.nearestDye(dyed));
      }

      found.addAll(Teams.yourTeamDyes());
      this.announceColours(found);
      return found;
   }

   private void announceColours(Set<DyeColor> colours) {
      if (!colours.isEmpty() && !colours.equals(this.toldColours)) {
         this.toldColours = Set.copyOf(colours);
         StringBuilder names = new StringBuilder();

         for (DyeColor colour : colours) {
            names.append(names.isEmpty() ? "" : "/").append(colour.getName());
         }

         Logger.info("bed nuker: your team reads as " + names);
      }
   }

   public DyeColor baseColour(ClientLevel level, BlockPos bed) {
      return this.book.team(bed);
   }

   BedBook book() {
      return this.book;
   }

   private void markOwnBed() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null) {
         BlockPos nearest = null;
         double best = Double.MAX_VALUE;
         BlockPos centre = self.blockPosition();

         for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-12, -12, -12), centre.offset(12, 12, 12))) {
            if (level.getBlockState(pos).getBlock() instanceof BedBlock) {
               double away = Vec3.atCenterOf(pos).distanceToSqr(self.position());
               if (away < best) {
                  best = away;
                  nearest = pos.immutable();
               }
            }
         }

         if (nearest == null) {
            Chat.warn("No bed within 12 blocks. Stand by your bed and press it again.");
         } else {
            this.protect(level, nearest, "you marked it");
            Chat.success("That bed is yours. Bed Nuker will leave it alone.");
         }
      }
   }

   private boolean keepTarget(ClientLevel level, Vec3 eye, double range) {
      if (this.target == null) {
         return false;
      } else {
         BlockState state = level.getBlockState(this.target);
         if (!breakable(level, this.target, state)
            || this.refused.containsKey(this.target)
            || this.struck.containsKey(this.target)
            || HitVectors.cubeReach(eye, this.target) > range
            || this.isMine(level, this.bed)
            || !(level.getBlockState(this.bed).getBlock() instanceof BedBlock)) {
            return false;
         } else {
            return !this.target.equals(this.bed)
               ? HitVectors.outside(eye, this.target, this.face)
               : level.getBlockState(this.target.relative(this.face)).isAir() && HitVectors.outside(eye, this.target, this.face);
         }
      }
   }

   private boolean pick(ClientLevel level, LocalPlayer self, Vec3 eye, double range) {
      BlockPos bestTarget = null;
      BlockPos bestBed = null;
      Direction bestFace = null;
      float bestCost = Float.MAX_VALUE;

      for (BlockPos half : this.beds(level, eye, range)) {
         BlockState bedState = level.getBlockState(half);
         Direction partner = BedBlock.getConnectedDirection(bedState);
         float bedTicks = digTicks(self, level, half, bedState);

         for (Direction side : AROUND) {
            if (side != partner && HitVectors.outside(eye, half, side)) {
               BlockPos next = half.relative(side);
               BlockState nextState = level.getBlockState(next);
               if (nextState.isAir()) {
                  if (bedTicks < bestCost) {
                     bestTarget = half;
                     bestBed = half;
                     bestFace = side;
                     bestCost = bedTicks;
                  }
               } else if (!(nextState.getBlock() instanceof BedBlock)
                  && breakable(level, next, nextState)
                  && !this.refused.containsKey(next)
                  && !this.struck.containsKey(next)
                  && !(HitVectors.cubeReach(eye, next) > range)) {
                  Direction through = HitVectors.digFace(level, eye, next);
                  float cost = digTicks(self, level, next, nextState) + bedTicks;
                  if (through != null && cost < bestCost) {
                     bestTarget = next;
                     bestBed = half;
                     bestFace = through;
                     bestCost = cost;
                  }
               }
            }
         }
      }

      if (bestTarget == null) {
         return false;
      } else {
         if (!bestTarget.equals(this.target)) {
            this.abort(Minecraft.getInstance());
            this.selectTool(self, level.getBlockState(bestTarget));
         }

         this.target = bestTarget;
         this.bed = bestBed;
         this.face = bestFace;
         this.aimPoint = HitVectors.faceCentre(level, bestTarget, bestFace);
         return true;
      }
   }

   private List<BlockPos> beds(ClientLevel level, Vec3 eye, double range) {
      List<BlockPos> found = new ArrayList();

      for (Bed known : this.book.beds()) {
         if (!known.mine) {
            for (BlockPos pos : new BlockPos[]{known.head, known.foot}) {
               if (!this.refused.containsKey(pos)
                  && !this.struck.containsKey(pos)
                  && !(HitVectors.cubeReach(eye, pos) > range)
                  && level.getBlockState(pos).getBlock() instanceof BedBlock
                  && !found.contains(pos)) {
                  found.add(pos);
               }
            }
         }
      }

      return found;
   }

   private static float digTicks(LocalPlayer self, ClientLevel level, BlockPos pos, BlockState state) {
      Inventory inventory = self.getInventory();
      float score = AutoToolModule.score(inventory.getItem(AutoToolModule.bestSlot(inventory, state)), state);
      return 5.0F + state.getDestroySpeed(level, pos) / Math.max(score, 1.0E-4F);
   }

   private static boolean breakable(ClientLevel level, BlockPos pos, BlockState state) {
      return !state.isAir() && !(state.getBlock() instanceof LiquidBlock) && state.getDestroySpeed(level, pos) >= 0.0F;
   }

   private boolean turn(LocalPlayer self, Vec3 eye) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      float[] want = RotationUtils.look(eye, this.aimPoint);
      float[] step = RotationUtils.snapStep(sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot(), want[0], want[1], 40.0F, 25.0F, this.carry);
      this.aiming = SilentAim.set(step[0], step[1], this);
      return this.aiming;
   }

   private void selectTool(LocalPlayer self, BlockState state) {
      Inventory inventory = self.getInventory();
      int best = AutoToolModule.bestSlot(inventory, state);
      if (best != inventory.getSelectedSlot()) {
         if (this.originalSlot < 0) {
            this.originalSlot = inventory.getSelectedSlot();
         }

         inventory.setSelectedSlot(best);
         this.switchedTo = best;
      }
   }

   private void confirm(ClientLevel level) {
      long now = level.getGameTime();
      this.refused.values().removeIf(seen -> now - seen >= 200L);
      Iterator<Map$Entry<BlockPos, Struck>> entries = this.struck.entrySet().iterator();

      while (entries.hasNext()) {
         Map$Entry<BlockPos, Struck> entry = (Map$Entry<BlockPos, Struck>)entries.next();
         if (now - entry.getValue().tick() >= 20L) {
            entries.remove();
            BlockPos pos = entry.getKey();
            BlockState state = level.getBlockState(pos);
            if (state.is(entry.getValue().block())) {
               if (state.getBlock() instanceof BedBlock) {
                  this.protect(level, pos, "the server would not let it go");
               } else {
                  this.refused.put(pos, now);
                  Logger.info("bed nuker: refused " + pos.toShortString() + ", left alone for 10 s");
               }
            }
         }
      }
   }

   private void abort(Minecraft minecraft) {
      if (this.mining != null && minecraft.gameMode != null && minecraft.gameMode.isDestroying()) {
         minecraft.gameMode.stopDestroyBlock();
      }

      this.mining = null;
   }

   private void standDown() {
      Minecraft minecraft = Minecraft.getInstance();
      this.abort(minecraft);
      this.target = null;
      this.bed = null;
      this.face = null;
      this.aimPoint = null;
      this.look.clear();
      this.releaseAim();
      LocalPlayer self = minecraft.player;
      if (self != null && this.originalSlot >= 0 && self.getInventory().getSelectedSlot() == this.switchedTo) {
         self.getInventory().setSelectedSlot(this.originalSlot);
      }

      this.originalSlot = -1;
      this.switchedTo = -1;
   }

   private void releaseAim() {
      if (this.aiming) {
         SilentAim.release(this);
         this.aiming = false;
      }

      this.carry[0] = 0.0F;
      this.carry[1] = 0.0F;
   }
}
