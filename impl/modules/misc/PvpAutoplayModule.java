package com.notmeower.client.impl.modules.misc;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Chat;
import com.notmeower.client.impl.events.ClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.utils.HypixelGame;
import com.notmeower.client.impl.utils.HypixelGame$Where;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

public class PvpAutoplayModule extends Module {
   public static PvpAutoplayModule I;
   public final NumberSetting delay = this.register(
      new NumberSetting("Delay", 3.0, 0.0, 20.0, 0.5, "s").describe("How long to wait in the lobby before joining the next game.")
   );
   public final StringSetting override = this.register(
      new StringSetting("Mode", "")
         .describe(
            "Join this game instead of the one you just played, as /play spells it — bedwars_eight_one for solo Bed Wars. Leave it empty to play the same game again."
         )
   );
   public final BooleanSetting announce = this.register(new BooleanSetting("Announce", true).describe("Says in chat which game it is about to join."));
   private long seen;
   private String playing;
   private int countdown = -1;
   private String queueing;

   public PvpAutoplayModule() {
      super("PvP Autoplay", "Queues the same game again when a game puts you back in the lobby", Category.MISC, -1);
      I = this;
      this.tag("bed wars", "sky wars", "duels", "autoplay", "requeue", "queue", "play");
   }

   public static boolean wantsLocation() {
      return I != null && I.isEnabled();
   }

   @Override
   protected void onEnable() {
      HypixelGame.ask();
   }

   @Override
   protected void onDisable() {
      this.countdown = -1;
      this.playing = null;
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.countdown = -1;
   }

   @EventHandler
   private void onTick(ClientTickEvent event) {
      HypixelGame$Where where = HypixelGame.where();
      if (where != null && where.answer() != this.seen) {
         this.seen = where.answer();
         this.read(where);
      }

      if (this.countdown >= 0 && --this.countdown < 0) {
         this.send();
      }
   }

   private void read(HypixelGame$Where where) {
      if (where.inGame()) {
         this.playing = where.gametype().equalsIgnoreCase("SKYBLOCK") ? null : where.mode().toLowerCase(Locale.ROOT);
         this.countdown = -1;
      } else if (this.playing != null) {
         String typed = this.override.get().trim();
         this.queueing = typed.isEmpty() ? this.playing : typed.toLowerCase(Locale.ROOT);
         this.playing = null;
         this.countdown = (int)Math.round(this.delay.get() * 20.0) + ThreadLocalRandom.current().nextInt(11);
      }
   }

   private void send() {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection != null && this.queueing != null && HypixelGame.onHypixel()) {
         if (this.announce.get()) {
            Chat.send("Joining " + this.queueing + ".");
         }

         connection.sendCommand("play " + this.queueing);
         this.queueing = null;
      }
   }
}
