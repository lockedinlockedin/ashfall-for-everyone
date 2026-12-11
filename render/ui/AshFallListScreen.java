package com.notmeower.client.render.ui;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import com.notmeower.client.render.ui.AshFallListScreen.Footer;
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
public abstract class AshFallListScreen extends SkijaScreen {
   protected static final float ROW_H = 46.0F;
   protected static final float ROW_GAP = 6.0F;
   private static final float FOOTER_H = 52.0F;
   protected final Screen parent;
   protected int selected = -1;
   protected float scroll;
   private float listX;
   private float listY;
   private float listW;
   private float listH;
   private float maxScroll;
   private final List<float[]> rowHits = new ArrayList();
   private final List<Object[]> buttonHits = new ArrayList();

   protected AshFallListScreen(String name, Screen parent) {
      super(name);
      this.parent = parent;
   }

   protected abstract String kicker();

   protected abstract String title();

   protected abstract String subtitle();

   protected abstract int rowCount();

   protected abstract void drawRow(int var1, float var2, float var3, float var4, float var5, boolean var6, boolean var7);

   protected abstract String emptyMessage();

   protected abstract List<Footer> footer();

   protected abstract void onActivate(int var1);

   protected Screen vanillaEquivalent() {
      return null;
   }

   protected BooleanSetting customToggle() {
      return null;
   }

   protected final void rowButton(float x, float y, float width, float height, Runnable action) {
      this.buttonHits.add(new Object[]{x, y, width, height, action});
   }

   protected final boolean hovering(double mouseX, double mouseY, float x, float y, float width, float height) {
      return inside(mouseX, mouseY, x, y, width, height);
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float deltaTicks) {
      this.rowHits.clear();
      this.buttonHits.clear();
      MenuPalette.backdrop(this.width, this.height);
      float margin = Math.max(14.0F, Math.min(34.0F, Math.min(this.width, this.height) * 0.055F));
      float shellW = Math.min(this.width - margin * 2.0F, 1010.0F);
      float shellH = Math.min(this.height - margin * 2.0F, 620.0F);
      float shellX = (this.width - shellW) * 0.5F;
      float shellY = (this.height - shellH) * 0.5F;
      SkijaRenderer.dropShadow(shellX, shellY, shellW, shellH, 30.0F, 1.0F, 18.0F);
      SkijaRenderer.rect(shellX, shellY, shellW, shellH, -99741930, 18.0F);
      SkijaRenderer.hollowRect(shellX, shellY, shellW, shellH, 0.8F, -14013126, 18.0F);
      float contentX = shellX + 25.0F;
      float contentW = shellW - 50.0F;
      SkijaRenderer.text(this.kicker(), contentX, shellY + 26.0F, 7.5F, -5002776);
      SkijaRenderer.textBold(this.title(), contentX, shellY + 42.0F, 20.0F, -788994);
      SkijaRenderer.text(this.subtitle(), contentX, shellY + 72.0F, 8.0F, -7630944);
      this.drawVanillaEscape(shellX + shellW - 25.0F, shellY + 12.0F, mouseX, mouseY);
      this.drawBack(shellX + shellW - 25.0F - 62.0F, shellY + 36.0F, mouseX, mouseY);
      SkijaRenderer.rect(contentX, shellY + 92.0F, contentW, 1.0F, -2145180366);
      this.listX = contentX;
      this.listY = shellY + 104.0F;
      this.listW = contentW;
      this.listH = shellY + shellH - 52.0F - 14.0F - this.listY;
      int count = this.rowCount();
      this.maxScroll = Math.max(0.0F, count * 52.0F - 6.0F - this.listH);
      this.scroll = Math.max(0.0F, Math.min(this.maxScroll, this.scroll));
      SkijaRenderer.rect(this.listX, this.listY, this.listW, this.listH, -15723744, 12.0F);
      SkijaRenderer.hollowRect(this.listX, this.listY, this.listW, this.listH, 0.7F, -2145180366, 12.0F);
      if (count == 0) {
         String message = this.emptyMessage();
         SkijaRenderer.text(
            message, this.listX + (this.listW - SkijaRenderer.textWidth(message, 8.5F)) * 0.5F, this.listY + this.listH * 0.5F - 4.0F, 8.5F, -11907751
         );
      } else {
         SkijaRenderer.pushScissor(this.listX + 1.0F, this.listY + 1.0F, this.listW - 2.0F, this.listH - 2.0F);

         for (int index = 0; index < count; index++) {
            float rowY = this.listY + 8.0F + index * 52.0F - this.scroll;
            if (!(rowY + 46.0F < this.listY) && !(rowY > this.listY + this.listH)) {
               float rowX = this.listX + 8.0F;
               float rowW = this.listW - 16.0F;
               boolean hovered = mouseX >= rowX
                  && mouseX <= rowX + rowW
                  && mouseY >= Math.max(rowY, this.listY)
                  && mouseY <= Math.min(rowY + 46.0F, this.listY + this.listH);
               this.drawRow(index, rowX, rowY, rowW, 46.0F, hovered, index == this.selected);
               this.rowHits.add(new float[]{rowX, rowY, rowW, 46.0F, index});
            }
         }

         SkijaRenderer.popScissor();
         if (this.maxScroll > 0.0F) {
            float thumbH = Math.max(24.0F, this.listH * this.listH / (this.listH + this.maxScroll));
            float thumbY = this.listY + this.scroll / this.maxScroll * (this.listH - thumbH);
            SkijaRenderer.rect(this.listX + this.listW - 5.0F, thumbY, 3.0F, thumbH, 1089730046, 1.5F);
         }
      }

      float buttonY = shellY + shellH - 52.0F + 12.0F;
      float bx = contentX;

      for (Footer entry : this.footer()) {
         float bw = SkijaRenderer.textWidthBold(entry.label(), 8.0F) + 30.0F;
         this.drawButton(bx, buttonY, bw, 28.0F, entry, mouseX, mouseY);
         bx += bw + 7.0F;
      }
   }

   private void drawVanillaEscape(float right, float y, double mouseX, double mouseY) {
      Screen vanilla = this.vanillaEquivalent();
      BooleanSetting toggle = this.customToggle();
      if (vanilla != null && toggle != null) {
         String label = "USE VANILLA";
         float w = SkijaRenderer.textWidthBold(label, 6.0F) + 20.0F;
         float h = 18.0F;
         float x = right - w;
         boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
         SkijaRenderer.rect(x, y, w, h, hovered ? -14999760 : 0, 9.0F);
         SkijaRenderer.hollowRect(x, y, w, h, 0.7F, hovered ? -7240487 : -14473415, 9.0F);
         SkijaRenderer.textBold(label, x + 10.0F, y + 6.0F, 6.0F, hovered ? -788994 : -9078388);
         this.buttonHits.add(new Object[]{x, y, w, h, (Runnable)() -> {
            toggle.setValue(false);
            AshFallClient.config.save();
            Minecraft.getInstance().setScreen(vanilla);
         }});
      }
   }

   private void drawBack(float x, float y, double mouseX, double mouseY) {
      boolean hovered = mouseX >= x && mouseX <= x + 62.0F && mouseY >= y && mouseY <= y + 26.0F;
      SkijaRenderer.rect(x, y, 62.0F, 26.0F, hovered ? -14999760 : -15460570, 8.0F);
      SkijaRenderer.hollowRect(x, y, 62.0F, 26.0F, 0.7F, hovered ? -7240487 : -14473415, 8.0F);
      MenuPalette.chevron(x + 17.0F, y + 13.0F, 8.0F, 1.5F, hovered ? -788994 : -7630944, true);
      SkijaRenderer.textBold("BACK", x + 26.0F, y + 9.0F, 6.5F, hovered ? -788994 : -7630944);
      this.buttonHits.add(new Object[]{x, y, 62.0F, 26.0F, this::onClose});
   }

   private void drawButton(float x, float y, float width, float height, Footer entry, double mouseX, double mouseY) {
      boolean live = entry.enabled();
      boolean hovered = live && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
      int fill = !live ? -15394780 : (entry.primary() ? (hovered ? -7240487 : -11775081) : (hovered ? -14999760 : -15460570));
      SkijaRenderer.rect(x, y, width, height, fill, 8.0F);
      SkijaRenderer.hollowRect(x, y, width, height, 0.7F, !live ? -14473415 : (hovered ? -7240487 : -14473415), 8.0F);
      SkijaRenderer.textBold(
         entry.label(),
         x + (width - SkijaRenderer.textWidthBold(entry.label(), 8.0F)) * 0.5F,
         y + (height - 8.0F) * 0.5F,
         8.0F,
         !live ? -11907751 : (!entry.primary() && !hovered ? -7630944 : -788994)
      );
      if (live) {
         this.buttonHits.add(new Object[]{x, y, width, height, entry.action()});
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != 0) {
         return super.mouseClicked(event, doubleClick);
      } else {
         double mx = event.x();
         double my = event.y();

         for (int i = this.buttonHits.size() - 1; i >= 0; i--) {
            Object[] hit = (Object[])this.buttonHits.get(i);
            if (inside(mx, my, (Float)hit[0], (Float)hit[1], (Float)hit[2], (Float)hit[3])) {
               ((Runnable)hit[4]).run();
               return true;
            }
         }

         for (float[] hit : this.rowHits) {
            if (!(hit[1] < this.listY - 1.0F) && !(hit[1] + hit[3] > this.listY + this.listH + 1.0F) && inside(mx, my, hit[0], hit[1], hit[2], hit[3])) {
               int index = (int)hit[4];
               if (this.selected == index && doubleClick) {
                  this.onActivate(index);
               } else {
                  this.selected = index;
               }

               return true;
            }
         }

         return true;
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
      this.scroll = Math.max(0.0F, Math.min(this.maxScroll, this.scroll - (float)deltaY * 26.0F));
      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      switch (event.key()) {
         case 256:
            this.onClose();
            return true;
         case 257:
         case 335:
            if (this.selected >= 0 && this.selected < this.rowCount()) {
               this.onActivate(this.selected);
            }

            return true;
         case 264:
            if (this.rowCount() > 0) {
               this.selected = Math.min(this.rowCount() - 1, this.selected + 1);
            }

            return true;
         case 265:
            if (this.rowCount() > 0) {
               this.selected = Math.max(0, this.selected - 1);
            }

            return true;
         default:
            return super.keyPressed(event);
      }
   }

   public void onClose() {
      Minecraft.getInstance().setScreen(this.parent);
   }

   protected int rowAt(double mouseX, double mouseY) {
      for (float[] hit : this.rowHits) {
         if (!(hit[1] < this.listY - 1.0F) && !(hit[1] + hit[3] > this.listY + this.listH + 1.0F) && inside(mouseX, mouseY, hit[0], hit[1], hit[2], hit[3])) {
            return (int)hit[4];
         }
      }

      return -1;
   }

   protected float[] rowBox(int index) {
      for (float[] hit : this.rowHits) {
         if ((int)hit[4] == index) {
            return new float[]{hit[0], hit[1], hit[2], hit[3]};
         }
      }

      return null;
   }

   protected static boolean inside(double mouseX, double mouseY, float x, float y, float width, float height) {
      return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
   }
}
