package com.notmeower.client.commons;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;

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
public final class Debug {
   private static final long CHAT_INTERVAL_MS = 250L;
   private static final Set<String> ON = ConcurrentHashMap.newKeySet();
   private static final Map<String, String> LAST = new ConcurrentHashMap();
   private static final Map<String, Long> SPOKE_AT = new ConcurrentHashMap();

   private Debug() {
   }

   public static boolean on(String tag) {
      return Dev.on() && ON.contains(tag);
   }

   public static boolean toggle(String tag) {
      if (!ON.remove(tag)) {
         ON.add(tag);
         return true;
      } else {
         LAST.keySet().removeIf(key -> key.startsWith(tag + "."));
         return false;
      }
   }

   public static Set<String> enabled() {
      return Set.copyOf(ON);
   }

   public static void log(String tag, String message) {
      if (on(tag)) {
         Logger.info(tag + ": " + message);
      }
   }

   public static void state(String tag, String key, String value) {
      if (on(tag) && !value.equals(LAST.put(tag + "." + key, value))) {
         Logger.info(tag + ": " + key + "=" + value);
         speak(tag, key + "=" + value);
      }
   }

   public static void chat(String tag, String message) {
      if (on(tag)) {
         Logger.info(tag + ": " + message);
         speak(tag, message);
      }
   }

   private static void speak(String tag, String message) {
      long now = System.currentTimeMillis();
      Long last = (Long)SPOKE_AT.get(tag);
      if (last == null || now - last >= 250L) {
         SPOKE_AT.put(tag, now);
         Minecraft.getInstance().execute(() -> Chat.debug(tag + " " + message));
      }
   }
}
