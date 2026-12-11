package com.notmeower.client.impl.modules.mining;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.hollows.Hollows;
import com.notmeower.client.impl.modules.mining.AutoPowderChestModule.Chest;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class AutoPowderChestModule extends Module {
   public static AutoPowderChestModule I;
   public static final String DEBUG = "powderchest";
   private static final String PICKED = "you have successfully picked the lock on this chest";
   private static final String LOCKPICKED = "chest lockpicked";
   private static final String POWDER = "you received";
   private static final String UNCOVERED = "you uncovered a treasure chest";
   private static final long MINE_WINDOW_MS = 3000L;
   private static final double PERK_RADIUS = 4.0;
   private static final double CHEST_RADIUS = 3.0;
   private static final char BAR = '▬';
   private static final double LOCK_RADIUS = 1.5;
   private static final long CHEST_TIMEOUT_MS = 120000L;
   private static final String AURA = "Aura";
   private static final String LEGIT = "Legit";
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "Aura", "Aura", "Legit")
         .describe("Aura opens your chests without turning you. Legit only works on the chest you look at, and never moves your camera.")
   );
   private final NumberSetting reach = this.register(new NumberSetting("Reach", 4.5, 3.5, 4.8, 0.1));
   private final NumberSetting delay = this.register(new NumberSetting("Open Delay", 700.0, 200.0, 3000.0, 50.0, "ms"));
   private final BooleanSetting showClick = this.register(new BooleanSetting("Visually Swing", true));
   private final NumberSetting reaction = this.register(
      new NumberSetting("Reaction Delay", 400.0, 0.0, 2000.0, 25.0, "ms").describe("How long after a chest appears before it is opened or picked.")
   );
   private final BooleanSetting greatExplorer = this.register(
      new BooleanSetting("Great Explorer 20", false)
         .describe("Turn on if your Great Explorer perk is level 20, so a click opens the chest. Off, the lock is picked for you by aiming at its sparkles.")
   );
   private final BooleanSetting requireLook = this.register(
      new BooleanSetting("Require Looking", true)
         .describe("On, only the chest you look at is opened, and looking away stops it. Off, chests you dig up are turned to and opened for you.")
   );
   private final BooleanSetting jasperDrill = this.register(
      new BooleanSetting("Swap to Jasper Drill", false)
         .describe("Holds your Jasper Drill while a chest is opened or unlocked, for its extra powder, then switches back.")
   );
   private static final String JASPER_DRILL = "GEMSTONE_DRILL_4";
   private final BooleanSetting removeClutter = this.register(
      new BooleanSetting("Remove Clutter", false).describe("Hides the chest found message and the chest loot message from chat.")
   );
   private final NumberSetting scanRange = this.register(new NumberSetting("Scan Range", 24.0, 8.0, 48.0, 1.0, "m"));
   private final BooleanSetting highlight = this.register(new BooleanSetting("Highlight Chests", true));
   private final RgbSetting chestColour = this.register(new RgbSetting("Chest Colour", -14251));
   private final RgbSetting lockColour = this.register(new RgbSetting("Lock Colour", -11141218));
   private final NumberSetting thickness = this.register(new NumberSetting("Line Width", 1.5, 0.5, 4.0, 0.5));
   private final Map<BlockPos, Chest> chests = new LinkedHashMap();
   private int picked;
   private long powder;
   private final Map<BlockPos, Long> mined = new LinkedHashMap();
   private final Map<BlockPos, Long> dug = new LinkedHashMap();
   private volatile BlockPos[] trackedSnapshot = new BlockPos[0];
   private int sinceScan;
   private Component heldBar;
   private long heldBarAt;
   private boolean inLoot;
   private int lootLines;
   private boolean releasing;
   private BlockPos target;
   private long pointSince;
   private Vec3 lastLock;
   private boolean holding;
   private final float[] carry = new float[2];
   private static final long POINT_GIVE_UP_MS = 5000L;
   private static final long LOCK_FRESH_MS = 1000L;
   private static final double ABOVE_LOCK = 0.09375;
   private static final double ABOVE_LOCK_AT = 3.0;
   private static final float EASE = 0.6F;
   private static final float MIN_STEP = 1.5F;
   private static final float MAX_STEP = 30.0F;
   private static final float RELEASE_WITHIN = 1.0F;
   private int swappedFrom = -1;
   private long swapBackAt;
   private boolean warnedNoDrill;
   private final Map<BlockPos, Long> opened = new LinkedHashMap();
   private static final long REOPEN_COOLDOWN_MS = 2000L;
   private long nextOpen;
   private static final double LOCK_BOX = 0.12;

   public AutoPowderChestModule() {
      super("Auto Powder Chest", "Opens the treasure chests you dig up in the Crystal Hollows", Category.MINING, -1);
      I = this;
      this.reach.visibleWhen(() -> this.mode.is("Aura"));
      this.delay.visibleWhen(() -> this.mode.is("Aura"));
      this.showClick.visibleWhen(() -> this.mode.is("Aura"));
      this.reaction.visibleWhen(() -> this.mode.is("Legit"));
      this.greatExplorer.visibleWhen(() -> this.mode.is("Legit"));
      this.requireLook.visibleWhen(() -> this.mode.is("Legit"));
      this.chestColour.visibleWhen(this.highlight::get).revealedBy(this.highlight);
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      if (Hollows.inHollows()) {
         long now = System.currentTimeMillis();
         this.noteDig(now);
         if (event.newState().getBlock() instanceof ChestBlock) {
            Chest chest = fresh();
            chest.mine = this.inMinedArea(event.pos());
            if (this.chests.putIfAbsent(event.pos().immutable(), chest) == null) {
               this.snapshot();
               Debug.chat("powderchest", "chest at " + event.pos().toShortString() + (chest.mine ? " — ours" : " — not ours, will not be opened"));
            }
         } else {
            this.chests.remove(event.pos());
            if (event.newState().isAir() && !event.oldState().isAir() && this.nearDig(event.pos())) {
               BlockPos broken = event.pos().immutable();
               this.mined.put(broken, now);

               for (Map$Entry<BlockPos, Chest> entry : this.chests.entrySet()) {
                  Chest chest = entry.getValue();
                  if (!chest.mine && now - chest.seen <= 3000L && entry.getKey().distSqr(broken) <= 9.0) {
                     chest.mine = true;
                     Debug.chat("powderchest", "chest at " + entry.getKey().toShortString() + " — ours after all, by a perk's break");
                  }
               }
            }
         }
      }
   }

   private void noteDig(long now) {
      BlockPos at = Digs.lastPos();
      long when = Digs.lastPosAt();
      if (at != null && now - when <= 3000L) {
         this.dug.remove(at);
         this.dug.put(at, when);
         this.mined.remove(at);
         this.mined.put(at, when);
      }

      prune(this.dug, now);
      prune(this.mined, now);
   }

   private static void prune(Map<BlockPos, Long> area, long now) {
      Iterator<Long> it = area.values().iterator();

      while (it.hasNext() && now - it.next() > 3000L) {
         it.remove();
      }
   }

   private static boolean near(Map<BlockPos, Long> area, BlockPos pos, double radius) {
      for (BlockPos at : area.keySet()) {
         if (at.distSqr(pos) <= radius * radius) {
            return true;
         }
      }

      return false;
   }

   private boolean nearDig(BlockPos pos) {
      return near(this.dug, pos, 4.0);
   }

   private boolean inMinedArea(BlockPos pos) {
      return near(this.mined, pos, 3.0);
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundLevelParticlesPacket particles) {
         if (particles.getParticle().getType() == ParticleTypes.CRIT && this.nearTracked(particles)) {
            event.cancel();
         }

         Minecraft.getInstance().execute(() -> this.onParticles(particles));
      }
   }

   private void snapshot() {
      this.trackedSnapshot = (BlockPos[])this.chests.keySet().toArray(new BlockPos[0]);
   }

   private boolean nearTracked(ClientboundLevelParticlesPacket particles) {
      for (BlockPos pos : this.trackedSnapshot) {
         double dx = particles.getX() - (pos.getX() + 0.5);
         double dy = particles.getY() - (pos.getY() + 0.5);
         double dz = particles.getZ() - (pos.getZ() + 0.5);
         if (dx * dx + dy * dy + dz * dz <= 2.25) {
            return true;
         }
      }

      return false;
   }

   private void onParticles(ClientboundLevelParticlesPacket particles) {
      if (this.isEnabled() && !this.chests.isEmpty() && Hollows.inHollows()) {
         Vec3 at = new Vec3(particles.getX(), particles.getY(), particles.getZ());
         ClientLevel level = Minecraft.getInstance().level;
         BlockPos owner = null;
         double best = 2.25;

         for (BlockPos pos : this.chests.keySet()) {
            double dx = at.x - (pos.getX() + 0.5);
            double dy = at.y - (pos.getY() + 0.5);
            double dz = at.z - (pos.getZ() + 0.5);
            double distance = dx * dx + dy * dy + dz * dz;
            if (!(distance > best)) {
               if (level != null) {
                  Direction facing = (Direction)level.getBlockState(pos).getValueOrElse(ChestBlock.FACING, null);
                  if (facing != null && dx * facing.getStepX() + dz * facing.getStepZ() < 0.0) {
                     continue;
                  }
               }

               best = distance;
               owner = pos;
            }
         }

         if (owner != null) {
            Debug.chat(
               "powderchest",
               "particle "
                  + BuiltInRegistries.PARTICLE_TYPE.getKey(particles.getParticle().getType())
                  + " x"
                  + particles.getCount()
                  + " at "
                  + round(at)
                  + " on chest "
                  + owner.toShortString()
            );
            if (particles.getParticle().getType() == ParticleTypes.CRIT) {
               Chest chest = (Chest)this.chests.get(owner);
               chest.lock = at;
               chest.lockSeen = System.currentTimeMillis();
               chest.locksSeen++;
            }
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && Hollows.inHollows()) {
         String line = event.getMessage().toLowerCase(Locale.ROOT);
         if (line.contains("lock") || line.contains("chest") || line.contains("powder")) {
            Debug.chat("powderchest", "chat: " + event.getMessage());
         }

         if (this.declutter(event, line)) {
            event.cancel();
         }

         if (!line.contains("you uncovered a treasure chest")) {
            if (line.contains("you have successfully picked the lock on this chest") || line.contains("chest lockpicked")) {
               this.picked++;
               Debug.chat("powderchest", "picked, " + this.picked + " this session");
               if (this.target != null) {
                  this.finish("the chest said it was open");
               }
            } else if (line.contains("you received") && line.contains("powder")) {
               long amount = firstNumber(line);
               if (amount > 0L) {
                  this.powder += amount;
                  Debug.chat("powderchest", "+" + amount + " powder, " + this.powder + " this session");
               }
            }
         }
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (this.heldBar != null && System.currentTimeMillis() - this.heldBarAt > 100L) {
         this.releaseBar();
      }

      this.noteDig(System.currentTimeMillis());
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && Hollows.inHollows()) {
         long now = System.currentTimeMillis();
         List<BlockPos> gone = null;

         for (Map$Entry<BlockPos, Chest> entry : this.chests.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof ChestBlock) || now - entry.getValue().seen > 120000L) {
               if (gone == null) {
                  gone = new ArrayList();
               }

               gone.add(pos);
            }
         }

         if (gone != null) {
            gone.forEach(this.chests::remove);
         }

         this.snapshot();
         if (--this.sinceScan <= 0) {
            this.sinceScan = 20;
            double range = this.scanRange.get();
            AABB around = self.getBoundingBox().inflate(range);
            int minChunkX = Mth.floor(around.minX) >> 4;
            int maxChunkX = Mth.floor(around.maxX) >> 4;
            int minChunkZ = Mth.floor(around.minZ) >> 4;
            int maxChunkZ = Mth.floor(around.maxZ) >> 4;

            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
               for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                  for (BlockEntity blockEntity : level.getChunk(chunkX, chunkZ).getBlockEntities().values()) {
                     BlockPos pos = blockEntity.getBlockPos();
                     if (level.getBlockState(pos).getBlock() instanceof ChestBlock
                        && around.contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                        && this.chests.putIfAbsent(pos.immutable(), fresh()) == null) {
                        Debug.chat("powderchest", "chest found by scan at " + pos.toShortString());
                     }
                  }
               }
            }
         }
      } else {
         this.chests.clear();
         this.snapshot();
      }
   }

   private boolean declutter(ChatPacketEvent event, String line) {
      if (!this.releasing && this.removeClutter.get()) {
         boolean bar = isBar(line);
         if (!this.inLoot) {
            if (line.contains("chest lockpicked")) {
               this.heldBar = null;
               this.inLoot = true;
               this.lootLines = 0;
               return true;
            } else {
               this.releaseBar();
               if (bar) {
                  this.heldBar = event.getComponent();
                  this.heldBarAt = System.currentTimeMillis();
                  return true;
               } else {
                  return line.contains("you uncovered a treasure chest");
               }
            }
         } else {
            if (bar || ++this.lootLines > 16) {
               this.inLoot = false;
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static boolean isBar(String line) {
      String trimmed = line.strip();
      if (trimmed.length() < 8) {
         return false;
      } else {
         for (int i = 0; i < trimmed.length(); i++) {
            if (trimmed.charAt(i) != 9644) {
               return false;
            }
         }

         return true;
      }
   }

   private void releaseBar() {
      Component bar = this.heldBar;
      this.heldBar = null;
      if (bar != null) {
         this.releasing = true;

         try {
            Minecraft.getInstance().gui.getChat().addServerSystemMessage(bar);
         } finally {
            this.releasing = false;
         }
      }
   }

   private static Chest fresh() {
      Chest chest = new Chest();
      chest.seen = System.currentTimeMillis();
      return chest;
   }

   private void open(Minecraft minecraft, LocalPlayer self, BlockPos target, BlockHitResult hit) {
      if (minecraft.gameMode != null) {
         this.opened.put(target.immutable(), System.currentTimeMillis());
         minecraft.gameMode.useItemOn(self, InteractionHand.MAIN_HAND, hit);
         if (this.showClick.get()) {
            self.swing(InteractionHand.MAIN_HAND);
         } else if (self.connection != null) {
            self.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
         }

         Debug.chat("powderchest", "opened chest at " + target.toShortString());
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null && minecraft.gameMode != null) {
         if (this.mode.is("Legit")) {
            this.legit(minecraft, self);
         } else {
            long now = System.currentTimeMillis();
            if (this.swappedFrom >= 0 && now >= this.swapBackAt) {
               this.swapBack(self);
            }

            if (Hollows.inHollows() && !this.chests.isEmpty()) {
               if (!self.hasContainerOpen() && minecraft.screen == null) {
                  if (now >= this.nextOpen) {
                     if (Digs.sameTick()) {
                        Debug.state("powderchest", "state", "holding — a dig went out this tick");
                     } else {
                        Vec3 eye = new Vec3(self.getX(), self.getY() + self.getEyeHeight(), self.getZ());
                        BlockPos best = null;
                        double bestDist = Double.MAX_VALUE;

                        for (Map$Entry<BlockPos, Chest> entry : this.chests.entrySet()) {
                           BlockPos pos = entry.getKey();
                           if (entry.getValue().mine) {
                              Long last = (Long)this.opened.get(pos);
                              if (last == null || now - last >= 2000L) {
                                 double dist = eye.distanceTo(new Vec3(pos.getX(), pos.getY(), pos.getZ()));
                                 if (dist < bestDist) {
                                    bestDist = dist;
                                    best = pos;
                                 }
                              }
                           }
                        }

                        if (best != null && !(bestDist > this.reach.get())) {
                           BlockHitResult hit = HitVectors.hitVector(best, eye);
                           if (hit != null) {
                              if (!this.drillInHand(self)) {
                                 this.swapBackAt = now + 1000L;
                              } else {
                                 this.open(minecraft, self, best, hit);
                                 this.swapBackAt = now + 100L;
                                 this.nextOpen = now + (long)this.delay.get();
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void legit(Minecraft minecraft, LocalPlayer self) {
      boolean chat = minecraft.screen instanceof ChatScreen;
      if (!Hollows.inHollows() || self.hasContainerOpen() || minecraft.screen != null && !chat) {
         this.target = null;
         this.easeBack(self);
         if (!self.hasContainerOpen()) {
            this.swapBack(self);
         }
      } else {
         long now = System.currentTimeMillis();
         if (this.target != null && !this.chests.containsKey(this.target)) {
            this.finish("the chest is gone");
         }

         if (this.target != null && this.requireLook.get() && !onCrosshair(minecraft, this.target)) {
            this.finish("looked away");
         }

         if (this.target == null) {
            this.target = this.requireLook.get() ? this.lookedAtChest(minecraft, self, now) : this.nearestChest(minecraft, self, now);
            if (this.target == null) {
               this.easeBack(self);
               this.swapBack(self);
               return;
            }

            this.pointSince = now;
            this.lastLock = null;
            Debug.chat("powderchest", "legit: on " + this.target.toShortString());
            if (this.turning() && minecraft.gameMode.isDestroying()) {
               minecraft.gameMode.stopDestroyBlock();
            }
         }

         if (!this.greatExplorer.get()) {
            this.pickLock(minecraft, self, now);
         } else if (this.requireLook.get()) {
            this.openByClick(minecraft, self);
         } else {
            this.turnAndClick(minecraft, self, now);
         }
      }
   }

   private static boolean onCrosshair(Minecraft minecraft, BlockPos pos) {
      return minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK && hit.getBlockPos().equals(pos);
   }

   private boolean takeable(LocalPlayer self, BlockPos pos, Chest chest, long now) {
      if (chest != null && chest.mine && now - chest.seen >= (long)this.reaction.get()) {
         Long last = (Long)this.opened.get(pos);
         if (last != null && now - last < 2000L) {
            return false;
         } else {
            double reach = self.blockInteractionRange();
            return self.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach;
         }
      } else {
         return false;
      }
   }

   private BlockPos nearestChest(Minecraft minecraft, LocalPlayer self, long now) {
      Vec3 eye = self.getEyePosition();
      Vec3 view = self.getViewVector(1.0F);
      BlockPos best = null;
      double bestDot = -2.0;

      for (Map$Entry<BlockPos, Chest> entry : this.chests.entrySet()) {
         BlockPos pos = entry.getKey();
         if (this.takeable(self, pos, entry.getValue(), now)) {
            Vec3 front = frontOf(minecraft.level.getBlockState(pos), pos);
            BlockHitResult seen = minecraft.level.clip(new ClipContext(eye, Vec3.atCenterOf(pos), Block.OUTLINE, Fluid.NONE, self));
            if (seen.getType() == Type.BLOCK && seen.getBlockPos().equals(pos)) {
               double dot = view.dot(front.subtract(eye).normalize());
               if (dot > bestDot) {
                  bestDot = dot;
                  best = pos;
               }
            }
         }
      }

      return best == null ? null : best.immutable();
   }

   private void turnAndClick(Minecraft minecraft, LocalPlayer self, long now) {
      BlockHitResult hit = this.holding && SilentAim.heldBy(this) ? this.sentRayOn(minecraft, self, this.target) : null;
      if (now - this.pointSince > 5000L) {
         this.giveUp("it could not be turned onto");
      } else {
         float[] look = RotationUtils.look(self.getEyePosition(), frontOf(minecraft.level.getBlockState(this.target), this.target));
         if (hit == null) {
            if (!this.stepSilently(self, look[0], look[1])) {
               Debug.state("powderchest", "legit", "waiting — " + SilentAim.holder() + " holds the rotation");
            }
         } else {
            this.stepSilently(self, SilentAim.yaw(), SilentAim.pitch());
            if (Digs.sameTick()) {
               Debug.state("powderchest", "legit", "holding the click — a dig went out this tick");
            } else if (minecraft.screen != null) {
               Debug.state("powderchest", "legit", "holding the click — chat is open");
            } else if (this.drillInHand(self)) {
               minecraft.gameMode.useItemOn(self, InteractionHand.MAIN_HAND, hit);
               self.swing(InteractionHand.MAIN_HAND);
               Debug.chat("powderchest", "legit: turned and clicked chest at " + this.target.toShortString());
               this.finish("clicked");
            }
         }
      }
   }

   private BlockHitResult sentRayOn(Minecraft minecraft, LocalPlayer self, BlockPos pos) {
      Vec3 eye = SilentAim.sentEye(self);
      Vec3 end = eye.add(RotationUtils.dir(SilentAim.yaw(), SilentAim.pitch()).scale(self.blockInteractionRange()));
      BlockHitResult hit = minecraft.level.clip(new ClipContext(eye, end, Block.OUTLINE, Fluid.NONE, self));
      return hit.getType() == Type.BLOCK && hit.getBlockPos().equals(pos) ? hit : null;
   }

   private boolean drillInHand(LocalPlayer self) {
      if (!this.jasperDrill.get()) {
         return true;
      } else {
         Integer slot = Hotbar.slotOfId(self, "GEMSTONE_DRILL_4");
         if (slot == null) {
            if (!this.warnedNoDrill) {
               this.warnedNoDrill = true;
               Chat.warn("No Jasper Drill in your hotbar, so chests are opened with what you are holding.");
            }

            return true;
         } else {
            Inventory inventory = self.getInventory();
            if (inventory.getSelectedSlot() == slot) {
               return true;
            } else if (!SilentSwap.free()) {
               return false;
            } else {
               if (this.swappedFrom < 0) {
                  this.swappedFrom = inventory.getSelectedSlot();
               }

               inventory.setSelectedSlot(slot);
               Debug.chat("powderchest", "drill: slot " + this.swappedFrom + " -> " + slot);
               return false;
            }
         }
      }
   }

   private void swapBack(LocalPlayer self) {
      if (this.swappedFrom >= 0) {
         Integer drill = Hotbar.slotOfId(self, "GEMSTONE_DRILL_4");
         Inventory inventory = self.getInventory();
         if (drill != null && inventory.getSelectedSlot() == drill && SilentSwap.free()) {
            inventory.setSelectedSlot(this.swappedFrom);
            Debug.chat("powderchest", "drill: back to slot " + this.swappedFrom);
         }

         this.swappedFrom = -1;
      }
   }

   private BlockPos lookedAtChest(Minecraft minecraft, LocalPlayer self, long now) {
      if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
         BlockPos pos = hit.getBlockPos();
         return this.takeable(self, pos, (Chest)this.chests.get(pos), now) ? pos.immutable() : null;
      } else {
         return null;
      }
   }

   private void openByClick(Minecraft minecraft, LocalPlayer self) {
      boolean onIt = minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK && hit.getBlockPos().equals(this.target);
      if (!onIt) {
         this.finish("looked away");
      } else if (Digs.sameTick()) {
         Debug.state("powderchest", "legit", "holding the click — a dig went out this tick");
      } else if (minecraft.screen != null) {
         Debug.state("powderchest", "legit", "holding the click — chat is open");
      } else if (SilentAim.active()) {
         Debug.state("powderchest", "legit", "holding the click — " + SilentAim.holder() + " holds the rotation");
      } else if (this.drillInHand(self)) {
         minecraft.gameMode.useItemOn(self, InteractionHand.MAIN_HAND, (BlockHitResult)minecraft.hitResult);
         self.swing(InteractionHand.MAIN_HAND);
         Debug.chat("powderchest", "legit: clicked chest at " + this.target.toShortString());
         this.finish("clicked");
      }
   }

   private void pickLock(Minecraft minecraft, LocalPlayer self, long now) {
      this.drillInHand(self);
      Chest chest = (Chest)this.chests.get(this.target);
      Vec3 lock = chest.lock != null && now - chest.lockSeen < 1000L ? chest.lock : null;
      if (lock != null && !lock.equals(this.lastLock)) {
         this.lastLock = lock;
         this.pointSince = now;
         Debug.chat("powderchest", "legit: lock at " + round(lock));
      }

      if (now - this.pointSince > 5000L) {
         this.giveUp(lock == null ? "no lock appeared on it" : "the lock stopped moving");
      } else {
         Vec3 eye = self.getEyePosition();
         Vec3 aimAt = lock != null ? lock.add(0.0, aboveLock(eye, lock), 0.0) : frontOf(minecraft.level.getBlockState(this.target), this.target);
         float[] look = RotationUtils.look(eye, aimAt);
         if (!this.stepSilently(self, look[0], look[1])) {
            Debug.state("powderchest", "legit", "waiting — " + SilentAim.holder() + " holds the rotation");
         } else {
            Debug.state("powderchest", "legit", lock == null ? "waiting for the first lock" : "on the lock");
         }
      }
   }

   static double aboveLock(Vec3 eye, Vec3 lock) {
      return 0.09375 * Math.min(1.0, eye.distanceTo(lock) / 3.0);
   }

   private boolean turning() {
      return this.target != null && this.mode.is("Legit") && (!this.greatExplorer.get() || !this.requireLook.get());
   }

   public static boolean suppressingAttack() {
      AutoPowderChestModule module = I;
      return module != null && module.isEnabled() && module.turning();
   }

   private static Vec3 frontOf(BlockState state, BlockPos pos) {
      Direction facing = (Direction)state.getValueOrElse(ChestBlock.FACING, Direction.UP);
      Vec3 centre = Vec3.atCenterOf(pos);
      return centre.add(facing.getStepX() * 0.45, facing.getStepY() * 0.45 - 0.05, facing.getStepZ() * 0.45);
   }

   private boolean stepSilently(LocalPlayer self, float yaw, float pitch) {
      float fromYaw = this.holding ? SilentAim.yaw() : self.getYRot();
      float fromPitch = this.holding ? SilentAim.pitch() : self.getXRot();
      float dyaw = Math.abs(RotationUtils.wrapDegrees(yaw - fromYaw));
      float dpitch = Math.abs(pitch - fromPitch);
      float maxYaw = Math.min(30.0F, Math.max(1.5F, dyaw * 0.6F));
      float maxPitch = Math.min(30.0F, Math.max(1.5F, dpitch * 0.6F));
      float[] next = RotationUtils.snapStep(fromYaw, fromPitch, yaw, pitch, maxYaw, maxPitch, this.carry);
      if (!SilentAim.set(next[0], next[1], this, true)) {
         this.holding = false;
         return false;
      } else {
         this.holding = true;
         return true;
      }
   }

   private void easeBack(LocalPlayer self) {
      if (this.holding) {
         if (!SilentAim.heldBy(this)) {
            this.holding = false;
         } else if (RotationUtils.angleBetween(SilentAim.yaw(), SilentAim.pitch(), self.getYRot(), self.getXRot()) < 1.0F) {
            this.letGo();
         } else {
            this.stepSilently(self, self.getYRot(), self.getXRot());
         }
      }
   }

   private void finish(String why) {
      if (this.target != null) {
         this.opened.put(this.target, System.currentTimeMillis());
         Debug.chat("powderchest", "legit: done with " + this.target.toShortString() + ", " + why);
      }

      this.target = null;
   }

   private void giveUp(String why) {
      Logger.warn("auto powder chest: left a chest, reason=" + why);
      Chat.warn("Auto Powder Chest left a chest unopened.");
      this.finish(why);
   }

   private void letGo() {
      if (this.holding) {
         SilentAim.release(this);
         this.holding = false;
      }

      this.carry[0] = 0.0F;
      this.carry[1] = 0.0F;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (!this.chests.isEmpty() && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            if (this.highlight.get()) {
               WorldRender.blocks(view, this.chests.keySet(), this.chestColour.argb(), (float)this.thickness.get(), 0.1F);
            }

            long now = System.currentTimeMillis();

            for (Chest chest : this.chests.values()) {
               if (chest.lock != null && now - chest.lockSeen < 1000L) {
                  WorldRender.box(view, AABB.ofSize(chest.lock, 0.12, 0.12, 0.12), this.lockColour.argb(), (float)this.thickness.get(), 0.35F);
               }
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.chests.clear();
      this.snapshot();
      this.opened.clear();
      this.target = null;
      this.letGo();
      this.swappedFrom = -1;
   }

   @Override
   protected void onDisable() {
      this.mined.clear();
      this.dug.clear();
      this.releaseBar();
      this.inLoot = false;
      this.chests.clear();
      this.snapshot();
      this.opened.clear();
      this.nextOpen = 0L;
      this.target = null;
      this.letGo();
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         this.swapBack(self);
      }

      this.swappedFrom = -1;
      this.warnedNoDrill = false;
   }

   private static long firstNumber(String line) {
      long value = 0L;
      boolean seen = false;

      for (int i = 0; i < line.length(); i++) {
         char c = line.charAt(i);
         if (c >= '0' && c <= '9') {
            value = value * 10L + (c - '0');
            seen = true;
         } else if (seen) {
            break;
         }
      }

      return value;
   }

   private static String round(Vec3 at) {
      return String.format(Locale.ROOT, "%.2f %.2f %.2f", at.x, at.y, at.z);
   }
}
