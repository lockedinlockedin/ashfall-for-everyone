package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.PostProcessingEvent$Type;
import com.notmeower.client.impl.modules.render.MusicOverlayModule.Theme;
import com.notmeower.client.impl.utils.Lyrics;
import com.notmeower.client.impl.utils.Spotify;
import com.notmeower.client.impl.utils.Lyrics.Line;
import com.notmeower.client.impl.utils.Lyrics.State;
import com.notmeower.client.impl.utils.Lyrics.Word;
import com.notmeower.client.impl.utils.Spotify.Track;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.hand.PanelPass;
import com.notmeower.client.render.post.PostProcessing;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class MusicOverlayModule extends HudElementModule {
   private static MusicOverlayModule instance;
   private static boolean hudReplaced;
   private static final float PADDING = 8.0F;
   private static final float ROW_GAP = 1.5F;
   private static final float BAR_HEIGHT = 2.0F;
   private static final float STACKED_ART = 24.0F;
   private static final float ART_GAP = 6.0F;
   private static final float TITLE_SIZE = 9.0F;
   private static final float SUB_SIZE = 7.0F;
   private static final float LYRIC_SIZE = 9.0F;
   private static final float CONTEXT_SIZE = 7.0F;
   private static final float ADLIB_SIZE = 7.0F;
   private static final int INTERLUDE_MS = 2500;
   private static final int INTERLUDE_DOTS = 3;
   private static final float ROW_HEIGHT = 14.0F;
   private static final float BUTTON = 7.0F;
   private static final float BUTTON_STEP = 13.0F;
   private final ModeSetting layout = this.register(
      new ModeSetting("Layout", "Horizontal", "Horizontal", "Stacked").describe("Horizontal puts the art beside the text. Stacked puts it above.")
   );
   private final ModeSetting preset = this.register(
      new ModeSetting("Preset", "Spotify", "Spotify", "Midnight", "Amoled", "Glass", "Sunset").describe("How the panel is styled.")
   );
   private final ModeSetting lyricMode = this.register(
      new ModeSetting("Lyrics", "Per Word", "Per Word", "Per Line", "Off")
         .describe("Per Word highlights each word as it is sung, Per Line the whole line, Off shows none.")
   );
   private final NumberSetting width = this.register(new NumberSetting("Width", 150.0, 110.0, 260.0, 2.0, "px").describe("How wide the panel is."));
   private final NumberSetting context = this.register(
      new NumberSetting("Context Lines", 1.0, 0.0, 3.0, 1.0).describe("How many lines either side of the one being sung are shown.")
   );
   private final NumberSetting offset = this.register(
      new NumberSetting("Offset", 0.0, -1000.0, 1000.0, 25.0, "ms").describe("Shifts the lyrics earlier or later if they're out of sync with the song.")
   );
   private final BooleanSetting adlibs = this.register(new BooleanSetting("Ad-libs", true).describe("Shows the backing lines as well as the main ones."));
   private final BooleanSetting albumArt = this.register(new BooleanSetting("Album Art", true).describe("Shows the cover."));
   private final BooleanSetting progress = this.register(new BooleanSetting("Progress", true).describe("Shows a bar for how far through the track you are."));
   private final BooleanSetting elapsed = this.register(new BooleanSetting("Time", true).describe("Shows the elapsed and total time."));
   private final BooleanSetting hideIdle = this.register(new BooleanSetting("Hide When Idle", true).describe("Hides the panel when nothing is playing."));
   private final BooleanSetting spotifyOnly = this.register(new BooleanSetting("Spotify Only", true).describe("Only shows what's playing in Spotify."));
   private final BooleanSetting controls = this.register(new BooleanSetting("Controls", true).describe("Shows play, pause and skip buttons you can click."));
   private final BooleanSetting hideBossBar = this.register(
      new BooleanSetting("Hide Boss Bar", true).describe("Hides the boss bar while the panel is showing.")
   );
   private final BooleanSetting blur = this.register(new BooleanSetting("Blur", true).describe("Blurs the game behind the panel."));
   private final BooleanSetting ambience = this.register(new BooleanSetting("Ambience", true).describe("Adds a moving pattern behind the panel."));
   private final ModeSetting ambiencePreset = this.register(
      new ModeSetting("Ambience Preset", "Sakura", PanelPass.PRESETS).describe("Which pattern plays behind the panel.")
   );
   private final NumberSetting ambienceStrength = this.register(new NumberSetting("Ambience Strength", 0.8, 0.2, 2.0, 0.05, "x").describe("How bright it is."));
   private float shown;
   private float controlSlide;
   private boolean hovering;
   private boolean wasHeld;
   private long lastFrameNanos;
   private boolean moving;
   private float designW;
   private float designH;
   private float rowLocalX;
   private float rowLocalY;
   private float rowLocalW;
   private float rowLocalH;
   private boolean plateDrawn;
   private static final int WORDS_ALL = 0;
   private static final int WORDS_MAIN = 1;
   private static final int WORDS_ADLIB = 2;

   public MusicOverlayModule() {
      super("Music Overlay", "Nice active song overlay with lyric display on screen", Category.RENDER, -1, 8, 8);
      instance = this;
      if (!hudReplaced) {
         hudReplaced = true;
         HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, original -> (graphics, deltaTracker) -> {
            if (instance == null || !instance.isEnabled() || !instance.hideBossBar.get()) {
               original.extractRenderState(graphics, deltaTracker);
            }
         });
      }

      this.ambiencePreset.visibleWhen(this.ambience::get);
      this.ambienceStrength.visibleWhen(this.ambience::get);
      this.context.visibleWhen(() -> this.layout.is("Stacked"));
      this.offset.visibleWhen(() -> !this.lyricMode.is("Off"));
      this.adlibs.visibleWhen(() -> !this.lyricMode.is("Off"));
   }

   @Override
   protected void onEnable() {
      Spotify.start();
      this.shown = 0.0F;
      this.lastFrameNanos = 0L;
   }

   @Override
   protected void onDisable() {
      Lyrics.clear();
      Spotify.stop();
   }

   private Theme theme() {
      String var1 = this.preset.get();

      return switch (var1) {
         case "Midnight" -> new Theme(-267711206, -267183565, -10450177, -1117697, -9669484, 10.0F, -12755969, -7709441);
         case "Amoled" -> new Theme(-16777216, -16777216, -1, -1, -10066330, 4.0F, -14013910, -15066598);
         case "Glass" -> new Theme(-1944643038, -1944050641, -3221786, -460035, -6906452, 13.0F, -9533776, -11640960);
         case "Sunset" -> new Theme(-266597370, -265415672, -30164, -3868, -6919084, 10.0F, -42466, -4184056);
         default -> new Theme(-267514354, -266856424, -14756000, -1, -7697782, 9.0F, -15762884, -15639462);
      };
   }

   @EventHandler
   public void onPostProcessing(PostProcessingEvent event) {
      if (event.type == PostProcessingEvent$Type.BLUR) {
         boolean drawn = this.plateDrawn;
         this.plateDrawn = false;
         if (drawn && this.blur.get()) {
            float factor = this.scaleFactor();
            PostProcessing.maskRect(this.x(), this.y(), this.width(), this.height(), this.theme().radius() * factor);
            if (this.controlSlide > 0.01F) {
               float rowY = this.y() + this.rowLocalY * factor;
               float rowH = this.rowLocalH * factor;
               float top = Math.max(rowY - (1.0F - this.controlSlide) * rowH, this.y() + this.height());
               float bottom = rowY + rowH;
               if (bottom > top) {
                  PostProcessing.maskRect(this.x() + this.rowLocalX * factor, top, this.rowLocalW * factor, bottom - top, rowH * 0.5F, this.controlSlide);
               }
            }
         }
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
   @Override
   protected void drawLocal(float[] outSize) {
      this.plateDrawn = false;
      Minecraft mc = Minecraft.getInstance();
      Spotify.start();
      Spotify.setSpotifyOnly(this.spotifyOnly.get());
      long now = System.nanoTime();
      float delta = this.lastFrameNanos == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.lastFrameNanos) / 1.0E9F);
      this.lastFrameNanos = now;
      this.moving = false;
      Track track = Spotify.track();
      boolean idle = track == null;
      boolean editing = mc.screen instanceof HudEditorScreen;
      boolean present = editing || !idle || !this.hideIdle.get();
      this.shown = this.shown + ((present ? 1.0F : 0.0F) - this.shown) * (1.0F - (float)Math.exp(-10.0F * delta));
      this.shown = Math.max(0.0F, Math.min(1.0F, this.shown));
      if (this.shown > 0.003F && this.shown < 0.997F) {
         this.moving = true;
      }

      if (this.shown <= 0.003F) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         boolean timed = !idle && !track.titleOnly();
         if (!this.lyricMode.is("Off") && timed) {
            Lyrics.request(track.artist(), track.title(), track.album(), track.length() / 1000L);
         }

         int position = idle ? 0 : Spotify.positionMillis() + (int)((float)this.offset.get());
         Theme theme = this.theme();
         float alpha = ease(this.shown);
         boolean stacked = this.layout.is("Stacked");
         this.designW = (float)this.width.get();
         this.designH = stacked ? this.stackedHeight() : this.horizontalHeight();
         outSize[0] = this.designW;
         outSize[1] = this.designH;
         this.plateDrawn = true;
         this.layoutControls();
         this.handlePointer(mc, delta);
         if (this.ambience.get()) {
            float factor = this.scaleFactor();
            PanelPass.queue(
               this.x(),
               this.y(),
               this.designW * factor,
               this.designH * factor,
               theme.radius() * factor,
               this.ambiencePreset.index(),
               1.4F,
               (float)this.ambienceStrength.get(),
               0.55F,
               alpha
            );
         }

         SkijaRenderer.borderShadow(0.0F, 0.0F, this.designW, this.designH, 7.0F, 1.0F, theme.radius(), dimmed(2097152000, alpha));
         SkijaRenderer.pushScissorRound(0.0F, 0.0F, this.designW, this.designH, theme.radius());

         try {
            float plateAlpha = this.ambience.get() ? alpha * 0.45F : alpha;
            SkijaRenderer.gradientRect(0.0F, 0.0F, this.designW, this.designH, dimmed(theme.top(), plateAlpha), dimmed(theme.bottom(), plateAlpha), true);
            SkijaRenderer.gradientRect(0.0F, 0.0F, this.designW, this.designH * 0.4F, dimmed(385875967, alpha), 16777215, true);
            if (stacked) {
               this.drawStacked(track, position, idle, theme, alpha);
            } else {
               this.drawHorizontal(track, position, idle, theme, alpha);
            }
         } finally {
            SkijaRenderer.popScissor();
         }

         SkijaRenderer.hollowRect(0.0F, 0.0F, this.designW, this.designH, 1.0F, dimmed(theme.accent(), alpha * 0.28F), theme.radius());
         if (this.controls.get() && this.controlSlide > 0.01F) {
            this.drawControls(alpha * this.controlSlide, theme);
         }

         if (this.moving) {
            SkijaRenderer.keepLive("music overlay");
         }
      }
   }

   private float adlibRowHeight() {
      boolean showing = this.adlibs.get() && !this.lyricMode.is("Off") && Lyrics.hasAdlibs();
      return showing ? 9.0F : 0.0F;
   }

   private float horizontalHeight() {
      float content = 28.0F + this.adlibRowHeight() + (this.progress.get() ? 7.5F : 0.0F);
      return content + 16.0F;
   }

   private float stackedHeight() {
      float header = 17.5F;
      if (this.albumArt.get()) {
         header = Math.max(header, 24.0F);
      }

      float lyricBlock = this.lyricMode.is("Off") ? 0.0F : 9.0F + this.adlibRowHeight() + (int)((float)this.context.get()) * 2.0F * 8.5F;
      return 16.0F + header + (lyricBlock > 0.0F ? 5.0F + lyricBlock : 0.0F) + (this.progress.get() ? 7.5F : 0.0F);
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
   private void drawHorizontal(Track track, int position, boolean idle, Theme theme, float alpha) {
      float content = this.designH - 16.0F;
      float cursorX = 8.0F;
      if (this.albumArt.get()) {
         this.drawArt(track, cursorX, 8.0F, content, theme, alpha);
         cursorX += content + 6.0F;
      }

      float textWidth = this.designW - 8.0F - cursorX;
      float textY = 8.0F;
      String title = idle ? idleText() : track.title();
      SkijaRenderer.textBold(clip(title, textWidth, 9.0F), cursorX, textY, 9.0F, dimmed(theme.text(), alpha));
      textY += 10.5F;
      float subWidth = textWidth;
      if (!idle && !track.titleOnly() && this.elapsed.get()) {
         String time = timeText(track, position);
         float timeWidth = SkijaRenderer.textWidth(time, 7.0F);
         SkijaRenderer.text(time, this.designW - 8.0F - timeWidth, textY, 7.0F, dimmed(theme.dim(), alpha));
         subWidth = textWidth - (timeWidth + 4.0F);
      }

      SkijaRenderer.text(clip(idle ? "" : track.artist(), subWidth, 7.0F), cursorX, textY, 7.0F, dimmed(theme.dim(), alpha));
      textY += 8.5F;
      if (!idle) {
         this.drawLyricRow(track, position, cursorX, textY, textWidth, theme, alpha);
      }

      if (this.progress.get()) {
         this.drawProgress(track, position, cursorX, this.designH - 8.0F - 2.0F, this.designW - 8.0F - cursorX, theme, alpha);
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
   private void drawStacked(Track track, int position, boolean idle, Theme theme, float alpha) {
      float header = 17.5F;
      if (this.albumArt.get()) {
         header = Math.max(header, 24.0F);
      }

      float cursorX = 8.0F;
      if (this.albumArt.get()) {
         this.drawArt(track, cursorX, 8.0F + (header - 24.0F) / 2.0F, 24.0F, theme, alpha);
         cursorX += 30.0F;
      }

      float textWidth = this.designW - 8.0F - cursorX;
      float textY = 8.0F + (header - 17.5F) / 2.0F;
      String title = idle ? idleText() : track.title();
      SkijaRenderer.textBold(clip(title, textWidth, 9.0F), cursorX, textY, 9.0F, dimmed(theme.text(), alpha));
      textY += 10.5F;
      float subWidth = textWidth;
      if (!idle && !track.titleOnly() && this.elapsed.get()) {
         String time = timeText(track, position);
         float timeWidth = SkijaRenderer.textWidth(time, 7.0F);
         SkijaRenderer.text(time, this.designW - 8.0F - timeWidth, textY, 7.0F, dimmed(theme.dim(), alpha));
         subWidth = textWidth - (timeWidth + 4.0F);
      }

      SkijaRenderer.text(clip(idle ? "" : track.artist(), subWidth, 7.0F), cursorX, textY, 7.0F, dimmed(theme.dim(), alpha));
      if (!this.lyricMode.is("Off") && !idle && !track.titleOnly()) {
         int around = (int)((float)this.context.get());
         float blockWidth = this.designW - 16.0F;
         float lyricY = 8.0F + header + 5.0F;
         List<Line> lines = Lyrics.lines();
         int active = lines.isEmpty() ? -1 : Lyrics.activeIndex(position);
         float interlude = this.interludeProgress(active, position, (int)(track.length() / 1000L));

         for (int relative = -around; relative <= around; relative++) {
            int index = active + relative;
            boolean current = relative == 0;
            float rowFont = current ? 9.0F : 7.0F;
            if (current && interlude >= 0.0F) {
               this.drawInterlude(8.0F, lyricY, rowFont, theme, alpha, interlude);
            } else if (index >= 0 && index < lines.size() && !((Line)lines.get(index)).isBlank()) {
               this.drawLyric((Line)lines.get(index), rowFont, 8.0F, lyricY, blockWidth, theme, alpha, current, position);
            } else if (current) {
               this.drawPlaceholder(track, 8.0F, lyricY, blockWidth, theme, alpha);
            }

            lyricY += rowFont + (current ? this.adlibRowHeight() : 0.0F) + 1.5F;
         }

         if (this.progress.get()) {
            this.drawProgress(track, position, 8.0F, this.designH - 8.0F - 2.0F, blockWidth, theme, alpha);
         }
      } else {
         if (this.progress.get()) {
            this.drawProgress(track, position, 8.0F, this.designH - 8.0F - 2.0F, this.designW - 16.0F, theme, alpha);
         }
      }
   }

   private void drawLyricRow(Track track, int position, float x, float y, float maxWidth, Theme theme, float alpha) {
      if (!this.lyricMode.is("Off") && !track.titleOnly()) {
         List<Line> lines = Lyrics.lines();
         int active = lines.isEmpty() ? -1 : Lyrics.activeIndex(position);
         float interlude = this.interludeProgress(active, position, (int)(track.length() / 1000L));
         if (interlude >= 0.0F) {
            this.drawInterlude(x, y, 9.0F, theme, alpha, interlude);
         } else if (active >= 0 && active < lines.size() && !((Line)lines.get(active)).isBlank()) {
            this.drawLyric((Line)lines.get(active), 9.0F, x, y, maxWidth, theme, alpha, true, position);
         } else {
            this.drawPlaceholder(track, x, y, maxWidth, theme, alpha);
         }
      } else {
         this.drawPlaceholder(track, x, y, maxWidth, theme, alpha);
      }
   }

   private void drawLyric(Line line, float font, float x, float y, float maxWidth, Theme theme, float alpha, boolean active, int position) {
      if (!line.isBlank()) {
         if (active && this.adlibs.get() && line.hasAdlib()) {
            this.drawWordRow(line, 1, line.mainText, font, x, y, maxWidth, theme, alpha, true, position);
            this.drawWordRow(line, 2, line.adlibText, 7.0F, x, y + font + 2.0F, maxWidth, theme, alpha, true, position);
         } else {
            this.drawWordRow(line, 0, line.text, font, x, y, maxWidth, theme, alpha, active, position);
         }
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
   private void drawWordRow(
      Line line, int which, String rowText, float font, float x, float y, float maxWidth, Theme theme, float alpha, boolean active, int position
   ) {
      if (!rowText.isEmpty()) {
         boolean perWord = active && this.lyricMode.is("Per Word") && !line.words.isEmpty();
         float rowWidth = SkijaRenderer.textWidth(rowText, font);
         float squeeze = rowWidth > maxWidth ? Math.max(maxWidth / rowWidth, 0.55F) : 1.0F;
         if (squeeze < 1.0F) {
            SkijaRenderer.save();
            SkijaRenderer.translate(x, y);
            SkijaRenderer.scale(squeeze, squeeze);
            SkijaRenderer.translate(-x, -y);
         }

         float available = maxWidth / squeeze;
         if (!perWord) {
            int colour = active ? theme.accent() : theme.dim();
            SkijaRenderer.text(clip(rowText, available, font), x, y, font, dimmed(colour, alpha));
         } else {
            float cursor = x;
            float space = SkijaRenderer.textWidth(" ", font);

            for (Word word : line.words) {
               if (which == 0 || word.adlib == (which == 2)) {
                  float wordWidth = SkijaRenderer.textWidth(word.text, font);
                  if (cursor + wordWidth > x + available) {
                     break;
                  }

                  int colour;
                  if (position >= word.endMs) {
                     colour = theme.accent();
                  } else if (position <= word.startMs) {
                     colour = theme.dim();
                  } else {
                     float raw = (float)(position - word.startMs) / (word.endMs - word.startMs);
                     colour = mix(theme.dim(), theme.accent(), raw * raw * (3.0F - 2.0F * raw));
                     this.moving = true;
                  }

                  SkijaRenderer.text(word.text, cursor, y, font, dimmed(colour, alpha));
                  cursor += wordWidth + space;
               }
            }
         }

         if (squeeze < 1.0F) {
            SkijaRenderer.restore();
         }
      }
   }

   private float interludeProgress(int active, int position, int durationMs) {
      List<Line> lines = Lyrics.lines();
      if (!lines.isEmpty() && active < lines.size()) {
         int from;
         int to;
         if (active < 0) {
            from = 0;
            to = ((Line)lines.get(0)).startMs;
         } else {
            Line line = (Line)lines.get(active);
            from = line.isBlank() ? line.startMs : line.sungUntilMs;
            to = active + 1 < lines.size() ? ((Line)lines.get(active + 1)).startMs : durationMs;
         }

         return position >= from && to - from >= 2500 ? clamp01((float)(position - from) / (to - from)) : -1.0F;
      } else {
         return -1.0F;
      }
   }

   private void drawInterlude(float x, float y, float rowFont, Theme theme, float alpha, float progress) {
      float radius = Math.max(rowFont * 0.16F, 1.2F);
      float step = radius * 2.0F + 3.0F;
      float centreY = y + rowFont / 2.0F;
      double travel = System.currentTimeMillis() % 1600L / 1600.0 * 4.0;
      this.moving = true;

      for (int i = 0; i < 3; i++) {
         float fill = progress < 0.0F ? Math.max(0.0F, 1.0F - Math.abs((float)travel - i)) : clamp01((progress - i / 3.0F) * 3.0F);
         float size = radius * (0.7F + 0.3F * fill);
         int colour = dimmed(mix(theme.dim(), theme.accent(), fill), alpha * (0.4F + 0.6F * fill));
         SkijaRenderer.circle(x + i * step + radius, centreY, size, colour);
      }
   }

   private void drawPlaceholder(Track track, float x, float y, float maxWidth, Theme theme, float alpha) {
      boolean untimed = track != null && track.titleOnly();
      if (!untimed && Lyrics.state() == State.LOADING) {
         SkijaRenderer.text(clip("Searching for lyrics", maxWidth, 9.0F), x, y, 9.0F, dimmed(theme.dim(), alpha));
      } else {
         boolean wordless = this.lyricMode.is("Off") || untimed || Lyrics.state() == State.MISSING;
         String album = track == null ? "" : track.album();
         if (wordless && album != null && !album.isBlank()) {
            SkijaRenderer.text(clip(album, maxWidth, 9.0F), x, y, 9.0F, dimmed(theme.dim(), alpha));
         } else {
            this.drawInterlude(x, y, 9.0F, theme, alpha, wordless ? -1.0F : 0.0F);
         }
      }
   }

   private void drawArt(Track track, float x, float y, float size, Theme theme, float alpha) {
      float radius = Math.max(Math.min(theme.radius() - 3.0F, 6.0F), 2.0F);
      if (track != null && track.art() != null) {
         SkijaRenderer.imageRect(track.art(), 0.0F, 0.0F, track.art().getWidth(), track.art().getHeight(), x, y, size, size, radius);
         SkijaRenderer.hollowRect(x, y, size, size, 1.0F, dimmed(620756991, alpha), radius);
      } else {
         SkijaRenderer.rect(x, y, size, size, dimmed(-15329249, alpha), radius);
         SkijaRenderer.hollowRect(x, y, size, size, 1.0F, dimmed(452984831, alpha), radius);
         float cx = x + size * 0.5F;
         float cy = y + size * 0.5F;
         SkijaRenderer.circle(cx, cy, size * 0.28F, dimmed(-16052974, alpha));
         SkijaRenderer.circle(cx, cy, size * 0.17F, dimmed(theme.accent(), alpha * 0.75F));
         SkijaRenderer.circle(cx, cy, size * 0.045F, dimmed(-16052974, alpha));
      }
   }

   private void drawProgress(Track track, int position, float x, float y, float barWidth, Theme theme, float alpha) {
      SkijaRenderer.rect(x, y, barWidth, 2.0F, dimmed(620756991, alpha), 1.0F);
      long duration = track == null ? 0L : track.length() / 1000L;
      if (duration > 0L) {
         float played = clamp01(position / (float)duration) * barWidth;
         if (!(played < 2.0F)) {
            SkijaRenderer.rect(x, y, played, 2.0F, dimmed(theme.accent(), alpha), 1.0F);
            SkijaRenderer.circle(x + played, y + 1.0F, 3.6F, dimmed(theme.accent(), alpha * 0.25F));
            SkijaRenderer.circle(x + played, y + 1.0F, 1.8F, dimmed(theme.text(), alpha));
         }
      }
   }

   private void layoutControls() {
      this.rowLocalW = 47.0F;
      this.rowLocalH = 14.0F;
      this.rowLocalX = (this.designW - this.rowLocalW) * 0.5F;
      this.rowLocalY = this.designH + 3.0F;
   }

   private void handlePointer(Minecraft mc, float delta) {
      if (this.controls.get() && mc.screen != null && !(mc.screen instanceof HudEditorScreen)) {
         float factor = this.scaleFactor();
         float localX = ((float)mc.mouseHandler.getScaledXPos(mc.getWindow()) - this.x()) / factor;
         float localY = ((float)mc.mouseHandler.getScaledYPos(mc.getWindow()) - this.y()) / factor;
         boolean onCard = localX >= 0.0F && localX <= this.designW && localY >= 0.0F && localY <= this.designH;
         boolean onRow = this.controlSlide > 0.01F
            && localX >= this.rowLocalX - 4.0F
            && localX <= this.rowLocalX + this.rowLocalW + 4.0F
            && localY >= this.designH
            && localY <= this.rowLocalY + this.rowLocalH;
         this.hovering = onCard || onRow;
         boolean held = GLFW.glfwGetMouseButton(mc.getWindow().handle(), 0) == 1;
         if (held && !this.wasHeld && onRow && this.controlSlide > 0.5F) {
            float middle = this.rowLocalX + this.rowLocalW * 0.5F;

            for (int i = 0; i < 3; i++) {
               float centre = middle + (i - 1) * 13.0F;
               if (!(Math.abs(localX - centre) > 7.0F)) {
                  if (i == 0) {
                     Spotify.previous();
                  } else if (i == 1) {
                     Spotify.toggle();
                  } else {
                     Spotify.next();
                  }
                  break;
               }
            }
         }

         this.wasHeld = held;
      } else {
         this.hovering = false;
         this.wasHeld = false;
      }

      this.controlSlide = this.controlSlide + ((this.hovering ? 1.0F : 0.0F) - this.controlSlide) * (1.0F - (float)Math.exp(-16.0F * delta));
      this.controlSlide = Math.max(0.0F, Math.min(1.0F, this.controlSlide));
      if (this.hovering ? this.controlSlide < 0.99F : this.controlSlide > 0.01F) {
         this.moving = true;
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
   private void drawControls(float alpha, Theme theme) {
      float middle = this.rowLocalX + this.rowLocalW * 0.5F;
      float centreY = this.rowLocalY + this.rowLocalH * 0.5F;
      float slide = (1.0F - this.controlSlide) * this.rowLocalH;
      SkijaRenderer.pushScissor(
         this.rowLocalX - this.rowLocalH, this.designH, this.rowLocalW + this.rowLocalH * 2.0F, this.rowLocalY + this.rowLocalH * 2.0F - this.designH
      );
      SkijaRenderer.save();
      SkijaRenderer.translate(0.0F, -slide);
      SkijaRenderer.rect(this.rowLocalX, this.rowLocalY, this.rowLocalW, this.rowLocalH, dimmed(theme.bottom(), alpha), this.rowLocalH * 0.5F);
      SkijaRenderer.hollowRect(
         this.rowLocalX, this.rowLocalY, this.rowLocalW, this.rowLocalH, 1.0F, dimmed(theme.accent(), alpha * 0.22F), this.rowLocalH * 0.5F
      );
      int colour = dimmed(theme.text(), alpha);
      Track track = Spotify.track();
      boolean playing = track != null && track.playing();
      float half = 3.5F;

      for (int i = 0; i < 3; i++) {
         float centre = middle + (i - 1) * 13.0F;
         if (i == 1) {
            if (playing) {
               float bar = half * 0.45F;
               SkijaRenderer.rect(centre - bar * 1.6F, centreY - half, bar, half * 2.0F, colour, bar * 0.5F);
               SkijaRenderer.rect(centre + bar * 0.6F, centreY - half, bar, half * 2.0F, colour, bar * 0.5F);
            } else {
               SkijaRenderer.polygon(
                  new float[]{centre - half * 0.6F, centreY - half, centre + half * 0.9F, centreY, centre - half * 0.6F, centreY + half}, colour
               );
            }
         } else {
            float tip = centre + (i == 0 ? -1.0F : 1.0F) * half * 0.85F;
            float flat = centre + (i == 0 ? 1.0F : -1.0F) * half * 0.85F;
            SkijaRenderer.polygon(new float[]{flat, centreY - half, tip, centreY, flat, centreY + half}, colour);
         }
      }

      SkijaRenderer.restore();
      SkijaRenderer.popScissor();
   }

   private static String idleText() {
      String missing = Spotify.error();
      if (missing != null) {
         return "Install " + missing;
      } else {
         return Spotify.available() ? "Nothing playing" : "Media bridge unavailable";
      }
   }

   private static String timeText(Track track, int position) {
      long length = track.length() / 1000L;
      return length > 0L ? format(position) + " / " + format((int)length) : format(position);
   }

   private static String format(int milliseconds) {
      int seconds = Math.max(milliseconds, 0) / 1000;
      return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
   }

   private static String clip(String text, float room, float font) {
      if (text != null && !text.isEmpty() && !(room <= 0.0F)) {
         if (SkijaRenderer.textWidth(text, font) <= room) {
            return text;
         } else {
            String cut = text;

            while (!cut.isEmpty() && SkijaRenderer.textWidth(cut + "…", font) > room) {
               cut = cut.substring(0, cut.length() - 1);
            }

            return cut.isEmpty() ? "" : cut.trim() + "…";
         }
      } else {
         return "";
      }
   }

   private static int mix(int from, int to, float t) {
      t = clamp01(t);
      int a = (int)((from >>> 24 & 0xFF) + ((to >>> 24 & 0xFF) - (from >>> 24 & 0xFF)) * t);
      int r = (int)((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * t);
      int g = (int)((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * t);
      int b = (int)((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
      return a << 24 | r << 16 | g << 8 | b;
   }

   private static float clamp01(float value) {
      return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
   }

   private static int dimmed(int argb, float alpha) {
      int a = Math.round((argb >>> 24 & 0xFF) * clamp01(alpha));
      return argb & 16777215 | a << 24;
   }

   private static float ease(float t) {
      float shifted = 1.0F - clamp01(t);
      return 1.0F - shifted * shifted * shifted;
   }
}
