package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.api.settings.ShortcutSetting;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.utils.Keybinds;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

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
public final class SettingsDrawer {
   private static final float SLIDE_MS = 460.0F;
   private Module module;
   private Module lastShown;
   private Module leaving;
   private Module remembered;
   private float scrollTarget;
   private float scroll;
   private float contentHeight;
   private final Set<Setting<?>> expanded = Collections.newSetFromMap(new IdentityHashMap());
   private final Set<Setting<?>> parents = Collections.newSetFromMap(new IdentityHashMap());
   private final List<Setting<?>> rows = new ArrayList();
   private float[] rowY = new float[64];
   private float[] rowReveal = new float[64];
   private Motions motions;
   private float drawerAlpha = 1.0F;
   private final SettingControl$Ctx ctx = new SettingControl$Ctx();
   private static final String CLOSE = "Close";
   private static final String RESET = "Reset";
   private NumberSetting dragging;
   private float dragTrackX;
   private float dragTrackWidth;
   private double dragFrom;
   private Setting<?> capturing;

   private static float chipWidth(GuiLayout layout, String text) {
      return Math.max(layout.px(52.0F), GuiPaint.width(text, layout.fieldSize) + layout.px(20.0F));
   }

   private static void headerChip(GuiLayout layout, AshTheme theme, String text, float x, float y, float w, double mouseX, double mouseY, boolean armed) {
      boolean hovered = armed && GuiPaint.inside(mouseX, mouseY, x, y, w, layout.closeH);
      GuiPaint.round(x, y, w, layout.closeH, layout.fieldRadius, hovered ? theme.fieldHover() : theme.field());
      GuiPaint.border(x, y, w, layout.closeH, layout.fieldRadius, Math.max(1.0F, layout.unit), hovered ? theme.fieldBorderActive() : theme.fieldBorder());
      int colour = hovered ? theme.textBright() : (armed ? theme.textMuted() : theme.textFaint());
      GuiPaint.text(
         text, x + (w - GuiPaint.width(text, layout.fieldSize)) * 0.5F, GuiPaint.centredY(y, layout.closeH, layout.fieldSize), layout.fieldSize, colour
      );
   }

   public Module module() {
      return this.module;
   }

   public Module lastShown() {
      return this.lastShown;
   }

   public boolean isOpen() {
      return this.module != null;
   }

   public Setting<?> capturing() {
      return this.capturing;
   }

   public void toggle(Module target) {
      if (this.module == target) {
         this.close();
      } else {
         if (this.remembered != target) {
            this.scroll = 0.0F;
            this.scrollTarget = 0.0F;
            this.expanded.clear();
            this.remembered = target;
         }

         this.module = target;
         this.lastShown = target;
         this.leaving = target;
         this.capturing = null;
      }
   }

   private boolean isOpen(Setting<?> parent) {
      return parent instanceof HeaderSetting header ? header.open() : this.expanded.contains(parent);
   }

   public void close() {
      if (this.module != null) {
         this.leaving = this.module;
      }

      this.module = null;
      this.capturing = null;
      this.dragging = null;
   }

   public void settle() {
      this.capturing = null;
      this.dragging = null;
   }

   public void reset() {
      this.module = null;
      this.lastShown = null;
      this.leaving = null;
      this.remembered = null;
      this.capturing = null;
      this.dragging = null;
      this.scroll = 0.0F;
      this.scrollTarget = 0.0F;
      this.expanded.clear();
   }

   public void tick(Motions store) {
      this.motions = store;
      Motion motion = store.of("drawer:scroll", this.scrollTarget);
      motion.to(this.scrollTarget, store.ms(200.0F), Ease.SOFT);
      this.scroll = motion.get();
   }

   private Motion slide(Motions motions) {
      Motion motion = motions.of("drawer:slide", 0.0F);
      motion.to(this.module == null ? 0.0F : 1.0F, motions.ms(460.0F));
      return motion;
   }

   private float left(GuiLayout layout, float open) {
      return layout.panelRight() - layout.drawerW * open;
   }

   private void layout(GuiLayout layout, Module target) {
      this.rows.clear();
      this.parents.clear();
      if (target == null) {
         this.contentHeight = 0.0F;
      } else {
         for (Setting<?> setting : target.settings()) {
            Setting<?> parent = setting.revealedBy();
            if (parent != null && setting.visible()) {
               this.parents.add(parent);
            }
         }

         this.ctx.layout = layout;
         this.ctx.moduleKey = target.getClass().getName();
         float y = 0.0F;

         for (Setting<?> settingx : target.settings()) {
            if (settingx.visible()) {
               float reveal = this.reveal(settingx);
               if (!(reveal <= 0.002F)) {
                  int index = this.rows.size();
                  if (index == this.rowY.length) {
                     this.rowY = Arrays.copyOf(this.rowY, index * 2);
                     this.rowReveal = Arrays.copyOf(this.rowReveal, index * 2);
                  }

                  this.rows.add(settingx);
                  this.rowY[index] = y;
                  this.rowReveal[index] = reveal;
                  y += SettingControls.of(settingx).height(this.ctx, settingx) * reveal;
               }
            }
         }

         this.contentHeight = y;
      }
   }

   private float reveal(Setting<?> setting) {
      float factor = 1.0F;

      for (Setting<?> parent = setting.revealedBy(); parent != null; parent = parent.revealedBy()) {
         if (!parent.visible()) {
            return 0.0F;
         }

         factor *= this.fold(parent);
         if (factor <= 0.002F) {
            return 0.0F;
         }
      }

      return factor;
   }

   private float fold(Setting<?> parent) {
      if (this.motions == null) {
         return this.isOpen(parent) ? 1.0F : 0.0F;
      } else {
         boolean open = this.isOpen(parent);
         Motion motion = this.motions.of(this.ctx.foldKey(parent), open ? 1.0F : 0.0F);
         motion.to(open ? 1.0F : 0.0F, this.motions.ms(300.0F));
         return motion.get();
      }
   }

   private float rowsTop(GuiLayout layout, Module target) {
      float y = layout.panelY + layout.drawerPadY;
      y += layout.kickerSize + layout.kickerGap + layout.drawerTitleSize * 1.2F;
      y += layout.copyGapTop;
      y += Math.max(layout.px(44.0F), this.copyLines(layout, target).size() * layout.copyLine);
      return y + layout.copyGapBottom;
   }

   private List<String> copyLines(GuiLayout layout, Module target) {
      return target != null && target.description() != null && !target.description().isEmpty()
         ? GuiPaint.wrap(target.description(), layout.drawerW - layout.drawerPadX * 2.0F, layout.descSize, 4)
         : List.of();
   }

   private float rowsHeight(GuiLayout layout, Module target) {
      return layout.panelBottom() - layout.drawerPadY - this.rowsTop(layout, target);
   }

   private void clampScroll(GuiLayout layout, Module target) {
      float max = Math.max(0.0F, this.contentHeight - this.rowsHeight(layout, target));
      this.scrollTarget = Math.max(0.0F, Math.min(max, this.scrollTarget));
      this.scroll = Math.max(0.0F, Math.min(max, this.scroll));
   }

   public void render(GuiLayout layout, AshTheme theme, Motions motions, Selector selector, ColorPopup colours, TextEdit text, double mouseX, double mouseY) {
      float open = this.slide(motions).get();
      Module shown = this.module != null ? this.module : this.leaving;
      if (!(open <= 0.002F) && shown != null) {
         this.layout(layout, shown);
         this.clampScroll(layout, shown);
         float x = this.left(layout, open);
         float top = layout.panelY;
         float height = layout.panelH;
         this.drawerAlpha = Math.min(1.0F, open * 1.6F);
         SkijaRenderer.globalAlpha(this.drawerAlpha);
         SkijaRenderer.dropShadow(x, top, layout.drawerW, height, layout.px(24.0F), 1.0F, 0.0F);
         SkijaRenderer.pushScissorRound(layout.panelX, layout.panelY, layout.panelW, layout.panelH, layout.panelRadius);
         GuiPaint.rect(x, top, layout.drawerW, height, theme.drawer());
         GuiPaint.hairlineV(x, top, height, theme.drawerBorder());
         float inner = x + layout.drawerPadX;
         float innerW = layout.drawerW - layout.drawerPadX * 2.0F;
         float y = top + layout.drawerPadY;
         float closeW = chipWidth(layout, "Close");
         float closeX = inner + innerW - closeW;
         headerChip(layout, theme, "Close", closeX, y, closeW, mouseX, mouseY, true);
         float resetW = chipWidth(layout, "Reset");
         float resetX = closeX - resetW - layout.px(6.0F);
         boolean armed = !shown.isDefault();
         headerChip(layout, theme, "Reset", resetX, y, resetW, mouseX, mouseY, armed);
         GuiPaint.tracked("FEATURE SETTINGS", inner, y, layout.kickerSize, theme.textMuted(), layout.kickerTracking);
         float titleRoom = innerW - closeW - resetW - layout.px(18.0F);
         GuiPaint.text(
            GuiPaint.fit(shown.name(), titleRoom, layout.drawerTitleSize),
            inner,
            y + layout.kickerSize + layout.kickerGap,
            layout.drawerTitleSize,
            theme.textBright()
         );
         float copyY = y + layout.kickerSize + layout.kickerGap + layout.drawerTitleSize * 1.2F + layout.copyGapTop;

         for (String line : this.copyLines(layout, shown)) {
            GuiPaint.text(line, inner, copyY, layout.descSize, theme.textMuted());
            copyY += layout.copyLine;
         }

         this.renderRows(layout, theme, motions, selector, colours, text, shown, inner, innerW, mouseX, mouseY);
         SkijaRenderer.popScissor();
         SkijaRenderer.globalAlpha(1.0F);
      } else {
         if (open <= 0.002F) {
            this.leaving = null;
         }
      }
   }

   private void renderRows(
      GuiLayout layout,
      AshTheme theme,
      Motions motions,
      Selector selector,
      ColorPopup colours,
      TextEdit text,
      Module shown,
      float x,
      float width,
      double mouseX,
      double mouseY
   ) {
      float top = this.rowsTop(layout, shown);
      float height = this.rowsHeight(layout, shown);
      if (!(height <= 0.0F)) {
         this.ctx.layout = layout;
         this.ctx.theme = theme;
         this.ctx.motions = motions;
         this.ctx.selector = selector;
         this.ctx.colours = colours;
         this.ctx.text = text;
         this.ctx.mouseX = mouseX;
         this.ctx.mouseY = mouseY;
         this.ctx.moduleKey = shown.getClass().getName();
         this.ctx.capturing = this.capturing;
         this.ctx.expanded = this.expanded;
         this.ctx.parents = this.parents;
         boolean dots = ClickGuiModule.I == null || ClickGuiModule.I.changedDots.get();
         SkijaRenderer.pushScissor(x - layout.px(6.0F), top, width + layout.px(12.0F), height);

         for (int i = 0; i < this.rows.size(); i++) {
            Setting<?> setting = (Setting<?>)this.rows.get(i);
            float y = top + this.rowY[i] - this.scroll;
            SettingControl control = SettingControls.of(setting);
            float reveal = this.rowReveal[i];
            float full = control.height(this.ctx, setting);
            float allotted = full * reveal;
            if (!(allotted < 0.5F) && !(y + allotted < top) && !(y > top + height)) {
               if (i > 0) {
                  GuiPaint.hairline(x, y, width, theme.hairline());
               }

               if (dots && setting.resettable() && !setting.isDefault()) {
                  SkijaRenderer.circle(x - layout.px(3.5F), control.labelCentre(this.ctx, setting, y), layout.px(1.6F), theme.accent(0.75F));
               }

               if (reveal > 0.999F) {
                  control.render(this.ctx, setting, x, y, width);
               } else {
                  SkijaRenderer.pushScissor(x - layout.px(6.0F), y, width + layout.px(12.0F), allotted);
                  SkijaRenderer.globalAlpha(this.drawerAlpha * reveal);
                  control.render(this.ctx, setting, x, y + allotted - full, width);
                  SkijaRenderer.popScissor();
               }
            }
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(x + width + layout.px(9.0F), top, layout.px(3.0F), height, this.contentHeight, this.scroll, theme.accent(0.3F));
      }
   }

   public float[] centreOf(GuiLayout layout, Motions motions, Setting<?> setting) {
      if (this.module == null) {
         return null;
      } else {
         this.layout(layout, this.module);
         int index = this.rows.indexOf(setting);
         if (index < 0) {
            return null;
         } else {
            float open = motions.of("drawer:slide", 0.0F).get();
            float x = this.left(layout, open) + layout.drawerPadX;
            float width = layout.drawerW - layout.drawerPadX * 2.0F;
            float top = this.rowsTop(layout, this.module);
            float y = top + this.rowY[index] - this.scroll + layout.settingPadY + layout.px(7.0F);
            if (this.rowReveal[index] < 0.999F) {
               return null;
            } else {
               return !(y < top) && !(y > top + this.rowsHeight(layout, this.module)) ? new float[]{x + width * 0.35F, y} : null;
            }
         }
      }
   }

   public float[] chevronCentre(GuiLayout layout, Motions store, Setting<?> setting) {
      float[] row = this.centreOf(layout, store, setting);
      if (row != null && this.parents.contains(setting)) {
         float open = store.of("drawer:slide", 0.0F).get();
         float right = this.left(layout, open) + layout.drawerW - layout.drawerPadX;
         return setting instanceof ModeSetting
            ? new float[]{right - SettingControls.modeArrowInset(layout), row[1]}
            : new float[]{right - layout.switchW - layout.px(13.0F), row[1]};
      } else {
         return null;
      }
   }

   public float[] valueCentre(GuiLayout layout, Motions store, Setting<?> setting) {
      float[] row = this.centreOf(layout, store, setting);
      if (row != null && setting instanceof NumberSetting) {
         float open = store.of("drawer:slide", 0.0F).get();
         float right = this.left(layout, open) + layout.drawerW - layout.drawerPadX;
         return new float[]{right - layout.px(16.0F), row[1]};
      } else {
         return null;
      }
   }

   public boolean isRowShowing(GuiLayout layout, Setting<?> setting) {
      if (this.module == null) {
         return false;
      } else {
         this.layout(layout, this.module);
         int index = this.rows.indexOf(setting);
         return index >= 0 && this.rowReveal[index] > 0.999F;
      }
   }

   public boolean isParent(Setting<?> setting) {
      return this.parents.contains(setting);
   }

   public boolean isExpanded(Setting<?> setting) {
      return this.isOpen(setting);
   }

   public boolean contains(GuiLayout layout, Motions motions, double mouseX, double mouseY) {
      if (this.module == null) {
         return false;
      } else {
         float open = motions.of("drawer:slide", 0.0F).get();
         return GuiPaint.inside(mouseX, mouseY, this.left(layout, open), layout.panelY, layout.drawerW, layout.panelH);
      }
   }

   public void revealAndScrollTo(GuiLayout layout, Motions motions, Setting<?> target) {
      if (this.module != null && target != null) {
         this.motions = motions;
         this.ctx.layout = layout;
         this.ctx.moduleKey = this.module.getClass().getName();

         for (Setting<?> parent = target.revealedBy(); parent != null; parent = parent.revealedBy()) {
            if (parent instanceof HeaderSetting header) {
               header.setValueSilently(true);
            } else {
               this.expanded.add(parent);
            }

            motions.of(this.ctx.foldKey(parent), 1.0F).snap(1.0F);
         }

         this.layout(layout, this.module);
         int index = this.rows.indexOf(target);
         if (index >= 0) {
            this.scrollTarget = this.rowY[index] - this.rowsHeight(layout, this.module) * 0.33F;
            this.clampScroll(layout, this.module);
            this.scroll = this.scrollTarget;
            motions.of("drawer:scroll", this.scrollTarget).snap(this.scrollTarget);
         }
      }
   }

   public Setting<?> settingAt(GuiLayout layout, Motions motions, double mouseX, double mouseY) {
      if (this.module != null && this.contains(layout, motions, mouseX, mouseY)) {
         this.layout(layout, this.module);
         this.clampScroll(layout, this.module);
         float top = this.rowsTop(layout, this.module);
         float height = this.rowsHeight(layout, this.module);
         if (!(mouseY < top) && !(mouseY > top + height)) {
            this.ctx.layout = layout;
            this.ctx.motions = motions;
            this.ctx.expanded = this.expanded;
            this.ctx.parents = this.parents;

            for (int i = 0; i < this.rows.size(); i++) {
               Setting<?> setting = (Setting<?>)this.rows.get(i);
               float y = top + this.rowY[i] - this.scroll;
               float allotted = SettingControls.of(setting).height(this.ctx, setting) * this.rowReveal[i];
               if (mouseY >= y && mouseY < y + allotted) {
                  return setting;
               }
            }

            return null;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public boolean click(
      GuiLayout layout, Motions motions, Selector selector, ColorPopup colours, TextEdit text, AshTheme theme, double mouseX, double mouseY, int button
   ) {
      if (this.module == null) {
         return false;
      } else {
         float open = motions.of("drawer:slide", 0.0F).get();
         float x = this.left(layout, open) + layout.drawerPadX;
         float width = layout.drawerW - layout.drawerPadX * 2.0F;
         float chipY = layout.panelY + layout.drawerPadY;
         float closeW = chipWidth(layout, "Close");
         float closeX = x + width - closeW;
         if (button == 0 && GuiPaint.inside(mouseX, mouseY, closeX, chipY, closeW, layout.closeH)) {
            text.blur();
            this.close();
            return true;
         } else {
            float resetW = chipWidth(layout, "Reset");
            if (button == 0 && GuiPaint.inside(mouseX, mouseY, closeX - resetW - layout.px(6.0F), chipY, resetW, layout.closeH)) {
               if (!this.module.isDefault()) {
                  this.module.resetSettings();
                  this.expanded.clear();
                  this.capturing = null;
                  this.dragging = null;
                  text.cancel();
                  Toasts.info(this.module.name(), "Settings back to default.");
               }

               return true;
            } else {
               this.layout(layout, this.module);
               this.clampScroll(layout, this.module);
               float top = this.rowsTop(layout, this.module);
               float height = this.rowsHeight(layout, this.module);
               if (!(mouseY < top) && !(mouseY > top + height)) {
                  this.ctx.layout = layout;
                  this.ctx.theme = theme;
                  this.ctx.motions = motions;
                  this.ctx.selector = selector;
                  this.ctx.colours = colours;
                  this.ctx.text = text;
                  this.ctx.mouseX = mouseX;
                  this.ctx.mouseY = mouseY;
                  this.ctx.moduleKey = this.module.getClass().getName();
                  this.ctx.capturing = this.capturing;
                  this.ctx.expanded = this.expanded;
                  this.ctx.parents = this.parents;
                  this.ctx.dragStarted = null;

                  for (int i = 0; i < this.rows.size(); i++) {
                     Setting<?> setting = (Setting<?>)this.rows.get(i);
                     float y = top + this.rowY[i] - this.scroll;
                     SettingControl control = SettingControls.of(setting);
                     float full = control.height(this.ctx, setting);
                     float allotted = full * this.rowReveal[i];
                     if (!(mouseY < y) && !(mouseY >= y + allotted)) {
                        y += allotted - full;
                        if (!text.editing(setting)) {
                           text.blur();
                        }

                        if (this.capturing != null && !this.capturesFor(setting)) {
                           this.capturing = null;
                           this.ctx.capturing = null;
                        }

                        control.click(this.ctx, setting, x, y, width, mouseX, mouseY, button);
                        this.capturing = this.ctx.capturing;
                        if (this.ctx.dragStarted != null) {
                           this.dragging = this.ctx.dragStarted;
                           this.dragTrackX = this.ctx.dragTrackX;
                           this.dragTrackWidth = this.ctx.dragTrackWidth;
                           this.dragFrom = this.dragging.getValue();
                           this.ctx.dragStarted = null;
                        }

                        return true;
                     }
                  }

                  text.blur();
                  this.capturing = null;
                  return true;
               } else {
                  this.capturing = null;
                  return true;
               }
            }
         }
      }
   }

   private boolean capturesFor(Setting<?> row) {
      return row == this.capturing || row instanceof ShortcutSetting shortcut && shortcut.bind() == this.capturing;
   }

   public void stopCapture() {
      this.capturing = null;
   }

   public boolean dragged(double mouseX) {
      if (this.dragging != null && !(this.dragTrackWidth <= 0.0F)) {
         this.dragging.setFractionSilently((mouseX - this.dragTrackX) / this.dragTrackWidth);
         return true;
      } else {
         return false;
      }
   }

   public boolean released() {
      if (this.dragging == null) {
         return false;
      } else {
         NumberSetting done = this.dragging;
         this.dragging = null;
         double landed = done.getValue();
         done.setValueSilently(this.dragFrom);
         done.setValue(landed);
         return true;
      }
   }

   public boolean scrolled(GuiLayout layout, double amount) {
      if (this.module == null) {
         return false;
      } else {
         float max = Math.max(0.0F, this.contentHeight - this.rowsHeight(layout, this.module));
         if (max <= 0.0F) {
            return true;
         } else {
            this.scrollTarget = Math.max(0.0F, Math.min(max, this.scrollTarget - (float)amount * layout.px(58.0F)));
            return true;
         }
      }
   }

   public boolean keyPressed(int key) {
      if (!(this.capturing instanceof KeybindSetting bind)) {
         return false;
      } else {
         if (key != 259 && key != 256) {
            bind.set(key);
            Keybinds.announce(bind.label(), key, bind);
         } else {
            bind.clear();
         }

         this.capturing = null;
         return true;
      }
   }
}
