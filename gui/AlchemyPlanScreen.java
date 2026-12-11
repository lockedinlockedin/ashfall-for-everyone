package com.notmeower.client.gui;

import com.notmeower.client.gui.AlchemyPlanScreen.Row;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.impl.alchemy.AlchemyXp;
import com.notmeower.client.impl.alchemy.plan.AlchemyData;
import com.notmeower.client.impl.alchemy.plan.AlchemyData$Base;
import com.notmeower.client.impl.alchemy.plan.AlchemyPlanner;
import com.notmeower.client.impl.alchemy.plan.AlchemyPlanner.Inputs;
import com.notmeower.client.impl.alchemy.plan.AlchemyPlanner.Option;
import com.notmeower.client.impl.alchemy.plan.AlchemyPlanner.Plan;
import com.notmeower.client.impl.modules.macros.AlchemyModule;
import com.notmeower.client.impl.modules.skyblock.AutoList;
import com.notmeower.client.impl.utils.ItemPrices;
import com.notmeower.client.impl.utils.Mayor;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
public final class AlchemyPlanScreen extends InvMacroPanel {
   private static final long PRICES_MAX_AGE_MS = 300000L;
   private boolean fastestFirst;
   private boolean pricesFailed;
   private float scroll;
   private Option hovered;
   private Plan plan;
   private List<Row> rows = List.of();
   private String footerText = "";
   private Option footerFor;
   private long footerMinute = -1L;
   private long builtTotal = Long.MIN_VALUE;
   private int builtTarget;
   private int builtStands;
   private double builtMultiplier;
   private boolean builtUpgrades;
   private long builtPricesAt;
   private boolean builtFastest;

   public AlchemyPlanScreen(Screen parent) {
      super("Alchemy Planner", parent);
      Mayor.refresh();
      this.fetchPrices();
   }

   @Override
   protected String title() {
      return "Alchemy Planner";
   }

   @Override
   protected String motionKey() {
      return "alchemyplan";
   }

   private void fetchPrices() {
      if (System.currentTimeMillis() - ItemPrices.updatedMs() > 300000L) {
         this.pricesFailed = false;
         ItemPrices.refresh(ok -> this.pricesFailed = !ok && ItemPrices.updatedMs() == 0L);
      }
   }

   @Override
   protected void paint(double mouseX, double mouseY) {
      AlchemyModule module = AlchemyModule.I;
      this.hovered = null;
      this.sortButtons(mouseX, mouseY);
      float x = this.contentX();
      float w = this.contentW();
      float y = this.headerBottom();
      if (module == null) {
         this.line("Alchemy isn't loaded.", x, y, this.theme.textMuted());
      } else {
         long total = AlchemyXp.total();
         if (total < 0L) {
            this.line("Your Alchemy level isn't known yet. Open your Skills menu once to read it.", x, y, this.theme.text());
            this.button(mouseX, mouseY, x, y + this.px(30.0F), this.px(150.0F), this.titleRowH(), "Read my level", true, true, () -> this.readLevel());
         } else if (ItemPrices.updatedMs() == 0L) {
            if (this.pricesFailed) {
               this.line("Couldn't get Bazaar prices.", x, y, this.theme.warn());
               this.button(mouseX, mouseY, x, y + this.px(30.0F), this.px(120.0F), this.titleRowH(), "Try again", false, true, () -> this.fetchPrices());
            } else {
               this.line("Getting Bazaar prices…", x, y, this.theme.textMuted());
            }
         } else {
            this.rebuild(module, total);
            y = this.summary(mouseX, mouseY, module, total, x, y, w);
            y = this.columns(x, y, w);
            this.list(mouseX, mouseY, x, y, w, this.contentBottom() - this.px(26.0F) - y);
            this.footer(x, this.contentBottom() - this.px(14.0F), w);
         }
      }
   }

   private void rebuild(AlchemyModule module, long total) {
      int target = module.target();
      int stands = module.stands();
      double multiplier = module.multiplier();
      boolean upgrades = module.upgrades();
      long pricesAt = ItemPrices.updatedMs();
      if (this.plan == null
         || total != this.builtTotal
         || target != this.builtTarget
         || stands != this.builtStands
         || multiplier != this.builtMultiplier
         || upgrades != this.builtUpgrades
         || pricesAt != this.builtPricesAt
         || this.fastestFirst != this.builtFastest) {
         this.builtTotal = total;
         this.builtTarget = target;
         this.builtStands = stands;
         this.builtMultiplier = multiplier;
         this.builtUpgrades = upgrades;
         this.builtPricesAt = pricesAt;
         this.builtFastest = this.fastestFirst;
         Inputs inputs = new Inputs(total, target, multiplier, upgrades, stands, 20.0, 4.0);
         this.plan = AlchemyPlanner.plan(inputs, id -> ItemPrices.buyPrice(id), id -> !ItemPrices.reliable(id));
         List<Option> sorted = new ArrayList(this.plan.options());
         if (this.fastestFirst) {
            sorted.sort(Comparator.comparingDouble(Option::hours).thenComparingDouble(Option::net));
         }

         List<Row> made = new ArrayList(sorted.size());

         for (Option option : sorted) {
            made.add(
               new Row(
                  option,
                  String.format(Locale.ROOT, "%,d", option.brews()),
                  AlchemyPlanner.hoursText(option.hours()),
                  AutoList.coins(option.net()),
                  breakdown(option)
               )
            );
         }

         this.rows = List.copyOf(made);
         this.footerMinute = -1L;
      }
   }

   private static String breakdown(Option o) {
      return AutoList.coins(o.ingredientCost())
         + " of "
         + o.ingredient().name()
         + (o.upgrade() == null ? "" : " + " + AutoList.coins(o.upgradeCost()) + " of " + o.upgrade().name())
         + " + "
         + AutoList.coins(o.baseCost())
         + " of bottles"
         + (o.ingredient().base() == AlchemyData$Base.AWKWARD ? " and wart" : "")
         + " − "
         + AutoList.coins(o.sale())
         + " for "
         + String.format(Locale.ROOT, "%,d", o.potions())
         + " "
         + o.ingredient().potion().name()
         + " "
         + roman(o.level())
         + " potions";
   }

   private void sortButtons(double mouseX, double mouseY) {
      float h = this.titleRowH();
      float y = this.titleRowY();
      float bw = this.px(92.0F);
      float right = this.contentX() + this.contentW();
      this.button(mouseX, mouseY, right - bw, y, bw, h, "Fastest", this.fastestFirst, true, () -> this.fastestFirst = true);
      this.button(mouseX, mouseY, right - bw * 2.0F - this.px(8.0F), y, bw, h, "Cheapest", !this.fastestFirst, true, () -> this.fastestFirst = false);
   }

   private float summary(double mouseX, double mouseY, AlchemyModule module, long total, float x, float y, float w) {
      int level = AlchemyData.levelOf(total);
      String where = "Level "
         + level
         + " → "
         + module.target()
         + " · "
         + (this.plan.xpToGo() > 0L ? AutoList.coins(this.plan.xpToGo()) + " XP to go" : "already there");
      this.line(where, x, y, this.theme.textBright());
      String boost = "×" + trim(module.multiplier()) + " XP from " + Math.round(module.wisdom()) + " Wisdom" + (Mayor.derpy() ? " and Derpy" : "");
      GuiPaint.textRight(boost, x + w, y, this.layout.descSize, this.theme.textMuted());
      float rowY = y + this.px(30.0F);
      float h = this.titleRowH();
      float cx = this.stepper(
         mouseX, mouseY, x, rowY, h, "Target", module.target(), () -> module.setTarget(module.target() - 1), () -> module.setTarget(module.target() + 1)
      );
      cx = this.stepper(
         mouseX,
         mouseY,
         cx + this.px(28.0F),
         rowY,
         h,
         "Stands",
         module.stands(),
         () -> module.setStands(module.stands() - 1),
         () -> module.setStands(module.stands() + 1)
      );
      GuiPaint.text("Upgrades", cx + this.px(28.0F), GuiPaint.centredY(rowY, h, this.layout.descSize), this.layout.descSize, this.theme.textMuted());
      float ux = cx + this.px(28.0F) + GuiPaint.width("Upgrades", this.layout.descSize) + this.px(10.0F);
      this.button(mouseX, mouseY, ux, rowY, this.px(54.0F), h, module.upgrades() ? "On" : "Off", false, true, () -> module.setUpgrades(!module.upgrades()));
      return rowY + h + this.px(18.0F);
   }

   private float stepper(double mouseX, double mouseY, float x, float y, float h, String label, int value, Runnable down, Runnable up) {
      float size = this.layout.descSize;
      GuiPaint.text(label, x, GuiPaint.centredY(y, h, size), size, this.theme.textMuted());
      float bx = x + GuiPaint.width(label, size) + this.px(10.0F);
      this.button(mouseX, mouseY, bx, y, h, h, "-", false, true, down);
      String shown = String.valueOf(value);
      float valueW = Math.max(this.px(28.0F), GuiPaint.width(shown, this.layout.fieldSize) + this.px(10.0F));
      GuiPaint.text(
         shown,
         bx + h + (valueW - GuiPaint.width(shown, this.layout.fieldSize)) * 0.5F,
         GuiPaint.centredY(y, h, this.layout.fieldSize),
         this.layout.fieldSize,
         this.theme.textBright()
      );
      this.button(mouseX, mouseY, bx + h + valueW, y, h, h, "+", false, true, up);
      return bx + h * 2.0F + valueW;
   }

   private float columns(float x, float y, float w) {
      float size = this.layout.descSize;
      int ink = this.theme.textMuted();
      GuiPaint.text("Ingredient", x, y, size, ink);
      GuiPaint.textRight("Brews", this.brewsRight(x, w), y, size, ink);
      GuiPaint.textRight("Time", this.timeRight(x, w), y, size, ink);
      GuiPaint.textRight("Net cost", this.netRight(x, w), y, size, ink);
      float bottom = y + size + this.px(8.0F);
      GuiPaint.hairline(x, bottom, w, this.theme.hairline());
      return bottom + this.px(2.0F);
   }

   private float netRight(float x, float w) {
      return x + w - this.px(64.0F);
   }

   private float brewsRight(float x, float w) {
      return this.netRight(x, w) - this.px(220.0F);
   }

   private float timeRight(float x, float w) {
      return this.netRight(x, w) - this.px(110.0F);
   }

   private void list(double mouseX, double mouseY, float x, float y, float w, float viewH) {
      if (this.rows.isEmpty()) {
         String why = this.plan.xpToGo() <= 0L ? "You're already at your target level." : "No ingredient has a Bazaar price right now.";
         this.line(why, x, y + this.px(8.0F), this.theme.textMuted());
      } else {
         float rowH = this.px(34.0F);
         float contentHeight = this.rows.size() * rowH;
         this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, contentHeight - viewH), this.scroll));
         Option cheapest = this.plan.cheapest();
         Option fastest = this.plan.fastest();
         SkijaRenderer.pushScissor(x - this.px(8.0F), y, w + this.px(16.0F), viewH);
         float rowY = y - this.scroll;
         boolean pointerInList = mouseY >= y && mouseY <= y + viewH;

         for (Row row : this.rows) {
            if (rowY + rowH >= y && rowY <= y + viewH) {
               boolean over = pointerInList && this.hovering(mouseX, mouseY, x - this.px(8.0F), rowY, w + this.px(16.0F), rowH);
               if (over) {
                  this.hovered = row.option();
               }

               boolean live = rowY >= y - 0.5F && rowY + rowH <= y + viewH + 0.5F;
               this.row(mouseX, mouseY, x, rowY, w, rowH, row, over, live, row.option() == cheapest, row.option() == fastest);
            }

            rowY += rowH;
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(x + w + this.px(4.0F), y, this.px(2.5F), viewH, contentHeight, this.scroll, this.theme.accent(0.5F));
      }
   }

   private void row(double mouseX, double mouseY, float x, float y, float w, float h, Row row, boolean over, boolean live, boolean cheapest, boolean fastest) {
      Option option = row.option();
      if (over) {
         GuiPaint.round(x - this.px(8.0F), y + this.px(1.0F), w + this.px(16.0F), h - this.px(2.0F), this.px(4.0F), this.theme.rowHover());
      }

      float size = this.layout.nameSize;
      float textY = GuiPaint.centredY(y, h, size);
      float nameRight = this.brewsRight(x, w) - this.px(90.0F);
      String name = option.ingredient().name();
      GuiPaint.text(GuiPaint.fit(name, nameRight - x, size), x, textY, size, this.theme.textBright());
      float tx = x + Math.min(GuiPaint.width(name, size), nameRight - x) + this.px(8.0F);
      float small = this.layout.descSize;
      float smallY = GuiPaint.centredY(y, h, small);
      if (option.upgrade() != null) {
         String plus = "+ " + option.upgrade().name();
         GuiPaint.text(plus, tx, smallY, small, this.theme.textMuted());
         tx += GuiPaint.width(plus, small) + this.px(8.0F);
      }

      if (cheapest) {
         tx = this.tag("cheapest", tx, smallY, small, this.theme.accent());
      }

      if (fastest) {
         tx = this.tag("fastest", tx, smallY, small, this.theme.accent());
      }

      if (option.thin()) {
         this.tag("unsteady price", tx, smallY, small, this.theme.warn());
      }

      GuiPaint.textRight(row.brews(), this.brewsRight(x, w), textY, size, this.theme.text());
      GuiPaint.textRight(row.time(), this.timeRight(x, w), textY, size, this.theme.text());
      GuiPaint.textRight(row.net(), this.netRight(x, w), textY, size, option.net() < 0.0 ? this.theme.accent() : this.theme.textBright());
      if (live) {
         this.link(mouseX, mouseY, x + w, y + h * 0.5F, "Brew", false, () -> this.brew(option));
      }

      GuiPaint.hairline(x, y + h - 1.0F, w, this.theme.hairline());
   }

   private void brew(Option option) {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.schedule(() -> {
         minecraft.setScreen(null);
         if (AlchemyModule.I != null) {
            AlchemyModule.I.brew(option.ingredient(), option.upgrade());
         }
      });
   }

   private float tag(String text, float x, float y, float size, int colour) {
      GuiPaint.text(text, x, y, size, colour);
      return x + GuiPaint.width(text, size) + this.px(8.0F);
   }

   private void footer(float x, float y, float w) {
      long minute = Math.max(0L, (System.currentTimeMillis() - ItemPrices.updatedMs()) / 60000L);
      if (this.hovered != this.footerFor || this.hovered == null && minute != this.footerMinute) {
         this.footerFor = this.hovered;
         this.footerMinute = minute;
         Row row = this.rowOf(this.hovered);
         this.footerText = row != null
            ? row.breakdown()
            : "Bazaar instant-buy prices, "
               + (minute == 0L ? "just now" : minute + " min old")
               + " · "
               + Math.round(20.0)
               + " s brews · the levels on the way pay "
               + AutoList.coins(this.plan.levelCoins());
      }

      float size = this.layout.descSize;
      GuiPaint.hairline(x, y - this.px(8.0F), w, this.theme.hairline());
      GuiPaint.text(GuiPaint.fit(this.footerText, w, size), x, y, size, this.theme.textMuted());
   }

   private Row rowOf(Option option) {
      if (option == null) {
         return null;
      } else {
         for (Row row : this.rows) {
            if (row.option() == option) {
               return row;
            }
         }

         return null;
      }
   }

   private void line(String text, float x, float y, int colour) {
      GuiPaint.text(GuiPaint.fit(text, this.contentW(), this.layout.nameSize), x, y, this.layout.nameSize, colour);
   }

   @Override
   protected void scrolled(double mouseX, double mouseY, double amount) {
      this.scroll = Math.max(0.0F, this.scroll - (float)amount * this.px(24.0F));
   }

   private void readLevel() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.getConnection() != null) {
         Screen back = this.parent;
         AlchemyXp.afterNextSkillsRead(() -> {
            if (minecraft.player != null) {
               minecraft.player.closeContainer();
            }

            minecraft.setScreen(new AlchemyPlanScreen(back));
         });
         minecraft.getConnection().sendCommand("skills");
      }
   }

   private static String trim(double value) {
      String text = String.format(Locale.ROOT, "%.2f", value);
      return text.replaceAll("\\.?0+$", "");
   }

   private static String roman(int level) {
      return switch (level) {
         case 1 -> "I";
         case 2 -> "II";
         case 3 -> "III";
         case 4 -> "IV";
         case 5 -> "V";
         case 6 -> "VI";
         case 7 -> "VII";
         case 8 -> "VIII";
         default -> String.valueOf(level);
      };
   }
}
