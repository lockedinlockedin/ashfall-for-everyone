package com.notmeower.client.impl.dungeon.api;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.WorldEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.world.level.GameType;

public final class DungeonTeam {
   public static final String DEBUG = "team";
   private static final Pattern ENTRY = Pattern.compile("^\\[\\d+]\\s+(?:\\[[^]]+]\\s+)*([A-Za-z0-9_]{1,16})\\s+.*?\\((\\w+)");
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private static final String DEAD = "DEAD";
   private static final DungeonTeam LISTENER = new DungeonTeam();
   private static volatile List<DungeonTeam.Member> members = List.of();
   private static final Comparator<PlayerInfo> TAB_ORDER = new Comparator<PlayerInfo>() {
      public int compare(PlayerInfo a, PlayerInfo b) {
         int order = Integer.compare(-a.getTabListOrder(), -b.getTabListOrder());
         if (order != 0) {
            return order;
         } else {
            int spectator = Integer.compare(a.getGameMode() == GameType.SPECTATOR ? 1 : 0, b.getGameMode() == GameType.SPECTATOR ? 1 : 0);
            if (spectator != 0) {
               return spectator;
            } else {
               String teamA = a.getTeam() == null ? "" : a.getTeam().getName();
               String teamB = b.getTeam() == null ? "" : b.getTeam().getName();
               int team = teamA.compareTo(teamB);
               return team != 0 ? team : a.getProfile().name().compareToIgnoreCase(b.getProfile().name());
            }
         }
      }
   };

   private DungeonTeam() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static List<DungeonTeam.Member> members() {
      return members;
   }

   public static DungeonTeam.Member byName(String name) {
      if (name == null) {
         return null;
      } else {
         for (DungeonTeam.Member member : members) {
            if (member.name().equalsIgnoreCase(name)) {
               return member;
            }
         }

         return null;
      }
   }

   public static DungeonTeam.DungeonClass classOf(String name) {
      DungeonTeam.Member member = byName(name);
      return member == null ? null : member.clazz();
   }

   public static void force(List<DungeonTeam.Member> roster) {
      members = List.copyOf(roster);
   }

   public static void reset() {
      members = List.of();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      reset();
      Minecraft.getInstance().schedule(DungeonTeam::scan);
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPlayerInfoUpdatePacket) {
         Minecraft.getInstance().schedule(DungeonTeam::scan);
      }
   }

   private static void scan() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientPacketListener connection = minecraft == null ? null : minecraft.getConnection();
      if (connection != null) {
         List<DungeonTeam.Member> found = new ArrayList(5);
         List<PlayerInfo> drawn = new ArrayList(connection.getListedOnlinePlayers());
         drawn.sort(TAB_ORDER);

         for (PlayerInfo info : drawn) {
            Component display = info.getTabListDisplayName();
            if (display != null) {
               DungeonTeam.Member member = parse(ChatFormatting.stripFormatting(display.getString()), found.size() + 1);
               if (member != null) {
                  found.add(member);
               }
            }
         }

         if (!found.equals(members)) {
            members = List.copyOf(found);
            Debug.chat("team", "party: " + describe());
         }
      }
   }

   public static DungeonTeam.Member parse(String rawLine, int slot) {
      if (rawLine == null) {
         return null;
      } else {
         String line = LEGACY_CODE.matcher(rawLine).replaceAll("").trim();
         Matcher matcher = ENTRY.matcher(line);
         if (!matcher.find()) {
            return null;
         } else {
            String name = matcher.group(1);
            if (name.equalsIgnoreCase("EMPTY")) {
               return null;
            } else {
               String word = matcher.group(2);
               boolean dead = word.toUpperCase(Locale.ROOT).startsWith("DEAD");
               DungeonTeam.DungeonClass clazz = dead ? classOf(name) : DungeonTeam.DungeonClass.byName(word);
               return new DungeonTeam.Member(slot, name, clazz, dead);
            }
         }
      }
   }

   public static String describe() {
      if (members.isEmpty()) {
         return "empty";
      } else {
         StringBuilder out = new StringBuilder();

         for (DungeonTeam.Member member : members) {
            if (!out.isEmpty()) {
               out.append(", ");
            }

            out.append(member.name()).append('=').append(member.clazz() == null ? "?" : member.clazz().letter());
            if (member.dead()) {
               out.append("(dead)");
            }
         }

         return out.toString();
      }
   }

   public static enum DungeonClass {
      ARCHER('A'),
      MAGE('M'),
      BERSERK('B'),
      HEALER('H'),
      TANK('T');

      private final char letter;

      private DungeonClass(char letter) {
         this.letter = letter;
      }

      public char letter() {
         return this.letter;
      }

      public static DungeonTeam.DungeonClass byName(String word) {
         if (word != null && !word.isEmpty()) {
            char first = Character.toUpperCase(word.charAt(0));

            for (DungeonTeam.DungeonClass clazz : values()) {
               if (clazz.letter == first) {
                  return clazz;
               }
            }

            return null;
         } else {
            return null;
         }
      }

      public static DungeonTeam.DungeonClass byLetter(char letter) {
         return byName(String.valueOf(letter));
      }
   }

   public record Member(int slot, String name, DungeonTeam.DungeonClass clazz, boolean dead) {
   }
}
