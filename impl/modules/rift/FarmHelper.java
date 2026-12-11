package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.rift.FarmHelper.Seen;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

public class FarmHelper extends SubModule {
   static final String WAND_ID = "FARMING_WAND";
   private static final int ROSE = -1559974;
   private static final int DEAD_BUSH = -2981331;
   private static final long RETRY_MS = 250L;
   private static final long SETTLE_MS = 500L;
   private static final double SAME_PLOT = 10.0;
   private static final long MARK_MS = 1500L;
   private static final int GIVE_UP_TICKS = 40;
   private static final double PIN_RANGE = 8.0;
   private static final long SET_ASIDE_MS = 3000L;
   private static final int MAX_PARTS = 3;
   private static final long WART_GAP_MS = 150L;
   private static final long WART_GONE_MS = 500L;
   private static final long TURN_WINDOW_MS = 1500L;
   public final BooleanSetting agaricus = this.register(
      new BooleanSetting("Auto Agaricus", true).describe("When the brown mushroom you are looking at turns red, picks it at once.")
   );
   public final BooleanSetting cadocus = this.register(
      new BooleanSetting("Auto Cadocus", true)
         .describe(
            "Harvests the nearest Cadocus plant top to bottom, one plant at a time, and outlines it in red. Skipped while you stand on farmland, unless the plant grows on the block you are standing on."
         )
   );
   public final BooleanSetting berberis = this.register(
      new BooleanSetting("Auto Berberis", true)
         .describe(
            "Outlines the dead bush with purple particles round it in orange, and breaks it, then the next one they move to. Only breaks while you stand on farmland."
         )
   );
   public final BooleanSetting riftwart = this.register(
      new BooleanSetting("Auto Riftwart", false)
         .describe(
            "Breaks the nearest fully grown nether wart, hitting it until it is gone, one at a time, while you hold the Wand of Farming. When the game turns your view while you harvest, your screen and your walking stay where they were."
         )
   );
   private BlockPos pinned;
   private BlockPos farmland;
   private long tick;
   private BlockPos locked;
   private boolean lockedIsCadocus;
   private long lockedAt;
   private final Map<BlockPos, Long> struck = new HashMap();
   private final Map<BlockPos, Long> setAside = new HashMap();
   private final Map<BlockPos, Long> marks = new HashMap();
   private final List<Seen> fireworks = new ArrayList();
   private BlockPos wart;
   private long wartStruckAt;
   private int wartHits;
   private float[] cameraBefore;
   private float[] handlerFrom;

   public FarmHelper() {
      super("Farm Helper", false);
      this.toggle().describe("Rift farming helpers. Each works only with the Wand of Farming in hand.");
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundLevelParticlesPacket particles && particles.getParticle().getType() == ParticleTypes.FIREWORK) {
         Vec3 at = new Vec3(particles.getX(), particles.getY(), particles.getZ());
         Minecraft.getInstance().execute(() -> this.onFirework(at));
      }
   }

   private void onFirework(Vec3 at) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.berberis.get() && usable(minecraft)) {
         long now = System.currentTimeMillis();
         this.fireworks.removeIf(seenx -> now - seenx.ms() > 500L);
         boolean settled = false;

         for (Seen seen : this.fireworks) {
            if (seen.at().distanceToSqr(at) < 1.0E-4) {
               settled = true;
               break;
            }
         }

         this.fireworks.add(new Seen(at, now));
         if (settled) {
            BlockPos bush = bushUnder(minecraft.level, at);
            if (bush != null) {
               if (!this.marks.containsKey(bush)) {
                  this.marks.keySet().removeIf(other -> other.distSqr(bush) < 100.0);
                  Logger.info("farm helper: berberis marked at " + bush.toShortString());
               }

               this.marks.put(bush, now);
            }
         }
      }
   }

   private static BlockPos bushUnder(ClientLevel level, Vec3 at) {
      BlockPos best = null;
      double bestSq = Double.MAX_VALUE;
      MutableBlockPos cursor = new MutableBlockPos();

      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            for (int dy = -2; dy <= 0; dy++) {
               cursor.set(Mth.floor(at.x) + dx, Mth.floor(at.y) + dy, Mth.floor(at.z) + dz);
               if (level.getBlockState(cursor).is(Blocks.DEAD_BUSH)) {
                  double distance = Vec3.atBottomCenterOf(cursor).distanceToSqr(at);
                  if (distance < bestSq) {
                     best = cursor.immutable();
                     bestSq = distance;
                  }
               }
            }
         }
      }

      return best;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.tick++;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (inRift(minecraft) && (minecraft.screen == null || minecraft.screen instanceof ChatScreen) && !BlockInteraction.active()) {
         ClientLevel level = minecraft.level;
         long now = System.currentTimeMillis();
         this.struck.values().removeIf(at -> now - at > 250L);
         this.setAside.values().removeIf(until -> now > until);
         if (!"FARMING_WAND".equals(ItemTags.skyblockId(self.getMainHandItem()))) {
            this.standDown();
            this.wartDown();
         } else if (!this.riftwart.get() || !this.riftwartTick(minecraft, self, level, now)) {
            if (!this.riftwart.get()) {
               this.wartDown();
            }

            this.marks.entrySet().removeIf(mark -> now - (Long)mark.getValue() > 1500L || !level.getBlockState((BlockPos)mark.getKey()).is(Blocks.DEAD_BUSH));
            if (self.onGround()) {
               BlockPos under = BlockPos.containing(self.getX(), self.getY() - 0.2, self.getZ());
               this.farmland = level.getBlockState(under).is(Blocks.FARMLAND) ? under : null;
            }

            if (this.agaricus.get()) {
               if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK && mushroom(level.getBlockState(hit.getBlockPos()))) {
                  if (!hit.getBlockPos().equals(this.pinned)) {
                     this.pinned = hit.getBlockPos().immutable();
                     Logger.info("farm helper: looking at a mushroom at " + this.pinned.toShortString() + ", nukers held");
                  }

                  BlockState state = level.getBlockState(this.pinned);
                  if (state.is(Blocks.RED_MUSHROOM) && !this.struck.containsKey(this.pinned)) {
                     AccessorMinecraft access = (AccessorMinecraft)minecraft;
                     if (minecraft.screen != null) {
                        access.ashfall$setMissTime(0);
                     }

                     access.ashfall$startAttack();
                     this.struck.put(this.pinned, now);
                  }
               }

               if (this.pinned != null && (!mushroom(level.getBlockState(this.pinned)) || self.position().distanceToSqr(Vec3.atCenterOf(this.pinned)) > 64.0)) {
                  this.pinned = null;
               }

               if (this.pinned != null) {
                  this.standDown();
                  return;
               }
            } else {
               this.pinned = null;
            }

            if (!this.cadocus.get() && !this.berberis.get()) {
               this.standDown();
            } else {
               Vec3 eye = SilentAim.sentEye(self);
               BlockPos target = this.target(level, eye, HitVectors.interactionRange(self));
               if (target == null) {
                  this.standDown();
               } else if (this.tick - this.lockedAt > 40L) {
                  Logger.info("farm helper: no line to " + target.toShortString() + " for 40 ticks, setting it aside");
                  this.setAside.put(this.locked, now + 3000L);
                  this.locked = null;
               } else if (!this.struck.containsKey(target) && !Digs.sameTick()) {
                  BlockHitResult hit = HitVectors.hitVector(target, eye);
                  if (hit != null) {
                     dig(minecraft, self, level, target, hit);
                     this.struck.put(target, now);
                     this.lockedAt = this.tick;
                  }
               }
            }
         }
      } else {
         this.standDown();
         this.wartDown();
      }
   }

   private static void dig(Minecraft minecraft, LocalPlayer self, ClientLevel level, BlockPos target, BlockHitResult hit) {
      ((MultiPlayerGameModeAccessor)minecraft.gameMode)
         .ashfall$startPrediction(level, sequence -> new ServerboundPlayerActionPacket(Action.START_DESTROY_BLOCK, target, hit.getDirection(), sequence));
      self.swing(InteractionHand.MAIN_HAND);
      Digs.sent();
   }

   private static boolean mushroom(BlockState state) {
      return state.is(Blocks.RED_MUSHROOM) || state.is(Blocks.BROWN_MUSHROOM);
   }

   private BlockPos target(ClientLevel level, Vec3 eye, double range) {
      if (this.locked != null) {
         BlockPos part = this.lockedIsCadocus ? topPart(level, this.locked) : this.locked;
         boolean alive = this.lockedIsCadocus ? part != null : this.marks.containsKey(this.locked);
         boolean allowed = this.lockedIsCadocus ? this.cadocusAllowed(this.locked) : this.berberisAllowed();
         if (alive && cubeReach(eye, part) <= range && allowed) {
            return part;
         }

         this.locked = null;
      }

      BlockPos pick = null;
      boolean pickIsCadocus = false;
      double best = range;
      if (this.berberisAllowed()) {
         for (BlockPos bush : this.marks.keySet()) {
            if (!this.setAside.containsKey(bush) && !(cubeReach(eye, bush) > best)) {
               pick = bush;
               best = cubeReach(eye, bush);
            }
         }
      }

      if (this.cadocus.get()) {
         MutableBlockPos cursor = new MutableBlockPos();
         int r = Mth.ceil(range);

         for (int x = Mth.floor(eye.x) - r; x <= Mth.floor(eye.x) + r; x++) {
            for (int y = Mth.floor(eye.y) - r; y <= Mth.floor(eye.y) + r; y++) {
               for (int z = Mth.floor(eye.z) - r; z <= Mth.floor(eye.z) + r; z++) {
                  cursor.set(x, y, z);
                  if (level.getBlockState(cursor).is(Blocks.ROSE_BUSH)) {
                     BlockPos base = base(level, cursor);
                     if (this.cadocusAllowed(base)) {
                        BlockPos top = topPart(level, base);
                        if (top != null && !this.setAside.containsKey(base)) {
                           double distance = cubeReach(eye, top);
                           if (distance < best) {
                              pick = base;
                              pickIsCadocus = true;
                              best = distance;
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      if (pick == null) {
         return null;
      } else {
         this.locked = pick;
         this.lockedIsCadocus = pickIsCadocus;
         this.lockedAt = this.tick;
         Logger.info("farm helper: locked on " + (pickIsCadocus ? "cadocus" : "berberis") + " at " + pick.toShortString());
         return pickIsCadocus ? topPart(level, pick) : pick;
      }
   }

   private boolean cadocusAllowed(BlockPos base) {
      return this.cadocus.get() && (this.farmland == null || this.farmland.equals(base.below()));
   }

   private boolean berberisAllowed() {
      return this.berberis.get() && this.farmland != null;
   }

   private static double cubeReach(Vec3 eye, BlockPos pos) {
      return HitVectors.cubeReach(eye, pos);
   }

   private static boolean part(ClientLevel level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      return !state.isAir() && state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
   }

   private static BlockPos base(ClientLevel level, BlockPos pos) {
      BlockPos base = pos.immutable();

      for (int i = 0; i < 2 && part(level, base.below()); i++) {
         base = base.below();
      }

      return base;
   }

   private static BlockPos topPart(ClientLevel level, BlockPos base) {
      if (!part(level, base)) {
         return null;
      } else {
         BlockPos top = base;

         for (int i = 0; i < 2 && part(level, top.above()); i++) {
            top = top.above();
         }

         return top;
      }
   }

   private static AABB outline(ClientLevel level, BlockPos pos) {
      VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
      return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            long now = System.currentTimeMillis();
            if (this.berberis.get()) {
               for (Map$Entry<BlockPos, Long> mark : this.marks.entrySet()) {
                  BlockPos bush = mark.getKey();
                  if (now - mark.getValue() <= 1500L && minecraft.level.getBlockState(bush).is(Blocks.DEAD_BUSH)) {
                     WorldRender.boxKeepFill(view, outline(minecraft.level, bush), -2981331, 1.5F, 0.15F);
                  }
               }
            }

            BlockPos base = this.locked;
            if (base != null && this.lockedIsCadocus) {
               BlockPos top = topPart(minecraft.level, base);
               if (top != null) {
                  AABB box = outline(minecraft.level, base);

                  for (BlockPos pos = base.above(); pos.getY() <= top.getY(); pos = pos.above()) {
                     box = box.minmax(outline(minecraft.level, pos));
                  }

                  WorldRender.boxKeepFill(view, box, -1559974, 1.5F, 0.15F);
               }
            }
         }
      }
   }

   private static boolean usable(Minecraft minecraft) {
      return inRift(minecraft) && "FARMING_WAND".equals(ItemTags.skyblockId(minecraft.player.getMainHandItem()));
   }

   private static boolean inRift(Minecraft minecraft) {
      return minecraft.player != null && minecraft.level != null && minecraft.gameMode != null && LocationUtils.isCurrentArea(Island.RIFT);
   }

   private boolean riftwartTick(Minecraft minecraft, LocalPlayer self, ClientLevel level, long now) {
      Vec3 eye = SilentAim.sentEye(self);
      double range = HitVectors.interactionRange(self);
      if (this.wart != null) {
         boolean there = level.getBlockState(this.wart).is(Blocks.NETHER_WART);
         if (!there && now - this.wartStruckAt > 500L) {
            Logger.info("farm helper: riftwart broken at " + this.wart.toShortString() + " hits=" + this.wartHits);
            this.wart = null;
         } else if (cubeReach(eye, this.wart) > range) {
            this.wart = null;
         }
      }

      if (this.wart == null) {
         this.wart = this.nearestWart(level, eye, range);
         this.wartHits = 0;
         if (this.wart != null) {
            Logger.info("farm helper: locked on riftwart at " + this.wart.toShortString());
         }
      }

      if (this.wart == null) {
         return false;
      } else {
         if (level.getBlockState(this.wart).is(Blocks.NETHER_WART) && now - this.wartStruckAt >= 150L && !Digs.sameTick()) {
            BlockHitResult hit = HitVectors.hitVector(this.wart, eye);
            if (hit == null) {
               Logger.info("farm helper: no line to riftwart at " + this.wart.toShortString() + ", setting it aside");
               this.setAside.put(this.wart, now + 3000L);
               this.wart = null;
               return false;
            }

            dig(minecraft, self, level, this.wart, hit);
            this.wartStruckAt = now;
            this.wartHits++;
         }

         return true;
      }
   }

   private BlockPos nearestWart(ClientLevel level, Vec3 eye, double range) {
      BlockPos best = null;
      double bestReach = range;
      MutableBlockPos cursor = new MutableBlockPos();
      int r = Mth.ceil(range);

      for (int x = Mth.floor(eye.x) - r; x <= Mth.floor(eye.x) + r; x++) {
         for (int y = Mth.floor(eye.y) - r; y <= Mth.floor(eye.y) + r; y++) {
            for (int z = Mth.floor(eye.z) - r; z <= Mth.floor(eye.z) + r; z++) {
               cursor.set(x, y, z);
               BlockState state = level.getBlockState(cursor);
               if (state.is(Blocks.NETHER_WART) && (Integer)state.getValue(NetherWartBlock.AGE) >= 3 && !this.setAside.containsKey(cursor)) {
                  double reach = cubeReach(eye, cursor);
                  if (reach < bestReach) {
                     best = cursor.immutable();
                     bestReach = reach;
                  }
               }
            }
         }
      }

      return best;
   }

   private static FarmHelper riftwartLive() {
      RiftQolModule rift = RiftQolModule.I;
      if (rift != null && rift.isEnabled()) {
         FarmHelper helper = rift.farmHelper;
         return helper.active() && helper.riftwart.get() ? helper : null;
      } else {
         return null;
      }
   }

   public static void beforeServerRotation(LocalPlayer self) {
      FarmHelper helper = riftwartLive();
      if (helper != null && self != null && System.currentTimeMillis() - helper.wartStruckAt <= 1500L) {
         helper.cameraBefore = new float[]{self.getYRot(), self.getXRot()};
         AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
         self.setYRot(sent.ashfall$lastSentYRot());
         self.setXRot(sent.ashfall$lastSentXRot());
         helper.handlerFrom = new float[]{self.getYRot(), self.getXRot()};
      }
   }

   public static void afterServerRotation(LocalPlayer self, String via) {
      FarmHelper helper = riftwartLive();
      if (helper != null && helper.cameraBefore != null && self != null) {
         float[] camera = helper.cameraBefore;
         float[] from = helper.handlerFrom;
         helper.cameraBefore = null;
         float serverYaw = self.getYRot();
         float serverPitch = self.getXRot();
         if (Math.abs(Mth.wrapDegrees(serverYaw - from[0])) < 0.01F && Math.abs(serverPitch - from[1]) < 0.01F) {
            self.setYRot(camera[0]);
            self.setXRot(camera[1]);
            self.setOldRot();
         } else {
            SilentAim.told(self, serverYaw, serverPitch);
            self.setYRot(RotationUtils.continuous(self, camera[0]));
            self.setXRot(camera[1]);
            self.setOldRot();
            Logger.info(
               String.format(
                  Locale.ROOT,
                  "farm helper: server turned the view %.1f/%.1f -> %.1f/%.1f via %s during a riftwart, camera kept, back next tick",
                  from[0],
                  from[1],
                  serverYaw,
                  serverPitch,
                  via
               )
            );
         }
      }
   }

   private void wartDown() {
      this.wart = null;
      this.cameraBefore = null;
   }

   public BlockPos lockedWart() {
      return this.wart;
   }

   private void standDown() {
      this.locked = null;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.reset();
   }

   private void reset() {
      this.standDown();
      this.wartDown();
      this.pinned = null;
      this.farmland = null;
      this.struck.clear();
      this.setAside.clear();
      this.fireworks.clear();
      this.marks.clear();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   public BlockPos lockedTarget() {
      return this.locked;
   }

   public BlockPos markedBush() {
      return (BlockPos)this.marks.entrySet().stream().max(Map$Entry.comparingByValue()).map(Map$Entry::getKey).orElse(null);
   }
}
