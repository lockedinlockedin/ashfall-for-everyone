package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.MoveFix;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

public class MoveFixModule extends Module {
   public static MoveFixModule I;
   private static final String MODE_STRAFE = "45 Strafe";
   private static final String MODE_FUNNY = "Funny";
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "45 Strafe", "45 Strafe", "Funny")
         .describe("45 Strafe walks diagonally for a little extra speed. Funny spins you round for everyone else while you still walk where you look.")
   );
   private final NumberSetting offset = this.register(
      new NumberSetting("Offset", 45.0, 15.0, 45.0, 5.0, "°").describe("How far off your walking direction your body turns. 45 is the fastest.")
   );
   private final NumberSetting spinSpeed = this.register(
      new NumberSetting("Spin Speed", 45.0, 5.0, 120.0, 5.0, "°")
         .describe("How far you turn each tick. 45 is a full turn every 8 ticks, 120 is three a second.")
   );
   private final BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());
   private float side;
   private final float[] carry = new float[2];
   private long lastTurn = -1000L;
   private long ticks;
   private long airborneAt = -1000L;
   private boolean holding;
   private int heldTicks;
   private boolean sprintIntent;

   public MoveFixModule() {
      super("Move Fix", "Walks diagonally for the free 2% of speed", Category.MOVEMENT, -1, "45 Strafe");
      I = this;
      this.offset.visibleWhen(() -> this.mode.is("45 Strafe"));
      this.spinSpeed.visibleWhen(() -> this.mode.is("Funny"));
   }

   @Override
   protected void onDisable() {
      this.drop();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      this.ticks++;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null || minecraft.level == null) {
         this.drop();
      } else if (this.mode.is("Funny")) {
         this.spin(minecraft, self);
      } else {
         String refusal = this.refusal(minecraft, self);
         if (refusal != null) {
            if (this.debug.get() && this.holding) {
               Logger.debug("movefix dropped reason=" + refusal + " held=" + this.heldTicks + "t");
            }

            this.drop();
         } else {
            Options options = minecraft.options;
            float forward = MoveFix.impulse(options.keyUp.isDown(), options.keyDown.isDown());
            float strafe = MoveFix.impulse(options.keyLeft.isDown(), options.keyRight.isDown());
            float travel = (float)Math.toDegrees(MoveFix.direction(self.getYRot(), forward, strafe));
            if (this.side == 0.0F) {
               float from = RotationUtils.wireYaw(self);
               this.side = RotationUtils.angleBetween(from, 0.0F, travel + (float)this.offset.get(), 0.0F)
                     <= RotationUtils.angleBetween(from, 0.0F, travel - (float)this.offset.get(), 0.0F)
                  ? 1.0F
                  : -1.0F;
            }

            float want = travel + (float)this.offset.get() * this.side;
            float from = this.holding ? SilentAim.yaw() : RotationUtils.wireYaw(self);
            boolean turning = Math.abs(Mth.wrapDegrees(want - from)) > 1.0F;
            if (turning && this.ticks - this.lastTurn < 2L) {
               if (!this.holding) {
                  return;
               }

               want = from;
               turning = false;
            }

            float[] step = RotationUtils.snapStep(from, self.getXRot(), RotationUtils.unwrap(want, from), self.getXRot(), 360.0F, 180.0F, this.carry);
            if (!SilentAim.setYielding(step[0], step[1], this)) {
               if (this.debug.get() && this.holding) {
                  Logger.debug("movefix dropped reason=aim held by " + SilentAim.holder() + " held=" + this.heldTicks + "t");
               }

               this.drop();
            } else {
               if (turning) {
                  this.lastTurn = this.ticks;
               }

               if (!this.holding) {
                  this.carry[0] = 0.0F;
                  this.carry[1] = 0.0F;
                  this.heldTicks = 0;
               }

               this.holding = true;
               this.heldTicks++;
               if (this.debug.get() && this.heldTicks % 40 == 1) {
                  Logger.debug(
                     String.format(Locale.ROOT, "movefix holding travel=%.1f sent=%.1f side=%.0f held=%dt", travel, step[0], this.side, this.heldTicks)
                  );
               }
            }
         }
      }
   }

   private void spin(Minecraft minecraft, LocalPlayer self) {
      String refusal = this.spinRefusal(minecraft, self);
      if (refusal != null) {
         if (this.debug.get() && this.holding) {
            Logger.debug("movefix spin dropped reason=" + refusal + " held=" + this.heldTicks + "t");
         }

         this.drop();
      } else {
         Options options = minecraft.options;
         float from = this.holding ? SilentAim.yaw() : RotationUtils.wireYaw(self);
         float[] step = RotationUtils.snapStep(from, self.getXRot(), from + (float)this.spinSpeed.get(), self.getXRot(), 360.0F, 180.0F, this.carry);
         if (!SilentAim.setYielding(step[0], step[1], this)) {
            if (this.debug.get() && this.holding) {
               Logger.debug("movefix spin dropped reason=aim held by " + SilentAim.holder() + " held=" + this.heldTicks + "t");
            }

            this.drop();
         } else {
            SilentAim.straightenWalk(this);
            if (options.keyJump.isDown() && self.onGround()) {
               SilentAim.holdSprintOff(this);
            }

            if (options.keyUp.isDown() && !self.isMobilityRestricted() && (self.getFoodData().hasEnoughFood() || self.getAbilities().mayfly)) {
               if (self.isSprinting()) {
                  this.sprintIntent = true;
               }
            } else {
               this.sprintIntent = false;
            }

            if (!this.holding) {
               this.carry[0] = 0.0F;
               this.carry[1] = 0.0F;
               this.heldTicks = 0;
            }

            this.holding = true;
            this.heldTicks++;
            if (this.debug.get() && this.heldTicks % 40 == 1) {
               Logger.debug(
                  String.format(
                     Locale.ROOT, "movefix spinning sent=%.1f camera=%.1f sprint=%s held=%dt", step[0], self.getYRot(), self.isSprinting(), this.heldTicks
                  )
               );
            }
         }
      }
   }

   private String spinRefusal(Minecraft minecraft, LocalPlayer self) {
      if (minecraft.options != null && minecraft.gameMode != null) {
         Options options = minecraft.options;
         if (options.keyAttack.isDown() || options.keyUse.isDown() || self.isUsingItem() || minecraft.gameMode.isDestroying()) {
            return "clicking";
         } else {
            return !self.isPassenger() && !self.isFallFlying() ? null : "steering by heading";
         }
      } else {
         return "no options";
      }
   }

   public boolean spinSprint() {
      return this.holding && this.mode.is("Funny") && this.sprintIntent;
   }

   private String refusal(Minecraft minecraft, LocalPlayer self) {
      if (minecraft.options != null && minecraft.gameMode != null) {
         Options options = minecraft.options;
         if (MoveFix.impulse(options.keyUp.isDown(), options.keyDown.isDown()) == 0.0F
            && MoveFix.impulse(options.keyLeft.isDown(), options.keyRight.isDown()) == 0.0F) {
            return "not walking";
         } else if (options.keyShift.isDown() || self.isCrouching()) {
            return "crouching";
         } else if (options.keyAttack.isDown() || options.keyUse.isDown() || self.isUsingItem() || minecraft.gameMode.isDestroying()) {
            return "clicking";
         } else if (self.isPassenger()
            || self.getAbilities().flying
            || self.isFallFlying()
            || self.isInWater()
            || self.isInLava()
            || self.onClimbable()
            || self.isSwimming()) {
            return "not walking on foot";
         } else if (!self.onGround()) {
            this.airborneAt = this.ticks;
            return "airborne";
         } else if (this.ticks - this.airborneAt < 3L) {
            return "mid-hop";
         } else {
            return options.keyJump.isDown() ? "jumping" : null;
         }
      } else {
         return "no options";
      }
   }

   private void drop() {
      if (this.holding) {
         SilentAim.release(this);
      }

      this.holding = false;
      this.heldTicks = 0;
      this.sprintIntent = false;
      this.side = 0.0F;
      this.carry[0] = 0.0F;
      this.carry[1] = 0.0F;
   }

   public boolean holding() {
      return this.holding;
   }
}
