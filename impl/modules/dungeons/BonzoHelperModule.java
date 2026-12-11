package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.autop3.P3Freeze;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.ItemTags;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

public class BonzoHelperModule extends Module {
   public static BonzoHelperModule I;
   public static final String DEBUG = "bonzo";
   private final NumberSetting delay = this.register(
      new NumberSetting("Freeze Delay", 0.0, 0.0, 5.0, 1.0, "t").describe("Ticks you keep moving after the shot before you freeze. 0 freezes right away.")
   );
   private final NumberSetting timeout = this.register(
      new NumberSetting("Launch Timeout", 1500.0, 100.0, 1500.0, 50.0, "ms")
         .describe("How long you're held in place waiting for the launch before it lets go.")
   );
   private boolean holding;
   private int pending;
   private int seen;
   private int held;

   public BonzoHelperModule() {
      super("Bonzo Helper", "Freezes you upon using the bonzo staff ability to make it more consistent", Category.DUNGEONS, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      this.letGo();
   }

   @EventHandler
   private void onSend(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundUseItemPacket use && use.getHand() == InteractionHand.MAIN_HAND) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self != null && minecraft.isSameThread() && !this.holding && this.pending <= 0 && !P3Freeze.holding()) {
            if (isStaff(self.getMainHandItem())) {
               this.seen = P3Freeze.velocities();
               int wait = (int)this.delay.get();
               if (wait > 0) {
                  this.pending = wait;
                  Debug.chat("bonzo", "bonzo helper: freezing in " + wait + " tick(s)");
               } else {
                  this.freeze();
               }
            }
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      if (this.pending > 0) {
         if (P3Freeze.velocities() != this.seen) {
            this.pending = 0;
            Debug.chat("bonzo", "bonzo helper: launched before the freeze was due");
         } else {
            if (--this.pending == 0) {
               if (P3Freeze.holding()) {
                  return;
               }

               this.freeze();
            }
         }
      } else if (this.holding) {
         if (P3Freeze.velocities() != this.seen) {
            Debug.chat("bonzo", "bonzo helper: launched " + this.held + " tick(s) into the freeze, by " + P3Freeze.lastLaunch());
            this.letGo();
         } else if (!P3Freeze.holding()) {
            this.holding = false;
         } else {
            if (++this.held > this.timeoutTicks()) {
               Logger.info("bonzo helper released, reason=no launch timeoutMs=" + Math.round(this.timeout.get()));
               this.letGo();
            }
         }
      }
   }

   private int timeoutTicks() {
      return (int)Math.round(this.timeout.get() / 50.0);
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.holding = false;
      this.pending = 0;
   }

   private void freeze() {
      P3Freeze.hold();
      this.holding = true;
      this.held = 0;
      Debug.chat("bonzo", "bonzo helper: frozen for the launch");
   }

   private void letGo() {
      this.pending = 0;
      if (this.holding) {
         this.holding = false;
         P3Freeze.release();
      }
   }

   public static int freezeDelay() {
      return I != null && I.isEnabled() ? (int)I.delay.get() : -1;
   }

   public static boolean isStaff(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         return ItemTags.skyblockId(stack).toUpperCase(Locale.ROOT).contains("BONZO_STAFF")
            ? true
            : stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains("bonzo's staff");
      } else {
         return false;
      }
   }
}
