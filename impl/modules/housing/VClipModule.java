package com.notmeower.client.impl.modules.housing;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.Clip;

public class VClipModule extends Module {
   public static VClipModule I;
   private final NumberSetting distance = this.register(
      new NumberSetting("Distance", 3.0, -64.0, 64.0, 0.5, "b").describe("How far to go. Negative is down, positive is up.")
   );

   public VClipModule() {
      super("VClip", "Teleport up or down through blocks", Category.HOUSING, -1);
      I = this;
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Clip.vertical(this.distance.get());
      this.setEnabled(false);
   }
}
