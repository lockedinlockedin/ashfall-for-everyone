package com.notmeower.client.impl.modules.render.basefinder;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.render.basefinder.AgeSignals.Sign;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.1;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.Bearing;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.Caught;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.Kind;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.Lit;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.Lived;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.Mark;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.Stored;
import com.notmeower.client.impl.modules.render.basefinder.BaseFinderModule.Suspect;
import com.notmeower.client.mixin.InvokerClientPacketListener;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntMap.Entry;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.Load;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.Unload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BaseFinderModule extends Module {
   private static final long SCAN_NANOS = 1000000L;
   private static final int LIVED_KEPT = 1024;
   private static final int MARKS_KEPT = 256;
   private static final int SUSPECTS_DRAWN = 24;
   private static final double ROOM_SMOOTH = 0.85;
   private static final int ROOM_HEIGHT = 2;
   private static final int LATTICE_CELLS = 500;
   private static final double LATTICE_SHARE = 0.2;
   private static final int LATTICE_REPEATS = 3;
   private static final float LATTICE_SCORE = 8.0F;
   private static final int CELL_SHIFT = 3;
   private static final int SIM_MARGIN = 1;
   private static final int LOADED_MIN_CHANGES = 2;
   private static final double SELF_RADIUS = 5.5;
   private static final double WHO_RADIUS = 5.0;
   private static final int BEARINGS_KEPT = 16;
   private static final long BEARING_MS = 1800000L;
   private static final double MIN_CROSS_SIN = Math.sin(Math.toRadians(15.0));
   private static final int AREA_SHIFT = 2;
   private static final long CHAT_GAP_MS = 2000L;
   private static final long SUMMARY_GAP_MS = 30000L;
   private static final int SETTLE_TICKS = 40;
   private static final int[] SIDE_X = new int[]{1, -1, 0, 0};
   private static final int[] SIDE_Z = new int[]{0, 0, 1, -1};
   private static final int UNKNOWN = 16;
   private static final int NATURAL_MAX = 9;
   private static final String[] LIGHT_NAMES = new String[]{"soul torch", "nether portal", "candles", "furnace", "torch", "lantern"};
   private static final int LIGHT_NOTES = 8;
   private static final byte[][] CLIENT_COPY = new byte[0][];
   private static final byte[] DARK = new byte[2048];
   public static BaseFinderModule I;
   private final NumberSetting suspicion = this.register(
      new NumberSetting("Suspicion", 6.0, 1.0, 20.0, 1.0)
         .describe("How sure Base Finder must be before it highlights a chunk. Higher shows fewer chunks, each more likely to be a base.")
   );
   private final BooleanSetting lived = this.register(
      new BooleanSetting("Lived-in Chunks", true)
         .describe(
            "Marks chunks where plants have grown, or where leaves, saplings or turned deepslate were placed: places players have spent time, even if nothing is built there."
         )
   );
   private final NumberSetting minScore = this.register(
      new NumberSetting("Min Signs", 3.0, 1.0, 12.0, 1.0)
         .describe("How many signs a chunk needs before it is marked. Lower marks more chunks, and more of them turn out to be nothing.")
   );
   private final RgbSetting livedColour = this.register(new RgbSetting("Lived-in Colour", -11149190));
   private final BooleanSetting hiddenLight = this.register(
      new BooleanSetting("Hidden Light", true)
         .describe("Marks light coming from inside what looks like solid rock: a torch or lantern in a room the server is hiding from you.")
   );
   private final RgbSetting hiddenColour = this.register(new RgbSetting("Hidden Light Colour", -4956929));
   private final BooleanSetting storage = this.register(
      new BooleanSetting("Storage", true)
         .describe("Marks chunks full of chests, barrels, hoppers, crafters or shulker boxes as soon as the server sends them: storage rooms and farms.")
   );
   private final RgbSetting storageColour = this.register(new RgbSetting("Storage Colour", -11876097));
   private final BooleanSetting activity = this.register(
      new BooleanSetting("Activity", true)
         .describe(
            "Marks where someone is active right now, even out of sight: chests opening, blocks breaking, footsteps, and far-off chunks that are still changing."
         )
   );
   private final NumberSetting markerTime = this.register(
      new NumberSetting("Marker Time", 120.0, 10.0, 600.0, 10.0, "s").describe("How long an activity marker stays after it last changed.")
   );
   private final RgbSetting activityColour = this.register(new RgbSetting("Activity Colour", -22988));
   private final BooleanSetting announce = this.register(new BooleanSetting("Announce", true).describe("Says in chat when something new is found."));
   private final BooleanSetting tracers = this.register(new BooleanSetting("Tracers", false).describe("Draws a line from you to each marker."));
   private final LongLinkedOpenHashSet pending = new LongLinkedOpenHashSet();
   private final Map<Long, Lived> livedFinds = new LinkedHashMap(256, 0.75F, false);
   private final Map<Long, Caught> lightCaught = new ConcurrentHashMap();
   private final LongOpenHashSet lightUpdated = new LongOpenHashSet();
   private final Map<Long, Caught> lightUpdateCaught = new ConcurrentHashMap();
   private final Long2ObjectOpenHashMap<byte[][]> lightWaiting = new Long2ObjectOpenHashMap();
   private final LongLinkedOpenHashSet lightReady = new LongLinkedOpenHashSet();
   private final Long2IntOpenHashMap lightPartial = new Long2IntOpenHashMap();
   private final Long2IntOpenHashMap landed = new Long2IntOpenHashMap();
   private final Long2ObjectOpenHashMap<BitSet> lightSent = new Long2ObjectOpenHashMap();
   private final BitSet fakeCells = new BitSet();
   private final BitSet naturalCells = new BitSet();
   private final BitSet sourceCells = new BitSet();
   private final BitSet walked = new BitSet();
   private final IntArrayList walk = new IntArrayList();
   private final Map<Long, Lit> lightFinds = new LinkedHashMap(256, 0.75F, false);
   private int lightNotes;
   private final Map<Long, Stored> storageFinds = new LinkedHashMap(256, 0.75F, false);
   private final List<Suspect> suspects = new ArrayList();
   private final Set<Long> suspectAnnounced = new HashSet();
   private Suspect lookedAt;
   private int unannounced;
   private Suspect unannouncedNearest;
   private long lastSummary;
   private final Map<Long, Mark> marks = new HashMap();
   private final List<Bearing> bearings = new ArrayList();
   private final ConcurrentLinkedQueue<Packet<?>> inbox = new ConcurrentLinkedQueue();
   private int ticks;
   private long lastChat;
   private int loggedSim = -1;
   private int loggedView = -1;
   private int loggedAsked = -1;
   private boolean warnedRange;
   private static final int STRUCTURE_CONTAINERS = 5;
   private static final int STRUCTURE_HOPPERS = 2;
   private static final String[] STORAGE_NAMES = new String[]{"chest", "barrel", "hopper", "crafter", "shulker box", "ender chest"};
   private static final int BOUND_OPEN = 0;
   private static final int BOUND_WALL = 1;
   private static final int BOUND_UNKNOWN = 2;
   private static final int COLOUR_LIGHT = 0;
   private static final int COLOUR_LIVED = 1;
   private static final int COLOUR_ACTIVITY = 2;
   private static final int COLOUR_STORAGE = 3;
   private static final String[] LOADED_KINDS = new String[]{"plants growing", "mining", "building", "changing"};
   private static final String[] COMPASS = new String[]{"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};

   public BaseFinderModule() {
      super("Base Finder", "Marks where players live and where they are active", Category.RENDER, -1);
      I = this;
      this.minScore.visibleWhen(this.lived::get).revealedBy(this.lived);
      this.livedColour.visibleWhen(this.lived::get).revealedBy(this.lived);
      this.hiddenColour.visibleWhen(this.hiddenLight::get).revealedBy(this.hiddenLight);
      this.storageColour.visibleWhen(this.storage::get).revealedBy(this.storage);
      this.markerTime.visibleWhen(this.activity::get).revealedBy(this.activity);
      this.activityColour.visibleWhen(this.activity::get).revealedBy(this.activity);
      ClientChunkEvents.CHUNK_LOAD.register((Load)(level, chunk) -> {
         if (this.isEnabled()) {
            long key = ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z());
            this.pending.add(key);
            this.landed.put(key, this.ticks);
            Caught caught = (Caught)this.lightCaught.remove(key);
            this.lightPartial.remove(key);
            if (caught != null) {
               byte[][] layers = layers(level, caught);
               BitSet sent = new BitSet(layers.length);

               for (int i = 0; i < layers.length; i++) {
                  if (layers[i] != null) {
                     sent.set(i);
                  }
               }

               this.lightWaiting.put(key, layers);
               this.lightSent.put(key, sent);
            } else {
               this.lightWaiting.remove(key);
               this.lightSent.remove(key);
            }
         }
      });
      ClientChunkEvents.CHUNK_UNLOAD.register((Unload)(level, chunk) -> {
         if (this.isEnabled()) {
            long key = ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z());
            this.pending.remove(key);
            this.lightWaiting.remove(key);
            this.lightReady.remove(key);
            this.lightPartial.remove(key);
            this.landed.remove(key);
            this.lightSent.remove(key);
         }
      });
   }

   @Override
   protected void onEnable() {
      this.clear();
      this.queueLoaded();
   }

   @Override
   protected void onDisable() {
      this.clear();
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onWorld(WorldEvent event) {
      this.clear();
      if (event instanceof WorldEvent$Load) {
         this.queueLoaded();
      }
   }

   private void clear() {
      this.pending.clear();
      this.livedFinds.clear();
      this.suspects.clear();
      this.suspectAnnounced.clear();
      this.lookedAt = null;
      this.unannounced = 0;
      this.unannouncedNearest = null;
      this.lastSummary = 0L;
      this.lightCaught.clear();
      this.lightUpdateCaught.clear();
      synchronized (this.lightUpdated) {
         this.lightUpdated.clear();
      }

      this.lightWaiting.clear();
      this.lightReady.clear();
      this.lightPartial.clear();
      this.landed.clear();
      this.lightSent.clear();
      this.lightFinds.clear();
      this.lightNotes = 0;
      this.storageFinds.clear();
      this.marks.clear();
      this.bearings.clear();
      this.inbox.clear();
      this.loggedSim = -1;
      this.loggedView = -1;
      this.loggedAsked = -1;
      this.warnedRange = false;
   }

   private void queueLoaded() {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null) {
         int radius = minecraft.options.getEffectiveRenderDistance() + 1;
         int centreX = self.getBlockX() >> 4;
         int centreZ = self.getBlockZ() >> 4;

         for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
               if (level.getChunkSource().getChunk(centreX + dx, centreZ + dz, ChunkStatus.FULL, false) != null) {
                  this.pending.add(ChunkPos.pack(centreX + dx, centreZ + dz));
                  this.lightWaiting.put(ChunkPos.pack(centreX + dx, centreZ + dz), CLIENT_COPY);
               }
            }
         }
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null) {
         try {
            this.ticks++;
            this.noteDistances(minecraft);

            Packet<?> packet;
            while ((packet = (Packet<?>)this.inbox.poll()) != null) {
               if (this.activity.get()) {
                  this.read(level, self, packet);
               }
            }

            long deadline = System.nanoTime() + 1000000L;
            if (this.hiddenLight.get()) {
               this.drainLightUpdates(level);
            }

            if (this.hiddenLight.get() && this.ticks % 10 == 0) {
               this.sweepLight(level);
            }

            if (this.lived.get() || this.storage.get()) {
               this.scan(level, self, this.hiddenLight.get() && !this.lightReady.isEmpty() ? deadline - 500000L : deadline);
            }

            if (this.hiddenLight.get()) {
               this.readLights(level, self, deadline);
            }

            if (this.ticks % 20 == 0) {
               this.expire();
            }

            if (this.ticks % 10 == 0) {
               this.relabel();
               this.pickSuspects(self.position());
            }
         } catch (RuntimeException var8) {
            Logger.error("base finder: tick failed, error=" + var8);
         }
      } else {
         this.inbox.clear();
      }
   }

   private void noteDistances(Minecraft minecraft) {
      int sim = simulationDistance(minecraft);
      int view = minecraft.options.getEffectiveRenderDistance();
      int asked = (Integer)minecraft.options.renderDistance().get();
      if (sim != this.loggedSim || view != this.loggedView || asked != this.loggedAsked) {
         this.loggedSim = sim;
         this.loggedView = view;
         this.loggedAsked = asked;
         Logger.info(
            "base finder: view="
               + view
               + " asked="
               + asked
               + (asked > view ? " (server limit)" : "")
               + " sim="
               + sim
               + " far ring="
               + Math.max(0, view - sim - 1)
         );
         if (this.activity.get() && sim > 0 && view <= sim + 1 && !this.warnedRange) {
            this.warnedRange = true;
            this.say(
               asked > view
                  ? "This server only sends "
                     + view
                     + " chunks around you, so Base Finder can't see activity farther off. Hidden light and lived-in chunks still work."
                  : "Base Finder needs a render distance above " + (sim + 1) + " to see activity far away. Raise it if you can."
            );
         }
      }
   }

   private static int simulationDistance(Minecraft minecraft) {
      ClientPacketListener connection = minecraft.getConnection();
      return connection == null ? -1 : ((InvokerClientPacketListener)connection).ashfall$serverSimulationDistance();
   }

   private void scan(ClientLevel level, LocalPlayer self, long deadline) {
      int centreX = self.getBlockX() >> 4;
      int centreZ = self.getBlockZ() >> 4;

      while (!this.pending.isEmpty()) {
         long nearest = nearest(this.pending, centreX, centreZ);
         this.pending.remove(nearest);
         LevelChunk chunk = level.getChunkSource().getChunk(ChunkPos.getX(nearest), ChunkPos.getZ(nearest), ChunkStatus.FULL, false);
         if (chunk != null) {
            if (this.lived.get()) {
               this.readChunk(level, chunk, nearest);
            }

            if (this.storage.get()) {
               this.readStorage(chunk, nearest);
            }
         }

         if (System.nanoTime() > deadline) {
            return;
         }
      }
   }

   private static long nearest(LongLinkedOpenHashSet keys, int centreX, int centreZ) {
      long nearest = 0L;
      int best = Integer.MAX_VALUE;
      LongIterator it = keys.iterator();

      while (it.hasNext()) {
         long key = it.nextLong();
         int dx = ChunkPos.getX(key) - centreX;
         int dz = ChunkPos.getZ(key) - centreZ;
         int distance = dx * dx + dz * dz;
         if (distance < best) {
            best = distance;
            nearest = key;
         }
      }

      return nearest;
   }

   private void readChunk(ClientLevel level, LevelChunk chunk, long key) {
      int[] counts = new int[Sign.values().length];
      Long2IntOpenHashMap crystalsOn = null;
      long sumX = 0L;
      long sumY = 0L;
      long sumZ = 0L;
      int hits = 0;
      MutableBlockPos pos = new MutableBlockPos();
      LevelChunkSection[] sections = chunk.getSections();
      int baseX = chunk.getPos().getMinBlockX();
      int baseZ = chunk.getPos().getMinBlockZ();

      for (int index = 0; index < sections.length; index++) {
         LevelChunkSection section = sections[index];
         if (!section.hasOnlyAir() && section.maybeHas(AgeSignals::interesting)) {
            int baseY = chunk.getMinY() + index * 16;

            for (int y = 0; y < 16; y++) {
               for (int z = 0; z < 16; z++) {
                  for (int x = 0; x < 16; x++) {
                     BlockState state = section.getBlockState(x, y, z);
                     if (!state.isAir()) {
                        pos.set(baseX + x, baseY + y, baseZ + z);
                        Sign sign = AgeSignals.of(state);
                        if (sign == null && state.is(Blocks.VINE)) {
                           sign = grownVine(level, pos, state) ? Sign.VINES_GREW : null;
                        } else if (sign == null && AgeSignals.crystal(state)) {
                           if (crystalsOn == null) {
                              crystalsOn = new Long2IntOpenHashMap();
                           }

                           crystalsOn.addTo(AgeSignals.support(pos, state).asLong(), 1);
                        }

                        if (sign != null) {
                           counts[sign.ordinal()]++;
                           sumX += pos.getX();
                           sumY += pos.getY();
                           sumZ += pos.getZ();
                           hits++;
                        }
                     }
                  }
               }
            }
         }
      }

      if (crystalsOn != null) {
         ObjectIterator var26 = crystalsOn.long2IntEntrySet().iterator();

         while (var26.hasNext()) {
            Entry entry = (Entry)var26.next();
            if (entry.getIntValue() >= 2) {
               counts[Sign.AMETHYST_GREW.ordinal()]++;
               BlockPos budding = BlockPos.of(entry.getLongKey());
               sumX += budding.getX();
               sumY += budding.getY();
               sumZ += budding.getZ();
               hits++;
            }
         }
      }

      int score = 0;

      for (Sign signx : Sign.values()) {
         score += counts[signx.ordinal()] * signx.weight();
      }

      if (!(score < this.minScore.get()) && hits != 0) {
         BlockPos at = new BlockPos((int)(sumX / hits), (int)(sumY / hits), (int)(sumZ / hits));
         String text = describe(counts);
         Lived find = new Lived(key, at, score, counts, text);
         boolean fresh = !this.livedFinds.containsKey(key);
         this.livedFinds.remove(key);
         this.livedFinds.put(key, find);
         if (this.livedFinds.size() > 1024) {
            Iterator<Long> oldest = this.livedFinds.keySet().iterator();
            oldest.next();
            oldest.remove();
         }

         if (fresh) {
            Logger.info("base finder: lived chunk=" + ChunkPos.getX(key) + "," + ChunkPos.getZ(key) + " score=" + score + " signs=" + find.text());
         }
      } else {
         this.livedFinds.remove(key);
      }
   }

   private static boolean grownVine(ClientLevel level, MutableBlockPos pos, BlockState state) {
      if (!AgeSignals.hangingVine(level, pos, state)) {
         return false;
      } else {
         BlockPos above = pos.above();
         if (AgeSignals.hangingVine(level, above, level.getBlockState(above))) {
            return false;
         } else {
            MutableBlockPos walk = pos.mutable();
            int run = 0;

            while (run <= 5) {
               BlockState here = level.getBlockState(walk);
               if (!AgeSignals.hangingVine(level, walk, here)) {
                  break;
               }

               run++;
               walk.move(0, -1, 0);
            }

            return run > 5;
         }
      }
   }

   private static String describe(int[] counts) {
      List<Sign> present = new ArrayList();

      for (Sign sign : Sign.values()) {
         if (counts[sign.ordinal()] > 0) {
            present.add(sign);
         }
      }

      present.sort((a, b) -> Integer.compare(counts[b.ordinal()] * b.weight(), counts[a.ordinal()] * a.weight()));
      StringBuilder out = new StringBuilder();

      for (int i = 0; i < present.size() && i < 3; i++) {
         if (i > 0) {
            out.append(", ");
         }

         out.append(((Sign)present.get(i)).label()).append(' ').append(counts[((Sign)present.get(i)).ordinal()]);
      }

      return out.toString();
   }

   private static int storageKind(BlockState state) {
      Block block = state.getBlock();
      if (block instanceof ChestBlock) {
         return 0;
      } else if (block instanceof BarrelBlock) {
         return 1;
      } else if (block == Blocks.HOPPER) {
         return 2;
      } else if (block == Blocks.CRAFTER) {
         return 3;
      } else if (block instanceof ShulkerBoxBlock) {
         return 4;
      } else {
         return block instanceof EnderChestBlock ? 5 : -1;
      }
   }

   private void readStorage(LevelChunk chunk, long key) {
      int[] counts = new int[STORAGE_NAMES.length];
      int minY = Integer.MAX_VALUE;
      int maxY = Integer.MIN_VALUE;

      for (Map$Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
         int kind = storageKind(entry.getValue().getBlockState());
         if (kind >= 0) {
            counts[kind]++;
            minY = Math.min(minY, entry.getKey().getY());
            maxY = Math.max(maxY, entry.getKey().getY());
         }
      }

      Stored find = new Stored(key, counts, minY, maxY);
      if (storageScore(find) <= 0.0F) {
         this.storageFinds.remove(key);
      } else {
         boolean fresh = !this.storageFinds.containsKey(key);
         this.storageFinds.remove(key);
         this.storageFinds.put(key, find);
         if (this.storageFinds.size() > 1024) {
            Iterator<Long> oldest = this.storageFinds.keySet().iterator();
            oldest.next();
            oldest.remove();
         }

         if (fresh) {
            Logger.info(
               "base finder: storage chunk="
                  + ChunkPos.getX(key)
                  + ","
                  + ChunkPos.getZ(key)
                  + " y="
                  + minY
                  + ".."
                  + maxY
                  + " "
                  + storageText(counts)
                  + " score="
                  + storageScore(find)
            );
         }
      }
   }

   private static String storageText(int[] counts) {
      StringBuilder out = new StringBuilder();
      Integer[] order = new Integer[]{0, 1, 2, 3, 4, 5};
      Arrays.sort(order, (a, b) -> Integer.compare(counts[b], counts[a]));
      Integer[] var3 = order;
      int var4 = order.length;

      for (int var5 = 0; var5 < var4; var5++) {
         int kind = var3[var5];
         if (counts[kind] != 0) {
            String name = STORAGE_NAMES[kind];
            out.append(out.isEmpty() ? "" : ", ")
               .append(counts[kind])
               .append(' ')
               .append(counts[kind] == 1 ? name : (name.endsWith("x") ? name + "es" : name + "s"));
         }
      }

      return out.toString();
   }

   private static byte[][] layers(ClientLevel level, Caught caught) {
      byte[][] out = new byte[level.getSectionsCount() + 2][];
      BitSet mask = caught.mask();
      int next = 0;

      for (int i = mask.nextSetBit(0); i >= 0 && next < caught.layers().size(); i = mask.nextSetBit(i + 1)) {
         byte[] data = (byte[])caught.layers().get(next++);
         if (i < out.length && data.length == 2048) {
            out[i] = data;
         }
      }

      BitSet empty = caught.empty();

      for (int ix = empty.nextSetBit(0); ix >= 0 && ix < out.length; ix = empty.nextSetBit(ix + 1)) {
         if (out[ix] == null) {
            out[ix] = DARK;
         }
      }

      return out;
   }

   private static byte[][] clientLayers(ClientLevel level, int chunkX, int chunkZ) {
      LayerLightEventListener engine = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
      byte[][] out = new byte[level.getSectionsCount() + 2][];
      int lowest = level.getMinSectionY() - 1;

      for (int i = 0; i < out.length; i++) {
         DataLayer layer = engine.getDataLayerData(SectionPos.of(chunkX, lowest + i, chunkZ));
         if (layer != null && !layer.isEmpty()) {
            out[i] = layer.getData();
         }
      }

      return out;
   }

   private void drainLightUpdates(ClientLevel level) {
      long[] keys;
      synchronized (this.lightUpdated) {
         if (this.lightUpdated.isEmpty()) {
            return;
         }

         keys = this.lightUpdated.toLongArray();
         this.lightUpdated.clear();
      }

      for (long key : keys) {
         int x = ChunkPos.getX(key);
         int z = ChunkPos.getZ(key);
         if (level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null) {
            Caught caught = (Caught)this.lightUpdateCaught.remove(key);
            if (caught != null) {
               BitSet sentBefore = (BitSet)this.lightSent.get(key);
               BitSet fresh = (BitSet)caught.mask().clone();
               if (sentBefore != null) {
                  fresh.andNot(sentBefore);
               }

               if (!fresh.isEmpty()) {
                  byte[][] layers = layers(level, caught);
                  BitSet sent = sentBefore == null ? new BitSet(layers.length) : (BitSet)sentBefore.clone();

                  for (int i = 0; i < layers.length; i++) {
                     if (layers[i] != null) {
                        sent.set(i);
                     }
                  }

                  this.lightWaiting.put(key, layers);
                  this.lightSent.put(key, sent);
                  this.lightPartial.remove(key);
                  this.lightReady.remove(key);
                  this.landed.put(key, this.ticks);
                  this.pending.add(key);
               }
            }
         }
      }
   }

   private void sweepLight(ClientLevel level) {
      LongIterator it = this.lightWaiting.keySet().iterator();

      while (it.hasNext()) {
         long key = it.nextLong();
         if (!this.lightReady.contains(key) && this.readable(level, key) >= 0) {
            this.lightReady.add(key);
         }
      }
   }

   private int readable(ClientLevel level, long key) {
      if (this.landed.containsKey(key) && this.ticks - this.landed.get(key) < 40) {
         return -1;
      } else {
         int x = ChunkPos.getX(key);
         int z = ChunkPos.getZ(key);
         int missing = 0;

         for (int side = 0; side < 4; side++) {
            int sideX = x + SIDE_X[side];
            int sideZ = z + SIDE_Z[side];
            if (level.getChunkSource().getChunk(sideX, sideZ, ChunkStatus.FULL, false) == null) {
               missing |= 1 << side;
            } else if (!this.settled(sideX, sideZ)) {
               return -1;
            }
         }

         return this.lightPartial.containsKey(key) && (this.lightPartial.get(key) & ~missing) == 0 ? -1 : missing;
      }
   }

   private boolean settled(int chunkX, int chunkZ) {
      long key = ChunkPos.pack(chunkX, chunkZ);
      return this.lightWaiting.containsKey(key) || !this.landed.containsKey(key) || this.ticks - this.landed.get(key) >= 40;
   }

   private void readLights(ClientLevel level, LocalPlayer self, long deadline) {
      int centreX = self.getBlockX() >> 4;
      int centreZ = self.getBlockZ() >> 4;

      while (!this.lightReady.isEmpty()) {
         long key = nearest(this.lightReady, centreX, centreZ);
         this.lightReady.remove(key);
         int missing = this.lightWaiting.containsKey(key) ? this.readable(level, key) : -1;
         if (missing >= 0) {
            byte[][] layers = (byte[][])this.lightWaiting.remove(key);
            this.readLight(level, key, layers, missing);
            if (missing != 0) {
               this.lightWaiting.put(key, layers);
               this.lightPartial.put(key, missing);
            } else {
               this.lightPartial.remove(key);
            }
         }

         if (System.nanoTime() > deadline) {
            return;
         }
      }
   }

   private void readLight(ClientLevel level, long key, byte[][] layers, int missing) {
      int chunkX = ChunkPos.getX(key);
      int chunkZ = ChunkPos.getZ(key);
      LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
      if (chunk != null) {
         boolean fromPacket = layers != CLIENT_COPY;
         if (!fromPacket) {
            layers = clientLayers(level, chunkX, chunkZ);
         }

         LayerLightEventListener engine = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
         MutableBlockPos pos = new MutableBlockPos();
         int[] byLevel = new int[16];
         StringBuilder firstCells = new StringBuilder();
         int fakeLit = 0;
         int natural = 0;
         BlockPos best = null;
         int bestLevel = 0;
         BlockState bestIn = null;
         int minY = Integer.MAX_VALUE;
         int maxY = Integer.MIN_VALUE;
         this.fakeCells.clear();
         this.naturalCells.clear();
         this.sourceCells.clear();
         int sections = Math.min(level.getSectionsCount(), layers.length - 2);
         int[] fakeBySection = new int[sections + 1];

         for (int i = 1; i <= sections; i++) {
            byte[] data = layers[i];
            if (data != null && data != DARK) {
               LevelChunkSection section = chunk.getSection(i - 1);
               if (!section.hasOnlyAir()) {
                  int baseY = level.getMinSectionY() + i - 1 << 4;

                  for (int b = 0; b < data.length; b++) {
                     int pair = data[b];
                     if (pair != 0) {
                        for (int half = 0; half < 2; half++) {
                           int lit = pair >> (half << 2) & 15;
                           if (lit != 0) {
                              int index = b << 1 | half;
                              int x = index & 15;
                              int z = index >> 4 & 15;
                              int y = index >> 8;
                              BlockState state = section.getBlockState(x, y, z);
                              if (state.getLightDampening() >= 15 && state.getLightEmission() < lit && !lavaWasHere(state)) {
                                 fakeLit++;
                                 fakeBySection[i]++;
                                 int cell = i - 1 << 12 | index;
                                 this.fakeCells.set(cell);
                                 int around = this.brightestAround(engine, layers, missing, i, chunkX, chunkZ, x, y, z, baseY, pos);
                                 if (fakeLit <= 3) {
                                    firstCells.append(' ')
                                       .append((chunkX << 4) + x)
                                       .append(',')
                                       .append(baseY + y)
                                       .append(',')
                                       .append((chunkZ << 4) + z)
                                       .append('=')
                                       .append(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath())
                                       .append('/')
                                       .append(lit)
                                       .append('/')
                                       .append(around);
                                 }

                                 if (around <= lit) {
                                    if (lit > 9 && (lit != 15 || around != 15)) {
                                       this.sourceCells.set(cell);
                                       byLevel[lit]++;
                                       minY = Math.min(minY, baseY + y);
                                       maxY = Math.max(maxY, baseY + y);
                                       if (lit > bestLevel) {
                                          bestLevel = lit;
                                          best = new BlockPos((chunkX << 4) + x, baseY + y, (chunkZ << 4) + z);
                                          bestIn = state;
                                       }
                                    } else {
                                       natural++;
                                       this.naturalCells.set(cell);
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         int lattice = -1;
         double latticeShare = 0.0;

         for (int ix = 1; ix <= sections; ix++) {
            if (fakeBySection[ix] >= 500) {
               double share = this.latticeShare(layers, ix);
               if (share >= 0.2 && share > latticeShare) {
                  lattice = ix;
                  latticeShare = share;
               }
            }
         }

         int latticeLow = lattice < 0 ? 0 : level.getMinSectionY() + lattice - 1 << 4;
         if (best == null && lattice >= 0) {
            Lit find = new Lit(key, new BlockPos((chunkX << 4) + 8, latticeLow + 8, (chunkZ << 4) + 8), byLevel, latticeLow, latticeLow + 15, 0, true, "");
            boolean fresh = !this.lightFinds.containsKey(key);
            this.keepLight(key, find);
            if (fresh) {
               Logger.info(
                  "base finder: light chunk="
                     + chunkX
                     + ","
                     + chunkZ
                     + " repeating y="
                     + latticeLow
                     + ".."
                     + (latticeLow + 15)
                     + String.format(Locale.ROOT, " share=%.2f", latticeShare)
                     + " from="
                     + (fromPacket ? "packet" : "client")
                     + " fake lit cells="
                     + fakeLit
                     + " natural sources="
                     + natural
               );
            }
         } else if (best == null) {
            this.lightFinds.remove(key);
            if (fakeLit > 0 && this.lightNotes < 8) {
               this.lightNotes++;
               Logger.info(
                  "base finder: light inside solid blocks chunk="
                     + chunkX
                     + ","
                     + chunkZ
                     + " from="
                     + (fromPacket ? "packet" : "client")
                     + " missing sides="
                     + Integer.bitCount(missing)
                     + " cells="
                     + fakeLit
                     + " natural sources="
                     + natural
                     + " first (block/light/brightest beside):"
                     + firstCells
                     + ", not marked"
               );
            }
         } else {
            int caveTorches = 0;
            StringBuilder shapes = new StringBuilder();
            this.walked.clear();

            for (int cellx = this.sourceCells.nextSetBit(0); cellx >= 0; cellx = this.sourceCells.nextSetBit(cellx + 1)) {
               if (!this.walked.get(cellx)) {
                  caveTorches += this.space(layers, cellx, sections << 4, shapes);
               }
            }

            String text = lightText(byLevel);
            if (lattice >= 0) {
               minY = Math.min(minY, latticeLow);
               maxY = Math.max(maxY, latticeLow + 15);
            }

            Lit find = new Lit(key, best, byLevel, minY, maxY, caveTorches, lattice >= 0, text);
            boolean fresh = !this.lightFinds.containsKey(key);
            this.keepLight(key, find);
            if (fresh) {
               Logger.info(
                  "base finder: light chunk="
                     + chunkX
                     + ","
                     + chunkZ
                     + " at="
                     + best.toShortString()
                     + " sources="
                     + text
                     + " in="
                     + BuiltInRegistries.BLOCK.getKey(bestIn.getBlock()).getPath()
                     + " from="
                     + (fromPacket ? "packet" : "client")
                     + " missing sides="
                     + Integer.bitCount(missing)
                     + " fake lit cells="
                     + fakeLit
                     + " natural sources="
                     + natural
                     + " cave torches="
                     + caveTorches
                     + (lattice >= 0 ? String.format(Locale.ROOT, " repeating y=%d share=%.2f", latticeLow, latticeShare) : "")
                     + " spaces="
                     + shapes
               );
            }
         }
      }
   }

   private void keepLight(long key, Lit find) {
      this.lightFinds.remove(key);
      this.lightFinds.put(key, find);
      if (this.lightFinds.size() > 1024) {
         Iterator<Long> oldest = this.lightFinds.keySet().iterator();
         oldest.next();
         oldest.remove();
      }
   }

   private double latticeShare(byte[][] layers, int i) {
      int base = i - 1 << 12;
      byte[] data = layers[i];
      double best = 0.0;

      for (int lag = 2; lag <= 4; lag++) {
         for (int axis = 0; axis < 2; axis++) {
            int step = axis == 0 ? 1 : 16;
            int hits = 0;
            int counted = 0;

            label77:
            for (int cell = this.fakeCells.nextSetBit(base); cell >= 0 && cell < base + 4096; cell = this.fakeCells.nextSetBit(cell + 1)) {
               int local = cell - base;
               int along = axis == 0 ? local & 15 : local >> 4 & 15;
               if (along + lag * 3 <= 15) {
                  counted++;
                  int value = data[local >> 1] >> ((local & 1) << 2) & 15;

                  for (int repeat = 1; repeat <= 3; repeat++) {
                     int far = local + repeat * lag * step;
                     if (!this.fakeCells.get(base + far) || (data[far >> 1] >> ((far & 1) << 2) & 15) != value) {
                        continue label77;
                     }
                  }

                  for (int k = 1; k < lag; k++) {
                     int mid = local + k * step;
                     if (!this.fakeCells.get(base + mid) || (data[mid >> 1] >> ((mid & 1) << 2) & 15) != value) {
                        hits++;
                        break;
                     }
                  }
               }
            }

            if (counted > 0) {
               best = Math.max(best, (double)hits / counted);
            }
         }
      }

      return best;
   }

   private int space(byte[][] layers, int start, int height, StringBuilder shapes) {
      this.walk.clear();
      this.walk.add(start);
      this.walked.set(start);

      for (int head = 0; head < this.walk.size(); head++) {
         int cell = this.walk.getInt(head);
         int x = cell & 15;
         int z = cell >> 4 & 15;
         int y = cell >> 8;
         if (x < 15) {
            this.step(cell + 1);
         }

         if (x > 0) {
            this.step(cell - 1);
         }

         if (z < 15) {
            this.step(cell + 16);
         }

         if (z > 0) {
            this.step(cell - 16);
         }

         if (y < height - 1) {
            this.step(cell + 256);
         }

         if (y > 0) {
            this.step(cell - 256);
         }
      }

      int[] low = new int[]{15, height, 15};
      int[] high = new int[]{0, 0, 0};
      int[] heights = new int[height + 1];
      int natural = 0;
      int torches = 0;
      int surface = 0;
      int even = 0;

      for (int i = 0; i < this.walk.size(); i++) {
         int cellx = this.walk.getInt(i);
         int xx = cellx & 15;
         int zx = cellx >> 4 & 15;
         int yx = cellx >> 8;
         int under = this.bound(layers, cellx - 256, height);
         int over = this.bound(layers, cellx + 256, height);

         for (int side = 0; side < 2; side++) {
            int beside = side == 0 ? (xx < 15 ? cellx + 1 : -1) : (zx < 15 ? cellx + 16 : -1);
            if (beside >= 0 && this.fakeCells.get(beside)) {
               int theirUnder = this.bound(layers, beside - 256, height);
               int theirOver = this.bound(layers, beside + 256, height);
               if (under != 2 && theirUnder != 2 && (under == 1 || theirUnder == 1)) {
                  surface++;
                  even += under == theirUnder ? 1 : 0;
               }

               if (over != 2 && theirOver != 2 && (over == 1 || theirOver == 1)) {
                  surface++;
                  even += over == theirOver ? 1 : 0;
               }
            }
         }

         low[0] = Math.min(low[0], xx);
         low[1] = Math.min(low[1], yx);
         low[2] = Math.min(low[2], zx);
         high[0] = Math.max(high[0], xx);
         high[1] = Math.max(high[1], yx);
         high[2] = Math.max(high[2], zx);
         if (this.naturalCells.get(cellx)) {
            natural++;
         }

         if (this.sourceCells.get(cellx) && nibble(layers, (yx >> 4) + 1, xx, yx & 15, zx) == 14) {
            torches++;
         }

         if (yx == 0 || !this.fakeCells.get(cellx - 256)) {
            int run = 1;

            while (yx + run < height && this.fakeCells.get(cellx + (run << 8))) {
               run++;
            }

            heights[run]++;
         }
      }

      int common = 1;

      for (int run = 2; run <= height; run++) {
         if (heights[run] > heights[common]) {
            common = run;
         }
      }

      double smooth = surface == 0 ? 1.0 : (double)even / surface;
      boolean room = natural == 0 && smooth >= 0.85 && common >= 2;
      if (shapes.length() < 240) {
         shapes.append(shapes.isEmpty() ? "" : ", ")
            .append(room ? "room " : "cave ")
            .append(this.walk.size())
            .append(' ')
            .append(high[0] - low[0] + 1)
            .append('x')
            .append(high[1] - low[1] + 1)
            .append('x')
            .append(high[2] - low[2] + 1)
            .append(String.format(Locale.ROOT, " smooth %.2f high %d natural %d", smooth, common, natural));
      }

      return room ? 0 : torches;
   }

   private int bound(byte[][] layers, int cell, int height) {
      if (cell < 0 || cell >= height << 8) {
         return 1;
      } else if (this.fakeCells.get(cell)) {
         return 0;
      } else {
         int y = cell >> 8;
         int lit = nibble(layers, (y >> 4) + 1, cell & 15, y & 15, cell >> 4 & 15);
         return lit != 16 && lit <= 0 ? 1 : 2;
      }
   }

   private void step(int cell) {
      if (this.fakeCells.get(cell) && !this.walked.get(cell)) {
         this.walked.set(cell);
         this.walk.add(cell);
      }
   }

   private static boolean lavaWasHere(BlockState state) {
      return state.getBlock() instanceof FallingBlock || state.is(Blocks.OBSIDIAN) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.BASALT);
   }

   private int brightestAround(
      LayerLightEventListener engine, byte[][] layers, int missing, int section, int chunkX, int chunkZ, int x, int y, int z, int baseY, MutableBlockPos pos
   ) {
      int best = y == 15 ? nibble(layers, section + 1, x, 0, z) : nibble(layers, section, x, y + 1, z);
      best = Math.max(best, y == 0 ? nibble(layers, section - 1, x, 15, z) : nibble(layers, section, x, y - 1, z));
      best = Math.max(
         best,
         x < 15 ? nibble(layers, section, x + 1, y, z) : ((missing & 1) != 0 ? 16 : this.across(engine, chunkX + 1, chunkZ, section, 0, y, z, baseY, pos))
      );
      best = Math.max(
         best,
         x > 0 ? nibble(layers, section, x - 1, y, z) : ((missing & 2) != 0 ? 16 : this.across(engine, chunkX - 1, chunkZ, section, 15, y, z, baseY, pos))
      );
      best = Math.max(
         best,
         z < 15 ? nibble(layers, section, x, y, z + 1) : ((missing & 4) != 0 ? 16 : this.across(engine, chunkX, chunkZ + 1, section, x, y, 0, baseY, pos))
      );
      return Math.max(
         best,
         z > 0 ? nibble(layers, section, x, y, z - 1) : ((missing & 8) != 0 ? 16 : this.across(engine, chunkX, chunkZ - 1, section, x, y, 15, baseY, pos))
      );
   }

   private int across(LayerLightEventListener engine, int chunkX, int chunkZ, int section, int x, int y, int z, int baseY, MutableBlockPos pos) {
      long key = ChunkPos.pack(chunkX, chunkZ);
      byte[][] theirs = (byte[][])this.lightWaiting.get(key);
      if (theirs != null && theirs != CLIENT_COPY) {
         return nibble(theirs, section, x, y, z);
      } else {
         BitSet sent = (BitSet)this.lightSent.get(key);
         return (sent != null ? sent.get(section) : clientHasLight(engine, chunkX, baseY >> 4, chunkZ))
            ? engine.getLightValue(pos.set((chunkX << 4) + x, baseY + y, (chunkZ << 4) + z))
            : 16;
      }
   }

   private static boolean clientHasLight(LayerLightEventListener engine, int chunkX, int sectionY, int chunkZ) {
      DataLayer layer = engine.getDataLayerData(SectionPos.of(chunkX, sectionY, chunkZ));
      return layer != null && !layer.isEmpty();
   }

   private static int nibble(byte[][] layers, int section, int x, int y, int z) {
      if (section >= 0 && section < layers.length) {
         byte[] data = layers[section];
         if (data == null) {
            return 16;
         } else {
            int index = y << 8 | z << 4 | x;
            return data[index >> 1] >> ((index & 1) << 2) & 15;
         }
      } else {
         return 0;
      }
   }

   private static String lightText(int[] byLevel) {
      StringBuilder out = new StringBuilder();

      for (int lit = 15; lit > 9; lit--) {
         if (byLevel[lit] > 0) {
            if (!out.isEmpty()) {
               out.append(", ");
            }

            out.append(LIGHT_NAMES[lit - 10]).append(' ').append(byLevel[lit]);
         }
      }

      return out.toString();
   }

   private static float lightScore(Lit lit) {
      int[] n = lit.byLevel();
      int cave = lit.caveTorches();
      float torches = Math.min(n[14] - cave + 0.5F * Math.min(cave, 6), 6.0F);
      return torches
         + 3 * Math.min(n[13], 3)
         + 4 * ((n[11] + 5) / 6)
         + 2 * Math.min(n[15], 3)
         + 2 * Math.min(n[12], 3)
         + 2 * Math.min(n[10], 3)
         + (lit.lattice() ? 8.0F : 0.0F);
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static float livedScore(Lived lived) {
      int[] counts = lived.counts();
      float score = 0.0F;

      for (Sign sign : Sign.values()) {
         int weight = switch (1.$SwitchMap$com$notmeower$client$impl$modules$render$basefinder$AgeSignals$Sign[sign.ordinal()]) {
            case 1 -> 3;
            case 2 -> 2;
            case 3, 4, 5, 6 -> 1;
            case 7, 8, 9 -> 0;
            default -> throw new MatchException(null, null);
         };
         score += Math.min(counts[sign.ordinal()], 2) * weight;
      }

      return Math.min(score, 4.0F);
   }

   private static float storageScore(Stored stored) {
      int[] n = stored.counts();
      float containers = Math.max(0, n[0] + n[1] - 5);
      float hoppers = Math.max(0, n[2] - 2);
      float enderChests = Math.max(0, n[5] - 1);
      return Math.min(containers + hoppers + 3 * n[3] + 3 * n[4] + 2.0F * enderChests, 12.0F);
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static float activityScore(Mark mark) {
      return switch (mark.kind.ordinal()) {
         case 0, 2 -> 3.0F;
         case 1 -> 2.0F;
         case 3 -> 1.0F;
         case 4 -> mark.count >= 2 ? 2.0F : 0.0F;
         case 5 -> 0.0F;
         default -> throw new MatchException(null, null);
      };
   }

   private void pickSuspects(Vec3 eye) {
      Map<Long, List<Mark>> marksByChunk = new HashMap();
      if (this.activity.get()) {
         for (Mark mark : this.marks.values()) {
            if (mark.kind != Kind.FAR) {
               ((List)marksByChunk.computeIfAbsent(ChunkPos.pack(mark.at.getX() >> 4, mark.at.getZ() >> 4), k -> new ArrayList())).add(mark);
            }
         }
      }

      Set<Long> chunks = new HashSet(marksByChunk.keySet());
      if (this.hiddenLight.get()) {
         chunks.addAll(this.lightFinds.keySet());
      }

      if (this.lived.get()) {
         chunks.addAll(this.livedFinds.keySet());
      }

      if (this.storage.get()) {
         chunks.addAll(this.storageFinds.keySet());
      }

      float threshold = (float)this.suspicion.get();
      List<Suspect> found = new ArrayList();

      for (long chunk : chunks) {
         Lit lit = this.hiddenLight.get() ? (Lit)this.lightFinds.get(chunk) : null;
         Lived home = this.lived.get() ? (Lived)this.livedFinds.get(chunk) : null;
         Stored stored = this.storage.get() ? (Stored)this.storageFinds.get(chunk) : null;
         List<Mark> here = (List<Mark>)marksByChunk.getOrDefault(chunk, List.of());
         float light = lit != null ? lightScore(lit) : 0.0F;
         float signs = home != null ? livedScore(home) : 0.0F;
         float kept = stored != null ? storageScore(stored) : 0.0F;
         float now = 0.0F;

         for (Mark markx : here) {
            now += activityScore(markx);
         }

         now = Math.min(now, 6.0F);
         float score = light + signs + kept + now;
         if (!(score < threshold)) {
            float strongest = Math.max(Math.max(light, signs), Math.max(kept, now));
            int colour = kept == strongest ? 3 : (light == strongest ? 0 : (now == strongest ? 2 : 1));
            AABB box = chunkBox(chunk, colour == 3 ? stored : null, lit, home, here);
            found.add(new Suspect(chunk, box, score, colour, reasons(box, score, eye, lit, stored, home, here)));
         }
      }

      found.sort((a, b) -> Double.compare(a.box().getCenter().distanceToSqr(eye), b.box().getCenter().distanceToSqr(eye)));
      if (found.size() > 24) {
         found.subList(24, found.size()).clear();
      }

      int fresh = 0;
      Suspect nearestFresh = null;

      for (Suspect suspect : found) {
         long area = ChunkPos.pack(ChunkPos.getX(suspect.chunk()) >> 2, ChunkPos.getZ(suspect.chunk()) >> 2);
         if (this.suspectAnnounced.add(area)) {
            fresh++;
            if (nearestFresh == null) {
               nearestFresh = suspect;
            }
         }
      }

      this.unannounced += fresh;
      if (nearestFresh != null) {
         this.unannouncedNearest = nearestFresh;
      }

      long now = System.currentTimeMillis();
      if (this.unannounced > 0 && this.announce.get() && now - this.lastSummary >= 30000L && now - this.lastChat >= 2000L) {
         Vec3 centre = this.unannouncedNearest.box().getCenter();
         this.say(
            (this.unannounced == 1 ? "A suspicious chunk" : this.unannounced + " suspicious chunks")
               + " found, the nearest at "
               + (int)Math.floor(centre.x)
               + ", "
               + (int)Math.floor(this.unannouncedNearest.box().minY)
               + ", "
               + (int)Math.floor(centre.z)
               + ". Look at a highlight to see why."
         );
         this.lastSummary = now;
         this.unannounced = 0;
         this.unannouncedNearest = null;
      }

      this.suspects.clear();
      this.suspects.addAll(found);
   }

   private static AABB chunkBox(long chunk, Stored stored, Lit lit, Lived home, List<Mark> here) {
      double x = ChunkPos.getX(chunk) << 4;
      double z = ChunkPos.getZ(chunk) << 4;
      double bottom;
      double top;
      if (stored != null) {
         bottom = stored.minY();
         top = stored.maxY() + 1;
      } else if (lit != null) {
         bottom = lit.minY();
         top = lit.maxY() + 1;
      } else if (home != null) {
         bottom = home.at().getY() - 1;
         top = home.at().getY() + 2;
      } else {
         bottom = ((Mark)here.getFirst()).at.getY();
         top = bottom + 1.0;
      }

      return new AABB(x, bottom, z, x + 16.0, top, z + 16.0);
   }

   private static String sources(int[] byLevel) {
      StringBuilder out = new StringBuilder();

      for (int lit = 15; lit > 9; lit--) {
         int count = lit == 11 ? (byLevel[lit] + 5) / 6 : byLevel[lit];
         if (count != 0) {
            if (!out.isEmpty()) {
               out.append(", ");
            }

            String name = LIGHT_NAMES[lit - 10];
            out.append(count).append(' ').append(count != 1 && !name.endsWith("s") ? (name.endsWith("ch") ? name + "es" : name + "s") : name);
         }
      }

      return out.toString();
   }

   private static List<String> reasons(AABB box, float score, Vec3 eye, Lit lit, Stored stored, Lived home, List<Mark> here) {
      List<String> lines = new ArrayList();
      Vec3 centre = box.getCenter();
      String sure = score >= 12.0F ? "Strong sign of a base" : (score >= 8.0F ? "Likely a base" : "Possibly a base");
      lines.add(
         sure
            + " at "
            + (int)Math.floor(centre.x)
            + ", "
            + (int)Math.floor(centre.z)
            + ", "
            + Math.round(Math.sqrt(centre.distanceToSqr(eye)))
            + " blocks away"
      );
      if (lit != null) {
         String span = lit.minY() == lit.maxY() ? "y " + lit.minY() : "y " + lit.minY() + " to " + lit.maxY();
         int[] n = lit.byLevel();
         int cave = lit.caveTorches();
         String where = cave == 0
            ? ""
            : (
               cave == n[14] && n[15] + n[13] + n[12] + n[11] + n[10] == 0
                  ? " (a lit cave)"
                  : " (" + cave + (cave == 1 ? " torch" : " torches") + " in a lit cave)"
            );
         String what = sources(n);
         if (lit.lattice()) {
            what = what.isEmpty() ? "it repeats every few blocks, like walls of storage" : what + ", repeating every few blocks like walls of storage";
         }

         lines.add("Hidden light at " + span + ": " + what + where);
      }

      if (stored != null) {
         String span = stored.minY() == stored.maxY() ? "y " + stored.minY() : "y " + stored.minY() + " to " + stored.maxY();
         lines.add("Storage at " + span + ": " + storageText(stored.counts()));
      }

      if (home != null) {
         lines.add("Lived-in: " + home.text());
      }

      for (int i = 0; i < here.size() && i < 3; i++) {
         lines.add("Now: " + ((Mark)here.get(i)).label);
      }

      return lines;
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onPacket(PacketReceivedEvent event) {
      Packet<?> packet = event.getPacket();
      if (packet instanceof ClientboundLevelChunkWithLightPacket chunk) {
         if (this.hiddenLight.get()) {
            this.lightCaught
               .put(
                  ChunkPos.pack(chunk.getX(), chunk.getZ()),
                  new Caught(chunk.getLightData().getBlockYMask(), chunk.getLightData().getEmptyBlockYMask(), chunk.getLightData().getBlockUpdates())
               );
         }
      } else if (packet instanceof ClientboundLightUpdatePacket update) {
         if (this.hiddenLight.get()) {
            long key = ChunkPos.pack(update.getX(), update.getZ());
            this.lightUpdateCaught
               .put(key, new Caught(update.getLightData().getBlockYMask(), update.getLightData().getEmptyBlockYMask(), update.getLightData().getBlockUpdates()));
            synchronized (this.lightUpdated) {
               this.lightUpdated.add(key);
            }
         }
      } else if (this.activity.get()) {
         if (packet instanceof ClientboundLevelEventPacket
            || packet instanceof ClientboundBlockEventPacket
            || packet instanceof ClientboundBlockDestructionPacket
            || packet instanceof ClientboundSoundPacket) {
            this.inbox.add(packet);
         }
      }
   }

   private void read(ClientLevel level, LocalPlayer self, Packet<?> packet) {
      if (packet instanceof ClientboundLevelEventPacket event) {
         if (event.isGlobalEvent()) {
            this.bearing(self, event.getType(), event.getPos());
         } else if (event.getType() == 2001) {
            Block block = Block.stateById(event.getData()).getBlock();
            this.mark(level, self, Kind.MINING, event.getPos(), block.getName().getString().toLowerCase(Locale.ROOT) + " broken");
         }
      } else if (packet instanceof ClientboundBlockDestructionPacket crack) {
         if (crack.getId() == self.getId() || crack.getProgress() < 0 || crack.getProgress() > 9) {
            return;
         }

         Entity breaker = level.getEntity(crack.getId());
         String who = breaker != null ? breaker.getName().getString() : null;
         this.markBy(Kind.MINING, crack.getPos(), "mining", who);
      } else if (packet instanceof ClientboundBlockEventPacket eventx) {
         Block block = eventx.getBlock();
         boolean container = block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof ShulkerBoxBlock;
         if (container && eventx.getB0() == 1 && eventx.getB1() > 0 && !ownContainer(self, eventx.getPos())) {
            this.mark(level, self, Kind.CONTAINER, eventx.getPos(), block.getName().getString().toLowerCase(Locale.ROOT) + " opened");
         }
      } else if (packet instanceof ClientboundSoundPacket sound) {
         BlockPos at = BlockPos.containing(sound.getX(), sound.getY(), sound.getZ());
         if (self.position().distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) < 30.25) {
            return;
         }

         if (sound.getSource() == SoundSource.PLAYERS) {
            if (nearestPlayer(level, self, at) == null) {
               this.markBy(Kind.SOUND, at, "someone out of sight", null);
            }
         } else if (sound.getSource() == SoundSource.BLOCKS && placeSound(sound)) {
            this.mark(level, self, Kind.BUILDING, at, "block placed");
         }
      }
   }

   private static boolean placeSound(ClientboundSoundPacket sound) {
      return (Boolean)sound.getSound().unwrapKey().map(key -> key.identifier().getPath().endsWith(".place")).orElse(false);
   }

   private static boolean ownContainer(LocalPlayer self, BlockPos pos) {
      return self.containerMenu != self.inventoryMenu && pos.distToCenterSqr(self.position()) < 30.25;
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onBlock(BlockUpdateEvent event) {
      if (this.lived.get() && (AgeSignals.of(event.newState()) != null || AgeSignals.crystal(event.newState()))) {
         this.pending.add(ChunkPos.pack(event.pos().getX() >> 4, event.pos().getZ() >> 4));
      }

      if (this.storage.get() && (storageKind(event.newState()) >= 0 || storageKind(event.oldState()) >= 0)) {
         this.pending.add(ChunkPos.pack(event.pos().getX() >> 4, event.pos().getZ() >> 4));
      }

      if (this.activity.get()) {
         Minecraft minecraft = Minecraft.getInstance();
         ClientLevel level = minecraft.level;
         LocalPlayer self = minecraft.player;
         if (level != null && self != null) {
            try {
               BlockState old = event.oldState();
               BlockState now = event.newState();
               if (old == now) {
                  return;
               }

               BlockPos pos = event.pos();
               if (now.is(Blocks.BARREL)
                  && old.is(Blocks.BARREL)
                  && (Boolean)now.getValue(BarrelBlock.OPEN)
                  && !(Boolean)old.getValue(BarrelBlock.OPEN)
                  && !ownContainer(self, pos)) {
                  this.mark(level, self, Kind.CONTAINER, pos.immutable(), "barrel opened");
                  return;
               }

               int sim = simulationDistance(minecraft);
               if (sim <= 0) {
                  return;
               }

               int chunks = Math.max(Math.abs((pos.getX() >> 4) - (self.getBlockX() >> 4)), Math.abs((pos.getZ() >> 4) - (self.getBlockZ() >> 4)));
               if (chunks > sim + 1) {
                  this.loaded(level, self, pos.immutable(), old, now);
               }
            } catch (RuntimeException var10) {
               Logger.error("base finder: block update failed, error=" + var10);
            }
         }
      }
   }

   private void loaded(ClientLevel level, LocalPlayer self, BlockPos pos, BlockState old, BlockState now) {
      long now0 = System.currentTimeMillis();
      long chunk = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
      long key = chunk * 8L + Kind.LOADED.ordinal();
      Mark mark = (Mark)this.marks.get(key);
      boolean shown = mark != null && mark.count >= 2;
      if (mark == null) {
         mark = new Mark(Kind.LOADED, pos, "", now0);
         this.marks.put(key, mark);
      }

      mark.at = pos;
      mark.last = now0;
      mark.count++;
      mark.loadedKinds[changeKind(old, now)]++;
      mark.text = "loaded, " + LOADED_KINDS[dominant(mark.loadedKinds)] + " (" + mark.count + ")";
      if (!shown && mark.count >= 2) {
         int distance = (int)Math.sqrt(pos.distToCenterSqr(self.position()));
         Logger.info(
            "base finder: loaded chunk="
               + (pos.getX() >> 4)
               + ","
               + (pos.getZ() >> 4)
               + " at="
               + pos.toShortString()
               + " change="
               + old.getBlock().getName().getString()
               + "->"
               + now.getBlock().getName().getString()
               + " distance="
               + distance
         );
         this.say("Something is keeping " + pos.getX() + ", " + pos.getZ() + " loaded (" + distance + " blocks away)");
         this.trim();
      }
   }

   private static int changeKind(BlockState old, BlockState now) {
      if (now.getBlock() != old.getBlock() && !grows(now) && (!grows(old) || !now.isAir())) {
         if (now.isAir() && old.getFluidState().isEmpty()) {
            return 1;
         } else {
            return !old.isAir() && old.getFluidState().isEmpty() && !old.canBeReplaced() ? 3 : 2;
         }
      } else {
         return 0;
      }
   }

   private static boolean grows(BlockState state) {
      return state.is(Blocks.KELP)
         || state.is(Blocks.KELP_PLANT)
         || state.is(Blocks.VINE)
         || state.is(Blocks.CAVE_VINES)
         || state.is(Blocks.CAVE_VINES_PLANT)
         || state.is(Blocks.WEEPING_VINES)
         || state.is(Blocks.WEEPING_VINES_PLANT)
         || state.is(Blocks.TWISTING_VINES)
         || state.is(Blocks.TWISTING_VINES_PLANT)
         || state.is(Blocks.BAMBOO)
         || state.is(Blocks.SUGAR_CANE)
         || state.is(Blocks.CACTUS)
         || state.is(Blocks.SNOW)
         || state.is(Blocks.ICE)
         || state.is(Blocks.FIRE)
         || state.getBlock() instanceof LeavesBlock
         || state.getBlock() instanceof CropBlock
         || AgeSignals.crystal(state);
   }

   private static int dominant(int[] counts) {
      int best = 0;

      for (int i = 1; i < counts.length; i++) {
         if (counts[i] > counts[best]) {
            best = i;
         }
      }

      return best;
   }

   private void mark(ClientLevel level, LocalPlayer self, Kind kind, BlockPos at, String what) {
      AbstractClientPlayer near = nearestPlayer(level, self, at);
      this.markBy(kind, at, what, near != null ? near.getName().getString() : null);
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void markBy(Kind kind, BlockPos at, String what, String who) {
      long now = System.currentTimeMillis();
      long cell = BlockPos.asLong(at.getX() >> 3, at.getY() >> 3, at.getZ() >> 3);
      long key = cell * 8L + kind.ordinal();
      String text = who != null ? who + ": " + what : what;
      Mark mark = (Mark)this.marks.get(key);
      if (mark != null) {
         mark.at = at;
         mark.text = text;
         mark.last = now;
         mark.count++;
      } else {
         mark = new Mark(kind, at, text, now);
         mark.count = 1;
         this.marks.put(key, mark);
         this.trim();
         Logger.info(
            "base finder: activity kind="
               + kind.name().toLowerCase(Locale.ROOT)
               + " at="
               + at.toShortString()
               + " what="
               + what
               + (who != null ? " who=" + who : "")
         );
         String subject = who != null ? who : "Someone";
         switch (kind.ordinal()) {
            case 0:
               this.say(subject + " opened a container at " + at.toShortString());
               break;
            case 1:
               this.say(subject + " is breaking blocks at " + at.toShortString());
               break;
            case 2:
               this.say(subject + " is placing blocks at " + at.toShortString());
               break;
            case 3:
               this.say("Someone out of sight at " + at.toShortString());
         }
      }
   }

   private static AbstractClientPlayer nearestPlayer(ClientLevel level, LocalPlayer self, BlockPos at) {
      AbstractClientPlayer best = null;
      double bestSq = 25.0;

      for (AbstractClientPlayer player : level.players()) {
         if (player != self) {
            double sq = at.distToCenterSqr(player.position());
            if (sq < bestSq) {
               bestSq = sq;
               best = player;
            }
         }
      }

      return best;
   }

   private void bearing(LocalPlayer self, int type, BlockPos pos) {
      String what = switch (type) {
         case 1023 -> "A wither was spawned";
         case 1028 -> "The dragon was killed";
         case 1038 -> "An end portal was opened";
         default -> null;
      };
      if (what != null) {
         long now = System.currentTimeMillis();
         Vec3 from = self.position();
         double dx = pos.getX() + 0.5 - from.x;
         double dz = pos.getZ() + 0.5 - from.z;
         double length = Math.sqrt(dx * dx + dz * dz);
         if (!(length < 0.001)) {
            if (length < 31.0) {
               this.markBy(Kind.FAR, pos, what.toLowerCase(Locale.ROOT) + " here", null);
            } else {
               Bearing fresh = new Bearing(type, from.x, from.z, dx / length, dz / length, now);
               this.bearings.removeIf(oldx -> now - oldx.at() > 1800000L);
               Logger.info("base finder: bearing type=" + type + " from=" + (int)from.x + "," + (int)from.z + " towards=" + compass(fresh.dx(), fresh.dz()));
               BlockPos crossing = null;

               for (Bearing old : this.bearings) {
                  if (old.type() == type) {
                     crossing = cross(old, fresh, self.getBlockY());
                     if (crossing != null) {
                        break;
                     }
                  }
               }

               this.bearings.add(fresh);
               if (this.bearings.size() > 16) {
                  this.bearings.remove(0);
               }

               if (crossing != null) {
                  this.markBy(Kind.FAR, crossing, what.toLowerCase(Locale.ROOT) + " near here", null);
                  this.say(what + " near " + crossing.getX() + ", " + crossing.getZ() + " (from two bearings)");
               } else {
                  BlockPos ahead = BlockPos.containing(from.x + fresh.dx() * 64.0, from.y, from.z + fresh.dz() * 64.0);
                  this.markBy(Kind.FAR, ahead, what.toLowerCase(Locale.ROOT) + " this way", null);
                  this.say(what + " to the " + compass(fresh.dx(), fresh.dz()));
               }
            }
         }
      }
   }

   private static BlockPos cross(Bearing a, Bearing b, int y) {
      double wx = b.x() - a.x();
      double wz = b.z() - a.z();
      if (wx * wx + wz * wz < 1024.0) {
         return null;
      } else {
         double det = a.dx() * b.dz() - a.dz() * b.dx();
         if (Math.abs(det) < MIN_CROSS_SIN) {
            return null;
         } else {
            double t = (wx * b.dz() - wz * b.dx()) / det;
            double s = (wx * a.dz() - wz * a.dx()) / det;
            return !(t <= 0.0) && !(s <= 0.0) ? BlockPos.containing(a.x() + a.dx() * t, y, a.z() + a.dz() * t) : null;
         }
      }
   }

   private static String compass(double dx, double dz) {
      double degrees = Math.toDegrees(Math.atan2(dx, -dz));
      int index = (int)Math.round(degrees / 45.0);
      return COMPASS[Math.floorMod(index, 8)];
   }

   private void trim() {
      if (this.marks.size() > 256) {
         Long oldestKey = null;
         long oldest = Long.MAX_VALUE;

         for (Map$Entry<Long, Mark> entry : this.marks.entrySet()) {
            if (entry.getValue().last < oldest) {
               oldest = entry.getValue().last;
               oldestKey = entry.getKey();
            }
         }

         this.marks.remove(oldestKey);
      }
   }

   private void expire() {
      long cutoff = System.currentTimeMillis() - (long)(this.markerTime.get() * 1000.0);
      this.marks.values().removeIf(mark -> mark.last < cutoff);
   }

   private void relabel() {
      long now = System.currentTimeMillis();

      for (Mark mark : this.marks.values()) {
         mark.label = mark.text + ", " + (now - mark.last) / 1000L + "s ago";
      }
   }

   private void say(String message) {
      if (this.announce.get()) {
         long now = System.currentTimeMillis();
         if (now - this.lastChat >= 2000L) {
            this.lastChat = now;
            Chat.send(message);
         }
      }
   }

   @EventHandler
   @Exclude(
      types = {
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.CALL_GRAPH_FLATTENING
      }
   )
   private void onRender(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (Screens.worldOverlaysVisible() && !minecraft.options.hideGui && minecraft.player != null) {
         WorldRender$View view = WorldRender.camera();
         if (view == null) {
            this.lookedAt = null;
         } else {
            float[] cross = WorldRender.crosshair(view);
            Vec3 eye = minecraft.player.getEyePosition();
            Suspect looked = null;
            double lookedDistance = Double.MAX_VALUE;

            for (Suspect suspect : this.suspects) {
               int colour = this.colourOf(suspect);
               boolean held = suspect == this.lookedAt;
               float fill = Math.min(0.2F, 0.05F + 0.015F * suspect.score());
               WorldRender$Bounds bounds = WorldRender.box(view, suspect.box(), colour, held ? 2.5F : 1.5F, held ? fill + 0.05F : fill);
               if (this.tracers.get()) {
                  WorldRender.tracer(view, suspect.box().getCenter(), colour, 1.5F);
               }

               double distance = suspect.box().getCenter().distanceToSqr(eye);
               if (under(bounds, cross) && distance < lookedDistance) {
                  looked = suspect;
                  lookedDistance = distance;
               }
            }

            Mark lookedMark = null;
            if (this.activity.get()) {
               int colourx = this.activityColour.argb();

               for (Mark mark : this.marks.values()) {
                  if (mark.kind != Kind.LOADED || mark.count >= 2) {
                     WorldRender$Bounds boundsx = WorldRender.box(view, new AABB(mark.at), colourx, 1.5F, 0.15F);
                     if (this.tracers.get()) {
                        WorldRender.tracer(view, mark.at.getCenter(), colourx, 1.5F);
                     }

                     double distance = mark.at.distToCenterSqr(eye);
                     if (looked == null && under(boundsx, cross) && distance < lookedDistance) {
                        lookedMark = mark;
                        lookedDistance = distance;
                     }
                  }
               }
            }

            this.lookedAt = looked;
            if (looked != null) {
               lines(looked.lines(), this.colourOf(looked), cross);
            } else if (lookedMark != null) {
               lines(List.of(lookedMark.label), this.activityColour.argb(), cross);
            }
         }
      }
   }

   private int colourOf(Suspect suspect) {
      return switch (suspect.colour()) {
         case 0 -> this.hiddenColour.argb();
         default -> this.livedColour.argb();
         case 2 -> this.activityColour.argb();
         case 3 -> this.storageColour.argb();
      };
   }

   private static boolean under(WorldRender$Bounds bounds, float[] cross) {
      return bounds != null && cross[0] >= bounds.minX() && cross[0] <= bounds.maxX() && cross[1] >= bounds.minY() && cross[1] <= bounds.maxY();
   }

   private static void lines(List<String> lines, int colour, float[] cross) {
      float bottom = cross[1] - 16.0F - (lines.size() - 1) * 13.0F;

      for (int i = 0; i < lines.size(); i++) {
         float size = i == 0 ? 11.0F : 10.0F;
         WorldRender.label((String)lines.get(i), cross[0] + 1.0F, bottom + 1.0F, size, -1073741824);
         WorldRender.label((String)lines.get(i), cross[0], bottom, size, i == 0 ? -1 : colour);
         bottom += 13.0F;
      }
   }
}
