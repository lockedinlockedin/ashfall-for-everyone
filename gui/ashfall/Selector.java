package com.notmeower.client.gui.ashfall;

import com.notmeower.client.api.settings.ModeSetting;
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
public final class Selector {
   private static final int VISIBLE = 8;
   private static final float MENU_MS = 420.0F;
   private static final float CHEVRON_MS = 320.0F;
   private static final float STAGGER_MS = 35.0F;
   private ModeSetting target;
   private ModeSetting leaving;
   private String ownerKey = "";
   private float anchorX;
   private float anchorY;
   private float anchorW;
   private boolean anchored;
   private int scroll;
   private int highlight = -1;
   private int hovered = -1;
   private float rowTop;
   private float rowHeight;
   private int rowCount;
   private float menuX;
   private float menuW;
   private String motionKey = "selector:";
   private String motionKeyFor = "";

   public boolean isOpen() {
      return this.target != null;
   }

   public ModeSetting target() {
      return this.target;
   }

   public boolean isOpenFor(ModeSetting setting) {
      return this.target == setting;
   }

   public void open(ModeSetting setting, String key) {
      this.target = setting;
      this.leaving = setting;
      this.ownerKey = key;
      this.highlight = setting.index();
      this.scroll = Math.max(0, Math.min(setting.index() - 4, setting.count() - 8));
      this.anchored = false;
   }

   public void close() {
      this.target = null;
      this.hovered = -1;
   }

   public void anchor(float x, float y, float width) {
      this.anchorX = x;
      this.anchorY = y;
      this.anchorW = width;
      this.anchored = true;
   }

   private Motion motion(Motions motions) {
      if (this.motionKeyFor != this.ownerKey) {
         this.motionKey = "selector:" + this.ownerKey;
         this.motionKeyFor = this.ownerKey;
      }

      return motions.of(this.motionKey, 0.0F);
   }

   public float chevronDegrees(Motions motions, String key, String motionKey) {
      Motion motion = motions.of(motionKey, 0.0F);
      motion.to(this.isOpen() && this.ownerKey.equals(key) ? 1.0F : 0.0F, motions.ms(320.0F));
      return motion.get() * 180.0F;
   }

   public void tick(Motions motions) {
      if (!this.ownerKey.isEmpty()) {
         this.motion(motions).to(this.isOpen() ? 1.0F : 0.0F, motions.ms(420.0F));
      }
   }

   public void render(GuiLayout layout, AshTheme theme, Motions motions, double mouseX, double mouseY) {
      ModeSetting shown = this.target != null ? this.target : this.leaving;
      float open = this.ownerKey.isEmpty() ? 0.0F : this.motion(motions).get();
      if (shown != null && this.anchored && !(open <= 0.002F)) {
         this.rowCount = Math.min(shown.count(), 8);
         this.rowHeight = layout.optionH;
         float padding = layout.px(5.0F) * open;
         float fullHeight = this.rowCount * this.rowHeight + padding * 2.0F;
         float height = fullHeight * open;
         this.menuW = this.anchorW;

         for (String option : shown.options()) {
            this.menuW = Math.max(this.menuW, GuiPaint.width(option, layout.fieldSize) + layout.px(56.0F));
         }

         this.menuW = Math.min(this.menuW, layout.drawerW - layout.px(8.0F));
         this.menuX = Math.min(this.anchorX, layout.panelRight() - this.menuW - layout.px(8.0F));
         float below = layout.panelBottom() - (this.anchorY + layout.fieldH + layout.px(5.0F));
         boolean upward = below < fullHeight && this.anchorY - fullHeight - layout.px(5.0F) > layout.panelY;
         float top = upward ? this.anchorY - layout.px(5.0F) - height : this.anchorY + layout.fieldH + layout.px(5.0F);
         top += (1.0F - open) * layout.px(upward ? 7.0F : -7.0F);
         this.rowTop = top + padding;
         SkijaRenderer.globalAlpha(open);
         SkijaRenderer.dropShadow(this.menuX, top, this.menuW, height, layout.px(13.0F), 1.0F, layout.menuRadius);
         GuiPaint.round(this.menuX, top, this.menuW, height, layout.menuRadius, theme.menu());
         GuiPaint.border(this.menuX, top, this.menuW, height, layout.menuRadius, Math.max(1.0F, layout.unit), theme.menuBorder());
         this.hovered = -1;
         SkijaRenderer.pushScissorRound(this.menuX, top, this.menuW, height, layout.menuRadius);

         for (int row = 0; row < this.rowCount; row++) {
            int index = this.scroll + row;
            if (index >= shown.count()) {
               break;
            }

            float y = this.rowTop + row * this.rowHeight;
            float delay = row * 35.0F / 420.0F;
            float reveal = Math.max(0.0F, Math.min(1.0F, (open - delay) / Math.max(0.05F, 1.0F - delay)));
            if (!(reveal <= 0.002F)) {
               boolean selected = index == shown.index();
               boolean over = GuiPaint.inside(mouseX, mouseY, this.menuX, y, this.menuW, this.rowHeight) && mouseY >= top && mouseY < top + height;
               if (over) {
                  this.hovered = index;
               }

               float inset = layout.px(5.0F);
               if (selected) {
                  GuiPaint.round(this.menuX + inset, y, this.menuW - inset * 2.0F, this.rowHeight, layout.fieldRadius, theme.menuRowSelected());
               } else if (over || index == this.highlight) {
                  GuiPaint.round(this.menuX + inset, y, this.menuW - inset * 2.0F, this.rowHeight, layout.fieldRadius, theme.menuRowHover());
               }

               float slide = (1.0F - reveal) * layout.px(8.0F);
               float textX = this.menuX + inset + layout.px(9.0F) - slide;
               SkijaRenderer.globalAlpha(open * reveal);
               GuiPaint.text(
                  GuiPaint.fit(shown.options()[index], this.menuW - layout.px(46.0F), layout.fieldSize),
                  textX,
                  GuiPaint.centredY(y, this.rowHeight, layout.fieldSize),
                  layout.fieldSize,
                  selected ? theme.textBright() : theme.textLabel()
               );
               if (selected) {
                  GuiPaint.check(
                     this.menuX + this.menuW - layout.px(19.0F),
                     y + this.rowHeight * 0.5F,
                     layout.px(9.0F),
                     Math.max(1.2F, layout.px(1.5F)),
                     theme.textBright()
                  );
               }

               SkijaRenderer.globalAlpha(open);
            }
         }

         SkijaRenderer.popScissor();
         if (shown.count() > 8) {
            int colour = theme.textFaint();
            if (this.scroll > 0) {
               GuiPaint.chevron(this.menuX + this.menuW - layout.px(11.0F), top + layout.px(9.0F), layout.px(6.0F), 180.0F, Math.max(1.0F, layout.unit), colour);
            }

            if (this.scroll + this.rowCount < shown.count()) {
               GuiPaint.chevron(
                  this.menuX + this.menuW - layout.px(11.0F), top + height - layout.px(9.0F), layout.px(6.0F), 0.0F, Math.max(1.0F, layout.unit), colour
               );
            }
         }

         SkijaRenderer.globalAlpha(1.0F);
      } else {
         this.hovered = -1;
         if (open <= 0.002F) {
            this.leaving = null;
            this.anchored = false;
         }
      }
   }

   public boolean contains(double mouseX, double mouseY) {
      return this.target != null && this.anchored
         ? GuiPaint.inside(mouseX, mouseY, this.menuX, this.rowTop - this.rowHeight * 0.2F, this.menuW, this.rowCount * this.rowHeight + this.rowHeight * 0.4F)
         : false;
   }

   public boolean click(double mouseX, double mouseY) {
      if (this.target == null) {
         return false;
      } else {
         if (this.hovered >= 0 && this.hovered < this.target.count() && this.contains(mouseX, mouseY)) {
            this.target.setValue(this.target.options()[this.hovered]);
         }

         this.close();
         return true;
      }
   }

   public boolean scrolled(double delta) {
      if (this.target == null) {
         return false;
      } else {
         if (this.target.count() > 8) {
            this.scroll = Math.max(0, Math.min(this.scroll - (int)Math.signum(delta), this.target.count() - 8));
         }

         return true;
      }
   }

   public boolean keyPressed(int key) {
      if (this.target == null) {
         return false;
      } else {
         switch (key) {
            case 256:
               this.close();
               return true;
            case 257:
            case 335:
               if (this.highlight >= 0 && this.highlight < this.target.count()) {
                  this.target.setValue(this.target.options()[this.highlight]);
               }

               this.close();
               return true;
            case 264:
               this.move(1);
               return true;
            case 265:
               this.move(-1);
               return true;
            default:
               return true;
         }
      }
   }

   private void move(int by) {
      int count = this.target.count();
      this.highlight = this.highlight < 0 ? this.target.index() : this.highlight;
      this.highlight = ((this.highlight + by) % count + count) % count;
      if (this.highlight < this.scroll) {
         this.scroll = this.highlight;
      } else if (this.highlight >= this.scroll + 8) {
         this.scroll = this.highlight - 8 + 1;
      }

      this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, count - 8)));
   }
}
