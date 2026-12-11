package com.notmeower.client.gui;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.gui.AutoListScreen.Option;
import com.notmeower.client.gui.AutoListScreen.Totals;
import com.notmeower.client.impl.modules.skyblock.AutoList;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule;
import com.notmeower.client.impl.modules.skyblock.AutoList.Job;
import com.notmeower.client.impl.modules.skyblock.Purchases.Bought;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule.Quote;
import com.notmeower.client.impl.modules.skyblock.TradeValueModule.QuoteState;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.joml.Matrix3x2fStack;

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
public final class AutoListScreen extends Screen {
   private static final int SLOT = 20;
   private static final int PAD = 8;
   private static final int HEADER = 14;
   private static final int HOTBAR_GAP = 4;
   private static final int LINE = 14;
   private static final int BUTTON_W = 86;
   private static final int BUTTON_H = 20;
   private static final int W = 196;
   private static final int H = 184;
   private static final float PRICE_SCALE = 0.55F;
   private static final double FAR_LOW = 0.5;
   private static final double FAR_HIGH = 2.0;
   private static final int PANEL = -267117538;
   private static final int EDGE = -13743540;
   private static final int SLOT_BG = -14536653;
   private static final int PICKED = -11746710;
   private static final int PICKED_BG = 1078772330;
   private static final int DIM = -1609559018;
   private static final int GOLD = -10934;
   private static final int MUTED = -8746356;
   private static final int BOUGHT = -11544856;
   private static final int TYPED = -8395777;
   private static final int LOSS = -38037;
   private final TradeValueModule module;
   private final ItemStack[] stacks = new ItemStack[36];
   private final Quote[] quotes = new Quote[36];
   private final boolean[] picked = new boolean[36];
   private final boolean[] listable = new boolean[36];
   private final Bought[] bought = new Bought[36];
   private final long[] typed = new long[36];
   private Button start;
   private int left;
   private int top;
   private int menuFor = -1;
   private int menuX;
   private int menuY;
   private final List<Option> options = new ArrayList();
   private static final int MENU_ROW = 12;
   private int panelFor = -1;
   private int panelX;
   private int panelY;
   private int panelScroll;
   private boolean dragging;
   private int dragDX;
   private int dragDY;
   private List<FormattedCharSequence> panelLines = List.of();
   private int panelBuiltAt = -1000;
   private int ticks;
   private static final int PANEL_W = 270;
   private static final int PANEL_TITLE = 14;
   private int editing = -1;
   private EditBox field;
   private String fieldNote = "";

   public AutoListScreen(TradeValueModule module) {
      super(Component.literal("Auto List"));
      this.module = module;
      this.refresh(true);
   }

   protected void init() {
      this.left = (this.width - 196) / 2;
      this.top = (this.height - 184) / 2;
      int y = this.top + 184 - 8 - 20;
      this.start = (Button)this.addRenderableWidget(Button.builder(Component.literal("Start"), button -> this.begin()).bounds(this.left + 8, y, 86, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> this.onClose()).bounds(this.left + 196 - 8 - 86, y, 86, 20).build());
      if (this.editing >= 0) {
         this.openField(this.field == null ? "" : this.field.getValue());
      }

      this.updateStart();
   }

   public boolean isPauseScreen() {
      return false;
   }

   private static int inventoryIndex(int shown) {
      return shown < 27 ? shown + 9 : shown - 27;
   }

   public void tick() {
      this.refresh(false);
      this.updateStart();
      this.ticks++;
      if (this.panelFor >= 0 && this.ticks - this.panelBuiltAt >= 20) {
         this.buildPanel();
      }
   }

   private void refresh(boolean first) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null) {
         Inventory inventory = minecraft.player.getInventory();

         for (int i = 0; i < 36; i++) {
            ItemStack now = inventory.getItem(inventoryIndex(i));
            if (now != this.stacks[i]) {
               if (this.stacks[i] == null || !ItemStack.matches(now, this.stacks[i])) {
                  this.picked[i] = false;
                  this.quotes[i] = null;
                  this.typed[i] = 0L;
                  if (this.editing == i) {
                     this.closeField();
                  }

                  this.bought[i] = this.module.bought(now);
                  this.listable[i] = listable(now);
                  if (first && this.bought[i] != null && this.listable[i]) {
                     this.picked[i] = true;
                  }
               }

               this.stacks[i] = now;
            }

            if (this.listable[i] && (this.quotes[i] == null || this.quotes[i].state() == QuoteState.PENDING)) {
               this.quotes[i] = this.module.quote(now);
            }

            if (!this.pickable(i)) {
               this.picked[i] = false;
            }
         }
      }
   }

   private static boolean listable(ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      } else {
         CompoundTag data = ((CustomData)stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)).copyTag();
         String id = data.getStringOr("id", "");
         if (!id.isEmpty() && !id.equals("SKYBLOCK_MENU")) {
            ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
            if (lore != null) {
               for (Component line : lore.lines()) {
                  if (line.getString().contains("Soulbound")) {
                     return false;
                  }
               }
            }

            return true;
         } else {
            return false;
         }
      }
   }

   private boolean pickable(int i) {
      return this.listable[i] && (this.editing == i || this.typed[i] > 0L || this.quotes[i] == null || this.quotes[i].state() != QuoteState.NONE);
   }

   private long price(int i) {
      if (this.typed[i] > 0L) {
         return this.typed[i];
      } else {
         return this.quotes[i] != null && this.quotes[i].state() == QuoteState.PRICED ? this.quotes[i].price() : 0L;
      }
   }

   private long paidFor(int i) {
      Bought b = this.bought[i];
      return b != null && b.items() == 1 && b.paid() > 0.0 ? Math.round(b.paid()) : 0L;
   }

   private boolean underCost(int i) {
      long paid = this.paidFor(i);
      long price = this.price(i);
      return paid > 0L && price > 0L && price < paid;
   }

   private Totals totals() {
      int count = 0;
      int pending = 0;
      long total = 0L;
      int under = 0;

      for (int i = 0; i < 36; i++) {
         if (this.picked[i]) {
            count++;
            long price = this.price(i);
            if (price <= 0L) {
               pending++;
            } else {
               total += price;
            }

            if (this.underCost(i)) {
               under++;
            }
         }
      }

      return new Totals(count, pending, total, under);
   }

   private void updateStart() {
      if (this.start != null) {
         Totals totals = this.totals();
         this.start.active = totals.picked() > 0 && totals.pending() == 0 && this.editing < 0 && !this.module.autoListBusy();
      }
   }

   private void begin() {
      List<Job> chosen = new ArrayList();

      for (int i = 0; i < 36; i++) {
         if (this.picked[i] && this.price(i) > 0L) {
            chosen.add(AutoList.job(this.stacks[i], this.price(i), this.paidFor(i)));
         }
      }

      this.onClose();
      this.module.startAutoList(chosen);
   }

   private void edit(int i) {
      if (this.editing < 0 || this.commit()) {
         this.editing = i;
         this.picked[i] = true;
         this.fieldNote = "";
         this.openField(this.typed[i] > 0L ? Long.toString(this.typed[i]) : "");
      }
   }

   private void openField(String text) {
      if (this.field != null) {
         this.removeWidget(this.field);
      }

      int x = this.left + 8 + this.font.width("Price ") + 2;
      this.field = new EditBox(this.font, x, this.editLineY() - 3, this.left + 196 - 8 - x, 14, Component.literal("Price"));
      this.field.setMaxLength(16);
      this.field.setValue(text);
      long worked = this.quotes[this.editing] != null && this.quotes[this.editing].state() == QuoteState.PRICED ? this.quotes[this.editing].price() : 0L;
      this.field.setHint(Component.literal(worked > 0L ? AutoList.coins(worked) + ", or type one" : "e.g. 6.2m").withStyle(ChatFormatting.DARK_GRAY));
      this.addRenderableWidget(this.field);
      this.setFocused(this.field);
   }

   private boolean commit() {
      if (this.editing >= 0 && this.field != null) {
         String text = this.field.getValue().strip();
         if (text.isEmpty()) {
            this.typed[this.editing] = 0L;
         } else {
            double amount = TradeValueModule.amountOf(text);
            if (amount < 1.0) {
               this.fieldNote = "Not a price: try 6.2m, 450k or 6,200,000";
               return false;
            }

            this.typed[this.editing] = Math.round(amount);
            this.picked[this.editing] = true;
         }

         this.closeField();
         return true;
      } else {
         return true;
      }
   }

   private void closeField() {
      if (this.field != null) {
         this.removeWidget(this.field);
      }

      this.field = null;
      this.editing = -1;
      this.fieldNote = "";
      this.setFocused(null);
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.isEscape() && this.menuFor >= 0) {
         this.menuFor = -1;
         return true;
      } else if (event.isEscape() && this.panelFor >= 0 && this.editing < 0) {
         this.panelFor = -1;
         return true;
      } else {
         if (this.editing >= 0) {
            if (event.isEscape()) {
               this.closeField();
               return true;
            }

            if (event.key() == 257 || event.key() == 335) {
               this.commit();
               this.updateStart();
               return true;
            }
         }

         return super.keyPressed(event);
      }
   }

   private int slotX(int shown) {
      return this.left + 8 + shown % 9 * 20;
   }

   private int slotY(int shown) {
      return this.top + 8 + 14 + shown / 9 * 20 + (shown >= 27 ? 4 : 0);
   }

   private int summaryY() {
      return this.slotY(27) + 20 + 6;
   }

   private int editLineY() {
      return this.summaryY() + 28;
   }

   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      graphics.fill(this.left, this.top, this.left + 196, this.top + 184, -267117538);
      graphics.outline(this.left, this.top, 196, 184, -13743540);
      graphics.text(this.font, Component.literal("Auto List").withStyle(ChatFormatting.BOLD), this.left + 8, this.top + 8, -1, false);
      String hint = "click to pick";
      graphics.text(this.font, hint, this.left + 196 - 8 - this.font.width(hint), this.top + 8, -8746356, false);

      for (int i = 0; i < 36; i++) {
         int x = this.slotX(i);
         int y = this.slotY(i);
         boolean ring = this.picked[i] || this.editing == i;
         graphics.fill(x + 1, y + 1, x + 20 - 1, y + 20 - 1, ring ? 1078772330 : -14536653);
         if (ring) {
            graphics.outline(x + 1, y + 1, 18, 18, this.editing == i ? -8395777 : -11746710);
         }

         if (this.stacks[i] != null && !this.stacks[i].isEmpty()) {
            graphics.item(this.stacks[i], x + 2, y + 2);
            graphics.itemDecorations(this.font, this.stacks[i], x + 2, y + 2);
         }
      }

      Totals totals = this.totals();
      String summary;
      if (totals.picked() == 0) {
         summary = "Pick the items to list";
      } else {
         summary = totals.picked()
            + (totals.picked() == 1 ? " item" : " items")
            + " · lists for "
            + AutoList.coins(totals.total())
            + (totals.pending() > 0 ? " · checking prices…" : "");
      }

      graphics.text(this.font, summary, this.left + 8, this.summaryY(), totals.picked() == 0 ? -8746356 : -10934, false);
      if (totals.underCost() > 0) {
         String loss = "⚠ " + totals.underCost() + (totals.underCost() == 1 ? " is" : " are") + " under what you paid";
         graphics.text(this.font, loss, this.left + 8, this.summaryY() + 14, -38037, false);
      }

      if (this.editing >= 0) {
         graphics.text(this.font, "Price", this.left + 8, this.editLineY(), -8395777, false);
      } else {
         graphics.text(this.font, "Right-click an item for more", this.left + 8, this.editLineY(), -8746356, false);
      }

      super.extractRenderState(graphics, mouseX, mouseY, delta);
      graphics.nextStratum();

      for (int i = 0; i < 36; i++) {
         if (this.stacks[i] != null && !this.stacks[i].isEmpty()) {
            int xx = this.slotX(i);
            int yx = this.slotY(i);
            if (!this.pickable(i)) {
               graphics.fill(xx + 1, yx + 1, xx + 20 - 1, yx + 20 - 1, -1609559018);
            }

            if (this.bought[i] != null) {
               graphics.fill(xx + 2, yx + 2, xx + 5, yx + 5, -11544856);
            }

            if (this.picked[i]) {
               this.price(graphics, xx, yx, i);
            }
         }
      }

      if (this.editing >= 0 && !this.fieldNote.isEmpty()) {
         int yxx = this.editLineY() + 14 - 2;
         graphics.fill(this.left + 8, yxx - 1, this.left + 8 + this.font.width(this.fieldNote) + 4, yxx + 9 + 1, -533725184);
         graphics.text(this.font, this.fieldNote, this.left + 8 + 2, yxx, -38037, false);
      }

      if (this.panelFor >= 0) {
         graphics.nextStratum();
         this.drawPanel(graphics, mouseX, mouseY);
      }

      if (this.menuFor >= 0) {
         graphics.nextStratum();
         this.drawMenu(graphics, mouseX, mouseY);
      }

      int hovered = this.slotAt(mouseX, mouseY);
      if (hovered >= 0 && this.stacks[hovered] != null && !this.stacks[hovered].isEmpty() && !this.overPanel(mouseX, mouseY) && !this.overMenu(mouseX, mouseY)) {
         graphics.setComponentTooltipForNextFrame(this.font, this.tooltip(hovered), mouseX, mouseY);
      }
   }

   private void openMenu(int i, int x, int y) {
      this.options.clear();
      ItemStack stack = this.stacks[i];
      this.options.add(new Option("Price breakdown", () -> this.openPanel(i)));
      String like = this.module.likeUrl(stack);
      if (like != null) {
         this.options.add(new Option("Open the closest listing", () -> open(like)));
      }

      String lowest = this.module.coflLowestUrl(stack);
      if (lowest != null) {
         this.options.add(new Option("Coflnet's lowest for its kind", () -> open(lowest)));
      }

      this.options.add(new Option("Search the AH for it", () -> this.module.searchAuctionHouse(stack)));
      if (this.listable[i]) {
         this.options.add(new Option(this.typed[i] > 0L ? "Change your price" : "Type your own price", () -> this.edit(i)));
         if (this.pickable(i)) {
            this.options.add(new Option(this.picked[i] ? "Unpick" : "Pick", () -> {
               this.picked[i] = !this.picked[i];
               this.updateStart();
            }));
         }
      }

      int w = this.menuWidth();
      this.menuFor = i;
      this.menuX = Math.min(x, this.width - w - 2);
      this.menuY = Math.min(y, this.height - this.options.size() * 12 - 6);
   }

   private static void open(String url) {
      try {
         Util.getPlatform().openUri(URI.create(url));
      } catch (RuntimeException var2) {
         Logger.error("auto list: could not open url=" + url + " error=" + var2);
      }
   }

   private int menuWidth() {
      int w = 0;

      for (Option option : this.options) {
         w = Math.max(w, this.font.width(option.label()));
      }

      return w + 12;
   }

   private boolean overMenu(double mouseX, double mouseY) {
      return this.menuFor >= 0
         && mouseX >= this.menuX
         && mouseX < this.menuX + this.menuWidth()
         && mouseY >= this.menuY
         && mouseY < this.menuY + this.options.size() * 12 + 4;
   }

   private void drawMenu(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
      int w = this.menuWidth();
      int h = this.options.size() * 12 + 4;
      graphics.fill(this.menuX, this.menuY, this.menuX + w, this.menuY + h, -233958378);
      graphics.outline(this.menuX, this.menuY, w, h, -13743540);

      for (int r = 0; r < this.options.size(); r++) {
         int y = this.menuY + 2 + r * 12;
         boolean hover = mouseX >= this.menuX && mouseX < this.menuX + w && mouseY >= y && mouseY < y + 12;
         if (hover) {
            graphics.fill(this.menuX + 1, y, this.menuX + w - 1, y + 12, 1078772330);
         }

         graphics.text(this.font, ((Option)this.options.get(r)).label(), this.menuX + 6, y + 2, hover ? -1 : -3616044, false);
      }
   }

   private void openPanel(int i) {
      if (this.panelFor < 0) {
         this.panelX = Math.min(this.left + 196 + 6, this.width - 270 - 4);
         this.panelY = Math.max(4, this.top);
      }

      this.panelFor = i;
      this.panelScroll = 0;
      this.buildPanel();
   }

   private void buildPanel() {
      this.panelBuiltAt = this.ticks;
      if (this.panelFor >= 0 && this.stacks[this.panelFor] != null && !this.stacks[this.panelFor].isEmpty()) {
         List<FormattedCharSequence> lines = new ArrayList();

         for (Component line : this.module.breakdown(this.stacks[this.panelFor])) {
            lines.addAll(this.font.split(line, 258));
         }

         this.panelLines = lines;
      } else {
         this.panelFor = -1;
      }
   }

   private int panelHeight() {
      return Math.min(this.height - 8, 14 + this.panelLines.size() * 9 + 8);
   }

   private boolean overPanel(double mouseX, double mouseY) {
      return this.panelFor >= 0 && mouseX >= this.panelX && mouseX < this.panelX + 270 && mouseY >= this.panelY && mouseY < this.panelY + this.panelHeight();
   }

   private void drawPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
      int h = this.panelHeight();
      graphics.fill(this.panelX, this.panelY, this.panelX + 270, this.panelY + h, -200403946);
      graphics.outline(this.panelX, this.panelY, 270, h, -13743540);
      graphics.fill(this.panelX + 1, this.panelY + 1, this.panelX + 270 - 1, this.panelY + 14, -15194582);
      graphics.text(this.font, "Price breakdown", this.panelX + 6, this.panelY + 3, -1, false);
      boolean overClose = mouseX >= this.panelX + 270 - 14 && mouseX < this.panelX + 270 && mouseY >= this.panelY && mouseY < this.panelY + 14;
      graphics.text(this.font, "×", this.panelX + 270 - 10, this.panelY + 3, overClose ? -38037 : -8746356, false);
      int bodyTop = this.panelY + 14 + 3;
      int bodyBottom = this.panelY + h - 4;
      graphics.enableScissor(this.panelX, bodyTop, this.panelX + 270, bodyBottom);
      int y = bodyTop - this.panelScroll;

      for (FormattedCharSequence line : this.panelLines) {
         if (y + 9 >= bodyTop && y <= bodyBottom) {
            graphics.text(this.font, line, this.panelX + 6, y, -1, false);
         }

         y += 9;
      }

      graphics.disableScissor();
   }

   private int maxScroll() {
      return Math.max(0, this.panelLines.size() * 9 - (this.panelHeight() - 14 - 7));
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
      if (this.overPanel(mouseX, mouseY)) {
         this.panelScroll = (int)Math.max(0.0, Math.min(this.maxScroll(), this.panelScroll - vertical * 9.0 * 3.0));
         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (this.dragging) {
         this.panelX = (int)Math.max(0.0, Math.min(this.width - 270, event.x() - this.dragDX));
         this.panelY = (int)Math.max(0.0, Math.min(this.height - 14, event.y() - this.dragDY));
         return true;
      } else {
         return super.mouseDragged(event, dx, dy);
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.dragging) {
         this.dragging = false;
         return true;
      } else {
         return super.mouseReleased(event);
      }
   }

   private void price(GuiGraphicsExtractor graphics, int x, int y, int i) {
      long price = this.price(i);
      String text = price <= 0L ? "…" : AutoList.coins(price);
      int w = this.font.width(text);
      Matrix3x2fStack pose = graphics.pose();
      pose.pushMatrix();
      pose.translate(x + 10.0F, y + 10.0F);
      pose.rotate((float) (-Math.PI / 4));
      pose.scale(0.55F, 0.55F);
      graphics.fill(-w / 2 - 2, -5, w - w / 2 + 2, 5, -939524096);
      graphics.text(this.font, text, -w / 2, -4, this.underCost(i) ? -38037 : (this.typed[i] > 0L ? -8395777 : -10934), false);
      pose.popMatrix();
   }

   private List<Component> tooltip(int i) {
      Minecraft minecraft = Minecraft.getInstance();
      List<Component> lines = new ArrayList(Screen.getTooltipFromItem(minecraft, this.stacks[i]));
      lines.add(Component.empty());
      if (!this.listable[i]) {
         lines.add(Component.literal("Can't go on the auction house").withStyle(ChatFormatting.DARK_GRAY));
         return lines;
      } else {
         Quote quote = this.quotes[i];
         boolean priced = quote != null && quote.state() == QuoteState.PRICED;
         if (this.typed[i] > 0L) {
            lines.add(
               Component.literal("Lists for ")
                  .withStyle(ChatFormatting.GRAY)
                  .append(Component.literal(AutoList.coins(this.typed[i])).withStyle(ChatFormatting.AQUA))
                  .append(Component.literal(" (your price)").withStyle(ChatFormatting.GRAY))
            );
            if (priced) {
               lines.add(gray("Picked price was " + AutoList.coins(quote.price())));
            }

            long worth = quote == null ? 0L : quote.worth();
            if (worth > 0L && (this.typed[i] < worth * 0.5 || this.typed[i] > worth * 2.0)) {
               lines.add(Component.literal("⚠ Far from what it's worth (" + AutoList.coins(worth) + ")").withStyle(ChatFormatting.YELLOW));
            }
         } else if (quote == null || quote.state() == QuoteState.PENDING) {
            lines.add(Component.literal("Checking its price…").withStyle(ChatFormatting.DARK_GRAY));
         } else if (quote.state() == QuoteState.NONE) {
            lines.add(Component.literal(quote.note()).withStyle(ChatFormatting.DARK_GRAY));
         } else {
            lines.add(
               Component.literal("Lists for ")
                  .withStyle(ChatFormatting.GRAY)
                  .append(Component.literal(AutoList.coins(quote.price())).withStyle(ChatFormatting.GOLD))
            );
            if (!quote.note().isEmpty()) {
               lines.add(gray("Based on " + quote.note()));
            }

            if (quote.worth() > 0L) {
               lines.add(gray("Worth " + AutoList.coins(quote.worth()) + " by Trade Value"));
            }
         }

         lines.addAll(this.module.why(this.stacks[i]));
         Bought b = this.bought[i];
         if (b != null) {
            String from = b.from().isEmpty() ? "" : " from " + b.from();
            String paid = b.paid() <= 0.0
               ? ""
               : " for "
                  + AutoList.coins(b.paid())
                  + (b.items() > 1 ? " (with " + (b.items() - 1) + " other " + (b.items() == 2 ? "item" : "items") + ")" : "");
            lines.add(Component.literal("Bought" + from + paid).withStyle(ChatFormatting.GREEN));
            long price = this.price(i);
            if (this.underCost(i)) {
               lines.add(Component.literal("⚠ Under what you paid: middle-click to set your own price").withStyle(ChatFormatting.RED));
            }

            if (b.paid() > 0.0 && b.items() == 1 && price > 0L) {
               double profit = AutoList.afterFees(price) - b.paid();
               lines.add(
                  Component.literal("Profit after fees: " + (profit >= 0.0 ? "+" : "-") + AutoList.coins(Math.abs(profit)))
                     .withStyle(profit >= 0.0 ? ChatFormatting.GREEN : ChatFormatting.RED)
               );
            }
         }

         lines.add(Component.literal("Middle-click: your price · Right-click: breakdown and more").withStyle(ChatFormatting.DARK_GRAY));
         return lines;
      }
   }

   private static Component gray(String text) {
      return Component.literal(text).withStyle(ChatFormatting.DARK_GRAY);
   }

   private int slotAt(double mouseX, double mouseY) {
      for (int i = 0; i < 36; i++) {
         int x = this.slotX(i);
         int y = this.slotY(i);
         if (mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20) {
            return i;
         }
      }

      return -1;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      if (this.menuFor >= 0) {
         boolean inside = this.overMenu(event.x(), event.y());
         int row = (int)((event.y() - this.menuY - 2.0) / 12.0);
         this.menuFor = -1;
         if (inside && event.button() == 0 && row >= 0 && row < this.options.size()) {
            ((Option)this.options.get(row)).action().run();
         }

         return true;
      } else if (this.overPanel(event.x(), event.y())) {
         if (event.y() < this.panelY + 14 && event.button() == 0) {
            if (event.x() >= this.panelX + 270 - 14) {
               this.panelFor = -1;
            } else {
               this.dragging = true;
               this.dragDX = (int)(event.x() - this.panelX);
               this.dragDY = (int)(event.y() - this.panelY);
            }
         }

         return true;
      } else {
         int i = this.slotAt(event.x(), event.y());
         if (i >= 0 && this.stacks[i] != null && !this.stacks[i].isEmpty() && event.button() == 1) {
            if (this.editing >= 0 && !this.commit()) {
               return true;
            } else {
               this.openMenu(i, (int)event.x(), (int)event.y());
               return true;
            }
         } else if (i >= 0 && event.button() == 2) {
            if (this.listable[i]) {
               this.edit(i);
            }

            this.updateStart();
            return true;
         } else if (i < 0 || event.button() != 0) {
            return super.mouseClicked(event, doubled);
         } else if (this.editing >= 0 && !this.commit()) {
            return true;
         } else {
            if (this.pickable(i)) {
               this.picked[i] = !this.picked[i];
            }

            this.updateStart();
            return true;
         }
      }
   }
}
