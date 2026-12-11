package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.utility.WebPlayerModule;
import com.notmeower.client.impl.utils.WebPlayer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class WebCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(((LiteralArgumentBuilder)ClientCommands.literal("web").executes(context -> {
         Chat.send("Usage: ,web <address>, for example ,web youtube.com/shorts");
         return 0;
      })).then(ClientCommands.argument("address", StringArgumentType.greedyString()).executes(context -> {
         String url = WebPlayer.normalise(StringArgumentType.getString(context, "address"));
         WebPlayerModule module = WebPlayerModule.I;
         if (module != null && !url.isEmpty()) {
            module.go(url);
            Chat.send("Web Player: opening " + url);
            return 1;
         } else {
            return 0;
         }
      })));
   }
}
