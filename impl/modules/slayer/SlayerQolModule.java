package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.impl.events.PacketSendEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class SlayerQolModule extends Module {
   public static SlayerQolModule I;
   public final BooleanSetting autoOrb = this.register(
      new BooleanSetting("Auto Place Orb", false).describe("Drops a deployable at the start of every slayer boss. Costs mana or orb charge each time.")
   );
   public final StringSetting orbItem = this.register(
      new StringSetting("Orb item", "").describe("Which deployable, by SkyBlock id. Empty takes whatever deployable is in your hotbar.")
   );
   private final AutoOrb orb = new AutoOrb(this.autoOrb, this.orbItem);
   public final BlazeSlayer blaze = this.attach(new BlazeSlayer());
   public final EnderSlayer ender = this.attach(new EnderSlayer());
   public final VampireSlayer vampire = this.attach(new VampireSlayer());

   public SlayerQolModule() {
      super("Slayer QoL", "Helps with certain parts of slayer bosses", Category.SLAYER, -1);
      I = this;
      this.orbItem.visibleWhen(this.autoOrb::get).revealedBy(this.autoOrb);
   }

   @Override
   protected void onDisable() {
      this.orb.reset();
   }

   @EventHandler
   private void onPreTick(PreClientTickEvent event) {
      this.orb.tick();
   }

   @EventHandler
   private void onSent(PacketSendEvent event) {
      this.orb.sawPacket(event.getPacket());
   }

   @EventHandler
   private void onWorldChange(WorldEvent event) {
      this.orb.reset();
   }

   public static boolean holdsAura() {
      return I != null && I.isEnabled()
         ? I.orb.holding()
            || I.blaze.active() && I.blaze.holdingAura()
            || I.ender.active() && I.ender.holdingAura()
            || I.vampire.active() && I.vampire.holdingAura()
         : false;
   }

   public static boolean airClick() {
      return I != null && I.isEnabled()
         ? I.orb.pressing() || I.blaze.active() && I.blaze.airClick() || I.ender.active() && I.ender.airClick() || I.vampire.active() && I.vampire.airClick()
         : false;
   }

   public static boolean deploying() {
      return I != null && I.isEnabled() && I.orb.busy();
   }

   public int deploys() {
      return this.orb.deploys();
   }

   public static boolean avoid(Entity entity) {
      return I != null && I.isEnabled()
         ? I.blaze.active() && I.blaze.avoid(entity) || I.ender.active() && I.ender.avoid(entity) || I.vampire.active() && I.vampire.avoid(entity)
         : false;
   }

   public static boolean fightMob(Entity entity) {
      return I != null && I.isEnabled() && I.vampire.active() && I.vampire.clotgoyle(entity);
   }

   public static boolean holdAttack(LivingEntity target) {
      return I != null && I.isEnabled() ? I.vampire.active() && I.vampire.holdAttack(target) : false;
   }
}
