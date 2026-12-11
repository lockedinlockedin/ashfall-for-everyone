package com.notmeower.client.impl.dungeon.practice;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.utils.ConfigPaths;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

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
final class Superboom {
   private static final int MARK_REACH = 4;
   private static final int HEURISTIC_REACH = 3;
   private static final int MAX_GROUP = 64;
   private static Map<String, Map<String, List<List<BlockPos>>>> marks;
   static final String CRYPT_TAG = "ashfall_practice_crypt";
   private static final int CRYPT_REACH = 2;
   private static final int MAX_LID = 1000;
   private final PracticeSession session;
   private int crypts;
   private int cryptKills;

   Superboom(PracticeSession session) {
      this.session = session;
   }

   void reset() {
      this.crypts = 0;
      this.cryptKills = 0;
      List<Entity> mobs = new ArrayList();

      for (Entity entity : this.session.level.getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_crypt")) {
            mobs.add(entity);
         }
      }

      mobs.forEach(Entity::discard);
   }

   void died(LivingEntity entity) {
      if (entity.entityTags().contains("ashfall_practice_crypt")) {
         this.cryptKills++;

         for (ServerPlayer player : this.session.level.players()) {
            player.sendSystemMessage(Component.literal("Crypts: " + this.cryptKills));
         }
      }
   }

   void blast(ServerPlayer player, BlockPos hit) {
      ServerLevel level = this.session.level;
      level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, hit.getX() + 0.5, hit.getY() + 0.5, hit.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
      level.playSound(null, hit, (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
      if (!this.session.goldor.blast(hit)) {
         Placed placed = this.session.roomAt(hit);
         Room room = placed == null ? null : placed.room();
         Map<String, List<List<BlockPos>>> roomMarks = room == null ? null : roomMarks(room.data().name(), false);
         boolean markedCrypts = roomMarks != null && roomMarks.containsKey("crypt");
         if (!markedCrypts && (hit.getX() < -8 || hit.getZ() < -8)) {
            this.crypts(hit);
         }

         boolean blastMarks = roomMarks != null && (roomMarks.containsKey("wall") || roomMarks.containsKey("crypt"));
         if (blastMarks) {
            for (Map$Entry<String, List<List<BlockPos>>> kind : roomMarks.entrySet()) {
               if (kind.getKey().equals("wall") || kind.getKey().equals("crypt")) {
                  for (List<BlockPos> group : kind.getValue()) {
                     List<BlockPos> world = new ArrayList();
                     boolean near = false;

                     for (BlockPos rel : group) {
                        BlockPos pos = room.toWorld(rel);
                        world.add(pos);
                        near |= pos.closerThan(hit, 4.5);
                     }

                     if (near && !world.stream().allMatch(posx -> level.getBlockState(posx).isAir())) {
                        world.forEach(posx -> level.setBlock(posx, Blocks.AIR.defaultBlockState(), 3));
                        if (kind.getKey().equals("crypt")) {
                           this.crypts++;
                           player.sendSystemMessage(Component.literal("Crypt blown open (" + this.crypts + ")."));
                        }
                     }
                  }
               }
            }
         } else {
            for (BlockPos pos : this.crackedNear(hit)) {
               level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
         }
      }
   }

   private void crypts(BlockPos hit) {
      for (BlockPos pos : BlockPos.betweenClosed(hit.offset(-2, -2, -2), hit.offset(2, 2, 2))) {
         BlockState state = this.session.level.getBlockState(pos);
         int lidY;
         if (lid(state)) {
            lidY = pos.getY();
         } else {
            if (!state.is(Blocks.STONE_BRICK_STAIRS)) {
               continue;
            }

            lidY = pos.getY() + 1;
         }

         BlockPos start = new BlockPos(pos.getX(), lidY, pos.getZ());
         if (lid(this.session.level.getBlockState(start))) {
            this.openCrypt(start);
         }
      }
   }

   private static boolean lid(BlockState state) {
      return state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.SMOOTH_STONE_SLAB) && state.getValue(SlabBlock.TYPE) != SlabType.TOP;
   }

   private void openCrypt(BlockPos start) {
      ServerLevel level = this.session.level;
      Set<BlockPos> lid = new HashSet();
      Deque<BlockPos> pending = new ArrayDeque(List.of(start));
      lid.add(start);

      while (!pending.isEmpty() && lid.size() <= 1000) {
         BlockPos at = (BlockPos)pending.poll();

         for (Direction direction : Plane.HORIZONTAL) {
            BlockPos next = at.relative(direction);
            if (!lid.contains(next) && lid(level.getBlockState(next))) {
               lid.add(next);
               pending.add(next);
            }
         }
      }

      if (lid.size() <= 1000) {
         int minX = Integer.MAX_VALUE;
         int maxX = Integer.MIN_VALUE;
         int minZ = Integer.MAX_VALUE;
         int maxZ = Integer.MIN_VALUE;

         for (BlockPos pos : lid) {
            minX = Math.min(minX, pos.getX());
            maxX = Math.max(maxX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
            maxZ = Math.max(maxZ, pos.getZ());
         }

         if (lid.size() == (maxX - minX + 1) * (maxZ - minZ + 1)) {
            int y = start.getY();
            List<BlockPos> stairs = new ArrayList();

            for (int x = minX; x <= maxX; x++) {
               for (int z = minZ; z <= maxZ; z++) {
                  BlockPos below = new BlockPos(x, y - 1, z);
                  BlockState state = level.getBlockState(below);
                  if (state.is(Blocks.STONE_BRICK_STAIRS)) {
                     stairs.add(below);
                  } else if (!state.isAir()) {
                     return;
                  }
               }
            }

            if (!stairs.isEmpty()) {
               boolean prince = lid.stream().anyMatch(posx -> level.getBlockState(posx).is(Blocks.GOLD_BLOCK));

               for (BlockPos pos : lid) {
                  level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
               }

               for (BlockPos pos : stairs) {
                  level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
               }

               this.cryptMob((minX + maxX + 1) / 2.0, y - 1, (minZ + maxZ + 1) / 2.0, prince);
               Logger.info("practice crypt opened, lid=" + minX + "," + y + "," + minZ + " size=" + lid.size() + " prince=" + prince);
            }
         }
      }
   }

   private void cryptMob(double x, double y, double z, boolean prince) {
      Zombie zombie = (Zombie)EntityType.ZOMBIE.create(this.session.level, EntitySpawnReason.COMMAND);
      if (zombie != null) {
         zombie.snapTo(x, y, z, 0.0F, 0.0F);
         zombie.setNoAi(true);
         zombie.setSilent(true);
         zombie.setPersistenceRequired();
         zombie.setBaby(false);
         zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BONE));
         zombie.setCustomName(
            Component.literal(prince ? "Prince" : "Crypt Lurker")
               .withStyle(ChatFormatting.RED)
               .append(Component.literal(" ❤").withStyle(ChatFormatting.RED))
               .append(Component.literal(prince ? "1M" : "9M").withStyle(ChatFormatting.YELLOW))
         );
         zombie.setCustomNameVisible(true);
         AttributeInstance health = zombie.getAttribute(Attributes.MAX_HEALTH);
         if (health != null) {
            health.setBaseValue(1.0);
         }

         zombie.setHealth(1.0F);
         zombie.addTag("ashfall_practice_crypt");
         this.session.level.addFreshEntity(zombie);
      }
   }

   private Set<BlockPos> crackedNear(BlockPos hit) {
      Set<BlockPos> found = new HashSet();
      Deque<BlockPos> pending = new ArrayDeque();

      for (BlockPos pos : BlockPos.betweenClosed(hit.offset(-3, -3, -3), hit.offset(3, 3, 3))) {
         if (pos.closerThan(hit, 3.5) && weak(this.session.level.getBlockState(pos)) && found.add(pos.immutable())) {
            pending.add(pos.immutable());
         }
      }

      while (!pending.isEmpty() && found.size() < 64) {
         BlockPos at = (BlockPos)pending.poll();

         for (Direction direction : Direction.values()) {
            BlockPos next = at.relative(direction);
            if (!found.contains(next) && weak(this.session.level.getBlockState(next)) && found.size() < 64) {
               found.add(next);
               pending.add(next);
            }
         }
      }

      return found;
   }

   private static boolean weak(BlockState state) {
      return state.is(Blocks.CRACKED_STONE_BRICKS) || state.is(Blocks.INFESTED_CRACKED_STONE_BRICKS);
   }

   String mark(ServerPlayer player, String kind) {
      HitResult hit = player.pick(6.0, 0.0F, false);
      if (hit instanceof BlockHitResult block && hit.getType() == Type.BLOCK) {
         BlockPos start = block.getBlockPos();
         Placed placed = this.session.roomAt(start);
         Room room = placed == null ? null : placed.room();
         if (room == null) {
            return "This room could not be read, so it cannot be marked.";
         } else {
            Block type = this.session.level.getBlockState(start).getBlock();
            boolean anyWood = kind.equals("gate") && LeverGates.woodOf(this.session.level.getBlockState(start)) != null;
            List<BlockPos> group = new ArrayList();
            Set<BlockPos> seen = new HashSet();
            Deque<BlockPos> pending = new ArrayDeque(List.of(start));
            seen.add(start);

            while (!pending.isEmpty() && group.size() < 64) {
               BlockPos at = (BlockPos)pending.poll();
               group.add(room.toRelative(at));

               for (Direction direction : Direction.values()) {
                  BlockPos next = at.relative(direction);
                  BlockState there = this.session.level.getBlockState(next);
                  if (seen.add(next) && (anyWood ? LeverGates.woodOf(there) != null : there.is(type))) {
                     pending.add(next);
                  }
               }
            }

            ((List)roomMarks(room.data().name(), true).computeIfAbsent(kind, k -> new ArrayList())).add(group);
            save();
            if (kind.equals("gate")) {
               this.session.gates.build();
               return "Marked the gate of the nearest lever (" + group.size() + (group.size() == 1 ? " block)." : " blocks).");
            } else {
               return "Marked a " + kind + " of " + group.size() + (group.size() == 1 ? " block." : " blocks.");
            }
         }
      } else {
         return kind.equals("gate") ? "Look at the gate first." : "Look at the wall first.";
      }
   }

   static List<List<BlockPos>> marked(String room, String kind) {
      Map<String, List<List<BlockPos>>> kinds = roomMarks(room, false);
      List<List<BlockPos>> groups = kinds == null ? null : (List)kinds.get(kind);
      return groups == null ? List.of() : groups;
   }

   String clearMarks(ServerPlayer player) {
      Placed placed = this.session.roomAt(player.blockPosition());
      if (placed != null && placed.room() != null) {
         Map<String, List<List<BlockPos>>> removed = (Map<String, List<List<BlockPos>>>)marks().remove(placed.room().data().name());
         save();
         this.session.gates.build();
         return removed == null ? "This room has no marks." : "Cleared this room's marks.";
      } else {
         return "Stand in the room whose marks you want cleared.";
      }
   }

   private static Path file() {
      return ConfigPaths.dungeons("PracticeMarks").resolve("marks.json");
   }

   private static Map<String, List<List<BlockPos>>> roomMarks(String room, boolean create) {
      return create ? (Map)marks().computeIfAbsent(room, r -> new LinkedHashMap()) : (Map)marks().get(room);
   }

   private static synchronized Map<String, Map<String, List<List<BlockPos>>>> marks() {
      if (marks != null) {
         return marks;
      } else {
         marks = new LinkedHashMap();
         Path file = file();
         if (!Files.isRegularFile(file, new LinkOption[0])) {
            return marks;
         } else {
            try {
               JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();

               for (Map$Entry<String, JsonElement> room : root.entrySet()) {
                  Map<String, List<List<BlockPos>>> kinds = new LinkedHashMap();

                  for (Map$Entry<String, JsonElement> kind : room.getValue().getAsJsonObject().entrySet()) {
                     List<List<BlockPos>> groups = new ArrayList();

                     for (JsonElement group : kind.getValue().getAsJsonArray()) {
                        List<BlockPos> blocks = new ArrayList();

                        for (JsonElement raw : group.getAsJsonArray()) {
                           JsonArray t = raw.getAsJsonArray();
                           blocks.add(new BlockPos(t.get(0).getAsInt(), t.get(1).getAsInt(), t.get(2).getAsInt()));
                        }

                        groups.add(blocks);
                     }

                     kinds.put(kind.getKey(), groups);
                  }

                  marks.put(room.getKey(), kinds);
               }
            } catch (Exception var14) {
               Logger.error("practice marks unreadable, file=" + file + ", error=" + var14);
            }

            return marks;
         }
      }
   }

   private static synchronized void save() {
      JsonObject root = new JsonObject();
      marks().forEach((room, kinds) -> {
         JsonObject byKind = new JsonObject();
         kinds.forEach((kind, groups) -> {
            JsonArray list = new JsonArray();

            for (List<BlockPos> group : groups) {
               JsonArray blocks = new JsonArray();

               for (BlockPos pos : group) {
                  JsonArray t = new JsonArray();
                  t.add(pos.getX());
                  t.add(pos.getY());
                  t.add(pos.getZ());
                  blocks.add(t);
               }

               list.add(blocks);
            }

            byKind.add(kind, list);
         });
         root.add(room, byKind);
      });

      try {
         Files.createDirectories(file().getParent());
         Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n", StandardCharsets.UTF_8);
      } catch (Exception var2) {
         Logger.error("practice marks not saved, error=" + var2);
      }
   }
}
