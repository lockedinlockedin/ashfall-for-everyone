package com.notmeower.client.etherpath.plan;

import com.notmeower.client.autoroute.warp.Aim;
import com.notmeower.client.autoroute.warp.Etherwarps;
import com.notmeower.client.etherpath.graph.EtherGeometry;
import com.notmeower.client.etherpath.plan.PathStep.Action;
import com.notmeower.client.etherpath.world.BlockView;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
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
public record PathStep(BlockPos from, Vec3 at, Action action, ResolvedCluster cluster, Vec3 eye) {
   public static PathStep warp(BlockPos from, Vec3 at) {
      return new PathStep(from, at, Action.WARP, null, null);
   }

   public static PathStep warpFrom(Vec3 eye, BlockPos from, Vec3 at) {
      return new PathStep(from, at, Action.WARP, null, eye);
   }

   public static PathStep breakBlock(BlockPos from, BlockPos target) {
      return new PathStep(from, target.getCenter(), Action.BREAK, null, null);
   }

   public static PathStep arrive(BlockPos at) {
      return new PathStep(at, at.getCenter(), Action.ARRIVE, null, null);
   }

   public static PathStep interact(ResolvedCluster cluster) {
      return new PathStep(cluster.entryNode(), cluster.entryNode().getCenter(), Action.INTERACT, cluster, null);
   }

   public BlockPos target() {
      return BlockPos.containing(Math.floor(this.at.x), Math.floor(this.at.y), Math.floor(this.at.z));
   }

   public Aim aim(BlockView view) {
      return Etherwarps.aimAtPoint(this.eye != null ? this.eye : EtherGeometry.eyeOn(view, this.from), this.at);
   }

   public String toString() {
      return this.action
         + (this.cluster == null ? "" : "(" + this.cluster.targets().size() + ")")
         + " "
         + this.from.getX()
         + ","
         + this.from.getY()
         + ","
         + this.from.getZ()
         + " -> "
         + String.format(Locale.ROOT, "%.3f,%.3f,%.3f", this.at.x, this.at.y, this.at.z);
   }
}
