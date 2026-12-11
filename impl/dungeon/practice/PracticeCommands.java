package com.notmeower.client.impl.dungeon.practice;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.gui.ClickGuiScreen;
import com.notmeower.client.impl.modules.dungeons.LegitAutoRoutesModule;
import com.notmeower.client.impl.modules.settings.PracticeRoomModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
public final class PracticeCommands {
   private PracticeCommands() {
   }

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)practice("speed")
               .then(Commands.argument("speed", IntegerArgumentType.integer(1, 700)).executes(context -> {
                  int speed = IntegerArgumentType.getInteger(context, "speed");
                  onClient(module -> module.speed.set(speed));
                  reply(context, "Speed set to " + speed + ".");
                  return 1;
               })))
            .executes(context -> {
               reply(context, "Your speed is " + (int)PracticeRoomModule.speedStat() + ". Use /speed <number> to change it.");
               return 1;
            })
      );
      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)practice("ping")
               .then(Commands.argument("ms", IntegerArgumentType.integer(0, 500)).executes(context -> {
                  int ms = IntegerArgumentType.getInteger(context, "ms");
                  onClient(module -> module.simulatedPing.set(ms));
                  reply(context, ms == 0 ? "Simulated ping off." : "Simulated ping set to " + ms + "ms.");
                  return 1;
               })))
            .executes(
               context -> {
                  int ms = PracticeRoomModule.simulatedPingMs();
                  reply(
                     context,
                     ms == 0
                        ? "Simulated ping is off. Use /ping <ms> to add some."
                        : "Simulated ping is " + ms + "ms. Use /ping <ms> to change it, or /ping 0 to turn it off."
                  );
                  return 1;
               }
            )
      );
      dispatcher.register((LiteralArgumentBuilder)practice("fly").executes(context -> {
         boolean on = !PracticeRoomModule.flying();
         onClient(module -> module.fly.set(on));
         reply(context, on ? "Flying on." : "Flying off.");
         return 1;
      }));
      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)practice(
                                             "settings"
                                          )
                                          .executes(context -> {
                                             Minecraft minecraft = Minecraft.getInstance();
                                             minecraft.execute(() -> {
                                                ClickGuiScreen gui = ClickGuiScreen.instance();
                                                minecraft.setScreen(gui);
                                                gui.setCategory(Category.SETTINGS);
                                                gui.selectModule(PracticeRoomModule.I);
                                             });
                                             return 1;
                                          }))
                                       .then(
                                          ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("fly").executes(context -> {
                                                boolean on = !PracticeRoomModule.flying();
                                                onClient(module -> module.fly.set(on));
                                                reply(context, on ? "Flying on." : "Flying off.");
                                                return 1;
                                             })).then(
                                                Commands.literal("on").executes(context -> toggle(context, "Flying", true, module -> module.fly.set(true)))
                                             ))
                                             .then(
                                                Commands.literal("off").executes(context -> toggle(context, "Flying", false, module -> module.fly.set(false)))
                                             )
                                       ))
                                    .then(
                                       ((LiteralArgumentBuilder)Commands.literal("bats")
                                             .then(
                                                Commands.literal("on")
                                                   .executes(context -> toggle(context, "Bats flying about", true, module -> module.batsMove.set(true)))
                                             ))
                                          .then(
                                             Commands.literal("off")
                                                .executes(context -> toggle(context, "Bats flying about", false, module -> module.batsMove.set(false)))
                                          )
                                    ))
                                 .then(number("speed", "Speed", 1.0, 700.0, (module, value) -> module.speed.set(value))))
                              .then(number("ping", "Simulated ping", 0.0, 500.0, (module, value) -> module.simulatedPing.set(value))))
                           .then(number("pickup", "Item pickup range", 1.0, 10.0, (module, value) -> module.pickupRange.set(value))))
                        .then(number("etherwarp", "Etherwarp range", 57.0, 61.0, (module, value) -> module.etherwarpRange.set(value))))
                     .then(number("transmission", "Instant Transmission", 8.0, 12.0, (module, value) -> module.transmission.set(value))))
                  .then(number("charges", "Breaker charges", 1.0, 100.0, (module, value) -> module.breakerCharges.set(value))))
               .then(number("recharge", "Breaker recharge", 0.5, 20.0, (module, value) -> module.breakerRecharge.set(value))))
            .then(number("respawn", "Block respawn", 1.0, 120.0, (module, value) -> module.breakerRespawn.set(value)))
      );
      dispatcher.register((LiteralArgumentBuilder)practice("items").executes(PracticeCommands::items));
      dispatcher.register((LiteralArgumentBuilder)practice("i").executes(PracticeCommands::items));
      dispatcher.register((LiteralArgumentBuilder)Commands.literal("item").executes(context -> {
         if (PracticeSession.of(((CommandSourceStack)context.getSource()).getServer()) == null) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().create();
         } else {
            return items(context);
         }
      }));
      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)practice("mark")
                     .then(Commands.literal("wall").executes(context -> mark(context, "wall"))))
                  .then(Commands.literal("crypt").executes(context -> mark(context, "crypt"))))
               .then(Commands.literal("gate").executes(context -> mark(context, "gate"))))
            .then(Commands.literal("clear").executes(context -> {
               PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
               ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
               if (session != null && player != null) {
                  reply(context, session.superboom.clearMarks(player));
                  return 1;
               } else {
                  return 0;
               }
            }))
      );
      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)practice("mob")
                     .executes(context -> mob(context, "Zombie Knight")))
                  .then(((LiteralArgumentBuilder)Commands.literal("remove").executes(context -> {
                     PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
                     ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
                     if (session != null && player != null) {
                        reply(context, session.mobs.remove(player));
                        return 1;
                     } else {
                        return 0;
                     }
                  })).then(Commands.literal("all").executes(PracticeCommands::clearMobs))))
               .then(Commands.literal("clear").executes(PracticeCommands::clearMobs)))
            .then(
               Commands.argument("name", StringArgumentType.greedyString())
                  .suggests((context, builder) -> SharedSuggestionProvider.suggest(StarredMobs.NAMES, builder))
                  .executes(context -> mob(context, StringArgumentType.getString(context, "name").trim()))
            )
      );
      dispatcher.register(
         (LiteralArgumentBuilder)practice("start")
            .then(
               Commands.argument("section", StringArgumentType.word())
                  .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("s1", "s2", "s3", "s4"), builder))
                  .executes(context -> {
                     PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
                     ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
                     if (session != null && player != null) {
                        String section = StringArgumentType.getString(context, "section").toLowerCase(Locale.ROOT);
                        int index = List.of("s1", "s2", "s3", "s4").indexOf(section);
                        if (index < 0) {
                           reply(context, "Use /start s1, s2, s3 or s4.");
                           return 0;
                        } else {
                           String problem = session.startP3(player, index);
                           if (problem != null) {
                              reply(context, problem);
                           }

                           return problem == null ? 1 : 0;
                        }
                     } else {
                        return 0;
                     }
                  })
            )
      );
      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)practice("tpto")
               .then(
                  Commands.literal("set")
                     .then(
                        Commands.argument("name", StringArgumentType.word())
                           .suggests((context, builder) -> SharedSuggestionProvider.suggest(P3Spots.NAMES, builder))
                           .executes(context -> {
                              ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
                              if (player == null) {
                                 return 0;
                              } else {
                                 String name = StringArgumentType.getString(context, "name").toLowerCase(Locale.ROOT);
                                 P3Spots.set(name, player);
                                 reply(context, "Saved " + name + ".");
                                 return 1;
                              }
                           })
                     )
               ))
            .then(Commands.argument("name", StringArgumentType.greedyString()).suggests((context, builder) -> {
               PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
               return SharedSuggestionProvider.suggest(session == null ? List.of() : session.teleportNames(), builder);
            }).executes(context -> {
               PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
               ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
               if (session != null && player != null) {
                  String problem = session.teleportTo(player, StringArgumentType.getString(context, "name"));
                  if (problem != null) {
                     reply(context, problem);
                  }

                  return problem == null ? 1 : 0;
               } else {
                  return 0;
               }
            }))
      );
      dispatcher.register((LiteralArgumentBuilder)((LiteralArgumentBuilder)practice("reset").executes(context -> {
         PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
         ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
         if (session != null && player != null) {
            session.reset(player);
            LegitAutoRoutesModule.practiceReset();
            reply(context, session.build.layout() == null ? "Room reset." : "Dungeon reset.");
            return 1;
         } else {
            return 0;
         }
      })).then(Commands.argument("room", StringArgumentType.greedyString()).suggests((context, builder) -> {
         PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
         return SharedSuggestionProvider.suggest(session == null ? List.of() : session.roomNames(), builder);
      }).executes(context -> {
         PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
         if (session == null) {
            return 0;
         } else {
            reply(context, session.resetRoom(StringArgumentType.getString(context, "room")));
            LegitAutoRoutesModule.practiceReset();
            return 1;
         }
      })));
   }

   private static int clearMobs(CommandContext<CommandSourceStack> context) {
      PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
      ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
      if (session != null && player != null) {
         reply(context, session.mobs.clear(player));
         return 1;
      } else {
         return 0;
      }
   }

   private static int items(CommandContext<CommandSourceStack> context) {
      PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
      ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
      if (session != null && player != null) {
         player.openMenu(PracticeItems.menu(session.breaker.charges(), session.breaker.max()));
         return 1;
      } else {
         return 0;
      }
   }

   private static int mob(CommandContext<CommandSourceStack> context, String text) {
      PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
      ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
      if (session != null && player != null && !text.isEmpty()) {
         String[] words = text.split("\\s+");
         int numbers = 0;

         while (numbers < 2 && numbers < words.length - 1 && words[words.length - 1 - numbers].matches("\\d{1,4}")) {
            numbers++;
         }

         String name = String.join(" ", (CharSequence[])Arrays.copyOf(words, words.length - numbers));
         if (numbers == 0) {
            reply(context, session.mobs.add(player, name));
            return 1;
         } else {
            int count;
            int radius;
            if (numbers == 2) {
               count = Integer.parseInt(words[words.length - 2]);
               radius = Integer.parseInt(words[words.length - 1]);
            } else {
               count = Integer.parseInt(words[words.length - 1]);
               radius = 2;
            }

            reply(context, session.mobs.add(player, name, count, radius));
            return 1;
         }
      } else {
         return 0;
      }
   }

   private static int mark(CommandContext<CommandSourceStack> context, String kind) {
      PracticeSession session = PracticeSession.of(((CommandSourceStack)context.getSource()).getServer());
      ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayer();
      if (session != null && player != null) {
         reply(context, session.superboom.mark(player, kind));
         return 1;
      } else {
         return 0;
      }
   }

   static LiteralArgumentBuilder<CommandSourceStack> practice(String name) {
      return (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal(name)
         .requires(source -> source.getPlayer() != null && PracticeSession.of(source.getServer()) != null);
   }

   private static int toggle(CommandContext<CommandSourceStack> context, String what, boolean on, Consumer<PracticeRoomModule> change) {
      onClient(change);
      reply(context, what + (on ? " on." : " off."));
      return 1;
   }

   private static LiteralArgumentBuilder<CommandSourceStack> number(
      String name, String label, double min, double max, BiConsumer<PracticeRoomModule, Double> set
   ) {
      return (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal(name)
         .then(Commands.argument("value", DoubleArgumentType.doubleArg(min, max)).executes(context -> {
            double value = DoubleArgumentType.getDouble(context, "value");
            onClient(module -> set.accept(module, value));
            String shown = value == Math.rint(value) ? String.valueOf((long)value) : String.valueOf(value);
            reply(context, label + " set to " + shown + ".");
            return 1;
         }));
   }

   private static void onClient(Consumer<PracticeRoomModule> change) {
      PracticeRoomModule module = PracticeRoomModule.I;
      if (module != null) {
         Minecraft.getInstance().execute(() -> change.accept(module));
      }
   }

   static void reply(CommandContext<CommandSourceStack> context, String line) {
      ((CommandSourceStack)context.getSource()).sendSystemMessage(Component.literal(line));
   }
}
