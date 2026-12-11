package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.dungeon.rooms.Room;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Goal;
import com.notmeower.client.impl.modules.dungeons.ShotMath.ArrowShot;
import com.notmeower.client.impl.utils.ArrowAim;
import com.notmeower.client.impl.utils.HandTurn;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.SilentAim;
import com.notmeower.client.impl.utils.HandTurn.Style;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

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
final class Engagement {
   private final AutoClearModule clear;
   private static final int KILL_WAIT_TICKS = 8;
   private static final float GROUND_TOLERANCE = 12.0F;
   static final int MAX_PRESSES = 4;
   static final int SILENT_PRESSES = 3;
   static final float SIDE_SPREAD = 5.0F;
   float groundYaw;
   float groundPitch;
   private final HandTurn groundHand = new HandTurn();
   private static final long ENGAGED_FORGET = 600L;
   static final double OPEN_REACH = 12.0;
   private static final double LEAVE_REACH_SHARE = 0.75;
   BlockPos clumpLookedFrom;
   private static final float CLUMP_OUT_OF_VIEW = 60.0F;
   private static final float DRIFT_LOOK_CONE = 40.0F;
   private static final int CLUMP_RETURN_AT_LEAST = 3;
   private static final float RELEASE_WITHIN = 6.0F;
   static final Pattern HIT_LINE = Pattern.compile("^Your .+ hit (\\d+) enem(?:y|ies) for ");
   long hitSince = -1L;
   long strikeTick = -1L;
   final Map<Integer, ArrayDeque<Long>> unshown = new HashMap();
   private static final long SHOW_TICKS = 4L;
   final Map<Integer, Float> countedAt = new HashMap();
   final Map<Integer, Double> countedTagAt = new HashMap();
   final Map<Integer, Float> pressDrop = new HashMap();
   final Map<Integer, Double> pressTagDrop = new HashMap();
   private static final double TAG_MARGIN = 0.85;
   final Map<Integer, Float> seenHealth = new HashMap();
   final Map<Integer, Double> seenTag = new HashMap();
   final Map<Integer, Integer> seenFlash = new HashMap();
   final Map<Integer, Long> presumed = new HashMap();
   final Map<Integer, Double> tagAt = new HashMap();
   boolean walkGround;
   private static final int STRIKE_AHEAD_TICKS = 4;
   boolean prefiring;
   long prefireNext;
   private static final double PREFIRE_REACH = 16.0;
   private static final float PREFIRE_TOLERANCE = 6.0F;
   private static final int BAT_TICKS = 30;
   boolean arriveLook;
   private static final double ARRIVE_LOOK_TICKS = 3.0;
   private static final float LEGIT_SERVER_CAP = 50.0F;
   private static final float LEGIT_TRACK_CAP = 9.0F;

   Engagement(AutoClearModule clear) {
      this.clear = clear;
   }

   void reset() {
      this.prefireNext = -4611686018427387904L;
      this.prefiring = false;
      this.clumpLookedFrom = null;
      this.tagAt.clear();
      this.seenHealth.clear();
      this.seenTag.clear();
      this.seenFlash.clear();
      this.hitSince = -1L;
      this.strikeTick = -1L;
      this.presumed.clear();
      this.pressDrop.clear();
      this.unshown.clear();
      this.countedAt.clear();
      this.countedTagAt.clear();
      this.pressTagDrop.clear();
   }

   boolean focusAlive(ClientLevel level) {
      this.clear.focus.removeIf(id -> this.clear.skippedMobs.contains(id) || !MobTags.alive(level.getEntity(id)));
      return !this.clear.focus.isEmpty();
   }

   boolean focusFlying(ClientLevel level) {
      if (!this.focusAlive(level)) {
         return false;
      } else {
         for (int id : this.clear.focus) {
            if (!this.clear.inFlight.containsKey(id)) {
               return false;
            }
         }

         return true;
      }
   }

   void focusOn(List<Entity> seeds, List<Entity> mobs) {
      boolean fresh = !seeds.isEmpty() && !this.clear.focus.contains(((Entity)seeds.get(0)).getId());
      this.clear.focus.clear();
      List<Entity> open = new ArrayList();

      for (Entity seed : seeds) {
         if (this.clear.focus.add(seed.getId())) {
            open.add(seed);
         }
      }

      while (!open.isEmpty()) {
         Entity at = (Entity)open.remove(open.size() - 1);

         for (Entity mob : mobs) {
            if (!this.clear.focus.contains(mob.getId()) && mob.distanceToSqr(at) <= 16.0) {
               this.clear.focus.add(mob.getId());
               open.add(mob);
            }
         }
      }

      if (fresh) {
         Logger.info("auto clear clump, " + this.clear.focus.size() + " mobs at " + ((Entity)seeds.get(0)).blockPosition().toShortString());
      }
   }

   ArrowShot clumpShot(ClientLevel level, LocalPlayer self, Vec3 from, List<Entity> mobs, Set<Integer> skip, Vec3 moved, Vec3 carried, boolean moving) {
      this.clear.focusWait = false;
      if (!this.focusAlive(level)) {
         Vec3 heading = moved.horizontalDistanceSqr() > 0.0025000000000000005 ? moved : Vec3.directionFromRotation(0.0F, self.getYRot());
         ArrowShot first = moving
            ? ShotMath.nearestMovingShot(level, from, mobs, skip, heading, carried)
            : ShotMath.nearestArrowShot(level, from, MobTags.openable(from, mobs), skip, heading);
         if (first == null) {
            return null;
         } else {
            this.focusOn(List.of(first.target()), mobs);
            return moving
               ? first
               : new ArrowShot(first.target(), first.yaw(), first.pitch(), first.ticks(), this.clear.terminator.sideHits(level, from, first, mobs), false);
         }
      } else {
         List<ArrowShot> shots = new ArrayList();

         for (int id : this.clear.focus) {
            Entity mob = level.getEntity(id);
            if (skip.contains(id)) {
               this.clear.focusWait = this.clear.focusWait | this.clear.inFlight.containsKey(id);
            } else {
               ArrowShot shot = moving ? ShotMath.movingShot(level, from, mob, carried) : ShotMath.arrowShot(level, from, mob);
               if (shot != null) {
                  shots.add(shot);
               }
            }
         }

         if (shots.isEmpty()) {
            if (!moving) {
               return null;
            } else {
               Set<Integer> notFocus = new HashSet(skip);
               notFocus.addAll(this.clear.focus);
               Vec3 heading = moved.horizontalDistanceSqr() > 0.0025000000000000005 ? moved : Vec3.directionFromRotation(0.0F, self.getYRot());
               return ShotMath.nearestMovingShot(level, from, mobs, notFocus, heading, carried);
            }
         } else {
            this.clear.focusWait = false;
            ArrowShot best = null;
            double bestCost = Double.MAX_VALUE;

            for (ArrowShot shot : shots) {
               List<Entity> side = moving ? List.of() : this.clear.terminator.sideHits(level, from, shot, mobs);
               int extra = 0;
               if (!moving) {
                  for (float spread : new float[]{-5.0F, 5.0F}) {
                     if (ArrowAim.passesThrough(shot.target().getBoundingBox(), from, shot.yaw() + spread, shot.pitch(), shot.ticks() + 2.0)) {
                        extra++;
                     }
                  }
               }

               int useful = Math.min(1 + extra, this.hitsNeeded(shot.target())) - 1;
               double cost = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), shot.yaw(), shot.pitch()) - 30.0 * (side.size() + useful);
               if (best == null || cost < bestCost) {
                  best = new ArrowShot(shot.target(), shot.yaw(), shot.pitch(), shot.ticks(), side, false);
                  bestCost = cost;
               }
            }

            return best;
         }
      }
   }

   int hitsNeeded(Entity mob) {
      int needs = 1;
      if (this.clear.arrowDamage > 0.0 && mob instanceof LivingEntity living) {
         needs = Math.max(1, Math.min(3, (int)Math.ceil(living.getHealth() / this.clear.arrowDamage - 0.001)));
      }

      return Math.max(1, needs - (Integer)this.clear.arrowsOut.getOrDefault(mob.getId(), 0));
   }

   ArrowShot clumpBeam(ClientLevel level, LocalPlayer self, Vec3 eye, List<Entity> mobs, Set<Integer> skip) {
      if (this.focusAlive(level)) {
         List<Entity> clump = new ArrayList();

         for (Entity mob : mobs) {
            if (this.clear.focus.contains(mob.getId())) {
               clump.add(mob);
            }
         }

         return clump.isEmpty() ? null : this.clear.terminator.bestBeam(level, self, eye, clump, skip);
      } else {
         ArrowShot beam = this.clear.terminator.bestBeam(level, self, eye, MobTags.openable(eye, mobs), skip);
         if (beam != null) {
            this.focusOn(List.of(beam.target()), mobs);
         }

         return beam;
      }
   }

   private boolean leavesOnFinish(ClientLevel level, LocalPlayer self) {
      List<Entity> up = new ArrayList();
      int unknown = 0;
      int over = 0;

      for (int id : this.clear.struck) {
         Entity mob = level.getEntity(id);
         if (MobTags.alive(mob)) {
            if (!this.finishes(level, mob)) {
               if (!this.pressDrop.containsKey(id) && !this.pressTagDrop.containsKey(id)) {
                  unknown++;
               } else {
                  over++;
               }
            }

            up.add(mob);
         }
      }

      if (up.isEmpty()) {
         return false;
      } else {
         boolean reach = this.clear.inRange(self.position(), up).size() == up.size();

         for (Entity mob : up) {
            if (this.clear.unpredictable.contains(mob.getId()) || MobTags.miniboss(level, mob)) {
               return false;
            }

            if (AutoClearModule.serverRules && Math.hypot(mob.getX() - self.getX(), mob.getZ() - self.getZ()) > this.clear.radius() * 0.75) {
               reach = false;
            }
         }

         if (unknown <= 0 && over <= 0 && reach) {
            for (Entity mob : up) {
               this.presumed.put(mob.getId(), this.clear.clicker.tick() + 8L);
            }

            Logger.info("auto clear leaves on a finishing press, tick " + self.tickCount + ": " + this.healthLine(level, up));
            this.clear.stats.kills = this.clear.stats.kills + this.clear.struck.size();
            this.clear.spotPresses = 0;
            this.clear.lastSpot = null;
            this.clear.enter(AutoClearModule$Phase.PICK);
            return true;
         } else {
            if (this.clear.spotPresses >= 2) {
               Logger.info(
                  "auto clear stays for a press, tick "
                     + self.tickCount
                     + ": "
                     + up.size()
                     + " up, "
                     + over
                     + " with more left than a press takes, "
                     + unknown
                     + " with no take seen"
                     + (reach ? "" : ", some out of reach")
                     + ", weapon="
                     + this.clear.weaponName()
               );
            }

            return false;
         }
      }
   }

   private void seeDrops(ClientLevel level) {
      for (int id : this.clear.struck) {
         Entity mob = level.getEntity(id);
         Float was = (Float)this.clear.healthAt.get(id);
         if (was != null && mob instanceof LivingEntity living && living.isAlive() && living.getHealth() < was - 0.01F) {
            this.pressDrop.merge(id, was - living.getHealth(), Math::min);
         }

         Double tagWas = (Double)this.tagAt.get(id);
         double tag = mob == null ? Double.NaN : MobTags.tagHealth(level, mob);
         if (tagWas != null && !Double.isNaN(tag) && tag < tagWas) {
            this.pressTagDrop.merge(id, tagWas - tag, Math::min);
         }

         if (MobTags.alive(mob)) {
            this.countShown(level, mob);
         }
      }
   }

   void confirm(LocalPlayer self, ClientLevel level) {
      this.seeDrops(level);
      if (this.clear.strikeRoom != null
         && !this.clear.roomBook.groupLeft(level, new HashSet(this.clear.struck))
         && this.clear.roomBook.tickedSince(this.clear.strikeRoom.data().name())) {
         this.clear.stats.kills = this.clear.stats.kills + this.clear.struck.size();
         this.clear.spotPresses = 0;
         this.clear.onTheRun.reactNext();
         this.clear.enter(AutoClearModule$Phase.PICK);
      } else {
         if (this.clear.arms != AutoClearModule$Weapon.TERMINATOR && this.clear.style.visible) {
            List<Entity> up = new ArrayList();

            for (int id : this.clear.struck) {
               Entity mob = level.getEntity(id);
               if (MobTags.alive(mob)) {
                  up.add(mob);
               }
            }

            if (!this.clear.onTheRun.keepsMoving(level, up)) {
               up.clear();
            }

            if (!up.isEmpty()) {
               this.clear.onTheRun.drift(self, level, up, false);
               this.lookAtClump(self, up);
               if (this.clear.groundHead) {
                  this.groundAim(self);
               }
            }
         }

         if (this.clear.phaseTicks == 1) {
            this.clear.silentPresses = this.clear.clicker.landed() > this.clear.landedBefore ? 0 : this.clear.silentPresses + 1;
            if (this.clear.silentPresses >= 3) {
               this.clear.stop("the " + this.clear.weaponName() + " isn't going off; another module may be holding right click");
               return;
            }

            if (this.clear.silentPresses == 0
               && this.clear.arms != AutoClearModule$Weapon.TERMINATOR
               && !this.clear.hyperion.impactOnItsWay(self)
               && this.leavesOnFinish(level, self)) {
               return;
            }
         }

         int alive = 0;

         for (int idx : this.clear.struck) {
            if (MobTags.alive(level.getEntity(idx))) {
               alive++;
            }
         }

         if (alive == 0) {
            this.clear.onTheRun.reactNext();
            this.clear.stats.kills = this.clear.stats.kills + this.clear.struck.size();
            this.clear.spotPresses = 0;
            this.clear.lastSpot = null;
            this.clear.enter(AutoClearModule$Phase.PICK);
         } else {
            if (this.clear.arms != AutoClearModule$Weapon.TERMINATOR && !this.clear.hyperion.impactOnItsWay(self)) {
               List<Entity> up = new ArrayList();

               for (int idxx : this.clear.struck) {
                  Entity mob = level.getEntity(idxx);
                  if (MobTags.alive(mob)) {
                     up.add(mob);
                  }
               }

               if (this.clear.inRange(self.position(), up).isEmpty()) {
                  this.clear.stats.kills = this.clear.stats.kills + (this.clear.struck.size() - alive);
                  this.clear.spotPresses = 0;
                  Logger.info("auto clear goes after what it struck, out of reach now, tick " + self.tickCount);
                  this.clear.enter(AutoClearModule$Phase.PICK);
                  return;
               }
            }

            if (this.clear.strikeRoom != null && this.clear.roomStale > 1200) {
               this.clear.travel.giveUp(this.clear.strikeRoom, this.clear.liveMobs(level, this.clear.strikeRoom));
            } else {
               if (this.clear.spotPresses >= 4 && this.tookSomething(level)) {
                  this.clear.spotPresses = 1;
               }

               if (this.clear.spotPresses >= 6
                  || (this.clear.style.visible ? this.clear.phaseTicks < this.clear.onTheRun.pressEvery() || !this.progress(level) : this.clear.phaseTicks < 1)
                  )
                {
                  if (this.clear.phaseTicks >= 8) {
                     this.clear.stats.kills = this.clear.stats.kills + (this.clear.struck.size() - alive);
                     if (this.clear.spotPresses >= 4) {
                        for (int idxxx : this.clear.struck) {
                           if (MobTags.alive(level.getEntity(idxxx))) {
                              this.clear.skippedMobs.add(idxxx);
                           }
                        }

                        StringBuilder tags = new StringBuilder();

                        for (int idxxxx : this.clear.struck) {
                           Entity mob = level.getEntity(idxxxx);
                           if (MobTags.alive(mob)) {
                              tags.append(tags.isEmpty() ? "" : "; ")
                                 .append(MobTags.tagHealth(level, mob))
                                 .append('/')
                                 .append(mob instanceof LivingEntity living ? living.getHealth() : Float.NaN);
                           }
                        }

                        Logger.warn(
                           "auto clear skipped mobs a hit did not kill, count="
                              + alive
                              + " presses="
                              + this.clear.spotPresses
                              + " tag/health="
                              + tags
                              + " hitLine="
                              + (this.hitSince >= 0L)
                        );
                        LocalPlayer at = Minecraft.getInstance().player;
                        if (at != null) {
                           this.clear.unreachable.add(at.blockPosition());
                        }

                        this.clear.spotPresses = 0;
                        this.clear.enter(AutoClearModule$Phase.PICK);
                     } else {
                        this.clear.enter(AutoClearModule$Phase.STRIKE);
                     }
                  }
               } else {
                  this.clear.stats.kills = this.clear.stats.kills + (this.clear.struck.size() - alive);
                  this.clear.enter(AutoClearModule$Phase.STRIKE);
               }
            }
         }
      }
   }

   boolean groundAim(LocalPlayer self) {
      float[] away = self.level() instanceof ClientLevel level ? ClearGround.groundAway(level, self) : null;
      return away == null ? this.serverAim(self, self.getYRot(), 90.0F, 12.0F, true) : this.serverAim(self, away[0], away[1], 12.0F, false);
   }

   boolean serverAim(LocalPlayer self, float yaw, float pitch, float tolerance, boolean pitchOnly) {
      boolean sent = this.clear.groundHead
         && (pitchOnly ? Math.abs(pitch - this.groundPitch) : RotationUtils.angleBetween(this.groundYaw, this.groundPitch, yaw, pitch)) <= tolerance;
      if (!this.clear.groundHead) {
         this.groundYaw = self.getYRot();
         this.groundPitch = self.getXRot();
         this.groundHand.reset();
      }

      if (this.clear.style.visible) {
         if (this.clear.style == AutoClearModule$Type.LEGIT) {
            float dy = Mth.wrapDegrees(yaw - this.groundYaw);
            float dp = pitch - this.groundPitch;
            float length = (float)Math.hypot(dy, dp);
            if (length > 50.0F) {
               yaw = this.groundYaw + dy * 50.0F / length;
               pitch = this.groundPitch + dp * 50.0F / length;
            }
         }

         float[] next = this.groundHand.next(this.groundYaw, this.groundPitch, yaw, pitch, Style.FLICK);
         this.groundYaw = next[0];
         this.groundPitch = next[1];
      } else {
         this.groundYaw = yaw;
         this.groundPitch = pitch;
      }

      if (!SilentAim.set(RotationUtils.continuous(self, this.groundYaw), this.groundPitch, AutoClearModule.class)) {
         this.clear.groundHead = false;
         return this.clear.aimAt(self, yaw, pitch, tolerance);
      } else {
         this.clear.groundHead = true;
         return sent;
      }
   }

   void lookAtClump(LocalPlayer self, List<Entity> targets) {
      if (!self.blockPosition().equals(this.clumpLookedFrom) || this.clear.style.visible) {
         Vec3 middle = Vec3.ZERO;

         for (Entity mob : targets) {
            middle = middle.add(mob.getBoundingBox().getCenter());
         }

         middle = middle.scale(1.0 / targets.size());
         if (Math.hypot(middle.x - self.getX(), middle.z - self.getZ()) < 2.0) {
            this.clumpLookedFrom = self.blockPosition();
         } else {
            float[] look = RotationUtils.look(self.getEyePosition(), middle);
            float pitch = Mth.clamp(look[1], 5.0F, 35.0F);
            if (!this.clear.style.visible) {
               RotationUtils.face(self, look[0], pitch);
            } else {
               boolean drifting = this.clear.onTheRun.driftTo != null && this.clumpLookedFrom != null;
               boolean same = self.blockPosition().equals(this.clumpLookedFrom) || drifting;
               double off = RotationUtils.angleBetween(self.getYRot(), self.getXRot(), look[0], pitch);
               if (drifting && off > 3.0 && off <= 40.0 && this.clear.cameraStepTick != this.clear.clicker.tick()) {
                  this.clear.cameraStepTick = this.clear.clicker.tick();
                  float[] step = ClearGround.toward(self, look[0], pitch, 9.0F);
                  this.clear.hand.step(self, step[0], step[1], Style.FLICK);
               }

               if (same && (drifting ? off > 40.0 : targets.size() >= 3 && off > 60.0)) {
                  this.clumpLookedFrom = null;
                  same = false;
               }

               if (!same) {
                  this.clear.flick(self, look[0], pitch);
                  if (RotationUtils.angleBetween(self.getYRot(), self.getXRot(), look[0], pitch) > 3.0F) {
                     return;
                  }
               }
            }

            this.clumpLookedFrom = self.blockPosition();
         }
      }
   }

   void releaseGround(LocalPlayer self) {
      this.groundYaw = self.getYRot();
      if (this.clear.style.visible && Math.abs(this.groundPitch - self.getXRot()) > 6.0F) {
         float[] next = this.groundHand.next(this.groundYaw, this.groundPitch, this.groundYaw, self.getXRot(), Style.FLICK);
         this.groundPitch = this.clear.style == AutoClearModule$Type.LEGIT ? this.groundPitch + Mth.clamp(next[1] - this.groundPitch, -50.0F, 50.0F) : next[1];
         if (Math.abs(this.groundPitch - self.getXRot()) > 6.0F
            && SilentAim.set(RotationUtils.continuous(self, this.groundYaw), this.groundPitch, AutoClearModule.class)) {
            return;
         }
      }

      SilentAim.release(AutoClearModule.class);
      this.clear.groundHead = false;
   }

   private boolean progress(ClientLevel level) {
      if (this.hitSince >= 0L && this.hitSince >= this.strikeTick) {
         return true;
      } else {
         for (int id : this.clear.struck) {
            Entity mob = level.getEntity(id);
            if (!MobTags.alive(mob) || this.hurt(mob)) {
               return true;
            }
         }

         return false;
      }
   }

   void noteHealth(Entity mob) {
      if (mob instanceof LivingEntity living) {
         Float was = (Float)this.clear.healthAt.get(mob.getId());
         if (was != null && living.getHealth() < was - 0.01F) {
            this.pressDrop.merge(mob.getId(), was - living.getHealth(), Math::min);
         }

         this.clear.healthAt.put(mob.getId(), living.getHealth());
      }

      ClientLevel level = Minecraft.getInstance().level;
      double tag = level == null ? Double.NaN : MobTags.tagHealth(level, mob);
      if (Double.isNaN(tag)) {
         this.tagAt.remove(mob.getId());
      } else {
         Double tagWas = (Double)this.tagAt.get(mob.getId());
         if (tagWas != null && tag < tagWas) {
            this.pressTagDrop.merge(mob.getId(), tagWas - tag, Math::min);
         }

         this.tagAt.put(mob.getId(), tag);
      }

      if (level != null) {
         this.countShown(level, mob);
      }
   }

   private void countShown(ClientLevel level, Entity mob) {
      int id = mob.getId();
      int shown = 0;
      if (mob instanceof LivingEntity living) {
         float health = living.getHealth();
         Float at = (Float)this.countedAt.put(id, health);
         Float take = (Float)this.pressDrop.get(id);
         if (at != null && health < at - 0.01F) {
            shown = take != null && !(take <= 0.0F) ? Math.max(1, Math.round((at - health) / take)) : 1;
         }
      }

      double tag = MobTags.tagHealth(level, mob);
      if (!Double.isNaN(tag)) {
         Double at = (Double)this.countedTagAt.put(id, tag);
         Double take = (Double)this.pressTagDrop.get(id);
         if (shown == 0 && at != null && tag < at) {
            shown = take != null && !(take <= 0.0) ? (int)Math.max(1L, Math.round((at - tag) / take)) : 1;
         }
      }

      ArrayDeque<Long> presses = (ArrayDeque<Long>)this.unshown.get(id);
      if (presses != null) {
         for (int i = 0; i < shown && !presses.isEmpty(); i++) {
            presses.pollFirst();
         }

         while (!presses.isEmpty() && this.clear.clicker.tick() - presses.peekFirst() > 4L) {
            presses.pollFirst();
         }

         if (presses.isEmpty()) {
            this.unshown.remove(id);
         }
      }
   }

   boolean finishes(ClientLevel level, Entity mob) {
      if (!(mob instanceof LivingEntity living)) {
         return false;
      } else {
         int coming = 0;

         for (long pressed : (ArrayDeque)this.unshown.getOrDefault(mob.getId(), new ArrayDeque())) {
            if (this.clear.clicker.tick() - pressed <= 4L) {
               coming++;
            }
         }

         if (coming != 1) {
            return false;
         } else {
            Float atPress = (Float)this.clear.healthAt.get(mob.getId());
            if (atPress != null && living.getHealth() < atPress - 0.01F) {
               return false;
            } else {
               Double tagAtPress = (Double)this.tagAt.get(mob.getId());
               double tagNow = MobTags.tagHealth(level, mob);
               if (tagAtPress != null && !Double.isNaN(tagNow) && tagNow < tagAtPress) {
                  return false;
               } else {
                  Float drop = (Float)this.pressDrop.get(mob.getId());
                  if (drop != null && !AutoClearModule.serverRules) {
                     return living.getHealth() <= coming * drop + 0.01F;
                  } else {
                     double tag = MobTags.tagHealth(level, mob);
                     Double tagDrop = (Double)this.pressTagDrop.get(mob.getId());
                     return !Double.isNaN(tag) && tagDrop != null && tag <= 0.85 * coming * tagDrop;
                  }
               }
            }
         }
      }
   }

   private String healthLine(ClientLevel level, List<Entity> mobs) {
      StringBuilder out = new StringBuilder();

      for (Entity mob : mobs) {
         out.append(out.isEmpty() ? "" : "; ")
            .append(mob.blockPosition().toShortString())
            .append(" tag=")
            .append(String.format(Locale.ROOT, "%.0f", MobTags.tagHealth(level, mob)))
            .append(" tagTake=")
            .append(this.pressTagDrop.get(mob.getId()))
            .append(" health=")
            .append(mob instanceof LivingEntity living ? living.getHealth() : Float.NaN)
            .append(" take=")
            .append(this.pressDrop.get(mob.getId()))
            .append(" name=")
            .append(MobTags.tagName(level, mob));
      }

      return out.toString();
   }

   void noteEngaged(ClientLevel level) {
      long now = this.clear.clicker.tick();

      for (int id : this.clear.healthAt.keySet()) {
         Entity mob = level.getEntity(id);
         if (mob instanceof LivingEntity living && MobTags.alive(mob) && !this.clear.skippedMobs.contains(id)) {
            float health = living.getHealth();
            double tag = MobTags.tagHealth(level, mob);
            Float before = (Float)this.seenHealth.put(id, health);
            Double tagBefore = Double.isNaN(tag) ? (Double)this.seenTag.remove(id) : (Double)this.seenTag.put(id, tag);
            Integer flashBefore = (Integer)this.seenFlash.put(id, living.hurtTime);
            boolean fresh = before != null && health < before - 0.01F
               || tagBefore != null && !Double.isNaN(tag) && tag < tagBefore
               || flashBefore != null && living.hurtTime > flashBefore;
            if (fresh) {
               this.clear.engaged.put(id, now);
               Room room = ClearMap.roomOf(mob.blockPosition());
               if (ClearMap.sameRoom(room, this.clear.lastRoom) || ClearMap.sameRoom(room, this.clear.strikeRoom)) {
                  this.clear.roomStale = 0;
               }
            }
         } else if (this.seenHealth.remove(id) != null) {
            this.seenTag.remove(id);
            this.seenFlash.remove(id);
            this.clear.roomStale = 0;
         }
      }

      this.clear
         .engaged
         .entrySet()
         .removeIf(
            mark -> this.clear.skippedMobs.contains(mark.getKey())
               || now - (Long)mark.getValue() > 600L
               || level.getEntity((Integer)mark.getKey()) != null && !MobTags.alive(level.getEntity((Integer)mark.getKey()))
         );
   }

   private boolean tookSomething(ClientLevel level) {
      for (int id : this.clear.struck) {
         Entity mob = level.getEntity(id);
         if (!MobTags.alive(mob) || (Long)this.clear.engaged.getOrDefault(id, -4611686018427387904L) >= this.strikeTick) {
            return true;
         }
      }

      return false;
   }

   void settlePresumed(ClientLevel level, long now) {
      Iterator<Map$Entry<Integer, Long>> marks = this.presumed.entrySet().iterator();

      while (marks.hasNext()) {
         Map$Entry<Integer, Long> mark = (Map$Entry<Integer, Long>)marks.next();
         Entity mob = level.getEntity(mark.getKey());
         if (!MobTags.alive(mob)) {
            marks.remove();
         } else if (now > mark.getValue()) {
            marks.remove();
            this.clear.unpredictable.add(mark.getKey());
            this.clear.presumedSurvived = true;
            Logger.info(
               "auto clear a press it left on did not finish a mob, at=" + mob.blockPosition().toShortString() + ", " + this.healthLine(level, List.of(mob))
            );
         }
      }
   }

   boolean hurt(Entity mob) {
      if (mob instanceof LivingEntity living && living.hurtTime > 0) {
         return true;
      } else {
         Float was = (Float)this.clear.healthAt.get(mob.getId());
         if (was != null && mob instanceof LivingEntity living && living.getHealth() < was - 0.01F) {
            return true;
         } else {
            Double tagWas = (Double)this.tagAt.get(mob.getId());
            ClientLevel level = Minecraft.getInstance().level;
            return tagWas != null && level != null && MobTags.tagHealth(level, mob) < tagWas;
         }
      }
   }

   void groundOnTheWay(LocalPlayer self, ClientLevel level) {
      this.walkGround = false;
      if (this.clear.arms == AutoClearModule$Weapon.SCEPTRE && Autopilot.active() && this.clear.goal != Goal.DOOR && this.clear.goal != Goal.KEY) {
         List<Entity> mobs = this.clear.targetable(level, self);
         List<Entity> near = this.clear.inRange(self.position(), mobs);
         if (!near.isEmpty() || this.comesInReach(self, mobs)) {
            Integer slot = Hotbar.slotOfId(self, this.clear.weaponId());
            if (slot != null) {
               if (self.getInventory().getSelectedSlot() != slot) {
                  self.getInventory().setSelectedSlot(slot);
                  this.clear.swapTick = this.clear.clicker.tick();
               } else if (this.clear.clicker.tick() > this.clear.swapTick) {
                  this.walkGround = true;
                  if (this.groundAim(self) && !near.isEmpty()) {
                     if (this.clear.style != AutoClearModule$Type.LEGIT
                        || this.clear.clicker.tick() - this.strikeTick >= this.clear.onTheRun.pressEvery() && this.clear.clicker.tick() >= this.prefireNext) {
                        if (this.clear.clicker.click("the sceptre")) {
                           this.prefireNext = this.clear.clicker.tick() + this.clear.onTheRun.pressEvery();
                           this.clear.onTheRun.redrawLegitGap();
                           this.clear.stats.strikes++;
                           this.strikeTick = this.clear.clicker.tick();
                           this.clear.lastPressTick = this.clear.clicker.tick();
                           this.clear.lastPressAt = self.position();
                           this.clear.struck.clear();

                           for (Entity target : near) {
                              this.clear.struck.add(target.getId());
                              this.noteHealth(target);
                           }

                           if (self.tickCount - this.clear.onTheRun.moveStrikeLogged >= 10) {
                              this.clear.onTheRun.moveStrikeLogged = self.tickCount;
                              Logger.info(
                                 "auto clear strike on the move, tick "
                                    + self.tickCount
                                    + ", targets="
                                    + near.size()
                                    + " at="
                                    + self.blockPosition().toShortString()
                              );
                           }
                        }
                     }
                  } else {
                     if (!this.clear.clicker.holding()) {
                        this.clear.clicker.click("the sceptre");
                     }
                  }
               }
            }
         }
      }
   }

   boolean comesInReach(LocalPlayer self, List<Entity> mobs) {
      if (mobs.isEmpty()) {
         return false;
      } else {
         Vec3 step = new Vec3(self.getX() - self.xo, 0.0, self.getZ() - self.zo);
         if (step.lengthSqr() < 0.01) {
            return false;
         } else {
            for (int tick = 1; tick <= 4; tick++) {
               if (!this.clear.inRange(self.position().add(step.scale(tick)), mobs).isEmpty()) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   void prefire(LocalPlayer self, ClientLevel level) {
      this.prefiring = false;
      if (this.clear.arms == AutoClearModule$Weapon.SCEPTRE
         && this.clear.style.walks()
         && this.clear.goal == Goal.MOB
         && Autopilot.active()
         && this.clear.onTheRun.transmit == OnTheRun$Transmit.NONE) {
         List<Entity> group = new ArrayList();
         Vec3 centre = Vec3.ZERO;

         for (Entity mob : this.clear.targetable(level, self)) {
            if (this.clear.walkGroup.contains(mob.getId())) {
               group.add(mob);
               centre = centre.add(mob.getBoundingBox().getCenter());
            }
         }

         if (!group.isEmpty() && this.clear.inRange(self.position(), group).isEmpty()) {
            centre = centre.scale(1.0 / group.size());
            Vec3 eye = self.getEyePosition();
            if (!(eye.distanceTo(centre) > 16.0) && level.clip(new ClipContext(eye, centre, Block.COLLIDER, Fluid.NONE, self)).getType() == Type.MISS) {
               Integer slot = Hotbar.slotOfId(self, this.clear.weaponId());
               if (slot != null) {
                  this.prefiring = true;
                  float[] look = RotationUtils.look(eye, centre);
                  this.clear.flick(self, look[0], look[1]);
                  if (self.getInventory().getSelectedSlot() != slot) {
                     self.getInventory().setSelectedSlot(slot);
                     this.clear.swapTick = this.clear.clicker.tick();
                  } else if (this.clear.clicker.tick() > this.clear.swapTick && this.clear.clicker.tick() >= this.prefireNext && !self.isShiftKeyDown()) {
                     if (RotationUtils.angleBetween(self.getYRot(), self.getXRot(), look[0], look[1]) > 6.0F) {
                        if (!this.clear.clicker.holding()) {
                           this.clear.clicker.click("the sceptre");
                        }
                     } else {
                        Vec3 burst = this.batBurst(level, self, centre, group);
                        List<Entity> caught = burst == null ? List.of() : this.clear.inRange(burst, group);
                        if (!caught.isEmpty()) {
                           if (this.clear.clicker.click("the sceptre")) {
                              this.prefireNext = this.clear.clicker.tick() + this.clear.onTheRun.pressEvery();
                              this.clear.onTheRun.redrawLegitGap();
                              this.clear.stats.strikes++;
                              this.clear.stats.prefires++;

                              for (Entity target : caught) {
                                 this.noteHealth(target);
                              }

                              if (self.tickCount - this.clear.onTheRun.moveStrikeLogged >= 10) {
                                 this.clear.onTheRun.moveStrikeLogged = self.tickCount;
                                 Logger.info(
                                    String.format(
                                       Locale.ROOT,
                                       "auto clear fires a bat ahead, tick %d, %.1f from its group, %d to catch at %s",
                                       self.tickCount,
                                       eye.distanceTo(centre),
                                       caught.size(),
                                       BlockPos.containing(burst).toShortString()
                                    )
                                 );
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private Vec3 batBurst(ClientLevel level, LocalPlayer self, Vec3 aim, List<Entity> mobs) {
      Vec3 eye = self.getEyePosition();
      Vec3 bat = eye.subtract(0.0, 0.65, 0.0);
      Vec3 pace = new Vec3(self.getDeltaMovement().x, 0.0, self.getDeltaMovement().z);
      double toGoal = this.clear.goalPos == null ? 0.0 : Math.max(0.0, ClearGround.distanceTo(self, this.clear.goalPos) - 1.0);
      int stopAt = pace.length() < 0.001 ? 0 : (int)Math.floor(toGoal / pace.length());
      double reach = this.clear.radius();
      List<LivingEntity> all = level.getEntitiesOfClass(
         LivingEntity.class,
         new AABB(eye, aim).inflate(2.0),
         entity -> entity != self && !(entity instanceof Player) && !(entity instanceof ArmorStand) && !(entity instanceof Bat) && entity.isAlive()
      );

      for (int t = 1; t <= 30; t++) {
         Vec3 from = eye.add(pace.scale(Math.min(t, stopAt)));
         Vec3 way = aim.subtract(from);
         if (way.lengthSqr() < 1.0E-4) {
            return bat;
         }

         boolean ground = false;

         for (Entity mob : mobs) {
            if (Math.hypot(mob.getX() - from.x, mob.getZ() - from.z) <= reach) {
               ground = true;
               break;
            }
         }

         Vec3 next = bat.add(ground ? new Vec3(0.0, -1.0, 0.0) : way.normalize());
         AABB near = new AABB(next, next).inflate(1.0);

         for (LivingEntity mobx : all) {
            if (mobx.getBoundingBox().intersects(near)) {
               return next;
            }
         }

         BlockPos block = BlockPos.containing(next);
         if (!level.getBlockState(block).getCollisionShape(level, block).isEmpty()) {
            return next;
         }

         bat = next;
      }

      return null;
   }

   void arriving(LocalPlayer self, List<Entity> mobs, int needed) {
      if (!this.arriveLook) {
         if (this.clear.onTheRun.transmit != OnTheRun$Transmit.NONE) {
            return;
         }

         Vec3 step = ClearGround.moved(self);
         double flat = Math.hypot(step.x, step.z);
         Vec3 ahead = flat > 2.5 ? self.position() : self.position().add(step.x * 3.0, 0.0, step.z * 3.0);
         if (this.clear.inRange(ahead, mobs).size() < needed) {
            return;
         }

         this.arriveLook = true;
      }

      Integer slot = Hotbar.slotOfId(self, this.clear.weaponId());
      if (slot != null) {
         if (self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
            this.clear.swapTick = this.clear.clicker.tick();
         }

         this.groundAim(self);
         if (!this.clear.clicker.holding()) {
            this.clear.clicker.click(this.clear.arms == AutoClearModule$Weapon.SCEPTRE ? "the sceptre" : "the hyperion");
         }
      }
   }
}
