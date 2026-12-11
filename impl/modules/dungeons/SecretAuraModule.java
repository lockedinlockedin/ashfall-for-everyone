package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.autop3.P3Walk;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.etherpath.world.Unbreakables;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$DoorKind;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Kind;
import com.notmeower.client.impl.dungeon.api.DungeonLayout$Tile;
import com.notmeower.client.impl.dungeon.api.DungeonPhase;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.P3Sections;
import com.notmeower.client.impl.dungeon.api.P3Sections$Section;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.dungeon.api.PhaseTracker$Start;
import com.notmeower.client.impl.dungeon.api.SecretSignals;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PostMotionEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.SecretAuraModule.Recent;
import com.notmeower.client.impl.modules.dungeons.esp.DoorEsp;
import com.notmeower.client.impl.modules.skyblock.CustomSoundsModule;
import com.notmeower.client.impl.utils.HitVectors;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

public class SecretAuraModule extends Module {
   public static final String DEBUG = "secretaura";
   private static final String FOV_MODE = "FOV";
   private final ModeSetting mode = this.register(
      (new ModeSetting("Targeting", "Nearby", "Nearby", "FOV", "Triggerbot") {
            {
               Objects.requireNonNull(SecretAuraModule.this);
            }

            @Override
            public void setValue(String value) {
               super.setValue("Reticle".equals(value) ? "FOV" : value);
            }
         })
         .describe(
            "Nearby grabs anything in reach. FOV only grabs what's near your crosshair; at width 0 only what your crosshair is on. Triggerbot clicks the secret your crosshair is on."
         )
   );
   private final BooleanSetting showClick = this.register(new BooleanSetting("Hand Feedback", true).describe("Shows your hand swing when it clicks something."));
   private final BooleanSetting rotate = this.register(
      new BooleanSetting("Rotate", true)
         .describe("Turns your aim to each secret for a moment before clicking it, without moving your camera. Off, it clicks without turning.")
   );
   private final NumberSetting clickDelay = this.register(
      new NumberSetting("Click Delay", 200.0, 0.0, 1000.0, 1.0, "ms").describe("How long it waits between clicks.")
   );
   private final BooleanSetting inBlinks = this.register(
      new BooleanSetting("Click in blinks", false)
         .describe("Grabs the secret you're blinking at while the blink is still running, so you don't have to stop on top of it.")
   );
   private final NumberSetting triggerDelay = this.register(
      new NumberSetting("Trigger Delay", 50.0, 10.0, 1000.0, 1.0, "ms").describe("How long your crosshair has to rest on a secret before it clicks it.")
   );
   private Object lookTarget;
   private long lookSince;
   private Object firedOn;
   private long lastDueNanos;
   private final BooleanSetting doorAura = this.register(
      new BooleanSetting("Unlock Doors", false).describe("Uses a carried key on the nearest matching dungeon door.")
   );
   private final BooleanSetting faceDoor = this.register(new BooleanSetting("Turn After Unlock", false).describe("Faces the doorway after using its key."));
   private final NumberSetting range = this.register(
      new NumberSetting("Interact Reach", 5.0, 4.5, 6.0, 0.1).describe("Maximum distance for chests and levers.")
   );
   private final NumberSetting skullRange = this.register(new NumberSetting("Head Reach", 4.0, 3.5, 5.0, 0.1).describe("Maximum distance for essence heads."));
   private final NumberSetting bossRange = this.register(new NumberSetting("Boss Reach", 4.0, 3.5, 6.0, 0.1).describe("Maximum reach inside a boss arena."));
   private final NumberSetting fovRange = this.register(
      new NumberSetting("FOV Interact Reach", 5.0, 3.0, 6.0, 0.1)
         .alias("Interact Reach")
         .label("Interact Reach")
         .describe("Maximum distance for chests and levers.")
   );
   private final NumberSetting fovSkullRange = this.register(
      new NumberSetting("FOV Head Reach", 4.0, 3.0, 5.0, 0.1).alias("Head Reach").label("Head Reach").describe("Maximum distance for essence heads.")
   );
   private final NumberSetting fovBossRange = this.register(
      new NumberSetting("FOV Boss Reach", 4.0, 3.0, 6.0, 0.1).alias("Boss Reach").label("Boss Reach").describe("Maximum reach inside a boss arena.")
   );
   private final StringSetting item = this.register(
      new StringSetting("Safe Held Item", "Dungeonbreaker").describe("Item to hold while it clicks. Part of the name is enough.")
   );
   private final BooleanSetting onlyClickOnce = this.register(
      new BooleanSetting("Single Attempt", false).describe("Clicks each secret only once until you toggle the module. Off, it keeps clicking them.")
   );
   private final Map<BlockPos, Long> lastClicked = new HashMap();
   private static final long UNANSWERED_RETRY_MS = 3000L;
   private final BooleanSetting bossOnly = this.register(
      new BooleanSetting("Boss Secrets Only", false).describe("Only grabs secrets in boss arenas. Doors still get opened.")
   );
   private final BooleanSetting crystals = this.register(
      new BooleanSetting("Energy Crystals", false).describe("Also picks up the Energy Crystals during Maxor on floor 7.")
   );
   private final List<EndCrystal> crystalBoxes = new ArrayList();
   private static final double CRYSTAL_SHOW_RANGE = 16.0;
   private static final float CRYSTAL_FILL_IN_REACH = 0.35F;
   private final NumberSetting fov = this.register(
      new NumberSetting("Reticle Width", 60.0, 0.0, 180.0, 1.0, "°")
         .describe("How wide the area around your crosshair is. At 0 it only clicks the secret your crosshair is on.")
   );
   private final BooleanSetting onlyVisible = this.register(
      new BooleanSetting("Require Secret View", false).alias("Require Sightline").describe("Ignores secrets hidden behind solid blocks.")
   );
   private final BooleanSetting breakInWay = this.register(
      new BooleanSetting("Break Blocks In The Way", false).describe("Breaks the blocks hiding a secret with your Dungeonbreaker, so it can be clicked.")
   );
   private final NumberSetting digDelay = this.register(
      new NumberSetting("Dig Start Delay", 250.0, 0.0, 2000.0, 10.0, "ms")
         .describe("How long it waits before it starts breaking towards a hidden secret. Later blocks don't wait.")
   );
   private BlockPos hiddenTarget;
   private BlockPos digSecret;
   private long digWantedAt;
   private boolean digStarted;
   private long digHiddenAt;
   private long lastDigAt;
   private final BooleanSetting drawCircle = this.register(
      new BooleanSetting("Show Reticle Boundary", true).describe("Draws the reticle circle around your crosshair.")
   );
   private final RgbSetting circleColour = this.register(new RgbSetting("Reticle Color", -1062010881).describe("Colour of that circle."));
   private static final float CIRCLE_STROKE = 1.5F;
   private final Map<BlockPos, Long> clickedBlocks = new LinkedHashMap();
   private static final Set<String> BLACKLISTED_ROOMS = Set.of("Water Board", "Three Weirdos");
   private final Set<BlockPos> lightsFlipped = new HashSet();
   private PhaseTracker$Start lightsFor = PhaseTracker$Start.NEVER;
   private static final int DOOR_Y = 69;
   private static final int OUTLINE_ARGB = -2135752705;
   private static final float OUTLINE_FILL = 0.5F;
   private static final float OUTLINE_STROKE = 2.0F;
   private int burstTicks;
   private boolean inBurst;
   private static final String CRYSTAL_ITEM = "Energy Crystal";
   private static final double PLACED_Y = 224.375;
   private static final long TICK_NANOS = 50000000L;
   private BlockPos aimed;
   private boolean aimOnWire;
   private boolean releaseOnMotion;
   private int aimTicks;
   private static final int AIM_TIMEOUT_TICKS = 10;
   private boolean walkLent;
   private static final int GAP_PARTS = 8;
   private static final double LAND_MARGIN = 0.05;
   private static final List<String> SPENT_LINES = List.of(
      "This chest has already been searched", "This lever has already been used", "That chest is already open"
   );
   private static final long VERDICT_WINDOW_MS = 600L;
   private final List<Recent> recent = new ArrayList();
   private static final Pattern LEGACY = Pattern.compile("(?i)§[0-9A-FK-OR]");

   private double reach() {
      return (this.fovMode() ? this.fovRange : this.range).get();
   }

   private double headReach() {
      return (this.fovMode() ? this.fovSkullRange : this.skullRange).get();
   }

   private double bossReach() {
      return (this.fovMode() ? this.fovBossRange : this.bossRange).get();
   }

   static boolean attemptUsed(long clickedAt, long answeredAt, long now) {
      return answeredAt >= clickedAt || now - clickedAt < 3000L;
   }

   private boolean singleAttemptUsed(BlockPos pos, long now) {
      Long clickedAt = (Long)this.lastClicked.get(pos);
      return clickedAt != null && attemptUsed(clickedAt, SecretSignals.answeredAt(pos), now);
   }

   private static boolean leverDone(BlockPos pos, BlockState state, Long clickedAt, long now) {
      return SecretSignals.writtenOff(pos)
         || SecretSignals.flipStands(pos, state)
         || clickedAt != null && awaitingAnswer(clickedAt, SecretSignals.answeredAt(pos), now);
   }

   static boolean awaitingAnswer(long clickedAt, long answeredAt, long now) {
      return answeredAt < clickedAt && now - clickedAt < 3000L;
   }

   public SecretAuraModule() {
      super("Secret Aura", "Normal 360 degree aura and FOV based aura for dungeon secrets", Category.DUNGEONS, -1);
      this.showClick.visibleWhen(() -> !this.fovMode());
      this.rotate.visibleWhen(() -> !this.triggerMode());
      this.clickDelay.visibleWhen(() -> !this.triggerMode());
      this.triggerDelay.visibleWhen(this::triggerMode);
      this.faceDoor.visibleWhen(this::aura);
      this.fov.visibleWhen(this::fovMode);
      this.range.visibleWhen(() -> !this.fovMode());
      this.skullRange.visibleWhen(() -> !this.fovMode());
      this.bossRange.visibleWhen(() -> !this.fovMode());
      this.fovRange.visibleWhen(this::fovMode);
      this.fovSkullRange.visibleWhen(this::fovMode);
      this.fovBossRange.visibleWhen(this::fovMode);
      this.onlyVisible.visibleWhen(this::fovMode);
      this.breakInWay.visibleWhen(() -> this.fovMode() && this.onlyVisible.get());
      this.digDelay.visibleWhen(() -> this.fovMode() && this.onlyVisible.get() && this.breakInWay.get());
      this.drawCircle.visibleWhen(this::fovMode);
      this.circleColour.visibleWhen(this::fovMode);
   }

   private boolean aura() {
      return this.mode.is("Nearby");
   }

   private boolean fovMode() {
      return this.mode.is("FOV");
   }

   public boolean reticle() {
      return this.fovMode();
   }

   public boolean inReticle(BlockPos pos) {
      WorldRender$View view = WorldRender.camera();
      ClientLevel level = Minecraft.getInstance().level;
      return view != null && level != null && touchesCircle(view, shapeBox(level, pos), this.fov.get());
   }

   private boolean triggerMode() {
      return this.mode.is("Triggerbot");
   }

   private static boolean lightsLever(BlockPos pos) {
      return pos.getZ() == 142 && pos.getX() >= 58 && pos.getX() <= 62 && pos.getY() >= 133 && pos.getY() <= 136;
   }

   private static boolean lightsFirst(BlockPos pos) {
      boolean corner = (pos.getX() == 58 || pos.getX() == 62) && (pos.getY() == 133 || pos.getY() == 136);
      return corner || pos.getX() == 60 && (pos.getY() == 134 || pos.getY() == 135);
   }

   private boolean lightsTurn(BlockPos pos) {
      PhaseTracker$Start p3 = PhaseTracker.startOf(DungeonPhase.TERMINALS);
      if (!p3.equals(this.lightsFor)) {
         this.lightsFlipped.clear();
         this.lightsFor = p3;
      }

      if (this.lightsFlipped.contains(pos)) {
         return false;
      } else {
         P3Sections$Section section = P3Sections.current();
         return section == P3Sections$Section.S2 ? !lightsFirst(pos) : (section == null || section == P3Sections$Section.S1) && lightsFirst(pos);
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      this.crystalBoxes.clear();
      this.burstTicks = 0;
      long now = System.nanoTime();
      long delayNanos = this.delayNanos();
      this.clickedBlocks.entrySet().removeIf(entry -> now - (Long)entry.getValue() >= delayNanos);
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null && minecraft.gameMode != null) {
         if (!LocationUtils.isCurrentArea(Island.DUNGEON)) {
            Debug.state("secretaura", "state", "idle — not in a dungeon");
         } else {
            if (this.crystals.get() && this.triggerMode() && this.crystalsLive(self, LocationUtils.inDungeonBoss())) {
               this.crystalBoxes
                  .addAll(
                     minecraft.level
                        .getEntitiesOfClass(EndCrystal.class, self.getBoundingBox().inflate(16.0), crystal -> crystal.isAlive() && !placedCrystal(crystal))
                  );
            }

            Room here = DungeonScanner.current();
            String room = here != null && here.data() != null ? here.data().name() : null;
            if (room != null && BLACKLISTED_ROOMS.contains(room)) {
               Debug.state("secretaura", "state", "idle — " + room + " is blacklisted");
            } else if (this.clickReady() || this.rotate.get() && this.dueByNextTick()) {
               if (containerOpen(minecraft, self)) {
                  Debug.state("secretaura", "state", "idle — a container is open");
               } else {
                  if (this.doorAura.get() && this.clickReady()) {
                     this.scanAndClickDoors(minecraft, self);
                  }

                  boolean ready = this.clickReady();
                  if (ready || !this.triggerMode() && this.rotate.get() && this.dueByNextTick()) {
                     boolean inBoss = LocationUtils.inDungeonBoss();
                     if (this.bossOnly.get() && !inBoss) {
                        Debug.state("secretaura", "state", "idle — Boss only, and this is not the boss");
                     } else if (this.triggerMode()) {
                        this.triggerClick(minecraft, self, inBoss);
                     } else if (!ready || this.aimed != null || !this.crystalsLive(self, inBoss) || !this.clickNearbyCrystal(minecraft, self)) {
                        this.scanAndClick(minecraft, self, inBoss);
                     }
                  }
               }
            }
         }
      }
   }

   public static boolean clickWhatIsInReach() {
      if (!(ModuleManager.byId("Secret Aura") instanceof SecretAuraModule aura)) {
         return false;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (aura.isEnabled() && aura.inBlinks.get() && self != null && minecraft.level != null && minecraft.gameMode != null) {
            aura.burstTicks++;
            aura.inBurst = true;

            boolean var4;
            try {
               boolean used = aura.burstTurn(minecraft, self);
               if (used) {
                  aura.burstTicks = 0;
               }

               var4 = used;
            } finally {
               aura.inBurst = false;
            }

            return var4;
         } else {
            return false;
         }
      }
   }

   private boolean burstTurn(Minecraft minecraft, LocalPlayer self) {
      if (LocationUtils.isCurrentArea(Island.DUNGEON) && this.clickReady()) {
         Room here = DungeonScanner.current();
         String room = here != null && here.data() != null ? here.data().name() : null;
         if (room != null && BLACKLISTED_ROOMS.contains(room)) {
            return false;
         } else if (containerOpen(minecraft, self)) {
            return false;
         } else {
            boolean inBoss = LocationUtils.inDungeonBoss();
            if (this.bossOnly.get() && !inBoss) {
               return false;
            } else {
               if (!inBoss) {
                  Integer slot = Hotbar.slotOf(this.item.get());
                  if (slot == null || self.getInventory().getSelectedSlot() != slot) {
                     return false;
                  }
               }

               BlockHitResult hit = this.crosshairSecret(minecraft.level, self, inBoss);
               if (hit == null) {
                  return false;
               } else {
                  BlockPos target = hit.getBlockPos();
                  if (!this.clickSecret(minecraft, self, target, minecraft.level.getBlockState(target), hit)) {
                     return false;
                  } else {
                     this.clickedBlocks.put(target.immutable(), System.nanoTime());
                     return true;
                  }
               }
            }
         }
      } else {
         return false;
      }
   }

   private int burstPaceTicks() {
      return Math.max(1, (int)Math.ceil(this.delayNanos() / 5.0E7));
   }

   private boolean dueByNextTick() {
      return ready(this.lastDueNanos, System.nanoTime() + 50000000L, this.delayNanos());
   }

   private boolean crystalsLive(LocalPlayer self, boolean inBoss) {
      return this.crystals.get() && inBoss && PhaseTracker.current() == DungeonPhase.MAXOR && Hotbar.slotOf(self, "Energy Crystal") == null;
   }

   private static boolean placedCrystal(EndCrystal crystal) {
      return Math.abs(crystal.getY() - 224.375) < 0.01;
   }

   private List<EndCrystal> crystalsInReach(ClientLevel level, LocalPlayer self, Vec3 eye) {
      double reach = self.entityInteractionRange();
      return level.getEntitiesOfClass(
         EndCrystal.class,
         new AABB(eye, eye).inflate(reach + 2.0),
         crystal -> crystal.isAlive() && !placedCrystal(crystal) && RotationUtils.closestPoint(crystal.getBoundingBox(), eye).distanceTo(eye) <= reach
      );
   }

   private boolean clickNearbyCrystal(Minecraft minecraft, LocalPlayer self) {
      ClientLevel level = minecraft.level;
      Vec3 eye = sentEye(self);
      WorldRender$View view = this.fovMode() ? WorldRender.camera() : null;
      if (this.fovMode() && view == null) {
         return false;
      } else {
         EndCrystal best = null;
         double bestDistance = Double.MAX_VALUE;

         for (EndCrystal crystal : this.crystalsInReach(level, self, eye)) {
            AABB box = crystal.getBoundingBox();
            if (view == null
               || touchesCircle(view, box, this.fov.get())
                  && (!this.onlyVisible.get() || WorldRender.lineOfSight(RotationUtils.closestPoint(box, self.getEyePosition())))) {
               double distance = RotationUtils.closestPoint(box, eye).distanceTo(eye);
               if (distance < bestDistance) {
                  best = crystal;
                  bestDistance = distance;
               }
            }
         }

         if (best == null) {
            return false;
         } else {
            Vec3 live = self.getEyePosition();
            AABB box = best.getBoundingBox();
            Vec3 at = box.contains(live) ? live : (Vec3)box.clip(live, box.getCenter()).orElse(box.getCenter());
            return this.clickCrystal(minecraft, self, best, at);
         }
      }
   }

   private EntityHitResult crosshairCrystal(ClientLevel level, LocalPlayer self) {
      Vec3 eye = sentEye(self);
      double reach = self.entityInteractionRange();
      Vec3 from = self.getEyePosition();
      Vec3 to = from.add(self.getViewVector(1.0F).scale(reach + 2.0));
      double blocked = level.clip(new ClipContext(from, to, Block.OUTLINE, Fluid.NONE, self)).getLocation().distanceToSqr(from);
      EntityHitResult best = null;
      double bestDistance = Double.MAX_VALUE;

      for (EndCrystal crystal : this.crystalsInReach(level, self, eye)) {
         AABB box = crystal.getBoundingBox().inflate(crystal.getPickRadius());
         Vec3 at = box.contains(from) ? from : (Vec3)box.clip(from, to).orElse(null);
         if (at != null && !(at.distanceTo(eye) > reach)) {
            double distance = at.distanceToSqr(from);
            if (distance <= blocked && distance < bestDistance) {
               best = new EntityHitResult(crystal, at);
               bestDistance = distance;
            }
         }
      }

      return best;
   }

   private boolean clickCrystal(Minecraft minecraft, LocalPlayer self, EndCrystal crystal, Vec3 at) {
      if (minecraft.gameMode != null && this.clickReady()) {
         this.lastDueNanos = dueAt(this.lastDueNanos, System.nanoTime(), this.delayNanos());
         minecraft.gameMode.interact(self, crystal, new EntityHitResult(crystal, at), InteractionHand.MAIN_HAND);
         if (!CustomSoundsModule.secretAuraCrystal()) {
            self.playSound((SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value(), 0.1F, 1.0F);
         }

         Debug.log(
            "secretaura",
            "clicked the energy crystal "
               + crystal.getId()
               + " at "
               + String.format(Locale.ROOT, "%.2f", RotationUtils.closestPoint(crystal.getBoundingBox(), sentEye(self)).distanceTo(sentEye(self)))
               + "b from its box"
         );
         return true;
      } else {
         return false;
      }
   }

   private boolean triggerClick(Minecraft minecraft, LocalPlayer self, boolean inBoss) {
      EntityHitResult crystal = this.crystalsLive(self, inBoss) ? this.crosshairCrystal(minecraft.level, self) : null;
      BlockHitResult hit = crystal == null ? this.crosshairSecret(minecraft.level, self, inBoss) : null;
      Object look = crystal != null ? crystal.getEntity().getId() : (hit == null ? null : hit.getBlockPos().immutable());
      long now = System.nanoTime();
      if (look == null || !look.equals(this.lookTarget)) {
         this.lookTarget = look;
         this.lookSince = now;
         this.firedOn = null;
      }

      if (look == null) {
         Debug.state("secretaura", "state", "no secret under the crosshair");
         return false;
      } else if (look.equals(this.firedOn)) {
         Debug.state("secretaura", "state", "clicked " + look + " this look — look away to click again");
         return false;
      } else if (!triggerTick(this.lookSince, now, this.delayNanos())) {
         return false;
      } else if (crystal != null) {
         if (this.clickCrystal(minecraft, self, (EndCrystal)crystal.getEntity(), crystal.getLocation())) {
            this.firedOn = look;
            return true;
         } else {
            return false;
         }
      } else {
         BlockPos target = (BlockPos)look;
         BlockState state = minecraft.level.getBlockState(target);
         if (inBoss) {
            if (this.clickSecret(minecraft, self, target, state, hit)) {
               this.firedOn = target;
            }
         } else {
            Integer slot = Hotbar.slotOf(this.item.get());
            if (slot == null) {
               Debug.state("secretaura", "swap", "no \"" + this.item.get() + "\" on the hotbar — nothing sent");
               return false;
            }

            if (!SilentSwap.free()) {
               Debug.state("secretaura", "swap", "the hand is busy with " + SilentSwap.holder() + " — next tick");
               return false;
            }

            SilentSwap.useSlot(slot, "secret aura trigger", () -> this.triggerIfStillThere(minecraft, target, inBoss));
         }

         this.clickedBlocks.put(target, System.nanoTime());
         pling(self);
         Debug.log("secretaura", "triggered on " + state.getBlock().getName().getString() + " at " + target.toShortString());
         return true;
      }
   }

   private void triggerIfStillThere(Minecraft minecraft, BlockPos target, boolean inBoss) {
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null) {
         BlockHitResult hit = this.crosshairSecret(level, self, inBoss);
         if (hit != null && hit.getBlockPos().equals(target)) {
            if (this.clickSecret(minecraft, self, target, level.getBlockState(target), hit)) {
               this.firedOn = target;
            }
         } else {
            this.clickedBlocks.remove(target);
            Debug.log("secretaura", "did not click " + target.toShortString() + " — by the time the swap landed the crosshair had left it");
         }
      }
   }

   private BlockHitResult crosshairSecret(ClientLevel level, LocalPlayer self, boolean inBoss) {
      double reach = inBoss ? this.bossRange.get() : this.range.get();
      double headReach = this.skullRange.get();
      Vec3 from = self.getEyePosition();
      Vec3 to = from.add(self.getViewVector(1.0F).scale(Math.max(reach, headReach) + 2.0));
      BlockHitResult hit = level.clip(new ClipContext(from, to, Block.OUTLINE, Fluid.NONE, self));
      if (hit.getType() != Type.BLOCK) {
         return null;
      } else {
         BlockPos pos = hit.getBlockPos();
         BlockState state = level.getBlockState(pos);
         net.minecraft.world.level.block.Block block = state.getBlock();
         if (!(block instanceof ChestBlock)
            && !(block instanceof TrappedChestBlock)
            && !(block instanceof LeverBlock)
            && !(block instanceof AbstractSkullBlock)) {
            return null;
         } else if (block instanceof LeverBlock && lightsLever(pos) && !this.lightsTurn(pos)) {
            return null;
         } else if (block instanceof LeverBlock && leverDone(pos, state, (Long)this.lastClicked.get(pos), System.currentTimeMillis())) {
            return null;
         } else if (!this.onlyClickOnce.get() || !SecretSignals.isSpent(pos) && !this.singleAttemptUsed(pos, System.currentTimeMillis())) {
            boolean skull = block instanceof AbstractSkullBlock;
            if (HitVectors.cubeReach(sentEye(self), pos) > (skull ? headReach : reach)) {
               return null;
            } else {
               return skull && !Secrets.isSecretHead(pos) ? null : hit;
            }
         } else {
            return null;
         }
      }
   }

   static boolean triggerTick(long since, long now, long delay) {
      return now - since >= delay - 25000000L;
   }

   private static boolean containerOpen(Minecraft minecraft, LocalPlayer self) {
      return self.hasContainerOpen() || minecraft.screen instanceof AbstractContainerScreen;
   }

   private static Vec3 sentEye(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY() + self.getEyeHeight(), sent.ashfall$lastSentZ());
   }

   private boolean scanAndClick(Minecraft minecraft, LocalPlayer self, boolean inBoss) {
      ClientLevel level = minecraft.level;
      Vec3 eye = sentEye(self);
      double reach = inBoss ? this.bossReach() : this.reach();
      double headReach = this.headReach();
      double cube = Math.max(reach, headReach);
      WorldRender$View view = this.fovMode() ? WorldRender.camera() : null;
      if (this.fovMode() && view == null) {
         Debug.state("secretaura", "state", "idle — no camera to measure the circle against");
         return false;
      } else {
         if (this.aimed != null && !this.rotate.get()) {
            this.dropAim();
         }

         if (this.aimed != null) {
            BlockPos held = this.aimed;
            if (this.releaseOnMotion) {
               return false;
            }

            boolean still = SilentAim.heldBy(this) && stillSecret(level, held) && withinReach(level, eye, held, reach, headReach);
            if (!still) {
               Debug.log("secretaura", "dropped the turn onto " + held.toShortString() + " after " + this.aimTicks + " tick(s)");
               this.dropAim();
            } else if (!this.aimOnWire) {
               return false;
            }
         }

         BlockPos target = this.aimed;
         if (target == null) {
            BlockPos picked = this.nextTarget(level, eye, cube, reach, headReach, view);
            long nowMs = System.currentTimeMillis();
            if (this.hiddenTarget != null && !inBoss && (picked == null || this.lastClicked.containsKey(picked))) {
               if (!this.hiddenTarget.equals(this.digSecret) || nowMs - this.digHiddenAt > 1000L) {
                  this.digSecret = this.hiddenTarget;
                  this.digWantedAt = nowMs;
                  this.digStarted = false;
               }

               this.digHiddenAt = nowMs;
               if (!this.digStarted && nowMs - this.digWantedAt < this.digDelay.get()) {
                  Debug.state("secretaura", "dig", "waiting to start on " + this.hiddenTarget.toShortString());
                  return false;
               }

               if (this.digTowards(minecraft, self, this.hiddenTarget)) {
                  this.digStarted = true;
                  this.lastDigAt = nowMs;
                  return true;
               }
            }

            if (picked != null && picked.equals(this.digSecret) && nowMs - this.lastDigAt < digSettleMs()) {
               Debug.state("secretaura", "dig", "letting the way to " + picked.toShortString() + " settle");
               return false;
            }

            if (picked == null) {
               Debug.state("secretaura", "state", "nothing in reach (cube " + String.format(Locale.ROOT, "%.1f", cube) + "b)");
               return false;
            }

            if (this.rotate.get()) {
               this.aimAt(level, self, eye, picked, reach, cube + 2.0);
               return false;
            }

            target = picked;
         }

         if (!this.clickReady()) {
            return false;
         } else {
            BlockHitResult hit = this.rotate.get() ? aimedHit(self, target, cube) : HitVectors.hitVector(target, eye);
            if (hit == null && !this.rotate.get()) {
               Debug.state("secretaura", "state", "no face to click on " + target.toShortString() + " — the ray from the sent eye misses its shape");
               return false;
            } else if (hit == null) {
               Debug.state("secretaura", "state", "the sent heading misses " + target.toShortString() + " — turning again");
               this.dropAim();
               this.aimAt(level, self, eye, target, reach, cube + 2.0);
               return false;
            } else {
               double dist = HitVectors.cubeReach(eye, target);
               BlockState state = level.getBlockState(target);
               if (inBoss) {
                  this.clickSecret(minecraft, self, target, state, hit);
               } else {
                  Integer slot = Hotbar.slotOf(this.item.get());
                  if (slot == null) {
                     Debug.state("secretaura", "swap", "no \"" + this.item.get() + "\" on the hotbar — nothing sent");
                     return false;
                  }

                  if (!SilentSwap.free()) {
                     Debug.state("secretaura", "swap", "the hand is busy with " + SilentSwap.holder() + " — next tick");
                     return false;
                  }

                  BlockPos swapTarget = target;
                  SilentSwap.useSlot(slot, "secret aura", () -> this.clickIfStillThere(minecraft, swapTarget, reach), () -> {
                     if (swapTarget.equals(this.aimed)) {
                        this.dropAim();
                     }
                  });
               }

               this.clickedBlocks.put(target.immutable(), System.nanoTime());
               pling(self);
               Debug.log(
                  "secretaura",
                  "clicked "
                     + state.getBlock().getName().getString()
                     + " at "
                     + target.toShortString()
                     + " at "
                     + String.format(Locale.ROOT, "%.2f", dist)
                     + "b from its cube"
               );
               return true;
            }
         }
      }
   }

   private BlockPos nextTarget(ClientLevel level, Vec3 eye, double cube, double reach, double skullReach, WorldRender$View view) {
      BlockPos high = BlockPos.containing(eye.add(cube, cube, cube));
      BlockPos low = BlockPos.containing(eye.add(-cube, -cube, -cube));
      MutableBlockPos cursor = new MutableBlockPos();
      boolean once = this.onlyClickOnce.get();
      boolean dig = this.breakInWay.get() && this.onlyVisible.get();
      this.hiddenTarget = null;
      long now = System.currentTimeMillis();
      BlockPos oldest = null;
      long oldestAt = 0L;

      for (int x = Math.min(low.getX(), high.getX()); x <= Math.max(low.getX(), high.getX()); x++) {
         for (int y = Math.min(low.getY(), high.getY()); y <= Math.max(low.getY(), high.getY()); y++) {
            for (int z = Math.min(low.getZ(), high.getZ()); z <= Math.max(low.getZ(), high.getZ()); z++) {
               cursor.set(x, y, z);
               BlockState state = level.getBlockState(cursor);
               net.minecraft.world.level.block.Block block = state.getBlock();
               if ((block instanceof ChestBlock || block instanceof TrappedChestBlock || block instanceof LeverBlock || block instanceof AbstractSkullBlock)
                  && (!(block instanceof LeverBlock) || !lightsLever(cursor) || this.lightsTurn(cursor))) {
                  Long clickedAt = (Long)this.lastClicked.get(cursor);
                  if ((!(block instanceof LeverBlock) || !leverDone(cursor, state, clickedAt, now))
                     && (!once || !SecretSignals.isSpent(cursor) && !this.singleAttemptUsed(cursor, now))) {
                     boolean skull = block instanceof AbstractSkullBlock;
                     if (!(HitVectors.cubeReach(eye, cursor) > (skull ? skullReach : reach))
                        && (view == null || touchesCircle(view, shapeBox(level, cursor), this.fov.get()))
                        && (!skull || Secrets.isSecretHead(cursor))) {
                        if (view != null && (this.onlyVisible.get() || this.fov.get() <= 0.0) && !this.seen(level, cursor)) {
                           if (dig && clickedAt == null && this.hiddenTarget == null) {
                              this.hiddenTarget = cursor.immutable();
                           }
                        } else {
                           if (clickedAt == null) {
                              return cursor.immutable();
                           }

                           if (oldest == null || clickedAt - oldestAt < 0L) {
                              oldest = cursor.immutable();
                              oldestAt = clickedAt;
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return oldest;
   }

   private float circleRadius(WorldRender$View view) {
      return circleRadius(view, this.fov.get());
   }

   static float circleRadius(WorldRender$View view, double fovDegrees) {
      double[] basis = view.basis();
      double halfHeight = basis[6] / 2.0;
      double radius = halfHeight * Math.tan(Math.toRadians(fovDegrees) / 2.0) / basis[3];
      return (float)Math.min(radius, Math.hypot(basis[5], basis[6]));
   }

   private static AABB shapeBox(ClientLevel level, BlockPos pos) {
      VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
      return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
   }

   private boolean seen(ClientLevel level, BlockPos pos) {
      if (this.breakInWay.get() && this.onlyVisible.get()) {
         LocalPlayer self = Minecraft.getInstance().player;
         return self != null && inTheWay(level, self, pos) == null;
      } else {
         return visible(level, pos);
      }
   }

   private static BlockPos inTheWay(ClientLevel level, LocalPlayer self, BlockPos secret) {
      Vec3 live = self.getEyePosition();
      Vec3 middle = shapeBox(level, secret).getCenter();
      BlockHitResult hit = level.clip(new ClipContext(live, middle, Block.COLLIDER, Fluid.NONE, self));
      return hit.getType() != Type.MISS && !hit.getBlockPos().equals(secret) ? hit.getBlockPos() : null;
   }

   private static long digSettleMs() {
      int ping = PingTracker.currentMs();
      return (ping < 0 ? 150 : ping) + 100L;
   }

   private boolean digTowards(Minecraft minecraft, LocalPlayer self, BlockPos secret) {
      ClientLevel level = minecraft.level;
      BlockPos blocker = inTheWay(level, self, secret);
      if (blocker == null) {
         return false;
      } else {
         BlockState state = level.getBlockState(blocker);
         net.minecraft.world.level.block.Block block = state.getBlock();
         Room room = DungeonScanner.current();
         if (!state.isAir()
            && !(state.getDestroySpeed(level, blocker) < 0.0F)
            && !Unbreakables.stateIds()[net.minecraft.world.level.block.Block.getId(state)]
            && !(block instanceof AbstractSkullBlock)
            && !(block instanceof LeverBlock)
            && !(block instanceof ButtonBlock)
            && (room == null || room.data() == null || room.data().type() != RoomType.PUZZLE)) {
            double hand = self.blockInteractionRange();
            if (new AABB(blocker).distanceToSqr(sentEye(self)) > hand * hand) {
               return false;
            } else if (!DungeonBreakerAuraModule.digFor(blocker, "secret aura dig")) {
               return false;
            } else {
               Debug.log("secretaura", "digging " + block.getName().getString() + " at " + blocker.toShortString() + " in the way of " + secret.toShortString());
               return true;
            }
         } else {
            Debug.state("secretaura", "dig", "the block hiding " + secret.toShortString() + " is not one to dig");
            return false;
         }
      }
   }

   static boolean touchesCircle(WorldRender$View view, AABB box, double fovDegrees) {
      double[] basis = view.basis();
      double[] forward = view.forward();
      if (!(fovDegrees <= 0.0)) {
         double[] right = view.right();
         double[] up = view.up();
         double minH = Double.MAX_VALUE;
         double maxH = -Double.MAX_VALUE;
         double minV = Double.MAX_VALUE;
         double maxV = -Double.MAX_VALUE;
         int front = 0;

         for (int corner = 0; corner < 8; corner++) {
            double x = (corner & 1) == 0 ? box.minX : box.maxX;
            double y = (corner & 2) == 0 ? box.minY : box.maxY;
            double z = (corner & 4) == 0 ? box.minZ : box.maxZ;
            double dx = x - basis[0];
            double dy = y - basis[1];
            double dz = z - basis[2];
            double depth = dx * forward[0] + dy * forward[1] + dz * forward[2];
            if (!(depth <= 0.05)) {
               front++;
               double h = (dx * right[0] + dy * right[1] + dz * right[2]) / depth;
               double v = (dx * up[0] + dy * up[1] + dz * up[2]) / depth;
               minH = Math.min(minH, h);
               maxH = Math.max(maxH, h);
               minV = Math.min(minV, v);
               maxV = Math.max(maxV, v);
            }
         }

         if (front == 0) {
            return false;
         } else if (front < 8) {
            return true;
         } else {
            double h = Math.max(0.0, Math.max(minH, -maxH));
            double v = Math.max(0.0, Math.max(minV, -maxV));
            double tangent = Math.tan(Math.toRadians(fovDegrees) / 2.0);
            return h * h + v * v <= tangent * tangent;
         }
      } else {
         Vec3 eye = new Vec3(basis[0], basis[1], basis[2]);
         Vec3 far = eye.add(forward[0] * 64.0, forward[1] * 64.0, forward[2] * 64.0);
         return box.contains(eye) || box.clip(eye, far).isPresent();
      }
   }

   private static boolean visible(ClientLevel level, BlockPos pos) {
      LocalPlayer self = Minecraft.getInstance().player;
      return self == null ? false : WorldRender.lineOfSight(RotationUtils.closestPoint(HitVectors.blockAABB(level, pos), self.getEyePosition()));
   }

   private void aimAt(ClientLevel level, LocalPlayer self, Vec3 eye, BlockPos target, double reach, double range) {
      BlockState state = level.getBlockState(target);
      VoxelShape shape = state.getShape(level, target);
      Vec3 point = shape.isEmpty() ? Vec3.atCenterOf(target) : shape.bounds().move(target).getCenter();
      boolean lever = state.getBlock() instanceof LeverBlock;
      float yaw;
      float pitch;
      if (lever) {
         float travel = SilentAim.heldBy(P3Walk.class) ? P3Walk.heading() : self.getYRot();
         float[] heading = leverHeading(self, eye, target, point, travel, reach, range);
         if (heading == null) {
            Debug.state("secretaura", "aim", "no heading meets " + target.toShortString() + " from where the click will be judged");
            return;
         }

         yaw = heading[0];
         pitch = heading[1];
      } else {
         float[] look = RotationUtils.look(eye, point);
         yaw = RotationUtils.continuous(self, look[0]);
         pitch = Math.max(-90.0F, Math.min(90.0F, look[1]));
      }

      if (SilentAim.set(yaw, pitch, this) || lever && this.borrowWalk(self, yaw, pitch, target)) {
         if (lever) {
            SilentAim.giveWay(this);
         }

         this.aimed = target.immutable();
         this.aimOnWire = false;
         this.releaseOnMotion = false;
         this.aimTicks = 0;
      } else {
         Debug.state("secretaura", "aim", "refused, held by " + SilentAim.holder());
      }
   }

   private static float[] leverHeading(LocalPlayer self, Vec3 eye, BlockPos lever, Vec3 point, float travel, double reach, double range) {
      Vec3 step = new Vec3(self.getX() - self.xo, self.getY() - self.yo, self.getZ() - self.zo);
      Vec3 first = eye.add(step);
      Vec3 second = first.add(step);
      if (HitVectors.cubeReach(first, lever) > reach) {
         return null;
      } else {
         Vec3 middle = first.add(step.scale(0.5));
         float[] look = RotationUtils.look(middle, point);
         float direct = look[0];
         float directPitch = Math.max(-90.0F, Math.min(90.0F, look[1]));
         AABB cube = new AABB(lever);
         double interact = self.blockInteractionRange();
         double[] limits = new double[]{
            Math.min(range, Math.max(interact, entry(first, direct, directPitch, cube))),
            Math.min(range, Math.max(interact, entry(second, direct, directPitch, cube)))
         };
         if (step.horizontalDistanceSqr() <= 1.0E-4) {
            return lands(first, second, direct, directPitch, cube, limits) ? new float[]{RotationUtils.continuous(self, direct), directPitch} : null;
         } else {
            float bestYaw = Float.NaN;
            float bestPitch = 0.0F;
            float bestError = Float.MAX_VALUE;

            for (int eighths = -3; eighths <= 4; eighths++) {
               float eighth = travel + 45.0F * eighths;
               float gap = Mth.wrapDegrees(direct - eighth);
               if (!(Math.abs(gap) > 45.0F)) {
                  for (int part = 0; part <= 8; part++) {
                     float yaw = eighth + gap * part / 8.0F;
                     float pitch = part == 8 ? directPitch : pitchThrough(middle, yaw, cube, point.y);
                     if (!Float.isNaN(pitch) && lands(first, second, yaw, pitch, cube, limits)) {
                        float error = Math.abs(gap) * part / 8.0F;
                        if (error < bestError) {
                           bestYaw = yaw;
                           bestPitch = pitch;
                           bestError = error;
                        }
                        break;
                     }
                  }
               }
            }

            return Float.isNaN(bestYaw) ? null : new float[]{RotationUtils.continuous(self, bestYaw), bestPitch};
         }
      }
   }

   static float pitchThrough(Vec3 eye, float yaw, AABB cube, double y) {
      double radians = Math.toRadians(yaw);
      double dx = -Math.sin(radians);
      double dz = Math.cos(radians);
      double near = 0.0;
      double far = Double.MAX_VALUE;
      if (Math.abs(dx) < 1.0E-9) {
         if (eye.x < cube.minX || eye.x > cube.maxX) {
            return Float.NaN;
         }
      } else {
         double a = (cube.minX - eye.x) / dx;
         double b = (cube.maxX - eye.x) / dx;
         near = Math.max(near, Math.min(a, b));
         far = Math.min(far, Math.max(a, b));
      }

      if (Math.abs(dz) < 1.0E-9) {
         if (eye.z < cube.minZ || eye.z > cube.maxZ) {
            return Float.NaN;
         }
      } else {
         double a = (cube.minZ - eye.z) / dz;
         double b = (cube.maxZ - eye.z) / dz;
         near = Math.max(near, Math.min(a, b));
         far = Math.min(far, Math.max(a, b));
      }

      if (!(near > far) && !(far <= 0.001)) {
         double across = (near + far) / 2.0;
         return (float)Math.max(-90.0, Math.min(90.0, -Math.toDegrees(Math.atan2(y - eye.y, across))));
      } else {
         return Float.NaN;
      }
   }

   private static boolean lands(Vec3 first, Vec3 second, float yaw, float pitch, AABB cube, double[] limits) {
      AABB inside = cube.deflate(0.05);
      Vec3 dir = RotationUtils.dir(yaw, pitch);
      return (inside.contains(first) || inside.clip(first, first.add(dir.scale(limits[0]))).isPresent())
         && (inside.contains(second) || inside.clip(second, second.add(dir.scale(limits[1]))).isPresent());
   }

   private static double entry(Vec3 eye, float yaw, float pitch, AABB box) {
      if (box.contains(eye)) {
         return 0.0;
      } else {
         Optional<Vec3> at = box.clip(eye, eye.add(RotationUtils.dir(yaw, pitch).scale(64.0)));
         return at.isPresent() ? ((Vec3)at.get()).distanceTo(eye) : Double.MAX_VALUE;
      }
   }

   private boolean borrowWalk(LocalPlayer self, float yaw, float pitch, BlockPos lever) {
      if (!SilentAim.heldBy(P3Walk.class)) {
         return false;
      } else if (!P3Walk.yieldAim()) {
         return false;
      } else if (!SilentAim.setToward(yaw, pitch, this, P3Walk.heading())) {
         P3Walk.resumeAim(self);
         return false;
      } else {
         this.walkLent = true;
         Logger.info("secret aura took the walk's heading for a lever, pos=" + lever.toShortString());
         return true;
      }
   }

   private static BlockHitResult aimedHit(LocalPlayer self, BlockPos target, double reach) {
      return HitVectors.hitAlong(target, sentEye(self), SilentAim.sentYaw(self), SilentAim.sentPitch(self), reach + 2.0);
   }

   private static boolean stillSecret(ClientLevel level, BlockPos pos) {
      net.minecraft.world.level.block.Block block = level.getBlockState(pos).getBlock();
      return block instanceof ChestBlock || block instanceof TrappedChestBlock || block instanceof LeverBlock || block instanceof AbstractSkullBlock;
   }

   private static boolean withinReach(ClientLevel level, Vec3 eye, BlockPos pos, double reach, double headReach) {
      boolean skull = level.getBlockState(pos).getBlock() instanceof AbstractSkullBlock;
      return HitVectors.cubeReach(eye, pos) <= (skull ? headReach : reach);
   }

   private void dropAim() {
      if (this.aimed != null) {
         SilentAim.release(this);
      }

      this.aimed = null;
      this.aimOnWire = false;
      this.releaseOnMotion = false;
      this.aimTicks = 0;
      if (this.walkLent) {
         this.walkLent = false;
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null && !SilentAim.active()) {
            P3Walk.resumeAim(self);
         }
      }
   }

   @EventHandler
   private void onPostMotion(PostMotionEvent event) {
      if (this.aimed != null) {
         if (!this.releaseOnMotion && SilentAim.heldBy(this) && ++this.aimTicks <= 10) {
            this.aimOnWire = true;
         } else {
            this.dropAim();
         }
      }
   }

   private void clickIfStillThere(Minecraft minecraft, BlockPos target, double reach) {
      if (!this.clickReady()) {
         this.clickedBlocks.remove(target);
      } else {
         LocalPlayer self = minecraft.player;
         ClientLevel level = minecraft.level;
         if (self != null && level != null) {
            BlockState state = level.getBlockState(target);
            net.minecraft.world.level.block.Block block = state.getBlock();
            boolean secretKind = block instanceof ChestBlock
               || block instanceof TrappedChestBlock
               || block instanceof LeverBlock
               || block instanceof AbstractSkullBlock;
            if (this.fovMode()) {
               WorldRender$View view = WorldRender.camera();
               if (view == null || !touchesCircle(view, new AABB(target), this.fov.get()) || this.onlyVisible.get() && !this.seen(level, target)) {
                  this.clickedBlocks.remove(target);
                  Debug.log("secretaura", "did not click " + target.toShortString() + " — by the time the swap landed it had left the circle");
                  return;
               }
            }

            Vec3 eye = sentEye(self);
            double limit = block instanceof AbstractSkullBlock ? this.headReach() : reach;
            BlockHitResult hit = null;
            if (secretKind && HitVectors.cubeReach(eye, target) <= limit) {
               if (!this.rotate.get()) {
                  hit = HitVectors.hitVector(target, eye);
               } else if (target.equals(this.aimed) && SilentAim.heldBy(this)) {
                  hit = aimedHit(self, target, Math.max(reach, this.headReach()));
               }
            }

            if (hit == null) {
               this.clickedBlocks.remove(target);
               if (target.equals(this.aimed)) {
                  this.dropAim();
               }

               Debug.log(
                  "secretaura", "did not click " + target.toShortString() + " — by the time the swap landed it was out of reach, gone, or off the sent heading"
               );
            } else {
               this.clickSecret(minecraft, self, target, state, hit);
            }
         }
      }
   }

   private boolean clickSecret(Minecraft minecraft, LocalPlayer self, BlockPos target, BlockState state, BlockHitResult hit) {
      long at = System.currentTimeMillis();
      if (this.click(minecraft, self, target, state, hit)) {
         if (target.equals(this.aimed)) {
            this.releaseOnMotion = true;
         }

         this.lastClicked.put(target.immutable(), at);
         if (state.getBlock() instanceof LeverBlock && lightsLever(target)) {
            this.lightsFlipped.add(target.immutable());
         }

         return true;
      } else {
         return false;
      }
   }

   private boolean click(Minecraft minecraft, LocalPlayer self, BlockPos target, BlockState state, BlockHitResult hit) {
      if (minecraft.gameMode != null && this.clickReady()) {
         this.lastDueNanos = dueAt(this.lastDueNanos, System.nanoTime(), this.delayNanos());
         SecretSignals.attempted(target, state);
         this.recent.add(new Recent(target, System.currentTimeMillis()));
         minecraft.gameMode.useItemOn(self, InteractionHand.MAIN_HAND, hit);
         CustomSoundsModule.secretAuraClicked(target, state);
         if (this.showClick.get()) {
            self.swing(InteractionHand.MAIN_HAND);
         } else if (self.connection != null) {
            self.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
         }

         return true;
      } else {
         return false;
      }
   }

   private static void pling(LocalPlayer self) {
      if (!CustomSoundsModule.replacesSecretAuraPling()) {
         self.playSound((SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value(), 0.1F, 1.0F);
      }
   }

   private boolean clickReady() {
      return this.inBurst ? this.burstTicks >= this.burstPaceTicks() : ready(this.lastDueNanos, System.nanoTime(), this.delayNanos());
   }

   static boolean ready(long lastDue, long now, long delay) {
      return lastDue == 0L || now - lastDue >= delay;
   }

   static long dueAt(long lastDue, long now, long delay) {
      return lastDue != 0L && now - (lastDue + delay) < delay ? lastDue + delay : now;
   }

   private long delayNanos() {
      return (long)((this.triggerMode() ? this.triggerDelay.get() : this.clickDelay.get()) * 1000000.0);
   }

   private boolean scanAndClickDoors(Minecraft minecraft, LocalPlayer self) {
      ClientLevel level = minecraft.level;
      if (!DungeonLayout.ready()) {
         return false;
      } else {
         Vec3 eye = sentEye(self);
         double reach = this.reach();
         BlockPos door = null;
         DungeonLayout$DoorKind doorKind = null;
         double best = Double.MAX_VALUE;

         for (DungeonLayout$Tile tile : DungeonLayout.tiles()) {
            if (tile.kind() == DungeonLayout$Kind.DOOR) {
               BlockPos at = nearestDoorBlock(level, tile, eye);
               if (at != null) {
                  net.minecraft.world.level.block.Block block = level.getBlockState(at).getBlock();
                  DungeonLayout$DoorKind kind = block == Blocks.COAL_BLOCK
                     ? DungeonLayout$DoorKind.WITHER
                     : (block == Blocks.RED_TERRACOTTA ? DungeonLayout$DoorKind.BLOOD : tile.door());
                  if ((kind == DungeonLayout$DoorKind.WITHER || kind == DungeonLayout$DoorKind.BLOOD)
                     && DoorEsp.hasKey(kind)
                     && !this.clickedBlocks.containsKey(at)) {
                     double distance = HitVectors.cubeReach(eye, at);
                     if (distance < best) {
                        best = distance;
                        door = at;
                        doorKind = kind;
                     }
                  }
               }
            }
         }

         if (door != null && !(best > reach)) {
            net.minecraft.world.level.block.Block block = level.getBlockState(door).getBlock();
            if (block != Blocks.COAL_BLOCK && block != Blocks.RED_TERRACOTTA) {
               return false;
            } else {
               BlockHitResult hit = HitVectors.hitVector(door, eye);
               if (hit == null) {
                  return false;
               } else {
                  if (this.faceDoor.get() && this.aura()) {
                     float yaw = RotationUtils.look(eye, door.getCenter())[0];
                     float pitch = RotationUtils.look(self.getEyePosition(), door.getCenter())[1];
                     RotationUtils.face(self, yaw, pitch);
                  }

                  BlockPos target = door;
                  DungeonLayout$DoorKind targetKind = doorKind;
                  Integer slot = Hotbar.slotOf(this.item.get());
                  if (slot == null) {
                     slot = SilentSwap.originalSlot();
                  }

                  SilentSwap.useSlot(slot, "secret aura doors", () -> this.clickDoorIfStillThere(minecraft, target, targetKind, reach));
                  this.clickedBlocks.put(door.immutable(), System.nanoTime());
                  Debug.log("secretaura", "clicked a " + doorKind.name().toLowerCase(Locale.ROOT) + " door at " + door.toShortString());
                  return true;
               }
            }
         } else {
            return false;
         }
      }
   }

   private static BlockPos nearestDoorBlock(ClientLevel level, DungeonLayout$Tile tile, Vec3 eye) {
      BlockPos nearest = null;
      double best = Double.MAX_VALUE;
      boolean acrossX = (tile.row() & 1) == 1;

      for (int height = 0; height < 4; height++) {
         for (int offset = -1; offset <= 1; offset++) {
            BlockPos at = new BlockPos(tile.worldX() + (acrossX ? offset : 0), 69 + height, tile.worldZ() + (acrossX ? 0 : offset));
            net.minecraft.world.level.block.Block block = level.getBlockState(at).getBlock();
            if (block == Blocks.COAL_BLOCK || block == Blocks.RED_TERRACOTTA) {
               double distance = HitVectors.cubeReach(eye, at);
               if (distance < best) {
                  best = distance;
                  nearest = at;
               }
            }
         }
      }

      return nearest;
   }

   private void clickDoorIfStillThere(Minecraft minecraft, BlockPos target, DungeonLayout$DoorKind kind, double reach) {
      if (!this.clickReady()) {
         this.clickedBlocks.remove(target);
      } else {
         LocalPlayer self = minecraft.player;
         ClientLevel level = minecraft.level;
         if (self != null && level != null) {
            BlockState state = level.getBlockState(target);
            net.minecraft.world.level.block.Block block = state.getBlock();
            if ((block == Blocks.COAL_BLOCK || block == Blocks.RED_TERRACOTTA) && DoorEsp.hasKey(kind)) {
               Vec3 eye = sentEye(self);
               if (HitVectors.cubeReach(eye, target) > reach) {
                  this.clickedBlocks.remove(target);
               } else {
                  BlockHitResult hit = HitVectors.hitVector(target, eye);
                  if (hit == null) {
                     this.clickedBlocks.remove(target);
                  } else {
                     this.click(minecraft, self, target, state, hit);
                  }
               }
            } else {
               this.clickedBlocks.remove(target);
            }
         }
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         ClientLevel level = Minecraft.getInstance().level;
         if (view != null && level != null) {
            if (this.fovMode() && this.drawCircle.get() && LocationUtils.isCurrentArea(Island.DUNGEON)) {
               float[] centre = WorldRender.crosshair(view);
               SkijaRenderer.hollowCircle(centre[0], centre[1], this.circleRadius(view), 1.5F, this.circleColour.argb());
            }

            for (BlockPos pos : this.clickedBlocks.keySet()) {
               VoxelShape shape = level.getBlockState(pos).getShape(level, pos).singleEncompassing();
               AABB box = shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
               WorldRender.box(view, box.inflate(0.01), -2135752705, 2.0F, 0.5F);
            }

            LocalPlayer self = Minecraft.getInstance().player;
            if (self != null) {
               Vec3 eye = sentEye(self);
               double reach = self.entityInteractionRange();

               for (EndCrystal crystal : this.crystalBoxes) {
                  if (!crystal.isRemoved()) {
                     AABB box = crystal.getBoundingBox().inflate(crystal.getPickRadius());
                     boolean inReach = RotationUtils.closestPoint(box, eye).distanceTo(eye) <= reach;
                     WorldRender.boxKeepFill(view, box, -2135752705, 2.0F, inReach ? 0.35F : 0.0F);
                  }
               }
            }
         }
      }
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      this.dropAim();
      this.crystalBoxes.clear();
      this.clickedBlocks.clear();
      this.recent.clear();
      this.lastClicked.clear();
      this.lookTarget = null;
      this.firedOn = null;
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         this.verdict(LEGACY.matcher(event.getMessage()).replaceAll(""));
      }
   }

   public boolean verdict(String plain) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return false;
      } else {
         long now = System.currentTimeMillis();
         this.recent.removeIf(entryx -> now - entryx.at() > 600L);

         for (String line : SPENT_LINES) {
            if (plain.startsWith(line)) {
               boolean wantsChest = line.contains("chest");
               boolean wantsLever = line.contains("lever");
               int finishedAt = -1;
               int freshAt = -1;
               BlockPos fresh = null;
               boolean ambiguous = false;

               for (int i = 0; i < this.recent.size(); i++) {
                  Recent entry = (Recent)this.recent.get(i);
                  BlockPos pos = entry.pos();
                  net.minecraft.world.level.block.Block block = minecraft.level.getBlockState(pos).getBlock();
                  boolean chest = block instanceof ChestBlock || block instanceof TrappedChestBlock;
                  boolean lever = block instanceof LeverBlock;
                  if ((!wantsChest || chest) && (!wantsLever || lever)) {
                     if (SecretSignals.isSpent(pos)) {
                        if (finishedAt < 0) {
                           finishedAt = i;
                        }
                     } else if (SecretSignals.answeredAt(pos) < entry.at()) {
                        if (fresh == null) {
                           fresh = pos;
                           freshAt = i;
                        } else if (!fresh.equals(pos)) {
                           ambiguous = true;
                        }
                     }
                  }
               }

               if (finishedAt >= 0) {
                  this.recent.remove(finishedAt);
                  return true;
               }

               if (fresh != null && !ambiguous) {
                  SecretSignals.spend(fresh);
                  SecretSignals.retract(fresh);
                  SecretSignals.gone(fresh);
                  Debug.log("secretaura", "done with " + fresh.toShortString() + " — " + plain);
                  this.recent.remove(freshAt);
                  return true;
               }

               Debug.log("secretaura", (fresh == null ? "no click" : "two clicks") + " to pin \"" + plain + "\" on; left for the next round");
               return false;
            }
         }

         return false;
      }
   }

   @Override
   protected void onEnable() {
      this.lastClicked.clear();
      this.lastDueNanos = 0L;
      this.lookTarget = null;
      this.firedOn = null;
   }

   @Override
   protected void onDisable() {
      this.dropAim();
      this.crystalBoxes.clear();
      this.clickedBlocks.clear();
      this.recent.clear();
      this.lastClicked.clear();
      this.lastDueNanos = 0L;
      this.lookTarget = null;
      this.firedOn = null;
   }
}
