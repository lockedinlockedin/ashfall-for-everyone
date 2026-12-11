package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.maker.MakerLayout;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.Placed;
import com.notmeower.client.impl.dungeon.rooms.RoomPlacement;
import com.notmeower.client.impl.dungeon.rooms.RoomRotation;
import com.notmeower.client.impl.dungeon.rooms.RoomPlacement.Source;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.LevelSettings.DifficultySettings;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;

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
public final class PracticeRoom {
   public static final String LEVEL_ID = "ashfall-dungeon-room";
   public static final String MAKER_ID = "ashfall-dungeon-maker";
   private static final int PLACE_FLAGS = 818;
   private static volatile PracticeRoom.Pending pending;
   private static volatile MakerLayout played;
   private static volatile BlockPos arrival;
   private static final String MARKER = "ashfall-room.txt";
   private static final String LAYOUT_MARKER = "ashfall-layout.json";

   private PracticeRoom() {
   }

   public static void install() {
      ServerLifecycleEvents.SERVER_STARTED.register(PracticeRoom::onServerStarted);
      PracticeHooks.install();
      ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> onJoin(handler.player, server));
      ServerPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, server) -> {
         if (PracticeSession.of(server) != null) {
            PracticeInventory.save(handler.player);
         }
      });
   }

   public static String open(DungeonRoomFile$Entry entry, Screen back) {
      DungeonRoomFile$Loaded room;
      try {
         room = DungeonRoomFile.load(entry);
      } catch (Exception var4) {
         Logger.error("practice room unreadable, room=" + entry.name() + ", error=" + var4);
         return "Could not read " + entry.name() + ".";
      }

      played = null;
      return create("ashfall-dungeon-room", "Dungeon Room: " + entry.name(), new PracticeRoom.Pending(room, null), back);
   }

   public static MakerLayout takePlayed() {
      MakerLayout layout = played;
      played = null;
      return layout;
   }

   public static String open(MakerLayout layout, Screen back) {
      if (layout.rooms().isEmpty()) {
         return "Place a room first.";
      } else {
         for (Placed placed : layout.rooms()) {
            if (MakerLayout.data(placed.room()) == null) {
               return "There is no room called " + placed.room() + ".";
            }
         }

         MakerLayout oriented = layout.oriented();
         played = oriented;
         return create("ashfall-dungeon-maker", "Dungeon: " + layout.name(), new PracticeRoom.Pending(null, oriented), back);
      }
   }

   private static String create(String levelId, String title, PracticeRoom.Pending contents, Screen back) {
      Minecraft minecraft = Minecraft.getInstance();
      LevelStorageSource saves = minecraft.getLevelSource();
      if (saves.levelExists(levelId)) {
         try {
            LevelStorageAccess access = saves.createAccess(levelId);

            try {
               access.deleteLevel();
            } catch (Throwable var10) {
               if (access != null) {
                  try {
                     access.close();
                  } catch (Throwable var9) {
                     var10.addSuppressed(var9);
                  }
               }

               throw var10;
            }

            if (access != null) {
               access.close();
            }
         } catch (Exception var11) {
            Logger.error("practice world not cleared, error=" + var11);
            return "The last practice world is still in use.";
         }
      }

      pending = contents;
      Etherwarps.classification();
      LevelSettings settings = new LevelSettings(
         title, GameType.ADVENTURE, new DifficultySettings(Difficulty.EASY, false, false), true, WorldDataConfiguration.DEFAULT
      );
      minecraft.createWorldOpenFlows().createFreshLevel(levelId, settings, new WorldOptions(0L, false, false), PracticeRoom::voidDimensions, back);
      return null;
   }

   public static PracticeSession$Build build(MakerLayout layout) {
      List<DungeonRoomFile$Loaded> rooms = new ArrayList();
      BlockPos spawn = null;
      Placed entrance = layout.entrance();

      for (Placed placed : layout.rooms()) {
         try {
            DungeonRoomFile$Entry entry = (DungeonRoomFile$Entry)DungeonRoomFile.index()
               .stream()
               .filter(e -> e.name().equals(placed.room()))
               .findFirst()
               .orElseThrow();
            Source source = RoomPlacement.read(DungeonRoomFile.load(entry));
            if (source == null) {
               throw new IllegalStateException("its copy does not scan");
            }

            RoomRotation rotation = RoomPlacement.turnable(source.room().data()) ? placed.rotation() : source.room().rotation();
            DungeonRoomFile$Loaded moved = RoomPlacement.place(source, RoomPlacement.target(source, rotation, placed.x(), placed.z()));
            rooms.add(moved);
            if (spawn == null || placed == entrance) {
               spawn = moved.spawn();
            }
         } catch (Exception var10) {
            Logger.error("dungeon room not placed, room=" + placed.room() + ", error=" + var10);
         }
      }

      if (spawn == null) {
         spawn = new BlockPos(RoomPlacement.centre(0), 70, RoomPlacement.centre(0));
      }

      return new PracticeSession$Build(layout.name(), rooms, layout, spawn, PracticeSession.bossFor(rooms));
   }

   private static WorldDimensions voidDimensions(Provider registries) {
      FlatLevelGeneratorSettings flat = new FlatLevelGeneratorSettings(
         Optional.of(HolderSet.empty()), registries.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.THE_VOID), List.of()
      );
      flat.getLayersInfo().add(new FlatLayerInfo(1, Blocks.AIR));
      flat.updateLayers();
      return WorldPresets.createFlatWorldDimensions(registries).replaceOverworldGenerator(registries, new FlatLevelSource(flat));
   }

   public static boolean isPracticeWorld(MinecraftServer server) {
      Path folder = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
      return folder != null && (folder.toString().equals("ashfall-dungeon-room") || folder.toString().equals("ashfall-dungeon-maker"));
   }

   private static void onServerStarted(MinecraftServer server) {
      if (isPracticeWorld(server)) {
         PracticeRoom.Pending contents = pending;
         if (contents == null) {
            reopened(server);
         } else {
            pending = null;
            long started = System.nanoTime();
            PracticeSession$Build build = contents.layout() != null ? build(contents.layout()) : PracticeSession$Build.single(contents.room());
            ServerLevel level = server.overworld();
            int[] placed = new int[]{0};

            for (DungeonRoomFile$Loaded room : build.rooms()) {
               room.forEachBlock((posx, state) -> {
                  level.setBlock(posx, state, 818);
                  placed[0]++;
               });

               for (CompoundTag tag : room.blockEntities()) {
                  BlockPos pos = new BlockPos(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0));
                  BlockEntity entity = BlockEntity.loadStatic(pos, level.getBlockState(pos), tag, level.registryAccess());
                  if (entity != null) {
                     level.setBlockEntity(entity);
                  }
               }
            }

            if (build.boss() != null) {
               build.boss().forEachBlock((posx, state) -> {
                  level.setBlock(posx, state, 818);
                  placed[0]++;
               });
            }

            level.setRespawnData(RespawnData.of(Level.OVERWORLD, build.spawn(), 0.0F, 0.0F));
            arrival = build.spawn();

            try {
               Path root = server.getWorldPath(LevelResource.ROOT);
               if (build.layout() != null) {
                  Files.writeString(root.resolve("ashfall-layout.json"), build.layout().write(), StandardCharsets.UTF_8);
               } else {
                  Files.writeString(root.resolve("ashfall-room.txt"), build.name(), StandardCharsets.UTF_8);
               }
            } catch (Exception var13) {
               Logger.error("practice world marker not written, error=" + var13);
            }

            Logger.info(
               "practice world placed, world="
                  + build.name()
                  + ", rooms="
                  + build.rooms().size()
                  + ", boss="
                  + (build.boss() != null)
                  + ", blocks="
                  + placed[0]
                  + ", ms="
                  + (System.nanoTime() - started) / 1000000L
            );
            PracticeSession.start(server, build);
         }
      }
   }

   private static void reopened(MinecraftServer server) {
      Path root = server.getWorldPath(LevelResource.ROOT);

      try {
         Path layout = root.resolve("ashfall-layout.json");
         if (Files.isRegularFile(layout, new LinkOption[0])) {
            PracticeSession.start(server, build(MakerLayout.read(Files.readString(layout, StandardCharsets.UTF_8))));
            return;
         }

         Path marker = root.resolve("ashfall-room.txt");
         if (!Files.isRegularFile(marker, new LinkOption[0])) {
            return;
         }

         String name = Files.readString(marker, StandardCharsets.UTF_8).trim();
         List<DungeonRoomFile$Entry> entries = new ArrayList(DungeonRoomFile.index());
         entries.add(PracticeSession.BOSS);

         for (DungeonRoomFile$Entry entry : entries) {
            if (entry.name().equals(name)) {
               PracticeSession.start(server, PracticeSession$Build.single(DungeonRoomFile.load(entry)));
               return;
            }
         }
      } catch (Exception var8) {
         Logger.error("practice world not resumed, error=" + var8);
      }
   }

   private static void onJoin(ServerPlayer player, MinecraftServer server) {
      PracticeSession session = PracticeSession.of(server);
      if (session != null) {
         session.applySettings(player, true);
         PracticeInventory.restore(session, player);
         session.welcome(player);
      }

      BlockPos spot = arrival;
      if (spot != null && isPracticeWorld(server)) {
         arrival = null;
         player.teleportTo(server.overworld(), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
      }
   }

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
   private record Pending(DungeonRoomFile$Loaded room, MakerLayout layout) {
   }
}
