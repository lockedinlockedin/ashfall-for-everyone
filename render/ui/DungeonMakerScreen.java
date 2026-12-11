package com.notmeower.client.render.ui;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.maker.EveryRoomLayout;
import com.notmeower.client.impl.dungeon.maker.MakerGenerator;
import com.notmeower.client.impl.dungeon.maker.MakerLayout;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.Door;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.DoorKind;
import com.notmeower.client.impl.dungeon.maker.MakerLayout.Placed;
import com.notmeower.client.impl.dungeon.practice.DungeonRoomFile$Entry;
import com.notmeower.client.impl.dungeon.practice.PracticeRoom;
import com.notmeower.client.impl.dungeon.rooms.RoomData;
import com.notmeower.client.impl.dungeon.rooms.RoomPlacement;
import com.notmeower.client.impl.dungeon.rooms.RoomRotation;
import com.notmeower.client.impl.dungeon.rooms.RoomType;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.ui.DungeonMakerScreen.1;
import com.notmeower.client.render.ui.DungeonMakerScreen.Board;
import com.notmeower.client.render.ui.DungeonMakerScreen.Drag;
import com.notmeower.client.render.ui.DungeonMakerScreen.Snapshot;
import com.notmeower.client.render.ui.menu.ListLayout;
import com.notmeower.client.render.ui.menu.ListScreen$Action;
import com.notmeower.client.render.ui.menu.MenuButton;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
import com.notmeower.client.render.ui.menu.TextField;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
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
public final class DungeonMakerScreen extends DungeonRoomsScreen {
   private static final float[] ACTIONS = new float[]{112.0F, 150.0F, 112.0F, 112.0F, 150.0F};
   private static final List<RoomRotation> TURNS = List.of(RoomRotation.SOUTH, RoomRotation.WEST, RoomRotation.NORTH, RoomRotation.EAST);
   private static final double DRAG_START = 5.0;
   private static final int GRID_FILL = 855638016;
   private static final int CELL = 452984831;
   private static final int CELL_HOVER = 872415231;
   private static final int GHOST_OK = -1939883937;
   private static final int GHOST_BAD = -1934074017;
   private static final int LABEL = -1184277;
   private static final int NOTE = -6183254;
   private static final int WARN = -3561364;
   private static final int SIDE_TICK = -1929379841;
   private static final int BAD_DOOR = -2078648;
   private static final int PANEL_FILL = -233564648;
   private static final int PANEL_EDGE = 788529151;
   private static final int ROW_HOVER = -400152275;
   private static final int ARROW = -2565934;
   private static boolean helpSeen;
   private final TextField name = new TextField();
   private final MenuButton helpButton = new MenuButton("?", () -> {});
   private final List<Placed> rooms = new ArrayList();
   private final List<Door> doors = new ArrayList();
   private boolean loadOpen;
   private boolean helpOpen;
   private List<String> saved = List.of();
   private double pointerX = -1.0;
   private double pointerY = -1.0;
   private String note;
   private volatile boolean generating;
   private int version;
   private int warnedFor = -1;
   private String warning;
   private Drag drag;
   private boolean listPress;
   private double pressX;
   private double pressY;
   private static final int HISTORY = 200;
   private final ArrayDeque<Snapshot> history = new ArrayDeque();
   private Placed ghostFor;
   private List<int[]> ghostSides = List.of();
   private Placed[][] occupied = new Placed[6][6];
   private final Set<Door> deadDoors = new HashSet();
   private final List<int[]> sideTicks = new ArrayList();
   private static final String[] PRESETS = new String[]{"Every room"};

   public DungeonMakerScreen(Screen parent) {
      super("Dungeon Maker", parent);
      this.name.setValue("My Dungeon");
      if (!helpSeen) {
         helpSeen = true;
         this.helpOpen = true;
      }
   }

   public DungeonMakerScreen(Screen parent, MakerLayout layout) {
      this(parent);
      this.helpOpen = false;
      this.rooms.addAll(layout.rooms());
      this.doors.addAll(layout.doors());
      this.name.setValue(layout.name());
      this.changed();
   }

   public static Screen afterPlaying(Screen menu) {
      MakerLayout layout = PracticeRoom.takePlayed();
      return (Screen)(layout == null ? menu : new DungeonMakerScreen(new DungeonRoomsScreen(menu), layout));
   }

   private Board board(ListLayout full) {
      float top = full.listY() - full.px(56.0F);
      float nameHeight = full.px(44.0F);
      float gridTop = top + nameHeight + full.px(12.0F);
      float side = Math.min(full.listY() + full.listHeight() - gridTop, full.listWidth() * 0.5F);
      return new Board(full.listX(), gridTop, side, top, nameHeight, full.unit());
   }

   private Board board() {
      return this.board(super.layout());
   }

   @Override
   protected ListLayout layout() {
      ListLayout full = super.layout();
      Board board = this.board(full);
      float x = board.x() + board.side() + full.px(28.0F);
      return full.withBand(x, full.listY(), full.listX() + full.listWidth() - x, full.listHeight());
   }

   private void placeName(Board board) {
      float help = board.nameHeight();
      float gap = board.unit() * 8.0F;
      this.name.bounds(board.x(), board.nameY(), board.side() - help - gap, board.nameHeight(), board.unit(), MenuLayout.textStep(13.0F * board.unit()));
      this.helpButton.bounds(board.x() + board.side() - help, board.nameY(), help, board.nameHeight());
   }

   public MakerLayout current() {
      return new MakerLayout(this.name.value().trim().isEmpty() ? "My Dungeon" : this.name.value().trim(), this.rooms, this.doors);
   }

   private static RoomRotation turn(String room, RoomRotation from) {
      return !RoomPlacement.turnable(MakerLayout.data(room)) ? RoomRotation.SOUTH : (RoomRotation)TURNS.get((TURNS.indexOf(from) + 1) % TURNS.size());
   }

   private boolean fits(List<int[]> cells) {
      if (cells.isEmpty()) {
         return false;
      } else {
         for (int[] cell : cells) {
            if (cell[0] < 0 || cell[1] < 0 || cell[0] >= 6 || cell[1] >= 6) {
               return false;
            }

            if (this.occupied[cell[0]][cell[1]] != null) {
               return false;
            }
         }

         return true;
      }
   }

   private boolean placed(String room) {
      for (Placed placed : this.rooms) {
         if (placed.room().equals(room)) {
            return true;
         }
      }

      return false;
   }

   private Placed at(int x, int z) {
      return x >= 0 && z >= 0 && x < 6 && z < 6 ? this.occupied[x][z] : null;
   }

   private Placed landing(int x, int z) {
      return new Placed(this.drag.room(), x - this.drag.grabX(), z - this.drag.grabZ(), this.drag.rotation());
   }

   private void remove(int x, int z) {
      Placed placed = this.at(x, z);
      if (placed != null) {
         this.remember();
         this.rooms.remove(placed);
         List<int[]> cells = MakerLayout.cells(placed);
         this.doors.removeIf(door -> touches(cells, door));
         this.changed();
      }
   }

   private static boolean touches(List<int[]> cells, Door door) {
      for (int[] cell : cells) {
         if (cell[0] == door.x() && cell[1] == door.z() || cell[0] == door.otherX() && cell[1] == door.otherZ()) {
            return true;
         }
      }

      return false;
   }

   private void pickUp(int x, int z) {
      Placed placed = this.at(x, z);
      if (placed != null) {
         this.remember();
         List<int[]> cells = MakerLayout.cells(placed);
         List<Door> own = new ArrayList();

         for (Door door : this.doors) {
            if (touches(cells, door)) {
               own.add(door);
            }
         }

         this.rooms.remove(placed);
         this.doors.removeAll(own);
         this.drag = new Drag(placed.room(), placed.rotation(), placed, own, x - placed.x(), z - placed.z());
         this.changed();
      }
   }

   private void drop(double px, double py) {
      Drag dragged = this.drag;
      this.drag = null;
      if (dragged != null) {
         int[] cell = this.board().cellAt(px, py);
         if (cell != null) {
            Placed landed = new Placed(dragged.room(), cell[0] - dragged.grabX(), cell[1] - dragged.grabZ(), dragged.rotation());
            if (this.fits(MakerLayout.cells(landed))) {
               if (dragged.origin() == null) {
                  this.remember();
               }

               this.rooms.add(landed);
               if (dragged.origin() != null && landed.x() == dragged.origin().x() && landed.z() == dragged.origin().z() && sameCells(landed, dragged.origin())) {
                  this.doors.addAll(dragged.originDoors());
               }

               this.changed();
            } else {
               if (dragged.origin() != null) {
                  this.rooms.add(dragged.origin());
                  this.doors.addAll(dragged.originDoors());
                  this.changed();
               }
            }
         } else {
            if (dragged.origin() != null) {
               this.changed();
            }
         }
      }
   }

   private static boolean sameCells(Placed a, Placed b) {
      List<int[]> x = MakerLayout.cells(a);
      List<int[]> y = MakerLayout.cells(b);
      if (x.size() != y.size()) {
         return false;
      } else {
         for (int[] cell : x) {
            boolean found = false;

            for (int[] other : y) {
               found |= other[0] == cell[0] && other[1] == cell[1];
            }

            if (!found) {
               return false;
            }
         }

         return true;
      }
   }

   private void turnPlaced(int x, int z) {
      Placed placed = this.at(x, z);
      if (placed != null && onBoard(placed) && RoomPlacement.turnable(MakerLayout.data(placed.room()))) {
         this.remember();
         this.rooms.remove(placed);

         for (int[] cell : MakerLayout.cells(placed)) {
            this.occupied[cell[0]][cell[1]] = null;
         }

         RoomRotation rotation = placed.rotation();

         for (int i = 0; i < TURNS.size() - 1; i++) {
            rotation = turn(placed.room(), rotation);
            Placed turned = new Placed(placed.room(), placed.x(), placed.z(), rotation);
            if (this.fits(MakerLayout.cells(turned))) {
               this.rooms.add(turned);
               List<int[]> cells = MakerLayout.cells(turned);
               this.doors.removeIf(door -> touches(MakerLayout.cells(placed), door) && !touches(cells, door));
               this.changed();
               return;
            }
         }

         this.rooms.add(placed);
         this.changed();
      }
   }

   private int[] slotAt(Board board, double px, double py) {
      float step = board.step();
      float reach = board.pad() * 2.0F + step * 0.06F;

      for (int x = 0; x < 6; x++) {
         for (int z = 0; z < 6; z++) {
            float midY = board.y() + step * (z + 0.5F);
            float midX = board.x() + step * (x + 0.5F);
            if (x + 1 < 6 && Math.abs(px - (board.x() + step * (x + 1))) <= reach && Math.abs(py - midY) <= step * 0.3F && this.differentRooms(x, z, x + 1, z)) {
               return new int[]{x, z, 1};
            }

            if (z + 1 < 6 && Math.abs(py - (board.y() + step * (z + 1))) <= reach && Math.abs(px - midX) <= step * 0.3F && this.differentRooms(x, z, x, z + 1)) {
               return new int[]{x, z, 0};
            }
         }
      }

      return null;
   }

   private boolean differentRooms(int ax, int az, int bx, int bz) {
      Placed a = this.at(ax, az);
      Placed b = this.at(bx, bz);
      return a != null && b != null && a != b;
   }

   private void cycleDoor(int x, int z, boolean east) {
      this.remember();
      Door old = this.current().doorAt(x, z, east ? x + 1 : x, east ? z : z + 1);
      if (old != null) {
         this.doors.remove(old);
      }

      DoorKind next = old == null ? DoorKind.OPEN : (old.kind() == DoorKind.OPEN ? DoorKind.WITHER : (old.kind() == DoorKind.WITHER ? DoorKind.BLOOD : null));
      if (next != null) {
         this.doors.add(new Door(x, z, east, next));
      }

      this.changed();
   }

   private static List<int[]> sides(Placed placed) {
      List<int[]> out = new ArrayList();
      List<int[]> cells = MakerLayout.cells(placed);

      for (int[] cell : cells) {
         for (int[] side : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            if (!has(cells, cell[0] + side[0], cell[1] + side[1]) && MakerLayout.opensOnto(placed, cell[0], cell[1], side[0], side[1])) {
               out.add(new int[]{cell[0], cell[1], side[0], side[1]});
            }
         }
      }

      return out;
   }

   private List<int[]> ghostSides(Placed landed) {
      if (!landed.equals(this.ghostFor)) {
         this.ghostFor = landed;
         this.ghostSides = sides(landed);
      }

      return this.ghostSides;
   }

   private void changed() {
      MakerLayout oriented = this.current().oriented();
      this.rooms.clear();
      this.rooms.addAll(oriented.rooms());
      this.occupied = new Placed[6][6];
      this.sideTicks.clear();

      for (Placed placed : this.rooms) {
         for (int[] cell : MakerLayout.cells(placed)) {
            if (cell[0] >= 0 && cell[1] >= 0 && cell[0] < 6 && cell[1] < 6) {
               this.occupied[cell[0]][cell[1]] = placed;
            }
         }

         if (onBoard(placed)) {
            this.sideTicks.addAll(sides(placed));
         }
      }

      MakerLayout layout = this.current();
      this.deadDoors.clear();

      for (Door door : this.doors) {
         if (!layout.works(door)) {
            this.deadDoors.add(door);
         }
      }

      this.version++;
      this.note = null;
      this.problem = null;
   }

   private void remember() {
      Snapshot now = new Snapshot(List.copyOf(this.rooms), List.copyOf(this.doors));
      if (!now.equals(this.history.peekLast())) {
         this.history.addLast(now);

         while (this.history.size() > 200) {
            this.history.removeFirst();
         }
      }
   }

   private void undo() {
      Snapshot now = new Snapshot(List.copyOf(this.rooms), List.copyOf(this.doors));

      while (!this.history.isEmpty()) {
         Snapshot before = (Snapshot)this.history.removeLast();
         if (!before.equals(now)) {
            this.rooms.clear();
            this.rooms.addAll(before.rooms());
            this.doors.clear();
            this.doors.addAll(before.doors());
            this.changed();
            return;
         }
      }

      this.note = "Nothing to undo.";
   }

   private void load(String layoutName) {
      try {
         MakerLayout layout = MakerLayout.load(layoutName);
         this.remember();
         this.rooms.clear();
         this.rooms.addAll(layout.rooms());
         this.doors.clear();
         this.doors.addAll(layout.doors());
         this.name.setValue(layout.name());
         this.changed();
         this.note = "Loaded " + layout.name() + ".";
      } catch (Exception var3) {
         this.note = "Could not load " + layoutName + ".";
      }

      this.loadOpen = false;
   }

   private void generate() {
      this.generating = true;
      this.note = "Drawing a dungeon...";
      long seed = System.nanoTime();
      CompletableFuture.supplyAsync(() -> MakerGenerator.generate(new Random(seed), "Random Dungeon"))
         .whenComplete((layout, failure) -> Minecraft.getInstance().execute(() -> {
            this.generating = false;
            if (layout == null) {
               this.note = "Could not draw a dungeon. Try again.";
            } else {
               this.remember();
               this.rooms.clear();
               this.rooms.addAll(layout.rooms());
               this.doors.clear();
               this.doors.addAll(layout.doors());
               if (this.name.value().trim().isEmpty()) {
                  this.name.setValue(layout.name());
               }

               this.changed();
               this.note = "Drew a dungeon of " + layout.rooms().size() + " rooms.";
            }
         }));
   }

   private void everyRoom() {
      this.generating = true;
      this.note = "Laying out every room...";
      CompletableFuture.supplyAsync(EveryRoomLayout::build).whenComplete((layout, failure) -> Minecraft.getInstance().execute(() -> {
         this.generating = false;
         if (layout == null) {
            this.note = "Could not lay out every room.";
            Logger.error("maker every room preset failed, failure=" + failure + ", why=" + EveryRoomLayout.lastFailure().replace('\n', ';'));
         } else {
            this.remember();
            this.rooms.clear();
            this.rooms.addAll(layout.rooms());
            this.doors.clear();
            this.doors.addAll(layout.doors());
            this.name.setValue(layout.name());
            this.changed();
            this.note = "All " + layout.rooms().size() + " rooms. The board shows the start; Play builds all of it.";
         }
      }));
   }

   private void save() {
      try {
         this.current().save();
         this.note = "Saved " + this.current().name() + ".";
      } catch (Exception var2) {
         this.note = "Could not save it.";
      }
   }

   private void play() {
      this.problem = PracticeRoom.open(this.current(), this);
   }

   private String warning() {
      if (this.warnedFor == this.version) {
         return this.warning;
      } else {
         this.warnedFor = this.version;
         this.warning = null;
         if (this.rooms.isEmpty()) {
            return null;
         } else {
            MakerLayout layout = this.current();
            Set<String> seen = new HashSet();

            for (Placed placed : this.rooms) {
               if (!seen.add(placed.room())) {
                  this.warning = placed.room()
                     + " is in the dungeon twice. A floor has each room once, and the etherwarp routing cannot find its way through the second one. Swap one out.";
                  return this.warning;
               }
            }

            int dead = this.deadDoors.size();
            if (dead > 0) {
               this.warning = dead == 1
                  ? "The red door leads into a wall: a room there has no opening on that side."
                  : "The red doors lead into walls: rooms there have no opening on those sides.";
               return this.warning;
            } else {
               Placed entrance = layout.entrance();
               if (entrance == null) {
                  this.warning = "No Entrance yet. You will start in the first room placed.";
                  return this.warning;
               } else {
                  Set<Placed> reached = new HashSet();
                  ArrayDeque<Placed> pending = new ArrayDeque();
                  reached.add(entrance);
                  pending.add(entrance);

                  while (!pending.isEmpty()) {
                     Placed at = (Placed)pending.poll();
                     List<int[]> cells = MakerLayout.cells(at);

                     for (Door door : this.doors) {
                        if (touches(cells, door)) {
                           for (Placed other : List.of(layout.at(door.x(), door.z()), layout.at(door.otherX(), door.otherZ()))) {
                              if (other != null && reached.add(other)) {
                                 pending.add(other);
                              }
                           }
                        }
                     }
                  }

                  int cut = this.rooms.size() - reached.size();
                  if (cut > 0) {
                     this.warning = cut + (cut == 1 ? " room has" : " rooms have") + " no door leading to it from the Entrance.";
                  }

                  return this.warning;
               }
            }
         }
      }
   }

   @Override
   protected String heading() {
      return "Dungeon Maker";
   }

   @Override
   protected List<ListScreen$Action> actions() {
      return List.of(new ListScreen$Action("Clear", () -> {
         this.remember();
         this.rooms.clear();
         this.doors.clear();
         this.changed();
      }, () -> !this.rooms.isEmpty()), new ListScreen$Action("Generate", this::generate, () -> !this.generating), new ListScreen$Action("Load", () -> {
         this.saved = MakerLayout.saved();
         this.loadOpen = true;
      }), new ListScreen$Action("Save", this::save, () -> !this.rooms.isEmpty()), new ListScreen$Action("Play", this::play, () -> !this.rooms.isEmpty()));
   }

   @Override
   protected float[] actionWidths() {
      return ACTIONS;
   }

   @Override
   protected void onRowPressed(int index, boolean doubleClick, double mouseX, double mouseY) {
      this.selected = index;
      this.listPress = true;
      this.pressX = mouseX;
      this.pressY = mouseY;
   }

   @Override
   protected void renderOverlay(ListLayout layout, double mouseX, double mouseY, float delta) {
      this.pointerX = mouseX;
      this.pointerY = mouseY;
      Board board = this.board();
      this.placeName(board);
      this.name.render("Name this dungeon");
      this.helpButton.animate(this.helpOpen || this.helpButton.contains(mouseX, mouseY), delta);
      this.helpButton.render(board.unit() * 9.0F, MenuLayout.textStep(14.0F * board.unit()), board.unit());
      this.drawGrid(board, mouseX, mouseY);
      String line = this.problem != null ? null : (this.note != null ? this.note : this.warning());
      if (line != null) {
         float size = MenuLayout.textStep(12.0F * layout.unit());
         float gap = layout.actionY() - (layout.listY() + layout.listHeight());
         SkijaRenderer.textFace(
            MenuText.fit(line, board.side(), size),
            board.x(),
            MenuText.centredY(layout.listY() + layout.listHeight(), gap, size),
            size,
            this.note == null ? -3561364 : -6183254,
            MenuText.face()
         );
      }

      super.renderOverlay(layout, mouseX, mouseY, delta);
      if (this.drag != null) {
         this.drawDrag(board, mouseX, mouseY);
      }

      if (this.helpOpen) {
         this.drawHelp(board);
      }

      if (this.loadOpen) {
         this.drawLoadPanel(layout, mouseX, mouseY);
      }
   }

   private void drawGrid(Board board, double mouseX, double mouseY) {
      float unit = board.unit();
      SkijaRenderer.rect(
         board.x() - board.pad(), board.y() - board.pad(), board.side() + board.pad() * 2.0F, board.side() + board.pad() * 2.0F, 855638016, 12.0F * unit
      );
      boolean live = this.drag == null && !this.loadOpen && !this.helpOpen && !this.overlayHasInput();
      int[] hover = live ? board.cellAt(mouseX, mouseY) : null;
      int[] slot = hover == null ? null : this.slotAt(board, mouseX, mouseY);
      float size = board.cellSize();
      float radius = 5.0F * unit;

      for (int x = 0; x < 6; x++) {
         for (int z = 0; z < 6; z++) {
            if (this.occupied[x][z] == null) {
               SkijaRenderer.rect(board.cellX(x), board.cellY(z), size, size, 452984831, radius);
            }
         }
      }

      Placed hovered = hover != null && slot == null ? this.occupied[hover[0]][hover[1]] : null;

      for (Placed placed : this.rooms) {
         if (onBoard(placed)) {
            this.drawRoom(board, placed, placed == hovered);
         }
      }

      this.drawSideTicks(board);

      for (Door door : this.doors) {
         if (onBoard(door.x(), door.z()) && onBoard(door.otherX(), door.otherZ())) {
            this.drawDoor(board, door.x(), door.z(), door.east(), doorColour(door.kind()), false);
            if (this.deadDoors.contains(door)) {
               this.drawDoor(board, door.x(), door.z(), door.east(), -2078648, true);
            }
         }
      }

      if (slot != null) {
         this.drawDoor(board, slot[0], slot[1], slot[2] == 1, -1711276033, true);
      }

      if (hover != null && slot == null && this.occupied[hover[0]][hover[1]] == null) {
         SkijaRenderer.rect(board.cellX(hover[0]), board.cellY(hover[1]), size, size, 872415231, radius);
      }
   }

   private void drawDrag(Board board, double mouseX, double mouseY) {
      int[] cell = board.cellAt(mouseX, mouseY);
      float size = board.cellSize();
      if (cell != null) {
         Placed landed = this.landing(cell[0], cell[1]);
         List<int[]> cells = MakerLayout.cells(landed);
         int colour = this.fits(cells) ? -1939883937 : -1934074017;

         for (int[] c : cells) {
            if (c[0] >= 0 && c[1] >= 0 && c[0] < 6 && c[1] < 6) {
               SkijaRenderer.rect(board.cellX(c[0]), board.cellY(c[1]), size, size, colour, 5.0F * board.unit());
            }
         }

         drawTicks(board, this.ghostSides(landed), 1.0F, 0.0F, 0.0F);
      } else {
         List<int[]> cells = MakerLayout.cells(new Placed(this.drag.room(), 0, 0, this.drag.rotation()));
         RoomData data = MakerLayout.data(this.drag.room());
         int colour = roomColour(data == null ? RoomType.UNKNOWN : data.type()) & 16777215 | -1342177280;
         float small = size * 0.6F;
         float step = board.step() * 0.6F;

         for (int[] cx : cells) {
            SkijaRenderer.rect(
               (float)mouseX + (cx[0] - this.drag.grabX()) * step - small * 0.5F,
               (float)mouseY + (cx[1] - this.drag.grabZ()) * step - small * 0.5F,
               small,
               small,
               colour,
               4.0F * board.unit()
            );
         }

         float scale = 0.6F;
         drawTicks(
            board,
            this.ghostSides(new Placed(this.drag.room(), 0, 0, this.drag.rotation())),
            scale,
            (float)mouseX - (board.cellX(this.drag.grabX()) + size * 0.5F) * scale,
            (float)mouseY - (board.cellY(this.drag.grabZ()) + size * 0.5F) * scale
         );
         float text = MenuLayout.textStep(10.5F * board.unit());
         SkijaRenderer.textFace(this.drag.room(), (float)mouseX + small * 0.6F, (float)mouseY - small * 0.6F, text, -1184277, MenuText.face());
      }
   }

   private static boolean onBoard(int x, int z) {
      return x >= 0 && z >= 0 && x < 6 && z < 6;
   }

   private static boolean onBoard(Placed placed) {
      for (int[] cell : MakerLayout.cells(placed)) {
         if (!onBoard(cell[0], cell[1])) {
            return false;
         }
      }

      return true;
   }

   private void drawRoom(Board board, Placed placed, boolean hot) {
      RoomData data = MakerLayout.data(placed.room());
      int colour = roomColour(data == null ? RoomType.UNKNOWN : data.type());
      if (hot) {
         colour = lighter(colour);
      }

      List<int[]> cells = MakerLayout.cells(placed);
      float size = board.cellSize();
      float pad = board.pad();

      for (int[] cell : cells) {
         SkijaRenderer.rect(board.cellX(cell[0]), board.cellY(cell[1]), size, size, colour, 4.0F * board.unit());
         if (has(cells, cell[0] + 1, cell[1])) {
            SkijaRenderer.rect(board.cellX(cell[0]) + size - 1.0F, board.cellY(cell[1]), pad * 2.0F + 2.0F, size, colour, 0.0F);
         }

         if (has(cells, cell[0], cell[1] + 1)) {
            SkijaRenderer.rect(board.cellX(cell[0]), board.cellY(cell[1]) + size - 1.0F, size, pad * 2.0F + 2.0F, colour, 0.0F);
         }

         if (has(cells, cell[0] + 1, cell[1]) && has(cells, cell[0], cell[1] + 1) && has(cells, cell[0] + 1, cell[1] + 1)) {
            SkijaRenderer.rect(board.cellX(cell[0]) + size - 1.0F, board.cellY(cell[1]) + size - 1.0F, pad * 2.0F + 2.0F, pad * 2.0F + 2.0F, colour, 0.0F);
         }
      }

      int[] labelCell = labelCell(cells);
      float top;
      float width;
      float height;
      float left;
      if (labelCell != null) {
         left = board.cellX(labelCell[0]);
         top = board.cellY(labelCell[1]);
         width = size;
         height = size;
      } else {
         int minX = cells.stream().mapToInt(c -> c[0]).min().orElse(0);
         int maxX = cells.stream().mapToInt(c -> c[0]).max().orElse(0);
         int minZ = cells.stream().mapToInt(c -> c[1]).min().orElse(0);
         int maxZ = cells.stream().mapToInt(c -> c[1]).max().orElse(0);
         left = board.cellX(minX);
         top = board.cellY(minZ);
         width = board.cellX(maxX) + size - left;
         height = board.cellY(maxZ) + size - top;
      }

      float text = MenuLayout.textStep(10.5F * board.unit());
      String label = MenuText.fit(placed.room(), width - 6.0F * board.unit(), text);
      SkijaRenderer.textFace(label, left + (width - MenuText.width(label, text)) * 0.5F, MenuText.centredY(top, height, text), text, -1184277, MenuText.face());
   }

   private void drawSideTicks(Board board) {
      drawTicks(board, this.sideTicks, 1.0F, 0.0F, 0.0F);
   }

   private static void drawTicks(Board board, List<int[]> ticks, float scale, float dx, float dy) {
      float size = board.cellSize();
      float tick = size * 0.28F;
      float thick = Math.max(2.0F, size * 0.06F);

      for (int[] side : ticks) {
         float x;
         float y;
         float w;
         float h;
         if (side[2] != 0) {
            x = side[2] > 0 ? board.cellX(side[0]) + size - thick : board.cellX(side[0]);
            y = board.cellY(side[1]) + (size - tick) * 0.5F;
            w = thick;
            h = tick;
         } else {
            x = board.cellX(side[0]) + (size - tick) * 0.5F;
            y = side[3] > 0 ? board.cellY(side[1]) + size - thick : board.cellY(side[1]);
            w = tick;
            h = thick;
         }

         SkijaRenderer.rect(x * scale + dx, y * scale + dy, w * scale, h * scale, -1929379841, thick * 0.5F * scale);
      }
   }

   private static int lighter(int colour) {
      int r = Math.min(255, (colour >> 16 & 0xFF) + 28);
      int g = Math.min(255, (colour >> 8 & 0xFF) + 28);
      int b = Math.min(255, (colour & 0xFF) + 28);
      return colour & 0xFF000000 | r << 16 | g << 8 | b;
   }

   private static int[] labelCell(List<int[]> cells) {
      if (cells.size() != 3) {
         return null;
      } else {
         for (int[] cell : cells) {
            boolean across = has(cells, cell[0] + 1, cell[1]) || has(cells, cell[0] - 1, cell[1]);
            boolean down = has(cells, cell[0], cell[1] + 1) || has(cells, cell[0], cell[1] - 1);
            if (across && down) {
               return cell;
            }
         }

         return null;
      }
   }

   private static boolean has(List<int[]> cells, int x, int z) {
      for (int[] cell : cells) {
         if (cell[0] == x && cell[1] == z) {
            return true;
         }
      }

      return false;
   }

   private void drawDoor(Board board, int x, int z, boolean east, int colour, boolean outline) {
      float step = board.step();
      float size = step * 0.2F;
      float cx = east ? board.x() + step * (x + 1) : board.x() + step * (x + 0.5F);
      float cy = east ? board.y() + step * (z + 0.5F) : board.y() + step * (z + 1);
      if (outline) {
         SkijaRenderer.hollowRect(cx - size * 0.5F, cy - size * 0.5F, size, size, Math.max(1.0F, board.unit() * 1.5F), colour, 2.0F * board.unit());
      } else {
         SkijaRenderer.rect(cx - size * 0.5F, cy - size * 0.5F, size, size, colour, 2.0F * board.unit());
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static int roomColour(RoomType type) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$rooms$RoomType[type.ordinal()]) {
         case 1 -> -9099654;
         case 2 -> -2849252;
         case 3 -> -3886050;
         case 4 -> -14511574;
         case 5 -> -5365728;
         case 6 -> -2396742;
         case 7 -> -12817240;
         case 8 -> -11184811;
         default -> -9549014;
      };
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static int doorColour(DoorKind kind) {
      return switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$maker$MakerLayout$DoorKind[kind.ordinal()]) {
         case 1 -> -15461356;
         case 2 -> -3135448;
         default -> -7709132;
      };
   }

   private void drawHelp(Board board) {
      float unit = board.unit();
      float x = board.x() - board.pad();
      float y = board.y() - board.pad();
      float side = board.side() + board.pad() * 2.0F;
      SkijaRenderer.rect(x, y, side, side, -233564648, 12.0F * unit);
      SkijaRenderer.hollowRect(x + unit * 0.5F, y + unit * 0.5F, side - unit, side - unit, unit, 788529151, 11.5F * unit);
      float rowHeight = side / 5.4F;
      float c = rowHeight * 0.34F;
      float text = MenuLayout.textStep(12.5F * unit);
      String[] words = new String[]{"Drag in", "Click gap", "R or scroll", "Drag out", "Door sides"};

      for (int row = 0; row < 5; row++) {
         float top = y + rowHeight * (0.2F + row);
         float mid = top + rowHeight * 0.5F;
         float left = x + side * 0.08F;
         switch (row) {
            case 0:
               SkijaRenderer.rect(left, mid - c * 0.35F, c * 1.6F, c * 0.7F, -14013135, 4.0F * unit);
               arrow(left + c * 1.8F, mid, left + c * 3.2F, mid, unit);
               SkijaRenderer.rect(left + c * 3.4F, mid - c * 0.5F, c, c, -9549014, 4.0F * unit);
               break;
            case 1:
               SkijaRenderer.rect(left, mid - c * 0.5F, c, c, -9549014, 4.0F * unit);
               SkijaRenderer.rect(left + c * 1.3F, mid - c * 0.5F, c, c, -9549014, 4.0F * unit);
               SkijaRenderer.rect(left + c * 1.02F, mid - c * 0.13F, c * 0.26F, c * 0.26F, -7709132, 2.0F * unit);
               arrow(left + c * 2.6F, mid, left + c * 3.1F, mid, unit);
               float dot = c * 0.3F;
               SkijaRenderer.rect(left + c * 3.3F, mid - dot * 0.5F, dot, dot, -7709132, 2.0F * unit);
               SkijaRenderer.rect(left + c * 3.3F + dot * 1.4F, mid - dot * 0.5F, dot, dot, -15461356, 2.0F * unit);
               SkijaRenderer.hollowRect(left + c * 3.3F + dot * 1.4F, mid - dot * 0.5F, dot, dot, unit, 1728053247, 2.0F * unit);
               SkijaRenderer.rect(left + c * 3.3F + dot * 2.8F, mid - dot * 0.5F, dot, dot, -3135448, 2.0F * unit);
               break;
            case 2:
               SkijaRenderer.rect(left + c * 0.3F, mid - c * 0.5F, c * 0.5F, c, -9549014, 3.0F * unit);
               SkijaRenderer.rect(left + c * 0.3F, mid, c, c * 0.5F, -9549014, 3.0F * unit);
               turnArrow(left + c * 2.4F, mid, c * 0.55F, unit);
               break;
            case 3:
               SkijaRenderer.rect(left, mid - c * 0.5F, c, c, -9549014, 4.0F * unit);
               arrow(left + c * 1.2F, mid, left + c * 2.4F, mid, unit);
               float cross = c * 0.3F;
               float cx = left + c * 2.9F;
               SkijaRenderer.line(cx - cross, mid - cross, cx + cross, mid + cross, 2.0F * unit, -2078648);
               SkijaRenderer.line(cx - cross, mid + cross, cx + cross, mid - cross, 2.0F * unit, -2078648);
               break;
            default:
               SkijaRenderer.rect(left, mid - c * 0.5F, c, c, -9549014, 4.0F * unit);
               float thick = Math.max(2.0F, c * 0.08F);
               SkijaRenderer.rect(left + c - thick, mid - c * 0.15F, thick, c * 0.3F, -1929379841, thick * 0.5F);
               SkijaRenderer.rect(left + c * 0.35F, mid + c * 0.5F - thick, c * 0.3F, thick, -1929379841, thick * 0.5F);
               float red = c * 0.28F;
               SkijaRenderer.hollowRect(left + c * 1.6F, mid - red * 0.5F, red, red, 1.5F * unit, -2078648, 2.0F * unit);
               SkijaRenderer.line(left + c * 2.1F, mid, left + c * 2.5F, mid, 1.5F * unit, -6183254);
               SkijaRenderer.rect(left + c * 2.7F, mid - c * 0.35F, c * 0.7F, c * 0.7F, -11908534, 3.0F * unit);
         }

         SkijaRenderer.textFace(words[row], x + side * 0.62F, MenuText.centredY(top, rowHeight, text), text, -1184277, MenuText.face());
      }
   }

   private static void arrow(float x1, float y1, float x2, float y2, float unit) {
      SkijaRenderer.line(x1, y1, x2, y2, 2.0F * unit, -2565934);
      float head = 5.0F * unit;
      SkijaRenderer.polygon(new float[]{x2 + head * 0.6F, y2, x2 - head * 0.6F, y2 - head * 0.7F, x2 - head * 0.6F, y2 + head * 0.7F}, -2565934);
   }

   private static void turnArrow(float cx, float cy, float radius, float unit) {
      int steps = 18;
      float[] points = new float[(steps + 1) * 2];

      for (int i = 0; i <= steps; i++) {
         double angle = Math.toRadians(-90.0 + 270.0 * i / steps);
         points[i * 2] = cx + (float)Math.cos(angle) * radius;
         points[i * 2 + 1] = cy + (float)Math.sin(angle) * radius;
      }

      SkijaRenderer.polyline(points, 2.0F * unit, -2565934, false);
      float hx = cx - radius;
      float head = 5.0F * unit;
      SkijaRenderer.polygon(new float[]{hx, cy - head, hx - head * 0.8F, cy + head * 0.3F, hx + head * 0.8F, cy + head * 0.3F}, -2565934);
   }

   private int loadRows() {
      return Math.min(PRESETS.length + this.saved.size(), 10);
   }

   private float[] loadPanel(ListLayout layout) {
      float rowHeight = layout.px(34.0F);
      float width = layout.px(320.0F);
      int rows = this.loadRows();
      float height = rows * rowHeight + layout.px(16.0F);
      float x = (layout.width() - width) * 0.5F;
      float y = layout.actionY() - height - layout.px(12.0F);
      return new float[]{x, y, width, height, rowHeight};
   }

   private void drawLoadPanel(ListLayout layout, double mouseX, double mouseY) {
      float[] panel = this.loadPanel(layout);
      float unit = layout.unit();
      SkijaRenderer.rect(panel[0], panel[1], panel[2], panel[3], -233564648, 12.0F * unit);
      SkijaRenderer.hollowRect(panel[0] + unit * 0.5F, panel[1] + unit * 0.5F, panel[2] - unit, panel[3] - unit, unit, 788529151, 11.5F * unit);
      float text = MenuLayout.textStep(12.5F * unit);

      for (int i = 0; i < this.loadRows(); i++) {
         float y = panel[1] + layout.px(8.0F) + i * panel[4];
         boolean hot = mouseX >= panel[0] && mouseX <= panel[0] + panel[2] && mouseY >= y && mouseY < y + panel[4];
         if (hot) {
            SkijaRenderer.rect(panel[0] + layout.px(6.0F), y, panel[2] - layout.px(12.0F), panel[4], -400152275, 8.0F * unit);
         }

         String row = i < PRESETS.length ? PRESETS[i] + " (preset)" : (String)this.saved.get(i - PRESETS.length);
         SkijaRenderer.textFace(
            MenuText.fit(row, panel[2] - layout.px(32.0F), text),
            panel[0] + layout.px(16.0F),
            MenuText.centredY(y, panel[4], text),
            text,
            -1184277,
            MenuText.face()
         );
      }
   }

   @Override
   protected boolean overlayHasInput() {
      return this.loadOpen || this.helpOpen || this.drag != null || super.overlayHasInput();
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (!this.loadOpen) {
         Board board = this.board();
         this.placeName(board);
         if (this.helpOpen) {
            this.helpOpen = false;
            return true;
         } else if (this.drag != null) {
            return true;
         } else if (super.overlayHasInput()) {
            return super.mouseClicked(event, doubleClick);
         } else if (event.button() == 0 && this.helpButton.contains(event.x(), event.y())) {
            this.helpOpen = true;
            return true;
         } else if (this.name.mouseClicked(event.x(), event.y())) {
            this.focusSearch(false);
            return true;
         } else {
            this.name.setFocused(false);
            int[] cell = board.cellAt(event.x(), event.y());
            if (cell != null) {
               if (event.button() == 1) {
                  this.remove(cell[0], cell[1]);
                  return true;
               }

               if (event.button() == 0) {
                  int[] slot = this.slotAt(board, event.x(), event.y());
                  if (slot != null) {
                     this.cycleDoor(slot[0], slot[1], slot[2] == 1);
                  } else {
                     this.pickUp(cell[0], cell[1]);
                  }

                  return true;
               }
            }

            return super.mouseClicked(event, doubleClick);
         }
      } else {
         float[] panel = this.loadPanel(this.layout());
         if (event.x() >= panel[0] && event.x() <= panel[0] + panel[2] && event.y() >= panel[1] && event.y() <= panel[1] + panel[3]) {
            int index = (int)((event.y() - panel[1] - this.layout().px(8.0F)) / panel[4]);
            if (index >= 0 && index < PRESETS.length) {
               this.loadOpen = false;
               this.everyRoom();
            } else if (index >= PRESETS.length && index < this.loadRows()) {
               this.load((String)this.saved.get(index - PRESETS.length));
            }
         } else {
            this.loadOpen = false;
         }

         return true;
      }
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
      if (this.drag != null) {
         return true;
      } else {
         if (this.listPress && Math.hypot(event.x() - this.pressX, event.y() - this.pressY) > 5.0) {
            this.listPress = false;
            DungeonRoomFile$Entry entry = this.selectedEntry();
            if (entry != null && this.placed(entry.name())) {
               this.note = entry.name() + " is already in the dungeon. A floor has each room once.";
               return true;
            }

            if (entry != null) {
               this.drag = new Drag(entry.name(), RoomRotation.SOUTH, null, List.of(), 0, 0);
               return true;
            }
         }

         return super.mouseDragged(event, dragX, dragY);
      }
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
      this.listPress = false;
      if (this.drag != null) {
         this.drop(event.x(), event.y());
         return true;
      } else {
         return super.mouseReleased(event);
      }
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
      if (this.drag != null) {
         this.drag = this.drag.turned(turn(this.drag.room(), this.drag.rotation()));
         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
      }
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 90 && event.hasControlDownWithQuirk() && this.drag == null) {
         this.undo();
         return true;
      } else if ((this.loadOpen || this.helpOpen) && event.key() == 256) {
         this.loadOpen = false;
         this.helpOpen = false;
         return true;
      } else if (this.drag != null && event.key() == 256) {
         Drag dragged = this.drag;
         this.drag = null;
         if (dragged.origin() != null) {
            this.rooms.add(dragged.origin());
            this.doors.addAll(dragged.originDoors());
            this.changed();
         }

         return true;
      } else {
         if (this.name.focused()) {
            if (event.key() == 256 || event.key() == 257) {
               this.name.setFocused(false);
               return true;
            }

            if (this.name.keyPressed(event)) {
               return true;
            }
         }

         return super.keyPressed(event);
      }
   }

   @Override
   public boolean charTyped(CharacterEvent event) {
      if (this.name.focused()) {
         this.name.charTyped((char)event.codepoint());
         return true;
      } else {
         boolean r = event.codepoint() == 114 || event.codepoint() == 82;
         if (r && this.drag != null) {
            this.drag = this.drag.turned(turn(this.drag.room(), this.drag.rotation()));
            return true;
         } else {
            int[] cell = this.board().cellAt(this.pointerX, this.pointerY);
            if (r && cell != null) {
               this.turnPlaced(cell[0], cell[1]);
               return true;
            } else {
               return super.charTyped(event);
            }
         }
      }
   }

   public float[] cellCentre(int x, int z) {
      Board board = this.board();
      return new float[]{board.cellX(x) + board.cellSize() * 0.5F, board.cellY(z) + board.cellSize() * 0.5F};
   }

   public float[] doorCentre(int x, int z, boolean east) {
      Board board = this.board();
      float step = board.step();
      return east
         ? new float[]{board.x() + step * (x + 1), board.y() + step * (z + 0.5F)}
         : new float[]{board.x() + step * (x + 0.5F), board.y() + step * (z + 1)};
   }

   public float[] actionCentre(String label) {
      ListLayout layout = this.layout();
      List<ListScreen$Action> list = this.actions();

      for (int i = 0; i < list.size(); i++) {
         if (((ListScreen$Action)list.get(i)).label().equals(label)) {
            return new float[]{layout.actionX(i) + layout.actionWidth(i) * 0.5F, layout.actionY() + layout.actionHeight() * 0.5F};
         }
      }

      return null;
   }

   public float[] rowCentre(int index) {
      float[] box = this.rowBox(this.layout(), index);
      return box == null ? null : new float[]{box[0] + box[2] * 0.5F, box[1] + box[3] * 0.5F};
   }

   public float[] helpButtonCentre() {
      Board board = this.board();
      return new float[]{board.x() + board.side() - board.nameHeight() * 0.5F, board.nameY() + board.nameHeight() * 0.5F};
   }

   public float[] loadRowCentre(int index) {
      return this.loadRowAt(PRESETS.length + index);
   }

   public float[] presetRowCentre(int index) {
      return this.loadRowAt(index);
   }

   private float[] loadRowAt(int row) {
      ListLayout layout = this.layout();
      float[] panel = this.loadPanel(layout);
      float y = panel[1] + layout.px(8.0F) + row * panel[4];
      return new float[]{panel[0] + panel[2] * 0.5F, y + panel[4] * 0.5F};
   }

   public int[] slotAtPoint(double x, double y) {
      return this.slotAt(this.board(), x, y);
   }

   public int ghostSideCount(int x, int z) {
      return this.drag == null ? -1 : this.ghostSides(this.landing(x, z)).size();
   }

   public boolean helpOpen() {
      return this.helpOpen;
   }

   public boolean dragging() {
      return this.drag != null;
   }

   public RoomRotation dragRotation() {
      return this.drag == null ? null : this.drag.rotation();
   }

   public void nameIt(String value) {
      this.name.setValue(value);
   }
}
