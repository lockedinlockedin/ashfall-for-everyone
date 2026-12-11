package com.notmeower.client.gui;

import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.gui.ashfall.GuiLayout;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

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
public final class LegitPointOverlay {
   private static final float PANEL_W = 340.0F;
   private static final float PAD = 18.0F;
   private static final float ROW_H = 30.0F;
   private static final float ROW_GAP = 10.0F;
   private static final float BUTTON_H = 32.0F;
   private static final float BLUR_SIGMA = 5.0F;
   private static final int MAX_COUNT = 20;
   private static final String[] LABELS = new String[]{"Click secrets", "Bats killed", "Item pickups", "Ring size"};
   private static final double SIZE_STEP = 0.05;
   private static final double SIZE_MIN = 0.1;
   private static final double SIZE_MAX = 1.5;
   private static boolean open;
   private static String title = "";
   private static String hint = "";
   private static String goLabel = "Start";
   private static boolean showSize;
   private static double size = 0.5;
   private static LegitPointOverlay.Choice choice;
   private static final int[] counts = new int[3];
   private static final boolean[] swallowed = new boolean[8];
   private static AshTheme theme = AshTheme.ASH;
   private static final float[][] minus = new float[4][4];
   private static final float[][] plus = new float[4][4];
   private static final float[] goButton = new float[4];
   private static final float[] stopButton = new float[4];

   private LegitPointOverlay() {
   }

   public static boolean isOpen() {
      return open;
   }

   public static void open(boolean carryingOn, int number, LegitPointOverlay.Choice onChoice) {
      openWith(carryingOn ? "Point " + number : "Start recording", "What to wait for here before going on", "Start", false, onChoice);
   }

   public static void openWith(String heading, String line, String go, boolean withSize, LegitPointOverlay.Choice onChoice) {
      showSize = withSize;
      size = 0.5;
      Arrays.fill(minus[3], 0.0F);
      Arrays.fill(plus[3], 0.0F);
      title = heading;
      hint = line;
      goLabel = go;
      choice = onChoice;
      Arrays.fill(counts, 0);
      if (!open) {
         open = true;
         Minecraft.getInstance().mouseHandler.releaseMouse();
      }

      SkijaRenderer.wake();
   }

   public static void close(boolean grabMouse) {
      if (open) {
         open = false;
         choice = null;
         Arrays.fill(swallowed, false);
         if (grabMouse) {
            Minecraft.getInstance().mouseHandler.grabMouse();
         }
      }
   }

   public static void screenClosed() {
      if (open) {
         Minecraft.getInstance().mouseHandler.releaseMouse();
      }
   }

   public static boolean onButton(int button, int action) {
      Minecraft minecraft = Minecraft.getInstance();
      if (!open || minecraft.screen != null || button < 0 || button >= swallowed.length) {
         return false;
      } else if (action == 1) {
         swallowed[button] = true;
         if (button == 0 && minecraft.getWindow() != null) {
            MouseHandler mouse = minecraft.mouseHandler;
            click(mouse.getScaledXPos(minecraft.getWindow()), mouse.getScaledYPos(minecraft.getWindow()));
            SkijaRenderer.wake();
         }

         return true;
      } else if (action == 0 && swallowed[button]) {
         swallowed[button] = false;
         return true;
      } else {
         return false;
      }
   }

   public static boolean onKey(int key, int action) {
      if (open && action == 1 && (key == 256 || key == 257 || key == 335)) {
         LegitPointOverlay.Choice was = choice;
         int clicks = counts[0];
         int bats = counts[1];
         int pickups = counts[2];
         double chosen = size;
         close(true);
         if (was != null) {
            if (key == 256) {
               was.stop();
            } else {
               was.go(clicks, bats, pickups, chosen);
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static void click(double mouseX, double mouseY) {
      if (showSize && hit(mouseX, mouseY, minus[3])) {
         size = Math.max(0.1, Math.round((size - 0.05) * 100.0) / 100.0);
      } else if (showSize && hit(mouseX, mouseY, plus[3])) {
         size = Math.min(1.5, Math.round((size + 0.05) * 100.0) / 100.0);
      } else {
         for (int row = 0; row < 3; row++) {
            if (hit(mouseX, mouseY, minus[row])) {
               counts[row] = Math.max(0, counts[row] - 1);
               return;
            }

            if (hit(mouseX, mouseY, plus[row])) {
               counts[row] = Math.min(20, counts[row] + 1);
               return;
            }
         }

         LegitPointOverlay.Choice was = choice;
         if (hit(mouseX, mouseY, goButton)) {
            int clicks = counts[0];
            int bats = counts[1];
            int pickups = counts[2];
            double chosen = size;
            close(true);
            if (was != null) {
               was.go(clicks, bats, pickups, chosen);
            }
         } else if (hit(mouseX, mouseY, stopButton)) {
            close(true);
            if (was != null) {
               was.stop();
            }
         }
      }
   }

   public static void render(float width, float height) {
      Minecraft minecraft = Minecraft.getInstance();
      if (open && minecraft.level != null && minecraft.getWindow() != null) {
         SkijaRenderer.keepLive("legit point");
         if (ClickGuiModule.I != null) {
            theme = AshTheme.byLabel(ClickGuiModule.I.theme.get());
         }

         GuiLayout layout = GuiLayout.of(width, height, ClickGuiModule.I == null ? 100.0 : ClickGuiModule.I.scale.get());
         MouseHandler mouse = minecraft.mouseHandler;
         double mouseX = mouse.getScaledXPos(minecraft.getWindow());
         double mouseY = mouse.getScaledYPos(minecraft.getWindow());
         float pad = layout.px(18.0F);
         float rowH = layout.px(30.0F);
         float rowGap = layout.px(10.0F);
         float buttonH = layout.px(32.0F);
         float titleSize = layout.drawerTitleSize;
         float labelSize = layout.labelSize;
         float fieldSize = layout.fieldSize;
         float panelW = layout.px(340.0F);
         int rows = showSize ? 4 : 3;
         float panelH = pad + titleSize * 1.4F + labelSize * 1.6F + rowGap + (rowH + rowGap) * rows + buttonH + pad;
         float panelX = Math.round((width - panelW) * 0.5F);
         float panelY = Math.round((height - panelH) * 0.5F);
         float radius = layout.panelRadius;
         SkijaRenderer.blurBehind(panelX, panelY, panelW, panelH, radius, 5.0F);
         SkijaRenderer.borderShadow(panelX, panelY, panelW, panelH, layout.px(10.0F), 1.0F, radius);
         GuiPaint.round(panelX, panelY, panelW, panelH, radius, theme.glass());
         GuiPaint.border(panelX, panelY, panelW, panelH, radius, Math.max(1.0F, layout.unit), theme.panelBorder());
         float y = panelY + pad;
         GuiPaint.text(title, panelX + (panelW - GuiPaint.width(title, titleSize)) * 0.5F, y, titleSize, theme.textBright());
         y += titleSize * 1.4F;
         String line = GuiPaint.fit(hint, panelW - pad * 2.0F, labelSize);
         GuiPaint.text(line, panelX + (panelW - GuiPaint.width(line, labelSize)) * 0.5F, y, labelSize, theme.textMuted());
         y += labelSize * 1.6F;
         GuiPaint.hairline(panelX + pad, y, panelW - pad * 2.0F, theme.hairline());
         y += rowGap;
         float inner = panelX + pad;
         float innerW = panelW - pad * 2.0F;
         float step = rowH;
         float valueW = layout.px(40.0F);

         for (int row = 0; row < rows; row++) {
            GuiPaint.text(LABELS[row], inner, GuiPaint.centredY(y, rowH, fieldSize), fieldSize, theme.textLabel());
            float plusX = inner + innerW - step;
            float valueX = plusX - valueW;
            float minusX = valueX - step;
            boolean sizeRow = row == 3;
            stepper(layout, minus[row], minusX, y, step, rowH, "-", mouseX, mouseY, sizeRow ? size > 0.100000001 : counts[row] > 0);
            String value = sizeRow ? String.format(Locale.ROOT, "%.1f", size * 2.0) : Integer.toString(counts[row]);
            GuiPaint.text(value, valueX + (valueW - GuiPaint.width(value, fieldSize)) * 0.5F, GuiPaint.centredY(y, rowH, fieldSize), fieldSize, theme.text());
            stepper(layout, plus[row], plusX, y, step, rowH, "+", mouseX, mouseY, sizeRow ? size < 1.499999999 : counts[row] < 20);
            y += rowH + rowGap;
         }

         float gap = layout.px(10.0F);
         float buttonW = (innerW - gap) * 0.5F;
         button(layout, goButton, inner, y, buttonW, buttonH, goLabel, true, mouseX, mouseY);
         button(layout, stopButton, inner + buttonW + gap, y, buttonW, buttonH, "Cancel", false, mouseX, mouseY);
      }
   }

   private static void stepper(GuiLayout layout, float[] box, float x, float y, float w, float h, String sign, double mouseX, double mouseY, boolean enabled) {
      set(box, x, y, w, h);
      boolean over = enabled && GuiPaint.inside(mouseX, mouseY, x, y, w, h);
      GuiPaint.round(x, y, w, h, layout.fieldRadius, over ? theme.glassFieldHover() : theme.glassField());
      GuiPaint.border(x, y, w, h, layout.fieldRadius, Math.max(1.0F, layout.unit), theme.fieldBorder());
      float size = layout.fieldSize * 1.2F;
      GuiPaint.text(sign, x + (w - GuiPaint.width(sign, size)) * 0.5F, GuiPaint.centredY(y, h, size), size, enabled ? theme.text() : theme.textFaint());
   }

   private static void button(GuiLayout layout, float[] box, float x, float y, float w, float h, String label, boolean primary, double mouseX, double mouseY) {
      set(box, x, y, w, h);
      boolean over = GuiPaint.inside(mouseX, mouseY, x, y, w, h);
      int fill = primary ? theme.accent(over ? 1.0F : 0.85F) : (over ? theme.glassFieldHover() : theme.glassField());
      GuiPaint.round(x, y, w, h, layout.fieldRadius, fill);
      if (!primary) {
         GuiPaint.border(x, y, w, h, layout.fieldRadius, Math.max(1.0F, layout.unit), theme.fieldBorder());
      }

      float size = layout.fieldSize;
      GuiPaint.text(label, x + (w - GuiPaint.width(label, size)) * 0.5F, GuiPaint.centredY(y, h, size), size, primary ? theme.onAccent() : theme.textLabel());
   }

   private static void set(float[] box, float x, float y, float w, float h) {
      box[0] = x;
      box[1] = y;
      box[2] = w;
      box[3] = h;
   }

   private static boolean hit(double mouseX, double mouseY, float[] box) {
      return box[2] > 0.0F && box[3] > 0.0F && GuiPaint.inside(mouseX, mouseY, box[0], box[1], box[2], box[3]);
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
   public interface Choice {
      void go(int var1, int var2, int var3);

      default void go(int clicks, int bats, int pickups, double size) {
         this.go(clicks, bats, pickups);
      }

      void stop();
   }
}
