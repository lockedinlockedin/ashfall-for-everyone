package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.dungeon.terminal.TerminalType;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.ServerTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class TermAuraModule extends Module {
   public static final String DEBUG = "termaura";
   private static final String INACTIVE_TERMINAL = "Inactive Terminal";
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final double HARD_REACH = 4.0;
   private static final int INTERACT_COOLDOWN_TICKS = 15;
   public static TermAuraModule I;
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "Aura", "Aura", "Triggerbot").describe("Aura opens terminals around you. Triggerbot opens the one your crosshair is on.")
   );
   private final NumberSetting range = this.register(
      new NumberSetting("Terminal Click Range", 4.0, 3.0, 5.0, 0.1).describe("How far away a terminal can be opened from. Nothing past 4 blocks is opened.")
   );
   private final NumberSetting fov = this.register(
      new NumberSetting("FOV", 180.0, 0.0, 180.0, 1.0).describe("How wide a cone in front of you counts. A terminal outside it is ignored.")
   );
   private final NumberSetting teleportDelay = this.register(
      new NumberSetting("Wait after Teleport", 0.0, 0.0, 1000.0, 100.0).describe("How long to hold off after a teleport before clicking again.")
   );
   private final NumberSetting reopenDelay = this.register(
      new NumberSetting("Reopen Delay", 0.0, 0.0, 300.0, 10.0, "ms").describe("How long after you close a terminal yourself before one can be opened again.")
   );
   private volatile long lastTeleport;
   private volatile int pending;
   private long closedAt;
   private final List<Entity> triggerBoxes = new ArrayList();
   private static final double BOX_SHOW_RANGE = 16.0;
   private static final int BOX_ARGB = -1062010881;
   private static final float BOX_STROKE = 1.5F;
   private static final float BOX_FILL_IN_REACH = 0.35F;

   public TermAuraModule() {
      super("Terminal Aura", "Aura for P3 terminals", Category.DUNGEONS, -1);
      I = this;
      this.fov.visibleWhen(() -> this.mode.is("Aura"));
   }

   @Override
   protected void onEnable() {
      this.lastTeleport = 0L;
      this.pending = 0;
      this.closedAt = 0L;
   }

   @Override
   protected void onDisable() {
      this.triggerBoxes.clear();
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.lastTeleport = 0L;
      this.pending = 0;
      this.closedAt = 0L;
      this.triggerBoxes.clear();
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (!this.triggerBoxes.isEmpty() && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         LocalPlayer self = Minecraft.getInstance().player;
         if (view != null && self != null) {
            Vec3 eye = sentEye(self);
            double reach = Math.min(this.range.get(), self.entityInteractionRange());

            for (Entity stand : this.triggerBoxes) {
               if (!stand.isRemoved()) {
                  AABB box = stand.getBoundingBox().inflate(stand.getPickRadius());
                  boolean inReach = RotationUtils.closestPoint(box, eye).distanceTo(eye) <= reach;
                  WorldRender.boxKeepFill(view, box, -1062010881, 1.5F, inReach ? 0.35F : 0.0F);
               }
            }
         }
      }
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundContainerClosePacket && Minecraft.getInstance().isSameThread() && TerminalType.onScreen() != null) {
         this.closedAt = System.currentTimeMillis();
         Debug.log("termaura", "terminal closed by hand — reopen allowed in " + Math.round(this.reopenDelay.get()) + "ms");
      }
   }

   @EventHandler
   private void onServerTick(ServerTickEvent event) {
      if (this.pending > 0) {
         this.pending--;
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
         this.lastTeleport = System.currentTimeMillis();
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      MultiPlayerGameMode gameMode = minecraft.gameMode;
      this.triggerBoxes.clear();
      if (self != null && gameMode != null && minecraft.level != null) {
         if (LocationUtils.isCurrentArea(Island.DUNGEON) && LocationUtils.inDungeonBoss() && LocationUtils.isFloor(7)) {
            if (this.mode.is("Triggerbot")) {
               for (Entity entity : minecraft.level.entitiesForRendering()) {
                  if (entity instanceof ArmorStand stand && isInactiveTerminal(stand) && entity.distanceToSqr(self) <= 256.0) {
                     this.triggerBoxes.add(entity);
                  }
               }
            }

            if (!(System.currentTimeMillis() - this.lastTeleport < this.teleportDelay.get())) {
               if (TerminalType.onScreen() != null) {
                  this.pending = 0;
               } else if (this.pending <= 0 && !self.hasContainerOpen() && minecraft.screen == null) {
                  if (!(System.currentTimeMillis() - this.closedAt < this.reopenDelay.get())) {
                     Vec3 eye = sentEye(self);
                     if (this.mode.is("Triggerbot")) {
                        EntityHitResult hit = this.crosshairTerminal(minecraft, self, eye);
                        if (hit != null) {
                           gameMode.interact(self, hit.getEntity(), hit, InteractionHand.MAIN_HAND);
                           this.pending = 15;
                           Debug.chat("termaura", "opened the terminal under the crosshair at " + hit.getEntity().blockPosition());
                        }
                     } else {
                        Entity target = null;

                        for (Entity entityx : minecraft.level.entitiesForRendering()) {
                           if (entityx instanceof ArmorStand stand
                              && isInactiveTerminal(stand)
                              && !(distanceTo(entityx, eye) >= this.range.get())
                              && !(angleTo(self, entityx) > this.fov.get())) {
                              target = entityx;
                              break;
                           }
                        }

                        if (target != null) {
                           this.interact(minecraft, self, gameMode, target, eye);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void interact(Minecraft minecraft, LocalPlayer self, MultiPlayerGameMode gameMode, Entity target, Vec3 eye) {
      if (distanceTo(target, eye) >= 4.0) {
         Debug.log("termaura", "in range of the slider but not of the hard 4.0, left alone");
      } else {
         AABB box = target.getBoundingBox();
         Optional<Vec3> hitVec = box.clip(self.getEyePosition(), box.getCenter());
         if (!hitVec.isEmpty()) {
            gameMode.interact(self, target, new EntityHitResult(target, (Vec3)hitVec.get()), InteractionHand.MAIN_HAND);
            this.pending = 15;
            Debug.chat("termaura", "opened a terminal at " + target.blockPosition());
         }
      }
   }

   private EntityHitResult crosshairTerminal(Minecraft minecraft, LocalPlayer self, Vec3 eye) {
      double reach = Math.min(this.range.get(), self.entityInteractionRange());
      Vec3 from = self.getEyePosition();
      Vec3 to = from.add(self.getViewVector(1.0F).scale(reach + 2.0));
      double blocked = minecraft.level.clip(new ClipContext(from, to, Block.OUTLINE, Fluid.NONE, self)).getLocation().distanceToSqr(from);
      EntityHitResult best = null;
      double bestDistance = Double.MAX_VALUE;

      for (Entity entity : minecraft.level.entitiesForRendering()) {
         if (entity instanceof ArmorStand stand && isInactiveTerminal(stand)) {
            AABB box = entity.getBoundingBox().inflate(entity.getPickRadius());
            Vec3 at = box.contains(from) ? from : (Vec3)box.clip(from, to).orElse(null);
            if (at != null && !(at.distanceTo(eye) > reach)) {
               double distance = at.distanceToSqr(from);
               if (distance <= blocked && distance < bestDistance) {
                  best = new EntityHitResult(entity, at);
                  bestDistance = distance;
               }
            }
         }
      }

      return best;
   }

   public int pendingTicks() {
      return this.pending;
   }

   private static boolean isInactiveTerminal(ArmorStand stand) {
      Component name = stand.getDisplayName();
      return name != null && LEGACY_CODE.matcher(name.getString()).replaceAll("").equals("Inactive Terminal");
   }

   private static Vec3 sentEye(LocalPlayer self) {
      AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
      return new Vec3(sent.ashfall$lastSentX(), sent.ashfall$lastSentY() + self.getEyeHeight(), sent.ashfall$lastSentZ());
   }

   private static double distanceTo(Entity entity, Vec3 eye) {
      AABB box = entity.getBoundingBox().inflate(entity.getBbWidth());
      return box.contains(eye) ? 0.0 : RotationUtils.closestPoint(box, eye).distanceTo(eye);
   }

   private static double angleTo(LocalPlayer self, Entity entity) {
      Vec3 look = self.getLookAngle().normalize();
      Vec3 toEntity = entity.position().subtract(self.getEyePosition()).normalize();
      double dot = Math.max(-1.0, Math.min(1.0, look.dot(toEntity)));
      return Math.toDegrees(Math.acos(dot));
   }
}
