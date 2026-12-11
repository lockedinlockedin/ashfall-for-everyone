package com.notmeower.client.gui;

import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.gui.InvMacroEditorScreen.1;
import com.notmeower.client.gui.InvMacroEditorScreen.2;
import com.notmeower.client.gui.InvMacroEditorScreen.Cell;
import com.notmeower.client.gui.InvMacroEditorScreen.Snapshot;
import com.notmeower.client.gui.ashfall.GuiLayout;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.gui.ashfall.TextEdit;
import com.notmeower.client.gui.ashfall.TextEdit$Draft;
import com.notmeower.client.impl.inventory.InvItemCatalog;
import com.notmeower.client.impl.inventory.InvItemIcons;
import com.notmeower.client.impl.inventory.InvMacroManager;
import com.notmeower.client.impl.inventory.InvItemCatalog.Entry;
import com.notmeower.client.impl.inventory.InvItemIcons.Icon;
import com.notmeower.client.impl.inventory.InvMacroStore.ChatRule;
import com.notmeower.client.impl.inventory.InvMacroStore.Profile;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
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
public final class InvMacroEditorScreen extends InvMacroPanel {
   private static final int FIRST_SLOT = 9;
   private static final int LAST_SLOT = 44;
   private static final int HOTBAR_START = 36;
   private final String profileId;
   private final List<Cell> cells = new ArrayList();
   private String selectedItemId = "";
   private final TextEdit text = new TextEdit();
   private final StringSetting nameDraft = new 1(this, "");
   private final StringSetting triggerDraft = new TextEdit$Draft("");
   private final StringSetting searchDraft = new 2(this, "");
   private float focusedTextX;
   private boolean selectingText;
   private double clickX;
   private boolean clickShift;
   private boolean clickDoubled;
   private int editingTrigger = -1;
   private static final int NAME_LIMIT = 32;
   private final List<Snapshot> undo = new ArrayList();
   private final List<Snapshot> redo = new ArrayList();
   private static final int HISTORY = 100;
   private List<Entry> filtered = List.of();
   private List<Entry> filteredFrom;
   private float paletteScroll;
   private float paletteContentHeight;
   private String hoveredId = "";
   private String draggingItemId = "";
   private int draggingSourceSlot = -1;

   public InvMacroEditorScreen(Screen parent, String profileId) {
      super("Inventory Macro", parent);
      this.profileId = profileId;
   }

   protected void init() {
      this.refreshFilter();
   }

   @Override
   protected String title() {
      Profile profile = InvMacroManager.profile(this.profileId);
      return profile == null ? "Layout" : profile.name();
   }

   @Override
   protected String motionKey() {
      return "invmacroedit";
   }

   @Override
   protected void paint(double mouseX, double mouseY) {
      InvItemIcons.beginFrame();
      this.cells.clear();
      this.hoveredId = "";
      Profile profile = InvMacroManager.profile(this.profileId);
      if (profile == null) {
         float size = GuiLayout.text(this.px(9.0F));
         GuiPaint.text("This layout has been deleted.", this.contentX(), this.headerBottom(), size, this.theme.warn());
      } else {
         this.titleRow(mouseX, mouseY, profile);
         float x = this.contentX();
         float w = this.contentW();
         float gap = this.px(16.0F);
         float leftW = w * 0.56F - gap * 0.5F;
         float rightX = x + leftW + gap;
         float rightW = w - leftW - gap;
         float top = this.headerBottom();
         float belowGrid = this.grid(mouseX, mouseY, profile, x, top, leftW);
         this.triggers(mouseX, mouseY, profile, x, belowGrid, leftW);
         this.palette(mouseX, mouseY, rightX, top, rightW);
         this.heldPreview(mouseX, mouseY);
      }
   }

   private void heldPreview(double mouseX, double mouseY) {
      String held = !this.draggingItemId.isBlank() ? this.draggingItemId : this.selectedItemId;
      if (!held.isBlank()) {
         float size = this.layout.fieldSize;
         String label = display(held);
         float icon = this.px(18.0F);
         float padX = this.px(7.0F);
         float gap = this.px(6.0F);
         float width = padX * 2.0F + icon + gap + GuiPaint.width(label, size);
         float height = this.px(26.0F);
         float x = (float)mouseX + this.px(12.0F);
         float y = (float)mouseY - height - this.px(4.0F);
         x = Math.min(x, this.layout.panelRight() - width - this.px(6.0F));
         y = Math.max(y, this.layout.panelY + this.px(6.0F));
         SkijaRenderer.dropShadow(x, y, width, height, this.px(10.0F), 1.0F, this.px(5.0F));
         GuiPaint.round(x, y, width, height, this.px(5.0F), this.theme.menu());
         GuiPaint.border(x, y, width, height, this.px(5.0F), Math.max(1.0F, this.layout.unit), this.theme.accent(0.7F));
         float iconY = y + (height - icon) * 0.5F;
         if (!this.drawIcon(held, x + padX, iconY, icon)) {
            String code = code(held);
            GuiPaint.text(code, x + padX + (icon - GuiPaint.width(code, size)) * 0.5F, GuiPaint.centredY(y, height, size), size, this.theme.textBright());
         }

         GuiPaint.text(label, x + padX + icon + gap, GuiPaint.centredY(y, height, size), size, this.theme.textBright());
      }
   }

   private void titleRow(double mouseX, double mouseY, Profile profile) {
      float h = this.titleRowH();
      float y = this.titleRowY();
      float buttonW = this.px(150.0F);
      float undoW = this.px(90.0F);
      float gap = this.layout.gridGap;
      float right = this.contentX() + this.contentW();
      this.button(mouseX, mouseY, right - buttonW, y, buttonW, h, "Done", false, true, () -> this.onClose());
      this.button(
         mouseX,
         mouseY,
         right - buttonW * 2.0F - gap,
         y,
         buttonW,
         h,
         "Import inventory",
         false,
         true,
         () -> this.edit(() -> InvMacroManager.importCurrentInventory(this.profileId))
      );
      this.button(mouseX, mouseY, right - buttonW * 2.0F - undoW - gap * 2.0F, y, undoW, h, "Undo", false, !this.undo.isEmpty(), this::undo);
      float nameW = Math.min(this.px(220.0F), right - buttonW * 2.0F - undoW - gap * 2.0F - this.contentX() - this.px(10.0F));
      if (this.text.isFocused(this.nameDraft)) {
         this.textBox(mouseX, mouseY, this.contentX(), y, nameW, h, this.nameDraft, "name");
      } else {
         this.hit(this.contentX(), this.titleTop(), nameW, h, () -> {
            this.nameDraft.setValue(profile.name());
            this.focusBox(this.nameDraft);
         });
      }
   }

   private void textBox(double mouseX, double mouseY, float x, float y, float w, float h, StringSetting draft, String placeholder) {
      float textX = x + this.px(10.0F);
      if (this.text.isFocused(draft)) {
         this.focusedTextX = textX;
         this.fieldBox(mouseX, mouseY, x, y, w, h, true);
         this.text.render(draft, textX, y, w - this.px(20.0F), h, this.layout.fieldSize, this.theme, true);
      } else {
         this.field(mouseX, mouseY, x, y, w, h, draft.get(), placeholder, false);
      }

      this.hit(x, y, w, h, () -> this.clickBox(draft, textX));
   }

   private void clickBox(StringSetting draft, float textX) {
      boolean already = this.text.isFocused(draft);
      if (!already) {
         this.focusBox(draft);
      }

      float size = this.layout.fieldSize;
      if (this.clickDoubled && already) {
         this.text.selectWord(draft, textX, size, this.clickX);
         this.selectingText = false;
      } else {
         this.text.placeCaret(draft, textX, size, this.clickX, this.clickShift && already);
         this.selectingText = true;
      }
   }

   private void focusBox(StringSetting draft) {
      if (this.text.isFocused(this.nameDraft) && draft != this.nameDraft) {
         this.saveName();
      }

      this.text.focus(draft, draft.get().length());
   }

   private void blurBoxes() {
      if (this.text.isFocused(this.nameDraft)) {
         this.saveName();
      }

      this.text.blur();
      this.selectingText = false;
   }

   private Snapshot snapshot() {
      Profile profile = InvMacroManager.profile(this.profileId);
      return profile == null ? null : new Snapshot(profile, InvMacroManager.chatRulesForProfile(this.profileId));
   }

   private void edit(Runnable change) {
      Snapshot before = this.snapshot();
      change.run();
      if (before != null && !before.equals(this.snapshot())) {
         this.undo.add(before);
         if (this.undo.size() > 100) {
            this.undo.remove(0);
         }

         this.redo.clear();
         this.text.forgetHistory();
      }
   }

   private void undo() {
      this.travel(this.undo, this.redo);
   }

   private void redo() {
      this.travel(this.redo, this.undo);
   }

   private void travel(List<Snapshot> from, List<Snapshot> to) {
      Snapshot now = this.snapshot();
      if (!from.isEmpty() && now != null) {
         to.add(now);
         Snapshot back = (Snapshot)from.remove(from.size() - 1);
         InvMacroManager.replace(back.profile(), back.triggers());
         this.stopEditingTrigger();
      }
   }

   private float grid(double mouseX, double mouseY, Profile profile, float x, float y, float w) {
      float size = this.layout.descSize;
      this.section("Layout", x, y);
      float top = this.sectionBottom(y);
      float gap = this.layout.gridGap * 0.6F;
      float cell = Math.min(this.px(52.0F), (w - gap * 8.0F) / 9.0F);
      float pitch = cell + gap;

      for (int row = 0; row < 3; row++) {
         for (int column = 0; column < 9; column++) {
            this.drawCell(mouseX, mouseY, profile, 9 + row * 9 + column, x + column * pitch, top + row * pitch, cell);
         }
      }

      float hotbarY = top + 3.0F * pitch + this.px(8.0F);

      for (int column = 0; column < 9; column++) {
         this.drawCell(mouseX, mouseY, profile, 36 + column, x + column * pitch, hotbarY, cell);
      }

      float below = hotbarY + cell + this.px(9.0F);
      String readout = !this.hoveredId.isBlank() ? display(this.hoveredId) : (this.selectedItemId.isBlank() ? "" : "Holding " + display(this.selectedItemId));
      GuiPaint.text(GuiPaint.fit(readout, w, size), x, below, size, this.hoveredId.isBlank() ? this.theme.textMuted() : this.theme.accent());
      float toggleY = below + this.px(14.0F);
      this.vanillaToggle(mouseX, mouseY, profile, x, toggleY, w);
      return toggleY + this.px(38.0F);
   }

   private void drawCell(double mouseX, double mouseY, Profile profile, int menuSlot, float x, float y, float size) {
      this.cells.add(new Cell(menuSlot, x, y, size));
      String id = InvMacroManager.ruleFor(profile, menuSlot);
      boolean assigned = !id.isBlank();
      boolean hovered = this.hovering(mouseX, mouseY, x, y, size, size);
      if (hovered && assigned) {
         this.hoveredId = id;
      }

      boolean dropTarget = hovered && (!this.draggingItemId.isBlank() || !this.selectedItemId.isBlank());
      float radius = this.px(3.0F);
      int fill;
      if (dropTarget) {
         fill = this.theme.accent(0.22F);
      } else if (assigned) {
         fill = hovered ? this.theme.rowHover() : this.theme.rowActive();
      } else {
         fill = hovered ? this.theme.fieldHover() : this.theme.field();
      }

      GuiPaint.round(x, y, size, size, radius, fill);
      GuiPaint.border(
         x,
         y,
         size,
         size,
         radius,
         dropTarget ? Math.max(1.5F, this.layout.unit * 2.0F) : Math.max(1.0F, this.layout.unit),
         dropTarget
            ? this.theme.accent()
            : (assigned ? this.theme.accent(hovered ? 0.9F : 0.55F) : (hovered ? this.theme.fieldBorderActive() : this.theme.fieldBorder()))
      );
      if (assigned) {
         if (!this.drawIcon(id, x + size * 0.16F, y + size * 0.16F, size * 0.68F)) {
            float codeSize = this.layout.descSize;
            String code = code(id);
            GuiPaint.text(code, x + (size - GuiPaint.width(code, codeSize)) * 0.5F, GuiPaint.centredY(y, size, codeSize), codeSize, this.theme.textBright());
         }
      }
   }

   private boolean drawIcon(String id, float x, float y, float size) {
      Icon icon = InvItemIcons.icon(id);
      if (icon != null && icon.image() != null) {
         SkijaRenderer.imageRect(icon.image(), icon.x(), icon.y(), icon.w(), icon.h(), x, y, size, size, 0.0F);
         if (icon.hat()) {
            SkijaRenderer.imageRect(icon.image(), 40.0F, 8.0F, 8.0F, 8.0F, x, y, size, size, 0.0F);
         }

         return true;
      } else {
         return false;
      }
   }

   private void vanillaToggle(double mouseX, double mouseY, Profile profile, float x, float y, float w) {
      float h = this.layout.switchH;
      GuiPaint.toggle(x, y, this.layout, profile.allowVanillaIds() ? 1.0F : 0.0F, this.theme);
      this.hit(
         x,
         y - this.px(3.0F),
         w * 0.6F,
         h + this.px(6.0F),
         () -> this.edit(() -> InvMacroManager.setAllowVanillaIds(this.profileId, !profile.allowVanillaIds()))
      );
      float size = this.layout.labelSize;
      GuiPaint.text("Match plain Minecraft items too", x + this.layout.switchW + this.px(7.0F), GuiPaint.centredY(y, h, size), size, this.theme.textLabel());
   }

   private void triggers(double mouseX, double mouseY, Profile profile, float x, float y, float w) {
      this.section("Chat triggers", x, y);
      float h = this.layout.fieldH;
      float row = this.sectionBottom(y);
      float buttonW = this.px(70.0F);
      float gap = this.layout.gridGap * 0.6F;
      float fieldW = w - buttonW * 2.0F - gap * 2.0F;
      List<ChatRule> rules = InvMacroManager.chatRulesForProfile(this.profileId);
      if (this.editingTrigger >= rules.size()) {
         this.stopEditingTrigger();
      }

      this.textBox(mouseX, mouseY, x, row, fieldW, h, this.triggerDraft, "when chat says...");
      this.button(
         mouseX,
         mouseY,
         x + fieldW + gap,
         row,
         buttonW,
         h,
         this.editingTrigger >= 0 ? "Save" : "Add",
         false,
         !this.triggerDraft.get().isBlank(),
         this::commitTrigger
      );
      this.button(mouseX, mouseY, x + fieldW + buttonW + gap * 2.0F, row, buttonW, h, "Clear", false, !rules.isEmpty(), () -> {
         this.stopEditingTrigger();
         this.edit(() -> InvMacroManager.clearChatRules(this.profileId));
      });
      float listY = row + h + this.px(6.0F);
      float listH = Math.max(this.px(20.0F), this.contentBottom() - listY);
      float size = this.layout.fieldSize;
      if (rules.isEmpty()) {
         GuiPaint.text("None", x, listY + this.px(4.0F), size, this.theme.textFaint());
      } else {
         float entryH = this.layout.optionH;
         int fits = Math.max(0, (int)(listH / entryH));

         for (int i = 0; i < Math.min(fits, rules.size()); i++) {
            float rowY = listY + i * entryH;
            int index = i;
            String said = ((ChatRule)rules.get(i)).containsText();
            float textW = w - this.px(90.0F);
            boolean hovered = this.hovering(mouseX, mouseY, x, rowY, textW, entryH);
            int ink = i == this.editingTrigger ? this.theme.accent() : (hovered ? this.theme.textBright() : this.theme.text());
            GuiPaint.text(GuiPaint.fit("\"" + said + "\"", textW, size), x, GuiPaint.centredY(rowY, entryH, size), size, ink);
            this.hit(x, rowY, textW, entryH, () -> {
               this.editingTrigger = index;
               this.triggerDraft.setValue(said);
               this.focusBox(this.triggerDraft);
            });
            this.link(mouseX, mouseY, x + w, rowY + entryH * 0.5F, "Remove", true, () -> {
               this.stopEditingTrigger();
               this.edit(() -> InvMacroManager.removeChatRule(this.profileId, index));
            });
            GuiPaint.hairline(x, rowY + entryH - 1.0F, w, this.theme.hairline());
         }

         if (rules.size() > fits) {
            GuiPaint.text("+" + (rules.size() - fits) + " more", x, listY + fits * entryH + this.px(3.0F), size, this.theme.textFaint());
         }
      }
   }

   private void commitTrigger() {
      String typed = this.triggerDraft.get().trim();
      if (!typed.isBlank()) {
         Profile profile = InvMacroManager.profile(this.profileId);
         List<ChatRule> rules = new ArrayList(InvMacroManager.chatRulesForProfile(this.profileId));
         boolean duplicate = false;

         for (int i = 0; i < rules.size(); i++) {
            if (i != this.editingTrigger && ((ChatRule)rules.get(i)).containsText().trim().equalsIgnoreCase(typed)) {
               duplicate = true;
               break;
            }
         }

         if (profile != null && !duplicate) {
            if (this.editingTrigger >= 0 && this.editingTrigger < rules.size()) {
               ChatRule old = (ChatRule)rules.get(this.editingTrigger);
               rules.set(this.editingTrigger, new ChatRule(typed, this.profileId, old.enabled()));
               this.edit(() -> InvMacroManager.replace(profile, rules));
            } else {
               this.edit(() -> InvMacroManager.addChatRule(this.profileId, typed));
            }
         }

         this.editingTrigger = -1;
         this.triggerDraft.setValue("");
         if (this.text.isFocused(this.triggerDraft)) {
            this.text.forgetHistory();
         }
      }
   }

   private void stopEditingTrigger() {
      if (this.editingTrigger >= 0) {
         this.editingTrigger = -1;
         this.triggerDraft.setValue("");
         if (this.text.isFocused(this.triggerDraft)) {
            this.text.forgetHistory();
         }
      }
   }

   static String chatLine(String pasted) {
      return pasted == null ? "" : pasted.replaceAll("§.", "").replaceAll("[\\r\\n\\t]+", " ");
   }

   private void section(String name, float x, float y) {
      GuiPaint.text(name, x, y, this.layout.labelSize, this.theme.textMuted());
   }

   private float sectionBottom(float y) {
      return y + this.layout.labelSize + this.px(8.0F);
   }

   private void palette(double mouseX, double mouseY, float x, float y, float w) {
      if (InvItemCatalog.catalog() != this.filteredFrom) {
         float keep = this.paletteScroll;
         this.refreshFilter();
         this.paletteScroll = keep;
      }

      this.section("Items", x, y);
      if (!InvItemCatalog.skyblockLoaded()) {
         float note = this.layout.descSize;
         GuiPaint.textRight("loading item list...", x + w, y, note, this.theme.textFaint());
      }

      float top = this.sectionBottom(y);
      float fieldH = this.layout.fieldH;
      this.textBox(mouseX, mouseY, x, top, w, fieldH, this.searchDraft, "Search items");
      float listY = top + fieldH + this.px(6.0F);
      float listH = Math.max(this.px(60.0F), this.contentBottom() - listY);
      GuiPaint.round(x, listY, w, listH, this.px(4.0F), this.theme.drawer());
      float rowH = this.layout.optionH;
      this.paletteContentHeight = this.filtered.size() * rowH + this.px(8.0F);
      this.paletteScroll = Math.max(0.0F, Math.min(Math.max(0.0F, this.paletteContentHeight - listH), this.paletteScroll));
      float size = this.layout.fieldSize;
      if (this.filtered.isEmpty()) {
         String empty = this.searchDraft.get().isBlank() ? "No items." : "Nothing matches that.";
         GuiPaint.text(empty, x + (w - GuiPaint.width(empty, size)) * 0.5F, listY + listH * 0.5F - size * 0.5F, size, this.theme.textFaint());
      } else {
         SkijaRenderer.pushScissor(x, listY, w, listH);
         float rowY = listY + this.px(4.0F) - this.paletteScroll;

         for (Entry entry : this.filtered) {
            if (rowY + rowH >= listY && rowY <= listY + listH) {
               boolean visible = mouseY >= listY && mouseY <= listY + listH;
               boolean hovered = visible && this.hovering(mouseX, mouseY, x + this.px(3.0F), rowY, w - this.px(9.0F), rowH);
               boolean chosen = entry.id().equals(this.selectedItemId);
               if (chosen || hovered) {
                  GuiPaint.round(
                     x + this.px(3.0F), rowY, w - this.px(9.0F), rowH, this.px(3.0F), chosen ? this.theme.menuRowSelected() : this.theme.menuRowHover()
                  );
               }

               float iconSize = rowH * 0.72F;
               float textX = x + this.px(10.0F);
               if (this.drawIcon(entry.id(), textX, rowY + (rowH - iconSize) * 0.5F, iconSize)) {
                  textX += iconSize + this.px(6.0F);
               }

               GuiPaint.text(
                  GuiPaint.fit(display(entry.id()), x + w - this.px(10.0F) - textX, size),
                  textX,
                  GuiPaint.centredY(rowY, rowH, size),
                  size,
                  chosen ? this.theme.textBright() : (entry.skyblock() ? this.theme.accent() : this.theme.textLabel())
               );
               if (visible) {
                  String id = entry.id();
                  this.hit(x + this.px(3.0F), rowY, w - this.px(9.0F), rowH, () -> {
                     this.selectedItemId = id;
                     this.draggingItemId = id;
                     this.draggingSourceSlot = -1;
                  });
               }
            }

            rowY += rowH;
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(x + w - this.px(4.0F), listY, this.px(2.5F), listH, this.paletteContentHeight, this.paletteScroll, this.theme.accent(0.5F));
      }
   }

   private static String display(String id) {
      if (id == null) {
         return "";
      } else {
         int colon = id.indexOf(58);
         return colon >= 0 && id.regionMatches(true, 0, "minecraft:", 0, 10) ? id.substring(colon + 1) : id;
      }
   }

   static String code(String id) {
      String clean = display(id).replace('/', '_').toUpperCase(Locale.ROOT);
      String[] words = clean.split("_");
      int real = 0;

      for (String word : words) {
         if (!word.isBlank()) {
            real++;
         }
      }

      if (real >= 3) {
         StringBuilder out = new StringBuilder();

         for (String wordx : words) {
            if (!wordx.isBlank() && out.length() < 4) {
               out.append(wordx.charAt(0));
            }
         }

         return out.toString();
      } else {
         String joined = clean.replace("_", "");
         return joined.length() <= 4 ? joined : joined.substring(0, 4);
      }
   }

   private void refreshFilter() {
      List<Entry> all = InvItemCatalog.catalog();
      this.filteredFrom = all;
      if (this.searchDraft.get().isBlank()) {
         this.filtered = all;
         this.paletteScroll = 0.0F;
      } else {
         String query = this.searchDraft.get().toLowerCase(Locale.ROOT);
         List<Entry> out = new ArrayList();

         for (Entry entry : all) {
            if (entry.id().toLowerCase(Locale.ROOT).contains(query)) {
               out.add(entry);
            }
         }

         this.filtered = out;
         this.paletteScroll = 0.0F;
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
      StringSetting focused = this.text.target();
      if (this.selectingText && focused != null) {
         this.text.dragCaret(focused, this.focusedTextX, this.layout.fieldSize, event.x());
         return true;
      } else {
         return super.mouseDragged(event, dx, dy);
      }
   }

   @Override
   protected void clickedNothing(double mouseX, double mouseY) {
      this.blurBoxes();

      for (Cell cell : this.cells) {
         if (this.hovering(mouseX, mouseY, cell.x(), cell.y(), cell.size(), cell.size())) {
            if (!this.selectedItemId.isBlank()) {
               String held = this.selectedItemId;
               this.edit(() -> InvMacroManager.assignRule(this.profileId, cell.menuSlot(), held));
               return;
            }

            String existing = InvMacroManager.ruleFor(InvMacroManager.profile(this.profileId), cell.menuSlot());
            if (!existing.isBlank()) {
               this.draggingItemId = existing;
               this.draggingSourceSlot = cell.menuSlot();
            }

            return;
         }
      }
   }

   @Override
   protected boolean rightClicked(double mouseX, double mouseY) {
      for (Cell cell : this.cells) {
         if (this.hovering(mouseX, mouseY, cell.x(), cell.y(), cell.size(), cell.size())) {
            this.edit(() -> InvMacroManager.assignRule(this.profileId, cell.menuSlot(), ""));
            return true;
         }
      }

      this.selectedItemId = "";
      this.draggingItemId = "";
      this.draggingSourceSlot = -1;
      return true;
   }

   @Override
   protected void released(double mouseX, double mouseY) {
      this.selectingText = false;
      if (!this.draggingItemId.isBlank()) {
         String carried = this.draggingItemId;
         int source = this.draggingSourceSlot;

         for (Cell cell : this.cells) {
            if (this.hovering(mouseX, mouseY, cell.x(), cell.y(), cell.size(), cell.size())) {
               this.edit(() -> {
                  InvMacroManager.assignRule(this.profileId, cell.menuSlot(), carried);
                  if (source >= 9 && source <= 44 && source != cell.menuSlot()) {
                     InvMacroManager.assignRule(this.profileId, source, "");
                  }
               });
               break;
            }
         }

         this.draggingItemId = "";
         this.draggingSourceSlot = -1;
      }
   }

   @Override
   protected void scrolled(double mouseX, double mouseY, double amount) {
      this.paletteScroll = Math.max(0.0F, this.paletteScroll - (float)amount * this.px(30.0F));
   }

   public boolean charTyped(CharacterEvent event) {
      if (this.text.target() == null) {
         return false;
      } else {
         this.text.insert(event.codepointAsString());
         return true;
      }
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      boolean control = event.hasControlDownWithQuirk();
      boolean undoKey = control && key == 90 && !event.hasShiftDown();
      boolean redoKey = control && (key == 89 || key == 90 && event.hasShiftDown());
      StringSetting focused = this.text.target();
      if (focused != null) {
         if (key == 257 || key == 335) {
            if (focused == this.nameDraft) {
               this.blurBoxes();
            } else if (focused == this.triggerDraft) {
               this.commitTrigger();
            } else {
               if (!this.searchDraft.get().isBlank() && !this.filtered.isEmpty()) {
                  this.selectedItemId = ((Entry)this.filtered.get(0)).id();
               }

               this.blurBoxes();
            }

            return true;
         }

         if (key == 256) {
            if (focused == this.triggerDraft) {
               this.stopEditingTrigger();
            }

            this.text.cancel();
            this.selectingText = false;
            return true;
         }

         if (control && key == 86 && focused == this.triggerDraft) {
            this.text.paste(chatLine(Minecraft.getInstance().keyboardHandler.getClipboard()));
            return true;
         }

         boolean boxHistory = undoKey ? this.text.canUndo() : !redoKey || this.text.canRedo();
         if (boxHistory && this.text.keyPressed(key, event.modifiers())) {
            return true;
         }
      }

      if (undoKey) {
         this.undo();
         return true;
      } else if (redoKey) {
         this.redo();
         return true;
      } else {
         return focused != null || super.keyPressed(event);
      }
   }

   private void saveName() {
      String name = this.nameDraft.get().trim();
      this.nameDraft.setValue("");
      if (!name.isBlank()) {
         this.edit(() -> InvMacroManager.renameProfile(this.profileId, name));
      }
   }
}
