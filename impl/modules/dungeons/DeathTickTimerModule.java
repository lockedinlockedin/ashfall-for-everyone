package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.modules.HudPlate;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.ServerTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.DeathTick;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.Locale;
import net.minecraft.client.Minecraft;

public class DeathTickTimerModule extends HudElementModule {
   private static final int CYCLE = 40;
   private static final int GOLD = -22016;
   private final BooleanSetting inTicks = this.register(
      new BooleanSetting("Display In Ticks", false).describe("Shows the countdown in ticks instead of seconds.")
   );
   private final HudPlate plate = new HudPlate(this);
   private volatile boolean drawn;
   private final String[] labels = new String[]{"Death Tick"};
   private final String[] values = new String[1];
   private final int[] colours = new int[1];

   public DeathTickTimerModule() {
      super("Death Tick Timer", "Counts down to the next death tick while clearing a dungeon", Category.DUNGEONS, -1, 6, 160);
   }

   @Override
   protected void onEnable() {
      this.drawn = false;
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.drawn = false;
   }

   @EventHandler
   private void onServerTick(ServerTickEvent event) {
      if (this.drawn) {
         SkijaRenderer.wake();
      }
   }

   @EventHandler
   private void onPostProcessing(PostProcessingEvent event) {
      this.plate.onPostProcessing(event);
   }

   public int ticksLeft() {
      return DeathTick.ticksLeft();
   }

   @Override
   protected void drawLocal(float[] outSize) {
      int left = Minecraft.getInstance().screen instanceof HudEditorScreen ? 30 : this.ticksLeft();
      if (left < 0) {
         this.drawn = false;
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         this.drawn = true;
         this.values[0] = this.inTicks.get() ? left + "t" : String.format(Locale.ROOT, "%.2fs", left / 20.0F);
         this.colours[0] = left >= 26.400002F ? Theme.GREEN : (left >= 13.200001F ? -22016 : Theme.RED);
         this.plate.rows(1, this.labels, this.values, this.colours, Theme.MUTED, outSize);
      }
   }
}
