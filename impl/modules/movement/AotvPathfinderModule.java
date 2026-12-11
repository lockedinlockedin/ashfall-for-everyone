package com.notmeower.client.impl.modules.movement;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.ModeSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.etherpath.transmit.TransmitTrips;
import com.notmeower.client.etherpath.transmit.TransmitTrips.Mode;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;

public class AotvPathfinderModule extends Module {
   public static AotvPathfinderModule I;
   private static final String BLATANT = "Blatant";
   private static final String LEGIT = "Legit";
   private final ModeSetting mode = this.register(
      new ModeSetting("Mode", "Blatant", "Blatant", "Legit")
         .describe(
            "Blatant teleports a hop every tick without moving your view. Legit turns your view onto each hop and right clicks the way you would, one hop at a time."
         )
   );
   private final NumberSetting within = this.register(
      new NumberSetting("Arrive Within", 1.0, 0.5, 5.0, 0.5, "b").describe("How close to the spot counts as there.")
   );
   private final BooleanSetting showPath = this.register(new BooleanSetting("Show Path", true).describe("Draws the hops it is about to make."));
   private final BooleanSetting breakMelon = this.register(
      new BooleanSetting("Break Melon", false).describe("Once .aotv gets you there, breaks the melon nearest the spot with an axe from your inventory.")
   );

   public AotvPathfinderModule() {
      super("AOTV Pathfinder", "Teleports anywhere with the Aspect of the Void, .aotv (coords)", Category.MOVEMENT, -1);
      I = this;
   }

   public boolean showPath() {
      return this.showPath.get();
   }

   public boolean breakMelon() {
      return this.breakMelon.get();
   }

   public Mode mode() {
      return "Legit".equals(this.mode.get()) ? Mode.LEGIT : Mode.BLATANT;
   }

   public static String go(BlockPos target, Consumer<String> done) {
      return go(target, false, done);
   }

   public static String go(BlockPos target, boolean atDeathTickEnd, Consumer<String> done) {
      AotvPathfinderModule settings = I;
      return go(target, atDeathTickEnd, settings == null ? 1.0 : settings.within.get(), done);
   }

   public static String go(BlockPos target, boolean atDeathTickEnd, double near, Consumer<String> done) {
      AotvPathfinderModule settings = I;
      Mode how = settings == null ? Mode.BLATANT : settings.mode();
      return TransmitTrips.start(target, how, near, atDeathTickEnd, done);
   }

   @Override
   protected void onDisable() {
      if (TransmitTrips.running()) {
         TransmitTrips.stop();
      }

      MelonBreak.cancel();
   }
}
