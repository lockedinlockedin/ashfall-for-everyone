package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.dungeons.AutoCroesusModule;
import com.notmeower.client.impl.modules.dungeons.CroesusLootLog;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class AutoCroesusCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> ac = ClientCommands.literal("ac");
      ac.executes(context -> {
         Chat.send("Auto Croesus: ,ac go to start, ,ac reset, ,ac copylog, ,ac loot [floor:F7] [limit:100] [score:300]");
         return 1;
      });
      ac.then(ClientCommands.literal("go").executes(context -> {
         if (module() != null) {
            module().go();
         }

         return 1;
      }));
      ac.then(ClientCommands.literal("reset").executes(context -> {
         if (module() != null) {
            module().forceReset();
         }

         return 1;
      }));
      ac.then(ClientCommands.literal("copylog").executes(context -> {
         if (module() != null) {
            module().copyLog();
         }

         return 1;
      }));
      ac.then(((LiteralArgumentBuilder)ClientCommands.literal("loot").executes(context -> {
         CroesusLootLog.printSummary("");
         return 1;
      })).then(ClientCommands.argument("filters", StringArgumentType.greedyString()).executes(context -> {
         CroesusLootLog.printSummary(StringArgumentType.getString(context, "filters"));
         return 1;
      })));
      root.then(ac);
   }

   private static AutoCroesusModule module() {
      AutoCroesusModule module = AutoCroesusModule.I;
      if (module == null) {
         Chat.error("Auto Croesus", "the Auto Croesus module is not loaded.");
      }

      return module;
   }
}
