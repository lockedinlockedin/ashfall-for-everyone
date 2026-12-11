package com.notmeower.client.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.utils.ItemTags;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

public final class GetSbIdCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(ClientCommands.literal("getsbid").executes(context -> {
         print();
         return 1;
      }));
   }

   private static void print() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null) {
         ItemStack held = self.getItemInHand(InteractionHand.MAIN_HAND);
         if (held.isEmpty()) {
            Chat.send("getsbid: nothing in your main hand");
         } else {
            String name = held.getHoverName().getString();
            String id = ItemTags.skyblockId(held);
            String category = ItemTags.skyblockCategory(held);
            Identifier item = BuiltInRegistries.ITEM.getKey(held.getItem());
            Chat.send("getsbid: " + name);
            if (id.isEmpty()) {
               String fallback = normalise(name);
               copy(minecraft, fallback);
               Chat.send("  no SkyBlock id, copied the name as " + fallback);
            } else {
               copy(minecraft, id);
               Chat.send("  sbid: " + id + "  (copied)");
            }

            Chat.send("  category: " + (category.isEmpty() ? "none" : category) + "   item: " + (item == null ? "?" : item.toString()));
         }
      }
   }

   private static String normalise(String text) {
      return text.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
   }

   private static void copy(Minecraft minecraft, String text) {
      minecraft.keyboardHandler.setClipboard(text);
   }
}
