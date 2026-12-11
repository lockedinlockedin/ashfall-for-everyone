package com.notmeower.client.autoroute;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.player.Player;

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
public final class Bats {
   public static final double RANGE = 10.0;

   private Bats() {
   }

   public static Entity nearest(ClientLevel level, Player self) {
      if (level != null && self != null) {
         Entity best = null;
         double closest = 10.0;

         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof AmbientCreature) {
               double away = entity.distanceTo(self);
               if (away <= closest) {
                  closest = away;
                  best = entity;
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   public static boolean near(ClientLevel level, Player self) {
      return count(level, self) > 0;
   }

   public static int count(ClientLevel level, Player self) {
      if (level != null && self != null) {
         int bats = 0;

         for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof AmbientCreature && entity.distanceTo(self) <= 10.0) {
               bats++;
            }
         }

         return bats;
      } else {
         return 0;
      }
   }
}
