package com.notmeower.client.impl.modules.render;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.GradientSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.api.settings.Setting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.impl.events.PostProcessingEvent$Type;
import com.notmeower.client.impl.events.Render2DEvent;
import com.notmeower.client.impl.modules.render.ArrayListModule.Measured;
import com.notmeower.client.impl.modules.render.ArrayListModule.Row;
import com.notmeower.client.impl.modules.render.ArrayListModule.Suffix;
import com.notmeower.client.impl.modules.render.ArrayListModule.VanillaSink;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.post.PostProcessing;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Objects;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public class ArrayListModule extends Module {
   private static final float FONT_SIZE = 9.0F;
   private static final float MC_PAD_X = 2.0F;
   private static final float MC_PAD_Y = 1.5F;
   private static final float MC_MARGIN = 1.0F;
   private static final int MC_LINE = 1;
   private static final int MC_BG = -1072887281;
   private static final float RBX_PAD_X = 4.0F;
   private static final float RBX_PAD_RIGHT = 2.5F;
   private static final float RBX_PAD_Y = 2.0F;
   private static final float RBX_GAP = 2.0F;
   private static final float RBX_MARGIN = 4.0F;
   private static final float RBX_LIFT = 1.5F;
   private static final float RBX_SHADOW = 0.07F;
   private static final float RD_MARGIN = 0.0F;
   private static final float RD_PAD_Y = 1.0F;
   private static final float RD_SUFFIX_PAD = 2.0F;
   private static final float RD_OUTLINE = 0.09F;
   private static final float RD_LINE_GAP = 3.0F;
   private static final float RD_DIGIT_SCALE = 0.6F;
   private static final float SUFFIX_SCALE = 0.7F;
   private static final float POP_IN_SECONDS = 0.22F;
   private static final float POP_OUT_SECONDS = 0.14F;
   private static final float POP_OVERSHOOT = 1.70158F;
   private static final float SLIDE = 26.0F;
   private static final String TEXT_OUTLINE = "Text Outline";
   private static final float LINE_WIDTH = 1.0F;
   private static final float LINE_GLOW_SPREAD = 3.5F;
   private static final float LINE_GLOW_SIGMA = 2.4F;
   private static final float LINE_GLOW_ALPHA = 0.9F;
   private static final float LINE_SATURATE = 0.45F;
   private static ArrayListModule instance;
   private static boolean hudRegistered;
   private final ModeSetting style = this.register(
      new ModeSetting("Style", "Minecraft", "Minecraft", "Raindrop", "AshFall").describe("How the list looks. Each style has its own typeface and spacing.")
   );
   private final ModeSetting ashfallFont = this.register(
      new ModeSetting("AshFall Font", SkijaRenderer.swappableFontNames[0], SkijaRenderer.swappableFontNames).describe("The font the AshFall style uses.")
   );
   private final BooleanSetting lowercase = this.register(new BooleanSetting("Lowercase", false).describe("Writes every name in lower case."));
   private final BooleanSetting showOptions = this.register(
      new BooleanSetting("Show Options", true).describe("Shows each module's mode and numbers next to its name.")
   );
   private final BooleanSetting blur = this.register(
      new BooleanSetting("Blur Background", false).describe("Blurs the world behind each module in the list. Needs Post Processing turned on.")
   );
   private final NumberSetting blurStrength = this.register(
      new NumberSetting("Blur Strength", 1.0, 0.2, 3.0, 0.1, "x").describe("How strongly the background is blurred.")
   );
   private final BooleanSetting blurShadow = this.register(
      new BooleanSetting("Blur Shadow", true).describe("Adds a soft shadow around the edges of the blurred area.")
   );
   private final NumberSetting shadowStrength = this.register(
      new NumberSetting("Shadow Strength", 50.0, 0.0, 100.0, 1.0, "%").describe("How dark and wide the shadow around the blur is.")
   );
   private final NumberSetting blurDarkness = this.register(
      new NumberSetting("Blur Darkness", 0.0, 0.0, 100.0, 1.0, "%").describe("Darkens the blurred area behind the list. The module names keep their colors.")
   );
   private static final float BLUR_FEATHER = 2.0F;
   private static final float RBX_BLUR_PAD_X = 1.5F;
   private float[] regions;
   private int regionCount;
   private final ArrayListModule.Palette minecraft;
   private final ArrayListModule.Palette ashfall;
   private final ArrayListModule.Palette raindrop;
   private final Map<Module, Float> entrance;
   private long lastFrameNanos;
   private static final Map<Module, Measured> measured = new HashMap();
   private static int remeasure;
   private volatile boolean minecraftOnCanvas;
   private static final ArrayListModule.Sink CANVAS = new ArrayListModule.Sink() {
      @Override
      public void fill(int x0, int y0, int x1, int y1, int argb) {
         if (x1 > x0 && y1 > y0) {
            SkijaRenderer.rectSnapped(x0, y0, x1 - x0, y1 - y0, argb);
         }
      }

      @Override
      public void text(Font font, String text, int x, int y, int argb) {
         SkijaRenderer.vanillaText(text, x, y, argb, true);
      }

      @Override
      public void push() {
         SkijaRenderer.save();
      }

      @Override
      public void translate(float x, float y) {
         SkijaRenderer.translate(x, y);
      }

      @Override
      public void scale(float factor) {
         SkijaRenderer.scale(factor, factor);
      }

      @Override
      public void pop() {
         SkijaRenderer.restore();
      }
   };
   private static final Map<Module, Suffix> suffixes = new IdentityHashMap();
   private static final Map<String, List<String>> SHOWN = Map.of(
      "Auto Routes",
      List.of("0T"),
      "Blink",
      List.of("Blink Ticks", "Packet Charge Limit"),
      "Etherwarp Aimbot",
      List.of("Aim Mode"),
      "Secret Aura",
      List.of("Targeting"),
      "Kill Aura",
      List.of("Rotation"),
      "PvP Aura",
      List.of("Rotation"),
      "Skyblock Aura",
      List.of("Rotation"),
      "Backtrack",
      List.of("Delay"),
      "Scaffold",
      List.of("Mode")
   );

   private static Measured measure(Module module, Font font) {
      ArrayListModule list = instance;
      boolean lower = list != null && list.lowercase.get();
      String suffix = plainSuffix(module);
      Measured have = (Measured)measured.get(module);
      if (have != null && have.lower() == lower && have.suffix().equals(suffix)) {
         return have;
      } else {
         String name = label(module);
         Measured fresh = new Measured(lower, name, suffix, font.width(name), suffix.isEmpty() ? 0.0F : font.width(suffix));
         measured.put(module, fresh);
         return fresh;
      }
   }

   public ArrayListModule() {
      super("ArrayList", "Lists enabled modules in a customizable module list", Category.RENDER, -1, false, true);
      this.blurStrength.visibleWhen(this.blur::get).revealedBy(this.blur);
      this.blurShadow.visibleWhen(this.blur::get).revealedBy(this.blur);
      this.shadowStrength.visibleWhen(() -> this.blur.get() && this.blurShadow.get()).revealedBy(this.blurShadow);
      this.blurDarkness.visibleWhen(this.blur::get).revealedBy(this.blur);
      this.regions = new float[64];
      this.minecraft = new ArrayListModule.Palette("Minecraft", 1.0, -1860644, -7686401, -4613470, "Outline", -1860644, true, 1.0F, 1.0F, 0.0F);
      this.ashfall = new ArrayListModule.Palette("AshFall", 1.0, -1, -4598529, -3156252, "Text Outline", -1073741824, true, 4.0F, 4.0F, 2.0F);
      this.raindrop = new ArrayListModule.Palette("Raindrop", 1.0, -6595338, -3568641, -1, "Outline", -16777216, true, 0.0F, 0.0F, 0.0F);
      this.entrance = new HashMap();
      instance = this;
      this.ashfallFont.visibleWhen(() -> this.style.is("AshFall"));
      this.minecraft.size.alias("Size");
      this.minecraft.separation.alias("Separation");
      this.minecraft.gradientSpeed.alias("Gradient Speed");
      this.minecraft.outline.alias("Outline");
      this.minecraft.gradient.alias("Gradient");
      this.minecraft.option.alias("Option Colour");
      this.minecraft.outlineColour.alias("Outline Colour");
      if (!hudRegistered) {
         hudRegistered = true;
         HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("ashfall", "arraylist"), (graphics, deltaTracker) -> {
            if (instance != null && (!instance.minecraftOnCanvas || !SkijaRenderer.canvasAvailable())) {
               long started = FrameProfiler.cpuBegin();
               instance.renderVanilla(graphics);
               if (started != 0L) {
                  FrameProfiler.cpuEnd("element/Array List", started);
               }
            }
         });
      }
   }

   @EventHandler
   public void onRender2D(Render2DEvent event) {
      this.regionCount = 0;
      if (!this.style.is("Minecraft")) {
         this.minecraftOnCanvas = false;
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            List<Row> rows = this.rows(this.style.get());
            if (!rows.isEmpty()) {
               this.keepGradientLive();
               float sw = mc.getWindow().getGuiScaledWidth();
               if (this.style.is("Raindrop")) {
                  this.renderRaindrop(rows, sw);
               } else {
                  this.renderFace(rows, sw, ashfallFace());
               }
            }
         }
      } else {
         this.minecraftOnCanvas = SkijaRenderer.isDrawing() && SkijaRenderer.canvasAvailable();
         if (this.minecraftOnCanvas) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && !mc.options.hideGui) {
               this.renderMinecraft(CANVAS, mc.font);
               this.keepGradientLive();
            }
         }
      }
   }

   @EventHandler
   private void onPostProcessing(PostProcessingEvent event) {
      if (event.type == PostProcessingEvent$Type.BLUR && this.blur.get()) {
         float factor = (float)this.blurStrength.get();

         for (int i = 0; i < this.regionCount; i++) {
            int at = i * 4;
            PostProcessing.maskRectFeathered(
               this.regions[at] - 2.0F, this.regions[at + 1] - 2.0F, this.regions[at + 2] + 4.0F, this.regions[at + 3] + 4.0F, 0.0F, factor, 2.0F
            );
         }
      }
   }

   private void region(float x, float y, float width, float height) {
      if (this.blur.get() && !(width <= 0.0F) && !(height <= 0.0F) && SkijaRenderer.isDrawing()) {
         if (this.regionCount * 4 + 4 > this.regions.length) {
            this.regions = Arrays.copyOf(this.regions, this.regions.length * 2);
         }

         int at = this.regionCount++ * 4;
         this.regions[at] = x;
         this.regions[at + 1] = y;
         this.regions[at + 2] = width;
         this.regions[at + 3] = height;
      }
   }

   private void connect() {
      for (int i = 0; i + 1 < this.regionCount; i++) {
         int at = i * 4;
         float nextTop = this.regions[at + 5];
         this.regions[at + 3] = Math.max(this.regions[at + 3], nextTop - this.regions[at + 1]);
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
   private void shadows() {
      if (this.blur.get() && this.blurShadow.get() && this.regionCount != 0 && SkijaRenderer.isDrawing()) {
         float strength = (float)(this.shadowStrength.get() / 100.0);
         if (!(strength <= 0.0F)) {
            float spread = 0.5F + 0.75F * strength;
            float softness = 1.5F + 2.5F * strength;
            int argb = Math.round(176.0F * strength) << 24;
            int last = (this.regionCount - 1) * 4;
            float right = this.regions[2] + this.regions[0];

            for (int i = 1; i < this.regionCount; i++) {
               right = Math.max(right, this.regions[i * 4] + this.regions[i * 4 + 2]);
            }

            right += spread;
            float top = this.regions[1] - spread;
            float bottom = this.regions[last + 1] + this.regions[last + 3] + spread;
            float[] points = new float[(this.regionCount * 2 + 4) * 2];
            int n = 0;
            points[n++] = right;
            points[n++] = top;
            float previousLeft = Float.NaN;
            float step = top;

            for (int i = 0; i < this.regionCount; i++) {
               int at = i * 4;
               float left = this.regions[at] - spread;
               float rowBottom;
               if (i == this.regionCount - 1) {
                  rowBottom = bottom;
               } else {
                  float nextLeft = this.regions[at + 4] - spread;
                  rowBottom = nextLeft > left ? this.regions[at + 1] + this.regions[at + 3] : this.regions[at + 5];
               }

               if (left != previousLeft) {
                  points[n++] = left;
                  points[n++] = step;
               }

               points[n++] = left;
               points[n++] = rowBottom;
               previousLeft = left;
               step = rowBottom;
            }

            points[n++] = right;
            points[n++] = bottom;
            SkijaRenderer.beginBlurLayer(softness * SkijaRenderer.overlayPixelRatio());
            SkijaRenderer.polyline(Arrays.copyOf(points, n), spread * 2.0F, argb, true);
            SkijaRenderer.endBlurLayer();
         }
      }
   }

   private void plate() {
      int alpha = (int)Math.round(this.blurDarkness.get() / 100.0 * 255.0);
      if (this.blur.get() && alpha > 0 && this.regionCount != 0 && SkijaRenderer.isDrawing()) {
         SkijaRenderer.rects(Arrays.copyOf(this.regions, this.regionCount * 4), alpha << 24, 0.0F);
      }
   }

   private void keepGradientLive() {
      ArrayListModule.Palette p = this.palette();
      if (p.gradientSpeed.get() > 0.0 && p.gradient.first() != p.gradient.second()) {
         SkijaRenderer.keepLive("array list gradient");
      }
   }

   private static SkijaFont ashfallFace() {
      ArrayListModule module = instance;
      int index = module == null ? 0 : module.ashfallFont.index();
      if (index < 0 || index >= SkijaRenderer.swappableFonts.length) {
         index = 0;
      }

      return SkijaRenderer.swappableFonts[index];
   }

   private ArrayListModule.Palette palette() {
      if (this.style.is("AshFall")) {
         return this.ashfall;
      } else {
         return this.style.is("Raindrop") ? this.raindrop : this.minecraft;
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
   private List<Row> rows(String forStyle) {
      long now = System.nanoTime();
      float delta = this.lastFrameNanos == 0L ? 0.0F : (float)(now - this.lastFrameNanos) / 1.0E9F;
      this.lastFrameNanos = now;
      delta = Math.max(0.0F, Math.min(0.1F, delta));

      for (Module module : AshFallClient.modules.getModules()) {
         if (module != this && module.isEnabled() && module.showsInArrayList()) {
            this.entrance.putIfAbsent(module, 0.0F);
         }
      }

      List<Row> rows = new ArrayList();
      Iterator<Map$Entry<Module, Float>> iterator = this.entrance.entrySet().iterator();

      while (iterator.hasNext()) {
         Map$Entry<Module, Float> entry = (Map$Entry<Module, Float>)iterator.next();
         boolean entering = entry.getKey().isEnabled() && entry.getKey().showsInArrayList();
         float progress = entry.getValue() + delta / (entering ? 0.22F : -0.14F);
         if (progress <= 0.0F) {
            if (!entering) {
               iterator.remove();
               continue;
            }

            progress = 0.0F;
         }

         progress = Math.min(1.0F, progress);
         entry.setValue(progress);
         if (progress < 1.0F) {
            SkijaRenderer.keepLive("array list");
         }

         rows.add(new Row(entry.getKey(), progress, contentWidth(entry.getKey(), forStyle)));
      }

      rows.sort(Comparator.comparingDouble(Row::width).reversed());
      return rows;
   }

   private static float pop(float progress) {
      if (progress >= 1.0F) {
         return 1.0F;
      } else if (progress <= 0.0F) {
         return 0.0F;
      } else {
         float t = progress - 1.0F;
         return 1.0F + t * t * (2.70158F * t + 1.70158F);
      }
   }

   private static float fade(float progress) {
      return Math.max(0.0F, Math.min(1.0F, progress * 1.6F));
   }

   private static int faded(int color, float factor) {
      int alpha = Math.round((color >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
      return color & 16777215 | alpha << 24;
   }

   private void renderLine(float right, float top, float height, float scale, float rowStep) {
      if (this.palette().line.get() && !(height <= 0.0F)) {
         float thickness = Math.max(1.0F, 1.0F * scale);
         boolean flat = !this.palette().lineGradient.get() || rowStep <= 0.01F;
         long now = System.currentTimeMillis();
         float centerX = right - thickness / 2.0F;
         if (this.palette().lineGlow.get()) {
            SkijaRenderer.beginBlurLayer(2.4F * scale * SkijaRenderer.overlayPixelRatio());
            this.rulePass(centerX, top, height, thickness * 3.5F, 0.9F, flat, rowStep, now);
            SkijaRenderer.endBlurLayer();
         }

         this.rulePass(centerX, top, height, thickness, 1.0F, flat, rowStep, now);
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
   private void rulePass(float centerX, float lineTop, float height, float width, float alpha, boolean flat, float rowStep, long now) {
      float x = centerX - width / 2.0F;
      if (flat) {
         SkijaRenderer.rect(x, lineTop, width, height, faded(vibrant(this.palette().lineColour.argb()), alpha));
      } else {
         ArrayListModule.Palette p = this.palette();
         double perPixel = p.separation.get() / 100.0 * 0.28 * 1.6 / rowStep;
         if (perPixel <= 1.0E-6) {
            SkijaRenderer.rect(x, lineTop, width, height, faded(vibrant(this.gradientAtRow(0.0, now)), alpha));
         } else {
            double time = now / 1000.0 * p.gradientSpeed.get();
            int fold = (int)Math.ceil(time * 2.0);
            int folds = (int)Math.floor((height * perPixel + time) * 2.0) - fold + 1;
            int count = Math.max(0, folds) + 2;
            int[] colours = new int[count];
            float[] stops = new float[count];
            colours[0] = faded(vibrant(this.gradientAtRow(0.0, now)), alpha);
            stops[0] = 0.0F;
            int at = 1;

            for (int k = 0; k < folds; k++) {
               double dy = ((fold + k) / 2.0 - time) / perPixel;
               if (!(dy <= 0.0) && !(dy >= height)) {
                  colours[at] = faded(vibrant(this.gradientAtRow(dy / rowStep, now)), alpha);
                  stops[at] = (float)(dy / height);
                  at++;
               }
            }

            colours[at] = faded(vibrant(this.gradientAtRow(height / rowStep, now)), alpha);
            stops[at] = 1.0F;
            if (++at < count) {
               colours = Arrays.copyOf(colours, at);
               stops = Arrays.copyOf(stops, at);
            }

            SkijaRenderer.linearGradient(x, lineTop, width, height, x, lineTop, x, lineTop + height, colours, stops);
         }
      }
   }

   private static int vibrant(int argb) {
      int alpha = argb & 0xFF000000;
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      float max = Math.max(r, Math.max(g, b));
      float min = Math.min(r, Math.min(g, b));
      if (!(max <= 0.001F) && !(max - min < 0.001F)) {
         float saturation = Math.min(1.0F, (max - min) / max * 1.45F);
         float floor = 1.0F - saturation;
         float span = max - min;
         int red = Math.round((floor + (r - min) / span * (1.0F - floor)) * 255.0F);
         int green = Math.round((floor + (g - min) / span * (1.0F - floor)) * 255.0F);
         int blue = Math.round((floor + (b - min) / span * (1.0F - floor)) * 255.0F);
         return alpha | red << 16 | green << 8 | blue;
      } else {
         return argb;
      }
   }

   private static void popped(float anchorX, float anchorY, float scale, float progress, Runnable draw) {
      if (!(scale <= 0.001F)) {
         SkijaRenderer.save();

         try {
            SkijaRenderer.translate((1.0F - scale) * 26.0F, 0.0F);
            SkijaRenderer.globalAlpha(fade(progress));
            draw.run();
         } finally {
            SkijaRenderer.restore();
         }
      }
   }

   private void renderVanilla(GuiGraphicsExtractor graphics) {
      if (this.isEnabled() && this.style.is("Minecraft")) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && !mc.options.hideGui) {
            this.renderMinecraft(new VanillaSink(graphics), mc.font);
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
   private void renderMinecraft(ArrayListModule.Sink out, Font font) {
      List<Row> rows = this.rows("Minecraft");
      if (!rows.isEmpty()) {
         measured.remove(((Row)rows.get(Math.floorMod(remeasure++, rows.size()))).module());
         Minecraft mc = Minecraft.getInstance();
         float s = (float)this.minecraft.size.get();
         float sw = mc.getWindow().getGuiScaledWidth() / s;
         float rowH = 9.0F + 3.0F;
         long now = System.currentTimeMillis();
         int count = rows.size();
         float[] left = new float[count];
         float[] top = new float[count];
         float[] wide = new float[count];
         float[] tall = new float[count];
         float[] scale = new float[count];
         float[] natural = new float[count];
         out.push();
         out.scale(s);

         try {
            float right = sw - (float)this.minecraft.marginX.get() / s;
            float gap = (float)this.minecraft.spacing.get();
            String[] names = new String[count];
            String[] suffixes = new String[count];
            float[] nameWidth = new float[count];
            float y = (float)this.minecraft.marginY.get() / s;

            for (int i = 0; i < count; i++) {
               Measured m = measure(((Row)rows.get(i)).module(), font);
               names[i] = m.name();
               suffixes[i] = m.suffix();
               nameWidth[i] = m.nameWidth();
               float rowW = m.width() + 4.0F;
               scale[i] = pop(((Row)rows.get(i)).progress());
               natural[i] = rowW;
               wide[i] = rowW * scale[i];
               tall[i] = rowH * scale[i];
               left[i] = right - wide[i];
               top[i] = y;
               y += tall[i] + gap * scale[i];
            }

            out.pop();

            for (int i = 0; i < count; i++) {
               this.region(left[i] * s, top[i] * s, wide[i] * s, tall[i] * s);
            }

            this.connect();
            this.shadows();
            this.plate();
            out.push();
            out.scale(s);

            for (int i = 0; i < count; i++) {
               Row row = (Row)rows.get(i);
               String name = names[i];
               String suffix = suffixes[i];
               float alpha = fade(row.progress());
               if (!(scale[i] <= 0.001F)) {
                  out.push();
                  out.translate(right, top[i]);
                  out.scale(scale[i]);
                  out.translate(-right, -top[i]);

                  try {
                     float x = right - natural[i];
                     out.fill(Math.round(x), Math.round(top[i]), Math.round(right), Math.round(top[i] + rowH), faded(-1072887281, alpha));
                     int textY = Math.round(top[i] + 1.5F);
                     out.text(font, name, Math.round(x + 2.0F), textY, faded(this.gradientAt(0, i, now), alpha));
                     if (!suffix.isEmpty()) {
                        out.text(font, suffix, Math.round(x + 2.0F + nameWidth[i]), textY, faded(this.minecraft.option.argb(), alpha));
                     }
                  } finally {
                     out.pop();
                  }
               }
            }

            if (this.minecraft.line.get()) {
               float thickness = Math.max(1.0F, 1.0F);
               int bottom = Math.round(top[count - 1] + tall[count - 1]);
               out.fill(Math.round(right - thickness), Math.round(top[0]), Math.round(right), bottom, this.minecraft.lineColour.argb());
            }

            if (!this.minecraft.outline.get()) {
               return;
            }

            int edge = this.minecraft.outlineColour.argb();

            for (int ix = 0; ix < count; ix++) {
               int lx = Math.round(left[ix]);
               out.fill(lx - 1, Math.round(top[ix]), lx, Math.round(top[ix] + tall[ix]), faded(edge, fade(((Row)rows.get(ix)).progress())));
            }

            if (!(gap > 0.0F)) {
               for (int ix = 0; ix < count - 1; ix++) {
                  int from = Math.round(Math.min(left[ix], left[ix + 1])) - 1;
                  int to = Math.round(Math.max(left[ix], left[ix + 1]));
                  int jogY = Math.round(top[ix] + tall[ix]);
                  float alpha = Math.min(fade(((Row)rows.get(ix)).progress()), fade(((Row)rows.get(ix + 1)).progress()));
                  if (to > from) {
                     out.fill(from, jogY, to, jogY + 1, faded(edge, alpha));
                  }
               }

               int topY = Math.round(top[0]);
               out.fill(Math.round(left[0]) - 1, topY - 1, Math.round(right), topY, faded(edge, fade(((Row)rows.get(0)).progress())));
               int botY = Math.round(top[count - 1] + tall[count - 1]);
               out.fill(Math.round(left[count - 1]) - 1, botY, Math.round(right), botY + 1, faded(edge, fade(((Row)rows.get(count - 1)).progress())));
               return;
            }

            for (int ixx = 0; ixx < count; ixx++) {
               float alpha = fade(((Row)rows.get(ixx)).progress());
               int lx = Math.round(left[ixx]) - 1;
               int rowTop = Math.round(top[ixx]);
               int rowBottom = Math.round(top[ixx] + tall[ixx]);
               out.fill(lx, rowTop - 1, Math.round(right), rowTop, faded(edge, alpha));
               out.fill(lx, rowBottom, Math.round(right), rowBottom + 1, faded(edge, alpha));
            }
         } finally {
            out.pop();
         }
      }
   }

   private int gradientAt(int glyphIndex, int row, long millis) {
      return this.gradientAtRow(row, millis);
   }

   private int gradientAtRow(double row, long millis) {
      ArrayListModule.Palette p = this.palette();
      double spread = p.separation.get() / 100.0 * 0.28;
      double phase = row * spread * 1.6 + millis / 1000.0 * p.gradientSpeed.get();
      double wrapped = phase - Math.floor(phase);
      float factor = (float)(wrapped < 0.5 ? wrapped * 2.0 : 2.0 - wrapped * 2.0);
      return Theme.blend(p.gradient.first(), p.gradient.second(), factor);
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
   private void renderFace(List<Row> rows, float sw, SkijaFont face) {
      ArrayListModule.Palette p = this.palette();
      float s = (float)p.size.get();
      float font = 9.0F * s;
      float padX = 4.0F * s;
      float padRight = 2.5F * s;
      float padY = 2.0F * s;
      float rowH = font + padY * 2.0F;
      float gap = (float)p.spacing.get() * s;
      float drop = Math.max(1.0F, font * 0.07F);
      float suffixFont = font * 0.7F;
      float suffixDrop = SkijaRenderer.textAscentFace(suffixFont, face) - SkijaRenderer.textAscentFace(font, face);
      boolean shadowed = p.outline.get();
      int shadow = p.outlineColour.argb();
      long now = System.currentTimeMillis();
      float marginX = (float)p.marginX.get();
      float marginY = (float)p.marginY.get() - 1.5F * s;
      float right = sw - marginX;
      int count = rows.size();
      float[] width = new float[count];
      float[] scale = new float[count];
      float height = 0.0F;

      for (int i = 0; i < count; i++) {
         Module m = ((Row)rows.get(i)).module();
         String suffix = plainSuffix(m);
         width[i] = SkijaRenderer.textWidthFace(label(m), font, face)
            + (suffix.isEmpty() ? 0.0F : SkijaRenderer.textWidthFace(suffix, suffixFont, face))
            + padX
            + padRight;
         scale[i] = pop(((Row)rows.get(i)).progress());
         float blurW = width[i] - padX + 1.5F * s;
         this.region(right - blurW * scale[i], marginY + height, blurW * scale[i], rowH * scale[i]);
         height += (rowH + gap) * scale[i];
      }

      this.connect();
      this.shadows();
      this.plate();
      this.renderLine(right, marginY, height - gap - padY * 2.0F * scale[count - 1], s, rowH + gap);
      float y = marginY;

      for (int i = 0; i < count; i++) {
         Row row = (Row)rows.get(i);
         Module m = row.module();
         String name = label(m);
         String suffix = plainSuffix(m);
         float nameWidth = SkijaRenderer.textWidthFace(name, font, face);
         float textW = width[i] - padX - padRight;
         float x = right - textW - padRight;
         float top = y;
         int index = i;
         popped(right, top, scale[i], row.progress(), () -> {
            if (shadowed) {
               SkijaRenderer.textFace(name, x + drop, top + drop, font, shadow, face);
               if (!suffix.isEmpty()) {
                  SkijaRenderer.textFace(suffix, x + nameWidth + drop, top + suffixDrop + drop, suffixFont, shadow, face);
               }
            }

            SkijaRenderer.textFace(name, x, top, font, this.gradientAtRow(index, now), face);
            if (!suffix.isEmpty()) {
               SkijaRenderer.textFace(suffix, x + nameWidth, top + suffixDrop, suffixFont, p.option.argb(), face);
            }
         });
         y += (rowH + gap) * scale[i];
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
   private void renderRaindrop(List<Row> rows, float sw) {
      ArrayListModule.Palette p = this.raindrop;
      SkijaFont face = SkijaRenderer.raindropFont;
      float s = (float)p.size.get();
      float font = 9.0F * s;
      float padY = 1.0F * s;
      float suffixPad = 2.0F * s;
      float rowH = font + padY * 2.0F;
      float stroke = Math.max(1.0F, font * 0.09F);
      float suffixFont = font * 0.7F;
      float suffixDrop = SkijaRenderer.textAscentFace(suffixFont, face) - SkijaRenderer.textAscentFace(font, face);
      boolean outlined = p.outline.get();
      int outline = p.outlineColour.argb();
      long now = System.currentTimeMillis();
      float gap = (float)p.spacing.get() * s;
      float marginX = (float)p.marginX.get();
      float marginY = (float)p.marginY.get();
      float right = sw - marginX;
      float textRight = right - (p.line.get() ? Math.max(1.0F, 1.0F * s) + 3.0F * s : 0.0F);
      int count = rows.size();
      float[] nameWidth = new float[count];
      float[] boxWidth = new float[count];
      float[] scale = new float[count];
      float height = 0.0F;

      for (int i = 0; i < count; i++) {
         Module m = ((Row)rows.get(i)).module();
         String suffix = suffixOf(m);
         nameWidth[i] = raindropWidth(label(m), font, face);
         boxWidth[i] = suffix.isEmpty() ? 0.0F : raindropWidth(suffix, suffixFont, face) + suffixPad * 2.0F;
         scale[i] = pop(((Row)rows.get(i)).progress());
         float rowW = right - (textRight - boxWidth[i] - nameWidth[i] - padY);
         this.region(right - rowW * scale[i], marginY + height, rowW * scale[i], rowH * scale[i]);
         height += (rowH + gap) * scale[i];
      }

      this.connect();
      this.shadows();
      this.plate();
      this.renderLine(right, marginY, height - gap, s, rowH + gap);
      float y = marginY;

      for (int i = 0; i < count; i++) {
         Row row = (Row)rows.get(i);
         Module m = row.module();
         String name = label(m);
         String suffix = suffixOf(m);
         float box = boxWidth[i];
         float nameX = textRight - box - nameWidth[i];
         float top = y;
         int index = i;
         popped(right, top, scale[i], row.progress(), () -> {
            if (outlined) {
               raindropText(name, nameX, top + padY, font, outline, stroke, face);
               if (!suffix.isEmpty()) {
                  raindropText(suffix, textRight - box + suffixPad, top + padY + suffixDrop, suffixFont, outline, stroke * 0.7F, face);
               }
            }

            if (!suffix.isEmpty()) {
               raindropText(suffix, textRight - box + suffixPad, top + padY + suffixDrop, suffixFont, p.option.argb(), 0.0F, face);
            }

            raindropText(name, nameX, top + padY, font, this.gradientAtRow(index, now), 0.0F, face);
         });
         y += (rowH + gap) * scale[i];
      }
   }

   private static void raindropText(String text, float x, float top, float size, int argb, float stroke, SkijaFont face) {
      if (!hasDigit(text)) {
         if (stroke > 0.0F) {
            SkijaRenderer.textFaceOutline(text, x, top, size, argb, stroke, face);
         } else {
            SkijaRenderer.textFace(text, x, top, size, argb, face);
         }
      } else {
         float small = size * 0.6F;
         float drop = SkijaRenderer.textAscentFace(small, face) - SkijaRenderer.textAscentFace(size, face);
         int start = 0;

         while (start < text.length()) {
            boolean digits = Character.isDigit(text.charAt(start));
            int end = start + 1;

            while (end < text.length() && Character.isDigit(text.charAt(end)) == digits) {
               end++;
            }

            String run = text.substring(start, end);
            float runSize = digits ? small : size;
            float runTop = digits ? top + drop : top;
            if (stroke > 0.0F) {
               SkijaRenderer.textFaceOutline(run, x, runTop, runSize, argb, digits ? stroke * 0.6F : stroke, face);
            } else {
               SkijaRenderer.textFace(run, x, runTop, runSize, argb, face);
            }

            x += SkijaRenderer.textWidthFace(run, runSize, face);
            start = end;
         }
      }
   }

   private static float raindropWidth(String text, float size, SkijaFont face) {
      if (!hasDigit(text)) {
         return SkijaRenderer.textWidthFace(text, size, face);
      } else {
         float width = 0.0F;
         int start = 0;

         while (start < text.length()) {
            boolean digits = Character.isDigit(text.charAt(start));
            int end = start + 1;

            while (end < text.length() && Character.isDigit(text.charAt(end)) == digits) {
               end++;
            }

            width += SkijaRenderer.textWidthFace(text.substring(start, end), digits ? size * 0.6F : size, face);
            start = end;
         }

         return width;
      }
   }

   private static boolean hasDigit(String text) {
      for (int i = 0; i < text.length(); i++) {
         if (Character.isDigit(text.charAt(i))) {
            return true;
         }
      }

      return false;
   }

   private static float contentWidth(Module module, String forStyle) {
      if (forStyle.equals("Minecraft")) {
         return measure(module, Minecraft.getInstance().font).width();
      } else if (forStyle.equals("Raindrop")) {
         String suffix = suffixOf(module);
         return raindropWidth(label(module), 9.0F, SkijaRenderer.raindropFont)
            + (suffix.isEmpty() ? 0.0F : raindropWidth(suffix, 6.2999997F, SkijaRenderer.raindropFont) + 4.0F);
      } else {
         SkijaFont face = ashfallFace();
         String suffix = plainSuffix(module);
         return SkijaRenderer.textWidthFace(label(module), 9.0F, face) + (suffix.isEmpty() ? 0.0F : SkijaRenderer.textWidthFace(suffix, 6.2999997F, face));
      }
   }

   private static String plainSuffix(Module module) {
      String values = suffixOf(module);
      return values.isEmpty() ? "" : " " + values;
   }

   private static String suffixOf(Module module) {
      ArrayListModule list = instance;
      boolean show = list == null || list.showOptions.get();
      Suffix known = (Suffix)suffixes.get(module);
      if (known != null && known.show() == show && known.matches(module)) {
         return known.text();
      } else {
         List<Object> values = new ArrayList();
         List<String> shown = new ArrayList();
         if (show) {
            for (Setting<?> setting : module.getSettings()) {
               if (listed(module, setting)) {
                  values.add(setting.getValue());
                  shown.add(shownValue(module, setting));
               }
            }
         }

         Suffix made = new Suffix(show, values.toArray(), String.join(" ", shown));
         suffixes.put(module, made);
         return made.text();
      }
   }

   private static boolean listed(Module module, Setting<?> setting) {
      List<String> names = (List<String>)SHOWN.get(module.getName());
      return names != null && names.contains(setting.getName()) && (setting instanceof ModeSetting || setting instanceof NumberSetting) && setting.visible();
   }

   private static String shownValue(Module module, Setting<?> setting) {
      if (setting instanceof NumberSetting number) {
         return number.display();
      } else {
         String value = String.valueOf(setting.getValue());
         String var3 = module.getName();

         return switch (var3) {
            case "Auto Routes" -> "Off".equals(value) ? "1T" : "0T";
            case "Secret Aura" -> value.contains("FOV") ? "FOV" : "Aura";
            default -> value;
         };
      }
   }

   private static String label(Module module) {
      String name = module.getName();
      ArrayListModule list = instance;
      return list != null && list.lowercase.get() ? name.toLowerCase(Locale.ROOT) : name;
   }

   @Exclude
   private final class Palette {
      final NumberSetting size;
      final NumberSetting separation;
      final NumberSetting gradientSpeed;
      final NumberSetting marginX;
      final NumberSetting marginY;
      final NumberSetting spacing;
      final BooleanSetting line;
      final BooleanSetting lineGradient;
      final BooleanSetting lineGlow;
      final BooleanSetting outline;
      final GradientSetting gradient;
      final RgbSetting option;
      final RgbSetting outlineColour;
      final RgbSetting lineColour;

      Palette(
         String owner,
         double defaultSize,
         int first,
         int second,
         int optionColour,
         String outlineLabel,
         int outlineDefault,
         boolean outlines,
         float... defaults
      ) {
         Objects.requireNonNull(ArrayListModule.this);
         super();
         this.size = this.add(owner, new NumberSetting(owner + " Size", defaultSize, 0.5, 3.0, 0.05));
         NumberSetting combined = new NumberSetting(owner + " Margin", defaults[0], 0.0, 200.0, 1.0);
         combined.alias(owner + " Margin X");
         this.marginX = this.marginY = this.add(owner, combined);
         NumberSetting textSpacing = new NumberSetting(owner + " Text Spacing", defaults[2], -10.0, 20.0, 0.5);
         textSpacing.alias(owner + " Spacing");
         this.spacing = this.add(owner, textSpacing);
         this.separation = this.add(owner, new NumberSetting(owner + " Separation", 30.0, 0.0, 100.0, 1.0));
         this.gradientSpeed = this.add(owner, new NumberSetting(owner + " Gradient Speed", 1.0, 0.0, 5.0, 0.1));
         this.gradient = this.add(owner, new GradientSetting(owner + " Gradient", first, second));
         this.option = this.add(owner, new RgbSetting(owner + " Option Colour", optionColour));
         BooleanSetting styleLine = new BooleanSetting(owner + " Line", true);
         styleLine.alias("Line");
         this.line = this.add(owner, styleLine);
         RgbSetting styleLineColour = new RgbSetting(owner + " Line Colour", -3568641);
         styleLineColour.alias("Line Colour");
         this.lineColour = this.add(owner, styleLineColour);
         this.lineGradient = this.add(owner, new BooleanSetting(owner + " Line Gradient", true));
         this.lineGradient.visibleWhen(() -> ArrayListModule.this.style.is(owner) && this.line.get()).revealedBy(this.line);
         this.lineGlow = this.add(owner, new BooleanSetting(owner + " Line Glow", true).describe("A soft glow around the line beside the list."));
         this.lineGlow.visibleWhen(() -> ArrayListModule.this.style.is(owner) && this.line.get() && !owner.equals("Minecraft")).revealedBy(this.line);
         this.lineColour.visibleWhen(() -> ArrayListModule.this.style.is(owner) && this.line.get() && !this.lineGradient.get());
         this.lineColour.revealedBy(this.line);
         BooleanSetting styleOutline = new BooleanSetting(owner + " " + outlineLabel, true);
         RgbSetting styleOutlineColour = new RgbSetting(owner + " " + outlineLabel + " Colour", outlineDefault);
         if (outlineLabel.equals("Text Outline")) {
            styleOutline.alias(owner + " Shadow");
            styleOutlineColour.alias(owner + " Shadow Colour");
         }

         this.outline = this.add(owner, styleOutline);
         this.outlineColour = this.add(owner, styleOutlineColour);
         this.outlineColour.revealedBy(this.outline);
         if (!outlines) {
            this.outline.visibleWhen(() -> false);
            this.outlineColour.visibleWhen(() -> false);
         } else {
            this.outlineColour.visibleWhen(() -> ArrayListModule.this.style.is(owner) && this.outline.get());
         }
      }

      private <T extends Setting<?>> T add(String owner, T setting) {
         String name = setting.getName();
         String prefix = owner + " ";
         if (name.startsWith(prefix)) {
            setting.label(name.substring(prefix.length()));
         }

         ArrayListModule.this.register(setting);
         setting.visibleWhen(() -> ArrayListModule.this.style.is(owner));
         return setting;
      }
   }

   private interface Sink {
      void fill(int var1, int var2, int var3, int var4, int var5);

      void text(Font var1, String var2, int var3, int var4, int var5);

      void push();

      void translate(float var1, float var2);

      void scale(float var1);

      void pop();
   }
}
