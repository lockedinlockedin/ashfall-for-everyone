package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.impl.modules.combat.KbDisplace.Lip;
import com.notmeower.client.impl.modules.combat.KbDisplace.Steer;
import com.notmeower.client.impl.utils.Backtrack;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.render.threed.Render3D;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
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
final class KbDisplace {
   private static final double RANGE = 5.0;
   private static final double STEP = 0.5;
   private static final int FALL = 5;
   private static final int DIRS = 16;
   private static final double MISS_COST = 0.06666666666666667;
   private static final float MISS_LIMIT = 120.0F;
   private static final double INSET = 0.12;
   private static final long CACHE_MS = 500L;
   private List<Lip> lips = List.of();
   private int lipsId = -1;
   private BlockPos lipsFrom;
   private long lipsAt;

   Steer steer(ClientLevel level, LivingEntity target, Vec3 eye, AABB box, float bodyYaw, float flick, double reach) {
      List<Lip> found = this.lips(level, target);
      if (found.isEmpty()) {
         return null;
      } else {
         double inset = Math.min(0.12, Math.min(box.maxX - box.minX, box.maxZ - box.minZ) * 0.3);
         AABB inner = box.deflate(inset, 0.0, inset);
         double y = inner.minY + (inner.maxY - inner.minY) * 0.6;
         float lo = Float.MAX_VALUE;
         float hi = -Float.MAX_VALUE;

         for (int corner = 0; corner < 4; corner++) {
            Vec3 at = new Vec3((corner & 1) == 0 ? inner.minX : inner.maxX, y, (corner & 2) == 0 ? inner.minZ : inner.maxZ);
            if (!(eye.distanceTo(at) > reach)) {
               float edge = RotationUtils.wrapDegrees(RotationUtils.look(eye, at)[0] - bodyYaw);
               lo = Math.min(lo, edge);
               hi = Math.max(hi, edge);
            }
         }

         if (lo > hi) {
            return null;
         } else if (hi - lo > 150.0F) {
            return null;
         } else {
            float want = Float.NaN;
            double best = Double.MAX_VALUE;

            for (Lip lip : found) {
               float off = RotationUtils.wrapDegrees(lip.bearing() - bodyYaw);
               if (!(Math.abs(off) > 120.0F)) {
                  float limit = off >= 0.0F ? hi + flick : lo - flick;
                  double missed = Math.max(0.0, Math.abs(off) - Math.abs(limit));
                  double score = lip.away() + missed * 0.06666666666666667;
                  if (score < best) {
                     best = score;
                     want = off;
                  }
               }
            }

            if (Float.isNaN(want)) {
               return null;
            } else {
               float edge = Math.clamp(want, lo, hi);
               float past = want - edge;
               float extra = Math.copySign(Math.min(Math.abs(past), flick), past);
               return new Steer(bodyYaw + edge + extra, Math.abs(extra) > 0.5F);
            }
         }
      }
   }

   void forget() {
      this.lips = List.of();
      this.lipsId = -1;
      this.lipsFrom = null;
   }

   private List<Lip> lips(ClientLevel level, LivingEntity target) {
      Vec3 real = target.position().add(Backtrack.offsetToReal(target));
      BlockPos feet = BlockPos.containing(real);
      long now = System.currentTimeMillis();
      if (target.getId() != this.lipsId || !feet.equals(this.lipsFrom) || now - this.lipsAt > 500L) {
         this.lipsId = target.getId();
         this.lipsFrom = feet;
         this.lipsAt = now;
         this.lips = scan(level, real);
      }

      return this.lips;
   }

   private static List<Lip> scan(ClientLevel level, Vec3 from) {
      double x = from.x;
      double y = from.y;
      double z = from.z;
      if (Double.isNaN(Render3D.groundBelow(level, x, z, y, 5))) {
         return List.of();
      } else {
         List<Lip> found = new ArrayList(4);
         MutableBlockPos probe = new MutableBlockPos();

         for (int i = 0; i < 16; i++) {
            double angle = i * (Math.PI / 8);
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);

            for (double out = 0.5; out <= 5.0; out += 0.5) {
               double px = x + dx * out;
               double pz = z + dz * out;
               probe.set(Mth.floor(px), Mth.floor(y + 0.5), Mth.floor(pz));
               if (!level.getBlockState(probe).getCollisionShape(level, probe).isEmpty()) {
                  break;
               }

               if (Double.isNaN(Render3D.groundBelow(level, px, pz, y, 5))) {
                  found.add(new Lip((float)Math.toDegrees(Math.atan2(-dx, dz)), out));
                  break;
               }
            }
         }

         return found;
      }
   }
}
