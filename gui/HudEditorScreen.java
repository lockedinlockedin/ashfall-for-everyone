package com.notmeower.client.gui;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.modules.Module;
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
public class HudEditorScreen extends SkijaScreen {
   private static final float SNAP = 5.0F;
   private static final float NUDGE = 1.0F;
   private static final float NUDGE_FAST = 10.0F;
   private static final float GHOST = 0.3F;
   private static final float LIST_X = 10.0F;
   private static final float LIST_TOP = 40.0F;
   private static final float LIST_W = 168.0F;
   private static final float ROW_H = 17.0F;
   private static final float HEADER_H = 22.0F;
   private static final float DOT_LANE = 22.0F;
   private HudElementModule dragging;
   private float grabOffsetX;
   private float grabOffsetY;
   private HudElementModule selected;
   private float guideX = Float.NaN;
   private float guideY = Float.NaN;
   private boolean listOpen = true;
   private final Screen parent;
   private final List<HudElementModule> elements = collect();
   private float listScroll;

   public HudEditorScreen() {
      this(null);
   }

   public HudEditorScreen(Screen parent) {
      super("HUD Editor");
      this.parent = parent;
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   private static List<HudElementModule> collect() {
      List<HudElementModule> out = new ArrayList();

      for (Module module : AshFallClient.modules.getModules()) {
         if (module instanceof HudElementModule element) {
            out.add(element);
         }
      }

      return out;
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float delta) {
      SkijaRenderer.rect(0.0F, 0.0F, this.width, this.height, -1945827829);
      String hint = "Drag to move  ·  double-click toggles  ·  wheel resizes (Shift: fine)  ·  arrows nudge  ·  right-click resets  ·  Tab hides list  ·  ESC done";
      float hintWidth = SkijaRenderer.textWidth(hint, 9.0F);
      SkijaRenderer.rect((this.width - hintWidth) / 2.0F - 8.0F, 10.0F, hintWidth + 16.0F, 20.0F, -804254446, 5.0F);
      SkijaRenderer.text(hint, (this.width - hintWidth) / 2.0F, 16.0F, 9.0F, -9078388);
      if (this.elements.isEmpty()) {
         String empty = "This build has no HUD widgets.";
         SkijaRenderer.text(empty, (this.width - SkijaRenderer.textWidth(empty, 10.0F)) / 2.0F, this.height / 2.0F, 10.0F, -11907751);
      } else {
         for (HudElementModule element : this.elements) {
            boolean on = element.isEnabled();
            if (!on) {
               SkijaRenderer.globalAlpha(0.3F);
            }

            element.renderHud();
            if (!on) {
               SkijaRenderer.globalAlpha(1.0F);
            }

            float x = element.x();
            float y = element.y();
            float w = Math.max(12.0F, element.width());
            float h = Math.max(12.0F, element.height());
            boolean hovered = !this.overList(mouseX, mouseY) && mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
            boolean active = element == this.dragging || element == this.selected;
            int accent = active ? -7240487 : (hovered ? -1447443 : -14473934);
            SkijaRenderer.hollowRect(x - 1.0F, y - 1.0F, w + 2.0F, h + 2.0F, 1.0F, accent, 3.0F);
            if (hovered || active) {
               String label = element.getName() + (on ? "" : "  (off)");
               float labelWidth = SkijaRenderer.textWidth(label, 8.0F);
               SkijaRenderer.rect(x - 1.0F, y - 13.0F, labelWidth + 8.0F, 12.0F, -535818990, 3.0F);
               SkijaRenderer.text(label, x + 3.0F, y - 11.0F, 8.0F, accent);
            }
         }

         if (this.dragging != null) {
            this.drawGuides();
         }

         HudElementModule readout = this.dragging != null ? this.dragging : this.selected;
         if (readout != null) {
            this.drawReadout(readout);
         }

         if (this.listOpen) {
            this.drawList(mouseX, mouseY);
         }
      }
   }

   private void drawGuides() {
      if (!Float.isNaN(this.guideX)) {
         SkijaRenderer.rect(this.guideX, 0.0F, 1.0F, this.height, -7240487);
      }

      if (!Float.isNaN(this.guideY)) {
         SkijaRenderer.rect(0.0F, this.guideY, this.width, 1.0F, -7240487);
      }
   }

   private void drawReadout(HudElementModule element) {
      String text = Math.round(element.x()) + ", " + Math.round(element.y()) + "   " + element.scaleLabel();
      float w = SkijaRenderer.textWidth(text, 8.0F);
      float x = Math.max(4.0F, Math.min(this.width - w - 10.0F, element.x()));
      float below = element.y() + Math.max(12.0F, element.height()) + 4.0F;
      float y = below + 12.0F > this.height ? element.y() - 16.0F : below;
      SkijaRenderer.rect(x - 4.0F, y - 2.0F, w + 8.0F, 12.0F, -535818990, 3.0F);
      SkijaRenderer.text(text, x, y, 8.0F, -9078388);
   }

   private float rowsTop() {
      return 62.0F;
   }

   private float rowsViewH() {
      float room = Math.max(17.0F, this.height - this.rowsTop() - 6.0F - 8.0F);
      return Math.min(this.elements.size() * 17.0F, room);
   }

   private float maxListScroll() {
      return Math.max(0.0F, this.elements.size() * 17.0F - this.rowsViewH());
   }

   private float listHeight() {
      return 22.0F + this.rowsViewH() + 6.0F;
   }

   private boolean overList(double mouseX, double mouseY) {
      return this.listOpen && mouseX >= 10.0 && mouseX <= 178.0 && mouseY >= 40.0 && mouseY <= 40.0F + this.listHeight();
   }

   private HudElementModule rowAt(double mouseY) {
      if (!(mouseY < this.rowsTop()) && !(mouseY >= this.rowsTop() + this.rowsViewH())) {
         int index = (int)((mouseY - this.rowsTop() + this.listScroll) / 17.0);
         return index >= 0 && index < this.elements.size() ? (HudElementModule)this.elements.get(index) : null;
      } else {
         return null;
      }
   }

   private void drawList(double mouseX, double mouseY) {
      this.listScroll = Math.max(0.0F, Math.min(this.maxListScroll(), this.listScroll));
      float h = this.listHeight();
      float viewTop = this.rowsTop();
      float viewH = this.rowsViewH();
      SkijaRenderer.rect(10.0F, 40.0F, 168.0F, h, -99741930, 6.0F);
      SkijaRenderer.hollowRect(10.0F, 40.0F, 168.0F, h, 1.0F, -14013126, 6.0F);
      int onCount = 0;

      for (HudElementModule element : this.elements) {
         if (element.isEnabled()) {
            onCount++;
         }
      }

      SkijaRenderer.text("Widgets", 20.0F, 48.0F, 9.0F, -788994);
      String tally = onCount + " / " + this.elements.size() + " on";
      SkijaRenderer.text(tally, 168.0F - SkijaRenderer.textWidth(tally, 8.0F), 49.0F, 8.0F, -9078388);
      SkijaRenderer.pushScissor(10.0F, viewTop, 168.0F, viewH);

      for (int i = 0; i < this.elements.size(); i++) {
         HudElementModule elementx = (HudElementModule)this.elements.get(i);
         float rowY = viewTop + i * 17.0F - this.listScroll;
         if (!(rowY + 17.0F < viewTop) && !(rowY > viewTop + viewH)) {
            boolean on = elementx.isEnabled();
            boolean hovered = mouseX >= 10.0 && mouseX <= 178.0 && mouseY >= rowY && mouseY < rowY + 17.0F && mouseY >= viewTop && mouseY < viewTop + viewH;
            if (elementx == this.selected) {
               SkijaRenderer.rect(12.0F, rowY, 164.0F, 17.0F, 865174745, 3.0F);
            } else if (hovered) {
               SkijaRenderer.rect(12.0F, rowY, 164.0F, 17.0F, 419430399, 3.0F);
            }

            float dotX = 22.0F;
            float dotY = rowY + 8.5F;
            if (on) {
               SkijaRenderer.rect(dotX - 3.0F, dotY - 3.0F, 6.0F, 6.0F, -7240487, 3.0F);
            } else {
               SkijaRenderer.hollowRect(dotX - 3.0F, dotY - 3.0F, 6.0F, 6.0F, 1.0F, -11907751, 3.0F);
            }

            int nameColor = elementx == this.selected ? -5002776 : (on ? -788994 : -9078388);
            SkijaRenderer.text(elementx.getName(), 32.0F, rowY + 5.0F, 9.0F, nameColor);
            String pct = elementx.scaleLabel();
            SkijaRenderer.text(pct, 170.0F - SkijaRenderer.textWidth(pct, 8.0F), rowY + 5.5F, 8.0F, -11907751);
         }
      }

      SkijaRenderer.popScissor();
      float max = this.maxListScroll();
      if (max > 0.0F) {
         float content = this.elements.size() * 17.0F;
         float thumbH = Math.max(12.0F, viewH * viewH / content);
         float thumbY = viewTop + (viewH - thumbH) * (this.listScroll / max);
         SkijaRenderer.rect(174.0F, thumbY, 2.0F, thumbH, -11907751, 1.0F);
      }
   }

   private HudElementModule at(double mouseX, double mouseY) {
      if (this.overList(mouseX, mouseY)) {
         return null;
      } else {
         for (int i = this.elements.size() - 1; i >= 0; i--) {
            HudElementModule element = (HudElementModule)this.elements.get(i);
            float x = element.x();
            float y = element.y();
            float w = Math.max(12.0F, element.width());
            float h = Math.max(12.0F, element.height());
            if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h) {
               return element;
            }
         }

         return null;
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      double mx = event.x();
      double my = event.y();
      if (this.overList(mx, my)) {
         return this.listClick(mx, my, event.button());
      } else {
         HudElementModule element = this.at(mx, my);
         if (element == null) {
            this.selected = null;
            return false;
         } else if (event.button() == 1) {
            element.resetPosition();
            element.resetScale();
            this.selected = element;
            AshFallClient.config.save();
            return true;
         } else if (event.button() != 0) {
            return false;
         } else {
            this.selected = element;
            if (doubled) {
               element.toggle();
               this.dragging = null;
               return true;
            } else {
               this.dragging = element;
               this.grabOffsetX = (float)mx - element.x();
               this.grabOffsetY = (float)my - element.y();
               return true;
            }
         }
      }
   }

   private boolean listClick(double mouseX, double mouseY, int button) {
      HudElementModule element = this.rowAt(mouseY);
      if (element == null) {
         return true;
      } else {
         this.selected = element;
         if (button == 1) {
            element.resetPosition();
            element.resetScale();
            AshFallClient.config.save();
            return true;
         } else {
            if (button == 0 && mouseX <= 32.0) {
               element.toggle();
            }

            return true;
         }
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (this.dragging == null) {
         return false;
      } else {
         float newX = (float)event.x() - this.grabOffsetX;
         float newY = (float)event.y() - this.grabOffsetY;
         this.guideX = Float.NaN;
         this.guideY = Float.NaN;
         if (!Minecraft.getInstance().hasShiftDown()) {
            float w = Math.max(12.0F, this.dragging.width());
            float h = Math.max(12.0F, this.dragging.height());
            newX = this.snapAxis(newX, w, true);
            newY = this.snapAxis(newY, h, false);
         }

         this.dragging.moveTo(newX, newY);
         return true;
      }
   }

   private float snapAxis(float value, float size, boolean horizontal) {
      float screen = horizontal ? this.width : this.height;
      List<Float> lines = new ArrayList();
      lines.add(0.0F);
      lines.add(screen * 0.5F);
      lines.add(screen);
      float slack = this.dragging.edgeSlack();
      lines.add(-slack);
      lines.add(screen + slack);

      for (HudElementModule other : this.elements) {
         if (other != this.dragging) {
            float start = horizontal ? other.x() : other.y();
            float extent = Math.max(12.0F, horizontal ? other.width() : other.height());
            lines.add(start);
            lines.add(start + extent * 0.5F);
            lines.add(start + extent);
         }
      }

      float best = value;
      float bestGap = 5.0F;
      float caught = Float.NaN;

      for (float line : lines) {
         for (float offset : new float[]{0.0F, size * 0.5F, size}) {
            float gap = Math.abs(value + offset - line);
            if (gap < bestGap) {
               bestGap = gap;
               best = line - offset;
               caught = line;
            }
         }
      }

      if (horizontal) {
         this.guideX = caught;
      } else {
         this.guideY = caught;
      }

      return best;
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.dragging == null) {
         return false;
      } else {
         this.dragging = null;
         this.guideX = Float.NaN;
         this.guideY = Float.NaN;
         AshFallClient.config.save();
         return true;
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
      if (dy == 0.0) {
         return false;
      } else if (this.overList(mouseX, mouseY) && this.maxListScroll() > 0.0F) {
         this.listScroll = Math.max(0.0F, Math.min(this.maxListScroll(), this.listScroll - (float)dy * 17.0F * 2.0F));
         return true;
      } else {
         HudElementModule element = this.overList(mouseX, mouseY) ? this.rowAt(mouseY) : this.at(mouseX, mouseY);
         if (element == null) {
            return false;
         } else {
            this.selected = element;
            element.scaleBy((int)Math.signum(dy), Minecraft.getInstance().hasShiftDown());
            AshFallClient.config.save();
            return true;
         }
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 256) {
         this.onClose();
         return true;
      } else if (event.key() == 258) {
         this.listOpen = !this.listOpen;
         return true;
      } else if (this.selected == null) {
         return super.keyPressed(event);
      } else if (event.key() == 69) {
         this.selected.toggle();
         return true;
      } else {
         float step = Minecraft.getInstance().hasShiftDown() ? 10.0F : 1.0F;
         float dx = 0.0F;
         float dy = 0.0F;
         switch (event.key()) {
            case 262:
               dx = step;
               break;
            case 263:
               dx = -step;
               break;
            case 264:
               dy = step;
               break;
            case 265:
               dy = -step;
               break;
            default:
               return super.keyPressed(event);
         }

         this.selected.moveTo(this.selected.x() + dx, this.selected.y() + dy);
         AshFallClient.config.save();
         return true;
      }
   }

   public void onClose() {
      AshFallClient.config.save();
      if (this.parent != null) {
         Minecraft.getInstance().setScreen(this.parent);
      } else {
         super.onClose();
      }
   }
}
