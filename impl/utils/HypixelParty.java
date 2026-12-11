package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.modules.misc.PrivacyModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;

public final class HypixelParty {
   private static final HypixelParty LISTENER = new HypixelParty();
   private static final String RANKED = "(?:\\[[^]]*?] ?)?(\\w{1,16})";
   private static final Pattern YOU_JOINED = Pattern.compile("^You have joined (?:\\[[^]]*?] ?)?(\\w{1,16})'s? party!$");
   private static final Pattern JOINED = Pattern.compile("^(?:\\[[^]]*?] ?)?(\\w{1,16}) joined the party\\.$");
   private static final Pattern PARTYING_WITH = Pattern.compile("^You'll be partying with: (.+)$");
   private static final Pattern ROSTER = Pattern.compile("^Party (?:Leader|Moderators|Members): (.+)$");
   private static final Pattern FINDER_DUNGEON = Pattern.compile("^Party Finder > (\\w{1,16}) joined the dungeon group!.*$");
   private static final Pattern FINDER_GROUP = Pattern.compile("^Party Finder > (?:\\[[^]]*?] ?)?(\\w{1,16}) joined the group!.*$");
   private static final Pattern NAME = Pattern.compile("^(?:\\[[^]]*?] ?)?(\\w{1,16})$");
   private static final List<Pattern> LEFT = List.of(
      Pattern.compile("^(?:\\[[^]]*?] ?)?(\\w{1,16}) has left the party\\.$"),
      Pattern.compile("^(?:\\[[^]]*?] ?)?(\\w{1,16}) has been removed from the party\\.$"),
      Pattern.compile("^Kicked (?:\\[[^]]*?] ?)?(\\w{1,16}) because they were offline\\.$"),
      Pattern.compile("^(?:\\[[^]]*?] ?)?(\\w{1,16}) was removed from your party because they disconnected\\.$")
   );
   private static final List<Pattern> GONE = List.of(
      Pattern.compile("^(?:\\[[^]]*?] ?)?(\\w{1,16}) has disbanded the party!$"),
      Pattern.compile("^You have been kicked from the party by .+$"),
      Pattern.compile("^The party was disbanded because .+$"),
      Pattern.compile("^You left the party\\.$"),
      Pattern.compile("^You are not currently in a party\\.$"),
      Pattern.compile("^You are not in a party.*$")
   );
   private static volatile Map<String, String> members = Map.of();
   private static final Pattern SIDEBAR_ROW = Pattern.compile("^\\[[A-Z]] (\\w{1,16})(?:\\s|$)");
   private static ClientPacketListener connection;
   private static int ticksConnected;
   private static boolean listed;
   private static long hideReplyUntil;
   private static String sidebarRead;
   private static List<String> sidebarNames = List.of();

   private HypixelParty() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static List<String> members() {
      List<String> sidebar = fromSidebar();
      if (sidebar.isEmpty()) {
         return List.copyOf(members.values());
      } else {
         Map<String, String> all = new LinkedHashMap(members);

         for (String name : sidebar) {
            all.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
         }

         return List.copyOf(all.values());
      }
   }

   public static void reset() {
      members = Map.of();
   }

   private static List<String> fromSidebar() {
      String plain = ScoreboardUtils.plainSidebar();
      if (plain == sidebarRead) {
         return sidebarNames;
      } else {
         List<String> names = new ArrayList(5);
         if (plain != null) {
            for (String line : plain.split("\n")) {
               Matcher matcher = SIDEBAR_ROW.matcher(line.trim());
               if (matcher.find() && !isSelf(matcher.group(1))) {
                  names.add(matcher.group(1));
               }
            }
         }

         sidebarRead = plain;
         sidebarNames = List.copyOf(names);
         return sidebarNames;
      }
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      ClientPacketListener now = Minecraft.getInstance().getConnection();
      if (now != connection) {
         connection = now;
         ticksConnected = 0;
         listed = false;
         reset();
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientPacketListener now = minecraft.getConnection();
      if (!listed && now != null && now == connection && minecraft.player != null) {
         if (++ticksConnected >= 60 && PrivacyModule.wantsParty() && onHypixel(minecraft)) {
            listed = true;
            hideReplyUntil = System.currentTimeMillis() + 5000L;
            now.sendCommand("party list");
         }
      }
   }

   private static boolean onHypixel(Minecraft minecraft) {
      ServerData server = minecraft.getCurrentServer();
      if (server != null && server.ip != null) {
         String host = server.ip.toLowerCase(Locale.ROOT);
         int port = host.lastIndexOf(58);
         if (port > 0) {
            host = host.substring(0, port);
         }

         return host.equals("hypixel.net") || host.endsWith(".hypixel.net");
      } else {
         return false;
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String text = ChatFormatting.stripFormatting(event.getMessage());
         if (text != null && text.indexOf("arty") >= 0) {
            Map<String, String> next = new LinkedHashMap(members);
            boolean changed = false;

            for (String raw : text.split("\n")) {
               changed |= read(raw.trim(), next);
            }

            if (changed) {
               members = Map.copyOf(next);
            }

            if (hideReplyUntil != 0L && isListReply(text)) {
               boolean ours = System.currentTimeMillis() <= hideReplyUntil;
               hideReplyUntil = 0L;
               if (ours) {
                  event.cancel();
               }
            }
         }
      }
   }

   private static boolean isListReply(String text) {
      return text.contains("Party Members (") || text.contains("You are not currently in a party.") || text.contains("You are not in a party");
   }

   private static boolean read(String line, Map<String, String> next) {
      if (line.isEmpty()) {
         return false;
      } else {
         for (Pattern gone : GONE) {
            if (gone.matcher(line).matches()) {
               next.clear();
               return true;
            }
         }

         if (line.startsWith("Party Members (")) {
            next.clear();
            return true;
         } else {
            for (Pattern left : LEFT) {
               Matcher matcher = left.matcher(line);
               if (matcher.matches()) {
                  return next.remove(matcher.group(1).toLowerCase(Locale.ROOT)) != null;
               }
            }

            Matcher matcher;
            if ((matcher = YOU_JOINED.matcher(line)).matches()
               || (matcher = JOINED.matcher(line)).matches()
               || (matcher = FINDER_DUNGEON.matcher(line)).matches()
               || (matcher = FINDER_GROUP.matcher(line)).matches()) {
               return add(matcher.group(1), next);
            } else if ((matcher = PARTYING_WITH.matcher(line)).matches()) {
               return addAll(matcher.group(1).split(","), next);
            } else {
               return (matcher = ROSTER.matcher(line)).matches() ? addAll(matcher.group(1).split("●"), next) : false;
            }
         }
      }
   }

   private static boolean addAll(String[] names, Map<String, String> next) {
      boolean changed = false;

      for (String part : names) {
         Matcher matcher = NAME.matcher(part.trim());
         if (matcher.matches()) {
            changed |= add(matcher.group(1), next);
         }
      }

      return changed;
   }

   private static boolean add(String name, Map<String, String> next) {
      return isSelf(name) ? false : !name.equals(next.put(name.toLowerCase(Locale.ROOT), name));
   }

   private static boolean isSelf(String name) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft == null) {
         return false;
      } else {
         return name.equalsIgnoreCase(minecraft.getUser().getName())
            ? true
            : minecraft.player != null && name.equalsIgnoreCase(minecraft.player.getScoreboardName());
      }
   }
}
