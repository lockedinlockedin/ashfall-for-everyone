package com.notmeower.client.gui;

import com.notmeower.client.gui.InvMacroPanel.Hit;
import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.gui.ashfall.GuiLayout;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.gui.ashfall.Motion;
import com.notmeower.client.gui.ashfall.Motions;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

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
public abstract class InvMacroPanel extends SkijaScreen {
   protected final Screen parent;
   protected AshTheme theme = AshTheme.ASH;
   protected GuiLayout layout = GuiLayout.of(1920.0F, 1080.0F, 100.0);
   protected final Motions motions = new Motions();
   private final List<Hit> hits = new ArrayList();
   private float lift;

   protected InvMacroPanel(String name, Screen parent) {
      super(name);
      this.parent = parent;
   }

   protected abstract String title();

   protected abstract String motionKey();

   protected abstract void paint(double var1, double var3);

   protected void scrolled(double mouseX, double mouseY, double amount) {
   }

   protected boolean rightClicked(double mouseX, double mouseY) {
      return false;
   }

   protected void clickedNothing(double mouseX, double mouseY) {
   }

   protected void released(double mouseX, double mouseY) {
   }

   @Override
   public final void renderSkija(double mouseX, double mouseY, float deltaTicks) {
      if (ClickGuiModule.I != null) {
         this.hits.clear();
         boolean reduced = ClickGuiModule.I.reducedMotion.get();
         this.motions.beginFrame(reduced);
         this.theme = AshTheme.byLabel(ClickGuiModule.I.theme.get());
         this.layout = GuiLayout.of(this.width, this.height, ClickGuiModule.I.scale.get());
         Motion open = this.motions.of(this.motionKey() + ":open", 0.0F);
         open.to(1.0F, this.motions.ms(420.0F));
         this.lift = (1.0F - open.get()) * this.layout.px(14.0F);
         double hitY = mouseY - this.lift;
         GuiPaint.rect(0.0F, 0.0F, this.width, this.height, this.theme.scrim());
         SkijaRenderer.globalAlpha(open.get());
         SkijaRenderer.save();
         SkijaRenderer.translate(0.0F, this.lift);
         SkijaRenderer.dropShadow(
            this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.px(12.0F), 0.6F, this.layout.panelRadius
         );
         GuiPaint.round(this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.panelRadius, this.theme.panel());
         SkijaRenderer.pushScissorRound(this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.panelRadius);
         this.header();
         this.paint(mouseX, hitY);
         SkijaRenderer.popScissor();
         GuiPaint.border(
            this.layout.panelX,
            this.layout.panelY,
            this.layout.panelW,
            this.layout.panelH,
            this.layout.panelRadius,
            Math.max(1.0F, this.layout.unit),
            this.theme.panelBorder()
         );
         SkijaRenderer.restore();
         SkijaRenderer.globalAlpha(1.0F);
      }
   }

   private void header() {
      GuiPaint.text(this.title(), this.contentX(), this.titleTop(), this.titleSize(), this.theme.textBright());
      GuiPaint.hairline(this.layout.panelX, this.titleBottom(), this.layout.panelW, this.theme.hairline());
   }

   private float titleSize() {
      return this.layout.titleSize * 0.8F;
   }

   protected float titleTop() {
      return this.layout.panelY + this.px(20.0F);
   }

   protected float titleRowH() {
      return this.layout.fieldH * 0.86F;
   }

   protected float titleRowY() {
      return this.titleTop() + this.titleSize() * 0.5F - this.titleRowH() * 0.5F;
   }

   private float titleBottom() {
      return this.titleTop() + this.titleSize() + this.px(16.0F);
   }

   protected float contentX() {
      return this.layout.panelX + this.layout.px(24.0F);
   }

   protected float contentW() {
      return this.layout.panelW - this.layout.px(48.0F);
   }

   protected float headerBottom() {
      return this.titleBottom() + this.px(14.0F);
   }

   protected float contentBottom() {
      return this.layout.panelBottom() - this.layout.px(20.0F);
   }

   protected float px(float reference) {
      return this.layout.px(reference);
   }

   protected void hit(float x, float y, float w, float h, Runnable action) {
      this.hits.add(new Hit(x, y, w, h, action));
   }

   protected boolean hovering(double mouseX, double mouseY, float x, float y, float w, float h) {
      return GuiPaint.inside(mouseX, mouseY, x, y, w, h);
   }

   protected void button(double mouseX, double mouseY, float x, float y, float w, float h, String label, boolean primary, boolean enabled, Runnable action) {
      boolean hovered = enabled && this.hovering(mouseX, mouseY, x, y, w, h);
      float radius = Math.min(this.px(4.0F), h * 0.4F);
      int fill;
      int ink;
      if (!enabled) {
         fill = this.theme.field();
         ink = this.theme.textFaint();
      } else if (primary) {
         fill = hovered ? this.theme.accent() : this.theme.accent(0.85F);
         ink = this.theme.onAccent();
      } else {
         fill = hovered ? this.theme.fieldHover() : this.theme.field();
         ink = hovered ? this.theme.textBright() : this.theme.text();
      }

      GuiPaint.round(x, y, w, h, radius, fill);
      float size = this.layout.fieldSize;
      String shown = GuiPaint.fit(label, w - this.px(10.0F), size);
      GuiPaint.text(shown, x + (w - GuiPaint.width(shown, size)) * 0.5F, GuiPaint.centredY(y, h, size), size, ink);
      if (enabled) {
         this.hit(x, y, w, h, action);
      }
   }

   protected float link(double mouseX, double mouseY, float right, float centreY, String label, boolean danger, Runnable action) {
      float size = this.layout.descSize;
      float w = GuiPaint.width(label, size);
      float padX = this.px(5.0F);
      float boxH = size + this.px(10.0F);
      float x = right - w;
      float boxY = centreY - boxH * 0.5F;
      boolean hovered = this.hovering(mouseX, mouseY, x - padX, boxY, w + padX * 2.0F, boxH);
      int ink = hovered ? (danger ? this.theme.warn() : this.theme.textBright()) : this.theme.textMuted();
      GuiPaint.text(label, x, GuiPaint.centredY(boxY, boxH, size), size, ink);
      this.hit(x - padX, boxY, w + padX * 2.0F, boxH, action);
      return x;
   }

   protected void field(double mouseX, double mouseY, float x, float y, float w, float h, String text, String placeholder, boolean focused) {
      this.fieldBox(mouseX, mouseY, x, y, w, h, focused);
      float size = this.layout.fieldSize;
      boolean empty = text == null || text.isEmpty();
      String shown = empty && !focused ? placeholder : text + (focused ? caret() : "");
      GuiPaint.text(
         GuiPaint.fit(shown, w - this.px(16.0F), size),
         x + this.px(10.0F),
         GuiPaint.centredY(y, h, size),
         size,
         empty && !focused ? this.theme.textFaint() : this.theme.textBright()
      );
   }

   protected void fieldBox(double mouseX, double mouseY, float x, float y, float w, float h, boolean focused) {
      boolean hovered = this.hovering(mouseX, mouseY, x, y, w, h);
      float radius = Math.min(this.px(4.0F), h * 0.4F);
      GuiPaint.round(x, y, w, h, radius, !hovered && !focused ? this.theme.field() : this.theme.fieldHover());
      GuiPaint.border(x, y, w, h, radius, Math.max(1.0F, this.layout.unit), focused ? this.theme.fieldBorderActive() : this.theme.fieldBorder());
   }

   protected static String caret() {
      return System.currentTimeMillis() / 500L % 2L == 0L ? "|" : "";
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      double mouseX = event.x();
      double mouseY = event.y() - this.lift;
      if (event.button() != 1) {
         if (event.button() != 0) {
            return super.mouseClicked(event, doubled);
         } else {
            for (int i = this.hits.size() - 1; i >= 0; i--) {
               Hit box = (Hit)this.hits.get(i);
               if (GuiPaint.inside(mouseX, mouseY, box.x(), box.y(), box.w(), box.h())) {
                  box.action().run();
                  return true;
               }
            }

            this.clickedNothing(mouseX, mouseY);
            return true;
         }
      } else {
         return this.rightClicked(mouseX, mouseY) || super.mouseClicked(event, doubled);
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      this.released(event.x(), event.y() - this.lift);
      return true;
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
      this.scrolled(mouseX, mouseY - this.lift, deltaY);
      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 256) {
         this.onClose();
         return true;
      } else {
         return super.keyPressed(event);
      }
   }

   public boolean shouldCloseOnEsc() {
      return false;
   }

   public void onClose() {
      Minecraft.getInstance().setScreen(this.parent);
   }
}
