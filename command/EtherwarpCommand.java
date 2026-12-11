package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.impl.modules.movement.MelonBreak;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class EtherwarpCommand implements Command {
   private static final int ROOF_HOPS = 2;

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> ew = (LiteralArgumentBuilder<FabricClientCommandSource>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                  "ew"
               )
               .executes(context -> help()))
            .then(ClientCommands.literal("stop").executes(context -> {
               if (MelonBreak.running()) {
                  MelonBreak.cancel();
                  say("stopped");
               } else {
                  say(WorldWarps.stop());
               }

               return 1;
            })))
         .then(ClientCommands.literal("status").executes(context -> {
            say(WorldWarps.status());
            return 1;
         }));
      if (Dev.on()) {
         ew.then(ClientCommands.literal("debug").executes(context -> {
            say(WorldWarps.toggleVerbose());
            return 1;
         }));
      }

      ew.then(
         ((RequiredArgumentBuilder)ClientCommands.argument("x", StringArgumentType.word()).suggests(TripTarget.first()).executes(EtherwarpCommand::go))
            .then(
               ((RequiredArgumentBuilder)ClientCommands.argument("y", StringArgumentType.word()).suggests(TripTarget.after(1)).executes(EtherwarpCommand::go))
                  .then(
                     ((RequiredArgumentBuilder)ClientCommands.argument("z", StringArgumentType.word())
                           .suggests(TripTarget.after(2))
                           .executes(EtherwarpCommand::go))
                        .then(ClientCommands.argument("words", StringArgumentType.greedyString()).suggests(TripWords.suggest()).executes(EtherwarpCommand::go))
                  )
            )
      );
      root.then(ew);
   }

   private static int go(CommandContext<FabricClientCommandSource> context) {
      TripTarget where = TripTarget.read(context, true, EtherwarpCommand::say);
      if (where == null) {
         return 0;
      } else {
         BlockPos target = where.block();
         TripWords words = where.words();
         MelonBreak.cancel();
         String refused = WorldWarps.start(target, plan -> WorldWarps.show(plan), words.deathTickEnd(), words.queue(), () -> arrived(where, 0));
         if (refused != null) {
            say(refused);
            return 0;
         } else {
            say(
               "finding a way to "
                  + where.describe()
                  + (words.queue() ? ", going when the door opens" : "")
                  + (words.deathTickEnd() ? (words.queue() ? " and" : ",") + " on the death tick" : "")
            );
            return 1;
         }
      }
   }

   private static void arrived(TripTarget where, int hops) {
      Minecraft minecraft = Minecraft.getInstance();
      BlockPos melon = where.melonNow(minecraft);
      if (where.room() != null && minecraft.player != null && hops < 2 && !minecraft.player.blockPosition().below().equals(melon)) {
         Logger.info(
            "etherwarp room trip: standing on "
               + minecraft.player.blockPosition().below().toShortString()
               + ", the roof melon is "
               + melon.toShortString()
               + (melon.equals(where.melon()) ? "" : " (live, aimed at " + where.melon().toShortString() + ")")
               + ", hopping onto it"
         );
         TripTarget onto = new TripTarget(melon, melon, where.room(), where.words());
         String refused = WorldWarps.start(melon, plan -> WorldWarps.show(plan), false, () -> arrived(onto, hops + 1));
         if (refused != null) {
            say(refused);
         }
      } else if (where.words().melon()) {
         String cannot = MelonBreak.start(melon, why -> {
            if (why != null) {
               say(why);
            }
         });
         if (cannot != null) {
            say(cannot);
         }
      }
   }

   private static int help() {
      say(Dev.on() ? "ew <x y z | room> [melon] [dtend] [queue] | stop | status | debug" : "ew <x y z | room> [melon] [dtend] [queue] | stop | status");
      Chat.send("coordinates take ~ for here and ~12 for twelve from here. A dungeon room's name goes on top of the melon in its roof.");
      Chat.send(
         "melon breaks the melon nearest the spot once you're there; dtend plans now and goes on the last tick of the death tick; queue plans now through the shut Entrance door and goes the moment it opens."
      );
      if (Dev.on()) {
         Chat.send("debug turns the timing and arrival messages on or off. Failures always show.");
      }

      return 1;
   }

   private static void say(String message) {
      Chat.send("Etherwarp: " + message);
   }
}
