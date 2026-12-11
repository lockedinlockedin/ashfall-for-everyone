package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.ActionSetting;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.HeaderSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.impl.modules.render.CustomInventoryModule.Style;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.hand.InventoryPass;
import com.notmeower.client.render.ui.menu.MenuText;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@Exclude(
   types = {
         ObfuscationTypes.ACCESS_OBFUSCATION,
         ObfuscationTypes.ARITHMETIC_OBFUSCATION,
         ObfuscationTypes.NUMBER_POOLER,
         ObfuscationTypes.REFERENCE_OBFUSCATION,
         ObfuscationTypes.PARAMETER_OBFUSCATION,
         ObfuscationTypes.RETURN_OBFUSCATION,
         ObfuscationTypes.VIRTUALIZER
   }
)
@Include(
   types = {
         ObfuscationTypes.DEBUG_STRIPPING,
         ObfuscationTypes.METHOD_INLINER,
         ObfuscationTypes.FLOW_OBFUSCATION,
         ObfuscationTypes.NUMBER_OBFUSCATION,
         ObfuscationTypes.CALL_GRAPH_FLATTENING,
         ObfuscationTypes.METHOD_SALTING
   }
)
public class CustomInventoryModule extends Module {
   public static CustomInventoryModule I;
   private static final CustomInventoryModule.Look[] LOOKS = new CustomInventoryModule.Look[]{
      new CustomInventoryModule.Look("Ash Glass", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
         }
      }), new CustomInventoryModule.Look("Ember Forge", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
            m.colours.setValueSilently("Theme");
            m.theme.setValueSilently("Crimson");
            m.style.setValueSilently("Procedural");
            m.pattern.setValueSilently("Embers");
            m.patternStrength.setSilently(1.2);
            m.hover.setValueSilently("Glow");
         }
      }), new CustomInventoryModule.Look("Frost Rain", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
            m.colours.setValueSilently("Theme");
            m.theme.setValueSilently("Frost");
            m.style.setValueSilently("Procedural");
            m.pattern.setValueSilently("Rain");
            m.slotStyle.setValueSilently("Flat");
            m.hover.setValueSilently("Fill");
            m.buttonStyle.setValueSilently("Pills");
            m.effectStyle.setValueSilently("List");
            m.radius.setSilently(8.0);
         }
      }), new CustomInventoryModule.Look("Night Sky", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
            m.colours.setValueSilently("Theme");
            m.theme.setValueSilently("Void");
            m.style.setValueSilently("Procedural");
            m.pattern.setValueSilently("Stars");
            m.effectStyle.setValueSilently("List");
            m.dim.setSilently(70.0);
         }
      }), new CustomInventoryModule.Look("Aurora Veil", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
            m.colours.setValueSilently("Theme");
            m.theme.setValueSilently("Aurora");
            m.style.setValueSilently("Procedural");
            m.pattern.setValueSilently("Veil");
            m.radius.setSilently(10.0);
            m.buttonStyle.setValueSilently("Pills");
            m.hover.setValueSilently("Glow");
         }
      }), new CustomInventoryModule.Look("Ashfall", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
            m.style.setValueSilently("Procedural");
            m.pattern.setValueSilently("Ashfall");
            m.hover.setValueSilently("Glow");
         }
      }), new CustomInventoryModule.Look("Frosted", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
            m.style.setValueSilently("Blur");
            m.opacity.setSilently(60.0);
            m.hover.setValueSilently("Fill");
            m.radius.setSilently(8.0);
         }
      }), new CustomInventoryModule.Look("Minimal", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
            m.style.setValueSilently("Solid");
            m.slotStyle.setValueSilently("Off");
            m.shadow.setValueSilently(false);
            m.radius.setSilently(4.0);
            m.buttonStyle.setValueSilently("Text");
            m.effectStyle.setValueSilently("Icons");
            m.dim.setSilently(40.0);
         }
      }), new CustomInventoryModule.Look("Classic", new Consumer<CustomInventoryModule>() {
         public void accept(CustomInventoryModule m) {
            m.style.setValueSilently("Solid");
            m.radius.setSilently(0.0);
            m.slotRadius.setSilently(0.0);
            m.slotSize.setSilently(18.0);
            m.shadow.setValueSilently(false);
            m.hoverLift.setValueSilently(false);
            m.hoverAnimation.setValueSilently(false);
         }
      })
   };
   public final ModeSetting look = this.register(
      new ModeSetting("Look", LOOKS[0].name(), lookNames()).describe("Pick a preset look and press Apply. You can still change everything below after.")
   );
   public final ActionSetting applyLook = this.register(
      new ActionSetting("Apply look", "Apply", this::applyLook).describe("Sets every setting below to match the look above.")
   );
   private final HeaderSetting colourSection = this.register(new HeaderSetting("Colour scheme"));
   public final ModeSetting colours = this.register(
      new ModeSetting("Colours", "Client", "Client", "Theme", "Custom")
         .describe("Client follows the ClickGUI theme. Theme picks one just for the inventory. Custom lets you set every colour.")
   );
   public final ModeSetting theme = this.register(
      new ModeSetting("Theme", AshTheme.ASH.label(), AshTheme.allLabels()).shownOptions(AshTheme::labels).describe("The colour theme used for the inventory.")
   );
   public final ActionSetting startFromTheme = this.register(
      new ActionSetting("Start from theme", "Copy", this::copyThemeIntoCustom).describe("Copies the chosen theme's colours into the custom colours below.")
   );
   private final Map<CustomInventoryModule.Hue, RgbSetting> custom = new EnumMap(CustomInventoryModule.Hue.class);
   private final HeaderSetting panelSection;
   public final ModeSetting style;
   public final ModeSetting gradient;
   public final ModeSetting pattern;
   public final NumberSetting patternStrength;
   public final NumberSetting patternSpeed;
   public final NumberSetting patternScale;
   public final NumberSetting panelBlurStrength;
   public final NumberSetting opacity;
   public final NumberSetting radius;
   private final HeaderSetting slotSection;
   public final ModeSetting slotStyle;
   public final NumberSetting slotSize;
   public final NumberSetting slotRadius;
   public final BooleanSetting slotBorder;
   public final ModeSetting hover;
   public final BooleanSetting hoverLift;
   public final BooleanSetting hoverAnimation;
   private final HeaderSetting extrasSection;
   public final BooleanSetting potionEffects;
   public final ModeSetting effectStyle;
   public final BooleanSetting effectTimers;
   public final ModeSetting effectSide;
   public final ModeSetting buttonStyle;
   private final HeaderSetting fineSection;
   public final NumberSetting dim;
   public final BooleanSetting worldBlur;
   public final NumberSetting worldBlurStrength;
   public final NumberSetting padding;
   public final BooleanSetting border;
   public final BooleanSetting shadow;
   public final ModeSetting font;
   public final NumberSetting textSize;
   public final BooleanSetting title;
   public final BooleanSetting inventoryLabel;
   private final HeaderSetting screenSection;
   public final BooleanSetting inventory;
   public final BooleanSetting modelWindow;
   public final BooleanSetting craftingArrow;
   public final BooleanSetting recipeBook;
   public final BooleanSetting chests;
   public final BooleanSetting otherContainers;

   private static String[] lookNames() {
      String[] names = new String[LOOKS.length];

      for (int i = 0; i < LOOKS.length; i++) {
         names[i] = LOOKS[i].name();
      }

      return names;
   }

   public CustomInventoryModule() {
      super("Custom Inventory", "Custom game inventories with various visual improvements such as shaders", Category.RENDER, -1, false, true);
      CustomInventoryModule.Palette ash = CustomInventoryModule.Palette.of(AshTheme.ASH, 0.91F, 0.55F);

      for (CustomInventoryModule.Hue hue : CustomInventoryModule.Hue.values()) {
         this.custom.put(hue, (RgbSetting)this.register((RgbSetting)new RgbSetting(hue.label, ash.get(hue)).describe(hue.blurb)));
      }

      this.panelSection = this.register(new HeaderSetting("Panel"));
      this.style = this.register(
         new ModeSetting("Panel style", "Procedural", "Gradient", "Procedural", "Solid", "Blur")
            .describe("Gradient is a soft fade, Procedural is a moving pattern, Solid is plain colour, Blur blurs the world behind the panel.")
      );
      this.gradient = this.register(
         new ModeSetting("Gradient direction", "Diagonal", "Diagonal", "Vertical", "Horizontal").describe("Which way the light runs across the panel.")
      );
      this.pattern = this.register(
         new ModeSetting("Pattern", "Embers", InventoryPass.PRESETS).describe("Which moving pattern fills the panel. Uses the theme's colours.")
      );
      this.patternStrength = this.register(new NumberSetting("Pattern strength", 1.2, 0.2, 2.5, 0.05, "x").describe("How bright the pattern is."));
      this.patternSpeed = this.register(new NumberSetting("Pattern speed", 1.0, 0.0, 3.0, 0.05, "x").describe("How fast it moves. Zero holds it still."));
      this.patternScale = this.register(new NumberSetting("Pattern scale", 1.0, 0.4, 3.0, 0.05, "x").describe("How large its detail is."));
      this.panelBlurStrength = this.register(new NumberSetting("Frost strength", 12.0, 2.0, 30.0, 1.0).describe("How blurry the world is behind the panel."));
      this.opacity = this.register(
         new NumberSetting("Panel opacity", 91.0, 20.0, 100.0, 1.0, "%").describe("How solid the panel is. Lower lets the world show through.")
      );
      this.radius = this.register(new NumberSetting("Corner radius", 6.0, 0.0, 14.0, 0.5).describe("How rounded the panel's corners are. Zero is a square."));
      this.slotSection = this.register(new HeaderSetting("Slots and hover", false));
      this.slotStyle = this.register(
         new ModeSetting("Slots", "Wells", "Wells", "Flat", "Off")
            .describe("Wells are rounded with an edge, Flat is a plain square, Off draws nothing under items.")
      );
      this.slotSize = this.register(
         new NumberSetting("Slot size", 16.0, 12.0, 18.0, 1.0).describe("How big the background behind each item is. Items stay the same size.")
      );
      this.slotRadius = this.register(new NumberSetting("Slot radius", 3.0, 0.0, 8.0, 0.5).describe("How rounded each slot's corners are."));
      this.slotBorder = this.register(new BooleanSetting("Slot border", true).describe("A thin line around each slot."));
      this.hover = this.register(
         new ModeSetting("Hover", "Ring", "Ring", "Fill", "Glow", "Off")
            .describe("How the slot under your mouse is marked: a ring, a fill, a glow, or nothing.")
      );
      this.hoverLift = this.register(new BooleanSetting("Hover lift", true).describe("Makes the slot under your mouse slightly bigger."));
      this.hoverAnimation = this.register(new BooleanSetting("Hover animation", true).describe("Fades the hover effect in and out."));
      this.extrasSection = this.register(new HeaderSetting("Effects and buttons", false));
      this.potionEffects = this.register(
         new BooleanSetting("Potion effects", true)
            .movedFrom("Custom Screens", "Potion Effects")
            .describe("Shows your active potion effects beside the inventory.")
      );
      this.effectStyle = this.register(
         new ModeSetting("Effect style", "Plates", "Plates", "List", "Icons").describe("A plate per effect, one list of them, or just the icons.")
      );
      this.effectTimers = this.register(new BooleanSetting("Effect timers", true).describe("The time left under each effect's name."));
      this.effectSide = this.register(new ModeSetting("Effect side", "Right", "Right", "Left").describe("Which side of the inventory the effects sit on."));
      this.buttonStyle = this.register(
         new ModeSetting("Button style", "Rows", "Rows", "Pills", "Text")
            .describe("The layout buttons beside the inventory: rounded rows, fully round pills, or bare text.")
      );
      this.fineSection = this.register(new HeaderSetting("Fine tuning", false));
      this.dim = this.register(
         new NumberSetting("Dim", 55.0, 0.0, 100.0, 1.0, "%").describe("How dark the world goes behind an open menu. Zero leaves it as it is.")
      );
      this.worldBlur = this.register(
         new BooleanSetting("Blur world", false).describe("Blurs the world behind an open menu, like the pause menu. Costs some FPS.")
      );
      this.worldBlurStrength = this.register(new NumberSetting("World blur strength", 8.0, 2.0, 24.0, 1.0).describe("How strong the world blur is."));
      this.padding = this.register(new NumberSetting("Panel padding", 0.0, 0.0, 16.0, 1.0).describe("Extra space between the slots and the edge of the panel."));
      this.border = this.register(new BooleanSetting("Border", true).describe("A thin line around the panel."));
      this.shadow = this.register(new BooleanSetting("Shadow", true).describe("Adds a soft shadow under the panel."));
      this.font = this.register(
         new ModeSetting("Font", "Client", "Client", "Regular", "Bold", "Barlow", "Open Sans", "Titillium")
            .describe("The font used for text in the inventory.")
      );
      this.textSize = this.register(new NumberSetting("Text size", 9.0, 6.0, 14.0, 0.5).describe("How large the labels are."));
      this.title = this.register(new BooleanSetting("Title", true).describe("The menu's name at the top of the panel."));
      this.inventoryLabel = this.register(
         new BooleanSetting("Inventory caption", true).describe("The small Inventory caption over your own rows in a chest menu.")
      );
      this.screenSection = this.register(new HeaderSetting("Screens", false));
      this.inventory = this.register(
         new BooleanSetting("Inventory", true).describe("Restyles your own inventory. The three settings under it only apply there.")
      );
      this.modelWindow = this.register(new BooleanSetting("Model window", true).describe("A darker window behind your character."));
      this.craftingArrow = this.register(new BooleanSetting("Crafting arrow", true).describe("The small arrow between the crafting grid and its result."));
      this.recipeBook = this.register(
         new BooleanSetting("Recipe book button", false).describe("Keeps Minecraft's recipe book button. It opens an empty book on SkyBlock.")
      );
      this.chests = this.register(new BooleanSetting("Chests", true).describe("Restyles chest menus. That's most menus on SkyBlock."));
      this.otherContainers = this.register(
         new BooleanSetting("Other containers", true).describe("Restyles shulker boxes, hoppers and dispensers. Furnaces and anvils keep their normal look.")
      );
      I = this;
      this.setEnabledSilent(true);
      BooleanSupplier customOn = () -> this.colours.is("Custom");
      section(this.colourSection, this.colours, this.theme, this.startFromTheme);
      this.theme.visibleWhen(() -> !this.colours.is("Client"));
      this.startFromTheme.visibleWhen(customOn);

      for (RgbSetting row : this.custom.values()) {
         row.visibleWhen(customOn).revealedBy(this.colourSection);
      }

      section(
         this.panelSection,
         this.style,
         this.gradient,
         this.pattern,
         this.patternStrength,
         this.patternSpeed,
         this.patternScale,
         this.panelBlurStrength,
         this.opacity,
         this.radius
      );
      this.gradient.visibleWhen(() -> this.style.is("Gradient"));
      BooleanSupplier procedural = () -> this.style.is("Procedural");
      this.pattern.visibleWhen(procedural);
      this.patternStrength.visibleWhen(procedural);
      this.patternSpeed.visibleWhen(procedural);
      this.patternScale.visibleWhen(procedural);
      this.panelBlurStrength.visibleWhen(() -> this.style.is("Blur"));
      this.opacity.visibleWhen(() -> !this.colours.is("Custom"));
      section(this.slotSection, this.slotStyle, this.slotSize, this.slotRadius, this.slotBorder, this.hover, this.hoverLift, this.hoverAnimation);
      BooleanSupplier wells = () -> !this.slotStyle.is("Off");
      this.slotSize.visibleWhen(wells);
      this.slotRadius.visibleWhen(() -> this.slotStyle.is("Wells"));
      this.slotBorder.visibleWhen(() -> this.slotStyle.is("Wells"));
      BooleanSupplier hovering = () -> !this.hover.is("Off");
      this.hoverLift.visibleWhen(hovering);
      this.hoverAnimation.visibleWhen(hovering);
      section(this.extrasSection, this.potionEffects, this.effectStyle, this.effectTimers, this.effectSide, this.buttonStyle);
      this.effectStyle.visibleWhen(this.potionEffects::get);
      this.effectTimers.visibleWhen(() -> this.potionEffects.get() && !this.effectStyle.is("Icons"));
      this.effectSide.visibleWhen(this.potionEffects::get);
      section(
         this.fineSection,
         this.dim,
         this.worldBlur,
         this.worldBlurStrength,
         this.padding,
         this.border,
         this.shadow,
         this.font,
         this.textSize,
         this.title,
         this.inventoryLabel
      );
      this.dim.visibleWhen(() -> !this.colours.is("Custom"));
      this.worldBlurStrength.visibleWhen(this.worldBlur::get);
      section(this.screenSection, this.inventory, this.modelWindow, this.craftingArrow, this.recipeBook, this.chests, this.otherContainers);
      BooleanSupplier onInventory = this.inventory::get;
      this.modelWindow.visibleWhen(onInventory);
      this.craftingArrow.visibleWhen(onInventory);
      this.recipeBook.visibleWhen(onInventory);
   }

   private static void section(HeaderSetting heading, Setting<?>... rows) {
      for (Setting<?> row : rows) {
         row.revealedBy(heading);
      }
   }

   private void applyLook() {
      String chosen = this.look.get();
      this.baseline();

      for (CustomInventoryModule.Look candidate : LOOKS) {
         if (candidate.name().equals(chosen)) {
            candidate.apply().accept(this);
            break;
         }
      }

      this.look.setValue(chosen);
   }

   private void baseline() {
      Setting<?>[] knobs = new Setting[]{
         this.colours,
         this.theme,
         this.style,
         this.gradient,
         this.pattern,
         this.patternStrength,
         this.patternSpeed,
         this.patternScale,
         this.panelBlurStrength,
         this.opacity,
         this.radius,
         this.padding,
         this.border,
         this.shadow,
         this.dim,
         this.worldBlur,
         this.slotStyle,
         this.slotSize,
         this.slotRadius,
         this.slotBorder,
         this.hover,
         this.hoverLift,
         this.hoverAnimation,
         this.buttonStyle,
         this.effectStyle,
         this.effectTimers
      };

      for (Setting<?> knob : knobs) {
         shipped(knob);
      }
   }

   private static <T> void shipped(Setting<T> knob) {
      knob.setValueSilently(knob.initial());
   }

   public RgbSetting custom(CustomInventoryModule.Hue hue) {
      return (RgbSetting)this.custom.get(hue);
   }

   public static Style style() {
      CustomInventoryModule m = I;
      return m == null
         ? defaults()
         : new Style(
            m.palette(),
            m.worldBlur.get(),
            (float)m.worldBlurStrength.get(),
            m.style.get(),
            m.gradient.get(),
            Math.max(0, m.pattern.index()),
            (float)m.patternStrength.get(),
            (float)m.patternSpeed.get(),
            (float)m.patternScale.get(),
            (float)m.panelBlurStrength.get(),
            (float)m.radius.get(),
            (float)m.padding.get(),
            m.border.get(),
            m.shadow.get(),
            m.slotStyle.get(),
            (float)m.slotSize.get(),
            (float)m.slotRadius.get(),
            m.slotBorder.get(),
            m.hover.get(),
            m.hoverLift.get(),
            m.hoverAnimation.get(),
            m.face(),
            (float)m.textSize.get(),
            m.title.get(),
            m.inventoryLabel.get(),
            m.modelWindow.get(),
            m.craftingArrow.get(),
            m.buttonStyle.get(),
            m.effectStyle.get(),
            m.effectTimers.get(),
            m.effectSide.is("Left")
         );
   }

   public static Style defaults() {
      return new Style(
         CustomInventoryModule.Palette.of(AshTheme.ASH, 0.91F, 0.55F),
         false,
         8.0F,
         "Gradient",
         "Diagonal",
         0,
         1.0F,
         1.0F,
         1.0F,
         12.0F,
         6.0F,
         0.0F,
         true,
         true,
         "Wells",
         16.0F,
         3.0F,
         true,
         "Ring",
         true,
         true,
         MenuText.face(),
         9.0F,
         true,
         true,
         true,
         true,
         "Rows",
         "Plates",
         true,
         false
      );
   }

   private CustomInventoryModule.Palette palette() {
      return this.colours.is("Custom")
         ? CustomInventoryModule.Palette.of(this.custom)
         : CustomInventoryModule.Palette.of(this.chosenTheme(), (float)(this.opacity.get() / 100.0), (float)(this.dim.get() / 100.0));
   }

   private AshTheme chosenTheme() {
      if (this.colours.is("Client")) {
         return ClickGuiModule.I == null ? AshTheme.ASH : AshTheme.byLabel(ClickGuiModule.I.theme.get());
      } else {
         return AshTheme.byLabel(this.theme.get());
      }
   }

   private void copyThemeIntoCustom() {
      CustomInventoryModule.Palette source = CustomInventoryModule.Palette.of(
         this.chosenTheme(), (float)(this.opacity.get() / 100.0), (float)(this.dim.get() / 100.0)
      );
      CustomInventoryModule.Hue[] hues = CustomInventoryModule.Hue.values();

      for (int i = 0; i < hues.length; i++) {
         RgbSetting row = (RgbSetting)this.custom.get(hues[i]);
         if (i < hues.length - 1) {
            row.setValueSilently(source.get(hues[i]));
         } else {
            row.setValue(source.get(hues[i]));
         }
      }
   }

   private SkijaFont face() {
      String var1 = this.font.get();

      return switch (var1) {
         case "Regular" -> SkijaRenderer.defaultFont;
         case "Bold" -> SkijaRenderer.boldFont;
         case "Barlow" -> SkijaRenderer.swappableFonts[1];
         case "Open Sans" -> SkijaRenderer.swappableFonts[2];
         case "Titillium" -> SkijaRenderer.swappableFonts[3];
         default -> MenuText.face();
      };
   }

   private static int withAlpha(int argb, float alpha) {
      int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
      return a << 24 | argb & 16777215;
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(
      types = {
            ObfuscationTypes.DEBUG_STRIPPING,
            ObfuscationTypes.METHOD_INLINER,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING
      }
   )
   public static enum Hue {
      DIM("Dim colour", "The tint over the world behind a menu. More opaque means darker."),
      PANEL("Panel colour", "The panel behind the slots."),
      PANEL_BORDER("Panel border colour", "The line around the panel."),
      WASH_TOP("Wash light", "The lit end of the diagonal wash across the panel."),
      WASH_BOTTOM("Wash dark", "The dark end of it."),
      SHADOW("Shadow colour", "The shadow under the panel."),
      SLOT("Slot colour", "The well under each item."),
      SLOT_BORDER("Slot border colour", "The line around each well."),
      HOVER("Hover colour", "The ring or the glow on the slot under your pointer."),
      HOVER_FILL("Hover fill", "The well under your pointer."),
      TITLE("Title colour", "The menu's name."),
      CAPTION("Caption colour", "The Inventory caption over your own rows."),
      ARROW("Arrow colour", "The crafting arrow."),
      ACCENT("Accent colour", "The edge and label of the layout button in use."),
      MODEL("Model window colour", "The window behind your character."),
      MODEL_BORDER("Model window border", "The line around that window."),
      BUTTON("Button colour", "A layout button at rest."),
      BUTTON_HOVER("Button hover colour", "A layout button under your pointer."),
      BUTTON_ACTIVE("Button active colour", "The layout button in use."),
      BUTTON_BORDER("Button border colour", "The line around a button."),
      BUTTON_HOVER_BORDER("Button hover border", "That line under your pointer."),
      BUTTON_TEXT("Button text colour", "A button's label."),
      BUTTON_HOVER_TEXT("Button hover text", "That label under your pointer."),
      EFFECT_PLATE("Effect plate colour", "The plate behind each effect."),
      EFFECT_BORDER("Effect border colour", "The line around an effect's plate."),
      EFFECT_NAME("Effect name colour", "An effect's name."),
      EFFECT_TIME("Effect timer colour", "The time left on an effect.");

      private final String label;
      private final String blurb;

      private Hue(String label, String blurb) {
         this.label = label;
         this.blurb = blurb;
      }
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(
      types = {
            ObfuscationTypes.DEBUG_STRIPPING,
            ObfuscationTypes.METHOD_INLINER,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING
      }
   )
   private record Look(String name, Consumer<CustomInventoryModule> apply) {
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(
      types = {
            ObfuscationTypes.DEBUG_STRIPPING,
            ObfuscationTypes.METHOD_INLINER,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING
      }
   )
   public static final class Palette {
      private final int[] colours = new int[CustomInventoryModule.Hue.values().length];

      public int get(CustomInventoryModule.Hue hue) {
         return this.colours[hue.ordinal()];
      }

      public static CustomInventoryModule.Palette of(AshTheme theme, float opacity, float dim) {
         CustomInventoryModule.Palette palette = new CustomInventoryModule.Palette();

         for (CustomInventoryModule.Hue hue : CustomInventoryModule.Hue.values()) {
            palette.colours[hue.ordinal()] = switch (hue) {
               case DIM -> CustomInventoryModule.withAlpha(theme.scrim(), dim);
               case PANEL -> CustomInventoryModule.withAlpha(theme.panel(), opacity);
               case PANEL_BORDER -> theme.panelBorder();
               case WASH_TOP -> theme.workTop();
               case WASH_BOTTOM -> theme.workBottom();
               case SHADOW -> 2097152000;
               case SLOT -> theme.field();
               case SLOT_BORDER -> theme.fieldBorder();
               case HOVER, ACCENT -> theme.accent();
               case HOVER_FILL -> theme.fieldHover();
               case TITLE -> theme.textBright();
               case CAPTION, EFFECT_TIME -> theme.textMuted();
               case ARROW -> theme.textFaint();
               case MODEL -> theme.track();
               case MODEL_BORDER -> theme.trackBorder();
               case BUTTON, EFFECT_PLATE -> theme.row();
               case BUTTON_HOVER -> theme.rowHover();
               case BUTTON_ACTIVE -> theme.rowActive();
               case BUTTON_BORDER, EFFECT_BORDER -> theme.rowBorder();
               case BUTTON_HOVER_BORDER -> theme.rowBorderHover();
               case BUTTON_TEXT -> theme.textLabel();
               case BUTTON_HOVER_TEXT -> theme.textHover();
               case EFFECT_NAME -> theme.text();
            };
         }

         return palette;
      }

      static CustomInventoryModule.Palette of(Map<CustomInventoryModule.Hue, RgbSetting> rows) {
         CustomInventoryModule.Palette palette = new CustomInventoryModule.Palette();

         for (CustomInventoryModule.Hue hue : CustomInventoryModule.Hue.values()) {
            palette.colours[hue.ordinal()] = ((RgbSetting)rows.get(hue)).argb();
         }

         return palette;
      }
   }
}
