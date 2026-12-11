package com.notmeower.client.impl.dungeon.terminal;

import com.notmeower.client.commons.Debug;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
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
public final class TerminalBoard {
   private static final int NONE = -1;
   private static volatile TerminalType type;
   private static volatile String capture;
   private static volatile int containerId = -1;
   private static volatile int stateId;
   private static volatile ItemStack[] slots = new ItemStack[0];
   private static volatile long openedAt;
   private static volatile long lastUpdateAt;
   private static final Set<Integer> pending = ConcurrentHashMap.newKeySet();
   private static final Map<Integer, ItemStack> clickedAs = new ConcurrentHashMap();
   private static final Map<Integer, Long> clickedAt = new ConcurrentHashMap();
   private static volatile int rubixTarget = -1;
   private static final Set<Integer> described = ConcurrentHashMap.newKeySet();
   private static volatile boolean loaded;
   private static volatile long loadedAt;
   public static final String DEBUG = "autoterm";
   private static final AtomicInteger ackedTotal = new AtomicInteger();
   private static final AtomicInteger droppedTotal = new AtomicInteger();

   private TerminalBoard() {
   }

   private static long at() {
      return openedAt == 0L ? 0L : System.currentTimeMillis() - openedAt;
   }

   private static void trace(String message) {
      Debug.log("autoterm", "+" + at() + "ms " + message);
   }

   public static TerminalType type() {
      return type;
   }

   public static String capture() {
      return capture;
   }

   public static int containerId() {
      return containerId;
   }

   public static ItemStack[] board() {
      return slots;
   }

   public static Set<Integer> pending() {
      return pending;
   }

   public static int ackedTotal() {
      return ackedTotal.get();
   }

   public static int droppedTotal() {
      return droppedTotal.get();
   }

   public static long openedAt() {
      return openedAt;
   }

   public static boolean open() {
      return type != null && containerId != -1;
   }

   public static boolean loaded() {
      return loaded;
   }

   public static long loadedAt() {
      return loadedAt;
   }

   public static int described() {
      return described.size();
   }

   public static int rubixTarget() {
      return rubixTarget;
   }

   public static void rubixTarget(int target) {
      rubixTarget = target;
   }

   public static void onPacket(Packet<?> packet) {
      if (!(packet instanceof ClientboundBundlePacket bundle)) {
         if (packet instanceof ClientboundOpenScreenPacket open) {
            onOpen(open);
         } else if (packet instanceof ClientboundContainerSetSlotPacket slot) {
            onSetSlot(slot);
         } else if (packet instanceof ClientboundContainerSetContentPacket content) {
            onSetContent(content);
         } else if (packet instanceof ClientboundContainerClosePacket close && close.getContainerId() == containerId) {
            trace("CLOSE container=" + containerId);
            reset();
         }
      } else {
         for (Packet<?> inner : bundle.subPackets()) {
            onPacket(inner);
         }
      }
   }

   private static void onOpen(ClientboundOpenScreenPacket open) {
      TerminalType opened = TerminalType.identify(open.getTitle().getString());
      if (opened == null) {
         reset();
      } else {
         type = opened;
         capture = opened.capture(open.getTitle().getString());
         containerId = open.getContainerId();
         ItemStack[] fresh = new ItemStack[opened.windowSize()];
         Arrays.fill(fresh, ItemStack.EMPTY);
         slots = fresh;
         pending.clear();
         clickedAs.clear();
         clickedAt.clear();
         rubixTarget = -1;
         described.clear();
         loaded = false;
         loadedAt = 0L;
         stateId = 0;
         openedAt = System.currentTimeMillis();
         lastUpdateAt = openedAt;
         trace("OPEN type=" + opened + " container=" + containerId + " size=" + fresh.length + " capture=" + capture);
      }
   }

   private static void onSetSlot(ClientboundContainerSetSlotPacket packet) {
      ItemStack[] current = slots;
      if (packet.getContainerId() == containerId && containerId != -1) {
         int slot = packet.getSlot();
         if (slot >= 0 && slot < current.length) {
            ItemStack[] next = (ItemStack[])current.clone();
            next[slot] = packet.getItem();
            slots = next;
            stateId = packet.getStateId();
            boolean changed = !ItemStack.matches(current[slot] == null ? ItemStack.EMPTY : current[slot], packet.getItem());
            boolean wasPending = pending.contains(slot);
            acknowledge(slot, packet.getItem());
            lastUpdateAt = System.currentTimeMillis();
            if (Debug.on("autoterm")) {
               trace(
                  "SETSLOT slot="
                     + slot
                     + " state="
                     + stateId
                     + (changed ? " CHANGED" : " same")
                     + (wasPending ? (pending.contains(slot) ? " pending-held" : " ACKED") : "")
                     + " -> "
                     + describe(packet.getItem())
               );
            }

            if (described.add(slot) && !loaded && described.size() >= current.length) {
               loaded = true;
               loadedAt = lastUpdateAt;
               trace("LOADED described=" + described.size() + "/" + current.length);
            }
         }
      }
   }

   private static void onSetContent(ClientboundContainerSetContentPacket packet) {
      if (packet.containerId() == containerId && containerId != -1) {
         List<ItemStack> items = packet.items();
         ItemStack[] next = new ItemStack[slots.length];

         for (int slot = 0; slot < next.length; slot++) {
            next[slot] = slot < items.size() ? (ItemStack)items.get(slot) : ItemStack.EMPTY;
         }

         slots = next;
         stateId = packet.stateId();
         int before = pending.size();

         for (int slot = 0; slot < next.length; slot++) {
            acknowledge(slot, next[slot]);
         }

         int acked = before - pending.size();
         int dropped = 0;
         if (acked > 0 && !pending.isEmpty()) {
            dropped = pending.size();
            droppedTotal.addAndGet(dropped);
            pending.clear();
            clickedAs.clear();
            clickedAt.clear();
         }

         lastUpdateAt = System.currentTimeMillis();
         trace("CONTENT state=" + stateId + " slots=" + next.length + " acked=" + acked + " dropped=" + dropped + " pending=" + pending.size());
         if (!loaded) {
            loaded = true;
            loadedAt = lastUpdateAt;
         }
      }
   }

   public static void adopt(String title, int menuContainerId, List<ItemStack> items) {
      TerminalType opened = TerminalType.identify(title);
      if (opened == null) {
         reset();
      } else {
         type = opened;
         capture = opened.capture(title);
         containerId = menuContainerId;
         ItemStack[] fresh = new ItemStack[opened.windowSize()];

         for (int slot = 0; slot < fresh.length; slot++) {
            fresh[slot] = slot < items.size() ? (ItemStack)items.get(slot) : ItemStack.EMPTY;
         }

         slots = fresh;
         pending.clear();
         clickedAs.clear();
         clickedAt.clear();
         rubixTarget = -1;
         described.clear();
         openedAt = System.currentTimeMillis();
         lastUpdateAt = openedAt;
         loaded = true;
         loadedAt = openedAt;
      }
   }

   public static void clicked(int slot) {
      ItemStack[] current = slots;
      pending.add(slot);
      clickedAs.put(slot, slot >= 0 && slot < current.length ? current[slot] : ItemStack.EMPTY);
      clickedAt.put(slot, System.currentTimeMillis());
      trace("CLICKED slot=" + slot + " pending=" + pending.size());
   }

   private static void acknowledge(int slot, ItemStack now) {
      if (pending.contains(slot)) {
         ItemStack before = (ItemStack)clickedAs.get(slot);
         if (before == null || !ItemStack.matches(before, now == null ? ItemStack.EMPTY : now)) {
            pending.remove(slot);
            clickedAs.remove(slot);
            clickedAt.remove(slot);
            ackedTotal.incrementAndGet();
         }
      }
   }

   public static void resync(long thresholdMs) {
      if (!pending.isEmpty()) {
         long now = System.currentTimeMillis();
         int dropped = 0;

         for (int slot : Set.copyOf(pending)) {
            Long sentAt = (Long)clickedAt.get(slot);
            if (sentAt == null || now - sentAt > thresholdMs) {
               pending.remove(slot);
               clickedAs.remove(slot);
               clickedAt.remove(slot);
               dropped++;
            }
         }

         if (dropped != 0) {
            droppedTotal.addAndGet(dropped);
            trace("RESYNC dropped=" + dropped + " (unacknowledged " + thresholdMs + "ms)");
         }
      }
   }

   private static String describe(ItemStack stack) {
      return stack != null && !stack.isEmpty() ? stack.getItem().toString() + "x" + stack.getCount() + (stack.hasFoil() ? " +foil" : "") : "(empty)";
   }

   public static void reset() {
      type = null;
      capture = null;
      containerId = -1;
      stateId = 0;
      slots = new ItemStack[0];
      pending.clear();
      clickedAs.clear();
      clickedAt.clear();
      rubixTarget = -1;
      described.clear();
      loaded = false;
      loadedAt = 0L;
      openedAt = 0L;
      lastUpdateAt = 0L;
   }
}
