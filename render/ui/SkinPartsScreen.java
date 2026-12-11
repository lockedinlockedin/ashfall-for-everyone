package com.notmeower.client.render.ui;

import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.impl.modules.settings.ScreensModule;
import com.notmeower.client.render.ui.menu.ListLayout;
import com.notmeower.client.render.ui.menu.ListScreen;
import com.notmeower.client.render.ui.menu.OptionRow;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.world.entity.player.PlayerModelPart;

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
public final class SkinPartsScreen extends ListScreen {
   private static final PlayerModelPart[] PARTS = PlayerModelPart.values();

   public SkinPartsScreen(Screen parent) {
      super("Skin customisation", parent);
   }

   @Override
   protected String heading() {
      return "Skin";
   }

   @Override
   protected float rowHeight() {
      return 62.0F;
   }

   @Override
   protected int rowCount() {
      return PARTS.length;
   }

   @Override
   protected String emptyMessage() {
      return "";
   }

   @Override
   protected boolean selectable() {
      return false;
   }

   @Override
   protected void drawRow(ListLayout layout, int index, float x, float y, float width, float height, boolean hovered, boolean isSelected) {
      PlayerModelPart part = PARTS[index];
      boolean on = Minecraft.getInstance().options.isModelPartEnabled(part);
      OptionRow.plate(layout, x, y, width, height, hovered);
      OptionRow.label(layout, MenuPalette.plain(part.getName().getString()), x, y, width, height, 40.0F * layout.unit());
      OptionRow.drawSwitch(layout, OptionRow.controlX(layout, x, width, 40.0F), y + height * 0.5F, on);
   }

   @Override
   protected void onRowPressed(int index, boolean doubleClick, double mouseX, double mouseY) {
      this.onActivate(index);
   }

   @Override
   protected void onActivate(int index) {
      if (index >= 0 && index < PARTS.length) {
         Options options = Minecraft.getInstance().options;
         PlayerModelPart part = PARTS[index];
         options.setModelPart(part, !options.isModelPartEnabled(part));
         options.save();
      }
   }

   @Override
   protected Screen vanillaFallback() {
      return new SkinCustomizationScreen(this.parent, Minecraft.getInstance().options);
   }

   @Override
   protected BooleanSetting vanillaToggle() {
      return ScreensModule.I == null ? null : ScreensModule.I.skin;
   }
}
