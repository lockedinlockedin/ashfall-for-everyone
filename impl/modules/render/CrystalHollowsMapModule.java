package com.notmeower.client.impl.modules.render;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.GradientSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.gui.CrystalHollowsMapScreen;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.hollows.Hollows;
import com.notmeower.client.impl.hollows.Hollows$Quadrant;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.hand.PanelPass;
import com.notmeower.client.render.hollows.HollowsDraw;
import com.notmeower.client.render.hollows.HollowsDraw.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class CrystalHollowsMapModule extends HudElementModule {
   public static CrystalHollowsMapModule I;
   public final NumberSetting padding = this.register(
      new NumberSetting("Padding", 6.0, 0.0, 24.0, 1.0).describe("The gap between the edge of the panel and the map inside it.")
   );
   public final NumberSetting panelRadius = this.register(
      new NumberSetting("Panel Radius", 8.0, 0.0, 24.0, 0.5).describe("How rounded the panel's corners are. Zero is square.")
   );
   public final ModeSetting backgroundStyle = this.register(
      new ModeSetting("Background Style", "Solid", "None", "Solid", "Gradient", "Procedural")
         .describe("Solid is a flat colour, Gradient fades between two, Procedural is a moving pattern.")
   );
   public final RgbSetting background = this.register(
      new RgbSetting("Background", -1072820718).describe("The panel's colour. Lower the alpha to see more of the game through it.")
   );
   public final GradientSetting gradient = this.register(
      new GradientSetting("Gradient", -535097296, -536147182).describe("The two colours the background fades between.")
   );
   public final ModeSetting backgroundPreset = this.register(
      new ModeSetting("Background Preset", "Nebula", PanelPass.PRESETS).describe("Which moving pattern fills the panel.")
   );
   public final NumberSetting backgroundStrength = this.register(
      new NumberSetting("Background Strength", 0.8, 0.2, 2.0, 0.05, "x").describe("How bright the moving pattern is.")
   );
   public final BooleanSetting blur = this.register(
      new BooleanSetting("Blur Behind", true).describe("Blurs the game behind the panel so the map stays readable.")
   );
   public final NumberSetting blurAmount = this.register(new NumberSetting("Blur Amount", 6.0, 1.0, 24.0, 0.5).describe("How strong that blur is."));
   public final BooleanSetting shadow = this.register(new BooleanSetting("Shadow", true).describe("Adds a soft shadow around the panel."));
   public final BooleanSetting border = this.register(new BooleanSetting("Border", true).describe("A thin line around the edge of the panel."));
   public final RgbSetting borderColour = this.register(new RgbSetting("Border Colour", 822083583).describe("The colour of that line."));
   public final BooleanSetting hoverExpand = this.register(new BooleanSetting("Hover Expand", true).describe("Grows the map while your cursor is over it."));
   public final NumberSetting expandedScale = this.register(
      new NumberSetting("Expanded Scale", 165.0, 100.0, 300.0, 5.0, "%").describe("How much bigger it gets.")
   );
   public final NumberSetting expandSpeed = this.register(new NumberSetting("Expand Speed", 9.0, 1.0, 25.0, 0.5).describe("How quickly it grows and shrinks."));
   public final NumberSetting quadrantSize = this.register(
      new NumberSetting("Quadrant Size", 58.0, 16.0, 160.0, 1.0).describe("How large one quarter of the Hollows is drawn.")
   );
   public final NumberSetting wall = this.register(
      new NumberSetting("Wall", 3.0, 0.0, 12.0, 0.5).describe("How thick the wall between the quarters is. 0 removes it.")
   );
   public final NumberSetting cornerRadius = this.register(
      new NumberSetting("Corner Radius", 3.0, 0.0, 16.0, 0.5).describe("How rounded each quarter's corners are.")
   );
   public final BooleanSetting showNames = this.register(new BooleanSetting("Show Names", true).describe("Writes each quarter's name on it."));
   public final NumberSetting nameSize = this.register(new NumberSetting("Name Size", 5.0, 3.0, 14.0, 0.5).describe("How large those names are."));
   public final BooleanSetting showCrystals = this.register(
      new BooleanSetting("Show Crystals", true).describe("Writes the crystal for each quarter under its name, coloured by whether you have it.")
   );
   public final BooleanSetting showNucleus = this.register(new BooleanSetting("Show Nucleus", true).describe("Draws the Nucleus in the middle."));
   public final BooleanSetting showStructures = this.register(new BooleanSetting("Show Structures", true).describe("Marks the structures you have found."));
   public final NumberSetting structureSize = this.register(new NumberSetting("Structure Size", 5.0, 2.0, 20.0, 0.5).describe("How large those marks are."));
   public final BooleanSetting structureNames = this.register(
      new BooleanSetting("Structure Names", false).describe("Writes each structure's name beside its mark.")
   );
   public final NumberSetting structureNameSize = this.register(
      new NumberSetting("Structure Name Size", 4.0, 3.0, 12.0, 0.5).describe("How large those names are.")
   );
   public final BooleanSetting showPlayer = this.register(new BooleanSetting("Show Player", true).describe("Draws your own head on the map."));
   public final NumberSetting playerSize = this.register(new NumberSetting("Marker Size", 8.0, 2.0, 24.0, 0.5).describe("How large that head is drawn."));
   public final BooleanSetting magmaTint = this.register(
      new BooleanSetting("Magma Tint", true).describe("Tints the map while you're down in the Magma Fields.")
   );
   public final BooleanSetting showCoords = this.register(new BooleanSetting("Show Coordinates", true).describe("A line under the map saying where you are."));
   public final NumberSetting coordSize = this.register(new NumberSetting("Coordinate Size", 7.0, 4.0, 16.0, 0.5).describe("How large that line is."));
   public final RgbSetting colourJungle = this.register(
      new RgbSetting("Jungle", Hollows$Quadrant.JUNGLE.colour()).describe("The colour of the Jungle quarter.")
   );
   public final RgbSetting colourMithril = this.register(
      new RgbSetting("Mithril Deposits", Hollows$Quadrant.MITHRIL_DEPOSITS.colour()).describe("The colour of the Mithril Deposits quarter.")
   );
   public final RgbSetting colourGoblin = this.register(
      new RgbSetting("Goblin Holdout", Hollows$Quadrant.GOBLIN_HOLDOUT.colour()).describe("The colour of the Goblin Holdout quarter.")
   );
   public final RgbSetting colourPrecursor = this.register(
      new RgbSetting("Precursor Remnants", Hollows$Quadrant.PRECURSOR_REMNANTS.colour()).describe("The colour of the Precursor Remnants quarter.")
   );
   public final RgbSetting colourNucleus = this.register(new RgbSetting("Nucleus", -12959918).describe("The colour of the Nucleus in the middle."));
   public final RgbSetting colourWall = this.register(new RgbSetting("Wall Colour", -15724524).describe("The colour of the wall between the quarters."));
   public final RgbSetting colourText = this.register(new RgbSetting("Text", -1).describe("The colour of the writing on the map."));
   public final RgbSetting colourPlayer = this.register(new RgbSetting("Player", -1).describe("The colour of your own marker."));
   public final RgbSetting colourHeadBorder = this.register(new RgbSetting("Head Border", -16777216).describe("The outline drawn around your head on the map."));
   public final RgbSetting colourMagma = this.register(new RgbSetting("Magma", 956256256).describe("The colour the map is washed with below the heat line."));
   public final RgbSetting colourNotFound = this.register(
      new RgbSetting("Crystal Not Found", -5592406).describe("The colour of a crystal you have not found yet.")
   );
   public final RgbSetting colourNotPlaced = this.register(new RgbSetting("Crystal Not Placed", -1).describe("The colour of one you have but have not placed."));
   public final RgbSetting colourPlaced = this.register(new RgbSetting("Crystal Placed", -11141291).describe("The colour of one you have placed."));
   public final KeybindSetting openKey = this.register(new KeybindSetting("Open Map", 77).describe("The key that opens the big map you can click."));
   public final BooleanSetting hideOnPlayerList = this.register(
      new BooleanSetting("Hide On Tab", true).describe("Hides the map while you hold the key that shows the player list.")
   );
   private float grown = 1.0F;
   private boolean openHeld;

   public CrystalHollowsMapModule() {
      super("Crystal Hollows Map", "Map for the crystal hollows", Category.RENDER, -1, 6, 6);
      I = this;
      this.hideInMenus.set(false);
      this.blurAmount.visibleWhen(this.blur::get).revealedBy(this.blur);
      this.borderColour.visibleWhen(this.border::get).revealedBy(this.border);
      this.gradient.visibleWhen(() -> this.backgroundStyle.is("Gradient"));
      this.backgroundPreset.visibleWhen(() -> this.backgroundStyle.is("Procedural"));
      this.backgroundStrength.visibleWhen(() -> this.backgroundStyle.is("Procedural"));
      this.expandedScale.visibleWhen(this.hoverExpand::get).revealedBy(this.hoverExpand);
      this.expandSpeed.visibleWhen(this.hoverExpand::get).revealedBy(this.hoverExpand);
      this.nameSize.visibleWhen(this.showNames::get).revealedBy(this.showNames);
      this.showCrystals.visibleWhen(this.showNames::get).revealedBy(this.showNames);
      this.structureSize.visibleWhen(this.showStructures::get).revealedBy(this.showStructures);
      this.structureNames.visibleWhen(this.showStructures::get).revealedBy(this.showStructures);
      this.structureNameSize.visibleWhen(() -> this.showStructures.get() && this.structureNames.get());
      this.playerSize.visibleWhen(this.showPlayer::get).revealedBy(this.showPlayer);
      this.coordSize.visibleWhen(this.showCoords::get).revealedBy(this.showCoords);
      this.colourMagma.visibleWhen(this.magmaTint::get).revealedBy(this.magmaTint);
   }

   @Override
   public boolean visibleNow() {
      return !super.visibleNow() ? false : !this.hideOnPlayerList.get() || !Minecraft.getInstance().options.keyPlayerList.isDown();
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      this.pollOpenKey();
   }

   private void pollOpenKey() {
      Minecraft minecraft = Minecraft.getInstance();
      if (this.openKey.isBound() && minecraft.player != null && Hollows.inHollows()) {
         boolean down = minecraft.screen == null && this.openKey.isDown(minecraft);
         if (down && !this.openHeld) {
            minecraft.setScreen(new CrystalHollowsMapScreen());
         }

         this.openHeld = down;
      } else {
         this.openHeld = false;
      }
   }

   public Style style() {
      return new Style(
         (float)this.quadrantSize.get(),
         (float)this.wall.get(),
         (float)this.cornerRadius.get(),
         this.showNames.get(),
         (float)this.nameSize.get(),
         this.showCrystals.get(),
         this.showStructures.get(),
         (float)this.structureSize.get(),
         this.structureNames.get(),
         (float)this.structureNameSize.get(),
         this.showPlayer.get(),
         (float)this.playerSize.get(),
         this.showNucleus.get(),
         this.magmaTint.get(),
         this.colourJungle.argb(),
         this.colourMithril.argb(),
         this.colourGoblin.argb(),
         this.colourPrecursor.argb(),
         this.colourNucleus.argb(),
         this.colourWall.argb(),
         this.colourText.argb(),
         this.colourPlayer.argb(),
         this.colourHeadBorder.argb(),
         this.colourMagma.argb(),
         this.colourNotFound.argb(),
         this.colourNotPlaced.argb(),
         this.colourPlaced.argb()
      );
   }

   @Override
   protected float scaleFactor() {
      float base = (float)this.scale.get() / 100.0F;
      return Math.abs(this.grown - 1.0F) < 0.002F ? SkijaRenderer.snapScale(base) : base * this.grown;
   }

   @Override
   protected void drawLocal(float[] outSize) {
      boolean editing = Minecraft.getInstance().screen instanceof HudEditorScreen;
      if (!Hollows.inHollows() && !editing) {
         outSize[0] = 0.0F;
         outSize[1] = 0.0F;
      } else {
         Style style = this.style();
         float map = HollowsDraw.span(style);
         float pad = (float)this.padding.get();
         String coords = this.showCoords.get() ? this.coordinateLine() : null;
         float coordHeight = coords == null ? 0.0F : (float)this.coordSize.get() + 3.0F;
         float coordWidth = coords == null ? 0.0F : SkijaRenderer.textWidth(coords, (float)this.coordSize.get());
         float width = Math.max(map, coordWidth) + pad * 2.0F;
         float height = map + coordHeight + pad * 2.0F;
         outSize[0] = width;
         outSize[1] = height;
         this.advanceHover(width, height);
         float radius = (float)this.panelRadius.get();
         String backdrop = this.backgroundStyle.get();
         if (backdrop.equals("Procedural")) {
            float factor = this.drawScale();
            PanelPass.queue(
               this.x(),
               this.y(),
               width * factor,
               height * factor,
               radius * factor,
               this.backgroundPreset.index(),
               1.3F,
               (float)this.backgroundStrength.get(),
               0.5F,
               1.0F
            );
         }

         if (this.shadow.get()) {
            SkijaRenderer.borderShadow(0.0F, 0.0F, width, height, 7.0F, 1.0F, radius, 2097152000);
         }

         if (this.blur.get() && Screens.worldOverlaysVisible()) {
            SkijaRenderer.blurBehind(0.0F, 0.0F, width, height, radius, (float)this.blurAmount.get());
         }

         SkijaRenderer.pushScissorRound(0.0F, 0.0F, width, height, radius);

         try {
            switch (backdrop) {
               case "Solid":
                  SkijaRenderer.rect(0.0F, 0.0F, width, height, this.background.argb(), radius);
                  break;
               case "Gradient":
                  SkijaRenderer.gradientRect(0.0F, 0.0F, width, height, this.gradient.first(), this.gradient.second(), true);
                  break;
               case "Procedural":
                  SkijaRenderer.rect(0.0F, 0.0F, width, height, this.background.argb() & 16777215 | 1342177280, radius);
            }

            HollowsDraw.draw((width - map) * 0.5F, pad, style);
            if (coords != null) {
               SkijaRenderer.text(coords, (width - coordWidth) * 0.5F, pad + map + 3.0F, (float)this.coordSize.get(), this.colourText.argb());
            }
         } finally {
            SkijaRenderer.popScissor();
         }

         if (this.border.get()) {
            SkijaRenderer.hollowRect(0.0F, 0.0F, width, height, 1.0F, this.borderColour.argb(), radius);
         }
      }
   }

   private String coordinateLine() {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self == null) {
         return "Crystal Hollows";
      } else {
         int x = (int)Math.floor(self.getX());
         int y = (int)Math.floor(self.getY());
         int z = (int)Math.floor(self.getZ());
         return Hollows.areaAt(x, y, z) + "  ·  " + x + ", " + y + ", " + z;
      }
   }

   private void advanceHover(float width, float height) {
      float target = this.hoverExpand.get() && this.pointerOver(width, height) ? (float)this.expandedScale.get() / 100.0F : 1.0F;
      float step = Math.min(1.0F, this.delta() * (float)this.expandSpeed.get());
      this.grown = this.grown + (target - this.grown) * step;
      if (Math.abs(target - this.grown) < 0.003F) {
         this.grown = target;
      }
   }

   private boolean pointerOver(float width, float height) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.screen == null || minecraft.getWindow() == null) {
         return false;
      } else if (minecraft.screen instanceof HudEditorScreen) {
         return false;
      } else {
         double mouseX = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
         double mouseY = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
         float factor = this.scaleFactor();
         float left = this.x();
         float top = this.y();
         return mouseX >= left && mouseX <= left + width * factor && mouseY >= top && mouseY <= top + height * factor;
      }
   }
}
