package com.notmeower.client.impl.dungeon.practice;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.practice.LeverGates.1;
import com.notmeower.client.impl.dungeon.practice.PracticeSession.Placed;
import com.notmeower.client.impl.dungeon.rooms.Room;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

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
public final class LeverGates {
   static final int REACH = 20;
   public static final int SAME_WOOD_REACH = 48;
   private static final int MIN_BLOCKS = 2;
   private static final int MAX_BLOCKS = 60;
   private static final Pattern WOOD_NAME = Pattern.compile(
      "^(?:stripped_)?(oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|pale_oak|bamboo|crimson|warped)_(planks|log|wood|stem|hyphae|fence|fence_gate|trapdoor|door|slab|stairs)$"
   );
   private static Map<Block, String> wood;
   private final PracticeSession session;
   private final Map<Long, List<BlockPos>> gates = new HashMap();
   private final Set<Long> opened = new HashSet();

   LeverGates(PracticeSession session) {
      this.session = session;
   }

   void build() {
      this.gates.clear();

      for (Placed placed : this.session.rooms) {
         Room room = placed.room();
         if (room != null && !PuzzleSims.puzzle(placed)) {
            int minY = placed.file().min().getY();
            int maxY = minY + placed.file().sizeY() - 1;
            Map<BlockPos, List<BlockPos>> found = guess(this.session.level, room, minY, maxY);
            int guessed = 0;

            for (Map$Entry<BlockPos, List<BlockPos>> entry : found.entrySet()) {
               if (!entry.getValue().isEmpty()) {
                  guessed++;
               }
            }

            int marked = applyMarks(found, room, Superboom.marked(room.data().name(), "gate"));
            found.forEach((lever, blocks) -> this.gates.put(lever.asLong(), blocks));
            Logger.info("practice lever gates, room=" + room.data().name() + ", levers=" + found.size() + ", guessed=" + guessed + ", marked=" + marked);
         }
      }
   }

   void pulled(BlockPos lever) {
      List<BlockPos> gate = (List<BlockPos>)this.gates.get(lever.asLong());
      if (gate != null && !gate.isEmpty() && this.opened.add(lever.asLong())) {
         for (BlockPos pos : gate) {
            this.session.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
         }
      }
   }

   void reset() {
      this.opened.clear();
   }

   void reset(Placed placed) {
      BlockPos min = placed.file().min();
      this.opened
         .removeIf(
            key -> {
               BlockPos lever = BlockPos.of(key);
               return lever.getX() >= min.getX()
                  && lever.getX() < min.getX() + placed.file().sizeX()
                  && lever.getY() >= min.getY()
                  && lever.getY() < min.getY() + placed.file().sizeY()
                  && lever.getZ() >= min.getZ()
                  && lever.getZ() < min.getZ() + placed.file().sizeZ();
            }
         );
   }

   public static Map<BlockPos, List<BlockPos>> guess(BlockGetter world, Room room, int minY, int maxY) {
      Map<BlockPos, BlockState> levers = new LinkedHashMap();
      Set<Long> wood = new HashSet();
      MutableBlockPos pos = new MutableBlockPos();

      for (BlockPos cell : room.cells()) {
         for (int x = cell.getX() - 16; x <= cell.getX() + 16; x++) {
            for (int z = cell.getZ() - 16; z <= cell.getZ() + 16; z++) {
               for (int y = minY; y <= maxY; y++) {
                  pos.set(x, y, z);
                  BlockState state = world.getBlockState(pos);
                  if (state.getBlock() instanceof LeverBlock) {
                     levers.putIfAbsent(pos.immutable(), state);
                  } else if (woodOf(state) != null) {
                     wood.add(pos.asLong());
                  }
               }
            }
         }
      }

      for (Map$Entry<BlockPos, BlockState> lever : levers.entrySet()) {
         wood.remove(mountOf(lever.getKey(), lever.getValue()).asLong());
      }

      List<int[]> doorways = doorwaySlots(room);
      List<List<BlockPos>> walls = new ArrayList();
      Set<Long> visited = new HashSet();

      for (long start : wood) {
         if (!visited.contains(start)) {
            List<BlockPos> cluster = flood(BlockPos.of(start), wood, visited);
            if (cluster.size() >= 2 && cluster.size() <= 60 && !inDoorway(cluster, doorways) && wallInAnOpening(world, cluster)) {
               walls.add(cluster);
            }
         }
      }

      Map<BlockPos, List<BlockPos>> out = new LinkedHashMap();

      for (Map$Entry<BlockPos, BlockState> lever : levers.entrySet()) {
         String mountWood = woodOf(world.getBlockState(mountOf(lever.getKey(), lever.getValue())));
         out.put(lever.getKey(), pick(world, lever.getKey(), mountWood, walls));
      }

      return out;
   }

   private static List<BlockPos> pick(BlockGetter world, BlockPos lever, String mountWood, List<List<BlockPos>> walls) {
      List<BlockPos> nearest = List.of();
      double nearestDistance = 20.000000001;
      List<BlockPos> sameWood = List.of();
      double sameWoodDistance = 48.000000001;

      for (List<BlockPos> wall : walls) {
         double distance = Double.MAX_VALUE;

         for (BlockPos block : wall) {
            distance = Math.min(distance, Math.sqrt(block.distSqr(lever)));
         }

         if (distance < nearestDistance) {
            nearest = wall;
            nearestDistance = distance;
         }

         if (mountWood != null && distance < sameWoodDistance && madeOf(world, wall, mountWood)) {
            sameWood = wall;
            sameWoodDistance = distance;
         }
      }

      return sameWood.isEmpty() ? nearest : sameWood;
   }

   private static List<int[]> doorwaySlots(Room room) {
      List<int[]> slots = new ArrayList();
      Set<Long> cells = new HashSet();

      for (BlockPos cell : room.cells()) {
         cells.add(BlockPos.asLong(cell.getX(), 0, cell.getZ()));
      }

      for (BlockPos cell : room.cells()) {
         for (Direction side : Plane.HORIZONTAL) {
            int dx = side.getStepX();
            int dz = side.getStepZ();
            if (!cells.contains(BlockPos.asLong(cell.getX() + 32 * dx, 0, cell.getZ() + 32 * dz))) {
               int gapX = cell.getX() + 16 * dx;
               int gapZ = cell.getZ() + 16 * dz;
               int x0 = dx == 0 ? cell.getX() - 3 : Math.min(gapX, gapX - 3 * dx);
               int x1 = dx == 0 ? cell.getX() + 3 : Math.max(gapX, gapX - 3 * dx);
               int z0 = dz == 0 ? cell.getZ() - 3 : Math.min(gapZ, gapZ - 3 * dz);
               int z1 = dz == 0 ? cell.getZ() + 3 : Math.max(gapZ, gapZ - 3 * dz);
               slots.add(new int[]{x0, 66, z0, x1, 77, z1});
            }
         }
      }

      return slots;
   }

   private static boolean inDoorway(List<BlockPos> cluster, List<int[]> doorways) {
      for (BlockPos pos : cluster) {
         for (int[] box : doorways) {
            if (pos.getX() >= box[0] && pos.getX() <= box[3] && pos.getY() >= box[1] && pos.getY() <= box[4] && pos.getZ() >= box[2] && pos.getZ() <= box[5]) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean madeOf(BlockGetter world, List<BlockPos> cluster, String wood) {
      int same = 0;

      for (BlockPos pos : cluster) {
         if (wood.equals(woodOf(world.getBlockState(pos)))) {
            same++;
         }
      }

      return same * 2 > cluster.size();
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   static BlockPos mountOf(BlockPos lever, BlockState state) {
      AttachFace face = (AttachFace)state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE);

      return switch (1.$SwitchMap$net$minecraft$world$level$block$state$properties$AttachFace[face.ordinal()]) {
         case 1 -> lever.below();
         case 2 -> lever.above();
         case 3 -> lever.relative(((Direction)state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING)).getOpposite());
         default -> throw new MatchException(null, null);
      };
   }

   private static List<BlockPos> flood(BlockPos start, Set<Long> wood, Set<Long> visited) {
      List<BlockPos> cluster = new ArrayList();
      ArrayDeque<BlockPos> pending = new ArrayDeque();
      pending.add(start);
      visited.add(start.asLong());

      while (!pending.isEmpty()) {
         BlockPos at = (BlockPos)pending.poll();
         cluster.add(at);
         if (cluster.size() > 60) {
            break;
         }

         for (Direction direction : Direction.values()) {
            long next = at.relative(direction).asLong();
            if (wood.contains(next) && visited.add(next)) {
               pending.add(BlockPos.of(next));
            }
         }
      }

      return cluster;
   }

   private static boolean wallInAnOpening(BlockGetter world, List<BlockPos> cluster) {
      int minX = Integer.MAX_VALUE;
      int minY = Integer.MAX_VALUE;
      int minZ = Integer.MAX_VALUE;
      int maxX = Integer.MIN_VALUE;
      int maxY = Integer.MIN_VALUE;
      int maxZ = Integer.MIN_VALUE;

      for (BlockPos pos : cluster) {
         minX = Math.min(minX, pos.getX());
         minY = Math.min(minY, pos.getY());
         minZ = Math.min(minZ, pos.getZ());
         maxX = Math.max(maxX, pos.getX());
         maxY = Math.max(maxY, pos.getY());
         maxZ = Math.max(maxZ, pos.getZ());
      }

      int spanX = maxX - minX + 1;
      int spanZ = maxZ - minZ + 1;
      if (maxY - minY + 1 >= 2 && Math.min(spanX, spanZ) <= 2) {
         boolean thinX = spanX <= spanZ;
         Axis across = thinX ? Axis.X : Axis.Z;
         Map<Long, int[]> columns = new HashMap();

         for (BlockPos pos : cluster) {
            int u = thinX ? pos.getZ() : pos.getX();
            int a = thinX ? pos.getX() : pos.getZ();
            int[] extent = (int[])columns.computeIfAbsent((long)u << 32 ^ pos.getY() & 4294967295L, k -> new int[]{a, a});
            extent[0] = Math.min(extent[0], a);
            extent[1] = Math.max(extent[1], a);
         }

         int open = 0;

         for (Map$Entry<Long, int[]> column : columns.entrySet()) {
            int u = (int)(column.getKey() >> 32);
            int y = (int)column.getKey().longValue();
            int[] extent = column.getValue();
            BlockPos before = thinX ? new BlockPos(extent[0] - 1, y, u) : new BlockPos(u, y, extent[0] - 1);
            BlockPos after = thinX ? new BlockPos(extent[1] + 1, y, u) : new BlockPos(u, y, extent[1] + 1);
            if (passable(world.getBlockState(before)) && passable(world.getBlockState(after))) {
               if (++open >= 2) {
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static boolean passable(BlockState state) {
      return state.isAir() || !state.blocksMotion();
   }

   static String woodOf(BlockState state) {
      return (String)woodBlocks().get(state.getBlock());
   }

   private static synchronized Map<Block, String> woodBlocks() {
      if (wood != null) {
         return wood;
      } else {
         Map<Block, String> found = new IdentityHashMap();

         for (Block block : BuiltInRegistries.BLOCK) {
            Matcher matcher = WOOD_NAME.matcher(BuiltInRegistries.BLOCK.getKey(block).getPath());
            if (matcher.matches()) {
               found.put(block, matcher.group(1));
            }
         }

         wood = Collections.unmodifiableMap(found);
         return wood;
      }
   }

   private static int applyMarks(Map<BlockPos, List<BlockPos>> gates, Room room, List<List<BlockPos>> marked) {
      if (!marked.isEmpty() && !gates.isEmpty()) {
         Map<BlockPos, List<BlockPos>> replaced = new HashMap();

         for (List<BlockPos> group : marked) {
            List<BlockPos> world = group.stream().map(room::toWorld).toList();
            BlockPos nearest = null;
            double distance = Double.MAX_VALUE;

            for (BlockPos lever : gates.keySet()) {
               for (BlockPos block : world) {
                  double d = block.distSqr(lever);
                  if (d < distance) {
                     distance = d;
                     nearest = lever;
                  }
               }
            }

            if (nearest != null) {
               ((List)replaced.computeIfAbsent(nearest, k -> new ArrayList())).addAll(world);
            }
         }

         gates.putAll(replaced);
         return replaced.size();
      } else {
         return 0;
      }
   }
}
