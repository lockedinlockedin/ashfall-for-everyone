package com.notmeower.client.impl.modules.housing;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;

public class AntiKnockbackModule extends Module {
   public static AntiKnockbackModule I;
   private final NumberSetting strength = this.register(
      new NumberSetting("Strength", 100.0, 0.0, 100.0, 1.0, "%").describe("How much knockback to remove. 100 removes all of it.")
   );
   private final BooleanSetting explosions = this.register(new BooleanSetting("Explosions", true).describe("Also reduces knockback from explosions."));

   public AntiKnockbackModule() {
      super("Anti Knockback", "Take less knockback", Category.HOUSING, -1);
      I = this;
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null) {
         double keep = 1.0 - this.strength.get() / 100.0;
         if (event.getPacket() instanceof ClientboundSetEntityMotionPacket motion) {
            if (motion.id() == player.getId()) {
               event.cancel();
               if (keep > 0.0) {
                  Vec3 scaled = motion.movement().scale(keep);
                  minecraft.execute(() -> {
                     LocalPlayer live = minecraft.player;
                     if (live != null) {
                        live.setDeltaMovement(scaled);
                     }
                  });
               }
            }
         } else {
            if (this.explosions.get() && event.getPacket() instanceof ClientboundExplodePacket) {
               minecraft.execute(() -> {
                  LocalPlayer live = minecraft.player;
                  if (live != null) {
                     live.setDeltaMovement(live.getDeltaMovement().scale(keep));
                  }
               });
            }
         }
      }
   }
}
