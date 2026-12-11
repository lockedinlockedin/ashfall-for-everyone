package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.gui.HudEditorScreen;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import net.minecraft.client.Minecraft;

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
public class P3SolversModule extends HudElementModule {
   private static final int CENTRED = -10;
   private float drawnWidth;
   public static P3SolversModule I;
   public final AutoTerminal terminals = this.attach(new AutoTerminal());
   public final SimonSays simonSays = this.attach(new SimonSays());
   public final ArrowAlign arrowAlign = this.attach(new ArrowAlign());
   public final SharpShooter sharpShooter = this.attach(new SharpShooter());

   public P3SolversModule() {
      super(
         "P3 Solvers", "Auto terminals and P3 device solvers", Category.DUNGEONS, -1, -10, -10, "Auto Terminal", "Simon Says", "Arrow Align", "Sharp Shooter"
      );
      I = this;
   }

   @Override
   protected void drawLocal(float[] outSize) {
      this.simonSays.drawPopup(outSize, Minecraft.getInstance().screen instanceof HudEditorScreen);
      this.drawnWidth = outSize[0] * this.scaleFactor();
   }

   private boolean centred() {
      return this.posX.get() == -10.0 && this.posY.get() == -10.0;
   }

   @Override
   public float x() {
      return this.centred() ? Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2.0F - this.drawnWidth / 2.0F : super.x();
   }

   @Override
   public float y() {
      return this.centred() ? Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2.0F - 40.0F : super.y();
   }
}
