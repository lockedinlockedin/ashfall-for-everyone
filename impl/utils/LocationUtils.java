package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Entry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class LocationUtils {
   private static final String[] TOWN = new String[]{"ravenport", "raven's nest", "raven’s nest", "armorer", "blacksmith"};
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   public static final String DEBUG = "island";
   private static final String AREA = "Area:";
   private static final String DUNGEON = "Dungeon:";
   private static final Pattern FLOOR = Pattern.compile("The Catacombs \\((\\w+)\\)");
   private static final Pattern PROFILE = Pattern.compile("(?i)^(?:you are playing on profile|your profile was changed to): (.+?)(?: \\(co-op\\))?$");
   public static final Pattern ISLAND_VISITOR = Pattern.compile("^\\[SkyBlock] (?:\\[[^\\]]+] )?(\\w{1,16}) is visiting Your Island!$");
   private static final LocationUtils LISTENER = new LocationUtils();
   private static volatile Island currentArea = Island.UNKNOWN;
   private static volatile String areaName = "";
   private static volatile String profileName = "";
   private static LocalPlayer ravengardPlayer;
   private static int ravengardTick;
   private static boolean ravengardCached;
   private static String floorSidebar;
   private static String floorCached;

   private LocationUtils() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static boolean inTown() {
      String text = ScoreboardUtils.sidebarText().toLowerCase(Locale.ROOT);

      for (String town : TOWN) {
         if (text.contains(town)) {
            return true;
         }
      }

      return false;
   }

   public static boolean inRavengard() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return false;
      } else {
         if (player != ravengardPlayer || player.tickCount != ravengardTick) {
            ravengardPlayer = player;
            ravengardTick = player.tickCount;
            ravengardCached = carriesRavengardItem(player) || sidebarNamesRavengard();
         }

         return ravengardCached;
      }
   }

   private static boolean carriesRavengardItem(LocalPlayer player) {
      Inventory inventory = player.getInventory();

      for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
         ItemStack stack = inventory.getItem(slot);
         if (!stack.isEmpty()) {
            Identifier model = (Identifier)stack.get(DataComponents.ITEM_MODEL);
            if (model != null && model.getNamespace().equals("hypixel_ravengard")) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean sidebarNamesRavengard() {
      String text = ScoreboardUtils.sidebarText().toLowerCase(Locale.ROOT);
      return text.contains("ravenport") || text.contains("raven's nest") || text.contains("raven’s nest");
   }

   public static boolean inSkyblock() {
      return ScoreboardUtils.contains("skyblock");
   }

   public static Island currentArea() {
      return currentArea;
   }

   public static String areaName() {
      return areaName;
   }

   public static String profileName() {
      return profileName;
   }

   public static boolean isCurrentArea(Island... areas) {
      Island area = currentArea;
      if (area == Island.SINGLE_PLAYER) {
         return true;
      } else {
         for (Island candidate : areas) {
            if (area == candidate) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean isCurrentArea(Island candidate) {
      Island area = currentArea;
      return area == Island.SINGLE_PLAYER || area == candidate;
   }

   public static String dungeonFloor() {
      String sidebar = ScoreboardUtils.sidebarText();
      if (sidebar != floorSidebar) {
         floorCached = floorIn(sidebar);
         floorSidebar = sidebar;
      }

      return floorCached;
   }

   public static String floorIn(String sidebar) {
      if (sidebar == null) {
         return null;
      } else {
         Matcher matcher = FLOOR.matcher(LEGACY_CODE.matcher(sidebar).replaceAll(""));
         return matcher.find() ? matcher.group(1) : null;
      }
   }

   public static int dungeonFloorNumber() {
      String floor = dungeonFloor();
      if (floor == null) {
         return -1;
      } else if (floor.equals("E")) {
         return 0;
      } else {
         char last = floor.charAt(floor.length() - 1);
         return Character.isDigit(last) ? last - 48 : -1;
      }
   }

   public static boolean isFloor(int number) {
      return dungeonFloorNumber() == number;
   }

   public static boolean isMasterMode() {
      String floor = dungeonFloor();
      return floor != null && floor.startsWith("M");
   }

   public static boolean inDungeonBoss() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null && isCurrentArea(Island.DUNGEON)) {
         double x = player.getX();
         double z = player.getZ();

         return switch (dungeonFloorNumber()) {
            case 1 -> x > -71.0 && z > -39.0;
            case 2, 3, 4 -> x > -39.0 && z > -39.0;
            case 5, 6 -> x > -39.0 && z > -7.0;
            case 7 -> x > -7.0 && z > -7.0;
            default -> false;
         };
      } else {
         return false;
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         Matcher matcher = PROFILE.matcher(LEGACY_CODE.matcher(event.getMessage()).replaceAll("").trim());
         if (matcher.matches()) {
            profileName = matcher.group(1).trim();
            Debug.state("island", "profile", profileName);
         }
      }
   }

   @EventHandler
   private void onPacket(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundPlayerInfoUpdatePacket update) {
         for (Entry entry : update.entries()) {
            Component displayName = entry.displayName();
            String named = displayName == null ? null : areaOf(displayName.getString());
            if (named != null) {
               enter(named);
            }
         }
      }
   }

   static String areaOf(String tabLine) {
      String line = LEGACY_CODE.matcher(tabLine).replaceAll("").trim();
      if (line.startsWith("Area:")) {
         return line.substring("Area:".length()).trim();
      } else {
         return line.startsWith("Dungeon:") ? line.substring("Dungeon:".length()).trim() : null;
      }
   }

   @EventHandler
   private void onWorldLoad(WorldEvent$Load event) {
      if (Minecraft.getInstance().isSingleplayer()) {
         currentArea = Island.SINGLE_PLAYER;
         areaName = Island.SINGLE_PLAYER.displayName();
      }
   }

   @EventHandler
   private void onWorldUnload(WorldEvent$Unload event) {
      currentArea = Island.UNKNOWN;
      areaName = "";
   }

   public static void forceArea(Island island) {
      areaName = island.displayName();
      currentArea = island;
   }

   private static void enter(String named) {
      if (!named.equals(areaName)) {
         Island island = Island.byDisplayName(named);
         areaName = named;
         currentArea = island;
         Debug.state("island", "area", named + " -> " + island.name());
      }
   }
}
