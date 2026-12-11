package com.notmeower.client.impl.modules.movement;

import com.mojang.blaze3d.vertex.PoseStack;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.movement.ScaffoldModule.2;
import com.notmeower.client.impl.modules.movement.ScaffoldModule.Need;
import com.notmeower.client.impl.modules.movement.ScaffoldModule.Target;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.MoveFix;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorLivingEntity;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.Plane;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class ScaffoldModule extends HudElementModule {
   public static ScaffoldModule I;
   private static final String TELLY = "Telly";
   private static final String NORMAL = "Normal";
   private static final String SNAP = "Snap";
   private static final String ANDROMEDA = "Andromeda";
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "Telly", "Telly", "Normal", "Snap", "Andromeda")
         .describe(
            "Telly jumps for you and turns round in the air to build, staying at your height; hold jump to build upwards instead. Normal walks and keeps looking back. Snap keeps looking where you walk so you can sprint, and turns to the block only for the moment it places it. Andromeda (experimental) builds a roof as well as a floor and sprint-jumps under it, so every jump is short and quick: stand still at the edge and it puts up a post behind you to hang the roof from, then walk. Straight lines only, two blocks for every block you cross."
         )
   );
   private final BooleanSetting keepY = this.register(
      new BooleanSetting("Keep Y", true)
         .describe("Keeps building at the height you started from while you jump. Off, every jump that clears a block builds one higher, so you climb.")
   );
   private final NumberSetting turnSpeed = this.register(
      new NumberSetting("Turn Speed", 60.0, 15.0, 180.0, 5.0, "°").describe("How far your head may turn in one tick while building.")
   );
   private final NumberSetting tellyTicks = this.register(
      new NumberSetting("Telly Ticks", 1.0, 0.0, 6.0, 1.0).describe("How many ticks after a jump you keep looking ahead before turning round to build.")
   );
   private final BooleanSetting funny = this.register(
      new BooleanSetting("Funny", false)
         .describe("Does a frontflip every time it jumps, landing on your feet. Only you see it, and it changes nothing about where you go.")
   );
   private final BooleanSetting tower = this.register(new BooleanSetting("Tower", true).describe("Hold jump without moving to build straight up."));
   private final BooleanSetting strafe45 = this.register(
      new BooleanSetting("45 Strafe", true)
         .describe("Walks the bridge the way good players do, half a key off the line, which is about 2% faster. Your view does not move.")
   );
   private final BooleanSetting clutch = this.register(
      new BooleanSetting("Clutch", true).describe("Catches you when you fall or get knocked off: turns as fast as it has to and puts a block under you.")
   );
   private final BooleanSetting sneakAtEdges = this.register(
      new BooleanSetting("Sneak At Edges", true).describe("Crouches for a moment at an edge the next block is not ready for, so you do not walk off.")
   );
   private final BooleanSetting autoSwitch = this.register(
      new BooleanSetting("Switch To Blocks", true).describe("Picks the biggest stack of blocks in your hotbar when you are not holding one.")
   );
   private final BooleanSetting visuals = this.register(
      new BooleanSetting("Visuals", true)
         .describe(
            "Shows a see-through block where the next one will go, lights up the face it goes onto, and makes each block bounce into place as it is put down."
         )
   );
   private final BooleanSetting blockCounter = this.register(
      new BooleanSetting("Block Counter", true).describe("Shows how many blocks are left in your hotbar while Scaffold is on. Move it in Edit HUD.")
   );
   private final BooleanSetting debugLog = this.register(
      new BooleanSetting("Debug Log", false)
         .devOnly()
         .describe(
            "Writes everything Scaffold does to a file in ashfall/scaffold and shows what it is aiming at, so a run that goes wrong can be sent and looked at."
         )
   );
   private final ScaffoldVisuals look = new ScaffoldVisuals();
   private static final int CENTRED = -10;
   private int blocksLeft = -1;
   private int blocksMost;
   private int blockColour = -660241;
   private float counterWidth;
   private final ScaffoldRecorder recorder = new ScaffoldRecorder();
   private final ScaffoldModule.Decision d = new ScaffoldModule.Decision();
   private boolean fallNoted;
   private static final double PRE_AIM_PAST = 0.1;
   private static final double FACE_MARGIN = 0.15;
   private static final int FACE_GRID = 7;
   private static final int SEARCH = 5;
   private static final double DIAGONAL = 1.15;
   private static final double REACH_MARGIN = 0.3;
   private final ScaffoldDoomed doomed = new ScaffoldDoomed();
   private static final double MAX_GOAL_DISTANCE = 6.0;
   private static final float RELEASE_WITHIN = 1.5F;
   private static final Direction[] SUPPORTS = new Direction[]{Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
   private final Random random = new Random();
   private final float[] carry = new float[2];
   private boolean aiming;
   private float aimYaw;
   private float aimPitch;
   private int layer = Integer.MIN_VALUE;
   private int airTicks;
   private boolean jumped;
   private boolean climbJump;
   private Target snapArmed;
   private boolean sneaking;
   private int sneakTicks;
   private int sincePlace = 1073741823;
   private BlockPos jitterCell;
   private double jitterAcross;
   private double jitterHeight;
   private int originalSlot = -1;
   private int switchedTo = -1;
   private int placed;
   private String status = "off";
   private boolean autoJump;
   private boolean rearmJump;
   private boolean sprintJump;
   private boolean jumpSoon;
   private float flipTicks;
   private int flipAge;
   private int faults;
   private static final int ROOF = 3;
   private Vec3 groundPush;
   private Vec3 headMotion;
   private boolean headOnGround;
   private float strafeSide;
   private static final int AIR_HORIZON = 24;
   private static final int GROUND_HORIZON = 8;
   private static final double[] FOOTPRINT = new double[]{-0.2, 0.2};
   private static final double[] HITBOX = new double[]{-0.29, 0.29};
   private static final double ACROSS_COST = 60.0;
   private static final double FOLLOW_UP_COST = 360.0;
   private static final double HEIGHT_COST = 8.0;
   private float walkYaw = Float.NaN;
   private static final double HEADING_COST = 2.0;
   private static final double HEADING_JITTER = 6.0;
   private float jitterYaw;
   private static final int HOLD_BETWEEN_BLOCKS = 20;
   private static final ClassValue<Boolean> INTERACTIVE = new ClassValue<Boolean>() {
      protected Boolean computeValue(Class<?> type) {
         for (Class<?> c = type; c != null && c != Block.class; c = c.getSuperclass()) {
            try {
               c.getDeclaredMethod("useWithoutItem", BlockState.class, Level.class, BlockPos.class, Player.class, BlockHitResult.class);
               return true;
            } catch (NoSuchMethodException var4) {
            }
         }

         return false;
      }
   };
   private static final float FLICK = 45.0F;
   private float sentYawBefore = Float.NaN;
   private float sentPitchBefore;
   private float lastStep;
   private static final double URGENT_TURN = 180.0;

   public ScaffoldModule() {
      super("Scaffold", "Places blocks under you as you walk off an edge", Category.MOVEMENT, -1, -10, -10);
      I = this;
      this.tag("bed wars", "sky wars");
      this.tellyTicks.visibleWhen(() -> this.mode.is("Telly"));
      this.funny.visibleWhen(() -> this.mode.is("Telly"));
      this.keepY.visibleWhen(() -> !this.mode.is("Telly") && !this.mode.is("Andromeda"));
      this.sneakAtEdges.visibleWhen(() -> !this.mode.is("Snap") && !this.mode.is("Andromeda"));
   }

   public static Input adjustInput(Input current) {
      ScaffoldModule module = I;
      if (module != null && module.isEnabled()) {
         boolean jump = module.rearmJump ? false : module.autoJump || current.jump();
         boolean sprint = module.sprintJump || current.sprint();
         return jump == current.jump() && sprint == current.sprint()
            ? current
            : new Input(current.forward(), current.backward(), current.left(), current.right(), jump, current.shift(), sprint);
      } else {
         return current;
      }
   }

   public String status() {
      return this.status;
   }

   public int placed() {
      return this.placed;
   }

   @Override
   protected void onEnable() {
      this.doomed.clear();
      this.sincePlace = 1073741823;
      this.aiming = false;
      this.layer = Integer.MIN_VALUE;
      this.airTicks = 0;
      this.strafeSide = 0.0F;
      this.flipTicks = 0.0F;
      this.flipAge = 0;
      this.placed = 0;
      this.originalSlot = -1;
      this.switchedTo = -1;
      this.snapArmed = null;
      this.status = "on";
      this.fallNoted = false;
      this.look.clear();
      this.blocksLeft = -1;
      this.blocksMost = 0;
      if (this.debugLog.get()) {
         this.recorder.start(this);
      }
   }

   @Override
   protected void onDisable() {
      this.letGo("off");
      this.sneakAtEdge(Minecraft.getInstance(), false);
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && this.originalSlot >= 0 && self.getInventory().getSelectedSlot() == this.switchedTo) {
         self.getInventory().setSelectedSlot(this.originalSlot);
      }

      this.originalSlot = -1;
      this.switchedTo = -1;
      this.snapArmed = null;
      this.flipTicks = 0.0F;
      this.flipAge = 0;
      this.status = "off";
      this.recorder.stop("Scaffold switched off");
      this.d.reset();
      this.look.clear();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.recorder.event("world changed (joined, left or switched server)");
      this.doomed.clear();
      SilentAim.release(this);
      this.aiming = false;
      this.layer = Integer.MIN_VALUE;
      this.look.clear();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (this.debugLog.get() != this.recorder.active()) {
         if (this.debugLog.get()) {
            this.recorder.start(this);
         } else {
            this.recorder.stop("Debug Log switched off");
         }
      }

      this.d.reset();
      this.autoJump = false;
      this.rearmJump = false;
      this.sprintJump = false;
      this.jumpSoon = false;
      if (Minecraft.getInstance().player != null) {
         this.measureStep(Minecraft.getInstance().player);
      }

      try {
         this.tick();
      } catch (RuntimeException var3) {
         if (this.faults++ % 200 == 0) {
            Logger.error(
               "scaffold tick failed error=" + var3 + " at=" + (var3.getStackTrace().length > 0 ? var3.getStackTrace()[0] : "?") + " count=" + this.faults
            );
         }

         this.recorder.error(var3 + " at " + (var3.getStackTrace().length > 0 ? var3.getStackTrace()[0] : "?"));
         this.letGo("error");
      }

      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && this.recorder.active()) {
         this.noteFall(self);
         this.recorder.tickLine(self, this.traceLine(self));
      }

      if (self != null) {
         this.countBlocks(self);
      }

      if (this.d.target != null) {
         this.look.aim(this.d.target.cell, this.d.target.support, this.d.target.face, this.d.now != null, this.d.clutching, this.blockColour);
      } else {
         this.look.none();
      }
   }

   private void countBlocks(LocalPlayer self) {
      Inventory inventory = self.getInventory();
      int count = 0;

      for (int i = 0; i < Inventory.getSelectionSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (buildable(stack)) {
            count += stack.getCount();
         }
      }

      int slot = blockSlot(self);
      int colour = slot < 0 ? this.blockColour : ScaffoldVisuals.colourOf(((BlockItem)inventory.getItem(slot).getItem()).getBlock().defaultBlockState());
      if (count != this.blocksLeft || colour != this.blockColour) {
         this.blocksLeft = count;
         this.blocksMost = Math.max(this.blocksMost, count);
         this.blockColour = colour;
         SkijaRenderer.wake();
      }
   }

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      if (this.visuals.get()) {
         this.look.gizmos(Screens.worldOverlaysVisible() && !Minecraft.getInstance().options.hideGui);
      }
   }

   public static void submitBlocks(PoseStack poses, SubmitNodeCollector collector, Vec3 camera) {
      ScaffoldModule module = I;
      if (module != null && module.isEnabled() && module.visuals.get()) {
         module.look.submit(poses, collector, camera);
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      int count = this.blocksLeft;
      if (count < 0 && Minecraft.getInstance().screen instanceof HudEditorScreen) {
         count = 64;
      }

      if (this.blockCounter.get() && count >= 0) {
         int level = count >= 64 ? Theme.GREEN : (count >= 32 ? -1515408 : (count >= 16 ? -20416 : Theme.RED));
         String number = String.valueOf(count);
         String label = count == 1 ? " block" : " blocks";
         float size = 10.0F;
         float numberWidth = SkijaRenderer.textWidth(number, size);
         float w = 19.0F + numberWidth + SkijaRenderer.textWidth(label, size) + 7.0F;
         float h = size + 12.0F;
         SkijaRenderer.rect(0.0F, 0.0F, w, h, -1341255402, 4.0F);
         SkijaRenderer.rect(6.0F, 5.0F, 8.0F, 8.0F, 0xFF000000 | this.blockColour, 2.0F);
         SkijaRenderer.text(number, 19.0F, 4.0F, size, level);
         SkijaRenderer.text(label, 19.0F + numberWidth, 4.0F, size, Theme.MUTED);
         float track = w - 12.0F;
         float fill = this.blocksMost <= 0 ? 1.0F : Math.min(1.0F, (float)count / this.blocksMost);
         SkijaRenderer.rect(6.0F, h - 5.0F, track, 2.0F, 1090519039, 1.0F);
         if (fill > 0.0F) {
            SkijaRenderer.rect(6.0F, h - 5.0F, Math.max(2.0F, track * fill), 2.0F, level, 1.0F);
         }

         outSize[0] = w;
         outSize[1] = h;
         this.counterWidth = w * this.scaleFactor();
      } else {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      }
   }

   private boolean centred() {
      return this.posX.get() == -10.0 && this.posY.get() == -10.0;
   }

   @Override
   public float x() {
      return this.centred() ? Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2.0F - this.counterWidth / 2.0F : super.x();
   }

   @Override
   public float y() {
      return this.centred() ? Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2.0F + 22.0F : super.y();
   }

   private void noteFall(LocalPlayer self) {
      if (self.onGround()) {
         this.fallNoted = false;
      } else {
         if (!this.fallNoted && this.layer != Integer.MIN_VALUE && self.getY() < this.layer + 1 - 1.2) {
            this.fallNoted = true;
            this.recorder
               .fell(
                  String.format(
                     Locale.ROOT, "below the bridge: y=%.2f layer=%d at %.2f,%.2f status=%s", self.getY(), this.layer, self.getX(), self.getZ(), this.status
                  )
               );
         }
      }
   }

   @EventHandler
   private void onSent(PacketSentEvent event) {
      this.recorder.sent(event.getPacket());
   }

   @EventHandler
   private void onReceived(PacketReceivedEvent event) {
      this.recorder.received(event.getPacket());
      this.doomed.received(event.getPacket());
   }

   private void tick() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      Level level = minecraft.level;
      if (self != null && level != null && minecraft.gameMode != null) {
         if (minecraft.screen == null && !self.isPassenger() && !self.getAbilities().flying && !self.isSpectator()) {
            this.sincePlace++;
            String newlyDoomed = this.doomed.tick();
            if (newlyDoomed != null) {
               this.recorder.event("not building on " + newlyDoomed + ": the server took back what it stands on");
            }

            Options options = minecraft.options;
            boolean space = options.keyJump.isDown();
            Vec3 keys = intended(self, options);
            boolean towering = this.tower.get() && space && (keys == null || penned(self, keys));
            this.d.keys = keyString(options);
            this.d.towering = towering;
            if (self.onGround()) {
               this.layer = Mth.floor(self.getY() - 0.5);
               this.airTicks = 0;
               this.jumped = false;
               this.flipTicks = 0.0F;
               this.flipAge = 0;
            } else {
               if (this.airTicks == 0) {
                  this.jumped = self.getDeltaMovement().y > 0.2;
               }

               this.airTicks++;
               if (this.layer == Integer.MIN_VALUE) {
                  this.layer = Mth.floor(self.getY()) - 1;
               }

               if (this.flipTicks > 0.0F) {
                  this.flipAge++;
               }
            }

            int slot = blockSlot(self);
            if (slot < 0) {
               this.letGo("no blocks");
               this.sneakAtEdge(minecraft, false);
            } else if (!this.mode.is("Andromeda") || !this.andromeda(minecraft, self, level, options, keys, slot)) {
               boolean playerSneak = options.keyShift.isDown() && !this.sneaking;
               boolean tellyFoot = this.mode.is("Telly") && !towering && !playerSneak && self.onGround() && keys != null;
               boolean jumpLandsShort = tellyFoot && !space && need(level, predict(self, keys, true), this.layer) != null;
               boolean starting = jumpLandsShort && this.sincePlace >= 20;
               boolean edge = starting && atEdge(level, self, keys, this.layer);
               boolean wantJump = tellyFoot && (space || jumpLandsShort && (!starting || edge));
               boolean runUp = starting && !edge;
               boolean jumpReady = ((AccessorLivingEntity)self).ashfall$getNoJumpDelay() <= 1;
               this.rearmJump = wantJump && !jumpReady;
               this.autoJump = wantJump && jumpReady && !space;
               boolean jumpHeld = wantJump ? jumpReady : space;
               this.sprintJump = tellyFoot && jumpHeld;
               boolean jumpDue = jumpHeld || wantJump;
               this.jumpSoon = jumpDue;
               List<Vec3> path = predict(self, keys, jumpHeld);
               boolean climbNow = this.mode.is("Telly") ? space : !this.keepY.get();
               if (self.onGround()) {
                  this.climbJump = climbNow;
               }

               boolean climb = towering || (self.onGround() ? climbNow : this.climbJump);
               int buildLayer = this.layer + (climb && apex(path) >= this.layer + 2 ? 1 : 0);
               if (this.funny.get() && wantJump && jumpHeld) {
                  this.armFlip(path, buildLayer);
               }

               this.walkYaw = this.mode.is("Normal") && !towering && keys != null ? (float)Math.toDegrees(Math.atan2(-keys.x, keys.z)) + 180.0F : Float.NaN;
               Vec3 eye = SilentAim.sentEye(self);
               double reach = HitVectors.interactionRange(self) - 0.3;
               boolean jumpsOnLanding = space || this.mode.is("Telly") && keys != null && !towering && !playerSneak;
               int landingDelay = jumpsOnLanding && !self.onGround() ? ((AccessorLivingEntity)self).ashfall$getNoJumpDelay() : 0;
               Need need = apex(path) >= buildLayer + 1 - 0.001 ? need(level, path, buildLayer, FOOTPRINT, landingDelay) : null;
               Target target = need == null ? null : this.best(level, self, eye, need.point, buildLayer, reach, towering);
               this.d.path = path;
               this.d.apex = apex(path);
               boolean clutching = false;
               if (this.clutch.get()
                  && !self.onGround()
                  && self.getDeltaMovement().y < 0.0
                  && target == null
                  && (need != null || self.getY() < buildLayer + 1 - 0.001)) {
                  this.walkYaw = Float.NaN;

                  for (int below = Mth.floor(self.getY()) - 1; below >= Mth.floor(eye.y - reach); below--) {
                     Need lower = need(level, path, below);
                     if (lower == null) {
                        break;
                     }

                     Target catcher = this.best(level, self, eye, lower.point, below, reach, true);
                     if (catcher != null) {
                        need = lower;
                        target = catcher;
                        buildLayer = below;
                        clutching = true;
                        break;
                     }
                  }
               }

               boolean telly = this.mode.is("Telly") && !towering;
               boolean climbing = buildLayer > this.layer;
               this.d.buildLayer = buildLayer;
               this.d.need = need;
               this.d.target = target;
               this.d.clutching = clutching;
               this.d.climbing = climbing;
               this.d.slot = slot;
               if (this.mode.is("Snap") && !towering) {
                  this.snap(minecraft, self, level, eye, path, need, target, buildLayer, clutching, reach, slot, keys);
               } else {
                  this.snapArmed = null;
                  if (!telly || clutching || (self.onGround() ? !jumpHeld && !runUp : !this.jumped || climbing || !(this.airTicks <= this.tellyTicks.get()))) {
                     if (need == null) {
                        if (towering && this.aiming) {
                           this.status = "tower: holding";
                           this.hold(self);
                        } else if (this.aiming && !telly && keys != null && this.sincePlace < 20) {
                           this.status = "holding";
                           this.hold(self);
                        } else if (!this.strafe(self, keys, self.onGround() && !jumpDue, "45 strafe")) {
                           this.turnBack(self, "nothing to build");
                        }

                        this.sneakAtEdge(minecraft, false);
                     } else if (target == null) {
                        this.turnBack(self, "no support in reach");
                        this.sneakAtEdge(minecraft, edgeAhead(level, self, path, buildLayer, jumpDue));
                     } else {
                        if (!this.aiming) {
                           this.aimYaw = RotationUtils.wireYaw(self);
                           this.aimPitch = ((AccessorLocalPlayer)self).ashfall$lastSentXRot();
                           this.carry[0] = 0.0F;
                           this.carry[1] = 0.0F;
                        }

                        float lastYaw = this.aimYaw;
                        float lastPitch = this.aimPitch;
                        Vec3 eyeNext = eye.add(((Vec3)path.get(1)).subtract((Vec3)path.get(0)));
                        Target now = this.clickable(level, self, eye, target, reach, eyeNext);
                        boolean reachedLast = now != null && HitVectors.rayReaches(eye, lastYaw, lastPitch, now.support, reach);
                        Target next = now != null && reachedLast ? null : this.clickable(level, self, eyeNext, target, reach, null);
                        Target toward = now != null && reachedLast ? now : (next != null ? next : (now != null ? now : target));
                        float towardYaw = RotationUtils.unwrap(toward.yaw, this.aimYaw);
                        float distance = RotationUtils.angleBetween(this.aimYaw, this.aimPitch, towardYaw, toward.pitch);
                        boolean held = self.onGround() && !jumpDue && this.sneakAtEdges.get();
                        Need fall = clutching ? need : need(level, path, buildLayer, HITBOX);
                        boolean urgent = this.clutch.get()
                           && (clutching || !held && fall != null && fall.tick <= Math.ceil(distance / (this.turnSpeed.get() * 0.75)) + 1.0);
                        if (urgent && now != null) {
                           toward = now;
                           towardYaw = RotationUtils.unwrap(now.yaw, this.aimYaw);
                        }

                        this.d.now = now;
                        this.d.reachedLast = reachedLast;
                        this.d.fall = fall;
                        this.d.urgent = urgent;
                        this.d.toward = toward == now ? "click" : (toward == next ? "next-eye" : "pre-aim");
                        Vec3 heading = ((Vec3)path.get(1)).subtract((Vec3)path.get(0));
                        double flat = Math.hypot(heading.x, heading.z);
                        boolean diagonal = flat > 0.001 && (Math.abs(heading.x) + Math.abs(heading.z)) / flat > 1.15;
                        boolean fast = urgent || telly && !self.onGround() && (climbing || diagonal);
                        float[] step = RotationUtils.snapStep(
                           this.aimYaw, this.aimPitch, towardYaw, toward.pitch, this.speed(fast), this.speed(fast), this.carry
                        );
                        if (!this.claim(step[0], step[1])) {
                           this.aiming = false;
                           this.status = "aim held by " + SilentAim.holder();
                        } else {
                           this.aiming = true;
                           this.aimYaw = step[0];
                           this.aimPitch = step[1];
                           boolean placedNow = false;
                           String what = clutching ? "clutch " : (urgent ? "urgent " : "");
                           if (now == null) {
                              this.status = what + "pre-aim " + target.cell.toShortString();
                           } else if (slot == self.getInventory().getSelectedSlot() || this.autoSwitch.get() && urgent) {
                              if (!urgent && !reachedLast) {
                                 this.status = what + "settling on " + now.support.toShortString();
                              } else {
                                 if (slot != self.getInventory().getSelectedSlot()) {
                                    this.switchTo(self, slot);
                                 }

                                 placedNow = this.place(minecraft, self, level, eye, now, reach, lastYaw, lastPitch, what);
                              }
                           } else if (!this.autoSwitch.get()) {
                              this.status = "not holding blocks";
                           } else {
                              this.switchTo(self, slot);
                              this.status = "switch to slot " + slot;
                           }

                           this.sneakAtEdge(minecraft, !placedNow && edgeAhead(level, self, path, buildLayer, jumpDue));
                        }
                     }
                  } else {
                     if (runUp && !jumpHeld) {
                        this.turnBack(self, "telly: run-up");
                     } else if (self.onGround()) {
                        this.letGo("telly: jump");
                     } else {
                        this.turnBack(self, "telly: ahead");
                     }

                     this.sneakAtEdge(minecraft, false);
                  }
               }
            }
         } else {
            this.letGo("paused");
            this.sneakAtEdge(minecraft, false);
         }
      }
   }

   private void snap(
      Minecraft minecraft,
      LocalPlayer self,
      Level level,
      Vec3 eye,
      List<Vec3> path,
      Need need,
      Target target,
      int buildLayer,
      boolean clutching,
      double reach,
      int slot,
      Vec3 keys
   ) {
      this.sneakAtEdge(minecraft, false);
      Target armed = this.snapArmed;
      this.snapArmed = null;
      if (armed != null
         && this.aiming
         && this.aimYaw == armed.yaw
         && this.aimPitch == armed.pitch
         && open(level, armed.cell)
         && (slot == self.getInventory().getSelectedSlot() || this.autoSwitch.get())) {
         if (slot != self.getInventory().getSelectedSlot()) {
            this.switchTo(self, slot);
         }

         if (this.place(minecraft, self, level, eye, armed, reach, this.aimYaw, this.aimPitch, "snap ")) {
            this.hold(self);
            return;
         }
      }

      if (need == null) {
         if (!this.strafe(self, keys, self.onGround(), "45 strafe")) {
            this.release(self, "snap: nothing to build");
         }
      } else if (target == null) {
         this.release(self, "no support in reach");
      } else if (slot != self.getInventory().getSelectedSlot() && !this.autoSwitch.get()) {
         this.release(self, "not holding blocks");
      } else {
         Target now = this.clickable(level, self, eye, target, reach, null);
         Need fall = clutching ? need : need(level, path, buildLayer, HITBOX);
         boolean lastChance = now != null && (clutching || fall != null && fall.tick <= 1);
         Target next = lastChance ? null : this.clickable(level, self, snapEye(self, eye, path), target, reach, null);
         this.d.now = now;
         this.d.fall = fall;
         this.d.urgent = lastChance;
         this.d.toward = lastChance ? "click" : (next != null ? "next-eye" : "pre-aim");
         Target toward = lastChance ? now : next;
         if (toward != null) {
            if (!clutching && !this.turnable(toward.yaw, toward.pitch)) {
               this.waitTurn(self, "snap: a tick between turns");
            } else {
               if (slot != self.getInventory().getSelectedSlot()) {
                  this.switchTo(self, slot);
               }

               float fromYaw = this.aimingYaw(self);
               float fromPitch = this.aimingPitch(self);
               if (!this.aiming) {
                  this.carry[0] = 0.0F;
                  this.carry[1] = 0.0F;
               }

               float[] step = RotationUtils.snapStep(fromYaw, fromPitch, RotationUtils.unwrap(toward.yaw, fromYaw), toward.pitch, 360.0F, 180.0F, this.carry);
               if (!this.claim(step[0], step[1])) {
                  this.aiming = false;
                  this.status = "aim held by " + SilentAim.holder();
               } else {
                  this.aiming = true;
                  this.aimYaw = step[0];
                  this.aimPitch = step[1];
                  if (lastChance) {
                     this.place(minecraft, self, level, eye, now, reach, fromYaw, fromPitch, clutching ? "snap clutch " : "snap late ");
                  } else {
                     this.snapArmed = new Target(next.cell, next.support, next.face, this.aimYaw, this.aimPitch);
                     this.status = "snap: turned onto " + next.support.toShortString() + " " + next.face;
                  }
               }
            }
         } else {
            boolean room = fall == null || fall.tick >= 3;
            if (!room || !this.strafe(self, keys, self.onGround(), "45 strafe")) {
               this.release(self, "snap: waiting for " + target.support.toShortString() + " " + target.face);
            }
         }
      }
   }

   private static Vec3 snapEye(LocalPlayer self, Vec3 eye, List<Vec3> path) {
      Vec3 step = ((Vec3)path.get(1)).subtract((Vec3)path.get(0));
      double flat = Math.hypot(step.x, step.z);
      if (self.isSprinting() && !(flat < 1.0E-4)) {
         double lost = self.onGround() ? self.getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.23076923076923075 : 0.006;
         double keep = Math.max(0.0, flat - lost) / flat;
         return eye.add(step.x * keep, step.y, step.z * keep);
      } else {
         return eye.add(step);
      }
   }

   private boolean andromeda(Minecraft minecraft, LocalPlayer self, Level level, Options options, Vec3 keys, int slot) {
      this.sneakAtEdge(minecraft, false);
      this.walkYaw = Float.NaN;
      if (slot != self.getInventory().getSelectedSlot() && !this.autoSwitch.get()) {
         this.release(self, "not holding blocks");
         return true;
      } else {
         int floor = this.layer;
         int roof = floor + 3;
         Vec3 eye = SilentAim.sentEye(self);
         double reach = HitVectors.interactionRange(self) - 0.3;
         BlockPos at = BlockPos.containing(self.getX(), floor, self.getZ());
         this.d.buildLayer = floor;
         this.d.slot = slot;
         this.rearmJump = true;
         boolean clicked = false;
         Target armed = this.snapArmed;
         this.snapArmed = null;
         if (armed != null && this.aiming && this.aimYaw == armed.yaw && this.aimPitch == armed.pitch && open(level, armed.cell)) {
            if (slot != self.getInventory().getSelectedSlot()) {
               this.switchTo(self, slot);
            }

            clicked = this.place(minecraft, self, level, eye, armed, reach, this.aimYaw, this.aimPitch, "andromeda ");
            this.d.target = armed;
            this.d.now = clicked ? armed : null;
         }

         Vec3 eyeNext = eye.add(this.nextStep(self, keys));
         if (!hangs(level, at.atY(roof))) {
            if (keys != null) {
               if (clicked) {
                  this.release(self, this.status);
                  return true;
               } else {
                  this.rearmJump = false;
                  return false;
               }
            } else {
               return this.post(level, self, at, floor, eye, eyeNext, reach);
            }
         } else if (keys == null) {
            if (!clicked && !this.arm(level, self, eyeNext, this.link(level, at.atY(roof), null), reach, "andromeda: roof")) {
               this.release(self, "andromeda: ready, walk to bridge");
            }

            return true;
         } else {
            Direction axis = Direction.getApproximateNearest(keys.x, 0.0, keys.z);
            Vec3 ahead = new Vec3(axis.getStepX(), 0.0, axis.getStepZ());
            float forwardYaw = (float)Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
            Target nextFloor = this.firstOpen(level, at, floor, axis, 0, 2);
            Target overHead = roofOver(level, self.position(), roof) ? null : this.link(level, at.atY(roof), axis);
            Target nextRoof = this.firstOpen(level, at, roof, axis, -2, 2);
            this.d.need = nextFloor == null ? null : new Need(Vec3.atBottomCenterOf(nextFloor.cell), 0);
            boolean prime = false;
            if (self.onGround() && ((AccessorLivingEntity)self).ashfall$getNoJumpDelay() <= 1 && roofOver(level, self.position(), roof)) {
               boolean sprint = self.isSprinting() || options.keySprint.isDown();
               List<Vec3> hop = hop(self, ahead, sprint, roof - (self.getY() + self.getBbHeight()));
               this.d.path = hop;
               Vec3 landing = (Vec3)hop.getLast();
               boolean onFloor = supported(level, landing, floor, HITBOX);
               boolean caught = false;
               if (!onFloor && nextFloor != null && hop.size() >= 2 && under(landing, nextFloor.cell)) {
                  Vec3 clickFrom = ((Vec3)hop.get(hop.size() - 2)).add(0.0, self.getEyeHeight(), 0.0);
                  caught = outside(clickFrom, nextFloor.support, nextFloor.face) && HitVectors.cubeReach(clickFrom, nextFloor.support) <= reach;
               }

               boolean small = RotationUtils.angleBetween(forwardYaw, self.getXRot(), this.sentYawBefore, this.sentPitchBefore) <= 45.0F;
               if ((onFloor || caught && small) && this.face(self, forwardYaw, "andromeda: jump")) {
                  this.autoJump = true;
                  this.rearmJump = false;
                  return true;
               }

               prime = caught && !small;
            }

            List<Vec3> coast = predict(self, keys, false);
            Need off = need(level, coast, floor, HITBOX);
            boolean floorFirst = self.onGround() ? off != null && off.tick() <= 2 : need(level, coast, floor) != null;
            if (prime && !floorFirst && this.face(self, forwardYaw, "andromeda: facing ahead to jump")) {
               return true;
            } else {
               boolean built = floorFirst
                  ? this.arm(level, self, eyeNext, nextFloor, reach, "andromeda: floor", true)
                     || this.arm(level, self, eyeNext, overHead, reach, "andromeda: roof over")
                     || this.arm(level, self, eyeNext, nextRoof, reach, "andromeda: roof")
                  : this.arm(level, self, eyeNext, overHead, reach, "andromeda: roof over")
                     || this.arm(level, self, eyeNext, nextRoof, reach, "andromeda: roof")
                     || this.arm(level, self, eyeNext, nextFloor, reach, "andromeda: floor");
               if (!built) {
                  this.face(self, forwardYaw, "andromeda: running");
               }

               return true;
            }
         }
      }
   }

   private Vec3 nextStep(LocalPlayer self, Vec3 keys) {
      Vec3 moved = self.position().subtract(self.xo, self.yo, self.zo);
      if (this.headMotion != null && this.headOnGround && self.onGround() && Math.abs(moved.y) < 1.0E-6) {
         this.groundPush = new Vec3(moved.x - this.headMotion.x, 0.0, moved.z - this.headMotion.z);
      }

      this.headMotion = self.getDeltaMovement();
      this.headOnGround = self.onGround();
      if (!self.onGround()) {
         return ((Vec3)predict(self, keys, false).get(1)).subtract(self.position());
      } else {
         Vec3 push = this.groundPush != null ? this.groundPush : (keys == null ? Vec3.ZERO : keys.scale(0.1));
         return new Vec3(this.headMotion.x + push.x, 0.0, this.headMotion.z + push.z);
      }
   }

   private boolean post(Level level, LocalPlayer self, BlockPos at, int floor, Vec3 eye, Vec3 eyeNext, double reach) {
      BlockPos base = at.relative(Direction.fromYRot(self.getYRot()).getOpposite());

      for (int up = 1; up <= 3; up++) {
         BlockPos cell = base.above(up);
         if (open(level, cell)) {
            BlockPos support = cell.below();
            if (!holds(level, support)) {
               this.release(self, "andromeda: nothing behind you to stand the post on");
               return true;
            }

            if (up == 3 && self.onGround()) {
               this.release(self, "andromeda: jumping for the top of the post");
               boolean ready = ((AccessorLivingEntity)self).ashfall$getNoJumpDelay() <= 1;
               this.autoJump = ready;
               this.rearmJump = !ready;
               return true;
            }

            if (!this.arm(level, self, eyeNext, new Target(cell, support, Direction.UP, 0.0F, 0.0F), reach, "andromeda: post " + up)) {
               this.release(self, self.onGround() ? "andromeda: step forward, the post would be in you" : "andromeda: rising");
            }

            return true;
         }
      }

      this.release(self, "andromeda: post up");
      return true;
   }

   private boolean arm(Level level, LocalPlayer self, Vec3 eyeNext, Target link, double reach, String what) {
      return this.arm(level, self, eyeNext, link, reach, what, false);
   }

   private boolean arm(Level level, LocalPlayer self, Vec3 eyeNext, Target link, double reach, String what, boolean urgent) {
      Target look = link == null ? null : this.clickable(level, self, eyeNext, link, reach, null);
      if (look == null) {
         return false;
      } else if (!urgent && !this.turnable(look.yaw, look.pitch)) {
         this.waitTurn(self, what + " (a tick between turns)");
         return true;
      } else {
         float fromYaw = this.aimingYaw(self);
         float fromPitch = this.aimingPitch(self);
         if (!this.aiming) {
            this.carry[0] = 0.0F;
            this.carry[1] = 0.0F;
         }

         float[] step = RotationUtils.snapStep(fromYaw, fromPitch, RotationUtils.unwrap(look.yaw, fromYaw), look.pitch, 360.0F, 180.0F, this.carry);
         if (!this.claim(step[0], step[1])) {
            this.aiming = false;
            this.status = "aim held by " + SilentAim.holder();
            return true;
         } else {
            this.aiming = true;
            this.aimYaw = step[0];
            this.aimPitch = step[1];
            this.snapArmed = new Target(look.cell, look.support, look.face, this.aimYaw, this.aimPitch);
            this.status = what + " " + look.cell.toShortString();
            this.d.target = look;
            return true;
         }
      }
   }

   private boolean strafe(LocalPlayer self, Vec3 keys, boolean settled, String why) {
      if (keys == null) {
         this.strafeSide = 0.0F;
         return false;
      } else if (this.strafe45.get() && settled) {
         float travel = (float)Math.toDegrees(Math.atan2(-keys.x, keys.z));
         if (this.strafeSide == 0.0F) {
            float from = this.aimingYaw(self);
            this.strafeSide = RotationUtils.angleBetween(from, 0.0F, travel + 45.0F, 0.0F) <= RotationUtils.angleBetween(from, 0.0F, travel - 45.0F, 0.0F)
               ? 1.0F
               : -1.0F;
         }

         return this.face(self, travel + 45.0F * this.strafeSide, why);
      } else {
         return false;
      }
   }

   private boolean face(LocalPlayer self, float yaw, String why) {
      if (!this.turnable(yaw, self.getXRot())) {
         this.waitTurn(self, why + " (a tick between turns)");
         return false;
      } else {
         float fromYaw = this.aimingYaw(self);
         float fromPitch = this.aimingPitch(self);
         if (!this.aiming) {
            this.carry[0] = 0.0F;
            this.carry[1] = 0.0F;
         }

         float[] step = RotationUtils.snapStep(fromYaw, fromPitch, RotationUtils.unwrap(yaw, fromYaw), self.getXRot(), 360.0F, 180.0F, this.carry);
         this.status = why;
         if (!SilentAim.set(step[0], step[1], this)) {
            this.aiming = false;
            this.status = "aim held by " + SilentAim.holder();
            return false;
         } else {
            SilentAim.straightenWalk(this);
            this.aiming = true;
            this.aimYaw = step[0];
            this.aimPitch = step[1];
            return true;
         }
      }
   }

   private Target firstOpen(Level level, BlockPos at, int y, Direction axis, int from, int to) {
      for (int i = from; i <= to; i++) {
         BlockPos cell = at.atY(y).relative(axis, i);
         if (open(level, cell)) {
            return this.link(level, cell, axis);
         }
      }

      return null;
   }

   private Target link(Level level, BlockPos cell, Direction axis) {
      if (!open(level, cell)) {
         return null;
      } else {
         if (axis != null) {
            BlockPos behind = cell.relative(axis.getOpposite());
            if (holds(level, behind) && !this.doomed.contains(behind)) {
               return new Target(cell, behind, axis, 0.0F, 0.0F);
            }
         }

         for (Direction side : Plane.HORIZONTAL) {
            BlockPos support = cell.relative(side);
            if (holds(level, support) && !this.doomed.contains(support)) {
               return new Target(cell, support, side.getOpposite(), 0.0F, 0.0F);
            }
         }

         return null;
      }
   }

   private static boolean hangs(Level level, BlockPos roofCell) {
      for (int dx = -2; dx <= 2; dx++) {
         for (int dz = -2; dz <= 2; dz++) {
            if (!open(level, roofCell.offset(dx, 0, dz))) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean roofOver(Level level, Vec3 feet, int roof) {
      for (double dx : HITBOX) {
         for (double dz : HITBOX) {
            if (!open(level, BlockPos.containing(feet.x + dx, roof, feet.z + dz))) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean under(Vec3 feet, BlockPos cell) {
      return feet.x + HITBOX[1] > cell.getX()
         && feet.x + HITBOX[0] < cell.getX() + 1
         && feet.z + HITBOX[1] > cell.getZ()
         && feet.z + HITBOX[0] < cell.getZ() + 1;
   }

   private static List<Vec3> hop(LocalPlayer self, Vec3 ahead, boolean sprint, double headroom) {
      List<Vec3> path = new ArrayList(8);
      double x = self.getX();
      double y = self.getY();
      double z = self.getZ();
      double start = y;
      Vec3 velocity = self.getDeltaMovement();
      double speed = self.getAttributeValue(Attributes.MOVEMENT_SPEED) / (self.isSprinting() ? 1.3 : 1.0) * (sprint ? 1.3 : 1.0);
      double push = speed * 0.98 * 0.21600002 / 0.16277133600000004 + (sprint ? 0.2 : 0.0);
      double mx = velocity.x + ahead.x * push;
      double mz = velocity.z + ahead.z * push;
      x += mx;
      z += mz;
      double vx = mx * 0.546;
      double vz = mz * 0.546;
      double rise = Math.min(0.42, Math.max(0.0, headroom));
      y += rise;
      double vy = ((rise < 0.42 ? 0.0 : 0.42) - 0.08) * 0.98;
      path.add(new Vec3(x, y, z));

      for (int t = 0; t < 30; t++) {
         mx = vx + ahead.x * 0.0196;
         mz = vz + ahead.z * 0.0196;
         x += mx;
         z += mz;
         vx = mx * 0.91;
         vz = mz * 0.91;
         y += vy;
         vy = (vy - 0.08) * 0.98;
         if (y <= start) {
            path.add(new Vec3(x, start, z));
            break;
         }

         path.add(new Vec3(x, y, z));
      }

      return path;
   }

   private void switchTo(LocalPlayer self, int slot) {
      if (this.originalSlot < 0) {
         this.originalSlot = self.getInventory().getSelectedSlot();
      }

      self.getInventory().setSelectedSlot(slot);
      this.switchedTo = slot;
   }

   private boolean place(Minecraft minecraft, LocalPlayer self, Level level, Vec3 eye, Target now, double reach, float lastYaw, float lastPitch, String what) {
      BlockHitResult hit = clip(level, self, eye, this.aimYaw, this.aimPitch, reach);
      if (hit == null || !hit.getBlockPos().equals(now.support) || hit.getDirection() != now.face) {
         this.status = what + "aim short of " + now.support.toShortString() + " " + now.face;
         return false;
      } else if (!this.click(minecraft, self, now)) {
         this.status = what + "pick disagreed at " + now.cell.toShortString();
         this.recorder.refused(now.cell, "vanilla's own pick saw something else than " + now.support.toShortString() + " " + now.face);
         return false;
      } else if (open(level, now.cell)) {
         this.status = what + "click refused at " + now.cell.toShortString();
         this.recorder
            .refused(
               now.cell,
               "click went out but the client left the cell empty (body in it? item that does not place?) held="
                  + self.getMainHandItem().getItem().getDescriptionId()
                  + " clicked="
                  + level.getBlockState(now.support).getBlock().getDescriptionId()
            );
         return false;
      } else {
         this.placed++;
         this.sincePlace = 0;
         this.look.placed(now.cell, this.blockColour);
         this.doomed.placed(now.cell, now.support);
         this.status = what + "placed " + now.cell.toShortString();
         this.recorder
            .placed(
               now.cell,
               String.format(
                  Locale.ROOT,
                  "against %s %s hit=%.3f,%.3f,%.3f aim=%.2f/%.2f last=%.2f/%.2f %s",
                  now.support.toShortString(),
                  now.face,
                  hit.getLocation().x,
                  hit.getLocation().y,
                  hit.getLocation().z,
                  this.aimYaw,
                  this.aimPitch,
                  lastYaw,
                  lastPitch,
                  what.trim()
               )
            );
         return true;
      }
   }

   private String traceLine(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      Vec3 motion = self.getDeltaMovement();
      StringBuilder line = new StringBuilder(256);
      line.append(
         String.format(
            Locale.ROOT,
            "pos=%.3f,%.3f,%.3f dpos=%.3f,%.3f,%.3f mot=%.3f,%.3f,%.3f gnd=%d air=%d jumped=%d spr=%d spd=%.4f crouch=%d keys=%s cam=%.1f/%.1f aim=%s sent=%.1f/%.1f layer=%s build=%s apex=%.2f",
            self.getX(),
            self.getY(),
            self.getZ(),
            self.getX() - self.xo,
            self.getY() - self.yo,
            self.getZ() - self.zo,
            motion.x,
            motion.y,
            motion.z,
            self.onGround() ? 1 : 0,
            this.airTicks,
            this.jumped ? 1 : 0,
            self.isSprinting() ? 1 : 0,
            self.getAttributeValue(Attributes.MOVEMENT_SPEED),
            self.isShiftKeyDown() ? 1 : 0,
            this.d.keys.isEmpty() ? "-" : this.d.keys,
            self.getYRot(),
            self.getXRot(),
            this.aiming ? String.format(Locale.ROOT, "%.1f/%.1f", this.aimYaw, this.aimPitch) : "off",
            sent.ashfall$lastSentYRot(),
            sent.ashfall$lastSentXRot(),
            this.layer == Integer.MIN_VALUE ? "?" : String.valueOf(this.layer),
            this.d.buildLayer == Integer.MIN_VALUE ? "-" : String.valueOf(this.d.buildLayer),
            this.d.apex
         )
      );
      if (this.d.need != null) {
         line.append(String.format(Locale.ROOT, " need=@%.2f,%.2f,%.2f+%dt", this.d.need.point.x, this.d.need.point.y, this.d.need.point.z, this.d.need.tick));
      } else {
         line.append(" need=-");
      }

      line.append(this.d.fall != null ? " fall=+" + this.d.fall.tick + "t" : " fall=-");
      if (this.d.target != null) {
         line.append(" cell=")
            .append(this.d.target.cell.toShortString())
            .append("<-")
            .append(this.d.target.support.toShortString())
            .append(':')
            .append(this.d.target.face);
      }

      line.append(" now=")
         .append(this.d.now != null ? 1 : 0)
         .append(" settled=")
         .append(this.d.reachedLast ? 1 : 0)
         .append(" urgent=")
         .append(this.d.urgent ? 1 : 0)
         .append(" clutch=")
         .append(this.d.clutching ? 1 : 0)
         .append(" climb=")
         .append(this.d.climbing ? 1 : 0)
         .append(" tower=")
         .append(this.d.towering ? 1 : 0)
         .append(" hop=")
         .append(this.autoJump ? 1 : 0)
         .append(" toward=")
         .append(this.d.toward.isEmpty() ? "-" : this.d.toward)
         .append(" slot=")
         .append(this.d.slot)
         .append('/')
         .append(self.getInventory().getSelectedSlot())
         .append(" holder=")
         .append(SilentAim.holder())
         .append(" | ")
         .append(this.status);
      return line.toString();
   }

   private static String keyString(Options options) {
      StringBuilder keys = new StringBuilder();
      if (options.keyUp.isDown()) {
         keys.append('W');
      }

      if (options.keyLeft.isDown()) {
         keys.append('A');
      }

      if (options.keyDown.isDown()) {
         keys.append('S');
      }

      if (options.keyRight.isDown()) {
         keys.append('D');
      }

      if (options.keyJump.isDown()) {
         keys.append('J');
      }

      if (options.keySprint.isDown()) {
         keys.append("Sp");
      }

      if (options.keyShift.isDown()) {
         keys.append("Sh");
      }

      if (options.keyUse.isDown()) {
         keys.append("Use");
      }

      return keys.toString();
   }

   String settingsLine() {
      StringBuilder line = new StringBuilder();

      for (Setting<?> setting : this.getSettings()) {
         line.append(setting.getName()).append('=').append(setting.getValue()).append(' ');
      }

      return line.toString().trim();
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      if (this.debugLog.get()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            if (this.d.path != null) {
               for (int i = 1; i < this.d.path.size(); i += 2) {
                  Vec3 point = (Vec3)this.d.path.get(i);
                  WorldRender.box(
                     view, new AABB(point.x - 0.04, point.y, point.z - 0.04, point.x + 0.04, point.y + 0.08, point.z + 0.04), 1614007551, 1.0F, 0.3F
                  );
               }
            }

            if (this.d.need != null) {
               Vec3 point = this.d.need.point;
               WorldRender.box(view, new AABB(point.x - 0.2, point.y, point.z - 0.2, point.x + 0.2, point.y + 0.05, point.z + 0.2), -49088, 2.0F, 0.25F);
            }

            if (this.d.target != null) {
               int argb = this.d.now != null ? -12517536 : -12224;
               WorldRender.box(view, new AABB(this.d.target.cell), argb, 2.0F, 0.15F);
               WorldRender.box(view, faceBox(this.d.target.support, this.d.target.face), -1, 2.0F, 0.4F);
            }

            if (event.recording()) {
               Minecraft minecraft = Minecraft.getInstance();
               String text = "Scaffold: " + this.status + (this.d.need != null ? "  (lands in " + this.d.need.tick + " ticks)" : "");
               float size = 8.0F;
               float width = SkijaRenderer.textWidth(text, size);
               float x = (minecraft.getWindow().getGuiScaledWidth() - width) / 2.0F;
               float y = minecraft.getWindow().getGuiScaledHeight() / 2.0F + 14.0F;
               SkijaRenderer.rect(x - 4.0F, y - 2.0F, width + 8.0F, size + 5.0F, -1609559016, 3.0F);
               SkijaRenderer.text(text, x, y, size, -1);
            }
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static AABB faceBox(BlockPos pos, Direction face) {
      AABB cube = new AABB(pos);
      double t = 0.02;

      return switch (2.$SwitchMap$net$minecraft$core$Direction[face.ordinal()]) {
         case 1 -> new AABB(cube.minX, cube.maxY - t, cube.minZ, cube.maxX, cube.maxY + t, cube.maxZ);
         case 2 -> new AABB(cube.minX, cube.minY - t, cube.minZ, cube.maxX, cube.minY + t, cube.maxZ);
         case 3 -> new AABB(cube.maxX - t, cube.minY, cube.minZ, cube.maxX + t, cube.maxY, cube.maxZ);
         case 4 -> new AABB(cube.minX - t, cube.minY, cube.minZ, cube.minX + t, cube.maxY, cube.maxZ);
         case 5 -> new AABB(cube.minX, cube.minY, cube.maxZ - t, cube.maxX, cube.maxY, cube.maxZ + t);
         case 6 -> new AABB(cube.minX, cube.minY, cube.minZ - t, cube.maxX, cube.maxY, cube.minZ + t);
         default -> throw new MatchException(null, null);
      };
   }

   private static List<Vec3> predict(LocalPlayer self, Vec3 keys, boolean jumpHeld) {
      double x = self.getX();
      double y = self.getY();
      double z = self.getZ();
      boolean air = !self.onGround();
      double accel = self.isSprinting() ? 0.026 : 0.02;
      double vx;
      double vy;
      double vz;
      if (air) {
         Vec3 velocity = self.getDeltaMovement();
         vx = velocity.x;
         vy = velocity.y;
         vz = velocity.z;
      } else {
         vx = self.getX() - self.xo;
         vz = self.getZ() - self.zo;
         if (keys != null && Math.hypot(vx, vz) < 0.1) {
            vx = keys.x * 0.2;
            vz = keys.z * 0.2;
         }

         vy = 0.0;
         if (jumpHeld) {
            air = true;
            vy = 0.42;
            if (self.isSprinting() && keys != null) {
               vx += keys.x * 0.2;
               vz += keys.z * 0.2;
            }
         }
      }

      int horizon = air ? 24 : 8;
      List<Vec3> path = new ArrayList(horizon + 1);
      path.add(new Vec3(x, y, z));
      boolean startedInAir = !self.onGround();
      Level level = self.level();
      AABB box = self.getBoundingBox();

      for (int t = 1; t <= horizon; t++) {
         if (air && keys != null && (startedInAir || t > 1)) {
            vx += keys.x * accel;
            vz += keys.z * accel;
         }

         Vec3 want = new Vec3(vx, vy, vz);
         Vec3 went = Entity.collideBoundingBox(self, want, box, level, List.of());
         box = box.move(went);
         x += went.x;
         y += went.y;
         z += went.z;
         path.add(new Vec3(x, y, z));
         if (went.x != want.x) {
            vx = 0.0;
         }

         if (went.y != want.y) {
            vy = 0.0;
         }

         if (went.z != want.z) {
            vz = 0.0;
         }

         if (air) {
            vx *= 0.91;
            vz *= 0.91;
            vy = (vy - 0.08) * 0.98;
         }
      }

      return path;
   }

   private static double apex(List<Vec3> path) {
      double top = Double.NEGATIVE_INFINITY;

      for (Vec3 point : path) {
         top = Math.max(top, point.y);
      }

      return top;
   }

   private void armFlip(List<Vec3> path, int buildLayer) {
      double landing = buildLayer + 1;
      boolean risen = false;

      for (int t = 1; t < path.size(); t++) {
         double y = ((Vec3)path.get(t)).y;
         if (y > landing) {
            risen = true;
         } else if (risen) {
            double above = ((Vec3)path.get(t - 1)).y;
            this.flipTicks = (float)(t - 1 + (above - landing) / Math.max(1.0E-6, above - y));
            this.flipAge = 0;
            return;
         }
      }
   }

   public static float flipProgress(float partialTick) {
      ScaffoldModule module = I;
      return module != null && module.isEnabled() && !(module.flipTicks <= 0.0F) ? Math.min(1.0F, (module.flipAge + partialTick) / module.flipTicks) : -1.0F;
   }

   public static float flipDegrees(float progress) {
      double eased = progress - 0.85 * Math.sin((Math.PI * 2) * progress) / (Math.PI * 2);
      return (float)(-360.0 * eased);
   }

   public static float flipTuck(float progress) {
      return smooth(0.08F, 0.32F, progress) * (1.0F - smooth(0.66F, 0.9F, progress));
   }

   public static float flipReach(float progress) {
      return smooth(0.0F, 0.12F, progress) * (1.0F - smooth(0.12F, 0.3F, progress));
   }

   public static float flipLand(float progress) {
      return smooth(0.7F, 0.86F, progress) * (1.0F - smooth(0.94F, 1.0F, progress));
   }

   public static float flipFacing(float progress) {
      return smooth(0.0F, 0.1F, progress) * (1.0F - smooth(0.9F, 1.0F, progress));
   }

   private static float smooth(float from, float to, float x) {
      float t = Math.clamp((x - from) / (to - from), 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static Need need(Level level, List<Vec3> path, int buildLayer) {
      return need(level, path, buildLayer, FOOTPRINT);
   }

   private static Need need(Level level, List<Vec3> path, int buildLayer, double[] footprint) {
      return need(level, path, buildLayer, footprint, 0);
   }

   private static Need need(Level level, List<Vec3> path, int buildLayer, double[] footprint, int jumpDelay) {
      double top = buildLayer + 1;
      boolean above = false;

      for (int t = 0; t < path.size(); t++) {
         Vec3 point = (Vec3)path.get(t);
         if (point.y >= top - 0.001) {
            above = true;
         }

         if (above && !(point.y > top + 0.001)) {
            Vec3 earlier = t > 0 ? (Vec3)path.get(t - 1) : null;
            Vec3 lands = earlier != null && earlier.y > top + 0.001 ? new Vec3(earlier.x, point.y, earlier.z) : point;
            if (!supported(level, lands, buildLayer, footprint)) {
               return new Need(lands, t);
            }

            boolean descending = t > 0 && point.y < ((Vec3)path.get(t - 1)).y - 1.0E-6;
            if (descending) {
               if (jumpDelay - t > 1) {
                  Vec3 before = (Vec3)path.get(t - 1);
                  Vec3 step = new Vec3(point.x + point.x - before.x, point.y, point.z + point.z - before.z);
                  if (!supported(level, step, buildLayer, footprint)) {
                     return new Need(step, t + 1);
                  }
               }

               return null;
            }
         }
      }

      return null;
   }

   private static boolean supported(Level level, Vec3 point, int layer, double[] footprint) {
      for (double dx : footprint) {
         for (double dz : footprint) {
            if (!open(level, BlockPos.containing(point.x + dx, layer, point.z + dz))) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean penned(LocalPlayer self, Vec3 keys) {
      Vec3 want = new Vec3(keys.x * 0.3, 0.0, keys.z * 0.3);
      Vec3 went = Entity.collideBoundingBox(self, want, self.getBoundingBox(), self.level(), List.of());
      return Math.hypot(went.x, went.z) < 0.02;
   }

   private static boolean atEdge(Level level, LocalPlayer self, Vec3 keys, int layer) {
      Need off = need(level, predict(self, keys, false), layer, HITBOX);
      return off != null && off.tick() <= 2;
   }

   private static boolean edgeAhead(Level level, LocalPlayer self, List<Vec3> path, int buildLayer, boolean jumpHeld) {
      if (self.onGround() && !jumpHeld && path.size() >= 2) {
         Vec3 point = (Vec3)path.get(1);

         for (double dx : HITBOX) {
            for (double dz : HITBOX) {
               if (!open(level, BlockPos.containing(point.x + dx, buildLayer, point.z + dz))) {
                  return false;
               }
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private void sneakAtEdge(Minecraft minecraft, boolean want) {
      boolean hold = want && this.sneakAtEdges.get();
      if (this.sneaking) {
         this.sneakTicks++;
      }

      if (hold || !this.sneaking || this.sneakTicks >= 2 || !this.sneakAtEdges.get() || this.jumpSoon) {
         if (hold != this.sneaking) {
            this.sneaking = hold;
            this.sneakTicks = 0;
            if (hold) {
               minecraft.options.keyShift.setDown(true);
            } else {
               KeyState.restore(minecraft, minecraft.options.keyShift, (Boolean)minecraft.options.toggleCrouch().get());
            }
         }
      }
   }

   private static Vec3 intended(LocalPlayer self, Options options) {
      float forward = MoveFix.impulse(options.keyUp.isDown(), options.keyDown.isDown());
      float strafe = MoveFix.impulse(options.keyLeft.isDown(), options.keyRight.isDown());
      if (forward == 0.0F && strafe == 0.0F) {
         return null;
      } else {
         double yaw = MoveFix.direction(self.getYRot(), forward, strafe);
         return new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
      }
   }

   private static boolean open(Level level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      return state.canBeReplaced();
   }

   private Target best(Level level, LocalPlayer self, Vec3 eye, Vec3 goal, int buildLayer, double reach, boolean underGoal) {
      BlockPos centre = BlockPos.containing(goal.x, buildLayer, goal.z);
      Target best = null;
      double bestScore = Double.MAX_VALUE;

      for (int dx = -5; dx <= 5; dx++) {
         for (int dz = -5; dz <= 5; dz++) {
            BlockPos cell = centre.offset(dx, 0, dz);
            if (!underGoal || !(Math.abs(cell.getX() + 0.5 - goal.x) >= 0.5 + HITBOX[1]) && !(Math.abs(cell.getZ() + 0.5 - goal.z) >= 0.5 + HITBOX[1])) {
               double toGoal = flat(cell, goal);
               if (!(toGoal > 6.0) && !(toGoal >= bestScore) && open(level, cell)) {
                  for (Direction towards : SUPPORTS) {
                     BlockPos support = cell.relative(towards);
                     if (holds(level, support) && !this.doomed.contains(support) && (towards == Direction.DOWN || !(flat(support, goal) <= toGoal))) {
                        Direction face = towards.getOpposite();
                        Vec3 from = past(eye, support, face);
                        if (!(HitVectors.cubeReach(from, support) > reach)) {
                           float[] look = this.aimAt(level, self, from, support, face, reach, false, null, null);
                           if (look != null) {
                              double score = toGoal + RotationUtils.angleBetween(look[0], look[1], this.aimingYaw(self), this.aimingPitch(self)) / 360.0;
                              if (score < bestScore) {
                                 bestScore = score;
                                 best = new Target(cell, support, face, look[0], look[1]);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return best;
   }

   private Target clickable(Level level, LocalPlayer self, Vec3 eye, Target target, double reach, Vec3 eyeNext) {
      if (!self.getBoundingBox().deflate(1.0E-7).intersects(new AABB(target.cell))
         && outside(eye, target.support, target.face)
         && !(HitVectors.cubeReach(eye, target.support) > reach)) {
         float[] look = this.aimAt(level, self, eye, target.support, target.face, reach, true, eyeNext, eyeNext == null ? null : target.cell);
         return look == null ? null : new Target(target.cell, target.support, target.face, look[0], look[1]);
      } else {
         return null;
      }
   }

   private float aimingYaw(LocalPlayer self) {
      return this.aiming ? this.aimYaw : RotationUtils.wireYaw(self);
   }

   private float aimingPitch(LocalPlayer self) {
      return this.aiming ? this.aimPitch : ((AccessorLocalPlayer)self).ashfall$lastSentXRot();
   }

   private float[] aimAt(Level level, LocalPlayer self, Vec3 eye, BlockPos support, Direction face, double reach, boolean now, Vec3 eyeNext, BlockPos followUp) {
      float fromYaw = this.aimingYaw(self);
      float fromPitch = this.aimingPitch(self);
      Vec3 anchor = this.jitter(lean(self, eye, face), support, face);
      float heading = this.walkYaw + this.jitterYaw;
      if (!Float.isNaN(this.walkYaw) && face.getAxis() != Axis.Y) {
         Vec3 inLine = alongYaw(eye, support, face, heading);
         if (inLine != null) {
            anchor = inLine;
         }
      }

      Vec3 aligned = onFace(support, face, anchor, 0.5);
      float[] best = null;
      double bestScore = Double.MAX_VALUE;

      for (int j = -1; j < 7 && (j < 0 || face.getAxis() != Axis.Y); j++) {
         Vec3 reference = j < 0 ? anchor : slide(anchor, support, face, 0.15 + 0.7 * j / 6.0);

         for (int i = 0; i < 7; i++) {
            double height = 0.15 + 0.7 * i / 6.0;
            Vec3 point = onFace(support, face, reference, height);
            float[] look = RotationUtils.look(eye, point);
            double slid = Math.abs(point.x - aligned.x) + Math.abs(point.z - aligned.z);
            double score = RotationUtils.angleBetween(look[0], look[1], fromYaw, fromPitch) + 60.0 * slid + 8.0 * Math.abs(height - this.jitterHeight);
            if (!Float.isNaN(this.walkYaw)) {
               score += 2.0 * Math.abs(Mth.wrapDegrees(look[0] - heading));
            }

            if (followUp != null && !HitVectors.rayReaches(eyeNext, look[0], look[1], followUp, reach)) {
               score += 360.0;
            }

            if (!(score >= bestScore)) {
               if (now) {
                  BlockHitResult hit = clip(level, self, eye, look[0], look[1], reach);
                  if (hit == null || !hit.getBlockPos().equals(support) || hit.getDirection() != face) {
                     continue;
                  }
               }

               bestScore = score;
               best = look;
            }
         }
      }

      return best;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private Vec3 jitter(Vec3 eye, BlockPos support, Direction face) {
      if (!support.equals(this.jitterCell)) {
         this.jitterCell = support;
         this.jitterAcross = (this.random.nextDouble() - 0.5) * 0.24;
         this.jitterHeight = 0.15 + this.random.nextDouble() * 0.7;
         this.jitterYaw = (float)((this.random.nextDouble() - 0.5) * 2.0 * 6.0);
      }
      return switch (2.$SwitchMap$net$minecraft$core$Direction$Axis[face.getAxis().ordinal()]) {
         case 1 -> new Vec3(eye.x, eye.y, eye.z + this.jitterAcross);
         case 2 -> new Vec3(eye.x + this.jitterAcross, eye.y, eye.z);
         case 3 -> eye;
         default -> throw new MatchException(null, null);
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Vec3 alongYaw(Vec3 eye, BlockPos block, Direction face, float yaw) {
      double dx = -Math.sin(Math.toRadians(yaw));
      double dz = Math.cos(Math.toRadians(yaw));

      double t = switch (2.$SwitchMap$net$minecraft$core$Direction[face.ordinal()]) {
         case 1, 2 -> Double.NaN;
         case 3 -> (block.getX() + 1 - eye.x) / dx;
         case 4 -> (block.getX() - eye.x) / dx;
         case 5 -> (block.getZ() + 1 - eye.z) / dz;
         case 6 -> (block.getZ() - eye.z) / dz;
         default -> throw new MatchException(null, null);
      };
      return t >= 0.0 && !Double.isInfinite(t) ? new Vec3(eye.x + dx * t, eye.y, eye.z + dz * t) : null;
   }

   private static Vec3 slide(Vec3 eye, BlockPos pos, Direction face, double fraction) {
      return face.getAxis() == Axis.X ? new Vec3(eye.x, eye.y, pos.getZ() + fraction) : new Vec3(pos.getX() + fraction, eye.y, eye.z);
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Vec3 onFace(BlockPos pos, Direction face, Vec3 eye, double height) {
      double x = across(eye.x, pos.getX());
      double y = pos.getY() + height;
      double z = across(eye.z, pos.getZ());

      return switch (2.$SwitchMap$net$minecraft$core$Direction[face.ordinal()]) {
         case 1 -> new Vec3(x, pos.getY() + 1, z);
         case 2 -> new Vec3(x, pos.getY(), z);
         case 3 -> new Vec3(pos.getX() + 1, y, z);
         case 4 -> new Vec3(pos.getX(), y, z);
         case 5 -> new Vec3(x, y, pos.getZ() + 1);
         case 6 -> new Vec3(x, y, pos.getZ());
         default -> throw new MatchException(null, null);
      };
   }

   private static Vec3 lean(LocalPlayer self, Vec3 eye, Direction face) {
      if (face != Direction.UP) {
         return eye;
      } else {
         double yaw = Math.toRadians(self.getYRot());
         return eye.add(-Math.sin(yaw) * 0.1, 0.0, Math.cos(yaw) * 0.1);
      }
   }

   private static double across(double eye, int base) {
      return Math.clamp(eye, base + 0.15, base + 1 - 0.15);
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static boolean outside(Vec3 eye, BlockPos block, Direction face) {
      return switch (2.$SwitchMap$net$minecraft$core$Direction[face.ordinal()]) {
         case 1 -> eye.y >= block.getY() + 1;
         case 2 -> eye.y <= block.getY();
         case 3 -> eye.x >= block.getX() + 1;
         case 4 -> eye.x <= block.getX();
         case 5 -> eye.z >= block.getZ() + 1;
         case 6 -> eye.z <= block.getZ();
         default -> throw new MatchException(null, null);
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Vec3 past(Vec3 eye, BlockPos block, Direction face) {
      return switch (2.$SwitchMap$net$minecraft$core$Direction[face.ordinal()]) {
         case 1, 2 -> eye;
         case 3 -> new Vec3(Math.max(eye.x, block.getX() + 1 + 0.1), eye.y, eye.z);
         case 4 -> new Vec3(Math.min(eye.x, block.getX() - 0.1), eye.y, eye.z);
         case 5 -> new Vec3(eye.x, eye.y, Math.max(eye.z, block.getZ() + 1 + 0.1));
         case 6 -> new Vec3(eye.x, eye.y, Math.min(eye.z, block.getZ() - 0.1));
         default -> throw new MatchException(null, null);
      };
   }

   private static double flat(BlockPos cell, Vec3 point) {
      double dx = cell.getX() + 0.5 - point.x;
      double dz = cell.getZ() + 0.5 - point.z;
      return Math.sqrt(dx * dx + dz * dz);
   }

   private static boolean holds(Level level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      return !state.isAir()
         && state.getFluidState().isEmpty()
         && !state.canBeReplaced()
         && !(state.getBlock() instanceof EntityBlock)
         && !(Boolean)INTERACTIVE.get(state.getBlock().getClass());
   }

   private static BlockHitResult clip(Level level, LocalPlayer self, Vec3 eye, float yaw, float pitch, double reach) {
      Vec3 end = eye.add(RotationUtils.dir(yaw, pitch).scale(reach));
      BlockHitResult hit = level.clip(new ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.OUTLINE, Fluid.NONE, self));
      return hit.getType() == Type.BLOCK ? hit : null;
   }

   private static int blockSlot(LocalPlayer self) {
      Inventory inventory = self.getInventory();
      int held = inventory.getSelectedSlot();
      if (buildable(inventory.getItem(held))) {
         return held;
      } else {
         int best = -1;
         int count = 0;

         for (int i = 0; i < Inventory.getSelectionSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (buildable(stack) && stack.getCount() > count) {
               best = i;
               count = stack.getCount();
            }
         }

         return best;
      }
   }

   private static boolean buildable(ItemStack stack) {
      if (!stack.isEmpty() && stack.getItem() instanceof BlockItem item) {
         Block block = item.getBlock();
         return !(block instanceof FallingBlock) && !(block instanceof TntBlock) && !(block instanceof EntityBlock)
            ? block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
            : false;
      } else {
         return false;
      }
   }

   private boolean click(Minecraft minecraft, LocalPlayer self, Target target) {
      float yaw = self.getYRot();
      float pitch = self.getXRot();
      float yawO = self.yRotO;
      float pitchO = self.xRotO;

      boolean var10;
      try {
         RotationUtils.face(self, this.aimYaw, this.aimPitch);
         self.yRotO = self.getYRot();
         self.xRotO = self.getXRot();
         if (self.raycastHitResult(1.0F, self) instanceof BlockHitResult hit
            && hit.getType() == Type.BLOCK
            && hit.getBlockPos().equals(target.support)
            && hit.getDirection() == target.face) {
            minecraft.hitResult = hit;
            ((AccessorMinecraft)minecraft).ashfall$startUseItem();
            return true;
         }

         var10 = false;
      } finally {
         self.setYRot(yaw);
         self.setXRot(pitch);
         self.yRotO = yawO;
         self.xRotO = pitchO;
      }

      return var10;
   }

   private void measureStep(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      float yaw = sent.ashfall$lastSentYRot();
      float pitch = sent.ashfall$lastSentXRot();
      this.lastStep = Float.isNaN(this.sentYawBefore) ? 0.0F : RotationUtils.angleBetween(yaw, pitch, this.sentYawBefore, this.sentPitchBefore);
      this.sentYawBefore = yaw;
      this.sentPitchBefore = pitch;
   }

   private boolean turnable(float yaw, float pitch) {
      return this.lastStep <= 45.0F || RotationUtils.angleBetween(yaw, pitch, this.sentYawBefore, this.sentPitchBefore) <= 45.0F;
   }

   private void waitTurn(LocalPlayer self, String why) {
      this.status = why;
      if (this.aiming) {
         this.hold(self);
      }
   }

   private void release(LocalPlayer self, String why) {
      if (this.aiming && !this.turnable(self.getYRot(), self.getXRot())) {
         this.waitTurn(self, why + " (back next tick)");
      } else {
         this.letGo(why);
      }
   }

   private void hold(LocalPlayer self) {
      if (!this.claim(this.aimYaw, this.aimPitch)) {
         this.aiming = false;
      }
   }

   private boolean claim(float yaw, float pitch) {
      if (!SilentAim.set(yaw, pitch, this)) {
         return false;
      } else {
         SilentAim.straightenWalk(this);
         SilentAim.holdSprintOff(this);
         return true;
      }
   }

   private float speed(boolean urgent) {
      double cap = urgent ? Math.max(this.turnSpeed.get(), 180.0) : this.turnSpeed.get();
      return (float)(cap * (0.75 + 0.25 * this.random.nextDouble()));
   }

   private void turnBack(LocalPlayer self, String why) {
      this.status = why;
      if (this.aiming) {
         float cameraYaw = RotationUtils.unwrap(self.getYRot(), this.aimYaw);
         float cameraPitch = self.getXRot();
         if (RotationUtils.angleBetween(this.aimYaw, this.aimPitch, cameraYaw, cameraPitch) <= 1.5F) {
            this.letGo(why);
         } else {
            float[] step = RotationUtils.snapStep(this.aimYaw, this.aimPitch, cameraYaw, cameraPitch, this.speed(false), this.speed(false), this.carry);
            if (!this.claim(step[0], step[1])) {
               this.aiming = false;
            } else {
               this.aimYaw = step[0];
               this.aimPitch = step[1];
            }
         }
      }
   }

   private void letGo(String why) {
      this.status = why;
      if (this.aiming) {
         SilentAim.release(this);
         this.aiming = false;
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            float shift = 360.0F * Math.round((RotationUtils.unwrap(self.getYRot(), this.aimYaw) - self.getYRot()) / 360.0F);
            if (shift != 0.0F) {
               self.setYRot(self.getYRot() + shift);
               self.yRotO += shift;
            }
         }
      }
   }

   private static final class Decision {
      String keys = "";
      boolean towering;
      boolean climbing;
      boolean clutching;
      boolean urgent;
      boolean reachedLast;
      int buildLayer = Integer.MIN_VALUE;
      int slot = -1;
      double apex = Double.NaN;
      List<Vec3> path;
      Need need;
      Need fall;
      Target target;
      Target now;
      String toward = "";

      void reset() {
         this.keys = "";
         this.towering = this.climbing = this.clutching = this.urgent = this.reachedLast = false;
         this.buildLayer = Integer.MIN_VALUE;
         this.slot = -1;
         this.apex = Double.NaN;
         this.path = null;
         this.need = null;
         this.fall = null;
         this.target = null;
         this.now = null;
         this.toward = "";
      }
   }
}
