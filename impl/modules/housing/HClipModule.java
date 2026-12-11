package com.notmeower.client.impl.modules.housing;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.Clip;

public class HClipModule extends Module {
   public static HClipModule I;
   private final NumberSetting distance = this.register(
      new NumberSetting("Distance", 3.0, -64.0, 64.0, 0.5, "b").describe("How far to move the way you're facing. Negative moves you backwards.")
   );

   public HClipModule() {
      super("HClip", "Teleport forwards through walls", Category.HOUSING, -1);
      I = this;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Clip.horizontal(this.distance.get());
      this.setEnabled(false);
   }
}
