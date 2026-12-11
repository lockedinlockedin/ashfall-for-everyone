package com.notmeower.client.impl.events;

import com.notmeower.client.api.events.Event;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.gui.GuiGraphicsExtractor;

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
public class Render2DEvent extends Event {
   private GuiGraphicsExtractor graphics;
   private float tickDelta;

   public Render2DEvent(GuiGraphicsExtractor graphics, float tickDelta) {
      this.graphics = graphics;
      this.tickDelta = tickDelta;
   }

   public GuiGraphicsExtractor getGraphics() {
      return this.graphics;
   }

   public float getTickDelta() {
      return this.tickDelta;
   }
}
