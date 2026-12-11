package com.notmeower.client.gui.ashfall;

import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public final class ThemeWipe {
   private static final float DURATION = 2.0F;
   private static final float FEATHER = 46.0F;
   private AshTheme from;
   private AshTheme to;
   private float elapsed;
   private boolean running;

   public boolean begin(AshTheme oldTheme, AshTheme newTheme) {
      if (!this.running && oldTheme != newTheme) {
         this.from = oldTheme;
         this.to = newTheme;
         this.elapsed = 0.0F;
         this.running = true;
         return true;
      } else {
         return false;
      }
   }

   public void advance(float deltaSeconds, float durationScale) {
      if (this.running) {
         this.elapsed += deltaSeconds;
         if (this.elapsed >= 2.0F * Math.max(0.05F, durationScale)) {
            this.running = false;
            this.from = null;
         }
      }
   }

   public boolean running() {
      return this.running;
   }

   public AshTheme outgoing() {
      return this.from;
   }

   public float progress(float durationScale) {
      if (!this.running) {
         return 1.0F;
      } else {
         float total = 2.0F * Math.max(0.05F, durationScale);
         return Ease.WIPE.at(Math.max(0.0F, Math.min(1.0F, this.elapsed / total)));
      }
   }

   public void clipRevealed(GuiLayout layout, float durationScale) {
      float edge = layout.width * this.progress(durationScale);
      SkijaRenderer.pushScissor(0.0F, 0.0F, edge, layout.height);
   }

   public void renderEdge(GuiLayout layout, AshTheme incoming, float durationScale) {
      if (this.running && incoming != null) {
         float progress = this.progress(durationScale);
         if (!(progress <= 0.001F) && !(progress >= 0.999F)) {
            float edge = layout.width * progress;
            float feather = 46.0F * layout.unit;
            SkijaRenderer.gradientRect(edge - feather, layout.panelY, feather, layout.panelH, incoming.accent(0.0F), incoming.accent(0.16F), false);
            SkijaRenderer.rect(edge - layout.unit, layout.panelY, Math.max(0.75F, layout.unit), layout.panelH, incoming.accent(0.28F));
         }
      }
   }
}
