package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.modules.movement.FullStopModule.1;
import com.notmeower.client.impl.utils.Blink;
import com.notmeower.client.impl.utils.FullStop;
import com.notmeower.client.impl.utils.FullStop$AirMode;
import com.notmeower.client.impl.utils.Setbacks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class FullStopModule extends Module {
   public static FullStopModule I;
   private static final String MODE_COUNTER = "Counter";
   private static final String MODE_STOP = "Stop";
   private static final String MODE_HOVER = "Hover";
   private ModeSetting airMode = this.register(
      new ModeSetting("Air Mode", "Counter", "Counter", "Stop", "Hover")
         .describe("What to do when the key is pressed in mid-air: cancel your speed, stop dead, or hang there.")
   );
   private int lastSetbacks;
   private boolean refused;

   public FullStopModule() {
      super("Full Stop", "Attempts to instantly stop player momentum", Category.MOVEMENT, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      this.refused = false;
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         this.refused = true;
      } else if (Blink.active()) {
         Toasts.warn("Full Stop", "An align or a stop is still holding your packets, wait for it");
         this.refused = true;
      } else if (FullStop.routeHolding()) {
         Toasts.warn("Full Stop", "A route is stopping you right now");
         this.refused = true;
      } else {
         this.lastSetbacks = Setbacks.total;
         FullStop.setAirMode(this.mode());
         FullStop.engage(player);
      }
   }

   @Override
   protected void onDisable() {
      if (!FullStop.routeHolding()) {
         FullStop.release();
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      if (this.refused) {
         this.refused = false;
         this.setEnabled(false);
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer player = minecraft.player;
         if (player != null && minecraft.level != null && minecraft.getConnection() != null) {
            FullStop.setAirMode(this.mode());
            if (Setbacks.total != this.lastSetbacks) {
               this.lastSetbacks = Setbacks.total;
               Toasts.warn("Full Stop", "You got moved, let go");
               this.setEnabled(false);
            } else if (player.isDeadOrDying()) {
               this.setEnabled(false);
            } else {
               FullStop.onClientTick(player);
            }
         } else {
            if (FullStop.engaged()) {
               FullStop.release();
               this.setEnabled(false);
            }
         }
      }
   }

   public void onKnockback() {
      FullStop.onKnockback();
      if (this.isEnabled()) {
         Toasts.warn("Full Stop", "Took knockback, let go");
         this.setEnabled(false);
      }
   }

   public void onPositionCorrection() {
      FullStop.onPositionCorrection();
      if (this.isEnabled()) {
         Toasts.warn("Full Stop", "You got moved, let go");
         this.setEnabled(false);
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   public void configureAir(FullStop$AirMode mode) {
      this.airMode.setValue(switch (1.$SwitchMap$com$notmeower$client$impl$utils$FullStop$AirMode[mode.ordinal()]) {
         case 1 -> "Stop";
         case 2 -> "Hover";
         case 3 -> "Counter";
         default -> throw new MatchException(null, null);
      });
      FullStop.setAirMode(mode);
   }

   public int drips() {
      return FullStop.dripCount();
   }

   private FullStop$AirMode mode() {
      String var1 = this.airMode.get();

      return switch (var1) {
         case "Stop" -> FullStop$AirMode.STOP;
         case "Hover" -> FullStop$AirMode.HOVER;
         default -> FullStop$AirMode.COUNTER;
      };
   }

   public static FullStop$AirMode airMode() {
      return I == null ? FullStop$AirMode.COUNTER : I.mode();
   }
}
