package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.Mana;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SlayerBoss$Part;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.player.LocalPlayer;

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
class AutoIce {
   static final String ID = "HOLY_ICE";
   static final int MANA_COST = 20;
   private static final long COOLDOWN_MS = 4250L;
   private static final double RANGE = 30.0;
   private final NumberSetting at;
   private long splashedAt;
   private int splashes;
   private boolean toldNoIce;

   AutoIce(NumberSetting at) {
      this.at = at;
   }

   void reset() {
      this.splashedAt = 0L;
      this.toldNoIce = false;
   }

   int splashes() {
      return this.splashes;
   }

   void landed(long now) {
      this.splashes++;
      this.splashedAt = now;
      Debug.log("heal", "holy ice " + this.splashes + " landed");
   }

   int wants(LocalPlayer self, long now) {
      if (now - this.splashedAt < 4250L) {
         return -1;
      } else {
         double left = clawsIn(self);
         if (left < 0.0 || left > this.at.get()) {
            return -1;
         } else if (!Mana.affords(20)) {
            Debug.state("heal", "ice", "twinclaws coming but only " + Mana.current() + " mana");
            return -1;
         } else {
            int slot = AutoHeal.slotOf(self, "HOLY_ICE");
            if (slot < 0) {
               if (!this.toldNoIce) {
                  this.toldNoIce = true;
                  Chat.warn("Auto Ice needs Holy Ice in your hotbar.");
               }

               return -1;
            } else {
               this.toldNoIce = false;
               Logger.info("auto ice: twinclaws in " + left + "s slot=" + slot);
               return slot;
            }
         }
      }
   }

   private static double clawsIn(LocalPlayer self) {
      for (SlayerBoss$Sighting sighting : SlayerBoss.sightings()) {
         if (sighting.part() == SlayerBoss$Part.BLOODFIEND && sighting.mine() && sighting.twinclaws() >= 0.0 && sighting.body().distanceToSqr(self) <= 900.0) {
            return sighting.twinclaws();
         }
      }

      return -1.0;
   }
}
