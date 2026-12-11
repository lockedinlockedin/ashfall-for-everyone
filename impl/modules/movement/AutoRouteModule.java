package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.autoroute.Bats;
import com.notmeower.client.autoroute.Chains;
import com.notmeower.client.autoroute.PathPreview;
import com.notmeower.client.autoroute.PickupTracker;
import com.notmeower.client.autoroute.Settle;
import com.notmeower.client.autoroute.Stance;
import com.notmeower.client.autoroute.StasisTrigger;
import com.notmeower.client.autoroute.StasisTrigger.Grab;
import com.notmeower.client.autoroute.api.Step;
import com.notmeower.client.autoroute.api.StepContext;
import com.notmeower.client.autoroute.ring.PlacedRing;
import com.notmeower.client.autoroute.ring.Ring;
import com.notmeower.client.autoroute.ring.RingRunner;
import com.notmeower.client.autoroute.route.RouteBook;
import com.notmeower.client.autoroute.route.RouteEditor;
import com.notmeower.client.autoroute.route.RouteLog;
import com.notmeower.client.autoroute.route.RouteStore;
import com.notmeower.client.autoroute.route.RouteWatch;
import com.notmeower.client.autoroute.steps.BreakAction;
import com.notmeower.client.autoroute.steps.BreakAction$Destroy;
import com.notmeower.client.autoroute.steps.EtherwarpAction;
import com.notmeower.client.autoroute.steps.UseItemAction;
import com.notmeower.client.autoroute.steps.WaitBat;
import com.notmeower.client.autoroute.steps.WaitInteract;
import com.notmeower.client.autoroute.steps.WaitMessage;
import com.notmeower.client.autoroute.steps.WaitSecrets;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.WarpTrace;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.etherpath.PathfinderWarps;
import com.notmeower.client.etherpath.RouteRunner;
import com.notmeower.client.etherpath.graph.GraphCache;
import com.notmeower.client.gui.DungeonMapOverlay;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.api.SecretCount;
import com.notmeower.client.impl.dungeon.api.SecretSignals;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.impl.utils.SilentSwap;
import com.notmeower.client.impl.utils.StasisHold;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.impl.utils.VanillaClick;
import com.notmeower.client.impl.utils.WatchCamera;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.FrameRings;
import com.notmeower.client.render.threed.GlowLineGizmo;
import com.notmeower.client.render.threed.RetainedPass;
import com.notmeower.client.render.threed.RetainedPass$Batch;
import com.notmeower.client.render.threed.RetainedPass$Builder;
import com.notmeower.client.render.threed.RingGizmo;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.regex.Pattern;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Vector3fc;
import org.lwjgl.glfw.GLFW;

public class AutoRouteModule extends Module {
   public static final String DEBUG = "autoroute";
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final float RING_THICKNESS = 2.0F;
   private static final float RING_FILL = 0.18F;
   private static final double RING_HEIGHT = 0.08;
   private static final float RING_RADIUS = 0.5F;
   private static final float RING_STROKE = 5.0F;
   private static final float ROUTE_LINE_WIDTH = 4.0F;
   public static AutoRouteModule I;
   private BooleanSetting centerOnly = this.register(
      new BooleanSetting("Center only", false).describe("Only fires a ring when you are standing on the middle of its block.")
   );
   private KeybindSetting forceKey = this.register(
      new KeybindSetting("Force run", KeybindSetting.mouseCode(0)).describe("Runs the ring you're standing on right now, without waiting.")
   );
   private KeybindSetting findStartKey = this.register(
      new KeybindSetting("Find Start Node", 257).describe("Takes you to the start ring of the room you are in. Does nothing in a room without one.")
   );
   private boolean findStartPressed;
   private StringSetting configName = this.register(
      new StringSetting("Config", "").describe("Which named set of routes is in use. Type a new name to start a blank one.")
   );
   private boolean forceHeld;
   private BooleanSetting fastWarps = this.register(
      new BooleanSetting("Fast teleports", true).describe("Sends several teleports at once instead of one at a time.")
   );
   private NumberSetting warpsPerTick = this.register(
      new NumberSetting("Teleports per tick", 1.0, 1.0, 10.0, 1.0).describe("How many teleports can be sent at once.")
   );
   private ModeSetting zeroTick = this.register(
      new ModeSetting("0T", "0T 1", "Off", "0T 1").describe("Sends a group of teleports together in one tick instead of one at a time.")
   );
   private BooleanSetting breakSplit = this.register(
      new BooleanSetting("0T break nodes", false).describe("Breaks blocks in groups too. Off, it breaks one block at a time.")
   );
   private BooleanSetting noVisualSneak = this.register(
      new BooleanSetting("No Visual Sneak", false).describe("Hides your crouch while a route warps. You still crouch, it just isn't shown.")
   );
   private StringSetting destroyItem = this.register(
      new StringSetting("Destroy item", "Dungeonbreaker").describe("What to hold when a ring has to break something.")
   );
   private BooleanSetting watchCamera = this.register(
      new BooleanSetting("Watch Camera", false)
         .describe("In third person, while the route plays, the camera stays put behind you and the mouse moves it around, so you watch yourself do the route.")
   );
   private final WatchCamera watch = new WatchCamera();
   private BooleanSetting showRings = this.register(
      new BooleanSetting("Show rings", true).describe("Draws the rings you have placed so you can see the route.")
   );
   private BooleanSetting evilMode = this.register(
      new BooleanSetting("Evil mode", false)
         .describe("Hides the lines between rings and draws every ring as a plain white circle, with the start ring in green.")
   );
   private static final int EVIL_RING_COLOUR = -1;
   private static final int EVIL_START_COLOUR = -11141291;
   private ModeSetting lineStyle = this.register(
      new ModeSetting("Line style", "Solid", "Solid", "Conveyor")
         .describe("Solid draws a plain line between rings. Conveyor animates it in the direction of travel.")
   );
   private NumberSetting dashSpeed = this.register(new NumberSetting("Conveyor speed", 6.0, 0.5, 24.0, 0.5, "b/s").describe("How fast that animation runs."));
   private NumberSetting dashLength = this.register(new NumberSetting("Dash length", 0.7, 0.1, 4.0, 0.1, "b").describe("How long each dash of the line is."));
   private NumberSetting dashGap = this.register(new NumberSetting("Dash gap", 0.6, 0.1, 4.0, 0.1, "b").describe("The space between two dashes."));
   private BooleanSetting dashPulse = this.register(new BooleanSetting("Pulsate rings", true).describe("Makes the rings pulse so they're easier to spot."));
   private ModeSetting ringStyle = this.register(
      new ModeSetting("Ring style", "Circle", "Circle", "Square", "Star")
         .describe("The shape a ring is drawn as: a circle, a rounded square, or a small star of David.")
   );
   private static final double STAR_RADIUS = 0.3;
   private BooleanSetting ringOrder = this.register(
      new BooleanSetting("Ring order", false).describe("Writes each ring's place in its room's chain and what it does, in Minecraft's font.")
   );
   private final Map<String, int[]> orderCounts = new HashMap();
   private final Map<BlockPos, StringBuilder[]> orderLabels = new LinkedHashMap();
   private static final float ORDER_SCALE = 0.35F;
   private BooleanSetting showNumbers = this.register(new BooleanSetting("Hop numbers", true).describe("Numbers each ring in the order it runs."));
   private BooleanSetting breakOutlines = this.register(
      new BooleanSetting("Break outlines", true).describe("Outlines the blocks a break ring is going to destroy.")
   );
   private RgbSetting routeColor = this.register(
      new RgbSetting("Route color", Theme.PURPLE).describe("The colour of the route line and of a ring that has not fired.")
   );
   private RgbSetting activeColor = this.register(new RgbSetting("Active ring color", Theme.GREEN).describe("The colour of the ring that is running now."));
   private RgbSetting startColor = this.register(
      new RgbSetting("Start ring color", -15797).describe("The colour of a ring you marked as the start of a chain.")
   );
   private RgbSetting stasisColor = this.register(
      new RgbSetting("Stasis block color", -4616961).describe("The colour of the stasis blocks placed along a route.")
   );
   private final RingRunner rings = new RingRunner();
   private boolean wasRunning;
   private boolean quiet;
   private boolean handlerIsOurs;
   private final RouteBook book = new RouteBook();
   private boolean loaded;
   private int loadedRings;
   private boolean selectionApplied;
   private boolean announcedConfig;
   private Room armedRoom;
   private int lastBats;
   private String stasisEdit;
   private double stasisPrevY = Double.NaN;
   private double stasisPrevClientY = Double.NaN;
   private int stasisTeleportsSeen;
   private static final double STASIS_REACH = 12.0;
   private double stasisDepth = 4.0;
   private static final double STASIS_DEPTH_MIN = 1.0;
   private static final double STASIS_DEPTH_MAX = 12.0;
   private static final int BREAK_COLOUR = -42166;
   private static final float LABEL_SIZE = 9.5F;
   private static final float SOLID_FILL = 0.5F;
   private static final int MAX_RENDER_STASIS_BLOCKS = 128;
   private static final double RENDER_DISTANCE_SQR = 4096.0;
   private final Map<Ring, AutoRouteModule.RouteVisual> routeVisuals = new IdentityHashMap();
   private String routeVisualStyle = "";
   private List<PlacedRing> visibleRouteRings = List.of();
   private long visibleRouteTick = Long.MIN_VALUE;
   private RetainedPass$Batch routeBatch;
   private boolean routeStale = true;
   private AutoRouteModule.RouteLook routeLook;
   private List<PlacedRing> retainedRings;
   private static final int EDIT_RING_COLOUR = -11702;
   private static final int EDIT_CURSOR_COLOUR = -1;
   private static final double RING_CULL_MARGIN = 1.5;
   private static final int MAX_SPARKS = 4;
   private static final int STASIS_ADD_COLOUR = -1;
   private static final int STASIS_REMOVE_COLOUR = -46518;
   private double dashTravel;
   private double dashPeriod;
   private String syncedConfig;
   private String lastLoggedStep;

   public static boolean hidesSneak() {
      AutoRouteModule module = I;
      return module != null && module.isEnabled() && module.noVisualSneak.get() && EtherwarpHandler.crouchIsOurs();
   }

   private float ringFill() {
      return this.evilMode.get() ? 0.0F : 0.18F;
   }

   public AutoRouteModule() {
      super("Auto Routes", "Executes user made routes for dungeon rooms, ,ar help for info", Category.DUNGEONS, -1, "Auto Route");
      I = this;
      this.routeColor.alias("Ring color");
      this.breakSplit.visibleWhen(() -> !this.zeroTick.is("Off")).revealedBy(this.zeroTick);
      this.dashSpeed.visibleWhen(() -> this.lineStyle.is("Conveyor"));
      this.dashLength.visibleWhen(() -> this.lineStyle.is("Conveyor"));
      this.dashGap.visibleWhen(() -> this.lineStyle.is("Conveyor"));
      this.dashPulse.visibleWhen(() -> this.lineStyle.is("Conveyor"));
   }

   public RingRunner rings() {
      return this.rings;
   }

   public RouteBook book() {
      return this.book;
   }

   public BlockPos startRingIn(Room placed) {
      this.loadOnce();
      String config = this.book.selected();
      if (config != null && placed != null && placed.located()) {
         for (Ring ring : this.book.rings(config)) {
            if (ring.start() && ring.roomRelative() && ring.room().equals(placed.data().name())) {
               PlacedRing here = ring.place(placed);
               if (here != null) {
                  return here.pos();
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public void rearm() {
      int armed = this.book.arm(this.rings);
      RouteStore.save(this.book);
      Debug.log("autoroute", "armed " + armed + " ring(s)");
   }

   private void loadOnce() {
      if (!this.loaded) {
         int loadedCount = RouteStore.load(this.book);
         if (loadedCount < 0) {
            Logger.warn(
               "autoroute: nothing loaded from "
                  + RouteStore.file()
                  + " (exists="
                  + Files.exists(RouteStore.file(), new LinkOption[0])
                  + ") — will try again on the next world"
            );
         } else {
            this.loaded = true;
            String wanted = this.configName.get() == null ? "" : this.configName.get().trim();
            if (!wanted.isEmpty() && this.book.ids().contains(wanted)) {
               this.book.select(wanted);
            }

            this.book.arm(this.rings);
            this.loadedRings = loadedCount;
         }
      }
   }

   public void refresh() {
      if (this.loaded && RouteStore.refresh(this.book)) {
         this.book.arm(this.rings);
      }
   }

   private void applySelection() {
      this.selectionApplied = true;
      this.refresh();
      String wanted = this.configName.get() == null ? "" : this.configName.get().trim();
      boolean already = wanted.equals(this.book.selected() == null ? "" : this.book.selected());
      if (!already && !wanted.isEmpty() && this.book.ids().contains(wanted)) {
         this.book.select(wanted);
         this.book.arm(this.rings);
         already = true;
      }

      if (!this.announcedConfig) {
         this.announcedConfig = true;
         Logger.info("autoroute loaded, rings=" + this.loadedRings + " setting=" + (wanted.isEmpty() ? "none" : wanted) + " selected=" + this.book.selected());
         if (wanted.isEmpty()) {
            Chat.warn("Auto Routes has no profile loaded. Use .ar profile load <name>.");
         } else if (!already) {
            Chat.warn("Auto Routes has no profile called '" + wanted + "'. Saved profiles: " + this.book.ids() + ". Load one with .ar profile load <name>.");
         }
      }
   }

   public void editStasis(String id) {
      this.stasisEdit = id;
   }

   public boolean toggleStasisEdit(String config) {
      this.editStasis(this.stasisEdit == null ? config : null);
      return this.stasisEdit != null;
   }

   public boolean editingStasis() {
      return this.stasisEdit != null;
   }

   public boolean scrollStasisDepth(double yOffset) {
      if (this.stasisEdit != null && Minecraft.getInstance().screen == null && yOffset != 0.0) {
         this.stasisDepth = Math.max(1.0, Math.min(12.0, this.stasisDepth + yOffset));
         return true;
      } else {
         return false;
      }
   }

   private void pollStasisEdit(Minecraft minecraft) {
      if (this.stasisEdit != null && minecraft.screen == null && minecraft.level != null && minecraft.player != null) {
         boolean act = false;

         while (minecraft.options.keyUse.consumeClick()) {
            act = true;
         }

         while (minecraft.options.keyAttack.consumeClick()) {
         }

         while (minecraft.options.keyPickItem.consumeClick()) {
         }

         if (act) {
            boolean[] removing = new boolean[1];
            BlockPos target = this.stasisCandidate(minecraft, removing);
            if (target != null) {
               this.book.snapshot();
               if (removing[0]) {
                  if (this.book.removeStasisBlock(target)) {
                     RouteStore.save(this.book);
                     Chat.send("stasis: removed the marker.");
                     Logger.info("stasis marker removed, at=" + target.toShortString());
                  }
               } else {
                  this.book.addStasisPoint(this.stasisEdit, List.of(target), DungeonScanner.current());
                  this.rearm();
                  RouteStore.save(this.book);
                  Chat.send("stasis: placed a marker.");
                  Logger.info("stasis marker placed, at=" + target.toShortString());
               }
            }
         }
      }
   }

   private BlockPos stasisCandidate(Minecraft minecraft, boolean[] removing) {
      Camera camera = minecraft.gameRenderer.getMainCamera();
      Vec3 from = camera.position();
      Vector3fc look = camera.forwardVector();
      Vec3 direction = new Vec3(look.x(), look.y(), look.z());
      BlockPos aimedMarker = null;
      double nearest = Double.MAX_VALUE;

      for (List<BlockPos> placedPile : this.book.placedStasis()) {
         for (BlockPos block : placedPile) {
            double[] hit = rayBox(from, direction, block);
            if (hit != null && hit[0] < nearest) {
               nearest = hit[0];
               aimedMarker = block;
            }
         }
      }

      if (aimedMarker != null) {
         removing[0] = true;
         return aimedMarker;
      } else {
         BlockPos cell = BlockPos.containing(from.add(direction.scale(this.stasisDepth)));
         removing[0] = this.book.stasisAt(cell);
         return cell;
      }
   }

   private void tickStasisPoints(Stance stance) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (StasisHold.teleports() != this.stasisTeleportsSeen) {
         this.stasisTeleportsSeen = StasisHold.teleports();
         this.stasisPrevY = Double.NaN;
         this.stasisPrevClientY = Double.NaN;
      }

      Stance client = self != null && minecraft.level != null ? Stance.of(minecraft.level, self.position()) : null;
      double sentY = stance.feet() == null ? Double.NaN : stance.feet().y;
      double clientY = client == null ? Double.NaN : client.feet().y;
      if (!StasisHold.held() && !StasisHold.suppressed() && this.stasisEdit == null && !EtherwarpHandler.isBusy() && EtherwarpHandler.settled()) {
         for (List<BlockPos> pile : this.book.placedStasis()) {
            Grab grab = StasisTrigger.grab(stance, pile, this.stasisPrevY);
            if (grab == null && client != null) {
               grab = StasisTrigger.grab(client, pile, this.stasisPrevClientY);
            }

            if (grab != null) {
               StasisHold.engageAt(grab.block(), grab.onTop());
               this.stasisPrevY = Double.NaN;
               this.stasisPrevClientY = Double.NaN;
               return;
            }
         }

         this.stasisPrevY = sentY;
         this.stasisPrevClientY = clientY;
      } else {
         this.stasisPrevY = sentY;
         this.stasisPrevClientY = clientY;
      }
   }

   public BlockPos stasisLookedAt() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         Camera camera = minecraft.gameRenderer.getMainCamera();
         Vec3 from = camera.position();
         Vector3fc look = camera.forwardVector();
         Vec3 direction = new Vec3(look.x(), look.y(), look.z());
         BlockPos aimed = null;
         double nearest = Double.MAX_VALUE;

         for (List<BlockPos> pile : this.book.placedStasis()) {
            for (BlockPos block : pile) {
               double[] hit = rayBox(from, direction, block);
               if (hit != null && hit[0] < nearest) {
                  nearest = hit[0];
                  aimed = block;
               }
            }
         }

         if (aimed == null) {
            return null;
         } else {
            BlockHitResult world = minecraft.level.clip(new ClipContext(from, from.add(direction.scale(12.0)), Block.OUTLINE, Fluid.NONE, minecraft.player));
            boolean worldFirst = world.getType() == Type.BLOCK && world.getLocation().distanceTo(from) < nearest;
            return worldFirst ? null : aimed;
         }
      } else {
         return null;
      }
   }

   private static double[] rayBox(Vec3 from, Vec3 direction, BlockPos block) {
      double[] min = new double[]{block.getX(), block.getY(), block.getZ()};
      double[] max = new double[]{block.getX() + 1.0, block.getY() + 1.0, block.getZ() + 1.0};
      double[] origin = new double[]{from.x, from.y, from.z};
      double[] step = new double[]{direction.x, direction.y, direction.z};
      double near = 0.0;
      double far = 12.0;
      int axis = -1;
      boolean negative = false;

      for (int i = 0; i < 3; i++) {
         if (Math.abs(step[i]) < 1.0E-8) {
            if (origin[i] < min[i] || origin[i] > max[i]) {
               return null;
            }
         } else {
            double first = (min[i] - origin[i]) / step[i];
            double second = (max[i] - origin[i]) / step[i];
            boolean flipped = first > second;
            if (flipped) {
               double swap = first;
               first = second;
               second = swap;
            }

            if (first > near) {
               near = first;
               axis = i;
               negative = !flipped;
            }

            far = Math.min(far, second);
            if (near > far) {
               return null;
            }
         }
      }

      if (axis < 0) {
         return null;
      } else {
         Direction face = Direction.fromAxisAndDirection(Axis.values()[axis], negative ? AxisDirection.NEGATIVE : AxisDirection.POSITIVE);
         return new double[]{near, face.ordinal()};
      }
   }

   private void pollEditClick(Minecraft minecraft, Stance stance) {
      if (RouteEditor.on() && minecraft.screen == null) {
         boolean clicked = false;

         while (minecraft.options.keyUse.consumeClick()) {
            clicked = true;
         }

         if (clicked) {
            String config = this.book.selected();
            if (config == null) {
               Chat.warn("edit mode: no profile loaded. Use .ar profile load <name>.");
            } else if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
               BlockPos block = hit.getBlockPos();
               this.book.snapshot();
               int count = this.book.toggleDestroy(config, stance.primary(), DungeonScanner.current(), block);
               if (count < 0) {
                  List<PlacedRing> nodes = this.book.destroyNodes();
                  if (nodes.isEmpty()) {
                     Chat.warn("edit mode: '" + config + "' has no break ring in this room. .ar add destroy where you want one, then come back.");
                  } else {
                     PlacedRing near = this.book.destroyNear(stance.primary());
                     Chat.warn(
                        "edit mode: no break ring here. The nearest one is at "
                           + (near == null ? "?" : near.pos().toShortString())
                           + ". Stand there to edit its blocks."
                     );
                  }
               } else {
                  this.rearm();
                  Chat.send("edit mode: this ring now breaks " + count + " block(s).");
                  Logger.info("autoroute edit toggled destroy block, block=" + block.toShortString() + " count=" + count);
               }
            }
         }
      }
   }

   private void drawEditMode(WorldRender$View view, Stance stance) {
      if (RouteEditor.on() && this.book.selected() != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
            WorldRender.box(view, new AABB(hit.getBlockPos()), WorldRender.fade(-1, 0.8F), 2.0F, 0.05F);
         }
      }
   }

   private void drawEditModeWorld(Stance stance) {
      if (RouteEditor.on()) {
         String config = this.book.selected();
         if (config != null) {
            boolean onRing = !this.book.at(stance.primary()).isEmpty();
            this.drawRing(stance.primary(), onRing ? -11702 : WorldRender.fade(-11702, 0.3F));
         }
      }
   }

   private AutoRouteModule.RouteLook look() {
      return new AutoRouteModule.RouteLook(
         this.ringStyle.is("Square"),
         this.ringStyle.is("Star"),
         this.lineStyle.is("Conveyor"),
         this.dashPulse.get(),
         this.dashLength.get(),
         this.dashGap.get(),
         this.routeColor.argb(),
         this.startColor.argb(),
         this.evilMode.get()
      );
   }

   private static Vec3[] starPoints(Vec3 centre) {
      Vec3[] points = new Vec3[6];

      for (int i = 0; i < 6; i++) {
         double angle = Math.toRadians(90 + 60 * i);
         points[i] = new Vec3(centre.x + Math.cos(angle) * 0.3, centre.y, centre.z + Math.sin(angle) * 0.3);
      }

      return points;
   }

   private static void drawStar(Vec3 centre, int argb) {
      Vec3[] p = starPoints(centre);

      for (int i = 0; i < 6; i++) {
         GlowLineGizmo.solid(p[i], p[(i + 2) % 6], argb, 4.0F);
      }
   }

   private static void retainStar(RetainedPass$Builder builder, Vec3 centre, int argb) {
      Vec3[] p = starPoints(centre);

      for (int i = 0; i < 6; i++) {
         GlowLineGizmo.retain(builder, p[i], p[(i + 2) % 6], argb, 4.0F, 0.0F, 0.0F, 0.0F);
      }
   }

   public Stance stance(LocalPlayer self, BlockGetter level) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return Stance.of(level, new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY() + 0.05, sent.ashfall$lastSentZ()));
   }

   @Override
   protected void onEnable() {
      this.loadOnce();
      this.book.arm(this.rings);
   }

   @Override
   protected void onDisable() {
      this.watch.stop();
      this.rings.stop();
      EtherwarpHandler.stop();
      EtherwarpHandler.fundSplits = false;
      TickBlink.stopFunding(AutoRouteModule.class);
      this.editStasis(null);
      RouteEditor.off();
      PathPreview.clear();
      Settle.clear();
      RouteRunner.cancel();
      GraphCache.clear();
      SilentSwap.reset();
      this.routeVisuals.clear();
      this.visibleRouteRings = List.of();
      this.visibleRouteTick = Long.MIN_VALUE;
      if (this.routeBatch != null) {
         this.routeBatch.release();
      }

      this.retainedRings = null;
      this.routeStale = true;
   }

   @EventHandler
   private void onWorldLoad(WorldEvent$Load event) {
      this.loadOnce();
      this.selectionApplied = false;
      PathPreview.clear();
      this.visibleRouteTick = Long.MIN_VALUE;
      BreakAction.forgetStubborn();
      this.book.arm(this.rings);
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      this.rings.stop();
      PickupTracker.clear();
      WarpTrace.clear();
      SecretSignals.reset();
      SecretCount.reset();
      EtherwarpHandler.stop();
      Settle.clear();
      RouteRunner.cancel();
      GraphCache.clear();
      SilentSwap.reset();
      this.routeVisuals.clear();
      this.visibleRouteRings = List.of();
      this.visibleRouteTick = Long.MIN_VALUE;
      this.lastBats = 0;
      Debug.log("autoroute", "routes disarmed (world unload)");
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         this.watch.tick(self, this.watchCamera.get(), this.rings.running() || EtherwarpHandler.isBusy() || !EtherwarpHandler.settled(), false);
         Chains.centreOnly = this.centerOnly.get();
         EtherwarpHandler.pipeline = this.fastWarps.get();
         EtherwarpHandler.perTick = (int)this.warpsPerTick.get();
         EtherwarpHandler.zeroTick = !this.zeroTick.is("Off");
         RouteLog.settings(
            "Teleports per tick="
               + (int)this.warpsPerTick.get()
               + ", 0T="
               + this.zeroTick.get()
               + ", Fast teleports="
               + this.fastWarps.get()
               + ", 0T break nodes="
               + this.breakSplit.get()
               + ", Center only="
               + this.centerOnly.get()
         );
         Chains.breakSplit = this.breakSplit.get();
         Chains.destroyItem = this.destroyItem.get();
         boolean fund = EtherwarpHandler.zeroTick && !this.rings.placed().isEmpty();
         EtherwarpHandler.fundSplits = fund;
         if (fund) {
            TickBlink.startFunding(AutoRouteModule.class);
         } else {
            TickBlink.stopFunding(AutoRouteModule.class);
         }

         Room room = DungeonScanner.current();
         if (room != this.armedRoom && !this.rings.running()) {
            this.armedRoom = room;
            this.book.arm(this.rings);
         }

         if (this.findStartPressed) {
            this.findStartPressed = false;
            this.findStart();
         }

         Settle.tick();
         if (RouteRunner.running()) {
            RouteRunner.tick();
         }

         EtherwarpHandler.tick();
         PathfinderWarps.tick();
         SilentSwap.applyPending();
         Stance stance = this.stance(self, minecraft.level);
         this.updateBats();
         if (!this.selectionApplied) {
            this.loadOnce();
            this.applySelection();
         }

         this.pollStasisEdit(minecraft);
         this.tickStasisPoints(stance);
         this.pollEditClick(minecraft, stance);
         this.rememberConfig(minecraft);
         this.pollForceRun(minecraft, stance);
         this.rings.tick(new StepContext(System.currentTimeMillis(), stance, minecraft.level));
         EtherwarpHandler.lateTick();
         SilentSwap.applyPending();
         this.report(stance);
         SilentSwap.onTick();
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String plain = LEGACY_CODE.matcher(event.getMessage()).replaceAll("");
         if (plain.startsWith("A mystical force prevents you from digging")) {
            BreakAction.refused();
         }

         WaitMessage waiting = this.rings.firstPending(WaitMessage.class);
         if (waiting != null) {
            if (waiting.offer(plain)) {
               Debug.log("autoroute", "matched \"" + waiting.needle() + "\"");
            }
         }
      }
   }

   @EventHandler
   private void onPacketSend(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundPlayerInputPacket input && (EtherwarpHandler.suppresses(input) || PathfinderWarps.suppresses(input))) {
         event.cancel();
      } else if (event.getPacket() instanceof ServerboundUseItemOnPacket used) {
         Minecraft var8 = Minecraft.getInstance();
         BlockPos usedPos = used.getHitResult().getBlockPos();
         if (var8.level != null && Secrets.isRouteSecret(var8.level.getBlockState(usedPos))) {
            SecretSignals.attempted(usedPos, var8.level.getBlockState(usedPos));
            WaitSecrets waitingSecret = this.rings.firstPending(WaitSecrets.class);
            if (waitingSecret != null) {
               waitingSecret.offer(usedPos);
            }
         }

         WaitInteract waiting = this.rings.firstPending(WaitInteract.class);
         if (waiting != null && waiting.offer(usedPos)) {
            Debug.log("autoroute", "interacted, " + waiting.outstanding() + " left");
         }
      }
   }

   private void updateBats() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && minecraft.player != null) {
         int bats = Bats.count(minecraft.level, minecraft.player);
         if (bats < this.lastBats) {
            WaitBat waiting = this.rings.firstPending(WaitBat.class);
            if (waiting != null) {
               waiting.skip();
               Debug.log("autoroute", "bat gone");
            }
         }

         this.lastBats = bats;
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (this.showRings.get() && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         ClientLevel level = Minecraft.getInstance().level;
         if (view != null && level != null) {
            boolean numbered = this.showNumbers.get() && !this.evilMode.get();
            boolean ordered = this.ringOrder.get();
            int startArgb = this.startColor.argb();
            int routeArgb = this.routeColor.argb();
            float[] point = WorldRender.pointScratch();
            Font font = Minecraft.getInstance().font;
            if (ordered) {
               this.orderCounts.clear();
               this.orderLabels.clear();
               Room here = DungeonScanner.current();
               String hereName = here == null ? null : here.data().name();

               for (PlacedRing ring : this.visibleRings()) {
                  if (hereName != null && hereName.equalsIgnoreCase(ring.source().room())) {
                     int[] count = (int[])this.orderCounts.computeIfAbsent(ring.source().room(), key -> new int[1]);
                     int index = ++count[0];
                     StringBuilder[] label = (StringBuilder[])this.orderLabels.get(ring.pos());
                     if (label == null) {
                        label = new StringBuilder[]{new StringBuilder("index: "), new StringBuilder(" type: ")};
                        this.orderLabels.put(ring.pos(), label);
                     } else {
                        label[0].append(", ");
                        label[1].append(", ");
                     }

                     label[0].append(index);
                     label[1].append(RouteStore.typeName(ring.action()));
                  }
               }

               for (Map$Entry<BlockPos, StringBuilder[]> entry : this.orderLabels.entrySet()) {
                  BlockPos at = entry.getKey();
                  WorldRender.projectInto(view, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, point);
                  if (point[2] == 1.0F) {
                     String text = entry.getValue()[0].append(entry.getValue()[1]).toString();
                     SkijaRenderer.vanillaText(text, point[0] - font.width(text) * 0.35F / 2.0F, point[1] - 9.0F * 0.35F, 0.35F, -1, true);
                  }
               }
            }

            int number = 0;

            for (PlacedRing ringx : this.visibleRings()) {
               if (numbered) {
                  number++;
                  BlockPos at = ringx.pos();
                  WorldRender.projectInto(view, at.getX() + 0.5, at.getY() + 1.1, at.getZ() + 0.5, point);
                  if (point[2] == 1.0F) {
                     WorldRender.label("ring " + number, point[0], point[1], 9.5F, ringx.start() ? startArgb : routeArgb);
                  }
               }

               this.traceBreaks(view, ringx, numbered, point);
            }

            LocalPlayer self = Minecraft.getInstance().player;
            if (self != null) {
               this.drawEditMode(view, this.stance(self, level));
            }
         }
      }
   }

   private void drawRoute(WorldRender$View view, PlacedRing ring) {
      String style = this.ringStyle.get();
      if (!style.equals(this.routeVisualStyle)) {
         this.routeVisualStyle = style;
         this.routeVisuals.clear();
      }

      AutoRouteModule.RouteVisual visual = this.routeVisual(ring);
      Vec3[] centres = visual.centres();
      Vec3[] in = visual.in();
      Vec3[] out = visual.out();
      double[] crossings = visual.crossings();
      int count = centres.length;
      boolean evil = this.evilMode.get();
      boolean square = !evil && this.ringStyle.is("Square");
      double distance = -crossings[0];

      for (int i = 0; i < count; i++) {
         Vec3 centre = centres[i];
         double crossing = crossings[i];
         if (view == null || WorldRender.inView(view, centre.x, centre.y, centre.z, 1.5)) {
            if (evil) {
               this.drawRing(centre, i == 0 && ring.start() ? -11141291 : -1, false, 0.0F, 0.0F, RingGizmo.NO_SPARKS);
            } else {
               int colour = i == 0 ? (ring.start() ? this.startColor.argb() : this.routeColor.argb()) : WorldRender.fade(this.routeColor.argb(), 0.6F);
               this.drawRing(centre, colour, square, angleFrom(centre, in[i]), angleFrom(centre, out[i]), this.sparksFor(distance, crossing));
            }
         }

         distance += crossing;
         if (i + 1 < count && !evil) {
            if (view == null || WorldRender.inView(view, out[i], in[i + 1], 1.5)) {
               this.glowLine(out[i], in[i + 1], this.routeColor.argb(), distance);
            }

            distance += out[i].distanceTo(in[i + 1]);
         }
      }
   }

   public static void offerSecretPickup() {
      AutoRouteModule module = I;
      if (module != null) {
         WaitSecrets waiting = module.rings.firstPending(WaitSecrets.class);
         if (waiting != null) {
            waiting.offerPickup();
         }
      }
   }

   private AutoRouteModule.RouteVisual routeVisual(PlacedRing ring) {
      AutoRouteModule.RouteVisual visual = (AutoRouteModule.RouteVisual)this.routeVisuals.get(ring.source());
      if (visual == null || !visual.pos().equals(ring.pos())) {
         visual = this.buildRouteVisual(ring);
         this.routeVisuals.put(ring.source(), visual);
      }

      return visual;
   }

   private AutoRouteModule.RouteVisual buildRouteVisual(PlacedRing ring) {
      List<Vec3> centres = new ArrayList();
      centres.add(centreOf(ring.pos()));

      for (Step step : List.of(ring.action())) {
         if (step instanceof UseItemAction use && use.landing() != null) {
            centres.add(centreOf(use.landing()));
         } else if (step instanceof EtherwarpAction warp && warp.landing() != null) {
            centres.add(centreOf(warp.landing()));
         }
      }

      int count = centres.size();
      boolean square = this.ringStyle.is("Square");
      Vec3[] in = new Vec3[count];
      Vec3[] out = new Vec3[count];

      for (int i = 0; i + 1 < count; i++) {
         Vec3 a = (Vec3)centres.get(i);
         Vec3 b = (Vec3)centres.get(i + 1);
         double dx = b.x - a.x;
         double dz = b.z - a.z;
         double apart = Math.sqrt(dx * dx + dz * dz);
         double rims = RingGizmo.rimDistance(0.5F, square, dx, dz) + RingGizmo.rimDistance(0.5F, square, -dx, -dz);
         if (apart <= rims + 0.05) {
            out[i] = a;
            in[i + 1] = b;
         } else {
            Vec3 p = RingGizmo.closestOnBand(a, 0.5F, square, b);
            Vec3 q = RingGizmo.closestOnBand(b, 0.5F, square, p);

            for (int bounce = 0; bounce < 3; bounce++) {
               p = RingGizmo.closestOnBand(a, 0.5F, square, q);
               q = RingGizmo.closestOnBand(b, 0.5F, square, p);
            }

            out[i] = p;
            in[i + 1] = q;
         }
      }

      if (count > 1) {
         in[0] = ((Vec3)centres.get(0)).scale(2.0).subtract(out[0]);
         out[count - 1] = ((Vec3)centres.get(count - 1)).scale(2.0).subtract(in[count - 1]);
      } else {
         in[0] = (Vec3)centres.get(0);
         out[0] = (Vec3)centres.get(0);
      }

      double[] crossings = new double[count];

      for (int ix = 0; ix < count; ix++) {
         crossings[ix] = in[ix].distanceTo(out[ix]);
      }

      return new AutoRouteModule.RouteVisual(ring.pos(), (Vec3[])centres.toArray(Vec3[]::new), in, out, crossings);
   }

   private static float angleFrom(Vec3 centre, Vec3 at) {
      return (float)Math.atan2(at.z - centre.z, at.x - centre.x);
   }

   private float[] sparksFor(double entryDistance, double span) {
      if (this.lineStyle.is("Conveyor") && this.dashPulse.get() && !(this.dashPeriod <= 0.0) && !(span <= 0.0)) {
         double exitDistance = entryDistance + span;
         double head = exitDistance - wrap(exitDistance - this.dashTravel, this.dashPeriod);
         float[] found = new float[4];

         int at;
         for (at = 0; head >= entryDistance && at < 4; head -= this.dashPeriod) {
            found[at++] = (float)((head - entryDistance) / span);
         }

         return at == 0 ? RingGizmo.NO_SPARKS : Arrays.copyOf(found, at);
      } else {
         return RingGizmo.NO_SPARKS;
      }
   }

   private void traceBreaks(WorldRender$View view, PlacedRing ring, boolean numbered, float[] point) {
      if (ring.action() instanceof BreakAction$Destroy destroy && !destroy.positions().isEmpty()) {
         boolean outlined = this.breakOutlines.get();
         WorldRender.blocks(view, destroy.positions(), -42166, outlined ? 2.0F : 0.0F, outlined ? 0.18F : 0.5F);
         if (numbered) {
            int index = 0;

            for (BlockPos block : destroy.positions()) {
               index++;
               WorldRender.projectInto(view, block.getX() + 0.5, block.getY() + 1.1, block.getZ() + 0.5, point);
               if (point[2] == 1.0F) {
                  WorldRender.label("break " + index, point[0], point[1], 9.5F, -42166);
               }
            }
         }
      }
   }

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.editingStasis() && minecraft.level != null && minecraft.player != null && Screens.worldOverlaysVisible()) {
         boolean[] removing = new boolean[1];
         BlockPos cell = this.stasisCandidate(minecraft, removing);
         if (cell != null) {
            int colour = removing[0] ? -46518 : -1;
            Gizmos.cuboid(cell, GizmoStyle.strokeAndFill(colour, 2.0F, WorldRender.fade(colour, 0.25F))).setAlwaysOnTop();
         }
      }

      if (PathPreview.showing() && minecraft.level != null && Screens.worldOverlaysVisible()) {
         PathPreview.render();
      }

      if (this.showRings.get() && Screens.worldOverlaysVisible() && minecraft.level != null) {
         int stasisBlocks = 0;
         int stasisArgb = this.stasisColor.argb();
         int stasisFill = WorldRender.fade(stasisArgb, 0.25F);
         Vec3 camera = minecraft.gameRenderer.getMainCamera().position();

         label83:
         for (List<BlockPos> pile : this.book.placedStasis()) {
            for (BlockPos block : pile) {
               if (!(block.getCenter().distanceToSqr(camera) > 4096.0)) {
                  Gizmos.cuboid(block, GizmoStyle.strokeAndFill(stasisArgb, 2.0F, stasisFill)).setAlwaysOnTop();
                  if (++stasisBlocks >= 128) {
                     break label83;
                  }
               }
            }
         }

         this.advanceDashes();
         List<PlacedRing> placed = this.visibleRings();
         if (RetainedPass.ready()) {
            this.retainRoutes(placed);
         } else {
            if (this.routeBatch != null) {
               this.routeBatch.show(false);
            }

            WorldRender$View view = WorldRender.camera();

            for (PlacedRing ring : placed) {
               this.drawRoute(view, ring);
            }
         }

         for (PlacedRing active : this.rings.currentRings()) {
            this.drawRing(active.pos(), this.activeColor.argb());
         }

         LocalPlayer self = minecraft.player;
         if (self != null) {
            this.drawEditModeWorld(this.stance(self, minecraft.level));
         }
      } else {
         if (this.routeBatch != null) {
            this.routeBatch.show(false);
         }
      }
   }

   private void drawRing(BlockPos pos, int argb) {
      this.drawRing(centreOf(pos), argb, this.ringStyle.is("Square"), 0.0F, 0.0F, RingGizmo.NO_SPARKS);
   }

   private void drawRing(Vec3 centre, int argb, boolean square, float entry, float exit, float[] sparks) {
      if (this.ringStyle.is("Star")) {
         drawStar(centre, argb);
      } else {
         float fill = this.ringFill();
         if (sparks.length != 0 || !FrameRings.submit(centre, 0.5F, argb, 5.0F, fill, square, true)) {
            RingGizmo.draw(centre, 0.5F, argb, 5.0F, fill, square, entry, exit, sparks);
         }
      }
   }

   private static Vec3 centreOf(BlockPos pos) {
      return new Vec3(pos.getX() + 0.5, pos.getY() + 0.08, pos.getZ() + 0.5);
   }

   private List<PlacedRing> visibleRings() {
      Minecraft minecraft = Minecraft.getInstance();
      long tick = minecraft.level == null ? Long.MIN_VALUE : minecraft.level.getGameTime();
      if (tick == this.visibleRouteTick) {
         return this.visibleRouteRings;
      } else {
         List<PlacedRing> placed = List.copyOf(this.book.placed());
         if (placed.size() != this.visibleRouteRings.size() || !samePlacements(placed, this.visibleRouteRings, this.visibleRouteRings.size())) {
            this.routeStale = true;
         }

         AutoRouteModule.RouteLook look = this.look();
         if (!look.equals(this.routeLook)) {
            this.routeLook = look;
            this.routeStale = true;
            this.retainedRings = null;
         }

         this.visibleRouteRings = placed;
         this.visibleRouteTick = tick;
         return this.visibleRouteRings;
      }
   }

   private void retainRoutes(List<PlacedRing> placed) {
      if (this.routeBatch == null) {
         this.routeBatch = RetainedPass.batch("routes", true);
      }

      if (this.routeStale) {
         this.routeStale = false;
         if (placed.isEmpty()) {
            this.routeBatch.release();
            this.retainedRings = null;
         } else {
            int held = this.retainedRings == null ? 0 : this.retainedRings.size();
            boolean grew = held > 0 && placed.size() > held && samePlacements(placed, this.retainedRings, held);
            RetainedPass$Builder builder;
            if (grew) {
               builder = this.routeBatch.resume();
            } else {
               BlockPos origin = ((PlacedRing)placed.get(0)).pos();
               builder = this.routeBatch.begin(origin.getX(), origin.getY(), origin.getZ());
               held = 0;
            }

            for (int i = held; i < placed.size(); i++) {
               this.retainRoute(builder, (PlacedRing)placed.get(i));
            }

            builder.commit();
            this.retainedRings = placed;
         }
      }

      this.routeBatch.show(!placed.isEmpty());
   }

   private static boolean samePlacements(List<PlacedRing> a, List<PlacedRing> b, int count) {
      if (b.size() == count && a.size() >= count) {
         for (int i = 0; i < count; i++) {
            PlacedRing x = (PlacedRing)a.get(i);
            PlacedRing y = (PlacedRing)b.get(i);
            if (x.source() != y.source() || !x.pos().equals(y.pos())) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private void retainRoute(RetainedPass$Builder builder, PlacedRing ring) {
      String style = this.ringStyle.get();
      if (!style.equals(this.routeVisualStyle)) {
         this.routeVisualStyle = style;
         this.routeVisuals.clear();
      }

      AutoRouteModule.RouteVisual visual = this.routeVisual(ring);
      Vec3[] centres = visual.centres();
      Vec3[] in = visual.in();
      Vec3[] out = visual.out();
      double[] crossings = visual.crossings();
      int count = centres.length;
      boolean evil = this.evilMode.get();
      boolean star = this.ringStyle.is("Star");
      boolean square = !evil && this.ringStyle.is("Square");
      boolean conveyor = this.lineStyle.is("Conveyor");
      boolean sparks = !evil && conveyor && this.dashPulse.get() && this.dashPeriod > 0.0;
      float dash = conveyor ? (float)this.dashLength.get() : 0.0F;
      float gap = conveyor ? (float)this.dashGap.get() : 0.0F;
      int routeArgb = this.routeColor.argb();
      double distance = -crossings[0];

      for (int i = 0; i < count; i++) {
         Vec3 centre = centres[i];
         double crossing = crossings[i];
         int colour = evil
            ? (i == 0 && ring.start() ? -11141291 : -1)
            : (i == 0 ? (ring.start() ? this.startColor.argb() : routeArgb) : WorldRender.fade(routeArgb, 0.6F));
         if (star) {
            retainStar(builder, centre, colour);
         } else {
            RingGizmo.retain(
               builder,
               centre,
               0.5F,
               colour,
               5.0F,
               evil ? 0.0F : 0.18F,
               square,
               evil ? 0.0F : angleFrom(centre, in[i]),
               evil ? 0.0F : angleFrom(centre, out[i]),
               (float)distance,
               sparks && crossing > 0.0 ? (float)crossing : 0.0F
            );
         }

         distance += crossing;
         if (i + 1 < count && !evil) {
            GlowLineGizmo.retain(builder, out[i], in[i + 1], routeArgb, 4.0F, dash, gap, (float)distance);
            distance += out[i].distanceTo(in[i + 1]);
         }
      }
   }

   private void glowLine(Vec3 from, Vec3 to, int argb, double travelled) {
      if (this.lineStyle.is("Conveyor")) {
         GlowLineGizmo.dashed(from, to, argb, 4.0F, (float)this.dashLength.get(), (float)this.dashGap.get(), this.dashSlideAt(travelled));
      } else {
         GlowLineGizmo.solid(from, to, argb, 4.0F);
      }
   }

   private void advanceDashes() {
      this.dashPeriod = this.dashLength.get() + this.dashGap.get();
      this.dashTravel = System.currentTimeMillis() / 1000.0 * this.dashSpeed.get();
      RetainedPass.clock(this.dashTravel, this.dashPeriod);
   }

   private float dashSlideAt(double travelled) {
      return this.dashPeriod <= 0.0 ? 0.0F : (float)wrap(this.dashTravel - travelled, this.dashPeriod);
   }

   private static double wrap(double value, double period) {
      double wrapped = value % period;
      return wrapped < 0.0 ? wrapped + period : wrapped;
   }

   public StringSetting destroyItemSetting() {
      return this.destroyItem;
   }

   public static void bindPressed(int code) {
      AutoRouteModule module = I;
      if (module != null && module.isEnabled() && module.findStartKey.isBound() && module.findStartKey.get() == code) {
         module.findStartPressed = true;
      }
   }

   private void findStart() {
      Room room = DungeonScanner.current();
      PathfinderPointsModule nav = PathfinderPointsModule.I;
      if (nav != null && room != null && this.startRingIn(room) != null) {
         Chat.send("Nav: " + nav.goToRoomStart(room.data().name()));
      }
   }

   public KeybindSetting forceKey() {
      return this.forceKey;
   }

   public static boolean swallowsClick() {
      AutoRouteModule module = I;
      Minecraft minecraft = Minecraft.getInstance();
      if (module != null
         && module.isEnabled()
         && module.stasisEdit == null
         && minecraft.player != null
         && minecraft.level != null
         && minecraft.screen == null
         && !VanillaClick.attacking()
         && module.forceKey.get() == KeybindSetting.mouseCode(0)) {
         Stance stance = module.stance(minecraft.player, minecraft.level);
         return !module.rings.at(stance.primary()).isEmpty() || !module.rings.at(stance.alternate()).isEmpty();
      } else {
         return false;
      }
   }

   public static boolean swallowsHeldAttack() {
      return swallowsClick() && I.forceKeyHeld();
   }

   public boolean forceKeyHeld() {
      Minecraft minecraft = Minecraft.getInstance();
      return this.forceKey.isBound() && held(minecraft, this.forceKey.get());
   }

   public boolean forceRunNow(Stance stance) {
      return this.rings.forceHere(new StepContext(System.currentTimeMillis(), stance));
   }

   private void pollForceRun(Minecraft minecraft, Stance stance) {
      if (this.stasisEdit != null) {
         this.forceHeld = false;
      } else if (!this.forceKey.isBound()) {
         this.forceHeld = false;
      } else {
         boolean pressed = held(minecraft, this.forceKey.get());
         int code = this.forceKey.get();
         if (minecraft.screen == null && (!DungeonMapOverlay.isOpen() || code > -100 || !DungeonMapOverlay.pressedOnRoom(-code - 100))) {
            if (pressed && !this.forceHeld) {
               this.forceHeld = true;
               if (this.rings.forceHere(new StepContext(System.currentTimeMillis(), stance))) {
                  Chat.send("Auto Route: ran the ring you're standing on.");
                  Logger.info("force run, ring=" + stance.primary().toShortString());
               } else if (this.rings.placed().isEmpty()) {
                  Logger.info("force run: no rings placed here");
               } else {
                  Logger.info("force run: no ring at " + stance.primary().toShortString() + " — " + this.nearestRingHint(stance));
               }
            } else if (!pressed) {
               this.forceHeld = false;
            }
         } else {
            this.forceHeld = pressed;
         }
      }
   }

   private void rememberConfig(Minecraft minecraft) {
      String typed = this.configName.get() == null ? "" : this.configName.get().trim();
      String live = this.book.selected();
      if (this.syncedConfig != null && !typed.equals(this.syncedConfig)) {
         if (minecraft.screen == null) {
            this.syncedConfig = typed;
            this.refresh();
            live = this.book.selected();
            if (!typed.isEmpty() && !typed.equals(live)) {
               boolean exists = this.book.ids().contains(typed);
               this.book.select(typed);
               this.rearm();
               Logger.info("autoroute config selected from the setting, config=" + typed + " new=" + !exists);
            }
         }
      } else if (live != null && !live.equals(typed)) {
         this.configName.set(live);
         this.syncedConfig = live;
         AshFallClient.config.save();
         Debug.log("autoroute", "config setting now '" + live + "'");
      } else {
         this.syncedConfig = typed;
      }
   }

   private String nearestRingHint(Stance stance) {
      BlockPos here = stance.primary();
      BlockPos nearest = null;
      double best = Double.MAX_VALUE;

      for (PlacedRing ring : this.book.placed()) {
         double distance = Math.sqrt(ring.pos().distSqr(here));
         if (distance < best) {
            best = distance;
            nearest = ring.pos();
         }
      }

      return nearest == null
         ? "no rings are placed in this room at all. .ar add warp"
         : String.format(Locale.ROOT, "the nearest ring is %s, %.1f blocks away.", nearest.toShortString(), best);
   }

   private static boolean held(Minecraft minecraft, int code) {
      long window = minecraft.getWindow().handle();
      return code <= -100 ? GLFW.glfwGetMouseButton(window, -code - 100) == 1 : GLFW.glfwGetKey(window, code) == 1;
   }

   private void report(Stance stance) {
      boolean now = this.rings.running();
      if (!EtherwarpHandler.isBusy()) {
         this.handlerIsOurs = false;
      } else if (now || RouteRunner.running()) {
         this.handlerIsOurs = true;
      } else if (this.handlerIsOurs) {
         EtherwarpHandler.cancel();
         this.handlerIsOurs = false;
      }

      if (this.wasRunning && !now) {
         RouteWatch.ringEnded();
         this.quiet = true;
      }

      this.wasRunning = now;
      if (this.quiet && !now) {
         if (!this.rings.hasNext(stance)) {
            this.quiet = false;
            Settle.endOfChain();
            Debug.log("autoroute", "idle at " + stance.primary().toShortString());
         }
      } else if (now) {
         this.quiet = false;
      }

      Step step = this.rings.currentStep();
      if (now) {
         RouteWatch.doing(step == null ? "?" : step.describe());
         RouteWatch.acted();
      }

      if (Debug.on("autoroute")) {
         String stepNow = now ? (step == null ? "?" : step.describe()) : "idle, standing on " + stance.primary().toShortString();
         if (!stepNow.equals(this.lastLoggedStep)) {
            this.lastLoggedStep = stepNow;
            Debug.log("autoroute", "step=" + stepNow);
         }
      }
   }

   private record RouteLook(boolean square, boolean star, boolean conveyor, boolean pulse, double dash, double gap, int routeArgb, int startArgb, boolean evil) {
   }

   private record RouteVisual(BlockPos pos, Vec3[] centres, Vec3[] in, Vec3[] out, double[] crossings) {
   }
}
