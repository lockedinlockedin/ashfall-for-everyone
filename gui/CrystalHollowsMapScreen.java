package com.notmeower.client.gui;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.hollows.Hollows;
import com.notmeower.client.impl.modules.render.CrystalHollowsMapModule;
import com.notmeower.client.impl.modules.render.worldscanner.StructureFinderModule;
import com.notmeower.client.render.bindings.SkijaRenderer;
import com.notmeower.client.render.bindings.SkijaScreen;
import com.notmeower.client.render.hollows.HollowsDraw;
import com.notmeower.client.render.hollows.HollowsDraw.Hit;
import com.notmeower.client.render.hollows.HollowsDraw.Style;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;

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
public class CrystalHollowsMapScreen extends SkijaScreen {
   private static final float FILL = 0.86F;
   private static final float FOOTER = 42.0F;
   private static final float CARD_PAD = 6.0F;
   private List<Hit> hits = List.of();
   private float originX;
   private float originY;
   private float zoom = 1.0F;

   public CrystalHollowsMapScreen() {
      super("Crystal Hollows Map");
   }

   @Override
   public void renderSkija(double mouseX, double mouseY, float delta) {
      SkijaRenderer.rect(0.0F, 0.0F, this.width, this.height, -1945827829);
      CrystalHollowsMapModule module = CrystalHollowsMapModule.I;
      if (module == null) {
         this.centred("The Crystal Hollows Map module is not loaded.", 9.0F);
      } else {
         Style style = module.style();
         float span = HollowsDraw.span(style);
         if (span <= 0.0F) {
            this.centred("Nothing to draw at this size.", 9.0F);
         } else {
            float room = Math.max(1.0F, this.height - 42.0F);
            this.zoom = Math.min(this.width * 0.86F / span, room * 0.86F / span);
            this.originX = (this.width - span * this.zoom) * 0.5F;
            this.originY = (room - span * this.zoom) * 0.5F;
            SkijaRenderer.save();
            SkijaRenderer.translate(this.originX, this.originY);
            SkijaRenderer.scale(this.zoom, this.zoom);
            this.hits = HollowsDraw.draw(0.0F, 0.0F, style);
            SkijaRenderer.restore();
            Hit under = this.hitAt(mouseX, mouseY);
            if (under != null) {
               this.highlight(under, style);
               this.card(under, mouseX, mouseY);
            }

            String hint = under != null && under.at() != null
               ? "Click to copy its coordinates  ·  ESC to close"
               : "Hover a quadrant or a landmark  ·  ESC to close";
            SkijaRenderer.text(hint, (this.width - SkijaRenderer.textWidth(hint, 8.0F)) * 0.5F, this.height - 30.0F, 8.0F, -1325400065);
            String landmarks = StructureFinderModule.scanning()
               ? StructureFinderModule.landmarks().size() + " landmarks found"
               : "Structure Finder is off, so no landmarks";
            SkijaRenderer.text(landmarks, (this.width - SkijaRenderer.textWidth(landmarks, 7.0F)) * 0.5F, this.height - 19.0F, 7.0F, -2130706433);
            String crystals = Hollows.crystalsKnown()
               ? "crystal states from the tab list"
               : "crystals unknown, turn on SkyBlock Menu > Settings > Personal > User Interface > Player List Info";
            SkijaRenderer.text(crystals, (this.width - SkijaRenderer.textWidth(crystals, 7.0F)) * 0.5F, this.height - 9.0F, 7.0F, 1895825407);
         }
      }
   }

   private void centred(String message, float size) {
      SkijaRenderer.text(message, (this.width - SkijaRenderer.textWidth(message, size)) * 0.5F, this.height * 0.5F, size, -1);
   }

   private Hit hitAt(double mouseX, double mouseY) {
      if (this.zoom <= 0.0F) {
         return null;
      } else {
         double localX = (mouseX - this.originX) / this.zoom;
         double localY = (mouseY - this.originY) / this.zoom;

         for (Hit hit : this.hits) {
            if (hit.contains(localX, localY)) {
               return hit;
            }
         }

         return null;
      }
   }

   private void highlight(Hit hit, Style style) {
      SkijaRenderer.save();
      SkijaRenderer.translate(this.originX, this.originY);
      SkijaRenderer.scale(this.zoom, this.zoom);
      SkijaRenderer.hollowRect(
         hit.x() - 1.0F, hit.y() - 1.0F, hit.width() + 2.0F, hit.height() + 2.0F, Math.max(1.0F, style.quadrant() * 0.02F), -1862270977, style.radius()
      );
      SkijaRenderer.restore();
   }

   private void card(Hit hit, double mouseX, double mouseY) {
      float titleWidth = SkijaRenderer.textWidth(hit.title(), 9.0F);
      float detailWidth = SkijaRenderer.textWidth(hit.detail(), 7.5F);
      float boxWidth = Math.max(titleWidth, detailWidth) + 12.0F;
      float boxHeight = 30.5F;
      float boxX = Math.min((float)mouseX + 12.0F, this.width - boxWidth - 4.0F);
      float boxY = Math.min((float)mouseY + 12.0F, this.height - boxHeight - 4.0F);
      SkijaRenderer.borderShadow(boxX, boxY, boxWidth, boxHeight, 6.0F, 1.0F, 5.0F, 2097152000);
      SkijaRenderer.rect(boxX, boxY, boxWidth, boxHeight, -401600492, 5.0F);
      SkijaRenderer.hollowRect(boxX, boxY, boxWidth, boxHeight, 1.0F, 822083583, 5.0F);
      float titleTop = boxY + 6.0F;
      float detailTop = titleTop + 9.0F + 2.0F;
      SkijaRenderer.text(hit.title(), boxX + (boxWidth - titleWidth) * 0.5F, titleTop, 9.0F, -1);
      SkijaRenderer.text(hit.detail(), boxX + (boxWidth - detailWidth) * 0.5F, detailTop, 7.5F, -1593835521);
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      if (event.button() != 0) {
         return false;
      } else {
         Hit hit = this.hitAt(event.x(), event.y());
         if (hit != null && hit.at() != null) {
            BlockPos at = hit.at();
            String coords = at.getX() + " " + at.getY() + " " + at.getZ();
            Minecraft.getInstance().keyboardHandler.setClipboard(coords);
            Chat.send("Copied " + hit.title() + ": " + coords);
            return true;
         } else {
            return false;
         }
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 256) {
         Minecraft.getInstance().setScreen(null);
         return true;
      } else {
         return super.keyPressed(event);
      }
   }
}
