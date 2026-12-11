package com.notmeower.client.api.commands;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.api.modules.ModuleManager.Hit;
import com.notmeower.client.command.AccessoryCommand;
import com.notmeower.client.command.AlchemyCommand;
import com.notmeower.client.command.AshFallCommand;
import com.notmeower.client.command.AutoCroesusCommand;
import com.notmeower.client.command.AutoP3Command;
import com.notmeower.client.command.AutoSecretCommand;
import com.notmeower.client.command.AutoSellCommand;
import com.notmeower.client.command.ClipCommand;
import com.notmeower.client.command.ConfigingBlocksCommand;
import com.notmeower.client.command.DebugCommand;
import com.notmeower.client.command.DungeonBreakerCommand;
import com.notmeower.client.command.DungeonWaypointCommand;
import com.notmeower.client.command.EspListCommand;
import com.notmeower.client.command.GetRelPosCommand;
import com.notmeower.client.command.GetSbIdCommand;
import com.notmeower.client.command.HitsCommand;
import com.notmeower.client.command.InvMacroCommand;
import com.notmeower.client.command.LegitRouteCommand;
import com.notmeower.client.command.ListCommand;
import com.notmeower.client.command.LookupCommand;
import com.notmeower.client.command.M5Command;
import com.notmeower.client.command.MinionsCommand;
import com.notmeower.client.command.MsgCommand;
import com.notmeower.client.command.NavCommand;
import com.notmeower.client.command.PathCommand;
import com.notmeower.client.command.RoomsCommand;
import com.notmeower.client.command.RotateCommand;
import com.notmeower.client.command.RouteCommand;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.command.SocialCommand;
import com.notmeower.client.command.StalkCommand;
import com.notmeower.client.command.TrailCommand;
import com.notmeower.client.command.WaypointCommand;
import com.notmeower.client.command.WebCommand;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Dev;
import com.notmeower.client.gui.HelpTopics;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.modules.skyblock.LowballCheckModule;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule;
import com.notmeower.client.impl.utils.SelfBan;
import fr.mrrp.Transpile;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

@Transpile
public class CommandHandler {
   public static final String PREFIX = ",";
   private List<Command> commands = new ArrayList();
   private static CommandNode<FabricClientCommandSource> tree;
   private static final SuggestionProvider<FabricClientCommandSource> CATEGORIES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (Category category : Category.values()) {
            if (!ModuleManager.byCategory(category).isEmpty()) {
               CommandHandler.offer(builder, category.label());
            }
         }

         return builder.buildFuture();
      }
   };
   private static final SuggestionProvider<FabricClientCommandSource> MODULES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (Module module : AshFallClient.modules.getModules()) {
            CommandHandler.offer(builder, module.getName());
         }

         return builder.buildFuture();
      }
   };
   private static final SuggestionProvider<FabricClientCommandSource> PROFILES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (String profile : AshFallClient.config.profiles()) {
            CommandHandler.offer(builder, profile);
         }

         return builder.buildFuture();
      }
   };

   public static String prefixOf(String message) {
      if (message == null) {
         return null;
      } else {
         String chosen = RouteDispatch.prefix();
         if (message.startsWith(chosen)) {
            return chosen;
         } else {
            return message.startsWith(",") ? "," : null;
         }
      }
   }

   public static String root(String message, String prefix) {
      if (message != null && prefix != null && message.startsWith(prefix)) {
         String body = message.substring(prefix.length());
         int space = body.indexOf(32);
         return (space < 0 ? body : body.substring(0, space)).toLowerCase(Locale.ROOT);
      } else {
         return "";
      }
   }

   public static Set<String> roots() {
      if (tree == null) {
         return Set.of();
      } else {
         Set<String> names = new HashSet();

         for (CommandNode<FabricClientCommandSource> child : tree.getChildren()) {
            names.add(child.getName().toLowerCase(Locale.ROOT));
         }

         return names;
      }
   }

   public static boolean owns(String root) {
      return tree != null && root != null && !root.isEmpty() && tree.getChild(root) != null && !RouteDispatch.knowsRoot(root);
   }

   public static boolean isCommand(String message) {
      String prefix = prefixOf(message);
      return prefix != null && message.length() > prefix.length() && !AshFallCommand.opens(message)
         ? !prefix.equals(RouteDispatch.prefix()) || owns(root(message, prefix))
         : false;
   }

   public static String rewrite(String message) {
      String prefix = prefixOf(message);
      return prefix == null ? message : "/th " + message.substring(prefix.length());
   }

   public static List<String> suggest(String message) {
      return suggest(message, tree);
   }

   public static Suggestions suggestions(String message) {
      List<String> lines = suggest(message);
      if (lines.isEmpty()) {
         return (Suggestions)Suggestions.empty().join();
      } else {
         String prefix = prefixOf(message);
         int start = Math.max(prefix == null ? 1 : prefix.length(), message.lastIndexOf(32) + 1);
         StringRange range = StringRange.between(start, message.length());
         List<Suggestion> out = new ArrayList(lines.size());

         for (String line : lines) {
            out.add(new Suggestion(range, line.substring(start)));
         }

         return new Suggestions(range, out);
      }
   }

   public static Suggestions both(String message, int cursor) {
      return Suggestions.merge(message, List.of(RouteDispatch.suggestions(message, cursor), suggestions(message)));
   }

   static List<String> suggest(String message, CommandNode<FabricClientCommandSource> root) {
      List<String> out = new ArrayList();
      String prefix = prefixOf(message);
      if (prefix != null && root != null) {
         String[] typed = message.substring(prefix.length()).split(" ", -1);
         CommandNode<FabricClientCommandSource> node = root;
         StringBuilder done = new StringBuilder(prefix);

         for (int i = 0; i < typed.length - 1; i++) {
            node = descend(node, typed[i]);
            if (node == null) {
               return out;
            }

            done.append(typed[i]).append(' ');
         }

         String partial = typed[typed.length - 1].toLowerCase(Locale.ROOT);

         for (CommandNode<FabricClientCommandSource> child : node.getChildren()) {
            for (String option : options(child, partial)) {
               out.add(done + option);
            }
         }

         return out;
      } else {
         return out;
      }
   }

   private static CommandNode<FabricClientCommandSource> descend(CommandNode<FabricClientCommandSource> node, String token) {
      CommandNode<FabricClientCommandSource> argument = null;

      for (CommandNode<FabricClientCommandSource> child : node.getChildren()) {
         if (child instanceof LiteralCommandNode<FabricClientCommandSource> literal) {
            if (literal.getLiteral().equalsIgnoreCase(token)) {
               return literal;
            }
         } else if (argument == null) {
            argument = child;
         }
      }

      return token.isEmpty() ? null : argument;
   }

   private static List<String> options(CommandNode<FabricClientCommandSource> child, String partial) {
      if (child instanceof LiteralCommandNode<FabricClientCommandSource> literal) {
         return literal.getLiteral().toLowerCase(Locale.ROOT).startsWith(partial) ? List.of(literal.getLiteral()) : List.of();
      } else if (child instanceof ArgumentCommandNode<FabricClientCommandSource, ?> argument && argument.getCustomSuggestions() != null) {
         try {
            List<String> out = new ArrayList();

            for (Suggestion suggestion : ((Suggestions)argument.getCustomSuggestions().getSuggestions(null, new SuggestionsBuilder(partial, 0)).join())
               .getList()) {
               out.add(suggestion.getText());
            }

            return out;
         } catch (LinkageError | Exception var6) {
            return List.of();
         }
      } else {
         return List.of();
      }
   }

   private static int autoList(boolean go) {
      TradeValueModule module = TradeValueModule.I;
      if (module != null && module.isEnabled()) {
         if (go) {
            module.openAutoList();
         } else {
            module.stopAutoList();
         }

         return 1;
      } else {
         Chat.warn("Turn on Trade Value first: Auto List is part of it.");
         return 0;
      }
   }

   private static int unknownModule(String typed) {
      List<Hit> near = ModuleManager.search(typed);
      if (near.isEmpty()) {
         Chat.error("no module called \"" + typed + "\"");
         return 0;
      } else {
         StringBuilder names = new StringBuilder();

         for (int i = 0; i < Math.min(4, near.size()); i++) {
            if (i > 0) {
               names.append(", ");
            }

            names.append(((Hit)near.get(i)).module().getName());
         }

         Chat.error("no module called \"" + typed + "\", did you mean: " + names);
         return 0;
      }
   }

   private static int listModules(String filter) {
      String needle = filter.trim().toLowerCase(Locale.ROOT);
      List<Component> lines = new ArrayList();
      int shown = 0;
      int on = 0;

      for (Category category : Category.values()) {
         if (needle.isEmpty()
            || category.label().toLowerCase(Locale.ROOT).startsWith(needle)
            || category.fullLabel().toLowerCase(Locale.ROOT).startsWith(needle)) {
            List<Module> here = ModuleManager.byCategory(category);
            if (!here.isEmpty()) {
               MutableComponent line = Component.literal(category.fullLabel() + "  ").setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY).withBold(true));

               for (int i = 0; i < here.size(); i++) {
                  Module module = (Module)here.get(i);
                  if (i > 0) {
                     line.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
                  }

                  line.append(Component.literal(module.getName()).withStyle(module.isEnabled() ? ChatFormatting.GREEN : ChatFormatting.GRAY));
                  shown++;
                  if (module.isEnabled()) {
                     on++;
                  }
               }

               lines.add(line);
            }
         }
      }

      if (lines.isEmpty()) {
         Chat.error("no category called \"" + filter.trim() + "\"");
         return 0;
      } else {
         Chat.send(shown + " modules, " + on + " on (green)");

         for (Component line : lines) {
            Chat.plain(line);
         }

         return 1;
      }
   }

   public static void offer(SuggestionsBuilder builder, String candidate) {
      if (candidate.toLowerCase(Locale.ROOT).startsWith(builder.getRemaining().toLowerCase(Locale.ROOT))) {
         builder.suggest(candidate);
      }
   }

   public void load() {
      this.commands.add((Command)root -> root.then(ClientCommands.literal("help").executes(context -> {
         Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(HelpTopics.screen()));
         return 1;
      })));

      for (String word : List.of("toggle", "t")) {
         this.commands
            .add(
               (Command)root -> root.then(
                  ClientCommands.literal(word)
                     .then(ClientCommands.argument("module", StringArgumentType.greedyString()).suggests(MODULES).executes(context -> {
                        String name = StringArgumentType.getString(context, "module");
                        Module module = AshFallClient.modules.get(name);
                        if (module == null) {
                           return unknownModule(name);
                        } else {
                           module.toggle();
                           Chat.send(module.getName() + " " + (module.isEnabled() ? "enabled" : "disabled"));
                           return 1;
                        }
                     }))
               )
            );
      }

      this.commands
         .add(
            (Command)root -> root.then(
               ClientCommands.literal("reset")
                  .then(ClientCommands.argument("module", StringArgumentType.greedyString()).suggests(MODULES).executes(context -> {
                     String name = StringArgumentType.getString(context, "module");
                     Module module = AshFallClient.modules.get(name);
                     if (module == null) {
                        return unknownModule(name);
                     } else if (module.isDefault()) {
                        Chat.send(module.getName() + " is already at its defaults");
                        return 1;
                     } else {
                        module.resetSettings();
                        Chat.send(module.getName() + " reset to defaults");
                        return 1;
                     }
                  }))
            )
         );
      this.commands
         .add(
            (Command)root -> root.then(
               ((LiteralArgumentBuilder)ClientCommands.literal("list").executes(context -> listModules("")))
                  .then(
                     ClientCommands.argument("category", StringArgumentType.greedyString())
                        .suggests(CATEGORIES)
                        .executes(context -> listModules(StringArgumentType.getString(context, "category")))
                  )
            )
         );
      this.commands.add((Command)root -> root.then(ClientCommands.literal("hud").executes(context -> {
         Minecraft.getInstance().schedule(() -> Minecraft.getInstance().setScreen(new HudEditorScreen()));
         return 1;
      })));
      this.commands.add((Command)root -> root.then(((LiteralArgumentBuilder)ClientCommands.literal("selfban").executes(context -> {
         SelfBan.arm();
         return 1;
      })).then(ClientCommands.argument("token", StringArgumentType.greedyString()).executes(context -> {
         SelfBan.confirm(StringArgumentType.getString(context, "token"));
         return 1;
      }))));
      this.commands
         .add(
            (Command)root -> root.then(
               ClientCommands.literal("tradeoffer").then(ClientCommands.argument("amount", StringArgumentType.greedyString()).executes(context -> {
                  long amount = (long)TradeValueModule.amountOf(StringArgumentType.getString(context, "amount"));
                  if (amount > 0L && TradeValueModule.I != null) {
                     TradeValueModule.I.offerFromChat(amount);
                  }

                  return 1;
               }))
            )
         );
      this.commands.add((Command)root -> root.then(ClientCommands.literal("getprice").executes(context -> {
         if (TradeValueModule.I == null) {
            return 0;
         } else {
            TradeValueModule.I.getPrice();
            return 1;
         }
      })));
      this.commands
         .add(
            (Command)root -> root.then(
               ((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("autolist").executes(context -> autoList(true)))
                     .then(ClientCommands.literal("go").executes(context -> autoList(true))))
                  .then(ClientCommands.literal("stop").executes(context -> autoList(false)))
            )
         );
      this.commands
         .add(
            (Command)root -> root.then(
               ClientCommands.literal("lbcallout").then(ClientCommands.argument("id", StringArgumentType.greedyString()).executes(context -> {
                  if (LowballCheckModule.I != null) {
                     LowballCheckModule.I.callOut(StringArgumentType.getString(context, "id"));
                  }

                  return 1;
               }))
            )
         );
      this.commands
         .add(
            (Command)root -> root.then(
               ClientCommands.literal("lbvisit").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(context -> {
                  if (LowballCheckModule.I != null) {
                     LowballCheckModule.I.visit(StringArgumentType.getString(context, "name"));
                  }

                  return 1;
               }))
            )
         );
      this.commands
         .add(
            (Command)root -> root.then(
               ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("profile")
                              .then(ClientCommands.literal("list").executes(context -> {
                                 List<String> names = AshFallClient.config.profiles();
                                 Chat.send(names.isEmpty() ? "no profiles saved" : "profiles: " + String.join(", ", names));
                                 return 1;
                              })))
                           .then(
                              ClientCommands.literal("save")
                                 .then(ClientCommands.argument("name", StringArgumentType.greedyString()).suggests(PROFILES).executes(context -> {
                                    String name = StringArgumentType.getString(context, "name");
                                    String id = AshFallClient.config.profileId(name);
                                    if (AshFallClient.config.hasProfile(name)) {
                                       Chat.warn("profile already exists: " + id + " (use profile replace " + name + " to overwrite it)");
                                       return 0;
                                    } else if (AshFallClient.config.saveProfile(name)) {
                                       Chat.send("profile saved: " + id);
                                       return 1;
                                    } else {
                                       Chat.error("Profile", "couldn't save the profile " + id + ", check the log");
                                       return 0;
                                    }
                                 }))
                           ))
                        .then(
                           ClientCommands.literal("replace")
                              .then(ClientCommands.argument("name", StringArgumentType.greedyString()).suggests(PROFILES).executes(context -> {
                                 String name = StringArgumentType.getString(context, "name");
                                 String id = AshFallClient.config.profileId(name);
                                 boolean existed = AshFallClient.config.hasProfile(name);
                                 if (AshFallClient.config.saveProfile(name)) {
                                    Chat.send((existed ? "profile replaced: " : "profile saved: ") + id);
                                    return 1;
                                 } else {
                                    Chat.error("Profile", "couldn't save the profile " + id + ", check the log");
                                    return 0;
                                 }
                              }))
                        ))
                     .then(
                        ClientCommands.literal("load")
                           .then(ClientCommands.argument("name", StringArgumentType.greedyString()).suggests(PROFILES).executes(context -> {
                              String name = StringArgumentType.getString(context, "name");
                              String id = AshFallClient.config.profileId(name);
                              boolean exists = AshFallClient.config.hasProfile(name);
                              if (AshFallClient.config.loadProfile(name)) {
                                 Chat.send("profile loaded: " + id);
                                 return 1;
                              } else {
                                 if (exists) {
                                    Chat.error("Profile", "the profile " + id + " couldn't be read, check the log");
                                 } else {
                                    Chat.error("no profile called " + id);
                                 }

                                 return 0;
                              }
                           }))
                     ))
                  .then(
                     ClientCommands.literal("delete")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString()).suggests(PROFILES).executes(context -> {
                           String name = StringArgumentType.getString(context, "name");
                           String id = AshFallClient.config.profileId(name);
                           if (AshFallClient.config.deleteProfile(name)) {
                              Chat.send("profile deleted: " + id);
                              return 1;
                           } else {
                              Chat.error("no profile called " + id);
                              return 0;
                           }
                        }))
                  )
            )
         );
      this.commands.add(new GetSbIdCommand());
      this.commands.add(new RoomsCommand());
      this.commands.add(new RotateCommand());
      this.commands.add(new ConfigingBlocksCommand());
      this.commands.add(new PathCommand());
      this.commands.add(new RouteCommand());
      this.commands.add(new NavCommand());
      this.commands.add(new AutoP3Command());
      this.commands.add(new LegitRouteCommand());
      this.commands.add(new WaypointCommand());
      this.commands.add(new DungeonWaypointCommand());
      this.commands.add(new DungeonBreakerCommand());
      this.commands.add(new ClipCommand());
      this.commands.add(new AutoSellCommand());
      this.commands.add(new AutoCroesusCommand());
      this.commands.add(new AutoSecretCommand());
      this.commands.add(new EspListCommand());
      this.commands.add(new M5Command());
      this.commands.add(new TrailCommand());
      this.commands.add(new InvMacroCommand());
      this.commands.add(new MsgCommand());
      this.commands.add(new SocialCommand());
      this.commands.add(new StalkCommand());
      this.commands.add(new ListCommand());
      this.commands.add(new LookupCommand());
      this.commands.add(new WebCommand());
      this.commands.add(new AlchemyCommand());
      this.commands.add(new MinionsCommand());
      this.commands.add(new AccessoryCommand());
      if (Dev.on()) {
         this.commands.add(new GetRelPosCommand());
         this.commands.add(new HitsCommand());
         this.commands.add(new DebugCommand());
      }

      LiteralArgumentBuilder<FabricClientCommandSource> completion = ClientCommands.literal("th");

      for (Command command : this.commands) {
         command.build(completion);
      }

      tree = completion.build();
      ClientCommandRegistrationCallback.EVENT.register((ClientCommandRegistrationCallback)(dispatcher, registryAccess) -> {
         LiteralArgumentBuilder<FabricClientCommandSource> th = ClientCommands.literal("th");
         LiteralArgumentBuilder<FabricClientCommandSource> thc = ClientCommands.literal("thc");

         for (Command commandx : this.commands) {
            commandx.build(th);
            commandx.build(thc);
         }

         dispatcher.register(th);
         dispatcher.register(thc);
      });
   }
}
