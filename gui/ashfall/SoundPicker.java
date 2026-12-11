package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.settings.SoundSetting;
import com.notmeower.client.impl.utils.CustomSounds;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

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
public final class SoundPicker {
   public static final SoundPicker I = new SoundPicker();
   static final float WIDTH = 330.0F;
   private static final float HEIGHT = 330.0F;
   private static final float PAD = 10.0F;
   private static final float HEADER_H = 24.0F;
   private static final float SEARCH_H = 26.0F;
   private static final float ROW_H = 22.0F;
   private static final float GAP = 8.0F;
   private static final int GREEN = -11870592;
   private static final int GREEN_WASH = 860544640;
   private static final String NONE = "None";
   private boolean open;
   private SoundSetting setting;
   private String source = "vanilla";
   private float x;
   private float y;
   private float scroll;
   private String query = "";
   private List<String> all = List.of();
   private final List<String> shown = new ArrayList();
   private long listedAt;
   private int changes;

   private SoundPicker() {
   }

   public boolean isOpen() {
      return this.open;
   }

   public boolean isOpenFor(SoundSetting owner, String kind) {
      return this.open && this.setting == owner && this.source.equals(kind);
   }

   public int changes() {
      return this.changes;
   }

   public void open(SoundSetting owner, String kind, float atX, float atY, GuiLayout layout) {
      this.changes++;
      this.open = true;
      this.setting = owner;
      this.source = kind;
      this.query = "";
      this.scroll = 0.0F;
      this.x = Math.max(layout.panelX + layout.px(6.0F), Math.min(atX, layout.panelRight() - 330.0F * layout.unit - layout.px(6.0F)));
      this.y = Math.max(layout.panelY + layout.px(6.0F), Math.min(atY, layout.panelBottom() - 330.0F * layout.unit - layout.px(6.0F)));
      if ("custom".equals(kind)) {
         CustomSounds.ensureFolder();
      }

      this.relist();
      if (kind.equals(owner.source())) {
         int at = this.shown.indexOf(owner.sound());
         if (at > 0) {
            this.scroll = Math.max(0.0F, (at + 1 - 3) * 22.0F);
         }
      }
   }

   public void close() {
      if (this.open) {
         this.changes++;
      }

      this.open = false;
      this.setting = null;
   }

   public boolean contains(double mouseX, double mouseY, GuiLayout layout) {
      return this.open && GuiPaint.inside(mouseX, mouseY, this.x, this.y, 330.0F * layout.unit, 330.0F * layout.unit);
   }

   private void relist() {
      this.listedAt = System.currentTimeMillis();
      if ("custom".equals(this.source)) {
         this.all = CustomSounds.list();
      } else {
         List<String> ids = new ArrayList();

         for (Identifier id : Minecraft.getInstance().getSoundManager().getAvailableSounds()) {
            ids.add(id.toString());
         }

         ids.sort(null);
         this.all = ids;
      }

      this.filter();
   }

   private void filter() {
      this.shown.clear();
      this.shown.add("None");
      String q = this.query.toLowerCase(Locale.ROOT);

      for (String sound : this.all) {
         if (q.isEmpty() || sound.toLowerCase(Locale.ROOT).contains(q)) {
            this.shown.add(sound);
         }
      }

      this.scroll = Math.max(0.0F, Math.min(this.scroll, this.maxScroll()));
   }

   private float maxScroll() {
      return Math.max(0.0F, this.shown.size() * 22.0F - this.listHeight());
   }

   private float listHeight() {
      return 244.0F;
   }

   private static String label(String sound) {
      return sound.startsWith("minecraft:") ? sound.substring("minecraft:".length()) : sound;
   }

   private boolean picked(String sound) {
      return "None".equals(sound) ? !this.setting.isSet() : this.source.equals(this.setting.source()) && sound.equals(this.setting.sound());
   }

   public void render(GuiLayout layout, AshTheme theme, double mouseX, double mouseY) {
      if (this.open) {
         if ("custom".equals(this.source) && System.currentTimeMillis() - this.listedAt > 1000L) {
            this.relist();
         }

         float u = layout.unit;
         float w = 330.0F * u;
         float h = 330.0F * u;
         SkijaRenderer.dropShadow(this.x, this.y, w, h, layout.px(14.0F), 1.0F, layout.menuRadius);
         GuiPaint.round(this.x, this.y, w, h, layout.menuRadius, theme.menu());
         GuiPaint.border(this.x, this.y, w, h, layout.menuRadius, Math.max(1.0F, u), theme.menuBorder());
         float ix = this.x + 10.0F * u;
         float iw = w - 20.0F * u;
         float top = this.y + 10.0F * u;
         float headerH = 24.0F * u;
         String title = "custom".equals(this.source) ? "Custom Sounds" : "Vanilla Sounds";
         GuiPaint.text(title, ix, GuiPaint.centredY(top, headerH, layout.labelSize), layout.labelSize, theme.text());
         if ("custom".equals(this.source)) {
            float bw = this.folderWidth(layout);
            float bx = ix + iw - bw;
            button(layout, theme, "Open Folder", bx, top, bw, headerH, GuiPaint.inside(mouseX, mouseY, bx, top, bw, headerH));
         }

         float sy = top + headerH + 8.0F * u;
         float searchH = 26.0F * u;
         GuiPaint.round(ix, sy, iw, searchH, layout.fieldRadius, theme.field());
         GuiPaint.border(ix, sy, iw, searchH, layout.fieldRadius, Math.max(1.0F, u), theme.fieldBorderActive());
         float tx = ix + layout.px(8.0F);
         float ty = GuiPaint.centredY(sy, searchH, layout.fieldSize);
         if (this.query.isEmpty()) {
            GuiPaint.text("Search sounds...", tx, ty, layout.fieldSize, theme.textFaint());
         } else {
            String fitted = GuiPaint.fit(this.query, iw - layout.px(20.0F), layout.fieldSize);
            GuiPaint.text(fitted, tx, ty, layout.fieldSize, theme.text());
            if ((System.currentTimeMillis() / 500L & 1L) == 0L) {
               GuiPaint.rect(tx + GuiPaint.width(fitted, layout.fieldSize) + u, sy + searchH * 0.25F, Math.max(1.0F, u), searchH * 0.5F, theme.text());
            }
         }

         float ly = sy + searchH + 8.0F * u;
         float lh = this.listHeight() * u;
         float rowH = 22.0F * u;
         float playW = this.playWidth(layout);
         SkijaRenderer.pushScissor(ix, ly, iw, lh);
         int first = Math.max(0, (int)(this.scroll / 22.0F));
         int last = Math.min(this.shown.size() - 1, (int)((this.scroll + this.listHeight()) / 22.0F));

         for (int i = first; i <= last; i++) {
            String sound = (String)this.shown.get(i);
            float ry = ly + (i * 22.0F - this.scroll) * u;
            boolean picked = this.picked(sound);
            boolean over = GuiPaint.inside(mouseX, mouseY, ix, Math.max(ry, ly), iw, rowH) && GuiPaint.inside(mouseX, mouseY, ix, ly, iw, lh);
            if (picked) {
               GuiPaint.round(ix, ry, iw, rowH, layout.fieldRadius, 860544640);
            } else if (over) {
               GuiPaint.round(ix, ry, iw, rowH, layout.fieldRadius, theme.menuRowHover());
            }

            boolean playable = !"None".equals(sound);
            float room = iw - layout.px(16.0F) - (playable ? playW + layout.px(6.0F) : 0.0F);
            GuiPaint.text(
               GuiPaint.fit(label(sound), room, layout.fieldSize),
               ix + layout.px(8.0F),
               GuiPaint.centredY(ry, rowH, layout.fieldSize),
               layout.fieldSize,
               picked ? -11870592 : (over ? theme.textBright() : theme.textLabel())
            );
            if (playable) {
               float px = ix + iw - playW - layout.px(3.0F);
               float py = ry + layout.px(3.0F);
               float ph = rowH - layout.px(6.0F);
               button(layout, theme, "Play", px, py, playW, ph, over && GuiPaint.inside(mouseX, mouseY, px, py, playW, ph));
            }
         }

         if (this.shown.size() == 1) {
            String empty = !this.query.isEmpty()
               ? "No sounds match."
               : ("custom".equals(this.source) ? "Put .wav or .mp3 files in the folder." : "No sounds loaded.");
            GuiPaint.text(empty, ix + layout.px(8.0F), GuiPaint.centredY(ly + rowH, rowH, layout.fieldSize), layout.fieldSize, theme.textMuted());
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(ix + iw - layout.px(2.0F), ly, layout.px(2.0F), lh, this.shown.size() * rowH, this.scroll * u, theme.textFaint());
      }
   }

   private float folderWidth(GuiLayout layout) {
      return GuiPaint.width("Open Folder", layout.fieldSize) + layout.px(18.0F);
   }

   private float playWidth(GuiLayout layout) {
      return GuiPaint.width("Play", layout.fieldSize) + layout.px(14.0F);
   }

   private static void button(GuiLayout layout, AshTheme theme, String text, float bx, float by, float bw, float bh, boolean hovered) {
      GuiPaint.round(bx, by, bw, bh, layout.fieldRadius, hovered ? theme.fieldHover() : theme.field());
      GuiPaint.border(bx, by, bw, bh, layout.fieldRadius, Math.max(1.0F, layout.unit), hovered ? theme.fieldBorderActive() : theme.fieldBorder());
      GuiPaint.text(
         text,
         bx + (bw - GuiPaint.width(text, layout.fieldSize)) * 0.5F,
         GuiPaint.centredY(by, bh, layout.fieldSize),
         layout.fieldSize,
         hovered ? theme.textBright() : theme.textLabel()
      );
   }

   public boolean click(double mouseX, double mouseY, GuiLayout layout) {
      if (!this.contains(mouseX, mouseY, layout)) {
         return false;
      } else {
         float u = layout.unit;
         float ix = this.x + 10.0F * u;
         float iw = 310.0F * u;
         float top = this.y + 10.0F * u;
         float headerH = 24.0F * u;
         if ("custom".equals(this.source)) {
            float bw = this.folderWidth(layout);
            if (GuiPaint.inside(mouseX, mouseY, ix + iw - bw, top, bw, headerH)) {
               CustomSounds.openFolder();
               return true;
            }
         }

         float ly = top + headerH + 8.0F * u + 26.0F * u + 8.0F * u;
         float lh = this.listHeight() * u;
         if (!GuiPaint.inside(mouseX, mouseY, ix, ly, iw, lh)) {
            return true;
         } else {
            int row = (int)(((mouseY - ly) / u + this.scroll) / 22.0);
            if (row >= 0 && row < this.shown.size()) {
               String sound = (String)this.shown.get(row);
               if ("None".equals(sound)) {
                  this.setting.set("");
                  return true;
               } else {
                  float playW = this.playWidth(layout);
                  float px = ix + iw - playW - layout.px(3.0F);
                  if (mouseX >= px) {
                     CustomSounds.playSound(this.source, sound, this.setting.previewPitch());
                  } else {
                     this.setting.pick(this.source, sound);
                  }

                  return true;
               }
            } else {
               return true;
            }
         }
      }
   }

   public boolean scrolled(double amount) {
      this.scroll = Math.max(0.0F, Math.min(this.maxScroll(), this.scroll - (float)amount * 22.0F * 3.0F));
      return true;
   }

   public boolean keyPressed(int key, int modifiers) {
      if (key == 256) {
         this.close();
      } else if (key == 259 && !this.query.isEmpty()) {
         this.query = (modifiers & 2) != 0 ? "" : this.query.substring(0, this.query.length() - 1);
         this.filter();
      } else if ((key == 257 || key == 335) && this.shown.size() > 1) {
         this.setting.pick(this.source, (String)this.shown.get(1));
      } else if (key == 86 && (modifiers & 2) != 0) {
         String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
         if (clip != null) {
            this.typed(clip.replaceAll("\\p{Cntrl}", ""));
         }
      }

      return true;
   }

   public void typed(String text) {
      if (!text.isEmpty()) {
         this.query = this.query + text;
         this.scroll = 0.0F;
         this.filter();
      }
   }
}
