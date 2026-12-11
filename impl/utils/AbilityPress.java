package com.notmeower.client.impl.utils;

import com.mojang.blaze3d.platform.InputConstants;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.mixin.AccessorMinecraft;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;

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
public final class AbilityPress {
   private static final long HOLD_TICKS = 4L;
   private static final long WAIT_TICKS = 20L;
   private final String debug;
   private boolean pressed;
   private long holdSince = -1L;
   private long tick;
   private long pressedOnTick = Long.MIN_VALUE;
   private String became;
   private int presses;
   private int landed;
   private long waitingSince = Long.MIN_VALUE;
   private int readyAt;
   private boolean taps;

   public AbilityPress(String debugTag) {
      this.debug = debugTag;
   }

   public AbilityPress readyWhenDelayReaches(int ticks) {
      this.readyAt = ticks;
      return this;
   }

   public AbilityPress taps() {
      this.taps = true;
      return this;
   }

   public void beginTick() {
      this.tick++;
      this.release();
   }

   public boolean click(String why) {
      if (!this.holding()) {
         this.holdSince = this.tick;
         Debug.log(this.debug, "asking the aura to hold so " + why);
         return false;
      } else if (this.tick <= this.holdSince) {
         return false;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.options.keyUse.isDown()) {
            Debug.state(this.debug, "press", "refused — the use key is already held down");
            return false;
         } else if (this.taps ? minecraft.player == null || !minecraft.player.isUsingItem() : this.ready(minecraft)) {
            this.waitingSince = Long.MIN_VALUE;
            this.became = null;
            if (this.taps) {
               KeyMapping.click(InputConstants.getKey(minecraft.options.keyUse.saveString()));
            } else {
               minecraft.options.keyUse.setDown(true);
            }

            this.pressed = true;
            this.pressedOnTick = this.tick;
            this.presses++;
            this.holdSince = this.tick;
            return true;
         } else {
            if (this.waitingSince == Long.MIN_VALUE) {
               this.waitingSince = this.tick;
            }

            if (this.tick - this.waitingSince > 20L) {
               Debug.state(this.debug, "press", "gave up waiting for vanilla to be ready");
               this.waitingSince = Long.MIN_VALUE;
               this.settle();
               return false;
            } else {
               this.holdSince = this.tick - 1L;
               Debug.state(this.debug, "press", "waiting — vanilla is not ready to use yet");
               return false;
            }
         }
      }
   }

   public void arm(String why) {
      if (!this.holding()) {
         Debug.log(this.debug, "asking the aura to hold so " + why);
      }

      this.holdSince = this.tick;
   }

   private boolean ready(Minecraft minecraft) {
      return ((AccessorMinecraft)minecraft).ashfall$rightClickDelay() <= this.readyAt && (minecraft.player == null || !minecraft.player.isUsingItem());
   }

   public boolean pressing() {
      return this.pressed;
   }

   public boolean holding() {
      return this.holdSince >= 0L && this.tick - this.holdSince <= 4L;
   }

   public void settle() {
      this.holdSince = -1L;
   }

   public int presses() {
      return this.presses;
   }

   public int landed() {
      return this.landed;
   }

   public long tick() {
      return this.tick;
   }

   public void sawPacket(Object packet) {
      if (this.tick == this.pressedOnTick) {
         if (packet instanceof ServerboundUseItemPacket) {
            this.became = "USE_ITEM — a right click at air, which is what Hypixel fires an ability on";
            this.landed++;
         } else if (packet instanceof ServerboundInteractPacket) {
            this.became = "INTERACT at a mob — Hypixel does not fire item abilities on those, so this will not have landed";
         } else {
            if (!(packet instanceof ServerboundUseItemOnPacket)) {
               return;
            }

            this.became = "USE_ITEM_ON at a block";
            this.landed++;
         }

         Debug.chat(this.debug, "press became " + this.became);
      }
   }

   public void reset() {
      this.release();
      this.holdSince = -1L;
      this.tick = 0L;
      this.pressedOnTick = Long.MIN_VALUE;
      this.waitingSince = Long.MIN_VALUE;
   }

   private void release() {
      if (this.pressed) {
         this.pressed = false;
         if (!this.taps) {
            Minecraft.getInstance().options.keyUse.setDown(false);
         }

         if (this.became == null) {
            Debug.chat(this.debug, "press produced NO packet — startUseItem was cancelled or never ran; check the aura's input suppression and rightClickDelay");
         }
      }
   }
}
