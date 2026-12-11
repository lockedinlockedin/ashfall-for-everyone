package com.notmeower.client.api.modules;

import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.PostProcessingEvent$Type;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.hand.PanelPass;
import com.notmeower.client.render.post.PostProcessing;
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
public final class HudPlate {
   private static final float SHADOW_BLUR = 5.0F;
   private static final float SHADOW_SPREAD = 1.5F;
   public static final float PAD = 6.0F;
   public static final float ROW = 11.0F;
   public static final float TEXT_SIZE = 9.0F;
   private static final float GAP = 10.0F;
   private static final float LABEL_GAP = 4.0F;
   private final HudElementModule owner;
   private final ModeSetting style;
   private final ModeSetting preset;
   private final NumberSetting strength;
   private final RgbSetting background;
   private final BooleanSetting blur;
   private final BooleanSetting shadow;
   private final NumberSetting radius;

   public HudPlate(HudElementModule owner) {
      this(owner, 1090519039);
   }

   public HudPlate(HudElementModule owner, int background) {
      this.owner = owner;
      this.style = owner.register(
         new ModeSetting("Background Style", "Solid", "Solid", "Procedural").describe("Solid is a flat colour. Procedural is a moving pattern you pick below.")
      );
      this.preset = owner.register(new ModeSetting("Background Preset", "Nebula", PanelPass.PRESETS).describe("Which moving pattern fills the panel."));
      this.strength = owner.register(new NumberSetting("Background Strength", 0.8, 0.2, 2.0, 0.05, "x").describe("How bright the moving pattern is."));
      this.background = owner.register(
         new RgbSetting("Background", background).describe("The panel's colour. Lower the alpha to see more of the game through it.")
      );
      this.blur = owner.register(new BooleanSetting("Blur", true).describe("Blurs the game behind the panel."));
      this.shadow = owner.register(new BooleanSetting("Shadow", true).describe("Adds a soft shadow around the panel."));
      this.radius = owner.register(new NumberSetting("Radius", 4.0, 0.0, 16.0, 0.5).describe("How rounded the panel's corners are. Zero is square."));
      this.preset.visibleWhen(this::procedural);
      this.strength.visibleWhen(this::procedural);
   }

   private boolean procedural() {
      return this.style.is("Procedural");
   }

   public boolean owns(Setting<?> setting) {
      return setting == this.style
         || setting == this.preset
         || setting == this.strength
         || setting == this.background
         || setting == this.blur
         || setting == this.shadow
         || setting == this.radius;
   }

   public void restoreVisibility() {
      this.preset.visibleWhen(this::procedural);
      this.strength.visibleWhen(this::procedural);
   }

   public void draw(float width, float height) {
      float corner = (float)this.radius.get();
      if (this.shadow.get()) {
         SkijaRenderer.borderShadow(0.0F, 0.0F, width, height, 5.0F, 1.5F, corner);
      }

      if (this.procedural()) {
         float s = this.owner.drawScale();
         PanelPass.queue(this.owner.x(), this.owner.y(), width * s, height * s, corner * s, this.preset.index(), 1.4F, (float)this.strength.get(), 0.5F, 1.0F);
         SkijaRenderer.rect(0.0F, 0.0F, width, height, scrimmed(this.background.argb()), corner);
      } else {
         SkijaRenderer.rect(0.0F, 0.0F, width, height, this.background.argb(), corner);
      }
   }

   private static int scrimmed(int argb) {
      int alpha = argb >>> 24 & 0xFF;
      return argb & 16777215 | alpha / 2 << 24;
   }

   public void rows(int count, String[] labels, String[] values, int[] colours, int labelColour, float[] outSize) {
      float labelW = 0.0F;
      float valueW = 0.0F;

      for (int i = 0; i < count; i++) {
         labelW = Math.max(labelW, SkijaRenderer.textWidth(labels[i], 9.0F));
         valueW = Math.max(valueW, SkijaRenderer.textWidth(values[i], 9.0F));
      }

      float width = 12.0F + labelW + 10.0F + valueW;
      float height = 12.0F + 11.0F * count - 2.0F;
      outSize[0] = width;
      outSize[1] = height;
      this.draw(width, height);

      for (int i = 0; i < count; i++) {
         float y = 5.0F + i * 11.0F;
         SkijaRenderer.text(labels[i], 6.0F, y, 9.0F, labelColour);
         SkijaRenderer.text(values[i], width - 6.0F - SkijaRenderer.textWidth(values[i], 9.0F), y, 9.0F, colours[i]);
      }
   }

   public void columns(int count, String[] labels, String[] values, int[] colours, int labelColour, float[] outSize) {
      float width = 12.0F;

      for (int i = 0; i < count; i++) {
         width += SkijaRenderer.textWidth(labels[i], 9.0F) + 4.0F + SkijaRenderer.textWidth(values[i], 9.0F);
      }

      width += 10.0F * Math.max(0, count - 1);
      float height = 21.0F;
      outSize[0] = width;
      outSize[1] = height;
      this.draw(width, height);
      float y = 5.0F;
      float pen = 6.0F;

      for (int i = 0; i < count; i++) {
         SkijaRenderer.text(labels[i], pen, y, 9.0F, labelColour);
         pen += SkijaRenderer.textWidth(labels[i], 9.0F) + 4.0F;
         SkijaRenderer.text(values[i], pen, y, 9.0F, colours[i]);
         pen += SkijaRenderer.textWidth(values[i], 9.0F) + 10.0F;
      }
   }

   public void onPostProcessing(PostProcessingEvent event) {
      if (event.type == PostProcessingEvent$Type.BLUR && this.blur.get() && this.owner.visibleNow()) {
         float width = this.owner.width();
         float height = this.owner.height();
         if (!(width <= 0.0F) && !(height <= 0.0F)) {
            PostProcessing.maskRect(this.owner.x(), this.owner.y(), width, height, (float)this.radius.get() * this.owner.scaleFactor());
         }
      }
   }
}
