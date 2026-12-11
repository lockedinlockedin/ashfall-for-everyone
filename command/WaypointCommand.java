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
import com.notmeower.client.impl.dungeon.waypoints.WaypointStore;
import com.notmeower.client.impl.dungeon.waypoints.WaypointType;
import com.notmeower.client.impl.modules.dungeons.DungeonBreakerAuraModule;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class WaypointCommand implements Command {
   private static final SuggestionProvider<FabricClientCommandSource> TYPES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (WaypointType type : WaypointType.values()) {
            CommandHandler.offer(builder, type.name());
         }

         return builder.buildFuture();
      }
   };
   private static final SuggestionProvider<FabricClientCommandSource> PROFILES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (String name : WaypointStore.listBossProfiles()) {
            CommandHandler.offer(builder, name);
         }

         return builder.buildFuture();
      }
   };

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> waypoints = ClientCommands.literal("waypoints");
      waypoints.executes(context -> {
         help();
         return 1;
      });
      waypoints.then(((LiteralArgumentBuilder)ClientCommands.literal("edit").executes(context -> {
         DungeonBreakerAuraModule module = module();
         if (module == null) {
            return 1;
         } else {
            module.setEditing(null);
            Chat.send("Waypoints: editing off.");
            return 1;
         }
      })).then(ClientCommands.argument("type", StringArgumentType.word()).suggests(TYPES).executes(context -> {
         DungeonBreakerAuraModule module = module();
         if (module == null) {
            return 1;
         } else {
            String name = StringArgumentType.getString(context, "type");
            WaypointType type = WaypointType.byName(name);
            if (type == null) {
               module.setEditing(null);
               Chat.send("Waypoints: no type called \"" + name + "\", editing off.");
               return 1;
            } else {
               module.setEditing(type);
               Chat.send("Waypoints: editing on, placing " + type.name() + ". Sneak + right-click to mark, sneak + break to unmark.");
               return 1;
            }
         }
      })));
      waypoints.then(ClientCommands.literal("reload").executes(context -> {
         DungeonBreakerAuraModule module = module();
         if (module == null) {
            return 1;
         } else {
            module.load();
            Chat.send("Waypoints: reloaded.");
            return 1;
         }
      }));
      waypoints.then(((LiteralArgumentBuilder)ClientCommands.literal("profile").executes(context -> {
         List<String> profiles = WaypointStore.listBossProfiles();
         if (profiles.isEmpty()) {
            Chat.send("Waypoints: no boss profiles yet.");
         } else {
            Chat.send("Waypoints: boss profiles are " + String.join(", ", profiles));
            Chat.send("Waypoints: using " + WaypointStore.currentBossProfile());
         }

         return 1;
      })).then(ClientCommands.literal("load").then(ClientCommands.argument("name", StringArgumentType.string()).suggests(PROFILES).executes(context -> {
         DungeonBreakerAuraModule module = module();
         if (module == null) {
            return 1;
         } else {
            module.loadBossProfile(StringArgumentType.getString(context, "name"));
            return 1;
         }
      }))));
      waypoints.then(ClientCommands.literal("save").executes(context -> {
         DungeonBreakerAuraModule module = module();
         if (module == null) {
            return 1;
         } else {
            WaypointStore.saveBossProfile(module.bossWaypoints());
            Chat.send("Waypoints: saved profile \"" + WaypointStore.currentBossProfile() + "\".");
            return 1;
         }
      }));
      root.then(waypoints);
   }

   private static DungeonBreakerAuraModule module() {
      DungeonBreakerAuraModule module = DungeonBreakerAuraModule.I;
      if (module == null) {
         Chat.send("Waypoints: the Dungeon Breaker Aura module is not loaded.");
         return null;
      } else {
         module.refresh();
         return module;
      }
   }

   private static void help() {
      Chat.send("waypoints edit <type>: mark blocks (sneak + right click places, sneak + break removes)");
      Chat.send("waypoints edit: stop editing");
      Chat.send("waypoints profile: lists the boss profiles");
      Chat.send("waypoints profile load <name>: switches the boss profile");
      Chat.send("db profile: the same profiles, with create, delete and how many waypoints each has");
      Chat.send("waypoints save: saves the boss profile now");
      Chat.send("waypoints reload: reloads both files from disk");
   }
}
