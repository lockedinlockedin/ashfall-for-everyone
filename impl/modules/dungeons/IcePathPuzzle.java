package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.puzzles.SilverfishSolver;
import com.notmeower.client.impl.dungeon.puzzles.SilverfishSolver$Push;
import com.notmeower.client.impl.dungeon.puzzles.SilverfishSolver.Cell;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.pathfind.tasks.Containers;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class IcePathPuzzle extends SubModule {
   public static final String DEBUG = "icepath";
   private static final int MAZE_RADIUS = 24;
   private static final int MELEE_REPUNCH_TICKS = 20;
   private static final int SETTLE_CLIENT_TICKS = 1;
   private static final int ONLINE_SETTLE_TICKS = 4;
   private static final float CAMERA_TURN = 45.0F;
   private static final float CAMERA_ON_PUSH = 1.0F;
   private static final int SETTLE_SERVER_TICKS = 1;
   private static final int CHEST_SEARCH_RADIUS = 20;
   private static final double PUNCH_REACH = 3.0;
   private static final int BEHIND_STEPS = 3;
   private final BooleanSetting dungeonsOnly = this.register(
      new BooleanSetting("Ice Path Dungeons Only", true).describe("Only looks for the puzzle while you are in a dungeon.")
   );
   private final BooleanSetting auto = this.register(new BooleanSetting("Ice Path Auto", false).describe("Punches the silverfish along the maze for you."));
   private final BooleanSetting autoMove = this.register(
      new BooleanSetting("Ice Path Auto Move", true).describe("Warps you to the side the silverfish needs to be hit from.")
   );
   private final PuzzleHand hand = new PuzzleHand("icepath", "ice path");
   private List<BlockPos> route = List.of();
   private List<BlockPos> corners = List.of();
   private BlockPos lastFishAt;
   private SilverfishSolver$Push aimedPush;
   private int aimedAtTick = -1;
   private boolean aiming;
   private SilverfishSolver$Push lastPunched;
   private int lastPunchTick = -1;
   private long lastPunchServerTick = -1L;
   private boolean lastPunchWasBow;
   private SilverfishSolver$Push prepositionFor;
   private int prepositionWaitTick = -1;
   private long prepositionWaitServerTick = -1L;
   private Vec3 observedFishPosition;
   private int settledTicks;
   private long settledServerTick = -1L;
   private BlockPos lastShotAt;
   private Direction lastShotDirection;
   private Room activeRoom;
   private boolean finishing;
   private BlockPos chestAt;
   private BlockPos finishAt;
   private int chestClickTick = -1;
   private int chestClicks;
   private static final int CHEST_SCREEN_TICKS = 40;
   private static final int CHEST_WINDOW_TICKS = 10;
   private static final int CHEST_CLICKS = 2;
   private static final double CHEST_RANGE = 4.5;
   private SilverfishSolver$Push travellingFor;
   private static final int PREPOSITION_WAIT_TICKS = 40;
   private static final int STUCK_SHOTS = 6;
   private int stuckShots;
   private SilverfishSolver$Push stuckOn;
   private boolean stuck;

   boolean automatic() {
      return this.driven() || this.auto.get();
   }

   public IcePathPuzzle() {
      super("Ice Path", true);
      this.show(this.autoMove, this.auto::get);
      this.autoMove.revealedBy(this.auto);
   }

   @Override
   protected void onEnable() {
      this.clear();
   }

   @Override
   protected void onDisable() {
      this.clear();
      this.disarm();
   }

   public List<BlockPos> resolvedRoute() {
      return this.route;
   }

   public List<BlockPos> resolvedCorners() {
      return this.corners;
   }

   public void scanNow(BlockPos fishAt) {
      this.lastFishAt = fishAt;
      this.solve(Minecraft.getInstance().level, fishAt);
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.clear();
      this.disarm();
   }

   private void clear() {
      this.route = List.of();
      this.corners = List.of();
      this.lastFishAt = null;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null && (!this.dungeonsOnly.get() || LocationUtils.isCurrentArea(Island.DUNGEON))) {
         Room room = DungeonScanner.current();
         if (room != null && "Ice Path".equals(room.data().name())) {
            if (this.activeRoom == null || !this.activeRoom.sameAs(room)) {
               this.clear();
               this.disarm();
               this.activeRoom = room;
            }

            if (!this.automatic()) {
               this.standDown();
               this.prepositionFor = null;
               this.prepositionWaitTick = -1;
               this.prepositionWaitServerTick = -1L;
               this.lastShotAt = null;
               this.lastShotDirection = null;
            } else if (!this.finishing) {
               Silverfish fish = nearestSilverfish(level, self.position());
               if (fish == null) {
                  this.clear();
                  if (this.finalPushConfirmed(self)) {
                     this.beginFinish();
                     this.finishAtChest(minecraft, level, self, room);
                  } else {
                     this.prepositionFor = null;
                     this.prepositionWaitTick = -1;
                     this.prepositionWaitServerTick = -1L;
                     this.lastShotAt = null;
                     this.lastShotDirection = null;
                     this.standDown();
                  }
               } else {
                  BlockPos at = fish.blockPosition();
                  if (this.lastShotAt != null && !at.equals(this.lastShotAt)) {
                     int dx = at.getX() - this.lastShotAt.getX();
                     int dz = at.getZ() - this.lastShotAt.getZ();
                     int along = dx * this.lastShotDirection.getStepX() + dz * this.lastShotDirection.getStepZ();
                     if (along != 0) {
                        String result = "icepath shot result, from="
                           + this.lastShotAt.toShortString()
                           + ", now="
                           + at.toShortString()
                           + " expected="
                           + this.lastShotDirection.getName()
                           + ", along="
                           + along
                           + ", result="
                           + (along > 0 ? "correct" : "wrong-way");
                        Logger.info(result);
                        Debug.chat("icepath", result);
                        this.lastShotAt = null;
                        this.lastShotDirection = null;
                     }
                  }

                  if (!at.equals(this.lastFishAt)) {
                     this.lastFishAt = at;

                     try {
                        this.solve(level, at);
                     } catch (RuntimeException var13) {
                        this.clear();
                        PuzzleSolversModule.reportOnce("icepath", var13);
                     }
                  }

                  if (this.finalPushConfirmed(self) && !fish.blockPosition().equals(room.toWorld(pushBlock(this.lastPunched)))) {
                     this.beginFinish();
                     this.finishAtChest(minecraft, level, self, room);
                  } else {
                     try {
                        this.punchWhenReady(minecraft, level, self, fish);
                     } catch (RuntimeException var12) {
                        this.standDown();
                        PuzzleSolversModule.reportOnce("icepath", var12);
                     }
                  }
               }
            } else {
               boolean window = minecraft.screen instanceof AbstractContainerScreen || this.chestClickTick >= 0 && self.tickCount - this.chestClickTick < 10;
               if (PuzzleSolversModule.roomTicked(room) && !window) {
                  Debug.chat("icepath", "the map ticked the room, chest leg over");
                  this.endFinish();
               } else {
                  this.finishAtChest(minecraft, level, self, room);
               }
            }
         } else {
            this.clear();
            this.disarm();
            this.activeRoom = null;
         }
      } else {
         this.clear();
         this.disarm();
         this.activeRoom = null;
      }
   }

   private void punchWhenReady(Minecraft minecraft, ClientLevel level, LocalPlayer self, Silverfish fish) {
      Room room = DungeonScanner.current();
      if (room == null || !"Ice Path".equals(room.data().name()) || minecraft.gameMode == null) {
         this.standDown();
      } else if (!PuzzleStarts.ready(room)) {
         this.standDown();
      } else if (minecraft.screen == null && !self.hasContainerOpen() && !BlockInteraction.active()) {
         Integer bowSlot = Hotbar.slotOf(self, "Terminator");
         if (bowSlot == null) {
            bowSlot = Hotbar.slotOf(self, "Shortbow");
         }

         if (bowSlot != null || !self.getMainHandItem().is(ItemTags.SWORDS) && !self.getMainHandItem().is(ItemTags.AXES)) {
            PuzzleHand.pumpWarps();
            if (ServerClock.stalled()) {
               Debug.state("icepath", "punch", "the server tick stream is stalled");
               this.standDown();
            } else {
               Vec3 motion = fish.getDeltaMovement();
               boolean sliding = motion.x != 0.0 || motion.z != 0.0;
               Vec3 position = fish.position();
               if (this.observedFishPosition != null && !sliding && !(position.subtract(this.observedFishPosition).horizontalDistanceSqr() > 1.0E-6)) {
                  this.settledTicks++;
               } else {
                  this.settledTicks = 0;
                  this.settledServerTick = ServerClock.pinging() ? ServerClock.ticks() : -1L;
               }

               this.observedFishPosition = position;
               BlockPos relative = room.toRelative(fish.blockPosition());
               SilverfishSolver$Push push = SilverfishSolver.pushAt(relative.getX(), relative.getY(), relative.getZ());
               SilverfishSolver$Push online = push == null && !sliding && this.settledTicks >= 4
                  ? (this.lastPunched != null && onStopLine(relative, this.lastPunched) ? this.lastPunched : stopLineOf(relative))
                  : null;
               if (online != null) {
                  Debug.state("icepath", "punch", "the fish rests off its stop on the stop's line; pushing it on from there");
                  push = online;
                  this.prepositionFor = null;
                  this.prepositionWaitTick = -1;
                  this.prepositionWaitServerTick = -1L;
               }

               if (this.prepositionFor != null && this.autoMove.get() && self.tickCount > this.lastPunchTick) {
                  int retryTicks = Math.max(12, this.lastPunchWasBow ? bowRepunchTicks(minecraft) : 20);
                  long elapsed = ServerClock.pinging() && this.prepositionWaitServerTick >= 0L
                     ? ServerClock.ticks() - this.prepositionWaitServerTick
                     : (
                        this.prepositionWaitTick >= 0
                           ? self.tickCount - this.prepositionWaitTick
                           : (
                              ServerClock.pinging() && this.lastPunchServerTick >= 0L
                                 ? ServerClock.ticks() - this.lastPunchServerTick
                                 : self.tickCount - this.lastPunchTick
                           )
                     );
                  boolean shotDidNotMoveFish = !sliding && this.lastPunched != null && this.lastPunched.equals(push) && elapsed >= retryTicks;
                  if (shotDidNotMoveFish) {
                     this.stuckShots = push.equals(this.stuckOn) ? this.stuckShots + 1 : 1;
                     this.stuckOn = push;
                     if (this.stuckShots >= 6 && !this.stuck) {
                        this.stuck = true;
                        Logger.warn(
                           "icepath stopped: " + this.stuckShots + " shots in a row left the fish at stop " + relative.toShortString() + " (room frame)"
                        );
                     }

                     Debug.state("icepath", "preposition", "the fish stayed at the previous stop; returning to retry");
                     this.prepositionFor = null;
                     this.prepositionWaitTick = -1;
                     this.prepositionWaitServerTick = -1L;
                     this.travellingFor = null;
                     this.hand.reset();
                  } else if (!sliding && this.prepositionFor.equals(push)) {
                     Debug.state("icepath", "preposition", "the fish reached the prepared stop");
                     this.prepositionFor = null;
                     this.prepositionWaitTick = -1;
                     this.prepositionWaitServerTick = -1L;
                  } else {
                     if (this.lastPunched != null && this.lastPunched.equals(push)) {
                        Debug.state("icepath", "preposition", "holding the shot's heading until the fish leaves its stop");
                        if (sliding) {
                           this.standDown();
                        }

                        return;
                     }

                     if (sliding || this.prepositionWaitTick < 0 || elapsed < 40L) {
                        this.standDown();
                        if (!this.prepositionFor.equals(this.travellingFor)) {
                           this.travellingFor = this.prepositionFor;
                           this.hand.reset();
                        }

                        float nextYaw = pushYaw(room, this.prepositionFor, self);
                        this.travelBehind(level, self, room, room.toWorld(pushBlock(this.prepositionFor)), this.prepositionFor, nextYaw, 0.0, true);
                        return;
                     }

                     Debug.log("icepath", "the fish never came to the prepared stop; it rests at " + relative.toShortString() + " (room frame)");
                     this.prepositionFor = null;
                     this.prepositionWaitTick = -1;
                     this.prepositionWaitServerTick = -1L;
                     this.travellingFor = null;
                     this.hand.reset();
                  }
               }

               if (sliding) {
                  Debug.state("icepath", "punch", "the fish is still sliding");
                  this.standDown();
               } else if (push == null) {
                  Debug.state("icepath", "punch", "the fish rests at " + relative.toShortString() + " (room frame), which is not one of the ten stops");
                  this.standDown();
               } else {
                  if (this.settledTicks == 0 && this.aimedPush != null) {
                     this.standDown();
                  }

                  if (!push.equals(this.travellingFor)) {
                     this.travellingFor = push;
                     this.hand.reset();
                  }

                  float yaw = pushYaw(room, push, self);
                  Vec3 eye = SilentAim.sentEye(self);
                  AABB hitbox = fish.getBoundingBox().inflate(bowSlot != null ? 0.3 : 0.1);
                  float pitch = RotationUtils.look(eye, hitbox.getCenter())[1];
                  Vec3 along = RotationUtils.dir(yaw, pitch);
                  AABB reachBox = fish.getBoundingBox().inflate(fish.getBbWidth());
                  double away = reachBox.contains(eye) ? 0.0 : RotationUtils.closestPoint(reachBox, eye).distanceTo(eye);
                  boolean lined = away < 3.0 && hitbox.clip(eye, eye.add(along.scale(4.0))).isPresent();
                  if (!lined) {
                     this.standDown();
                     long settledServerTicks = ServerClock.pinging() && this.settledServerTick >= 0L
                        ? ServerClock.ticks() - this.settledServerTick
                        : this.settledTicks;
                     if (this.settledTicks >= 1 && settledServerTicks >= 1L) {
                        this.travelBehind(level, self, room, fish.blockPosition(), push, yaw, away, false);
                     } else {
                        Debug.state("icepath", "punch", "waiting for the fish to finish arriving before repositioning");
                     }
                  } else {
                     this.hand.arrived();
                     EtherwarpHandler.standUpNow();
                     if (self.isShiftKeyDown()) {
                        Debug.state("icepath", "punch", "waiting for the warp crouch to come off");
                     } else {
                        float cameraYaw = RotationUtils.unwrap(yaw, self.getYRot());
                        float turnYaw = cameraYaw - self.getYRot();
                        float turnPitch = pitch - self.getXRot();
                        if (Math.abs(turnYaw) > 1.0F || Math.abs(turnPitch) > 1.0F) {
                           self.setYRot(self.getYRot() + Mth.clamp(turnYaw, -45.0F, 45.0F));
                           self.setXRot(self.getXRot() + Mth.clamp(turnPitch, -45.0F, 45.0F));
                           Debug.state("icepath", "punch", "turning the camera onto the push");
                        } else if (push.equals(this.aimedPush)) {
                           long settledServerTicks = ServerClock.pinging() && this.settledServerTick >= 0L
                              ? ServerClock.ticks() - this.settledServerTick
                              : this.settledTicks;
                           if (this.settledTicks < 1 || settledServerTicks < 1L) {
                              Debug.state(
                                 "icepath",
                                 "punch",
                                 "the fish is on stop "
                                    + relative.toShortString()
                                    + " but has only been still for client="
                                    + this.settledTicks
                                    + "/1 server="
                                    + settledServerTicks
                                    + "/1 ticks"
                              );
                           } else if (self.tickCount > this.aimedAtTick) {
                              int repunchTicks = bowSlot == null ? 20 : bowRepunchTicks(minecraft);
                              long elapsed = ServerClock.pinging() && this.lastPunchServerTick >= 0L
                                 ? ServerClock.ticks() - this.lastPunchServerTick
                                 : self.tickCount - this.lastPunchTick;
                              if (push.equals(this.lastPunched) && elapsed < repunchTicks) {
                                 Debug.state("icepath", "punch", "punched this stop already; waiting to see the fish leave it");
                              } else {
                                 if (bowSlot != null) {
                                    if (self.getInventory().getSelectedSlot() != bowSlot) {
                                       self.getInventory().setSelectedSlot(bowSlot);
                                       Debug.state("icepath", "punch", "selecting the bow in slot " + bowSlot + " before the shot");
                                       return;
                                    }

                                    SharpShooter.use(minecraft, self, SilentAim.sentYaw(self), pitch);
                                    Debug.chat("icepath", "shot the fish at " + relative.toShortString() + " along " + String.format("%.1f", yaw));
                                 } else {
                                    minecraft.gameMode.attack(self, fish);
                                    self.swing(InteractionHand.MAIN_HAND);
                                    Debug.chat("icepath", "punched the fish at " + relative.toShortString() + " along " + String.format("%.1f", yaw));
                                 }

                                 this.lastPunched = push;
                                 this.lastPunchTick = self.tickCount;
                                 this.lastPunchServerTick = ServerClock.pinging() ? ServerClock.ticks() : -1L;
                                 this.lastPunchWasBow = bowSlot != null;
                                 int pushIndex = SilverfishSolver.PUSHES.indexOf(push);
                                 BlockPos shotAt = room.toWorld(pushBlock(push));
                                 BlockPos nextAt = pushIndex >= 0 && pushIndex + 1 < SilverfishSolver.PUSHES.size()
                                    ? room.toWorld(pushBlock((SilverfishSolver$Push)SilverfishSolver.PUSHES.get(pushIndex + 1)))
                                    : null;
                                 this.lastShotAt = shotAt;
                                 this.lastShotDirection = Direction.fromYRot(yaw);
                                 String plan = "icepath shot plan, stop="
                                    + pushIndex
                                    + ", fish="
                                    + shotAt.toShortString()
                                    + ", next="
                                    + (nextAt == null ? "chest" : nextAt.toShortString())
                                    + ", direction="
                                    + this.lastShotDirection.getName()
                                    + ", yaw="
                                    + String.format("%.1f", yaw)
                                    + ", wire="
                                    + String.format("%.1f", SilentAim.sentYaw(self))
                                    + ", body="
                                    + PuzzleHand.standingOn(self).toShortString()
                                    + ", still="
                                    + this.settledTicks
                                    + ", serverTick="
                                    + ServerClock.ticks();
                                 Logger.info(plan);
                                 Debug.chat("icepath", plan);
                                 if (this.autoMove.get() && pushIndex >= 0 && pushIndex + 1 < SilverfishSolver.PUSHES.size()) {
                                    this.prepositionFor = (SilverfishSolver$Push)SilverfishSolver.PUSHES.get(pushIndex + 1);
                                    this.prepositionWaitTick = -1;
                                    this.prepositionWaitServerTick = -1L;
                                 }
                              }
                           }
                        } else if (!SilentAim.set(yaw, pitch, this)) {
                           Debug.state("icepath", "punch", "silent aim is held by " + SilentAim.holder());
                        } else {
                           this.aiming = true;
                           this.aimedPush = push;
                           this.aimedAtTick = self.tickCount;
                           Debug.log(
                              "icepath",
                              "aimed "
                                 + String.format("%.1f", yaw)
                                 + " (room "
                                 + push.yaw()
                                 + ") at the stop "
                                 + relative.toShortString()
                                 + ", punching next tick"
                           );
                        }
                     }
                  }
               }
            }
         } else {
            Debug.state("icepath", "punch", "holding a weapon and no bow - the fish must be pushed with something that cannot kill it");
            this.standDown();
         }
      } else {
         this.standDown();
      }
   }

   private static int bowRepunchTicks(Minecraft minecraft) {
      int ping = 0;
      if (minecraft.getConnection() != null && minecraft.player != null) {
         PlayerInfo info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
         if (info != null) {
            ping = Math.max(0, info.getLatency());
         }
      }

      return Math.max(5, (ping + 49) / 50 + 2);
   }

   private static BlockPos pushBlock(SilverfishSolver$Push push) {
      return new BlockPos(push.x(), push.y(), push.z());
   }

   private static SilverfishSolver$Push stopLineOf(BlockPos at) {
      for (SilverfishSolver$Push stop : SilverfishSolver.PUSHES) {
         if (onStopLine(at, stop)) {
            return stop;
         }
      }

      return null;
   }

   private static boolean onStopLine(BlockPos at, SilverfishSolver$Push stop) {
      int index = SilverfishSolver.PUSHES.indexOf(stop);
      if (index >= 0 && index + 1 < SilverfishSolver.PUSHES.size() && at.getY() == stop.y()) {
         SilverfishSolver$Push next = (SilverfishSolver$Push)SilverfishSolver.PUSHES.get(index + 1);
         int dx = Integer.signum(next.x() - stop.x());
         int dz = Integer.signum(next.z() - stop.z());
         if ((dx == 0 || dz == 0) && (dx != 0 || dz != 0)) {
            int length = Math.abs(next.x() - stop.x()) + Math.abs(next.z() - stop.z());
            int t = (at.getX() - stop.x()) * dx + (at.getZ() - stop.z()) * dz;
            boolean onLine = dx != 0 ? at.getZ() == stop.z() : at.getX() == stop.x();
            return onLine && t != 0 && t >= -3 && t < length;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static float pushYaw(Room room, SilverfishSolver$Push push, LocalPlayer self) {
      int index = SilverfishSolver.PUSHES.indexOf(push);
      if (index >= 0 && index + 1 < SilverfishSolver.PUSHES.size()) {
         BlockPos from = room.toWorld(pushBlock(push));
         BlockPos to = room.toWorld(pushBlock((SilverfishSolver$Push)SilverfishSolver.PUSHES.get(index + 1)));
         int dx = to.getX() - from.getX();
         int dz = to.getZ() - from.getZ();
         float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
         return RotationUtils.continuous(self, yaw);
      } else {
         return RotationUtils.continuous(self, room.toWorldYaw(push.yaw()));
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && event.getMessage().contains("cannot hit the silverfish while it's moving")) {
         this.settledTicks = 0;
         this.settledServerTick = ServerClock.pinging() ? ServerClock.ticks() : -1L;
         String rejection = "icepath server rejected moving shot, fish="
            + (this.lastShotAt == null ? "unknown" : this.lastShotAt.toShortString())
            + " tick="
            + ServerClock.ticks();
         Logger.warn(rejection);
         Debug.chat("icepath", rejection);
      }
   }

   private boolean finalPushConfirmed(LocalPlayer self) {
      if (((SilverfishSolver$Push)SilverfishSolver.PUSHES.getLast()).equals(this.lastPunched) && !ServerClock.stalled()) {
         return ServerClock.pinging() && this.lastPunchServerTick >= 0L ? ServerClock.ticks() > this.lastPunchServerTick : self.tickCount > this.lastPunchTick;
      } else {
         return false;
      }
   }

   private void beginFinish() {
      this.finishing = true;
      this.chestAt = null;
      this.finishAt = null;
      this.chestClickTick = -1;
      this.chestClicks = 0;
      this.standDown();
      this.hand.reset();
      Debug.chat("icepath", "the final push was acknowledged; going to the chest");
   }

   private void finishAtChest(Minecraft minecraft, ClientLevel level, LocalPlayer self, Room room) {
      PuzzleHand.pumpWarps();
      if (this.chestClickTick >= 0 && minecraft.screen instanceof AbstractContainerScreen) {
         self.closeContainer();
         Debug.chat("icepath", "opened the puzzle chest");
         this.endFinish();
      } else if (this.autoMove.get()
         && minecraft.gameMode != null
         && minecraft.screen == null
         && !self.hasContainerOpen()
         && !BlockInteraction.active()
         && !ServerClock.stalled()) {
         if (this.chestAt == null) {
            BlockPos finalStop = room.toWorld(pushBlock((SilverfishSolver$Push)SilverfishSolver.PUSHES.getLast()));

            for (BlockPos candidate : Containers.near(level, finalStop, 20)) {
               if (level.getBlockState(candidate).is(Blocks.CHEST)) {
                  this.chestAt = candidate;
                  int dx = this.chestAt.getX() - finalStop.getX();
                  int dz = this.chestAt.getZ() - finalStop.getZ();
                  Direction towardChest = Math.abs(dx) > Math.abs(dz)
                     ? (dx >= 0 ? Direction.EAST : Direction.WEST)
                     : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
                  BlockPos preferred = this.chestAt.below().relative(towardChest.getOpposite());
                  if (preferred.equals(Etherwarps.support(level, preferred))) {
                     this.finishAt = preferred;
                  }

                  this.hand.reset();
                  break;
               }
            }

            if (this.chestAt == null) {
               Debug.state("icepath", "finish", "waiting for the puzzle chest to arrive from the server");
               return;
            }
         }

         if (this.finishAt == null) {
            double nearest = Double.MAX_VALUE;

            for (BlockPos candidatex : BlockPos.betweenClosed(this.chestAt.offset(-2, -2, -2), this.chestAt.offset(2, 0, 2))) {
               if (candidatex.equals(Etherwarps.support(level, candidatex))) {
                  double distance = candidatex.distSqr(this.chestAt);
                  if (distance < nearest) {
                     nearest = distance;
                     this.finishAt = candidatex.immutable();
                  }
               }
            }

            if (this.finishAt == null) {
               Debug.state("icepath", "finish", "waiting for a standable block by the puzzle chest");
               return;
            }
         }

         if (this.hand.warping() || !PuzzleHand.standingOn(self).equals(this.finishAt) && !PuzzleHand.inReach(self, this.chestAt, 4.5)) {
            if (!this.hand.travelTo(level, self, room, this.finishAt) && !this.hand.warping()) {
               Debug.state("icepath", "finish", "waiting for a route to " + this.finishAt.toShortString() + " by the chest at " + this.chestAt.toShortString());
            }
         } else {
            this.hand.arrived();
            if (this.chestClickTick >= 0 && self.tickCount - this.chestClickTick < 40) {
               Debug.state("icepath", "finish", "waiting for the puzzle chest's window");
            } else if (this.chestClicks >= 2) {
               Logger.warn("icepath clicked the puzzle chest at " + this.chestAt.toShortString() + " " + this.chestClicks + " times and no window came");
               this.endFinish();
            } else {
               if (this.hand.click(minecraft, self, this.chestAt, 4.5)) {
                  this.chestClicks++;
                  this.chestClickTick = self.tickCount;
               }
            }
         }
      }
   }

   private void endFinish() {
      this.finishing = false;
      this.chestClickTick = -1;
      this.chestClicks = 0;
      this.lastPunched = null;
      this.lastPunchTick = -1;
      this.lastPunchServerTick = -1L;
      this.hand.arrived();
   }

   private void travelBehind(
      ClientLevel level, LocalPlayer self, Room room, BlockPos stopAt, SilverfishSolver$Push push, float yaw, double away, boolean prepositioning
   ) {
      if (!this.autoMove.get()) {
         Debug.state(
            "icepath",
            "punch",
            "the push faces " + String.format("%.0f", room.toWorldYaw(push.yaw())) + " and the fish is not that way from you - stand behind it along the push"
         );
      } else {
         Direction pushes = Direction.fromYRot(yaw);
         BlockPos onNow = self.blockPosition().below();
         BlockPos floor = stopAt.below();
         BlockPos graphTarget = null;

         for (int back = 1; back <= 3; back++) {
            BlockPos iceLevel = floor.relative(pushes.getOpposite(), back);

            for (int raised = 1; raised >= 0; raised--) {
               BlockPos standOn = raised == 1 ? iceLevel.above() : iceLevel;
               if (standOn.equals(Etherwarps.support(level, standOn))) {
                  if (onNow.equals(standOn)) {
                     if (prepositioning) {
                        this.hand.arrived();
                        EtherwarpHandler.standUpNow();
                        if (this.prepositionWaitTick < 0) {
                           this.prepositionWaitTick = self.tickCount;
                           this.prepositionWaitServerTick = ServerClock.pinging() ? ServerClock.ticks() : -1L;
                        }

                        Debug.state("icepath", "preposition", "waiting at " + standOn.toShortString() + " for the fish");
                        return;
                     }

                     Debug.state(
                        "icepath",
                        "punch",
                        "on " + standOn.toShortString() + " behind the fish but the ray misses it (" + String.format("%.1f", away) + "b); trying farther back"
                     );
                     break;
                  }

                  if (graphTarget == null) {
                     graphTarget = standOn;
                  }

                  if (this.hand.warpOnto(level, self, standOn)) {
                     return;
                  }

                  if (this.hand.warping()) {
                     return;
                  }
               }
            }
         }

         if (graphTarget != null) {
            com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel travel = this.hand.travelByGraph(level, self, room, graphTarget);
            if (travel == com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.SENT
               || travel == com.notmeower.client.impl.modules.dungeons.PuzzleHand.Travel.WAITING) {
               return;
            }
         }

         if (!this.hand.warping()) {
            Debug.state(
               "icepath",
               "punch",
               this.hand.warpAttempts() >= 4
                  ? "spent the warp budget getting behind the fish"
                  : "no block one to 3 back along the push is standable and in reach"
            );
         }
      }
   }

   private void standDown() {
      if (this.aiming) {
         SilentAim.release(this);
         this.aiming = false;
      }

      this.aimedPush = null;
      this.aimedAtTick = -1;
   }

   public boolean stopped() {
      return this.stuck;
   }

   private void disarm() {
      this.stuckShots = 0;
      this.stuckOn = null;
      this.stuck = false;
      this.standDown();
      this.travellingFor = null;
      this.lastPunched = null;
      this.lastPunchTick = -1;
      this.lastPunchServerTick = -1L;
      this.lastPunchWasBow = false;
      this.prepositionFor = null;
      this.prepositionWaitTick = -1;
      this.prepositionWaitServerTick = -1L;
      this.observedFishPosition = null;
      this.settledTicks = 0;
      this.settledServerTick = -1L;
      this.lastShotAt = null;
      this.lastShotDirection = null;
      this.finishing = false;
      this.chestAt = null;
      this.finishAt = null;
      this.chestClickTick = -1;
      this.chestClicks = 0;
      this.hand.reset();
   }

   private void solve(ClientLevel level, BlockPos fishAt) {
      Set<BlockPos> open = floodOpen(level, fishAt);
      BlockPos goal = nearestIce(level, fishAt, open);
      if (goal == null) {
         this.route = List.of();
         this.corners = List.of();
         Debug.log("icepath", "open=" + open.size() + " but no ice goal found");
      } else {
         Set<Cell> cells = new HashSet(open.size() * 2);

         for (BlockPos pos : open) {
            cells.add(new Cell(pos.getX(), pos.getZ()));
         }

         List<Cell> solved = SilverfishSolver.route(cells, new Cell(fishAt.getX(), fishAt.getZ()), new Cell(goal.getX(), goal.getZ()));
         Debug.log("icepath", "open=" + cells.size() + " route=" + solved.size());
         this.route = toBlocks(solved, fishAt.getY());
         this.corners = toBlocks(SilverfishSolver.turns(solved), fishAt.getY());
      }
   }

   private static List<BlockPos> toBlocks(List<Cell> cells, int y) {
      List<BlockPos> blocks = new ArrayList(cells.size());

      for (Cell cell : cells) {
         blocks.add(new BlockPos(cell.x(), y, cell.z()));
      }

      return List.copyOf(blocks);
   }

   private static Silverfish nearestSilverfish(ClientLevel level, Vec3 from) {
      Silverfish best = null;
      double bestDistance = 576.0;

      for (Entity entity : level.entitiesForRendering()) {
         if (entity instanceof Silverfish fish && fish.isAlive()) {
            double distance = fish.position().distanceToSqr(from);
            if (distance < bestDistance) {
               bestDistance = distance;
               best = fish;
            }
         }
      }

      return best;
   }

   private static Set<BlockPos> floodOpen(ClientLevel level, BlockPos start) {
      Set<BlockPos> open = new HashSet();
      Deque<BlockPos> queue = new ArrayDeque();
      open.add(start);
      queue.add(start);

      while (!queue.isEmpty()) {
         BlockPos at = (BlockPos)queue.poll();

         for (BlockPos neighbour : List.of(at.north(), at.south(), at.east(), at.west())) {
            if (!open.contains(neighbour) && !(neighbour.distSqr(start) > 576.0) && standable(level, neighbour)) {
               BlockPos immutable = neighbour.immutable();
               open.add(immutable);
               queue.add(immutable);
            }
         }
      }

      return open;
   }

   private static boolean standable(ClientLevel level, BlockPos pos) {
      BlockPos below = pos.below();
      return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && !level.getBlockState(below).getCollisionShape(level, below).isEmpty();
   }

   private static BlockPos nearestIce(ClientLevel level, BlockPos from, Set<BlockPos> open) {
      BlockPos best = null;
      double bestDistance = Double.MAX_VALUE;

      for (BlockPos cell : open) {
         for (BlockPos side : List.of(cell.north(), cell.south(), cell.east(), cell.west(), cell)) {
            if (level.getBlockState(side).is(Blocks.ICE) || level.getBlockState(side).is(Blocks.PACKED_ICE)) {
               double distance = cell.distSqr(from);
               if (distance < bestDistance) {
                  bestDistance = distance;
                  best = cell;
               }
               break;
            }
         }
      }

      return best;
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      try {
         this.draw();
      } catch (RuntimeException var3) {
         PuzzleSolversModule.reportOnce("icepath-draw", var3);
      }
   }

   private void draw() {
      if (!this.route.isEmpty() && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            for (int i = 1; i < this.route.size(); i++) {
               WorldRender.line(
                  view,
                  Vec3.atCenterOf((Vec3i)this.route.get(i - 1)).add(0.0, 0.1, 0.0),
                  Vec3.atCenterOf((Vec3i)this.route.get(i)).add(0.0, 0.1, 0.0),
                  -11162881,
                  2.0F
               );
            }

            WorldRender.blocks(view, this.corners, -22016, 2.0F, 0.2F);
            if (!this.corners.isEmpty()) {
               WorldRender.blocks(view, List.of((BlockPos)this.corners.get(this.corners.size() - 1)), -11141291, 2.5F, 0.3F);
            }
         }
      }
   }
}
