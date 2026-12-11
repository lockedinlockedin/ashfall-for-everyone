package com.notmeower.client.impl.dungeon.api;

import com.notmeower.client.commons.Debug;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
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
public final class SecretCount {
   public static final String DEBUG = "secrets";
   private static final Pattern FOUND = Pattern.compile("Secrets Found:\\s*(\\d+)\\s*$");
   private static int last = -1;

   private SecretCount() {
   }

   public static int found() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientPacketListener connection = minecraft == null ? null : minecraft.getConnection();
      if (connection == null) {
         return report(-1, null);
      } else {
         for (PlayerInfo info : connection.getOnlinePlayers()) {
            Component name = info.getTabListDisplayName();
            if (name != null) {
               String line = ChatFormatting.stripFormatting(name.getString());
               if (line != null) {
                  Matcher matcher = FOUND.matcher(line.trim());
                  if (matcher.find()) {
                     return report(Integer.parseInt(matcher.group(1)), line.trim());
                  }
               }
            }
         }

         return report(-1, null);
      }
   }

   private static int report(int value, String line) {
      if (value != last) {
         last = value;
         Debug.chat(
            "secrets",
            value < 0
               ? "secret count: not on the tab list — waits on secrets will pass straight through"
               : "secret count: " + value + "   (from \"" + line + "\")"
         );
      }

      Debug.state("secrets", "secrets", value < 0 ? "unreadable" : String.valueOf(value));
      return value;
   }

   public static void reset() {
      last = -1;
   }
}
