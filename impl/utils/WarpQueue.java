package com.notmeower.client.impl.utils;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Unload;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

public final class WarpQueue {
   private static final long WINDOW_MS = 3500L;
   private static long lastWarpAt;
   private static String lastCommand = "";
   private static String held;
   private static long releaseAt;
   private static boolean releasing;
   private static final WarpQueue LISTENER = new WarpQueue();

   private WarpQueue() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      tick();
   }

   @EventHandler
   private void onDisconnect(WorldEvent$Unload event) {
      if (Minecraft.getInstance().getConnection() == null) {
         clear();
      }
   }

   public static String rewrite(String command) {
      String trimmed = command.strip();
      return trimmed.equalsIgnoreCase("dn") ? "warp dungeon_hub" : command;
   }

   public static boolean hold(String command) {
      if (!releasing && isWarp(command)) {
         long now = System.currentTimeMillis();
         if (now - lastWarpAt < 3500L && !same(command, lastCommand)) {
            held = command;
            releaseAt = lastWarpAt + 3500L;
            Chat.send("Warping in " + String.format(Locale.ROOT, "%.1f", (releaseAt - now) / 1000.0) + "s.");
            return true;
         } else {
            record(command, now);
            return false;
         }
      } else {
         return false;
      }
   }

   public static void tick() {
      if (held != null) {
         if (Minecraft.getInstance().getConnection() == null) {
            held = null;
         } else if (System.currentTimeMillis() >= releaseAt) {
            String command = held;
            held = null;
            record(command, System.currentTimeMillis());
            send(command);
         }
      }
   }

   public static void send(String command) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection != null) {
         releasing = true;

         try {
            connection.sendCommand(command);
         } finally {
            releasing = false;
         }
      }
   }

   private static void record(String command, long at) {
      lastWarpAt = at;
      lastCommand = command.strip().toLowerCase(Locale.ROOT);
   }

   private static boolean same(String command, String previous) {
      return !previous.isEmpty() && command.strip().toLowerCase(Locale.ROOT).equals(previous);
   }

   public static void clear() {
      held = null;
      lastWarpAt = 0L;
      lastCommand = "";
   }

   private static boolean isWarp(String command) {
      String lower = command.strip().toLowerCase(Locale.ROOT);
      return lower.equals("hub") || lower.equals("warp") || lower.startsWith("warp ");
   }
}
