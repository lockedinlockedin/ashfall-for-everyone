package com.notmeower.client.impl.minions;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.minions.CraftedMinions.Item;
import com.notmeower.client.impl.minions.IslandMinions.Placed;
import com.notmeower.client.impl.minions.MinionData.Type;
import com.notmeower.client.impl.modules.render.ChatModule;
import com.notmeower.client.impl.utils.ItemTags;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class CraftedMinions {
   private static final Pattern TITLE = Pattern.compile("^(?:\\((\\d+)/(\\d+)\\) )?Crafted Minions$");
   private static final Pattern NAME = Pattern.compile("^(.+?) Minion$");
   private static final Pattern TIER = Pattern.compile("\\b(XII|XI|X|IX|VIII|VII|VI|V|IV|III|II|I)\\b");
   private static final Pattern NONE = Pattern.compile("haven't crafted this minion", 2);
   private static final Pattern NEW_ONE = Pattern.compile("You crafted a Tier (\\S+) (.+?) Minion! That's a new one!");
   private static final Pattern LEGACY = Pattern.compile("(?i)§[0-9A-FK-ORX]");
   private static final CraftedMinions LISTENER = new CraftedMinions();
   private static final Map<String, boolean[]> CRAFTED = new HashMap();
   private static final Set<Integer> PAGES_SEEN = new HashSet();
   private static final Map<String, Integer> CHEST = new HashMap();
   private static final Set<String> LOCKED = new HashSet();
   private static final Set<String> UNLOCKED = new HashSet();
   private static final Map<String, String> REFUSED = new HashMap();
   private static int pages;
   private static long readAt;
   private static int lastSignature;

   private CraftedMinions() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static boolean complete() {
      return pages > 0 && PAGES_SEEN.size() >= pages;
   }

   public static String progress() {
      return PAGES_SEEN.size() + "/" + Math.max(pages, 1);
   }

   public static long readAt() {
      return readAt;
   }

   public static boolean seen(int page) {
      return PAGES_SEEN.contains(page);
   }

   public static void restart() {
      PAGES_SEEN.clear();
      pages = 0;
      lastSignature = 0;
   }

   public static MinionPlanner$Owned owned(Minecraft minecraft) {
      Map<String, boolean[]> crafted = new HashMap();
      CRAFTED.forEach((type, tiers) -> crafted.put(type, (boolean[])tiers.clone()));
      Map<String, Set<Integer>> held = held(minecraft.player);

      for (Placed placed : IslandMinions.scan(minecraft.level, MinionData.get())) {
         ((Set)held.computeIfAbsent(placed.type(), k -> new HashSet())).add(placed.tier());
      }

      CHEST.keySet().forEach(id -> ((Set)held.computeIfAbsent(MinionData.typeOf(id), k -> new HashSet())).add(MinionData.tierOf(id)));
      return new MinionPlanner$Owned(crafted, held, Set.copyOf(UNLOCKED), Set.copyOf(LOCKED), Map.copyOf(REFUSED));
   }

   public static void refused(String minionId, String why) {
      REFUSED.put(minionId, why);
   }

   public static void chestSeen(Map<String, Integer> minions) {
      CHEST.clear();
      CHEST.putAll(minions);
   }

   public static Map<String, Integer> chest() {
      return Map.copyOf(CHEST);
   }

   public static void recipe(String type, boolean unlocked) {
      if (unlocked) {
         UNLOCKED.add(type);
         LOCKED.remove(type);
      } else {
         LOCKED.add(type);
         UNLOCKED.remove(type);
      }
   }

   public static Map<String, Set<Integer>> held(LocalPlayer player) {
      Map<String, Set<Integer>> held = new HashMap();
      if (player == null) {
         return held;
      } else {
         for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            String id = ItemTags.skyblockId(stack);
            String type = MinionData.typeOf(id);
            if (type != null) {
               ((Set)held.computeIfAbsent(type, k -> new HashSet())).add(MinionData.tierOf(id));
            }
         }

         return held;
      }
   }

   public static boolean isCrafted(String type, int tier) {
      boolean[] tiers = (boolean[])CRAFTED.get(type);
      return tiers != null && tier >= 0 && tier < tiers.length && tiers[tier];
   }

   public static void markCrafted(String type, int tier) {
      if (tier >= 1 && tier <= 12) {
         ((boolean[])CRAFTED.computeIfAbsent(type, k -> new boolean[13]))[tier] = true;
      }
   }

   public static int[] pageOf(String title) {
      Matcher matcher = TITLE.matcher(title == null ? "" : title.strip());
      if (!matcher.matches()) {
         return null;
      } else {
         return matcher.group(1) == null ? new int[]{1, 1} : new int[]{Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2))};
      }
   }

   public static Map<String, boolean[]> read(List<Item> items, MinionData$Table table) {
      Map<String, boolean[]> out = new HashMap();

      for (Item item : items) {
         Matcher name = NAME.matcher(LEGACY.matcher(item.name()).replaceAll("").strip());
         if (name.matches()) {
            Type type = table.typeNamed(name.group(1));
            if (type != null) {
               boolean[] tiers = new boolean[13];
               boolean said = false;

               for (String line : item.lore()) {
                  String plain = LEGACY.matcher(line).replaceAll("");
                  if (NONE.matcher(plain).find()) {
                     said = true;
                  } else {
                     int tier = tierOf(plain);
                     Boolean crafted = tier > 0 ? craftedLine(line) : null;
                     if (crafted != null) {
                        said = true;
                        tiers[tier] = crafted;
                     }
                  }
               }

               if (said) {
                  out.put(type.id(), tiers);
               }
            }
         }
      }

      return out;
   }

   static int tierOf(String plain) {
      if (!plain.contains("Tier") && !plain.contains("✔") && !plain.contains("✖")) {
         return 0;
      } else {
         Matcher matcher = TIER.matcher(plain);
         return matcher.find() ? MinionData.fromRoman(matcher.group(1)) : 0;
      }
   }

   static Boolean craftedLine(String legacy) {
      if (legacy.contains("✔")) {
         return true;
      } else if (legacy.contains("✖")) {
         return false;
      } else {
         String head = legacy.replace("§r", "").stripLeading();
         if (head.startsWith("§a")) {
            return true;
         } else {
            return head.startsWith("§c") ? false : null;
         }
      }
   }

   public static String[] newOne(String plain) {
      Matcher matcher = NEW_ONE.matcher(plain);
      return matcher.find() ? new String[]{matcher.group(2), matcher.group(1)} : null;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.screen instanceof AbstractContainerScreen<?> screen) {
         int[] page = pageOf(screen.getTitle().getString());
         if (page != null) {
            AbstractContainerMenu menu = screen.getMenu();
            int own = Math.max(0, menu.slots.size() - 36);
            int signature = 31 * menu.containerId + page[0];

            for (int i = 0; i < own; i++) {
               ItemStack stack = ((Slot)menu.slots.get(i)).getItem();
               signature = 31 * signature + (stack.isEmpty() ? 0 : stack.getHoverName().getString().hashCode());
            }

            if (signature != lastSignature) {
               lastSignature = signature;
               List<Item> items = new ArrayList();

               for (int i = 0; i < own; i++) {
                  ItemStack stack = ((Slot)menu.slots.get(i)).getItem();
                  if (!stack.isEmpty()) {
                     List<String> lore = new ArrayList();
                     ItemLore lines = (ItemLore)stack.get(DataComponents.LORE);
                     if (lines != null) {
                        for (Component line : lines.lines()) {
                           lore.add(ChatModule.legacy(line));
                        }
                     }

                     items.add(new Item(stack.getHoverName().getString(), lore));
                  }
               }

               Map<String, boolean[]> read = read(items, MinionData.get());
               if (!read.isEmpty()) {
                  CRAFTED.putAll(read);
                  PAGES_SEEN.add(page[0]);
                  pages = page[1];
                  readAt = System.currentTimeMillis();
                  Logger.info("minions: read crafted page=" + page[0] + "/" + page[1] + " types=" + read.size() + " total=" + CRAFTED.size());
                  logGaps(items, read);
               }
            }
         }
      }
   }

   private static void logGaps(List<Item> items, Map<String, boolean[]> read) {
      MinionData$Table table = MinionData.get();

      for (Item item : items) {
         Matcher name = NAME.matcher(LEGACY.matcher(item.name()).replaceAll("").strip());
         Type type = name.matches() ? table.typeNamed(name.group(1)) : null;
         boolean[] tiers = type == null ? null : (boolean[])read.get(type.id());
         if (tiers != null) {
            for (int tier = 2; tier < tiers.length; tier++) {
               if (tiers[tier] && !tiers[tier - 1]) {
                  Logger.info("minions: crafted gap type=" + type.id() + " lore=" + item.lore());
                  break;
               }
            }
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String message = event.getMessage();
         if (message != null && message.contains("new one")) {
            String[] said = newOne(LEGACY.matcher(message).replaceAll(""));
            if (said != null) {
               Type type = MinionData.get().typeNamed(said[0]);
               int tier = MinionData.fromRoman(said[1]);
               if (type != null && tier != 0) {
                  markCrafted(type.id(), tier);
                  Logger.info("minions: crafted new type=" + type.id() + " tier=" + tier);
               } else {
                  Logger.warn("minions: new-one line not understood line=" + message);
               }
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      lastSignature = 0;
   }
}
