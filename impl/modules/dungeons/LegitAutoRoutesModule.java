package com.notmeower.client.impl.modules.dungeons;

import com.mojang.blaze3d.platform.Window;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.autoroute.legit.LegitReplay;
import com.notmeower.client.autoroute.legit.LegitReplay$Button;
import com.notmeower.client.autoroute.legit.LegitRing;
import com.notmeower.client.autoroute.legit.LegitRoute;
import com.notmeower.client.autoroute.legit.LegitRunner;
import com.notmeower.client.autoroute.legit.LegitSyncLog;
import com.notmeower.client.autoroute.legit.LegitReplay.ClickHere;
import com.notmeower.client.autoroute.legit.LegitReplay.Clicks;
import com.notmeower.client.autoroute.legit.LegitReplay.Spot;
import com.notmeower.client.autoroute.legit.LegitRing.Frame;
import com.notmeower.client.autoroute.legit.LegitRing.Item;
import com.notmeower.client.autoroute.legit.LegitRing.Kind;
import com.notmeower.client.autoroute.legit.LegitRing.Wait;
import com.notmeower.client.autoroute.legit.LegitRoute.Placed;
import com.notmeower.client.autoroute.legit.LegitRunner.Tuning;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.LegitPointOverlay;
import com.notmeower.client.gui.LegitPointOverlay$Choice;
import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.gui.ashfall.GuiLayout;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.SecretSignals;
import com.notmeower.client.impl.dungeon.practice.PracticeHooks;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.BlockBreakEvent;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule.1;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule.2;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule.3;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule.Aimed;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule.Bar;
import com.notmeower.client.impl.modules.movement.EtherwarpModule;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.utils.Freecam;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.impl.utils.WatchCamera;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class LegitAutoRoutesModule extends Module {
   public static LegitAutoRoutesModule I;
   private final NumberSetting aimSpeed = this.register(
      new NumberSetting("Aim Speed", 100.0, 0.0, 100.0, 1.0)
         .describe("How fast your view turns onto each block. 100 is a few ticks. Rings can set their own with s0 to s100.")
   );
   private final NumberSetting humanization = this.register(
      new NumberSetting("Humanization", 35.0, 0.0, 100.0, 1.0)
         .describe(
            "How much each look varies: going slightly past and back, not aiming at the exact middle, and uneven pauses. Rings can set their own with h0 to h100."
         )
   );
   private final NumberSetting reaction = this.register(
      new NumberSetting("Reaction Time", 180.0, 0.0, 600.0, 10.0, "ms").describe("How long it waits after you reach a ring before doing anything.")
   );
   private final BooleanSetting sprint = this.register(new BooleanSetting("Sprint", true).describe("Sprints on walk rings."));
   private final KeybindSetting retryKey = this.register(
      new KeybindSetting("Retry Ring", KeybindSetting.mouseCode(0))
         .describe("Runs the ring you're standing on again. On left click by default; on a ring, that click does nothing else.")
   );
   private final KeybindSetting recordKey = this.register(
      new KeybindSetting("Record Ring", 70)
         .describe(
            "Press to choose what a point waits for and start recording from it, press again to save it. Press again where it ended to record the next part."
         )
   );
   private final BooleanSetting watchCamera = this.register(
      new BooleanSetting("Watch Camera", true)
         .describe(
            "While the route plays, the camera stays put behind you and the mouse moves it around, so you watch yourself do the route. Back to normal when it stops."
         )
   );
   final ModeSetting routeLines = this.register(
      new ModeSetting("Route Lines", "Direct", "Movement", "Direct")
         .describe("Movement draws the line along the way you actually went when you recorded. Direct draws a straight line from ring to ring.")
   );
   final BooleanSetting showRings = this.register(
      new BooleanSetting("Show Rings", true).describe("Draws the rings, and the secrets and blocks to break near the next one.")
   );
   final ModeSetting shape = this.register(
      new ModeSetting("Ring shape", "Square", "Circle", "Square", "Hitbox", "BBG", "Ak47", "CGA")
         .describe("How rings are drawn. BBG, Ak47 and CGA match those clients, Hitbox shows the area that sets a ring off.")
   );
   final RgbSetting ringColor = this.register(new RgbSetting("Ring color", -15797).describe("The colour of a ring that is still to come."));
   final RgbSetting firedColor = this.register(
      new RgbSetting("Fired color", 2013250123).describe("The colour of the next ring, and, fainter, of the rings already done.")
   );
   final RgbSetting startColor = this.register(new RgbSetting("Start color", -15590).describe("The colour of a start ring."));
   final BooleanSetting depth = this.register(new BooleanSetting("Depth", false).describe("Lets blocks hide rings that are behind them."));
   private final HeaderSetting recordSection = this.register(new HeaderSetting("Recording", true));
   private final BooleanSetting slowRecording = this.register(
      new BooleanSetting("Slow Recording", true)
         .describe(
            "Slows the whole game down while you record a point, so the movement is easier to get right. The point still plays back at normal speed. Singleplayer only."
         )
   );
   private final NumberSetting recordSpeed = this.register(
      new NumberSetting("Recording Speed", 0.45, 0.45, 1.0, 0.05, "x")
         .describe("How fast the game runs while you record with Slow Recording on. 0.45x is a little under half speed.")
   );
   private final BooleanSetting secretHelper = this.register(
      new BooleanSetting("Secret Setup Helper", true)
         .describe(
            "While you record, puts a secret stop on the route for each secret you take: items, chests, levers, wither essence and bats. The route waits there for that secret when it plays."
         )
   );
   private final BooleanSetting syncLog = this.register(
      new BooleanSetting("Sync Log", false)
         .devOnly()
         .describe(
            "Saves a file for every point you record and every route that plays, with where you were each moment next to where the recording was. For finding where a route goes off course. Saved in config/ashfall/diagnostics/legit-sync."
         )
   );
   private final LegitSyncLog sync = new LegitSyncLog();
   private final HeaderSetting replaySection = this.register(new HeaderSetting("Replay", true));
   private final KeybindSetting replayKey = this.register(
      new KeybindSetting("Replay Mode", 89)
         .describe(
            "Press to watch back what you did in the last ten minutes, press again to go back to playing. Blocks you broke, walls you blew up and secrets you took come back as you go back. Singleplayer only."
         )
   );
   private final KeybindSetting rewindKey = this.register(
      new KeybindSetting("Rewind", 331).describe("Hold in replay mode to go back in time, tap to jump back to the last click.")
   );
   private final KeybindSetting forwardKey = this.register(
      new KeybindSetting("Forward", 332).describe("Hold in replay mode to go forward in time, tap to jump to the next click.")
   );
   private final KeybindSetting secretKey = this.register(
      new KeybindSetting("Secret Wait", 70)
         .describe(
            "In replay mode, adds a stop at that moment of the route that waits until you have the secrets you pick. On a click, the route repeats that click until it has them."
         )
   );
   private final KeybindSetting continueKey = this.register(
      new KeybindSetting("Play / Pause", 32)
         .describe(
            "In replay mode, plays the replay from where it is at the replay speed. Press again, or Rewind or Forward, to stop. Hold crouch and press it to cut the route here: everything after this moment in the room is taken out."
         )
   );
   private final KeybindSetting carryOnKey = this.register(
      new KeybindSetting("Continue Recording", 82)
         .describe(
            "In replay mode, cuts the route at this moment and carries on recording from here, as if you had stopped recording right here. Press the record key to save it."
         )
   );
   private final NumberSetting replaySpeed = this.register(
      new NumberSetting("Replay Speed", 1.0, 0.1, 4.0, 0.05, "x")
         .describe("How fast replay mode plays while you hold Rewind or Forward. 1x is the speed it happened at, 0.1x a tenth of it.")
   );
   static final float RING_STROKE = 5.0F;
   static final float RING_FILL = 0.18F;
   static final double RING_LIFT = 0.08;
   static final float LEGACY_STROKE = 2.0F;
   static final float BOX_STROKE = 2.0F;
   static final int BLOCK_COLOUR = -38326;
   static final int SECRET_COLOUR = -10166;
   final LegitRoute route = new LegitRoute();
   final LegitRunner runner = new LegitRunner();
   final LegitReplay replay = new LegitReplay();
   private boolean replayHeld;
   private final WatchCamera watch = new WatchCamera();
   private boolean secretHeld;
   private boolean continueHeld;
   private boolean carryOnHeld;
   private LegitRing carryHead;
   private boolean[] carryHeld = new boolean[0];
   private double carryMouseX;
   private double carryMouseY;
   private List<LegitRing> beforeCut;
   private int cutVersion = -1;
   private LegitRing cutFrom;
   private LegitRing cutTo;
   private int cutTapeEnd = -1;
   private int carriedFrames;
   private final boolean[] moveHeld = new boolean[6];
   private boolean restarting;
   private LegitAutoRoutesModule.Playback playback = LegitAutoRoutesModule.Playback.NONE;
   private int playbackFrom;
   private int playbackWait;
   int tapeVersion = -1;
   String tapeRoom;
   private int recordSettle;
   private static final int SETTLE_TICKS = 40;
   private volatile float slowedFrom = Float.NaN;
   private boolean loaded;
   private List<Placed> placed = List.of();
   Room placedRoom;
   private int placedVersion = -1;
   LegitRing marking;
   private Room markingRoom;
   private int secretsWanted;
   private boolean retryHeld;
   private boolean recordHeld;
   private boolean recording;
   private Vec3 lastEnd;
   private String lastEndRoom;
   private LegitRing lastPoint;
   private int chainLength;
   private static final double JOIN_REACH = 1.5;
   private LegitRing recordPoint;
   private int recordPoints;
   private int recordKeptTotal;
   private Room recordRoom;
   private final List<Frame> recorded = new ArrayList();
   private final List<Vec3> recordedPath = new ArrayList();
   private final List<Wait> helperWaits = new ArrayList();
   private long helperPickupsFrom;
   private int helperPickups;
   private int helperTotal;
   private boolean recordedUse;
   private boolean recordedAttack;
   private float recordYaw;
   private float recordPitch;
   private Item recordItem;
   private int recordKeys;
   private int recordSkipped;
   private final int[] recordWhy = new int[6];
   private static final int MAX_FRAMES = 1200;
   boolean editing;
   private String editKey;
   Room editRoom;
   private final Set<BlockPos> recordGone = new HashSet();
   private int answerClick = -1;
   private long answerClickAt;
   private int previousKeptKeys;
   private static final long ANSWER_WINDOW_MS = 2000L;
   private static final double RECORD_BREAK_NEAR = 8.0;
   private static final int LEFT_COLOUR = -38326;
   private static final int RIGHT_COLOUR = -11884289;
   private static final int WAIT_COLOUR = -10166;
   private static final int WARP_COLOUR = -4953345;
   private final LegitRouteDrawing drawing = new LegitRouteDrawing(this);

   public LegitAutoRoutesModule() {
      super("Legit Auto Routes", "Plays a dungeon route with your own view and keys", Category.DUNGEONS, -1);
      I = this;
      this.slowRecording.revealedBy(this.recordSection);
      this.secretHelper.revealedBy(this.recordSection);
      this.recordSpeed.revealedBy(this.recordSection);
      this.syncLog.revealedBy(this.recordSection);
      this.replayKey.revealedBy(this.replaySection);
      this.rewindKey.revealedBy(this.replaySection);
      this.forwardKey.revealedBy(this.replaySection);
      this.secretKey.revealedBy(this.replaySection);
      this.continueKey.revealedBy(this.replaySection);
      this.carryOnKey.revealedBy(this.replaySection);
      this.replaySpeed.revealedBy(this.replaySection);
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         if (this.runner.running()) {
            this.runner.blockChanged(event.pos(), event.oldState(), event.newState(), minecraft.player.position());
         }

         if (this.recording && event.newState().isAir() && Vec3.atCenterOf(event.pos()).distanceTo(minecraft.player.position()) <= 8.0) {
            this.recordGone.add(event.pos().immutable());
         }
      }
   }

   public LegitRunner runner() {
      return this.runner;
   }

   public LegitRoute route() {
      this.loadOnce();
      return this.route;
   }

   @Override
   protected void onEnable() {
      this.loadOnce();
   }

   @Override
   protected void onDisable() {
      this.stopWatching();
      this.runner.stop();
      if (this.recording) {
         this.finishRecording();
      }

      this.playback = LegitAutoRoutesModule.Playback.NONE;
      this.replay.exit(Minecraft.getInstance());
      this.replay.clear();
      this.sync.close();
   }

   private void loadOnce() {
      if (!this.loaded) {
         this.loaded = true;
         this.route.load();
      }
   }

   private boolean authoring() {
      return this.marking != null || this.editing || this.recording || this.replay.active();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         if (this.marking != null && this.secretsWanted > 0 && !this.onMarkingRing(self)) {
            int pickups = this.secretsWanted;
            LegitRing with = this.marking.withPickups(pickups);
            this.route.replace(this.marking, with);
            this.marking = null;
            Chat.send(
               "Ring saved: "
                  + with.secrets().size()
                  + (with.secrets().size() == 1 ? " secret" : " secrets")
                  + " to click and "
                  + pickups
                  + (pickups == 1 ? " item pickup." : " item pickups.")
            );
         }

         this.pollReplayKey(minecraft, self);
         this.pollSecretKey(minecraft);
         this.pollTakeover(minecraft);
         this.pollContinueKey(minecraft);
         this.tickCarryOn(minecraft);
         if (this.playback != LegitAutoRoutesModule.Playback.NONE) {
            this.tickPlayback(minecraft, self);
         }

         this.pollRecordKey(minecraft);
         this.tickWatch(self);
         if (this.authoring()) {
            if (this.runner.running()) {
               this.runner.stop();
            }
         } else {
            this.pollRetry(minecraft, self);
            SecretAuraModule aura = ModuleManager.byId("Secret Aura") instanceof SecretAuraModule module && module.isEnabled() ? module : null;
            this.runner
               .tick(
                  minecraft,
                  self,
                  this.placed(),
                  this.route.breakableIn(this.placedRoom),
                  new Tuning((int)this.aimSpeed.get(), (int)this.humanization.get(), (int)this.reaction.get(), this.sprint.get()),
                  aura
               );
         }
      }
   }

   private void pollReplayKey(Minecraft minecraft, LocalPlayer self) {
      boolean pressed = this.replayKey.isBound() && this.replayKey.isDown(minecraft);
      boolean fresh = pressed && !this.replayHeld;
      this.replayHeld = pressed;
      if (this.replay.active() && minecraft.screen instanceof PauseScreen) {
         this.replay.exit(minecraft);
      } else if (fresh && minecraft.screen == null && !LegitPointOverlay.isOpen()) {
         this.replayPress();
      }
   }

   public LegitReplay replayTape() {
      return this.replay;
   }

   private void pollContinueKey(Minecraft minecraft) {
      boolean pressed = this.continueKey.isBound() && this.continueKey.isDown(minecraft);
      boolean fresh = pressed && !this.continueHeld;
      this.continueHeld = pressed;
      boolean carry = this.carryOnKey.isBound() && this.carryOnKey.isDown(minecraft);
      boolean carryFresh = carry && !this.carryOnHeld;
      this.carryOnHeld = carry;
      if (this.replay.active() && minecraft.screen == null && !LegitPointOverlay.isOpen() && this.carryHead == null) {
         if (carryFresh) {
            this.carryOnPress();
         } else if (fresh) {
            if (KeyState.physicallyDown(minecraft, minecraft.options.keyShift)) {
               this.cutPress();
            } else {
               this.continuePress();
            }
         }
      }
   }

   public void continuePress() {
      this.replay.togglePlay();
   }

   public void cutPress() {
      LegitRing head = this.cutRoute();
      if (head != null) {
         Chat.send(
            "Cut here: the route "
               + (head.room() == null ? "" : "in " + head.room() + " ")
               + "now ends at this moment. .lar undo puts it back, "
               + this.carryOnKey.display()
               + " records on from here."
         );
      }
   }

   private LegitRing cutRoute() {
      if (!this.replay.active()) {
         return null;
      } else {
         Spot spot = this.replay.spotNow();
         LegitRing ring = spot.ring();
         LegitRing anchor = this.indexOf(ring) >= 0 ? ring : this.replay.lastRingNow();
         int at = this.indexOf(anchor);
         if (at >= 0 && anchor == ring && ring.kind() == Kind.RECORD && spot.frame() == 0) {
            at = this.previousInRoom(at);
            anchor = at < 0 ? null : (LegitRing)this.route.rings().get(at);
         }

         if (at < 0) {
            Chat.send("This moment isn't part of the route, so there's nothing to cut.");
            return null;
         } else {
            List<LegitRing> before = List.copyOf(this.route.rings());
            int tapeEnd = this.replay.endMark();
            if (!this.replay.cutHere()) {
               Chat.send("Go a little past the start first: there's nothing before here to keep.");
               return null;
            } else {
               List<LegitRing> later = new ArrayList();
               List<LegitRing> rings = this.route.rings();

               for (int i = at + 1; i < rings.size(); i++) {
                  if (Objects.equals(((LegitRing)rings.get(i)).room(), anchor.room())) {
                     later.add((LegitRing)rings.get(i));
                  }
               }

               LegitRing head = anchor;
               this.cutFrom = null;
               this.cutTo = null;
               if (anchor == ring && ring.kind() == Kind.RECORD && spot.frame() > 0) {
                  head = ring.cutAt(spot.frame());
                  this.route.replace(ring, head);
                  this.replay.remap(ring, 0, head, null);
                  this.cutFrom = ring;
                  this.cutTo = head;
               }

               this.route.removeAll(later);
               this.beforeCut = before;
               this.cutTapeEnd = tapeEnd;
               this.cutVersion = this.route.version();
               this.keepTapeCurrent();
               LocalPlayer self = Minecraft.getInstance().player;
               if (head.kind() == Kind.RECORD && self != null) {
                  this.lastPoint = head;
                  this.lastEnd = self.position();
                  this.lastEndRoom = LegitRoute.keyOf(located(DungeonScanner.current()));
                  this.chainLength = this.chainPosition(head);
               }

               Logger.info("legit routes: cut ring=" + at + " frame=" + spot.frame() + " removed=" + later.size());
               return head;
            }
         }
      }
   }

   private int previousInRoom(int at) {
      List<LegitRing> rings = this.route.rings();

      for (int i = at - 1; i >= 0; i--) {
         if (Objects.equals(((LegitRing)rings.get(i)).room(), ((LegitRing)rings.get(at)).room())) {
            return i;
         }
      }

      return -1;
   }

   private int indexOf(LegitRing ring) {
      List<LegitRing> rings = this.route.rings();

      for (int i = 0; ring != null && i < rings.size(); i++) {
         if (rings.get(i) == ring) {
            return i;
         }
      }

      return -1;
   }

   private int chainPosition(LegitRing ring) {
      int at = this.indexOf(ring);
      int position = 1;

      for (int i = at; i > 0 && ((LegitRing)this.route.rings().get(i)).chained(); i--) {
         LegitRing back = (LegitRing)this.route.rings().get(i - 1);
         if (back.kind() == Kind.RECORD && Objects.equals(back.room(), ring.room())) {
            position++;
         }
      }

      return position;
   }

   public void carryOnPress() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (this.replay.active() && self != null && this.isEnabled()) {
         LegitRing head = this.cutRoute();
         if (head != null) {
            this.carryHead = head;
            this.replay.pin(true);
            this.carryHeld = movementKeysDown(minecraft);
            this.carryMouseX = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
            this.carryMouseY = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
            Chat.send("Cut here. Recording carries on from this moment as soon as you move, turn or click.");
         }
      }
   }

   private void tickCarryOn(Minecraft minecraft) {
      if (this.carryHead != null) {
         if (!this.replay.active()) {
            this.carryHead = null;
            this.replay.pin(false);
            Chat.send("Left replay mode, so nothing was recorded after the cut. .lar undo puts back what it cut.");
         } else {
            boolean[] down = movementKeysDown(minecraft);
            boolean pressed = false;

            for (int i = 0; i < down.length; i++) {
               pressed |= down[i] && !this.carryHeld[i];
            }

            this.carryHeld = down;
            double mx = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
            double my = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
            boolean turned = Math.abs(mx - this.carryMouseX) >= 1.0 || Math.abs(my - this.carryMouseY) >= 1.0;
            if (pressed || turned) {
               this.carryOnNow();
            }
         }
      }
   }

   private static boolean[] movementKeysDown(Minecraft minecraft) {
      Options options = minecraft.options;
      KeyMapping[] keys = new KeyMapping[]{
         options.keyUp,
         options.keyDown,
         options.keyLeft,
         options.keyRight,
         options.keyJump,
         options.keyShift,
         options.keySprint,
         options.keyAttack,
         options.keyUse
      };
      boolean[] down = new boolean[keys.length];

      for (int i = 0; i < keys.length; i++) {
         down[i] = KeyState.physicallyDown(minecraft, keys[i]);
      }

      return down;
   }

   public void carryOnNow() {
      Minecraft minecraft = Minecraft.getInstance();
      LegitRing head = this.carryHead;
      this.carryHead = null;
      this.replay.pin(false);
      if (head != null && this.replay.active() && minecraft.player != null) {
         this.beforeCut = null;
         this.replay.exit(minecraft);
         this.beginRecording(false);
         if (head.kind() == Kind.RECORD && head.path().size() == head.frames().size()) {
            this.carryOn(head);
            Chat.send("Recording on from here, onto point " + this.chainLength + ". " + this.saveHint());
         } else {
            boolean joins = head.kind() == Kind.RECORD;
            this.chainLength = joins ? this.chainLength + 1 : 1;
            this.startPoint(0, 0, 0, -1, -1, false, 0.5, joins);
            Chat.send("Recording a new point from here. " + this.saveHint());
         }
      }
   }

   private String saveHint() {
      return this.recordKey.isBound() ? "Press " + this.recordKey.display() + " to save it." : "Use .lar done to save it.";
   }

   private void carryOn(LegitRing ring) {
      LocalPlayer self = Minecraft.getInstance().player;
      this.recordRoom = located(DungeonScanner.current());
      this.recordPoint = ring;
      this.recordPoints = 1;
      this.recorded.clear();
      this.recorded.addAll(ring.frames());
      this.recordedPath.clear();
      this.recordedPath.addAll(ring.path());
      this.carriedFrames = this.recorded.size();
      int lastKeys = this.recorded.isEmpty() ? 0 : ((Frame)this.recorded.getLast()).keys();
      this.answerClick = -1;
      this.previousKeptKeys = lastKeys;
      this.helperWaits.clear();
      this.helperPickupsFrom = System.currentTimeMillis();
      this.helperPickups = 0;
      this.recordedUse = false;
      this.recordedAttack = false;
      this.recordYaw = self.getYRot();
      this.recordPitch = self.getXRot();
      this.recordItem = LegitRunner.itemOf(self);
      this.recordKeys = lastKeys;
   }

   private void tickWatch(LocalPlayer self) {
      this.watch.tick(self, this.watchCamera.get(), this.runner.running() && !this.recording, this.replay.active());
   }

   private void stopWatching() {
      this.watch.stop();
   }

   public static boolean warping() {
      LegitAutoRoutesModule module = I;
      return module != null && module.isEnabled() && module.runner.warping();
   }

   public static boolean holdsMouse() {
      LegitAutoRoutesModule module = I;
      return module != null && module.isEnabled() && module.runner.running() && !module.replay.active();
   }

   public static void keybindsWithChat(Minecraft minecraft) {
      LegitAutoRoutesModule module = I;
      if (module != null && module.isEnabled() && minecraft.player != null && !module.authoring()) {
         if (module.runner.running()) {
            ((AccessorMinecraft)minecraft).ashfall$setMissTime(0);
         }

         module.runner.keybinds(minecraft, minecraft.player);
         if (module.runner.holdsAttack()) {
            ((AccessorMinecraft)minecraft).ashfall$continueAttack(true);
         }
      }
   }

   private void pollSecretKey(Minecraft minecraft) {
      boolean pressed = this.secretKey.isBound() && this.secretKey.isDown(minecraft);
      boolean fresh = pressed && !this.secretHeld;
      this.secretHeld = pressed;
      if (fresh && this.replay.active() && minecraft.screen == null && !LegitPointOverlay.isOpen()) {
         this.secretPress();
      }
   }

   public void secretPress() {
      if (this.replay.active()) {
         ClickHere click = this.replay.clickNow();
         String button = click == null ? null : buttonWords(click.button());
         LegitPointOverlay.openWith(
            click == null ? "Secret wait" : "Repeat " + button,
            click == null ? "What the route waits for here" : "Clicks again until the route has these",
            "Add",
            true,
            new 1(this, click)
         );
      }
   }

   public void addSecretWait(int clicks, int bats, int pickups, double size) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && this.replay.active()) {
         if (clicks + bats + pickups == 0) {
            Chat.send("Pick at least one secret to wait for.");
         } else {
            Spot spot = this.replay.spotNow();
            LegitRing ring = spot.ring();
            if (ring != null && ring.kind() == Kind.RECORD && spot.frame() >= 0) {
               this.waitAt(ring, Math.min(spot.frame(), ring.frames().size()), clicks, bats, pickups, size, self);
            } else {
               LegitRing after = this.replay.lastRingNow();
               if (after == null) {
                  Chat.send("Go to a moment where the route is running to add a wait.");
                  return;
               }

               Room room = located(DungeonScanner.current());
               LegitRing waits = new LegitRing(
                  room == null ? null : room.data().name(),
                  LegitRing.blockOf(room, self.position()),
                  Kind.RECORD,
                  null,
                  List.of(),
                  List.of(),
                  -1,
                  -1,
                  false,
                  size,
                  pickups,
                  false,
                  Float.NaN,
                  Float.NaN,
                  List.of(),
                  clicks,
                  bats,
                  false,
                  true,
                  1.0F,
                  LegitRing.offsetOf(room, self.position())
               );
               this.route.insertAfter(after, waits);
               this.replay.markWait(clicks, bats, pickups);
            }

            this.keepTapeCurrent();
            Chat.send("Added a wait here for " + waitWords(clicks, bats, pickups) + ".");
         }
      }
   }

   public void addClickWait(ClickHere click, int clicks, int bats, int pickups, double size) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null && this.replay.active()) {
         if (clicks + bats + pickups == 0) {
            Chat.send("Pick at least one secret to wait for.");
         } else {
            LegitRing ring = click.spot().ring();
            int at = click.spot().frame();
            if (ring != null && ring.kind() == Kind.RECORD && at >= 0 && at < ring.frames().size() && (((Frame)ring.frames().get(at)).keys() & 384) != 0) {
               this.waitAt(ring, at, clicks, bats, pickups, size, self);
               this.keepTapeCurrent();
               Chat.send("Added: the route repeats this " + buttonWords(click.button()) + " until it has " + waitWords(clicks, bats, pickups) + ".");
            } else {
               this.addSecretWait(clicks, bats, pickups, size);
            }
         }
      }
   }

   private void waitAt(LegitRing ring, int at, int clicks, int bats, int pickups, double size, LocalPlayer self) {
      Room room = ring.room() == null ? null : located(DungeonScanner.current());
      LegitRing with = ring.withWait(
         new Wait(at, clicks, bats, pickups, LegitRing.blockOf(room, self.position()), LegitRing.offsetOf(room, self.position()), size)
      );
      this.route.replace(ring, with);
      this.replay.remap(ring, 0, with, null);
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static String buttonWords(LegitReplay$Button button) {
      return switch (3.$SwitchMap$com$notmeower$client$autoroute$legit$LegitReplay$Button[button.ordinal()]) {
         case 1 -> "left click";
         case 2 -> "Secret";
         case 3 -> "etherwarp";
         case 4 -> "Superboom";
         case 5 -> "Bat";
         case 6 -> "Dungeonbreaker";
         default -> throw new MatchException(null, null);
      };
   }

   private static String waitWords(int clicks, int bats, int pickups) {
      List<String> what = new ArrayList();
      if (clicks > 0) {
         what.add(clicks + (clicks == 1 ? " secret click" : " secret clicks"));
      }

      if (bats > 0) {
         what.add(bats + (bats == 1 ? " bat" : " bats"));
      }

      if (pickups > 0) {
         what.add(pickups + (pickups == 1 ? " item pickup" : " item pickups"));
      }

      return String.join(", ", what);
   }

   private void pollTakeover(Minecraft minecraft) {
      Options options = minecraft.options;
      KeyMapping[] keys = new KeyMapping[]{options.keyUp, options.keyDown, options.keyLeft, options.keyRight, options.keyJump, options.keyShift};
      boolean pressed = false;

      for (int i = 0; i < keys.length; i++) {
         boolean down = KeyState.physicallyDown(minecraft, keys[i]);
         pressed |= down && !this.moveHeld[i];
         this.moveHeld[i] = down;
      }

      if (pressed && minecraft.screen == null && !this.replay.active() && !this.recording) {
         if (this.playback != LegitAutoRoutesModule.Playback.RUNNING && this.playback != LegitAutoRoutesModule.Playback.SETTLING) {
            if (this.runner.running()) {
               this.runner.interrupt();
               Chat.send("Route stopped.");
            }
         } else {
            this.endPlayback(minecraft, minecraft.player, null);
         }
      }
   }

   public static void renderReplayBar(float width, float height) {
      LegitAutoRoutesModule module = I;
      if (module != null && module.replay.active() && Minecraft.getInstance().level != null) {
         module.drawBar(width, height);
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static int colourOf(LegitReplay$Button button) {
      return switch (3.$SwitchMap$com$notmeower$client$autoroute$legit$LegitReplay$Button[button.ordinal()]) {
         case 1 -> -38326;
         case 2 -> -11884289;
         case 3 -> -4953345;
         case 4 -> -26052;
         case 5 -> -10825094;
         case 6 -> -2575254;
         default -> throw new MatchException(null, null);
      };
   }

   private void drawBar(float width, float height) {
      SkijaRenderer.keepLive("legit replay bar");
      AshTheme theme = barTheme();
      GuiLayout layout = barLayout(width, height);
      float text = layout.labelSize * 1.3F;
      float barW = Math.min(width * 0.7F, layout.px(720.0F));
      float barH = layout.px(9.0F);
      float x = Math.round((width - barW) * 0.5F);
      float pad = layout.px(8.0F);
      Window window = Minecraft.getInstance().getWindow();
      float guiPixel = width / Math.max(1, window.getGuiScaledWidth());
      float y = Math.round(height - 110.0F * guiPixel - pad - barH);
      float labelH = text * 1.6F;
      float panelY = y - labelH * 2.0F - pad;
      float panelH = labelH * 2.0F + barH + pad * 2.0F;
      GuiPaint.round(x - pad, panelY, barW + pad * 2.0F, panelH, layout.px(6.0F), theme.glass());
      int length = Math.max(1, this.replay.length());
      double now = this.replay.time();
      float cursor = x + (float)(barW * Math.min(1.0, now / length));
      GuiPaint.round(x, y, barW, barH, barH * 0.5F, theme.hairline());
      GuiPaint.round(x, y, Math.max(barH, cursor - x), barH, barH * 0.5F, theme.accent(0.85F));
      Bar bar = new Bar(layout, x, y, barW, barH, text, labelH, length, now);
      Clicks next = this.drawClickMarks(bar);
      this.drawWaitMarks(bar);
      GuiPaint.rect(cursor - 1.0F, y - layout.px(5.0F), 2.0F, barH + layout.px(10.0F), theme.textBright());
      this.drawBarText(bar, theme, panelY + pad * 0.5F, next);
   }

   private static AshTheme barTheme() {
      ClickGuiModule gui = ClickGuiModule.I;
      return gui == null ? AshTheme.ASH : AshTheme.byLabel(gui.theme.get());
   }

   private static GuiLayout barLayout(float width, float height) {
      ClickGuiModule gui = ClickGuiModule.I;
      return GuiLayout.of(width, height, gui == null ? 100.0 : gui.scale.get());
   }

   private void drawWaitMarks(Bar bar) {
      GuiLayout layout = bar.layout();

      for (com.notmeower.client.autoroute.legit.LegitReplay.Wait wait : this.replay.waits()) {
         float mx = bar.x() + bar.w() * wait.tick() / bar.length();
         GuiPaint.rect(mx - 1.0F, bar.y() - layout.px(5.0F), 3.0F, bar.h() + layout.px(10.0F), -10166);
      }
   }

   private Clicks drawClickMarks(Bar bar) {
      GuiLayout layout = bar.layout();
      float lastLabelEnd = -Float.MAX_VALUE;
      Clicks next = null;

      for (Clicks run : this.replay.runs()) {
         float mx = bar.x() + bar.w() * run.from() / bar.length();
         int colour = colourOf(run.button());
         GuiPaint.rect(
            mx - 1.0F, bar.y() - layout.px(3.0F), Math.max(2.0F, bar.w() * (run.to() - run.from()) / bar.length()), bar.h() + layout.px(6.0F), colour
         );
         String label = runLabel(run);
         float labelW = GuiPaint.width(label, bar.text());
         if (mx - labelW * 0.5F > lastLabelEnd + layout.px(4.0F)) {
            GuiPaint.text(label, mx - labelW * 0.5F, bar.y() - bar.labelH(), bar.text(), colour);
            lastLabelEnd = mx + labelW * 0.5F;
         }

         if (next == null && run.from() >= bar.now()) {
            next = run;
         }
      }

      return next;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static String runLabel(Clicks run) {
      return switch (3.$SwitchMap$com$notmeower$client$autoroute$legit$LegitReplay$Button[run.button().ordinal()]) {
         case 1 -> "L";
         case 2 -> "Secret";
         case 3 -> "E";
         case 4 -> "Superboom";
         case 5 -> "Bat";
         case 6 -> "Dungeonbreaker";
         default -> throw new MatchException(null, null);
      } + (run.count() > 1 ? " x" + run.count() : "");
   }

   private void drawBarText(Bar bar, AshTheme theme, float lineY, Clicks next) {
      double now = bar.now();
      String time = String.format(Locale.ROOT, "%.1f / %.1f s", now / 20.0, bar.length() / 20.0) + (this.replay.autoPlaying() ? "  ·  playing" : "");
      GuiPaint.text(time, bar.x(), lineY, bar.text(), theme.textMuted());
      String coming = next == null
         ? "No more clicks"
         : "Next: "
            + buttonWords(next.button())
            + (next.count() > 1 ? " x" + next.count() : "")
            + String.format(Locale.ROOT, " in %.1f s", (next.from() - now) / 20.0);
      GuiPaint.textRight(coming, bar.x() + bar.w(), lineY, bar.text(), next == null ? theme.textMuted() : colourOf(next.button()));
   }

   public boolean replaying() {
      return this.replay.active();
   }

   public void replayPress() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (this.isEnabled() && self != null && !this.restarting) {
         if (this.recordSettle > 0) {
            this.markRecordingEnd();
         }

         if (this.replay.active()) {
            this.replay.exit(minecraft);
            Chat.send("Left replay mode where it was.");
         } else if (this.playback != LegitAutoRoutesModule.Playback.NONE) {
            this.endPlayback(minecraft, self, null);
         } else if (LegitReplay.server(minecraft) == null) {
            Chat.send("Replay mode only works in singleplayer.");
         } else if (this.recording) {
            Chat.send("Save the recording first, then open replay mode.");
         } else if (Freecam.active()) {
            Chat.send("Turn Freecam off first.");
         } else {
            String here = LegitRoute.keyOf(located(DungeonScanner.current()));
            if (this.replay.hasRecording() && this.tapeVersion == this.route.version() && here.equals(this.tapeRoom)) {
               this.openReplay(minecraft, self);
            } else {
               this.startPlayback();
            }
         }
      }
   }

   private void openReplay(Minecraft minecraft, LocalPlayer self) {
      if (!this.replay.enter(minecraft, self, () -> this.rewindKey.isDown(minecraft), () -> this.forwardKey.isDown(minecraft), this.replaySpeed::get)) {
         Chat.send("Nothing to replay yet.");
      } else {
         this.runner.stop();
         this.marking = null;
         Chat.send(
            "Replay mode: hold "
               + this.rewindKey.display()
               + " to go back and "
               + this.forwardKey.display()
               + " to go forward, tap to step, tap twice to jump to the next click. Crouch + "
               + this.continueKey.display()
               + " cuts here, "
               + this.carryOnKey.display()
               + " records on from here. Press "
               + this.replayKey.display()
               + " again to leave."
         );
      }
   }

   private void startPlayback() {
      List<Placed> rings = this.placed();
      int from = startNode(rings);
      if (from < 0) {
         Chat.send("No rings here to replay.");
      } else {
         LegitRing node = ((Placed)rings.get(from)).world();
         LocalPlayer self = Minecraft.getInstance().player;
         float yaw = self.getYRot();
         float pitch = self.getXRot();
         if (!node.frames().isEmpty()) {
            yaw = ((Frame)node.frames().getFirst()).yaw();
            pitch = ((Frame)node.frames().getFirst()).pitch();
         } else if (!Float.isNaN(node.yaw())) {
            yaw = node.yaw();
            pitch = node.pitch();
         }

         this.runner.stop();
         this.resetAndSnap(
            located(DungeonScanner.current()),
            node.centre(),
            yaw,
            pitch,
            reset -> {
               this.playback = LegitAutoRoutesModule.Playback.WAITING;
               this.playbackFrom = from;
               this.playbackWait = 40;
               Chat.send(
                  (reset ? "Room reset. " : "")
                     + "Playing the route from its start so you can watch it back. Press "
                     + this.replayKey.display()
                     + " to stop early."
               );
            }
         );
      }
   }

   static int startNode(List<Placed> rings) {
      for (int i = 0; i < rings.size(); i++) {
         LegitRing ring = ((Placed)rings.get(i)).source();
         if (ring.start() || ring.kind() == Kind.RECORD && !ring.chained()) {
            return i;
         }
      }

      return rings.isEmpty() ? -1 : 0;
   }

   private void tickPlayback(Minecraft minecraft, LocalPlayer self) {
      List<Placed> rings = this.placed();
      if (this.playback == LegitAutoRoutesModule.Playback.WAITING) {
         if (this.playbackFrom < rings.size() && LegitRunner.inside(((Placed)rings.get(this.playbackFrom)).world(), self.position())) {
            this.replay.markStart();
            this.runner.startFrom(rings, this.playbackFrom);
            this.playback = LegitAutoRoutesModule.Playback.RUNNING;
         } else if (--this.playbackWait <= 0) {
            this.playback = LegitAutoRoutesModule.Playback.NONE;
            Chat.send("Couldn't get onto the start of the route, so there's nothing to replay.");
         }
      } else if (this.playback == LegitAutoRoutesModule.Playback.RUNNING && this.runner.gaveUp()) {
         this.endPlayback(minecraft, self, "The route stopped part way, so this replay stops there too. Open replay mode again to play the whole route.");
      } else if (this.playback == LegitAutoRoutesModule.Playback.RUNNING && this.runner.next(rings) == null && !this.runner.running()) {
         this.runner.stop();
         this.playback = LegitAutoRoutesModule.Playback.SETTLING;
         this.playbackWait = 40;
      } else {
         if (this.playback == LegitAutoRoutesModule.Playback.SETTLING && (atRest(self) || --this.playbackWait <= 0)) {
            this.endPlayback(minecraft, self, null);
         }
      }
   }

   private static boolean atRest(LocalPlayer self) {
      Vec3 motion = self.getDeltaMovement();
      return self.onGround() && Math.hypot(motion.x, motion.z) < 0.003;
   }

   private void markRecordingEnd() {
      this.recordSettle = 0;
      this.replay.markEnd();
      this.tapeVersion = this.route.version();
      this.tapeRoom = LegitRoute.keyOf(located(DungeonScanner.current()));
   }

   private void endPlayback(Minecraft minecraft, LocalPlayer self, String cutShort) {
      boolean ran = this.playback == LegitAutoRoutesModule.Playback.RUNNING || this.playback == LegitAutoRoutesModule.Playback.SETTLING;
      boolean whole = this.playback == LegitAutoRoutesModule.Playback.SETTLING && cutShort == null;
      this.playback = LegitAutoRoutesModule.Playback.NONE;
      this.runner.stop();
      this.replay.markEnd();
      if (ran && this.replay.hasRecording()) {
         this.tapeVersion = whole ? this.route.version() : -1;
         this.tapeRoom = LegitRoute.keyOf(located(DungeonScanner.current()));
         this.openReplay(minecraft, self);
         if (!whole) {
            Chat.send(cutShort != null ? cutShort : "Stopped early, so this replay stops there too. Open replay mode again to play the whole route.");
         }
      } else {
         Chat.send("Stopped before the route started, so there's nothing to replay.");
      }
   }

   private void keepTapeCurrent() {
      if (this.tapeVersion != -1) {
         this.tapeVersion = this.route.version();
      }
   }

   private void pollRecordKey(Minecraft minecraft) {
      boolean pressed = this.recordKey.isBound() && this.recordKey.isDown(minecraft);
      boolean fresh = pressed && !this.recordHeld;
      this.recordHeld = pressed;
      if (fresh && minecraft.screen == null && !LegitPointOverlay.isOpen()) {
         this.recordPress();
      }
   }

   public void recordPress() {
      if (this.isEnabled() && !LegitPointOverlay.isOpen() && !this.replay.active() && !this.restarting && this.playback == LegitAutoRoutesModule.Playback.NONE) {
         if (this.recording) {
            this.finishRecording();
         } else {
            boolean joins = this.canJoin();
            LegitPointOverlay.open(joins, joins ? this.chainLength + 1 : 1, this.pointChoice(joins));
         }
      }
   }

   private boolean canJoin() {
      LocalPlayer self = Minecraft.getInstance().player;
      return self != null
         && this.lastEnd != null
         && this.lastPoint != null
         && this.route.rings().contains(this.lastPoint)
         && LegitRoute.keyOf(located(DungeonScanner.current())).equals(this.lastEndRoom)
         && Math.hypot(self.getX() - this.lastEnd.x, self.getZ() - this.lastEnd.z) <= 1.5
         && Math.abs(self.getY() - this.lastEnd.y) <= 1.6;
   }

   private void pollRetry(Minecraft minecraft, LocalPlayer self) {
      boolean pressed = this.retryKey.isBound() && this.retryKey.isDown(minecraft);
      boolean fresh = pressed && !this.retryHeld;
      this.retryHeld = pressed;
      if (fresh && minecraft.screen == null) {
         if (this.runner.retry(self, this.placed())) {
            Chat.send("Running this ring again.");
         }
      }
   }

   private boolean onMarkingRing(LocalPlayer self) {
      return LegitRunner.inside(this.marking.toWorld(this.markingRoom), self.position());
   }

   @EventHandler
   private void onTickEnd(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         if (this.recording && this.recordPoint != null && this.secretHelper.get()) {
            for (int picked = SecretSignals.pickupsSince(this.helperPickupsFrom); this.helperPickups < picked; this.helperPickups++) {
               this.helperWait(self, 0, 0, 1, 1.5);
            }
         }

         this.recordTick(minecraft, self);
         if (this.syncLog.get()) {
            this.sync.playTick(minecraft, self, this.runner.activeSource(), this.runner.activeWorld(), this.runner.playedThisTick(), this.runner.holdReason());
         } else {
            this.sync.close();
         }

         if (this.replayKey.isBound()) {
            LegitRing running = this.runner.activeSource();
            this.replay
               .capture(
                  minecraft,
                  self,
                  this.recording && this.recordPoint != null
                     ? new Spot(this.recordPoint, this.recorded.size())
                     : (running != null ? new Spot(running, this.runner.replayFrame()) : Spot.NONE)
               );
         } else {
            this.replay.clear();
         }

         if (this.recordSettle > 0 && (atRest(self) || --this.recordSettle == 0)) {
            this.markRecordingEnd();
         }
      }
   }

   private void recordTick(Minecraft minecraft, LocalPlayer self) {
      if (this.recording && this.recordPoint != null) {
         if (!this.recordGone.isEmpty()) {
            this.creditGone();
         }

         int keys = this.recordedKeys(minecraft.options) | (self.isSprinting() ? 64 : 0);
         this.recordedUse = false;
         this.recordedAttack = false;
         Item item = LegitRunner.itemOf(self);
         int held = 96;
         int moving = keys & ~held;
         boolean heldChanged = (keys & held) != (this.recordKeys & held);
         boolean turned = RotationUtils.angleBetween(this.recordYaw, this.recordPitch, self.getYRot(), self.getXRot()) >= 0.3F;
         Vec3 motion = self.getDeltaMovement();
         boolean bodyMoving = !self.onGround() || Math.hypot(motion.x, motion.z) >= 0.003;
         boolean itemChanged = item != this.recordItem;
         this.recordKeys = keys;
         this.recordItem = item;
         if (moving == 0 && !heldChanged && !turned && !bodyMoving && !itemChanged) {
            this.recordSkipped++;
            if (this.syncLog.get()) {
               this.sync.recordTick(minecraft, self, -1, keys);
            }
         } else {
            this.countWhy(bodyMoving, moving, turned, heldChanged, itemChanged);
            this.keepFrame(minecraft, self, keys, item);
         }
      }
   }

   private void keepFrame(Minecraft minecraft, LocalPlayer self, int keys, Item item) {
      this.recordYaw = self.getYRot();
      this.recordPitch = self.getXRot();
      float yaw = this.recordRoom == null ? self.getYRot() : this.recordRoom.toRelativeYaw(self.getYRot());
      this.recorded.add(new Frame(yaw, self.getXRot(), keys, item));
      boolean pressed = (keys & 128) != 0 && (this.previousKeptKeys & 128) == 0;
      if (pressed && (item == Item.BREAKER || item == Item.BOOM)) {
         this.answerClick = this.recorded.size() - 1;
         this.answerClickAt = System.currentTimeMillis();
      }

      this.previousKeptKeys = keys;
      this.recordedPath.add(LegitRing.pointToRelative(this.recordRoom, self.position()));
      if (this.syncLog.get()) {
         this.sync.recordTick(minecraft, self, this.recorded.size() - 1, keys);
      }

      if (this.recorded.size() >= 1200) {
         Chat.send("Recording stopped: a point's stretch can be a minute at most.");
         this.finishRecording();
      }
   }

   private void creditGone() {
      int at = this.answerClick >= 0 && this.answerClick < this.recorded.size() && System.currentTimeMillis() - this.answerClickAt < 2000L
         ? this.answerClick
         : (!this.recorded.isEmpty() ? this.recorded.size() - 1 : -1);
      if (at >= 0) {
         Frame click = (Frame)this.recorded.get(at);
         if (click.has(128) && (click.item() == Item.BREAKER || click.item() == Item.BOOM)) {
            Frame credited = click.item() == Item.BREAKER ? click.withBreaks(click.breaks() + this.recordGone.size()) : click;
            if (credited.answerDelay() == 0) {
               credited = credited.withAnswerDelay(this.recorded.size() - at);
            }

            this.recorded.set(at, credited);
         }
      }

      this.recordGone.clear();
   }

   private int recordedKeys(Options options) {
      return (options.keyUp.isDown() ? 1 : 0)
         | (options.keyDown.isDown() ? 2 : 0)
         | (options.keyLeft.isDown() ? 4 : 0)
         | (options.keyRight.isDown() ? 8 : 0)
         | (options.keyJump.isDown() ? 16 : 0)
         | (options.keyShift.isDown() ? 32 : 0)
         | (options.keySprint.isDown() ? 64 : 0)
         | (!options.keyAttack.isDown() && !this.recordedAttack ? 0 : 128)
         | (this.recordedUse ? 256 : 0);
   }

   private void countWhy(boolean bodyMoving, int moving, boolean turned, boolean heldChanged, boolean itemChanged) {
      if (bodyMoving) {
         this.recordWhy[0]++;
      }

      if ((moving & -385) != 0) {
         this.recordWhy[1]++;
      }

      if ((moving & 384) != 0) {
         this.recordWhy[2]++;
      }

      if (turned) {
         this.recordWhy[3]++;
      }

      if (heldChanged) {
         this.recordWhy[4]++;
      }

      if (itemChanged) {
         this.recordWhy[5]++;
      }
   }

   private void beginRecording(boolean fresh) {
      if (fresh) {
         this.replay.markStart();
      } else {
         this.replay.unhold();
      }

      this.recording = true;
      this.recordPoints = 0;
      this.recordKeptTotal = 0;
      this.helperTotal = 0;
      this.recordSkipped = 0;
      Arrays.fill(this.recordWhy, 0);
      this.marking = null;
      this.editing = false;
      this.runner.stop();
      this.slowDown();
   }

   private void slowDown() {
      if (this.slowRecording.get()) {
         MinecraftServer server = LegitReplay.server(Minecraft.getInstance());
         if (server == null) {
            Chat.send("Slow Recording only works in singleplayer. Recording at normal speed.");
         } else {
            float rate = (float)(20.0 * this.recordSpeed.get());
            server.execute(() -> {
               if (Float.isNaN(this.slowedFrom)) {
                  this.slowedFrom = server.tickRateManager().tickrate();
               }

               server.tickRateManager().setTickRate(rate);
            });
         }
      }
   }

   private void speedUp() {
      MinecraftServer server = LegitReplay.server(Minecraft.getInstance());
      if (server == null) {
         this.slowedFrom = Float.NaN;
      } else {
         server.execute(() -> {
            if (!Float.isNaN(this.slowedFrom)) {
               server.tickRateManager().setTickRate(this.slowedFrom);
               this.slowedFrom = Float.NaN;
            }
         });
      }
   }

   private void restartRoom(Runnable then) {
      Minecraft minecraft = Minecraft.getInstance();
      MinecraftServer server = LegitReplay.server(minecraft);
      LocalPlayer self = minecraft.player;
      if (server != null && self != null) {
         Room room = located(DungeonScanner.current());
         List<LegitRing> old = this.oldChain(room, self.position());
         Vec3 snapTo = null;
         float snapYaw = self.getYRot();
         float snapPitch = self.getXRot();
         if (!old.isEmpty()) {
            LegitRing first = room == null ? (LegitRing)old.getFirst() : ((LegitRing)old.getFirst()).toWorld(room);
            snapTo = first.centre();
            if (!first.frames().isEmpty()) {
               snapYaw = ((Frame)first.frames().getFirst()).yaw();
               snapPitch = ((Frame)first.frames().getFirst()).pitch();
            }

            for (LegitRing ring : old) {
               this.route.remove(ring);
            }
         }

         boolean replaced = !old.isEmpty();
         this.resetAndSnap(room, snapTo, snapYaw, snapPitch, reset -> {
            if (reset) {
               Chat.send(replaced ? "Room reset, and you're back at the start of the old recording, which this one replaces." : "Room reset.");
            } else if (replaced) {
               Chat.send("Back at the start of the old recording, which this one replaces. The room couldn't be put back, so it's recorded as it is.");
            }

            then.run();
         });
      } else {
         then.run();
      }
   }

   private void resetAndSnap(Room room, Vec3 at, float yaw, float pitch, Consumer<Boolean> then) {
      Minecraft minecraft = Minecraft.getInstance();
      MinecraftServer server = LegitReplay.server(minecraft);
      LocalPlayer self = minecraft.player;
      if (server != null && self != null) {
         boolean practice = PracticeHooks.isPractice(server);
         String roomName = room == null ? null : room.data().name();
         boolean journalled = !practice && this.replay.rewindWorldToRecording(server);
         this.restarting = true;
         UUID id = self.getUUID();
         server.execute(() -> {
            String said = practice && roomName != null ? PracticeHooks.resetRoom(server, roomName) : null;
            boolean reset = journalled || said != null && said.endsWith(" reset.");
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null && at != null) {
               player.teleportTo(player.level(), at.x, at.y, at.z, Set.of(), yaw, pitch, true);
               player.setDeltaMovement(Vec3.ZERO);
            }

            minecraft.execute(() -> {
               this.restarting = false;
               this.replay.forget();
               this.runner.reset();
               if (minecraft.player != null) {
                  then.accept(reset);
               }
            });
         });
      }
   }

   private List<LegitRing> oldChain(Room room, Vec3 feet) {
      String name = room == null ? null : room.data().name();
      List<LegitRing> rings = this.route.rings();
      List<LegitRing> best = List.of();
      double bestDistance = Double.MAX_VALUE;

      for (int i = 0; i < rings.size(); i++) {
         LegitRing ring = (LegitRing)rings.get(i);
         if (ring.kind() == Kind.RECORD && !ring.chained() && Objects.equals(ring.room(), name)) {
            LegitRing world = room == null ? ring : ring.toWorld(room);
            double distance = world.centre().distanceToSqr(feet);
            if (!(distance >= bestDistance)) {
               List<LegitRing> chain = new ArrayList();
               chain.add(ring);

               for (int j = i + 1; j < rings.size(); j++) {
                  LegitRing next = (LegitRing)rings.get(j);
                  if (next.kind() == Kind.RECORD && Objects.equals(next.room(), name)) {
                     if (!next.chained()) {
                        break;
                     }

                     chain.add(next);
                  }
               }

               best = chain;
               bestDistance = distance;
            }
         }
      }

      return best;
   }

   private void startPoint(int clicks, int bats, int pickups, int speed, int human, boolean start, double width, boolean chained) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         Room room = located(DungeonScanner.current());
         this.recordRoom = room;
         this.recordPoint = new LegitRing(
            room == null ? null : room.data().name(),
            LegitRing.blockOf(room, self.position()),
            Kind.RECORD,
            null,
            List.of(),
            List.of(),
            speed,
            human,
            start,
            width,
            pickups,
            false,
            Float.NaN,
            Float.NaN,
            List.of(),
            clicks,
            bats,
            chained,
            false,
            speedStatOf(self),
            LegitRing.offsetOf(room, self.position())
         );
         this.route.add(this.recordPoint);
         this.recordPoints++;
         this.carriedFrames = 0;
         this.recorded.clear();
         this.answerClick = -1;
         this.previousKeptKeys = 0;
         this.recordedPath.clear();
         this.helperWaits.clear();
         this.helperPickupsFrom = System.currentTimeMillis();
         this.helperPickups = 0;
         this.recordedUse = false;
         this.recordedAttack = false;
         this.recordYaw = self.getYRot();
         this.recordPitch = self.getXRot();
         this.recordItem = LegitRunner.itemOf(self);
         this.recordKeys = 0;
      }
   }

   private void endSegment() {
      if (this.recordPoint != null) {
         LegitRing with = this.recordPoint.withFrames(List.copyOf(this.recorded), List.copyOf(this.recordedPath));

         for (Wait wait : this.helperWaits) {
            with = with.withWait(wait);
         }

         this.helperTotal = this.helperTotal + this.helperWaits.size();
         this.helperWaits.clear();
         this.route.replace(this.recordPoint, with);
         this.replay.remap(this.recordPoint, 0, with, null);
         this.lastPoint = with;
         this.recordKeptTotal = this.recordKeptTotal + (this.recorded.size() - this.carriedFrames);
         this.carriedFrames = 0;
         this.recorded.clear();
         this.answerClick = -1;
         this.previousKeptKeys = 0;
         this.recordedPath.clear();
         this.recordPoint = null;
         this.sync.recordPointEnd();
      }
   }

   private void helperWait(LocalPlayer self, int clicks, int bats, int pickups, double width) {
      if (this.secretHelper.get() && this.recording && this.recordPoint != null) {
         int frame = this.recorded.size();

         for (int i = 0; i < this.helperWaits.size(); i++) {
            Wait same = (Wait)this.helperWaits.get(i);
            if (same.frame() == frame) {
               this.helperWaits
                  .set(
                     i,
                     new Wait(
                        frame, same.clicks() + clicks, same.bats() + bats, same.pickups() + pickups, same.pos(), same.offset(), Math.max(same.width(), width)
                     )
                  );
               return;
            }
         }

         this.helperWaits
            .add(
               new Wait(
                  frame,
                  clicks,
                  bats,
                  pickups,
                  LegitRing.blockOf(this.recordRoom, self.position()),
                  LegitRing.offsetOf(this.recordRoom, self.position()),
                  width
               )
            );
      }
   }

   private void helperClick(Minecraft minecraft) {
      LocalPlayer self = minecraft.player;
      if (self != null && this.secretHelper.get()) {
         if (LegitRunner.itemOf(self) == Item.HYPERION) {
            this.helperWait(self, 0, 1, 0, 0.5);
         } else {
            if (minecraft.hitResult instanceof BlockHitResult hit
               && hit.getType() == Type.BLOCK
               && Secrets.isAuraTarget(minecraft.level.getBlockState(hit.getBlockPos()))) {
               this.helperWait(self, 1, 0, 0, 0.5);
            }
         }
      }
   }

   private void finishRecording() {
      this.endSegment();
      this.recording = false;
      this.sync.recordEnd();
      this.speedUp();
      this.recordSettle = 40;
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         this.lastEnd = self.position();
         this.lastEndRoom = LegitRoute.keyOf(located(DungeonScanner.current()));
      }

      Logger.info(
         "legit routes: recording points="
            + this.recordPoints
            + " kept="
            + this.recordKeptTotal
            + " still="
            + this.recordSkipped
            + " moving="
            + this.recordWhy[0]
            + " keys="
            + this.recordWhy[1]
            + " clicks="
            + this.recordWhy[2]
            + " turned="
            + this.recordWhy[3]
            + " crouchOrSprint="
            + this.recordWhy[4]
            + " item="
            + this.recordWhy[5]
      );
      Chat.send(
         "Saved point "
            + this.chainLength
            + ": "
            + String.format(Locale.ROOT, "%.1f", this.recordKeptTotal / 20.0)
            + " seconds ("
            + String.format(Locale.ROOT, "%.1f", this.recordSkipped / 20.0)
            + " standing still left out). Record again from here to carry it on."
            + (this.helperTotal > 0 ? " Set " + this.helperTotal + (this.helperTotal == 1 ? " secret stop." : " secret stops.") : "")
      );
   }

   private LegitPointOverlay$Choice pointChoice(boolean joins) {
      return new 2(this, joins);
   }

   @EventHandler
   private void onPacketSend(PacketSendEvent event) {
      if (!LegitReplay.driving()
         || !(event.getPacket() instanceof ServerboundMovePlayerPacket)
            && !(event.getPacket() instanceof ServerboundUseItemOnPacket)
            && !(event.getPacket() instanceof ServerboundUseItemPacket)
            && !(event.getPacket() instanceof ServerboundPlayerActionPacket)
            && !(event.getPacket() instanceof ServerboundInteractPacket)) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && event.getPacket() instanceof ServerboundUseItemOnPacket use) {
            BlockPos pos = use.getHitResult().getBlockPos();
            BlockState state = minecraft.level.getBlockState(pos);
            if (Secrets.isRouteSecret(state)) {
               SecretSignals.attempted(pos, state);
            }
         }
      } else {
         event.cancel();
      }
   }

   @EventHandler
   private void onPacketReceived(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundSoundPacket played && this.runner.running()) {
         String sound = ((SoundEvent)played.getSound().value()).location().getPath();
         Minecraft.getInstance().execute(() -> this.runner.soundAt(played.getX(), played.getY(), played.getZ(), sound));
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && event.getMessage() != null) {
         this.runner.serverSaysTaken(event.getMessage());
      }
   }

   @EventHandler
   private void onKeybinds(HandleKeybindsEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && !this.authoring()) {
         this.runner.keybinds(minecraft, minecraft.player);
      }
   }

   @EventHandler
   private void onBlockBreak(BlockBreakEvent event) {
      if (this.editing && this.isEnabled() || this.runner.holdsAttack() && !this.runner.mayBreak(event.blockPos())) {
         event.cancel();
      }
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.stopWatching();
      this.playback = LegitAutoRoutesModule.Playback.NONE;
      this.replay.exit(Minecraft.getInstance());
      this.replay.clear();
      this.slowedFrom = Float.NaN;
      this.runner.reset();
      this.marking = null;
      LegitPointOverlay.close(false);
      if (this.recording) {
         this.finishRecording();
      }

      this.lastEnd = null;
      if (this.editing) {
         this.editing = false;
         this.route.changed();
      }
   }

   List<Placed> placed() {
      Room room = located(DungeonScanner.current());
      boolean sameRoom = room == null ? this.placedRoom == null : room.sameAs(this.placedRoom);
      if (!sameRoom || this.placedVersion != this.route.version()) {
         this.placed = this.route.placed(room);
         this.placedRoom = room;
         this.placedVersion = this.route.version();
      }

      return this.placed;
   }

   public void add(Kind kind, int secrets, int speed, int human, boolean start, double width, boolean silent) {
      this.loadOnce();
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         Room room = located(DungeonScanner.current());
         Aimed aimedAt = this.aimedAt(minecraft, self, kind, room);
         if (aimedAt != null) {
            BlockPos target = aimedAt.target();
            List<BlockPos> blocks = aimedAt.blocks();
            if (kind == Kind.RECORD) {
               this.addRecording(speed, human, start, width);
            } else {
               boolean heading = kind == Kind.AOTV || kind == Kind.LOOK;
               float yaw = heading ? (room == null ? self.getYRot() : room.toRelativeYaw(self.getYRot())) : Float.NaN;
               float pitch = heading ? self.getXRot() : Float.NaN;
               LegitRing ring = new LegitRing(
                  room == null ? null : room.data().name(),
                  LegitRing.blockOf(room, self.position()),
                  kind,
                  target == null ? null : frame(room, target),
                  blocks,
                  List.of(),
                  speed,
                  human,
                  start,
                  width,
                  0,
                  silent,
                  yaw,
                  pitch,
                  List.of(),
                  0,
                  0,
                  false,
                  false,
                  1.0F,
                  LegitRing.offsetOf(room, self.position())
               );
               this.announceRing(ring, room, kind, start, secrets);
            }
         }
      } else {
         Chat.send("Not in a world.");
      }
   }

   private Aimed aimedAt(Minecraft minecraft, LocalPlayer self, Kind kind, Room room) {
      if (kind == Kind.WARP) {
         BlockPos aimed = EtherwarpModule.previewTarget(minecraft, self);
         if (aimed != null && Etherwarps.support(minecraft.level, aimed) != null) {
            return new Aimed(aimed, List.of());
         } else {
            Chat.send("Look at the block you want to warp onto, then add the ring.");
            return null;
         }
      } else if (kind != Kind.WALK) {
         if (kind == Kind.BOOM) {
            if (self.pick(20.0, 1.0F, false) instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
               return new Aimed(null, List.of(frame(room, hit.getBlockPos())));
            } else {
               Chat.send("Look at the wall to blow up, then add the ring.");
               return null;
            }
         } else {
            return new Aimed(null, List.of());
         }
      } else {
         BlockPos target = self.pick(64.0, 1.0F, false) instanceof BlockHitResult hit && hit.getType() == Type.BLOCK
            ? hit.getBlockPos()
            : BlockPos.containing(self.position().add(Vec3.directionFromRotation(0.0F, self.getYRot()).scale(16.0)));
         return new Aimed(target, List.of());
      }
   }

   private void addRecording(int speed, int human, boolean start, double width) {
      if (this.replay.active()) {
         Chat.send("Leave replay mode first.");
      } else if (!this.isEnabled()) {
         Chat.send("Turn Legit Auto Routes on first: the recording is taken while it's on.");
      } else if (this.recording) {
         this.endSegment();
         this.chainLength++;
         this.startPoint(0, 0, 0, speed, human, start, width, true);
         Chat.send("Recording point " + this.chainLength + ".");
      } else if (!this.restarting) {
         boolean joins = this.canJoin();
         Runnable begin = () -> {
            this.beginRecording(!joins);
            this.chainLength = joins ? this.chainLength + 1 : 1;
            this.startPoint(0, 0, 0, speed, human, start, width, joins);
            Chat.send("Recording point " + this.chainLength + ". .lar add record again for the next point, .lar done to save.");
         };
         if (joins) {
            begin.run();
         } else {
            this.restartRoom(begin);
         }
      }
   }

   private void announceRing(LegitRing ring, Room room, Kind kind, boolean start, int secrets) {
      this.route.add(ring);
      String which = room == null ? "" : " in " + room.data().name();
      Chat.send("Added " + (start ? "start " : "") + kind.id() + " ring " + this.route.rings().size() + which + ".");
      if (kind == Kind.DESTROY && this.route.breakableIn(room).isEmpty()) {
         Chat.send("This room has no blocks to break yet: mark them with .lar em.");
      }

      if (secrets > 0) {
         this.marking = ring;
         this.markingRoom = room;
         this.secretsWanted = secrets;
         this.runner.stop();
         Chat.send(
            "Right click the " + (secrets == 1 ? "secret" : secrets + " secrets") + " for this ring. Step off the ring to count the rest as item pickups."
         );
      }
   }

   public void done() {
      if (this.recording) {
         this.finishRecording();
      } else if (this.marking == null) {
         Chat.send("Nothing is being marked.");
      } else {
         int secrets = this.marking.secrets().size();
         this.marking = null;
         this.route.changed();
         Chat.send("Ring saved with " + secrets + (secrets == 1 ? " secret." : " secrets."));
      }
   }

   public void editMode() {
      this.loadOnce();
      if (this.editing) {
         this.editing = false;
         this.route.changed();
         int count = this.route.breakable(this.editKey).size();
         Chat.send("Saved " + count + (count == 1 ? " block" : " blocks") + " to break" + (this.editKey.isEmpty() ? "" : " in " + this.editKey) + ".");
      } else {
         Room room = located(DungeonScanner.current());
         this.editing = true;
         this.editKey = LegitRoute.keyOf(room);
         this.editRoom = room;
         this.marking = null;
         this.runner.stop();
         Chat.send(
            "Edit mode"
               + (room == null ? "" : " for " + room.data().name())
               + ": left click a block to break it with the Dungeonbreaker, right click to take it off. .lar em again to save."
         );
      }
   }

   public void remove(Kind kind) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         this.loadOnce();
         Vec3 feet = minecraft.player.position();
         Placed nearest = null;
         double best = Double.MAX_VALUE;
         Placed waitOwner = null;
         Wait nearestWait = null;

         for (Placed ring : this.placed()) {
            List<Wait> shown = ring.world().waits();

            for (int i = 0; kind == null && i < shown.size(); i++) {
               double distance = ((Wait)shown.get(i)).centre().distanceToSqr(feet);
               if (distance < best) {
                  best = distance;
                  waitOwner = ring;
                  nearestWait = (Wait)ring.source().waits().get(i);
                  nearest = null;
               }
            }

            if (kind == null || ring.world().kind() == kind) {
               double distance = ring.world().centre().distanceToSqr(feet);
               if (distance < best) {
                  best = distance;
                  nearest = ring;
                  nearestWait = null;
               }
            }
         }

         if (nearestWait != null) {
            LegitRing without = waitOwner.source().withoutWait(nearestWait);
            this.route.replace(waitOwner.source(), without);
            this.replay.remap(waitOwner.source(), 0, without, null);
            this.keepTapeCurrent();
            Chat.send("Removed the secret wait. The recording is untouched.");
         } else if (nearest == null) {
            Chat.send(kind == null ? "No rings here to remove." : "No " + kind.id() + " ring here to remove.");
         } else {
            if (this.marking == nearest.source()) {
               this.marking = null;
            }

            this.route.remove(nearest.source());
            Chat.send("Removed the " + nearest.world().kind().id() + " ring.");
         }
      }
   }

   public void undo() {
      if (this.beforeCut != null && this.cutVersion == this.route().version() && !this.recording) {
         this.route.restore(this.beforeCut);
         this.beforeCut = null;
         if (this.carryHead != null) {
            this.carryHead = null;
            this.replay.pin(false);
         }

         if (this.cutFrom != null) {
            this.replay.remap(this.cutTo, 0, this.cutFrom, null);
         }

         this.replay.uncut(this.cutTapeEnd);
         this.keepTapeCurrent();
         Chat.send("Put back what the cut took out.");
      } else {
         this.beforeCut = null;
         LegitRing gone = this.route().removeLast();
         if (this.marking == gone) {
            this.marking = null;
         }

         Chat.send(gone == null ? "No rings to remove." : "Removed the last " + gone.kind().id() + " ring.");
      }
   }

   public void clear() {
      this.loadOnce();
      List<LegitRing> here = new ArrayList();

      for (Placed ring : this.placed()) {
         here.add(ring.source());
      }

      this.route.removeAll(here);
      this.marking = null;
      this.runner.reset();
      Room room = located(DungeonScanner.current());
      Chat.send(
         here.isEmpty()
            ? "No rings here to clear."
            : "Cleared " + here.size() + (here.size() == 1 ? " ring" : " rings") + (room == null ? "." : " in " + room.data().name() + ".")
      );
   }

   public void reset() {
      this.runner.reset();
      Chat.send("Route reset: every ring will fire again.");
   }

   public static void practiceReset() {
      Minecraft.getInstance().execute(() -> {
         if (I != null) {
            I.runner.reset();
            I.replay.forget();
         }
      });
   }

   public void list() {
      List<LegitRing> rings = this.route().rings();
      if (rings.isEmpty()) {
         Chat.send("No rings yet. Stand somewhere and use .lar add.");
      } else {
         int n = 0;

         for (LegitRing ring : rings) {
            StringBuilder line = new StringBuilder().append(++n).append(". ");
            if (ring.start()) {
               line.append("start ");
            }

            line.append(ring.kind().id());
            if (ring.room() != null) {
               line.append(" in ").append(ring.room());
            }

            if (!ring.secrets().isEmpty()) {
               line.append(", ").append(ring.secrets().size()).append(ring.secrets().size() == 1 ? " secret" : " secrets");
            }

            if (ring.speed() != -1) {
               line.append(", speed ").append(ring.speed());
            }

            if (ring.human() != -1) {
               line.append(", humanization ").append(ring.human());
            }

            if (ring.width() != 0.5) {
               line.append(", width ").append(ring.width());
            }

            Chat.send(line.toString());
         }
      }
   }

   public static boolean captureUse(Minecraft minecraft) {
      boolean swallowed = swallowUse(minecraft);
      if (!swallowed && I != null && I.isEnabled() && minecraft.player != null) {
         LegitReplay.noteClick(minecraft.player, false);
      }

      return swallowed;
   }

   private static boolean swallowUse(Minecraft minecraft) {
      if (LegitReplay.driving()) {
         return true;
      } else {
         LegitAutoRoutesModule module = I;
         if (module != null && module.recording) {
            module.recordedUse = true;
            module.helperClick(minecraft);
            return false;
         } else if (module != null && module.authoring() && minecraft.player != null && minecraft.level != null) {
            BlockPos block = pickedBlock(minecraft);
            if (block == null) {
               return true;
            } else {
               if (module.marking != null) {
                  module.markSecret(minecraft, block);
               } else {
                  module.route.breakable(module.editKey).remove(frame(module.editRoom, block));
               }

               return true;
            }
         } else {
            return false;
         }
      }
   }

   public static boolean captureAttack(Minecraft minecraft) {
      boolean swallowed = swallowAttack(minecraft);
      if (!swallowed && I != null && I.isEnabled() && minecraft.player != null) {
         LegitReplay.noteClick(minecraft.player, true);
      }

      return swallowed;
   }

   private static boolean swallowAttack(Minecraft minecraft) {
      if (LegitReplay.driving()) {
         return true;
      } else {
         LegitAutoRoutesModule module = I;
         if (module != null && module.recording) {
            module.recordedAttack = true;
            return false;
         } else if (module != null && !module.editing && module.retrySwallows(minecraft)) {
            return true;
         } else if (module != null && module.editing && minecraft.player != null && minecraft.level != null) {
            BlockPos block = pickedBlock(minecraft);
            if (block != null) {
               List<BlockPos> list = module.route.breakable(module.editKey);
               BlockPos pos = frame(module.editRoom, block);
               if (!list.contains(pos)) {
                  list.add(pos);
               }
            }

            return true;
         } else {
            return false;
         }
      }
   }

   public static boolean swallowsHeldAttack() {
      if (LegitReplay.driving()) {
         return true;
      } else {
         LegitAutoRoutesModule module = I;
         Minecraft minecraft = Minecraft.getInstance();
         return module != null && !module.editing && !module.recording && module.retrySwallows(minecraft) && module.retryKey.isDown(minecraft);
      }
   }

   private boolean retrySwallows(Minecraft minecraft) {
      return this.isEnabled()
         && this.retryKey.get() == KeybindSetting.mouseCode(0)
         && !LegitRunner.ownClick()
         && !this.runner.holdsAttack()
         && minecraft.player != null
         && minecraft.screen == null
         && LegitRunner.insideAny(minecraft.player, this.placed());
   }

   private static BlockPos pickedBlock(Minecraft minecraft) {
      return minecraft.player.pick(20.0, 1.0F, false) instanceof BlockHitResult hit && hit.getType() == Type.BLOCK ? hit.getBlockPos() : null;
   }

   private void markSecret(Minecraft minecraft, BlockPos world) {
      BlockPos pos = frame(this.markingRoom, world);
      if (!this.marking.secrets().contains(pos)) {
         if (!Secrets.isAuraTarget(minecraft.level.getBlockState(world))) {
            Chat.send("That isn't a chest, lever or head. Marked it anyway.");
         }

         this.marking.secrets().add(pos);
         this.route.changed();
         this.secretsWanted--;
         if (this.secretsWanted > 0) {
            Chat.send("Secret marked, " + this.secretsWanted + " to go.");
         } else {
            this.done();
         }
      }
   }

   private static Room located(Room room) {
      return room != null && room.located() ? room : null;
   }

   private static BlockPos frame(Room room, BlockPos world) {
      return room == null ? world.immutable() : room.toRelative(world);
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      this.drawing.overlay();
   }

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      this.drawing.render3D();
   }

   public String startLabel() {
      return this.drawing.startLabel();
   }

   private static float speedStatOf(LocalPlayer self) {
      AttributeInstance movement = self.getAttribute(Attributes.MOVEMENT_SPEED);
      return movement == null ? 0.0F : (float)Math.round(movement.getBaseValue() * 1000.0);
   }

   private static enum Playback {
      NONE,
      WAITING,
      RUNNING,
      SETTLING;
   }
}
