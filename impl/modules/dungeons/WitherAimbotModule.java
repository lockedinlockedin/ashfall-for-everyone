package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.api.events.EventHandler;
import com.notmeower.client.api.modules.Category;
import com.notmeower.client.api.modules.Module;
import com.notmeower.client.api.settings.BooleanSetting;
import com.notmeower.client.impl.dungeon.api.DungeonPhase;
import com.notmeower.client.impl.dungeon.api.PhaseTracker;
import com.notmeower.client.impl.events.PostMotionEvent;
import com.notmeower.client.impl.events.PreClientTickEvent;
import com.notmeower.client.impl.events.WorldEvent$Load;
import com.notmeower.client.impl.modules.dungeons.WitherAimbotModule.1;
import com.notmeower.client.impl.utils.BlockInteraction;
import com.notmeower.client.impl.utils.LocationUtils;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.ServerClock;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.mixin.AccessorLocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class WitherAimbotModule extends Module {
   public static WitherAimbotModule I;
   private static final int SWING_GAP_TICKS = 2;
   private static final int SPAWNING_INVULNERABILITY = 800;
   private final BooleanSetting autoHit = this.register(
      new BooleanSetting("Wither Aimbot Auto hit", false).label("Auto hit").describe("Swings your held item while aiming at the boss.")
   );
   private final BooleanSetting holdLeft = this.register(
      new BooleanSetting("Wither Aimbot Hold left click", false)
         .label("Hold left click")
         .describe("Only aims and swings while you hold left click. Off, it aims whenever a selected boss is up.")
   );
   private final BooleanSetting maxor = this.register(
      new BooleanSetting("Wither Aimbot Maxor", true).label("Maxor").describe("Aims at Maxor during his boss phase.")
   );
   private final BooleanSetting storm = this.register(
      new BooleanSetting("Wither Aimbot Storm", true).label("Storm").describe("Aims at Storm during his boss phase.")
   );
   private final BooleanSetting goldor = this.register(
      new BooleanSetting("Wither Aimbot Goldor", true).label("Goldor").describe("Aims at Goldor during terminals and the core fight.")
   );
   private final BooleanSetting necron = this.register(
      new BooleanSetting("Wither Aimbot Necron", true).label("Necron").describe("Aims at Necron during his boss phase.")
   );
   private int targetId = -1;
   private long lastSwingTick = -2L;
   private boolean headingOnWire;
   private boolean swungThisTick;

   public WitherAimbotModule() {
      super("Wither Aimbot", "Aims at the selected floor-seven wither bosses", Category.DUNGEONS, -1);
      I = this;
   }

   @Override
   protected void onEnable() {
      this.lastSwingTick = -2L;
      this.headingOnWire = false;
   }

   @Override
   protected void onDisable() {
      this.releaseAim();
   }

   @EventHandler
   private void onWorld(WorldEvent$Load event) {
      this.releaseAim();
      this.lastSwingTick = -2L;
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   @EventHandler
   private void onTick(PreClientTickEvent event) {
      this.swungThisTick = false;
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer self = minecraft.player;
      ClientLevel level = minecraft.level;
      if (self != null && level != null && minecraft.screen == null && LocationUtils.dungeonFloorNumber() == 7 && LocationUtils.inDungeonBoss()) {
         if (BlockInteraction.active()) {
            this.releaseAim();
         } else if (this.holdLeft.get() && !minecraft.options.keyAttack.isDown()) {
            this.releaseAim();
         } else {
            DungeonPhase phase = PhaseTracker.current();

            boolean selected = switch (1.$SwitchMap$com$notmeower$client$impl$dungeon$api$DungeonPhase[phase.ordinal()]) {
               case 1 -> this.maxor.get();
               case 2 -> this.storm.get();
               case 3, 4 -> this.goldor.get();
               case 5 -> this.necron.get();
               default -> false;
            };
            if (!selected) {
               this.releaseAim();
            } else {
               WitherBoss target = null;
               double nearest = Double.POSITIVE_INFINITY;

               for (Entity entity : level.entitiesForRendering()) {
                  if (entity instanceof WitherBoss boss && boss.isAlive() && !boss.isRemoved() && !boss.isInvisible() && boss.getInvulnerableTicks() != 800) {
                     double distance = self.distanceToSqr(boss);
                     if (distance < nearest) {
                        nearest = distance;
                        target = boss;
                     }
                  }
               }

               if (target == null) {
                  this.releaseAim();
               } else {
                  if (this.targetId != target.getId()) {
                     this.targetId = target.getId();
                     this.headingOnWire = false;
                  }

                  Vec3 aimPoint = target.getBoundingBox().getCenter();
                  float[] look = RotationUtils.look(SilentAim.sentEye(self), aimPoint);
                  float yaw = RotationUtils.continuous(self, look[0]);
                  if (!SilentAim.setYielding(yaw, look[1], this)) {
                     this.headingOnWire = false;
                  } else {
                     long serverTick = ServerClock.ticks();
                     AccessorLocalPlayer sent = (AccessorLocalPlayer)self;
                     Vec3 eye = SilentAim.sentEye(self);
                     Vec3 sentRay = eye.add(RotationUtils.dir(sent.ashfall$lastSentYRot(), sent.ashfall$lastSentXRot()).scale(128.0));
                     boolean headingMatches = target.getBoundingBox().inflate(0.25).clip(eye, sentRay).isPresent();
                     if (this.autoHit.get() && this.headingOnWire && headingMatches && serverTick - this.lastSwingTick >= 2L) {
                        self.swing(InteractionHand.MAIN_HAND);
                        this.lastSwingTick = serverTick;
                        this.swungThisTick = true;
                     }
                  }
               }
            }
         }
      } else {
         this.releaseAim();
      }
   }

   @EventHandler
   private void onPostMotion(PostMotionEvent event) {
      if (SilentAim.heldBy(this)) {
         this.headingOnWire = true;
      }
   }

   public static boolean holdsAim() {
      return I != null && SilentAim.heldBy(I);
   }

   public static boolean consumesAttack() {
      return holdsAim() && I.swungThisTick;
   }

   public static boolean missesAttack(HitResult crosshair) {
      return holdsAim() && crosshair != null && crosshair.getType() != Type.MISS
         ? !(crosshair instanceof EntityHitResult hit && hit.getEntity().getId() == I.targetId)
         : false;
   }

   public static void yieldToUse() {
      if (holdsAim()) {
         I.releaseAim();
      }
   }

   private void releaseAim() {
      boolean held = SilentAim.heldBy(this);
      SilentAim.release(this);
      LocalPlayer self = Minecraft.getInstance().player;
      if (held && self != null) {
         float yaw = RotationUtils.continuous(self, self.getYRot());
         float shift = yaw - self.getYRot();
         if (shift != 0.0F) {
            self.setYRot(yaw);
            self.yRotO += shift;
         }
      }

      this.targetId = -1;
      this.headingOnWire = false;
   }
}
