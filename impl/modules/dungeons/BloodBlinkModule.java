package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.impl.dungeon.bloodblink.BloodBlink;

public class BloodBlinkModule extends Module {
   public static BloodBlinkModule I;
   public final BooleanSetting timeStart = this.register(
      new BooleanSetting("Time the start", false)
         .describe(
            "Before the run, goes to Mort and readies up at the moment that leaves the most time on the roof. In a party, the others may see you un-ready for a moment."
         )
   );

   public BloodBlinkModule() {
      super("Blood Blink", "Out through the Entrance ceiling and into Blood at the start of a run, .bb", Category.DUNGEONS, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      if (BloodBlink.running()) {
         BloodBlink.stop();
      }
   }
}
