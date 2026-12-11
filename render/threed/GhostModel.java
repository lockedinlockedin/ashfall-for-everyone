package com.notmeower.client.render.threed;

import com.notmeower.client.render.threed.GhostModel.Ghost;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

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
public final class GhostModel {
   private static final Map<Object, Ghost> GHOSTS = new LinkedHashMap();

   private GhostModel() {
   }

   public static void show(Object owner, Entity of, Vec3 at, int glow) {
      if (of != null && at != null) {
         GHOSTS.put(owner, new Ghost(of, at, glow));
      } else {
         GHOSTS.remove(owner);
      }
   }

   public static void hide(Object owner) {
      GHOSTS.remove(owner);
   }

   public static boolean none() {
      return GHOSTS.isEmpty();
   }

   public static List<Ghost> all() {
      return (List<Ghost>)(GHOSTS.isEmpty() ? List.of() : new ArrayList(GHOSTS.values()));
   }

   public static void clear() {
      GHOSTS.clear();
   }
}
