package com.notmeower.client.impl.modules.render;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.utils.ConfigPaths;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.PingTracker;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.Game;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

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
public class RunStatsModule extends HudElementModule {
   private static final Pattern GROUPED = Pattern.compile("\\d{1,3}(?:,\\d{3})+");
   private static final String DEFEAT = " was defeated by ";
   private static final Gson GSON = new Gson();
   private static final Map<String, int[]> STATS = new ConcurrentHashMap();
   private static volatile boolean loaded;
   private static volatile boolean listening;
   private static volatile int runKills;
   private static volatile int runDeaths;
   private BooleanSetting header = this.register(new BooleanSetting("Header", true).describe("Shows the panel's title."));
   private BooleanSetting background = this.register(new BooleanSetting("Background", true).describe("Draws a plate behind the numbers."));
   private BooleanSetting showTime = this.register(new BooleanSetting("Run Time", true).describe("Shows how long this run has taken."));
   private BooleanSetting showCrowns = this.register(new BooleanSetting("Crowns", true).describe("Shows the crowns you have picked up."));
   private BooleanSetting showFps = this.register(new BooleanSetting("FPS", true).describe("Shows your frame rate."));
   private BooleanSetting showPing = this.register(new BooleanSetting("Ping", true).describe("Shows your ping to the server."));
   private BooleanSetting showKills = this.register(new BooleanSetting("Kills / Deaths", true).describe("Shows your kills and deaths this session."));
   private BooleanSetting showCoords = this.register(new BooleanSetting("Coords", false).describe("Shows where you are standing."));
   private long startMs = System.currentTimeMillis();
   private long crownBaseline = -1L;
   private int lastLevelId;
   public static RunStatsModule I;

   public RunStatsModule() {
      super("Run Stats", "Time, crowns, FPS, ping and K/D this session", Category.RAVENGUARD, -1, 4, 90);
      I = this;
      if (!listening) {
         listening = true;
         ClientReceiveMessageEvents.GAME.register((Game)(message, overlay) -> {
            if (I != null && I.isEnabled()) {
               onChat(message.getString());
            }
         });
      }
   }

   public static void onChat(String raw) {
      int index = raw.toLowerCase(Locale.ROOT).indexOf(" was defeated by ");
      if (index >= 0) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null) {
            ensureLoaded();
            String victim = raw.substring(0, index).toLowerCase(Locale.ROOT);
            String killer = raw.substring(index + " was defeated by ".length()).toLowerCase(Locale.ROOT);
            List<String> me = selfNames(minecraft);
            if (!me.isEmpty()) {
               int[] entry = entry(minecraft.player.getStringUUID());
               if (containsAny(killer, me)) {
                  entry[0]++;
                  runKills++;
                  save();
               } else if (containsAny(victim, me)) {
                  entry[1]++;
                  runDeaths++;
                  save();
               }
            }
         }
      }
   }

   private static List<String> selfNames(Minecraft minecraft) {
      List<String> names = new ArrayList();
      addName(names, minecraft.player.getName().getString());
      addName(names, minecraft.player.getScoreboardName());
      if (minecraft.getConnection() != null) {
         PlayerInfo info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
         if (info != null && info.getProfile() != null) {
            addName(names, info.getProfile().name());
         }
      }

      return names;
   }

   private static void addName(List<String> names, String name) {
      if (name != null) {
         String cleaned = name.trim().toLowerCase(Locale.ROOT);
         if (cleaned.length() >= 3 && !names.contains(cleaned)) {
            names.add(cleaned);
         }
      }
   }

   private static boolean containsAny(String haystack, List<String> needles) {
      for (String needle : needles) {
         if (haystack.contains(needle)) {
            return true;
         }
      }

      return false;
   }

   private static int[] entry(String uuid) {
      ensureLoaded();
      return (int[])STATS.computeIfAbsent(uuid, key -> new int[2]);
   }

   private static Path file() {
      return ConfigPaths.render("RunStats").resolve("stats.json");
   }

   private static void ensureLoaded() {
      if (!loaded) {
         loaded = true;

         try {
            Path path = file();
            if (!Files.exists(path, new LinkOption[0])) {
               return;
            }

            JsonObject root = (JsonObject)GSON.fromJson(Files.readString(path), JsonObject.class);
            if (root == null) {
               return;
            }

            for (Map$Entry<String, JsonElement> entry : root.entrySet()) {
               JsonObject value = entry.getValue().getAsJsonObject();
               STATS.put(entry.getKey(), new int[]{value.get("kills").getAsInt(), value.get("deaths").getAsInt()});
            }
         } catch (IOException | RuntimeException var5) {
            STATS.clear();
         }
      }
   }

   private static void save() {
      try {
         JsonObject root = new JsonObject();

         for (Map$Entry<String, int[]> entry : STATS.entrySet()) {
            JsonObject value = new JsonObject();
            value.addProperty("kills", entry.getValue()[0]);
            value.addProperty("deaths", entry.getValue()[1]);
            root.add(entry.getKey(), value);
         }

         Path path = file();
         Files.createDirectories(path.getParent());
         Files.writeString(path, GSON.toJson(root));
      } catch (IOException | RuntimeException var4) {
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      Minecraft minecraft = Minecraft.getInstance();
      this.maybeReset(minecraft);
      List<String[]> rows = new ArrayList();
      if (this.showTime.get()) {
         rows.add(new String[]{"Time", formatTime(System.currentTimeMillis() - this.startMs)});
      }

      if (this.showCrowns.get()) {
         long crowns = crowns();
         if (crowns >= 0L) {
            if (this.crownBaseline < 0L) {
               this.crownBaseline = crowns;
            }

            long gained = crowns - this.crownBaseline;
            rows.add(new String[]{"Crowns", format(crowns) + (gained > 0L ? "  +" + format(gained) : "")});
         }
      }

      if (this.showKills.get() && minecraft.player != null) {
         if (!LocationUtils.inTown() && minecraft.level != null) {
            rows.add(new String[]{"K/D (run)", runKills + " / " + runDeaths});
         } else {
            int[] entry = entry(minecraft.player.getStringUUID());
            rows.add(new String[]{"K/D (life)", entry[0] + " / " + entry[1]});
         }
      }

      if (this.showFps.get()) {
         rows.add(new String[]{"FPS", Integer.toString(minecraft.getFps())});
      }

      if (this.showPing.get()) {
         int latency = PingTracker.currentMs();
         rows.add(new String[]{"Ping", latency < 0 ? "--" : latency + "ms"});
      }

      if (this.showCoords.get() && minecraft.player != null) {
         rows.add(new String[]{"XYZ", (int)minecraft.player.getX() + " " + (int)minecraft.player.getY() + " " + (int)minecraft.player.getZ()});
      }

      float textSize = 9.0F;
      float rowHeight = 13.0F;
      float pad = 8.0F;
      float headerHeight = this.header.get() ? 19.0F : 6.0F;
      float labelWidth = 0.0F;
      float valueWidth = 0.0F;

      for (String[] row : rows) {
         labelWidth = Math.max(labelWidth, SkijaRenderer.textWidth(row[0], textSize));
         valueWidth = Math.max(valueWidth, SkijaRenderer.textWidth(row[1], textSize));
      }

      float boxW = pad + labelWidth + 16.0F + valueWidth + pad;
      if (this.header.get()) {
         boxW = Math.max(boxW, SkijaRenderer.textWidth("Run Stats", 10.0F) + pad * 2.0F);
      }

      float boxH = headerHeight + rows.size() * rowHeight + 6.0F;
      outSize[0] = boxW;
      outSize[1] = boxH;
      if (this.background.get()) {
         SkijaRenderer.dropShadow(0.0F, 0.0F, boxW, boxH, 5.0F, 0.0F, 5.0F);
         SkijaRenderer.rect(0.0F, 0.0F, boxW, boxH, -804254446, 5.0F);
      }

      if (this.header.get()) {
         SkijaRenderer.text("Run Stats", pad, 5.0F, 10.0F, Theme.PURPLE_LIGHT);
         SkijaRenderer.rect(pad, headerHeight - 4.0F, boxW - pad * 2.0F, 1.0F, 1090519039);
      }

      float y = headerHeight + 2.0F;

      for (String[] row : rows) {
         SkijaRenderer.text(row[0], pad, y, textSize, Theme.MUTED);
         SkijaRenderer.text(row[1], boxW - pad - SkijaRenderer.textWidth(row[1], textSize), y, textSize, Theme.TEXT);
         y += rowHeight;
      }
   }

   private void maybeReset(Minecraft minecraft) {
      int id = minecraft.level == null ? 0 : System.identityHashCode(minecraft.level);
      if (id != this.lastLevelId) {
         this.lastLevelId = id;
         this.startMs = System.currentTimeMillis();
         this.crownBaseline = -1L;
         runKills = 0;
         runDeaths = 0;
      }
   }

   private static long crowns() {
      Matcher matcher = GROUPED.matcher(ScoreboardUtils.sidebarText());
      long best = -1L;

      while (matcher.find()) {
         try {
            best = Math.max(best, Long.parseLong(matcher.group().replace(",", "")));
         } catch (NumberFormatException var4) {
         }
      }

      return best;
   }

   private static String formatTime(long milliseconds) {
      long total = milliseconds / 1000L;
      long hours = total / 3600L;
      long minutes = total % 3600L / 60L;
      long seconds = total % 60L;
      return hours > 0L ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds) : String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
   }

   private static String format(long value) {
      return String.format(Locale.ROOT, "%,d", value);
   }
}
