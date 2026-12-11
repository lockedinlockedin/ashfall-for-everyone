package com.notmeower.client.impl.modules.dungeons;

import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Goal;
import com.notmeower.client.impl.modules.dungeons.AutoClearModule.Spot;
import com.notmeower.client.impl.modules.dungeons.ShotMath.ArrowShot;
import com.notmeower.client.impl.utils.ArrowAim;
import com.notmeower.client.impl.utils.Hotbar;
import com.notmeower.client.impl.utils.RotationUtils;
import com.notmeower.client.impl.utils.StarredTracker;
import com.notmeower.client.mixin.AccessorGui;
import com.notmeower.client.mixin.AccessorMinecraft;
import com.notmeower.client.pathfind.Autopilot;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map$Entry;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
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
final class TerminatorShots {
   private final AutoClearModule clear;
   private static final int RUN_HOLD_TICKS = 8;
   private int runHold;
   static final double ARROW_REACH = 40.0;
   private static final int FLIGHT_MARGIN = 4;
   static final double ARC_MARGIN = 0.1;
   private static final int MISSES_PER_SPOT = 2;
   private static final double NOCK_MOVED = 0.2;
   private static final int SPOTS_SCORED = 24;
   static final double SALVATION_RANGE = 32.0;
   private static final int SALVATION_PIERCE = 5;
   private static final String SALVATION_READY = "T3!";
   private long nockedTick;
   private boolean nockedCharged;
   private Vec3 nockedFrom = Vec3.ZERO;
   boolean volleySpent;
   boolean finalPress;

   TerminatorShots(AutoClearModule clear) {
      this.clear = clear;
   }

   boolean runAndGun(LocalPlayer self, ClientLevel level) {
      if (this.clear.arms == AutoClearModule$Weapon.TERMINATOR
         && Autopilot.active()
         && "speed".equals(Autopilot.walkerStyle())
         && Minecraft.getInstance().screen == null) {
         this.runTerminator(self, level);
         return true;
      } else {
         this.clear.runShot = null;
         return false;
      }
   }

   private void runTerminator(LocalPlayer self, ClientLevel level) {
      Minecraft minecraft = Minecraft.getInstance();
      long now = this.clear.clicker.tick();
      Integer slot = Hotbar.slotOfId(self, this.clear.weaponId());
      if (slot == null) {
         this.clear.runShot = null;
      } else {
         if (self.getInventory().getSelectedSlot() != slot) {
            self.getInventory().setSelectedSlot(slot);
            this.clear.swapTick = now;
         }

         boolean charged = this.salvationReady(minecraft);
         if (this.clear.onTheRun.tankStrafe && this.clear.runShot == null) {
            Entity tank = this.clear.onTheRun.tankTarget(level, self);
            if (tank != null) {
               Vec3 from = ArrowAim.launchPoint(self);
               Vec3 centre = tank.getBoundingBox().getCenter();
               double[] still = ArrowAim.solve(from, centre, 3.0);
               double[] moving = still == null ? null : ArrowAim.solveCarried(from, ArrowAim.lead(tank, still[1]), ClearGround.carried(self));
               int why = this.shotEnough(level).contains(tank.getId())
                  ? 0
                  : (
                     still == null
                        ? 1
                        : (
                           moving == null
                              ? 2
                              : (
                                 !ArrowAim.clearArc(level, from, Mth.wrapDegrees((float)moving[0]), moving[1], moving[2], 0.1, ClearGround.carried(self))
                                    ? 3
                                    : 4
                              )
                        )
                  );
               this.clear.onTheRun.noShotWhy[why]++;
            }
         }

         if (this.clear.onTheRun.tankStrafe || this.clear.phase == AutoClearModule$Phase.STRIKE) {
            int why = this.clear.runShot == null
               ? 0
               : (
                  this.clear.runShot.beam() && !charged
                     ? 1
                     : (
                        now >= this.clear.nextShot && now > this.clear.swapTick
                           ? (
                              MobTags.alive(this.clear.runShot.target()) && !this.shotEnough(level).contains(this.clear.runShot.target().getId())
                                 ? (!this.landsNow(level, self, this.clear.runShot) ? 4 : 5)
                                 : 3
                           )
                           : 2
                     )
               );
            this.clear.onTheRun.runRefusals[why]++;
         }

         if (this.clear.runShot != null
            && (!this.clear.runShot.beam() || charged)
            && now >= this.clear.nextShot
            && now > this.clear.swapTick
            && MobTags.alive(this.clear.runShot.target())
            && !this.shotEnough(level).contains(this.clear.runShot.target().getId())
            && this.landsNow(level, self, this.clear.runShot)) {
            ArrowShot shot = this.clear.runShot;
            this.clear.runShot = null;
            this.loose(minecraft, self, shot, now);
            charged = this.salvationReady(minecraft);
         }

         Vec3 moved = ClearGround.moved(self);
         Vec3 carried = ClearGround.carried(self);
         if (self.onGround() && !Autopilot.active()) {
            moved = new Vec3(moved.x * 0.546, moved.y, moved.z * 0.546);
            carried = new Vec3(carried.x * 0.546, carried.y, carried.z * 0.546);
         }

         Vec3 from = ArrowAim.launchPoint(self).add(moved);
         Vec3 eye = self.getEyePosition().add(moved);
         Set<Integer> skip = this.shotEnough(level);
         ArrowShot next = null;
         if (this.clear.runShot != null
            && this.clear.runShot.beam() == charged
            && MobTags.alive(this.clear.runShot.target())
            && !skip.contains(this.clear.runShot.target().getId())) {
            next = charged
               ? this.beamAt(level, self, eye, this.clear.runShot.target())
               : ShotMath.movingShot(level, from, this.clear.runShot.target(), carried);
         }

         if (next == null) {
            List<Entity> mobs = this.mobsInReach(level, self);
            next = charged ? this.clear.engagement.clumpBeam(level, self, eye, mobs, skip) : null;
            if (next == null) {
               next = this.clear.engagement.clumpShot(level, self, from, mobs, skip, moved, carried, true);
            }

            if (next == null && this.clear.focusWait) {
               for (int id : this.clear.focus) {
                  Entity mob = level.getEntity(id);
                  ArrowShot hold = MobTags.alive(mob) ? ShotMath.movingShot(level, from, mob, carried) : null;
                  if (hold != null) {
                     next = hold;
                     break;
                  }
               }
            }
         }

         if (next != null) {
            this.runHold = 0;
         } else if (this.clear.runShot != null && MobTags.alive(this.clear.runShot.target()) && ++this.runHold <= 8) {
            next = this.clear.runShot;
         }

         this.clear.runShot = next;
         if (next != null) {
            if (this.clear.style.visible) {
               this.clear.flick(self, next.yaw(), next.pitch());
            } else {
               RotationUtils.face(self, next.yaw(), next.pitch());
            }
         }
      }
   }

   private boolean landsNow(ClientLevel level, LocalPlayer self, ArrowShot shot) {
      Entity target = shot.target();
      if (shot.beam()) {
         return ShotMath.beamHits(level, self, target);
      } else {
         Vec3 from = ArrowAim.launchPoint(self);
         Vec3 carried = ClearGround.carried(self);
         return ArrowAim.passesThrough(target.getBoundingBox(), from, self.getYRot(), self.getXRot(), shot.ticks() + 2.0, carried)
            && ArrowAim.clearArc(level, from, self.getYRot(), self.getXRot(), shot.ticks(), 0.1, carried);
      }
   }

   private ArrowShot beamAt(ClientLevel level, LocalPlayer self, Vec3 eye, Entity mob) {
      return this.bestBeam(level, self, eye, List.of(mob), Set.of());
   }

   void volley(LocalPlayer self, ClientLevel level) {
      Minecraft minecraft = Minecraft.getInstance();
      long now = this.clear.clicker.tick();
      if (minecraft.screen != null) {
         this.clear.nocked = null;
      } else {
         Integer slot = Hotbar.slotOfId(self, this.clear.weaponId());
         if (slot == null) {
            this.clear.stop("the Terminator isn't on your hotbar any more");
         } else {
            if (self.getInventory().getSelectedSlot() != slot) {
               self.getInventory().setSelectedSlot(slot);
               this.clear.swapTick = now;
            }

            if ((this.clear.nocked == null || this.clear.onTheRun.tankStrafe || this.clear.style.walks()) && self.onGround() && !ClearGround.still(self)) {
               this.clear.nocked = null;
               this.runTerminator(self, level);
            } else {
               Vec3 from = ArrowAim.launchPoint(self);
               boolean canClick = now > this.clear.swapTick && ClearGround.still(self);
               boolean charged = this.salvationReady(minecraft);
               if (this.clear.nocked != null) {
                  if (MobTags.alive(this.clear.nocked.target())
                     && charged
                     && !this.nockedCharged
                     && !this.clear.nocked.beam()
                     && ShotMath.beamHits(level, self, this.clear.nocked.target())) {
                     this.clear.nocked = new ArrowShot(this.clear.nocked.target(), self.getYRot(), self.getXRot(), 0.0, List.of(), true);
                     this.nockedCharged = true;
                  }

                  if (MobTags.alive(this.clear.nocked.target())
                     && charged == this.nockedCharged
                     && !(from.distanceToSqr(this.nockedFrom) > 0.04000000000000001)) {
                     double far = this.clear.nocked.target().position().distanceTo(self.position());
                     if (this.clear.nocked.beam()) {
                        for (Entity other : this.clear.nocked.side()) {
                           far = Math.max(far, other.position().distanceTo(self.position()));
                        }
                     }

                     boolean onIt = this.clear.style.visible
                        ? this.clear.aimAt(self, this.clear.nocked.yaw(), this.clear.nocked.pitch(), ClearMap.within(far))
                        : now > this.nockedTick;
                     if (onIt && canClick && now >= this.clear.nextShot) {
                        ArrowShot shot = this.clear.nocked;
                        this.clear.nocked = null;
                        this.loose(minecraft, self, shot, now);
                     }

                     return;
                  }

                  this.clear.nocked = null;
               }

               List<Entity> mobs = this.mobsInReach(level, self);
               Set<Integer> skip = this.notToShoot(level, self);
               this.volleySpent = this.volleySpent | this.spent(level, from, mobs, skip, charged);
               if (now < this.clear.nextShot - (this.clear.style.visible ? 3 : 1)) {
                  if (!charged && !this.clear.engagement.focusAlive(level) && !ShotMath.anyArrowShot(level, from, mobs, skip) && ClearGround.still(self)) {
                     this.clear.onTheRun.reactNext();
                     this.clear.enter(AutoClearModule$Phase.PICK);
                  }
               } else {
                  ArrowShot next = charged ? this.clear.engagement.clumpBeam(level, self, self.getEyePosition(), mobs, skip) : null;
                  if (next == null) {
                     next = this.clear.engagement.clumpShot(level, self, from, mobs, skip, Vec3.ZERO, Vec3.ZERO, false);
                  }

                  if (next == null) {
                     if (!this.clear.focusWait && ClearGround.still(self)) {
                        this.clear.onTheRun.reactNext();
                        this.clear.enter(AutoClearModule$Phase.PICK);
                     }
                  } else {
                     this.clear.nocked = next;
                     this.nockedCharged = charged;
                     this.nockedTick = now;
                     this.nockedFrom = from;
                     this.clear.onTarget = 0;
                     if (!this.clear.style.visible) {
                        RotationUtils.face(self, this.clear.nocked.yaw(), this.clear.nocked.pitch());
                     }
                  }
               }
            }
         }
      }
   }

   private boolean spent(ClientLevel level, Vec3 from, List<Entity> mobs, Set<Integer> skip, boolean charged) {
      if (ShotMath.anyArrowShot(level, from, mobs, skip)) {
         return false;
      } else {
         for (int id : this.clear.focus) {
            if (!skip.contains(id) && MobTags.alive(level.getEntity(id))) {
               return false;
            }
         }

         return true;
      }
   }

   private void loose(Minecraft minecraft, LocalPlayer self, ArrowShot shot, long now) {
      boolean casting = this.salvationReady(minecraft);
      this.clear.swung = false;
      this.clear.clicking = true;

      try {
         ((AccessorMinecraft)minecraft).ashfall$startAttack();
      } finally {
         this.clear.clicking = false;
      }

      if (!this.clear.swung) {
         if (++this.clear.silentPresses >= 3) {
            this.clear.stop("the Terminator isn't going off; another module may be holding left click");
         }
      } else {
         this.clear.silentPresses = 0;
         this.clear.stats.strikes++;
         this.clear.onTheRun.lastLoose = now;
         this.clear.lastPressTick = now;
         this.clear.lastPressAt = self.position();
         if (casting) {
            this.clear.salvationSpent = true;
            this.clear.stats.salvations++;
         }

         this.clear.nextShot = now + this.clear.shotInterval + (this.clear.style == AutoClearModule$Type.LEGIT ? ThreadLocalRandom.current().nextInt(2) : 0);
         long until = now + (long)Math.ceil(shot.ticks()) + 4L;
         this.clear.inFlight.put(shot.target().getId(), until);
         this.clear.arrowsOut.merge(shot.target().getId(), ShotMath.arrowsOn(self, shot), Integer::sum);
         this.clear.aimed.add(shot.target().getId());
         this.clear.engagement.noteHealth(shot.target());

         for (Entity side : shot.side()) {
            this.clear.inFlight.putIfAbsent(side.getId(), until);
            this.clear.engagement.noteHealth(side);
         }

         Logger.info(
            String.format(
               Locale.ROOT,
               "auto clear %s, tick %d, at=%s target=%s %.1f off, yaw %.2f pitch %.2f, flight=%.1f ticks, side=%d, room=%s",
               shot.beam() ? "salvation" : (casting ? "salvation on an arrow heading" : "shot"),
               self.tickCount,
               self.blockPosition().toShortString(),
               shot.target().blockPosition().toShortString(),
               shot.target().position().distanceTo(self.position()),
               self.getYRot(),
               self.getXRot(),
               shot.ticks(),
               shot.side().size(),
               this.clear.strikeRoom == null ? "?" : this.clear.strikeRoom.data().name()
            )
         );
      }
   }

   void settleArrows(ClientLevel level, long now) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (self != null) {
         this.notFromHere(self);
      }

      Iterator<Map$Entry<Integer, Long>> marks = this.clear.inFlight.entrySet().iterator();

      while (marks.hasNext()) {
         Map$Entry<Integer, Long> mark = (Map$Entry<Integer, Long>)marks.next();
         int id = mark.getKey();
         Entity shotAt = level.getEntity(id);
         if (!MobTags.alive(shotAt)) {
            this.clear.stats.kills++;
            this.clear.aimed.remove(id);
            this.clear.healthAt.remove(id);
            this.clear.arrowsOut.remove(id);
            marks.remove();
         } else if (!this.clear.engagement.hurt(shotAt)) {
            if (now > mark.getValue()) {
               marks.remove();
               this.clear.healthAt.remove(id);
               this.clear.arrowsOut.remove(id);
               if (this.clear.aimed.remove(id)) {
                  int missed = (Integer)this.clear.arrowMisses.merge(id, 1, Integer::sum);
                  Entity mob = level.getEntity(id);
                  BlockPos at = mob == null ? BlockPos.ZERO : mob.blockPosition();
                  if (missed >= 4) {
                     this.clear.skippedMobs.add(id);
                     Logger.warn("auto clear skipped a mob arrows did not kill from two spots, at=" + at.toShortString());
                  } else if (missed % 2 == 0) {
                     this.clear.notFromHere.add(id);
                     Logger.info("auto clear will shoot a mob from somewhere else, at=" + at.toShortString());
                  }
               }
            }
         } else {
            float health = ((LivingEntity)shotAt).getHealth();
            float drop = (Float)this.clear.healthAt.get(id) - health;
            if (this.clear.aimed.contains(id) && (this.clear.arrowDamage <= 0.0 || drop >= this.clear.arrowDamage * 0.5)) {
               this.clear.arrowDamage = this.clear.arrowDamage <= 0.0 ? drop : Math.min(this.clear.arrowDamage, drop);
            }

            this.clear.healthAt.put(id, health);
            this.clear.aimed.remove(id);
            if ((Integer)this.clear.arrowsOut.merge(id, -1, Integer::sum) <= 0) {
               this.clear.arrowsOut.remove(id);
               this.clear.healthAt.remove(id);
               marks.remove();
            }
         }
      }
   }

   Set<Integer> notToShoot(ClientLevel level, LocalPlayer self) {
      Set<Integer> skip = this.shotEnough(level);
      skip.addAll(this.notFromHere(self));
      return skip;
   }

   private Set<Integer> shotEnough(ClientLevel level) {
      Set<Integer> out = new HashSet();

      for (int id : this.clear.inFlight.keySet()) {
         Entity mob = level.getEntity(id);
         int needs = 1;
         if (this.clear.arrowDamage > 0.0 && mob instanceof LivingEntity living) {
            needs = Math.max(1, Math.min(3, (int)Math.ceil(living.getHealth() / this.clear.arrowDamage - 0.001)));
         }

         if ((Integer)this.clear.arrowsOut.getOrDefault(id, 1) >= needs) {
            out.add(id);
         }
      }

      return out;
   }

   List<Entity> mobsInReach(ClientLevel level, LocalPlayer self) {
      List<Entity> out = new ArrayList();
      double reach = 1600.0;

      for (int id : StarredTracker.starred().keySet()) {
         if (!this.clear.skippedMobs.contains(id)) {
            Entity mob = level.getEntity(id);
            if (MobTags.alive(mob)
               && mob.distanceToSqr(self) <= reach
               && ClearMap.roomOf(mob.blockPosition()) != null
               && !this.clear.roomBook.offFloor(id, mob.getY())
               && !this.clear.roomBook.doneOnTheMap(id, ClearMap.roomOf(mob.blockPosition()))) {
               out.add(mob);
            }
         }
      }

      return out;
   }

   List<Entity> sideHits(ClientLevel level, Vec3 from, ArrowShot shot, List<Entity> mobs) {
      List<Entity> out = new ArrayList(4);
      Vec3 aimed = shot.target().getBoundingBox().getCenter();
      double targetFlat = Math.hypot(aimed.x - from.x, aimed.z - from.z);

      for (float spread : new float[]{-5.0F, 0.0F, 5.0F}) {
         float yaw = shot.yaw() + spread;
         List<Entity> line = new ArrayList();
         List<Double> flats = new ArrayList();

         for (Entity mob : mobs) {
            if (mob != shot.target() && !out.contains(mob) && !this.clear.inFlight.containsKey(mob.getId())) {
               Vec3 centre = mob.getBoundingBox().getCenter();
               double flat = Math.hypot(centre.x - from.x, centre.z - from.z);
               if (!(flat > 40.0)
                  && (spread != 0.0F || !(flat <= targetFlat))
                  && !(Math.abs(Mth.wrapDegrees(RotationUtils.look(from, centre)[0] - yaw)) > 15.0F)) {
                  double[] there = ArrowAim.fly(shot.pitch(), flat + 1.0, 3.0);
                  double[] before = ArrowAim.fly(shot.pitch(), Math.max(flat - 1.0, 0.1), 3.0);
                  if (there != null
                     && before != null
                     && ArrowAim.passesThrough(mob.getBoundingBox(), from, yaw, shot.pitch(), there[1])
                     && ArrowAim.clearArc(level, from, yaw, shot.pitch(), before[1], 0.1)) {
                     int at = 0;

                     while (at < flats.size() && flats.get(at) < flat) {
                        at++;
                     }

                     line.add(at, mob);
                     flats.add(at, flat);
                  }
               }
            }
         }

         for (int i = 0; i < line.size(); i++) {
            Entity mobx = (Entity)line.get(i);
            boolean whole = spread != 0.0F && i == 0;
            if (whole || this.clear.engagement.hitsNeeded(mobx) <= 1 && this.isOneArrowMob(mobx)) {
               out.add(mobx);
            }
         }
      }

      return out;
   }

   private boolean isOneArrowMob(Entity mob) {
      return mob instanceof LivingEntity
         && mob.level() instanceof ClientLevel level
         && !MobTags.miniboss(level, mob)
         && !this.clear.healthAt.containsKey(mob.getId());
   }

   boolean salvationReady(Minecraft minecraft) {
      Component bar = minecraft.gui instanceof AccessorGui gui && gui.ashfall$getOverlayMessageTime() > 0 ? gui.ashfall$getOverlayMessage() : null;
      boolean ready = bar != null && ChatFormatting.stripFormatting(bar.getString()).contains("T3!");
      if (!ready) {
         this.clear.salvationSpent = false;
      }

      return ready && !this.clear.salvationSpent;
   }

   ArrowShot bestBeam(ClientLevel level, LocalPlayer self, Vec3 eye, List<Entity> mobs, Set<Integer> skip) {
      ArrowShot best = null;
      double bestDistance = Double.MAX_VALUE;

      for (Entity aim : mobs) {
         if (!skip.contains(aim.getId())) {
            Vec3 centre = aim.getBoundingBox().getCenter();
            double distance = centre.distanceTo(eye);
            if (!(distance > 32.0) && !(distance < 0.001)) {
               Vec3 end = eye.add(centre.subtract(eye).scale(32.0 / distance));
               BlockHitResult wall = level.clip(new ClipContext(eye, end, Block.COLLIDER, Fluid.NONE, self));
               double reach = wall.getType() == Type.MISS ? 32.0 : wall.getLocation().distanceTo(eye);
               List<Entity> onLine = new ArrayList();
               Map<Entity, Double> at = new HashMap();

               for (LivingEntity body : level.getEntitiesOfClass(
                  LivingEntity.class,
                  new AABB(eye, end).inflate(1.0),
                  entity -> !(entity instanceof Player) && !(entity instanceof ArmorStand) && entity.isAlive()
               )) {
                  Optional<Vec3> entry = body.getBoundingBox().clip(eye, end);
                  if (entry.isPresent() && ((Vec3)entry.get()).distanceTo(eye) <= reach) {
                     onLine.add(body);
                     at.put(body, ((Vec3)entry.get()).distanceTo(eye));
                  }
               }

               onLine.sort(Comparator.comparingDouble(at::get));
               if (onLine.size() > 5) {
                  onLine = onLine.subList(0, 5);
               }

               if (onLine.contains(aim)) {
                  List<Entity> side = new ArrayList();

                  for (Entity bodyx : onLine) {
                     if (bodyx != aim && mobs.contains(bodyx) && !skip.contains(bodyx.getId())) {
                        side.add(bodyx);
                     }
                  }

                  if (best == null || side.size() > best.side().size() || side.size() == best.side().size() && distance < bestDistance) {
                     float[] look = RotationUtils.look(eye, centre);
                     best = new ArrowShot(aim, look[0], look[1], 0.0, side, true);
                     bestDistance = distance;
                  }
               }
            }
         }
      }

      return best;
   }

   Spot arrowSpot(ClientLevel level, LocalPlayer self, List<Entity> mobs) {
      List<Entity> wanted = new ArrayList();

      for (Entity mob : mobs) {
         if (!this.clear.inFlight.containsKey(mob.getId())) {
            wanted.add(mob);
         }
      }

      Vec3 here = self.position();
      wanted.sort(Comparator.comparingDouble(mobx -> mobx.distanceToSqr(here)));
      double eyeHeight = self.getEyeHeight();
      BlockPos standing = self.blockPosition();

      for (Entity mobx : wanted) {
         Spot best = null;
         int scored = 0;
         Vec3 middle = Vec3.ZERO;
         int round = 0;

         for (Entity other : wanted) {
            if (other.distanceToSqr(mobx) <= 36.0) {
               middle = middle.add(other.position());
               round++;
            }
         }

         middle = middle.scale(1.0 / round);

         for (BlockPos feet : this.clear.standableNear(level, mobx.blockPosition(), mobs, middle)) {
            if (!feet.equals(standing) && !(here.distanceTo(Vec3.atBottomCenterOf(feet)) <= this.clear.travel.nearEnough(Goal.MOB))) {
               Vec3 from = ArrowAim.launchPoint(Vec3.atBottomCenterOf(feet), eyeHeight);
               if (ShotMath.arrowShot(level, from, mobx) != null) {
                  List<Entity> seen = new ArrayList();

                  for (Entity otherx : wanted) {
                     if (otherx == mobx || ShotMath.arrowShot(level, from, otherx) != null) {
                        seen.add(otherx);
                     }
                  }

                  if (best == null || seen.size() > best.hits()) {
                     best = new Spot(feet, seen, mobx);
                  }

                  if (++scored >= 24 || seen.size() == wanted.size()) {
                     break;
                  }
               }
            }
         }

         if (best != null) {
            return best;
         }
      }

      return null;
   }

   private Set<Integer> notFromHere(LocalPlayer self) {
      BlockPos standing = self.blockPosition();
      if (!standing.equals(this.clear.notFromHereSpot)) {
         this.clear.notFromHere.clear();
         this.clear.notFromHereSpot = standing;
      }

      return this.clear.notFromHere;
   }
}
