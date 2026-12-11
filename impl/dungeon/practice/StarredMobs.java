package com.notmeower.client.impl.dungeon.practice;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import com.notmeower.client.impl.dungeon.practice.StarredMobs.Live;
import com.notmeower.client.impl.dungeon.practice.StarredMobs.Spot;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.utils.ConfigPaths;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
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
final class StarredMobs {
   static final String TAG = "ashfall_practice_mob";
   static final String DEFAULT = "Zombie Knight";
   static final List<String> NAMES = List.of(
      "Zombie Knight", "Skeletor", "Sniper", "Super Archer", "Withermancer", "Lost Adventurer", "Angry Archaeologist", "Frozen Adventurer", "Fels"
   );
   static final int SPREAD = 2;
   static final int MAX_COUNT = 50;
   static final int MAX_RADIUS = 16;
   private static final double FIGURE = 1700000.0;
   static final double MAX_HEALTH = 100.0;
   private static final double AGGRO_RANGE = 12.0;
   static final String TOUGH = "ashfall_practice_tough";
   private int placed;
   static final int MINIBOSS_HITS = 15;
   static final int REGEN_TICKS = 100;
   private static Map<String, List<Spot>> spots;
   private final PracticeSession session;
   private final List<Live> live = new ArrayList();
   private static long loadedStamp = -1L;

   static boolean miniboss(String name) {
      String lower = name.toLowerCase(Locale.ROOT);
      return lower.contains("adventurer") || lower.contains("archaeologist") || lower.contains("assassin") || lower.contains("king midas");
   }

   StarredMobs(PracticeSession session) {
      this.session = session;
   }

   void place() {
      this.clearTagged();
      this.live.clear();
      this.placed = 0;

      for (Placed placed : this.session.rooms) {
         Room room = placed.room();
         if (room != null) {
            for (Spot spot : (List)spots().getOrDefault(room.data().name(), List.of())) {
               try {
                  this.spawn(room, spot);
               } catch (RuntimeException var12) {
                  StringBuilder trace = new StringBuilder();

                  for (StackTraceElement at : var12.getStackTrace()) {
                     if (trace.length() > 600) {
                        break;
                     }

                     trace.append(" <- ").append(at);
                  }

                  Logger.error("practice starred mob not spawned, room=" + room.data().name() + ", name=" + spot.name() + ", error=" + var12 + trace);
               }
            }
         }
      }
   }

   private void spawn(Room room, Spot spot) {
      BlockPos feet = room.toWorld(spot.rel()).atY(spot.rel().getY());
      float yaw = room.toWorldYaw(spot.yaw());
      String lower = spot.name().toLowerCase(Locale.ROOT);
      boolean withermancer = lower.contains("withermancer");
      EntityType<? extends Mob> type = withermancer
         ? EntityType.WITHER_SKELETON
         : (!lower.contains("skelet") && !lower.contains("sniper") && !lower.contains("archer") ? EntityType.ZOMBIE : EntityType.SKELETON);
      int offset = withermancer ? 3 : 1;

      for (int attempt = 0; attempt < 3; attempt++) {
         Mob body = (Mob)type.create(this.session.level, EntitySpawnReason.COMMAND);
         ArmorStand stand = (ArmorStand)EntityType.ARMOR_STAND.create(this.session.level, EntitySpawnReason.COMMAND);
         if (body == null || stand == null) {
            return;
         }

         int id = body.getId() + offset;
         if (this.session.level.getEntity(id) == null && this.session.level.getEntity(body.getId()) == null) {
            if (stand.getId() != id) {
               stand.setId(id);
            }

            body.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, yaw, 0.0F);
            body.setYHeadRot(yaw);
            boolean moves = type == EntityType.ZOMBIE;
            body.setNoAi(!moves);
            if (moves) {
               AttributeInstance follow = body.getAttribute(Attributes.FOLLOW_RANGE);
               if (follow != null) {
                  follow.setBaseValue(12.0);
               }
            }

            body.setSilent(true);
            body.setPersistenceRequired();
            body.addTag("ashfall_practice_mob");
            body.setItemSlot(
               EquipmentSlot.HEAD,
               new ItemStack(
                  type == EntityType.ZOMBIE ? Items.ZOMBIE_HEAD : (type == EntityType.WITHER_SKELETON ? Items.WITHER_SKELETON_SKULL : Items.SKELETON_SKULL)
               )
            );
            body.setDropChance(EquipmentSlot.HEAD, 0.0F);
            boolean boss = miniboss(spot.name());
            boolean tough = ++this.placed % 3 == 0 || boss;
            double most = boss ? 1500.0 : (tough ? 300.0 : 100.0);
            if (tough) {
               body.addTag("ashfall_practice_tough");
            }

            AttributeInstance health = body.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) {
               health.setBaseValue(most);
            }

            body.setHealth((float)most);
            stand.setInvisible(true);
            stand.setInvulnerable(true);
            stand.setNoGravity(true);
            stand.setCustomNameVisible(true);
            stand.setCustomName(name(spot.name(), most));
            stand.addTag("ashfall_practice_mob");
            stand.addTag("ashfall_practice_pass_through");
            placeStand(body, stand);
            this.session.level.addFreshEntity(body);
            this.session.level.addFreshEntity(stand);
            this.live.add(new Live(body.getUUID(), stand.getUUID(), room.data().name(), ChunkPos.pack(feet), spot.name()));
            return;
         }
      }

      Logger.error("practice starred mob not spawned, name=" + spot.name() + ", reason=entity ids taken");
   }

   private static void placeStand(Mob body, ArmorStand stand) {
      stand.snapTo(body.getX(), body.getY() + body.getBbHeight() + 0.35 - stand.getBbHeight(), body.getZ(), 0.0F, 0.0F);
   }

   static MutableComponent name(String name, double health) {
      return Component.literal("✯ ")
         .withStyle(ChatFormatting.GOLD)
         .append(Component.literal(name + " ").withStyle(ChatFormatting.RED))
         .append(Component.literal(figure(1700000.0 * health / 100.0)).withStyle(ChatFormatting.GREEN))
         .append(Component.literal("❤").withStyle(ChatFormatting.RED));
   }

   static String figure(double value) {
      if (value >= 1000000.0) {
         return String.format(Locale.ROOT, "%.1fM", value / 1000000.0).replace(".0M", "M");
      } else {
         return value >= 1000.0 ? String.format(Locale.ROOT, "%.0fk", value / 1000.0) : String.format(Locale.ROOT, "%.0f", Math.max(0.0, value));
      }
   }

   void tick() {
      List<Live> killed = null;
      List<Vec3> where = null;
      Iterator<Live> it = this.live.iterator();

      while (it.hasNext()) {
         Live mob = (Live)it.next();
         if (this.session.level.areEntitiesLoaded(mob.chunk)) {
            Entity body = this.session.level.getEntity(mob.body);
            Entity stand = this.session.level.getEntity(mob.stand);
            if (body instanceof Mob living && living.isAlive()) {
               if (stand instanceof ArmorStand old && old.getId() != living.getId() + offsetOf(living)) {
                  stand = this.repair(mob, living, old);
               }

               int now = this.session.level.getServer().getTickCount();
               if (living.getHealth() < mob.lastHealth) {
                  mob.hurtAt = now;
               } else if (living.getHealth() < living.getMaxHealth() && now - mob.hurtAt >= 100) {
                  living.setHealth(living.getMaxHealth());
               }

               mob.lastHealth = living.getHealth();
               if (stand instanceof ArmorStand armorStand) {
                  if (living.getHealth() != mob.shownHealth) {
                     mob.shownHealth = living.getHealth();
                     armorStand.setCustomName(name(mob.name, living.getHealth()));
                     placeStand(living, armorStand);
                  } else if (!living.isNoAi()) {
                     placeStand(living, armorStand);
                  }
               }
            } else {
               if (stand != null) {
                  stand.discard();
               }

               it.remove();
               if (body != null) {
                  if (killed == null) {
                     killed = new ArrayList();
                     where = new ArrayList();
                  }

                  killed.add(mob);
                  where.add(body.position());
               }
            }
         }
      }

      if (killed != null) {
         for (int i = 0; i < killed.size(); i++) {
            this.session.keys.killed(((Live)killed.get(i)).room, (Vec3)where.get(i));
         }
      }
   }

   private static int offsetOf(Mob body) {
      return body.getType() == EntityType.WITHER_SKELETON ? 3 : 1;
   }

   private Entity repair(Live mob, Mob body, ArmorStand old) {
      int id = body.getId() + offsetOf(body);
      if (this.session.level.getEntity(id) != null) {
         return old;
      } else {
         ArmorStand stand = (ArmorStand)EntityType.ARMOR_STAND.create(this.session.level, EntitySpawnReason.COMMAND);
         if (stand == null) {
            return old;
         } else {
            stand.setId(id);
            stand.setInvisible(true);
            stand.setInvulnerable(true);
            stand.setNoGravity(true);
            stand.setCustomNameVisible(true);
            stand.setCustomName(old.getCustomName());
            stand.addTag("ashfall_practice_mob");
            stand.addTag("ashfall_practice_pass_through");
            placeStand(body, stand);
            old.discard();
            this.session.level.addFreshEntity(stand);
            mob.stand = stand.getUUID();
            return stand;
         }
      }
   }

   boolean anyIn(String room) {
      for (Live mob : this.live) {
         if (mob.room.equals(room)) {
            return true;
         }
      }

      return false;
   }

   private void clearTagged() {
      List<Entity> tagged = new ArrayList();

      for (Entity entity : this.session.level.getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_mob")) {
            tagged.add(entity);
         }
      }

      tagged.forEach(Entity::discard);
   }

   String add(ServerPlayer player, String name) {
      Placed placed = this.session.roomAt(player.blockPosition());
      Room room = placed == null ? null : placed.room();
      if (room == null) {
         return "Stand in a room first.";
      } else {
         BlockPos feet = player.blockPosition();
         Spot spot = new Spot(name, room.toRelative(feet).atY(feet.getY()), room.toRelativeYaw(player.getYRot()));
         ((List)spots().computeIfAbsent(room.data().name(), r -> new ArrayList())).add(spot);
         save();
         this.spawn(room, spot);
         return "Placed a starred " + name + " here.";
      }
   }

   String add(ServerPlayer player, String name, int count, int radius) {
      Placed placed = this.session.roomAt(player.blockPosition());
      Room room = placed == null ? null : placed.room();
      if (room == null) {
         return "Stand in a room first.";
      } else {
         count = Math.max(1, Math.min(50, count));
         radius = Math.max(0, Math.min(16, radius));
         RandomSource random = player.getRandom();
         BlockPos feet = player.blockPosition();
         List<Spot> added = new ArrayList();
         Set<Long> taken = new HashSet();

         for (int attempt = 0; attempt < count * 20 && added.size() < count; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = Math.sqrt(random.nextDouble()) * radius;
            BlockPos column = feet.offset((int)Math.round(Math.cos(angle) * distance), 0, (int)Math.round(Math.sin(angle) * distance));
            BlockPos stand = this.standing(column);
            if (stand != null && this.session.roomAt(stand) == placed && taken.add(stand.asLong())) {
               Spot spot = new Spot(name, room.toRelative(stand).atY(stand.getY()), random.nextFloat() * 360.0F);
               added.add(spot);
               this.spawn(room, spot);
            }
         }

         if (added.isEmpty()) {
            return "There is nowhere to stand within " + radius + " blocks of you.";
         } else {
            ((List)spots().computeIfAbsent(room.data().name(), r -> new ArrayList())).addAll(added);
            save();
            String what = added.size() == 1 ? "a starred " + name : added.size() + " starred " + name + " mobs";
            return "Placed "
               + what
               + " within "
               + radius
               + " blocks of you"
               + (added.size() < count ? " (" + (count - added.size()) + " more had nowhere to stand)." : ".");
         }
      }
   }

   private BlockPos standing(BlockPos column) {
      for (int dy = 3; dy >= -4; dy--) {
         BlockPos feet = column.offset(0, dy, 0);
         ServerLevel level = this.session.level;
         if (level.getBlockState(feet.below()).blocksMotion()
            && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
            && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
            && level.getFluidState(feet).isEmpty()) {
            return feet;
         }
      }

      return null;
   }

   String remove(ServerPlayer player) {
      Placed placed = this.session.roomAt(player.blockPosition());
      Room room = placed == null ? null : placed.room();
      List<Spot> list = room == null ? null : (List)spots().get(room.data().name());
      if (list != null && !list.isEmpty()) {
         Spot nearest = null;
         double best = 25.0;

         for (Spot spot : list) {
            double distance = room.toWorld(spot.rel()).atY(spot.rel().getY()).distSqr(player.blockPosition());
            if (distance <= best) {
               best = distance;
               nearest = spot;
            }
         }

         if (nearest == null) {
            return "No starred mob is placed within five blocks of you.";
         } else {
            list.remove(nearest);
            save();
            this.place();
            return "Removed the " + nearest.name() + ".";
         }
      } else {
         return "There are no starred mobs placed in this room.";
      }
   }

   String clear(ServerPlayer player) {
      Placed placed = this.session.roomAt(player.blockPosition());
      Room room = placed == null ? null : placed.room();
      if (room == null) {
         return "Stand in a room first.";
      } else {
         List<Spot> removed = (List<Spot>)spots().remove(room.data().name());
         save();
         this.place();
         return removed != null && !removed.isEmpty() ? "Removed this room's starred mobs." : "There are no starred mobs placed in this room.";
      }
   }

   private static Path file() {
      return ConfigPaths.dungeons("PracticeMarks").resolve("mobs.json");
   }

   private static synchronized Map<String, List<Spot>> spots() {
      Path file = file();
      long stamp = stamp(file);
      if (spots != null && stamp == loadedStamp) {
         return spots;
      } else {
         spots = new LinkedHashMap();
         loadedStamp = stamp;
         if (!Files.isRegularFile(file, new LinkOption[0])) {
            return spots;
         } else {
            try {
               JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();

               for (Map$Entry<String, JsonElement> room : root.entrySet()) {
                  List<Spot> list = new ArrayList();

                  for (JsonElement element : room.getValue().getAsJsonArray()) {
                     JsonObject spot = element.getAsJsonObject();
                     list.add(
                        new Spot(
                           spot.get("name").getAsString(),
                           new BlockPos(spot.get("x").getAsInt(), spot.get("y").getAsInt(), spot.get("z").getAsInt()),
                           spot.get("yaw").getAsFloat()
                        )
                     );
                  }

                  spots.put(room.getKey(), list);
               }
            } catch (Exception var10) {
               Logger.error("practice mobs unreadable, file=" + file + ", error=" + var10);
            }

            return spots;
         }
      }
   }

   private static long stamp(Path file) {
      try {
         return Files.isRegularFile(file, new LinkOption[0]) ? Files.getLastModifiedTime(file).toMillis() : -1L;
      } catch (Exception var2) {
         return -1L;
      }
   }

   private static synchronized void save() {
      JsonObject root = new JsonObject();
      spots().forEach((room, list) -> {
         JsonArray array = new JsonArray();

         for (Spot spot : list) {
            JsonObject object = new JsonObject();
            object.addProperty("name", spot.name());
            object.addProperty("x", spot.rel().getX());
            object.addProperty("y", spot.rel().getY());
            object.addProperty("z", spot.rel().getZ());
            object.addProperty("yaw", spot.yaw());
            array.add(object);
         }

         root.add(room, array);
      });

      try {
         Files.createDirectories(file().getParent());
         Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n", StandardCharsets.UTF_8);
         loadedStamp = stamp(file());
      } catch (Exception var2) {
         Logger.error("practice mobs not saved, error=" + var2);
      }
   }
}
