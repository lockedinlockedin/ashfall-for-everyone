package com.notmeower.client.gui;

import com.notmeower.client.gui.AccessoryScreen.1;
import com.notmeower.client.gui.AccessoryScreen.Order;
import com.notmeower.client.gui.AccessoryScreen.Tab;
import com.notmeower.client.gui.AccessoryScreen.Totals;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.impl.accessories.AccessoryCatalog;
import com.notmeower.client.impl.accessories.AccessoryPlanner;
import com.notmeower.client.impl.accessories.AccessoryPlanner$Prices;
import com.notmeower.client.impl.accessories.AccessoryStore;
import com.notmeower.client.impl.accessories.AccessoryCatalog.Accessory;
import com.notmeower.client.impl.accessories.AccessoryCatalog.Family;
import com.notmeower.client.impl.accessories.AccessoryPlanner.Kind;
import com.notmeower.client.impl.accessories.AccessoryPlanner.Pick;
import com.notmeower.client.impl.accessories.AccessoryPlanner.Plan;
import com.notmeower.client.impl.accessories.AccessoryPlanner.Row;
import com.notmeower.client.impl.accessories.AccessoryRun.Item;
import com.notmeower.client.impl.accessories.AccessoryStore.Scan;
import com.notmeower.client.impl.inventory.InvItemIcons;
import com.notmeower.client.impl.inventory.InvItemIcons.Icon;
import com.notmeower.client.impl.modules.macros.AccessoryBuyerModule;
import com.notmeower.client.impl.modules.render.ItemRarityModule;
import com.notmeower.client.impl.modules.skyblock.AutoList;
import com.notmeower.client.impl.utils.ItemPrices;
import com.notmeower.client.impl.utils.ScoreboardUtils;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import net.minecraft.client.gui.screens.Screen;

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
public final class AccessoryScreen extends InvMacroPanel {
   private static final long PRICES_MAX_AGE_MS = 300000L;
   private static final double[] BUDGETS = new double[]{5.0E7, 1.0E8, 2.5E8, 5.0E8, 1.0E9};
   private static final String[] BUDGET_LABELS = new String[]{"50M", "100M", "250M", "500M", "1B"};
   private Tab tab = Tab.BEST;
   private Order order = Order.PER_MP;
   private boolean topOnly;
   private boolean confirming;
   private boolean catalogFailed;
   private boolean pricesFailed;
   private float scroll;
   private Row hovered;
   private final Map<String, Integer> picked = new LinkedHashMap();
   private Plan plan;
   private List<Row> rows = List.of();
   private AccessoryCatalog builtCatalog;
   private long builtScanAt = Long.MIN_VALUE;
   private int builtOwned = -1;
   private int builtMarked = -1;
   private long builtPricesAt = Long.MIN_VALUE;
   private Tab builtTab;
   private Order builtOrder;
   private boolean builtTopOnly;

   public AccessoryScreen(Screen parent) {
      super("Accessory Buyer", parent);
      this.fetchCatalog();
      this.fetchPrices();
   }

   @Override
   protected String title() {
      return "Accessory Buyer";
   }

   @Override
   protected String motionKey() {
      return "accessories";
   }

   private void fetchCatalog() {
      this.catalogFailed = false;
      AccessoryCatalog.refresh(ok -> this.catalogFailed = !ok && AccessoryCatalog.current() == null);
   }

   private void fetchPrices() {
      if (System.currentTimeMillis() - ItemPrices.updatedMs() > 300000L) {
         this.pricesFailed = false;
         ItemPrices.refresh(ok -> this.pricesFailed = !ok && ItemPrices.updatedMs() == 0L);
      }
   }

   @Override
   protected void paint(double mouseX, double mouseY) {
      InvItemIcons.beginFrame();
      this.hovered = null;
      float x = this.contentX();
      float w = this.contentW();
      float y = this.headerBottom();
      AccessoryBuyerModule module = AccessoryBuyerModule.I;
      if (module == null) {
         this.line("Accessory Buyer isn't loaded.", x, y, this.theme.textMuted());
      } else {
         AccessoryCatalog catalog = AccessoryCatalog.current();
         if (catalog == null) {
            if (this.catalogFailed) {
               this.line("Couldn't get the list of accessories.", x, y, this.theme.warn());
               this.button(mouseX, mouseY, x, y + this.px(30.0F), this.px(120.0F), this.titleRowH(), "Try again", false, true, () -> this.fetchCatalog());
            } else {
               this.line("Getting the list of accessories…", x, y, this.theme.textMuted());
            }
         } else if (ItemPrices.updatedMs() == 0L) {
            if (this.pricesFailed) {
               this.line("Couldn't get prices.", x, y, this.theme.warn());
               this.button(mouseX, mouseY, x, y + this.px(30.0F), this.px(120.0F), this.titleRowH(), "Try again", false, true, () -> this.fetchPrices());
            } else {
               this.line("Getting prices…", x, y, this.theme.textMuted());
            }
         } else {
            Scan scan = AccessoryStore.current();
            if (scan != null && scan.scannedAt() != 0L) {
               this.rebuild(module, catalog, scan);
               if (this.confirming) {
                  this.confirm(mouseX, mouseY, module, x, y, w);
               } else {
                  y = this.summary(mouseX, mouseY, module, scan, x, y, w);
                  y = this.toolbar(mouseX, mouseY, x, y, w);
                  y = this.columns(x, y, w);
                  float footerH = this.px(40.0F);
                  this.list(mouseX, mouseY, catalog, x, y, w, this.contentBottom() - footerH - y);
                  this.footer(mouseX, mouseY, module, x, this.contentBottom() - footerH + this.px(10.0F), w);
               }
            } else {
               this.line("Your accessories haven't been read on this profile yet.", x, y, this.theme.textBright());
               GuiPaint.text(
                  GuiPaint.fit("Scan opens your Accessory Bag, turns every page, then reads your inventory. Nothing is bought.", w, this.layout.descSize),
                  x,
                  y + this.px(26.0F),
                  this.layout.descSize,
                  this.theme.textMuted()
               );
               this.button(mouseX, mouseY, x, y + this.px(54.0F), this.px(190.0F), this.titleRowH(), "Scan my accessories", true, true, () -> module.scan());
            }
         }
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void rebuild(AccessoryBuyerModule module, AccessoryCatalog catalog, Scan scan) {
      long pricesAt = ItemPrices.updatedMs();
      boolean planStale = this.plan == null
         || catalog != this.builtCatalog
         || scan.scannedAt() != this.builtScanAt
         || scan.owned().size() != this.builtOwned
         || scan.marked().size() != this.builtMarked
         || pricesAt != this.builtPricesAt;
      if (planStale) {
         this.builtCatalog = catalog;
         this.builtScanAt = scan.scannedAt();
         this.builtOwned = scan.owned().size();
         this.builtMarked = scan.marked().size();
         this.builtPricesAt = pricesAt;
         this.plan = AccessoryPlanner.plan(catalog, AccessoryBuyerModule.owned(scan, catalog), scan.marked(), scan.freeSlots(), AccessoryBuyerModule.prices());
         this.builtTab = null;
      }

      if (this.builtTab != this.tab || this.builtOrder != this.order || this.builtTopOnly != this.topOnly) {
         this.builtTab = this.tab;
         this.builtOrder = this.order;
         this.builtTopOnly = this.topOnly;
         List<Row> shown = new ArrayList();
         if (this.tab == Tab.BEST) {
            shown.addAll(this.plan.best());
         } else {
            for (Row row : this.plan.missing()) {
               if (!this.topOnly || row.top()) {
                  shown.add(row);
               }
            }
         }
         Comparator<Row> by = switch (this.order.ordinal()) {
            case 1 -> Comparator.comparingDouble(r -> r.unitPrice() > 0.0 ? r.price() : Double.MAX_VALUE);
            case 2 -> Comparator.comparingInt(r -> -r.mp());
            default -> Comparator.comparingDouble(r -> r.perMp());
         };
         shown.sort(Comparator.comparingInt(r -> r.kind() == Kind.PUT_IN_BAG ? 0 : 1).thenComparing(by));
         this.rows = List.copyOf(shown);
         this.scroll = 0.0F;
      }
   }

   private float summary(double mouseX, double mouseY, AccessoryBuyerModule module, Scan scan, float x, float y, float w) {
      long minutes = Math.max(0L, (System.currentTimeMillis() - scan.scannedAt()) / 60000L);
      String when = minutes == 0L ? "just now" : (minutes < 120L ? minutes + " min ago" : minutes / 60L + " h ago");
      String text = this.plan.currentMp()
         + " MP · "
         + this.plan.freeSlots()
         + " free bag "
         + (this.plan.freeSlots() == 1 ? "slot" : "slots")
         + " · scanned "
         + when;
      this.line(text, x, y, this.theme.textBright());
      this.link(mouseX, mouseY, x + w, y + this.layout.nameSize * 0.5F, "Scan again", false, () -> module.scan());
      return y + this.px(30.0F);
   }

   private float toolbar(double mouseX, double mouseY, float x, float y, float w) {
      float tx = this.tab(mouseX, mouseY, x, y, "Best buys", this.plan.best().size(), Tab.BEST);
      this.tab(mouseX, mouseY, tx + this.px(22.0F), y, "Missing", this.plan.missingFamilies(), Tab.MISSING);
      float h = this.titleRowH();
      float bw = this.px(190.0F);
      this.button(
         mouseX,
         mouseY,
         x + w - bw,
         y - this.px(4.0F),
         bw,
         h,
         "Sort: " + this.order.label,
         false,
         true,
         () -> this.order = Order.values()[(this.order.ordinal() + 1) % Order.values().length]
      );
      if (this.tab == Tab.MISSING) {
         float ow = this.px(150.0F);
         this.button(
            mouseX,
            mouseY,
            x + w - bw - this.px(8.0F) - ow,
            y - this.px(4.0F),
            ow,
            h,
            this.topOnly ? "Top tier only" : "Every tier",
            this.topOnly,
            true,
            () -> this.topOnly = !this.topOnly
         );
      }

      float rowY = y + h + this.px(10.0F);
      if (this.tab != Tab.BEST) {
         return rowY;
      } else {
         float size = this.layout.descSize;
         GuiPaint.text("Plan for", x, GuiPaint.centredY(rowY, h, size), size, this.theme.textMuted());
         float bx = x + GuiPaint.width("Plan for", size) + this.px(10.0F);
         float pw = this.px(56.0F);

         for (int i = 0; i < BUDGETS.length; i++) {
            double coins = BUDGETS[i];
            this.button(mouseX, mouseY, bx, rowY, pw, h, BUDGET_LABELS[i], false, true, () -> this.planFor(coins));
            bx += pw + this.px(6.0F);
         }

         double purse = ScoreboardUtils.purse();
         boolean known = !Double.isNaN(purse) && purse > 0.0;
         this.button(mouseX, mouseY, bx, rowY, this.px(110.0F), h, known ? "Purse " + AutoList.coins(purse) : "Purse", false, known, () -> this.planFor(purse));
         if (!this.picked.isEmpty()) {
            this.link(mouseX, mouseY, x + w, rowY + h * 0.5F, "Clear picks", false, () -> this.picked.clear());
         }

         return rowY + h + this.px(12.0F);
      }
   }

   private float tab(double mouseX, double mouseY, float x, float y, String label, int count, Tab which) {
      float size = this.layout.nameSize;
      float countSize = this.layout.descSize;
      String number = String.valueOf(count);
      float labelW = GuiPaint.width(label, size);
      float w = labelW + this.px(6.0F) + GuiPaint.width(number, countSize);
      float h = size + this.px(10.0F);
      boolean open = this.tab == which;
      boolean over = this.hovering(mouseX, mouseY, x, y, w, h);
      GuiPaint.text(label, x, y, size, !open && !over ? this.theme.textMuted() : this.theme.textBright());
      GuiPaint.text(number, x + labelW + this.px(6.0F), y + (size - countSize), countSize, this.theme.textFaint());
      if (open) {
         GuiPaint.rect(x, y + size + this.px(6.0F), w, Math.max(1.0F, this.px(2.0F)), this.theme.accent());
      }

      this.hit(x, y, w, h, () -> this.tab = which);
      return x + w;
   }

   private float columns(float x, float y, float w) {
      float size = this.layout.descSize;
      int ink = this.theme.textMuted();
      GuiPaint.text("Accessory", x + this.px(52.0F), y, size, ink);
      GuiPaint.textRight("MP", this.mpRight(x, w), y, size, ink);
      GuiPaint.textRight("Price", this.priceRight(x, w), y, size, ink);
      GuiPaint.textRight("Per MP", this.perRight(x, w), y, size, ink);
      float bottom = y + size + this.px(8.0F);
      GuiPaint.hairline(x, bottom, w, this.theme.hairline());
      return bottom + this.px(2.0F);
   }

   private float perRight(float x, float w) {
      return x + w - this.px(140.0F);
   }

   private float priceRight(float x, float w) {
      return this.perRight(x, w) - this.px(96.0F);
   }

   private float mpRight(float x, float w) {
      return this.priceRight(x, w) - this.px(96.0F);
   }

   private void list(double mouseX, double mouseY, AccessoryCatalog catalog, float x, float y, float w, float viewH) {
      if (this.rows.isEmpty()) {
         this.line(
            this.tab == Tab.BEST ? "Nothing to buy: every accessory you're missing is unpriced or can't be bought." : "You're not missing any accessory.",
            x,
            y + this.px(8.0F),
            this.theme.textMuted()
         );
      } else {
         float rowH = this.px(36.0F);
         float contentHeight = this.rows.size() * rowH;
         this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, contentHeight - viewH), this.scroll));
         SkijaRenderer.pushScissor(x - this.px(8.0F), y, w + this.px(16.0F), viewH);
         float rowY = y - this.scroll;
         boolean pointerInList = mouseY >= y && mouseY <= y + viewH;

         for (Row row : this.rows) {
            if (rowY + rowH >= y && rowY <= y + viewH) {
               boolean over = pointerInList && this.hovering(mouseX, mouseY, x - this.px(8.0F), rowY, w + this.px(16.0F), rowH);
               if (over) {
                  this.hovered = row;
               }

               boolean live = rowY >= y - 0.5F && rowY + rowH <= y + viewH + 0.5F;
               this.row(mouseX, mouseY, catalog, x, rowY, w, rowH, row, over, live);
            }

            rowY += rowH;
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(x + w + this.px(4.0F), y, this.px(2.5F), viewH, contentHeight, this.scroll, this.theme.accent(0.5F));
      }
   }

   private void row(double mouseX, double mouseY, AccessoryCatalog catalog, float x, float y, float w, float h, Row row, boolean over, boolean live) {
      if (over) {
         GuiPaint.round(x - this.px(8.0F), y + this.px(1.0F), w + this.px(16.0F), h - this.px(2.0F), this.px(4.0F), this.theme.rowHover());
      }

      float box = this.px(16.0F);
      float boxY = y + (h - box) * 0.5F;
      if (checkable(row)) {
         boolean on = this.isPicked(row);
         GuiPaint.round(x, boxY, box, box, this.px(3.0F), on ? this.theme.accent() : this.theme.field());
         GuiPaint.border(x, boxY, box, box, this.px(3.0F), Math.max(1.0F, this.layout.unit), on ? this.theme.accent() : this.theme.fieldBorder());
         if (live) {
            this.hit(x - this.px(4.0F), y, box + this.px(8.0F), h, () -> this.toggle(catalog, row));
         }
      }

      float iconSize = h * 0.7F;
      this.drawIcon(row.kind() == Kind.RECOMB ? "RECOMBOBULATOR_3000" : row.id(), x + box + this.px(10.0F), y + (h - iconSize) * 0.5F, iconSize);
      float size = this.layout.nameSize;
      float textY = GuiPaint.centredY(y, h, size);
      float nameX = x + this.px(52.0F);
      float nameRight = this.mpRight(x, w) - this.px(60.0F);
      String name = name(row);
      int ink = row.kind() == Kind.CANT_BUY
         ? this.theme.textMuted()
         : (row.rarity() == null ? this.theme.textBright() : 0xFF000000 | ItemRarityModule.colourOf(row.rarity().name().toLowerCase(Locale.ROOT)));
      GuiPaint.text(GuiPaint.fit(name, nameRight - nameX, size), nameX, textY, size, ink);
      float tx = nameX + Math.min(GuiPaint.width(name, size), nameRight - nameX) + this.px(8.0F);
      float small = this.layout.descSize;
      float smallY = GuiPaint.centredY(y, h, small);
      String tag = this.tag(row);
      if (tag != null) {
         boolean warn = row.requirement() != null && row.kind() == Kind.BUY;
         GuiPaint.text(GuiPaint.fit(tag, Math.max(0.0F, nameRight - tx), small), tx, smallY, small, warn ? this.theme.warn() : this.theme.textMuted());
      }

      if (row.mp() > 0) {
         GuiPaint.textRight("+" + row.mp(), this.mpRight(x, w), textY, size, this.theme.text());
      }

      String price = row.unitPrice() > 0.0 ? AutoList.coins(row.price()) : (row.kind() == Kind.PUT_IN_BAG ? "owned" : "—");
      GuiPaint.textRight(price, this.priceRight(x, w), textY, size, this.theme.text());
      double per = row.perMp();
      GuiPaint.textRight(
         Double.isFinite(per) && row.kind() != Kind.PUT_IN_BAG ? AutoList.coins(per) : "—", this.perRight(x, w), textY, size, this.theme.textBright()
      );
      if (live) {
         float right = x + w;
         if (this.tab == Tab.MISSING && (row.kind() == Kind.BUY || row.kind() == Kind.CANT_BUY)) {
            right = this.link(mouseX, mouseY, right, y + h * 0.5F, "I have it", false, () -> AccessoryStore.mark(row.id(), true)) - this.px(14.0F);
         }

         if (row.kind() == Kind.BUY && row.unitPrice() > 0.0 || row.kind() == Kind.RECOMB) {
            this.link(mouseX, mouseY, right, y + h * 0.5F, "Open", false, () -> this.open(row));
         }
      }

      GuiPaint.hairline(x, y + h - 1.0F, w, this.theme.hairline());
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static String name(Row row) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$accessories$AccessoryPlanner$Kind[row.kind().ordinal()]) {
         case 1 -> row.key().equals("recomb:HEGEMONY_ARTIFACT")
            ? "Recombobulate " + row.name()
            : "Recombobulate " + row.count() + " " + row.name().toLowerCase(Locale.ROOT) + (row.count() == 1 ? " accessory" : " accessories");
         case 2, 3 -> row.name() + " → " + row.rarity().label;
         default -> row.name();
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private String tag(Row row) {
      if (row.requirement() != null) {
         return "needs " + row.requirement();
      } else {
         return switch (1.$SwitchMap$com$notmeower$client$impl$accessories$AccessoryPlanner$Kind[row.kind().ordinal()]) {
            case 1 -> {
               Integer chosen = (Integer)this.picked.get(row.key());
               yield chosen != null && chosen < row.count() ? chosen + " of them picked · Bazaar, you apply them" : "Bazaar, you apply them";
            }
            case 2 -> "Thunder in a Bottle, you apply them";
            case 3 -> "earned in game";
            case 4 -> "in your inventory: put it in your bag";
            case 5 -> "can't be bought";
            default -> row.unitPrice() <= 0.0
               ? "no price"
               : (
                  row.after() != null
                     ? "after " + this.nameOf(row.after()) + ", selling it"
                     : (row.replaces() != null && row.resale() > 0.0 ? "sells your " + this.nameOf(row.replaces()) : null)
               );
         };
      }
   }

   private String nameOf(String id) {
      AccessoryCatalog catalog = AccessoryCatalog.current();
      Accessory accessory = catalog == null ? null : catalog.get(id);
      return accessory == null ? id : accessory.name();
   }

   private void footer(double mouseX, double mouseY, AccessoryBuyerModule module, float x, float y, float w) {
      GuiPaint.hairline(x, y - this.px(8.0F), w, this.theme.hairline());
      float h = this.titleRowH();
      float bw = this.px(130.0F);
      Totals totals = this.totals();
      this.button(mouseX, mouseY, x + w - bw, y - this.px(2.0F), bw, h, "Buy picked", true, totals.count > 0, () -> this.confirming = true);
      String text;
      if (this.hovered != null) {
         text = this.breakdown(this.hovered);
      } else if (totals.count > 0) {
         text = totals.count + " picked · +" + totals.mp + " MP · " + AutoList.coins(totals.cost) + " now · " + AutoList.coins(totals.after) + " after selling";
      } else {
         long minutes = Math.max(0L, (System.currentTimeMillis() - ItemPrices.updatedMs()) / 60000L);
         text = "Tick what to buy, or Plan for a budget · lowest BIN and Bazaar prices, " + (minutes == 0L ? "just now" : minutes + " min old");
      }

      float size = this.layout.descSize;
      GuiPaint.text(GuiPaint.fit(text, w - bw - this.px(16.0F), size), x, GuiPaint.centredY(y - this.px(2.0F), h, size), size, this.theme.textMuted());
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private String breakdown(Row row) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$accessories$AccessoryPlanner$Kind[row.kind().ordinal()]) {
         case 1 -> AutoList.coins(row.unitPrice()) + " a Recombobulator on the Bazaar, +" + row.unitMp() + " MP each once applied at an anvil.";
         case 2 -> "Thunder in a Bottle to take your Pulse Ring up a rarity, about " + AutoList.coins(row.price()) + ". You apply them.";
         case 3 -> row.name() + " rises a rarity by playing, not by buying.";
         case 4 -> row.name() + " is in your inventory. In your bag it adds " + row.unitMp() + " MP.";
         case 5 -> row.name() + " can't be bought on the Auction House: soulbound, or not allowed there.";
         case 6 -> row.unitPrice() <= 0.0
            ? row.name() + " has no price on the Auction House right now."
            : "Buy "
               + row.name()
               + " for "
               + AutoList.coins(row.price())
               + (row.resale() > 0.0 ? ", sell your " + this.nameOf(row.replaces()) + " for " + AutoList.coins(row.resale()) + " after fees" : "")
               + ": +"
               + row.unitMp()
               + " MP"
               + (row.newSlot() ? ", one bag slot" : "")
               + (row.requirement() != null ? ". It only counts once you have " + row.requirement() : "");
         default -> throw new MatchException(null, null);
      };
   }

   private static boolean checkable(Row row) {
      return (row.kind() == Kind.BUY || row.kind() == Kind.RECOMB) && row.unitPrice() > 0.0 && row.unitMp() > 0;
   }

   private boolean isPicked(Row row) {
      return this.picked.containsKey(row.kind() == Kind.RECOMB ? row.key() : "acc:" + row.id());
   }

   private void toggle(AccessoryCatalog catalog, Row row) {
      if (row.kind() == Kind.RECOMB) {
         if (this.picked.remove(row.key()) == null) {
            this.picked.put(row.key(), row.count());
         }
      } else {
         String key = "acc:" + row.id();
         if (this.picked.remove(key) == null) {
            Family family = catalog.familyOf(row.id());
            if (family != null) {
               for (List<String> tier : family.tiers()) {
                  for (String id : tier) {
                     this.picked.remove("acc:" + id);
                  }
               }
            }

            this.picked.put(key, 1);
         }
      }
   }

   private void planFor(double coins) {
      this.picked.clear();

      for (Pick pick : this.plan.budget(coins)) {
         if (pick.key().startsWith("recomb:")) {
            this.picked.put(pick.key(), pick.count());
         } else {
            this.picked.put("acc:" + pick.id(), 1);
         }
      }
   }

   private Totals totals() {
      int count = 0;
      int mp = 0;
      double cost = 0.0;
      double after = 0.0;

      for (Map$Entry<String, Integer> entry : this.picked.entrySet()) {
         Row row = this.rowFor(entry.getKey());
         if (row != null) {
            int n = row.kind() == Kind.RECOMB ? entry.getValue() : 1;
            count++;
            mp += row.unitMp() * n;
            cost += row.unitPrice() * n;
            after += row.unitPrice() * n - (row.kind() == Kind.RECOMB ? 0.0 : row.resale());
         }
      }

      return new Totals(count, mp, cost, after);
   }

   private Row rowFor(String key) {
      if (key.startsWith("recomb:")) {
         for (Row row : this.plan.best()) {
            if (row.key().equals(key)) {
               return row;
            }
         }

         return null;
      } else {
         String id = key.substring("acc:".length());

         for (Row rowx : this.plan.missing()) {
            if (rowx.id().equals(id)) {
               return rowx;
            }
         }

         return null;
      }
   }

   private void confirm(double mouseX, double mouseY, AccessoryBuyerModule module, float x, float y, float w) {
      List<Item> items = this.items(module.overpay());
      double total = 0.0;
      double planned = 0.0;

      for (Item item : items) {
         total += item.cap() * item.count();
         planned += item.planned() * item.count();
      }

      this.line(
         "Buy " + items.size() + (items.size() == 1 ? " thing" : " things") + " for about " + AutoList.coins(planned) + "?", x, y, this.theme.textBright()
      );
      float size = this.layout.descSize;
      GuiPaint.text(
         GuiPaint.fit(
            "Each is skipped if it costs more than "
               + Math.round(module.overpay() * 100.0)
               + "% over its price here, so at most "
               + AutoList.coins(total)
               + " in all.",
            w,
            size
         ),
         x,
         y + this.px(26.0F),
         size,
         this.theme.textMuted()
      );
      double purse = ScoreboardUtils.purse();
      if (!Double.isNaN(purse)) {
         boolean short_ = purse < planned;
         GuiPaint.text(
            "Your purse: " + AutoList.coins(purse) + (short_ ? ", not enough for all of it" : ""),
            x,
            y + this.px(46.0F),
            size,
            short_ ? this.theme.warn() : this.theme.textMuted()
         );
      }

      float ly = y + this.px(76.0F);
      int shown = 0;

      for (Item item : items) {
         if (ly > this.contentBottom() - this.px(70.0F)) {
            GuiPaint.text("and " + (items.size() - shown) + " more", x, ly, size, this.theme.textMuted());
            break;
         }

         String what = item.bazaar() ? item.count() + " × " + item.name() : item.name();
         GuiPaint.text(GuiPaint.fit(what, w - this.px(120.0F), this.layout.nameSize), x, ly, this.layout.nameSize, this.theme.text());
         GuiPaint.textRight(AutoList.coins(item.planned() * item.count()), x + w, ly, this.layout.nameSize, this.theme.textBright());
         ly += this.px(24.0F);
         shown++;
      }

      float by = this.contentBottom() - this.titleRowH();
      double cap = total;
      this.button(mouseX, mouseY, x, by, this.px(120.0F), this.titleRowH(), "Start", true, !items.isEmpty(), () -> {
         this.confirming = false;
         module.buy(items, cap);
      });
      this.button(mouseX, mouseY, x + this.px(130.0F), by, this.px(100.0F), this.titleRowH(), "Back", false, true, () -> this.confirming = false);
   }

   private List<Item> items(double overpay) {
      List<Row> chosen = new ArrayList();
      Map<Row, Integer> counts = new LinkedHashMap();

      for (Map$Entry<String, Integer> entry : this.picked.entrySet()) {
         Row row = this.rowFor(entry.getKey());
         if (row != null) {
            chosen.add(row);
            counts.put(row, entry.getValue());
         }
      }

      chosen.sort(Comparator.comparingDouble(r -> r.perMp()));
      AccessoryPlanner$Prices prices = AccessoryBuyerModule.prices();
      List<Item> out = new ArrayList();

      for (Row row : chosen) {
         boolean recomb = row.kind() == Kind.RECOMB;
         String id = recomb ? "RECOMBOBULATOR_3000" : row.id();
         double price = prices.buy(id);
         if (!(price <= 0.0)) {
            int count = recomb ? (Integer)counts.get(row) : 1;
            out.add(
               new Item(
                  id,
                  recomb ? "Recombobulator 3000" : row.name(),
                  row.rarity(),
                  count,
                  price,
                  price * (1.0 + overpay),
                  recomb,
                  !recomb && row.newSlot(),
                  row.unitMp()
               )
            );
         }
      }

      return out;
   }

   private void open(Row row) {
      AccessoryBuyerModule module = AccessoryBuyerModule.I;
      if (module != null) {
         module.open(row.kind() == Kind.RECOMB ? "RECOMBOBULATOR_3000" : row.id(), row.name());
      }
   }

   private void drawIcon(String id, float x, float y, float size) {
      Icon icon = InvItemIcons.icon(id);
      if (icon != null && icon.image() != null) {
         SkijaRenderer.imageRect(icon.image(), icon.x(), icon.y(), icon.w(), icon.h(), x, y, size, size, 0.0F);
         if (icon.hat()) {
            SkijaRenderer.imageRect(icon.image(), 40.0F, 8.0F, 8.0F, 8.0F, x, y, size, size, 0.0F);
         }
      }
   }

   private void line(String text, float x, float y, int colour) {
      GuiPaint.text(GuiPaint.fit(text, this.contentW(), this.layout.nameSize), x, y, this.layout.nameSize, colour);
   }

   @Override
   protected void scrolled(double mouseX, double mouseY, double amount) {
      this.scroll = Math.max(0.0F, this.scroll - (float)amount * this.px(24.0F));
   }
}
