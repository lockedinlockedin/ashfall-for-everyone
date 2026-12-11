package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Objects;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

public class HotbarModule extends Module {
   public static HotbarModule instance;
   private static boolean hudReplaced;
   private static final int SLOTS = 9;
   private static final int SLOT = 20;
   private static final int WIDTH = 182;
   private static final int HEIGHT = 22;
   private static final int ITEM = 16;
   private static final int OFFHAND_GAP = 4;
   private static final int FONT_HEIGHT = 8;
   private static final int NUMBER_INSET = 2;
   private final NumberSetting size = this.register(
      new NumberSetting("Size", 1.0, 0.5, 3.0, 0.05, "x").describe("How big the hotbar is, without changing your GUI scale.")
   );
   private final RgbSetting background = this.register(new RgbSetting("Background", -1307439082).describe("The bar's colour."));
   private final RgbSetting selection = this.register(
      new RgbSetting("Selection", -1686354218).describe("The colour of the marker around the slot you are holding.")
   );
   private final NumberSetting radius = this.register(new NumberSetting("Radius", 5.0, 0.0, 11.0, 0.5, "px").describe("How rounded the bar's corners are."));
   private final NumberSetting slide = this.register(
      new NumberSetting("Slide Speed", 16.0, 3.0, 40.0, 0.5).describe("How fast the marker slides to a new slot.")
   );
   private final BooleanSetting itemName = this.register(new BooleanSetting("Item Name", true).describe("Shows the held item's name above the hotbar."));
   private final BooleanSetting absorptionHearts = this.register(
      new BooleanSetting("Absorption Hearts", true).describe("Shows absorption as extra gold hearts.")
   );
   private final NumberSetting nameHold = this.register(
      new NumberSetting("Name Hold", 1.6, 0.2, 6.0, 0.2, "s").describe("How long the item name stays before it fades.")
   );
   private final BooleanSetting numbers = this.register(new BooleanSetting("Slot Numbers", true).describe("Shows the key number on each slot."));
   private final RgbSetting numberColour = this.register(new RgbSetting("Number Colour", -1929379841).describe("The colour of those numbers."));
   private final NumberSetting numberSize = this.register(new NumberSetting("Number Size", 1.0, 0.5, 3.0, 0.05, "x").describe("How large they are."));
   private final ModeSetting numberPlace = this.register(
      new ModeSetting("Number Position", "Above", "Above", "Corner")
         .describe("Above puts the number over the slot. Corner puts it inside, where items can cover it.")
   );
   private final BooleanSetting numbersOnly = this.register(
      new BooleanSetting("Numbers Only", false).describe("Stops the scroll wheel from changing hotbar slots. Number keys still work.")
   );
   private static final float NAME_GAP = 37.0F;
   private static final float NAME_SIZE = 8.0F;
   private static final float NAME_RISE = 3.0F;
   private static final float NAME_FADE_IN = 0.1F;
   private static final float NAME_FADE_OUT = 0.45F;
   private static final float NAME_SHADOW_OFFSET = 1.0F;
   private static final int NAME_SHADOW = 0;
   private static final int NAME_PLAIN = 16777215;
   private static final Pattern LEGACY_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
   private float shown = -1.0F;
   private long lastFrameNanos;
   private String heldName;
   private int heldColour = 16777215;
   private long heldSince;
   private int heldSlot = -1;
   private String heldSource;
   private boolean drawn;
   private float barX;
   private float barY;
   private float barScale = 1.0F;
   private static final Identifier[] SCALED = new Identifier[]{
      VanillaHudElements.ARMOR_BAR,
      VanillaHudElements.HEALTH_BAR,
      VanillaHudElements.FOOD_BAR,
      VanillaHudElements.AIR_BAR,
      VanillaHudElements.MOUNT_HEALTH,
      VanillaHudElements.INFO_BAR,
      VanillaHudElements.EXPERIENCE_LEVEL,
      VanillaHudElements.HELD_ITEM_TOOLTIP,
      VanillaHudElements.OVERLAY_MESSAGE
   };

   public HotbarModule() {
      super("Hotbar", "Custom hotbar with nice rounded edges and item switch animation", Category.RENDER, -1, false, true);
      instance = this;
      this.numberColour.visibleWhen(this.numbers::get).revealedBy(this.numbers);
      this.numberPlace.visibleWhen(this.numbers::get).revealedBy(this.numbers);
      this.numberSize.visibleWhen(this.numbers::get).revealedBy(this.numbers);
      this.nameHold.visibleWhen(this.itemName::get).revealedBy(this.itemName);
      if (!hudReplaced) {
         hudReplaced = true;
         HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, deltaTracker) -> {
            long started = FrameProfiler.cpuBegin();
            if (instance == null || !instance.isEnabled() || !instance.draw(graphics)) {
               original.extractRenderState(graphics, deltaTracker);
            }

            if (started != 0L) {
               FrameProfiler.cpuEnd("element/Hotbar", started);
            }
         });

         for (Identifier id : SCALED) {
            boolean vanillaName = id.equals(VanillaHudElements.HELD_ITEM_TOOLTIP);
            HudElementRegistry.replaceElement(id, original -> (graphics, deltaTracker) -> {
               if (!vanillaName || !namingItems()) {
                  float factor = factor();
                  if (factor == 1.0F) {
                     original.extractRenderState(graphics, deltaTracker);
                  } else {
                     float anchorX = graphics.guiWidth() / 2.0F;
                     float anchorY = graphics.guiHeight();
                     Matrix3x2fStack pose = graphics.pose();
                     pose.pushMatrix();
                     pose.translate(anchorX, anchorY);
                     pose.scale(factor, factor);
                     pose.translate(-anchorX, -anchorY);
                     original.extractRenderState(graphics, deltaTracker);
                     pose.popMatrix();
                  }
               }
            });
         }
      }
   }

   public static float[] barLayout(int screenW, int screenH) {
      if (instance != null && instance.isEnabled()) {
         float factor = (float)instance.size.get();
         return new float[]{Math.round((screenW - 182.0F * factor) / 2.0F), screenH - 22.0F * factor, factor};
      } else {
         return new float[]{screenW / 2 - 91, screenH - 22, 1.0F};
      }
   }

   private static float factor() {
      return instance != null && instance.isEnabled() ? (float)instance.size.get() : 1.0F;
   }

   public static float itemScale() {
      return instance != null && instance.isEnabled() ? Math.max(1.0F, (float)instance.size.get()) : 1.0F;
   }

   public static boolean hidingAbsorption() {
      return instance != null && instance.isEnabled() && !instance.absorptionHearts.get();
   }

   private static boolean namingItems() {
      return instance != null && instance.isEnabled() && instance.itemName.get() && LocationUtils.inSkyblock();
   }

   public static boolean blockingScroll() {
      return instance != null && instance.isEnabled() && instance.numbersOnly.get();
   }

   @Override
   protected void onDisable() {
      this.shown = -1.0F;
      this.lastFrameNanos = 0L;
      this.drawn = false;
      this.heldName = null;
      this.heldSource = null;
      this.heldSlot = -1;
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(
      types = {
            ObfuscationTypes.DEBUG_STRIPPING,
            ObfuscationTypes.METHOD_INLINER,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING
      }
   )
   private boolean draw(GuiGraphicsExtractor graphics) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && !player.isSpectator()) {
         int selected = player.getInventory().getSelectedSlot();
         this.advance(selected);
         float factor = (float)this.size.get();
         int screenW = graphics.guiWidth();
         int screenH = graphics.guiHeight();
         this.barX = Math.round((screenW - 182.0F * factor) / 2.0F);
         this.barY = screenH - 22.0F * factor;
         this.barScale = factor;
         this.drawn = true;
         float device = minecraft.getWindow().getGuiScale() * factor;
         Matrix3x2fStack pose = graphics.pose();
         pose.pushMatrix();
         pose.translate(this.barX, this.barY);
         pose.scale(factor, factor);
         float corner = (float)this.radius.get();
         roundedRect(graphics, device, 0.0F, 0.0F, 182.0F, 22.0F, corner, this.background.argb());
         roundedRect(graphics, device, 1.0F + this.shown * 20.0F, 1.0F, 20.0F, 20.0F, Math.max(0.0F, corner - 1.0F), this.selection.argb());
         ItemStack offhand = player.getItemBySlot(EquipmentSlot.OFFHAND);
         if (!offhand.isEmpty()) {
            float offX = -24.0F;
            roundedRect(graphics, device, offX, 0.0F, 22.0F, 22.0F, corner, this.background.argb());
            graphics.item(player, offhand, Math.round(offX + 3.0F), 3, 0);
            graphics.itemDecorations(minecraft.font, offhand, Math.round(offX + 3.0F), 3);
         }

         for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty()) {
               int itemX = Math.round(1.0F + slot * 20 + 2.0F);
               int itemY = Math.round(3.0F);
               graphics.item(player, stack, itemX, itemY, slot);
               graphics.itemDecorations(minecraft.font, stack, itemX, itemY);
            }
         }

         if (this.numbers.get()) {
            boolean above = this.numberPlace.is("Above");
            int y = above ? -9 : 3;
            int colour = this.numberColour.argb();

            for (int slotx = 0; slotx < 9; slotx++) {
               this.slotDigit(graphics, minecraft.font, String.valueOf(slotx + 1), 1 + slotx * 20 + 2, y, colour, above);
            }
         }

         pose.popMatrix();
         return true;
      } else {
         return false;
      }
   }

   private void advance(int selected) {
      long now = System.nanoTime();
      float delta = this.lastFrameNanos == 0L ? 0.0F : (float)(now - this.lastFrameNanos) / 1.0E9F;
      this.lastFrameNanos = now;
      delta = Math.max(0.0F, Math.min(0.1F, delta));
      if (this.shown < 0.0F) {
         this.shown = selected;
      } else {
         this.shown = this.shown + (selected - this.shown) * (1.0F - (float)Math.exp(-this.slide.get() * delta));
         if (Math.abs(selected - this.shown) < 0.001F) {
            this.shown = selected;
         }
      }
   }

   @EventHandler
   public void onRender2D(Render2DEvent event) {
      boolean bar = this.drawn;
      this.drawn = false;
      Minecraft minecraft = Minecraft.getInstance();
      this.track(minecraft);
      if (!minecraft.options.hideGui) {
         if (bar) {
            this.drawItemName(minecraft);
         }
      }
   }

   private void track(Minecraft minecraft) {
      LocalPlayer player = minecraft.player;
      if (player == null) {
         this.heldName = null;
         this.heldSource = null;
         this.heldSlot = -1;
      } else {
         int slot = player.getInventory().getSelectedSlot();
         ItemStack stack = player.getInventory().getItem(slot);
         String name = stack.isEmpty() ? null : LEGACY_CODE.matcher(stack.getHoverName().getString()).replaceAll("");
         if (slot != this.heldSlot || !Objects.equals(name, this.heldSource)) {
            this.heldSlot = slot;
            this.heldSource = name;
            if (name != null) {
               this.heldName = name;
               this.heldSince = System.nanoTime();
               Integer rarity = ItemRarityModule.nameColourOf(stack);
               this.heldColour = rarity != null ? rarity : 16777215;
            }
         }
      }
   }

   @Exclude(
      types = {
            ObfuscationTypes.ACCESS_OBFUSCATION,
            ObfuscationTypes.ARITHMETIC_OBFUSCATION,
            ObfuscationTypes.NUMBER_POOLER,
            ObfuscationTypes.REFERENCE_OBFUSCATION,
            ObfuscationTypes.PARAMETER_OBFUSCATION,
            ObfuscationTypes.RETURN_OBFUSCATION,
            ObfuscationTypes.VIRTUALIZER
      }
   )
   @Include(
      types = {
            ObfuscationTypes.DEBUG_STRIPPING,
            ObfuscationTypes.METHOD_INLINER,
            ObfuscationTypes.FLOW_OBFUSCATION,
            ObfuscationTypes.NUMBER_OBFUSCATION,
            ObfuscationTypes.CALL_GRAPH_FLATTENING,
            ObfuscationTypes.METHOD_SALTING
      }
   )
   private void drawItemName(Minecraft minecraft) {
      if (namingItems() && this.heldName != null && Screens.worldOverlaysVisible()) {
         float elapsed = (float)(System.nanoTime() - this.heldSince) / 1.0E9F;
         float hold = (float)this.nameHold.get();
         if (elapsed < 0.1F) {
            SkijaRenderer.keepLive("hotbar");
         } else if (elapsed > 0.1F + hold) {
            elapsed = 0.1F + hold + (float)Math.floor((elapsed - 0.1F - hold) * 20.0F) / 20.0F;
         }

         float alpha;
         float rise;
         if (elapsed < 0.1F) {
            float progress = elapsed / 0.1F;
            alpha = progress;
            rise = (1.0F - progress) * 3.0F;
         } else if (elapsed < 0.1F + hold) {
            alpha = 1.0F;
            rise = 0.0F;
         } else {
            float progress = (elapsed - 0.1F - hold) / 0.45F;
            if (progress >= 1.0F) {
               this.heldName = null;
               return;
            }

            alpha = 1.0F - progress;
            rise = 0.0F;
         }

         float size = 8.0F * this.barScale;
         float width = SkijaRenderer.textWidth(this.heldName, size);
         float x = this.barX + 182.0F * this.barScale / 2.0F - width / 2.0F;
         float y = this.barY - 37.0F * this.barScale + rise * this.barScale;
         int shade = (int)(alpha * 255.0F) << 24;
         SkijaRenderer.text(this.heldName, x + 1.0F * this.barScale, y + 1.0F * this.barScale, size, shade | 0);
         SkijaRenderer.text(this.heldName, x, y, size, shade | this.heldColour);
      }
   }

   public void paintSlotNumbers(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> container) {
      if (this.isEnabled() && this.numbers.get()) {
         int colour = this.numberColour.argb();
         Font font = Minecraft.getInstance().font;

         for (Slot slot : container.getMenu().slots) {
            if (slot.container instanceof Inventory) {
               int index = slot.getContainerSlot();
               if (index >= 0 && index < 9) {
                  this.slotDigit(graphics, font, String.valueOf(index + 1), slot.x + 1, slot.y + 1, colour, false);
               }
            }
         }
      }
   }

   private void slotDigit(GuiGraphicsExtractor graphics, Font font, String digit, int x, int y, int colour, boolean growUpward) {
      float scale = (float)this.numberSize.get();
      if (scale == 1.0F) {
         graphics.text(font, digit, x, y, colour, true);
      } else {
         float anchorY = growUpward ? y + 8 : y;
         Matrix3x2fStack pose = graphics.pose();
         pose.pushMatrix();
         pose.translate(x, anchorY);
         pose.scale(scale, scale);
         pose.translate(-x, -anchorY);
         graphics.text(font, digit, x, y, colour, true);
         pose.popMatrix();
      }
   }

   private static void roundedRect(GuiGraphicsExtractor graphics, float scale, float x, float y, float width, float height, float radius, int colour) {
      if (colour >>> 24 != 0 && !(width <= 0.0F) && !(height <= 0.0F)) {
         Matrix3x2fStack pose = graphics.pose();
         pose.pushMatrix();
         pose.scale(1.0F / scale, 1.0F / scale);
         int left = Math.round(x * scale);
         int top = Math.round(y * scale);
         int right = Math.round((x + width) * scale);
         int bottom = Math.round((y + height) * scale);
         int r = Math.min(Math.round(radius * scale), Math.min(right - left, bottom - top) / 2);

         for (int row = 0; row < r; row++) {
            int inset = inset(r, row);
            graphics.fill(left + inset, top + row, right - inset, top + row + 1, colour);
            graphics.fill(left + inset, bottom - row - 1, right - inset, bottom - row, colour);
         }

         graphics.fill(left, top + r, right, bottom - r, colour);
         pose.popMatrix();
      }
   }

   private static int inset(int radius, int row) {
      if (row >= radius) {
         return 0;
      } else {
         double dy = radius - row - 0.5;
         return radius - (int)Math.round(Math.sqrt(Math.max(0.0, (double)radius * radius - dy * dy)));
      }
   }
}
