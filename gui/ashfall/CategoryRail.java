package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;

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
public final class CategoryRail {
   private final float[] categoryY = new float[GuiCategory.values().length];
   private float sectionsTop;
   private float sectionsHeight;
   private float settingsY;
   private float listTop;
   private float listBottom;
   private float overflow;
   private float scroll;
   private float scrollTarget;
   private float open;

   public void tick(Motions motions, GuiCategory active) {
      Motion motion = motions.of("rail:sections", 0.0F);
      motion.to(active == GuiCategory.SKYBLOCK ? 1.0F : 0.0F, motions.ms(340.0F));
      this.open = motion.get();
      Motion slide = motions.of("rail:scroll", this.scrollTarget);
      slide.to(this.scrollTarget, motions.ms(220.0F));
      this.scroll = slide.get();
   }

   public boolean scrolled(GuiLayout layout, double mouseX, double mouseY, double amount) {
      this.layout(layout);
      if (!(this.overflow <= 0.0F)
         && !(mouseX < layout.railX)
         && !(mouseX > layout.railX + layout.railW)
         && !(mouseY < this.listTop)
         && !(mouseY > this.listBottom)) {
         this.scrollTarget = Math.max(0.0F, Math.min(this.overflow, this.scrollTarget - (float)amount * layout.px(48.0F)));
         return true;
      } else {
         return false;
      }
   }

   private static float sectionsFullHeight(GuiLayout layout) {
      return GuiCategory.SKYBLOCK.sections().length * layout.subH + layout.px(6.0F);
   }

   public void layout(GuiLayout layout) {
      this.settingsY = layout.panelBottom() - layout.railBottom - layout.catH;
      this.listTop = layout.panelY + layout.railTop + layout.brandH + layout.px(8.0F);
      this.listBottom = this.settingsY - layout.settingsSlotGap - layout.px(2.0F);
      float height = 0.0F;
      GuiCategory[] all = GuiCategory.values();

      for (GuiCategory entry : all) {
         height += layout.catH + layout.catGap;
         if (entry == GuiCategory.SKYBLOCK) {
            height += sectionsFullHeight(layout) * this.open;
         }
      }

      height -= layout.catGap;
      this.overflow = Math.max(0.0F, height - (this.listBottom - this.listTop));
      this.scrollTarget = Math.max(0.0F, Math.min(this.overflow, this.scrollTarget));
      this.scroll = Math.max(0.0F, Math.min(this.overflow, this.scroll));
      float y = this.listTop - this.scroll;

      for (int i = 0; i < all.length; i++) {
         this.categoryY[i] = y;
         y += layout.catH + layout.catGap;
         if (all[i] == GuiCategory.SKYBLOCK) {
            this.sectionsTop = y;
            this.sectionsHeight = sectionsFullHeight(layout) * this.open;
            y += this.sectionsHeight;
         }
      }
   }

   public void render(
      GuiLayout layout, AshTheme theme, Motions motions, GuiCategory active, Category section, boolean settingsOpen, double mouseX, double mouseY
   ) {
      this.layout(layout);
      GuiPaint.rect(layout.railX, layout.panelY, layout.railW, layout.panelH, theme.rail());
      GuiPaint.hairlineV(layout.railX + layout.railW - layout.unit, layout.panelY, layout.panelH, theme.railDivider());
      this.renderBrand(layout, theme);
      float entryX = layout.railX + layout.railPadX;
      float entryW = layout.railW - layout.railPadX * 2.0F;
      SkijaRenderer.pushScissor(layout.railX, this.listTop, layout.railW, Math.max(0.0F, this.listBottom - this.listTop));
      Motion gliderY = motions.of("rail:glider", this.categoryY[active.ordinal()]);
      Motion gliderFade = motions.of("rail:gliderFade", 1.0F);
      gliderY.to(this.categoryY[active.ordinal()], motions.ms(400.0F));
      gliderFade.to(settingsOpen ? 0.0F : 1.0F, motions.ms(200.0F));
      if (gliderFade.get() > 0.01F) {
         SkijaRenderer.globalAlpha(gliderFade.get());
         GuiPaint.round(entryX, gliderY.get(), entryW, layout.catH, layout.catRadius, theme.glider());
         GuiPaint.indicator(layout, theme, entryX - layout.px(6.0F), gliderY.get() + layout.indicatorInset, layout.catH - layout.indicatorInset * 2.0F);
         SkijaRenderer.globalAlpha(1.0F);
      }

      GuiCategory[] all = GuiCategory.values();

      for (int i = 0; i < all.length; i++) {
         boolean current = !settingsOpen && all[i] == active;
         float y = this.categoryY[i];
         boolean hovered = GuiPaint.inside(mouseX, mouseY, entryX, y, entryW, layout.catH);
         Motion slide = motions.of("rail:hover:" + all[i].name(), 0.0F);
         slide.to(hovered && !current ? 1.0F : 0.0F, motions.ms(200.0F));
         if (hovered && !current) {
            GuiPaint.round(entryX, y, entryW, layout.catH, layout.catRadius, theme.hoverWash());
         }

         int colour = current ? theme.textBright() : (hovered ? theme.textHover() : theme.textIdle());
         GuiPaint.text(
            all[i].label(), entryX + layout.catPadX + slide.get() * layout.px(2.0F), GuiPaint.centredY(y, layout.catH, layout.catSize), layout.catSize, colour
         );
         if (all[i].sectioned()) {
            GuiPaint.chevron(
               entryX + entryW - layout.px(12.0F),
               y + layout.catH * 0.5F,
               layout.px(6.0F),
               -90.0F + this.open * 90.0F,
               Math.max(1.0F, layout.unit * 1.1F),
               current ? theme.textHover() : theme.textIdle()
            );
         }
      }

      this.renderSections(layout, theme, section, mouseX, mouseY);
      SkijaRenderer.popScissor();
      this.renderScrollHint(layout, theme);
      this.renderSettings(layout, theme, settingsOpen, mouseX, mouseY);
   }

   private void renderScrollHint(GuiLayout layout, AshTheme theme) {
      if (!(this.overflow <= 0.0F)) {
         float fade = layout.px(18.0F);
         int ground = theme.rail();
         int clear = ground & 16777215;
         if (this.scroll > 0.5F) {
            SkijaRenderer.gradientRect(layout.railX, this.listTop, layout.railW - layout.unit, fade, ground, clear, true);
         }

         if (this.overflow - this.scroll > 0.5F) {
            SkijaRenderer.gradientRect(layout.railX, this.listBottom - fade, layout.railW - layout.unit, fade, clear, ground, true);
         }
      }
   }

   private void renderBrand(GuiLayout layout, AshTheme theme) {
      float x = layout.railX + layout.railPadX + layout.brandPadX;
      float top = layout.panelY + layout.railTop;
      float logoY = top + (layout.brandH - layout.px(14.0F) - layout.logoSize) * 0.5F;
      GuiPaint.logo(x, logoY, layout.logoSize);
      GuiPaint.tracked(
         "ASHFALL",
         x + layout.logoSize + layout.brandGap,
         GuiPaint.centredY(logoY, layout.logoSize, layout.wordSize),
         layout.wordSize,
         -986639,
         layout.wordTracking
      );
      GuiPaint.hairline(layout.railX + layout.railPadX, top + layout.brandH - layout.unit, layout.railW - layout.railPadX * 2.0F, theme.hairline());
   }

   private void renderSections(GuiLayout layout, AshTheme theme, Category section, double mouseX, double mouseY) {
      if (!(this.sectionsHeight <= 0.5F)) {
         float x = layout.railX + layout.railPadX + layout.subIndent;
         float w = layout.railW - layout.railPadX * 2.0F - layout.subIndent;
         Category[] sections = GuiCategory.SKYBLOCK.sections();
         SkijaRenderer.pushScissor(layout.railX, this.sectionsTop, layout.railW, this.sectionsHeight);
         GuiPaint.hairlineV(x - layout.px(10.0F), this.sectionsTop + layout.px(2.0F), Math.max(0.0F, this.sectionsHeight - layout.px(5.0F)), theme.hairline());
         SkijaRenderer.globalAlpha(this.open);

         for (int i = 0; i < sections.length; i++) {
            float y = this.sectionRowY(layout, i);
            boolean current = sections[i] == section;
            boolean hovered = GuiPaint.inside(mouseX, mouseY, x, y, w, layout.subH);
            if (current) {
               GuiPaint.round(x, y, w, layout.subH, layout.subRadius, theme.glider());
               GuiPaint.indicator(layout, theme, x - layout.px(5.0F), y + layout.px(7.0F), layout.subH - layout.px(14.0F));
            } else if (hovered) {
               GuiPaint.round(x, y, w, layout.subH, layout.subRadius, theme.hoverWash());
            }

            GuiPaint.text(
               sections[i].label(),
               x + layout.px(10.0F),
               GuiPaint.centredY(y, layout.subH, layout.subSize),
               layout.subSize,
               current ? theme.textBright() : (hovered ? theme.textHover() : theme.textIdle())
            );
         }

         SkijaRenderer.globalAlpha(1.0F);
         SkijaRenderer.popScissor();
      }
   }

   private float sectionRowY(GuiLayout layout, int index) {
      return this.sectionsTop + layout.px(3.0F) + index * layout.subH - (1.0F - this.open) * sectionsFullHeight(layout) * 0.5F;
   }

   private void renderSettings(GuiLayout layout, AshTheme theme, boolean active, double mouseX, double mouseY) {
      float x = layout.railX + layout.railPadX;
      float w = layout.railW - layout.railPadX * 2.0F;
      GuiPaint.hairline(x, this.settingsY - layout.settingsSlotGap, w, theme.hairline());
      boolean hovered = GuiPaint.inside(mouseX, mouseY, x, this.settingsY, w, layout.catH);
      if (active) {
         GuiPaint.round(x, this.settingsY, w, layout.catH, layout.catRadius, theme.glider());
         GuiPaint.indicator(layout, theme, x - layout.px(6.0F), this.settingsY + layout.indicatorInset, layout.catH - layout.indicatorInset * 2.0F);
      } else if (hovered) {
         GuiPaint.round(x, this.settingsY, w, layout.catH, layout.catRadius, theme.hoverWash());
      }

      GuiPaint.text(
         "Settings",
         x + layout.catPadX,
         GuiPaint.centredY(this.settingsY, layout.catH, layout.catSize),
         layout.catSize,
         active ? theme.textBright() : (hovered ? theme.textHover() : theme.textIdle())
      );
   }

   public CategoryRail.Hit hit(GuiLayout layout, double mouseX, double mouseY) {
      this.layout(layout);
      float x = layout.railX + layout.railPadX;
      float w = layout.railW - layout.railPadX * 2.0F;
      if (GuiPaint.inside(mouseX, mouseY, x, this.settingsY, w, layout.catH)) {
         return new CategoryRail.Hit(CategoryRail.HitKind.SETTINGS, -1);
      } else if (!(mouseY < this.listTop) && !(mouseY > this.listBottom)) {
         if (this.sectionsHeight > 0.5F) {
            float sx = x + layout.subIndent;
            float sw = w - layout.subIndent;

            for (int i = 0; i < GuiCategory.SKYBLOCK.sections().length; i++) {
               float y = this.sectionRowY(layout, i);
               if (!(y < this.sectionsTop)
                  && !(y + layout.subH > this.sectionsTop + this.sectionsHeight)
                  && GuiPaint.inside(mouseX, mouseY, sx, y, sw, layout.subH)) {
                  return new CategoryRail.Hit(CategoryRail.HitKind.SECTION, i);
               }
            }
         }

         GuiCategory[] all = GuiCategory.values();

         for (int ix = 0; ix < all.length; ix++) {
            if (GuiPaint.inside(mouseX, mouseY, x, this.categoryY[ix], w, layout.catH)) {
               return new CategoryRail.Hit(CategoryRail.HitKind.CATEGORY, ix);
            }
         }

         return CategoryRail.Hit.NONE;
      } else {
         return CategoryRail.Hit.NONE;
      }
   }

   public float[] centreOf(GuiLayout layout, GuiCategory entry) {
      this.layout(layout);
      float x = layout.railX + layout.railPadX;
      float w = layout.railW - layout.railPadX * 2.0F;
      float y = this.categoryY[entry.ordinal()] + layout.catH * 0.5F;
      return !(y < this.listTop) && !(y > this.listBottom) ? new float[]{x + w * 0.5F, y} : null;
   }

   public float[] centreOfSettings(GuiLayout layout) {
      this.layout(layout);
      float x = layout.railX + layout.railPadX;
      float w = layout.railW - layout.railPadX * 2.0F;
      return new float[]{x + w * 0.5F, this.settingsY + layout.catH * 0.5F};
   }

   public boolean overflows(GuiLayout layout) {
      this.layout(layout);
      return this.overflow > 0.0F;
   }

   public float[] centreOfSection(GuiLayout layout, Category section) {
      this.layout(layout);
      if (this.sectionsHeight <= layout.subH) {
         return null;
      } else {
         Category[] sections = GuiCategory.SKYBLOCK.sections();
         float x = layout.railX + layout.railPadX + layout.subIndent;
         float w = layout.railW - layout.railPadX * 2.0F - layout.subIndent;

         for (int i = 0; i < sections.length; i++) {
            if (sections[i] == section) {
               float y = this.sectionRowY(layout, i);
               if (!(y < this.sectionsTop) && !(y + layout.subH > this.sectionsTop + this.sectionsHeight)) {
                  return new float[]{x + w * 0.5F, y + layout.subH * 0.5F};
               }

               return null;
            }
         }

         return null;
      }
   }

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
   public record Hit(CategoryRail.HitKind kind, int index) {
      public static final CategoryRail.Hit NONE = new CategoryRail.Hit(CategoryRail.HitKind.NONE, -1);
   }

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
   public static enum HitKind {
      NONE,
      CATEGORY,
      SECTION,
      SETTINGS;
   }
}
