package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.dungeon.bloodblink.BloodBlink;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class BloodBlinkCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("bb").executes(context -> {
         String refused = BloodBlink.start();
         say(refused == null ? (BloodBlink.runStarted() ? "on it, going now." : "on it.") : refused + ".");
         return refused == null ? 1 : 0;
      })).then(ClientCommands.literal("stop").executes(context -> {
         String refused = BloodBlink.stop();
         if (refused != null) {
            say(refused + ".");
         }

         return 1;
      }))).then(ClientCommands.literal("status").executes(context -> {
         say(BloodBlink.status() + ".");
         return 1;
      })));
   }

   private static void say(String message) {
      Chat.send("Blood Blink: " + message);
   }
}
