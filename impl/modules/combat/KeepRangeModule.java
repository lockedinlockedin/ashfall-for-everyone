package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSentEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.Auras;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.TickBlink;
import com.notmeower.client.render.threed.GhostBody;
import com.notmeower.client.render.threed.GhostModel;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class KeepRangeModule extends Module {
   public static KeepRangeModule I;
   private static final double ARM_MARGIN = 0.4;
   private static final long RESYNC_SETTLE_MS = 1000L;
   private static final long THEIR_SWING_MS = 600L;
   private static final long RETREAT_TAIL_MS = 250L;
   private static final double RETREAT_SPEED = 0.05;
   private final NumberSetting range = this.register(
      new NumberSetting("Range", 6.0, 1.0, 16.0, 0.5, "b").describe("How close someone has to be before the server starts being kept behind.")
   );
   private final NumberSetting hitRange = this.register(
      new NumberSetting("Hit Range", 4.5, 2.0, 6.0, 0.1, "b")
         .describe(
            "How far away a fight has to stay for the server to be kept behind. Lower it if you would rather this only ran when you are right on top of someone."
         )
   );
   private final NumberSetting depth = this.register(
      new NumberSetting("Depth", 10.0, 1.0, 26.0, 1.0, "t").describe("How much of your run may be held back at once. More is further behind.")
   );
   private final BooleanSetting visuals = this.register(
      new BooleanSetting("Visuals", true).describe("Shows the body everyone else is seeing, and how far behind you it is.")
   );
   private Vec3 ghost;
   private float show;
   private Vec3 wire;
   private String saidRefused = "";
   private static final String BORROWER = "Keep Range";
   private boolean saidBlockOwnsIt;
   private boolean driving;
   private volatile long theirSwingAtMs;
   private volatile int watching = -1;
   private Vec3 lastSelf;
   private long retreatingUntilMs;

   public KeepRangeModule() {
      super("Keep Range", "Keeps the server's copy of you a step behind in a fight", Category.COMBAT, -1);
      I = this;
      this.tag("bed wars", "sky wars");
   }

   @Override
   protected void onEnable() {
      this.saidRefused = "";
      this.saidBlockOwnsIt = false;
      this.wire = null;
      this.driving = false;
      this.forgetFight();
   }

   private void forgetFight() {
      this.theirSwingAtMs = 0L;
      this.watching = -1;
      this.lastSelf = null;
      this.retreatingUntilMs = 0L;
   }

   @Override
   protected void onDisable() {
      this.letGo("the module was switched off");
      TickBlink.setNpc(false);
      GhostModel.hide(this);
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.wire = null;
      this.ghost = null;
      this.show = 0.0F;
      this.forgetFight();
      GhostModel.hide(this);
   }

   private boolean theySwungRecently() {
      long at = this.theirSwingAtMs;
      return at != 0L && System.currentTimeMillis() - at <= 600L;
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundAnimatePacket animate
         && animate.getId() == this.watching
         && (animate.getAction() == 0 || animate.getAction() == 3)) {
         this.theirSwingAtMs = System.currentTimeMillis();
      }
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (this.visuals.get() && self != null && minecraft.level != null && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            double behind = this.behind();
            boolean worth = this.driving && TickBlink.npcHolding() && behind > 0.35;
            this.show = this.show + Math.clamp((worth ? 1.0F : 0.0F) - this.show, -0.18F, 0.18F);
            if (!(this.show <= 0.01F) && this.wire != null) {
               this.ghost = this.ghost == null ? this.wire : this.ghost.add(this.wire.subtract(this.ghost).scale(0.25));
               int argb = tint((float)Math.clamp(TickBlink.npcHeld() / Math.max(1.0, this.depth.get()), 0.0, 1.0));
               AABB body = GhostBody.moved(self.getBoundingBox(), self.position(), this.ghost);
               GhostModel.show(this, self, this.ghost, WorldRender.fade(argb, this.show));
               GhostBody.link(view, body, self.getBoundingBox(), argb, this.show);
               if (event.recording()) {
                  String text = String.format(Locale.ROOT, "%.1fm behind", behind);
                  int ink = WorldRender.fade(argb, this.show);
                  Vec3 above = body.getCenter().add(0.0, body.getYsize() * 0.5 + 0.35, 0.0);
                  float[] point = WorldRender.project(view, above.x, above.y, above.z);
                  if (point[2] == 1.0F) {
                     WorldRender.label(text, point[0], point[1], 9.0F, ink);
                  } else {
                     float[] cross = WorldRender.crosshair(view);
                     WorldRender.label(text, cross[0], cross[1] + 26.0F, 9.0F, ink);
                  }
               }
            } else {
               this.ghost = null;
               GhostModel.hide(this);
            }
         }
      } else {
         this.show = 0.0F;
         GhostModel.hide(this);
      }
   }

   private static int tint(float full) {
      int from = -986896;
      int to = -20416;
      int r = Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * full);
      int g = Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * full);
      int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * full);
      return 0xFF000000 | r << 16 | g << 8 | b;
   }

   @EventHandler
   private void onWire(PacketSentEvent event) {
      if (event.getPacket() instanceof ServerboundMovePlayerPacket move && move.hasPosition()) {
         this.wire = new Vec3(move.getX(0.0), move.getY(0.0), move.getZ(0.0));
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null) {
         Vec3 was = this.lastSelf;
         this.lastSelf = self.position();
         if (MeleeAura.blocking()) {
            if (!this.saidBlockOwnsIt) {
               this.saidBlockOwnsIt = true;
               Chat.send("Keep Range is off while your autoblock is blocking. Blocking slows you down too much for it to do anything.");
            }

            this.letGo("the autoblock has the block up");
         } else if (minecraft.screen != null) {
            this.letGo("a screen opened");
         } else if (self.hurtTime > 0) {
            this.letGo("you are taking hits");
         } else if (TickBlink.npcDroppedAgoMs() < 1000L) {
            this.letGo("the server just moved you");
         } else if (!ItemTags.melee(self.getMainHandItem())) {
            this.letGo("no weapon in hand");
         } else {
            Player target = this.target(self, level);
            if (target == null) {
               this.watching = -1;
               this.letGo("nobody is close enough");
            } else {
               this.watching = target.getId();
               if (!this.theySwungRecently() && Auras.activeTarget() != target) {
                  this.letGo("they are not swinging at you and you are not fighting them");
               } else {
                  if (TickBlink.npcCarryingAction()) {
                     TickBlink.blinkNpc();
                  }

                  long now = System.currentTimeMillis();
                  if (was != null && self.position().distanceTo(target.position()) - was.distanceTo(target.position()) > 0.05) {
                     this.retreatingUntilMs = now + 250L;
                  }

                  boolean retreating = now < this.retreatingUntilMs;
                  Vec3 eye = self.getEyePosition();
                  double slack = Math.max(this.behind(), TickBlink.perTickTravel());
                  double exposure = RotationUtils.closestPoint(target.getBoundingBox(), eye).distanceTo(eye) + slack;
                  double window = retreating ? this.range.get() : this.hitRange.get();
                  if (exposure > (this.driving ? window : window - 0.4)) {
                     this.letGo(retreating ? "too far out even to run from a hold" : "too far out to swing from a hold");
                  } else if (!TickBlink.borrow("Keep Range")) {
                     String refused = TickBlink.borrowRefusal();
                     if (!refused.equals(this.saidRefused)) {
                        this.saidRefused = refused;
                        Chat.send("Keep Range is waiting for Blink or a route to finish.");
                        Logger.info("keep range waiting, refused=" + refused);
                     }
                  } else {
                     TickBlink.setNpc(true);
                     TickBlink.setMaxCharge((int)this.depth.get());
                     TickBlink.setBlinkMessages(false);
                     TickBlink.setCooldownMs(0);
                     this.driving = true;
                     if (TickBlink.npcHeld() >= (int)this.depth.get() && TickBlink.npcHolding()) {
                        TickBlink.blinkNpc();
                     }
                  }
               }
            }
         }
      }
   }

   public double behind() {
      LocalPlayer self = Minecraft.getInstance().player;
      return this.isEnabled() && self != null && this.wire != null ? self.position().distanceTo(this.wire) : 0.0;
   }

   private Player target(LocalPlayer self, ClientLevel level) {
      if (Auras.activeTarget() instanceof Player other && this.usable(self, other)) {
         return other;
      } else {
         Player nearest = null;
         double best = this.range.get() * this.range.get();

         for (Player other : level.players()) {
            if (this.usable(self, other)) {
               double distance = self.distanceToSqr(other);
               if (distance < best) {
                  best = distance;
                  nearest = other;
               }
            }
         }

         return nearest;
      }
   }

   private boolean usable(LocalPlayer self, Player other) {
      return other != self && other.isAlive() && PvpAuraModule.enemy(other) && self.distanceTo(other) <= this.range.get();
   }

   private void letGo(String why) {
      if (this.driving && TickBlink.npcMode()) {
         if (TickBlink.npcHolding()) {
            Logger.debug("keep range let go: " + why);
            TickBlink.blinkNpc();
         }

         if (!TickBlink.npcHolding()) {
            TickBlink.handBack("Keep Range", why);
            TickBlink.setNpc(false);
            this.driving = false;
         }
      }
   }
}
