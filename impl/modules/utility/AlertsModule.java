package com.notmeower.client.impl.modules.utility;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.TextHider;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class AlertsModule extends Module {
   private final BooleanSetting threat = this.register(
      new BooleanSetting("Threat", true).movedFrom("Threat Alert", "enabled").describe("Warns you when someone is aiming at you.")
   );
   private final NumberSetting range = this.register(new NumberSetting("Range", 24.0, 6.0, 60.0, 1.0, "m").describe("How close they have to be to count."));
   private final NumberSetting angle = this.register(
      new NumberSetting("Aim Cone", 30.0, 5.0, 90.0, 1.0, "°").describe("How directly they have to be facing you.")
   );
   private final BooleanSetting proximity = this.register(
      new BooleanSetting("Proximity Only", false).describe("Warns about anyone close by, aiming at you or not.")
   );
   private final BooleanSetting mid = this.register(
      new BooleanSetting("Mid camper", true).movedFrom("Mid Alert", "enabled").describe("Warns when someone is camping the middle of the map.")
   );
   private final NumberSetting radius = this.register(
      new NumberSetting("Radius", 16.0, 4.0, 64.0, 1.0, "m").movedFrom("Mid Alert", "Radius").describe("How big the middle area is.")
   );
   private final NumberSetting centreX = this.register(
      new NumberSetting("Centre X", 1.0, -1000.0, 1000.0, 1.0).movedFrom("Mid Alert", "Centre X").describe("The middle's X coordinate.")
   );
   private final NumberSetting centreY = this.register(
      new NumberSetting("Centre Y", 67.0, 0.0, 320.0, 1.0).movedFrom("Mid Alert", "Centre Y").describe("The middle's Y coordinate.")
   );
   private final NumberSetting centreZ = this.register(
      new NumberSetting("Centre Z", 1.0, -1000.0, 1000.0, 1.0).movedFrom("Mid Alert", "Centre Z").describe("The middle's Z coordinate.")
   );
   private final BooleanSetting ignoreHeight = this.register(
      new BooleanSetting("Ignore Height", true).movedFrom("Mid Alert", "Ignore Height").describe("Counts anyone inside the circle, at any height.")
   );
   private final BooleanSetting sound = this.register(new BooleanSetting("Sound", true).describe("Plays a sound with the warning."));
   private final NumberSetting cooldown = this.register(
      new NumberSetting("Cooldown", 5.0, 1.0, 60.0, 1.0, "s").describe("How long before the same warning can fire again.")
   );
   private final BooleanSetting debug = this.register(new BooleanSetting("Debug", false).devOnly());
   private final Map<UUID, Long> lastThreat = new HashMap();
   private final Map<UUID, Long> lastMid = new HashMap();

   public AlertsModule() {
      super("Alerts", "Tells you when someone's aiming at you or creeping up", Category.RAVENGUARD, -1, "Threat Alert", "Mid Alert");
      this.range.visibleWhen(this.threat::get).revealedBy(this.threat);
      this.angle.visibleWhen(this.threat::get).revealedBy(this.threat);
      this.proximity.visibleWhen(this.threat::get).revealedBy(this.threat);
      this.radius.visibleWhen(this.mid::get).revealedBy(this.mid);
      this.centreX.visibleWhen(this.mid::get).revealedBy(this.mid);
      this.centreY.visibleWhen(this.mid::get).revealedBy(this.mid);
      this.centreZ.visibleWhen(this.mid::get).revealedBy(this.mid);
      this.ignoreHeight.visibleWhen(this.mid::get).revealedBy(this.mid);
   }

   @Override
   protected void onDisable() {
      this.lastThreat.clear();
      this.lastMid.clear();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (minecraft.player != null && level != null && minecraft.screen == null && !LocationUtils.inTown()) {
         boolean wantThreat = this.threat.get();
         boolean wantMid = this.mid.get();
         if (wantThreat || wantMid) {
            long now = System.currentTimeMillis();
            long gap = (long)(this.cooldown.get() * 1000.0);
            Vec3 eye = minecraft.player.getEyePosition();
            boolean proximityOnly = this.proximity.get();
            double cosCone = Math.cos(Math.toRadians(this.angle.get()));
            double limit = this.radius.get();
            boolean flat = this.ignoreHeight.get();

            for (Player player : level.players()) {
               if (player != minecraft.player && !player.isCurrentlyGlowing() && player.isAlive()) {
                  if (wantThreat) {
                     double distance = minecraft.player.distanceTo(player);
                     boolean near = distance <= this.range.get();
                     boolean aiming = near && !proximityOnly && player.getViewVector(1.0F).dot(eye.subtract(player.getEyePosition()).normalize()) > cosCone;
                     if (near && (proximityOnly || aiming) && due(this.lastThreat, player, now, gap)) {
                        String name = TextHider.rewrite(player.getName().getString());
                        Toasts.warn("Threat", name + " · " + (int)distance + "m" + (proximityOnly ? " nearby" : " aiming at you"));
                        if (this.debug.get()) {
                           Logger.info(String.format(Locale.ROOT, "alerts threat name=%s, dist=%.1f, proximity=%s", name, distance, proximityOnly));
                        }

                        this.ping(minecraft);
                     }
                  }

                  if (wantMid) {
                     double dx = player.getX() - this.centreX.get();
                     double dy = player.getY() - this.centreY.get();
                     double dz = player.getZ() - this.centreZ.get();
                     double distance = flat ? Math.sqrt(dx * dx + dz * dz) : Math.sqrt(dx * dx + dy * dy + dz * dz);
                     if (distance <= limit && due(this.lastMid, player, now, gap)) {
                        String name = TextHider.rewrite(player.getName().getString());
                        Toasts.warn("Mid Camper", name + " · " + (int)distance + "m from mid");
                        if (this.debug.get()) {
                           Logger.info(String.format(Locale.ROOT, "alerts mid name=%s, dist=%.1f", name, distance));
                        }

                        this.ping(minecraft);
                     }
                  }
               }
            }

            this.lastThreat.entrySet().removeIf(entry -> now - (Long)entry.getValue() > 60000L);
            this.lastMid.entrySet().removeIf(entry -> now - (Long)entry.getValue() > 60000L);
         }
      }
   }

   private static boolean due(Map<UUID, Long> last, Player player, long now, long gap) {
      Long at = (Long)last.get(player.getUUID());
      if (at != null && now - at < gap) {
         return false;
      } else {
         last.put(player.getUUID(), now);
         return true;
      }
   }

   private void ping(Minecraft minecraft) {
      if (this.sound.get()) {
         minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.5F));
      }
   }
}
