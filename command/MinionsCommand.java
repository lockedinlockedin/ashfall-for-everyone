package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.impl.modules.macros.MinionMakerModule;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

public final class MinionsCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(((LiteralArgumentBuilder)ClientCommands.literal("minions").executes(context -> {
         MinionMakerModule.openPlanner();
         return 1;
      })).then(ClientCommands.literal("stop").executes(context -> {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.schedule(() -> {
            if (MinionMakerModule.I != null) {
               MinionMakerModule.I.stop();
            }
         });
         return 1;
      })));
   }
}
