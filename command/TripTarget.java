package com.notmeower.client.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.notmeower.client.api.commands.CommandHandler;
import com.notmeower.client.etherpath.dungeon.DungeonMap;
import com.notmeower.client.impl.dungeon.bloodblink.RoofMelon;
import com.notmeower.client.impl.dungeon.rooms.Room;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

record TripTarget(BlockPos block, BlockPos melon, Room room, TripWords words) {
   private static final Pattern COORDINATE = Pattern.compile("~?-?\\d*(\\.\\d+)?");

   static TripTarget read(CommandContext<FabricClientCommandSource> context, boolean standOn, Consumer<String> say) {
      String first = StringArgumentType.getString(context, "x");
      if (coordinate(first)) {
         if (optional(context, "z") == null) {
            say.accept("give x y z, or a room's name");
            return null;
         } else {
            BlockPos block = PathCommand.readPos(context);
            if (block == null) {
               return null;
            } else {
               TripWords words = TripWords.read(context, say);
               return words == null ? null : new TripTarget(block, block, null, words);
            }
         }
      } else {
         List<String> rest = new ArrayList();

         for (String name : new String[]{"y", "z", "words"}) {
            String word = optional(context, name);
            if (word != null) {
               rest.add(word);
            }
         }

         TripWords words = TripWords.parse(String.join(" ", rest), say);
         if (words == null) {
            return null;
         } else {
            Minecraft minecraft = Minecraft.getInstance();
            ClientLevel var15 = minecraft.level;
            if (var15 instanceof ClientLevel && minecraft.player != null) {
               DungeonMap.scan(var15);
               Room room = room(first);
               if (room == null) {
                  say.accept(
                     DungeonMap.any()
                        ? "no room called " + first + " found yet, it may not have loaded"
                        : "\"" + first + "\" isn't a coordinate, and you're not in a dungeon"
                  );
                  return null;
               } else {
                  BlockPos melon = RoofMelon.pick(var15, room, minecraft.player.position());
                  if (melon == null) {
                     say.accept(
                        RoofMelon.loaded(var15, room)
                           ? "the " + room.data().name() + " room has no melon on its roof"
                           : (
                              room.located()
                                 ? "the " + room.data().name() + " room hasn't loaded in yet — get nearer to it"
                                 : "the " + room.data().name() + " room hasn't loaded in far enough to find its melon"
                           )
                     );
                     return null;
                  } else {
                     return new TripTarget(standOn ? melon : melon.above(), melon, room, words);
                  }
               }
            } else {
               say.accept("not in a world");
               return null;
            }
         }
      }
   }

   private static Room room(String typed) {
      String want = squash(typed);
      Room prefix = null;
      int prefixes = 0;

      for (Room room : DungeonMap.rooms()) {
         String name = squash(room.data().name());
         if (name.equals(want)) {
            return room;
         }

         if (!want.isEmpty() && name.startsWith(want)) {
            prefix = room;
            prefixes++;
         }
      }

      return prefixes == 1 ? prefix : null;
   }

   private static String squash(String name) {
      StringBuilder out = new StringBuilder(name.length());

      for (int i = 0; i < name.length(); i++) {
         char c = Character.toLowerCase(name.charAt(i));
         if (Character.isLetterOrDigit(c)) {
            out.append(c);
         }
      }

      return out.toString();
   }

   static boolean coordinate(String word) {
      return !word.isEmpty() && COORDINATE.matcher(word).matches();
   }

   private static String optional(CommandContext<FabricClientCommandSource> context, String name) {
      try {
         return StringArgumentType.getString(context, name);
      } catch (IllegalArgumentException var3) {
         return null;
      }
   }

   static SuggestionProvider<FabricClientCommandSource> first() {
      SuggestionProvider<FabricClientCommandSource> axis = PathCommand.axis(0);
      return (context, builder) -> {
         for (Room room : DungeonMap.rooms()) {
            CommandHandler.offer(builder, squash(room.data().name()));
         }

         return axis.getSuggestions(context, builder);
      };
   }

   static SuggestionProvider<FabricClientCommandSource> after(int axis) {
      SuggestionProvider<FabricClientCommandSource> coordinates = PathCommand.axis(axis);
      return (context, builder) -> {
         if (coordinate(StringArgumentType.getString(context, "x"))) {
            return coordinates.getSuggestions(context, builder);
         } else {
            CommandHandler.offer(builder, "melon");
            CommandHandler.offer(builder, "dtend");
            CommandHandler.offer(builder, "queue");
            return builder.buildFuture();
         }
      };
   }

   String describe() {
      return this.room == null ? this.block.toShortString() : "the " + this.room.data().name() + " room's roof melon";
   }

   BlockPos melonNow(Minecraft minecraft) {
      if (this.room != null) {
         ClientLevel live = minecraft.level;
         if (live instanceof ClientLevel && minecraft.player != null && RoofMelon.loaded(live, this.room)) {
            BlockPos livex = RoofMelon.pick(live, this.room, minecraft.player.position());
            return livex == null ? this.melon : livex;
         }
      }

      return this.melon;
   }
}
