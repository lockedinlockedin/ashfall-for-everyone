package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.MaskTimers;
import com.notmeower.client.impl.utils.MaskTimers$Mask;
import com.notmeower.client.impl.utils.TickTasks;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.Minecraft;

public class MaskTimerModule extends HudElementModule {
   private static final float PAD = 7.0F;
   private static final float HEADER_SIZE = 7.5F;
   private static final float LABEL_SIZE = 8.5F;
   private static final float BAR_HEIGHT = 2.0F;
   private static final float ROW_HEIGHT = 15.0F;
   private static final float DOT_RADIUS = 2.0F;
   private static final float RADIUS = 4.0F;
   private static final float POP_IN = 0.22F;
   private static final float POP_OUT = 0.18F;
   private static final float PROC_FLASH = 0.55F;
   private static final float POP_OVERSHOOT = 1.70158F;
   private static final float SLIDE = 12.0F;
   private static final float READY_HOLD = 1.2F;
   private static final float INVULN_SIZE = 15.0F;
   private static final float INVULN_POP = 0.18F;
   private static final float INVULN_FADE = 0.3F;
   private static final float INVULN_BAR_WIDTH = 96.0F;
   private final BooleanSetting dungeonsOnly = this.register(new BooleanSetting("Dungeons Only", false).describe("Only shows the timers inside a dungeon."));
   private final NumberSetting width = this.register(new NumberSetting("Width", 132.0, 90.0, 260.0, 2.0, "px").describe("How wide the panel is."));
   private final BooleanSetting header = this.register(new BooleanSetting("Header", true).describe("Shows the panel's title."));
   private final BooleanSetting background = this.register(new BooleanSetting("Background", true).describe("Draws a plate behind the timers."));
   private final BooleanSetting showReady = this.register(
      new BooleanSetting("Show When Ready", true).describe("Keeps a timer on screen after it's ready again.")
   );
   private final BooleanSetting invulnerability = this.register(
      new BooleanSetting("Invulnerability Timer", true).describe("Also counts down the invulnerability a mask gives you.")
   );
   private final BooleanSetting procToast = this.register(new BooleanSetting("Proc Notification", true).describe("Shows a notification when a mask procs."));
   private final BooleanSetting readyToast = this.register(
      new BooleanSetting("Ready Notification", true).describe("Shows a notification when a mask is ready again.")
   );
   private final ActionSetting testBonzo = this.register(
      new ActionSetting("Test Bonzo Mask", "Proc", () -> this.test(MaskTimers$Mask.BONZO)).describe("Starts a fake Bonzo timer so you can preview the panel.")
   );
   private final ActionSetting testSpirit = this.register(
      new ActionSetting("Test Spirit Mask", "Proc", () -> this.test(MaskTimers$Mask.SPIRIT)).describe("Starts a fake Spirit timer.")
   );
   private final ActionSetting testPhoenix = this.register(
      new ActionSetting("Test Phoenix Pet", "Proc", () -> this.test(MaskTimers$Mask.PHOENIX)).describe("Starts a fake Phoenix timer.")
   );
   private final ActionSetting testClear = this.register(new ActionSetting("Clear Test Timers", "Clear", MaskTimers::reset).describe("Clears the fake timers."));
   private final long[] readyAtMs = new long[MaskTimers$Mask.values().length];
   private float settledHeight;

   public MaskTimerModule() {
      super("Mask Timers", "Times the cooldown for Bonzo, Spirit and Phoenix abilities on screen", Category.RENDER, -1, 6, 120);
   }

   @Override
   protected void onEnable() {
      MaskTimers.reset();
      Arrays.fill(this.readyAtMs, 0L);
      this.settledHeight = 0.0F;
   }

   @EventHandler
   private void onWorldChange(WorldEvent$Unload event) {
      MaskTimers.reset();
      Arrays.fill(this.readyAtMs, 0L);
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      MaskTimers.refreshWorn();
      MaskTimers.tick();
      boolean quiet = this.dungeonsOnly.get() && !LocationUtils.isCurrentArea(Island.DUNGEON);

      for (MaskTimers$Mask mask : MaskTimers$Mask.values()) {
         if (mask.consumeReady()) {
            this.readyAtMs[mask.ordinal()] = System.currentTimeMillis();
            if (this.readyToast.get() && !quiet) {
               Toasts.success(mask.label() + " Ready", "Off cooldown.");
            }
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         MaskTimers.pet(event.getMessage());
         if (LocationUtils.inSkyblock() && (!this.dungeonsOnly.get() || LocationUtils.isCurrentArea(Island.DUNGEON))) {
            MaskTimers$Mask mask = MaskTimers.match(MaskTimers.strip(event.getMessage()));
            if (mask != null) {
               MaskTimers.proc(mask, this.invulnerability.get());
               if (this.procToast.get()) {
                  Toasts.warn(mask.label() + " Procced", "Back in " + seconds(mask.cooldownTicks() / 20.0F) + "s.");
               }
            }
         }
      }
   }

   private void test(MaskTimers$Mask mask) {
      MaskTimers.proc(mask, this.invulnerability.get());
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.screen != null) {
         TickTasks.schedule(1, () -> Minecraft.getInstance().setScreen(null));
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      boolean preview = Minecraft.getInstance().screen instanceof HudEditorScreen;
      if (!preview && !this.visible()) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
         this.settledHeight = 0.0F;
      } else {
         float boxW = (float)this.width.get();
         float headerH = this.header.get() ? 12.5F : 0.0F;
         float[] appear = new float[MaskTimers$Mask.values().length];
         float wanted = 0.0F;

         for (MaskTimers$Mask mask : MaskTimers$Mask.values()) {
            float a = preview ? 1.0F : this.appearance(mask);
            appear[mask.ordinal()] = a;
            wanted += 15.0F * a;
         }

         if (wanted <= 0.001F && !preview) {
            outSize[0] = 0.0F;
            outSize[1] = 0.0F;
            this.settledHeight = 0.0F;
         } else {
            float target = 7.0F + headerH + wanted + 7.0F - 3.0F;
            this.settledHeight = this.settledHeight <= 0.0F
               ? target
               : this.settledHeight + (target - this.settledHeight) * (1.0F - (float)Math.exp(-this.delta() / 0.06F));
            float boxH = this.settledHeight;
            outSize[0] = boxW;
            outSize[1] = boxH;
            if (this.background.get()) {
               SkijaRenderer.dropShadow(0.0F, 0.0F, boxW, boxH, 5.0F, 0.0F, 4.0F);
               SkijaRenderer.rect(0.0F, 0.0F, boxW, boxH, -804254446, 4.0F);
            }

            if (this.header.get()) {
               SkijaRenderer.text("MASKS", 7.0F, 5.0F, 7.5F, Theme.MUTED);
            }

            SkijaRenderer.pushScissorRound(0.0F, 0.0F, boxW, boxH, 4.0F);
            float y = 7.0F + headerH - 2.0F;
            boolean moving = !preview && Math.abs(this.settledHeight - target) > 0.01F;

            for (MaskTimers$Mask mask : MaskTimers$Mask.values()) {
               float a = appear[mask.ordinal()];
               if (!(a <= 0.001F)) {
                  moving |= a < 1.0F || !preview && (mask.cooldownLeft() > 0 || this.flash(mask) > 0.001F || this.pulse(mask) > 0.001F);
                  this.drawRow(mask, boxW, y, a, preview);
                  y += 15.0F * a;
               }
            }

            SkijaRenderer.popScissor();
            if (moving) {
               SkijaRenderer.keepLive("mask timers");
            }
         }
      }
   }

   private void drawRow(MaskTimers$Mask mask, float boxW, float y, float appear, boolean preview) {
      float seconds = preview ? mask.cooldownTicks() / 40.0F : MaskTimers.cooldownSeconds(mask);
      float recovery = preview ? 0.5F : MaskTimers.recovery(mask);
      boolean ready = preview ? mask == MaskTimers$Mask.SPIRIT : mask.cooldownLeft() <= 0;
      if (preview && ready) {
         seconds = 0.0F;
         recovery = 1.0F;
      }

      float fade = Math.min(1.0F, appear * 1.6F);
      float x = 7.0F - 12.0F * (1.0F - pop(appear));
      float flash = preview ? 0.0F : this.flash(mask);
      float pulse = preview ? 0.0F : this.pulse(mask);
      float rowTop = y - 1.0F;
      float rowH = 13.0F;
      if (flash > 0.001F) {
         SkijaRenderer.rect(4.0F, rowTop, boxW - 14.0F + 6.0F, rowH, Theme.alpha(mask.colour(), 0.34F * flash * fade), 3.0F);
      }

      if (pulse > 0.001F) {
         float grow = 3.0F * (1.0F - pulse);
         SkijaRenderer.hollowRect(
            4.0F - grow,
            rowTop - grow,
            boxW - 14.0F + 6.0F + grow * 2.0F,
            rowH + grow * 2.0F,
            1.0F,
            Theme.alpha(Theme.GREEN, 0.75F * pulse * fade),
            3.0F + grow
         );
      }

      int dotColour = Theme.alpha(mask.colour(), fade);
      float dotX = x + 2.0F;
      float dotY = y + rowH / 2.0F - 1.0F;
      if (!mask.worn() && !preview) {
         SkijaRenderer.hollowCircle(dotX, dotY, 2.0F, 1.0F, Theme.alpha(mask.colour(), 0.55F * fade));
      } else {
         SkijaRenderer.circle(dotX, dotY, 2.0F, dotColour);
      }

      int labelColour = Theme.alpha(Theme.blend(mask.colour(), Theme.TEXT, flash), fade);
      SkijaRenderer.text(mask.label(), x + 4.0F + 4.0F, y, 8.5F, labelColour);
      String readout = ready ? "READY" : seconds(seconds) + "s";
      int readoutColour = ready ? Theme.alpha(Theme.blend(Theme.GREEN, Theme.TEXT, pulse), fade) : Theme.alpha(Theme.TEXT, fade);
      SkijaRenderer.textBold(readout, boxW - 7.0F - SkijaRenderer.textWidthBold(readout, 8.5F), y, 8.5F, readoutColour);
      float barY = y + 8.5F + 2.5F;
      float barW = boxW - 14.0F;
      SkijaRenderer.rect(x, barY, barW, 2.0F, Theme.alpha(mask.colour(), 0.16F * fade), 1.0F);
      if (recovery > 0.0F) {
         int fill = Theme.blend(mask.colour(), Theme.GREEN, recovery);
         SkijaRenderer.rect(x, barY, Math.max(1.0F, barW * recovery), 2.0F, Theme.alpha(fill, fade), 1.0F);
      }
   }

   @EventHandler
   private void onRender2D(Render2DEvent event) {
      if (this.invulnerability.get() && this.visibleNow() && this.visible()) {
         MaskTimers$Mask mask = MaskTimers.invulnLeader();
         if (mask != null) {
            float left = MaskTimers.invulnSeconds(mask);
            float total = mask.invulnTicks() / 20.0F;
            float elapsed = total - left;
            float scale = pop(Math.min(1.0F, elapsed / 0.18F));
            float fade = Math.min(1.0F, left / 0.3F);
            if (!(fade <= 0.001F)) {
               Minecraft minecraft = Minecraft.getInstance();
               float centreX = minecraft.getWindow().getGuiScaledWidth() / 2.0F;
               float centreY = minecraft.getWindow().getGuiScaledHeight() / 3.0F;
               int colour = left < 1.0F ? Theme.RED : Theme.GREEN;
               String text = mask.displayName() + "  " + seconds(left);
               SkijaRenderer.save();
               SkijaRenderer.translate(centreX, centreY);
               SkijaRenderer.scale(scale, scale);
               float textWidth = SkijaRenderer.textWidthBold(text, 15.0F);
               SkijaRenderer.textBold(text, -textWidth / 2.0F, -15.0F, 15.0F, Theme.alpha(colour, fade));
               float barY = 5.25F;
               SkijaRenderer.rect(-48.0F, barY, 96.0F, 2.0F, Theme.alpha(mask.colour(), 0.2F * fade), 1.0F);
               float remaining = total <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, left / total));
               if (remaining > 0.0F) {
                  SkijaRenderer.rect(-48.0F, barY, 96.0F * remaining, 2.0F, Theme.alpha(colour, fade), 1.0F);
               }

               SkijaRenderer.restore();
            }
         }
      }
   }

   private float appearance(MaskTimers$Mask mask) {
      if (this.showReady.get()) {
         return 1.0F;
      } else if (mask.cooldownLeft() > 0) {
         return Math.min(1.0F, this.sinceProc(mask) / 0.22F);
      } else {
         float since = this.sinceReady(mask);
         if (!(since < 0.0F) && !(since > 1.3800001F)) {
            return since <= 1.2F ? 1.0F : 1.0F - (since - 1.2F) / 0.18F;
         } else {
            return 0.0F;
         }
      }
   }

   private float flash(MaskTimers$Mask mask) {
      if (mask.cooldownLeft() <= 0) {
         return 0.0F;
      } else {
         float since = this.sinceProc(mask);
         return since >= 0.55F ? 0.0F : 1.0F - since / 0.55F;
      }
   }

   private float pulse(MaskTimers$Mask mask) {
      float since = this.sinceReady(mask);
      return !(since < 0.0F) && !(since >= 1.2F) ? 1.0F - since / 1.2F : 0.0F;
   }

   private float sinceProc(MaskTimers$Mask mask) {
      return (mask.cooldownTicks() - mask.cooldownLeft() - MaskTimers.partial()) / 20.0F;
   }

   private float sinceReady(MaskTimers$Mask mask) {
      long at = this.readyAtMs[mask.ordinal()];
      return at == 0L ? -1.0F : (float)(System.currentTimeMillis() - at) / 1000.0F;
   }

   private static float pop(float progress) {
      if (progress >= 1.0F) {
         return 1.0F;
      } else if (progress <= 0.0F) {
         return 0.0F;
      } else {
         float t = progress - 1.0F;
         return 1.0F + t * t * (2.70158F * t + 1.70158F);
      }
   }

   private boolean visible() {
      return this.running() ? true : LocationUtils.inSkyblock() && (!this.dungeonsOnly.get() || LocationUtils.isCurrentArea(Island.DUNGEON));
   }

   private boolean running() {
      for (MaskTimers$Mask mask : MaskTimers$Mask.values()) {
         if (mask.cooldownLeft() > 0 || mask.invulnLeft() > 0) {
            return true;
         }

         float since = this.sinceReady(mask);
         if (since >= 0.0F && since < 1.3800001F) {
            return true;
         }
      }

      return false;
   }

   private static String seconds(float value) {
      return value < 10.0F ? String.format(Locale.ROOT, "%.1f", value) : String.format(Locale.ROOT, "%.0f", value);
   }
}
