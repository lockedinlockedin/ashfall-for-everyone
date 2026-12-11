package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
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
public class NoPushOutOfBlocksModule extends Module {
   public static NoPushOutOfBlocksModule I;

   public NoPushOutOfBlocksModule() {
      super("No Push Out Of Blocks", "Prevents being pushed out of blocks", Category.MOVEMENT, -1);
      I = this;
   }

   public static boolean applies(Object entity) {
      LocalPlayer self = Minecraft.getInstance().player;
      return I != null && I.isEnabled() && self != null && entity == self;
   }

   public static List<VoxelShape> withoutEnclosing(List<VoxelShape> shapes, AABB body) {
      VoxelShape bodyShape = Shapes.create(body);
      List<VoxelShape> kept = new ArrayList(shapes.size());

      for (VoxelShape shape : shapes) {
         if (!encloses(shape, body, bodyShape)) {
            kept.add(shape);
         }
      }

      return kept.size() == shapes.size() ? shapes : kept;
   }

   public static boolean encloses(VoxelShape shape, AABB body, VoxelShape bodyShape) {
      return !shape.isEmpty() && shape.bounds().intersects(body) && Shapes.joinIsNotEmpty(shape, bodyShape, BooleanOp.AND);
   }
}
