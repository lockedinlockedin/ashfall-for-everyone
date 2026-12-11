package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SlayerBoss$Part;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import java.util.Locale;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.entity.Entity;

public class EnderSlayer extends SubModule {
   static final String DEBUG = "ender";
   private static final long LOST_MS = 8000L;
   private final BooleanSetting soulcry = this.register(new BooleanSetting("Auto Soulcry", true).describe("Uses Soulcry for you."));
   private final NumberSetting cooldown = this.register(
      new NumberSetting("Soulcry cooldown", 4.0, 1.0, 10.0, 0.1, "s").describe("How long to wait between uses.")
   );
   private final BooleanSetting hitPhase = this.register(new BooleanSetting("Auto hit phase", true).describe("Swaps weapons for the hit phase for you."));
   private final StringSetting bow = this.register(
      new StringSetting("Hit phase weapon", "TERMINATOR").describe("The weapon for the hit phase, by SkyBlock id.")
   );
   private final StringSetting melee = this.register(
      new StringSetting("Damage phase weapon", "ATOMSPLIT_KATANA").describe("The weapon for the damage phase, by SkyBlock id.")
   );
   public final BooleanSetting auraSorting = this.register(new BooleanSetting("Lock aura to boss", false).describe("Makes the aura go for the boss first."));
   private final AutoSoulcry cry = new AutoSoulcry(this.cooldown);
   private final AutoHitPhase phases = new AutoHitPhase(this.bow, this.melee, this.cry);
   private boolean locked;
   private long sawMine;
   private boolean spent;

   public EnderSlayer() {
      super("Ender Slayer", true);
      this.show(this.cooldown, this.soulcry::get);
      this.show(this.bow, this.hitPhase::get);
      this.show(this.melee, this.hitPhase::get);
   }

   public boolean bossUp() {
      return this.mine() != null;
   }

   public SlayerBoss$Sighting mine() {
      for (SlayerBoss$Sighting sighting : SlayerBoss.sightings()) {
         if (sighting.part() == SlayerBoss$Part.SERAPH && sighting.mine()) {
            return sighting;
         }
      }

      return null;
   }

   public boolean isMyBoss(Entity entity) {
      SlayerBoss$Sighting sighting = this.mine();
      return sighting != null && sighting.body() == entity;
   }

   public boolean locked() {
      return this.locked;
   }

   public AutoHitPhase$Phase phase() {
      return this.phases.phase();
   }

   public int casts() {
      return this.cry.casts();
   }

   boolean avoid(Entity entity) {
      if (this.auraSorting.get() && this.locked) {
         SlayerBoss$Sighting boss = this.mine();
         return boss != null && boss.body() == entity ? AutoHitPhase.lasering(boss.body()) : true;
      } else {
         return false;
      }
   }

   boolean holdingAura() {
      return this.soulcry.get() && this.cry.holding() || this.hitPhase.get() && this.phases.firing();
   }

   boolean airClick() {
      return this.soulcry.get() && this.cry.pressing() || this.hitPhase.get() && this.phases.firing();
   }

   @Override
   protected void onDisable() {
      this.cry.reset();
      this.phases.reset();
      this.open("switched off");
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.track();
      boolean deploying = SlayerQolModule.deploying();
      if (this.hitPhase.get()) {
         this.phases.tick(this.mine(), deploying);
      } else {
         this.phases.reset();
      }

      if (this.soulcry.get()) {
         this.cry.tick(deploying);
      } else {
         this.cry.reset();
      }
   }

   private void track() {
      boolean up = this.bossUp();
      long now = System.currentTimeMillis();
      if (!up) {
         this.spent = false;
         if (this.locked && now - this.sawMine > 8000L) {
            this.open("no boss of ours for 8s");
         }
      } else {
         this.sawMine = now;
         if (!this.locked && !this.spent && this.auraSorting.get()) {
            this.locked = true;
            Debug.chat("ender", "boss up — aura locked to it");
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
   private void onSent(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundAttackPacket attack) {
         this.cry.sawAttack(attack);
      } else {
         this.cry.sawPacket(event.getPacket());
      }
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.cry.reset();
      this.phases.reset();
      this.open("world changed");
   }

   private void open(String why) {
      if (this.locked) {
         this.locked = false;
         Debug.chat("ender", "aura unlocked — " + why);
      }
   }
}
