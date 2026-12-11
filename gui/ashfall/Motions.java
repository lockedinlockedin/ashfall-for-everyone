package com.notmeower.client.gui.ashfall;

import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map$Entry;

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
public final class Motions {
   private static final int EVICT_AFTER = 240;
   private static final float MAX_DELTA = 0.5F;
   private final Map<String, Motion> motions = new HashMap();
   private long lastNanos;
   private int frame;
   private float delta;
   private boolean reducedMotion;

   public float beginFrame(boolean reducedMotion) {
      this.reducedMotion = reducedMotion;
      long now = System.nanoTime();
      this.delta = clampDelta(this.lastNanos == 0L ? 0.0F : (float)(now - this.lastNanos) / 1.0E9F);
      this.lastNanos = now;
      this.frame++;
      Iterator<Map$Entry<String, Motion>> it = this.motions.entrySet().iterator();

      while (it.hasNext()) {
         Motion motion = (Motion)((Map$Entry)it.next()).getValue();
         if (this.frame - motion.lastSeen > 240) {
            it.remove();
         } else {
            motion.advance(this.delta);
         }
      }

      return this.delta;
   }

   static float clampDelta(float seconds) {
      return !(seconds < 0.0F) && !Float.isNaN(seconds) ? Math.min(seconds, 0.5F) : 0.0F;
   }

   public void resetClock() {
      this.lastNanos = 0L;
   }

   public Motion of(String key, float initial) {
      Motion motion = (Motion)this.motions.get(key);
      if (motion == null) {
         motion = new Motion(initial);
         this.motions.put(key, motion);
      }

      motion.lastSeen = this.frame;
      return motion;
   }

   public float ms(float ms) {
      return this.reducedMotion ? ms * 0.2F : ms;
   }

   public void clear() {
      this.motions.clear();
      this.lastNanos = 0L;
   }
}
