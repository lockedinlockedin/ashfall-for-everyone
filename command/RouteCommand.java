package com.notmeower.client.command;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.autoroute.Chains;
import com.notmeower.client.autoroute.PathPreview;
import com.notmeower.client.autoroute.WithoutBlocks;
import com.notmeower.client.autoroute.api.Step;
import com.notmeower.client.autoroute.ring.PlacedRing;
import com.notmeower.client.autoroute.route.RouteEditor;
import com.notmeower.client.autoroute.route.RouteStore;
import com.notmeower.client.autoroute.steps.BatZap;
import com.notmeower.client.autoroute.steps.BreakAction$Boom;
import com.notmeower.client.autoroute.steps.BreakAction$Destroy;
import com.notmeower.client.autoroute.steps.EtherwarpAction;
import com.notmeower.client.autoroute.steps.MessageAction;
import com.notmeower.client.autoroute.steps.RotateAction;
import com.notmeower.client.autoroute.steps.SecretAuraAction;
import com.notmeower.client.autoroute.steps.UseItemAction;
import com.notmeower.client.autoroute.steps.WaitBat;
import com.notmeower.client.autoroute.steps.WaitInteract;
import com.notmeower.client.autoroute.steps.WaitMessage;
import com.notmeower.client.autoroute.steps.WaitPickUp;
import com.notmeower.client.autoroute.steps.WaitSecrets;
import com.notmeower.client.autoroute.steps.WaitTicks;
import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.EtherwarpHandler;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.WorldWarps;
import com.notmeower.client.etherpath.WorldWarps.Plan;
import com.notmeower.client.etherpath.graph.EtherGeometry;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.LevelView;
import com.notmeower.client.gui.Guide$Entry;
import com.notmeower.client.gui.Guide$Topic;
import com.notmeower.client.gui.GuideScreen;
import com.notmeower.client.gui.RouteEditScreen;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.impl.modules.movement.EtherwarpModule;
import com.notmeower.client.impl.utils.Secrets;
import com.notmeower.client.impl.utils.SilentAim;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class RouteCommand implements Command {
   private static String config;
   public static final List<Guide$Topic> TOPICS = List.of(
      new Guide$Topic(
         "start",
         "your first route, from nothing",
         List.of(
            new Guide$Entry(
               ".ar profile create <name>",
               "A profile holds as many rings as you like.",
               List.of(
                  "Pick a name you'll recognise: .ar profile create f7",
                  "It becomes the active one. Only the loaded profile runs.",
                  "It's remembered, so you don't have to pick it again next login."
               )
            ),
            new Guide$Entry(
               ".ar add warp",
               "Records one warp, on the block you stand on.",
               List.of(
                  "Stand where the warp should leave from.",
                  "Look at the block you want to land on, and run it.",
                  "Then walk or warp to that landing and do it again.",
                  "Every warp is its own ring, and the next one sits where the last one lands."
               )
            ),
            new Guide$Entry(
               "(nothing)",
               "There's no 'finish the route' step.",
               List.of(
                  "Rings are independent. The route ends where you stop adding.",
                  "Step on any ring and it runs. The ones after it follow because they sit where it lands you."
               )
            )
         )
      ),
      new Guide$Topic(
         "speed",
         "why one warp per ring isn't slower",
         List.of(
            new Guide$Entry(
               "(automatic)",
               "Warps on back to back landings go off together.",
               List.of(
                  "It follows the saved landings from the ring under you and fires every warp it finds at once.",
                  "So eight rings in a row still go off together.",
                  "Anything that isn't a warp (a wait, a break, a secret) stops the chain there."
               )
            ),
            new Guide$Entry(
               ".ar here",
               "What's on this block, in the order it runs.",
               List.of(
                  "Several rings can share a block: break the wall, then warp through the hole.", ".ar order up|down fixes the order without re-recording."
               )
            )
         )
      ),
      new Guide$Topic(
         "check",
         "finding what is wrong before you run it",
         List.of(
            new Guide$Entry(
               ".ar hops",
               "Every warp ring here, and what's wrong with it.",
               List.of(
                  "can't reach: nothing from that block gets there.",
                  "aim misses: .ar fix can find an aim that works.",
                  "lands X instead of Y: it works, but lands somewhere else now."
               )
            ),
            new Guide$Entry(
               ".ar fix all",
               "Re-aims everything that can be fixed.",
               List.of("Keeps the landing and the order, only the aim changes.", ".ar undo takes the whole thing back.")
            ),
            new Guide$Entry(
               ".ar land",
               "Re-records where the ring under you lands.",
               List.of("For a warp that works but whose saved landing is out of date, like a door that was shut when you recorded it.")
            )
         )
      ),
      new Guide$Topic(
         "fix",
         "editing without re-recording",
         List.of(
            new Guide$Entry(
               ".ar remove",
               "Drops the ring under your feet.",
               List.of(
                  "The newest one on that block first, with the secret wait in front of it. .ar remove all takes every ring on it.", "You can always .ar undo."
               )
            ),
            new Guide$Entry(
               ".ar edit",
               "Edit mode: pick a destroy ring's blocks by clicking.",
               List.of("Stand near the destroy ring, then right-click blocks with the destroy item to add or remove them.")
            ),
            new Guide$Entry(".ar screen", "Every ring in the room, as a list.", List.of("Health, distances, remove and reorder, all in one place.")),
            new Guide$Entry(
               ".ar room insert <profile>",
               "Copies this room from another profile.",
               List.of(
                  "Load the profile to copy into, and stand in the room.",
                  "Everything the other profile has in this room is added, and works whichever way the room is turned.",
                  "You can always .ar undo."
               )
            )
         )
      ),
      new Guide$Topic(
         "run",
         "watching it work",
         List.of(
            new Guide$Entry(".ar status", "What is armed and whether a ring is running.", List.of()),
            new Guide$Entry(
               ".ar force", "Run the ring under you now.", List.of("Rarely needed. A route that stopped picks back up when you stand on any of its rings.")
            )
         )
      )
   );
   private static final SuggestionProvider<FabricClientCommandSource> HELP_TOPICS = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         for (Guide$Topic topic : RouteCommand.TOPICS) {
            builder.suggest(topic.name());
         }

         return builder.buildFuture();
      }
   };
   private static final SuggestionProvider<FabricClientCommandSource> IDS = new SuggestionProvider<FabricClientCommandSource>() {
      public CompletableFuture<Suggestions> getSuggestions(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
         AutoRouteModule module = AutoRouteModule.I;
         if (module != null) {
            module.refresh();
            module.book().ids().forEach(builder::suggest);
         }

         return builder.buildFuture();
      }
   };
   private static final ArgumentType<String> QUOTED_ITEM = new ArgumentType<String>() {
      private static final SimpleCommandExceptionType UNQUOTED = new SimpleCommandExceptionType(
         new LiteralMessage("put the item name in quotes, e.g. .ar add use \"aspect of the void\"")
      );
      private static final SimpleCommandExceptionType EMPTY = new SimpleCommandExceptionType(new LiteralMessage("the item name in quotes is empty"));

      public String parse(StringReader reader) throws CommandSyntaxException {
         if (reader.canRead() && reader.peek() == '"') {
            String item = reader.readQuotedString().strip();
            if (item.isEmpty()) {
               throw EMPTY.createWithContext(reader);
            } else {
               return item;
            }
         } else {
            throw UNQUOTED.createWithContext(reader);
         }
      }

      public Collection<String> getExamples() {
         return List.of("\"aspect of the void\"");
      }
   };
   private static Step gate;
   private static boolean startNext;
   private static final double REMOVE_REACH = 8.0;

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> ar = (LiteralArgumentBuilder<FabricClientCommandSource>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                                                                                          "ar"
                                                                                       )
                                                                                       .executes(context -> help()))
                                                                                    .then(
                                                                                       ((LiteralArgumentBuilder)ClientCommands.literal("help")
                                                                                             .executes(context -> help()))
                                                                                          .then(
                                                                                             ClientCommands.argument("topic", StringArgumentType.word())
                                                                                                .suggests(HELP_TOPICS)
                                                                                                .executes(
                                                                                                   context -> helpTopic(
                                                                                                      StringArgumentType.getString(context, "topic")
                                                                                                   )
                                                                                                )
                                                                                          )
                                                                                    ))
                                                                                 .then(ClientCommands.literal("guide").executes(context -> openGuide())))
                                                                              .then(
                                                                                 ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                                                                                                   "profile"
                                                                                                )
                                                                                                .executes(context -> whichConfig()))
                                                                                             .then(
                                                                                                ClientCommands.literal("create")
                                                                                                   .then(
                                                                                                      ClientCommands.argument("name", StringArgumentType.word())
                                                                                                         .executes(
                                                                                                            context -> createConfig(
                                                                                                               StringArgumentType.getString(context, "name")
                                                                                                            )
                                                                                                         )
                                                                                                   )
                                                                                             ))
                                                                                          .then(
                                                                                             ClientCommands.literal("delete")
                                                                                                .then(
                                                                                                   ClientCommands.argument("name", StringArgumentType.word())
                                                                                                      .suggests(IDS)
                                                                                                      .executes(
                                                                                                         context -> deleteConfig(
                                                                                                            StringArgumentType.getString(context, "name")
                                                                                                         )
                                                                                                      )
                                                                                                )
                                                                                          ))
                                                                                       .then(ClientCommands.literal("list").executes(context -> configs())))
                                                                                    .then(
                                                                                       ClientCommands.literal("load")
                                                                                          .then(
                                                                                             ClientCommands.argument("name", StringArgumentType.word())
                                                                                                .suggests(IDS)
                                                                                                .executes(
                                                                                                   context -> selectConfig(
                                                                                                      StringArgumentType.getString(context, "name")
                                                                                                   )
                                                                                                )
                                                                                          )
                                                                                    )
                                                                              ))
                                                                           .then(
                                                                              ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                                                                                                                           "add"
                                                                                                                        )
                                                                                                                        .then(
                                                                                                                           addition(
                                                                                                                                 "warp", () -> warpHere(false)
                                                                                                                              )
                                                                                                                              .then(
                                                                                                                                 addition(
                                                                                                                                    "los", () -> warpHere(true)
                                                                                                                                 )
                                                                                                                              )
                                                                                                                        ))
                                                                                                                     .then(
                                                                                                                        addition(
                                                                                                                           "destroy", () -> breakHere(false)
                                                                                                                        )
                                                                                                                     ))
                                                                                                                  .then(addition("boom", () -> breakHere(true))))
                                                                                                               .then(
                                                                                                                  addition("secret", RouteCommand::secretHere)
                                                                                                               ))
                                                                                                            .then(addition("look", RouteCommand::lookHere)))
                                                                                                         .then(addition("interact", RouteCommand::interactHere)))
                                                                                                      .then(addition("bat", () -> record(new BatZap(), "bat"))))
                                                                                                   .then(
                                                                                                      addition(
                                                                                                         "waitbat",
                                                                                                         () -> record(new WaitBat(), "wait for a bat")
                                                                                                      )
                                                                                                   ))
                                                                                                .then(
                                                                                                   addition(
                                                                                                      "waitpickup",
                                                                                                      () -> record(new WaitPickUp(), "wait for a pickup")
                                                                                                   )
                                                                                                ))
                                                                                             .then(
                                                                                                ((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                                                                                                            "waitsecret"
                                                                                                         )
                                                                                                         .executes(
                                                                                                            context -> record(
                                                                                                               new WaitSecrets(1), "wait for a secret"
                                                                                                            )
                                                                                                         ))
                                                                                                      .then(
                                                                                                         ClientCommands.literal("start")
                                                                                                            .executes(
                                                                                                               context -> asStart(
                                                                                                                  () -> record(
                                                                                                                     new WaitSecrets(1), "wait for a secret"
                                                                                                                  )
                                                                                                               )
                                                                                                            )
                                                                                                      ))
                                                                                                   .then(
                                                                                                      ((RequiredArgumentBuilder)ClientCommands.argument(
                                                                                                               "count", IntegerArgumentType.integer(1, 20)
                                                                                                            )
                                                                                                            .executes(
                                                                                                               context -> record(
                                                                                                                  new WaitSecrets(
                                                                                                                     IntegerArgumentType.getInteger(
                                                                                                                        context, "count"
                                                                                                                     )
                                                                                                                  ),
                                                                                                                  "wait for secrets"
                                                                                                               )
                                                                                                            ))
                                                                                                         .then(
                                                                                                            ClientCommands.literal("start")
                                                                                                               .executes(
                                                                                                                  context -> asStart(
                                                                                                                     () -> record(
                                                                                                                        new WaitSecrets(
                                                                                                                           IntegerArgumentType.getInteger(
                                                                                                                              context, "count"
                                                                                                                           )
                                                                                                                        ),
                                                                                                                        "wait for secrets"
                                                                                                                     )
                                                                                                                  )
                                                                                                               )
                                                                                                         )
                                                                                                   )
                                                                                             ))
                                                                                          .then(
                                                                                             ClientCommands.literal("wait")
                                                                                                .then(
                                                                                                   ((RequiredArgumentBuilder)ClientCommands.argument(
                                                                                                            "ticks", IntegerArgumentType.integer(1, 400)
                                                                                                         )
                                                                                                         .executes(
                                                                                                            context -> record(
                                                                                                               new WaitTicks(
                                                                                                                  IntegerArgumentType.getInteger(
                                                                                                                     context, "ticks"
                                                                                                                  )
                                                                                                               ),
                                                                                                               "wait"
                                                                                                            )
                                                                                                         ))
                                                                                                      .then(
                                                                                                         ClientCommands.literal("start")
                                                                                                            .executes(
                                                                                                               context -> asStart(
                                                                                                                  () -> record(
                                                                                                                     new WaitTicks(
                                                                                                                        IntegerArgumentType.getInteger(
                                                                                                                           context, "ticks"
                                                                                                                        )
                                                                                                                     ),
                                                                                                                     "wait"
                                                                                                                  )
                                                                                                               )
                                                                                                            )
                                                                                                      )
                                                                                                )
                                                                                          ))
                                                                                       .then(
                                                                                          ClientCommands.literal("use")
                                                                                             .then(
                                                                                                withRingArguments(
                                                                                                   ClientCommands.argument("item", QUOTED_ITEM),
                                                                                                   context -> useHere(
                                                                                                      StringArgumentType.getString(context, "item")
                                                                                                   )
                                                                                                )
                                                                                             )
                                                                                       ))
                                                                                    .then(
                                                                                       ClientCommands.literal("msg")
                                                                                          .then(
                                                                                             ClientCommands.argument("text", StringArgumentType.greedyString())
                                                                                                .executes(
                                                                                                   context -> record(
                                                                                                      new MessageAction(
                                                                                                         StringArgumentType.getString(context, "text")
                                                                                                      ),
                                                                                                      "say"
                                                                                                   )
                                                                                                )
                                                                                          )
                                                                                    ))
                                                                                 .then(
                                                                                    ClientCommands.literal("waitmsg")
                                                                                       .then(
                                                                                          ClientCommands.argument("text", StringArgumentType.greedyString())
                                                                                             .executes(
                                                                                                context -> record(
                                                                                                   new WaitMessage(
                                                                                                      StringArgumentType.getString(context, "text"), true
                                                                                                   ),
                                                                                                   "wait for a message"
                                                                                                )
                                                                                             )
                                                                                       )
                                                                                 )
                                                                           ))
                                                                        .then(ClientCommands.literal("stasis").executes(context -> toggleStasis())))
                                                                     .then(
                                                                        ((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("path")
                                                                                 .then(
                                                                                    ClientCommands.literal("find")
                                                                                       .then(
                                                                                          ClientCommands.argument("x", StringArgumentType.word())
                                                                                             .suggests(PathCommand.axis(0))
                                                                                             .then(
                                                                                                ClientCommands.argument("y", StringArgumentType.word())
                                                                                                   .suggests(PathCommand.axis(1))
                                                                                                   .then(
                                                                                                      ClientCommands.argument("z", StringArgumentType.word())
                                                                                                         .suggests(PathCommand.axis(2))
                                                                                                         .executes(RouteCommand::pathFind)
                                                                                                   )
                                                                                             )
                                                                                       )
                                                                                 ))
                                                                              .then(ClientCommands.literal("insert").executes(context -> pathInsert())))
                                                                           .then(ClientCommands.literal("clear").executes(context -> pathClear()))
                                                                     ))
                                                                  .then(
                                                                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("remove")
                                                                              .executes(context -> removeHere(false)))
                                                                           .then(ClientCommands.literal("all").executes(context -> removeHere(true))))
                                                                        .then(ClientCommands.literal("room").executes(context -> clearRoom()))
                                                                  ))
                                                               .then(
                                                                  ((LiteralArgumentBuilder)ClientCommands.literal("clear").executes(context -> clearRoom()))
                                                                     .then(ClientCommands.literal("all").executes(context -> clearConfig()))
                                                               ))
                                                            .then(
                                                               ClientCommands.literal("room")
                                                                  .then(
                                                                     ClientCommands.literal("insert")
                                                                        .then(
                                                                           ClientCommands.argument("profile", StringArgumentType.word())
                                                                              .suggests(IDS)
                                                                              .executes(context -> insertRoom(StringArgumentType.getString(context, "profile")))
                                                                        )
                                                                  )
                                                            ))
                                                         .then(
                                                            ((LiteralArgumentBuilder)ClientCommands.literal("order")
                                                                  .then(ClientCommands.literal("up").executes(context -> reorder(-1))))
                                                               .then(ClientCommands.literal("down").executes(context -> reorder(1)))
                                                         ))
                                                      .then(ClientCommands.literal("start").executes(context -> markStart())))
                                                   .then(ClientCommands.literal("here").executes(context -> whatIsHere())))
                                                .then(ClientCommands.literal("land").executes(context -> relandHere())))
                                             .then(
                                                ((LiteralArgumentBuilder)ClientCommands.literal("fix").executes(context -> fixHere()))
                                                   .then(ClientCommands.literal("all").executes(context -> fixEverything()))
                                             ))
                                          .then(ClientCommands.literal("hops").executes(context -> listHops())))
                                       .then(ClientCommands.literal("edit").executes(context -> openScreen())))
                                    .then(ClientCommands.literal("em").executes(context -> editMode())))
                                 .then(ClientCommands.literal("screen").executes(context -> openScreen())))
                              .then(
                                 ClientCommands.literal("destroyitem")
                                    .then(
                                       ClientCommands.argument("name", StringArgumentType.greedyString())
                                          .executes(context -> destroyItem(StringArgumentType.getString(context, "name")))
                                    )
                              ))
                           .then(ClientCommands.literal("undo").executes(context -> undo())))
                        .then(ClientCommands.literal("redo").executes(context -> redo())))
                     .then(
                        ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("head")
                                    .then(ClientCommands.literal("add").executes(context -> headHere("add"))))
                                 .then(ClientCommands.literal("del").executes(context -> headHere("del"))))
                              .then(ClientCommands.literal("list").executes(context -> heads())))
                           .then(ClientCommands.literal("clear").executes(context -> {
                              Secrets.secretHeads(List.of());
                              AutoRouteModule module = armed();
                              if (module != null) {
                                 RouteStore.save(module.book());
                              }

                              Chat.send("secret heads: cleared.");
                              return 1;
                           }))
                     ))
                  .then(ClientCommands.literal("force").executes(context -> forceNow())))
               .then(ClientCommands.literal("status").executes(context -> status())))
            .then(ClientCommands.literal("list").executes(context -> list())))
         .then(ClientCommands.literal("forget").executes(context -> forget()));
      root.then(ar);
   }

   private static AutoRouteModule armed() {
      AutoRouteModule module = AutoRouteModule.I;
      if (module == null) {
         Chat.send("Auto Routes is not loaded.");
         return null;
      } else {
         module.refresh();
         config = module.book().selected();
         return module;
      }
   }

   private static BlockPos feet(AutoRouteModule module) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null && minecraft.level != null) {
         return module.stance(self, minecraft.level).primary();
      } else {
         Chat.send("Not in a world.");
         return null;
      }
   }

   private static LiteralArgumentBuilder<FabricClientCommandSource> afterSecrets(IntSupplier body) {
      return afterSecrets((ToIntFunction<CommandContext<FabricClientCommandSource>>)(context -> body.getAsInt()));
   }

   private static LiteralArgumentBuilder<FabricClientCommandSource> afterSecrets(ToIntFunction<CommandContext<FabricClientCommandSource>> body) {
      return (LiteralArgumentBuilder<FabricClientCommandSource>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("secret")
               .executes(context -> gatedBySecrets(1, false, () -> body.applyAsInt(context))))
            .then(ClientCommands.literal("start").executes(context -> gatedBySecrets(1, true, () -> body.applyAsInt(context)))))
         .then(
            ((RequiredArgumentBuilder)ClientCommands.argument("n", IntegerArgumentType.integer(1, 20))
                  .executes(context -> gatedBySecrets(IntegerArgumentType.getInteger(context, "n"), false, () -> body.applyAsInt(context))))
               .then(
                  ClientCommands.literal("start")
                     .executes(context -> gatedBySecrets(IntegerArgumentType.getInteger(context, "n"), true, () -> body.applyAsInt(context)))
               )
         );
   }

   private static <T> RequiredArgumentBuilder<FabricClientCommandSource, T> withRingArguments(
      RequiredArgumentBuilder<FabricClientCommandSource, T> node, ToIntFunction<CommandContext<FabricClientCommandSource>> body
   ) {
      return (RequiredArgumentBuilder<FabricClientCommandSource, T>)((RequiredArgumentBuilder)((RequiredArgumentBuilder)node.executes(body::applyAsInt))
            .then(ClientCommands.literal("start").executes(context -> asStart(() -> body.applyAsInt(context)))))
         .then(afterSecrets(body));
   }

   private static LiteralArgumentBuilder<FabricClientCommandSource> addition(String name, IntSupplier body) {
      return (LiteralArgumentBuilder<FabricClientCommandSource>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(name)
               .executes(context -> body.getAsInt()))
            .then(ClientCommands.literal("start").executes(context -> asStart(body))))
         .then(afterSecrets(body));
   }

   private static int asStart(IntSupplier body) {
      startNext = true;

      int var1;
      try {
         var1 = body.getAsInt();
      } finally {
         startNext = false;
      }

      return var1;
   }

   private static int gatedBySecrets(int count, boolean start, IntSupplier body) {
      gate = new WaitSecrets(count);
      startNext = start;

      int var3;
      try {
         var3 = body.getAsInt();
      } finally {
         gate = null;
         startNext = false;
      }

      return var3;
   }

   private static int record(Step action, String said) {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else if (config == null) {
         Chat.send("no profile selected. Make one with .ar profile create <name> first.");
         return 0;
      } else {
         BlockPos pos = feet(module);
         if (pos == null) {
            return 0;
         } else {
            module.book().snapshot();
            Room room = DungeonScanner.current();
            if (gate != null) {
               module.book().record(config, pos, room, gate, startNext);
               Chat.send("ring added: " + gate.describe());
               gate = null;
            }

            module.book().record(config, pos, room, action, startNext);
            module.rearm();
            int stacked = module.book().at(pos).size();
            Chat.send(
               "ring added: "
                  + said
                  + (startNext ? " (start ring)" : "")
                  + (stacked > 1 ? " (" + stacked + " rings on this block, they run in order, see .ar here)" : "")
            );
            return 1;
         }
      }
   }

   private static int markStart() {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         BlockPos pos = feet(module);
         if (pos == null) {
            return 0;
         } else {
            List<PlacedRing> here = module.book().at(pos);
            if (here.isEmpty()) {
               Chat.send("nothing on " + pos.toShortString() + ". " + nearestHint(module, pos));
               return 0;
            } else {
               boolean wanted = !((PlacedRing)here.get(0)).start();
               module.book().snapshot();
               int changed = 0;

               for (PlacedRing ring : here) {
                  if (module.book().mark(config, ring.source(), wanted)) {
                     changed++;
                  }
               }

               module.rearm();
               Chat.send(wanted ? "start ring: " + changed + " ring(s) here now show in the start colour." : "no longer a start ring.");
               return 1;
            }
         }
      } else {
         Chat.send("no profile loaded.");
         return 0;
      }
   }

   private static int whichConfig() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         Chat.send(config == null ? "no profile selected. .ar profile list" : "profile '" + config + "': " + module.book().size() + " ring(s)");
         return 1;
      }
   }

   private static int createConfig(String name) {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else if (module.book().ids().contains(name)) {
         Chat.send("'" + name + "' already exists. .ar profile load " + name + " to load it.");
         return 0;
      } else {
         module.book().snapshot();
         module.book().select(name);
         config = name;
         module.rearm();
         Chat.send("profile '" + name + "' created and loaded.");
         return 1;
      }
   }

   private static int selectConfig(String name) {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else if (!module.book().ids().contains(name)) {
         Chat.send("no profile called '" + name + "'. .ar profile list");
         return 0;
      } else {
         module.book().select(name);
         config = name;
         module.rearm();
         Chat.send("profile '" + name + "' loaded, " + module.book().size() + " ring(s).");
         return 1;
      }
   }

   private static int deleteConfig(String name) {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         module.book().snapshot();
         if (!module.book().remove(name)) {
            Chat.send("no profile called '" + name + "'.");
            return 0;
         } else {
            config = module.book().selected();
            module.rearm();
            Chat.send("profile '" + name + "' deleted. .ar undo puts it back.");
            return 1;
         }
      }
   }

   private static int configs() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         Room room = DungeonScanner.current();
         List<String> lines = module.book().describeChains(room == null ? null : room.data().name());
         if (lines.isEmpty()) {
            Chat.send("no profiles yet. .ar profile create <name>");
            return 0;
         } else {
            lines.forEach(Chat::send);
            return 1;
         }
      }
   }

   private static int warpHere(boolean los) {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else if (config == null) {
         Chat.send("no profile loaded. Make one with .ar profile create <name> first.");
         return 0;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self != null && minecraft.level != null) {
            BlockPos pos = feet(module);
            if (pos == null) {
               return 0;
            } else {
               Aim aim = new Aim(SilentAim.sentYaw(self), SilentAim.sentPitch(self));
               Vec3 origin = centreOf(pos);
               BlockPos target = EtherwarpModule.previewTarget(minecraft, self);
               if (target == null) {
                  Chat.send("nothing in range there. Aim at the block you want to land on.");
                  return 0;
               } else {
                  BlockPos support = Etherwarps.support(minecraft.level, target);
                  if (support == null) {
                     Chat.send("you can't etherwarp onto that block.");
                     return 0;
                  } else {
                     BlockPos landing = support.above();
                     boolean exact = landing.equals(Etherwarps.landingOf(minecraft.level, origin, aim));
                     if (!exact || !Etherwarps.settleProof(minecraft.level, origin, aim)) {
                        Aim solved = Etherwarps.aimAtSteady(minecraft.level, origin, target);
                        boolean solvedLands = solved != null && landing.equals(Etherwarps.landingOf(minecraft.level, origin, solved));
                        if (solvedLands && Etherwarps.settleProof(minecraft.level, origin, solved)) {
                           aim = solved;
                           Chat.send("re-aimed onto " + target.toShortString() + " so it lands there every time.");
                        } else {
                           if (!exact) {
                              Aim reaching = Etherwarps.aimAtVisible(minecraft.level, origin, target, false);
                              if (reaching == null || !landing.equals(Etherwarps.landingOf(minecraft.level, origin, reaching))) {
                                 Chat.send(
                                    "can't reach "
                                       + target.toShortString()
                                       + " from the middle of "
                                       + pos.toShortString()
                                       + ". Stand in the middle and look again, or pick a block you can see from there."
                                 );
                                 return 0;
                              }

                              aim = reaching;
                           }

                           Chat.send("saved. This one only lands right on its own, so it won't chain with other warps (.ar fix checks it again).");
                           Logger.info(
                              "autoroute warp authored on a knife edge, ring="
                                 + pos.toShortString()
                                 + ", target="
                                 + target.toShortString()
                                 + ": no heading lands the same from both feet heights, so it leads its own tick"
                           );
                        }
                     }

                     warnAboutFluid(minecraft, landing);
                     Logger.info(
                        String.format(
                           Locale.ROOT,
                           "autoroute warp authored: ring=%s, origin=%.5f,%.5f,%.5f, aim=%.5f/%.5f, target=%s, landing=%s",
                           pos.toShortString(),
                           origin.x,
                           origin.y,
                           origin.z,
                           aim.yaw(),
                           aim.pitch(),
                           shortPos(target),
                           shortPos(landing)
                        )
                     );
                     int made = record(
                        new EtherwarpAction(aim, target, landing, los), "etherwarp → " + landing.toShortString() + (los ? " (waits for a clear line)" : "")
                     );
                     if (made == 1 && los) {
                        Chat.send("  it waits for a clear line to where you aimed before it goes.");
                     }

                     if (made == 1 && module.book().at(landing).isEmpty()) {
                        Chat.send("  nothing where it lands yet. Stand there and add the next ring, and the two will go off together.");
                     }

                     return made;
                  }
               }
            }
         } else {
            Chat.send("Not in a world.");
            return 0;
         }
      }
   }

   private static void warnAboutFluid(Minecraft minecraft, BlockPos landing) {
      if (minecraft.level != null) {
         BlockState state = minecraft.level.getBlockState(landing);
         if (!state.getFluidState().isEmpty()) {
            Chat.send(
               "careful: that lands you in "
                  + BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()
                  + ". You can get pushed around in it, so the ring there might not run."
            );
         }
      }
   }

   private static Vec3 centreOf(BlockPos pos) {
      return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
   }

   private static int breakHere(boolean boom) {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         List<BlockPos> blocks = new ArrayList();
         if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
            blocks.add(hit.getBlockPos());
         }

         Step action = (Step)(boom ? new BreakAction$Boom(blocks) : new BreakAction$Destroy(blocks));
         int made = record(action, (boom ? "boom" : "destroy") + " " + blocks.size() + " block(s)");
         if (made == 1 && !boom) {
            Chat.send("  .ar edit, then right-click blocks with a " + Chains.destroyItem + " to add or take them away.");
         }

         return made;
      }
   }

   private static int secretHere() {
      Minecraft minecraft = Minecraft.getInstance();
      List<BlockPos> blocks = new ArrayList();
      if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
         blocks.add(hit.getBlockPos());
      }

      if (blocks.isEmpty()) {
         Chat.send("look at the secret block first.");
         return 0;
      } else {
         return record(new SecretAuraAction(blocks), "secret aura");
      }
   }

   private static int lookHere() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null) {
         Chat.send("Not in a world.");
         return 0;
      } else {
         float yaw = SilentAim.sentYaw(self);
         float pitch = SilentAim.sentPitch(self);
         return record(new RotateAction(yaw, pitch), "look where you're facing");
      }
   }

   private static int interactHere() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
         return record(new WaitInteract(List.of(hit.getBlockPos())), "wait for an interact");
      } else {
         Chat.send("look at the block you want to wait for first.");
         return 0;
      }
   }

   private static int useHere(String item) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self == null) {
         Chat.send("Not in a world.");
         return 0;
      } else {
         Aim aim = new Aim(SilentAim.sentYaw(self), SilentAim.sentPitch(self));
         return record(new UseItemAction(item, List.of(aim), null), "use " + item);
      }
   }

   private static int toggleStasis() {
      AutoRouteModule module = armed();
      if (module == null || config == null) {
         Chat.send("no profile loaded. Make one with .ar profile create <name> first.");
         return 0;
      } else if (!module.isEnabled()) {
         Chat.send("turn Auto Routes on first, stasis editing needs it running.");
         return 0;
      } else {
         if (module.toggleStasisEdit(config)) {
            Chat.send("stasis editing on. Right-click to place a marker, or right-click one to remove it.");
            Chat.send("  scroll to move the cursor closer or further. White adds, red removes, .ar stasis again to leave.");
         } else {
            Chat.send("stasis editing off.");
         }

         return 1;
      }
   }

   private static int pathFind(CommandContext<FabricClientCommandSource> context) {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         BlockPos target = PathCommand.readPos(context);
         if (target == null) {
            return 0;
         } else {
            String into = config;
            String refused = WorldWarps.preview(target, plan -> {
               PathPreview.show(plan, target);
               long warps = plan.steps().stream().filter(step -> step.action() == Action.WARP).count();
               long breaks = plan.steps().stream().filter(step -> step.action() == Action.BREAK).count();
               Chat.send("path to " + target.toShortString() + ": " + warps + " warp(s)" + (breaks > 0L ? " and " + breaks + " break(s)" : "") + " drawn.");
               Chat.send("  .ar path insert adds them to '" + into + "', .ar path clear hides them.");
            }, why -> Chat.send("path: " + why));
            if (refused != null) {
               Chat.send("path: " + refused);
               return 0;
            } else {
               Chat.send("finding an etherwarp path to " + target.toShortString() + "…");
               return 1;
            }
         }
      } else {
         Chat.send("no profile loaded. Make one with .ar profile create <name> first.");
         return 0;
      }
   }

   private static int pathInsert() {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         Plan plan = PathPreview.plan();
         if (plan == null) {
            Chat.send("no path to insert. Run .ar path find <x y z> first.");
            return 0;
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
               Chat.send("Not in a world.");
               return 0;
            } else {
               LevelView view = LevelView.of(minecraft.level, false);
               Room room = DungeonScanner.current();
               module.book().snapshot();
               int warps = 0;
               int breaks = 0;
               int skipped = 0;

               for (PathStep step : plan.steps()) {
                  if (step.action() == Action.WARP) {
                     Aim aim = step.aim(view);
                     BlockPos hit = Etherwarps.hit(minecraft.level, EtherGeometry.eyeOn(view, step.from()), aim.yaw(), aim.pitch());
                     BlockPos support = hit == null ? null : Etherwarps.support(minecraft.level, hit);
                     if (support == null) {
                        skipped++;
                     } else {
                        module.book().record(config, step.from().above(), room, new EtherwarpAction(aim, hit, support.above()), false);
                        warps++;
                     }
                  } else if (step.action() == Action.BREAK) {
                     module.book().record(config, step.from().above(), room, new BreakAction$Destroy(List.of(step.target())), false);
                     breaks++;
                  }
               }

               module.rearm();
               RouteStore.save(module.book());
               Chat.send(
                  "inserted "
                     + warps
                     + " warp(s)"
                     + (breaks > 0 ? " and " + breaks + " break(s)" : "")
                     + (skipped > 0 ? " (skipped " + skipped + " with nowhere to land)" : "")
                     + " into '"
                     + config
                     + "'."
               );
               if (breaks > 0) {
                  Chat.send("  the path needs some mining, check the order with .ar here.");
               }

               return warps + breaks > 0 ? 1 : 0;
            }
         }
      } else {
         Chat.send("no profile loaded.");
         return 0;
      }
   }

   private static int pathClear() {
      if (!PathPreview.showing()) {
         Chat.send("no path drawn.");
         return 0;
      } else {
         PathPreview.clear();
         Chat.send("path cleared.");
         return 1;
      }
   }

   private static int whatIsHere() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         BlockPos pos = feet(module);
         if (pos == null) {
            return 0;
         } else {
            List<PlacedRing> here = module.book().at(pos);
            if (here.isEmpty()) {
               Chat.send("nothing on " + pos.toShortString() + ". " + nearestHint(module, pos));
               return 0;
            } else {
               Chat.send(pos.toShortString() + ": " + here.size() + " ring(s), in this order:");

               for (int i = 0; i < here.size(); i++) {
                  PlacedRing ring = (PlacedRing)here.get(i);
                  String extra = ring.action() instanceof EtherwarpAction warp ? " → " + warp.landing().toShortString() + health(module, ring, warp) : "";
                  Chat.send("  " + (i + 1) + ". " + ring.action().describe() + extra);
               }

               Chat.send("  .ar order up|down moves the last one, .ar remove drops it");
               return 1;
            }
         }
      }
   }

   private static int removeHere(boolean all) {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         BlockPos pos = feet(module);
         if (pos == null) {
            return 0;
         } else {
            List<PlacedRing> here = module.book().at(pos);
            if (here.isEmpty()) {
               PlacedRing nearest = module.book().nearest(pos);
               double away = nearest == null ? Double.MAX_VALUE : Math.sqrt(nearest.pos().distSqr(pos));
               if (nearest == null || away > 8.0) {
                  Chat.send("nothing on " + pos.toShortString() + " or near it. " + nearestHint(module, pos));
                  return 0;
               }

               pos = nearest.pos();
               here = module.book().at(pos);
            }

            module.book().snapshot();
            List<String> gone = new ArrayList();

            for (int i = here.size() - 1; i >= 0; i--) {
               PlacedRing ring = (PlacedRing)here.get(i);
               if (module.book().drop(ring.source())) {
                  gone.add(ring.action().describe());
               }

               if (!all) {
                  if (!(ring.action() instanceof WaitSecrets)
                     && i > 0
                     && ((PlacedRing)here.get(i - 1)).action() instanceof WaitSecrets
                     && module.book().drop(((PlacedRing)here.get(i - 1)).source())) {
                     gone.add(0, ((PlacedRing)here.get(i - 1)).action().describe());
                  }
                  break;
               }
            }

            module.rearm();
            if (gone.isEmpty()) {
               Chat.send("nothing removed.");
               return 0;
            } else {
               Chat.send("removed " + String.join(", ", gone));
               return 1;
            }
         }
      }
   }

   private static int reorder(int by) {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         BlockPos pos = feet(module);
         if (pos == null) {
            return 0;
         } else {
            List<PlacedRing> here = module.book().at(pos);
            if (here.size() < 2) {
               Chat.send("only one ring here, nothing to reorder.");
               return 0;
            } else {
               module.book().snapshot();
               PlacedRing moving = (PlacedRing)here.get(here.size() - 1);
               if (!module.book().reorder(config, moving.source(), by)) {
                  Chat.send("already " + (by < 0 ? "first" : "last") + " on this block.");
                  return 0;
               } else {
                  module.rearm();
                  return whatIsHere();
               }
            }
         }
      } else {
         Chat.send("no profile loaded.");
         return 0;
      }
   }

   private static int relandHere() {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         BlockPos pos = feet(module);
         Minecraft minecraft = Minecraft.getInstance();
         if (pos != null && minecraft.level != null) {
            PlacedRing ring = warpUnderfoot(module, pos);
            if (ring == null) {
               return 0;
            } else {
               EtherwarpAction warp = (EtherwarpAction)ring.action();
               BlockPos support = Etherwarps.support(
                  minecraft.level, Etherwarps.hit(minecraft.level, Etherwarps.eyeAt(centreOf(pos)), warp.aim().yaw(), warp.aim().pitch())
               );
               if (support == null) {
                  Chat.send("that aim doesn't land anywhere from here right now.");
                  return 0;
               } else {
                  BlockPos landing = support.above();
                  if (landing.equals(warp.landing())) {
                     Chat.send("already recorded as landing on " + landing.toShortString() + ".");
                     return 1;
                  } else {
                     module.book().snapshot();
                     module.book().reaim(config, ring.source(), DungeonScanner.current(), new EtherwarpAction(warp.aim(), warp.target(), landing, warp.los()));
                     module.rearm();
                     Chat.send("landing corrected: " + warp.landing().toShortString() + " → " + landing.toShortString() + ".");
                     return 1;
                  }
               }
            }
         } else {
            return 0;
         }
      } else {
         Chat.send("no profile loaded.");
         return 0;
      }
   }

   private static PlacedRing warpUnderfoot(AutoRouteModule module, BlockPos pos) {
      for (PlacedRing ring : module.book().at(pos)) {
         if (ring.action() instanceof EtherwarpAction) {
            return ring;
         }
      }

      Chat.send("no teleport ring on " + pos.toShortString() + ". " + nearestHint(module, pos));
      return null;
   }

   private static String health(AutoRouteModule module, PlacedRing ring, EtherwarpAction warp) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return "";
      } else {
         BlockGetter view = WithoutBlocks.of(minecraft.level, module.book().brokenBefore(ring));
         Vec3 origin = centreOf(ring.pos());
         if (!Etherwarps.lands(view, origin, warp.target(), warp.aim())) {
            return Etherwarps.aimAtVisible(view, origin, warp.target()) == null ? "  (can't reach)" : "  (aim misses, .ar fix)";
         } else {
            BlockPos support = Etherwarps.support(view, Etherwarps.hit(view, Etherwarps.eyeAt(origin), warp.aim().yaw(), warp.aim().pitch()));
            BlockPos lands = support == null ? null : support.above();
            if (!warp.landing().equals(lands)) {
               return "  (lands " + shortPos(lands) + " instead of " + shortPos(warp.landing()) + ", .ar land)";
            } else {
               return !Etherwarps.settleProof(view, origin, warp.aim()) ? "  (only lands right on its own, .ar fix retries)" : "";
            }
         }
      }
   }

   private static int listHops() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         List<PlacedRing> hops = module.book().hops();
         if (hops.isEmpty()) {
            Chat.send("no teleport rings placed here.");
            return 0;
         } else {
            BlockPos standing = feet(module);
            int trouble = 0;
            Chat.send(config + ": " + hops.size() + " teleport ring(s) here" + (standing == null ? "" : ", the one you're on is marked <"));

            for (int i = 0; i < hops.size(); i++) {
               PlacedRing ring = (PlacedRing)hops.get(i);
               EtherwarpAction warp = (EtherwarpAction)ring.action();
               String verdict = health(module, ring, warp);
               if (!verdict.isEmpty()) {
                  trouble++;
               }

               Chat.send(
                  "  "
                     + (i + 1)
                     + "  "
                     + ring.pos().toShortString()
                     + " → "
                     + warp.landing().toShortString()
                     + verdict
                     + (ring.pos().equals(standing) ? "  <" : "")
               );
            }

            Chat.send(
               trouble == 0
                  ? "  all of them land where they should."
                  : "  " + trouble + " need fixing. .ar fix all re-aims the ones it can, and .ar undo takes it back."
            );
            return 1;
         }
      }
   }

   private static int fixHere() {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         BlockPos pos = feet(module);
         if (pos == null) {
            return 0;
         } else {
            PlacedRing ring = warpUnderfoot(module, pos);
            if (ring == null) {
               return 0;
            } else {
               module.book().snapshot();
               int fixed = fix(module, ring);
               module.rearm();
               Chat.send(fixed == 1 ? "re-aimed the ring under you." : "couldn't fix the ring under you. Re-record it from a block with a clearer view.");
               return fixed;
            }
         }
      } else {
         Chat.send("no profile loaded.");
         return 0;
      }
   }

   private static int fixEverything() {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         module.book().snapshot();
         int fixed = 0;
         List<String> stuck = new ArrayList();

         for (PlacedRing ring : module.book().hops()) {
            EtherwarpAction warp = (EtherwarpAction)ring.action();
            if (!health(module, ring, warp).isEmpty()) {
               if (fix(module, ring) == 1) {
                  fixed++;
               } else {
                  stuck.add(ring.pos().toShortString() + " → " + warp.landing().toShortString());
               }
            }
         }

         module.rearm();
         Chat.send("re-aimed " + fixed + " ring(s), landings and order stay the same. .ar undo takes it back.");
         if (!stuck.isEmpty()) {
            Chat.send("couldn't improve " + stuck.size() + ": " + String.join(", ", stuck) + ". They still work, they just go off on their own.");
         }

         return 1;
      } else {
         Chat.send("no profile loaded.");
         return 0;
      }
   }

   private static int fix(AutoRouteModule module, PlacedRing ring) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && ring.action() instanceof EtherwarpAction warp) {
         BlockGetter var8 = WithoutBlocks.of(minecraft.level, module.book().brokenBefore(ring));
         Vec3 origin = centreOf(ring.pos());
         Aim solved = Etherwarps.aimAtSteady(var8, origin, warp.target());
         if (solved != null && Etherwarps.settleProof(var8, origin, solved)) {
            BlockPos support = Etherwarps.support(var8, Etherwarps.hit(var8, Etherwarps.eyeAt(origin), solved.yaw(), solved.pitch()));
            if (support != null && warp.landing().equals(support.above())) {
               return module.book()
                     .reaim(config, ring.source(), DungeonScanner.current(), new EtherwarpAction(solved, warp.target(), warp.landing(), warp.los()))
                  ? 1
                  : 0;
            } else {
               return 0;
            }
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   private static int clearRoom() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         Room room = DungeonScanner.current();
         if (room == null) {
            Chat.send("not standing in a located room.");
            return 0;
         } else {
            module.book().snapshot();
            int gone = module.book().removeRoom(room.data().name());
            module.rearm();
            if (gone == 0) {
               Chat.send("'" + config + "' has nothing recorded in " + room.data().name() + ".");
               return 0;
            } else {
               Chat.send("dropped " + gone + " ring(s) recorded in " + room.data().name() + ". .ar undo puts them back.");
               return 1;
            }
         }
      }
   }

   private static int insertRoom(String typed) {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else if (config == null) {
         Chat.send("no profile loaded. .ar profile load <name> first.");
         return 0;
      } else {
         Room room = DungeonScanner.current();
         if (room == null) {
            Chat.send("not standing in a located room.");
            return 0;
         } else {
            String from = RouteStore.configNamed(module.book(), typed);
            if (from == null) {
               Chat.send("no profile called '" + typed + "'. .ar profile list");
               return 0;
            } else if (from.equals(config)) {
               Chat.send("'" + from + "' is the profile you have loaded. Load the one to copy into first.");
               return 0;
            } else {
               String name = room.data().name();
               long already = module.book().rings(config).stream().filter(ring -> name.equals(ring.room())).count();
               if (already > 0L) {
                  Chat.send("'" + config + "' already has " + already + " ring(s) in " + name + ". .ar clear empties this room first.");
                  return 0;
               } else {
                  boolean anything = module.book().rings(from).stream().anyMatch(ring -> name.equals(ring.room()))
                     || module.book().stasisPoints(from).stream().anyMatch(point -> name.equals(point.room()));
                  if (!anything) {
                     Chat.send("'" + from + "' has nothing recorded in " + name + ".");
                     return 0;
                  } else {
                     module.book().snapshot();
                     int[] copied = module.book().copyRoom(from, config, name);
                     module.rearm();
                     Chat.send(
                        "copied "
                           + copied[0]
                           + " ring(s)"
                           + (copied[1] > 0 ? " and " + copied[1] + " stasis group(s)" : "")
                           + " in "
                           + name
                           + " from '"
                           + from
                           + "' into '"
                           + config
                           + "'. .ar undo takes them back."
                     );
                     return 1;
                  }
               }
            }
         }
      }
   }

   private static int clearConfig() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else if (config == null) {
         Chat.send("no profile loaded.");
         return 0;
      } else {
         module.book().snapshot();
         int[] gone = module.book().clearRoute();
         if (gone[0] == 0 && gone[1] == 0) {
            Chat.send("'" + config + "' was already empty.");
            return 0;
         } else {
            module.rearm();
            Chat.send(
               "cleared '"
                  + config
                  + "', "
                  + gone[0]
                  + " ring(s)"
                  + (gone[1] > 0 ? " and " + gone[1] + " stasis group(s)" : "")
                  + " gone. .ar undo puts them back."
            );
            return 1;
         }
      }
   }

   private static int undo() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else if (!module.book().undo()) {
         Chat.send("nothing to undo.");
         return 0;
      } else {
         config = module.book().selected();
         module.rearm();
         Chat.send("undone, " + module.book().size() + " ring(s) now.");
         return 1;
      }
   }

   private static int redo() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else if (!module.book().redo()) {
         Chat.send("nothing to redo.");
         return 0;
      } else {
         config = module.book().selected();
         module.rearm();
         Chat.send("redone, " + module.book().size() + " ring(s) now.");
         return 1;
      }
   }

   private static int list() {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         List<String> lines = module.book().describe(config);
         if (lines.isEmpty()) {
            Chat.send("'" + config + "' has no rings yet.");
            return 0;
         } else {
            lines.forEach(Chat::send);
            return 1;
         }
      } else {
         Chat.send("no profile loaded.");
         return 0;
      }
   }

   private static int status() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         Room room = DungeonScanner.current();
         Chat.send(
            "profile: " + (config == null ? "none" : config) + ", " + module.book().size() + " ring(s) made, " + module.book().placed().size() + " placed here"
         );
         Chat.send("room: " + (room == null ? "not located" : room.data().name() + (room.located() ? "" : " (not located)")));
         Chat.send(
            "running: "
               + (module.rings().running() ? "yes" : "no")
               + ", edit mode: "
               + (RouteEditor.on() ? "on" : "off")
               + (EtherwarpHandler.primed() ? ", waiting for a clear line" : "")
         );
         return 1;
      }
   }

   private static int forceNow() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer self = minecraft.player;
         if (self == null || minecraft.level == null) {
            Chat.send("Not in a world.");
            return 0;
         } else if (module.forceRunNow(module.stance(self, minecraft.level))) {
            Chat.send("force ran the ring under you.");
            return 1;
         } else {
            Chat.send("no ring under you. .ar here");
            return 0;
         }
      }
   }

   private static int editMode() {
      boolean on = RouteEditor.toggle();
      if (on) {
         Chat.send("edit mode on, rings won't go off while you walk over them.");
         Chat.send("  right-click blocks with a " + Chains.destroyItem + " to add them to the nearest destroy ring. .ar em again to turn it off.");
      } else {
         Chat.send("edit mode off, rings work again.");
      }

      return 1;
   }

   private static int destroyItem(String name) {
      Chains.destroyItem = name;
      AshFallClient.config.save();
      Chat.send("destroy rings now use '" + name + "'.");
      return 1;
   }

   private static int openScreen() {
      AutoRouteModule module = armed();
      if (module != null && config != null) {
         Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new RouteEditScreen(config, DungeonScanner.current())));
         return 1;
      } else {
         Chat.send("no profile loaded.");
         return 0;
      }
   }

   private static int forget() {
      AutoRouteModule module = armed();
      if (module == null) {
         return 0;
      } else {
         module.book().snapshot();
         module.book().clear();
         config = null;
         module.rearm();
         Chat.send("every profile forgotten. .ar undo puts them back.");
         return 1;
      }
   }

   private static int headHere(String action) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null || !(minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK)) {
         Chat.send("look at the head first.");
         return 0;
      } else if (!(minecraft.level.getBlockState(hit.getBlockPos()).getBlock() instanceof SkullBlock)) {
         Chat.send("that is not a head.");
         return 0;
      } else {
         String id = Secrets.headProfile(hit.getBlockPos());
         if (id == null) {
            Chat.send("that head has no profile id, so it cannot be told apart from any other.");
            return 0;
         } else {
            Set<String> heads = new LinkedHashSet(Secrets.secretHeads());
            boolean changed = "add".equals(action) ? heads.add(id) : heads.remove(id);
            if (!changed) {
               Chat.send("secret heads: already " + ("add".equals(action) ? "listed" : "absent") + ".");
               return 0;
            } else {
               Secrets.secretHeads(List.copyOf(heads));
               AutoRouteModule module = AutoRouteModule.I;
               if (module != null) {
                  RouteStore.save(module.book());
               }

               Chat.send("secret heads: " + heads.size() + " listed.");
               return 1;
            }
         }
      }
   }

   private static int heads() {
      Set<String> heads = Secrets.secretHeads();
      if (heads.isEmpty()) {
         Chat.send("no secret heads listed.");
         return 0;
      } else {
         heads.forEach(id -> Chat.send("  " + id));
         return 1;
      }
   }

   private static String nearestHint(AutoRouteModule module, BlockPos pos) {
      PlacedRing nearest = module.book().nearest(pos);
      return nearest == null
         ? "no rings are placed in this room at all. .ar add warp"
         : String.format(Locale.ROOT, "the nearest ring is %s, %.1f blocks away.", nearest.pos().toShortString(), Math.sqrt(nearest.pos().distSqr(pos)));
   }

   private static String shortPos(BlockPos pos) {
      return pos == null ? "none" : pos.toShortString();
   }

   private static int helpTopic(String wanted) {
      for (Guide$Topic topic : TOPICS) {
         if (topic.name().equalsIgnoreCase(wanted)) {
            Chat.send(topic.name() + ": " + topic.blurb());
            topic.lines().forEach(Chat::send);
            return 1;
         }
      }

      Chat.send("no such topic. try: " + String.join(", ", TOPICS.stream().map(Guide$Topic::name).toList()));
      return 0;
   }

   private static int openGuide() {
      Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(guide()));
      return 1;
   }

   public static GuideScreen guide() {
      return new GuideScreen(
         "AUTO ROUTE", "Guide", "a route is rings you stand on, and teleports that carry you between them", TOPICS, topic -> ",ar help " + topic.name()
      );
   }

   private static int help() {
      Chat.send("Auto Routes: one action per ring, and a ring runs when you stand on it.");
      Chat.send("  .ar profile create <name>: makes a profile and loads it");
      Chat.send("  .ar profile load <name>: loads a profile you already have");
      Chat.send("  .ar profile list: lists every profile");
      Chat.send("  .ar add warp: records a warp here, aimed where you look");
      Chat.send("  .ar add warp los: same, but waits for a clear line first (for crushers)");
      Chat.send("  .ar add destroy|boom: a break ring here (.ar edit to pick its blocks)");
      Chat.send("  .ar add secret|bat|look|interact|use \"<item>\"");
      Chat.send("  .ar add wait <n>|waitsecret|waitbat|waitpickup|msg|waitmsg");
      Chat.send("  .ar stasis: marker editing, scroll to move the cursor, right-click to add or remove");
      Chat.send("  .ar path find <x y z>: plans an etherwarp path there and draws it (doesn't run it)");
      Chat.send("  .ar path insert: adds that drawn path to this profile as warps");
      Chat.send("  .ar add <thing> secret [n]: waits for n secrets first, on the same block");
      Chat.send("  .ar add <thing> start: marks it as a start ring (just the colour, .ar start toggles)");
      Chat.send("  .ar add warp los secret 2: both, 2 secrets and then a clear line");
      Chat.send("  .ar here: what's on this block, in the order it runs");
      Chat.send("  .ar remove [all|room]: drops the ring under you");
      Chat.send("  .ar clear [all]: empties this room, or the whole profile");
      Chat.send("  .ar room insert <profile>: copies this room's rings from another profile");
      Chat.send("  .ar order up|down: reorders rings on the same block");
      Chat.send("  .ar hops / fix [all]: checks every warp and re-aims the ones that miss");
      Chat.send("  .ar land: re-records where the ring under you lands");
      Chat.send("  .ar em: edit mode, nothing goes off while you walk over it");
      Chat.send("  .ar list / status / force / undo / redo / screen");
      Chat.send("Warps on back to back landings go off together on their own.");
      return 1;
   }
}
