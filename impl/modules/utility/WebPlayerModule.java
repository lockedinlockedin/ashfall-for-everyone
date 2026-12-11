package com.notmeower.client.impl.modules.utility;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.gui.WebPlayerScreen;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.utils.WebPlayer;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public class WebPlayerModule extends HudElementModule {
   public static WebPlayerModule I;
   private final StringSetting homePage = this.register(
      new StringSetting("Home Page", "https://www.tiktok.com/foryou").describe("The page Web Player opens on, and where the home button goes.")
   );
   private final KeybindSetting browseKey = this.register(
      new KeybindSetting("Browse", 66).describe("Opens the address bar and lets you click, type, move and resize the player. Click the game to go back.")
   );
   private final KeybindSetting nextKey = this.register(
      new KeybindSetting("Next Video", 264).describe("Skips to the next video on TikTok, YouTube Shorts and similar feeds, without leaving the game.")
   );
   private final NumberSetting left = this.register(new NumberSetting("Panel Left", 1.0, 0.0, 100.0, 0.01));
   private final NumberSetting top = this.register(new NumberSetting("Panel Top", 10.0, 0.0, 100.0, 0.01));
   private final NumberSetting width = this.register(new NumberSetting("Panel Width", 22.0, 1.0, 100.0, 0.01));
   private final NumberSetting height = this.register(new NumberSetting("Panel Height", 60.0, 1.0, 100.0, 0.01));
   public static final float MIN_SIZE = 60.0F;
   private static final float SIDE_ROOM = 12.0F;
   private static final float END_ROOM = 52.0F;
   private WebPlayer view;
   private String startUrl;
   private boolean problemReported;
   private boolean nextHeld;
   private boolean browseHeld;
   private boolean pageFocused;
   private double[] restore;

   public WebPlayerModule() {
      super("Web Player", "Watch TikTok, YouTube or any website on your screen while you play. Press B to browse.", Category.UTILITY, -1, 8, 40);
      I = this;
      this.tag("browser", "tiktok", "youtube", "video", "web");
      this.left.visibleWhen(() -> false);
      this.top.visibleWhen(() -> false);
      this.width.visibleWhen(() -> false);
      this.height.visibleWhen(() -> false);
      this.scale.visibleWhen(() -> false);
      this.hideInMenus.set(false);
   }

   @Override
   public boolean visibleNow() {
      Screen screen = Minecraft.getInstance().screen;
      return !(screen instanceof SkijaScreen) || screen instanceof WebPlayerScreen;
   }

   @Override
   protected void onDisable() {
      if (Minecraft.getInstance().screen instanceof WebPlayerScreen) {
         Minecraft.getInstance().setScreen(null);
      }

      if (this.view != null) {
         boolean hadKeyboard = this.view.hasKeyboard();
         this.view.close();
         this.view = null;
         if (hadKeyboard) {
            WebPlayer.focusGame();
         }
      }

      this.problemReported = false;
      this.nextHeld = false;
      this.browseHeld = false;
      this.pageFocused = false;
   }

   public WebPlayer page() {
      return this.view;
   }

   public boolean pageFocused() {
      return this.pageFocused;
   }

   public void go(String url) {
      if (this.view != null && this.view.problem() == null) {
         this.view.navigate(url);
      } else {
         if (this.view != null) {
            this.view.close();
            this.view = null;
            this.problemReported = false;
         }

         this.startUrl = url;
      }

      if (!this.isEnabled()) {
         this.setEnabled(true);
      }
   }

   public void goHome() {
      String home = WebPlayer.normalise(this.homePage.get());
      if (!home.isEmpty()) {
         this.go(home);
      }
   }

   public void nextVideo() {
      if (this.view != null && this.view.live()) {
         this.view.nextVideo();
      }
   }

   public boolean pageLive() {
      return this.view != null && this.view.live();
   }

   public static void gameClicked() {
      WebPlayerModule module = I;
      if (module != null && module.view != null && module.view.hasKeyboard()) {
         WebPlayer.focusGame();
         module.pageFocused = false;
      }
   }

   private static float screenW() {
      return Minecraft.getInstance().getWindow().getGuiScaledWidth();
   }

   private static float screenH() {
      return Minecraft.getInstance().getWindow().getGuiScaledHeight();
   }

   public float panelWidth() {
      float w = screenW();
      return Math.max(Math.min(60.0F, w), Math.min((float)this.width.get() / 100.0F * w, w - 12.0F));
   }

   public float panelHeight() {
      float h = screenH();
      return Math.max(Math.min(60.0F, h), Math.min((float)this.height.get() / 100.0F * h, h - 52.0F));
   }

   @Override
   public float x() {
      float w = screenW();
      return Math.max(0.0F, Math.min((float)this.left.get() / 100.0F * w, w - this.panelWidth()));
   }

   @Override
   public float y() {
      float h = screenH();
      return Math.max(0.0F, Math.min((float)this.top.get() / 100.0F * h, h - this.panelHeight()));
   }

   @Override
   public void moveTo(float newX, float newY) {
      this.left.setSilently(clampPercent(newX / screenW() * 100.0));
      this.top.setSilently(clampPercent(newY / screenH() * 100.0));
      this.restore = null;
   }

   public void setRect(float x, float y, float w, float h) {
      float sw = screenW();
      float sh = screenH();
      this.left.setSilently(clampPercent(x / sw * 100.0));
      this.top.setSilently(clampPercent(y / sh * 100.0));
      this.width.setSilently(Math.max(1.0, clampPercent(w / sw * 100.0)));
      this.height.setSilently(Math.max(1.0, clampPercent(h / sh * 100.0)));
      this.restore = null;
   }

   public void toggleMaximise(float x, float y, float w, float h) {
      if (this.restore != null) {
         double[] back = this.restore;
         this.left.setSilently(back[0]);
         this.top.setSilently(back[1]);
         this.width.setSilently(back[2]);
         this.height.setSilently(back[3]);
         this.restore = null;
      } else {
         double[] was = new double[]{this.left.get(), this.top.get(), this.width.get(), this.height.get()};
         this.setRect(x, y, w, h);
         this.restore = was;
      }

      this.placeNow();
      this.saveLayout();
   }

   private static double clampPercent(double value) {
      return Math.max(0.0, Math.min(100.0, value));
   }

   @Override
   public void resetPosition() {
      this.left.reset();
      this.top.reset();
      this.width.reset();
      this.height.reset();
      this.restore = null;
   }

   @Override
   public void scaleBy(int steps, boolean fine) {
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      boolean inWorld = minecraft.level != null;
      if (this.view == null) {
         if (!inWorld) {
            return;
         }

         String first = this.startUrl != null ? this.startUrl : WebPlayer.normalise(this.homePage.get());
         this.startUrl = null;
         this.view = WebPlayer.open(first.isEmpty() ? "about:blank" : first);
      }

      String problem = this.view.problem();
      if (problem != null) {
         if (!this.problemReported) {
            this.problemReported = true;
            Chat.error("Web Player", problem);
            if (this.view.hasKeyboard()) {
               WebPlayer.focusGame();
            }

            this.view.place(false, 0, 0, 0, 0);
         }
      } else {
         Screen screen = minecraft.screen;
         boolean browsing = screen instanceof WebPlayerScreen;
         if (this.view.takeEscape() && browsing) {
            WebPlayer.focusGame();
            minecraft.setScreen(null);
            browsing = false;
            screen = null;
         }

         boolean hasKeyboard = this.view.hasKeyboard();
         if (hasKeyboard && !browsing) {
            if (screen != null && !(screen instanceof SkijaScreen)) {
               minecraft.setScreen(new WebPlayerScreen());
            } else {
               WebPlayer.focusGame();
               hasKeyboard = false;
            }
         }

         this.pageFocused = hasKeyboard;
         this.placeNow();
         this.pollKeys(minecraft);
      }
   }

   public void placeNow() {
      if (this.view != null) {
         Minecraft minecraft = Minecraft.getInstance();
         int scale = minecraft.getWindow().getGuiScale();
         boolean show = minecraft.level != null && !minecraft.options.hideGui && this.visibleNow();
         this.view
            .place(
               show, Math.round(this.x() * scale), Math.round(this.y() * scale), Math.round(this.panelWidth() * scale), Math.round(this.panelHeight() * scale)
            );
      }
   }

   private void pollKeys(Minecraft minecraft) {
      boolean next = this.nextKey.isDown(minecraft);
      if (next && !this.nextHeld && minecraft.screen == null) {
         this.nextVideo();
      }

      this.nextHeld = next;
      boolean browse = this.browseKey.isDown(minecraft);
      if (browse && !this.browseHeld && minecraft.screen == null && this.view.live() && !this.view.ownWindow()) {
         minecraft.setScreen(new WebPlayerScreen());
      }

      this.browseHeld = browse;
   }

   public void saveLayout() {
      AshFallClient.config.save();
   }

   @Override
   protected void drawLocal(float[] outSize) {
      float factor = this.scaleFactor();
      float w = this.panelWidth() / factor;
      float h = this.panelHeight() / factor;
      outSize[0] = w;
      outSize[1] = h;
      boolean editor = Minecraft.getInstance().screen instanceof HudEditorScreen;
      if (editor || this.view == null || !this.view.live()) {
         String status;
         if (editor) {
            status = this.view != null && this.view.ownWindow() ? "Opens in its own window" : "Drag to place";
         } else if (this.view != null && this.view.problem() != null) {
            status = "Unavailable, see chat";
         } else {
            status = "Loading...";
         }

         SkijaRenderer.rect(0.0F, 0.0F, w, h, -1072689132, 6.0F);
         float title = 10.0F;
         float line = 8.0F;
         String name = "Web Player";
         SkijaRenderer.textBold(name, (w - SkijaRenderer.textWidthBold(name, title)) / 2.0F, h / 2.0F - title, title, -1);
         SkijaRenderer.text(status, (w - SkijaRenderer.textWidth(status, line)) / 2.0F, h / 2.0F + 3.0F, line, -5592406);
      }
   }
}
