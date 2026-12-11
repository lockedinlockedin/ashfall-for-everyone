package com.notmeower.client.impl.dungeon.api;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.utils.AssetPack;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SkullTexture;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

public final class BloodRoom {
   private static final String ROOM_NAME = "Blood";
   private static final int ENOUGH = 25;
   private static final String RELEASE_LINE = "[BOSS] The Watcher: Let's see how you can handle this.";
   private static final String WATCHER_PREFIX = "[BOSS] The Watcher: ";
   private static final int ARRIVAL_TICKS = 40;
   private static final BloodRoom LISTENER = new BloodRoom();
   private static Set<String> signatures;
   private static final Map<Integer, BloodRoom.Mob> TRACKED = new HashMap();
   private static volatile List<BloodRoom.Mob> toRender = List.of();
   private static volatile boolean firstSpawns = true;
   private static volatile long killCueServerTick = -1L;
   private static volatile int killCueClientTick = -1;
   private static volatile int clientTicks;
   private static volatile int bloodOpenedTick = -1;

   private BloodRoom() {
   }

   public static void install() {
      AshFallClient.eventBus.register(LISTENER);
   }

   public static boolean isInBlood() {
      if (LocationUtils.isCurrentArea(Island.DUNGEON) && !LocationUtils.inDungeonBoss()) {
         Room room = DungeonScanner.current();
         return room != null && "Blood".equals(room.data().name());
      } else {
         return false;
      }
   }

   public static List<BloodRoom.Mob> active() {
      return toRender;
   }

   public static int ticks() {
      return clientTicks;
   }

   public static int trackedCount() {
      synchronized (TRACKED) {
         return TRACKED.size();
      }
   }

   public static List<BloodRoom.Mob> tracked() {
      synchronized (TRACKED) {
         List<BloodRoom.Mob> mobs = new ArrayList(TRACKED.values());
         mobs.sort(Comparator.comparingInt(BloodRoom.Mob::tickStarted));
         return List.copyOf(mobs);
      }
   }

   public static void reset() {
      synchronized (TRACKED) {
         TRACKED.clear();
      }

      toRender = List.of();
      firstSpawns = true;
      killCueServerTick = -1L;
      killCueClientTick = -1;
      clientTicks = 0;
      bloodOpenedTick = -1;
   }

   public static Vec3 predict(Vec3 start, Vec3 current, int elapsedTicks, int targetTicks) {
      return elapsedTicks <= 0 ? current : current.add(current.subtract(start).scale((double)(targetTicks - elapsedTicks) / elapsedTicks));
   }

   public static boolean killCueScheduled() {
      return killCueServerTick >= 0L;
   }

   public static boolean killCueReady() {
      return killCueServerTick >= 0L && ServerClock.ticks() >= killCueServerTick;
   }

   public static boolean killCueGroundedFallbackReady() {
      return killCueClientTick >= 0 && clientTicks >= killCueClientTick;
   }

   public static long killCueServerTick() {
      return killCueServerTick;
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      reset();
   }

   @EventHandler
   private void onMove(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundMoveEntityPacket move
         && move.hasPosition()
         && (move.getXa() != 0 || move.getYa() != 0 || move.getZa() != 0)
         && isInBlood()) {
         Minecraft.getInstance().schedule(() -> readMove(move));
      }
   }

   private static void readMove(ClientboundMoveEntityPacket move) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && isInBlood()) {
         Entity entity = move.getEntity(level);
         if (entity != null) {
            Vec3 start = entity.position();
            Vec3 position = new Vec3(entity.getX() + move.getXa() / 4096.0, entity.getY() + move.getYa() / 4096.0, entity.getZ() + move.getZa() / 4096.0);
            recordMove(entity.getId(), start, position);
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         String line = ChatFormatting.stripFormatting(event.getMessage()).trim();
         if (bloodOpenedTick < 0 && line.startsWith("[BOSS] The Watcher: ") && line.length() > "[BOSS] The Watcher: ".length()) {
            bloodOpenedTick = clientTicks;
         }

         if ("[BOSS] The Watcher: Let's see how you can handle this.".equals(line)) {
            int now = clientTicks;
            int openedAt = bloodOpenedTick < 0 ? now : bloodOpenedTick;
            int seconds = Math.max(0, (now - openedAt) / 20);
            int moveTicks;
            if (seconds >= 31 && seconds < 34) {
               moveTicks = 36;
            } else if (seconds >= 28 && seconds < 31) {
               moveTicks = 33;
            } else if (seconds >= 25 && seconds < 28) {
               moveTicks = 30;
            } else if (seconds >= 22 && seconds < 25) {
               moveTicks = 27;
            } else if (seconds >= 1 && seconds < 22) {
               moveTicks = 24;
            } else {
               moveTicks = seconds + 3;
            }

            firstSpawns = false;
            killCueServerTick = ServerClock.ticks() + moveTicks;
            killCueClientTick = now + moveTicks;
         }
      }
   }

   @EventHandler
   private void onTick(PreClientTickEvent event) {
      clientTicks++;
      if (isInBlood()) {
         int now = clientTicks;
         synchronized (TRACKED) {
            if (TRACKED.size() < 25) {
               ClientLevel level = Minecraft.getInstance().level;
               if (level != null) {
                  for (Entity entity : level.entitiesForRendering()) {
                     if (entity instanceof ArmorStand && signatures().contains(textureSignature(entity))) {
                        TRACKED.computeIfAbsent(entity.getId(), ignored -> new BloodRoom.Mob(entity, entity.position(), firstSpawns, now));
                     }
                  }
               }
            }

            List<BloodRoom.Mob> active = new ArrayList();

            for (BloodRoom.Mob mob : TRACKED.values()) {
               if (!mob.entity().isRemoved()) {
                  mob.moveTo(mob.entity().position());
               }

               if (mob.moved() && now - mob.tickStarted() < 41 && mob.predictedPos() != null) {
                  active.add(mob);
               }
            }

            active.sort(Comparator.comparingInt(BloodRoom.Mob::arrivalTick));
            toRender = List.copyOf(active);
         }
      }
   }

   private static void recordMove(int entityId, Vec3 start, Vec3 position) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && isInBlood()) {
         Entity entity = level.getEntity(entityId);
         if (entity instanceof ArmorStand && signatures().contains(textureSignature(entity))) {
            synchronized (TRACKED) {
               BloodRoom.Mob mob = (BloodRoom.Mob)TRACKED.get(entity.getId());
               if (mob == null) {
                  if (TRACKED.size() >= 25) {
                     return;
                  }

                  mob = new BloodRoom.Mob(entity, start, firstSpawns, clientTicks);
                  TRACKED.put(entity.getId(), mob);
               }

               mob.moveTo(position);
            }
         }
      }
   }

   public static String textureSignature(Entity entity) {
      return SkullTexture.of(entity);
   }

   public static Set<String> signatures() {
      if (signatures != null) {
         return signatures;
      } else {
         Set<String> loaded = new HashSet();
         String path = "assets/ashfall/dungeon/blood_textures.txt";

         try {
            InputStream stream = AssetPack.open(path);

            try {
               if (stream == null) {
                  Logger.error("blood textures missing, blood camp will find nothing, path=" + path);
               } else {
                  BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));

                  String line;
                  while ((line = reader.readLine()) != null) {
                     String trimmed = line.trim();
                     if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                        loaded.add(trimmed);
                     }
                  }
               }
            } catch (Throwable var7) {
               if (stream != null) {
                  try {
                     stream.close();
                  } catch (Throwable var6) {
                     var7.addSuppressed(var6);
                  }
               }

               throw var7;
            }

            if (stream != null) {
               stream.close();
            }
         } catch (Exception var8) {
            Logger.error("blood textures could not be read: " + var8);
         }

         signatures = loaded;
         return signatures;
      }
   }

   public static final class Mob {
      private final Entity entity;
      private final Vec3 startPos;
      private final boolean firstSpawn;
      private int tickStarted = -1;
      private boolean moved;
      private double travelled;
      private Vec3 predictedPos;

      Mob(Entity entity, Vec3 startPos, boolean firstSpawn, int tickStarted) {
         this.entity = entity;
         this.startPos = startPos;
         this.firstSpawn = firstSpawn;
      }

      public Entity entity() {
         return this.entity;
      }

      public Vec3 startPos() {
         return this.startPos;
      }

      public boolean moved() {
         return this.moved;
      }

      public int tickStarted() {
         return this.tickStarted;
      }

      public double travelled() {
         return this.travelled;
      }

      public Vec3 predictedPos() {
         return this.predictedPos;
      }

      public boolean firstSpawn() {
         return this.firstSpawn;
      }

      public int arrivalTick() {
         return this.tickStarted + 40;
      }

      private void moveTo(Vec3 position) {
         if (this.moved || position.distanceToSqr(this.startPos) != 0.0) {
            if (!this.moved) {
               this.moved = true;
               this.tickStarted = BloodRoom.clientTicks;
            }

            int elapsed = BloodRoom.clientTicks - this.tickStarted;
            this.travelled = position.distanceTo(this.startPos);
            this.predictedPos = BloodRoom.predict(this.startPos, position, elapsed, 40);
         }
      }
   }
}
