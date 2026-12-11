package com.notmeower.client.commons;

import com.notmeower.client.autoroute.route.RouteLog;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.utils.ClientIdentity;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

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
public class Chat {
   private static final Component SEPARATOR = Component.literal(" >>").setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY));
   private static final Map<String, Long> ONCE = new ConcurrentHashMap();
   private static final long ONCE_NANOS = 60000000000L;

   private Chat() {
   }

   public static void send(String message) {
      RouteLog.chat(message);
      emit(prefix().append(Component.literal(" " + RouteDispatch.retarget(message)).withStyle(ChatFormatting.WHITE)));
   }

   public static void send(Component message) {
      RouteLog.chat(message.getString());
      emit(prefix().append(Component.literal(" ")).append(message));
   }

   public static void plain(Component line) {
      emit(line.copy());
   }

   public static void debug(String message) {
      if (Dev.on()) {
         RouteLog.chat(message);
         emit(prefix().append(Component.literal(" " + RouteDispatch.retarget(message)).withStyle(ChatFormatting.WHITE)));
      }
   }

   public static void error(String title, String message) {
      say(ChatFormatting.RED, message);
      Toasts.error(title, message);
   }

   public static void error(String message) {
      say(ChatFormatting.RED, message);
   }

   public static void warn(String message) {
      say(ChatFormatting.YELLOW, message);
   }

   public static void warnOnce(String message) {
      if (fresh(message)) {
         warn(message);
      }
   }

   public static void sendOnce(String message) {
      if (fresh(message)) {
         send(message);
      }
   }

   private static boolean fresh(String message) {
      long now = System.nanoTime();
      Long last = (Long)ONCE.put(message, now);
      return last == null || now - last >= 60000000000L;
   }

   public static void success(String message) {
      say(ChatFormatting.GREEN, message);
   }

   private static void say(ChatFormatting colour, String message) {
      RouteLog.chat(message);
      emit(prefix().append(Component.literal(" " + RouteDispatch.retarget(message)).withStyle(colour)));
   }

   private static void emit(MutableComponent line) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft != null && minecraft.gui != null) {
         minecraft.gui.getChat().addClientSystemMessage(line);
      }
   }

   private static MutableComponent prefix() {
      String value = ClientIdentity.name();
      MutableComponent component = Component.literal("");

      for (int i = 0; i < value.length(); i++) {
         float factor = value.length() == 1 ? 0.0F : (float)i / (value.length() - 1);
         int color = Theme.blend(Theme.PURPLE, Theme.PURPLE_LIGHT, factor);
         component.append(
            Component.literal(String.valueOf(value.charAt(i))).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(color & 16777215)).withBold(true))
         );
      }

      return component.append(SEPARATOR.copy());
   }
}
