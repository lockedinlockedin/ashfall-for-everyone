package com.notmeower.client.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.autop3.P3Action;
import com.notmeower.client.autop3.P3Action$Align;
import com.notmeower.client.autop3.P3Action$Blink;
import com.notmeower.client.autop3.P3Action$Block;
import com.notmeower.client.autop3.P3Action$Bonzo;
import com.notmeower.client.autop3.P3Action$Boom;
import com.notmeower.client.autop3.P3Action$Command;
import com.notmeower.client.autop3.P3Action$Edge;
import com.notmeower.client.autop3.P3Action$Freeze;
import com.notmeower.client.autop3.P3Action$Jump;
import com.notmeower.client.autop3.P3Action$Key;
import com.notmeower.client.autop3.P3Action$Leap;
import com.notmeower.client.autop3.P3Action$Look;
import com.notmeower.client.autop3.P3Action$Say;
import com.notmeower.client.autop3.P3Action$Stop;
import com.notmeower.client.autop3.P3Action$Stopwatch;
import com.notmeower.client.autop3.P3Action$Timer;
import com.notmeower.client.autop3.P3Action$Toggle;
import com.notmeower.client.autop3.P3Action$Walk;
import com.notmeower.client.autop3.P3Align;
import com.notmeower.client.autop3.P3Blink;
import com.notmeower.client.autop3.P3Editor;
import com.notmeower.client.autop3.P3Gate;
import com.notmeower.client.autop3.P3Gate$Kind;
import com.notmeower.client.autop3.P3Keys;
import com.notmeower.client.autop3.P3Ring;
import com.notmeower.client.autop3.P3Walk;
import com.notmeower.client.autop3.RsaP3Converter;
import com.notmeower.client.autop3.RsaP3Converter.Result;
import com.notmeower.client.command.AutoP3Command.ModuleTail;
import com.notmeower.client.command.AutoP3Command.Until;
import com.notmeower.client.command.AutoP3Command.Word;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.P3EditOverlay;
import com.notmeower.client.impl.dungeon.api.DungeonTeam;
import com.notmeower.client.impl.dungeon.api.DungeonTeam$DungeonClass;
import com.notmeower.client.impl.dungeon.api.DungeonTeam.Member;
import com.notmeower.client.impl.dungeon.waypoints.WaypointStore;
import com.notmeower.client.impl.modules.dungeons.AutoP3Module;
import com.notmeower.client.impl.modules.dungeons.DungeonBreakerAuraModule;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapTarget;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapTarget.Named;
import com.notmeower.client.impl.modules.movement.AlignModule;
import com.notmeower.client.impl.modules.movement.TimerModule;
import com.notmeower.client.impl.utils.Blink;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.TimerEngine.Config;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class AutoP3Command implements Command {
   private static final int BLINK_MEASURED_CLEAN = 7;
   private static final Map<String, Class<? extends P3Action>> RING_TYPE_NAMES = Map.ofEntries(
      Map.entry("walk", P3Action$Walk.class),
      Map.entry("stop", P3Action$Stop.class),
      Map.entry("freeze", P3Action$Freeze.class),
      Map.entry("jump", P3Action$Jump.class),
      Map.entry("edge", P3Action$Edge.class),
      Map.entry("align", P3Action$Align.class),
      Map.entry("blink", P3Action$Blink.class),
      Map.entry("look", P3Action$Look.class),
      Map.entry("boom", P3Action$Boom.class),
      Map.entry("bonzo", P3Action$Bonzo.class),
      Map.entry("block", P3Action$Block.class),
      Map.entry("chat", P3Action$Say.class),
      Map.entry("command", P3Action$Command.class),
      Map.entry("keybind", P3Action$Key.class),
      Map.entry("timer", P3Action$Timer.class),
      Map.entry("stopwatch", P3Action$Stopwatch.class),
      Map.entry("toggle", P3Action$Toggle.class),
      Map.entry("leap", P3Action$Leap.class)
   );
   private static final SuggestionProvider<FabricClientCommandSource> RING_TYPES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (String name : new TreeSet(AutoP3Command.RING_TYPE_NAMES.keySet())) {
            CommandHandler.offer(builder, name);
         }

         return builder.buildFuture();
      }
   };
   private static final SuggestionProvider<FabricClientCommandSource> LEAP_TARGETS = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (String word : List.of("archer", "mage", "bers", "healer", "tank")) {
            CommandHandler.offer(builder, word);
         }

         for (Member member : DungeonTeam.members()) {
            CommandHandler.offer(builder, member.name());
         }

         return builder.buildFuture();
      }
   };
   private static final SuggestionProvider<FabricClientCommandSource> PROFILES = new SuggestionProvider<FabricClientCommandSource>() {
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
   private static final SuggestionProvider<FabricClientCommandSource> TOGGLE_MODULES = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) throws CommandSyntaxException {
         ModuleTail selected = AutoP3Command.moduleTail(builder.getRemaining());
         if (selected != null && selected.options() != null) {
            String typed = selected.options();
            CompletableFuture<Suggestions> rest = AutoP3Command.OPTIONS.getSuggestions(context, builder);
            if (typed.contains(" ")) {
               return rest;
            } else {
               SuggestionsBuilder word = builder.createOffset(builder.getInput().length() - typed.length());

               for (String state : List.of("on", "off")) {
                  if (state.startsWith(typed.toLowerCase(Locale.ROOT))) {
                     word.suggest(state);
                  }
               }

               Suggestions states = word.build();
               return rest.thenApply(others -> Suggestions.merge(builder.getInput(), List.of(states, others)));
            }
         } else {
            String remaining = builder.getRemaining();
            String wanted = AutoP3Command.compactModuleName(remaining);
            StringRange range = StringRange.between(builder.getStart(), builder.getInput().length());
            List<Suggestion> suggestions = new ArrayList();

            for (String preferred : List.of("Terminal Aura", "Blink")) {
               Module module = ModuleManager.byName(preferred);
               if (module != null) {
                  AutoP3Command.offerModule(suggestions, range, remaining, wanted, module.name());
               }
            }

            for (Module module : ModuleManager.all()) {
               if (!module.name().equalsIgnoreCase("Terminal Aura") && !module.name().equalsIgnoreCase("Blink")) {
                  AutoP3Command.offerModule(suggestions, range, remaining, wanted, module.name());
               }
            }

            return CompletableFuture.completedFuture(new Suggestions(range, suggestions));
         }
      }
   };
   private static final SuggestionProvider<FabricClientCommandSource> OPTIONS = offering(
      List.of("click", "rclick", "anyclick", "termstart", "termend", "onground", "deathtick", "velo", "msg", "delay", "none")
   );
   private static final SuggestionProvider<FabricClientCommandSource> ALIGN_OPTIONS = offering(
      List.of("instant", "click", "rclick", "anyclick", "termstart", "termend", "onground", "deathtick", "velo", "msg", "delay", "none")
   );
   private static final SuggestionProvider<FabricClientCommandSource> WALK_OPTIONS = offering(
      List.of("45s", "n45", "rf", "nrf", "click", "rclick", "anyclick", "termstart", "termend", "onground", "deathtick", "velo", "msg", "delay", "none")
   );
   private static final SuggestionProvider<FabricClientCommandSource> BONZO_OPTIONS = offering(
      List.of("bf", "nbf", "click", "rclick", "anyclick", "termstart", "termend", "onground", "deathtick", "velo", "msg", "delay", "none")
   );
   private static final SuggestionProvider<FabricClientCommandSource> LOOK_OPTIONS = offering(
      List.of("server", "client", "click", "rclick", "anyclick", "termstart", "termend", "onground", "deathtick", "velo", "msg", "delay", "none")
   );
   private static final SuggestionProvider<FabricClientCommandSource> STOP_OPTIONS = offering(
      List.of("release", "until", "click", "rclick", "anyclick", "termstart", "termend", "onground", "deathtick", "velo", "msg", "delay", "none")
   );
   private static final SuggestionProvider<FabricClientCommandSource> FREEZE_OPTIONS = offering(
      List.of("until", "click", "rclick", "anyclick", "termstart", "termend", "onground", "deathtick", "velo", "msg", "delay", "none")
   );

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(this.tree("p3"));
      root.then(this.tree("ap3"));
   }

   private LiteralArgumentBuilder<FabricClientCommandSource> tree(String name) {
      LiteralArgumentBuilder<FabricClientCommandSource> p3 = ClientCommands.literal(name);
      p3.executes(context -> {
         help();
         return 1;
      });
      LiteralArgumentBuilder<FabricClientCommandSource> add = ClientCommands.literal("add");
      add.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("walk").executes(context -> walk(null)))
            .then(options(WALK_OPTIONS).executes(context -> walk(StringArgumentType.getString(context, "opts"))))
      );
      add.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("stop").executes(context -> stop(null)))
            .then(options(STOP_OPTIONS).executes(context -> stop(StringArgumentType.getString(context, "opts"))))
      );
      add.then(
         ((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("freeze").executes(context -> freeze(0, null)))
               .then(
                  ((RequiredArgumentBuilder)ClientCommands.argument("ticks", IntegerArgumentType.integer(1, 1200))
                        .executes(context -> freeze(IntegerArgumentType.getInteger(context, "ticks"), null)))
                     .then(
                        options(FREEZE_OPTIONS)
                           .executes(context -> freeze(IntegerArgumentType.getInteger(context, "ticks"), StringArgumentType.getString(context, "opts")))
                     )
               ))
            .then(options(FREEZE_OPTIONS).executes(context -> freeze(0, StringArgumentType.getString(context, "opts"))))
      );
      simple(add, "jump", player -> new P3Action$Jump());
      simple(add, "edge", player -> new P3Action$Edge());
      add.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("align").executes(context -> align(null)))
            .then(options(ALIGN_OPTIONS).executes(context -> align(StringArgumentType.getString(context, "opts"))))
      );
      add.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("look").executes(context -> look(null)))
            .then(options(LOOK_OPTIONS).executes(context -> look(StringArgumentType.getString(context, "opts"))))
      );
      simple(add, "boom", player -> new P3Action$Boom(Mth.wrapDegrees(player.getYRot()), Mth.clamp(player.getXRot(), -90.0F, 90.0F)));
      add.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("bonzo").executes(context -> bonzo(null)))
            .then(options(BONZO_OPTIONS).executes(context -> bonzo(StringArgumentType.getString(context, "opts"))))
      );
      add.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("block").executes(context -> block(null)))
            .then(options().executes(context -> block(StringArgumentType.getString(context, "opts"))))
      );
      add.then(
         ((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("timer").executes(context -> timer(40, null)))
               .then(
                  ((RequiredArgumentBuilder)ClientCommands.argument("cap", IntegerArgumentType.integer(1, 200))
                        .executes(context -> timer(IntegerArgumentType.getInteger(context, "cap"), null)))
                     .then(options().executes(context -> timer(IntegerArgumentType.getInteger(context, "cap"), StringArgumentType.getString(context, "opts"))))
               ))
            .then(options().executes(context -> timer(40, StringArgumentType.getString(context, "opts"))))
      );
      add.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("stopwatch")
               .then(
                  ((LiteralArgumentBuilder)ClientCommands.literal("start").executes(context -> place(player -> new P3Action$Stopwatch(true), null)))
                     .then(options().executes(context -> place(player -> new P3Action$Stopwatch(true), StringArgumentType.getString(context, "opts"))))
               ))
            .then(
               ((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("stop")
                        .executes(context -> place(player -> new P3Action$Stopwatch(false), null)))
                     .then(
                        ((LiteralArgumentBuilder)ClientCommands.literal("proper")
                              .executes(context -> place(player -> new P3Action$Stopwatch(false, true), null)))
                           .then(
                              options()
                                 .executes(context -> place(player -> new P3Action$Stopwatch(false, true), StringArgumentType.getString(context, "opts")))
                           )
                     ))
                  .then(options().executes(context -> place(player -> new P3Action$Stopwatch(false), StringArgumentType.getString(context, "opts"))))
            )
      );
      add.then(
         ClientCommands.literal("toggle")
            .then(
               ClientCommands.argument("module", StringArgumentType.greedyString())
                  .suggests(TOGGLE_MODULES)
                  .executes(context -> toggle(StringArgumentType.getString(context, "module")))
            )
      );
      add.then(
         ClientCommands.literal("blink")
            .then(
               ((RequiredArgumentBuilder)ClientCommands.argument("ticks", IntegerArgumentType.integer(1, 26))
                     .executes(context -> blink(IntegerArgumentType.getInteger(context, "ticks"), null)))
                  .then(options().executes(context -> blink(IntegerArgumentType.getInteger(context, "ticks"), StringArgumentType.getString(context, "opts"))))
            )
      );
      add.then(
         ClientCommands.literal("chat")
            .then(
               ClientCommands.argument("text", StringArgumentType.greedyString())
                  .executes(context -> place(player -> new P3Action$Say(StringArgumentType.getString(context, "text")), null))
            )
      );
      add.then(
         ClientCommands.literal("command")
            .then(
               ClientCommands.argument("text", StringArgumentType.greedyString()).executes(context -> command(StringArgumentType.getString(context, "text")))
            )
      );
      add.then(
         ClientCommands.literal("keybind")
            .then(
               ((RequiredArgumentBuilder)ClientCommands.argument("key", StringArgumentType.word())
                     .then(
                        ((LiteralArgumentBuilder)ClientCommands.literal("tap")
                              .executes(context -> keybind(StringArgumentType.getString(context, "key"), false, null)))
                           .then(
                              options()
                                 .executes(
                                    context -> keybind(StringArgumentType.getString(context, "key"), false, StringArgumentType.getString(context, "opts"))
                                 )
                           )
                     ))
                  .then(
                     ((LiteralArgumentBuilder)ClientCommands.literal("hold")
                           .executes(context -> keybind(StringArgumentType.getString(context, "key"), true, null)))
                        .then(
                           options()
                              .executes(context -> keybind(StringArgumentType.getString(context, "key"), true, StringArgumentType.getString(context, "opts")))
                        )
                  )
            )
      );
      add.then(
         ClientCommands.literal("leap")
            .then(
               ((RequiredArgumentBuilder)ClientCommands.argument("target", StringArgumentType.word())
                     .suggests(LEAP_TARGETS)
                     .executes(context -> leap(StringArgumentType.getString(context, "target"), null)))
                  .then(options().executes(context -> leap(StringArgumentType.getString(context, "target"), StringArgumentType.getString(context, "opts"))))
            )
      );
      p3.then(add);
      p3.then(
         ClientCommands.literal("radius")
            .then(
               ClientCommands.argument("blocks", DoubleArgumentType.doubleArg(0.05, 16.0))
                  .executes(context -> resize(DoubleArgumentType.getDouble(context, "blocks"), true))
            )
      );
      p3.then(
         ClientCommands.literal("height")
            .then(
               ClientCommands.argument("blocks", DoubleArgumentType.doubleArg(0.05, 16.0))
                  .executes(context -> resize(DoubleArgumentType.getDouble(context, "blocks"), false))
            )
      );
      p3.then(ClientCommands.literal("gate").then(options().executes(context -> gate(StringArgumentType.getString(context, "opts")))));
      p3.then(ClientCommands.literal("snap").executes(context -> snap()));
      p3.then(ClientCommands.literal("center").executes(context -> center()));
      p3.then(ClientCommands.literal("em").executes(context -> editMode()));
      p3.then(ClientCommands.literal("list").executes(context -> list()));
      p3.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("remove").executes(context -> remove(null)))
            .then(
               ClientCommands.argument("which", StringArgumentType.word())
                  .suggests(RING_TYPES)
                  .executes(context -> remove(StringArgumentType.getString(context, "which")))
            )
      );
      p3.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("edit").executes(context -> edit(null)))
            .then(
               ClientCommands.argument("which", StringArgumentType.word())
                  .suggests(RING_TYPES)
                  .executes(context -> edit(StringArgumentType.getString(context, "which")))
            )
      );
      p3.then(ClientCommands.literal("clear").executes(context -> clear()));
      p3.then(ClientCommands.literal("reset").executes(context -> reset()));
      p3.then(ClientCommands.literal("status").executes(context -> status()));
      p3.then(ClientCommands.literal("undo").executes(context -> undo(true)));
      p3.then(ClientCommands.literal("redo").executes(context -> undo(false)));
      p3.then(
         ClientCommands.literal("import")
            .then(
               ClientCommands.literal("rsa")
                  .then(
                     ClientCommands.argument("profile", StringArgumentType.word())
                        .then(
                           ClientCommands.argument("file", StringArgumentType.greedyString())
                              .executes(context -> importRsa(StringArgumentType.getString(context, "profile"), StringArgumentType.getString(context, "file")))
                        )
                  )
            )
      );
      LiteralArgumentBuilder<FabricClientCommandSource> profile = ClientCommands.literal("profile");
      profile.executes(context -> profiles());
      profile.then(ClientCommands.literal("list").executes(context -> profiles()));
      profile.then(
         ClientCommands.literal("create")
            .then(ClientCommands.argument("name", StringArgumentType.word()).executes(context -> createProfile(StringArgumentType.getString(context, "name"))))
      );
      profile.then(
         ClientCommands.literal("delete")
            .then(
               ClientCommands.argument("name", StringArgumentType.word())
                  .suggests(PROFILES)
                  .executes(context -> deleteProfile(StringArgumentType.getString(context, "name")))
            )
      );
      profile.then(
         ClientCommands.literal("load")
            .then(
               ClientCommands.argument("name", StringArgumentType.word())
                  .suggests(PROFILES)
                  .executes(context -> selectProfile(StringArgumentType.getString(context, "name")))
            )
      );
      p3.then(profile);
      p3.then(
         ClientCommands.literal("setup")
            .then(ClientCommands.argument("name", StringArgumentType.word()).executes(context -> setup(StringArgumentType.getString(context, "name"))))
      );
      p3.then(ClientCommands.literal("help").executes(context -> {
         help();
         return 1;
      }));
      return p3;
   }

   private static void simple(LiteralArgumentBuilder<FabricClientCommandSource> add, String name, Function<LocalPlayer, P3Action> build) {
      add.then(
         ((LiteralArgumentBuilder)ClientCommands.literal(name).executes(context -> place(build, null)))
            .then(options().executes(context -> place(build, StringArgumentType.getString(context, "opts"))))
      );
   }

   private static RequiredArgumentBuilder<FabricClientCommandSource, String> options() {
      return options(OPTIONS);
   }

   private static RequiredArgumentBuilder<FabricClientCommandSource, String> options(SuggestionProvider<FabricClientCommandSource> words) {
      return ClientCommands.argument("opts", StringArgumentType.greedyString()).suggests(words);
   }

   private static ModuleTail moduleTail(String input) {
      String text = input.stripLeading();
      if (!text.isEmpty() && !Character.isWhitespace(text.charAt(text.length() - 1))) {
         Module exact = ModuleManager.byName(text);
         if (exact != null) {
            return new ModuleTail(exact, null);
         }
      }

      List<Module> modules = new ArrayList(ModuleManager.all());
      modules.sort(Comparator.comparingInt(modulex -> modulex.name().length()).reversed());

      for (Module module : modules) {
         String name = module.name();
         if (text.length() > name.length() && text.regionMatches(true, 0, name, 0, name.length()) && Character.isWhitespace(text.charAt(name.length()))) {
            return new ModuleTail(module, text.substring(name.length()).stripLeading());
         }
      }

      int space = text.indexOf(32);
      String alias = space < 0 ? text : text.substring(0, space);
      Module modulex = ModuleManager.byName(alias);
      return modulex == null ? null : new ModuleTail(modulex, space < 0 ? null : text.substring(space + 1).stripLeading());
   }

   private static void offerModule(List<Suggestion> suggestions, StringRange range, String remaining, String wanted, String candidate) {
      if (!candidate.equalsIgnoreCase(remaining) && compactModuleName(candidate).startsWith(wanted)) {
         suggestions.add(new Suggestion(range, candidate));
      }
   }

   private static String compactModuleName(String name) {
      StringBuilder compact = new StringBuilder(name.length());

      for (int i = 0; i < name.length(); i++) {
         char c = name.charAt(i);
         if (Character.isLetterOrDigit(c)) {
            compact.append(Character.toLowerCase(c));
         }
      }

      return compact.toString();
   }

   private static SuggestionProvider<FabricClientCommandSource> offering(List<String> words) {
      return (context, builder) -> {
         SuggestionsBuilder at = builder;
         int space = builder.getRemaining().lastIndexOf(32);
         if (space >= 0) {
            at = builder.createOffset(builder.getStart() + space + 1);
         }

         for (String option : words) {
            CommandHandler.offer(at, option);
         }

         return at.buildFuture();
      };
   }

   static boolean applyOptions(P3Ring ring, String opts) {
      return opts != null && !opts.isBlank() ? applyTokens(ring, tokens(opts)) : true;
   }

   static boolean applyTokens(P3Ring ring, List<String> tokens) {
      for (int i = 0; i < tokens.size(); i++) {
         String token = (String)tokens.get(i);
         if (!token.isEmpty()) {
            if (token.equalsIgnoreCase("none")) {
               ring.gates().clear();
               ring.delay(0);
            } else if (token.regionMatches(true, 0, "delay", 0, 5)) {
               String count = token.substring(5);
               if (count.isEmpty() && i + 1 < tokens.size()) {
                  count = (String)tokens.get(++i);
               }

               Integer ticks = delayTicks(count);
               if (ticks == null) {
                  Chat.send("p3: delay needs a number of ticks from 0 to 200, like delay 5");
                  return false;
               }

               ring.delay(ticks);
            } else {
               P3Gate$Kind kind = P3Gate.kindOf(token);
               if (kind == P3Gate$Kind.MSG) {
                  if (i + 1 >= tokens.size() || ((String)tokens.get(i + 1)).isEmpty()) {
                     Chat.send("p3: msg needs a phrase to wait for, like msg \"go!\"");
                     return false;
                  }

                  ring.gate(new P3Gate(P3Gate$Kind.MSG, (String)tokens.get(++i)));
               } else if (kind != null) {
                  ring.gate(P3Gate.of(kind));
               } else if (!size(ring, token)) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   private static Integer delayTicks(String count) {
      String number = !count.endsWith("t") && !count.endsWith("T") ? count : count.substring(0, count.length() - 1);

      try {
         int ticks = Integer.parseInt(number);
         return ticks >= 0 && ticks <= 200 ? ticks : null;
      } catch (NumberFormatException var3) {
         return null;
      }
   }

   private static boolean size(P3Ring ring, String token) {
      String text = token.toLowerCase(Locale.ROOT);
      char axis = text.charAt(0);
      boolean height = axis == 'h';
      String number = axis != 'r' && axis != 'h' ? text : text.substring(1);

      try {
         double value = Double.parseDouble(number);
         if (height) {
            ring.height(value);
         } else {
            ring.radius(value);
         }

         return true;
      } catch (NumberFormatException var8) {
         if (text.equals("until")) {
            Chat.send("p3: only a freeze or a stop can use until. For other rings use a gate instead, like .p3 add walk click");
            return false;
         } else {
            Chat.send(
               "p3: don't know the option "
                  + quote(token)
                  + ". Try a radius like 1, or h2, click, rclick, termstart, termend, onground, velo, msg \"go!\", delay 5"
            );
            return false;
         }
      }
   }

   static List<String> tokens(String text) {
      List<String> out = new ArrayList();
      StringBuilder current = new StringBuilder();
      boolean quoted = false;
      boolean started = false;

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c != '"' && c != 8220 && c != 8221) {
            if (quoted || !Character.isWhitespace(c)) {
               current.append(c);
               started = true;
            } else if (started || !current.isEmpty()) {
               out.add(current.toString());
               current.setLength(0);
               started = false;
            }
         } else {
            if (!quoted && !current.isEmpty()) {
               out.add(current.toString());
               current.setLength(0);
            }

            quoted = !quoted;
            started = true;
         }
      }

      if (started || !current.isEmpty()) {
         out.add(current.toString());
      }

      return out;
   }

   private static String quote(String text) {
      return "\"" + text + "\"";
   }

   private static AutoP3Module armed() {
      AutoP3Module module = AutoP3Module.I;
      if (module == null) {
         Chat.send("p3: the Auto P3 module is missing");
         return null;
      } else {
         module.load();
         if (!module.isEnabled()) {
            module.setEnabled(true);
         }

         return module;
      }
   }

   private static LocalPlayer self() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         return minecraft.player;
      } else {
         Chat.send("p3: not in a world");
         return null;
      }
   }

   private static P3Ring target(AutoP3Module module, LocalPlayer player) {
      if (module.book().selected() == null) {
         Chat.send("p3: no profile selected, make one with ,p3 profile create <name>");
         return null;
      } else {
         P3Ring here = module.book().at(player.position());
         if (here == null) {
            Chat.send("p3: you are not standing in a ring");
         }

         return here;
      }
   }

   private static P3Ring made(AutoP3Module module, LocalPlayer player, P3Action action, String opts) {
      return madeWith(module, player, action, opts == null ? List.of() : tokens(opts));
   }

   private static P3Ring madeWith(AutoP3Module module, LocalPlayer player, P3Action action, List<String> tokens) {
      if (module.book().selected() == null) {
         Chat.send("p3: no profile selected, make one with ,p3 profile create <name>");
         return null;
      } else {
         P3Ring ring = new P3Ring(player.position(), action);
         return applyTokens(ring, tokens) ? ring : null;
      }
   }

   private static void placed(AutoP3Module module, P3Ring ring) {
      Chat.send("p3: #" + module.book().numberOf(ring) + " " + ring.label());
      Logger.info("p3 ring placed, number=" + module.book().numberOf(ring) + " at=" + ring.where());
   }

   private static int place(Function<LocalPlayer, P3Action> build, String opts) {
      return placeWith(build, opts == null ? List.of() : tokens(opts));
   }

   private static int placeWith(Function<LocalPlayer, P3Action> build, List<String> tokens) {
      AutoP3Module module = armed();
      LocalPlayer player = self();
      if (module != null && player != null) {
         P3Ring ring = madeWith(module, player, (P3Action)build.apply(player), tokens);
         if (ring == null) {
            return 0;
         } else {
            module.book().snapshot();
            module.book().add(ring);
            module.save();
            placed(module, ring);
            return 1;
         }
      } else {
         return 0;
      }
   }

   private static int toggle(String input) {
      ModuleTail target = moduleTail(input);
      if (target == null) {
         Chat.send("p3: no module called " + quote(input.trim()));
         return 0;
      } else {
         String options = target.options();
         boolean on = true;
         if (options != null && !options.isBlank()) {
            String[] parts = options.split("\\s+", 2);
            if (parts[0].equalsIgnoreCase("on") || parts[0].equalsIgnoreCase("off")) {
               on = parts[0].equalsIgnoreCase("on");
               options = parts.length > 1 ? parts[1] : null;
            }
         }

         boolean wanted = on;
         return place(player -> new P3Action$Toggle(target.module().name(), wanted), options);
      }
   }

   private static int blink(int ticks, String opts) {
      AutoP3Module module = armed();
      LocalPlayer player = self();
      if (module != null && player != null) {
         P3Ring ring = made(module, player, new P3Action$Blink(ticks, List.of()), opts);
         if (ring == null) {
            return 0;
         } else {
            module.book().snapshot();
            module.book().add(ring);
            if (ticks > 7) {
               Chat.send("p3: blinks longer than 7 haven't been tested, use this one at your own risk");
            }

            if (P3Editor.on()) {
               P3Blink.armRecording(ring, ticks);
               module.save();
               placed(module, ring);
               Chat.send("  Recording starts when you leave edit mode (,p3 em).");
               return 1;
            } else {
               P3Blink.startRecording(ring, ticks);
               module.save();
               placed(module, ring);
               Chat.send("Recording blink. Run the path.");
               return 1;
            }
         }
      } else {
         return 0;
      }
   }

   private static int align(String opts) {
      List<String> tokens = (List<String>)(opts == null ? new ArrayList() : tokens(opts));
      boolean instant = tokens.removeIf(token -> token.equalsIgnoreCase("instant"));
      return placeWith(player -> new P3Action$Align(instant), tokens);
   }

   private static int walk(String opts) {
      List<String> tokens = (List<String>)(opts == null ? new ArrayList() : tokens(opts));
      Word strafe = either(tokens, "45s", "n45", "a walk ring either strafes or it doesn't, not both");
      Word fix = either(tokens, "rf", "nrf", "a walk ring either has rotation fix or it doesn't, not both");
      return !strafe.conflict() && !fix.conflict()
         ? placeWith(player -> new P3Action$Walk(player.getYRot(), player.getXRot(), fix.value(), strafe.value()), tokens)
         : 0;
   }

   private static int bonzo(String opts) {
      List<String> tokens = (List<String>)(opts == null ? new ArrayList() : tokens(opts));
      Word fix = either(tokens, "bf", "nbf", "a bonzo ring either has bonzo fix or it doesn't, not both");
      return fix.conflict()
         ? 0
         : placeWith(player -> new P3Action$Bonzo(Mth.wrapDegrees(player.getYRot()), Mth.clamp(player.getXRot(), -90.0F, 90.0F), fix.value()), tokens);
   }

   private static Word either(List<String> tokens, String on, String off, String conflict) {
      boolean yes = tokens.removeIf(token -> token.equalsIgnoreCase(on));
      boolean no = tokens.removeIf(token -> token.equalsIgnoreCase(off));
      if (yes && no) {
         Chat.send("p3: " + conflict);
         return new Word(null, true);
      } else {
         return new Word(yes ? Boolean.TRUE : (no ? Boolean.FALSE : null), false);
      }
   }

   private static int look(String opts) {
      List<String> tokens = (List<String>)(opts == null ? new ArrayList() : tokens(opts));
      boolean server = tokens.removeIf(token -> token.equalsIgnoreCase("server"));
      boolean client = tokens.removeIf(token -> token.equalsIgnoreCase("client"));
      if (server && client) {
         Chat.send("p3: a look ring is either server or client, not both");
         return 0;
      } else {
         return placeWith(player -> new P3Action$Look(Mth.wrapDegrees(player.getYRot()), Mth.clamp(player.getXRot(), -90.0F, 90.0F), server), tokens);
      }
   }

   private static int stop(String opts) {
      List<String> tokens = (List<String>)(opts == null ? new ArrayList() : tokens(opts));
      boolean letGo = tokens.removeIf(token -> token.equalsIgnoreCase("release"));
      Until until = takeUntil(tokens);
      if (until.problem() != null) {
         Chat.send("p3: " + until.problem());
         return 0;
      } else if (letGo) {
         if (until.gate() != null) {
            Chat.send("p3: stop release lets go straight away, so it can't wait for until");
            return 0;
         } else {
            return placeWith(player -> new P3Action$Stop(true), tokens);
         }
      } else if (until.gate() == null) {
         return placeWith(player -> new P3Action$Stop(), tokens);
      } else {
         P3Gate release = until.gate();
         Chat.send("p3: a stop with until is a freeze, placing freeze until " + release.describe());
         return placeWith(player -> new P3Action$Freeze(0, release), tokens);
      }
   }

   private static int freeze(int ticks, String opts) {
      List<String> tokens = (List<String>)(opts == null ? new ArrayList() : tokens(opts));
      Until until = takeUntil(tokens);
      if (until.problem() != null) {
         Chat.send("p3: " + until.problem());
         return 0;
      } else if (ticks <= 0 && until.gate() == null) {
         Chat.send("p3: a freeze needs to know when to let go. Try freeze 20 (ticks), freeze until click, or both: freeze 40 until click");
         return 0;
      } else {
         P3Gate release = until.gate();
         return placeWith(player -> new P3Action$Freeze(ticks, release), tokens);
      }
   }

   static Until takeUntil(List<String> tokens) {
      P3Gate found = null;

      for (int i = 0; i < tokens.size(); i++) {
         String token = (String)tokens.get(i);
         if (!token.equalsIgnoreCase("until")) {
            if (P3Gate.kindOf(token) == P3Gate$Kind.MSG) {
               i++;
            }
         } else {
            if (found != null) {
               return new Until(null, "a freeze can only have one until, use gates for the rest");
            }

            if (i + 1 >= tokens.size() || ((String)tokens.get(i + 1)).isEmpty()) {
               return new Until(null, "until needs something to wait for, like until click, until termend or until msg \"go!\"");
            }

            String word = (String)tokens.get(i + 1);
            P3Gate$Kind kind = P3Gate.kindOf(word);
            if (kind == null) {
               return new Until(
                  null, "don't know until " + quote(word) + ". Try click (left), rclick (right), anyclick, termstart, termend, onground, velo, msg \"go!\""
               );
            }

            int used = 2;
            if (kind == P3Gate$Kind.MSG) {
               if (i + 2 >= tokens.size() || ((String)tokens.get(i + 2)).isEmpty()) {
                  return new Until(null, "until msg needs a phrase, like until msg \"go!\"");
               }

               found = new P3Gate(kind, (String)tokens.get(i + 2));
               used = 3;
            } else {
               found = P3Gate.of(kind);
            }

            for (int taken = 0; taken < used; taken++) {
               tokens.remove(i);
            }

            i--;
         }
      }

      return new Until(found, null);
   }

   private static int command(String text) {
      String[] split = splitCommand(text);
      String line = split[0].strip();
      if (!line.isEmpty() && !line.equals("/")) {
         if (!line.startsWith("/") && CommandHandler.prefixOf(line) == null) {
            line = RouteDispatch.prefix() + line;
         }

         String stored = line;
         return place(player -> new P3Action$Command(stored), split[1]);
      } else {
         Chat.send("p3: a command ring needs a command, like ,p3 add command \".p3 add blink 20\"");
         return 0;
      }
   }

   static String[] splitCommand(String text) {
      String trimmed = text == null ? "" : text.strip();
      if (!trimmed.isEmpty() && isQuote(trimmed.charAt(0))) {
         for (int i = 1; i < trimmed.length(); i++) {
            if (isQuote(trimmed.charAt(i)) && (i + 1 == trimmed.length() || Character.isWhitespace(trimmed.charAt(i + 1)))) {
               String rest = trimmed.substring(i + 1).strip();
               return new String[]{trimmed.substring(1, i), rest.isEmpty() ? null : rest};
            }
         }

         return new String[]{trimmed.substring(1), null};
      } else {
         return new String[]{trimmed, null};
      }
   }

   private static boolean isQuote(char c) {
      return c == '"' || c == 8220 || c == 8221;
   }

   private static int timer(int cap, String opts) {
      int placed = place(player -> new P3Action$Timer(cap), opts);
      Config config = TimerModule.ringConfig();
      if (placed != 0 && config != null) {
         Chat.send("p3: the timer ring uses Timer's settings, and Timer itself needn't be on.");
         Logger.info(
            String.format(
               Locale.ROOT, "p3 timer ring placed, bank_ms=%.0f charge=%.2f spend=%.1f", config.ceilingMs(), config.chargeRate(), config.multiplier()
            )
         );
      }

      return placed;
   }

   private static int leap(String target, String opts) {
      String word = target.trim();
      if (word.isEmpty()) {
         Chat.send("p3: leap needs someone to leap to: mage, bers, archer, healer, tank, or a name");
         return 0;
      } else {
         Named named = (Named)LeapTarget.named(word);
         DungeonTeam$DungeonClass clazz = named.clazz();
         Chat.send("p3: leap to " + (clazz == null ? "the player \"" + word + "\"" : "the " + clazz.name().toLowerCase(Locale.ROOT)));
         return place(player -> new P3Action$Leap(word), opts);
      }
   }

   private static int block(String opts) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = self();
      if (player != null && minecraft.level != null) {
         if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
            ItemStack held = player.getMainHandItem();
            if (held.getItem() instanceof BlockItem blockItem) {
               BlockPos var11 = hit.getBlockPos();
               Direction face = hit.getDirection();
               if (blockItem.getBlock().defaultBlockState().getCollisionShape(minecraft.level, var11.relative(face)).isEmpty()) {
                  Chat.send("p3: you can't stand on " + held.getHoverName().getString() + ", hold a solid block");
                  return 0;
               } else {
                  String id = ItemTags.skyblockId(held);
                  String item = id.isEmpty() ? held.getHoverName().getString() : id;
                  return place(ignored -> new P3Action$Block(var11, face, item), opts);
               }
            } else {
               Chat.send("p3: hold the block you want the ring to place");
               return 0;
            }
         } else {
            Chat.send("p3: look at the block you want to place against, then add it again");
            return 0;
         }
      } else {
         return 0;
      }
   }

   private static int keybind(String key, boolean hold, String opts) {
      if (P3Keys.resolve(key) == null) {
         Chat.send("p3: \"" + key + "\" isn't a key, try r, space, lshift or mouse2");
         return 0;
      } else {
         return place(player -> new P3Action$Key(key, hold), opts);
      }
   }

   private static int resize(double blocks, boolean radius) {
      AutoP3Module module = armed();
      LocalPlayer player = self();
      if (module != null && player != null) {
         P3Ring ring = target(module, player);
         if (ring == null) {
            return 0;
         } else {
            module.book().snapshot();
            if (radius) {
               ring.radius(blocks);
            } else {
               ring.height(blocks);
            }

            module.save();
            Chat.send("p3: #" + module.book().numberOf(ring) + " is now radius " + ring.radius() + ", height " + ring.height());
            return 1;
         }
      } else {
         return 0;
      }
   }

   private static int gate(String opts) {
      AutoP3Module module = armed();
      LocalPlayer player = self();
      if (module != null && player != null) {
         P3Ring ring = target(module, player);
         if (ring == null) {
            return 0;
         } else {
            module.book().snapshot();
            if (!applyOptions(ring, opts)) {
               return 0;
            } else {
               ring.rearm();
               module.save();
               Chat.send("p3: #" + module.book().numberOf(ring) + " " + ring.describe());
               return 1;
            }
         }
      } else {
         return 0;
      }
   }

   private static int snap() {
      AutoP3Module module = armed();
      LocalPlayer player = self();
      if (module != null && player != null) {
         P3Ring ring = target(module, player);
         if (ring == null) {
            return 0;
         } else {
            module.book().snapshot();
            ring.centre(new Vec3(Mth.floor(ring.centre().x) + 0.5, ring.centre().y, Mth.floor(ring.centre().z) + 0.5));
            module.save();
            Chat.send("p3: #" + module.book().numberOf(ring) + " centred on its block");
            Logger.info("p3 ring snapped, number=" + module.book().numberOf(ring) + " at=" + ring.where());
            return 1;
         }
      } else {
         return 0;
      }
   }

   private static int center() {
      LocalPlayer player = self();
      if (player == null) {
         return 0;
      } else {
         AlignModule align = AlignModule.I;
         if (align == null) {
            Chat.send("p3: the Align module is missing");
            return 0;
         } else if (!player.onGround()) {
            Chat.send("p3: stand on the ground to center");
            return 0;
         } else {
            AutoP3Module module = AutoP3Module.I;
            if (!align.isEnabled()
               && !P3Align.busy()
               && !P3Align.settling()
               && !P3Walk.holding()
               && !Blink.active()
               && (module == null || !module.isEnabled() || !module.runner().busy())) {
               double[] spot = centerTarget(player.getX(), player.getZ());
               float before = player.getYRot();
               RotationUtils.faceYaw(player, Math.round(before / 45.0F) * 45.0F);
               player.yRotO = player.yRotO + (player.getYRot() - before);
               align.engageAt(spot[0], spot[1]);
               Logger.info(
                  String.format(
                     Locale.ROOT,
                     "p3 center, from=%.3f/%.3f target=%.1f/%.1f yaw=%.1f->%.1f",
                     player.getX(),
                     player.getZ(),
                     spot[0],
                     spot[1],
                     before,
                     player.getYRot()
                  )
               );
               return 1;
            } else {
               Chat.send("p3: you're already being moved, center again once it stops");
               return 0;
            }
         }
      }
   }

   static double[] centerTarget(double x, double z) {
      double middleX = Math.floor(x) + 0.5;
      double middleZ = Math.floor(z) + 0.5;
      double cornerX = Math.round(x);
      double cornerZ = Math.round(z);
      return Math.hypot(x - cornerX, z - cornerZ) < Math.hypot(x - middleX, z - middleZ) ? new double[]{cornerX, cornerZ} : new double[]{middleX, middleZ};
   }

   private static int editMode() {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else {
         module.runner().reset();
         if (!P3Editor.toggle()) {
            Chat.send("edit mode off. Rings fire again, and all of them are re-armed.");
            dropOrphanedBlink(module);
            int armed = P3Blink.startArmed();
            if (armed > 0) {
               Chat.send("Recording blink. Run the path.");
            } else if (P3Blink.armed()) {
               Chat.send("p3: the blink's ring is gone, nothing to record");
               P3Blink.cancelArmed();
            }

            return 1;
         } else {
            Chat.send("edit mode on. No ring will fire.");
            Chat.send("  walk the route and add, resize, edit or remove rings like normal.");
            Chat.send("  ,p3 em again to turn it off.");
            if (module.book().selected() == null) {
               Chat.send("  you don't have a profile yet, make one with ,p3 profile create <name>.");
            }

            if (P3Blink.armed()) {
               Chat.send("  a blink is still waiting and will start recording when you leave.");
            }

            return 1;
         }
      }
   }

   private static int list() {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else {
         List<P3Ring> rings = module.book().rings();
         if (rings.isEmpty()) {
            Chat.send(
               "p3: no rings in " + (module.book().selected() == null ? "any profile, make one with ,p3 profile create <name>" : module.book().selected())
            );
            return 1;
         } else {
            Chat.send("p3: " + rings.size() + " ring(s) in " + module.book().selected() + ":");

            for (int i = 0; i < rings.size(); i++) {
               P3Ring ring = (P3Ring)rings.get(i);
               Chat.send(
                  "  "
                     + (i + 1)
                     + ". "
                     + ring.describe()
                     + " at "
                     + ring.where()
                     + (ring == module.runner().current() ? " (running)" : (ring.activated() ? " (fired)" : (ring.pending() ? " (waiting)" : "")))
               );
            }

            return 1;
         }
      }
   }

   private static P3Ring named(AutoP3Module module, LocalPlayer player, String which, String verb) {
      if (module.book().selected() == null) {
         Chat.send("p3: no profile selected, make one with ,p3 profile create <name>");
         return null;
      } else {
         List<P3Ring> rings = module.book().rings();
         if (rings.isEmpty()) {
            Chat.send("p3: there are no rings in " + module.book().selected());
            return null;
         } else if (which != null && !which.isBlank()) {
            String word = which.trim().toLowerCase(Locale.ROOT);
            if (word.chars().allMatch(Character::isDigit)) {
               int number;
               try {
                  number = Integer.parseInt(word);
               } catch (NumberFormatException var14) {
                  number = 0;
               }

               P3Ring ring = module.book().numbered(number);
               if (ring == null) {
                  Chat.send("p3: no ring #" + word + ", " + module.book().selected() + " only has " + rings.size());
               }

               return ring;
            } else {
               Class<? extends P3Action> kind = (Class<? extends P3Action>)RING_TYPE_NAMES.get(word);
               if (kind == null) {
                  Chat.send("p3: " + verb + " what? Give a ring number, or one of " + String.join(", ", new TreeSet(RING_TYPE_NAMES.keySet())));
                  return null;
               } else {
                  P3Ring found = null;
                  double best = Double.MAX_VALUE;

                  for (P3Ring ring : rings) {
                     if (kind.isInstance(ring.action())) {
                        double away = ring.centre().distanceToSqr(player.position());
                        if (away < best) {
                           best = away;
                           found = ring;
                        }
                     }
                  }

                  if (found == null) {
                     Chat.send("p3: no " + word + " ring in " + module.book().selected());
                  }

                  return found;
               }
            }
         } else {
            return module.book().nearest(player.position());
         }
      }
   }

   private static int remove(String which) {
      AutoP3Module module = armed();
      LocalPlayer player = self();
      if (module != null && player != null) {
         P3Ring ring = named(module, player, which, "remove");
         if (ring == null) {
            return 0;
         } else {
            int number = module.book().numberOf(ring);
            double away = Math.sqrt(ring.centre().distanceToSqr(player.position()));
            module.book().snapshot();
            if (ring.action() instanceof P3Action$Blink) {
               if (P3Blink.isRecordingRing(ring)) {
                  P3Blink.stopRecording(true);
               }

               if (P3Blink.isArmedRing(ring)) {
                  P3Blink.cancelArmed();
                  Chat.send("p3: the armed blink went with it");
               }
            }

            P3EditOverlay.ringRemoved(ring);
            module.book().remove(ring);
            module.save();
            Chat.send("p3: removed #" + number + " " + ring.label());
            Logger.info(String.format(Locale.ROOT, "p3 ring removed, number=%d at=%s away=%.1f", number, ring.where(), away));
            return 1;
         }
      } else {
         return 0;
      }
   }

   private static int edit(String which) {
      AutoP3Module module = armed();
      LocalPlayer player = self();
      if (module != null && player != null) {
         P3Ring ring = named(module, player, which, "edit");
         if (ring == null) {
            return 0;
         } else {
            P3EditOverlay.open(module, ring);
            Chat.send("p3: editing #" + module.book().numberOf(ring) + " " + ring.label() + " (Esc closes it)");
            return 1;
         }
      } else {
         return 0;
      }
   }

   private static int clear() {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else {
         int had = module.book().rings().size();
         module.book().snapshot();
         module.book().clear();
         dropOrphanedBlink(module);
         module.save();
         Chat.send("p3: cleared " + had + " ring(s) from " + module.book().selected());
         return 1;
      }
   }

   private static int reset() {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else {
         module.runner().reset();
         Chat.send("p3: every ring re-armed");
         return 1;
      }
   }

   private static int status() {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else {
         String held = module.runner().holders();
         Chat.send(held == null ? "p3: nothing is holding you" : "p3: held by " + held + ". Your force run key lets you go");
         if (P3Blink.recording()) {
            Chat.send("p3: recording a blink, " + P3Blink.recordedSoFar() + "/" + P3Blink.recordingWanted() + " tick(s)");
         }

         if (P3Blink.armed()) {
            Chat.send("p3: a blink is waiting, it starts recording when you leave edit mode");
         }

         int armed = 0;

         for (P3Ring ring : module.book().rings()) {
            if (!ring.activated()) {
               armed++;
            }
         }

         if (P3Editor.on()) {
            Chat.send("p3: edit mode is on, no ring will fire. ,p3 em to turn it off.");
         }

         Chat.send(
            "p3: profile "
               + module.book().selected()
               + ", "
               + armed
               + "/"
               + module.book().rings().size()
               + " ring(s) armed"
               + (module.runner().busy() ? ", running" : "")
         );
         return 1;
      }
   }

   private static void dropOrphanedBlink(AutoP3Module module) {
      List<P3Ring> rings = module.book().rings();
      if (P3Blink.recording() && rings.stream().noneMatch(P3Blink::isRecordingRing)) {
         P3Blink.stopRecording(true);
      }

      if (P3Blink.armed() && rings.stream().noneMatch(P3Blink::isArmedRing)) {
         P3Blink.cancelArmed();
         Chat.send("p3: the blink's ring is gone, nothing to record");
      }
   }

   private static int undo(boolean back) {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else {
         boolean moved = back ? module.book().undo() : module.book().redo();
         if (!moved) {
            Chat.send("p3: nothing to " + (back ? "undo" : "redo"));
            return 0;
         } else {
            dropOrphanedBlink(module);
            module.save();
            Chat.send("p3: " + (back ? "undid it" : "redid it"));
            return 1;
         }
      }
   }

   private static int profiles() {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else {
         List<String> names = module.book().profiles();
         if (names.isEmpty()) {
            Chat.send("p3: no profiles yet, make one with ,p3 profile create <name>");
            return 1;
         } else {
            Chat.send("p3: " + String.join(", ", names) + " (on: " + module.book().selected() + ")");
            return 1;
         }
      }
   }

   private static int importRsa(String profile, String pathText) {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else if (module.book().has(profile)) {
         Chat.send("p3: a profile called \"" + profile + "\" already exists");
         return 0;
      } else {
         String entered = pathText.strip();
         if (entered.length() >= 2 && isQuote(entered.charAt(0)) && isQuote(entered.charAt(entered.length() - 1))) {
            entered = entered.substring(1, entered.length() - 1);
         }

         Result converted;
         try {
            Path supplied = Path.of(entered);
            Path file = supplied.isAbsolute() ? supplied.normalize() : Minecraft.getInstance().gameDirectory.toPath().resolve(supplied).normalize();
            if (!Files.isRegularFile(file, new LinkOption[0])) {
               Chat.send("p3: no route file found at " + file);
               return 0;
            }

            converted = RsaP3Converter.convert(Files.readString(file), RouteDispatch.prefix());
         } catch (InvalidPathException var8) {
            Chat.send("p3: that route path is invalid: " + var8.getInput());
            return 0;
         } catch (IllegalArgumentException var9) {
            Chat.send("p3: RSA import stopped: " + var9.getMessage());
            return 0;
         } catch (Exception var10) {
            Chat.send("p3: could not read that route file");
            Logger.error("p3 rsa import unreadable, error=" + var10);
            return 0;
         }

         String previous = module.book().selected();
         if (!module.book().create(profile)) {
            Chat.send("p3: could not create profile \"" + profile + "\"");
            return 0;
         } else {
            for (P3Ring ring : converted.rings()) {
               module.book().add(ring);
            }

            if (!module.save()) {
               module.book().delete(profile);
               if (previous != null) {
                  module.book().select(previous);
               }

               module.save();
               Chat.send("p3: couldn't save the imported profile");
               return 0;
            } else {
               module.runner().reset();
               Chat.send("p3: imported " + converted.sourceRings() + " RSA entries as " + converted.rings().size() + " rings into " + module.book().selected());

               for (String note : converted.notes()) {
                  Chat.send("  " + note);
               }

               return 1;
            }
         }
      }
   }

   private static int createProfile(String name) {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else if (!module.book().create(name)) {
         Chat.send("p3: \"" + name + "\" already exists");
         return 0;
      } else {
         module.save();
         Chat.send("p3: created and loaded " + name);
         return 1;
      }
   }

   private static int setup(String name) {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else if (WaypointStore.sanitise(name) == null) {
         Chat.send("p3: \"" + name + "\" can't be a Dungeon Breaker profile name.");
         return 0;
      } else {
         boolean p3Made = module.book().create(name);
         if (!p3Made) {
            module.book().select(name);
         }

         String db = WaypointStore.resolve(name);
         boolean dbMade = db == null;
         if (dbMade) {
            if (!WaypointStore.createProfile(name)) {
               Chat.send("p3: couldn't make the Dungeon Breaker profile \"" + name + "\".");
               return 0;
            }

            db = WaypointStore.resolve(name);
         }

         module.book().assignDungeonBreakerProfile(name, db);
         module.save();
         if (DungeonBreakerAuraModule.I != null) {
            DungeonBreakerAuraModule.I.loadBossProfile(db);
         }

         Chat.send(
            "p3: "
               + (p3Made ? "made" : "loaded")
               + " "
               + name
               + " and "
               + (dbMade ? "made" : "loaded")
               + " Dungeon Breaker profile \""
               + db
               + "\". They load together with ,p3 profile load "
               + name
               + "."
         );
         return 1;
      }
   }

   private static int deleteProfile(String name) {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else if (!module.book().delete(name)) {
         Chat.send("p3: no profile called \"" + name + "\"");
         return 0;
      } else {
         module.save();
         Chat.send("p3: deleted " + name);
         return 1;
      }
   }

   private static int selectProfile(String name) {
      AutoP3Module module = armed();
      if (module == null) {
         return 0;
      } else if (!module.book().select(name)) {
         Chat.send("p3: no profile called \"" + name + "\"");
         return 0;
      } else {
         String dbProfile = module.book().dungeonBreakerProfile(name);
         if (dbProfile != null) {
            if (WaypointStore.resolve(dbProfile) != null && DungeonBreakerAuraModule.I != null) {
               DungeonBreakerAuraModule.I.loadBossProfile(dbProfile);
            } else {
               Chat.send("p3: couldn't find the Dungeon Breaker profile \"" + dbProfile + "\", so Dungeon Breaker wasn't switched.");
            }
         }

         module.save();
         Chat.send("p3: loaded " + name + ", " + module.book().rings().size() + " ring(s)");
         return 1;
      }
   }

   private static void help() {
      Chat.send("p3: add walk|stop|jump|edge|align: places a ring where you're standing");
      Chat.send(
         "  add freeze <ticks> | until <gate>: stops you until it lets go, like freeze 20, freeze until click, or freeze 40 until click (whichever comes first)"
      );
      Chat.send("    a freeze tells you in chat what lets it go, and gives up after a minute anyway");
      Chat.send("    until click is left click, until rclick is right click, until anyclick is either");
      Chat.send("    a stop can take an until too, it just gets placed as a freeze");
      Chat.send("  add walk 45s / n45: runs diagonally (about 2% faster) or straight, whatever 45 Strafe is set to");
      Chat.send("  add walk rf / nrf: cancels the slide when it turns you, or leaves it, whatever Rotation Fix is set to");
      Chat.send("  add stop release: lets go of every movement key, in the air or on the ground, without braking");
      Chat.send("  add align instant: lines you up in one tick instead of three, if you've been standing still");
      Chat.send("  add look: turns you to where you're looking now");
      Chat.send("  add look server: faces there for the server only, your screen doesn't turn");
      Chat.send("  add look client: the same as add look, your screen turns too");
      Chat.send("  add boom: throws a Superboom / InfiniBoom where you're looking now, while running");
      Chat.send("  add bonzo: fires a Bonzo's Staff where you're looking now; with Bonzo Fix it stops you and waits for the launch (bf / nbf choose per ring)");
      Chat.send(
         "  add block: hold a block and look where it goes, it places it there when you cross (Hypixel removes it again about a ping later, so it's for a quick step or jump)"
      );
      Chat.send("  add blink <n>: then run the path, it says Blink recorded once it has n ticks");
      Chat.send("  add chat <text>: says the text in chat (start it with / or a client prefix to run a command)");
      Chat.send("  add command <line>: runs it like you typed it, ,p3 add command \".p3 add blink 20\" (quote it to put a size or gates after it)");
      Chat.send("  add keybind <key> tap|hold");
      Chat.send("  add timer [cap]: holds Timer's boost until the precharge runs out");
      Chat.send("  add stopwatch start|stop: times how long you take between the two rings");
      Chat.send("  add stopwatch stop proper: stops the time once you're standing fully still");
      Chat.send("  add toggle <module> on|off: turns a module on or off as you cross");
      Chat.send("  add toggle <module> [on|off]: turns a module on or off (on by default)");
      Chat.send("  add leap <who>: Spirit Leaps to mage, bers, archer, healer, tank, a letter, or a name");
      Chat.send("  any add can take a size and gates after it, like ,p3 add walk 1 onground");
      Chat.send("    size: a plain number is the radius, h2 is the height");
      Chat.send("    gates only hold that ring. Rings on the same spot fire in the order you placed them:");
      Chat.send("      click: you left click while it waits (rclick for right, anyclick for either)");
      Chat.send("      termstart: a terminal is open (for a walk you were already doing, with Inventory Walk)");
      Chat.send("      termend: a terminal just closed (for a blink, a use, a key or a new walk)");
      Chat.send("      onground: you landed, if you went over it in the air");
      Chat.send("      deathtick: Goldor only, fires on his next death tick after you cross it (waits during Maxor)");
      Chat.send("      velo: the server throws you (a lava bounce, an explosion, a hit), for freeze until velo");
      Chat.send("      msg \"go!\": a chat message has that phrase in it");
      Chat.send("    delay <ticks>: waits that long before doing it, like ,p3 add walk delay 5 (counted from when its gates let it go)");
      Chat.send("    ,p3 add align then ,p3 add walk click = two rings: align now, walk when you click");
      Chat.send("  gate <gates>: changes the gates on the ring you're in (the newest one), gate none clears them and the delay");
      Chat.send("  radius <r> | height <h> | snap: edits the ring you're in (the shape is a module setting)");
      Chat.send("  edit [#|type]: opens a panel to change anything about a ring, Esc closes it");
      Chat.send("  Force run: the key in the module (left click by default), fires the ring you're standing in right away and lets a freeze or stop go early");
      Chat.send(
         "  remove [#|type]: removes the nearest ring, the ring with that number, or the nearest of that type (walk|stop|freeze|jump|edge|align|blink|look|boom|bonzo|block|chat|command|keybind|timer|stopwatch|toggle|leap)"
      );
      Chat.send("  em: edit mode, walk the route without any rings firing");
      Chat.send(
         "  center: moves you to the middle of your block, or the corner of four blocks if that's nearer, and turns you to face straight or at 45 degrees"
      );
      Chat.send("  list | clear | reset | status | undo | redo");
      Chat.send("  import rsa <profile> <file>: turns an RSA AutoP3 JSON file into a profile");
      Chat.send("  profile create <name> | load <name> | delete <name> | list");
      Chat.send("  setup <name>: an Auto P3 and a Dungeon Breaker profile of that name, loading together");
   }
}
