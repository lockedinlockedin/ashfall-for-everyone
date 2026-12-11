package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public class BunnyhopModule extends Module {
   public static BunnyhopModule I;
   private BooleanSetting autoJump = this.register(new BooleanSetting("Auto Jump", true).describe("Jumps for you as soon as you land, so you keep bouncing."));
   private BooleanSetting holdSprint = this.register(
      new BooleanSetting("Hold Sprint", true).describe("Keeps sprinting between hops without you holding the key.")
   );
   private final BooleanSetting lowHop = this.register(
      new BooleanSetting("Low Hop", false).describe("Cuts your jump short so you land sooner and keep more speed.")
   );
   private final NumberSetting hopHeight = this.register(
      new NumberSetting("Hop Height", 1.25, 0.2, 1.25, 0.05, " blocks").describe("How high you hop. Lower is faster; the top of the range is a normal jump.")
   );
   private BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());

   public BunnyhopModule() {
      super("Bunnyhop", "Auto Sprint-jumps for you", Category.MOVEMENT, -1);
      I = this;
      this.hopHeight.visibleWhen(this.lowHop::get);
   }

   public boolean autoJump() {
      return this.autoJump.get();
   }

   public boolean holdSprint() {
      return this.holdSprint.get();
   }

   public boolean lowHop() {
      return this.lowHop.get();
   }

   public double hopHeight() {
      return this.hopHeight.get();
   }

   public boolean debug() {
      return this.debug.get();
   }
}
