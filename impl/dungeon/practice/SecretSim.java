package com.notmeower.client.impl.dungeon.practice;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.notmeower.client.autoroute.legit.LegitJournal;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import com.notmeower.client.impl.dungeon.practice.SecretSim.1;
import com.notmeower.client.impl.dungeon.practice.SecretSim.Home;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.settings.PracticeRoomModule;
import com.notmeower.client.impl.utils.AssetPack;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
final class SecretSim {
   static final String TAG = "ashfall_practice_secret";
   static final String SEARCHED = "This chest has already been searched!";
   private static final UUID WITHER_ESSENCE = UUID.fromString("2865274b-3097-394e-8149-ec629c72d850");
   private static final UUID REDSTONE_KEY = UUID.fromString("fed95410-aba1-39df-9b95-1d4f361eb66e");
   private static final List<Map$Entry<String, Item>> LOOT = List.of(
      Map.entry("Spirit Leap", Items.ENDER_PEARL),
      Map.entry("Decoy", Items.ARMOR_STAND),
      Map.entry("Inflatable Jerry", Items.VILLAGER_SPAWN_EGG),
      Map.entry("Training Weights", Items.IRON_INGOT),
      Map.entry("Treasure Talisman", Items.GOLD_NUGGET),
      Map.entry("Defuse Kit", Items.TRIPWIRE_HOOK)
   );
   private static final double BAT_LEASH = 8.0;
   private static Map<String, JsonObject> data;
   private final PracticeSession session;
   private final Set<Long> searched = new HashSet();
   private final Map<UUID, Home> bats = new HashMap();
   private final Map<UUID, Placed> items = new HashMap();
   private final Map<UUID, Placed> goneItems = new HashMap();
   private final Map<UUID, Home> goneBats = new HashMap();
   private final Map<UUID, Entity> seen = new HashMap();
   private final Map<Placed, Integer> found = new IdentityHashMap();
   private Placed shownRoom;
   private int shownFound = -1;

   SecretSim(PracticeSession session) {
      this.session = session;
   }

   void place() {
      this.clearTagged();

      for (long key : this.searched) {
         this.lid(BlockPos.of(key), false);
      }

      this.searched.clear();
      this.bats.clear();
      this.items.clear();
      this.goneItems.clear();
      this.goneBats.clear();
      this.seen.clear();
      this.found.clear();
      this.shownRoom = null;
      this.shownFound = -1;

      for (Placed placed : this.session.rooms) {
         if (placed.room() != null) {
            this.place(placed);
         }
      }
   }

   void placeRoom(Placed placed) {
      this.items.entrySet().removeIf(entry -> this.drop((UUID)entry.getKey(), entry.getValue() == placed));
      this.bats.entrySet().removeIf(entry -> this.drop((UUID)entry.getKey(), ((Home)entry.getValue()).room() == placed));
      JsonObject room = placed.room() == null ? null : (JsonObject)data().get(placed.name());
      if (room != null) {
         for (BlockPos rel : positions(room, "chest")) {
            BlockPos pos = placed.room().toWorld(rel);
            if (this.searched.remove(pos.asLong())) {
               this.lid(pos, false);
            }
         }
      }

      this.found.remove(placed);
      this.shownRoom = null;
      this.shownFound = -1;
      if (placed.room() != null) {
         this.place(placed);
      }
   }

   private boolean drop(UUID id, boolean ours) {
      if (!ours) {
         return false;
      } else {
         Entity entity = (Entity)this.seen.remove(id);
         if (entity != null) {
            entity.discard();
         }

         return true;
      }
   }

   private void place(Placed placed) {
      Room where = placed.room();
      JsonObject room = (JsonObject)data().get(placed.name());
      if (room != null) {
         for (BlockPos rel : positions(room, "chest")) {
            BlockPos pos = where.toWorld(rel);
            if (!(this.session.level.getBlockState(pos).getBlock() instanceof ChestBlock)) {
               this.session.level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 818);
            }
         }

         for (BlockPos relx : positions(room, "wither")) {
            this.head(where.toWorld(relx), WITHER_ESSENCE, "essence");
         }

         for (BlockPos relx : positions(room, "redstoneKey")) {
            this.head(where.toWorld(relx), REDSTONE_KEY, "key");
         }

         int loot = 0;

         for (BlockPos relx : positions(room, "item")) {
            Vec3 at = this.freeSpot(where.toWorld(relx));
            Map$Entry<String, Item> pick = (Map$Entry<String, Item>)LOOT.get(loot++ % LOOT.size());
            ItemStack stack = new ItemStack((ItemLike)pick.getValue());
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(pick.getKey()).setStyle(Style.EMPTY.withItalic(false).applyFormat(ChatFormatting.WHITE)));
            ItemEntity entity = new ItemEntity(this.session.level, at.x, at.y, at.z, stack, 0.0, 0.0, 0.0);
            entity.setNoPickUpDelay();
            entity.setUnlimitedLifetime();
            entity.addTag("ashfall_practice_secret");
            this.session.level.addFreshEntity(entity);
            this.items.put(entity.getUUID(), placed);
            this.seen.put(entity.getUUID(), entity);
         }

         for (BlockPos relx : positions(room, "bat")) {
            Vec3 at = this.freeSpot(where.toWorld(relx));
            Bat bat = (Bat)EntityType.BAT.create(this.session.level, EntitySpawnReason.COMMAND);
            if (bat != null) {
               bat.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
               bat.setPersistenceRequired();
               bat.setNoAi(PracticeRoomModule.I != null && !PracticeRoomModule.I.batsMove.get());
               bat.addTag("ashfall_practice_secret");
               this.session.level.addFreshEntity(bat);
               this.bats.put(bat.getUUID(), new Home(at, placed));
               this.seen.put(bat.getUUID(), bat);
            }
         }
      }
   }

   private void head(BlockPos pos, UUID id, String name) {
      BlockState state = Blocks.PLAYER_HEAD.defaultBlockState();
      this.session.level.setBlock(pos, state, 818);
      CompoundTag tag = new CompoundTag();
      tag.putString("id", "minecraft:skull");
      tag.putInt("x", pos.getX());
      tag.putInt("y", pos.getY());
      tag.putInt("z", pos.getZ());
      tag.put("profile", (Tag)ResolvableProfile.CODEC.encodeStart(NbtOps.INSTANCE, ResolvableProfile.createResolved(new GameProfile(id, name))).getOrThrow());
      BlockEntity entity = BlockEntity.loadStatic(pos, state, tag, this.session.level.registryAccess());
      if (entity != null) {
         this.session.level.setBlockEntity(entity);
      }
   }

   private Vec3 freeSpot(BlockPos pos) {
      BlockPos at = pos;

      for (int up = 0; up < 4 && this.session.level.getBlockState(at).blocksMotion(); up++) {
         at = at.above();
      }

      return new Vec3(at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5);
   }

   private void clearTagged() {
      List<Entity> tagged = new ArrayList();

      for (Entity entity : this.session.level.getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_secret")) {
            tagged.add(entity);
         }
      }

      tagged.forEach(Entity::discard);
   }

   InteractionResult use(ServerPlayer player, BlockPos pos) {
      BlockState state = this.session.level.getBlockState(pos);
      Block block = state.getBlock();
      if (block instanceof ChestBlock && !(block instanceof TrappedChestBlock)) {
         if (player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
         } else if (!this.searched.add(pos.asLong())) {
            player.sendSystemMessage(Component.literal("This chest has already been searched!").withStyle(ChatFormatting.RED));
            return InteractionResult.SUCCESS;
         } else {
            Placed room = this.session.roomAt(pos);
            this.counted(room);
            this.open(player, pos);
            long key = pos.asLong();
            LegitJournal.note(this.session.level, new 1(this, key, room));
            return InteractionResult.SUCCESS;
         }
      } else if (block instanceof SkullBlock && this.secretHead(pos)) {
         this.session.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
         this.session.level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
         this.counted(this.session.roomAt(pos));
         return InteractionResult.SUCCESS;
      } else {
         if (block instanceof LeverBlock) {
            this.session.gates.pulled(pos);
         }

         return InteractionResult.PASS;
      }
   }

   private void open(ServerPlayer player, BlockPos pos) {
      player.openMenu(new SimpleMenuProvider((id, inventory, who) -> ChestMenu.threeRows(id, inventory), Component.translatable("container.chest")));
      this.lid(pos, true);
      this.session
         .level
         .playSound(
            null,
            pos.getX() + 0.5,
            pos.getY() + 0.5,
            pos.getZ() + 0.5,
            SoundEvents.CHEST_OPEN,
            SoundSource.BLOCKS,
            0.5F,
            this.session.level.getRandom().nextFloat() * 0.1F + 0.9F
         );
   }

   private void lid(BlockPos pos, boolean open) {
      Block block = this.session.level.getBlockState(pos).getBlock();
      if (block instanceof ChestBlock) {
         this.session.level.blockEvent(pos, block, 1, open ? 1 : 0);
      }
   }

   private boolean secretHead(BlockPos pos) {
      if (!(this.session.level.getBlockEntity(pos) instanceof SkullBlockEntity skull)) {
         return false;
      } else {
         ResolvableProfile owner = skull.getOwnerProfile();
         UUID id = owner != null && owner.partialProfile() != null ? owner.partialProfile().id() : null;
         return WITHER_ESSENCE.equals(id) || REDSTONE_KEY.equals(id);
      }
   }

   void tick() {
      double range = PracticeRoomModule.I == null ? 3.0 : PracticeRoomModule.I.pickupRange.get();
      Iterator<Map$Entry<UUID, Placed>> it = this.items.entrySet().iterator();

      while (it.hasNext()) {
         Map$Entry<UUID, Placed> entry = (Map$Entry<UUID, Placed>)it.next();
         if (this.present(entry.getKey()) instanceof ItemEntity item) {
            Player nearest = this.session.level.getNearestPlayer(item, range);
            if (nearest != null && !nearest.isSpectator()) {
               item.playerTouch(nearest);
            }
         } else if (this.taken(entry.getKey())) {
            it.remove();
            this.goneItems.put(entry.getKey(), entry.getValue());
            this.counted(entry.getValue());
         }
      }

      it = this.bats.entrySet().iterator();

      while (it.hasNext()) {
         Map$Entry<UUID, Home> entry = (Map$Entry<UUID, Home>)it.next();
         if (this.present(entry.getKey()) instanceof Bat bat && bat.isAlive()) {
            if (bat.position().distanceTo(entry.getValue().at()) > 8.0) {
               Vec3 home = entry.getValue().at();
               bat.snapTo(home.x, home.y, home.z, bat.getYRot(), bat.getXRot());
            }

            bat.setNoAi(PracticeRoomModule.I != null && !PracticeRoomModule.I.batsMove.get());
         } else if (this.taken(entry.getKey())) {
            it.remove();
            this.goneBats.put(entry.getKey(), entry.getValue());
            this.counted(entry.getValue().room());
         }
      }

      this.showCounter();
      if (this.session.server.getTickCount() % 20 == 0) {
         this.clearOrphans();
      }
   }

   private Entity present(UUID id) {
      Entity entity = this.session.level.getEntity(id);
      if (entity != null && !entity.isRemoved()) {
         this.seen.put(id, entity);
      }

      return entity;
   }

   private boolean taken(UUID id) {
      Entity last = (Entity)this.seen.get(id);
      if (last == null) {
         return true;
      } else {
         RemovalReason reason = last.getRemovalReason();
         return reason != null ? reason.shouldDestroy() : last instanceof Bat bat && !bat.isAlive();
      }
   }

   private void clearOrphans() {
      List<Entity> orphans = new ArrayList();

      for (Entity entity : this.session.level.getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_secret") && !this.items.containsKey(entity.getUUID()) && !this.bats.containsKey(entity.getUUID())) {
            orphans.add(entity);
         }
      }

      orphans.forEach(Entity::discard);
   }

   private void counted(Placed room) {
      if (room != null) {
         this.found.merge(room, 1, Integer::sum);
      }
   }

   private void uncounted(Placed room) {
      if (room != null) {
         this.found.computeIfPresent(room, (key, count) -> count > 1 ? count - 1 : null);
      }
   }

   void restored(Entity entity) {
      UUID id = entity.getUUID();
      Placed item = (Placed)this.goneItems.remove(id);
      if (item != null) {
         this.items.put(id, item);
         this.uncounted(item);
      }

      Home bat = (Home)this.goneBats.remove(id);
      if (bat != null) {
         this.bats.put(id, bat);
         this.uncounted(bat.room());
      }

      if (this.items.containsKey(id) || this.bats.containsKey(id)) {
         this.seen.put(id, entity);
      }
   }

   int found(Placed room) {
      return (Integer)this.found.getOrDefault(room, 0);
   }

   private void showCounter() {
      List<ServerPlayer> players = this.session.server.getPlayerList().getPlayers();
      Placed here = players.isEmpty() ? null : this.session.roomAt(((ServerPlayer)players.getFirst()).blockPosition());
      if (here == null) {
         here = this.shownRoom;
      }

      if (here != null) {
         int count = (Integer)this.found.getOrDefault(here, 0);
         if (here != this.shownRoom || count != this.shownFound) {
            if (here != this.shownRoom) {
               this.session.sidebar.room(here.name());
            }

            this.shownRoom = here;
            this.shownFound = count;
            this.session.sidebar.secrets(count, here.room() == null ? 0 : here.room().data().secrets());
         }
      }
   }

   private static synchronized Map<String, JsonObject> data() {
      if (data != null) {
         return data;
      } else {
         data = new HashMap();

         try {
            InputStream in = AssetPack.open("/assets/ashfall/dungeonrooms/secrets.json");

            try {
               if (in == null) {
                  Logger.error("practice secrets missing from the jar");
               } else {
                  JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();

                  for (Map$Entry<String, JsonElement> entry : root.entrySet()) {
                     data.put(entry.getKey(), entry.getValue().getAsJsonObject());
                  }
               }
            } catch (Throwable var5) {
               if (in != null) {
                  try {
                     in.close();
                  } catch (Throwable var4) {
                     var5.addSuppressed(var4);
                  }
               }

               throw var5;
            }

            if (in != null) {
               in.close();
            }
         } catch (Exception var6) {
            Logger.error("practice secrets unreadable, error=" + var6);
         }

         return data;
      }
   }

   private static List<BlockPos> positions(JsonObject room, String kind) {
      List<BlockPos> out = new ArrayList();
      if (!room.has(kind)) {
         return out;
      } else {
         for (JsonElement raw : room.getAsJsonArray(kind)) {
            JsonArray triple = raw.getAsJsonArray();
            out.add(new BlockPos(triple.get(0).getAsInt(), triple.get(1).getAsInt(), triple.get(2).getAsInt()));
         }

         return out;
      }
   }
}
