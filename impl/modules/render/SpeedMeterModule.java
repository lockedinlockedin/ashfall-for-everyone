package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.modules.HudPlate;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class SpeedMeterModule extends HudElementModule {
   private static final float PAD = 8.0F;
   private static final float KICKER_SIZE = 7.5F;
   private static final float READOUT_SIZE = 17.0F;
   private static final float UNIT_SIZE = 8.0F;
   private static final float BODY_SIZE = 8.5F;
   private static final float HEADER_H = 19.0F;
   private static final float STATS_H = 12.0F;
   private static final float GRAPH_H = 34.0F;
   private static final float GRAPH_GAP = 5.0F;
   private static final float AIR_WARN = 25.0F;
   private final NumberSetting seconds = this.register(
      new NumberSetting("Graph Seconds", 5.0, 2.0, 20.0, 1.0, "s").describe("How many seconds of history the graph shows.")
   );
   private final NumberSetting width = this.register(new NumberSetting("Width", 150.0, 90.0, 320.0, 10.0, "px").describe("How wide the panel is."));
   private final BooleanSetting showGraph = this.register(new BooleanSetting("Graph", true).describe("Shows the graph as well as the number."));
   private final BooleanSetting showStats = this.register(
      new BooleanSetting("Average and Best", true).describe("Shows the average over the graph and the fastest you have gone.")
   );
   private final BooleanSetting showAir = this.register(
      new BooleanSetting("Airtime Warning", true).describe("Warns when you have been off the ground longer than a jump takes.")
   );
   private final NumberSetting scaleFull = this.register(
      new NumberSetting("Full Scale", 28.0, 5.0, 60.0, 1.0, "b/s").describe("The speed at the top of the graph.")
   );
   private final RgbSetting accent = this.register(new RgbSetting("Accent", -6595338).describe("The colour of the graph line and the area under it."));
   private final HudPlate plate = new HudPlate(this);
   private float[] bps = new float[100];
   private boolean[] air = new boolean[100];
   private int head;
   private int filled;
   private boolean havePrevious;
   private float best;
   private float shown;
   private float[] line = new float[0];
   private float[] area = new float[0];

   public SpeedMeterModule() {
      super("Speed Meter", "Live display of blocks per second", Category.RENDER, -1, 6, 6);
   }

   @Override
   protected void onEnable() {
      this.havePrevious = false;
      this.head = 0;
      this.filled = 0;
      this.best = 0.0F;
      this.shown = 0.0F;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         this.havePrevious = false;
         this.filled = 0;
         this.head = 0;
      } else {
         int capacity = Math.max(20, (int)this.seconds.get() * 20);
         if (this.bps.length != capacity) {
            this.bps = new float[capacity];
            this.air = new boolean[capacity];
            this.head = 0;
            this.filled = 0;
         }

         double x = player.getX();
         double z = player.getZ();
         if (this.havePrevious) {
            double dx = x - player.xo;
            double dz = z - player.zo;
            float value = (float)(Math.sqrt(dx * dx + dz * dz) * 20.0);
            this.bps[this.head] = value;
            this.air[this.head] = !player.onGround();
            this.head = (this.head + 1) % this.bps.length;
            this.filled = Math.min(this.filled + 1, this.bps.length);
            this.best = Math.max(this.best, value);
         }

         this.havePrevious = true;
      }
   }

   @EventHandler
   private void onPostProcessing(PostProcessingEvent event) {
      this.plate.onPostProcessing(event);
   }

   @Override
   protected void drawLocal(float[] outSize) {
      if (this.filled < 2) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         float now = 0.0F;
         float sum = 0.0F;
         int airborne = 0;

         for (int i = 0; i < this.filled; i++) {
            int index = (this.head - 1 - i + this.bps.length * 2) % this.bps.length;
            if (i == 0) {
               now = this.bps[index];
            }

            sum += this.bps[index];
            if (this.air[index]) {
               airborne++;
            }
         }

         float average = sum / this.filled;
         float airShare = airborne * 100.0F / this.filled;
         this.shown = this.shown + (now - this.shown) * (1.0F - (float)Math.exp(-this.delta() / 0.08F));
         if (Math.abs(now - this.shown) < 0.005F) {
            this.shown = now;
         }

         boolean graph = this.showGraph.get();
         boolean stats = this.showStats.get() || this.showAir.get();
         float boxW = (float)this.width.get();
         float boxH = 27.0F + (stats ? 12.0F : 0.0F) + (graph ? 39.0F : 0.0F) + 8.0F;
         outSize[0] = boxW;
         outSize[1] = boxH;
         this.plate.draw(boxW, boxH);
         int accentArgb = this.accent.argb();
         float y = 8.0F;
         SkijaRenderer.text("SPEED", 8.0F, y + 5.75F, 7.5F, Theme.MUTED);
         String readout = String.format(Locale.ROOT, "%.2f", this.shown);
         String unit = "b/s";
         float unitW = SkijaRenderer.textWidth(unit, 8.0F);
         float readoutW = SkijaRenderer.textWidthBold(readout, 17.0F);
         float unitX = boxW - 8.0F - unitW;
         float readoutX = unitX - 3.0F - readoutW;
         SkijaRenderer.textBold(readout, readoutX, y, 17.0F, Theme.TEXT);
         SkijaRenderer.text(unit, unitX, y + 17.0F - 8.0F - 1.0F, 8.0F, Theme.MUTED);
         y += 19.0F;
         if (stats) {
            if (this.showStats.get()) {
               String line = String.format(Locale.ROOT, "avg %.2f  ·  best %.2f", average, this.best);
               SkijaRenderer.text(line, 8.0F, y + 1.0F, 8.5F, Theme.MUTED);
            }

            if (this.showAir.get()) {
               boolean warn = airShare > 25.0F;
               String airLine = String.format(Locale.ROOT, "air %.0f%%", airShare);
               float textW = SkijaRenderer.textWidth(airLine, 8.0F);
               float pillW = textW + 8.0F;
               float pillH = 10.0F;
               float pillX = boxW - 8.0F - pillW;
               int pill = warn ? Theme.alpha(Theme.RED, 0.28F) : 452984831;
               SkijaRenderer.rect(pillX, y, pillW, pillH, pill, pillH * 0.5F);
               SkijaRenderer.text(airLine, pillX + 4.0F, y + 1.0F, 8.0F, warn ? Theme.RED_LIGHT : Theme.MUTED);
            }

            y += 12.0F;
         }

         if (graph) {
            y += 5.0F;
            SkijaRenderer.retained("speed-graph", List.of(this.head, this.filled, boxW, boxH, accentArgb, (float)this.scaleFull.get(), y), boxW, boxH, () -> {
               this.drawGraph(8.0F, y, boxW - 16.0F, 34.0F, accentArgb);
               return null;
            });
         }
      }
   }

   private void drawGraph(float left, float top, float graphW, float graphH, int accentArgb) {
      float full = (float)this.scaleFull.get();
      float floor = top + graphH;
      float step = this.filled > 1 ? graphW / (this.filled - 1) : graphW;
      if (this.line.length != this.filled * 2) {
         this.line = new float[this.filled * 2];
         this.area = new float[this.filled * 2 + 4];
      }

      for (int i = 0; i < this.filled; i++) {
         int index = (this.head - this.filled + i + this.bps.length * 2) % this.bps.length;
         float height = Math.min(1.0F, Math.max(0.0F, this.bps[index] / full)) * graphH;
         this.line[i * 2] = left + i * step;
         this.line[i * 2 + 1] = floor - height;
      }

      System.arraycopy(this.line, 0, this.area, 0, this.line.length);
      this.area[this.filled * 2] = this.line[(this.filled - 1) * 2];
      this.area[this.filled * 2 + 1] = floor;
      this.area[this.filled * 2 + 2] = left;
      this.area[this.filled * 2 + 3] = floor;
      SkijaRenderer.polygon(this.area, Theme.alpha(accentArgb, 0.18F));
      SkijaRenderer.polylineGlow(this.line, 1.5F, Theme.alpha(accentArgb, 0.5F), 2.5F, false);
      SkijaRenderer.polyline(this.line, 1.25F, accentArgb, false);
      SkijaRenderer.rect(left, floor, graphW, 1.0F, 788529151);
      int runStart = -1;

      for (int i = 0; i <= this.filled; i++) {
         boolean up = i < this.filled && this.air[(this.head - this.filled + i + this.bps.length * 2) % this.bps.length];
         if (up && runStart < 0) {
            runStart = i;
         } else if (!up && runStart >= 0) {
            float x0 = left + runStart * step;
            float x1 = left + Math.max(runStart + 1, i - 1) * step;
            SkijaRenderer.rect(x0, floor - 0.5F, Math.max(1.5F, x1 - x0), 2.0F, Theme.RED, 1.0F);
            runStart = -1;
         }
      }
   }
}
