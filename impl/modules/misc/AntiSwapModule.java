package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.impl.events.PreClientTickEvent;
import net.minecraft.client.Minecraft;

public class AntiSwapModule extends Module {
   public AntiSwapModule() {
      super("Anti Swap", "Stops your swap key moving items between your hands", Category.MISC, -1);
      this.tag("bed wars", "sky wars");
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.options != null) {
         while (minecraft.options.keySwapOffhand.consumeClick()) {
         }
      }
   }
}
