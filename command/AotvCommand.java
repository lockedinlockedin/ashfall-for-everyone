package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.transmit.TransmissionRecorder;
import com.notmeower.client.etherpath.transmit.TransmitTrips;
import com.notmeower.client.impl.modules.movement.AotvPathfinderModule;
import com.notmeower.client.impl.modules.movement.MelonBreak;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class AotvCommand implements Command {
   private static final double ON_THE_MELON = 0.25;
   private static final int ROOF_HOPS = 2;

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> aotv = (LiteralArgumentBuilder<FabricClientCommandSource>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                  "aotv"
               )
               .executes(context -> help()))
            .then(ClientCommands.literal("stop").executes(context -> {
               if (MelonBreak.running()) {
                  MelonBreak.cancel();
                  say("stopped");
               } else {
                  say(TransmitTrips.stop());
               }

               return 1;
            })))
         .then(ClientCommands.literal("status").executes(context -> {
            say(MelonBreak.running() ? "breaking a melon" : TransmitTrips.status());
            return 1;
         }));
      if (Dev.on()) {
         aotv.then(ClientCommands.literal("stats").executes(context -> {
            say(TransmissionRecorder.tally().brief());
            Chat.send("every one is in " + TransmissionRecorder.file());
            return 1;
         }));
      }

      aotv.then(
         ((RequiredArgumentBuilder)ClientCommands.argument("x", StringArgumentType.word()).suggests(TripTarget.first()).executes(AotvCommand::go))
            .then(
               ((RequiredArgumentBuilder)ClientCommands.argument("y", StringArgumentType.word()).suggests(TripTarget.after(1)).executes(AotvCommand::go))
                  .then(
                     ((RequiredArgumentBuilder)ClientCommands.argument("z", StringArgumentType.word()).suggests(TripTarget.after(2)).executes(AotvCommand::go))
                        .then(ClientCommands.argument("words", StringArgumentType.greedyString()).suggests(TripWords.suggest()).executes(AotvCommand::go))
                  )
            )
      );
      root.then(aotv);
   }

   private static int go(CommandContext<FabricClientCommandSource> context) {
      TripTarget where = TripTarget.read(context, false, AotvCommand::say);
      if (where == null) {
         return 0;
      } else {
         BlockPos target = where.block();
         TripWords words = where.words();
         if (words.queue()) {
            say("queue is for .ew, which plans through the door before it opens");
            return 0;
         } else {
            AotvPathfinderModule module = AotvPathfinderModule.I;
            boolean melon = words.melon() || module != null && module.breakMelon();
            MelonBreak.cancel();
            String refused = where.room() == null
               ? AotvPathfinderModule.go(target, words.deathTickEnd(), outcome -> arrived(where, melon, 0, outcome))
               : AotvPathfinderModule.go(target, words.deathTickEnd(), 0.25, outcome -> arrived(where, melon, 0, outcome));
            if (refused != null) {
               say(refused);
               return 0;
            } else {
               if (TransmitTrips.running() && (where.room() != null || words.deathTickEnd())) {
                  say("going to " + where.describe() + (words.deathTickEnd() ? ", planning now and going on the death tick" : ""));
               }

               return 1;
            }
         }
      }
   }

   private static void arrived(TripTarget where, boolean melon, int hops, String outcome) {
      if (outcome != null) {
         say("didn't get there: " + outcome);
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         BlockPos onto = where.melonNow(minecraft);
         if (where.room() != null && minecraft.player != null && hops < 2 && !minecraft.player.blockPosition().equals(onto.above())) {
            Logger.info(
               "aotv room trip: feet at "
                  + minecraft.player.blockPosition().toShortString()
                  + ", the roof melon is "
                  + onto.toShortString()
                  + ", hopping onto it"
            );
            TripTarget again = new TripTarget(onto.above(), onto, where.room(), where.words());
            String refused = AotvPathfinderModule.go(onto.above(), false, 0.25, next -> arrived(again, melon, hops + 1, next));
            if (refused != null) {
               say(refused);
            }
         } else {
            if (melon) {
               String cannot = MelonBreak.start(onto, why -> {
                  if (why != null) {
                     say(why);
                  }
               });
               if (cannot != null) {
                  say(cannot);
               }
            }
         }
      }
   }

   private static int help() {
      say(Dev.on() ? "aotv <x y z | room> [melon] [dtend] | stop | status | stats" : "aotv <x y z | room> [melon] [dtend] | stop | status");
      Chat.send("coordinates take ~ for here and ~12 for twelve from here. A dungeon room's name goes on top of the melon in its roof.");
      Chat.send("melon breaks the melon nearest the spot once you're there; dtend plans now and goes on the last tick of the death tick.");
      return 1;
   }

   private static void say(String message) {
      Chat.send("AOTV: " + message);
   }
}
