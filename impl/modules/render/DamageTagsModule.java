package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import com.notmeower.client.impl.modules.render.DamageTagsModule.Tag;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

public class DamageTagsModule extends Module {
   private static final double RANGE = 50.0;
   private static final double SPREAD_MIN = 0.15;
   private static final double SPREAD_MAX = 0.65;
   private static final double DROP_MIN = 0.1;
   private static final double DROP_MAX = 0.45;
   private static final double RISE_MIN = 0.35;
   private static final double RISE_MAX = 0.7;
   private static final long FADE_MS = 200L;
   private static final int HEAL = -14221530;
   private static final int HEAVY = -55770;
   private static final int MEDIUM = -12250;
   private static final int LIGHT = -218;
   private final NumberSetting length = this.register(new NumberSetting("Length", 1.0, 0.3, 3.0, 0.1, "s").describe("How long each number stays up."));
   private final NumberSetting scale = this.register(new NumberSetting("Scale", 1.0, 0.5, 2.0, 0.1, "x").describe("How big the numbers are."));
   private final BooleanSetting showHeal = this.register(new BooleanSetting("Show Heals", true).describe("Also shows health coming back, in green."));
   private final BooleanSetting showMobs = this.register(new BooleanSetting("Show Mobs", true).describe("Also shows damage on mobs, not only on players."));
   private final BooleanSetting hearts = this.register(
      new BooleanSetting("Hearts", false).describe("Counts in hearts instead of health points, so a full hit reads 2 rather than 4.")
   );
   private final BooleanSetting coloured = this.register(
      new BooleanSetting("Colour By Size", true).describe("Yellow for a light hit, orange for a solid one, red for a heavy one or a kill. Off is all white.")
   );
   private final Int2FloatOpenHashMap lastHealth = new Int2FloatOpenHashMap();
   private final List<Tag> tags = new ArrayList();

   public DamageTagsModule() {
      super("Damage Tags", "Floats the damage numbers of every hit you see", Category.RENDER, -1);
      this.tag("bed wars", "sky wars");
      this.lastHealth.defaultReturnValue(Float.NaN);
   }

   @Override
   protected void onDisable() {
      this.lastHealth.clear();
      this.tags.clear();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.lastHealth.clear();
      this.tags.clear();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null) {
         long now = System.currentTimeMillis();
         long life = (long)(this.length.get() * 1000.0);

         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof LivingEntity living
               && living != self
               && !(living instanceof ArmorStand)
               && !(self.distanceToSqr(living) > 2500.0)
               && !(living instanceof Player player ? AntiBotModule.isBot(player) : !this.showMobs.get())) {
               float health = living.getHealth() + living.getAbsorptionAmount();
               float last = this.lastHealth.get(living.getId());
               if (!Float.isNaN(last) && health != last) {
                  float delta = health - last;
                  if (delta < 0.0F || this.showHeal.get()) {
                     this.tags.add(new Tag(delta, living.getEyePosition(), delta < 0.0F && living.deathTime > 0, now, this.hearts.get()));
                  }
               }

               if (living.deathTime > 0) {
                  this.lastHealth.remove(living.getId());
               } else {
                  this.lastHealth.put(living.getId(), health);
               }
            }
         }

         if (!this.tags.isEmpty()) {
            this.tags.removeIf(tag -> now - tag.born > life);
         }
      }
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!this.tags.isEmpty() && !minecraft.options.hideGui && Screens.worldOverlaysVisible()) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            long now = System.currentTimeMillis();
            long life = (long)(this.length.get() * 1000.0);
            float size = 9.0F * (float)this.scale.get();
            boolean tint = this.coloured.get();

            for (Tag tag : this.tags) {
               long age = now - tag.born;
               if (age >= 0L && age <= life) {
                  double progress = Math.min(1.0, (double)age / life);
                  double rise = tag.rise * (1.0 - (1.0 - progress) * (1.0 - progress));
                  int alpha = 255;
                  long fadeStart = life - 200L;
                  if (age > fadeStart) {
                     alpha = (int)(255.0 * (1.0 - Math.min(1.0, (age - fadeStart) / 200.0)));
                  }

                  if (alpha > 4) {
                     int argb = (tint ? tag.colour() : -1) & 16777215 | alpha << 24;
                     WorldRender.label(view, tag.text, tag.at.add(0.0, rise, 0.0), size, argb);
                  }
               }
            }
         }
      }
   }

   private static double between(double low, double high) {
      return low + (high - low) * Math.random();
   }

   private static double side() {
      return Math.random() < 0.5 ? -1.0 : 1.0;
   }
}
