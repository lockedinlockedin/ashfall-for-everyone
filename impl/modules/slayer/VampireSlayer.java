package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.SubModule;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.NumberSetting;
import com.notmeower.client.impl.events.ChatPacketEvent;
import com.notmeower.client.impl.events.PacketReceivedEvent;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import com.notmeower.client.impl.utils.Island;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.SlayerBoss;
import com.notmeower.client.impl.utils.SlayerBoss$Part;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

public class VampireSlayer extends SubModule {
   private final BooleanSetting autoHeal = this.register(
      new BooleanSetting("Auto heal", true).describe("Eats a healing melon from your hotbar when your hearts run low and you have the mana for it.")
   );
   private final NumberSetting healBelow = this.register(
      new NumberSetting("Heal below", 50.0, 10.0, 95.0, 5.0, "%").describe("Heals once your hearts drop under this much of your maximum.")
   );
   private final BooleanSetting autoIce = this.register(
      new BooleanSetting("Auto ice", true).describe("Uses Holy Ice from your hotbar just before your boss's Twinclaws hit.")
   );
   private final NumberSetting iceAt = this.register(
      new NumberSetting("Ice at", 1.0, 0.1, 1.5, 0.1, "s").describe("How many seconds before the claws hit to use the ice.")
   );
   private final BooleanSetting autoStake = this.register(
      new BooleanSetting("Auto stake", true)
         .describe("Switches to your Steak Stake for the hit that finishes a vampire once it is low enough. Works with Skyblock Aura.")
   );
   private final BooleanSetting auraOnBoss = this.register(
      new BooleanSetting("Aura on boss only", true)
         .describe("While your Bloodfiend is up, Skyblock Aura only hits it, or its Clotgoyles while they are alive.")
   );
   private static final double FIGHT_RANGE = 40.0;
   private static final double CLOTGOYLE_RANGE = 24.0;
   private final BooleanSetting autoImpel = this.register(
      new BooleanSetting("Auto impel", true).describe("Does what your Bloodfiend's order on screen says: looks up or down and clicks, jumps or sneaks.")
   );
   private final BooleanSetting autoCandle = this.register(
      new BooleanSetting("Auto candle", true)
         .describe("Clicks the Killer Spring with left and right in turn until it is pressed down, while you stand next to it.")
   );
   private final AutoImpel impel = new AutoImpel();
   private final AutoCandle candle = new AutoCandle();
   private final HotbarUse use = new HotbarUse("heal");
   private final AutoStake stake = new AutoStake();
   private SlayerBoss$Sighting boss;
   private boolean mania;
   private boolean finishing;
   private static final double FINISH_RANGE = 6.0;
   private Set<Integer> clotgoyles = Set.of();
   private final AutoHeal heal = new AutoHeal(this.healBelow);
   private final AutoIce ice = new AutoIce(this.iceAt);
   private int seen;

   public VampireSlayer() {
      super("Vampire Slayer", true);
      this.show(this.healBelow, this.autoHeal::get);
      this.show(this.iceAt, this.autoIce::get);
   }

   public int stakes() {
      return this.stake.stakes();
   }

   boolean holdAttack(LivingEntity target) {
      LocalPlayer self = Minecraft.getInstance().player;
      return this.autoStake.get() && self != null && LocationUtils.isCurrentArea(Island.RIFT) ? this.stake.holdAttack(self, target, !this.use.idle()) : false;
   }

   boolean clotgoyle(Entity entity) {
      return this.clotgoyles.contains(entity.getId());
   }

   boolean avoid(Entity entity) {
      if (this.boss == null) {
         return false;
      } else if (this.mania && entity == this.boss.body()) {
         return true;
      } else if (this.finishing) {
         return entity != this.boss.body();
      } else if (!this.auraOnBoss.get()) {
         return false;
      } else {
         return !this.clotgoyles.isEmpty() ? !this.clotgoyles.contains(entity.getId()) : entity != this.boss.body();
      }
   }

   boolean holdingAura() {
      return this.use.holding() || !this.finishing && (this.impel.active() || this.candle.active());
   }

   public int impels() {
      return this.impel.done();
   }

   public int candleClicks() {
      return this.candle.clicks();
   }

   boolean airClick() {
      return this.use.pressing();
   }

   public int heals() {
      return this.heal.heals();
   }

   public int splashes() {
      return this.ice.splashes();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   private void reset() {
      this.use.reset(Minecraft.getInstance().player);
      this.stake.reset(Minecraft.getInstance().player);
      this.impel.reset(Minecraft.getInstance());
      this.candle.reset();
      this.boss = null;
      this.clotgoyles = Set.of();
      this.seen = this.use.landed();
      this.heal.reset();
      this.ice.reset();
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      this.use.beginTick();
      long now = System.currentTimeMillis();
      if (this.use.landed() != this.seen) {
         this.seen = this.use.landed();
         if (this.use.owner() == this.ice) {
            this.ice.landed(now);
         } else {
            this.heal.landed(now);
         }
      }

      LocalPlayer self = minecraft.player;
      this.track(minecraft, self);
      this.stake.tick(self);
      boolean handFree = self != null && minecraft.gameMode != null && minecraft.screen == null && self.isAlive();
      boolean allowed = (this.autoHeal.get() || this.autoIce.get() || this.autoImpel.get() || this.autoCandle.get())
         && LocationUtils.isCurrentArea(Island.RIFT)
         && !SlayerQolModule.deploying();
      if (handFree && allowed) {
         this.finishing = this.boss != null
            && this.autoStake.get()
            && !this.mania
            && this.clotgoyles.isEmpty()
            && this.boss.body() instanceof LivingEntity body
            && AutoStake.finishable(body)
            && this.boss.body().distanceToSqr(self) <= 36.0
            && AutoHeal.slotOf(self, AutoStake.STAKES) >= 0;
         if (this.finishing) {
            this.impel.reset(minecraft);
            this.candle.yieldAim();
            if (!this.use.idle() && !this.use.step(self) && this.use.owner() == this.heal) {
               this.heal.finished(now);
            }
         } else {
            if (this.autoImpel.get() && this.impel.wanting()) {
               this.candle.yieldAim();
            }

            if (this.autoImpel.get()) {
               this.impel.tick(minecraft, self, this.boss != null, !this.use.idle());
            } else {
               this.impel.reset(minecraft);
            }

            boolean ordered = this.autoImpel.get() && this.impel.wanting();
            if (this.use.idle() && !this.stake.swapped() && !ordered) {
               int slot = this.autoHeal.get() ? this.heal.wants(self, now) : -1;
               if (slot >= 0) {
                  this.use.start(self, slot, this.heal);
               } else if (this.autoIce.get() && (slot = this.ice.wants(self, now)) >= 0) {
                  this.use.start(self, slot, this.ice);
               }
            }

            if (!this.use.idle() && !this.use.step(self) && this.use.owner() == this.heal) {
               this.heal.finished(now);
            }

            if (this.autoCandle.get()) {
               this.candle.tick(minecraft, self, this.boss != null, !this.use.idle() || ordered);
            } else {
               this.candle.reset();
            }
         }
      } else {
         if (self != null) {
            this.use.abandon(self);
         }
      }
   }

   @EventHandler
   private void onSent(PacketSendEvent event) {
      if (event.getPacket() instanceof ServerboundAttackPacket) {
         this.stake.sawAttack(Minecraft.getInstance().player);
      } else {
         this.use.sawPacket(event.getPacket());
      }
   }

   private void track(Minecraft minecraft, LocalPlayer self) {
      this.boss = null;
      this.mania = false;
      this.finishing = false;
      this.clotgoyles = Set.of();
      if (self != null && minecraft.level != null && LocationUtils.isCurrentArea(Island.RIFT)) {
         for (SlayerBoss$Sighting sighting : SlayerBoss.sightings()) {
            if (sighting.part() == SlayerBoss$Part.BLOODFIEND && sighting.mine() && sighting.body().distanceToSqr(self) <= 1600.0) {
               this.boss = sighting;
               break;
            }
         }

         if (this.boss != null) {
            for (Entity line : this.boss.status()) {
               String text = SlayerBoss.nametagText(line);
               if (text != null && text.toUpperCase(Locale.ROOT).contains("MANIA")) {
                  this.mania = true;
               }
            }
         }

         if (this.boss != null && this.auraOnBoss.get()) {
            Set<Integer> found = new HashSet();
            AABB around = this.boss.body().getBoundingBox().inflate(24.0);

            for (Entity tag : minecraft.level.getEntities(this.boss.body(), around, other -> !(other instanceof LivingEntity) || other instanceof ArmorStand)) {
               String text = SlayerBoss.nametagText(tag);
               if (text != null && text.contains("Clotgoyle") && !text.contains("Cadaver")) {
                  LivingEntity body = bodyUnder(minecraft, tag);
                  if (body != null && body.isAlive()) {
                     found.add(body.getId());
                  }
               }
            }

            this.clotgoyles = found;
         }
      }
   }

   private static LivingEntity bodyUnder(Minecraft minecraft, Entity tag) {
      AABB column = new AABB(tag.getX() - 1.0, tag.getY() - 3.5, tag.getZ() - 1.0, tag.getX() + 1.0, tag.getY() + 0.5, tag.getZ() + 1.0);
      LivingEntity best = null;
      double bestSpread = Double.MAX_VALUE;

      for (Entity entity : minecraft.level
         .getEntities(tag, column, other -> other instanceof LivingEntity && !(other instanceof ArmorStand) && !(other instanceof LocalPlayer))) {
         double dx = entity.getX() - tag.getX();
         double dz = entity.getZ() - tag.getZ();
         double spread = dx * dx + dz * dz;
         if (spread < bestSpread) {
            bestSpread = spread;
            best = (LivingEntity)entity;
         }
      }

      return best;
   }

   @EventHandler
   private void onReceived(PacketReceivedEvent event) {
      if (event.getPacket() instanceof ClientboundSetTitleTextPacket title) {
         this.impel.sawTitle(title.text().getString());
      } else if (event.getPacket() instanceof ClientboundSetSubtitleTextPacket subtitle) {
         this.impel.sawTitle(subtitle.text().getString());
      }
   }

   @EventHandler
   private void onChat(ChatPacketEvent event) {
      if (event.isFromServer()) {
         this.heal.sawChat(event.getMessage());
      }
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.reset();
   }
}
