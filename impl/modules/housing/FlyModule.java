package com.notmeower.client.impl.modules.housing;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.PreClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;

public class FlyModule extends Module {
   public static FlyModule I;
   private static final float VANILLA_FLY_SPEED = 0.05F;
   private final NumberSetting speed = this.register(
      new NumberSetting("Speed", 2.0, 1.0, 10.0, 0.1, "x").describe("How fast you fly, as a multiple of normal creative flight.")
   );
   private final BooleanSetting force = this.register(
      new BooleanSetting("Force", true).describe("Lets you fly even where the server doesn't allow it. Off, it only changes your fly speed.")
   );
   private boolean hadMayFly;
   private boolean wasFlying;
   private float hadFlyingSpeed = 0.05F;
   private boolean captured;

   public FlyModule() {
      super("Fly", "Fly like it's creative", Category.HOUSING, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      this.captured = false;
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         this.capture(player.getAbilities());
      }
   }

   private void capture(Abilities abilities) {
      this.hadMayFly = abilities.mayfly;
      this.wasFlying = abilities.flying;
      this.hadFlyingSpeed = abilities.getFlyingSpeed();
      this.captured = true;
   }

   @Override
   protected void onDisable() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null && this.captured) {
         this.captured = false;
         Abilities abilities = player.getAbilities();
         abilities.mayfly = this.hadMayFly;
         abilities.flying = this.wasFlying && this.hadMayFly;
         abilities.setFlyingSpeed(this.hadFlyingSpeed);
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         Abilities abilities = player.getAbilities();
         if (!this.captured) {
            this.capture(abilities);
         }

         if (this.force.get()) {
            abilities.mayfly = true;
         }

         if (abilities.mayfly) {
            abilities.flying = true;
            abilities.setFlyingSpeed(0.05F * (float)this.speed.get());
         }
      }
   }
}
