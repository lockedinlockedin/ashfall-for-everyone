package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Dev;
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
public class VelocityModule extends Module {
   public static VelocityModule I;
   private BooleanSetting stayGrounded = this.register(
      new BooleanSetting("Stay Grounded", true).describe("Holds off your jump for a moment after a hit so you can steer against the knockback.")
   );
   private BooleanSetting counterStrafe = this.register(
      new BooleanSetting("Counter Strafe", true).describe("Pushes back against the knockback so you keep your footing.")
   );
   private NumberSetting closeIn = this.register(
      new NumberSetting("Close In", 60.0, 0.0, 100.0, 5.0, "%")
         .describe("When you keep getting hit, walks you back toward the attacker at this % of sprint speed. 0 just stops the push.")
   );
   private NumberSetting duration = this.register(
      new NumberSetting("Duration", 10.0, 1.0, 30.0, 1.0, "t").describe("How many ticks after a hit this keeps working.")
   );
   private BooleanSetting crowdSlack = this.register(
      new BooleanSetting("Crowd Slack", false)
         .describe("Takes less knockback while you are pressed up against other players. Does nothing when you are fighting in the open.")
   );
   private NumberSetting crowdStrength = this.register(
      new NumberSetting("Crowd Strength", 80.0, 0.0, 100.0, 5.0, "%").describe("How much of the available room to use. Lower leaves more headroom.")
   );
   private BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());
   private NumberSetting shaveLate = this.register(new NumberSetting("Shave Late", 0.0, 0.0, 100.0, 5.0, "%"));

   public VelocityModule() {
      super("Velocity", "Reduces knockback", Category.MOVEMENT, -1);
      I = this;
      this.crowdStrength.visibleWhen(this.crowdSlack::get);
      this.shaveLate.visibleWhen(Dev::on);
   }

   public boolean stayGrounded() {
      return this.stayGrounded.get();
   }

   public boolean counterStrafe() {
      return this.counterStrafe.get();
   }

   public double closeIn() {
      return this.closeIn.get();
   }

   public int duration() {
      return (int)this.duration.get();
   }

   public boolean debug() {
      return this.debug.get();
   }

   public boolean crowdSlack() {
      return this.crowdSlack.get();
   }

   public double crowdStrength() {
      return this.crowdStrength.get();
   }

   public void testCrowd(boolean on, double strength) {
      this.crowdSlack.set(on);
      this.crowdStrength.set(strength);
   }

   public void testPhysics(boolean on) {
      this.stayGrounded.set(on);
      this.counterStrafe.set(on);
   }

   public void testShaveLate(double percent) {
      this.shaveLate.set(percent);
   }

   public double shaveLate() {
      return Dev.on() ? this.shaveLate.get() : 0.0;
   }
}
