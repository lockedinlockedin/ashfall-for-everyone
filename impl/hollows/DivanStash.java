package com.notmeower.client.impl.hollows;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.StoragePickerScreen;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.hollows.DivanStash.Page;
import com.notmeower.client.impl.hollows.DivanStash.Step;
import com.notmeower.client.impl.modules.mining.AutoDivanToolsModule;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.utils.InvActions;
import com.notmeower.client.impl.utils.ItemTags;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class DivanStash {
   private static final Pattern ENDER_TITLE = Pattern.compile("Ender Chest \\((\\d+)/\\d+\\)");
   private static final Pattern BACKPACK_TITLE = Pattern.compile("Backpack (?:✦ )?\\(Slot #(\\d+)\\)");
   public static final int ENDER_PAGES = 9;
   public static final int BACKPACK_SLOTS = 18;
   private static final long SURVEY_MS = 4000L;
   private static final int SLOTS_WAIT_TICKS = 10;
   private static final int STORAGE_SLOTS = 54;
   private static volatile long surveyUntil;
   private static boolean surveyRetried;
   private static Screen surveyParent;
   private static volatile int storageId = -1;
   private static volatile boolean storageContent;
   private static volatile int storageTicks;
   private static final ItemStack[] STORAGE = new ItemStack[54];
   private static final long CLICK_MS = 250L;
   private static final int READ_AFTER_TICKS = 4;
   private static final long OPEN_MS = 5000L;
   private static final long VIA_STORAGE_MS = 2500L;
   private static boolean viaStorage;
   private static boolean storageClicked;
   private static final long REFETCH_MS = 60000L;
   private static Step step;
   private static List<Page> queue = List.of();
   private static int pageIndex;
   private static long stepSince;
   private static long nextClick;
   private static int openTicks;
   private static int taken;
   private static int lastClicked = -1;
   private static int sameClicks;
   private static long fetchEnded;
   private static Runnable afterFetch;
   private static Set<String> depositing;
   private static boolean toolDeposit;
   private static final long DIG_MS = 900000L;
   private static Runnable afterDig;
   private static long digSince;
   private static boolean weEnabled;
   private static boolean installed;
   private static final DivanStash.Hooks LISTENER = new DivanStash.Hooks();

   private DivanStash() {
   }

   public static List<Page> parse(String saved) {
      List<Page> out = new ArrayList();
      if (saved == null) {
         return out;
      } else {
         for (String part : saved.split(",")) {
            String key = part.trim().toLowerCase(Locale.ROOT);
            if (key.length() >= 3) {
               boolean ender = key.startsWith("ec");
               if (ender || key.startsWith("bp")) {
                  try {
                     int number = Integer.parseInt(key.substring(2));
                     if (number >= 1 && number <= (ender ? 9 : 18)) {
                        Page page = new Page(ender, number);
                        if (!out.contains(page)) {
                           out.add(page);
                        }
                     }
                  } catch (NumberFormatException var10) {
                  }
               }
            }
         }

         return out;
      }
   }

   public static String format(List<Page> pages) {
      StringBuilder out = new StringBuilder();

      for (Page page : pages) {
         out.append(out.isEmpty() ? "" : ",").append(page.key());
      }

      return out.toString();
   }

   public static void survey() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.getConnection() != null) {
         if (running()) {
            Chat.warn("Nucleus: wait for the current storage trip to finish first.");
         } else {
            install();
            surveyParent = minecraft.screen;
            storageId = -1;
            storageContent = false;
            storageTicks = 0;
            Arrays.fill(STORAGE, ItemStack.EMPTY);
            surveyRetried = false;
            surveyUntil = System.currentTimeMillis() + 4000L;
            minecraft.getConnection().sendCommand("storage");
         }
      }
   }

   private static void onPacket(PacketReceivedEvent event) {
      if (surveyUntil != 0L) {
         Packet<?> packet = event.getPacket();
         if (packet instanceof ClientboundOpenScreenPacket open) {
            String raw = open.getTitle().getString();
            String plain = ChatFormatting.stripFormatting(raw);
            if ((plain == null ? raw : plain).trim().equals("Storage")) {
               storageId = open.getContainerId();
               event.cancel();
            }
         } else {
            int id = storageId;
            if (id >= 0) {
               if (packet instanceof ClientboundContainerSetContentPacket content && content.containerId() == id) {
                  List<ItemStack> items = content.items();

                  for (int i = 0; i < 54; i++) {
                     STORAGE[i] = i < items.size() ? (ItemStack)items.get(i) : ItemStack.EMPTY;
                  }

                  storageContent = true;
                  event.cancel();
               } else if (packet instanceof ClientboundContainerSetSlotPacket slot && slot.getContainerId() == id) {
                  if (slot.getSlot() >= 0 && slot.getSlot() < 54) {
                     STORAGE[slot.getSlot()] = slot.getItem();
                  }

                  event.cancel();
               }
            }
         }
      }
   }

   private static void surveyTick(Minecraft minecraft, LocalPlayer self) {
      long now = System.currentTimeMillis();
      int id = storageId;
      if (id < 0) {
         if (now >= surveyUntil) {
            if (!surveyRetried && minecraft.getConnection() != null) {
               surveyRetried = true;
               surveyUntil = now + 4000L;
               Logger.info(
                  "divan stash: /storage did not open the Storage menu, sending it again, screen="
                     + (minecraft.screen == null ? "none" : minecraft.screen.getTitle().getString())
               );
               minecraft.getConnection().sendCommand("storage");
            } else {
               surveyUntil = 0L;
               surveyParent = null;
               Chat.warn("Nucleus: couldn't open your Storage menu, so no pages could be listed.");
            }
         }
      } else if (storageContent || ++storageTicks >= 10) {
         surveyUntil = 0L;
         storageId = -1;
         boolean[] ender = new boolean[9];
         boolean[] backpacks = new boolean[18];

         for (int i = 0; i < 9; i++) {
            ItemStack stack = STORAGE[9 + i];
            ender[i] = !stack.isEmpty() && !stack.is(Items.RED_STAINED_GLASS_PANE) && !stack.is(Items.GRAY_DYE);
         }

         for (int i = 0; i < 18; i++) {
            ItemStack stack = STORAGE[27 + i];
            backpacks[i] = !stack.isEmpty() && !glassPane(stack) && !stack.is(Items.GRAY_DYE);
         }

         Logger.info(
            "divan stash: storage read, enderchest=" + count(ender) + " backpacks=" + count(backpacks) + " content=" + (storageContent ? "push" : "slots")
         );
         self.connection.send(new ServerboundContainerClosePacket(id));
         minecraft.setScreen(new StoragePickerScreen(ender, backpacks, surveyParent));
         surveyParent = null;
      }
   }

   public static boolean fetching() {
      return step != null;
   }

   public static boolean depositing() {
      return step != null && depositing != null;
   }

   public static boolean worthFetching(LocalPlayer self) {
      return !AutoDivanToolsModule.hasAllTools(self) && !parse(AutoNucleusModule.divanPages()).isEmpty() && System.currentTimeMillis() - fetchEnded > 60000L;
   }

   public static void startFetch(Runnable then) {
      install();
      queue = parse(AutoNucleusModule.divanPages());
      pageIndex = 0;
      taken = 0;
      afterFetch = then;
      enterOpen();
      Logger.info("divan stash: fetching, pages=" + format(queue));
   }

   private static void enterOpen() {
      step = Step.OPEN;
      stepSince = System.currentTimeMillis();
      openTicks = 0;
      viaStorage = false;
      storageClicked = false;
      lastClicked = -1;
      sameClicks = 0;
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() != null && pageIndex < queue.size()) {
         minecraft.getConnection().sendCommand(((Page)queue.get(pageIndex)).command());
      }
   }

   public static void startDeposit(Set<String> loot, Runnable then) {
      install();
      queue = parse(AutoNucleusModule.divanPages());
      if (!queue.isEmpty() && !loot.isEmpty()) {
         depositing = Set.copyOf(loot);
         pageIndex = 0;
         taken = 0;
         afterFetch = then;
         enterOpen();
         Logger.info("divan stash: depositing " + depositing + ", pages=" + format(queue));
      } else {
         if (queue.isEmpty()) {
            Chat.warn("Nucleus: Deposit Loot has nowhere to put it. Pick pages under Divan Tool Storage.");
         }

         then.run();
      }
   }

   public static void startToolDeposit(Set<String> tools, Runnable then) {
      install();
      queue = parse(AutoNucleusModule.divanPages());
      if (queue.isEmpty()) {
         then.run();
      } else {
         depositing = Set.copyOf(tools);
         toolDeposit = true;
         pageIndex = 0;
         taken = 0;
         afterFetch = then;
         enterOpen();
         Logger.info("divan stash: depositing tools " + depositing + ", pages=" + format(queue));
      }
   }

   private static boolean deposits(Slot slot) {
      ItemStack stack = slot.getItem();
      return !depositing.contains(ItemTags.skyblockId(stack)) ? false : toolDeposit || slot.getContainerSlot() >= 9 && !CrystalKit.runItem(stack);
   }

   public static Map<String, Integer> counts(LocalPlayer self) {
      Map<String, Integer> out = new HashMap();

      for (ItemStack stack : self.getInventory().getNonEquipmentItems()) {
         String id = ItemTags.skyblockId(stack);
         if (!stack.isEmpty() && !id.isEmpty()) {
            out.merge(id, stack.getCount(), Integer::sum);
         }
      }

      return out;
   }

   private static Slot nextLoot(AbstractContainerMenu menu) {
      for (Slot slot : menu.slots) {
         if (slot.container instanceof Inventory && slot.hasItem() && deposits(slot)) {
            return slot;
         }
      }

      return null;
   }

   private static boolean walkDone(LocalPlayer self) {
      if (depositing == null) {
         return AutoDivanToolsModule.hasAllTools(self);
      } else {
         for (ItemStack stack : self.getInventory().getNonEquipmentItems()) {
            if (!stack.isEmpty() && depositing.contains(ItemTags.skyblockId(stack)) && (toolDeposit || !CrystalKit.runItem(stack))) {
               return false;
            }
         }

         return true;
      }
   }

   private static void fetchTick(Minecraft minecraft, LocalPlayer self, long now) {
      if (!walkDone(self) && pageIndex < queue.size()) {
         Page page = (Page)queue.get(pageIndex);
         AbstractContainerScreen<?> screen = minecraft.screen instanceof AbstractContainerScreen<?> open && page.opened(title(open)) ? open : null;
         if (step == Step.OPEN) {
            if (screen == null) {
               if (!openViaStorage(minecraft, self, page, now)) {
                  if (now - stepSince > 5000L) {
                     Logger.warn(
                        "divan stash: "
                           + page.label()
                           + " did not open, screen="
                           + (minecraft.screen == null ? "none" : minecraft.screen.getTitle().getString())
                     );
                     nextPage(self);
                  }
               }
            } else if (++openTicks >= 4) {
               step = Step.TAKE;
               nextClick = 0L;
            }
         } else if (screen == null) {
            Logger.info("divan stash: " + page.label() + " closed while taking tools");
            nextPage(self);
         } else if (now >= nextClick) {
            AbstractContainerMenu menu = screen.getMenu();
            if (menu.getCarried().isEmpty()) {
               if (depositing != null) {
                  depositTick(menu, page, now);
               } else {
                  List<String> missing = AutoDivanToolsModule.missingTools(self);
                  Slot tool = null;

                  for (Slot slot : menu.slots) {
                     if (!(slot.container instanceof Inventory) && slot.hasItem() && missing.contains(ItemTags.skyblockId(slot.getItem()))) {
                        tool = slot;
                        break;
                     }
                  }

                  if (tool == null) {
                     nextPage(self);
                  } else if (tool.index == lastClicked && ++sameClicks >= 2) {
                     Chat.warn("Nucleus: your inventory is full, so no more Scavenged tools could be taken out.");
                     Logger.warn("divan stash: quick-move did nothing twice, slot=" + tool.index + " page=" + page.label());
                     pageIndex = queue.size();
                     endFetch(self);
                  } else {
                     if (tool.index != lastClicked) {
                        sameClicks = 0;
                        taken++;
                     }

                     lastClicked = tool.index;
                     Logger.info("divan stash: taking " + ItemTags.skyblockId(tool.getItem()) + " from " + page.label() + " slot=" + tool.index);
                     InvActions.click(menu.containerId, tool.index, 0, ContainerInput.QUICK_MOVE);
                     nextClick = now + 250L;
                  }
               }
            }
         }
      } else {
         endFetch(self);
      }
   }

   private static void depositTick(AbstractContainerMenu menu, Page page, long now) {
      LocalPlayer self = Minecraft.getInstance().player;
      Slot loot = nextLoot(menu);
      if (loot == null) {
         nextPage(self);
      } else if (loot.index == lastClicked && ++sameClicks >= 2) {
         Logger.info("divan stash: " + page.label() + " is full");
         nextPage(self);
      } else {
         if (loot.index != lastClicked) {
            sameClicks = 0;
            taken++;
         }

         lastClicked = loot.index;
         Logger.info("divan stash: putting " + ItemTags.skyblockId(loot.getItem()) + " x" + loot.getItem().getCount() + " into " + page.label());
         InvActions.click(menu.containerId, loot.index, 0, ContainerInput.QUICK_MOVE);
         nextClick = now + 250L;
      }
   }

   private static boolean openViaStorage(Minecraft minecraft, LocalPlayer self, Page page, long now) {
      if (!viaStorage) {
         if (now - stepSince > 2500L && minecraft.getConnection() != null) {
            Logger.info(
               "divan stash: "
                  + page.label()
                  + " did not open from its command, going through /storage, screen="
                  + (minecraft.screen == null ? "none" : minecraft.screen.getTitle().getString())
            );
            if (self.hasContainerOpen()) {
               self.closeContainer();
            }

            viaStorage = true;
            stepSince = now;
            openTicks = 0;
            minecraft.getConnection().sendCommand("storage");
            return true;
         } else {
            return now - stepSince <= 2500L;
         }
      } else if (storageClicked || !(minecraft.screen instanceof AbstractContainerScreen<?> open && title(open).equals("Storage"))) {
         return false;
      } else if (++openTicks < 4) {
         return true;
      } else {
         AbstractContainerMenu menu = open.getMenu();
         int slot = page.storageSlot();
         if (slot < menu.slots.size() && ((Slot)menu.slots.get(slot)).hasItem()) {
            storageClicked = true;
            openTicks = 0;
            Logger.info("divan stash: opening " + page.label() + " from the Storage menu, slot=" + slot);
            InvActions.click(menu.containerId, slot, 0, ContainerInput.PICKUP);
            return true;
         } else {
            Logger.warn("divan stash: " + page.label() + " has no icon in the Storage menu, slot=" + slot);
            return false;
         }
      }
   }

   private static void nextPage(LocalPlayer self) {
      if (self.hasContainerOpen()) {
         self.closeContainer();
      }

      pageIndex++;
      if (pageIndex < queue.size() && !walkDone(self)) {
         enterOpen();
      } else {
         endFetch(self);
      }
   }

   private static void endFetch(LocalPlayer self) {
      if (self.hasContainerOpen()) {
         self.closeContainer();
      }

      step = null;
      if (depositing != null) {
         boolean all = walkDone(self);
         Logger.info("divan stash: deposit done, stacks=" + taken + " allAway=" + all);
         if (!all) {
            Chat.warn(
               toolDeposit
                  ? "Auto Divan Tools: your tool pages are full, so some tools stayed in your inventory."
                  : "Nucleus: your loot pages are full, so some loot stayed in your inventory."
            );
         }

         depositing = null;
         toolDeposit = false;
         Runnable then = afterFetch;
         afterFetch = null;
         if (then != null) {
            then.run();
         }
      } else {
         fetchEnded = System.currentTimeMillis();
         int left = AutoDivanToolsModule.missingTools(self).size();
         Logger.info("divan stash: fetch done, taken=" + taken + " stillMissing=" + left);
         if (left > 0) {
            Chat.send("Nucleus: Jade: your assigned storage is out of Scavenged tools, so Auto Divan Tools will dig up the rest in the Mines of Divan.");
         }

         Runnable then = afterFetch;
         afterFetch = null;
         if (then != null) {
            then.run();
         }
      }
   }

   public static boolean digging() {
      return afterDig != null;
   }

   public static void startDig(Runnable then) {
      install();
      AutoDivanToolsModule divan = AutoDivanToolsModule.I;
      if (divan == null) {
         Chat.error("Nucleus: Jade: Auto Divan Tools is not available, stopped.");
      } else {
         afterDig = then;
         digSince = System.currentTimeMillis();
         weEnabled = !divan.isEnabled();
         if (weEnabled) {
            divan.setEnabled(true);
         }

         Logger.info("divan stash: digging for the missing tools with auto divan tools");
      }
   }

   private static void digTick(LocalPlayer self, long now) {
      if (AutoDivanToolsModule.hasAllTools(self)) {
         Runnable then = afterDig;
         stopDig(false);
         Logger.info("divan stash: all four tools dug up, starting the jade errand");
         then.run();
      } else {
         AutoDivanToolsModule divan = AutoDivanToolsModule.I;
         if (divan != null && divan.isEnabled()) {
            if (now - digSince > 900000L) {
               stopDig(true);
               Chat.error("Nucleus: Jade: Auto Divan Tools didn't find all four tools in 15 minutes, stopped.");
            }
         } else {
            stopDig(false);
            Chat.warn("Nucleus: Jade: Auto Divan Tools was switched off before all four tools were found, stopped.");
         }
      }
   }

   private static void stopDig(boolean switchOff) {
      AutoDivanToolsModule divan = AutoDivanToolsModule.I;
      if (switchOff && weEnabled && divan != null && divan.isEnabled()) {
         divan.setEnabled(false);
      }

      afterDig = null;
      weEnabled = false;
   }

   public static boolean running() {
      return fetching() || digging();
   }

   public static void install() {
      if (!installed) {
         installed = true;
         AshFallClient.eventBus.register(LISTENER);
      }
   }

   private static void tick() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null) {
         stop();
         surveyUntil = 0L;
      } else {
         long now = System.currentTimeMillis();
         if (surveyUntil != 0L) {
            surveyTick(minecraft, self);
         }

         if (fetching()) {
            fetchTick(minecraft, self, now);
         }

         if (digging()) {
            digTick(self, now);
         }
      }
   }

   public static void stop() {
      Minecraft minecraft = Minecraft.getInstance();
      if (fetching() && minecraft.player != null && minecraft.player.hasContainerOpen()) {
         minecraft.player.closeContainer();
      }

      step = null;
      afterFetch = null;
      depositing = null;
      toolDeposit = false;
      if (digging()) {
         stopDig(true);
      }
   }

   private static boolean glassPane(ItemStack stack) {
      return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("stained_glass_pane");
   }

   private static int count(boolean[] flags) {
      int n = 0;

      for (boolean flag : flags) {
         n += flag ? 1 : 0;
      }

      return n;
   }

   private static String title(AbstractContainerScreen<?> screen) {
      String raw = screen.getTitle().getString();
      String plain = ChatFormatting.stripFormatting(raw);
      return (plain == null ? raw : plain).trim();
   }

   private static final class Hooks {
      @EventHandler
      private void onTick(ClientTickEvent event) {
         DivanStash.tick();
      }

      @EventHandler
      private void onPacket(PacketReceivedEvent event) {
         DivanStash.onPacket(event);
      }
   }
}
