package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.Mana;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;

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
class AutoHeal {
   static final String DEBUG = "heal";
   static final int MANA_COST = 50;
   static final String[] MELONS = new String[]{"LUSCIOUS_HEALING_MELON", "JUICY_HEALING_MELON", "HEALING_MELON"};
   private static final long SETTLE_MS = 1000L;
   private static final long NO_MANA_BACKOFF_MS = 3000L;
   private final NumberSetting below;
   private long healedAt;
   private long noManaUntil;
   private int heals;
   private boolean toldNoMelon;

   AutoHeal(NumberSetting below) {
      this.below = below;
   }

   void reset() {
      this.healedAt = 0L;
      this.noManaUntil = 0L;
      this.toldNoMelon = false;
   }

   int heals() {
      return this.heals;
   }

   void landed(long now) {
      this.heals++;
      this.healedAt = now;
      Debug.log("heal", "bite " + this.heals + " landed");
   }

   void finished(long now) {
      this.healedAt = Math.max(this.healedAt, now);
   }

   void sawChat(String message) {
      if (message.toLowerCase(Locale.ROOT).contains("enough mana")) {
         this.noManaUntil = System.currentTimeMillis() + 3000L;
         Logger.info("auto heal backing off: server said not enough mana");
      }
   }

   int wants(LocalPlayer self, long now) {
      float max = self.getMaxHealth();
      if (max <= 0.0F || self.getHealth() / max * 100.0 >= this.below.get()) {
         return -1;
      } else if (now - this.healedAt < 1000L || now < this.noManaUntil) {
         return -1;
      } else if (!Mana.affords(50)) {
         Debug.state("heal", "mana", "hearts low but only " + Mana.current() + " mana");
         return -1;
      } else {
         int slot = slotOf(self, MELONS);
         if (slot < 0) {
            if (!this.toldNoMelon) {
               this.toldNoMelon = true;
               Chat.warn("Auto Heal needs a Healing Melon in your hotbar.");
            }

            return -1;
         } else {
            this.toldNoMelon = false;
            int mana = Mana.current();
            Logger.info(
               "auto heal: hearts=" + Math.round(self.getHealth()) + "/" + Math.round(max) + " mana=" + (mana < 0 ? "unknown" : mana) + " slot=" + slot
            );
            return slot;
         }
      }
   }

   static int slotOf(LocalPlayer self, String... ids) {
      Inventory inventory = self.getInventory();

      for (String id : ids) {
         for (int slot = 0; slot < 9; slot++) {
            if (id.equals(ItemTags.skyblockId(inventory.getItem(slot)))) {
               return slot;
            }
         }
      }

      return -1;
   }
}
