package com.notmeower.client.impl.modules.dungeons.leaps;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.impl.utils.SpiritLeap;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.player.LocalPlayer;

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
public class LeapsModule extends Module {
   public static final String DEBUG = "leaps";
   public static LeapsModule I;
   private final BooleanSetting hideMenu = this.register(
      new BooleanSetting("Hide Menu", true).describe("Hides the leap menu and picks from it in the background.")
   );
   public final AutoLeap auto = this.attach(new AutoLeap());
   public final FastLeap fast = this.attach(new FastLeap());

   public LeapsModule() {
      super("Leaps", "Automatic leap for certain scenarios", Category.DUNGEONS, -1, "Auto Leap", "Smart Leap");
      I = this;
   }

   public boolean request(LeapTarget target, String why) {
      return this.isEnabled() && SpiritLeap.request(target, why, this.hideMenu.get());
   }

   public static boolean hidesMenu() {
      return I == null || I.hideMenu.get();
   }

   public void noteOwnUse() {
      SpiritLeap.noteOwnUse();
   }

   public static boolean holdingLeap(LocalPlayer self) {
      return SpiritLeap.holdingLeap(self);
   }

   public boolean busy() {
      return SpiritLeap.busy();
   }
}
