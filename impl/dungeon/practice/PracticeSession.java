package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.dungeon.api.DungeonScanner;
import com.notmeower.client.impl.dungeon.maker.Doorways;
import com.notmeower.client.impl.dungeon.maker.MakerLayout;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.Door;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.DoorKind;
import com.notmeower.client.impl.dungeon.practice.P3Spots.Spot;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.FloorPlan;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Opening;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.settings.PracticeRoomModule;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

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
public final class PracticeSession {
   static final int PLACE_FLAGS = 818;
   private static volatile PracticeSession current;
   public static final DungeonRoomFile$Entry BOSS = new DungeonRoomFile$Entry("F7 Boss", "f7-boss.nbt", null, null);
   final MinecraftServer server;
   final ServerLevel level;
   final PracticeSession.Build build;
   final List<Placed> rooms;
   private final FloorPlan plan;
   private final Map<Long, CompoundTag> blockEntities = new HashMap();
   final BreakerRules breaker = new BreakerRules(this);
   final SecretSim secrets = new SecretSim(this);
   final Superboom superboom = new Superboom(this);
   final LeverGates gates = new LeverGates(this);
   final StarredMobs mobs = new StarredMobs(this);
   final PracticeSidebar sidebar = new PracticeSidebar(this);
   final PuzzleSims puzzles = new PuzzleSims(this);
   final PracticeKeys keys = new PracticeKeys(this);
   final PracticeMap map = new PracticeMap(this);
   final BloodSim blood = new BloodSim(this);
   final GoldorSim goldor = new GoldorSim(this);
   private final LavaBounce lava = new LavaBounce(this);
   final Launchers launchers = new Launchers(this);
   final SpiritBats bats = new SpiritBats(this);
   private int ping;
   static final int DOOR_OPEN_TICKS = 40;
   private static final String WATER_BOARD = "Water Board";
   private final Map<UUID, Integer> lastUse = new HashMap();
   private final Map<UUID, Integer> lastBeam = new HashMap();
   final Map<UUID, Integer> terminatorHits = new HashMap();
   private final Map<UUID, Integer> lastSalvation = new HashMap();
   private final Map<Long, Opening> opening = new HashMap();
   private double appliedSpeed = Double.NaN;
   private Boolean appliedFly;

   public static DungeonRoomFile$Loaded bossFor(List<DungeonRoomFile$Loaded> rooms) {
      if (rooms.stream().noneMatch(room -> "Blood".equals(room.name()))) {
         return null;
      } else {
         try {
            return DungeonRoomFile.load(BOSS);
         } catch (Exception var2) {
            Logger.error("boss room unreadable, file=" + BOSS.file() + ", error=" + var2);
            return null;
         }
      }
   }

   private PracticeSession(MinecraftServer server, PracticeSession.Build build) {
      this.server = server;
      this.level = server.overworld();
      this.build = build;
      List<Placed> placed = new ArrayList();

      for (DungeonRoomFile$Loaded file : build.rooms()) {
         for (CompoundTag tag : file.blockEntities()) {
            this.blockEntities.put(BlockPos.asLong(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0)), tag);
         }

         BlockPos spawn = file.spawn();
         placed.add(new Placed(file, DungeonScanner.resolve(this.level, DungeonScanner.cellCentre(spawn.getX(), spawn.getZ()))));
      }

      this.rooms = List.copyOf(placed);
      List<Room> frames = new ArrayList();

      for (Placed room : this.rooms) {
         if (room.room() != null && !frames.contains(room.room())) {
            frames.add(room.room());
         }
      }

      this.plan = build.layout() == null ? null : new FloorPlan(List.copyOf(frames), build.layout().doors());
   }

   public static void start(MinecraftServer server, PracticeSession.Build build) {
      int columns = 0;
      if (build.layout() != null) {
         for (com.notmeower.client.impl.dungeon.maker.MakerLayout.Placed room : build.layout().rooms()) {
            for (int[] cell : MakerLayout.cells(room)) {
               columns = Math.max(columns, cell[0] + 1);
            }
         }
      }

      DungeonScanner.columns(columns);
      DungeonLayout.columns(columns);
      PracticeSession session = new PracticeSession(server, build);
      current = session;
      server.setDifficulty(Difficulty.EASY, true);
      rules(server);
      session.layDoors();
      session.sidebar.show();
      session.secrets.place();
      session.mobs.place();
      session.keys.place();
      session.blood.place();
      session.goldor.place();
      session.gates.build();
      session.puzzles.start();
      StringBuilder scanned = new StringBuilder();

      for (Placed room : session.rooms) {
         scanned.append(room.room() == null ? room.file().name() + " unread" : room.name() + " " + room.room().rotation()).append("; ");
      }

      Logger.info("practice session started, world=" + build.name() + ", rooms=" + scanned);
   }

   private static void rules(MinecraftServer server) {
      GameRules rules = server.getGameRules();
      rules.set(GameRules.ADVANCE_TIME, false, server);
      rules.set(GameRules.ADVANCE_WEATHER, false, server);
      rules.set(GameRules.SPAWN_MOBS, false, server);
      rules.set(GameRules.RANDOM_TICK_SPEED, 0, server);
      rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, server);
      rules.set(GameRules.SPREAD_VINES, false, server);
      rules.set(GameRules.RESPAWN_RADIUS, 0, server);
      rules.set(GameRules.BLOCK_DROPS, false, server);
      rules.set(GameRules.FALL_DAMAGE, false, server);
      rules.set(GameRules.MOB_DROPS, false, server);
      rules.set(GameRules.ALLOW_ENTERING_NETHER_USING_PORTALS, false, server);
   }

   boolean flows(BlockPos pos) {
      Placed placed = this.roomAt(pos);
      return placed != null && "Water Board".equals(placed.name());
   }

   Placed roomAt(BlockPos pos) {
      BlockPos cell = DungeonScanner.cellCentre(pos.getX(), pos.getZ());

      for (Placed room : this.rooms) {
         if (room.room() != null) {
            for (BlockPos own : room.room().cells()) {
               if (own.getX() == cell.getX() && own.getZ() == cell.getZ()) {
                  return room;
               }
            }
         }
      }

      return this.rooms.size() == 1 ? (Placed)this.rooms.getFirst() : null;
   }

   void layDoors() {
      if (this.build.layout() != null) {
         List<Room> scanned = new ArrayList();

         for (Placed room : this.rooms) {
            if (room.room() != null) {
               scanned.add(room.room());
            }
         }

         Doorways.build(this.level, this.build.layout(), scanned, 818);
      }
   }

   boolean openDoor(ServerPlayer player, BlockPos pos) {
      if (this.build.layout() == null) {
         return false;
      } else {
         Door door = Doorways.doorAt(this.level, this.build.layout(), pos);
         if (door == null) {
            return false;
         } else {
            long gap = Doorways.gap(door).asLong();
            if (this.opening.containsKey(gap)) {
               return true;
            } else if (!this.keys.spend(door.kind())) {
               player.sendSystemMessage(
                  Component.literal("You need the " + (door.kind() == DoorKind.BLOOD ? "Blood Key" : "Wither Key") + " to open this door.")
                     .withStyle(ChatFormatting.RED)
               );
               return true;
            } else {
               Doorways.bar(this.level, door);
               this.opening.put(gap, new Opening(door, this.server.getTickCount() + 40));
               this.announceDoor(player, door.kind());
               if (door.kind() == DoorKind.BLOOD) {
                  this.blood.doorOpened();
               }

               return true;
            }
         }
      }
   }

   private void announceDoor(ServerPlayer player, DoorKind kind) {
      PlayerList players = this.server.getPlayerList();
      if (kind == DoorKind.BLOOD) {
         players.broadcastSystemMessage(
            Component.literal("The ")
               .withStyle(ChatFormatting.RED)
               .append(Component.literal("BLOOD DOOR").withStyle(new ChatFormatting[]{ChatFormatting.RED, ChatFormatting.BOLD}))
               .append(Component.literal(" has been opened!").withStyle(ChatFormatting.RED)),
            false
         );
         players.broadcastSystemMessage(Component.literal("A shiver runs down your spine...").withStyle(ChatFormatting.DARK_PURPLE), false);
      } else {
         players.broadcastSystemMessage(
            Component.literal(player.getName().getString())
               .withStyle(ChatFormatting.GOLD)
               .append(Component.literal(" opened a ").withStyle(ChatFormatting.GREEN))
               .append(Component.literal("WITHER ").withStyle(new ChatFormatting[]{ChatFormatting.DARK_GRAY, ChatFormatting.BOLD}))
               .append(Component.literal("door!").withStyle(ChatFormatting.GREEN)),
            false
         );
      }
   }

   void used(ServerPlayer player) {
      this.lastUse.put(player.getUUID(), this.server.getTickCount());
   }

   void swung(ServerPlayer player, InteractionHand hand) {
      if (hand == InteractionHand.MAIN_HAND && !player.isSpectator()) {
         int now = this.server.getTickCount();
         if ((Integer)this.lastUse.getOrDefault(player.getUUID(), Integer.MIN_VALUE) != now) {
            ItemStack held = player.getMainHandItem();
            if (PracticeItems.is(held, "TERMINATOR")
               && (Integer)this.terminatorHits.getOrDefault(player.getUUID(), 0) >= 3
               && (Integer)this.lastSalvation.getOrDefault(player.getUUID(), Integer.MIN_VALUE) <= now - 5) {
               this.lastSalvation.put(player.getUUID(), now);
               this.terminatorHits.remove(player.getUUID());
               ItemAbilities.salvation(this.level, player);
            } else if (PracticeItems.is(held, "TERMINATOR") || PracticeItems.is(held, "JUJU_SHORTBOW")) {
               ItemAbilities.volley(this, player, held);
            } else if (PracticeItems.is(held, "HYPERION") || PracticeItems.is(held, "BAT_WAND")) {
               if ((Integer)this.lastBeam.getOrDefault(player.getUUID(), Integer.MIN_VALUE) <= now - 5) {
                  this.lastBeam.put(player.getUUID(), now);
                  ItemAbilities.beam(this.level, player);
               }
            }
         }
      }
   }

   public static void stop(MinecraftServer server) {
      PracticeSession session = current;
      if (session != null && session.server == server) {
         for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PracticeInventory.save(player);
         }

         session.bats.clear();
         current = null;
         DungeonScanner.columns(6);
         DungeonLayout.columns(6);
      }
   }

   public static FloorPlan floorPlan() {
      PracticeSession session = current;
      return session == null ? null : session.plan;
   }

   public static PracticeSession of(MinecraftServer server) {
      PracticeSession session = current;
      return session != null && session.server == server ? session : null;
   }

   public void tick() {
      for (ServerPlayer player : this.server.getPlayerList().getPlayers()) {
         this.applySettings(player, false);
         if (player.getFoodData().getFoodLevel() < 20) {
            player.getFoodData().setFoodLevel(20);
         }

         player.connection.send(new ClientboundPingPacket(this.ping++));
         int hits = (Integer)this.terminatorHits.getOrDefault(player.getUUID(), 0);
         if (hits > 0 && this.server.getTickCount() % 20 == 0 && PracticeItems.is(player.getMainHandItem(), "TERMINATOR")) {
            ItemAbilities.showCharge(player, hits);
         }
      }

      this.breaker.tick();
      this.secrets.tick();
      this.mobs.tick();
      this.puzzles.tick();
      this.keys.tick();
      this.map.tick();
      this.blood.tick();
      this.goldor.tick();
      if (this.build.boss() != null) {
         this.lava.tick(this.server.getTickCount());
      }

      this.launchers.tick();
      this.bats.tick();
      if (!this.opening.isEmpty()) {
         int now = this.server.getTickCount();
         this.opening.values().removeIf(door -> {
            if (door.due() > now) {
               return false;
            } else {
               Doorways.open(this.level, door.door());
               return true;
            }
         });
      }
   }

   public void applySettings(ServerPlayer player, boolean force) {
      double speed = PracticeRoomModule.speedStat();
      if (force || speed != this.appliedSpeed) {
         AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
         if (movement != null) {
            movement.setBaseValue(speed / 1000.0);
         }

         this.appliedSpeed = speed;
      }

      boolean fly = PracticeRoomModule.flying();
      if (force || this.appliedFly == null || fly != this.appliedFly || !player.getAbilities().invulnerable) {
         player.getAbilities().mayfly = fly || player.isCreative() || player.isSpectator();
         if (!player.getAbilities().mayfly) {
            player.getAbilities().flying = false;
         }

         player.getAbilities().invulnerable = true;
         player.onUpdateAbilities();
         this.appliedFly = fly;
      }
   }

   void reset(ServerPlayer player) {
      long started = System.nanoTime();
      int changed = 0;

      for (Placed placed : this.rooms) {
         changed += this.resetBlocks(placed);
      }

      if (this.build.boss() != null) {
         changed += this.resetBlocks(new Placed(this.build.boss(), null));
      }

      this.opening.clear();
      this.layDoors();
      this.breaker.reset();
      this.superboom.reset();
      this.gates.reset();
      this.secrets.place();
      this.mobs.place();
      this.keys.place();
      this.blood.place();
      this.goldor.place();
      this.launchers.reset();
      this.puzzles.reset();
      if (player != null) {
         BlockPos spawn = this.build.spawn();
         player.teleportTo(this.level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), true);
         player.setDeltaMovement(Vec3.ZERO);
      }

      Logger.info("practice world reset, world=" + this.build.name() + ", blocks=" + changed + ", ms=" + (System.nanoTime() - started) / 1000000L);
   }

   String resetRoom(String name) {
      int matched = 0;
      int changed = 0;

      for (Placed placed : this.rooms) {
         if (placed.name().equalsIgnoreCase(name.trim())) {
            matched++;
            changed += this.resetBlocks(placed);
            BlockPos min = placed.file().min();
            this.breaker
               .forget(
                  min.getX(),
                  min.getY(),
                  min.getZ(),
                  min.getX() + placed.file().sizeX() - 1,
                  min.getY() + placed.file().sizeY() - 1,
                  min.getZ() + placed.file().sizeZ() - 1
               );
            this.gates.reset(placed);
            this.secrets.placeRoom(placed);
            if (this.build.layout() != null && placed.room() != null) {
               Room room = placed.room();
               this.opening.values().removeIf(door -> Doorways.touches(room, door.door()));
               Doorways.buildFor(this.level, this.build.layout(), room, 818);
            }
         }
      }

      if (matched == 0) {
         return "No room called " + name.trim() + " in this world.";
      } else {
         Logger.info("practice room reset, room=" + name.trim() + ", copies=" + matched + ", blocks=" + changed);
         return name.trim() + " reset.";
      }
   }

   List<String> roomNames() {
      List<String> names = new ArrayList();

      for (Placed placed : this.rooms) {
         if (!names.contains(placed.name())) {
            names.add(placed.name());
         }
      }

      return names;
   }

   public void welcome(ServerPlayer player) {
      double speed = PracticeRoomModule.speedStat();
      String shown = speed == Math.rint(speed) ? String.valueOf((long)speed) : String.valueOf(speed);
      player.sendSystemMessage(Component.literal("Hello! The defaults for this are:").withStyle(ChatFormatting.YELLOW));
      player.sendSystemMessage(Component.literal("Speed: " + shown).withStyle(ChatFormatting.WHITE));
      player.sendSystemMessage(Component.literal("Fly: " + (PracticeRoomModule.flying() ? "On" : "Off")).withStyle(ChatFormatting.WHITE));
      player.sendSystemMessage(Component.literal("You can adjust these settings through the command \"/settings\"").withStyle(ChatFormatting.YELLOW));
      if (this.build.layout() != null) {
         player.sendSystemMessage(Component.literal("Do \"/tpto <room>\" to tp to any room.").withStyle(ChatFormatting.YELLOW));
      }

      if (this.build.boss() != null) {
         player.sendSystemMessage(Component.literal("Do \"/tpto\" to tp to stuff. Do \"/start\" to start stuff.").withStyle(ChatFormatting.YELLOW));
      }
   }

   String startP3(ServerPlayer player, int section) {
      if (this.build.boss() == null) {
         return "There is no boss room in this world.";
      } else {
         this.resetBlocks(new Placed(this.build.boss(), null));
         Spot spot = P3Spots.get("s" + (section + 1));
         this.teleport(player, spot);
         this.goldor.startAt(player, section);
         return null;
      }
   }

   String teleportTo(ServerPlayer player, String name) {
      String wanted = name.trim();

      for (Placed placed : this.rooms) {
         if (placed.name().equalsIgnoreCase(wanted)) {
            BlockPos spawn = placed.file().spawn();
            player.teleportTo(this.level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), true);
            player.setDeltaMovement(Vec3.ZERO);
            return null;
         }
      }

      if (this.build.boss() == null) {
         return "No room called " + wanted + " in this world.";
      } else {
         String spotName = wanted.toLowerCase(Locale.ROOT);
         Spot spot = P3Spots.get(spotName);
         if (spot == null) {
            return "No room or spot called " + wanted + ". Stand there and use /tpto set " + spotName + " to save a spot.";
         } else {
            this.teleport(player, spot);
            return null;
         }
      }
   }

   List<String> teleportNames() {
      List<String> names = this.roomNames();
      if (this.build.boss() != null) {
         names.addAll(P3Spots.NAMES);
      }

      return names;
   }

   private void teleport(ServerPlayer player, Spot spot) {
      player.teleportTo(this.level, spot.x(), spot.y(), spot.z(), Set.of(), spot.yaw(), spot.pitch(), true);
      player.setDeltaMovement(Vec3.ZERO);
   }

   private int resetBlocks(Placed placed) {
      DungeonRoomFile$Loaded room = placed.file();
      short[] indices = room.indices();
      BlockState[] palette = room.palette();
      MutableBlockPos pos = new MutableBlockPos();
      BlockPos min = room.min();
      boolean[] own = new boolean[room.sizeX() * room.sizeZ()];

      for (int z = 0; z < room.sizeZ(); z++) {
         for (int x = 0; x < room.sizeX(); x++) {
            own[x + z * room.sizeX()] = placed.room() == null || owns(placed.room(), min.getX() + x, min.getZ() + z);
         }
      }

      int changed = 0;
      int i = 0;

      for (int y = 0; y < room.sizeY(); y++) {
         for (int z = 0; z < room.sizeZ(); z++) {
            for (int x = 0; x < room.sizeX(); i++) {
               if (own[x + z * room.sizeX()]) {
                  BlockState want = palette[indices[i]];
                  pos.set(min.getX() + x, min.getY() + y, min.getZ() + z);
                  if (this.level.getBlockState(pos) != want) {
                     this.level.setBlock(pos, want, 818);
                     CompoundTag tag = (CompoundTag)this.blockEntities.get(pos.asLong());
                     if (tag != null) {
                        BlockEntity entity = BlockEntity.loadStatic(pos.immutable(), want, tag, this.level.registryAccess());
                        if (entity != null) {
                           this.level.setBlockEntity(entity);
                        }
                     }

                     changed++;
                  }
               }

               x++;
            }
         }
      }

      return changed;
   }

   private static boolean owns(Room room, int x, int z) {
      BlockPos cell = DungeonScanner.cellCentre(x, z);

      for (BlockPos own : room.cells()) {
         if (own.getX() == cell.getX() && own.getZ() == cell.getZ()) {
            return true;
         }
      }

      return false;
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
   public record Build(String name, List<DungeonRoomFile$Loaded> rooms, MakerLayout layout, BlockPos spawn, DungeonRoomFile$Loaded boss) {
      public static PracticeSession.Build single(DungeonRoomFile$Loaded room) {
         return PracticeSession.BOSS.name().equals(room.name())
            ? new PracticeSession.Build(room.name(), List.of(), null, room.spawn(), room)
            : new PracticeSession.Build(room.name(), List.of(room), null, room.spawn(), PracticeSession.bossFor(List.of(room)));
      }
   }
}
