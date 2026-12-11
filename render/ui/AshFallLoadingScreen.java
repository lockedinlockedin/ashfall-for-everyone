package com.notmeower.client.render.ui;

import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.ui.menu.AshField;
import com.notmeower.client.render.ui.menu.MenuBackdrop;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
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
public final class AshFallLoadingScreen {
   private static final String LOGO = "assets/ashfall/textures/ashfall-logo.png";
   private static final float LOGO_TOP = 0.17F;
   private static final float LOGO_WIDTH = 230.0F;
   private static final float LOGO_ASPECT = 1.03F;
   private static final float LABEL_GAP = 25.0F;
   private static final float LABEL_SIZE = 19.0F;
   private static final int LABEL = -2631206;
   private static final int LABEL_SHADOW = -1946157056;
   private static final float BREATHE_SECONDS = 3.2F;
   private static final float PULSE_SECONDS = 2.2F;
   private static final AshField ASH = new AshField(18);
   private static long lastFrameNanos;
   private static float seconds;

   private AshFallLoadingScreen() {
   }

   public static void render(float width, float height) {
      if (!(width <= 0.0F) && !(height <= 0.0F)) {
         MenuLayout layout = MenuLayout.of(width, height);
         float delta = frameDelta();
         seconds += delta;
         MenuBackdrop.ground(layout);
         ASH.render(layout, delta);
         MenuBackdrop.veil(layout);
         float logoWidth = layout.px(230.0F);
         float logoHeight = logoWidth * 1.03F;
         float logoTop = height * 0.17F + breathe(layout);
         renderLogo(layout, (width - logoWidth) * 0.5F, logoTop, logoWidth, logoHeight);
         renderLabel(layout, width, logoTop + logoHeight + layout.px(25.0F));
      }
   }

   private static float breathe(MenuLayout layout) {
      float phase = 0.5F - 0.5F * (float)Math.cos(seconds * 2.0 * Math.PI / 3.2F);
      return -layout.px(2.0F) * phase;
   }

   private static void renderLogo(MenuLayout layout, float x, float y, float width, float height) {
      SkijaRenderer.globalAlpha(0.55F);
      SkijaRenderer.dropShadow(x + width * 0.16F, y + height * 0.5F, width * 0.68F, height * 0.42F, layout.px(22.0F), 0.0F, layout.px(18.0F));
      SkijaRenderer.globalAlpha(1.0F);
      SkijaRenderer.image("assets/ashfall/textures/ashfall-logo.png", x, y, width, height);
   }

   private static void renderLabel(MenuLayout layout, float screenWidth, float y) {
      String text = "Loading...";
      float size = MenuLayout.textStep(layout.px(19.0F));
      float tracking = size * 0.025F;
      float x = (screenWidth - MenuText.trackedWidth(text, size, tracking)) * 0.5F;
      float pulse = 0.68F + 0.32F * (0.5F - 0.5F * (float)Math.cos(seconds * 2.0 * Math.PI / 2.2F));
      SkijaRenderer.globalAlpha(pulse);
      MenuText.drawTracked(text, x, y + layout.px(2.0F), size, -1946157056, tracking);
      MenuText.drawTracked(text, x, y, size, -2631206, tracking);
      SkijaRenderer.globalAlpha(1.0F);
   }

   private static float frameDelta() {
      long now = System.nanoTime();
      if (lastFrameNanos == 0L) {
         lastFrameNanos = now;
      }

      float delta = Math.min((float)(now - lastFrameNanos) / 1.0E9F, 0.05F);
      lastFrameNanos = now;
      return delta;
   }
}
