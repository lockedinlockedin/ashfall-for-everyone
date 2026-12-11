package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.maker.Doorways;
import com.notmeower.client.impl.dungeon.maker.MakerLayout;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.Door;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.DoorKind;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.Placed;
import com.notmeower.client.impl.dungeon.practice.PracticeKeys.Waiting;
import com.notmeower.client.impl.dungeon.rooms.RoomPlacement;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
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
final class PracticeKeys {
   static final String TAG = "ashfall_practice_key";
   static final String WITHER = "Wither Key";
   static final String BLOOD = "Blood Key";
   private final PracticeSession session;
   private final Map<UUID, Boolean> stands = new HashMap();
   private final Map<String, List<Waiting>> waiting = new HashMap();
   private int wither;
   private boolean blood;

   PracticeKeys(PracticeSession session) {
      this.session = session;
   }

   void place() {
      this.clearTagged();
      this.stands.clear();
      this.waiting.clear();
      this.wither = 0;
      this.blood = false;
      MakerLayout layout = this.session.build.layout();
      if (layout != null) {
         Map<Placed, Integer> depth = depthFromEntrance(layout);

         for (Door door : layout.doors()) {
            if (door.kind() != DoorKind.OPEN) {
               Placed a = layout.at(door.x(), door.z());
               Placed b = layout.at(door.otherX(), door.otherZ());
               int da = (Integer)depth.getOrDefault(a, Integer.MAX_VALUE);
               int db = (Integer)depth.getOrDefault(b, Integer.MAX_VALUE);
               boolean firstIsBefore = da <= db;
               int cx = firstIsBefore ? door.x() : door.otherX();
               int cz = firstIsBefore ? door.z() : door.otherZ();
               Waiting key = new Waiting(door, door.kind() == DoorKind.BLOOD, cx, cz);
               String room = this.roomName(cx, cz);
               if (room != null && this.session.mobs.anyIn(room)) {
                  ((List)this.waiting.computeIfAbsent(room, r -> new ArrayList())).add(key);
               } else {
                  this.byTheDoor(key);
               }
            }
         }

         this.session.sidebar.keys(this.blood, this.wither);
      }
   }

   void killed(String room, Vec3 at) {
      if (!this.session.mobs.anyIn(room)) {
         this.session.map.lastMobDied(room);
         List<Waiting> keys = (List<Waiting>)this.waiting.remove(room);
         if (keys != null) {
            for (Waiting key : keys) {
               this.spawn(at, key.blood());
            }

            Logger.info("practice key dropped, room=" + room + ", keys=" + keys.size() + ", at=" + BlockPos.containing(at).toShortString());
         }
      }
   }

   boolean spend(DoorKind kind) {
      if (kind == DoorKind.BLOOD) {
         if (!this.blood) {
            return false;
         }

         this.blood = false;
      } else {
         if (this.wither <= 0) {
            return false;
         }

         this.wither--;
      }

      this.session.sidebar.keys(this.blood, this.wither);
      return true;
   }

   void tick() {
      this.pickUp();
      if (this.session.server.getTickCount() % 20 == 0) {
         Iterator<Map$Entry<String, List<Waiting>>> it = this.waiting.entrySet().iterator();

         while (it.hasNext()) {
            Map$Entry<String, List<Waiting>> entry = (Map$Entry<String, List<Waiting>>)it.next();
            if (!this.session.mobs.anyIn(entry.getKey())) {
               it.remove();
               entry.getValue().forEach(this::byTheDoor);
            }
         }

         List<Entity> orphans = new ArrayList();

         for (Entity entity : this.session.level.getAllEntities()) {
            if (entity.entityTags().contains("ashfall_practice_key") && !this.stands.containsKey(entity.getUUID())) {
               orphans.add(entity);
            }
         }

         orphans.forEach(Entity::discard);
      }
   }

   private void pickUp() {
      if (!this.stands.isEmpty()) {
         for (ServerPlayer player : this.session.level.players()) {
            if (!player.isSpectator() && player.isAlive()) {
               AABB reach = player.getBoundingBox().inflate(1.0, 0.5, 1.0);
               Iterator<Map$Entry<UUID, Boolean>> it = this.stands.entrySet().iterator();

               while (it.hasNext()) {
                  Map$Entry<UUID, Boolean> entry = (Map$Entry<UUID, Boolean>)it.next();
                  Entity stand = this.session.level.getEntity(entry.getKey());
                  if (stand != null && reach.intersects(stand.getBoundingBox())) {
                     it.remove();
                     this.take(player, stand, entry.getValue());
                  }
               }
            }
         }
      }
   }

   private void take(ServerPlayer player, Entity stand, boolean isBlood) {
      stand.discard();
      if (isBlood) {
         this.blood = true;
      } else {
         this.wither++;
      }

      this.session.sidebar.keys(this.blood, this.wither);
      this.session.level.playSound(null, stand.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 1.0F);
      this.session
         .server
         .getPlayerList()
         .broadcastSystemMessage(
            Component.literal(player.getName().getString())
               .withStyle(ChatFormatting.GOLD)
               .append(Component.literal(" has obtained ").withStyle(ChatFormatting.GREEN))
               .append(Component.literal(isBlood ? "Blood Key" : "Wither Key").withStyle(isBlood ? ChatFormatting.RED : ChatFormatting.DARK_GRAY))
               .append(Component.literal("!").withStyle(ChatFormatting.GREEN)),
            false
         );
   }

   private void byTheDoor(Waiting key) {
      BlockPos spot = this.spotBefore(key.door(), key.cx(), key.cz());
      if (spot == null) {
         Logger.error("practice key not placed, door=" + key.door() + " nowhere to stand on its entrance side");
      } else {
         this.spawn(Vec3.atBottomCenterOf(spot), key.blood());
      }
   }

   private void spawn(Vec3 feet, boolean isBlood) {
      ArmorStand stand = (ArmorStand)EntityType.ARMOR_STAND.create(this.session.level, EntitySpawnReason.COMMAND);
      if (stand != null) {
         stand.snapTo(feet.x, feet.y, feet.z, 0.0F, 0.0F);
         stand.setInvisible(true);
         stand.setInvulnerable(true);
         stand.setNoGravity(true);
         stand.setCustomName(Component.literal(isBlood ? "Blood Key" : "Wither Key"));
         stand.setCustomNameVisible(true);
         stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(isBlood ? Items.REDSTONE_BLOCK : Items.WITHER_SKELETON_SKULL));
         stand.addTag("ashfall_practice_key");
         this.session.level.addFreshEntity(stand);
         this.stands.put(stand.getUUID(), isBlood);
      }
   }

   private void clearTagged() {
      List<Entity> tagged = new ArrayList();

      for (Entity entity : this.session.level.getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_key")) {
            tagged.add(entity);
         }
      }

      tagged.forEach(Entity::discard);
   }

   private String roomName(int cx, int cz) {
      com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed placed = this.session
         .roomAt(new BlockPos(RoomPlacement.centre(cx), 70, RoomPlacement.centre(cz)));
      return placed != null && placed.room() != null ? placed.room().data().name() : null;
   }

   private static Map<Placed, Integer> depthFromEntrance(MakerLayout layout) {
      Map<Placed, Integer> depth = new HashMap();
      Placed entrance = layout.entrance();
      if (entrance == null) {
         return depth;
      } else {
         ArrayDeque<Placed> queue = new ArrayDeque();
         depth.put(entrance, 0);
         queue.add(entrance);

         while (!queue.isEmpty()) {
            Placed at = (Placed)queue.poll();

            for (Door door : layout.doors()) {
               Placed a = layout.at(door.x(), door.z());
               Placed b = layout.at(door.otherX(), door.otherZ());
               Placed other = a == at ? b : (b == at ? a : null);
               if (other != null && !depth.containsKey(other)) {
                  depth.put(other, (Integer)depth.get(at) + 1);
                  queue.add(other);
               }
            }
         }

         return depth;
      }
   }

   private BlockPos spotBefore(Door door, int cx, int cz) {
      BlockPos gap = Doorways.gap(door);
      int dx = Integer.signum(RoomPlacement.centre(cx) - gap.getX());
      int dz = Integer.signum(RoomPlacement.centre(cz) - gap.getZ());

      for (int in = 3; in <= 10; in++) {
         for (int aside : new int[]{0, 1, -1, 2, -2, 3, -3}) {
            BlockPos column = new BlockPos(gap.getX() + dx * in + (dz != 0 ? aside : 0), 0, gap.getZ() + dz * in + (dx != 0 ? aside : 0));
            BlockPos feet = this.standing(column);
            if (feet != null) {
               return feet;
            }
         }
      }

      return null;
   }

   private BlockPos standing(BlockPos column) {
      ServerLevel level = this.session.level;

      for (int y = 72; y >= 66; y--) {
         BlockPos feet = column.atY(y);
         if (level.getBlockState(feet.below()).blocksMotion()
            && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
            && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
            && level.getFluidState(feet).isEmpty()) {
            return feet;
         }
      }

      return null;
   }
}
