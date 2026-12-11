package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Theme;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.gui.ashfall.AshTheme;
import com.notmeower.client.impl.modules.settings.ClickGuiModule;
import com.notmeower.client.render.FrameProfiler;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.hand.InventoryHudPass;
import com.notmeower.client.render.hand.InventoryHudPlayer;
import com.notmeower.client.render.hand.InventoryHudPlayer$State;
import com.notmeower.client.render.hand.InventoryPass;
import com.notmeower.client.render.hand.InventoryHudPass.Plate;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
public class InventoryHudModule extends HudElementModule {
   private static InventoryHudModule instance;
   private static boolean hudRegistered;
   private static final int SLOT = 18;
   private static final int ITEM = 16;
   private static final int INSET = 1;
   private static final int COLUMNS = 9;
   private static final int STORAGE_ROWS = 3;
   private static final int HOTBAR_GAP = 4;
   private static final int PAD = 4;
   private static final int FONT_HEIGHT = 8;
   private static final int TITLE_GAP = 3;
   private static final String TITLE = "inventory";
   private static final float TITLE_SIZE = 9.0F;
   private static final int MODEL_WIDTH = 48;
   private static final float MODEL_SCALE_PER_PIXEL = 0.42857143F;
   private static final float MODEL_LIFT = 0.0625F;
   private static final float PROCEDURAL_PLATE = 0.35F;
   private static final float PROCEDURAL_WELL = 0.55F;
   private static final float PROCEDURAL_RING = 0.7F;
   private static final float WELL_RADIUS = 3.0F;
   private static final float MARKER_ALPHA = 0.85F;
   private static final String CLIENT_THEME = "Client";
   public final BooleanSetting showPlayer = this.register(new BooleanSetting("Show Player", true).describe("Shows your player model next to the inventory."));
   public final BooleanSetting showHotbar = this.register(new BooleanSetting("Show Hotbar", false).describe("Also shows your hotbar under the inventory rows."));
   private final ModeSetting theme = this.register(
      new ModeSetting("Theme", "Client", withClient(AshTheme.allLabels()))
         .shownOptions(() -> withClient(AshTheme.labels()))
         .describe("The panel's colour theme. Client uses the ClickGUI's theme.")
   );
   public final ModeSetting style = this.register(
      new ModeSetting("Panel style", "Procedural", "Procedural", "Solid").describe("Procedural adds a moving pattern to the panel. Solid is a plain colour.")
   );
   private final ModeSetting pattern = this.register(
      new ModeSetting("Pattern", InventoryPass.PRESETS[0], InventoryPass.PRESETS).describe("Which moving pattern the panel uses.")
   );
   private final NumberSetting patternStrength = this.register(
      new NumberSetting("Pattern strength", 1.0, 0.2, 2.5, 0.05, "x").describe("How bright the pattern is.")
   );
   private final NumberSetting patternSpeed = this.register(
      new NumberSetting("Pattern speed", 1.0, 0.0, 3.0, 0.05, "x").describe("How fast it moves. Zero holds it still.")
   );
   private final NumberSetting patternScale = this.register(new NumberSetting("Pattern scale", 1.0, 0.4, 3.0, 0.05, "x").describe("How big the pattern is."));
   public final NumberSetting opacity = this.register(
      new NumberSetting("Panel opacity", 91.0, 20.0, 100.0, 1.0, "%").describe("How solid the whole panel is, slots included. Lower is more see-through.")
   );
   private final NumberSetting radius = this.register(
      new NumberSetting("Corner radius", 6.0, 0.0, 14.0, 0.5).describe("How rounded the panel's corners are. Zero is square.")
   );
   private final NumberSetting slide = this.register(
      new NumberSetting("Slide Speed", 16.0, 3.0, 40.0, 0.5).describe("How fast the hotbar marker slides to a new slot.")
   );
   private final BooleanSetting outline = this.register(new BooleanSetting("Outline", true).describe("Draws a thin outline around the panel."));
   private final RgbSetting outlineColour = this.register(new RgbSetting("Outline colour", 822083583).describe("The outline's colour."));
   private float shown = -1.0F;
   private long lastFrameNanos;
   private long lastPictureNanos;
   private InventoryHudPlayer$State lastPicture;
   private static final int FULL_LIGHT = 15728880;

   public static InventoryHudModule instance() {
      return instance;
   }

   public InventoryHudModule() {
      super("Inventory HUD", "Shows your player inventory on your screen without needing to open it manually", Category.RENDER, -1, 6, 200);
      instance = this;
      BooleanSupplier procedural = () -> this.style.is("Procedural");
      this.pattern.visibleWhen(procedural);
      this.patternStrength.visibleWhen(procedural);
      this.patternSpeed.visibleWhen(procedural);
      this.patternScale.visibleWhen(procedural);
      this.slide.visibleWhen(this.showHotbar::get).revealedBy(this.showHotbar);
      this.outlineColour.visibleWhen(this.outline::get).revealedBy(this.outline);
      if (!hudRegistered) {
         hudRegistered = true;
         InventoryHudPlayer.register();
         HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("ashfall", "inventory_hud"), (graphics, deltaTracker) -> {
            if (instance != null) {
               instance.draw(graphics, deltaTracker);
            }
         });
      }
   }

   private static String[] withClient(String[] labels) {
      String[] out = new String[labels.length + 1];
      out[0] = "Client";
      System.arraycopy(labels, 0, out, 1, labels.length);
      return out;
   }

   private AshTheme chosenTheme() {
      if (this.theme.is("Client")) {
         return ClickGuiModule.I == null ? AshTheme.ASH : AshTheme.byLabel(ClickGuiModule.I.theme.get());
      } else {
         return AshTheme.byLabel(this.theme.get());
      }
   }

   @Override
   protected void drawLocal(float[] outSize) {
      outSize[0] = this.plateWidth();
      outSize[1] = this.plateHeight();
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.screen instanceof HudEditorScreen && this.drawing(minecraft) && !minecraft.options.hideGui) {
         this.heading();
      }
   }

   public static void paintHeading() {
      InventoryHudModule module = instance;
      if (module != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (!(minecraft.screen instanceof HudEditorScreen)) {
            if (module.drawing(minecraft) && !minecraft.options.hideGui) {
               SkijaRenderer.save();

               try {
                  float factor = module.scaleFactor();
                  SkijaRenderer.translate(module.x(), module.y());
                  SkijaRenderer.scale(factor, factor);
                  module.heading();
               } finally {
                  SkijaRenderer.restore();
               }
            }
         }
      }
   }

   private void heading() {
      float x = (this.plateWidth() - SkijaRenderer.textWidth("inventory", 9.0F)) / 2.0F;
      SkijaRenderer.text("inventory", x, 4.0F, 9.0F, this.chosenTheme().textBright());
   }

   @Override
   protected void onDisable() {
      this.shown = -1.0F;
      this.lastFrameNanos = 0L;
      this.lastPictureNanos = 0L;
      this.lastPicture = null;
   }

   private int gridRows() {
      return 3 + (this.showHotbar.get() ? 1 : 0);
   }

   private int contentHeight() {
      return this.gridRows() * 18 + (this.showHotbar.get() ? 4 : 0);
   }

   private static int contentTop() {
      return 15;
   }

   private int paneWidth() {
      return this.showPlayer.get() ? 52 : 0;
   }

   private float plateWidth() {
      return 4 + this.paneWidth() + 162 + 4;
   }

   private float plateHeight() {
      return contentTop() + this.contentHeight() + 4;
   }

   private float corner() {
      return Math.min((float)this.radius.get(), Math.min(this.plateWidth(), this.plateHeight()) * 0.5F);
   }

   private boolean drawing(Minecraft minecraft) {
      if (!this.isEnabled()) {
         return false;
      } else {
         LocalPlayer player = minecraft.player;
         return player != null && !player.isSpectator() ? this.visibleNow() || minecraft.screen instanceof HudEditorScreen : false;
      }
   }

   public static void paintPlate() {
      InventoryHudModule module = instance;
      if (module != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (module.drawing(minecraft) && !minecraft.options.hideGui) {
            float factor = module.scaleFactor();
            float originX = module.x();
            float originY = module.y();
            boolean procedural = module.style.is("Procedural");
            AshTheme palette = module.chosenTheme();
            float opacity = (float)(module.opacity.get() / 100.0);
            int contentHeight = module.contentHeight();
            int top = contentTop();
            boolean player = module.showPlayer.get();
            boolean hotbar = module.showHotbar.get();
            float gridX = originX + (4 + module.paneWidth()) * factor;
            float hotbarTop = hotbar ? originY + (top + 54 + 4) * factor : -1.0F;
            float markerX = -1.0F;
            if (hotbar) {
               module.advance(minecraft.player.getInventory().getSelectedSlot());
               markerX = gridX + module.shown * 18.0F * factor;
            }

            float corner = module.corner();
            FrameProfiler.begin("invhud/plate");

            try {
               InventoryHudPass.draw(
                  new Plate(
                     originX,
                     originY,
                     module.plateWidth() * factor,
                     module.plateHeight() * factor,
                     corner * factor,
                     procedural,
                     procedural ? 0.35F : 1.0F,
                     opacity,
                     Math.max(0, module.pattern.index()),
                     (float)module.patternScale.get(),
                     (float)module.patternStrength.get(),
                     (float)module.patternSpeed.get(),
                     palette.accent(),
                     palette.panel(),
                     gridX,
                     originY + top * factor,
                     9,
                     3,
                     hotbarTop,
                     18.0F * factor,
                     Math.min(3.0F, corner) * factor,
                     procedural ? Theme.alpha(palette.fieldBorder(), 0.7F) : palette.fieldBorder(),
                     procedural ? Theme.alpha(palette.field(), 0.55F) : palette.field(),
                     originX + 4.0F * factor,
                     originY + top * factor,
                     player ? 48.0F * factor : 0.0F,
                     contentHeight * factor,
                     palette.trackBorder(),
                     procedural ? Theme.alpha(palette.track(), 0.55F) : palette.track(),
                     markerX,
                     Theme.alpha(palette.accent(), 0.85F),
                     module.outline.get() ? module.outlineColour.argb() : 0
                  )
               );
            } finally {
               FrameProfiler.end();
            }
         }
      }
   }

   private void draw(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.drawing(minecraft)) {
         LocalPlayer player = minecraft.player;
         Inventory inventory = player.getInventory();
         Font font = minecraft.font;
         float factor = this.scaleFactor();
         float originX = this.x();
         float originY = this.y();
         int contentHeight = this.contentHeight();
         int top = contentTop();
         long tItems = FrameProfiler.cpuBegin();
         Matrix3x2fStack pose = graphics.pose();
         pose.pushMatrix();
         pose.translate(originX, originY);
         pose.scale(factor, factor);

         try {
            if (this.showPlayer.get()) {
               this.drawPlayer(
                  graphics,
                  player,
                  deltaTracker.getGameTimeDeltaPartialTick(true),
                  contentHeight * 0.42857143F * factor,
                  originX + 4.0F * factor,
                  originY + top * factor,
                  originX + 52.0F * factor,
                  originY + (top + contentHeight) * factor,
                  this.freshPicture()
               );
            }

            int gridX = 4 + this.paneWidth();
            int hotbarY = top + 54 + 4;

            for (int row = 0; row < this.gridRows(); row++) {
               boolean hotbar = row == 3;
               int rowY = hotbar ? hotbarY : top + row * 18;

               for (int column = 0; column < 9; column++) {
                  int slot = hotbar ? column : 9 + row * 9 + column;
                  ItemStack stack = inventory.getItem(slot);
                  if (!stack.isEmpty()) {
                     int slotX = gridX + column * 18;
                     graphics.item(player, stack, slotX + 1, rowY + 1, slot);
                     graphics.itemDecorations(font, stack, slotX + 1, rowY + 1);
                  }
               }
            }
         } finally {
            pose.popMatrix();
            FrameProfiler.cpuEnd("invhud/items", tItems);
         }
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

   private void drawPlayer(
      GuiGraphicsExtractor graphics, LocalPlayer player, float partialTick, float scale, float x0, float y0, float x1, float y1, boolean fresh
   ) {
      if (!fresh && this.lastPicture != null) {
         graphics.guiRenderState
            .addPicturesInPictureState(
               new InventoryHudPlayer$State(
                  this.lastPicture.renderState(),
                  this.lastPicture.translation(),
                  this.lastPicture.rotation(),
                  this.lastPicture.overrideCameraAngle(),
                  Math.round(x0),
                  Math.round(y0),
                  Math.round(x1),
                  Math.round(y1),
                  scale,
                  null,
                  false
               )
            );
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         EntityRenderer<? super LocalPlayer, ?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(player);
         EntityRenderState state = renderer.createRenderState(player, partialTick);
         state.shadowPieces.clear();
         state.outlineColor = 0;
         if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F;
            living.boundingBoxWidth = living.boundingBoxWidth / living.scale;
            living.boundingBoxHeight = living.boundingBoxHeight / living.scale;
            living.scale = 1.0F;
         }

         Vector3f translate = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + 0.0625F, 0.0F);
         Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
         Quaternionf camera = new Quaternionf();
         rotation.mul(camera);
         state.lightCoords = 15728880;
         this.lastPicture = new InventoryHudPlayer$State(
            state, translate, rotation, camera, Math.round(x0), Math.round(y0), Math.round(x1), Math.round(y1), scale, null, true
         );
         graphics.guiRenderState.addPicturesInPictureState(this.lastPicture);
      }
   }

   private boolean freshPicture() {
      float hz = SkijaRenderer.hudRefreshHz();
      long now = System.nanoTime();
      if (!(hz <= 0.0F) && this.lastPictureNanos != 0L && now - this.lastPictureNanos < (long)(1.0E9F / hz)) {
         return false;
      } else {
         this.lastPictureNanos = now;
         return true;
      }
   }
}
