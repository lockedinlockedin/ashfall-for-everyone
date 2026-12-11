package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.gui.Changelog;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
public final class ModuleGrid {
   private static final int STAGGER_CARDS = 6;
   private static final float STAGGER_MS = 55.0F;
   private static final float ENTER_MS = 240.0F;
   private List<Module> modules = List.of();
   private boolean settingsPage;
   private float scrollTarget;
   private float scroll;
   private float contentHeight;
   private float cardHeight;
   private float reserved;
   private float available;
   private float[] cardX = new float[0];
   private float[] cardY = new float[0];
   private float cardWidth;
   private float[] themeX = new float[AshTheme.values().length];
   private float[] themeY = new float[AshTheme.values().length];
   private float themeWidth;
   private float themeHeight;
   private boolean themesShown;
   private static final String EDITOR_LABEL = "HUD Editor";
   private static final String EDITOR_HINT = "Drag the widgets into place";
   private static final String HELP_LABEL = "Help";
   private static final String HELP_HINT = "Keys, commands, and how any of this works";
   private static final String NEWS_LABEL = "What's New";
   private boolean actionsShown;
   private float actionX;
   private float actionW;
   private float editorY;
   private float helpY;
   private float newsY;
   private boolean restart = true;
   private float pageAlpha = 1.0F;
   private String emptyCopy = "Nothing in this section yet.";
   private final Map<Module, String[]> cardKeys = new IdentityHashMap();
   private static final String[] THEME_KEYS = themeKeys();

   public void setReserved(float units) {
      this.reserved = Math.max(0.0F, units);
   }

   public void setPageAlpha(float alpha) {
      this.pageAlpha = Math.max(0.0F, Math.min(1.0F, alpha));
   }

   private void alpha(float value) {
      SkijaRenderer.globalAlpha(value * this.pageAlpha);
   }

   public void setEmptyCopy(String copy) {
      this.emptyCopy = copy;
   }

   public int size() {
      return this.modules.size();
   }

   public Module first() {
      return this.modules.isEmpty() ? null : (Module)this.modules.get(0);
   }

   public void setPage(List<Module> page, boolean settings) {
      this.setPage(page, settings, true, 0.0F);
   }

   public void setPage(List<Module> page, boolean settings, boolean animate, float scrollTo) {
      this.modules = page;
      this.settingsPage = settings;
      this.scroll = scrollTo;
      this.scrollTarget = scrollTo;
      if (animate) {
         this.restart = true;
      }

      if (this.cardX.length != this.modules.size()) {
         this.cardX = new float[this.modules.size()];
         this.cardY = new float[this.modules.size()];
      }
   }

   public float scrollOffset() {
      return this.scrollTarget;
   }

   public void tick(Motions motions) {
      Motion motion = motions.of("grid:scroll", this.scrollTarget);
      motion.to(this.scrollTarget, motions.ms(200.0F), Ease.SOFT);
      this.scroll = motion.get();
   }

   private Motion enter(Motions motions) {
      Motion motion = motions.of("grid:enter", 1.0F);
      if (this.restart) {
         this.restart = false;
         motion.snap(0.0F);
      }

      motion.to(1.0F, motions.ms(570.0F), Ease.SOFT);
      return motion;
   }

   public void layout(GuiLayout layout) {
      this.available = Math.max(layout.px(160.0F), layout.contentWidth() - this.reserved);
      int columns = layout.columns(this.available);
      this.cardWidth = layout.columnWidth(this.available);
      this.themeWidth = this.cardWidth;
      this.cardHeight = layout.rowH;
      if (this.cardX.length != this.modules.size()) {
         this.cardX = new float[this.modules.size()];
         this.cardY = new float[this.modules.size()];
      }

      float top = layout.contentTop();
      float left = layout.contentLeft();
      float y = top;
      this.themesShown = this.settingsPage;
      if (this.themesShown) {
         int themeColumns = columns;
         AshTheme[] themes = AshTheme.shown();

         for (int i = 0; i < themes.length; i++) {
            this.themeX[i] = left + i % themeColumns * (this.themeWidth + layout.themeGap);
            this.themeY[i] = y + i / themeColumns * (layout.themeCardH + layout.themeGap);
         }

         this.themeHeight = layout.themeCardH;
         int themeRows = (themes.length + themeColumns - 1) / themeColumns;
         y += themeRows * (layout.themeCardH + layout.themeGap) + layout.px(18.0F);
      }

      for (int i = 0; i < this.modules.size(); i++) {
         this.cardX[i] = left + i % columns * (this.cardWidth + layout.gridGap);
         this.cardY[i] = y + i / columns * (this.cardHeight + layout.gridGap);
      }

      int rows = (this.modules.size() + columns - 1) / columns;
      y += rows * (this.cardHeight + layout.gridGap);
      this.actionsShown = this.settingsPage;
      if (this.actionsShown) {
         this.actionX = left;
         this.actionW = this.available;
         this.editorY = y;
         y += this.cardHeight + layout.gridGap;
         this.helpY = y;
         y += this.cardHeight + layout.gridGap;
         this.newsY = y;
         y += this.cardHeight + layout.gridGap;
      }

      this.contentHeight = Math.max(0.0F, y - top - layout.gridGap);
      this.clampScroll(layout);
   }

   private void clampScroll(GuiLayout layout) {
      float max = Math.max(0.0F, this.contentHeight - layout.contentHeight());
      this.scrollTarget = Math.max(0.0F, Math.min(max, this.scrollTarget));
      this.scroll = Math.max(0.0F, Math.min(max, this.scroll));
   }

   public void render(
      GuiLayout layout,
      AshTheme theme,
      Motions motions,
      String kicker,
      String title,
      Module configured,
      Module binding,
      AshTheme activeTheme,
      double mouseX,
      double mouseY
   ) {
      this.layout(layout);
      float enter = this.enter(motions).get();
      this.renderHeading(layout, theme, kicker, title, enter);
      float clipTop = layout.contentTop() - layout.px(6.0F);
      float clipHeight = layout.panelBottom() - layout.workPadBottom - clipTop;
      SkijaRenderer.pushScissor(layout.contentLeft() - layout.px(4.0F), clipTop, this.available + layout.px(8.0F), clipHeight);
      if (this.themesShown) {
         this.renderThemes(layout, theme, motions, activeTheme, enter, mouseX, mouseY);
      }

      this.renderCards(layout, theme, motions, configured, binding, enter, mouseX, mouseY);
      if (this.actionsShown) {
         this.renderActionCard(
            layout, theme, motions, enter, "settings:hud-editor:lift", "HUD Editor", "Drag the widgets into place", this.editorY, 0, mouseX, mouseY
         );
         this.renderActionCard(
            layout, theme, motions, enter, "settings:help:lift", "Help", "Keys, commands, and how any of this works", this.helpY, 1, mouseX, mouseY
         );
         this.renderActionCard(layout, theme, motions, enter, "settings:news:lift", "What's New", Changelog.hint(), this.newsY, 2, mouseX, mouseY);
      }

      this.renderLegend(layout, theme, enter);
      if (this.modules.isEmpty() && !this.themesShown) {
         GuiPaint.text(this.emptyCopy, layout.contentLeft(), layout.contentTop() + layout.px(4.0F), layout.descSize, theme.textFaint());
      }

      SkijaRenderer.popScissor();
      GuiPaint.scrollThumb(
         layout.contentLeft() + this.available + layout.px(11.0F), clipTop, layout.px(3.0F), clipHeight, this.contentHeight, this.scroll, theme.accent(0.3F)
      );
   }

   private void renderHeading(GuiLayout layout, AshTheme theme, String kicker, String title, float enter) {
      float slide = (1.0F - enter) * layout.px(11.0F);
      this.alpha(enter);
      float top = layout.panelY + layout.workPadTop;
      GuiPaint.tracked(kicker.toUpperCase(Locale.ROOT), layout.contentLeft() + slide, top, layout.kickerSize, theme.textMuted(), layout.kickerTracking);
      GuiPaint.text(title, layout.contentLeft() + slide, top + layout.kickerSize + layout.kickerGap, layout.titleSize, theme.textBright());
      this.alpha(1.0F);
   }

   private void renderLegend(GuiLayout layout, AshTheme theme, float enter) {
      String legend = "Left click toggles  ·  right click opens settings  ·  middle click binds a key";
      this.alpha(enter * 0.9F);
      GuiPaint.text(legend, layout.contentLeft(), layout.panelBottom() - layout.workPadBottom + layout.px(9.0F), layout.descSize, theme.textFaint());
      this.alpha(1.0F);
   }

   private static float reveal(float enter, int index) {
      float total = 570.0F;
      float delay = Math.min(index, 6) * 55.0F / total;
      return Math.max(0.0F, Math.min(1.0F, (enter - delay) / Math.max(0.05F, 1.0F - delay)));
   }

   private static String[] themeKeys() {
      AshTheme[] themes = AshTheme.values();
      String[] keys = new String[themes.length];

      for (int i = 0; i < themes.length; i++) {
         keys[i] = "theme:" + themes[i].name();
      }

      return keys;
   }

   private String[] cardKeys(Module module) {
      return (String[])this.cardKeys.computeIfAbsent(module, m -> {
         String key = "module:" + m.getClass().getName();
         return new String[]{key + ":lift", key + ":on"};
      });
   }

   private void renderCards(GuiLayout layout, AshTheme theme, Motions motions, Module configured, Module binding, float enter, double mouseX, double mouseY) {
      for (int i = 0; i < this.modules.size(); i++) {
         Module module = (Module)this.modules.get(i);
         float x = this.cardX[i];
         float y = this.cardY[i] - this.scroll;
         if (!(y + this.cardHeight < layout.contentTop() - this.cardHeight) && !(y > layout.panelBottom())) {
            float in = reveal(enter, i);
            if (!(in <= 0.002F)) {
               String[] keys = this.cardKeys(module);
               boolean hovered = GuiPaint.inside(mouseX, mouseY, x, y, this.cardWidth, this.cardHeight) && mouseY >= layout.contentTop() - layout.px(6.0F);
               Motion lift = motions.of(keys[0], 0.0F);
               lift.to(hovered ? 1.0F : 0.0F, motions.ms(220.0F));
               Motion on = motions.of(keys[1], module.isEnabled() ? 1.0F : 0.0F);
               on.to(module.isEnabled() ? 1.0F : 0.0F, motions.ms(220.0F), Ease.THUMB);
               float lifted = y - lift.get() * layout.px(2.0F) + (1.0F - in) * layout.px(10.0F);
               this.alpha(in);
               boolean open = module == configured;
               GuiPaint.cardShadow(layout, x, lifted, this.cardWidth, this.cardHeight, layout.rowRadius, lift.get());
               GuiPaint.round(
                  x,
                  lifted,
                  this.cardWidth,
                  this.cardHeight,
                  layout.rowRadius,
                  open ? theme.rowActive() : AshTheme.blend(theme.row(), theme.rowHover(), lift.get())
               );
               GuiPaint.border(
                  x,
                  lifted,
                  this.cardWidth,
                  this.cardHeight,
                  layout.rowRadius,
                  Math.max(1.0F, layout.unit),
                  open ? theme.rowBorderActive() : AshTheme.blend(theme.rowBorder(), theme.rowBorderHover(), lift.get())
               );
               String cap = null;
               if (binding == module) {
                  cap = "Press a key…";
               } else if (module.hasKeybind()) {
                  cap = KeybindSetting.label(module.getKey());
               }

               float switchX = x + this.cardWidth - layout.rowPadX - layout.switchW;
               float capRight = switchX - layout.px(13.0F);
               float nameRoom = capRight - x - layout.rowPadX;
               if (cap != null) {
                  float capRoom = GuiPaint.width(cap, layout.descSize) + layout.px(10.0F);
                  if (nameRoom - capRoom >= layout.px(56.0F)) {
                     GuiPaint.textRight(
                        cap,
                        capRight,
                        GuiPaint.centredY(lifted, this.cardHeight, layout.descSize),
                        layout.descSize,
                        binding == module ? theme.accent() : theme.textFaint()
                     );
                     nameRoom -= capRoom;
                  }
               }

               GuiPaint.text(
                  GuiPaint.fit(module.name(), nameRoom, layout.nameSize),
                  x + layout.rowPadX,
                  GuiPaint.centredY(lifted, this.cardHeight, layout.nameSize),
                  layout.nameSize,
                  module.isEnabled() ? theme.textBright() : theme.text()
               );
               GuiPaint.toggle(switchX, lifted + (this.cardHeight - layout.switchH) * 0.5F, layout, on.get(), theme);
               this.alpha(1.0F);
            }
         }
      }
   }

   private void renderActionCard(
      GuiLayout layout,
      AshTheme theme,
      Motions motions,
      float enter,
      String liftKey,
      String label,
      String hint,
      float cardY,
      int order,
      double mouseX,
      double mouseY
   ) {
      float y = cardY - this.scroll;
      if (!(y + this.cardHeight < layout.contentTop() - this.cardHeight) && !(y > layout.panelBottom())) {
         float in = reveal(enter, this.modules.size() + order);
         if (!(in <= 0.002F)) {
            float editorX = this.actionX;
            float editorW = this.actionW;
            boolean hovered = GuiPaint.inside(mouseX, mouseY, editorX, y, editorW, this.cardHeight) && mouseY >= layout.contentTop() - layout.px(6.0F);
            Motion lift = motions.of(liftKey, 0.0F);
            lift.to(hovered ? 1.0F : 0.0F, motions.ms(220.0F));
            float lifted = y - lift.get() * layout.px(2.0F) + (1.0F - in) * layout.px(10.0F);
            this.alpha(in);
            GuiPaint.cardShadow(layout, editorX, lifted, editorW, this.cardHeight, layout.rowRadius, lift.get());
            GuiPaint.round(editorX, lifted, editorW, this.cardHeight, layout.rowRadius, AshTheme.blend(theme.row(), theme.rowHover(), lift.get()));
            GuiPaint.border(
               editorX,
               lifted,
               editorW,
               this.cardHeight,
               layout.rowRadius,
               Math.max(1.0F, layout.unit),
               AshTheme.blend(theme.rowBorder(), theme.rowBorderHover(), lift.get())
            );
            GuiPaint.text(
               label,
               editorX + layout.rowPadX,
               GuiPaint.centredY(lifted, this.cardHeight, layout.nameSize),
               layout.nameSize,
               hovered ? theme.textBright() : theme.text()
            );
            float chevronX = editorX + editorW - layout.rowPadX - layout.px(4.0F);
            GuiPaint.textRight(
               hint, chevronX - layout.px(12.0F), GuiPaint.centredY(lifted, this.cardHeight, layout.descSize), layout.descSize, theme.textFaint()
            );
            GuiPaint.chevron(
               chevronX,
               lifted + this.cardHeight * 0.5F,
               layout.px(6.0F),
               -90.0F,
               Math.max(1.0F, layout.unit * 1.1F),
               hovered ? theme.accent() : theme.textMuted()
            );
            this.alpha(1.0F);
         }
      }
   }

   private void renderThemes(GuiLayout layout, AshTheme theme, Motions motions, AshTheme active, float enter, double mouseX, double mouseY) {
      AshTheme[] themes = AshTheme.shown();

      for (int i = 0; i < themes.length; i++) {
         float x = this.themeX[i];
         float y = this.themeY[i] - this.scroll;
         if (!(y + layout.themeCardH < layout.contentTop() - layout.themeCardH) && !(y > layout.panelBottom())) {
            float in = reveal(enter, i);
            if (!(in <= 0.002F)) {
               boolean hovered = GuiPaint.inside(mouseX, mouseY, x, y, this.themeWidth, layout.themeCardH) && mouseY >= layout.contentTop() - layout.px(6.0F);
               Motion lift = motions.of(THEME_KEYS[themes[i].ordinal()], 0.0F);
               lift.to(hovered ? 1.0F : 0.0F, motions.ms(220.0F));
               float lifted = y - lift.get() * layout.px(2.0F) + (1.0F - in) * layout.px(10.0F);
               boolean current = themes[i] == active;
               this.alpha(in);
               GuiPaint.round(
                  x,
                  lifted,
                  this.themeWidth,
                  layout.themeCardH,
                  layout.themeRadius,
                  current ? theme.rowActive() : AshTheme.blend(theme.row(), theme.rowHover(), lift.get())
               );
               GuiPaint.border(
                  x,
                  lifted,
                  this.themeWidth,
                  layout.themeCardH,
                  layout.themeRadius,
                  Math.max(1.0F, layout.unit),
                  current ? theme.rowBorderActive() : AshTheme.blend(theme.rowBorder(), theme.rowBorderHover(), lift.get())
               );
               float inner = this.themeWidth - layout.themePad * 2.0F;
               float swatchY = lifted + layout.themePad;
               int[] colours = themes[i].swatches();
               SkijaRenderer.pushScissorRound(x + layout.themePad, swatchY, inner, layout.swatchH, layout.swatchRadius);

               for (int band = 0; band < colours.length; band++) {
                  GuiPaint.rect(x + layout.themePad + band * (inner / colours.length), swatchY, inner / colours.length + 1.0F, layout.swatchH, colours[band]);
               }

               SkijaRenderer.popScissor();
               float nameY = swatchY + layout.swatchH + layout.px(13.0F);
               GuiPaint.text(themes[i].label(), x + layout.themePad, nameY, layout.themeNameSize, current ? theme.textBright() : theme.text());
               GuiPaint.text(
                  GuiPaint.fit(themes[i].note(), inner, layout.themeNoteSize),
                  x + layout.themePad,
                  nameY + layout.themeNameSize * 1.4F,
                  layout.themeNoteSize,
                  theme.textMuted()
               );
               this.alpha(1.0F);
            }
         }
      }
   }

   public Module moduleAt(GuiLayout layout, double mouseX, double mouseY) {
      if (!this.insideBand(layout, mouseY)) {
         return null;
      } else {
         for (int i = 0; i < this.modules.size(); i++) {
            if (GuiPaint.inside(mouseX, mouseY, this.cardX[i], this.cardY[i] - this.scroll, this.cardWidth, this.cardHeight)) {
               return (Module)this.modules.get(i);
            }
         }

         return null;
      }
   }

   public boolean hudEditorAt(GuiLayout layout, double mouseX, double mouseY) {
      return this.actionsShown
         && this.insideBand(layout, mouseY)
         && GuiPaint.inside(mouseX, mouseY, this.actionX, this.editorY - this.scroll, this.actionW, this.cardHeight);
   }

   public boolean helpAt(GuiLayout layout, double mouseX, double mouseY) {
      return this.actionsShown
         && this.insideBand(layout, mouseY)
         && GuiPaint.inside(mouseX, mouseY, this.actionX, this.helpY - this.scroll, this.actionW, this.cardHeight);
   }

   public boolean newsAt(GuiLayout layout, double mouseX, double mouseY) {
      return this.actionsShown
         && this.insideBand(layout, mouseY)
         && GuiPaint.inside(mouseX, mouseY, this.actionX, this.newsY - this.scroll, this.actionW, this.cardHeight);
   }

   public AshTheme themeAt(GuiLayout layout, double mouseX, double mouseY) {
      if (this.themesShown && this.insideBand(layout, mouseY)) {
         AshTheme[] themes = AshTheme.shown();

         for (int i = 0; i < themes.length; i++) {
            if (GuiPaint.inside(mouseX, mouseY, this.themeX[i], this.themeY[i] - this.scroll, this.themeWidth, layout.themeCardH)) {
               return themes[i];
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public float[] centreOf(Module module) {
      int index = this.modules.indexOf(module);
      return index < 0 ? null : new float[]{this.cardX[index] + this.cardWidth * 0.5F, this.cardY[index] - this.scroll + this.cardHeight * 0.5F};
   }

   public float[] centreOf(AshTheme theme) {
      if (!this.themesShown) {
         return null;
      } else {
         AshTheme[] themes = AshTheme.shown();

         for (int index = 0; index < themes.length; index++) {
            if (themes[index] == theme) {
               return new float[]{this.themeX[index] + this.themeWidth * 0.5F, this.themeY[index] - this.scroll + this.themeHeight * 0.4F};
            }
         }

         return null;
      }
   }

   private boolean insideBand(GuiLayout layout, double mouseY) {
      return mouseY >= layout.contentTop() - layout.px(6.0F) && mouseY <= layout.panelBottom() - layout.workPadBottom;
   }

   public boolean scrolled(GuiLayout layout, double amount) {
      float max = Math.max(0.0F, this.contentHeight - layout.contentHeight());
      if (max <= 0.0F) {
         return false;
      } else {
         this.scrollTarget = Math.max(0.0F, Math.min(max, this.scrollTarget - (float)amount * layout.px(64.0F)));
         return true;
      }
   }
}
