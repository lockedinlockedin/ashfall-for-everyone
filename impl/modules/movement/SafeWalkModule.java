package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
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
public class SafeWalkModule extends Module {
   public static SafeWalkModule I;
   private final BooleanSetting blocksOnly = this.register(
      new BooleanSetting("Blocks Only", true).describe("Only while you are holding blocks, so it stays out of the way everywhere else.")
   );
   private final NumberSetting tolerance = this.register(
      new NumberSetting("Edge Tolerance", 0.15, 0.05, 0.3, 0.01, " blocks")
         .describe("How far in from the edge you may stand before it crouches. Lower lets you lean further out.")
   );
   private static final int MIN_SNEAK_TICKS = 2;
   private static final double HALF_WIDTH = 0.3;
   private static boolean sneaking;
   private static int sneakTicks;
   private static final MutableBlockPos AT = new MutableBlockPos();

   public SafeWalkModule() {
      super("Safe Walk", "Crouches for you at an edge so you can't walk off", Category.MOVEMENT, -1);
      I = this;
      this.tag("bed wars", "sky wars");
   }

   public static Input adjustInput(Input current) {
      SafeWalkModule module = I;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (module != null
         && module.isEnabled()
         && player != null
         && minecraft.level != null
         && !current.shift()
         && (ScaffoldModule.I == null || !ScaffoldModule.I.isEnabled())) {
         if (!player.onGround()
            || current.jump()
            || player.isPassenger()
            || player.getAbilities().flying
            || player.isInWater()
            || player.isInLava()
            || player.onClimbable()) {
            letGo();
            return current;
         } else if (module.blocksOnly.get() && !(player.getMainHandItem().getItem() instanceof BlockItem)) {
            letGo();
            return current;
         } else {
            boolean edge = atEdge(minecraft.level, player, current, module.tolerance.get());
            if (sneaking) {
               sneakTicks++;
               if (!edge && sneakTicks < 2) {
                  edge = true;
               }
            }

            if (!edge) {
               letGo();
               return current;
            } else {
               if (!sneaking) {
                  sneaking = true;
                  sneakTicks = 0;
               }

               return new Input(current.forward(), current.backward(), current.left(), current.right(), current.jump(), true, current.sprint());
            }
         }
      } else {
         letGo();
         return current;
      }
   }

   private static void letGo() {
      sneaking = false;
      sneakTicks = 0;
   }

   private static boolean atEdge(Level level, LocalPlayer player, Input keys, double tolerance) {
      Vec3 motion = player.getDeltaMovement();
      double dx = motion.x;
      double dz = motion.z;
      float forward = impulse(keys.forward(), keys.backward());
      float strafe = impulse(keys.left(), keys.right());
      if (forward != 0.0F || strafe != 0.0F) {
         Vec2 keyed = new Vec2(strafe, forward).normalized();
         float speed = player.getSpeed();
         float yaw = player.getYRot() * (float) (Math.PI / 180.0);
         float sin = Mth.sin(yaw);
         float cos = Mth.cos(yaw);
         dx += keyed.x * speed * cos - keyed.y * speed * sin;
         dz += keyed.y * speed * cos + keyed.x * speed * sin;
      }

      double nextX = player.getX() + dx;
      double nextZ = player.getZ() + dz;
      int below = Mth.floor(player.getBoundingBox().minY - 0.01);
      double inset = 0.3 - tolerance;
      int x1 = Mth.floor(nextX - inset);
      int x2 = Mth.floor(nextX + inset);
      int z1 = Mth.floor(nextZ - inset);
      int z2 = Mth.floor(nextZ + inset);
      return !floorAt(level, x1, below, z1) && !floorAt(level, x1, below, z2) && !floorAt(level, x2, below, z1) && !floorAt(level, x2, below, z2);
   }

   private static boolean floorAt(Level level, int x, int y, int z) {
      AT.set(x, y, z);
      return !level.getBlockState(AT).getCollisionShape(level, AT).isEmpty();
   }

   private static float impulse(boolean positive, boolean negative) {
      if (positive == negative) {
         return 0.0F;
      } else {
         return positive ? 1.0F : -1.0F;
      }
   }
}
