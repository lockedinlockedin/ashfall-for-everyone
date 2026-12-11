package com.notmeower.client.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.utils.Clip;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class ClipCommand implements Command {
   private static final double LIMIT = 256.0;

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("vclip").executes(context -> usage("vclip")))
            .then(ClientCommands.argument("blocks", DoubleArgumentType.doubleArg(-256.0, 256.0)).executes(context -> {
               double blocks = DoubleArgumentType.getDouble(context, "blocks");
               return report("vclip", blocks, Clip.vertical(blocks));
            }))
      );
      root.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("hclip").executes(context -> usage("hclip")))
            .then(ClientCommands.argument("blocks", DoubleArgumentType.doubleArg(-256.0, 256.0)).executes(context -> {
               double blocks = DoubleArgumentType.getDouble(context, "blocks");
               return report("hclip", blocks, Clip.horizontal(blocks));
            }))
      );
   }

   private static int usage(String name) {
      Chat.send(name + " <blocks>: any number, negative goes the other way. e.g. " + name + " 3.5");
      return 1;
   }

   private static int report(String name, double blocks, boolean moved) {
      if (!moved) {
         Chat.send(name + ": join a world first");
         return 0;
      } else {
         Chat.send(String.format(Locale.ROOT, "%s: asked for %.2f blocks", name, blocks));
         return 1;
      }
   }
}
