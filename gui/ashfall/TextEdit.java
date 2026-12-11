package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.PathSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.gui.ashfall.TextEdit.Snapshot;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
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
public final class TextEdit {
   private StringSetting target;
   private int caret;
   private int anchor;
   private NumberSetting number;
   private ColorPopup colour;
   private String draftFrom;
   private float scroll;
   private long focusedAt;
   private final List<Snapshot> undo = new ArrayList();
   private final List<Snapshot> redo = new ArrayList();
   private static final int HISTORY = 100;
   private int lastEdit;
   private static final int EDIT_OTHER = 0;
   private static final int EDIT_TYPING = 1;
   private static final int EDIT_DELETING = 2;

   public StringSetting target() {
      return this.target;
   }

   public boolean isFocused(StringSetting setting) {
      return this.target == setting;
   }

   public boolean editing(Setting<?> setting) {
      return setting != null && (this.target == setting || this.number == setting);
   }

   public void focus(StringSetting setting, int at) {
      this.blur();
      this.target = setting;
      this.caret = this.anchor = clamp(setting, at);
      this.scroll = 0.0F;
      this.focusedAt = System.currentTimeMillis();
      this.undo.clear();
      this.redo.clear();
      this.lastEdit = 0;
      setting.clearSelection();
   }

   public void focus(NumberSetting setting) {
      if (this.number != setting) {
         String shown = setting.display();
         String text = shown.substring(0, shown.length() - setting.unit().length());
         this.focus(new TextEdit.Draft(text), text.length());
         this.anchor = 0;
         this.number = setting;
         this.draftFrom = text;
      }
   }

   public void focus(ColorPopup popup, String hex) {
      if (this.colour != popup || this.target == null) {
         this.focus(new TextEdit.ColourDraft(hex), hex.length());
         ((TextEdit.ColourDraft)this.target).popup = popup;
         this.anchor = 0;
         this.colour = popup;
         this.draftFrom = hex;
      }
   }

   public boolean editingColour(ColorPopup popup) {
      return this.target != null && this.colour == popup;
   }

   public void blur() {
      NumberSetting committed = this.number;
      ColorPopup committedColour = this.colour;
      String typed = this.target == null ? null : this.target.get();
      this.number = null;
      this.colour = null;
      this.target = null;
      if (committedColour != null && !typed.equals(this.draftFrom)) {
         committedColour.typed(typed, true);
      }

      if (committed != null && !typed.equals(this.draftFrom)) {
         Double value = parse(typed, committed.unit());
         if (value != null) {
            committed.set(value);
         }
      }
   }

   public void cancel() {
      ColorPopup cancelled = this.colour;
      this.number = null;
      this.colour = null;
      this.target = null;
      if (cancelled != null) {
         cancelled.revert();
      }
   }

   static Double parse(String typed, String unit) {
      String text = typed.trim();
      if (!unit.isEmpty() && text.endsWith(unit)) {
         text = text.substring(0, text.length() - unit.length()).trim();
      }

      try {
         double value = Double.parseDouble(text.replace(',', '.'));
         return Double.isFinite(value) ? value : null;
      } catch (NumberFormatException var5) {
         return null;
      }
   }

   private static int clamp(StringSetting setting, int at) {
      return Math.max(0, Math.min(setting.get().length(), at));
   }

   private void settle() {
      int length = this.target.get().length();
      this.caret = Math.max(0, Math.min(length, this.caret));
      this.anchor = Math.max(0, Math.min(length, this.anchor));
   }

   private static int step(String value, int from, int direction) {
      if (direction < 0) {
         return from <= 0 ? 0 : value.offsetByCodePoints(from, -1);
      } else {
         return from >= value.length() ? value.length() : value.offsetByCodePoints(from, 1);
      }
   }

   private boolean hasSelection() {
      return this.caret != this.anchor;
   }

   private int selectionStart() {
      return Math.min(this.caret, this.anchor);
   }

   private int selectionEnd() {
      return Math.max(this.caret, this.anchor);
   }

   public void insert(String text) {
      if (this.target != null && text != null && !text.isEmpty()) {
         String clean = this.printable(text);
         if (!clean.isEmpty()) {
            this.settle();
            String value = this.target.get();
            int start = this.selectionStart();
            int end = this.selectionEnd();
            boolean keystroke = clean.codePointCount(0, clean.length()) == 1 && !this.hasSelection() && !Character.isWhitespace(clean.codePointAt(0));
            this.remember(keystroke ? 1 : 0);
            this.target.setValue(value.substring(0, start) + clean + value.substring(end));
            this.caret = this.anchor = start + clean.length();
            this.focusedAt = System.currentTimeMillis();
         }
      }
   }

   public void paste(String text) {
      if (this.target != null && text != null && !text.isEmpty()) {
         this.insert(this.target instanceof PathSetting ? PathSetting.unwrap(text) : text);
      }
   }

   private String printable(String text) {
      boolean numeric = this.number != null;
      StringBuilder clean = new StringBuilder(text.length());
      text.codePoints().forEach(point -> {
         if (numeric ? point >= 48 && point <= 57 || point == 46 || point == 44 || point == 45 : point >= 32 && point != 127) {
            clean.appendCodePoint(point);
         }
      });
      return clean.toString();
   }

   private void delete(boolean forward, boolean word) {
      if (this.target != null) {
         this.settle();
         String value = this.target.get();
         if (this.hasSelection()) {
            this.remember(0);
            int start = this.selectionStart();
            this.target.setValue(value.substring(0, start) + value.substring(this.selectionEnd()));
            this.caret = this.anchor = start;
         } else {
            if (forward) {
               if (this.caret >= value.length()) {
                  return;
               }

               this.remember(word ? 0 : 2);
               int to = word ? wordEdge(value, this.caret, 1) : step(value, this.caret, 1);
               this.target.setValue(value.substring(0, this.caret) + value.substring(to));
            } else {
               if (this.caret <= 0) {
                  return;
               }

               this.remember(word ? 0 : 2);
               int from = word ? wordEdge(value, this.caret, -1) : step(value, this.caret, -1);
               this.target.setValue(value.substring(0, from) + value.substring(this.caret));
               this.caret = this.anchor = from;
            }
         }
      }
   }

   private void move(int to, boolean selecting) {
      this.caret = clamp(this.target, to);
      if (!selecting) {
         this.anchor = this.caret;
      }

      this.lastEdit = 0;
      this.focusedAt = System.currentTimeMillis();
   }

   static int wordEdge(String value, int from, int direction) {
      int at = Math.max(0, Math.min(value.length(), from));
      if (direction < 0) {
         while (at > 0 && !Character.isLetterOrDigit(value.charAt(at - 1))) {
            at--;
         }

         while (at > 0 && Character.isLetterOrDigit(value.charAt(at - 1))) {
            at--;
         }

         return at;
      } else {
         while (at < value.length() && !Character.isLetterOrDigit(value.charAt(at))) {
            at++;
         }

         while (at < value.length() && Character.isLetterOrDigit(value.charAt(at))) {
            at++;
         }

         return at;
      }
   }

   private void remember(int kind) {
      boolean continues = kind != 0 && kind == this.lastEdit;
      this.lastEdit = kind;
      if (!continues) {
         this.undo.add(new Snapshot(this.target.get(), this.caret, this.anchor));
         if (this.undo.size() > 100) {
            this.undo.remove(0);
         }

         this.redo.clear();
      }
   }

   public boolean canUndo() {
      return this.target != null && !this.undo.isEmpty();
   }

   public boolean canRedo() {
      return this.target != null && !this.redo.isEmpty();
   }

   public void forgetHistory() {
      this.undo.clear();
      this.redo.clear();
      this.lastEdit = 0;
   }

   private void travel(List<Snapshot> from, List<Snapshot> to) {
      if (!from.isEmpty()) {
         to.add(new Snapshot(this.target.get(), this.caret, this.anchor));
         Snapshot back = (Snapshot)from.remove(from.size() - 1);
         this.target.setValue(back.value());
         this.caret = back.caret();
         this.anchor = back.anchor();
         this.settle();
         this.lastEdit = 0;
         this.focusedAt = System.currentTimeMillis();
      }
   }

   public boolean keyPressed(int key, int modifiers) {
      if (this.target == null) {
         return false;
      } else {
         boolean control = (modifiers & 2) != 0 || (modifiers & 8) != 0;
         boolean shift = (modifiers & 1) != 0;
         this.settle();
         String value = this.target.get();
         if (control) {
            switch (key) {
               case 65:
                  this.anchor = 0;
                  this.caret = value.length();
                  return true;
               case 67:
                  this.copy();
                  return true;
               case 86:
                  this.paste(Minecraft.getInstance().keyboardHandler.getClipboard());
                  return true;
               case 88:
                  if (this.hasSelection()) {
                     this.copy();
                     this.delete(false, false);
                  }

                  return true;
               case 89:
                  this.travel(this.redo, this.undo);
                  return true;
               case 90:
                  if (shift) {
                     this.travel(this.redo, this.undo);
                  } else {
                     this.travel(this.undo, this.redo);
                  }

                  return true;
            }
         }

         switch (key) {
            case 256:
               this.cancel();
               break;
            case 257:
            case 335:
               this.blur();
               break;
            case 259:
               this.delete(false, control);
               break;
            case 261:
               this.delete(true, control);
               break;
            case 262:
               this.move(control ? wordEdge(value, this.caret, 1) : step(value, this.caret, 1), shift);
               break;
            case 263:
               this.move(control ? wordEdge(value, this.caret, -1) : step(value, this.caret, -1), shift);
               break;
            case 268:
               this.move(0, shift);
               break;
            case 269:
               this.move(value.length(), shift);
               break;
            default:
               return false;
         }

         return true;
      }
   }

   private void copy() {
      if (this.hasSelection()) {
         Minecraft.getInstance().keyboardHandler.setClipboard(this.target.get().substring(this.selectionStart(), this.selectionEnd()));
      }
   }

   public void render(StringSetting setting, float x, float y, float w, float h, float size, AshTheme theme, boolean focused) {
      if (focused && setting == this.target) {
         this.settle();
      }

      String value = setting.get();
      String shown = value.isEmpty() && !focused ? "" : value;
      float textY = GuiPaint.centredY(y, h, size);
      SkijaRenderer.pushScissor(x, y, w, h);
      if (focused) {
         float caretX = GuiPaint.width(value.substring(0, Math.min(this.caret, value.length())), size);
         if (caretX - this.scroll > w - size * 0.4F) {
            this.scroll = caretX - w + size * 0.4F;
         } else if (caretX - this.scroll < 0.0F) {
            this.scroll = caretX;
         }

         this.scroll = Math.max(0.0F, Math.min(this.scroll, Math.max(0.0F, GuiPaint.width(value, size) - w + size * 0.4F)));
         if (this.hasSelection()) {
            float from = GuiPaint.width(value.substring(0, this.selectionStart()), size) - this.scroll;
            float to = GuiPaint.width(value.substring(0, this.selectionEnd()), size) - this.scroll;
            GuiPaint.rect(x + from, y + h * 0.14F, to - from, h * 0.72F, theme.accent(0.3F));
         }
      } else if (setting == this.target) {
         this.scroll = 0.0F;
      }

      int colour = shown.isEmpty() ? theme.textFaint() : theme.textLabel();
      GuiPaint.text(shown.isEmpty() ? "—" : shown, x - this.scroll, textY, size, colour);
      if (focused && (System.currentTimeMillis() - this.focusedAt) % 1060L < 560L) {
         float caretXx = x + GuiPaint.width(value.substring(0, Math.min(this.caret, value.length())), size) - this.scroll;
         GuiPaint.rect(caretXx, y + h * 0.16F, Math.max(1.0F, size * 0.08F), h * 0.68F, theme.textBright());
      }

      SkijaRenderer.popScissor();
   }

   public void placeCaret(StringSetting setting, float fieldX, float size, double mouseX) {
      this.placeCaret(setting, fieldX, size, mouseX, false);
   }

   public void placeCaret(StringSetting setting, float fieldX, float size, double mouseX, boolean extend) {
      this.caret = this.indexAt(setting, fieldX, size, mouseX);
      if (!extend) {
         this.anchor = this.caret;
      }

      this.lastEdit = 0;
      this.focusedAt = System.currentTimeMillis();
   }

   public void dragCaret(StringSetting setting, float fieldX, float size, double mouseX) {
      if (setting == this.target) {
         this.caret = this.indexAt(setting, fieldX, size, mouseX);
         this.focusedAt = System.currentTimeMillis();
      }
   }

   public void selectWord(StringSetting setting, float fieldX, float size, double mouseX) {
      String value = setting.get();
      int at = this.indexAt(setting, fieldX, size, mouseX);
      boolean inWord = at < value.length() && Character.isLetterOrDigit(value.charAt(at)) || at > 0 && Character.isLetterOrDigit(value.charAt(at - 1));
      if (!inWord) {
         this.anchor = this.caret = at;
      } else {
         int start = at;

         while (start > 0 && Character.isLetterOrDigit(value.charAt(start - 1))) {
            start--;
         }

         int end = at;

         while (end < value.length() && Character.isLetterOrDigit(value.charAt(end))) {
            end++;
         }

         this.anchor = start;
         this.caret = end;
      }

      this.lastEdit = 0;
      this.focusedAt = System.currentTimeMillis();
   }

   private int indexAt(StringSetting setting, float fieldX, float size, double mouseX) {
      String value = setting.get();
      double wanted = mouseX - fieldX + this.scroll;
      int best = 0;
      float bestDistance = Float.MAX_VALUE;

      for (int i = 0; i <= value.length(); i++) {
         float at = GuiPaint.width(value.substring(0, i), size);
         float distance = Math.abs(at - (float)wanted);
         if (distance < bestDistance) {
            bestDistance = distance;
            best = i;
         }
      }

      return best;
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
   private static final class ColourDraft extends TextEdit.Draft {
      private ColorPopup popup;

      ColourDraft(String text) {
         super(text);
      }

      @Override
      public void setValue(String value) {
         super.setValue(value);
         if (this.popup != null) {
            this.popup.typed(value, false);
         }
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
   public static class Draft extends StringSetting {
      public Draft(String text) {
         super("draft", text);
      }

      public void setValue(String value) {
         this.setValueSilently(value);
      }
   }
}
