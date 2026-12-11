package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.BorderlessWindow;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;

public class QolVisualsModule extends Module {
   public static QolVisualsModule I;
   private final BooleanSetting explosions = this.register(new BooleanSetting("No explosions", true).describe("Hides explosion effects."));
   private final BooleanSetting fireOverlay = this.register(
      new BooleanSetting("No fire overlay", true).describe("Hides the fire covering your screen while you're burning.")
   );
   private final BooleanSetting burningEntities = this.register(
      new BooleanSetting("No burning entities", false).describe("Hides the flames drawn on burning mobs and players.")
   );
   private final BooleanSetting inBlockOverlay = this.register(
      new BooleanSetting("See out of blocks", false).describe("Lets you see out when your head is inside a block.")
   );
   private final BooleanSetting potionSwirls = this.register(new BooleanSetting("No potion swirls", true).describe("Hides the swirls potions put around you."));
   private final BooleanSetting fireworks = this.register(new BooleanSetting("No fireworks", false).describe("Hides firework effects."));
   private final BooleanSetting portals = this.register(
      new BooleanSetting("No portal & enchant glyphs", false).describe("Hides the drifting portal and enchanting-table symbols.")
   );
   private final BooleanSetting smoke = this.register(new BooleanSetting("No smoke", false).describe("Hides smoke particles."));
   private final BooleanSetting splashes = this.register(new BooleanSetting("No potion splashes", false).describe("Hides the cloud a thrown potion makes."));
   private final BooleanSetting blockBreak = this.register(
      new BooleanSetting("No block break particles", false).describe("Hides the particles from mining and breaking blocks.")
   );
   private final BooleanSetting fog = this.register(new BooleanSetting("No fog", false).describe("Removes the distance fog on islands."));
   private final BooleanSetting worldTint = this.register(
      new BooleanSetting("No world tint", false).describe("Removes the island's colour tint. This is separate from the fog.")
   );
   private final BooleanSetting damageTilt = this.register(
      new BooleanSetting("No Damage Tilt", false).describe("Stops the camera lurching when you take a hit.")
   );
   private final BooleanSetting borderless = this.register(
      new BooleanSetting("Windowless fullscreen", false).describe("Fullscreen you can alt-tab out of without the screen going dark.")
   );
   private final NumberSetting nameTagRange = this.register(
      new NumberSetting("Name tag range", 64.0, 4.0, 64.0, 1.0, "blocks").describe("How far away mob names are still shown. Lower can help FPS in busy rooms.")
   );
   private final NumberSetting armorStandRange = this.register(
      new NumberSetting("Armor stand range", 0.0, 0.0, 128.0, 4.0, "blocks")
         .describe("How far away the invisible stands holding mob names still render. 0 uses the game's default.")
   );

   public QolVisualsModule() {
      super("QoL Visuals", "Many QOL visual improvements", Category.RENDER, -1);
      I = this;
   }

   public static double nameTagRangeSq() {
      QolVisualsModule self = I;
      if (self != null && self.isEnabled()) {
         double range = self.nameTagRange.get();
         return range >= 64.0 ? Double.MAX_VALUE : range * range;
      } else {
         return Double.MAX_VALUE;
      }
   }

   public static double armorStandRangeSq() {
      QolVisualsModule self = I;
      if (self != null && self.isEnabled()) {
         double range = self.armorStandRange.get();
         return range <= 0.0 ? Double.MAX_VALUE : range * range;
      } else {
         return Double.MAX_VALUE;
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      BorderlessWindow.set(this.borderless.get());
   }

   @Override
   protected void onDisable() {
      BorderlessWindow.set(false);
   }

   public static boolean hides(ParticleOptions options) {
      if (I != null && I.isEnabled() && options != null) {
         ParticleType<?> type = options.getType();
         if (type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER) {
            return I.explosions.get();
         } else if (type == ParticleTypes.ENTITY_EFFECT) {
            return I.potionSwirls.get();
         } else if (type == ParticleTypes.FIREWORK || type == ParticleTypes.FLASH) {
            return I.fireworks.get();
         } else if (type == ParticleTypes.PORTAL || type == ParticleTypes.REVERSE_PORTAL || type == ParticleTypes.ENCHANT) {
            return I.portals.get();
         } else if (type == ParticleTypes.SMOKE
            || type == ParticleTypes.LARGE_SMOKE
            || type == ParticleTypes.WHITE_SMOKE
            || type == ParticleTypes.CAMPFIRE_COSY_SMOKE
            || type == ParticleTypes.CAMPFIRE_SIGNAL_SMOKE) {
            return I.smoke.get();
         } else if (type == ParticleTypes.SPLASH || type == ParticleTypes.EFFECT || type == ParticleTypes.INSTANT_EFFECT) {
            return I.splashes.get();
         } else {
            return type != ParticleTypes.BLOCK && type != ParticleTypes.BLOCK_CRUMBLE ? false : I.blockBreak.get();
         }
      } else {
         return false;
      }
   }

   public static boolean hidesBlockBreak() {
      return I != null && I.isEnabled() && I.blockBreak.get();
   }

   public static boolean hidesExplosions() {
      return I != null && I.isEnabled() && I.explosions.get();
   }

   public static boolean hidesFireOverlay() {
      return I != null && I.isEnabled() && I.fireOverlay.get();
   }

   public static boolean seesOutOfBlocks() {
      return I != null && I.isEnabled() && I.inBlockOverlay.get();
   }

   public static boolean hidesEntityFire() {
      return I != null && I.isEnabled() && I.burningEntities.get();
   }

   public static boolean hidesFog() {
      return I != null && I.isEnabled() && I.fog.get();
   }

   public static boolean hidesDamageTilt() {
      return I != null && I.isEnabled() && I.damageTilt.get();
   }

   public static boolean hidesWorldTint() {
      return I != null && I.isEnabled() && I.worldTint.get();
   }
}
