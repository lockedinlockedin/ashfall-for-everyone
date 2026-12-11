package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.dungeons.AutoSecretsModule;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class AutoSecretCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(ClientCommands.literal("autosecret").executes(context -> {
         AutoSecretsModule module = AutoSecretsModule.I;
         if (module == null) {
            Chat.error("Auto Secrets", "the Auto Secrets module is not loaded.");
            return 1;
         } else {
            module.toggle();
            Chat.send(module.isEnabled() ? "Auto Secrets: on. Going round the rooms you can reach, most secrets first." : "Auto Secrets: off.");
            return 1;
         }
      }));
   }
}
