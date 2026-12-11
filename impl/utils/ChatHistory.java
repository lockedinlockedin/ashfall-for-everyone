package com.notmeower.client.impl.utils;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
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
public final class ChatHistory {
   private static final int MAX = 5000;
   private static final Map<String, List<Component>> sessions = new HashMap();
   private static List<Component> restored = List.of();
   private static String key = "";

   private ChatHistory() {
   }

   public static List<Component> restored() {
      return restored;
   }

   public static void record(Component message) {
      if (key.isEmpty()) {
         join();
      }

      if (!key.isEmpty()) {
         List<Component> log = (List<Component>)sessions.computeIfAbsent(key, ignored -> new ArrayList());
         log.add(message);
         if (log.size() > 5000) {
            log.subList(0, log.size() - 5000).clear();
         }
      }
   }

   public static void forget(Predicate<Component> test) {
      for (List<Component> log : sessions.values()) {
         log.removeIf(test);
      }

      if (!restored.isEmpty()) {
         List<Component> kept = new ArrayList(restored);
         if (kept.removeIf(test)) {
            restored = kept;
         }
      }
   }

   public static void join() {
      String next = identify();
      if (!next.isEmpty()) {
         key = next;
         List<Component> log = (List<Component>)sessions.get(key);
         if (log != null && !log.isEmpty()) {
            List<Component> snapshot = new ArrayList(log.size());

            for (int i = log.size() - 1; i >= 0; i--) {
               snapshot.add((Component)log.get(i));
            }

            restored = snapshot;
         } else {
            restored = List.of();
         }
      }
   }

   public static void leave() {
   }

   private static String identify() {
      Minecraft minecraft = Minecraft.getInstance();
      ServerData server = minecraft.getCurrentServer();
      String name = server != null ? server.ip : (minecraft.hasSingleplayerServer() ? "singleplayer" : "");
      if (name.isEmpty() && minecraft.getConnection() != null) {
         SocketAddress address = minecraft.getConnection().getConnection().getRemoteAddress();
         if (address != null) {
            name = address.toString();
         }
      }

      return name.toLowerCase();
   }
}
