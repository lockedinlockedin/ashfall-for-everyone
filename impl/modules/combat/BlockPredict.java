package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.impl.utils.Backtrack;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Map;
import java.util.Map$Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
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
final class BlockPredict {
   private final Map<Integer, Long> lastSwing = new ConcurrentHashMap();

   void sawSwing(int entityId) {
      this.lastSwing.put(entityId, System.currentTimeMillis());
   }

   void forget() {
      this.lastSwing.clear();
   }

   boolean wants(ClientLevel level, LocalPlayer self, double range, double arc, long windowMs) {
      if (this.lastSwing.isEmpty()) {
         return false;
      } else {
         long now = System.currentTimeMillis();
         this.lastSwing.values().removeIf(time -> now - time > windowMs);
         if (this.lastSwing.isEmpty()) {
            return false;
         } else {
            Vec3 eye = self.getEyePosition();

            for (Map$Entry<Integer, Long> entry : this.lastSwing.entrySet()) {
               if (level.getEntity(entry.getKey()) instanceof LivingEntity living && living != self && living.isAlive()) {
                  Vec3 shift = Backtrack.offsetToReal(living);
                  if (!(living.getBoundingBox().move(shift).inflate(0.1).distanceToSqr(eye) > range * range)) {
                     Vec3 theirs = living.getEyePosition().add(shift);
                     Vec3 toUs = eye.subtract(theirs);
                     if (toUs.lengthSqr() < 1.0E-4) {
                        return true;
                     }

                     toUs = toUs.normalize();
                     Vec3 look = Backtrack.realLookAngle(living);
                     double dot = look.x * toUs.x + look.y * toUs.y + look.z * toUs.z;
                     if (Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot)))) <= arc) {
                        return true;
                     }
                  }
               }
            }

            return false;
         }
      }
   }
}
