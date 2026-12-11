package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.rift.EasedAim;
import com.notmeower.client.impl.modules.slayer.AutoImpel.Order;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.VanillaClick;
import com.notmeower.client.impl.utils.VanillaClick.Result;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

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
class AutoImpel {
   private static final long ORDER_MS = 1800L;
   private static final int GIVE_UP_TICKS = 40;
   private static final int SNEAK_TICKS = 6;
   private static final float PITCH_SLACK = 6.0F;
   static final long REPEAT_MS = 2500L;
   private Order lastOrder;
   private long lastOrderAt = -4611686018427387904L;
   private volatile Order pending;
   private volatile long orderedAt;
   private final EasedAim aim = new EasedAim(this);
   private Order doing;
   private int ticks;
   private boolean sneakWasDown;
   private int done;
   private boolean releaseNext;

   boolean active() {
      return this.doing != null;
   }

   boolean wanting() {
      return this.doing != null || this.releaseNext || this.pending != null && System.currentTimeMillis() - this.orderedAt <= 1800L;
   }

   int done() {
      return this.done;
   }

   static Order parse(String title) {
      String text = title.toUpperCase(Locale.ROOT).replaceAll("§.", "");
      if (text.contains("CLICK UP")) {
         return Order.CLICK_UP;
      } else if (text.contains("CLICK DOWN")) {
         return Order.CLICK_DOWN;
      } else if (text.matches(".*\\bJUMP\\b.*")) {
         return Order.JUMP;
      } else {
         return text.matches(".*\\bSNEAK\\b.*") ? Order.SNEAK : null;
      }
   }

   synchronized void sawTitle(String text) {
      Order order = parse(text);
      long now = System.currentTimeMillis();
      if (order != null && this.fresh(order, now)) {
         this.pending = order;
         this.orderedAt = now;
         Logger.info("auto impel: title order=" + order + " text=\"" + text.replaceAll("§.", "") + "\"");
      }
   }

   synchronized boolean fresh(Order order, long now) {
      if (order == this.lastOrder && now - this.lastOrderAt < 2500L) {
         return false;
      } else {
         this.lastOrder = order;
         this.lastOrderAt = now;
         return true;
      }
   }

   void reset(Minecraft minecraft) {
      this.finish(minecraft);
      this.pending = null;
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   void tick(Minecraft minecraft, LocalPlayer self, boolean fight, boolean handBusy) {
      if (this.releaseNext) {
         this.releaseNext = false;
         this.done++;
         this.finish(minecraft);
      } else if (!fight) {
         this.reset(minecraft);
      } else {
         if (this.doing == null) {
            Order order = this.pending;
            if (order == null || handBusy) {
               return;
            }

            this.pending = null;
            if (System.currentTimeMillis() - this.orderedAt > 1800L) {
               return;
            }

            this.doing = order;
            this.ticks = 0;
            if (order == Order.SNEAK) {
               this.sneakWasDown = minecraft.options.keyShift.isDown();
            }
         }

         this.ticks++;
         if (this.ticks > 40) {
            Logger.warn("auto impel: gave up on " + this.doing + " after 40 ticks");
            this.finish(minecraft);
         } else {
            switch (this.doing.ordinal()) {
               case 0:
                  this.click(minecraft, self, -1);
                  break;
               case 1:
                  this.click(minecraft, self, 1);
                  break;
               case 2:
                  this.jump(minecraft, self);
                  break;
               case 3:
                  this.sneak(minecraft);
            }
         }
      }
   }

   private void jump(Minecraft minecraft, LocalPlayer self) {
      KeyMapping jump = minecraft.options.keyJump;
      if (this.ticks == 1) {
         if (!self.onGround()) {
            this.ticks = 0;
         } else {
            jump.setDown(true);
         }
      } else {
         jump.setDown(false);
         this.completed(minecraft);
      }
   }

   private void sneak(Minecraft minecraft) {
      if (this.ticks <= 6) {
         minecraft.options.keyShift.setDown(true);
      } else {
         minecraft.options.keyShift.setDown(this.sneakWasDown);
         this.completed(minecraft);
      }
   }

   private void click(Minecraft minecraft, LocalPlayer self, int sign) {
      float sentYaw = SilentAim.sentYaw(self);
      float sentPitch = SilentAim.sentPitch(self);
      Vec3 eye = self.getEyePosition();
      double yaw = Math.toRadians(sentYaw);
      Vec3 point = eye.add(-Math.sin(yaw) * 0.05, -sign * 5.0, Math.cos(yaw) * 0.05);
      boolean there = SilentAim.heldBy(this) && Math.abs(sentPitch - sign * 89.4F) <= 6.0F;
      if (there && VanillaClick.ready(minecraft)) {
         SilentAim.set(sentYaw, sentPitch, this, true);
         Result result = VanillaClick.rightClick(minecraft, self, pick -> pick.getType() != Type.ENTITY);
         if (result.clicked()) {
            Logger.info("auto impel: " + this.doing + " clicked at pitch=" + Math.round(sentPitch) + " pick=" + result.pick().getType());
            this.releaseNext = true;
         }
      } else {
         this.aim.step(eye, point, sentYaw, sentPitch, 0.6F);
      }
   }

   private void completed(Minecraft minecraft) {
      this.done++;
      this.finish(minecraft);
   }

   private void finish(Minecraft minecraft) {
      this.releaseNext = false;
      if (this.doing == Order.JUMP) {
         minecraft.options.keyJump.setDown(false);
      } else if (this.doing == Order.SNEAK) {
         minecraft.options.keyShift.setDown(this.sneakWasDown);
      }

      this.aim.release();
      this.doing = null;
      this.ticks = 0;
   }
}
