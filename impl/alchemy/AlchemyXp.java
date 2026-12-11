package com.notmeower.client.impl.alchemy;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.alchemy.plan.AlchemyData;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.ContainerContentsEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.mixin.AccessorGui;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class AlchemyXp {
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final String NUMBER = "[\\d.,]+[kKmMbB]?";
   private static final Pattern BAR_AMOUNTS = Pattern.compile("\\+[\\d.,]+ Alchemy \\(([\\d.,]+[kKmMbB]?)/([\\d.,]+[kKmMbB]?)\\)");
   private static final Pattern BAR_PERCENT = Pattern.compile("\\+[\\d.,]+ Alchemy \\(([\\d.,]+)%\\)");
   private static final Pattern MENU_AMOUNTS = Pattern.compile("([\\d.,]+[kKmMbB]?)/([\\d.,]+[kKmMbB]?)$");
   private static final Pattern BAR_GAIN = Pattern.compile("\\+[\\d.,]+ Alchemy \\([^)]*\\)");
   private static final Pattern LEVEL_UP = Pattern.compile("^\\s*SKILL LEVEL UP Alchemy\\s+\\S*?\\s*[\\u279C\\u2192]\\s*(\\S+)\\s*$");
   private static final String SKILLS_TITLE = "Your Skills";
   private static final String MAX_LINE = "Max Skill level reached!";
   private static final long RATE_MIN_MS = 60000L;
   private static final long IDLE_MS = 300000L;
   private static final long RECENT_MS = 60000L;
   private static final long RECENT_MIN_MS = 20000L;
   private static final AlchemyXp LISTENER = new AlchemyXp();
   private static final AlchemyXp.Track TRACK = new AlchemyXp.Track();
   private static Component lastOverlay;
   private static Runnable afterSkills;

   private AlchemyXp() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static long total() {
      return TRACK.total;
   }

   public static boolean brewing() {
      return TRACK.brewing(System.currentTimeMillis());
   }

   public static double perHour() {
      return TRACK.perHour(System.currentTimeMillis());
   }

   public static double recentPerHour() {
      return TRACK.recentPerHour(System.currentTimeMillis());
   }

   static int levelUpTo(String line) {
      if (line != null && line.contains("SKILL LEVEL UP")) {
         Matcher matcher = LEVEL_UP.matcher(LEGACY_CODE.matcher(line).replaceAll(""));
         if (!matcher.find()) {
            return -1;
         } else {
            int level = level(matcher.group(1));
            return level > 0 && level <= 50 ? level : -1;
         }
      } else {
         return -1;
      }
   }

   public static void afterNextSkillsRead(Runnable then) {
      afterSkills = then;
   }

   public static AlchemyXp.Reading fromActionBar(String bar, int knownLevel) {
      String text = LEGACY_CODE.matcher(bar).replaceAll("");
      Matcher amounts = BAR_AMOUNTS.matcher(text);
      if (amounts.find()) {
         return reading(number(amounts.group(1)), number(amounts.group(2)));
      } else {
         Matcher percent = BAR_PERCENT.matcher(text);
         if (percent.find() && knownLevel >= 0 && knownLevel < 50) {
            double fraction = number(percent.group(1)) / 100.0;
            long step = AlchemyData.xpFor(knownLevel + 1) - AlchemyData.xpFor(knownLevel);
            return new AlchemyXp.Reading(knownLevel, Math.round(fraction * step));
         } else {
            return null;
         }
      }
   }

   public static AlchemyXp.Reading fromSkillsItem(String name, List<String> lore) {
      String[] words = LEGACY_CODE.matcher(name).replaceAll("").strip().split(" ");
      if (words.length >= 1 && words[0].equals("Alchemy")) {
         int level = words.length > 1 ? level(words[words.length - 1]) : 0;
         if (level < 0) {
            return null;
         } else {
            String previous = "";

            for (String raw : lore) {
               String line = LEGACY_CODE.matcher(raw).replaceAll("").strip();
               if (previous.equals("Max Skill level reached!")) {
                  return new AlchemyXp.Reading(50, 0L);
               }

               Matcher amounts = MENU_AMOUNTS.matcher(line);
               if (amounts.find()) {
                  AlchemyXp.Reading reading = reading(number(amounts.group(1)), number(amounts.group(2)));
                  return reading == null ? null : new AlchemyXp.Reading(level, reading.progress());
               }

               previous = line;
            }

            return level == 50 ? new AlchemyXp.Reading(level, 0L) : null;
         }
      } else {
         return null;
      }
   }

   private static AlchemyXp.Reading reading(double current, double needed) {
      if (current < 0.0 || needed < 0.0) {
         return null;
      } else if (needed == 0.0) {
         return new AlchemyXp.Reading(50, 0L);
      } else {
         int level = AlchemyData.levelNeeding(Math.round(needed));
         if (level < 0) {
            level = nearestLevel(needed);
         }

         return level < 0 ? null : new AlchemyXp.Reading(level, Math.round(current));
      }
   }

   private static int nearestLevel(double needed) {
      int best = -1;
      double bestError = 0.02;

      for (int level = 0; level < 50; level++) {
         double step = AlchemyData.xpFor(level + 1) - AlchemyData.xpFor(level);
         double error = Math.abs(step - needed) / step;
         if (error <= bestError) {
            best = level;
            bestError = error;
         }
      }

      return best;
   }

   static double number(String text) {
      String clean = text.replace(",", "").strip();
      if (clean.isEmpty()) {
         return -1.0;
      } else {
         double scale = switch (Character.toLowerCase(clean.charAt(clean.length() - 1))) {
            case 'b' -> 1.0E9;
            case 'k' -> 1000.0;
            case 'm' -> 1000000.0;
            default -> 1.0;
         };
         if (scale != 1.0) {
            clean = clean.substring(0, clean.length() - 1);
         }

         try {
            return Double.parseDouble(clean) * scale;
         } catch (NumberFormatException var5) {
            return -1.0;
         }
      }
   }

   static int level(String word) {
      if (word.isEmpty()) {
         return -1;
      } else if (word.chars().allMatch(Character::isDigit)) {
         return Integer.parseInt(word);
      } else {
         int value = 0;
         int previous = 0;

         for (int i = word.length() - 1; i >= 0; i--) {
            int digit = switch (word.charAt(i)) {
               case 'I' -> 1;
               case 'L' -> 50;
               case 'V' -> 5;
               case 'X' -> 10;
               default -> -1;
            };
            if (digit < 0) {
               return -1;
            }

            value += digit < previous ? -digit : digit;
            previous = Math.max(previous, digit);
         }

         return value;
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.gui instanceof AccessorGui gui && gui.ashfall$getOverlayMessageTime() > 0) {
         Component overlay = gui.ashfall$getOverlayMessage();
         if (overlay != null && overlay != lastOverlay) {
            lastOverlay = overlay;
            TRACK.bar(overlay.getString(), System.currentTimeMillis());
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         int level = levelUpTo(event.getMessage());
         if (level > 0) {
            TRACK.levelUp(level, System.currentTimeMillis());
         }
      }
   }

   @EventHandler
   private void onContents(ContainerContentsEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.screen instanceof AbstractContainerScreen<?> screen && screen.getTitle().getString().equals("Your Skills")) {
         AbstractContainerMenu menu = event.menu();
         int own = Math.max(0, menu.slots.size() - 36);

         for (int i = 0; i < own; i++) {
            ItemStack stack = ((Slot)menu.slots.get(i)).getItem();
            if (!stack.isEmpty()) {
               AlchemyXp.Reading reading = fromSkillsItem(stack.getHoverName().getString(), loreOf(stack));
               if (reading != null) {
                  TRACK.menu(reading);
                  Runnable then = afterSkills;
                  afterSkills = null;
                  if (then != null) {
                     then.run();
                  }

                  return;
               }
            }
         }
      }
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      lastOverlay = null;
      afterSkills = null;
   }

   private static List<String> loreOf(ItemStack stack) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      List<String> lines = new ArrayList();
      if (lore == null) {
         return lines;
      } else {
         for (Component line : lore.lines()) {
            lines.add(line.getString());
         }

         return lines;
      }
   }

   public record Reading(int level, long progress) {
      public long total() {
         return AlchemyData.xpFor(this.level) + this.progress;
      }
   }

   static final class Track {
      private static final int KEPT = 64;
      private static final long LATE_BAR_MS = 3000L;
      long total = -1L;
      private long gainedAt;
      private long levelUpAt = -4611686018427387904L;
      private long windowStartTotal = -1L;
      private long windowStartAt;
      private String lastGain;
      private final long[] at = new long[64];
      private final long[] totals = new long[64];
      private int kept;
      private int newest = -1;

      void bar(String text, long now) {
         String plain = AlchemyXp.LEGACY_CODE.matcher(text).replaceAll("");
         Matcher gain = AlchemyXp.BAR_GAIN.matcher(plain);
         if (gain.find()) {
            if (!gain.group().equals(this.lastGain)) {
               this.lastGain = gain.group();
               int known = this.total >= 0L ? AlchemyData.levelOf(this.total) : -1;
               AlchemyXp.Reading reading = AlchemyXp.fromActionBar(plain, known);
               if (reading != null) {
                  long next = reading.total();
                  if (this.total >= 0L && AlchemyXp.BAR_PERCENT.matcher(plain).find() && known < 50) {
                     long step = AlchemyData.xpFor(known + 1) - AlchemyData.xpFor(known);
                     if (next < this.total && this.total - next > step / 2L) {
                        AlchemyXp.Reading wrapped = AlchemyXp.fromActionBar(plain, known + 1);
                        if (wrapped != null) {
                           next = wrapped.total();
                        }
                     } else if (now - this.levelUpAt < 3000L && next - this.total > step / 2L) {
                        return;
                     }
                  }

                  if (this.total < 0L || next >= this.total) {
                     this.gained(next, now);
                  }
               }
            }
         }
      }

      void levelUp(int level, long now) {
         this.levelUpAt = now;
         long floor = AlchemyData.xpFor(level);
         if (this.total < 0L || AlchemyData.levelOf(this.total) != level) {
            if (this.total >= 0L && AlchemyData.levelOf(this.total) > level) {
               this.total = floor;
               this.windowStartTotal = -1L;
            } else {
               this.gained(floor, now);
            }
         }
      }

      void menu(AlchemyXp.Reading reading) {
         long next = reading.total();
         int level = AlchemyData.levelOf(next);
         long step = AlchemyData.xpFor(level + 1) - AlchemyData.xpFor(level);
         boolean agrees = this.total >= 0L && Math.abs(next - this.total) <= Math.max(1L, step / 20L);
         this.total = next;
         if (!agrees) {
            this.windowStartTotal = -1L;
            this.kept = 0;
         }
      }

      private void gained(long next, long now) {
         if (this.windowStartTotal < 0L || now - this.gainedAt > 300000L) {
            this.windowStartTotal = next;
            this.windowStartAt = now;
            this.kept = 0;
         }

         this.total = next;
         this.gainedAt = now;
         this.newest = (this.newest + 1) % 64;
         this.at[this.newest] = now;
         this.totals[this.newest] = next;
         this.kept = Math.min(64, this.kept + 1);
      }

      boolean brewing(long now) {
         return this.total >= 0L && this.gainedAt > 0L && now - this.gainedAt < 300000L;
      }

      double perHour(long now) {
         if (this.brewing(now) && this.windowStartTotal >= 0L) {
            long elapsed = this.gainedAt - this.windowStartAt;
            return elapsed < 60000L ? 0.0 : (this.total - this.windowStartTotal) * 3600000.0 / elapsed;
         } else {
            return 0.0;
         }
      }

      double recentPerHour(long now) {
         if (this.brewing(now) && this.windowStartTotal >= 0L && this.kept != 0) {
            int from = this.newest;

            for (int i = 0; i < this.kept; i++) {
               int index = Math.floorMod(this.newest - i, 64);
               from = index;
               if (now - this.at[index] >= 60000L) {
                  break;
               }
            }

            long span = now - this.at[from];
            return span < 20000L ? 0.0 : (this.total - this.totals[from]) * 3600000.0 / span;
         } else {
            return 0.0;
         }
      }
   }
}
