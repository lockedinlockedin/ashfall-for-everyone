package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.dungeon.secretwaypoints.SecretWaypoint.Type;
import com.notmeower.client.impl.modules.dungeons.DungeonWaypointsModule;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

public final class DungeonWaypointCommand implements Command {
   private static final SuggestionProvider<FabricClientCommandSource> TYPES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (Type type : Type.values()) {
            CommandHandler.offer(builder, type.id());
         }

         return builder.buildFuture();
      }
   };

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(
         ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("dwp")
                        .then(((LiteralArgumentBuilder)ClientCommands.literal("add").executes(context -> {
                           Chat.error("Say what it is: " + RouteDispatch.prefix() + "dwp add general, secret, lever, bat, item or dig.");
                           return 1;
                        })).then(ClientCommands.argument("type", StringArgumentType.word()).suggests(TYPES).executes(context -> {
                           String name = StringArgumentType.getString(context, "type");
                           Type type = Type.byName(name);
                           if (type == null) {
                              Chat.error("\"" + name + "\" isn't a waypoint type. Use general, secret, lever, bat, item or dig.");
                           } else {
                              DungeonWaypointsModule.add(type);
                           }

                           return 1;
                        }))))
                     .then(ClientCommands.literal("remove").executes(context -> {
                        DungeonWaypointsModule.remove();
                        return 1;
                     })))
                  .then(ClientCommands.literal("restore").executes(context -> {
                     DungeonWaypointsModule.restore();
                     return 1;
                  })))
               .then(ClientCommands.literal("import").executes(context -> {
                  DungeonWaypointsModule.importText(Minecraft.getInstance().keyboardHandler.getClipboard());
                  return 1;
               })))
            .then(ClientCommands.literal("clear").executes(context -> {
               DungeonWaypointsModule.clearImported();
               return 1;
            }))
      );
   }
}
