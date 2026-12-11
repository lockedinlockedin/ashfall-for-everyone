package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.KeyState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class WTapModule extends Module {
   public static WTapModule I;
   private int ticksHeld;
   private boolean suppressing;

   public WTapModule() {
      super("W-Tap", "Drops sprint for a tick before each hit, for full knockback", Category.COMBAT, -1);
      I = this;
      this.tag("bed wars", "sky wars");
   }

   @Override
   protected void onDisable() {
      this.release(Minecraft.getInstance());
      this.ticksHeld = 0;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null || minecraft.level == null || minecraft.options == null || minecraft.screen != null) {
         this.release(minecraft);
         this.ticksHeld = 0;
      } else if (!self.isSprinting() || !MeleeAura.hitDueNextTick()) {
         this.release(minecraft);
         this.ticksHeld = 0;
      } else if (MeleeAura.blockingOrWanted()) {
         this.release(minecraft);
         this.ticksHeld = 0;
      } else if (this.ticksHeld >= 1) {
         this.release(minecraft);
      } else {
         minecraft.options.keyUp.setDown(false);
         this.suppressing = true;
         this.ticksHeld++;
      }
   }

   private void release(Minecraft minecraft) {
      if (this.suppressing && minecraft.options != null) {
         this.suppressing = false;
         KeyState.restore(minecraft, minecraft.options.keyUp, false);
      }
   }
}
