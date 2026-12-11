package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.mixin.AccessorAbstractContainerScreen;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

public class SlotLockModule extends Module {
   public static SlotLockModule I;
   private static final int INVENTORY_SLOTS = 36;
   private static final int LOCK_FILL = 1627375676;
   private static final int LOCK_EDGE = -14276;
   private static final int PAIR_FILL = 1614596351;
   private static final int PAIR_EDGE = -12793601;
   private KeybindSetting lockKey = this.register(new KeybindSetting("Lock Key", -1).describe("Locks or unlocks the hotbar slot you are holding."));
   private BooleanSetting showOverlay = this.register(new BooleanSetting("Show Overlay", true).describe("Draws a marker on a locked slot."));
   private StringSetting locked = this.register(new StringSetting("Locked Slots", "").describe("Which slots are locked. Set these with the lock key."));
   private StringSetting pairs = this.register(new StringSetting("Swap Pairs", "").describe("Pairs of slots that swap together, written as a:b."));
   private String cachedCsv;
   private final Set<Integer> cachedSet = new HashSet();
   private String cachedPairCsv;
   private final Map<Integer, Integer> cachedPairs = new LinkedHashMap();
   private boolean keyHeld;
   private int pairing = -1;
   private int armed = -1;
   private boolean paired;

   public SlotLockModule() {
      super("Slot Lock", "Slot locking for items in your inventory", Category.MACROS, -1);
      I = this;
   }

   public boolean isLocked(int inventorySlot) {
      return this.isEnabled() && this.slots().contains(inventorySlot);
   }

   public boolean keyDown() {
      return this.keyHeld;
   }

   public int partnerOf(int inventorySlot) {
      Integer partner = (Integer)this.pairSet().get(inventorySlot);
      return partner == null ? -1 : partner;
   }

   private Set<Integer> slots() {
      String csv = this.locked.get();
      if (!csv.equals(this.cachedCsv)) {
         this.cachedCsv = csv;
         this.cachedSet.clear();

         for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
               try {
                  this.cachedSet.add(Integer.parseInt(trimmed));
               } catch (NumberFormatException var8) {
               }
            }
         }
      }

      return this.cachedSet;
   }

   private Map<Integer, Integer> pairSet() {
      String csv = this.pairs.get();
      if (!csv.equals(this.cachedPairCsv)) {
         this.cachedPairCsv = csv;
         this.cachedPairs.clear();

         for (String part : csv.split(",")) {
            String[] halves = part.trim().split(":");
            if (halves.length == 2) {
               try {
                  int a = Integer.parseInt(halves[0].trim());
                  int b = Integer.parseInt(halves[1].trim());
                  this.cachedPairs.put(a, b);
                  this.cachedPairs.put(b, a);
               } catch (NumberFormatException var9) {
               }
            }
         }
      }

      return this.cachedPairs;
   }

   private void write(Set<Integer> set) {
      StringBuilder builder = new StringBuilder();

      for (int slot : set) {
         if (!builder.isEmpty()) {
            builder.append(',');
         }

         builder.append(slot);
      }

      this.locked.set(builder.toString());
   }

   private void writePairs(Map<Integer, Integer> map) {
      StringBuilder builder = new StringBuilder();
      Set<Integer> written = new HashSet();

      for (Map$Entry<Integer, Integer> entry : map.entrySet()) {
         if (written.add(entry.getKey()) && written.add(entry.getValue())) {
            if (!builder.isEmpty()) {
               builder.append(',');
            }

            builder.append(entry.getKey()).append(':').append(entry.getValue());
         }
      }

      this.pairs.set(builder.toString());
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      int key = this.lockKey.get();
      if (key >= 32 && minecraft.screen instanceof AbstractContainerScreen<?> screen && minecraft.player != null) {
         boolean down = GLFW.glfwGetKey(minecraft.getWindow().handle(), key) == 1;
         if (down != this.keyHeld) {
            if (down) {
               this.keyHeld = true;
               this.paired = false;
               this.pairing = -1;
               Slot hovered = ((AccessorAbstractContainerScreen)screen).ashfall$getHoveredSlot();
               this.armed = inventorySlotOf(minecraft.player, hovered);
            } else {
               this.releaseKey(true);
            }
         }
      } else {
         this.releaseKey(false);
      }
   }

   private void releaseKey(boolean toggle) {
      if (toggle && !this.paired && this.armed >= 0) {
         Set<Integer> set = new HashSet(this.slots());
         if (set.remove(this.armed)) {
            this.unpair(this.armed);
         } else {
            set.add(this.armed);
         }

         this.write(set);
      }

      this.keyHeld = false;
      this.paired = false;
      this.pairing = -1;
      this.armed = -1;
   }

   public boolean onPairClick(int inventorySlot) {
      if (inventorySlot < 0) {
         return false;
      } else {
         this.paired = true;
         if (this.pairing < 0) {
            this.pairing = inventorySlot;
            Chat.send("Swap pair: slot " + inventorySlot + ". Now click the slot to pair it with.");
            return true;
         } else if (this.pairing == inventorySlot) {
            this.pairing = -1;
            Chat.send("Swap pair cancelled.");
            return true;
         } else {
            Map<Integer, Integer> map = new LinkedHashMap(this.pairSet());
            map.remove(map.get(this.pairing));
            map.remove(map.get(inventorySlot));
            map.put(this.pairing, inventorySlot);
            map.put(inventorySlot, this.pairing);
            this.writePairs(map);
            Set<Integer> set = new HashSet(this.slots());
            set.add(this.pairing);
            set.add(inventorySlot);
            this.write(set);
            Chat.send("Swap pair: slots " + this.pairing + " and " + inventorySlot + ". Shift-click either one to swap them.");
            this.pairing = -1;
            return true;
         }
      }
   }

   private void unpair(int inventorySlot) {
      Integer partner = (Integer)this.pairSet().get(inventorySlot);
      if (partner != null) {
         Map<Integer, Integer> map = new LinkedHashMap(this.pairSet());
         map.remove(inventorySlot);
         map.remove(partner);
         this.writePairs(map);
      }
   }

   public static int inventorySlotOf(Player player, Slot slot) {
      if (slot != null && slot.container == player.getInventory()) {
         int containerSlot = slot.getContainerSlot();
         return containerSlot >= 0 && containerSlot < 36 ? containerSlot : -1;
      } else {
         return -1;
      }
   }

   public void paintSlot(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> screen, Slot slot) {
      Player player = Minecraft.getInstance().player;
      if (this.isEnabled() && this.showOverlay.get() && player != null) {
         int containerSlot = inventorySlotOf(player, slot);
         if (containerSlot >= 0 && this.isLocked(containerSlot)) {
            Slot hovered = ((AccessorAbstractContainerScreen)screen).ashfall$getHoveredSlot();
            int hoveredSlot = inventorySlotOf(player, hovered);
            if (hoveredSlot >= 0) {
               int partner = this.partnerOf(hoveredSlot);
               if (containerSlot == hoveredSlot || containerSlot == partner) {
                  boolean paired = this.partnerOf(containerSlot) >= 0;
                  graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, paired ? 1614596351 : 1627375676);
                  graphics.outline(slot.x, slot.y, 16, 16, paired ? -12793601 : -14276);
               }
            }
         }
      }
   }

   public boolean blocks(Player player, Slot slot, int button, ContainerInput type) {
      if (!this.isEnabled()) {
         return false;
      } else if (type == ContainerInput.SWAP && button >= 0 && button < 9 && this.isLocked(button)) {
         return true;
      } else {
         int containerSlot = inventorySlotOf(player, slot);
         return containerSlot >= 0 && this.isLocked(containerSlot);
      }
   }
}
