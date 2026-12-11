package com.notmeower.client.render.ui;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.settings.ScreensModule;
import com.notmeower.client.render.bindings.Image;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import com.notmeower.client.render.ui.menu.AshField;
import com.notmeower.client.render.ui.menu.ListLayout;
import com.notmeower.client.render.ui.menu.MenuBackdrop;
import com.notmeower.client.render.ui.menu.MenuButton;
import com.notmeower.client.render.ui.menu.MenuLayout;
import com.notmeower.client.render.ui.menu.MenuText;
import com.notmeower.client.render.ui.menu.WorldRow;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;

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
public final class WorldSelectScreen extends SkijaScreen {
   private static final float[] ACTION_WIDTHS = new float[]{132.0F, 158.0F, 132.0F, 132.0F};
   private static final int TITLE = -1250070;
   private static final int TITLE_SHADOW = 1929379840;
   private static final int EMPTY = -7564906;
   private final Screen parent;
   private final AshField ash = new AshField(20);
   private final Map<String, Image> icons = new HashMap();
   private final Map<String, byte[]> iconBytes = new HashMap();
   private final MenuButton back = new MenuButton("Back", this::onClose);
   private final MenuButton vanilla = new MenuButton("Vanilla UI", this::useVanilla);
   private final MenuButton[] actions = new MenuButton[]{
      new MenuButton("Play", this::play),
      new MenuButton("Create new", this::create),
      new MenuButton("Delete", this::delete),
      new MenuButton("Refresh", this::reload)
   };
   private List<LevelSummary> worlds = List.of();
   private boolean loading = true;
   private int selected = -1;
   private float scroll;
   private long lastFrameNanos;
   private MenuButton pressedButton;
   private int pressedRow = -1;
   private boolean pressedTwice;
   private volatile int reloadGeneration;

   public WorldSelectScreen(Screen parent) {
      super("Singleplayer");
      this.parent = parent;
      this.reload();
   }

   public void onClose() {
      Minecraft.getInstance().setScreen(this.parent);
   }

   public void removed() {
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

   private void reload() {
      this.loading = true;
      this.worlds = List.of();
      this.selected = -1;
      this.scroll = 0.0F;
      this.closeIcons();
      this.iconBytes.clear();
      Minecraft minecraft = Minecraft.getInstance();
      int generation = ++this.reloadGeneration;
      Thread worker = new Thread(() -> {
         List<LevelSummary> found = new ArrayList();
         Map<String, byte[]> loadedIcons = new HashMap();

         try {
            LevelStorageSource source = minecraft.getLevelSource();
            found.addAll((Collection)source.loadLevelSummaries(source.findLevelCandidates()).join());

            for (LevelSummary world : found) {
               Path path = world.getIcon();
               if (path != null && Files.isRegularFile(path, new LinkOption[0])) {
                  try {
                     loadedIcons.put(world.getLevelId(), Files.readAllBytes(path));
                  } catch (Exception var10) {
                  }
               }
            }
         } catch (Exception var11) {
            Logger.error("could not list worlds: " + var11.getMessage());
         }

         minecraft.execute(() -> {
            if (generation == this.reloadGeneration) {
               this.worlds = found;
               this.iconBytes.putAll(loadedIcons);
               this.loading = false;
            }
         });
      }, "ashfall-world-list");
      worker.setDaemon(true);
      worker.start();
   }

   private void play() {
      if (this.hasSelection()) {
         LevelSummary world = (LevelSummary)this.worlds.get(this.selected);
         if (world.primaryActionActive()) {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.createWorldOpenFlows().openWorld(world.getLevelId(), () -> minecraft.setScreen(this));
         }
      }
   }

   private void create() {
      Minecraft minecraft = Minecraft.getInstance();
      CreateWorldScreen.openFresh(minecraft, () -> {
         minecraft.setScreen(this);
         this.reload();
      });
   }

   private void delete() {
      if (this.hasSelection()) {
         LevelSummary world = (LevelSummary)this.worlds.get(this.selected);
         Minecraft minecraft = Minecraft.getInstance();
         minecraft.setScreen(
            new ConfirmScreen(
               confirmed -> {
                  if (confirmed) {
                     try {
                        LevelStorageAccess access = minecraft.getLevelSource().createAccess(world.getLevelId());

                        try {
                           access.deleteLevel();
                        } catch (Throwable var8) {
                           if (access != null) {
                              try {
                                 access.close();
                              } catch (Throwable var7) {
                                 var8.addSuppressed(var7);
                              }
                           }

                           throw var8;
                        }

                        if (access != null) {
                           access.close();
                        }
                     } catch (Exception var9) {
                        Logger.error("could not delete world " + world.getLevelId() + ": " + var9.getMessage());
                     }
                  }

                  minecraft.setScreen(this);
                  this.reload();
               },
               Component.literal("Delete \"" + world.getLevelName() + "\"?"),
               Component.literal("This removes the save from disk. It cannot be undone."),
               Component.literal("Delete"),
               Component.literal("Cancel")
            )
         );
      }
   }

   private void useVanilla() {
      if (ScreensModule.I != null) {
         ScreensModule.I.singleplayer.setValue(false);
         AshFallClient.config.save();
      }

      Minecraft.getInstance().setScreen(new SelectWorldScreen(this.parent));
   }

   private boolean hasSelection() {
      return this.selected >= 0 && this.selected < this.worlds.size();
   }

   private Image icon(LevelSummary world) {
      String id = world.getLevelId();
      if (this.icons.containsKey(id)) {
         return (Image)this.icons.get(id);
      } else {
         byte[] bytes = (byte[])this.iconBytes.get(id);
         Image decoded = bytes == null ? null : SkijaRenderer.decode(bytes);
         this.icons.put(id, decoded);
         return decoded;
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
      this.renderList(layout, mouseX, mouseY);
      this.renderButtons(layout, mouseX, mouseY, delta);
   }

   private void renderTitle(ListLayout layout) {
      String text = "Singleplayer";
      float size = layout.titleSize();
      float tracking = layout.titleTracking();
      float x = (layout.width() - MenuText.trackedWidth(text, size, tracking)) * 0.5F;
      MenuText.drawTracked(text, x, layout.titleY() + layout.px(2.0F), size, 1929379840, tracking);
      MenuText.drawTracked(text, x, layout.titleY(), size, -1250070, tracking);
   }

   private void renderList(ListLayout layout, double mouseX, double mouseY) {
      int count = this.worlds.size();
      if (count == 0) {
         String line = this.loading ? "Reading your saves…" : "No worlds yet, create one to get started.";
         float size = MenuLayout.textStep(13.0F * layout.unit());
         SkijaRenderer.textFace(
            line, (layout.width() - MenuText.width(line, size)) * 0.5F, layout.listY() + layout.listHeight() * 0.5F, size, -7564906, MenuText.face()
         );
      } else {
         float content = count * layout.rowStride() - layout.rowGap();
         float maxScroll = Math.max(0.0F, content - layout.listHeight());
         this.scroll = Math.max(0.0F, Math.min(this.scroll, maxScroll));
         boolean scrollable = maxScroll > 0.0F;
         float rowWidth = layout.listWidth() - (scrollable ? layout.px(10.0F) : 0.0F);
         boolean pointerInList = this.inList(layout, mouseX, mouseY);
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
            LevelSummary world = (LevelSummary)this.worlds.get(index);
            WorldRow.draw(layout, world, this.icon(world), layout.listX(), y, rowWidth, layout.rowHeight(), hovered, index == this.selected);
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
      float y = layout.listY() + (visible - thumb) * (this.scroll / maxScroll);
      SkijaRenderer.rect(x, layout.listY(), width, visible, 234881023, width * 0.5F);
      SkijaRenderer.rect(x, y, width, thumb, 872415231, width * 0.5F);
   }

   private void renderButtons(ListLayout layout, double mouseX, double mouseY, float delta) {
      this.placeButtons(layout);
      this.actions[3].setLabel(this.loading ? "Reading…" : "Refresh");

      for (MenuButton button : new MenuButton[]{this.back, this.vanilla}) {
         button.animate(button.contains(mouseX, mouseY), delta);
         button.render(layout.px(10.0F), MenuLayout.textStep(10.5F * layout.unit()), layout.unit());
      }

      for (int i = 0; i < this.actions.length; i++) {
         boolean enabled = this.enabled(i);
         this.actions[i].animate(enabled && this.actions[i].contains(mouseX, mouseY), delta);
         this.actions[i].render(layout.actionRadius(), layout.actionLabelSize(), layout.unit());
         if (!enabled) {
            SkijaRenderer.rect(layout.actionX(i), layout.actionY(), layout.actionWidth(i), layout.actionHeight(), -1206906347, layout.actionRadius());
         }
      }
   }

   private boolean enabled(int index) {
      return switch (index) {
         case 0 -> this.hasSelection() && ((LevelSummary)this.worlds.get(this.selected)).primaryActionActive();
         case 2 -> this.hasSelection();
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
      if (event.button() != 0) {
         return super.mouseClicked(event, doubleClick);
      } else {
         ListLayout layout = ListLayout.of(this.width, this.height, ACTION_WIDTHS);
         this.placeButtons(layout);
         if (!this.back.contains(event.x(), event.y()) && !this.vanilla.contains(event.x(), event.y())) {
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

   public boolean mouseReleased(MouseButtonEvent event) {
      if (event.button() != 0) {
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
         if (row < this.worlds.size() && row == this.rowAt(layout, event.x(), event.y())) {
            this.selected = row;
            if (twice) {
               this.play();
            }
         }

         return true;
      } else {
         return super.mouseReleased(event);
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
      ListLayout layout = ListLayout.of(this.width, this.height, ACTION_WIDTHS);
      if (!this.inList(layout, mouseX, mouseY)) {
         return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
      } else {
         this.scroll = this.scroll - (float)deltaY * layout.rowStride() * 0.6F;
         return true;
      }
   }

   public boolean keyPressed(KeyEvent event) {
      switch (event.key()) {
         case 257:
         case 335:
            this.play();
            return true;
         case 264:
         case 265:
            if (this.worlds.isEmpty()) {
               return true;
            }

            int step = event.key() == 265 ? -1 : 1;
            this.selected = Math.max(0, Math.min(this.worlds.size() - 1, this.selected < 0 ? 0 : this.selected + step));
            this.scrollIntoView(ListLayout.of(this.width, this.height, ACTION_WIDTHS));
            return true;
         default:
            return super.keyPressed(event);
      }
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
         if (index >= 0 && index < this.worlds.size()) {
            return local - index * layout.rowStride() <= layout.rowHeight() ? index : -1;
         } else {
            return -1;
         }
      }
   }
}
