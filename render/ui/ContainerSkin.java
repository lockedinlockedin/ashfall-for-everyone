package com.notmeower.client.render.ui;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.render.CustomInventoryModule;
import com.notmeower.client.impl.modules.render.CustomInventoryModule$Hue;
import com.notmeower.client.impl.modules.render.CustomInventoryModule$Palette;
import com.notmeower.client.impl.modules.render.CustomInventoryModule.Style;
import com.notmeower.client.impl.utils.ClientIdentity;
import com.notmeower.client.mixin.AccessorAbstractContainerScreen;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.bindings.Image;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.hand.InventoryPass;
import com.notmeower.client.render.hand.InventoryPass.Field;
import com.notmeower.client.render.ui.ContainerSkin.Effect;
import com.notmeower.client.render.ui.ContainerSkin.Frame;
import com.notmeower.client.render.ui.ContainerSkin.Label;
import com.notmeower.client.render.ui.ContainerSkin.Plate;
import com.notmeower.client.render.ui.ContainerSkin.Well;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.inventory.Slot;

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
public final class ContainerSkin {
   private static boolean alreadySplitReported;
   private static boolean pending;
   private static Field pendingField;
   private static final long HOVER_NANOS = 120000000L;
   private static Screen hoverScreen;
   private static Slot hoverSlot;
   private static long hoverSince;
   private static Slot leavingSlot;
   private static long leavingSince;
   private static final Map<Identifier, Image> ICONS = new HashMap();
   private static final float ICON = 18.0F;
   private static final float ICON_INSET = 7.0F;
   private static final float EFFECT_PLATE_HEIGHT = 32.0F;
   private static final float EFFECT_TEXT_X = 32.0F;
   private static final float LIST_ROW = 20.0F;
   private static final float LIST_ICON = 16.0F;
   private static final float LIST_PAD = 4.0F;

   private ContainerSkin() {
   }

   public static boolean skins(Screen screen) {
      CustomInventoryModule module = CustomInventoryModule.I;
      if (module == null || !module.isEnabled()) {
         return false;
      } else if (screen instanceof InventoryScreen) {
         return module.inventory.get();
      } else if (screen instanceof ContainerScreen) {
         return module.chests.get();
      } else {
         return !(screen instanceof ShulkerBoxScreen) && !(screen instanceof HopperScreen) && !(screen instanceof DispenserScreen)
            ? false
            : module.otherContainers.get();
      }
   }

   public static boolean active() {
      return skins(Minecraft.getInstance().screen);
   }

   public static boolean hidesVanillaEffects() {
      return !showsEffects() || active();
   }

   private static boolean showsEffects() {
      return CustomInventoryModule.I == null || CustomInventoryModule.I.potionEffects.get();
   }

   public static void extractInstead(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
      Minecraft minecraft = Minecraft.getInstance();

      try {
         graphics.blurBeforeThisStratum();
      } catch (IllegalStateException var9) {
         if (!alreadySplitReported) {
            alreadySplitReported = true;
            Logger.error("container skin: the frame was already split, reason=" + var9.getMessage());
         }
      }

      if (screen instanceof InventoryScreen inventory && minecraft.player != null) {
         AccessorAbstractContainerScreen access = (AccessorAbstractContainerScreen)inventory;
         int left = access.ashfall$getLeftPos();
         int top = access.ashfall$getTopPos();
         InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, left + 26, top + 8, left + 75, top + 78, 30, 0.0625F, mouseX, mouseY, minecraft.player);
      }

      if (minecraft.gui != null) {
         minecraft.gui.extractDeferredSubtitles();
      }
   }

   public static void armComposite() {
      pending = true;
   }

   public static void compositeIfPending() {
      if (pending) {
         pending = false;
         FrameProfiler.begin("composite");

         try {
            Field field = pendingField;
            pendingField = null;
            if (field != null) {
               InventoryPass.draw(field);
            }

            SkijaRenderer.compositeSkin();
         } finally {
            FrameProfiler.end();
         }
      }
   }

   public static void dropPending() {
      pending = false;
      pendingField = null;
   }

   public static void register() {
      ScreenEvents.AFTER_INIT.register((AfterInit)(client, screen, scaledWidth, scaledHeight) -> {
         if (screen instanceof InventoryScreen && skins(screen) && !CustomInventoryModule.I.recipeBook.get()) {
            for (AbstractWidget widget : Screens.getWidgets(screen)) {
               if (widget instanceof ImageButton) {
                  widget.visible = false;
               }
            }
         }
      });
   }

   public static float padding() {
      return CustomInventoryModule.I == null ? 0.0F : (float)CustomInventoryModule.I.padding.get();
   }

   private static float[] hoverProgress(Screen screen, Slot now, boolean animate) {
      long t = System.nanoTime();
      if (screen != hoverScreen) {
         hoverScreen = screen;
         hoverSlot = null;
         leavingSlot = null;
      }

      if (now != hoverSlot) {
         leavingSlot = hoverSlot;
         leavingSince = t;
         hoverSlot = now;
         hoverSince = t;
      }

      if (!animate) {
         leavingSlot = null;
         return new float[]{1.0F, 0.0F};
      } else {
         float in = Math.min(1.0F, (float)(t - hoverSince) / 1.2E8F);
         float out = leavingSlot == null ? 0.0F : 1.0F - Math.min(1.0F, (float)(t - leavingSince) / 1.2E8F);
         if (out <= 0.0F) {
            leavingSlot = null;
         }

         return new float[]{in, out};
      }
   }

   static Frame capture(AbstractContainerScreen<?> screen, float width, float height, Style style) {
      AccessorAbstractContainerScreen access = (AccessorAbstractContainerScreen)screen;
      int left = access.ashfall$getLeftPos();
      int top = access.ashfall$getTopPos();
      int imageWidth = access.ashfall$getImageWidth();
      int imageHeight = access.ashfall$getImageHeight();
      Slot hovered = access.ashfall$getHoveredSlot();
      float[] progress = hoverProgress(screen, hovered, style.hoverAnimation());
      List<Slot> slots = screen.getMenu().slots;
      List<Well> wells = new ArrayList(slots.size());

      for (Slot slot : slots) {
         if (slot.isActive()) {
            float hover = slot == hovered ? progress[0] : (slot == leavingSlot ? progress[1] : 0.0F);
            wells.add(new Well(left + slot.x, top + slot.y, hover));
         }
      }

      boolean inventory = screen instanceof InventoryScreen;
      List<Label> labels = new ArrayList(2);
      if (style.title()) {
         labels.add(
            new Label(MenuPalette.plain(screen.getTitle().getString()), left + access.ashfall$getTitleLabelX(), top + access.ashfall$getTitleLabelY(), false)
         );
      }

      if (!inventory && style.inventoryLabel()) {
         labels.add(
            new Label(
               MenuPalette.plain(access.ashfall$getPlayerInventoryTitle().getString()),
               left + access.ashfall$getInventoryLabelX(),
               top + access.ashfall$getInventoryLabelY(),
               true
            )
         );
      }

      List<Plate> plates = new ArrayList();

      for (GuiEventListener child : screen.children()) {
         if (child instanceof ContainerSkin.GhostButton ghost && ghost.visible) {
            plates.add(new Plate(ghost.label(), ghost.getX(), ghost.getY(), ghost.getWidth(), ghost.getHeight(), ghost.isHovered(), ghost.lit()));
         }
      }

      float[] model = inventory && style.modelWindow() ? new float[]{left + 26.0F, top + 8.0F, 49.0F, 70.0F} : null;
      float pad = style.padding();
      List<Effect> effects = List.of();
      float anchor;
      float room;
      if (style.effectsLeft()) {
         anchor = left - pad - 2.0F - (plates.isEmpty() ? 0.0F : 76.0F);
         room = anchor;
      } else {
         anchor = left + imageWidth + 2.0F + pad;
         room = width - anchor;
      }

      float effectPitch = 33.0F;
      if (inventory && showsEffects()) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null && room >= 32.0F && !player.getActiveEffects().isEmpty()) {
            effects = effectsOf(player);
            if (effects.size() > 5) {
               effectPitch = 132.0F / (effects.size() - 1);
            }
         }
      }

      return new Frame(
         width,
         height,
         left - pad,
         top - pad,
         imageWidth + pad * 2.0F,
         imageHeight + pad * 2.0F,
         wells,
         labels,
         plates,
         model,
         inventory && style.craftingArrow(),
         effects,
         anchor,
         top,
         effectPitch,
         room
      );
   }

   private static List<Effect> effectsOf(LocalPlayer player) {
      Minecraft minecraft = Minecraft.getInstance();
      float tickrate = minecraft.level == null ? 20.0F : minecraft.level.tickRateManager().tickrate();
      List<MobEffectInstance> sorted = new ArrayList(player.getActiveEffects());
      sorted.sort(null);
      List<Effect> effects = new ArrayList(sorted.size());

      for (MobEffectInstance instance : sorted) {
         String name = ((MobEffect)instance.getEffect().value()).getDisplayName().getString();
         int amplifier = instance.getAmplifier();
         if (amplifier >= 1 && amplifier <= 9) {
            name = name + " " + Component.translatable("enchantment.level." + (amplifier + 1)).getString();
         }

         String duration = MobEffectUtil.formatDuration(instance, 1.0F, tickrate).getString();
         effects.add(new Effect(name, duration, icon(instance.getEffect()), instance.isAmbient()));
      }

      return effects;
   }

   private static Image icon(Holder<MobEffect> effect) {
      Identifier sprite = Gui.getMobEffectSprite(effect);
      if (ICONS.containsKey(sprite)) {
         return (Image)ICONS.get(sprite);
      } else {
         Image image = null;
         Identifier texture = sprite.withPath(path -> "textures/" + path + ".png");

         try {
            Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
            if (resource.isPresent()) {
               InputStream stream = ((Resource)resource.get()).open();

               try {
                  image = SkijaRenderer.decode(stream.readAllBytes());
               } catch (Throwable var9) {
                  if (stream != null) {
                     try {
                        stream.close();
                     } catch (Throwable var8) {
                        var9.addSuppressed(var8);
                     }
                  }

                  throw var9;
               }

               if (stream != null) {
                  stream.close();
               }
            } else {
               Logger.error("effect icon missing, texture=" + texture);
            }
         } catch (IOException var10) {
            Logger.error("effect icon unreadable, texture=" + texture + ", error=" + var10);
         }

         ICONS.put(sprite, image);
         return image;
      }
   }

   private static float width(String text, float size, SkijaFont face) {
      return text != null && !text.isEmpty() ? SkijaRenderer.textWidthFace(text, size, face) : 0.0F;
   }

   private static void text(String text, float x, float y, float size, int colour, SkijaFont face) {
      if (text != null && !text.isEmpty()) {
         SkijaRenderer.textFace(ClientIdentity.scrub(text), x, snap(y), size, colour, face);
      }
   }

   private static float snap(float y) {
      float ratio = SkijaRenderer.overlayPixelRatio();
      return ratio <= 0.0F ? y : Math.round(y * ratio) / ratio;
   }

   private static float centredY(float boxY, float boxHeight, float size, SkijaFont face) {
      float ascent = SkijaRenderer.textAscentFace(size, face);
      float rise = ascent < 0.0F ? -ascent : size * 0.93F;
      return boxY + boxHeight * 0.5F + size * 0.355F - rise;
   }

   private static String fit(String value, float room, float size, SkijaFont face) {
      if (value != null && !value.isEmpty() && !(room <= 0.0F)) {
         if (width(value, size, face) <= room) {
            return value;
         } else {
            int low = 0;
            int high = value.length();

            while (low < high) {
               int mid = low + high + 1 >>> 1;
               if (width(value.substring(0, mid) + "…", size, face) <= room) {
                  low = mid;
               } else {
                  high = mid - 1;
               }
            }

            return low == 0 ? "" : value.substring(0, low) + "…";
         }
      } else {
         return "";
      }
   }

   public static void render(float width, float height) {
      if (Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen) {
         long var11 = FrameProfiler.cpuBegin();
         Style style = CustomInventoryModule.style();
         FrameProfiler.cpuEnd("skin/style", var11);
         long t1 = FrameProfiler.cpuBegin();
         Frame frame = capture(screen, width, height, style);
         FrameProfiler.cpuEnd("skin/capture", t1);
         pendingField = style.style().equals("Procedural") ? fieldUnder(frame, style) : null;
         long t2 = FrameProfiler.cpuBegin();
         paint(frame, style);
         FrameProfiler.cpuEnd("skin/paint", t2);
      }
   }

   static Field fieldUnder(Frame frame, Style style) {
      float radius = Math.min(style.radius(), Math.min(frame.panelWidth(), frame.panelHeight()) * 0.5F);
      return new Field(
         frame.panelX(),
         frame.panelY(),
         frame.panelWidth(),
         frame.panelHeight(),
         radius,
         style.pattern(),
         style.patternScale(),
         style.patternStrength(),
         style.patternSpeed(),
         style.palette().get(CustomInventoryModule$Hue.ACCENT),
         style.palette().get(CustomInventoryModule$Hue.PANEL)
      );
   }

   static void paint(Frame frame, Style style) {
      CustomInventoryModule$Palette palette = style.palette();
      SkijaFont face = style.font();
      boolean procedural = style.style().equals("Procedural");
      boolean frosted = style.style().equals("Blur");
      boolean gradient = style.style().equals("Gradient");
      int panelColour = palette.get(CustomInventoryModule$Hue.PANEL);
      if (procedural) {
         panelColour = alpha(panelColour, 0.35F);
      } else if (frosted) {
         panelColour = capAlpha(panelColour, 0.6F);
      }

      if (style.worldBlur()) {
         SkijaRenderer.blurBehind(0.0F, 0.0F, frame.width(), frame.height(), 0.0F, style.worldBlurStrength());
      }

      if (palette.get(CustomInventoryModule$Hue.DIM) >>> 24 != 0) {
         SkijaRenderer.rect(0.0F, 0.0F, frame.width(), frame.height(), palette.get(CustomInventoryModule$Hue.DIM));
      }

      float radius = Math.min(style.radius(), Math.min(frame.panelWidth(), frame.panelHeight()) * 0.5F);
      if (frosted) {
         SkijaRenderer.blurBehind(frame.panelX(), frame.panelY(), frame.panelWidth(), frame.panelHeight(), radius, style.panelBlurStrength());
      }

      long tShadow = FrameProfiler.cpuBegin();
      if (style.shadow()) {
         SkijaRenderer.borderShadow(
            frame.panelX(), frame.panelY(), frame.panelWidth(), frame.panelHeight(), 14.0F, 1.0F, radius, palette.get(CustomInventoryModule$Hue.SHADOW)
         );
      }

      FrameProfiler.cpuEnd("skin/shadow", tShadow);
      SkijaRenderer.rect(frame.panelX(), frame.panelY(), frame.panelWidth(), frame.panelHeight(), panelColour, radius);
      if (gradient) {
         float x1 = frame.panelX();
         float y1 = frame.panelY();
         String plate = style.gradient();

         float x2 = switch (plate) {
            case "Vertical" -> frame.panelX();
            case "Horizontal" -> frame.panelX() + frame.panelWidth();
            default -> frame.panelX() + frame.panelWidth() * 0.6F;
         };
         float y2 = style.gradient().equals("Horizontal") ? frame.panelY() : frame.panelY() + frame.panelHeight();
         SkijaRenderer.pushScissorRound(frame.panelX(), frame.panelY(), frame.panelWidth(), frame.panelHeight(), radius);
         SkijaRenderer.linearGradient(
            frame.panelX(),
            frame.panelY(),
            frame.panelWidth(),
            frame.panelHeight(),
            x1,
            y1,
            x2,
            y2,
            new int[]{palette.get(CustomInventoryModule$Hue.WASH_TOP), palette.get(CustomInventoryModule$Hue.WASH_BOTTOM)},
            null
         );
         SkijaRenderer.popScissor();
      }

      if (style.border()) {
         border(frame.panelX(), frame.panelY(), frame.panelWidth(), frame.panelHeight(), radius, palette.get(CustomInventoryModule$Hue.PANEL_BORDER));
      }

      if (frame.model() != null) {
         float[] m = frame.model();
         float r = Math.min(4.0F, style.slotRadius() + 1.0F);
         SkijaRenderer.rect(m[0], m[1], m[2], m[3], palette.get(CustomInventoryModule$Hue.MODEL), r);
         border(m[0], m[1], m[2], m[3], r, palette.get(CustomInventoryModule$Hue.MODEL_BORDER));
      }

      if (frame.craftingArrow()) {
         float x = frame.panelX() + style.padding();
         float y = frame.panelY() + style.padding();
         MenuPalette.chevron(x + 143.0F, y + 36.0F, 7.0F, 1.5F, palette.get(CustomInventoryModule$Hue.ARROW), false);
      }

      long tWells = FrameProfiler.cpuBegin();
      paintWells(frame, style, palette, procedural);
      FrameProfiler.cpuEnd("skin/wells", tWells);

      for (Label label : frame.labels()) {
         float room = frame.panelX() + frame.panelWidth() - label.x() - 7.0F;
         text(
            fit(label.text(), room, style.textSize(), face),
            label.x(),
            label.y(),
            style.textSize(),
            palette.get(label.muted() ? CustomInventoryModule$Hue.CAPTION : CustomInventoryModule$Hue.TITLE),
            face
         );
      }

      for (Plate plate : frame.plates()) {
         paintPlate(plate, style, palette);
      }

      long tEffects = FrameProfiler.cpuBegin();
      paintEffects(frame, style, palette);
      FrameProfiler.cpuEnd("skin/effects", tEffects);
   }

   private static void border(float x, float y, float w, float h, float radius, int colour) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         SkijaRenderer.hollowRect(x + 0.5F, y + 0.5F, w - 1.0F, h - 1.0F, 1.0F, colour, Math.max(0.0F, radius - 0.5F));
      }
   }

   private static void paintWells(Frame frame, Style style, CustomInventoryModule$Palette palette, boolean procedural) {
      boolean wells = style.slotStyle().equals("Wells");
      boolean flat = style.slotStyle().equals("Flat");
      float size = style.slotSize();
      float inset = (16.0F - size) * 0.5F;
      float radius = wells ? Math.min(style.slotRadius(), size * 0.5F) : 0.0F;
      boolean ringed = wells && style.slotBorder();
      int slot = procedural ? alpha(palette.get(CustomInventoryModule$Hue.SLOT), 0.55F) : palette.get(CustomInventoryModule$Hue.SLOT);
      int slotBorder = procedural ? alpha(palette.get(CustomInventoryModule$Hue.SLOT_BORDER), 0.7F) : palette.get(CustomInventoryModule$Hue.SLOT_BORDER);
      if (wells || flat) {
         float[] rings = new float[frame.wells().size() * 4];
         float[] fills = new float[frame.wells().size() * 4];
         int at = 0;

         for (Well well : frame.wells()) {
            float x = well.x() + inset;
            float y = well.y() + inset;
            rings[at] = x;
            rings[at + 1] = y;
            rings[at + 2] = size;
            rings[at + 3] = size;
            fills[at] = ringed ? x + 1.0F : x;
            fills[at + 1] = ringed ? y + 1.0F : y;
            fills[at + 2] = ringed ? size - 2.0F : size;
            fills[at + 3] = ringed ? size - 2.0F : size;
            at += 4;
         }

         if (ringed) {
            SkijaRenderer.rects(rings, slotBorder, radius);
         }

         SkijaRenderer.rects(fills, slot, ringed ? Math.max(0.0F, radius - 1.0F) : radius);
      }

      if (!style.hover().equals("Off")) {
         for (Well well : frame.wells()) {
            if (!(well.hover() <= 0.0F)) {
               float t = well.hover();
               float lift = style.hoverLift() ? t : 0.0F;
               float x = well.x() + inset - lift;
               float y = well.y() + inset - lift;
               float s = size + lift * 2.0F;
               float r = radius + lift;
               int hover = palette.get(CustomInventoryModule$Hue.HOVER);
               int fill = palette.get(CustomInventoryModule$Hue.HOVER_FILL);
               String var22 = style.hover();
               switch (var22) {
                  case "Fill":
                     SkijaRenderer.rect(x, y, s, s, MenuPalette.blend(fill, hover, 0.35F * t), r);
                     break;
                  case "Glow":
                     SkijaRenderer.rect(x, y, s, s, alpha(fill, t), r);
                     SkijaRenderer.borderShadow(x, y, s, s, 4.0F, 1.0F, r, alpha(hover, 0.55F * t));
                     break;
                  default:
                     SkijaRenderer.rect(x, y, s, s, alpha(fill, t), r);
                     border(x, y, s, s, r, alpha(hover, t));
               }
            }
         }
      }
   }

   private static void paintPlate(Plate plate, Style style, CustomInventoryModule$Palette palette) {
      SkijaFont face = style.font();
      float size = style.textSize();
      boolean bare = style.buttonStyle().equals("Text");
      if (!bare) {
         float radius = style.buttonStyle().equals("Pills") ? plate.height() * 0.5F : 4.0F;
         int fill = palette.get(
            plate.lit()
               ? CustomInventoryModule$Hue.BUTTON_ACTIVE
               : (plate.hovered() ? CustomInventoryModule$Hue.BUTTON_HOVER : CustomInventoryModule$Hue.BUTTON)
         );
         int edge = palette.get(
            plate.lit()
               ? CustomInventoryModule$Hue.ACCENT
               : (plate.hovered() ? CustomInventoryModule$Hue.BUTTON_HOVER_BORDER : CustomInventoryModule$Hue.BUTTON_BORDER)
         );
         SkijaRenderer.rect(plate.x(), plate.y(), plate.width(), plate.height(), fill, radius);
         border(plate.x(), plate.y(), plate.width(), plate.height(), radius, edge);
      }

      String label = fit(plate.label(), plate.width() - 8.0F, size, face);
      float textWidth = width(label, size, face);
      int colour = palette.get(
         plate.lit()
            ? CustomInventoryModule$Hue.ACCENT
            : (plate.hovered() ? CustomInventoryModule$Hue.BUTTON_HOVER_TEXT : CustomInventoryModule$Hue.BUTTON_TEXT)
      );
      text(label, plate.x() + (plate.width() - textWidth) * 0.5F, centredY(plate.y(), plate.height(), size, face), size, colour, face);
   }

   private static void paintEffects(Frame frame, Style style, CustomInventoryModule$Palette palette) {
      if (!frame.effects().isEmpty()) {
         SkijaFont face = style.font();
         float nameSize = style.textSize();
         float timeSize = Math.max(6.0F, style.textSize() - 1.0F);
         boolean icons = style.effectStyle().equals("Icons") || frame.effectRoom() < 120.0F;
         boolean list = !icons && style.effectStyle().equals("List");
         float maxWidth = icons ? 32.0F : frame.effectRoom() - 7.0F;
         float nameWidth = 0.0F;
         float timeWidth = 0.0F;

         for (Effect effect : frame.effects()) {
            nameWidth = Math.max(nameWidth, width(effect.name(), nameSize, face));
            timeWidth = Math.max(timeWidth, width(effect.duration(), timeSize, face));
         }

         boolean timers = style.effectTimers() && !icons;
         if (list) {
            float textX = 26.0F;
            float wanted = textX + nameWidth + (timers ? 12.0F + timeWidth : 0.0F) + 4.0F + 2.0F;
            float width = Math.min(maxWidth, wanted);
            float height = frame.effects().size() * 20.0F + 8.0F;
            float x = style.effectsLeft() ? frame.effectsAnchor() - width : frame.effectsAnchor();
            float y = frame.effectsY();
            SkijaRenderer.rect(x, y, width, height, palette.get(CustomInventoryModule$Hue.EFFECT_PLATE), 4.0F);
            border(x, y, width, height, 4.0F, palette.get(CustomInventoryModule$Hue.EFFECT_BORDER));
            float rowY = y + 4.0F;

            for (Effect effect : frame.effects()) {
               if (effect.ambient()) {
                  SkijaRenderer.globalAlpha(0.7F);
               }

               if (effect.icon() != null) {
                  SkijaRenderer.imageRect(
                     effect.icon(), 0.0F, 0.0F, effect.icon().getWidth(), effect.icon().getHeight(), x + 4.0F, rowY + 2.0F, 16.0F, 16.0F, 0.0F
                  );
               }

               float timeW = timers ? width(effect.duration(), timeSize, face) : 0.0F;
               float room = width - textX - 4.0F - 2.0F - (timers ? timeW + 12.0F : 0.0F);
               text(
                  fit(effect.name(), room, nameSize, face),
                  x + textX,
                  centredY(rowY, 20.0F, nameSize, face),
                  nameSize,
                  palette.get(CustomInventoryModule$Hue.EFFECT_NAME),
                  face
               );
               if (timers) {
                  text(
                     effect.duration(),
                     x + width - 4.0F - 2.0F - timeW,
                     centredY(rowY, 20.0F, timeSize, face),
                     timeSize,
                     palette.get(CustomInventoryModule$Hue.EFFECT_TIME),
                     face
                  );
               }

               SkijaRenderer.globalAlpha(1.0F);
               rowY += 20.0F;
            }
         } else {
            float height = Math.min(32.0F, frame.effectPitch() - 1.0F);
            boolean twoLines = timers && height >= 28.0F;
            float textWidth = twoLines ? Math.max(nameWidth, timeWidth) : (timers ? nameWidth + 10.0F + timeWidth : nameWidth);
            float width = icons ? 32.0F : Math.min(maxWidth, 32.0F + textWidth + 7.0F);
            float iconSize = Math.min(18.0F, height - 2.0F);
            float iconInset = (height - iconSize) * 0.5F;
            float x = style.effectsLeft() ? frame.effectsAnchor() - width : frame.effectsAnchor();
            float y = frame.effectsY();

            for (Effect effect : frame.effects()) {
               if (effect.ambient()) {
                  SkijaRenderer.globalAlpha(0.7F);
               }

               SkijaRenderer.rect(x, y, width, height, palette.get(CustomInventoryModule$Hue.EFFECT_PLATE), 4.0F);
               border(x, y, width, height, 4.0F, palette.get(CustomInventoryModule$Hue.EFFECT_BORDER));
               if (effect.icon() != null) {
                  SkijaRenderer.imageRect(
                     effect.icon(), 0.0F, 0.0F, effect.icon().getWidth(), effect.icon().getHeight(), x + iconInset, y + iconInset, iconSize, iconSize, 0.0F
                  );
               }

               if (!icons) {
                  float room = width - 32.0F - 7.0F;
                  if (twoLines) {
                     text(fit(effect.name(), room, nameSize, face), x + 32.0F, y + 6.0F, nameSize, palette.get(CustomInventoryModule$Hue.EFFECT_NAME), face);
                     text(
                        fit(effect.duration(), room, timeSize, face), x + 32.0F, y + 17.0F, timeSize, palette.get(CustomInventoryModule$Hue.EFFECT_TIME), face
                     );
                  } else {
                     float timeW = timers ? width(effect.duration(), timeSize, face) : 0.0F;
                     text(
                        fit(effect.name(), room - (timers ? timeW + 10.0F : 0.0F), nameSize, face),
                        x + 32.0F,
                        centredY(y, height, nameSize, face),
                        nameSize,
                        palette.get(CustomInventoryModule$Hue.EFFECT_NAME),
                        face
                     );
                     if (timers) {
                        text(
                           effect.duration(),
                           x + width - 7.0F - timeW,
                           centredY(y, height, timeSize, face),
                           timeSize,
                           palette.get(CustomInventoryModule$Hue.EFFECT_TIME),
                           face
                        );
                     }
                  }
               }

               SkijaRenderer.globalAlpha(1.0F);
               y += frame.effectPitch();
            }
         }
      }
   }

   private static int alpha(int argb, float factor) {
      int a = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
      return a << 24 | argb & 16777215;
   }

   private static int capAlpha(int argb, float ceiling) {
      int cap = Math.round(255.0F * ceiling);
      int a = Math.min(argb >>> 24 & 0xFF, cap);
      return a << 24 | argb & 16777215;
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
   public static final class GhostButton extends AbstractButton {
      private final Runnable action;
      private final boolean lit;

      public GhostButton(int x, int y, int width, int height, String label, boolean lit, Runnable action) {
         super(x, y, width, height, Component.literal(label));
         this.action = action;
         this.lit = lit;
      }

      public void onPress(InputWithModifiers input) {
         this.action.run();
      }

      protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
      }

      protected void updateWidgetNarration(NarrationElementOutput output) {
         this.defaultButtonNarrationText(output);
      }

      String label() {
         return this.getMessage().getString();
      }

      boolean lit() {
         return this.lit;
      }
   }
}
