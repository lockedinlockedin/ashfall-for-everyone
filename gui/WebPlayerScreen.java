package com.notmeower.client.gui;

import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.notmeower.client.impl.modules.utility.WebPlayerModule;
import com.notmeower.client.impl.utils.WebPlayer;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.net.URI;
import net.minecraft.client.Minecraft;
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
public final class WebPlayerScreen extends SkijaScreen {
   private static final float BAR_Y = 4.0F;
   private static final float BAR_H = 20.0F;
   private static final float BUTTON = 16.0F;
   private static final float GAP = 2.0F;
   private static final float MIN_BAR_W = 320.0F;
   private static final float TEXT = 8.0F;
   private static final float FRAME = 2.0F;
   private static final float STRIP = 12.0F;
   private static final float EDGE = 5.0F;
   private static final int BAR = -267120103;
   private static final int FIELD = -14803930;
   private static final int HOVER = 654311423;
   private static final int FOCUS_EDGE = -1673667452;
   private static final int L = 1;
   private static final int R = 2;
   private static final int T = 4;
   private static final int B = 8;
   private static final int MOVE = 16;
   private int drag;
   private float startMouseX;
   private float startMouseY;
   private float startX;
   private float startY;
   private float startW;
   private float startH;
   private long lastStripClick;
   private boolean editing;
   private String buffer = "";
   private boolean selectedAll;
   private String shownUrl = "";
   private String shownHost = "";
   private String fitText = "";
   private float fitRoom = -1.0F;
   private boolean fitTail;
   private float fitSize;
   private String fitResult = "";
   private String fitText2 = "";
   private float fitRoom2 = -1.0F;
   private String fitResult2 = "";

   public WebPlayerScreen() {
      super("Web Player");
   }

   private static WebPlayerModule module() {
      return WebPlayerModule.I;
   }

   private static WebPlayer page() {
      return module() == null ? null : module().page();
   }

   private float barW() {
      return Math.max(Math.min(320.0F, this.width - 8.0F), Math.min(this.width * 0.5F, this.width - 8.0F));
   }

   private float barX() {
      return (this.width - this.barW()) / 2.0F;
   }

   private float buttonX(int i) {
      return this.barX() + 2.0F + i * 18.0F;
   }

   private float doneX() {
      return this.barX() + this.barW() - 2.0F - 16.0F;
   }

   private float buttonY() {
      return 6.0F;
   }

   private float fieldX() {
      return this.buttonX(4) + 2.0F;
   }

   private float fieldW() {
      return this.doneX() - 4.0F - this.fieldX();
   }

   private static float topLimit() {
      return 42.0F;
   }

   private float px() {
      return module().x();
   }

   private float py() {
      return module().y();
   }

   private float pw() {
      return module().panelWidth();
   }

   private float ph() {
      return module().panelHeight();
   }

   private float stripY() {
      return this.py() - 2.0F - 12.0F;
   }

   private float maxButtonX() {
      return this.px() + this.pw() - 11.0F;
   }

   private static boolean in(double mx, double my, float x, float y, float w, float h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   private int grabAt(double mx, double my) {
      float x = this.px() - 2.0F;
      float y = this.stripY();
      float w = this.pw() + 4.0F;
      float h = this.ph() + 4.0F + 12.0F;
      if (!in(mx, my, x - 5.0F, y - 5.0F, w + 10.0F, h + 10.0F)) {
         return 0;
      } else {
         int edges = 0;
         if (mx < x + 2.0F) {
            edges |= 1;
         }

         if (mx >= x + w - 2.0F) {
            edges |= 2;
         }

         if (my < y + 2.0F) {
            edges |= 4;
         }

         if (my >= y + h - 2.0F) {
            edges |= 8;
         }

         if (edges != 0) {
            return edges;
         } else {
            return my < this.py() - 2.0F ? 16 : 0;
         }
      }
   }

   private void keepOnScreen() {
      float x = this.px();
      float y = this.py();
      float nx = clamp(x, 7.0F, this.width - this.pw() - 2.0F - 5.0F);
      float ny = clamp(y, topLimit(), this.height - this.ph() - 2.0F - 5.0F);
      if (nx != x || ny != y) {
         module().moveTo(nx, ny);
         module().placeNow();
      }
   }

   private static float clamp(float value, float low, float high) {
      return Math.max(low, Math.min(value, Math.max(low, high)));
   }

   protected void init() {
      super.init();
      if (module() != null) {
         this.keepOnScreen();
      }
   }

   public void tick() {
      WebPlayer page = page();
      if (page != null && page.live()) {
         if (!this.editing) {
            String url = page.url();
            if (!url.equals(this.shownUrl)) {
               this.shownUrl = url;
               this.shownHost = host(url);
            }
         }
      } else {
         this.onClose();
      }
   }

   private static String host(String url) {
      try {
         String host = URI.create(url).getHost();
         return host == null ? "" : (host.startsWith("www.") ? host.substring(4) : host);
      } catch (IllegalArgumentException var2) {
         return "";
      }
   }

   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      super.extractRenderState(graphics, mouseX, mouseY, delta);
      if (module() != null) {
         CursorType cursor = this.cursorFor(this.drag != 0 ? this.drag : this.grabAt(mouseX, mouseY), mouseX, mouseY);
         if (cursor != null) {
            graphics.requestCursor(cursor);
         }
      }
   }

   private CursorType cursorFor(int grab, double mx, double my) {
      if (grab != 16) {
         boolean horizontal = (grab & 3) != 0;
         boolean vertical = (grab & 12) != 0;
         if (horizontal && vertical) {
            return CursorTypes.RESIZE_ALL;
         } else if (horizontal) {
            return CursorTypes.RESIZE_EW;
         } else if (vertical) {
            return CursorTypes.RESIZE_NS;
         } else {
            float y = this.buttonY();
            if (in(mx, my, this.fieldX(), y, this.fieldW(), 16.0F)) {
               return CursorTypes.IBEAM;
            } else {
               for (int i = 0; i < 4; i++) {
                  if (in(mx, my, this.buttonX(i), y, 16.0F, 16.0F)) {
                     return CursorTypes.POINTING_HAND;
                  }
               }

               return in(mx, my, this.doneX(), y, 16.0F, 16.0F) ? CursorTypes.POINTING_HAND : null;
            }
         }
      } else {
         return in(mx, my, this.maxButtonX(), this.stripY(), 10.0F, 12.0F) && this.drag == 0 ? CursorTypes.POINTING_HAND : CursorTypes.RESIZE_ALL;
      }
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float delta) {
      if (module() != null) {
         this.drawWindow(mouseX, mouseY);
         this.drawAddressBar(mouseX, mouseY);
         String hint = "Click the game or press Esc to play   ·   drag the edges to resize   ·   double-click the bar to maximise";
         float hintW = SkijaRenderer.textWidth(hint, 7.0F);
         SkijaRenderer.rect((this.width - hintW) / 2.0F - 5.0F, this.height - 13.0F, hintW + 10.0F, 12.0F, -267120103, 3.0F);
         SkijaRenderer.text(hint, (this.width - hintW) / 2.0F, this.height - 10.5F, 7.0F, -9078388);
      }
   }

   private void drawWindow(double mouseX, double mouseY) {
      float x = this.px();
      float y = this.py();
      float w = this.pw();
      float h = this.ph();
      boolean focused = module().pageFocused();
      int hot = this.drag != 0 ? this.drag : this.grabAt(mouseX, mouseY);
      float sy = this.stripY();
      SkijaRenderer.rect(x - 2.0F, sy, w + 4.0F, 14.0F, hot == 16 ? -199419354 : -267120103, 3.0F);
      float hostRoom = w - 16.0F;
      if (!this.shownHost.isEmpty() && hostRoom > 20.0F) {
         SkijaRenderer.text(this.fitted(this.shownHost, hostRoom, false, 7.0F), x + 3.0F, sy + 2.5F - 0.5F, 7.0F, -9078388);
      }

      float mx = this.maxButtonX();
      float my = sy + 2.0F;
      if (in(mouseX, mouseY, mx, sy, 10.0F, 12.0F)) {
         SkijaRenderer.rect(mx - 1.0F, sy + 1.0F, 10.0F, 10.0F, 654311423, 2.0F);
      }

      SkijaRenderer.hollowRect(mx + 1.0F, my + 1.0F, 6.0F, 6.0F, 1.0F, -1447443, 1.0F);
      int edge = focused ? -1673667452 : (hot != 0 && hot != 16 ? -7240487 : -14473934);
      SkijaRenderer.hollowRect(x - 2.0F, y - 2.0F, w + 4.0F, h + 4.0F, 2.0F, edge, 1.0F);
      if (focused) {
         SkijaRenderer.hollowRect(x - 2.0F - 2.0F, y - 2.0F - 2.0F, w + 4.0F + 4.0F, h + 4.0F + 4.0F, 2.0F, 1077795972, 3.0F);
      }

      float gx = x + w + 2.0F;
      float gy = y + h + 2.0F;
      int grip = (hot & 10) == 10 ? -5002776 : -9078388;
      SkijaRenderer.line(gx - 1.0F, gy + 3.0F, gx + 3.0F, gy - 1.0F, 1.2F, grip);
      SkijaRenderer.line(gx + 1.5F, gy + 3.5F, gx + 3.5F, gy + 1.5F, 1.2F, grip);
   }

   private void drawAddressBar(double mouseX, double mouseY) {
      float bx = this.barX();
      float bw = this.barW();
      SkijaRenderer.rect(bx, 4.0F, bw, 20.0F, -267120103, 5.0F);

      for (int i = 0; i < 4; i++) {
         this.button(mouseX, mouseY, this.buttonX(i), i);
      }

      this.button(mouseX, mouseY, this.doneX(), 4);
      float fx = this.fieldX();
      float fy = this.buttonY();
      float fw = this.fieldW();
      SkijaRenderer.rect(fx, fy, fw, 16.0F, -14803930, 4.0F);
      if (this.editing) {
         SkijaRenderer.hollowRect(fx, fy, fw, 16.0F, 1.0F, -7240487, 4.0F);
      }

      String text = this.editing ? this.buffer : this.shownUrl;
      float textY = fy + 4.0F - 0.5F;
      float room = fw - 10.0F;
      if (this.editing) {
         String shown = this.fitted(text, room - 3.0F, true, 8.0F);
         if (this.selectedAll && !shown.isEmpty()) {
            SkijaRenderer.rect(fx + 4.0F, fy + 3.0F, Math.min(room, SkijaRenderer.textWidth(shown, 8.0F)) + 2.0F, 10.0F, -11775081, 2.0F);
         }

         SkijaRenderer.text(shown, fx + 5.0F, textY, 8.0F, -1447443);
         if (!this.selectedAll && System.currentTimeMillis() / 500L % 2L == 0L) {
            float caret = fx + 5.0F + SkijaRenderer.textWidth(shown, 8.0F) + 0.5F;
            SkijaRenderer.rect(caret, fy + 4.0F, 1.0F, 8.0F, -1447443);
         }
      } else if (text.isEmpty()) {
         SkijaRenderer.text("Search or type an address", fx + 5.0F, textY, 8.0F, -11907751);
      } else {
         String shownx = this.fitted(text, room, false, 8.0F);
         SkijaRenderer.text(shownx, fx + (fw - SkijaRenderer.textWidth(shownx, 8.0F)) / 2.0F, textY, 8.0F, -9078388);
      }
   }

   private String fitted(String text, float room, boolean tail, float size) {
      if (size != 8.0F) {
         if (!text.equals(this.fitText2) || room != this.fitRoom2) {
            this.fitText2 = text;
            this.fitRoom2 = room;
            this.fitResult2 = head(text, room, size);
         }

         return this.fitResult2;
      } else {
         if (!text.equals(this.fitText) || room != this.fitRoom || tail != this.fitTail || size != this.fitSize) {
            this.fitText = text;
            this.fitRoom = room;
            this.fitTail = tail;
            this.fitSize = size;
            this.fitResult = tail ? tail(text, room, size) : head(text, room, size);
         }

         return this.fitResult;
      }
   }

   private static String head(String text, float width, float size) {
      if (SkijaRenderer.textWidth(text, size) <= width) {
         return text;
      } else {
         int low = 0;
         int high = text.length() - 1;

         while (low < high) {
            int mid = low + high + 1 >>> 1;
            if (SkijaRenderer.textWidth(text.substring(0, mid) + "…", size) <= width) {
               low = mid;
            } else {
               high = mid - 1;
            }
         }

         return text.substring(0, low) + "…";
      }
   }

   private static String tail(String text, float width, float size) {
      if (SkijaRenderer.textWidth(text, size) <= width) {
         return text;
      } else {
         int low = 1;
         int high = text.length();

         while (low < high) {
            int mid = low + high >>> 1;
            if (SkijaRenderer.textWidth("…" + text.substring(mid), size) <= width) {
               high = mid;
            } else {
               low = mid + 1;
            }
         }

         return "…" + text.substring(low);
      }
   }

   private void button(double mouseX, double mouseY, float x, int kind) {
      float y = this.buttonY();
      if (in(mouseX, mouseY, x, y, 16.0F, 16.0F)) {
         SkijaRenderer.rect(x, y, 16.0F, 16.0F, 654311423, 3.0F);
      }

      float cx = x + 8.0F;
      float cy = y + 8.0F;
      int c = -1447443;
      float t = 1.4F;
      switch (kind) {
         case 0:
            SkijaRenderer.line(cx + 2.0F, cy - 4.0F, cx - 2.0F, cy, t, c);
            SkijaRenderer.line(cx - 2.0F, cy, cx + 2.0F, cy + 4.0F, t, c);
            break;
         case 1:
            SkijaRenderer.line(cx - 2.0F, cy - 4.0F, cx + 2.0F, cy, t, c);
            SkijaRenderer.line(cx + 2.0F, cy, cx - 2.0F, cy + 4.0F, t, c);
            break;
         case 2:
            float r = 4.2F;
            int steps = 10;
            double start = Math.toRadians(-60.0);
            double sweep = Math.toRadians(280.0);

            for (int i = 0; i < steps; i++) {
               double a0 = start + sweep * i / steps;
               double a1 = start + sweep * (i + 1) / steps;
               SkijaRenderer.line(
                  cx + (float)(Math.cos(a0) * r), cy + (float)(Math.sin(a0) * r), cx + (float)(Math.cos(a1) * r), cy + (float)(Math.sin(a1) * r), t, c
               );
            }

            float ex = cx + (float)(Math.cos(start) * r);
            float ey = cy + (float)(Math.sin(start) * r);
            SkijaRenderer.line(ex, ey, ex - 3.0F, ey - 0.5F, t, c);
            SkijaRenderer.line(ex, ey, ex + 0.5F, ey + 3.0F, t, c);
            break;
         case 3:
            SkijaRenderer.line(cx - 5.0F, cy, cx, cy - 5.0F, t, c);
            SkijaRenderer.line(cx, cy - 5.0F, cx + 5.0F, cy, t, c);
            SkijaRenderer.line(cx - 3.5F, cy - 1.0F, cx - 3.5F, cy + 4.5F, t, c);
            SkijaRenderer.line(cx + 3.5F, cy - 1.0F, cx + 3.5F, cy + 4.5F, t, c);
            SkijaRenderer.line(cx - 3.5F, cy + 4.5F, cx + 3.5F, cy + 4.5F, t, c);
            break;
         default:
            SkijaRenderer.line(cx - 3.5F, cy - 3.5F, cx + 3.5F, cy + 3.5F, t, c);
            SkijaRenderer.line(cx + 3.5F, cy - 3.5F, cx - 3.5F, cy + 3.5F, t, c);
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      if (module() == null) {
         return super.mouseClicked(event, doubled);
      } else {
         double mx = event.x();
         double my = event.y();
         if (event.button() != 0) {
            if (!in(mx, my, this.barX(), 4.0F, this.barW(), 20.0F) && this.grabAt(mx, my) == 0) {
               this.onClose();
               return true;
            } else {
               return super.mouseClicked(event, doubled);
            }
         } else {
            WebPlayer page = page();
            float y = this.buttonY();

            for (int i = 0; i < 4; i++) {
               if (in(mx, my, this.buttonX(i), y, 16.0F, 16.0F)) {
                  this.editing = false;
                  if (page != null) {
                     switch (i) {
                        case 0:
                           page.back();
                           break;
                        case 1:
                           page.forward();
                           break;
                        case 2:
                           page.reload();
                           break;
                        default:
                           module().goHome();
                     }
                  }

                  return true;
               }
            }

            if (in(mx, my, this.doneX(), y, 16.0F, 16.0F)) {
               this.onClose();
               return true;
            } else if (in(mx, my, this.fieldX(), y, this.fieldW(), 16.0F)) {
               if (!this.editing) {
                  this.editing = true;
                  this.buffer = this.shownUrl;
                  this.selectedAll = true;
               } else {
                  this.selectedAll = false;
               }

               return true;
            } else if (in(mx, my, this.barX(), 4.0F, this.barW(), 20.0F)) {
               return true;
            } else {
               this.editing = false;
               int grab = this.grabAt(mx, my);
               if (grab == 16 && in(mx, my, this.maxButtonX(), this.stripY(), 10.0F, 12.0F)) {
                  this.maximise();
                  return true;
               } else {
                  if (grab == 16) {
                     long now = System.currentTimeMillis();
                     if (now - this.lastStripClick < 350L) {
                        this.lastStripClick = 0L;
                        this.maximise();
                        return true;
                     }

                     this.lastStripClick = now;
                  }

                  if (grab != 0) {
                     this.drag = grab;
                     this.startMouseX = (float)mx;
                     this.startMouseY = (float)my;
                     this.startX = this.px();
                     this.startY = this.py();
                     this.startW = this.pw();
                     this.startH = this.ph();
                     return true;
                  } else {
                     this.onClose();
                     return true;
                  }
               }
            }
         }
      }
   }

   private void maximise() {
      float top = topLimit();
      float margin = 7.0F;
      module().toggleMaximise(margin, top, this.width - margin * 2.0F, this.height - top - margin - 12.0F);
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (this.drag == 0) {
         return super.mouseDragged(event, dx, dy);
      } else {
         float ddx = (float)event.x() - this.startMouseX;
         float ddy = (float)event.y() - this.startMouseY;
         float minX = 7.0F;
         float maxRight = this.width - 2.0F - 5.0F;
         float minY = topLimit();
         float maxBottom = this.height - 2.0F - 5.0F;
         float min = 60.0F;
         if (this.drag == 16) {
            module().moveTo(clamp(this.startX + ddx, minX, maxRight - this.startW), clamp(this.startY + ddy, minY, maxBottom - this.startH));
         } else {
            float x0 = this.startX;
            float y0 = this.startY;
            float x1 = this.startX + this.startW;
            float y1 = this.startY + this.startH;
            if ((this.drag & 1) != 0) {
               x0 = clamp(this.startX + ddx, minX, x1 - min);
            }

            if ((this.drag & 2) != 0) {
               x1 = clamp(x1 + ddx, x0 + min, maxRight);
            }

            if ((this.drag & 4) != 0) {
               y0 = clamp(this.startY + ddy, minY, y1 - min);
            }

            if ((this.drag & 8) != 0) {
               y1 = clamp(y1 + ddy, y0 + min, maxBottom);
            }

            module().setRect(x0, y0, x1 - x0, y1 - y0);
         }

         module().placeNow();
         return true;
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.drag == 0) {
         return super.mouseReleased(event);
      } else {
         this.drag = 0;
         module().saveLayout();
         return true;
      }
   }

   public boolean charTyped(CharacterEvent event) {
      if (!this.editing) {
         return false;
      } else {
         String typed = event.codepointAsString();
         if (!typed.isEmpty() && typed.charAt(0) >= ' ' && typed.charAt(0) != 127) {
            this.buffer = this.selectedAll ? typed : this.buffer + typed;
            this.selectedAll = false;
            return true;
         } else {
            return false;
         }
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (!this.editing) {
         return super.keyPressed(event);
      } else {
         int key = event.key();
         if (key == 257 || key == 335) {
            String url = WebPlayer.normalise(this.buffer);
            this.editing = false;
            if (!url.isEmpty()) {
               module().go(url);
               this.shownUrl = url;
               this.shownHost = host(url);
            }
         } else if (key == 256) {
            this.editing = false;
         } else if (key == 259) {
            if (this.selectedAll) {
               this.buffer = "";
            } else if (!this.buffer.isEmpty()) {
               this.buffer = this.buffer.substring(0, this.buffer.offsetByCodePoints(this.buffer.length(), -1));
            }

            this.selectedAll = false;
         } else if (event.isSelectAll()) {
            this.selectedAll = true;
         } else if (event.isCopy()) {
            Minecraft.getInstance().keyboardHandler.setClipboard(this.buffer);
         } else if (event.isPaste()) {
            String pasted = Minecraft.getInstance().keyboardHandler.getClipboard().replace("\r", "").replace("\n", " ");
            this.buffer = this.selectedAll ? pasted : this.buffer + pasted;
            this.selectedAll = false;
         }

         return true;
      }
   }

   public void onClose() {
      WebPlayer page = page();
      if (page != null && page.hasKeyboard()) {
         WebPlayer.focusGame();
      }

      super.onClose();
   }

   public void removed() {
      WebPlayer page = page();
      if (page != null && page.hasKeyboard()) {
         WebPlayer.focusGame();
      }

      super.removed();
   }
}
