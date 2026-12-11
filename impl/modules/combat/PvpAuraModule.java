package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.events.TickEndEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import com.notmeower.client.impl.utils.AntiBot;
import com.notmeower.client.impl.utils.Teams;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class PvpAuraModule extends MeleeAura {
   public static PvpAuraModule I;
   private final BooleanSetting extraMobs = this.register(
      new BooleanSetting("Extra Mobs", false)
         .describe("Also attacks iron golems and silverfish that aren't your team's, the ones bought from the Bed Wars shop.")
   );
   private final BooleanSetting marker = this.register(
      new BooleanSetting("Hit Marker", false).describe("Puts a glowing dot on your target where your next swing will land.")
   );
   private final RgbSetting markerColour = this.register(new RgbSetting("Marker Color", -30157).describe("The colour of the dot."));
   private final NumberSetting markerSize = this.register(new NumberSetting("Marker Size", 0.07, 0.02, 0.25, 0.01).describe("How big the dot is, in blocks."));
   private static final double PULSE_DEPTH = 0.18;
   private static final double PULSE_RATE = 5.5;
   private static final int HALO_RINGS = 3;

   public PvpAuraModule() {
      super("PvP Aura", "Attacks the players near you, never your team");
      I = this;
      this.tag("bed wars", "sky wars");
      this.markerColour.visibleWhen(this.marker::get);
      this.markerSize.visibleWhen(this.marker::get);
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.tick();
   }

   @EventHandler
   private void onRender2D(Render2DEvent event) {
      this.frame(event);
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      this.packet(event);
   }

   @EventHandler
   private void onPacketSend(PacketSendEvent event) {
      this.sent(event);
   }

   @EventHandler
   private void onTickEnd(TickEndEvent event) {
      this.tickEnd(event);
   }

   @EventHandler
   private void onWorldOverlay(WorldOverlayEvent event) {
      if (this.marker.get() && Screens.worldOverlaysVisible()) {
         Vec3 aim = this.aimPoint();
         WorldRender$View view = WorldRender.camera();
         if (aim != null && view != null) {
            int argb = this.markerColour.argb();
            double size = this.markerSize.get();
            double beat = 1.0 + 0.18 * Math.sin(System.nanoTime() / 1.0E9 * 5.5);

            for (int ring = 3; ring >= 1; ring--) {
               float share = ring / 4.0F;
               WorldRender.dot(view, aim, size * beat * (1.0 + ring * 0.85), WorldRender.fade(argb, 0.16F * (1.0F - share)));
            }

            WorldRender.dot(view, aim, size * beat, argb);
         }
      }
   }

   @Override
   protected boolean admits(LivingEntity living, LocalPlayer player, ClientLevel level) {
      if (living instanceof Player other) {
         return enemy(other);
      } else {
         return !(living instanceof IronGolem) && !(living instanceof Silverfish) ? false : this.extraMobs.get() && !ours(player, living);
      }
   }

   public static boolean enemy(Player other) {
      return fightable(other) && !bot(other) && !teammate(other);
   }

   static boolean fightable(Player other) {
      return !other.isSpectator() && other.getPose() != Pose.DYING;
   }

   private static boolean bot(Player other) {
      AntiBotModule antiBot = AntiBotModule.I;
      return antiBot != null && antiBot.isEnabled() ? AntiBotModule.isBot(other) : AntiBot.isBot(other, true, true);
   }

   private static boolean teammate(Player other) {
      AntiBotModule antiBot = AntiBotModule.I;
      return antiBot != null && antiBot.isEnabled() ? AntiBotModule.isTeammate(other) : Teams.isTeammate(other, 7);
   }

   private static boolean ours(LocalPlayer self, LivingEntity mob) {
      int mine = Teams.nameColour(self);
      if (mine < 0) {
         return false;
      } else {
         Integer theirs = Teams.mobNameColour(mob);
         return theirs != null && theirs == mine;
      }
   }
}
