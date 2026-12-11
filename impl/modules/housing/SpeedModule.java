package com.notmeower.client.impl.modules.housing;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.phys.Vec3;

public class SpeedModule extends Module {
   public static SpeedModule I;
   private static final Identifier SPEED_ID = Identifier.fromNamespaceAndPath("ashfall", "speed");
   private static final String MODE_ATTRIBUTE = "Attribute";
   private static final String MODE_MOTION = "Motion";
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "Attribute", "Attribute", "Motion").describe("Two ways of going faster. Try the other one if this one doesn't work.")
   );
   private final NumberSetting multiplier = this.register(new NumberSetting("Multiplier", 1.5, 1.0, 5.0, 0.1, "x").describe("How much faster you walk."));
   private final BooleanSetting groundedOnly = this.register(new BooleanSetting("Grounded only", true).describe("Leaves your movement in the air alone."));
   private static final double GROUND_FRICTION = 0.546;

   public SpeedModule() {
      super("Speed", "Move faster", Category.HOUSING, -1);
      I = this;
   }

   @Override
   protected void onDisable() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         remove(player, Attributes.MOVEMENT_SPEED);
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         boolean allowed = !this.groundedOnly.get() || player.onGround();
         if (this.mode.is("Attribute")) {
            if (!allowed) {
               remove(player, Attributes.MOVEMENT_SPEED);
            } else {
               AttributeInstance instance = player.getAttribute(Attributes.MOVEMENT_SPEED);
               if (instance != null) {
                  instance.addOrUpdateTransientModifier(new AttributeModifier(SPEED_ID, this.multiplier.get() - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
               }
            }
         } else {
            remove(player, Attributes.MOVEMENT_SPEED);
            if (allowed) {
               Vec3 movement = player.getDeltaMovement();
               double horizontal = movement.horizontalDistance();
               if (!(horizontal < 0.001)) {
                  double scale = motionScale(horizontal, player.getSpeed(), this.multiplier.get());
                  player.setDeltaMovement(movement.x * scale, movement.y, movement.z * scale);
               }
            }
         }
      }
   }

   static double motionScale(double horizontal, double speed, double multiplier) {
      double cap = speed * (multiplier / 0.45399999999999996 - 1.0);
      double wanted = Math.min(horizontal * multiplier, Math.max(cap, horizontal));
      return wanted / horizontal;
   }

   private static void remove(LocalPlayer player, Holder<Attribute> attribute) {
      AttributeInstance instance = player.getAttribute(attribute);
      if (instance != null) {
         instance.removeModifier(SPEED_ID);
      }
   }
}
