package com.notmeower.client.impl.modules.combat;

import com.notmeower.client.commons.Chat;
import com.notmeower.client.commons.Logger;
import com.notmeower.client.impl.modules.combat.BlockAudit.Context;
import com.notmeower.client.impl.modules.combat.BlockAudit.Hit;
import com.notmeower.client.impl.modules.combat.BlockAudit.Snapshot;
import com.notmeower.client.impl.modules.combat.BlockAudit.Unjudged;
import com.notmeower.client.mixin.AccessorLivingEntity;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.Include;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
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
public final class BlockAudit {
   private static final long ANSWER_SLACK_MS = 250L;
   private static final long HURT_COOLDOWN_MS = 500L;
   private static final int FRESH_TICKS = 60;
   private static final long HEALTH_WINDOW_MS = 300L;
   private static final long DROP_AFTER_ATTACK_SLACK_MS = 150L;
   private static final long SUMMARY_EVERY_MS = 5000L;
   private static final int MAX_SEEN = 256;
   private final String owner;
   private boolean wireUsing;
   private long lastAttackAt;
   private long lastUseAt;
   private int raisesSent;
   private int releasesSent;
   private Boolean serverUsing;
   private long serverUsingSince;
   private int serverConfirms;
   private long confirmLatencySum;
   private int serverDrops;
   private int serverDropsAfterAttack;
   private int ticksWanted;
   private int ticksLifted;
   private String mode = "Off";
   private int ticksClientUsing;
   private int ticksServerUsing;
   private int ticksServerBlocking;
   private final ArrayDeque<Hit> pending = new ArrayDeque();
   private final Map<Integer, ArrayDeque<Long>> hurtTimes = new HashMap();
   private double landLatency = -1.0;
   private int attacks;
   private int attacksWhileUsing;
   private int landed;
   private int ghosts;
   private int ghostsWhileUsing;
   private int cooldown;
   private int fresh;
   private int theyBlocked;
   private long landLatencySum;
   private int heldOut;
   private long lateSum;
   private long worstLateMs;
   private int lateGhosts;
   private final ArrayDeque<Packet<?>> seen = new ArrayDeque();
   private final Map<Integer, Long> lastLanded = new HashMap();
   private final Map<Integer, Integer> clicksSinceHurt = new HashMap();
   private int animationsHeard;
   private int soundsHurt;
   private int soundsOurs;
   private int soundsUnmatched;
   private int doubleSignals;
   private int taken;
   private int blocked;
   private int through;
   private int unblockable;
   private int throughNotRaised;
   private int throughServerNotUsing;
   private int throughRaising;
   private int throughBehind;
   private int throughUnexplained;
   private final ArrayDeque<Unjudged> unjudged = new ArrayDeque();
   private long lastIncomingAt;
   private boolean lastIncomingBlocking;
   private float health = -1.0F;
   private float damageBlocking;
   private int damageBlockingHits;
   private float damageOpen;
   private int damageOpenHits;
   private volatile int selfId = -1;
   private volatile Vec3 selfAt = Vec3.ZERO;
   private volatile float headYaw;
   private volatile boolean clientUsing;
   private volatile int blockDelayTicks;
   private volatile InteractionHand blockHand;
   private volatile String blockSound = "item.shield.block";
   private volatile long rttMs = 100L;
   private volatile boolean verbose;
   private volatile boolean verboseHits;
   private long windowStart = System.currentTimeMillis();
   private long lastSummary = this.windowStart;

   BlockAudit(String owner) {
      this.owner = owner;
   }

   synchronized void tick(
      int self,
      Vec3 at,
      float yaw,
      boolean using,
      boolean wanted,
      String mode,
      boolean lifted,
      InteractionHand hand,
      int delayTicks,
      String sound,
      long rtt,
      boolean debug,
      boolean hitDebug,
      IntFunction<Vec3> positions
   ) {
      this.mode = mode;

      while (!this.unjudged.isEmpty()) {
         this.judgeAngle((Unjudged)this.unjudged.pollFirst(), positions);
      }

      this.selfId = self;
      this.selfAt = at;
      this.headYaw = yaw;
      this.clientUsing = using;
      this.blockHand = hand;
      this.blockDelayTicks = delayTicks;
      if (sound != null) {
         this.blockSound = sound;
      }

      this.rttMs = Math.max(20L, Math.min(1000L, rtt));
      this.verbose = debug;
      this.verboseHits = hitDebug;
      long now = System.currentTimeMillis();
      if (wanted) {
         this.ticksWanted++;
         if (using) {
            this.ticksClientUsing++;
         }

         if (using && lifted) {
            this.ticksLifted++;
         }

         if (Boolean.TRUE.equals(this.serverUsing)) {
            this.ticksServerUsing++;
            if (now - this.blockSince() >= delayTicks * 50L) {
               this.ticksServerBlocking++;
            }
         }
      }

      this.judgeOverdue(now);
      if (debug && now - this.lastSummary >= 5000L && this.attacks + this.taken > 0) {
         this.lastSummary = now;
         Chat.debug(this.summary());
      }
   }

   synchronized void sent(Packet<?> packet, int attackedId, Vec3 attackedAt, int attackedAge, int heldTicks, Context context) {
      long now = System.currentTimeMillis();
      if (!this.replayed(packet, now, attackedId, attackedAt)) {
         if (packet instanceof ServerboundAttackPacket attack) {
            this.attacks++;
            if (this.wireUsing) {
               this.attacksWhileUsing++;
            }

            this.lastAttackAt = now;
            boolean ours = attack.entityId() == attackedId;
            this.pending
               .addLast(
                  new Hit(
                     packet,
                     attack.entityId(),
                     now,
                     ours ? attackedAt : null,
                     this.wireUsing,
                     ours && attackedAge < 60,
                     heldTicks,
                     ours ? this.gapTo(attackedAt) : Double.NaN,
                     this.lastUseAt == 0L ? -1L : now - this.lastUseAt,
                     ours ? context : null
                  )
               );
            this.clicksSinceHurt.merge(attack.entityId(), 1, Integer::sum);
         } else if (packet instanceof ServerboundUseItemPacket use) {
            InteractionHand hand = this.blockHand;
            if (hand == null || use.getHand() == hand) {
               this.raisesSent++;
               this.lastUseAt = now;
               this.wireUsing = true;
            }
         } else if (packet instanceof ServerboundPlayerActionPacket action && action.getAction() == Action.RELEASE_USE_ITEM) {
            this.releasesSent++;
            this.wireUsing = false;
         } else if (packet instanceof ServerboundSetCarriedItemPacket && this.blockHand == InteractionHand.MAIN_HAND) {
            this.wireUsing = false;
         }
      }
   }

   private boolean replayed(Packet<?> packet, long now, int attackedId, Vec3 attackedAt) {
      boolean known = false;

      for (Packet<?> before : this.seen) {
         if (before == packet) {
            known = true;
            break;
         }
      }

      if (!known) {
         this.seen.addLast(packet);
         if (this.seen.size() > 256) {
            this.seen.pollFirst();
         }

         return false;
      } else {
         for (Hit hit : this.pending) {
            if (hit.packet == packet) {
               hit.wireAt = now;
               hit.wireGap = hit.target() == attackedId ? this.gapTo(attackedAt) : Double.NaN;
               long late = hit.lateBy();
               if (late > 0L) {
                  this.heldOut++;
                  this.lateSum += late;
                  this.worstLateMs = Math.max(this.worstLateMs, late);
               }

               this.lastAttackAt = now;
               this.noteHit("hit let go: " + hit.describe());
               break;
            }
         }

         return true;
      }
   }

   private double gapTo(Vec3 targetAt) {
      Vec3 self = this.selfAt;
      return targetAt != null && self != null ? self.distanceTo(targetAt) : Double.NaN;
   }

   synchronized void clientStopped() {
      this.wireUsing = false;
   }

   synchronized void received(Packet<?> packet) {
      if (packet instanceof BundlePacket<?> bundle) {
         for (Packet<?> sub : bundle.subPackets()) {
            this.received(sub);
         }
      } else {
         long now = System.currentTimeMillis();
         int self = this.selfId;
         if (packet instanceof ClientboundSetEntityDataPacket data && data.id() == self) {
            this.selfFlags(data, now);
         } else if (packet instanceof ClientboundDamageEventPacket damage) {
            if (damage.entityId() == self) {
               this.tookUnblocked(damage, now);
               return;
            }

            this.noteHurt(damage.entityId(), now);
            if (damage.sourceCauseId() == self || damage.sourceDirectId() == self) {
               this.landedOn(damage.entityId(), now, "damage event");
            }
         } else if (packet instanceof ClientboundHurtAnimationPacket hurt) {
            if (hurt.id() == self) {
               return;
            }

            this.animationsHeard++;
            this.noteHurt(hurt.id(), now);
            this.landedOn(hurt.id(), now, "hurt animation");
         } else if (packet instanceof ClientboundSoundPacket sound) {
            this.heardSound(sound.getSound(), new Vec3(sound.getX(), sound.getY(), sound.getZ()), -1, now);
         } else if (packet instanceof ClientboundSoundEntityPacket sound) {
            this.heardSound(sound.getSound(), null, sound.getId(), now);
         } else if (packet instanceof ClientboundSetHealthPacket set) {
            this.healthChanged(set.getHealth(), now);
         }
      }
   }

   private long blockSince() {
      return Math.max(this.serverUsingSince, this.lastUseAt == 0L ? 0L : this.lastUseAt + this.rttMs / 2L);
   }

   private void selfFlags(ClientboundSetEntityDataPacket data, long now) {
      int flagsId = AccessorLivingEntity.ashfall$livingFlags().id();

      for (DataValue<?> value : data.packedItems()) {
         if (value.id() == flagsId && value.value() instanceof Byte flags) {
            boolean using = (flags & 1) != 0;
            boolean was = Boolean.TRUE.equals(this.serverUsing);
            this.serverUsing = using;
            if (using && !was) {
               this.serverUsingSince = now;
               if (this.lastUseAt > 0L && now - this.lastUseAt < 2000L) {
                  this.serverConfirms++;
                  this.confirmLatencySum = this.confirmLatencySum + (now - this.lastUseAt);
               }

               this.note(
                  "server says using, " + (this.lastUseAt > 0L ? now - this.lastUseAt + "ms after the raise" : "unprompted") + " offhand=" + ((flags & 2) != 0)
               );
            } else if (!using && was && this.wireUsing) {
               this.serverDrops++;
               boolean afterAttack = now - this.lastAttackAt <= this.rttMs + 150L;
               if (afterAttack) {
                  this.serverDropsAfterAttack++;
               }

               this.note(
                  "server dropped the block"
                     + (afterAttack ? ", " + (now - this.lastAttackAt) + "ms after our hit (the server stops a use on attack)" : ", no hit of ours near it")
               );
            }
         }
      }
   }

   private void tookUnblocked(ClientboundDamageEventPacket damage, long now) {
      if (damage.sourceType().is(DamageTypeTags.BYPASSES_SHIELD)) {
         this.unblockable++;
      } else {
         this.taken++;
         this.through++;
         this.lastIncomingAt = now;
         boolean serverSaysUsing = Boolean.TRUE.equals(this.serverUsing);
         long blockingFor = serverSaysUsing ? now - this.blockSince() : 0L;
         long delay = this.blockDelayTicks * 50L;
         this.lastIncomingBlocking = serverSaysUsing && blockingFor >= delay;
         String why;
         if (!this.clientUsing) {
            this.throughNotRaised++;
            why = "not raised";
         } else if (this.serverUsing != null && !serverSaysUsing) {
            this.throughServerNotUsing++;
            why = "server says not using";
         } else {
            if (!serverSaysUsing || blockingFor >= delay) {
               this.unjudged.addLast(new Unjudged(damage.sourceCauseId(), (Vec3)damage.sourcePosition().orElse(null)));
               return;
            }

            this.throughRaising++;
            why = "still raising ("
               + blockingFor
               + "ms of "
               + delay
               + (this.lastUseAt + this.rttMs / 2L > this.serverUsingSince ? ", restarted by a re-raise " + (now - this.lastUseAt) + "ms ago)" : ")");
         }

         this.note("hit taken, went through: " + why);
      }
   }

   private void judgeAngle(Unjudged hit, IntFunction<Vec3> positions) {
      Vec3 from = hit.from() != null ? hit.from() : (Vec3)positions.apply(hit.cause());
      double angle = from == null ? Double.NaN : this.angleTo(from);
      if (angle > 90.0) {
         this.throughBehind++;
         this.note(String.format(Locale.ROOT, "hit taken, went through: from the side or behind (%.0f deg)", angle));
      } else {
         this.throughUnexplained++;
         this.note(String.format(Locale.ROOT, "hit taken, went through: unexplained, raised and server using, facing (%.0f deg)", angle));
      }
   }

   private double angleTo(Vec3 from) {
      Vec3 self = this.selfAt;
      double dx = from.x - self.x;
      double dz = from.z - self.z;
      double len = Math.sqrt(dx * dx + dz * dz);
      if (len < 1.0E-4) {
         return 0.0;
      } else {
         double yaw = Math.toRadians(this.headYaw);
         double lookX = -Math.sin(yaw);
         double lookZ = Math.cos(yaw);
         return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, (lookX * dx + lookZ * dz) / len))));
      }
   }

   private void landedOn(int target, long now, String signal) {
      Long before = (Long)this.lastLanded.get(target);
      if (before != null && now - before < 120L) {
         this.doubleSignals++;
      } else {
         double expected = this.landLatency < 0.0 ? this.rttMs + 25.0 : this.landLatency;
         Hit best = null;
         double bestError = Double.MAX_VALUE;

         for (Hit hit : this.pending) {
            if (hit.target() == target) {
               double error = Math.abs(now - hit.sentAt() - expected);
               if (error < bestError) {
                  best = hit;
                  bestError = error;
               }
            }
         }

         if (best != null) {
            this.pending.remove(best);
            long age = now - best.sentAt();
            this.landLatency = this.landLatency < 0.0 ? age : this.landLatency * 0.8 + age * 0.2;
            this.landed++;
            this.landLatencySum += age;
            this.lastLanded.put(target, now);
            this.clicksSinceHurt.remove(target);
            this.noteHit("hit landed, " + signal + " " + age + "ms after the wire; " + best.describe());
         }
      }
   }

   private void heardSound(Holder<SoundEvent> sound, Vec3 at, int entityId, long now) {
      String path = ((SoundEvent)sound.value()).location().getPath();
      if (path.endsWith(".hurt")) {
         this.hurtHeard(at, entityId, now);
      } else if (path.equals(this.blockSound) || path.endsWith("shield.block")) {
         int self = this.selfId;
         Hit theirs = null;
         double theirDistance = Double.MAX_VALUE;

         for (Hit hit : this.pending) {
            double distance = entityId >= 0
               ? (entityId == hit.target() ? 0.0 : Double.MAX_VALUE)
               : (hit.targetAt() != null && at != null ? at.distanceToSqr(hit.targetAt()) : Double.MAX_VALUE);
            if (distance < theirDistance) {
               theirs = hit;
               theirDistance = distance;
            }
         }

         double ourDistance = entityId >= 0 ? (entityId == self ? 0.0 : Double.MAX_VALUE) : (at == null ? Double.MAX_VALUE : at.distanceToSqr(this.selfAt));
         if (ourDistance < 4.0 && ourDistance <= theirDistance) {
            this.taken++;
            this.blocked++;
            this.lastIncomingAt = now;
            this.lastIncomingBlocking = true;
            this.note("hit taken, blocked");
         } else if (theirs != null && theirDistance < 9.0) {
            this.pending.remove(theirs);
            this.theyBlocked++;
            this.noteHit("hit blocked by the target");
         }
      }
   }

   private void hurtHeard(Vec3 at, int entityId, long now) {
      this.soundsHurt++;
      double expected = this.landLatency < 0.0 ? this.rttMs + 25.0 : this.landLatency;
      Hit theirs = null;
      double theirDistance = Double.MAX_VALUE;
      double bestError = Double.MAX_VALUE;

      for (Hit hit : this.pending) {
         double distance = entityId >= 0
            ? (entityId == hit.target() ? 0.0 : Double.MAX_VALUE)
            : (hit.targetAt() != null && at != null ? at.distanceToSqr(hit.targetAt()) : Double.MAX_VALUE);
         if (!(distance > 6.25)) {
            double error = Math.abs(now - hit.sentAt() - expected);
            if (distance < theirDistance || distance <= theirDistance && error < bestError) {
               theirs = hit;
               theirDistance = distance;
               bestError = error;
            }
         }
      }

      double ourDistance = entityId >= 0 ? (entityId == this.selfId ? 0.0 : Double.MAX_VALUE) : (at == null ? Double.MAX_VALUE : at.distanceToSqr(this.selfAt));
      if (theirs == null) {
         this.soundsUnmatched++;
         this.noteHit(
            String.format(
               Locale.ROOT,
               "hurt sound credited to nobody: %s, %.2fb from us, %d hits waiting",
               entityId >= 0 ? "on entity " + entityId : "positional",
               root(ourDistance),
               this.pending.size()
            )
         );
      } else if (ourDistance < theirDistance) {
         this.soundsOurs++;
         this.noteHit(
            String.format(
               Locale.ROOT, "hurt sound read as ours, not a landing: %.2fb from us against %.2fb from the target", root(ourDistance), root(theirDistance)
            )
         );
      } else {
         int target = theirs.target();
         this.noteHurt(target, now);
         this.landedOn(target, now, String.format(Locale.ROOT, "hurt sound (%.2fb from them, %.2fb from us),", root(theirDistance), root(ourDistance)));
      }
   }

   private void healthChanged(float now, long at) {
      float before = this.health;
      this.health = now;
      if (!(before < 0.0F) && !(now >= before)) {
         if (at - this.lastIncomingAt <= 300L) {
            float lost = before - now;
            if (this.lastIncomingBlocking) {
               this.damageBlocking += lost;
               this.damageBlockingHits++;
            } else {
               this.damageOpen += lost;
               this.damageOpenHits++;
            }
         }
      }
   }

   private void judgeOverdue(long now) {
      double expected = this.landLatency < 0.0 ? this.rttMs + 25.0 : this.landLatency;
      long wait = (long)expected * 2L + 250L;
      Iterator<Hit> it = this.pending.iterator();

      while (it.hasNext()) {
         Hit hit = (Hit)it.next();
         if (now - hit.sentAt() > wait) {
            it.remove();
            long wouldLand = hit.sentAt() + (long)expected;
            long sinceHurt = this.sinceHurt(hit.target(), wouldLand);
            int clicks = (Integer)this.clicksSinceHurt.getOrDefault(hit.target(), 0);
            String history = (sinceHurt < 0L ? "they have taken no hit we ever saw" : "they were last hurt " + sinceHurt + "ms before this would have landed")
               + (clicks <= 1 ? "" : ", " + clicks + " clicks of ours since");
            if (this.inCooldown(hit.target(), wouldLand)) {
               this.cooldown++;
               this.noteHit("hit ate a hurt cooldown: " + history + "; " + hit.describe());
            } else if (hit.fresh()) {
               this.fresh++;
               this.noteHit("hit on a target that had only just spawned: " + hit.describe());
            } else {
               this.ghosts++;
               if (hit.wireUsing()) {
                  this.ghostsWhileUsing++;
               }

               if (hit.lateBy() > 0L) {
                  this.lateGhosts++;
               }

               this.noteHit("hit ghosted: no answer in " + wait + "ms; " + history + "; " + hit.describe());
            }
         }
      }
   }

   private void noteHurt(int target, long now) {
      ArrayDeque<Long> times = (ArrayDeque<Long>)this.hurtTimes.computeIfAbsent(target, id -> new ArrayDeque());
      times.addLast(now);
      if (times.size() > 16) {
         times.pollFirst();
      }
   }

   private long sinceHurt(int target, long wouldLand) {
      ArrayDeque<Long> times = (ArrayDeque<Long>)this.hurtTimes.get(target);
      if (times == null) {
         return -1L;
      } else {
         Iterator<Long> it = times.descendingIterator();

         while (it.hasNext()) {
            long hurt = (Long)it.next();
            if (hurt <= wouldLand) {
               return wouldLand - hurt;
            }
         }

         return -1L;
      }
   }

   private static double root(double squared) {
      return squared >= 8.988465674311579E307 ? -1.0 : Math.sqrt(squared);
   }

   private boolean inCooldown(int target, long wouldLand) {
      ArrayDeque<Long> times = (ArrayDeque<Long>)this.hurtTimes.get(target);
      if (times == null) {
         return false;
      } else {
         long slack = 25L + this.rttMs / 2L;
         Iterator<Long> it = times.descendingIterator();

         while (it.hasNext()) {
            long hurt = (Long)it.next();
            if (hurt <= wouldLand + slack) {
               return wouldLand - hurt < 500L + slack;
            }
         }

         return false;
      }
   }

   private void note(String what) {
      if (this.verbose) {
         Logger.info("autoblock " + this.owner + ": " + what);
      }
   }

   private void noteHit(String what) {
      if (this.verboseHits || this.verbose) {
         Logger.info("hits " + this.owner + ": " + what);
      }
   }

   synchronized void clear() {
      this.pending.clear();
      this.unjudged.clear();
      this.raisesSent = this.releasesSent = this.serverConfirms = this.serverDrops = this.serverDropsAfterAttack = 0;
      this.confirmLatencySum = 0L;
      this.ticksWanted = this.ticksClientUsing = this.ticksServerUsing = this.ticksServerBlocking = this.ticksLifted = 0;
      this.attacks = this.attacksWhileUsing = this.landed = this.ghosts = this.ghostsWhileUsing = this.cooldown = this.fresh = this.theyBlocked = 0;
      this.landLatencySum = 0L;
      this.heldOut = this.lateGhosts = 0;
      this.lateSum = this.worstLateMs = 0L;
      this.seen.clear();
      this.lastLanded.clear();
      this.clicksSinceHurt.clear();
      this.animationsHeard = this.soundsHurt = this.soundsOurs = this.soundsUnmatched = this.doubleSignals = 0;
      this.taken = this.blocked = this.through = this.unblockable = this.throughNotRaised = this.throughServerNotUsing = this.throughRaising = this.throughBehind = this.throughUnexplained = 0;
      this.damageBlocking = this.damageOpen = 0.0F;
      this.damageBlockingHits = this.damageOpenHits = 0;
      this.windowStart = this.lastSummary = System.currentTimeMillis();
   }

   synchronized Snapshot snapshot() {
      return new Snapshot(
         this.attacks,
         this.attacksWhileUsing,
         this.landed,
         this.ghosts,
         this.ghostsWhileUsing,
         this.cooldown,
         this.fresh,
         this.theyBlocked,
         this.landed == 0 ? 0L : this.landLatencySum / this.landed,
         this.heldOut,
         this.heldOut == 0 ? 0L : this.lateSum / this.heldOut,
         this.worstLateMs,
         this.lateGhosts,
         this.taken,
         this.blocked,
         this.through,
         this.unblockable,
         this.throughNotRaised,
         this.throughServerNotUsing,
         this.throughRaising,
         this.throughBehind,
         this.throughUnexplained,
         this.damageBlockingHits == 0 ? Float.NaN : this.damageBlocking / this.damageBlockingHits,
         this.damageOpenHits == 0 ? Float.NaN : this.damageOpen / this.damageOpenHits,
         this.raisesSent,
         this.releasesSent,
         this.serverUsing,
         this.serverConfirms,
         this.serverConfirms == 0 ? -1L : this.confirmLatencySum / this.serverConfirms,
         this.serverDrops,
         this.serverDropsAfterAttack,
         this.ticksWanted,
         this.ticksClientUsing,
         this.ticksServerUsing,
         this.ticksServerBlocking,
         this.blockDelayTicks,
         this.animationsHeard,
         this.soundsHurt,
         this.soundsOurs,
         this.soundsUnmatched,
         this.doubleSignals,
         this.mode,
         this.ticksLifted
      );
   }

   synchronized String summary() {
      return this.snapshot().describe(this.owner, System.currentTimeMillis() - this.windowStart);
   }
}
