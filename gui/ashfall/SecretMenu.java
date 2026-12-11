package com.notmeower.client.gui.ashfall;

import com.notmeower.client.impl.utils.Unlocks;
import com.notmeower.client.impl.utils.Unlocks$Unlock;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;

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
public final class SecretMenu {
   private static final int[] SEQUENCE = new int[]{265, 265, 264, 264, 263, 262, 263, 262, 66, 65};
   private static final String TRIBUTE = "This menu was added as a tribute to Skytils. Which was the goated mod of 1.8.9 which now seems to be dead/inactive.";
   private static final float WIDTH = 384.0F;
   private static final float PAD_X = 24.0F;
   private static final float PAD_Y = 22.0F;
   private static final float BUTTON_W = 84.0F;
   private static final float GAP = 10.0F;
   private static final int MAX = 32;
   private static final float ROW_GAP = 12.0F;
   private static final List<SecretMenu.Code> CODES = List.of(
      new SecretMenu.Code("skytils", "Skytils theme unlocked. Pick it on the Settings page.", Unlocks$Unlock.SKYTILS_THEME),
      new SecretMenu.Code("iddqd", "Degreelessness mode. Doom theme unlocked.", Unlocks$Unlock.DOOM_THEME),
      new SecretMenu.Code("smolplaya", "Smol Playa unlocked. Switch it on below.", Unlocks$Unlock.SMOL_PLAYA)
   );
   private boolean open;
   private int progress;
   private String entry = "";
   private String status = "";
   private boolean found;
   private long typedAt;

   public boolean isOpen() {
      return this.open;
   }

   public String entry() {
      return this.entry;
   }

   public void reset() {
      this.open = false;
      this.progress = 0;
      this.entry = "";
      this.status = "";
      this.found = false;
   }

   public boolean arm(int key) {
      if (key != SEQUENCE[this.progress]) {
         this.progress = key == SEQUENCE[0] ? 1 : 0;
         return false;
      } else {
         this.progress++;
         if (this.progress < SEQUENCE.length) {
            return key == 66;
         } else {
            this.progress = 0;
            this.open = true;
            this.entry = "";
            this.status = "";
            this.found = false;
            this.typedAt = System.currentTimeMillis();
            return true;
         }
      }
   }

   private static float width(GuiLayout layout) {
      return 384.0F * layout.unit;
   }

   private static float height(GuiLayout layout) {
      return 22.0F * layout.unit
         + layout.kickerSize
         + layout.kickerGap
         + layout.titleSize
         + layout.px(20.0F)
         + layout.fieldH
         + layout.px(9.0F)
         + layout.labelSize
         + layout.px(16.0F)
         + layout.px(14.0F)
         + layout.kickerSize
         + layout.px(9.0F)
         + foundHeight(layout)
         + layout.px(14.0F)
         + layout.px(14.0F)
         + tribute(layout).size() * layout.copyLine
         + layout.px(12.0F)
         + layout.labelSize
         + 22.0F * layout.unit;
   }

   private static float x(GuiLayout layout) {
      return layout.panelX + (layout.panelW - width(layout)) * 0.5F;
   }

   private static float y(GuiLayout layout) {
      return layout.panelY + (layout.panelH - height(layout)) * 0.5F;
   }

   private static float fieldTop(GuiLayout layout) {
      return y(layout) + 22.0F * layout.unit + layout.kickerSize + layout.kickerGap + layout.titleSize + layout.px(20.0F);
   }

   private static float fieldWidth(GuiLayout layout) {
      return width(layout) - 24.0F * layout.unit * 2.0F - 84.0F * layout.unit - 10.0F * layout.unit;
   }

   private static float buttonLeft(GuiLayout layout) {
      return x(layout) + width(layout) - 24.0F * layout.unit - 84.0F * layout.unit;
   }

   private static List<String> tribute(GuiLayout layout) {
      return GuiPaint.wrap(
         "This menu was added as a tribute to Skytils. Which was the goated mod of 1.8.9 which now seems to be dead/inactive.",
         width(layout) - 24.0F * layout.unit * 2.0F,
         layout.descSize,
         5
      );
   }

   private static float foundTop(GuiLayout layout) {
      return fieldTop(layout) + layout.fieldH + layout.px(9.0F) + layout.labelSize + layout.px(16.0F) + layout.px(14.0F) + layout.kickerSize + layout.px(9.0F);
   }

   private static float foundHeight(GuiLayout layout) {
      List<Unlocks$Unlock> found = Unlocks.found();
      if (found.isEmpty()) {
         return layout.labelSize;
      } else {
         float total = 0.0F;

         for (int i = 0; i < found.size(); i++) {
            total += (i > 0 ? layout.px(12.0F) : 0.0F) + rowHeight(layout, (Unlocks$Unlock)found.get(i));
         }

         return total;
      }
   }

   private static float rowHeight(GuiLayout layout, Unlocks$Unlock unlock) {
      return Math.max(layout.switchH, layout.labelSize + layout.px(3.0F) + noteLines(layout, unlock).size() * layout.copyLine);
   }

   private static List<String> noteLines(GuiLayout layout, Unlocks$Unlock unlock) {
      return GuiPaint.wrap(unlock.note(), noteRoom(layout), layout.descSize, 3);
   }

   private static float noteRoom(GuiLayout layout) {
      return width(layout) - 24.0F * layout.unit * 2.0F - layout.switchW - layout.px(14.0F);
   }

   public void render(GuiLayout layout, AshTheme theme, Motions motions, double mouseX, double mouseY) {
      Motion fade = motions.of("secret:open", 0.0F);
      fade.to(this.open ? 1.0F : 0.0F, motions.ms(220.0F));
      float shown = fade.get();
      if (!(shown <= 0.004F)) {
         float unit = layout.unit;
         float w = width(layout);
         float h = height(layout);
         float px = x(layout);
         float py = y(layout);
         SkijaRenderer.save();
         SkijaRenderer.globalAlpha(shown);
         SkijaRenderer.translate(0.0F, (1.0F - shown) * layout.px(10.0F));
         GuiPaint.round(layout.panelX, layout.panelY, layout.panelW, layout.panelH, layout.panelRadius, -1728053248);
         SkijaRenderer.dropShadow(px, py, w, h, layout.px(26.0F), 1.0F, layout.menuRadius);
         GuiPaint.round(px, py, w, h, layout.menuRadius, theme.menu());
         GuiPaint.border(px, py, w, h, layout.menuRadius, Math.max(1.0F, unit), theme.menuBorder());
         float left = px + 24.0F * unit;
         float room = w - 24.0F * unit * 2.0F;
         float row = py + 22.0F * unit;
         GuiPaint.tracked("HIDDEN", left, row, layout.kickerSize, theme.accent(), layout.kickerTracking);
         row += layout.kickerSize + layout.kickerGap;
         GuiPaint.text("Secret Codes", left, row, layout.titleSize, theme.textBright());
         row += layout.titleSize + layout.px(20.0F);
         this.renderField(layout, theme, left, row, fieldWidth(layout), mouseX, mouseY);
         this.renderButton(layout, theme, buttonLeft(layout), row, mouseX, mouseY);
         row += layout.fieldH + layout.px(9.0F);
         if (!this.status.isEmpty()) {
            GuiPaint.text(this.status, left, row, layout.labelSize, this.found ? theme.accent() : theme.warn());
         }

         row += layout.labelSize + layout.px(16.0F);
         GuiPaint.hairline(left, row, room, theme.hairline());
         row += layout.px(14.0F);
         GuiPaint.tracked("UNLOCKED", left, row, layout.kickerSize, theme.textMuted(), layout.kickerTracking);
         row += layout.kickerSize + layout.px(9.0F);
         row += this.renderFound(layout, theme, motions, left, row, mouseX, mouseY);
         row += layout.px(14.0F);
         GuiPaint.hairline(left, row, room, theme.hairline());
         row += layout.px(14.0F);

         for (String line : tribute(layout)) {
            GuiPaint.text(line, left, row, layout.descSize, theme.textMuted());
            row += layout.copyLine;
         }

         row += layout.px(12.0F);
         GuiPaint.textRight("Esc to close", left + room, row, layout.labelSize, theme.textFaint());
         SkijaRenderer.restore();
      }
   }

   private float renderFound(GuiLayout layout, AshTheme theme, Motions motions, float left, float top, double mouseX, double mouseY) {
      List<Unlocks$Unlock> found = Unlocks.found();
      if (found.isEmpty()) {
         GuiPaint.text("Nothing yet. Codes get handed out.", left, top, layout.labelSize, theme.textFaint());
         return layout.labelSize;
      } else {
         float row = top;

         for (int i = 0; i < found.size(); i++) {
            Unlocks$Unlock unlock = (Unlocks$Unlock)found.get(i);
            if (i > 0) {
               row += layout.px(12.0F);
            }

            float rowH = rowHeight(layout, unlock);
            boolean live = Unlocks.on(unlock);
            boolean hovered = unlock.toggleable() && GuiPaint.inside(mouseX, mouseY, left, row, noteRoom(layout) + layout.switchW + layout.px(14.0F), rowH);
            GuiPaint.text(unlock.label(), left, row, layout.labelSize, live ? theme.textBright() : theme.textFaint());
            float controlX = left + noteRoom(layout) + layout.px(14.0F);
            if (unlock.toggleable()) {
               Motion knob = motions.of("secret:on:" + unlock.name(), live ? 1.0F : 0.0F);
               knob.to(live ? 1.0F : 0.0F, motions.ms(200.0F));
               GuiPaint.toggle(controlX, row + (layout.labelSize - layout.switchH) * 0.5F, layout, knob.get(), theme);
            } else {
               GuiPaint.check(
                  controlX + layout.switchW * 0.5F, row + layout.labelSize * 0.5F, layout.px(11.0F), Math.max(1.0F, layout.unit * 1.4F), theme.accent()
               );
            }

            float noteY = row + layout.labelSize + layout.px(3.0F);

            for (String line : noteLines(layout, unlock)) {
               GuiPaint.text(line, left, noteY, layout.descSize, hovered ? theme.textLabel() : theme.textMuted());
               noteY += layout.copyLine;
            }

            row += rowH;
         }

         return row - top;
      }
   }

   private void renderField(GuiLayout layout, AshTheme theme, float fx, float fy, float fw, double mouseX, double mouseY) {
      boolean hovered = GuiPaint.inside(mouseX, mouseY, fx, fy, fw, layout.fieldH);
      GuiPaint.round(fx, fy, fw, layout.fieldH, layout.fieldRadius, hovered ? theme.fieldHover() : theme.field());
      GuiPaint.border(fx, fy, fw, layout.fieldH, layout.fieldRadius, Math.max(1.0F, layout.unit), theme.fieldBorderActive());
      float textX = fx + layout.px(12.0F);
      float baseline = GuiPaint.centredY(fy, layout.fieldH, layout.fieldSize);
      SkijaRenderer.pushScissor(textX, fy, Math.max(0.0F, fw - layout.px(20.0F)), layout.fieldH);
      if (this.entry.isEmpty()) {
         GuiPaint.text("Enter a code", textX, baseline, layout.fieldSize, theme.textFaint());
      } else {
         GuiPaint.text(this.entry, textX, baseline, layout.fieldSize, theme.textBright());
      }

      SkijaRenderer.popScissor();
      if ((System.currentTimeMillis() - this.typedAt) % 1060L < 560L) {
         float caretX = Math.min(textX + GuiPaint.width(this.entry, layout.fieldSize) + layout.px(1.0F), fx + fw - layout.px(8.0F));
         GuiPaint.rect(caretX, fy + layout.fieldH * 0.24F, Math.max(1.0F, layout.fieldSize * 0.08F), layout.fieldH * 0.52F, theme.textBright());
      }
   }

   private void renderButton(GuiLayout layout, AshTheme theme, float bx, float by, double mouseX, double mouseY) {
      float bw = 84.0F * layout.unit;
      boolean hovered = GuiPaint.inside(mouseX, mouseY, bx, by, bw, layout.fieldH);
      boolean usable = !this.entry.isBlank();
      GuiPaint.round(bx, by, bw, layout.fieldH, layout.fieldRadius, usable && hovered ? theme.accent() : theme.field());
      GuiPaint.border(bx, by, bw, layout.fieldH, layout.fieldRadius, Math.max(1.0F, layout.unit), usable ? theme.accent() : theme.fieldBorder());
      int ink = usable ? (hovered ? theme.onAccent() : theme.textBright()) : theme.textFaint();
      float label = GuiPaint.width("Redeem", layout.fieldSize);
      GuiPaint.text("Redeem", bx + (bw - label) * 0.5F, GuiPaint.centredY(by, layout.fieldH, layout.fieldSize), layout.fieldSize, ink);
   }

   public boolean click(GuiLayout layout, double mouseX, double mouseY) {
      float row = fieldTop(layout);
      if (GuiPaint.inside(mouseX, mouseY, buttonLeft(layout), row, 84.0F * layout.unit, layout.fieldH)) {
         this.redeem();
         return true;
      } else if (this.clickedFound(layout, mouseX, mouseY)) {
         return true;
      } else if (GuiPaint.inside(mouseX, mouseY, x(layout), y(layout), width(layout), height(layout))) {
         return true;
      } else {
         this.reset();
         return true;
      }
   }

   private boolean clickedFound(GuiLayout layout, double mouseX, double mouseY) {
      float left = x(layout) + 24.0F * layout.unit;
      float wide = width(layout) - 24.0F * layout.unit * 2.0F;
      float row = foundTop(layout);
      List<Unlocks$Unlock> found = Unlocks.found();

      for (int i = 0; i < found.size(); i++) {
         Unlocks$Unlock unlock = (Unlocks$Unlock)found.get(i);
         if (i > 0) {
            row += layout.px(12.0F);
         }

         float rowH = rowHeight(layout, unlock);
         if (unlock.toggleable() && GuiPaint.inside(mouseX, mouseY, left, row, wide, rowH)) {
            Unlocks.enable(unlock, !Unlocks.enabled(unlock));
            return true;
         }

         row += rowH;
      }

      return false;
   }

   public boolean keyPressed(int key, int modifiers) {
      boolean control = (modifiers & 2) != 0 || (modifiers & 8) != 0;
      if (control && key == 86) {
         this.paste(Minecraft.getInstance().keyboardHandler.getClipboard());
         return true;
      } else {
         switch (key) {
            case 256:
               this.reset();
               break;
            case 257:
            case 335:
               this.redeem();
               break;
            case 259:
               if (!this.entry.isEmpty()) {
                  this.entry = this.entry.substring(0, this.entry.length() - 1);
                  this.typedAt = System.currentTimeMillis();
               }
         }

         return true;
      }
   }

   public boolean charTyped(char character) {
      if (character >= ' ' && character != 127 && this.entry.length() < 32) {
         this.entry = this.entry + character;
         this.typedAt = System.currentTimeMillis();
      }

      return true;
   }

   private void paste(String text) {
      if (text != null) {
         for (int i = 0; i < text.length() && this.entry.length() < 32; i++) {
            char character = text.charAt(i);
            if (character >= ' ' && character != 127) {
               this.entry = this.entry + character;
            }
         }

         this.typedAt = System.currentTimeMillis();
      }
   }

   private void redeem() {
      String typed = this.entry.trim();
      if (!typed.isEmpty()) {
         for (SecretMenu.Code code : CODES) {
            if (code.matches(typed)) {
               this.status = Unlocks.unlock(code.gives()) ? code.reveal() : "Already found. It is below.";
               this.found = true;
               this.entry = "";
               this.typedAt = System.currentTimeMillis();
               return;
            }
         }

         this.status = "\"" + typed.toLowerCase(Locale.ROOT) + "\" isn't one of them.";
         this.found = false;
         this.entry = "";
         this.typedAt = System.currentTimeMillis();
      }
   }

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
   public record Code(String phrase, String reveal, Unlocks$Unlock gives) {
      boolean matches(String typed) {
         return this.phrase.equalsIgnoreCase(typed);
      }
   }
}
