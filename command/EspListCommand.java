package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.render.BlockEspModule;
import com.notmeower.client.impl.modules.render.ItemEspModule;
import com.notmeower.client.impl.modules.render.MobEspModule;
import com.notmeower.client.impl.utils.EspList;
import com.notmeower.client.impl.utils.IdList;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public final class EspListCommand implements Command {
   private static final EspListCommand.Target BLOCKS = new EspListCommand.Target("blockesp", "block", "Block ESP", new Supplier<EspList>() {
      public EspList get() {
         return BlockEspModule.I == null ? null : BlockEspModule.I.blocks();
      }
   }, new Supplier<String>() {
      public String get() {
         return BlockEspModule.looked();
      }
   }, "Look at a block, or name one:", true);
   private static final EspListCommand.Target ITEMS = new EspListCommand.Target("itemesp", "item", "Item ESP", new Supplier<EspList>() {
      public EspList get() {
         return ItemEspModule.I == null ? null : ItemEspModule.I.items();
      }
   }, new Supplier<String>() {
      public String get() {
         return ItemEspModule.held();
      }
   }, "Hold an item, or name one:", false);
   private static final EspListCommand.Target MOBS = new EspListCommand.Target("mobesp", "mob", "Mob ESP", new Supplier<EspList>() {
      public EspList get() {
         return MobEspModule.I == null ? null : MobEspModule.I.mobs();
      }
   }, new Supplier<String>() {
      public String get() {
         return MobEspModule.looked();
      }
   }, "Look at a mob, or name one:", false);

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      for (EspListCommand.Target target : new EspListCommand.Target[]{BLOCKS, ITEMS, MOBS}) {
         root.then(tree(target));
      }
   }

   private static LiteralArgumentBuilder<FabricClientCommandSource> tree(EspListCommand.Target target) {
      LiteralArgumentBuilder<FabricClientCommandSource> node = ClientCommands.literal(target.command());
      String c = "," + target.command();
      node.executes(context -> {
         Chat.send(target.plural() + ": " + c + " add [" + target.noun() + "], " + c + " remove <" + target.noun() + ">, " + c + " clear, " + c + " list");
         return 1;
      });
      node.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("add").executes(context -> add(target, (String)target.looked().get(), true)))
            .then(
               ClientCommands.argument(target.noun(), StringArgumentType.greedyString())
                  .suggests(registry(target))
                  .executes(context -> add(target, StringArgumentType.getString(context, target.noun()), false))
            )
      );
      node.then(
         ClientCommands.literal("remove")
            .then(
               ClientCommands.argument(target.noun(), StringArgumentType.greedyString())
                  .suggests(listed(target))
                  .executes(context -> remove(target, StringArgumentType.getString(context, target.noun())))
            )
      );
      node.then(ClientCommands.literal("clear").executes(context -> {
         EspList list = list(target);
         if (list == null) {
            return 1;
         } else {
            list.clear();
            Chat.send(target.plural() + " list cleared.");
            return 1;
         }
      }));
      node.then(ClientCommands.literal("list").executes(context -> {
         EspList list = list(target);
         if (list == null) {
            return 1;
         } else {
            List<String> entries = new ArrayList(list.ids());
            if (entries.isEmpty()) {
               Chat.send(target.plural() + " list is empty");
               return 1;
            } else {
               Chat.send(target.plural() + " list:");

               for (int from = 0; from < entries.size(); from += 10) {
                  Chat.send(String.join(", ", entries.subList(from, Math.min(entries.size(), from + 10))));
               }

               return 1;
            }
         }
      }));
      return node;
   }

   private static int add(EspListCommand.Target target, String raw, boolean bare) {
      EspList list = list(target);
      if (list == null) {
         return 1;
      } else if (raw != null && !raw.isBlank()) {
         String id = raw.trim().toLowerCase(Locale.ROOT);
         if (target.checkBlock() && !bare && !knownBlock(id)) {
            Chat.error("no block called \"" + id + "\". Use the vanilla id, like stone or chest.");
            return 1;
         } else if (!list.add(id)) {
            Chat.send(id + " is already in the " + target.plural() + " list.");
            return 1;
         } else {
            Chat.send("Added " + id + " to the " + target.plural() + " list.");
            return 1;
         }
      } else {
         Chat.send(target.bareHint() + " ," + target.command() + " add <" + target.noun() + ">");
         return 1;
      }
   }

   private static int remove(EspListCommand.Target target, String raw) {
      EspList list = list(target);
      if (list == null) {
         return 1;
      } else {
         String id = raw.trim().toLowerCase(Locale.ROOT);
         if (!list.remove(id)) {
            Chat.send(id + " isn't in the " + target.plural() + " list.");
            return 1;
         } else {
            Chat.send("Removed " + id + " from the " + target.plural() + " list.");
            return 1;
         }
      }
   }

   private static EspList list(EspListCommand.Target target) {
      EspList list = (EspList)target.list().get();
      if (list == null) {
         Chat.error(target.plural() + " is not loaded.");
      }

      return list;
   }

   private static boolean knownBlock(String id) {
      Set<String> parsed = IdList.parse(id);
      if (parsed.size() != 1) {
         return false;
      } else {
         Identifier key = Identifier.tryBuild("minecraft", (String)parsed.iterator().next());
         return key != null && BuiltInRegistries.BLOCK.getOptional(key).isPresent();
      }
   }

   private static SuggestionProvider<FabricClientCommandSource> listed(EspListCommand.Target target) {
      return (context, builder) -> {
         EspList list = (EspList)target.list().get();
         if (list != null) {
            for (String id : list.ids()) {
               CommandHandler.offer(builder, id);
            }
         }

         return builder.buildFuture();
      };
   }

   private static SuggestionProvider<FabricClientCommandSource> registry(EspListCommand.Target target) {
      return (context, builder) -> {
         if (!builder.getRemaining().isEmpty()) {
            for (Identifier key : target == BLOCKS
               ? BuiltInRegistries.BLOCK.keySet()
               : (target == ITEMS ? BuiltInRegistries.ITEM.keySet() : BuiltInRegistries.ENTITY_TYPE.keySet())) {
               CommandHandler.offer(builder, key.getPath());
            }
         }

         return builder.buildFuture();
      };
   }

   private record Target(String command, String noun, String plural, Supplier<EspList> list, Supplier<String> looked, String bareHint, boolean checkBlock) {
   }
}
