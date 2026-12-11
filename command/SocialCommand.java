package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.gui.PartyFinderScreen;
import com.notmeower.client.impl.modules.utility.SocialModule;
import com.notmeower.client.impl.social.RavenNames;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class SocialCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(ClientCommands.literal("party").executes(context -> openPartyFinder()));
      root.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("customname").executes(context -> customName("")))
            .then(
               ClientCommands.argument("name", StringArgumentType.greedyString())
                  .executes(context -> customName(StringArgumentType.getString(context, "name")))
            )
      );
   }

   private static int openPartyFinder() {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.execute(() -> minecraft.setScreen(new PartyFinderScreen(null)));
      return 1;
   }

   private static int customName(String raw) {
      SocialModule social = SocialModule.I;
      if (social != null && social.isEnabled()) {
         String rejection = social.applyCustomName(raw);
         if (rejection != null) {
            Chat.error(rejection);
            return 0;
         } else {
            if (raw != null && !raw.isBlank()) {
               Chat.send(Component.literal("Others now see: ").append(RavenNames.parse(raw.trim())));
            } else {
               Chat.success("Custom name cleared. Others see your own name again.");
            }

            return 1;
         }
      } else {
         Chat.error("Turn on Social first (Utility > Social).");
         return 0;
      }
   }
}
