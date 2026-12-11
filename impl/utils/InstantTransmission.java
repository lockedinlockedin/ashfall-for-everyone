package com.notmeower.client.impl.utils;

import com.notmeower.client.impl.utils.InstantTransmission.Lesson;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MossyCarpetBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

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
public final class InstantTransmission {
   private static final Pattern TELEPORT_AHEAD = Pattern.compile("teleport (\\d+) blocks ahead");
   private static final Pattern COLOUR_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");

   private InstantTransmission() {
   }

   public static double reachOf(ItemStack stack) {
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore != null) {
         for (Component line : lore.lines()) {
            String plain = ChatFormatting.stripFormatting(line.getString());
            Matcher matcher = TELEPORT_AHEAD.matcher(plain == null ? "" : plain.toLowerCase(Locale.ROOT));
            if (matcher.find()) {
               return Double.parseDouble(matcher.group(1));
            }
         }
      }

      return Double.NaN;
   }

   public static Vec3 landing(BlockGetter level, Vec3 feet, double eyeHeight, float yaw, float pitch, double blocks) {
      Vec3 look = direction(yaw, pitch);
      double ex = feet.x;
      double ey = feet.y + eyeHeight;
      double ez = feet.z;
      InstantTransmission.Body body = new InstantTransmission.Body(feet, ey);
      int steps = (int)Math.floor(blocks + 1.0E-9);
      MutableBlockPos cursor = new MutableBlockPos();
      InstantTransmission.Walk walk = new InstantTransmission.Walk(level, body, cursor, ex, ey, ez);
      Vec3 last = null;

      for (int k = 1; k <= steps; k++) {
         int x = Mth.floor(ex + look.x * k);
         int y = Mth.floor(ey + look.y * k);
         int z = Mth.floor(ez + look.z * k);
         if (cornered(level, cursor, look, ex, ey, ez, k, x, y, z)) {
            break;
         }

         int foot = walk.foot(x, y, z);
         if (foot == Integer.MIN_VALUE) {
            break;
         }

         last = new Vec3(x + 0.5, foot, z + 0.5);
      }

      return last != null && upUnderLowCeiling(level, feet, last) ? null : last;
   }

   private static boolean upUnderLowCeiling(BlockGetter level, Vec3 feet, Vec3 to) {
      if (Mth.floor(to.y) <= Mth.floor(feet.y)) {
         return false;
      } else {
         BlockPos head = BlockPos.containing(feet.x, feet.y + 1.0, feet.z);
         return !stops(level, head.above()) && stops(level, head.above(2));
      }
   }

   private static boolean cornered(BlockGetter level, MutableBlockPos cursor, Vec3 look, double ex, double ey, double ez, int k, int x, int y, int z) {
      if (look.x >= 0.0) {
         return false;
      } else {
         int px = Mth.floor(ex + look.x * (k - 1));
         int py = Mth.floor(ey + look.y * (k - 1));
         int pz = Mth.floor(ez + look.z * (k - 1));
         if (x == px && z == pz) {
            return false;
         } else {
            int dz = look.z > 0.0 ? 1 : -1;
            return fullHeight(level, cursor.set(x + 1, y, z)) && fullHeight(level, cursor.set(px, py, pz + dz))
               ? true
               : look.z < 0.0 && fullHeight(level, cursor.set(x, y, z + 1)) && fullHeight(level, cursor.set(px - 1, py, pz));
         }
      }
   }

   private static boolean fullHeight(BlockGetter level, BlockPos at) {
      BlockState state = level.getBlockState(at);
      VoxelShape shape = state.getCollisionShape(level, at);
      return !shape.isEmpty() && shape.bounds().maxY >= 1.0;
   }

   private static boolean fits(BlockGetter level, InstantTransmission.Body body, MutableBlockPos cursor, int x, int y, int z) {
      return (body.holds(x, y, z) || !stops(level, cursor.set(x, y, z)))
         && (body.holds(x, y + 1, z) || !stops(level, cursor.set(x, y + 1, z)) || carpet(level.getBlockState(cursor)));
   }

   public static boolean stops(BlockGetter level, BlockPos at) {
      return solid(level, at) || tallUnder(level, at);
   }

   public static boolean solid(BlockGetter level, BlockPos at) {
      BlockState state = level.getBlockState(at);
      return !state.is(Blocks.LADDER) && !state.getCollisionShape(level, at).isEmpty();
   }

   public static boolean tallUnder(BlockGetter level, BlockPos at) {
      BlockPos below = at.below();
      BlockState under = level.getBlockState(below);
      return under.isAir() ? false : tall(level, below, under);
   }

   public static boolean tall(BlockGetter level, BlockPos at) {
      return tall(level, at, level.getBlockState(at));
   }

   private static boolean tall(BlockGetter level, BlockPos at, BlockState state) {
      if (state.is(Blocks.LADDER)) {
         return false;
      } else {
         VoxelShape shape = state.getCollisionShape(level, at);
         return !shape.isEmpty() && shape.bounds().maxY > 1.0;
      }
   }

   private static boolean carpet(BlockState state) {
      return state.getBlock() instanceof CarpetBlock || state.getBlock() instanceof MossyCarpetBlock;
   }

   public static Vec3 cautious(BlockGetter level, Vec3 feet, double eyeHeight, float yaw, float pitch, double blocks) {
      Vec3 look = direction(yaw, pitch);
      double ex = feet.x;
      double ey = feet.y + eyeHeight;
      double ez = feet.z;
      InstantTransmission.Body body = new InstantTransmission.Body(feet, ey);
      MutableBlockPos cursor = new MutableBlockPos();
      int px = Mth.floor(ex);
      int pz = Mth.floor(ez);
      if (filled(level, body, cursor, px, Mth.floor(ey) + 1, pz)) {
         return null;
      } else {
         int steps = (int)Math.floor(blocks + 1.0E-9);
         Vec3 last = null;

         for (int k = 1; k <= steps; k++) {
            int x = Mth.floor(ex + look.x * k);
            int y = Mth.floor(ey + look.y * k);
            int z = Mth.floor(ez + look.z * k);
            if (filled(level, body, cursor, x, y, z) || filled(level, body, cursor, x, y + 1, z)) {
               break;
            }

            int foot = filled(level, body, cursor, x, y - 1, z) ? y : y - 1;
            if (x != px
               && z != pz
               && (
                  filled(level, body, cursor, px, foot, z)
                     || filled(level, body, cursor, px, foot + 1, z)
                     || filled(level, body, cursor, x, foot, pz)
                     || filled(level, body, cursor, x, foot + 1, pz)
               )) {
               break;
            }

            last = new Vec3(x + 0.5, foot, z + 0.5);
            px = x;
            pz = z;
         }

         return last;
      }
   }

   private static boolean filled(BlockGetter level, InstantTransmission.Body body, MutableBlockPos cursor, int x, int y, int z) {
      if (body.holds(x, y, z)) {
         return false;
      } else {
         BlockState state = level.getBlockState(cursor.set(x, y, z));
         return !state.isAir() && !(state.getBlock() instanceof LiquidBlock) || tallUnder(level, cursor);
      }
   }

   public static Lesson lesson(BlockGetter level, Vec3 feet, double eyeHeight, float yaw, float pitch, double blocks, BlockPos put) {
      Vec3 look = direction(yaw, pitch);
      double ex = feet.x;
      double ey = feet.y + eyeHeight;
      double ez = feet.z;
      InstantTransmission.Body body = new InstantTransmission.Body(feet, ey);
      MutableBlockPos cursor = new MutableBlockPos();
      int steps = (int)Math.floor(blocks + 1.0E-9);
      BlockPos at = BlockPos.containing(feet);
      boolean matched = put.equals(at);
      int px = at.getX();
      int pz = at.getZ();
      InstantTransmission.Walk walk = new InstantTransmission.Walk(level, body, cursor, ex, ey, ez);

      for (int k = 1; k <= steps; k++) {
         int x = Mth.floor(ex + look.x * k);
         int y = Mth.floor(ey + look.y * k);
         int z = Mth.floor(ez + look.z * k);
         int foot = cornered(level, cursor, look, ex, ey, ez, k, x, y, z) ? Integer.MIN_VALUE : walk.foot(x, y, z);
         if (foot == Integer.MIN_VALUE) {
            return null;
         }

         boolean low = foot == y - 1;
         BlockPos here = new BlockPos(x, foot, z);
         if (matched && !here.equals(at)) {
            List<BlockPos> walls = new ArrayList();

            for (int dy = -1; dy <= 1; dy++) {
               walls.add(new BlockPos(x, y + dy, z));
               if (x != px && z != pz) {
                  walls.add(new BlockPos(px, y + dy, z));
                  walls.add(new BlockPos(x, y + dy, pz));
               }
            }

            walls.removeIf(pos -> stops(level, pos) || body.holds(pos.getX(), pos.getY(), pos.getZ()));
            return new Lesson(List.of(), walls);
         }

         if (!matched && low && put.equals(here.above())) {
            return new Lesson(List.of(here), List.of());
         }

         matched = matched || put.equals(here);
         at = here;
         px = x;
         pz = z;
      }

      return null;
   }

   public static boolean brushes(BlockGetter level, Vec3 feet, double eyeHeight, float yaw, float pitch, double blocks, Vec3 landing) {
      Vec3 look = direction(yaw, pitch);
      double ex = feet.x;
      double ey = feet.y + eyeHeight;
      double ez = feet.z;
      InstantTransmission.Body body = new InstantTransmission.Body(feet, ey);
      MutableBlockPos cursor = new MutableBlockPos();
      int steps = (int)Math.floor(blocks + 1.0E-9);
      BlockPos end = BlockPos.containing(landing);
      InstantTransmission.Walk walk = new InstantTransmission.Walk(level, body, cursor, ex, ey, ez);

      for (int k = 1; k <= steps; k++) {
         int x = Mth.floor(ex + look.x * k);
         int y = Mth.floor(ey + look.y * k);
         int z = Mth.floor(ez + look.z * k);
         int foot = walk.foot(x, y, z);
         if (foot == Integer.MIN_VALUE) {
            return false;
         }

         for (int dy = 0; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
               for (int dz = -1; dz <= 1; dz++) {
                  if ((dx != 0 || dz != 0) && !body.holds(x + dx, foot + dy, z + dz) && stops(level, cursor.set(x + dx, foot + dy, z + dz))) {
                     return true;
                  }
               }
            }
         }

         if (x == end.getX() && foot == end.getY() && z == end.getZ()) {
            return false;
         }
      }

      return false;
   }

   public static Vec3 eyeBody(BlockGetter level, Vec3 feet, double eyeHeight, float yaw, float pitch, double blocks) {
      Vec3 look = direction(yaw, pitch);
      double ex = feet.x;
      double ey = feet.y + eyeHeight;
      double ez = feet.z;
      MutableBlockPos cursor = new MutableBlockPos();
      int steps = (int)Math.floor(blocks + 1.0E-9);
      int dx = look.x > 0.0 ? 1 : -1;
      int dz = look.z > 0.0 ? 1 : -1;
      int floorLevel = Integer.MAX_VALUE;

      for (int k = 0; k <= steps; k++) {
         double py = ey + look.y * k;
         int x = Mth.floor(ex + look.x * k);
         int y = Mth.floor(py);
         int z = Mth.floor(ez + look.z * k);
         if (!passable(level, cursor.set(x, y, z))) {
            return k == 0 ? null : eyeStep(ex, ey, ez, look, k - 1, 0);
         }

         if (!passable(level, cursor.set(x, y + 1, z))) {
            if (k != 0) {
               return eyeStep(ex, ey, ez, look, k - 1, 0);
            }

            double lifted = ey + look.y * 0.2;
            if (lifted - Math.floor(lifted) > 0.495) {
               return null;
            }
         } else {
            if (k != 0 && cornered(level, cursor, look, ex, ey, ez, k, x, y, z)) {
               return eyeStep(ex, ey, ez, look, k - 1, 0);
            }

            if ((floor(level, cursor.set(x, y - 1, z)) || floor(level, cursor.set(x + dx, y - 1, z)) && floor(level, cursor.set(x, y - 1, z + dz)))
               && py - Math.floor(py) < 0.31) {
               floorLevel = y - 1;
            }

            if (floorLevel == y) {
               return eyeStep(ex, ey, ez, look, k - 1, 0);
            }
         }
      }

      double endY = ey + look.y * steps;
      boolean onFloor = floor(level, cursor.set(Mth.floor(ex + look.x * steps), Mth.floor(endY - 1.0), Mth.floor(ez + look.z * steps)));
      return eyeStep(ex, ey, ez, look, steps, onFloor ? 0 : 1);
   }

   private static Vec3 eyeStep(double ex, double ey, double ez, Vec3 look, int k, int drop) {
      double py = ey + look.y * k - drop;
      return new Vec3(Mth.floor(ex + look.x * k) + 0.5, Math.ceil(py) - 1.0, Mth.floor(ez + look.z * k) + 0.5);
   }

   private static boolean passable(BlockGetter level, BlockPos at) {
      BlockState state = level.getBlockState(at);
      return !state.isAir()
            && !state.getCollisionShape(level, at).isEmpty()
            && !carpet(state)
            && !(state.getBlock() instanceof FlowerPotBlock)
            && !(state.getBlock() instanceof WebBlock)
         ? state.is(Blocks.SNOW) && (Integer)state.getValue(BlockStateProperties.LAYERS) <= 3
         : true;
   }

   private static boolean floor(BlockGetter level, BlockPos at) {
      return fullHeight(level, at) || level.getBlockState(at).is(Blocks.MUD);
   }

   public static String trace(BlockGetter level, Vec3 feet, double eyeHeight, float yaw, float pitch, double blocks) {
      Vec3 look = direction(yaw, pitch);
      double ex = feet.x;
      double ey = feet.y + eyeHeight;
      double ez = feet.z;
      InstantTransmission.Body body = new InstantTransmission.Body(feet, ey);
      MutableBlockPos cursor = new MutableBlockPos();
      int steps = (int)Math.floor(blocks + 1.0E-9);
      StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "eye %.2f,%.2f,%.2f", ex, ey, ez));
      InstantTransmission.Walk walk = new InstantTransmission.Walk(level, body, cursor, ex, ey, ez);

      for (int k = 1; k <= steps; k++) {
         double py = ey + look.y * k;
         int x = Mth.floor(ex + look.x * k);
         int y = Mth.floor(py);
         int z = Mth.floor(ez + look.z * k);
         boolean stop = false;
         String fit;
         if (cornered(level, cursor, look, ex, ey, ez, k, x, y, z)) {
            fit = "CORNER";
            stop = true;
         } else {
            int foot = walk.foot(x, y, z);
            if (foot == Integer.MIN_VALUE) {
               fit = walk.squeezed ? "CRACK" : (walk.climbed ? "CLIMB" : "STOP");
               stop = true;
            } else if (foot == y - 1) {
               fit = "low";
            } else {
               fit = fits(level, body, cursor, x, y - 1, z) ? "held" : "raised";
            }
         }

         out.append(String.format(Locale.ROOT, " | %d %d,%d,%d .%02d %s", k, x, y, z, (int)Math.floor((py - y) * 100.0), fit));
         StringBuilder around = new StringBuilder();

         for (int dy = -2; dy <= 1; dy++) {
            note(level, body, cursor, x, y + dy, z, "c" + (dy >= 0 ? "+" : "") + dy, around);
         }

         for (int dy = -1; dy <= 0; dy++) {
            String at = dy == 0 ? "e" : "f";
            note(level, body, cursor, x + 1, y + dy, z, at + "+x", around);
            note(level, body, cursor, x - 1, y + dy, z, at + "-x", around);
            note(level, body, cursor, x, y + dy, z + 1, at + "+z", around);
            note(level, body, cursor, x, y + dy, z - 1, at + "-z", around);
         }

         if (!around.isEmpty()) {
            out.append(" [").append(around).append(']');
         }

         if (stop) {
            break;
         }
      }

      return out.toString();
   }

   private static void note(BlockGetter level, InstantTransmission.Body body, MutableBlockPos cursor, int x, int y, int z, String where, StringBuilder into) {
      if (!body.holds(x, y, z)) {
         BlockState state = level.getBlockState(cursor.set(x, y, z));
         if (!state.isAir()) {
            if (!into.isEmpty()) {
               into.append(' ');
            }

            into.append(where).append('=').append(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
            if (!stops(level, cursor)) {
               into.append("(open)");
            }
         }
      }
   }

   public static String stopsAlong(BlockGetter level, Vec3 feet, double eyeHeight, float yaw, float pitch, double blocks) {
      Vec3 look = direction(yaw, pitch);
      Vec3 eye = feet.add(0.0, eyeHeight, 0.0);
      InstantTransmission.Body body = new InstantTransmission.Body(feet, eye.y);
      MutableBlockPos cursor = new MutableBlockPos();
      String walk = "nothing";
      int steps = (int)Math.floor(blocks + 1.0E-9);

      for (int k = 1; k <= steps; k++) {
         int x = Mth.floor(eye.x + look.x * k);
         int y = Mth.floor(eye.y + look.y * k);
         int z = Mth.floor(eye.z + look.z * k);
         if (cornered(level, cursor, look, eye.x, eye.y, eye.z, k, x, y, z)) {
            walk = "step " + k + " past the corner of " + name(level, new BlockPos(x + 1, y, z)) + " (towards -x)";
            break;
         }

         if (!fits(level, body, cursor, x, y - 1, z) && !fits(level, body, cursor, x, y, z)) {
            BlockPos head = new BlockPos(x, y, z);
            walk = "step " + k + " " + name(level, head.below()) + " under " + name(level, head);
            break;
         }
      }

      BlockHitResult outline = level.clip(new ClipContext(eye, eye.add(look.scale(blocks)), Block.OUTLINE, Fluid.NONE, CollisionContext.empty()));
      return "rule "
         + walk
         + ", outline "
         + (outline.getType() == Type.MISS ? "nothing" : name(level, outline.getBlockPos()) + " " + outline.getDirection().getSerializedName());
   }

   private static String name(BlockGetter level, BlockPos at) {
      return at.toShortString() + " " + BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock()).getPath();
   }

   public static Integer slot(LocalPlayer self) {
      Integer slot = Hotbar.slotOfId(self, "ASPECT_OF_THE_VOID");
      return slot != null ? slot : Hotbar.slotOfId(self, "ASPECT_OF_THE_END");
   }

   public static double reach(LocalPlayer self, int slot, double fallback) {
      ItemLore lore = (ItemLore)self.getInventory().getItem(slot).get(DataComponents.LORE);
      if (lore == null) {
         return fallback;
      } else {
         for (Component line : lore.lines()) {
            Matcher matcher = TELEPORT_AHEAD.matcher(COLOUR_CODE.matcher(line.getString()).replaceAll("").toLowerCase(Locale.ROOT));
            if (matcher.find()) {
               return Double.parseDouble(matcher.group(1));
            }
         }

         return fallback;
      }
   }

   public static Vec3 direction(float yaw, float pitch) {
      double y = Math.toRadians(yaw);
      double p = Math.toRadians(pitch);
      double flat = Math.cos(p);
      return new Vec3(-flat * Math.sin(y), -Math.sin(p), flat * Math.cos(y));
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
   private record Body(int x, int z, int low, int high) {
      Body(Vec3 feet, double eyeY) {
         this(Mth.floor(feet.x), Mth.floor(feet.z), Mth.floor(feet.y), Mth.floor(eyeY));
      }

      boolean holds(int x, int y, int z) {
         return x == this.x && z == this.z && y >= this.low && y <= this.high;
      }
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
   private static final class Walk {
      static final int STOP = Integer.MIN_VALUE;
      private final BlockGetter level;
      private final InstantTransmission.Body body;
      private final MutableBlockPos cursor;
      private boolean raised;
      boolean squeezed;
      boolean climbed;
      private int feet;
      private int step;
      private int px;
      private int py;
      private int pz;

      Walk(BlockGetter level, InstantTransmission.Body body, MutableBlockPos cursor, double ex, double ey, double ez) {
         this.level = level;
         this.body = body;
         this.cursor = cursor;
         this.px = Mth.floor(ex);
         this.py = Mth.floor(ey);
         this.pz = Mth.floor(ez);
         this.feet = body.low();
      }

      int foot(int x, int y, int z) {
         this.step++;
         this.climbed = false;
         this.squeezed = this.crack(x, y, z);
         if (this.squeezed) {
            return Integer.MIN_VALUE;
         } else {
            if (x == this.px && z == this.pz && y != this.py) {
               this.raised = false;
            }

            this.px = x;
            this.py = y;
            this.pz = z;
            boolean up = InstantTransmission.fits(this.level, this.body, this.cursor, x, y, z);
            if (this.raised && up) {
               return this.feet = y;
            } else if (InstantTransmission.fits(this.level, this.body, this.cursor, x, y - 1, z)) {
               return this.feet = y - 1;
            } else if (!up) {
               return Integer.MIN_VALUE;
            } else {
               this.climbed = this.step > 1 && y - this.feet >= 2 && this.wall(x, y - 2, z) && this.topped(x, y - 1, z);
               if (this.climbed) {
                  return Integer.MIN_VALUE;
               } else {
                  this.raised = true;
                  return this.feet = y;
               }
            }
         }
      }

      private boolean topped(int x, int y, int z) {
         if (this.body.holds(x, y, z)) {
            return false;
         } else {
            this.cursor.set(x, y, z);
            return net.minecraft.world.level.block.Block.isFaceFull(
               this.level.getBlockState(this.cursor).getCollisionShape(this.level, this.cursor), Direction.UP
            );
         }
      }

      private boolean crack(int x, int y, int z) {
         int[] d = new int[]{x - this.px, y - this.py, z - this.pz};
         int moved = (d[0] != 0 ? 1 : 0) + (d[1] != 0 ? 1 : 0) + (d[2] != 0 ? 1 : 0);
         if (moved < 2) {
            return false;
         } else {
            for (int first = 0; first < 3; first++) {
               if (d[first] != 0) {
                  int fx = this.px + (first == 0 ? d[0] : 0);
                  int fy = this.py + (first == 1 ? d[1] : 0);
                  int fz = this.pz + (first == 2 ? d[2] : 0);
                  if (!this.wall(fx, fy, fz)) {
                     if (moved == 2) {
                        return false;
                     }

                     for (int second = 0; second < 3; second++) {
                        if (second != first
                           && d[second] != 0
                           && !this.wall(fx + (second == 0 ? d[0] : 0), fy + (second == 1 ? d[1] : 0), fz + (second == 2 ? d[2] : 0))) {
                           return false;
                        }
                     }
                  }
               }
            }

            return true;
         }
      }

      private boolean wall(int x, int y, int z) {
         return !this.body.holds(x, y, z) && InstantTransmission.stops(this.level, this.cursor.set(x, y, z));
      }
   }
}
