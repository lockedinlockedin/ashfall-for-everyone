package com.notmeower.client.render.ui;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.impl.modules.misc.VersionBridgeModule;
import com.notmeower.client.impl.modules.settings.ScreensModule;
import com.notmeower.client.impl.utils.ViaBridge;
import com.notmeower.client.render.bindings.Image;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import com.notmeower.client.render.ui.ServerListScreen.BridgeRow;
import com.notmeower.client.render.ui.ServerListScreen.Chip;
import com.notmeower.client.render.ui.menu.AshField;
import com.notmeower.client.render.ui.menu.ListLayout;
import com.notmeower.client.render.ui.menu.MenuBackdrop;
import com.notmeower.client.render.ui.menu.MenuButton;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
import com.notmeower.client.render.ui.menu.OptionRow;
import com.notmeower.client.render.ui.menu.ServerModal;
import com.notmeower.client.render.ui.menu.ServerRow;
import com.notmeower.client.render.ui.menu.ServerModal.Kind;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;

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
public final class ServerListScreen extends SkijaScreen {
   private static final float[] ACTION_WIDTHS = new float[]{132.0F, 132.0F, 132.0F, 132.0F, 158.0F, 132.0F};
   private static final int TITLE = -1250070;
   private static final int TITLE_SHADOW = 1929379840;
   private static final int EMPTY = -7564906;
   private final Screen parent;
   private final ServerList servers;
   private final ServerStatusPinger pinger = new ServerStatusPinger();
   private final AshField ash = new AshField(20);
   private final ServerModal modal = new ServerModal();
   private final Map<String, Image> icons = new HashMap();
   private final MenuButton back = new MenuButton("Back", this::onClose);
   private final MenuButton vanilla = new MenuButton("Vanilla UI", this::useVanilla);
   private final MenuButton[] actions = new MenuButton[]{
      new MenuButton("Join", this::join),
      new MenuButton("Add server", this::add),
      new MenuButton("Edit", this::edit),
      new MenuButton("Delete", this::delete),
      new MenuButton("Direct connect", this::direct),
      new MenuButton("Refresh", this::refresh)
   };
   private int selected = -1;
   private float scroll;
   private long lastFrameNanos;
   private MenuButton pressedButton;
   private int pressedRow = -1;
   private boolean pressedTwice;
   private boolean refreshing;
   private volatile int refreshGeneration;
   private static final String BRIDGE_LABEL = "Newer servers";
   private static final int BRIDGE_LABEL_COLOUR = -3551792;

   public ServerListScreen(Screen parent) {
      super("Multiplayer");
      this.parent = parent;
      this.servers = new ServerList(Minecraft.getInstance());
      this.servers.load();
      this.refresh();
   }

   public void tick() {
      super.tick();
      this.pinger.tick();
      if (this.refreshing) {
         this.refreshing = this.anyPending();
      }
   }

   private boolean anyPending() {
      for (int i = 0; i < this.servers.size(); i++) {
         ServerData data = this.servers.get(i);
         boolean online = data.ping > 0L || data.players != null;
         boolean failed = data.ping < 0L || data.status != null;
         if (!online && !failed) {
            return true;
         }
      }

      return false;
   }

   public void removed() {
      this.pinger.removeAll();
      this.closeIcons();
      super.removed();
   }

   private void closeIcons() {
      for (Image icon : this.icons.values()) {
         if (icon != null) {
            icon.close();
         }
      }

      this.icons.clear();
   }

   public void onClose() {
      Minecraft.getInstance().setScreen(this.parent);
   }

   private void refresh() {
      Minecraft minecraft = Minecraft.getInstance();
      this.pinger.removeAll();
      this.closeIcons();
      this.refreshing = this.servers.size() > 0;
      if (this.refreshing) {
         List<ServerData> pending = new ArrayList();

         for (int index = 0; index < this.servers.size(); index++) {
            ServerData data = this.servers.get(index);
            data.ping = 0L;
            data.players = null;
            data.status = null;
            pending.add(data);
         }

         int generation = ++this.refreshGeneration;
         EventLoopGroupHolder group = EventLoopGroupHolder.remote(minecraft.options.useNativeTransport());
         Thread worker = new Thread(() -> {
            for (ServerData data : pending) {
               if (generation != this.refreshGeneration) {
                  return;
               }

               try {
                  this.pinger.pingServer(data, () -> {}, () -> {}, group);
               } catch (Exception var7x) {
                  data.motd = Component.literal("Can't reach that address");
                  data.ping = -1L;
               }
            }
         }, "ashfall-server-ping");
         worker.setDaemon(true);
         worker.start();
      }
   }

   private void join() {
      if (this.hasSelection()) {
         this.join(this.servers.get(this.selected));
      }
   }

   private void join(ServerData data) {
      Minecraft minecraft = Minecraft.getInstance();
      ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(data.ip), data, false, null);
   }

   private void add() {
      ServerData fresh = new ServerData("Minecraft Server", "", Type.OTHER);
      this.modal.open(Kind.ADD, fresh, data -> {
         this.servers.add(data, false);
         this.servers.save();
         this.refresh();
      }, () -> {});
   }

   private void edit() {
      if (this.hasSelection()) {
         ServerData data = this.servers.get(this.selected);
         this.modal.open(Kind.EDIT, data, edited -> {
            this.servers.save();
            this.refresh();
         }, () -> {});
      }
   }

   private void delete() {
      if (this.hasSelection()) {
         Minecraft minecraft = Minecraft.getInstance();
         ServerData data = this.servers.get(this.selected);
         minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
               this.servers.remove(data);
               this.servers.save();
               this.selected = -1;
            }

            minecraft.setScreen(this);
         }, Component.literal("Remove \"" + data.name + "\"?"), Component.literal(data.ip), Component.literal("Remove"), Component.literal("Cancel")));
      }
   }

   private void direct() {
      Minecraft minecraft = Minecraft.getInstance();
      ServerData target = new ServerData("Direct connect", "", Type.OTHER);
      target.ip = minecraft.options.lastMpIp == null ? "" : minecraft.options.lastMpIp;
      this.modal.open(Kind.DIRECT, target, data -> {
         minecraft.options.lastMpIp = data.ip;
         minecraft.options.save();
         this.join(data);
      }, () -> {});
   }

   private void useVanilla() {
      if (ScreensModule.I != null) {
         ScreensModule.I.multiplayer.setValue(false);
         AshFallClient.config.save();
      }

      Minecraft.getInstance().setScreen(new JoinMultiplayerScreen(this.parent));
   }

   private boolean hasSelection() {
      return this.selected >= 0 && this.selected < this.servers.size();
   }

   private Image icon(ServerData data) {
      String key = data.ip == null ? data.name : data.ip;
      if (this.icons.containsKey(key)) {
         return (Image)this.icons.get(key);
      } else {
         byte[] bytes = data.getIconBytes();
         if (bytes != null && bytes.length != 0) {
            Image decoded = SkijaRenderer.decode(bytes);
            this.icons.put(key, decoded);
            return decoded;
         } else {
            return null;
         }
      }
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float deltaTicks) {
      ListLayout layout = ListLayout.of(this.width, this.height, ACTION_WIDTHS);
      float delta = this.frameDelta();
      MenuLayout shared = MenuLayout.of(this.width, this.height);
      MenuBackdrop.ground(shared);
      this.ash.render(shared, delta);
      MenuBackdrop.veil(shared);
      this.renderTitle(layout);
      this.renderBridge(layout, mouseX, mouseY);
      this.renderList(layout, mouseX, mouseY);
      this.renderButtons(layout, mouseX, mouseY, delta);
      this.modal.render(layout, mouseX, mouseY, delta);
   }

   private void renderTitle(ListLayout layout) {
      String text = "Multiplayer";
      float size = layout.titleSize();
      float tracking = layout.titleTracking();
      float x = (layout.width() - MenuText.trackedWidth(text, size, tracking)) * 0.5F;
      MenuText.drawTracked(text, x, layout.titleY() + layout.px(2.0F), size, 1929379840, tracking);
      MenuText.drawTracked(text, x, layout.titleY(), size, -1250070, tracking);
   }

   private BridgeRow bridgeRow(ListLayout layout) {
      float unit = layout.unit();
      float size = MenuLayout.textStep(12.0F * unit);
      float gap = 12.0F * unit;
      float switchWidth = 40.0F * unit;
      float total = MenuText.width("Newer servers", size) + gap + switchWidth;
      boolean on = VersionBridgeModule.on();
      List<Float> widths = new ArrayList();
      if (on) {
         total += gap * 1.5F;

         for (String version : ViaBridge.VERSIONS) {
            float w = OptionRow.chipWidth(layout, version);
            widths.add(w);
            total += w + gap * 0.5F;
         }

         total -= gap * 0.5F;
      }

      float x = (layout.width() - total) * 0.5F;
      float centreY = (layout.titleY() + layout.titleSize() * 1.15F + layout.listY()) * 0.5F;
      float switchX = x + MenuText.width("Newer servers", size) + gap;
      List<Chip> chips = new ArrayList();
      if (on) {
         float chipX = switchX + switchWidth + gap * 1.5F;

         for (int i = 0; i < ViaBridge.VERSIONS.size(); i++) {
            String version = (String)ViaBridge.VERSIONS.get(i);
            chips.add(new Chip(version, chipX, (Float)widths.get(i), ViaBridge.live(version), version.equals(VersionBridgeModule.version())));
            chipX += widths.get(i) + gap * 0.5F;
         }
      }

      return new BridgeRow(centreY, x, switchX, switchWidth, chips);
   }

   private void renderBridge(ListLayout layout, double mouseX, double mouseY) {
      BridgeRow row = this.bridgeRow(layout);
      float unit = layout.unit();
      float size = MenuLayout.textStep(12.0F * unit);
      SkijaRenderer.textFace(
         "Newer servers", row.labelX(), MenuText.centredY(row.centreY() - 10.0F * unit, 20.0F * unit, size), size, -3551792, MenuText.face()
      );
      OptionRow.drawSwitch(layout, row.switchX(), row.centreY(), VersionBridgeModule.on());

      for (Chip chip : row.chips()) {
         OptionRow.drawChip(layout, chip.x(), row.centreY(), chip.version(), chip.picked());
         if (!chip.live()) {
            float h = 28.0F * unit;
            SkijaRenderer.rect(chip.x(), row.centreY() - h * 0.5F, chip.width(), h, -1727000043, 8.0F * unit);
         }
      }
   }

   private boolean clickBridge(ListLayout layout, double mouseX, double mouseY) {
      BridgeRow row = this.bridgeRow(layout);
      float halfHeight = 14.0F * layout.unit();
      if (!(mouseY < row.centreY() - halfHeight) && !(mouseY > row.centreY() + halfHeight)) {
         if (mouseX >= row.labelX() && mouseX <= row.switchX() + row.switchWidth()) {
            if (VersionBridgeModule.I != null) {
               VersionBridgeModule.I.setEnabled(!VersionBridgeModule.on());
            }

            return true;
         } else {
            for (Chip chip : row.chips()) {
               if (mouseX >= chip.x() && mouseX <= chip.x() + chip.width()) {
                  if (chip.live() && VersionBridgeModule.I != null) {
                     VersionBridgeModule.I.version.setValue(chip.version());
                  }

                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   private void renderList(ListLayout layout, double mouseX, double mouseY) {
      int count = this.servers.size();
      if (count == 0) {
         String line = "No servers yet, add one to get started.";
         float size = MenuLayout.textStep(13.0F * layout.unit());
         SkijaRenderer.textFace(
            line, (layout.width() - MenuText.width(line, size)) * 0.5F, layout.listY() + layout.listHeight() * 0.5F, size, -7564906, MenuText.face()
         );
      } else {
         float content = count * layout.rowStride() - layout.rowGap();
         float maxScroll = Math.max(0.0F, content - layout.listHeight());
         this.scroll = Math.max(0.0F, Math.min(this.scroll, maxScroll));
         boolean scrollable = maxScroll > 0.0F;
         float track = scrollable ? layout.px(10.0F) : 0.0F;
         float rowWidth = layout.listWidth() - track;
         boolean pointerInList = !this.modal.isOpen() && this.inList(layout, mouseX, mouseY);
         SkijaRenderer.pushScissor(layout.listX(), layout.listY(), layout.listWidth(), layout.listHeight());
         int first = Math.max(0, (int)(this.scroll / layout.rowStride()));
         int last = Math.min(count - 1, (int)((this.scroll + layout.listHeight()) / layout.rowStride()));

         for (int index = first; index <= last; index++) {
            float y = layout.listY() + index * layout.rowStride() - this.scroll;
            boolean hovered = pointerInList
               && mouseY >= y
               && mouseY <= y + layout.rowHeight()
               && mouseX >= layout.listX()
               && mouseX <= layout.listX() + rowWidth;
            ServerData data = this.servers.get(index);
            ServerRow.draw(layout, data, this.icon(data), layout.listX(), y, rowWidth, layout.rowHeight(), hovered, index == this.selected);
         }

         SkijaRenderer.popScissor();
         if (scrollable) {
            this.renderScrollbar(layout, maxScroll);
         }
      }
   }

   private void renderScrollbar(ListLayout layout, float maxScroll) {
      float width = layout.px(4.0F);
      float x = layout.listX() + layout.listWidth() - width;
      float visible = layout.listHeight();
      float thumb = Math.max(layout.px(28.0F), visible * (visible / (visible + maxScroll)));
      float travel = visible - thumb;
      float y = layout.listY() + travel * (this.scroll / maxScroll);
      SkijaRenderer.rect(x, layout.listY(), width, visible, 234881023, width * 0.5F);
      SkijaRenderer.rect(x, y, width, thumb, 872415231, width * 0.5F);
   }

   private void renderButtons(ListLayout layout, double mouseX, double mouseY, float delta) {
      this.placeButtons(layout);
      boolean live = !this.modal.isOpen();
      this.actions[5].setLabel(this.refreshing ? "Refreshing…" : "Refresh");

      for (MenuButton button : new MenuButton[]{this.back, this.vanilla}) {
         button.animate(live && button.contains(mouseX, mouseY), delta);
         button.render(layout.px(10.0F), MenuLayout.textStep(10.5F * layout.unit()), layout.unit());
      }

      for (int i = 0; i < this.actions.length; i++) {
         boolean enabled = this.enabled(i);
         this.actions[i].animate(live && enabled && this.actions[i].contains(mouseX, mouseY), delta);
         this.actions[i].render(layout.actionRadius(), layout.actionLabelSize(), layout.unit());
         if (!enabled) {
            SkijaRenderer.rect(layout.actionX(i), layout.actionY(), layout.actionWidth(i), layout.actionHeight(), -1206906347, layout.actionRadius());
         }
      }
   }

   private boolean enabled(int index) {
      return switch (index) {
         case 0, 2, 3 -> this.hasSelection();
         default -> true;
      };
   }

   private void placeButtons(ListLayout layout) {
      this.back.bounds(layout.backX(), layout.cornerY(), layout.backWidth(), layout.cornerHeight());
      this.vanilla.bounds(layout.vanillaX(), layout.cornerY(), layout.vanillaWidth(), layout.cornerHeight());

      for (int i = 0; i < this.actions.length; i++) {
         this.actions[i].bounds(layout.actionX(i), layout.actionY(), layout.actionWidth(i), layout.actionHeight());
      }
   }

   private float frameDelta() {
      long now = System.nanoTime();
      if (this.lastFrameNanos == 0L) {
         this.lastFrameNanos = now;
      }

      float delta = Math.min((float)(now - this.lastFrameNanos) / 1.0E9F, 0.05F);
      this.lastFrameNanos = now;
      return delta;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      ListLayout layout = ListLayout.of(this.width, this.height, ACTION_WIDTHS);
      if (this.modal.isOpen()) {
         return this.modal.mouseClicked(layout, event.x(), event.y());
      } else if (event.button() != 0) {
         return super.mouseClicked(event, doubleClick);
      } else {
         this.placeButtons(layout);
         if (this.clickBridge(layout, event.x(), event.y())) {
            return true;
         } else if (!this.back.contains(event.x(), event.y()) && !this.vanilla.contains(event.x(), event.y())) {
            for (int i = 0; i < this.actions.length; i++) {
               if (this.enabled(i) && this.actions[i].contains(event.x(), event.y())) {
                  this.pressedButton = this.actions[i];
                  this.pressedButton.setHeld(true);
                  this.pressedRow = -1;
                  return true;
               }
            }

            if (this.inList(layout, event.x(), event.y())) {
               this.pressedRow = this.rowAt(layout, event.x(), event.y());
               this.pressedTwice = doubleClick;
               return true;
            } else {
               return super.mouseClicked(event, doubleClick);
            }
         } else {
            this.pressedButton = this.back.contains(event.x(), event.y()) ? this.back : this.vanilla;
            this.pressedButton.setHeld(true);
            this.pressedRow = -1;
            return true;
         }
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
      if (this.modal.isOpen()) {
         this.modal.mouseDragged(event.x());
         return true;
      } else {
         return super.mouseDragged(event, dragX, dragY);
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.modal.isOpen()) {
         return true;
      } else if (event.button() != 0) {
         return super.mouseReleased(event);
      } else if (this.pressedButton != null) {
         MenuButton button = this.pressedButton;
         this.pressedButton = null;
         button.setHeld(false);
         if (button.contains(event.x(), event.y())) {
            button.activate();
         }

         return true;
      } else if (this.pressedRow >= 0) {
         ListLayout layout = ListLayout.of(this.width, this.height, ACTION_WIDTHS);
         int row = this.pressedRow;
         boolean twice = this.pressedTwice;
         this.pressedRow = -1;
         this.pressedTwice = false;
         if (row < this.servers.size() && row == this.rowAt(layout, event.x(), event.y())) {
            this.selected = row;
            if (twice) {
               this.join();
            }
         }

         return true;
      } else {
         return super.mouseReleased(event);
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
      if (this.modal.isOpen()) {
         return true;
      } else {
         ListLayout layout = ListLayout.of(this.width, this.height, ACTION_WIDTHS);
         if (!this.inList(layout, mouseX, mouseY)) {
            return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
         } else {
            this.scroll = this.scroll - (float)deltaY * layout.rowStride() * 0.6F;
            return true;
         }
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (this.modal.isOpen()) {
         return this.modal.keyPressed(event);
      } else {
         switch (event.key()) {
            case 257:
            case 335:
               this.join();
               return true;
            case 264:
            case 265:
               if (this.servers.size() == 0) {
                  return true;
               }

               int step = event.key() == 265 ? -1 : 1;
               this.selected = Math.max(0, Math.min(this.servers.size() - 1, this.selected < 0 ? 0 : this.selected + step));
               this.scrollIntoView(ListLayout.of(this.width, this.height, ACTION_WIDTHS));
               return true;
            default:
               return super.keyPressed(event);
         }
      }
   }

   public boolean charTyped(CharacterEvent event) {
      return this.modal.isOpen() ? this.modal.charTyped((char)event.codepoint()) : super.charTyped(event);
   }

   private void scrollIntoView(ListLayout layout) {
      if (this.hasSelection()) {
         float top = this.selected * layout.rowStride();
         float bottom = top + layout.rowHeight();
         if (top < this.scroll) {
            this.scroll = top;
         }

         if (bottom > this.scroll + layout.listHeight()) {
            this.scroll = bottom - layout.listHeight();
         }
      }
   }

   private boolean inList(ListLayout layout, double mouseX, double mouseY) {
      return mouseX >= layout.listX()
         && mouseX <= layout.listX() + layout.listWidth()
         && mouseY >= layout.listY()
         && mouseY <= layout.listY() + layout.listHeight();
   }

   private int rowAt(ListLayout layout, double mouseX, double mouseY) {
      if (!this.inList(layout, mouseX, mouseY)) {
         return -1;
      } else {
         float local = (float)mouseY - layout.listY() + this.scroll;
         int index = (int)(local / layout.rowStride());
         if (index >= 0 && index < this.servers.size()) {
            return local - index * layout.rowStride() <= layout.rowHeight() ? index : -1;
         } else {
            return -1;
         }
      }
   }
}
