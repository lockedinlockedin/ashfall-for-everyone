package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.modules.slayer.AutoOrb.1;
import com.notmeower.client.impl.utils.AbilityPress;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SlayerBoss$Part;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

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
class AutoOrb {
   static final String DEBUG = "orb";
   private static final String CATEGORY = "DEPLOYABLE";
   private static final long FIGHT_OVER_MS = 8000L;
   private static final long DEADLINE_TICKS = 60L;
   private final BooleanSetting on;
   private final StringSetting id;
   private final AbilityPress clicker = new AbilityPress("orb");
   private AutoOrb.Step step = AutoOrb.Step.IDLE;
   private long sawFight;
   private boolean spent;
   private boolean opener;
   private int orbSlot = -1;
   private int returnTo = -1;
   private int owedReturn = -1;
   private long armedTick = Long.MIN_VALUE;
   private long swappedTick = Long.MIN_VALUE;
   private long pressedTick = Long.MIN_VALUE;
   private int deploys;

   AutoOrb(BooleanSetting on, StringSetting id) {
      this.on = on;
      this.id = id;
   }

   boolean busy() {
      return this.step != AutoOrb.Step.IDLE;
   }

   boolean holding() {
      return this.clicker.holding();
   }

   boolean pressing() {
      return this.clicker.pressing();
   }

   int deploys() {
      return this.deploys;
   }

   void sawPacket(Object packet) {
      this.clicker.sawPacket(packet);
   }

   void reset() {
      this.clicker.reset();
      this.step = AutoOrb.Step.IDLE;
      this.sawFight = 0L;
      this.spent = false;
      this.orbSlot = -1;
      this.returnTo = -1;
      this.owedReturn = -1;
      this.armedTick = Long.MIN_VALUE;
      this.swappedTick = Long.MIN_VALUE;
      this.pressedTick = Long.MIN_VALUE;
   }

   void tick() {
      Minecraft minecraft = Minecraft.getInstance();
      this.clicker.beginTick();
      this.track();
      LocalPlayer self = minecraft.player;
      boolean handFree = self != null && minecraft.gameMode != null && minecraft.screen == null && self.isAlive();
      if (this.on.get() && handFree) {
         if (this.step != AutoOrb.Step.IDLE || this.owedReturn < 0 || !this.spent && this.opener) {
            if (this.step != AutoOrb.Step.IDLE || this.begin(self)) {
               if (this.clicker.tick() - this.armedTick > 60L) {
                  Debug.chat("orb", "gave up on the deploy — nothing came of it in 60 ticks; is the use key held down?");
                  if (this.returnTo >= 0 && this.returnTo != this.orbSlot) {
                     this.owedReturn = this.returnTo;
                  }

                  this.finish();
               } else {
                  switch (this.step) {
                     case SWAP:
                        this.swap(self);
                        break;
                     case PRESS:
                        this.press(self);
                        break;
                     case RESTORE:
                        this.restore(self);
                  }
               }
            }
         } else {
            this.payBack(self);
         }
      } else {
         this.abandon();
         if (handFree && this.owedReturn >= 0) {
            this.payBack(self);
         }
      }
   }

   private void track() {
      boolean any = false;
      boolean opener = false;

      for (SlayerBoss$Sighting sighting : SlayerBoss.sightings()) {
         if (sighting.mine()) {
            any = true;
            if (opensAFight(sighting.part())) {
               opener = true;
               break;
            }
         }
      }

      long now = System.currentTimeMillis();
      if (any) {
         this.sawFight = now;
      } else if (this.sawFight > 0L && now - this.sawFight > 8000L) {
         this.sawFight = 0L;
         this.spent = false;
      }

      this.opener = opener;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static boolean opensAFight(SlayerBoss$Part part) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$utils$SlayerBoss$Part[part.ordinal()]) {
         case 1, 2, 3 -> true;
         case 4, 5 -> false;
         default -> throw new MatchException(null, null);
      };
   }

   private boolean begin(LocalPlayer self) {
      if (this.opener && !this.spent) {
         Integer slot = this.find(self);
         if (slot == null) {
            this.spent = true;
            String wanted = this.id.get() == null ? "" : this.id.get().trim();
            Debug.chat("orb", "boss up, but nothing to deploy — " + (wanted.isEmpty() ? "no DEPLOYABLE in the hotbar" : "no " + wanted + " in the hotbar"));
            return false;
         } else {
            this.orbSlot = slot;
            this.returnTo = this.owedReturn >= 0 ? this.owedReturn : self.getInventory().getSelectedSlot();
            this.owedReturn = -1;
            this.armedTick = this.clicker.tick();
            this.swappedTick = Long.MIN_VALUE;
            this.pressedTick = Long.MIN_VALUE;
            this.step = AutoOrb.Step.SWAP;
            Debug.chat("orb", "boss up — deploying " + describe(self.getInventory().getItem(slot)) + " from slot " + slot);
            return true;
         }
      } else {
         return false;
      }
   }

   private Integer find(LocalPlayer self) {
      String wanted = this.id.get() == null ? "" : this.id.get().trim();
      if (!wanted.isEmpty()) {
         return Hotbar.slotOfId(self, wanted);
      } else {
         Inventory inventory = self.getInventory();

         for (int slot = 0; slot < 9; slot++) {
            if (ItemTags.skyblockCategory(inventory.getItem(slot)).startsWith("DEPLOYABLE")) {
               return slot;
            }
         }

         return null;
      }
   }

   private void swap(LocalPlayer self) {
      Inventory inventory = self.getInventory();
      if (inventory.getSelectedSlot() != this.orbSlot) {
         inventory.setSelectedSlot(this.orbSlot);
         this.swappedTick = this.clicker.tick();
      } else if (this.clicker.tick() > this.swappedTick) {
         this.step = AutoOrb.Step.PRESS;
      }
   }

   private void press(LocalPlayer self) {
      if (self.getInventory().getSelectedSlot() != this.orbSlot) {
         this.step = AutoOrb.Step.SWAP;
      } else if (this.clicker.click("the orb in slot " + this.orbSlot + " can be deployed")) {
         this.pressedTick = this.clicker.tick();
         this.step = AutoOrb.Step.RESTORE;
      }
   }

   private void restore(LocalPlayer self) {
      if (this.clicker.tick() > this.pressedTick) {
         Inventory inventory = self.getInventory();
         if (this.returnTo != this.orbSlot && inventory.getSelectedSlot() == this.orbSlot) {
            inventory.setSelectedSlot(this.returnTo);
         }

         this.deploys = this.clicker.landed();
         this.finish();
      }
   }

   private void payBack(LocalPlayer self) {
      Inventory inventory = self.getInventory();
      if (inventory.getSelectedSlot() == this.orbSlot) {
         inventory.setSelectedSlot(this.owedReturn);
      }

      this.owedReturn = -1;
   }

   private void finish() {
      this.step = AutoOrb.Step.IDLE;
      this.clicker.settle();
      this.spent = true;
   }

   private void abandon() {
      if (this.step != AutoOrb.Step.IDLE) {
         if (this.step == AutoOrb.Step.RESTORE) {
            this.deploys = this.clicker.landed();
            this.spent = true;
         }

         if (this.returnTo >= 0 && this.returnTo != this.orbSlot) {
            this.owedReturn = this.returnTo;
         }

         this.step = AutoOrb.Step.IDLE;
         this.clicker.settle();
         Debug.log("orb", "deploy dropped before it finished");
      }
   }

   private static String describe(ItemStack stack) {
      String id = ItemTags.skyblockId(stack);
      return id.isEmpty() ? stack.getHoverName().getString() : id;
   }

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
   private static enum Step {
      IDLE,
      SWAP,
      PRESS,
      RESTORE;
   }
}
