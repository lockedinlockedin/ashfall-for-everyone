package com.notmeower.client.render.ui.menu;

import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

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
public final class TextField {
   private static final int FILL = -1207301106;
   private static final int EDGE = 486539263;
   private static final int EDGE_FOCUSED = 1476395007;
   private static final int TEXT = -1250070;
   private static final int PLACEHOLDER = -10394005;
   private static final int SELECTION = 1497131678;
   private static final int CARET = -1250070;
   private String value = "";
   private int caret;
   private int anchor;
   private boolean focused;
   private float scroll;
   private float x;
   private float y;
   private float width;
   private float height;
   private float unit = 1.0F;
   private float size = 11.0F;
   private long caretClock = System.currentTimeMillis();

   public String value() {
      return this.value;
   }

   public void setValue(String next) {
      this.value = next == null ? "" : next;
      this.caret = this.value.length();
      this.anchor = this.caret;
      this.scroll = 0.0F;
   }

   public boolean focused() {
      return this.focused;
   }

   public void setFocused(boolean focused) {
      this.focused = focused;
      if (focused) {
         this.caretClock = System.currentTimeMillis();
      }
   }

   public void bounds(float x, float y, float width, float height, float unit, float size) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
      this.unit = unit;
      this.size = size;
   }

   public boolean contains(double mouseX, double mouseY) {
      return mouseX >= this.x && mouseX <= this.x + this.width && mouseY >= this.y && mouseY <= this.y + this.height;
   }

   public void render(String placeholder) {
      float radius = 9.0F * this.unit;
      float pad = 11.0F * this.unit;
      SkijaRenderer.rect(this.x, this.y, this.width, this.height, -1207301106, radius);
      SkijaRenderer.hollowRect(
         this.x + this.unit * 0.5F,
         this.y + this.unit * 0.5F,
         this.width - this.unit,
         this.height - this.unit,
         this.unit,
         this.focused ? 1476395007 : 486539263,
         radius - this.unit * 0.5F
      );
      float inner = this.width - pad * 2.0F;
      this.keepCaretVisible(inner);
      SkijaRenderer.pushScissor(this.x + pad, this.y, inner, this.height);
      float textX = this.x + pad - this.scroll;
      float textY = MenuText.centredY(this.y, this.height, this.size);
      if (this.value.isEmpty() && !this.focused) {
         SkijaRenderer.textFace(placeholder, textX, textY, this.size, -10394005, MenuText.face());
      } else {
         if (this.caret != this.anchor) {
            float from = this.offset(Math.min(this.caret, this.anchor));
            float to = this.offset(Math.max(this.caret, this.anchor));
            SkijaRenderer.rect(textX + from, this.y + 6.0F * this.unit, to - from, this.height - 12.0F * this.unit, 1497131678);
         }

         SkijaRenderer.textFace(this.value, textX, textY, this.size, -1250070, MenuText.face());
         if (this.focused && (System.currentTimeMillis() - this.caretClock) % 1000L < 500L) {
            SkijaRenderer.rect(textX + this.offset(this.caret), this.y + 7.0F * this.unit, Math.max(1.0F, this.unit), this.height - 14.0F * this.unit, -1250070);
         }
      }

      SkijaRenderer.popScissor();
   }

   private void keepCaretVisible(float inner) {
      float at = this.offset(this.caret);
      if (at - this.scroll > inner) {
         this.scroll = at - inner;
      }

      if (at - this.scroll < 0.0F) {
         this.scroll = at;
      }

      float full = this.offset(this.value.length());
      this.scroll = Math.max(0.0F, Math.min(this.scroll, Math.max(0.0F, full - inner)));
   }

   private float offset(int index) {
      return MenuText.width(this.value.substring(0, Math.max(0, Math.min(this.value.length(), index))), this.size);
   }

   public boolean mouseClicked(double mouseX, double mouseY) {
      if (!this.contains(mouseX, mouseY)) {
         return false;
      } else {
         this.setFocused(true);
         this.caret = this.indexAt(mouseX);
         this.anchor = this.caret;
         return true;
      }
   }

   public void mouseDragged(double mouseX) {
      if (this.focused) {
         this.caret = this.indexAt(mouseX);
      }
   }

   private int indexAt(double mouseX) {
      float local = (float)mouseX - (this.x + 11.0F * this.unit) + this.scroll;
      int best = 0;
      float bestGap = Math.abs(local);

      for (int i = 1; i <= this.value.length(); i++) {
         float gap = Math.abs(this.offset(i) - local);
         if (gap < bestGap) {
            bestGap = gap;
            best = i;
         }
      }

      return best;
   }

   public boolean keyPressed(KeyEvent event) {
      if (!this.focused) {
         return false;
      } else {
         boolean control = event.hasControlDownWithQuirk();
         boolean shift = event.hasShiftDown();
         this.caretClock = System.currentTimeMillis();
         switch (event.key()) {
            case 65:
               if (!control) {
                  return false;
               }

               this.anchor = 0;
               this.caret = this.value.length();
               return true;
            case 67:
               if (!control) {
                  return false;
               }

               if (this.caret != this.anchor) {
                  Minecraft.getInstance().keyboardHandler.setClipboard(this.selection());
               }

               return true;
            case 86:
               if (!control) {
                  return false;
               }

               this.insert(Minecraft.getInstance().keyboardHandler.getClipboard());
               return true;
            case 88:
               if (!control) {
                  return false;
               }

               if (this.caret != this.anchor) {
                  Minecraft.getInstance().keyboardHandler.setClipboard(this.selection());
                  this.deleteSelection();
               }

               return true;
            case 259:
               if (this.caret != this.anchor) {
                  this.deleteSelection();
               } else if (this.caret > 0) {
                  int from = control ? this.wordBoundary(-1) : this.caret - 1;
                  this.value = this.value.substring(0, from) + this.value.substring(this.caret);
                  this.caret = from;
                  this.anchor = from;
               }

               return true;
            case 261:
               if (this.caret != this.anchor) {
                  this.deleteSelection();
               } else if (this.caret < this.value.length()) {
                  int to = control ? this.wordBoundary(1) : this.caret + 1;
                  this.value = this.value.substring(0, this.caret) + this.value.substring(to);
               }

               return true;
            case 262:
               this.move(control ? this.wordBoundary(1) : Math.min(this.value.length(), this.caret + 1), shift);
               return true;
            case 263:
               this.move(control ? this.wordBoundary(-1) : Math.max(0, this.caret - 1), shift);
               return true;
            case 268:
               this.move(0, shift);
               return true;
            case 269:
               this.move(this.value.length(), shift);
               return true;
            default:
               return false;
         }
      }
   }

   public boolean charTyped(char typed) {
      if (this.focused && typed >= ' ' && typed != 127) {
         this.insert(String.valueOf(typed));
         return true;
      } else {
         return false;
      }
   }

   private void move(int to, boolean extend) {
      this.caret = to;
      if (!extend) {
         this.anchor = this.caret;
      }
   }

   private String selection() {
      return this.value.substring(Math.min(this.caret, this.anchor), Math.max(this.caret, this.anchor));
   }

   private void deleteSelection() {
      int from = Math.min(this.caret, this.anchor);
      int to = Math.max(this.caret, this.anchor);
      this.value = this.value.substring(0, from) + this.value.substring(to);
      this.caret = from;
      this.anchor = from;
   }

   private void insert(String text) {
      if (text != null && !text.isEmpty()) {
         String clean = text.replaceAll("[\\r\\n\\t]", "");
         if (this.caret != this.anchor) {
            this.deleteSelection();
         }

         this.value = this.value.substring(0, this.caret) + clean + this.value.substring(this.caret);
         this.caret = this.caret + clean.length();
         this.anchor = this.caret;
         this.caretClock = System.currentTimeMillis();
      }
   }

   private int wordBoundary(int direction) {
      int at = this.caret;
      if (direction < 0) {
         while (at > 0 && this.value.charAt(at - 1) == ' ') {
            at--;
         }

         while (at > 0 && this.value.charAt(at - 1) != ' ') {
            at--;
         }

         return at;
      } else {
         while (at < this.value.length() && this.value.charAt(at) == ' ') {
            at++;
         }

         while (at < this.value.length() && this.value.charAt(at) != ' ') {
            at++;
         }

         return at;
      }
   }
}
