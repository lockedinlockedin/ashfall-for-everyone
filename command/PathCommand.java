package com.notmeower.client.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.notmeower.client.api.commands.Command;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.movement.PathfinderModule;
import com.notmeower.client.pathfind.Autopilot;
import com.notmeower.client.pathfind.Avoid;
import com.notmeower.client.pathfind.PathPlan;
import com.notmeower.client.pathfind.Pathfinder;
import com.notmeower.client.pathfind.Avoid.Zone;
import com.notmeower.client.pathfind.tasks.ChestRun;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class PathCommand implements Command {
   private static final int DEFAULT_DOOR_RADIUS = 32;
   private static final double LOOK_REACH = 256.0;

   @Override
   public void build(LiteralArgumentBuilder<FabricClientCommandSource> root) {
      LiteralArgumentBuilder<FabricClientCommandSource> path = (LiteralArgumentBuilder<FabricClientCommandSource>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                                       "path"
                                    )
                                    .executes(context -> help()))
                                 .then(ClientCommands.literal("to").then(coordinates())))
                              .then(ClientCommands.literal("look").executes(context -> pathToLook())))
                           .then(ClientCommands.literal("stop").executes(context -> stop())))
                        .then(ClientCommands.literal("status").executes(context -> status())))
                     .then(ClientCommands.literal("chest").executes(context -> chestPatrol())))
                  .then(ClientCommands.literal("loot").executes(context -> loot())))
               .then(
                  ((LiteralArgumentBuilder)ClientCommands.literal("door").executes(context -> door(32)))
                     .then(
                        ClientCommands.argument("radius", IntegerArgumentType.integer(4, 128))
                           .suggests(defaultOf(32))
                           .executes(context -> door(IntegerArgumentType.getInteger(context, "radius")))
                     )
               ))
            .then(
               ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("avoid")
                           .then(ClientCommands.literal("clear").executes(context -> clearZones())))
                        .then(ClientCommands.literal("list").executes(context -> listZones())))
                     .then(
                        ClientCommands.literal("add")
                           .then(
                              ClientCommands.argument("x", StringArgumentType.word())
                                 .suggests(axis(0))
                                 .then(
                                    ClientCommands.argument("y", StringArgumentType.word())
                                       .suggests(axis(1))
                                       .then(
                                          ClientCommands.argument("z", StringArgumentType.word())
                                             .suggests(axis(2))
                                             .then(
                                                ClientCommands.argument("radius", DoubleArgumentType.doubleArg(0.5, 128.0))
                                                   .then(
                                                      ClientCommands.argument("priority", DoubleArgumentType.doubleArg(0.1, 10.0))
                                                         .executes(context -> addZone(context, DoubleArgumentType.getDouble(context, "priority"), false))
                                                   )
                                             )
                                       )
                                 )
                           )
                     ))
                  .then(
                     ClientCommands.literal("block")
                        .then(
                           ClientCommands.argument("x", StringArgumentType.word())
                              .suggests(axis(0))
                              .then(
                                 ClientCommands.argument("y", StringArgumentType.word())
                                    .suggests(axis(1))
                                    .then(
                                       ClientCommands.argument("z", StringArgumentType.word())
                                          .suggests(axis(2))
                                          .then(
                                             ClientCommands.argument("radius", DoubleArgumentType.doubleArg(0.5, 128.0))
                                                .executes(context -> addZone(context, 10.0, true))
                                          )
                                    )
                              )
                        )
                  )
            ))
         .then(coordinates());
      root.then(path);
   }

   private static RequiredArgumentBuilder<FabricClientCommandSource, String> coordinates() {
      return (RequiredArgumentBuilder<FabricClientCommandSource, String>)ClientCommands.argument("x", BlockCoordinateArgument.INSTANCE)
         .suggests(axis(0))
         .then(
            ClientCommands.argument("y", BlockCoordinateArgument.INSTANCE)
               .suggests(axis(1))
               .then(ClientCommands.argument("z", BlockCoordinateArgument.INSTANCE).suggests(axis(2)).executes(PathCommand::pathTo))
         );
   }

   static SuggestionProvider<FabricClientCommandSource> axis(int index) {
      return (context, builder) -> {
         BlockPos at = lookingAt();
         if (at == null) {
            Minecraft minecraft = Minecraft.getInstance();
            at = minecraft.player == null ? null : minecraft.player.blockPosition();
         }

         if (at != null) {
            CommandHandler.offer(builder, String.valueOf(index == 0 ? at.getX() : (index == 1 ? at.getY() : at.getZ())));
         }

         CommandHandler.offer(builder, "~");
         return builder.buildFuture();
      };
   }

   private static SuggestionProvider<FabricClientCommandSource> defaultOf(int value) {
      return (context, builder) -> {
         CommandHandler.offer(builder, String.valueOf(value));
         return builder.buildFuture();
      };
   }

   private static PathfinderModule armed() {
      PathfinderModule module = PathfinderModule.I;
      if (module == null) {
         Chat.send("Pathfinder module missing.");
         return null;
      } else {
         if (!module.isEnabled()) {
            module.setEnabled(true);
         }

         module.applyConfig();
         return module;
      }
   }

   private static int help() {
      Chat.send("path: <x y z> | to <x y z> | look | stop | status | chest | loot | door [r] | avoid add|block|clear|list");
      Chat.send("coordinates take ~ for here and ~12 for twelve from here.");
      return 1;
   }

   private static int pathTo(CommandContext<FabricClientCommandSource> context) {
      BlockPos destination = readPos(context);
      return destination == null ? 0 : routeTo(destination);
   }

   private static int pathToLook() {
      BlockPos at = lookingAt();
      if (at == null) {
         Chat.send("Not looking at a block.");
         return 0;
      } else {
         return routeTo(at);
      }
   }

   private static int routeTo(BlockPos destination) {
      if (armed() == null) {
         return 0;
      } else if (!Autopilot.goTo(destination)) {
         Chat.send("No route: " + Autopilot.failure() + ".");
         return 0;
      } else if (Autopilot.arrived()) {
         Chat.send("Already there.");
         return 1;
      } else {
         PathPlan plan = Pathfinder.plan();
         if (plan != null && !Autopilot.openingDoor()) {
            Logger.info("path routing, to=" + destination.toShortString() + " keypoints=" + plan.waypoints().size() + " complete=" + plan.complete());
            Chat.send(
               String.format(
                  "Routing to %d %d %d: %.0f blocks, ~%.0fs%s",
                  destination.getX(),
                  destination.getY(),
                  destination.getZ(),
                  plan.length(),
                  Pathfinder.routeSeconds(),
                  plan.complete() ? "" : " (partial, keeps going when it gets there)"
               )
            );
            return 1;
         } else {
            Chat.send(String.format("Routing to %d %d %d, opening a door in the way first.", destination.getX(), destination.getY(), destination.getZ()));
            return 1;
         }
      }
   }

   private static BlockPos lookingAt() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         Vec3 eye = minecraft.player.getEyePosition();
         Vec3 end = eye.add(minecraft.player.getLookAngle().scale(256.0));
         BlockHitResult hit = minecraft.level.clip(new ClipContext(eye, end, Block.OUTLINE, Fluid.NONE, minecraft.player));
         return hit.getType() == Type.BLOCK ? hit.getBlockPos().relative(hit.getDirection()) : null;
      } else {
         return null;
      }
   }

   private static int stop() {
      Autopilot.stop();
      Chat.send("Stopped.");
      return 1;
   }

   private static int status() {
      if (ChestRun.active()) {
         Chat.send(String.format("Loot run%s: %d opened, %d in sight.", ChestRun.patrolling() ? " (patrolling)" : "", ChestRun.opened(), ChestRun.found()));
      }

      if (Autopilot.openingDoor()) {
         Chat.send("Opening a door.");
      }

      PathPlan plan = Pathfinder.plan();
      if (plan == null) {
         Chat.send(Autopilot.active() ? "No route running." : "Idle.");
         return 1;
      } else {
         Chat.send(
            String.format(
               "Walking to %s: %.0f blocks, ~%.0fs left%s.",
               Pathfinder.goal() == null ? "?" : Pathfinder.goal().toShortString(),
               plan.length(),
               Pathfinder.remainingSeconds(),
               plan.complete() ? "" : " (partial)"
            )
         );
         return 1;
      }
   }

   private static int loot() {
      if (armed() == null) {
         return 0;
      } else if (!ChestRun.start()) {
         Chat.send(ChestRun.failure() + ".");
         return 0;
      } else {
         Chat.send(String.format("Looting %d container%s.", ChestRun.found(), ChestRun.found() == 1 ? "" : "s"));
         return 1;
      }
   }

   private static int chestPatrol() {
      if (armed() == null) {
         return 0;
      } else {
         ChestRun.patrol();
         Chat.send("Looting every chest it can find. Press a movement key to stop.");
         return 1;
      }
   }

   private static int door(int radius) {
      if (armed() == null) {
         return 0;
      } else if (!Autopilot.openDoor(radius)) {
         Chat.send(Autopilot.failure() + ".");
         return 0;
      } else {
         Chat.send("Opening the nearest door within " + radius + " blocks.");
         return 1;
      }
   }

   private static int addZone(CommandContext<FabricClientCommandSource> context, double priority, boolean hard) {
      BlockPos centre = readPos(context);
      if (centre == null) {
         return 0;
      } else {
         double radius = DoubleArgumentType.getDouble(context, "radius");
         Avoid.add(new Zone(centre, radius, priority, hard, "manual"));
         Chat.send(
            String.format("Avoiding %d %d %d r=%.1f %s", centre.getX(), centre.getY(), centre.getZ(), radius, hard ? "(impassable)" : "priority " + priority)
         );
         return 1;
      }
   }

   static BlockPos readPos(CommandContext<FabricClientCommandSource> context) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         Chat.send("Not in a world.");
         return null;
      } else {
         BlockPos self = minecraft.player.blockPosition();

         try {
            return new BlockPos(
               coordinate(StringArgumentType.getString(context, "x"), self.getX()),
               coordinate(StringArgumentType.getString(context, "y"), self.getY()),
               coordinate(StringArgumentType.getString(context, "z"), self.getZ())
            );
         } catch (NumberFormatException var4) {
            Chat.send("Coordinates must be whole numbers, or ~ / ~n relative to you.");
            return null;
         }
      }
   }

   private static int coordinate(String token, int origin) {
      if (!token.startsWith("~")) {
         return Integer.parseInt(token);
      } else {
         String offset = token.substring(1);
         return origin + (offset.isEmpty() ? 0 : Integer.parseInt(offset));
      }
   }

   private static int clearZones() {
      int count = Avoid.count();
      Avoid.clear();
      Chat.send("Cleared " + count + " avoid zones.");
      return 1;
   }

   private static int listZones() {
      List<Zone> zones = Avoid.all();
      if (zones.isEmpty()) {
         Chat.send("No avoid zones.");
         return 1;
      } else {
         Chat.send(zones.size() + " avoid zone(s):");

         for (Zone zone : zones) {
            Chat.send(
               String.format(
                  "  %d %d %d  r=%.1f  %s  [%s]",
                  zone.center().getX(),
                  zone.center().getY(),
                  zone.center().getZ(),
                  zone.radius(),
                  zone.hard() ? "impassable" : "priority " + zone.priority(),
                  zone.label()
               )
            );
         }

         return 1;
      }
   }
}
