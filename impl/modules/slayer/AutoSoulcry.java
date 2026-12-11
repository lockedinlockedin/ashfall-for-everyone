package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.AbilityPress;
import com.notmeower.client.impl.utils.ItemTags;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.item.ItemStack;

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
public class AutoSoulcry {
   private static final String ABILITY = "Soulcry";
   static final String DEBUG = "soulcry";
   private static final long ATTACK_WINDOW_MS = 1000L;
   private static final long MARGIN_MS = 250L;
   private final NumberSetting cooldown;
   private volatile long lastAttackAt;
   private final AbilityPress clicker = new AbilityPress("soulcry");
   private long castAt;
   private int seen;
   private boolean requested;

   AutoSoulcry(NumberSetting cooldown) {
      this.cooldown = cooldown;
   }

   void reset() {
      this.clicker.reset();
      this.castAt = 0L;
      this.lastAttackAt = 0L;
      this.requested = false;
      this.seen = this.clicker.landed();
   }

   void tick(boolean deploying) {
      Minecraft minecraft = Minecraft.getInstance();
      this.clicker.beginTick();
      if (this.clicker.landed() != this.seen) {
         this.seen = this.clicker.landed();
         this.castAt = System.currentTimeMillis();
         Debug.chat("soulcry", "cast " + this.seen + " of Soulcry landed");
      }

      if (deploying) {
         this.clicker.settle();
      } else {
         LocalPlayer self = minecraft.player;
         if (self != null && minecraft.gameMode != null && minecraft.screen == null && self.isAlive()) {
            long now = System.currentTimeMillis();
            if (!this.requested && now - this.lastAttackAt > 1000L) {
               this.clicker.settle();
            } else {
               ItemStack held = self.getInventory().getSelectedItem();
               if (!ItemTags.hasAbility(held, "Soulcry")) {
                  this.requested = false;
                  this.clicker.settle();
               } else if (this.fresh()) {
                  this.requested = false;
                  this.clicker.settle();
               } else if (this.clicker.click("Soulcry can be cast")) {
                  this.requested = false;
                  Debug.log("soulcry", "pressing for Soulcry with " + describe(held) + ", attempt " + this.clicker.presses());
               }
            }
         } else {
            this.clicker.settle();
         }
      }
   }

   void sawAttack(ServerboundAttackPacket attack) {
      this.lastAttackAt = System.currentTimeMillis();
   }

   void sawPacket(Object packet) {
      this.clicker.sawPacket(packet);
   }

   boolean pressing() {
      return this.clicker.pressing();
   }

   boolean holding() {
      return this.clicker.holding();
   }

   int casts() {
      return this.clicker.landed();
   }

   void requestCast() {
      this.requested = true;
   }

   boolean fresh() {
      return this.castAt > 0L && System.currentTimeMillis() - this.castAt < (long)(this.cooldown.get() * 1000.0) + 250L;
   }

   private static String describe(ItemStack stack) {
      String id = ItemTags.skyblockId(stack);
      return id.isEmpty() ? stack.getHoverName().getString() : id;
   }
}
