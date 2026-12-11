package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.dungeon.waypoints.WaypointStore;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.dungeons.DungeonBreakerAuraModule;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class DungeonBreakerCommand implements Command {
   private static final String FALLBACK = "default";
   private static final SuggestionProvider<FabricClientCommandSource> PROFILES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (String name : WaypointStore.listBossProfiles()) {
            CommandHandler.offer(builder, name);
         }

         return builder.buildFuture();
      }
   };
   private static final SuggestionProvider<FabricClientCommandSource> P3_PROFILES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         AutoP3Module module = AutoP3Module.I;
         if (module != null) {
            module.load();

            for (String name : module.book().profiles()) {
               CommandHandler.offer(builder, name);
            }
         }

         return builder.buildFuture();
      }
   };

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> db = ClientCommands.literal("db");
      db.executes(context -> {
         help();
         return 1;
      });
      LiteralArgumentBuilder<FabricClientCommandSource> profile = ClientCommands.literal("profile");
      profile.executes(context -> {
         list();
         return 1;
      });
      profile.then(ClientCommands.literal("list").executes(context -> {
         list();
         return 1;
      }));
      profile.then(
         ClientCommands.literal("load")
            .then(
               ClientCommands.argument("name", StringArgumentType.string())
                  .suggests(PROFILES)
                  .executes(context -> load(StringArgumentType.getString(context, "name")))
            )
      );
      profile.then(
         ClientCommands.literal("create")
            .then(ClientCommands.argument("name", StringArgumentType.string()).executes(context -> create(StringArgumentType.getString(context, "name"))))
      );
      profile.then(
         ClientCommands.literal("delete")
            .then(
               ((RequiredArgumentBuilder)ClientCommands.argument("name", StringArgumentType.string())
                     .suggests(PROFILES)
                     .executes(context -> delete(StringArgumentType.getString(context, "name"), false)))
                  .then(ClientCommands.literal("confirm").executes(context -> delete(StringArgumentType.getString(context, "name"), true)))
            )
      );
      profile.then(ClientCommands.literal("save").executes(context -> {
         DungeonBreakerAuraModule module = module();
         if (module == null) {
            return 1;
         } else {
            WaypointStore.saveBossProfile(module.bossWaypoints());
            Chat.send("Dungeon Breaker: saved profile \"" + WaypointStore.currentBossProfile() + "\" (" + module.bossWaypoints().size() + " waypoints).");
            return 1;
         }
      }));
      db.then(profile);
      db.then(
         ClientCommands.literal("assign")
            .then(
               ClientCommands.argument("dbProfile", StringArgumentType.string())
                  .suggests(PROFILES)
                  .then(
                     ClientCommands.literal("to")
                        .then(
                           ClientCommands.argument("p3Profile", StringArgumentType.word())
                              .suggests(P3_PROFILES)
                              .executes(
                                 context -> assign(StringArgumentType.getString(context, "dbProfile"), StringArgumentType.getString(context, "p3Profile"))
                              )
                        )
                  )
            )
      );
      root.then(db);
   }

   private static int assign(String dbName, String p3Name) {
      AutoP3Module p3 = AutoP3Module.I;
      if (p3 != null) {
         p3.load();
      }

      if (p3 != null && p3.book().has(p3Name)) {
         String existing = WaypointStore.resolve(dbName);
         if (existing == null) {
            Chat.send("Dungeon Breaker: no boss profile called \"" + dbName + "\".");
            return 0;
         } else {
            p3.book().assignDungeonBreakerProfile(p3Name, existing);
            p3.save();
            Chat.send("Dungeon Breaker: \"" + existing + "\" will load with Auto P3 profile \"" + p3Name + "\".");
            return 1;
         }
      } else {
         Chat.send("Dungeon Breaker: no Auto P3 profile called \"" + p3Name + "\".");
         return 0;
      }
   }

   private static void list() {
      List<String> profiles = WaypointStore.listBossProfiles();
      String current = WaypointStore.currentBossProfile();
      if (profiles.isEmpty()) {
         Chat.send("Dungeon Breaker: no profiles yet, make one with ,db profile create <name>.");
      } else {
         StringBuilder line = new StringBuilder();

         for (String name : profiles) {
            if (!line.isEmpty()) {
               line.append(", ");
            }

            int count = WaypointStore.countIn(name);
            line.append(name.equals(current) ? "> " : "").append(name).append(" (").append(count < 0 ? "?" : count).append(')');
         }

         Chat.send("Dungeon Breaker: " + line);
         Chat.send("Dungeon Breaker: loaded \"" + current + "\". The number is how many waypoints each one has, > is the one in use.");
      }
   }

   private static int load(String name) {
      DungeonBreakerAuraModule module = module();
      if (module == null) {
         return 1;
      } else {
         module.loadBossProfile(name);
         return 1;
      }
   }

   private static int create(String name) {
      DungeonBreakerAuraModule module = module();
      if (module == null) {
         return 1;
      } else {
         String safe = WaypointStore.sanitise(name);
         if (safe == null) {
            Chat.send("Dungeon Breaker: \"" + name + "\" can't be a profile name. Use letters, numbers, spaces and _ . - only.");
            return 1;
         } else if (WaypointStore.profileExists(safe)) {
            Chat.send(
               "Dungeon Breaker: \""
                  + WaypointStore.resolve(safe)
                  + "\" already exists ("
                  + WaypointStore.countIn(safe)
                  + " waypoints). Use ,db profile load to open it."
            );
            return 1;
         } else {
            module.loadBossProfile(safe);
            return 1;
         }
      }
   }

   private static int delete(String name, boolean confirmed) {
      DungeonBreakerAuraModule module = module();
      if (module == null) {
         return 1;
      } else {
         String existing = WaypointStore.resolve(name);
         if (existing == null) {
            Chat.send("Dungeon Breaker: no profile called \"" + name + "\".");
            list();
            return 1;
         } else {
            int count = WaypointStore.countIn(existing);
            if (count > 0 && !confirmed) {
               Chat.send(
                  "Dungeon Breaker: \""
                     + existing
                     + "\" holds "
                     + count
                     + " waypoints. Run ,db profile delete \""
                     + existing
                     + "\" confirm to delete it for good."
               );
               return 1;
            } else if (!WaypointStore.deleteProfile(existing)) {
               Chat.send("Dungeon Breaker: could not delete \"" + existing + "\".");
               return 1;
            } else {
               Chat.send("Dungeon Breaker: deleted \"" + existing + "\".");
               if (existing.equals(WaypointStore.currentBossProfile())) {
                  module.loadBossProfile("default");
               }

               return 1;
            }
         }
      }
   }

   private static DungeonBreakerAuraModule module() {
      DungeonBreakerAuraModule module = DungeonBreakerAuraModule.I;
      if (module == null) {
         Chat.send("Dungeon Breaker: the Dungeon Breaker Aura module is not loaded.");
         return null;
      } else {
         module.refresh();
         return module;
      }
   }

   private static void help() {
      Chat.send("db profile: lists the boss profiles and which one is loaded");
      Chat.send("db profile load <name>: switches to it (makes a blank one if it's new)");
      Chat.send("db profile create <name>: makes a blank one, if the name isn't taken");
      Chat.send("db profile delete <name> [confirm]: deletes it");
      Chat.send("db profile save: saves the loaded profile now");
      Chat.send("db assign <boss profile> to <p3 profile>: loads both with ,p3 profile load");
      Chat.send("waypoints edit <type>: mark blocks (the editor is there)");
   }
}
