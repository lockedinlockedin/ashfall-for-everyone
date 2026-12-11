package com.notmeower.client.gui;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.gui.ashfall.AshFallGui;
import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.gui.ashfall.EspPreview;
import com.notmeower.client.gui.ashfall.GuiCategory;
import com.notmeower.client.impl.modules.render.CustomCapeModule;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.utils.ClientIdentity;
import com.notmeower.client.render.bindings.SkijaScreen;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
public class ClickGuiScreen extends SkijaScreen {
   private final AshFallGui gui = new AshFallGui();
   private static ClickGuiScreen cached;

   public static ClickGuiScreen instance() {
      if (cached == null) {
         cached = new ClickGuiScreen();
      }

      return cached;
   }

   public ClickGuiScreen() {
      super(ClientIdentity.name());
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   public boolean shouldCloseOnEsc() {
      return false;
   }

   public void added() {
      super.added();
      KeybindSetting.forgetLabels();
      this.gui.opened();
   }

   public void removed() {
      super.removed();
      this.gui.closed();
      AshFallClient.config.save();
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
      if (ClickGuiModule.I != null && ClickGuiModule.I.backgroundBlur.get()) {
         context.blurBeforeThisStratum();
      }
   }

   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float deltaTicks) {
      super.extractRenderState(graphics, mouseX, mouseY, deltaTicks);
      EspPreview.extract(graphics, this.gui.configured(), this.width, this.height);
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float deltaTicks) {
      this.gui.render(this.width, this.height, mouseX, mouseY);
   }

   public void setCategory(Category category) {
      this.gui.showCategory(category);
   }

   public void selectModule(Module module) {
      this.gui.showModule(module);
   }

   public Module configuredModule() {
      return this.gui.configured();
   }

   public float[] cardCentre(Module module) {
      return this.gui.cardCentre(module);
   }

   public float[] cardCentre(AshTheme theme) {
      return this.gui.cardCentre(theme);
   }

   public float[] categoryCentre(GuiCategory entry) {
      return this.gui.categoryCentre(entry);
   }

   public GuiCategory currentCategory() {
      return this.gui.category();
   }

   public float[] sectionCentre(Category section) {
      return this.gui.sectionCentre(section);
   }

   public Category currentSection() {
      return this.gui.section();
   }

   public float[] rowCentre(Setting<?> setting) {
      return this.gui.rowCentre(setting);
   }

   public float[] settingsCentre() {
      return this.gui.settingsCentre();
   }

   public boolean railOverflows() {
      return this.gui.railOverflows();
   }

   public boolean settingsUnder(double x, double y) {
      return this.gui.settingsUnder(x, y);
   }

   public float[] chevronCentre(Setting<?> setting) {
      return this.gui.chevronCentre(setting);
   }

   public float[] valueCentre(Setting<?> setting) {
      return this.gui.valueCentre(setting);
   }

   public boolean typing() {
      return this.gui.typing();
   }

   public boolean isRowShowing(Setting<?> setting) {
      return this.gui.isRowShowing(setting);
   }

   public boolean isGroup(Setting<?> setting) {
      return this.gui.isGroup(setting);
   }

   public boolean isGroupOpen(Setting<?> setting) {
      return this.gui.isGroupOpen(setting);
   }

   public ModeSetting openSelector() {
      return this.gui.openSelector();
   }

   public boolean secretMenuOpen() {
      return this.gui.secretOpen();
   }

   public String secretEntry() {
      return this.gui.secretEntry();
   }

   public String searchQuery() {
      return this.gui.searchQuery();
   }

   public boolean searchFocused() {
      return this.gui.searchFocused();
   }

   public String tooltipText() {
      return this.gui.tooltipText();
   }

   public AshTheme activeTheme() {
      return this.gui.theme();
   }

   public boolean themeTransitioning() {
      return this.gui.transitioning();
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      int button = event.button();
      if (button > 1 && ClickGuiModule.I.closesMenu(KeybindSetting.mouseCode(button)) && !this.gui.typing() && !this.gui.capturingKey()) {
         this.onClose();
         return true;
      } else {
         return this.gui.mouseClicked(event.x(), event.y(), button);
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      return this.gui.mouseReleased();
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      return this.gui.mouseDragged(event.x(), event.y());
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
      return this.gui.mouseScrolled(mouseX, mouseY, dy);
   }

   public boolean keyPressed(KeyEvent event) {
      if (this.gui.keyPressed(event.key(), event.modifiers())) {
         return true;
      } else if (event.key() != 256 && (!ClickGuiModule.I.closesMenu(event.key()) || this.gui.typing() || this.gui.capturingKey())) {
         return super.keyPressed(event);
      } else {
         this.onClose();
         return true;
      }
   }

   public boolean charTyped(CharacterEvent event) {
      return this.gui.charTyped(event.codepoint());
   }

   public void onFilesDrop(List<Path> files) {
      if (!this.gui.filesDropped(files)) {
         if (CustomCapeModule.I != null) {
            for (Path file : files) {
               String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
               if (name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")) {
                  CustomCapeModule.I.accept(file);
                  return;
               }
            }
         }
      }
   }
}
