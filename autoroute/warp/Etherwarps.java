package com.notmeower.client.autoroute.warp;

import com.notmeower.client.autoroute.warp.Etherwarps.Loaded;
import com.notmeower.client.autoroute.warp.Etherwarps.Trace;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.BitSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DryVegetationBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MossyCarpetBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SeagrassBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.SmallDripleafBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.TallFlowerBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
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
public final class Etherwarps {
   public static final double CROUCHED_EYE = 1.27;
   public static final double SERVER_FEET_OFFSET = 0.05;
   public static final double STANDING_EYE = 1.62;
   public static final double RANGE = 61.0;
   public static final double CONDUIT_RANGE = 57.0;
   private static volatile double wandRange = 61.0;
   private static long wandRangeAt = Long.MIN_VALUE;
   private static final List<Class<?>> PASSABLE = List.of(
      ButtonBlock.class,
      LadderBlock.class,
      SaplingBlock.class,
      FlowerBlock.class,
      StemBlock.class,
      CropBlock.class,
      BaseRailBlock.class,
      SnowLayerBlock.class,
      BubbleColumnBlock.class,
      FireBlock.class,
      TripWireBlock.class,
      AirBlock.class,
      TorchBlock.class,
      FlowerPotBlock.class,
      TallFlowerBlock.class,
      TallGrassBlock.class,
      BushBlock.class,
      SeagrassBlock.class,
      TallSeagrassBlock.class,
      SugarCaneBlock.class,
      LiquidBlock.class,
      VineBlock.class,
      MushroomBlock.class,
      GrowingPlantBlock.class,
      PistonHeadBlock.class,
      WebBlock.class,
      DryVegetationBlock.class,
      SmallDripleafBlock.class,
      LeverBlock.class,
      NetherWartBlock.class,
      NetherPortalBlock.class,
      RedStoneWireBlock.class,
      ComparatorBlock.class,
      RedstoneTorchBlock.class,
      RepeaterBlock.class,
      SkullBlock.class,
      WallSkullBlock.class,
      ChestBlock.class
   );
   private static final List<Class<?>> NOT_STANDABLE = List.of(LadderBlock.class, VineBlock.class, SkullBlock.class, FlowerPotBlock.class);
   private static final List<Class<?>> RAISES_LANDING = List.of(FenceBlock.class, FenceGateBlock.class, WallBlock.class);
   private static final List<Class<?>> NO_LANDING = List.of(CarpetBlock.class, MossyCarpetBlock.class);
   private static BitSet passableIds;
   private static BitSet notStandableIds;
   private static BitSet raisesIds;
   private static BitSet noLandingIds;
   private static Etherwarps.Classification flattened;
   public static final int LANDING_SLACK = 1;
   private static final double[][] ACROSS = new double[][]{{0.5, 0.5}, {0.3, 0.5}, {0.7, 0.5}, {0.5, 0.3}, {0.5, 0.7}};
   private static final double SEARCH_TOP = 1.6;
   private static final int BISECTIONS = 30;
   private static final int STEADY_GRID = 5;
   private static final double STEADY_STEP = 0.002;

   private Etherwarps() {
   }

   public static double range() {
      Minecraft minecraft;
      try {
         minecraft = Minecraft.getInstance();
      } catch (IllegalStateException var3) {
         return wandRange;
      }

      if (minecraft != null && minecraft.level != null && minecraft.player != null && minecraft.isSameThread()) {
         long now = minecraft.level.getGameTime();
         if (now != wandRangeAt) {
            wandRangeAt = now;
            wandRange = EtherwarpHandler.wandRange(minecraft.player);
         }
      }

      return wandRange;
   }

   public static Vec3 look(float yaw, float pitch) {
      float y = -yaw * (float) (Math.PI / 180.0);
      float p = -pitch * (float) (Math.PI / 180.0);
      double cosPitch = Math.cos(p);
      return new Vec3(Math.sin(y) * cosPitch, Math.sin(p), Math.cos(y) * cosPitch);
   }

   public static Vec3 eyeAt(Vec3 feet) {
      return feet.add(0.0, 1.27, 0.0);
   }

   public static BlockPos hit(BlockGetter level, Vec3 eye, float yaw, float pitch) {
      if (level == null) {
         return null;
      } else {
         Loaded loaded = new Loaded(level);
         BlockPos start = BlockPos.containing(eye);
         if (!loaded.at(start)) {
            return null;
         } else if (!passable(level.getBlockState(start))) {
            return start;
         } else {
            BlockPos stop = march(eye, look(yaw, pitch), range(), pos -> !loaded.at(pos) || stops(level, pos));
            return stop != null && loaded.at(stop) ? stop : null;
         }
      }
   }

   private static void classify() {
      if (passableIds == null) {
         BitSet passable = new BitSet();
         BitSet notStandable = new BitSet();
         BitSet raises = new BitSet();
         BitSet noLanding = new BitSet();
         BuiltInRegistries.BLOCK.forEach(block -> {
            boolean isPassable = matches(PASSABLE, block);
            boolean isNotStandable = matches(NOT_STANDABLE, block);
            boolean isRaised = matches(RAISES_LANDING, block);
            boolean isNoLanding = matches(NO_LANDING, block);
            if (isPassable || isNotStandable || isRaised || isNoLanding) {
               Iterator i$ = block.getStateDefinition().getPossibleStates().iterator();

               while (i$.hasNext()) {
                  BlockState state = (BlockState)i$.next();
                  int id = Block.getId(state);
                  if (isPassable) {
                     passable.set(id);
                  }

                  if (isNotStandable) {
                     notStandable.set(id);
                  }

                  if (isRaised) {
                     raises.set(id);
                  }

                  if (isNoLanding) {
                     noLanding.set(id);
                  }
               }
            }
         });
         notStandableIds = notStandable;
         raisesIds = raises;
         noLandingIds = noLanding;
         passableIds = passable;
      }
   }

   public static Etherwarps.Classification classification() {
      if (flattened != null) {
         return flattened;
      } else {
         classify();
         int size = Block.BLOCK_STATE_REGISTRY.size();
         boolean[] passable = new boolean[size];
         boolean[] notStandable = new boolean[size];
         boolean[] raises = new boolean[size];
         boolean[] noLanding = new boolean[size];

         for (int id = 0; id < size; id++) {
            passable[id] = passableIds.get(id);
            notStandable[id] = notStandableIds.get(id);
            raises[id] = raisesIds.get(id);
            noLanding[id] = noLandingIds.get(id);
         }

         flattened = new Etherwarps.Classification(passable, notStandable, raises, noLanding);
         return flattened;
      }
   }

   private static boolean matches(List<Class<?>> types, Block block) {
      for (Class<?> type : types) {
         if (type.isInstance(block)) {
            return true;
         }
      }

      return false;
   }

   public static boolean passable(BlockState state) {
      classify();
      return passableIds.get(Block.getId(state));
   }

   public static boolean stops(BlockGetter level, BlockPos pos) {
      return !passable(level.getBlockState(pos));
   }

   public static BlockPos support(BlockGetter level, BlockPos hit) {
      if (level != null && hit != null) {
         classify();
         BlockPos stand = hit;
         int id = Block.getId(level.getBlockState(hit));
         if (noLandingIds.get(id)) {
            return null;
         } else {
            if (raisesIds.get(id)) {
               stand = hit.above();
            } else if (passableIds.get(id)) {
               return null;
            }

            return standable(level, stand.above()) && standable(level, stand.above(2)) ? stand : null;
         }
      } else {
         return null;
      }
   }

   private static boolean standable(BlockGetter level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      return passable(state) && !notStandableIds.get(Block.getId(state));
   }

   public static Trace trace(BlockGetter level, Vec3 eye, float yaw, float pitch) {
      if (level == null) {
         return null;
      } else {
         Loaded loaded = new Loaded(level);
         BlockPos start = BlockPos.containing(eye);
         if (!loaded.at(start)) {
            return new Trace(null, null);
         } else if (!passable(level.getBlockState(start))) {
            return new Trace(start, null);
         } else {
            BlockPos[] previous = new BlockPos[1];
            BlockPos hit = march(eye, look(yaw, pitch), range(), pos -> {
               if (!loaded.at(pos)) {
                  return true;
               } else if (!stops(level, pos)) {
                  previous[0] = pos.immutable();
                  return false;
               } else {
                  return true;
               }
            });
            return hit != null && !loaded.at(hit) ? new Trace(null, previous[0]) : new Trace(hit, previous[0]);
         }
      }
   }

   public static BlockPos march(Vec3 eye, Vec3 direction, double range, Predicate<BlockPos> solid) {
      Vec3 dir = direction.normalize();
      int x = (int)Math.floor(eye.x);
      int y = (int)Math.floor(eye.y);
      int z = (int)Math.floor(eye.z);
      int stepX = dir.x > 0.0 ? 1 : (dir.x < 0.0 ? -1 : 0);
      int stepY = dir.y > 0.0 ? 1 : (dir.y < 0.0 ? -1 : 0);
      int stepZ = dir.z > 0.0 ? 1 : (dir.z < 0.0 ? -1 : 0);
      double deltaX = stepX == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dir.x);
      double deltaY = stepY == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dir.y);
      double deltaZ = stepZ == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dir.z);
      double nextX = boundary(eye.x, x, stepX, deltaX);
      double nextY = boundary(eye.y, y, stepY, deltaY);
      double nextZ = boundary(eye.z, z, stepZ, deltaZ);
      double travelled = 0.0;
      MutableBlockPos at = new MutableBlockPos();

      while (travelled <= range) {
         if (nextX < nextY && nextX < nextZ) {
            x += stepX;
            travelled = nextX;
            nextX += deltaX;
         } else if (nextY < nextZ) {
            y += stepY;
            travelled = nextY;
            nextY += deltaY;
         } else {
            z += stepZ;
            travelled = nextZ;
            nextZ += deltaZ;
         }

         if (travelled > range) {
            return null;
         }

         at.set(x, y, z);
         if (solid.test(at)) {
            return at.immutable();
         }
      }

      return null;
   }

   private static double boundary(double from, int block, int step, double delta) {
      if (step == 0) {
         return Double.MAX_VALUE;
      } else {
         double into = from - block;
         return (step > 0 ? 1.0 - into : into) * delta;
      }
   }

   public static BlockPos landingFrom(Vec3 feet, float yaw, float pitch) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return null;
      } else {
         BlockPos stop = hit(minecraft.level, eyeAt(feet), yaw, pitch);
         BlockPos stand = support(minecraft.level, stop);
         return stand == null ? null : stand.above();
      }
   }

   public static Aim aimAtVisible(BlockGetter level, Vec3 feet, BlockPos target) {
      Aim steady = aimAtVisible(level, feet, target, true);
      return steady != null ? steady : aimAtVisible(level, feet, target, false);
   }

   public static Aim aimAtVisible(BlockGetter level, Vec3 feet, BlockPos target, boolean settleProof) {
      if (level != null && target != null && support(level, target) != null) {
         Vec3 eye = eyeAt(feet);
         Vec3[] eyes = settleProof ? new Vec3[]{eye, eye.add(0.0, 0.05, 0.0)} : new Vec3[]{eye};
         double reach = Math.sqrt(target.getCenter().distanceToSqr(eye));

         for (double[] across : ACROSS) {
            Aim found = bisect(level, eye, eyes, target, across[0], across[1], reach);
            if (found != null) {
               return found;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static boolean reaches(BlockGetter level, Vec3[] eyes, BlockPos target, Aim aim) {
      for (Vec3 eye : eyes) {
         if (!target.equals(hit(level, eye, aim.yaw(), aim.pitch()))) {
            return false;
         }
      }

      return true;
   }

   private static Aim bisect(BlockGetter level, Vec3 eye, Vec3[] eyes, BlockPos target, double x, double z, double reach) {
      double low = 0.0;
      double high = 1.6;
      Aim nearMiss = null;

      for (int step = 0; step < 30; step++) {
         double height = (low + high) / 2.0;
         Aim aim = aimAtPoint(eye, new Vec3(target.getX() + x, target.getY() + height, target.getZ() + z));
         BlockPos stops = hit(level, eye, aim.yaw(), aim.pitch());
         if (target.equals(stops)) {
            double lowerInvalid = low;
            double lowerValid = height;
            double upperValid = height;
            double upperInvalid = high;

            for (int edge = 0; edge < 30; edge++) {
               double candidate = (lowerInvalid + lowerValid) / 2.0;
               Aim candidateAim = aimAtPoint(eye, new Vec3(target.getX() + x, target.getY() + candidate, target.getZ() + z));
               if (target.equals(hit(level, eye, candidateAim.yaw(), candidateAim.pitch()))) {
                  lowerValid = candidate;
               } else {
                  lowerInvalid = candidate;
               }
            }

            for (int edgex = 0; edgex < 30; edgex++) {
               double candidate = (upperValid + upperInvalid) / 2.0;
               Aim candidateAim = aimAtPoint(eye, new Vec3(target.getX() + x, target.getY() + candidate, target.getZ() + z));
               if (target.equals(hit(level, eye, candidateAim.yaw(), candidateAim.pitch()))) {
                  upperValid = candidate;
               } else {
                  upperInvalid = candidate;
               }
            }

            if (eyes.length > 1) {
               if (!reaches(level, eyes, target, aimAtPoint(eye, new Vec3(target.getX() + x, target.getY() + lowerValid, target.getZ() + z)))) {
                  return null;
               }

               double bothValid = lowerValid;
               double bothInvalid = upperValid;

               for (int edgexx = 0; edgexx < 30; edgexx++) {
                  double candidate = (bothValid + bothInvalid) / 2.0;
                  if (reaches(level, eyes, target, aimAtPoint(eye, new Vec3(target.getX() + x, target.getY() + candidate, target.getZ() + z)))) {
                     bothValid = candidate;
                  } else {
                     bothInvalid = candidate;
                  }
               }

               upperValid = bothValid;
            }

            return aimAtPoint(eye, new Vec3(target.getX() + x, target.getY() + (lowerValid + upperValid) / 2.0, target.getZ() + z));
         }

         if (nearMiss == null && stops != null && stops.above().distManhattan(target.above()) <= 1) {
            nearMiss = aim;
         }

         boolean short_ = stops != null && Math.sqrt(stops.getCenter().distanceToSqr(eye)) < reach - 0.5;
         if (short_) {
            low = height;
         } else {
            high = height;
         }
      }

      return nearMiss;
   }

   public static boolean lands(BlockGetter level, Vec3 feet, BlockPos target, Aim aim) {
      if (level != null && target != null && aim != null) {
         BlockPos stand = support(level, hit(level, eyeAt(feet), aim.yaw(), aim.pitch()));
         BlockPos wanted = support(level, target);
         return stand != null && wanted != null && stand.above().distManhattan(wanted.above()) <= 1;
      } else {
         return false;
      }
   }

   public static boolean settleProof(BlockGetter level, Vec3 feet, Aim aim) {
      if (level != null && feet != null && aim != null) {
         BlockPos settled = landingFromEye(level, eyeAt(feet), aim);
         return settled != null && settled.equals(landingFromEye(level, eyeAt(feet).add(0.0, 0.05, 0.0), aim));
      } else {
         return false;
      }
   }

   public static BlockPos landingOf(BlockGetter level, Vec3 feet, Aim aim) {
      return level != null && feet != null && aim != null ? landingFromEye(level, eyeAt(feet), aim) : null;
   }

   private static BlockPos landingFromEye(BlockGetter level, Vec3 eye, Aim aim) {
      BlockPos stand = support(level, hit(level, eye, aim.yaw(), aim.pitch()));
      return stand == null ? null : stand.above();
   }

   public static Aim aimAtSteady(BlockGetter level, Vec3 feet, BlockPos target) {
      if (level != null && feet != null && target != null) {
         Vec3 eye = eyeAt(feet);
         Vec3[] eyes = new Vec3[]{eye, eye.add(0.0, 0.05, 0.0)};
         Aim quick = aimAtVisible(level, feet, target, true);
         return quick != null && reaches(level, eyes, target, quick) ? quick : scanForSteady(level, feet, target);
      } else {
         return null;
      }
   }

   private static Aim scanForSteady(BlockGetter level, Vec3 feet, BlockPos target) {
      if (level != null && target != null && support(level, target) != null) {
         Vec3 eye = eyeAt(feet);
         Vec3 lifted = eye.add(0.0, 0.05, 0.0);
         Aim best = null;
         double widest = -1.0;

         for (int i = 1; i <= 5; i++) {
            for (int j = 1; j <= 5; j++) {
               double x = i / 6.0;
               double z = j / 6.0;
               double from = Double.NaN;
               double last = Double.NaN;

               for (double h = 0.0; h <= 1.602; h += 0.002) {
                  Aim aim = aimAtPoint(eye, new Vec3(target.getX() + x, target.getY() + h, target.getZ() + z));
                  boolean both = h <= 1.6
                     && target.equals(hit(level, eye, aim.yaw(), aim.pitch()))
                     && target.equals(hit(level, lifted, aim.yaw(), aim.pitch()));
                  if (both) {
                     if (Double.isNaN(from)) {
                        from = h;
                     }

                     last = h;
                  } else if (!Double.isNaN(from)) {
                     if (last - from > widest) {
                        widest = last - from;
                        best = aimAtPoint(eye, new Vec3(target.getX() + x, target.getY() + (from + last) / 2.0, target.getZ() + z));
                     }

                     from = Double.NaN;
                  }
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   public static String explain(BlockGetter level, Vec3 feet, BlockPos target, Aim aim) {
      if (level != null && target != null) {
         Vec3 eye = eyeAt(feet);
         StringBuilder out = new StringBuilder();
         out.append("target ")
            .append(target.toShortString())
            .append(" (")
            .append(name(level, target))
            .append(") ")
            .append(String.format(Locale.ROOT, "%.1f", Math.sqrt(target.distToCenterSqr(eye))))
            .append(" blocks from the eye at ")
            .append(String.format(Locale.ROOT, "%.2f %.2f %.2f", eye.x, eye.y, eye.z));
         if (aim != null) {
            BlockPos stops = hit(level, eye, aim.yaw(), aim.pitch());
            out.append("; your eye is ")
               .append(String.format(Locale.ROOT, "%.2f", offTheLine(eye, target, aim)))
               .append(" blocks off the line that heading was recorded along");
            out.append("; the recorded heading ")
               .append(String.format(Locale.ROOT, "%.1f/%.1f", aim.yaw(), aim.pitch()))
               .append(" stops at ")
               .append(
                  stops == null
                     ? "nothing within range"
                     : stops.toShortString() + " (" + name(level, stops) + "), landing " + stops.above().distManhattan(target.above()) + " off"
               );
         }

         BlockPos blocker = firstOnTheWay(level, eye, target);
         if (blocker != null && !blocker.equals(target)) {
            out.append("; first thing in the way is ").append(blocker.toShortString()).append(" (").append(name(level, blocker)).append(")");
            Aim straight = aimAtPoint(eye, target.getCenter());
            BlockPos everything = march(eye, look(straight.yaw(), straight.pitch()), range(), pos -> !level.getBlockState(pos).isAir());
            out.append("; counting every non-air block it would stop at ")
               .append(everything == null ? "nothing" : everything.toShortString() + " (" + name(level, everything) + ")");
         }

         return out.toString();
      } else {
         return "no level or no target";
      }
   }

   public static double offTheLine(Vec3 eye, BlockPos target, Aim recorded) {
      if (target != null && recorded != null) {
         Vec3 along = look(recorded.yaw(), recorded.pitch()).normalize();
         Vec3 fromTarget = eye.subtract(target.getCenter());
         return fromTarget.cross(along).length();
      } else {
         return -1.0;
      }
   }

   private static BlockPos firstOnTheWay(BlockGetter level, Vec3 eye, BlockPos target) {
      Aim straight = aimAtPoint(eye, target.getCenter());
      return hit(level, eye, straight.yaw(), straight.pitch());
   }

   public static String name(BlockGetter level, BlockPos pos) {
      return level != null && pos != null ? BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath() : "?";
   }

   public static Aim aimAtPoint(Vec3 eye, Vec3 point) {
      Vec3 to = point.subtract(eye);
      double flat = Math.sqrt(to.x * to.x + to.z * to.z);
      float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, flat)));
      return new Aim(yaw, pitch);
   }

   public static Aim aimAt(Vec3 feet, BlockPos target) {
      Vec3 eye = eyeAt(feet);
      Vec3 to = target.getCenter().subtract(eye);
      double flat = Math.sqrt(to.x * to.x + to.z * to.z);
      float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, flat)));
      return new Aim(yaw, pitch);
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
   public record Classification(boolean[] passable, boolean[] notStandable, boolean[] raises, boolean[] noLanding) {
      public boolean noLanding(int stateId) {
         return stateId >= 0 && stateId < this.noLanding.length && this.noLanding[stateId];
      }

      public boolean passable(int stateId) {
         return stateId >= 0 && stateId < this.passable.length && this.passable[stateId];
      }

      public boolean notStandable(int stateId) {
         return stateId >= 0 && stateId < this.notStandable.length && this.notStandable[stateId];
      }

      public boolean raises(int stateId) {
         return stateId >= 0 && stateId < this.raises.length && this.raises[stateId];
      }

      public boolean clear(int stateId) {
         return this.passable(stateId) && !this.notStandable(stateId);
      }
   }
}
