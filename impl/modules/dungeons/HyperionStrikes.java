package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.etherpath.dungeon.WarpRoute;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.dungeons.HyperionStrikes.Impact;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.InstantTransmission;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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
final class HyperionStrikes {
   private final AutoClearModule clear;
   private static final double IMPACT_BLOCKS = 10.0;
   private static final double IMPACT_RAY = 11.6;
   private static final float IMPACT_LOOK_OFF = 45.0F;
   private static final float IMPACT_TOLERANCE = 0.6F;
   private static final int IMPACT_AROUND = 2;
   private static final int IMPACT_CHECKS = 48;
   private static final double IMPACT_APPROACH_GAIN = 5.0;
   private static final float[] APPROACH_TURNS = new float[]{0.0F, -12.0F, 12.0F, -25.0F, 25.0F};
   private static final int IMPACT_SHOW = 8;
   private static final int IMPACT_MISSES = 2;
   private Vec3 impactFrom = Vec3.ZERO;
   private static final double IMPACT_KEEP = 0.6;
   private static final double ENGAGED_WEIGHT = 10.0;
   private static final double HEAD_WEIGHT = 4.0;
   private static final int IMPACT_AIM_TICKS = 10;
   long impactCacheTick = Long.MIN_VALUE;
   private int impactCacheKey;
   private Vec3 impactCacheFeet;
   private Impact impactCache;
   private static final float AHEAD_TURN = 60.0F;
   private Impact aheadPlanned;
   private static final double[] AHEAD_STEPS = new double[]{1.5, 1.0, 2.5};
   private static final double HERE_SNAP_COST = 0.6;
   private static final double LEGIT_TURN_COST = 1.0;
   private Vec3 plannedImpactAt;

   HyperionStrikes(AutoClearModule clear) {
      this.clear = clear;
   }

   void reset() {
      this.impactCacheTick = Long.MIN_VALUE;
   }

   Impact bestImpact(ClientLevel level, LocalPlayer self, List<Entity> mobs) {
      if (mobs.isEmpty()) {
         return null;
      } else {
         int key = mobs.stream().mapToInt(Entity::getId).sum() * 31 + mobs.size();
         if (this.impactCacheTick == this.clear.clicker.tick() && this.impactCacheKey == key && self.position().equals(this.impactCacheFeet)) {
            return this.impactCache;
         } else {
            this.impactCacheTick = this.clear.clicker.tick();
            this.impactCacheKey = key;
            this.impactCacheFeet = self.position();
            this.impactCache = this.planImpact(level, self, mobs);
            return this.impactCache;
         }
      }
   }

   private Impact planImpact(ClientLevel level, LocalPlayer self, List<Entity> mobs) {
      Vec3 feet = self.position();
      Vec3 eye = self.getEyePosition();
      Impact best = null;
      double bestScore = Double.NEGATIVE_INFINITY;
      Vec3 down = ClearGround.airborne(level, self) ? null : InstantTransmission.landing(level, feet, self.getEyeHeight(), self.getYRot(), 90.0F, 10.0);
      if (down != null && Math.hypot(down.x - feet.x, down.z - feet.z) <= 0.75 && Math.abs(down.y - feet.y) < 0.6) {
         List<Entity> caught = this.clear.inRange(feet, mobs);
         if (!caught.isEmpty()) {
            best = new Impact(self.getYRot(), 90.0F, feet, caught, true);
            double snap = Math.hypot(down.x - feet.x, down.z - feet.z);
            bestScore = this.impactScore(caught, feet) + (this.clear.style == AutoClearModule$Type.LEGIT && MobTags.moving(self) ? 0.25 - 0.6 * snap : 0.25);
         }
      }

      Set<Long> seen = new HashSet();
      List<BlockPos> blocks = new ArrayList();
      Map<Long, Double> scores = new HashMap();
      BlockPos standing = self.blockPosition();

      for (Entity mob : mobs) {
         BlockPos at = mob.blockPosition();

         for (int dy = -2; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
               for (int dz = -2; dz <= 2; dz++) {
                  BlockPos block = at.offset(dx, dy, dz);
                  if (seen.add(block.asLong()) && !block.equals(standing)) {
                     Vec3 top = Vec3.atBottomCenterOf(block);
                     if (!(top.distanceTo(eye) > 11.6) && !this.clear.badImpact.contains(block.asLong()) && ClearGround.standable(level, block)) {
                        List<Entity> caught = this.clear.inRange(top, mobs);
                        double score = caught.isEmpty() ? Double.NEGATIVE_INFINITY : this.impactScore(caught, top);
                        if (!(score <= bestScore)) {
                           Room room = ClearMap.roomOf(block);
                           if (room == null || !this.clear.keptOut(room)) {
                              blocks.add(block);
                              scores.put(block.asLong(), score);
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      blocks.sort(Comparator.comparingDouble(blockx -> -(Double)scores.get(blockx.asLong())));
      int checked = 0;

      for (BlockPos block : blocks) {
         if ((Double)scores.get(block.asLong()) <= bestScore || checked++ >= 48) {
            break;
         }

         Impact impact = this.impactOnto(level, self, block, mobs);
         if (impact != null && !impact.caught().isEmpty()) {
            double score = this.impactScore(impact.caught(), impact.landing())
               + (this.clear.style == AutoClearModule$Type.LEGIT ? aheadBonus(self, impact.landing()) - turnCost(self, impact) : 0.0);
            if (score > bestScore) {
               best = impact;
               bestScore = score;
            }
         }
      }

      if (best != null && best.here() && this.clear.style == AutoClearModule$Type.SEMI_LEGIT && this.clear.onTheRun.driftTo != null) {
         Impact ahead = this.aheadImpact(level, self, mobs, best.caught().size());
         if (ahead != null) {
            return ahead;
         }
      }

      return best;
   }

   private Impact aheadImpact(ClientLevel level, LocalPlayer self, List<Entity> mobs, int atLeast) {
      Vec3 feet = self.position();
      Vec3 to = Vec3.atBottomCenterOf(this.clear.onTheRun.driftTo).subtract(feet);
      double length = Math.hypot(to.x, to.z);
      if (length < 0.5) {
         return null;
      } else {
         for (double step : AHEAD_STEPS) {
            BlockPos block = BlockPos.containing(feet.x + to.x / length * step, feet.y + 0.01, feet.z + to.z / length * step);
            if (!block.equals(self.blockPosition()) && !this.clear.badImpact.contains(block.asLong()) && ClearGround.standable(level, block)) {
               Impact impact = this.impactOnto(level, self, block, mobs);
               float sentYaw = this.clear.groundHead ? this.clear.engagement.groundYaw : self.getYRot();
               if (impact != null && impact.caught().size() >= atLeast && Math.abs(Mth.wrapDegrees(impact.yaw() - sentYaw)) <= 60.0F) {
                  this.aheadPlanned = impact;
                  return impact;
               }
            }
         }

         return null;
      }
   }

   private static double turnCost(LocalPlayer self, Impact impact) {
      return RotationUtils.angleBetween(self.getYRot(), self.getXRot(), impact.yaw(), Mth.clamp(impact.pitch(), 5.0F, 60.0F)) / 180.0 * 1.0;
   }

   private static double aheadBonus(LocalPlayer self, Vec3 landing) {
      double vx = self.getX() - self.xo;
      double vz = self.getZ() - self.zo;
      double speed = Math.hypot(vx, vz);
      double dx = landing.x - self.getX();
      double dz = landing.z - self.getZ();
      double far = Math.hypot(dx, dz);
      return !(speed < 0.2) && !(far < 0.5) ? 0.2 * (vx * dx + vz * dz) / (speed * far) : 0.0;
   }

   private Impact impactOnto(ClientLevel level, LocalPlayer self, BlockPos block, List<Entity> mobs) {
      Vec3 top = Vec3.atBottomCenterOf(block);
      float[] look = RotationUtils.look(self.getEyePosition(), top);
      Vec3 landing = InstantTransmission.landing(level, self.position(), self.getEyeHeight(), look[0], look[1], 10.0);
      return landing != null
            && !(landing.distanceTo(top) > 0.75)
            && ClearGround.fits(level, self, landing)
            && level.getFluidState(BlockPos.containing(landing.x, landing.y + 0.1, landing.z)).isEmpty()
         ? new Impact(look[0], look[1], landing, this.clear.inRange(landing, mobs), false)
         : null;
   }

   private double impactScore(List<Entity> caught, Vec3 at) {
      double score = 0.0;
      double spread = 0.0;

      for (Entity mob : caught) {
         score += this.clear.engaged.containsKey(mob.getId())
            ? 10.0
            : (!this.clear.impactGroup.contains(mob.getId()) && !this.clear.focus.contains(mob.getId()) ? 1.0 : 1.2);
         if (mob == this.clear.impactHead) {
            score += 4.0;
         }

         spread = Math.max(spread, mob.position().distanceTo(at));
      }

      return score - 0.05 * spread;
   }

   Impact approachImpact(ClientLevel level, LocalPlayer self, List<Entity> group) {
      if (!group.isEmpty() && !ClearGround.airborne(level, self)) {
         Vec3 centre = Vec3.ZERO;

         for (Entity mob : group) {
            centre = centre.add(mob.position());
         }

         centre = centre.scale(1.0 / group.size());
         Vec3 feet = self.position();
         double radius = this.clear.radius();
         double now = Math.hypot(centre.x - feet.x, centre.z - feet.z);
         if (!(now > 20.0 + radius) && !(now <= radius)) {
            Room theirs = ClearMap.roomOf(BlockPos.containing(centre));
            Room mine = ClearMap.roomOf(self.blockPosition());
            Vec3 eye = self.getEyePosition();
            float towards = (float)(Math.toDegrees(Math.atan2(centre.z - feet.z, centre.x - feet.x)) - 90.0);
            Impact best = null;
            double bestLeft = now - 5.0;

            for (float turn : APPROACH_TURNS) {
               double rad = Math.toRadians(towards + turn);

               for (double out = 4.0; out <= 10.5; out++) {
                  double x = feet.x - Math.sin(rad) * out;
                  double z = feet.z + Math.cos(rad) * out;

                  for (int dy = 2; dy >= -3; dy--) {
                     BlockPos block = BlockPos.containing(x, feet.y + dy, z);
                     Vec3 top = Vec3.atBottomCenterOf(block);
                     double left = Math.hypot(centre.x - top.x, centre.z - top.z);
                     if (!(left >= bestLeft)
                        && !(left > 10.0 + radius)
                        && !(Math.abs(top.y - centre.y) > 3.5)
                        && !(top.distanceTo(eye) > 11.6)
                        && ClearGround.standable(level, block)) {
                        Room landed = ClearMap.roomOf(block);
                        if (landed != null
                           && !this.clear.keptOut(landed)
                           && (ClearMap.sameRoom(landed, theirs) || ClearMap.sameRoom(landed, mine))
                           && !this.clear.badImpact.contains(block.asLong())) {
                           Impact impact = this.impactOnto(level, self, block, group);
                           if (impact != null) {
                              best = impact;
                              bestLeft = left;
                           }
                        }
                     }
                  }
               }
            }

            return best;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   List<Entity> impactTargets(ClientLevel level, LocalPlayer self) {
      List<Entity> out = new ArrayList();
      double reach = 11.6 + this.clear.radius() + 1.0;

      for (Entity mob : this.clear.targetable(level, self)) {
         if (!(mob.distanceTo(self) > reach)) {
            Room room = ClearMap.roomOf(mob.blockPosition());
            if (room == null || (!this.clear.keptOut(room) || this.clear.engaged.containsKey(mob.getId())) && this.clear.onTheRush(level, room)) {
               out.add(mob);
            }
         }
      }

      return out;
   }

   List<Entity> impactGroupUp(ClientLevel level, LocalPlayer self) {
      List<Entity> out = new ArrayList();

      for (Entity mob : this.clear.targetable(level, self)) {
         if (this.clear.impactGroup.contains(mob.getId())) {
            out.add(mob);
         }
      }

      return out;
   }

   void hyperionStrike(LocalPlayer self, ClientLevel level) {
      if (!this.impactOnItsWay(self)) {
         if (this.clear.impactLanding != null) {
            this.clear.badImpact.add(BlockPos.containing(this.clear.impactLanding.add(0.0, 0.01, 0.0)).asLong());
            Logger.info(
               "auto clear hyperion press moved nothing, tick "
                  + self.tickCount
                  + ", meant for "
                  + BlockPos.containing(this.clear.impactLanding).toShortString()
            );
            this.clear.impactLanding = null;
            if (++this.clear.impactMisses >= 2) {
               this.clear.impactMisses = 0;
               this.clear.hyperionWalk = true;
               this.clear.enter(AutoClearModule$Phase.PICK);
               return;
            }
         }

         List<Entity> targets = this.impactTargets(level, self);
         Impact plan = this.bestImpact(level, self, targets);
         if (plan != null
            && !plan.here()
            && this.clear.impactAim != null
            && !this.clear.impactAim.equals(BlockPos.containing(plan.landing().add(0.0, 0.01, 0.0)))) {
            Impact kept = this.clear.badImpact.contains(this.clear.impactAim.asLong()) ? null : this.impactOnto(level, self, this.clear.impactAim, targets);
            if (kept != null
               && !kept.caught().isEmpty()
               && this.impactScore(kept.caught(), kept.landing()) >= this.impactScore(plan.caught(), plan.landing()) - 0.6) {
               plan = kept;
            }
         }

         if (plan == null) {
            List<Entity> group = this.impactGroupUp(level, self);
            plan = this.approachImpact(level, self, group);
         }

         if (plan == null) {
            this.clear.impactAim = null;
            this.clear.enter(AutoClearModule$Phase.PICK);
         } else {
            BlockPos aimNow = plan.here() ? null : BlockPos.containing(plan.landing().add(0.0, 0.01, 0.0));
            if (aimNow != null && !aimNow.equals(this.clear.impactAim)) {
               this.clear.impactAimSince = this.clear.clicker.tick();
            }

            this.clear.impactAim = aimNow;
            if (this.clear.impactAim != null
               && this.clear.clicker.tick() - this.clear.impactAimSince > 10L
               && this.clear.clicker.tick() - this.clear.impactSent > 10L) {
               this.clear.badImpact.add(this.clear.impactAim.asLong());
               Logger.info("auto clear gives up a hyperion landing it could not line up, at=" + this.clear.impactAim.toShortString());
               this.clear.impactAim = null;
               this.clear.enter(AutoClearModule$Phase.PICK);
            } else {
               this.clear.onTheRun.drift(self, level, plan.caught().isEmpty() ? this.impactGroupUp(level, self) : plan.caught(), false);
               Integer slot = Hotbar.slotOfId(self, this.clear.weaponId());
               if (slot == null) {
                  this.clear.stop("the " + this.clear.weaponName() + " isn't on your hotbar any more");
               } else {
                  boolean swapping = self.getInventory().getSelectedSlot() != slot;
                  if (swapping) {
                     self.getInventory().setSelectedSlot(slot);
                     this.clear.swapTick = this.clear.clicker.tick();
                  }

                  boolean aimed;
                  if (plan.here()) {
                     this.clear.engagement.lookAtClump(self, plan.caught());
                     aimed = this.clear.engagement.groundAim(self);
                  } else {
                     if (this.clear.style.visible) {
                        float pitch = Mth.clamp(plan.pitch(), 5.0F, 60.0F);
                        boolean ahead = plan.equals(this.aheadPlanned);
                        if (this.clear.style == AutoClearModule$Type.LEGIT
                           || !ahead && RotationUtils.angleBetween(self.getYRot(), self.getXRot(), plan.yaw(), pitch) > 45.0F) {
                           this.clear.flick(self, plan.yaw(), pitch);
                        }
                     }

                     boolean had = this.clear.groundHead;
                     float sentYaw = this.clear.groundHead ? this.clear.engagement.groundYaw : self.getYRot();
                     float sentPitch = this.clear.groundHead ? this.clear.engagement.groundPitch : self.getXRot();
                     Vec3 real = had ? InstantTransmission.landing(level, self.position(), self.getEyeHeight(), sentYaw, sentPitch, 10.0) : null;
                     boolean pullsBack = real != null
                        && this.clear.style == AutoClearModule$Type.SEMI_LEGIT
                        && this.clear.onTheRun.driftTo != null
                        && BlockPos.containing(real.add(0.0, 0.01, 0.0)).equals(self.blockPosition());
                     aimed = real != null && !pullsBack && (real.distanceTo(plan.landing()) <= 0.75 || this.catchesAsPlanned(level, self, real, plan));
                     if (aimed) {
                        this.plannedImpactAt = real;
                        this.clear.engagement.serverAim(self, sentYaw, sentPitch, 0.6F, false);
                     } else {
                        Vec3 step = ClearGround.moved(self);
                        if (self.onGround() && !Autopilot.active()) {
                           step = new Vec3(step.x * 0.546, 0.0, step.z * 0.546);
                        }

                        float[] lead = RotationUtils.look(self.getEyePosition().add(step.x, 0.0, step.z), plan.landing());
                        this.clear.engagement.serverAim(self, lead[0], lead[1], 0.6F, false);
                     }
                  }

                  boolean waiting = this.clear.style.visible && this.clear.clicker.tick() - this.clear.impactSent < this.clear.onTheRun.pressEvery();
                  if (aimed && !swapping && this.clear.clicker.tick() > this.clear.swapTick && !waiting) {
                     if (this.clear.clicker.click("the hyperion")) {
                        this.clear.impactAim = null;
                        this.impactFrom = self.position();
                        this.clear.impactSent = this.clear.clicker.tick();
                        this.clear.impactLanding = plan.here() ? null : (this.plannedImpactAt != null ? this.plannedImpactAt : plan.landing());
                        this.plannedImpactAt = null;
                        if (!plan.here()) {
                           this.clear.stats.impactHops++;
                        }

                        if (plan.caught().isEmpty()) {
                           Logger.info(
                              "auto clear hypes toward its group, tick "
                                 + self.tickCount
                                 + ", from="
                                 + self.blockPosition().toShortString()
                                 + " to="
                                 + BlockPos.containing(plan.landing()).toShortString()
                           );
                           return;
                        }

                        Logger.info(
                           "auto clear strike, tick "
                              + self.tickCount
                              + ", weapon=Hyperion at="
                              + self.blockPosition().toShortString()
                              + (plan.here() ? " down" : " to=" + BlockPos.containing(plan.landing()).toShortString())
                              + " targets="
                              + plan.caught().size()
                              + " room="
                              + (this.clear.strikeRoom == null ? "none" : this.clear.strikeRoom.data().name())
                        );
                        this.clear.pressed(level, self, plan.caught());
                     }
                  } else {
                     if (!this.clear.clicker.holding()) {
                        this.clear.clicker.click("the hyperion");
                     }
                  }
               }
            }
         }
      }
   }

   private boolean catchesAsPlanned(ClientLevel level, LocalPlayer self, Vec3 real, Impact plan) {
      if (!plan.caught().isEmpty()
         && this.clear.inRange(real, plan.caught()).size() >= plan.caught().size()
         && ClearGround.fits(level, self, real)
         && !ClearGround.inTheAir(level, real)
         && level.getFluidState(BlockPos.containing(real.x, real.y + 0.1, real.z)).isEmpty()) {
         Room room = ClearMap.roomOf(BlockPos.containing(real));
         return room == null || !this.clear.keptOut(room) && (!WarpRoute.keepOutOfNoWarpRooms || !WarpRoute.noWarp(room));
      } else {
         return false;
      }
   }

   boolean impactOnItsWay(LocalPlayer self) {
      return this.clear.impactLanding != null && this.clear.clicker.tick() - this.clear.impactSent <= 8L;
   }
}
