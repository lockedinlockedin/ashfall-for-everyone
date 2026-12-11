package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.events.TickEndEvent;
import com.notmeower.client.impl.modules.dungeons.DojoQolModule;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import com.notmeower.client.impl.modules.slayer.SlayerQolModule;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.SlayerBoss;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

public class SkyblockAuraModule extends MeleeAura {
   public static final String DEBUG = "aura";
   public static SkyblockAuraModule I;
   private final StringSetting neverSwing = this.register(
      new StringSetting("Never swing", "ASPECT_OF_THE_VOID, ASPECT_OF_THE_END, RAGNAROCK, SWORD_OF_BAD_HEALTH")
         .describe("SkyBlock item IDs it never swings with, comma separated. For swords you don't kill with.")
   );
   private List<String> blocked = List.of();
   private String blockedFrom;
   private final BooleanSetting attackPlayers = this.register(
      new BooleanSetting("Attack Players", false).describe("Whether other players count as targets. On SkyBlock this mostly just hits bystanders.")
   );
   private static final Pattern HEALTH_TAG = Pattern.compile("[\\d.,]+[kKmMbB]?(?:/[\\d.,]+[kKmMbB]?)?\\s*❤");

   public SkyblockAuraModule() {
      super("Skyblock Aura", "Kill Aura oriented towards Skyblock");
      I = this;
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

   @Override
   protected boolean refuses(ItemStack weapon) {
      String text = this.neverSwing.get();
      if (text != null && !text.isBlank()) {
         if (!text.equals(this.blockedFrom)) {
            List<String> parsed = new ArrayList();

            for (String entry : text.split(",")) {
               String trimmed = normalise(entry.trim());
               if (!trimmed.isEmpty()) {
                  parsed.add(trimmed);
               }
            }

            this.blocked = List.copyOf(parsed);
            this.blockedFrom = text;
         }

         String id = normalise(ItemTags.skyblockId(weapon));
         String name = normalise(weapon.getHoverName().getString());
         if (id.isEmpty() && name.isEmpty()) {
            return false;
         } else {
            for (String entryx : this.blocked) {
               if (id.contains(entryx) || name.contains(entryx)) {
                  Debug.state("aura", "weapon", id + " / " + name + " — matched \"" + entryx + "\" on the never-swing list, standing down");
                  return true;
               }
            }

            Debug.state("aura", "weapon", id + " / " + name + " — swinging, category=" + ItemTags.skyblockCategory(weapon));
            return false;
         }
      } else {
         return false;
      }
   }

   private static String normalise(String text) {
      return text == null ? "" : text.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
   }

   @Override
   protected boolean admits(LivingEntity living, LocalPlayer player, ClientLevel level) {
      boolean person = living instanceof Player body && !underHealthTag(level, body) && !SlayerBoss.bloodfiendBody(body) && !SlayerQolModule.fightMob(body);
      if (person && !this.attackPlayers.get()) {
         return false;
      } else if (person && AntiBotModule.isBot((Player)living)) {
         return false;
      } else if (!person && underClickTag(level, living)) {
         return false;
      } else if (living instanceof Silverfish && LocationUtils.isCurrentArea(Island.RIFT)) {
         return false;
      } else {
         return DojoQolModule.avoid(living) ? false : !SlayerQolModule.avoid(living);
      }
   }

   private static boolean underHealthTag(ClientLevel level, Player body) {
      AABB column = body.getBoundingBox().inflate(0.2, 0.0, 0.2).expandTowards(0.0, 1.5, 0.0);

      for (Entity tag : level.getEntities(body, column, other -> !(other instanceof Player))) {
         String text = SlayerBoss.nametagText(tag);
         if (text != null && HEALTH_TAG.matcher(text).find()) {
            return true;
         }
      }

      return false;
   }

   private static boolean underClickTag(ClientLevel level, LivingEntity body) {
      AABB column = body.getBoundingBox().inflate(0.2, 0.0, 0.2).expandTowards(0.0, 1.5, 0.0);

      for (Entity tag : level.getEntities(body, column, other -> !(other instanceof LivingEntity) || other instanceof ArmorStand)) {
         String text = SlayerBoss.nametagText(tag);
         if (text != null && text.strip().equals("CLICK")) {
            return true;
         }
      }

      return false;
   }
}
