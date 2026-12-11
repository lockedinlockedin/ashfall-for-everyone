package com.notmeower.client.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.utils.RotationUtils;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class RotateCommand implements Command {
   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      root.then(
         ((LiteralArgumentBuilder)ClientCommands.literal("rotate").executes(context -> usage()))
            .then(
               ((RequiredArgumentBuilder)ClientCommands.argument("yaw", FloatArgumentType.floatArg()).executes(context -> usage()))
                  .then(
                     ClientCommands.argument("pitch", FloatArgumentType.floatArg(-90.0F, 90.0F))
                        .executes(context -> rotate(FloatArgumentType.getFloat(context, "yaw"), FloatArgumentType.getFloat(context, "pitch")))
                  )
            )
      );
   }

   private static int usage() {
      Chat.send("rotate <yaw> <pitch>: e.g. rotate 450 -10. Any yaw works; pitch is -90 to 90.");
      return 1;
   }

   private static int rotate(float yaw, float pitch) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         Chat.send("rotate: join a world first");
         return 0;
      } else {
         RotationUtils.face(player, yaw, pitch);
         player.yRotO = player.getYRot();
         player.xRotO = player.getXRot();
         Chat.send(String.format(Locale.ROOT, "Rotated to %s, %s", trim(yaw), trim(pitch)));
         return 1;
      }
   }

   private static String trim(float value) {
      return value == Math.rint(value) ? Integer.toString((int)value) : Float.toString(value);
   }
}
