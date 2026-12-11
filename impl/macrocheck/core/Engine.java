package com.notmeower.client.impl.macrocheck.core;

import com.notmeower.client.impl.macrocheck.core.Engine.1;
import com.notmeower.client.impl.macrocheck.core.Records.Command;
import com.notmeower.client.impl.macrocheck.core.Records.Confidence;
import com.notmeower.client.impl.macrocheck.core.Records.Dm;
import com.notmeower.client.impl.macrocheck.core.Records.Level;
import com.notmeower.client.impl.macrocheck.core.Records.Look;
import com.notmeower.client.impl.macrocheck.core.Records.Message;
import com.notmeower.client.impl.macrocheck.core.Records.Phase;
import com.notmeower.client.impl.macrocheck.core.Records.Signal;
import com.notmeower.client.impl.macrocheck.core.Records.Strength;
import com.notmeower.client.impl.macrocheck.core.Records.Turn;
import dev.mdma.qprotect.annotations.Exclude;
import dev.mdma.qprotect.annotations.ObfuscationTypes;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

@Exclude(types = {ObfuscationTypes.FLOW_OBFUSCATION, ObfuscationTypes.NUMBER_OBFUSCATION})
public final class Engine {
   static final long STRICT_MS = 2000L;
   static final long EXTENDED_MS = 20000L;
   static final long RESEND_MS = 3000L;
   static final double EXACT_BLOCKS = 0.001;
   static final double NEAR_BLOCKS = 2.0;
   static final double MEDIUM_BLOCKS = 1.0;
   static final double OWN_DEGREES = 1.0;
   static final long TURN_WINDOW_MIN_MS = 1000L;
   static final long TURN_WINDOW_CAP_MS = 5000L;
   static final double BIG_TURN_DEGREES = 45.0;
   static final double STRAIGHT_PITCH = 89.5;
   static final long SNAPS_MS = 2000L;
   static final int SNAPS = 3;
   static final long REPEAT_MS = 10000L;
   static final long STAFF_MS = 60000L;
   static final long LIKELY_MS = 120000L;
   static final double GARDEN_CAGE_Y = 80.0;
   static final long IMPOSED_SLOT_MS = 2000L;
   static final Set<String> STAFF_RANKS = Set.of("ADMIN", "MOD", "HELPER", "GM", "OWNER");
   private final OwnHistory history = new OwnHistory();
   private final LagModel lag = new LagModel();
   private final Explain explain = new Explain();
   private final Engine.Listener listener;
   private Incident open;
   private int nextId = 1;
   private final long[] snaps = new long[3];
   private int snapHead;
   private final long[] likely = new long[2];
   private int likelyHead;
   private long lastStrongTeleport = Long.MIN_VALUE;
   private long lastStaffDm = Long.MIN_VALUE;
   private boolean landingPending;

   public Engine(Engine.Listener listener) {
      this.listener = listener;
      Arrays.fill(this.snaps, Long.MIN_VALUE);
      Arrays.fill(this.likely, Long.MIN_VALUE);
   }

   public OwnHistory history() {
      return this.history;
   }

   public LagModel lag() {
      return this.lag;
   }

   public Explain explain() {
      return this.explain;
   }

   public Incident open() {
      return this.open;
   }

   public void sentPosition(double x, double y, double z, long at) {
      this.history.sentPosition(x, y, z, at);
      if (this.open != null) {
         this.open.sentPosition(x, y, z);
      }
   }

   public void sentRotation(float yaw, float pitch, long at) {
      this.history.sentRotation(yaw, pitch, at);
      if (this.open != null) {
         this.open.sentRotation(yaw, pitch);
      }
   }

   public void sentSlot(int slot, long at) {
      this.history.sentSlot(slot, at);
      if (this.open != null) {
         this.open.sentSlot(slot);
      }
   }

   public void act(Records$Act act) {
      this.history.act(act);
      if (act instanceof Command command) {
         this.explain.command(command);
      } else if (act instanceof Message message) {
         this.explain.messaged(message.to(), message.at());
      }
   }

   public void worldLoad(long at) {
      this.lag.worldLoad(at);
      this.explain.worldLoad(at);
      this.history.clearWorld();
      this.landingPending = true;
   }

   public void ownAnswer(Records$Teleport t) {
      this.find(t.arrival(), Records$Kind.TELEPORT, Records$Verdict.OWN, "predicted", "a predicted etherwarp's answer");
      this.target(t, false);
   }

   public void unclassified(long at, Records$Kind kind, String why) {
      this.find(at, kind, Records$Verdict.UNCLASSIFIED, "unread", why);
   }

   public void teleport(Records$Teleport t, Records$Context context) {
      long at = t.arrival();
      Records$LagState state = this.lag.state(at);
      long allowance = this.lag.allowance(at, 2000L);
      boolean relYaw = (t.relatives() & 8) != 0;
      boolean relPitch = (t.relatives() & 16) != 0;
      Signal turn = this.rotation(
         at, Records$Kind.ROTATION, t.yaw(), t.pitch(), relYaw, relPitch, t.changeYaw(), t.changePitch(), t.bodyYaw(), t.bodyPitch(), true, context, allowance
      );
      this.position(t, context, state, allowance, turn);
   }

   public void turn(Turn r, Records$Context context) {
      long at = r.arrival();
      long allowance = this.lag.allowance(at, 2000L);
      float yaw = r.relativeYaw() ? r.bodyYaw() + r.yaw() : r.yaw();
      float pitch = r.relativePitch() ? r.bodyPitch() + r.pitch() : r.pitch();
      this.rotation(
         at, Records$Kind.ROTATION, yaw, pitch, r.relativeYaw(), r.relativePitch(), r.yaw(), r.pitch(), r.bodyYaw(), r.bodyPitch(), false, context, allowance
      );
   }

   public void look(Look l, Records$Context context) {
      long at = l.arrival();
      long allowance = this.lag.allowance(at, 2000L);
      double turn = Math.max(OwnHistory.yawGap(l.yaw(), l.bodyYaw()), Math.abs(l.pitch() - l.bodyPitch()));
      if (this.open != null && turn >= 1.0 && this.open.revertsRotation(l.yaw(), l.pitch())) {
         this.open.revert(Records$Kind.LOOK_AT);
         this.open.revert(Records$Kind.ROTATION);
         this.find(at, Records$Kind.LOOK_AT, Records$Verdict.OWN, "revert", "turned back to the incident's facing");
      } else {
         String mechanic = this.explain.moved(at, allowance);
         if (mechanic != null) {
            this.find(at, Records$Kind.LOOK_AT, Records$Verdict.BENIGN, "mechanic", mechanic);
         } else {
            Signal signal = this.rate(
               Records$Kind.LOOK_AT,
               Strength.STRONG,
               Level.HIGH,
               context,
               at,
               String.format(Locale.ROOT, "look-at, turned %.1f°", turn),
               0.0,
               0.0,
               0.0,
               l.yaw(),
               l.pitch(),
               -1
            );
            this.snap(at);
            this.history.imposeRotation(l.yaw(), l.pitch(), at + 20000L);
            this.evidence(signal, context);
         }
      }
   }

   public void heldSlot(Records$HeldSlot h, Records$Context context) {
      long at = h.arrival();
      Records$LagState state = this.lag.state(at);
      long allowance = this.lag.allowance(at, 2000L);
      if (h.slot() == h.selected()) {
         this.find(at, Records$Kind.SLOT, Records$Verdict.OWN, "unchanged", "the slot already held");
      } else if (this.open != null && this.open.revertsSlot(h.slot())) {
         this.open.revert(Records$Kind.SLOT);
         this.find(at, Records$Kind.SLOT, Records$Verdict.OWN, "revert", "back to the incident's slot");
      } else if (this.history.sentSlotWithin(h.slot(), at, this.turnWindow(allowance))) {
         this.find(at, Records$Kind.SLOT, Records$Verdict.OWN, "sent", "a slot we sent");
      } else {
         String mechanic = this.explain.slot(at, allowance);
         if (mechanic != null) {
            this.find(at, Records$Kind.SLOT, Records$Verdict.BENIGN, "mechanic", mechanic);
         } else {
            Signal signal = this.rate(
               Records$Kind.SLOT,
               state == Records$LagState.SETTLING ? Strength.WEAK : Strength.STRONG,
               h.slot() == 8 ? Level.HIGH : Level.MEDIUM,
               context,
               at,
               "slot " + (h.selected() + 1) + " to " + (h.slot() + 1),
               0.0,
               0.0,
               0.0,
               0.0F,
               0.0F,
               h.slot()
            );
            this.history.imposeSlot(h.slot(), at + 2000L);
            this.evidence(signal, context);
         }
      }
   }

   public void dm(Dm d, Records$Context context) {
      long at = d.arrival();
      boolean staff = STAFF_RANKS.contains(d.rank().toUpperCase(Locale.ROOT));
      if (staff) {
         this.lastStaffDm = at;
      }

      Level level = staff ? Level.HIGH : (this.explain.messagedRecently(d.sender(), at) ? Level.LOW : Level.MEDIUM);
      Signal signal = new Signal(
         Records$Kind.DM,
         level == Level.LOW ? Strength.WEAK : Strength.STRONG,
         level,
         at,
         (staff ? "a message from staff" : "a private message") + ", " + d.length() + " characters",
         0.0,
         0.0,
         0.0,
         0.0F,
         0.0F,
         -1
      );
      this.evidence(signal, context);
   }

   public void tick(long now, Records$Context context) {
      if (this.open != null) {
         this.open.automating(context.automating());
         if (this.open.due(now, this.lag.stalledBetween(this.open.openedAt(), now))) {
            this.open.conclude();
            if (this.open.confidence() != Confidence.POSSIBLE) {
               this.likely[this.likelyHead] = now;
               this.likelyHead = (this.likelyHead + 1) % this.likely.length;
            }

            Incident done = this.open;
            this.open = null;
            this.listener.incident(done, Phase.CONCLUDED);
         }
      }
   }

   private Signal rotation(
      long at,
      Records$Kind kind,
      float yaw,
      float pitch,
      boolean relYaw,
      boolean relPitch,
      float changeYaw,
      float changePitch,
      float bodyYaw,
      float bodyPitch,
      boolean insideTeleport,
      Records$Context context,
      long allowance
   ) {
      double turned = Math.max(OwnHistory.yawGap(yaw, bodyYaw), Math.abs(pitch - bodyPitch));
      if (this.open != null && turned >= 1.0 && this.open.revertsRotation(yaw, pitch)) {
         this.open.revert(Records$Kind.ROTATION);
         this.open.revert(Records$Kind.LOOK_AT);
         this.find(at, kind, Records$Verdict.OWN, "revert", "turned back to the incident's facing");
         return null;
      } else {
         double forced = Math.max(relYaw ? Math.abs(OwnHistory.wrap(changeYaw)) : 0.0, relPitch ? Math.abs(changePitch) : 0.0);
         double off = relYaw && relPitch ? 0.0 : this.history.rotationDistance(yaw, pitch, !relYaw, !relPitch, at, this.turnWindow(allowance));
         if (forced < 1.0 && off <= 1.0) {
            if (!relYaw || !relPitch) {
               this.find(at, kind, Records$Verdict.OWN, "turn", String.format(Locale.ROOT, "%.2f° from one we sent", off));
            }

            return null;
         } else {
            OwnHistory$Snapshot before = this.history.snapshot(at);
            float fromYaw = before.hasRotation() ? before.yaw() : bodyYaw;
            float fromPitch = before.hasRotation() ? before.pitch() : bodyPitch;
            double yawTurn = relYaw ? Math.abs(OwnHistory.wrap(changeYaw)) : OwnHistory.yawGap(yaw, fromYaw);
            double pitchTurn = relPitch ? Math.abs(changePitch) : Math.abs(pitch - fromPitch);
            double size = Math.max(yawTurn, pitchTurn);
            String why = this.explain.rotation(at, size, insideTeleport, context.place(), this.history, allowance);
            if (why != null) {
               this.find(at, kind, !why.equals("riftwart") && !why.equals("mousemat") ? Records$Verdict.BENIGN : Records$Verdict.EXPECTED, "explained", why);
               return null;
            } else {
               boolean snapped = this.snap(at) >= 3;
               boolean straight = pitchTurn >= 1.0 && Math.abs(pitch) >= 89.5;
               Level level = !(yawTurn >= 45.0) && !straight && !snapped ? Level.MEDIUM : Level.HIGH;
               Signal signal = this.rate(
                  kind,
                  Strength.STRONG,
                  level,
                  context,
                  at,
                  String.format(Locale.ROOT, "%s turn of %.1f° yaw, %.1f° pitch", !relYaw && !relPitch ? "absolute" : "forced", yawTurn, pitchTurn),
                  0.0,
                  0.0,
                  0.0,
                  yaw,
                  pitch,
                  -1
               );
               this.history.imposeRotation(yaw, pitch, at + 20000L);
               this.evidence(signal, context);
               return signal;
            }
         }
      }
   }

   private void position(Records$Teleport t, Records$Context context, Records$LagState state, long allowance, Signal turn) {
      long at = t.arrival();
      double displaced = OwnHistory.distance(t.x(), t.y(), t.z(), t.bodyX(), t.bodyY(), t.bodyZ());
      if (displaced <= 0.001) {
         this.find(at, Records$Kind.TELEPORT, Records$Verdict.OWN, "T0", "a resync where we stand");
         this.target(t, false);
      } else {
         int resend = this.history.resendOf(t.x(), t.y(), t.z(), at, 3000L);
         if (resend == 1) {
            this.find(at, Records$Kind.TELEPORT, Records$Verdict.OWN, "T1", "a resend, or the lift after it");
            this.target(t, false);
         } else {
            boolean repeat = resend == 2;
            if (!repeat && this.open != null && this.open.revertsPosition(t.x(), t.y(), t.z())) {
               this.open.revert(Records$Kind.TELEPORT);
               this.find(at, Records$Kind.TELEPORT, Records$Verdict.OWN, "revert", "back to where the incident found us");
               this.target(t, false);
            } else {
               long strict = 2000L + allowance;
               if (!repeat) {
                  double nearest = this.history.nearestPosition(t.x(), t.y(), t.z(), at, strict);
                  if (nearest <= 0.001) {
                     this.find(at, Records$Kind.TELEPORT, Records$Verdict.OWN, "EXACT", "onto a position we sent");
                     this.target(t, false);
                     return;
                  }

                  if (this.history.coasts(t.x(), t.y(), t.z(), at, strict, this.explain.kick(at))) {
                     this.find(
                        at,
                        Records$Kind.TELEPORT,
                        Records$Verdict.OWN,
                        "COAST",
                        String.format(Locale.ROOT, "one coasting tick past our path, %.2f off it", nearest)
                     );
                     this.target(t, false);
                     return;
                  }

                  String why = this.explain.teleport(t, this.history, state, allowance);
                  if (why != null) {
                     boolean ours = !why.equals(this.explain.moved(at, allowance));
                     this.find(at, Records$Kind.TELEPORT, ours ? Records$Verdict.EXPECTED : Records$Verdict.BENIGN, "explained", why);
                     this.target(t, false);
                     return;
                  }
               }

               long extended = 20000L + this.lag.allowance(at, 20000L);
               boolean near = !repeat
                  && (
                     this.history.pathDistance(t.x(), t.y(), t.z(), at, strict) <= 2.0
                        || this.history.nearestPosition(t.x(), t.y(), t.z(), at, extended) <= 0.001
                  );
               boolean landing = this.history.wasLanding(t.x(), t.y(), t.z());
               Strength strength = !near && !landing && state == Records$LagState.HEALTHY ? Strength.STRONG : Strength.WEAK;
               boolean bukkit = t.relatives() == 0 && turn != null;
               boolean again = repeat || this.lastStrongTeleport != Long.MIN_VALUE && at - this.lastStrongTeleport <= 10000L;
               boolean staff = this.lastStaffDm != Long.MIN_VALUE && at - this.lastStaffDm <= 60000L;
               boolean gardenHigh = context.garden() && t.y() > 80.0;
               Level level = displaced < 1.0
                  ? Level.LOW
                  : (!bukkit && !this.explain.closedWith(at) && !again && !staff && !gardenHigh ? Level.MEDIUM : Level.HIGH);
               String shape = repeat ? "a repeat of an earlier one" : (near ? "near our path" : "somewhere we never were");
               Signal signal = this.rate(
                  Records$Kind.TELEPORT,
                  strength,
                  level,
                  context,
                  at,
                  String.format(Locale.ROOT, "teleport of %.2f blocks, %s, lag %s", displaced, shape, state.name().toLowerCase(Locale.ROOT)),
                  t.x(),
                  t.y(),
                  t.z(),
                  0.0F,
                  0.0F,
                  -1
               );
               if (signal.strength() == Strength.STRONG) {
                  this.lastStrongTeleport = at;
               }

               this.history.imposePosition(t.x(), t.y(), t.z(), at + 20000L);
               this.evidence(signal, context);
               this.target(t, true);
            }
         }
      }
   }

   // $VF: Unable to simplify switch on enum
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private Signal rate(
      Records$Kind kind,
      Strength strength,
      Level level,
      Records$Context context,
      long at,
      String why,
      double x,
      double y,
      double z,
      float yaw,
      float pitch,
      int slot
   ) {
      if (kind != Records$Kind.DM) {
         switch (1.$SwitchMap$com$notmeower$client$impl$macrocheck$core$Records$Place[context.place().ordinal()]) {
            case 1:
               strength = Strength.WEAK;
               why = why + ", log only here";
               break;
            case 2:
               if (kind == Records$Kind.TELEPORT) {
                  level = level.atMost(Level.MEDIUM);
               }
               break;
            case 3:
               level = level.lower();
         }
      }

      if (level == Level.LOW) {
         strength = Strength.WEAK;
      }

      return new Signal(kind, strength, level, at, why, x, y, z, yaw, pitch, slot);
   }

   private void evidence(Signal signal, Records$Context context) {
      this.find(signal.at(), signal.kind(), Records$Verdict.EVIDENCE, signal.strength().name(), signal.why());
      boolean opened = this.open == null;
      if (opened) {
         this.open = new Incident(
            this.nextId++,
            signal.at(),
            context.wallMillis(),
            this.history.snapshot(signal.at()),
            this.lag.state(signal.at()),
            context.automating(),
            context.runner()
         );
      }

      this.open.add(signal, 2L * this.lag.rttMs());
      this.open.automating(context.automating());
      if (signal.strength() == Strength.STRONG) {
         int recent = 0;

         for (long when : this.likely) {
            if (when != Long.MIN_VALUE && signal.at() - when <= 120000L) {
               recent++;
            }
         }

         if (recent >= this.likely.length) {
            this.open.thirdLikely();
         }
      }

      this.listener.incident(this.open, opened ? Phase.OPENED : Phase.UPDATED);
   }

   private void target(Records$Teleport t, boolean evidence) {
      this.history.serverTarget(t.x(), t.y(), t.z(), t.arrival(), evidence);
      if (this.landingPending) {
         this.landingPending = false;
         this.history.landing(t.x(), t.y(), t.z());
      }
   }

   private int snap(long at) {
      this.snaps[this.snapHead] = at;
      this.snapHead = (this.snapHead + 1) % 3;
      int count = 0;

      for (long when : this.snaps) {
         if (when != Long.MIN_VALUE && at - when <= 2000L) {
            count++;
         }
      }

      return count;
   }

   private long turnWindow(long allowance) {
      return Math.min(5000L, Math.max(1000L, 2L * this.lag.rttMs() + 500L) + allowance);
   }

   private void find(long at, Records$Kind kind, Records$Verdict verdict, String rule, String detail) {
      this.listener.finding(new Records$Finding(at, kind, verdict, rule, detail));
   }

   public interface Listener {
      void finding(Records$Finding var1);

      void incident(Incident var1, Phase var2);
   }
}
