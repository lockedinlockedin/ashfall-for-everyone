package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.etherpath.nav.NavPoint;
import com.notmeower.client.etherpath.nav.NavPoints;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.movement.PathfinderPointsModule;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.core.BlockPos;

public final class NavCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> nav = ClientCommands.literal("nav");
      nav.executes(context -> {
         help();
         return 1;
      });
      nav.then(ClientCommands.literal("mark").then(ClientCommands.argument("name", StringArgumentType.word()).executes(context -> {
         say((Function<PathfinderPointsModule, String>)(m -> m.mark(StringArgumentType.getString(context, "name"))));
         return 1;
      })));
      nav.then(ClientCommands.literal("go").then(ClientCommands.argument("name", StringArgumentType.word()).executes(context -> {
         say((Function<PathfinderPointsModule, String>)(m -> m.go(StringArgumentType.getString(context, "name"))));
         return 1;
      })));
      nav.then(ClientCommands.literal("room").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(context -> {
         say((Function<PathfinderPointsModule, String>)(m -> m.goToRoom(StringArgumentType.getString(context, "name"))));
         return 1;
      })));
      nav.then(((LiteralArgumentBuilder)ClientCommands.literal("loot").executes(context -> {
         say((Function<PathfinderPointsModule, String>)(m -> m.loot(false)));
         return 1;
      })).then(ClientCommands.literal("patrol").executes(context -> {
         say((Function<PathfinderPointsModule, String>)(m -> m.loot(true)));
         return 1;
      })));
      if (Dev.on()) {
         nav.then(ClientCommands.literal("map").executes(context -> {
            say((Function<PathfinderPointsModule, String>)(m -> m.mapped()));
            return 1;
         }));
      }

      nav.then(ClientCommands.literal("stop").executes(context -> {
         say((Function<PathfinderPointsModule, String>)(m -> m.stop()));
         return 1;
      }));
      nav.then(ClientCommands.literal("status").executes(context -> {
         say((Function<PathfinderPointsModule, String>)(m -> m.status()));
         return 1;
      }));
      nav.then(ClientCommands.literal("list").executes(context -> {
         list();
         return 1;
      }));
      nav.then(ClientCommands.literal("remove").then(ClientCommands.argument("name", StringArgumentType.word()).executes(context -> {
         String name = StringArgumentType.getString(context, "name");
         int removed = NavPoints.remove(DungeonScanner.current(), name);
         say(removed > 0 ? "removed \"" + name + "\"" : "no point called \"" + name + "\" here");
         return 1;
      })));
      nav.then(((LiteralArgumentBuilder)ClientCommands.literal("clear").executes(context -> {
         Room room = DungeonScanner.current();
         if (room != null && room.located()) {
            say("cleared " + NavPoints.clearRoom(room.data().name()) + " point(s) in " + room.data().name());
            return 1;
         } else {
            say("you're not in a room. Use ,nav clear all if you meant everything");
            return 1;
         }
      })).then(ClientCommands.literal("all").executes(context -> {
         NavPoints.clearAll();
         say("cleared every point");
         return 1;
      })));
      root.then(nav);
   }

   private static PathfinderPointsModule module() {
      return PathfinderPointsModule.I;
   }

   private static void say(Function<PathfinderPointsModule, String> query) {
      PathfinderPointsModule module = module();
      if (module == null) {
         Chat.error("Nav", "the Pathfinder Points module is not loaded.");
      } else {
         say((String)query.apply(module));
      }
   }

   private static void say(String message) {
      Chat.send("Nav: " + message);
   }

   private static void list() {
      Room room = DungeonScanner.current();
      List<NavPoint> here = NavPoints.active(room);
      if (here.isEmpty()) {
         say("nothing marked here. " + NavPoints.all().size() + " point(s) elsewhere");
      } else {
         say(here.size() + " point(s) here:");

         for (NavPoint point : here) {
            BlockPos at = point.world(room);
            Chat.send(
               "  " + point.label() + ": " + (at == null ? "unplaced" : at.toShortString()) + (point.isGlobal() ? " (world)" : " (" + point.room() + ")")
            );
         }
      }
   }

   private static void help() {
      say("mark <name> | go <name> | room <room name> | loot [patrol] | stop | list | " + (Dev.on() ? "map | " : "") + "remove <name> | clear [all] | status");
   }
}
