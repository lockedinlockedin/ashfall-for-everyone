package com.notmeower.client.gui;

import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.impl.modules.render.ChatModule;
import com.notmeower.client.impl.utils.ChatBlacklist;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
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
public final class ChatBlacklistScreen extends InvMacroPanel {
   private static final int NEW = -2;
   private static final int NONE = -1;
   private static final int MAX_LENGTH = 512;
   private float scroll;
   private int editing = -1;
   private String buffer = "";
   private String note = "";

   public ChatBlacklistScreen(Screen parent) {
      super("Chat Blacklist", parent);
   }

   @Override
   protected String title() {
      return "Chat Blacklist";
   }

   @Override
   protected String motionKey() {
      return "chatblacklist";
   }

   @Override
   protected void paint(double mouseX, double mouseY) {
      List<String> entries = ChatBlacklist.entries();
      this.titleRow(mouseX, mouseY, entries);
      this.list(mouseX, mouseY, this.contentX(), this.headerBottom(), this.contentW(), entries);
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
         this.buffer = "";
         this.scroll = 0.0F;
         this.note = "";
      });
      this.button(mouseX, mouseY, right - addW - gap - defaultsW, y, defaultsW, h, "Add defaults", false, true, () -> {
         this.commit();
         int added = ChatBlacklist.addDefaults();
         if (added > 0) {
            ChatModule.forgetBlacklisted(Minecraft.getInstance());
         }

         this.note = added == 0 ? "Defaults already added" : "Added " + added;
      });
      String status = !this.note.isEmpty() ? this.note : entries.size() + (entries.size() == 1 ? " message" : " messages");
      float size = this.layout.descSize;
      GuiPaint.textRight(
         status, right - addW - defaultsW - gap * 3.0F, GuiPaint.centredY(y, h, size), size, this.note.isEmpty() ? this.theme.textMuted() : this.theme.accent()
      );
   }

   private void list(double mouseX, double mouseY, float x, float y, float w, List<String> entries) {
      float viewH = Math.max(this.px(40.0F), this.contentBottom() - y);
      int rows = entries.size() + (this.editing == -2 ? 1 : 0);
      if (rows == 0) {
         GuiPaint.text("Nothing blacklisted yet.", x, y + this.px(6.0F), this.layout.nameSize, this.theme.textMuted());
      } else {
         float rowH = this.px(36.0F);
         float contentHeight = rows * rowH;
         this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, contentHeight - viewH), this.scroll));
         SkijaRenderer.pushScissor(x - this.px(8.0F), y, w + this.px(16.0F), viewH);
         float rowY = y - this.scroll;
         if (this.editing == -2) {
            if (rowY + rowH >= y && rowY <= y + viewH) {
               this.fieldRow(mouseX, mouseY, x, rowY, w, rowH);
            }

            rowY += rowH;
         }

         for (int i = 0; i < entries.size(); i++) {
            if (rowY + rowH >= y && rowY <= y + viewH) {
               if (i == this.editing) {
                  this.fieldRow(mouseX, mouseY, x, rowY, w, rowH);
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

   private void row(double mouseX, double mouseY, float x, float y, float w, float h, int index, String entry, float clipY, float clipH) {
      boolean live = y >= clipY - 0.5F && y + h <= clipY + clipH + 0.5F;
      boolean pointerInList = mouseY >= clipY && mouseY <= clipY + clipH;
      if (pointerInList && this.hovering(mouseX, mouseY, x - this.px(8.0F), y, w + this.px(16.0F), h)) {
         GuiPaint.round(x - this.px(8.0F), y + this.px(1.0F), w + this.px(16.0F), h - this.px(2.0F), this.px(4.0F), this.theme.rowHover());
      }

      float centre = y + h * 0.5F;
      float linksLeft = x + w;
      if (live) {
         linksLeft = this.link(mouseX, mouseY, x + w, centre, "Delete", true, () -> {
            this.commit();
            ChatBlacklist.remove(index);
            this.note = "";
         });
         linksLeft = this.link(mouseX, mouseY, linksLeft - this.px(14.0F), centre, "Edit", false, () -> {
            this.commit();
            this.editing = index;
            this.buffer = entry;
            this.note = "";
         });
      }

      float size = this.layout.nameSize;
      String shown = GuiPaint.fit(entry.replace('\n', ' '), linksLeft - x - this.px(16.0F), size);
      GuiPaint.text(shown, x, GuiPaint.centredY(y, h, size), size, this.theme.textBright());
      GuiPaint.hairline(x, y + h - 1.0F, w, this.theme.hairline());
   }

   private void fieldRow(double mouseX, double mouseY, float x, float y, float w, float h) {
      float fieldH = h - this.px(8.0F);
      float fieldY = y + this.px(4.0F);
      this.hit(x, fieldY, w, fieldH, () -> {});
      float size = this.layout.fieldSize;
      this.field(
         mouseX, mouseY, x, fieldY, w, fieldH, tail(this.buffer.replace('\n', ' '), w - this.px(28.0F), size), "Message to hide, * matches anything", true
      );
   }

   private static String tail(String text, float width, float size) {
      if (GuiPaint.width(text, size) <= width) {
         return text;
      } else {
         int low = 1;
         int high = text.length();

         while (low < high) {
            int mid = low + high >>> 1;
            if (GuiPaint.width("…" + text.substring(mid), size) <= width) {
               high = mid;
            } else {
               low = mid + 1;
            }
         }

         return "…" + text.substring(low);
      }
   }

   private void commit() {
      if (this.editing != -1) {
         int was = this.editing;
         String typed = this.buffer;
         this.editing = -1;
         this.buffer = "";
         if (!typed.isBlank()) {
            if (was == -2) {
               if (!ChatBlacklist.add(typed)) {
                  return;
               }
            } else {
               ChatBlacklist.set(was, typed);
            }

            ChatModule.forgetBlacklisted(Minecraft.getInstance());
         }
      }
   }

   private void cancel() {
      this.editing = -1;
      this.buffer = "";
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
      if (this.editing == -1) {
         return false;
      } else {
         String typed = event.codepointAsString();
         if (!typed.isEmpty() && typed.charAt(0) >= ' ' && typed.charAt(0) != 127) {
            if (this.buffer.length() + typed.length() <= 512) {
               this.buffer = this.buffer + typed;
            }

            return true;
         } else {
            return false;
         }
      }
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (this.editing == -1) {
         return super.keyPressed(event);
      } else {
         int key = event.key();
         if (key == 257 || key == 335) {
            this.commit();
         } else if (key == 256) {
            this.cancel();
         } else if (key == 259) {
            if (!this.buffer.isEmpty()) {
               this.buffer = this.buffer.substring(0, this.buffer.offsetByCodePoints(this.buffer.length(), -1));
            }
         } else if (event.isPaste()) {
            String pasted = Minecraft.getInstance().keyboardHandler.getClipboard().replace("\r", "");
            this.buffer = (this.buffer + pasted).substring(0, Math.min(512, this.buffer.length() + pasted.length()));
         }

         return true;
      }
   }
}
