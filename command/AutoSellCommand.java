package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.modules.macros.AutoSellModule;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

public final class AutoSellCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      this.buildAutoSell(root);
      this.buildProtectItem(root);
   }

   private void buildAutoSell(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> autosell = ClientCommands.literal("autosell");
      autosell.executes(context -> {
         Chat.send("Auto sell: ,autosell add [item], ,autosell remove <item>, ,autosell clear, ,autosell list");
         return 1;
      });
      autosell.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("add").executes(context -> add(heldItemName())))
            .then(
               ClientCommands.argument("item", StringArgumentType.greedyString())
                  .executes(context -> add(StringArgumentType.getString(context, "item").toLowerCase(Locale.ROOT)))
            )
      );
      autosell.then(ClientCommands.literal("remove").then(ClientCommands.argument("item", StringArgumentType.greedyString()).executes(context -> {
         String item = StringArgumentType.getString(context, "item");
         if (missing()) {
            return 1;
         } else if (!module().removeFromSellList(item)) {
            Chat.send(item + " isn't in the Auto sell list.");
            return 1;
         } else {
            Chat.send("Removed " + item + " from the Auto sell list.");
            return 1;
         }
      })));
      autosell.then(ClientCommands.literal("clear").executes(context -> {
         if (missing()) {
            return 1;
         } else {
            module().clearSellList();
            Chat.send("Auto sell list cleared.");
            return 1;
         }
      }));
      autosell.then(ClientCommands.literal("list").executes(context -> {
         if (missing()) {
            return 1;
         } else {
            List<String> entries = module().sellList();
            if (entries.isEmpty()) {
               Chat.send("Auto sell list is empty");
               return 1;
            } else {
               Chat.send("Auto sell list:");

               for (int from = 0; from < entries.size(); from += 10) {
                  Chat.send(String.join(", ", entries.subList(from, Math.min(entries.size(), from + 10))));
               }

               return 1;
            }
         }
      }));
      root.then(autosell);
   }

   private void buildProtectItem(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> protect = ClientCommands.literal("protectitem");
      protect.executes(context -> {
         String name = heldProtectName();
         if (name == null) {
            Chat.send("Hold the item you want to protect, then run ,protectitem.");
            return 1;
         } else if (missing()) {
            return 1;
         } else if (!module().addToProtectList(name)) {
            Chat.send(name + " is already protected from Auto Sell.");
            return 1;
         } else {
            Chat.send("Protecting " + name + " from Auto Sell.");
            return 1;
         }
      });
      protect.then(ClientCommands.literal("remove").then(ClientCommands.argument("item", StringArgumentType.greedyString()).executes(context -> {
         String item = StringArgumentType.getString(context, "item");
         if (missing()) {
            return 1;
         } else if (!module().removeFromProtectList(item)) {
            Chat.send(item + " isn't on your protect list (the built-in ones cannot be removed).");
            return 1;
         } else {
            Chat.send("Removed " + item + " from your protect list.");
            return 1;
         }
      })));
      protect.then(ClientCommands.literal("clear").executes(context -> {
         if (missing()) {
            return 1;
         } else {
            module().clearProtectList();
            Chat.send("Your protect list is cleared (the built-in protections still hold).");
            return 1;
         }
      }));
      protect.then(ClientCommands.literal("list").executes(context -> {
         if (missing()) {
            return 1;
         } else {
            List<String> entries = module().protectList();
            if (entries.isEmpty()) {
               Chat.send("Your protect list is empty. The built-in protections still hold.");
               return 1;
            } else {
               Chat.send("Your protect list:");

               for (int from = 0; from < entries.size(); from += 10) {
                  Chat.send(String.join(", ", entries.subList(from, Math.min(entries.size(), from + 10))));
               }

               return 1;
            }
         }
      }));
      root.then(protect);
   }

   private static int add(String lowercase) {
      if (lowercase == null) {
         Chat.send("Hold an item or type its name to add it to Auto sell.");
         return 1;
      } else if (missing()) {
         return 1;
      } else if (!module().addToSellList(lowercase)) {
         Chat.send(lowercase + " is already in the Auto sell list.");
         return 1;
      } else {
         Chat.send("Added " + lowercase + " to the Auto sell list.");
         return 1;
      }
   }

   private static String heldItemName() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return null;
      } else {
         ItemStack held = self.getMainHandItem();
         return held != null && !held.isEmpty() ? AutoSellModule.strip(held.getHoverName().getString()).toLowerCase(Locale.ROOT) : null;
      }
   }

   private static String heldProtectName() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return null;
      } else {
         ItemStack held = self.getMainHandItem();
         if (held != null && !held.isEmpty()) {
            String name = AutoSellModule.cleanItemName(AutoSellModule.strip(held.getHoverName().getString()));
            return name.isEmpty() ? null : name;
         } else {
            return null;
         }
      }
   }

   private static AutoSellModule module() {
      AutoSellModule module = AutoSellModule.I;
      if (module == null) {
         Chat.error("Auto Sell", "the Auto Sell module is not loaded.");
      }

      return module;
   }

   private static boolean missing() {
      return module() == null;
   }
}
