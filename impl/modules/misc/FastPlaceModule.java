package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;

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
public class FastPlaceModule extends Module {
   private static final int VANILLA_DELAY = 4;
   public static FastPlaceModule I;
   public final NumberSetting delay = this.register(
      new NumberSetting("Delay", 1.0, 1.0, 4.0, 1.0, " ticks")
         .describe(
            "How long to wait between blocks while you hold right click. The game itself waits 4 ticks, which is five blocks a second; 1 puts one down every tick, twenty a second."
         )
   );
   public final BooleanSetting blocksOnly = this.register(
      new BooleanSetting("Blocks Only", true)
         .describe("Only speeds up placing blocks. Turn it off and anything you hold right click on goes at the same rate, items with an ability included.")
   );

   public FastPlaceModule() {
      super("Fast Place", "Hold right click and blocks go down as fast as you set, not five a second", Category.MISC, -1);
      I = this;
   }

   public static int heldClickGate(Minecraft minecraft, int countdown) {
      FastPlaceModule self = I;
      if (self != null && self.isEnabled() && countdown > 0) {
         int wanted = (int)self.delay.get();
         if (wanted >= 4 || 4 - countdown < wanted) {
            return countdown;
         } else {
            return self.blocksOnly.get() && !holdsBlock(minecraft.player) ? countdown : 0;
         }
      } else {
         return countdown;
      }
   }

   private static boolean holdsBlock(LocalPlayer player) {
      if (player == null) {
         return false;
      } else {
         for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof BlockItem) {
               return true;
            }
         }

         return false;
      }
   }
}
