package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.modules.HudPlate;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.events.BlockUpdateEvent;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.Render3DEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.utils.EspList;
import com.notmeower.client.impl.utils.EspStyle;
import com.notmeower.client.render.threed.BlockMesh;
import com.notmeower.client.render.threed.BlockMesh$Out;
import com.notmeower.client.render.threed.BlockMesh$Same;
import com.notmeower.client.render.threed.RetainedPass;
import com.notmeower.client.render.threed.RetainedPass$Batch;
import com.notmeower.client.render.threed.RetainedPass$Builder;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$View;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.Load;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.Unload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BlockEspModule extends HudElementModule {
   public static BlockEspModule I;
   private static final int PER_CHUNK = 8192;
   private static final int TOTAL = 131072;
   private static final long SCAN_NANOS = 2000000L;
   private static final long BUILD_NANOS = 2000000L;
   private static final int TRACED = 64;
   private static final int TILE_SHIFT = 1;
   private final EspList blocks = new EspList(this, "Blocks", "");
   private final ActionSetting addLooked;
   private final ActionSetting clearList;
   private final ModeSetting render;
   private final NumberSetting lineWidth;
   private final NumberSetting fillOpacity;
   private final BooleanSetting connect;
   private final BooleanSetting throughWalls;
   private final NumberSetting modelDistance;
   private final BooleanSetting counter;
   private final EspStyle style;
   private final HudPlate plate;
   private Map<Block, Integer> wanted;
   private String[] entries;
   private String wantedSource;
   private final Long2ObjectOpenHashMap<Long2IntOpenHashMap> found;
   private int total;
   private final Long2ObjectOpenHashMap<Long2IntOpenHashMap> seen;
   private int[] counts;
   private String[] rowNames;
   private String[] rowValues;
   private int[] rowColours;
   private int[] shownCounts;
   private double modelSq;
   private final Long2ObjectOpenHashMap<RetainedPass$Batch> tiles;
   private final LongOpenHashSet dirty;
   private final ArrayDeque<RetainedPass$Batch> spareOnTop;
   private final ArrayDeque<RetainedPass$Batch> spareInWorld;
   private boolean tilesOnTop;
   private boolean tilesShown;
   private int builtLook;
   private int[][] offsets;
   private int offsetsRadius;
   private int ticks;
   private final long[] nearPos;
   private final int[] nearEntry;
   private final String[] nearName;
   private int nearCount;
   private final Map<Block, String> names;
   private final BlockEspModule.Neighbours same;
   private final BlockEspModule.Writer writer;

   public BlockEspModule() {
      super("Block ESP", "ESP for blocks you want", Category.RENDER, -1, 6, 160);
      this.register(this.blocks.setting());
      this.addLooked = this.register(
         new ActionSetting("Add block in crosshair", "Add", this::addLooked)
            .armedWhen(() -> looked() != null)
            .describe("Adds whatever you are looking at to the list of blocks to box.")
      );
      this.clearList = this.register(
         new ActionSetting("Clear list", "Clear", this.blocks::clear).armedWhen(() -> !this.blocks.ids().isEmpty()).describe("Empties that list.")
      );
      this.render = this.register(
         new ModeSetting("Render", "Both", "Outline", "Fill", "Both").describe("Whether each block gets an outline, a see-through fill, or both.")
      );
      this.lineWidth = this.register(new NumberSetting("Line width", 2.0, 0.5, 5.0, 0.5, "px").describe("How thick the outlines are."));
      this.fillOpacity = this.register(new NumberSetting("Fill opacity", 20.0, 5.0, 80.0, 1.0, "%").describe("How solid the fill is."));
      this.connect = this.register(
         new BooleanSetting("Connect", true).describe("Draws touching blocks of the same kind as one shape, so a wall of chests is one box instead of a grid.")
      );
      this.throughWalls = this.register(
         new BooleanSetting("Through walls", true).describe("Shows the blocks through the world. Off, only the parts you could see anyway are drawn.")
      );
      this.modelDistance = this.register(
         new NumberSetting("Model distance", 16.0, 8.0, 64.0, 4.0, "m")
            .describe(
               "Past this distance chests and other listed blocks are drawn only as their box, which saves a lot of frames in big storage rooms. 64 draws them as far as the game normally does."
            )
      );
      this.counter = this.register(
         new BooleanSetting("Counter", true).describe("Shows a box on screen with how many of each listed block you have found so far.")
      );
      this.style = new EspStyle("3D", 25.0, 1.5, 14.0, false).withoutModel().withoutBox();

      for (Setting<?> row : this.style.settings()) {
         this.register(row);
      }

      this.plate = new HudPlate(this);
      this.wanted = Map.of();
      this.entries = new String[0];
      this.wantedSource = null;
      this.found = new Long2ObjectOpenHashMap();
      this.seen = new Long2ObjectOpenHashMap();
      this.counts = new int[0];
      this.rowNames = new String[0];
      this.rowValues = new String[0];
      this.rowColours = new int[0];
      this.shownCounts = new int[0];
      this.modelSq = -1.0;
      this.tiles = new Long2ObjectOpenHashMap();
      this.dirty = new LongOpenHashSet();
      this.spareOnTop = new ArrayDeque();
      this.spareInWorld = new ArrayDeque();
      this.tilesOnTop = true;
      this.tilesShown = true;
      this.offsets = new int[0][];
      this.offsetsRadius = -1;
      this.nearPos = new long[64];
      this.nearEntry = new int[64];
      this.nearName = new String[64];
      this.names = new HashMap();
      this.same = new BlockEspModule.Neighbours();
      this.writer = new BlockEspModule.Writer();
      I = this;
      this.blocks.attach();
      this.lineWidth.visibleWhen(() -> !this.render.is("Fill"));
      this.fillOpacity.visibleWhen(() -> !this.render.is("Outline"));
      this.scale.revealedBy(this.counter);
      this.hideInMenus.revealedBy(this.counter);

      for (Setting<?> row : this.getSettings()) {
         if (this.plate.owns(row)) {
            row.revealedBy(this.counter);
         }
      }

      ClientChunkEvents.CHUNK_LOAD.register((Load)(level, chunk) -> {
         if (this.isEnabled()) {
            this.forget(chunk.getPos().x(), chunk.getPos().z());
         }
      });
      ClientChunkEvents.CHUNK_UNLOAD.register((Unload)(level, chunk) -> {
         if (this.isEnabled()) {
            this.forget(chunk.getPos().x(), chunk.getPos().z());
         }
      });
   }

   public EspList blocks() {
      return this.blocks;
   }

   public static String looked() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && minecraft.hitResult instanceof BlockHitResult hit) {
         BlockState state = minecraft.level.getBlockState(hit.getBlockPos());
         if (state.isAir()) {
            return null;
         } else {
            Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            return id == null ? null : id.getPath();
         }
      } else {
         return null;
      }
   }

   private void addLooked() {
      this.blocks.add(looked());
   }

   @Override
   protected void onEnable() {
      this.reset();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   @EventHandler
   private void onWorld(WorldEvent event) {
      this.reset();
   }

   private void reset() {
      this.found.clear();
      this.total = 0;
      this.seen.clear();
      Arrays.fill(this.counts, 0);
      this.dirty.clear();
      this.nearCount = 0;
      this.releaseTiles();
   }

   private void releaseTiles() {
      ArrayDeque<RetainedPass$Batch> spare = this.tilesOnTop ? this.spareOnTop : this.spareInWorld;
      ObjectIterator var2 = this.tiles.values().iterator();

      while (var2.hasNext()) {
         RetainedPass$Batch batch = (RetainedPass$Batch)var2.next();
         batch.release();
         spare.add(batch);
      }

      this.tiles.clear();
   }

   private void forget(int chunkX, int chunkZ) {
      Long2IntOpenHashMap hits = (Long2IntOpenHashMap)this.found.remove(ChunkPos.pack(chunkX, chunkZ));
      if (hits != null) {
         this.total = this.total - hits.size();
         if (!hits.isEmpty()) {
            this.dirtyAround(chunkX, chunkZ);
         }
      }
   }

   private void dirtyAround(int chunkX, int chunkZ) {
      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            this.dirty.add(ChunkPos.pack(chunkX + dx >> 1, chunkZ + dz >> 1));
         }
      }
   }

   @EventHandler
   private void onBlockUpdate(BlockUpdateEvent event) {
      BlockPos pos = event.pos();
      int chunkX = pos.getX() >> 4;
      int chunkZ = pos.getZ() >> 4;
      long chunkKey = ChunkPos.pack(chunkX, chunkZ);
      Long2IntOpenHashMap hits = (Long2IntOpenHashMap)this.found.get(chunkKey);
      if (hits != null) {
         long key = pos.asLong();
         int was = hits.get(key);
         Integer entry = (Integer)this.wanted.get(event.newState().getBlock());
         int now = entry == null ? -1 : entry;
         if (was != now) {
            if (was >= 0) {
               hits.remove(key);
               this.total--;
               this.counts[was]--;
            }

            if (now >= 0 && hits.size() < 8192 && this.total < 131072) {
               hits.put(key, now);
               this.total++;
               this.counts[now]++;
               if (this.seen.get(chunkKey) != hits) {
                  this.seen.put(chunkKey, hits);
               }
            }

            this.dirtyAround(chunkX, chunkZ);
         }
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer self = minecraft.player;
      if (level != null && self != null) {
         String source = this.blocks.setting().get();
         if (!source.equals(this.wantedSource)) {
            this.wantedSource = source;
            this.resolve();
            this.reset();
         }

         if (!this.wanted.isEmpty()) {
            if (this.throughWalls.get() != this.tilesOnTop) {
               this.releaseTiles();
               this.tilesOnTop = this.throughWalls.get();
               this.dirtyAll();
            }

            int look = this.look();
            if (look != this.builtLook) {
               this.builtLook = look;
               this.dirtyAll();
            }

            double models = this.modelDistance.get();
            this.modelSq = models >= 64.0 ? -1.0 : models * models;
            int radius = minecraft.options.getEffectiveRenderDistance() + 1;
            if (radius != this.offsetsRadius) {
               this.offsets = nearFirst(radius);
               this.offsetsRadius = radius;
            }

            int centreX = self.getBlockX() >> 4;
            int centreZ = self.getBlockZ() >> 4;
            this.sweep(level, centreX, centreZ);
            if (++this.ticks % 20 == 0) {
               this.dropFar(centreX, centreZ, radius + 2);
            }

            if (this.ticks % 4 == 0 && (this.style.tracersOn() || this.style.labelsOn())) {
               this.pickNearest(level, self.position());
            }
         }
      }
   }

   private void sweep(ClientLevel level, int centreX, int centreZ) {
      long start = System.nanoTime();

      for (int[] offset : this.offsets) {
         int chunkX = centreX + offset[0];
         int chunkZ = centreZ + offset[1];
         long key = ChunkPos.pack(chunkX, chunkZ);
         if (!this.found.containsKey(key)) {
            if (this.total >= 131072) {
               return;
            }

            LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            if (chunk != null) {
               Long2IntOpenHashMap hits = this.scan(chunk);
               this.found.put(key, hits);
               this.total = this.total + hits.size();
               this.remember(key, hits);
               if (!hits.isEmpty()) {
                  this.dirtyAround(chunkX, chunkZ);
               }

               if (System.nanoTime() - start > 2000000L) {
                  return;
               }
            }
         }
      }
   }

   private void remember(long key, Long2IntOpenHashMap hits) {
      Long2IntOpenHashMap before = hits.isEmpty() ? (Long2IntOpenHashMap)this.seen.remove(key) : (Long2IntOpenHashMap)this.seen.put(key, hits);
      if (before != null) {
         this.count(before, -1);
      }

      this.count(hits, 1);
   }

   private void count(Long2IntOpenHashMap hits, int sign) {
      IntIterator it = hits.values().iterator();

      while (it.hasNext()) {
         int entry = it.nextInt();
         if (entry < this.counts.length) {
            this.counts[entry] = this.counts[entry] + sign;
         }
      }
   }

   public static boolean hidesModel(BlockEntity entity, Vec3 camera) {
      BlockEspModule module = I;
      if (module != null && !(module.modelSq < 0.0) && camera != null && module.isEnabled()) {
         BlockPos pos = entity.getBlockPos();
         double dx = pos.getX() + 0.5 - camera.x;
         double dy = pos.getY() + 0.5 - camera.y;
         double dz = pos.getZ() + 0.5 - camera.z;
         return dx * dx + dy * dy + dz * dz > module.modelSq && module.wanted.containsKey(entity.getBlockState().getBlock());
      } else {
         return false;
      }
   }

   private void dropFar(int centreX, int centreZ, int keep) {
      ObjectIterator<Entry<Long2IntOpenHashMap>> it = this.found.long2ObjectEntrySet().fastIterator();

      while (it.hasNext()) {
         Entry<Long2IntOpenHashMap> entry = (Entry<Long2IntOpenHashMap>)it.next();
         int chunkX = ChunkPos.getX(entry.getLongKey());
         int chunkZ = ChunkPos.getZ(entry.getLongKey());
         if (Math.abs(chunkX - centreX) > keep || Math.abs(chunkZ - centreZ) > keep) {
            this.total = this.total - ((Long2IntOpenHashMap)entry.getValue()).size();
            if (!((Long2IntOpenHashMap)entry.getValue()).isEmpty()) {
               this.dirtyAround(chunkX, chunkZ);
            }

            it.remove();
         }
      }
   }

   private void dirtyAll() {
      LongIterator var1 = this.found.keySet().iterator();

      while (var1.hasNext()) {
         long key = (Long)var1.next();
         this.dirty.add(ChunkPos.pack(ChunkPos.getX(key) >> 1, ChunkPos.getZ(key) >> 1));
      }

      var1 = this.tiles.keySet().iterator();

      while (var1.hasNext()) {
         long key = (Long)var1.next();
         this.dirty.add(key);
      }
   }

   private static int[][] nearFirst(int radius) {
      List<int[]> out = new ArrayList();

      for (int dx = -radius; dx <= radius; dx++) {
         for (int dz = -radius; dz <= radius; dz++) {
            out.add(new int[]{dx, dz});
         }
      }

      out.sort(Comparator.comparingInt(offset -> offset[0] * offset[0] + offset[1] * offset[1]));
      return (int[][])out.toArray(new int[0][]);
   }

   private Long2IntOpenHashMap scan(LevelChunk chunk) {
      Long2IntOpenHashMap out = new Long2IntOpenHashMap();
      out.defaultReturnValue(-1);
      LevelChunkSection[] sections = chunk.getSections();
      int baseX = chunk.getPos().getMinBlockX();
      int baseZ = chunk.getPos().getMinBlockZ();

      for (int index = 0; index < sections.length; index++) {
         LevelChunkSection section = sections[index];
         if (!section.hasOnlyAir() && section.maybeHas(this::wantedState)) {
            int baseY = chunk.getMinY() + index * 16;

            for (int y = 0; y < 16; y++) {
               for (int z = 0; z < 16; z++) {
                  for (int x = 0; x < 16; x++) {
                     Integer entry = (Integer)this.wanted.get(section.getBlockState(x, y, z).getBlock());
                     if (entry != null) {
                        out.put(BlockPos.asLong(baseX + x, baseY + y, baseZ + z), entry);
                        if (out.size() >= 8192) {
                           return out;
                        }
                     }
                  }
               }
            }
         }
      }

      return out;
   }

   private boolean wantedState(BlockState state) {
      return this.wanted.containsKey(state.getBlock());
   }

   private void resolve() {
      this.entries = (String[])this.blocks.ids().toArray(new String[0]);
      Map<Block, Integer> out = new HashMap();

      for (Block block : BuiltInRegistries.BLOCK) {
         Identifier key = BuiltInRegistries.BLOCK.getKey(block);
         if (key != null) {
            String path = key.getPath();
            int best = -1;

            for (int i = 0; i < this.entries.length; i++) {
               String entry = this.entries[i];
               boolean match = path.equals(entry) || path.endsWith("_" + entry);
               if (match && (best < 0 || entry.length() > this.entries[best].length())) {
                  best = i;
               }
            }

            if (best >= 0 && !block.defaultBlockState().isAir()) {
               out.put(block, best);
            }
         }
      }

      this.wanted = out;
      this.counts = new int[this.entries.length];
      this.rowNames = new String[this.entries.length];
      this.rowValues = new String[this.entries.length];
      this.rowColours = new int[this.entries.length];
      this.shownCounts = new int[this.entries.length];
      Arrays.fill(this.shownCounts, -1);

      for (int ix = 0; ix < this.entries.length; ix++) {
         this.rowNames[ix] = readable(this.entries[ix]);
      }
   }

   private static String readable(String id) {
      StringBuilder out = new StringBuilder(id.length());
      boolean upper = true;

      for (int i = 0; i < id.length(); i++) {
         char c = id.charAt(i);
         if (c == '_') {
            out.append(' ');
            upper = true;
         } else {
            out.append(upper ? Character.toUpperCase(c) : c);
            upper = false;
         }
      }

      return out.toString();
   }

   @Override
   protected void drawLocal(float[] outSize) {
      int rows = this.entries.length;
      if (this.counter.get() && rows != 0 && this.rowNames.length == rows) {
         for (int i = 0; i < rows; i++) {
            int n = Math.max(0, this.counts[i]);
            if (n != this.shownCounts[i]) {
               this.shownCounts[i] = n;
               this.rowValues[i] = String.format(Locale.ROOT, "%,d", n);
            }

            this.rowColours[i] = this.blocks.colourOf(this.entries[i]) | 0xFF000000;
         }

         this.plate.rows(rows, this.rowNames, this.rowValues, this.rowColours, Theme.MUTED, outSize);
      } else {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      }
   }

   @EventHandler
   private void onPostProcessing(PostProcessingEvent event) {
      this.plate.onPostProcessing(event);
   }

   private int look() {
      int hash = this.render.get().hashCode();
      hash = hash * 31 + Double.hashCode(this.lineWidth.get());
      hash = hash * 31 + Double.hashCode(this.fillOpacity.get());
      hash = hash * 31 + (this.connect.get() ? 1 : 0);

      for (String entry : this.entries) {
         hash = hash * 31 + this.blocks.colourOf(entry);
      }

      return hash;
   }

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      boolean visible = level != null && !this.wanted.isEmpty() && Screens.worldOverlaysVisible() && !minecraft.options.hideGui && RetainedPass.ready();
      if (visible != this.tilesShown) {
         this.tilesShown = visible;
         ObjectIterator start = this.tiles.values().iterator();

         while (start.hasNext()) {
            RetainedPass$Batch batch = (RetainedPass$Batch)start.next();
            batch.show(visible);
         }
      }

      if (visible && !this.dirty.isEmpty()) {
         long start = System.nanoTime();
         LongIterator it = this.dirty.iterator();

         while (it.hasNext()) {
            long tile = it.nextLong();
            it.remove();
            this.build(level, tile);
            if (System.nanoTime() - start > 2000000L) {
               return;
            }
         }
      }
   }

   private void build(ClientLevel level, long tile) {
      int tileX = ChunkPos.getX(tile);
      int tileZ = ChunkPos.getZ(tile);
      int size = 2;
      boolean any = false;

      for (int dx = 0; dx < size && !any; dx++) {
         for (int dz = 0; dz < size && !any; dz++) {
            Long2IntOpenHashMap hits = (Long2IntOpenHashMap)this.found.get(ChunkPos.pack((tileX << 1) + dx, (tileZ << 1) + dz));
            any = hits != null && !hits.isEmpty();
         }
      }

      RetainedPass$Batch batch = (RetainedPass$Batch)this.tiles.get(tile);
      if (!any) {
         if (batch != null) {
            this.tiles.remove(tile);
            batch.release();
            (this.tilesOnTop ? this.spareOnTop : this.spareInWorld).add(batch);
         }
      } else {
         if (batch == null) {
            batch = (RetainedPass$Batch)(this.tilesOnTop ? this.spareOnTop : this.spareInWorld).poll();
            if (batch == null) {
               batch = RetainedPass.batch("block esp", this.tilesOnTop);
            }

            this.tiles.put(tile, batch);
         }

         RetainedPass$Builder builder = batch.begin(tileX * 16 * size, 0.0, tileZ * 16 * size);
         this.writer.start(builder);

         for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
               Long2IntOpenHashMap hits = (Long2IntOpenHashMap)this.found.get(ChunkPos.pack((tileX << 1) + dx, (tileZ << 1) + dz));
               if (hits != null && !hits.isEmpty()) {
                  ObjectIterator<it.unimi.dsi.fastutil.longs.Long2IntMap.Entry> entries = hits.long2IntEntrySet().fastIterator();

                  while (entries.hasNext()) {
                     it.unimi.dsi.fastutil.longs.Long2IntMap.Entry hit = (it.unimi.dsi.fastutil.longs.Long2IntMap.Entry)entries.next();
                     this.mesh(level, hit.getLongKey(), hit.getIntValue());
                  }
               }
            }
         }

         builder.commit();
         batch.show(this.tilesShown);
      }
   }

   private void mesh(ClientLevel level, long key, int entry) {
      int x = BlockPos.getX(key);
      int y = BlockPos.getY(key);
      int z = BlockPos.getZ(key);
      this.writer.colour(this.blocks.colourOf(this.entries[entry]));
      this.same.entry = entry;
      boolean edges = !this.render.is("Fill");
      boolean faces = !this.render.is("Outline");
      if (this.connect.get() && !BlockMesh.isolated(x, y, z, this.same)) {
         BlockMesh.block(x, y, z, this.same, faces, edges, this.writer);
      } else {
         BlockPos pos = BlockPos.of(key);
         VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
         AABB box = shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
         this.writer.cuboid(box, faces, edges);
      }
   }

   private void pickNearest(ClientLevel level, Vec3 at) {
      double[] dist = new double[64];
      int count = 0;
      int worst = 0;
      ObjectIterator i = this.found.values().iterator();

      label55:
      while (i.hasNext()) {
         Long2IntOpenHashMap hits = (Long2IntOpenHashMap)i.next();
         ObjectIterator<it.unimi.dsi.fastutil.longs.Long2IntMap.Entry> it = hits.long2IntEntrySet().fastIterator();

         while (true) {
            it.unimi.dsi.fastutil.longs.Long2IntMap.Entry hit;
            long key;
            double squared;
            int slot;
            while (true) {
               if (!it.hasNext()) {
                  continue label55;
               }

               hit = (it.unimi.dsi.fastutil.longs.Long2IntMap.Entry)it.next();
               key = hit.getLongKey();
               double dx = BlockPos.getX(key) + 0.5 - at.x;
               double dy = BlockPos.getY(key) + 0.5 - at.y;
               double dz = BlockPos.getZ(key) + 0.5 - at.z;
               squared = dx * dx + dy * dy + dz * dz;
               if (count < 64) {
                  slot = count++;
                  break;
               }

               if (squared < dist[worst]) {
                  slot = worst;
                  break;
               }
            }

            dist[slot] = squared;
            this.nearPos[slot] = key;
            this.nearEntry[slot] = hit.getIntValue();
            if (count == 64) {
               worst = 0;

               for (int ix = 1; ix < 64; ix++) {
                  if (dist[ix] > dist[worst]) {
                     worst = ix;
                  }
               }
            }
         }
      }

      for (int ixx = 0; ixx < count; ixx++) {
         Block block = level.getBlockState(BlockPos.of(this.nearPos[ixx])).getBlock();
         this.nearName[ixx] = (String)this.names.computeIfAbsent(block, b -> b.getName().getString());
      }

      this.nearCount = count;
   }

   @EventHandler
   private void onOverlay(WorldOverlayEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      if (self != null
         && this.nearCount != 0
         && (this.style.tracersOn() || this.style.labelsOn())
         && Screens.worldOverlaysVisible()
         && !minecraft.options.hideGui) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            Vec3 eye = self.getEyePosition(minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true));
            this.style.ring(view);

            for (int i = 0; i < this.nearCount; i++) {
               long key = this.nearPos[i];
               int entry = this.nearEntry[i];
               if (entry < this.entries.length) {
                  int argb = this.blocks.colourOf(this.entries[entry]) | 0xFF000000;
                  Vec3 centre = new Vec3(BlockPos.getX(key) + 0.5, BlockPos.getY(key) + 0.5, BlockPos.getZ(key) + 0.5);
                  double dist = eye.distanceTo(centre);
                  this.style.tracer(view, centre, argb, 0.0);
                  if (this.style.labelsOn() && dist <= this.style.labelRange()) {
                     this.style.label(this.style.bounds(view, new AABB(BlockPos.of(key))), this.nearName[i], argb, dist);
                  }
               }
            }
         }
      }
   }

   private final class Neighbours implements BlockMesh$Same {
      int entry;
      private long chunkKey;
      private Long2IntOpenHashMap chunk;

      private Neighbours() {
         Objects.requireNonNull(BlockEspModule.this);
         super();
         this.chunkKey = Long.MIN_VALUE;
      }

      @Override
      public boolean at(int x, int y, int z) {
         long key = ChunkPos.pack(x >> 4, z >> 4);
         if (key != this.chunkKey) {
            this.chunkKey = key;
            this.chunk = (Long2IntOpenHashMap)BlockEspModule.this.found.get(key);
         }

         return this.chunk != null && this.chunk.get(BlockPos.asLong(x, y, z)) == this.entry;
      }

      void forgetChunk() {
         this.chunkKey = Long.MIN_VALUE;
         this.chunk = null;
      }
   }

   private final class Writer implements BlockMesh$Out {
      private RetainedPass$Builder builder;
      private int stroke;
      private int fill;
      private float width;

      private Writer() {
         Objects.requireNonNull(BlockEspModule.this);
         super();
      }

      void start(RetainedPass$Builder builder) {
         this.builder = builder;
         this.width = (float)BlockEspModule.this.lineWidth.get();
         BlockEspModule.this.same.forgetChunk();
      }

      void colour(int argb) {
         this.stroke = argb | 0xFF000000;
         int alpha = (int)Math.round(BlockEspModule.this.fillOpacity.get() / 100.0 * 255.0);
         this.fill = alpha << 24 | argb & 16777215;
      }

      void cuboid(AABB box, boolean faces, boolean edges) {
         this.builder.cuboid(box, edges ? this.stroke : 0, this.width, faces ? this.fill : 0);
      }

      @Override
      public void face(double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz, double dx, double dy, double dz) {
         this.builder.quad(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, this.fill);
      }

      @Override
      public void edge(double fx, double fy, double fz, double tx, double ty, double tz) {
         this.builder.line(fx, fy, fz, tx, ty, tz, this.stroke, this.stroke, this.width, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
      }
   }
}
