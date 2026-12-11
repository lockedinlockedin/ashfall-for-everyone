package com.notmeower.client.impl.modules.render;

import com.mojang.brigadier.suggestion.Suggestion;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.command.RouteDispatch;
import com.notmeower.client.impl.components.Toasts;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.PostProcessingEvent$Type;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.modules.misc.AntiNickerModule;
import com.notmeower.client.impl.utils.ChatBlacklist;
import com.notmeower.client.impl.utils.ChatHistory;
import com.notmeower.client.impl.utils.Emoji;
import com.notmeower.client.impl.utils.Emoji$Shown;
import com.notmeower.client.impl.utils.SkinHeads;
import com.notmeower.client.impl.utils.TextHider;
import com.notmeower.client.mixin.AccessorChatComponent;
import com.notmeower.client.mixin.AccessorCommandSuggestions;
import com.notmeower.client.mixin.AccessorSuggestionsList;
import com.notmeower.client.mixin.InvokerChatScreen;
import com.notmeower.client.render.bindings.Image;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.post.PostProcessing;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.ClickEvent.CopyToClipboard;
import net.minecraft.network.chat.ClickEvent.OpenUrl;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.chat.ClickEvent.SuggestCommand;
import net.minecraft.network.chat.HoverEvent.ShowItem;
import net.minecraft.network.chat.HoverEvent.ShowText;
import net.minecraft.util.StringDecomposer;

public class ChatModule extends Module {
   public static ChatModule instance;
   private static final float FONT = 8.0F;
   private static final float PAD_X = 4.0F;
   private static final float PAD_Y = 3.0F;
   private static final float LINE_GAP = 1.5F;
   private static final float MARGIN_X = 2.0F;
   private static final float HEAD_GAP = 2.0F;
   private static final int TOAST_CHARS = 48;
   private static final float INPUT_HEIGHT = 13.0F;
   private static final float INPUT_PAD = 4.0F;
   private static final float COMPLETION_SECONDS = 0.13F;
   private static final float COMPLETION_POP = 0.06F;
   private static final float COMPLETION_RISE = 3.0F;
   private static final float COMPLETION_ROW_RATE = 22.0F;
   private static final int SUGGESTION_ROWS = 10;
   private static final float SUGGESTION_PAD = 3.0F;
   private static final float SUGGESTION_GAP = 2.0F;
   private static final float SUGGESTION_CORNER = 3.0F;
   private static final float CARET_WIDTH = 4.0F;
   private static final float CARET_THICK = 1.0F;
   private static final float CARET_SECONDS = 1.1F;
   private static final float CARET_FLOOR = 0.25F;
   private static final float CARD_PAD = 4.0F;
   private static final float CARD_LIFT = 4.0F;
   private static final float CARD_RATE = 18.0F;
   private static final float CARD_LINE_GAP = 1.5F;
   private static final float TAB_HEIGHT = 11.0F;
   private static final float TAB_GAP = 3.0F;
   private static final float TAB_PAD = 5.0F;
   private static final float PILL_GAP = 4.0F;
   private static final float PILL_PAD = 6.0F;
   private static final int MAX_HISTORY = 5000;
   private static final float SHADOW_BLUR = 5.0F;
   private static final float SHADOW_SPREAD = 1.5F;
   private static final float OPEN_SECONDS = 0.17F;
   private static final float CLOSE_SECONDS = 0.11F;
   private static final float SHRINK_RATE = 17.0F;
   private static final float HOVER_RATE = 14.0F;
   private static final float SCROLL_RATE = 20.0F;
   private static final int SCROLL_LINES = 4;
   private static final float SWITCH_SECONDS = 0.26F;
   private final NumberSetting size = this.register(new NumberSetting("Size", 1.0, 0.5, 2.5, 0.05).describe("How large the chat text is."));
   private final ModeSetting typeface = this.register(
      new ModeSetting("Font", "Default", fontNames()).describe("The typeface of the chat, the typing bar and the tabs.")
   );
   private final NumberSetting width = this.register(new NumberSetting("Width", 320.0, 120.0, 640.0, 10.0, "px").describe("How wide the chat panel is."));
   private final NumberSetting lines = this.register(
      new NumberSetting("Lines", 12.0, 4.0, 40.0, 1.0).describe("How many lines are shown while you are not typing.")
   );
   private final NumberSetting hold = this.register(
      new NumberSetting("Hold", 5.0, 1.0, 30.0, 0.5, "s").describe("How long a message stays up when chat is closed.")
   );
   private final NumberSetting openLines = this.register(
      new NumberSetting("Lines Typing", 22.0, 4.0, 60.0, 1.0).describe("How many lines are shown while the chat is open.")
   );
   private final NumberSetting radius = this.register(new NumberSetting("Radius", 4.0, 0.0, 16.0, 0.5).describe("How rounded the panel's corners are."));
   private final RgbSetting background = this.register(new RgbSetting("Background", 1712328724).describe("The panel's colour."));
   private final BooleanSetting showTabs = this.register(
      new BooleanSetting("Tabs", true).describe("Shows the All, Party, Guild and Messages tabs at the top of the chat while it is open.")
   );
   private final RgbSetting tabActive = this.register(new RgbSetting("Selected Tab", -1336193416).describe("The colour of the tab you are on."));
   private final RgbSetting tabIdle = this.register(new RgbSetting("Other Tabs", 650688744).describe("The colour of the other tabs."));
   private final KeybindSetting previewKey = this.register(
      new KeybindSetting("Preview Key", 90).describe("Hold to read chat without opening it, so you can keep moving.")
   );
   private final NumberSetting bottomMargin = this.register(
      new NumberSetting("Bottom Margin", 2.0, 0.0, 60.0, 1.0, "px").describe("How much screen is left under the typing bar.")
   );
   private final RgbSetting inputBackground = this.register(
      new RgbSetting("Typing Bar", 638586900).describe("The colour of the typing strip along the bottom of the open chat.")
   );
   private final RgbSetting caretColour = this.register(new RgbSetting("Caret", -4616961).describe("The colour of the text cursor."));
   private final RgbSetting selectionColour = this.register(new RgbSetting("Selection", 1505332479).describe("The colour of selected text."));
   private final BooleanSetting suggestions = this.register(
      new BooleanSetting("Completion", true).describe("Suggests commands and player names while you type.")
   );
   private final RgbSetting suggestionBackground = this.register(new RgbSetting("Completion Background", -435154924).describe("That list's colour."));
   private final RgbSetting suggestionPicked = this.register(new RgbSetting("Completion Highlight", -4616961).describe("The colour of the entry you are on."));
   private final BooleanSetting emojis = this.register(
      new BooleanSetting("Emojis", false).describe("Turns codes like :eyes: into the emoji itself, in chat and in what you type.")
   );
   private final BooleanSetting history = this.register(
      new BooleanSetting("Extended History", true).describe("Keeps way more chat history than Minecraft's usual 100 messages.")
   );
   private final BooleanSetting heads = this.register(new BooleanSetting("Player Heads", false).describe("Shows a player's head next to their messages."));
   private final BooleanSetting copyClick = this.register(
      new BooleanSetting("Shift Click Copy", true).describe("Shift and left-click a line to copy the whole message.")
   );
   private final BooleanSetting blur = this.register(new BooleanSetting("Blur", true).describe("Blurs the game behind the panel so chat stays readable."));
   private final NumberSetting blurIterations = this.register(new NumberSetting("Blur Iterations", 3.0, 1.0, 8.0, 1.0).describe("How soft that blur is."));
   private final NumberSetting blurOffset = this.register(new NumberSetting("Blur Offset", 3.0, 1.0, 8.0, 0.5).describe("How far the blur spreads."));
   private final BooleanSetting shadow = this.register(new BooleanSetting("Shadow", true).describe("Adds a soft shadow around the panel."));
   private final NumberSetting shadowStrength = this.register(
      new NumberSetting("Shadow Strength", 100.0, 10.0, 200.0, 5.0, "%").describe("How dark the shadow is.")
   );
   private ChatModule.Tab tab = ChatModule.Tab.ALL;
   private boolean plateDrawn;
   private float plateX;
   private float plateY;
   private float plateW;
   private float plateH;
   private float[] tabBounds = new float[0];
   private float tabRowY;
   private float tabRowH;
   private float lineFont = 8.0F;
   private float openness;
   private float dropness;
   private String offered = "";
   private float completionIn;
   private float completionRow = -1.0F;
   private float listX;
   private float listY;
   private float listW;
   private float listH;
   private boolean listDrawn;
   private float shownScroll;
   private int scrollable;
   private ChatModule.Run hovered;
   private float cardIn;
   private List<ChatModule.Line> outgoing;
   private float outgoingHeight;
   private float switching = 1.0F;
   private float direction = 1.0F;
   private List<ChatModule.Line> shownLines = List.of();
   private float shownHeight = -1.0F;
   private final float[] hover = new float[ChatModule.Tab.values().length];
   private final List<ChatModule.Placed> placed = new ArrayList();
   private long lastFrameNanos;
   private float delta;
   private long settledTick = -1L;
   public static volatile List<float[]> trace;
   private static final String[] MENU = new String[]{"Blacklist message", "Copy", "Copy with colours"};
   private static final float MENU_GAP = 4.0F;
   private static final float MENU_PAD = 3.0F;
   private ChatModule.Msg menuFor;
   private float menuLineX;
   private float menuLineY;
   private float menuLineH;
   private final float[] menuBounds = new float[MENU.length * 2];
   private float menuY;
   private float menuH;
   private final float[] menuHover = new float[MENU.length];
   private List<ChatModule.Line> cachedLines;
   private int cachedScrollable;
   private int cachedTick = -1;
   private int cachedBudget = -1;
   private int cachedScroll = -1;
   private boolean cachedOpen;
   private float cachedTextW = Float.NaN;
   private float cachedFont;
   private float cachedHeadPad;
   private ChatModule.Tab cachedTab;
   private int cachedGeneration = -1;
   private int cachedMessages = -1;
   private boolean scrollMoving;
   private boolean cardMoving;
   private static SkijaFont shownFace;
   private static final float FAUX_BOLD = 0.035F;
   private static final int MAX_NAME = 16;
   private static final Map<Component, ChatModule.Decoded> decodedCache = new IdentityHashMap();
   private static boolean wrapEmojis;
   private static boolean wrapHeads;
   private static float wrapTextW = Float.NaN;
   private static float wrapFont;
   private static float wrapHeadPad;
   private static SkijaFont wrapFace;
   private static final Map<Component, ChatModule.Wrapped> wrapCache = new IdentityHashMap();
   private static final int RUNS_CACHE_SIZE = 512;
   private static int runsGeneration = -1;
   private static final Map<Component, List<ChatModule.Run>> runsCache = new IdentityHashMap();

   public ChatModule() {
      super("Chat", "Custom minecraft chat with custom emojis, chat tabs and various other improvements", Category.RENDER, -1, false, true);
      instance = this;
      this.shadowStrength.visibleWhen(this.shadow::get).revealedBy(this.shadow);
      this.blurIterations.visibleWhen(this.blur::get).revealedBy(this.blur);
      this.blurOffset.visibleWhen(this.blur::get).revealedBy(this.blur);
      this.suggestionBackground.visibleWhen(this.suggestions::get).revealedBy(this.suggestions);
      this.suggestionPicked.visibleWhen(this.suggestions::get).revealedBy(this.suggestions);
      this.tabActive.visibleWhen(this.showTabs::get).revealedBy(this.showTabs);
      this.tabIdle.visibleWhen(this.showTabs::get).revealedBy(this.showTabs);
   }

   public static boolean drawing() {
      return instance != null && instance.isEnabled();
   }

   public static boolean emojis() {
      return instance != null && instance.isEnabled() && instance.emojis.get();
   }

   public static boolean emojiCompletion() {
      return emojis() && instance.suggestions.get();
   }

   public static boolean completionHovered() {
      ChatModule module = instance;
      if (module != null && module.listDrawn) {
         Minecraft mc = Minecraft.getInstance();
         double mx = mc.mouseHandler.getScaledXPos(mc.getWindow());
         double my = mc.mouseHandler.getScaledYPos(mc.getWindow());
         return mx >= module.listX && mx <= module.listX + module.listW && my >= module.listY && my <= module.listY + module.listH;
      } else {
         return false;
      }
   }

   public static boolean hidingInput(EditBox box) {
      if (!drawing()) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         ChatScreen var3 = ChatInGuiModule.typing();
         return var3 instanceof ChatScreen && ((InvokerChatScreen)var3).ashfall$getInput() == box;
      }
   }

   public static boolean previewScroll(double amount) {
      if (instance != null && instance.isEnabled()) {
         Minecraft mc = Minecraft.getInstance();
         if (!instance.previewing(mc)) {
            return false;
         } else if (amount == 0.0) {
            return true;
         } else {
            scrolled((int)Math.signum(amount) * 4);
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean scrolled(int lines) {
      if (!drawing()) {
         return false;
      } else {
         AccessorChatComponent chat = (AccessorChatComponent)Minecraft.getInstance().gui.getChat();
         int ceiling = Math.max(0, instance.scrollable - (int)instance.openLines.get());
         chat.ashfall$setScrollPos(Math.max(0, Math.min(ceiling, chat.ashfall$getScrollPos() + lines)));
         return true;
      }
   }

   public static boolean hides(Component message) {
      return instance != null && instance.isEnabled() && ChatBlacklist.hides(message);
   }

   public static int scrollback(int vanilla) {
      return instance != null && instance.isEnabled() && instance.history.get() ? Math.max(vanilla, 5000) : vanilla;
   }

   @Override
   protected void onDisable() {
      this.plateDrawn = false;
      this.openness = 0.0F;
      this.dropness = 0.0F;
      this.shownScroll = 0.0F;
      this.hovered = null;
      this.cardIn = 0.0F;
      this.menuFor = null;
      this.shownHeight = -1.0F;
      this.lastFrameNanos = 0L;
      this.placed.clear();
      Arrays.fill(this.hover, 0.0F);
   }

   @EventHandler
   public void onPostProcessing(PostProcessingEvent event) {
      if (this.plateDrawn && this.blur.get()) {
         if (event.type == PostProcessingEvent$Type.BLUR) {
            float corner = (float)this.radius.get() * (float)this.size.get();
            PostProcessing.maskRect(
               this.plateX, this.plateY, this.plateW, this.plateH, corner, (int)this.blurIterations.get(), (float)this.blurOffset.get(), 1.0F
            );
         }
      }
   }

   @EventHandler
   public void onRender2D(Render2DEvent event) {
      this.drawChat(event);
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
   private void drawChat(Render2DEvent event) {
      shownFace = resolveFace();
      this.plateDrawn = false;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && !mc.options.hideGui) {
         boolean typing = ChatInGuiModule.typing() != null;
         boolean expanded = typing || this.previewing(mc);
         this.advance(expanded, typing, this.completing());
         this.scroll(mc, expanded);
         float s = (float)this.size.get();
         float font = 8.0F * s;
         float padX = 4.0F * s;
         float padY = 3.0F * s;
         float lineH = font + 1.5F * s;
         float corner = (float)this.radius.get() * s;
         float boxW = (float)this.width.get() * s;
         float headPad = font + 2.0F * s;
         float textW = boxW - padX * 2.0F;
         float screenH = mc.getWindow().getGuiScaledHeight();
         float left = 2.0F * s;
         float inputTop = screenH - ((float)this.bottomMargin.get() + 13.0F) * s;
         boolean roomy = expanded || this.openness > 0.0F;
         List<ChatModule.Line> wrapped = this.wrap(mc, textW, font, headPad, expanded, roomy);
         float fraction = this.shownScroll - (float)Math.floor(this.shownScroll);
         int gathered = (int)(roomy ? this.openLines.get() : this.lines.get());
         boolean slack = wrapped.size() > gathered;
         int available = Math.max(0, wrapped.size() - (fraction > 0.0F && slack ? 1 : 0));
         int restingLines = Math.min(available, (int)this.lines.get());
         int typingLines = this.shownScroll > 0.0F ? (int)this.openLines.get() : Math.min(available, (int)this.openLines.get());
         float restingH = restingLines > 0 ? restingLines * lineH + padY * 2.0F : 0.0F;
         float emptyH = this.showTabs.get() ? (11.0F * s + padY * 2.0F) * 0.7F : 0.0F;
         float typingH = Math.max(typingLines > 0 ? typingLines * lineH + padY * 2.0F : 0.0F, emptyH);
         float wanted = restingH + (typingH - restingH) * ease(this.openness);
         float boxH = this.switching < 1.0F ? this.seat(this.outgoingHeight + (wanted - this.outgoingHeight) * ease(this.switching)) : this.settle(wanted);
         if (this.openness != (expanded ? 1.0F : 0.0F)) {
            SkijaRenderer.keepSmooth("chat/open");
         } else if (this.dropness != (typing ? 1.0F : 0.0F)) {
            SkijaRenderer.keepSmooth("chat/input");
         } else if (this.completionIn != (this.completing() ? 1.0F : 0.0F)) {
            SkijaRenderer.keepLive("chat/completion");
         } else if (this.switching < 1.0F) {
            SkijaRenderer.keepLive("chat/tab");
         } else if (this.scrollMoving) {
            SkijaRenderer.keepLive("chat/scroll");
         } else if (this.cardMoving) {
            SkijaRenderer.keepLive("chat/card");
         }

         if (trace != null) {
            trace.add(new float[]{(float)System.nanoTime() / 1000000.0F, this.openness, boxH, this.delta});
         }

         this.placed.clear();
         float shut = ease(this.dropness);
         boolean tabsShown = this.showTabs.get() && this.dropness > 0.001F;
         float tabsH = tabsShown ? (11.0F * s + padY * 2.0F) * shut : 0.0F;
         float barH = this.dropness > 0.001F ? 13.0F * s * shut : 0.0F;
         float panelTop = inputTop - boxH - tabsH;
         float panelH = boxH + tabsH + barH;
         if (panelH > 1.0F) {
            float top = inputTop - boxH;
            this.plateX = left;
            this.plateY = panelTop;
            this.plateW = boxW;
            this.plateH = panelH;
            this.plateDrawn = true;
            if (this.shadow.get()) {
               SkijaRenderer.borderShadow(
                  left, panelTop, boxW, panelH, 5.0F * s, 1.5F * s, corner, strengthened(2097152000, (float)(this.shadowStrength.get() / 100.0))
               );
            }

            SkijaRenderer.rect(left, panelTop, boxW, panelH, this.background.argb(), corner);
            if (barH > 0.0F) {
               SkijaRenderer.pushScissorRound(left, panelTop, boxW, panelH, corner);
               SkijaRenderer.rect(left, inputTop, boxW, barH, dimmed(this.inputBackground.argb(), shut), 0.0F);
               SkijaRenderer.popScissor();
            }

            if (boxH > 1.0F) {
               SkijaRenderer.pushScissorRound(left, top + padY, boxW, Math.max(0.0F, boxH - padY), !(tabsH > 0.0F) && !(barH > 0.0F) ? corner : 0.0F);
               float baseY = inputTop - padY - lineH + fraction * lineH;
               if (this.switching < 1.0F) {
                  float slid = ease(this.switching);
                  if (this.outgoing != null) {
                     this.lay(this.outgoing, left + padX - this.direction * slid * boxW, baseY, top, lineH, font, false);
                  }

                  this.lay(wrapped, left + padX + this.direction * (1.0F - slid) * boxW, baseY, top, lineH, font, true);
               } else {
                  this.lay(wrapped, left + padX, baseY, top, lineH, font, true);
               }

               SkijaRenderer.popScissor();
            }
         }

         this.shownLines = wrapped;
         this.lineFont = font;
         if (tabsShown) {
            this.tabRowY = panelTop + padY * shut;
            this.tabRowH = 11.0F * s;
            SkijaRenderer.pushScissorRound(left, panelTop, boxW, panelH, corner);
            this.drawTabs(mc, left + padX, this.tabRowY, s, typing, shut);
            SkijaRenderer.popScissor();
         } else {
            this.tabRowY = panelTop;
            this.tabRowH = 0.0F;
         }

         if (typing) {
            this.drawCard(mc, this.runAt(mc, font), s, font, corner);
            this.drawMenu(mc, s, font, corner);
         } else {
            this.hovered = null;
            this.cardIn = 0.0F;
            this.menuFor = null;
         }

         if (this.dropness > 0.001F) {
            this.drawInput(mc, left, inputTop, boxW, s, font, corner);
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
   private boolean completing() {
      if (!this.suggestions.get()) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         ChatScreen box = ChatInGuiModule.typing();
         if (!(box instanceof ChatScreen)) {
            return false;
         } else {
            EditBox boxx = ((InvokerChatScreen)box).ashfall$getInput();
            if (boxx != null && !boxx.getValue().isBlank()) {
               CommandSuggestions completion = ((InvokerChatScreen)box).ashfall$getSuggestions();
               return completion == null
                  ? false
                  : ((AccessorCommandSuggestions)completion).ashfall$getSuggestionsList() instanceof AccessorSuggestionsList list
                     && list.ashfall$getSuggestions() != null
                     && !list.ashfall$getSuggestions().isEmpty();
            } else {
               return false;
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
   private boolean previewing(Minecraft mc) {
      return this.previewKey.isBound() && ChatInGuiModule.typing() == null ? this.previewKey.isDown(mc) : false;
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
   private void drawInput(Minecraft mc, float x, float y, float boxW, float s, float font, float corner) {
      ChatScreen box = ChatInGuiModule.typing();
      if (box instanceof ChatScreen) {
         EditBox boxx = ((InvokerChatScreen)box).ashfall$getInput();
         if (boxx != null) {
            float height = 13.0F * s;
            float pad = 4.0F * s;
            float alpha = ease(this.dropness);
            String value = boxx.getValue();
            int cursor = Math.max(0, Math.min(value.length(), boxx.getCursorPosition()));
            String picked = boxx.getHighlighted();
            int from = -1;
            int to = -1;
            if (!picked.isEmpty()) {
               if (value.startsWith(picked, cursor)) {
                  from = cursor;
                  to = Math.min(value.length(), cursor + picked.length());
               } else {
                  from = Math.max(0, cursor - picked.length());
                  to = cursor;
               }
            }

            Emoji$Shown typed = this.typed(value, cursor, from, to);
            float inner = boxW - pad * 2.0F;
            float caretAt = widthTo(typed, typed.caret(), font);
            float scroll = Math.max(0.0F, caretAt - inner);
            float textY = y + (height - font) * 0.5F;
            SkijaRenderer.pushScissorRound(x, y, boxW, height, corner);
            if (from >= 0) {
               float sx = widthTo(typed, typed.from(), font);
               float ex = widthTo(typed, typed.to(), font);
               SkijaRenderer.rect(
                  x + pad + sx - scroll, textY - font * 0.18F, Math.max(1.0F, ex - sx), font * 1.3F, dimmed(this.selectionColour.argb(), alpha), 2.0F * s
               );
            }

            chatText(typed.text(), x + pad - scroll, textY, font, dimmed(-1, alpha));
            float pulse = 0.25F + 0.75F * (0.5F + 0.5F * (float)Math.sin(System.nanoTime() / 1.0E9 * Math.PI * 2.0 / 1.1F));
            SkijaRenderer.rect(x + pad + caretAt - scroll, textY + font * 0.95F, 4.0F * s, 1.0F * s, dimmed(this.caretColour.argb(), alpha * pulse), 0.0F);
            SkijaRenderer.popScissor();
            this.offerNames(box, value);
            this.drawSuggestions(box, x, y, boxW, s, font, corner, alpha, value, pad, scroll);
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
   private Emoji$Shown typed(String value, int cursor, int from, int to) {
      return !emojis() ? new Emoji$Shown(value, cursor, Math.max(0, from), Math.max(0, to)) : Emoji.shown(value, cursor, from, to);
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
   private static float widthTo(Emoji$Shown shown, int offset, float font) {
      return chatWidth(shown.text().substring(0, Math.min(offset, shown.text().length())), font);
   }

   private void offerNames(ChatScreen screen, String value) {
      if (this.suggestions.get()) {
         if (!value.equals(this.offered)) {
            this.offered = value;
            if (!value.isBlank() && !value.startsWith("/") && !RouteDispatch.looksLikeCommand(value) && !value.startsWith(",")) {
               CommandSuggestions completion = ((InvokerChatScreen)screen).ashfall$getSuggestions();
               if (completion != null) {
                  completion.hide();
                  completion.showSuggestions(false);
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
   private void drawSuggestions(
      ChatScreen screen, float x, float y, float boxW, float s, float font, float corner, float alpha, String value, float pad, float scroll
   ) {
      this.listDrawn = false;
      if (this.suggestions.get()) {
         CommandSuggestions completion = ((InvokerChatScreen)screen).ashfall$getSuggestions();
         if (completion != null) {
            if (((AccessorCommandSuggestions)completion).ashfall$getSuggestionsList() instanceof AccessorSuggestionsList picked) {
               List<Suggestion> offered = picked.ashfall$getSuggestions();
               if (offered != null && !offered.isEmpty()) {
                  if (!(this.completionIn <= 0.001F)) {
                     float listCorner = 3.0F * s;
                     int current = Math.max(0, Math.min(offered.size() - 1, picked.ashfall$getCurrent()));
                     int rows = Math.min(10, offered.size());
                     int first = Math.max(0, Math.min(offered.size() - rows, current - rows / 2));
                     float rowPad = 3.0F * s;
                     float rowH = font + rowPad;
                     float height = rows * rowH + rowPad;
                     float widest = 0.0F;

                     for (int i = first; i < first + rows; i++) {
                        widest = Math.max(widest, chatWidth(label((Suggestion)offered.get(i)), font));
                     }

                     float width = Math.min(boxW, widest + rowPad * 2.0F);
                     int start = ((Suggestion)offered.get(current)).getRange().getStart();
                     String before = value.substring(0, Math.min(start, value.length()));
                     float anchor = x + pad - scroll + chatWidth(emojis() ? Emoji.render(before) : before, font);
                     float left = Math.max(x, Math.min(anchor - rowPad, x + boxW - width));
                     float top = y - height - 2.0F * s;
                     this.listX = left;
                     this.listY = top;
                     this.listW = width;
                     this.listH = height;
                     this.listDrawn = true;
                     float arrived = pop(this.completionIn);
                     float grow = 0.94F + 0.06F * arrived;
                     float rise = (1.0F - arrived) * 3.0F * s;
                     float shown = alpha * Math.min(1.0F, this.completionIn * 1.6F);
                     SkijaRenderer.save();
                     SkijaRenderer.translate(left, top + height + rise);
                     SkijaRenderer.scale(grow, grow);
                     SkijaRenderer.translate(-left, -(top + height));
                     SkijaRenderer.rect(left, top, width, height, dimmed(this.suggestionBackground.argb(), shown), listCorner);
                     float target = current - first;
                     if (this.completionRow < 0.0F || Math.abs(this.completionRow - target) > rows) {
                        this.completionRow = target;
                     }

                     this.completionRow = this.completionRow + (target - this.completionRow) * (1.0F - (float)Math.exp(-22.0F * this.delta));
                     SkijaRenderer.rect(
                        left + rowPad * 0.5F,
                        top + rowPad * 0.5F + this.completionRow * rowH,
                        width - rowPad,
                        rowH,
                        dimmed(this.suggestionPicked.argb() & 16777215 | 855638016, shown),
                        listCorner * 0.6F
                     );

                     for (int i = 0; i < rows; i++) {
                        Suggestion suggestion = (Suggestion)offered.get(first + i);
                        boolean chosen = first + i == current;
                        float rowY = top + rowPad + i * rowH;
                        chatText(label(suggestion), left + rowPad, rowY, font, dimmed(chosen ? this.suggestionPicked.argb() : -4210753, shown));
                     }

                     SkijaRenderer.restore();
                  }
               }
            }
         }
      }
   }

   private static String label(Suggestion suggestion) {
      String text = suggestion.getText();
      String name = text.strip();
      if (emojis() && name.length() >= 3 && name.charAt(0) == ':' && name.charAt(name.length() - 1) == ':') {
         String glyph = Emoji.display(name.substring(1, name.length() - 1));
         return glyph == null ? text : glyph + "  " + name;
      } else {
         return text;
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
   private static int dimmed(int argb, float alpha) {
      int a = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, alpha)));
      return argb & 16777215 | a << 24;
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
   private void lay(List<ChatModule.Line> set, float x, float baseY, float top, float lineH, float font, boolean live) {
      float y = baseY;

      for (int i = set.size() - 1; i >= 0 && y + lineH > top; i--) {
         ChatModule.Line line = (ChatModule.Line)set.get(i);
         draw(line.runs(), x, y, font);
         this.face(line, x, y, font);
         if (live && y >= top) {
            this.placed.add(new ChatModule.Placed(x, y, lineH, line));
         }

         y -= lineH;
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
   private void face(ChatModule.Line line, float x, float y, float font) {
      if (line.from() != null && line.from().head() != null) {
         float cx = x;

         for (ChatModule.Run run : line.runs()) {
            if (run.pad() > 0.0F) {
               Image skin = SkinHeads.head(line.from().head(), line.from().skin());
               if (skin != null) {
                  float size = -SkijaRenderer.textAscentFace(font, chatFace());
                  SkijaRenderer.imageRect(skin, 8.0F, 8.0F, 8.0F, 8.0F, cx, y, size, size, 0.0F);
                  SkijaRenderer.imageRect(skin, 40.0F, 8.0F, 8.0F, 8.0F, cx, y, size, size, 0.0F);
               }

               return;
            }

            cx += advance(run, font);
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
   private float seat(float height) {
      this.shownHeight = height;
      return height;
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
   private float settle(float wanted) {
      if (this.shownHeight < 0.0F) {
         this.shownHeight = wanted;
      } else if (wanted >= this.shownHeight) {
         this.shownHeight = wanted;
      } else if (this.openness > 0.0F && this.openness < 1.0F) {
         this.shownHeight = this.shownHeight + (wanted - this.shownHeight) * (1.0F - (float)Math.exp(-17.0F * this.delta));
         if (this.shownHeight - wanted < 0.05F) {
            this.shownHeight = wanted;
         }
      } else {
         long tick = SkijaRenderer.ticks();
         if (tick != this.settledTick) {
            this.settledTick = tick;
            this.shownHeight = this.shownHeight + (wanted - this.shownHeight) * (1.0F - (float)Math.exp(-0.85F));
            if (this.shownHeight - wanted < 0.05F) {
               this.shownHeight = wanted;
            }
         }
      }

      return this.shownHeight;
   }

   public static boolean clicked(double mouseX, double mouseY, int button) {
      return instance != null && instance.isEnabled() ? instance.handle((float)mouseX, (float)mouseY, button) : false;
   }

   private boolean handle(float mouseX, float mouseY, int button) {
      Minecraft mc = Minecraft.getInstance();
      if (this.menuFor != null) {
         ChatModule.Msg target = this.menuFor;
         this.menuFor = null;

         for (int i = 0; i < MENU.length; i++) {
            if (mouseX >= this.menuBounds[i * 2]
               && mouseX <= this.menuBounds[i * 2] + this.menuBounds[i * 2 + 1]
               && mouseY >= this.menuY
               && mouseY <= this.menuY + this.menuH) {
               if (button == 0) {
                  this.act(mc, i, target);
               }

               return true;
            }
         }
      }

      if (this.tabRowH > 0.0F && mouseY >= this.tabRowY && mouseY <= this.tabRowY + this.tabRowH) {
         ChatModule.Tab[] tabs = ChatModule.Tab.values();

         for (int ix = 0; ix < tabs.length && ix * 2 + 1 < this.tabBounds.length; ix++) {
            if (mouseX >= this.tabBounds[ix * 2] && mouseX <= this.tabBounds[ix * 2] + this.tabBounds[ix * 2 + 1]) {
               this.select(mc, tabs[ix]);
               return true;
            }
         }

         return false;
      } else if (button == 1) {
         ChatModule.Placed at = this.placedFor(mouseY);
         if (at != null && at.line().from() != null && !at.line().from().text().isEmpty()) {
            this.menuFor = at.line().from();
            this.menuLineX = at.x() + width(at.line().runs(), this.lineFont);
            this.menuLineY = at.y();
            this.menuLineH = at.height();
            SkijaRenderer.wake();
            return true;
         } else {
            return false;
         }
      } else if (this.copyClick.get() && button == 0 && mc.hasShiftDown()) {
         ChatModule.Line line = this.lineFor(mouseX, mouseY);
         if (line != null && line.from() != null && !line.from().text().isEmpty()) {
            String copied = line.from().text();
            mc.keyboardHandler.setClipboard(copied);
            Toasts.info("Copied", copied.length() > 48 ? copied.substring(0, 48) + "…" : copied);
            return true;
         } else {
            return false;
         }
      } else {
         ChatModule.Run under = this.runFor(mouseX, mouseY, this.lineFont);
         if (under != null && button == 0 && under.style().getHoverEvent() instanceof ShowItem shown) {
            ChatModule.Line line = this.lineFor(mouseX, mouseY);
            String text = line != null && line.from() != null ? line.from().text() : "";
            if (AntiNickerModule.inspectShown(shown.item().create(), text)) {
               return true;
            }
         }

         if (under != null && under.style().getClickEvent() != null) {
            ChatScreen var17 = ChatInGuiModule.typing();
            if (var17 instanceof ChatScreen) {
               ((InvokerChatScreen)var17).ashfall$handleComponentClicked(under.style(), false);
               return true;
            }
         }

         return false;
      }
   }

   private ChatModule.Line lineFor(float mouseX, float mouseY) {
      ChatModule.Placed at = this.placedFor(mouseY);
      return at == null ? null : at.line();
   }

   private ChatModule.Placed placedFor(float mouseY) {
      for (ChatModule.Placed line : this.placed) {
         if (mouseY >= line.y() && mouseY <= line.y() + line.height()) {
            return line;
         }
      }

      return null;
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
   private void drawMenu(Minecraft mc, float s, float font, float corner) {
      if (this.menuFor != null) {
         SkijaRenderer.keepLive("chat/menu");
         float pad = 3.0F * s;
         float tabPad = 5.0F * s;
         float gap = 3.0F * s;
         float buttonH = 11.0F * s;
         float total = pad * 2.0F - gap;

         for (String label : MENU) {
            total += chatWidth(label, font) + tabPad * 2.0F + gap;
         }

         float plateH = buttonH + pad * 2.0F;
         float screenW = mc.getWindow().getGuiScaledWidth();
         float x = Math.max(0.0F, Math.min(screenW - total, this.menuLineX + 4.0F * s));
         float y = Math.max(0.0F, this.menuLineY + (this.menuLineH - plateH) * 0.5F);
         this.menuY = y + pad;
         this.menuH = buttonH;
         SkijaRenderer.borderShadow(x, y, total, plateH, 5.0F * s, 1.5F * s, corner, 2097152000);
         SkijaRenderer.rect(x, y, total, plateH, -266725856, corner);
         float mouseX = (float)mc.mouseHandler.getScaledXPos(mc.getWindow());
         float mouseY = (float)mc.mouseHandler.getScaledYPos(mc.getWindow());
         float buttonCorner = Math.min(buttonH * 0.5F, (float)this.radius.get() * s);
         float cx = x + pad;

         for (int i = 0; i < MENU.length; i++) {
            float w = chatWidth(MENU[i], font) + tabPad * 2.0F;
            this.menuBounds[i * 2] = cx;
            this.menuBounds[i * 2 + 1] = w;
            boolean under = mouseX >= cx && mouseX <= cx + w && mouseY >= this.menuY && mouseY <= this.menuY + buttonH;
            this.menuHover[i] = this.menuHover[i] + ((under ? 1.0F : 0.0F) - this.menuHover[i]) * (1.0F - (float)Math.exp(-14.0F * this.delta));
            SkijaRenderer.rect(cx, this.menuY, w, buttonH, lighten(this.tabIdle.argb(), this.menuHover[i] * 0.32F), buttonCorner);
            int ink = i == 0 && under ? -38037 : lighten(-1291845633, this.menuHover[i] * 0.6F);
            chatText(MENU[i], cx + tabPad, this.menuY + (buttonH - font) * 0.5F, font, ink);
            cx += w + gap;
         }
      }
   }

   private void act(Minecraft mc, int index, ChatModule.Msg message) {
      switch (index) {
         case 0:
            String entry = ChatBlacklist.plain(message.source());
            if (!ChatBlacklist.add(entry)) {
               Toasts.info("Already blacklisted", quoted(entry));
               return;
            }

            forgetBlacklisted(mc);
            Toasts.info("Blacklisted", quoted(entry));
            break;
         case 1:
            mc.keyboardHandler.setClipboard(message.text());
            Toasts.info("Copied", quoted(message.text()));
            break;
         case 2:
            mc.keyboardHandler.setClipboard(legacy(message.source()));
            Toasts.info("Copied with colours", quoted(message.text()));
      }
   }

   private static String quoted(String text) {
      return text.length() > 48 ? text.substring(0, 48) + "…" : text;
   }

   public static void forgetBlacklisted(Minecraft mc) {
      if (mc.gui != null && instance != null && instance.isEnabled()) {
         List<GuiMessage> messages = ((AccessorChatComponent)mc.gui.getChat()).ashfall$getAllMessages();
         if (messages.removeIf(message -> ChatBlacklist.hides(message.content()))) {
            mc.gui.getChat().rescaleChat();
         }

         ChatHistory.forget(ChatBlacklist::hides);
         instance.cachedLines = null;
      }
   }

   public static String legacy(Component component) {
      StringBuilder out = new StringBuilder();
      Style[] last = new Style[]{null};
      StringDecomposer.iterateFormatted(component, Style.EMPTY, (position, style, codePoint) -> {
         if (last[0] == null || !sameLook(style, last[0])) {
            appendCodes(out, style, last[0] == null);
            last[0] = style;
         }

         out.appendCodePoint(codePoint);
         return true;
      });
      return out.toString();
   }

   private static boolean sameLook(Style a, Style b) {
      return Objects.equals(a.getColor(), b.getColor())
         && a.isBold() == b.isBold()
         && a.isItalic() == b.isItalic()
         && a.isUnderlined() == b.isUnderlined()
         && a.isStrikethrough() == b.isStrikethrough()
         && a.isObfuscated() == b.isObfuscated();
   }

   private static void appendCodes(StringBuilder out, Style style, boolean first) {
      char sign = 167;
      TextColor colour = style.getColor();
      ChatFormatting named = colour == null ? null : ChatFormatting.getByName(colour.serialize());
      if (named != null && named.isColor()) {
         out.append(sign).append(named.getChar());
      } else if (colour != null) {
         out.append(sign).append('x');

         for (char digit : String.format("%06x", colour.getValue() & 16777215).toCharArray()) {
            out.append(sign).append(digit);
         }
      } else if (!first) {
         out.append(sign).append(ChatFormatting.RESET.getChar());
      }

      if (style.isObfuscated()) {
         out.append(sign).append(ChatFormatting.OBFUSCATED.getChar());
      }

      if (style.isBold()) {
         out.append(sign).append(ChatFormatting.BOLD.getChar());
      }

      if (style.isStrikethrough()) {
         out.append(sign).append(ChatFormatting.STRIKETHROUGH.getChar());
      }

      if (style.isUnderlined()) {
         out.append(sign).append(ChatFormatting.UNDERLINE.getChar());
      }

      if (style.isItalic()) {
         out.append(sign).append(ChatFormatting.ITALIC.getChar());
      }
   }

   private ChatModule.Run runAt(Minecraft mc, float font) {
      return this.runFor((float)mc.mouseHandler.getScaledXPos(mc.getWindow()), (float)mc.mouseHandler.getScaledYPos(mc.getWindow()), font);
   }

   private ChatModule.Run runFor(float mouseX, float mouseY, float font) {
      for (ChatModule.Placed line : this.placed) {
         if (!(mouseY < line.y()) && !(mouseY > line.y() + line.height())) {
            float cx = line.x();

            for (ChatModule.Run run : line.line().runs()) {
               cx += run.pad();
               float w = measure(run.text(), font, run.bold());
               if (mouseX >= cx && mouseX <= cx + w) {
                  return run;
               }

               cx += w;
            }

            return null;
         }
      }

      return null;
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
   private void drawCard(Minecraft mc, ChatModule.Run under, float s, float font, float corner) {
      boolean live = under != null && (under.style().getClickEvent() != null || under.style().getHoverEvent() != null);
      if (live) {
         this.hovered = under;
      }

      float goal = live ? 1.0F : 0.0F;
      this.cardIn = this.cardIn + (goal - this.cardIn) * (1.0F - (float)Math.exp(-18.0F * this.delta));
      if (Math.abs(goal - this.cardIn) < 0.005F) {
         this.cardIn = goal;
      }

      this.cardMoving = this.cardIn != goal;
      if (!(this.cardIn <= 0.005F) && this.hovered != null) {
         List<List<ChatModule.Run>> text = describe(this.hovered.style());
         if (!text.isEmpty()) {
            float pad = 4.0F * s;
            float lineH = font + 1.5F * s;
            float w = 0.0F;

            for (List<ChatModule.Run> line : text) {
               w = Math.max(w, width(line, font));
            }

            w += pad * 2.0F;
            float h = text.size() * lineH - 1.5F * s + pad * 2.0F;
            float screenW = mc.getWindow().getGuiScaledWidth();
            float screenH = mc.getWindow().getGuiScaledHeight();
            float mouseX = (float)mc.mouseHandler.getScaledXPos(mc.getWindow());
            float mouseY = (float)mc.mouseHandler.getScaledYPos(mc.getWindow());
            float gap = 4.0F * s;
            float slide = (1.0F - ease(this.cardIn)) * gap;
            float x = mouseX + gap + slide;
            if (x + w > screenW) {
               x = Math.max(0.0F, mouseX - gap - slide - w);
            }

            float y = Math.max(0.0F, Math.min(screenH - h, mouseY - gap));
            float alpha = ease(this.cardIn);
            SkijaRenderer.borderShadow(x, y, w, h, 5.0F * s, 1.5F * s, corner, dimmed(2097152000, alpha));
            SkijaRenderer.rect(x, y, w, h, dimmed(-266725856, alpha), corner);
            float lineY = y + pad;

            for (List<ChatModule.Run> line : text) {
               draw(faded(line, alpha), x + pad, lineY, font);
               lineY += lineH;
            }
         }
      }
   }

   private static List<List<ChatModule.Run>> describe(Style style) {
      if (style.getHoverEvent() instanceof ShowText showText) {
         List<List<ChatModule.Run>> lines = new ArrayList();
         List<ChatModule.Run> line = new ArrayList();

         for (ChatModule.Run run : runs(showText.value())) {
            String[] parts = run.text().split("\n", -1);

            for (int i = 0; i < parts.length; i++) {
               if (i > 0) {
                  lines.add(line);
                  line = new ArrayList();
               }

               if (!parts[i].isEmpty()) {
                  line.add(new ChatModule.Run(parts[i], run.colour(), run.bold(), Style.EMPTY));
               }
            }
         }

         if (!line.isEmpty()) {
            lines.add(line);
         }

         while (!lines.isEmpty() && ((List)lines.get(0)).isEmpty()) {
            lines.remove(0);
         }

         while (!lines.isEmpty() && ((List)lines.get(lines.size() - 1)).isEmpty()) {
            lines.remove(lines.size() - 1);
         }

         if (!lines.isEmpty()) {
            return lines;
         }
      }

      ClickEvent click = style.getClickEvent();
      String said = click instanceof RunCommand run
         ? "Run " + run.command()
         : (
            click instanceof SuggestCommand suggest
               ? "Type " + suggest.command()
               : (click instanceof OpenUrl url ? "Open " + url.uri() : (click instanceof CopyToClipboard copy ? "Copy " + copy.value() : ""))
         );
      return said.isEmpty() ? List.of() : List.of(List.of(new ChatModule.Run(said, -988942, false, Style.EMPTY)));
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
   private static float width(List<ChatModule.Run> runs, float font) {
      float total = 0.0F;

      for (ChatModule.Run run : runs) {
         total += advance(run, font);
      }

      return total;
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
   private void advance(boolean expanded, boolean typing, boolean completing) {
      long now = System.nanoTime();
      this.delta = this.lastFrameNanos == 0L ? 0.0F : (float)(now - this.lastFrameNanos) / 1.0E9F;
      this.lastFrameNanos = now;
      this.delta = Math.max(0.0F, Math.min(0.1F, this.delta));
      this.openness = this.toward(this.openness, expanded ? 1.0F : 0.0F);
      this.dropness = this.toward(this.dropness, typing ? 1.0F : 0.0F);
      this.completionIn = Math.max(0.0F, Math.min(1.0F, this.completionIn + this.delta / 0.13F * (completing ? 1.0F : -2.0F)));
      if (this.switching < 1.0F) {
         this.switching = Math.min(1.0F, this.switching + this.delta / 0.26F);
         if (this.switching >= 1.0F) {
            this.outgoing = null;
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
   private float toward(float value, float goal) {
      float step = this.delta / (goal > value ? 0.17F : 0.11F);
      return goal > value ? Math.min(goal, value + step) : Math.max(goal, value - step);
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
   private static float pop(float t) {
      float shifted = Math.max(0.0F, Math.min(1.0F, t)) - 1.0F;
      return 1.0F + shifted * shifted * (2.7F * shifted + 1.7F);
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
   private static float ease(float t) {
      float shifted = 1.0F - Math.max(0.0F, Math.min(1.0F, t));
      return 1.0F - shifted * shifted * shifted;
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
   private void drawTabs(Minecraft mc, float x, float y, float s, boolean open, float alpha) {
      float font = 8.0F * s;
      float height = 11.0F * s;
      float pad = 6.0F * s;
      float corner = height * 0.5F;
      ChatModule.Tab[] tabs = ChatModule.Tab.values();
      if (this.tabBounds.length != tabs.length * 2) {
         this.tabBounds = new float[tabs.length * 2];
      }

      float mouseX = (float)mc.mouseHandler.getScaledXPos(mc.getWindow());
      float mouseY = (float)mc.mouseHandler.getScaledYPos(mc.getWindow());
      boolean inRow = open && mouseY >= y && mouseY <= y + height;
      float cx = x;

      for (int i = 0; i < tabs.length; i++) {
         float w = chatWidth(tabs[i].label, font) + pad * 2.0F;
         this.tabBounds[i * 2] = cx;
         this.tabBounds[i * 2 + 1] = w;
         boolean on = tabs[i] == this.tab;
         boolean under = inRow && mouseX >= cx && mouseX <= cx + w;
         this.hover[i] = this.hover[i] + ((under ? 1.0F : 0.0F) - this.hover[i]) * (1.0F - (float)Math.exp(-14.0F * this.delta));
         float lift = this.hover[i];
         int base = on ? this.tabActive.argb() : this.tabIdle.argb();
         SkijaRenderer.rect(cx, y, w, height, dimmed(lighten(base, lift * (on ? 0.18F : 0.32F)), alpha), corner);
         chatText(tabs[i].label, cx + pad, y + (height - font) * 0.5F, font, dimmed(on ? -1 : lighten(-1291845633, lift * 0.6F), alpha));
         cx += w + 4.0F * s;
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
   private static int lighten(int argb, float amount) {
      float t = Math.max(0.0F, Math.min(1.0F, amount));
      int r = argb >> 16 & 0xFF;
      int g = argb >> 8 & 0xFF;
      int b = argb & 0xFF;
      r = Math.round(r + (255 - r) * t);
      g = Math.round(g + (255 - g) * t);
      b = Math.round(b + (255 - b) * t);
      return argb & 0xFF000000 | r << 16 | g << 8 | b;
   }

   private void select(Minecraft mc, ChatModule.Tab picked) {
      if (picked != this.tab) {
         this.direction = picked.ordinal() > this.tab.ordinal() ? 1.0F : -1.0F;
         this.outgoing = this.shownLines;
         this.outgoingHeight = this.shownHeight;
         this.switching = 0.0F;
      }

      this.tab = picked;
      if (picked.command != null && mc.getConnection() != null) {
         mc.getConnection().sendCommand(picked.command);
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
   private List<ChatModule.Line> wrap(Minecraft mc, float textW, float font, float headPad, boolean open, boolean roomy) {
      AccessorChatComponent chat = (AccessorChatComponent)mc.gui.getChat();
      List<GuiMessage> messages = chat.ashfall$getAllMessages();
      int wanted = (int)(roomy ? this.openLines.get() : this.lines.get());
      int budget = wanted + 1;
      int scroll = (int)Math.floor(this.shownScroll);
      int tick = mc.gui.getGuiTicks();
      if (shapeCache(textW, font, headPad, this.emojis.get(), this.heads.get(), chatFace())) {
         this.cachedLines = null;
      }

      if (this.cachedLines != null
         && this.cachedTick == tick
         && this.cachedBudget == budget
         && this.cachedScroll == scroll
         && this.cachedOpen == open
         && this.cachedTextW == textW
         && this.cachedFont == font
         && this.cachedHeadPad == headPad
         && this.cachedTab == this.shownTab()
         && this.cachedGeneration == TextHider.generation()
         && this.cachedMessages == messages.size()) {
         this.scrollable = this.cachedScrollable;
         return this.cachedLines;
      } else {
         List<ChatModule.Line> out = new ArrayList();
         int skipped = 0;

         for (GuiMessage message : messages) {
            if (out.size() >= budget) {
               break;
            }

            if (open || tick - message.addedTime() < (int)(this.hold.get() * 20.0)) {
               ChatModule.Decoded decoded = this.decode(mc, message.content(), tick);
               List<ChatModule.Run> runs = decoded.runs();
               if (this.keeps(decoded.text())) {
                  ChatModule.Head found = decoded.head();
                  ChatModule.Msg said = decoded.said();
                  List<List<ChatModule.Run>> broken = wrapped(message.content(), runs, found, textW, font, headPad);

                  for (int i = broken.size() - 1; i >= 0; i--) {
                     if (skipped < scroll) {
                        skipped++;
                     } else {
                        if (out.size() >= budget) {
                           break;
                        }

                        out.add(new ChatModule.Line((List<ChatModule.Run>)broken.get(i), said, i == 0));
                     }
                  }
               }
            }
         }

         if ((open || scroll > 0) && out.size() < budget) {
            for (Component saved : ChatHistory.restored()) {
               if (out.size() >= budget) {
                  break;
               }

               ChatModule.Decoded decoded = this.decode(mc, saved, tick);
               List<ChatModule.Run> runs = decoded.runs();
               if (this.keeps(decoded.text())) {
                  ChatModule.Head found = decoded.head();
                  ChatModule.Msg said = decoded.said();
                  List<List<ChatModule.Run>> broken = wrapped(saved, runs, found, textW, font, headPad);

                  for (int ix = broken.size() - 1; ix >= 0; ix--) {
                     if (skipped < scroll) {
                        skipped++;
                     } else {
                        if (out.size() >= budget) {
                           break;
                        }

                        out.add(new ChatModule.Line((List<ChatModule.Run>)broken.get(ix), said, ix == 0));
                     }
                  }
               }
            }
         }

         boolean whole = out.size() < budget;
         Collections.reverse(out);
         int first = 0;

         while (whole && first < out.size() && plain(((ChatModule.Line)out.get(first)).runs()).isEmpty()) {
            first++;
         }

         List<ChatModule.Line> result = first == 0 ? out : out.subList(first, out.size());
         this.scrollable = skipped + result.size() + (whole ? 0 : (int)this.openLines.get());
         this.cachedLines = result;
         this.cachedScrollable = this.scrollable;
         this.cachedTick = tick;
         this.cachedBudget = budget;
         this.cachedScroll = scroll;
         this.cachedOpen = open;
         this.cachedTextW = textW;
         this.cachedFont = font;
         this.cachedHeadPad = headPad;
         this.cachedTab = this.shownTab();
         this.cachedGeneration = TextHider.generation();
         this.cachedMessages = messages.size();
         return result;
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
   private void scroll(Minecraft mc, boolean expanded) {
      AccessorChatComponent chat = (AccessorChatComponent)mc.gui.getChat();
      if (!expanded) {
         if (chat.ashfall$getScrollPos() != 0) {
            mc.gui.getChat().resetChatScroll();
         }
      } else {
         int ceiling = Math.max(0, this.scrollable - (int)this.openLines.get());
         if (chat.ashfall$getScrollPos() > ceiling) {
            chat.ashfall$setScrollPos(ceiling);
         }

         if (this.shownScroll > ceiling) {
            this.shownScroll = ceiling;
         }
      }

      float target = Math.max(0, chat.ashfall$getScrollPos());
      this.shownScroll = this.shownScroll + (target - this.shownScroll) * (1.0F - (float)Math.exp(-20.0F * this.delta));
      if (Math.abs(target - this.shownScroll) < 0.002F) {
         this.shownScroll = target;
      }

      this.scrollMoving = this.shownScroll != target;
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
   private ChatModule.Tab shownTab() {
      return this.showTabs.get() ? this.tab : ChatModule.Tab.ALL;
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
   private boolean keeps(String text) {
      return switch (this.shownTab()) {
         case ALL -> true;
         case PARTY -> text.startsWith("Party >");
         case GUILD -> text.startsWith("Guild >");
         case MESSAGES -> text.startsWith("From ") || text.startsWith("To ");
      };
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
   private static List<List<ChatModule.Run>> fit(List<ChatModule.Run> runs, float textW, float font) {
      List<List<ChatModule.Run>> out = new ArrayList();
      List<ChatModule.Run> line = new ArrayList();
      float used = 0.0F;

      for (ChatModule.Run run : runs) {
         String[] paragraphs = run.text().replace("\r", "").split("\n", -1);

         for (int p = 0; p < paragraphs.length; p++) {
            if (p > 0) {
               out.add(line);
               line = new ArrayList();
               used = 0.0F;
            }

            String rest = paragraphs[p];
            float pad = p == 0 ? run.pad() : 0.0F;

            while (!rest.isEmpty()) {
               float room = textW - used - pad;
               float full = measure(rest, font, run.bold());
               if (full <= room) {
                  line.add(new ChatModule.Run(rest, run.colour(), run.bold(), run.style(), pad));
                  used += full + pad;
                  break;
               }

               int cut = split(rest, room, font, run.bold());
               if (cut <= 0) {
                  if (!line.isEmpty()) {
                     out.add(line);
                     line = new ArrayList();
                     used = 0.0F;
                     continue;
                  }

                  cut = 1;
               }

               line.add(new ChatModule.Run(rest.substring(0, cut), run.colour(), run.bold(), run.style(), pad));
               pad = 0.0F;
               out.add(line);
               line = new ArrayList();
               used = 0.0F;
               rest = rest.substring(cut).stripLeading();
            }
         }
      }

      if (!line.isEmpty()) {
         out.add(line);
      }

      if (out.isEmpty()) {
         out.add(List.of(new ChatModule.Run("", -1, false, Style.EMPTY)));
      }

      return out;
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
   private static int split(String text, float room, float font, boolean bold) {
      int fits = 0;
      int i = 1;

      while (i <= text.length() && !(measure(text.substring(0, i), font, bold) > room)) {
         fits = i++;
      }

      if (fits <= 0) {
         return 0;
      } else {
         i = text.lastIndexOf(32, fits);
         return i > 0 ? i : fits;
      }
   }

   private static String[] fontNames() {
      String[] names = new String[SkijaRenderer.swappableFontNames.length + 1];
      names[0] = "Default";
      System.arraycopy(SkijaRenderer.swappableFontNames, 0, names, 1, SkijaRenderer.swappableFontNames.length);
      return names;
   }

   private static SkijaFont resolveFace() {
      ChatModule module = instance;
      int index = module == null ? -1 : module.typeface.index() - 1;
      return index >= 0 && index < SkijaRenderer.swappableFonts.length ? SkijaRenderer.swappableFonts[index] : SkijaRenderer.defaultFont;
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
   private static SkijaFont chatFace() {
      SkijaFont face = shownFace;
      return face != null ? face : (shownFace = resolveFace());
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
   private static void chatText(String text, float x, float y, float size, int colour) {
      SkijaRenderer.textFace(text, x, y, size, colour, chatFace());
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
   private static float chatWidth(String text, float size) {
      return SkijaRenderer.textWidthFace(text, size, chatFace());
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
   private static void chatBold(String text, float x, float y, float size, int colour) {
      SkijaFont face = chatFace();
      if (face == SkijaRenderer.defaultFont) {
         SkijaRenderer.textBold(text, x, y, size, colour);
      } else {
         SkijaRenderer.textFaceOutline(text, x, y, size, colour, size * 0.035F, face);
         SkijaRenderer.textFace(text, x, y, size, colour, face);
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
   private static float chatBoldWidth(String text, float size) {
      SkijaFont face = chatFace();
      return face == SkijaRenderer.defaultFont ? SkijaRenderer.textWidthBold(text, size) : SkijaRenderer.textWidthFace(text, size, face);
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
   private static float measure(String text, float font, boolean bold) {
      return bold ? chatBoldWidth(text, font) : chatWidth(text, font);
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
   private static float advance(ChatModule.Run run, float font) {
      return run.pad() + measure(run.text(), font, run.bold());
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
   private static List<ChatModule.Run> faded(List<ChatModule.Run> runs, float alpha) {
      if (alpha >= 1.0F) {
         return runs;
      } else {
         List<ChatModule.Run> out = new ArrayList(runs.size());

         for (ChatModule.Run run : runs) {
            int a = Math.round((run.colour() >>> 24 & 0xFF) * Math.max(0.0F, alpha));
            out.add(new ChatModule.Run(run.text(), run.colour() & 16777215 | a << 24, run.bold(), run.style(), run.pad()));
         }

         return out;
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
   private static void draw(List<ChatModule.Run> runs, float x, float y, float font) {
      float cx = x;
      int last = runs.size() - 1;

      for (int i = 0; i <= last; i++) {
         ChatModule.Run run = (ChatModule.Run)runs.get(i);
         cx += run.pad();
         if (run.bold()) {
            chatBold(run.text(), cx, y, font, run.colour());
         } else {
            chatText(run.text(), cx, y, font, run.colour());
         }

         if (i == last) {
            break;
         }

         cx += run.bold() ? chatBoldWidth(run.text(), font) : chatWidth(run.text(), font);
      }
   }

   private ChatModule.Head lookup(Minecraft mc, String text) {
      return this.heads.get() ? head(mc, text) : null;
   }

   static List<ChatModule.Run> spaced(List<ChatModule.Run> runs, int at, float pad) {
      List<ChatModule.Run> out = new ArrayList(runs.size() + 1);
      int seen = 0;
      boolean opened = false;

      for (ChatModule.Run run : runs) {
         int length = run.text().length();
         if (!opened && at >= seen && at < seen + length) {
            int cut = at - seen;
            if (cut > 0) {
               out.add(new ChatModule.Run(run.text().substring(0, cut), run.colour(), run.bold(), run.style()));
            }

            out.add(new ChatModule.Run(run.text().substring(cut), run.colour(), run.bold(), run.style(), pad));
            opened = true;
            seen += length;
         } else {
            out.add(run);
            seen += length;
         }
      }

      return opened ? out : runs;
   }

   private static ChatModule.Head head(Minecraft mc, String text) {
      if (mc.getConnection() == null) {
         return null;
      } else {
         int colon = text.indexOf(58);
         if (colon <= 0) {
            return null;
         } else {
            String before = text.substring(0, colon);
            Map<String, String> aliases = TextHider.active() ? TextHider.current() : Map.of();
            int end = before.length();

            while (end > 0) {
               while (end > 0 && !nameChar(before.charAt(end - 1))) {
                  end--;
               }

               for (Map$Entry<String, String> alias : aliases.entrySet()) {
                  String shown = alias.getValue();
                  int from = end - shown.length();
                  if (!shown.isEmpty() && from >= 0 && before.startsWith(shown, from) && (from <= 0 || !nameChar(before.charAt(from - 1)))) {
                     PlayerInfo info = mc.getConnection().getPlayerInfo(alias.getKey());
                     if (info != null && info.getProfile() != null && info.getProfile().id() != null) {
                        return new ChatModule.Head(info.getProfile().id().toString(), from, SkinHeads.urlFrom(info.getProfile()));
                     }
                  }
               }

               int start = end;

               while (start > 0 && nameChar(before.charAt(start - 1))) {
                  start--;
               }

               if (end == start) {
                  break;
               }

               String word = before.substring(start, end);
               end = start;
               if (word.length() <= 16) {
                  PlayerInfo info = mc.getConnection().getPlayerInfo(word);
                  if (info != null && info.getProfile() != null && info.getProfile().id() != null) {
                     return new ChatModule.Head(info.getProfile().id().toString(), start, SkinHeads.urlFrom(info.getProfile()));
                  }
               }
            }

            return null;
         }
      }
   }

   private static boolean nameChar(char c) {
      return c == '_' || c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
   }

   private static String plain(List<ChatModule.Run> runs) {
      return raw(runs).trim();
   }

   private static String raw(List<ChatModule.Run> runs) {
      StringBuilder text = new StringBuilder();

      for (ChatModule.Run run : runs) {
         text.append(run.text());
      }

      return text.toString();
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
   private ChatModule.Decoded decode(Minecraft mc, Component component, int tick) {
      ChatModule.Decoded cached = (ChatModule.Decoded)decodedCache.get(component);
      if (cached == null || cached.head() == null && cached.headTick() != tick) {
         List<ChatModule.Run> runs = cached != null ? cached.runs() : runsFor(component);
         String raw = cached != null ? cached.raw() : raw(runs);
         String text = cached != null ? cached.text() : raw.trim();
         ChatModule.Head found = this.lookup(mc, raw);
         ChatModule.Decoded decoded = new ChatModule.Decoded(
            runs, raw, text, found, new ChatModule.Msg(found == null ? null : found.uuid(), found == null ? null : found.skin(), text, component), tick
         );
         if (decodedCache.size() >= 512) {
            decodedCache.clear();
         }

         decodedCache.put(component, decoded);
         return decoded;
      } else {
         return cached;
      }
   }

   private static List<ChatModule.Run> runsFor(Component component) {
      List<ChatModule.Run> cached = (List<ChatModule.Run>)runsCache.get(component);
      if (cached != null) {
         return cached;
      } else {
         if (runsCache.size() >= 512) {
            runsCache.clear();
         }

         List<ChatModule.Run> built = runs(TextHider.active() ? TextHider.rewrite(component) : component);
         runsCache.put(component, built);
         return built;
      }
   }

   private static List<List<ChatModule.Run>> wrapped(Component key, List<ChatModule.Run> runs, ChatModule.Head found, float textW, float font, float headPad) {
      int headAt = found == null ? -1 : found.at();
      ChatModule.Wrapped cached = (ChatModule.Wrapped)wrapCache.get(key);
      if (cached != null && cached.headAt() == headAt) {
         return cached.broken();
      } else {
         List<List<ChatModule.Run>> broken = fit(found == null ? runs : spaced(runs, found.at(), headPad), textW, font);
         if (wrapCache.size() >= 512) {
            wrapCache.clear();
         }

         wrapCache.put(key, new ChatModule.Wrapped(broken, headAt));
         return broken;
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
   private static boolean shapeCache(float textW, float font, float headPad, boolean emojiOn, boolean headsOn, SkijaFont face) {
      if (runsGeneration != TextHider.generation()) {
         runsGeneration = TextHider.generation();
         runsCache.clear();
         wrapCache.clear();
         decodedCache.clear();
      }

      boolean dropped = false;
      if (emojiOn != wrapEmojis || headsOn != wrapHeads) {
         wrapEmojis = emojiOn;
         wrapHeads = headsOn;
         runsCache.clear();
         wrapCache.clear();
         decodedCache.clear();
         dropped = true;
      }

      if (textW == wrapTextW && font == wrapFont && headPad == wrapHeadPad && face == wrapFace) {
         return dropped;
      } else {
         wrapFace = face;
         wrapTextW = textW;
         wrapFont = font;
         wrapHeadPad = headPad;
         wrapCache.clear();
         return true;
      }
   }

   private static List<ChatModule.Run> runs(Component component) {
      List<ChatModule.Run> runs = new ArrayList();
      StringBuilder current = new StringBuilder();
      int[] open = new int[]{-1, 0};
      Style[] openStyle = new Style[]{Style.EMPTY};
      int[] last = new int[]{-1};
      StringDecomposer.iterateFormatted(
         component,
         Style.EMPTY,
         (position, style, codePoint) -> {
            if (codePoint == 65532) {
               last[0] = 65532;
               return true;
            } else if (codePoint == 32 && last[0] == 65532) {
               last[0] = 32;
               return true;
            } else {
               last[0] = codePoint;
               TextColor colour = style.getColor();
               int argb = colour != null ? 0xFF000000 | colour.getValue() : -1;
               int bold = style.isBold() ? 1 : 0;
               boolean sameEvents = Objects.equals(style.getClickEvent(), openStyle[0].getClickEvent())
                  && Objects.equals(style.getHoverEvent(), openStyle[0].getHoverEvent());
               if (argb != open[0] || bold != open[1] || !sameEvents) {
                  if (current.length() > 0) {
                     runs.add(new ChatModule.Run(current.toString(), open[0], open[1] == 1, openStyle[0]));
                  }

                  current.setLength(0);
                  open[0] = argb;
                  open[1] = bold;
                  openStyle[0] = style;
               }

               current.appendCodePoint(codePoint);
               return true;
            }
         }
      );
      if (current.length() > 0) {
         runs.add(new ChatModule.Run(current.toString(), open[0], open[1] == 1, openStyle[0]));
      }

      boolean emojis = emojis();

      for (int i = 0; i < runs.size(); i++) {
         ChatModule.Run run = (ChatModule.Run)runs.get(i);
         String text = TextHider.rewrite(run.text());
         runs.set(i, new ChatModule.Run(emojis ? Emoji.render(text) : text, run.colour(), run.bold(), run.style()));
      }

      return runs;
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
   private static int strengthened(int argb, float factor) {
      int alpha = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, factor));
      return argb & 16777215 | Math.min(255, alpha) << 24;
   }

   private record Decoded(List<ChatModule.Run> runs, String raw, String text, ChatModule.Head head, ChatModule.Msg said, int headTick) {
   }

   private record Head(String uuid, int at, String skin) {
   }

   private record Line(List<ChatModule.Run> runs, ChatModule.Msg from, boolean first) {
   }

   private record Msg(String head, String skin, String text, Component source) {
   }

   private record Placed(float x, float y, float height, ChatModule.Line line) {
   }

   record Run(String text, int colour, boolean bold, Style style, float pad) {
      Run(String text, int colour, boolean bold, Style style) {
         this(text, colour, bold, style, 0.0F);
      }
   }

   private static enum Tab {
      ALL("All", null),
      PARTY("Party", "chat p"),
      GUILD("Guild", "chat g"),
      MESSAGES("Messages", null);

      private final String label;
      private final String command;

      private Tab(String label, String command) {
         this.label = label;
         this.command = command;
      }
   }

   private record Wrapped(List<List<ChatModule.Run>> broken, int headAt) {
   }
}
