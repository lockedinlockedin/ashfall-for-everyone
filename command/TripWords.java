package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.notmeower.client.api.commands.CommandHandler;
import java.util.Locale;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

record TripWords(boolean melon, boolean deathTickEnd, boolean queue) {
   static final String ARGUMENT = "words";
   static final TripWords NONE = new TripWords(false, false, false);

   static TripWords read(CommandContext<FabricClientCommandSource> context, Consumer<String> say) {
      String text;
      try {
         text = StringArgumentType.getString(context, "words");
      } catch (IllegalArgumentException var4) {
         return NONE;
      }

      return parse(text, say);
   }

   static TripWords parse(String text, Consumer<String> say) {
      boolean melon = false;
      boolean deathTickEnd = false;
      boolean queue = false;

      for (String word : text.trim().split("\\s+")) {
         String var9 = word.toLowerCase(Locale.ROOT);
         switch (var9) {
            case "":
               break;
            case "melon":
               melon = true;
               break;
            case "dtend":
               deathTickEnd = true;
               break;
            case "queue":
               queue = true;
               break;
            default:
               say.accept("\"" + word + "\" isn't an option, after the coordinates you can put melon, dtend and queue");
               return null;
         }
      }

      return new TripWords(melon, deathTickEnd, queue);
   }

   static SuggestionProvider<FabricClientCommandSource> suggest() {
      return (context, builder) -> {
         String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
         String before = typed.substring(0, typed.lastIndexOf(32) + 1);

         for (String word : new String[]{"melon", "dtend", "queue"}) {
            if (!(" " + before).contains(" " + word + " ")) {
               CommandHandler.offer(builder, before + word);
            }
         }

         return builder.buildFuture();
      };
   }
}
