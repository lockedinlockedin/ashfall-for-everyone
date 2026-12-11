package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.PostProcessingEvent$Type;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.modules.misc.PrivacyModule;
import com.notmeower.client.impl.modules.misc.PrivacyModule$SpoofedLine;
import com.notmeower.client.impl.modules.render.ScoreboardModule.Run;
import com.notmeower.client.impl.utils.TextHider;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.hand.PanelPass;
import com.notmeower.client.render.post.PostProcessing;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.StringDecomposer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.lwjgl.glfw.GLFW;

public class ScoreboardModule extends Module {
   private static final int MAX_LINES = 15;
   private static final float PAD_X = 5.0F;
   private static final float PAD_Y = 4.0F;
   private static final float FONT = 8.0F;
   private static final float TITLE_GAP = 3.0F;
   private static ScoreboardModule instance;
   private static boolean hudReplaced;
   private final NumberSetting size = this.register(new NumberSetting("Size", 1.4, 0.5, 3.0, 0.05).describe("How large the sidebar text is."));
   private final NumberSetting spacing = this.register(
      new NumberSetting("Text Spacing", 1.0, -4.0, 10.0, 0.5).describe("The gap between one line and the next.")
   );
   private final NumberSetting radius = this.register(new NumberSetting("Radius", 4.0, 0.0, 16.0, 0.5).describe("How rounded the panel's corners are."));
   private final NumberSetting anchorX = this.register(
      new NumberSetting("Anchor X", 1.0, 0.0, 1.0, 1.0E-4).describe("Where the panel sits left to right. You can also drag it with chat open.")
   );
   private final NumberSetting anchorY = this.register(
      new NumberSetting("Anchor Y", 0.5, 0.0, 1.0, 1.0E-4).describe("Where the panel sits top to bottom. You can also drag it with chat open.")
   );
   private final BooleanSetting branding = this.register(new BooleanSetting("Branding", true).describe("Adds your own custom line at the top of the sidebar."));
   private final StringSetting brandingText = this.register(new StringSetting("Branding Text", "AshFall").describe("What that line says."));
   private final RgbSetting brandingColour = this.register(new RgbSetting("Branding Colour", -3568641).describe("The colour of that line."));
   private final BooleanSetting hideLobbyId = this.register(
      new BooleanSetting("Hide Lobby ID", true).describe("Hides the server ID line so screenshots don't show your lobby.")
   );
   private final ModeSetting backgroundStyle = this.register(
      new ModeSetting("Background Style", "Procedural", "Solid", "Procedural").describe("Solid is a flat colour, Procedural is a moving pattern.")
   );
   private final ModeSetting backgroundPreset = this.register(
      new ModeSetting("Background Preset", "Sakura", PanelPass.PRESETS).describe("Which moving pattern is used.")
   );
   private final NumberSetting backgroundStrength = this.register(
      new NumberSetting("Background Strength", 1.4, 0.2, 2.0, 0.05, "x").describe("How bright the pattern is.")
   );
   private final RgbSetting background = this.register(new RgbSetting("Background", 3147519).describe("The panel's colour."));
   private final BooleanSetting blur = this.register(new BooleanSetting("Blur", true).describe("Blurs the game behind the panel."));
   private final BooleanSetting shadow = this.register(new BooleanSetting("Shadow", true).describe("Adds a soft shadow around the panel."));
   private final NumberSetting shadowStrength = this.register(
      new NumberSetting("Shadow Strength", 100.0, 10.0, 200.0, 5.0, "%").describe("How dark the shadow is.")
   );
   private int brandedRow = -1;
   private static final float SHADOW_BLUR = 5.0F;
   private static final float SHADOW_SPREAD = 1.5F;
   private static final float SNAP = 12.0F;
   private static final float GRAB_SLACK = 2.0F;
   private boolean dragging;
   private boolean wasHeld;
   private float grabX;
   private float grabY;
   private boolean plateDrawn;
   private float plateX;
   private float plateY;
   private float plateW;
   private float plateH;
   private static final Pattern LOBBY_ID = Pattern.compile("^(\\s*\\d{1,2}/\\d{1,2}/\\d{2,4})\\s+\\S+\\s*$");
   private List<Run> builtHeading = List.of();
   private List<List<Run>> builtLines = List.of();
   private int builtTick = Integer.MIN_VALUE;
   private boolean builtHideLobbyId;
   private boolean builtBranding;
   private String builtBrandingText = "";
   private int builtBrandingColour;
   private static final Pattern ADDRESS = Pattern.compile(
      "(?i)^(?:https?://)?(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,}/?$|^(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d{1,5})?$"
   );

   private static int strengthened(int argb, float factor) {
      int alpha = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, factor));
      return argb & 16777215 | Math.min(255, alpha) << 24;
   }

   public ScoreboardModule() {
      super("Scoreboard", "Custom side scoreboard", Category.RENDER, -1, false, true);
      instance = this;
      this.anchorX.visibleWhen(() -> false);
      this.anchorY.visibleWhen(() -> false);
      this.shadowStrength.visibleWhen(this.shadow::get).revealedBy(this.shadow);
      this.brandingText.visibleWhen(this.branding::get).revealedBy(this.branding);
      this.brandingColour.visibleWhen(this.branding::get).revealedBy(this.branding);
      if (!hudReplaced) {
         hudReplaced = true;
         HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, original -> (graphics, deltaTracker) -> {
            if (instance == null || !instance.isEnabled()) {
               original.extractRenderState(graphics, deltaTracker);
            }
         });
      }
   }

   @EventHandler
   public void onPostProcessing(PostProcessingEvent event) {
      if (this.plateDrawn && this.blur.get()) {
         if (event.type == PostProcessingEvent$Type.BLUR) {
            PostProcessing.maskRect(this.plateX, this.plateY, this.plateW, this.plateH, (float)this.radius.get() * (float)this.size.get());
         }
      }
   }

   @EventHandler
   public void onRender2D(Render2DEvent event) {
      this.drawScoreboard(event);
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
   private void drawScoreboard(Render2DEvent event) {
      this.plateDrawn = false;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && !mc.options.hideGui) {
         Scoreboard scoreboard = mc.level.getScoreboard();
         Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
         if (objective != null) {
            float s = (float)this.size.get();
            float font = 8.0F * s;
            float padX = 5.0F * s;
            float padY = 4.0F * s;
            float lineH = font + (float)this.spacing.get() * s;
            float corner = (float)this.radius.get() * s;
            if (this.build(mc, scoreboard, objective)) {
               List<Run> heading = this.builtHeading;
               List<List<Run>> lines = this.builtLines;
               float widest = width(heading, font);

               for (List<Run> line : lines) {
                  widest = Math.max(widest, width(line, font));
               }

               float titleH = font + 3.0F * s;
               float boxW = widest + padX * 2.0F;
               float boxH = titleH + lines.size() * lineH + padY * 2.0F;
               float screenW = mc.getWindow().getGuiScaledWidth();
               float screenH = mc.getWindow().getGuiScaledHeight();
               this.handleDrag(mc, screenW, screenH, boxW, boxH);
               float x = this.placedX(screenW, boxW);
               float y = this.placedY(screenH, boxH);
               this.plateX = x;
               this.plateY = y;
               this.plateW = boxW;
               this.plateH = boxH;
               this.plateDrawn = true;
               if (this.shadow.get()) {
                  SkijaRenderer.borderShadow(x, y, boxW, boxH, 5.0F * s, 1.5F * s, corner, strengthened(2097152000, (float)(this.shadowStrength.get() / 100.0)));
               }

               if (this.backgroundStyle.is("Procedural")) {
                  PanelPass.queue(x, y, boxW, boxH, corner, this.backgroundPreset.index(), 1.4F, (float)this.backgroundStrength.get(), 0.5F, 1.0F);
                  SkijaRenderer.rect(x, y, boxW, boxH, scrimmed(this.background.argb()), corner);
               } else {
                  SkijaRenderer.rect(x, y, boxW, boxH, this.background.argb(), corner);
               }

               float headingW = width(heading, font);
               int branded = this.brandedRow;
               SkijaRenderer.save();
               SkijaRenderer.translate(x, y);

               try {
                  SkijaRenderer.retained("scoreboard-text", List.of(heading, lines, branded, font, lineH, padX, padY, boxW, boxH, s), boxW, boxH, () -> {
                     draw(heading, (boxW - headingW) * 0.5F, padY, font);
                     float textY = padY + (font + 3.0F * s);

                     for (int i = 0; i < lines.size(); i++) {
                        List<Run> line = (List<Run>)lines.get(i);
                        float lineX = i == branded ? (boxW - width(line, font)) * 0.5F : padX;
                        draw(line, lineX, textY, font);
                        textY += lineH;
                     }

                     return null;
                  });
               } finally {
                  SkijaRenderer.restore();
               }
            }
         }
      }
   }

   private static int scrimmed(int argb) {
      int alpha = argb >>> 24 & 0xFF;
      return argb & 16777215 | alpha / 2 << 24;
   }

   private static float room(float screen, float box) {
      return Math.max(0.0F, screen - box);
   }

   private float placedX(float screenW, float boxW) {
      return (float)this.anchorX.get() * room(screenW, boxW);
   }

   private float placedY(float screenH, float boxH) {
      return (float)this.anchorY.get() * room(screenH, boxH);
   }

   private void handleDrag(Minecraft mc, float screenW, float screenH, float boxW, float boxH) {
      if (!(mc.screen instanceof ChatScreen)) {
         this.dragging = false;
         this.wasHeld = false;
      } else {
         long handle = mc.getWindow().handle();
         boolean held = GLFW.glfwGetMouseButton(handle, 0) == 1;
         float mouseX = (float)mc.mouseHandler.getScaledXPos(mc.getWindow());
         float mouseY = (float)mc.mouseHandler.getScaledYPos(mc.getWindow());
         if (held && !this.dragging && !this.wasHeld) {
            float x = this.placedX(screenW, boxW);
            float y = this.placedY(screenH, boxH);
            if (mouseX >= x - 2.0F && mouseX <= x + boxW + 2.0F && mouseY >= y - 2.0F && mouseY <= y + boxH + 2.0F) {
               this.dragging = true;
               this.grabX = mouseX - x;
               this.grabY = mouseY - y;
            }
         }

         if (this.dragging) {
            float freeX = room(screenW, boxW);
            float freeY = room(screenH, boxH);
            float x = Math.max(0.0F, Math.min(freeX, mouseX - this.grabX));
            float y = Math.max(0.0F, Math.min(freeY, mouseY - this.grabY));
            boolean settling = !held;
            double fx = freeX <= 0.0F ? 0.0 : x / freeX;
            double fy = freeY <= 0.0F ? 0.0 : y / freeY;
            if (settling) {
               if (x >= freeX - 12.0F) {
                  fx = 1.0;
               } else if (x <= 12.0F) {
                  fx = 0.0;
               }

               if (y >= freeY - 12.0F) {
                  fy = 1.0;
               } else if (y <= 12.0F) {
                  fy = 0.0;
               }
            }

            this.anchorX.setSilently(fx);
            this.anchorY.setSilently(fy);
            if (settling) {
               this.dragging = false;
               this.anchorX.set(fx);
               this.anchorY.set(fy);
            }
         }

         this.wasHeld = held;
      }
   }

   private static List<Run> withoutLobbyId(List<Run> runs) {
      StringBuilder raw = new StringBuilder();

      for (Run run : runs) {
         raw.append(run.text());
      }

      Matcher matcher = LOBBY_ID.matcher(raw);
      return !matcher.matches() ? runs : truncate(runs, matcher.end(1));
   }

   private static List<Run> truncate(List<Run> runs, int keep) {
      List<Run> kept = new ArrayList();
      int taken = 0;

      for (Run run : runs) {
         if (taken >= keep) {
            break;
         }

         int room = keep - taken;
         String text = run.text();
         kept.add(room >= text.length() ? run : new Run(text.substring(0, room), run.colour(), run.bold()));
         taken += text.length();
      }

      return kept;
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
   private boolean build(Minecraft mc, Scoreboard scoreboard, Objective objective) {
      int tick = mc.gui.getGuiTicks();
      if (tick == this.builtTick
         && this.builtHideLobbyId == this.hideLobbyId.get()
         && this.builtBranding == this.branding.get()
         && this.builtBrandingText.equals(this.brandingText.get())
         && this.builtBrandingColour == this.brandingColour.argb()) {
         return !this.builtLines.isEmpty();
      } else {
         this.builtTick = tick;
         this.builtHideLobbyId = this.hideLobbyId.get();
         this.builtBranding = this.branding.get();
         this.builtBrandingText = this.brandingText.get();
         this.builtBrandingColour = this.brandingColour.argb();
         List<PlayerScoreEntry> entries = entries(scoreboard, objective);
         if (entries.isEmpty()) {
            this.builtHeading = List.of();
            this.builtLines = List.of();
            this.brandedRow = -1;
            return false;
         } else {
            this.builtHeading = runs(objective.getDisplayName());
            List<List<Run>> lines = new ArrayList(entries.size());
            boolean branded = false;
            boolean spoofing = PrivacyModule.spoofingSidebar();

            for (PlayerScoreEntry entry : entries) {
               PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
               List<Run> line = runs(PlayerTeam.formatNameForTeam(team, entry.ownerName()));
               if (this.builtHideLobbyId) {
                  line = withoutLobbyId(withoutServerId(line));
               }

               if (spoofing) {
                  line = spoofed(line);
               }

               if (this.builtBranding && !branded && isServerAddress(plain(line))) {
                  line = List.of(new Run(this.builtBrandingText, this.builtBrandingColour, true));
                  branded = true;
                  this.brandedRow = lines.size();
               }

               lines.add(line);
            }

            if (!branded) {
               this.brandedRow = -1;
            }

            this.builtLines = lines;
            return true;
         }
      }
   }

   private static List<PlayerScoreEntry> entries(Scoreboard scoreboard, Objective objective) {
      return scoreboard.listPlayerScores(objective)
         .stream()
         .filter(entry -> !entry.isHidden())
         .sorted(Comparator.comparing(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String::compareToIgnoreCase))
         .limit(15L)
         .toList();
   }

   private static List<Run> runs(Component component) {
      List<Run> runs = new ArrayList();
      StringBuilder current = new StringBuilder();
      int[] open = new int[]{-1, 0};
      StringDecomposer.iterateFormatted(component, Style.EMPTY, (position, style, codePoint) -> {
         TextColor colour = style.getColor();
         int argb = colour != null ? 0xFF000000 | colour.getValue() : -1;
         int bold = style.isBold() ? 1 : 0;
         if (argb != open[0] || bold != open[1]) {
            if (current.length() > 0) {
               runs.add(new Run(current.toString(), open[0], open[1] == 1));
            }

            current.setLength(0);
            open[0] = argb;
            open[1] = bold;
         }

         current.appendCodePoint(codePoint);
         return true;
      });
      if (current.length() > 0) {
         runs.add(new Run(current.toString(), open[0], open[1] == 1));
      }

      for (int i = 0; i < runs.size(); i++) {
         Run run = (Run)runs.get(i);
         runs.set(i, new Run(TextHider.rewrite(run.text()), run.colour(), run.bold()));
      }

      return runs;
   }

   private static List<Run> withoutServerId(List<Run> runs) {
      List<Run> hidden = new ArrayList(runs.size());

      for (Run run : runs) {
         hidden.add(new Run(PrivacyModule.serverIdRemove(run.text()), run.colour(), run.bold()));
      }

      return hidden;
   }

   private static List<Run> spoofed(List<Run> line) {
      if (line.isEmpty()) {
         return line;
      } else {
         PrivacyModule$SpoofedLine spoof = PrivacyModule.spoofLine(plain(line));
         if (spoof == null) {
            return line;
         } else {
            Run label = (Run)line.getFirst();
            Run amount = label;

            for (Run run : line) {
               if (run.text().chars().anyMatch(Character::isDigit)) {
                  amount = run;
                  break;
               }
            }

            return List.of(new Run(spoof.label(), label.colour(), label.bold()), new Run(spoof.amount(), amount.colour(), amount.bold()));
         }
      }
   }

   private static String plain(List<Run> runs) {
      StringBuilder text = new StringBuilder();

      for (Run run : runs) {
         text.append(run.text());
      }

      return text.toString().trim();
   }

   private static boolean isServerAddress(String text) {
      return !text.isEmpty() && text.length() <= 60 ? ADDRESS.matcher(text).matches() : false;
   }

   private static float width(List<Run> runs, float font) {
      float total = 0.0F;

      for (Run run : runs) {
         total += run.bold() ? SkijaRenderer.textWidthBold(run.text(), font) : SkijaRenderer.textWidth(run.text(), font);
      }

      return total;
   }

   private static void draw(List<Run> runs, float x, float y, float font) {
      float cx = x;

      for (Run run : runs) {
         if (run.bold()) {
            SkijaRenderer.textBold(run.text(), cx, y, font, run.colour());
            cx += SkijaRenderer.textWidthBold(run.text(), font);
         } else {
            SkijaRenderer.text(run.text(), cx, y, font, run.colour());
            cx += SkijaRenderer.textWidth(run.text(), font);
         }
      }
   }
}
