package com.notmeower.client.impl.modules.settings;

import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;

public class PracticeRoomModule extends Module {
   public static PracticeRoomModule I;
   public NumberSetting speed = this.register(
      new NumberSetting("Speed", 500.0, 1.0, 700.0, 1.0).describe("Your Speed stat in practice rooms. 100 is normal walking speed.")
   );
   public NumberSetting pickupRange = this.register(
      new NumberSetting("Item Pickup Range", 3.0, 1.0, 10.0, 0.5, "b").describe("How far away you pick up items, like the Magnetic Talisman.")
   );
   public BooleanSetting fly = this.register(new BooleanSetting("Fly", false).describe("Lets you fly in practice rooms. Also toggled with /fly."));
   public NumberSetting etherwarpRange = this.register(
      new NumberSetting("Etherwarp Range", 61.0, 57.0, 61.0, 1.0, "b")
         .describe("How far the Aspect of the Void etherwarps. 61 is with Tuned Transmission maxed.")
   );
   public NumberSetting transmission = this.register(
      new NumberSetting("Instant Transmission", 12.0, 8.0, 12.0, 1.0, "b").describe("How far the Aspect of the Void teleports without sneaking.")
   );
   public BooleanSetting batsMove = this.register(
      new BooleanSetting("Bats Fly Around", true).describe("Secret bats flutter about as they do in a dungeon. Off holds them still.")
   );
   public NumberSetting breakerCharges = this.register(
      new NumberSetting("Breaker Charges", 20.0, 1.0, 100.0, 1.0).describe("How many blocks the Dungeonbreaker can have broken at once.")
   );
   public NumberSetting breakerRecharge = this.register(
      new NumberSetting("Breaker Recharge", 2.0, 0.5, 20.0, 0.5, "/s").describe("Dungeonbreaker charges gained back each second.")
   );
   public NumberSetting breakerRespawn = this.register(
      new NumberSetting("Block Respawn", 10.0, 1.0, 120.0, 1.0, "s").describe("How long a block broken with the Dungeonbreaker stays gone.")
   );
   public NumberSetting simulatedPing = this.register(
      new NumberSetting("Simulated Ping", 0.0, 0.0, 500.0, 1.0, "ms")
         .describe("Adds this much ping in singleplayer, so practice plays like a real server. 0 is off. Also set with /ping.")
   );

   public PracticeRoomModule() {
      super("Practice Rooms", "How the Dungeon Rooms practice worlds play", Category.SETTINGS, -1, false, true);
      I = this;
   }

   public static int simulatedPingMs() {
      return I == null ? 0 : (int)Math.round(I.simulatedPing.get());
   }

   public static double speedStat() {
      return I == null ? 500.0 : I.speed.get();
   }

   public static boolean flying() {
      return I != null && I.fly.get();
   }
}
