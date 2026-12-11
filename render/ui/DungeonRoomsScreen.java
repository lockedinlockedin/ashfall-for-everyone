package com.notmeower.client.render.ui;

import com.notmeower.client.autoroute.ring.Ring;
import com.notmeower.client.impl.dungeon.practice.DungeonRoomFile;
import com.notmeower.client.impl.dungeon.practice.DungeonRoomFile$Entry;
import com.notmeower.client.impl.dungeon.practice.PracticeRoom;
import com.notmeower.client.impl.dungeon.practice.PracticeSession;
import com.notmeower.client.impl.dungeon.rooms.RoomData;
import com.notmeower.client.impl.modules.movement.AutoRouteModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.ui.menu.ListLayout;
import com.notmeower.client.render.ui.menu.ListScreen;
import com.notmeower.client.render.ui.menu.ListScreen$Action;
import com.notmeower.client.render.ui.menu.MenuButton;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
import com.notmeower.client.render.ui.menu.TextField;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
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
public class DungeonRoomsScreen extends ListScreen {
   private static final float[] ACTION_WIDTHS = new float[]{158.0F, 178.0F};
   protected static final float SEARCH_HEIGHT = 44.0F;
   protected static final float SEARCH_GAP = 12.0F;
   private static final float FILTER_WIDTH = 132.0F;
   private static final int FILL = -954655969;
   private static final int FILL_HOVER = -400152275;
   private static final int FILL_SELECTED = -265408203;
   private static final int EDGE = 486539263;
   private static final int EDGE_HOVER = 788529151;
   private static final int EDGE_SELECTED = 1810623724;
   private static final int NAME = -1184277;
   private static final int DETAIL = -6183254;
   private static final int PROBLEM = -5739412;
   private final TextField search = new TextField();
   private final RoomFilterPanel filters = new RoomFilterPanel();
   private final MenuButton filterButton = new MenuButton("Filters", this.filters::toggle);
   private final List<DungeonRoomsScreen.Row> all = new ArrayList();
   private List<DungeonRoomsScreen.Row> shown;
   private String shownFor = "";
   private int shownFilters = -1;
   private float[] filterBox = new float[4];
   protected String problem;

   public DungeonRoomsScreen(Screen parent) {
      this("Dungeon Rooms", parent);
      String detail = "Boss  ·  Floor 7";
      this.all.addFirst(new DungeonRoomsScreen.Row(PracticeSession.BOSS, detail, (PracticeSession.BOSS.name() + " " + detail).toLowerCase(Locale.ROOT), false));
   }

   protected DungeonRoomsScreen(String name, Screen parent) {
      super(name, parent);
      Set<String> routed = roomsWithRoutes();

      for (DungeonRoomFile$Entry entry : DungeonRoomFile.index()) {
         boolean has = routed.contains(entry.name());
         String detail = detail(entry) + (has ? "  ·  your routes" : "");
         this.all.add(new DungeonRoomsScreen.Row(entry, detail, (entry.name() + " " + detail).toLowerCase(Locale.ROOT), has));
      }

      this.shown = this.all;
   }

   private static Set<String> roomsWithRoutes() {
      Set<String> rooms = new HashSet();
      AutoRouteModule module = AutoRouteModule.I;
      if (module != null && module.book() != null) {
         for (String id : module.book().ids()) {
            for (Ring ring : module.book().rings(id)) {
               if (ring.room() != null) {
                  rooms.add(ring.room());
               }
            }
         }

         return rooms;
      } else {
         return rooms;
      }
   }

   private List<DungeonRoomsScreen.Row> shown() {
      String query = this.search.value().trim().toLowerCase(Locale.ROOT);
      if (!query.equals(this.shownFor) || this.shownFilters != RoomFilterPanel.version()) {
         this.shownFor = query;
         this.shownFilters = RoomFilterPanel.version();
         List<DungeonRoomsScreen.Row> matches = new ArrayList();

         for (DungeonRoomsScreen.Row row : this.all) {
            if (matches(row, query) && RoomFilterPanel.accepts(row.entry().data(), row.routed())) {
               matches.add(row);
            }
         }

         this.shown = matches;
         this.selected = matches.isEmpty() ? -1 : 0;
         this.scroll = 0.0F;
      }

      return this.shown;
   }

   private static boolean matches(DungeonRoomsScreen.Row row, String query) {
      if (query.isEmpty()) {
         return true;
      } else {
         for (String word : query.split("\\s+")) {
            if (!row.haystack().contains(word)) {
               return false;
            }
         }

         return true;
      }
   }

   private static String detail(DungeonRoomFile$Entry entry) {
      RoomData data = entry.data();
      if (data == null) {
         return "";
      } else {
         String type = data.type().name();
         StringBuilder out = new StringBuilder(type.charAt(0) + type.substring(1).toLowerCase(Locale.ROOT));
         out.append("  ·  ").append(data.shape().id());
         if (data.secrets() > 0) {
            out.append("  ·  ").append(data.secrets()).append(data.secrets() == 1 ? " secret" : " secrets");
         }

         return out.toString();
      }
   }

   private void openSelected() {
      List<DungeonRoomsScreen.Row> list = this.shown();
      if (this.selected >= 0 && this.selected < list.size()) {
         this.problem = PracticeRoom.open(((DungeonRoomsScreen.Row)list.get(this.selected)).entry(), this);
      }
   }

   protected void focusSearch(boolean focused) {
      this.search.setFocused(focused);
   }

   protected DungeonRoomFile$Entry selectedEntry() {
      List<DungeonRoomsScreen.Row> list = this.shown();
      return this.selected >= 0 && this.selected < list.size() ? ((DungeonRoomsScreen.Row)list.get(this.selected)).entry() : null;
   }

   @Override
   protected String heading() {
      return "Dungeon Rooms";
   }

   @Override
   protected int rowCount() {
      return this.shown().size();
   }

   @Override
   protected float rowHeight() {
      return 64.0F;
   }

   @Override
   protected String emptyMessage() {
      return this.all.isEmpty()
         ? "No rooms are bundled with this build."
         : (RoomFilterPanel.active() > 0 ? "No room matches that. Try clearing a filter." : "No room matches that.");
   }

   @Override
   protected List<ListScreen$Action> actions() {
      return List.of(
         new ListScreen$Action("Open room", this::openSelected, () -> this.selected >= 0 && this.selected < this.shown().size()),
         new ListScreen$Action("Dungeon Maker", () -> Minecraft.getInstance().setScreen(new DungeonMakerScreen(this)))
      );
   }

   @Override
   protected float[] actionWidths() {
      return ACTION_WIDTHS;
   }

   @Override
   protected void onActivate(int index) {
      this.selected = index;
      this.openSelected();
   }

   @Override
   protected ListLayout layout() {
      ListLayout base = super.layout();
      float drop = base.px(56.0F);
      return base.withList(base.listY() + drop, base.listHeight() - drop);
   }

   private void placeSearch(ListLayout layout) {
      float top = layout.listY() - layout.px(56.0F);
      float button = layout.px(132.0F);
      float gap = layout.px(10.0F);
      this.search.bounds(layout.listX(), top, layout.listWidth() - button - gap, layout.px(44.0F), layout.unit(), MenuLayout.textStep(13.0F * layout.unit()));
      this.filterBox = new float[]{layout.listX() + layout.listWidth() - button, top, button, layout.px(44.0F)};
      this.filterButton.bounds(this.filterBox[0], this.filterBox[1], this.filterBox[2], this.filterBox[3]);
      this.filters.place(layout.listX() + layout.listWidth(), top + layout.px(52.0F), layout.listWidth(), layout.unit());
   }

   @Override
   protected void drawRow(ListLayout layout, int index, float x, float y, float width, float height, boolean hovered, boolean isSelected) {
      DungeonRoomsScreen.Row row = (DungeonRoomsScreen.Row)this.shown().get(index);
      float unit = layout.unit();
      float radius = layout.rowRadius();
      SkijaRenderer.rect(x, y, width, height, isSelected ? -265408203 : (hovered ? -400152275 : -954655969), radius);
      SkijaRenderer.hollowRect(
         x + unit * 0.5F, y + unit * 0.5F, width - unit, height - unit, unit, isSelected ? 1810623724 : (hovered ? 788529151 : 486539263), radius - unit * 0.5F
      );
      float pad = 18.0F * unit;
      float inner = width - pad * 2.0F;
      float nameSize = MenuLayout.textStep(15.0F * unit);
      float detailSize = MenuLayout.textStep(11.5F * unit);
      float nameLine = 19.0F * unit;
      float detailLine = 15.0F * unit;
      float top = y + (height - nameLine - 3.0F * unit - detailLine) * 0.5F;
      SkijaRenderer.pushScissor(x + pad, y, inner, height);
      SkijaRenderer.textFace(
         MenuText.fit(row.entry().name(), inner, nameSize), x + pad, MenuText.centredY(top, nameLine, nameSize), nameSize, -1184277, MenuText.face()
      );
      String detail = row.detail();
      if (!detail.isEmpty()) {
         SkijaRenderer.textFace(
            MenuText.fit(detail, inner, detailSize),
            x + pad,
            MenuText.centredY(top + nameLine + 3.0F * unit, detailLine, detailSize),
            detailSize,
            -6183254,
            MenuText.face()
         );
      }

      SkijaRenderer.popScissor();
   }

   @Override
   protected void renderOverlay(ListLayout layout, double mouseX, double mouseY, float delta) {
      this.placeSearch(layout);
      this.search.render("Search rooms, kinds or shapes");
      int active = RoomFilterPanel.active();
      this.filterButton.setLabel(active == 0 ? "Filters" : "Filters (" + active + ")");
      this.filterButton.animate(this.filters.open() || this.filterButton.contains(mouseX, mouseY), delta);
      this.filterButton.render(layout.px(9.0F), MenuLayout.textStep(12.5F * layout.unit()), layout.unit());
      if (this.problem != null) {
         float size = MenuLayout.textStep(12.0F * layout.unit());
         float gap = layout.actionY() - (layout.listY() + layout.listHeight());
         SkijaRenderer.textFace(
            this.problem,
            (layout.width() - MenuText.width(this.problem, size)) * 0.5F,
            MenuText.centredY(layout.listY() + layout.listHeight(), gap, size),
            size,
            -5739412,
            MenuText.face()
         );
      }

      this.filters.render(mouseX, mouseY);
   }

   @Override
   protected boolean overlayHasInput() {
      return this.filters.open();
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      this.placeSearch(this.layout());
      if (event.button() != 0) {
         return super.mouseClicked(event, doubleClick);
      } else if (this.filters.open()) {
         if (this.filters.contains(event.x(), event.y())) {
            this.filters.click(event.x(), event.y());
         } else {
            this.filters.close();
         }

         return true;
      } else if (this.filterButton.contains(event.x(), event.y())) {
         this.filters.toggle();
         return true;
      } else {
         return this.search.mouseClicked(event.x(), event.y()) ? true : super.mouseClicked(event, doubleClick);
      }
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
      this.search.mouseDragged(event.x());
      return super.mouseDragged(event, dragX, dragY);
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (this.filters.open() && event.key() == 256) {
         this.filters.close();
         return true;
      } else {
         switch (event.key()) {
            case 256:
            case 257:
            case 264:
            case 265:
            case 266:
            case 267:
            case 335:
               return super.keyPressed(event);
            default:
               return this.search.keyPressed(event) ? true : super.keyPressed(event);
         }
      }
   }

   public boolean charTyped(CharacterEvent event) {
      this.search.setFocused(true);
      return this.search.charTyped((char)event.codepoint()) ? true : super.charTyped(event);
   }

   public float[] filterButtonCentre() {
      this.placeSearch(this.layout());
      return new float[]{this.filterBox[0] + this.filterBox[2] * 0.5F, this.filterBox[1] + this.filterBox[3] * 0.5F};
   }

   public boolean filtersOpen() {
      return this.filters.open();
   }

   public float[] filterChip(String group, String option) {
      this.placeSearch(this.layout());
      return this.filters.open() ? this.filters.chipCentre(group, option) : null;
   }

   public List<String> shownRooms() {
      List<String> names = new ArrayList();

      for (DungeonRoomsScreen.Row row : this.shown()) {
         names.add(row.entry().name());
      }

      return names;
   }

   public static void clearFilters() {
      RoomFilterPanel.reset();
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
   private record Row(DungeonRoomFile$Entry entry, String detail, String haystack, boolean routed) {
   }
}
