package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.gui.AlchemyPlanScreen;
import com.notmeower.client.impl.modules.macros.AlchemyModule;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

public final class AlchemyCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("alch").executes(context -> {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.schedule(() -> minecraft.setScreen(new AlchemyPlanScreen(null)));
         return 1;
      })).then(ClientCommands.literal("start").executes(context -> {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.schedule(() -> {
            if (AlchemyModule.I != null) {
               AlchemyModule.I.startFromSettings();
            }
         });
         return 1;
      }))).then(ClientCommands.literal("stop").executes(context -> {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.schedule(() -> {
            if (AlchemyModule.I != null) {
               AlchemyModule.I.stopBrewing();
            }
         });
         return 1;
      })));
   }
}
