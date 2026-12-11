package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.gui.InvMacroScreen;
import com.notmeower.client.impl.inventory.InvMacroManager;
import com.notmeower.client.impl.modules.macros.InventoryMacroModule;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

public final class InvMacroCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(((LiteralArgumentBuilder)ClientCommands.literal("invmacro").executes(context -> {
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.execute(() -> minecraft.setScreen(new InvMacroScreen(null)));
         return 1;
      })).then(ClientCommands.literal("apply").executes(context -> {
         if (!InventoryMacroModule.on()) {
            Chat.send("invmacro: turn Inventory Macro on first");
            return 0;
         } else {
            Minecraft.getInstance().execute(() -> {
               InvMacroManager.ensureActiveProfile();
               InvMacroManager.arm();
            });
            Chat.send("invmacro: ready, open your inventory to let it run");
            return 1;
         }
      })));
   }
}
