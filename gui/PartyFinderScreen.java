package com.notmeower.client.gui;

import com.notmeower.client.gui.PartyFinderScreen.Dialog;
import com.notmeower.client.gui.PartyFinderScreen.Field;
import com.notmeower.client.gui.PartyFinderScreen.Sort;
import com.notmeower.client.gui.PartyFinderScreen.Tab;
import com.notmeower.client.gui.ashfall.GuiPaint;
import com.notmeower.client.impl.social.PartyListing;
import com.notmeower.client.impl.social.PartyMember;
import com.notmeower.client.impl.social.RavenClass;
import com.notmeower.client.impl.social.RavenNames;
import com.notmeower.client.impl.social.RavenSocial;
import com.notmeower.client.impl.social.RavenUser;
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
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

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
public final class PartyFinderScreen extends InvMacroPanel {
   private static final int MAX_TITLE = 28;
   private static final int MIN_SLOTS = 1;
   private static final int MAX_SLOTS = 5;
   private static final int MAX_LEVEL = 999;
   private static final String NO_SERVER = "Not connected. Turn on Utility > Social.";
   private Tab tab = Tab.PARTIES;
   private Dialog dialog = Dialog.NONE;
   private Field focus = Field.NONE;
   private float scroll;
   private String title = "";
   private int classIndex;
   private String levelText = "";
   private int slots = 4;
   private Sort sort = Sort.NEWEST;
   private int filterClassIndex;
   private String maxLevelText = "";
   private boolean hideFull;

   public PartyFinderScreen(Screen parent) {
      super("Party Finder", parent);
   }

   @Override
   protected String title() {
      return "Party Finder";
   }

   @Override
   protected String motionKey() {
      return "partyfinder";
   }

   private static int parseLevel(String text) {
      if (text != null && !text.isEmpty()) {
         try {
            return Math.max(0, Math.min(999, Integer.parseInt(text)));
         } catch (NumberFormatException var2) {
            return 0;
         }
      } else {
         return 0;
      }
   }

   private static String classLabel(int index) {
      return RavenClass.values()[index].display();
   }

   private static String classWire(int index) {
      RavenClass clazz = RavenClass.values()[index];
      return clazz.isSet() ? clazz.wire() : "none";
   }

   private static String plain(String raw) {
      return raw == null ? "" : RavenNames.strip(raw);
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private List<PartyListing> visibleListings() {
      List<PartyListing> all = new ArrayList(RavenSocial.listings());
      String wanted = classWire(this.filterClassIndex);
      int cap = parseLevel(this.maxLevelText);
      all.removeIf(listing -> {
         if (this.hideFull && listing.full()) {
            return true;
         } else {
            return !"none".equals(wanted) && listing.hasClassRequirement() && !wanted.equals(listing.clazz()) ? true : cap > 0 && listing.level() > cap;
         }
      });

      Comparator<PartyListing> order = switch (this.sort.ordinal()) {
         case 0 -> Comparator.comparingInt(PartyListing::ageSeconds);
         case 1 -> Comparator.comparingInt(PartyListing::ageSeconds).reversed();
         case 2 -> Comparator.comparingInt(PartyListing::free).reversed();
         case 3 -> Comparator.comparingInt(PartyListing::free);
         case 4 -> Comparator.comparingInt(l -> l.level() == 0 ? Integer.MAX_VALUE : l.level());
         case 5 -> Comparator.comparingInt(l -> l.level() == 0 ? Integer.MIN_VALUE : l.level()).reversed();
         case 6 -> Comparator.comparing(l -> l.title().toLowerCase(Locale.ROOT));
         default -> throw new MatchException(null, null);
      };
      all.sort(order);
      return all;
   }

   private boolean filtersActive() {
      return this.hideFull || this.filterClassIndex != 0 || parseLevel(this.maxLevelText) > 0;
   }

   private static boolean expanded(PartyListing listing) {
      return listing.id().equals(RavenSocial.myPartyId()) && RavenSocial.isPartyHost();
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   @Override
   protected void paint(double mouseX, double mouseY) {
      double underX = this.dialog == Dialog.NONE ? mouseX : -1.0;
      double underY = this.dialog == Dialog.NONE ? mouseY : -1.0;
      float x = this.contentX();
      float w = this.contentW();
      float y = this.toolbar(underX, underY, x, this.headerBottom(), w);
      if (this.tab == Tab.PARTIES) {
         this.parties(underX, underY, x, y, w);
      } else {
         this.users(x, y, w);
      }

      switch (this.dialog.ordinal()) {
         case 0:
         default:
            break;
         case 1:
            this.createDialog(mouseX, mouseY);
            break;
         case 2:
            this.sortDialog(mouseX, mouseY);
      }
   }

   private float toolbar(double mouseX, double mouseY, float x, float y, float w) {
      float h = this.titleRowH();
      float rowY = this.titleRowY();
      float right = x + w;
      float gap = this.px(8.0F);
      float statusRight = right;
      if (this.tab == Tab.PARTIES) {
         float actionW = this.px(128.0F);
         float sortW = this.px(92.0F);
         this.button(mouseX, mouseY, right - actionW, rowY, actionW, h, actionLabel(), RavenSocial.myPartyId() == null, true, this::topAction);
         this.button(mouseX, mouseY, right - actionW - gap - sortW, rowY, sortW, h, this.filtersActive() ? "Sort (on)" : "Sort", false, true, () -> {
            this.dialog = Dialog.SORT;
            this.focus = Field.NONE;
         });
         statusRight = right - actionW - gap - sortW - this.px(16.0F);
      }

      float size = this.layout.descSize;
      GuiPaint.textRight(
         GuiPaint.fit(status(), w * 0.3F, size),
         statusRight,
         GuiPaint.centredY(rowY, h, size),
         size,
         RavenSocial.connected() ? this.theme.textMuted() : this.theme.warn()
      );
      float var16 = this.tab(mouseX, mouseY, x, y, "Parties", RavenSocial.listings().size(), Tab.PARTIES);
      this.tab(mouseX, mouseY, var16 + this.px(22.0F), y, "Online", RavenSocial.userCount(), Tab.USERS);
      return y + this.layout.nameSize + this.px(24.0F);
   }

   private static String status() {
      return RavenSocial.connected() ? "Connected" : "Offline";
   }

   private float tab(double mouseX, double mouseY, float x, float y, String label, int count, Tab which) {
      float size = this.layout.nameSize;
      float countSize = this.layout.descSize;
      String number = String.valueOf(count);
      float labelW = GuiPaint.width(label, size);
      float w = labelW + this.px(6.0F) + GuiPaint.width(number, countSize);
      float h = size + this.px(10.0F);
      boolean open = this.tab == which;
      boolean hovered = this.hovering(mouseX, mouseY, x, y, w, h);
      GuiPaint.text(label, x, y, size, !open && !hovered ? this.theme.textMuted() : this.theme.textBright());
      GuiPaint.text(number, x + labelW + this.px(6.0F), y + (size - countSize), countSize, this.theme.textFaint());
      if (open) {
         GuiPaint.rect(x, y + size + this.px(6.0F), w, Math.max(1.0F, this.px(2.0F)), this.theme.accent());
      }

      this.hit(x, y, w, h, () -> this.switchTab(which));
      return x + w;
   }

   private static String actionLabel() {
      if (RavenSocial.myPartyId() == null) {
         return "Create party";
      } else {
         return RavenSocial.isPartyHost() ? "Remove listing" : "Leave party";
      }
   }

   private void topAction() {
      if (RavenSocial.myPartyId() == null) {
         this.dialog = Dialog.CREATE;
         this.focus = Field.TITLE;
      } else if (RavenSocial.isPartyHost()) {
         RavenSocial.unpost();
      } else {
         RavenSocial.leave();
      }
   }

   private void switchTab(Tab which) {
      if (this.tab != which) {
         this.tab = which;
         this.scroll = 0.0F;
      }
   }

   private float viewHeight(float y) {
      return Math.max(this.px(40.0F), this.contentBottom() - y);
   }

   private void empty(String why, float x, float y) {
      GuiPaint.text(why, x, y + this.px(4.0F), this.layout.nameSize, this.theme.textMuted());
   }

   private float memberH() {
      return this.px(26.0F);
   }

   private float rowH() {
      return this.px(48.0F);
   }

   private float listingH(PartyListing listing) {
      return !expanded(listing) ? this.rowH() : this.rowH() + Math.max(1, RavenSocial.partyMembers().size()) * this.memberH() + this.px(6.0F);
   }

   private void parties(double mouseX, double mouseY, float x, float y, float w) {
      float viewH = this.viewHeight(y);
      List<PartyListing> all = this.visibleListings();
      if (all.isEmpty()) {
         String why;
         if (!RavenSocial.connected()) {
            why = "Not connected. Turn on Utility > Social.";
         } else if (this.filtersActive() && !RavenSocial.listings().isEmpty()) {
            why = "No parties match the filter.";
         } else {
            why = "No parties open.";
         }

         this.empty(why, x, y);
         this.scroll = 0.0F;
      } else {
         float content = 0.0F;

         for (PartyListing listing : all) {
            content += this.listingH(listing);
         }

         this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, content - viewH), this.scroll));
         long since = RavenSocial.sinceSnapshot();
         String mine = RavenSocial.myPartyId();
         SkijaRenderer.pushScissor(x - this.px(8.0F), y, w + this.px(16.0F), viewH);
         float rowY = y - this.scroll;

         for (PartyListing listing : all) {
            float h = this.listingH(listing);
            if (rowY + h >= y && rowY <= y + viewH) {
               this.listing(mouseX, mouseY, listing, x, rowY, w, h, listing.id().equals(mine), since, y, viewH);
            }

            rowY += h;
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(x + w + this.px(4.0F), y, this.px(2.5F), viewH, content, this.scroll, this.theme.accent(0.5F));
      }
   }

   private void listing(
      double mouseX, double mouseY, PartyListing listing, float x, float y, float w, float h, boolean isMine, long since, float clipY, float clipH
   ) {
      float rowH = this.rowH();
      boolean pointerInList = mouseY >= clipY && mouseY <= clipY + clipH;
      boolean hovered = pointerInList && this.hovering(mouseX, mouseY, x - this.px(8.0F), y, w + this.px(16.0F), rowH);
      if (hovered) {
         GuiPaint.round(x - this.px(8.0F), y + this.px(1.0F), w + this.px(16.0F), rowH - this.px(2.0F), this.px(4.0F), this.theme.rowHover());
      }

      if (isMine) {
         GuiPaint.round(x - this.px(8.0F), y + rowH * 0.28F, this.px(2.0F), rowH * 0.44F, this.px(1.0F), this.theme.accent());
      }

      boolean live = y >= clipY - 0.5F && y + rowH <= clipY + clipH + 0.5F;
      float centre = y + rowH * 0.5F;
      float right = x + w;
      float actionLeft = right;
      String label = rowButton(listing, isMine);
      if (label == null) {
         float size = this.layout.descSize;
         String why = listing.full() ? "Full" : "In a party";
         actionLeft = right - GuiPaint.width(why, size);
         GuiPaint.text(why, actionLeft, GuiPaint.centredY(y, rowH, size), size, this.theme.textFaint());
      } else if ("Join".equals(label)) {
         float buttonW = this.px(64.0F);
         float buttonH = this.titleRowH() * 0.9F;
         actionLeft = right - buttonW;
         this.button(mouseX, mouseY, actionLeft, centre - buttonH * 0.5F, buttonW, buttonH, "Join", true, live, () -> RavenSocial.join(listing.id()));
      } else if (live) {
         actionLeft = this.link(mouseX, mouseY, right, centre, label, true, () -> {
            if (RavenSocial.isPartyHost()) {
               RavenSocial.unpost();
            } else {
               RavenSocial.leave();
            }
         });
      }

      float countRight = actionLeft - this.px(20.0F);
      float nameSize = this.layout.nameSize;
      float noteSize = this.layout.descSize;
      GuiPaint.textRight(
         listing.filled() + "/" + listing.slots(),
         countRight,
         GuiPaint.centredY(y, rowH, nameSize) - this.px(7.0F),
         nameSize,
         listing.full() ? this.theme.textMuted() : this.theme.textBright()
      );
      GuiPaint.textRight(listing.age(since), countRight, GuiPaint.centredY(y, rowH, noteSize) + this.px(8.0F), noteSize, this.theme.textFaint());
      float textRoom = countRight - this.px(60.0F) - x;
      GuiPaint.text(
         GuiPaint.fit(listing.title(), textRoom, nameSize), x, GuiPaint.centredY(y, rowH, nameSize) - this.px(7.0F), nameSize, this.theme.textBright()
      );
      String requirements = listing.requirements();
      String sub = plain(listing.hostName()) + (requirements.isEmpty() ? "" : ", " + requirements);
      GuiPaint.text(GuiPaint.fit(sub, textRoom, noteSize), x, GuiPaint.centredY(y, rowH, noteSize) + this.px(8.0F), noteSize, this.theme.textMuted());
      if (expanded(listing)) {
         this.members(mouseX, mouseY, x, y + rowH, w, clipY, clipH);
      }

      GuiPaint.hairline(x, y + h - 1.0F, w, this.theme.hairline());
   }

   private static String rowButton(PartyListing listing, boolean isMine) {
      if (isMine) {
         return RavenSocial.isPartyHost() ? "Remove" : "Leave";
      } else if (RavenSocial.myPartyId() != null) {
         return null;
      } else {
         return listing.full() ? null : "Join";
      }
   }

   private void members(double mouseX, double mouseY, float x, float y, float w, float clipY, float clipH) {
      List<PartyMember> members = RavenSocial.partyMembers();
      float size = this.layout.descSize;
      float indent = x + this.px(14.0F);
      if (members.isEmpty()) {
         GuiPaint.text("Nobody has joined yet.", indent, GuiPaint.centredY(y, this.memberH(), size), size, this.theme.textMuted());
      } else {
         for (int i = 0; i < members.size(); i++) {
            PartyMember member = (PartyMember)members.get(i);
            float rowY = y + i * this.memberH();
            float textY = GuiPaint.centredY(rowY, this.memberH(), size);
            GuiPaint.text(GuiPaint.fit(plain(member.display()), this.px(170.0F), size), indent, textY, size, this.theme.text());
            String detail = member.detail();
            GuiPaint.text(detail.isEmpty() ? "no class or level" : detail, indent + this.px(180.0F), textY, size, this.theme.textFaint());
            float right = x + w;
            if (member.host()) {
               GuiPaint.textRight("host", right, textY, size, this.theme.textFaint());
            } else if (rowY >= clipY && rowY + this.memberH() <= clipY + clipH) {
               String ign = member.ign();
               this.link(mouseX, mouseY, right, rowY + this.memberH() * 0.5F, "Kick", true, () -> RavenSocial.kick(ign));
            }
         }
      }
   }

   private void users(float x, float y, float w) {
      float viewH = this.viewHeight(y);
      List<RavenUser> all = RavenSocial.users();
      if (all.isEmpty()) {
         this.empty(RavenSocial.connected() ? "Nobody else is online." : "Not connected. Turn on Utility > Social.", x, y);
         this.scroll = 0.0F;
      } else {
         float rowH = this.px(34.0F);
         float content = all.size() * rowH;
         this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, content - viewH), this.scroll));
         float size = this.layout.nameSize;
         SkijaRenderer.pushScissor(x - this.px(8.0F), y, w + this.px(16.0F), viewH);

         for (int i = 0; i < all.size(); i++) {
            float rowY = y + i * rowH - this.scroll;
            if (!(rowY + rowH < y) && !(rowY > y + viewH)) {
               RavenUser user = (RavenUser)all.get(i);
               float textY = GuiPaint.centredY(rowY, rowH, size);
               GuiPaint.text(GuiPaint.fit(plain(user.display()), w * 0.6F, size), x, textY, size, this.theme.textBright());
               if (user.hasCustomName() && user.hasRealName()) {
                  GuiPaint.textRight(user.name(), x + w, GuiPaint.centredY(rowY, rowH, this.layout.descSize), this.layout.descSize, this.theme.textMuted());
               }

               GuiPaint.hairline(x, rowY + rowH - 1.0F, w, this.theme.hairline());
            }
         }

         SkijaRenderer.popScissor();
         GuiPaint.scrollThumb(x + w + this.px(4.0F), y, this.px(2.5F), viewH, content, this.scroll, this.theme.accent(0.5F));
      }
   }

   private float dialogW() {
      return Math.min(this.px(460.0F), this.contentW());
   }

   private float dialogH() {
      return this.layout.fieldH * 4.0F + this.px(16.0F) * 3.0F + this.px(150.0F);
   }

   private float dialogX() {
      return this.layout.panelX + (this.layout.panelW - this.dialogW()) * 0.5F;
   }

   private float dialogY() {
      return this.layout.panelY + (this.layout.panelH - this.dialogH()) * 0.5F;
   }

   private float dialogRowY(int row) {
      return this.dialogY() + this.px(70.0F) + row * (this.layout.fieldH + this.px(16.0F));
   }

   private float controlW() {
      return this.dialogW() * 0.52F;
   }

   private float controlX() {
      return this.dialogX() + this.dialogW() - this.px(20.0F) - this.controlW();
   }

   private void beginDialog(String heading, String sub) {
      GuiPaint.round(this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this.layout.panelRadius, this.theme.scrim());
      this.hit(this.layout.panelX, this.layout.panelY, this.layout.panelW, this.layout.panelH, this::closeDialog);
      float x = this.dialogX();
      float y = this.dialogY();
      SkijaRenderer.dropShadow(x, y, this.dialogW(), this.dialogH(), this.px(10.0F), 0.6F, this.layout.panelRadius);
      GuiPaint.round(x, y, this.dialogW(), this.dialogH(), this.layout.panelRadius, this.theme.panel());
      GuiPaint.border(x, y, this.dialogW(), this.dialogH(), this.layout.panelRadius, Math.max(1.0F, this.layout.unit), this.theme.panelBorder());
      this.hit(x, y, this.dialogW(), this.dialogH(), () -> this.focus = Field.NONE);
      GuiPaint.text(heading, x + this.px(20.0F), y + this.px(18.0F), this.layout.nameSize * 1.25F, this.theme.textBright());
      GuiPaint.text(
         GuiPaint.fit(sub, this.dialogW() - this.px(40.0F), this.layout.descSize),
         x + this.px(20.0F),
         y + this.px(18.0F) + this.layout.nameSize * 1.25F + this.px(6.0F),
         this.layout.descSize,
         this.theme.textMuted()
      );
   }

   private void label(String text, int row) {
      float size = this.layout.fieldSize;
      GuiPaint.text(text, this.dialogX() + this.px(20.0F), GuiPaint.centredY(this.dialogRowY(row), this.layout.fieldH, size), size, this.theme.text());
   }

   private void cycle(double mouseX, double mouseY, int row, String value, Runnable back, Runnable forward) {
      float x = this.controlX();
      float y = this.dialogRowY(row);
      float w = this.controlW();
      float h = this.layout.fieldH;
      boolean hovered = this.hovering(mouseX, mouseY, x, y, w, h);
      float radius = Math.min(this.px(4.0F), h * 0.4F);
      GuiPaint.round(x, y, w, h, radius, hovered ? this.theme.fieldHover() : this.theme.field());
      float arrow = this.px(8.0F);
      float thickness = Math.max(1.0F, this.px(1.6F));
      GuiPaint.chevron(x + this.px(16.0F), y + h * 0.5F, arrow, 90.0F, thickness, this.theme.text());
      GuiPaint.chevron(x + w - this.px(16.0F), y + h * 0.5F, arrow, -90.0F, thickness, this.theme.text());
      float size = this.layout.fieldSize;
      String shown = GuiPaint.fit(value, w - this.px(52.0F), size);
      GuiPaint.text(shown, x + (w - GuiPaint.width(shown, size)) * 0.5F, GuiPaint.centredY(y, h, size), size, this.theme.textBright());
      this.hit(x, y, w * 0.5F, h, () -> {
         this.focus = Field.NONE;
         back.run();
      });
      this.hit(x + w * 0.5F, y, w * 0.5F, h, () -> {
         this.focus = Field.NONE;
         forward.run();
      });
   }

   private void textBox(double mouseX, double mouseY, int row, String text, String placeholder, Field which) {
      float x = this.controlX();
      float y = this.dialogRowY(row);
      this.field(mouseX, mouseY, x, y, this.controlW(), this.layout.fieldH, text, placeholder, this.focus == which);
      this.hit(x, y, this.controlW(), this.layout.fieldH, () -> this.focus = which);
   }

   private void dialogButtons(double mouseX, double mouseY, String left, Runnable leftAction, String right, boolean rightEnabled, Runnable rightAction) {
      float h = this.layout.fieldH;
      float y = this.dialogY() + this.dialogH() - this.px(20.0F) - h;
      float w = this.px(120.0F);
      this.button(mouseX, mouseY, this.dialogX() + this.px(20.0F), y, w, h, left, false, true, leftAction);
      this.button(mouseX, mouseY, this.dialogX() + this.dialogW() - this.px(20.0F) - w, y, w, h, right, true, rightEnabled, rightAction);
   }

   private void createDialog(double mouseX, double mouseY) {
      this.beginDialog("Create party", "Others see this in the finder.");
      this.label("Party name", 0);
      this.textBox(mouseX, mouseY, 0, this.title, "e.g. Floor 3 run", Field.TITLE);
      this.label("Class requirement", 1);
      int classes = RavenClass.values().length;
      this.cycle(
         mouseX,
         mouseY,
         1,
         classLabel(this.classIndex),
         () -> this.classIndex = step(this.classIndex, classes, true),
         () -> this.classIndex = step(this.classIndex, classes, false)
      );
      this.label("Level requirement", 2);
      this.textBox(mouseX, mouseY, 2, this.levelText, "None, or a number", Field.LEVEL);
      this.label("Party size", 3);
      this.cycle(
         mouseX,
         mouseY,
         3,
         this.slots + (this.slots == 1 ? " player" : " players"),
         () -> this.slots = Math.max(1, this.slots - 1),
         () -> this.slots = Math.min(5, this.slots + 1)
      );
      this.dialogButtons(mouseX, mouseY, "Cancel", this::closeDialog, "Create", RavenSocial.connected() && !this.title.isBlank(), this::submit);
   }

   private void sortDialog(double mouseX, double mouseY) {
      this.beginDialog("Sort and filter", this.visibleListings().size() + " of " + RavenSocial.listings().size() + " parties shown");
      int sorts = Sort.values().length;
      int classes = RavenClass.values().length;
      this.label("Sort by", 0);
      this.cycle(mouseX, mouseY, 0, this.sort.label, () -> {
         this.sort = Sort.values()[step(this.sort.ordinal(), sorts, true)];
         this.scroll = 0.0F;
      }, () -> {
         this.sort = Sort.values()[step(this.sort.ordinal(), sorts, false)];
         this.scroll = 0.0F;
      });
      this.label("Only class", 1);
      this.cycle(mouseX, mouseY, 1, classLabel(this.filterClassIndex), () -> {
         this.filterClassIndex = step(this.filterClassIndex, classes, true);
         this.scroll = 0.0F;
      }, () -> {
         this.filterClassIndex = step(this.filterClassIndex, classes, false);
         this.scroll = 0.0F;
      });
      this.label("Max level", 2);
      this.textBox(mouseX, mouseY, 2, this.maxLevelText, "Any, or a number", Field.MAX_LEVEL);
      this.label("Hide full parties", 3);
      Runnable flip = () -> {
         this.hideFull = !this.hideFull;
         this.scroll = 0.0F;
      };
      this.cycle(mouseX, mouseY, 3, this.hideFull ? "Yes" : "No", flip, flip);
      this.dialogButtons(mouseX, mouseY, "Reset", this::resetFilters, "Done", true, this::closeDialog);
   }

   private static int step(int value, int size, boolean back) {
      return ((value + (back ? -1 : 1)) % size + size) % size;
   }

   private void resetFilters() {
      this.sort = Sort.NEWEST;
      this.filterClassIndex = 0;
      this.maxLevelText = "";
      this.hideFull = false;
      this.focus = Field.NONE;
      this.scroll = 0.0F;
   }

   private void submit() {
      if (RavenSocial.connected() && !this.title.isBlank()) {
         RavenSocial.post(this.title.trim(), classWire(this.classIndex), parseLevel(this.levelText), this.slots, "");
         this.closeDialog();
      }
   }

   private void closeDialog() {
      if (this.dialog == Dialog.CREATE) {
         this.title = "";
         this.classIndex = 0;
         this.levelText = "";
         this.slots = 4;
      }

      this.dialog = Dialog.NONE;
      this.focus = Field.NONE;
   }

   @Override
   protected void scrolled(double mouseX, double mouseY, double amount) {
      if (this.dialog == Dialog.NONE) {
         this.scroll = Math.max(0.0F, this.scroll - (float)amount * this.px(26.0F));
      }
   }

   @Override
   protected void clickedNothing(double mouseX, double mouseY) {
      this.focus = Field.NONE;
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (this.dialog == Dialog.NONE) {
         return super.keyPressed(event);
      } else {
         int key = event.key();
         boolean control = (event.modifiers() & 2) != 0 || (event.modifiers() & 8) != 0;
         if (key == 256) {
            this.closeDialog();
         } else if (key != 257 && key != 335) {
            if (this.focus != Field.NONE && key == 259) {
               this.backspace(control);
            } else if (this.focus != Field.NONE && control && key == 86) {
               this.type(Minecraft.getInstance().keyboardHandler.getClipboard());
            }
         } else if (this.dialog == Dialog.CREATE) {
            this.submit();
         } else {
            this.closeDialog();
         }

         return true;
      }
   }

   public boolean charTyped(CharacterEvent event) {
      if (this.dialog != Dialog.NONE && this.focus != Field.NONE) {
         String typed = event.codepointAsString();
         if (!typed.isEmpty() && typed.charAt(0) >= ' ' && typed.charAt(0) != 127) {
            this.type(typed);
         }

         return true;
      } else {
         return super.charTyped(event);
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void backspace(boolean whole) {
      switch (this.focus.ordinal()) {
         case 0:
         default:
            break;
         case 1:
            this.title = !whole && !this.title.isEmpty() ? this.title.substring(0, this.title.length() - 1) : "";
            break;
         case 2:
            this.levelText = !whole && !this.levelText.isEmpty() ? this.levelText.substring(0, this.levelText.length() - 1) : "";
            break;
         case 3:
            this.maxLevelText = !whole && !this.maxLevelText.isEmpty() ? this.maxLevelText.substring(0, this.maxLevelText.length() - 1) : "";
            this.scroll = 0.0F;
      }
   }

   // $VF: Unable to simplify switch-on-enum, as the enum class was not able to be found.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void type(String text) {
      if (text != null) {
         switch (this.focus.ordinal()) {
            case 0:
            default:
               break;
            case 1:
               this.title = clip(this.title + printable(text), 28);
               break;
            case 2:
               this.levelText = clip(this.levelText + digits(text), 3);
               break;
            case 3:
               this.maxLevelText = clip(this.maxLevelText + digits(text), 3);
               this.scroll = 0.0F;
         }
      }
   }

   private static String printable(String text) {
      StringBuilder out = new StringBuilder(text.length());

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c >= ' ' && c != 127) {
            out.append(c);
         }
      }

      return out.toString();
   }

   private static String digits(String text) {
      StringBuilder out = new StringBuilder(text.length());

      for (int i = 0; i < text.length(); i++) {
         if (Character.isDigit(text.charAt(i))) {
            out.append(text.charAt(i));
         }
      }

      return out.toString();
   }

   private static String clip(String text, int max) {
      return text.length() <= max ? text : text.substring(0, max);
   }
}
