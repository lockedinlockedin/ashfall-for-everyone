package com.notmeower.client.render.hand;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.utils.ItemTags;
import com.notmeower.client.impl.utils.Unlocks;
import com.notmeower.client.impl.utils.Unlocks$Unlock;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
public final class DoomHold {
   private static final float EQUIP_DROP = -0.6F;
   private static final DoomHold.Tune DOOM = new DoomHold.Tune(0.0F, -0.56F, -0.72F, 0.18344387F, 0.15731531F, 0.0F, 20.0F, 14.0F, 0.55F);
   public static DoomHold.Tune tune = DOOM;

   private DoomHold() {
   }

   public static boolean active() {
      return Unlocks.has(Unlocks$Unlock.DOOM_THEME) && ClickGuiModule.I != null && ClickGuiModule.I.theme.is(AshTheme.DOOM.label());
   }

   public static boolean isBow(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         String category = ItemTags.skyblockCategory(stack);
         if (!category.isEmpty()) {
            return bowCategory(category);
         } else {
            Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            return id != null && (id.getPath().equals("bow") || id.getPath().equals("crossbow"));
         }
      } else {
         return false;
      }
   }

   static boolean bowCategory(String category) {
      if (category != null && !category.isEmpty()) {
         for (String word : category.split(" ")) {
            if (word.equals("BOW") || word.equals("CROSSBOW")) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static boolean applies(ItemStack stack) {
      return active() && isBow(stack);
   }

   public static void pose(PoseStack poses, float equippedProgress) {
      DoomHold.Tune at = tune;
      poses.translate(at.slide(), at.drop() + equippedProgress * -0.6F, at.push());
      poses.translate(0.0F, at.nudgeY(), at.nudgeZ());
      if (at.roll() != 0.0F) {
         poses.mulPose(Axis.ZP.rotationDegrees(at.roll()));
      }

      if (at.tiltX() != 0.0F) {
         poses.mulPose(Axis.XP.rotationDegrees(at.tiltX()));
      }

      if (at.yaw() != 0.0F) {
         poses.mulPose(Axis.YP.rotationDegrees(at.yaw()));
      }

      if (at.size() != 1.0F) {
         poses.scale(at.size(), at.size(), at.size());
      }
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(types = {ObfuscationTypes.DEBUG_STRIPPING, ObfuscationTypes.METHOD_INLINER})
   public record Tune(float slide, float drop, float push, float nudgeY, float nudgeZ, float tiltX, float yaw, float roll, float size) {
   }
}
