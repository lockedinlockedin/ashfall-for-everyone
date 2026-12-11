package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.modules.HudPlate;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.ServerClock;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class InfoModule extends HudElementModule {
   private final String[] labels = new String[3];
   private final String[] values = new String[3];
   private final int[] colours = new int[3];
   private static final long TPS_WINDOW_MS = 2000L;
   private final BooleanSetting tps = this.register(new BooleanSetting("TPS", true).describe("Shows the server's tick rate."));
   private final BooleanSetting fps = this.register(new BooleanSetting("FPS", true).describe("Shows your frame rate."));
   private final BooleanSetting ping = this.register(new BooleanSetting("PING", true).describe("Shows your ping to the server."));
   private final ModeSetting layout = this.register(
      new ModeSetting("Layout", "Vertical", "Vertical", "Horizontal").describe("Whether the readouts are stacked in a column or run along one line.")
   );
   private final RgbSetting labelColour = this.register(
      new RgbSetting("Label Colour", Theme.MUTED).describe("The colour of the TPS, FPS and PING labels. The numbers keep their own colours.")
   );
   private final HudPlate plate = new HudPlate(this);

   public InfoModule() {
      super("Info", "Display for TPS, FPS and PING", Category.RENDER, -1, 6, 96);
      this.ping.alias("Ping");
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
   @Override
   protected void drawLocal(float[] outSize) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      int count = 0;
      if (player != null && this.tps.get()) {
         double rate = ServerClock.tps(2000L);
         boolean stalled = ServerClock.stalled();
         this.labels[count] = "TPS";
         this.values[count] = stalled ? "stall" : (rate < 0.0 ? "--" : String.format(Locale.ROOT, "%.2f", rate));
         this.colours[count] = stalled ? Theme.RED : (rate >= 0.0 && rate < 18.0 ? -18611 : Theme.TEXT);
         count++;
      }

      if (player != null && this.fps.get()) {
         this.labels[count] = "FPS";
         this.values[count] = String.valueOf(minecraft.getFps());
         this.colours[count] = Theme.TEXT;
         count++;
      }

      if (player != null && this.ping.get()) {
         int latency = PingTracker.currentMs();
         this.labels[count] = "PING";
         this.values[count] = latency < 0 ? "--" : latency + " ms";
         this.colours[count] = Theme.TEXT;
         count++;
      }

      if (count == 0) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         if (this.layout.is("Horizontal")) {
            this.plate.columns(count, this.labels, this.values, this.colours, this.labelColour.argb(), outSize);
         } else {
            this.plate.rows(count, this.labels, this.values, this.colours, this.labelColour.argb(), outSize);
         }
      }
   }

   @EventHandler
   private void onPostProcessing(PostProcessingEvent event) {
      this.plate.onPostProcessing(event);
   }
}
