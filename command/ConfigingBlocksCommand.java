package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.misc.ConfigingBlocksModule;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

public final class ConfigingBlocksCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      RequiredArgumentBuilder<FabricClientCommandSource, String> block = ClientCommands.argument("block", StringArgumentType.greedyString())
         .suggests((context, builder) -> {
            for (Block candidate : BuiltInRegistries.BLOCK) {
               CommandHandler.offer(builder, BuiltInRegistries.BLOCK.getKey(candidate).toString());
            }

            return builder.buildFuture();
         });
      root.then(
         ((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("cb").executes(context -> {
               Chat.send("cb: use .cb select <block> or .cb em");
               return 1;
            })).then(ClientCommands.literal("em").executes(context -> editMode())))
            .then(ClientCommands.literal("select").then(block.executes(context -> select(StringArgumentType.getString(context, "block")))))
      );
   }

   private static int editMode() {
      ConfigingBlocksModule module = ConfigingBlocksModule.I;
      if (module != null && module.isEnabled()) {
         Chat.send("configing blocks: edit mode " + (module.toggleEditMode() ? "on" : "off"));
         return 1;
      } else {
         Chat.error("configing blocks is off, select a block first");
         return 0;
      }
   }

   private static int select(String raw) {
      ConfigingBlocksModule module = ConfigingBlocksModule.I;
      if (module == null) {
         Chat.error("configing blocks is unavailable");
         return 0;
      } else {
         String input = raw.trim().toLowerCase(Locale.ROOT);
         Identifier id = Identifier.tryParse(input);
         Block block = id == null ? null : (Block)BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
         if (block != null && !block.defaultBlockState().isAir()) {
            module.select(block);
            if (!module.isEnabled()) {
               module.setEnabled(true);
            }

            Chat.send("configing blocks: selected " + BuiltInRegistries.BLOCK.getKey(block));
            return 1;
         } else {
            Chat.error("no block called " + input);
            return 0;
         }
      }
   }
}
