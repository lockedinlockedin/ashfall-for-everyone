package com.notmeower.client.impl.modules.dungeons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.BlockBreakEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.HandleKeybindsEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.dungeons.EtherwarpAimbotModule.1;
import com.notmeower.client.impl.modules.dungeons.EtherwarpAimbotModule.Candidate;
import com.notmeower.client.impl.modules.skyblock.ZeroPingEtherwarpModule;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.Freelook;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SafeFiles;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.pathfind.walk.PathAim;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class EtherwarpAimbotModule extends Module {
   public static EtherwarpAimbotModule I;
   private static final String CONSTANT = "Constant";
   private static final String ADJUST = "Adjust";
   private static final String SILENT = "Silent";
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final double INSET = 0.12;
   private static final long ADJUST_GRACE_NS = 90000000L;
   private static final float MAX_DEG_PER_SEC = 720.0F;
   private static final double REARM_DISTANCE = 1.5;
   private static final long REARM_TIMEOUT_NS = 1000000000L;
   private static final double CENTRE_PULL_MIN = 0.55;
   private static final double CENTRE_PULL_MAX = 0.75;
   private static final float SETTLED_DEGREES = 0.6F;
   private static final long LANDED_IGNORE_NS = 5000000000L;
   private static final double TELEPORT_DISTANCE = 2.0;
   private static final float RETURN_DEGREES = 1.0F;
   private final KeybindSetting editKey = this.register(
      new KeybindSetting("Edit Mode", -1)
         .describe("Press to start marking blocks in the room you are in. Left click a block to mark it, right click to unmark it. Press again to stop.")
   );
   private final ModeSetting aimMode = this.register(
      new ModeSetting("Aim Mode", "Constant", "Constant", "Adjust", "Silent")
         .describe(
            "Constant pulls your crosshair onto a marked block whenever one is inside the circle. Adjust only helps while you are moving your mouse yourself. Silent aims at the block without moving your camera, and keeps you walking where you are looking."
         )
   );
   private final NumberSetting fov = this.register(
      new NumberSetting("FOV", 30.0, 1.0, 180.0, 1.0, "°").describe("How wide the circle around your crosshair is. Only marked blocks inside it are aimed at.")
   );
   private final NumberSetting smoothing = this.register(
      new NumberSetting("Smoothing", 40.0, 0.0, 100.0, 1.0, "%")
         .describe("How gently the crosshair is moved. Low snaps onto the block, high glides there like a hand would.")
   );
   private final BooleanSetting trigger = this.register(
      new BooleanSetting("Triggerbot", false)
         .describe("Etherwarps by itself once your crosshair is on a marked block, while you hold an etherwarp item and crouch.")
   );
   private final NumberSetting triggerDelay = this.register(
      new NumberSetting("Trigger Delay", 80.0, 0.0, 500.0, 10.0, "ms")
         .visibleWhen(this.trigger::get)
         .describe("How long the crosshair has to rest on a marked block before the etherwarp goes off.")
   );
   private final BooleanSetting autoCrouch = this.register(
      new BooleanSetting("Auto Crouch", false)
         .visibleWhen(this.trigger::get)
         .describe("Crouches for you when the crosshair is on a marked block, so the triggerbot etherwarps without you holding crouch.")
   );
   private final BooleanSetting drawCircle = this.register(
      new BooleanSetting("Show FOV Circle", true).describe("Draws the circle around your crosshair while you are in a dungeon room.")
   );
   private final RgbSetting circleColour = this.register(
      new RgbSetting("Circle Color", -1062010881).visibleWhen(this.drawCircle::get).describe("The color of the circle.")
   );
   private final RgbSetting markColour = this.register(new RgbSetting("Mark Color", -6140417).describe("The color marked blocks are drawn in."));
   private final Map<String, Set<BlockPos>> marks = new HashMap();
   private boolean loaded;
   private boolean editing;
   private boolean editHeld;
   private boolean wandInHand;
   private Set<BlockPos> worldMarks = Set.of();
   private Room cachedRoom;
   private int version;
   private int cachedVersion = -1;
   private long lastFrameNs;
   private float lastYaw = Float.NaN;
   private float lastPitch = Float.NaN;
   private long mouseMovedNs;
   private float yawResidual;
   private float pitchResidual;
   private BlockPos restingOn;
   private long restingSinceNs;
   private Vec3 firedFrom;
   private long firedNs;
   private boolean crouchHeld;
   private boolean firingSilently;
   private int crouchedTicks;
   private BlockPos lockPos;
   private Vec3 lockPoint;
   private boolean settled;
   private final Map<BlockPos, Long> ignoredUntil = new HashMap();
   private Vec3 lastTickPos;

   public EtherwarpAimbotModule() {
      super("Etherwarp Aimbot", "Aims and etherwarps onto blocks you mark in dungeon rooms", Category.DUNGEONS, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      this.loadOnce();
      this.cachedVersion = -1;
   }

   @Override
   protected void onDisable() {
      if (this.editing) {
         this.editing = false;
         this.save();
      }

      this.worldMarks = Set.of();
      this.cachedRoom = null;
      this.resetTurn();
      this.restingOn = null;
      this.firedFrom = null;
      this.releaseCrouch(Minecraft.getInstance());
      SilentAim.release(this);
      this.ignoredUntil.clear();
      this.lastTickPos = null;
   }

   private static Room room() {
      if (LocationUtils.isCurrentArea(Island.DUNGEON) && !LocationUtils.inDungeonBoss()) {
         Room room = DungeonScanner.current();
         return room != null && room.located() ? room : null;
      } else {
         return null;
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         this.pollEditKey(minecraft);
         this.wandInHand = EtherwarpHandler.isWand(minecraft.player.getMainHandItem());
         this.crouchedTicks = this.crouchHeld && minecraft.player.isShiftKeyDown() ? this.crouchedTicks + 1 : 0;
         this.noteLanding(minecraft.player);
         Room room = room();
         if (room == null) {
            this.worldMarks = Set.of();
            this.cachedRoom = null;
            if (this.editing) {
               this.toggleEditMode();
            }
         } else {
            if (this.cachedRoom == null || !this.cachedRoom.sameAs(room) || this.cachedVersion != this.version) {
               this.cachedRoom = room;
               this.cachedVersion = this.version;
               Set<BlockPos> relative = (Set<BlockPos>)this.marks.get(room.data().name());
               if (relative != null && !relative.isEmpty()) {
                  Set<BlockPos> world = new LinkedHashSet();

                  for (BlockPos pos : relative) {
                     world.add(room.toWorld(pos));
                  }

                  this.worldMarks = world;
               } else {
                  this.worldMarks = Set.of();
               }
            }
         }
      }
   }

   private void noteLanding(LocalPlayer player) {
      long now = System.nanoTime();
      this.ignoredUntil.values().removeIf(untilx -> untilx <= now);
      Vec3 pos = player.position();
      Vec3 last = this.lastTickPos;
      this.lastTickPos = pos;
      if (last != null && !(pos.distanceTo(last) <= 2.0) && !this.worldMarks.isEmpty()) {
         BlockPos under = BlockPos.containing(pos.x, pos.y - 0.2, pos.z);
         BlockPos landed = this.worldMarks.contains(under) ? under : (this.worldMarks.contains(under.below()) ? under.below() : null);
         if (landed != null) {
            long until = now + 5000000000L;
            Set<BlockPos> group = new HashSet();
            Deque<BlockPos> open = new ArrayDeque(List.of(landed));

            while (!open.isEmpty()) {
               BlockPos at = (BlockPos)open.poll();
               if (group.add(at)) {
                  this.ignoredUntil.put(at, until);

                  for (Direction side : Direction.values()) {
                     BlockPos next = at.relative(side);
                     if (this.worldMarks.contains(next) && !group.contains(next)) {
                        open.add(next);
                     }
                  }
               }
            }

            this.firedFrom = null;
            this.lockPos = null;
            this.settled = false;
            this.releaseCrouch(Minecraft.getInstance());
         }
      }
   }

   private boolean ignored(BlockPos pos) {
      Long until = (Long)this.ignoredUntil.get(pos);
      return until != null && until > System.nanoTime();
   }

   private void pollEditKey(Minecraft minecraft) {
      boolean pressed = this.editKey.isBound() && this.editKey.isDown(minecraft);
      boolean fresh = pressed && !this.editHeld;
      this.editHeld = pressed;
      if (fresh && minecraft.screen == null) {
         this.toggleEditMode();
      }
   }

   public void toggleEditMode() {
      if (this.editing) {
         this.editing = false;
         this.save();
         Chat.send("Etherwarp Aimbot: stopped editing.");
      } else {
         Room room = room();
         if (room == null) {
            Chat.send("Etherwarp Aimbot: stand in a dungeon room to mark blocks.");
         } else {
            this.editing = true;
            this.resetTurn();
            Chat.send("Etherwarp Aimbot: editing " + room.data().name() + ". Left click a block to mark it, right click to unmark it.");
         }
      }
   }

   public boolean editing() {
      return this.editing;
   }

   public Set<BlockPos> marksHere() {
      return this.worldMarks;
   }

   public static boolean captureAttack(Minecraft minecraft) {
      EtherwarpAimbotModule module = I;
      if (module != null && module.isEnabled() && module.editing) {
         module.edit(minecraft, true);
         return true;
      } else {
         return false;
      }
   }

   public static boolean captureUse(Minecraft minecraft) {
      EtherwarpAimbotModule module = I;
      if (module != null && module.isEnabled() && module.editing) {
         module.edit(minecraft, false);
         return true;
      } else {
         return false;
      }
   }

   public static boolean swallowsHeldAttack() {
      EtherwarpAimbotModule module = I;
      return module != null && module.isEnabled() && module.editing;
   }

   @EventHandler
   private void onBlockBreak(BlockBreakEvent event) {
      if (this.editing) {
         event.cancel();
      }
   }

   private void edit(Minecraft minecraft, boolean add) {
      Room room = room();
      if (room != null && minecraft.player != null) {
         if (minecraft.player.pick(Etherwarps.range(), 1.0F, false) instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
            BlockPos relative = room.toRelative(hit.getBlockPos());
            Set<BlockPos> roomMarks = (Set<BlockPos>)this.marks.computeIfAbsent(room.data().name(), k -> new LinkedHashSet());
            boolean changed = add ? roomMarks.add(relative) : roomMarks.remove(relative);
            if (changed) {
               this.version++;
               this.save();
            }
         }
      }
   }

   public static void onRenderFrame() {
      EtherwarpAimbotModule module = I;
      if (module != null && module.isEnabled()) {
         module.frame();
      }
   }

   private void frame() {
      long now = System.nanoTime();
      long previous = this.lastFrameNs;
      this.lastFrameNs = now;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player != null && level != null) {
         float yaw = player.getYRot();
         float pitch = player.getXRot();
         if (!Float.isNaN(this.lastYaw) && (Math.abs(yaw - this.lastYaw) > 0.001F || Math.abs(pitch - this.lastPitch) > 0.001F)) {
            this.mouseMovedNs = now;
         }

         try {
            if (this.aimMode.is("Silent")
               || this.editing
               || this.worldMarks.isEmpty()
               || minecraft.screen != null
               || Freelook.active()
               || PathAim.active()
               || !this.wandInHand
               || previous == 0L) {
               this.yawResidual = 0.0F;
               this.pitchResidual = 0.0F;
               return;
            }

            if (!this.aimMode.is("Adjust") || now - this.mouseMovedNs <= 90000000L) {
               float dt = (float)Math.min(0.1, (now - previous) / 1.0E9);
               if (dt <= 0.0F) {
                  return;
               }

               float[] target = this.target(level, cameraPos(player), yaw, pitch, yaw, pitch);
               if (target == null) {
                  return;
               }

               float[] step = this.step(yaw, pitch, target[0], target[1], dt);
               if (step != null) {
                  player.setYRot(player.getYRot() + step[0]);
                  player.setXRot(Mth.clamp(player.getXRot() + step[1], -90.0F, 90.0F));
                  player.yRotO = player.yRotO + step[0];
                  player.xRotO = Mth.clamp(player.xRotO + step[1], -90.0F, 90.0F);
               }

               return;
            }
         } finally {
            this.lastYaw = player.getYRot();
            this.lastPitch = player.getXRot();
         }
      } else {
         this.resetTurn();
      }
   }

   private float[] target(ClientLevel level, Vec3 apex, float viewYaw, float viewPitch, float aimYaw, float aimPitch) {
      Vec3 warpEye = Etherwarps.eyeAt(Minecraft.getInstance().player.position());
      BlockPos onNow = Etherwarps.hit(level, warpEye, aimYaw, aimPitch);
      boolean onMark = onNow != null && this.worldMarks.contains(onNow) && !this.ignored(onNow);
      if (!onMark) {
         this.settled = false;
      } else if (this.settled) {
         return new float[]{aimYaw, aimPitch};
      }

      Vec3 forward = Etherwarps.look(viewYaw, viewPitch);
      double halfFov = Math.toRadians(this.fov.get() / 2.0);
      double range = Etherwarps.range();
      List<Candidate> candidates = new ArrayList();

      for (BlockPos pos : this.worldMarks) {
         if (!this.ignored(pos) && !(Vec3.atCenterOf(pos).distanceTo(warpEye) > range + 1.0)) {
            AABB box = new AABB(pos).deflate(0.12);
            Vec3 point = nearestToRay(box, apex, forward);
            double angle = angleOff(apex, forward, point);
            if (angle <= halfFov) {
               candidates.add(new Candidate(pos, point, angle));
            }
         }
      }

      if (candidates.isEmpty()) {
         return null;
      } else {
         candidates.sort(Comparator.comparingDouble(Candidate::angle));
         int i = 0;

         BlockPos posx;
         Vec3 point;
         float[] look;
         while (true) {
            if (i >= Math.min(3, candidates.size())) {
               return null;
            }

            Candidate candidate = (Candidate)candidates.get(i);
            posx = candidate.pos();
            point = null;
            look = null;
            if (posx.equals(this.lockPos) && this.lockPoint != null) {
               look = RotationUtils.look(warpEye, this.lockPoint);
               if (this.worldMarks.contains(Etherwarps.hit(level, warpEye, look[0], look[1]))) {
                  point = this.lockPoint;
               }
            }

            if (point != null) {
               break;
            }

            point = this.facePoint(level, warpEye, apex, forward, posx, candidate.point());
            if (point != null) {
               look = RotationUtils.look(warpEye, point);
               break;
            }

            i++;
         }

         if (!posx.equals(this.lockPos)) {
            this.lockPos = posx;
            this.settled = false;
         }

         this.lockPoint = point;
         if (RotationUtils.angleBetween(look[0], look[1], aimYaw, aimPitch) < 0.6F) {
            this.settled = true;
         }

         return look;
      }
   }

   private Vec3 facePoint(ClientLevel level, Vec3 warpEye, Vec3 apex, Vec3 forward, BlockPos pos, Vec3 nearest) {
      double pull = 0.55 + Math.random() * 0.19999999999999996;
      Vec3 best = null;
      double bestAngle = Double.MAX_VALUE;

      for (Direction side : Direction.values()) {
         Axis axis = side.getAxis();
         double plane = side.getAxisDirection() == AxisDirection.POSITIVE ? pos.get(axis) + 1 : pos.get(axis);
         double eyeOnAxis = warpEye.get(axis);
         if (side.getAxisDirection() == AxisDirection.POSITIVE ? !(eyeOnAxis <= plane) : !(eyeOnAxis >= plane)) {
            double inside = side.getAxisDirection() == AxisDirection.POSITIVE ? -0.001 : 0.001;
            Vec3 onFace = withAxis(nearest, axis, plane + inside);
            Vec3 centre = withAxis(Vec3.atCenterOf(pos), axis, plane + inside);
            Vec3 point = onFace.lerp(centre, pull);
            double angle = angleOff(apex, forward, point);
            if (!(angle >= bestAngle)) {
               float[] look = RotationUtils.look(warpEye, point);
               if (this.worldMarks.contains(Etherwarps.hit(level, warpEye, look[0], look[1]))) {
                  best = point;
                  bestAngle = angle;
               }
            }
         }
      }

      return best;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Vec3 withAxis(Vec3 v, Axis axis, double value) {
      return switch (1.$SwitchMap$net$minecraft$core$Direction$Axis[axis.ordinal()]) {
         case 1 -> new Vec3(value, v.y, v.z);
         case 2 -> new Vec3(v.x, value, v.z);
         case 3 -> new Vec3(v.x, v.y, value);
         default -> throw new MatchException(null, null);
      };
   }

   private static double angleOff(Vec3 apex, Vec3 forward, Vec3 point) {
      Vec3 to = point.subtract(apex);
      double distance = to.length();
      return distance < 0.001 ? 0.0 : Math.acos(Mth.clamp(to.dot(forward) / distance, -1.0, 1.0));
   }

   private static Vec3 cameraPos(LocalPlayer player) {
      Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
      return camera != null ? camera : player.getEyePosition();
   }

   static Vec3 nearestToRay(AABB box, Vec3 eye, Vec3 dir) {
      Vec3 inBox = box.getCenter();

      for (int i = 0; i < 4; i++) {
         double t = Math.max(0.0, inBox.subtract(eye).dot(dir));
         Vec3 onRay = eye.add(dir.scale(t));
         inBox = new Vec3(Mth.clamp(onRay.x, box.minX, box.maxX), Mth.clamp(onRay.y, box.minY, box.maxY), Mth.clamp(onRay.z, box.minZ, box.maxZ));
      }

      return inBox;
   }

   private float[] step(float fromYaw, float fromPitch, float targetYaw, float targetPitch, float dt) {
      float gcd = RotationUtils.gcd();
      if (gcd <= 0.0F) {
         return null;
      } else {
         double rate = 40.0 * Math.pow(0.05, this.smoothing.get() / 100.0);
         float ease = (float)(1.0 - Math.exp(-rate * dt));
         float cap = 720.0F * Math.min(dt, 0.05F);
         float yawErr = RotationUtils.wrapDegrees(targetYaw - fromYaw);
         float pitchErr = targetPitch - fromPitch;
         this.yawResidual = this.yawResidual + Mth.clamp(yawErr * ease, -cap, cap);
         this.pitchResidual = this.pitchResidual + Mth.clamp(pitchErr * ease, -cap, cap);
         int nYaw = (int)(this.yawResidual / gcd);
         int nPitch = (int)(this.pitchResidual / gcd);
         this.yawResidual -= nYaw * gcd;
         this.pitchResidual -= nPitch * gcd;
         return nYaw == 0 && nPitch == 0 ? null : new float[]{nYaw * gcd, nPitch * gcd};
      }
   }

   private void resetTurn() {
      this.lockPos = null;
      this.lockPoint = null;
      this.settled = false;
      this.lastFrameNs = 0L;
      this.lastYaw = Float.NaN;
      this.lastPitch = Float.NaN;
      this.yawResidual = 0.0F;
      this.pitchResidual = 0.0F;
   }

   @EventHandler
   private void onKeybinds(HandleKeybindsEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player != null && level != null) {
         if (this.aimMode.is("Silent")) {
            this.silentStep(minecraft, player, level);
         } else if (SilentAim.heldBy(this)) {
            SilentAim.release(this);
         }

         if (this.trigger.get() && !this.editing && !this.worldMarks.isEmpty() && minecraft.screen == null && this.wandInHand) {
            long now = System.nanoTime();
            if (this.firedFrom != null) {
               if (player.position().distanceTo(this.firedFrom) < 1.5 && now - this.firedNs < 1000000000L) {
                  return;
               }

               this.firedFrom = null;
               this.releaseCrouch(minecraft);
            }

            boolean silent = SilentAim.heldBy(this);
            float yaw = silent ? SilentAim.yaw() : player.getYRot();
            float pitch = silent ? SilentAim.pitch() : player.getXRot();
            BlockPos hit = Etherwarps.hit(level, Etherwarps.eyeAt(player.position()), yaw, pitch);
            if (hit != null && this.worldMarks.contains(hit) && !this.ignored(hit) && Etherwarps.support(level, hit) != null) {
               if (!hit.equals(this.restingOn)) {
                  this.restingOn = hit;
                  this.restingSinceNs = now;
               }

               if (!player.isShiftKeyDown()) {
                  if (this.autoCrouch.get()) {
                     minecraft.options.keyShift.setDown(true);
                     this.crouchHeld = true;
                  }
               } else if (!this.crouchHeld || this.crouchedTicks >= 1) {
                  if (now - this.restingSinceNs >= (long)(this.triggerDelay.get() * 1000000.0)
                     && ((AccessorMinecraft)minecraft).ashfall$rightClickDelay() <= 0
                     && !player.isUsingItem()) {
                     this.firingSilently = silent;

                     try {
                        ZeroPingEtherwarpModule.legitClick(minecraft);
                     } finally {
                        this.firingSilently = false;
                     }

                     this.firedFrom = player.position();
                     this.firedNs = now;
                     this.restingOn = null;
                  }
               }
            } else {
               this.restingOn = null;
               this.releaseCrouch(minecraft);
            }
         } else {
            this.restingOn = null;
            this.releaseCrouch(minecraft);
         }
      }
   }

   public static boolean airClick() {
      EtherwarpAimbotModule module = I;
      return module != null && module.firingSilently;
   }

   private void silentStep(Minecraft minecraft, LocalPlayer player, ClientLevel level) {
      boolean held = SilentAim.heldBy(this);
      if (held || !SilentAim.active()) {
         float cameraYaw = player.getYRot();
         float cameraPitch = player.getXRot();
         float fromYaw = held ? SilentAim.yaw() : cameraYaw;
         float fromPitch = held ? SilentAim.pitch() : cameraPitch;
         boolean live = !this.editing && !this.worldMarks.isEmpty() && minecraft.screen == null && this.wandInHand && !PathAim.active();
         float[] target = live ? this.target(level, cameraPos(player), cameraYaw, cameraPitch, fromYaw, fromPitch) : null;
         if (target == null) {
            if (!held) {
               return;
            }

            if (RotationUtils.angleBetween(fromYaw, fromPitch, cameraYaw, cameraPitch) < 1.0F) {
               SilentAim.release(this);
               this.yawResidual = 0.0F;
               this.pitchResidual = 0.0F;
               return;
            }

            target = new float[]{cameraYaw, cameraPitch};
         }

         float[] step = this.step(fromYaw, fromPitch, target[0], target[1], 0.05F);
         float yaw = fromYaw + (step == null ? 0.0F : step[0]);
         float pitch = Mth.clamp(fromPitch + (step == null ? 0.0F : step[1]), -90.0F, 90.0F);
         SilentAim.setYielding(yaw, pitch, this);
      }
   }

   private void releaseCrouch(Minecraft minecraft) {
      if (this.crouchHeld) {
         KeyState.restore(minecraft, minecraft.options.keyShift, false);
         this.crouchHeld = false;
      }
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            if (this.drawCircle.get() && !this.editing && this.cachedRoom != null) {
               float[] centre = WorldRender.crosshair(view);
               SkijaRenderer.hollowCircle(centre[0], centre[1], SecretAuraModule.circleRadius(view, this.fov.get()), 1.5F, this.circleColour.argb());
            }

            if (!this.worldMarks.isEmpty()) {
               WorldRender.blocks(view, this.worldMarks, this.markColour.argb(), 2.0F, 0.3F, false, 0.06F);
            }
         }
      }
   }

   private static Path file() {
      return ConfigPaths.dungeons("EtherwarpAimbot").resolve("marks.json");
   }

   private void loadOnce() {
      if (!this.loaded) {
         this.loaded = true;
         Path file = file();
         if (Files.isRegularFile(file, new LinkOption[0])) {
            try {
               JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();

               for (Map$Entry<String, JsonElement> entry : root.entrySet()) {
                  Set<BlockPos> roomMarks = new LinkedHashSet();

                  for (JsonElement element : entry.getValue().getAsJsonArray()) {
                     JsonArray xyz = element.getAsJsonArray();
                     roomMarks.add(new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt()));
                  }

                  this.marks.put(entry.getKey(), roomMarks);
               }
            } catch (Exception var9) {
               Logger.error("etherwarp aimbot: load failed file=" + file + " error=" + var9.getMessage());
            }

            this.version++;
         }
      }
   }

   private void save() {
      JsonObject root = new JsonObject();
      this.marks.forEach((room, roomMarks) -> {
         if (!roomMarks.isEmpty()) {
            JsonArray list = new JsonArray();

            for (BlockPos pos : roomMarks) {
               JsonArray xyz = new JsonArray();
               xyz.add(pos.getX());
               xyz.add(pos.getY());
               xyz.add(pos.getZ());
               list.add(xyz);
            }

            root.add(room, list);
         }
      });

      try {
         SafeFiles.write(file(), GSON.toJson(root));
      } catch (Exception var3) {
         Logger.error("etherwarp aimbot: save failed error=" + var3.getMessage());
      }
   }
}
