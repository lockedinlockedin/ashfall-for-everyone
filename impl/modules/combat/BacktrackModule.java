package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.Auras;
import com.notmeower.client.impl.utils.Backtrack;
import com.notmeower.client.render.threed.GhostBody;
import com.notmeower.client.render.threed.GhostModel;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class BacktrackModule extends Module {
   public static BacktrackModule I;
   private final NumberSetting delay = this.register(
      new NumberSetting("Delay", 150.0, 0.0, 400.0, 10.0, "ms").describe("How far in the past the player you are fighting is shown.")
   );
   private final BooleanSetting whileFighting = this.register(
      new BooleanSetting("Only While Fighting", true).describe("Only lags them while an aura has hold of them or you are holding the attack key.")
   );
   private final NumberSetting range = this.register(
      new NumberSetting("Range", 6.0, 1.0, 12.0, 0.5, "b").describe("How close they have to be before they are lagged.")
   );
   private final BooleanSetting hitSelect = this.register(
      new BooleanSetting("Hit Select", true)
         .describe("Your aura aims at where they really are rather than at the body on screen, so your own hits still land while they are shown late.")
   );
   private final BooleanSetting visuals = this.register(
      new BooleanSetting("Visuals", true).describe("Shows where they really are while you aim at where they were.")
   );
   private float show;

   public BacktrackModule() {
      super("Backtrack", "Shows the player you are fighting slightly in the past", Category.COMBAT, -1);
      I = this;
      this.tag("bed wars", "sky wars");
   }

   public static boolean hitSelecting() {
      return I != null && I.isEnabled() && I.hitSelect.get();
   }

   public void testDelay(long ms) {
      this.delay.set(ms);
   }

   public void testOnlyWhileFighting(boolean on) {
      this.whileFighting.set(on);
   }

   public void testHitSelect(boolean on) {
      this.hitSelect.set(on);
   }

   @Override
   protected void onDisable() {
      Backtrack.disarm();
      this.show = 0.0F;
      GhostModel.hide(this);
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.visuals.get() && minecraft.player != null && minecraft.level != null && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            Entity target = Backtrack.armed() ? minecraft.level.getEntity(Backtrack.target()) : null;
            Vec3 real = target == null ? null : Backtrack.realPosition(target);
            boolean worth = real != null && Backtrack.held() > 0 && real.distanceToSqr(target.position()) > 0.04;
            this.show = this.show + Math.clamp((worth ? 1.0F : 0.0F) - this.show, -0.18F, 0.18F);
            if (!(this.show <= 0.01F) && target != null && real != null) {
               AABB shown = target.getBoundingBox();
               AABB body = GhostBody.moved(shown, target.position(), real);
               int argb = -10434305;
               GhostModel.show(this, target, real, WorldRender.fade(argb, this.show));
               GhostBody.link(view, body, shown, argb, this.show);
               if (event.recording()) {
                  WorldRender.label(
                     view,
                     Math.round(this.delay.get()) + "ms behind",
                     body.getCenter().add(0.0, body.getYsize() * 0.5 + 0.35, 0.0),
                     9.0F,
                     WorldRender.fade(argb, this.show)
                  );
               }
            } else {
               GhostModel.hide(this);
            }
         }
      } else {
         this.show = 0.0F;
         GhostModel.hide(this);
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null && minecraft.screen == null) {
         Player target = this.target(minecraft, self);
         if (target == null) {
            Backtrack.disarm();
         } else if (!worthHolding(self, target)) {
            Backtrack.disarm();
         } else {
            Backtrack.arm(target.getId(), (long)this.delay.get());
         }
      } else {
         Backtrack.disarm();
      }
   }

   private static boolean worthHolding(LocalPlayer self, Player target) {
      Vec3 real = Backtrack.realPosition(target);
      if (real == null) {
         return true;
      } else {
         Vec3 eye = self.getEyePosition();
         return eye.distanceToSqr(real) >= eye.distanceToSqr(target.position());
      }
   }

   private Player target(Minecraft minecraft, LocalPlayer self) {
      if (Auras.activeTarget() instanceof Player other && this.usable(self, other)) {
         return other;
      } else if (this.whileFighting.get() && !minecraft.options.keyAttack.isDown()) {
         return null;
      } else {
         return minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player looked && this.usable(self, looked) ? looked : null;
      }
   }

   private boolean usable(LocalPlayer self, Player other) {
      return other != self && other.isAlive() && PvpAuraModule.enemy(other) && self.distanceTo(other) <= this.range.get();
   }
}
