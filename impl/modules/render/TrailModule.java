package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.autop3.P3Action$Walk;
import com.notmeower.client.autop3.P3Align;
import com.notmeower.client.autop3.P3Geometry;
import com.notmeower.client.autop3.P3Ring;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.dungeon.practice.PracticeRoom;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.dungeons.BonzoHelperModule;
import com.notmeower.client.impl.modules.render.TrailModule.Probe;
import com.notmeower.client.impl.modules.render.TrailModule.Sample;
import com.notmeower.client.impl.modules.render.TrailModule.SimProbe;
import com.notmeower.client.impl.modules.render.TrailModule.TrailLook;
import com.notmeower.client.impl.modules.render.TrailSim.Result;
import com.notmeower.client.impl.modules.render.TrailSim.Shot;
import com.notmeower.client.impl.modules.render.TrailSim.Staff;
import com.notmeower.client.impl.modules.render.TrailSim.Start;
import com.notmeower.client.impl.modules.render.TrailSim.Tick;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.Setbacks;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.render.threed.GlowLineGizmo;
import com.notmeower.client.render.threed.RetainedPass;
import com.notmeower.client.render.threed.RetainedPass$Batch;
import com.notmeower.client.render.threed.RetainedPass$Builder;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class TrailModule extends Module {
   public static TrailModule I;
   private static final String TYPE_CONFIG = "Config";
   private static final String TYPE_LINE = "Line";
   private static final String TYPE_DOTS = "Dots";
   private static final String TYPE_BOXES = "Boxes";
   private final ModeSetting type = this.register(
      new ModeSetting("Type", "Config", "Config", "Line", "Dots", "Boxes").describe("How the trail is drawn. Config adds extra detail for setting up routes.")
   );
   private final NumberSetting length = this.register(
      new NumberSetting("Length", 60.0, 2.0, 400.0, 1.0, "t").describe("How many ticks of history the trail keeps.")
   );
   private final NumberSetting size = this.register(new NumberSetting("Size", 0.12, 0.02, 1.0, 0.01, "b").describe("How large each point is drawn."));
   private final NumberSetting width = this.register(new NumberSetting("Line width", 3.0, 0.5, 12.0, 0.5).describe("How thick the line between points is."));
   private final RgbSetting color = this.register(new RgbSetting("Color", Theme.PURPLE).describe("The trail's colour."));
   private final RgbSetting groundColor = this.register(new RgbSetting("Ground color", -50384).describe("The colour for ticks where you were on the ground."));
   private final RgbSetting airColor = this.register(new RgbSetting("Air color", -13795841).describe("The colour for ticks where you were in the air."));
   private final BooleanSetting stopPoint = this.register(
      new BooleanSetting("Stop point", true).describe("Shows where you'd stop if you let go on each tick. Handy for placing aligns.")
   );
   private final RgbSetting stopColor = this.register(new RgbSetting("Stop color", -13318311).describe("The colour of those stop markers."));
   private final BooleanSetting fill = this.register(new BooleanSetting("Fill", true).describe("Shades the area under the trail."));
   private final NumberSetting fillAlpha = this.register(new NumberSetting("Fill opacity", 0.25, 0.0, 1.0, 0.05).describe("How strong that shading is."));
   private final BooleanSetting fade = this.register(
      new BooleanSetting("Fade with age", true).describe("Makes older points fainter so you can tell which way you went.")
   );
   private final BooleanSetting throughWalls = this.register(new BooleanSetting("Through walls", true).describe("Draws the trail through walls."));
   private final BooleanSetting movingOnly = this.register(new BooleanSetting("Only while moving", true).describe("Stops recording while you stand still."));
   private final BooleanSetting eyeLevel = this.register(new BooleanSetting("At eye level", false).describe("Draws the trail at eye height."));
   private final BooleanSetting preview = this.register(
      new BooleanSetting("Movement preview", false)
         .describe(
            "Shows where you'd go if you placed an Auto P3 walk ring right here facing the way you're looking, through the rest of your rings, and if you run off an edge, through the air to where you land: white on the ground, light grey in the air. Follows Auto P3's Rotation Fix and 45 Strafe."
         )
   );
   private final BooleanSetting showJump = this.register(
      new BooleanSetting("Show jump", false)
         .describe(
            "Marks the last spot on the movement preview you can jump from before you run off an edge, and shows where you'd land if you jumped right there."
         )
   );
   private final BooleanSetting bonzo = this.register(
      new BooleanSetting("Bonzo support", false)
         .describe(
            "Shows where a Bonzo's Staff throws you: from where you're looking while you hold one, and at the Auto P3 bonzo rings on the movement preview. Orange where the shot lands and throws you, red where it lands too far away."
         )
   );
   private final BooleanSetting phases = this.register(
      new BooleanSetting("Corner phases", false)
         .describe("Shows where on the movement preview you'd slip past a block's corner without touching it, and the path the game would move you along.")
   );
   private final RgbSetting phaseColor = this.register(new RgbSetting("Phase color", -10742).describe("The colour of those marks."));
   private final NumberSetting simSpeed = this.register(
      new NumberSetting("Speed stat", 500.0, 1.0, 700.0, 1.0)
         .describe("The Speed stat the movement preview runs at. In the practice rooms your own speed is used instead. Also set with the trail speed command.")
   );
   private final BooleanSetting freezeState = this.register(
      new BooleanSetting("Freeze state", false).describe("Lets the keys below freeze the trail and step through it. Stepping teleports you.")
   );
   private final KeybindSetting freezeKey = this.register(new KeybindSetting("Freeze key", -1).describe("Freezes and unfreezes the trail."));
   private final KeybindSetting forwardKey = this.register(
      new KeybindSetting("Step forward", -1).describe("Moves you to the next recorded point. Past the last one, plays the game one tick. Hold to keep going.")
   );
   private final KeybindSetting backKey = this.register(
      new KeybindSetting("Step back", -1).describe("Moves you to the previous recorded point. Hold to keep going.")
   );
   private final Deque<Sample> samples = new ArrayDeque();
   private RetainedPass$Batch trailBatch;
   private RetainedPass$Batch trailBatchOnTop;
   private boolean stale = true;
   private TrailLook trailLook;
   private final ArrayDeque<int[]> builtMarks = new ArrayDeque();
   private int appended;
   private int dropped;
   private int sinceFull;
   private static final int FADE_STEPS = 32;
   private static final int PREVIEW_GROUND = -1;
   private static final int PREVIEW_AIR = -4210753;
   private static final int SHOT_COLOR = -24822;
   private static final int MISS_COLOR = -47814;
   private Result sim;
   private boolean simStale = true;
   private RetainedPass$Batch simBatch;
   private RetainedPass$Batch simBatchOnTop;
   private static final int SIM_TICKS = 40;
   private MinecraftServer speedServer;
   private boolean practiceWorld;
   private boolean frozen;
   private int cursor = -1;
   private Vec3 hold;
   private boolean freezeHeld;
   private boolean forwardHeld;
   private boolean backHeld;
   private int forwardHeldTicks;
   private int backHeldTicks;
   private static final int REPEAT_AFTER_TICKS = 8;
   private int liveSteps;
   private boolean living;
   private boolean recordLive;
   private int syncedAt = -1;
   private int syncWait;
   private int lastPositionPackets;
   public static boolean benchSyncServer = true;
   private static final double CULL_MARGIN = 1.0;

   private TrailLook look() {
      return new TrailLook(
         this.type.get(),
         this.size.get(),
         this.width.get(),
         this.color.argb(),
         this.groundColor.argb(),
         this.airColor.argb(),
         this.stopPoint.get(),
         this.stopColor.argb(),
         this.fill.get(),
         this.fillAlpha.get(),
         this.fade.get(),
         this.throughWalls.get(),
         this.eyeLevel.get(),
         this.preview.get(),
         this.showJump.get(),
         this.phases.get(),
         this.phaseColor.argb(),
         this.bonzo.get()
      );
   }

   public TrailModule() {
      super("Trail", "Draws a trail over places you walked on", Category.RENDER, -1);
      I = this;
      this.preview.visibleWhen(() -> this.type.is("Config"));
      this.showJump.visibleWhen(() -> this.type.is("Config") && this.preview.get());
      this.bonzo.visibleWhen(() -> this.type.is("Config"));
      this.phases.visibleWhen(() -> this.type.is("Config") && this.preview.get());
      this.phaseColor.visibleWhen(() -> this.type.is("Config") && this.preview.get() && this.phases.get());
      this.simSpeed.visibleWhen(() -> this.type.is("Config") && this.preview.get());
      this.groundColor.visibleWhen(() -> this.type.is("Config"));
      this.airColor.visibleWhen(() -> this.type.is("Config"));
      this.stopPoint.visibleWhen(() -> this.type.is("Config"));
      this.stopColor.visibleWhen(() -> this.type.is("Config") && this.stopPoint.get());
      this.color.visibleWhen(() -> !this.type.is("Config"));
      this.width.visibleWhen(() -> this.type.is("Line") || this.type.is("Config"));
      this.size.visibleWhen(() -> !this.type.is("Line"));
      this.fill.visibleWhen(() -> this.type.is("Config") || this.type.is("Boxes"));
      this.fillAlpha.visibleWhen(() -> this.fill.get() && (this.type.is("Config") || this.type.is("Boxes")));
      this.freezeState.visibleWhen(() -> this.type.is("Config"));
      this.freezeKey.visibleWhen(() -> this.type.is("Config") && this.freezeState.get());
      this.forwardKey.visibleWhen(() -> this.type.is("Config") && this.freezeState.get());
      this.backKey.visibleWhen(() -> this.type.is("Config") && this.freezeState.get());
   }

   @Override
   protected void onEnable() {
      this.samples.clear();
      this.thaw();
      this.stale = true;
   }

   @Override
   protected void onDisable() {
      this.samples.clear();
      this.thaw();
      if (this.trailBatch != null) {
         this.trailBatch.release();
      }

      if (this.trailBatchOnTop != null) {
         this.trailBatchOnTop.release();
      }

      if (this.simBatch != null) {
         this.simBatch.release();
         this.simBatchOnTop.release();
      }

      this.sim = null;
      this.speedServer = null;
      this.stale = true;
      this.simStale = true;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.samples.clear();
      this.thaw();
      this.sim = null;
      this.speedServer = null;
      this.stale = true;
      this.simStale = true;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         TrailLook look = this.look();
         if (!look.equals(this.trailLook)) {
            this.trailLook = look;
            this.stale = true;
            this.simStale = true;
         }

         this.tickTrail(player);
         this.simulate(player, look);
      }
   }

   private void tickTrail(LocalPlayer player) {
      if (this.frozen) {
         if (this.recordLive) {
            this.recordLive = false;
            this.record(player, true);
            this.cursor = this.samples.size() - 1;
            this.hold = this.sample(this.cursor).foot();
            this.stale = true;
         }

         if (this.liveSteps > 0 && this.cursor == this.samples.size() - 1 && this.liveReady()) {
            this.liveSteps--;
            this.living = true;
            Sample from = this.sample(this.cursor);
            player.absSnapTo(this.hold.x, this.hold.y, this.hold.z);
            player.setDeltaMovement(from.velocity());
            player.setOnGround(from.onGround());
            this.lastPositionPackets = Setbacks.total;
         } else {
            this.pin(player);
         }
      } else {
         this.record(player, false);
      }
   }

   private void record(LocalPlayer player, boolean always) {
      Vec3 foot = player.position();
      Vec3 at = this.eyeLevel.get() ? new Vec3(player.getX(), player.getEyeY(), player.getZ()) : foot;
      boolean sawPacket = Setbacks.total != this.lastPositionPackets;
      this.lastPositionPackets = Setbacks.total;
      if (always || !this.movingOnly.get() || this.samples.isEmpty() || !(((Sample)this.samples.peekLast()).at().distanceToSqr(at) < 1.0E-6)) {
         Sample previous = (Sample)this.samples.peekLast();
         boolean jumped = previous != null && P3Geometry.discontinuous(previous.foot().distanceTo(foot), sawPacket);
         this.samples
            .addLast(new Sample(at, player.onGround(), foot, P3Align.restingPoint(player).add(0.0, at.y - foot.y, 0.0), jumped, player.getDeltaMovement()));
         this.appended++;

         while (this.samples.size() > (int)this.length.get()) {
            this.samples.removeFirst();
            this.dropped++;
         }

         if (this.cursor >= this.samples.size()) {
            this.cursor = this.samples.size() - 1;
         }
      }
   }

   @EventHandler
   private void onTickEnd(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null) {
         if (this.type.is("Config") && this.freezeState.get()) {
            boolean blocked = minecraft.screen != null;
            long handle = minecraft.getWindow().handle();
            boolean freezeDown = !blocked && down(handle, this.freezeKey.get());
            if (freezeDown && !this.freezeHeld) {
               this.toggleFreeze(player);
            }

            this.freezeHeld = freezeDown;
            boolean forwardDown = !blocked && down(handle, this.forwardKey.get());
            this.forwardHeldTicks = forwardDown ? this.forwardHeldTicks + 1 : 0;
            if (forwardDown && (!this.forwardHeld || this.forwardHeldTicks > 8)) {
               this.stepForward(player);
            }

            this.forwardHeld = forwardDown;
            boolean backDown = !blocked && down(handle, this.backKey.get());
            this.backHeldTicks = backDown ? this.backHeldTicks + 1 : 0;
            if (backDown && (!this.backHeld || this.backHeldTicks > 8)) {
               this.liveSteps = 0;
               this.step(player, -1);
            }

            this.backHeld = backDown;
            if (this.living) {
               this.living = false;
               this.recordLive = true;
            } else if (this.frozen) {
               this.pin(player);
            }
         } else {
            this.thaw();
         }
      }
   }

   private void stepForward(LocalPlayer player) {
      if (this.frozen && !this.samples.isEmpty()) {
         if (this.cursor < this.samples.size() - 1) {
            this.step(player, 1);
         } else {
            this.liveSteps = 1;
         }
      }
   }

   private boolean liveReady() {
      if (this.syncedAt < 0) {
         return true;
      } else if (Setbacks.total == this.syncedAt && ++this.syncWait <= 20) {
         return false;
      } else {
         this.syncedAt = -1;
         return true;
      }
   }

   private void syncServer(LocalPlayer player, Vec3 at) {
      Minecraft minecraft = Minecraft.getInstance();
      if (benchSyncServer && minecraft.hasSingleplayerServer() && minecraft.getSingleplayerServer() != null) {
         IntegratedServer server = minecraft.getSingleplayerServer();
         UUID id = player.getUUID();
         float yaw = player.getYRot();
         float pitch = player.getXRot();
         this.syncedAt = Setbacks.total;
         this.syncWait = 0;
         server.execute(() -> {
            ServerPlayer owner = server.getPlayerList().getPlayer(id);
            if (owner != null) {
               owner.connection.teleport(at.x, at.y, at.z, yaw, pitch);
            }
         });
      }
   }

   private void simulate(LocalPlayer player, TrailLook look) {
      Result result = null;
      boolean config = look.type().equals("Config");
      if (config && look.bonzo() && BonzoHelperModule.isStaff(player.getMainHandItem()) && !this.frozen) {
         result = TrailSim.staffNow(
            player,
            player.position(),
            player.getDeltaMovement(),
            player.onGround(),
            player.isSprinting(),
            player.getYRot(),
            player.getXRot(),
            player.input.keyPresses,
            this.simSpeed(player),
            BonzoHelperModule.freezeDelay(),
            Staff.of(this.practiceWorld),
            40
         );
      } else if (config && look.preview()) {
         Vec3 feet = player.position();
         Vec3 velocity = player.getDeltaMovement();
         boolean onGround = player.onGround();
         if (this.frozen && this.hold != null) {
            Sample on = this.sample(this.cursor);
            feet = this.hold;
            velocity = on.velocity();
            onGround = on.onGround();
         }

         AutoP3Module p3 = AutoP3Module.I;
         List<P3Ring> rings = p3 != null && p3.isEnabled() ? p3.book().live() : List.of();
         double speed = this.simSpeed(player);
         result = TrailSim.run(
            player,
            placedWalk(player, feet, velocity, onGround, player.getYRot()),
            speed,
            rings,
            40,
            look.phases(),
            look.showJump(),
            look.bonzo() ? Staff.of(this.practiceWorld) : null
         );
      }

      if (!Objects.equals(result, this.sim)) {
         this.sim = result;
         this.simStale = true;
      }
   }

   private static Start placedWalk(LocalPlayer player, Vec3 feet, Vec3 velocity, boolean onGround, float yaw) {
      P3Action$Walk walk = new P3Action$Walk(yaw, player.getXRot(), null, null);
      return new Start(
         feet, velocity, onGround, yaw, AutoP3Module.fixesRotation(walk), AutoP3Module.strafes(walk), SilentAim.sentYaw(player), RotationUtils.wireYaw(player)
      );
   }

   private double simSpeed(LocalPlayer player) {
      MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
      if (server != this.speedServer) {
         this.speedServer = server;
         this.practiceWorld = server != null && PracticeRoom.isPracticeWorld(server);
      }

      AttributeInstance movement = this.practiceWorld ? player.getAttribute(Attributes.MOVEMENT_SPEED) : null;
      return movement != null ? movement.getBaseValue() : this.simSpeed.get() / 1000.0;
   }

   public int simSpeedStat() {
      return (int)this.simSpeed.get();
   }

   public void setSimSpeedStat(int speed) {
      this.simSpeed.set(speed);
   }

   public boolean simSpeedIsOwn() {
      MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
      return server != null && PracticeRoom.isPracticeWorld(server);
   }

   private void toggleFreeze(LocalPlayer player) {
      if (this.frozen) {
         this.thaw();
         Chat.send("trail: unfrozen");
      } else if (this.samples.isEmpty()) {
         Chat.send("trail: nothing recorded yet, run the path first");
      } else {
         this.frozen = true;
         this.cursor = this.samples.size() - 1;
         this.hold = this.sample(this.cursor).foot();
         this.stale = true;
         this.pin(player);
         this.syncServer(player, this.hold);
         Chat.send(
            "trail: frozen on node "
               + (this.cursor + 1)
               + "/"
               + this.samples.size()
               + ". "
               + KeybindSetting.label(this.backKey.get())
               + " and "
               + KeybindSetting.label(this.forwardKey.get())
               + " to step"
         );
      }
   }

   private void step(LocalPlayer player, int delta) {
      if (this.frozen && !this.samples.isEmpty()) {
         this.cursor = Mth.clamp(this.cursor + delta, 0, this.samples.size() - 1);
         this.hold = this.sample(this.cursor).foot();
         this.stale = true;
         this.pin(player);
         this.syncServer(player, this.hold);
      }
   }

   private void pin(LocalPlayer player) {
      if (this.hold != null) {
         player.setDeltaMovement(Vec3.ZERO);
         player.absSnapTo(this.hold.x, this.hold.y, this.hold.z);
         player.setOnGround(true);
         player.resetFallDistance();
      }
   }

   private void thaw() {
      this.lastPositionPackets = Setbacks.total;
      if (this.frozen) {
         this.stale = true;
      }

      this.frozen = false;
      this.cursor = -1;
      this.hold = null;
      this.freezeHeld = false;
      this.forwardHeld = false;
      this.backHeld = false;
      this.forwardHeldTicks = 0;
      this.backHeldTicks = 0;
      this.liveSteps = 0;
      this.living = false;
      this.recordLive = false;
      this.syncedAt = -1;
   }

   public void benchFreeze() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         this.toggleFreeze(player);
      }
   }

   public void benchStep(boolean forward) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         if (forward) {
            this.stepForward(player);
         } else {
            this.liveSteps = 0;
            this.step(player, -1);
         }
      }
   }

   public boolean benchFrozen() {
      return this.frozen;
   }

   public int benchCursor() {
      return this.cursor;
   }

   public List<Probe> benchSamples() {
      List<Probe> out = new ArrayList();

      for (Sample sample : this.samples) {
         out.add(new Probe(sample.foot(), sample.onGround(), sample.velocity()));
      }

      return out;
   }

   public List<SimProbe> benchSim() {
      return probes(this.sim);
   }

   public String benchSimEnd() {
      return this.sim == null ? null : this.sim.end();
   }

   public int benchSimEdge() {
      return this.sim == null ? -1 : this.sim.edge();
   }

   public List<SimProbe> benchSimJump() {
      List<SimProbe> out = new ArrayList();
      if (this.sim != null) {
         for (Tick tick : this.sim.jump()) {
            out.add(new SimProbe(tick.feet(), tick.onGround(), tick.elbow() != null));
         }
      }

      return out;
   }

   public Vec3 benchSimBurst() {
      return this.sim != null && this.sim.shot() != null ? this.sim.shot().burst() : null;
   }

   public boolean benchSimLaunched() {
      return this.sim != null && this.sim.shot() != null && this.sim.shot().launched();
   }

   public List<SimProbe> benchSimulate(Vec3 feet, Vec3 velocity, boolean onGround, float yaw, double speed, List<P3Ring> rings) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return List.of();
      } else {
         P3Action$Walk walk = new P3Action$Walk(yaw, 0.0F, null, null);
         Start start = new Start(feet, velocity, onGround, yaw, AutoP3Module.fixesRotation(walk), AutoP3Module.strafes(walk), yaw, yaw);
         return probes(TrailSim.run(player, start, speed, rings, 40, true, false, null));
      }
   }

   private static List<SimProbe> probes(Result result) {
      List<SimProbe> out = new ArrayList();
      if (result != null) {
         for (Tick tick : result.ticks()) {
            out.add(new SimProbe(tick.feet(), tick.onGround(), tick.elbow() != null));
         }
      }

      return out;
   }

   private Sample sample(int index) {
      int i = 0;

      for (Sample sample : this.samples) {
         if (i++ == index) {
            return sample;
         }
      }

      return (Sample)this.samples.peekLast();
   }

   private static boolean down(long handle, int key) {
      return key <= -100 ? GLFW.glfwGetMouseButton(handle, -key - 100) == 1 : key >= 32 && GLFW.glfwGetKey(handle, key) == 1;
   }

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      boolean overlays = Screens.worldOverlaysVisible() && !Minecraft.getInstance().options.hideGui;
      boolean trail = overlays && this.samples.size() >= 2;
      boolean ahead = overlays && this.sim != null && (this.sim.ticks().size() >= 2 || this.sim.shot() != null);
      if (RetainedPass.ready()) {
         if (trail) {
            this.retainTrail();
         } else {
            this.showBatches(false, false);
         }

         if (ahead) {
            this.retainSim();
         } else {
            this.showSim(false, false);
         }
      } else {
         this.showBatches(false, false);
         this.showSim(false, false);
         if (trail) {
            this.drawTrail();
         }

         if (ahead) {
            this.drawSim();
         }
      }
   }

   private void showSim(boolean standard, boolean onTop) {
      if (this.simBatch != null) {
         this.simBatch.show(standard);
         this.simBatchOnTop.show(onTop);
      }
   }

   private void retainSim() {
      TrailLook look = this.trailLook != null ? this.trailLook : this.look();
      boolean onTop = look.throughWalls();
      if (this.simBatch == null) {
         this.simBatch = RetainedPass.batch("trail jump", false);
         this.simBatchOnTop = RetainedPass.batch("trail jump", true);
      }

      if (this.simStale) {
         this.simStale = false;
         (onTop ? this.simBatch : this.simBatchOnTop).release();
         Vec3 first = ((Tick)this.sim.ticks().get(0)).feet();
         RetainedPass$Builder builder = (onTop ? this.simBatchOnTop : this.simBatch).begin(Math.floor(first.x), Math.floor(first.y), Math.floor(first.z));
         double lift = lift(look);
         List<Tick> ticks = this.sim.ticks();

         for (int i = 1; i < ticks.size(); i++) {
            Tick from = (Tick)ticks.get(i - 1);
            Tick tick = (Tick)ticks.get(i);
            Vec3 a = from.feet().add(0.0, lift, 0.0);
            Vec3 b = tick.feet().add(0.0, lift, 0.0);
            int argb = tick.onGround() ? -1 : -4210753;
            GlowLineGizmo.retain(builder, a, b, WorldRender.fade(argb, 0.55F), (float)look.width(), 0.0F, 0.0F, 0.0F);
            if (look.showJump() && i == this.sim.edge()) {
               double half = look.size() * 0.9;
               builder.cuboid(
                  b.x - half,
                  b.y - half,
                  b.z - half,
                  b.x + half,
                  b.y + half,
                  b.z + half,
                  argb,
                  3.0F,
                  look.fill() ? WorldRender.fade(argb, (float)look.fillAlpha()) : 0
               );
            } else {
               builder.point(b, argb, (float)look.size());
            }

            if (look.phases() && tick.elbow() != null) {
               Vec3 elbow = tick.elbow().add(0.0, lift, 0.0);
               GlowLineGizmo.retain(builder, a, elbow, look.phaseColor(), (float)look.width(), 0.0F, 0.0F, 0.0F);
               GlowLineGizmo.retain(builder, elbow, b, look.phaseColor(), (float)look.width(), 0.0F, 0.0F, 0.0F);
               builder.point(elbow, look.phaseColor(), (float)look.size() * 1.4F);
            }
         }

         List<Tick> jump = this.sim.jump();

         for (int i = 1; i < jump.size(); i++) {
            Vec3 ax = ((Tick)jump.get(i - 1)).feet().add(0.0, lift, 0.0);
            Vec3 bx = ((Tick)jump.get(i)).feet().add(0.0, lift, 0.0);
            int argbx = ((Tick)jump.get(i)).onGround() ? -1 : -4210753;
            GlowLineGizmo.retain(builder, ax, bx, WorldRender.fade(argbx, 0.55F), (float)look.width(), 0.0F, 0.0F, 0.0F);
            builder.point(bx, argbx, (float)look.size());
         }

         Shot shot = this.sim.shot();
         if (shot != null) {
            List<Vec3> path = shot.path();

            for (int i = 1; i < path.size(); i++) {
               GlowLineGizmo.retain(builder, (Vec3)path.get(i - 1), (Vec3)path.get(i), WorldRender.fade(-24822, 0.7F), (float)look.width(), 0.0F, 0.0F, 0.0F);
            }

            if (shot.burst() != null) {
               int argbx = shot.launched() ? -24822 : -47814;
               Vec3 c = shot.burst();
               double half = look.size() * 1.6;
               builder.cuboid(
                  c.x - half,
                  c.y - half,
                  c.z - half,
                  c.x + half,
                  c.y + half,
                  c.z + half,
                  argbx,
                  3.0F,
                  look.fill() ? WorldRender.fade(argbx, (float)look.fillAlpha()) : 0
               );
            }
         }

         builder.commit();
      }

      this.showSim(!onTop, onTop);
   }

   private void drawSim() {
      TrailLook look = this.trailLook != null ? this.trailLook : this.look();
      double lift = lift(look);
      List<Tick> ticks = this.sim.ticks();

      for (int i = 1; i < ticks.size(); i++) {
         Tick tick = (Tick)ticks.get(i);
         Vec3 a = ((Tick)ticks.get(i - 1)).feet().add(0.0, lift, 0.0);
         Vec3 b = tick.feet().add(0.0, lift, 0.0);
         int argb = tick.onGround() ? -1 : -4210753;
         this.keep(GlowLineGizmo.solid(a, b, WorldRender.fade(argb, 0.55F), (float)look.width()));
         if (look.showJump() && i == this.sim.edge()) {
            double half = look.size() * 0.9;
            AABB box = new AABB(b.x - half, b.y - half, b.z - half, b.x + half, b.y + half, b.z + half);
            this.keep(
               Gizmos.cuboid(
                  box, look.fill() ? GizmoStyle.strokeAndFill(argb, 3.0F, WorldRender.fade(argb, (float)look.fillAlpha())) : GizmoStyle.stroke(argb, 3.0F)
               )
            );
         } else {
            this.keep(Gizmos.point(b, argb, (float)look.size()));
         }

         if (look.phases() && tick.elbow() != null) {
            Vec3 elbow = tick.elbow().add(0.0, lift, 0.0);
            this.keep(GlowLineGizmo.solid(a, elbow, look.phaseColor(), (float)look.width()));
            this.keep(GlowLineGizmo.solid(elbow, b, look.phaseColor(), (float)look.width()));
            this.keep(Gizmos.point(elbow, look.phaseColor(), (float)look.size() * 1.4F));
         }
      }

      List<Tick> jump = this.sim.jump();

      for (int i = 1; i < jump.size(); i++) {
         Vec3 ax = ((Tick)jump.get(i - 1)).feet().add(0.0, lift, 0.0);
         Vec3 bx = ((Tick)jump.get(i)).feet().add(0.0, lift, 0.0);
         int argbx = ((Tick)jump.get(i)).onGround() ? -1 : -4210753;
         this.keep(GlowLineGizmo.solid(ax, bx, WorldRender.fade(argbx, 0.55F), (float)look.width()));
         this.keep(Gizmos.point(bx, argbx, (float)look.size()));
      }

      Shot shot = this.sim.shot();
      if (shot != null) {
         List<Vec3> path = shot.path();

         for (int i = 1; i < path.size(); i++) {
            this.keep(GlowLineGizmo.solid((Vec3)path.get(i - 1), (Vec3)path.get(i), WorldRender.fade(-24822, 0.7F), (float)look.width()));
         }

         if (shot.burst() != null) {
            int argbx = shot.launched() ? -24822 : -47814;
            Vec3 c = shot.burst();
            double half = look.size() * 1.6;
            AABB box = new AABB(c.x - half, c.y - half, c.z - half, c.x + half, c.y + half, c.z + half);
            this.keep(
               Gizmos.cuboid(
                  box, look.fill() ? GizmoStyle.strokeAndFill(argbx, 3.0F, WorldRender.fade(argbx, (float)look.fillAlpha())) : GizmoStyle.stroke(argbx, 3.0F)
               )
            );
         }
      }
   }

   private static double lift(TrailLook look) {
      LocalPlayer player = Minecraft.getInstance().player;
      return look.eyeLevel() && player != null ? player.getEyeHeight() : 0.0;
   }

   private void showBatches(boolean standard, boolean onTop) {
      if (this.trailBatch != null) {
         this.trailBatch.show(standard);
      }

      if (this.trailBatchOnTop != null) {
         this.trailBatchOnTop.show(onTop);
      }
   }

   private void retainTrail() {
      TrailLook look = this.trailLook != null ? this.trailLook : this.look();
      boolean onTop = look.throughWalls();
      if (this.trailBatch == null) {
         this.trailBatch = RetainedPass.batch("trail", false);
         this.trailBatchOnTop = RetainedPass.batch("trail", true);
      }

      RetainedPass$Batch batch = onTop ? this.trailBatchOnTop : this.trailBatch;
      int count = this.samples.size();
      int every = look.fade() ? Math.max(1, count / 32) : Integer.MAX_VALUE;
      boolean whole = this.stale
         || this.appended >= count
         || this.dropped >= this.builtMarks.size()
         || this.appended > 0 && this.sinceFull + this.appended > every;
      if (whole) {
         this.stale = false;
         this.appended = 0;
         this.dropped = 0;
         this.sinceFull = 0;
         this.builtMarks.clear();
         (onTop ? this.trailBatch : this.trailBatchOnTop).release();
         Vec3 first = ((Sample)this.samples.peekFirst()).at();
         RetainedPass$Builder builder = batch.begin(Math.floor(first.x), Math.floor(first.y), Math.floor(first.z));
         Sample[] list = (Sample[])this.samples.toArray(new Sample[0]);

         for (int i = 0; i < list.length; i++) {
            this.writeSample(builder, list, i, look);
            if (i + 1 < list.length) {
               this.writeSegment(builder, list, i + 1, look);
            }

            this.builtMarks.addLast(builder.mark());
         }

         builder.commit();
      } else if (this.appended > 0 || this.dropped > 0) {
         if (this.appended > 0) {
            Sample[] list = (Sample[])this.samples.toArray(new Sample[0]);
            RetainedPass$Builder builder = batch.resume();

            for (int i = list.length - this.appended; i < list.length; i++) {
               this.writeSegment(builder, list, i, look);
               this.writeSample(builder, list, i, look);
            }

            builder.commit();
            this.sinceFull = this.sinceFull + this.appended;
            this.appended = 0;
         }

         int[] through;
         for (through = null; this.dropped > 0; this.dropped--) {
            through = (int[])this.builtMarks.pollFirst();
         }

         if (through != null) {
            batch.hide(through);
         }
      }

      this.showBatches(!onTop, onTop);
   }

   private void writeSample(RetainedPass$Builder builder, Sample[] list, int i, TrailLook look) {
      Sample sample = list[i];
      boolean picked = this.frozen && i == this.cursor;
      float strength = strength(i, list.length, picked, look);
      int argb = WorldRender.fade(colorFor(sample, look), strength);
      String var9 = look.type();
      switch (var9) {
         case "Line":
            break;
         case "Dots":
            builder.point(sample.at(), argb, (float)look.size());
            break;
         default:
            if (look.type().equals("Config") && look.stopPoint()) {
               builder.point(sample.rest(), WorldRender.fade(look.stopColor(), strength), (float)look.size() * (picked ? 1.8F : 1.0F));
            }

            double half = look.size() / 2.0 * (picked ? 1.8 : 1.0);
            Vec3 at = sample.at();
            builder.cuboid(
               at.x - half,
               at.y - half,
               at.z - half,
               at.x + half,
               at.y + half,
               at.z + half,
               argb,
               picked ? 3.0F : 1.5F,
               look.fill() ? WorldRender.fade(argb, (float)look.fillAlpha()) : 0
            );
      }
   }

   private void writeSegment(RetainedPass$Builder builder, Sample[] list, int i, TrailLook look) {
      if (i != 0) {
         Sample sample = list[i];
         boolean line = look.type().equals("Line");
         if (line || look.type().equals("Config") && !sample.jumped()) {
            float strength = strength(i, list.length, this.frozen && i == this.cursor, look);
            int argb = WorldRender.fade(colorFor(sample, look), strength);
            GlowLineGizmo.retain(builder, list[i - 1].at(), sample.at(), line ? argb : WorldRender.fade(argb, 0.55F), (float)look.width(), 0.0F, 0.0F, 0.0F);
         }
      }
   }

   private static float strength(int i, int count, boolean picked, TrailLook look) {
      return !picked && look.fade() ? 0.25F + 0.75F * ((i + 1.0F) / count) : 1.0F;
   }

   private static int colorFor(Sample sample, TrailLook look) {
      if (!look.type().equals("Config")) {
         return look.color();
      } else {
         return sample.onGround() ? look.groundColor() : look.airColor();
      }
   }

   private void drawTrail() {
      String kind = this.type.get();
      Sample[] list = (Sample[])this.samples.toArray(new Sample[0]);
      WorldRender$View view = WorldRender.camera();
      Sample previous = null;

      for (int i = 0; i < list.length; i++) {
         Sample sample = list[i];
         if (view != null && !inView(view, sample, previous)) {
            previous = sample;
         } else {
            boolean picked = this.frozen && i == this.cursor;
            float strength = !picked && this.fade.get() ? 0.25F + 0.75F * ((i + 1.0F) / list.length) : 1.0F;
            int argb = WorldRender.fade(this.colorFor(sample), strength);
            switch (kind) {
               case "Line":
                  if (previous != null) {
                     this.keep(GlowLineGizmo.solid(previous.at(), sample.at(), argb, (float)this.width.get()));
                  }
                  break;
               case "Dots":
                  this.keep(Gizmos.point(sample.at(), argb, (float)this.size.get()));
                  break;
               default:
                  if (this.type.is("Config") && previous != null && !sample.jumped()) {
                     this.keep(GlowLineGizmo.solid(previous.at(), sample.at(), WorldRender.fade(argb, 0.55F), (float)this.width.get()));
                  }

                  if (this.type.is("Config") && this.stopPoint.get()) {
                     this.keep(Gizmos.point(sample.rest(), WorldRender.fade(this.stopColor.argb(), strength), (float)this.size.get() * (picked ? 1.8F : 1.0F)));
                  }

                  double half = this.size.get() / 2.0 * (picked ? 1.8 : 1.0);
                  float stroke = picked ? 3.0F : 1.5F;
                  AABB box = new AABB(
                     sample.at().x - half, sample.at().y - half, sample.at().z - half, sample.at().x + half, sample.at().y + half, sample.at().z + half
                  );
                  GizmoStyle style = this.fill.get()
                     ? GizmoStyle.strokeAndFill(argb, stroke, WorldRender.fade(argb, (float)this.fillAlpha.get()))
                     : GizmoStyle.stroke(argb, stroke);
                  this.keep(Gizmos.cuboid(box, style));
            }

            previous = sample;
         }
      }
   }

   private static boolean inView(WorldRender$View view, Sample sample, Sample previous) {
      Vec3 at = sample.at();
      Vec3 from = previous == null ? at : previous.at();
      Vec3 rest = sample.rest() == null ? at : sample.rest();
      double minX = Math.min(at.x, Math.min(from.x, rest.x));
      double minY = Math.min(at.y, Math.min(from.y, rest.y));
      double minZ = Math.min(at.z, Math.min(from.z, rest.z));
      double maxX = Math.max(at.x, Math.max(from.x, rest.x));
      double maxY = Math.max(at.y, Math.max(from.y, rest.y));
      double maxZ = Math.max(at.z, Math.max(from.z, rest.z));
      return WorldRender.inView(view, new Vec3(minX, minY, minZ), new Vec3(maxX, maxY, maxZ), 1.0);
   }

   private int colorFor(Sample sample) {
      if (!this.type.is("Config")) {
         return this.color.argb();
      } else {
         return sample.onGround() ? this.groundColor.argb() : this.airColor.argb();
      }
   }

   private void keep(GizmoProperties gizmo) {
      if (this.throughWalls.get()) {
         gizmo.setAlwaysOnTop();
      }
   }
}
