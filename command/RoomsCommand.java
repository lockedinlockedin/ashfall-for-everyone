package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.dungeon.practice.RoomCollector;
import com.notmeower.client.impl.dungeon.practice.RoomCollector$Coverage;
import com.notmeower.client.impl.dungeon.practice.RoomCollector$Plan;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class RoomsCommand implements Command {
   private static final int CHAT_LINE_LENGTH = 190;

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> rooms = ClientCommands.literal("rooms");
      rooms.executes(context -> {
         help();
         return 1;
      });
      rooms.then(((LiteralArgumentBuilder)ClientCommands.literal("scan").executes(context -> {
         scan(false);
         return 1;
      })).then(ClientCommands.literal("force").executes(context -> {
         scan(true);
         return 1;
      })));
      rooms.then(ClientCommands.literal("status").executes(context -> {
         progress();
         return 1;
      }));
      root.then(rooms);
   }

   private static void help() {
      String command = RouteDispatch.prefix() + "rooms";
      Chat.send(command + " scan: saves the rooms in this dungeon you don't have yet, best done at the start of a run");
      Chat.send(command + " scan force: saves every room in this dungeon again, over the copies you have");
      Chat.send(command + " status: how many rooms you have and which are missing");
   }

   private static void scan(boolean force) {
      if (RoomCollector.busy()) {
         Chat.error("still saving the last scan, give it a second");
      } else {
         RoomCollector$Plan plan = RoomCollector.scan(force);
         if (plan == null) {
            Chat.error("no world to scan");
         } else {
            int found = plan.queued() + plan.have().size() + plan.notLoaded().size() + plan.unreadable();
            if (found == 0) {
               Chat.error(LocationUtils.isCurrentArea(Island.DUNGEON) ? "no rooms found yet, stand in a loaded room and scan again" : "you're not in a dungeon");
            } else {
               if (!plan.notLoaded().isEmpty()) {
                  Chat.send("not loaded yet: " + String.join(", ", plan.notLoaded()) + ". Walk over to them and scan again");
               }

               if (plan.unreadable() > 0) {
                  Chat.send(
                     plan.unreadable() + (plan.unreadable() == 1 ? " room" : " rooms") + " couldn't be recognised (usually a puzzle already being solved)"
                  );
               }

               if (plan.queued() == 0) {
                  Chat.send("nothing new to save here");
                  progress();
               } else {
                  Chat.send("saving " + plan.queued() + (plan.queued() == 1 ? " room" : " rooms") + "...");
               }
            }
         }
      }
   }

   private static void progress() {
      RoomCollector$Coverage coverage = RoomCollector.coverage();
      if (coverage.missing().isEmpty()) {
         Chat.success(coverage.have() + "/" + coverage.total() + " rooms, you have every one.");
      } else {
         Chat.success(coverage.have() + "/" + coverage.total() + " rooms. " + coverage.missing().size() + " missing:");
         wrap(coverage.missing());
      }
   }

   private static void wrap(List<String> names) {
      StringBuilder line = new StringBuilder("  ");
      boolean empty = true;

      for (String name : names) {
         String addition = empty ? name : ", " + name;
         if (line.length() + addition.length() > 190) {
            Chat.send(line.toString());
            line = new StringBuilder("  ").append(name);
         } else {
            line.append(addition);
         }

         empty = false;
      }

      Chat.send(line.toString());
   }
}
