package com.notmeower.client.render.ui;

import com.notmeower.client.altlogin.Alt;
import com.notmeower.client.altlogin.AltImporter;
import com.notmeower.client.altlogin.AltStore;
import com.notmeower.client.altlogin.LaunchAccount;
import com.notmeower.client.altlogin.SessionUtils;
import com.notmeower.client.altlogin.Alt.Type;
import com.notmeower.client.altlogin.AltImporter.Result;
import com.notmeower.client.altlogin.SessionUtils.Session;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.utils.SkinHeads;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import com.notmeower.client.render.ui.AltManagerScreen.1;
import com.notmeower.client.render.ui.menu.AccountCarousel;
import com.notmeower.client.render.ui.menu.AltLayout;
import com.notmeower.client.render.ui.menu.AshField;
import com.notmeower.client.render.ui.menu.ContextMenu;
import com.notmeower.client.render.ui.menu.MenuBackdrop;
import com.notmeower.client.render.ui.menu.MenuButton;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
import com.notmeower.client.render.ui.menu.Nametag;
import com.notmeower.client.render.ui.menu.SkinModel;
import com.notmeower.client.render.ui.menu.ContextMenu.Item;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;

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
public class AltManagerScreen extends SkijaScreen {
   private static final String SOURCE = "Localts";
   private static final int TITLE = -1250070;
   private static final int TITLE_SHADOW = 1929379840;
   private static final Set<String> busy = ConcurrentHashMap.newKeySet();
   private static volatile String status = "";
   private final Screen parent;
   private final AccountCarousel carousel = new AccountCarousel();
   private final ContextMenu menu = new ContextMenu();
   private final AshField ash = new AshField();
   private final MenuButton back = new MenuButton("Back", this::onClose);
   private final MenuButton[] actions = new MenuButton[]{
      new MenuButton("Add account", this::openPasteDialog),
      new MenuButton("Import session", this::importFolder),
      new MenuButton("Refresh", AltManagerScreen::checkAll)
   };
   private List<Alt> accounts = List.of();
   private long lastFrameNanos;
   private MenuButton pressedButton;
   private int pressedModel = -1;
   private boolean pressedTwice;
   private boolean dialogOpen;
   private String paste = "";
   private Result preview = AltImporter.parse("", "Localts");
   private final MenuButton dialogCancel = new MenuButton("Cancel", this::closeDialog);
   private final MenuButton dialogCommit = new MenuButton("Add to vault", this::commitPaste);
   private boolean opened;
   private static final int SELECTED_WASH = 352321535;
   private static final float[] GLOW_STOPS = new float[]{0.0F, 0.25F, 0.5F, 0.75F, 1.0F};
   private static final int[] GLOW = new int[]{736224228, 568452068, 316793828, 98690020, 14803940};
   private static final int[] FLOOR = new int[]{1205657311, 920444639, 517791455, 148692703, 14474975};
   private static final int[] FLOOR_DARK = new int[]{-1644167168, 2013265920, 1140850688, 385875968, 0};
   private long grabCursor;
   private long openCursor;
   private int cursorShape;

   public AltManagerScreen(Screen parent) {
      super("Alt Manager");
      this.parent = parent;
   }

   protected void init() {
      this.accounts = LaunchAccount.withVault(AltStore.get().all());
      if (!this.opened) {
         this.opened = true;
         this.carousel.jumpTo(this.indexOfCurrentSession(), this.accounts.size());
      }
   }

   private int indexOfCurrentSession() {
      for (int i = 0; i < this.accounts.size(); i++) {
         if (isCurrent((Alt)this.accounts.get(i))) {
            return i;
         }
      }

      return 0;
   }

   public void onClose() {
      Minecraft.getInstance().setScreen(this.parent);
   }

   public void removed() {
      this.restoreCursor();
      super.removed();
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float deltaTicks) {
      AltLayout layout = AltLayout.of(this.width, this.height);
      float delta = this.frameDelta();
      this.accounts = LaunchAccount.withVault(AltStore.get().all());
      this.carousel.clampTo(this.accounts.size());
      this.carousel.update(delta);
      MenuLayout shared = MenuLayout.of(this.width, this.height);
      MenuBackdrop.ground(shared);
      this.ash.render(shared, delta);
      MenuBackdrop.veil(shared);
      this.renderTitle(layout);
      this.renderLineup(layout, mouseX, mouseY, delta);
      this.renderButtons(layout, mouseX, mouseY, delta);
      this.menu.render(mouseX, mouseY);
      if (this.dialogOpen) {
         this.renderPasteDialog(layout, mouseX, mouseY, delta);
      }

      this.applyCursor(layout, mouseX, mouseY);
   }

   private void renderTitle(AltLayout layout) {
      String text = "Alt Manager";
      float size = layout.titleSize();
      float tracking = layout.titleTracking();
      float x = (layout.width() - MenuText.trackedWidth(text, size, tracking)) * 0.5F;
      MenuText.drawTracked(text, x, layout.titleY() + layout.px(2.0F), size, 1929379840, tracking);
      MenuText.drawTracked(text, x, layout.titleY(), size, -1250070, tracking);
   }

   private void renderLineup(AltLayout layout, double mouseX, double mouseY, float delta) {
      if (this.accounts.isEmpty()) {
         this.renderEmptyVault(layout);
      } else {
         float centre = this.carousel.centre();
         int selected = this.carousel.selected();
         int span = (int)Math.ceil(layout.stageWidth() * 0.5F / Math.max(1.0F, layout.pitch())) + 1;
         int first = Math.max(0, (int)Math.floor(centre) - span);
         int last = Math.min(this.accounts.size() - 1, (int)Math.ceil(centre) + span);
         int hovered = !this.dialogOpen && !this.menu.isOpen() ? this.modelAt(layout, mouseX, mouseY) : -1;
         SkijaRenderer.pushScissor(layout.stageLeft(), layout.stageTop() - layout.px(30.0F), layout.stageWidth(), layout.stageHeight() + layout.px(30.0F));

         for (int pass = 0; pass < 2; pass++) {
            for (int index = first; index <= last; index++) {
               boolean isSelected = index == selected;
               if (isSelected == (pass == 1)) {
                  this.renderAccount(layout, index, centre, isSelected, index == hovered, delta);
               }
            }
         }

         SkijaRenderer.popScissor();
      }
   }

   private void renderAccount(AltLayout layout, int index, float centre, boolean selected, boolean hovered, float delta) {
      Alt alt = (Alt)this.accounts.get(index);
      float offset = index - centre;
      float x = layout.stageCentreX() + offset * layout.pitch();
      float halfModel = layout.modelScale() * 16.0F * 0.5F;
      float outside = Math.abs(x - layout.stageCentreX()) + halfModel - layout.stageWidth() * 0.5F;
      float fade = clamp(1.0F - outside / (halfModel * 2.0F), 0.0F, 1.0F);
      if (!(fade <= 0.01F)) {
         float turn = selected ? 0.0F : (index % 2 == 0 ? -13.0F : 13.0F);
         float lift = selected ? layout.px(3.0F) : 0.0F;
         float top = layout.modelTop() - lift;
         SkijaRenderer.globalAlpha(fade);
         if (selected) {
            this.spotlight(layout, x, top);
         }

         this.floorShadow(layout, x, selected);
         int tint = selected ? 352321535 : 0;
         if (hovered) {
            tint = this.hoverTint(alt);
         }

         SkinModel.draw(SkinHeads.skin(alt.uuid()), SkinHeads.isSlim(alt.uuid()), x, top, layout.modelScale(), turn, tint);
         String name = busy.contains(alt.id()) ? alt.displayName() + " …" : alt.displayName();
         Nametag.draw(name, x, top - layout.px(10.0F), layout.pitch() * 0.95F, selected, layout.unit());
         SkijaRenderer.globalAlpha(1.0F);
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private int hoverTint(Alt alt) {
      if (isCurrent(alt)) {
         return 788529151;
      } else {
         return switch (1.$SwitchMap$com$notmeower$client$altlogin$Alt$Status[alt.status().ordinal()]) {
            case 1 -> 1037661035;
            case 2 -> 644857715;
            case 3 -> 788529151;
            default -> throw new MatchException(null, null);
         };
      }
   }

   private void spotlight(AltLayout layout, float centreX, float top) {
      float modelHeight = layout.modelScale() * 32.0F;
      float radius = modelHeight * 0.62F;
      ellipse(centreX, top + modelHeight * 0.62F, radius, radius * 0.92F, GLOW);
   }

   private void floorShadow(AltLayout layout, float centreX, boolean selected) {
      float modelHeight = layout.modelScale() * 32.0F;
      float y = layout.modelTop() + modelHeight;
      float radius = modelHeight * (selected ? 0.24F : 0.19F);
      ellipse(centreX, y, radius, radius * 0.19F, selected ? FLOOR : FLOOR_DARK);
   }

   private static void ellipse(float centreX, float centreY, float radiusX, float radiusY, int[] ramp) {
      if (!(radiusX <= 0.0F) && !(radiusY <= 0.0F)) {
         SkijaRenderer.save();

         try {
            SkijaRenderer.translate(centreX, centreY);
            SkijaRenderer.scale(1.0F, radiusY / radiusX);
            SkijaRenderer.radialGradient(-radiusX, -radiusX, radiusX * 2.0F, radiusX * 2.0F, 0.0F, 0.0F, radiusX, ramp, GLOW_STOPS);
         } finally {
            SkijaRenderer.restore();
         }
      }
   }

   private void renderEmptyVault(AltLayout layout) {
      String line = "No accounts saved yet";
      float size = MenuLayout.textStep(13.0F * layout.unit());
      SkijaRenderer.textFace(
         line, (layout.width() - MenuText.width(line, size)) * 0.5F, layout.stageTop() + layout.stageHeight() * 0.5F, size, -7564906, MenuText.face()
      );
   }

   private void renderButtons(AltLayout layout, double mouseX, double mouseY, float delta) {
      this.placeButtons(layout);
      int saved = this.accounts.size();
      String count = saved + (saved == 1 ? " account saved" : " accounts saved");
      float countSize = MenuLayout.textStep(11.0F * layout.unit());
      SkijaRenderer.textFace(
         count,
         (layout.width() - MenuText.width(count, countSize)) * 0.5F,
         layout.actionY() - countSize - layout.px(12.0F),
         countSize,
         -7564906,
         MenuText.face()
      );
      this.back.animate(this.back.contains(mouseX, mouseY) && !this.dialogOpen, delta);
      this.back.render(layout.px(9.0F), MenuLayout.textStep(11.0F * layout.unit()), layout.unit());

      for (MenuButton action : this.actions) {
         action.animate(action.contains(mouseX, mouseY) && !this.dialogOpen, delta);
         action.render(layout.actionRadius(), layout.actionLabelSize(), layout.unit());
      }
   }

   private void placeButtons(AltLayout layout) {
      this.back.bounds(layout.backX(), layout.backY(), layout.backWidth(), layout.backHeight());

      for (int i = 0; i < this.actions.length; i++) {
         this.actions[i].bounds(layout.actionX(i), layout.actionY(), layout.actionWidth(), layout.actionHeight());
      }

      this.actions[2].setLabel(busy.contains("check-all") ? "Refreshing…" : "Refresh");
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

   private void renderPasteDialog(AltLayout layout, double mouseX, double mouseY, float delta) {
      SkijaRenderer.rect(0.0F, 0.0F, layout.width(), layout.height(), -1207827708);
      float[] box = dialogRect(layout);
      float x = box[0];
      float y = box[1];
      float w = box[2];
      float h = box[3];
      float radius = layout.px(15.0F);
      SkijaRenderer.globalAlpha(0.85F);
      SkijaRenderer.dropShadow(x, y + layout.px(14.0F), w, h, layout.px(34.0F), 0.0F, radius);
      SkijaRenderer.globalAlpha(1.0F);
      SkijaRenderer.rect(x, y, w, h, -149941739, radius);
      SkijaRenderer.hollowRect(x + layout.unit() * 0.5F, y + layout.unit() * 0.5F, w - layout.unit(), h - layout.unit(), layout.unit(), 704643071, radius);
      float pad = layout.px(20.0F);
      float titleSize = MenuLayout.textStep(19.0F * layout.unit());
      float bodySize = MenuLayout.textStep(10.0F * layout.unit());
      SkijaRenderer.textFace("Add account", x + pad, y + pad, titleSize, -1250070, MenuText.face());
      SkijaRenderer.textFace(
         "Paste a Localts delivery (token accounts or session tokens).", x + pad, y + pad + titleSize + layout.px(8.0F), bodySize, -7564906, MenuText.face()
      );
      float boxY = y + pad + titleSize + layout.px(30.0F);
      float boxH = y + h - layout.px(62.0F) - boxY;
      SkijaRenderer.rect(x + pad, boxY, w - pad * 2.0F, boxH, -1207301106, layout.px(9.0F));
      SkijaRenderer.hollowRect(x + pad, boxY, w - pad * 2.0F, boxH, layout.unit(), 536870911, layout.px(9.0F));
      SkijaRenderer.pushScissor(x + pad, boxY, w - pad * 2.0F, boxH);
      List<Alt> found = this.preview.alts();
      float lineY = boxY + layout.px(11.0F);
      float step = bodySize + layout.px(5.0F);
      if (this.paste.isEmpty()) {
         SkijaRenderer.textFace("Waiting for a paste (Ctrl+V).", x + pad + layout.px(12.0F), lineY, bodySize, -7564906, MenuText.face());
      } else if (found.isEmpty()) {
         SkijaRenderer.textFace("No usable credentials in that paste.", x + pad + layout.px(12.0F), lineY, bodySize, -7564906, MenuText.face());
      } else {
         int room = Math.max(1, (int)((boxH - layout.px(20.0F)) / step) - 1);
         int shown = Math.min(found.size(), room);

         for (int i = 0; i < shown; i++) {
            Alt alt = (Alt)found.get(i);
            String label = alt.label().isEmpty() ? "unnamed" : alt.label();
            String line = alt.type().display() + "   " + label + "   " + mask(alt.secret());
            SkijaRenderer.textFace(
               MenuText.fit(line, w - pad * 2.0F - layout.px(24.0F), bodySize), x + pad + layout.px(12.0F), lineY, bodySize, -1250070, MenuText.face()
            );
            lineY += step;
         }

         if (found.size() > shown) {
            SkijaRenderer.textFace("+" + (found.size() - shown) + " more", x + pad + layout.px(12.0F), lineY, bodySize, -7564906, MenuText.face());
         }
      }

      SkijaRenderer.popScissor();
      float summaryY = boxY + boxH + layout.px(8.0F);
      SkijaRenderer.textFace(MenuText.fit(this.preview.summary(), w - pad * 2.0F, bodySize), x + pad, summaryY, bodySize, -1250070, MenuText.face());
      if (!this.preview.warnings().isEmpty()) {
         SkijaRenderer.textFace(
            MenuText.fit((String)this.preview.warnings().get(0), w - pad * 2.0F, bodySize), x + pad, summaryY + step, bodySize, -2513829, MenuText.face()
         );
      }

      float buttonW = layout.px(92.0F);
      float buttonH = layout.px(35.0F);
      float buttonY = y + h - pad - buttonH;
      this.dialogCommit.bounds(x + w - pad - buttonW, buttonY, buttonW, buttonH);
      this.dialogCancel.bounds(x + w - pad - buttonW * 2.0F - layout.px(7.0F), buttonY, buttonW, buttonH);

      for (MenuButton button : new MenuButton[]{this.dialogCancel, this.dialogCommit}) {
         button.animate(button.contains(mouseX, mouseY), delta);
         button.render(layout.px(9.0F), bodySize, layout.unit());
      }

      if (this.preview.isEmpty()) {
         SkijaRenderer.rect(x + w - pad - buttonW, buttonY, buttonW, buttonH, -1945103851, layout.px(9.0F));
      }
   }

   private static float[] dialogRect(AltLayout layout) {
      float w = Math.min(layout.width() - layout.px(48.0F), layout.px(420.0F));
      float h = Math.min(layout.height() - layout.px(48.0F), layout.px(300.0F));
      return new float[]{(layout.width() - w) * 0.5F, (layout.height() - h) * 0.5F, w, h};
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      AltLayout layout = AltLayout.of(this.width, this.height);
      if (!this.menu.isOpen() || this.dialogOpen) {
         if (event.button() == 1 && !this.dialogOpen) {
            return this.openAccountMenu(layout, event.x(), event.y());
         } else if (event.button() != 0) {
            return super.mouseClicked(event, doubleClick);
         } else if (!this.dialogOpen) {
            this.placeButtons(layout);

            for (MenuButton button : this.allButtons()) {
               if (button.contains(event.x(), event.y())) {
                  this.pressedButton = button;
                  button.setHeld(true);
                  return true;
               }
            }

            if (this.overStage(layout, event.y())) {
               this.pressedModel = this.modelAt(layout, event.x(), event.y());
               this.pressedTwice = doubleClick;
               this.carousel.beginDrag(event.x());
               return true;
            } else {
               return super.mouseClicked(event, doubleClick);
            }
         } else {
            for (MenuButton buttonx : new MenuButton[]{this.dialogCancel, this.dialogCommit}) {
               if (buttonx.contains(event.x(), event.y())) {
                  this.pressedButton = buttonx;
                  buttonx.setHeld(true);
                  return true;
               }
            }

            float[] box = dialogRect(layout);
            boolean inside = event.x() >= box[0] && event.x() <= box[0] + box[2] && event.y() >= box[1] && event.y() <= box[1] + box[3];
            if (!inside) {
               this.closeDialog();
            }

            return true;
         }
      } else if (event.button() == 0) {
         return this.menu.click(event.x(), event.y());
      } else {
         this.menu.close();
         return true;
      }
   }

   private boolean openAccountMenu(AltLayout layout, double mouseX, double mouseY) {
      int index = this.modelAt(layout, mouseX, mouseY);
      if (index < 0) {
         return false;
      } else {
         this.carousel.select(index, this.accounts.size());
         Alt alt = (Alt)this.accounts.get(index);
         List<Item> items = LaunchAccount.is(alt)
            ? List.of(
               new Item("Select", AltManagerScreen::selectLaunchAccount),
               new Item("Copy SSID", () -> copyToken(alt)),
               new Item("Save to vault", AltManagerScreen::saveLaunchAccount)
            )
            : (
               playingAs(alt) && alt.type() != Type.SESSION
                  ? List.of(
                     new Item("Select", () -> login(alt)),
                     new Item("Unsave", () -> unsave(alt)),
                     new Item("Copy SSID", AltManagerScreen::copyLiveSession),
                     new Item("Copy Token", () -> copyToken(alt))
                  )
                  : List.of(
                     new Item("Select", () -> login(alt)),
                     new Item("Unsave", () -> unsave(alt)),
                     new Item(alt.type() == Type.SESSION ? "Copy SSID" : "Copy Token", () -> copyToken(alt))
                  )
            );
         this.menu.open((float)mouseX, (float)mouseY, items, this.width, this.height, layout.unit());
         return true;
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
      if (this.carousel.dragging()) {
         AltLayout layout = AltLayout.of(this.width, this.height);
         this.carousel.drag(event.x(), layout.pitch(), layout.unit(), this.accounts.size());
         return true;
      } else {
         return super.mouseDragged(event, dragX, dragY);
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (event.button() != 0) {
         return super.mouseReleased(event);
      } else if (this.pressedButton != null) {
         MenuButton button = this.pressedButton;
         this.pressedButton = null;
         button.setHeld(false);
         if (button.contains(event.x(), event.y())) {
            button.activate();
         }

         return true;
      } else if (this.carousel.dragging()) {
         boolean wasDrag = this.carousel.endDrag(this.accounts.size());
         int index = this.pressedModel;
         boolean twice = this.pressedTwice;
         this.pressedModel = -1;
         this.pressedTwice = false;
         if (!wasDrag && !this.carousel.swallowingClicks() && index >= 0 && index < this.accounts.size()) {
            this.pick(index, twice);
         }

         return true;
      } else {
         return super.mouseReleased(event);
      }
   }

   private void pick(int index, boolean doubleClick) {
      this.carousel.select(index, this.accounts.size());
      if (doubleClick) {
         Alt alt = (Alt)this.accounts.get(index);
         if (LaunchAccount.is(alt)) {
            selectLaunchAccount();
         } else {
            login(alt);
         }
      }
   }

   private int modelAt(AltLayout layout, double mouseX, double mouseY) {
      if (this.overStage(layout, mouseY) && !this.accounts.isEmpty()) {
         float modelHeight = layout.modelScale() * 32.0F;
         float halfWidth = layout.modelScale() * 16.0F * 0.5F;

         for (int index = 0; index < this.accounts.size(); index++) {
            float x = layout.stageCentreX() + (index - this.carousel.centre()) * layout.pitch();
            if (!(mouseX < x - halfWidth)
               && !(mouseX > x + halfWidth)
               && !(mouseY < layout.modelTop() - Nametag.height(layout.unit()) - layout.px(10.0F))
               && !(mouseY > layout.modelTop() + modelHeight)) {
               return index;
            }
         }

         return -1;
      } else {
         return -1;
      }
   }

   private boolean overStage(AltLayout layout, double mouseY) {
      return mouseY >= layout.stageTop() && mouseY <= layout.stageTop() + layout.stageHeight();
   }

   private MenuButton[] allButtons() {
      return new MenuButton[]{this.back, this.actions[0], this.actions[1], this.actions[2]};
   }

   public boolean keyPressed(KeyEvent event) {
      boolean control = (event.modifiers() & 2) != 0;
      if (this.menu.isOpen() && event.key() == 256) {
         this.menu.close();
         return true;
      } else if (!this.dialogOpen) {
         if (event.key() != 263 && event.key() != 262) {
            return super.keyPressed(event);
         } else {
            int step = event.key() == 263 ? -1 : 1;
            this.carousel.select(this.carousel.selected() + step, this.accounts.size());
            return true;
         }
      } else {
         switch (event.key()) {
            case 86:
               if (control) {
                  this.setPaste(this.paste + Minecraft.getInstance().keyboardHandler.getClipboard());
               }
               break;
            case 256:
               this.closeDialog();
               break;
            case 257:
            case 335:
               this.commitPaste();
               break;
            case 259:
               this.setPaste(!control && !this.paste.isEmpty() ? this.paste.substring(0, this.paste.length() - 1) : "");
         }

         return true;
      }
   }

   public boolean charTyped(CharacterEvent event) {
      if (this.dialogOpen && event.codepoint() >= 32) {
         this.setPaste(this.paste + (char)event.codepoint());
         return true;
      } else {
         return super.charTyped(event);
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
      if (!this.dialogOpen && !this.accounts.isEmpty()) {
         this.carousel.select(this.carousel.selected() - (int)Math.signum(deltaY), this.accounts.size());
         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
      }
   }

   private void applyCursor(AltLayout layout, double mouseX, double mouseY) {
      int want = 0;
      if (!this.dialogOpen && !this.menu.isOpen() && !this.accounts.isEmpty() && this.overStage(layout, mouseY)) {
         want = this.carousel.draggingForReal() ? 221193 : 221188;
      }

      if (want != this.cursorShape) {
         this.cursorShape = want;
         long window = Minecraft.getInstance().getWindow().handle();
         if (want == 0) {
            GLFW.glfwSetCursor(window, 0L);
         } else if (want == 221193) {
            if (this.grabCursor == 0L) {
               this.grabCursor = GLFW.glfwCreateStandardCursor(221193);
            }

            if (this.grabCursor != 0L) {
               GLFW.glfwSetCursor(window, this.grabCursor);
            }
         } else {
            if (this.openCursor == 0L) {
               this.openCursor = GLFW.glfwCreateStandardCursor(221188);
            }

            if (this.openCursor != 0L) {
               GLFW.glfwSetCursor(window, this.openCursor);
            }
         }
      }
   }

   private void restoreCursor() {
      long window = Minecraft.getInstance().getWindow().handle();
      GLFW.glfwSetCursor(window, 0L);
      this.cursorShape = 0;
      if (this.grabCursor != 0L) {
         GLFW.glfwDestroyCursor(this.grabCursor);
         this.grabCursor = 0L;
      }

      if (this.openCursor != 0L) {
         GLFW.glfwDestroyCursor(this.openCursor);
         this.openCursor = 0L;
      }
   }

   private void openPasteDialog() {
      this.dialogOpen = true;
      this.setPaste("");
   }

   private void closeDialog() {
      this.dialogOpen = false;
      this.setPaste("");
   }

   private void setPaste(String value) {
      this.paste = value;
      this.preview = AltImporter.parse(value, "Localts");
   }

   private void commitPaste() {
      if (!this.preview.isEmpty()) {
         int added = AltStore.get().addAll(this.preview.alts());
         status = added == 0 ? "Already in the vault, nothing added" : "Added " + added + (added == 1 ? " account" : " accounts");
         Toasts.success("Alt Manager", status);
         this.closeDialog();
      }
   }

   private void importFolder() {
      AltStore vault = AltStore.get();

      try {
         Files.createDirectories(vault.importsDir());
      } catch (IOException var4) {
      }

      Result result = AltImporter.parseFolder(vault.importsDir(), "Localts");
      if (result.isEmpty()) {
         status = result.warnings().isEmpty() ? "Nothing to import from " + vault.importsDir().getFileName() : trim((String)result.warnings().get(0), 70);
         Toasts.warn("Alt Manager", status);
      } else {
         int added = vault.addAll(result.alts());
         status = "Imported " + added + " of " + result.alts().size() + " from " + vault.importsDir().getFileName();
         Toasts.success("Alt Manager", status);
      }
   }

   private static void selectLaunchAccount() {
      LaunchAccount.restore();
      status = "Back on " + Minecraft.getInstance().getUser().getName();
      Toasts.success("Alt Manager", status);
   }

   private static boolean playingAs(Alt alt) {
      String id = alt.uuid();
      return id != null && id.replace("-", "").equalsIgnoreCase(Minecraft.getInstance().getUser().getProfileId().toString().replace("-", ""));
   }

   private static void copyLiveSession() {
      Minecraft.getInstance().keyboardHandler.setClipboard(Minecraft.getInstance().getUser().getAccessToken());
      status = "Copied " + Minecraft.getInstance().getUser().getName() + "'s session id";
      Toasts.info("Alt Manager", status);
   }

   private static void saveLaunchAccount() {
      int added = LaunchAccount.save();
      status = added > 0 ? "Saved the launch account to the vault" : "Already in the vault";
      Toasts.info("Alt Manager", status);
   }

   private static void unsave(Alt alt) {
      if (alt != null) {
         AltStore.get().remove(alt);
         status = "Removed " + alt.displayName();
         Toasts.info("Alt Manager", status);
      }
   }

   private static void copyToken(Alt alt) {
      if (alt != null) {
         Minecraft.getInstance().keyboardHandler.setClipboard(alt.secret());
         status = "Copied " + alt.displayName() + "'s " + alt.type().display().toLowerCase();
         Toasts.info("Alt Manager", status);
      }
   }

   private static void login(Alt alt) {
      if (alt != null && busy.add(alt.id())) {
         status = "Authenticating " + alt.displayName() + "…";
         new Thread(() -> {
            String[] rotated = new String[1];

            try {
               Session session = authenticate(alt, rotated);
               Minecraft.getInstance().execute(() -> {
                  SessionUtils.apply(session);
                  AltStore.get().recordSuccess(alt, session.username(), session.uuid(), session.refreshToken());
                  AltStore.get().recordUsed(alt);
                  busy.remove(alt.id());
                  status = "Logged in as " + session.username();
                  Toasts.success("Alt Manager", status);
               });
            } catch (Exception var4) {
               String message = var4.getMessage() == null ? var4.toString() : var4.getMessage();
               Logger.warn("alt login failed for " + alt.displayName() + ": " + message);
               Minecraft.getInstance().execute(() -> {
                  AltStore.get().recordFailure(alt, message, rotated[0]);
                  busy.remove(alt.id());
                  status = "Login failed: " + trim(message, 60);
                  Toasts.error("Alt Manager", trim(message, 140));
               });
            }
         }, "ashfall-alt-login").start();
      }
   }

   private static void checkAll() {
      List<Alt> snapshot = new ArrayList(AltStore.get().all());
      if (!snapshot.isEmpty() && busy.add("check-all")) {
         new Thread(() -> {
            int ok = 0;
            int dead = 0;

            for (int i = 0; i < snapshot.size(); i++) {
               Alt alt = (Alt)snapshot.get(i);
               status = "Checking " + (i + 1) + "/" + snapshot.size() + "…";
               String[] rotated = new String[1];

               try {
                  Session session = authenticate(alt, rotated);
                  Minecraft.getInstance().execute(() -> {
                     AltStore.get().recordSuccess(alt, session.username(), session.uuid(), session.refreshToken());
                     SkinHeads.forget(session.uuid());
                  });
                  ok++;
               } catch (Exception var8) {
                  String message = var8.getMessage() == null ? var8.toString() : var8.getMessage();
                  Logger.warn("alt check failed for " + alt.displayName() + ": " + message);
                  Minecraft.getInstance().execute(() -> AltStore.get().recordFailure(alt, message, rotated[0]));
                  dead++;
               }
            }

            int alive = ok;
            int failed = dead;
            Minecraft.getInstance().execute(() -> {
               busy.remove("check-all");
               status = alive + " ok, " + failed + " failed";
               Toasts.info("Alt Manager", status);
            });
         }, "ashfall-alt-check").start();
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static Session authenticate(Alt alt, String[] rotatedOut) throws Exception {
      return switch (1.$SwitchMap$com$notmeower$client$altlogin$Alt$Type[alt.type().ordinal()]) {
         case 1 -> SessionUtils.loginWithRefreshToken(alt.secret(), token -> rotatedOut[0] = token);
         case 2 -> SessionUtils.loginWithAccessToken(alt.secret());
         default -> throw new MatchException(null, null);
      };
   }

   private static boolean isCurrent(Alt alt) {
      User user = Minecraft.getInstance().getUser();
      return user != null && !alt.username().isEmpty() && user.getName().equals(alt.username());
   }

   private static String mask(String secret) {
      return secret != null && secret.length() > 6 ? "••••" + secret.substring(secret.length() - 4) : "••••••";
   }

   private static String trim(String value, int max) {
      return value.length() <= max ? value : value.substring(0, max - 1) + "…";
   }

   private static float clamp(float value, float low, float high) {
      return Math.max(low, Math.min(high, value));
   }
}
