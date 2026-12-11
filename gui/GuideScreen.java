package com.notmeower.client.gui;

import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.gui.ashfall.Ease;
import com.notmeower.client.gui.ashfall.GuiLayout;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.gui.ashfall.Motion;
import com.notmeower.client.gui.ashfall.Motions;
import com.notmeower.client.gui.ashfall.Particles;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.impl.utils.ClientIdentity;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import com.notmeower.client.render.ui.menu.MenuBackdrop;
import com.notmeower.client.render.ui.menu.MenuLayout;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
public final class GuideScreen extends SkijaScreen {
   private static final Map<String, Set<String>> EXPANDED_BY_GUIDE = new HashMap();
   private static final int STAGGER_CARDS = 5;
   private static final float STAGGER_MS = 50.0F;
   private static final float ENTER_MS = 230.0F;
   private static final int MAX_LINES = 6;
   private final String kicker;
   private final String heading;
   private final String subtitle;
   private final List<Guide$Topic> topics;
   private final Function<Guide$Topic, String> chatForm;
   private final Screen parent;
   private final Motions motions = new Motions();
   private final Particles particles = new Particles();
   private GuiLayout layout = GuiLayout.of(1920.0F, 1080.0F, 100.0);
   private AshTheme theme = AshTheme.ASH;
   private int topic;
   private boolean restartEnter = true;
   private float scrollTarget;
   private float scroll;
   private float contentHeight;
   private float lift;
   private float railScroll;
   private float railContentHeight;
   private float topicH;
   private float blurbSize;
   private float blurbLine;
   private int[] blurbLines = new int[0];
   private float[] topicY = new float[0];
   private float railTop;
   private float railViewH;
   private float printY;
   private float backY;
   private boolean printShown;
   private float paneX;
   private float paneY;
   private float paneW;
   private float paneH;
   private float[] cardY = new float[0];
   private float[] cardH = new float[0];
   private float[] videoY = new float[0];
   private final Set<String> expanded;

   public GuideScreen(String kicker, String heading, String subtitle, List<Guide$Topic> topics, Function<Guide$Topic, String> chatForm) {
      this(kicker, heading, subtitle, topics, chatForm, null);
   }

   public GuideScreen(String kicker, String heading, String subtitle, List<Guide$Topic> topics, Function<Guide$Topic, String> chatForm, Screen parent) {
      super(heading);
      this.kicker = kicker;
      this.heading = heading;
      this.subtitle = subtitle;
      this.topics = topics;
      this.chatForm = chatForm;
      this.parent = parent;
      this.expanded = (Set<String>)EXPANDED_BY_GUIDE.computeIfAbsent(kicker + "\u0000" + heading, ignored -> new HashSet());
   }

   private Guide$Topic topic() {
      return (Guide$Topic)this.topics.get(Math.max(0, Math.min(this.topics.size() - 1, this.topic)));
   }

   private String entryKey(int index) {
      return this.topic().name() + "\u0000" + index;
   }

   public void added() {
      super.added();
      this.motions.clear();
      this.motions.resetClock();
      this.scroll = 0.0F;
      this.scrollTarget = 0.0F;
      this.railScroll = 0.0F;
      this.restartEnter = true;
   }

   public void onClose() {
      if (this.parent != null) {
         Minecraft.getInstance().setScreen(this.parent);
      } else {
         super.onClose();
      }
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
      if (ClickGuiModule.I != null && ClickGuiModule.I.backgroundBlur.get() && Minecraft.getInstance().level != null) {
         context.blurBeforeThisStratum();
      }
   }

   private void layout(float width, float height) {
      this.layout = GuiLayout.of(width, height, ClickGuiModule.I == null ? 100.0 : ClickGuiModule.I.scale.get());
      this.blurbSize = GuiLayout.text(this.layout.px(9.5F));
      this.blurbLine = this.blurbSize * 1.35F;
      if (this.blurbLines.length != this.topics.size()) {
         this.blurbLines = new int[this.topics.size()];
      }

      float blurbRoom = this.layout.railW - this.layout.railPadX * 2.0F - this.layout.catPadX * 2.0F;
      int longest = 1;

      for (int i = 0; i < this.topics.size(); i++) {
         this.blurbLines[i] = Math.max(1, GuiPaint.wrap(((Guide$Topic)this.topics.get(i)).blurb(), blurbRoom, this.blurbSize, 2).size());
         longest = Math.max(longest, this.blurbLines[i]);
      }

      this.topicH = this.layout.px(9.0F) + this.layout.catSize + this.layout.px(5.0F) + longest * this.blurbLine + this.layout.px(9.0F);
      this.backY = this.layout.panelBottom() - this.layout.railBottom - this.layout.catH;
      this.printShown = this.chatForm != null;
      this.printY = this.printShown ? this.backY - this.layout.catH - this.layout.px(2.0F) : this.backY;
      this.railTop = this.layout.panelY + this.layout.railTop + this.layout.brandH + this.layout.px(8.0F);
      this.railViewH = Math.max(0.0F, this.printY - this.layout.settingsSlotGap - this.layout.px(6.0F) - this.railTop);
      if (this.topicY.length != this.topics.size()) {
         this.topicY = new float[this.topics.size()];
      }

      float y = this.railTop;

      for (int i = 0; i < this.topics.size(); i++) {
         this.topicY[i] = y;
         y += this.topicH + this.layout.px(3.0F);
      }

      this.railContentHeight = Math.max(0.0F, y - this.railTop - this.layout.px(3.0F));
      this.railScroll = Math.max(0.0F, Math.min(Math.max(0.0F, this.railContentHeight - this.railViewH), this.railScroll));
      float subtitleRoom = this.layout.px(12.0F);
      this.paneX = this.layout.contentLeft();
      this.paneY = this.layout.contentTop() + subtitleRoom;
      this.paneW = this.layout.contentWidth();
      this.paneH = this.layout.contentHeight() - subtitleRoom;
      this.layoutCards();
   }

   private void layoutCards() {
      List<Guide$Entry> entries = this.topic().entries();
      if (this.cardY.length != entries.size()) {
         this.cardY = new float[entries.size()];
         this.cardH = new float[entries.size()];
         this.videoY = new float[entries.size()];
      }

      float inner = this.paneW - this.layout.px(15.0F) * 2.0F;
      float stepInner = inner - this.layout.px(13.0F);
      float bodyLine = this.layout.labelSize * 1.5F;
      float stepLine = this.layout.descSize * 1.5F;
      float y = 0.0F;

      for (int i = 0; i < entries.size(); i++) {
         Guide$Entry entry = (Guide$Entry)entries.get(i);
         this.cardY[i] = y;
         float used = this.layout.px(12.0F) + this.layout.nameSize + this.layout.px(7.0F);
         used += GuiPaint.wrap(RouteDispatch.retarget(entry.what()), inner, this.layout.labelSize, 6).size() * bodyLine;
         boolean detailsShown = this.expanded.contains(this.entryKey(i));
         if (detailsShown && !entry.how().isEmpty()) {
            used += this.layout.px(5.0F);

            for (String how : entry.how()) {
               used += GuiPaint.wrap(RouteDispatch.retarget(how), stepInner, this.layout.descSize, 6).size() * stepLine;
            }
         }

         if (detailsShown && entry.video() != null) {
            used += this.layout.px(6.0F);
            this.videoY[i] = used;
            used += stepLine;
         } else {
            this.videoY[i] = -1.0F;
         }

         this.cardH[i] = used + this.layout.px(12.0F);
         y += this.cardH[i] + this.layout.px(9.0F);
      }

      this.contentHeight = Math.max(0.0F, y - this.layout.px(9.0F));
      float max = Math.max(0.0F, this.contentHeight - this.paneH);
      this.scrollTarget = Math.max(0.0F, Math.min(max, this.scrollTarget));
      this.scroll = Math.max(0.0F, Math.min(max, this.scroll));
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float deltaTicks) {
      if (ClickGuiModule.I != null) {
         boolean reduced = ClickGuiModule.I.reducedMotion.get();
         float delta = this.motions.beginFrame(reduced);
         this.theme = AshTheme.byLabel(ClickGuiModule.I.theme.get());
         this.layout(this.width, this.height);
         Motion open = this.motions.of("guide:open", 0.0F);
         open.to(1.0F, this.motions.ms(520.0F));
         this.lift = (1.0F - open.get()) * this.layout.px(14.0F);
         Motion smooth = this.motions.of("guide:scroll", this.scrollTarget);
         smooth.to(this.scrollTarget, this.motions.ms(200.0F), Ease.SOFT);
         this.scroll = smooth.get();
         this.particles.advance(delta, this.theme.particles(), reduced);
         double hitY = mouseY - this.lift;
         if (Minecraft.getInstance().level == null) {
            MenuLayout ground = MenuLayout.of(this.width, this.height);
            MenuBackdrop.ground(ground);
            MenuBackdrop.veil(ground);
         }

         GuiPaint.rect(0.0F, 0.0F, this.width, this.height, this.theme.scrim());
         SkijaRenderer.globalAlpha(open.get());
         SkijaRenderer.save();
         SkijaRenderer.translate(0.0F, this.lift);
         this.particles.render(this.theme.particles(), 0.0F, 0.0F, this.layout.width, this.layout.height, this.layout.unit, 1.0F);
         SkijaRenderer.dropShadow(
            this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.px(28.0F), 1.0F, this.layout.panelRadius
         );
         GuiPaint.round(this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.panelRadius, this.theme.panel());
         SkijaRenderer.pushScissorRound(this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.panelRadius);
         SkijaRenderer.linearGradient(
            this.layout.workX,
            this.layout.panelY,
            this.layout.workW,
            this.layout.panelH,
            this.layout.workX,
            this.layout.panelY,
            this.layout.workX + this.layout.workW * 0.6F,
            this.layout.panelBottom(),
            new int[]{this.theme.workTop(), this.theme.workBottom()},
            null
         );
         this.particles.render(this.theme.particles(), this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.unit, 0.45F);
         this.renderRail(mouseX, hitY);
         this.renderHeading();
         this.renderPane(mouseX, hitY);
         SkijaRenderer.popScissor();
         GuiPaint.border(
            this.layout.panelX,
            this.layout.panelY,
            this.layout.panelW,
            this.layout.panelH,
            this.layout.panelRadius,
            Math.max(1.0F, this.layout.unit),
            this.theme.panelBorder()
         );
         SkijaRenderer.restore();
         SkijaRenderer.globalAlpha(1.0F);
      }
   }

   private void renderRail(double mouseX, double mouseY) {
      GuiPaint.rect(this.layout.railX, this.layout.panelY, this.layout.railW, this.layout.panelH, this.theme.rail());
      GuiPaint.hairlineV(this.layout.railX + this.layout.railW - this.layout.unit, this.layout.panelY, this.layout.panelH, this.theme.railDivider());
      float brandX = this.layout.railX + this.layout.railPadX + this.layout.brandPadX;
      float brandTop = this.layout.panelY + this.layout.railTop;
      float logoY = brandTop + (this.layout.brandH - this.layout.px(14.0F) - this.layout.logoSize) * 0.5F;
      GuiPaint.logo(brandX, logoY, this.layout.logoSize);
      GuiPaint.tracked(
         ClientIdentity.name().toUpperCase(Locale.ROOT),
         brandX + this.layout.logoSize + this.layout.brandGap,
         GuiPaint.centredY(logoY, this.layout.logoSize, this.layout.wordSize),
         this.layout.wordSize,
         -986639,
         this.layout.wordTracking
      );
      GuiPaint.hairline(
         this.layout.railX + this.layout.railPadX,
         brandTop + this.layout.brandH - this.layout.unit,
         this.layout.railW - this.layout.railPadX * 2.0F,
         this.theme.hairline()
      );
      float entryX = this.layout.railX + this.layout.railPadX;
      float entryW = this.layout.railW - this.layout.railPadX * 2.0F;
      SkijaRenderer.pushScissor(this.layout.railX, this.railTop, this.layout.railW, this.railViewH);
      Motion gliderY = this.motions.of("guide:glider", this.topicY[this.topic] - this.railScroll);
      gliderY.to(this.topicY[this.topic] - this.railScroll, this.motions.ms(400.0F));
      GuiPaint.round(entryX, gliderY.get(), entryW, this.topicH, this.layout.catRadius, this.theme.glider());
      GuiPaint.indicator(this.layout, this.theme, entryX - this.layout.px(6.0F), gliderY.get() + this.layout.px(11.0F), this.topicH - this.layout.px(22.0F));

      for (int i = 0; i < this.topics.size(); i++) {
         float y = this.topicY[i] - this.railScroll;
         if (!(y + this.topicH < this.railTop) && !(y > this.railTop + this.railViewH)) {
            boolean current = i == this.topic;
            boolean hovered = GuiPaint.inside(mouseX, mouseY, entryX, y, entryW, this.topicH);
            if (hovered && !current) {
               GuiPaint.round(entryX, y, entryW, this.topicH, this.layout.catRadius, this.theme.hoverWash());
            }

            float blockH = this.layout.catSize + this.layout.px(5.0F) + this.blurbLines[i] * this.blurbLine;
            float lineY = y + (this.topicH - blockH) * 0.5F;
            GuiPaint.text(
               GuiPaint.fit(((Guide$Topic)this.topics.get(i)).name(), entryW - this.layout.catPadX * 2.0F, this.layout.catSize),
               entryX + this.layout.catPadX,
               lineY,
               this.layout.catSize,
               current ? this.theme.textBright() : (hovered ? this.theme.textHover() : this.theme.textIdle())
            );
            lineY += this.layout.catSize + this.layout.px(5.0F);

            for (String line : GuiPaint.wrap(((Guide$Topic)this.topics.get(i)).blurb(), entryW - this.layout.catPadX * 2.0F, this.blurbSize, 2)) {
               GuiPaint.text(line, entryX + this.layout.catPadX, lineY, this.blurbSize, current ? this.theme.textMuted() : this.theme.textFaint());
               lineY += this.blurbLine;
            }
         }
      }

      SkijaRenderer.popScissor();
      GuiPaint.scrollThumb(
         this.layout.railX + this.layout.railW - this.layout.px(6.0F),
         this.railTop,
         this.layout.px(3.0F),
         this.railViewH,
         this.railContentHeight,
         this.railScroll,
         this.theme.accent(0.3F)
      );
      GuiPaint.hairline(entryX, this.printY - this.layout.settingsSlotGap, entryW, this.theme.hairline());
      if (this.printShown) {
         this.railAction(entryX, this.printY, entryW, "Print to chat", false, mouseX, mouseY);
      }

      this.railAction(entryX, this.backY, entryW, this.parent == null ? "Close" : "Back", true, mouseX, mouseY);
   }

   private void railAction(float x, float y, float w, String label, boolean accent, double mouseX, double mouseY) {
      boolean hovered = GuiPaint.inside(mouseX, mouseY, x, y, w, this.layout.catH);
      if (hovered) {
         GuiPaint.round(x, y, w, this.layout.catH, this.layout.catRadius, this.theme.hoverWash());
         GuiPaint.indicator(
            this.layout, this.theme, x - this.layout.px(6.0F), y + this.layout.indicatorInset, this.layout.catH - this.layout.indicatorInset * 2.0F
         );
      }

      GuiPaint.text(
         label,
         x + this.layout.catPadX,
         GuiPaint.centredY(y, this.layout.catH, this.layout.catSize),
         this.layout.catSize,
         hovered ? this.theme.textBright() : (accent ? this.theme.textHover() : this.theme.textIdle())
      );
   }

   private void renderHeading() {
      float top = this.layout.panelY + this.layout.workPadTop;
      GuiPaint.tracked(
         this.kicker.toUpperCase(Locale.ROOT), this.layout.contentLeft(), top, this.layout.kickerSize, this.theme.textMuted(), this.layout.kickerTracking
      );
      GuiPaint.text(
         this.heading, this.layout.contentLeft(), top + this.layout.kickerSize + this.layout.kickerGap, this.layout.titleSize, this.theme.textBright()
      );
      GuiPaint.text(
         this.subtitle,
         this.layout.contentLeft(),
         top + this.layout.kickerSize + this.layout.kickerGap + this.layout.titleSize + this.layout.px(7.0F),
         this.layout.descSize,
         this.theme.textFaint()
      );
   }

   private void renderPane(double mouseX, double mouseY) {
      List<Guide$Entry> entries = this.topic().entries();
      Motion entering = this.motions.of("guide:enter", 0.0F);
      if (this.restartEnter) {
         entering.snap(0.0F);
         this.restartEnter = false;
      }

      float enter = entering.to(1.0F, this.motions.ms(480.0F), Ease.SOFT).get();
      float clipTop = this.paneY - this.layout.px(6.0F);
      float clipHeight = this.layout.panelBottom() - this.layout.workPadBottom - clipTop;
      SkijaRenderer.pushScissor(this.paneX - this.layout.px(4.0F), clipTop, this.paneW + this.layout.px(8.0F), clipHeight);
      float inner = this.paneW - this.layout.px(15.0F) * 2.0F;
      float stepInner = inner - this.layout.px(13.0F);
      float bodyLine = this.layout.labelSize * 1.5F;
      float stepLine = this.layout.descSize * 1.5F;

      for (int i = 0; i < entries.size(); i++) {
         float y = this.paneY + this.cardY[i] - this.scroll;
         if (!(y + this.cardH[i] < clipTop) && !(y > clipTop + clipHeight)) {
            float in = reveal(enter, i);
            if (!(in <= 0.002F)) {
               Guide$Entry entry = (Guide$Entry)entries.get(i);
               float lifted = y + (1.0F - in) * this.layout.px(10.0F);
               SkijaRenderer.globalAlpha(in);
               GuiPaint.round(this.paneX, lifted, this.paneW, this.cardH[i], this.layout.rowRadius, this.theme.row());
               GuiPaint.border(this.paneX, lifted, this.paneW, this.cardH[i], this.layout.rowRadius, Math.max(1.0F, this.layout.unit), this.theme.rowBorder());
               float textX = this.paneX + this.layout.px(15.0F);
               float lineY = lifted + this.layout.px(12.0F);
               GuiPaint.text(RouteDispatch.retarget(entry.command()), textX, lineY, this.layout.nameSize, this.theme.accent());
               boolean expandable = !entry.how().isEmpty() || entry.video() != null;
               if (expandable) {
                  boolean folded = !this.expanded.contains(this.entryKey(i));
                  float arrowX = this.paneX + this.paneW - this.layout.px(17.0F);
                  float arrowY = lineY + this.layout.nameSize * 0.5F;
                  boolean hovered = GuiPaint.inside(mouseX, mouseY, this.paneX, lifted, this.paneW, this.cardH[i]);
                  GuiPaint.chevron(
                     arrowX,
                     arrowY,
                     this.layout.px(7.0F),
                     folded ? 0.0F : 180.0F,
                     Math.max(1.0F, this.layout.unit),
                     hovered ? this.theme.textBright() : this.theme.textMuted()
                  );
               }

               lineY += this.layout.nameSize + this.layout.px(7.0F);

               for (String line : GuiPaint.wrap(RouteDispatch.retarget(entry.what()), inner, this.layout.labelSize, 6)) {
                  GuiPaint.text(line, textX, lineY, this.layout.labelSize, this.theme.text());
                  lineY += bodyLine;
               }

               if (this.expanded.contains(this.entryKey(i)) && !entry.how().isEmpty()) {
                  lineY += this.layout.px(5.0F);

                  for (String how : entry.how()) {
                     boolean first = true;

                     for (String line : GuiPaint.wrap(RouteDispatch.retarget(how), stepInner, this.layout.descSize, 6)) {
                        if (first) {
                           GuiPaint.text("·", textX + this.layout.px(3.0F), lineY, this.layout.descSize, this.theme.textFaint());
                           first = false;
                        }

                        GuiPaint.text(line, textX + this.layout.px(13.0F), lineY, this.layout.descSize, this.theme.textMuted());
                        lineY += stepLine;
                     }
                  }
               }

               if (this.videoY[i] >= 0.0F) {
                  float rowY = lifted + this.videoY[i];
                  boolean hovered = GuiPaint.inside(mouseX, mouseY, textX, rowY, inner, stepLine);
                  GuiPaint.text(
                     "video (click to copy the link)",
                     textX + this.layout.px(13.0F),
                     rowY,
                     this.layout.descSize,
                     hovered ? this.theme.textBright() : this.theme.accent()
                  );
               }

               SkijaRenderer.globalAlpha(1.0F);
            }
         }
      }

      SkijaRenderer.popScissor();
      GuiPaint.scrollThumb(
         this.paneX + this.paneW + this.layout.px(11.0F), clipTop, this.layout.px(3.0F), clipHeight, this.contentHeight, this.scroll, this.theme.accent(0.3F)
      );
   }

   private static float reveal(float enter, int index) {
      float total = 480.0F;
      float delay = Math.min(index, 5) * 50.0F / total;
      return Math.max(0.0F, Math.min(1.0F, (enter - delay) / Math.max(0.05F, 1.0F - delay)));
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != 0) {
         return super.mouseClicked(event, doubleClick);
      } else {
         this.layout(this.width, this.height);
         double mouseX = event.x();
         double mouseY = event.y() - this.lift;
         float entryX = this.layout.railX + this.layout.railPadX;
         float entryW = this.layout.railW - this.layout.railPadX * 2.0F;
         if (GuiPaint.inside(mouseX, mouseY, entryX, this.backY, entryW, this.layout.catH)) {
            this.onClose();
            return true;
         } else if (this.printShown && GuiPaint.inside(mouseX, mouseY, entryX, this.printY, entryW, this.layout.catH)) {
            Guide$Topic shown = this.topic();
            Chat.send(shown.name() + ": " + shown.blurb());
            shown.lines().forEach(Chat::send);
            return true;
         } else {
            if (mouseY >= this.railTop && mouseY <= this.railTop + this.railViewH) {
               for (int i = 0; i < this.topics.size(); i++) {
                  if (GuiPaint.inside(mouseX, mouseY, entryX, this.topicY[i] - this.railScroll, entryW, this.topicH)) {
                     this.showTopic(i);
                     return true;
                  }
               }
            }

            float stepLine = this.layout.descSize * 1.5F;
            float inner = this.paneW - this.layout.px(15.0F) * 2.0F;
            List<Guide$Entry> entries = this.topic().entries();

            for (int ix = 0; ix < entries.size(); ix++) {
               if (!(this.videoY[ix] < 0.0F)) {
                  float rowY = this.paneY + this.cardY[ix] - this.scroll + this.videoY[ix];
                  if (!(rowY < this.paneY - stepLine)
                     && !(rowY > this.paneY + this.paneH)
                     && GuiPaint.inside(mouseX, mouseY, this.paneX + this.layout.px(15.0F), rowY, inner, stepLine)) {
                     String link = ((Guide$Entry)entries.get(ix)).video();
                     Minecraft.getInstance().keyboardHandler.setClipboard(link);
                     Chat.send("copied: " + link);
                     return true;
                  }
               }
            }

            float clipTop = this.paneY - this.layout.px(6.0F);
            float clipBottom = this.layout.panelBottom() - this.layout.workPadBottom;

            for (int ixx = 0; ixx < entries.size(); ixx++) {
               Guide$Entry entry = (Guide$Entry)entries.get(ixx);
               if (!entry.how().isEmpty() || entry.video() != null) {
                  float rowY = this.paneY + this.cardY[ixx] - this.scroll;
                  if (!(rowY + this.cardH[ixx] < clipTop)
                     && !(rowY > clipBottom)
                     && GuiPaint.inside(mouseX, mouseY, this.paneX, rowY, this.paneW, this.cardH[ixx])) {
                     String key = this.entryKey(ixx);
                     if (!this.expanded.remove(key)) {
                        this.expanded.add(key);
                     }

                     this.layoutCards();
                     return true;
                  }
               }
            }

            return true;
         }
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
      this.layout(this.width, this.height);
      if (mouseX < this.layout.railX + this.layout.railW) {
         float max = Math.max(0.0F, this.railContentHeight - this.railViewH);
         this.railScroll = Math.max(0.0F, Math.min(max, this.railScroll - (float)deltaY * this.layout.px(48.0F)));
         return true;
      } else {
         float max = Math.max(0.0F, this.contentHeight - this.paneH);
         this.scrollTarget = Math.max(0.0F, Math.min(max, this.scrollTarget - (float)deltaY * this.layout.px(64.0F)));
         return true;
      }
   }

   public boolean keyPressed(KeyEvent event) {
      switch (event.key()) {
         case 262:
         case 264:
            this.showTopic(this.topic + 1);
            return true;
         case 263:
         case 265:
            this.showTopic(this.topic - 1);
            return true;
         default:
            return super.keyPressed(event);
      }
   }

   private void showTopic(int index) {
      int clamped = Math.max(0, Math.min(this.topics.size() - 1, index));
      if (clamped != this.topic) {
         this.topic = clamped;
         this.scroll = 0.0F;
         this.scrollTarget = 0.0F;
         this.restartEnter = true;
      }

      if (this.topicY.length == this.topics.size() && this.railViewH > 0.0F) {
         float top = this.topicY[this.topic] - this.railTop;
         this.railScroll = Math.max(Math.min(this.railScroll, top), top + this.topicH - this.railViewH);
         this.railScroll = Math.max(0.0F, Math.min(Math.max(0.0F, this.railContentHeight - this.railViewH), this.railScroll));
      }
   }

   public String currentTopic() {
      return this.topic().name();
   }
}
