package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.threed.WeatherPass;
import com.notmeower.client.render.threed.WeatherPass$Style;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public class AmbianceModule extends Module {
   public static AmbianceModule I;
   private static final String ASH = "Ash Bits";
   private static final String SNOW = "Snow";
   private static final String FAIRY = "Fairy Dust";
   private static final String WATER = "Water";
   private static final String ELECTRICITY = "Electricity";
   private static final float[] DUNGEON_CLIP = new float[]{-201.0F, -201.0F, -9.0F, -9.0F};
   private final HeaderSetting tintSection = this.register(new HeaderSetting("Screen Tint"));
   private final BooleanSetting tint = this.register(
      new BooleanSetting("Tint", false).describe("Lays a colour over the whole screen, under the HUD. Black makes the game darker.")
   );
   private final RgbSetting tintColor = this.register(new RgbSetting("Tint Color", -16777216).describe("The colour the screen is tinted."));
   private final NumberSetting tintStrength = this.register(
      new NumberSetting("Tint Strength", 25.0, 0.0, 100.0, 1.0, "%").describe("How strong the tint is. 0 leaves the screen as it is.")
   );
   private final HeaderSetting fogSection = this.register(new HeaderSetting("Fog"));
   private final BooleanSetting fog = this.register(
      new BooleanSetting("Custom Fog", false).describe("Replaces the game's fog with your own colour and thickness.")
   );
   private final RgbSetting fogColor = this.register(new RgbSetting("Fog Color", -4932408).describe("The colour of the fog."));
   private final NumberSetting fogIntensity = this.register(
      new NumberSetting("Fog Intensity", 30.0, 0.0, 100.0, 1.0, "%").describe("How thick the fog is. Higher hides things closer to you.")
   );
   private final HeaderSetting weatherSection = this.register(new HeaderSetting("Weather"));
   private final BooleanSetting weather = this.register(
      new BooleanSetting("Custom Weather", false).describe("Fills the air around you with particles, indoors too. In a dungeon only inside the dungeon.")
   );
   private final ModeSetting style = this.register(
      new ModeSetting("Weather Style", "Snow", "Ash Bits", "Snow", "Fairy Dust", "Water", "Electricity")
         .describe("What fills the air. Each style keeps its own colour, glow, amount and size.")
   );
   private final AmbianceModule.StyleRows ash = new AmbianceModule.StyleRows(
      "Ash Bits", new WeatherPass$Style(0, 0.6F, 0.8F, 0.5F), -530556331, false, 40.0, 1200.0, 0.07
   );
   private final AmbianceModule.StyleRows snow = new AmbianceModule.StyleRows(
      "Snow", new WeatherPass$Style(1, 1.3F, 0.5F, 0.6F), -251658241, false, 30.0, 1800.0, 0.07
   );
   private final AmbianceModule.StyleRows fairy = new AmbianceModule.StyleRows(
      "Fairy Dust", new WeatherPass$Style(2, -0.15F, 0.6F, 0.35F), -34080, true, 60.0, 600.0, 0.05
   );
   private final AmbianceModule.StyleRows water = new AmbianceModule.StyleRows(
      "Water", new WeatherPass$Style(3, 14.0F, 0.0F, 0.0F), -793193217, false, 25.0, 2500.0, 0.07
   );
   private final AmbianceModule.StyleRows electricity = new AmbianceModule.StyleRows(
      "Electricity", new WeatherPass$Style(4, 0.0F, 0.0F, 0.5F), -4202241, true, 70.0, 150.0, 0.08
   );
   private final AmbianceModule.StyleRows[] styles = new AmbianceModule.StyleRows[]{this.ash, this.snow, this.fairy, this.water, this.electricity};
   private static boolean hudRegistered;

   public AmbianceModule() {
      super("Ambiance", "Tint the screen and fill the air with weather of your own", Category.RENDER, -1);
      I = this;
      this.tint.revealedBy(this.tintSection);
      this.tintColor.visibleWhen(this.tint::get).revealedBy(this.tintSection);
      this.tintStrength.visibleWhen(this.tint::get).revealedBy(this.tintSection);
      this.fog.revealedBy(this.fogSection);
      this.fogColor.visibleWhen(this.fog::get).revealedBy(this.fogSection);
      this.fogIntensity.visibleWhen(this.fog::get).revealedBy(this.fogSection);
      this.weather.revealedBy(this.weatherSection);
      this.style.visibleWhen(this.weather::get).revealedBy(this.weatherSection);
      if (!hudRegistered) {
         hudRegistered = true;
         HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath("ashfall", "ambiance_tint"), (graphics, deltaTracker) -> {
            if (I != null) {
               I.drawTint(graphics);
            }
         });
      }
   }

   private static String noun(String mode) {
      return switch (mode) {
         case "Ash Bits" -> "ash bit";
         case "Snow" -> "snowflake";
         case "Fairy Dust" -> "speck of dust";
         case "Water" -> "raindrop";
         default -> "spark";
      };
   }

   private AmbianceModule.StyleRows picked() {
      for (AmbianceModule.StyleRows rows : this.styles) {
         if (this.style.is(rows.mode)) {
            return rows;
         }
      }

      return this.snow;
   }

   private void drawTint(GuiGraphicsExtractor graphics) {
      if (this.isEnabled() && this.tint.get()) {
         int alpha = (int)Math.round(this.tintColor.alpha() * this.tintStrength.get() / 100.0);
         if (alpha > 0) {
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | this.tintColor.rgb());
         }
      }
   }

   private static float[] clip(Vec3 camera) {
      Island area = LocationUtils.currentArea();
      boolean inside = camera.x >= DUNGEON_CLIP[0] && camera.z >= DUNGEON_CLIP[1] && camera.x <= DUNGEON_CLIP[2] && camera.z <= DUNGEON_CLIP[3];
      boolean dungeon = area == Island.DUNGEON || area == Island.SINGLE_PLAYER && inside;
      return dungeon && !LocationUtils.inDungeonBoss() ? DUNGEON_CLIP : null;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.weather.get() && minecraft.level != null) {
         Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
         if (clip(camera) != null) {
            WeatherPass.tick(minecraft.level, camera);
         }
      }
   }

   public static void applyFog(FogData data) {
      AmbianceModule module = I;
      if (module != null && module.isEnabled() && module.fog.get()) {
         double far = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0;
         double clear = 1.0 - module.fogIntensity.get() / 100.0;
         float end = (float)(4.0 + (far - 4.0) * clear * clear);
         data.environmentalStart = 0.0F;
         data.environmentalEnd = end;
         data.skyEnd = Math.min(data.skyEnd, end);
         data.cloudEnd = Math.min(data.cloudEnd, end);
         int rgb = module.fogColor.rgb();
         data.color.set((rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, 0.999F);
      }
   }

   @Override
   protected void onEnable() {
      WeatherPass.reset();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      WeatherPass.reset();
   }

   public static void renderWeather(Vec3 camera) {
      AmbianceModule module = I;
      if (module != null && module.isEnabled() && module.weather.get()) {
         AmbianceModule.StyleRows rows = module.picked();
         float glow = rows.glow.get() ? (float)(rows.glowAmount.get() / 100.0) : 0.0F;
         WeatherPass.draw(camera, rows.motion, (int)rows.amount.get(), rows.color.argb(), (float)rows.size.get(), glow, clip(camera));
      }
   }

   private final class StyleRows {
      final String mode;
      final WeatherPass$Style motion;
      final RgbSetting color;
      final BooleanSetting glow;
      final NumberSetting glowAmount;
      final NumberSetting amount;
      final NumberSetting size;

      StyleRows(String mode, WeatherPass$Style motion, int color, boolean glow, double glowAmount, double amount, double size) {
         Objects.requireNonNull(AmbianceModule.this);
         super();
         this.mode = mode;
         this.motion = motion;
         this.color = AmbianceModule.this.register(
            new RgbSetting(mode + " Color", color)
               .label("Color")
               .describe("The colour of each " + AmbianceModule.noun(mode) + ". Lower its opacity to make them fainter.")
         );
         this.glow = AmbianceModule.this.register(
            new BooleanSetting(mode + " Glow", glow).label("Glow").describe("Gives each " + AmbianceModule.noun(mode) + " a soft glow in its own colour.")
         );
         this.glowAmount = AmbianceModule.this.register(
            new NumberSetting(mode + " Glow Amount", glowAmount, 1.0, 100.0, 1.0, "%")
               .label("Glow Amount")
               .describe("How far and how brightly each " + AmbianceModule.noun(mode) + " glows.")
         );
         this.amount = AmbianceModule.this.register(
            new NumberSetting(mode + " Amount", amount, 10.0, 6000.0, 10.0)
               .label("Amount")
               .describe("How many " + AmbianceModule.noun(mode) + "s are around you at once.")
         );
         this.size = AmbianceModule.this.register(
            new NumberSetting(mode + " Size", size, 0.01, 0.3, 0.01, "b").label("Size").describe("How large each " + AmbianceModule.noun(mode) + " is.")
         );
         BooleanSupplier shown = () -> AmbianceModule.this.weather.get() && AmbianceModule.this.style.is(mode);
         this.color.visibleWhen(shown).revealedBy(AmbianceModule.this.weatherSection);
         this.glow.visibleWhen(shown).revealedBy(AmbianceModule.this.weatherSection);
         this.glowAmount.visibleWhen(() -> shown.getAsBoolean() && this.glow.get()).revealedBy(AmbianceModule.this.weatherSection);
         this.amount.visibleWhen(shown).revealedBy(AmbianceModule.this.weatherSection);
         this.size.visibleWhen(shown).revealedBy(AmbianceModule.this.weatherSection);
      }
   }
}
