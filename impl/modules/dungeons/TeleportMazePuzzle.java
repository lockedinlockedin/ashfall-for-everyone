package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.TeleportMazeSolver;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class TeleportMazePuzzle extends SubModule {
   public static final String DEBUG = "tpmaze";
   private static final int WALK_TIMEOUT_TICKS = 100;
   private static final int ENTRANCE = 29;
   private static final BlockPos CHEST = new BlockPos(15, 70, 20);
   private static final BlockPos CHEST_STAND = new BlockPos(15, 69, 19);
   private static final double CHEST_RANGE = 4.5;
   private final PuzzleHand hand = new PuzzleHand("tpmaze", "teleport maze");
   private boolean chestPending;
   private int chestClickTick = -1;
   private static final int EXIT_WAIT_TICKS = 200;
   private static final int ENTRANCE_WALKS = 3;
   private static final int ENTRANCE_WAIT_TICKS = 30;
   private static final BlockPos ENTRANCE_BACK = new BlockPos(15, 69, 9);
   private static final float WALK_FACING_DEGREES = 20.0F;
   private final BooleanSetting markVisited = this.register(
      new BooleanSetting("TP Maze Show Used", true).describe("Dims the pads you have already stepped on.")
   );
   private final BooleanSetting autoLook = this.register(
      new BooleanSetting("TP Maze Auto Look", false).describe("Turns your camera toward the next pad each time you land on one.")
   );
   private final BooleanSetting autoWalk = this.register(
      new BooleanSetting("TP Maze Auto Walk", true).describe("Walks you forward onto that pad while the camera is on it.")
   );
   private static TeleportMazePuzzle walking;
   private volatile TeleportMazePuzzle.Arrival arrival;
   private final Set<Integer> visited = new HashSet();
   private final Set<Integer> correct = new HashSet();
   private int target = -1;
   private int standingOn = -1;
   private List<BlockPos> worldPads = List.of();
   private Room padsFor;
   private int walkStartedTick = -1;
   private boolean entered;
   private int entranceWalks;
   private int onEntranceSince = -1;
   private BlockPos detour;
   private static final double COAST_PER_SPEED = 2.2;
   private static final double COAST_MIN = 0.3;

   boolean exiting() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (this.chestClickTick >= 0 && self != null && self.tickCount - this.chestClickTick < 200) {
         Room room = currentRoom();
         return room != null && !inEntranceCell(room, self);
      } else {
         return false;
      }
   }

   public TeleportMazePuzzle() {
      super("Teleport Maze", true);
      this.show(this.autoWalk, this.autoLook::get);
      this.autoWalk.revealedBy(this.autoLook);
   }

   @Override
   protected void onEnable() {
      this.clear();
      walking = this;
   }

   boolean automatic() {
      return this.autoLook() && this.autoWalk();
   }

   private boolean autoLook() {
      return this.driven() || this.autoLook.get();
   }

   private boolean autoWalk() {
      return this.driven() || this.autoWalk.get();
   }

   @Override
   protected void onDisable() {
      this.clear();
      if (walking == this) {
         walking = null;
      }
   }

   private void clear() {
      this.visited.clear();
      this.correct.clear();
      this.target = -1;
      this.standingOn = -1;
      this.arrival = null;
      this.worldPads = List.of();
      this.padsFor = null;
      this.walkStartedTick = -1;
      this.detour = null;
      this.entered = false;
      this.entranceWalks = 0;
      this.onEntranceSince = -1;
      this.chestPending = false;
      this.chestClickTick = -1;
      this.hand.reset();
   }

   public int resolvedTarget() {
      return this.target;
   }

   public int resolvedStandingOn() {
      return this.standingOn;
   }

   public void scanNow() {
      this.update();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.clear();
   }

   public void boardChanged() {
      this.clear();
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPlayerPositionPacket packet) {
         if (!packet.relatives().contains(Relative.X) && !packet.relatives().contains(Relative.Y) && !packet.relatives().contains(Relative.Z)) {
            this.arrival = new TeleportMazePuzzle.Arrival(packet.change().position(), packet.change().yRot(), packet.change().xRot());
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      try {
         this.update();
      } catch (RuntimeException var3) {
         this.clear();
         PuzzleSolversModule.reportOnce("tpmaze", var3);
      }
   }

   private void update() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      Room room = currentRoom();
      if (self != null && room != null) {
         if (this.padsFor == null || !this.padsFor.sameAs(room)) {
            List<BlockPos> pads = new ArrayList(TeleportMazeSolver.PADS.size());

            for (BlockPos relative : TeleportMazeSolver.PADS) {
               pads.add(room.toWorld(relative));
            }

            this.worldPads = List.copyOf(pads);
            this.padsFor = room;
         }

         if (this.chestClickTick >= 0 && self.tickCount - this.chestClickTick < 40 && minecraft.screen instanceof AbstractContainerScreen) {
            self.closeContainer();
         }

         TeleportMazePuzzle.Arrival landed = this.arrival;
         this.arrival = null;
         if (landed != null) {
            this.onArrival(self, landed);
         }

         AABB body = self.getBoundingBox().inflate(1.0, 0.5, 1.0);
         int on = -1;

         for (int i = 0; i < this.worldPads.size(); i++) {
            if (body.intersects(new AABB((BlockPos)this.worldPads.get(i)))) {
               on = i;
               break;
            }
         }

         if (on >= 0) {
            this.visited.add(on);
         }

         this.standingOn = on;
         if (!this.entered
            && this.automatic()
            && this.walkStartedTick < 0
            && (this.target < 0 || this.target == 29)
            && inEntranceCell(room, self)
            && PuzzleStarts.ready(room)) {
            BlockPos pad = (BlockPos)this.worldPads.get(29);
            if (self.blockPosition().atY(pad.getY()).equals(pad)) {
               if (this.onEntranceSince < 0) {
                  this.onEntranceSince = self.tickCount;
               } else if (self.tickCount - this.onEntranceSince > 30 && this.entranceWalks < 3) {
                  this.entranceWalks++;
                  this.onEntranceSince = -1;
                  this.target = 29;
                  this.detour = room.toWorld(ENTRANCE_BACK);
                  float[] look = lookAt(self.position(), this.detour);
                  RotationUtils.face(self, look[0], look[1]);
                  this.walkStartedTick = self.tickCount;
                  Debug.log("tpmaze", "not sent from the entrance pad in 30 ticks; stepping off and on again, walk " + this.entranceWalks);
               }
            } else if (this.entranceWalks < 3) {
               this.entranceWalks++;
               this.onEntranceSince = -1;
               this.target = 29;
               this.detour = null;
               float[] look = lookAt(self.position(), pad);
               RotationUtils.face(self, look[0], look[1]);
               this.walkStartedTick = self.tickCount;
               Debug.log("tpmaze", "walking onto the entrance pad, walk " + this.entranceWalks);
            }
         }

         if (this.detour != null
            && this.walkStartedTick >= 0
            && this.target >= 0
            && Math.hypot(self.getX() - (this.detour.getX() + 0.5), self.getZ() - (this.detour.getZ() + 0.5)) < 0.6) {
            if (this.chestPending) {
               this.chestPending = false;
               if (this.hand.click(Minecraft.getInstance(), self, room.toWorld(CHEST), 4.5)) {
                  this.chestClickTick = self.tickCount;
                  Debug.log("tpmaze", "clicked the middle chest");
               }
            }

            this.detour = null;
            float[] look = lookAt(self.position(), (BlockPos)this.worldPads.get(this.target));
            RotationUtils.face(self, look[0], look[1]);
            this.walkStartedTick = self.tickCount;
         }

         if (this.walkingNow() && (this.automatic() || this.facingTarget(self))) {
            BlockPos toward = this.detour != null ? this.detour : (BlockPos)this.worldPads.get(this.target);
            if (Math.hypot(self.getX() - (toward.getX() + 0.5), self.getZ() - (toward.getZ() + 0.5)) > 0.6) {
               RotationUtils.faceYaw(self, lookAt(self.position(), toward)[0]);
            }
         }

         boolean overTarget = this.detour == null
            && this.target >= 0
            && this.target < this.worldPads.size()
            && self.blockPosition().atY(((BlockPos)this.worldPads.get(this.target)).getY()).equals(this.worldPads.get(this.target));
         boolean turnedAway = !this.automatic() && !this.facingTarget(self);
         if (this.walkStartedTick >= 0 && (this.target < 0 || overTarget || self.tickCount - this.walkStartedTick > 100 || turnedAway)) {
            Debug.log(
               "tpmaze",
               "walk toward pad "
                  + this.target
                  + " ends: "
                  + (this.target < 0 ? "no target" : (overTarget ? "arrived" : (turnedAway ? "camera turned away" : "timed out")))
            );
            this.walkStartedTick = -1;
         }
      } else {
         if (this.target != -1 || !this.visited.isEmpty() || this.arrival != null) {
            this.clear();
         }
      }
   }

   boolean inMaze() {
      LocalPlayer self = Minecraft.getInstance().player;
      Room room = currentRoom();
      return this.entered && self != null && room != null && !inEntranceCell(room, self);
   }

   private void onArrival(LocalPlayer self, TeleportMazePuzzle.Arrival landed) {
      Vec3 pos = landed.position();
      if (!TeleportMazeSolver.isPadLanding(pos)) {
         Debug.log("tpmaze", "teleport to " + String.format("%.2f %.2f %.2f", pos.x, pos.y, pos.z) + " is not a pad landing");
      } else {
         this.entered = true;
         AABB landing = AABB.unitCubeFromLowerCorner(pos).inflate(1.0, 0.0, 1.0);
         AABB body = self.getBoundingBox().inflate(1.0, 0.0, 1.0);
         BlockPos under = BlockPos.containing(pos);
         int exact = -1;

         for (int i = 0; i < this.worldPads.size(); i++) {
            BlockPos pad = (BlockPos)this.worldPads.get(i);
            if (pad.getX() == under.getX() && pad.getZ() == under.getZ()) {
               exact = i;
            }
         }

         int on = exact;
         if (exact >= 0) {
            this.visited.add(exact);
         }

         for (int ix = 0; ix < this.worldPads.size(); ix++) {
            AABB pad = new AABB((BlockPos)this.worldPads.get(ix));
            if (exact < 0 && landing.intersects(pad) || body.intersects(pad)) {
               this.visited.add(ix);
            }

            if (on < 0 && landing.intersects(pad)) {
               on = ix;
            }
         }

         if (this.correct.isEmpty()) {
            for (int ix = 0; ix < this.worldPads.size(); ix++) {
               this.correct.add(ix);
            }
         }

         AABB feet = self.getBoundingBox();
         this.correct
            .removeIf(
               index -> this.visited.contains(index)
                  || !TeleportMazeSolver.onArrivalRay((BlockPos)this.worldPads.get(index), pos, 1.62, landed.yaw(), landed.pitch())
                  || new AABB((BlockPos)this.worldPads.get(index)).inflate(0.5, 0.0, 0.5).intersects(feet)
            );
         if (on < 0) {
            Debug.log("tpmaze", "landed at a pad position but on no known pad");
         } else {
            this.standingOn = on;
            if (TeleportMazeSolver.isCentre(on)) {
               this.target = -1;
               this.walkStartedTick = -1;
               this.detour = null;
               Debug.log("tpmaze", "landed in the centre, maze done");
               if (on == 28 && this.automatic() && this.padsFor != null && this.chestClickTick < 0) {
                  this.target = on;
                  this.detour = this.padsFor.toWorld(CHEST_STAND);
                  this.chestPending = true;
                  float[] look = lookAt(pos, this.detour);
                  RotationUtils.face(self, look[0], look[1]);
                  this.walkStartedTick = self.tickCount;
               }
            } else {
               int chosen = TeleportMazeSolver.next(on, this.visited, this.correct, this.worldPads, pos.x, pos.z, landed.yaw());
               Debug.log(
                  "tpmaze",
                  "landed on="
                     + on
                     + " used="
                     + this.visited.size()
                     + " live="
                     + this.correct
                     + " heading="
                     + String.format("%.1f", landed.yaw())
                     + " next="
                     + chosen
               );
               this.target = chosen;
               this.walkStartedTick = -1;
               this.detour = null;
               if (chosen >= 0 && this.autoLook()) {
                  if (this.autoWalk() && chosen < 28 && blocked(Minecraft.getInstance().level, pos, (BlockPos)this.worldPads.get(chosen))) {
                     this.detour = this.cellMiddle(chosen);
                  }

                  float[] look = lookAt(pos, this.detour != null ? this.detour : (BlockPos)this.worldPads.get(chosen));
                  RotationUtils.face(self, look[0], look[1]);
                  Debug.chat("tpmaze", "looking at pad " + chosen + " (" + String.format("%.1f %.1f", look[0], look[1]) + ")");
                  if (this.autoWalk()) {
                     this.walkStartedTick = self.tickCount;
                  }
               }
            }
         }
      }
   }

   private static boolean inEntranceCell(Room room, LocalPlayer self) {
      BlockPos at = room.toRelative(self.blockPosition());
      return at.getX() >= 12 && at.getX() <= 18 && at.getZ() <= 13;
   }

   private BlockPos cellMiddle(int pad) {
      int group = pad / 4 * 4;
      int x = 0;
      int z = 0;

      for (int i = group; i < group + 4; i++) {
         x += ((BlockPos)this.worldPads.get(i)).getX();
         z += ((BlockPos)this.worldPads.get(i)).getZ();
      }

      return new BlockPos(Math.floorDiv(x, 4), ((BlockPos)this.worldPads.get(pad)).getY(), Math.floorDiv(z, 4));
   }

   private static boolean blocked(ClientLevel level, Vec3 from, BlockPos pad) {
      if (level == null) {
         return false;
      } else {
         double dx = pad.getX() + 0.5 - from.x;
         double dz = pad.getZ() + 0.5 - from.z;
         int steps = (int)Math.ceil(Math.hypot(dx, dz) / 0.25);

         for (int i = 1; i < steps; i++) {
            double t = (double)i / steps;
            BlockPos feet = BlockPos.containing(from.x + dx * t, pad.getY(), from.z + dz * t);
            if (!feet.equals(pad)) {
               BlockState low = level.getBlockState(feet);
               if (!low.getCollisionShape(level, feet).isEmpty() && low.getCollisionShape(level, feet).max(Axis.Y) > 1.0) {
                  return true;
               }

               if (level.getBlockState(feet.above()).blocksMotion()) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   private static float[] lookAt(Vec3 landing, BlockPos pad) {
      Vec3 eye = landing.add(0.0, 1.62, 0.0);
      Vec3 at = new Vec3(pad.getX() + 0.5, pad.getY() + 0.8, pad.getZ() + 0.5);
      return RotationUtils.look(eye, at);
   }

   private boolean facingTarget(LocalPlayer self) {
      if (this.target >= 0 && this.target < this.worldPads.size()) {
         float[] look = RotationUtils.look(
            self.getEyePosition(), Vec3.atCenterOf((Vec3i)(this.detour != null ? this.detour : (Vec3i)this.worldPads.get(this.target)))
         );
         return Math.abs(RotationUtils.wrapDegrees(look[0] - self.getYRot())) <= 20.0F;
      } else {
         return false;
      }
   }

   private boolean walkingNow() {
      return this.walkStartedTick >= 0 && this.automatic() && this.target >= 0;
   }

   public static Input inputOverride(Input current) {
      TeleportMazePuzzle part = walking;
      if (part != null && part.walkingNow()) {
         LocalPlayer self = Minecraft.getInstance().player;
         if (self == null) {
            return null;
         } else {
            BlockPos toward = part.detour != null ? part.detour : (BlockPos)part.worldPads.get(part.target);
            double distance = Math.hypot(toward.getX() + 0.5 - self.getX(), toward.getZ() + 0.5 - self.getZ());
            double speed = self.getDeltaMovement().horizontalDistance();
            boolean forward = distance > Math.max(0.3, 2.2 * speed);
            boolean jump = forward && self.horizontalCollision && self.onGround();
            return new Input(forward, false, false, false, jump, current != null && current.shift(), false);
         }
      } else {
         return null;
      }
   }

   private static Room currentRoom() {
      Room room = DungeonScanner.current();
      return room != null && "Teleport Maze".equals(room.data().name()) ? room : null;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (Screens.worldOverlaysVisible()) {
         Room room = currentRoom();
         WorldRender$View view = WorldRender.camera();
         if (room != null && view != null) {
            for (int i = 0; i < TeleportMazeSolver.PADS.size(); i++) {
               if (i != this.target) {
                  boolean used = this.visited.contains(i);
                  if (!used || this.markVisited.get()) {
                     int colour = used ? 1435011208 : (this.correct.contains(i) ? -2007629825 : 1728053247);
                     WorldRender.blocks(view, List.of(room.toWorld((BlockPos)TeleportMazeSolver.PADS.get(i))), colour, 1.5F, used ? 0.05F : 0.1F);
                  }
               }
            }

            if (this.target >= 0) {
               BlockPos at = room.toWorld((BlockPos)TeleportMazeSolver.PADS.get(this.target));
               WorldRender.blocks(view, List.of(at), -11141291, 2.5F, 0.3F);
               WorldRender.label(view, "go", Vec3.atCenterOf(at).add(0.0, 0.8, 0.0), 1.0F, -11141291);
            }
         }
      }
   }

   private record Arrival(Vec3 position, float yaw, float pitch) {
   }
}
