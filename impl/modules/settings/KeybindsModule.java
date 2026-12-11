package com.notmeower.client.impl.modules.settings;

import com.notmeower.client.AshFallClient;
import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.modules.HudPlate;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.KeybindSetting;
import com.notmeower.client.impl.events.PostProcessingEvent;
import com.notmeower.client.render.bindings.SkijaRenderer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;

public class KeybindsModule extends HudElementModule {
   private static final float FONT_SIZE = 8.5F;
   private static final float PAD_X = 6.0F;
   private static final float PAD_Y = 3.0F;
   private static final float ROW_H = 14.5F;
   private static final float GAP = 14.0F;
   private static final float CHIP_PAD = 3.0F;
   private static final int AMOLED_GLASS = -1946157056;
   private static final int NAME_ON = -1;
   private static final int NAME_OFF = -7697782;
   private static final int HEADER = -5197648;
   private static final int KEY = -1644826;
   private static final int CHIP = 536870911;
   private static final int DIVIDER = 654311423;
   private final HudPlate plate = new HudPlate(this, -1946157056);
   private BooleanSetting showUnbound = this.register(new BooleanSetting("Show Unbound", false).describe("Also lists modules with no key on them."));
   private BooleanSetting showHeader = this.register(new BooleanSetting("Show Header", true).describe("Shows the list's title."));

   public KeybindsModule() {
      super("Keybinds", "Your bound keys, on screen", Category.SETTINGS, -1, 3, 120);
   }

   @Override
   protected void drawLocal(float[] outSize) {
      outSize[0] = 0.0F;
      outSize[1] = 0.0F;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         List<Module> rows = new ArrayList();

         for (Module m : AshFallClient.modules.getModules()) {
            if (m.hasKeybind() || this.showUnbound.get()) {
               rows.add(m);
            }
         }

         if (!rows.isEmpty()) {
            rows.sort(Comparator.comparing(Module::getName));
            float widest = 0.0F;

            for (Module mx : rows) {
               float w = SkijaRenderer.textWidth(mx.getName(), 8.5F) + SkijaRenderer.textWidth(KeybindSetting.label(mx.getKey()), 8.5F) + 6.0F + 14.0F;
               widest = Math.max(widest, w);
            }

            if (this.showHeader.get()) {
               widest = Math.max(widest, SkijaRenderer.textWidth("KEYBINDS", 8.5F) + 14.0F);
            }

            float boxW = widest + 12.0F;
            float headerH = this.showHeader.get() ? 14.5F : 0.0F;
            float boxH = headerH + rows.size() * 14.5F + 3.0F;
            outSize[0] = boxW;
            outSize[1] = boxH;
            this.plate.draw(boxW, boxH);
            if (this.showHeader.get()) {
               SkijaRenderer.text("KEYBINDS", 6.0F, 3.0F, 8.5F, -5197648);
               SkijaRenderer.rect(6.0F, headerH - 0.5F, boxW - 12.0F, 0.5F, 654311423);
            }

            float rowY = headerH + 1.5F;

            for (Module mx : rows) {
               String key = KeybindSetting.label(mx.getKey());
               float keyW = SkijaRenderer.textWidth(key, 8.5F);
               float keyX = boxW - 6.0F - 3.0F - keyW;
               SkijaRenderer.text(mx.getName(), 6.0F, rowY + 3.0F, 8.5F, mx.isEnabled() ? -1 : -7697782);
               if (mx.hasKeybind()) {
                  SkijaRenderer.rect(keyX - 3.0F, rowY + 1.5F, keyW + 6.0F, 11.5F, 536870911, 2.0F);
               }

               SkijaRenderer.text(key, keyX, rowY + 3.0F, 8.5F, mx.hasKeybind() ? -1644826 : -7697782);
               rowY += 14.5F;
            }
         }
      }
   }

   @EventHandler
   private void onPostProcessing(PostProcessingEvent event) {
      this.plate.onPostProcessing(event);
   }
}
