package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.misc.AntiBotModule;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

public final class ListCommand implements Command {
   private static final int UUID_GREY = 10133670;
   private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(ClientCommands.literal("pl").executes(context -> list()));
   }

   private static int list() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientPacketListener connection = minecraft.getConnection();
      if (connection == null) {
         Chat.send("not connected to anything");
         return 0;
      } else {
         Map<UUID, String> found = new LinkedHashMap();

         for (PlayerInfo info : connection.getOnlinePlayers()) {
            if (info.getProfile() != null && info.getProfile().id() != null && real(info.getProfile().name())) {
               found.put(info.getProfile().id(), info.getProfile().name());
            }
         }

         if (minecraft.level != null) {
            for (AbstractClientPlayer player : minecraft.level.players()) {
               if (real(player.getGameProfile().name()) && !AntiBotModule.isBot(player)) {
                  found.putIfAbsent(player.getGameProfile().id(), player.getGameProfile().name());
               }
            }
         }

         if (minecraft.player != null && real(minecraft.player.getGameProfile().name())) {
            found.putIfAbsent(minecraft.player.getGameProfile().id(), minecraft.player.getGameProfile().name());
         }

         if (found.isEmpty()) {
            Chat.send("nobody here");
            return 1;
         } else {
            Chat.send(found.size() + " in this lobby");
            found.entrySet()
               .stream()
               .sorted(
                  (a, b) -> String.CASE_INSENSITIVE_ORDER
                     .compare(a.getValue() == null ? "" : (String)a.getValue(), b.getValue() == null ? "" : (String)b.getValue())
               )
               .forEach(entry -> {
                  String name = entry.getValue() == null ? "?" : (String)entry.getValue();
                  Chat.plain(Component.literal("- ").append(Component.literal(name + ":").withStyle(ChatFormatting.WHITE)));
                  Chat.plain(grey(((UUID)entry.getKey()).toString()));
               });
            return 1;
         }
      }
   }

   private static boolean real(String name) {
      return name != null && USERNAME.matcher(name).matches();
   }

   private static MutableComponent grey(String text) {
      return Component.literal("  " + text).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(10133670)));
   }
}
