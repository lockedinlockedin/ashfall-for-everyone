package com.notmeower.client.gui;

import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.gui.LowballerScreen.1;
import com.notmeower.client.gui.LowballerScreen.2;
import com.notmeower.client.gui.LowballerScreen.Removed;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.gui.ashfall.TextEdit;
import com.notmeower.client.impl.modules.skyblock.LowballerMessages;
import com.notmeower.client.impl.modules.skyblock.LowballerMessages$Kind;
import com.notmeower.client.impl.modules.skyblock.LowballerModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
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
public final class LowballerScreen extends InvMacroPanel {
   private static final int NEW = -2;
   private static final int NONE = -1;
   private static final int PREVIEW_ADS = 5;
   private static final int PREVIEW_REPLIES = 3;
   private static final String SAMPLE_VISITOR = "Steve";
   private final LowballerModule module;
   private final LowballerMessages store;
   private LowballerMessages$Kind tab = LowballerMessages$Kind.ADS;
   private float scroll;
   private int editing = -1;
   private String note = "";
   private Removed lastDeleted;
   private final TextEdit text = new TextEdit();
   private final StringSetting draft = new 1(this, "");
   private float focusedTextX;
   private double clickX;
   private boolean clickShift;
   private boolean clickDoubled;
   private boolean selectingText;
   private List<String> previewLines = List.of();
   private List<String> notes = List.of();
   private long workedAt;
   private int workedVersion = -1;
   private LowballerMessages$Kind workedTab;

   public LowballerScreen(Screen parent, LowballerModule module) {
      super("Lowballer", parent);
      this.module = module;
      this.store = module.messages();
   }

   @Override
   protected String title() {
      return "Lowballer";
   }

   @Override
   protected String motionKey() {
      return "lowballer";
   }

   @Override
   protected void paint(double mouseX, double mouseY) {
      this.work();
      List<String> entries = this.store.get(this.tab);
      this.titleRow(mouseX, mouseY, entries);
      float tabsY = this.headerBottom();
      this.tabs(mouseX, mouseY, tabsY);
      float top = tabsY + this.titleRowH() + this.px(14.0F);
      float listW = this.contentW() * 0.58F;
      float gap = this.px(28.0F);
      this.list(mouseX, mouseY, this.contentX(), top, listW, entries);
      GuiPaint.hairlineV(this.contentX() + listW + gap * 0.5F, top, this.contentBottom() - top, this.theme.hairline());
      float previewX = this.contentX() + listW + gap;
      this.previewPane(mouseX, mouseY, previewX, top, this.contentX() + this.contentW() - previewX);
   }

   private void titleRow(double mouseX, double mouseY, List<String> entries) {
      float h = this.titleRowH();
      float y = this.titleRowY();
      float right = this.contentX() + this.contentW();
      float addW = this.px(80.0F);
      float defaultsW = this.px(120.0F);
      float gap = this.px(8.0F);
      this.button(mouseX, mouseY, right - addW, y, addW, h, "Add", true, true, () -> {
         this.commit();
         this.editing = -2;
         this.draft.setValue("");
         this.focusField();
         this.scroll = 0.0F;
         this.note = "";
      });
      this.button(mouseX, mouseY, right - addW - gap - defaultsW, y, defaultsW, h, "Add defaults", false, true, () -> {
         this.commit();
         int added = this.store.addDefaults(this.tab);
         this.note = added == 0 ? "Defaults already added" : "Added " + added;
         this.lastDeleted = null;
      });
      float statusRight = right - addW - defaultsW - gap * 3.0F;
      float size = this.layout.descSize;
      if (this.lastDeleted != null && this.lastDeleted.kind() == this.tab) {
         float left = this.link(mouseX, mouseY, statusRight, y + h * 0.5F, "Undo", false, () -> {
            this.store.insert(this.lastDeleted.kind(), this.lastDeleted.index(), this.lastDeleted.text());
            this.lastDeleted = null;
            this.note = "";
         });
         GuiPaint.textRight("Deleted", left - this.px(10.0F), GuiPaint.centredY(y, h, size), size, this.theme.accent());
      } else {
         String status = !this.note.isEmpty() ? this.note : count(entries.size(), this.tab);
         GuiPaint.textRight(status, statusRight, GuiPaint.centredY(y, h, size), size, this.note.isEmpty() ? this.theme.textMuted() : this.theme.accent());
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static String count(int n, LowballerMessages$Kind kind) {
      String noun = switch (2.$SwitchMap$com$notmeower$client$impl$modules$skyblock$LowballerMessages$Kind[kind.ordinal()]) {
         case 1 -> n == 1 ? "ad" : "ads";
         case 2 -> n == 1 ? "reply" : "replies";
         case 3 -> n == 1 ? "word" : "words";
         case 4 -> n == 1 ? "ending" : "endings";
         default -> throw new MatchException(null, null);
      };
      return n + " " + noun;
   }

   private void tabs(double mouseX, double mouseY, float y) {
      float x = this.contentX();
      float h = this.titleRowH();

      for (LowballerMessages$Kind kind : LowballerMessages$Kind.values()) {
         String label = kind.label + "  " + this.store.get(kind).size();
         float w = GuiPaint.width(label, this.layout.fieldSize) + this.px(28.0F);
         this.button(mouseX, mouseY, x, y, w, h, label, kind == this.tab, true, () -> {
            if (this.tab != kind) {
               this.commit();
               this.tab = kind;
               this.scroll = 0.0F;
               this.note = "";
            }
         });
         x += w + this.px(6.0F);
      }
   }

   private boolean twoLine() {
      return this.tab == LowballerMessages$Kind.ADS || this.tab == LowballerMessages$Kind.REPLIES;
   }

   private void list(double mouseX, double mouseY, float x, float y, float w, List<String> entries) {
      float viewH = Math.max(this.px(40.0F), this.contentBottom() - y);
      int rows = entries.size() + (this.editing == -2 ? 1 : 0);
      if (rows == 0) {
         GuiPaint.text("Nothing here yet. Add one, or Add defaults.", x, y + this.px(6.0F), this.layout.nameSize, this.theme.textMuted());
      } else {
         float rowH = this.px(this.twoLine() ? 54.0F : 36.0F);
         float contentHeight = rows * rowH;
         this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, contentHeight - viewH), this.scroll));
         SkijaRenderer.pushScissor(x - this.px(8.0F), y, w + this.px(16.0F), viewH);
         float rowY = y - this.scroll;
         if (this.editing == -2) {
            if (rowY + rowH >= y && rowY <= y + viewH) {
               this.fieldRow(mouseX, mouseY, x, rowY, w, rowH, "+");
            }

            rowY += rowH;
         }

         for (int i = 0; i < entries.size(); i++) {
            if (rowY + rowH >= y && rowY <= y + viewH) {
               if (i == this.editing) {
                  this.fieldRow(mouseX, mouseY, x, rowY, w, rowH, String.valueOf(i + 1));
               } else {
                  this.row(mouseX, mouseY, x, rowY, w, rowH, i, (String)entries.get(i), y, viewH);
               }
            }

            rowY += rowH;
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(x + w + this.px(4.0F), y, this.px(2.5F), viewH, contentHeight, this.scroll, this.theme.accent(0.5F));
      }
   }

   private float numberW() {
      return this.px(26.0F);
   }

   private void row(double mouseX, double mouseY, float x, float y, float w, float h, int index, String entry, float clipY, float clipH) {
      boolean live = y >= clipY - 0.5F && y + h <= clipY + clipH + 0.5F;
      boolean pointerInList = mouseY >= clipY && mouseY <= clipY + clipH;
      if (pointerInList && this.hovering(mouseX, mouseY, x - this.px(8.0F), y, w + this.px(16.0F), h)) {
         GuiPaint.round(x - this.px(8.0F), y + this.px(1.0F), w + this.px(16.0F), h - this.px(2.0F), this.px(4.0F), this.theme.rowHover());
      }

      boolean two = this.twoLine();
      float lineH = two ? h * 0.5F : h;
      float firstY = two ? y + this.px(4.0F) : y;
      float linksLeft = x + w;
      if (live) {
         this.hit(x - this.px(8.0F), y, w + this.px(16.0F), h, () -> this.startEditing(index, entry));
         linksLeft = this.link(mouseX, mouseY, x + w, firstY + lineH * 0.5F, "Delete", true, () -> {
            this.commit();
            String gone = this.store.remove(this.tab, index);
            if (gone != null) {
               this.lastDeleted = new Removed(this.tab, index, gone);
            }

            this.note = "";
         });
         linksLeft = this.link(mouseX, mouseY, linksLeft - this.px(14.0F), firstY + lineH * 0.5F, "Edit", false, () -> this.startEditing(index, entry));
      }

      float size = this.layout.nameSize;
      GuiPaint.text(String.valueOf(index + 1), x, GuiPaint.centredY(firstY, lineH, size), size, this.theme.textFaint());
      float textX = x + this.numberW();
      float room = linksLeft - textX - this.px(16.0F);
      String shown = GuiPaint.fit(entry, room, size);
      GuiPaint.text(shown, textX, GuiPaint.centredY(firstY, lineH, size), size, this.theme.textBright());
      if (this.tab == LowballerMessages$Kind.ENDINGS) {
         float exampleX = textX + GuiPaint.width(shown, size) + this.px(18.0F);
         GuiPaint.text(
            GuiPaint.fit(endingShown(entry), textX + room - exampleX, this.layout.descSize),
            exampleX,
            GuiPaint.centredY(firstY, lineH, this.layout.descSize),
            this.layout.descSize,
            this.theme.textMuted()
         );
      }

      if (two) {
         String problem = index < this.notes.size() ? (String)this.notes.get(index) : "";
         String second = problem.isEmpty() ? this.sent(entry) : problem;
         float small = this.layout.descSize;
         GuiPaint.text(
            GuiPaint.fit(second, x + w - textX, small),
            textX,
            GuiPaint.centredY(y + h * 0.5F - this.px(2.0F), lineH, small),
            small,
            problem.isEmpty() ? this.theme.textMuted() : this.theme.warn()
         );
      }

      GuiPaint.hairline(x, y + h - 1.0F, w, this.theme.hairline());
   }

   private static String endingShown(String ending) {
      return "as in  …/visit you" + ("!.?".indexOf(ending.charAt(0)) >= 0 ? "" : " ") + ending;
   }

   private String sent(String raw) {
      return this.tab == LowballerMessages$Kind.REPLIES ? "/msg Steve " + this.module.fillReply(raw, "Steve") : this.module.fill(raw);
   }

   private void fieldRow(double mouseX, double mouseY, float x, float y, float w, float h, String number) {
      boolean two = this.twoLine();
      float fieldH = two ? h * 0.5F + this.px(2.0F) : h - this.px(8.0F);
      float fieldY = y + this.px(4.0F);
      float size = this.layout.nameSize;
      GuiPaint.text(number, x, GuiPaint.centredY(fieldY, fieldH, size), size, this.theme.accent());
      float fieldX = x + this.numberW() - this.px(8.0F);
      float fieldW = w - this.numberW() + this.px(8.0F);
      this.textBox(mouseX, mouseY, fieldX, fieldY, fieldW, fieldH);
      if (two) {
         float small = this.layout.descSize;
         float lineY = fieldY + fieldH;
         float lineH = y + h - lineY;
         float centre = lineY + lineH * 0.5F;
         float left = x + w;
         if (this.tab == LowballerMessages$Kind.REPLIES) {
            left = this.insertLink(mouseX, mouseY, left, centre, "{visitor}") - this.px(12.0F);
         }

         left = this.insertLink(mouseX, mouseY, left, centre, "#b") - this.px(12.0F);
         left = this.insertLink(mouseX, mouseY, left, centre, "{username}") - this.px(12.0F);
         String typed = this.draft.get();
         String line = typed.isBlank() ? "" : this.sent(typed);
         float textX = x + this.numberW();
         GuiPaint.text(GuiPaint.fit(line, left - textX - this.px(8.0F), small), textX, GuiPaint.centredY(lineY, lineH, small), small, this.theme.textMuted());
      }
   }

   private float insertLink(double mouseX, double mouseY, float right, float centre, String placeholder) {
      return this.link(mouseX, mouseY, right, centre, "+ " + placeholder, false, () -> {
         this.focusField();
         this.text.insert(placeholder);
      });
   }

   private void textBox(double mouseX, double mouseY, float x, float y, float w, float h) {
      float textX = x + this.px(10.0F);
      boolean focused = this.text.isFocused(this.draft);
      if (focused) {
         this.focusedTextX = textX;
         this.fieldBox(mouseX, mouseY, x, y, w, h, true);
         this.text.render(this.draft, textX, y, w - this.px(20.0F), h, this.layout.fieldSize, this.theme, true);
      } else {
         this.field(mouseX, mouseY, x, y, w, h, this.draft.get(), this.placeholder(), false);
      }

      this.hit(x, y, w, h, () -> {
         boolean already = this.text.isFocused(this.draft);
         if (!already) {
            this.focusField();
         }

         if (this.clickDoubled && already) {
            this.text.selectWord(this.draft, textX, this.layout.fieldSize, this.clickX);
            this.selectingText = false;
         } else {
            this.text.placeCaret(this.draft, textX, this.layout.fieldSize, this.clickX, this.clickShift && already);
            this.selectingText = true;
         }
      });
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private String placeholder() {
      return switch (2.$SwitchMap$com$notmeower$client$impl$modules$skyblock$LowballerMessages$Kind[this.tab.ordinal()]) {
         case 1 -> "Your ad. {username} is the name to visit, #b your purse";
         case 2 -> "Your reply. {visitor} is who visited";
         case 3 -> "A word sometimes added on the end";
         case 4 -> "Something to end an ad with, like ! or ty";
         default -> throw new MatchException(null, null);
      };
   }

   private void startEditing(int index, String entry) {
      this.commit();
      this.editing = index;
      this.draft.setValue(entry);
      this.focusField();
      this.note = "";
   }

   private void focusField() {
      if (!this.text.isFocused(this.draft)) {
         this.text.focus(this.draft, this.draft.get().length());
      }
   }

   private void commit() {
      if (this.editing != -1) {
         int was = this.editing;
         String typed = this.draft.get();
         this.editing = -1;
         this.text.blur();
         this.selectingText = false;
         this.draft.setValue("");
         if (!typed.isBlank()) {
            if (was == -2) {
               if (!this.store.insert(this.tab, 0, typed)) {
                  this.note = "Already in the list";
               }
            } else {
               this.store.set(this.tab, was, typed);
            }

            this.lastDeleted = null;
         }
      }
   }

   private void cancel() {
      this.editing = -1;
      this.text.cancel();
      this.selectingText = false;
      this.draft.setValue("");
   }

   private void previewPane(double mouseX, double mouseY, float x, float y, float w) {
      float size = this.layout.nameSize;
      float small = this.layout.descSize;
      boolean replies = this.tab == LowballerMessages$Kind.REPLIES;
      String heading = replies ? "When someone visits" : "Next up";
      float headH = size + this.px(10.0F);
      GuiPaint.text(heading, x, GuiPaint.centredY(y, headH, size), size, this.theme.textBright());
      if (!replies) {
         this.link(mouseX, mouseY, x + w, y + headH * 0.5F, "Shuffle", false, () -> {
            this.module.reroll();
            this.workedAt = 0L;
         });
      }

      float lineY = y + headH + this.px(2.0F);
      GuiPaint.text(
         GuiPaint.fit(this.module.isEnabled() ? this.module.status() : "Lowballer is off", w, small),
         x,
         lineY,
         small,
         this.module.isEnabled() ? this.theme.accent() : this.theme.textMuted()
      );
      lineY += small + this.px(16.0F);
      float keyTop = this.contentBottom() - (small + this.px(6.0F)) * 3.0F;
      float step = size + this.px(5.0F);
      if (this.previewLines.isEmpty()) {
         GuiPaint.text(replies ? "No replies yet." : "No ads yet.", x, lineY, size, this.theme.textMuted());
      }

      for (String line : this.previewLines) {
         List<String> wrapped = GuiPaint.wrap(line, w, size, 3);
         if (lineY + wrapped.size() * step > keyTop - this.px(10.0F)) {
            break;
         }

         for (String part : wrapped) {
            GuiPaint.text(part, x, lineY, size, this.theme.text());
            lineY += step;
         }

         GuiPaint.text(line.length() + " characters", x, lineY, small, this.theme.textFaint());
         lineY += small + this.px(8.0F);
         GuiPaint.hairline(x, lineY, w, this.theme.hairline());
         lineY += this.px(10.0F);
      }

      this.keyLine(x, keyTop, w, "{username}", this.module.visitTarget());
      float var23 = keyTop + (small + this.px(6.0F));
      String purse = this.module.purseText();
      this.keyLine(x, var23, w, "#b", "?".equals(purse) ? "not on your scoreboard yet" : purse);
      var23 += small + this.px(6.0F);
      this.keyLine(x, var23, w, "{visitor}", "who visited, in replies");
   }

   private void keyLine(float x, float y, float w, String placeholder, String meaning) {
      float small = this.layout.descSize;
      GuiPaint.text(placeholder, x, y, small, this.theme.accent());
      float valueX = x + GuiPaint.width("{username}", small) + this.px(14.0F);
      GuiPaint.text(GuiPaint.fit(meaning, w - (valueX - x), small), valueX, y, small, this.theme.textMuted());
   }

   private void work() {
      long now = System.currentTimeMillis();
      if (this.workedVersion != this.store.version() || this.workedTab != this.tab || now - this.workedAt >= 1000L) {
         boolean listsChanged = this.workedVersion != this.store.version() || this.workedTab != this.tab;
         this.workedAt = now;
         this.workedVersion = this.store.version();
         this.workedTab = this.tab;
         if (this.tab == LowballerMessages$Kind.REPLIES) {
            List<String> lines = this.store.get(LowballerMessages$Kind.REPLIES);
            List<String> out = new ArrayList();

            for (int i = 0; i < Math.min(3, lines.size()); i++) {
               out.add(this.sent((String)lines.get(i)));
            }

            this.previewLines = out;
         } else {
            this.previewLines = this.module.preview(5);
         }

         if (listsChanged || this.tab == LowballerMessages$Kind.ADS) {
            this.notes = this.notes();
         }
      }
   }

   private List<String> notes() {
      List<String> entries = this.store.get(this.tab);
      List<String> out = new ArrayList(entries.size());
      if (this.tab == LowballerMessages$Kind.REPLIES) {
         for (String raw : entries) {
            String filled = this.module.fill(raw).replace("{visitor}", "Steve");
            out.add(filled.length() > 235 ? "Too long: the end is cut off" : "");
         }

         return out;
      } else if (this.tab != LowballerMessages$Kind.ADS) {
         return out;
      } else {
         List<String> filled = new ArrayList(entries.size());

         for (String raw : entries) {
            filled.add(this.module.fill(raw));
         }

         for (int i = 0; i < filled.size(); i++) {
            String line = (String)filled.get(i);
            if (line.length() > 256) {
               out.add("Too long: " + line.length() + " of 256 characters, the end is cut off");
            } else {
               String problem = "";

               for (int j = 0; j < filled.size(); j++) {
                  if (j != i && LowballerMessages.alike(line, (String)filled.get(j)) >= 0.6) {
                     problem = "Reads a lot like #" + (j + 1) + ": change a few words so they don't count as a repeat";
                     break;
                  }
               }

               out.add(problem);
            }
         }

         return out;
      }
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      this.clickX = event.x();
      this.clickShift = event.hasShiftDown();
      this.clickDoubled = doubled;
      return super.mouseClicked(event, doubled);
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (this.selectingText && this.text.isFocused(this.draft)) {
         this.text.dragCaret(this.draft, this.focusedTextX, this.layout.fieldSize, event.x());
         return true;
      } else {
         return super.mouseDragged(event, dx, dy);
      }
   }

   @Override
   protected void released(double mouseX, double mouseY) {
      this.selectingText = false;
   }

   @Override
   protected void clickedNothing(double mouseX, double mouseY) {
      this.commit();
   }

   @Override
   protected void scrolled(double mouseX, double mouseY, double amount) {
      this.scroll = Math.max(0.0F, this.scroll - (float)amount * this.px(24.0F));
   }

   public boolean charTyped(CharacterEvent event) {
      if (!this.text.isFocused(this.draft)) {
         return false;
      } else {
         this.text.insert(event.codepointAsString());
         return true;
      }
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (!this.text.isFocused(this.draft)) {
         return super.keyPressed(event);
      } else {
         int key = event.key();
         if (key == 257 || key == 335) {
            this.commit();
         } else if (key == 256) {
            this.cancel();
         } else {
            this.text.keyPressed(key, event.modifiers());
         }

         return true;
      }
   }

   public void removed() {
      this.commit();
      super.removed();
   }
}
