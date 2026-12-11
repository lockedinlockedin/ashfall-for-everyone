package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.modules.ModuleManager;
import com.notmeower.client.api.modules.ModuleManager.Hit;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.PathSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.gui.Changelog;
import com.notmeower.client.gui.ClickGuiScreen;
import com.notmeower.client.gui.HelpTopics;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.utils.Keybinds;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
public final class AshFallGui {
   private final Motions motions = new Motions();
   private final Particles particles = new Particles();
   private final CategoryRail rail = new CategoryRail();
   private final ModuleGrid grid = new ModuleGrid();
   private final SettingsDrawer drawer = new SettingsDrawer();
   private final Selector selector = new Selector();
   private final TextEdit text = new TextEdit();
   private final ColorPopup colours = new ColorPopup(this.text);
   private final SearchField search = new SearchField();
   private final Tooltip tooltip = new Tooltip();
   private final ThemeWipe wipe = new ThemeWipe();
   private final SecretMenu secret = new SecretMenu();
   private static GuiCategory lastCategory = GuiCategory.RENDER;
   private static Category lastSection = Category.DUNGEONS;
   private static boolean lastSettings;
   private static String lastModule = "";
   private static String lastQuery = "";
   private static boolean restoredThisLaunch;
   private GuiCategory category = GuiCategory.RENDER;
   private Category section = Category.DUNGEONS;
   private boolean settingsPage;
   private GuiCategory pendingCategory;
   private Category pendingSection;
   private boolean pendingSettings;
   private boolean pendingSectionChange;
   private boolean pendingClearSearch;
   private boolean pending;
   private Module binding;
   private boolean swallowNextChar;
   private String shownQuery = "";
   private final Map<Module, Setting<?>> matchedRows = new HashMap();
   private float scrollBeforeSearch;
   private AshTheme theme = AshTheme.ASH;
   private GuiLayout layout = GuiLayout.of(1920.0F, 1080.0F, 100.0);
   private float lift;
   private float previewShown;
   private float openAlpha = 1.0F;
   private float previewShift;

   public void opened() {
      this.motions.clear();
      this.motions.resetClock();
      this.selector.close();
      this.colours.close();
      SoundPicker.I.close();
      this.text.blur();
      this.search.clear();
      this.tooltip.clear();
      this.secret.reset();
      this.shownQuery = "";
      this.binding = null;
      this.pending = false;
      this.theme = AshTheme.byLabel(ClickGuiModule.I.theme.get());
      if (!ClickGuiModule.I.rememberCategory.get()) {
         this.drawer.reset();
         lastModule = "";
         lastQuery = "";
         this.category = GuiCategory.RENDER;
         this.section = Category.DUNGEONS;
         this.settingsPage = false;
         this.loadPage(true, 0.0F);
      } else {
         if (!restoredThisLaunch) {
            restoredThisLaunch = true;
            this.restoreSavedPage();
         }

         this.category = lastCategory;
         this.section = lastSection;
         this.settingsPage = lastSettings;
         this.search.restore(lastQuery);
         this.drawer.settle();
         this.loadPage(true, this.grid.scrollOffset());
         this.restoreDrawer();
      }
   }

   private void restoreDrawer() {
      if (!this.drawer.isOpen() && !lastModule.isEmpty()) {
         for (Module candidate : this.shownModules()) {
            if (candidate.getName().equals(lastModule)) {
               this.drawer.toggle(candidate);
               return;
            }
         }
      }
   }

   private List<Module> shownModules() {
      if (!this.search.active()) {
         return this.pageModules();
      } else {
         List<Module> hits = new ArrayList();

         for (Hit hit : ModuleManager.search(this.search.query())) {
            hits.add(hit.module());
         }

         return hits;
      }
   }

   public void closed() {
      lastCategory = this.category;
      lastSection = this.section;
      lastSettings = this.settingsPage;
      lastModule = this.drawer.lastShown() == null ? "" : this.drawer.lastShown().getName();
      lastQuery = this.search.query().replace('|', ' ');
      if (ClickGuiModule.I.rememberCategory.get()) {
         ClickGuiModule.I.lastPage.set(this.category.name() + "|" + this.section.name() + "|" + this.settingsPage + "|" + lastModule + "|" + lastQuery);
      }

      this.selector.close();
      this.colours.close();
      SoundPicker.I.close();
      this.text.blur();
      this.search.clear();
      this.tooltip.clear();
      this.secret.reset();
      this.stopBinding();
   }

   private void stopBinding() {
      this.binding = null;
   }

   private void restoreSavedPage() {
      String[] parts = ClickGuiModule.I.lastPage.get().split("\\|");
      if (parts.length >= 3) {
         for (GuiCategory entry : GuiCategory.values()) {
            if (entry.name().equals(parts[0])) {
               lastCategory = entry;
               break;
            }
         }

         for (Category candidate : GuiCategory.SKYBLOCK.sections()) {
            if (candidate.name().equals(parts[1])) {
               lastSection = candidate;
               break;
            }
         }

         lastSettings = Boolean.parseBoolean(parts[2]);
         lastModule = parts.length > 3 ? parts[3] : "";
         lastQuery = parts.length > 4 ? parts[4] : "";
      }
   }

   private void loadPage() {
      this.loadPage(true, 0.0F);
   }

   private void loadPage(boolean animate, float scrollTo) {
      boolean themes = false;
      this.matchedRows.clear();
      List<Module> page;
      if (this.search.active()) {
         List<Hit> hits = ModuleManager.search(this.search.query());
         page = new ArrayList(hits.size());

         for (Hit hit : hits) {
            page.add(hit.module());
            if (hit.setting() != null) {
               this.matchedRows.put(hit.module(), hit.setting());
            }
         }

         this.grid.setEmptyCopy("Nothing matches \"" + this.search.query() + "\".");
      } else if (this.settingsPage) {
         page = this.pageModules();
         themes = true;
         this.grid.setEmptyCopy("Nothing in this section yet.");
      } else {
         page = this.pageModules();
         this.grid.setEmptyCopy("Nothing in this section yet.");
      }

      this.grid.setPage(page, themes, animate, scrollTo);
      this.shownQuery = this.search.query();
   }

   private List<Module> pageModules() {
      return this.settingsPage
         ? GuiCategory.modules(Category.SETTINGS)
         : GuiCategory.modules(this.category.sectioned() ? this.section : this.category.defaultSection());
   }

   private void advanceSearch() {
      String now = this.search.query();
      if (!now.equals(this.shownQuery)) {
         boolean entering = this.shownQuery.isEmpty();
         boolean leaving = now.isEmpty();
         if (entering) {
            this.scrollBeforeSearch = this.grid.scrollOffset();
         }

         if (entering || leaving) {
            this.drawer.close();
            this.selector.close();
            this.colours.close();
            SoundPicker.I.close();
         }

         this.loadPage(entering || leaving, leaving ? this.scrollBeforeSearch : 0.0F);
      }
   }

   public void showCategory(Category target) {
      if (target == Category.SETTINGS) {
         this.requestPage(this.category, this.section, true);
      } else {
         GuiCategory entry = GuiCategory.of(target);
         if (entry != null) {
            this.requestPage(entry, target, false);
         }
      }
   }

   public void showModule(Module target) {
      if (target == null) {
         this.drawer.close();
      } else if (this.drawer.module() != target) {
         this.drawer.toggle(target);
      }
   }

   public Module configured() {
      return this.drawer.module();
   }

   public float[] cardCentre(Module module) {
      float[] at = this.grid.centreOf(module);
      return at == null ? null : new float[]{at[0], at[1] + this.lift};
   }

   public float[] cardCentre(AshTheme candidate) {
      float[] at = this.grid.centreOf(candidate);
      return at == null ? null : new float[]{at[0], at[1] + this.lift};
   }

   public float[] categoryCentre(GuiCategory entry) {
      float[] at = this.rail.centreOf(this.layout, entry);
      return at == null ? null : new float[]{at[0], at[1] + this.lift};
   }

   public float[] settingsCentre() {
      float[] at = this.rail.centreOfSettings(this.layout);
      return new float[]{at[0], at[1] + this.lift};
   }

   public boolean railOverflows() {
      return this.rail.overflows(this.layout);
   }

   public boolean settingsUnder(double x, double y) {
      return this.rail.hit(this.layout, x, y - this.lift).kind() == CategoryRail$HitKind.SETTINGS;
   }

   public GuiCategory category() {
      return this.settingsPage ? null : this.category;
   }

   public float[] sectionCentre(Category target) {
      float[] at = this.rail.centreOfSection(this.layout, target);
      return at == null ? null : new float[]{at[0], at[1] + this.lift};
   }

   public Category section() {
      return this.section;
   }

   public float[] rowCentre(Setting<?> setting) {
      float[] at = this.drawer.centreOf(this.layout, this.motions, setting);
      return at == null ? null : new float[]{at[0], at[1] + this.lift};
   }

   public float[] chevronCentre(Setting<?> setting) {
      float[] at = this.drawer.chevronCentre(this.layout, this.motions, setting);
      return at == null ? null : new float[]{at[0], at[1] + this.lift};
   }

   public float[] valueCentre(Setting<?> setting) {
      float[] at = this.drawer.valueCentre(this.layout, this.motions, setting);
      return at == null ? null : new float[]{at[0], at[1] + this.lift};
   }

   public boolean isRowShowing(Setting<?> setting) {
      return this.drawer.isRowShowing(this.layout, setting);
   }

   public boolean isGroupOpen(Setting<?> setting) {
      return this.drawer.isExpanded(setting);
   }

   public boolean isGroup(Setting<?> setting) {
      return this.drawer.isParent(setting);
   }

   public ModeSetting openSelector() {
      return this.selector.isOpen() ? this.selector.target() : null;
   }

   public String searchQuery() {
      return this.search.query();
   }

   public boolean searchFocused() {
      return this.search.focused();
   }

   public boolean secretOpen() {
      return this.secret.isOpen();
   }

   public String secretEntry() {
      return this.secret.entry();
   }

   public String tooltipText() {
      return this.tooltip.showing();
   }

   public AshTheme theme() {
      return this.theme;
   }

   public boolean transitioning() {
      return this.wipe.running();
   }

   private void requestPage(GuiCategory target, Category targetSection, boolean settings) {
      boolean sectionChanges = !settings && target.sectioned() && target.covers(targetSection);
      Category wanted = sectionChanges ? targetSection : this.section;
      if (settings != this.settingsPage || target != this.category || !settings && target.sectioned() && wanted != this.section) {
         this.pendingCategory = target;
         this.pendingSection = wanted;
         this.pendingSectionChange = sectionChanges;
         this.pendingSettings = settings;
         this.pendingClearSearch = this.search.active();
         this.pending = true;
         this.stopBinding();
         this.drawer.close();
         this.selector.close();
         this.colours.close();
         SoundPicker.I.close();
         this.text.blur();
      }
   }

   private void advancePage() {
      Motion swap = this.motions.of("page:swap", 1.0F);
      if (this.pending) {
         swap.to(0.0F, this.motions.ms(170.0F), Ease.SOFT);
         if (swap.get() <= 0.03F) {
            this.category = this.pendingCategory;
            if (this.pendingSectionChange || this.pendingCategory.sectioned()) {
               this.section = this.pendingSection;
            }

            this.settingsPage = this.pendingSettings;
            this.pending = false;
            if (this.pendingClearSearch) {
               this.search.clear();
               this.pendingClearSearch = false;
            }

            this.loadPage();
            swap.snap(1.0F);
         }
      } else {
         swap.to(1.0F, 1.0F);
      }

      this.grid.setPageAlpha(swap.get());
   }

   public void render(float width, float height, double mouseX, double mouseY) {
      boolean reduced = ClickGuiModule.I.reducedMotion.get();
      float delta = this.motions.beginFrame(reduced);
      Motion preview = this.motions.of("preview:esp", 0.0F);
      boolean previewing = EspPreview.wants(this.drawer.module());
      preview.to(previewing ? 1.0F : 0.0F, this.motions.ms(previewing ? 320.0F : 180.0F));
      this.previewShown = preview.get();
      if (previewing) {
         this.previewShift = EspPreview.shift(width, height, this.drawer.module());
      }

      this.layout = GuiLayout.of(width, height, ClickGuiModule.I.scale.get(), this.previewShift * this.previewShown);
      Motion open = this.motions.of("gui:open", 0.0F);
      open.to(1.0F, this.motions.ms(520.0F));
      this.lift = (1.0F - open.get()) * this.layout.px(14.0F);
      this.advanceSearch();
      this.advancePage();
      float reserved = this.motions.of("drawer:slide", 0.0F).get() * this.layout.drawerW;
      this.grid.setReserved(reserved);
      this.search.layout(this.layout, Math.max(this.layout.px(160.0F), this.layout.contentWidth() - reserved));
      this.grid.tick(this.motions);
      this.drawer.tick(this.motions);
      this.rail.tick(this.motions, this.settingsPage ? null : this.category);
      this.selector.tick(this.motions);
      this.wipe.advance(delta, reduced ? 0.2F : 1.0F);
      this.particles.advance(delta, this.theme.particles(), reduced);
      double hitY = mouseY - this.lift;
      this.advanceTooltip(mouseX, hitY);
      GuiPaint.rect(0.0F, 0.0F, width, height, this.theme.scrim());
      this.openAlpha = open.get();
      SkijaRenderer.globalAlpha(open.get());
      SkijaRenderer.save();
      SkijaRenderer.translate(0.0F, this.lift);
      AshTheme outgoing = this.wipe.outgoing();
      if (this.wipe.running() && outgoing != null) {
         this.renderInterface(outgoing, mouseX, hitY);
         this.wipe.clipRevealed(this.layout, reduced ? 0.2F : 1.0F);
         this.renderInterface(this.theme, mouseX, hitY);
         SkijaRenderer.popScissor();
         this.wipe.renderEdge(this.layout, this.theme, reduced ? 0.2F : 1.0F);
      } else {
         this.renderInterface(this.theme, mouseX, hitY);
      }

      this.secret.render(this.layout, this.theme, this.motions, mouseX, hitY);
      SkijaRenderer.restore();
      SkijaRenderer.globalAlpha(1.0F);
   }

   private void advanceTooltip(double mouseX, double mouseY) {
      this.grid.layout(this.layout);
      String key = null;
      String copy = null;
      if (!this.colours.isOpen() && !this.selector.isOpen() && !this.secret.isOpen() && !SoundPicker.I.isOpen()) {
         if (this.drawer.contains(this.layout, this.motions, mouseX, mouseY)) {
            Setting<?> row = ClickGuiModule.I.settingTips.get() ? this.drawer.settingAt(this.layout, this.motions, mouseX, mouseY) : null;
            if (row != null) {
               key = "setting:" + this.drawer.module().getClass().getName() + "/" + row.getName();
               copy = row.description();
            }

            this.tooltip.advance(this.motions, key, copy, mouseX, mouseY);
            return;
         }

         Module hovered = this.grid.moduleAt(this.layout, mouseX, mouseY);
         boolean describe = ClickGuiModule.I.moduleTips.get();
         if (hovered == null || !describe && this.binding != hovered) {
            if (hovered == null && describe && this.settingsPage && this.grid.hudEditorAt(this.layout, mouseX, mouseY)) {
               key = "settings:hud-editor";
               copy = "Arrange every HUD widget by dragging it. Escape comes back here.";
            } else if (hovered == null && describe && this.settingsPage && this.grid.helpAt(this.layout, mouseX, mouseY)) {
               key = "settings:help";
               copy = "The key that opens this menu, what the mouse buttons do, and every command. Escape comes back here.";
            } else if (hovered == null && describe && this.settingsPage && this.grid.newsAt(this.layout, mouseX, mouseY)) {
               key = "settings:news";
               copy = "What changed in each update, newest first. Escape comes back here.";
            }
         } else {
            key = "module:" + hovered.getClass().getName();
            copy = this.binding == hovered
               ? "Press a key or click to bind it. Escape or Backspace unbinds it, right click leaves it alone."
               : hovered.description();
         }
      }

      this.tooltip.advance(this.motions, key, copy, mouseX, mouseY);
   }

   private void renderInterface(AshTheme active, double mouseX, double mouseY) {
      this.particles.render(active.particles(), 0.0F, 0.0F, this.layout.width, this.layout.height, this.layout.unit, 1.0F);
      SkijaRenderer.dropShadow(
         this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.px(28.0F), 1.0F, this.layout.panelRadius
      );
      GuiPaint.round(this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.panelRadius, active.panel());
      SkijaRenderer.pushScissorRound(this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.panelRadius);
      SkijaRenderer.linearGradient(
         this.layout.workX,
         this.layout.panelY,
         this.layout.workW,
         this.layout.panelH,
         this.layout.workX,
         this.layout.panelY,
         this.layout.workX + this.layout.workW * 0.6F,
         this.layout.panelBottom(),
         new int[]{active.workTop(), active.workBottom()},
         null
      );
      this.particles.render(active.particles(), this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.unit, 0.45F);
      this.rail.render(this.layout, active, this.motions, this.category, this.section, this.settingsPage, mouseX, mouseY);
      this.grid.render(this.layout, active, this.motions, this.kicker(), this.title(), this.drawer.module(), this.binding, this.theme, mouseX, mouseY);
      this.search.render(this.layout, active, this.motions, mouseX, mouseY);
      this.drawer.render(this.layout, active, this.motions, this.selector, this.colours, this.text, mouseX, mouseY);
      SkijaRenderer.popScissor();
      GuiPaint.border(
         this.layout.panelX,
         this.layout.panelY,
         this.layout.panelW,
         this.layout.panelH,
         this.layout.panelRadius,
         Math.max(1.0F, this.layout.unit),
         active.panelBorder()
      );
      EspPreview.render(this.layout, active, this.previewShown, this.openAlpha * this.previewShown, this.openAlpha, mouseX, mouseY);
      this.selector.render(this.layout, active, this.motions, mouseX, mouseY);
      this.colours.render(this.layout, active);
      SoundPicker.I.render(this.layout, active, mouseX, mouseY);
      this.tooltip.render(this.layout, active, this.motions);
   }

   private String kicker() {
      if (this.search.active()) {
         return "Search";
      } else if (this.settingsPage) {
         return "AshFall";
      } else {
         return this.category.sectioned() ? this.category.label() : "Category";
      }
   }

   private String title() {
      if (this.search.active()) {
         int found = this.grid.size();
         return found == 0 ? "No results" : (found == 1 ? "1 result" : found + " results");
      } else if (this.settingsPage) {
         return "Settings";
      } else {
         return this.category.sectioned() ? this.section.label() : this.category.label();
      }
   }

   public boolean mouseClicked(double mouseX, double screenY, int button) {
      double mouseY = screenY - this.lift;
      if (this.secret.isOpen()) {
         return this.secret.click(this.layout, mouseX, mouseY);
      } else if (SoundPicker.I.isOpen()) {
         if (SoundPicker.I.click(mouseX, mouseY, this.layout)) {
            return true;
         } else if (!this.drawer.contains(this.layout, this.motions, mouseX, mouseY)) {
            SoundPicker.I.close();
            return true;
         } else {
            int before = SoundPicker.I.changes();
            boolean taken = this.drawer.click(this.layout, this.motions, this.selector, this.colours, this.text, this.theme, mouseX, mouseY, button);
            if (SoundPicker.I.changes() == before) {
               SoundPicker.I.close();
            }

            return taken;
         }
      } else if (this.colours.isOpen()) {
         if (this.colours.click(mouseX, mouseY, this.layout)) {
            return true;
         } else {
            this.colours.close();
            return true;
         }
      } else if (this.selector.isOpen()) {
         return this.selector.click(mouseX, mouseY);
      } else if (this.binding != null) {
         Module target = this.binding;
         this.stopBinding();
         if (button != 1) {
            int code = KeybindSetting.mouseCode(button);
            target.setKeybind(code);
            Keybinds.announce(target.name(), code, target);
         }

         return true;
      } else if (this.drawer.contains(this.layout, this.motions, mouseX, mouseY)) {
         return this.drawer.click(this.layout, this.motions, this.selector, this.colours, this.text, this.theme, mouseX, mouseY, button);
      } else if (EspPreview.press(this.layout, this.drawer.module(), mouseX, mouseY)) {
         return true;
      } else {
         this.drawer.stopCapture();
         this.text.blur();
         if (this.search.click(this.layout, mouseX, mouseY)) {
            return true;
         } else {
            this.search.blur();
            Module card = this.grid.moduleAt(this.layout, mouseX, mouseY);
            if (card != null) {
               switch (button) {
                  case 0:
                     card.toggle();
                     break;
                  case 1:
                     this.openSettings(card);
                     break;
                  case 2:
                     this.binding = card;
               }

               return true;
            } else {
               if (this.settingsPage) {
                  if (this.grid.hudEditorAt(this.layout, mouseX, mouseY)) {
                     if (button == 0) {
                        Minecraft.getInstance().setScreen(new HudEditorScreen(ClickGuiScreen.instance()));
                     }

                     return true;
                  }

                  if (this.grid.helpAt(this.layout, mouseX, mouseY)) {
                     if (button == 0) {
                        Minecraft.getInstance().setScreen(HelpTopics.screen(ClickGuiScreen.instance()));
                     }

                     return true;
                  }

                  if (this.grid.newsAt(this.layout, mouseX, mouseY)) {
                     if (button == 0) {
                        Minecraft.getInstance().setScreen(Changelog.screen(ClickGuiScreen.instance()));
                     }

                     return true;
                  }

                  AshTheme picked = this.grid.themeAt(this.layout, mouseX, mouseY);
                  if (picked != null) {
                     this.pickTheme(picked);
                     return true;
                  }
               }

               CategoryRail$Hit hit = this.rail.hit(this.layout, mouseX, mouseY);
               switch (hit.kind()) {
                  case SETTINGS:
                     this.requestPage(this.category, this.section, true);
                     return true;
                  case SECTION:
                     this.requestPage(GuiCategory.SKYBLOCK, GuiCategory.SKYBLOCK.sections()[hit.index()], false);
                     return true;
                  case CATEGORY:
                     GuiCategory target = GuiCategory.values()[hit.index()];
                     this.requestPage(target, this.section, false);
                     return true;
                  default:
                     if (!GuiPaint.inside(mouseX, mouseY, this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH)) {
                        this.drawer.close();
                     }

                     return true;
               }
            }
         }
      }
   }

   private void openSettings(Module card) {
      boolean opening = this.drawer.module() != card;
      this.drawer.toggle(card);
      Setting<?> row = (Setting<?>)this.matchedRows.get(card);
      if (opening && row != null) {
         this.drawer.revealAndScrollTo(this.layout, this.motions, row);
      }
   }

   private void pickTheme(AshTheme picked) {
      if (picked != this.theme) {
         if (!this.wipe.running()) {
            AshTheme previous = this.theme;
            this.theme = picked;
            ClickGuiModule.I.theme.setValue(picked.label());
            this.wipe.begin(previous, picked);
         }
      }
   }

   public boolean mouseReleased() {
      return this.colours.released() | this.drawer.released() | EspPreview.release();
   }

   public boolean mouseDragged(double mouseX, double screenY) {
      if (EspPreview.drag(mouseX, screenY - this.lift)) {
         return true;
      } else {
         return this.colours.dragged(mouseX, screenY - this.lift, this.layout) ? true : this.drawer.dragged(mouseX);
      }
   }

   public boolean mouseScrolled(double mouseX, double screenY, double amount) {
      double mouseY = screenY - this.lift;
      if (this.secret.isOpen()) {
         return true;
      } else if (SoundPicker.I.isOpen() && SoundPicker.I.contains(mouseX, mouseY, this.layout)) {
         return SoundPicker.I.scrolled(amount);
      } else if (this.selector.isOpen()) {
         return this.selector.scrolled(amount);
      } else if (this.drawer.contains(this.layout, this.motions, mouseX, mouseY)) {
         return this.drawer.scrolled(this.layout, amount);
      } else if (EspPreview.scrolled(this.layout, this.drawer.module(), mouseX, mouseY, amount)) {
         return true;
      } else {
         return mouseX >= this.layout.workX && mouseX <= this.layout.panelRight()
            ? this.grid.scrolled(this.layout, amount)
            : this.rail.scrolled(this.layout, mouseX, mouseY, amount);
      }
   }

   public boolean keyPressed(int key, int modifiers) {
      this.swallowNextChar = false;
      if (this.secret.isOpen()) {
         return this.secret.keyPressed(key, modifiers);
      } else if (this.binding != null) {
         Module target = this.binding;
         this.stopBinding();
         if (key != 259 && key != 256) {
            target.setKeybind(key);
            Keybinds.announce(target.name(), key, target);
         } else {
            target.clearKeybind();
         }

         this.swallowNextChar = true;
         return true;
      } else if (SoundPicker.I.isOpen()) {
         return SoundPicker.I.keyPressed(key, modifiers);
      } else if (this.drawer.keyPressed(key)) {
         this.swallowNextChar = true;
         return true;
      } else if (this.selector.isOpen()) {
         return this.selector.keyPressed(key);
      } else if (this.text.target() != null && this.text.keyPressed(key, modifiers)) {
         return true;
      } else if (!this.search.focused() || key != 257 && key != 335) {
         if (this.search.keyPressed(key, modifiers)) {
            return true;
         } else if (!this.typing() && this.secret.arm(key)) {
            this.swallowNextChar = true;
            return true;
         } else {
            if (key == 256) {
               if (this.colours.isOpen()) {
                  this.colours.close();
                  return true;
               }

               if (this.search.active()) {
                  this.search.clear();
                  return true;
               }
            }

            return false;
         }
      } else {
         Module top = this.grid.first();
         if (top != null) {
            this.openSettings(top);
         }

         this.search.blur();
         return true;
      }
   }

   public boolean charTyped(int codePoint) {
      if (this.swallowNextChar) {
         this.swallowNextChar = false;
         return true;
      } else if (codePoint >= 32 && codePoint != 127) {
         boolean supplementary = Character.isSupplementaryCodePoint(codePoint);
         if (this.secret.isOpen()) {
            return supplementary || this.secret.charTyped((char)codePoint);
         } else if (SoundPicker.I.isOpen()) {
            SoundPicker.I.typed(Character.toString(codePoint));
            return true;
         } else {
            StringSetting focused = this.text.target();
            if (focused != null) {
               this.text.insert(Character.toString(codePoint));
               return true;
            } else if (supplementary) {
               return false;
            } else {
               char character = (char)codePoint;
               return this.search.charTyped(character) ? true : this.search.typeToSearch(character);
            }
         }
      } else {
         return false;
      }
   }

   public boolean typing() {
      return this.text.target() != null || this.search.focused();
   }

   public boolean capturingKey() {
      return this.binding != null || this.drawer.capturing() instanceof KeybindSetting;
   }

   public boolean filesDropped(List<Path> files) {
      if (this.text.target() instanceof PathSetting path) {
         List<Path> usable = new ArrayList(files);
         if (usable.isEmpty()) {
            return false;
         } else {
            path.set(((Path)usable.get(0)).toString());
            return true;
         }
      } else {
         return false;
      }
   }
}
