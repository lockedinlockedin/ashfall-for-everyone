package com.notmeower.client.impl.modules.slayer;

import com.notmeower.client.api.settings.StringSetting;
import com.notmeower.client.commons.Debug;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.KeyState;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.SlayerBoss$Sighting;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.phys.Vec3;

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
public class AutoHitPhase {
   private static final double GUARDIAN_RADIUS = 16.0;
   private static final float MAX_YAW = 25.0F;
   private static final float MAX_PITCH = 15.0F;
   private static final long CARRY_GRACE = 20L;
   private static final long CARRY_BACKOFF = 100L;
   private final AutoSoulcry cry;
   private final StringSetting bowId;
   private final StringSetting meleeId;
   private boolean firing;
   private boolean aiming;
   private AutoHitPhase.Phase phase = AutoHitPhase.Phase.IDLE;
   private long tick;
   private long swappedTick = Long.MIN_VALUE;
   private final float[] carry = new float[2];
   private boolean carried;
   private long carryStarted;
   private int carryCasts;
   private long carryBlockedUntil = Long.MIN_VALUE;

   AutoHitPhase(StringSetting bowId, StringSetting meleeId, AutoSoulcry cry) {
      this.bowId = bowId;
      this.meleeId = meleeId;
      this.cry = cry;
   }

   public AutoHitPhase.Phase phase() {
      return this.phase;
   }

   boolean firing() {
      return this.firing;
   }

   void reset() {
      Minecraft minecraft = Minecraft.getInstance();
      this.release(minecraft);
      this.phase = AutoHitPhase.Phase.IDLE;
      this.swappedTick = Long.MIN_VALUE;
      this.carried = false;
      this.carryBlockedUntil = Long.MIN_VALUE;
      this.carry[0] = 0.0F;
      this.carry[1] = 0.0F;
   }

   static boolean lasering(Entity boss) {
      Minecraft minecraft = Minecraft.getInstance();
      if (boss != null && minecraft.level != null) {
         Vec3 at = boss.position();

         for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof Guardian && entity.position().closerThan(at, 16.0)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   void tick(SlayerBoss$Sighting boss, boolean deploying) {
      Minecraft minecraft = Minecraft.getInstance();
      this.tick++;
      if (deploying) {
         this.release(minecraft);
      } else {
         LocalPlayer self = minecraft.player;
         if (self == null || minecraft.gameMode == null || minecraft.screen != null || !self.isAlive() || boss == null) {
            this.standDown(minecraft, AutoHitPhase.Phase.IDLE);
         } else if (lasering(boss.body())) {
            this.standDown(minecraft, AutoHitPhase.Phase.LASER);
         } else if (!boss.shielded()) {
            this.release(minecraft);
            this.announce(AutoHitPhase.Phase.DAMAGE);
            this.hold(minecraft, self, this.meleeId.get());
         } else {
            this.announce(AutoHitPhase.Phase.HITS);
            if (this.carried && this.cry != null && !this.cry.fresh() && this.tick > this.carryBlockedUntil) {
               this.carried = false;
               this.carryStarted = this.tick;
               this.carryCasts = this.cry.casts();
               Debug.log("ender", "Soulcry lapsed mid hit phase — back to the katana for another");
            }

            if (this.carried || this.carry(minecraft, self)) {
               if (!this.hold(minecraft, self, this.bowId.get())) {
                  this.release(minecraft);
               } else {
                  this.fire(minecraft, self, boss);
               }
            }
         }
      }
   }

   private boolean carry(Minecraft minecraft, LocalPlayer self) {
      this.release(minecraft);
      if (this.cry == null || this.tick - this.carryStarted > 20L) {
         this.carried = true;
         this.carryBlockedUntil = this.tick + 100L;
         Debug.log("ender", "Soulcry would not cast in time — shooting without it");
         return true;
      } else if (!this.cry.fresh() && this.cry.casts() <= this.carryCasts) {
         this.hold(minecraft, self, this.meleeId.get());
         this.cry.requestCast();
         return false;
      } else {
         this.carried = true;
         Debug.log("ender", "Soulcry is up — swapping to the bow with it running");
         return true;
      }
   }

   private boolean hold(Minecraft minecraft, LocalPlayer self, String id) {
      if (id != null && !id.isBlank()) {
         Integer slot = Hotbar.slotOfId(self, id);
         if (slot == null) {
            Debug.state("ender", "hold", id + " is not in the hotbar");
            return false;
         } else if (self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
            this.swappedTick = this.tick;
            Debug.log("ender", "swapping to " + id + " in slot " + slot);
            return false;
         } else {
            return this.tick > this.swappedTick;
         }
      } else {
         return false;
      }
   }

   private void fire(Minecraft minecraft, LocalPlayer self, SlayerBoss$Sighting boss) {
      Vec3 centre = boss.box().getCenter();
      Vec3 feet = new Vec3(centre.x, boss.box().minY, centre.z);
      float[] want = RotationUtils.look(self.getEyePosition(), feet);
      float[] step = RotationUtils.snapStep(SilentAim.sentYaw(self), SilentAim.sentPitch(self), want[0], want[1], 25.0F, 15.0F, this.carry);
      if (!SilentAim.set(step[0], step[1], this)) {
         this.release(minecraft);
      } else {
         this.aiming = true;
         if (!this.firing) {
            minecraft.options.keyUse.setDown(true);
            this.firing = true;
            Debug.log("ender", "hit phase — firing at the boss's feet, " + boss.hits() + " hit(s) left");
         }
      }
   }

   private void standDown(Minecraft minecraft, AutoHitPhase.Phase to) {
      this.release(minecraft);
      this.announce(to);
   }

   private void announce(AutoHitPhase.Phase to) {
      if (this.phase != to) {
         if (to == AutoHitPhase.Phase.HITS) {
            this.carried = false;
            this.carryStarted = this.tick;
            this.carryBlockedUntil = Long.MIN_VALUE;
            this.carryCasts = this.cry == null ? 0 : this.cry.casts();
         }

         this.phase = to;
         Debug.chat("ender", "phase -> " + to.name().toLowerCase(Locale.ROOT));
      }
   }

   private void release(Minecraft minecraft) {
      if (this.firing) {
         this.firing = false;
         KeyState.restore(minecraft, minecraft.options.keyUse, false);
      }

      if (this.aiming) {
         this.aiming = false;
         SilentAim.release(this);
      }

      this.carry[0] = 0.0F;
      this.carry[1] = 0.0F;
   }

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
   public static enum Phase {
      IDLE,
      DAMAGE,
      HITS,
      LASER;
   }
}
