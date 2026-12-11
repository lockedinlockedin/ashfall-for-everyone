package com.notmeower.client.impl.dungeon.practice;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.api.BloodRoom;
import com.notmeower.client.impl.dungeon.practice.BloodSim.Case;
import com.notmeower.client.impl.dungeon.practice.BloodSim.Due;
import com.notmeower.client.impl.dungeon.practice.BloodSim.Flight;
import com.notmeower.client.impl.dungeon.practice.BloodSim.Live;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Rotations;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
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
final class BloodSim {
   static final String TAG = "ashfall_practice_blood";
   static final String ROOM = "Blood";
   private static final int GREETING_GAP = 80;
   private static final int FIRST_SUMMON = 240;
   private static final int FIRST_WAVE = 4;
   private static final int WAVE_PAUSE = 60;
   private static final int HEAD_FLIGHT = 40;
   private static final int PORTAL_DELAY = 80;
   private static final double WATCHER_ACCEL = 0.08;
   private static final double WATCHER_SPEED = 0.64;
   private static final double PERCH_HEIGHT = 4.0;
   private static final double LANDING_HEIGHT = 7.0;
   private static final double FALL_ACCEL = 0.08;
   private static final double FALL_MAX = 3.92;
   private static final List<String> GREETING = List.of(
      "Things feel a little more roomy now, eh?",
      "I've knocked down those pillars to go for a more... open concept.",
      "Plus I needed to give my new friends some space to roam..."
   );
   private static final List<String> SUMMON_LINES = List.of(
      "This guy looks like a fighter.", "Hmmm... this one!", "You'll do.", "Go, fight!", "Go and live again!"
   );
   private static final List<String> KILL_LINES = List.of("Not bad.", "That one was weak anyway.", "I'm impressed.", "Very nice.", "Aw, I liked that one.");
   static final String RELEASE_LINE = "Let's see how you can handle this.";
   static final String ENOUGH_LINE = "That will be enough for now.";
   static final String PROVEN_LINE = "You have proven yourself. You may pass.";
   private static final List<String> UNDEAD = List.of(
      "Revoker",
      "Psycho",
      "Reaper",
      "Cannibal",
      "Mute",
      "Ooze",
      "Putrid",
      "Freak",
      "Leech",
      "Tear",
      "Parasite",
      "Flamer",
      "Skull",
      "Mr. Dead",
      "Vader",
      "Frost",
      "Walker"
   );
   private static final List<String> FLOOR_BOSSES = List.of("Bonzo", "Scarf", "Livid", "Spirit Bear");
   private static final double UNDEAD_HEALTH = 250000.0;
   private static final double BOSS_HEALTH = 2.0E7;
   private static final double GIANT_HEALTH = 1.0E7;
   private static final int SUMMONS = 19;
   private static final String WATCHER_TEXTURE = "ewogICJ0aW1lc3RhbXAiIDogMTc0Njg0OTQ1NjQxOSwKICAicHJvZmlsZUlkIiA6ICIxZjk0OTQzN2RlYmQ0ODgyYTlhYzZhZmZmN2RhNDcxMSIsCiAgInByb2ZpbGVOYW1lIiA6ICJNaWlra2FLYSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS83YjBkNTI3OGNkZWUwNGM1MjBhOWY1ZDE1M2E1MmI0ZWZjNzBmMzAzMjM5MjY2OGQyMTExNjJkNWFkYzAxYjExIiwKICAgICAgIm1ldGFkYXRhIiA6IHsKICAgICAgICAibW9kZWwiIDogInNsaW0iCiAgICAgIH0KICAgIH0KICB9Cn0=";
   private static final String WATCHER_SIGNATURE = "awvIfqy7f12hqzBY/BZrhqCpC3xl0zeb0xTOVERZlzXsmk+ZivSyC8ZAlsR1Kmam0aLNDlvO3Nrl8ZGg5n77H+aUkZsoGz4DsuV2GoFv71UxXpPgAVkiCw0kPmNr9O17JChNU2HrO2hd1X3kqPX9gbA/JZ4+kCpcmbEtr7+VAl7xScOEWvKZPimdijG6hkNrBnkcttk+TYdIenrKNrZf346l2nD9nRif+1istHv9ouxZ7GguZPFFTTqtuljhdjsDQ5lQnFN/Q0b4cENMErlAkzam4n2jwTBJPWz9BeIUdgpOr4qyp4bTOLrD3mVfdSEJ+Q4hMjQLZZeYLxMZLSCqm56ns+rzm7O0aj7/+sjxngWZuT8z4U+g2J5QOOA3n8R3Z+QvEHitb1RZdM8DccYb9VwSbGG2jZ8acInxSoIT5bFWWfp0Bh+rwfuNe+v2hFReyUz35BwKrYUOxqL4+A7/McSpik/C+9BVMYL5n78FMD+1+SlJniMwAoPlRpz87yGYivEH9aAlEnTLE+7Tpp6wsiFCaQp5WJ8vfJnV9HVxDYjFs7xB29Cw+FIQnYSsT5U7Uv6znjBMWRmHI9zeU7GzQ0eNQkThSbzX+dE/c1WyPXVuL/wTfefbgh6jm1i6rNGz/a3RdnWk8ItXu/pYQjSmKnc2FJH+x28VXkYl3qQr0gw=";
   private final PracticeSession session;
   private final Random random = new Random();
   private Placed room;
   private Vec3 centre;
   private double floor;
   private final List<Case> cases = new ArrayList();
   private final UUID[] caseHeads = new UUID[30];
   private final List<BlockPos> portal = new ArrayList();
   private Axis portalAxis = Axis.X;
   private BloodSim.State state = BloodSim.State.IDLE;
   private int now;
   private final List<Due> due = new ArrayList();
   private UUID watcher;
   private final List<UUID> eyes = new ArrayList();
   private final Deque<Vec3> watcherPath = new ArrayDeque();
   private Runnable watcherArrived;
   private final List<Flight> flights = new ArrayList();
   private final List<Live> live = new ArrayList();
   private final List<Integer> order = new ArrayList();
   private final List<String> names = new ArrayList();
   private int summoned;
   private int killed;
   private int startedAt;
   private ServerBossEvent bar;
   private boolean doorOpened;

   BloodSim(PracticeSession session) {
      this.session = session;
   }

   void place() {
      this.clearTagged();
      if (this.bar != null) {
         this.bar.removeAllPlayers();
      }

      this.bar = null;
      this.due.clear();
      this.flights.clear();
      this.live.clear();
      this.eyes.clear();
      this.watcherPath.clear();
      this.watcherArrived = null;
      this.watcher = null;
      this.state = BloodSim.State.IDLE;
      this.doorOpened = false;
      this.summoned = this.killed = 0;
      this.room = null;

      for (Placed placed : this.session.rooms) {
         if ("Blood".equals(placed.name())) {
            this.room = placed;
         }
      }

      if (this.room != null) {
         this.readRoom();
         String[] signatures = (String[])BloodRoom.signatures().stream().sorted().toArray(String[]::new);

         for (int i = 0; i < this.cases.size() && i < this.caseHeads.length; i++) {
            ArmorStand head = this.headStand(((Case)this.cases.get(i)).head(), signatures.length == 0 ? null : signatures[i % signatures.length]);
            this.caseHeads[i] = head == null ? null : head.getUUID();
         }

         Logger.info(
            "practice blood room ready, cases="
               + this.cases.size()
               + ", portal="
               + this.portal.size()
               + ", centre="
               + BlockPos.containing(this.centre).toShortString()
         );
      }
   }

   private void readRoom() {
      this.cases.clear();
      this.portal.clear();
      DungeonRoomFile$Loaded file = this.room.file();
      BlockPos min = file.min();
      BlockPos cell = this.room.room() != null
         ? (BlockPos)this.room.room().cells().getFirst()
         : new BlockPos(min.getX() + file.sizeX() / 2, 0, min.getZ() + file.sizeZ() / 2);
      this.centre = new Vec3(cell.getX() + 0.5, 0.0, cell.getZ() + 0.5);
      this.floor = 68.0;

      for (int y = 80; y > min.getY(); y--) {
         if (!this.session.level.getBlockState(new BlockPos(cell.getX(), y, cell.getZ())).isAir()) {
            this.floor = y + 1;
            break;
         }
      }

      this.centre = new Vec3(this.centre.x, this.floor, this.centre.z);
      List<BlockPos> glass = new ArrayList();
      List<BlockPos> obsidian = new ArrayList();
      MutableBlockPos at = new MutableBlockPos();

      for (int yx = 0; yx < file.sizeY(); yx++) {
         for (int z = 0; z < file.sizeZ(); z++) {
            for (int x = 0; x < file.sizeX(); x++) {
               at.set(min.getX() + x, min.getY() + yx, min.getZ() + z);
               BlockState state = this.session.level.getBlockState(at);
               if (state.is(Blocks.RED_STAINED_GLASS)) {
                  glass.add(at.immutable());
               } else if (state.is(Blocks.OBSIDIAN)) {
                  obsidian.add(at.immutable());
               }
            }
         }
      }

      glass.sort(
         Comparator.comparingInt(pos -> pos.getY()).thenComparingDouble(pos -> Math.atan2(pos.getZ() + 0.5 - this.centre.z, pos.getX() + 0.5 - this.centre.x))
      );

      for (BlockPos window : glass) {
         double dx = window.getX() + 0.5 - this.centre.x;
         double dz = window.getZ() + 0.5 - this.centre.z;
         boolean xWall = Math.abs(dx) >= Math.abs(dz);
         int inX = xWall ? -((int)Math.signum(dx)) : 0;
         int inZ = xWall ? 0 : -((int)Math.signum(dz));
         Vec3 head = new Vec3(window.getX() - inX + 0.5, window.getY() - 1.2, window.getZ() - inZ + 0.5);
         Vec3 spot = new Vec3(window.getX() + 2 * inX + 0.5, window.getY() - 2, window.getZ() + 2 * inZ + 0.5);
         this.cases.add(new Case(head, spot));
      }

      if (obsidian.size() >= 8) {
         int x0 = Integer.MAX_VALUE;
         int y0 = Integer.MAX_VALUE;
         int z0 = Integer.MAX_VALUE;
         int x1 = Integer.MIN_VALUE;
         int y1 = Integer.MIN_VALUE;
         int z1 = Integer.MIN_VALUE;

         for (BlockPos pos : obsidian) {
            x0 = Math.min(x0, pos.getX());
            y0 = Math.min(y0, pos.getY());
            z0 = Math.min(z0, pos.getZ());
            x1 = Math.max(x1, pos.getX());
            y1 = Math.max(y1, pos.getY());
            z1 = Math.max(z1, pos.getZ());
         }

         this.portalAxis = x1 - x0 >= z1 - z0 ? Axis.X : Axis.Z;

         for (int yx = y0 + 1; yx < y1; yx++) {
            if (this.portalAxis == Axis.X) {
               for (int xx = x0 + 1; xx < x1; xx++) {
                  this.portal.add(new BlockPos(xx, yx, z0));
               }
            } else {
               for (int z = z0 + 1; z < z1; z++) {
                  this.portal.add(new BlockPos(x0, yx, z));
               }
            }
         }
      }
   }

   void doorOpened() {
      this.doorOpened = true;
   }

   void tick() {
      if (this.room != null) {
         this.now++;
         if (this.state == BloodSim.State.IDLE) {
            if (this.doorOpened || this.anyoneInside()) {
               this.start();
            }
         } else {
            this.runDue();
            this.moveWatcher();
            this.flyHeads();
            this.watchMobs();
            if (this.state == BloodSim.State.OPEN) {
               this.enterPortal();
            }

            if (this.bar != null && this.now % 20 == 0) {
               for (ServerPlayer player : this.session.level.players()) {
                  this.bar.addPlayer(player);
               }
            }
         }
      }
   }

   private boolean anyoneInside() {
      for (ServerPlayer player : this.session.level.players()) {
         if (!player.isSpectator() && this.session.roomAt(player.blockPosition()) == this.room) {
            return true;
         }
      }

      return false;
   }

   private void start() {
      this.state = BloodSim.State.RUNNING;
      this.startedAt = this.now;
      Vec3 perch = this.perch();
      Mob body = this.mob(EntityType.ZOMBIE, perch, "The Watcher", true);
      if (body != null) {
         body.setItemSlot(
            EquipmentSlot.HEAD,
            head(
               "ewogICJ0aW1lc3RhbXAiIDogMTc0Njg0OTQ1NjQxOSwKICAicHJvZmlsZUlkIiA6ICIxZjk0OTQzN2RlYmQ0ODgyYTlhYzZhZmZmN2RhNDcxMSIsCiAgInByb2ZpbGVOYW1lIiA6ICJNaWlra2FLYSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS83YjBkNTI3OGNkZWUwNGM1MjBhOWY1ZDE1M2E1MmI0ZWZjNzBmMzAzMjM5MjY2OGQyMTExNjJkNWFkYzAxYjExIiwKICAgICAgIm1ldGFkYXRhIiA6IHsKICAgICAgICAibW9kZWwiIDogInNsaW0iCiAgICAgIH0KICAgIH0KICB9Cn0=",
               "awvIfqy7f12hqzBY/BZrhqCpC3xl0zeb0xTOVERZlzXsmk+ZivSyC8ZAlsR1Kmam0aLNDlvO3Nrl8ZGg5n77H+aUkZsoGz4DsuV2GoFv71UxXpPgAVkiCw0kPmNr9O17JChNU2HrO2hd1X3kqPX9gbA/JZ4+kCpcmbEtr7+VAl7xScOEWvKZPimdijG6hkNrBnkcttk+TYdIenrKNrZf346l2nD9nRif+1istHv9ouxZ7GguZPFFTTqtuljhdjsDQ5lQnFN/Q0b4cENMErlAkzam4n2jwTBJPWz9BeIUdgpOr4qyp4bTOLrD3mVfdSEJ+Q4hMjQLZZeYLxMZLSCqm56ns+rzm7O0aj7/+sjxngWZuT8z4U+g2J5QOOA3n8R3Z+QvEHitb1RZdM8DccYb9VwSbGG2jZ8acInxSoIT5bFWWfp0Bh+rwfuNe+v2hFReyUz35BwKrYUOxqL4+A7/McSpik/C+9BVMYL5n78FMD+1+SlJniMwAoPlRpz87yGYivEH9aAlEnTLE+7Tpp6wsiFCaQp5WJ8vfJnV9HVxDYjFs7xB29Cw+FIQnYSsT5U7Uv6znjBMWRmHI9zeU7GzQ0eNQkThSbzX+dE/c1WyPXVuL/wTfefbgh6jm1i6rNGz/a3RdnWk8ItXu/pYQjSmKnc2FJH+x28VXkYl3qQr0gw="
            )
         );
         AttributeInstance scale = body.getAttribute(Attributes.SCALE);
         if (scale != null) {
            scale.setBaseValue(1.5);
         }

         body.setCustomName(Component.literal("The Watcher").withStyle(ChatFormatting.RED));
         body.setCustomNameVisible(true);
         this.watcher = body.getUUID();
         Vec3 side = this.sideways();

         for (int sign : new int[]{-1, 1}) {
            Mob eye = this.mob(EntityType.ZOMBIE, perch.add(side.scale(3 * sign)).add(0.0, 1.0, 0.0), "Watchful Eye", true);
            if (eye != null) {
               eye.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.ENDER_EYE));
               eye.setCustomName(Component.literal("Watchful Eye").withStyle(ChatFormatting.DARK_PURPLE));
               eye.setCustomNameVisible(true);
               this.eyes.add(eye.getUUID());
            }
         }

         this.names.clear();
         this.names.add("Diamante Giant");
         this.names.add((String)FLOOR_BOSSES.get(this.random.nextInt(FLOOR_BOSSES.size())));
         List<String> undead = new ArrayList(UNDEAD);
         Collections.shuffle(undead, this.random);

         while (this.names.size() < 19) {
            this.names.add((String)undead.get((this.names.size() - 2) % undead.size()));
         }

         this.order.clear();

         for (int i = 0; i < this.cases.size(); i++) {
            this.order.add(i);
         }

         this.bar = new ServerBossEvent(UUID.randomUUID(), this.barTitle(), BossBarColor.RED, BossBarOverlay.PROGRESS);

         for (ServerPlayer player : this.session.level.players()) {
            this.bar.addPlayer(player);
         }

         for (int i = 0; i < GREETING.size(); i++) {
            String line = (String)GREETING.get(i);
            this.later(i * 80, () -> this.say(line));
         }

         this.later(240, this::summonNext);
         Logger.info("practice blood started, by=" + (this.doorOpened ? "door" : "entry") + ", summons=19");
      }
   }

   private void summonNext() {
      if (this.state == BloodSim.State.RUNNING) {
         if (this.summoned >= Math.min(19, this.order.size())) {
            this.flyWatcher(this.perch(), () -> this.say("That will be enough for now."));
         } else {
            int index = (Integer)this.order.get(this.summoned);
            Case chosen = (Case)this.cases.get(index);
            this.flyWatcher(chosen.spot(), () -> {
               String name = (String)this.names.get(this.summoned);
               this.summoned++;
               this.launchHead(index, name);
               this.say((String)SUMMON_LINES.get(this.random.nextInt(SUMMON_LINES.size())));
               if (this.summoned == 4) {
                  this.flyWatcher(this.perch(), () -> this.say("Let's see how you can handle this."));
                  this.later(60, this::summonNext);
               } else {
                  this.summonNext();
               }
            });
         }
      }
   }

   private void launchHead(int index, String name) {
      Entity head = this.caseHeads[index] == null ? null : this.session.level.getEntity(this.caseHeads[index]);
      this.caseHeads[index] = null;
      Vec3 from = head != null ? head.position() : ((Case)this.cases.get(index)).head();
      if (head == null) {
         ArmorStand fresh = this.headStand(from, null);
         if (fresh == null) {
            return;
         }

         head = fresh;
      }

      this.flights.add(new Flight(head.getUUID(), from, this.landing(), this.now, name));
   }

   private void flyHeads() {
      Iterator<Flight> it = this.flights.iterator();

      while (it.hasNext()) {
         Flight flight = (Flight)it.next();
         Entity stand = this.session.level.getEntity(flight.stand());
         int t = this.now - flight.started();
         if (t < 40 && stand != null) {
            Vec3 at = flight.from().add(flight.to().subtract(flight.from()).scale((t + 1) / 40.0));
            stand.snapTo(at.x, at.y, at.z, stand.getYRot(), 0.0F);
            if (stand instanceof ArmorStand armorStand) {
               Rotations pose = armorStand.getHeadPose();
               armorStand.setHeadPose(new Rotations(pose.x(), pose.y() + 25.0F, pose.z()));
            }
         } else {
            if (stand != null) {
               stand.discard();
            }

            it.remove();
            this.summonMob(flight.to(), flight.name());
         }
      }
   }

   private void summonMob(Vec3 at, String name) {
      boolean giant = name.endsWith("Giant");
      boolean boss = FLOOR_BOSSES.contains(name);
      Mob body = this.mob(giant ? EntityType.GIANT : EntityType.ZOMBIE, at, name, false);
      if (body != null) {
         if (!giant) {
            body.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
            body.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
            body.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(boss ? Items.BLAZE_ROD : Items.IRON_SWORD));
         }

         UUID bodyId = body.getUUID();
         ArmorStand stand = (ArmorStand)EntityType.ARMOR_STAND.create(this.session.level, EntitySpawnReason.COMMAND);
         if (stand != null) {
            int id = body.getId() + 1;
            if (stand.getId() != id && this.session.level.getEntity(id) == null) {
               stand.setId(id);
            }

            stand.setInvisible(true);
            stand.setInvulnerable(true);
            stand.setNoGravity(true);
            stand.setCustomName(label(name, giant ? 1.0E7 : (boss ? 2.0E7 : 250000.0)));
            stand.setCustomNameVisible(true);
            stand.addTag("ashfall_practice_blood");
            placeLabel(body, stand);
            this.session.level.addFreshEntity(stand);
         }

         this.live.add(new Live(bodyId, stand == null ? null : stand.getUUID(), name));
         this.session.level.playSound(null, BlockPos.containing(at), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.HOSTILE, 1.0F, 2.0F);
      }
   }

   private static MutableComponent label(String name, double health) {
      return Component.literal("☠ ")
         .withStyle(ChatFormatting.DARK_GREEN)
         .append(Component.literal(name + " ").withStyle(ChatFormatting.RED))
         .append(Component.literal(StarredMobs.figure(health)).withStyle(ChatFormatting.YELLOW))
         .append(Component.literal("❤").withStyle(ChatFormatting.RED));
   }

   private static void placeLabel(Entity body, Entity stand) {
      stand.snapTo(body.getX(), body.getY() + body.getBbHeight() + 0.35 - stand.getBbHeight(), body.getZ(), 0.0F, 0.0F);
   }

   private void watchMobs() {
      Iterator<Live> it = this.live.iterator();

      while (it.hasNext()) {
         Live mob = (Live)it.next();
         Entity body = this.session.level.getEntity(mob.body);
         Entity stand = mob.stand == null ? null : this.session.level.getEntity(mob.stand);
         if (body != null || this.session.level.areEntitiesLoaded(ChunkPos.pack(BlockPos.containing(this.centre)))) {
            if (body instanceof Mob living && living.isAlive()) {
               if (body.getY() > this.floor) {
                  mob.fall = Math.min(3.92, mob.fall + 0.08);
                  body.snapTo(body.getX(), Math.max(this.floor, body.getY() - mob.fall), body.getZ(), body.getYRot(), 0.0F);
               }

               if (stand != null) {
                  placeLabel(body, stand);
               }
            } else {
               if (stand != null) {
                  stand.discard();
               }

               it.remove();
               this.killed();
            }
         }
      }
   }

   private void killed() {
      this.killed++;
      if (this.bar != null) {
         this.bar.setName(this.barTitle());
         this.bar.setProgress(Math.max(0.0F, (19 - this.killed) / 19.0F));
      }

      if (this.killed < 19) {
         this.say((String)KILL_LINES.get(this.random.nextInt(KILL_LINES.size())));
      } else {
         this.say("You have proven yourself. You may pass.");
         this.state = BloodSim.State.CLEARED;
         Logger.info("practice blood cleared, ticks=" + (this.now - this.startedAt));
         this.later(80, this::openPortal);
      }
   }

   private void openPortal() {
      this.discard(this.watcher);
      this.watcher = null;
      this.eyes.forEach(this::discard);
      this.eyes.clear();
      if (this.bar != null) {
         this.bar.removeAllPlayers();
      }

      this.bar = null;
      BlockState block = (BlockState)Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, this.portalAxis);

      for (BlockPos pos : this.portal) {
         this.session.level.setBlock(pos, block, 818);
      }

      if (!this.portal.isEmpty()) {
         LightningBolt bolt = (LightningBolt)EntityType.LIGHTNING_BOLT.create(this.session.level, EntitySpawnReason.TRIGGERED);
         if (bolt != null) {
            BlockPos foot = (BlockPos)this.portal.getFirst();
            bolt.snapTo(foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5);
            bolt.setVisualOnly(true);
            this.session.level.addFreshEntity(bolt);
         }
      }

      this.state = BloodSim.State.OPEN;
   }

   private void enterPortal() {
      if (!this.portal.isEmpty()) {
         AABB inside = new AABB((BlockPos)this.portal.getFirst()).minmax(new AABB((BlockPos)this.portal.getLast()));
         DungeonRoomFile$Loaded boss = this.session.build.boss();

         for (ServerPlayer player : this.session.level.players()) {
            if (!player.isSpectator() && player.getBoundingBox().intersects(inside)) {
               player.setDeltaMovement(Vec3.ZERO);
               if (boss != null) {
                  BlockPos spawn = boss.spawn();
                  player.teleportTo(this.session.level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
               } else {
                  BlockPos spawn = this.session.build.spawn();
                  player.teleportTo(
                     this.session.level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), true
                  );
                  player.sendSystemMessage(Component.literal("There's no boss room here. /reset plays it again.").withStyle(ChatFormatting.YELLOW));
               }
            }
         }
      }
   }

   private void flyWatcher(Vec3 to, Runnable arrived) {
      Entity body = this.watcher == null ? null : this.session.level.getEntity(this.watcher);
      if (body == null) {
         if (arrived != null) {
            arrived.run();
         }
      } else {
         Vec3 from = body.position();
         double distance = to.distanceTo(from);
         this.watcherPath.clear();
         this.watcherArrived = arrived;
         if (distance < 1.0E-6) {
            this.watcherPath.add(to);
         } else {
            double accelDistance = 2.56;
            int accelTicks;
            int cruiseTicks;
            if (distance < 2.0 * accelDistance) {
               accelTicks = (int)Math.ceil(Math.sqrt(distance * 0.08) / 0.08);
               cruiseTicks = 0;
            } else {
               accelTicks = (int)Math.ceil(8.0);
               cruiseTicks = (int)Math.ceil((distance - 2.0 * accelDistance) / 0.64);
            }

            int ticks = 2 * accelTicks + cruiseTicks;
            Vec3 step = to.subtract(from).normalize();
            double travelled = 0.0;

            for (int i = 0; i < ticks; i++) {
               double speed = i < accelTicks
                  ? 0.08 * (i + 1)
                  : (i < accelTicks + cruiseTicks ? 0.64 : Math.max(0.0, 0.64 - 0.08 * (i - accelTicks - cruiseTicks + 1)));
               travelled = Math.min(distance, travelled + speed);
               this.watcherPath.add(i == ticks - 1 ? to : from.add(step.scale(travelled)));
            }
         }
      }
   }

   private void moveWatcher() {
      if (!this.watcherPath.isEmpty()) {
         Entity body = this.watcher == null ? null : this.session.level.getEntity(this.watcher);
         Vec3 next = (Vec3)this.watcherPath.poll();
         if (body != null) {
            Vec3 look = next.subtract(body.position());
            float yaw = look.horizontalDistanceSqr() < 1.0E-6 ? body.getYRot() : (float)Math.toDegrees(Math.atan2(-look.x, look.z));
            body.snapTo(next.x, next.y, next.z, yaw, 0.0F);
            body.setYHeadRot(yaw);
         }

         if (this.watcherPath.isEmpty() && this.watcherArrived != null) {
            Runnable arrived = this.watcherArrived;
            this.watcherArrived = null;
            arrived.run();
         }
      }
   }

   private Vec3 perch() {
      return new Vec3(this.centre.x, this.floor + 4.0, this.centre.z);
   }

   private Vec3 landing() {
      return new Vec3(this.centre.x, this.floor + 7.0, this.centre.z);
   }

   private Vec3 sideways() {
      return this.portalAxis == Axis.X ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 0.0, 1.0);
   }

   private Component barTitle() {
      return Component.literal("﴾ ")
         .withStyle(new ChatFormatting[]{ChatFormatting.GOLD, ChatFormatting.BOLD})
         .append(Component.literal("The Watcher").withStyle(ChatFormatting.RED))
         .append(Component.literal(" ﴿ ").withStyle(new ChatFormatting[]{ChatFormatting.GOLD, ChatFormatting.BOLD}))
         .append(Component.literal(String.valueOf(19 - this.killed)).withStyle(ChatFormatting.YELLOW))
         .append(Component.literal("❤").withStyle(ChatFormatting.RED));
   }

   private void say(String line) {
      this.session
         .server
         .getPlayerList()
         .broadcastSystemMessage(
            Component.literal("[BOSS] The Watcher").withStyle(ChatFormatting.RED).append(Component.literal(": " + line).withStyle(ChatFormatting.WHITE)), false
         );
   }

   private void later(int ticks, Runnable action) {
      this.due.add(new Due(this.now + ticks, action));
   }

   private void runDue() {
      if (!this.due.isEmpty()) {
         List<Due> ready = new ArrayList();
         Iterator<Due> it = this.due.iterator();

         while (it.hasNext()) {
            Due next = (Due)it.next();
            if (next.tick() <= this.now) {
               ready.add(next);
               it.remove();
            }
         }

         ready.forEach(nextx -> nextx.action().run());
      }
   }

   private Mob mob(EntityType<? extends Mob> type, Vec3 at, String name, boolean untouchable) {
      Mob body = (Mob)type.create(this.session.level, EntitySpawnReason.COMMAND);
      if (body == null) {
         return null;
      } else {
         body.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
         body.setNoAi(true);
         body.setSilent(true);
         body.setPersistenceRequired();
         body.addTag("ashfall_practice_blood");
         body.setDropChance(EquipmentSlot.HEAD, 0.0F);
         body.setDropChance(EquipmentSlot.CHEST, 0.0F);
         body.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
         if (untouchable) {
            body.setInvulnerable(true);
            body.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0, false, false));
            body.setInvisible(true);
         } else {
            AttributeInstance health = body.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) {
               health.setBaseValue(1.0);
            }

            body.setHealth(1.0F);
         }

         this.session.level.addFreshEntity(body);
         return body;
      }
   }

   private ArmorStand headStand(Vec3 at, String signature) {
      ArmorStand stand = (ArmorStand)EntityType.ARMOR_STAND.create(this.session.level, EntitySpawnReason.COMMAND);
      if (stand == null) {
         return null;
      } else {
         stand.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
         stand.setInvisible(true);
         stand.setInvulnerable(true);
         stand.setNoGravity(true);
         stand.setItemSlot(
            EquipmentSlot.HEAD,
            signature == null
               ? new ItemStack(Items.ZOMBIE_HEAD)
               : head(
                  "ewogICJ0aW1lc3RhbXAiIDogMTc0Njg0OTQ1NjQxOSwKICAicHJvZmlsZUlkIiA6ICIxZjk0OTQzN2RlYmQ0ODgyYTlhYzZhZmZmN2RhNDcxMSIsCiAgInByb2ZpbGVOYW1lIiA6ICJNaWlra2FLYSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS83YjBkNTI3OGNkZWUwNGM1MjBhOWY1ZDE1M2E1MmI0ZWZjNzBmMzAzMjM5MjY2OGQyMTExNjJkNWFkYzAxYjExIiwKICAgICAgIm1ldGFkYXRhIiA6IHsKICAgICAgICAibW9kZWwiIDogInNsaW0iCiAgICAgIH0KICAgIH0KICB9Cn0=",
                  signature
               )
         );
         stand.addTag("ashfall_practice_blood");
         this.session.level.addFreshEntity(stand);
         return stand;
      }
   }

   private static ItemStack head(String texture, String signature) {
      Multimap<String, Property> properties = HashMultimap.create();
      properties.put("textures", new Property("textures", texture, signature));
      ItemStack skull = new ItemStack(Items.PLAYER_HEAD);
      skull.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(UUID.randomUUID(), "blood", new PropertyMap(properties))));
      return skull;
   }

   private void discard(UUID id) {
      Entity entity = id == null ? null : this.session.level.getEntity(id);
      if (entity != null) {
         entity.discard();
      }
   }

   private void clearTagged() {
      List<Entity> tagged = new ArrayList();

      for (Entity entity : this.session.level.getAllEntities()) {
         if (entity.entityTags().contains("ashfall_practice_blood")) {
            tagged.add(entity);
         }
      }

      tagged.forEach(Entity::discard);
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
   private static enum State {
      IDLE,
      RUNNING,
      CLEARED,
      OPEN;
   }
}
