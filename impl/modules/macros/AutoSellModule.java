package com.notmeower.client.impl.modules.macros;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.utils.InvActions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public class AutoSellModule extends Module {
   public static final String DEBUG = "autosell";
   private static final long COOLDOWN_MS = 500L;
   private static final int MS_PER_TICK = 50;
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final Pattern DUNGEON_TYPE = Pattern.compile(
      "\\b(?:COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|SUPREME|ULTIMATE|ADMIN)\\b.*\\bDUNGEON\\b"
   );
   private static final String SELL_MARK = "click to sell";
   static final Set<String> PROTECTED = Set.of(
      "spirit mask",
      "aspect of the void",
      "etherwarp conduit",
      "aspect of the end",
      "infinileap",
      "spirit leap",
      "spirit sceptre",
      "spirit bow",
      "spirit boots",
      "bonzo's staff",
      "jerry-chine gun",
      "livid dagger",
      "shadow fury",
      "giant's sword",
      "necron's blade",
      "hyperion",
      "valkyrie",
      "scylla",
      "astraea",
      "juju shortbow",
      "terminator",
      "wither cloak sword",
      "ice spray wand"
   );
   static final Set<String> ALWAYS_SELL = Set.of(
      "enchanted rotten flesh", "enchanted bone", "healing viii splash potion", "young dragon fragment", "holy dragon fragment", "unstable dragon fragment"
   );
   public static AutoSellModule I;
   private final BooleanSetting dungeonItems = this.register(
      new BooleanSetting("Dungeon items", true)
         .describe("Sells items whose type says Dungeon, like a Rare Dungeon Sword. Turn it off to sell only what is on the sell list.")
   );
   private final StringSetting sellList = this.register(
      new StringSetting("Sell list", "").describe("Other items it is allowed to sell, by name, comma separated. Easier to edit with the autosell command.")
   );
   private final StringSetting protectList = this.register(
      new StringSetting("Protect list", "").describe("Items it must never sell, comma separated, on top of the built-in protections.")
   );
   private final NumberSetting delay = this.register(
      new NumberSetting("Delay", 100.0, 100.0, 200.0, 50.0, "ms").describe("How long to wait between one sale and the next.")
   );
   private int tickCounter;
   private final Map<Integer, Long> clickCooldowns = new HashMap();

   public AutoSellModule() {
      super("Auto Sell", "Sells useless dungeon items when you open the sell menu", Category.MACROS, -1);
      this.dungeonItems.alias("Dungeon only");
      I = this;
   }

   @Override
   protected void onEnable() {
      this.tickCounter = 0;
      this.clickCooldowns.clear();
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.screen != null) {
         AbstractContainerMenu menu = self.containerMenu;
         if (menu != null) {
            int divisor = Math.max(1, (int)this.delay.get() / 50);
            if (++this.tickCounter % divisor == 0) {
               boolean dungeon = this.dungeonItems.get();
               List<String> sellWords = split(this.sellList.get());
               List<String> extraProtect = split(this.protectList.get());
               long now = System.currentTimeMillis();

               for (Slot slot : menu.slots) {
                  ItemStack stack = slot.getItem();
                  if (!stack.isEmpty()) {
                     Long clicked = (Long)this.clickCooldowns.get(slot.index);
                     if ((clicked == null || now - clicked >= 500L)
                        && shouldSell(strip(stack.getHoverName().getString()), loreLines(stack), dungeon, sellWords, extraProtect)) {
                        this.clickCooldowns.put(slot.index, now);
                        InvActions.click(menu.containerId, slot.index, 0, ContainerInput.PICKUP);
                        Debug.chat("autosell", "sold slot " + slot.index + " — " + strip(stack.getHoverName().getString()));
                        return;
                     }
                  }
               }
            }
         }
      }
   }

   static boolean shouldSell(String name, List<String> lore, boolean dungeonItems, List<String> sellWords, List<String> extraProtect) {
      if (!isSellable(lore)) {
         return false;
      } else {
         return isProtected(name, extraProtect)
            ? false
            : dungeonItems && isDungeon(lore) || matchesAny(name, sellWords) || ALWAYS_SELL.contains(strip(name).trim().toLowerCase(Locale.ROOT));
      }
   }

   static boolean isSellable(List<String> lore) {
      for (String line : lore) {
         if (strip(line).toLowerCase(Locale.ROOT).contains("click to sell")) {
            return true;
         }
      }

      return false;
   }

   static boolean isDungeon(List<String> lore) {
      for (String line : lore) {
         if (DUNGEON_TYPE.matcher(strip(line).toUpperCase(Locale.ROOT)).find()) {
            return true;
         }
      }

      return false;
   }

   static boolean isProtected(String name, List<String> extraProtect) {
      String lower = strip(name).toLowerCase(Locale.ROOT);

      for (String protectedName : PROTECTED) {
         if (lower.contains(protectedName)) {
            return true;
         }
      }

      for (String word : extraProtect) {
         if (lower.contains(word)) {
            return true;
         }
      }

      return false;
   }

   private static boolean matchesAny(String name, List<String> words) {
      String lower = strip(name).toLowerCase(Locale.ROOT);

      for (String word : words) {
         if (lower.contains(word)) {
            return true;
         }
      }

      return false;
   }

   private static List<String> loreLines(ItemStack stack) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore == null) {
         return List.of();
      } else {
         List<String> out = new ArrayList();

         for (Component line : lore.lines()) {
            out.add(strip(line.getString()));
         }

         return out;
      }
   }

   public List<String> sellList() {
      return split(this.sellList.get());
   }

   public boolean addToSellList(String entry) {
      List<String> current = new ArrayList(this.sellList());
      String lower = entry.trim().toLowerCase(Locale.ROOT);
      if (!lower.isEmpty() && !current.contains(lower)) {
         current.add(lower);
         this.sellList.set(String.join(", ", current));
         return true;
      } else {
         return false;
      }
   }

   public boolean removeFromSellList(String entry) {
      List<String> current = new ArrayList(this.sellList());
      if (!current.remove(entry.trim().toLowerCase(Locale.ROOT))) {
         return false;
      } else {
         this.sellList.set(String.join(", ", current));
         return true;
      }
   }

   public void clearSellList() {
      this.sellList.set("");
   }

   public List<String> protectList() {
      return split(this.protectList.get());
   }

   public boolean addToProtectList(String entry) {
      String lower = entry.trim().toLowerCase(Locale.ROOT);
      if (!lower.isEmpty() && !isProtected(lower, this.protectList())) {
         List<String> current = new ArrayList(this.protectList());
         current.add(lower);
         this.protectList.set(String.join(", ", current));
         return true;
      } else {
         return false;
      }
   }

   public boolean removeFromProtectList(String entry) {
      List<String> current = new ArrayList(this.protectList());
      if (!current.remove(entry.trim().toLowerCase(Locale.ROOT))) {
         return false;
      } else {
         this.protectList.set(String.join(", ", current));
         return true;
      }
   }

   public void clearProtectList() {
      this.protectList.set("");
   }

   static List<String> split(String text) {
      return text != null && !text.isBlank()
         ? Arrays.stream(text.split(",")).map(entry -> entry.trim().toLowerCase(Locale.ROOT)).filter(entry -> !entry.isEmpty()).toList()
         : List.of();
   }

   public static String strip(String text) {
      return LEGACY_CODE.matcher(text).replaceAll("");
   }

   public static String cleanItemName(String stripped) {
      String name = stripped.replaceAll("\\s+[xX]\\d+$", "");
      name = name.replaceAll("[\\s\\p{So}\\p{Sk}✪❈⚝⭐]+$", "");
      return name.trim();
   }
}
