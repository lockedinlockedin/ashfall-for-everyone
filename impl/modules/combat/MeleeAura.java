package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.events.TickEndEvent;
import com.notmeower.client.impl.modules.combat.BlockAudit.Context;
import com.notmeower.client.impl.modules.combat.BlockAudit.Snapshot;
import com.notmeower.client.impl.modules.combat.KbDisplace.Steer;
import com.notmeower.client.impl.modules.dungeons.DojoQolModule;
import com.notmeower.client.impl.modules.rift.MirrorverseHelper;
import com.notmeower.client.impl.modules.rift.RiftQolModule;
import com.notmeower.client.impl.modules.slayer.SlayerQolModule;
import com.notmeower.client.impl.utils.Backtrack;
import com.notmeower.client.impl.utils.Digs;
import com.notmeower.client.impl.utils.FakeBlock;
import com.notmeower.client.impl.utils.HandTurn;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.NoSlow;
import com.notmeower.client.impl.utils.NoSlow$Lift;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.Setbacks;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SoundTrace;
import com.notmeower.client.impl.utils.TargetVisualizer;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.HandTurn.Style;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.phys.AABB;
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
public abstract class MeleeAura extends Module {
   private static final List<MeleeAura> AURAS = new ArrayList();
   private final ModeSetting rotationMode = this.register(
      new ModeSetting("Rotation", "Best", "None", "Best").describe("None never turns you. Best aims at the target without moving what you see.")
   );
   private final ModeSetting rotationSpeed = this.register(
      new ModeSetting("Speed", "Instant", "Instant", "Fast", "Normal", "Slow", "Smooth", "Human")
         .describe(
            "How quickly the aim moves onto a new target, from instant to a slow sweep. Smooth follows a target closely but sweeps the big turns, and drifts back to where you are looking when the fight ends. Human turns the way a hand does instead: a quick sweep that slows and settles, sometimes a little past the target first, never quite still once it is there."
         )
   );
   private final ModeSetting sortMode = this.register(
      new ModeSetting("Sorting", "Health", "Health", "Distance", "Yaw", "Armor").describe("Which of the targets in range it goes for first.")
   );
   private final NumberSetting targetsAmount = this.register(
      new NumberSetting("Targets", 1.0, 1.0, 4.0, 1.0).describe("How many targets it will work through at once.")
   );
   private final NumberSetting switchDelay = this.register(
      new NumberSetting("Switch Delay", 150.0, 0.0, 400.0, 50.0, "ms").describe("How long it stays on one target before it is allowed to move to the next.")
   );
   private final NumberSetting rotateDistance = this.register(
      new NumberSetting("Rotate", 5.0, 0.5, 8.0, 0.1, "m").describe("How far away a target can be and still be aimed at.")
   );
   private final NumberSetting swingDistance = this.register(
      new NumberSetting("Swing", 3.6, 0.5, 6.0, 0.05, "m").describe("How far away it starts swinging. Past the Attack range, swings do no damage.")
   );
   private final NumberSetting attackDistance = this.register(
      new NumberSetting("Attack", 3.0, 0.5, 4.5, 0.05, "m")
         .describe(
            "How far away a swing actually damages a target. Above three blocks the server has the last word, so the extra only reaches a target whose body is turned towards you."
         )
   );
   private final BooleanSetting throughWalls = this.register(new BooleanSetting("Through Walls", true).describe("Hits targets you cannot actually see."));
   private final BooleanSetting swordOnly = this.register(new BooleanSetting("Sword Only", true).describe("Does nothing unless you are holding a sword."));
   private final BooleanSetting hitSelect = this.register(
      new BooleanSetting("No Wasted Hits", false)
         .describe(
            "Waits for their hurt flash to pass before hitting again, so no swing lands while they can't take damage. Fewer hits go out; the same number count."
         )
   );
   private final BooleanSetting fakeBlock = this.register(
      new BooleanSetting("Fake Block", false).describe("Shows the old-style blocking animation while the aura is working. Appearance only, nothing is sent.")
   );
   private final BooleanSetting kbDisplace = this.register(
      new BooleanSetting("KB Displace", false)
         .describe("Turns your head as it fights so your hits carry them towards the edge. It works out which way that is from where they are standing.")
   );
   private final NumberSetting kbFlick = this.register(
      new NumberSetting("Flick", 0.0, 0.0, 45.0, 5.0, "deg")
         .describe(
            "How far past their body your head may turn to push them harder. Zero keeps the aim on them and is the safe setting; wider throws them further and can get you in trouble on servers that check where you were looking when you hit."
         )
   );
   private final HeaderSetting blockSection = this.register(new HeaderSetting("Blocking", true));
   private final ModeSetting autoBlock = this.register(
      new ModeSetting("Autoblock", "Off", "Off", "Blockhit", "Hold", "Predict", "Cycle", "Swap", "Switch", "Smart")
         .describe(
            "Keeps your shield, or a sword that can block, raised while it fights. Blockhit lowers it for a moment before each hit. Hold never lowers it. Predict only raises it when an enemy is about to hit you. Cycle lowers it and hits in the same instant while you stand still, and blockhits while you move. Swap hits with a second sword from your hotbar. Switch hits with the sword you block with, flicking to the next hotbar slot and back around each hit. Smart is Switch that only raises the block when an enemy swings at you, so you keep full speed the rest of the time."
         )
   );
   private final ModeSetting blockSpeed = this.register(
      new ModeSetting("Block Speed", "Alternate", "Slow", "Alternate", "Full")
         .describe(
            "How fast you move with the block up. Slow is the normal blocking speed. Alternate keeps full speed every other step. Full keeps it every step."
         )
   );
   private final NumberSetting holdRange = this.register(
      new NumberSetting("Hold When Closer", 4.0, 0.0, 6.0, 0.5, "m")
         .describe("Only raises the block when a target is this close, so you keep full speed closing in. Zero holds it the whole fight.")
   );
   private final NumberSetting predictArc = this.register(
      new NumberSetting("Predict Arc", 70.0, 10.0, 180.0, 5.0, "deg")
         .describe(
            "How far an enemy can be looking away from you and still have their swing count as a threat. Wider blocks more, narrower only blocks hits aimed straight at you."
         )
   );
   private final NumberSetting predictRange = this.register(
      new NumberSetting("Predict Range", 4.0, 2.0, 6.0, 0.1, "m").describe("How close an enemy has to be when they swing for the block to go up.")
   );
   private final NumberSetting predictWindow = this.register(
      new NumberSetting("Predict Window", 400.0, 100.0, 1000.0, 50.0, "ms")
         .describe("How long the block stays raised after an enemy swings. Longer is safer against a feint, shorter keeps you faster and hitting more.")
   );
   private final BooleanSetting blockDebug = this.register(new BooleanSetting("Block Debug", false).devOnly());
   private final BooleanSetting hitDebug = this.register(
      new BooleanSetting("Hit Debug", false)
         .devOnly()
         .describe(
            "Writes a line to the log for every hit you land or lose, with how long it took to go out and how far away they were. Use ,hits for the running totals."
         )
   );
   private final NumberSetting minCps = this.register(
      new NumberSetting("Min CPS", 10.0, 1.0, 20.0, 0.1).describe("The slowest it will swing, in swings a second.")
   );
   private final NumberSetting maxCps = this.register(
      new NumberSetting("Max CPS", 13.0, 1.0, 20.0, 0.1).describe("The fastest it will swing, in swings a second.")
   );
   private final BooleanSetting targetCircle = this.register(
      new BooleanSetting("Target Circle", true).describe("Draws a ring moving up and down whatever it's attacking.")
   );
   private final NumberSetting circleSpeed = this.register(new NumberSetting("Circle Speed", 1.0, 0.2, 3.0, 0.05, "x").describe("How fast the ring sweeps."));
   private final RgbSetting circleColour = this.register(new RgbSetting("Circle Colour", -6595338).describe("The ring's colour."));
   private final NumberSetting circleGlow = this.register(
      new NumberSetting("Circle Glow", 8.0, 0.0, 30.0, 0.5).describe("How far the ring's glow spreads. Zero is a plain line.")
   );
   private static final double HARD_REACH = 3.0;
   private static final double REACH_SAFETY = 0.1;
   private static final float MAX_TURN = 22.0F;
   private static final float KNEE_YAW = 7.0F;
   private static final float KNEE_PITCH = 3.0F;
   private static final float SMOOTH_KEEP = 0.35F;
   private static final float RETURN_KEEP = 0.2F;
   private static final float RETURN_DONE = 3.0F;
   private static final float RETURN_ABORT_YAW = 20.0F;
   private static final float RETURN_ABORT_PITCH = 8.0F;
   private static final double OUT_OF_REACH_BIAS = 24.0;
   private static final double OUT_OF_REACH_YAW_BIAS = 360.0;
   private static final int FRESH_TICKS = 5;
   private static final int HOLD_AIM_TICKS = 8;
   private static final float TREMOR_STEP = 0.9F;
   private static final float TREMOR_PULL = 0.2F;
   protected static final String DEBUG = "aura";
   private final List<LivingEntity> targets = new ArrayList();
   private LivingEntity target;
   private final AutoBlock block = new AutoBlock();
   private final BlockPredict predict = new BlockPredict();
   private final KbDisplace displace = new KbDisplace();
   private final BlockAudit audit;
   private boolean wasUsing;
   private volatile boolean blockWanted;
   private long nextClick;
   private long aimedAtMs;
   private long nextSwing;
   private long lastSwitch;
   private volatile int lastHitId = -1;
   private volatile Vec3 lastHitAt;
   private volatile long lastHitTime;
   private float sentYaw = Float.MAX_VALUE;
   private float sentPitch;
   private float yawRemainder;
   private float pitchRemainder;
   private final HandTurn hand = new HandTurn();
   private float tremorYaw;
   private float tremorPitch;
   private int holdTicks;
   private boolean steerSent;
   private boolean steerOnWire;
   private boolean returning;
   private float cameraYaw;
   private float cameraPitch;
   private boolean closing;
   private int splitsFunded;
   private int splitsTwoTick;
   private int splitCredit;
   private int chargeSeen;
   private boolean splitOpen;

   protected MeleeAura(String name, String description) {
      super(name, description, Category.COMBAT, -1);
      AURAS.add(this);
      this.audit = new BlockAudit(name);
      this.autoBlock.revealedBy(this.blockSection);
      this.blockDebug.revealedBy(this.blockSection);
      this.holdRange.visibleWhen(() -> this.blockSection.get() && !this.autoBlock.is("Off") && !this.autoBlock.is("Predict") && !this.autoBlock.is("Smart"));
      this.blockSpeed.visibleWhen(() -> this.blockSection.get() && !this.autoBlock.is("Off"));
      this.predictArc.visibleWhen(() -> this.blockSection.get() && (this.autoBlock.is("Predict") || this.autoBlock.is("Smart")));
      this.predictRange.visibleWhen(() -> this.blockSection.get() && (this.autoBlock.is("Predict") || this.autoBlock.is("Smart")));
      this.predictWindow.visibleWhen(() -> this.blockSection.get() && (this.autoBlock.is("Predict") || this.autoBlock.is("Smart")));
      this.kbFlick.visibleWhen(this.kbDisplace::get).revealedBy(this.kbDisplace);
      this.circleSpeed.visibleWhen(this.targetCircle::get).revealedBy(this.targetCircle);
      this.circleColour.visibleWhen(this.targetCircle::get).revealedBy(this.targetCircle);
      this.circleGlow.visibleWhen(this.targetCircle::get).revealedBy(this.targetCircle);
   }

   protected abstract boolean admits(LivingEntity var1, LocalPlayer var2, ClientLevel var3);

   protected boolean refuses(ItemStack weapon) {
      return false;
   }

   public LivingEntity target() {
      return this.isEnabled() ? this.target : null;
   }

   public boolean engaged() {
      return this.target != null;
   }

   public double attackReach() {
      return this.attackDistance.get();
   }

   public boolean clickDueWithin(long ms) {
      return this.nextClick <= System.currentTimeMillis() + ms;
   }

   public Vec3 aimPoint() {
      LivingEntity at = this.target();
      LocalPlayer player = Minecraft.getInstance().player;
      return at != null && player != null ? aimPointOf(at, player.getEyePosition()) : null;
   }

   public static LivingEntity activeTarget() {
      for (MeleeAura aura : AURAS) {
         if (aura.isEnabled() && aura.target != null) {
            return aura.target;
         }
      }

      return null;
   }

   public static boolean anyEngaged() {
      return activeTarget() != null;
   }

   public static boolean hitDueNextTick() {
      long now = System.currentTimeMillis();

      for (MeleeAura aura : AURAS) {
         if (aura.isEnabled() && aura.target != null && now - aura.aimedAtMs <= 100L && now + 50L >= aura.nextClick) {
            return true;
         }
      }

      return false;
   }

   public static boolean suppressingInput() {
      return anyEngaged();
   }

   private String busyReason(Minecraft minecraft, LocalPlayer player) {
      if (minecraft.gameMode.isDestroying()) {
         return "breaking a block";
      } else if (player.isUsingItem() && !this.block.holds(player)) {
         return "using an item";
      } else if (SlayerQolModule.holdsAura()) {
         return "slayer QoL has the hands";
      } else {
         return Digs.sameTick() ? "a dig this tick" : null;
      }
   }

   public static boolean holdsBlock() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return false;
      } else {
         for (MeleeAura aura : AURAS) {
            if (aura.isEnabled() && aura.block.holds(player)) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean raisingBlock() {
      return AutoBlock.raising();
   }

   public static boolean blocking() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return false;
      } else if (player.isUsingItem() && AutoBlock.blockHand(player) != null) {
         return true;
      } else {
         for (MeleeAura aura : AURAS) {
            if (aura.isEnabled() && aura.block.holds(player)) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean blockingOrWanted() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return false;
      } else if (blocking()) {
         return true;
      } else {
         for (MeleeAura aura : AURAS) {
            if (aura.isEnabled() && aura.blockWanted) {
               return true;
            }
         }

         return false;
      }
   }

   public boolean splitting() {
      return this.autoBlock.is("Cycle");
   }

   public String splitCounts() {
      return "split " + this.splitsFunded + ", two-tick " + this.splitsTwoTick + ", bank " + TickBlink.spendable();
   }

   private static boolean actsOnWorld(Object packet) {
      return packet instanceof ServerboundAttackPacket
         || packet instanceof ServerboundSwingPacket
         || packet instanceof ServerboundInteractPacket
         || packet instanceof ServerboundUseItemPacket
         || packet instanceof ServerboundPlayerActionPacket
         || packet instanceof ServerboundSetCarriedItemPacket;
   }

   private void holdDelimiter() {
      if (!this.splitOpen) {
         TickBlink.beginForeign();
         this.splitOpen = true;
      }
   }

   private void closeSplit() {
      if (this.splitOpen) {
         this.splitOpen = false;
         TickBlink.endForeign();
      }
   }

   protected final void tickEnd(TickEndEvent event) {
      this.closeSplit();
   }

   private void creditStillTicks() {
      int charge = TickBlink.charge();
      if (charge > this.chargeSeen) {
         this.splitCredit = Math.min(2, this.splitCredit + charge - this.chargeSeen);
      }

      this.chargeSeen = charge;
   }

   private static boolean standingStill(Minecraft minecraft, LocalPlayer player) {
      return player.onGround()
         && player.getDeltaMovement().horizontalDistanceSqr() < 1.0E-6
         && !minecraft.options.keyUp.isDown()
         && !minecraft.options.keyDown.isDown()
         && !minecraft.options.keyLeft.isDown()
         && !minecraft.options.keyRight.isDown()
         && !minecraft.options.keyJump.isDown();
   }

   private boolean threatened(Minecraft minecraft, LocalPlayer player) {
      return minecraft.level != null
         && this.predict.wants(minecraft.level, player, this.predictRange.get(), this.predictArc.get(), (long)this.predictWindow.get());
   }

   private void cycleThrough(Minecraft minecraft, LocalPlayer player, boolean canAttack, boolean aimed, long now) {
      if (this.block.owesRaise()) {
         this.block.raise(minecraft, player, this.target, false);
      } else {
         boolean holding = this.block.holds(player);
         boolean canSplit = this.splitCredit > 0 && TickBlink.spendable() > 0 && standingStill(minecraft, player);
         if (canAttack) {
            if (!holding || canSplit && this.openSplit(minecraft, player)) {
               if (holding) {
                  this.splitsFunded++;
               }

               this.sendAttack(minecraft, player);
               this.block.raise(minecraft, player, this.target, true);
            } else {
               this.block.release(minecraft, player);
               this.splitsTwoTick++;
            }
         } else {
            boolean dueNext = aimed && now + 50L >= this.nextClick;
            if (dueNext && holding && !canSplit) {
               this.block.release(minecraft, player);
               this.splitsTwoTick++;
            } else {
               if (!player.isUsingItem()) {
                  this.block.raise(minecraft, player, this.target, false);
               }
            }
         }
      }
   }

   private boolean openSplit(Minecraft minecraft, LocalPlayer player) {
      ClientPacketListener connection = minecraft.getConnection();
      if (connection != null && minecraft.gameMode != null) {
         if (TickBlink.withdraw(1) != 1) {
            return false;
         } else {
            this.splitCredit--;
            this.holdDelimiter();
            this.block.release(minecraft, player);
            connection.send(ServerboundClientTickEndPacket.INSTANCE);
            return true;
         }
      } else {
         return false;
      }
   }

   private void switchThrough(Minecraft minecraft, LocalPlayer player, boolean canAttack) {
      if (this.block.owesRaise()) {
         this.block.raise(minecraft, player, this.target, false);
      } else if (!canAttack) {
         if (!player.isUsingItem()) {
            this.block.raise(minecraft, player, this.target, false);
         }
      } else {
         if (this.block.holds(player) && minecraft.gameMode != null) {
            int blocking = player.getInventory().getSelectedSlot();
            player.getInventory().setSelectedSlot((blocking + 1) % 9);
            ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
            player.getInventory().setSelectedSlot(blocking);
            ((MultiPlayerGameModeAccessor)minecraft.gameMode).ashfall$syncCarriedItem();
            player.stopUsingItem();
            this.block.forget();
         }

         this.sendAttack(minecraft, player);
         this.block.raise(minecraft, player, this.target, true);
      }
   }

   public Snapshot blockAudit() {
      return this.audit.snapshot();
   }

   public static MeleeAura running() {
      for (MeleeAura aura : AURAS) {
         if (aura.isEnabled()) {
            return aura;
         }
      }

      return null;
   }

   public void clearBlockAudit() {
      this.audit.clear();
      this.splitsFunded = 0;
      this.splitsTwoTick = 0;
   }

   public boolean silent() {
      return !this.rotationMode.is("None");
   }

   @Override
   protected void onDisable() {
      this.closing = true;

      try {
         this.reset();
      } finally {
         this.closing = false;
      }

      this.closeSplit();
      TickBlink.stopFunding(this);
      if (this.blockDebug.get()) {
         Chat.debug(this.audit.summary());
      }

      this.blockWanted = false;
      FakeBlock.reset();
      TargetVisualizer.reset();
   }

   @Override
   protected void onEnable() {
      KillAuraModule ravenguard = KillAuraModule.I;
      if (ravenguard != null && ravenguard.isEnabled()) {
         ravenguard.setEnabled(false);
      }

      for (MeleeAura other : AURAS) {
         if (other != this && other.isEnabled()) {
            other.setEnabled(false);
         }
      }

      this.audit.clear();
   }

   static void disableAll() {
      for (MeleeAura aura : AURAS) {
         if (aura.isEnabled()) {
            aura.setEnabled(false);
         }
      }
   }

   protected final void frame(Render2DEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      FakeBlock.tick(this.posing(minecraft), minecraft.isPaused());
      if (this.targetCircle.get() && minecraft.player != null && minecraft.level != null && !minecraft.options.hideGui) {
         TargetVisualizer.frame(minecraft, this.target, event.getTickDelta(), this.circleSpeed.get(), this.circleColour.argb(), (float)this.circleGlow.get());
      } else {
         TargetVisualizer.reset();
      }
   }

   private boolean posing(Minecraft minecraft) {
      if (this.isEnabled() && this.fakeBlock.get() && this.target != null) {
         LocalPlayer player = minecraft.player;
         return player != null && minecraft.screen == null ? ItemTags.melee(player.getItemInHand(InteractionHand.MAIN_HAND)) : false;
      } else {
         return false;
      }
   }

   protected final void tick() {
      if (this.splitting()) {
         TickBlink.startFunding(this);
      } else {
         TickBlink.stopFunding(this);
      }

      this.creditStillTicks();
      this.stepTremor();
      if (this.returning) {
         this.stepReturn();
      }

      this.fight();
      this.sample();
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         this.cameraYaw = player.getYRot();
         this.cameraPitch = player.getXRot();
      }
   }

   private void stepReturn() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.screen == null && SilentAim.heldBy(this) && this.easedReturn()) {
         if (!minecraft.options.keyUse.isDown()
            && !minecraft.options.keyAttack.isDown()
            && !aimSensitive(player.getMainHandItem())
            && !(Math.abs(RotationUtils.wrapDegrees(player.getYRot() - this.cameraYaw)) > 20.0F)
            && !(Math.abs(player.getXRot() - this.cameraPitch) > 8.0F)) {
            float[] camera = new float[]{player.getYRot(), player.getXRot()};
            if (!this.easeOnto(player, camera, 0.2F)) {
               this.finishReturn();
            } else {
               this.returning = true;
               if (Math.abs(RotationUtils.wrapDegrees(this.sentYaw - camera[0])) <= 3.0F && Math.abs(this.sentPitch - camera[1]) <= 3.0F) {
                  this.finishReturn();
               }
            }
         } else {
            this.finishReturn();
         }
      } else {
         this.finishReturn();
      }
   }

   private static boolean aimSensitive(ItemStack held) {
      Item item = held.getItem();
      return item instanceof ProjectileWeaponItem || item instanceof ProjectileItem || item instanceof FishingRodItem || item instanceof EnderpearlItem;
   }

   private void finishReturn() {
      this.returning = false;
      this.sentYaw = Float.MAX_VALUE;
      this.yawRemainder = 0.0F;
      this.pitchRemainder = 0.0F;
      this.hand.reset();
      this.holdTicks = 0;
      boolean held = SilentAim.heldBy(this);
      SilentAim.release(this);
      LocalPlayer player = Minecraft.getInstance().player;
      if (held && player != null) {
         float wanted = RotationUtils.continuous(player, player.getYRot());
         float shift = wanted - player.getYRot();
         if (shift != 0.0F) {
            player.setYRot(wanted);
            player.yRotO += shift;
         }
      }
   }

   private void sample() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.level != null) {
         boolean using = player.isUsingItem();
         if (this.wasUsing && !using) {
            this.audit.clientStopped();
         }

         this.wasUsing = using;
         boolean wanted = this.blockingWanted(minecraft, player);
         this.blockWanted = wanted;
         boolean lifted = false;
         if (using && AutoBlock.usingBlockItem(player)) {
            String level = this.blockSpeed.get();

            NoSlow$Lift lift = switch (level) {
               case "Alternate" -> NoSlow$Lift.ALTERNATE;
               case "Full" -> NoSlow$Lift.FULL;
               default -> NoSlow$Lift.NONE;
            };
            NoSlow.request(player, lift);
            lifted = NoSlow.lifted(player);
         }

         PlayerInfo info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(player.getUUID());
         ClientLevel level = minecraft.level;
         this.audit
            .tick(
               player.getId(),
               player.position(),
               ((AccessorLocalPlayer)player).ashfall$lastSentYRot(),
               using,
               wanted,
               this.autoBlock.get(),
               lifted,
               AutoBlock.blockHand(player),
               AutoBlock.delayTicks(player),
               AutoBlock.blockSound(player),
               info == null ? 100L : info.getLatency(),
               this.blockDebug.get(),
               this.hitDebug.get(),
               id -> {
                  Entity entity = level.getEntity(id);
                  return entity == null ? null : entity.position();
               }
            );
      } else {
         this.wasUsing = false;
         this.blockWanted = false;
      }
   }

   private void fight() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player == null || minecraft.gameMode == null || level == null || minecraft.screen != null) {
         this.reset();
      } else if (RiftQolModule.holdAuras()) {
         Debug.state("aura", "state", "stood down: the rift QoL holds the aim");
         this.reset();
      } else {
         ItemStack weapon = player.getItemInHand(InteractionHand.MAIN_HAND);
         if (this.swordOnly.get() && !ItemTags.melee(weapon)) {
            Debug.state("aura", "state", "stood down: Sword Only, and this is not a melee weapon");
            this.reset();
         } else if (this.refuses(weapon)) {
            Debug.state("aura", "state", "stood down: the held item is on the never-swing list");
            this.reset();
         } else if (!this.findTarget(player, level)) {
            Debug.state("aura", "state", "stood down: nothing in range it is allowed to hit");
            this.reset();
         } else {
            String busy = this.busyReason(minecraft, player);
            if (busy != null) {
               Debug.state("aura", "state", "held: " + busy);
               this.holdAim(player);
            } else {
               this.holdTicks = 0;
               Vec3 eye = player.getEyePosition();
               double distance = distanceToBox(this.target, eye);
               boolean rotating = !this.rotationMode.is("None") && distance <= this.rotateDistance.get();
               long now = System.currentTimeMillis();
               boolean steering = this.kbDisplace.get();
               this.steerOnWire = this.steerSent;
               this.steerSent = false;
               AccessorLocalPlayer wire = (AccessorLocalPlayer)player;
               float serverYaw = wire.ashfall$lastSentYRot();
               float serverPitch = wire.ashfall$lastSentXRot();
               Vec3 serverEye = SilentAim.sentEye(player);
               if (rotating && !this.aimAtTarget(player, level, eye, steering)) {
                  Debug.state("aura", "state", "stood down: " + SilentAim.holder() + " has the aim");
                  this.reset();
               } else {
                  if (!rotating) {
                     this.releaseAim();
                  }

                  boolean clickReady = now >= this.nextClick;
                  boolean inAttackRange = distance <= this.attackDistance.get() && distanceToBox(this.target, serverEye) <= this.attackDistance.get();
                  boolean aimed = inAttackRange
                     && (this.steerOnWire || this.serverRayHitsTarget(serverEye, serverYaw, serverPitch))
                     && !DojoQolModule.holdAttack(this.target)
                     && !SlayerQolModule.holdAttack(this.target)
                     && !this.inHurtCooldown(minecraft, player);
                  if (Debug.on("aura")) {
                     Debug.state(
                        "aura",
                        "hit",
                        aimed
                           ? "hitting"
                           : (
                              !inAttackRange
                                 ? "waiting: out of Attack range"
                                 : (
                                    DojoQolModule.holdAttack(this.target)
                                       ? "waiting: the dojo wants another sword in hand"
                                       : (
                                          SlayerQolModule.holdAttack(this.target)
                                             ? "waiting: a slayer step wants another item in hand"
                                             : (
                                                this.inHurtCooldown(minecraft, player)
                                                   ? "waiting: its hurt cooldown, No Wasted Hits is on"
                                                   : "waiting: still turning onto it"
                                             )
                                       )
                                 )
                           )
                     );
                  }

                  if (aimed) {
                     this.aimedAtMs = now;
                  }

                  boolean canAttack = clickReady && aimed;
                  boolean canSwing = now >= this.nextSwing && distance <= this.swingDistance.get();
                  boolean wantBlock = this.blockingWanted(minecraft, player);
                  if (!wantBlock) {
                     if (this.block.holds(player)) {
                        this.block.release(minecraft, player);
                     }

                     if (canAttack) {
                        this.sendAttack(minecraft, player);
                     } else if (canSwing) {
                        this.sendSwing(player);
                     }
                  } else {
                     if (this.autoBlock.is("Blockhit") || this.autoBlock.is("Off")) {
                        this.blockhitCycle(minecraft, player, canAttack, aimed, now);
                     } else if (this.autoBlock.is("Cycle")) {
                        this.cycleThrough(minecraft, player, canAttack, aimed, now);
                     } else if (this.autoBlock.is("Switch") || this.autoBlock.is("Smart")) {
                        this.switchThrough(minecraft, player, canAttack);
                     } else if (this.autoBlock.is("Swap")) {
                        this.swapThrough(minecraft, player, canAttack);
                     } else {
                        this.holdThrough(minecraft, player, canAttack);
                     }
                  }
               }
            }
         }
      }
   }

   private void swapThrough(Minecraft minecraft, LocalPlayer player, boolean canAttack) {
      if (this.block.owesRaise()) {
         this.block.raise(minecraft, player, this.target, false);
      } else if (!canAttack) {
         if (!player.isUsingItem()) {
            this.block.raise(minecraft, player, this.target, false);
         }
      } else {
         int blocking = player.getInventory().getSelectedSlot();
         int other = AutoBlock.otherSword(player, blocking);
         if (other < 0) {
            this.holdThrough(minecraft, player, canAttack);
         } else {
            player.getInventory().setSelectedSlot(other);

            try {
               this.sendAttack(minecraft, player);
            } finally {
               player.getInventory().setSelectedSlot(blocking);
            }

            this.block.raise(minecraft, player, this.target, true);
         }
      }
   }

   private void holdThrough(Minecraft minecraft, LocalPlayer player, boolean canAttack) {
      if (this.block.owesRaise()) {
         this.block.raise(minecraft, player, this.target, false);
      } else {
         if (canAttack) {
            this.sendAttack(minecraft, player);
            this.block.raise(minecraft, player, this.target, true);
         } else if (!player.isUsingItem()) {
            this.block.raise(minecraft, player, this.target, false);
         }
      }
   }

   private void blockhitCycle(Minecraft minecraft, LocalPlayer player, boolean canAttack, boolean aimed, long now) {
      boolean dueNext = aimed && now + 50L >= this.nextClick;
      if (this.block.owesRaise()) {
         this.block.raise(minecraft, player, this.target, false);
      } else if (canAttack && !this.block.holds(player)) {
         this.sendAttack(minecraft, player);
         this.block.raise(minecraft, player, this.target, true);
      } else if (canAttack || dueNext) {
         this.block.release(minecraft, player);
      } else if (!player.isUsingItem()) {
         this.block.raise(minecraft, player, this.target, false);
      }
   }

   private boolean blockingWanted(Minecraft minecraft, LocalPlayer player) {
      if (this.target == null || AutoBlock.blockHand(player) == null) {
         return false;
      } else if (minecraft.options.keyUse.isDown()) {
         return true;
      } else if (this.autoBlock.is("Off")) {
         return false;
      } else if (!this.autoBlock.is("Predict") && !this.autoBlock.is("Smart")) {
         double range = this.holdRange.get();
         return range <= 0.0 || distanceToBox(this.target, player.getEyePosition()) <= range;
      } else {
         return this.threatened(minecraft, player);
      }
   }

   private boolean inHurtCooldown(Minecraft minecraft, LocalPlayer player) {
      if (this.hitSelect.get() && this.target.hurtTime > 0) {
         PlayerInfo info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(player.getUUID());
         long ping = info == null ? 0L : info.getLatency();
         return this.target.hurtTime * 50L > ping;
      } else {
         return false;
      }
   }

   private void sendAttack(Minecraft minecraft, LocalPlayer player) {
      if (MirrorverseHelper.mirroredBox(player.getEyePosition(), this.target) == null) {
         minecraft.gameMode.attack(player, this.target);
      }

      player.swing(InteractionHand.MAIN_HAND);
      TargetVisualizer.hit();
      this.lastHitId = this.target.getId();
      this.lastHitAt = this.target.position();
      this.lastHitTime = System.currentTimeMillis();
      this.nextClick = System.currentTimeMillis() + this.rollDelay();
      this.nextSwing = this.nextClick;
   }

   protected final void packet(PacketReceivedEvent event) {
      this.audit.received(event.getPacket());
      if (event.getPacket() instanceof ClientboundAnimatePacket animate && (animate.getAction() == 0 || animate.getAction() == 3)) {
         this.predict.sawSwing(animate.getId());
      }

      boolean recent = System.currentTimeMillis() - this.lastHitTime <= 1000L;
      if (event.getPacket() instanceof ClientboundSoundPacket sound) {
         Vec3 at = new Vec3(sound.getX(), sound.getY(), sound.getZ());
         if (this.isOwnHitSound(sound.getSound(), at, -1)) {
            event.cancel();
         }

         if (recent && Dev.on()) {
            Vec3 hit = this.lastHitAt;
            SoundTrace.heard(
               this.getName().toLowerCase(Locale.ROOT),
               sound.getSound(),
               sound.getPitch(),
               sound.getVolume(),
               at.x,
               at.y,
               at.z,
               hit == null ? "target_dist=?" : String.format(Locale.ROOT, "target_dist=%.1f", at.distanceTo(hit)),
               event.isCancelled()
            );
         }
      } else if (event.getPacket() instanceof ClientboundSoundEntityPacket sound) {
         if (this.isOwnHitSound(sound.getSound(), null, sound.getId())) {
            event.cancel();
         }

         if (recent && Dev.on()) {
            SoundTrace.heard(
               this.getName().toLowerCase(Locale.ROOT),
               sound.getSound(),
               sound.getPitch(),
               sound.getVolume(),
               Double.NaN,
               0.0,
               0.0,
               "on entity " + sound.getId() + (sound.getId() == this.lastHitId ? " (the target)" : ""),
               event.isCancelled()
            );
         }
      }
   }

   protected final void sent(PacketSendEvent event) {
      if (!event.isCancelled() && this.splitting() && TickBlink.funding() && actsOnWorld(event.getPacket()) && Minecraft.getInstance().isSameThread()) {
         this.holdDelimiter();
      }

      LivingEntity fighting = this.target;
      this.audit
         .sent(
            event.getPacket(),
            fighting == null ? -1 : fighting.getId(),
            fighting == null ? null : fighting.position(),
            fighting == null ? Integer.MAX_VALUE : fighting.tickCount,
            TickBlink.npcHeld(),
            event.getPacket() instanceof ServerboundAttackPacket ? this.context(fighting) : null
         );
   }

   private Context context(LivingEntity fighting) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null && fighting != null) {
         AccessorLocalPlayer wire = (AccessorLocalPlayer)player;
         float wireYaw = wire.ashfall$lastSentYRot();
         float wirePitch = wire.ashfall$lastSentXRot();
         Vec3 wireEye = SilentAim.sentEye(player);
         ItemStack held = player.getMainHandItem();
         Vec3 velocity = player.getDeltaMovement();
         long now = System.currentTimeMillis();
         return new Context(
            fighting.getName().getString(),
            fighting.getType().toShortString(),
            fighting.getHealth(),
            fighting.hurtTime,
            distanceToBox(fighting, wireEye),
            player.position().distanceTo(fighting.position()),
            fighting.getY() - player.getY(),
            this.serverRayHitsTarget(wireEye, wireYaw, wirePitch),
            degreesOffBox(wireEye, wireYaw, wirePitch, fighting),
            BacktrackModule.hitSelecting(),
            held.isEmpty() ? "bare hand" : held.getHoverName().getString().replaceAll("§.", ""),
            player.getInventory().getSelectedSlot(),
            this.autoBlock.get(),
            String.format(Locale.ROOT, "%.1f-%.1f", this.minCps.get(), this.maxCps.get()),
            this.lastHitTime == 0L ? -1L : now - this.lastHitTime,
            wireYaw,
            wirePitch,
            player.getYRot(),
            player.getXRot(),
            player.isSprinting(),
            player.onGround(),
            player.isShiftKeyDown(),
            player.isInWater(),
            Math.hypot(velocity.x, velocity.z),
            TickBlink.charge(),
            SilentAim.holder(),
            Setbacks.agoMs()
         );
      } else {
         return null;
      }
   }

   private static double degreesOffBox(Vec3 eye, float yaw, float pitch, LivingEntity entity) {
      Vec3 to = RotationUtils.closestPoint(boxOf(entity, eye), eye).subtract(eye);
      if (to.lengthSqr() < 1.0E-6) {
         return 0.0;
      } else {
         double cos = Vec3.directionFromRotation(pitch, yaw).dot(to.normalize());
         return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, cos))));
      }
   }

   private boolean isOwnHitSound(Holder<SoundEvent> sound, Vec3 at, int entityId) {
      if (System.currentTimeMillis() - this.lastHitTime > 1000L) {
         return false;
      } else {
         String path = ((SoundEvent)sound.value()).location().getPath();
         if (path.startsWith("entity.player.attack.")) {
            LocalPlayer player = Minecraft.getInstance().player;
            return player != null && (at == null || at.distanceToSqr(player.position()) < 16.0);
         } else if (!path.endsWith(".hurt")) {
            return false;
         } else if (entityId >= 0) {
            return entityId == this.lastHitId;
         } else {
            Vec3 hit = this.lastHitAt;
            return hit != null && at.distanceToSqr(hit) < 6.25;
         }
      }
   }

   private void sendSwing(LocalPlayer player) {
      player.swing(InteractionHand.MAIN_HAND);
      this.nextSwing = System.currentTimeMillis() + this.rollDelay();
   }

   private long rollDelay() {
      double low = Math.min(this.minCps.get(), this.maxCps.get());
      double high = Math.max(this.minCps.get(), this.maxCps.get());
      double cps = low + Math.random() * (high - low);
      return (long)(1000.0 / Math.max(1.0, Math.min(20.0, cps)));
   }

   private boolean findTarget(LocalPlayer player, ClientLevel level) {
      LivingEntity previous = this.target;
      this.target = null;
      this.targets.clear();
      Vec3 eye = player.getEyePosition();
      double max = this.maxDistance();
      AABB search = player.getBoundingBox().inflate(max + 1.0);
      AABB room = MirrorverseHelper.craftRoom(eye);
      if (room != null) {
         search = search.minmax(room);
      }

      for (Entity entity : level.getEntities(player, search)) {
         if (entity instanceof LivingEntity living
            && living != player
            && !(living instanceof ArmorStand)
            && living.isAlive()
            && !(living.getHealth() <= 0.0F)
            && living.tickCount >= 5
            && this.admits(living, player, level)) {
            AABB image = MirrorverseHelper.mirroredBox(eye, living);
            if ((image == null || MirrorverseHelper.hittable(eye, living, image))
               && !(distanceToBox(living, eye) > max)
               && (this.throughWalls.get() || MirrorverseHelper.mirroredBox(eye, living) != null || player.hasLineOfSight(living))) {
               this.targets.add(living);
            }
         }
      }

      if (this.targets.isEmpty()) {
         return false;
      } else {
         this.targets.sort(this.comparator(player, eye));
         int keep = (int)this.targetsAmount.get();
         if (this.targets.size() > keep) {
            this.targets.subList(keep, this.targets.size()).clear();
         }

         this.target = (LivingEntity)this.targets.get(0);
         long now = System.currentTimeMillis();
         if (now - this.lastSwitch < (long)this.switchDelay.get() && this.targets.contains(previous)) {
            this.target = previous;
         }

         if (this.target != previous) {
            this.lastSwitch = now;
         }

         return true;
      }
   }

   private Comparator<LivingEntity> comparator(LocalPlayer player, Vec3 eye) {
      double reach = this.attackDistance.get();
      Comparator<LivingEntity> base = this.ordinary(player, eye, reach);
      Comparator<LivingEntity> trial = DojoQolModule.order(eye, reach);
      return trial == null ? base : trial.thenComparing(base);
   }

   private Comparator<LivingEntity> ordinary(LocalPlayer player, Vec3 eye, double reach) {
      String var5 = this.sortMode.get();

      return switch (var5) {
         case "Distance" -> Comparator.comparingDouble(entity -> distanceToBox(entity, eye));
         case "Yaw" -> Comparator.comparingDouble(entity -> {
            double distance = distanceToBox(entity, eye);
            return distance <= reach ? yawDistance(player, eye, entity) : 360.0 + distance;
         });
         case "Armor" -> Comparator.comparingDouble(entity -> {
            double distance = distanceToBox(entity, eye);
            return distance <= reach ? entity.getArmorValue() : 24.0 + distance;
         });
         default -> Comparator.comparingDouble(entity -> {
            double distance = distanceToBox(entity, eye);
            return distance <= reach ? entity.getHealth() : 24.0 + distance;
         });
      };
   }

   private double maxDistance() {
      return Math.max(this.rotateDistance.get(), Math.max(this.swingDistance.get(), this.attackDistance.get()));
   }

   private boolean aimAtTarget(LocalPlayer player, ClientLevel level, Vec3 eye, boolean steering) {
      Vec3 aim = aimPointOf(this.target, eye);
      float[] want = RotationUtils.look(eye, aim);
      if (steering) {
         Steer steer = this.displace.steer(level, this.target, eye, boxOf(this.target, eye), want[0], (float)this.kbFlick.get(), 2.9);
         if (steer != null) {
            want[0] = steer.yaw();
            this.steerSent = steer.offBody();
         }
      }

      return this.easeOnto(player, want, 0.35F);
   }

   static Vec3 aimPointOf(LivingEntity target, Vec3 eye) {
      AABB box = boxOf(target, eye);
      Vec3 nearest = RotationUtils.closestPoint(box, eye);
      double height = box.maxY - box.minY;
      Vec3 body = new Vec3((box.minX + box.maxX) * 0.5, box.minY + height * 0.6, (box.minZ + box.maxZ) * 0.5);
      return eye.distanceTo(body) > 2.9 ? nearest : body;
   }

   private boolean easeOnto(LocalPlayer player, float[] want, float keep) {
      float fromYaw = this.sentYaw == Float.MAX_VALUE ? player.getYRot() : this.sentYaw;
      float fromPitch = this.sentYaw == Float.MAX_VALUE ? player.getXRot() : this.sentPitch;
      if (this.rotationSpeed.is("Human")) {
         float[] to = this.hand.next(fromYaw, fromPitch, want[0] + this.tremorYaw, want[1] + this.tremorPitch, Style.WARP, 22.0F);
         return this.land(to[0], to[1]);
      } else {
         float jitter = 0.85F + (float)Math.random() * 0.3F;
         float yawDelta;
         float pitchDelta;
         if (this.rotationSpeed.is("Smooth")) {
            yawDelta = knee(RotationUtils.wrapDegrees(want[0] - fromYaw), 7.0F, keep * jitter);
            pitchDelta = knee(want[1] - fromPitch, 3.0F, keep * jitter);
         } else {
            float factor = this.speedFactor() * jitter;
            yawDelta = RotationUtils.wrapDegrees(want[0] - fromYaw) * factor;
            pitchDelta = (want[1] - fromPitch) * factor;
         }

         yawDelta = Math.clamp(yawDelta, -22.0F, 22.0F);
         pitchDelta = Math.clamp(pitchDelta, -13.200001F, 13.200001F);
         float gcd = RotationUtils.gcd();
         if (gcd > 0.0F) {
            float accumulatedYaw = yawDelta + this.yawRemainder;
            float accumulatedPitch = pitchDelta + this.pitchRemainder;
            yawDelta = Math.round(accumulatedYaw / gcd) * gcd;
            pitchDelta = Math.round(accumulatedPitch / gcd) * gcd;
            this.yawRemainder = accumulatedYaw - yawDelta;
            this.pitchRemainder = accumulatedPitch - pitchDelta;
         }

         return this.land(fromYaw + yawDelta, Math.clamp(fromPitch + pitchDelta, -90.0F, 90.0F));
      }
   }

   private boolean land(float yaw, float pitch) {
      if (!SilentAim.set(yaw, pitch, this)) {
         return false;
      } else {
         this.sentYaw = yaw;
         this.sentPitch = pitch;
         this.returning = false;
         return true;
      }
   }

   private void stepTremor() {
      if (!this.rotationSpeed.is("Human")) {
         this.tremorYaw = 0.0F;
         this.tremorPitch = 0.0F;
      } else {
         this.tremorYaw = this.tremorYaw + (((float)Math.random() - 0.5F) * 0.9F - this.tremorYaw * 0.2F);
         this.tremorPitch = this.tremorPitch + (((float)Math.random() - 0.5F) * 0.9F * 0.6F - this.tremorPitch * 0.2F);
      }
   }

   private boolean easedReturn() {
      return this.rotationSpeed.is("Smooth") || this.rotationSpeed.is("Human");
   }

   private boolean holdAim(LocalPlayer player) {
      if (this.sentYaw != Float.MAX_VALUE && SilentAim.heldBy(this) && ++this.holdTicks <= 8 && SilentAim.set(this.sentYaw, this.sentPitch, this)) {
         return true;
      } else {
         this.releaseAim();
         return false;
      }
   }

   private static float knee(float delta, float knee, float keep) {
      float size = Math.abs(delta);
      return size <= knee ? delta : Math.signum(delta) * (knee + (size - knee) * keep);
   }

   private float speedFactor() {
      String var1 = this.rotationSpeed.get();

      return switch (var1) {
         case "Fast" -> 0.65F;
         case "Normal" -> 0.4F;
         case "Slow" -> 0.22F;
         default -> 1.0F;
      };
   }

   private boolean serverRayHitsTarget(Vec3 eye, float serverYaw, float serverPitch) {
      if (this.rotationMode.is("None")) {
         return true;
      } else if (this.target == null) {
         return false;
      } else {
         AABB box = boxOf(this.target, eye);
         Vec3 look = RotationUtils.dir(serverYaw, serverPitch);
         Vec3 end = eye.add(look.scale(3.0));
         double dx = this.target.xOld - this.target.getX();
         double dy = this.target.yOld - this.target.getY();
         double dz = (this.target.zOld - this.target.getZ()) * (MirrorverseHelper.mirroredBox(eye, this.target) == null ? 1 : -1);

         for (double t = 0.0; t <= 1.0; t += 0.25) {
            AABB at = box.move(dx * t, dy * t, dz * t);
            if (at.contains(eye)) {
               return true;
            }

            Optional<Vec3> hit = at.clip(eye, end);
            if (hit.isPresent() && ((Vec3)hit.get()).distanceTo(eye) <= 2.9) {
               return true;
            }
         }

         return false;
      }
   }

   private static double yawDistance(LocalPlayer player, Vec3 eye, LivingEntity entity) {
      float[] want = RotationUtils.look(eye, RotationUtils.closestPoint(boxOf(entity, eye), eye));
      return Math.abs(RotationUtils.wrapDegrees(want[0] - player.getYRot()));
   }

   static double distanceToBox(LivingEntity entity, Vec3 eye) {
      return RotationUtils.closestPoint(boxOf(entity, eye), eye).distanceTo(eye);
   }

   static AABB boxOf(LivingEntity entity, Vec3 eye) {
      AABB mirrored = MirrorverseHelper.mirroredBox(eye, entity);
      AABB box = mirrored != null ? mirrored : entity.getBoundingBox();
      if (!BacktrackModule.hitSelecting()) {
         return box;
      } else {
         Vec3 shift = Backtrack.offsetToReal(entity);
         return shift.lengthSqr() < 1.0E-9 ? box : box.move(shift);
      }
   }

   private void releaseAim() {
      this.steerSent = false;
      this.steerOnWire = false;
      if (this.easedReturn() && !this.closing && this.sentYaw != Float.MAX_VALUE && SilentAim.heldBy(this)) {
         this.returning = true;
      } else {
         this.finishReturn();
      }
   }

   private void reset() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         this.block.release(minecraft, minecraft.player);
      } else {
         this.block.forget();
      }

      this.predict.forget();
      this.displace.forget();
      this.target = null;
      this.targets.clear();
      this.nextClick = 0L;
      this.nextSwing = 0L;
      this.releaseAim();
   }
}
