package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SlayerBoss$Part;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import com.notmeower.client.mixin.MultiPlayerGameModeAccessor;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.AABB;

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
class AutoStake {
   static final String[] STAKES = new String[]{"SHARP_STEAK_STAKE", "STEAK_STAKE"};
   private static final double[] BLOODFIEND_AT = new double[]{125.0, 220.0, 360.0, 480.0, 600.0};
   private static final long RESTORE_AFTER_TICKS = 3L;
   private static final Pattern FARM_MOB = Pattern.compile("(?<name>FLEDGLING|THRALL|SPLATTER)\\b.*?(?<now>[\\d,.]+)(?:/[\\d,.]+)?\\s*(?:❤|\\x{E010})");
   private long tick;
   private long askedTick = Long.MIN_VALUE;
   private int stakeSlot = -1;
   private int returnTo = -1;
   private boolean toldNoStake;
   private int stakes;

   void reset(LocalPlayer self) {
      this.restore(self);
      this.askedTick = Long.MIN_VALUE;
      this.toldNoStake = false;
   }

   boolean swapped() {
      return this.stakeSlot >= 0;
   }

   int stakes() {
      return this.stakes;
   }

   void tick(LocalPlayer self) {
      this.tick++;
      if (this.stakeSlot >= 0 && this.tick - this.askedTick > 3L) {
         this.restore(self);
      }
   }

   void sawAttack(LocalPlayer self) {
      if (this.stakeSlot >= 0 && self != null && self.getInventory().getSelectedSlot() == this.stakeSlot) {
         this.stakes++;
         Debug.log("heal", "stake hit " + this.stakes);
      }
   }

   boolean holdAttack(LocalPlayer self, LivingEntity target, boolean handBusy) {
      if (!finishable(target)) {
         return false;
      } else {
         int slot = AutoHeal.slotOf(self, STAKES);
         if (slot < 0) {
            if (!this.toldNoStake) {
               this.toldNoStake = true;
               Chat.warn("Auto Stake needs a Steak Stake in your hotbar.");
            }

            return false;
         } else {
            this.toldNoStake = false;
            this.askedTick = this.tick;
            Inventory inventory = self.getInventory();
            if (inventory.getSelectedSlot() != slot) {
               if (handBusy) {
                  return true;
               } else {
                  if (this.stakeSlot < 0) {
                     this.returnTo = inventory.getSelectedSlot();
                  }

                  this.stakeSlot = slot;
                  inventory.setSelectedSlot(slot);
                  Logger.info("auto stake: target=" + target.getType().toShortString() + " slot=" + slot);
                  return true;
               }
            } else {
               Minecraft minecraft = Minecraft.getInstance();
               return minecraft.gameMode == null || ((MultiPlayerGameModeAccessor)minecraft.gameMode).getCarriedIndex() != slot;
            }
         }
      }
   }

   static boolean finishable(LivingEntity target) {
      for (SlayerBoss$Sighting sighting : SlayerBoss.sightings()) {
         if (sighting.body() == target) {
            if (sighting.part() == SlayerBoss$Part.BLOODFIEND && !(sighting.health() < 0.0)) {
               double at = sighting.tier() >= 1 && sighting.tier() <= BLOODFIEND_AT.length
                  ? BLOODFIEND_AT[sighting.tier() - 1]
                  : (sighting.maxHealth() > 0.0 ? sighting.maxHealth() * 0.2 : -1.0);
               return sighting.health() <= at;
            }

            return false;
         }
      }

      return farmMobFinishable(target);
   }

   private static boolean farmMobFinishable(LivingEntity target) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return false;
      } else {
         AABB column = target.getBoundingBox().inflate(0.2, 0.0, 0.2).expandTowards(0.0, 1.5, 0.0);

         for (Entity tag : minecraft.level.getEntities(target, column, other -> !(other instanceof LivingEntity) || other instanceof ArmorStand)) {
            String text = SlayerBoss.nametagText(tag);
            if (text != null) {
               double at = farmMobAt(text);
               if (at >= 0.0) {
                  return at > 0.0;
               }
            }
         }

         return false;
      }
   }

   static double farmMobAt(String line) {
      Matcher matcher = FARM_MOB.matcher(line.toUpperCase(Locale.ROOT));
      if (!matcher.find()) {
         return -1.0;
      } else {
         String exception = matcher.group("name");

         double threshold = switch (exception) {
            case "FLEDGLING" -> 42.0;
            case "THRALL" -> 38.0;
            default -> 32.0;
         };

         try {
            double now = Double.parseDouble(matcher.group("now").replace(",", ""));
            return now <= threshold ? 1.0 : 0.0;
         } catch (NumberFormatException var6) {
            return 0.0;
         }
      }
   }

   private void restore(LocalPlayer self) {
      if (this.stakeSlot >= 0) {
         if (self != null && this.returnTo >= 0 && this.returnTo != this.stakeSlot && self.getInventory().getSelectedSlot() == this.stakeSlot) {
            self.getInventory().setSelectedSlot(this.returnTo);
         }

         this.stakeSlot = -1;
         this.returnTo = -1;
      }
   }
}
