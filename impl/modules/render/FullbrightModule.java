package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.impl.events.PreClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public final class FullbrightModule extends Module {
   public static FullbrightModule I;

   public FullbrightModule() {
      super("Fullbright", "No more darkness :)", Category.RENDER, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      apply();
   }

   @Override
   protected void onDisable() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         minecraft.player.removeEffect(MobEffects.NIGHT_VISION);
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      apply();
   }

   private static void apply() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         MobEffectInstance current = minecraft.player.getEffect(MobEffects.NIGHT_VISION);
         if (current == null || current.endsWithin(900)) {
            minecraft.player.forceAddEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1000, 0, false, false), null);
         }

         if (minecraft.player.hasEffect(MobEffects.DARKNESS)) {
            minecraft.player.removeEffect(MobEffects.DARKNESS);
         }
      }
   }
}
