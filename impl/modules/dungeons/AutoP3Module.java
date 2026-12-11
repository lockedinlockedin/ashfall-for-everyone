package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.autop3.P3Action;
import com.notmeower.client.autop3.P3Action$Align;
import com.notmeower.client.autop3.P3Action$Blink;
import com.notmeower.client.autop3.P3Action$Block;
import com.notmeower.client.autop3.P3Action$Bonzo;
import com.notmeower.client.autop3.P3Action$Boom;
import com.notmeower.client.autop3.P3Action$Command;
import com.notmeower.client.autop3.P3Action$Edge;
import com.notmeower.client.autop3.P3Action$Freeze;
import com.notmeower.client.autop3.P3Action$Jump;
import com.notmeower.client.autop3.P3Action$Key;
import com.notmeower.client.autop3.P3Action$Leap;
import com.notmeower.client.autop3.P3Action$Look;
import com.notmeower.client.autop3.P3Action$Say;
import com.notmeower.client.autop3.P3Action$Stop;
import com.notmeower.client.autop3.P3Action$Stopwatch;
import com.notmeower.client.autop3.P3Action$Timer;
import com.notmeower.client.autop3.P3Action$Toggle;
import com.notmeower.client.autop3.P3Action$Walk;
import com.notmeower.client.autop3.P3Align;
import com.notmeower.client.autop3.P3Blink;
import com.notmeower.client.autop3.P3Book;
import com.notmeower.client.autop3.P3Editor;
import com.notmeower.client.autop3.P3Gate;
import com.notmeower.client.autop3.P3Keys;
import com.notmeower.client.autop3.P3Ring;
import com.notmeower.client.autop3.P3Ring$Shape;
import com.notmeower.client.autop3.P3Runner;
import com.notmeower.client.autop3.P3Store;
import com.notmeower.client.autop3.P3Use;
import com.notmeower.client.autop3.P3Walk;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.gui.DungeonMapOverlay;
import com.notmeower.client.gui.P3EditOverlay;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.Setbacks;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.CgaRingGizmo;
import com.notmeower.client.render.threed.FrameRings;
import com.notmeower.client.render.threed.GlowLineGizmo;
import com.notmeower.client.render.threed.RetainedPass;
import com.notmeower.client.render.threed.RetainedPass$Batch;
import com.notmeower.client.render.threed.RetainedPass$Builder;
import com.notmeower.client.render.threed.RingGizmo;
import com.notmeower.client.render.threed.WireCylinderGizmo;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class AutoP3Module extends Module {
   public static AutoP3Module I;
   private static final float RING_STROKE = 5.0F;
   private static final float RING_FILL = 0.18F;
   private static final double RING_LIFT = 0.08;
   private static final float LEGACY_STROKE = 2.0F;
   static final int AK47_ROTATE = -16640;
   static final int AK47_MOTION = -5592406;
   private static final int AK47_WAIT = -16777046;
   private static final int AK47_COORD = -16777216;
   private static final int AK47_KEY = -1;
   private static final int AK47_COMMAND = -1;
   private static final int AK47_BLINK = -171;
   static final int AK47_FIRED = -65536;
   private static final double RENDER_DISTANCE_SQR = 9216.0;
   private final BooleanSetting showRings = this.register(new BooleanSetting("Show rings", true).describe("Shows the rings you've placed."));
   private final ModeSetting shape = this.register(
      new ModeSetting("Ring shape", "Circle", "Circle", "Square", "Hitbox", "BBG", "Ak47", "CGA")
         .alias("New ring shape")
         .describe("How rings are drawn. BBG, Ak47 and CGA match those clients, Hitbox shows the trigger area.")
   );
   private final RgbSetting ringColor = this.register(new RgbSetting("Ring color", Theme.PURPLE).describe("The colour of a ring that has not fired yet."));
   private final RgbSetting firedColor = this.register(new RgbSetting("Fired color", Theme.GREEN).describe("The colour of a ring once it has fired this run."));
   private final BooleanSetting depth = this.register(new BooleanSetting("Depth", true).describe("Lets blocks hide rings that are behind them."));
   private final BooleanSetting blinkTrail = this.register(
      new BooleanSetting("Blink trail", true).describe("Draws where each blink ring takes you, from the ring to where its recording stopped.")
   );
   private static final float BLINK_TRAIL_WIDTH = 3.0F;
   private RetainedPass$Batch trailBatch;
   private RetainedPass$Batch trailBatchOnTop;
   private long trailBuiltFrom = Long.MIN_VALUE;
   private final BooleanSetting chatMessages = this.register(new BooleanSetting("Chat Messages", false).describe("Says in chat which ring activated."));
   private final BooleanSetting stopOnSetback = this.register(
      new BooleanSetting("Stop When Moved", true).alias("Stop on setback").describe("Stops the route if the server moves you somewhere you did not walk.")
   );
   private final BooleanSetting dungeonOnly = this.register(new BooleanSetting("Catacombs only", false).describe("Only lets rings fire inside the Catacombs."));
   private final BooleanSetting rotateToPlace = this.register(
      new BooleanSetting("Rotate", true).describe("Turns you toward a block ring's spot to place the block. Off places it without turning.")
   );
   private final BooleanSetting strafe45 = this.register(
      new BooleanSetting("45 Strafe", true)
         .describe(
            "Walk rings run diagonally with the view turned 45 degrees, which is about 2% faster, jumps included. Rings can say otherwise with 45s or n45."
         )
   );
   private final BooleanSetting carryRun = this.register(
      new BooleanSetting("Keep Running After Blink", true)
         .describe(
            "After a blink, keeps holding the keys the blink was recorded with, so you run on out of it instead of slowing to a stop. Your own keys take over the moment you press one."
         )
   );
   private final BooleanSetting rotationFix = this.register(
      new BooleanSetting("Rotation Fix", true)
         .describe(
            "Walk rings cancel the slide when they turn you, so you run straight down the ring's line. Off, you face the new way and slide as your momentum carries you. Rings can say otherwise with rf or nrf."
         )
   );
   private final BooleanSetting bonzoFix = this.register(
      new BooleanSetting("Bonzo Fix", true)
         .describe("Bonzo rings stop you on the ring until the staff launches you. Off, they fire without stopping. Rings can say otherwise with bf or nbf.")
   );
   private final BooleanSetting ringInfo = this.register(
      new BooleanSetting("Ring info", false).describe("Labels every ring with its number and what it does. Handy when building a route.")
   );
   private final KeybindSetting forceRun = this.register(
      new KeybindSetting("Force run", KeybindSetting.mouseCode(0)).describe("Fires the ring you're standing on right away. Press again to end a hold early.")
   );
   private final NumberSetting infoSize = this.register(new NumberSetting("Info size", 9.5, 4.0, 24.0, 0.5).describe("How large the ring labels are drawn."));
   private final P3Book book = new P3Book();
   private final P3Runner runner = new P3Runner(this.book, this::save, this::onRingActivated);
   private String[] labels = new String[0];
   private int[] stacks = new int[0];
   private boolean loaded;
   private int lastCorrections;
   private boolean forceHeld;
   private static final float RING_THICKNESS = 2.0F;
   private static final double RING_CULL_MARGIN = 1.5;
   private static final double LABEL_CLUSTER = 1.5;
   private static final double LABEL_FADE = 28.0;
   private static final double LABEL_GONE = 44.0;
   private static final float PLATE_PAD = 3.0F;
   private static final float PLATE_RADIUS = 3.0F;
   private static final float PLATE_GAP = 2.0F;
   private static final int PLATE = -1274015724;

   public AutoP3Module() {
      super("Auto P3", "Allows you to automate movement in P3 section, ,p3 help for info", Category.DUNGEONS, -1);
      I = this;
   }

   private P3Ring$Shape shape() {
      if (this.shape.is("Hitbox")) {
         return P3Ring$Shape.HITBOX;
      } else {
         return this.shape.is("Square") ? P3Ring$Shape.SQUARE : P3Ring$Shape.CIRCLE;
      }
   }

   public P3Book book() {
      return this.book;
   }

   public boolean rotatesToPlace() {
      return this.rotateToPlace.get();
   }

   public static boolean strafes(P3Action$Walk walk) {
      return walk.strafe() != null ? walk.strafe() : I == null || I.strafe45.get();
   }

   public static boolean carriesTheRunOn() {
      return I == null || I.carryRun.get();
   }

   public static boolean fixesRotation(P3Action$Walk walk) {
      return walk.rotationFix() != null ? walk.rotationFix() : I == null || I.rotationFix.get();
   }

   public static boolean fixesBonzo(P3Action$Bonzo bonzo) {
      return bonzo.fix() != null ? bonzo.fix() : I == null || I.bonzoFix.get();
   }

   public P3Runner runner() {
      return this.runner;
   }

   public void runOverlay(List<P3Ring> rings) {
      if (!this.isEnabled()) {
         this.setEnabled(true);
      }

      this.book.overlay(rings);
      this.runner.reset();
   }

   public void clearOverlay() {
      if (this.book.overlay() != null) {
         this.runner.reset();
         this.book.overlay(null);
         this.runner.reset();
      }
   }

   public boolean save() {
      boolean saved = P3Store.save(this.book);
      this.relabel();
      return saved;
   }

   private void relabel() {
      List<P3Ring> rings = this.book.rings();
      String[] built = new String[rings.size()];
      int[] stacked = new int[built.length];

      for (int i = 0; i < built.length; i++) {
         P3Ring ring = (P3Ring)rings.get(i);
         built[i] = i + 1 + ". " + ring.label();

         for (int j = 0; j < i; j++) {
            P3Ring other = (P3Ring)rings.get(j);
            if (Math.hypot(other.centre().x - ring.centre().x, other.centre().z - ring.centre().z) <= 1.5
               && Math.abs(other.centre().y - ring.centre().y) <= 1.5) {
               stacked[i]++;
            }
         }
      }

      this.stacks = stacked;
      this.labels = built;
   }

   public void load() {
      this.loadOnce();
      if (this.loaded && P3Store.refresh(this.book)) {
         this.runner.reset();
         this.relabel();
      }
   }

   private void loadOnce() {
      if (!this.loaded) {
         int rings = P3Store.load(this.book);
         if (rings < 0) {
            Logger.warn("autop3: nothing loaded from " + P3Store.file() + " — will try again next world");
         } else {
            this.loaded = true;
            this.relabel();
         }
      }
   }

   @Override
   protected void onEnable() {
      this.loadOnce();
      this.lastCorrections = Setbacks.corrections;
      this.runner.reset();
   }

   @Override
   protected void onDisable() {
      this.runner.reset();
      this.book.overlay(null);
      P3Editor.off();
      P3Blink.cancelArmed();
      P3EditOverlay.close(true);
      TickBlink.stopFunding(this);
      if (this.trailBatch != null) {
         this.trailBatch.release();
         this.trailBatchOnTop.release();
      }

      this.trailBuiltFrom = Long.MIN_VALUE;
   }

   private boolean routeHasInstantAlign() {
      for (P3Ring ring : this.book.live()) {
         if (ring.action() instanceof P3Action$Align align && align.instant()) {
            return true;
         }
      }

      return false;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && minecraft.level != null && minecraft.getConnection() != null) {
         if (this.routeHasInstantAlign()) {
            TickBlink.startFunding(this);
         } else {
            TickBlink.stopFunding(this);
         }

         P3Ring.shape(this.shape());
         if (this.stopOnSetback.get() && Setbacks.corrections != this.lastCorrections) {
            this.lastCorrections = Setbacks.corrections;
            if (this.runner.busy() || P3Walk.holding()) {
               Chat.send("Auto P3 stopped: you were moved.");
               Logger.info("p3 stood down, reason=server moved you");
            }

            this.runner.reset();
         } else {
            this.lastCorrections = Setbacks.corrections;
            if (player.isDeadOrDying()) {
               this.runner.reset();
            } else if (this.book.overlay() == null && this.dungeonOnly.get() && !LocationUtils.isCurrentArea(Island.DUNGEON)) {
               if (this.routeHolds()) {
                  Chat.send("Auto P3 stopped: you left the dungeon.");
                  Logger.info("p3 stood down, reason=not in the dungeon");
                  this.runner.reset();
               }
            } else if (Autopilot.active()) {
               if (this.routeHolds()) {
                  Chat.send("Auto P3 stopped: the pathfinder took over.");
                  Logger.info("p3 stood down, reason=pathfinder driving");
                  this.runner.reset();
               }
            } else {
               this.pollForceRun(minecraft, player);
               this.runner.tick(player);
            }
         }
      }
   }

   private boolean routeHolds() {
      return this.runner.busy() || P3Walk.holding() || P3Align.settling() || P3Keys.anyHeld();
   }

   private void pollForceRun(Minecraft minecraft, LocalPlayer player) {
      if (this.forceRun.isBound() && !P3Editor.on()) {
         boolean pressed = held(minecraft, this.forceRun.get());
         if (minecraft.screen != null || P3EditOverlay.isOpen() || DungeonMapOverlay.isOpen()) {
            this.forceHeld = pressed;
         } else if (!pressed) {
            this.forceHeld = false;
         } else if (!this.forceHeld) {
            this.forceHeld = true;
            String forced = this.runner.force(player);
            if (forced != null) {
               Chat.send(forced);
            } else {
               Debug.chat("autop3", "force run: nothing here to force, and nothing holding you");
            }
         }
      } else {
         this.forceHeld = false;
      }
   }

   public String forceRunLabel() {
      return this.forceRun.isBound() ? this.forceRun.display() : null;
   }

   private static boolean held(Minecraft minecraft, int code) {
      if (code == -1) {
         return false;
      } else {
         long window = minecraft.getWindow().handle();
         return code <= -100 ? GLFW.glfwGetMouseButton(window, -code - 100) == 1 : code >= 32 && GLFW.glfwGetKey(window, code) == 1;
      }
   }

   @EventHandler
   private void onHandleKeybinds(HandleKeybindsEvent event) {
      this.runner.onHandleKeybinds();
   }

   @EventHandler
   private void onPostTick(ClientTickEvent event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         this.runner.recordTick(player);
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         P3Gate.onChat(event.getMessage());
      }
   }

   @EventHandler
   private void onWorldLoad(WorldEvent$Load event) {
      this.load();
      this.runner.reset();
      P3Gate.resetWorld();
      P3Use.forgetLaunches();
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      this.runner.reset();
      P3Gate.resetWorld();
      P3EditOverlay.close(false);
   }

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      this.drawRings(event);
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
   private void drawRings(Render3DEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      boolean visible = this.showRings.get() && Screens.worldOverlaysVisible() && minecraft.player != null;
      this.blinkTrails(visible && this.blinkTrail.get() && !minecraft.options.hideGui);
      if (visible) {
         boolean overlaid = this.book.overlay() != null;
         Vec3 eye = minecraft.player.position();
         P3Ring current = this.runner.current();
         P3Ring editing = P3EditOverlay.editing();
         P3Ring.shape(this.shape());
         P3Ring$Shape shape = P3Ring.shape();
         boolean bbg = this.shape.is("BBG");
         boolean ak47 = this.shape.is("Ak47");
         boolean cga = this.shape.is("CGA");
         WorldRender$View view = WorldRender.camera();

         for (P3Ring ring : this.book.live()) {
            if ((!overlaid || ring.shownInOverlay())
               && !(ring.centre().distanceToSqr(eye) > 9216.0)
               && (view == null || WorldRender.inView(view, ring.centre().x, ring.centre().y, ring.centre().z, ring.radius() * 1.5 + ring.height() + 1.5))) {
               if (bbg) {
                  Vec3 base = new Vec3(ring.centre().x, ring.centre().y + 0.11, ring.centre().z);
                  this.applyRingDepth(WireCylinderGizmo.draw(base, (float)ring.radius(), -0.01F, 10, 0.0F, this.ringColor.argb(), 2.0F));
               } else if (ak47) {
                  int colour = ring.inside() ? -65536 : ak47Colour(ring.action());
                  Vec3 base = new Vec3(ring.centre().x, ring.centre().y + 0.01, ring.centre().z);
                  this.applyRingDepth(WireCylinderGizmo.draw(base, (float)ring.radius() * 1.4F, 0.1F, 4, (float) (Math.PI / 4), colour, 2.0F));
               } else if (cga) {
                  this.applyRingDepth(CgaRingGizmo.draw(ring.centre(), (float)ring.radius(), (float)ring.height()));
               } else {
                  int argb = ring != current && ring != editing
                     ? (ring.activated() ? fade(this.firedColor.argb()) : this.ringColor.argb())
                     : this.firedColor.argb();
                  if (shape == P3Ring$Shape.HITBOX) {
                     Vec3 c = ring.centre();
                     AABB box = new AABB(
                        c.x - ring.radius(), c.y - ring.height(), c.z - ring.radius(), c.x + ring.radius(), c.y + ring.height(), c.z + ring.radius()
                     );
                     this.applyRingDepth(Gizmos.cuboid(box, GizmoStyle.strokeAndFill(argb, 2.0F, WorldRender.fade(argb, 0.18F))));
                  } else {
                     Vec3 centre = new Vec3(ring.centre().x, ring.centre().y + 0.08, ring.centre().z);
                     if (!FrameRings.submit(centre, (float)ring.radius(), argb, 5.0F, 0.18F, shape == P3Ring$Shape.SQUARE, !this.depth.get())) {
                        this.applyRingDepth(
                           RingGizmo.drawDepthTested(
                              centre, (float)ring.radius(), argb, 5.0F, 0.18F, shape == P3Ring$Shape.SQUARE, 0.0F, 0.0F, RingGizmo.NO_SPARKS
                           )
                        );
                     }
                  }
               }
            }
         }
      }
   }

   private void applyRingDepth(GizmoProperties gizmo) {
      if (!this.depth.get()) {
         gizmo.setAlwaysOnTop();
      }
   }

   private void onRingActivated(P3Ring ring) {
      if (this.chatMessages.get() && this.book.overlay() == null) {
         Chat.send(ring.label() + " activated");
      }
   }

   private static int ak47Colour(P3Action action) {
      return switch (action) {
         case P3Action$Walk ignored -> -16640;
         case P3Action$Look ignoredx -> -16640;
         case P3Action$Boom ignoredxx -> -16640;
         case P3Action$Bonzo ignoredxxx -> -16640;
         case P3Action$Block ignoredxxxx -> -16640;
         case P3Action$Stop ignoredxxxxx -> -5592406;
         case P3Action$Jump ignoredxxxxxx -> -5592406;
         case P3Action$Edge ignoredxxxxxxx -> -5592406;
         case P3Action$Freeze ignoredxxxxxxxx -> -16777046;
         case P3Action$Align ignoredxxxxxxxxx -> -16777216;
         case P3Action$Key ignoredxxxxxxxxxx -> -1;
         case P3Action$Blink ignoredxxxxxxxxxxx -> -171;
         case P3Action$Say ignoredxxxxxxxxxxxx -> -1;
         case P3Action$Command ignoredxxxxxxxxxxxxx -> -1;
         case P3Action$Leap ignoredxxxxxxxxxxxxxx -> -1;
         case P3Action$Timer ignoredxxxxxxxxxxxxxxx -> -1;
         case P3Action$Stopwatch ignoredxxxxxxxxxxxxxxxx -> -1;
         case P3Action$Toggle ignoredxxxxxxxxxxxxxxxxx -> -1;
         default -> throw new MatchException(null, null);
      };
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
   private void blinkTrails(boolean shown) {
      if (!shown) {
         this.showTrail(false, false);
      } else {
         boolean overlaid = this.book.overlay() != null;
         int argb = this.ringColor.argb();
         boolean onTop = !this.depth.get();
         if (!RetainedPass.ready()) {
            this.showTrail(false, false);

            for (P3Ring ring : this.book.live()) {
               if (!overlaid || ring.shownInOverlay()) {
                  List<Vec3> points = trailOf(ring);

                  for (int i = 1; i < points.size(); i++) {
                     GlowLineGizmo.solid((Vec3)points.get(i - 1), (Vec3)points.get(i), argb, 3.0F);
                  }
               }
            }
         } else {
            if (this.trailBatch == null) {
               this.trailBatch = RetainedPass.batch("autop3 blink trail", false);
               this.trailBatchOnTop = RetainedPass.batch("autop3 blink trail", true);
            }

            long digest = 31L * argb + (onTop ? 1 : 0);

            for (P3Ring ringx : this.book.live()) {
               if ((!overlaid || ringx.shownInOverlay()) && (ringx.action() instanceof P3Action$Blink || P3Blink.isRecordingRing(ringx))) {
                  digest = digest * 31L + System.identityHashCode(ringx.action());
                  digest = digest * 31L + ringx.centre().hashCode();
                  digest = digest * 31L + (P3Blink.isRecordingRing(ringx) ? P3Blink.recordedSoFar() + 1 : 0);
               }
            }

            if (digest != this.trailBuiltFrom) {
               this.trailBuiltFrom = digest;
               RetainedPass$Batch batch = onTop ? this.trailBatchOnTop : this.trailBatch;
               (onTop ? this.trailBatch : this.trailBatchOnTop).release();
               RetainedPass$Builder builder = null;

               for (P3Ring ringxx : this.book.live()) {
                  if (!overlaid || ringxx.shownInOverlay()) {
                     List<Vec3> points = trailOf(ringxx);

                     for (int i = 1; i < points.size(); i++) {
                        if (builder == null) {
                           Vec3 first = (Vec3)points.getFirst();
                           builder = batch.begin(Math.floor(first.x), Math.floor(first.y), Math.floor(first.z));
                        }

                        GlowLineGizmo.retain(builder, (Vec3)points.get(i - 1), (Vec3)points.get(i), argb, 3.0F, 0.0F, 0.0F, 0.0F);
                     }
                  }
               }

               if (builder == null) {
                  batch.release();
               } else {
                  builder.commit();
               }
            }

            this.showTrail(!onTop, onTop);
         }
      }
   }

   private void showTrail(boolean standard, boolean onTop) {
      if (this.trailBatch != null) {
         this.trailBatch.show(standard);
         this.trailBatchOnTop.show(onTop);
      }
   }

   private static List<Vec3> trailOf(P3Ring ring) {
      if (P3Blink.isRecordingRing(ring)) {
         List<Vec3> recorded = P3Blink.recordingPath();
         if (recorded.isEmpty()) {
            return List.of();
         } else {
            List<Vec3> points = new ArrayList(recorded.size() + 1);
            points.add(ring.centre());
            points.addAll(recorded);
            return points;
         }
      } else if (ring.action() instanceof P3Action$Blink blink && !blink.path().isEmpty()) {
         List<Vec3> points = new ArrayList(blink.path().size() + 1);
         points.add(ring.centre());

         for (Vec3 offset : blink.path()) {
            points.add(ring.centre().add(offset));
         }

         return points;
      } else {
         return List.of();
      }
   }

   @EventHandler
   private void onWorldOverlay(WorldOverlayEvent event) {
      this.drawRingLabels(event);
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
   private void drawRingLabels(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.ringInfo.get() && this.showRings.get() && Screens.worldOverlaysVisible() && minecraft.player != null && this.book.overlay() == null) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            Vec3 eye = minecraft.player.position();
            List<P3Ring> rings = this.book.rings();
            String[] names = this.labels;
            int[] stacks = this.stacks;
            if (names.length == rings.size() && stacks.length == rings.size()) {
               float size = (float)this.infoSize.get();
               float plateH = size + 6.0F;
               float[] point = WorldRender.pointScratch();
               P3Ring editing = P3EditOverlay.editing();
               int fired = fade(this.firedColor.argb());

               for (int i = 0; i < rings.size(); i++) {
                  P3Ring ring = (P3Ring)rings.get(i);
                  double away = Math.sqrt(ring.centre().distanceToSqr(eye));
                  if (!(away > 44.0)) {
                     WorldRender.projectInto(view, ring.centre().x, ring.centre().y + 0.08, ring.centre().z, point);
                     if (point[2] == 1.0F) {
                        int stacked = stacks[i];
                        float alpha = away <= 28.0 ? 1.0F : (float)(1.0 - (away - 28.0) / 16.0);
                        if (ring.activated() && ring != editing) {
                           alpha *= 0.45F;
                        }

                        String text = names[i];
                        float width = SkijaRenderer.textWidth(text, size);
                        float plateW = width + 6.0F + 3.0F;
                        float x = point[0] - plateW * 0.5F;
                        float y = point[1] - plateH * 0.5F - (plateH + 2.0F) * (stacked + 1);
                        int accent = ring == editing ? this.firedColor.argb() : (ring.activated() ? fired : this.ringColor.argb());
                        SkijaRenderer.rect(x, y, plateW, plateH, WorldRender.fade(-1274015724, alpha), 3.0F);
                        SkijaRenderer.rect(x, y, 3.0F, plateH, WorldRender.fade(accent, alpha), 3.0F);
                        SkijaRenderer.text(text, x + 6.0F, y + 3.0F, size, WorldRender.fade(-1, alpha));
                     }
                  }
               }
            }
         }
      }
   }

   private static int fade(int argb) {
      int alpha = (int)((argb >>> 24 & 0xFF) * 0.35F);
      return alpha << 24 | argb & 16777215;
   }
}
