package com.notmeower.client.api.modules;

import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;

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
public abstract class HudElementModule extends Module {
   protected final NumberSetting posX;
   protected final NumberSetting posY;
   protected final NumberSetting scale = this.register(
      new NumberSetting("Scale", 100.0, 5.0, 200.0, 5.0, "%").describe("How big this widget is drawn, as a percentage of its normal size.")
   );
   protected final BooleanSetting hideInMenus = this.register(
      new BooleanSetting("Hide In Menus", true)
         .describe("Hides this widget while an inventory, a chest or any other menu is open. It stays up while you type in chat.")
   );
   private float lastWidth;
   private float lastHeight;
   private long lastMs = System.currentTimeMillis();
   private boolean drawFailed;
   private static final float EDGE_SLACK = 6.0F;
   private static final double MIN_POS = -12.0;
   private float drawScale = 1.0F;

   protected HudElementModule(String name, String description, Category category, int key, int defaultX, int defaultY) {
      this(name, description, category, key, true, true, defaultX, defaultY);
   }

   protected HudElementModule(String name, String description, Category category, int key, int defaultX, int defaultY, String... legacyNames) {
      this(name, description, category, key, true, true, defaultX, defaultY, legacyNames);
   }

   protected HudElementModule(
      String name,
      String description,
      Category category,
      int key,
      boolean listed,
      boolean arrayListByDefault,
      int defaultX,
      int defaultY,
      String... legacyNames
   ) {
      super(name, description, category, key, listed, arrayListByDefault, legacyNames);
      this.posX = this.register(new NumberSetting("HUD X", defaultX, -12.0, 3840.0, 1.0));
      this.posY = this.register(new NumberSetting("HUD Y", defaultY, -12.0, 2160.0, 1.0));
      this.posX.visibleWhen(() -> false);
      this.posY.visibleWhen(() -> false);
   }

   public float edgeSlack() {
      return 6.0F * this.scaleFactor();
   }

   protected abstract void drawLocal(float[] var1);

   public boolean visibleNow() {
      Screen screen = Minecraft.getInstance().screen;
      return !this.hideInMenus.get() || screen == null || screen instanceof ChatScreen;
   }

   public boolean drawsWhileOff() {
      return false;
   }

   public final void renderHud() {
      float factor = this.scaleFactor();
      this.drawScale = factor;
      float[] size = new float[]{0.0F, 0.0F};
      SkijaRenderer.save();

      try {
         SkijaRenderer.translate(this.x(), this.y());
         SkijaRenderer.scale(factor, factor);
         this.drawLocal(size);
         this.lastWidth = size[0] * factor;
         this.lastHeight = size[1] * factor;
      } catch (LinkageError | RuntimeException var7) {
         if (!this.drawFailed) {
            this.drawFailed = true;
            Logger.error("hud element failed to draw, module=" + this.name() + ", error=" + var7);
            Toasts.error(this.name(), "This HUD widget stopped drawing. See the log.");
         }
      } finally {
         SkijaRenderer.restore();
      }
   }

   protected final float drawScale() {
      return this.drawScale;
   }

   protected float scaleFactor() {
      return SkijaRenderer.snapScale((float)this.scale.get() / 100.0F);
   }

   protected float delta() {
      long now = System.currentTimeMillis();
      float seconds = (float)(now - this.lastMs) / 1000.0F;
      this.lastMs = now;
      return Math.min(0.1F, Math.max(1.0E-4F, seconds));
   }

   public float x() {
      int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
      float slack = this.edgeSlack();
      return onPixelGrid(Math.max(-slack, Math.min(screenWidth - Math.max(6.0F, this.lastWidth) + slack, (float)this.posX.get())));
   }

   public float y() {
      int screenHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
      float slack = this.edgeSlack();
      return onPixelGrid(Math.max(-slack, Math.min(screenHeight - Math.max(6.0F, this.lastHeight) + slack, (float)this.posY.get())));
   }

   private static float onPixelGrid(float gui) {
      float ratio = SkijaRenderer.overlayPixelRatio();
      return ratio > 0.0F ? Math.round(gui * ratio) / ratio : gui;
   }

   public void moveTo(float newX, float newY) {
      this.posX.setSilently(Math.round(newX));
      this.posY.setSilently(Math.round(newY));
   }

   public void resetPosition() {
      this.posX.reset();
      this.posY.reset();
   }

   public void scaleBy(int steps, boolean fine) {
      if (fine) {
         this.scale.setValue(this.scale.get() + steps);
      } else {
         this.scale.set(this.scale.get() + steps * this.scale.getStep());
      }
   }

   public void resetScale() {
      this.scale.reset();
   }

   public String scaleLabel() {
      return this.scale.display();
   }

   public float width() {
      return this.lastWidth;
   }

   public float height() {
      return this.lastHeight;
   }
}
