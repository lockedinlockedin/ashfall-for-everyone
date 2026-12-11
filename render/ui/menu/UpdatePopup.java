package com.notmeower.client.render.ui.menu;

import com.notmeower.client.gui.Changelog$Release;
import com.notmeower.client.gui.Guide$Entry;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.input.KeyEvent;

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
public final class UpdatePopup {
   private static final int SCRIM = -1207827708;
   private static final int PANEL = -149941739;
   private static final int PANEL_EDGE = 704643071;
   private static final int TITLE = -1250070;
   private static final int BODY = -4670530;
   private static final int MUTED = -7564906;
   private static final int FEATURES_SHOWN = 4;
   private static final int SUMMARY_LINES = 3;
   private final MenuButton close = new MenuButton("Close", () -> {});
   private final MenuButton read = new MenuButton("See what's new", () -> {});
   private final MenuButton[] buttons = new MenuButton[]{this.close, this.read};
   private Changelog$Release release;
   private Runnable onRead;
   private Runnable onClose;
   private float panelX;
   private float panelY;
   private float panelW;
   private float panelH;
   private List<String> summary = List.of();
   private String[] lines = new String[0];
   private float measuredRoom = -1.0F;
   private float measuredSize = -1.0F;

   public boolean isOpen() {
      return this.release != null;
   }

   public void open(Changelog$Release release, Runnable onRead, Runnable onClose) {
      this.release = release;
      this.onRead = onRead;
      this.onClose = onClose;
      this.measuredRoom = -1.0F;
   }

   public void render(MenuLayout layout, double mouseX, double mouseY, float delta) {
      if (this.release != null) {
         float unit = layout.unit();
         float pad = 24.0F * unit;
         float radius = 15.0F * unit;
         float w = Math.min(layout.width() - 48.0F * unit, 470.0F * unit);
         float inner = w - pad * 2.0F;
         float kickerSize = MenuLayout.textStep(9.0F * unit);
         float titleSize = MenuLayout.textStep(22.0F * unit);
         float bodySize = MenuLayout.textStep(11.5F * unit);
         float bodyLine = bodySize * 1.45F;
         float rowLine = bodySize * 2.0F;
         float buttonH = 38.0F * unit;
         this.measure(inner, bodySize, unit);
         List<Guide$Entry> features = this.release.topic().entries();
         int shown = Math.min(4, features.size());
         int rows = shown + (features.size() > shown ? 1 : 0);
         float h = pad
            + kickerSize
            + 12.0F * unit
            + titleSize
            + 9.0F * unit
            + this.summary.size() * bodyLine
            + (rows > 0 ? 14.0F * unit + rows * rowLine : 0.0F)
            + 20.0F * unit
            + buttonH
            + pad;
         h = Math.min(h, layout.height() - 32.0F * unit);
         float x = (layout.width() - w) * 0.5F;
         float y = (layout.height() - h) * 0.5F;
         this.panelX = x;
         this.panelY = y;
         this.panelW = w;
         this.panelH = h;
         SkijaRenderer.rect(0.0F, 0.0F, layout.width(), layout.height(), -1207827708);
         SkijaRenderer.globalAlpha(0.85F);
         SkijaRenderer.dropShadow(x, y + 14.0F * unit, w, h, 34.0F * unit, 0.0F, radius);
         SkijaRenderer.globalAlpha(1.0F);
         SkijaRenderer.rect(x, y, w, h, -149941739, radius);
         SkijaRenderer.hollowRect(x + unit * 0.5F, y + unit * 0.5F, w - unit, h - unit, unit, 704643071, radius - unit * 0.5F);
         float cursor = y + pad;
         float dot = 3.0F * unit;
         SkijaRenderer.circle(x + pad + dot, cursor - MenuText.centredY(0.0F, 0.0F, kickerSize), dot, -7240487);
         MenuText.drawTracked("WHAT'S NEW", x + pad + dot * 2.0F + 7.0F * unit, cursor, kickerSize, -7564906, kickerSize * 0.14F);
         cursor += kickerSize + 12.0F * unit;
         SkijaRenderer.textFace(MenuText.fit(this.release.topic().name(), inner, titleSize), x + pad, cursor, titleSize, -1250070, MenuText.face());
         cursor += titleSize + 9.0F * unit;

         for (String line : this.summary) {
            SkijaRenderer.textFace(line, x + pad, cursor, bodySize, -4670530, MenuText.face());
            cursor += bodyLine;
         }

         if (rows > 0) {
            cursor += 14.0F * unit;
            float bullet = 2.0F * unit;

            for (int i = 0; i < rows; i++) {
               float textY = MenuText.centredY(cursor, rowLine, bodySize);
               if (i < shown) {
                  String name = ((Guide$Entry)features.get(i)).command();
                  SkijaRenderer.circle(x + pad + bullet, cursor + rowLine * 0.5F, bullet, -7564906);
                  float nameX = x + pad + bullet * 2.0F + 9.0F * unit;
                  SkijaRenderer.textFace(name, nameX, textY, bodySize, -1250070, MenuText.face());
                  if (!this.lines[i].isEmpty()) {
                     SkijaRenderer.textFace(this.lines[i], nameX + MenuText.width(name, bodySize) + 9.0F * unit, textY, bodySize, -7564906, MenuText.face());
                  }
               } else {
                  int more = features.size() - shown;
                  SkijaRenderer.textFace(
                     more == 1 ? "and 1 more" : "and " + more + " more", x + pad + bullet * 2.0F + 9.0F * unit, textY, bodySize, -7564906, MenuText.face()
                  );
               }

               cursor += rowLine;
            }
         }

         float closeW = 96.0F * unit;
         float readW = 150.0F * unit;
         float buttonY = y + h - pad - buttonH;
         this.read.bounds(x + w - pad - readW, buttonY, readW, buttonH);
         this.close.bounds(x + w - pad - readW - closeW - 7.0F * unit, buttonY, closeW, buttonH);

         for (MenuButton button : this.buttons) {
            button.animate(button.contains(mouseX, mouseY), delta);
            button.render(10.0F * unit, MenuLayout.textStep(10.5F * unit), unit);
         }
      }
   }

   private void measure(float room, float size, float unit) {
      if (room != this.measuredRoom || size != this.measuredSize) {
         this.measuredRoom = room;
         this.measuredSize = size;
         this.summary = wrap(this.release.topic().blurb(), room, size);
         List<Guide$Entry> features = this.release.topic().entries();
         int shown = Math.min(4, features.size());
         this.lines = new String[shown];
         float lead = 2.0F * unit * 2.0F + 9.0F * unit;

         for (int i = 0; i < shown; i++) {
            Guide$Entry feature = (Guide$Entry)features.get(i);
            float left = room - lead - MenuText.width(feature.command(), size) - 9.0F * unit;
            this.lines[i] = left < 40.0F * unit ? "" : MenuText.fit(feature.what(), left, size);
         }
      }
   }

   private static List<String> wrap(String text, float room, float size) {
      List<String> out = new ArrayList(3);
      StringBuilder line = new StringBuilder();

      for (String word : text.split(" ")) {
         String candidate = line.isEmpty() ? word : line + " " + word;
         if (!line.isEmpty() && !(MenuText.width(candidate, size) <= room)) {
            out.add(line.toString());
            line.setLength(0);
            line.append(word);
         } else {
            line.setLength(0);
            line.append(candidate);
         }
      }

      if (!line.isEmpty()) {
         out.add(line.toString());
      }

      if (out.size() <= 3) {
         return out;
      } else {
         String rest = String.join(" ", out.subList(2, out.size()));
         List<String> kept = new ArrayList(out.subList(0, 2));
         kept.add(MenuText.fit(rest, room, size));
         return kept;
      }
   }

   public boolean mouseClicked(double mouseX, double mouseY) {
      if (this.release == null) {
         return false;
      } else if (this.read.contains(mouseX, mouseY)) {
         this.finish(this.onRead);
         return true;
      } else {
         boolean inside = mouseX >= this.panelX && mouseX <= this.panelX + this.panelW && mouseY >= this.panelY && mouseY <= this.panelY + this.panelH;
         if (this.close.contains(mouseX, mouseY) || !inside) {
            this.finish(this.onClose);
         }

         return true;
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (this.release == null) {
         return false;
      } else {
         switch (event.key()) {
            case 256:
               this.finish(this.onClose);
               break;
            case 257:
            case 335:
               this.finish(this.onRead);
         }

         return true;
      }
   }

   private void finish(Runnable choice) {
      this.release = null;
      this.onRead = null;
      this.onClose = null;
      if (choice != null) {
         choice.run();
      }
   }
}
