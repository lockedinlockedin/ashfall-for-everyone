package com.notmeower.client.impl.modules.rift;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.combat.MeleeAura;
import com.notmeower.client.impl.modules.mining.PinglessHardstoneModule;
import com.notmeower.client.impl.modules.rift.LivingCave.Auto;
import com.notmeower.client.impl.modules.rift.LivingCave.Stand;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class LivingCave extends SubModule {
   private static final int LAPIS = -14001193;
   private static final int DEFENSIVE = -11141121;
   private static final double DEFENCE_RADIUS = 16.0;
   private static final double SEARCH = 16.0;
   private static final double TOO_CLOSE = 2.5;
   private static final double CHAIN_STEP = 3.0;
   private static final long CHAIN_WAIT = 3000L;
   private static final List<String> MOBS = List.of("Autonull", "Autocap", "Autochest", "Autopants", "Autoboots");
   private static final long RING_MEMORY_MS = 60000L;
   private static final double ON_TOP_SLACK = 0.3;
   private static final int PUNCH_GAP = 10;
   private static final int MINE_GIVE_UP = 200;
   private static final float SPEED = 0.4F;
   private static final float MAX_TURN = 30.0F;
   private static final int ICE = -5908225;
   private static final long FROZILLE_FIGHT_MS = 30000L;
   private static final double FROZEN_RADIUS = 12.0;
   private static final double FROZILLE_NEAR = 3.0;
   private static final long ICE_LIFE_MS = 12000L;
   private static final int RESTRIKE_TICKS = 10;
   private static final int MAX_STRIKES = 3;
   private static final int CUBE_MAX_SIDE = 2;
   private static final int RIGHT_CLICK_DELAY = 4;
   private static final double PUNGI_RANGE = 10.0;
   private static final int CALM_CLICKS = 2;
   private static final int SNAKE_MAX = 64;
   private static final long SNAKE_FRESH_MS = 2000L;
   private static final String PUNGI = "FROZEN_WATER_PUNGI";
   private static final int SNAKE_TAIL = -12814081;
   private static final int SNAKE_HEAD = -1;
   public final BooleanSetting livingMetal = this.register(
      new BooleanSetting("Living Metal Aura", false)
         .describe(
            "After you mine a lapis ore in the Living Cave yourself, keeps mining the next one each time it appears, without turning you, so the chain keeps going until it stops."
         )
   );
   public final BooleanSetting autonullAura = this.register(
      new BooleanSetting("Autonull Aura", false)
         .describe(
            "Once an Autonull or an armour upgrade mob throws up its shield blocks, breaks them for you, and punches away any of them that get too close. Autonull glass breaks from anywhere in reach; the upgrade mobs' diamond only while you stand where that mob needs: on them, under the helmet mob's, inside the chestplate mob's ring. It never kills them: your Skyblock Aura waits until the blocks are gone, then finishes it."
         )
   );
   public final BooleanSetting autoFrozille = this.register(
      new BooleanSetting("Auto Frozille", false)
         .describe(
            "When a Frozille you are fighting shuts itself in ice, breaks the ice before it explodes. If you are holding a pickaxe it switches to another hotbar item first, which breaks ice faster, and back after. Ice that was already there is left alone."
         )
   );
   public final BooleanSetting autoSnake = this.register(
      new BooleanSetting("Auto Snake", false)
         .describe(
            "While you hold the Frozen Water Pungi near a Living Metal Snake, calms it and breaks it with the pickaxe from your hotbar from the tail to the head, swapping back to the pungi between blocks, for a Living Metal Heart. Snakes too high to reach are left alone."
         )
   );
   private final Set<Integer> attackedBodies = ConcurrentHashMap.newKeySet();
   private final Map<BlockPos, Long> snakeGlass = new HashMap();
   private final Map<BlockPos, Long> snakeHeads = new HashMap();
   private final Map<BlockPos, Long> snakeSteps = new HashMap();
   private final List<BlockPos> snake = new ArrayList();
   private BlockPos snakeHead;
   private BlockPos snakeTail;
   private int calmClicks;
   private int lastCalmTick;
   private long lastCalmAt;
   private BlockPos snakeDigAt;
   private int clickIn;
   private boolean snaking;
   private boolean snakeDig;
   private volatile int attackedId = -1;
   private volatile long attackedAt;
   private Vec3 frozilleAt;
   private long frozilleHitAt;
   private final Map<BlockPos, Long> frozen = new HashMap();
   private BlockPos cubeMin;
   private BlockPos cubeMax;
   private long cubeAt;
   private final Map<BlockPos, Integer> struck = new HashMap();
   private final Map<BlockPos, Integer> strikes = new HashMap();
   private final Set<BlockPos> givenUp = new HashSet();
   private boolean freezing;
   private int swapBack = -1;
   private int swappedTo = -1;
   private BooleanSetting swapFor;
   private boolean noSwapLogged;
   private Auto target;
   private boolean engaged;
   private final Map<BlockPos, Long> diamondsThrown = new HashMap();
   private final Map<BlockPos, Block> thrown = new ConcurrentHashMap();
   private final Set<String> particlesSeen = ConcurrentHashMap.newKeySet();
   private final List<BlockPos> defences = new ArrayList();
   private BlockPos mining;
   private Block miningKind;
   private boolean manual;
   private int miningTicks;
   private BlockPos manualStart;
   private BlockPos chainLast;
   private long chainAt;
   private int chainCount;
   private final Map<BlockPos, Long> spawned = new HashMap();
   private int punchIn;
   private boolean aiming;
   private float yawRemainder;
   private float pitchRemainder;
   private static boolean ownClick;

   public LivingCave() {
      super("Living Cave", false);
      this.toggle().describe("Helpers for the Rift's Living Cave.");
   }

   public static boolean breaking() {
      RiftQolModule rift = RiftQolModule.I;
      if (rift != null && rift.isEnabled()) {
         LivingCave cave = rift.livingCave;
         return cave.active() && (cave.engaged || cave.chainLast != null || cave.freezing || cave.snaking);
      } else {
         return false;
      }
   }

   public static boolean suppressingInput() {
      return breaking() && !ownClick;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      if (this.punchIn > 0) {
         this.punchIn--;
      }

      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      boolean chat = minecraft.screen instanceof ChatScreen;
      if (self != null
         && level != null
         && minecraft.gameMode != null
         && (minecraft.screen == null || chat)
         && LocationUtils.isCurrentArea(Island.RIFT)
         && !RiftQolModule.heldByOthers()) {
         long now = System.currentTimeMillis();
         if (this.mining != null && !level.getBlockState(this.mining).is(this.miningKind)) {
            BlockPos done = this.mining;
            boolean ore = this.miningKind == Blocks.LAPIS_ORE;
            Logger.info(this.label() + ": mined " + done.toShortString() + " in " + this.miningTicks + " ticks" + (this.manual ? " (by hand)" : ""));
            this.stopMining(minecraft, self, level);
            if (ore && this.chainLast != null) {
               this.chainLast = done;
               this.chainAt = now;
               this.chainCount++;
               Logger.info("living metal aura: chain at " + this.chainCount);
            }
         }

         if (this.manualStart != null && !level.getBlockState(this.manualStart).is(Blocks.LAPIS_ORE)) {
            if (this.livingMetal.get() && this.chainLast == null) {
               this.chainLast = this.manualStart;
               this.chainAt = now;
               this.chainCount = 1;
               Logger.info("living metal aura: node started at " + this.manualStart.toShortString());
            }

            this.manualStart = null;
         }

         boolean playerMining = BlockInteraction.active() && this.mining == null;
         Vec3 eye = SilentAim.sentEye(self);
         if (this.livingMetal.get() && !playerMining && this.chainTick(minecraft, self, level, eye, now)) {
            this.endBlockPhase(minecraft, self, level);
            this.endFrozille(minecraft, self, level);
            this.endSnake(minecraft, self, level);
         } else {
            this.endChain(minecraft, self, level);
            if (this.autoFrozille.get() && !chat && !playerMining && this.frozilleTick(minecraft, self, level, eye, now)) {
               this.endSnake(minecraft, self, level);
               this.endBlockPhase(minecraft, self, level);
            } else {
               this.endFrozille(minecraft, self, level);
               if (this.autoSnake.get() && !chat && !playerMining && this.snakeTick(minecraft, self, level, eye, now)) {
                  this.endBlockPhase(minecraft, self, level);
               } else {
                  this.endSnake(minecraft, self, level);
                  if (!this.autonullAura.get() || chat || playerMining || !this.autonullTick(minecraft, self, level, eye)) {
                     this.endBlockPhase(minecraft, self, level);
                     this.releaseAim();
                  }
               }
            }
         }
      } else {
         this.standDown();
      }
   }

   private boolean autonullTick(Minecraft minecraft, LocalPlayer self, ClientLevel level, Vec3 eye) {
      Auto pick = this.thrown.isEmpty() ? null : this.autonull(level, self, eye);
      if (pick == null) {
         if (this.target != null) {
            Logger.info("autonull aura: " + this.target.name() + "'s blocks gone, handing back");
         }

         return false;
      } else {
         if (this.target == null || this.target.body() != pick.body()) {
            Logger.info(
               "autonull aura: blocks up, taking over "
                  + pick.name()
                  + " body="
                  + pick.body().getType().toShortString()
                  + " at "
                  + pick.body().blockPosition().toShortString()
                  + " blocks="
                  + this.defences.size()
            );
         }

         this.target = pick;
         BlockPos block = this.minable(self, eye, this.target);
         if (block == null) {
            if (this.engaged) {
               Logger.info(
                  "autonull aura: no "
                     + this.target.name()
                     + " block minable from here ("
                     + this.target.stand().name().toLowerCase(Locale.ROOT)
                     + ", "
                     + this.defences.size()
                     + " up), standing by"
               );
            }

            this.engaged = false;
            if (this.miningKind != null && this.miningKind != Blocks.LAPIS_ORE) {
               this.stopMining(minecraft, self, level);
            }

            this.releaseAim();
            return true;
         } else {
            if (!this.engaged) {
               Logger.info("autonull aura: " + this.target.name() + "'s block minable, mining");
            }

            this.engaged = true;
            LivingEntity close = null;
            if (this.punchIn == 0) {
               double bestSq = 6.25;

               for (Auto mob : autonulls(level, self)) {
                  double distanceSq = mob.body().getBoundingBox().distanceToSqr(eye);
                  if (distanceSq <= bestSq) {
                     close = mob.body();
                     bestSq = distanceSq;
                  }
               }
            }

            if (close == null) {
               this.mineAt(minecraft, self, level, eye, block, this.target.shield());
               return true;
            } else {
               this.stopMining(minecraft, self, level);
               AABB box = close.getBoundingBox();
               double reach = self.entityInteractionRange();
               AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
               float wireYaw = sent.ashfall$lastSentYRot();
               float wirePitch = sent.ashfall$lastSentXRot();
               Vec3 look = RotationUtils.dir(wireYaw, wirePitch);
               boolean lands = box.contains(eye) || box.clip(eye, eye.add(look.scale(reach))).isPresent();
               if (!this.turn(eye, box.getCenter(), wireYaw, wirePitch)) {
                  return true;
               } else {
                  if (lands && !Digs.sameTick() && !MeleeAura.suppressingInput()) {
                     minecraft.gameMode.attack(self, close);
                     self.swing(InteractionHand.MAIN_HAND);
                     this.punchIn = 10;
                     Logger.info("autonull aura: punched it away, distance=" + String.format(Locale.ROOT, "%.2f", Math.sqrt(box.distanceToSqr(eye))));
                  }

                  return true;
               }
            }
         }
      }
   }

   private boolean frozilleTick(Minecraft minecraft, LocalPlayer self, ClientLevel level, Vec3 eye, long now) {
      this.resolveFrozilleHit(level);
      if (this.frozen.isEmpty()) {
         return false;
      } else {
         this.frozen.entrySet().removeIf(entry -> now - (Long)entry.getValue() > 12000L || !ice(level.getBlockState((BlockPos)entry.getKey())));
         this.sweepCube(level, now);
         if (this.frozen.isEmpty()) {
            if (this.freezing) {
               Logger.info("auto frozille: ice gone");
            }

            this.endCube();
            return false;
         } else {
            int tick = self.tickCount;
            Iterator<BlockPos> it = this.frozen.keySet().iterator();

            while (it.hasNext()) {
               BlockPos pos = (BlockPos)it.next();
               Integer at = (Integer)this.struck.get(pos);
               if ((Integer)this.strikes.getOrDefault(pos, 0) >= 3 && at != null && tick - at >= 10) {
                  it.remove();
                  this.givenUp.add(pos);
                  Logger.info("auto frozille: " + pos.toShortString() + " still ice after 3 strikes, leaving it");
               }
            }

            if (this.frozen.isEmpty()) {
               Logger.info("auto frozille: nothing left to break");
               this.endCube();
               return false;
            } else {
               double range = HitVectors.interactionRange(self);
               BlockPos block = null;
               BlockHitResult face = null;
               boolean inReach = false;
               double best = range;

               for (BlockPos pos : this.frozen.keySet()) {
                  double reach = HitVectors.cubeReach(eye, pos);
                  if (!(reach > range)) {
                     inReach = true;
                     Integer at = (Integer)this.struck.get(pos);
                     if (!(reach > best) && (at == null || tick - at >= 10) && (Integer)this.strikes.getOrDefault(pos, 0) < 3) {
                        BlockHitResult hit = HitVectors.hitVector(pos, eye);
                        if (hit != null) {
                           block = pos;
                           face = hit;
                           best = reach;
                        }
                     }
                  }
               }

               if (!inReach) {
                  if (this.freezing) {
                     Logger.info("auto frozille: no ice in reach (" + this.frozen.size() + " up), standing by");
                  }

                  return false;
               } else {
                  if (!this.freezing) {
                     Logger.info("auto frozille: " + this.frozen.size() + " ice up, breaking");
                  }

                  this.freezing = true;
                  if (this.mining != null) {
                     this.stopMining(minecraft, self, level);
                  }

                  if (block != null && this.offPickaxe(self) && !Digs.sameTick() && !MeleeAura.suppressingInput()) {
                     BlockPos target = block;
                     Direction side = face.getDirection();
                     ((MultiPlayerGameModeAccessor)minecraft.gameMode)
                        .ashfall$startPrediction(level, sequence -> new ServerboundPlayerActionPacket(Action.START_DESTROY_BLOCK, target, side, sequence));
                     self.swing(InteractionHand.MAIN_HAND);
                     Digs.sent();
                     this.struck.put(target, tick);
                     int count = (Integer)this.strikes.merge(target, 1, Integer::sum);
                     Logger.info("auto frozille: struck " + target.toShortString() + (count > 1 ? ", strike " + count : ""));
                     return true;
                  } else {
                     return true;
                  }
               }
            }
         }
      }
   }

   private void endCube() {
      this.cubeMin = null;
      this.cubeMax = null;
      this.struck.clear();
      this.strikes.clear();
      this.givenUp.clear();
   }

   private void sweepCube(ClientLevel level, long now) {
      if (this.cubeMin != null) {
         if (now - this.cubeAt > 12000L) {
            this.cubeMin = null;
            this.cubeMax = null;
         } else if (this.cubeMax.getX() - this.cubeMin.getX() <= 2
            && this.cubeMax.getY() - this.cubeMin.getY() <= 2
            && this.cubeMax.getZ() - this.cubeMin.getZ() <= 2) {
            for (BlockPos pos : BlockPos.betweenClosed(this.cubeMin, this.cubeMax)) {
               if (!this.frozen.containsKey(pos) && !this.givenUp.contains(pos) && ice(level.getBlockState(pos))) {
                  BlockPos at = pos.immutable();
                  this.frozen.put(at, this.cubeAt);
                  Logger.info("auto frozille: ice at " + at.toShortString() + " in the cube with no update, taking it");
               }
            }
         }
      }
   }

   private boolean offPickaxe(LocalPlayer self) {
      Inventory inventory = self.getInventory();
      if (!pickaxe(inventory.getSelectedItem())) {
         return true;
      } else {
         for (int slot = 0; slot < 9; slot++) {
            if (!pickaxe(inventory.getItem(slot))) {
               if (this.swapBack < 0) {
                  this.swapBack = inventory.getSelectedSlot();
               }

               inventory.setSelectedSlot(slot);
               this.swappedTo = slot;
               this.swapFor = this.autoFrozille;
               Logger.info("auto frozille: swapped off the pickaxe to slot " + slot);
               return false;
            }
         }

         if (!this.noSwapLogged) {
            Logger.info("auto frozille: nothing on the hotbar but pickaxes, breaking with one");
            this.noSwapLogged = true;
         }

         return true;
      }
   }

   private static boolean pickaxe(ItemStack stack) {
      return PinglessHardstoneModule.mining(stack) || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains("pickaxe");
   }

   private static boolean ice(BlockState state) {
      return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE);
   }

   private void resolveFrozilleHit(ClientLevel level) {
      int id = this.attackedId;
      if (id >= 0) {
         this.attackedId = -1;
         Entity hit = level.getEntity(id);
         if (hit != null) {
            if (isFrozille(hit) || !level.getEntities(hit, hit.getBoundingBox().inflate(3.0), LivingCave::isFrozille).isEmpty()) {
               if (this.frozilleAt == null || this.attackedAt - this.frozilleHitAt > 30000L) {
                  Logger.info("auto frozille: fighting a Frozille, body=" + hit.getType().toShortString() + " at " + hit.blockPosition().toShortString());
               }

               this.frozilleAt = hit.position();
               this.frozilleHitAt = this.attackedAt;
            }
         }
      }
   }

   private static boolean isFrozille(Entity entity) {
      String text = SlayerBoss.nametagText(entity);
      return text != null && text.contains("Frozille");
   }

   private boolean snakeTick(Minecraft minecraft, LocalPlayer self, ClientLevel level, Vec3 eye, long now) {
      if (this.clickIn > 0) {
         this.clickIn--;
      }

      Inventory inventory = self.getInventory();
      if (this.swapFor == this.autoSnake && inventory.getSelectedSlot() != this.swappedTo) {
         this.swapBack = -1;
         this.swappedTo = -1;
         this.swapFor = null;
      }

      int pungi = this.swapFor == this.autoSnake ? this.swapBack : inventory.getSelectedSlot();
      if (!ItemTags.skyblockId(inventory.getItem(pungi)).toUpperCase(Locale.ROOT).contains("FROZEN_WATER_PUNGI")) {
         if (this.snaking) {
            Logger.info("auto snake: the pungi was put away, letting go");
         }

         return false;
      } else if (!this.snakeAt(level, eye, HitVectors.interactionRange(self))) {
         if (this.snaking) {
            Logger.info("auto snake: snake gone or out of range");
         }

         return false;
      } else {
         int pickaxe = -1;

         for (int slot = 0; slot < 9 && pickaxe < 0; slot++) {
            if (pickaxe(inventory.getItem(slot))) {
               pickaxe = slot;
            }
         }

         if (pickaxe < 0) {
            if (!this.noSwapLogged) {
               Logger.info("auto snake: holding the pungi at a snake, but no pickaxe on the hotbar");
               this.noSwapLogged = true;
            }

            return false;
         } else {
            if (!this.snaking) {
               Logger.info(
                  "auto snake: taking a snake of "
                     + this.snake.size()
                     + " ("
                     + this.snake.stream().filter(this.snakeSteps::containsKey).count()
                     + " seen stepped into), head "
                     + BuiltInRegistries.BLOCK.getKey(level.getBlockState(this.snakeHead).getBlock()).getPath()
                     + " at "
                     + this.snakeHead.toShortString()
                     + ", tail "
                     + BuiltInRegistries.BLOCK.getKey(level.getBlockState(this.snakeTail).getBlock()).getPath()
                     + " at "
                     + this.snakeTail.toShortString()
               );
               this.snaking = true;
               this.calmClicks = 0;
            }

            AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
            float wireYaw = sent.ashfall$lastSentYRot();
            float wirePitch = sent.ashfall$lastSentXRot();
            if (!this.turn(eye, Vec3.atCenterOf(this.snakeHead), wireYaw, wirePitch)) {
               return true;
            } else {
               boolean moved = this.calmClicks >= 2 && (Long)this.snakeHeads.getOrDefault(this.snakeHead, 0L) > this.lastCalmAt;
               if (moved) {
                  Logger.info("auto snake: the snake moved after the calm, calming again");
                  if (this.snakeDig) {
                     this.stopMining(minecraft, self, level);
                  }

                  this.calmClicks = 0;
               }

               if (this.snakeDigAt != null && !this.snakeDig) {
                  this.snakeDigAt = null;
                  this.calmClicks = Math.min(this.calmClicks, 1);
               }

               if (this.calmClicks < 2) {
                  if (this.snakeDig) {
                     this.stopMining(minecraft, self, level);
                  }

                  if (!this.hold(self, pungi)) {
                     return true;
                  } else if (this.clickIn <= 0 && !Digs.sameTick() && !MeleeAura.suppressingInput()) {
                     Vec3 look = RotationUtils.dir(wireYaw, wirePitch);
                     if (new AABB(this.snakeHead).clip(eye, eye.add(look.scale(10.0))).isEmpty()) {
                        return true;
                     } else {
                        this.calm(minecraft, self);
                        this.calmClicks++;
                        this.lastCalmTick = self.tickCount;
                        this.lastCalmAt = now;
                        this.clickIn = 4;
                        Logger.info(
                           "auto snake: pungi on the head, click "
                              + this.calmClicks
                              + ", distance "
                              + String.format(Locale.ROOT, "%.1f", Math.sqrt(Vec3.atCenterOf(this.snakeHead).distanceToSqr(eye)))
                        );
                        return true;
                     }
                  } else {
                     return true;
                  }
               } else if (HitVectors.cubeReach(eye, this.snakeTail) > HitVectors.interactionRange(self)) {
                  if (this.snakeDig) {
                     this.stopMining(minecraft, self, level);
                  }

                  return true;
               } else {
                  if (!this.snakeDig && this.mining != null) {
                     this.stopMining(minecraft, self, level);
                  }

                  if (!this.snakeDig && !this.hold(self, pickaxe)) {
                     return true;
                  } else {
                     BlockPos tail = this.snakeTail;
                     this.snakeDig = true;
                     this.mineAt(minecraft, self, level, eye, tail, level.getBlockState(tail).getBlock());
                     this.snakeDig = this.mining != null && tail.equals(this.mining);
                     if (this.snakeDig) {
                        this.snakeDigAt = tail;
                     }

                     return true;
                  }
               }
            }
         }
      }
   }

   private boolean hold(LocalPlayer self, int slot) {
      Inventory inventory = self.getInventory();
      if (inventory.getSelectedSlot() == slot) {
         return true;
      } else {
         if (this.swapBack < 0) {
            this.swapBack = inventory.getSelectedSlot();
         }

         inventory.setSelectedSlot(slot);
         this.swappedTo = slot;
         this.swapFor = this.autoSnake;
         return false;
      }
   }

   private void calm(Minecraft minecraft, LocalPlayer self) {
      float cameraYaw = self.getYRot();
      float cameraPitch = self.getXRot();
      HitResult crosshair = minecraft.hitResult;
      Entity crosshairEntity = minecraft.crosshairPickEntity;
      RotationUtils.face(self, SilentAim.sentYaw(self), SilentAim.sentPitch(self));

      try {
         HitResult pick = self.raycastHitResult(1.0F, self);
         if (pick.getType() != Type.ENTITY) {
            minecraft.hitResult = pick;
            minecraft.crosshairPickEntity = null;
            ownClick = true;
            ((AccessorMinecraft)minecraft).ashfall$startUseItem();
            return;
         }
      } finally {
         ownClick = false;
         self.setYRot(cameraYaw);
         self.setXRot(cameraPitch);
         minecraft.hitResult = crosshair;
         minecraft.crosshairPickEntity = crosshairEntity;
      }
   }

   private boolean snakeAt(ClientLevel level, Vec3 eye, double reach) {
      this.snake.clear();
      this.snakeTail = null;
      double rangeSq = 100.0;
      BlockPos head = this.snakeHead != null
            && level.getBlockState(this.snakeHead).is(Blocks.LAPIS_BLOCK)
            && Vec3.atCenterOf(this.snakeHead).distanceToSqr(eye) <= rangeSq
            && lowEnough(this.snakeHead, eye, reach)
         ? this.snakeHead
         : null;
      if (head == null) {
         long fresh = System.currentTimeMillis() - 2000L;
         Vec3 from = this.snakeHead != null ? Vec3.atCenterOf(this.snakeHead) : eye;
         double best = Double.MAX_VALUE;

         for (Map$Entry<BlockPos, Long> entry : this.snakeHeads.entrySet()) {
            Vec3 at = Vec3.atCenterOf((Vec3i)entry.getKey());
            if (entry.getValue() >= fresh
               && !(at.distanceToSqr(eye) > rangeSq)
               && lowEnough(entry.getKey(), eye, reach)
               && level.getBlockState(entry.getKey()).is(Blocks.LAPIS_BLOCK)) {
               double distance = at.distanceToSqr(from);
               if (distance < best) {
                  head = entry.getKey();
                  best = distance;
               }
            }
         }
      }

      this.snakeHead = head;
      if (head == null) {
         return false;
      } else {
         ArrayDeque<BlockPos> queue = new ArrayDeque();
         Map<BlockPos, Integer> depth = new HashMap();
         queue.add(head);
         depth.put(head, 0);

         while (!queue.isEmpty() && depth.size() < 64) {
            BlockPos at = (BlockPos)queue.poll();
            int d = (Integer)depth.get(at);

            for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
               if (!depth.containsKey(next) && this.snakeBody(level, next)) {
                  BlockPos found = next.immutable();
                  depth.put(found, d + 1);
                  queue.add(found);
               }
            }
         }

         this.snake.addAll(depth.keySet());
         this.snakeTail = this.tailOf(head, depth);
         return true;
      }
   }

   private BlockPos tailOf(BlockPos head, Map<BlockPos, Integer> depth) {
      BlockPos tail = head;
      long tailStep = Long.MAX_VALUE;
      int tailDepth = -1;

      for (Map$Entry<BlockPos, Integer> entry : depth.entrySet()) {
         if (!entry.getKey().equals(head)) {
            long step = (Long)this.snakeSteps.getOrDefault(entry.getKey(), Long.MIN_VALUE);
            if (step < tailStep || step == tailStep && entry.getValue() > tailDepth) {
               tail = entry.getKey();
               tailStep = step;
               tailDepth = entry.getValue();
            }
         }
      }

      return tail;
   }

   private static boolean lowEnough(BlockPos pos, Vec3 eye, double reach) {
      return pos.getY() - eye.y <= reach;
   }

   private boolean snakeBody(ClientLevel level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      return state.is(Blocks.BLUE_STAINED_GLASS) || state.is(Blocks.LIGHT_BLUE_STAINED_GLASS) && this.snakeGlass.containsKey(pos);
   }

   private static boolean snakeBlock(BlockState state) {
      return state.is(Blocks.BLUE_STAINED_GLASS) || state.is(Blocks.LIGHT_BLUE_STAINED_GLASS);
   }

   private void endSnake(Minecraft minecraft, LocalPlayer self, ClientLevel level) {
      if (this.snakeDig) {
         this.stopMining(minecraft, self, level);
      }

      if (this.snaking) {
         this.releaseAim();
      }

      if (this.swapFor == this.autoSnake) {
         this.restoreSlot(self);
      }

      this.snaking = false;
      this.snake.clear();
      this.snakeHead = null;
      this.snakeTail = null;
      this.snakeDigAt = null;
      this.calmClicks = 0;
   }

   private void endFrozille(Minecraft minecraft, LocalPlayer self, ClientLevel level) {
      this.freezing = false;
      if (this.frozen.isEmpty() && this.swapFor == this.autoFrozille) {
         this.restoreSlot(self);
      }
   }

   private void restoreSlot(LocalPlayer self) {
      if (this.swapBack >= 0) {
         if (self != null && self.getInventory().getSelectedSlot() == this.swappedTo) {
            self.getInventory().setSelectedSlot(this.swapBack);
            Logger.info((this.swapFor == this.autoSnake ? "auto snake" : "auto frozille") + ": back to slot " + this.swapBack);
         }

         this.swapBack = -1;
         this.swappedTo = -1;
         this.swapFor = null;
      }
   }

   private boolean chainTick(Minecraft minecraft, LocalPlayer self, ClientLevel level, Vec3 eye, long now) {
      if (this.chainLast == null) {
         return false;
      } else {
         this.spawned.keySet().removeIf(posx -> !level.getBlockState(posx).is(Blocks.LAPIS_ORE));
         if (this.miningKind == Blocks.LAPIS_ORE && this.mining != null) {
            this.chainAt = now;
            this.mineAt(minecraft, self, level, eye, this.mining, Blocks.LAPIS_ORE);
            return true;
         } else {
            BlockPos next = null;
            double best = Double.MAX_VALUE;

            for (BlockPos pos : this.spawned.keySet()) {
               double step = pos.distSqr(this.chainLast);
               if (step <= 9.0 && step < best) {
                  next = pos;
                  best = step;
               }
            }

            if (next != null && HitVectors.cubeReach(eye, next) <= HitVectors.interactionRange(self)) {
               this.mineAt(minecraft, self, level, eye, next, Blocks.LAPIS_ORE);
               return true;
            } else if (now - this.chainAt > 3000L) {
               Logger.info(
                  "living metal aura: chain over at "
                     + this.chainCount
                     + (next == null ? ", no next ore" : ", next ore at " + next.toShortString() + " out of reach")
               );
               this.endChain(minecraft, self, level);
               return false;
            } else {
               this.releaseAim();
               return true;
            }
         }
      }
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundAttackPacket attack) {
         this.attackedAt = System.currentTimeMillis();
         this.attackedId = attack.entityId();
         this.attackedBodies.add(attack.entityId());
      } else if (event.getPacket() instanceof ServerboundPlayerActionPacket action && this.chainLast == null && this.livingMetal.get() && this.mining == null) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            if (action.getAction() == Action.START_DESTROY_BLOCK && level.getBlockState(action.getPos()).is(Blocks.LAPIS_ORE)) {
               this.manualStart = action.getPos().immutable();
            } else if (action.getAction() == Action.ABORT_DESTROY_BLOCK && action.getPos().equals(this.manualStart)) {
               this.manualStart = null;
            }
         }
      }
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      boolean oreWas = event.oldState().is(Blocks.LAPIS_ORE);
      boolean oreIs = event.newState().is(Blocks.LAPIS_ORE);
      if (oreIs && !oreWas && this.livingMetal.get() && LocationUtils.isCurrentArea(Island.RIFT)) {
         BlockPos pos = event.pos().immutable();
         this.spawned.put(pos, System.currentTimeMillis());
         if (this.chainLast != null) {
            Logger.info(
               "living metal aura: ore placed at "
                  + pos.toShortString()
                  + ", "
                  + String.format(Locale.ROOT, "%.1f", Math.sqrt(pos.distSqr(this.chainLast)))
                  + " from the last"
            );
         }
      }

      boolean lapisIs = event.newState().is(Blocks.LAPIS_BLOCK);
      if (lapisIs != event.oldState().is(Blocks.LAPIS_BLOCK)) {
         if (!lapisIs) {
            this.snakeHeads.remove(event.pos());
         } else if (this.autoSnake.get() && LocationUtils.isCurrentArea(Island.RIFT)) {
            if (this.snakeHeads.size() > 1024) {
               long old = System.currentTimeMillis() - 300000L;
               this.snakeHeads.values().removeIf(at -> at < old);
            }

            this.snakeHeads.put(event.pos().immutable(), System.currentTimeMillis());
            if (this.snakeSteps.size() > 4096) {
               long old = System.currentTimeMillis() - 300000L;
               this.snakeSteps.values().removeIf(at -> at < old);
            }

            this.snakeSteps.put(event.pos().immutable(), System.currentTimeMillis());
         }
      }

      if (!lapisIs && !snakeBlock(event.newState())) {
         this.snakeSteps.remove(event.pos());
      }

      boolean glassIs = snakeBlock(event.newState());
      if (glassIs != snakeBlock(event.oldState()) || glassIs && !event.newState().is(event.oldState().getBlock())) {
         if (!glassIs) {
            this.snakeGlass.remove(event.pos());
         } else if (this.autoSnake.get() && LocationUtils.isCurrentArea(Island.RIFT)) {
            if (snakeBlock(event.oldState())) {
               this.snakeGlass.putIfAbsent(event.pos().immutable(), System.currentTimeMillis());
            } else {
               if (this.snakeGlass.size() > 4096) {
                  long old = System.currentTimeMillis() - 300000L;
                  this.snakeGlass.values().removeIf(at -> at < old);
               }

               this.snakeGlass.put(event.pos().immutable(), System.currentTimeMillis());
            }
         }
      }

      if (ice(event.newState())
         && !ice(event.oldState())
         && this.autoFrozille.get()
         && LocationUtils.isCurrentArea(Island.RIFT)
         && Minecraft.getInstance().level != null) {
         this.frozenPlaced(event.pos().immutable(), event.newState().getBlock(), Minecraft.getInstance().level);
      }

      Block shield = shield(event.newState());
      Block before = shield(event.oldState());
      if (shield != before) {
         BlockPos pos = event.pos().immutable();
         if (shield == null) {
            this.thrown.remove(pos);
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            if (this.autonullAura.get() && minecraft.player != null && minecraft.level != null && LocationUtils.isCurrentArea(Island.RIFT)) {
               this.thrown.put(pos, shield);
               if (shield == Blocks.DIAMOND_BLOCK) {
                  long now = System.currentTimeMillis();
                  this.diamondsThrown.values().removeIf(at -> now - at > 60000L);
                  this.diamondsThrown.put(pos, now);
               }

               String near = null;

               for (Auto mob : autonulls(minecraft.level, minecraft.player)) {
                  if (mob.shield() == shield && mob.body().position().distanceToSqr(Vec3.atCenterOf(pos)) <= 256.0) {
                     near = mob.name();
                  }
               }

               Logger.info(
                  "autonull aura: "
                     + BuiltInRegistries.BLOCK.getKey(shield).getPath()
                     + " placed at "
                     + pos.toShortString()
                     + (near != null ? " by " + near : ", no mob throwing it recognised within 16")
               );
            }
         }
      }
   }

   private void frozenPlaced(BlockPos pos, Block block, ClientLevel level) {
      this.resolveFrozilleHit(level);
      long now = System.currentTimeMillis();
      if (this.frozilleAt != null && now - this.frozilleHitAt <= 30000L && !this.givenUp.contains(pos)) {
         double distance = Math.sqrt(Vec3.atCenterOf(pos).distanceToSqr(this.frozilleAt));
         if (distance > 12.0) {
            Logger.info(
               "auto frozille: ice placed at "
                  + pos.toShortString()
                  + " "
                  + String.format(Locale.ROOT, "%.1f", distance)
                  + " from the Frozille, too far to be its"
            );
         } else {
            if (this.frozen.isEmpty()) {
               Logger.info(
                  "auto frozille: "
                     + BuiltInRegistries.BLOCK.getKey(block).getPath()
                     + " placed at "
                     + pos.toShortString()
                     + ", "
                     + String.format(Locale.ROOT, "%.1f", distance)
                     + " from the Frozille"
               );
            }

            this.frozen.put(pos, now);
            this.cubeMin = this.cubeMin == null
               ? pos
               : new BlockPos(Math.min(this.cubeMin.getX(), pos.getX()), Math.min(this.cubeMin.getY(), pos.getY()), Math.min(this.cubeMin.getZ(), pos.getZ()));
            this.cubeMax = this.cubeMax == null
               ? pos
               : new BlockPos(Math.max(this.cubeMax.getX(), pos.getX()), Math.max(this.cubeMax.getY(), pos.getY()), Math.max(this.cubeMax.getZ(), pos.getZ()));
            this.cubeAt = now;
         }
      }
   }

   private static Block shield(BlockState state) {
      if (state.is(Blocks.LIGHT_BLUE_STAINED_GLASS)) {
         return Blocks.LIGHT_BLUE_STAINED_GLASS;
      } else {
         return state.is(Blocks.DIAMOND_BLOCK) ? Blocks.DIAMOND_BLOCK : null;
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (!this.thrown.isEmpty() && event.getPacket() instanceof ClientboundLevelParticlesPacket particles) {
         String var7 = BuiltInRegistries.PARTICLE_TYPE.getKey(particles.getParticle().getType()) + "";
         if (!this.particlesSeen.contains(var7)) {
            Vec3 at = new Vec3(particles.getX(), particles.getY(), particles.getZ());

            for (BlockPos pos : this.thrown.keySet()) {
               if (Vec3.atCenterOf(pos).distanceToSqr(at) <= 2.25) {
                  if (this.particlesSeen.add(var7)) {
                     Logger.info("autonull aura: particle " + var7 + " at thrown block " + pos.toShortString());
                  }

                  return;
               }
            }
         }
      }
   }

   private BlockPos minable(LocalPlayer self, Vec3 eye, Auto mob) {
      double range = HitVectors.interactionRange(self);
      if (this.mining != null
         && this.miningKind == mob.shield()
         && this.defences.contains(this.mining)
         && HitVectors.cubeReach(eye, this.mining) <= range
         && standsRight(self, this.mining, mob.stand(), this.ringAround(this.mining))) {
         return this.mining;
      } else {
         BlockPos block = null;
         double best = range;

         for (BlockPos candidate : this.defences) {
            double reach = HitVectors.cubeReach(eye, candidate);
            if (reach <= best && standsRight(self, candidate, mob.stand(), this.ringAround(candidate))) {
               block = candidate;
               best = reach;
            }
         }

         return block;
      }
   }

   private List<BlockPos> ringAround(BlockPos pos) {
      List<BlockPos> ring = new ArrayList();

      for (BlockPos thrownAt : this.diamondsThrown.keySet()) {
         if (Math.abs(thrownAt.getX() - pos.getX()) <= 2 && Math.abs(thrownAt.getZ() - pos.getZ()) <= 2 && Math.abs(thrownAt.getY() - pos.getY()) <= 1) {
            ring.add(thrownAt);
         }
      }

      if (!ring.contains(pos)) {
         ring.add(pos);
      }

      return ring;
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static boolean standsRight(LocalPlayer self, BlockPos pos, Stand stand, Collection<BlockPos> ring) {
      AABB box = self.getBoundingBox();
      switch (stand.ordinal()) {
         case 0:
            return true;
         case 3:
            if (!(pos.getY() + 1 <= box.minY) && !(pos.getY() >= box.maxY)) {
               int minX = Integer.MAX_VALUE;
               int maxX = Integer.MIN_VALUE;
               int minZ = Integer.MAX_VALUE;
               int maxZ = Integer.MIN_VALUE;

               for (BlockPos block : ring) {
                  minX = Math.min(minX, block.getX());
                  maxX = Math.max(maxX, block.getX());
                  minZ = Math.min(minZ, block.getZ());
                  maxZ = Math.max(maxZ, block.getZ());
               }

               Vec3 middle = box.getCenter();
               return middle.x > minX && middle.x < maxX + 1 && middle.z > minZ && middle.z < maxZ + 1;
            }

            return false;
         default:
            boolean inLine = box.maxX > pos.getX() - 0.3 && box.minX < pos.getX() + 1 + 0.3 && box.maxZ > pos.getZ() - 0.3 && box.minZ < pos.getZ() + 1 + 0.3;
            if (!inLine) {
               return false;
            } else if (stand == Stand.UNDER) {
               return pos.getY() >= box.maxY - 0.2;
            } else {
               double above = box.minY - pos.getY();
               return above >= 0.5 && above <= 2.5;
            }
      }
   }

   private void mineAt(Minecraft minecraft, LocalPlayer self, ClientLevel level, Vec3 eye, BlockPos block, Block kind) {
      double range = HitVectors.interactionRange(self);
      if (this.mining != null && (!this.mining.equals(block) || HitVectors.cubeReach(eye, this.mining) > range)) {
         this.stopMining(minecraft, self, level);
      }

      if (HitVectors.cubeReach(eye, block) > range) {
         this.releaseAim();
      } else {
         this.releaseAim();
         BlockHitResult hit = HitVectors.hitVector(block, eye);
         if (hit == null) {
            if (this.mining != null) {
               this.stopMining(minecraft, self, level);
            }
         } else if (!MeleeAura.suppressingInput()) {
            if (this.mining == null) {
               if (Digs.sameTick()) {
                  return;
               }

               if (self.blockActionRestricted(level, block, minecraft.gameMode.getPlayerMode())) {
                  ((MultiPlayerGameModeAccessor)minecraft.gameMode)
                     .ashfall$startPrediction(
                        level, sequence -> new ServerboundPlayerActionPacket(Action.START_DESTROY_BLOCK, block, hit.getDirection(), sequence)
                     );
                  this.manual = true;
               } else {
                  boolean swings = minecraft.gameMode.continueDestroyBlock(block, hit.getDirection());
                  if (!minecraft.gameMode.isDestroying()) {
                     if (swings) {
                        self.swing(InteractionHand.MAIN_HAND);
                     }

                     return;
                  }

                  this.manual = false;
               }

               this.mining = block;
               this.miningKind = kind;
               this.miningTicks = 0;
               Logger.info(this.label() + ": mining " + block.toShortString() + (this.manual ? " by hand" : ""));
            } else {
               if (++this.miningTicks > 200) {
                  Logger.info(this.label() + ": " + block.toShortString() + " not mined in 200 ticks, starting again");
                  this.stopMining(minecraft, self, level);
                  return;
               }

               if (!this.manual) {
                  minecraft.gameMode.continueDestroyBlock(block, hit.getDirection());
               }
            }

            self.swing(InteractionHand.MAIN_HAND);
            Digs.sent();
         }
      }
   }

   private String label() {
      if (this.snakeDig) {
         return "auto snake";
      } else {
         return this.miningKind == Blocks.LAPIS_ORE ? "living metal aura" : "autonull aura";
      }
   }

   private void stopMining(Minecraft minecraft, LocalPlayer self, ClientLevel level) {
      if (this.mining != null) {
         if (minecraft.gameMode != null) {
            if (!this.manual) {
               minecraft.gameMode.stopDestroyBlock();
            } else if (level.getBlockState(this.mining).is(this.miningKind) && self.connection != null) {
               self.connection.send(new ServerboundPlayerActionPacket(Action.ABORT_DESTROY_BLOCK, this.mining, Direction.DOWN));
            }
         }

         this.mining = null;
         this.miningKind = null;
         this.manual = false;
         this.miningTicks = 0;
         this.snakeDig = false;
      }
   }

   private Auto autonull(ClientLevel level, LocalPlayer self, Vec3 eye) {
      List<Auto> mobs = autonulls(level, self);
      mobs.sort(
         Comparator.comparingInt(mobx -> mobx.shield() == Blocks.DIAMOND_BLOCK ? 0 : 1)
            .thenComparingDouble(mobx -> mobx.body().getBoundingBox().distanceToSqr(eye))
      );
      Auto standBy = null;

      for (Auto mob : mobs) {
         if (!(mob.body().getBoundingBox().distanceToSqr(eye) > 256.0)) {
            this.findDefences(level, mob.body(), mob.shield());
            if (!this.defences.isEmpty()) {
               if (this.minable(self, eye, mob) != null) {
                  return mob;
               }

               if (standBy == null) {
                  standBy = mob;
               }
            }
         }
      }

      if (standBy != null) {
         this.findDefences(level, standBy.body(), standBy.shield());
      }

      return standBy;
   }

   private static List<Auto> autonulls(ClientLevel level, LocalPlayer self) {
      List<Auto> mobs = new ArrayList();

      for (Entity tag : level.getEntities(
         self, self.getBoundingBox().inflate(16.0), entity -> !(entity instanceof LivingEntity) || entity instanceof ArmorStand
      )) {
         String text = SlayerBoss.nametagText(tag);
         if (text != null) {
            String name = null;

            for (String candidate : MOBS) {
               if (text.contains(candidate)) {
                  name = candidate;
                  break;
               }
            }

            if (name != null) {
               LivingEntity body = bodyUnder(level, self, tag);
               if (body != null) {
                  Stand stand = switch (name) {
                     case "Autonull" -> Stand.ANY;
                     case "Autocap" -> Stand.UNDER;
                     case "Autochest" -> Stand.INSIDE;
                     default -> Stand.ON;
                  };
                  mobs.add(new Auto(body, name, stand == Stand.ANY ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.DIAMOND_BLOCK, stand));
               }
            }
         }
      }

      return mobs;
   }

   private static LivingEntity bodyUnder(ClientLevel level, LocalPlayer self, Entity tag) {
      Vec3 at = tag.position();
      AABB column = new AABB(at.x - 0.6, at.y - 3.0, at.z - 0.6, at.x + 0.6, at.y + 0.5, at.z + 0.6);
      LivingEntity best = null;
      double bestSq = Double.MAX_VALUE;

      for (Entity entity : level.getEntities(tag, column, other -> other instanceof LivingEntity && !(other instanceof ArmorStand) && other != self)) {
         double distanceSq = entity.position().distanceToSqr(at);
         if (distanceSq < bestSq && ((LivingEntity)entity).isAlive()) {
            best = (LivingEntity)entity;
            bestSq = distanceSq;
         }
      }

      return best;
   }

   private void findDefences(ClientLevel level, LivingEntity body, Block shield) {
      this.defences.clear();
      Vec3 centre = body.position();

      for (Map$Entry<BlockPos, Block> entry : this.thrown.entrySet()) {
         BlockPos pos = entry.getKey();
         if (!level.getBlockState(pos).is(entry.getValue())) {
            this.thrown.remove(pos);
         } else if (entry.getValue() == shield && Vec3.atCenterOf(pos).distanceToSqr(centre) <= 256.0) {
            this.defences.add(pos);
         }
      }
   }

   private boolean turn(Vec3 eye, Vec3 point, float fromYaw, float fromPitch) {
      float[] want = RotationUtils.look(eye, point);
      float factor = 0.4F * (0.85F + (float)Math.random() * 0.3F);
      float yawDelta = Math.clamp(RotationUtils.wrapDegrees(want[0] - fromYaw) * factor, -30.0F, 30.0F);
      float pitchDelta = Math.clamp((want[1] - fromPitch) * factor, -18.0F, 18.0F);
      float gcd = RotationUtils.gcd();
      if (gcd > 0.0F) {
         float yawSum = yawDelta + this.yawRemainder;
         float pitchSum = pitchDelta + this.pitchRemainder;
         yawDelta = Math.round(yawSum / gcd) * gcd;
         pitchDelta = Math.round(pitchSum / gcd) * gcd;
         this.yawRemainder = yawSum - yawDelta;
         this.pitchRemainder = pitchSum - pitchDelta;
      }

      this.aiming = SilentAim.set(fromYaw + yawDelta, Math.clamp(fromPitch + pitchDelta, -90.0F, 90.0F), this, true);
      return this.aiming;
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         if (!this.defences.isEmpty() || this.miningKind == Blocks.LAPIS_ORE || !this.frozen.isEmpty() || this.snakeHead != null) {
            WorldRender$View view = WorldRender.camera();
            if (view != null) {
               if (this.target != null && this.attackedBodies.contains(this.target.body().getId())) {
                  for (BlockPos block : this.defences) {
                     WorldRender.boxKeepFill(view, new AABB(block), -11141121, 1.5F, 0.15F);
                  }
               }

               if (this.snakeHead != null) {
                  WorldRender.boxKeepFill(view, new AABB(this.snakeHead), -1, 1.5F, 0.1F);
                  if (this.snakeTail != null && !this.snakeTail.equals(this.snakeHead)) {
                     WorldRender.boxKeepFill(view, new AABB(this.snakeTail), -12814081, 1.5F, 0.15F);
                  }
               }

               if (this.miningKind == Blocks.LAPIS_ORE && this.mining != null) {
                  WorldRender.boxKeepFill(view, new AABB(this.mining), -14001193, 1.5F, 0.15F);
               }

               for (BlockPos block : this.frozen.keySet()) {
                  WorldRender.boxKeepFill(view, new AABB(block), -5908225, 1.5F, 0.15F);
               }
            }
         }
      }
   }

   private void releaseAim() {
      if (this.aiming) {
         SilentAim.release(this);
         this.aiming = false;
      }

      this.yawRemainder = 0.0F;
      this.pitchRemainder = 0.0F;
   }

   private void standDown() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         this.stopMining(minecraft, minecraft.player, minecraft.level);
      }

      this.mining = null;
      this.miningKind = null;
      this.releaseAim();
      this.target = null;
      this.engaged = false;
      this.defences.clear();
      this.chainLast = null;
      this.manualStart = null;
      this.freezing = false;
      this.snaking = false;
      this.snake.clear();
      this.snakeHead = null;
      this.snakeTail = null;
      this.calmClicks = 0;
      this.restoreSlot(minecraft.player);
   }

   private void endBlockPhase(Minecraft minecraft, LocalPlayer self, ClientLevel level) {
      if (!this.snakeDig && (this.miningKind == Blocks.LIGHT_BLUE_STAINED_GLASS || this.miningKind == Blocks.DIAMOND_BLOCK)) {
         this.stopMining(minecraft, self, level);
      }

      this.target = null;
      this.engaged = false;
      this.defences.clear();
   }

   private void endChain(Minecraft minecraft, LocalPlayer self, ClientLevel level) {
      if (this.miningKind == Blocks.LAPIS_ORE) {
         this.stopMining(minecraft, self, level);
      }

      this.chainLast = null;
      this.chainCount = 0;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.mining = null;
      this.standDown();
      this.thrown.clear();
      this.diamondsThrown.clear();
      this.spawned.clear();
      this.frozen.clear();
      this.endCube();
      this.frozilleAt = null;
      this.attackedId = -1;
      this.attackedBodies.clear();
      this.snakeGlass.clear();
      this.snakeHeads.clear();
      this.snakeSteps.clear();
   }

   @Override
   protected void onDisable() {
      this.standDown();
      this.thrown.clear();
      this.diamondsThrown.clear();
      this.spawned.clear();
      this.frozen.clear();
      this.endCube();
      this.frozilleAt = null;
      this.attackedId = -1;
      this.attackedBodies.clear();
      this.snakeGlass.clear();
      this.snakeHeads.clear();
      this.snakeSteps.clear();
      this.noSwapLogged = false;
      this.punchIn = 0;
   }

   public BlockPos miningBlock() {
      return this.mining;
   }

   public int chainCount() {
      return this.chainLast == null ? 0 : this.chainCount;
   }

   public int frozenCount() {
      return this.frozen.size();
   }

   public LivingEntity autonullTarget() {
      return this.target == null ? null : this.target.body();
   }
}
