package com.notmeower.client.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.render.TrailModule;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class TrailCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("trail").executes(context -> usage()))
            .then(
               ((LiteralArgumentBuilder)ClientCommands.literal("speed").executes(context -> speed()))
                  .then(
                     ClientCommands.argument("speed", IntegerArgumentType.integer(1, 700))
                        .executes(context -> speed(IntegerArgumentType.getInteger(context, "speed")))
                  )
            )
      );
   }

   private static int usage() {
      Chat.send("trail speed <1-700>: the Speed stat the movement preview runs at. e.g. trail speed 400");
      return 1;
   }

   private static int speed() {
      TrailModule trail = TrailModule.I;
      Chat.send("trail: the movement preview runs at a Speed of " + trail.simSpeedStat() + own(trail));
      return 1;
   }

   private static int speed(int speed) {
      TrailModule trail = TrailModule.I;
      trail.setSimSpeedStat(speed);
      Chat.send("trail: the movement preview runs at a Speed of " + trail.simSpeedStat() + own(trail));
      return 1;
   }

   private static String own(TrailModule trail) {
      return trail.simSpeedIsOwn() ? ". Here in the practice rooms it uses your own speed." : ".";
   }
}
