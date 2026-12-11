package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.autop3.P3Align;
import com.notmeower.client.autop3.P3Align$Mode;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.Align;
import com.notmeower.client.impl.utils.Align$Mode;
import com.notmeower.client.impl.utils.Blink;
import com.notmeower.client.impl.utils.Setbacks;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

public class AlignModule extends Module {
   public static AlignModule I;
   private static final String MODE_PORTED = "Ported";
   private static final String MODE_BLINK = "Blink";
   private static final String MODE_WALK = "Walk";
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "Ported", "Ported", "Blink", "Walk")
         .describe("Three ways to get to the middle of a block. Try another if one doesn't work well.")
   );
   private final BooleanSetting instant = this.register(
      new BooleanSetting("Instant", false).describe("Does the whole align in one tick instead of three. Ported mode only.")
   );
   private int lastSetbacks;
   private double[] pendingTarget;
   private boolean refused;

   public AlignModule() {
      super("Align", "Aligns you to the middle of a block", Category.MOVEMENT, -1);
      I = this;
      this.instant.visibleWhen(() -> this.mode.is("Ported"));
   }

   public void engageAt(double x, double z) {
      this.pendingTarget = new double[]{x, z};
      this.setEnabled(true);
   }

   @Override
   protected void onEnable() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      double[] target = this.pendingTarget;
      this.pendingTarget = null;
      this.refused = false;
      if (player == null) {
         this.refused = true;
      } else if (Blink.active()) {
         Toasts.warn("Align", "An align or a stop is still holding your packets, wait for it");
         this.refused = true;
      } else if (!player.onGround()) {
         Toasts.warn("Align", "Not on the ground");
         this.refused = true;
      } else {
         this.lastSetbacks = Setbacks.total;
         double x = target == null ? Mth.floor(player.getX()) + 0.5 : target[0];
         double z = target == null ? Mth.floor(player.getZ()) + 0.5 : target[1];
         if (this.mode.is("Ported")) {
            P3Align.setMode(this.instant.get() ? P3Align$Mode.INSTANT : P3Align$Mode.IMPULSE);
            P3Align.alignTo(x, z);
         } else {
            Align.setMode(this.mode.is("Walk") ? Align$Mode.WALK : Align$Mode.BLINK);
            Align.engage(player, x, z);
         }
      }
   }

   @Override
   protected void onDisable() {
      Align.release();
      P3Align.cancel();
      P3Align.setMode(P3Align$Mode.IMPULSE);
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      if (this.refused) {
         this.refused = false;
         this.setEnabled(false);
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer player = minecraft.player;
         if (player == null || minecraft.level == null || minecraft.getConnection() == null) {
            this.setEnabled(false);
         } else if (Setbacks.total != this.lastSetbacks) {
            this.lastSetbacks = Setbacks.total;
            Toasts.warn("Align", "You got moved, stopped");
            this.setEnabled(false);
         } else if (player.isDeadOrDying()) {
            this.setEnabled(false);
         } else {
            boolean done;
            if (this.mode.is("Ported")) {
               P3Align.onTick();
               done = !P3Align.busy() && !P3Align.settling();
            } else {
               done = Align.onClientTick(player);
            }

            if (done) {
               this.report(player);
               this.setEnabled(false);
            }
         }
      }
   }

   public void onKnockback() {
      if (this.isEnabled()) {
         Toasts.warn("Align", "Took knockback, stopped");
         this.setEnabled(false);
      }
   }

   public void onPositionCorrection() {
      if (this.isEnabled()) {
         Toasts.warn("Align", "You got moved, stopped");
         this.setEnabled(false);
      }
   }

   private void report(LocalPlayer player) {
      double left = this.mode.is("Ported") ? P3Align.error(player) : Align.error(player);
      Logger.info(String.format(Locale.ROOT, "align done, mode=%s residual=%.4f", this.mode.get(), left));
      Toasts.info("Align", "Centred.");
   }
}
