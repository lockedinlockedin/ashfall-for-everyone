package com.notmeower.client.gui;

import com.notmeower.client.gui.MinionPlanScreen.1;
import com.notmeower.client.gui.MinionPlanScreen.Mode;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.impl.minions.CraftedMinions;
import com.notmeower.client.impl.minions.MinionData;
import com.notmeower.client.impl.minions.MinionData$Table;
import com.notmeower.client.impl.minions.MinionPlanner;
import com.notmeower.client.impl.minions.MinionData.Type;
import com.notmeower.client.impl.minions.MinionPlanner.Cell;
import com.notmeower.client.impl.minions.MinionPlanner.Chain;
import com.notmeower.client.impl.minions.MinionPlanner.Plan;
import com.notmeower.client.impl.minions.MinionPlanner.Prepared;
import com.notmeower.client.impl.modules.macros.MinionMakerModule;
import com.notmeower.client.impl.modules.skyblock.AutoList;
import com.notmeower.client.impl.utils.ItemPrices;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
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
public final class MinionPlanScreen extends InvMacroPanel {
   private static final long PRICES_MAX_AGE_MS = 300000L;
   private static final double[] BUDGETS = new double[]{
      50000.0, 100000.0, 250000.0, 500000.0, 1000000.0, 2500000.0, 5000000.0, 1.0E7, 2.5E7, 5.0E7, 1.0E8, 2.5E8
   };
   private static Mode mode = Mode.CHEAPEST;
   private static int wanted;
   private static int budgetRung = 4;
   private static final Map<String, Integer> TARGETS = new HashMap();
   private static boolean autoReadTried;
   private boolean confirming;
   private boolean pricesFailed;
   private float scroll;
   private Prepared prepared;
   private long builtPricesAt = -1L;
   private long builtReadAt = -1L;
   private Plan plan = Plan.EMPTY;
   private List<String> unreachable = List.of();
   private boolean planDirty = true;
   private List<Integer> order = List.of();
   private String hoverText;

   public MinionPlanScreen(Screen parent) {
      super("Minion Planner", parent);
      this.fetchPrices();
   }

   @Override
   protected String title() {
      return "Minion Planner";
   }

   @Override
   protected String motionKey() {
      return "minionplan";
   }

   private void fetchPrices() {
      if (System.currentTimeMillis() - ItemPrices.updatedMs() > 300000L) {
         this.pricesFailed = false;
         ItemPrices.refresh(ok -> this.pricesFailed = !ok && ItemPrices.updatedMs() == 0L);
      }
   }

   @Override
   protected void paint(double mouseX, double mouseY) {
      this.hoverText = null;
      this.presetButtons(mouseX, mouseY);
      float x = this.contentX();
      float w = this.contentW();
      float y = this.headerBottom();
      MinionData$Table table = MinionData.get();
      if (table.types().isEmpty()) {
         this.line("The minion list didn't load.", x, y, this.theme.warn());
      } else if (!CraftedMinions.complete()) {
         if (!autoReadTried && MinionMakerModule.I != null && !MinionMakerModule.I.busy()) {
            autoReadTried = true;
            MinionMakerModule.I.readCrafted();
         }

         boolean reading = MinionMakerModule.I != null && MinionMakerModule.I.busy();
         this.line(reading ? "Reading your minions…" : "Your crafted minions couldn't be read.", x, y, this.theme.text());
         if (!reading) {
            this.line("It reads the Crafted Minions menu, in SkyBlock.", x, y + this.px(22.0F), this.theme.textMuted());
            this.button(mouseX, mouseY, x, y + this.px(52.0F), this.px(170.0F), this.titleRowH(), "Read again", true, true, this::readMinions);
         }
      } else if (ItemPrices.updatedMs() == 0L) {
         if (this.pricesFailed) {
            this.line("Couldn't get Bazaar prices.", x, y, this.theme.warn());
            this.button(mouseX, mouseY, x, y + this.px(30.0F), this.px(120.0F), this.titleRowH(), "Try again", false, true, this::fetchPrices);
         } else {
            this.line("Getting Bazaar prices…", x, y, this.theme.textMuted());
         }
      } else {
         this.rebuild(table);
         y = this.summary(mouseX, mouseY, x, y, w);
         float gridW = this.gridWidth();
         float bottom = this.contentBottom() - this.px(26.0F);
         this.grid(mouseX, mouseY, x, y, gridW, bottom - y);
         float listX = x + gridW + this.px(28.0F);
         this.planList(mouseX, mouseY, listX, y, x + w - listX, bottom - y);
         this.footer(x, this.contentBottom() - this.px(14.0F), w);
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void rebuild(MinionData$Table table) {
      long pricesAt = ItemPrices.updatedMs();
      long readAt = CraftedMinions.readAt();
      if (this.prepared == null || pricesAt != this.builtPricesAt || readAt != this.builtReadAt) {
         this.builtPricesAt = pricesAt;
         this.builtReadAt = readAt;
         this.prepared = MinionPlanner.prepare(
            table, CraftedMinions.owned(Minecraft.getInstance()), id -> ItemPrices.onBazaar(id) ? ItemPrices.buyPrice(id) : 0.0
         );
         this.planDirty = true;
      }

      if (this.planDirty) {
         this.planDirty = false;
         this.confirming = false;
         List<String> missed = new ArrayList();

         this.plan = switch (mode.ordinal()) {
            case 0 -> this.prepared.cheapest(this.target());
            case 1 -> this.prepared.mostXp(BUDGETS[budgetRung]);
            case 2 -> {
               Map<String, Set<Integer>> picks = new HashMap();
               TARGETS.forEach((type, tier) -> picks.put(type, Set.of(tier)));
               yield this.prepared.custom(picks, missed);
            }
            default -> throw new MatchException(null, null);
         };
         this.unreachable = List.copyOf(missed);
         this.order = this.ordered(table);
      }
   }

   private int target() {
      if (wanted > 0) {
         return Math.min(wanted, Math.max(1, this.prepared.maxGain()));
      } else {
         int uniques = this.prepared.owned().uniques();
         int next = MinionPlanner.nextSlotAt(uniques);
         return next < 0 ? 1 : next - uniques;
      }
   }

   private List<Integer> ordered(MinionData$Table table) {
      List<Type> types = table.types();
      double[] next = new double[types.size()];

      for (int i = 0; i < types.size(); i++) {
         next[i] = Double.POSITIVE_INFINITY;

         for (int tier = 1; tier <= 12; tier++) {
            Cell cell = this.prepared.cell(i, tier);
            if (cell == Cell.OPEN || cell == Cell.UNKNOWN) {
               next[i] = this.prepared.tierCost(i, tier) + (cell == Cell.UNKNOWN ? 1.0E15 : 0.0);
               break;
            }
         }
      }

      List<Integer> out = new ArrayList();

      for (int i = 0; i < types.size(); i++) {
         out.add(i);
      }

      out.sort(Comparator.comparingInt(ix -> this.plan.chainOf(((Type)types.get(ix)).id()) == null ? 1 : 0).thenComparingDouble(ix -> {
         Chain chain = this.plan.chainOf(((Type)types.get(ix)).id());
         return chain != null ? chain.perUnique() : next[ix];
      }).thenComparing(ix -> ((Type)types.get(ix)).name()));
      return List.copyOf(out);
   }

   private void presetButtons(double mouseX, double mouseY) {
      float h = this.titleRowH();
      float y = this.titleRowY();
      float gap = this.px(8.0F);
      float right = this.contentX() + this.contentW();
      right = this.presetButton(mouseX, mouseY, right, y, h, "Custom", Mode.CUSTOM) - gap;
      right = this.presetButton(mouseX, mouseY, right, y, h, "Most SkyBlock XP", Mode.XP) - gap;
      this.presetButton(mouseX, mouseY, right, y, h, "Cheapest", Mode.CHEAPEST);
   }

   private float presetButton(double mouseX, double mouseY, float right, float y, float h, String label, Mode which) {
      float w = Math.max(this.px(96.0F), GuiPaint.width(label, this.layout.fieldSize) + this.px(28.0F));
      this.button(mouseX, mouseY, right - w, y, w, h, label, mode == which, true, () -> this.setMode(which));
      return right - w;
   }

   private void setMode(Mode next) {
      if (next == Mode.CUSTOM && mode != Mode.CUSTOM) {
         this.adoptPlan();
      }

      mode = next;
      this.planDirty = true;
   }

   private void adoptPlan() {
      TARGETS.clear();

      for (Chain chain : this.plan.chains()) {
         TARGETS.put(chain.type().id(), chain.end());
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private float summary(double mouseX, double mouseY, float x, float y, float w) {
      int uniques = this.prepared.owned().uniques();
      int next = MinionPlanner.nextSlotAt(uniques);
      String where = uniques + " crafted · " + MinionPlanner.slots(uniques) + " slots" + (next < 0 ? "" : " · " + (next - uniques) + " more for the next");
      this.line(where, x, y, this.theme.textBright());
      long minute = Math.max(0L, (System.currentTimeMillis() - ItemPrices.updatedMs()) / 60000L);
      GuiPaint.textRight("Bazaar prices, " + (minute == 0L ? "just now" : minute + " min old"), x + w, y, this.layout.descSize, this.theme.textMuted());
      float rowY = y + this.px(28.0F);
      float h = this.titleRowH();
      switch (mode.ordinal()) {
         case 0:
            this.stepper(mouseX, mouseY, x, rowY, h, "New minions", String.valueOf(this.target()), () -> {
               wanted = Math.max(1, this.target() - 1);
               this.planDirty = true;
            }, () -> {
               wanted = Math.min(Math.max(1, this.prepared.maxGain()), this.target() + 1);
               this.planDirty = true;
            });
            break;
         case 1:
            this.stepper(mouseX, mouseY, x, rowY, h, "Budget", AutoList.coins(BUDGETS[budgetRung]), () -> {
               budgetRung = Math.max(0, budgetRung - 1);
               this.planDirty = true;
            }, () -> {
               budgetRung = Math.min(BUDGETS.length - 1, budgetRung + 1);
               this.planDirty = true;
            });
            break;
         case 2:
            GuiPaint.text(
               "Click a tier to aim a line at it; the tiers below come with it.",
               x,
               GuiPaint.centredY(rowY, h, this.layout.descSize),
               this.layout.descSize,
               this.theme.textMuted()
            );
            this.link(mouseX, mouseY, x + w, rowY + h * 0.5F, "Clear", false, () -> {
               TARGETS.clear();
               this.planDirty = true;
            });
      }

      return rowY + h + this.px(16.0F);
   }

   private void stepper(double mouseX, double mouseY, float x, float y, float h, String label, String value, Runnable down, Runnable up) {
      float size = this.layout.descSize;
      GuiPaint.text(label, x, GuiPaint.centredY(y, h, size), size, this.theme.textMuted());
      float bx = x + GuiPaint.width(label, size) + this.px(10.0F);
      this.button(mouseX, mouseY, bx, y, h, h, "-", false, true, down);
      float valueW = Math.max(this.px(44.0F), GuiPaint.width(value, this.layout.fieldSize) + this.px(12.0F));
      GuiPaint.text(
         value,
         bx + h + (valueW - GuiPaint.width(value, this.layout.fieldSize)) * 0.5F,
         GuiPaint.centredY(y, h, this.layout.fieldSize),
         this.layout.fieldSize,
         this.theme.textBright()
      );
      this.button(mouseX, mouseY, bx + h + valueW, y, h, h, "+", false, true, up);
   }

   private float nameW() {
      return this.px(104.0F);
   }

   private float cellW() {
      return this.px(26.0F);
   }

   private float gridWidth() {
      return this.nameW() + this.cellW() * 12.0F;
   }

   private void grid(double mouseX, double mouseY, float x, float y, float w, float viewH) {
      float size = this.layout.descSize;

      for (int tier = 1; tier <= 12; tier++) {
         String roman = MinionData.roman(tier);
         float cx = x + this.nameW() + this.cellW() * (tier - 1);
         GuiPaint.text(roman, cx + (this.cellW() - GuiPaint.width(roman, size)) * 0.5F, y, size, this.theme.textMuted());
      }

      float top = y + size + this.px(8.0F);
      GuiPaint.hairline(x, top - this.px(3.0F), w, this.theme.hairline());
      viewH -= top - y;
      float rowH = this.px(22.0F);
      float contentHeight = this.order.size() * rowH;
      this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, contentHeight - viewH), this.scroll));
      boolean pointerIn = mouseY >= top && mouseY <= top + viewH;
      SkijaRenderer.pushScissor(x - this.px(4.0F), top, w + this.px(8.0F), viewH);
      float rowY = top - this.scroll;

      for (int index : this.order) {
         if (rowY + rowH >= top && rowY <= top + viewH) {
            boolean live = rowY >= top - 0.5F && rowY + rowH <= top + viewH + 0.5F;
            this.row(mouseX, mouseY, x, rowY, rowH, index, pointerIn, live);
         }

         rowY += rowH;
      }

      SkijaRenderer.popScissor();
      GuiPaint.scrollThumb(x + w + this.px(6.0F), top, this.px(2.5F), viewH, contentHeight, this.scroll, this.theme.accent(0.5F));
   }

   private void row(double mouseX, double mouseY, float x, float y, float h, int index, boolean pointerIn, boolean live) {
      Type type = (Type)this.prepared.table().types().get(index);
      Chain chain = this.plan.chainOf(type.id());
      float size = this.layout.descSize;
      int nameInk = chain != null ? this.theme.textBright() : (this.known(index) ? this.theme.text() : this.theme.textFaint());
      GuiPaint.text(GuiPaint.fit(type.name(), this.nameW() - this.px(8.0F), size), x, GuiPaint.centredY(y, h, size), size, nameInk);
      float pad = this.px(2.0F);

      for (int tier = 1; tier <= 12; tier++) {
         float cx = x + this.nameW() + this.cellW() * (tier - 1) + pad;
         float cy = y + pad;
         float cw = this.cellW() - pad * 2.0F;
         float ch = h - pad * 2.0F;
         Cell cell = this.prepared.cell(index, tier);
         boolean inChain = chain != null && tier > chain.start() && tier <= chain.end();
         boolean over = pointerIn && this.hovering(mouseX, mouseY, cx, cy, cw, ch);
         this.cell(cx, cy, cw, ch, tier, cell, inChain, over);
         if (this.prepared.owned().held(type.id()).contains(tier)) {
            float dot = Math.max(2.0F, this.px(2.6F));
            GuiPaint.round(cx + cw - dot * 1.6F, cy + dot * 0.6F, dot, dot, dot * 0.5F, this.theme.accent());
         }

         if (over) {
            this.hoverText = this.describe(index, type, tier, cell, inChain);
         }

         if (live && (cell == Cell.OPEN || cell == Cell.UNKNOWN)) {
            String id = type.id();
            int picked = tier;
            this.hit(cx, cy, cw, ch, () -> this.aim(id, picked));
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void cell(float x, float y, float w, float h, int tier, Cell cell, boolean inChain, boolean over) {
      float radius = this.px(3.0F);
      float size = this.layout.descSize * 0.86F;
      String roman = MinionData.roman(tier);
      if (inChain && cell != Cell.CRAFTED) {
         GuiPaint.round(x, y, w, h, radius, over ? this.theme.accent() : this.theme.accent(0.85F));
         GuiPaint.text(roman, x + (w - GuiPaint.width(roman, size)) * 0.5F, GuiPaint.centredY(y, h, size), size, this.theme.onAccent());
      } else {
         switch (1.$SwitchMap$com$notmeower$client$impl$minions$MinionPlanner$Cell[cell.ordinal()]) {
            case 1:
               GuiPaint.round(x, y, w, h, radius, inChain ? tint(this.theme.warn(), 102) : this.theme.field());
               GuiPaint.check(x + w * 0.5F, y + h * 0.45F, h * 0.42F, Math.max(1.0F, this.px(1.4F)), inChain ? this.theme.warn() : this.theme.textMuted());
               break;
            case 2:
            case 3:
               if (over) {
                  GuiPaint.round(x, y, w, h, radius, this.theme.fieldHover());
               }

               GuiPaint.border(
                  x, y, w, h, radius, Math.max(1.0F, this.layout.unit), cell == Cell.OPEN ? this.theme.fieldBorderActive() : this.theme.fieldBorder()
               );
               if (cell == Cell.UNKNOWN) {
                  GuiPaint.text("?", x + (w - GuiPaint.width("?", size)) * 0.5F, GuiPaint.centredY(y, h, size), size, this.theme.textFaint());
               }
               break;
            case 4:
               GuiPaint.text(
                  "npc", x + (w - GuiPaint.width("npc", size * 0.8F)) * 0.5F, GuiPaint.centredY(y, h, size * 0.8F), size * 0.8F, this.theme.textFaint()
               );
               break;
            case 5:
               GuiPaint.text("–", x + (w - GuiPaint.width("–", size)) * 0.5F, GuiPaint.centredY(y, h, size), size, this.theme.textFaint());
            case 6:
         }
      }
   }

   private static int tint(int colour, int alpha) {
      return colour & 16777215 | alpha << 24;
   }

   private boolean known(int index) {
      return this.prepared.owned().known(((Type)this.prepared.table().types().get(index)).id());
   }

   private String describe(int index, Type type, int tier, Cell cell, boolean inChain) {
      String name = type.name() + " " + MinionData.roman(tier);
      String price = Double.isNaN(this.prepared.tierCost(index, tier)) ? "" : " · " + AutoList.coins(this.prepared.tierCost(index, tier));
      int xp = this.prepared.table().xp(tier);
      String have = this.prepared.owned().held(type.id()).contains(tier) ? " · you have one to build on" : "";
      return this.describeCell(index, type, tier, cell, inChain, name, price, xp) + have;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private String describeCell(int index, Type type, int tier, Cell cell, boolean inChain, String name, String price, int xp) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$minions$MinionPlanner$Cell[cell.ordinal()]) {
         case 1 -> name + " · crafted" + (inChain ? ", made again on the way" + price : "");
         case 2 -> name + price + " · +" + xp + " SkyBlock XP" + (inChain ? " · in the plan" : "");
         case 3 -> name
            + price
            + " · nothing crafted of this line yet, so its recipes may be locked"
            + (type.requires().isEmpty() ? "" : " (needs " + type.requires() + ")");
         case 4 -> name + " · no recipe: bought from an NPC";
         case 5 -> name + " · " + this.prepared.why(index, tier);
         case 6 -> type.name() + " stops at " + MinionData.roman(type.maxTier());
         default -> throw new MatchException(null, null);
      };
   }

   private void aim(String type, int tier) {
      if (mode != Mode.CUSTOM) {
         this.adoptPlan();
         mode = Mode.CUSTOM;
      }

      Integer current = (Integer)TARGETS.get(type);
      if (current != null && current == tier) {
         TARGETS.remove(type);
         int index = this.prepared.table().types().indexOf(this.prepared.table().type(type));

         for (int below = tier - 1; below >= 1; below--) {
            Cell cell = this.prepared.cell(index, below);
            if (cell == Cell.OPEN || cell == Cell.UNKNOWN) {
               TARGETS.put(type, below);
               break;
            }
         }
      } else {
         TARGETS.put(type, tier);
      }

      this.planDirty = true;
   }

   private void planList(double mouseX, double mouseY, float x, float y, float w, float h) {
      float size = this.layout.descSize;
      float name = this.layout.nameSize;
      GuiPaint.text("Plan", x, y, name, this.theme.textBright());
      y += name + this.px(10.0F);
      if (this.plan.chains().isEmpty()) {
         String why = mode == Mode.CUSTOM
            ? "Click tiers in the grid to plan them."
            : (mode == Mode.XP ? "Nothing fits in this budget." : "Nothing left to craft.");
         GuiPaint.text(GuiPaint.fit(why, w, size), x, y, size, this.theme.textMuted());
      } else {
         float step = size + this.px(8.0F);
         float totalsH = step * 5.0F + this.px(16.0F) + this.titleRowH() + this.px(12.0F);
         float rowH = size + size * 0.9F + this.px(16.0F);
         int room = Math.max(1, (int)((h - totalsH - (name + this.px(10.0F))) / rowH));
         int shown = 0;

         for (Chain chain : this.plan.chains()) {
            if (shown == room - 1 && this.plan.chains().size() > room) {
               GuiPaint.text("… and " + (this.plan.chains().size() - shown) + " more lines", x, y, size, this.theme.textMuted());
               y += rowH;
               break;
            }

            String tiers = MinionData.roman(chain.start() + 1) + (chain.end() > chain.start() + 1 ? "–" + MinionData.roman(chain.end()) : "");
            GuiPaint.text(GuiPaint.fit(chain.type().name() + " " + tiers, w * 0.7F, size), x, y, size, this.theme.text());
            GuiPaint.textRight(AutoList.coins(chain.cost()), x + w, y, size, this.theme.textBright());
            String detail = chain.gain()
               + " new · +"
               + chain.xp()
               + " XP"
               + (chain.start() > 0 ? " · from your " + MinionData.roman(chain.start()) : "")
               + (chain.end() - chain.start() > chain.gain() ? " · remakes " + (chain.end() - chain.start() - chain.gain()) + " crafted" : "");
            GuiPaint.text(GuiPaint.fit(detail, w, size * 0.9F), x, y + size + this.px(4.0F), size * 0.9F, this.theme.textMuted());
            y += rowH;
            shown++;
         }

         y += this.px(6.0F);
         GuiPaint.hairline(x, y, w, this.theme.hairline());
         y += this.px(10.0F);
         int uniques = this.prepared.owned().uniques();
         this.total("Cost", AutoList.coins(this.plan.cost()), x, y, w);
         this.total("New minions", String.valueOf(this.plan.gain()), x, y + step, w);
         this.total("SkyBlock XP", "+" + this.plan.xp(), x, y + step * 2.0F, w);
         this.total("Slots", MinionPlanner.slots(uniques) + " → " + MinionPlanner.slots(uniques + this.plan.gain()), x, y + step * 3.0F, w);
         if (!this.unreachable.isEmpty()) {
            GuiPaint.text(
               GuiPaint.fit("Can't reach: " + String.join(", ", this.unreachable), w, size * 0.9F), x, y + step * 4.0F, size * 0.9F, this.theme.warn()
            );
         }

         this.start(mouseX, mouseY, x, y + step * 5.0F, w);
      }
   }

   private void start(double mouseX, double mouseY, float x, float y, float w) {
      MinionMakerModule module = MinionMakerModule.I;
      float h = this.titleRowH();
      if (module != null) {
         if (module.busy()) {
            GuiPaint.text("Running — ,minions stop stops it", x, GuiPaint.centredY(y, h, this.layout.descSize), this.layout.descSize, this.theme.textMuted());
         } else if (!this.confirming) {
            this.button(mouseX, mouseY, x, y, w, h, "Start", true, true, () -> this.confirming = true);
         } else {
            float half = (w - this.px(8.0F)) * 0.5F;
            String what = "Make " + this.plan.gain() + " for ~" + AutoList.coins(this.plan.cost());
            this.button(mouseX, mouseY, x, y, half, h, what, true, true, () -> {
               this.confirming = false;
               module.start(this.plan, this.prepared.owned().uniques());
            });
            this.button(mouseX, mouseY, x + half + this.px(8.0F), y, half, h, "Cancel", false, true, () -> this.confirming = false);
         }
      }
   }

   private void total(String label, String value, float x, float y, float w) {
      float size = this.layout.descSize;
      GuiPaint.text(label, x, y, size, this.theme.textMuted());
      GuiPaint.textRight(value, x + w, y, size, this.theme.textBright());
   }

   private void footer(float x, float y, float w) {
      float size = this.layout.descSize;
      String text = this.hoverText != null
         ? this.hoverText
         : "Ticks are tiers you've crafted · minions in your inventory are built on, so picking up a placed one saves remaking it";
      GuiPaint.hairline(x, y - this.px(8.0F), w, this.theme.hairline());
      GuiPaint.text(GuiPaint.fit(text, w, size), x, y, size, this.hoverText != null ? this.theme.text() : this.theme.textMuted());
   }

   private void line(String text, float x, float y, int colour) {
      GuiPaint.text(GuiPaint.fit(text, this.contentW(), this.layout.nameSize), x, y, this.layout.nameSize, colour);
   }

   @Override
   protected void scrolled(double mouseX, double mouseY, double amount) {
      this.scroll = Math.max(0.0F, this.scroll - (float)amount * this.px(22.0F));
   }

   private void readMinions() {
      if (MinionMakerModule.I != null) {
         MinionMakerModule.I.readCrafted();
      }
   }
}
