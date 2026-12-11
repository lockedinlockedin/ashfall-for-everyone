package com.notmeower.client.autoroute;

import com.notmeower.client.etherpath.WorldWarps.Plan;
import com.notmeower.client.etherpath.plan.PathStep;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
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
public final class PathPreview {
   private static Plan plan;
   private static BlockPos target;
   private static final int PATH_COLOUR = -13250336;
   private static final float PATH_THICKNESS = 2.0F;

   private PathPreview() {
   }

   public static void show(Plan plan, BlockPos target) {
      PathPreview.plan = plan;
      PathPreview.target = target;
   }

   public static void clear() {
      plan = null;
      target = null;
   }

   public static Plan plan() {
      return plan;
   }

   public static BlockPos target() {
      return target;
   }

   public static boolean showing() {
      return plan != null;
   }

   public static void render() {
      Plan current = plan;
      if (current != null) {
         draw(current, 0, -13250336, false);
      }
   }

   public static void draw(Plan current, int from, int colour, boolean onBlock) {
      List<PathStep> steps = current.steps();
      int fill = colour & 16777215 | 1073741824;

      for (int i = Math.max(0, from); i < steps.size(); i++) {
         PathStep step = (PathStep)steps.get(i);
         if (step.action() == Action.WARP) {
            BlockPos standFeet = step.from().above();
            BlockPos landSupport = i + 1 < steps.size() ? ((PathStep)steps.get(i + 1)).from() : current.landing();
            BlockPos landFeet = landSupport.above();
            Gizmos.line(centre(onBlock ? step.from() : standFeet), centre(onBlock ? landSupport : landFeet), colour, 2.0F).setAlwaysOnTop();
            Gizmos.cuboid(onBlock ? landSupport : landFeet, GizmoStyle.strokeAndFill(colour, 2.0F, fill)).setAlwaysOnTop();
         }
      }
   }

   private static Vec3 centre(BlockPos block) {
      return new Vec3(block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5);
   }
}
