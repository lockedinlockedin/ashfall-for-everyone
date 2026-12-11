package com.notmeower.client.impl.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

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
public final class ChatBlacklist {
   private static final Path FILE = ConfigPaths.render("chat-blacklist.json");
   private static final List<String> DEFAULTS = List.of(
      "Creeper Veil Activated!",
      "Creeper Veil De-activated!",
      "A Wither Key was picked up!",
      "$SKYTILS-DUNGEON-SCORE-MIMIC$",
      "*Mimic Killed!",
      "*Skytils-SC*",
      "Warping you to your SkyBlock island...",
      "You earned * Event EXP from playing SkyBlock!",
      "Warping...",
      "Watchdog has banned * players in the last 7 days.",
      "RARE REWARD!*",
      "Error initializing players: undefined",
      "You are playing on profile: *",
      "Profile ID:*",
      "Goldor's TNT Trap hit you for * true damage.",
      "A Blood Key was picked up",
      "This Terminal doesn't seem to be responsive at the moment.",
      "Whow! Slow down there!",
      "⚠ Storm is enraged! ⚠",
      "Giga Lightning*",
      "Necron's Nuclear Frenzy hit you for * damage.",
      "Woah slow down, you're doing that too fast!",
      "Command Failed: This command is on cooldown! Try again in about a second!",
      "Someone has already activated this lever!",
      "Goldor's Greatsword hit you for * damage.",
      "A mystical force in this room prevents you from using that ability!",
      "The Frozen Adventurer used Ice Spray on you!",
      "It isn't your turn!",
      "That chest is locked!",
      "Autopet equipped your*",
      "Don't move diagonally! Bad!",
      "Oops! You stepped on the wrong block!",
      "Used Ragnarok!",
      "Your Auto Recombobulator recombobulated",
      "You cannot use abilities in this room!",
      "A shiver runs down your spine...",
      "The BLOOD DOOR has been opened!",
      "*Granted you*",
      "Blacklisted modifications are a bannable offense!",
      "[WATCHDOG ANNOUNCEMENT]",
      "Staff have banned an additional *",
      "Your Ultimate is currently on cooldown for * more seconds.",
      "ESSENCE! * found * Essence!",
      "This lever has already been used.",
      "You hear the sound of something opening...",
      "This chest has already been searched!",
      "A Blessing of * was picked up!",
      "*Also granted you*",
      "The Lost Adventurer used Dragon's Breath on you!",
      "A Blessing of *",
      "You sold * x* for *",
      "You don't have enough space in your inventory to pick up this item!*",
      "Inventory full? Don't forget to check out your Storage inside the SkyBlock Menu!",
      "Your Berserk ULTIMATE Ragnarok is now available!",
      "Granted you*",
      "This item's ability is temporarily disabled!",
      "Throwing Axe is now available!",
      "Used Throwing Axe!",
      "You are not allowed to use Potion Effects*",
      "[STATUE] *",
      "[NPC] (Hugo)",
      "PUZZLE SOLVED!*",
      "DUNGEON BUFF! *",
      "A Crypt Wither Skull exploded, hitting you for * damage.",
      "* opened a WITHER door!",
      "[SKULL] *",
      "You summoned your*",
      "[BOMB] Creeper:*",
      "[Sacks] * item*",
      "The * Trap hit you for * damage!",
      "Healer Milestone*",
      "Archer Milestone*",
      "Mage Milestone*",
      "Tank Milestone*",
      "Berserk Milestone*",
      "*has obtained*",
      "RARE DROP!*",
      "There are blocks in the way!",
      "Error initializing players: undefined Hidden",
      "Your * stats are doubled because you are the only player using this class!",
      "Moved * Ender Pearl from your Sacks to your inventory.",
      "Skytils*Something isn't right! *",
      "You have * unclaimed *",
      "Click here to view them!",
      "* joined the lobby! *",
      "Welcome to Hypixel SkyBlock!",
      "Latest update: SkyBlock *",
      "BONUS! Temporarily earn 5% more skill experience!",
      "* is now ready!",
      "Sending to server *",
      "Queuing... *",
      "* Milestone *:*",
      "Your CLASS stats are doubled because you are the only player using this class!",
      "RIGHT CLICK on * to open it. *",
      "* Mort: *",
      "Your * hit * for * damage.",
      "You do not have enough mana to do this!",
      "*Kill Combo*",
      "Thunderstorm is ready to use! Press DROP to activate it!",
      "* healed you for * health!",
      "You earned * GEXP *",
      "* unlocked * Essence!",
      "* unlocked * Essence x*!",
      "This menu is disabled here!",
      "This item is on cooldown*",
      "This ability is on cooldown*",
      "You do not have the key for this door!",
      "The Stormy * struck you for * damage!",
      "Please wait a few seconds between refreshing!",
      "You cannot move the silverfish in that direction!",
      "You cannot hit the silverfish while it's moving!",
      "Your Kill Combo has expired! You reached a * Kill Combo!",
      "Your active Potion Effects have been paused and stored. They will be restored when you leave Dungeons! You are not allowed to use existing Potion Effects while in Dungeons.",
      "* has obtained Blood Key!",
      "The Flamethrower hit you for * damage!",
      "* found a Wither Essence! Everyone gains an extra essence!",
      "Ragnarok is ready to use! Press DROP to activate it!",
      "This creature is immune to this kind of magic!",
      "FISHING FESTIVAL The festival is now underway! Break out your fishing rods and watch out for sharks!",
      "[BOSS] *"
   );
   private static final List<String> entries = new ArrayList();
   private static boolean loaded;
   private static boolean writable = true;
   private static Pattern compiled;

   private ChatBlacklist() {
   }

   public static List<String> entries() {
      load();
      return List.copyOf(entries);
   }

   public static boolean hides(Component message) {
      load();
      Pattern pattern = compiled;
      return pattern != null && pattern.matcher(plain(message)).matches();
   }

   public static String plain(Component message) {
      String text = ChatFormatting.stripFormatting(message.getString());
      return text == null ? "" : text.trim();
   }

   public static boolean add(String entry) {
      load();
      String wanted = entry == null ? "" : entry.trim();
      if (!wanted.isEmpty() && !entries.contains(wanted)) {
         entries.add(wanted);
         changed();
         return true;
      } else {
         return false;
      }
   }

   public static void set(int index, String entry) {
      load();
      String wanted = entry == null ? "" : entry.trim();
      if (index >= 0 && index < entries.size() && !wanted.isEmpty()) {
         entries.set(index, wanted);
         changed();
      }
   }

   public static void remove(int index) {
      load();
      if (index >= 0 && index < entries.size()) {
         entries.remove(index);
         changed();
      }
   }

   public static int addDefaults() {
      load();
      int added = 0;

      for (String entry : DEFAULTS) {
         if (!entries.contains(entry)) {
            entries.add(entry);
            added++;
         }
      }

      if (added > 0) {
         changed();
      }

      return added;
   }

   private static void changed() {
      compile();
      save();
   }

   private static void compile() {
      if (entries.isEmpty()) {
         compiled = null;
      } else {
         StringBuilder regex = new StringBuilder();

         for (String entry : entries) {
            if (!regex.isEmpty()) {
               regex.append('|');
            }

            regex.append("(?:");
            String[] parts = entry.split("\\*", -1);

            for (int i = 0; i < parts.length; i++) {
               if (i > 0) {
                  regex.append(".*");
               }

               if (!parts[i].isEmpty()) {
                  regex.append(Pattern.quote(parts[i]));
               }
            }

            regex.append(')');
         }

         compiled = Pattern.compile(regex.toString(), 32);
      }
   }

   private static void load() {
      if (!loaded) {
         loaded = true;
         if (Files.isRegularFile(FILE, new LinkOption[0])) {
            try {
               JsonElement root = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8));
               if (root.isJsonArray()) {
                  for (JsonElement element : root.getAsJsonArray()) {
                     if (element.isJsonPrimitive()) {
                        String entry = element.getAsString().trim();
                        if (!entry.isEmpty() && !entries.contains(entry)) {
                           entries.add(entry);
                        }
                     }
                  }
               }
            } catch (RuntimeException | IOException var4) {
               Logger.error("chat blacklist unreadable, starting empty error=" + var4.getMessage());
               writable = SafeFiles.keepAside(FILE);
            }
         }

         compile();
      }
   }

   private static void save() {
      if (!writable) {
         Logger.warn("chat blacklist not saved, the unreadable file could not be kept aside");
      } else {
         JsonArray array = new JsonArray();

         for (String entry : entries) {
            array.add(entry);
         }

         try {
            SafeFiles.write(FILE, array.toString());
         } catch (IOException var3) {
            Logger.error("chat blacklist not saved error=" + var3.getMessage());
         }
      }
   }
}
