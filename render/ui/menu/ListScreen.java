package com.notmeower.client.render.ui.menu;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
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
public abstract class ListScreen extends SkijaScreen {
   private static final int TITLE = -1250070;
   private static final int TITLE_SHADOW = 1929379840;
   private static final int EMPTY = -7564906;
   protected final Screen parent;
   protected int selected = -1;
   protected float scroll;
   private final MenuButton back = new MenuButton("Back", this::onClose);
   private final MenuButton vanilla = new MenuButton("Vanilla UI", this::useVanilla);
   private final AshField ash = new AshField(20);
   private MenuButton[] actionButtons = new MenuButton[0];
   private List<ListScreen.Action> actions = List.of();
   private float[] actionWidths = new float[0];
   private long lastFrameNanos;
   private MenuButton pressedButton;
   private int pressedRow = -1;
   private boolean draggingScrollbar;

   protected ListScreen(String name, Screen parent) {
      super(name);
      this.parent = parent;
   }

   protected abstract String heading();

   protected abstract int rowCount();

   protected abstract void drawRow(ListLayout var1, int var2, float var3, float var4, float var5, float var6, boolean var7, boolean var8);

   protected abstract String emptyMessage();

   protected float rowHeight() {
      return 104.0F;
   }

   protected List<ListScreen.Action> actions() {
      return List.of();
   }

   protected float[] actionWidths() {
      return new float[0];
   }

   protected Screen vanillaFallback() {
      return null;
   }

   protected BooleanSetting vanillaToggle() {
      return null;
   }

   protected void onRowPressed(int index, boolean doubleClick, double mouseX, double mouseY) {
      this.selected = index;
      if (doubleClick) {
         this.onActivate(index);
      }
   }

   protected void onActivate(int index) {
   }

   protected boolean selectable() {
      return true;
   }

   public void onClose() {
      Minecraft.getInstance().setScreen(this.parent);
   }

   private void useVanilla() {
      Screen fallback = this.vanillaFallback();
      BooleanSetting toggle = this.vanillaToggle();
      if (fallback != null) {
         if (toggle != null) {
            toggle.setValue(false);
            AshFallClient.config.save();
         }

         Minecraft.getInstance().setScreen(fallback);
      }
   }

   protected ListLayout layout() {
      return ListLayout.of(this.width, this.height, this.actionWidths, this.rowHeight());
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float deltaTicks) {
      this.refreshActions();
      ListLayout layout = this.layout();
      float delta = this.frameDelta();
      MenuLayout shared = MenuLayout.of(this.width, this.height);
      MenuBackdrop.ground(shared);
      this.ash.render(shared, delta);
      MenuBackdrop.veil(shared);
      this.renderTitle(layout);
      this.renderList(layout, mouseX, mouseY);
      this.renderButtons(layout, mouseX, mouseY, delta);
      this.renderOverlay(layout, mouseX, mouseY, delta);
   }

   protected void renderOverlay(ListLayout layout, double mouseX, double mouseY, float delta) {
   }

   private void refreshActions() {
      List<ListScreen.Action> current = this.actions();
      if (this.actionButtons.length != current.size()) {
         this.actionButtons = new MenuButton[current.size()];

         for (int i = 0; i < current.size(); i++) {
            int index = i;
            this.actionButtons[i] = new MenuButton(((ListScreen.Action)current.get(i)).label(), () -> this.runAction(index));
         }
      } else {
         for (int i = 0; i < current.size(); i++) {
            this.actionButtons[i].setLabel(((ListScreen.Action)current.get(i)).label());
         }
      }

      this.actions = current;
      this.actionWidths = this.actionWidths();
   }

   private void runAction(int index) {
      if (index >= 0 && index < this.actions.size()) {
         ((ListScreen.Action)this.actions.get(index)).run().run();
      }
   }

   private void renderTitle(ListLayout layout) {
      String text = this.heading();
      float size = layout.titleSize();
      float tracking = layout.titleTracking();
      float x = (layout.width() - MenuText.trackedWidth(text, size, tracking)) * 0.5F;
      MenuText.drawTracked(text, x, layout.titleY() + layout.px(2.0F), size, 1929379840, tracking);
      MenuText.drawTracked(text, x, layout.titleY(), size, -1250070, tracking);
   }

   private void renderList(ListLayout layout, double mouseX, double mouseY) {
      int count = this.rowCount();
      if (count == 0) {
         String line = this.emptyMessage();
         if (line != null && !line.isEmpty()) {
            float size = MenuLayout.textStep(13.0F * layout.unit());
            SkijaRenderer.textFace(
               line, (layout.width() - MenuText.width(line, size)) * 0.5F, layout.listY() + layout.listHeight() * 0.5F, size, -7564906, MenuText.face()
            );
         }
      } else {
         float content = count * layout.rowStride() - layout.rowGap();
         float maxScroll = Math.max(0.0F, content - layout.listHeight());
         this.scroll = Math.max(0.0F, Math.min(this.scroll, maxScroll));
         boolean scrollable = maxScroll > 0.0F;
         float rowWidth = layout.listWidth() - (scrollable ? layout.px(10.0F) : 0.0F);
         boolean pointerInList = !this.overlayHasInput() && this.inList(layout, mouseX, mouseY);
         SkijaRenderer.pushScissor(layout.listX(), layout.listY(), layout.listWidth(), layout.listHeight());
         int first = Math.max(0, (int)(this.scroll / layout.rowStride()));
         int last = Math.min(count - 1, (int)((this.scroll + layout.listHeight()) / layout.rowStride()));

         for (int index = first; index <= last; index++) {
            float y = layout.listY() + index * layout.rowStride() - this.scroll;
            boolean hovered = pointerInList
               && mouseY >= y
               && mouseY <= y + layout.rowHeight()
               && mouseX >= layout.listX()
               && mouseX <= layout.listX() + rowWidth;
            this.drawRow(layout, index, layout.listX(), y, rowWidth, layout.rowHeight(), hovered, this.selectable() && index == this.selected);
         }

         SkijaRenderer.popScissor();
         if (scrollable) {
            this.renderScrollbar(layout, maxScroll, mouseX, mouseY);
         }
      }
   }

   protected float maxScroll(ListLayout layout) {
      int count = this.rowCount();
      return count == 0 ? 0.0F : Math.max(0.0F, count * layout.rowStride() - layout.rowGap() - layout.listHeight());
   }

   private float[] thumbRect(ListLayout layout) {
      float max = this.maxScroll(layout);
      if (max <= 0.0F) {
         return null;
      } else {
         float width = layout.px(5.0F);
         float visible = layout.listHeight();
         float thumb = Math.max(layout.px(28.0F), visible * (visible / (visible + max)));
         float y = layout.listY() + (visible - thumb) * (Math.max(0.0F, Math.min(this.scroll, max)) / max);
         return new float[]{layout.listX() + layout.listWidth() - width, y, width, thumb};
      }
   }

   private boolean overScrollbar(ListLayout layout, double mouseX, double mouseY) {
      if (this.maxScroll(layout) <= 0.0F) {
         return false;
      } else {
         float right = layout.listX() + layout.listWidth();
         return mouseX >= right - layout.px(18.0F)
            && mouseX <= right + layout.px(4.0F)
            && mouseY >= layout.listY()
            && mouseY <= layout.listY() + layout.listHeight();
      }
   }

   private void renderScrollbar(ListLayout layout, float maxScroll, double mouseX, double mouseY) {
      float[] thumb = this.thumbRect(layout);
      if (thumb != null) {
         boolean hot = this.draggingScrollbar || this.overScrollbar(layout, mouseX, mouseY);
         SkijaRenderer.rect(thumb[0], layout.listY(), thumb[2], layout.listHeight(), 234881023, thumb[2] * 0.5F);
         SkijaRenderer.rect(thumb[0], thumb[1], thumb[2], thumb[3], hot ? 1728053247 : 872415231, thumb[2] * 0.5F);
      }
   }

   private void scrollbarTo(ListLayout layout, double mouseY) {
      float[] thumb = this.thumbRect(layout);
      if (thumb != null) {
         float travel = layout.listHeight() - thumb[3];
         if (!(travel <= 0.0F)) {
            float at = (float)mouseY - layout.listY() - thumb[3] * 0.5F;
            this.scroll = Math.max(0.0F, Math.min(1.0F, at / travel)) * this.maxScroll(layout);
         }
      }
   }

   private void renderButtons(ListLayout layout, double mouseX, double mouseY, float delta) {
      this.placeButtons(layout);
      boolean live = !this.overlayHasInput();
      this.back.animate(live && this.back.contains(mouseX, mouseY), delta);
      this.back.render(layout.px(10.0F), MenuLayout.textStep(10.5F * layout.unit()), layout.unit());
      if (this.vanillaFallback() != null && this.vanillaToggle() != null) {
         this.vanilla.animate(live && this.vanilla.contains(mouseX, mouseY), delta);
         this.vanilla.render(layout.px(10.0F), MenuLayout.textStep(10.5F * layout.unit()), layout.unit());
      }

      for (int i = 0; i < this.actionButtons.length; i++) {
         boolean enabled = ((ListScreen.Action)this.actions.get(i)).enabled().getAsBoolean();
         this.actionButtons[i].animate(live && enabled && this.actionButtons[i].contains(mouseX, mouseY), delta);
         this.actionButtons[i].render(layout.actionRadius(), layout.actionLabelSize(), layout.unit());
         if (!enabled) {
            SkijaRenderer.rect(layout.actionX(i), layout.actionY(), layout.actionWidth(i), layout.actionHeight(), -1206906347, layout.actionRadius());
         }
      }
   }

   private void placeButtons(ListLayout layout) {
      this.back.bounds(layout.backX(), layout.cornerY(), layout.backWidth(), layout.cornerHeight());
      this.vanilla.bounds(layout.vanillaX(), layout.cornerY(), layout.vanillaWidth(), layout.cornerHeight());

      for (int i = 0; i < this.actionButtons.length; i++) {
         this.actionButtons[i].bounds(layout.actionX(i), layout.actionY(), layout.actionWidth(i), layout.actionHeight());
      }
   }

   private float frameDelta() {
      long now = System.nanoTime();
      if (this.lastFrameNanos == 0L) {
         this.lastFrameNanos = now;
      }

      float delta = Math.min((float)(now - this.lastFrameNanos) / 1.0E9F, 0.05F);
      this.lastFrameNanos = now;
      return delta;
   }

   protected boolean overlayHasInput() {
      return false;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (this.overlayHasInput()) {
         return this.overlayClicked(event, doubleClick);
      } else {
         ListLayout layout = this.layout();
         this.refreshActions();
         this.placeButtons(layout);
         if (event.button() == 0) {
            if (this.back.contains(event.x(), event.y())) {
               this.pressedButton = this.back;
               this.back.setHeld(true);
               this.pressedRow = -1;
               return true;
            }

            if (this.vanillaFallback() != null && this.vanillaToggle() != null && this.vanilla.contains(event.x(), event.y())) {
               this.pressedButton = this.vanilla;
               this.vanilla.setHeld(true);
               this.pressedRow = -1;
               return true;
            }

            for (int i = 0; i < this.actionButtons.length; i++) {
               if (((ListScreen.Action)this.actions.get(i)).enabled().getAsBoolean() && this.actionButtons[i].contains(event.x(), event.y())) {
                  this.pressedButton = this.actionButtons[i];
                  this.pressedButton.setHeld(true);
                  this.pressedRow = -1;
                  return true;
               }
            }
         }

         if (event.button() == 0 && this.overScrollbar(layout, event.x(), event.y())) {
            this.draggingScrollbar = true;
            this.scrollbarTo(layout, event.y());
            return true;
         } else {
            int row = this.rowAt(layout, event.x(), event.y());
            if (row >= 0) {
               this.pressedRow = row;
               this.onRowPressed(row, doubleClick, event.x(), event.y());
               return true;
            } else {
               return super.mouseClicked(event, doubleClick);
            }
         }
      }
   }

   protected boolean overlayClicked(MouseButtonEvent event, boolean doubleClick) {
      return true;
   }

   public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
      if (this.draggingScrollbar) {
         this.scrollbarTo(this.layout(), event.y());
         return true;
      } else {
         return super.mouseDragged(event, dragX, dragY);
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.draggingScrollbar) {
         this.draggingScrollbar = false;
         return true;
      } else if (this.pressedButton != null) {
         MenuButton button = this.pressedButton;
         this.pressedButton = null;
         button.setHeld(false);
         if (button.contains(event.x(), event.y())) {
            button.activate();
         }

         return true;
      } else {
         this.pressedRow = -1;
         return super.mouseReleased(event);
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
      if (this.overlayHasInput()) {
         return true;
      } else {
         ListLayout layout = this.layout();
         if (this.maxScroll(layout) <= 0.0F) {
            return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
         } else {
            this.scroll = this.scroll - (float)deltaY * layout.rowStride() * 0.6F;
            this.scroll = Math.max(0.0F, Math.min(this.scroll, this.maxScroll(layout)));
            return true;
         }
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (this.overlayHasInput()) {
         return super.keyPressed(event);
      } else {
         switch (event.key()) {
            case 257:
            case 335:
               if (this.selected >= 0) {
                  this.onActivate(this.selected);
               }

               return true;
            case 264:
            case 265:
               if (this.rowCount() == 0) {
                  return true;
               } else {
                  ListLayout layoutx = this.layout();
                  if (!this.selectable()) {
                     this.scrollBy(layoutx, event.key() == 265 ? -1.0F : 1.0F, layoutx.rowStride());
                     return true;
                  }

                  int step = event.key() == 265 ? -1 : 1;
                  this.selected = Math.max(0, Math.min(this.rowCount() - 1, this.selected < 0 ? 0 : this.selected + step));
                  this.scrollIntoView(layoutx);
                  return true;
               }
            case 266:
            case 267:
               ListLayout layout = this.layout();
               this.scrollBy(layout, event.key() == 266 ? -1.0F : 1.0F, layout.listHeight() * 0.9F);
               return true;
            case 268:
               this.scroll = 0.0F;
               return true;
            case 269:
               this.scroll = this.maxScroll(this.layout());
               return true;
            default:
               return super.keyPressed(event);
         }
      }
   }

   private void scrollBy(ListLayout layout, float direction, float amount) {
      this.scroll = Math.max(0.0F, Math.min(this.scroll + direction * amount, this.maxScroll(layout)));
   }

   protected void scrollIntoView(ListLayout layout) {
      if (this.selected >= 0 && this.selected < this.rowCount()) {
         float top = this.selected * layout.rowStride();
         float bottom = top + layout.rowHeight();
         if (top < this.scroll) {
            this.scroll = top;
         }

         if (bottom > this.scroll + layout.listHeight()) {
            this.scroll = bottom - layout.listHeight();
         }
      }
   }

   protected boolean inList(ListLayout layout, double mouseX, double mouseY) {
      return mouseX >= layout.listX()
         && mouseX <= layout.listX() + layout.listWidth()
         && mouseY >= layout.listY()
         && mouseY <= layout.listY() + layout.listHeight();
   }

   protected int rowAt(ListLayout layout, double mouseX, double mouseY) {
      if (!this.inList(layout, mouseX, mouseY)) {
         return -1;
      } else {
         float local = (float)mouseY - layout.listY() + this.scroll;
         int index = (int)(local / layout.rowStride());
         if (index >= 0 && index < this.rowCount()) {
            return local - index * layout.rowStride() <= layout.rowHeight() ? index : -1;
         } else {
            return -1;
         }
      }
   }

   protected float[] rowBox(ListLayout layout, int index) {
      if (index >= 0 && index < this.rowCount()) {
         float y = layout.listY() + index * layout.rowStride() - this.scroll;
         boolean scrollable = this.rowCount() * layout.rowStride() - layout.rowGap() > layout.listHeight();
         float rowWidth = layout.listWidth() - (scrollable ? layout.px(10.0F) : 0.0F);
         return new float[]{layout.listX(), y, rowWidth, layout.rowHeight()};
      } else {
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
   public record Action(String label, Runnable run, BooleanSupplier enabled) {
      public Action(String label, Runnable run) {
         this(label, run, () -> true);
      }
   }
}
