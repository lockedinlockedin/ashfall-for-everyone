package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.hollows.Hollows$Crystal;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class CrystalCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      for (Hollows$Crystal crystal : Hollows$Crystal.values()) {
         root.then(ClientCommands.literal(crystal.name().toLowerCase(Locale.ROOT)).executes(context -> go(crystal)));
      }

      root.then(((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("nucleus").executes(context -> {
         String refused = AutoNucleusModule.travelToNucleus();
         if (refused != null) {
            Chat.send("Nucleus: " + refused);
            return 0;
         } else {
            return 1;
         }
      })).then(ClientCommands.literal("stop").executes(context -> {
         Chat.send("Nucleus: " + AutoNucleusModule.halt());
         return 1;
      }))).then(ClientCommands.literal("clear").executes(context -> {
         Chat.send("Nucleus: " + AutoNucleusModule.clearRoutes());
         return 1;
      })));
   }

   private static int go(Hollows$Crystal crystal) {
      String refused = AutoNucleusModule.travelTo(crystal);
      if (refused != null) {
         Chat.send("Nucleus: " + AutoNucleusModule.nameOf(crystal) + ": " + refused);
         return 0;
      } else {
         return 1;
      }
   }
}
