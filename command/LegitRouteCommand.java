package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.autoroute.legit.LegitRing.Kind;
import com.notmeower.client.command.LegitRouteCommand.Parsed;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule;
import java.util.Locale;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class LegitRouteCommand implements Command {
   static final String USAGE = ".lar add <warp|aotv|look|destroy|boom|walk|stop|bat|record> then any of: [secret N] [s0-100] [h0-100] [start] [width, 0.5 is a full block] [silent, walk only]";

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(
         ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                                       "lar"
                                    )
                                    .executes(context -> usage()))
                                 .then(
                                    ((LiteralArgumentBuilder)ClientCommands.literal("add").executes(context -> usage()))
                                       .then(
                                          ClientCommands.argument("words", StringArgumentType.greedyString())
                                             .executes(context -> add(StringArgumentType.getString(context, "words")))
                                       )
                                 ))
                              .then(ClientCommands.literal("done").executes(context -> run(LegitAutoRoutesModule::done))))
                           .then(ClientCommands.literal("em").executes(context -> run(LegitAutoRoutesModule::editMode))))
                        .then(
                           ((LiteralArgumentBuilder)ClientCommands.literal("remove").executes(context -> run(module -> module.remove(null))))
                              .then(ClientCommands.argument("kind", StringArgumentType.word()).suggests((context, builder) -> {
                                 for (Kind kind : Kind.values()) {
                                    builder.suggest(kind.id());
                                 }

                                 return builder.buildFuture();
                              }).executes(context -> remove(StringArgumentType.getString(context, "kind"))))
                        ))
                     .then(ClientCommands.literal("undo").executes(context -> run(LegitAutoRoutesModule::undo))))
                  .then(ClientCommands.literal("clear").executes(context -> run(LegitAutoRoutesModule::clear))))
               .then(ClientCommands.literal("reset").executes(context -> run(LegitAutoRoutesModule::reset))))
            .then(ClientCommands.literal("list").executes(context -> run(LegitAutoRoutesModule::list)))
      );
   }

   private static int usage() {
      Chat.send(
         ".lar add <warp|aotv|look|destroy|boom|walk|stop|bat|record> then any of: [secret N] [s0-100] [h0-100] [start] [width, 0.5 is a full block] [silent, walk only]"
      );
      Chat.send(".lar em (mark Dungeonbreaker blocks), .lar remove [kind], .lar done, .lar undo, .lar list, .lar reset, .lar clear");
      return 1;
   }

   private static int run(Consumer<LegitAutoRoutesModule> action) {
      LegitAutoRoutesModule module = LegitAutoRoutesModule.I;
      if (module != null) {
         action.accept(module);
      }

      return 1;
   }

   private static int remove(String word) {
      Kind kind = kindOf(word.toLowerCase(Locale.ROOT));
      if (kind == null) {
         Chat.send("No ring kind \"" + word + "\": warp, aotv, look, destroy, boom, walk, stop, bat or record.");
         return 0;
      } else {
         return run(module -> module.remove(kind));
      }
   }

   private static int add(String words) {
      LegitAutoRoutesModule module = LegitAutoRoutesModule.I;
      if (module == null) {
         return 0;
      } else {
         Parsed parsed = parse(words);
         if (parsed.error() != null) {
            Chat.send(parsed.error());
            return 0;
         } else {
            module.add(parsed.kind(), parsed.secrets(), parsed.speed(), parsed.human(), parsed.start(), parsed.width(), parsed.silent());
            return 1;
         }
      }
   }

   static Parsed parse(String words) {
      String[] tokens = words.trim().toLowerCase(Locale.ROOT).split("\\s+");
      Kind kind = kindOf(tokens[0]);
      if (kind == null) {
         return failed(
            "Start with the ring: warp, aotv, look, destroy, boom, walk, stop, bat or record. .lar add <warp|aotv|look|destroy|boom|walk|stop|bat|record> then any of: [secret N] [s0-100] [h0-100] [start] [width, 0.5 is a full block] [silent, walk only]"
         );
      } else {
         int secrets = 0;
         int speed = -1;
         int human = -1;
         boolean start = false;
         boolean silent = false;
         double width = 0.5;

         for (int i = 1; i < tokens.length; i++) {
            String token = tokens[i];
            if (kindOf(token) != null) {
               return failed("The ring kind goes first, and only once.");
            }

            if (token.equals("secret") || token.equals("secrets")) {
               Integer count = i + 1 < tokens.length ? number(tokens[i + 1]) : null;
               if (count != null) {
                  i++;
               }

               secrets = count == null ? 1 : count;
               if (secrets < 1 || secrets > 20) {
                  return failed("Secrets go from 1 to 20.");
               }
            } else if (token.equals("start")) {
               start = true;
            } else if (token.equals("silent")) {
               if (kind != Kind.WALK) {
                  return failed("Only a walk ring can be silent.");
               }

               silent = true;
            } else if ((token.startsWith("s") || token.startsWith("h")) && number(token.substring(1)) != null) {
               int value = number(token.substring(1));
               if (value < 0 || value > 100) {
                  return failed((token.charAt(0) == 's' ? "Speed" : "Humanization") + " goes from 0 to 100.");
               }

               if (token.charAt(0) == 's') {
                  speed = value;
               } else {
                  human = value;
               }
            } else {
               if (decimal(token) == null) {
                  return failed(
                     "Didn't understand \""
                        + token
                        + "\". .lar add <warp|aotv|look|destroy|boom|walk|stop|bat|record> then any of: [secret N] [s0-100] [h0-100] [start] [width, 0.5 is a full block] [silent, walk only]"
                  );
               }

               width = decimal(token);
               if (width < 0.1 || width > 1.5) {
                  return failed("Width goes from 0.1 to 1.5; 0.5 is a full block.");
               }
            }
         }

         return new Parsed(kind, secrets, speed, human, start, width, silent, null);
      }
   }

   private static Parsed failed(String why) {
      return new Parsed(null, 0, -1, -1, false, 0.5, false, why);
   }

   private static Kind kindOf(String token) {
      for (Kind kind : Kind.values()) {
         if (kind.id().equals(token)) {
            return kind;
         }
      }

      return null;
   }

   private static Double decimal(String text) {
      return !text.isEmpty() && text.length() <= 6 && text.matches("\\d*\\.?\\d+") ? Double.parseDouble(text) : null;
   }

   private static Integer number(String text) {
      if (!text.isEmpty() && text.length() <= 4) {
         for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) {
               return null;
            }
         }

         return Integer.parseInt(text);
      } else {
         return null;
      }
   }
}
