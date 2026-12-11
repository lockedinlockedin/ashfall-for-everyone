package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.utils.Stalk;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;

public final class StalkCommand implements Command {
   private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
   private static final SuggestionProvider<FabricClientCommandSource> HERE = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         Minecraft minecraft = Minecraft.getInstance();
         String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
         Set<String> names = new TreeSet(String.CASE_INSENSITIVE_ORDER);
         if (minecraft.getConnection() != null) {
            for (PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
               String name = info.getProfile() == null ? null : info.getProfile().name();
               if (name != null && StalkCommand.USERNAME.matcher(name).matches()) {
                  names.add(name);
               }
            }
         }

         if (minecraft.level != null) {
            for (AbstractClientPlayer player : minecraft.level.players()) {
               String name = player.getGameProfile().name();
               if (name != null && StalkCommand.USERNAME.matcher(name).matches()) {
                  names.add(name);
               }
            }
         }

         if (minecraft.player != null) {
            names.remove(minecraft.player.getGameProfile().name());
         }

         for (String name : names) {
            if (name.toLowerCase(Locale.ROOT).startsWith(typed)) {
               builder.suggest(name);
            }
         }

         return builder.buildFuture();
      }
   };

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("stalk").executes(context -> status()))
            .then(
               ClientCommands.argument("ign", StringArgumentType.word())
                  .suggests(HERE)
                  .executes(context -> stalk(StringArgumentType.getString(context, "ign")))
            )
      );
   }

   private static int stalk(String name) {
      String now = Stalk.toggle(name);
      if (now == null) {
         Chat.send("no longer following " + name + ".");
         return 1;
      } else {
         Chat.send("following " + now + ", .stalk " + now + " again to stop.");
         return 1;
      }
   }

   private static int status() {
      String now = Stalk.target();
      Chat.send(now == null ? "not following anyone, use .stalk <ign>" : "following " + now + ".");
      return 1;
   }
}
