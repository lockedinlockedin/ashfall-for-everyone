package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.modules.misc.PvpAutoplayModule;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;

public final class HypixelGame {
   private static final HypixelGame LISTENER = new HypixelGame();
   private static final int ASK_DELAY = 20;
   private static final int ANSWER_WAIT = 40;
   private static final int MAX_ATTEMPTS = 3;
   private static final long ASK_FLOOR = 2000L;
   private static final Pattern SERVER = field("server");
   private static final Pattern GAMETYPE = field("gametype");
   private static final Pattern MODE = field("mode");
   private static final Pattern MAP = field("map");
   private static final Pattern LOBBY = field("lobbyname");
   private static volatile HypixelGame.Where where;
   private static long answers;
   private static ClientPacketListener connection;
   private static int queued = -1;
   private static int waiting = -1;
   private static int attempts;
   private static long lastAsk;
   private static long hideUntil;

   private static Pattern field(String name) {
      return Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]*)\"");
   }

   private HypixelGame() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static HypixelGame.Where where() {
      return where;
   }

   public static void ask() {
      if (queued < 0 && waiting < 0) {
         queued = 20;
         attempts = 0;
      }
   }

   public static boolean onHypixel() {
      ServerData server = Minecraft.getInstance().getCurrentServer();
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
   private void onWorld(WorldEvent$Load event) {
      ClientPacketListener now = Minecraft.getInstance().getConnection();
      if (now != connection) {
         connection = now;
         where = null;
      }

      queued = 20;
      waiting = -1;
      attempts = 0;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      if (queued >= 0) {
         if (--queued < 0) {
            send();
         }
      } else {
         if (waiting >= 0 && ++waiting > 40) {
            waiting = -1;
            if (attempts < 3) {
               queued = 0;
            }
         }
      }
   }

   private static void send() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientPacketListener connection = minecraft.getConnection();
      if (connection != null && minecraft.player != null && PvpAutoplayModule.wantsLocation() && onHypixel()) {
         long now = System.currentTimeMillis();
         if (now - lastAsk >= 2000L) {
            lastAsk = now;
            waiting = 0;
            attempts++;
            hideUntil = now + 5000L;
            connection.sendCommand("locraw");
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && waiting >= 0) {
         String text = ChatFormatting.stripFormatting(event.getMessage());
         if (text != null) {
            text = text.trim();
            if (text.startsWith("{") && text.endsWith("}")) {
               Matcher server = SERVER.matcher(text);
               if (server.find()) {
                  where = new HypixelGame.Where(server.group(1), read(GAMETYPE, text), read(MODE, text), read(MAP, text), read(LOBBY, text), ++answers);
                  waiting = -1;
                  attempts = 0;
                  if (System.currentTimeMillis() <= hideUntil) {
                     hideUntil = 0L;
                     event.cancel();
                  }
               }
            }
         }
      }
   }

   private static String read(Pattern pattern, String text) {
      Matcher matcher = pattern.matcher(text);
      return matcher.find() ? matcher.group(1) : "";
   }

   public record Where(String server, String gametype, String mode, String map, String lobby, long answer) {
      public boolean inGame() {
         return !this.mode.isEmpty();
      }
   }
}
