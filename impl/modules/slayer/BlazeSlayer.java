package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import java.util.Locale;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.entity.Entity;

public class BlazeSlayer extends SubModule {
   private static final long LOST_MS = 5000L;
   private final BooleanSetting daggers = this.register(new BooleanSetting("Auto Dagger Swap", true).describe("Swaps to the dagger the boss's shield needs."));
   private final BooleanSetting cycle = this.register(
      new BooleanSetting("Cycle attunement", true).describe("Lets it right-click to change the dagger's attunement.")
   );
   public final BooleanSetting aggressive = this.register(
      new BooleanSetting("Aggressive", false).describe("Swaps to the dagger even when you're holding something else, including during pillars and heals.")
   );
   public final BooleanSetting auraSorting = this.register(
      new BooleanSetting("Skyblock aura sorting", false).describe("Makes the SkyBlock aura go for the boss first.")
   );
   private final AutoDaggerSwap swap = new AutoDaggerSwap(this.cycle, this.aggressive);
   private boolean locked;
   private long sawMine;
   private boolean spent;

   public BlazeSlayer() {
      super("Blaze Slayer", true);
      this.show(this.cycle, this.daggers::get);
      this.show(this.aggressive, this.daggers::get);
   }

   public boolean locked() {
      return this.locked;
   }

   public BooleanSetting daggers() {
      return this.daggers;
   }

   public int cycles() {
      return this.swap.presses();
   }

   boolean airClick() {
      return this.daggers.get() && this.swap.pressing();
   }

   boolean holdingAura() {
      return this.daggers.get() && this.swap.holding();
   }

   @Override
   protected void onDisable() {
      this.swap.reset();
      this.open("switched off");
   }

   boolean avoid(Entity entity) {
      if (this.auraSorting.get() && this.locked) {
         for (SlayerBoss$Sighting sighting : SlayerBoss.sightings()) {
            if (sighting.body() == entity) {
               return !sighting.mine() || sighting.immune();
            }
         }

         return true;
      } else {
         return false;
      }
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.track();
      if (this.daggers.get()) {
         this.swap.tick(SlayerQolModule.deploying());
      } else {
         this.swap.reset();
      }
   }

   private void track() {
      boolean mine = false;

      for (SlayerBoss$Sighting sighting : SlayerBoss.sightings()) {
         if (sighting.mine()) {
            mine = true;
            break;
         }
      }

      long now = System.currentTimeMillis();
      if (!mine) {
         this.spent = false;
         if (this.locked && now - this.sawMine > 5000L) {
            this.open("nothing of ours for 5s");
         }
      } else {
         this.sawMine = now;
         if (!this.locked && !this.spent && this.auraSorting.get()) {
            this.locked = true;
            Debug.chat("daggers", "boss up — aura locked to it");
         }
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer() && this.locked) {
         String text = event.getMessage().toUpperCase(Locale.ROOT);
         if (text.contains("SLAYER QUEST")) {
            if (text.contains("COMPLETE") || text.contains("FAILED") || text.contains("STARTED")) {
               this.spent = true;
               this.open("quest line");
            }
         }
      }
   }

   @EventHandler
   private void onAttack(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundAttackPacket attack) {
         this.swap.sawAttack(attack);
      } else {
         this.swap.sawPacket(event.getPacket());
      }
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.swap.reset();
      this.open("world changed");
   }

   private void open(String why) {
      if (this.locked) {
         this.locked = false;
         Debug.chat("daggers", "aura unlocked — " + why);
      }
   }
}
