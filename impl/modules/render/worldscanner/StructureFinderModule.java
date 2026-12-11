package com.notmeower.client.impl.modules.render.worldscanner;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.RgbSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Screens;
import com.notmeower.client.impl.events.WorldOverlayEvent;
import com.notmeower.client.impl.modules.render.worldscanner.Finds.Found;
import com.notmeower.client.impl.modules.render.worldscanner.Finds.Grotto;
import com.notmeower.client.impl.modules.render.worldscanner.StructureFinderModule.Landmark;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.threed.WorldRender;
import com.notmeower.client.render.threed.WorldRender$Bounds;
import com.notmeower.client.render.threed.WorldRender$View;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class StructureFinderModule extends Module implements StructureScanner$Listener {
   private static final double LABEL_LIFT = 1.4;
   private static final float CARD_LIFT = 2.0F;
   private static final float CARD_PAD = 1.0F;
   private static final float CARD_GAP = 0.5F;
   private static final float CARD_FACE_RATIO = 1.35F;
   private static final int CARD_PLATE = -1609428456;
   private static final int CARD_EDGE = -1080386910;
   private static final float CARD_EDGE_WIDTH = 0.6F;
   public static StructureFinderModule I;
   private final ModeSetting style = this.register(
      new ModeSetting("Style", "Both", "Outline", "Filled", "Both").describe("Outline draws the edges, Filled shades the volume, Both draws each.")
   );
   private final NumberSetting thickness = this.register(new NumberSetting("Thickness", 2.0, 0.5, 5.0, 0.5).describe("How thick the outline is."));
   private final NumberSetting fill = this.register(new NumberSetting("Fill", 0.25, 0.0, 1.0, 0.05).describe("How strong the shading is."));
   private final BooleanSetting tracers = this.register(new BooleanSetting("Tracers", false).describe("Draws a line from you to each structure."));
   private final BooleanSetting names = this.register(new BooleanSetting("Names", true).describe("Shows each structure's name on it."));
   private final NumberSetting nameSize = this.register(new NumberSetting("Name Size", 12.0, 6.0, 24.0, 1.0).describe("How large those names are."));
   private final BooleanSetting heads = this.register(new BooleanSetting("Heads", true).describe("Shows the head of whoever is at a structure, under its box."));
   private final NumberSetting cardSize = this.register(
      new NumberSetting("Card Size", 5.0, 4.0, 20.0, 0.5).describe("How large each structure's name and face are drawn.")
   );
   private final BooleanSetting grottoSize = this.register(
      new BooleanSetting("Grotto Size", true).describe("Shows how many glass blocks a grotto has. More glass means a bigger grotto.")
   );
   private final BooleanSetting announce = this.register(new BooleanSetting("Announce", true).describe("Says in chat when a structure is found."));
   private final BooleanSetting nucleusCrystals = new BooleanSetting("Nucleus Crystals", true);
   private final Map<StructureGroup, BooleanSetting> shown = new EnumMap(StructureGroup.class);
   private final Map<StructureGroup, RgbSetting> colours = new EnumMap(StructureGroup.class);

   public StructureFinderModule() {
      super("Structure Finder", "Finds and shows structures in the crystal hollows", Category.MINING, -1);
      I = this;
      boolean nucleusRegistered = false;

      for (StructureGroup group : StructureGroup.values()) {
         if (group.nucleus() && !nucleusRegistered) {
            this.register(this.nucleusCrystals);
            nucleusRegistered = true;
         }

         BooleanSetting toggle = this.register(new BooleanSetting(group.displayName(), true));
         RgbSetting colour = this.register(new RgbSetting(group.displayName() + " Colour", group.colour()));
         colour.label("Colour");
         if (group.nucleus()) {
            toggle.label(group.shortName()).visibleWhen(this.nucleusCrystals::get).revealedBy(this.nucleusCrystals);
            colour.visibleWhen(() -> this.nucleusCrystals.get() && toggle.get()).revealedBy(toggle);
         } else {
            colour.visibleWhen(toggle::get).revealedBy(toggle);
         }

         this.shown.put(group, toggle);
         this.colours.put(group, colour);
      }

      this.fill.visibleWhen(() -> !this.style.is("Outline"));
      this.thickness.visibleWhen(() -> !this.style.is("Filled"));
      this.nameSize.visibleWhen(this.names::get).revealedBy(this.names);
      this.cardSize.visibleWhen(() -> this.names.get() || this.heads.get());
   }

   @Override
   protected void onEnable() {
      StructureScanner.listen(this);
      StructureScanner.arm(this);
   }

   @Override
   protected void onDisable() {
      StructureScanner.disarm(this);
      StructureScanner.unlisten(this);
   }

   @Override
   public void structureFound(Structure structure, int x, int y, int z) {
      if (this.visible(structure.group())) {
         this.say(structure.displayName() + " found at " + x + ", " + y + ", " + z);
      }
   }

   @Override
   public void grottoFound(BlockPos at, int blocks) {
      if (this.visible(StructureGroup.FAIRY_GROTTO)) {
         this.say("Fairy Grotto found at " + at.getX() + ", " + at.getY() + ", " + at.getZ());
      }
   }

   private void say(String message) {
      if (this.announce.get()) {
         Minecraft.getInstance().execute(() -> Chat.send(message));
      }
   }

   private boolean visible(StructureGroup group) {
      return (!group.nucleus() || this.nucleusCrystals.get()) && ((BooleanSetting)this.shown.get(group)).get();
   }

   private int colour(StructureGroup group) {
      return ((RgbSetting)this.colours.get(group)).argb();
   }

   public static boolean scanning() {
      return I != null && I.isEnabled();
   }

   public static List<Landmark> landmarks() {
      StructureFinderModule module = I;
      if (module != null && module.isEnabled()) {
         List<Landmark> out = new ArrayList();

         for (Found found : StructureScanner.structures()) {
            if (module.visible(found.structure().group())) {
               out.add(new Landmark(found.structure().displayName(), found.at(), module.colour(found.structure().group()), 0));
            }
         }

         if (module.visible(StructureGroup.FAIRY_GROTTO)) {
            int colour = module.colour(StructureGroup.FAIRY_GROTTO);

            for (Grotto grotto : StructureScanner.grottos()) {
               out.add(new Landmark("Fairy Grotto", grotto.at(), colour, grotto.blocks()));
            }
         }

         return out;
      } else {
         return List.of();
      }
   }

   private void card(WorldRender$Bounds bounds, String name, Structure face, int colour) {
      boolean withName = this.names.get();
      boolean withHead = this.heads.get() && face != null;
      if (withName || withHead) {
         float text = (float)this.cardSize.get();
         float head = withHead ? text * 1.35F : 0.0F;
         float nameWidth = withName ? SkijaRenderer.textWidth(name, text) : 0.0F;
         float row = nameWidth + (withName && withHead ? 1.0F : 0.0F) + head;
         float height = Math.max(withName ? text : 0.0F, head) + 2.0F;
         float width = row + 2.0F;
         float left = bounds.centerX() - width / 2.0F;
         float top = bounds.maxY() + 2.0F;
         SkijaRenderer.rect(left, top, width, height, -1609428456);
         border(left, top, width, height);
         float x = bounds.centerX() - row / 2.0F;
         if (withName) {
            SkijaRenderer.text(name, x, top + (height - text) / 2.0F, text, colour);
            x += nameWidth + 1.0F;
         }

         if (withHead) {
            StructureHead.draw(face, x + head / 2.0F, top + (height - head) / 2.0F, head);
         }
      }
   }

   private static void border(float left, float top, float width, float height) {
      float right = left + width;
      float bottom = top + height;
      SkijaRenderer.polyline(new float[]{left, top, right, top, right, bottom, left, bottom}, 0.6F, -1080386910, true);
   }

   @EventHandler
   private void onRender(WorldOverlayEvent event) {
      if (Screens.worldOverlaysVisible() && !Minecraft.getInstance().options.hideGui && LocationUtils.isCurrentArea(Island.CRYSTAL_HOLLOWS)) {
         WorldRender$View view = WorldRender.camera();
         if (view != null) {
            float edges = this.style.is("Filled") ? 0.0F : (float)this.thickness.get();
            float faces = this.style.is("Outline") ? 0.0F : (float)this.fill.get();
            float size = (float)this.nameSize.get();

            for (Found found : StructureScanner.structures()) {
               if (this.visible(found.structure().group())) {
                  int colour = this.colour(found.structure().group());
                  Vec3 centre = found.at().getCenter();
                  WorldRender$Bounds bounds = WorldRender.box(view, new AABB(found.at()), colour, edges, faces);
                  if (this.tracers.get()) {
                     WorldRender.tracer(view, centre, colour, edges > 0.0F ? edges : 2.0F);
                  }

                  if (bounds != null) {
                     this.card(bounds, found.structure().displayName(), found.structure(), colour);
                  }
               }
            }

            if (this.visible(StructureGroup.FAIRY_GROTTO)) {
               int colourx = this.colour(StructureGroup.FAIRY_GROTTO);

               for (Grotto grotto : StructureScanner.grottos()) {
                  Vec3 centrex = grotto.at().getCenter();
                  WorldRender.box(view, new AABB(grotto.at()), colourx, edges, faces);
                  if (this.tracers.get()) {
                     WorldRender.tracer(view, centrex, colourx, edges > 0.0F ? edges : 2.0F);
                  }

                  if (this.names.get()) {
                     WorldRender.label(view, "Fairy Grotto", centrex.add(0.0, 1.4, 0.0), size, colourx);
                  }

                  if (this.grottoSize.get()) {
                     WorldRender.label(view, grotto.blocks() + " blocks", centrex, size, colourx);
                  }
               }
            }
         }
      }
   }
}
