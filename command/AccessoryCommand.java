package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.gui.AccessoryScreen;
import com.notmeower.client.impl.modules.macros.AccessoryBuyerModule;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

public final class AccessoryCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(((LiteralArgumentBuilder)ClientCommands.literal("acc").executes(context -> {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.schedule(() -> minecraft.setScreen(new AccessoryScreen(null)));
         return 1;
      })).then(ClientCommands.literal("stop").executes(context -> {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.schedule(() -> {
            if (AccessoryBuyerModule.I != null) {
               AccessoryBuyerModule.I.stop();
            }
         });
         return 1;
      })));
   }
}
