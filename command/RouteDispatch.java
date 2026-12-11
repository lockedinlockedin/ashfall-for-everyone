package com.notmeower.client.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

public final class RouteDispatch {
   public static final String DEFAULT_PREFIX = ".";
   private static final String PLAIN_KEYS = "',-./0123456789;=ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]`";
   private static final CommandDispatcher<FabricClientCommandSource> DISPATCHER = build();
   private static volatile Set<String> roots;

   private RouteDispatch() {
   }

   public static String prefix() {
      ClickGuiModule gui = ClickGuiModule.I;
      if (gui == null) {
         return ".";
      } else {
         String chosen = gui.commandPrefix.get();
         if (chosen == null) {
            return ".";
         } else {
            for (int i = 0; i < chosen.length(); i++) {
               char c = chosen.charAt(i);
               if (!Character.isWhitespace(c)) {
                  return c == '/' ? "." : String.valueOf(c);
               }
            }

            return ".";
         }
      }
   }

   public static int openKey() {
      char c = Character.toUpperCase(prefix().charAt(0));
      return "',-./0123456789;=ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]`".indexOf(c) < 0 ? -1 : c;
   }

   public static String retarget(String message) {
      if (message != null && message.length() >= 2) {
         Set<String> known = roots();
         if (known.isEmpty()) {
            return message;
         } else {
            char want = prefix().charAt(0);
            char[] out = null;
            int i = 0;

            while (i < message.length()) {
               char c = message.charAt(i);
               if (c != '.' && c != ',' || i > 0 && Character.isLetterOrDigit(message.charAt(i - 1))) {
                  i++;
               } else {
                  int end = i + 1;

                  while (end < message.length() && Character.isLetterOrDigit(message.charAt(end))) {
                     end++;
                  }

                  if (end > i + 1 && c != want && known.contains(message.substring(i + 1, end).toLowerCase(Locale.ROOT))) {
                     if (out == null) {
                        out = message.toCharArray();
                     }

                     out[i] = want;
                  }

                  i = end;
               }
            }

            return out == null ? message : new String(out);
         }
      } else {
         return message;
      }
   }

   private static Set<String> roots() {
      Set<String> built = roots;
      if (built != null) {
         return built;
      } else if (DISPATCHER == null) {
         return Set.of();
      } else {
         Set<String> var3 = new HashSet();

         for (CommandNode<FabricClientCommandSource> child : DISPATCHER.getRoot().getChildren()) {
            var3.add(child.getName().toLowerCase(Locale.ROOT));
         }

         Set<String> tree = CommandHandler.roots();
         if (tree.isEmpty()) {
            return var3;
         } else {
            var3.addAll(tree);
            roots = var3;
            return var3;
         }
      }
   }

   private static CommandDispatcher<FabricClientCommandSource> build() {
      CommandDispatcher<FabricClientCommandSource> dispatcher = new CommandDispatcher();
      LiteralArgumentBuilder<FabricClientCommandSource> holder = LiteralArgumentBuilder.literal("root");
      new RouteCommand().build(holder);
      new AutoP3Command().build(holder);
      new LegitRouteCommand().build(holder);
      new StalkCommand().build(holder);
      new EtherwarpCommand().build(holder);
      new AotvCommand().build(holder);
      new BloodBlinkCommand().build(holder);
      new ListCommand().build(holder);
      new LookupCommand().build(holder);
      new CrystalCommand().build(holder);
      LiteralCommandNode<FabricClientCommandSource> built = holder.build();

      for (CommandNode<FabricClientCommandSource> child : built.getChildren()) {
         dispatcher.getRoot().addChild(child);
      }

      return dispatcher;
   }

   public static boolean claims(String message) {
      return message != null && message.startsWith(prefix()) && !CommandHandler.owns(CommandHandler.root(message, prefix()));
   }

   public static boolean known(String message) {
      String prefix = prefix();
      return message != null && message.startsWith(prefix) && message.length() > prefix.length() ? knowsRoot(CommandHandler.root(message, prefix)) : false;
   }

   public static boolean knowsRoot(String root) {
      return root != null && !root.isEmpty() && DISPATCHER.getRoot().getChild(root.toLowerCase(Locale.ROOT)) != null;
   }

   public static boolean looksLikeCommand(String message) {
      return message != null && message.startsWith(prefix());
   }

   public static void run(String message) {
      String command = message.substring(prefix().length()).strip();
      if (!known(message)) {
         if (!AshFallCommand.handle(message)) {
            Chat.send("Unknown Command");
         }
      } else {
         try {
            DISPATCHER.execute(command, null);
         } catch (CommandSyntaxException var3) {
            Chat.send(var3.getMessage());
         } catch (RuntimeException var4) {
            Logger.error("command failed: " + command + " - " + var4);
            Chat.send("that command failed, check the log");
         }
      }
   }

   public static boolean runAsTyped(String line) {
      Minecraft minecraft = Minecraft.getInstance();
      if (line == null || minecraft.player == null) {
         return false;
      } else if (claims(line)) {
         run(line);
         return true;
      } else if (CommandHandler.isCommand(line)) {
         minecraft.player.connection.sendCommand(CommandHandler.rewrite(line).substring(1));
         return true;
      } else if (line.startsWith("/")) {
         if (line.length() > 1) {
            minecraft.player.connection.sendCommand(line.substring(1));
         }

         return true;
      } else {
         return false;
      }
   }

   public static Suggestions suggestions(String message, int cursor) {
      String prefix = prefix();
      if (message != null && message.startsWith(prefix)) {
         String command = message.substring(prefix.length());
         int within = Math.max(0, Math.min(command.length(), cursor - prefix.length()));

         Suggestions raw;
         try {
            raw = (Suggestions)DISPATCHER.getCompletionSuggestions(DISPATCHER.parse(command, null), within).join();
         } catch (RuntimeException var9) {
            return (Suggestions)Suggestions.empty().join();
         }

         List<Suggestion> shifted = new ArrayList();

         for (Suggestion suggestion : raw.getList()) {
            shifted.add(new Suggestion(shift(suggestion.getRange()), suggestion.getText(), suggestion.getTooltip()));
         }

         return new Suggestions(shift(raw.getRange()), shifted);
      } else {
         return (Suggestions)Suggestions.empty().join();
      }
   }

   private static StringRange shift(StringRange range) {
      int by = prefix().length();
      return StringRange.between(range.getStart() + by, range.getEnd() + by);
   }

   public static List<String> suggest(String message) {
      List<String> out = new ArrayList();
      String prefix = prefix();
      if (message != null && message.startsWith(prefix)) {
         String command = message.substring(prefix.length());
         ParseResults<FabricClientCommandSource> parse = DISPATCHER.parse(command, null);

         Suggestions suggestions;
         try {
            suggestions = (Suggestions)DISPATCHER.getCompletionSuggestions(parse).join();
         } catch (RuntimeException var8) {
            return out;
         }

         for (Suggestion suggestion : suggestions.getList()) {
            out.add(prefix + suggestion.apply(command));
         }

         return out;
      } else {
         return out;
      }
   }
}
