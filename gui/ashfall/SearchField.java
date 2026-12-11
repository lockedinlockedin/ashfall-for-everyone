package com.notmeower.client.gui.ashfall;

import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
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
public final class SearchField {
   private static final float TYPE_MS = 190.0F;
   private static final int MAX = 48;
   private String query = "";
   private long[] typedAt = new long[48];
   private boolean focused;
   private long focusedAt;
   private boolean allSelected;
   private float x;
   private float y;
   private float width;
   private float height;

   public String query() {
      return this.query;
   }

   public boolean active() {
      return !this.query.isEmpty();
   }

   public boolean focused() {
      return this.focused;
   }

   public void focus() {
      this.focused = true;
      this.focusedAt = System.currentTimeMillis();
   }

   public void blur() {
      this.focused = false;
      this.allSelected = false;
   }

   public void clear() {
      this.query = "";
      this.focused = false;
      this.allSelected = false;
   }

   public void restore(String text) {
      this.query = "";
      this.focused = false;
      this.allSelected = false;
      if (text != null) {
         long past = System.currentTimeMillis() - 380L;

         for (int i = 0; i < text.length() && this.query.length() < 48; i++) {
            char character = text.charAt(i);
            if (character >= ' ' && character != 127) {
               this.typedAt[this.query.length()] = past;
               this.query = this.query + character;
            }
         }
      }
   }

   public void layout(GuiLayout layout, float available) {
      this.width = Math.min(layout.px(236.0F), Math.max(layout.px(120.0F), available * 0.42F));
      this.height = layout.px(32.0F);
      this.x = layout.contentLeft() + available - this.width;
      this.y = layout.panelY + layout.workPadTop + layout.kickerSize + layout.kickerGap + (layout.titleSize - this.height) * 0.5F;
   }

   public void render(GuiLayout layout, AshTheme theme, Motions motions, double mouseX, double mouseY) {
      boolean hovered = GuiPaint.inside(mouseX, mouseY, this.x, this.y, this.width, this.height);
      Motion glow = motions.of("search:focus", 0.0F);
      glow.to(this.focused ? 1.0F : (hovered ? 0.45F : 0.0F), motions.ms(200.0F));
      GuiPaint.round(this.x, this.y, this.width, this.height, layout.fieldRadius, !this.focused && !hovered ? theme.field() : theme.fieldHover());
      GuiPaint.border(
         this.x,
         this.y,
         this.width,
         this.height,
         layout.fieldRadius,
         Math.max(1.0F, layout.unit),
         AshTheme.blend(theme.fieldBorder(), theme.accent(), glow.get())
      );
      float glass = layout.px(11.0F);
      float glassX = this.x + layout.px(13.0F);
      float centre = this.y + this.height * 0.5F;
      int ink = this.focused ? theme.textLabel() : theme.textMuted();
      SkijaRenderer.hollowCircle(glassX, centre - glass * 0.08F, glass * 0.38F, Math.max(1.0F, layout.unit), ink);
      SkijaRenderer.line(glassX + glass * 0.27F, centre + glass * 0.2F, glassX + glass * 0.52F, centre + glass * 0.45F, Math.max(1.0F, layout.unit), ink);
      float textX = glassX + glass * 0.75F + layout.px(6.0F);
      float room = this.x + this.width - textX - layout.px(this.query.isEmpty() ? 10.0F : 24.0F);
      if (this.focused && this.allSelected && !this.query.isEmpty()) {
         GuiPaint.rect(
            textX - layout.px(1.0F),
            this.y + this.height * 0.2F,
            Math.min(GuiPaint.width(this.query, layout.fieldSize) + layout.px(2.0F), Math.max(0.0F, room)),
            this.height * 0.6F,
            theme.accent(0.3F)
         );
      }

      SkijaRenderer.pushScissor(textX, this.y, Math.max(0.0F, room), this.height);
      if (this.query.isEmpty()) {
         GuiPaint.text("Search modules", textX, GuiPaint.centredY(this.y, this.height, layout.fieldSize), layout.fieldSize, theme.textFaint());
      } else {
         this.renderTyped(layout, theme, textX);
      }

      SkijaRenderer.popScissor();
      if (this.focused && (System.currentTimeMillis() - this.focusedAt) % 1060L < 560L) {
         float caretX = textX + GuiPaint.width(this.query, layout.fieldSize) + layout.px(1.0F);
         caretX = Math.min(caretX, this.x + this.width - layout.px(24.0F));
         GuiPaint.rect(caretX, this.y + this.height * 0.24F, Math.max(1.0F, layout.fieldSize * 0.08F), this.height * 0.52F, theme.textBright());
      }

      if (!this.query.isEmpty()) {
         float cross = layout.px(4.5F);
         float cx = this.x + this.width - layout.px(13.0F);
         boolean overCross = GuiPaint.inside(mouseX, mouseY, cx - layout.px(9.0F), this.y, layout.px(18.0F), this.height);
         int colour = overCross ? theme.textBright() : theme.textMuted();
         float thickness = Math.max(1.0F, layout.unit * 1.2F);
         SkijaRenderer.line(cx - cross, centre - cross, cx + cross, centre + cross, thickness, colour);
         SkijaRenderer.line(cx + cross, centre - cross, cx - cross, centre + cross, thickness, colour);
      }
   }

   private void renderTyped(GuiLayout layout, AshTheme theme, float textX) {
      long now = System.currentTimeMillis();
      float pen = textX;
      float baseline = GuiPaint.centredY(this.y, this.height, layout.fieldSize);

      for (int i = 0; i < this.query.length(); i++) {
         String glyph = this.query.substring(i, i + 1);
         float advance = GuiPaint.width(glyph, layout.fieldSize);
         float progress = Math.min(1.0F, (float)(now - this.typedAt[i]) / 190.0F);
         if (progress >= 1.0F) {
            GuiPaint.text(glyph, pen, baseline, layout.fieldSize, theme.textBright());
         } else {
            float eased = Ease.STANDARD.at(progress);
            SkijaRenderer.globalAlpha(eased);
            GuiPaint.text(glyph, pen, baseline + (1.0F - eased) * layout.px(4.0F), layout.fieldSize, theme.textBright());
            SkijaRenderer.globalAlpha(1.0F);
         }

         pen += advance;
      }
   }

   public boolean contains(double mouseX, double mouseY) {
      return GuiPaint.inside(mouseX, mouseY, this.x, this.y, this.width, this.height);
   }

   public boolean click(GuiLayout layout, double mouseX, double mouseY) {
      if (!this.contains(mouseX, mouseY)) {
         return false;
      } else if (!this.query.isEmpty() && mouseX >= this.x + this.width - layout.px(22.0F)) {
         this.clear();
         return true;
      } else {
         this.focus();
         this.allSelected = false;
         return true;
      }
   }

   public boolean charTyped(char character) {
      if (this.focused && character >= ' ' && character != 127) {
         if (this.allSelected) {
            this.query = "";
            this.allSelected = false;
         }

         if (this.query.length() >= 48) {
            return false;
         } else {
            this.typedAt[this.query.length()] = System.currentTimeMillis();
            this.query = this.query + character;
            this.focusedAt = System.currentTimeMillis();
            return true;
         }
      } else {
         return false;
      }
   }

   public boolean typeToSearch(char character) {
      if (!this.focused && character >= ' ' && character != 127) {
         this.focus();
         return this.charTyped(character);
      } else {
         return false;
      }
   }

   public boolean keyPressed(int key, int modifiers) {
      if (!this.focused) {
         return false;
      } else {
         boolean control = (modifiers & 2) != 0 || (modifiers & 8) != 0;
         if (control) {
            switch (key) {
               case 65:
                  this.allSelected = !this.query.isEmpty();
                  return true;
               case 67:
                  if (this.allSelected) {
                     Minecraft.getInstance().keyboardHandler.setClipboard(this.query);
                  }

                  return true;
               case 86:
                  if (this.allSelected) {
                     this.query = "";
                     this.allSelected = false;
                  }

                  this.paste(Minecraft.getInstance().keyboardHandler.getClipboard());
                  return true;
               case 88:
                  if (this.allSelected) {
                     Minecraft.getInstance().keyboardHandler.setClipboard(this.query);
                     this.query = "";
                     this.allSelected = false;
                     this.focusedAt = System.currentTimeMillis();
                  }

                  return true;
            }
         }

         switch (key) {
            case 256:
               if (this.query.isEmpty()) {
                  this.blur();
               } else {
                  this.clear();
               }

               return true;
            case 257:
            case 335:
               this.blur();
               return true;
            case 259:
            case 261:
               if (this.allSelected) {
                  this.query = "";
                  this.allSelected = false;
               } else if (!this.query.isEmpty() && key == 259) {
                  int end = this.query.length();
                  if (!control) {
                     end--;
                  } else {
                     while (end > 0 && this.query.charAt(end - 1) == ' ') {
                        end--;
                     }

                     while (end > 0 && this.query.charAt(end - 1) != ' ') {
                        end--;
                     }
                  }

                  this.query = this.query.substring(0, end);
               }

               this.focusedAt = System.currentTimeMillis();
               return true;
            default:
               if (key == 263 || key == 262 || key == 268 || key == 269) {
                  this.allSelected = false;
               }

               return false;
         }
      }
   }

   private void paste(String text) {
      if (text != null) {
         long now = System.currentTimeMillis();

         for (int i = 0; i < text.length() && this.query.length() < 48; i++) {
            char character = text.charAt(i);
            if (character >= ' ' && character != 127) {
               this.typedAt[this.query.length()] = now;
               this.query = this.query + character;
            }
         }

         this.focusedAt = now;
      }
   }
}
