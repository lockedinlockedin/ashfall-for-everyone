package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.CrowdSlack;
import com.notmeower.client.impl.utils.MoveFix;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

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
public class CrowdBoostModule extends Module {
   public static CrowdBoostModule I;
   private final NumberSetting strength = this.register(
      new NumberSetting("Strength", 75.0, 5.0, 100.0, 5.0, "%").describe("How much of the extra speed to take. Lower is gentler.")
   );
   private final BooleanSetting onlyOnGround = this.register(
      new BooleanSetting("Only On Ground", true).describe("Only adds speed while your feet are down, not mid-jump.")
   );
   private final BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());
   private double lastPush;
   private int lastCount;
   private int pushedTicks;

   public CrowdBoostModule() {
      super("Crowd Boost", "Moves you faster while bodies are against you", Category.MOVEMENT, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      CrowdSlack.reset();
      this.lastPush = 0.0;
      this.lastCount = 0;
      this.pushedTicks = 0;
   }

   public static void onTravel(LocalPlayer player) {
      CrowdBoostModule module = I;
      if (module != null && module.isEnabled()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.options != null
            && !player.isPassenger()
            && !player.getAbilities().flying
            && !player.isFallFlying()
            && !player.isInWater()
            && !player.isInLava()
            && !player.onClimbable()
            && !player.isSwimming()) {
            if (!module.onlyOnGround.get() || player.onGround()) {
               CrowdSlack.sample(player);
               double budget = CrowdSlack.budget() * (module.strength.get() / 100.0);
               if (budget <= 0.0) {
                  module.lastPush = 0.0;
                  module.lastCount = 0;
               } else {
                  Options options = minecraft.options;
                  float forward = MoveFix.impulse(options.keyUp.isDown(), options.keyDown.isDown());
                  float strafe = MoveFix.impulse(options.keyLeft.isDown(), options.keyRight.isDown());
                  if (forward == 0.0F && strafe == 0.0F) {
                     module.lastPush = 0.0;
                  } else {
                     double heading = MoveFix.direction(player.getYRot(), forward, strafe);
                     double unitX = -Math.sin(heading);
                     double unitZ = Math.cos(heading);
                     double larger = Math.max(Math.abs(unitX), Math.abs(unitZ));
                     if (!(larger <= 1.0E-6)) {
                        double scale = budget / larger;
                        double[] granted = CrowdSlack.claim(unitX * scale, unitZ * scale);
                        double pushX = Math.copySign(granted[0], unitX);
                        double pushZ = Math.copySign(granted[1], unitZ);
                        if (granted[0] <= 0.0 && granted[1] <= 0.0) {
                           module.lastPush = 0.0;
                        } else {
                           Vec3 velocity = player.getDeltaMovement();
                           player.setDeltaMovement(velocity.x + pushX, velocity.y, velocity.z + pushZ);
                           module.lastPush = Math.hypot(pushX, pushZ);
                           module.lastCount = CrowdSlack.peak();
                           module.pushedTicks++;
                           if (module.debug.get() && module.pushedTicks % 20 == 1) {
                              Logger.debug(String.format(Locale.ROOT, "crowd boost bodies=%d push=%.4f budget=%.4f", module.lastCount, module.lastPush, budget));
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public double lastPush() {
      return this.lastPush;
   }

   public int lastCount() {
      return this.lastCount;
   }

   public int pushedTicks() {
      return this.pushedTicks;
   }
}
