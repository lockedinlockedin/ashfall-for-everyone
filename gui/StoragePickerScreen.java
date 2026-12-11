package com.notmeower.client.gui;

import com.notmeower.client.impl.hollows.DivanStash;
import com.notmeower.client.impl.hollows.DivanStash.Page;
import com.notmeower.client.impl.modules.mining.AutoNucleusModule;
import com.notmeower.client.impl.modules.render.CustomInventoryModule;
import com.notmeower.client.impl.modules.render.CustomInventoryModule$Hue;
import com.notmeower.client.impl.modules.render.CustomInventoryModule$Palette;
import com.notmeower.client.impl.modules.render.CustomInventoryModule.Style;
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
public class StoragePickerScreen extends SkijaScreen {
   private static final float TILE = 24.0F;
   private static final float GAP = 4.0F;
   private static final float PAD = 12.0F;
   private static final float TITLE_SIZE = 11.0F;
   private static final float TEXT_SIZE = 8.5F;
   private static final float CAPTION_SIZE = 8.0F;
   private final boolean[] ender;
   private final boolean[] backpacks;
   private final List<Page> assigned;
   private final Screen parent;

   public StoragePickerScreen(boolean[] ender, boolean[] backpacks, Screen parent) {
      super("Divan Tool Storage");
      this.parent = parent;
      this.ender = ender;
      this.backpacks = backpacks;
      this.assigned = new ArrayList(DivanStash.parse(AutoNucleusModule.divanPages()));
   }

   private float panelWidth() {
      return 272.0F;
   }

   private float panelHeight() {
      return 171.0F;
   }

   private float panelX() {
      return Math.round((this.width - this.panelWidth()) / 2.0F);
   }

   private float panelY() {
      return Math.round((this.height - this.panelHeight()) / 2.0F);
   }

   private float enderRowY() {
      return this.panelY() + 12.0F + 11.0F + 6.0F + 8.0F + 10.0F + 8.0F + 5.0F;
   }

   private float backpackRowY() {
      return this.enderRowY() + 24.0F + 10.0F + 8.0F + 5.0F;
   }

   private Page at(double mx, double my) {
      float left = this.panelX() + 12.0F;

      for (int i = 0; i < 9; i++) {
         if (inside(mx, my, left + i * 28.0F, this.enderRowY())) {
            return new Page(true, i + 1);
         }
      }

      for (int ix = 0; ix < 18; ix++) {
         float x = left + ix % 9 * 28.0F;
         float y = this.backpackRowY() + ix / 9 * 28.0F;
         if (inside(mx, my, x, y)) {
            return new Page(false, ix + 1);
         }
      }

      return null;
   }

   private static boolean inside(double mx, double my, float x, float y) {
      return mx >= x && mx < x + 24.0F && my >= y && my < y + 24.0F;
   }

   private boolean exists(Page page) {
      boolean[] flags = page.enderChest() ? this.ender : this.backpacks;
      return page.number() - 1 < flags.length && flags[page.number() - 1];
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float delta) {
      Style style = CustomInventoryModule.style();
      CustomInventoryModule$Palette palette = style.palette();
      float x = this.panelX();
      float y = this.panelY();
      float w = this.panelWidth();
      float h = this.panelHeight();
      float radius = Math.min(style.radius(), h * 0.5F);
      if (palette.get(CustomInventoryModule$Hue.DIM) >>> 24 != 0) {
         SkijaRenderer.rect(0.0F, 0.0F, this.width, this.height, palette.get(CustomInventoryModule$Hue.DIM));
      }

      if (style.shadow()) {
         SkijaRenderer.borderShadow(x, y, w, h, 14.0F, 1.0F, radius, palette.get(CustomInventoryModule$Hue.SHADOW));
      }

      SkijaRenderer.rect(x, y, w, h, palette.get(CustomInventoryModule$Hue.PANEL), radius);
      if (style.style().equals("Gradient")) {
         SkijaRenderer.pushScissorRound(x, y, w, h, radius);
         SkijaRenderer.linearGradient(
            x,
            y,
            w,
            h,
            x,
            y,
            x + w * 0.6F,
            y + h,
            new int[]{palette.get(CustomInventoryModule$Hue.WASH_TOP), palette.get(CustomInventoryModule$Hue.WASH_BOTTOM)},
            null
         );
         SkijaRenderer.popScissor();
      }

      if (style.border()) {
         SkijaRenderer.hollowRect(x, y, w, h, 1.0F, palette.get(CustomInventoryModule$Hue.PANEL_BORDER), radius);
      }

      float textY = y + 12.0F;
      SkijaRenderer.textBold("Divan Tool Storage", x + 12.0F, textY, 11.0F, palette.get(CustomInventoryModule$Hue.TITLE));
      textY += 17.0F;
      SkijaRenderer.text(
         "Click a page to take Scavenged tools from it. Click again to remove it.", x + 12.0F, textY, 8.0F, palette.get(CustomInventoryModule$Hue.CAPTION)
      );
      Page hovered = this.at(mouseX, mouseY);
      float left = x + 12.0F;
      SkijaRenderer.text("Ender Chest", left, this.enderRowY() - 8.0F - 5.0F, 8.0F, palette.get(CustomInventoryModule$Hue.CAPTION));

      for (int i = 0; i < 9; i++) {
         this.tile(style, new Page(true, i + 1), left + i * 28.0F, this.enderRowY(), hovered);
      }

      SkijaRenderer.text("Backpacks", left, this.backpackRowY() - 8.0F - 5.0F, 8.0F, palette.get(CustomInventoryModule$Hue.CAPTION));

      for (int i = 0; i < 18; i++) {
         this.tile(style, new Page(false, i + 1), left + i % 9 * 28.0F, this.backpackRowY() + i / 9 * 28.0F, hovered);
      }
   }

   private void tile(Style style, Page page, float x, float y, Page hovered) {
      CustomInventoryModule$Palette palette = style.palette();
      boolean real = this.exists(page);
      int order = this.assigned.indexOf(page);
      boolean on = order >= 0;
      boolean hover = real && page.equals(hovered);
      float r = style.slotRadius();
      int fill = hover ? palette.get(CustomInventoryModule$Hue.HOVER_FILL) : palette.get(CustomInventoryModule$Hue.SLOT);
      if (!real) {
         fill = alpha(fill, 0.35F);
      }

      SkijaRenderer.rect(x, y, 24.0F, 24.0F, fill, r);
      if (on) {
         SkijaRenderer.rect(x, y, 24.0F, 24.0F, alpha(palette.get(CustomInventoryModule$Hue.ACCENT), 0.28F), r);
      }

      int edge = on
         ? palette.get(CustomInventoryModule$Hue.ACCENT)
         : (hover ? palette.get(CustomInventoryModule$Hue.HOVER) : palette.get(CustomInventoryModule$Hue.SLOT_BORDER));
      if (style.slotBorder() || on || hover) {
         SkijaRenderer.hollowRect(x, y, 24.0F, 24.0F, on ? 1.5F : 1.0F, real ? edge : alpha(edge, 0.35F), r);
      }

      String label = Integer.toString(page.number());
      int colour = real
         ? (on ? palette.get(CustomInventoryModule$Hue.TITLE) : palette.get(CustomInventoryModule$Hue.BUTTON_TEXT))
         : alpha(palette.get(CustomInventoryModule$Hue.CAPTION), 0.45F);
      SkijaRenderer.text(label, x + (24.0F - SkijaRenderer.textWidth(label, 8.5F)) / 2.0F, y + 7.75F - 1.0F, 8.5F, colour);
      if (on) {
         String nth = Integer.toString(order + 1);
         SkijaRenderer.text(nth, x + 24.0F - SkijaRenderer.textWidth(nth, 6.0F) - 2.0F, y + 1.5F, 6.0F, palette.get(CustomInventoryModule$Hue.ACCENT));
      }
   }

   private static int alpha(int argb, float factor) {
      int a = Math.round((argb >>> 24 & 0xFF) * factor);
      return argb & 16777215 | a << 24;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      Page page = this.at(event.x(), event.y());
      if (page != null && this.exists(page)) {
         if (!this.assigned.remove(page)) {
            this.assigned.add(page);
         }

         AutoNucleusModule.setDivanPages(DivanStash.format(this.assigned));
         return true;
      } else {
         return super.mouseClicked(event, doubled);
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 256) {
         this.onClose();
         return true;
      } else {
         return super.keyPressed(event);
      }
   }

   public void onClose() {
      Minecraft.getInstance().setScreen(this.parent);
   }
}
