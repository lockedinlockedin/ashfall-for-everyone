package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.HudElementModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.api.DungeonPhase;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.dungeon.api.PhaseTracker$Start;
import com.notmeower.client.impl.modules.dungeons.TrueSplitsModule.Split;
import com.notmeower.client.impl.utils.AssetPack;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.render.bindings.SkijaFont;
import com.notmeower.client.render.bindings.SkijaRenderer;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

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
public class TrueSplitsModule extends HudElementModule {
   private static final int SEPARATOR = -11141121;
   private static final int REAL_TIME = -11141291;
   private static final int PAREN = -11184811;
   private static final int TICK_TIME = -5592406;
   private static final int BOSS_ENTRY = -5242889;
   private static final String BOSS_ENTRY_NAME = "Boss Entry";
   private static final String ARROW = " ➜ ";
   private static final String SPACES = "   ";
   private static final double TICKS_PER_SECOND = 20.0;
   private static SkijaFont roboto;
   private static SkijaFont odin;
   private final NumberSetting fontSize = this.register(new NumberSetting("Font Size", 22.0, 10.0, 40.0, 1.0).describe("How large the split times are drawn."));
   private final ModeSetting font = this.register(
      new ModeSetting("Font", "Custom", "Custom", "Default").describe("Custom uses the client's own typeface, Default uses Minecraft's.")
   );
   private final ModeSetting separator = this.register(new ModeSetting("Separator", "Arrow", "Arrow", "Space").describe("What sits between two split times."));
   private final BooleanSetting alignSplits = this.register(new BooleanSetting("Align Splits", true).describe("Lines the times up in a column."));
   private final ModeSetting timeFormat = this.register(
      new ModeSetting("Time Format", "Seconds", "Seconds", "Rounded").describe("Seconds shows the fraction, Rounded shows whole seconds.")
   );

   public TrueSplitsModule() {
      super("True Splits", "Shows accurate tick splits for dungeons", Category.DUNGEONS, -1, 6, 120);
   }

   @Override
   protected void drawLocal(float[] outSize) {
      outSize[0] = 0.0F;
      outSize[1] = 0.0F;
      if (LocationUtils.isCurrentArea(Island.DUNGEON) && LocationUtils.isFloor(7) && PhaseTracker.current() != DungeonPhase.NONE) {
         List<Split> splits = this.splits();
         if (!splits.isEmpty()) {
            float size = (float)this.fontSize.get();
            SkijaFont face = this.face();
            String sep = this.separator.get().equals("Space") ? "   " : " ➜ ";
            float nameColumn = 0.0F;
            float realColumn = 0.0F;
            if (this.alignSplits.get()) {
               for (Split split : splits) {
                  nameColumn = Math.max(nameColumn, SkijaRenderer.textWidthFace(split.name(), size, face));
                  realColumn = Math.max(realColumn, SkijaRenderer.textWidthFace(this.formatTime(split.realSeconds()), size, face));
               }
            }

            float lineHeight = size * 1.2F;
            float widest = 0.0F;
            float y = 0.0F;

            for (Split split : splits) {
               widest = Math.max(widest, this.drawSplit(split, face, size, sep, nameColumn, realColumn, y));
               y += lineHeight;
            }

            outSize[0] = widest;
            outSize[1] = y;
         }
      }
   }

   private float drawSplit(Split split, SkijaFont face, float size, String sep, float nameColumn, float realColumn, float y) {
      String realTime = this.formatTime(split.realSeconds());
      String tickTime = this.formatTime(split.tickSeconds());
      float nameWidth = SkijaRenderer.textWidthFace(split.name(), size, face);
      float sepWidth = SkijaRenderer.textWidthFace(sep, size, face);
      float realWidth = SkijaRenderer.textWidthFace(realTime, size, face);
      float spaceWidth = SkijaRenderer.textWidthFace(" ", size, face);
      float openWidth = SkijaRenderer.textWidthFace("(", size, face);
      float tickWidth = SkijaRenderer.textWidthFace(tickTime, size, face);
      float x = 0.0F;
      SkijaRenderer.textFace(split.name(), x, y, size, split.argb(), face);
      x += nameColumn > 0.0F ? nameColumn : nameWidth;
      SkijaRenderer.textFace(sep, x, y, size, -11141121, face);
      x += sepWidth;
      SkijaRenderer.textFace(realTime, x, y, size, -11141291, face);
      x += (realColumn > 0.0F ? realColumn : realWidth) + spaceWidth;
      SkijaRenderer.textFace("(", x, y, size, -11184811, face);
      x += openWidth;
      SkijaRenderer.textFace(tickTime, x, y, size, -5592406, face);
      x += tickWidth;
      SkijaRenderer.textFace(")", x, y, size, -11184811, face);
      return x + SkijaRenderer.textWidthFace(")", size, face);
   }

   List<Split> splits() {
      List<DungeonPhase> entered = new ArrayList();

      for (DungeonPhase phase : DungeonPhase.values()) {
         if (phase != DungeonPhase.NONE && phase != DungeonPhase.END && PhaseTracker.startOf(phase).entered()) {
            entered.add(phase);
         }
      }

      entered.sort((left, right) -> Long.compare(PhaseTracker.startOf(left).millis(), PhaseTracker.startOf(right).millis()));
      long nowMillis = System.currentTimeMillis();
      int nowTicks = PhaseTracker.ticks();
      PhaseTracker$Start end = PhaseTracker.startOf(DungeonPhase.END);
      if (end.entered()) {
         nowMillis = end.millis();
         nowTicks = end.ticks();
      }

      List<Split> out = new ArrayList();

      for (int i = 0; i < entered.size(); i++) {
         DungeonPhase phasex = (DungeonPhase)entered.get(i);
         PhaseTracker$Start start = PhaseTracker.startOf(phasex);
         if (phasex == DungeonPhase.MAXOR) {
            PhaseTracker$Start clear = PhaseTracker.startOf(DungeonPhase.CLEAR);
            if (clear.entered()) {
               out.add(new Split("Boss Entry", -5242889, (start.millis() - clear.millis()) / 1000.0, (start.ticks() - clear.ticks()) / 20.0));
            }
         }

         long untilMillis = nowMillis;
         int untilTicks = nowTicks;
         if (i + 1 < entered.size()) {
            PhaseTracker$Start next = PhaseTracker.startOf((DungeonPhase)entered.get(i + 1));
            untilMillis = next.millis();
            untilTicks = next.ticks();
         }

         out.add(new Split(phasex.label(), phasex.argb(), (untilMillis - start.millis()) / 1000.0, (untilTicks - start.ticks()) / 20.0));
      }

      return out;
   }

   String formatTime(double seconds) {
      if (this.timeFormat.get().equals("Rounded") && seconds >= 60.0) {
         int minutes = (int)seconds / 60;
         return minutes + "m " + hundredths(seconds % 60.0) + "s";
      } else {
         return hundredths(seconds) + "s";
      }
   }

   static String hundredths(double seconds) {
      long millis = Math.round(seconds * 1000.0);
      long centis = (millis + 5L) / 10L;
      long whole = centis / 100L;
      int fraction = (int)(centis % 100L);
      StringBuilder out = new StringBuilder(8).append(whole).append('.');
      if (fraction < 10) {
         out.append('0');
      }

      return out.append(fraction).toString();
   }

   private SkijaFont face() {
      if (this.font.get().equals("Default")) {
         if (odin == null) {
            odin = load("assets/ashfall/font/odin.ttf", "Odin");
         }

         return odin;
      } else {
         if (roboto == null) {
            roboto = load("assets/ashfall/font/roboto-medium.ttf", "Roboto Medium");
         }

         return roboto;
      }
   }

   private static SkijaFont load(String path, String name) {
      try {
         InputStream stream = AssetPack.open(path);

         SkijaFont var8;
         label48: {
            try {
               if (stream == null) {
                  Logger.error("splits font missing, falling back to regular, path=" + path);
                  var8 = SkijaRenderer.defaultFont;
                  break label48;
               }

               var8 = new SkijaFont(name, stream);
            } catch (Throwable var6) {
               if (stream != null) {
                  try {
                     stream.close();
                  } catch (Throwable var5) {
                     var6.addSuppressed(var5);
                  }
               }

               throw var6;
            }

            if (stream != null) {
               stream.close();
            }

            return var8;
         }

         if (stream != null) {
            stream.close();
         }

         return var8;
      } catch (Exception var7) {
         Logger.error("splits font could not be read, falling back to regular: " + var7);
         return SkijaRenderer.defaultFont;
      }
   }
}
