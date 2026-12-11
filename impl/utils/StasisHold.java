package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.autoroute.steps.UseItemAction;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public final class StasisHold {
   private static volatile boolean held;
   private static Vec3 saved = Vec3.ZERO;
   private static BlockPos anchor;
   private static Vec3 heldRecord;
   private static boolean anchorTop;
   private static final long GRACE_MS = 500L;
   private static long keepOffUntil;
   private static final long TELEPORT_GRACE_MS = 1000L;
   private static long teleportGraceUntil;
   private static int teleports;
   private static volatile boolean serverMovedUs;
   private static double shownFrom;
   private static long shownUntil;
   private static final long SHOWN_MS = 500L;
   private static final double MAX_SHOWN_LIFT = 3.0;
   private static Runnable watcher;
   private static boolean installed;
   private static final StasisHold.Hooks LISTENER = new StasisHold.Hooks();

   private StasisHold() {
   }

   public static void install() {
      if (!installed) {
         installed = true;
         AshFallClient.eventBus.register(LISTENER);
      }
   }

   public static boolean held() {
      return held;
   }

   public static boolean suppressed() {
      return System.currentTimeMillis() < keepOffUntil || System.currentTimeMillis() < teleportGraceUntil;
   }

   public static void keepMarkersOff() {
      keepOffUntil = System.currentTimeMillis() + 500L;
   }

   public static int teleports() {
      return teleports;
   }

   public static void watch(Runnable onReleased) {
      watcher = onReleased;
   }

   public static void engage() {
      if (!held) {
         begin();
      }
   }

   public static void engageAt(BlockPos block, boolean onTop) {
      if (!held) {
         anchor = block;
         anchorTop = onTop;
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            self.setPos(self.getX(), block.getY() + (onTop ? 1.0 : 0.0), self.getZ());
         }

         begin();
      }
   }

   private static void begin() {
      serverMovedUs = false;
      held = true;
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         saved = self.getDeltaMovement();
         self.setSprinting(false);
         shownFrom = self.getY();
         AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
         heldRecord = new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY(), sent.ashfall$lastSentZ());
      }
   }

   public static void release() {
      if (held) {
         held = false;
         anchor = null;
         heldRecord = null;
         LocalPlayer self = Minecraft.getInstance().player;
         if (self != null) {
            self.setDeltaMovement(saved);
            self.setSprinting(false);
         }

         Runnable watching = watcher;
         if (watching != null) {
            watching.run();
         }
      }
   }

   public static void letGoForTeleport() {
      if (held) {
         shownUntil = System.currentTimeMillis() + 500L;
         teleportGraceUntil = System.currentTimeMillis() + 1000L;
         saved = Vec3.ZERO;
         release();
      }
   }

   public static double shownLift(LocalPlayer self, float partialTick) {
      return self != null && (held || System.currentTimeMillis() < shownUntil) ? lift(shownFrom, self.getPosition(partialTick).y) : 0.0;
   }

   static double lift(double from, double drawnY) {
      double lift = from - drawnY;
      return Math.abs(lift) > 3.0 ? 0.0 : lift;
   }

   public static void teleported() {
      teleports++;
      if (held) {
         afterServerTeleport();
      }

      shownUntil = 0L;
      teleportGraceUntil = 0L;
   }

   public static Input inputOverride(Input current) {
      return !held ? null : new Input(false, false, false, false, false, current.shift(), false);
   }

   private static boolean standingOnAnchor(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      BlockPos at = BlockPos.containing(sent.ashfall$lastSentX(), sent.ashfall$lastSentY(), sent.ashfall$lastSentZ());
      return at.distManhattan(anchorTop ? anchor.above() : anchor) <= 1;
   }

   private static void afterServerTeleport() {
      LocalPlayer self = Minecraft.getInstance().player;
      serverMovedUs = false;
      if (self != null && anchor != null && standingOnAnchor(self)) {
         AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
         heldRecord = new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY(), sent.ashfall$lastSentZ());
         self.setDeltaMovement(Vec3.ZERO);
         shownFrom = self.getY();
      } else {
         release();
      }
   }

   private static final class Hooks {
      @EventHandler
      private void onPreTick(PreClientTickEvent event) {
         if (StasisHold.held) {
            LocalPlayer self = Minecraft.getInstance().player;
            if (self != null) {
               if (StasisHold.anchor != null && !StasisHold.standingOnAnchor(self)) {
                  StasisHold.release();
               } else {
                  self.setDeltaMovement(Vec3.ZERO);
               }
            }
         }
      }

      @EventHandler
      private void onSend(PacketSendEvent event) {
         if (StasisHold.held) {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer self = minecraft.player;
            if (self != null) {
               if (event.getPacket() instanceof ServerboundUseItemPacket) {
                  if (minecraft.isSameThread() && UseItemAction.teleports(self.getMainHandItem().getHoverName().getString())) {
                     StasisHold.letGoForTeleport();
                  }
               } else if (self.hurtTime == 0 && !StasisHold.serverMovedUs) {
                  if (event.getPacket() instanceof ServerboundMovePlayerPacket move && !(move instanceof Rot)) {
                     if (!EtherwarpHandler.isBusy()) {
                        event.cancel();
                        if (StasisHold.heldRecord != null) {
                           AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
                           sent.ashfall$setLastSentX(StasisHold.heldRecord.x);
                           sent.ashfall$setLastSentY(StasisHold.heldRecord.y);
                           sent.ashfall$setLastSentZ(StasisHold.heldRecord.z);
                        }

                        if (move instanceof PosRot posRot) {
                           ClientPacketListener connection = minecraft.getConnection();
                           if (connection != null) {
                              connection.send(
                                 new Rot(posRot.getYRot(self.getYRot()), posRot.getXRot(self.getXRot()), posRot.isOnGround(), posRot.horizontalCollision())
                              );
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      @EventHandler
      private void onReceive(PacketReceivedEvent event) {
         if (StasisHold.held && event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            StasisHold.serverMovedUs = true;
         }
      }
   }
}
