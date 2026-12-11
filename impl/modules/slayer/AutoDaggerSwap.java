package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.AbilityPress;
import com.notmeower.client.impl.utils.BlazeDaggers;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SlayerBoss$Attunement;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import com.notmeower.client.impl.utils.BlazeDaggers.Pick;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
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
public class AutoDaggerSwap {
   private static final long RETRY_MS = 500L;
   private static final long SLOW_RETRY_MS = 3000L;
   private static final int QUICK_TRIES = 3;
   private static final long ATTACK_WINDOW_MS = 1000L;
   private final BooleanSetting cycle;
   private final BooleanSetting aggressive;
   private final AbilityPress clicker = new AbilityPress("daggers");
   private volatile int lastAttackId;
   private volatile long lastAttackAt;
   private SlayerBoss$Attunement answering;
   private int pendingSlot = -1;
   private SlayerBoss$Attunement pendingWas;
   private long swappedTick = Long.MIN_VALUE;
   private long clickedAt;
   private int attempts;

   AutoDaggerSwap(BooleanSetting cycle, BooleanSetting aggressive) {
      this.cycle = cycle;
      this.aggressive = aggressive;
   }

   void reset() {
      this.clicker.reset();
      this.idle();
      this.answering = null;
      this.settled();
      this.clickedAt = 0L;
      this.lastAttackId = 0;
      this.lastAttackAt = 0L;
   }

   void tick(boolean deploying) {
      Minecraft minecraft = Minecraft.getInstance();
      this.clicker.beginTick();
      if (deploying) {
         this.idle();
      } else {
         LocalPlayer self = minecraft.player;
         if (self != null && minecraft.gameMode != null && minecraft.screen == null && self.isAlive()) {
            long now = System.currentTimeMillis();
            if (now - this.lastAttackAt > 1000L) {
               this.idle();
            } else {
               SlayerBoss$Attunement shield = this.wanted();
               if (shield == null) {
                  this.idle();
               } else {
                  if (shield != this.answering) {
                     this.answering = shield;
                     this.settled();
                  }

                  Inventory inventory = self.getInventory();
                  if (this.aggressive.get() || BlazeDaggers.familyOf(inventory.getSelectedItem()) != null) {
                     Pick pick = BlazeDaggers.pick(inventory, shield);
                     if (pick == null) {
                        Debug.state("daggers", "carry", "nothing for " + shield.label());
                     } else {
                        if (Debug.on("daggers")) {
                           Debug.state(
                              "daggers",
                              "want",
                              shield.label()
                                 + " -> slot "
                                 + pick.slot()
                                 + " reading "
                                 + describe(BlazeDaggers.attunementOf(inventory.getItem(pick.slot())))
                                 + (pick.cycle() ? ", cycle" : ", already right")
                           );
                        }

                        if (inventory.getSelectedSlot() != pick.slot()) {
                           inventory.setSelectedSlot(pick.slot());
                           this.swappedTick = this.clicker.tick();
                        } else if (!pick.cycle()) {
                           this.settled();
                        } else if (!pick.known()) {
                           Debug.state("daggers", "tooltip", "no attunement line on slot " + pick.slot());
                        } else if (!this.cycle.get()) {
                           Debug.state("daggers", "cycle", "wanted, but Cycle attunement is off");
                        } else if (this.clicker.tick() > this.swappedTick) {
                           if (this.pendingSlot >= 0) {
                              if (BlazeDaggers.attunementOf(inventory.getItem(this.pendingSlot)) != this.pendingWas) {
                                 this.settled();
                              } else if (now - this.clickedAt < (this.attempts < 3 ? 500L : 3000L)) {
                                 return;
                              }
                           }

                           if (this.clicker.click("slot " + pick.slot() + " can be cycled toward " + shield.label())) {
                              this.pendingSlot = pick.slot();
                              this.pendingWas = BlazeDaggers.attunementOf(inventory.getItem(pick.slot()));
                              this.clickedAt = now;
                              this.attempts++;
                              Debug.log(
                                 "daggers",
                                 "cycling slot " + pick.slot() + " from " + describe(this.pendingWas) + " toward " + shield.label() + ", try " + this.attempts
                              );
                           }
                        }
                     }
                  }
               }
            }
         } else {
            this.idle();
         }
      }
   }

   int presses() {
      return this.clicker.presses();
   }

   boolean pressing() {
      return this.clicker.pressing();
   }

   boolean holding() {
      return this.clicker.holding();
   }

   void sawPacket(Object packet) {
      this.clicker.sawPacket(packet);
   }

   private void settled() {
      this.clicker.settle();
      this.pendingSlot = -1;
      this.pendingWas = null;
      this.attempts = 0;
   }

   private SlayerBoss$Attunement wanted() {
      SlayerBoss$Sighting struck = null;
      SlayerBoss$Sighting any = null;

      for (SlayerBoss$Sighting sighting : SlayerBoss.sightings()) {
         if (sighting.mine() && !sighting.immune()) {
            if (sighting.body().getId() == this.lastAttackId) {
               struck = sighting;
               break;
            }

            if (any == null) {
               any = sighting;
            }
         }
      }

      SlayerBoss$Sighting on = struck != null ? struck : any;
      if (on == null) {
         return null;
      } else if (on.attunement() != null) {
         return on.attunement();
      } else {
         SlayerBoss$Attunement announced = SlayerBoss.attunement();
         if (announced != null && on.part().shields(announced)) {
            Debug.state("daggers", "source", "title, no shield line on " + on.part().wireName());
            return announced;
         } else {
            return null;
         }
      }
   }

   void sawAttack(ServerboundAttackPacket attack) {
      this.lastAttackId = attack.entityId();
      this.lastAttackAt = System.currentTimeMillis();
   }

   private static String describe(SlayerBoss$Attunement attunement) {
      return attunement == null ? "nothing" : attunement.label();
   }

   private void idle() {
      this.swappedTick = Long.MIN_VALUE;
   }
}
