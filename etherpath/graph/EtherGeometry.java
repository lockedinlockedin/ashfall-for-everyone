package com.notmeower.client.etherpath.graph;

import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.etherpath.world.BlockView;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.core.BlockPos;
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
public final class EtherGeometry {
   public static final double[] FACES = new double[]{
      0.5,
      0.9999999,
      0.5,
      0.5,
      1.0E-7,
      0.5,
      0.5,
      0.5,
      1.0E-7,
      0.5,
      0.5,
      0.9999999,
      0.9999999,
      0.5,
      0.5,
      1.0E-7,
      0.5,
      0.5,
      0.01,
      0.9999999,
      0.5,
      0.99,
      0.9999999,
      0.5,
      0.5,
      0.9999999,
      0.01,
      0.5,
      0.9999999,
      0.99,
      0.01,
      1.0E-7,
      0.5,
      0.99,
      1.0E-7,
      0.5,
      0.5,
      1.0E-7,
      0.01,
      0.5,
      1.0E-7,
      0.99,
      0.5,
      0.01,
      1.0E-7,
      0.5,
      0.99,
      1.0E-7,
      0.5,
      0.01,
      0.9999999,
      0.5,
      0.99,
      0.9999999,
      0.9999999,
      0.01,
      0.5,
      0.9999999,
      0.99,
      0.5,
      1.0E-7,
      0.01,
      0.5,
      1.0E-7,
      0.99,
      0.5,
      0.9999999,
      0.5,
      0.01,
      0.9999999,
      0.5,
      0.99,
      1.0E-7,
      0.5,
      0.01,
      1.0E-7,
      0.5,
      0.99,
      0.01,
      0.5,
      1.0E-7,
      0.99,
      0.5,
      1.0E-7,
      0.01,
      0.5,
      0.9999999,
      0.99,
      0.5,
      0.9999999,
      0.01,
      0.9999999,
      0.01,
      0.99,
      0.9999999,
      0.01,
      0.01,
      0.9999999,
      0.99,
      0.99,
      0.9999999,
      0.99,
      0.01,
      1.0E-7,
      0.01,
      0.99,
      1.0E-7,
      0.01,
      0.01,
      1.0E-7,
      0.99,
      0.99,
      1.0E-7,
      0.99,
      0.9999999,
      0.01,
      0.01,
      0.9999999,
      0.99,
      0.01,
      0.9999999,
      0.01,
      0.99,
      0.9999999,
      0.99,
      0.99,
      1.0E-7,
      0.01,
      0.01,
      1.0E-7,
      0.99,
      0.01,
      1.0E-7,
      0.01,
      0.99,
      1.0E-7,
      0.99,
      0.99,
      0.01,
      0.01,
      1.0E-7,
      0.99,
      0.01,
      1.0E-7,
      0.01,
      0.99,
      1.0E-7,
      0.99,
      0.99,
      1.0E-7,
      0.01,
      0.01,
      0.9999999,
      0.99,
      0.01,
      0.9999999,
      0.01,
      0.99,
      0.9999999,
      0.99,
      0.99,
      0.9999999
   };
   public static final int FACE_COUNT = FACES.length / 3;
   public static final int RANGE_SQ = 3721;
   public static final float BREAK_RANGE = 5.8F;
   public static final float BREAK_RANGE_SQ = 33.0F;
   public static final int MAX_BREAKS = 7;

   private EtherGeometry() {
   }

   public static Vec3 eyeOn(BlockView view, BlockPos node) {
      return eyeOn(view, node.getX(), node.getY(), node.getZ());
   }

   public static Vec3 eyeOn(BlockView view, int x, int y, int z) {
      return new Vec3(x + 0.5, y + standHeight(view, x, y, z), z + 0.5);
   }

   public static double standHeight(BlockView view, int x, int y, int z) {
      boolean fence = Etherwarps.classification().raises(view.stateIdAt(x, y, z));
      return (fence ? 2 : 1) + 1.27;
   }

   public static double faceX(int face) {
      return FACES[face * 3];
   }

   public static double faceY(int face) {
      return FACES[face * 3 + 1];
   }

   public static double faceZ(int face) {
      return FACES[face * 3 + 2];
   }
}
