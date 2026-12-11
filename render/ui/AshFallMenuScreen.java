package com.notmeower.client.render.ui;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.Changelog;
import com.notmeower.client.gui.Changelog$Release;
import com.notmeower.client.impl.modules.settings.ScreensModule;
import com.notmeower.client.render.bindings.SkijaScreen;
import com.notmeower.client.render.ui.menu.AshField;
import com.notmeower.client.render.ui.menu.MenuBackdrop;
import com.notmeower.client.render.ui.menu.MenuButton;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
import com.notmeower.client.render.ui.menu.UpdatePopup;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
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
public class AshFallMenuScreen extends SkijaScreen {
   private static final int WORDMARK = -1250070;
   private static final int WORDMARK_SHADOW = 2046820352;
   private final AshField ash = new AshField();
   private final UpdatePopup popup = new UpdatePopup();
   private final MenuButton[] buttons;
   private long lastFrameNanos;
   private int pressed = -1;
   private static final boolean GAMETEST = detectGametest();

   public AshFallMenuScreen() {
      super("AshFall");
      this.buttons = new MenuButton[]{
         new MenuButton("Singleplayer", this::openSingleplayer),
         new MenuButton("Multiplayer", this::openMultiplayer),
         new MenuButton("Dungeon Rooms", () -> this.open(new DungeonRoomsScreen(this))),
         new MenuButton("Alt Manager", () -> this.open(new AltManagerScreen(this))),
         new MenuButton("What's New", () -> this.open(Changelog.screen(this))),
         new MenuButton("Options", this::openOptions),
         new MenuButton("Quit Game", () -> Minecraft.getInstance().stop())
      };
   }

   public static boolean enabled() {
      return !GAMETEST && ScreensModule.on(m -> m.mainMenu);
   }

   public static Screen replace(Screen screen) {
      return (Screen)(screen instanceof TitleScreen && enabled() ? new AshFallMenuScreen() : screen);
   }

   public static boolean inGametest() {
      return GAMETEST;
   }

   private static boolean detectGametest() {
      for (String name : System.getProperties().stringPropertyNames()) {
         if (name.contains("gametest")) {
            Logger.info("gametest detected, custom main menu disabled, property=" + name);
            return true;
         }
      }

      return false;
   }

   public boolean shouldCloseOnEsc() {
      return false;
   }

   public boolean canInterruptWithAnotherScreen() {
      return true;
   }

   public void added() {
      super.added();
      Changelog$Release latest = Changelog.latest();
      if (!this.popup.isOpen() && latest != null && Changelog.unseen()) {
         this.popup.open(latest, () -> this.open(Changelog.screen(this)), () -> Changelog.markSeen());
      }
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float deltaTicks) {
      MenuLayout layout = MenuLayout.of(this.width, this.height);
      float delta = this.frameDelta();
      MenuBackdrop.ground(layout);
      this.ash.render(layout, delta);
      MenuBackdrop.veil(layout);
      this.renderWordmark(layout);
      boolean modal = this.popup.isOpen();
      this.renderButtons(layout, modal ? -1.0 : mouseX, modal ? -1.0 : mouseY, delta);
      this.popup.render(layout, mouseX, mouseY, delta);
   }

   private void renderWordmark(MenuLayout layout) {
      String text = "ASHFALL";
      float size = layout.wordmarkSize();
      float tracking = layout.wordmarkTracking();
      float textWidth = MenuText.trackedWidth(text, size, tracking);
      float x = (layout.width() - textWidth) * 0.5F;
      float y = layout.wordmarkY();
      MenuText.drawTracked(text, x, y + layout.px(2.0F), size, 2046820352, tracking);
      MenuText.drawTracked(text, x, y, size, -1250070, tracking);
   }

   private void renderButtons(MenuLayout layout, double mouseX, double mouseY, float delta) {
      for (int index = 0; index < this.buttons.length; index++) {
         MenuButton button = this.buttons[index];
         this.place(button, layout, index);
         button.animate(button.contains(mouseX, mouseY), delta);
         button.render(layout.buttonRadius(), layout.labelSize(), layout.unit());
      }
   }

   private void place(MenuButton button, MenuLayout layout, int index) {
      button.bounds(layout.buttonX(), layout.buttonY(index), layout.buttonWidth(), layout.buttonHeight());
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

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (!this.popup.isOpen()) {
         if (event.button() != 0) {
            return super.mouseClicked(event, doubleClick);
         } else {
            MenuLayout layout = MenuLayout.of(this.width, this.height);

            for (int index = 0; index < this.buttons.length; index++) {
               this.place(this.buttons[index], layout, index);
               if (this.buttons[index].contains(event.x(), event.y())) {
                  this.pressed = index;
                  this.buttons[index].setHeld(true);
                  return true;
               }
            }

            return super.mouseClicked(event, doubleClick);
         }
      } else {
         return event.button() != 0 || this.popup.mouseClicked(event.x(), event.y());
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.pressed >= 0 && event.button() == 0) {
         int index = this.pressed;
         this.pressed = -1;
         this.buttons[index].setHeld(false);
         this.place(this.buttons[index], MenuLayout.of(this.width, this.height), index);
         if (this.buttons[index].contains(event.x(), event.y())) {
            this.buttons[index].activate();
         }

         return true;
      } else {
         return super.mouseReleased(event);
      }
   }

   public boolean keyPressed(KeyEvent event) {
      return this.popup.keyPressed(event) ? true : super.keyPressed(event);
   }

   private void openSingleplayer() {
      this.open((Screen)(ScreensModule.on(m -> m.singleplayer) ? new WorldSelectScreen(this) : new SelectWorldScreen(this)));
   }

   private void openMultiplayer() {
      this.open((Screen)(ScreensModule.on(m -> m.multiplayer) ? new ServerListScreen(this) : new JoinMultiplayerScreen(this)));
   }

   private void openOptions() {
      Minecraft minecraft = Minecraft.getInstance();
      this.open((Screen)(ScreensModule.on(m -> m.settings) ? new SettingsHubScreen(this) : new OptionsScreen(this, minecraft.options, false)));
   }

   private void open(Screen screen) {
      Minecraft.getInstance().setScreen(screen);
   }
}
