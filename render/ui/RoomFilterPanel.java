package com.notmeower.client.render.ui;

import com.notmeower.client.impl.dungeon.rooms.RoomData;
import com.notmeower.client.impl.dungeon.rooms.RoomShape;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
final class RoomFilterPanel {
   private static final int SHAPE = 0;
   private static final int TYPE = 1;
   private static final int RARE = 2;
   private static final int SECRETS = 3;
   private static final int ROUTES = 4;
   private static final List<RoomShape> SHAPES = List.of(
      RoomShape.ONE_BY_ONE, RoomShape.ONE_BY_TWO, RoomShape.ONE_BY_THREE, RoomShape.ONE_BY_FOUR, RoomShape.TWO_BY_TWO, RoomShape.L
   );
   private static final List<RoomType> TYPES = List.of(
      RoomType.NORMAL, RoomType.PUZZLE, RoomType.TRAP, RoomType.CHAMPION, RoomType.BLOOD, RoomType.ENTRANCE, RoomType.FAIRY
   );
   private static final List<RoomFilterPanel.Group> GROUPS = List.of(
      new RoomFilterPanel.Group("Size", RoomFilterPanel.Kind.MULTI, List.of("1x1", "1x2", "1x3", "1x4", "2x2", "L shape")),
      new RoomFilterPanel.Group("Kind", RoomFilterPanel.Kind.MULTI, List.of("Normal", "Puzzle", "Trap", "Champion", "Blood", "Entrance", "Fairy")),
      new RoomFilterPanel.Group("Rare room", RoomFilterPanel.Kind.SINGLE, List.of("Any", "Yes", "No")),
      new RoomFilterPanel.Group("Secrets", RoomFilterPanel.Kind.SINGLE, List.of("Any", "None", "1 to 3", "4 or more")),
      new RoomFilterPanel.Group("Your routes", RoomFilterPanel.Kind.SINGLE, List.of("Any", "Has routes", "No routes"))
   );
   private static final Set<Integer>[] PICKED = new Set[GROUPS.size()];
   private static final int[] SINGLE = new int[GROUPS.size()];
   private static int version;
   private static final int PANEL_FILL = -233564648;
   private static final int PANEL_EDGE = 788529151;
   private static final int CHIP_FILL = -954655969;
   private static final int CHIP_HOVER = -400152275;
   private static final int CHIP_PICKED = -12959931;
   private static final int CHIP_EDGE = 486539263;
   private static final int CHIP_EDGE_PICKED = -1964249876;
   private static final int LABEL = -6183254;
   private static final int TEXT = -1184277;
   private static final int CLEAR = -5196616;
   private boolean open;
   private final List<RoomFilterPanel.Chip> chips = new ArrayList();
   private RoomFilterPanel.Chip clear;
   private float x;
   private float y;
   private float width;
   private float height;
   private float unit;

   boolean open() {
      return this.open;
   }

   void toggle() {
      this.open = !this.open;
   }

   void close() {
      this.open = false;
   }

   static int version() {
      return version;
   }

   static int active() {
      int active = 0;

      for (int group = 0; group < GROUPS.size(); group++) {
         if (((RoomFilterPanel.Group)GROUPS.get(group)).kind() == RoomFilterPanel.Kind.MULTI ? !PICKED[group].isEmpty() : SINGLE[group] != 0) {
            active++;
         }
      }

      return active;
   }

   static boolean accepts(RoomData data, boolean hasRoutes) {
      if ((SINGLE[4] != 1 || hasRoutes) && (SINGLE[4] != 2 || !hasRoutes)) {
         if (data == null) {
            return PICKED[0].isEmpty() && PICKED[1].isEmpty() && SINGLE[2] == 0 && SINGLE[3] == 0;
         } else if (!PICKED[0].isEmpty() && !PICKED[0].contains(SHAPES.indexOf(data.shape()))) {
            return false;
         } else if (!PICKED[1].isEmpty() && !PICKED[1].contains(TYPES.indexOf(data.type()))) {
            return false;
         } else {
            boolean rare = data.type() == RoomType.RARE;
            if ((SINGLE[2] != 1 || rare) && (SINGLE[2] != 2 || !rare)) {
               int secrets = data.secrets();

               return switch (SINGLE[3]) {
                  case 1 -> secrets == 0;
                  case 2 -> secrets >= 1 && secrets <= 3;
                  case 3 -> secrets >= 4;
                  default -> true;
               };
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static boolean picked(int group, int option) {
      return ((RoomFilterPanel.Group)GROUPS.get(group)).kind() == RoomFilterPanel.Kind.MULTI ? PICKED[group].contains(option) : SINGLE[group] == option;
   }

   private static void pick(int group, int option) {
      if (((RoomFilterPanel.Group)GROUPS.get(group)).kind() == RoomFilterPanel.Kind.MULTI) {
         if (!PICKED[group].remove(option)) {
            PICKED[group].add(option);
         }
      } else {
         SINGLE[group] = option;
      }

      version++;
   }

   private static void clearAll() {
      for (int group = 0; group < GROUPS.size(); group++) {
         PICKED[group].clear();
         SINGLE[group] = 0;
      }

      version++;
   }

   void place(float right, float top, float maxWidth, float unit) {
      this.unit = unit;
      this.width = Math.min(maxWidth, 660.0F * unit);
      this.x = right - this.width;
      this.y = top;
      float pad = 16.0F * unit;
      float labelWidth = 118.0F * unit;
      float chipHeight = 30.0F * unit;
      float gap = 8.0F * unit;
      float size = this.chipText();
      this.chips.clear();
      float headerHeight = 30.0F * unit;
      String clearLabel = "Clear all";
      float clearWidth = MenuText.width(clearLabel, size) + 24.0F * unit;
      this.clear = new RoomFilterPanel.Chip(-1, -1, clearLabel, this.x + this.width - pad - clearWidth, this.y + pad, clearWidth, headerHeight - 4.0F * unit);
      float cursorY = this.y + pad + headerHeight + gap;

      for (int group = 0; group < GROUPS.size(); group++) {
         float chipX = this.x + pad + labelWidth;
         float rowTop = cursorY;

         for (int option = 0; option < ((RoomFilterPanel.Group)GROUPS.get(group)).options().size(); option++) {
            String label = (String)((RoomFilterPanel.Group)GROUPS.get(group)).options().get(option);
            float chipWidth = MenuText.width(label, size) + 26.0F * unit;
            if (chipX + chipWidth > this.x + this.width - pad && chipX > this.x + pad + labelWidth) {
               chipX = this.x + pad + labelWidth;
               cursorY += chipHeight + gap;
            }

            this.chips.add(new RoomFilterPanel.Chip(group, option, label, chipX, cursorY, chipWidth, chipHeight));
            chipX += chipWidth + gap;
         }

         this.chips.add(new RoomFilterPanel.Chip(group, -2, ((RoomFilterPanel.Group)GROUPS.get(group)).label(), this.x + pad, rowTop, labelWidth, chipHeight));
         cursorY += chipHeight + gap * 1.5F;
      }

      this.height = cursorY - this.y + pad - gap * 1.5F;
   }

   private float chipText() {
      return MenuLayout.textStep(11.5F * this.unit);
   }

   boolean contains(double mx, double my) {
      return this.open && mx >= this.x && mx <= this.x + this.width && my >= this.y && my <= this.y + this.height;
   }

   void render(double mouseX, double mouseY) {
      if (this.open) {
         float radius = 12.0F * this.unit;
         SkijaRenderer.globalAlpha(0.6F);
         SkijaRenderer.dropShadow(this.x, this.y + 10.0F * this.unit, this.width, this.height, 18.0F * this.unit, 0.0F, radius);
         SkijaRenderer.globalAlpha(1.0F);
         SkijaRenderer.rect(this.x, this.y, this.width, this.height, -233564648, radius);
         SkijaRenderer.hollowRect(
            this.x + this.unit * 0.5F,
            this.y + this.unit * 0.5F,
            this.width - this.unit,
            this.height - this.unit,
            this.unit,
            788529151,
            radius - this.unit * 0.5F
         );
         float size = this.chipText();
         float titleSize = MenuLayout.textStep(14.0F * this.unit);
         SkijaRenderer.textFace(
            "Filters", this.x + 16.0F * this.unit, MenuText.centredY(this.clear.y(), this.clear.height(), titleSize), titleSize, -1184277, MenuText.face()
         );
         this.drawChip(this.clear, this.clear.contains(mouseX, mouseY), false, -5196616);

         for (RoomFilterPanel.Chip chip : this.chips) {
            if (chip.option() == -2) {
               SkijaRenderer.textFace(chip.label(), chip.x(), MenuText.centredY(chip.y(), chip.height(), size), size, -6183254, MenuText.face());
            } else {
               this.drawChip(chip, chip.contains(mouseX, mouseY), picked(chip.group(), chip.option()), -1184277);
            }
         }
      }
   }

   private void drawChip(RoomFilterPanel.Chip chip, boolean hovered, boolean picked, int text) {
      float radius = chip.height() * 0.5F;
      SkijaRenderer.rect(chip.x(), chip.y(), chip.width(), chip.height(), picked ? -12959931 : (hovered ? -400152275 : -954655969), radius);
      SkijaRenderer.hollowRect(
         chip.x() + this.unit * 0.5F,
         chip.y() + this.unit * 0.5F,
         chip.width() - this.unit,
         chip.height() - this.unit,
         this.unit,
         picked ? -1964249876 : 486539263,
         radius - this.unit * 0.5F
      );
      float size = this.chipText();
      SkijaRenderer.textFace(
         chip.label(),
         chip.x() + (chip.width() - MenuText.width(chip.label(), size)) * 0.5F,
         MenuText.centredY(chip.y(), chip.height(), size),
         size,
         text,
         MenuText.face()
      );
   }

   void click(double mx, double my) {
      if (this.clear != null && this.clear.contains(mx, my)) {
         clearAll();
      } else {
         for (RoomFilterPanel.Chip chip : this.chips) {
            if (chip.option() >= 0 && chip.contains(mx, my)) {
               pick(chip.group(), chip.option());
               return;
            }
         }
      }
   }

   float[] chipCentre(String group, String option) {
      if (this.clear != null && group.equals("Filters") && option.equals(this.clear.label())) {
         return new float[]{this.clear.x() + this.clear.width() * 0.5F, this.clear.y() + this.clear.height() * 0.5F};
      } else {
         for (RoomFilterPanel.Chip chip : this.chips) {
            if (chip.option() >= 0 && ((RoomFilterPanel.Group)GROUPS.get(chip.group())).label().equals(group) && chip.label().equals(option)) {
               return new float[]{chip.x() + chip.width() * 0.5F, chip.y() + chip.height() * 0.5F};
            }
         }

         return null;
      }
   }

   static void reset() {
      clearAll();
   }

   static {
      for (int i = 0; i < PICKED.length; i++) {
         PICKED[i] = new HashSet();
      }
   }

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
   private record Chip(int group, int option, String label, float x, float y, float width, float height) {
      boolean contains(double mx, double my) {
         return mx >= this.x && mx <= this.x + this.width && my >= this.y && my <= this.y + this.height;
      }
   }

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
   private record Group(String label, RoomFilterPanel.Kind kind, List<String> options) {
   }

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
   private static enum Kind {
      MULTI,
      SINGLE;
   }
}
