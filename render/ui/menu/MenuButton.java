package com.notmeower.client.render.ui.menu;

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
public final class MenuButton {
   private static final float HOVER_SECONDS = 0.18F;
   private static final float PRESS_IN_SECONDS = 0.05F;
   private static final float PRESS_OUT_SECONDS = 0.12F;
   private static final int FILL = -786752224;
   private static final int FILL_HOVER = -349557455;
   private static final int FILL_PRESSED = -267119078;
   private static final int EDGE = 536870911;
   private static final int EDGE_HOVER = 956301311;
   private static final int SHEEN = 117440511;
   private static final int SHEEN_HOVER = 234881023;
   private static final int LABEL = -1250070;
   private static final float SHADOW_ALPHA = 0.49019608F;
   private String label;
   private final Runnable action;
   private float hover;
   private float press;
   private boolean held;
   private float x;
   private float y;
   private float width;
   private float height;

   public MenuButton(String label, Runnable action) {
      this.label = label;
      this.action = action;
   }

   public String label() {
      return this.label;
   }

   public void setLabel(String label) {
      this.label = label;
   }

   public void activate() {
      this.action.run();
   }

   public void setHeld(boolean held) {
      this.held = held;
   }

   public void animate(boolean hovered, float delta) {
      this.hover = approach(this.hover, hovered ? 1.0F : 0.0F, delta / 0.18F);
      this.press = approach(this.press, this.held ? 1.0F : 0.0F, delta / (this.held ? 0.05F : 0.12F));
   }

   public void bounds(float x, float y, float width, float height) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
   }

   public boolean contains(double mouseX, double mouseY) {
      return mouseX >= this.x && mouseX <= this.x + this.width && mouseY >= this.y && mouseY <= this.y + this.height;
   }

   public void render(float radius, float labelSize, float unit) {
      float x = this.x;
      float width = this.width;
      float height = this.height;
      float ease = easeOut(this.hover);
      float y = this.y - unit * ease * (1.0F - this.press);
      float shadowAlpha = (0.17F + 0.11F * ease) * (1.0F - this.press * 0.55F);
      SkijaRenderer.globalAlpha(shadowAlpha / 0.49019608F);
      SkijaRenderer.dropShadow(x, y + unit * (10.0F + 2.0F * ease), width, height, unit * (14.0F + 2.0F * ease), 0.0F, radius);
      SkijaRenderer.globalAlpha(1.0F);
      int fill = blend(blend(-786752224, -349557455, ease), -267119078, this.press);
      SkijaRenderer.rect(x, y, width, height, fill, radius);
      SkijaRenderer.rect(x + radius, y + unit, width - radius * 2.0F, unit, blend(117440511, 234881023, ease), unit * 0.5F);
      SkijaRenderer.hollowRect(x + unit * 0.5F, y + unit * 0.5F, width - unit, height - unit, unit, blend(536870911, 956301311, ease), radius - unit * 0.5F);
      float textWidth = MenuText.width(this.label, labelSize);
      SkijaRenderer.textFace(this.label, x + (width - textWidth) * 0.5F, MenuText.centredY(y, height, labelSize), labelSize, -1250070, MenuText.face());
   }

   private static float approach(float current, float target, float amount) {
      return current < target ? Math.min(current + amount, target) : Math.max(current - amount, target);
   }

   private static float easeOut(float value) {
      float inverse = 1.0F - value;
      return 1.0F - inverse * inverse * inverse;
   }

   private static int blend(int start, int end, float factor) {
      float t = Math.max(0.0F, Math.min(1.0F, factor));
      int a = Math.round((start >>> 24 & 0xFF) + ((end >>> 24 & 0xFF) - (start >>> 24 & 0xFF)) * t);
      int r = Math.round((start >>> 16 & 0xFF) + ((end >>> 16 & 0xFF) - (start >>> 16 & 0xFF)) * t);
      int g = Math.round((start >>> 8 & 0xFF) + ((end >>> 8 & 0xFF) - (start >>> 8 & 0xFF)) * t);
      int b = Math.round((start & 0xFF) + ((end & 0xFF) - (start & 0xFF)) * t);
      return a << 24 | r << 16 | g << 8 | b;
   }
}
