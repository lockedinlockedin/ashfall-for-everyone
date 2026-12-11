package com.notmeower.client.impl.modules.dungeons;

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
import com.notmeower.client.gui.DungeonMapOverlay;
import com.notmeower.client.gui.HudEditorScreen;
import com.notmeower.client.impl.dungeon.api.DungeonLayout;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.modules.dungeons.leaps.LeapsModule;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.dungeon.MapDraw;
import com.notmeower.client.render.dungeon.MapDraw$Check;
import com.notmeower.client.render.dungeon.MapDraw$Style;
import com.notmeower.client.render.dungeon.MapDraw.Hit;
import com.notmeower.client.render.hand.PanelPass;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.lwjgl.glfw.GLFW;

public class DungeonMapModule extends HudElementModule {
   public static DungeonMapModule I;
   public final NumberSetting padding = this.register(
      new NumberSetting("Padding", 6.0, 0.0, 24.0, 1.0).describe("The gap between the edge of the panel and the map inside it.")
   );
   public final NumberSetting panelRadius = this.register(
      new NumberSetting("Panel Radius", 8.0, 0.0, 24.0, 0.5).describe("How rounded the panel's corners are. Zero is square.")
   );
   public final ModeSetting backgroundStyle = this.register(
      new ModeSetting("Background Style", "Procedural", "None", "Solid", "Gradient", "Procedural")
         .describe("Solid is a flat colour, Gradient fades between two, Procedural is a moving pattern.")
   );
   public final RgbSetting background = this.register(
      new RgbSetting("Background", -1072820718).describe("The panel's colour. Lower the alpha to see more of the game through it.")
   );
   public final GradientSetting gradient = this.register(
      new GradientSetting("Gradient", -535097296, -536147182).describe("The two colours the background fades between.")
   );
   public final ModeSetting backgroundPreset = this.register(
      new ModeSetting("Background Preset", "Honey", PanelPass.PRESETS).describe("Which moving pattern fills the panel.")
   );
   public final NumberSetting backgroundStrength = this.register(
      new NumberSetting("Background Strength", 0.45, 0.2, 2.0, 0.05, "x").describe("How bright the moving pattern is.")
   );
   public final BooleanSetting blur = this.register(new BooleanSetting("Blur Behind", false).describe("Blurs the game behind the panel."));
   public final NumberSetting blurAmount = this.register(new NumberSetting("Blur Amount", 6.0, 1.0, 24.0, 0.5).describe("How strong that blur is."));
   public final BooleanSetting shadow = this.register(new BooleanSetting("Shadow", true).describe("Adds a soft shadow around the panel."));
   public final BooleanSetting border = this.register(new BooleanSetting("Border", true).describe("A thin line around the edge of the panel."));
   public final RgbSetting borderColour = this.register(new RgbSetting("Border Colour", 822083583).describe("The colour of that line."));
   public final BooleanSetting hoverExpand = this.register(
      new BooleanSetting("Hover Expand", true).describe("Makes the map bigger while your cursor is over it.")
   );
   public final NumberSetting expandedScale = this.register(
      new NumberSetting("Expanded Scale", 165.0, 100.0, 300.0, 5.0, "%").describe("How much bigger the map gets while your cursor is on it.")
   );
   public final NumberSetting expandSpeed = this.register(new NumberSetting("Expand Speed", 9.0, 1.0, 25.0, 0.5).describe("How quickly it grows and shrinks."));
   public final NumberSetting roomSize = this.register(new NumberSetting("Room Size", 13.0, 4.0, 40.0, 0.5).describe("How large one room square is drawn."));
   public final NumberSetting roomGap = this.register(new NumberSetting("Room Gap", 3.0, 0.0, 16.0, 0.5).describe("The space between two room squares."));
   public final NumberSetting roomRadius = this.register(
      new NumberSetting("Room Radius", 2.0, 0.0, 12.0, 0.5).describe("How rounded a room square's corners are.")
   );
   public final BooleanSetting showDoors = this.register(new BooleanSetting("Show Doors", true).describe("Draws the corridors between rooms."));
   public final NumberSetting doorLength = this.register(new NumberSetting("Door Length", 5.0, 1.0, 24.0, 0.5).describe("How long a corridor is drawn."));
   public final NumberSetting doorOverhang = this.register(
      new NumberSetting("Door Overhang", 0.0, 0.0, 6.0, 0.5).describe("How far a corridor pokes into the rooms at each end. Zero stops it at the gap.")
   );
   public final NumberSetting nameSize = this.register(new NumberSetting("Name Size", 5.0, 3.0, 14.0, 0.5).describe("How large the room names are."));
   public final BooleanSetting showSecrets = this.register(new BooleanSetting("Show Secret Count", false).describe("Shows how many secrets each room has."));
   public final ModeSetting completionMark = this.register(
      new ModeSetting("Completion Mark", "Room Name", "None", "Tick", "Dot", "Border", "Fill", "Room Name")
         .describe("How a finished room is marked. Room Name turns the name grey, then white, then green.")
   );
   public final NumberSetting checkSize = this.register(new NumberSetting("Mark Size", 8.0, 2.0, 24.0, 0.5).describe("How large that mark is drawn."));
   public final BooleanSetting cheater = this.register(
      new BooleanSetting("Cheater Mode", true).describe("Shows rooms nobody has opened yet. Off, you only see what the normal map shows.")
   );
   public final BooleanSetting hideInBoss = this.register(new BooleanSetting("Hide In Boss", false).describe("Hides the map once you reach the boss room."));
   public final BooleanSetting showPlayer = this.register(new BooleanSetting("Show Player", true).describe("Draws your own head on the map."));
   public final BooleanSetting showTeammates = this.register(
      new BooleanSetting("Show Teammates", true).describe("Shows your party's heads on the map. Holding a Spirit Leap shows their names too.")
   );
   public final NumberSetting playerSize = this.register(
      new NumberSetting("Marker Size", 9.0, 2.0, 24.0, 0.5).describe("How large the heads on the map are drawn.")
   );
   public final BooleanSetting dimUnvisited = this.register(new BooleanSetting("Dim Unvisited", true).describe("Fades rooms nobody has been into yet."));
   public final NumberSetting dimAmount = this.register(
      new NumberSetting("Dim Amount", 0.45, 0.0, 0.9, 0.05).describe("How much they are faded. Zero leaves them at full brightness.")
   );
   public final NumberSetting highlightGlow = this.register(
      new NumberSetting("Highlight Glow", 2.5, 0.0, 8.0, 0.1).describe("How far the glow around your current room spreads. Zero turns it off.")
   );
   public final RgbSetting colourEntrance = this.register(new RgbSetting("Entrance", -16711936));
   public final RgbSetting colourNormal = this.register(new RgbSetting("Normal Room", -8829440));
   public final RgbSetting colourPuzzle = this.register(new RgbSetting("Puzzle", -8716165));
   public final RgbSetting colourTrap = this.register(new RgbSetting("Trap", -32256));
   public final RgbSetting colourFairy = this.register(new RgbSetting("Fairy", -1860638));
   public final RgbSetting colourBlood = this.register(new RgbSetting("Blood / Boss", -5111808));
   public final RgbSetting colourChampion = this.register(new RgbSetting("Miniboss", -14336));
   public final RgbSetting colourRare = this.register(new RgbSetting("Rare", -5066062));
   public final RgbSetting colourUnopened = this.register(new RgbSetting("Unopened", -12500671).describe("Colour of rooms nobody has walked into yet."));
   public final RgbSetting colourDoor = this.register(new RgbSetting("Door", -8829440));
   public final RgbSetting colourWitherDoor = this.register(new RgbSetting("Wither Door", -15724528));
   public final RgbSetting colourBloodDoor = this.register(new RgbSetting("Blood Door", -5111808));
   public final RgbSetting colourEntranceDoor = this.register(new RgbSetting("Entrance Door", -16711936));
   public final RgbSetting colourText = this.register(new RgbSetting("Text", -1));
   public final RgbSetting colourPlayer = this.register(new RgbSetting("Player", -1));
   public final RgbSetting colourTeammate = this.register(new RgbSetting("Teammate", -11549705));
   public final RgbSetting colourHeadBorder = this.register(new RgbSetting("Head Border", -16777216).describe("The outline drawn around each head on the map."));
   public final RgbSetting colourUnopenedMark = this.register(
      new RgbSetting("Unfinished Mark", -5592406).describe("The mark colour for a room the party has not finished.")
   );
   public final RgbSetting colourCleared = this.register(new RgbSetting("Cleared Mark", -1).describe("The mark colour for a room the party has cleared."));
   public final RgbSetting colourCompleted = this.register(
      new RgbSetting("Completed Mark", -11141291).describe("The mark colour for a room finished for full points.")
   );
   public final RgbSetting colourFailed = this.register(new RgbSetting("Failed Mark", -65536).describe("The mark colour for a puzzle the party failed."));
   public final KeybindSetting openKey = this.register(
      new KeybindSetting("Open Map", 77).describe("The key that opens the big map you can click. A mouse button works too.")
   );
   public final BooleanSetting clickToWarp = this.register(
      new BooleanSetting("Click To Warp", true).describe("With chat or a menu open, left click a room to warp there, right click for its start.")
   );
   private float grown = 1.0F;
   private boolean openHeld;
   private boolean leapHeld;
   private boolean hiddenForBoss;
   private List<Hit> lastHits = List.of();

   public DungeonMapModule() {
      super("Dungeon Map", "Displays the dungeon map, \"Open Map\" keybind allows you to use the dungeon ew pathfinder", Category.DUNGEONS, -1, 6, 6);
      I = this;
      this.hideInMenus.set(false);
   }

   @Override
   public boolean visibleNow() {
      if (!super.visibleNow()) {
         return false;
      } else {
         Screen screen = Minecraft.getInstance().screen;
         return screen == null || screen instanceof ChatScreen || screen instanceof AbstractContainerScreen;
      }
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      DungeonLayout.cheater(this.cheater.get());
      DungeonLayout.tick();
      Minecraft minecraft = Minecraft.getInstance();
      this.leapHeld = minecraft.player != null && LeapsModule.holdingLeap(minecraft.player);
      this.hiddenForBoss = this.hideInBoss.get() && LocationUtils.inDungeonBoss();
      this.pollOpenKey();
   }

   private void pollOpenKey() {
      Minecraft minecraft = Minecraft.getInstance();
      int key = this.openKey.get();
      if (this.openKey.isBound() && minecraft.player != null && DungeonLayout.inDungeon()) {
         long window = minecraft.getWindow().handle();
         boolean pressed = key <= -100 ? GLFW.glfwGetMouseButton(window, -key - 100) == 1 : key >= 32 && GLFW.glfwGetKey(window, key) == 1;
         boolean down = minecraft.screen == null && pressed;
         if (down && !this.openHeld) {
            DungeonMapOverlay.toggle();
         }

         this.openHeld = pressed;
      } else {
         this.openHeld = false;
      }
   }

   public boolean clickAt(double mouseX, double mouseY, int button) {
      if (this.isEnabled() && this.clickToWarp.get() && (button == 0 || button == 1)) {
         if (DungeonLayout.inDungeon() && DungeonLayout.ready() && !this.lastHits.isEmpty()) {
            float factor = this.scaleFactor();
            if (factor <= 0.0F) {
               return false;
            } else {
               double localX = (mouseX - this.x()) / factor;
               double localY = (mouseY - this.y()) / factor;

               for (Hit hit : this.lastHits) {
                  if (hit.contains(localX, localY)) {
                     DungeonMapOverlay.clickRoom(hit, button);
                     return true;
                  }
               }

               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.grown = 1.0F;
      DungeonMapOverlay.close(false);
   }

   @Override
   protected float scaleFactor() {
      float base = (float)this.scale.get() / 100.0F;
      return Math.abs(this.grown - 1.0F) < 0.002F ? SkijaRenderer.snapScale(base) : base * this.grown;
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
   public MapDraw$Style style() {
      return new MapDraw$Style(
         (float)this.roomSize.get(),
         (float)this.roomGap.get(),
         (float)this.roomRadius.get(),
         (float)this.doorLength.get(),
         (float)this.doorOverhang.get(),
         this.showDoors.get(),
         (float)this.nameSize.get(),
         this.showSecrets.get(),
         this.mark(),
         (float)this.checkSize.get(),
         this.showPlayer.get(),
         this.showTeammates.get(),
         this.leapHeld,
         (float)this.playerSize.get(),
         this.dimUnvisited.get(),
         (float)this.dimAmount.get(),
         (float)this.highlightGlow.get(),
         this.colourText.argb(),
         this.colourPlayer.argb(),
         this.colourTeammate.argb(),
         this.colourHeadBorder.argb(),
         this.colourUnopenedMark.argb(),
         this.colourCleared.argb(),
         this.colourCompleted.argb(),
         this.colourFailed.argb(),
         this.colourDoor.argb(),
         this.colourWitherDoor.argb(),
         this.colourBloodDoor.argb(),
         this.colourEntranceDoor.argb(),
         this.colourNormal.argb(),
         this.colourPuzzle.argb(),
         this.colourTrap.argb(),
         this.colourFairy.argb(),
         this.colourBlood.argb(),
         this.colourEntrance.argb(),
         this.colourChampion.argb(),
         this.colourRare.argb(),
         this.colourUnopened.argb()
      );
   }

   private MapDraw$Check mark() {
      String var1 = this.completionMark.get();

      return switch (var1) {
         case "Dot" -> MapDraw$Check.DOT;
         case "Border" -> MapDraw$Check.BORDER;
         case "Fill" -> MapDraw$Check.FILL;
         case "None" -> MapDraw$Check.NONE;
         case "Tick" -> MapDraw$Check.TICK;
         default -> MapDraw$Check.NAME;
      };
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
   @Override
   protected void drawLocal(float[] outSize) {
      if (DungeonLayout.inDungeon() && DungeonLayout.ready() && !this.hiddenForBoss) {
         MapDraw$Style style = this.style();
         float[] map = MapDraw.size(style);
         float pad = (float)this.padding.get();
         float width = map[0] + pad * 2.0F;
         float height = map[1] + pad * 2.0F;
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

            MapDraw.drawUnder(pad, pad, style);
            this.lastHits = SkijaRenderer.retained(
               "dungeon-map", List.of(DungeonLayout.revision(), style, width, height, pad), width, height, () -> MapDraw.drawRooms(pad, pad, style)
            );
            MapDraw.drawOver(pad, pad, style);
         } finally {
            SkijaRenderer.popScissor();
         }

         if (this.border.get()) {
            SkijaRenderer.hollowRect(0.0F, 0.0F, width, height, 1.0F, this.borderColour.argb(), radius);
         }
      } else {
         this.lastHits = List.of();
         if (Minecraft.getInstance().screen instanceof HudEditorScreen) {
            this.placeholder(outSize);
         } else {
            outSize[0] = 0.0F;
            outSize[1] = 0.0F;
         }
      }
   }

   private void placeholder(float[] outSize) {
      float pad = (float)this.padding.get();
      float pitch = (float)this.roomSize.get() + (float)this.roomGap.get();
      float width = pitch * 5.0F - (float)this.roomGap.get() + pad * 2.0F;
      float height = pitch * 4.0F - (float)this.roomGap.get() + pad * 2.0F;
      outSize[0] = width;
      outSize[1] = height;
      float radius = (float)this.panelRadius.get();
      SkijaRenderer.rect(0.0F, 0.0F, width, height, this.background.argb(), radius);
      SkijaRenderer.hollowRect(0.0F, 0.0F, width, height, 1.0F, this.borderColour.argb(), radius);
      String label = "Dungeon Map";
      SkijaRenderer.text(label, (width - SkijaRenderer.textWidth(label, 7.0F)) * 0.5F, height * 0.5F, 7.0F, this.colourText.argb());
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
