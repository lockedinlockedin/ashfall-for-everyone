package com.notmeower.client.gui;

import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.gui.ashfall.TextEdit;
import com.notmeower.client.gui.ashfall.TextEdit$Draft;
import com.notmeower.client.impl.inventory.InvMacroManager;
import com.notmeower.client.impl.inventory.InvMacroStore.Group;
import com.notmeower.client.impl.inventory.InvMacroStore.Profile;
import com.notmeower.client.impl.inventory.InvMacroStore.SlotRule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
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
public final class InvMacroScreen extends InvMacroPanel {
   private float scroll;
   private String confirmingDelete;
   private boolean confirmingGroupDelete;
   private boolean choosing;
   private String renamingGroup;
   private final TextEdit text = new TextEdit();
   private final StringSetting groupName = new TextEdit$Draft("");
   private float renameX;
   private float renameY;
   private float renameW;
   private float renameH;
   private double clickX;
   private static final int GROUP_NAME_LIMIT = 24;

   public InvMacroScreen(Screen parent) {
      super("Inventory Macro", parent);
   }

   public static void open() {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.setScreen(new InvMacroScreen(minecraft.screen));
   }

   @Override
   protected String title() {
      return "Inventory Macro";
   }

   @Override
   protected String motionKey() {
      return "invmacro";
   }

   @Override
   protected void paint(double mouseX, double mouseY) {
      Group showing = InvMacroManager.activeGroup();
      if (showing == null) {
         this.choosing = false;
      }

      this.titleRow(mouseX, mouseY, InvMacroManager.profiles());
      float listTop = this.groupRow(mouseX, mouseY, this.contentX(), this.headerBottom(), this.contentW(), showing);
      List<Profile> profiles = this.choosing ? InvMacroManager.profiles() : InvMacroManager.shownProfiles();
      this.list(mouseX, mouseY, this.contentX(), listTop, this.contentW(), profiles, InvMacroManager.activeProfileId(), showing);
   }

   private void titleRow(double mouseX, double mouseY, List<Profile> profiles) {
      float h = this.titleRowH();
      float y = this.titleRowY();
      float right = this.contentX() + this.contentW();
      float buttonW = this.px(104.0F);
      float gap = this.px(8.0F);
      this.button(mouseX, mouseY, right - buttonW, y, buttonW, h, "Apply", true, !profiles.isEmpty(), () -> {
         InvMacroManager.ensureActiveProfile();
         InvMacroManager.arm();
         this.onClose();
      });
      this.button(mouseX, mouseY, right - buttonW * 2.0F - gap, y, buttonW, h, "New", false, true, () -> {
         InvMacroManager.createProfile("Profile " + (profiles.size() + 1));
         this.clearConfirms();
      });
      String status = InvMacroManager.isBurstActive() ? "Running" : (InvMacroManager.isArmed() ? "Armed, open your inventory" : "");
      if (!status.isEmpty()) {
         float size = this.layout.descSize;
         GuiPaint.textRight(status, right - buttonW * 2.0F - gap * 3.0F, GuiPaint.centredY(y, h, size), size, this.theme.accent());
      }
   }

   private float groupRow(double mouseX, double mouseY, float x, float y, float w, Group showing) {
      float rowH = this.px(26.0F);
      float centre = y + rowH * 0.5F;
      float right = x + w;
      float gap = this.px(14.0F);
      float tabsRight = right;
      if (showing != null && this.renamingGroup == null) {
         String id = showing.id();
         tabsRight = this.link(mouseX, mouseY, right, centre, this.confirmingGroupDelete ? "Delete group?" : "Delete group", true, () -> {
            if (this.confirmingGroupDelete) {
               InvMacroManager.deleteGroup(id);
               this.choosing = false;
               this.scroll = 0.0F;
            }

            this.confirmingGroupDelete = !this.confirmingGroupDelete;
            this.confirmingDelete = null;
         });
         tabsRight = this.link(mouseX, mouseY, tabsRight - gap, centre, "Rename", false, () -> this.startRename(showing));
         tabsRight = this.link(mouseX, mouseY, tabsRight - gap, centre, this.choosing ? "Done" : "Choose profiles", false, () -> {
            this.choosing = !this.choosing;
            this.scroll = 0.0F;
            this.clearConfirms();
         });
         tabsRight -= gap * 2.0F;
      }

      float size = this.layout.fieldSize;
      float tabY = y;
      float tabX = this.tab(mouseX, mouseY, x, y, rowH, "All", showing == null, () -> this.show(""));

      for (Group group : InvMacroManager.groups()) {
         if (group.id().equals(this.renamingGroup)) {
            float boxW = this.px(150.0F);
            if (tabX + boxW > tabsRight && tabX > x) {
               tabX = x;
               tabY += rowH;
            }

            this.renameBox(mouseX, mouseY, tabX, tabY + this.px(2.0F), boxW, rowH - this.px(4.0F));
            tabX += boxW + gap;
         } else {
            String label = GuiPaint.fit(group.name(), this.px(160.0F), size);
            if (tabX + GuiPaint.width(label, size) > tabsRight && tabX > x) {
               tabX = x;
               tabY += rowH;
            }

            String id = group.id();
            tabX = this.tab(mouseX, mouseY, tabX, tabY, rowH, label, showing != null && showing.id().equals(id), () -> this.show(id));
         }
      }

      String add = "+ Group";
      if (tabX + GuiPaint.width(add, size) > tabsRight && tabX > x) {
         tabX = x;
         tabY += rowH;
      }

      this.tab(mouseX, mouseY, tabX, tabY, rowH, add, false, () -> {
         Group made = InvMacroManager.createGroup("Group " + (InvMacroManager.groups().size() + 1));
         this.choosing = true;
         this.scroll = 0.0F;
         this.clearConfirms();
         this.startRename(made);
      });
      float bottom = tabY + rowH;
      GuiPaint.hairline(x, bottom + this.px(4.0F), w, this.theme.hairline());
      return bottom + this.px(10.0F);
   }

   private float tab(double mouseX, double mouseY, float x, float y, float h, String label, boolean selected, Runnable action) {
      float size = this.layout.fieldSize;
      float w = GuiPaint.width(label, size);
      float padX = this.px(4.0F);
      boolean hovered = this.hovering(mouseX, mouseY, x - padX, y, w + padX * 2.0F, h);
      int ink = selected ? this.theme.accent() : (hovered ? this.theme.textBright() : this.theme.textMuted());
      GuiPaint.text(label, x, GuiPaint.centredY(y, h, size), size, ink);
      if (selected) {
         GuiPaint.round(x, y + h - this.px(3.0F), w, this.px(2.0F), this.px(1.0F), this.theme.accent());
      }

      this.hit(x - padX, y, w + padX * 2.0F, h, action);
      return x + w + this.px(18.0F);
   }

   private void renameBox(double mouseX, double mouseY, float x, float y, float w, float h) {
      this.renameX = x;
      this.renameY = y;
      this.renameW = w;
      this.renameH = h;
      float textX = x + this.px(10.0F);
      this.fieldBox(mouseX, mouseY, x, y, w, h, true);
      this.text.render(this.groupName, textX, y, w - this.px(20.0F), h, this.layout.fieldSize, this.theme, true);
      this.hit(x, y, w, h, () -> this.text.placeCaret(this.groupName, textX, this.layout.fieldSize, this.clickX, false));
   }

   private void show(String groupId) {
      InvMacroManager.setActiveGroup(groupId);
      this.choosing = false;
      this.scroll = 0.0F;
      this.clearConfirms();
   }

   private void startRename(Group group) {
      this.clearConfirms();
      this.renamingGroup = group.id();
      this.groupName.setValue(group.name());
      this.text.focus(this.groupName, group.name().length());
   }

   private void finishRename() {
      if (this.renamingGroup != null) {
         String name = this.groupName.get().trim();
         int points = name.codePointCount(0, name.length());
         if (points > 24) {
            name = name.substring(0, name.offsetByCodePoints(0, 24)).trim();
         }

         InvMacroManager.renameGroup(this.renamingGroup, name);
         this.renamingGroup = null;
         this.text.blur();
      }
   }

   private void clearConfirms() {
      this.confirmingDelete = null;
      this.confirmingGroupDelete = false;
   }

   private void list(double mouseX, double mouseY, float x, float y, float w, List<Profile> profiles, String activeId, Group showing) {
      float viewH = Math.max(this.px(40.0F), this.contentBottom() - y);
      if (!profiles.isEmpty()) {
         float rowH = this.px(44.0F);
         float contentHeight = profiles.size() * rowH;
         this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, contentHeight - viewH), this.scroll));
         SkijaRenderer.pushScissor(x - this.px(8.0F), y, w + this.px(16.0F), viewH);
         float rowY = y - this.scroll;

         for (Profile profile : profiles) {
            if (rowY + rowH >= y && rowY <= y + viewH) {
               this.row(mouseX, mouseY, x, rowY, w, rowH, profile, profile.id().equals(activeId), showing, y, viewH);
            }

            rowY += rowH;
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(x + w + this.px(4.0F), y, this.px(2.5F), viewH, contentHeight, this.scroll, this.theme.accent(0.5F));
      } else {
         String empty = !this.choosing && showing != null ? "Nothing in " + showing.name() + " yet. Choose profiles to add some." : "No profiles yet.";
         GuiPaint.text(empty, x, y + this.px(6.0F), this.layout.nameSize, this.theme.textMuted());
      }
   }

   private void row(double mouseX, double mouseY, float x, float y, float w, float h, Profile profile, boolean active, Group showing, float clipY, float clipH) {
      boolean live = y >= clipY - 0.5F && y + h <= clipY + clipH + 0.5F;
      boolean pointerInList = mouseY >= clipY && mouseY <= clipY + clipH;
      boolean hovered = pointerInList && this.hovering(mouseX, mouseY, x - this.px(8.0F), y, w + this.px(16.0F), h);
      if (hovered) {
         GuiPaint.round(x - this.px(8.0F), y + this.px(1.0F), w + this.px(16.0F), h - this.px(2.0F), this.px(4.0F), this.theme.rowHover());
      }

      if (active) {
         GuiPaint.round(x - this.px(8.0F), y + h * 0.28F, this.px(2.0F), h * 0.44F, this.px(1.0F), this.theme.accent());
      }

      String id = profile.id();
      boolean choosingRow = this.choosing && showing != null;
      boolean member = choosingRow && showing.profileIds().contains(id);
      float centre = y + h * 0.5F;
      float right = x + w;
      float gap = this.px(14.0F);
      float linksLeft = right;
      if (choosingRow) {
         String groupId = showing.id();
         Runnable toggle = () -> {
            this.clearConfirms();
            InvMacroManager.setInGroup(groupId, id, !member);
         };
         if (live) {
            this.hit(x - this.px(8.0F), y, w + this.px(16.0F), h, toggle);
            linksLeft = this.link(mouseX, mouseY, right, centre, member ? "Remove" : "Add", false, toggle);
         }
      } else {
         if (live) {
            this.hit(x - this.px(8.0F), y, w + this.px(16.0F), h, () -> {
               this.clearConfirms();
               InvMacroManager.setActiveProfile(id);
            });
         }

         boolean confirming = id.equals(this.confirmingDelete);
         if (live) {
            linksLeft = this.link(mouseX, mouseY, right, centre, confirming ? "Delete?" : "Delete", true, () -> {
               if (confirming) {
                  InvMacroManager.deleteProfile(id);
                  this.confirmingDelete = null;
               } else {
                  this.confirmingDelete = id;
               }

               this.confirmingGroupDelete = false;
            });
            linksLeft = this.link(mouseX, mouseY, linksLeft - gap, centre, "Copy", false, () -> {
               this.clearConfirms();
               InvMacroManager.copyProfile(id);
            });
            linksLeft = this.link(mouseX, mouseY, linksLeft - gap, centre, "Edit", false, () -> {
               this.clearConfirms();
               Minecraft.getInstance().setScreen(new InvMacroEditorScreen(this, id));
            });
         }
      }

      int pinned = 0;

      for (SlotRule rule : profile.rules()) {
         if (rule.enabled() && rule.itemId() != null && !rule.itemId().isBlank()) {
            pinned++;
         }
      }

      float nameSize = this.layout.nameSize;
      String name = GuiPaint.fit(profile.name(), (linksLeft - x) * 0.6F, nameSize);
      int nameInk = choosingRow && !member ? this.theme.textMuted() : (active ? this.theme.accent() : this.theme.textBright());
      GuiPaint.text(name, x, GuiPaint.centredY(y, h, nameSize), nameSize, nameInk);
      String note = pinned + (pinned == 1 ? " slot" : " slots");
      if (showing == null) {
         List<String> in = InvMacroManager.groupNamesOf(id);
         if (!in.isEmpty()) {
            note = note + "  ·  " + String.join(", ", in);
         }
      }

      float noteSize = this.layout.descSize;
      float noteX = x + GuiPaint.width(name, nameSize) + this.px(12.0F);
      GuiPaint.text(
         GuiPaint.fit(note, Math.max(0.0F, linksLeft - gap - noteX), noteSize), noteX, GuiPaint.centredY(y, h, noteSize), noteSize, this.theme.textMuted()
      );
      GuiPaint.hairline(x, y + h - 1.0F, w, this.theme.hairline());
   }

   @Override
   protected void scrolled(double mouseX, double mouseY, double amount) {
      this.scroll = Math.max(0.0F, this.scroll - (float)amount * this.px(24.0F));
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      this.clickX = event.x();
      if (this.renamingGroup != null && event.button() == 0 && !this.hovering(event.x(), event.y(), this.renameX, this.renameY, this.renameW, this.renameH)) {
         this.finishRename();
      }

      return super.mouseClicked(event, doubled);
   }

   @Override
   protected void clickedNothing(double mouseX, double mouseY) {
      this.clearConfirms();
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
      if (this.renamingGroup == null) {
         return super.keyPressed(event);
      } else {
         int key = event.key();
         if (key == 257 || key == 335) {
            this.finishRename();
         } else if (key == 256) {
            this.renamingGroup = null;
            this.text.cancel();
         } else {
            this.text.keyPressed(key, event.modifiers());
         }

         return true;
      }
   }
}
