package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.utils.Setbacks;
import com.notmeower.client.impl.utils.TimerEngine;
import com.notmeower.client.impl.utils.TimerEngine.Config;
import com.notmeower.client.impl.utils.TimerEngine.Drive;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;

public class TimerModule extends Module {
   public static TimerModule I;
   private final NumberSetting multiplier = this.register(
      new NumberSetting("Multiplier", 5.0, 0.1, 10.0, 0.1, "x").describe("How fast the game clock runs. Above one is faster, below one is slower.")
   );
   private final BooleanSetting actionsOnly = this.register(
      new BooleanSetting("Actions Only (stationary)", false).describe("Only speeds the clock up while you are standing still.")
   );
   private final BooleanSetting precharge = this.register(
      new BooleanSetting("Precharge", false).describe("Runs the clock slow to build up credit, then spends it in a burst on the fire key.")
   );
   private final NumberSetting chargeRate = this.register(
      new NumberSetting("Charge Rate", 0.1, 0.01, 0.95, 0.01, "x").describe("How slowly the clock runs while it is building up credit.")
   );
   private final NumberSetting maxCharge = this.register(
      new NumberSetting("Max Charge", 150.0, 100.0, 5000.0, 50.0, "ms").describe("The most credit that can be built up.")
   );
   private final NumberSetting chargeLimit = this.register(
      new NumberSetting("Charge Limit", 100.0, 1.0, 100.0, 1.0, "%").describe("How full the credit bar is allowed to get, as a share of Max Charge.")
   );
   private final KeybindSetting chargeKey = this.register(new KeybindSetting("Charge Key", -1).describe("Hold to build up credit."));
   private final KeybindSetting fireKey = this.register(new KeybindSetting("Fire Key", -1).describe("Spends the credit in one burst."));
   private final BooleanSetting autoThrottle = this.register(
      new BooleanSetting("Auto-Throttle Fire", false).describe("Paces the burst on its own instead of spending it all at once.")
   );
   private final NumberSetting fireBurst = this.register(new NumberSetting("Fire Burst", 150.0, 40.0, 1000.0, 10.0, "ms").describe("How long one burst lasts."));
   private final NumberSetting fireCooldown = this.register(
      new NumberSetting("Fire Cooldown", 850.0, 50.0, 3000.0, 10.0, "ms").describe("How long to wait between bursts.")
   );
   private int sbLastTotal;
   private int sbSinceEnable;
   private double sbRecent;
   private long sbLastMs;
   private Boolean forceCharging;
   private Boolean forceFiring;

   public TimerModule() {
      super("Timer", "Speeds up/slows down your game (can be used on p3 ring)", Category.MOVEMENT, -1);
      I = this;
      this.chargeRate.visibleWhen(this.precharge::get).revealedBy(this.precharge);
      this.maxCharge.visibleWhen(this.precharge::get).revealedBy(this.precharge);
      this.chargeLimit.visibleWhen(this.precharge::get).revealedBy(this.precharge);
      this.chargeKey.visibleWhen(this.precharge::get).revealedBy(this.precharge);
      this.fireKey.visibleWhen(this.precharge::get).revealedBy(this.precharge);
      this.autoThrottle.visibleWhen(this.precharge::get).revealedBy(this.precharge);
      this.fireBurst.visibleWhen(() -> this.precharge.get() && this.autoThrottle.get()).revealedBy(this.autoThrottle);
      this.fireCooldown.visibleWhen(() -> this.precharge.get() && this.autoThrottle.get()).revealedBy(this.autoThrottle);
   }

   @Override
   protected void onDisable() {
      TimerEngine.drive(null);
   }

   @Override
   protected void onEnable() {
      TimerEngine.reset();
      TimerEngine.drive(this.drive());
      this.sbLastTotal = Setbacks.total;
      this.sbSinceEnable = 0;
      this.sbRecent = 0.0;
      this.sbLastMs = 0L;
   }

   private void sampleSetbacks() {
      int d = Setbacks.total - this.sbLastTotal;
      this.sbLastTotal = Setbacks.total;
      if (d > 0) {
         this.sbSinceEnable += d;
      }

      long now = System.currentTimeMillis();
      double dt = this.sbLastMs == 0L ? 0.05 : Math.min(1.0, (now - this.sbLastMs) / 1000.0);
      this.sbLastMs = now;
      this.sbRecent = this.sbRecent * Math.pow(0.2, dt) + d;
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.sampleSetbacks();
      TimerEngine.drive(this.drive());
   }

   private Drive drive() {
      return new Drive(this.config(), this.precharge.get(), (float)this.multiplier.get(), this.actionsOnly.get(), this.charging(), this.firing());
   }

   private Config config() {
      return new Config(
         this.chargeRate.get(),
         this.multiplier.get(),
         this.maxCharge.get() * this.chargeLimit.get() / 100.0,
         this.autoThrottle.get(),
         this.fireBurst.get(),
         this.fireCooldown.get()
      );
   }

   public static Config ringConfig() {
      return I == null ? null : I.config();
   }

   @EventHandler
   private void onRender2D(Render2DEvent event) {
      this.drawTimer(event);
   }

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
   private void drawTimer(Render2DEvent event) {
      if (this.precharge.get()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && !mc.options.hideGui && mc.screen == null) {
            float w = 118.0F;
            float h = 26.0F;
            float x = mc.getWindow().getGuiScaledWidth() / 2.0F - w / 2.0F;
            float y = mc.getWindow().getGuiScaledHeight() - 74.0F;
            boolean sbActive = this.sbRecent > 0.5;
            SkijaRenderer.rect(x, y, w, h, sbActive ? -1070591980 : -1341255402, 4.0F);
            float active = multiplier();
            double chargeMs = TimerEngine.banked();
            String top;
            int topColor;
            if (this.actionsOnly.get()) {
               boolean engaged = active > 1.001F;
               top = "Timer " + trim(this.multiplier.get()) + "x  " + (engaged ? "ENGAGED" : "moving – 1x");
               topColor = engaged ? -10034550 : -6641998;
            } else if (this.precharge.get()) {
               double max = Math.max(1.0, this.maxCharge.get());
               float frac = (float)Math.max(0.0, Math.min(1.0, chargeMs / max));
               SkijaRenderer.rect(x + 1.5F, y + 1.5F, w - 3.0F, 10.0F, -16184304, 3.0F);
               int fill = this.charging() ? -11549705 : (this.firing() && chargeMs > 0.5 ? -36797 : -10044566);
               if (frac > 0.001F) {
                  SkijaRenderer.rect(x + 2.5F, y + 2.5F, (w - 5.0F) * frac, 8.0F, fill, 2.5F);
               }

               top = "Charge " + Math.round(frac * 100.0F) + "%";
               topColor = -1;
            } else {
               top = "Timer " + trim(this.multiplier.get()) + "x";
               topColor = -10034550;
            }

            SkijaRenderer.text(top, x + 4.0F, y + 3.0F, 7.0F, topColor);
            int sbColor = sbActive ? -44462 : (this.sbSinceEnable > 0 ? -18611 : -6641998);
            String sb = "Corrections " + this.sbSinceEnable + (sbActive ? "  ●" : "");
            SkijaRenderer.text(sb, x + 4.0F, y + 14.5F, 7.5F, sbColor);
            if (Setbacks.lastDist > 0.01) {
               String dist = String.format(Locale.ROOT, "%.1fm", Setbacks.lastDist);
               SkijaRenderer.text(dist, x + w - 4.0F - SkijaRenderer.textWidth(dist, 7.5F), y + 14.5F, 7.5F, sbColor);
            }
         }
      }
   }

   private static String trim(double d) {
      return d == Math.floor(d) ? String.valueOf((int)d) : String.valueOf(d);
   }

   private boolean charging() {
      return this.forceCharging != null ? this.forceCharging : held(this.chargeKey);
   }

   private boolean firing() {
      return this.forceFiring != null ? this.forceFiring : held(this.fireKey);
   }

   private static boolean held(KeybindSetting kb) {
      return kb.isDown(Minecraft.getInstance());
   }

   public static void forceMultiplier(float m) {
      TimerEngine.forceMultiplier(m);
   }

   public static float multiplier() {
      return TimerEngine.multiplier();
   }

   public double charge() {
      return TimerEngine.banked();
   }

   public void setMultiplier(double m) {
      this.multiplier.set(m);
   }

   public void setPrecharge(boolean on) {
      this.precharge.set(on);
   }

   public void setMaxCharge(double ms) {
      this.maxCharge.set(ms);
   }

   public void setAutoThrottle(boolean on) {
      this.autoThrottle.set(on);
   }

   public void setActionsOnly(boolean on) {
      this.actionsOnly.set(on);
   }

   public void setChargeRate(double r) {
      this.chargeRate.set(r);
   }

   public void testCharge(boolean on) {
      this.forceCharging = on;
   }

   public void testFire(boolean on) {
      this.forceFiring = on;
   }
}
